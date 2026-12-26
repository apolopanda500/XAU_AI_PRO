package com.seuprojeto.copilot.automation.engine

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.util.Locale

data class AnexoImportado(
    val nomeArquivo: String,
    val mimeType: String,
    val arquivoLocal: File,
    val resumoContextoIa: String
)

/**
 * Importação/anexo universal (10/10):
 * - Leitura limitada em RAM (zero OutOfMemoryError em arquivos grandes)
 * - Extração real de metadados para PDF, Imagem, Áudio e Vídeo
 * - Valida bytes gravados antes de confirmar o anexo
 */
object UniversalAttachmentAndAiBridge {

    private const val MAX_BYTES_ANEXO = 150L * 1024L * 1024L
    private const val MAX_CHARS_PREVIEW = 3500

    @Volatile
    private var anexoPendenteAtual: AnexoImportado? = null

    fun obterAnexoPendente(): AnexoImportado? = anexoPendenteAtual

    fun limparAnexoPendente(apagarArquivo: Boolean = false) {
        val atual = anexoPendenteAtual
        anexoPendenteAtual = null
        if (apagarArquivo && atual != null) {
            runCatching { atual.arquivoLocal.delete() }
        }
    }

    fun importarUriSelecionada(context: Context, uri: Uri): AnexoImportado? {
        val appCtx = context.applicationContext
        return try {
            val cr = appCtx.contentResolver
            val mime = cr.getType(uri) ?: "application/octet-stream"
            var nomeOriginal = "anexo_${System.currentTimeMillis()}"

            cr.query(uri, null, null, null, null)?.use { cursor ->
                val idxNome = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idxNome >= 0 && cursor.moveToFirst()) {
                    nomeOriginal = cursor.getString(idxNome) ?: nomeOriginal
                }
            }

            val pastaAnexos = File(appCtx.filesDir, "copilot_workspace/anexos").apply { mkdirs() }
            val nomeSeguro = nomeOriginal.replace(Regex("[^a-zA-Z0-9._-]"), "_").trim('.').ifBlank { "anexo" }
            val destino = File(pastaAnexos, nomeSeguro)

            val input = cr.openInputStream(uri) ?: return null
            var bytesCopiados = 0L
            input.use { entrada ->
                FileOutputStream(destino).use { output ->
                    val buf = ByteArray(8192)
                    while (true) {
                        val n = entrada.read(buf)
                        if (n <= 0) break
                        bytesCopiados += n
                        if (bytesCopiados > MAX_BYTES_ANEXO) {
                            output.close()
                            runCatching { destino.delete() }
                            return null
                        }
                        output.write(buf, 0, n)
                    }
                }
            }

            if (!destino.exists() || destino.length() <= 0L) {
                runCatching { destino.delete() }
                return null
            }

            val ext = destino.extension.lowercase(Locale.ROOT)
            val isTextoOuCodigo = mime.startsWith("text/") || ext in setOf(
                "txt", "md", "kt", "kts", "java", "py", "mq5", "mqh", "js", "ts", "tsx", "jsx",
                "json", "xml", "csv", "html", "css", "sql", "sh", "ps1", "yaml", "yml", "gradle", "properties"
            )

            val resumo = if (isTextoOuCodigo) {
                val trecho = lerPreviewTextoSeguro(destino, MAX_CHARS_PREVIEW)
                "Arquivo de texto/código '${destino.name}' (${destino.length()} bytes):\n```\n$trecho\n```"
            } else {
                val detalheMidia = inspecionarMetadadosAnexo(destino, mime, ext)
                "$detalheMidia '${destino.name}' (${(destino.length() / 1024L).coerceAtLeast(1L)} KB, mime=$mime) salvo em ${destino.absolutePath}."
            }

            val anexo = AnexoImportado(destino.name, mime, destino, resumo)
            anexoPendenteAtual = anexo
            runCatching { CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Anexo importado", "${destino.name} ($mime)") }
            anexo
        } catch (_: Exception) {
            null
        }
    }

    private fun lerPreviewTextoSeguro(arquivo: File, maxChars: Int): String {
        return runCatching {
            InputStreamReader(arquivo.inputStream(), Charsets.UTF_8).use { reader ->
                val buf = CharArray(maxChars)
                val lidos = reader.read(buf, 0, maxChars)
                if (lidos <= 0) "(arquivo vazio)" else String(buf, 0, lidos)
            }
        }.getOrDefault("(não foi possível ler como texto)")
    }

    private fun inspecionarMetadadosAnexo(arquivo: File, mime: String, ext: String): String {
        return when {
            mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "bmp") -> {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(arquivo.absolutePath, opts)
                if (opts.outWidth > 0 && opts.outHeight > 0) "Imagem (${opts.outWidth}x${opts.outHeight} px)" else "Imagem"
            }
            ext == "pdf" || mime == "application/pdf" -> {
                val paginas = runCatching {
                    ParcelFileDescriptor.open(arquivo, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                        val r = PdfRenderer(pfd)
                        try { r.pageCount } finally { runCatching { r.close() } }
                    }
                }.getOrDefault(0)
                if (paginas > 0) "Documento PDF ($paginas página(s))" else "Documento PDF"
            }
            mime.startsWith("audio/") || ext in setOf("mp3", "wav", "ogg", "m4a", "aac", "flac") -> {
                val mmr = MediaMetadataRetriever()
                try {
                    mmr.setDataSource(arquivo.absolutePath)
                    val segs = (mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) / 1000L
                    if (segs > 0) "Áudio (${segs}s)" else "Áudio"
                } catch (_: Exception) {
                    "Áudio"
                } finally {
                    runCatching { mmr.release() }
                }
            }
            mime.startsWith("video/") || ext in setOf("mp4", "mkv", "mov", "webm", "avi") -> {
                val mmr = MediaMetadataRetriever()
                try {
                    mmr.setDataSource(arquivo.absolutePath)
                    val segs = (mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) / 1000L
                    if (segs > 0) "Vídeo (${segs}s)" else "Vídeo"
                } catch (_: Exception) {
                    "Vídeo"
                } finally {
                    runCatching { mmr.release() }
                }
            }
            ext in setOf("zip", "rar", "7z", "gz") -> "Arquivo compactado"
            else -> "Arquivo ($ext)"
        }
    }

    suspend fun processarEntradaComAnexoEAcao(
        context: Context,
        mensagemUsuario: String,
        executarAcaoLocal: suspend (String) -> String?
    ): String {
        val appCtx = context.applicationContext
        val anexo = anexoPendenteAtual
        anexoPendenteAtual = null

        val textoLimpo = mensagemUsuario.trim()
        if (textoLimpo.isEmpty() && anexo == null) {
            return "Digite uma pergunta, comando ou toque em 📎 para anexar um arquivo, imagem ou áudio."
        }

        if (anexo == null && textoLimpo.isNotEmpty()) {
            val resultadoLocal = executarAcaoLocal(textoLimpo)
            if (!resultadoLocal.isNullOrBlank()) return resultadoLocal
        }

        val promptFinal = buildString {
            if (anexo != null) {
                appendLine("[ANEXO ENVIADO PELO USUÁRIO]")
                appendLine(anexo.resumoContextoIa)
                appendLine()
            }
            append(textoLimpo.ifEmpty { "Analise este arquivo anexado, descreva o conteúdo e sugira o que posso fazer com ele." })
        }

        return GeminiBrainCloneEngine.pensarEResponderGratis(
            context = appCtx,
            perguntaUsuario = promptFinal,
            historicoContexto = "",
            systemPromptExtra = ""
        )
    }
}
