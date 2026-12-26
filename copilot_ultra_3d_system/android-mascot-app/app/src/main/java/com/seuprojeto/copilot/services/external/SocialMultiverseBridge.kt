package com.seuprojeto.copilot.services.external

import android.content.Context
import com.seuprojeto.copilot.data.memory.MultiUserVaultAndProfileManager
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object SocialMultiverseBridge {

    private const val PREFS = "copilot_social_prefs"

    /**
     * Recupera o ID único unificado do usuário (sincronizado com o perfil principal).
     */
    fun obterIdUnicoUsuario(context: Context): String {
        return MultiUserVaultAndProfileManager.obterOuCriarIdUsuario(context)
    }

    fun obterApelido(context: Context): String {
        return MultiUserVaultAndProfileManager.obterApelidoUsuario(context)
    }

    fun salvarApelido(context: Context, novoApelido: String) {
        if (novoApelido.isBlank()) return
        MultiUserVaultAndProfileManager.definirIdentidadeUsuario(context, novoApelido.trim().take(20), "")
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString("public_apelido", novoApelido.trim().take(20)).apply()
    }

    private fun obterTokenHubOpcional(context: Context): String {
        val sp = context.getSharedPreferences("copilot_prefs", Context.MODE_PRIVATE)
        return sp.getString("byok_copilot_hub_token", "")
            ?.ifBlank { sp.getString("copilot_hub_token", "") }
            ?.trim()
            .orEmpty()
    }

    suspend fun enviarInteracao(
        context: Context,
        urlHub: String,
        destinatarioId: String, // ID de outro usuário ou "TODOS"
        tipo: String,           // "MENSAGEM", "PRESENTE_XP", "EMOJI"
        conteudo: String
    ): Boolean = withContext(Dispatchers.IO) {
        val conn = runCatching {
            val endpoint = "${urlHub.trimEnd('/')}/social/enviar"
            (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 6000
                readTimeout = 8000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                val token = obterTokenHubOpcional(context)
                if (token.isNotEmpty()) setRequestProperty("X-Copilot-Token", token)
            }
        }.getOrNull() ?: return@withContext false

        return@withContext try {
            val body = JSONObject().apply {
                put("remetente_id", obterIdUnicoUsuario(context))
                put("remetente_nome", obterApelido(context))
                put("destinatario_id", destinatarioId)
                put("tipo", tipo)
                put("conteudo", conteudo)
            }

            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            conn.responseCode in 200..299
        } catch (_: Exception) {
            false
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    suspend fun sincronizarFeedSocial(context: Context, urlHub: String): JSONObject? = withContext(Dispatchers.IO) {
        val conn = runCatching {
            val meuId = obterIdUnicoUsuario(context)
            // O ID vem do cofre local e pode conter caracteres fora da URL (espaço,
            // acento): sem encode o HttpURLConnection lança e o feed nunca carrega.
            val idSeguro = runCatching { URLEncoder.encode(meuId, "UTF-8") }.getOrDefault(meuId)
            val endpoint = "${urlHub.trimEnd('/')}/social/feed/$idSeguro"
            (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 8000
                val token = obterTokenHubOpcional(context)
                if (token.isNotEmpty()) setRequestProperty("X-Copilot-Token", token)
            }
        }.getOrNull() ?: return@withContext null

        return@withContext try {
            if (conn.responseCode in 200..299) {
                val texto = conn.inputStream.bufferedReader().use { it.readText() }
                SafeReadingGuard.parseJsonSeguro(texto)
            } else null
        } catch (_: Exception) {
            null
        } finally {
            runCatching { conn.disconnect() }
        }
    }
}
