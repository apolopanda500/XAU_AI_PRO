package com.seuprojeto.copilot.ui.design

import android.graphics.*
import kotlin.math.sqrt

data class CandleOhlcPonto(
    val open: Float,
    val high: Float,
    val low: Float,
    val close: Float,
    val labelTempo: String = "",
    val volume: Float = 0f
)

object ChartProAnalyticsOverlay {

    var mostrarEma9e21: Boolean = true
    var mostrarFibonacciAuto: Boolean = false
    var mostrarMaxMinSessao: Boolean = true

    private val paintEma9 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#00E5FF"); style = Paint.Style.STROKE; strokeWidth = 2.4f }
    private val paintEma21 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FF9100"); style = Paint.Style.STROKE; strokeWidth = 2.4f }
    private val paintEma200 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FACC15"); style = Paint.Style.STROKE; strokeWidth = 2.2f }
    private val paintBbMid = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(180, 167, 139, 250); style = Paint.Style.STROKE; strokeWidth = 1.6f }
    private val paintBbBand = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(160, 167, 139, 250); style = Paint.Style.STROKE; strokeWidth = 1.4f }
    private val paintBbFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(28, 167, 139, 250); style = Paint.Style.FILL }
    private val paintVwap = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#22D3EE"); style = Paint.Style.STROKE; strokeWidth = 2.0f; pathEffect = DashPathEffect(floatArrayOf(10f, 6f), 0f) }
    private val paintRsi = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F472B6"); style = Paint.Style.STROKE; strokeWidth = 2.0f }
    private val paintRsiZone = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(70, 148, 163, 184); style = Paint.Style.STROKE; strokeWidth = 1f; pathEffect = DashPathEffect(floatArrayOf(6f, 6f), 0f) }
    private val paintRsiBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(90, 15, 23, 42); style = Paint.Style.FILL }
    private val paintRsiTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#CBD5E1"); textSize = 18f; typeface = Typeface.MONOSPACE }
    private val paintMacdLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#60A5FA"); style = Paint.Style.STROKE; strokeWidth = 1.8f }
    private val paintMacdSignal = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F97316"); style = Paint.Style.STROKE; strokeWidth = 1.8f }
    private val paintMacdHistUp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(170, 34, 197, 94); style = Paint.Style.FILL }
    private val paintMacdHistDn = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(170, 239, 68, 68); style = Paint.Style.FILL }
    private val paintMacdBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(80, 15, 23, 42); style = Paint.Style.FILL }
    private val paintFibo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(140, 255, 214, 0); style = Paint.Style.STROKE; strokeWidth = 1.5f; pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f) }
    private val paintFiboTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFE082"); textSize = 18f; typeface = Typeface.MONOSPACE }
    private val paintCrosshair = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(180, 148, 163, 184); strokeWidth = 1.5f; pathEffect = DashPathEffect(floatArrayOf(8f, 6f), 0f) }
    private val paintHudBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(215, 10, 17, 32); style = Paint.Style.FILL }
    private val paintHudBorda = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#233862"); style = Paint.Style.STROKE; strokeWidth = 1.8f }
    private val paintHudTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E2E8F0"); textSize = 21f; typeface = Typeface.MONOSPACE }
    private val paintMaxMin = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 20f; typeface = Typeface.MONOSPACE }

    fun desenharAnaliseAvancada(
        canvas: Canvas,
        candles: List<CandleOhlcPonto>,
        larguraCandles: Float,
        alturaGrafico: Float,
        minPreco: Float,
        maxPreco: Float,
        passoX: Float,
        offsetX: Float,
        toqueX: Float?,
        toqueY: Float?,
        isLight: Boolean = false,
        incluirSubIndicadores: Boolean = true,
        // Períodos reais vindos do modal MEXC (fonte única das configurações), com defaults seguros.
        emaRapida: Int = 9,
        emaMedia: Int = 21,
        emaLonga: Int = 200,
        bbPeriodo: Int = 20,
        bbDesvio: Float = 2f
    ) {
        if (candles.size < 3 || maxPreco <= minPreco) return
        // Contraste adaptativo das linhas douradas no tema claro.
        paintEma200.color = if (isLight) Color.parseColor("#B45309") else Color.parseColor("#FACC15")
        paintFibo.color = if (isLight) Color.argb(150, 180, 83, 9) else Color.argb(140, 255, 214, 0)
        paintFiboTxt.color = if (isLight) Color.parseColor("#92400E") else Color.parseColor("#FFE082")

        if (isLight) {
            paintHudBg.color = Color.argb(235, 248, 250, 252)
            paintHudBorda.color = Color.parseColor("#CBD5E1")
            paintHudTxt.color = Color.parseColor("#0F172A")
            paintRsiBg.color = Color.argb(120, 226, 232, 240)
            paintMacdBg.color = Color.argb(120, 226, 232, 240)
            paintRsiTxt.color = Color.parseColor("#334155")
        } else {
            paintHudBg.color = Color.argb(215, 10, 17, 32)
            paintHudBorda.color = Color.parseColor("#233862")
            paintHudTxt.color = Color.parseColor("#E2E8F0")
            paintRsiBg.color = Color.argb(90, 15, 23, 42)
            paintMacdBg.color = Color.argb(80, 15, 23, 42)
            paintRsiTxt.color = Color.parseColor("#CBD5E1")
        }
        val range = maxPreco - minPreco
        fun precoParaY(p: Float): Float = alturaGrafico - ((p - minPreco) / range) * alturaGrafico

        val ema9Ativa = runCatching { TradingViewProWorkspaceEngine.isIndicadorAtivo("EMA_9") }.getOrDefault(mostrarEma9e21)
        val ema21Ativa = runCatching { TradingViewProWorkspaceEngine.isIndicadorAtivo("EMA_21") }.getOrDefault(mostrarEma9e21)
        val ema200Ativa = runCatching { TradingViewProWorkspaceEngine.isIndicadorAtivo("EMA_200") }.getOrDefault(false)
        val bbAtiva = runCatching { TradingViewProWorkspaceEngine.isIndicadorAtivo("BB_20") }.getOrDefault(false)
        val vwapAtiva = runCatching { TradingViewProWorkspaceEngine.isIndicadorAtivo("VWAP") }.getOrDefault(false)
        val rsiAtiva = runCatching { TradingViewProWorkspaceEngine.isIndicadorAtivo("RSI_14") }.getOrDefault(false)
        val macdAtiva = runCatching { TradingViewProWorkspaceEngine.isIndicadorAtivo("MACD") }.getOrDefault(false)

        if (bbAtiva) desenharBollinger(canvas, candles, passoX, offsetX, larguraCandles, ::precoParaY, bbPeriodo, bbDesvio)
        if (vwapAtiva) desenharVWAP(canvas, candles, passoX, offsetX, larguraCandles, ::precoParaY)
        if (ema200Ativa) desenharLinhaEma(canvas, candles, emaLonga.coerceAtLeast(2), paintEma200, passoX, offsetX, larguraCandles, ::precoParaY)
        if (ema9Ativa) desenharLinhaEma(canvas, candles, emaRapida.coerceAtLeast(2), paintEma9, passoX, offsetX, larguraCandles, ::precoParaY)
        if (ema21Ativa) desenharLinhaEma(canvas, candles, emaMedia.coerceAtLeast(2), paintEma21, passoX, offsetX, larguraCandles, ::precoParaY)

        if (mostrarFibonacciAuto) {
            val topo = candles.maxOf { it.high }
            val fundo = candles.minOf { it.low }
            val diff = topo - fundo
            if (diff > 0f) {
                val niveis = listOf(0.0f to "0%", 0.236f to "23.6%", 0.382f to "38.2%", 0.5f to "50%", 0.618f to "61.8%", 1.0f to "100%")
                for ((fator, label) in niveis) {
                    val precoNivel = topo - diff * fator
                    val y = precoParaY(precoNivel)
                    if (y in 20f..(alturaGrafico - 20f)) {
                        canvas.drawLine(8f, y, larguraCandles - 6f, y, paintFibo)
                        canvas.drawText("Fib $label  ${"%.2f".format(precoNivel)}", 14f, y - 5f, paintFiboTxt)
                    }
                }
            }
        }

        if (mostrarMaxMinSessao) {
            var idxMax = 0; var idxMin = 0
            candles.forEachIndexed { i, c -> if (c.high > candles[idxMax].high) idxMax = i; if (c.low < candles[idxMin].low) idxMin = i }
            val respiroEixo = 38f
            val xMax = offsetX + idxMax * passoX
            val yMax = precoParaY(candles[idxMax].high)
            val txtMax = "MAX ${"%.2f".format(candles[idxMax].high)}"
            if (xMax in 10f..(larguraCandles - 10f)) {
                paintMaxMin.color = Color.parseColor("#00E676")
                val xTxtMax = xMax.coerceIn(10f, (larguraCandles - paintMaxMin.measureText(txtMax) - respiroEixo).coerceAtLeast(10f))
                canvas.drawText(txtMax, xTxtMax, (yMax - 8f).coerceAtLeast(24f), paintMaxMin)
            }
            val xMin = offsetX + idxMin * passoX
            val yMin = precoParaY(candles[idxMin].low)
            val txtMin = "MIN ${"%.2f".format(candles[idxMin].low)}"
            if (xMin in 10f..(larguraCandles - 10f)) {
                paintMaxMin.color = Color.parseColor("#FF2E54")
                val xTxtMin = xMin.coerceIn(10f, (larguraCandles - paintMaxMin.measureText(txtMin) - respiroEixo).coerceAtLeast(10f))
                val yTxtMin = (yMin + 22f).takeIf { it <= alturaGrafico - 34f } ?: (yMin - 10f).coerceAtLeast(24f)
                canvas.drawText(txtMin, xTxtMin, yTxtMin, paintMaxMin)
            }
        }

        // RSI/MACD agora são desenhados nas faixas próprias (ResizablePaneAndSubIndicatorEngine).
        if (incluirSubIndicadores) {
            if (macdAtiva) desenharMacd(canvas, candles, larguraCandles, alturaGrafico, passoX, offsetX, rsiAtiva)
            if (rsiAtiva) desenharRsi(canvas, candles, larguraCandles, alturaGrafico, passoX, offsetX, macdAtiva)
        }

        if (toqueX != null && toqueY != null && toqueX in 0f..larguraCandles) {
            canvas.drawLine(toqueX, 0f, toqueX, alturaGrafico, paintCrosshair)
            canvas.drawLine(0f, toqueY, larguraCandles, toqueY, paintCrosshair)
            val idxSelecionado = (((toqueX - offsetX) / passoX).toInt()).coerceIn(0, candles.lastIndex)
            val c = candles[idxSelecionado]
            val varPct = if (c.open != 0f) ((c.close - c.open) / c.open) * 100f else 0f
            val sinal = if (varPct >= 0f) "+" else ""
            val txt = "O:${"%.2f".format(c.open)} H:${"%.2f".format(c.high)} L:${"%.2f".format(c.low)} C:${"%.2f".format(c.close)} ($sinal${"%.2f".format(varPct)}%)"
            val tw = paintHudTxt.measureText(txt)
            val box = RectF(14f, 14f, (tw + 38f).coerceAtMost(larguraCandles - 14f), 74f)
            canvas.drawRoundRect(box, 10f, 10f, paintHudBg)
            canvas.drawRoundRect(box, 10f, 10f, paintHudBorda)
            canvas.drawText(txt, box.left + 12f, box.top + 38f, paintHudTxt)
        }
    }

    private fun desenharLinhaEma(canvas: Canvas, candles: List<CandleOhlcPonto>, periodo: Int, paint: Paint, passoX: Float, offsetX: Float, limiteX: Float, precoParaY: (Float) -> Float) {
        if (candles.isEmpty()) return
        val k = 2f / (periodo + 1f)
        var ema = candles.first().close
        val path = Path(); var iniciou = false
        candles.forEachIndexed { idx, c ->
            ema = c.close * k + ema * (1f - k)
            val x = offsetX + idx * passoX
            val y = precoParaY(ema)
            if (x in -20f..(limiteX + 20f)) { if (!iniciou) { path.moveTo(x, y); iniciou = true } else path.lineTo(x, y) }
        }
        if (iniciou) canvas.drawPath(path, paint)
    }

    private fun desenharBollinger(
        canvas: Canvas,
        candles: List<CandleOhlcPonto>,
        passoX: Float,
        offsetX: Float,
        limiteX: Float,
        precoParaY: (Float) -> Float,
        periodo: Int = 20,
        desvio: Float = 2f
    ) {
        val p = periodo.coerceIn(2, 500)
        val mult = desvio.coerceIn(0.1f, 10f)
        if (candles.size < p) return
        val upper = Path(); val lower = Path(); val mid = Path()
        val upPts = mutableListOf<Pair<Float, Float>>()
        val loPts = mutableListOf<Pair<Float, Float>>()
        var ini = false
        for (i in candles.indices) {
            if (i < p - 1) continue
            var soma = 0f
            for (j in i - p + 1..i) soma += candles[j].close
            val media = soma / p
            var vari = 0f
            for (j in i - p + 1..i) { val d = candles[j].close - media; vari += d * d }
            val desvioPadrao = sqrt(vari / p)
            val u = media + mult * desvioPadrao
            val l = media - mult * desvioPadrao
            val x = offsetX + i * passoX
            if (x < -20f || x > limiteX + 20f) continue
            val yu = precoParaY(u); val yl = precoParaY(l); val ym = precoParaY(media)
            upPts.add(x to yu); loPts.add(x to yl)
            if (!ini) { upper.moveTo(x, yu); lower.moveTo(x, yl); mid.moveTo(x, ym); ini = true }
            else { upper.lineTo(x, yu); lower.lineTo(x, yl); mid.lineTo(x, ym) }
        }
        if (!ini) return
        if (upPts.isNotEmpty()) {
            val fillPath = Path()
            fillPath.moveTo(upPts.first().first, upPts.first().second)
            for (k in 1 until upPts.size) fillPath.lineTo(upPts[k].first, upPts[k].second)
            for (k in loPts.indices.reversed()) fillPath.lineTo(loPts[k].first, loPts[k].second)
            fillPath.close()
            canvas.drawPath(fillPath, paintBbFill)
        }
        canvas.drawPath(upper, paintBbBand)
        canvas.drawPath(lower, paintBbBand)
        canvas.drawPath(mid, paintBbMid)
    }

    private fun desenharVWAP(canvas: Canvas, candles: List<CandleOhlcPonto>, passoX: Float, offsetX: Float, limiteX: Float, precoParaY: (Float) -> Float) {
        val path = Path(); var iniciou = false
        var cumPV = 0f; var cumV = 0f
        candles.forEachIndexed { idx, c ->
            val typical = (c.high + c.low + c.close) / 3f
            val vol = if (c.volume > 0f) c.volume else 1f
            cumPV += typical * vol; cumV += vol
            val vwap = if (cumV > 0f) cumPV / cumV else typical
            val x = offsetX + idx * passoX
            val y = precoParaY(vwap)
            if (x in -20f..(limiteX + 20f)) { if (!iniciou) { path.moveTo(x, y); iniciou = true } else path.lineTo(x, y) }
        }
        if (iniciou) canvas.drawPath(path, paintVwap)
    }

    private fun desenharRsi(canvas: Canvas, candles: List<CandleOhlcPonto>, larguraCandles: Float, alturaGrafico: Float, passoX: Float, offsetX: Float, macdAtiva: Boolean = false) {
        val periodo = 14
        if (candles.size < periodo + 2) return
        val top = if (macdAtiva) alturaGrafico * 0.84f else alturaGrafico * 0.78f
        val bottom = alturaGrafico - 4f
        val h = bottom - top
        if (h < 20f) return
        canvas.drawRect(8f, top, larguraCandles - 8f, bottom, paintRsiBg)
        val y70 = bottom - (70f / 100f) * h
        val y30 = bottom - (30f / 100f) * h
        canvas.drawLine(8f, y70, larguraCandles - 8f, y70, paintRsiZone)
        canvas.drawLine(8f, y30, larguraCandles - 8f, y30, paintRsiZone)
        canvas.drawText("RSI(14)", (offsetX - passoX / 2f).coerceAtLeast(2f), top + 16f, paintRsiTxt)
        canvas.drawText("70", larguraCandles - 34f, y70 - 2f, paintRsiTxt)
        canvas.drawText("30", larguraCandles - 34f, y30 - 2f, paintRsiTxt)

        var gain = 0f; var loss = 0f
        for (i in 1..periodo) {
            val ch = candles[i].close - candles[i - 1].close
            if (ch >= 0) gain += ch else loss += -ch
        }
        var avgGain = gain / periodo
        var avgLoss = loss / periodo
        val path = Path(); var iniciou = false
        for (i in periodo + 1 until candles.size) {
            val ch = candles[i].close - candles[i - 1].close
            val g = if (ch > 0) ch else 0f
            val l = if (ch < 0) -ch else 0f
            avgGain = (avgGain * (periodo - 1) + g) / periodo
            avgLoss = (avgLoss * (periodo - 1) + l) / periodo
            val rs = if (avgLoss == 0f) 100f else avgGain / avgLoss
            val rsi = 100f - (100f / (1f + rs))
            val x = offsetX + i * passoX
            val y = bottom - (rsi.coerceIn(0f, 100f) / 100f) * h
            if (x in -20f..(larguraCandles + 20f)) { if (!iniciou) { path.moveTo(x, y); iniciou = true } else path.lineTo(x, y) }
        }
        if (iniciou) canvas.drawPath(path, paintRsi)
    }

    private fun desenharMacd(canvas: Canvas, candles: List<CandleOhlcPonto>, larguraCandles: Float, alturaGrafico: Float, passoX: Float, offsetX: Float, rsiAtiva: Boolean) {
        if (candles.size < 35) return
        val top = alturaGrafico * 0.78f
        val bottom = if (rsiAtiva) alturaGrafico * 0.83f else alturaGrafico - 4f
        val h = bottom - top
        if (h < 16f) return
        canvas.drawRect(8f, top, larguraCandles - 8f, bottom, paintMacdBg)
        // EMA helper
        fun emaSeries(period: Int): FloatArray {
            val out = FloatArray(candles.size)
            val k = 2f / (period + 1f)
            var e = candles.first().close
            for (i in candles.indices) { e = candles[i].close * k + e * (1f - k); out[i] = e }
            return out
        }
        val ema12 = emaSeries(12)
        val ema26 = emaSeries(26)
        val macd = FloatArray(candles.size) { i -> ema12[i] - ema26[i] }
        val signal = FloatArray(candles.size)
        val k9 = 2f / 10f
        var es = macd[0]
        for (i in macd.indices) { es = macd[i] * k9 + es * (1f - k9); signal[i] = es }
        var maxAbs = 0.0001f
        for (i in 26 until candles.size) { val hist = kotlin.math.abs(macd[i] - signal[i]); if (hist > maxAbs) maxAbs = hist; if (kotlin.math.abs(macd[i]) > maxAbs) maxAbs = kotlin.math.abs(macd[i]); if (kotlin.math.abs(signal[i]) > maxAbs) maxAbs = kotlin.math.abs(signal[i]) }
        fun y(v: Float): Float = top + h / 2f - (v / maxAbs) * (h / 2f * 0.9f)
        val y0 = y(0f)
        canvas.drawLine(8f, y0, larguraCandles - 8f, y0, paintRsiZone)
        canvas.drawText("MACD", (offsetX - passoX / 2f).coerceAtLeast(2f), top + 14f, paintRsiTxt)
        val pathM = Path(); val pathS = Path(); var im=false; var isS=false
        for (i in 26 until candles.size) {
            val x = offsetX + i * passoX
            if (x < -20f || x > larguraCandles + 20f) continue
            val hist = macd[i] - signal[i]
            val hy = y(hist)
            val barW = (passoX * 0.5f).coerceAtLeast(1f)
            val paintH = if (hist >= 0f) paintMacdHistUp else paintMacdHistDn
            canvas.drawRect(x - barW/2f, kotlin.math.min(y0, hy), x + barW/2f, kotlin.math.max(y0, hy), paintH)
            val ym = y(macd[i]); val ys = y(signal[i])
            if (!im) { pathM.moveTo(x, ym); im=true } else pathM.lineTo(x, ym)
            if (!isS) { pathS.moveTo(x, ys); isS=true } else pathS.lineTo(x, ys)
        }
        if (im) canvas.drawPath(pathM, paintMacdLine)
        if (isS) canvas.drawPath(pathS, paintMacdSignal)
    }
}
