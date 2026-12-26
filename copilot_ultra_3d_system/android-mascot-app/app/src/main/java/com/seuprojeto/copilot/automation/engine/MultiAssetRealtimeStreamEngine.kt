package com.seuprojeto.copilot.automation.engine

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/** Um tick real de mercado, com timestamp em milissegundos. */
data class TickTempoReal(
    val simbolo: String,
    val preco: Double,
    val variacaoPct: Double,
    val timestampMs: Long,
    val horaFormatadaMs: String,
    val fonte: String // "WS-STREAM" ou "FAST-TICK"
)

/**
 * Streaming multi-ativo em milissegundos (v13).
 *
 * Canal 1 — Cripto: WebSocket público da Binance (@ticker), push a cada negociação,
 *           com rotação de hosts e reconexão automática.
 * Canal 2 — Forex / Ouro / Índices / Ações: fast-poll assíncrono (1,2 s) no endpoint
 *           leve do Yahoo Finance (Chart v8), com timestamp em ms.
 * Canal 3 — Alertas de preço: monitor contínuo (2 s) e disparo na notificação única.
 */
object MultiAssetRealtimeStreamEngine {

    private const val PREFS_ALERTAS = "copilot_price_alerts_v13"
    private const val CANAL_ALERTA = "ALERTA PREÇO"

    private val hosts = listOf(
        "wss://stream.binance.com:9443",
        "wss://stream.binance.com:443",
        "wss://data-stream.binance.vision"
    )

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val main = Handler(Looper.getMainLooper())
    private val fmtHoraMs = SimpleDateFormat("HH:mm:ss.SSS", Locale("pt", "BR")).apply {
        timeZone = TimeZone.getTimeZone("America/Sao_Paulo")
    }

    @Volatile private var simboloStreamingAtual = ""
    @Volatile private var webSocketAtual: WebSocket? = null
    @Volatile private var ultimoTickEmitMs = 0L
    private var pollJob: Job? = null
    private var alertaJob: Job? = null
    private var reconexaoWsJob: Job? = null
    private var hostIdx = 0
    private var tentativasWs = 0
    @Volatile private var contextoApp: Context? = null
    @Volatile private var onTickAtual: ((TickTempoReal) -> Unit)? = null

    private data class AlertaPreco(val simbolo: String, val alvo: Double, val acima: Boolean)

    private val alertas = ConcurrentHashMap<String, AlertaPreco>()
    @Volatile private var alertasCarregados = false

    /** Intervalo do fast-poll não-cripto (1,2 s normal · 15 s em eco real). */
    @Volatile var intervaloFastPollMs: Long = 1_200L

    /** Intervalo do monitor de alertas fora do ativo em streaming (2 s normal · 15 s em eco). */
    @Volatile var intervaloAlertaMs: Long = 2_000L

    private val basesCripto = setOf(
        "BTC", "ETH", "BNB", "XRP", "SOL", "ADA", "DOGE", "AVAX", "DOT", "LINK",
        "LTC", "TRX", "MATIC", "POL", "SHIB", "ATOM", "ETC", "XLM", "BCH", "FIL",
        "APT", "ARB", "OP", "NEAR", "INJ", "SUI", "TON", "PEPE", "WIF", "SEI",
        "TIA", "RNDR", "GALA", "SAND", "MANA", "AXS", "FTM", "HBAR", "VET", "ALGO",
        "EOS", "EGLD", "THETA", "AAVE", "UNI", "MKR", "GRT", "IMX", "FLOW", "CHZ",
        "CRV", "SNX", "COMP", "LDO", "STX", "KAS", "AR", "WLD", "JUP", "PYTH",
        "ENA", "ONDO", "FET", "RENDER", "TAO", "JTO", "STRK", "BLUR", "ORDI"
    )

    private fun horaMs(ms: Long): String = synchronized(fmtHoraMs) { fmtHoraMs.format(Date(ms)) }

