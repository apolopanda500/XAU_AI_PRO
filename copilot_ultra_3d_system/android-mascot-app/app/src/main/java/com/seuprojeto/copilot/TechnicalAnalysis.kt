/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Motor de análise técnica REAL — 10/10)
 * ============================================================================
 */

package com.seuprojeto.copilot

import java.util.Locale
import kotlin.math.abs

object TechnicalAnalysis {

    data class Setup(
        val nome: String,
        val direcao: String,          // "COMPRA" | "VENDA" | "NEUTRO"
        val regime: String,
        val adx: Double,
        val ema20: Double,
        val ema100: Double,
        val rsi: Double,
        val atr: Double,
        val entrada: Double,
        val stopLoss: Double,
        val takeProfit: Double,
        val confianca: Int,           // 0-100
        val explicacao: String,
        val timestamp: Long
    )

    private fun f1(v: Double): String = String.format(Locale.US, "%.1f", v)
    private fun f2(v: Double): String = String.format(Locale.US, "%.2f", v)

    /** Substitui NaN/Infinity pelo último valor finito válido (nunca propaga NaN p/ entrada/stop/alvo). */
    private fun sanitizarSerie(values: List<Double>): List<Double> {
        var ultimoValido = 1.0
        return values.map { v ->
            if (v.isFinite()) {
                ultimoValido = v
                v
            } else ultimoValido
        }
    }

