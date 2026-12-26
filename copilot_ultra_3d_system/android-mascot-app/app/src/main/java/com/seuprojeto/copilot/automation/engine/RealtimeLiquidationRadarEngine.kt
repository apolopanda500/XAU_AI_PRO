package com.seuprojeto.copilot.automation.engine

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import com.seuprojeto.copilot.ui.design.AppGlobalThemeEngine
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.HashMap
import java.util.LinkedList
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/** Classifica a origem/força de um evento exibido no radar. */
enum class TipoEventoFluxo {
    LIQUIDACAO,
    COMPRA_AGRESSIVA,
    VENDA_AGRESSIVA,
    VARREDURA_COMPRA,
    VARREDURA_VENDA
}

data class EventoLiquidacao(
    val simbolo: String,
    val lado: String,
    val isLongLiq: Boolean,
    val preco: Double,
    val quantidade: Double,
    val valorUsd: Double,
    val horaMs: String,
    val tipo: TipoEventoFluxo = TipoEventoFluxo.LIQUIDACAO,
    val tier: String = ""
)

/**
 * Radar de liquidações + fluxo agressivo ao vivo (Binance USDⓈ-M e Bybit Linear).
 *
 * Fontes públicas, sem API Key:
 *  - Binance liquidações: wss://fstream.binance.com/stream?streams=!forceOrder@arr
 *  - Binance fluxo real:  @trade de BTC/ETH/SOL (ordens agressivas reais)
 *  - Binance livro:       btcusdt@bookTicker (preço/spread ao vivo)
 *  - Bybit liquidações:   wss://stream.bybit.com/v5/public/linear (allLiquidation.BTC/ETH/SOL)
 *
 * Regra das liquidações: SELL = long liquidado (queda forçada) | BUY = short liquidado (short squeeze).
 *
 * Honestidade dos rótulos:
 *  - LONG LIQ / SHORT LIQ só aparecem quando uma liquidação oficial chega.
 *  - COMPRA AGR / VENDA AGR são ordens agressivas reais (@trade) acima de $10K/$100K/$1M.
 *  - SWEEP COMPRA / SWEEP VENDA são clusters reais (rajada de ordens no mesmo sentido
 *    varrendo o livro em poucos milissegundos, >= $25K). Nunca inventamos liquidações.
 *
 * A barra de pressão usa liquidações quando recentes; caso contrário usa o fluxo
 * agressivo real da janela recente — assim ela nunca fica presa em 50/50/"aguardando".
 */
object RealtimeLiquidationRadarEngine {

    private const val BINANCE_STREAM_BASE = "wss://fstream.binance.com/stream?streams="
    private const val BINANCE_COMBINED =
        "!forceOrder@arr/btcusdt@trade/ethusdt@trade/solusdt@trade/btcusdt@bookTicker"
    private const val BYBIT_WS = "wss://stream.bybit.com/v5/public/linear"
    private const val BYBIT_SUBSCRIBE =
        "{\"op\":\"subscribe\",\"args\":[\"allLiquidation.BTCUSDT\",\"allLiquidation.ETHUSDT\",\"allLiquidation.SOLUSDT\"]}"

    private const val MAX_HISTORICO = 40
    private const val JANELA_FLUXO_MS = 20_000L
    private const val JANELA_BURST_MS = 350L
    private const val LIQ_RECENTE_MS = 120_000L
    private const val FLUXO_RECENTE_MS = 15_000L

    private const val TIER_10K = 10_000.0
    private const val TIER_100K = 100_000.0
    private const val TIER_1M = 1_000_000.0
    private const val LIMIAR_SWEEP_USD = 25_000.0
    private const val COOLDOWN_SWEEP_MS = 1_500L

    private val client = OkHttpClient.Builder()
        .pingInterval(15, TimeUnit.SECONDS)
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private val mainHandler = Handler(Looper.getMainLooper())
    private val historicoSessao = LinkedList<EventoLiquidacao>()

    @Volatile private var wsBinance: WebSocket? = null
    @Volatile private var wsBybit: WebSocket? = null
    @Volatile private var radarAtivo = false
    @Volatile private var reconectarAgendado = false
    @Volatile private var tentativasReconexao = 0
    private var reconexaoRunnable: Runnable? = null
    private const val MAX_RECONEXOES = 100000 // praticamente ilimitado: radar 24/7 não morre após 5 falhas

    @Volatile var totalLongLiquidadoUsd: Double = 0.0
        private set
    @Volatile var totalShortLiquidadoUsd: Double = 0.0
        private set
    @Volatile var statusRadarTexto: String = "Desconectado"
        private set
    @Volatile var ultimaAtualizacaoMs: Long = 0L
        private set

