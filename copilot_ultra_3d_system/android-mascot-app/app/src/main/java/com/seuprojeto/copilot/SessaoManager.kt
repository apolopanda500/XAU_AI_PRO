/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Camada de login local + nuvem — 10/10)
 * ============================================================================
 */

package com.seuprojeto.copilot

import android.content.Context
import android.provider.Settings
import android.util.Base64
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

object SessaoManager {

    private const val PREFS = "copilot_sessao"
    private const val DIA_MS = 24L * 60 * 60 * 1000L
    private const val VALIDADE_PADRAO_DIAS = 30
    val OPCOES_DIAS = listOf(7, 30, 90)

    private val TZ_BR = TimeZone.getTimeZone("America/Sao_Paulo")
    private val LOCALE_BR = Locale("pt", "BR")

    private val syncClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    private fun p(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun diasValidade(ctx: Context): Int {
        val d = p(ctx).getInt("validade_dias", VALIDADE_PADRAO_DIAS)
        return if (d in OPCOES_DIAS) d else VALIDADE_PADRAO_DIAS
    }

    fun setDiasValidade(ctx: Context, dias: Int) {
        val d = if (dias in OPCOES_DIAS) dias else VALIDADE_PADRAO_DIAS
        p(ctx).edit().putInt("validade_dias", d).apply()
    }

    private fun validadeMs(ctx: Context): Long = diasValidade(ctx) * DIA_MS

    fun loginAutomatico(ctx: Context): Boolean = p(ctx).getBoolean("login_automatico", true)

    fun setLoginAutomatico(ctx: Context, ativo: Boolean) {
        val appCtx = ctx.applicationContext
        p(appCtx).edit().putBoolean("login_automatico", ativo).apply()
        if (!ativo) esquecer(appCtx)
    }

    fun sessaoLembradaValida(ctx: Context): Boolean = payload(ctx) != null

    fun contaSalva(ctx: Context): String = payload(ctx)?.optString("email").orEmpty()

    private fun payload(ctx: Context): JSONObject? {
        val appCtx = ctx.applicationContext
        val cifrado = p(appCtx).getString("sessao_cifrada", null) ?: return null
        val plano = CryptoVault.decrypt(cifrado) ?: return null
        val json = SafeReadingGuard.parseJsonSeguro(plano) ?: return null
        if (json.optLong("expira", 0L) < System.currentTimeMillis()) return null
        if (!json.optString("email").equals(AccountManager.email(appCtx), ignoreCase = true)) return null
        return json
    }

    fun entrarAutomatico(ctx: Context): Boolean {
        val appCtx = ctx.applicationContext
        if (!loginAutomatico(appCtx)) return false
        if (!AccountManager.accountExiste(appCtx)) return false
        if (!sessaoLembradaValida(appCtx)) return false
        AccountManager.entrar(appCtx)
        sincronizarNuvem(appCtx)
        return true
    }

    fun lembrar(ctx: Context) {
        val appCtx = ctx.applicationContext
        if (!AccountManager.accountExiste(appCtx)) return
        if (!loginAutomatico(appCtx)) {
            esquecer(appCtx)
            return
        }
        val token = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val tokenB64 = Base64.encodeToString(token, Base64.NO_WRAP)
        val agora = System.currentTimeMillis()
        val dias = diasValidade(appCtx)
        val json = JSONObject()
            .put("email", AccountManager.email(appCtx))
            .put("token", tokenB64)
            .put("criado", agora)
            .put("expira", agora + validadeMs(appCtx))
            .put("dias", dias)
        try {
            p(appCtx).edit()
                .putString("sessao_cifrada", CryptoVault.encrypt(json.toString()))
                .putLong("ultimo_login", agora)
                .putInt("validade_dias", dias)
                .apply()
        } catch (_: Exception) {
            return
        }
        sincronizarNuvem(appCtx)
    }

    fun esquecer(ctx: Context) {
        p(ctx).edit()
            .remove("sessao_cifrada")
            .putBoolean("nuvem_ok", false)
            .apply()
    }

    fun statusLocal(ctx: Context): String {
        val appCtx = ctx.applicationContext
        val dados = payload(appCtx)
        return when {
            !loginAutomatico(appCtx) -> "desligado"
            dados != null -> "ativo (sessão salva por ${dados.optInt("dias", diasValidade(appCtx))} dias)"
            else -> "sem sessão salva"
        }
    }

    fun statusNuvem(ctx: Context): String {
        val pref = p(ctx)
        if (pref.getString("sessao_cifrada", null) == null) return "sem sessão local"
        return if (pref.getBoolean("nuvem_ok", false)) {
            "espelhada no Hub em ${pref.getString("nuvem_quando", "—")}"
        } else {
            pref.getString("nuvem_msg", "não sincronizada ainda").orEmpty()
        }
    }

    @Volatile private var sincronizandoNuvem = false

    fun sincronizarNuvem(ctx: Context) {
        if (sincronizandoNuvem) return
        val appCtx = ctx.applicationContext
        val dados = payload(appCtx) ?: return
        val conta = dados.optString("email")
        val token = dados.optString("token")
        if (conta.isBlank() || token.isBlank()) return

        val hash = MessageDigest.getInstance("SHA-256")
            .digest(token.toByteArray(Charsets.UTF_8))
            .joinToString("") { String.format(Locale.US, "%02x", it) }

        val dispositivo = runCatching {
            Settings.Secure.getString(appCtx.contentResolver, Settings.Secure.ANDROID_ID).orEmpty()
        }.getOrDefault("")

        sincronizandoNuvem = true
        Thread {
            var ok = false
            var msg = "Hub indisponível agora"
            try {
                val url = "${DynamicEndpointManager.getUrl(appCtx)}/conta/sessao"
                val corpo = JSONObject()
                    .put("conta", conta)
                    .put("dispositivo", dispositivo)
                    .put("token_hash", hash)
                    .put("criado_em", dados.optLong("criado"))
                    .toString()

                fun enviar(apiToken: String): Pair<Boolean, String> {
                    val req = Request.Builder()
                        .url(url)
                        .addHeader("x-token", apiToken)
                        .post(corpo.toRequestBody("application/json".toMediaType()))
                        .build()
                    syncClient.newCall(req).execute().use { res ->
                        val sucesso = res.isSuccessful
                        val detalhe = when {
                            sucesso -> "espelhada no Hub"
                            res.code == 401 -> "Hub recusou (401): ${res.body?.string()?.take(80)?.replace("\"", "") ?: "token"}"
                            res.code == 404 -> "Hub sem endpoint de sessão (atualize o servidor)"
                            else -> "Hub respondeu ${res.code}"
                        }
                        return Pair(sucesso, detalhe)
                    }
                }

                val tokenPrimario = DynamicEndpointManager.getToken(appCtx)
                var (sucesso, detalhe) = enviar(tokenPrimario)
                if (!sucesso && detalhe.contains("(401)") &&
                    BuildConfig.CLOUD_HUB_TOKEN.isNotBlank() &&
                    tokenPrimario != BuildConfig.CLOUD_HUB_TOKEN
                ) {
                    val retry = enviar(BuildConfig.CLOUD_HUB_TOKEN)
                    sucesso = retry.first
                    detalhe = if (sucesso) "espelhada no Hub (token padrão)" else retry.second
                }
                ok = sucesso
                msg = detalhe
            } catch (_: Exception) {
                ok = false
            }

            val quando = SimpleDateFormat("dd/MM HH:mm", LOCALE_BR).apply { timeZone = TZ_BR }.format(Date())
            p(appCtx).edit()
                .putBoolean("nuvem_ok", ok)
                .putString("nuvem_msg", msg)
                .putString("nuvem_quando", quando)
                .apply()
            sincronizandoNuvem = false
        }.start()
    }
}
