package com.seuprojeto.copilot.automation.engine

import android.content.Context
import android.content.Intent
import android.os.Environment
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

object UniversalArchiveAndFileOpener {

    private const val MAX_BYTES_EXTRACAO = 250L * 1024L * 1024L // 250 MB (proteção anti-ZipBomb)

    private val EXTENSOES_TEXTO_CODIGO = setOf(
        "txt", "md", "kt", "kts", "java", "py", "mq5", "mqh", "js", "ts", "tsx", "jsx",
        "json", "xml", "yaml", "yml", "csv", "html", "css", "sql", "sh", "ps1", "bat",
        "c", "cpp", "h", "hpp", "rs", "go", "cs", "ini", "cfg", "log", "properties"
    )

    private val EXTENSOES_ZIP_COMPATIVEL = setOf("zip", "jar", "apk", "epub", "aar")

    fun abrirOuExtrairArquivo(context: Context, caminhoOuNome: String, extrair: Boolean = true): String {
        val appCtx = context.applicationContext
        val arquivo = localizarArquivo(appCtx, caminhoOuNome)
            ?: return "⚠️ Arquivo não encontrado: '$caminhoOuNome'. Verifique o nome com /ls ou na pasta Downloads."

        val ext = arquivo.extension.lowercase(Locale.ROOT)
        CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Abrir Arquivo ($ext)", arquivo.name)

        return when {
            ext in EXTENSOES_ZIP_COMPATIVEL -> {
                if (extrair) extrairPacoteZip(appCtx, arquivo) else listarConteudoZip(arquivo)
            }
            ext == "gz" || ext == "tgz" -> extrairGzip(appCtx, arquivo)
            ext == "iso" -> inspecionarIsoEAbrirExterno(appCtx, arquivo)
            ext == "rar" || ext == "7z" -> abrirRarOu7z(appCtx, arquivo)
            ext in EXTENSOES_TEXTO_CODIGO -> {
                runCatching {
                    arquivo.bufferedReader(Charsets.UTF_8).useLines { seq ->
                        val amostra = seq.take(81).toList()
                        val temMais = amostra.size > 80
                        val preview = amostra.take(80).mapIndexed { i, l ->
                            "${(i + 1).toString().padStart(3, ' ')} | $l"
                        }.joinToString("\n")
                        val avisoCorte = if (temMais) "\n... (arquivo com mais de 80 linhas; use /ler ${arquivo.name} 81 200)" else ""
                        "📄 ${arquivo.name} (${arquivo.length() / 1024} KB):\n$preview$avisoCorte"
                    }
                }.getOrElse { "⚠️ Falha ao ler texto de '${arquivo.name}': ${it.message}" }
            }
            else -> abrirComAplicativoExterno(appCtx, arquivo)
        }
    }

    private fun localizarArquivo(context: Context, entrada: String): File? {
        val limpo = entrada.trim().removeSurrounding("\"")
        if (limpo.isEmpty()) return null

        val direto = File(limpo)
        if (direto.exists() && direto.isFile) return direto

        val workspace = File(context.filesDir, "copilot_workspace")
        val noWorkspace = File(workspace, limpo)
        if (noWorkspace.exists() && noWorkspace.isFile) return noWorkspace

        if (workspace.exists()) {
            val achadoWs = workspace.walkTopDown()
                .filter { it.isFile && !it.path.contains(".lixeira") }
                .firstOrNull { it.name.equals(limpo, ignoreCase = true) }
            if (achadoWs != null) return achadoWs
        }

        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val noDownloads = File(downloads, limpo)
        if (noDownloads.exists() && noDownloads.isFile) return noDownloads

        return null
    }

    private fun listarConteudoZip(arquivoZip: File): String {
        return try {
            val itens = mutableListOf<String>()
            ZipInputStream(BufferedInputStream(FileInputStream(arquivoZip))).use { zis ->
                var entry = zis.nextEntry
                while (entry != null && itens.size < 60) {
                    val kb = String.format(Locale.US, "%.1f", entry.size.coerceAtLeast(0L) / 1024.0)
                    itens.add(if (entry.isDirectory) "📁 ${entry.name}" else "📄 ${entry.name} ($kb KB)")
                    entry = zis.nextEntry
                }
            }
            if (itens.isEmpty()) "Pacote ${arquivoZip.name} está vazio."
            else "📦 Conteúdo de ${arquivoZip.name}:\n${itens.joinToString("\n")}"
        } catch (e: Exception) {
            "⚠️ Erro ao ler pacote ${arquivoZip.name}: ${e.message}"
        }
    }