    /** Inicia o stream do ativo em foco (cripto por WebSocket; demais por fast-poll). */
    fun iniciarStreamAtivo(
        context: Context,
        simboloRaw: String,
        yahooTickerOverride: String = "",
        onTickRecebido: (TickTempoReal) -> Unit
    ) {
        val simbolo = normalizar(simboloRaw)
        if (simbolo.isEmpty()) return
        contextoApp = context.applicationContext
        carregarAlertas(context)
        iniciarMonitorAlertas(context)
        onTickAtual = onTickRecebido

        if (simbolo == simboloStreamingAtual && (webSocketAtual != null || pollJob?.isActive == true)) return

        pararStreamInterno()
        simboloStreamingAtual = simbolo

        val parBinance = parBinance(simbolo)
        if (parBinance != null) {
            conectarWebSocketCripto(simbolo, parBinance)
        } else {
            iniciarFastPollNaoCripto(simbolo, yahooTickerOverride)
        }
    }

    /** Encerra o stream atual (mantém o monitor de alertas agendados). */
    fun pararStream() = pararStreamInterno()

    /** Encerra stream + monitor de alertas (chamado ao destruir o app). */
    fun pararTudo() {
        pararStreamInterno()
        alertaJob?.cancel()
        alertaJob = null
        onTickAtual = null
    }

    fun estaTransmitindo(simbolo: String): Boolean {
        val s = normalizar(simbolo)
        return s.isNotEmpty() && s == simboloStreamingAtual &&
            (webSocketAtual != null || pollJob?.isActive == true)
    }

    fun fonteDoAtivo(simbolo: String): String =
        if (parBinance(simbolo) != null) "WS-STREAM" else "FAST-TICK"

    // ------------------------------------------------------------------
    // Canal 1 — WebSocket cripto
    // ------------------------------------------------------------------

