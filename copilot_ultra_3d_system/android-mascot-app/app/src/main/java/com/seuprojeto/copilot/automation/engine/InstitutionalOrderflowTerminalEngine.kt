package com.seuprojeto.copilot.automation.engine

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.widget.TextView
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.LinkedList
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class NivelDom(val preco: Double, val qtdBid: Double, val qtdAsk: Double, val imbalancePct: Int)
data class ClusterHeatmap(val preco: Double, val valorUsd: Double, val isShortLiq: Boolean)
data class TradeExecutado(val preco: Double, val valorUsd: Double, val isCompra: Boolean, val hora: String)
data class SinalEstruturaCandle(val indiceCandle: Int, val preco: Double, val tipo: String, val texto: String)

/**
 * Orderflow institucional alimentado somente por streams públicos reais da Binance.
 *
 * Streams USD-M Futures:
 *  - `<par>@depth20@100ms`: DOM com 20 níveis reais de bids/asks.
 *  - `<par>@aggTrade`: trades executados reais, com agressor comprador/vendedor.
 *  - liquidações reais reutilizadas de [RealtimeLiquidationRadarEngine] (`!forceOrder@arr`).
 */
object InstitutionalOrderflowTerminalEngine {

    private data class NivelRaw(val preco: Double, val qtd: Double)

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .pingInterval(15, TimeUnit.SECONDS)
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private val main = Handler(Looper.getMainLooper())
    private val fmtHora = SimpleDateFormat("HH:mm:ss", Locale("pt", "BR")).apply {
        timeZone = TimeZone.getTimeZone("America/Sao_Paulo")
    }

    @Volatile private var simboloAtivo = ""
    @Volatile private var wsOrderflow: WebSocket? = null
    @Volatile private var onAtualizarPainel: (() -> Unit)? = null
    @Volatile private var reconectarAgendado = false
    @Volatile private var reconexaoRunnable: Runnable? = null
    @Volatile private var contextoApp: Context? = null
    @Volatile private var tentativasReconexao = 0
    @Volatile private var ultimoEmitMs = 0L
    private const val EMIT_MIN_MS = 250L
    private const val MAX_RECONEXOES = 100000 // praticamente ilimitado: terminal 24/7 não morre após 5 falhas

    private val niveisDom = LinkedList<NivelDom>()
    private val tradesRecentes = LinkedList<TradeExecutado>()
    private val clustersHeatmap = LinkedList<ClusterHeatmap>()

    @Volatile var totalBidsDom: Double = 0.0
        private set
    @Volatile var totalAsksDom: Double = 0.0
        private set
    @Volatile var imbalancePctDom: Int = 50
        private set
    @Volatile var precoMidDom: Double = 0.0
        private set