    private fun extrairPacoteZip(context: Context, arquivoZip: File): String {
        return try {
            val pastaDestino = File(
                context.filesDir,
                "copilot_workspace/extraidos/${arquivoZip.nameWithoutExtension}"
            ).apply { mkdirs() }
            val destinoPrefixo = pastaDestino.canonicalPath + File.separator

            var arquivosExtraidos = 0
            var bytesTotais = 0L
            val buf = ByteArray(8192)

            ZipInputStream(BufferedInputStream(FileInputStream(arquivoZip))).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val novoArquivo = File(pastaDestino, entry.name)
                    val canon = novoArquivo.canonicalPath
                    if (canon != pastaDestino.canonicalPath && !canon.startsWith(destinoPrefixo)) {
                        throw SecurityException("Entrada ZIP fora do diretório permitido: ${entry.name}")
                    }
                    if (entry.isDirectory) {
                        novoArquivo.mkdirs()
                    } else {
                        novoArquivo.parentFile?.mkdirs()
                        FileOutputStream(novoArquivo).use { fos ->
                            while (true) {
                                val n = zis.read(buf)
                                if (n <= 0) break
                                bytesTotais += n
                                if (bytesTotais > MAX_BYTES_EXTRACAO) {
                                    throw SecurityException("Limite máximo de descompressão excedido (250 MB).")
                                }
                                fos.write(buf, 0, n)
                            }
                        }
                        arquivosExtraidos++
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            "✅ Extraído '${arquivoZip.name}' ($arquivosExtraidos arquivo(s), ${bytesTotais / 1024} KB) em:\n${pastaDestino.absolutePath}"
        } catch (e: Exception) {
            "⚠️ Falha ao extrair '${arquivoZip.name}': ${e.message}"
        }
    }

    private fun extrairGzip(context: Context, arquivoGz: File): String {
        return try {
            val pastaDestino = File(context.filesDir, "copilot_workspace/extraidos").apply { mkdirs() }
            val nomeSaida = arquivoGz.nameWithoutExtension.ifEmpty { "${arquivoGz.name}.out" }
            val arquivoSaida = File(pastaDestino, nomeSaida)
            var bytesTotais = 0L
            val buf = ByteArray(8192)

            GZIPInputStream(BufferedInputStream(FileInputStream(arquivoGz))).use { gis ->
                FileOutputStream(arquivoSaida).use { fos ->
                    while (true) {
                        val n = gis.read(buf)
                        if (n <= 0) break
                        bytesTotais += n
                        if (bytesTotais > MAX_BYTES_EXTRACAO) {
                            throw SecurityException("Limite máximo de descompressão excedido (250 MB).")
                        }
                        fos.write(buf, 0, n)
                    }
                }
            }
            "✅ Arquivo GZIP descompactado (${bytesTotais / 1024} KB) em:\n${arquivoSaida.absolutePath}"
        } catch (e: Exception) {
            "⚠️ Erro ao descompactar GZIP: ${e.message}"
        }
    }

    private fun inspecionarIsoEAbrirExterno(context: Context, arquivoIso: File): String {
        val mb = String.format(Locale.US, "%.2f", arquivoIso.length() / (1024.0 * 1024.0))
        var ehIsoValida = false
        try {
            FileInputStream(arquivoIso).use { fis ->
                if (fis.skip(0x8001L) == 0x8001L) {
                    val sig = ByteArray(5)
                    if (fis.read(sig) == 5 && String(sig, Charsets.US_ASCII) == "CD001") {
                        ehIsoValida = true
                    }
                }
            }
        } catch (_: Exception) {}

        val statusIso = if (ehIsoValida) "Imagem ISO-9660 válida ($mb MB)" else "Imagem de disco ($mb MB)"
        val resExterno = abrirComAplicativoExterno(context, arquivoIso, "application/x-iso9660-image")
        return "💿 $statusIso\n$resExterno"
    }

    private fun abrirRarOu7z(context: Context, arquivo: File): String {
        try {
            FileInputStream(arquivo).use { fis ->
                val header = ByteArray(4)
                if (fis.read(header) == 4 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte()) {
                    return extrairPacoteZip(context, arquivo)
                }
            }
        } catch (_: Exception) {}

        val mime = if (arquivo.extension.equals("rar", ignoreCase = true)) {
            "application/x-rar-compressed"
        } else {
            "application/x-7z-compressed"
        }
        return abrirComAplicativoExterno(context, arquivo, mime)
    }

    fun abrirComAplicativoExterno(context: Context, arquivo: File, mimeForcado: String? = null): String {
        val appCtx = context.applicationContext
        return try {
            val authority = "${appCtx.packageName}.fileprovider"
            val arquivoParaUri = runCatching {
                FileProvider.getUriForFile(appCtx, authority, arquivo)
                arquivo
            }.getOrElse {
                val pastaTmp = File(appCtx.cacheDir, "open_external_tmp").apply { mkdirs() }
                val copia = File(pastaTmp, arquivo.name)
                arquivo.copyTo(copia, overwrite = true)
                copia
            }
            val uri = FileProvider.getUriForFile(appCtx, authority, arquivoParaUri)
            val mime = mimeForcado ?: MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(arquivo.extension.lowercase(Locale.ROOT)) ?: "*/*"
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            appCtx.startActivity(Intent.createChooser(intent, "Abrir ${arquivo.name}").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "📂 Abrindo '${arquivo.name}' (${arquivo.absolutePath}) no visualizador do Android."
        } catch (_: Exception) {
            "ℹ️ Arquivo localizado em: ${arquivo.absolutePath} (nenhum app externo associado para .${arquivo.extension})."
        }
    }
}
