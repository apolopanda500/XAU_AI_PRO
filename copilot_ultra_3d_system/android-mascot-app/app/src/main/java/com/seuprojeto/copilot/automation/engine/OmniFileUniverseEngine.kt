package com.seuprojeto.copilot.automation.engine

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import java.io.File
import java.util.Locale

enum class CategoriaArquivoUniverso(val rotulo: String) {
    SOCIAL_MIDIA_4K("Social & Mídia (HD/4K/Áudio)"),
    MERCADO_MT5("Mercado & Trading (MQL5)"),
    CODING_FERRAMENTAS("Código, Scripts & Ferramentas"),
    SISTEMAS_ANDROID_WIN("Sistemas & Pacotes (Android/Windows)"),
    DOCUMENTOS_EXEC("Documentos & Planilhas"),
    ARQUIVO_GERAL("Arquivo Binário / Geral")
}

object OmniFileUniverseEngine {

    private val EXT_MIDIA = setOf("mp4", "mkv", "mov", "avi", "webm", "mp3", "wav", "flac", "aac", "ogg", "m4a", "jpg", "jpeg", "png", "webp", "gif", "bmp", "svg")
    private val EXT_MERCADO = setOf("mq5", "mq4", "mqh", "ex5", "ex4", "set", "tpl", "chr", "hst", "fxt")
    private val EXT_CODING = setOf("kt", "kts", "java", "py", "js", "ts", "tsx", "jsx", "c", "cpp", "h", "hpp", "rs", "go", "cs", "php", "rb", "lua", "sql", "html", "css", "scss", "json", "xml", "yaml", "yml", "toml", "sh", "ps1", "bat", "cmd")
    private val EXT_SISTEMAS = setOf("apk", "aab", "xapk", "exe", "msi", "dll", "so", "iso", "img", "dmg", "zip", "rar", "7z", "tar", "gz", "tgz", "jar", "deb", "rpm")
    private val EXT_DOCS = setOf("pdf", "doc", "docx", "xls", "xlsx", "csv", "ppt", "pptx", "odt", "ods", "md", "txt", "rtf", "epub")

    fun classificarCategoria(extensao: String): CategoriaArquivoUniverso {
        val ext = extensao.lowercase(Locale.US).trimStart('.')
        return when {
            ext in EXT_MIDIA -> CategoriaArquivoUniverso.SOCIAL_MIDIA_4K
            ext in EXT_MERCADO -> CategoriaArquivoUniverso.MERCADO_MT5
            ext in EXT_CODING -> CategoriaArquivoUniverso.CODING_FERRAMENTAS
            ext in EXT_SISTEMAS -> CategoriaArquivoUniverso.SISTEMAS_ANDROID_WIN
            ext in EXT_DOCS -> CategoriaArquivoUniverso.DOCUMENTOS_EXEC
            else -> CategoriaArquivoUniverso.ARQUIVO_GERAL
        }
    }

    fun processarArquivoUniversal(
        context: Context,
        caminhoOuNome: String,
        compartilharSocial: Boolean = false
    ): String {
        val appCtx = context.applicationContext
        val arquivo = localizarArquivoGlobal(appCtx, caminhoOuNome)
            ?: return "⚠️ Arquivo '$caminhoOuNome' não encontrado no workspace nem nas pastas públicas (Downloads, Pictures, Movies, Music)."

        val ext = arquivo.extension.lowercase(Locale.US)
        val categoria = classificarCategoria(ext)
        val tamanhoFormatado = formatarTamanho(arquivo.length())

        CentralEventHub.registrar(
            CategoriaEvento.SISTEMA,
            "OmniFile (${categoria.rotulo})",
            "${arquivo.name} ($tamanhoFormatado)"
        )

        if (compartilharSocial) {
            return compartilharArquivoViaSheet(appCtx, arquivo)
        }

        if (ext in setOf("zip", "jar", "apk", "epub", "rar", "7z", "iso", "gz", "tgz")) {
            return UniversalArchiveAndFileOpener.abrirOuExtrairArquivo(appCtx, arquivo.absolutePath, extrair = (ext == "zip" || ext == "gz"))
        }

        val diagnosticoExtra = when (ext) {
            "pdf" -> inspecionarPdfNativo(arquivo)
            "mp4", "mkv", "mov", "webm", "avi" -> inspecionarVideoHd4k(arquivo)
            "mp3", "wav", "flac", "ogg", "m4a", "aac" -> inspecionarAudio(arquivo)
            "jpg", "jpeg", "png", "webp", "bmp" -> inspecionarImagemHd4k(arquivo)
            "set", "mq5", "mq4", "mqh" -> inspecionarArquivoMercado(arquivo)
            in EXT_CODING, "md", "txt", "csv", "log" -> {
                return UniversalArchiveAndFileOpener.abrirOuExtrairArquivo(appCtx, arquivo.absolutePath, extrair = false)
            }
            else -> "Formato: .${ext.uppercase(Locale.US)} · Categoria: ${categoria.rotulo}"
        }

        val acaoAbertura = UniversalArchiveAndFileOpener.abrirComAplicativoExterno(appCtx, arquivo)
        return "📂 ${arquivo.name} ($tamanhoFormatado)\n$diagnosticoExtra\n$acaoAbertura"
    }

