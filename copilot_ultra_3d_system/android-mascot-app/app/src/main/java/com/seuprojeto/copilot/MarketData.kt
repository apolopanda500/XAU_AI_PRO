/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Cotações REAIS de mercado)
 * DESENVOLVEDOR & AUTOR: Henrique De Carvalho
 * CONTATO / WHATSAPP: +55 (21) 98315-8911
 * E-MAIL: rickjax123@gmail.com
 * PROPRIEDADE INTELECTUAL EXCLUSIVA - TODOS OS DIREITOS RESERVADOS
 * ============================================================================
 * Fontes públicas, sem chave, dados reais de mercado:
 *  - Cripto  : Binance ticker/24hr  (tempo real, inclui variação %)
 *  - FX/Com/Índices : Yahoo Finance v8/finance/chart (preço + fechamento anterior)
 * ============================================================================
 */

package com.seuprojeto.copilot

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object MarketData {

    data class Quote(val nome: String, val preco: Double, val variacaoPct: Double)

    /** nome exibido -> símbolo do Yahoo (se null, usa Binance) */
    val UNIVERSO = linkedMapOf(
        "FOREX" to listOf(
            "EURUSD" to "EURUSD=X", "GBPUSD" to "GBPUSD=X", "USDJPY" to "USDJPY=X",
            "USDCHF" to "USDCHF=X", "USDCAD" to "USDCAD=X", "AUDUSD" to "AUDUSD=X",
            "NZDUSD" to "NZDUSD=X", "EURGBP" to "EURGBP=X"
        ),
        "COMODITIES" to listOf(
            "XAUUSD" to "GC=F", "XAGUSD" to "SI=F", "WTI" to "CL=F",
            "Brent" to "BZ=F", "NatGas" to "NG=F", "Soja" to "ZS=F"
        ),
        "ÍNDICES" to listOf(
            "US30" to "^DJI", "NAS100" to "^NDX", "US500" to "^GSPC",
            "GER40" to "^GDAXI", "UK100" to "^FTSE", "JPN225" to "^N225"
        ),
        "CRIPTO" to listOf(
            "BTCUSD" to "BTC-USD", "ETHUSD" to "ETH-USD", "BNBUSD" to "BNB-USD",
            "XRPUSD" to "XRP-USD", "SOLUSD" to "SOL-USD", "ADAUSD" to "ADA-USD"
        )
    )

    /** nome exibido -> símbolo Binance (para variação % real em cripto) */
    private val BINANCE = mapOf(
        "BTCUSD" to "BTCUSDT", "ETHUSD" to "ETHUSDT", "BNBUSD" to "BNBUSDT",
        "XRPUSD" to "XRPUSDT", "SOLUSD" to "SOLUSDT", "ADAUSD" to "ADAUSDT"
    )

    /**
     * Fallback de candles FX quando o Yahoo bloqueia/limita o aparelho.
     * Frankfurter (BCE, diário, sem chave) cobre os pares de moedas principais.
     */
    private val FRANKFURTER = mapOf(
        "EURUSD" to ("EUR" to "USD"), "GBPUSD" to ("GBP" to "USD"),
        "USDJPY" to ("USD" to "JPY"), "USDCHF" to ("USD" to "CHF"),
        "USDCAD" to ("USD" to "CAD"), "AUDUSD" to ("AUD" to "USD"),
        "NZDUSD" to ("NZD" to "USD"), "EURGBP" to ("EUR" to "GBP")
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    // Cache simples para reduzir latência/requisições repetidas (UI + análise)
    private data class CacheEntry<T>(val ts: Long, val valor: T)
    private val quotesCacheLock = Any()
    @Volatile private var quotesCache: CacheEntry<Map<String, Quote>>? = null
    private val candlesCache = java.util.concurrent.ConcurrentHashMap<String, CacheEntry<Candles>>()
    private val calendarioCacheLock = Any()
    @Volatile private var calendarioCache: CacheEntry<List<CalendarioEvento>>? = null
    private val noticiasCacheLock = Any()
    @Volatile private var noticiasCache: CacheEntry<List<Noticia>>? = null

    private const val QUOTES_TTL_MS = 15_000L
    private const val CANDLES_TTL_MS = 60_000L
    private const val CALENDARIO_TTL_MS = 10 * 60_000L
    private const val NOTICIAS_TTL_MS = 5 * 60_000L

    // Regex do RSS pré-compilados (zero recompilação por notícia no parse).
    private val RE_RSS_ITEM = Regex("<item>(.*?)</item>", RegexOption.DOT_MATCHES_ALL)
    private val RE_RSS_TAGS = mapOf(
        "title" to Regex("<title>(?:<!\\[CDATA\\[)?(.*?)(?:\\]\\]>)?</title>", RegexOption.DOT_MATCHES_ALL),
        "link" to Regex("<link>(?:<!\\[CDATA\\[)?(.*?)(?:\\]\\]>)?</link>", RegexOption.DOT_MATCHES_ALL),
        "pubDate" to Regex("<pubDate>(?:<!\\[CDATA\\[)?(.*?)(?:\\]\\]>)?</pubDate>", RegexOption.DOT_MATCHES_ALL)
    )

    fun limparCacheMercado() {
        synchronized(quotesCacheLock) { quotesCache = null }
        candlesCache.clear()
        synchronized(calendarioCacheLock) { calendarioCache = null }
        synchronized(noticiasCacheLock) { noticiasCache = null }
    }

    private fun yahooChart(symbol: String, range: String, interval: String = "1d"): JSONObject? {
        val simbolo = java.net.URLEncoder.encode(symbol, "UTF-8")
        // Alterna entre os dois hosts do Yahoo: se um limitar o aparelho, o outro responde.
        for (host in listOf("query1", "query2")) {
            val url = "https://$host.finance.yahoo.com/v8/finance/chart/$simbolo?range=$range&interval=$interval"
            try {
                val json = client.newCall(
                    Request.Builder().url(url).get()
                        .header("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36")
                        .build()
                ).execute().use { res ->
                    if (!res.isSuccessful) null else com.seuprojeto.copilot.data.memory.SafeReadingGuard.parseJsonSeguro(res.body?.string())
                }
                if (json != null) return json
            } catch (_: Exception) { /* tenta o próximo host */ }
        }
        return null
    }

    /** Cotação real via Yahoo (preço atual vs. fechamento anterior). */
    private fun yahooQuote(symbol: String): Quote? {
        val json = yahooChart(symbol, "2d") ?: return null
        return try {
            val result = json.optJSONObject("chart")?.optJSONArray("result")?.optJSONObject(0) ?: return null
            val meta = result.optJSONObject("meta") ?: return null
            val preco = meta.optDouble("regularMarketPrice", Double.NaN)
            var anterior = meta.optDouble("chartPreviousClose", Double.NaN)
            if (anterior.isNaN() || anterior <= 0.0) {
                anterior = result.optJSONObject("indicators")?.optJSONArray("quote")?.optJSONObject(0)
                    ?.optJSONArray("close")?.let { arr ->
                        if (arr.length() >= 2) arr.optDouble(arr.length() - 2, Double.NaN) else Double.NaN
                    } ?: Double.NaN
            }
            if (preco.isNaN()) return null
            val varPct = if (!anterior.isNaN() && anterior > 0) (preco - anterior) / anterior * 100.0 else 0.0
            Quote(symbol, preco, varPct)
        } catch (_: Exception) { null }
    }

    /**
     * Bases públicas oficiais da Binance: a principal pode sofrer bloqueio regional
     * (geo-restrição/ISP); `api.binance.vision` é o espelho público de dados de
     * mercado da própria Binance e responde sem esse bloqueio.
     */
    private val BINANCE_BASES = listOf("https://data-api.binance.vision", "https://api.binance.com")

    /** Cotações cripto em tempo real via Binance (lastPrice + priceChangePercent). */
    private fun binanceQuotes(): Map<String, Quote> {
        val symbols = BINANCE.values.joinToString(",") { "\"$it\"" }
        for (base in BINANCE_BASES) {
            try {
                val url = "$base/api/v3/ticker/24hr?symbols=[$symbols]"
                val out = client.newCall(Request.Builder().url(url).get().build()).execute().use { res ->
                    if (!res.isSuccessful) return@use mutableMapOf<String, Quote>()
                    val arr = org.json.JSONArray(res.body?.string().orEmpty())
                    val m = mutableMapOf<String, Quote>()
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val sym = o.optString("symbol")
                        val display = BINANCE.entries.firstOrNull { it.value == sym }?.key ?: continue
                        m[display] = Quote(display, o.optDouble("lastPrice", 0.0), o.optDouble("priceChangePercent", 0.0))
                    }
                    m
                }
                if (out.isNotEmpty()) return out
            } catch (_: Exception) {
                // Falha de rede/DNS nesta base: tenta o espelho na próxima volta.
            }
        }
        return emptyMap()
    }

    private val pool = java.util.concurrent.Executors.newFixedThreadPool(10)

    /** Busca cotação real avulsa (Yahoo). Usado para ativos personalizados adicionados pelo usuário. */
    fun fetchQuoteCustom(display: String, yahooSymbol: String): Quote? =
        yahooQuote(yahooSymbol)?.copy(nome = display)

    /** Retorna instantaneamente o cache em memória ou snapshot offline (0ms, seguro na Main Thread). */
    fun obterQuotesCached(context: android.content.Context? = null): Map<String, Quote> {
        val cached = synchronized(quotesCacheLock) { quotesCache }
        if (cached != null && cached.valor.isNotEmpty()) return cached.valor
        return if (context != null) carregarQuotesCacheOffline(context) else emptyMap()
    }

    /** Busca TODAS as cotações reais (FX/commodities/índices via Yahoo; cripto via Binance), em paralelo. */
    fun fetchQuotes(force: Boolean = false, context: android.content.Context? = null): Map<String, Quote> {
        val agora = System.currentTimeMillis()
        if (!force) {
            val cached = synchronized(quotesCacheLock) { quotesCache }
            if (cached != null && agora - cached.ts < QUOTES_TTL_MS && cached.valor.isNotEmpty()) {
                return cached.valor
            }
        }
        if (context != null && !com.seuprojeto.copilot.automation.engine.OfflineResilienceAndLocalEngine.temInternetAtiva(context)) {
            return carregarQuotesCacheOffline(context)
        }
        // Binance disparada EM PARALELO com o Yahoo desde o início: as criptos não esperam
        // mais a varredura completa dos demais ativos para aparecer na lista.
        val futureBinance = pool.submit<Map<String, Quote>> { binanceQuotes() }
        val tarefas = mutableListOf<Pair<String, java.util.concurrent.Future<Quote?>>>()
        for ((grupo, assets) in UNIVERSO) {
            if (grupo == "CRIPTO") continue
            for ((display, yahooSymbol) in assets) {
                tarefas.add(display to pool.submit<Quote?> { yahooQuote(yahooSymbol)?.copy(nome = display) })
            }
        }
        val quotes = mutableMapOf<String, Quote>()
        runCatching { quotes.putAll(futureBinance.get(5, TimeUnit.SECONDS)) }
        for ((display, future) in tarefas) {
            try { future.get(12, TimeUnit.SECONDS)?.let { quotes[display] = it } } catch (_: Exception) {}
        }
        // Cripto em paralelo via Yahoo (símbolos reais do universo) apenas para os pares
        // que a Binance não entregou: a lista de criptos nunca fica vazia por bloqueio de uma fonte.
        val cripto = UNIVERSO["CRIPTO"].orEmpty()
        val faltantes = cripto.filter { it.first !in quotes }
        if (faltantes.isNotEmpty()) {
            val futurosCripto = faltantes.map { (display, yahooSymbol) ->
                display to pool.submit<Quote?> { yahooQuote(yahooSymbol)?.copy(nome = display) }
            }
            for ((display, future) in futurosCripto) {
                try { future.get(12, TimeUnit.SECONDS)?.let { quotes[display] = it } } catch (_: Exception) {}
            }
        }
        if (quotes.isNotEmpty()) {
            synchronized(quotesCacheLock) { quotesCache = CacheEntry(agora, quotes) }
            if (context != null) salvarQuotesCacheOffline(context, quotes)
        } else if (context != null) {
            val offline = carregarQuotesCacheOffline(context)
            if (offline.isNotEmpty()) return offline
        }
        return quotes
    }

    private fun salvarQuotesCacheOffline(context: android.content.Context, quotes: Map<String, Quote>) {
        try {
            val arr = org.json.JSONArray()
            quotes.values.forEach { q ->
                arr.put(org.json.JSONObject().put("nome", q.nome).put("preco", q.preco).put("variacaoPct", q.variacaoPct))
            }
            com.seuprojeto.copilot.automation.engine.OfflineResilienceAndLocalEngine.salvarCacheLocal(context, "market_quotes_snapshot", arr.toString())
        } catch (_: Exception) {}
    }

    private fun carregarQuotesCacheOffline(context: android.content.Context): Map<String, Quote> {
        return try {
            val raw = com.seuprojeto.copilot.automation.engine.OfflineResilienceAndLocalEngine.lerCacheLocal(context, "market_quotes_snapshot") ?: return emptyMap()
            val arr = org.json.JSONArray(raw)
            val out = mutableMapOf<String, Quote>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val nome = o.optString("nome", "")
                if (nome.isBlank()) continue
                out[nome] = Quote(nome, o.optDouble("preco", 0.0), o.optDouble("variacaoPct", 0.0))
            }
            if (out.isNotEmpty()) synchronized(quotesCacheLock) { quotesCache = CacheEntry(System.currentTimeMillis(), out) }
            out
        } catch (_: Exception) { emptyMap() }
    }

    // ================= TIMEFRAMES OPERACIONAIS =================
    /**
     * Um timeframe do gráfico. Yahoo não possui 4h: nesse caso baixamos 1h e
     * agregamos 4 velas (fator 4), mantendo OHLCV correto.
     */
    data class Timeframe(
        val id: String,
        val rotulo: String,
        val yahooInterval: String,
        val yahooRange: String,
        val binanceInterval: String,
        val fatorAgregacao: Int = 1
    )

    val TIMEFRAMES: List<Timeframe> = listOf(
        Timeframe("1m", "1m", "1m", "5d", "1m"),
        Timeframe("3m", "3m", "1m", "7d", "1m", 3),    // 3x1m = 3m (estilo live 1H: 1m/3m)
        Timeframe("5m", "5m", "5m", "1mo", "5m"),
        Timeframe("10m", "10m", "5m", "1mo", "5m", 2),    // 2x5m = 10m
        Timeframe("15m", "15m", "15m", "60d", "15m"),
        Timeframe("30m", "30m", "30m", "60d", "30m"),
        Timeframe("1h", "1H", "60m", "2y", "1h"),
        Timeframe("2h", "2H", "60m", "2y", "2h", 2),     // 2x1H = 2H
        Timeframe("4h", "4H", "60m", "2y", "4h", 4),
        Timeframe("12h", "12H", "60m", "2y", "12h", 12),  // 12x1H = 12H
        Timeframe("1d", "1D", "1d", "10y", "1d"),
        Timeframe("1w", "1Sem", "1wk", "max", "1w"),
        Timeframe("1mo", "1Mês", "1mo", "max", "1M")        // Mensal
    )

    fun timeframe(id: String): Timeframe {
        val raw = id.trim()
        val low = raw.lowercase()
        val norm = when {
            low == "1mo" || raw == "1M" || low == "1mês" || low == "1mes" || low == "mensal" || low == "monthly" -> "1mo"
            low == "1s" || low == "1sem" || low == "1w" || low == "semanal" -> "1w"
            low == "12h" -> "12h"
            low == "4h" -> "4h"
            low == "2h" -> "2h"
            low == "1h" || low == "60m" -> "1h"
            low == "30m" -> "30m"
            low == "15m" -> "15m"
            low == "10m" -> "10m"
            low == "5m" -> "5m"
            low == "1m" -> "1m"
            low == "1d" || low == "diario" || low == "daily" -> "1d"
            else -> low
        }
        return TIMEFRAMES.firstOrNull { it.id == norm } ?: TIMEFRAMES.first { it.id == "1d" }
    }

    fun timeframeIdCanonico(id: String): String = timeframe(id).id

    data class Candles(
        val open: List<Double>,
        val high: List<Double>,
        val low: List<Double>,
        val close: List<Double>,
        val volume: List<Double> = emptyList(), // opcional (Yahoo pode não retornar)
        val times: List<Long> = emptyList(),    // epoch ms de cada vela (eixo de tempo real)
        val fonte: String = "",                 // Yahoo / Binance / Frankfurter
        val timeframe: String = "1d"            // id do timeframe usado
    ) {
        val valido: Boolean get() = close.size >= 2
    }

    private val vazioCandles = Candles(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), "", "")

    /** Converte "2024-05-10" ou "2024-05-10 00:00:00" em epoch ms (UTC). */
    private fun parseDataMs(texto: String): Long? = try {
        val somenteData = texto.trim().substringBefore(' ').substringBefore('T')
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }
        fmt.parse(somenteData)?.time
    } catch (_: Exception) { null }

    /**
     * Velas REAIS (OHLC + volume + datas) em qualquer timeframe, com 3 fontes:
     * 1) Yahoo Finance  2) Binance klines (cripto)  3) Frankfurter/BCE (FX diário)
     * Assim a IA e o gráfico continuam operacionais mesmo se uma fonte bloquear o aparelho.
     */
    fun fetchCandles(displaySymbol: String, timeframeId: String = "1d", force: Boolean = false, yahooSymbolOverride: String? = null, context: android.content.Context? = null): Candles {
        val tf = timeframe(timeframeId)
        val key = "$displaySymbol|${tf.id}|${yahooSymbolOverride.orEmpty()}"
        val agora = System.currentTimeMillis()
        if (!force) {
            val cached = candlesCache[key]
            if (cached != null && agora - cached.ts < candlesTtl(tf) && cached.valor.close.isNotEmpty()) {
                return ordenarResultadoCandles(cached.valor)
            }
        }
        if (context != null && !com.seuprojeto.copilot.automation.engine.OfflineResilienceAndLocalEngine.temInternetAtiva(context)) {
            val off = carregarCandlesCacheOffline(context, key)
            if (off.valido) return ordenarResultadoCandles(off)
        }
        val ehCripto = displaySymbol in BINANCE && yahooSymbolOverride.isNullOrBlank()
        val primaria = if (ehCripto) {
            binanceCandles(displaySymbol, tf)
        } else {
            yahooCandles(displaySymbol, tf, yahooSymbolOverride)
        }
        val resultado = when {
            primaria.valido -> primaria
            ehCripto -> yahooCandles(displaySymbol, tf, yahooSymbolOverride).takeIf { it.valido } ?: primaria
            else -> fallbackCandles(displaySymbol, tf).takeIf { it.valido } ?: primaria
        }
        if (resultado.close.isNotEmpty()) {
            candlesCache[key] = CacheEntry(agora, resultado)
            if (context != null) salvarCandlesCacheOffline(context, key, resultado)
        } else if (context != null) {
            val off = carregarCandlesCacheOffline(context, key)
            if (off.valido) return ordenarResultadoCandles(off)
        }
        return if (resultado.close.isEmpty()) vazioCandles else ordenarResultadoCandles(resultado)
    }

    private fun salvarCandlesCacheOffline(context: android.content.Context, key: String, c: Candles) {
        try {
            val o = org.json.JSONObject()
                .put("open", org.json.JSONArray(c.open))
                .put("high", org.json.JSONArray(c.high))
                .put("low", org.json.JSONArray(c.low))
                .put("close", org.json.JSONArray(c.close))
                .put("volume", org.json.JSONArray(c.volume))
                .put("times", org.json.JSONArray(c.times))
                .put("fonte", c.fonte)
                .put("timeframe", c.timeframe)
            val safeKey = "market_candles_" + key.replace("|", "_").replace(Regex("[^A-Za-z0-9_]"), "")
            com.seuprojeto.copilot.automation.engine.OfflineResilienceAndLocalEngine.salvarCacheLocal(context, safeKey, o.toString())
        } catch (_: Exception) {}
    }

    private fun carregarCandlesCacheOffline(context: android.content.Context, key: String): Candles {
        return try {
            val safeKey = "market_candles_" + key.replace("|", "_").replace(Regex("[^A-Za-z0-9_]"), "")
            val raw = com.seuprojeto.copilot.automation.engine.OfflineResilienceAndLocalEngine.lerCacheLocal(context, safeKey) ?: return vazioCandles
            val o = org.json.JSONObject(raw)
            fun arrD(name: String): List<Double> { val a = o.optJSONArray(name) ?: return emptyList(); return List(a.length()) { i -> a.optDouble(i, 0.0) } }
            fun arrL(name: String): List<Long> { val a = o.optJSONArray(name) ?: return emptyList(); return List(a.length()) { i -> a.optLong(i, 0L) } }
            Candles(arrD("open"), arrD("high"), arrD("low"), arrD("close"), arrD("volume"), arrL("times"), o.optString("fonte", "cache"), o.optString("timeframe", ""))
        } catch (_: Exception) { vazioCandles }
    }

    /** Reaplica a invariante cronológica em retornos de cache/fallback sem descartar séries sem timestamps. */
    private fun ordenarResultadoCandles(candles: Candles): Candles {
        val n = minOf(candles.open.size, candles.high.size, candles.low.size, candles.close.size)
        if (n == 0 || candles.times.size < n) return candles
        return normalizarCandlesCronologicos(
            timeframe = candles.timeframe.ifBlank { "1d" },
            opens = candles.open,
            highs = candles.high,
            lows = candles.low,
            closes = candles.close,
            volumes = candles.volume,
            times = candles.times,
            fonte = candles.fonte
        )
    }

    /** Intraday expira rápido (60s); diário/semanal pode ficar 10 minutos em cache. */
    private fun candlesTtl(tf: Timeframe): Long = when (tf.id) {
        "1m" -> 15_000L
        "5m", "10m", "15m", "30m" -> 30_000L
        "1h", "2h", "4h", "12h" -> 90_000L
        "1d" -> 5 * 60_000L
        "1w", "1mo" -> 15 * 60_000L
        else -> CANDLES_TTL_MS
    }

    /**
     * Normaliza qualquer série para ordem cronológica crescente em epoch ms
     * (times[0] = mais antigo -> times.last() = mais recente), deduplicando por timestamp.
     * Aceita timestamps em segundos (converte) ou ms. Linhas com close inválido saem;
     * open/high/low inválidos viram o próprio close. Pré-requisito de [agregar].
     */
    private fun normalizarCandlesCronologicos(
        timeframe: String,
        opens: List<Double>,
        highs: List<Double>,
        lows: List<Double>,
        closes: List<Double>,
        volumes: List<Double>,
        times: List<Long>,
        fonte: String
    ): Candles {
        val n = minOf(opens.size, highs.size, lows.size, closes.size, times.size)
        if (n == 0) return vazioCandles

        data class Barra(val t: Long, val o: Double, val h: Double, val l: Double, val c: Double, val v: Double)

        val ordenadas = ArrayList<Barra>(n)
        for (i in 0 until n) {
            val rawT = times[i]
            val tMs = if (rawT in 1..9_999_999_999L) rawT * 1000L else rawT
            val c = closes[i]
            if (tMs <= 0L || !c.isFinite() || c <= 0.0) continue
            ordenadas.add(
                Barra(
                    t = tMs,
                    o = opens[i].takeIf { it.isFinite() && it > 0.0 } ?: c,
                    h = highs[i].takeIf { it.isFinite() && it > 0.0 } ?: c,
                    l = lows[i].takeIf { it.isFinite() && it > 0.0 } ?: c,
                    c = c,
                    v = volumes.getOrElse(i) { 0.0 }.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
                )
            )
        }

        val unicas = ordenadas
            .sortedBy { it.t }
            .distinctBy { it.t }

        if (unicas.isEmpty()) return vazioCandles

        return Candles(
            open = unicas.map { it.o },
            high = unicas.map { it.h },
            low = unicas.map { it.l },
            close = unicas.map { it.c },
            volume = unicas.map { it.v },
            times = unicas.map { it.t },
            fonte = fonte,
            timeframe = timeframe
        )
    }

    /** Agrupa N velas em uma (open da 1ª, close da última, máxima/mínima, volume somado). */
    private fun agregar(base: Candles, fator: Int, timeframeId: String): Candles {
        if (fator <= 1 || base.close.isEmpty()) return base
        val o = mutableListOf<Double>(); val h = mutableListOf<Double>()
        val l = mutableListOf<Double>(); val c = mutableListOf<Double>()
        val v = mutableListOf<Double>(); val t = mutableListOf<Long>()
        var i = 0
        while (i < base.close.size) {
            val fim = minOf(i + fator, base.close.size)
            if (fim - i < 2 && c.isNotEmpty()) break // sobra incompleta não vira vela
            o += base.open[i]
            c += base.close[fim - 1]
            h += base.high.subList(i, fim).max()
            l += base.low.subList(i, fim).min()
            v += base.volume.subList(i, fim).sum()
            t += base.times.getOrElse(fim - 1) { 0L }
            i = fim
        }
        return Candles(o, h, l, c, v, t, base.fonte, timeframeId)
    }

    private fun yahooCandles(displaySymbol: String, tf: Timeframe, yahooSymbolOverride: String? = null): Candles {
        val yahooSymbol = yahooSymbolOverride?.takeIf { it.isNotBlank() }
            ?: UNIVERSO.values.flatten().firstOrNull { it.first == displaySymbol }?.second
            ?: return vazioCandles
        val json = yahooChart(yahooSymbol, tf.yahooRange, tf.yahooInterval) ?: return vazioCandles
        val direto = try {

            val result = json.optJSONObject("chart")?.optJSONArray("result")?.optJSONObject(0) ?: return vazioCandles
            val quote = result.optJSONObject("indicators")?.optJSONArray("quote")?.optJSONObject(0) ?: return vazioCandles
            fun arr(key: String) = quote.optJSONArray(key)

            val aOpen = arr("open"); val aHigh = arr("high")
            val aLow = arr("low");   val aClose = arr("close")
            val aVol = arr("volume")
            val aTime = result.optJSONArray("timestamp")
            if (aOpen == null || aHigh == null || aLow == null || aClose == null) return vazioCandles

            val n = minOf(aOpen.length(), aHigh.length(), aLow.length(), aClose.length())
            val opens = mutableListOf<Double>(); val highs = mutableListOf<Double>()
            val lows = mutableListOf<Double>();  val closes = mutableListOf<Double>()
            val volumes = mutableListOf<Double>(); val times = mutableListOf<Long>()
            for (i in 0 until n) {
                val o = aOpen.optDouble(i, Double.NaN)
                val h = aHigh.optDouble(i, Double.NaN)
                val l = aLow.optDouble(i, Double.NaN)
                val c = aClose.optDouble(i, Double.NaN)
                // Só mantém a vela se OHLC completo — índices sempre alinhados entre si
                if (o.isNaN() || h.isNaN() || l.isNaN() || c.isNaN()) continue
                opens += o; highs += h; lows += l; closes += c
                volumes += aVol?.optDouble(i, 0.0)?.takeIf { !it.isNaN() && it > 0 } ?: 0.0
                times += (aTime?.optLong(i, 0L) ?: 0L) * 1000L
            }
            Candles(opens, highs, lows, closes, volumes, times, "Yahoo Finance", tf.id)
        } catch (_: Exception) { vazioCandles }
        if (!direto.valido) return direto
        val ordenado = normalizarCandlesCronologicos(
            tf.id, direto.open, direto.high, direto.low, direto.close, direto.volume, direto.times, direto.fonte
        )
        if (!ordenado.valido) return ordenado
        return agregar(ordenado, tf.fatorAgregacao, tf.id)
    }

    /** Cripto: klines reais da Binance (OHLCV) em qualquer timeframe, com failover para o espelho oficial. */
    private fun binanceCandles(displaySymbol: String, tf: Timeframe): Candles {
        val pair = BINANCE[displaySymbol] ?: return vazioCandles
        val limite = 1000
        fun tentar(base: String): Candles? {
            return try {
                val url = "$base/api/v3/klines?symbol=$pair&interval=${tf.binanceInterval}&limit=$limite"
                client.newCall(Request.Builder().url(url).get().build()).execute().use { res ->
                    if (!res.isSuccessful) return@use null
                    val arr = org.json.JSONArray(res.body?.string().orEmpty())
                    val o = mutableListOf<Double>(); val h = mutableListOf<Double>()
                    val l = mutableListOf<Double>(); val c = mutableListOf<Double>()
                    val v = mutableListOf<Double>(); val t = mutableListOf<Long>()
                    for (i in 0 until arr.length()) {
                        val k = arr.optJSONArray(i) ?: continue
                        if (k.length() < 6) continue
                        o += k.optDouble(1, Double.NaN); h += k.optDouble(2, Double.NaN)
                        l += k.optDouble(3, Double.NaN); c += k.optDouble(4, Double.NaN)
                        v += k.optDouble(5, 0.0); t += k.optLong(0, 0L)
                    }
                    val limpo = normalizarCandlesCronologicos(tf.id, o, h, l, c, v, t, "Binance")
                    if (!limpo.valido) return@use null
                    if (tf.fatorAgregacao > 1) agregar(limpo, tf.fatorAgregacao, tf.id) else limpo
                }
            } catch (_: Exception) { null }
        }
        for (base in BINANCE_BASES) {
            val r = tentar(base)
            if (r != null && r.valido) return r
        }
        return vazioCandles
    }

    /**
     * Busca candles históricos ANTERIORES a [antesDeEpochMs] (epoch ms, mesmo instante de
     * `Candles.times`) para o carregamento infinito ao arrastar o gráfico para a esquerda.
     * Binance: lote de até 1.000 via `endTime`. Yahoo: janela via `period1`/`period2`.
     * Retorna null quando não há lote anterior (início da série) ou falha de rede.
     */
    fun fetchCandlesAnteriores(
        simbolo: String,
        timeframeId: String,
        antesDeEpochMs: Long,
        yahooSymbolOverride: String? = null
    ): Candles? {
        if (antesDeEpochMs <= 0L) return null
        val tf = timeframe(timeframeId)
        val simUp = simbolo.trim().uppercase(java.util.Locale.US)

        // 1. Cripto via Binance (klines com endTime; até 1.000/lote, com failover de base).
        val parBinance = BINANCE[simUp]
            ?: simUp.removeSuffix("USD").takeIf { it.length >= 2 && simUp.endsWith("USD") }?.plus("USDT")
        if (parBinance != null) {
            for (base in BINANCE_BASES) {
                val lote = try {
                    val url = "$base/api/v3/klines?symbol=$parBinance&interval=${tf.binanceInterval}&limit=1000&endTime=${antesDeEpochMs - 1L}"
                    client.newCall(Request.Builder().url(url).get().build()).execute().use { res ->
                        if (!res.isSuccessful) null else {
                            val arr = org.json.JSONArray(res.body?.string().orEmpty())
                            val o = mutableListOf<Double>(); val h = mutableListOf<Double>()
                            val l = mutableListOf<Double>(); val c = mutableListOf<Double>()
                            val v = mutableListOf<Double>(); val t = mutableListOf<Long>()
                            for (i in 0 until arr.length()) {
                                val k = arr.optJSONArray(i) ?: continue
                                if (k.length() < 6) continue
                                val ts = k.optLong(0, 0L)
                                if (ts <= 0L || ts >= antesDeEpochMs) continue
                                val oo = k.optDouble(1, Double.NaN); val hh = k.optDouble(2, Double.NaN)
                                val ll = k.optDouble(3, Double.NaN); val cc = k.optDouble(4, Double.NaN)
                                if (oo.isNaN() || hh.isNaN() || ll.isNaN() || cc.isNaN()) continue
                                o += oo; h += hh; l += ll; c += cc
                                v += k.optDouble(5, 0.0); t += ts
                            }
                            val limpo = normalizarCandlesCronologicos(tf.id, o, h, l, c, v, t, "Binance Histórico")
                            if (limpo.valido) {
                                if (tf.fatorAgregacao > 1) agregar(limpo, tf.fatorAgregacao, tf.id) else limpo
                            } else null
                        }
                    }
                } catch (_: Exception) { null }
                if (lote != null && lote.valido) return ordenarResultadoCandles(lote)
            }
        }

        // 2. Forex / Índices / Commodities via Yahoo Finance com period1/period2.
        val yahooSymbol = yahooSymbolOverride?.takeIf { it.isNotBlank() }
            ?: UNIVERSO.values.flatten().firstOrNull { it.first == simUp }?.second
            ?: return null
        val janelaSegundos = when (tf.id) {
            "1m" -> 6L * 86400L
            "5m" -> 45L * 86400L
            "15m", "30m" -> 55L * 86400L
            "1h", "2h", "4h", "12h" -> 650L * 86400L
            "1d" -> 3650L * 86400L
            else -> 7300L * 86400L
        }
        val period2 = antesDeEpochMs / 1000L - 1L
        val period1 = (period2 - janelaSegundos).coerceAtLeast(946684800L) // >= 2000-01-01 UTC
        val simboloEnc = java.net.URLEncoder.encode(yahooSymbol, "UTF-8")
        for (host in listOf("query1", "query2")) {
            val lote = try {
                val url = "https://$host.finance.yahoo.com/v8/finance/chart/$simboloEnc?interval=${tf.yahooInterval}&period1=$period1&period2=$period2"
                client.newCall(
                    Request.Builder().url(url).get()
                        .header("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36")
                        .build()
                ).execute().use { res ->
                    if (!res.isSuccessful) null else {
                        val json = com.seuprojeto.copilot.data.memory.SafeReadingGuard.parseJsonSeguro(res.body?.string()) ?: return@use null
                        val result = json.optJSONObject("chart")?.optJSONArray("result")?.optJSONObject(0) ?: return@use null
                        val quote = result.optJSONObject("indicators")?.optJSONArray("quote")?.optJSONObject(0) ?: return@use null
                        val aOpen = quote.optJSONArray("open"); val aHigh = quote.optJSONArray("high")
                        val aLow = quote.optJSONArray("low"); val aClose = quote.optJSONArray("close")
                        val aVol = quote.optJSONArray("volume")
                        val aTime = result.optJSONArray("timestamp")
                        if (aOpen == null || aHigh == null || aLow == null || aClose == null || aTime == null) return@use null
                        val o = mutableListOf<Double>(); val h = mutableListOf<Double>()
                        val l = mutableListOf<Double>(); val c = mutableListOf<Double>()
                        val v = mutableListOf<Double>(); val t = mutableListOf<Long>()
                        val n = minOf(aOpen.length(), aHigh.length(), aLow.length(), aClose.length(), aTime.length())
                        for (i in 0 until n) {
                            val tsMs = aTime.optLong(i, 0L) * 1000L
                            if (tsMs <= 0L || tsMs >= antesDeEpochMs) continue
                            val oo = aOpen.optDouble(i, Double.NaN); val hh = aHigh.optDouble(i, Double.NaN)
                            val ll = aLow.optDouble(i, Double.NaN); val cc = aClose.optDouble(i, Double.NaN)
                            if (oo.isNaN() || hh.isNaN() || ll.isNaN() || cc.isNaN()) continue
                            o += oo; h += hh; l += ll; c += cc
                            v += aVol?.optDouble(i, 0.0)?.takeIf { !it.isNaN() && it > 0 } ?: 0.0
                            t += tsMs
                        }
                        val limpo = normalizarCandlesCronologicos(tf.id, o, h, l, c, v, t, "Yahoo Histórico")
                        if (limpo.valido) {
                            if (tf.fatorAgregacao > 1) agregar(limpo, tf.fatorAgregacao, tf.id) else limpo
                        } else null
                    }
                }
            } catch (_: Exception) { null }
            if (lote != null && lote.valido) return ordenarResultadoCandles(lote)
        }
        return null
    }

    /**
     * FX: fechamentos diários reais do BCE via Frankfurter (sem chave).
     * Como a fonte entrega apenas o fechamento, o OHLC é derivado do fechamento
     * anterior (abertura = fechamento anterior, máx/mín = abertura/fechamento).
     */
    private fun frankfurterCandles(displaySymbol: String, tf: Timeframe): Candles {
        val par = FRANKFURTER[displaySymbol] ?: return vazioCandles
        val (de, para) = par
        return try {
            val fim = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
            val inicio = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
                .format(java.util.Date(System.currentTimeMillis() - 150L * 24 * 60 * 60 * 1000))
            val url = "https://api.frankfurter.app/$inicio..$fim?from=$de&to=$para"
            client.newCall(Request.Builder().url(url).get().build()).execute().use { res ->
                if (!res.isSuccessful) return vazioCandles
                val json = com.seuprojeto.copilot.data.memory.SafeReadingGuard.parseJsonSeguro(res.body?.string()) ?: return vazioCandles
                val rates = json.optJSONObject("rates") ?: return vazioCandles
                val datas = ArrayList<String>()
                val chaves = rates.keys()
                while (chaves.hasNext()) datas.add(chaves.next())
                datas.sort()
                if (datas.size < 2) return vazioCandles
                val o = mutableListOf<Double>(); val h = mutableListOf<Double>()
                val l = mutableListOf<Double>(); val c = mutableListOf<Double>()
                val v = mutableListOf<Double>(); val t = mutableListOf<Long>()
                var anterior: Double? = null
                for (data in datas) {
                    val fech = rates.optJSONObject(data)?.optDouble(para, Double.NaN) ?: Double.NaN
                    if (fech.isNaN() || fech <= 0.0) continue
                    val abertura = anterior ?: fech
                    o += abertura; c += fech
                    h += maxOf(abertura, fech); l += minOf(abertura, fech)
                    v += 0.0
                    t += parseDataMs(data) ?: 0L
                    anterior = fech
                }
                Candles(o, h, l, c, v, t, "Frankfurter (BCE)", tf.id)
            }
        } catch (_: Exception) { vazioCandles }
    }

    private fun fallbackCandles(displaySymbol: String, tf: Timeframe): Candles {
        val binance = binanceCandles(displaySymbol, tf)
        if (binance.valido) return binance
        // Frankfurter só entrega diário: usa apenas como último recurso (marcado como diário)
        return frankfurterCandles(displaySymbol, tf)
    }

    // ============ CALENDÁRIO ECONÔMICO (dados reais e detalhados) ============
    /**
     * Evento econômico com tudo o que um operador usa:
     * resultado (actual), previsão, anterior, unidade, período, importância e horário exato.
     */
    data class CalendarioEvento(
        val titulo: String,
        val moeda: String,        // USD, EUR, BRL...
        val pais: String,         // nome legível em português
        val dataHoraMs: Long,     // epoch ms do evento
        val impacto: String,      // ALTO / MEDIO / BAIXO
        val previsao: String,
        val anterior: String,
        val atual: String,
        val unidade: String,
        val periodo: String,
        val fonte: String
    )

    private fun isoUtc(ms: Long): String {
        val f = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US)
        f.timeZone = java.util.TimeZone.getTimeZone("UTC")
        return f.format(java.util.Date(ms))
    }

    private fun parseIsoMs(texto: String): Long? = try {
        val f = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", java.util.Locale.US)
        f.parse(texto.trim())?.time
    } catch (_: Exception) {
        try {
            val f2 = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", java.util.Locale.US)
            f2.parse(texto.trim())?.time
        } catch (_: Exception) { null }
    }

    /** Nome do país/região em português a partir da moeda do evento. */
    private fun paisDaMoeda(moeda: String): String = when (moeda.uppercase()) {
        "USD" -> "Estados Unidos"; "EUR" -> "Zona do Euro"; "GBP" -> "Reino Unido"
        "JPY" -> "Japão"; "CAD" -> "Canadá"; "AUD" -> "Austrália"; "NZD" -> "Nova Zelândia"
        "CHF" -> "Suíça"; "CNY" -> "China"; "BRL" -> "Brasil"; "MXN" -> "México"
        "ARS" -> "Argentina"; "INR" -> "Índia"; "KRW" -> "Coreia do Sul"; "TRY" -> "Turquia"
        "RUB" -> "Rússia"; "ZAR" -> "África do Sul"; "SEK" -> "Suécia"; "NOK" -> "Noruega"
        "DKK" -> "Dinamarca"; "PLN" -> "Polônia"; "HKD" -> "Hong Kong"; "SGD" -> "Singapura"
        else -> moeda.uppercase()
    }

    /** Formata número econômico respeitando a unidade informada pela fonte. */
    private fun fmtEcon(v: Double?, unidade: String): String {
        if (v == null || v.isNaN()) return ""
        val base = when {
            kotlin.math.abs(v) >= 1000 -> "%,.0f".format(v)
            kotlin.math.abs(v) >= 100 -> "%,.1f".format(v)
            else -> "%,.2f".format(v)
        }
        return base + unidade
    }

    private val CALENDARIO_PAISES = "US,BR,EU,GB,JP,CA,AU,CN,DE,FR,IT,CH,NZ,MX,AR,ZA,IN,KR,TR"

    /** Calendário econômico global (traz RESULTADO, previsão, anterior, unidade). */
    private fun calendarioTradingView(): List<CalendarioEvento> {
        val agora = System.currentTimeMillis()
        val de = isoUtc(agora - 2L * 24 * 60 * 60 * 1000)
        val ate = isoUtc(agora + 8L * 24 * 60 * 60 * 1000)
        val url = "https://economic-calendar.tradingview.com/events" +
            "?from=$de&to=$ate&countries=$CALENDARIO_PAISES"
        return try {
            val req = Request.Builder().url(url).get()
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36")
                .header("Origin", "https://www.tradingview.com")
                .header("Referer", "https://www.tradingview.com/")
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return emptyList()
                val json = com.seuprojeto.copilot.data.memory.SafeReadingGuard.parseJsonSeguro(res.body?.string()) ?: return emptyList()
                val arr = json.optJSONArray("result") ?: return emptyList()
                val out = mutableListOf<CalendarioEvento>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val titulo = o.optString("title").trim()
                    if (titulo.isEmpty()) continue
                    val moeda = o.optString("currency").uppercase()
                    val quando = parseIsoMs(o.optString("date")) ?: continue
                    val imp = o.optInt("importance", 0)
                    val impacto = when {
                        imp >= 1 -> "ALTO"
                        imp == 0 -> "MEDIO"
                        else -> "BAIXO"
                    }
                    fun num(campo: String): Double? =
                        if (o.isNull(campo)) null else o.optDouble(campo, Double.NaN).takeIf { !it.isNaN() }
                    val unidade = o.optString("unit")
                    out += CalendarioEvento(
                        titulo = titulo,
                        moeda = moeda,
                        pais = paisDaMoeda(moeda),
                        dataHoraMs = quando,
                        impacto = impacto,
                        previsao = fmtEcon(num("forecast"), unidade),
                        anterior = fmtEcon(num("previous"), unidade),
                        atual = fmtEcon(num("actual"), unidade),
                        unidade = unidade,
                        periodo = o.optString("period"),
                        fonte = "Calendário Econômico Global"
                    )
                }
                out.sortedBy { it.dataHoraMs }
            }
        } catch (_: Exception) { emptyList() }
    }

    /** Reserva: feed ForexFactory (sem resultado) caso a fonte primária bloqueie. */
    private fun calendarioForexFactory(): List<CalendarioEvento> {
        return try {
            val req = Request.Builder().url("https://nfs.faireconomy.media/ff_calendar_thisweek.json")
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 13)").get().build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return emptyList()
                val arr = org.json.JSONArray(res.body?.string().orEmpty())
                val out = mutableListOf<CalendarioEvento>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val titulo = o.optString("title").trim()
                    if (titulo.isEmpty()) continue
                    val moeda = o.optString("country").uppercase()
                    val quando = parseIsoMs(o.optString("date")) ?: continue
                    val impacto = when (o.optString("impact")) {
                        "High" -> "ALTO"; "Medium" -> "MEDIO"; else -> "BAIXO"
                    }
                    out += CalendarioEvento(
                        titulo = titulo, moeda = moeda, pais = paisDaMoeda(moeda),
                        dataHoraMs = quando, impacto = impacto,
                        previsao = o.optString("forecast"), anterior = o.optString("previous"),
                        atual = "", unidade = "", periodo = "", fonte = "ForexFactory"
                    )
                }
                out.sortedBy { it.dataHoraMs }
            }
        } catch (_: Exception) { emptyList() }
    }

    /** Calendário real (resultados + agenda) dos próximos dias. */
    fun fetchCalendario(force: Boolean = false): List<CalendarioEvento> {
        val agora = System.currentTimeMillis()
        if (!force) {
            val cached = synchronized(calendarioCacheLock) { calendarioCache }
            if (cached != null && agora - cached.ts < CALENDARIO_TTL_MS && cached.valor.isNotEmpty()) return cached.valor
        }
        val tv = calendarioTradingView()
        val out = if (tv.isNotEmpty()) tv else calendarioForexFactory()
        if (out.isNotEmpty()) synchronized(calendarioCacheLock) { calendarioCache = CacheEntry(agora, out) }
        return out
    }

    // ============ NOTÍCIAS DO MERCADO (Google News RSS - real) ============
    data class Noticia(val titulo: String, val fonte: String, val link: String, val publicado: String)

    /** Notícias reais de mercado financeiro (Google News RSS em português). */
    fun fetchNoticias(force: Boolean = false): List<Noticia> {
        val agora = System.currentTimeMillis()
        if (!force) {
            val cached = synchronized(noticiasCacheLock) { noticiasCache }
            if (cached != null && agora - cached.ts < NOTICIAS_TTL_MS && cached.valor.isNotEmpty()) return cached.valor
        }
        val out = try {
            val q = java.net.URLEncoder.encode("mercado financeiro OR ouro OR bitcoin OR S&P 500 OR dólar", "UTF-8")
            val req = Request.Builder().url("https://news.google.com/rss/search?q=$q&hl=pt-BR&gl=BR&ceid=BR:pt-419")
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 13)").get().build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return emptyList()
                val xml = res.body?.string().orEmpty()
                val itens = mutableListOf<Noticia>()
                for (m in RE_RSS_ITEM.findAll(xml)) {
                    fun tag(nome: String): String {
                        val r = RE_RSS_TAGS[nome] ?: Regex("<$nome>(?:<!\\[CDATA\\[)?(.*?)(?:\\]\\]>)?</$nome>", RegexOption.DOT_MATCHES_ALL)
                        return r.find(m.value)?.groupValues?.get(1)?.trim()
                            ?.replace("&amp;", "&")?.replace("&lt;", "<")?.replace("&gt;", ">")
                            ?.replace("&quot;", "\"")?.replace("&#39;", "'") ?: ""
                    }
                    val titulo = tag("title")
                    // Google News: título vem como "manchete - Fonte"
                    val fonte = titulo.substringAfterLast(" - ", "").trim()
                    val manchete = if (fonte.isNotEmpty()) titulo.substringBeforeLast(" - ").trim() else titulo
                    itens.add(Noticia(manchete, fonte, tag("link"), tag("pubDate")))
                }
                itens
            }
        } catch (_: Exception) { emptyList() }
        if (out.isNotEmpty()) synchronized(noticiasCacheLock) { noticiasCache = CacheEntry(agora, out) }
        return out
    }
}
