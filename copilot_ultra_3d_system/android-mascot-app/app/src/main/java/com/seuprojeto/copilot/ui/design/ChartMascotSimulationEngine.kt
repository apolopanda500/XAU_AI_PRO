package com.seuprojeto.copilot.ui.design

import com.seuprojeto.copilot.SeriesIA
import com.seuprojeto.copilot.SetupMascote
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Cenário probabilístico gerado pelo motor do mascote.
 *
 * Não é um desenho: é uma simulação Monte Carlo por bootstrap dos retornos
 * históricos REAIS do ativo (preserva caudas gordas e volatilidade do momento),
 * com leve viés na direção do setup. Cada caminho é comparado com stop/alvos,
 * produzindo a probabilidade de cada desfecho.
 */
data class CenarioSimulado(
    val caminhos: List<DoubleArray>,   // preço absoluto em cada passo
    val caminhoMedio: DoubleArray,
    val probAlvo1: Int,
    val probAlvo2: Int,
    val probStop: Int,
    val probNeutro: Int,
    val passos: Int,
    val amostras: Int,
    val volatilidadeBarra: Double
) {
    val caminhoProvavel: String
        get() = when {
            probAlvo2 >= probStop && probAlvo2 >= probAlvo1 -> "ALVO 2"
            probAlvo1 >= probStop -> "ALVO 1"
            probStop > 0 -> "STOP"
            else -> "INDEFINIDO"
        }
}

object ChartMascotSimulationEngine {

    /**
     * @param series séries reais do gráfico (obtidas pelo MiniChartView)
     * @param setup cenário montado (entrada/stop/alvos)
     * @param amostras número de caminhos Monte Carlo
     * @param passos horizonte em candles
     */
    fun simular(
        series: SeriesIA,
        setup: SetupMascote,
        amostras: Int = 80,
        passos: Int = 48
    ): CenarioSimulado? {
        val closes = series.closes
        if (closes.size < 20) return null

        // 1) Retornos logarítmicos reais (bootstrap preserva a distribuição do ativo).
        val retornos = ArrayList<Double>(closes.size)
        for (i in 1 until closes.size) {
            val anterior = closes[i - 1]
            val atual = closes[i]
            if (anterior > 0.0 && atual > 0.0) {
                val r = ln(atual / anterior)
                if (r.isFinite()) retornos.add(r)
            }
        }
        if (retornos.size < 12) return null
        val recentes = retornos.takeLast(400)
        val sigma = desvioPadrao(recentes).coerceAtLeast(1e-6)
        val limite = sigma * 4.0

        // 2) Semente viva: cada execução gera caminhos e probabilidades diferentes.
        val rnd = Random(System.nanoTime() xor setup.criadoEm)

        // Viés pequeno e sorteado na direção do setup (tendência, nunca garantia).
        val magnitudeVies = sigma * (0.02 + rnd.nextDouble() * 0.08)
        val vies = when (setup.direcao) {
            "COMPRA" -> magnitudeVies
            "VENDA" -> -magnitudeVies
            else -> 0.0
        }

        val caminhos = ArrayList<DoubleArray>(amostras)
        val soma = DoubleArray(passos)
        var contaAlvo1 = 0
        var contaAlvo2 = 0
        var contaStop = 0
        var contaNeutro = 0

        val compra = setup.direcao == "COMPRA"
        val venda = setup.direcao == "VENDA"

        for (a in 0 until amostras) {
            val caminho = DoubleArray(passos)
            var preco = setup.entrada
            var stopAtingido = false
            var alvo1Atingido = false
            var alvo2Atingido = false

            for (s in 0 until passos) {
                val base = recentes[rnd.nextInt(recentes.size)].coerceIn(-limite, limite)
                preco *= exp(base + vies)
                caminho[s] = preco
                soma[s] += preco

                if (!stopAtingido) {
                    val bateuStop = if (compra) preco <= setup.stop else if (venda) preco >= setup.stop else abs(preco - setup.stop) <= 1e-12
                    val bateuAlvo1 = if (compra) preco >= setup.alvo1 else if (venda) preco <= setup.alvo1 else false
                    val bateuAlvo2 = if (compra) preco >= setup.alvo2 else if (venda) preco <= setup.alvo2 else false
                    if (bateuStop) {
                        stopAtingido = true
                    } else {
                        if (bateuAlvo1) alvo1Atingido = true
                        if (bateuAlvo2) alvo2Atingido = true
                    }
                }
            }

            when {
                alvo2Atingido && !stopAtingido -> contaAlvo2++
                alvo1Atingido && !stopAtingido -> contaAlvo1++
                stopAtingido -> contaStop++
                else -> contaNeutro++
            }
            caminhos.add(caminho)
        }

        val media = DoubleArray(passos) { soma[it] / amostras }

        return CenarioSimulado(
            caminhos = caminhos,
            caminhoMedio = media,
            probAlvo1 = (contaAlvo1 * 100.0 / amostras).toInt(),
            probAlvo2 = (contaAlvo2 * 100.0 / amostras).toInt(),
            probStop = (contaStop * 100.0 / amostras).toInt(),
            probNeutro = (contaNeutro * 100.0 / amostras).toInt(),
            passos = passos,
            amostras = amostras,
            volatilidadeBarra = sigma
        )
    }

    private fun desvioPadrao(valores: List<Double>): Double {
        if (valores.isEmpty()) return 0.0
        val media = valores.average()
        var soma = 0.0
        for (v in valores) {
            val d = v - media
            soma += d * d
        }
        return sqrt(soma / valores.size)
    }
}
