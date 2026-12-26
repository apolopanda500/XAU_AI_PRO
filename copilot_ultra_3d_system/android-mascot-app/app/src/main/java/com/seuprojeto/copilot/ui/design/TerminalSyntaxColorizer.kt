package com.seuprojeto.copilot.ui.design

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.ClickableSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.View
import com.seuprojeto.copilot.automation.engine.AndroidExternalExecutionBridge
import com.seuprojeto.copilot.automation.engine.CopilotCanvasAndDeployEngine
import com.seuprojeto.copilot.automation.engine.TerminalLinksAndProjectRunner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

object TerminalSyntaxColorizer {

    private data class PaletaTerminal(
        val timestamp: Int,
        val comando: Int,
        val sucesso: Int,
        val plan: Int,
        val tag: Int,
        val caminho: Int,
        val alerta: Int,
        val erro: Int,
        val texto: Int,
        val titulo: Int
    )

    // Fundo escuro: cores vivas com texto base claro para nitidez.
    private val PALETA_DARK = PaletaTerminal(
        timestamp = Color.parseColor("#94A3B8"),
        comando = Color.parseColor("#22D3EE"),
        sucesso = Color.parseColor("#34D399"),
        plan = Color.parseColor("#60A5FA"),
        tag = Color.parseColor("#C084FC"),
        caminho = Color.parseColor("#FACC15"),
        alerta = Color.parseColor("#FB923C"),
        erro = Color.parseColor("#FF6B6B"),
        texto = Color.parseColor("#E6EDF7"),
        titulo = Color.parseColor("#7DD3FC")
    )

    // Fundo claro: tons escuros e saturados para máximo contraste sobre branco.
    private val PALETA_LIGHT = PaletaTerminal(
        timestamp = Color.parseColor("#475569"),
        comando = Color.parseColor("#0369A1"),
        sucesso = Color.parseColor("#047857"),
        plan = Color.parseColor("#0E7490"),
        tag = Color.parseColor("#6D28D9"),
        caminho = Color.parseColor("#B45309"),
        alerta = Color.parseColor("#C2410C"),
        erro = Color.parseColor("#B91C1C"),
        texto = Color.parseColor("#0F172A"),
        titulo = Color.parseColor("#0C4A6E")
    )

    private val REGEX_TIMESTAMP = Regex("""^\[\d{2}:\d{2}:\d{2}\]""")
    private val REGEX_URL = Regex("""https?://[^\s]+""")
    private val REGEX_CAMINHO = Regex("""(/storage/[^\s]+|/data/[^\s]+|~/copilot_workspace[^\s]*|~/[^\s]+)""")
    private val REGEX_CODIGO_INLINE = Regex("""`([^`]+)`""")

    fun colorirConsole(textoBruto: String, isLight: Boolean = false): SpannableStringBuilder {
        val ssb = SpannableStringBuilder()
        if (textoBruto.isEmpty()) return ssb
        val paleta = if (isLight) PALETA_LIGHT else PALETA_DARK
        val texto = if (textoBruto.length > 14_000) textoBruto.takeLast(14_000) else textoBruto
        val linhas = texto.split("\n")
        linhas.forEachIndexed { index, linha ->
            val inicioLinha = ssb.length
            ssb.append(linha)
            val fimLinha = ssb.length
            if (fimLinha > inicioLinha) aplicarEstiloLinha(ssb, linha, inicioLinha, fimLinha, paleta)
            if (index < linhas.lastIndex) ssb.append("\n")
        }
        return ssb
    }

