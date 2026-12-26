package com.seuprojeto.copilot.automation.engine

import android.content.Context
import android.util.Base64
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object GitHubApiDirectEngine {

    private const val PREFS_MODELOS = "copilot_free_models_2026"
    private const val TIMEOUT_CONEXAO_MS = 12_000
    private const val TIMEOUT_LEITURA_MS = 25_000

    private fun obterTokenGitHub(context: Context): String {
        val sp = context.applicationContext.getSharedPreferences(PREFS_MODELOS, Context.MODE_PRIVATE)
        return sp.getString("key_github", "")?.trim().orEmpty()
            .ifEmpty { sp.getString("key_github_classic", "")?.trim().orEmpty() }
    }

    suspend fun commitEPushArquivoReal(
        context: Context,
        ownerRepo: String,
        caminhoNoRepo: String,
        conteudoArquivo: String,
        mensagemCommit: String,
        branch: String = "main"
    ): Result<String> = withContext(Dispatchers.IO) {
        val token = obterTokenGitHub(context)
        if (token.isBlank()) {
            return@withContext Result.failure(Exception("Token GitHub não configurado. Use /key github <seu_token>."))
        }

        val repoLimpo = ownerRepo.trim().trim('/')
        val caminhoLimpo = caminhoNoRepo.replace('\\', '/').trim().trimStart('/')
        val branchLimpa = branch.trim().ifEmpty { "main" }
        if (repoLimpo.isEmpty() || !repoLimpo.contains("/")) {
            return@withContext Result.failure(Exception("Repositório inválido: '$ownerRepo'. Use o formato usuario/repositorio."))
        }
        if (caminhoLimpo.isEmpty() || caminhoLimpo.contains("..")) {
            return@withContext Result.failure(Exception("Caminho de arquivo inválido no repositório: '$caminhoNoRepo'."))
        }

        val encodedPath = caminhoLimpo.split("/")
            .filter { it.isNotBlank() }
            .joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
        val apiUrl = "https://api.github.com/repos/$repoLimpo/contents/$encodedPath"

        var shaExistente: String? = null
        var getConn: HttpURLConnection? = null
        try {
            val refEnc = URLEncoder.encode(branchLimpa, "UTF-8")
            getConn = (URL("$apiUrl?ref=$refEnc").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_CONEXAO_MS
                readTimeout = TIMEOUT_LEITURA_MS
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                setRequestProperty("User-Agent", "CopilotUltra3D/13.0")
            }
            when (val codeGet = getConn.responseCode) {
                200 -> {
                    val raw = getConn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val existingJson = SafeReadingGuard.parseJsonSeguro(raw)
                    shaExistente = existingJson?.optString("sha", "")?.takeIf { it.isNotBlank() }
                }
                401, 403 -> {
                    return@withContext Result.failure(Exception("Token GitHub sem permissão de acesso ou expirado (HTTP $codeGet)."))
                }
                404 -> shaExistente = null
                else -> {
                    // arquivo pode não existir ou API retornou outro status; tenta PUT sem SHA
                    shaExistente = null
                }
            }
        } catch (e: Exception) {
            return@withContext Result.failure(Exception("Erro ao verificar arquivo no GitHub: ${e.message}"))
        } finally {
            runCatching { getConn?.disconnect() }
        }

        var putConn: HttpURLConnection? = null
        return@withContext try {
            putConn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "PUT"
                doOutput = true
                connectTimeout = TIMEOUT_CONEXAO_MS
                readTimeout = TIMEOUT_LEITURA_MS
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("User-Agent", "CopilotUltra3D/13.0")
            }

            val base64Content = Base64.encodeToString(conteudoArquivo.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            val body = JSONObject().apply {
                put("message", mensagemCommit.trim().ifEmpty { "update: $caminhoLimpo" })
                put("content", base64Content)
                put("branch", branchLimpa)
                if (!shaExistente.isNullOrBlank()) put("sha", shaExistente)
            }
            putConn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }

            val codePut = putConn.responseCode
            if (codePut in 200..201) {
                val rawResp = putConn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val respJson = SafeReadingGuard.parseJsonSeguro(rawResp)
                val commitSha = respJson?.optJSONObject("commit")?.optString("sha", "")?.take(7)?.ifBlank { "ok" } ?: "ok"
                CentralEventHub.registrar(CategoriaEvento.SISTEMA, "GitHub Push ($commitSha)", "$repoLimpo → $caminhoLimpo")
                Result.success("✅ Commit & Push concluídos ($commitSha) em $branchLimpa → $caminhoLimpo")
            } else {
                val errRaw = putConn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                val msgErro = SafeReadingGuard.parseJsonSeguro(errRaw)?.optString("message", errRaw).orEmpty().ifBlank { "HTTP $codePut" }
                Result.failure(Exception("Falha no push (HTTP $codePut): ${msgErro.take(240)}"))
            }
        } catch (e: Exception) {
            Result.failure(Exception("Erro de rede no push GitHub: ${e.message}"))
        } finally {
            runCatching { putConn?.disconnect() }
        }
    }
}
