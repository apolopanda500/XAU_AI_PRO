package com.seuprojeto.copilot.automation.engine

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Streaming de preço em tempo real (tick a tick) para cripto via WebSocket público da Binance (10/10).
 *
 * - Coalesce de 33ms aplicado na thread de rede antes de postar na Main Thread (zero engasgo no Looper)
 * - Isolamento de instância WebSocket (ws === webSocket) para evitar race conditions ao trocar de ativo
 * - Rotação de hosts espelhos + watchdog de silêncio + cancelamento limpo de reconexões
 */
object RealtimeWebSocketPriceEngine {

    private val hosts = listOf(
        "wss://stream.binance.com:9443",
        "wss://stream.binance.com:443",
        "wss://data-stream.binance.vision"
    )

    private val handler = Handler(Looper.getMainLooper())
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    @Volatile private var rodando = false
    @Volatile private var conectado = false
    @Volatile private var simboloApp: String? = null
    @Volatile private var binSymbol: String? = null
    @Volatile private var webSocket: WebSocket? = null
    @Volatile private var ultimoEmitMs = 0L
    @Volatile private var ultimoMsgMs = 0L
    @Volatile private var ultimoPreco = 0.0

    private var hostIdx = 0
    private var tentativas = 0
    private var reconexaoRunnable: Runnable? = null

    @Volatile private var onPreco: ((String, Double) -> Unit)? = null

    fun definirListener(listener: ((String, Double) -> Unit)?) {
        onPreco = listener
    }

    private val basesCripto = setOf(
        "BTC", "ETH", "BNB", "XRP", "SOL", "ADA", "DOGE", "AVAX", "DOT", "LINK", "LTC", "TRX",
        "MATIC", "POL", "SHIB", "ATOM", "ETC", "XLM", "BCH", "FIL", "APT", "ARB", "OP", "NEAR",
        "INJ", "SUI", "TON", "PEPE", "WIF", "SEI", "TIA", "RNDR", "GALA", "SAND", "MANA", "AXS",
        "FTM", "HBAR", "VET", "ALGO", "EOS", "EGLD", "THETA", "AAVE", "UNI", "MKR", "GRT", "IMX",
        "FLOW", "CHZ", "CRV", "SNX", "COMP", "LDO", "STX", "KAS", "AR", "WLD", "JUP", "PYTH",
        "ENA", "ONDO", "FET", "RENDER", "TAO", "JTO", "STRK", "MANTA", "BLUR", "ORDI", "1000SATS"
    )

    private val watchdog = object : Runnable {
        override fun run() {
            if (!rodando) return
            val agora = SystemClock.elapsedRealtime()
            val binAtual = binSymbol
            if (conectado && binAtual != null && agora - ultimoMsgMs > 25_000L) {
                conectado = false
                val antigo = webSocket
                webSocket = null
                runCatching { antigo?.cancel() }
                hostIdx = (hostIdx + 1) % hosts.size
                conectar(binAtual)
            }
            handler.postDelayed(this, 10_000L)
        }
    }

    private fun paraBinance(simbolo: String): String? {
        val s = simbolo.trim().uppercase(Locale.US).replace("-", "").replace("/", "").replace("_", "")
        if (s.isBlank()) return null
        if (s.endsWith("USDT")) {
            val base = s.removeSuffix("USDT")
            return if (base in basesCripto) s else null
        }
        if (s.endsWith("USD")) {
            val base = s.removeSuffix("USD")
            return if (base in basesCripto) base + "USDT" else null
        }
        return if (s in basesCripto) s + "USDT" else null
    }

    fun estaTransmitindo(simbolo: String): Boolean {
        val b = paraBinance(simbolo) ?: return false
        return rodando && conectado && binSymbol == b && webSocket != null
    }

    fun ultimoPrecoRecebido(): Double = ultimoPreco

    fun iniciar(simboloApp: String) {
        val sym = simboloApp.trim().uppercase(Locale.US)
        val bin = paraBinance(sym)
        if (bin == null) {
            parar()
            return
        }
        if (rodando && binSymbol == bin && webSocket != null) return
        parar()
        this.simboloApp = sym
        this.binSymbol = bin
        rodando = true
        conectado = false
        tentativas = 0
        hostIdx = 0
        ultimoMsgMs = SystemClock.elapsedRealtime()
        handler.removeCallbacks(watchdog)
        handler.postDelayed(watchdog, 10_000L)
        conectar(bin)
    }

    private fun conectar(bin: String) {
        if (!rodando || binSymbol != bin) return
        val host = hosts[hostIdx % hosts.size]
        val url = "$host/ws/${bin.lowercase(Locale.US)}@trade"
        val req = Request.Builder().url(url).build()

        val novoWs = client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(ws: WebSocket, response: Response) {
                if (ws !== webSocket) return
                tentativas = 0
                conectado = true
                ultimoMsgMs = SystemClock.elapsedRealtime()
            }

            override fun onMessage(ws: WebSocket, text: String) {
                if (ws !== webSocket) return
                val o = SafeReadingGuard.parseJsonSeguro(text) ?: return
                val p = o.optDouble("p", Double.NaN)
                if (p.isNaN() || p <= 0.0) return

                val agora = SystemClock.elapsedRealtime()
                ultimoMsgMs = agora
                ultimoPreco = p

                // Coalesce antes de postar na Main Thread: evita saturar a fila do Looper
                if (agora - ultimoEmitMs < 33L) return
                ultimoEmitMs = agora

                val s = simboloApp ?: return
                handler.post {
                    if (rodando && simboloApp == s) {
                        runCatching { onPreco?.invoke(s, p) }
                    }
                }
            }

            override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                if (ws !== webSocket) return
                conectado = false
                if (!rodando || binSymbol != bin) return
                tentativas++
                hostIdx++
                val espera = (400L * tentativas).coerceAtMost(6_000L)
                reconexaoRunnable?.let { handler.removeCallbacks(it) }
                val r = Runnable {
                    reconexaoRunnable = null
                    if (rodando && binSymbol == bin) conectar(bin)
                }
                reconexaoRunnable = r
                handler.postDelayed(r, espera)
            }

            override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                if (ws === webSocket) conectado = false
            }
        })
        webSocket = novoWs
    }

    fun parar() {
        rodando = false
        conectado = false
        handler.removeCallbacks(watchdog)
        reconexaoRunnable?.let { handler.removeCallbacks(it) }
        reconexaoRunnable = null
        val antigo = webSocket
        webSocket = null
        runCatching { antigo?.close(1000, "stop") }
        runCatching { antigo?.cancel() }
        binSymbol = null
        simboloApp = null
        tentativas = 0
    }
}
