package com.seuprojeto.copilot.ui.design

import com.seuprojeto.copilot.SeriesIA
import com.seuprojeto.copilot.SetupMascote
import com.seuprojeto.copilot.TechnicalAnalysis
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

/**
 * Motor do mascote de gráfico: parte do TechnicalAnalysis (ADX/EMA/RSI/ATR reais)
 * e enriquece com estrutura de swing, confluências e alvos escalonados.
 * Nenhuma ordem é enviada aqui — apenas o cenário é montado para o trader decidir.
 */
object ChartMascotSetupEngine {

    private fun f2(v: Double): String = String.format(Locale.US, "%.2f", v)
    private fun f1(v: Double): String = String.format(Locale.US, "%.1f", v)

    fun montar(series: SeriesIA, timeframe: String): SetupMascote? {
        val n = minOf(series.opens.size, series.highs.size, series.lows.size, series.closes.size)
        if (n < 40) return null

        val opens = series.opens.takeLast(n)
        val highs = series.highs.takeLast(n)
        val lows = series.lows.takeLast(n)
        val closes = series.closes.takeLast(n)

        val base = TechnicalAnalysis.analisar(opens, highs, lows, closes) ?: return null
        val atr = atr(highs, lows, closes, 14).coerceAtLeast(closes.last() * 0.0004)
        val ema9 = emaLast(closes, 9)
        val ema21 = emaLast(closes, 21)
        val ema200 = emaLast(closes, 200)
        val rsi = rsiLast(closes, 14)
        val macd = macdHistograma(closes)
        val swingAlto = highs.takeLast(minOf(40, n)).max()
        val swingBaixo = lows.takeLast(minOf(40, n)).min()
        val volumeMedio = series.volumes.takeLast(minOf(20, series.volumes.size))
            .filter { it.isFinite() && it > 0.0 }
            .let { if (it.isEmpty()) 0.0 else it.average() }
        val volumeAtual = series.volumes.lastOrNull { it.isFinite() } ?: 0.0

        val preco = closes.last()
        val direcao = base.direcao
        val confluencias = mutableListOf<String>()

        if (ema9 > ema21) confluencias.add("EMA9 acima da EMA21 (momento comprador)") else confluencias.add("EMA9 abaixo da EMA21 (momento vendedor)")
        if (ema21 > ema200) confluencias.add("EMA21 acima da EMA200 (estrutura de alta)") else confluencias.add("EMA21 abaixo da EMA200 (estrutura de baixa)")
        confluencias.add("RSI 14 em ${f1(rsi)}")
        if (macd > 0.0) confluencias.add("Histograma MACD positivo") else confluencias.add("Histograma MACD negativo")
        if (volumeMedio > 0.0) {
            val fator = volumeAtual / volumeMedio
            confluencias.add("Volume ${f2(fator)}x a média de 20 velas")
        }
        confluencias.add("Swing recente: ${f2(swingBaixo)} – ${f2(swingAlto)}")

        val entrada: Double
        val stop: Double
        val alvo1: Double
        val alvo2: Double
        if (base.direcao == "COMPRA") {
            entrada = preco
            // Stop estrutural (swing/ATR) com limite de risco para caber na tela e
            // manter R:R coerente: nunca além de 2,6 ATR da entrada.
            val estrutural = minOf(preco - 1.5 * atr, swingBaixo - 0.15 * atr)
            stop = maxOf(estrutural, preco - 2.6 * atr)
            alvo1 = preco + 2.0 * atr
            alvo2 = preco + 3.6 * atr
        } else if (base.direcao == "VENDA") {
            entrada = preco
            val estrutural = maxOf(preco + 1.5 * atr, swingAlto + 0.15 * atr)
            stop = minOf(estrutural, preco + 2.6 * atr)
            alvo1 = preco - 2.0 * atr
            alvo2 = preco - 3.6 * atr
        } else {
            // Sem operação: o mascote desenha a faixa de decisão e explica o gatilho.
            entrada = preco
            stop = preco - 1.5 * atr
            alvo1 = preco + 1.5 * atr
            alvo2 = preco + 2.5 * atr
        }

        val risco = abs(entrada - stop).takeIf { it > 0.0 } ?: (atr * 1.5)
        val rr1 = abs(alvo1 - entrada) / risco
        val rr2 = abs(alvo2 - entrada) / risco

        val narrativa = buildString {
            append(base.nome).append(". ")
            append("Preço ").append(f2(preco))
            if (base.direcao == "COMPRA" || base.direcao == "VENDA") {
                append(" · entrada ").append(f2(entrada))
                append(" · stop ").append(f2(stop))
                append(" · alvo 1 ").append(f2(alvo1)).append(" (R:R ").append(f1(rr1)).append(")")
                append(" · alvo 2 ").append(f2(alvo2)).append(" (R:R ").append(f1(rr2)).append("). ")
            } else {
                append(". Sem gatilho agora: aguardar rompimento de ")
                append(f2(swingBaixo)).append(" ou ").append(f2(swingAlto)).append(". ")
            }
            append(base.explicacao)
        }

        return SetupMascote(
            simbolo = series.simbolo,
            timeframe = timeframe,
            direcao = direcao,
            nome = base.nome,
            entrada = entrada,
            stop = stop,
            alvo1 = alvo1,
            alvo2 = alvo2,
            confianca = base.confianca,
            racional = narrativa,
            confluencias = confluencias
        )
    }

