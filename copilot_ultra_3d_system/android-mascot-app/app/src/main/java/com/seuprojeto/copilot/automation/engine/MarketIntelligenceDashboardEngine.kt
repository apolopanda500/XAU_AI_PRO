package com.seuprojeto.copilot.automation.engine

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.seuprojeto.copilot.MarketData
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class EstadoInteligenciaMercado(
    val rsi14: Double?,
    val tendencia: String, // "UP", "DOWN", "NEUTRAL", "SEM DADOS"
    val ultimaMudancaTexto: String,
    val supplyTopo: Double,
    val supplyBase: Double,
    val demandTopo: Double,
    val demandBase: Double
)

data class ItemMacroMercado(
    val simbolo: String,
    val preco: Double?,
    val variacaoPct: Double?,
    val origem: String = ""
)

data class TendenciaTimeframe(
    val id: String,
    val rotulo: String,
    val tendencia: String, // "UP", "DOWN", "NEUTRAL", "SEM DADOS"
    val variacaoPct: Double?,
    val fonte: String = ""
)

data class BitcoinMarketCapDominance(
    val marketCapUsd: Double?,
    val btcDominancePct: Double?,
    val marketCapVariacao24hPct: Double? = null
)

/**
 * Market Intelligence (dados reais; sem séries ou números inventados):
 * RSI(14) Wilder, Supply & Demand, Condição/Reversão, Multi-Timeframe,
 * Painel Macro e Bitcoin Market Cap / Dominance quando a fonte responder.
 */
object MarketIntelligenceDashboardEngine {

    @Volatile var alertasVozAtivos: Boolean = false // Desligado por padrão: nunca fala sozinho
    @Volatile private var ultimoSinalFalado: String = ""
    @Volatile private var ultimoAlertaVozElapsedMs: Long = 0L
    @Volatile private var ultimoEstado: EstadoInteligenciaMercado? = null

    // Cache por assinatura dos dados: pan/zoom redesenha a 60 FPS sem recalcular
    // RSI(14)/Supply/Demand quando os candles não mudaram entre um frame e outro.
    @Volatile private var cacheEstadoMercado: EstadoInteligenciaMercado? = null
    @Volatile private var cacheAssinaturaMercado: Long = Long.MIN_VALUE

    // Últimos resumos reais carregados (painel lateral da tela cheia lê daqui, sem rede).
    @Volatile private var ultimoMacroCache: List<ItemMacroMercado> = emptyList()
    @Volatile private var ultimoBtcCapCache: BitcoinMarketCapDominance? = null

