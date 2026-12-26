package com.seuprojeto.copilot.ui.design

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.seuprojeto.copilot.MiniChartView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.lang.ref.WeakReference
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.*
import java.util.TimeZone

object Mt5ProfitMarketSuiteBuilder {

    private const val PREFS_MERCADO = "copilot_prefs"
    private const val KEY_ATIVO_FOCADO = "mercado_ativo_selecionado"

    private var timeframeAtual = "15m"

    private fun tfIdCanonico(tf: String): String {
        val raw = tf.trim()
        val low = raw.lowercase()
        return when {
            low == "1mo" || raw == "1M" || low == "1mês" || low == "1mes" || low == "mensal" -> "1mo"
            low == "1s" || low == "1sem" || low == "1w" -> "1w"
            low == "12h" -> "12h"
            low == "4h" -> "4h"
            low == "2h" -> "2h"
            low == "1h" || low == "60m" -> "1h"
            low == "30m" -> "30m"
            low == "15m" -> "15m"
            low == "10m" -> "10m"
            low == "5m" -> "5m"
            low == "1m" -> "1m"
            low == "1d" -> "1d"
            else -> low
        }
    }
    private fun tfLabel(tfId: String): String = when (tfIdCanonico(tfId)) {
        "1m" -> "1m"; "5m" -> "5m"; "10m" -> "10m"; "15m" -> "15m"; "30m" -> "30m"
        "1h" -> "1H"; "2h" -> "2H"; "4h" -> "4H"; "12h" -> "12H"
        "1d" -> "1D"; "1w" -> "1Sem"; "1mo" -> "1Mês"
        else -> tfId
    }
    private var formatoAtual = "Candles"
    private var categoriaAtiva = "Todos"
    private var termoBusca = ""

    private val moedasFiltro = mutableSetOf("USD", "EUR", "GBP", "JPY", "BRL")
    private var impactoFiltro = "ALTO"
    // Navegação do calendário: offset em dias (0 = hoje), -N passado, +N futuro
    private var calDiaOffset = 0
    // Filtro temporal: TODOS, PASSADO, AGORA, FUTURO
    private var calFiltroTempo = "TODOS"
    private var mostrarTodosAtivos = false

    private var refTituloAtivo: WeakReference<TextView>? = null
    private var refPrecoBid: WeakReference<TextView>? = null
    private var refPrecoAsk: WeakReference<TextView>? = null
    private var refBarPressao: WeakReference<ProgressBar>? = null
    private var refTxtPressao: WeakReference<TextView>? = null
    private var refQuotesAtualizado: WeakReference<TextView>? = null
    private var refChartView: WeakReference<MiniChartView>? = null
    private val celulasPrecoMap = mutableMapOf<String, Pair<WeakReference<TextView>, WeakReference<TextView>>>()

    private fun dp(context: Context, v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    private fun bandeiraMoeda(moeda: String): String = when (moeda.trim().uppercase()) {
        "USD" -> "🇺🇸"
        "EUR" -> "🇪🇺"
        "GBP" -> "🇬🇧"
        "JPY" -> "🇯🇵"
        "BRL" -> "🇧🇷"
        "AUD" -> "🇦🇺"
        "CAD" -> "🇨🇦"
        "CHF" -> "🇨🇭"
        "NZD" -> "🇳🇿"
        "CNY", "CNH" -> "🇨🇳"
        "MXN" -> "🇲🇽"
        "ZAR" -> "🇿🇦"
        "INR" -> "🇮🇳"
        "KRW" -> "🇰🇷"
        "TRY" -> "🇹🇷"
        "ARS" -> "🇦🇷"
        else -> "🏳️"
    }

    fun obterAtivoFocado(context: Context, fallback: String = ""): String {
        val salvo = context.getSharedPreferences(PREFS_MERCADO, Context.MODE_PRIVATE)
            .getString(KEY_ATIVO_FOCADO, "")?.trim().orEmpty()
        if (salvo.isNotEmpty()) return salvo
        // MainActivity persiste o foco em outra chave: ler como respaldo (nunca divergir).
        val legado = context.getSharedPreferences("copilot_setup_prefs", Context.MODE_PRIVATE)
            .getString("foco_ativo", "")?.trim().orEmpty()
        return if (legado.isNotEmpty()) legado else fallback
    }

    private val BASES_STREAM_BINANCE = setOf(
        "BTC", "ETH", "BNB", "XRP", "SOL", "ADA", "DOGE", "AVAX", "DOT", "LINK", "LTC", "TRX",
        "MATIC", "SHIB", "ATOM", "ETC", "XLM", "BCH", "FIL", "APT", "ARB", "OP", "NEAR", "INJ"
    )

    /** Símbolo cujo book real (@depth20/@aggTrade) alimenta DOM/Trades.
     *  Ativos sem par na Binance (Forex/commodities) usam BTCUSDT como referência rotulada. */
    fun simboloStreamDom(simbolo: String): String {
        val limpo = simbolo.trim().uppercase().replace("-", "").replace("/", "")
        val base = limpo.removeSuffix("USDT").removeSuffix("USD")
        return if (base in BASES_STREAM_BINANCE) limpo else "BTCUSD"
    }

    fun domEhReferenciaCripto(simbolo: String): Boolean {
        val limpo = simbolo.trim().uppercase().replace("-", "").replace("/", "")
        return simboloStreamDom(simbolo) != limpo
    }

    fun salvarAtivoFocado(context: Context, simbolo: String) {
        val limpo = simbolo.trim().uppercase()
        if (limpo.isNotEmpty()) {
            context.getSharedPreferences(PREFS_MERCADO, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_ATIVO_FOCADO, limpo)
                .apply()
            // Espelha na chave da MainActivity para a tela cheia nunca ficar com símbolo velho.
            context.getSharedPreferences("copilot_setup_prefs", Context.MODE_PRIVATE)
                .edit()
                .putString("foco_ativo", limpo)
                .apply()
        }
    }

    /**
     * Atualiza apenas os valores numéricos na tela (chamado pelo pulso de 15s)
     * sem recriar views e sem resetar a posição do scroll.
     */
    @Volatile private var lastChartRefreshMs: Long = 0L
    @Volatile private var lastFastPriceMs: Long = 0L
    @Volatile private var fastPriceEmAndamento: Boolean = false

    fun atualizarPrecoRapidoFocado(context: Context) {
        val agora = System.currentTimeMillis()
        if (agora - lastFastPriceMs < 320L) return
        if (fastPriceEmAndamento) return
        val chart = refChartView?.get() ?: return
        val prefs = context.getSharedPreferences("copilot_setup_prefs", Context.MODE_PRIVATE)
        val simbolo = prefs.getString("foco_ativo", null).orEmpty().ifBlank { return }
        // Se o stream em milissegundos já está transmitindo este ativo, não faz polling redundante.
        if (com.seuprojeto.copilot.automation.engine.MultiAssetRealtimeStreamEngine.estaTransmitindo(simbolo)) return
        lastFastPriceMs = agora
        fastPriceEmAndamento = true
        Thread {
            try {
                var preco: Double? = null
                // cripto via Binance ticker price (leve)
                val bin = mapOf(
                    "BTCUSD" to "BTCUSDT","ETHUSD" to "ETHUSDT","BNBUSD" to "BNBUSDT",
                    "XRPUSD" to "XRPUSDT","SOLUSD" to "SOLUSDT","ADAUSD" to "ADAUSDT",
                    "DOGEUSD" to "DOGEUSDT","AVAXUSD" to "AVAXUSDT","DOTUSD" to "DOTUSDT",
                    "LINKUSD" to "LINKUSDT","LTCUSD" to "LTCUSDT","TRXUSD" to "TRXUSDT",
                    "MATICUSD" to "MATICUSDT","SHIBUSD" to "SHIBUSDT","ATOMUSD" to "ATOMUSDT",
                    "ETCUSD" to "ETCUSDT","XLMUSD" to "XLMUSDT","BCHUSD" to "BCHUSDT",
                    "FILUSD" to "FILUSDT","APTUSD" to "APTUSDT","ARBUSD" to "ARBUSDT",
                    "OPUSD" to "OPUSDT","NEARUSD" to "NEARUSDT","INJUSD" to "INJUSDT"
                )
                val binSym = bin[simbolo.uppercase()]
                if (binSym != null) {
                    val url = java.net.URL("https://api.binance.com/api/v3/ticker/price?symbol=$binSym")
                    val conn = (url.openConnection() as java.net.HttpURLConnection).apply { connectTimeout=2500; readTimeout=2500 }
                    try {
                        if (conn.responseCode == 200) {
                            val txt = conn.inputStream.bufferedReader().use { it.readText() }
                            val o = org.json.JSONObject(txt)
                            preco = o.optDouble("price", Double.NaN).takeIf { !it.isNaN() && it > 0.0 }
                        }
                    } finally {
                        runCatching { conn.disconnect() }
                    }
                }
                if (preco == null) {
                    // fallback: apenas cache em memória/offline (sem rede síncrona na thread do pulso)
                    val q = com.seuprojeto.copilot.MarketData.obterQuotesCached(context)[simbolo.uppercase()]
                    preco = q?.preco
                }
                val p = preco ?: return@Thread
                chart.post { runCatching { chart.atualizarPrecoAoVivo(p) } }
            } catch (_: Exception) {
            } finally {
                fastPriceEmAndamento = false
            }
        }.start()
    }

    /**
     * Reativa o stream em milissegundos do ativo em foco ao voltar do background.
     * (O onPause encerra o stream para economizar bateria.)
     */
    fun retomarStreamFocado(context: Context) {
        if (refChartView?.get() == null) return
        val prefs = context.getSharedPreferences("copilot_setup_prefs", Context.MODE_PRIVATE)
        val simbolo = prefs.getString("foco_ativo", null).orEmpty().ifBlank { return }
        val custom = runCatching {
            val arr = org.json.JSONArray(prefs.getString("mercado_custom_ativos_v1", "[]") ?: "[]")
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val s = o.optString("simbolo", "").trim().uppercase()
                val y = o.optString("yahoo", "").trim()
                if (s.isBlank()) null else s to y
            }
        }.getOrElse { emptyList() }
        val yahooOverride = custom.firstOrNull { it.first.equals(simbolo, true) }?.second.orEmpty()
        runCatching {
            com.seuprojeto.copilot.automation.engine.MultiAssetRealtimeStreamEngine
                .iniciarStreamAtivo(context, simbolo, yahooOverride) { tick ->
                    val preco = tick.preco
                    val varStr = "%+.2f%%".format(tick.variacaoPct)
                    val txt = when {
                        preco >= 10_000 -> "%,.0f".format(preco)
                        preco >= 1000 -> "%,.1f".format(preco)
                        preco >= 100 -> "%,.2f".format(preco)
                        else -> "%.5f".format(preco)
                    }
                    refTituloAtivo?.get()?.text =
                        "${tick.simbolo} · $timeframeAtual ($varStr) · ${tick.horaFormatadaMs} · ${tick.fonte}"
                    refPrecoBid?.get()?.text = "VENDA (Sim)\n$txt"
                    refPrecoAsk?.get()?.text = "COMPRA (Sim)\n$txt"
                    celulasPrecoMap[tick.simbolo.uppercase()]?.let { (refP, refV) ->
                        refP.get()?.text = txt
                        refV.get()?.text = varStr
                    }
                    runCatching {
                        refChartView?.get()?.atualizarPrecoAoVivo(preco)
                        refChartView?.get()?.postInvalidate()
                    }
                }
        }
    }

