package com.seuprojeto.copilot

import kotlin.math.abs

/**
 * Setup montado pelo mascote dentro do gráfico (aba Mercado e Tela Cheia).
 * Todos os níveis são preços reais derivados dos candles visíveis + ATR.
 */
data class SetupMascote(
    val simbolo: String,
    val timeframe: String,
    val direcao: String,          // "COMPRA" | "VENDA" | "NEUTRO"
    val nome: String,
    val entrada: Double,
    val stop: Double,
    val alvo1: Double,
    val alvo2: Double,
    val confianca: Int,           // 0-100
    val racional: String,
    val confluencias: List<String>,
    val criadoEm: Long = System.currentTimeMillis()
) {
    val risco: Double get() = abs(entrada - stop)
    val rr1: Double get() = if (risco > 0.0) abs(alvo1 - entrada) / risco else 0.0
    val rr2: Double get() = if (risco > 0.0) abs(alvo2 - entrada) / risco else 0.0
    val operavel: Boolean get() = direcao == "COMPRA" || direcao == "VENDA"
}

/** Instantâneo das séries do gráfico para a análise do mascote (sem expor listas mutáveis). */
data class SeriesIA(
    val opens: List<Double>,
    val highs: List<Double>,
    val lows: List<Double>,
    val closes: List<Double>,
    val volumes: List<Double>,
    val simbolo: String
)

/**
 * Fases da operação ao vivo encenada pelo mascote DENTRO do gráfico.
 * É execução visual (nenhuma ordem real): abrir, segurar, mover stop,
 * realizar parcial, buscar alvo 2 e encerrar.
 */
enum class FaseOperacaoMascote {
    ABRINDO,
    SEGURANDO,
    MOVENDO_STOP,
    ALVO1,
    REALIZANDO,
    ALVO2,
    FECHADO
}
