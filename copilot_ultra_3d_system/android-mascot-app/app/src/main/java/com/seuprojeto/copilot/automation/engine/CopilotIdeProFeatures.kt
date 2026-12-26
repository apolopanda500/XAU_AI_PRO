package com.seuprojeto.copilot.automation.engine

import android.content.Context
import android.graphics.Color
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import com.seuprojeto.copilot.ui.design.ChartScriptAndDrawingEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object CopilotIdeProFeatures {

    fun gerarDiffVisualColorido(textoAntigo: String, textoNovo: String): SpannableStringBuilder {
        val linhasAntigas = textoAntigo.lines()
        val linhasNovas = textoNovo.lines()
        val builder = SpannableStringBuilder()
        val removidas = linhasAntigas.filterNot { linhasNovas.contains(it) }
        val adicionadas = linhasNovas.filterNot { linhasAntigas.contains(it) }
        if (removidas.isEmpty() && adicionadas.isEmpty()) {
            builder.append("= Nenhuma alteração estrutural detectada.\n")
            return builder
        }
        removidas.take(15).forEach { linha ->
            val ini = builder.length
            builder.append("- $linha\n")
            builder.setSpan(ForegroundColorSpan(Color.parseColor("#FF5252")), ini, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        adicionadas.take(25).forEach { linha ->
            val ini = builder.length
            builder.append("+ $linha\n")
            builder.setSpan(ForegroundColorSpan(Color.parseColor("#00E676")), ini, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return builder
    }

    fun listarArvoreWorkspace(context: Context): String {
        val root = File(context.filesDir, "copilot_workspace")
        if (!root.exists()) return "Workspace vazio."
        val arquivos = root.walkTopDown().filter { it.isFile }.toList()
        if (arquivos.isEmpty()) return "Nenhum arquivo criado ainda."
        return arquivos.take(60).joinToString("\n") { f ->
            val rel = f.relativeTo(root).path
            val kb = "%.1f".format(f.length() / 1024.0)
            "📄 $rel ($kb KB)"
        }
    }

    fun abrirArquivoNumerado(context: Context, caminhoRelativo: String): String {
        val root = File(context.filesDir, "copilot_workspace").apply { mkdirs() }
        val limpo = caminhoRelativo.trim().trimStart('/').replace('\\', '/')
        val f = File(root, limpo)
        val fCanon = runCatching { f.canonicalPath }.getOrNull()
            ?: return "Arquivo não encontrado: $caminhoRelativo"
        if (!fCanon.startsWith(root.canonicalPath + File.separator)) {
            return "Arquivo não encontrado ou fora do workspace: $caminhoRelativo"
        }
        if (!f.exists() || !f.isFile) return "Arquivo não encontrado: $caminhoRelativo"
        return f.readLines(Charsets.UTF_8).take(300)
            .mapIndexed { idx, line -> "${(idx + 1).toString().padStart(3, ' ')} | $line" }
            .joinToString("\n")
    }

    suspend fun pesquisarReferenciaWeb(consulta: String): String = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val q = URLEncoder.encode(consulta.trim(), "UTF-8")
            val url = URL("https://api.duckduckgo.com/?q=$q&format=json&no_html=1&skip_disambig=1")
            val connLocal = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("User-Agent", "CopilotUltra3D-IDE/12.0")
            }
            conn = connLocal
            if (connLocal.responseCode == 200) {
                val json = JSONObject(connLocal.inputStream.bufferedReader().use { it.readText() })
                val resumo = json.optString("AbstractText", "").ifBlank {
                    val topics = json.optJSONArray("RelatedTopics")
                    if (topics != null && topics.length() > 0) topics.optJSONObject(0)?.optString("Text", "") ?: "" else ""
                }
                resumo.take(500).ifBlank { "Sem resumo instantâneo para '$consulta'." }
            } else "Consulta web indisponível (HTTP ${connLocal.responseCode})."
        } catch (_: Exception) {
            "Sem conexão para consulta web."
        } finally {
            conn?.disconnect()
        }
    }
    fun exportarWorkspaceParaZip(context: Context): Result<File> {
        return try {
            val root = File(context.filesDir, "copilot_workspace")
            if (!root.exists()) root.mkdirs()
            val tmpZip = File(context.cacheDir, "Copilot_Workspace_${System.currentTimeMillis() / 1000}.zip")
            ZipOutputStream(FileOutputStream(tmpZip)).use { zos ->
                root.walkTopDown().filter { it.isFile }.forEach { file ->
                    val entryName = file.relativeTo(root).path.replace('\\', '/')
                    zos.putNextEntry(ZipEntry(entryName))
                    file.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
            val salvo = UniversalFilePersistenceManager.salvarLocalmente(
                context, tmpZip.readBytes(), tmpZip.name, UniversalFilePersistenceManager.TipoArquivo.PROJETO
            ) ?: return Result.failure(Exception("Workspace zip nao foi salvo."))
            runCatching { tmpZip.delete() }
            Result.success(salvo)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
