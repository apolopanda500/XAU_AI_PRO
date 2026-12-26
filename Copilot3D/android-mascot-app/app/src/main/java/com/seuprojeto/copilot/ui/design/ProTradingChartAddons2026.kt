package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Complementos Profissionais estilo TradingView / Profit / Binance Pro 2026:
 * Volume Profile (VPVR + POC), Lupa de Precisão e Régua de Medição.
 */
object ProTradingChartAddons2026 {

    var mostrarVolumeProfile: Boolean = true
    var fatorZoomVerticalY: Float = 1.0f // 1.0 = Auto-Fit | >1 expande | <1 comprime

    private val paintVpvr = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val paintPoc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f
        pathEffect = DashPathEffect(floatArrayOf(6f, 6f), 0f)
    }
    private val paintPocTexto = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 18f
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    private val paintPocBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val paintLupaBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val paintLupaBorda = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3f }
    private val paintTexto = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }

    fun desenharVolumeProfileVpvr(
        canvas: Canvas,
        closes: List<Double>,
        volumes: List<Double>,
        startIdx: Int,
        endIdx: Int,
        minPreco: Double,
        maxPreco: Double,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        isLight: Boolean = false
    ) {
        if (!mostrarVolumeProfile || closes.isEmpty() || volumes.isEmpty()) return
        if (maxPreco <= minPreco || endIdx <= startIdx) return

        val bins = 18
        val hist = DoubleArray(bins)
        val rangeP = maxPreco - minPreco
        for (i in startIdx until min(endIdx, min(closes.size, volumes.size))) {
            val p = closes[i]
            val v = volumes[i].coerceAtLeast(1.0)
            val b = (((p - minPreco) / rangeP) * (bins - 1)).toInt().coerceIn(0, bins - 1)
            hist[b] += v
        }
        val maxVolBin = hist.maxOrNull()?.coerceAtLeast(1.0) ?: return
        val pocBin = hist.indices.maxByOrNull { hist[it] } ?: return
        val chartH = bottom - top
        val barH = (chartH / bins) * 0.78f
        val maxBarW = (right - left) * 0.22f

        // Contraste adaptativo: âmbar escuro no tema claro, dourado nítido no escuro.
        val corPoc = if (isLight) Color.parseColor("#B45309") else Color.parseColor("#FACC15")
        val corPocBarra = if (isLight) Color.argb(70, 180, 83, 9) else Color.argb(95, 250, 204, 21)
        val corBarra = if (isLight) Color.argb(50, 2, 132, 199) else Color.argb(45, 56, 189, 248)

        for (b in 0 until bins) {
            val fracVol = (hist[b] / maxVolBin).toFloat()
            if (fracVol <= 0.01f) continue
            val yCenter = bottom - (((b + 0.5f) / bins) * chartH)
            val barW = fracVol * maxBarW
            val isPoc = b == pocBin
            paintVpvr.color = if (isPoc) corPocBarra else corBarra
            canvas.drawRect(right - barW, yCenter - barH / 2f, right, yCenter + barH / 2f, paintVpvr)
            if (isPoc) {
                // Linha fina pontilhada em toda a largura do gráfico.
                paintPoc.color = if (isLight) Color.argb(190, 180, 83, 9) else Color.argb(190, 250, 204, 21)
                canvas.drawLine(left, yCenter, right, yCenter, paintPoc)
                // Etiqueta discreta alinhada à borda direita (não cobre candles nem o eixo de preços).
                paintPocTexto.color = corPoc
                paintPocBg.color = if (isLight) Color.argb(225, 255, 255, 255) else Color.argb(205, 12, 19, 36)
                val tw = paintPocTexto.measureText("POC")
                val bx = right - 4f
                val by = (yCenter - 5f).coerceIn(top + 14f, bottom - 8f)
                canvas.drawRoundRect(RectF(bx - tw - 8f, by - 12f, bx + 2f, by + 3f), 3f, 3f, paintPocBg)
                canvas.drawText("POC", bx - tw - 3f, by, paintPocTexto)
            }
        }
    }

    fun desenharLupaPrecisaoToque(
        canvas: Canvas,
        touchX: Float,
        touchY: Float,
        precoAtual: Double,
        isLight: Boolean,
        left: Float,
        top: Float,
        right: Float
    ) {
        if (touchX < 0f) return
        val raio = 62f
        val cx = if (touchX < (left + right) * 0.5f) right - raio - 18f else left + raio + 18f
        val cy = top + raio + 18f
        paintLupaBg.color = if (isLight) Color.argb(240, 255, 255, 255) else Color.argb(240, 12, 19, 36)
        canvas.drawCircle(cx, cy, raio, paintLupaBg)
        paintLupaBorda.color = Color.parseColor("#00E5FF")
        canvas.drawCircle(cx, cy, raio, paintLupaBorda)
        paintLupaBorda.strokeWidth = 1.5f
        paintLupaBorda.color = Color.argb(150, 0, 229, 255)
        canvas.drawLine(cx - 28f, cy, cx + 28f, cy, paintLupaBorda)
        canvas.drawLine(cx, cy - 28f, cx, cy + 28f, paintLupaBorda)
        paintLupaBorda.strokeWidth = 3f
        val precoStr = if (precoAtual >= 100.0) "%.2f".format(precoAtual) else "%.5f".format(precoAtual)
        paintTexto.textSize = 20f
        paintTexto.textAlign = Paint.Align.CENTER
        paintTexto.color = if (isLight) Color.parseColor("#0F172A") else Color.parseColor("#00E676")
        canvas.drawText(precoStr, cx, cy + 36f, paintTexto)
        paintTexto.textAlign = Paint.Align.LEFT
    }

    fun desenharReguaMedicao(
        canvas: Canvas,
        x1: Float, y1: Float, idx1: Int, preco1: Double,
        x2: Float, y2: Float, idx2: Int, preco2: Double,
        left: Float, top: Float, right: Float, bottom: Float
    ) {
        val alta = preco2 >= preco1
        val cor = if (alta) Color.parseColor("#16A34A") else Color.parseColor("#DC2626")
        paintVpvr.color = Color.argb(48, Color.red(cor), Color.green(cor), Color.blue(cor))
        canvas.drawRect(min(x1, x2), min(y1, y2), max(x1, x2), max(y1, y2), paintVpvr)
        paintLupaBorda.color = cor
        paintLupaBorda.strokeWidth = 2f
        canvas.drawRect(min(x1, x2), min(y1, y2), max(x1, x2), max(y1, y2), paintLupaBorda)
        val delta = preco2 - preco1
        val pct = if (preco1 != 0.0) (delta / preco1) * 100.0 else 0.0
        val velas = abs(idx2 - idx1) + 1
        val fmt = if (abs(preco1) >= 100.0) "%+.2f" else "%+.5f"
        val info = "${fmt.format(delta)} (${"%+.2f%%".format(pct)}) · ${velas}v"
        paintLupaBg.color = cor
        canvas.drawRoundRect(RectF(min(x1, x2), min(y1, y2) - 40f, min(x1, x2) + 320f, min(y1, y2) - 4f), 8f, 8f, paintLupaBg)
        paintTexto.textSize = 18f; paintTexto.color = Color.WHITE
        canvas.drawText(info, min(x1, x2) + 10f, min(y1, y2) - 13f, paintTexto)
    }

    /** Aplica o fator de zoom vertical a min/max ao redor do preço médio visível. */
    fun aplicarZoomVertical(minPreco: Double, maxPreco: Double): Pair<Double, Double> {
        if (fatorZoomVerticalY == 1.0f) return minPreco to maxPreco
        val meio = (minPreco + maxPreco) / 2.0
        val meioRange = (maxPreco - minPreco) / 2.0 / fatorZoomVerticalY.toDouble()
        return (meio - meioRange) to (meio + meioRange)
    }

    fun redefinirZoom() { fatorZoomVerticalY = 1.0f }
}
