package com.seuprojeto.copilot.automation.engine

import android.content.Context
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * Gerente universal de persistência de arquivos gerados pelo Copilot (10/10).
 *
 * - Garante gravação verificada no dispositivo (sem falsos positivos).
 * - Integra push real via GitHubApiDirectEngine e upload HTTP com disconnect garantido.
 */
object UniversalFilePersistenceManager {

    enum class TipoArquivo { IMAGEM, VIDEO, DOCUMENTO, AUDIO, PROJETO, OUTRO }

    /** Caminho base para arquivos do app (sempre existe, sem permissão). */
    fun pastaApp(context: Context, tipo: TipoArquivo): File {
        val appCtx = context.applicationContext
        val base = appCtx.getExternalFilesDir(null) ?: appCtx.filesDir
        val subpasta = when (tipo) {
            TipoArquivo.IMAGEM -> "Pictures/CopilotStudio"
            TipoArquivo.VIDEO -> "Movies/CopilotStudio"
            TipoArquivo.DOCUMENTO -> "Documents/CopilotDocs"
            TipoArquivo.AUDIO -> "Music/CopilotAudio"
            TipoArquivo.PROJETO -> "copilot_workspace"
            TipoArquivo.OUTRO -> "CopilotFiles"
        }
        return File(base, subpasta).apply { mkdirs() }
    }

    /** Salva bytes em arquivo local, retornando o File real (ou null se falhar). */
    fun salvarLocalmente(
        context: Context,
        bytes: ByteArray,
        nome: String,
        tipo: TipoArquivo = TipoArquivo.OUTRO
    ): File? {
        if (bytes.isEmpty()) return null
        val nomeSeguro = nome.replace(Regex("[^a-zA-Z0-9._-]"), "_").trim('.').ifBlank { "arquivo" }
        val pasta = pastaApp(context, tipo)
        val destino = File(pasta, nomeSeguro)
        return try {
            destino.parentFile?.mkdirs()
            FileOutputStream(destino).use { it.write(bytes) }
            if (destino.exists() && destino.length() > 0L) destino else null
        } catch (_: Exception) {
            null
        }
    }

    /** Verifica se um arquivo existe e tem conteúdo. */
    fun verificarArquivo(file: File?): Boolean =
        file != null && file.exists() && file.isFile && file.length() > 0L

    /** Registra no hub de eventos que um arquivo foi criado. */
    fun registrarCriacao(context: Context, file: File, tipo: TipoArquivo) {
        runCatching {
            CentralEventHub.registrar(
                CategoriaEvento.IA_VOZ,
                "Arquivo Criado",
                "${tipo.name}: ${file.absolutePath} (${file.length()} bytes)"
            )
        }
    }

    /**
     * Garante que um arquivo gerado exista de verdade.
     * Procura também na pasta padrão do tipo antes de desistir.
     */
    fun garantirArquivo(context: Context, arquivo: File?, tipo: TipoArquivo, nomeFallback: String): File? {
        if (verificarArquivo(arquivo)) return arquivo
        val nomeSeguro = nomeFallback.replace(Regex("[^a-zA-Z0-9._-]"), "_").trim('.').ifBlank { "fallback_file" }
        val candidatoPadrao = File(pastaApp(context, tipo), nomeSeguro)
        if (verificarArquivo(candidatoPadrao)) return candidatoPadrao
        return null
    }

    /**
     * Envia arquivo para GitHub (via GitHubApiDirectEngine) ou URL HTTP fornecida pelo usuário.
     */
    suspend fun salvarNaNuvem(
        context: Context,
        arquivo: File,
        destino: String
    ): String = withContext(Dispatchers.IO) {
        if (!verificarArquivo(arquivo)) return@withContext "Arquivo inválido para upload."
        val appCtx = context.applicationContext
        val destTrim = destino.trim()
        val low = destTrim.lowercase(Locale.ROOT)

        return@withContext when {
            low.startsWith("github") -> {
                val spDev = appCtx.getSharedPreferences("copilot_dev_studio_prefs", Context.MODE_PRIVATE)
                val repoInformado = destTrim.substringAfter(" ", "").trim()
                val repoFinal = repoInformado.ifBlank { spDev.getString("ultimo_repo_github", "")?.trim().orEmpty() }
                if (repoFinal.isBlank() || !repoFinal.contains("/")) {
                    return@withContext "Informe o repositório: /upload ${arquivo.name} github usuario/repositorio"
                }
                val conteudo = runCatching { arquivo.readText(Charsets.UTF_8) }.getOrNull()
                    ?: return@withContext "Arquivo binário não suportado neste endpoint de texto."
                GitHubApiDirectEngine.commitEPushArquivoReal(
                    context = appCtx,
                    ownerRepo = repoFinal,
                    caminhoNoRepo = "copilot_exports/${arquivo.name}",
                    conteudoArquivo = conteudo,
                    mensagemCommit = "chore: exporta ${arquivo.name} via Copilot"
                ).fold(
                    onSuccess = { it },
                    onFailure = { "⚠️ ${it.message}. Arquivo mantido localmente em ${arquivo.absolutePath}" }
                )
            }
            low.startsWith("http://") || low.startsWith("https://") -> {
                val conn = runCatching {
                    (URL(destTrim).openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        doOutput = true
                        connectTimeout = 15_000
                        readTimeout = 30_000
                        setRequestProperty("User-Agent", "CopilotUltra3D-Forge/13.0")
                        setRequestProperty("Content-Type", "application/octet-stream")
                        setRequestProperty("X-File-Name", arquivo.name)
                    }
                }.getOrNull() ?: return@withContext "URL inválida. Arquivo mantido localmente."

                try {
                    conn.outputStream.use { out ->
                        arquivo.inputStream().use { it.copyTo(out) }
                    }
                    val code = conn.responseCode
                    if (code in 200..299) "✅ Upload para site concluído (HTTP $code)."
                    else "⚠️ Falha no upload para site (HTTP $code). Arquivo mantido localmente."
                } catch (e: Exception) {
                    "⚠️ Erro no upload para site: ${e.message?.take(120)}. Arquivo mantido localmente."
                } finally {
                    runCatching { conn.disconnect() }
                }
            }
            else -> "Destino não reconhecido. Arquivo mantido apenas localmente: ${arquivo.absolutePath}"
        }
    }
}