    private fun aplicarEstiloLinha(
        ssb: SpannableStringBuilder,
        linha: String,
        ini: Int,
        fim: Int,
        paleta: PaletaTerminal
    ) {
        val trim = linha.trim()
        val corBase = when {
            trim.contains("] $ ") || trim.startsWith("$ ") -> paleta.comando
            trim.startsWith("[DONE]") || trim.startsWith("[OK]") || trim.startsWith("✅") || trim.startsWith("✓") || trim.startsWith("🚀") -> paleta.sucesso
            trim.startsWith("[PLAN]") || trim.startsWith("[THINK]") || trim.startsWith("[MERCADO]") || trim.startsWith("[CHART]") || trim.startsWith("🧠") -> paleta.plan
            trim.startsWith("[IMG]") || trim.startsWith("[CANVAS]") || trim.startsWith("[IA]") || trim.startsWith("[KEY]") || trim.startsWith("🔔") -> paleta.tag
            trim.startsWith("[WARN]") || trim.startsWith("⚠️") || trim.startsWith("⏱️") || trim.contains("Não encontrei") -> paleta.alerta
            trim.startsWith("[ERRO]") || trim.startsWith("❌") || trim.startsWith("Erro") || trim.startsWith("Falha") -> paleta.erro
            trim.startsWith("#") || trim.startsWith("**") -> paleta.titulo
            else -> paleta.texto
        }
        ssb.setSpan(ForegroundColorSpan(corBase), ini, fim, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        if (corBase == paleta.comando || trim.startsWith("#")) ssb.setSpan(StyleSpan(Typeface.BOLD), ini, fim, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        REGEX_TIMESTAMP.find(linha)?.let { m -> ssb.setSpan(ForegroundColorSpan(paleta.timestamp), ini + m.range.first, ini + m.range.last + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE) }

        REGEX_URL.findAll(linha).forEach { m ->
            val start = ini + m.range.first; val end = ini + m.range.last + 1; val url = m.value.trimEnd('.', ',', ')', ']')
            ssb.setSpan(ForegroundColorSpan(paleta.caminho), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            ssb.setSpan(object : ClickableSpan() {
                override fun onClick(widget: View) { AndroidExternalExecutionBridge.abrirNoNavegadorReal(widget.context, url) }
                override fun updateDrawState(ds: android.text.TextPaint) { ds.color = paleta.caminho; ds.isUnderlineText = true }
            }, start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }

        REGEX_CAMINHO.findAll(linha).forEach { m ->
            val start = ini + m.range.first; val end = ini + m.range.last + 1; val caminho = m.value.trimEnd('.', ',', ')', ']')
            ssb.setSpan(ForegroundColorSpan(paleta.caminho), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            ssb.setSpan(object : ClickableSpan() {
                override fun onClick(widget: View) { abrirAcoesCaminho(widget.context, caminho) }
                override fun updateDrawState(ds: android.text.TextPaint) { ds.color = paleta.caminho; ds.isUnderlineText = true }
            }, start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }

        REGEX_CODIGO_INLINE.findAll(linha).forEach { m -> ssb.setSpan(ForegroundColorSpan(paleta.comando), ini + m.range.first, ini + m.range.last + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE) }
    }

    private fun abrirAcoesCaminho(context: Context, caminhoRaw: String) {
        val app = context.applicationContext
        val filesDir = app.filesDir
        val workspace = File(filesDir, "copilot_workspace").apply { mkdirs() }
        val resolvido = if (caminhoRaw.startsWith("~/")) caminhoRaw.replaceFirst("~/", filesDir.absolutePath + File.separator) else caminhoRaw
        val arquivo = TerminalLinksAndProjectRunner.resolverCaminho(workspace, filesDir, resolvido)
            ?: runCatching { File(resolvido).takeIf { it.exists() } }.getOrNull()
        val titulo = arquivo?.name ?: caminhoRaw.substringAfterLast('/').ifBlank { caminhoRaw }
        val opcoes = arrayOf("Abrir/Ler no Terminal", "Editar no Canvas", "Compartilhar / Enviar")

        AlertDialog.Builder(context).setTitle(titulo).setItems(opcoes) { _, which ->
            when (which) {
                0 -> {
                    val txt = if (arquivo != null && arquivo.isFile) runCatching { arquivo.readText(Charsets.UTF_8).take(4000) }.getOrDefault("(não foi possível ler)") else "(arquivo não encontrado: $caminhoRaw)"
                    AlertDialog.Builder(context).setTitle(titulo).setMessage(txt).setPositiveButton("OK", null).show()
                }
                1 -> {
                    if (arquivo == null || !arquivo.isFile) {
                        AlertDialog.Builder(context).setTitle("Arquivo não encontrado").setMessage(caminhoRaw).setPositiveButton("OK", null).show()
                    } else {
                        CoroutineScope(Dispatchers.Main).launch {
                            runCatching { CopilotCanvasAndDeployEngine.criarEAbrirCanvas(app, arquivo.nameWithoutExtension.take(30).ifBlank { "canvas" }, arquivo.readText(Charsets.UTF_8)) }
                        }
                    }
                }
                2 -> { if (arquivo != null) runCatching { CopilotCanvasAndDeployEngine.compartilharArquivoCriado(app, arquivo.absolutePath) } }
            }
        }.setNegativeButton("Fechar", null).show()
    }
}