    fun localizarArquivoGlobal(context: Context, nomeOuCaminho: String): File? {
        val limpo = nomeOuCaminho.trim().removeSurrounding("\"")
        if (limpo.isEmpty()) return null

        val direto = File(limpo)
        if (direto.exists() && direto.isFile) return direto

        val raizesBusca = listOfNotNull(
            File(context.filesDir, "copilot_workspace"),
            context.getExternalFilesDir(null),
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
        )

        for (raiz in raizesBusca) {
            if (!raiz.exists()) continue
            val exato = File(raiz, limpo)
            if (exato.exists() && exato.isFile) return exato

            val achado = raiz.walkTopDown().maxDepth(3).firstOrNull {
                it.isFile && (it.name.equals(limpo, ignoreCase = true) || it.nameWithoutExtension.equals(limpo, ignoreCase = true))
            }
            if (achado != null) return achado
        }
        return null
    }

    private fun inspecionarPdfNativo(pdf: File): String {
        return try {
            ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                val renderer = PdfRenderer(pfd)
                try {
                    val paginas = renderer.pageCount
                    "📑 Documento PDF válido · $paginas página(s)."
                } finally {
                    runCatching { renderer.close() }
                }
            }
        } catch (_: Exception) {
            "📑 Documento PDF (${formatarTamanho(pdf.length())})."
        }
    }

    private fun inspecionarVideoHd4k(video: File): String {
        val mmr = MediaMetadataRetriever()
        return try {
            mmr.setDataSource(video.absolutePath)
            val w = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val h = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val durMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val seloQualidade = when {
                maxOf(w, h) >= 3840 -> "4K Ultra HD"
                maxOf(w, h) >= 1920 -> "Full HD 1080p"
                maxOf(w, h) >= 1280 -> "HD 720p"
                else -> "SD"
            }
            "🎬 Vídeo $seloQualidade (${w}x${h}) · Duração: ${durMs / 1000}s."
        } catch (_: Exception) {
            "🎬 Arquivo de vídeo (${formatarTamanho(video.length())})."
        } finally {
            try { mmr.release() } catch (_: Exception) {}
        }
    }

    private fun inspecionarAudio(audio: File): String {
        val mmr = MediaMetadataRetriever()
        return try {
            mmr.setDataSource(audio.absolutePath)
            val durMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val bitrate = (mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull() ?: 0L) / 1000L
            "🎵 Áudio · Duração: ${durMs / 1000}s · Bitrate: ${bitrate} kbps."
        } catch (_: Exception) {
            "🎵 Arquivo de áudio (${formatarTamanho(audio.length())})."
        } finally {
            try { mmr.release() } catch (_: Exception) {}
        }
    }

    private fun inspecionarImagemHd4k(img: File): String {
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(img.absolutePath, opts)
            val w = opts.outWidth
            val h = opts.outHeight
            val selo = if (maxOf(w, h) >= 3840) "4K UHD" else if (maxOf(w, h) >= 1920) "Full HD" else "Imagem"
            "🖼️ $selo (${w}x${h} px)."
        } catch (_: Exception) {
            "🖼️ Imagem (${formatarTamanho(img.length())})."
        }
    }

    private fun inspecionarArquivoMercado(arq: File): String {
        return runCatching {
            arq.bufferedReader(Charsets.UTF_8).useLines { seq ->
                val amostra = seq.take(500).toList()
                val inputs = amostra.count { it.contains("input ") || it.contains("=") }
                val sufixo = if (amostra.size >= 500) "+" else ""
                "📈 Arquivo MetaTrader/Mercado (.${arq.extension.uppercase(Locale.US)}) · ${amostra.size}$sufixo linhas · ~$inputs parâmetros."
            }
        }.getOrElse {
            "📈 Arquivo MetaTrader/Mercado (.${arq.extension.uppercase(Locale.US)}) · ${formatarTamanho(arq.length())}."
        }
    }

    fun compartilharArquivoViaSheet(context: Context, arquivo: File): String {
        val appCtx = context.applicationContext
        val authority = "${appCtx.packageName}.fileprovider"
        return try {
            // FileProvider só serve roots internos; mídia pública (Downloads/Pictures/etc.) é espelhada no cache.
            val arquivoParaUri = runCatching {
                FileProvider.getUriForFile(appCtx, authority, arquivo)
                arquivo
            }.getOrElse {
                val pastaShare = File(appCtx.cacheDir, "share_tmp").apply { mkdirs() }
                val copia = File(pastaShare, arquivo.name)
                val mesmaOrigem = runCatching { arquivo.canonicalFile == copia.canonicalFile }.getOrDefault(false)
                if (!mesmaOrigem) arquivo.copyTo(copia, overwrite = true)
                if (mesmaOrigem) arquivo else copia
            }
            val uri = FileProvider.getUriForFile(appCtx, authority, arquivoParaUri)
            val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(arquivo.extension.lowercase(Locale.US)) ?: "*/*"
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(sendIntent, "Compartilhar ${arquivo.name}").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appCtx.startActivity(chooser)
            "📤 Compartilhando '${arquivo.name}' (${arquivo.absolutePath})..."
        } catch (e: Exception) {
            "⚠️ Não foi possível abrir compartilhamento: ${e.message}"
        }
    }

    private fun formatarTamanho(bytes: Long): String {
        return when {
            bytes >= 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
            bytes >= 1024L * 1024L -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
            bytes >= 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            else -> "$bytes B"
        }
    }
}
