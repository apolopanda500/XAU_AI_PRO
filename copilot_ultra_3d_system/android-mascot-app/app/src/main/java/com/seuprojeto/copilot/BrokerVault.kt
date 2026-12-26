/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Cofre de corretoras - 100% no celular)
 * DESENVOLVEDOR & AUTOR: Henrique De Carvalho
 * CONTATO / WHATSAPP: +55 (21) 98315-8911
 * E-MAIL: rickjax123@gmail.com
 * PROPRIEDADE INTELECTUAL EXCLUSIVA - TODOS OS DIREITOS RESERVADOS
 * ============================================================================
 * Chaves de API salvas CRIPTOGRAFADAS (AES-256/GCM no Android Keystore).
 * As chaves NUNCA saem do aparelho por aqui — testes de conexão são diretos.
 * A execução real de ordens continua via Hub → fila MT5 → EA no terminal.
 * ============================================================================
 */

package com.seuprojeto.copilot

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object BrokerVault {

    enum class Broker(val id: String, val rotulo: String) {
        BINANCE("binance", "Binance (cripto)"),
        BYBIT("bybit", "Bybit (cripto)"),
        ALPACA("alpaca", "Alpaca (ações/ETFs EUA)"),
        WEBHOOK("webhook", "Webhook universal (Profit/Tryd)")
    }

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("copilot_brokers", Context.MODE_PRIVATE)

    fun salvar(ctx: Context, broker: Broker, apiKey: String, apiSecret: String) {
        prefs(ctx).edit()
            .putString("${broker.id}_key", CryptoVault.encrypt(apiKey.trim()))
            .putString("${broker.id}_secret", CryptoVault.encrypt(apiSecret.trim()))
            .apply()
    }

    fun temChave(ctx: Context, broker: Broker): Boolean =
        !prefs(ctx).getString("${broker.id}_key", null).isNullOrBlank()

    fun apiKey(ctx: Context, broker: Broker): String =
        prefs(ctx).getString("${broker.id}_key", null)?.let { CryptoVault.decrypt(it) } ?: ""

    fun secret(ctx: Context, broker: Broker): String =
        prefs(ctx).getString("${broker.id}_secret", null)?.let { CryptoVault.decrypt(it) } ?: ""

    fun limpar(ctx: Context, broker: Broker) {
        prefs(ctx).edit().remove("${broker.id}_key").remove("${broker.id}_secret").apply()
    }

    /** Chave mascarada para exibição (nunca o segredo). */
    fun maskKey(ctx: Context, broker: Broker): String {
        val k = apiKey(ctx, broker)
        if (k.length <= 8) return if (k.isEmpty()) "—" else "••••"
        return k.take(4) + "••••••••" + k.takeLast(4)
    }

    // ============ TESTES DE CONEXÃO REAIS (direto, sem intermediários) ============

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    /** Testa a conexão com a corretora. Retorna "OK: ..." ou "ERRO: ...". */
    fun testar(ctx: Context, broker: Broker): String {
        return when (broker) {
            Broker.BINANCE -> testBinance(ctx, broker)
            Broker.BYBIT -> testBybit(ctx, broker)
            Broker.ALPACA -> testAlpaca(ctx, broker)
            Broker.WEBHOOK -> testWebhook(ctx, broker)
        }
    }

    private fun hmacSha256(chave: String, dados: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(chave.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return mac.doFinal(dados.toByteArray(Charsets.UTF_8)).joinToString("") { String.format(java.util.Locale.US, "%02x", it) }
    }

    private fun testBinance(ctx: Context, b: Broker): String {
        val key = apiKey(ctx, b); val secret = secret(ctx, b)
        if (key.isBlank() || secret.isBlank()) return "ERRO: salve a chave e o segredo primeiro."
        return try {
            val query = "recvWindow=5000&timestamp=${System.currentTimeMillis()}"
            val assinatura = hmacSha256(secret, query)
            val req = Request.Builder()
                .url("https://api.binance.com/api/v3/account?$query&signature=$assinatura")
                .header("X-MBX-APIKEY", key)
                .build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (res.isSuccessful) {
                    val balances = org.json.JSONObject(body).optJSONArray("balances")
                    val qtd = balances?.length() ?: 0
                    "OK: conectado à Binance ($qtd ativos na conta)."
                } else "ERRO HTTP ${res.code}: ${body.take(160)}"
            }
        } catch (e: Exception) { "ERRO de rede: ${e.message}" }
    }

    private fun testBybit(ctx: Context, b: Broker): String {
        val key = apiKey(ctx, b); val secret = secret(ctx, b)
        if (key.isBlank() || secret.isBlank()) return "ERRO: salve a chave e o segredo primeiro."
        return try {
            val timestamp = System.currentTimeMillis().toString()
            val recvWindow = "5000"
            val query = "accountType=UNIFIED"
            val assinatura = hmacSha256(secret, timestamp + key + recvWindow + query)
            val req = Request.Builder()
                .url("https://api.bybit.com/v5/account/wallet-balance?$query")
                .header("X-BAPI-API-KEY", key)
                .header("X-BAPI-TIMESTAMP", timestamp)
                .header("X-BAPI-RECV-WINDOW", recvWindow)
                .header("X-BAPI-SIGN", assinatura)
                .build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                val retCode = org.json.JSONObject(body.ifEmpty { "{}" }).optInt("retCode", -1)
                if (res.isSuccessful && retCode == 0) "OK: conectado à Bybit (conta UNIFIED)."
                else "ERRO HTTP ${res.code} retCode=$retCode: ${body.take(160)}"
            }
        } catch (e: Exception) { "ERRO de rede: ${e.message}" }
    }

    private fun testAlpaca(ctx: Context, b: Broker): String {
        val key = apiKey(ctx, b); val secret = secret(ctx, b)
        if (key.isBlank() || secret.isBlank()) return "ERRO: salve a chave e o segredo primeiro."
        return try {
            val req = Request.Builder()
                .url("https://paper-api.alpaca.markets/v2/account")
                .header("APCA-API-KEY-ID", key)
                .header("APCA-API-SECRET-KEY", secret)
                .build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (res.isSuccessful) {
                    val equity = org.json.JSONObject(body.ifEmpty { "{}" }).optString("equity", "?")
                    "OK: conectado à Alpaca (paper) — equity: $equity."
                } else "ERRO HTTP ${res.code}: ${body.take(160)}"
            }
        } catch (e: Exception) { "ERRO de rede: ${e.message}" }
    }

    private fun testWebhook(ctx: Context, b: Broker): String {
        val url = apiKey(ctx, b) // no webhook, o "key" é a própria URL
        if (url.isBlank()) return "ERRO: salve a URL do webhook no campo de chave."
        if (!url.startsWith("https://") && !url.startsWith("http://")) return "ERRO: a URL deve começar com https:// ou http://"
        return try {
            val json = """{"ping": true, "origem": "Copilot Ultra 3D"}"""
            val req = Request.Builder().url(url)
                .post(okhttp3.RequestBody.create("application/json; charset=utf-8".toMediaType(), json))
                .build()
            client.newCall(req).execute().use { res ->
                if (res.isSuccessful) "OK: webhook respondeu HTTP ${res.code}."
                else "ERRO HTTP ${res.code}: ${(res.body?.string() ?: "").take(160)}"
            }
        } catch (e: Exception) { "ERRO de rede: ${e.message}" }
    }
}