    fun atualizarGraficoTempoReal(context: Context, force: Boolean = false) {
        // Com a tela cheia aberta o gráfico pertence a ela; este loop recarregava o
        // ativo antigo (prefs ainda não atualizadas) e misturava séries no mesmo view.
        if (ChartFullscreenAndLiveNewsAddon.telaCheiaAtiva()) return
        val agora = System.currentTimeMillis()
        val prefs = context.getSharedPreferences("copilot_setup_prefs", Context.MODE_PRIVATE)
        val tf = com.seuprojeto.copilot.MarketData.timeframeIdCanonico(prefs.getString("tf_ativo", "1d") ?: "1d")
        // Tempo real: candles de moeda (cripto/FX) devem refletir o mercado
        // com o menor atraso possível sem sobrecarregar a API.
        val intervalo = when (tf) {
            "1m" -> 4_000L
            "5m" -> 8_000L
            "15m" -> 12_000L
            "1h" -> 20_000L
            "4h" -> 30_000L
            else -> 45_000L
        }
        if (!force && agora - lastChartRefreshMs < intervalo) return
        lastChartRefreshMs = agora
        val chart = refChartView?.get() ?: return
        val simbolo = prefs.getString("foco_ativo", null).orEmpty().ifBlank { return }
        val custom = runCatching {
            val raw = prefs.getString("mercado_custom_ativos_v1", "[]") ?: "[]"
            val arr = org.json.JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val s = o.optString("simbolo","").trim().uppercase()
                val y = o.optString("yahoo","").trim()
                if (s.isBlank()) null else s to y
            }
        }.getOrElse { emptyList() }
        val yahooOverride = custom.firstOrNull { it.first.equals(simbolo, true) }?.second?.takeIf { it.isNotBlank() }
        Thread {
            val candles = runCatching { com.seuprojeto.copilot.MarketData.fetchCandles(simbolo, tf, force = true, yahooSymbolOverride = yahooOverride, context = context) }.getOrNull() ?: return@Thread
            if (!candles.valido) return@Thread
            val rotulo = runCatching { com.seuprojeto.copilot.MarketData.timeframe(candles.timeframe).rotulo }.getOrDefault(tf.uppercase())
            chart.post {
                runCatching {
                    chart.atualizarSimbolo(simbolo)
                    chart.setCandles(candles.open, candles.high, candles.low, candles.close, candles.volume, candles.times, candles.fonte, rotulo)
                }
            }
        }.start()
    }

    fun atualizarValoresAoVivoSemScroll(context: Context, ativosAtualizados: List<AtivoGridLinha>) {
        val focado = obterAtivoFocado(context)
        for (item in ativosAtualizados) {
            val key = item.simbolo.trim().uppercase()
            celulasPrecoMap[key]?.let { (refP, refV) ->
                refP.get()?.text = item.precoFormatado
                refV.get()?.text = item.variacaoPct
                val alta = !item.variacaoPct.startsWith("-") && item.variacaoPct != "--"
                refV.get()?.setTextColor(
                    when {
                        item.variacaoPct == "--" -> AppGlobalThemeEngine.obterTemaAtual(context).textSecondary()
                        alta -> Color.parseColor("#00E676")
                        else -> Color.parseColor("#FF5252")
                    }
                )
            }
            if (key.equals(focado, true)) {
                atualizarCabecalhoProfit(item)
            }
        }
    }

    private fun atualizarCabecalhoProfit(ativo: AtivoGridLinha) {
        refTituloAtivo?.get()?.text = "${ativo.simbolo} · $timeframeAtual (${ativo.variacaoPct})"
        refPrecoBid?.get()?.text = "VENDA (Sim)\n${ativo.precoFormatado}"
        refPrecoAsk?.get()?.text = "COMPRA (Sim)\n${ativo.precoFormatado}"

        val alta = !ativo.variacaoPct.startsWith("-") && ativo.variacaoPct != "--"
        val pctCompra = if (alta) 64 else 36
        refBarPressao?.get()?.progress = pctCompra
        refTxtPressao?.get()?.text = "Fluxo Profit: ${pctCompra}% Comprador · ${100 - pctCompra}% Vendedor"
    }

    fun construirPaginaMercadoMt5Profit(
        context: Context,
        scope: CoroutineScope,
        chartView: MiniChartView,
        ativosDinamicos: List<AtivoGridLinha>,
        ativosCustomSimbolos: Set<String>,
        onSelecionarAtivo: (String) -> Unit,
        onAdicionarAtivo: (String, String, String) -> Unit,
        onRemoverAtivo: (String) -> Unit,
        onTrocarTimeframe: (String) -> Unit,
        onTrocarFormato: (String) -> Unit,
        onAtualizarMercado: () -> Unit,
        onFeedbackStatus: (String) -> Unit,
        timeframeAtivo: String = timeframeAtual
    ): LinearLayout {
        celulasPrecoMap.clear()
        refChartView = WeakReference(chartView)
        timeframeAtual = tfIdCanonico(timeframeAtivo)

        // Histórico infinito: perto da borda esquerda, busca o lote anterior (1.000 velas) em background.
        chartView.onCarregarMaisHistoricoListener = { primeiroTsMs ->
            val appCtx = context.applicationContext
            val sim = chartView.simboloAtual().ifBlank { obterAtivoFocado(appCtx) }.ifBlank { "BTCUSD" }
            val tf = tfIdCanonico(
                appCtx.getSharedPreferences("copilot_setup_prefs", Context.MODE_PRIVATE)
                    .getString("tf_ativo", "1h") ?: "1h"
            )
            val yahooOvr = runCatching {
                val arr = org.json.JSONArray(
                    appCtx.getSharedPreferences("copilot_setup_prefs", Context.MODE_PRIVATE)
                        .getString("mercado_custom_ativos_v1", "[]") ?: "[]"
                )
                (0 until arr.length()).firstNotNullOfOrNull { i ->
                    val o = arr.optJSONObject(i) ?: return@firstNotNullOfOrNull null
                    if (o.optString("simbolo", "").trim().equals(sim, true)) {
                        o.optString("yahoo", "").trim().takeIf { it.isNotBlank() }
                    } else null
                }
            }.getOrNull()
            Thread {
                val loteAntigo = runCatching {
                    com.seuprojeto.copilot.MarketData.fetchCandlesAnteriores(sim, tf, primeiroTsMs, yahooOvr)
                }.getOrNull()
                chartView.post {
                    // Só anexa se o ativo em foco ainda é o mesmo do disparo (sem misturar séries).
                    val aindaMesmoAtivo = obterAtivoFocado(appCtx).equals(sim, true)
                    if (aindaMesmoAtivo && loteAntigo != null && loteAntigo.valido) {
                        chartView.anexarCandlesPassadosNoInicio(
                            loteAntigo.open, loteAntigo.high, loteAntigo.low,
                            loteAntigo.close, loteAntigo.volume, loteAntigo.times
                        )
                    } else {
                        // Libera a trava mesmo sem lote (início real da série ou falha de rede).
                        chartView.anexarCandlesPassadosNoInicio(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
                    }
                }
            }.start()
        }

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 18))
        }

        val listaUnica = ativosDinamicos.distinctBy { it.simbolo.trim().uppercase() }
        val simbolo = obterAtivoFocado(context, listaUnica.firstOrNull()?.simbolo ?: "")
        // Streaming em milissegundos (cripto via WS; forex/índices/ações via fast-poll 1,2s).
        val yahooOverrideInicial = runCatching {
            val p = context.getSharedPreferences("copilot_setup_prefs", Context.MODE_PRIVATE)
            val arr = org.json.JSONArray(p.getString("mercado_custom_ativos_v1", "[]") ?: "[]")
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val s = o.optString("simbolo", "").trim().uppercase()
                s to o.optString("yahoo", "").trim()
            }.firstOrNull { it.first.equals(simbolo, true) }?.second.orEmpty()
        }.getOrElse { "" }
        runCatching {
            com.seuprojeto.copilot.automation.engine.MultiAssetRealtimeStreamEngine
                .iniciarStreamAtivo(context, simbolo, yahooOverrideInicial) { tick ->
                    val preco = tick.preco
                    val varStr = "%+.2f%%".format(tick.variacaoPct)
                    val txt = when {
                        preco >= 10_000 -> "%,.0f".format(preco)
                        preco >= 1000 -> "%,.1f".format(preco)
                        preco >= 100 -> "%,.2f".format(preco)
                        else -> "%.5f".format(preco)
                    }
                    refTituloAtivo?.get()?.text =
                        "${tick.simbolo} · $timeframeAtual ($varStr) · ${tick.horaFormatadaMs} · ${tick.fonte}"
                    refPrecoBid?.get()?.text = "VENDA (Sim)\n$txt"
                    refPrecoAsk?.get()?.text = "COMPRA (Sim)\n$txt"
                    celulasPrecoMap[tick.simbolo.uppercase()]?.let { (refP, refV) ->
                        refP.get()?.text = txt
                        refV.get()?.text = varStr
                    }
                    runCatching {
                        chartView.atualizarPrecoAoVivo(preco)
                        chartView.postInvalidate()
                    }
                }
        }
        val ativoAtual = listaUnica.firstOrNull { it.simbolo.equals(simbolo, true) } ?: listaUnica.firstOrNull()

        // =========================================================================
        // 1. TOPO ESTILO PROFIT MOBILE + METATRADER 5 (BOLETA ANALÍTICA + GRÁFICO)
        // =========================================================================
        val cardChart = criarCardDark(context, "#1E3A8A").apply {
            // Container do gráfico nunca captura toque/ripple: quem recebe o gesto é o chartView.
            isClickable = false
            isFocusable = false
            foreground = null
            stateListAnimator = null
        }

        val painelCamadasAtivas = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(context, 4), 0, dp(context, 2))
        }
        fun atualizarPainelCamadas() {
            painelCamadasAtivas.removeAllViews()
            val temaAtual = AppGlobalThemeEngine.obterTemaAtual(context)
            val simbNow = obterAtivoFocado(context)
            val inds = TradingViewProWorkspaceEngine.LISTA_INDICADORES.filter { it.ativo }.map { it.id to it.nome }
            val scs = ChartRealScriptEngine.listarScriptsAtivos(context).map { "SC:${it.id}" to it.titulo }
            val des = ChartInteractiveDrawingToolsEngine.listarEstudosDoAtivo(simbNow).mapIndexed { idx, d -> "DR:$idx" to d.tipo.name }
            val lista = inds + scs + des

            if (lista.isEmpty()) {
                painelCamadasAtivas.addView(TextView(context).apply {
                    text = "Camadas ativas: nenhuma (use Indicadores, Script ou Ferramentas)"
                    textSize = 9.5f
                    setTextColor(temaAtual.textSecondary())
                })
                return
            }
            val scroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false; isSaveEnabled = false }
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 0, dp(context, 12), 0)
            }
            for ((chave, rotulo) in lista) {
                // Rótulo curto: "EMA 9 (Média Rápida)" estourava o painel e cortava os chips vizinhos.
                val rotuloCurto = rotulo.substringBefore(" (").trim().take(30)
                val chip = TextView(context).apply {
                    text = "$rotuloCurto  ✕"
                    textSize = 9.5f
                    AppGlobalThemeEngine.estilizarBotaoPadrao(context, this, AppGlobalThemeEngine.EstiloBotaoApp.SECUNDARIO)
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, dp(context, 4), 0) }
                    setOnClickListener {
                        when {
                            chave.startsWith("SC:") -> ChartRealScriptEngine.removerScriptPorId(context, chave.removePrefix("SC:"))
                            chave.startsWith("DR:") -> ChartInteractiveDrawingToolsEngine.removerEstudo(simbNow, chave.removePrefix("DR:").toIntOrNull() ?: -1)
                            else -> {
                                TradingViewProWorkspaceEngine.LISTA_INDICADORES.firstOrNull { it.id == chave }?.ativo = false
                                if (chave == "LIQUIDACOES") TradingViewProWorkspaceEngine.setLiquidacoesAtivo(false)
                            }
                        }
                        if (chave == "LIQUIDACOES") chartView.invalidarCacheCalorLateral() else chartView.postInvalidate()
                        atualizarPainelCamadas()
                    }
                }
                row.addView(chip)
            }
            scroll.addView(row)
            painelCamadasAtivas.addView(scroll)
        }
        atualizarPainelCamadas()
        val rowTopTools = LinearLayout(context).apply {
            // Vertical: título em largura cheia na 1ª linha, pills na 2ª. Na horizontal
            // o título (símbolo · TF · relógio · fonte) era espremido em coluna estreita.
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dp(context, 6))
        }
        val rowPillsTop = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(context, 2), 0, 0)
        }

        val txtAtivoHead = TextView(context).apply {
            val s0 = ativoAtual?.simbolo ?: simbolo
            val v0 = ativoAtual?.variacaoPct ?: ""
            text = "$s0 · $timeframeAtual ($v0)"
            textSize = 12f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        refTituloAtivo = WeakReference(txtAtivoHead)

        fun pillAcao(rotulo: String, corHex: String, onClick: () -> Unit): TextView {
            return TextView(context).apply {
                text = rotulo
                textSize = 10f
                maxLines = 1
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(Color.parseColor(corHex))
                setPadding(dp(context, 8), dp(context, 5), dp(context, 8), dp(context, 5))
                background = GradientDrawable().apply {
                    cornerRadius = dp(context, 6).toFloat()
                    setColor(AppGlobalThemeEngine.obterTemaAtual(context).bgInput())
                    setStroke(1, Color.parseColor("#253859"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(dp(context, 4), 0, 0, 0) }
                setOnClickListener { onClick() }
            }
        }

        // Barras reutilizadas/recarregadas começam vazias para não repetir controles.
        rowTopTools.removeAllViews()
        rowPillsTop.removeAllViews()
        rowTopTools.addView(txtAtivoHead)
        rowTopTools.addView(rowPillsTop)
        // Pills de ação na segunda linha; o título ocupa a largura cheia acima.
        rowPillsTop.addView(pillAcao("Script", "#38BDF8") {
            ChartRealScriptEngine.abrirEditorDiretoNoGrafico(context) { msg ->
                chartView.postInvalidate()
                onFeedbackStatus(msg)
            }
        })
        rowPillsTop.addView(pillAcao("Tema", "#CBD5E1") {
            val temas = TemaGraficoTv.values()
            val nomes = temas.map { it.nome }.toTypedArray()
            android.app.AlertDialog.Builder(context)
                .setTitle("Tema do Gráfico")
                .setItems(nomes) { _, idx ->
                    TradingViewProWorkspaceEngine.temaAtual = temas[idx]
                    chartView.postInvalidate()
                }
                .setNegativeButton("Fechar", null)
                .show()
        })
        rowPillsTop.addView(pillAcao("Ferramentas", "#F59E0B") {
            // Painel avançado (linhas/simulação/paper/limpar) era código morto: nenhum
            // botão o abria. Fica na linha superior (sempre visível, sem depender de
            // rolagem horizontal da barra unificada).
            abrirPainelDesenhoAvancado(context, chartView)
        })
        rowPillsTop.addView(pillAcao("⛶", "#00E676") {
            ChartFullscreenAndLiveNewsAddon.abrirGraficoEmTelaCheia(
                context = context,
                chartView = chartView,
                // O símbolo real do gráfico é a fonte da verdade (prefs podem estar atrasadas).
                simboloAtual = chartView.simboloAtual().ifBlank { obterAtivoFocado(context) },
                onTrocarTimeframe = onTrocarTimeframe,
                onAbrirIndicadores = { MexcIndicatorsProModalBuilder.abrirModalIndicadoresMexc(context) { chartView.invalidarCacheCalorLateral(); chartView.postInvalidate(); chartView.invalidate() } },
                onAbrirScripts = { ChartRealScriptEngine.abrirEditorDiretoNoGrafico(context) { chartView.postInvalidate(); chartView.invalidate() } },
                onSincronizarAoSair = { chartView.postInvalidate(); chartView.invalidate() },
                onSelecionarSimbolo = { sim -> onSelecionarAtivo(sim) }
            )
        })
        cardChart.addView(rowTopTools)


        val scrollTfs = android.widget.HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            // Sem isto o HorizontalScrollView restaura a posição salva (0/de outro
            // timeframe) ao reanexar e o chip ativo nasce deslocado/cortado.
            isSaveEnabled = false
            setPadding(0, 0, 0, dp(context, 6))
        }
        val rowTfs = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val tfViews = mutableListOf<TextView>()
        // Centralização inicial ÚNICA (sem animação). O desenho antigo chamava
        // centralizarTfAtivo() em todo pintarTfs() (post + postDelayed 350ms) e em
        // todo layout: esse scroll automático disputava com o dedo e fazia o toque
        // no 1D cair no chip vizinho quando o scroll deslocava antes do ACTION_UP.
        var centralizarRunnable: Runnable? = null
        scrollTfs.setOnTouchListener { _, ev ->
            if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
                centralizarRunnable?.let { scrollTfs.removeCallbacks(it) }
            }
            false
        }
        fun centralizarTfInicialApenasUmaVez() {
            val alvo = tfViews.firstOrNull {
                tfIdCanonico(it.tag as? String ?: "") == tfIdCanonico(timeframeAtual)
            } ?: return
            centralizarRunnable?.let { scrollTfs.removeCallbacks(it) }
            val r = Runnable {
                if (!scrollTfs.isAttachedToWindow) return@Runnable
                if (alvo.width <= 0 || scrollTfs.width <= 0) return@Runnable
                val maxScroll = (rowTfs.width - scrollTfs.width).coerceAtLeast(0)
                val alvoX = (alvo.left - (scrollTfs.width - alvo.width) / 2).coerceIn(0, maxScroll)
                scrollTfs.scrollTo(alvoX, 0)
            }
            centralizarRunnable = r
            scrollTfs.post(r)
        }
        // A aba Mercado nasce oculta (GONE): width==0 até o 1º layout real. Listener
        // de UMA vez centraliza nesse primeiro layout e se remove — nunca mais
        // recentraliza durante toque/clique do usuário.
        var listenerLayoutInicial: View.OnLayoutChangeListener? = null
        listenerLayoutInicial = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            if (scrollTfs.width > 0) {
                listenerLayoutInicial?.let { scrollTfs.removeOnLayoutChangeListener(it) }
                listenerLayoutInicial = null
                centralizarTfInicialApenasUmaVez()
            }
        }
        scrollTfs.addOnLayoutChangeListener(listenerLayoutInicial!!)
        fun pintarTfs() {
            tfViews.forEach { tv ->
                val sel = tfIdCanonico(tv.tag as? String ?: "") == tfIdCanonico(timeframeAtual)
                tv.setTextColor(if (sel) Color.WHITE else AppGlobalThemeEngine.obterTemaAtual(context).textSecondary())
                tv.background = GradientDrawable().apply {
                    cornerRadius = dp(context, 6).toFloat()
                    setColor(if (sel) Color.parseColor("#2563EB") else AppGlobalThemeEngine.obterTemaAtual(context).bgCard())
                    setStroke(1, if (sel) Color.parseColor("#38BDF8") else AppGlobalThemeEngine.obterTemaAtual(context).borderCard())
                }
            }
            // Sem post/postDelayed de centralização aqui: o chip tocado já está
            // visível; deslocar o scroll após o clique era a causa do pulo.
        }
        for (tfId in listOf("1m", "5m", "10m", "15m", "30m", "1h", "2h", "4h", "12h", "1d", "1w", "1mo")) {
            val lbl = tfLabel(tfId)
            val tv = TextView(context).apply {
                text = lbl
                tag = tfId
                textSize = 10.5f
                gravity = Gravity.CENTER
                maxLines = 1
                minWidth = dp(context, 42)
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setPadding(dp(context, 11), dp(context, 6), dp(context, 11), dp(context, 6))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, dp(context, 4), 0) }
                setOnClickListener {
                    timeframeAtual = tfId
                    pintarTfs()
                    onTrocarTimeframe(tfId)
                    chartView.postInvalidate()
                }
            }
            tfViews.add(tv)
            rowTfs.addView(tv)
        }
        pintarTfs()
        scrollTfs.addView(rowTfs)
        cardChart.addView(scrollTfs)
        scrollTfs.scrollTo(0, 0)
        centralizarTfInicialApenasUmaVez()

        // Barra unificada estilo XM/MEXC (compacta, sem fila gigante de 23 botões soltos)
        run {
            val scrollBarUnificada = HorizontalScrollView(context).apply {
                isHorizontalScrollBarEnabled = false
                setPadding(0, dp(context, 2), 0, dp(context, 4))
            }
            val barRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                // respiro no fim da rolagem: o último chip não nasce cortado na borda
                setPadding(0, 0, dp(context, 12), 0)
            }

            fun mkChipBar(rotulo: String, destaque: Boolean = false): TextView = TextView(context).apply {
                text = rotulo
                // 9.5sp + 8dp de padding: os 6 chips da barra unificada cabem melhor na tela
                // (antes "fx Indicadores" era cortado logo após o "fx").
                textSize = 9.5f
                maxLines = 1
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(if (destaque) Color.parseColor("#04101C") else AppGlobalThemeEngine.obterTemaAtual(context).textPrimary())
                background = GradientDrawable().apply {
                    cornerRadius = dp(context, 6).toFloat()
                    setColor(if (destaque) Color.parseColor("#00E5FF") else Color.parseColor("#111827"))
                    setStroke(1, if (destaque) Color.parseColor("#00E5FF") else Color.parseColor("#24324D"))
                }
                setPadding(dp(context, 8), dp(context, 5), dp(context, 8), dp(context, 5))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, dp(context, 5), 0) }
            }

            fun abrirMenuGrupo(anchor: View, titulo: String, itens: List<Pair<String, FerramentaEstudoGrafico>>, onSel: () -> Unit) {
                val popBox = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    background = GradientDrawable().apply {
                        cornerRadius = dp(context, 8).toFloat()
                        setColor(Color.parseColor("#181C27"))
                        setStroke(1, Color.parseColor("#2E3446"))
                    }
                    setPadding(0, dp(context, 6), 0, dp(context, 6))
                }
                popBox.addView(TextView(context).apply {
                    text = titulo
                    textSize = 9.5f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(Color.parseColor("#848E9C"))
                    setPadding(dp(context, 12), dp(context, 4), dp(context, 12), dp(context, 4))
                })
                var pop: android.widget.PopupWindow? = null
                for ((nome, tool) in itens) {
                    popBox.addView(TextView(context).apply {
                        text = nome
                        textSize = 11.5f
                        setTextColor(Color.WHITE)
                        setPadding(dp(context, 12), dp(context, 7), dp(context, 16), dp(context, 7))
                        setOnClickListener {
                            pop?.dismiss()
                            ChartInteractiveDrawingToolsEngine.selecionarFerramenta(tool)
                            onSel()
                            chartView.invalidate()
                        }
                    })
                }
                pop = android.widget.PopupWindow(popBox, dp(context, 215), LinearLayout.LayoutParams.WRAP_CONTENT, true).apply {
                    elevation = dp(context, 8).toFloat()
                    showAsDropDown(anchor, 0, dp(context, 4))
                }
            }

            lateinit var btnCursor: TextView
            lateinit var btnLinhas: TextView
            lateinit var btnFiboSmc: TextView
            lateinit var btnOrdens: TextView
            lateinit var btnIma: TextView
            lateinit var btnDisplay: TextView

            fun atualizarEstadosBarra() {
                val f = ChartInteractiveDrawingToolsEngine.ferramentaAtiva
                val grupoLinhas = setOf(
                    FerramentaEstudoGrafico.MIRA_OHLC, FerramentaEstudoGrafico.REGUA,
                    FerramentaEstudoGrafico.TEXTO_CALLOUT,
                    FerramentaEstudoGrafico.LINHA_TENDENCIA, FerramentaEstudoGrafico.RAIO_TENDENCIA,
                    FerramentaEstudoGrafico.LINHA_ESTENDIDA, FerramentaEstudoGrafico.LINHA_INFO,
                    FerramentaEstudoGrafico.ANGULO_TENDENCIA, FerramentaEstudoGrafico.LINHA_HORIZONTAL,
                    FerramentaEstudoGrafico.RAIO_HORIZONTAL, FerramentaEstudoGrafico.LINHA_VERTICAL,
                    FerramentaEstudoGrafico.CRUZ_POSICAO, FerramentaEstudoGrafico.SETA_DIRECAO
                )
                val grupoOrdens = setOf(FerramentaEstudoGrafico.POSICAO_LONG, FerramentaEstudoGrafico.POSICAO_SHORT)

                fun aplicarAtivo(tv: TextView, on: Boolean) {
                    tv.setTextColor(if (on) Color.parseColor("#04101C") else AppGlobalThemeEngine.obterTemaAtual(context).textPrimary())
                    (tv.background as? GradientDrawable)?.apply {
                        setColor(if (on) Color.parseColor("#00E5FF") else Color.parseColor("#111827"))
                        setStroke(1, if (on) Color.parseColor("#00E5FF") else Color.parseColor("#24324D"))
                    }
                }
                aplicarAtivo(btnCursor, f == FerramentaEstudoGrafico.NAVEGAR)
                aplicarAtivo(btnLinhas, f in grupoLinhas)
                aplicarAtivo(btnOrdens, f in grupoOrdens)
                aplicarAtivo(btnFiboSmc, f != FerramentaEstudoGrafico.NAVEGAR && f !in grupoLinhas && f !in grupoOrdens)
                aplicarAtivo(btnIma, ChartInteractiveDrawingToolsEngine.snapMagneticoAtivo)
            }

            btnCursor = mkChipBar("↖ Cursor", true).apply {
                setOnClickListener {
                    ChartInteractiveDrawingToolsEngine.selecionarFerramenta(FerramentaEstudoGrafico.NAVEGAR)
                    atualizarEstadosBarra(); chartView.invalidate()
                }
            }
            btnLinhas = mkChipBar("╱ Linhas ▾").apply {
                setOnClickListener { anchor ->
                    abrirMenuGrupo(anchor, "LINHAS & VETORES", listOf(
                        "✛  Mira OHLC" to FerramentaEstudoGrafico.MIRA_OHLC,
                        "╱  Linha de Tendência" to FerramentaEstudoGrafico.LINHA_TENDENCIA,
                        "↗  Raio Estendido" to FerramentaEstudoGrafico.RAIO_TENDENCIA,
                        "⇔  Linha Estendida" to FerramentaEstudoGrafico.LINHA_ESTENDIDA,
                        "ℹ  Linha de Informação" to FerramentaEstudoGrafico.LINHA_INFO,
                        "∠  Ângulo de Tendência" to FerramentaEstudoGrafico.ANGULO_TENDENCIA,
                        "—  Linha Horizontal" to FerramentaEstudoGrafico.LINHA_HORIZONTAL,
                        "→  Raio Horizontal" to FerramentaEstudoGrafico.RAIO_HORIZONTAL,
                        "|  Linha Vertical" to FerramentaEstudoGrafico.LINHA_VERTICAL,
                        "✛  Cruz de Posição" to FerramentaEstudoGrafico.CRUZ_POSICAO,
                        "➤  Seta de Direção" to FerramentaEstudoGrafico.SETA_DIRECAO,
                        "✛  Régua de Medição" to FerramentaEstudoGrafico.REGUA,
                        "💬  Callout de Texto" to FerramentaEstudoGrafico.TEXTO_CALLOUT
                    )) { atualizarEstadosBarra() }
                }
            }
            btnFiboSmc = mkChipBar("☰ Fibo & SMC ▾").apply {
                setOnClickListener { anchor ->
                    abrirMenuGrupo(anchor, "FIBONACCI, CANAIS & SMC", listOf(
                        "☰  Retração Fibonacci (OTE)" to FerramentaEstudoGrafico.FIBONACCI,
                        "↗  Extensão Fibonacci 3P" to FerramentaEstudoGrafico.FIB_EXTENSAO,
                        "◢  Leque de Fibonacci" to FerramentaEstudoGrafico.FIB_FAN,
                        "∠  Leque de Gann" to FerramentaEstudoGrafico.GANN_FAN,
                        "▭  Order Block / FVG 50%" to FerramentaEstudoGrafico.SMC_ORDER_BLOCK,
                        "▭  Zona Oferta/Demanda" to FerramentaEstudoGrafico.RETANGULO_ZONA,
                        "▦  Faixa de Preço/Tempo" to FerramentaEstudoGrafico.FAIXA_PRECO_TEMPO,
                        "▥  Canal Paralelo" to FerramentaEstudoGrafico.CANAL_PARALELO,
                        "≣  Canal de Regressão" to FerramentaEstudoGrafico.CANAL_REGRESSAO,
                        "Ψ  Garfo de Andrews" to FerramentaEstudoGrafico.PITCHFORK_ANDREWS,
                        "Ψ  Garfo de Schiff" to FerramentaEstudoGrafico.PITCHFORK_SCHIFF,
                        "∿  VWAP Ancorado" to FerramentaEstudoGrafico.VWAP_ANCORADO,
                        "∿  Ondas de Elliott (0-5)" to FerramentaEstudoGrafico.ONDAS_ELLIOTT,
                        "◇  Padrão Harmônico XABCD" to FerramentaEstudoGrafico.PADRAO_XABCD
                    )) { atualizarEstadosBarra() }
                }
            }
            btnOrdens = mkChipBar("⇅ Ordem ▾").apply {
                setOnClickListener { anchor ->
                    abrirMenuGrupo(anchor, "PROJEÇÃO DE RISCO/RETORNO", listOf(
                        "▲  Posição Comprada (Long)" to FerramentaEstudoGrafico.POSICAO_LONG,
                        "▼  Posição Vendida (Short)" to FerramentaEstudoGrafico.POSICAO_SHORT
                    )) { atualizarEstadosBarra() }
                }
            }
            val btnIndicadores = mkChipBar("ƒx Indicadores").apply {
                setOnClickListener {
                    MexcIndicatorsProModalBuilder.abrirModalIndicadoresMexc(context) {
                        chartView.invalidarCacheCalorLateral()
                    }
                }
            }
            btnDisplay = mkChipBar("👁 Display ▾").apply {
                setOnClickListener { anchor ->
                    val popBox = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        background = GradientDrawable().apply {
                            cornerRadius = dp(context, 8).toFloat()
                            setColor(Color.parseColor("#181C27"))
                            setStroke(1, Color.parseColor("#2E3446"))
                        }
                        setPadding(0, dp(context, 6), 0, dp(context, 6))
                    }
                    data class ItemDisp(val rotulo: String, val get: () -> Boolean, val set: (Boolean) -> Unit)
                    val itensDisp = listOf(
                        ItemDisp("Calor Lateral", { chartView.mostrarCalorLateral }, { ativo ->
                            chartView.mostrarCalorLateral = ativo
                            chartView.invalidarCacheCalorLateral()
                        }),
                        ItemDisp("Liquidações no Gráfico", { TradingViewProWorkspaceEngine.isIndicadorAtivo("LIQUIDACOES") }, { ativo ->
                            TradingViewProWorkspaceEngine.setLiquidacoesAtivo(ativo)
                            chartView.invalidarCacheCalorLateral()
                        }),
                        ItemDisp("Posições Abertas", { ChartInteractiveOrderLinesEngine.mostrarPosicoes }, { ChartInteractiveOrderLinesEngine.mostrarPosicoes = it }),
                        ItemDisp("TP / SL Arrastável", { ChartInteractiveOrderLinesEngine.mostrarTpSl }, { ChartInteractiveOrderLinesEngine.mostrarTpSl = it }),
                        ItemDisp("Countdown da Vela", { ChartInteractiveOrderLinesEngine.mostrarCountdownVela }, { ChartInteractiveOrderLinesEngine.mostrarCountdownVela = it })
                    )
                    lateinit var renderDisp: () -> Unit
                    renderDisp = {
                        popBox.removeAllViews()
                        popBox.addView(TextView(context).apply {
                            text = "DISPLAY"
                            textSize = 9.5f
                            typeface = Typeface.DEFAULT_BOLD
                            setTextColor(Color.parseColor("#848E9C"))
                            setPadding(dp(context, 12), dp(context, 4), dp(context, 12), dp(context, 4))
                        })
                        for (item in itensDisp) {
                            val ligado = item.get()
                            popBox.addView(TextView(context).apply {
                                text = (if (ligado) "☑  " else "☐  ") + item.rotulo
                                textSize = 11.5f
                                setTextColor(if (ligado) Color.WHITE else Color.parseColor("#848E9C"))
                                setPadding(dp(context, 12), dp(context, 7), dp(context, 16), dp(context, 7))
                                setOnClickListener {
                                    item.set(!ligado)
                                    renderDisp()
                                    chartView.invalidate()
                                }
                            })
                        }
                    }
                    renderDisp()
                    android.widget.PopupWindow(popBox, dp(context, 215), LinearLayout.LayoutParams.WRAP_CONTENT, true).apply {
                        elevation = dp(context, 8).toFloat()
                        showAsDropDown(anchor, 0, dp(context, 4))
                    }
                }
            }
            btnIma = mkChipBar("🧲 Imã").apply {
                setOnClickListener {
                    ChartInteractiveDrawingToolsEngine.snapMagneticoAtivo =
                        !ChartInteractiveDrawingToolsEngine.snapMagneticoAtivo
                    atualizarEstadosBarra()
                }
            }
            val btnLimpar = mkChipBar("🗑").apply {
                setTextColor(Color.parseColor("#FF5252"))
                setOnClickListener {
                    val sim = obterAtivoFocado(context)
                    if (!ChartInteractiveDrawingToolsEngine.excluirEstudoSelecionado(sim)) {
                        ChartInteractiveDrawingToolsEngine.limparEstudosDoSimbolo(sim)
                    }
                    ChartInteractiveDrawingToolsEngine.selecionarFerramenta(FerramentaEstudoGrafico.NAVEGAR)
                    atualizarEstadosBarra(); chartView.invalidate()
                }
            }
            val btnDesfazer = mkChipBar("↩ Desfazer").apply {
                setOnClickListener {
                    ChartInteractiveDrawingToolsEngine.desfazerUltimoEstudo(obterAtivoFocado(context))
                    chartView.invalidate()
                }
            }
            // Tela cheia: apenas o pill "⛶" do topo (sem duplicar botão).
            barRow.addView(btnCursor)
            barRow.addView(btnLinhas)
            barRow.addView(btnFiboSmc)
            barRow.addView(btnOrdens)
            barRow.addView(btnIndicadores)
            barRow.addView(btnDisplay)
            barRow.addView(btnIma)
            barRow.addView(btnDesfazer)
            barRow.addView(btnLimpar)
            scrollBarUnificada.addView(barRow)
            atualizarEstadosBarra()
            cardChart.addView(scrollBarUnificada)

            val rowEdicao = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(context, 3), 0, dp(context, 2))
            }
            // Rolável: sem isto o último botão ("Excluir") nascia cortado na borda direita.
            val scrollEdicao = HorizontalScrollView(context).apply {
                isHorizontalScrollBarEnabled = false
                isSaveEnabled = false
                visibility = View.GONE
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                )
                addView(rowEdicao)
            }
            fun btnEdit(rotulo: String, cor: String, acao: () -> Unit): TextView = TextView(context).apply {
                text = rotulo; textSize = 9.5f; maxLines = 1
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(Color.parseColor(cor))
                setPadding(dp(context, 8), dp(context, 5), dp(context, 8), dp(context, 5))
                background = GradientDrawable().apply {
                    cornerRadius = dp(context, 6).toFloat()
                    setColor(Color.parseColor("#0F1A30"))
                    setStroke(1, Color.parseColor("#00E5FF"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, dp(context, 4), 0) }
                setOnClickListener { acao(); chartView.postInvalidate() }
            }
            rowEdicao.removeAllViews()
            val ativoSel = { obterAtivoFocado(context) }
            rowEdicao.addView(btnEdit("Cor", "#00E5FF") { ChartInteractiveDrawingToolsEngine.ciclarCorSelecionado(ativoSel()) })
            rowEdicao.addView(btnEdit("Espessura", "#F1F5F9") { ChartInteractiveDrawingToolsEngine.alternarEspessuraEstudoSelecionado(ativoSel()) })
            rowEdicao.addView(btnEdit("Preço Exato", "#FACC15") { ChartInteractiveDrawingToolsEngine.abrirEditorPrecoExato(context, ativoSel()) { chartView.postInvalidate() } })
            rowEdicao.addView(btnEdit("Duplicar", "#38BDF8") { ChartInteractiveDrawingToolsEngine.clonarEstudoSelecionado(ativoSel(), 0.0) })
            rowEdicao.addView(btnEdit("Excluir", "#FF5252") {
                ChartInteractiveDrawingToolsEngine.excluirEstudoSelecionado(ativoSel())
                scrollEdicao.visibility = View.GONE
            })
            val syncEdicao = object : Runnable {
                override fun run() {
                    scrollEdicao.visibility = if (ChartInteractiveDrawingToolsEngine.obterEstudoSelecionado(ativoSel()) != null) View.VISIBLE else View.GONE
                    chartView.postDelayed(this, 200L)
                }
            }
            chartView.postDelayed(syncEdicao, 200L)
            cardChart.addView(scrollEdicao)
        }

        // Host do gráfico: permite o mascote flutuar SOBRE o chart sem bloquear
        // gestos fora do cartão dele (o overlay é wrap_content e não cliqueável).
        val chartHost = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(context, 295)
            ).apply {
                // Margem de toque ao redor do gráfico: gestos na borda rolam a página
                // em vez de serem capturados pelo pan/zoom do gráfico.
                setMargins(dp(context, 12), dp(context, 8), dp(context, 12), dp(context, 8))
            }
        }
        chartView.layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        )
        chartHost.addView(chartView)
        val mascoteGrafico = com.seuprojeto.copilot.ChartMascotAiCompanion(context, chartView)
        // Nasce OCULTO: o usuário abre pelo botão "🤖 IA" do topo, sem ficar fixo sobre os candles.
        mascoteGrafico.visibility = View.GONE
        // Na aba Mercado o cartão do gráfico é mais alto que a dobra: ancora no meio-direita
        // para o mascote já aparecer sem rolar. Continua arrastável.
        mascoteGrafico.posicionarNoCanto(direita = true, vertical = Gravity.TOP, deslocamentoYDp = 62f)
        chartHost.addView(mascoteGrafico)
        // Botão único para exibir/ocultar o copiloto flutuante no gráfico.
        rowPillsTop.addView(pillAcao("🤖 IA", "#00E5FF") {
            val mostrando = mascoteGrafico.alternarVisibilidade()
            onFeedbackStatus(if (mostrando) "Copiloto do gráfico aberto. Toque em ⚡ Setup." else "Copiloto do gráfico oculto.")
        })
        cardChart.addView(chartHost)
        // Controle UNICO de dimensoes: apenas a alca arrastavel.
        // A antiga row "Grafico +/- / Indicador +/-" duplicava controle e poluia a UI.
        cardChart.addView(
            ResizablePaneAndSubIndicatorEngine.criarAlcaArrastavelVertical(
                context = context,
                chaveLayout = "mercado_chart_principal",
                targetView = chartHost,
                padraoDp = 295,
                minDp = 180,
                maxDp = 620
            ) { chartView.postInvalidate() }
        )

        cardChart.addView(painelCamadasAtivas)

        val txtPressao = TextView(context).apply {
            text = "Fluxo Profit: 55% Comprador · 45% Vendedor"
            textSize = 9.5f
            typeface = Typeface.MONOSPACE
            setTextColor(AppGlobalThemeEngine.obterTemaAtual(context).textSecondary())
            setPadding(0, dp(context, 6), 0, dp(context, 3))
        }
        val barPressao = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 55
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 5))
        }
        refTxtPressao = WeakReference(txtPressao)
        refBarPressao = WeakReference(barPressao)
        ativoAtual?.let { atualizarCabecalhoProfit(it) }
        cardChart.addView(txtPressao)
        cardChart.addView(barPressao)
        root.addView(cardChart)

        // O radar de liquidações já é exibido dentro do Terminal Institucional abaixo
        // (seção SHORT/LONG LIQ). Não adicionar o card solto para não duplicar as pílulas.

        // Terminal institucional (DOM + trades + liquidações + heatmap + macro), sem símbolo inventado.
        runCatching {
            val simboloTerminal = (ativoAtual?.simbolo ?: obterAtivoFocado(context)).trim().ifBlank { simbolo.trim() }
            val onAtualizarGrafico: () -> Unit = {
                chartView.postInvalidate()
                chartView.invalidate()
            }
            root.addView(criarPainelInstitucionalOrderflow(context, simboloTerminal, onAtualizarGrafico))
            if (simboloTerminal.isNotBlank()) {
                com.seuprojeto.copilot.automation.engine.InstitutionalOrderflowTerminalEngine
                    .iniciarStreamOrderflow(context, simboloStreamDom(simboloTerminal), onAtualizarGrafico)
            }
        }

        // =========================================================================
        // 2. COTAÇÕES ESTILO METATRADER 5 (QUOTES + BUSCA + MODAL "+ ATIVO")
        // =========================================================================
        val cardQuotes = criarCardDark(context, "#1E3254")

        val rowHeadQuotes = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(context, 6))
        }
        val txtQuotesTitle = TextView(context).apply {
            text = "COTAÇÕES (${listaUnica.size})"
            textSize = 11.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnAddAtivo = TextView(context).apply {
            text = "+ Ativo"
            textSize = 10f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.parseColor("#04101C"))
            setPadding(dp(context, 10), dp(context, 5), dp(context, 10), dp(context, 5))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 6).toFloat()
                setColor(Color.parseColor("#00E676"))
            }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, 0, dp(context, 6), 0)
            }
            setOnClickListener { abrirModalNovoAtivo(context, onAdicionarAtivo) }
        }
        val btnRefreshQuotes = TextView(context).apply {
            text = "Atualizar"
            textSize = 10f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.parseColor("#00E5FF"))
            setPadding(dp(context, 10), dp(context, 5), dp(context, 10), dp(context, 5))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 6).toFloat()
                setColor(Color.parseColor("#132238"))
                setStroke(1, Color.parseColor("#254E7A"))
            }
            setOnClickListener {
                onAtualizarMercado()
                postDelayed({
                    runCatching {
                        val root = (context as? android.app.Activity)?.window?.decorView?.findViewById<android.view.ViewGroup>(android.R.id.content)
                        if (root != null) AppGlobalThemeEngine.aplicarTemaNaHierarquia(context, root)
                    }
                }, 350)
            }
        }
        rowHeadQuotes.addView(txtQuotesTitle)
        rowHeadQuotes.addView(btnAddAtivo)
        rowHeadQuotes.addView(btnRefreshQuotes)
        cardQuotes.addView(rowHeadQuotes)

        val edtBusca = EditText(context).apply {
            hint = "Buscar símbolo no mercado..."
            textSize = 11f
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#64748B"))
            setPadding(dp(context, 10), dp(context, 7), dp(context, 10), dp(context, 7))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 7).toFloat()
                setColor(Color.argb(170,10,16,29))
                setStroke(1, AppGlobalThemeEngine.obterTemaAtual(context).borderCard())
            }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, 0, 0, dp(context, 6))
            }
        }
        cardQuotes.addView(edtBusca)

        val cats = listOf("Todos") + listaUnica.map { it.categoria.uppercase() }.distinct()
        val scrollCats = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, 0, 0, dp(context, 6))
            setFillViewport(true)
        }
        val rowCats = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val catBtns = mutableListOf<TextView>()
        val tabelaQuotes = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        AppGlobalThemeEngine.vincularAutoTemaEmContainerDinamico(context, tabelaQuotes)

        fun renderizarQuotes() {
            tabelaQuotes.removeAllViews()
            celulasPrecoMap.clear()
            val selecionadoAgora = obterAtivoFocado(context)
            tabelaQuotes.addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(context, 8), dp(context, 5), dp(context, 8), dp(context, 5))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#132038"))
                    setStroke(1, AppGlobalThemeEngine.obterTemaAtual(context).borderCard())
                }
                addView(celulaTab(context, "SÍMBOLO", 1.20f, Gravity.START, Color.parseColor("#38BDF8"), bold = true))
                addView(celulaTab(context, "PREÇO", 1.00f, Gravity.END, Color.parseColor("#38BDF8"), bold = true))
                addView(celulaTab(context, "VAR %", 0.90f, Gravity.END, Color.parseColor("#38BDF8"), bold = true))
                addView(celulaTab(context, "STATUS", 0.90f, Gravity.END, Color.parseColor("#38BDF8"), bold = true))
            })
            val filtrados = listaUnica.filter { item ->
                val okCat = categoriaAtiva.equals("Todos", true) || item.categoria.equals(categoriaAtiva, true)
                val okBusca = termoBusca.isBlank() || item.simbolo.contains(termoBusca, true) || item.categoria.contains(termoBusca, true)
                okCat && okBusca
            }
            val limite = if (mostrarTodosAtivos) filtrados.size else minOf(filtrados.size, 12)
            txtQuotesTitle.text = "COTAÇÕES (${filtrados.size}/${listaUnica.size})"
            filtrados.take(limite).forEachIndexed { idx, item ->
                val isSel = item.simbolo.equals(selecionadoAgora, true)
                val alta = !item.variacaoPct.startsWith("-") && item.variacaoPct != "--"
                val corVar = when {
                    item.variacaoPct == "--" -> AppGlobalThemeEngine.obterTemaAtual(context).textSecondary()
                    alta -> Color.parseColor("#00E676")
                    else -> Color.parseColor("#FF5252")
                }
                val ehCustom = ativosCustomSimbolos.contains(item.simbolo.uppercase())
                val tvPreco = celulaTab(context, item.precoFormatado, 1.00f, Gravity.END, Color.WHITE, mono = true)
                val tvVar = celulaTab(context, item.variacaoPct, 0.90f, Gravity.END, corVar, mono = true, bold = true)
                celulasPrecoMap[item.simbolo.uppercase()] = Pair(WeakReference(tvPreco), WeakReference(tvVar))
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = dp(context, 28)
                    setPadding(dp(context, 6), dp(context, 2), dp(context, 6), dp(context, 2))
                    background = GradientDrawable().apply {
                        setColor(if (isSel) Color.parseColor("#13284A") else if (idx % 2 == 0) Color.parseColor("#0B1220") else Color.parseColor("#0F182B"))
                        setStroke(1, if (isSel) Color.parseColor("#00E5FF") else AppGlobalThemeEngine.obterTemaAtual(context).borderCard())
                    }
                    addView(celulaTab(context, item.simbolo, 1.20f, Gravity.START, if (isSel) Color.parseColor("#00E5FF") else Color.WHITE, bold = true))
                    addView(tvPreco)
                    addView(tvVar)
                    if (ehCustom) {
                        addView(TextView(context).apply {
                            text = "✕"
                            textSize = 11f
                            gravity = Gravity.END
                            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                            setTextColor(Color.parseColor("#FF5252"))
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.90f)
                            setOnClickListener { onRemoverAtivo(item.simbolo) }
                        })
                    } else {
                        addView(celulaTab(context, item.momentumSinal, 0.90f, Gravity.END, Color.parseColor("#38BDF8"), bold = true))
                    }
                    setOnClickListener {
                        salvarAtivoFocado(context, item.simbolo)
                        atualizarCabecalhoProfit(item)
                        renderizarQuotes()
                        onSelecionarAtivo(item.simbolo)
                        if (item.simbolo.isNotBlank()) {
                            com.seuprojeto.copilot.automation.engine.InstitutionalOrderflowTerminalEngine
                                .iniciarStreamOrderflow(context, simboloStreamDom(item.simbolo)) {
                                    chartView.postInvalidate()
                                    chartView.invalidate()
                                }
                        }
                    }
                }
                tabelaQuotes.addView(row)
            }
            if (filtrados.size > 12) {
                val btnMais = TextView(context).apply {
                    text = if (mostrarTodosAtivos) "Mostrar menos" else "Mostrar mais (${filtrados.size - 12})"
                    textSize = 10f; gravity = Gravity.CENTER; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                    setTextColor(Color.parseColor("#00E5FF"))
                    setPadding(dp(context,8), dp(context,6), dp(context,8), dp(context,6))
                    setOnClickListener { mostrarTodosAtivos = !mostrarTodosAtivos; renderizarQuotes() }
                }
                tabelaQuotes.addView(btnMais)
            }
        }

        for (c in cats) {
            val tv = TextView(context).apply {
                text = c
                textSize = 9.5f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setPadding(dp(context, 10), dp(context, 5), dp(context, 10), dp(context, 5))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    setMargins(0, 0, dp(context, 4), 0)
                }
                setOnClickListener {
                    categoriaAtiva = c
                    catBtns.forEach { b ->
                        val s = b.text.toString().equals(categoriaAtiva, true)
                        b.setTextColor(if (s) Color.WHITE else AppGlobalThemeEngine.obterTemaAtual(context).textSecondary())
                        b.background = GradientDrawable().apply {
                            cornerRadius = dp(context, 6).toFloat()
                            setColor(if (s) Color.parseColor("#2563EB") else Color.parseColor("#0A101D"))
                        }
                    }
                    renderizarQuotes()
                }
            }
            catBtns.add(tv)
            rowCats.addView(tv)
        }
        scrollCats.addView(rowCats)
        catBtns.firstOrNull { it.text.toString().equals(categoriaAtiva, true) }?.performClick()
            ?: catBtns.firstOrNull()?.performClick()
        edtBusca.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                termoBusca = s?.toString()?.trim().orEmpty()
                renderizarQuotes()
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        cardQuotes.addView(scrollCats)
        cardQuotes.addView(tabelaQuotes)
        root.addView(cardQuotes)

        // =========================================================================
        // 3. CALENDÁRIO ECONÔMICO (DIA + HORA EXATA RJ) & NOTÍCIAS FUNDIDOS
        // =========================================================================
        root.addView(criarCalendarioIntegradoCard(context, scope))
        root.addView(CompactDailyCalendarBuilder.criarCalendarioDiarioCompacto(context))
        return root
    }

    private fun abrirPainelFerramentasAnaliseAoVivo(
        context: Context,
        chartView: MiniChartView,
        onTrocarFormato: (String) -> Unit
    ) {
        val itens = arrayOf(
            "Máx/Mín da Sessão: ${if (ChartProAnalyticsOverlay.mostrarMaxMinSessao) "ATIVO" else "OFF"}",
            "Fibonacci Automático: ${if (ChartProAnalyticsOverlay.mostrarFibonacciAuto) "ATIVO" else "OFF"}",
            "EMA 9/21: ${if (TradingViewProWorkspaceEngine.isIndicadorAtivo("EMA_9")) "ATIVO" else "OFF"}",
            "EMA 200: ${if (TradingViewProWorkspaceEngine.isIndicadorAtivo("EMA_200")) "ATIVO" else "OFF"}",
            "Bollinger 20,2: ${if (TradingViewProWorkspaceEngine.isIndicadorAtivo("BB_20")) "ATIVO" else "OFF"}",
            "VWAP: ${if (TradingViewProWorkspaceEngine.isIndicadorAtivo("VWAP")) "ATIVO" else "OFF"}",
            "RSI 14: ${if (TradingViewProWorkspaceEngine.isIndicadorAtivo("RSI_14")) "ATIVO" else "OFF"}",
            "MACD 12,26,9: ${if (TradingViewProWorkspaceEngine.isIndicadorAtivo("MACD")) "ATIVO" else "OFF"}",
            "Volume: ${if (TradingViewProWorkspaceEngine.isIndicadorAtivo("VOL")) "ATIVO" else "OFF"}",
            "Tipo Gráfico ($formatoAtual / Alternar)",
            "Resetar Visualização do Gráfico",
            "Limpar Indicadores e Scripts"
        )
        android.app.AlertDialog.Builder(context)
            .setTitle("Ferramentas de Análise ao Vivo")
            .setItems(itens) { _, idx ->
                when (idx) {
                    0 -> ChartProAnalyticsOverlay.mostrarMaxMinSessao = !ChartProAnalyticsOverlay.mostrarMaxMinSessao
                    1 -> ChartProAnalyticsOverlay.mostrarFibonacciAuto = !ChartProAnalyticsOverlay.mostrarFibonacciAuto
                    2 -> {
                        val v = !TradingViewProWorkspaceEngine.isIndicadorAtivo("EMA_9")
                        TradingViewProWorkspaceEngine.LISTA_INDICADORES.firstOrNull { it.id == "EMA_9" }?.ativo = v
                        TradingViewProWorkspaceEngine.LISTA_INDICADORES.firstOrNull { it.id == "EMA_21" }?.ativo = v
                        ChartProAnalyticsOverlay.mostrarEma9e21 = v
                    }
                    3 -> TradingViewProWorkspaceEngine.LISTA_INDICADORES.firstOrNull { it.id == "EMA_200" }?.ativo = !TradingViewProWorkspaceEngine.isIndicadorAtivo("EMA_200")
                    4 -> TradingViewProWorkspaceEngine.LISTA_INDICADORES.firstOrNull { it.id == "BB_20" }?.ativo = !TradingViewProWorkspaceEngine.isIndicadorAtivo("BB_20")
                    5 -> TradingViewProWorkspaceEngine.LISTA_INDICADORES.firstOrNull { it.id == "VWAP" }?.ativo = !TradingViewProWorkspaceEngine.isIndicadorAtivo("VWAP")
                    6 -> TradingViewProWorkspaceEngine.LISTA_INDICADORES.firstOrNull { it.id == "RSI_14" }?.ativo = !TradingViewProWorkspaceEngine.isIndicadorAtivo("RSI_14")
                    7 -> TradingViewProWorkspaceEngine.LISTA_INDICADORES.firstOrNull { it.id == "MACD" }?.ativo = !TradingViewProWorkspaceEngine.isIndicadorAtivo("MACD")
                    8 -> TradingViewProWorkspaceEngine.LISTA_INDICADORES.firstOrNull { it.id == "VOL" }?.ativo = !TradingViewProWorkspaceEngine.isIndicadorAtivo("VOL")
                    9 -> {
                        val fmts = listOf("Candles", "Heikin", "Área", "Barras")
                        formatoAtual = fmts[(fmts.indexOf(formatoAtual) + 1) % fmts.size]
                        onTrocarFormato(formatoAtual)
                    }
                    10 -> runCatching { runCatching { chartView.resetarParaTempoRealTradingView() }; runCatching { chartView.invalidate() } }
                    11 -> {
                        listOf("EMA_9","EMA_21","EMA_200","BB_20","VWAP","RSI_14","MACD","VOL","LIQUIDACOES").forEach { id ->
                            TradingViewProWorkspaceEngine.LISTA_INDICADORES.firstOrNull { it.id == id }?.ativo = false
                        }
                        ChartProAnalyticsOverlay.mostrarEma9e21 = false
                        ChartProAnalyticsOverlay.mostrarFibonacciAuto = false
                        TradingViewProWorkspaceEngine.setLiquidacoesAtivo(false)
                        chartView.invalidarCacheCalorLateral()
                        IndicatorScriptEngine.limparTodosScripts(context)
                    }
                }
                chartView.postInvalidate()
            }
            .setNegativeButton("Fechar", null)
            .show()
    }

    // =========================================================================
    // FERRAMENTAS AVANÇADAS DE ANÁLISE / DESENHO NO GRÁFICO
    // =========================================================================
    private fun abrirPainelDesenhoAvancado(context: Context, chartView: MiniChartView) {
        val eng = ChartScriptAndDrawingEngine
        fun nomeModo(m: ModoDesenhoChart): String = when (m) {
            ModoDesenhoChart.NAVEGAR -> "Navegar (livre)"
            ModoDesenhoChart.LINHA_TENDENCIA -> "Linha de tendência"
            ModoDesenhoChart.LINHA_HORIZONTAL -> "Linha horizontal"
            ModoDesenhoChart.ORDEM_SLTP -> "Simular Ordem SL/TP"
        }

        val scroll = android.widget.ScrollView(context)
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 12))
        }
        val dialog = android.app.AlertDialog.Builder(context)
            .setTitle("Ferramentas de Análise (${eng.linhasTendencia.size} linhas · ${eng.simulacoesOrdens.size} ordens)")
            .setView(scroll)
            .setNegativeButton("Fechar", null)
            .create()

        fun item(rotulo: String, corHex: String, destaque: Boolean = false, acao: () -> Unit) {
            col.addView(TextView(context).apply {
                text = rotulo
                textSize = 12.5f
                typeface = Typeface.create("sans-serif-medium", if (destaque) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(Color.parseColor(corHex))
                setPadding(dp(context, 10), dp(context, 11), dp(context, 10), dp(context, 11))
                background = GradientDrawable().apply {
                    cornerRadius = dp(context, 8).toFloat()
                    setColor(Color.parseColor("#0F182B"))
                    setStroke(1, Color.parseColor("#25406A"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, 0, dp(context, 6)) }
                setOnClickListener {
                    dialog.dismiss()
                    acao()
                }
            })
        }

        item("Modo atual: ${nomeModo(eng.modoDesenho)}", "#94A3B8") {}

        item("↗  Linha de tendência (toque no 1º e no 2º ponto)", "#38BDF8") {
            eng.pontoPendenteLinha = null; eng.pontoPendenteOrdem = null
            eng.modoDesenho = ModoDesenhoChart.LINHA_TENDENCIA
            chartView.postInvalidate()
            android.widget.Toast.makeText(context, "Toque no 1º ponto e depois no 2º para desenhar a tendência.", android.widget.Toast.LENGTH_LONG).show()
        }
        item("─  Linha horizontal de preço (toque 1 ponto)", "#38BDF8") {
            eng.pontoPendenteLinha = null; eng.pontoPendenteOrdem = null
            eng.modoDesenho = ModoDesenhoChart.LINHA_HORIZONTAL
            chartView.postInvalidate()
            android.widget.Toast.makeText(context, "Toque no preço desejado para criar a linha horizontal.", android.widget.Toast.LENGTH_LONG).show()
        }
        item("🎯  Simular Ordem SL/TP (toque entrada + alvo)", "#F59E0B") {
            eng.pontoPendenteLinha = null; eng.pontoPendenteOrdem = null
            eng.modoDesenho = ModoDesenhoChart.ORDEM_SLTP
            chartView.postInvalidate()
            android.widget.Toast.makeText(context, "Toque na entrada e depois no alvo. Nenhuma ordem real é enviada.", android.widget.Toast.LENGTH_LONG).show()
        }
        // Boleta Paper: SL/TP em pontos -> relação R/R. Era código morto (nunca chamada).
        fun precoRefAtual(): String {
            val p = chartView.obterCandlesAtuais().third.lastOrNull() ?: 0.0
            return if (p >= 100.0) String.format(java.util.Locale.US, "%,.2f", p)
            else String.format(java.util.Locale.US, "%.4f", p)
        }
        item("💵  Paper Trading Long (SL/TP em pontos)", "#00E676") {
            val simb = chartView.simboloAtual().ifBlank { obterAtivoFocado(context) }
            abrirSimuladorRiscoPaperTrading(context, simb, "COMPRA (Long)", precoRefAtual())
        }
        item("💵  Paper Trading Short (SL/TP em pontos)", "#FF5252") {
            val simb = chartView.simboloAtual().ifBlank { obterAtivoFocado(context) }
            abrirSimuladorRiscoPaperTrading(context, simb, "VENDA (Short)", precoRefAtual())
        }
        item("✋  Voltar ao modo navegar (livre)", "#CBD5E1") {
            eng.pontoPendenteLinha = null; eng.pontoPendenteOrdem = null
            eng.modoDesenho = ModoDesenhoChart.NAVEGAR
            chartView.postInvalidate()
            android.widget.Toast.makeText(context, "Modo navegar livre ativado.", android.widget.Toast.LENGTH_SHORT).show()
        }

        item("Fibonacci automático: ${if (ChartProAnalyticsOverlay.mostrarFibonacciAuto) "ATIVO" else "OFF"}", "#A78BFA") {
            ChartProAnalyticsOverlay.mostrarFibonacciAuto = !ChartProAnalyticsOverlay.mostrarFibonacciAuto
            chartView.postInvalidate()
        }
        item("Máx/Mín da sessão: ${if (ChartProAnalyticsOverlay.mostrarMaxMinSessao) "ATIVO" else "OFF"}", "#A78BFA") {
            ChartProAnalyticsOverlay.mostrarMaxMinSessao = !ChartProAnalyticsOverlay.mostrarMaxMinSessao
            chartView.postInvalidate()
        }
        item("↶  Desfazer último desenho", "#FCD34D") {
            val msg = if (eng.linhasTendencia.isNotEmpty()) {
                eng.linhasTendencia.removeAt(eng.linhasTendencia.lastIndex)
                "Último desenho removido."
            } else if (eng.simulacoesOrdens.isNotEmpty()) {
                eng.simulacoesOrdens.removeAt(eng.simulacoesOrdens.lastIndex)
                "Última simulação removida."
            } else {
                "Nada para desfazer."
            }
            chartView.postInvalidate()
            android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
        }
        item("🗑  Limpar todos os desenhos e simulações", "#FF5252", destaque = true) {
            eng.limparTodosDesenhosESimulacoes()
            chartView.postInvalidate()
            android.widget.Toast.makeText(context, "Todos os desenhos e simulações foram limpos.", android.widget.Toast.LENGTH_SHORT).show()
        }

        scroll.addView(col)
        dialog.show()
    }

    private fun abrirSimuladorRiscoPaperTrading(context: Context, simbolo: String, lado: String, precoStr: String) {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 16), dp(context, 10), dp(context, 16), dp(context, 6))
        }
        val edtStop = EditText(context).apply { hint = "Stop Loss (pontos/pips, ex: 150)" }
        val edtAlvo = EditText(context).apply { hint = "Take Profit (pontos/pips, ex: 300)" }
        box.addView(TextView(context).apply {
            text = "Ativo: $simbolo · Preço Ref: $precoStr\nSimulação educacional (nenhuma ordem real é enviada)."
            textSize = 11f
            setPadding(0, 0, 0, dp(context, 8))
        })
        box.addView(edtStop)
        box.addView(edtAlvo)
        AlertDialog.Builder(context)
            .setTitle("Boleta Paper Trading · $lado")
            .setView(box)
            .setPositiveButton("Calcular Risco/Retorno") { _, _ ->
                val sl = edtStop.text.toString().toDoubleOrNull() ?: 100.0
                val tp = edtAlvo.text.toString().toDoubleOrNull() ?: 200.0
                val rr = if (sl > 0) "%.2f".format(tp / sl) else "0.00"
                AlertDialog.Builder(context)
                    .setTitle("Simulação $simbolo")
                    .setMessage("Operação: $lado\nStop: ${sl.toInt()} pts · Alvo: ${tp.toInt()} pts\nRelação Risco/Retorno: 1 : $rr")
                    .setPositiveButton("OK", null)
                    .show()
            }
            .setNegativeButton("Fechar", null)
            .show()
    }

    private fun abrirModalNovoAtivo(context: Context, onAdicionarAtivo: (String, String, String) -> Unit) {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 16), dp(context, 10), dp(context, 16), dp(context, 6))
        }
        val edtS = EditText(context).apply { hint = "Símbodo (ex: SOLUSD, WIN, PETR4)" }
        val edtC = EditText(context).apply { hint = "Categoria (CRIPTO, FOREX, ÍNDICES)" }
        val edtY = EditText(context).apply { hint = "Ticker Yahoo opcional (ex: SOL-USD)" }
        box.addView(edtS)
        box.addView(edtC)
        box.addView(edtY)
        AlertDialog.Builder(context)
            .setTitle("Adicionar Ativo")
            .setView(box)
            .setPositiveButton("Salvar") { _, _ ->
                val s = edtS.text.toString().trim().uppercase()
                val c = edtC.text.toString().trim().uppercase().ifEmpty { "CUSTOM" }
                val y = edtY.text.toString().trim()
                if (s.isNotEmpty()) {
                    salvarAtivoFocado(context, s)
                    onAdicionarAtivo(s, c, y)
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun criarCalendarioIntegradoCard(context: Context, scope: CoroutineScope): LinearLayout {
        val card = criarCardDark(context, "#1E3254")
        val rowHead = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(context, 4))
        }
        fun temaCal(): TemaGlobalApp = AppGlobalThemeEngine.obterTemaAtual(context)
        val txtTitle = TextView(context).apply {
            text = "CALENDÁRIO ECONÔMICO"
            textSize = 11.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(temaCal().textPrimary())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnImp = TextView(context).apply {
            text = "Imp: $impactoFiltro"
            textSize = 10f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(if (temaCal().isLight) Color.parseColor("#B45309") else Color.parseColor("#FF9100"))
            setPadding(dp(context, 8), dp(context, 4), dp(context, 8), dp(context, 4))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 6).toFloat()
                setColor(temaCal().bgInput())
                setStroke(1, temaCal().borderCard())
            }
        }
        val txtTtl = TextView(context).apply {
            text = com.seuprojeto.copilot.automation.engine.EconomicCalendarTtlCacheEngine.obterStatusCacheTtl(context)
            textSize = 8.5f
            typeface = Typeface.MONOSPACE
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTextColor(temaCal().accent())
            setPadding(dp(context, 6), dp(context, 5), dp(context, 6), dp(context, 5))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            gravity = Gravity.END
        }
        val btnRefreshCal = TextView(context).apply {
            text = "↻"
            textSize = 12f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(temaCal().accent())
            gravity = Gravity.CENTER
            setPadding(dp(context, 8), dp(context, 3), dp(context, 8), dp(context, 3))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 6).toFloat()
                setColor(temaCal().bgInput())
                setStroke(1, temaCal().borderCard())
            }
        }
        rowHead.addView(txtTitle)
        rowHead.addView(txtTtl)
        rowHead.addView(btnRefreshCal)
        rowHead.addView(btnImp)
        card.addView(rowHead)

        fun btnNav(rotulo: String, corIgnorada: String = "#00E5FF"): TextView = TextView(context).apply {
            text = rotulo
            textSize = 11f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(temaCal().accent())
            gravity = Gravity.CENTER
            setPadding(dp(context, 10), dp(context, 5), dp(context, 10), dp(context, 5))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 6).toFloat()
                setColor(temaCal().bgInput())
                setStroke(1, temaCal().borderCard())
            }
        }

        val rowNav = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(context, 4))
        }
        val btnPrev = btnNav("◀")
        val btnHoje = btnNav("Hoje").apply {
            setTextColor(if (temaCal().isLight) Color.WHITE else Color.parseColor("#04101C"))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 6).toFloat()
                setColor(temaCal().accentAlt())
            }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(context, 4), 0, dp(context, 4), 0)
            }
        }
        val btnNext = btnNav("▶")
        val txtJanela = TextView(context).apply {
            text = "Semana atual"
            textSize = 10f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(temaCal().textSecondary())
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        rowNav.addView(btnPrev); rowNav.addView(btnHoje); rowNav.addView(btnNext); rowNav.addView(txtJanela)
        card.addView(rowNav)

        val rowTempo = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(context, 4))
        }
        val chipsTempo = mutableListOf<TextView>()
        for (f in listOf("TODOS", "PASSADO", "AGORA", "FUTURO")) {
            val chip = TextView(context).apply {
                text = when (f) { "PASSADO" -> "Passado"; "AGORA" -> "Agora"; "FUTURO" -> "Futuro"; else -> "Todos" }
                textSize = 10f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setPadding(dp(context, 8), dp(context, 4), dp(context, 8), dp(context, 4))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    setMargins(0, 0, dp(context, 4), 0)
                }
            }
            chipsTempo.add(chip)
            rowTempo.addView(chip)
        }
        card.addView(rowTempo)

        val scrollMoedas = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, 0, 0, dp(context, 6))
        }
        val rowMoedas = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val listaContainer = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        AppGlobalThemeEngine.vincularAutoTemaEmContainerDinamico(context, listaContainer)
        var cacheEventos: List<EventoMacro3Em1> = emptyList()
        var carregando = false
        // Paginação fixa: no máximo 5 eventos por vez (o card nunca ocupa várias telas).
        var paginaAtual = 0
        val itensPorPagina = 5

        val paginacaoRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(context, 6), 0, 0)
        }
        fun botaoPagina(rotulo: String): TextView = TextView(context).apply {
            text = rotulo
            textSize = 10.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(temaCal().textPrimary())
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 6).toFloat()
                setColor(temaCal().bgInput())
                setStroke(1, temaCal().borderCard())
            }
            setPadding(dp(context, 10), dp(context, 4), dp(context, 10), dp(context, 4))
        }
        val btnPagAnt = botaoPagina("◀ Ant.")
        val txtPagInfo = TextView(context).apply {
            textSize = 10.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(temaCal().textSecondary())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnPagProx = botaoPagina("Próx. ▶")
        paginacaoRow.addView(btnPagAnt)
        paginacaoRow.addView(txtPagInfo)
        paginacaoRow.addView(btnPagProx)

        fun pintarChipsTempo() {
            val tema = temaCal()
            chipsTempo.forEachIndexed { i, tv ->
                val f = listOf("TODOS","PASSADO","AGORA","FUTURO")[i]
                val on = calFiltroTempo == f
                val bgOn = when (f) {
                    "PASSADO" -> if (tema.isLight) Color.parseColor("#B45309") else Color.parseColor("#FF9100")
                    "AGORA" -> if (tema.isLight) Color.parseColor("#15803D") else Color.parseColor("#00E676")
                    "FUTURO" -> tema.accent()
                    else -> tema.accent()
                }
                tv.setTextColor(
                    if (on) (if (tema.isLight) Color.WHITE else Color.parseColor("#04101C"))
                    else tema.textSecondary()
                )
                tv.background = GradientDrawable().apply {
                    cornerRadius = dp(context, 6).toFloat()
                    setColor(if (on) bgOn else tema.bgInput())
                    setStroke(1, if (on) bgOn else tema.borderCard())
                }
            }
        }

        fun rotuloJanela(): String {
            val tz = TimeZone.getTimeZone("America/Sao_Paulo")
            val cal = java.util.Calendar.getInstance(tz).apply {
                add(java.util.Calendar.DAY_OF_YEAR, calDiaOffset)
            }
            val fmtDia = SimpleDateFormat("EEE, dd/MM/yyyy", Locale("pt", "BR")).apply { timeZone = tz }
            val base = fmtDia.format(cal.time).replace(".", "").replaceFirstChar { it.uppercase() }
            return when {
                calDiaOffset == 0 -> "Hoje ($base)"
                calDiaOffset < 0 -> "Passado ${calDiaOffset}d ($base)"
                else -> "Futuro +${calDiaOffset}d ($base)"
            }
        }

        fun renderizarEventos() {
            txtJanela.text = rotuloJanela()
            pintarChipsTempo()
            listaContainer.removeAllViews()
            val temaCab = temaCal()
            val corCab = temaCab.accent()
            listaContainer.addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(context, 6), dp(context, 5), dp(context, 6), dp(context, 5))
                background = GradientDrawable().apply {
                    setColor(temaCab.bgBar())
                    setStroke(1, temaCab.borderCard())
                }
                addView(celulaTab(context, "DIA / HORA", 0.85f, Gravity.START, corCab, bold = true))
                addView(celulaTab(context, "MOEDA", 0.50f, Gravity.CENTER, corCab, bold = true))
                addView(celulaTab(context, "EVENTO", 1.75f, Gravity.START, corCab, bold = true))
                addView(celulaTab(context, "IMP", 0.50f, Gravity.END, corCab, bold = true))
            })

            val agoraMs = System.currentTimeMillis()
            val filtrados = cacheEventos.filter { ev ->
                val tsEv = parseDataIso(ev.dataIso)?.time
                val estado = when {
                    ev.ehHojeRj -> "AGORA"
                    tsEv != null && tsEv < agoraMs - 30 * 60_000L -> "PASSADO"
                    tsEv != null && tsEv > agoraMs + 30 * 60_000L -> "FUTURO"
                    else -> "AGORA"
                }
                (moedasFiltro.isEmpty() || moedasFiltro.contains(ev.moeda)) &&
                    (impactoFiltro == "TODOS" || ev.impacto == impactoFiltro) &&
                    (calFiltroTempo == "TODOS" || calFiltroTempo == estado)
            }.take(200)

            txtTitle.text = "CALENDÁRIO (${filtrados.size})"
            if (carregando) {
                listaContainer.addView(TextView(context).apply {
                    text = "Carregando eventos..."
                    textSize = 11f
                    setTextColor(temaCal().textSecondary())
                    setPadding(dp(context, 8), dp(context, 10), dp(context, 8), dp(context, 10))
                })
                return
            }
            if (filtrados.isEmpty()) {
                listaContainer.addView(TextView(context).apply {
                    text = "Nenhum evento neste filtro/janela. Use ◀ ▶ ou mude o filtro."
                    textSize = 11f
                    setTextColor(temaCal().textSecondary())
                    setPadding(dp(context, 8), dp(context, 10), dp(context, 8), dp(context, 10))
                })
                return
            }

            val totalPags = ((filtrados.size + itensPorPagina - 1) / itensPorPagina).coerceAtLeast(1)
            paginaAtual = paginaAtual.coerceIn(0, totalPags - 1)
            paginacaoRow.visibility = if (totalPags > 1) View.VISIBLE else View.GONE
            txtPagInfo.text = "Página ${paginaAtual + 1} de $totalPags"
            btnPagAnt.alpha = if (paginaAtual > 0) 1f else 0.4f
            btnPagProx.alpha = if (paginaAtual < totalPags - 1) 1f else 0.4f
            val iniPag = paginaAtual * itensPorPagina
            val fimPag = (iniPag + itensPorPagina).coerceAtMost(filtrados.size)
            filtrados.subList(iniPag, fimPag).forEachIndexed { idx, ev ->
                val temaRow = temaCal()
                val tsEv = parseDataIso(ev.dataIso)?.time
                val passado = tsEv != null && tsEv < agoraMs - 30 * 60_000L && !ev.ehHojeRj
                val corImp = when (ev.impacto) {
                    "ALTO" -> if (temaRow.isLight) Color.parseColor("#B91C1C") else Color.parseColor("#FF5252")
                    "MEDIO" -> if (temaRow.isLight) Color.parseColor("#B45309") else Color.parseColor("#FF9100")
                    else -> temaRow.accent()
                }
                val corHora = when {
                    ev.ehHojeRj -> if (temaRow.isLight) Color.parseColor("#15803D") else Color.parseColor("#00E676")
                    passado -> temaRow.textSecondary()
                    else -> temaRow.accent()
                }
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(context, 6), dp(context, 5), dp(context, 6), dp(context, 5))
                    background = GradientDrawable().apply {
                        if (temaRow.isLight) {
                            setColor(if (idx % 2 == 0) temaRow.bgCard() else temaRow.bgInput())
                            setStroke(1, if (ev.ehHojeRj) Color.parseColor("#15803D") else temaRow.borderCard())
                        } else {
                            val bg = if (idx % 2 == 0) "#0B1220" else "#0F182B"
                            setColor(Color.parseColor(bg))
                            setStroke(1, Color.parseColor(if (ev.ehHojeRj) "#00E676" else "#1E3254"))
                        }
                    }
                    alpha = if (passado) 0.78f else 1f
                    addView(celulaTab(context, ev.horaRj, 0.85f, Gravity.START, corHora, mono = true, bold = ev.ehHojeRj || !passado))
                    val flag = bandeiraMoeda(ev.moeda)
                    addView(celulaTab(context, "$flag ${ev.moeda}", 0.70f, Gravity.CENTER, temaRow.textPrimary(), bold = true))
                    val colEv = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.75f)
                        addView(TextView(context).apply {
                            val tituloPt = com.seuprojeto.copilot.automation.engine.AutoLanguageDetectorAndTranslator
                                .traduzirAutomaticamenteParaPtBr(ev.titulo)
                            val countdown = if (tsEv != null && tsEv > agoraMs) {
                                val min = (tsEv - agoraMs) / 60_000L
                                when {
                                    min < 60 -> "em ${min.coerceAtLeast(1)}m"
                                    min < 1440 -> "em ${min / 60}h ${min % 60}m"
                                    else -> "em ${min / 1440}d"
                                }
                            } else ""
                            text = if (countdown.isEmpty()) tituloPt else "$tituloPt  ·  ⏳ $countdown"
                            textSize = 10.5f
                            setTextColor(if (passado) temaRow.textSecondary() else temaRow.textPrimary())
                        })
                        if (ev.atual != "-" || ev.previsao != "-" || ev.anterior != "-") {
                            addView(TextView(context).apply {
                                text = "At: ${ev.atual} · Pr: ${ev.previsao} · An: ${ev.anterior}"
                                textSize = 9.5f
                                typeface = Typeface.MONOSPACE
                                setTextColor(temaRow.accent())
                            })
                        }
                    }
                    addView(colEv)
                    addView(celulaTab(context, ev.impacto, 0.50f, Gravity.END, corImp, bold = true))
                }
                listaContainer.addView(row)
            }
        }

        fun carregar(forcarRefresh: Boolean = false) {
            carregando = true
            renderizarEventos()
            scope.launch(Dispatchers.IO) {
                val evs = buscarFeedMacroCronologico(context, calDiaOffset, forcarRefresh)
                withContext(Dispatchers.Main) {
                    cacheEventos = evs
                    carregando = false
                    txtTtl.text = com.seuprojeto.copilot.automation.engine.EconomicCalendarTtlCacheEngine
                        .obterStatusCacheTtl(context, calDiaOffset)
                    renderizarEventos()
                }
            }
        }

        chipsTempo.forEachIndexed { i, tv ->
            val f = listOf("TODOS","PASSADO","AGORA","FUTURO")[i]
            tv.setOnClickListener { calFiltroTempo = f; paginaAtual = 0; renderizarEventos() }
        }

        for (m in listOf("USD", "EUR", "GBP", "JPY", "BRL", "AUD", "CAD", "CHF", "NZD")) {
            val tv = TextView(context).apply {
                text = m
                textSize = 10f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setPadding(dp(context, 8), dp(context, 4), dp(context, 8), dp(context, 4))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    setMargins(0, 0, dp(context, 4), 0)
                }
                fun pintar() {
                    val on = moedasFiltro.contains(m)
                    val temaM = temaCal()
                    setTextColor(if (on) (if (temaM.isLight) Color.WHITE else Color.parseColor("#04101C")) else temaM.textSecondary())
                    background = GradientDrawable().apply {
                        cornerRadius = dp(context, 6).toFloat()
                        setColor(if (on) temaM.accent() else temaM.bgInput())
                        setStroke(1, if (on) temaM.accent() else temaM.borderCard())
                    }
                }
                pintar()
                setOnClickListener {
                    if (moedasFiltro.contains(m)) moedasFiltro.remove(m) else moedasFiltro.add(m)
                    pintar()
                    paginaAtual = 0
                    renderizarEventos()
                }
            }
            rowMoedas.addView(tv)
        }
        scrollMoedas.addView(rowMoedas)
        card.addView(scrollMoedas)

        btnPrev.setOnClickListener { calDiaOffset -= 1; carregar() }
        btnNext.setOnClickListener { calDiaOffset += 1; carregar() }
        btnHoje.setOnClickListener { calDiaOffset = 0; calFiltroTempo = "TODOS"; carregar() }
        btnRefreshCal.setOnClickListener { carregar(forcarRefresh = true) }
        btnImp.setOnClickListener {
            impactoFiltro = when (impactoFiltro) { "TODOS" -> "ALTO"; "ALTO" -> "MEDIO"; else -> "TODOS" }
            btnImp.text = "Imp: $impactoFiltro"
            paginaAtual = 0
            renderizarEventos()
        }
        btnPagAnt.setOnClickListener {
            if (paginaAtual > 0) { paginaAtual--; renderizarEventos() }
        }
        btnPagProx.setOnClickListener {
            paginaAtual++
            renderizarEventos()
        }

        card.addView(listaContainer)
        card.addView(paginacaoRow)
        carregar()
        return card
    }

    private fun buscarFeedMacroCronologico(context: Context, diaOffset: Int = 0, forcarRefresh: Boolean = false): List<EventoMacro3Em1> {
        val tzRj = TimeZone.getTimeZone("America/Sao_Paulo")
        val localePt = Locale("pt", "BR")
        val fmtDiaChave = SimpleDateFormat("yyyy-MM-dd", localePt).apply { timeZone = tzRj }
        val fmtDiaSem = SimpleDateFormat("EEE dd/MM", localePt).apply { timeZone = tzRj }
        val fmtHora = SimpleDateFormat("HH:mm", localePt).apply { timeZone = tzRj }
        val hojeStr = fmtDiaChave.format(Date())
        val listaOrdenada = mutableListOf<Pair<Long, EventoMacro3Em1>>()
        val vistos = HashSet<String>()

        fun numeroCampo(o: JSONObject, chave: String): String {
            if (o.isNull(chave)) return "-"
            val d = o.optDouble(chave, Double.NaN)
            if (d.isNaN()) return o.optString(chave, "-").ifBlank { "-" }
            return if (d == d.toLong().toDouble()) d.toLong().toString()
            else String.format(Locale.US, "%.2f", d)
        }

        fun adicionar(dataIso: String, moedaBruta: String, impacto: String, titulo: String, atual: String, previsao: String, anterior: String) {
            val title = com.seuprojeto.copilot.automation.engine.AutoLanguageDetectorAndTranslator
                .traduzirAutomaticamenteParaPtBr(titulo.trim())
            if (title.isEmpty()) return
            val moeda = moedaBruta.trim().uppercase()
            val chave = "$dataIso|$moeda|$title"
            if (!vistos.add(chave)) return
            val parsed = parseDataIso(dataIso)
            val ts = parsed?.time ?: Long.MAX_VALUE
            val (labelHora, ehHoje) = if (parsed != null) {
                val diaStr = fmtDiaChave.format(parsed)
                val isHoje = diaStr == hojeStr
                val pref = if (isHoje) "HOJE"
                else fmtDiaSem.format(parsed).replace(".", "").replaceFirstChar { it.uppercase() }
                Pair("$pref • ${fmtHora.format(parsed)}", isHoje)
            } else {
                Pair(dataIso.take(16).replace("T", " "), false)
            }
            listaOrdenada.add(
                ts to EventoMacro3Em1(
                    horaRj = labelHora,
                    dataIso = dataIso,
                    ehHojeRj = ehHoje,
                    moeda = moeda,
                    impacto = impacto,
                    titulo = title,
                    atual = atual,
                    previsao = previsao,
                    anterior = anterior
                )
            )
        }

        // Fonte principal: TradingView Economic Calendar com Cache TTL Diário (v13).
        try {
            val rawTv = com.seuprojeto.copilot.automation.engine.EconomicCalendarTtlCacheEngine
                .obterCalendarioDiaJson(context, diaOffset, forcarRefresh)
            if (rawTv.isNotBlank()) {
                val root = JSONObject(rawTv)
                val arr = root.optJSONArray("result") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val impRaw = o.optInt("importance", -1)
                    val imp = when {
                        impRaw >= 1 -> "ALTO"
                        impRaw == 0 -> "MEDIO"
                        else -> "BAIXO"
                    }
                    val moeda = o.optString("currency", "").ifBlank {
                        when (o.optString("country", "").uppercase()) {
                            "US" -> "USD"; "EU" -> "EUR"; "GB" -> "GBP"; "JP" -> "JPY"
                            "BR" -> "BRL"; "AU" -> "AUD"; "CA" -> "CAD"; "CH" -> "CHF"; "NZ" -> "NZD"
                            else -> o.optString("country", "USD").uppercase()
                        }
                    }
                    adicionar(
                        dataIso = o.optString("date", ""),
                        moedaBruta = moeda,
                        impacto = imp,
                        titulo = o.optString("title", ""),
                        atual = numeroCampo(o, "actual"),
                        previsao = numeroCampo(o, "forecast"),
                        anterior = numeroCampo(o, "previous")
                    )
                }
            }
        } catch (_: Exception) {}

        // 2) Reserva: ForexFactory (semana atual + próxima) com Cache TTL, caso a fonte principal falhe
        //    ou para complementar a janela de dias futuros navegada.
        if (listaOrdenada.isEmpty() || diaOffset > 0) {
            try {
                val rawFf = com.seuprojeto.copilot.automation.engine.EconomicCalendarTtlCacheEngine
                    .obterCalendarioCompletoComFuturo(context, forcarRefresh)
                if (rawFf.isNotBlank()) {
                    val arr = JSONArray(rawFf)
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val impRaw = obj.optString("impact", "").lowercase()
                        val imp = when {
                            impRaw.contains("high") -> "ALTO"
                            impRaw.contains("medium") -> "MEDIO"
                            else -> "BAIXO"
                        }
                        adicionar(
                            dataIso = obj.optString("date", ""),
                            moedaBruta = obj.optString("country", "USD").uppercase(),
                            impacto = imp,
                            titulo = obj.optString("title", ""),
                            atual = obj.optString("actual", "").ifBlank { "-" },
                            previsao = obj.optString("forecast", "").ifBlank { "-" },
                            anterior = obj.optString("previous", "").ifBlank { "-" }
                        )
                    }
                }
            } catch (_: Exception) {}
        }

        listaOrdenada.sortBy { it.first }
        return listaOrdenada.map { it.second }
    }

    private fun parseDataIso(iso: String): Date? {
        for (fmt in listOf("yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd'T'HH:mm:ssZ", "yyyy-MM-dd'T'HH:mm:ss'Z'")) {
            try {
                val sdf = SimpleDateFormat(fmt, Locale.US)
                if (fmt.endsWith("'Z'")) sdf.timeZone = TimeZone.getTimeZone("UTC")
                val d = sdf.parse(iso)
                if (d != null) return d
            } catch (_: Exception) {}
        }
        return null
    }

    private fun criarCardDark(context: Context, corBordaHex: String): LinearLayout {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 10), dp(context, 9), dp(context, 10), dp(context, 9))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 12).toFloat()
                if (tema.isLight) {
                    setColor(tema.bgCard())
                    setStroke(dp(context, 2), tema.borderCard())
                } else {
                    // Opaco: fundo semi-transparente faz o HWUI descartar buffer da view filha no toque.
                    setColor(Color.parseColor("#0C1324"))
                    setStroke(dp(context, 2), Color.parseColor(corBordaHex))
                }
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, dp(context, 8)) }
        }
    }

    private fun criarPainelInstitucionalOrderflow(
        context: Context,
        simbolo: String,
        onAtualizarGrafico: () -> Unit = {}
    ): LinearLayout {
        val handles = InstitutionalOrderflowCardBuilder.criarTerminalInstitucionalTabulado(context)
        val appCtx = context.applicationContext
        val refresher = object : Runnable {
            override fun run() {
                if (!handles.rootCard.isAttachedToWindow) return
                val sym = obterAtivoFocado(appCtx).trim().ifBlank { simbolo.trim() }
                runCatching { handles.atualizarDadosAoVivo(sym) }
                runCatching { onAtualizarGrafico() }
                handles.rootCard.postDelayed(this, 900L)
            }
        }
        handles.rootCard.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) { handles.rootCard.post(refresher) }
            override fun onViewDetachedFromWindow(v: View) { handles.rootCard.removeCallbacks(refresher) }
        })
        return handles.rootCard
    }

    private fun celulaTab(
        context: Context,
        txt: String,
        peso: Float,
        grav: Int,
        cor: Int,
        mono: Boolean = false,
        bold: Boolean = false
    ): TextView {
        return TextView(context).apply {
            text = txt
            textSize = 10f
            gravity = grav
            setTextColor(cor)
            typeface = when {
                mono && bold -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                mono -> Typeface.MONOSPACE
                bold -> Typeface.create("sans-serif-medium", Typeface.BOLD)
                else -> Typeface.DEFAULT
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, peso)
        }
    }
}