    private val paintSupplyZone = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(46, 239, 68, 68)
        style = Paint.Style.FILL
    }
    private val paintDemandZone = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(46, 16, 185, 129)
        style = Paint.Style.FILL
    }
    private val paintNivelLinha = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f
        pathEffect = DashPathEffect(floatArrayOf(8f, 6f), 0f)
    }
    private val paintHeatColuna = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val paintHeatTexto = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = 18f
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    private val paintBadgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val paintBadgeTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 17f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    }
    private val paintInfoTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E2E8F0")
        textSize = 16f
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    // Painel de observacao automatica (estilo "AI Observation" do dashboard de referencia).
    private val paintObsTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#C084FC")
        textSize = 15f
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    private val rectTmp = RectF()

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .build()

    /** Calcula RSI(14) Wilder real. `null` indica dados insuficientes, nunca RSI inventado. */
    fun calcularRsi14(candles: List<FloatArray>): Double? {
        if (candles.size < 15) return null
        var avgGain = 0.0
        var avgLoss = 0.0
        for (i in 1..14) {
            val diff = candles[i][3].toDouble() - candles[i - 1][3].toDouble()
            if (diff >= 0.0) avgGain += diff else avgLoss += abs(diff)
        }
        avgGain /= 14.0
        avgLoss /= 14.0
        var rsi = rsiDeMedias(avgGain, avgLoss)

        for (i in 15 until candles.size) {
            val diff = candles[i][3].toDouble() - candles[i - 1][3].toDouble()
            val ganho = max(diff, 0.0)
            val perda = max(-diff, 0.0)
            avgGain = ((avgGain * 13.0) + ganho) / 14.0
            avgLoss = ((avgLoss * 13.0) + perda) / 14.0
            rsi = rsiDeMedias(avgGain, avgLoss)
        }
        return if (rsi.isFinite()) rsi.coerceIn(0.0, 100.0) else null
    }

    private fun rsiDeMedias(avgGain: Double, avgLoss: Double): Double = when {
        avgGain == 0.0 && avgLoss == 0.0 -> 50.0
        avgLoss == 0.0 -> 100.0
        avgGain == 0.0 -> 0.0
        else -> 100.0 - (100.0 / (1.0 + (avgGain / avgLoss)))
    }

    fun analisarEstruturaMercado(candles: List<FloatArray>): EstadoInteligenciaMercado {
        if (candles.isEmpty()) {
            return EstadoInteligenciaMercado(null, "SEM DADOS", "Aguardando candles", 0.0, 0.0, 0.0, 0.0)
        }

        // Assinatura leve: tamanho + OHLC do candle em formação + closes de referência.
        // O histórico fechado é imutável; só o último candle muda entre ticks.
        val ult = candles.last()
        val prev2 = candles.getOrNull(candles.size - 2)
        val prev4 = candles.getOrNull(candles.size - 4)
        var assinatura = candles.size.toLong() * 1000003L
        assinatura = assinatura * 31L + ult[0].toDouble().toBits()
        assinatura = assinatura * 31L + ult[1].toDouble().toBits()
        assinatura = assinatura * 31L + ult[2].toDouble().toBits()
        assinatura = assinatura * 31L + ult[3].toDouble().toBits()
        if (prev2 != null) assinatura = assinatura * 31L + prev2[3].toDouble().toBits()
        if (prev4 != null) assinatura = assinatura * 31L + prev4[3].toDouble().toBits()
        val cacheHit = cacheEstadoMercado
        if (cacheHit != null && assinatura == cacheAssinaturaMercado) return cacheHit

        val rsi = calcularRsi14(candles)
        val janela = candles.takeLast(40)
        val maxHigh = janela.maxOfOrNull { it[1].toDouble() } ?: 0.0
        val minLow = janela.minOfOrNull { it[2].toDouble() } ?: 0.0
        val amplitude = (maxHigh - minLow).coerceAtLeast(0.0001)
        val espessuraZona = amplitude * 0.055

        val ultimoClose = candles.last()[3].toDouble()
        val prevClose = candles.getOrNull(candles.size - 4)?.get(3)?.toDouble() ?: candles.first()[3].toDouble()
        val tendencia = when {
            candles.size < 4 -> "NEUTRAL"
            ultimoClose > prevClose && (rsi ?: 50.0) >= 52.0 -> "UP"
            ultimoClose < prevClose && (rsi ?: 50.0) <= 48.0 -> "DOWN"
            ultimoClose > prevClose -> "UP"
            ultimoClose < prevClose -> "DOWN"
            else -> "NEUTRAL"
        }

        val ultimaMudanca = when {
            rsi == null -> if (candles.size < 15) "Aguardando 15 candles para RSI(14)" else "Dados insuficientes"
            rsi >= 68.0 -> "POSSIBLE REVERSAL (Sobrecompra)"
            rsi <= 32.0 -> "POSSIBLE REVERSAL (Sobrevenda)"
            tendencia == "UP" -> "BULLISH CONDITION"
            tendencia == "DOWN" -> "BEARISH CONDITION"
            else -> "CONSOLIDAÇÃO"
        }

        val novoEstado = EstadoInteligenciaMercado(
            rsi14 = rsi,
            tendencia = tendencia,
            ultimaMudancaTexto = ultimaMudanca,
            supplyTopo = maxHigh,
            supplyBase = maxHigh - espessuraZona,
            demandTopo = minLow + espessuraZona,
            demandBase = minLow
        )
        cacheEstadoMercado = novoEstado
        cacheAssinaturaMercado = assinatura
        return novoEstado
    }

    fun obterUltimoEstadoMercado(): EstadoInteligenciaMercado? = ultimoEstado

    /**
     * Observacao automatica curta (estilo "AI Observation"): combina RSI,
     * tendencia e proximidade das zonas de oferta/demanda em uma frase.
     */
    private fun montarObservacaoIA(estado: EstadoInteligenciaMercado, ultimoPreco: Double?): String {
        val partes = ArrayList<String>(3)
        val rsi = estado.rsi14
        if (rsi != null) {
            val rsiTxt = String.format(Locale.US, "%.0f", rsi)
            when {
                rsi >= 68.0 -> partes.add("RSI $rsiTxt sobrecompra, risco de reversao")
                rsi <= 32.0 -> partes.add("RSI $rsiTxt sobrevenda, possivel repique")
                else -> partes.add("RSI $rsiTxt")
            }
        } else {
            partes.add("RSI aguardando candles")
        }
        when (estado.tendencia) {
            "UP" -> partes.add("tendencia de alta")
            "DOWN" -> partes.add("tendencia de baixa")
            else -> partes.add("mercado lateral")
        }
        if (ultimoPreco != null && ultimoPreco > 0.0) {
            val distOferta = (estado.supplyBase - ultimoPreco) / ultimoPreco * 100.0
            val distDemanda = (ultimoPreco - estado.demandTopo) / ultimoPreco * 100.0
            when {
                distOferta in 0.0..0.5 -> partes.add("colado na oferta")
                distDemanda in 0.0..0.5 -> partes.add("colado na demanda")
            }
        }
        return partes.joinToString(" · ")
    }

    /** Desenha Supply & Demand, Condições, Reversão, High/Low e RSI(14). */
    fun desenharDashboardNoCanvas(
        context: Context,
        canvas: Canvas,
        simbolo: String,
        candles: List<FloatArray>,
        minPreco: Double,
        maxPreco: Double,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        onAlertaVoz: ((String) -> Unit)? = null,
        passoX: Float? = null,
        xInicioCandles: Float? = null,
        incluirHeatmap: Boolean = true
    ) {
        if (candles.size < 4 || maxPreco <= minPreco || bottom <= top || right <= left) return
        val estado = analisarEstruturaMercado(candles)
        ultimoEstado = estado
        val chartH = bottom - top
        fun precoParaY(p: Double): Float =
            bottom - (((p - minPreco) / (maxPreco - minPreco)).toFloat() * chartH)

        // 1. Supply Zone (resistência recente) & Demand Zone (suporte recente), calculadas dos candles reais.
        if (estado.supplyTopo > minPreco && estado.supplyBase < maxPreco) {
            canvas.drawRect(
                left,
                precoParaY(estado.supplyTopo),
                right,
                precoParaY(estado.supplyBase),
                paintSupplyZone
            )
            paintInfoTxt.color = Color.parseColor("#FCA5A5")
            canvas.drawText("SUPPLY", left + 8f, precoParaY(estado.supplyTopo) + 16f, paintInfoTxt)
            paintInfoTxt.color = Color.parseColor("#E2E8F0")
        }
        if (estado.demandBase < maxPreco && estado.demandTopo > minPreco) {
            canvas.drawRect(
                left,
                precoParaY(estado.demandTopo),
                right,
                precoParaY(estado.demandBase),
                paintDemandZone
            )
            paintInfoTxt.color = Color.parseColor("#6EE7B7")
            canvas.drawText("DEMAND", left + 8f, precoParaY(estado.demandBase) - 6f, paintInfoTxt)
            paintInfoTxt.color = Color.parseColor("#E2E8F0")
        }

        // 2. Heatmap opcional para reutilizar este motor isoladamente.
        val heatW = ((right - left) * 0.15f).coerceIn(52f, 110f)
        if (incluirHeatmap) renderizarHeatmap(canvas, minPreco, maxPreco, left, top, right, bottom, heatW, simbolo, precoParaY = { precoParaY(it) })

        // 3. Linhas tracejadas de High & Low da janela + price.
        paintNivelLinha.color = Color.parseColor("#60A5FA")
        canvas.drawLine(left, top + 6f, right, top + 6f, paintNivelLinha)
        canvas.drawLine(left, bottom - 6f, right, bottom - 6f, paintNivelLinha)

        // 4. BULLISH CONDITION / BEARISH CONDITION / POSSIBLE REVERSAL nos candles.
        val sinais = InstitutionalOrderflowTerminalEngine.analisarSinaisCandles(candles)
        val areaCandlesW = (right - left - if (incluirHeatmap) heatW else 0f).coerceAtLeast(40f)
        val stepX = (passoX ?: (areaCandlesW / candles.size)).coerceAtLeast(1f)
        val xInicio = xInicioCandles ?: (left + (if (incluirHeatmap) heatW else 0f) + stepX / 2f)

        // No zoom-out máximo há centenas de candles e as etiquetas viram uma sopa ilegível.
        // Desenha do candle MAIS RECENTE para o mais antigo e só aceita a etiqueta se ela
        // não encostar na anterior (largura real do texto + folga mínima de 78dp).
        val densidade = context.resources.displayMetrics.density
        val folgaMinima = 82f * densidade
        val maxBadges = 6
        var badgesDesenhados = 0
        var ultimoBadgeX = Float.NaN
        var ultimoBadgeW = 0f
        for (sinal in sinais.asReversed()) {
            if (badgesDesenhados >= maxBadges) break
            val i = sinal.indiceCandle
            if (i !in candles.indices) continue
            val cur = candles[i]
            val o = cur[0].toDouble(); val h = cur[1].toDouble(); val l = cur[2].toDouble(); val c = cur[3].toDouble()
            val pavioSup = h - max(o, c)
            val pavioInf = min(o, c) - l
            val cx = xInicio + i * stepX
            val larguraBadge = paintBadgeTxt.measureText(sinal.texto) + 14f
            val espacoOk = ultimoBadgeX.isNaN() ||
                abs(cx - ultimoBadgeX) >= max(folgaMinima, (larguraBadge + ultimoBadgeW) / 2f + 6f * densidade)
            if (!espacoOk) continue

            val y = precoParaY(sinal.preco)
            val yFinal = when (sinal.tipo) {
                "POSSIBLE REVERSAL" -> if (pavioInf > pavioSup) y + 22f else y - 10f
                "BULLISH CONDITION" -> y + 22f
                "BEARISH CONDITION" -> y - 10f
                else -> y
            }
            val cor = when (sinal.tipo) {
                "BULLISH CONDITION" -> Color.parseColor("#16A34A")
                "BEARISH CONDITION" -> Color.parseColor("#DC2626")
                else -> Color.parseColor("#6366F1")
            }
            desenharEtiqueta(canvas, cx, yFinal, sinal.texto, cor, left, right)
            ultimoBadgeX = cx
            ultimoBadgeW = larguraBadge
            badgesDesenhados++
        }

        // 5. HUD de texto removido do canvas (limpo estilo MT5): RSI/Trend/IA ficam nos cards da aba Mercado.

        // 6. Voice Alerts deduplicados. O callback só dispara quando sinal + ativo mudam.
        val sinalMaisRecente = sinais.lastOrNull()
        if (alertasVozAtivos && sinalMaisRecente != null) {
            val mensagem = when (sinalMaisRecente.tipo) {
                "BULLISH CONDITION" -> "Condição de alta ativa em $simbolo"
                "BEARISH CONDITION" -> "Condição de baixa ativa em $simbolo"
                "POSSIBLE REVERSAL" -> "Possível reversão detectada em $simbolo"
                else -> "Sinal estrutural detectado em $simbolo"
            }
            val iSinal = sinalMaisRecente.indiceCandle
            val curSinal = candles.getOrNull(iSinal)
            val assinatura = if (curSinal != null && curSinal.size >= 4) {
                "$simbolo|${sinalMaisRecente.tipo}|${curSinal[0]}|${curSinal[1]}|${curSinal[2]}|${curSinal[3]}"
            } else {
                "$simbolo|${sinalMaisRecente.tipo}|${sinalMaisRecente.indiceCandle}"
            }
            val agoraMs = android.os.SystemClock.elapsedRealtime()
            val deveFalar = synchronized(this) {
                if (assinatura == ultimoSinalFalado) {
                    false
                } else if ((agoraMs - ultimoAlertaVozElapsedMs) < 90_000L) {
                    false
                } else {
                    ultimoSinalFalado = assinatura
                    ultimoAlertaVozElapsedMs = agoraMs
                    true
                }
            }
            if (deveFalar && com.seuprojeto.copilot.CopilotSettings.vozAtiva) {
                runCatching { onAlertaVoz?.invoke(mensagem) }
            }
        }
    }

    /**
     * Heatmap térmico de ponta a ponta (left..right) sobre as liquidações reais do radar:
     * azul profundo → ciano → dourado, sem etiquetas de texto sobre as velas (canvas limpo).
     */
    private fun renderizarHeatmap(
        canvas: Canvas,
        minPreco: Double,
        maxPreco: Double,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        @Suppress("UNUSED_PARAMETER") heatW: Float,
        simbolo: String,
        precoParaY: (Double) -> Float
    ) {
        val baseAtivo = simbolo.replace("-", "").replace("/", "").uppercase(Locale.US)
            .removeSuffix("USDT").removeSuffix("USD")
        val todas = RealtimeLiquidationRadarEngine.obterUltimasLiquidacoes()
        val filtradas = todas.filter { baseAtivo.isEmpty() || it.simbolo.startsWith(baseAtivo, ignoreCase = true) }
        val liqs = (if (filtradas.isNotEmpty()) filtradas else todas).take(10)
        if (liqs.isEmpty()) return

        val maxVol = liqs.maxOfOrNull { it.valorUsd }?.coerceAtLeast(1.0) ?: 1.0
        for (liq in liqs) {
            if (liq.preco !in minPreco..maxPreco) continue
            val y = precoParaY(liq.preco)
            val intensidade = (liq.valorUsd / maxVol).toFloat().coerceIn(0f, 1f)
            paintHeatColuna.color = when {
                intensidade >= 0.75f -> Color.argb(72, 255, 193, 7)
                intensidade >= 0.45f -> Color.argb(54, 0, 229, 255)
                else -> Color.argb(34, 30, 64, 175)
            }
            rectTmp.set(left, (y - 9f).coerceAtLeast(top), right, (y + 9f).coerceAtMost(bottom))
            canvas.drawRect(rectTmp, paintHeatColuna)
        }
    }

    private fun desenharEtiqueta(canvas: Canvas, cx: Float, y: Float, texto: String, cor: Int, left: Float, right: Float) {
        val w = paintBadgeTxt.measureText(texto) + 14f
        // Badge nunca sai pela borda do gráfico (candle encostado na esquerda/direita).
        val cxClamped = cx.coerceIn(left + w / 2f, (right - w / 2f).coerceAtLeast(left + w / 2f))
        paintBadgeBg.color = cor
        rectTmp.set(cxClamped - w / 2f, y - 14f, cxClamped + w / 2f, y + 5f)
        canvas.drawRoundRect(rectTmp, 4f, 4f, paintBadgeBg)
        canvas.drawText(texto, cxClamped, y - 1f, paintBadgeTxt)
    }

    // ------------------------------ Multi-Timeframe ------------------------------

    private val multiTimeframes = listOf(
        "1m" to "1m",
        "3m" to "3m",
        "5m" to "5m",
        "15m" to "15m",
        "1h" to "1H",
        "4h" to "4H",
        "1d" to "D",
        "1w" to "W"
    )

    /** Carrega velas reais por timeframe. Execute em Dispatchers.IO/Thread; nunca na UI. */
    fun carregarMultiTimeframe(context: Context, simbolo: String): List<TendenciaTimeframe> {
        val appCtx = context.applicationContext
        val sym = simbolo.trim()
        if (sym.isBlank()) return multiTimeframes.map { (id, rotulo) -> TendenciaTimeframe(id, rotulo, "SEM DADOS", null) }

        fun fetch(tf: String): MarketData.Candles? = runCatching {
            MarketData.fetchCandles(
                displaySymbol = sym,
                timeframeId = tf,
                force = false,
                yahooSymbolOverride = null,
                context = appCtx
            )
        }.getOrNull()

        fun tendencia(tfId: String, rotulo: String, candles: MarketData.Candles?): TendenciaTimeframe {
            val lista = converterCandles(candles)
            if (lista.size < 4) return TendenciaTimeframe(tfId, rotulo, "SEM DADOS", null, candles?.fonte.orEmpty())
            val estado = analisarEstruturaMercado(lista)
            val variacao = variacaoRecente(lista)
            return TendenciaTimeframe(
                id = tfId,
                rotulo = rotulo,
                tendencia = estado.tendencia,
                variacaoPct = variacao,
                fonte = candles?.fonte.orEmpty()
            )
        }

        val resultado = mutableListOf<TendenciaTimeframe>()
        val umMin = fetch("1m")
        val umMinLista = converterCandles(umMin)
        resultado.add(tendencia("1m", "1m", umMin))
        resultado.add(
            if (umMinLista.size >= 4) {
                val agregado = agregarCandles3m(umMin.orEmptyCandles(), tfId = "3m")
                tendencia("3m", "3m", agregado)
            } else TendenciaTimeframe("3m", "3m", "SEM DADOS", null, umMin?.fonte.orEmpty())
        )

        for ((id, rotulo) in multiTimeframes.drop(2)) {
            resultado.add(tendencia(id, rotulo, fetch(id)))
        }
        return resultado
    }

    private fun MarketData.Candles?.orEmptyCandles(): MarketData.Candles =
        this ?: MarketData.Candles(emptyList(), emptyList(), emptyList(), emptyList())

    private fun agregarCandles3m(base: MarketData.Candles, tfId: String): MarketData.Candles {
        if (base.close.isEmpty()) return base
        val n = minOf(base.open.size, base.high.size, base.low.size, base.close.size)
        if (n <= 0) return base
        val o = mutableListOf<Double>(); val h = mutableListOf<Double>()
        val l = mutableListOf<Double>(); val c = mutableListOf<Double>(); val v = mutableListOf<Double>(); val t = mutableListOf<Long>()
        var i = 0
        while (i < n) {
            val fim = minOf(i + 3, n)
            o += base.open[i]
            h += base.high.subList(i, fim).maxOrNull() ?: base.high[i]
            l += base.low.subList(i, fim).minOrNull() ?: base.low[i]
            c += base.close[fim - 1]
            val volumeFim = if (i < base.volume.size) minOf(fim, base.volume.size) else i
            v += if (i < base.volume.size && volumeFim > i) base.volume.subList(i, volumeFim).sumOf { it } else 0.0
            t += base.times.getOrElse(fim - 1) { 0L }
            i = fim
        }
        return MarketData.Candles(o, h, l, c, v, t, base.fonte, tfId)
    }

    private fun converterCandles(candles: MarketData.Candles?): List<FloatArray> {
        if (candles == null) return emptyList()
        val n = minOf(candles.open.size, candles.high.size, candles.low.size, candles.close.size)
        if (n <= 0) return emptyList()
        val out = ArrayList<FloatArray>(n)
        for (i in 0 until n) {
            val o = candles.open[i]; val h = candles.high[i]; val l = candles.low[i]; val c = candles.close[i]
            if (!o.isFinite() || !h.isFinite() || !l.isFinite() || !c.isFinite()) continue
            out.add(floatArrayOf(o.toFloat(), h.toFloat(), l.toFloat(), c.toFloat()))
        }
        return out
    }

    private fun variacaoRecente(candles: List<FloatArray>): Double? {
        if (candles.size < 2) return null
        val inicio = candles[max(0, candles.size - 4)][0].toDouble()
        val fim = candles.last()[3].toDouble()
        if (inicio <= 0.0 || !inicio.isFinite() || !fim.isFinite()) return null
        return ((fim - inicio) / inicio) * 100.0
    }

    // ------------------------------ Painel Macro real ------------------------------

    private data class MacroDef(val rotulo: String, val quoteKey: String?, val yahooSymbol: String, val yahooFallback: String? = null)

    private val macroDefs = listOf(
        MacroDef("SPX", "US500", "^GSPC"),
        MacroDef("NDQ", "NAS100", "^NDX", "^IXIC"),
        MacroDef("GOLD", "XAUUSD", "GC=F", "XAUUSD=X"),
        MacroDef("SILVER", "XAGUSD", "SI=F", "XAGUSD=X"),
        MacroDef("VIX", null, "^VIX"),
        MacroDef("DXY", null, "DX-Y.NYB", "DX=F"),
        MacroDef("ETHUSD", "ETHUSD", "ETH-USD", "ETH-USDT"),
        MacroDef("XRPUSD", "XRPUSD", "XRP-USD", "XRP-USDT")
    )

    val MACRO_ROTULOS: List<String> = macroDefs.map { it.rotulo }

    /** Busca cotações reais (MarketData + Yahoo público). Falha retorna `--`, nunca valor inventado. Execute fora da UI. */
    fun carregarPainelMacro(context: Context): List<ItemMacroMercado> {
        val appCtx = context.applicationContext
        val quotes = runCatching { MarketData.fetchQuotes(force = false, context = appCtx) }.getOrDefault(emptyMap())

        val resultado = macroDefs.map { def ->
            val daCache = def.quoteKey?.let { quotes[it] }?.takeIf { it.preco.isFinite() && it.preco > 0.0 }
            val cotacao = daCache ?: fetchQuoteCustomSeguro(def.rotulo, def.yahooSymbol) ?: def.yahooFallback?.let {
                fetchQuoteCustomSeguro(def.rotulo, it)
            }
            ItemMacroMercado(
                simbolo = def.rotulo,
                preco = cotacao?.preco?.takeIf { it.isFinite() && it > 0.0 },
                variacaoPct = cotacao?.variacaoPct?.takeIf { it.isFinite() },
                origem = if (daCache != null) "MarketData" else if (cotacao != null) "Yahoo Finance" else ""
            )
        }
        ultimoMacroCache = resultado
        return resultado
    }

    private fun fetchQuoteCustomSeguro(display: String, yahooSymbol: String): MarketData.Quote? =
        runCatching { MarketData.fetchQuoteCustom(display, yahooSymbol) }
            .getOrNull()
            ?.takeIf { it.preco.isFinite() && it.preco > 0.0 }

    /** CoinGecko público: Bitcoin Market Cap + Bitcoin Dominance + variação 24h. */
    fun carregarBitcoinMarketCapDominance(): BitcoinMarketCapDominance? {
        val marketCap = fetchBitcoinMarketCapUsd()
        val global = fetchCoinGeckoGlobal()
        val dominance = global?.first
        if (marketCap == null && dominance == null) return null
        val resultado = BitcoinMarketCapDominance(
            marketCapUsd = marketCap,
            btcDominancePct = dominance,
            marketCapVariacao24hPct = global?.second
        )
        ultimoBtcCapCache = resultado
        return resultado
    }

    private fun fetchBitcoinMarketCapUsd(): Double? = try {
        val req = Request.Builder()
            .url("https://api.coingecko.com/api/v3/coins/markets?vs_currency=usd&ids=bitcoin")
            .header("User-Agent", "CopilotUltra3D MarketIntelligence")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val arr = runCatching { JSONArray(resp.body?.string().orEmpty()) }.getOrNull() ?: return null
            if (arr.length() == 0) return null
            val btc = arr.optJSONObject(0) ?: return null
            btc.optDouble("market_cap", Double.NaN).takeIf { it.isFinite() && it > 0.0 }
        }
    } catch (_: Exception) { null }

    /** Retorna Bitcoin dominance % + total market cap variation 24h, apenas quando reais. */
    private fun fetchCoinGeckoGlobal(): Pair<Double, Double?>? = try {
        val req = Request.Builder()
            .url("https://api.coingecko.com/api/v3/global")
            .header("User-Agent", "CopilotUltra3D MarketIntelligence")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val root = SafeReadingGuard.parseJsonSeguro(resp.body?.string().orEmpty()) ?: return null
            val data = root.optJSONObject("data") ?: return null
            val dominance = data.optJSONObject("market_cap_percentage")?.optDouble("btc", Double.NaN) ?: Double.NaN
            if (!dominance.isFinite()) return null
            val totalMarketCap = data.optJSONObject("total_market_cap")?.optDouble("usd", Double.NaN) ?: Double.NaN
            val marketCapChange = data.optDouble("market_cap_change_percentage_24h_usd", Double.NaN)
            val extra = if (marketCapChange.isFinite()) marketCapChange else null
            dominance to extra.takeIf { totalMarketCap.isFinite() || it != null }
        }
    } catch (_: Exception) { null }

    /** Resumo curto para o painel lateral da tela cheia (lê o estado já calculado, sem rede). */
    fun resumoObservacaoAtual(simbolo: String): String {
        val st = ultimoEstado ?: return "$simbolo · aguardando candles"
        val rsi = st.rsi14?.let { String.format(Locale.US, "%.1f", it) } ?: "--"
        return "RSI(14): $rsi · Trend: ${st.tendencia}\n${st.ultimaMudancaTexto}"
    }

    /** Resumo BTC Market Cap/Dominance + Macro a partir dos últimos carregamentos reais. */
    fun resumoMacroEDominance(): String {
        val sb = StringBuilder()
        ultimoBtcCapCache?.let { btc ->
            val cap = btc.marketCapUsd?.let { formatarUsdCurto(it) } ?: "--"
            val dom = btc.btcDominancePct?.let { String.format(Locale.US, "%.2f%%", it) } ?: "--"
            sb.appendLine("BTC Cap: $cap · Dom: $dom")
        }
        val itens = ultimoMacroCache.take(6)
        if (itens.isEmpty()) {
            if (sb.isEmpty()) sb.append("Macro carregando...")
        } else {
            itens.chunked(2).forEach { par ->
                val linha = par.joinToString(" | ") { item ->
                    val p = item.preco?.let { String.format(Locale.US, "%.2f", it) } ?: "--"
                    val v = item.variacaoPct?.let { String.format(Locale.US, "%+.2f%%", it) } ?: ""
                    "${item.simbolo}: $p $v".trim()
                }
                sb.appendLine(linha)
            }
        }
        return sb.toString().trim()
    }

    fun formatarUsdCurto(v: Double): String = when {
        v >= 1_000_000_000.0 -> String.format(Locale.US, "$%.1fB", v / 1_000_000_000.0)
        v >= 1_000_000.0 -> String.format(Locale.US, "$%.1fM", v / 1_000_000.0)
        v >= 1_000.0 -> String.format(Locale.US, "$%.1fK", v / 1_000.0)
        else -> String.format(Locale.US, "$%.0f", v)
    }
}
