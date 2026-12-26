package com.seuprojeto.copilot

import android.content.Context
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

object DynamicEndpointManager {
    private const val PREFS = "copilot_cloud_prefs"

    // Vazio por padrão até você publicar um Gist real; evita requisições 404 desnecessárias
    private const val GIST_RAW_URL = ""

    private val DEFAULT_URL: String
        get() = BuildConfig.CLOUD_HUB_URL.ifBlank { "https://onrender.com" }

    private val DEFAULT_TOKEN: String
        get() = BuildConfig.CLOUD_HUB_TOKEN

    private val sharedClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun urlSaneada(bruta: String?): String {
        val v = bruta?.trim().orEmpty().trimEnd('/')
        val obsoleta = v.isEmpty() ||
            (!v.startsWith("http://") && !v.startsWith("https://")) ||
            v.contains("koyeb.app") ||
            v.contains("SEU_USUARIO") ||
            v.contains("copilot-ultra-3d-system.")
        return if (obsoleta) DEFAULT_URL else v
    }

    private fun tokenSaneado(bruto: String?): String {
        val v = bruto?.trim().orEmpty()
        return if (v.isEmpty() || v == "TOKEN_SECRETO_123") DEFAULT_TOKEN else v
    }

    /** Reescreve os padrões uma vez para a tela de Ajustes exibir os valores válidos. */
    fun aplicarPadroes(ctx: Context) {
        val p = prefs(ctx)
        val url = urlSaneada(p.getString("url", null))
        val token = tokenSaneado(p.getString("token", null))
        if (p.getString("url", null) != url || p.getString("token", null) != token) {
            p.edit().putString("url", url).putString("token", token).apply()
        }
    }

    fun getUrl(ctx: Context): String = urlSaneada(prefs(ctx).getString("url", null))

    fun getToken(ctx: Context): String = tokenSaneado(prefs(ctx).getString("token", null))

    /** Sincroniza o endpoint ativo da nuvem de forma segura (zero thread leak, JSON validado). */
    fun syncFromCloud(ctx: Context) {
        val appCtx = ctx.applicationContext
        aplicarPadroes(appCtx)
        val urlDescoberta = GIST_RAW_URL.trim()
        if (urlDescoberta.isEmpty() || urlDescoberta.contains("SEU_USUARIO")) return

        runCatching {
            val request = Request.Builder().url(urlDescoberta).build()
            sharedClient.newCall(request).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    // Sem rede ou URL inválida: mantém o fallback silenciosamente
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { resp ->
                        if (!resp.isSuccessful) return@use
                        val body = resp.body?.string() ?: return@use
                        val json = SafeReadingGuard.parseJsonSeguro(body) ?: return@use
                        val hubUrl = urlSaneada(json.optString("hub_url", getUrl(appCtx)))
                        val apiToken = tokenSaneado(json.optString("api_token", getToken(appCtx)))
                        prefs(appCtx).edit()
                            .putString("url", hubUrl)
                            .putString("token", apiToken)
                            .apply()
                    }
                }
            })
        }
    }
}