    private fun conectarWebSocketCripto(simbolo: String, par: String) {
        if (simboloStreamingAtual != simbolo) return
        val host = hosts[hostIdx % hosts.size]
        val req = Request.Builder().url("$host/ws/$par@ticker").build()
        webSocketAtual = client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                tentativasWs = 0
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val o = SafeReadingGuard.parseJsonSeguro(text) ?: return
                    val preco = o.optString("c", "0").toDoubleOrNull() ?: return
                    if (preco <= 0.0) return
                    val varPct = o.optString("P", "0").toDoubleOrNull() ?: 0.0
                    val ts = o.optLong("E", System.currentTimeMillis())
                    if (simboloStreamingAtual != simbolo) return
                    val tick = TickTempoReal(simbolo, preco, varPct, ts, horaMs(ts), "WS-STREAM")
                    verificarDisparoAlerta(tick)
                    emitir(tick)
                } catch (_: Exception) {}
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (simboloStreamingAtual != simbolo) return
                tentativasWs++
                hostIdx++
                val espera = (500L * tentativasWs).coerceAtMost(8_000L)
                reconexaoWsJob?.cancel()
                reconexaoWsJob = scope.launch {
                    delay(espera)
                    if (simboloStreamingAtual == simbolo) conectarWebSocketCripto(simbolo, par)
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (simboloStreamingAtual == simbolo && webSocketAtual === webSocket) {
                    webSocketAtual = null
                }
            }
        })
    }

    // ------------------------------------------------------------------
    // Canal 2 — Fast-poll Yahoo para Forex / Índices / Ações
    // ------------------------------------------------------------------

    private fun iniciarFastPollNaoCripto(simbolo: String, yahooOverride: String) {
        val ticker = yahooOverride.ifBlank { tickerYahoo(simbolo) }
        pollJob = scope.launch {
            while (isActive && simboloStreamingAtual == simbolo) {
                val ctx = contextoApp
                if (ctx != null && OfflineResilienceAndLocalEngine.temInternetAtiva(ctx)) {
                    val cotacao = buscarCotacaoYahoo(ticker)
                    if (cotacao != null && simboloStreamingAtual == simbolo) {
                        val (preco, varPct) = cotacao
                        val agora = System.currentTimeMillis()
                        val tick = TickTempoReal(simbolo, preco, varPct, agora, horaMs(agora), "FAST-TICK")
                        verificarDisparoAlerta(tick)
                        emitir(tick)
                    }
                }
                delay(intervaloFastPollMs)
            }
        }
    }

    private fun emitir(tick: TickTempoReal) {
        val agora = System.currentTimeMillis()
        // Coalesce de 40 ms: preserva ms reais sem saturar a UI.
        if (agora - ultimoTickEmitMs < 40L) return
        ultimoTickEmitMs = agora
        main.post {
            if (simboloStreamingAtual == tick.simbolo) {
                runCatching { onTickAtual?.invoke(tick) }
            }
        }
    }

    // ------------------------------------------------------------------
    // Canal 3 — Alertas de preço
    // ------------------------------------------------------------------

    fun definirAlertaPreco(
        context: Context,
        simboloRaw: String,
        precoAlvo: Double,
        alertarSeAcima: Boolean = true
    ): String {
        val simbolo = normalizar(simboloRaw)
        if (simbolo.isEmpty() || precoAlvo <= 0.0) {
            return "Uso: /alerta <ATIVO> [acima|abaixo] <PRECO_ALVO> — ex.: /alerta BTCUSD 98500 ou /alerta EURUSD abaixo 1.0850"
        }
        contextoApp = context.applicationContext
        carregarAlertas(context)
        alertas[simbolo] = AlertaPreco(simbolo, precoAlvo, alertarSeAcima)
        salvarAlertas(context)
        iniciarMonitorAlertas(context)
        val direcao = if (alertarSeAcima) "acima de" else "abaixo de"
        return "🔔 Alerta armado: $simbolo $direcao $precoAlvo (monitorado em tempo real)."
    }

    fun removerAlerta(context: Context, simboloRaw: String): String {
        carregarAlertas(context)
        val simbolo = normalizar(simboloRaw)
        val removido = alertas.remove(simbolo) != null
        if (removido) {
            salvarAlertas(context)
            cancelarMonitorAlertasSeVazio()
        }
        return if (removido) "Alerta de $simbolo removido." else "Nenhum alerta ativo para $simbolo."
    }

    fun limparAlertas(context: Context): String {
        alertas.clear()
        context.getSharedPreferences(PREFS_ALERTAS, Context.MODE_PRIVATE).edit().clear().apply()
        cancelarMonitorAlertasSeVazio()
        return "Todos os alertas de preço foram removidos."
    }

    fun listarAlertas(context: Context): String {
        carregarAlertas(context)
        if (alertas.isEmpty()) {
            return "Nenhum alerta ativo. Use /alerta <ATIVO> <PRECO> (ex.: /alerta BTCUSD 98500)."
        }
        return alertas.values.sortedBy { it.simbolo }.joinToString("\n") { a ->
            "• ${a.simbolo} ${if (a.acima) "acima de" else "abaixo de"} ${a.alvo} (${fonteDoAtivo(a.simbolo)})"
        }
    }

    private fun iniciarMonitorAlertas(context: Context) {
        contextoApp = context.applicationContext
        if (alertas.isEmpty()) {
            cancelarMonitorAlertasSeVazio()
            return
        }
        if (alertaJob?.isActive == true) return
        alertaJob = scope.launch {
            while (isActive && alertas.isNotEmpty()) {
                val ctx = contextoApp
                if (ctx != null && OfflineResilienceAndLocalEngine.temInternetAtiva(ctx)) {
                    for (a in alertas.values.toList()) {
                        if (!alertas.containsKey(a.simbolo)) continue
                        // Ativo em streaming já é verificado no próprio tick.
                        if (a.simbolo == simboloStreamingAtual) continue
                        val preco = buscarPrecoParaAlerta(a.simbolo) ?: continue
                        val agora = System.currentTimeMillis()
                        verificarDisparoAlerta(
                            TickTempoReal(a.simbolo, preco, 0.0, agora, horaMs(agora), "ALERT-POLL")
                        )
                    }
                }
                if (alertas.isEmpty()) break
                delay(intervaloAlertaMs)
            }
            cancelarMonitorAlertasSeVazio()
        }
    }

    private fun cancelarMonitorAlertasSeVazio() {
        if (alertas.isNotEmpty()) return
        alertaJob?.cancel()
        alertaJob = null
    }

    private fun verificarDisparoAlerta(tick: TickTempoReal) {
        val regra = alertas[tick.simbolo] ?: return
        val atingiu = if (regra.acima) tick.preco >= regra.alvo else tick.preco <= regra.alvo
        if (!atingiu) return
        if (!alertas.remove(tick.simbolo, regra)) return
        val detalhe = "Alvo ${regra.alvo} atingido em ${tick.preco} às ${tick.horaFormatadaMs} (${tick.fonte})"
        runCatching {
            CentralEventHub.registrar(CategoriaEvento.ALERTA, "$CANAL_ALERTA: ${tick.simbolo}", detalhe)
        }
        cancelarMonitorAlertasSeVazio()
        contextoApp?.let { ctx ->
            runCatching { salvarAlertas(ctx) }
            runCatching {
                RealtimeNotificationCommandCenter.atualizarProgressoEmTempoReal(
                    ctx,
                    "🔔 $CANAL_ALERTA: ${tick.simbolo}",
                    detalhe,
                    100
                )
            }
        }
    }

    private suspend fun buscarPrecoParaAlerta(simbolo: String): Double? = withContext(Dispatchers.IO) {
        val par = parBinance(simbolo)
        if (par != null) {
            try {
                val conn = (URL("https://api.binance.com/api/v3/ticker/24hr?symbol=${par.uppercase(Locale.US)}")
                    .openConnection() as HttpURLConnection).apply {
                    connectTimeout = 4_000
                    readTimeout = 4_000
                }
                try {
                    if (conn.responseCode != 200) return@withContext null
                    val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    SafeReadingGuard.parseJsonSeguro(raw)
                        ?.optString("lastPrice", "0")
                        ?.toDoubleOrNull()
                } finally {
                    conn.disconnect()
                }
            } catch (_: Exception) {
                null
            }
        } else {
            buscarCotacaoYahoo(tickerYahoo(simbolo))?.first
        }
    }

    private fun carregarAlertas(context: Context) {
        if (alertasCarregados) return
        alertasCarregados = true
        try {
            val raw = context.getSharedPreferences(PREFS_ALERTAS, Context.MODE_PRIVATE)
                .getString("alertas_json", "[]") ?: "[]"
            val arr = SafeReadingGuard.parseJsonArraySeguro(raw) ?: JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val s = normalizar(o.optString("simbolo", ""))
                val alvo = o.optDouble("alvo", 0.0)
                if (s.isNotEmpty() && alvo > 0.0) {
                    alertas[s] = AlertaPreco(s, alvo, o.optBoolean("acima", true))
                }
            }
        } catch (_: Exception) {}
    }

    private fun salvarAlertas(context: Context) {
        try {
            val arr = JSONArray()
            alertas.values.forEach { a ->
                arr.put(JSONObject().apply {
                    put("simbolo", a.simbolo)
                    put("alvo", a.alvo)
                    put("acima", a.acima)
                })
            }
            context.getSharedPreferences(PREFS_ALERTAS, Context.MODE_PRIVATE)
                .edit().putString("alertas_json", arr.toString()).apply()
        } catch (_: Exception) {}
    }

    // ------------------------------------------------------------------
    // Utilidades de símbolo / cotação
    // ------------------------------------------------------------------

    private fun pararStreamInterno() {
        simboloStreamingAtual = ""
        reconexaoWsJob?.cancel()
        reconexaoWsJob = null
        try { webSocketAtual?.close(1000, "Troca de ativo") } catch (_: Exception) {}
        webSocketAtual = null
        pollJob?.cancel()
        pollJob = null
        tentativasWs = 0
    }

    private fun normalizar(simbolo: String): String =
        simbolo.trim().uppercase(Locale.US).replace("-", "").replace("/", "").replace("_", "")

    private fun parBinance(simboloRaw: String): String? {
        val s = normalizar(simboloRaw)
        if (s.isBlank()) return null
        return when {
            s.endsWith("USDT") && s.removeSuffix("USDT") in basesCripto -> s.lowercase(Locale.US);
            s.endsWith("USD") && s.removeSuffix("USD") in basesCripto -> s.removeSuffix("USD").lowercase(Locale.US) + "usdt"
            s in basesCripto -> s.lowercase(Locale.US) + "usdt"
            else -> null
        }
    }

    private fun tickerYahoo(simboloRaw: String): String {
        return when (normalizar(simboloRaw)) {
            "EURUSD" -> "EURUSD=X"
            "GBPUSD" -> "GBPUSD=X"
            "USDJPY" -> "USDJPY=X"
            "USDCHF" -> "USDCHF=X"
            "USDCAD" -> "USDCAD=X"
            "AUDUSD" -> "AUDUSD=X"
            "NZDUSD" -> "NZDUSD=X"
            "EURGBP" -> "EURGBP=X"
            "USDBRL" -> "BRL=X"
            "XAUUSD", "OURO" -> "GC=F"
            "XAGUSD", "PRATA" -> "SI=F"
            "WTI" -> "CL=F"
            "BRENT" -> "BZ=F"
            "NATGAS" -> "NG=F"
            "SOJA" -> "ZS=F"
            "US30" -> "^DJI"
            "NAS100", "US100" -> "^NDX"
            "US500", "SPX500" -> "^GSPC"
            "GER40" -> "^GDAXI"
            "UK100" -> "^FTSE"
            "JPN225" -> "^N225"
            "IBOV", "WIN" -> "^BVSP"
            "BTCUSD", "BTC" -> "BTC-USD"
            "ETHUSD", "ETH" -> "ETH-USD"
            "BNBUSD" -> "BNB-USD"
            "XRPUSD" -> "XRP-USD"
            "SOLUSD" -> "SOL-USD"
            "ADAUSD" -> "ADA-USD"
            "DOGEUSD" -> "DOGE-USD"
            else -> {
                val s = normalizar(simboloRaw)
                if (s.matches(Regex("^[A-Z]{4}(3|4|5|6|11)$"))) "$s.SA" else s
            }
        }
    }

    /** Consulta leve do Yahoo Chart v8: retorna (preço, variação %) ou null. */
    private suspend fun buscarCotacaoYahoo(ticker: String): Pair<Double, Double>? = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val tickerEnc = URLEncoder.encode(ticker, "UTF-8").replace("+", "%20")
            val url = URL("https://query1.finance.yahoo.com/v8/finance/chart/$tickerEnc?interval=1m&range=1d&includePrePost=false")
            conn = (url.openConnection() as HttpURLConnection).apply {
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) CopilotUltra3D/13.0")
                setRequestProperty("Accept", "application/json")
                connectTimeout = 4_000
                readTimeout = 4_000
            }
            if (conn?.responseCode != 200) return@withContext null
            val body = conn?.inputStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val chart = SafeReadingGuard.parseJsonSeguro(body)?.optJSONObject("chart") ?: return@withContext null
            val result = chart.optJSONArray("result") ?: return@withContext null
            if (result.length() == 0) return@withContext null
            val meta = result.optJSONObject(0)?.optJSONObject("meta") ?: return@withContext null
            val preco = meta.optDouble("regularMarketPrice", 0.0)
            if (preco <= 0.0) return@withContext null
            val prev = meta.optDouble("chartPreviousClose", meta.optDouble("previousClose", preco))
            val varPct = if (prev > 0.0) ((preco - prev) / prev) * 100.0 else 0.0
            preco to varPct
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}
