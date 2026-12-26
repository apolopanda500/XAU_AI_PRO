package com.seuprojeto.copilot.automation.engine

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Detector real de internet viva + IA online prioritária (10/10).
 *
 * - Verifica transporte ativo e validação real de internet (NET_CAPABILITY_VALIDATED).
 * - Prioriza o roteador multi-IA (Groq, Gemini, OpenRouter, Zero-Key) com fallback direto.
 * - Zero vazamento de conexão HTTP (disconnect garantido no finally).
 */
object SmartConnectivityBrain {

    /** Verifica em tempo real se o aparelho tem internet validada via Wi-Fi, Dados Móveis ou Ethernet. */
    fun temInternetAtivaNoAparelho(context: Context): Boolean {
        return try {
            val appCtx = context.applicationContext
            val cm = appCtx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
            val redeAtiva = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(redeAtiva) ?: return false

            val temTransporte = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)

            val validada = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            } else true

            temTransporte && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && validada
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Consulta a IA online sempre que houver conexão ativa.
     * Só recorre ao motor offline se não houver internet ou se todas as rotas online falharem.
     */
    suspend fun consultarComPrioridadeOnline(
        context: Context,
        prompt: String,
        contextoSistema: String,
        executarOfflineQuandoPreciso: suspend (String, String) -> String
    ): String = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val pLimpo = prompt.trim()
        if (pLimpo.isEmpty()) return@withContext ""

        if (temInternetAtivaNoAparelho(appCtx)) {
            val sysPrompt = "Você é o mascote-copiloto do aparelho. Responda em português do Brasil, de forma natural e direta. Contexto: $contextoSistema"

            // 1. Tenta o roteador principal (BYOK + modelos gratuitos ativos)
            val viaRouter = runCatching {
                FreeModels2026Router.gerarCodigoOuResposta(appCtx, sysPrompt, pLimpo)
            }.getOrNull()?.trim()

            if (!viaRouter.isNullOrBlank() &&
                !viaRouter.startsWith("⚠️") &&
                !viaRouter.startsWith("Falha", ignoreCase = true) &&
                !viaRouter.contains("Sem resposta", ignoreCase = true) &&
                !viaRouter.contains("Sem resposta dos provedores", ignoreCase = true) &&
                !viaRouter.contains("sem resposta dos provedores", ignoreCase = true)
            ) {
                return@withContext viaRouter
            }

            // 2. Fallback direto Zero-Key com disconnect garantido
            val fallbackDireto = chamarIaOnlineGratuita(pLimpo, contextoSistema, timeoutMs = 12_000)
            if (!fallbackDireto.isNullOrBlank()) {
                return@withContext fallbackDireto
            }
        }

        return@withContext executarOfflineQuandoPreciso(pLimpo, contextoSistema)
    }

    /** Rota gratuita de contingência (compatível com OpenAI): Pollinations.ai chat/completions. */
    private fun chamarIaOnlineGratuita(prompt: String, contexto: String, timeoutMs: Int): String? {
        val conn = runCatching {
            val url = URL("https://text.pollinations.ai/openai/chat/completions")
            (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("User-Agent", "CopilotUltra3D/13.0")
            }
        }.getOrNull() ?: return null

        return try {
            val body = JSONObject().apply {
                put("model", "openai")
                put("temperature", 0.5)
                put("max_tokens", 512)
                put("messages", JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "system")
                        put("content", "Você é o mascote-copiloto do aparelho. Responda em português do Brasil, natural e direto. Contexto: $contexto")
                    })
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", prompt)
                    })
                })
            }.toString()

            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }

            if (conn.responseCode !in 200..299) return null
            val resp = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }.trim()
            val json = SafeReadingGuard.parseJsonSeguro(resp) ?: return null
            json.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                ?.trim()
                ?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { conn.disconnect() }
        }
    }
}
