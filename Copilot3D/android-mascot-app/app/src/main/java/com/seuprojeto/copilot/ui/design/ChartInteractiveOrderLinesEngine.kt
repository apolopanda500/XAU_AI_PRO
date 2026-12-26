package com.seuprojeto.copilot.ui.design

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import java.util.Locale
import kotlin.math.abs

/** Ordem aberta visual no gráfico (sem inventar conexão com a corretora). */
data class OrdemAbertaGrafico(
    val id: String,
    val simbolo: String,
    val isLong: Boolean,
    val precoEntrada: Double,
    val quantidade: Double,
    val pnlUsd: Double,
    var precoTp: Double? = null,
    var precoSl: Double? = null
)

/** Posições/TP/SL arrastáveis no gráfico; o app só move valores locais até um callback real ser conectado. */
object ChartInteractiveOrderLinesEngine {

    var mostrarPosicoes = true
    var mostrarLimitOrders = true
    var mostrarTpSl = true
    var mostrarCountdownVela = true
    var mostrarBidAskNoEixo = true

    private val ordensAtivas = mutableListOf<OrdemAbertaGrafico>()

    @Volatile var arrastandoLinhaOrdem = false
        private set
    private var ordemArrastandoId: String? = null
    private var arrastandoTipo: String = "" // TP / SL