    // ---------- indicadores ----------

    private fun emaLast(values: List<Double>, period: Int): Double {
        if (values.isEmpty()) return 0.0
        val p = period.coerceAtLeast(1)
        val k = 2.0 / (p + 1)
        var prev = values.first()
        for (i in 1 until values.size) {
            prev = values[i] * k + prev * (1 - k)
        }
        return prev
    }

    private fun rsiLast(close: List<Double>, period: Int): Double {
        if (close.size < period + 1) return 50.0
        var gain = 0.0
        var loss = 0.0
        for (i in 1 until close.size) {
            val d = close[i] - close[i - 1]
            val g = if (d > 0) d else 0.0
            val l = if (d < 0) -d else 0.0
            if (i <= period) {
                gain += g
                loss += l
                if (i == period) {
                    gain /= period
                    loss /= period
                }
            } else {
                gain = (gain * (period - 1) + g) / period
                loss = (loss * (period - 1) + l) / period
            }
        }
        return if (loss == 0.0) 100.0 else 100.0 - 100.0 / (1.0 + gain / loss)
    }

    private fun macdHistograma(close: List<Double>): Double {
        if (close.size < 35) return 0.0
        val rapida = emaSerie(close, 12)
        val lenta = emaSerie(close, 26)
        val macd = DoubleArray(close.size) { rapida[it] - lenta[it] }
        var sinal = macd[0]
        val k = 2.0 / 10.0
        for (i in 1 until macd.size) sinal = macd[i] * k + sinal * (1 - k)
        return macd.last() - sinal
    }

    private fun emaSerie(values: List<Double>, period: Int): DoubleArray {
        val out = DoubleArray(values.size)
        if (values.isEmpty()) return out
        val p = period.coerceAtLeast(1)
        val k = 2.0 / (p + 1)
        var prev = values.first()
        out[0] = prev
        for (i in 1 until values.size) {
            prev = values[i] * k + prev * (1 - k)
            out[i] = prev
        }
        return out
    }

    private fun atr(high: List<Double>, low: List<Double>, close: List<Double>, period: Int): Double {
        val n = minOf(high.size, low.size, close.size)
        if (n < period + 1) return 0.0
        val trs = ArrayList<Double>(n)
        for (i in 1 until n) {
            trs.add(
                max(
                    high[i] - low[i],
                    max(abs(high[i] - close[i - 1]), abs(low[i] - close[i - 1]))
                )
            )
        }
        var atr = trs.take(period).average()
        for (i in period until trs.size) {
            atr = (atr * (period - 1) + trs[i]) / period
        }
        return atr
    }
}
