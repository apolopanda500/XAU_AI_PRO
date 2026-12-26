package com.seuprojeto.copilot.ui.design

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.seuprojeto.copilot.MiniChartView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class EventoMacro3Em1(
    val horaRj: String,
    val dataIso: String,
    val ehHojeRj: Boolean,
    val moeda: String,
    val impacto: String,
    val titulo: String,
    val atual: String,
    val previsao: String,
    val anterior: String
)

object Mercado3Em1MasterSuiteBuilder {

    private const val PREFS_MERCADO = "copilot_prefs"
    private const val KEY_ATIVO_SELECIONADO = "mercado_ativo_selecionado"

    private var timeframeAtual = "15m"
    private var formatoAtual = "Candles"
    private var categoriaAtivoAtual = "Todos"
    private var termoBuscaAtivo = ""

    private val moedasSelecionadas = mutableSetOf("USD", "EUR", "GBP", "JPY", "BRL")
    private var impactoSelecionado = "TODOS"
    private var apenasHojeCalendario = false

    private fun dp(context: Context, v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    fun obterAtivoSelecionado(context: Context, fallback: String = ""): String {
        val salvo = context.getSharedPreferences(PREFS_MERCADO, Context.MODE_PRIVATE)
            .getString(KEY_ATIVO_SELECIONADO, "")?.trim().orEmpty()
        return if (salvo.isNotEmpty()) salvo else fallback
    }

    fun salvarAtivoSelecionado(context: Context, simbolo: String) {
        val limpo = simbolo.trim().uppercase()
        if (limpo.isNotEmpty()) {
            context.getSharedPreferences(PREFS_MERCADO, Context.MODE_PRIVATE)
                .edit().putString(KEY_ATIVO_SELECIONADO, limpo).apply()
        }
    }

    fun construirAbaMercado3Em1(
        context: Context,
        scope: CoroutineScope,
        chartView: MiniChartView,
        ativosDinamicos: List<AtivoGridLinha>,
        ativosCustomSimbolos: Set<String>,
        simboloFocado: String,
        timeframeInicial: String,
        onSelecionarAtivo: (String) -> Unit,
        onAdicionarAtivo: (String, String, String) -> Unit,
        onRemoverAtivo: (String) -> Unit,
        onTrocarTimeframe: (String) -> Unit,
        onTrocarFormato: (String) -> Unit,
        onAtualizarMercado: () -> Unit,
        onFeedbackStatus: (String) -> Unit
    ): LinearLayout {
        if (timeframeInicial.isNotBlank()) timeframeAtual = timeframeInicial

        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 16))
        }

        val listaUnica = ativosDinamicos.distinctBy { it.simbolo.trim().uppercase() }
        val simboloInicial = obterAtivoSelecionado(context, simboloFocado.ifBlank { listaUnica.firstOrNull()?.simbolo.orEmpty() })
        val ativoAtual = listaUnica.firstOrNull { it.simbolo.equals(simboloInicial, true) } ?: listaUnica.firstOrNull()
        if (ativoAtual != null) salvarAtivoSelecionado(context, ativoAtual.simbolo)

        // ===== 1) SUPERGRÁFICO (HUB ÚNICO DE INDICADORES) =====
        val cardGrafico = criarCard(context, "#2962FF")
        val rowHead = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(context, 6))
        }
        val txtTituloAtivo = TextView(context).apply {
            val s0 = ativoAtual?.simbolo ?: "ATIVO"
            val p0 = ativoAtual?.precoFormatado.orEmpty()
            text = "$s0 · $timeframeAtual  $p0".trim()
            textSize = 12.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(tema.textPrimary())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        fun pill(rotulo: String, cor: Int, onClick: () -> Unit): TextView = TextView(context).apply {
            text = rotulo; textSize = 10f; maxLines = 1
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            AppGlobalThemeEngine.estilizarBotaoPadrao(context, this, AppGlobalThemeEngine.EstiloBotaoApp.SECUNDARIO)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { setMargins(dp(context, 4), 0, 0, 0) }
            setOnClickListener { onClick() }
        }
        rowHead.addView(txtTituloAtivo)
        rowHead.addView(pill("Indicadores", Color.parseColor("#38BDF8")) {
            abrirHubIndicadores(context, chartView, onTrocarFormato)
        })
        rowHead.addView(pill("Script", Color.parseColor("#00E5FF")) {
            IndicatorScriptEngine.abrirEditorScript(context) { msg -> chartView.postInvalidate(); onFeedbackStatus(msg) }
        })
        rowHead.addView(pill("Tema", Color.parseColor("#CBD5E1")) {
            val temas = TemaGraficoTv.values()
            TradingViewProWorkspaceEngine.temaAtual = temas[(temas.indexOf(TradingViewProWorkspaceEngine.temaAtual) + 1) % temas.size]
            chartView.postInvalidate()
        })
        rowHead.addView(pill("⛶", Color.parseColor("#00E676")) {
            val simb = obterAtivoSelecionado(context, txtTituloAtivo.text.toString().substringBefore(" ·").trim())
            ChartFullscreenAndLiveNewsAddon.abrirGraficoEmTelaCheia(context, chartView, simb, onTrocarTimeframe)
        })
        cardGrafico.addView(rowHead)

        val rowTfs = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, dp(context, 6)) }
        val tfBtns = mutableListOf<TextView>()
        fun pintarTfs() {
            tfBtns.forEach { tv ->
                val sel = tv.text.toString() == timeframeAtual
                AppGlobalThemeEngine.estilizarBotaoPadrao(
                    context,
                    tv,
                    if (sel) AppGlobalThemeEngine.EstiloBotaoApp.ATIVO_SELECIONADO
                    else AppGlobalThemeEngine.EstiloBotaoApp.SECUNDARIO
                )
            }
        }
        for (tf in listOf("1m", "5m", "15m", "1H", "4H", "1D", "1S")) {
            val tv = TextView(context).apply {
                text = tf; textSize = 10.5f; gravity = Gravity.CENTER; maxLines = 1
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setPadding(dp(context, 4), dp(context, 5), dp(context, 4), dp(context, 5))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(2, 0, 2, 0) }
                setOnClickListener { timeframeAtual = tf; pintarTfs(); onTrocarTimeframe(tf); chartView.postInvalidate() }
            }
            tfBtns.add(tv); rowTfs.addView(tv)
        }
        pintarTfs()
        cardGrafico.addView(rowTfs)
        val chartFrame = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 10), dp(context, 8), dp(context, 10), dp(context, 8))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.parseColor("#0B1220"))
                cornerRadius = dp(context, 10).toFloat()
                setStroke(dp(context, 1), Color.parseColor("#2A3F66"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(context, 4), dp(context, 6), dp(context, 4), dp(context, 12)) }
        }
        chartView.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 320))
        chartView.setBackgroundColor(Color.parseColor("#0B1220"))
        chartFrame.addView(chartView)
        // Gutter explícito abaixo do gráfico para rolar a página sem disputar gesto com o gráfico.
        val gutterAbaixo = android.view.View(context).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 18))
            setBackgroundColor(Color.TRANSPARENT)
        }
        cardGrafico.addView(chartFrame)
        cardGrafico.addView(gutterAbaixo)

        // ===== Camadas Ativas no Gráfico (nada escondido: indicador, script, desenho) =====
        val painelCamadas = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(context, 4), 0, 0)
        }
        fun atualizarCamadasVisiveis() {
            painelCamadas.removeAllViews()
            val temaAtual = AppGlobalThemeEngine.obterTemaAtual(context)
            val simbAtual = obterAtivoSelecionado(context, simboloInicial)
            val inds = TradingViewProWorkspaceEngine.LISTA_INDICADORES
                .filter { it.ativo }
                .map { it.id to "Indicador: ${it.nome}" }
            val fibo = if (ChartProAnalyticsOverlay.mostrarFibonacciAuto) listOf("FIBO" to "Indicador: Fibonacci Auto") else emptyList()
            val scs = ChartRealScriptEngine.listarScriptsAtivos(context)
                .map { "SC:${it.id}" to "Script: ${it.titulo}" }
            val scsMemoria = IndicatorScriptEngine.scriptsAtivos
                .filter { sc ->
                    sc.tipoLinha !in setOf("EMA", "SMA", "BB", "LINHA_FIXA")
                }
                .mapIndexed { idx, d -> "IM:$idx" to "Script: ${d.nome}" }
            val des = ChartInteractiveDrawingToolsEngine.listarEstudosDoAtivo(simbAtual)
                .mapIndexed { idx, d -> "DR:$idx" to "Desenho: ${d.tipo.name}" }
            val todos = inds + fibo + scs + scsMemoria + des

            painelCamadas.addView(TextView(context).apply {
                text = "Camadas ativas no gráfico"
                textSize = 11f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(temaAtual.textPrimary())
                setPadding(0, 0, 0, dp(context, 4))
            })

            if (todos.isEmpty()) {
                painelCamadas.addView(TextView(context).apply {
                    text = "Camadas ativas: nenhuma (toque em Indicadores ou Script acima)"
                    textSize = 10f
                    setTextColor(temaAtual.textSecondary())
                })
                return
            }
            val scrollCamadas = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
            val rowCamadas = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            for ((chave, rotulo) in todos) {
                val chip = TextView(context).apply {
                    text = "$rotulo  ✕"
                    textSize = 10f
                    AppGlobalThemeEngine.estilizarBotaoPadrao(context, this, AppGlobalThemeEngine.EstiloBotaoApp.SECUNDARIO)
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, dp(context, 4), 0) }
                    setOnClickListener {
                        when {
                            chave.startsWith("SC:") -> IndicatorScriptEngine.removerScriptUnificadaPorId(context, chave.removePrefix("SC:"))
                            chave.startsWith("DR:") -> ChartInteractiveDrawingToolsEngine.removerEstudo(simbAtual, chave.removePrefix("DR:").toIntOrNull() ?: -1)
                            chave == "FIBO" -> ChartProAnalyticsOverlay.mostrarFibonacciAuto = false
                            chave == "FIBO_AUTO" -> ChartProAnalyticsOverlay.mostrarFibonacciAuto = false
                            chave.startsWith("IM:") -> {
                                val idx = chave.removePrefix("IM:").toIntOrNull() ?: -1
                                // Índice no IM filtra; re-renderiza do filtro real sem afetar ChartReal.
                                val memoria = IndicatorScriptEngine.scriptsAtivos.filter { sc ->
                                    sc.tipoLinha !in setOf("EMA", "SMA", "BB", "LINHA_FIXA")
                                }
                                val alvo = memoria.getOrNull(idx)
                                if (alvo != null) {
                                    val realIdx = IndicatorScriptEngine.scriptsAtivos.indexOfFirst { it === alvo }
                                    if (realIdx >= 0) IndicatorScriptEngine.removerScript(realIdx)
                                }
                            }
                            else -> setInd(chave, false)
                        }
                        chartView.postInvalidate()
                        atualizarCamadasVisiveis()
                    }
                }
                rowCamadas.addView(chip)
            }
            scrollCamadas.addView(rowCamadas)
            painelCamadas.addView(scrollCamadas)
        }
        atualizarCamadasVisiveis()
        cardGrafico.addView(painelCamadas)

        root.addView(cardGrafico)

        // ===== 2) WATCHLIST DINÂMICA =====
        val cardAtivos = criarCard(context, "#233862")
        val rowHeadAtivos = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, dp(context, 6)) }
        val txtContagem = TextView(context).apply {
            text = "ATIVOS (${listaUnica.size})"; textSize = 11.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setTextColor(tema.textPrimary())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnAdd = TextView(context).apply {
            text = "+ Ativo"; textSize = 10f; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.parseColor("#04101C"))
            setPadding(dp(context, 10), dp(context, 5), dp(context, 10), dp(context, 5))
            background = GradientDrawable().apply { cornerRadius = dp(context, 6).toFloat(); setColor(Color.parseColor("#00E676")) }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { setMargins(0, 0, dp(context, 6), 0) }
            setOnClickListener { abrirModalAdicionarAtivo(context, onAdicionarAtivo) }
        }
        val btnSync = TextView(context).apply {
            text = "Atualizar"; textSize = 10f; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.parseColor("#00E5FF"))
            setPadding(dp(context, 10), dp(context, 5), dp(context, 10), dp(context, 5))
            background = GradientDrawable().apply { cornerRadius = dp(context, 6).toFloat(); setColor(Color.parseColor("#132238")); setStroke(1, Color.parseColor("#254E7A")) }
            setOnClickListener { onAtualizarMercado() }
        }
        rowHeadAtivos.addView(txtContagem); rowHeadAtivos.addView(btnAdd); rowHeadAtivos.addView(btnSync)
        cardAtivos.addView(rowHeadAtivos)

        val edtBusca = EditText(context).apply {
            hint = "Pesquisar símbolo ou categoria..."; textSize = 11f
            setTextColor(tema.textPrimary()); setHintTextColor(tema.textSecondary())
            setPadding(dp(context, 10), dp(context, 7), dp(context, 10), dp(context, 7))
            background = GradientDrawable().apply { cornerRadius = dp(context, 7).toFloat(); setColor(tema.bgInput()); setStroke(1, tema.borderCard()) }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { setMargins(0, 0, 0, dp(context, 6)) }
        }
        cardAtivos.addView(edtBusca)

        val categorias = (listOf("Todos") + listaUnica.map { it.categoria.uppercase() }.distinct())
        val scrollCats = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false; setPadding(0, 0, 0, dp(context, 6)) }
        val rowCats = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val catBtns = mutableListOf<TextView>()
        val grade = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 8).toFloat()
                setColor(tema.bgInput())
                setStroke(1, tema.borderCard())
            }
            setPadding(dp(context, 4), dp(context, 4), dp(context, 4), dp(context, 4))
        }

        fun renderizarPlanilha() {
            grade.removeAllViews()
            grade.addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(context, 8), dp(context, 5), dp(context, 8), dp(context, 5))
                background = GradientDrawable().apply { setColor(Color.parseColor("#132038")); setStroke(1, Color.parseColor("#1E3254")) }
                addView(celula(context, "ATIVO", 1.15f, Gravity.START, Color.parseColor("#38BDF8"), bold = true))
                addView(celula(context, "ÚLTIMO", 1.05f, Gravity.END, Color.parseColor("#38BDF8"), bold = true))
                addView(celula(context, "VAR %", 0.90f, Gravity.END, Color.parseColor("#38BDF8"), bold = true))
                addView(celula(context, "SINAL", 0.90f, Gravity.END, Color.parseColor("#38BDF8"), bold = true))
            })
            val ativoSel = obterAtivoSelecionado(context, simboloInicial)
            val filtrados = listaUnica.filter { item ->
                val okCat = categoriaAtivoAtual.equals("Todos", true) || item.categoria.equals(categoriaAtivoAtual, true)
                val okBusca = termoBuscaAtivo.isBlank() || item.simbolo.contains(termoBuscaAtivo, true) || item.categoria.contains(termoBuscaAtivo, true)
                okCat && okBusca
            }
            txtContagem.text = "ATIVOS (${filtrados.size}/${listaUnica.size})"
            if (filtrados.isEmpty()) {
                grade.addView(TextView(context).apply {
                    text = "Nenhum ativo encontrado."; textSize = 10.5f; setTextColor(Color.parseColor("#94A3B8"))
                    setPadding(dp(context, 8), dp(context, 8), dp(context, 8), dp(context, 8))
                })
                return
            }
            filtrados.forEachIndexed { idx, item ->
                val sel = item.simbolo.equals(ativoSel, true)
                val v = item.variacaoPct.replace("%", "").replace(",", ".").trim().toDoubleOrNull() ?: 0.0
                val corVar = when { item.variacaoPct == "--" -> Color.parseColor("#94A3B8"); v > 0 -> Color.parseColor("#00E676"); v < 0 -> Color.parseColor("#FF5252"); else -> Color.parseColor("#94A3B8") }
                val ehCustom = ativosCustomSimbolos.contains(item.simbolo.uppercase())
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(context, 34)
                    setPadding(dp(context, 8), dp(context, 4), dp(context, 8), dp(context, 4))
                    background = GradientDrawable().apply {
                        setColor(when { sel -> Color.parseColor("#13284A"); idx % 2 == 0 -> Color.parseColor("#0B1220"); else -> Color.parseColor("#0F182B") })
                        setStroke(1, if (sel) Color.parseColor("#00E5FF") else Color.parseColor("#1E3254"))
                    }
                    addView(celula(context, item.simbolo, 1.15f, Gravity.START, if (sel) tema.accent() else tema.textPrimary(), bold = true))
                    addView(celula(context, item.precoFormatado, 1.05f, Gravity.END, Color.parseColor("#E2E8F0"), mono = true))
                    addView(celula(context, item.variacaoPct, 0.90f, Gravity.END, corVar, mono = true, bold = true))
                    if (ehCustom) {
                        addView(TextView(context).apply {
                            text = "✕"; textSize = 11f; gravity = Gravity.END
                            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                            setTextColor(Color.parseColor("#FF5252"))
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.90f)
                            setOnClickListener { onRemoverAtivo(item.simbolo) }
                        })
                    } else {
                        addView(celula(context, item.momentumSinal, 0.90f, Gravity.END, Color.parseColor("#38BDF8"), bold = true))
                    }
                    setOnClickListener {
                        salvarAtivoSelecionado(context, item.simbolo)
                        txtTituloAtivo.text = "${item.simbolo} · $timeframeAtual  ${item.precoFormatado}".trim()
                        renderizarPlanilha()
                        onSelecionarAtivo(item.simbolo)
                    }
                }
                grade.addView(row)
            }
        }

        for (cat in categorias) {
            val tv = TextView(context).apply {
                text = cat; textSize = 9.5f; gravity = Gravity.CENTER; maxLines = 1
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setPadding(dp(context, 10), dp(context, 5), dp(context, 10), dp(context, 5))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { setMargins(0, 0, dp(context, 4), 0) }
                setOnClickListener {
                    categoriaAtivoAtual = cat
                    catBtns.forEach { b ->
                        val s = b.text.toString().equals(categoriaAtivoAtual, true)
                        AppGlobalThemeEngine.estilizarBotaoPadrao(
                            context,
                            b,
                            if (s) AppGlobalThemeEngine.EstiloBotaoApp.ATIVO_SELECIONADO
                            else AppGlobalThemeEngine.EstiloBotaoApp.SECUNDARIO
                        )
                    }
                    renderizarPlanilha()
                }
            }
            catBtns.add(tv); rowCats.addView(tv)
            AppGlobalThemeEngine.estilizarBotaoPadrao(context, tv, AppGlobalThemeEngine.EstiloBotaoApp.SECUNDARIO)
        }
        scrollCats.addView(rowCats)
        catBtns.firstOrNull { it.text.toString().equals(categoriaAtivoAtual, true) }?.performClick() ?: catBtns.firstOrNull()?.performClick()
        edtBusca.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { termoBuscaAtivo = s?.toString()?.trim().orEmpty(); renderizarPlanilha() }
            override fun afterTextChanged(s: Editable?) {}
        })
        cardAtivos.addView(scrollCats); cardAtivos.addView(grade)
        root.addView(cardAtivos)

        // ===== 3) RADAR DE LIQUIDAÇÕES REAL (Binance Futures) abaixo da Watchlist =====
        root.addView(
            com.seuprojeto.copilot.automation.engine.RealtimeLiquidationRadarEngine
                .criarCardRadarLiquidacoesAoVivo(context)
        )

        // ===== 3) CALENDÁRIO ECONÔMICO (RJ EXATO) + NOTÍCIAS =====
        root.addView(criarCalendarioCard(context, scope))
        root.addView(ChartFullscreenAndLiveNewsAddon.criarCardNoticiasTempoReal(context, scope))

        // Rodapé discreto, sem texto técnico verboso
        root.addView(TextView(context).apply {
            text = "Dados informativos · Sem ordens reais"
            textSize = 9.5f
            setTextColor(Color.parseColor("#64748B"))
            gravity = Gravity.CENTER
            setPadding(0, dp(context, 4), 0, 0)
        })
        return root
    }

    private fun abrirHubIndicadores(
        context: Context,
        chartView: MiniChartView,
        onTrocarFormato: (String) -> Unit,
        onCamadasAtualizadas: () -> Unit = {}
    ) {
        fun ativo(id: String) = TradingViewProWorkspaceEngine.LISTA_INDICADORES.find { it.id == id }?.ativo == true
        val opcoes = arrayOf(
            "EMA 9/21: ${if (ativo("EMA_9") || ativo("EMA_21")) "ATIVO" else "OFF"}",
            "EMA 200: ${if (ativo("EMA_200")) "ATIVO" else "OFF"}",
            "Bollinger BB 20: ${if (ativo("BB_20")) "ATIVO" else "OFF"}",
            "VWAP: ${if (ativo("VWAP")) "ATIVO" else "OFF"}",
            "Volume: ${if (ativo("VOL")) "ATIVO" else "OFF"}",
            "Fibonacci Auto: ${if (ChartProAnalyticsOverlay.mostrarFibonacciAuto) "ATIVO" else "OFF"}",
            "Estilo: $formatoAtual (próximo)",
            "Limpar estudos"
        )
        AlertDialog.Builder(context).setTitle("Indicadores & Ferramentas").setItems(opcoes) { _, which ->
            when (which) {
                0 -> { val novo = !(ativo("EMA_9") || ativo("EMA_21")); setInd("EMA_9", novo); setInd("EMA_21", novo); ChartProAnalyticsOverlay.mostrarEma9e21 = novo }
                1 -> setInd("EMA_200", !ativo("EMA_200"))
                2 -> setInd("BB_20", !ativo("BB_20"))
                3 -> setInd("VWAP", !ativo("VWAP"))
                4 -> setInd("VOL", !ativo("VOL"))
                5 -> ChartProAnalyticsOverlay.mostrarFibonacciAuto = !ChartProAnalyticsOverlay.mostrarFibonacciAuto
                6 -> { val fmts = listOf("Candles", "Heikin", "Área", "Barras"); formatoAtual = fmts[(fmts.indexOf(formatoAtual) + 1) % fmts.size]; onTrocarFormato(formatoAtual) }
                7 -> { listOf("EMA_9","EMA_21","EMA_200","BB_20","VWAP","VOL","LIQUIDACOES").forEach { setInd(it, false) }; ChartProAnalyticsOverlay.mostrarEma9e21 = false; ChartProAnalyticsOverlay.mostrarFibonacciAuto = false; com.seuprojeto.copilot.automation.engine.RealtimeLiquidationRadarEngine.exibirMarcasNoGrafico = false; runCatching { IndicatorScriptEngine.limparTodosScripts(context) } }
            }
            chartView.postInvalidate()
            onCamadasAtualizadas()
        }.setNegativeButton("Fechar", null).show()
    }

    private fun setInd(id: String, on: Boolean) {
        TradingViewProWorkspaceEngine.LISTA_INDICADORES.find { it.id == id }?.ativo = on
    }

    private fun abrirModalAdicionarAtivo(context: Context, onAdicionarAtivo: (String, String, String) -> Unit) {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(context, 16), dp(context, 10), dp(context, 16), dp(context, 6)) }
        val edtS = EditText(context).apply { hint = "Símbolo (ex: SOLUSD, PETR4)"; setTextColor(tema.textPrimary()); setHintTextColor(tema.textSecondary()) }
        val edtC = EditText(context).apply { hint = "Categoria (ex: CRIPTO, AÇÕES, FOREX)"; setTextColor(tema.textPrimary()); setHintTextColor(tema.textSecondary()) }
        val edtY = EditText(context).apply { hint = "Ticker Yahoo opcional (ex: SOL-USD)"; setTextColor(tema.textPrimary()); setHintTextColor(tema.textSecondary()) }
        box.addView(edtS); box.addView(edtC); box.addView(edtY)
        AlertDialog.Builder(context).setTitle("Adicionar Ativo").setView(box)
            .setPositiveButton("Salvar") { _, _ ->
                val s = edtS.text.toString().trim().uppercase()
                val c = edtC.text.toString().trim().uppercase().ifBlank { "CUSTOM" }
                val y = edtY.text.toString().trim()
                if (s.isNotEmpty()) { salvarAtivoSelecionado(context, s); onAdicionarAtivo(s, c, y) }
            }.setNegativeButton("Cancelar", null).show()
    }

    private fun criarCalendarioCard(context: Context, scope: CoroutineScope): LinearLayout {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val card = criarCard(context, "#1E3254")
        val rowHeader = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, dp(context, 3)) }
        val txtStatus = TextView(context).apply { text = "CALENDÁRIO ECONÔMICO"; textSize = 10.5f; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setTextColor(tema.textPrimary()); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
        val btnHoje = TextView(context).apply { text = "Semana"; textSize = 9f; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setTextColor(Color.parseColor("#00E5FF")); setPadding(dp(context, 6), dp(context, 3), dp(context, 6), dp(context, 3)); background = GradientDrawable().apply { cornerRadius = dp(context, 6).toFloat(); setColor(Color.parseColor("#132238")) } }
        val btnImp = TextView(context).apply { text = "Imp: TODOS"; textSize = 9f; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setTextColor(Color.parseColor("#FF9100")); setPadding(dp(context, 6), dp(context, 3), dp(context, 6), dp(context, 3)); background = GradientDrawable().apply { cornerRadius = dp(context, 6).toFloat(); setColor(tema.bgInput()); setStroke(1, tema.borderCard()) }; layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(dp(context, 4), 0, 0, 0) } }
        rowHeader.addView(txtStatus); rowHeader.addView(btnHoje); rowHeader.addView(btnImp); card.addView(rowHeader)

        val scrollMoedas = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false; setPadding(0, 0, 0, dp(context, 3)) }
        val rowMoedas = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val todasMoedasBase = listOf("USD", "EUR", "GBP", "JPY", "BRL", "AUD", "CAD", "CHF", "NZD", "CNY", "INR", "MXN", "ZAR", "TRY", "XAU")
        val lista = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        var eventosCache = emptyList<EventoMacro3Em1>()

        fun renderizar() {
            lista.removeAllViews()
            lista.addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL; setPadding(dp(context, 4), dp(context, 3), dp(context, 4), dp(context, 3))
                background = GradientDrawable().apply { setColor(Color.parseColor("#132038")); setStroke(1, Color.parseColor("#1E3254")) }
                addView(celula(context, "DIA / HORA (RJ)", 0.95f, Gravity.START, Color.parseColor("#38BDF8"), bold = true))
                addView(celula(context, "MOEDA", 0.45f, Gravity.CENTER, Color.parseColor("#38BDF8"), bold = true))
                addView(celula(context, "EVENTO", 1.70f, Gravity.START, Color.parseColor("#38BDF8"), bold = true))
                addView(celula(context, "IMP", 0.45f, Gravity.END, Color.parseColor("#38BDF8"), bold = true))
            })
            val filtrados = eventosCache.filter { ev ->
                (moedasSelecionadas.isEmpty() || moedasSelecionadas.contains(ev.moeda)) &&
                    (impactoSelecionado == "TODOS" || ev.impacto == impactoSelecionado) &&
                    (!apenasHojeCalendario || ev.ehHojeRj)
            }.take(15)
            txtStatus.text = "CALENDÁRIO (${filtrados.size})"
            if (filtrados.isEmpty()) {
                lista.addView(TextView(context).apply { text = "Nenhum evento para os filtros."; textSize = 10.5f; setTextColor(Color.parseColor("#94A3B8")); setPadding(dp(context, 8), dp(context, 8), dp(context, 8), dp(context, 8)) }); return
            }
            filtrados.forEachIndexed { idx, ev ->
                val corImp = when (ev.impacto) { "ALTO" -> Color.parseColor("#FF5252"); "MEDIO" -> Color.parseColor("#FF9100"); else -> Color.parseColor("#38BDF8") }
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(context, 6), dp(context, 5), dp(context, 6), dp(context, 5))
                    background = GradientDrawable().apply { setColor(if (idx % 2 == 0) Color.parseColor("#0B1220") else Color.parseColor("#0F182B")); setStroke(1, Color.parseColor("#1E3254")) }
                }
                row.addView(celula(context, ev.horaRj, 0.95f, Gravity.START, if (ev.ehHojeRj) Color.parseColor("#00E676") else Color.parseColor("#94A3B8"), mono = true, bold = ev.ehHojeRj))
                row.addView(celula(context, ev.moeda, 0.45f, Gravity.CENTER, tema.textPrimary(), bold = true))
                val colEv = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.70f) }
                colEv.addView(TextView(context).apply { text = ev.titulo; textSize = 10.5f; setTextColor(Color.parseColor("#E2E8F0")); maxLines = 2 })
                if (ev.atual != "-" || ev.previsao != "-" || ev.anterior != "-") colEv.addView(TextView(context).apply { text = "At: ${ev.atual} · Pr: ${ev.previsao} · An: ${ev.anterior}"; textSize = 9.5f; typeface = Typeface.MONOSPACE; setTextColor(Color.parseColor("#38BDF8")) })
                row.addView(colEv)
                row.addView(celula(context, ev.impacto, 0.45f, Gravity.END, corImp, bold = true))
                lista.addView(row)
            }
        }

        /** Recria os chips de moedas incluindo TODOS os países presentes no feed (dinâmico). */
        fun renderMoedas() {
            rowMoedas.removeAllViews()
            val doFeed = eventosCache.map { it.moeda }.filter { it.isNotBlank() }.distinct()
            val todas = (todasMoedasBase + doFeed).distinct()
            for (m in todas) {
                val tv = TextView(context).apply { text = m; textSize = 9.5f; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setPadding(dp(context, 6), dp(context, 3), dp(context, 6), dp(context, 3)); layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, dp(context, 4), 0) } }
                fun pintar() { val ativa = moedasSelecionadas.contains(m); tv.setTextColor(if (ativa) Color.parseColor("#04101C") else Color.parseColor("#94A3B8")); tv.background = GradientDrawable().apply { cornerRadius = dp(context, 6).toFloat(); setColor(if (ativa) Color.parseColor("#00E5FF") else Color.parseColor("#0A101D")); setStroke(1, if (ativa) Color.parseColor("#00E5FF") else Color.parseColor("#1E3254")) } }
                pintar(); tv.setOnClickListener { if (moedasSelecionadas.contains(m)) moedasSelecionadas.remove(m) else moedasSelecionadas.add(m); pintar(); renderizar() }
                rowMoedas.addView(tv)
            }
        }
        renderMoedas()
        scrollMoedas.addView(rowMoedas); card.addView(scrollMoedas)
        btnHoje.setOnClickListener { apenasHojeCalendario = !apenasHojeCalendario; btnHoje.text = if (apenasHojeCalendario) "Hoje" else "Semana"; renderizar() }
        btnImp.setOnClickListener { impactoSelecionado = when (impactoSelecionado) { "TODOS" -> "ALTO"; "ALTO" -> "MEDIO"; else -> "TODOS" }; btnImp.text = "Imp: $impactoSelecionado"; renderizar() }
        card.addView(lista)
        scope.launch(Dispatchers.IO) { eventosCache = buscarFeedMacroReal(); withContext(Dispatchers.Main) { renderMoedas(); renderizar() } }
        return card
    }

    private fun buscarFeedMacroReal(): List<EventoMacro3Em1> {
        val out = mutableListOf<Pair<Long, EventoMacro3Em1>>()
        val tzRj = TimeZone.getTimeZone("America/Sao_Paulo")
        val localePt = Locale("pt", "BR")
        val fmtKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tzRj }
        val fmtDia = SimpleDateFormat("EEE dd/MM", localePt).apply { timeZone = tzRj }
        val fmtHora = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = tzRj }
        val hoje = fmtKey.format(Date())
        try {
            val conn = (URL("https://nfs.faireconomy.media/ff_calendar_thisweek.json").openConnection() as HttpURLConnection).apply {
                setRequestProperty("User-Agent", "CopilotUltra3D/12.4"); connectTimeout = 8000; readTimeout = 10000
            }
            if (conn.responseCode == 200) {
                val arr = JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val title = obj.optString("title", "").trim()
                    if (title.isEmpty()) continue
                    val impPt = when { obj.optString("impact", "").lowercase().contains("high") -> "ALTO"; obj.optString("impact", "").lowercase().contains("medium") -> "MEDIO"; else -> "BAIXO" }
                    val dateIso = obj.optString("date", "")
                    val parsed = parseIso(dateIso)
                    val ts = parsed?.time ?: Long.MAX_VALUE
                    val ehHoje = parsed?.let { fmtKey.format(it) == hoje } ?: false
                    val diaHora = if (parsed != null) {
                        val dia = if (ehHoje) "HOJE" else fmtDia.format(parsed).replace(".", "").replaceFirstChar { c -> c.uppercase() }
                        "$dia · ${fmtHora.format(parsed)}"
                    } else dateIso.take(16).replace("T", " ")
                    // 07/12/2026 - Calendário em português: títulos do feed (Forex Factory etc.)
                    // são traduzidos automaticamente para pt-BR antes de criar o evento.
                    val titlePt = com.seuprojeto.copilot.automation.engine.AutoLanguageDetectorAndTranslator
                        .traduzirAutomaticamenteParaPtBr(title)
                    out.add(ts to EventoMacro3Em1(diaHora, dateIso, ehHoje, obj.optString("country", "USD").uppercase(), impPt, titlePt, obj.optString("actual", "-").ifBlank { "-" }, obj.optString("forecast", "-").ifBlank { "-" }, obj.optString("previous", "-").ifBlank { "-" }))
                }
            }
        } catch (_: Exception) {}
        out.sortBy { it.first }
        return out.map { it.second }
    }

    private fun parseIso(dateIso: String): Date? {
        for (f in listOf("yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd'T'HH:mm:ssZ", "yyyy-MM-dd'T'HH:mm:ss'Z'")) {
            try {
                val sdf = SimpleDateFormat(f, Locale.US)
                if (f.endsWith("'Z'")) sdf.timeZone = TimeZone.getTimeZone("UTC")
                sdf.parse(dateIso)?.let { return it }
            } catch (_: Exception) {}
        }
        return null
    }

    private fun criarCard(context: Context, corBordaHex: String): LinearLayout = LinearLayout(context).apply {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        orientation = LinearLayout.VERTICAL
        setPadding(dp(context, 10), dp(context, 9), dp(context, 10), dp(context, 9))
        background = GradientDrawable().apply {
            cornerRadius = dp(context, 12).toFloat()
            setColor(tema.bgCard())
            setStroke(dp(context, 2), tema.borderCard())
        }
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, 0, dp(context, 8)) }
    }

    private fun celula(context: Context, txt: String, peso: Float, grav: Int, cor: Int, mono: Boolean = false, bold: Boolean = false): TextView = TextView(context).apply {
        text = txt; textSize = 10f; gravity = grav; setTextColor(cor)
        typeface = when { mono && bold -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD); mono -> Typeface.MONOSPACE; bold -> Typeface.create("sans-serif-medium", Typeface.BOLD); else -> Typeface.DEFAULT }
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, peso)
    }
}