    // Estado do fluxo agressivo real (janela rolante).
    private data class PontoFluxo(val ms: Long, val usd: Double, val compra: Boolean)
    private val janelaFluxo = LinkedList<PontoFluxo>()
    private val lockFluxo = Any()
    @Volatile private var fluxoCompraJanelaUsd: Double = 0.0
    @Volatile private var fluxoVendaJanelaUsd: Double = 0.0
    @Volatile private var ultimoTradeMs: Long = 0L
    @Volatile private var ultimaLiquidacaoMs: Long = 0L
    @Volatile private var ultimoPrecoMercado: Double = 0.0
    @Volatile private var spreadMercado: Double = 0.0

    // Detecção de cluster/sweep por ativo.
    private data class BurstState(
        var compra: Boolean,
        var somaUsd: Double,
        var qtd: Int,
        val inicioMs: Long
    )
    private val bursts = HashMap<String, BurstState>()
    private val lockBursts = Any()
    private val ultimoSweepMs = HashMap<String, Long>()

    var exibirMarcasNoGrafico: Boolean = true

    private var ultimoFiltro: String = "ALL"
    private var ultimoCallback: ((EventoLiquidacao) -> Unit)? = null
    private var ultimoStatusCallback: ((String) -> Unit)? = null
    @Volatile private var ultimoPostUiMs: Long = 0L

    private fun atualizarStatus(status: String) {
        statusRadarTexto = status
        val cb = ultimoStatusCallback
        mainHandler.post { cb?.invoke(status) }
    }

    private fun statusAoVivoTexto(): String {
        val agora = System.currentTimeMillis()
        val liqRecente = ultimaLiquidacaoMs > 0 && agora - ultimaLiquidacaoMs < LIQ_RECENTE_MS
        val fluxoRecente = ultimoTradeMs > 0 && agora - ultimoTradeMs < FLUXO_RECENTE_MS
        return when {
            liqRecente && fluxoRecente -> "🟢 AO VIVO · Binance Futures · liquidações + fluxo real"
            liqRecente -> "🟢 AO VIVO · Binance Futures · liquidações"
            fluxoRecente -> "🟢 AO VIVO · Fluxo real @trade/\$10K+ · sem liquidação forçada no momento"
            else -> "🟢 AO VIVO · Binance Futures · conectado, aguardando fluxo"
        }
    }

    /**
     * Texto de status pronto para exibição, derivado do estado interno.
     * Garante que o card do radar nunca fique preso em "Aguardando" quando o
     * estado real é outro (conectando, reconectando, sem internet, pausado).
     */
    fun statusResumo(): String = when {
        statusRadarTexto.contains("AO VIVO", ignoreCase = true) -> statusAoVivoTexto()
        statusRadarTexto.contains("Conectando", ignoreCase = true) -> "🟡 Conectando aos fluxos reais (Binance Futures)..."
        statusRadarTexto.contains("Reconectando", ignoreCase = true) -> "🟡 Reconectando aos fluxos reais..."
        statusRadarTexto.contains("Sem internet", ignoreCase = true) -> "🔴 Sem internet — toque para reconectar"
        statusRadarTexto.contains("Falha", ignoreCase = true) -> "🔴 Falha na conexão — reconectando..."
        statusRadarTexto.contains("Radar pausado", ignoreCase = true) -> "⚪ Radar pausado"
        statusRadarTexto.isBlank() -> "⚪ Radar pausado"
        else -> "⚪ Radar pausado"
    }

