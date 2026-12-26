package com.seuprojeto.copilot.ui.design

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

enum class TimeframeTv(val label: String, val fatorAgrupamento: Int) {
    M1("1m", 1), M5("5m", 2), M15("15m", 3), H1("1H", 4), H4("4H", 6), D1("1D", 8)
}

enum class FormatoGraficoTv(val label: String) {
    CANDLES("Candles"), HEIKIN_ASHI("Heikin-Ashi"), AREA_LINHA("Área"), BARRAS_OHLC("Barras")
}

data class OhlcSerie(
    val open: List<Double>, val high: List<Double>, val low: List<Double>,
    val close: List<Double>, val volume: List<Double>, val times: List<Long>
)

object TradingViewProFeaturesEngine {

    var timeframeAtual: TimeframeTv = TimeframeTv.M15
    var formatoAtual: FormatoGraficoTv = FormatoGraficoTv.CANDLES
    var ativoComparadoNome: String? = null
    var serieComparadaNormalizada: List<Double> = emptyList()
    var exibirBollinger: Boolean = false
    var exibirRsiSubpainel: Boolean = false

    fun processarParaExibicao(open: List<Double>, high: List<Double>, low: List<Double>, close: List<Double>, volume: List<Double>, times: List<Long>): OhlcSerie {
        if (close.isEmpty()) return OhlcSerie(open, high, low, close, volume, times)
        val passo = timeframeAtual.fatorAgrupamento
        val agrupado = if (passo <= 1 || close.size < passo * 4) {
            OhlcSerie(open, high, low, close, volume, times)
        } else {
            val o = mutableListOf<Double>(); val h = mutableListOf<Double>(); val l = mutableListOf<Double>()
            val c = mutableListOf<Double>(); val v = mutableListOf<Double>(); val t = mutableListOf<Long>()
            var i = 0
            while (i < close.size) {
                val end = min(close.size, i + passo)
                o.add(open[i]); c.add(close[end - 1])
                h.add((i until end).maxOf { high[it] }); l.add((i until end).minOf { low[it] })
                v.add((i until end).sumOf { if (it < volume.size) volume[it] else 0.0 })
                t.add(if (i < times.size) times[i] else 0L)
                i = end
            }
            OhlcSerie(o, h, l, c, v, t)
        }
        if (formatoAtual != FormatoGraficoTv.HEIKIN_ASHI) return agrupado
        val haO = mutableListOf<Double>(); val haH = mutableListOf<Double>(); val haL = mutableListOf<Double>(); val haC = mutableListOf<Double>()
        var prevO = agrupado.open.first(); var prevC = agrupado.close.first()
        for (idx in agrupado.close.indices) {
            val co = agrupado.open[idx]; val ch = agrupado.high[idx]; val cl = agrupado.low[idx]; val cc = agrupado.close[idx]
            val hac = (co + ch + cl + cc) / 4.0
            val hao = if (idx == 0) (co + cc) / 2.0 else (prevO + prevC) / 2.0
            haO.add(hao); haC.add(hac); haH.add(max(ch, max(hao, hac))); haL.add(min(cl, min(hao, hac)))
            prevO = hao; prevC = hac
        }
        return OhlcSerie(haO, haH, haL, haC, agrupado.volume, agrupado.times)
    }

    fun calcularBollinger(closes: List<Double>, periodo: Int = 20, desvios: Double = 2.0): Triple<List<Double>, List<Double>, List<Double>> {
        val sup = mutableListOf<Double>(); val mid = mutableListOf<Double>(); val inf = mutableListOf<Double>()
        for (i in closes.indices) {
            val ini = (i - periodo + 1).coerceAtLeast(0)
            val janela = closes.subList(ini, i + 1)
            val media = janela.average()
            val sd = sqrt(janela.sumOf { (it - media) * (it - media) } / janela.size.coerceAtLeast(1))
            mid.add(media); sup.add(media + desvios * sd); inf.add(media - desvios * sd)
        }
        return Triple(sup, mid, inf)
    }

    fun calcularRsi(closes: List<Double>, periodo: Int = 14): List<Double> {
        if (closes.size < 2) return List(closes.size) { 50.0 }
        val rsi = mutableListOf(50.0); var gM = 0.0; var lM = 0.0
        for (i in 1 until closes.size) {
            val diff = closes[i] - closes[i - 1]
            val g = if (diff > 0) diff else 0.0; val l = if (diff < 0) -diff else 0.0
            if (i <= periodo) { gM = ((gM * (i - 1)) + g) / i; lM = ((lM * (i - 1)) + l) / i }
            else { gM = (gM * (periodo - 1) + g) / periodo; lM = (lM * (periodo - 1) + l) / periodo }
            val rs = if (lM == 0.0) 100.0 else gM / lM
            rsi.add((100.0 - (100.0 / (1.0 + rs))).coerceIn(0.0, 100.0))
        }
        return rsi
    }

    fun prepararComparacao(nomeAtivo2: String, closesAtivo1: List<Double>, closesAtivo2: List<Double>) {
        if (closesAtivo1.isEmpty() || closesAtivo2.isEmpty()) { limparComparacao(); return }
        val base1 = closesAtivo1.first().coerceAtLeast(0.0001)
        val base2 = closesAtivo2.first().coerceAtLeast(0.0001)
        ativoComparadoNome = nomeAtivo2
        serieComparadaNormalizada = closesAtivo2.map { p2 -> base1 * (1.0 + ((p2 - base2) / base2)) }
    }

    fun limparComparacao() { ativoComparadoNome = null; serieComparadaNormalizada = emptyList() }
}
