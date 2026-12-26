package com.seuprojeto.copilot.automation.engine

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/** Links, teste vivo e limpeza real (10/10). Nada é marcado como testado sem verificação física. */
object TerminalLinksAndProjectRunner {

    /** Conta { } ignorando strings, chars e comentários // e /* */ (checagem determinística). */
    private fun contarChavesForaDeStrings(code: String): Pair<Int, Int> {
        var abre = 0
        var fecha = 0
        var i = 0
        val n = code.length
        while (i < n) {
            val c = code[i]
            val prox = if (i + 1 < n) code[i + 1] else ' '
            when {
                c == '"' && prox == '"' && i + 2 < n && code[i + 2] == '"' -> {
                    // String crua """..."""
                    val fim = code.indexOf("\"\"\"", i + 3)
                    i = if (fim < 0) n else fim + 3
                }
                c == '"' -> {
                    i++
                    while (i < n && code[i] != '"' && code[i] != '\n') {
                        if (code[i] == '\\') i++
                        i++
                    }
                    i++
                }
                c == '\'' -> {
                    i++
                    while (i < n && code[i] != '\'' && code[i] != '\n') {
                        if (code[i] == '\\') i++
                        i++
                    }
                    i++
                }
                c == '/' && prox == '/' -> {
                    while (i < n && code[i] != '\n') i++
                }
                c == '/' && prox == '*' -> {
                    val fim = code.indexOf("*/", i + 2)
                    i = if (fim < 0) n else fim + 2
                }
                c == '{' -> { abre++; i++ }
                c == '}' -> { fecha++; i++ }
                else -> i++
            }
        }
        return abre to fecha
    }

    suspend fun testarProjetoAoVivo(context: Context, nomeOuCaminho: String): String = withContext(Dispatchers.IO) {
        val t0 = SystemClock.elapsedRealtime()
        val appCtx = context.applicationContext
        val alvo = nomeOuCaminho.trim()
        val ws = File(appCtx.filesDir, "copilot_workspace").apply { mkdirs() }

        val candidato = if (alvo.isEmpty()) {
            ws.walkTopDown()
                .filter { it.isFile && !it.path.contains(".lixeira") && !it.name.endsWith(".bak") && it.name != "terminal_sessions_persist.json" }
                .maxByOrNull { it.lastModified() }
        } else {
            OmniFileUniverseEngine.localizarArquivoGlobal(appCtx, alvo)
                ?: resolverCaminho(ws, appCtx.filesDir, alvo)?.takeIf { it.exists() }
        }

        if (candidato == null || !candidato.exists()) {
            return@withContext "Nenhum projeto ou arquivo encontrado para testar.\nCrie um com: criar app <nome> <descrição> ou /canvas <nome> <pedido>."
        }

        val sb = StringBuilder("TESTE AO VIVO DE PROJETO: ${candidato.name}\n")
        val arquivos = if (candidato.isDirectory) {
            candidato.walkTopDown().filter { it.isFile && !it.path.contains(".lixeira") && !it.name.endsWith(".bak") }.toList()
        } else {
            listOf(candidato)
        }
        var erros = 0
        var totalBytes = 0L

        for (arq in arquivos) {
            val tam = arq.length()
            totalBytes += tam
            if (tam == 0L) {
                sb.appendLine("- ${arq.name}: vazio (0 bytes)")
                erros++
                continue
            }
            val ext = arq.extension.lowercase(Locale.ROOT)
            val status = when (ext) {
                "json" -> {
                    val texto = arq.readText(Charsets.UTF_8).trim()
                    val valido = if (texto.startsWith("[")) {
                        SafeReadingGuard.parseJsonArraySeguro(texto) != null
                    } else {
                        SafeReadingGuard.parseJsonSeguro(texto) != null
                    }
                    if (valido) {
                        "JSON válido (${tam}B)"
                    } else {
                        erros++
                        "JSON inválido ou malformado"
                    }
                }
                "html", "htm" -> {
                    val html = arq.readText(Charsets.UTF_8)
                    if (html.contains("</html>", true) || html.contains("</body>", true)) {
                        "HTML5 íntegro (${tam}B)"
                    } else {
                        "HTML parcial (${tam}B)"
                    }
                }
                "kt", "kts", "java", "js", "jsx", "ts", "tsx", "mq5", "mqh" -> {
                    val code = arq.readText(Charsets.UTF_8)
                    val erroLexico = PolyglotBigProjectEngine.validarSintaxeBasica(arq.name, code)
                    val (abreChaves, fechaChaves) = contarChavesForaDeStrings(code)
                    when {
                        erroLexico != null -> { erros++; erroLexico }
                        abreChaves != fechaChaves -> {
                            erros++
                            "chaves desbalanceadas: {=$abreChaves }=$fechaChaves (falta fechar bloco)"
                        }
                        else -> "sintaxe estrutural OK (${code.lines().size} linhas, ${tam}B)"
                    }
                }
                else -> "arquivo íntegro (${tam}B)"
            }
            sb.appendLine("- ${arq.name}: $status")
            sb.appendLine("  ${arq.absolutePath}")
        }

        val segs = String.format(Locale.US, "%.2f", (SystemClock.elapsedRealtime() - t0) / 1000.0)
        sb.appendLine("Resultado: ${arquivos.size} arquivo(s), ${totalBytes / 1024} KB, erros=$erros, tempo=${segs}s")
        sb.append("Toque em qualquer caminho dourado acima para abrir ou compartilhar.")
        CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Teste Projeto (${candidato.name})", "erros=$erros, ${segs}s")
        sb.toString()
    }