    fun analisar(open: List<Double>, high: List<Double>, low: List<Double>, close: List<Double>): Setup? {
        val n = minOf(open.size, high.size, low.size, close.size)
        if (n < 30) return null

        val hSub = sanitizarSerie(if (high.size == n) high else high.takeLast(n))
        val lSub = sanitizarSerie(if (low.size == n) low else low.takeLast(n))
        val cSub = sanitizarSerie(if (close.size == n) close else close.takeLast(n))

        val ema20 = ema(cSub, 20).last()
        val ema100 = ema(cSub, minOf(100, n - 1)).last()
        val rsi = rsi(cSub, 14).last()
        val adx = adx(hSub, lSub, cSub, 14)
        val atr = atr(hSub, lSub, cSub, 14).last()
        val preco = cSub.last()
        if (!preco.isFinite() || preco <= 0.0) return null

        val tendenciaAlta = ema20 > ema100
        val tendenciaBaixa = ema20 < ema100
        val lateral = adx < 20.0

        return when {
            lateral && rsi < 30.0 -> Setup(
                "Reversão de Sobrevendido", "COMPRA", "Lateral (ADX ${f1(adx)})",
                adx, ema20, ema100, rsi, atr,
                entrada = preco, stopLoss = preco - 1.5 * atr, takeProfit = preco + 2.0 * atr,
                confianca = (60 + (30 - rsi)).toInt().coerceIn(55, 90),
                explicacao = "RSI ${f1(rsi)} em sobrevenda num regime lateral — compra de fundo com alvo na média.",
                timestamp = System.currentTimeMillis()
            )
            lateral && rsi > 70.0 -> Setup(
                "Reversão de Sobrecomprado", "VENDA", "Lateral (ADX ${f1(adx)})",
                adx, ema20, ema100, rsi, atr,
                entrada = preco, stopLoss = preco + 1.5 * atr, takeProfit = preco - 2.0 * atr,
                confianca = (60 + (rsi - 70)).toInt().coerceIn(55, 90),
                explicacao = "RSI ${f1(rsi)} em sobrecompra num regime lateral — venda de topo com alvo na média.",
                timestamp = System.currentTimeMillis()
            )
            lateral -> Setup(
                "Aguardar Rompimento", "NEUTRO", "Lateral (ADX ${f1(adx)})",
                adx, ema20, ema100, rsi, atr,
                entrada = preco, stopLoss = 0.0, takeProfit = 0.0,
                confianca = 40,
                explicacao = "ADX ${f1(adx)} < 20: mercado sem força. Sem entrada — aguardar rompimento ou RSI extremo.",
                timestamp = System.currentTimeMillis()
            )
            adx >= 20.0 && tendenciaAlta && rsi in 40.0..68.0 -> Setup(
                "Trend Rider · Pullback na EMA20", "COMPRA", "Tendência de ALTA (ADX ${f1(adx)})",
                adx, ema20, ema100, rsi, atr,
                entrada = preco, stopLoss = preco - 1.5 * atr, takeProfit = preco + 2.5 * atr,
                confianca = (55 + adx / 2 + (68 - rsi) / 4).toInt().coerceIn(55, 95),
                explicacao = "EMA20 (${f2(ema20)}) acima da EMA100 (${f2(ema100)}), ADX ${f1(adx)} — compra na tendência com stop de 1,5 ATR e alvo de 2,5 ATR.",
                timestamp = System.currentTimeMillis()
            )
            adx >= 25.0 && tendenciaAlta && rsi > 68.0 -> Setup(
                "Momentum de Rompimento", "COMPRA", "Tendência forte de ALTA (ADX ${f1(adx)})",
                adx, ema20, ema100, rsi, atr,
                entrada = preco, stopLoss = preco - 2.0 * atr, takeProfit = preco + 3.0 * atr,
                confianca = (65 + (rsi - 68)).toInt().coerceIn(60, 92),
                explicacao = "ADX ${f1(adx)} com RSI ${f1(rsi)}: força compradora dominante — rompimento com stop largo (2 ATR) e alvo 3 ATR.",
                timestamp = System.currentTimeMillis()
            )
            adx >= 20.0 && tendenciaBaixa && rsi in 32.0..60.0 -> Setup(
                "Trend Rider · Pullback na EMA20", "VENDA", "Tendência de BAIXA (ADX ${f1(adx)})",
                adx, ema20, ema100, rsi, atr,
                entrada = preco, stopLoss = preco + 1.5 * atr, takeProfit = preco - 2.5 * atr,
                confianca = (55 + adx / 2 + (rsi - 32) / 4).toInt().coerceIn(55, 95),
                explicacao = "EMA20 abaixo da EMA100, ADX ${f1(adx)} — venda na tendência com stop de 1,5 ATR e alvo de 2,5 ATR.",
                timestamp = System.currentTimeMillis()
            )
            adx >= 25.0 && tendenciaBaixa && rsi < 32.0 -> Setup(
                "Momentum de Rompimento", "VENDA", "Tendência forte de BAIXA (ADX ${f1(adx)})",
                adx, ema20, ema100, rsi, atr,
                entrada = preco, stopLoss = preco + 2.0 * atr, takeProfit = preco - 3.0 * atr,
                confianca = (65 + (32 - rsi)).toInt().coerceIn(60, 92),
                explicacao = "ADX ${f1(adx)} com RSI ${f1(rsi)}: força vendedora dominante — rompimento com stop largo (2 ATR) e alvo 3 ATR.",
                timestamp = System.currentTimeMillis()
            )
            tendenciaAlta && rsi > 70.0 -> Setup(
                "Exaustão de Compra — Cautela", "NEUTRO", "Alta esticada (RSI ${f1(rsi)})",
                adx, ema20, ema100, rsi, atr,
                entrada = preco, stopLoss = 0.0, takeProfit = 0.0,
                confianca = 45,
                explicacao = "RSI ${f1(rsi)} em sobrecompra na alta — não perseguir, aguardar pullback para a EMA20.",
                timestamp = System.currentTimeMillis()
            )
            else -> Setup(
                "Tendência de BAIXA Frágil", "VENDA", "Baixa sem força (ADX ${f1(adx)})",
                adx, ema20, ema100, rsi, atr,
                entrada = preco, stopLoss = preco + 1.5 * atr, takeProfit = preco - 2.0 * atr,
                confianca = 52,
                explicacao = "EMA20 abaixo da EMA100 mas ADX fraco — operação pequena ou aguardar confirmação.",
                timestamp = System.currentTimeMillis()
            )
        }
    }

