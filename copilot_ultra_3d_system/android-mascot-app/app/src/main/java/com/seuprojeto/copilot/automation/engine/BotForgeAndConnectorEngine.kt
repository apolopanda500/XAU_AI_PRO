package com.seuprojeto.copilot.automation.engine

import android.content.Context
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Construtor & Conector Universal de Bots.
 * Tokens/URLs são armazenados apenas em SharedPreferences privadas do app (MODE_PRIVATE).
 * Nunca hardcodar credenciais nem registrar tokens em logs.
 */
object BotForgeAndConnectorEngine {

    private const val PREFS_BOTS = "copilot_bots_vault_v12"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_BOTS, Context.MODE_PRIVATE)

    private fun sanitizeName(nome: String): String =
        nome.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_").ifEmpty { "webhook_principal" }

    /** /bot telegram <TOKEN> [CHAT_ID] */
    suspend fun conectarBotTelegram(
        context: Context,
        tokenBruto: String,
        chatIdOpcional: String = ""
    ): String = withContext(Dispatchers.IO) {
        val token = tokenBruto.trim()
        if (token.isEmpty() || !token.contains(":")) {
            return@withContext "Formato invalido. Uso: /bot telegram <TOKEN_BOTFATHER> [chat_id]"
        }

        var connRef: HttpURLConnection? = null
        try {
            val conn = (URL("https://api.telegram.org/bot$token/getMe").openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                requestMethod = "GET"
            }.also { connRef = it }
            val code = conn.responseCode
            val body = runCatching {
                (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
            }.getOrDefault("")
            if (code != 200) {
                return@withContext "Falha ao autenticar bot no Telegram (HTTP $code). Verifique o token."
            }
            val json = JSONObject(body)
            if (!json.optBoolean("ok", false)) {
                return@withContext "Telegram recusou o token. Verifique no BotFather."
            }
            val res = json.optJSONObject("result") ?: JSONObject()
            val botNome = res.optString("first_name", "Bot")
            val botUser = res.optString("username", "")
            prefs(context).edit().apply {
                putString("telegram_token", token)
                putString("telegram_username", botUser)
                if (chatIdOpcional.isNotBlank()) putString("telegram_chat_id", chatIdOpcional.trim())
                apply()
            }
            CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Bot Telegram Conectado", "@$botUser")
            "Bot Telegram conectado com sucesso.\n• Nome: $botNome (@$botUser)\n• Envie mensagens com: /bot send <mensagem>"
        } catch (e: Exception) {
            "Erro de rede ao conectar bot Telegram: ${e.message}"
        } finally { runCatching { connRef?.disconnect() } }
    }

    fun vincularChatIdTelegram(context: Context, chatId: String): String {
        val cid = chatId.trim()
        if (cid.isEmpty()) return "Uso: /bot chatid <ID>"
        prefs(context).edit().putString("telegram_chat_id", cid).apply()
        return "Chat ID vinculado ao bot Telegram."
    }

    /** /bot webhook <NOME> <URL> */
    fun conectarBotWebhook(context: Context, nomeBot: String, urlWebhook: String): String {
        val nome = sanitizeName(nomeBot)
        val url = urlWebhook.trim()
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            return "URL invalida. Uso: /bot webhook <nome> https://..."
        }
        prefs(context).edit()
            .putString("webhook_$nome", url)
            .putString("ultimo_webhook_ativo", nome)
            .apply()
        CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Webhook Bot Salvo", nome)
        return "Conector Webhook '$nome' salvo. Envie com: /bot push $nome <mensagem>"
    }

    /** /bot send <texto> ou /bot push <nome> <texto> */
    suspend fun enviarMensagemBot(
        context: Context,
        mensagem: String,
        nomeWebhook: String? = null
    ): String = withContext(Dispatchers.IO) {
        val sp = prefs(context)
        val texto = mensagem.trim()
        if (texto.isEmpty()) return@withContext "Informe a mensagem para envio."

        if (!nomeWebhook.isNullOrBlank()) {
            val nome = sanitizeName(nomeWebhook)
            val urlStr = sp.getString("webhook_$nome", null)
                ?: return@withContext "Webhook '$nome' nao encontrado."
            var connRef: HttpURLConnection? = null
            return@withContext try {
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    connectTimeout = 8000
                    readTimeout = 8000
                }.also { connRef = it }
                val payload = JSONObject().put("content", texto).put("text", texto).toString()
                conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                if (code in 200..299) "Mensagem enviada via webhook '$nome'."
                else "Falha no envio webhook (HTTP $code)."
            } catch (e: Exception) {
                "Erro ao disparar webhook: ${e.message}"
            } finally { runCatching { connRef?.disconnect() } }
        }

        val token = sp.getString("telegram_token", "") ?: ""
        var chatId = sp.getString("telegram_chat_id", "") ?: ""
        if (token.isBlank()) {
            return@withContext "Nenhum bot conectado. Use /bot telegram <TOKEN> ou /bot webhook <nome> <URL>."
        }

        var connRef: HttpURLConnection? = null
        try {
            if (chatId.isBlank()) {
                chatId = descobrirChatIdTelegram(token) ?: ""
                if (chatId.isNotBlank()) sp.edit().putString("telegram_chat_id", chatId).apply()
            }
            if (chatId.isBlank()) {
                return@withContext "Envie um '/start' para o seu bot no Telegram ou informe: /bot chatid <ID>"
            }
            val conn = (URL("https://api.telegram.org/bot$token/sendMessage").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connectTimeout = 8000
                readTimeout = 8000
            }.also { connRef = it }
            val body = JSONObject().put("chat_id", chatId).put("text", texto).toString()
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code == 200) "Mensagem enviada pelo Bot Telegram."
            else "Erro ao enviar pelo Telegram (HTTP $code)."
        } catch (e: Exception) {
            "Falha de rede no Telegram: ${e.message}"
        } finally { runCatching { connRef?.disconnect() } }
    }

    private fun descobrirChatIdTelegram(token: String): String? {
        var connRef: HttpURLConnection? = null
        return try {
            val conn = (URL("https://api.telegram.org/bot$token/getUpdates?offset=-1&limit=1").openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                requestMethod = "GET"
            }.also { connRef = it }
            if (conn.responseCode != 200) return null
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val arr = json.optJSONArray("result") ?: return null
            if (arr.length() == 0) return null
            val last = arr.getJSONObject(arr.length() - 1)
            val msg = last.optJSONObject("message") ?: last.optJSONObject("channel_post") ?: return null
            val id = msg.optJSONObject("chat")?.optLong("id") ?: return null
            if (id == 0L) null else id.toString()
        } catch (_: Exception) {
            null
        } finally { runCatching { connRef?.disconnect() } }
    }

    /** /bot criar <plataforma> <descricao> */
    suspend fun criarCodigoBotCompleto(
        context: Context,
        plataforma: String,
        objetivo: String
    ): String = withContext(Dispatchers.IO) {
        val plat = plataforma.lowercase().trim().ifBlank { "telegram" }
        val nomePasta = "bot_${plat.replace(Regex("[^a-z0-9]"), "_")}"
        val dirBot = File(context.filesDir, "copilot_workspace/$nomePasta").apply { mkdirs() }

        val systemPrompt = """
            Voce e o engenheiro especialista em automacao e bots do Copilot.
            Gere o codigo completo, limpo e pronto para producao de um bot para '$plat' com o objetivo: '$objetivo'.
            Nunca inclua tokens fixos no codigo (use variaveis de ambiente).
            Responda com o codigo completo e instrucoes curtas de execucao.
        """.trimIndent()

        val codigoGeradoBruto = try {
            FreeModels2026Router.gerarCodigoOuResposta(context, systemPrompt, "Criar bot $plat: $objetivo")
        } catch (e: Exception) {
            "Falha ao gerar codigo do bot: ${e.message}"
        }
        val codigoGerado = codigoGeradoBruto.trim()
        val codigoLower = codigoGerado.lowercase()
        if (codigoGerado.isBlank() ||
            codigoGerado.startsWith("⚠️") ||
            codigoGerado.startsWith("Falha", ignoreCase = true) ||
            codigoGerado.startsWith("Sem resposta", ignoreCase = true) ||
            codigoLower.contains("sem resposta dos provedores") ||
            codigoLower.contains("não retornou conteúdo válido") ||
            codigoLower.contains("nao retornou conteudo valido")
        ) {
            return@withContext "⚠️ O provedor de IA não retornou conteúdo válido."
        }
        val ext = when {
            plat.contains("node") || plat.contains("discord") || plat.contains("whatsapp") || plat.contains("js") -> "js"
            plat.contains("kotlin") || plat.contains("android") -> "kt"
            plat.contains("mql") || plat.contains("mt5") -> "mq5"
            else -> "py"
        }
        val arquivoBot = File(dirBot, "bot_main.$ext")
        runCatching { arquivoBot.writeText(codigoGerado, Charsets.UTF_8) }
        val ok = arquivoBot.exists() && arquivoBot.length() > 0L
        CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Bot Criado", arquivoBot.absolutePath)
        "Bot '$plat' criado e salvo em:\n${arquivoBot.absolutePath}\n\n$codigoGerado"
    }

    fun ajuda(): String = """
        Comandos de Bots & Automacao:
        • /bot telegram <TOKEN> [chat_id] - Conecta bot real do Telegram
        • /bot chatid <ID> - Vincula chat_id manualmente
        • /bot webhook <nome> <URL> - Conecta Discord, Slack, n8n ou API
        • /bot send <mensagem> - Envia alerta pelo Telegram conectado
        • /bot push <nome> <mensagem> - Dispara mensagem via Webhook
        • /bot criar <telegram|discord|whatsapp> <funcao> - Gera codigo completo do bot
    """.trimIndent()
}
