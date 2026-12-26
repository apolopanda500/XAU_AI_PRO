package com.seuprojeto.copilot.ui.design

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject

data class LinhaParametroIndicador(
    val chave: String,
    val nome: String,
    var ativo: Boolean,
    var periodo: Int,
    var espessura: Float,
    var corHex: String
)

/**
 * Modal de Indicadores estilo MEXC Futures em 2 colunas (Main Index | Sub Index + parâmetros
 * editáveis por linha: checkbox, período ▲/▼, espessura e cor). Persistência em
 * SharedPreferences e sincronização com TradingViewProWorkspaceEngine/ChartRealScriptEngine.
 * SAR/ICHIMOKU/KDJ/WR/OBV do layout de referência ficam de fora: sem motor de desenho próprio
 * neste app, seriam toggles mortos — todas as linhas aqui têm efeito real no gráfico.
 */
object MexcIndicatorsProModalBuilder {

    private const val PREFS = "copilot_mexc_indicators_v1"

    private val PALETA_CORES = listOf(
        "#FACC15", "#A855F7", "#00E5FF", "#10B981",
        "#EF4444", "#F97316", "#38BDF8", "#FFFFFF"
    )

    private val ESPESSURAS = listOf(1.5f, 2.5f, 4.0f)

    fun obterLinhasConfiguradas(context: Context, categoriaId: String): MutableList<LinhaParametroIndicador> {
        val sp = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = sp.getString("cfg_$categoriaId", null)
        if (!raw.isNullOrBlank()) {
            val parsed = runCatching {
                val arr = JSONArray(raw)
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    LinhaParametroIndicador(
                        chave = o.optString("chave"),
                        nome = o.optString("nome"),
                        ativo = o.optBoolean("ativo", false),
                        periodo = o.optInt("periodo", 14).coerceIn(1, 500),
                        espessura = o.optDouble("espessura", 2.0).toFloat(),
                        corHex = o.optString("corHex", "#00E5FF")
                    )
                }.toMutableList()
            }.getOrNull()
            if (!parsed.isNullOrEmpty()) return migrarConfiguracao(categoriaId, parsed)
        }
        return defaultsParaCategoria(categoriaId)
    }

    /** Migra chaves antigas do modal para as chaves reais do engine (evita toggles mortos). */
    private fun migrarConfiguracao(categoriaId: String, linhas: MutableList<LinhaParametroIndicador>): MutableList<LinhaParametroIndicador> {
        if (categoriaId != "EMA") return linhas
        val mapa = mapOf("EMA1" to "EMA_9", "EMA2" to "EMA_21", "EMA4" to "EMA_200")
        val chavesAntigas = linhas.any { it.chave == "EMA1" || it.chave == "EMA2" || it.chave == "EMA3" || it.chave == "EMA4" }
        val porChave = linhas.associateBy { mapa[it.chave] ?: it.chave }
        if (chavesAntigas || porChave.size != 3) {
            return mutableListOf(
                porChave["EMA_9"]?.copy(chave = "EMA_9", nome = "EMA 9") ?: LinhaParametroIndicador("EMA_9", "EMA 9", true, 9, 1.5f, "#FACC15"),
                porChave["EMA_21"]?.copy(chave = "EMA_21", nome = "EMA 21") ?: LinhaParametroIndicador("EMA_21", "EMA 21", true, 21, 1.5f, "#A855F7"),
                porChave["EMA_200"]?.copy(chave = "EMA_200", nome = "EMA 200") ?: LinhaParametroIndicador("EMA_200", "EMA 200", false, 200, 2.5f, "#EF4444")
            )
        }
        return linhas
    }

    private fun defaultsParaCategoria(categoriaId: String): MutableList<LinhaParametroIndicador> = when (categoriaId) {
        "MA" -> mutableListOf(
            LinhaParametroIndicador("MA1", "MA1", false, 5, 1.5f, "#FACC15"),
            LinhaParametroIndicador("MA2", "MA2", false, 10, 1.5f, "#A855F7"),
            LinhaParametroIndicador("MA3", "MA3", false, 30, 1.5f, "#00E5FF"),
            LinhaParametroIndicador("MA4", "MA4", false, 60, 1.5f, "#38BDF8"),
            LinhaParametroIndicador("MA5", "MA5", false, 100, 2.5f, "#10B981"),
            LinhaParametroIndicador("MA6", "MA6", false, 200, 2.5f, "#EF4444")
        )
        "EMA" -> mutableListOf(
            LinhaParametroIndicador("EMA_9", "EMA 9", true, 9, 1.5f, "#FACC15"),
            LinhaParametroIndicador("EMA_21", "EMA 21", true, 21, 1.5f, "#A855F7"),
            LinhaParametroIndicador("EMA_200", "EMA 200", false, 200, 2.5f, "#EF4444")
        )
        "BOLL" -> mutableListOf(
            LinhaParametroIndicador("BOLL_P", "Período", false, 20, 1.5f, "#00E5FF"),
            LinhaParametroIndicador("BOLL_D", "Desvio", false, 2, 1.5f, "#A855F7")
        )
        "VWAP" -> mutableListOf(
            LinhaParametroIndicador("VWAP_ON", "VWAP Sessão", false, 1, 2.0f, "#38BDF8")
        )
        "VOL" -> mutableListOf(
            LinhaParametroIndicador("MAVOL1", "MAVOL1", true, 5, 1.5f, "#FACC15"),
            LinhaParametroIndicador("MAVOL2", "MAVOL2", true, 10, 1.5f, "#A855F7"),
            LinhaParametroIndicador("MAVOL3", "MAVOL3", true, 20, 1.5f, "#00E5FF")
        )
        "MACD" -> mutableListOf(
            LinhaParametroIndicador("MACD_FAST", "Rápida", false, 12, 1.5f, "#FACC15"),
            LinhaParametroIndicador("MACD_SLOW", "Lenta", false, 26, 1.5f, "#A855F7"),
            LinhaParametroIndicador("MACD_SIG", "Sinal", false, 9, 1.5f, "#00E5FF")
        )
        "RSI" -> mutableListOf(
            LinhaParametroIndicador("RSI1", "RSI1", false, 6, 1.5f, "#FACC15"),
            LinhaParametroIndicador("RSI2", "RSI2", false, 14, 2.5f, "#A855F7"),
            LinhaParametroIndicador("RSI3", "RSI3", false, 24, 1.5f, "#00E5FF")
        )
        else -> mutableListOf(
            LinhaParametroIndicador("LIQ_ON", "Liquidações", true, 1, 2.0f, "#FACC15")
        )
    }

    private fun salvarCategoria(context: Context, categoriaId: String, linhas: List<LinhaParametroIndicador>) {
        val arr = JSONArray()
        for (l in linhas) {
            arr.put(JSONObject().apply {
                put("chave", l.chave)
                put("nome", l.nome)
                put("ativo", l.ativo)
                put("periodo", l.periodo)
                put("espessura", l.espessura.toDouble())
                put("corHex", l.corHex)
            })
        }
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString("cfg_$categoriaId", arr.toString()).apply()
        if (categoriaId == "EMA") cacheEmaPeriodos = null
        if (categoriaId == "BOLL") cacheBollParam = null
    }

    // Caches curtos lidos a cada frame pelo MiniChartView/Overlay: evita SharedPreferences no onDraw.
    @Volatile private var cacheEmaPeriodos: IntArray? = null
    @Volatile private var cacheBollParam: Pair<Int, Float>? = null

    /** [EMA rápida, EMA média, EMA longa] configuradas no modal (defaults 9/21/200). */
    fun periodosEma(context: Context): IntArray {
        cacheEmaPeriodos?.let { return it }
        val linhas = obterLinhasConfiguradas(context, "EMA")
        fun p(chave: String, def: Int) = linhas.firstOrNull { it.chave == chave }?.periodo?.coerceIn(1, 500) ?: def
        val cfg = intArrayOf(p("EMA_9", 9), p("EMA_21", 21), p("EMA_200", 200))
        cacheEmaPeriodos = cfg
        return cfg
    }

    /** [período, desvio] das Bandas de Bollinger configuradas no modal (defaults 20 / 2). */
    fun parametrosBoll(context: Context): Pair<Int, Float> {
        cacheBollParam?.let { return it }
        val linhas = obterLinhasConfiguradas(context, "BOLL")
        val periodo = (linhas.firstOrNull { it.chave == "BOLL_P" }?.periodo ?: 20).coerceIn(2, 500)
        val desvio = (linhas.firstOrNull { it.chave == "BOLL_D" }?.periodo ?: 2).coerceIn(1, 10).toFloat()
        val cfg = periodo to desvio
        cacheBollParam = cfg
        return cfg
    }

    private fun sincronizarComEngines(context: Context, categoriaId: String, linhas: List<LinhaParametroIndicador>) {
        val algumAtivo = linhas.any { it.ativo }
        when (categoriaId) {
            "EMA" -> {
                val ema9 = linhas.firstOrNull { it.chave == "EMA_9" }?.ativo ?: false
                val ema21 = linhas.firstOrNull { it.chave == "EMA_21" }?.ativo ?: false
                val ema200 = linhas.firstOrNull { it.chave == "EMA_200" }?.ativo ?: false
                TradingViewProWorkspaceEngine.LISTA_INDICADORES.firstOrNull { it.id == "EMA_9" }?.ativo = ema9
                TradingViewProWorkspaceEngine.LISTA_INDICADORES.firstOrNull { it.id == "EMA_21" }?.ativo = ema21
                TradingViewProWorkspaceEngine.LISTA_INDICADORES.firstOrNull { it.id == "EMA_200" }?.ativo = ema200
                ChartProAnalyticsOverlay.mostrarEma9e21 = ema9 || ema21
            }
            "MA" -> {
                // Recria as SMAs ativas do zero (remove as anteriores do modal pelo tipo/título).
                ChartRealScriptEngine.listarScriptsAtivos(context)
                    .filter { it.tipo.equals("SMA", true) || it.titulo.startsWith("SMA(", ignoreCase = true) }
                    .forEach { ChartRealScriptEngine.removerScriptPorId(context, it.id) }
                for (l in linhas.filter { it.ativo }) {
                    ChartRealScriptEngine.compilarEAdicionarScript(
                        context,
                        "sma(${l.periodo}) ${l.corHex}",
                        espessura = l.espessura
                    )
                }
            }
            "BOLL" -> {
                TradingViewProWorkspaceEngine.LISTA_INDICADORES.firstOrNull { it.id == "BB_20" }?.ativo = algumAtivo
            }
            "VWAP" -> {
                TradingViewProWorkspaceEngine.LISTA_INDICADORES.firstOrNull { it.id == "VWAP" }?.ativo = algumAtivo
            }
            "VOL" -> {
                TradingViewProWorkspaceEngine.LISTA_INDICADORES.firstOrNull { it.id == "VOL" }?.ativo = algumAtivo
            }
            "MACD" -> {
                TradingViewProWorkspaceEngine.LISTA_INDICADORES.firstOrNull { it.id == "MACD" }?.ativo = algumAtivo
            }
            "RSI" -> {
                TradingViewProWorkspaceEngine.LISTA_INDICADORES.firstOrNull { it.id == "RSI_14" }?.ativo = algumAtivo
            }
            "LIQUIDACOES" -> {
                TradingViewProWorkspaceEngine.setLiquidacoesAtivo(algumAtivo)
            }
        }
    }

    private fun dp(context: Context, v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    private fun bgBox(context: Context, cor: Int, borda: Int, raioDp: Int = 6): GradientDrawable =
        GradientDrawable().apply {
            cornerRadius = dp(context, raioDp).toFloat()
            setColor(cor)
            setStroke(1, borda)
        }

    fun abrirModalIndicadoresMexc(context: Context, onConfirmar: () -> Unit) {
        val bgModal = Color.parseColor("#181C27")
        val bgSidebar = Color.parseColor("#121620")
        val bgInput = Color.parseColor("#232836")
        val borda = Color.parseColor("#2E3446")
        val azulConfirm = Color.parseColor("#2962FF")
        val textoPri = Color.parseColor("#EAECEF")
        val textoSec = Color.parseColor("#848E9C")

        val mainIndex = listOf(
            "MA" to "MA",
            "EMA" to "EMA",
            "BOLL" to "BOLL",
            "VWAP" to "VWAP"
        )
        val subIndex = listOf(
            "VOL" to "VOL",
            "MACD" to "MACD",
            "RSI" to "RSI",
            "LIQUIDACOES" to "Liquidações"
        )

        val todasCategorias = (mainIndex + subIndex).map { it.first }
        val estadoEmEdicao = todasCategorias.associateWith { obterLinhasConfiguradas(context, it) }.toMutableMap()
        // Sincroniza checkboxes iniciais com o estado real vivo das engines
        estadoEmEdicao["VOL"]?.forEach { it.ativo = TradingViewProWorkspaceEngine.isIndicadorAtivo("VOL") }
        estadoEmEdicao["MACD"]?.forEach { it.ativo = TradingViewProWorkspaceEngine.isIndicadorAtivo("MACD") }
        estadoEmEdicao["RSI"]?.firstOrNull { it.chave == "RSI2" }?.ativo = TradingViewProWorkspaceEngine.isIndicadorAtivo("RSI_14")
        estadoEmEdicao["BOLL"]?.forEach { it.ativo = TradingViewProWorkspaceEngine.isIndicadorAtivo("BB_20") }
        estadoEmEdicao["VWAP"]?.forEach { it.ativo = TradingViewProWorkspaceEngine.isIndicadorAtivo("VWAP") }
        estadoEmEdicao["LIQUIDACOES"]?.forEach { it.ativo = TradingViewProWorkspaceEngine.isIndicadorAtivo("LIQUIDACOES") }
        estadoEmEdicao["EMA"]?.forEach { linha ->
            linha.ativo = when (linha.chave) {
                "EMA_9" -> TradingViewProWorkspaceEngine.isIndicadorAtivo("EMA_9")
                "EMA_21" -> TradingViewProWorkspaceEngine.isIndicadorAtivo("EMA_21")
                "EMA_200" -> TradingViewProWorkspaceEngine.isIndicadorAtivo("EMA_200")
                else -> linha.ativo
            }
        }

        var categoriaSelecionada = "EMA"

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bgModal)
        }

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(context, 14), dp(context, 10), dp(context, 12), dp(context, 10))
        }
        header.addView(TextView(context).apply {
            text = "Indicadores"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textoPri)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        val btnFecharX = TextView(context).apply {
            text = "✕"
            textSize = 15f
            setTextColor(textoSec)
            setPadding(dp(context, 8), dp(context, 2), dp(context, 8), dp(context, 2))
        }
        header.addView(btnFecharX)
        root.addView(header)
        root.addView(View(context).apply {
            setBackgroundColor(borda)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
        })

        val body = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 310))
        }
        val leftScroll = ScrollView(context).apply {
            setBackgroundColor(bgSidebar)
            layoutParams = LinearLayout.LayoutParams(dp(context, 118), LinearLayout.LayoutParams.MATCH_PARENT)
        }
        val leftList = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(context, 6), 0, dp(context, 6))
        }
        leftScroll.addView(leftList)

        val rightContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
        }
        val txtTituloCategoria = TextView(context).apply {
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textoPri)
            setPadding(0, 0, 0, dp(context, 4))
        }
        val txtDescCategoria = TextView(context).apply {
            textSize = 10f
            setTextColor(textoSec)
            setPadding(0, 0, 0, dp(context, 8))
        }
        val rightScroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val linhasParametrosBox = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        rightScroll.addView(linhasParametrosBox)

        val footerBtns = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(0, dp(context, 8), 0, 0)
        }
        val btnReset = TextView(context).apply {
            text = "Reset"
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(textoPri)
            background = bgBox(context, bgInput, borda, 14)
            setPadding(dp(context, 16), dp(context, 7), dp(context, 16), dp(context, 7))
        }
        val btnConfirm = TextView(context).apply {
            text = "Confirmar"
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = bgBox(context, azulConfirm, azulConfirm, 14)
            setPadding(dp(context, 18), dp(context, 7), dp(context, 18), dp(context, 7))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(context, 8), 0, 0, 0) }
        }
        footerBtns.addView(btnReset)
        footerBtns.addView(btnConfirm)
        rightContainer.addView(txtTituloCategoria)
        rightContainer.addView(txtDescCategoria)
        rightContainer.addView(rightScroll)
        rightContainer.addView(footerBtns)
        body.addView(leftScroll)
        body.addView(View(context).apply {
            setBackgroundColor(borda)
            layoutParams = LinearLayout.LayoutParams(1, LinearLayout.LayoutParams.MATCH_PARENT)
        })
        body.addView(rightContainer)
        root.addView(body)

        fun descricaoPara(cat: String): String = when (cat) {
            "MA" -> "Média Móvel Simples (MA) suaviza a tendência de preço."
            "EMA" -> "Média Móvel Exponencial (EMA) reage rápido ao preço recente."
            "BOLL" -> "Bandas de Bollinger (20, 2) medem volatilidade e desvios."
            "VWAP" -> "Preço Médio Ponderado por Volume da sessão."
            "VOL" -> "MAVOL calcula médias móveis sobre o volume real."
            "MACD" -> "Convergência e Divergência de Médias Móveis (12, 26, 9)."
            "RSI" -> "Índice de Força Relativa (RSI 14) mede sobrecompra/sobrevenda."
            else -> "Marcas de liquidações reais ao vivo no gráfico e na barra lateral."
        }

        lateinit var renderizarTudo: () -> Unit
        renderizarTudo = {
            leftList.removeAllViews()
            fun adicionarGrupoSidebar(tituloGrupo: String, itens: List<Pair<String, String>>) {
                leftList.addView(TextView(context).apply {
                    text = tituloGrupo
                    textSize = 10f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(textoSec)
                    setPadding(dp(context, 10), dp(context, 6), dp(context, 8), dp(context, 4))
                })
                for ((catId, rotulo) in itens) {
                    val linhasCat = estadoEmEdicao[catId].orEmpty()
                    val catAtiva = linhasCat.any { it.ativo }
                    val selecionada = catId == categoriaSelecionada
                    val linhaSidebar = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setBackgroundColor(if (selecionada) bgInput else Color.TRANSPARENT)
                    }
                    // Checkbox da lateral: liga/desliga a categoria direto, sem precisar entrar nos parâmetros.
                    val chkSidebar = TextView(context).apply {
                        text = if (catAtiva) "☑" else "☐"
                        textSize = 12f
                        gravity = Gravity.CENTER
                        setTextColor(if (catAtiva) Color.WHITE else textoSec)
                        setPadding(dp(context, 10), dp(context, 8), dp(context, 6), dp(context, 8))
                        minWidth = dp(context, 30)
                        setOnClickListener {
                            val novo = !linhasCat.any { it.ativo }
                            linhasCat.forEach { it.ativo = novo }
                            renderizarTudo()
                        }
                    }
                    val rotuloSidebar = TextView(context).apply {
                        text = rotulo
                        textSize = 11f
                        typeface = if (selecionada) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                        setTextColor(if (selecionada) Color.WHITE else if (catAtiva) textoPri else textoSec)
                        setPadding(0, dp(context, 8), dp(context, 8), dp(context, 8))
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        setOnClickListener {
                            categoriaSelecionada = catId
                            renderizarTudo()
                        }
                    }
                    linhaSidebar.addView(chkSidebar)
                    linhaSidebar.addView(rotuloSidebar)
                    leftList.addView(linhaSidebar)
                }
            }
            adicionarGrupoSidebar("Main Index", mainIndex)
            adicionarGrupoSidebar("Sub Index", subIndex)

            txtTituloCategoria.text = categoriaSelecionada
            txtDescCategoria.text = descricaoPara(categoriaSelecionada)
            linhasParametrosBox.removeAllViews()
            val linhasAtuais = estadoEmEdicao[categoriaSelecionada].orEmpty()

            // Switch mestre: liga/desliga a categoria inteira com um toque (o que faltava para "ativar indicador").
            val algumAtivoNaCategoria = linhasAtuais.any { it.ativo }
            linhasParametrosBox.addView(TextView(context).apply {
                text = if (algumAtivoNaCategoria) "☑ ATIVO — toque para desativar" else "☐ INATIVO — toque para ativar"
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(if (algumAtivoNaCategoria) Color.parseColor("#04101C") else textoPri)
                background = bgBox(
                    context,
                    if (algumAtivoNaCategoria) Color.parseColor("#00E5FF") else bgInput,
                    if (algumAtivoNaCategoria) Color.parseColor("#00E5FF") else borda,
                    6
                )
                setPadding(dp(context, 10), dp(context, 8), dp(context, 10), dp(context, 8))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, 0, dp(context, 8)) }
                setOnClickListener {
                    val novo = !linhasAtuais.any { it.ativo }
                    linhasAtuais.forEach { it.ativo = novo }
                    renderizarTudo()
                }
            })

            // Só mostra os controles que realmente alteram o desenho nesta categoria.
            val categoriaTemPeriodo = categoriaSelecionada == "MA" || categoriaSelecionada == "EMA" || categoriaSelecionada == "BOLL"
            val categoriaTemEstilo = categoriaSelecionada == "MA"

            for (linha in linhasAtuais) {
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(context, 5), 0, dp(context, 5))
                }
                val chkNome = TextView(context).apply {
                    text = (if (linha.ativo) "☑ " else "☐ ") + linha.nome
                    textSize = 11f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(if (linha.ativo) textoPri else textoSec)
                    layoutParams = LinearLayout.LayoutParams(if (categoriaTemPeriodo) dp(context, 82) else LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    setOnClickListener {
                        linha.ativo = !linha.ativo
                        renderizarTudo()
                    }
                }
                row.addView(chkNome)
                if (categoriaTemPeriodo) {
                    val numBox = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        background = bgBox(context, bgInput, borda, 5)
                        setPadding(dp(context, 8), dp(context, 3), dp(context, 4), dp(context, 3))
                        layoutParams = LinearLayout.LayoutParams(0, dp(context, 30), 1f)
                    }
                    val txtVal = TextView(context).apply {
                        text = linha.periodo.toString()
                        textSize = 11f
                        typeface = Typeface.MONOSPACE
                        setTextColor(textoPri)
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    }
                    val colSetas = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER
                    }
                    val btnUp = TextView(context).apply {
                        text = "▲"
                        textSize = 7.5f
                        setTextColor(textoSec)
                        setPadding(dp(context, 4), 0, dp(context, 4), 0)
                        setOnClickListener {
                            linha.periodo = (linha.periodo + 1).coerceAtMost(500)
                            renderizarTudo()
                        }
                    }
                    val btnDown = TextView(context).apply {
                        text = "▼"
                        textSize = 7.5f
                        setTextColor(textoSec)
                        setPadding(dp(context, 4), 0, dp(context, 4), 0)
                        setOnClickListener {
                            linha.periodo = (linha.periodo - 1).coerceAtLeast(1)
                            renderizarTudo()
                        }
                    }
                    colSetas.addView(btnUp)
                    colSetas.addView(btnDown)
                    numBox.addView(txtVal)
                    numBox.addView(colSetas)
                    row.addView(numBox)
                }
                if (categoriaTemEstilo) {
                    val btnEsp = TextView(context).apply {
                        text = when {
                            linha.espessura >= 3.5f -> "━━━"
                            linha.espessura >= 2.2f -> "━━"
                            else -> "──"
                        }
                        textSize = 10f
                        gravity = Gravity.CENTER
                        setTextColor(textoPri)
                        background = bgBox(context, bgInput, borda, 5)
                        layoutParams = LinearLayout.LayoutParams(dp(context, 36), dp(context, 30)).apply {
                            setMargins(dp(context, 6), 0, dp(context, 6), 0)
                        }
                        setOnClickListener {
                            val idx = ESPESSURAS.indexOfFirst { kotlin.math.abs(it - linha.espessura) < 0.3f }
                            linha.espessura = ESPESSURAS[(idx + 1) % ESPESSURAS.size]
                            renderizarTudo()
                        }
                    }
                    val btnCor = View(context).apply {
                        background = bgBox(context, Color.parseColor(linha.corHex), Color.WHITE, 4)
                        layoutParams = LinearLayout.LayoutParams(dp(context, 22), dp(context, 22))
                        setOnClickListener {
                            val idx = PALETA_CORES.indexOfFirst { it.equals(linha.corHex, true) }
                            linha.corHex = PALETA_CORES[(idx + 1) % PALETA_CORES.size]
                            renderizarTudo()
                        }
                    }
                    row.addView(btnEsp)
                    row.addView(btnCor)
                }
                linhasParametrosBox.addView(row)
            }
        }
        renderizarTudo()

        val dialog = AlertDialog.Builder(context)
            .setView(root)
            .create()
        btnFecharX.setOnClickListener { dialog.dismiss() }
        btnReset.setOnClickListener {
            estadoEmEdicao[categoriaSelecionada] = defaultsParaCategoria(categoriaSelecionada)
            renderizarTudo()
        }
        btnConfirm.setOnClickListener {
            for ((catId, linhas) in estadoEmEdicao) {
                salvarCategoria(context, catId, linhas)
                sincronizarComEngines(context, catId, linhas)
            }
            dialog.dismiss()
            onConfirmar()
        }
        dialog.show()
        dialog.window?.setLayout(
            (context.resources.displayMetrics.widthPixels * 0.92f).toInt(),
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
    }
}