    fun riscoRetorno(setup: Setup): Double? {
        val risco = abs(setup.entrada - setup.stopLoss)
        val retorno = abs(setup.takeProfit - setup.entrada)
        if (risco <= 0.0 || retorno <= 0.0) return null
        return retorno / risco
    }

    fun resumoSetup(setup: Setup): String {
        val rr = riscoRetorno(setup)
        val rrTxt = rr?.let { " · R:R ${f2(it)}" } ?: ""
        return "${setup.nome} | ${setup.direcao} | conf ${setup.confianca}%$rrTxt"
    }

    // ---------- indicadores ----------

    private fun ema(values: List<Double>, period: Int): List<Double> {
        val p = period.coerceAtLeast(1)
        val k = 2.0 / (p + 1)
        val out = ArrayList<Double>(values.size)
        var prev = if (values.isEmpty() || !values.first().isFinite()) 0.0 else values.first()
        out.add(prev)
        for (i in 1 until values.size) {
            val v = if (values[i].isFinite()) values[i] else prev
            prev = v * k + prev * (1 - k)
            out.add(prev)
        }
        return out
    }

    private fun rsi(close: List<Double>, period: Int): List<Double> {
        val out = MutableList(close.size) { 50.0 }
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
            if (i >= period) {
                out[i] = if (loss == 0.0) 100.0 else 100.0 - 100.0 / (1.0 + gain / loss)
            }
        }
        return out
    }

    private fun atr(high: List<Double>, low: List<Double>, close: List<Double>, period: Int): List<Double> {
        val trs = ArrayList<Double>(close.size)
        trs.add(high[0] - low[0])
        for (i in 1 until close.size) {
            trs.add(
                maxOf(
                    high[i] - low[i],
                    abs(high[i] - close[i - 1]),
                    abs(low[i] - close[i - 1])
                )
            )
        }
        val out = MutableList(trs.size) { trs[0] }
        var prev = trs[0]
        for (i in 1 until trs.size) {
            prev = if (i < period) (prev * i + trs[i]) / (i + 1) else (prev * (period - 1) + trs[i]) / period
            out[i] = prev
        }
        return out
    }

    private fun adx(high: List<Double>, low: List<Double>, close: List<Double>, period: Int): Double {
        val n = close.size
        if (n < period * 2 + 1) return 15.0
        val plusDM = DoubleArray(n)
        val minusDM = DoubleArray(n)
        val tr = DoubleArray(n)
        for (i in 1 until n) {
            val up = high[i] - high[i - 1]
            val down = low[i - 1] - low[i]
            plusDM[i] = if (up > down && up > 0) up else 0.0
            minusDM[i] = if (down > up && down > 0) down else 0.0
            tr[i] = maxOf(high[i] - low[i], abs(high[i] - close[i - 1]), abs(low[i] - close[i - 1]))
        }
        var atrS = 0.0
        var plusS = 0.0
        var minusS = 0.0
        for (i in 1..period) {
            atrS += tr[i]
            plusS += plusDM[i]
            minusS += minusDM[i]
        }
        val dx = DoubleArray(n)
        for (i in (period + 1) until n) {
            atrS = atrS - atrS / period + tr[i]
            plusS = plusS - plusS / period + plusDM[i]
            minusS = minusS - minusS / period + minusDM[i]
            if (atrS > 0.0) {
                val pdi = 100.0 * plusS / atrS
                val mdi = 100.0 * minusS / atrS
                val sum = pdi + mdi
                dx[i] = if (sum > 0.0) 100.0 * abs(pdi - mdi) / sum else 0.0
            }
        }
        // Suavização Wilder oficial do ADX
        var adxVal = 0.0
        for (i in (period + 1)..(period * 2)) adxVal += dx[i]
        adxVal /= period
        for (i in (period * 2 + 1) until n) {
            adxVal = ((adxVal * (period - 1)) + dx[i]) / period
        }
        return adxVal
    }
}
