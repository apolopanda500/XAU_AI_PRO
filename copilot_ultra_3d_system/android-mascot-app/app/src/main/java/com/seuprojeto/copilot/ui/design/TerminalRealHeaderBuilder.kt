package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.StatFs
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import com.seuprojeto.copilot.CopilotInteractionGuard
import com.seuprojeto.copilot.automation.engine.PersistentTerminalDaemon
import java.io.File

data class TerminalHeaderHandles(
    val container: LinearLayout,
    val atualizarDadosReais: (abaAtiva: Int, tamanhoBufferChars: Int, salvoEm: String) -> Unit
)

object TerminalRealHeaderBuilder {

    private fun dp(context: Context, v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    fun criarCabecalhoTerminalReal(
        context: Context,
        onModeloAlterado: (String) -> Unit
    ): TerminalHeaderHandles {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 10), dp(context, 8), dp(context, 10), dp(context, 8))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 10).toFloat()
                setColor(tema.bgCard())
                setStroke(dp(context, 2), tema.borderCard())
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, dp(context, 6)) }
        }

        val rowTopo = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(context, 4))
        }

        val txtWorkspacePath = TextView(context).apply {
            textSize = 11.5f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            typeface = Typeface.MONOSPACE
            setTextColor(tema.accent())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val txtContextoReal = TextView(context).apply {
            textSize = 10.5f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            typeface = Typeface.MONOSPACE
            setTextColor(tema.textSecondary())
        }

        rowTopo.addView(txtWorkspacePath)
        rowTopo.addView(txtContextoReal)
        card.addView(rowTopo)

        val txtTelemetriaReal = TextView(context).apply {
            textSize = 10.5f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            typeface = Typeface.MONOSPACE
            setTextColor(tema.textPrimary())
            setPadding(0, 0, 0, dp(context, 6))
        }
        card.addView(txtTelemetriaReal)

        val barraModelos = TerminalModelsShowcasePanel.criarBarraSeletorModelosTerminal(context) { novoModelo ->
            onModeloAlterado(novoModelo)
        }
        (barraModelos.layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, 0, 0, 0)
        card.addView(barraModelos)

        var cacheTotalArquivos = 0
        var cacheLivreGb = "0.0"
        var ultimaColetaFsMs = 0L
        val atualizar: (Int, Int, String) -> Unit = { abaAtiva, bufferChars, salvoEm ->
            // Cache de 2s: walkTopDown + StatFs na UI thread a cada atualização engasgava o terminal.
            val agoraFs = android.os.SystemClock.elapsedRealtime()
            if (agoraFs - ultimaColetaFsMs >= 2000L || ultimaColetaFsMs == 0L) {
                ultimaColetaFsMs = agoraFs
                val wsDir = File(context.filesDir, "copilot_workspace").apply { mkdirs() }
                cacheTotalArquivos = wsDir.walkTopDown().count { it.isFile && !it.path.contains(".lixeira") }
                val stat = StatFs(context.filesDir.path)
                cacheLivreGb = "%.1f".format((stat.availableBlocksLong * stat.blockSizeLong) / (1024.0 * 1024.0 * 1024.0))
            }
            val totalArquivos = cacheTotalArquivos
            val livreGb = cacheLivreGb

            val pctContexto = ((bufferChars.toFloat() / 16000f) * 100f).toInt().coerceIn(0, 100)
            val processosVivos = try { PersistentTerminalDaemon.listarSubProcessosVivos() } catch (_: Exception) { "0 proc" }
            val guardaToque = if (CopilotInteractionGuard.podeCapturarToques(context)) "Toques: ON" else "Toques: Bloqueados"
            val salvoTxt = if (salvoEm.isNotBlank()) " • Salvo $salvoEm" else ""

            txtWorkspacePath.text = "~/copilot_workspace • Sessão $abaAtiva/5$salvoTxt"
            txtContextoReal.text = "Buffer: $pctContexto% (${bufferChars}c)"
            txtTelemetriaReal.text = "Arqs: $totalArquivos • $processosVivos • Livre: ${livreGb}GB • $guardaToque"
        }

        atualizar(1, 0, "")

        return TerminalHeaderHandles(
            container = card,
            atualizarDadosReais = atualizar
        )
    }
}