    private val paintLiqLinha = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.4f
        pathEffect = DashPathEffect(floatArrayOf(8f, 6f), 0f)
    }
    private val paintLiqTexto = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 20f
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }

    private val fmtHora = SimpleDateFormat("HH:mm:ss.SSS", Locale("pt", "BR")).apply {
        timeZone = TimeZone.getTimeZone("America/Sao_Paulo")
    }

    private fun formatarHoraMs(ms: Long): String = synchronized(fmtHora) { fmtHora.format(Date(ms)) }

    /** Inicia (ou reinicia) os streams de liquidação + fluxo. */
    fun iniciarRadarLiquidacoes(
        context: Context,
        filtroSimbolo: String = "ALL",
        onAtualizarUi: (EventoLiquidacao) -> Unit
    ) {
        pararRadar(silencioso = true)
        tentativasReconexao = 0
        ultimoFiltro = filtroSimbolo
        ultimoCallback = onAtualizarUi
        if (!runCatching { OfflineResilienceAndLocalEngine.temInternetAtiva(context) }.getOrDefault(true)) {
            atualizarStatus("🔴 Sem internet — toque para reconectar")
            return
        }
        conectarFluxos(filtroSimbolo, onAtualizarUi)
    }

    /** Retoma os streams usados (após voltar do background). */
    fun retomarRadar(context: Context) {
        val cb = ultimoCallback ?: return
        if (radarAtivo) return
        iniciarRadarLiquidacoes(context, ultimoFiltro, cb)
    }

    private fun agendarReconexao() {
        if (!radarAtivo || reconectarAgendado) return
        if (tentativasReconexao >= MAX_RECONEXOES) {
            radarAtivo = false
            reconectarAgendado = false
            atualizarStatus("🔴 Falha na conexão — reconecte manualmente")
            return
        }
        reconectarAgendado = true
        tentativasReconexao++
        atualizarStatus("🟡 Reconectando aos fluxos reais...")
        val espera = (600L * tentativasReconexao).coerceAtMost(8_000L)
        val r = Runnable {
            reconexaoRunnable = null
            val filtro = ultimoFiltro
            val cb = ultimoCallback
            reconectarAgendado = false
            if (radarAtivo && cb != null) {
                fecharSockets()
                conectarFluxos(filtro, cb)
            }
        }
        reconexaoRunnable = r
        mainHandler.postDelayed(r, espera)
    }

    private fun fecharSockets() {
        val b = wsBinance
        wsBinance = null
        runCatching { b?.cancel() }
        val y = wsBybit
        wsBybit = null
        runCatching { y?.cancel() }
    }

    private fun conectarFluxos(filtroSimbolo: String, onAtualizarUi: (EventoLiquidacao) -> Unit) {
        radarAtivo = true
        ultimoFiltro = filtroSimbolo
        ultimoCallback = onAtualizarUi
        atualizarStatus("🟡 Conectando aos fluxos reais (Binance Futures)...")
        conectarBinance()
        conectarBybit()
    }

    private fun conectarBinance() {
        val url = BINANCE_STREAM_BASE + BINANCE_COMBINED
        val req = Request.Builder().url(url).build()
        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (webSocket != wsBinance) return
                reconectarAgendado = false
                tentativasReconexao = 0
                atualizarStatus("🟢 AO VIVO · Binance Futures · conectado")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (webSocket != wsBinance) return
                tratarMensagemBinance(text)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (webSocket != wsBinance) return
                atualizarStatus("🔴 Falha na conexão (${t.message ?: "rede"}) — reconectando...")
                agendarReconexao()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (webSocket != wsBinance) return
                if (radarAtivo && code != 1000) {
                    atualizarStatus("🟡 Conexão fechada ($code) — reconectando...")
                    agendarReconexao()
                } else if (!radarAtivo) {
                    atualizarStatus("⚪ Radar pausado")
                }
            }
        }
        wsBinance = client.newWebSocket(req, listener)
    }

    private fun conectarBybit() {
        val req = Request.Builder().url(BYBIT_WS).build()
        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (webSocket != wsBybit) return
                runCatching { webSocket.send(BYBIT_SUBSCRIBE) }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (webSocket != wsBybit) return
                val root = SafeReadingGuard.parseJsonSeguro(text.trim()) ?: return
                processarBybitLiquidacao(root)
            }

            // Bybit é fonte secundária: falhas não derrubam o radar principal.
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {}

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {}
        }
        wsBybit = client.newWebSocket(req, listener)
    }

    private fun tratarMensagemBinance(text: String) {
        val trimmed = text.trimStart()
        if (trimmed.startsWith("[")) {
            val arr = SafeReadingGuard.parseJsonArraySeguro(trimmed) ?: return
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                if (item.optString("e") == "forceOrder" || item.has("o")) processarLiquidacaoBinance(item)
            }
            return
        }
        val root = SafeReadingGuard.parseJsonSeguro(trimmed) ?: return
        val data = root.optJSONObject("data") ?: root
        when (data.optString("e")) {
            "forceOrder" -> processarLiquidacaoBinance(data)
            "trade" -> processarTrade(data)
            "bookTicker" -> processarBookTicker(data)
            else -> if (data.has("o")) processarLiquidacaoBinance(data)
        }
    }

    private fun processarBookTicker(d: JSONObject) {
        val bid = d.optString("b", "").toDoubleOrNull() ?: return
        val ask = d.optString("a", "").toDoubleOrNull() ?: return
        if (bid > 0.0 && ask > 0.0) {
            ultimoPrecoMercado = (bid + ask) / 2.0
            spreadMercado = (ask - bid).coerceAtLeast(0.0)
        }
    }

    private fun processarTrade(d: JSONObject) {
        val simbRaw = d.optString("s", "")
        if (simbRaw.isEmpty()) return
        val preco = d.optString("p", "").toDoubleOrNull() ?: return
        val qty = d.optString("q", "").toDoubleOrNull() ?: return
        val usd = preco * qty
        if (usd <= 0.0) return

        // m = true -> comprador é maker -> vendedor agrediu o mercado (venda agressiva).
        val compra = !d.optBoolean("m", false)
        val agora = System.currentTimeMillis()
        val horaEvento = d.optLong("T", agora)
        ultimoTradeMs = agora
        if (preco > 0.0) ultimoPrecoMercado = preco

        synchronized(lockFluxo) {
            janelaFluxo.addLast(PontoFluxo(agora, usd, compra))
            val limite = agora - JANELA_FLUXO_MS
            while (janelaFluxo.isNotEmpty() && janelaFluxo.first.ms < limite) janelaFluxo.removeFirst()
            var c = 0.0
            var v = 0.0
            for (p in janelaFluxo) {
                if (p.compra) c += p.usd else v += p.usd
            }
            fluxoCompraJanelaUsd = c
            fluxoVendaJanelaUsd = v
        }

        // Ordem agressiva grande (tier explícito).
        val tier = tierDe(usd)
        if (tier.isNotEmpty()) {
            registrarEvento(
                simbRaw = simbRaw,
                preco = preco,
                qty = qty,
                usd = usd,
                isLongLiq = !compra,
                lado = if (compra) "COMPRA AGR" else "VENDA AGR",
                tipo = if (compra) TipoEventoFluxo.COMPRA_AGRESSIVA else TipoEventoFluxo.VENDA_AGRESSIVA,
                tier = tier,
                horaMsValor = horaEvento
            )
        }

        detectarSweep(simbRaw, preco, compra, usd, agora)

        // Atualiza a barra/UI no máximo a cada ~300ms.
        notificarUi()
    }

    private fun detectarSweep(simbRaw: String, preco: Double, compra: Boolean, usd: Double, agora: Long) {
        val base = baseDoSimbolo(simbRaw)
        var emitirLado = ""
        var emitirSoma = 0.0
        var emitirTier = ""
        synchronized(lockBursts) {
            val estado = bursts[base]
            if (estado == null || estado.compra != compra || agora - estado.inicioMs > JANELA_BURST_MS) {
                bursts[base] = BurstState(compra, usd, 1, agora)
            } else {
                estado.somaUsd += usd
                estado.qtd += 1
                val soma = estado.somaUsd
                val ultimo = ultimoSweepMs[base] ?: 0L
                if (soma >= LIMIAR_SWEEP_USD && agora - ultimo > COOLDOWN_SWEEP_MS) {
                    ultimoSweepMs[base] = agora
                    emitirLado = if (compra) "SWEEP COMPRA" else "SWEEP VENDA"
                    emitirSoma = soma
                    emitirTier = when {
                        soma >= TIER_1M -> "$1M+"
                        soma >= TIER_100K -> "$100K+"
                        else -> "$25K+"
                    }
                }
            }
        }
        if (emitirLado.isNotEmpty()) {
            registrarEvento(
                simbRaw = simbRaw,
                preco = preco,
                qty = emitirSoma / preco.coerceAtLeast(1e-9),
                usd = emitirSoma,
                isLongLiq = !compra,
                lado = emitirLado,
                tipo = if (compra) TipoEventoFluxo.VARREDURA_COMPRA else TipoEventoFluxo.VARREDURA_VENDA,
                tier = emitirTier,
                horaMsValor = agora
            )
        }
    }

    private fun processarLiquidacaoBinance(root: JSONObject) {
        val o = root.optJSONObject("o") ?: return
        val simbRaw = o.optString("s", "")
        if (simbRaw.isEmpty()) return
        val side = o.optString("S", "SELL") // SELL = long liquidado | BUY = short liquidado
        val preco = o.optString("ap", o.optString("p", "0")).toDoubleOrNull() ?: 0.0
        val qty = o.optString("q", "0").toDoubleOrNull() ?: 0.0
        val usd = preco * qty
        if (usd < 150.0) return

        val isLong = side.equals("SELL", true)
        if (isLong) totalLongLiquidadoUsd += usd else totalShortLiquidadoUsd += usd
        ultimaLiquidacaoMs = System.currentTimeMillis()
        registrarEvento(
            simbRaw = simbRaw,
            preco = preco,
            qty = qty,
            usd = usd,
            isLongLiq = isLong,
            lado = if (isLong) "LONG LIQ" else "SHORT LIQ",
            tipo = TipoEventoFluxo.LIQUIDACAO,
            tier = tierDe(usd),
            horaMsValor = root.optLong("E", System.currentTimeMillis())
        )
    }

    private fun processarBybitLiquidacao(root: JSONObject) {
        val topic = root.optString("topic", "")
        if (!topic.startsWith("allLiquidation", ignoreCase = true)) return
        val data = root.optJSONArray("data") ?: return
        for (i in 0 until data.length()) {
            val item = data.optJSONObject(i) ?: continue
            val simbRaw = item.optString("s", "")
            if (simbRaw.isEmpty()) continue
            val preco = item.optString("p", "0").toDoubleOrNull() ?: continue
            val qty = item.optString("v", "0").toDoubleOrNull() ?: continue
            val usd = preco * qty
            if (usd < 150.0) continue
            // Bybit: lado "Sell" = posição long liquidada | "Buy" = short liquidado.
            val isLong = item.optString("S", "").equals("Sell", true)
            if (isLong) totalLongLiquidadoUsd += usd else totalShortLiquidadoUsd += usd
            ultimaLiquidacaoMs = System.currentTimeMillis()
            registrarEvento(
                simbRaw = simbRaw,
                preco = preco,
                qty = qty,
                usd = usd,
                isLongLiq = isLong,
                lado = if (isLong) "LONG LIQ" else "SHORT LIQ",
                tipo = TipoEventoFluxo.LIQUIDACAO,
                tier = tierDe(usd),
                horaMsValor = item.optLong("T", System.currentTimeMillis())
            )
        }
    }

    private fun registrarEvento(
        simbRaw: String,
        preco: Double,
        qty: Double,
        usd: Double,
        isLongLiq: Boolean,
        lado: String,
        tipo: TipoEventoFluxo,
        tier: String,
        horaMsValor: Long
    ) {
        val base = simbRaw.uppercase(Locale.US).removeSuffix("USDT").removeSuffix("USD")
        if (base.isEmpty()) return
        val ev = EventoLiquidacao(
            simbolo = "$base/USDT",
            lado = lado,
            isLongLiq = isLongLiq,
            preco = preco,
            quantidade = qty,
            valorUsd = usd,
            horaMs = formatarHoraMs(horaMsValor),
            tipo = tipo,
            tier = tier
        )
        synchronized(historicoSessao) {
            if (historicoSessao.size >= MAX_HISTORICO) historicoSessao.removeLast()
            historicoSessao.addFirst(ev)
        }
        ultimaAtualizacaoMs = System.currentTimeMillis()
        notificarUi()
    }

    /** Notifica a UI (throttle ~300ms) sem empurrar dezenas de updates por segundo. */
    private fun notificarUi() {
        val agora = System.currentTimeMillis()
        if (agora - ultimoPostUiMs < 300L) return
        ultimoPostUiMs = agora
        val cb = ultimoCallback
        val st = ultimoStatusCallback
        val ultimo = synchronized(historicoSessao) { historicoSessao.peekFirst() }
        val status = statusAoVivoTexto()
        mainHandler.post {
            ultimo?.let { cb?.invoke(it) }
            st?.invoke(status)
        }
    }

    private fun tierDe(usd: Double): String = when {
        usd >= TIER_1M -> "$1M+"
        usd >= TIER_100K -> "$100K+"
        usd >= TIER_10K -> "$10K+"
        else -> ""
    }

    /** Encerra os streams. */
    fun pararRadar(silencioso: Boolean = false) {
        radarAtivo = false
        reconectarAgendado = false
        tentativasReconexao = 0
        reconexaoRunnable?.let { mainHandler.removeCallbacks(it) }
        reconexaoRunnable = null
        val b = wsBinance
        wsBinance = null
        try { b?.close(1000, "Radar pausado") } catch (_: Exception) {}
        try { b?.cancel() } catch (_: Exception) {}
        val y = wsBybit
        wsBybit = null
        try { y?.close(1000, "Radar pausado") } catch (_: Exception) {}
        try { y?.cancel() } catch (_: Exception) {}
        if (!silencioso) atualizarStatus("⚪ Radar pausado")
    }

    fun obterUltimasLiquidacoes(): List<EventoLiquidacao> =
        synchronized(historicoSessao) { historicoSessao.toList() }

    /** Eventos reais do ativo primeiro; demais pares reais entram como fallback. */
    fun obterLiquidacoesPriorizadas(filtroSimbolo: String, limite: Int = 12): List<EventoLiquidacao> {
        val snapshot = obterUltimasLiquidacoes()
        val relevantes = snapshot.filter { combinaBaseSimbolo(it.simbolo, filtroSimbolo) }
        val resto = snapshot.filterNot { combinaBaseSimbolo(it.simbolo, filtroSimbolo) }
        return (relevantes + resto).take(limite.coerceAtLeast(1))
    }

    private fun combinaBaseSimbolo(simboloStream: String, filtroSimbolo: String): Boolean {
        val baseFiltro = baseDoSimbolo(filtroSimbolo)
        if (baseFiltro.isEmpty() || baseFiltro == "ALL") return true
        return baseDoSimbolo(simboloStream) == baseFiltro
    }

    private fun baseDoSimbolo(simboloRaw: String): String {
        val limpo = simboloRaw.trim().uppercase(Locale.US).replace("-", "").replace("/", "")
        return limpo.removeSuffix("USDT").removeSuffix("USD").removeSuffix("BUSD")
    }

    /**
     * Desenha os níveis recentes de liquidação do ativo focado diretamente sobre o gráfico de candles.
     * Apenas liquidações oficiais são marcadas (fluxo agressivo não polui o gráfico).
     */
    fun desenharMarcasLiquidacaoNoGrafico(
        canvas: Canvas,
        simboloGrafico: String,
        minPreco: Double,
        maxPreco: Double,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float
    ) {
        if (!exibirMarcasNoGrafico || maxPreco <= minPreco || bottom <= top) return
        val baseAtivo = simboloGrafico.replace("-", "").replace("/", "").uppercase(Locale.US)
            .removeSuffix("USDT").removeSuffix("USD")
        if (baseAtivo.isEmpty()) return

        val recentesDoAtivo = obterUltimasLiquidacoes()
            .filter {
                it.tipo == TipoEventoFluxo.LIQUIDACAO &&
                    it.simbolo.startsWith(baseAtivo, true) &&
                    it.preco in minPreco..maxPreco
            }
            .take(4)
        if (recentesDoAtivo.isEmpty()) return

        val chartH = bottom - top
        for (ev in recentesDoAtivo) {
            val y = bottom - (((ev.preco - minPreco) / (maxPreco - minPreco)).toFloat() * chartH)
            val cor = if (ev.isLongLiq) Color.parseColor("#EF4444") else Color.parseColor("#10B981")

            paintLiqLinha.color = Color.argb(185, Color.red(cor), Color.green(cor), Color.blue(cor))
            canvas.drawLine(left, y, right, y, paintLiqLinha)

            paintLiqTexto.color = cor
            val tag = "${ev.lado} $${formatarK(ev.valorUsd)}"
            canvas.drawText(tag, left + 10f, (y - 5f).coerceAtLeast(top + 20f), paintLiqTexto)
        }
    }

    fun criarCardRadarLiquidacoesAoVivo(context: Context): LinearLayout {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val density = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(tema.bgCard())
                setStroke(1, tema.borderCard())
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, dp(8), 0, dp(8)) }
        }

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(6))
        }
        header.addView(TextView(context).apply {
            text = "RADAR DE LIQUIDAÇÕES + FLUXO AO VIVO"
            textSize = 11f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(tema.accent())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })

        var modoFiltro = "ALL"
        val btnFiltro = TextView(context).apply {
            text = "Global (Todos)"
            textSize = 9.5f
            AppGlobalThemeEngine.estilizarBotaoPadrao(context, this, AppGlobalThemeEngine.EstiloBotaoApp.PRIMARIO)
        }
        header.addView(btnFiltro)
        card.addView(header)

        val txtStatus = TextView(context).apply {
            text = statusResumo()
            textSize = 9.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(tema.textSecondary())
            setPadding(0, 0, 0, dp(2))
        }
        card.addView(txtStatus)

        val txtResumo = TextView(context).apply {
            text = "Conectando ao fluxo real de mercado..."
            textSize = 10f
            typeface = Typeface.MONOSPACE
            setTextColor(tema.textSecondary())
            setPadding(0, 0, 0, dp(6))
        }
        card.addView(txtResumo)

        val barraPressao = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(8)
            ).apply { setMargins(0, 0, 0, dp(8)) }
        }
        // Vermelho = pressão de venda / longs liquidados. Verde = pressão de compra / shorts liquidados.
        val barraVenda = View(context).apply {
            setBackgroundColor(if (tema.isLight) Color.parseColor("#B91C1C") else Color.parseColor("#EF4444"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.5f)
        }
        val barraCompra = View(context).apply {
            setBackgroundColor(if (tema.isLight) Color.parseColor("#047857") else Color.parseColor("#10B981"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.5f)
        }
        barraPressao.addView(barraVenda)
        barraPressao.addView(barraCompra)
        card.addView(barraPressao)

        // Lista fixa: 6 slots pré-alocados (sem removeAllViews/addView por tick) => sem "pulo" de layout.
        val alturaFeed = dp(196)
        val alturaSlot = dp(28)
        val feedContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                alturaFeed
            )
        }
        data class SlotLiq(val row: LinearLayout, val badge: TextView, val corpo: TextView, val hora: TextView)
        val slots = ArrayList<SlotLiq>(6)
        repeat(6) {
            val badge = TextView(context).apply {
                text = ""
                textSize = 9f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(Color.WHITE)
                setPadding(dp(6), dp(1), dp(6), dp(1))
                maxLines = 1
            }
            val corpo = TextView(context).apply {
                text = "-"
                textSize = 10f
                typeface = Typeface.MONOSPACE
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val hora = TextView(context).apply {
                text = ""
                textSize = 9f
                typeface = Typeface.MONOSPACE
                maxLines = 1
            }
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8), 0, dp(8), 0)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    alturaSlot
                ).apply { setMargins(0, 0, 0, dp(2)) }
                addView(badge)
                addView(corpo)
                addView(hora)
            }
            feedContainer.addView(row)
            slots.add(SlotLiq(row, badge, corpo, hora))
        }
        AppGlobalThemeEngine.vincularAutoTemaEmContainerDinamico(context, feedContainer)
        card.addView(feedContainer)

        fun renderizarFeed() {
            if (!card.isAttachedToWindow) return
            val tAtual = AppGlobalThemeEngine.obterTemaAtual(context)
            val agora = System.currentTimeMillis()
            val liqRecente = ultimaLiquidacaoMs > 0 && agora - ultimaLiquidacaoMs < LIQ_RECENTE_MS
            val fluxoRecente = ultimoTradeMs > 0 && agora - ultimoTradeMs < FLUXO_RECENTE_MS
            val totalLiquido = totalLongLiquidadoUsd + totalShortLiquidadoUsd
            val compraJanela = fluxoCompraJanelaUsd
            val vendaJanela = fluxoVendaJanelaUsd
            val totalFluxo = compraJanela + vendaJanela

            // Usa liquidações quando recentes; senão, usa fluxo agressivo real (nunca trava em 50/50).
            val usarFluxo = (!liqRecente || totalLiquido <= 0.0) && totalFluxo > 0.0
            val pesoVenda: Double
            val pesoCompra: Double
            if (usarFluxo) {
                pesoVenda = vendaJanela
                pesoCompra = compraJanela
            } else {
                pesoVenda = totalLongLiquidadoUsd
                pesoCompra = totalShortLiquidadoUsd
            }
            val somaBarra = pesoVenda + pesoCompra
            val pctVenda = if (somaBarra > 0.0) ((pesoVenda / somaBarra) * 100.0).toFloat().coerceIn(4f, 96f) else 50f
            val pctCompra = 100f - pctVenda
            (barraVenda.layoutParams as LinearLayout.LayoutParams).weight = pctVenda
            (barraCompra.layoutParams as LinearLayout.LayoutParams).weight = pctCompra
            barraVenda.requestLayout()
            barraCompra.requestLayout()

            val stResumo = statusResumo()
            txtStatus.text = stResumo
            txtStatus.setTextColor(if (stResumo.startsWith("??") || stResumo.startsWith("??")) tAtual.accent() else tAtual.textSecondary())

            txtResumo.text = when {
                usarFluxo -> {
                    val pctC = if (totalFluxo > 0.0) ((compraJanela / totalFluxo) * 100.0).toInt() else 0
                    val pctV = 100 - pctC
                    if (totalLiquido > 0.0) {
                        "Liquidações: Long ${'$'}${formatarK(totalLongLiquidadoUsd)} | Short ${'$'}${formatarK(totalShortLiquidadoUsd)}  |  " +
                            "Fluxo ${JANELA_FLUXO_MS / 1000}s: Compra ${'$'}${formatarK(compraJanela)} ($pctC%) | Venda ${'$'}${formatarK(vendaJanela)} ($pctV%)"
                    } else {
                        "Fluxo real ${JANELA_FLUXO_MS / 1000}s: Compra ${'$'}${formatarK(compraJanela)} ($pctC%) | Venda ${'$'}${formatarK(vendaJanela)} ($pctV%) - sem liquidação forçada no momento"
                    }
                }
                liqRecente && totalLiquido > 0.0 -> {
                    val pctL = ((totalLongLiquidadoUsd / totalLiquido) * 100.0).toInt()
                    "Sessão de liquidações: Longs ${'$'}${formatarK(totalLongLiquidadoUsd)} ($pctL%) | Shorts ${'$'}${formatarK(totalShortLiquidadoUsd)} (${100 - pctL}%)"
                }
                stResumo.contains("AO VIVO", ignoreCase = true) ->
                    "AO VIVO - aguardando primeiro fluxo real do mercado..."
                stResumo.contains("Conectando", ignoreCase = true) || stResumo.contains("Reconectando", ignoreCase = true) ||
                    stResumo.contains("Falha", ignoreCase = true) || stResumo.contains("Sem internet", ignoreCase = true) -> stResumo
                else -> "Radar ${if (stResumo.isBlank()) "pausado" else stResumo} - toque para iniciar"
            }
            txtResumo.setTextColor(tAtual.textSecondary())
            txtResumo.maxLines = 2
            txtResumo.ellipsize = android.text.TextUtils.TruncateAt.END

            val eventos = obterLiquidacoesPriorizadas(ultimoFiltro, slots.size)
            for (i in slots.indices) {
                val slot = slots[i]
                val ev = eventos.getOrNull(i)
                val bg = slot.row.background as? GradientDrawable ?: GradientDrawable().also { slot.row.background = it }
                if (ev == null) {
                    slot.badge.text = ""
                    slot.badge.background = null
                    slot.corpo.text = if (i == 0 && eventos.isEmpty()) {
                        when {
                            usarFluxo || fluxoRecente -> {
                                val pctC = if (totalFluxo > 0.0) ((compraJanela / totalFluxo) * 100.0).toInt() else 0
                                "Fluxo real ativo - sem evento >= $10K. Compra ${formatarK(compraJanela)} ($pctC%) · Venda ${formatarK(vendaJanela)} (${100 - pctC}%)"
                            }
                            statusRadarTexto.contains("AO VIVO", true) -> "AO VIVO - aguardando primeiro fluxo real do mercado..."
                            statusRadarTexto.contains("Conectando", true) || statusRadarTexto.contains("Reconectando", true) ||
                                statusRadarTexto.contains("Falha", true) || statusRadarTexto.contains("Sem internet", true) -> statusRadarTexto
                            else -> "Aguardando fluxo do mercado - toque para iniciar o radar"
                        }
                    } else "-"
                    slot.corpo.setTextColor(tAtual.textSecondary())
                    slot.hora.text = ""
                    bg.cornerRadius = dp(6).toFloat()
                    bg.setColor(if (i == 0 && eventos.isEmpty()) Color.TRANSPARENT else tAtual.bgInput())
                    bg.setStroke(if (i == 0 && eventos.isEmpty()) 0 else 1, tAtual.borderCard())
                    slot.row.alpha = if (i == 0 || eventos.isNotEmpty()) 1f else 0.35f
                    continue
                }

                val corBadge = if (ev.isLongLiq)
                    (if (tAtual.isLight) Color.parseColor("#B91C1C") else Color.parseColor("#EF4444"))
                else (if (tAtual.isLight) Color.parseColor("#047857") else Color.parseColor("#10B981"))
                val badgeBg = slot.badge.background as? GradientDrawable ?: GradientDrawable().also { slot.badge.background = it }
                badgeBg.cornerRadius = dp(4).toFloat()
                badgeBg.setColor(corBadge)
                slot.badge.text = ev.lado
                slot.badge.setTextColor(Color.WHITE)

                val tierTxt = if (ev.tier.isNotEmpty()) " [${ev.tier}]" else ""
                slot.corpo.text = "  ${ev.simbolo} · ${'$'}${formatarK(ev.valorUsd)}$tierTxt @ ${if (ev.preco >= 100) String.format(Locale.US, "%.2f", ev.preco) else String.format(Locale.US, "%.4f", ev.preco)}"
                slot.corpo.setTextColor(tAtual.textPrimary())
                slot.hora.text = ev.horaMs
                slot.hora.setTextColor(tAtual.textSecondary())
                bg.cornerRadius = dp(6).toFloat()
                bg.setColor(tAtual.bgInput())
                bg.setStroke(1, tAtual.borderCard())
                slot.row.alpha = 1f
            }
        }

        val uiCb: (EventoLiquidacao) -> Unit = { renderizarFeed() }
        val statusCb: (String) -> Unit = { renderizarFeed() }
        val appCtx = context.applicationContext

        txtStatus.setOnClickListener {
            iniciarRadarLiquidacoes(appCtx, modoFiltro, uiCb)
        }
        btnFiltro.setOnClickListener {
            modoFiltro = when (modoFiltro) {
                "ALL" -> "BTC"
                "BTC" -> "ETH"
                "ETH" -> "SOL"
                else -> "ALL"
            }
            btnFiltro.text = when (modoFiltro) {
                "ALL" -> "Global (Todos)"
                "BTC" -> "Filtro: BTC"
                "ETH" -> "Filtro: ETH"
                else -> "Filtro: SOL"
            }
            iniciarRadarLiquidacoes(appCtx, modoFiltro, uiCb)
        }

        card.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                ultimoStatusCallback = statusCb
                ultimoCallback = uiCb
                renderizarFeed()
                if (!radarAtivo) iniciarRadarLiquidacoes(appCtx, modoFiltro, uiCb)
            }

            override fun onViewDetachedFromWindow(v: View) {
                if (ultimoCallback === uiCb) ultimoCallback = null
                if (ultimoStatusCallback === statusCb) ultimoStatusCallback = null
            }
        })
        return card
    }

    private fun formatarK(valor: Double): String = when {
        valor >= 1_000_000.0 -> String.format(Locale.US, "%.2fM", valor / 1_000_000.0)
        valor >= 1_000.0 -> String.format(Locale.US, "%.1fK", valor / 1_000.0)
        else -> String.format(Locale.US, "%.0f", valor)
    }
}