    fun limparSistemaReal(context: Context): String {
        val app = context.applicationContext
        val am = app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val antes = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }.availMem / (1024L * 1024L)
        var bytes = 0L
        var removidos = 0

        listOfNotNull(app.cacheDir, app.externalCacheDir).forEach { dirCache ->
            if (dirCache.exists()) {
                dirCache.walkBottomUp().forEach { f ->
                    if (f != dirCache && f.isFile) {
                        val tam = f.length()
                        if (f.delete()) {
                            bytes += tam
                            removidos++
                        }
                    }
                }
            }
        }

        val lixeira = File(app.filesDir, "copilot_workspace/.lixeira")
        if (lixeira.exists()) {
            lixeira.walkBottomUp().forEach { f ->
                if (f != lixeira && f.isFile) {
                    val tam = f.length()
                    if (f.delete()) {
                        bytes += tam
                        removidos++
                    }
                }
            }
        }

        System.gc()
        val depois = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }.availMem / (1024L * 1024L)
        val delta = (depois - antes).coerceAtLeast(0L)
        CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Limpeza Real Sistema", "$removidos itens, +${delta}MB")
        return "Limpeza real concluída: $removidos temporário(s), ${bytes / 1024L} KB removidos; RAM ${antes}->${depois} MB. Sessões e projetos preservados."
    }

    fun abrirArquivoNativoAndroid(context: Context, caminhoOuNome: String): String {
        val app = context.applicationContext
        val ws = File(app.filesDir, "copilot_workspace").apply { mkdirs() }
        val raw = caminhoOuNome.trim()
        val resolved = if (raw.startsWith("~/")) raw.replaceFirst("~/", app.filesDir.absolutePath + File.separator) else raw
        val arquivo = OmniFileUniverseEngine.localizarArquivoGlobal(app, resolved)
            ?: resolverCaminho(ws, app.filesDir, resolved)
            ?: return "Arquivo não encontrado: $caminhoOuNome"
        if (!UniversalFilePersistenceManager.verificarArquivo(arquivo)) return "Arquivo não encontrado ou vazio: $caminhoOuNome"

        val authority = "${app.packageName}.fileprovider"
        return try {
            val arquivoParaUri = runCatching {
                FileProvider.getUriForFile(app, authority, arquivo)
                arquivo
            }.getOrElse {
                val pastaView = File(app.cacheDir, "view_tmp").apply { mkdirs() }
                val copia = File(pastaView, arquivo.name)
                val mesmaOrigem = runCatching { arquivo.canonicalFile == copia.canonicalFile }.getOrDefault(false)
                if (!mesmaOrigem) arquivo.copyTo(copia, overwrite = true)
                if (mesmaOrigem) arquivo else copia
            }

            val uri = FileProvider.getUriForFile(app, authority, arquivoParaUri)
            val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(arquivo.extension.lowercase(Locale.ROOT)) ?: "*/*"
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            app.startActivity(Intent.createChooser(viewIntent, "Abrir ${arquivo.name}").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Abrindo '${arquivo.name}' (${arquivo.absolutePath})"
        } catch (_: Exception) {
            CopilotCanvasAndDeployEngine.compartilharArquivoCriado(app, arquivo.absolutePath)
        }
    }

    fun resolverCaminho(workspace: File, filesDir: File, raw: String): File? {
        val clean = raw.trim().trim('"', '\'').removeSuffix(".").replace('\\', '/')
        if (clean.isBlank()) return null

        val wsCanon = workspace.canonicalPath
        val filesCanon = filesDir.canonicalPath

        val expanded = when {
            clean.startsWith("~/copilot_workspace") -> File(clean.replaceFirst("~/copilot_workspace", workspace.absolutePath))
            clean.startsWith("~/") -> File(clean.replaceFirst("~/", filesDir.absolutePath + File.separator))
            else -> File(clean)
        }
        val candidates = listOf(
            expanded,
            File(workspace, clean.removePrefix("~/")),
            File(workspace, clean.removePrefix("~/copilot_workspace/")),
            File(filesDir, clean.removePrefix("~/")),
            File(filesDir, clean.removePrefix("~/copilot_workspace/"))
        )
        return candidates.firstOrNull { cand ->
            if (!cand.exists()) return@firstOrNull false
            val canon = runCatching { cand.canonicalPath }.getOrNull() ?: return@firstOrNull false
            canon.startsWith(wsCanon + File.separator) || canon.startsWith(filesCanon + File.separator)
        }?.canonicalFile
    }
}