    private val paintHeatBar = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val paintHeatTagBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val paintHeatTagTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = 20f
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    private val paintHighLowLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f
        pathEffect = DashPathEffect(floatArrayOf(6f, 6f), 0f)
    }
    private val paintHeatLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f
    }
    private val paintLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#60A5FA")
        textSize = 16f
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    private val rectTmp = RectF()

    /**
     * Trava altura/linhas de um TextView institucional: números nunca quebram nem
     * empurram o layout; overflow é truncado e fonte monoespaçada evita re-medição.
     */
    fun configurarTextViewAlturaTravada(tv: TextView, linhasFixas: Int) {
        tv.minLines = linhasFixas
        tv.maxLines = linhasFixas
        tv.isSingleLine = linhasFixas == 1
        tv.ellipsize = TextUtils.TruncateAt.END
        tv.includeFontPadding = false
        tv.typeface = Typeface.create(Typeface.MONOSPACE, tv.typeface?.style ?: Typeface.NORMAL)
    }

    fun iniciarStreamOrderflow(context: Context, simboloRaw: String, onUpdate: () -> Unit) {
        val base = normalizarBase(simboloRaw)
        if (base.isEmpty()) return
        contextoApp = context.applicationContext
        onAtualizarPainel = onUpdate

        pararStreamOrderflow(manterRadar = true)
        tentativasReconexao = 0
        simboloAtivo = base
        val par = base.lowercase(Locale.US) + "usdt"

        abrirOrderflowWs(par)

        RealtimeLiquidationRadarEngine.iniciarRadarLiquidacoes(context.applicationContext, base) {
            atualizarClustersHeatmap()
            emitirAtualizacao()
        }
    }

    private fun abrirOrderflowWs(par: String) {
        val url = "wss://fstream.binance.com/stream?streams=${par}@depth20@100ms/${par}@aggTrade"
        val req = Request.Builder().url(url).build()
        val novo = client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (webSocket !== wsOrderflow) return
                reconectarAgendado = false
                tentativasReconexao = 0
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (webSocket !== wsOrderflow) return
                runCatching {
                    val root = SafeReadingGuard.parseJsonSeguro(text) ?: return
                    val stream = root.optString("stream", "")
                    val data = root.optJSONObject("data") ?: return

                    if (stream.endsWith("@depth20@100ms")) {
                        processarDepth(data)
                    } else if (stream.endsWith("@aggTrade")) {
                        processarTrade(data)
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (webSocket !== wsOrderflow) return
                wsOrderflow = null
                agendarReconexaoOrderflow()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (webSocket !== wsOrderflow) return
                wsOrderflow = null
                if (simboloAtivo.isNotBlank()) agendarReconexaoOrderflow()
            }
        })
        wsOrderflow = novo
    }

    private fun agendarReconexaoOrderflow() {
        if (simboloAtivo.isBlank() || reconectarAgendado) return
        if (tentativasReconexao >= MAX_RECONEXOES) {
            reconectarAgendado = false
            return
        }
        reconectarAgendado = true
        tentativasReconexao++
        val espera = (600L * tentativasReconexao).coerceAtMost(8_000L)
        val r = Runnable {
            reconexaoRunnable = null
            reconectarAgendado = false
            if (simboloAtivo.isBlank()) return@Runnable
            val par = simboloAtivo.lowercase(Locale.US) + "usdt"
            val antigo = wsOrderflow
            wsOrderflow = null
            runCatching { antigo?.cancel() }
            abrirOrderflowWs(par)
        }
        reconexaoRunnable = r
        main.postDelayed(r, espera)
    }

    private fun processarDepth(data: JSONObject) {
        val bidsRaw = parseNiveis(data.optJSONArray("bids") ?: data.optJSONArray("b"))
        val asksRaw = parseNiveis(data.optJSONArray("asks") ?: data.optJSONArray("a"))
        if (bidsRaw.isEmpty() && asksRaw.isEmpty()) return

        val bids = bidsRaw.sortedByDescending { it.preco }
        val asks = asksRaw.sortedBy { it.preco }
        val totalBids = bids.sumOf { it.qtd }
        val totalAsks = asks.sumOf { it.qtd }
        val total = totalBids + totalAsks
        val imbalance = if (total > 0.0) ((totalBids / total) * 100.0).toInt().coerceIn(0, 100) else 50

        totalBidsDom = totalBids
        totalAsksDom = totalAsks
        imbalancePctDom = imbalance

        val melhorBid = bids.firstOrNull()?.preco ?: 0.0
        val melhorAsk = asks.firstOrNull()?.preco ?: 0.0
        precoMidDom = when {
            melhorBid > 0.0 && melhorAsk > 0.0 -> (melhorBid + melhorAsk) / 2.0
            melhorBid > 0.0 -> melhorBid
            melhorAsk > 0.0 -> melhorAsk
            else -> precoMidDom
        }

        val listaBids = bids.take(12).map { NivelDom(it.preco, it.qtd, 0.0, imbalance) }
        val listaAsks = asks.take(12).map { NivelDom(it.preco, 0.0, it.qtd, imbalance) }
        synchronized(niveisDom) {
            niveisDom.clear()
            niveisDom.addAll((listaBids + listaAsks).sortedByDescending { it.preco })
        }
        atualizarClustersHeatmap()
        emitirAtualizacao()
    }

    private fun parseNiveis(array: JSONArray?): List<NivelRaw> {
        if (array == null) return emptyList()
        val out = ArrayList<NivelRaw>(array.length())
        for (i in 0 until array.length()) {
            val item = array.optJSONArray(i) ?: continue
            val preco = item.optString(0, "").toDoubleOrNull()
                ?: item.optDouble(0, Double.NaN).takeIf { !it.isNaN() }
                ?: continue
            val qtd = item.optString(1, "").toDoubleOrNull()
                ?: item.optDouble(1, Double.NaN).takeIf { !it.isNaN() }
                ?: continue
            if (preco <= 0.0 || qtd < 0.0) continue
            out.add(NivelRaw(preco, qtd))
        }
        return out
    }

    private fun processarTrade(data: JSONObject) {
        val preco = data.optString("p", "").toDoubleOrNull()
            ?: data.optDouble("p", Double.NaN).takeIf { !it.isNaN() }
            ?: return
        val qty = data.optString("q", "").toDoubleOrNull()
            ?: data.optDouble("q", Double.NaN).takeIf { !it.isNaN() }
            ?: return
        if (preco <= 0.0 || qty <= 0.0) return
        val usd = preco * qty
        // Sem filtro por tamanho: a coluna FINISHED TRADES é um Times & Trades e
        // precisa pulsar sempre. Ordens grandes continuam destacadas pela etiqueta $10K+.

        val isSell = data.optBoolean("m", false)
        val hora = synchronized(fmtHora) {
            fmtHora.format(Date(data.optLong("T", System.currentTimeMillis())))
        }
        synchronized(tradesRecentes) {
            if (tradesRecentes.size >= 32) tradesRecentes.removeLast()
            tradesRecentes.addFirst(TradeExecutado(preco, usd, !isSell, hora))
        }
        // AggTrade chega dezenas de vezes por segundo; a UI já redesenha a 900 ms.
        // Emite no máximo a cada 250 ms (ordens grandes furam a fila).
        emitirAtualizacao(forcar = usd >= 10_000.0)
    }

    private fun atualizarClustersHeatmap() {
        val novos = mutableListOf<ClusterHeatmap>()
        synchronized(niveisDom) {
            novos.addAll(
                niveisDom
                    .filter { it.preco > 0.0 }
                    .groupBy { it.preco }
                    .map { (preco, niveis) ->
                        val qtdBid = niveis.sumOf { it.qtdBid }
                        val qtdAsk = niveis.sumOf { it.qtdAsk }
                        ClusterHeatmap(preco, preco * (qtdBid + qtdAsk), qtdAsk > qtdBid)
                    }
                    .filter { it.valorUsd > 0.0 }
            )
        }

        val base = simboloAtivo
        RealtimeLiquidationRadarEngine.obterUltimasLiquidacoes().take(16).forEach { liq ->
            val simbolo = liq.simbolo.replace("-", "").replace("/", "").uppercase(Locale.US)
            val combina = base.isBlank() || simbolo.startsWith(base, true) || liq.simbolo.startsWith(base, true)
            if (combina && liq.preco > 0.0 && liq.valorUsd > 0.0) {
                novos.add(ClusterHeatmap(liq.preco, liq.valorUsd, !liq.isLongLiq))
            }
        }

        val combinados = novos
            .groupBy { it.preco }
            .map { (preco, valores) ->
                ClusterHeatmap(
                    preco = preco,
                    valorUsd = valores.sumOf { it.valorUsd },
                    isShortLiq = valores.any { it.isShortLiq }
                )
            }
            .sortedByDescending { it.valorUsd }
            .take(14)

        synchronized(clustersHeatmap) {
            clustersHeatmap.clear()
            clustersHeatmap.addAll(combinados)
        }
    }

    fun obterDomSnapshot(): List<NivelDom> = synchronized(niveisDom) { niveisDom.toList() }
    fun obterTradesSnapshot(): List<TradeExecutado> = synchronized(tradesRecentes) { tradesRecentes.toList() }
    @Volatile private var clustersAtualizadosEmMs = 0L

    fun obterClustersSnapshot(): List<ClusterHeatmap> {
        // Cache de 700ms: o onDraw do gráfico chama isto por frame e não deve
        // reconstruir agrupamentos DOM+liquidações a cada desenho.
        val agora = System.currentTimeMillis()
        val vazio = synchronized(clustersHeatmap) { clustersHeatmap.isEmpty() }
        if (vazio || agora - clustersAtualizadosEmMs >= 700L) {
            atualizarClustersHeatmap()
            clustersAtualizadosEmMs = agora
        }
        return synchronized(clustersHeatmap) { clustersHeatmap.toList() }
    }

    /** Analisa estrutura real nos candles [open, high, low, close]. */
    fun analisarSinaisCandles(candles: List<FloatArray>): List<SinalEstruturaCandle> {
        if (candles.size < 4) return emptyList()
        val out = mutableListOf<SinalEstruturaCandle>()
        for (i in 3 until candles.size) {
            val prev2 = candles[i - 2]
            val prev1 = candles[i - 1]
            val cur = candles[i]
            val o = cur[0].toDouble(); val h = cur[1].toDouble(); val l = cur[2].toDouble(); val c = cur[3].toDouble()
            val corpo = kotlin.math.abs(c - o).coerceAtLeast(0.00001)
            val pavioSup = h - maxOf(o, c)
            val pavioInf = minOf(o, c) - l

            when {
                pavioInf > corpo * 2.3 && (c > o || c > prev1[3]) -> {
                    out.add(SinalEstruturaCandle(i, l, "POSSIBLE REVERSAL", "POSSIBLE REVERSAL"))
                }
                pavioSup > corpo * 2.3 && (c < o || c < prev1[3]) -> {
                    out.add(SinalEstruturaCandle(i, h, "POSSIBLE REVERSAL", "POSSIBLE REVERSAL"))
                }
                c > prev1[1] && prev1[3] > prev2[1] && c > o -> {
                    out.add(SinalEstruturaCandle(i, l, "BULLISH CONDITION", "BULLISH CONDITION"))
                }
                c < prev1[2] && prev1[3] < prev2[2] && c < o -> {
                    out.add(SinalEstruturaCandle(i, h, "BEARISH CONDITION", "BEARISH CONDITION"))
                }
            }
        }
        return out
    }

    /**
     * Heatmap de liquidez em linhas horizontais + coluna lateral, com volumes reais.
     * A renderização é leve (paints reutilizados) e segura no `onDraw`.
     */
    fun desenharCamadaInstitucionalNoGrafico(
        canvas: Canvas,
        candles: List<FloatArray>, // [open, high, low, close]
        minPreco: Double,
        maxPreco: Double,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float
    ) {
        if (maxPreco <= minPreco || bottom <= top || right <= left) return
        val chartH = bottom - top
        fun precoParaY(p: Double): Float =
            bottom - (((p - minPreco) / (maxPreco - minPreco)).toFloat() * chartH)

        val clusters = obterClustersSnapshot().filter { it.valorUsd.isFinite() && it.valorUsd > 0.0 }
        val maxVol = clusters.maxOfOrNull { it.valorUsd }?.coerceAtLeast(1.0) ?: 1.0
        // Bandas térmicas proporcionais à liquidez real, sem etiquetas de texto
        // sobre as velas; linha central apenas nos pontos estratégicos (>= 65%).
        val ordenadosDesc = clusters.sortedByDescending { it.valorUsd }
        for (cl in ordenadosDesc) {
            if (cl.preco !in minPreco..maxPreco) continue
            val y = precoParaY(cl.preco)
            val intensidade = (cl.valorUsd / maxVol).toFloat().coerceIn(0.15f, 1.0f)

            val cor = corHeatmap(intensidade)
            val alfaBanda = (55 + intensidade * 130f).toInt().coerceIn(55, 185)
            paintHeatBar.color = Color.argb(alfaBanda, Color.red(cor), Color.green(cor), Color.blue(cor))
            val meiaBanda = 3f + intensidade * 6f
            canvas.drawRect(left, y - meiaBanda, right, y + meiaBanda, paintHeatBar)

            // Linha central de precisão nos pontos estratégicos (>= 65% da liquidez máxima).
            if (intensidade >= 0.65f) {
                paintHeatLine.color = Color.argb(170, Color.red(cor), Color.green(cor), Color.blue(cor))
                canvas.drawLine(left, y, right, y, paintHeatLine)
            }

        }

        paintHighLowLine.color = Color.parseColor("#60A5FA")
        canvas.drawLine(left, top + 6f, right, top + 6f, paintHighLowLine)
        canvas.drawLine(left, bottom - 6f, right, bottom - 6f, paintHighLowLine)
        // (Rótulos HIGH/LOW removidos do canvas: poluem o canto superior do gráfico.)
    }

    fun pararStreamOrderflow() = pararStreamOrderflow(manterRadar = false)

    fun pararStreamOrderflow(manterRadar: Boolean) {
        simboloAtivo = ""
        reconectarAgendado = false
        reconexaoRunnable?.let { main.removeCallbacks(it) }
        reconexaoRunnable = null
        val antigo = wsOrderflow
        wsOrderflow = null
        runCatching { antigo?.close(1000, "stop") }
        runCatching { antigo?.cancel() }
        if (!manterRadar) runCatching { RealtimeLiquidationRadarEngine.pararRadar(silencioso = true) }
    }

    private fun emitirAtualizacao(forcar: Boolean = false) {
        val agora = android.os.SystemClock.elapsedRealtime()
        if (!forcar && agora - ultimoEmitMs < EMIT_MIN_MS) return
        ultimoEmitMs = agora
        main.post { runCatching { onAtualizarPainel?.invoke() } }
    }

    private fun normalizarBase(simboloRaw: String): String {
        val limpo = simboloRaw.trim().uppercase(Locale.US).replace("-", "").replace("/", "")
        return limpo.removeSuffix("USDT").removeSuffix("USD").trim()
    }

    /** Rampa gradual roxo → azul → ciano → verde → amarelo. */
    private fun corHeatmap(t: Float): Int {
        val purple = 0xFF7C3AED.toInt()
        val blue = 0xFF2563EB.toInt()
        val cyan = 0xFF06B6D4.toInt()
        val green = 0xFF22C55E.toInt()
        val yellow = 0xFFFACC15.toInt()
        val stops = intArrayOf(purple, blue, cyan, green, yellow)
        val pos = (t.coerceIn(0f, 1f) * (stops.size - 1)).coerceIn(0f, (stops.size - 1).toFloat())
        val i = pos.toInt().coerceIn(0, stops.size - 2)
        val f = pos - i
        fun canal(a: Int, b: Int, shift: Int): Int {
            val va = (a shr shift) and 0xFF
            val vb = (b shr shift) and 0xFF
            return (va + ((vb - va) * f)).toInt().coerceIn(0, 255)
        }
        val r = canal(stops[i], stops[i + 1], 16)
        val g = canal(stops[i], stops[i + 1], 8)
        val b = canal(stops[i], stops[i + 1], 0)
        return Color.rgb(r, g, b)
    }

    /** Resumo compacto do DOM real (@depth20). EXATAMENTE 8 linhas para altura fixa. */
    fun resumoDomCompacto(simboloRaw: String): String {
        val dom = obterDomSnapshot()
        val mid = precoMidDom
        val sb = StringBuilder()
        if (dom.isEmpty() || mid <= 0.0) {
            sb.appendLine("Mid: ---  · Imbalance: 50%")
            sb.appendLine("Bids: $0  · Asks: $0")
            repeat(3) { sb.appendLine("BID --- · $0") }
            sb.appendLine("ASK --- · $0")
            sb.appendLine("ASK --- · $0")
            sb.append("ASK --- · $0")
            return sb.toString()
        }
        val totalBidUsd = dom.sumOf { it.qtdBid * it.preco }
        val totalAskUsd = dom.sumOf { it.qtdAsk * it.preco }
        sb.appendLine(String.format(Locale.US, "Mid: %,.2f · Imbalance: %d%%", mid, imbalancePctDom))
        sb.appendLine("Bids: ${formatarUsdCurto(totalBidUsd)} · Asks: ${formatarUsdCurto(totalAskUsd)}")
        val bidsTop = dom.filter { it.qtdBid > 0.0 }.sortedByDescending { it.preco }.take(3)
        for (i in 0 until 3) {
            val n = bidsTop.getOrNull(i)
            if (n != null) {
                sb.appendLine(String.format(Locale.US, "BID %,.2f · %s", n.preco, formatarUsdCurto(n.qtdBid * n.preco)))
            } else {
                sb.appendLine("BID --- · $0")
            }
        }
        val asksTop = dom.filter { it.qtdAsk > 0.0 }.sortedBy { it.preco }.take(3)
        for (i in 0 until 3) {
            val n = asksTop.getOrNull(i)
            val linha = if (n != null) {
                String.format(Locale.US, "ASK %,.2f · %s", n.preco, formatarUsdCurto(n.qtdAsk * n.preco))
            } else {
                "ASK --- · $0"
            }
            if (i < 2) sb.appendLine(linha) else sb.append(linha)
        }
        return sb.toString()
    }

    /** Resumo de fluxo (@aggTrade reais) + liquidações reais. EXATAMENTE 6 linhas para altura fixa. */
    fun resumoFluxoELiquidacoes(simboloRaw: String): String {
        val trades = obterTradesSnapshot()
        val comprasUsd = trades.filter { it.isCompra }.sumOf { it.valorUsd }
        val vendasUsd = trades.filter { !it.isCompra }.sumOf { it.valorUsd }
        val liqs = runCatching {
            RealtimeLiquidationRadarEngine.obterLiquidacoesPriorizadas(simboloRaw, 5)
        }.getOrDefault(emptyList())
        val sb = StringBuilder()
        sb.appendLine("Compras: ${formatarUsdCurto(comprasUsd)} · Vendas: ${formatarUsdCurto(vendasUsd)} (${trades.size})")
        for (i in 0 until 5) {
            val l = liqs.getOrNull(i)
            val linha = if (l != null) {
                val ladoTxt = if (l.isLongLiq) "LONG LIQ" else "SHORT LIQ"
                "$ladoTxt ${l.simbolo} ${formatarUsdCurto(l.valorUsd)}"
            } else {
                if (i == 0 && liqs.isEmpty()) "Aguardando liquidações reais..." else "—"
            }
            if (i < 4) sb.appendLine(linha) else sb.append(linha)
        }
        return sb.toString()
    }

    private fun formatarUsdCurto(v: Double): String = when {
        v >= 1_000_000.0 -> String.format(Locale.US, "$%.1fM", v / 1_000_000.0)
        v >= 1_000.0 -> String.format(Locale.US, "$%.1fK", v / 1_000.0)
        else -> String.format(Locale.US, "$%.0f", v)
    }
}