    private val paintLinha = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        pathEffect = DashPathEffect(floatArrayOf(10f, 6f), 0f)
    }
    private val paintBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val paintBorda = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f }
    private val paintTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textSize = 20f
    }
    private val rectTmp = RectF()
    private val hitBoxes = mutableListOf<Triple<RectF, OrdemAbertaGrafico, String>>()

    fun atualizarOrdens(lista: List<OrdemAbertaGrafico>) {
        if (arrastandoLinhaOrdem) return
        ordensAtivas.clear()
        ordensAtivas.addAll(lista)
    }

    fun processarToqueOrdens(
        event: MotionEvent,
        simbolo: String,
        minPreco: Double,
        maxPreco: Double,
        top: Float,
        bottom: Float,
        onAlterarTpSl: (ordemId: String, novoTp: Double?, novoSl: Double?) -> Unit,
        onFecharPosicao: (ordemId: String) -> Unit,
        onInvalidate: () -> Unit
    ): Boolean {
        val h = (bottom - top).coerceAtLeast(1f)
        val range = (maxPreco - minPreco).coerceAtLeast(0.0000001)
        fun yParaPreco(y: Float): Double = maxPreco - (((y - top) / h).coerceIn(0f, 1f) * range)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                for ((rect, ordem, acao) in hitBoxes.asReversed()) {
                    if (!rect.contains(event.x, event.y)) continue
                    when (acao) {
                        "CLOSE" -> {
                            onFecharPosicao(ordem.id)
                            return true
                        }
                        "DEL_TP" -> {
                            ordem.precoTp = null
                            onAlterarTpSl(ordem.id, null, ordem.precoSl)
                            onInvalidate()
                            return true
                        }
                        "DEL_SL" -> {
                            ordem.precoSl = null
                            onAlterarTpSl(ordem.id, ordem.precoTp, null)
                            onInvalidate()
                            return true
                        }
                        "TP", "SL" -> {
                            arrastandoLinhaOrdem = true
                            ordemArrastandoId = ordem.id
                            arrastandoTipo = acao
                            onInvalidate()
                            return true
                        }
                        "CRIAR_SL" -> {
                            arrastandoLinhaOrdem = true
                            ordemArrastandoId = ordem.id
                            arrastandoTipo = "SL"
                            ordem.precoSl = yParaPreco(event.y)
                            onInvalidate()
                            return true
                        }
                    }
                }
                return false
            }

            MotionEvent.ACTION_MOVE -> {
                if (!arrastandoLinhaOrdem) return false
                val ordem = ordensAtivas.firstOrNull { it.id == ordemArrastandoId } ?: return false
                val novoPreco = yParaPreco(event.y)
                if (arrastandoTipo == "TP") ordem.precoTp = novoPreco
                else if (arrastandoTipo == "SL") ordem.precoSl = novoPreco
                onInvalidate()
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!arrastandoLinhaOrdem) return false
                val ordem = ordensAtivas.firstOrNull { it.id == ordemArrastandoId }
                arrastandoLinhaOrdem = false
                ordemArrastandoId = null
                if (ordem != null) onAlterarTpSl(ordem.id, ordem.precoTp, ordem.precoSl)
                onInvalidate()
                return true
            }
        }
        return false
    }

    fun desenharOrdensNoGrafico(
        canvas: Canvas,
        simbolo: String,
        minPreco: Double,
        maxPreco: Double,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        axisRight: Float
    ) {
        hitBoxes.clear()
        val h = (bottom - top).coerceAtLeast(1f)
        val range = (maxPreco - minPreco).coerceAtLeast(0.0000001)
        fun precoParaY(p: Double): Float = (top + ((maxPreco - p) / range) * h).toFloat()

        val visiveis = ordensAtivas.filter { it.simbolo.equals(simbolo, ignoreCase = true) }
        if (visiveis.isEmpty()) return

        val corVerde = Color.parseColor("#089981")
        val corVermelho = Color.parseColor("#F23645")
        val corCard = Color.parseColor("#181C27")

        for (ordem in visiveis) {
            if (mostrarPosicoes && ordem.precoEntrada in minPreco..maxPreco) {
                val yEnt = precoParaY(ordem.precoEntrada)
                val corPos = if (ordem.isLong) corVerde else corVermelho
                paintLinha.color = corPos
                canvas.drawLine(left, yEnt, right, yEnt, paintLinha)

                val pnlTxt = String.format(Locale.US, "PNL %+.2f", ordem.pnlUsd)
                val qtdTxt = String.format(Locale.US, "%.4f", ordem.quantidade)
                val ladoTxt = if (ordem.isLong) "Close Long" else "Close Short"

                val x0 = left + 12f
                val hBox = 30f
                val y0 = yEnt - hBox / 2f

                val wPnl = paintTxt.measureText(pnlTxt) + 16f
                paintBg.color = if (ordem.pnlUsd >= 0) corVerde else corVermelho
                rectTmp.set(x0, y0, x0 + wPnl, y0 + hBox)
                canvas.drawRoundRect(rectTmp, 5f, 5f, paintBg)
                paintTxt.color = Color.WHITE
                canvas.drawText(pnlTxt, x0 + 8f, yEnt + 7f, paintTxt)

                val wClose = paintTxt.measureText("$qtdTxt | $ladoTxt") + 22f
                val xClose = x0 + wPnl + 4f
                paintBg.color = corCard
                paintBorda.color = corPos
                rectTmp.set(xClose, y0, xClose + wClose, y0 + hBox)
                canvas.drawRoundRect(rectTmp, 5f, 5f, paintBg)
                canvas.drawRoundRect(rectTmp, 5f, 5f, paintBorda)
                canvas.drawText("$qtdTxt | $ladoTxt", xClose + 10f, yEnt + 7f, paintTxt)
                hitBoxes.add(Triple(RectF(rectTmp), ordem, "CLOSE"))

                val xSlBtn = xClose + wClose + 6f
                val wSlBtn = 44f
                paintBg.color = corCard
                paintBorda.color = corVermelho
                rectTmp.set(xSlBtn, y0, xSlBtn + wSlBtn, y0 + hBox)
                canvas.drawRoundRect(rectTmp, 5f, 5f, paintBg)
                canvas.drawRoundRect(rectTmp, 5f, 5f, paintBorda)
                paintTxt.color = corVermelho
                canvas.drawText("SL", xSlBtn + 10f, yEnt + 7f, paintTxt)
                hitBoxes.add(Triple(RectF(rectTmp), ordem, "CRIAR_SL"))

                desenharTagEixo(canvas, right, axisRight, yEnt, fmtPreco(ordem.precoEntrada), corPos)
            }

            val tp = ordem.precoTp
            if (mostrarTpSl && tp != null && tp in minPreco..maxPreco) {
                val yTp = precoParaY(tp)
                val pctTp = abs((tp - ordem.precoEntrada) / ordem.precoEntrada) * 100.0
                desenharLinhaTpSlArrastavel(
                    canvas, ordem, "TP",
                    "⇅ Position TP: ${fmtPreco(tp)} (${String.format(Locale.US, "%.2f%%", pctTp)})",
                    yTp, left, right, axisRight, corVerde
                )
            }

            val sl = ordem.precoSl
            if (mostrarTpSl && sl != null && sl in minPreco..maxPreco) {
                val ySl = precoParaY(sl)
                val pctSl = abs((sl - ordem.precoEntrada) / ordem.precoEntrada) * 100.0
                desenharLinhaTpSlArrastavel(
                    canvas, ordem, "SL",
                    "⇅ Position SL: ${fmtPreco(sl)} (-${String.format(Locale.US, "%.2f%%", pctSl)})",
                    ySl, left, right, axisRight, corVermelho
                )
            }
        }
    }

    private fun desenharLinhaTpSlArrastavel(
        canvas: Canvas,
        ordem: OrdemAbertaGrafico,
        tipo: String,
        rotulo: String,
        y: Float,
        left: Float,
        right: Float,
        axisRight: Float,
        cor: Int
    ) {
        paintLinha.color = cor
        canvas.drawLine(left, y, right, y, paintLinha)

        val hBox = 30f
        val y0 = y - hBox / 2f
        val wTxt = paintTxt.measureText(rotulo) + 20f
        val x0 = ((left + right) * 0.38f - wTxt * 0.5f).coerceAtLeast(left + 8f)
        paintBg.color = Color.parseColor("#181C27")
        paintBorda.color = cor
        rectTmp.set(x0, y0, x0 + wTxt, y0 + hBox)
        canvas.drawRoundRect(rectTmp, 5f, 5f, paintBg)
        canvas.drawRoundRect(rectTmp, 5f, 5f, paintBorda)
        paintTxt.color = Color.WHITE
        canvas.drawText(rotulo, x0 + 10f, y + 7f, paintTxt)
        hitBoxes.add(Triple(RectF(rectTmp), ordem, tipo))

        val xDel = x0 + wTxt + 4f
        rectTmp.set(xDel, y0, xDel + 32f, y0 + hBox)
        canvas.drawRoundRect(rectTmp, 5f, 5f, paintBg)
        canvas.drawRoundRect(rectTmp, 5f, 5f, paintBorda)
        canvas.drawText("✕", xDel + 9f, y + 7f, paintTxt)
        hitBoxes.add(Triple(RectF(rectTmp), ordem, "DEL_$tipo"))

        val precoAlvo = if (tipo == "TP") ordem.precoTp ?: 0.0 else ordem.precoSl ?: 0.0
        desenharTagEixo(canvas, right, axisRight, y, fmtPreco(precoAlvo), cor)
    }

    private fun desenharTagEixo(canvas: Canvas, axisLeft: Float, axisRight: Float, y: Float, texto: String, cor: Int) {
        paintBg.color = cor
        rectTmp.set(axisLeft + 2f, y - 13f, axisRight - 2f, y + 13f)
        canvas.drawRoundRect(rectTmp, 4f, 4f, paintBg)
        paintTxt.color = Color.WHITE
        paintTxt.textSize = 18f
        canvas.drawText(texto, axisLeft + 6f, y + 6f, paintTxt)
        paintTxt.textSize = 20f
    }

    private fun fmtPreco(v: Double): String =
        if (abs(v) >= 100.0) String.format(Locale.US, "%,.2f", v) else String.format(Locale.US, "%.4f", v)
}
