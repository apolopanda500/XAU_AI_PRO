package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.seuprojeto.copilot.MarketData
import com.seuprojeto.copilot.MiniChartView
import com.seuprojeto.copilot.automation.engine.BrazilianTemporalChronosEngine
import kotlinx.coroutines.CoroutineScope
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

data class AtivoGridLinha(
    val simbolo: String,
    val categoria: String,
    val precoFormatado: String,
    val variacaoPct: String,
    val momentumSinal: String
)

object MercadoPro10InstitutionalBuilder {
    private var estiloVelaSelecionado = "Candles"
    private fun dp(context: Context, v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    fun construirAbaMercado10OutOf10(
        context: Context,
        chartView: MiniChartView,
        simboloFoco: String,
        timeframeInicial: String,
        ativosDinamicos: List<AtivoGridLinha>,
        scope: CoroutineScope,
        onSelecionarAtivo: (String) -> Unit,
        onTrocarTimeframe: (String) -> Unit,
        onTrocarFormato: (String) -> Unit,
        onAbrirPlataformaExterna: () -> Unit,
        onFeedbackStatus: (String) -> Unit,
        onAtualizarMercado: () -> Unit = {},
        ativosCustomSimbolos: Set<String> = emptySet(),
        onAdicionarAtivo: ((simbolo: String, categoria: String, yahoo: String) -> Unit)? = null,
        onRemoverAtivo: ((simbolo: String) -> Unit)? = null
    ): LinearLayout {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 16))
        }

        val listaUnica = ativosDinamicos.distinctBy { it.simbolo.trim().uppercase() }
        val foco = simboloFoco.ifBlank { listaUnica.firstOrNull()?.simbolo.orEmpty() }
        var timeframeSelecionado = MarketData.TIMEFRAMES.firstOrNull {
            it.id.equals(timeframeInicial, true)
        }?.rotulo ?: "1D"
        val snap = BrazilianTemporalChronosEngine.obterSnapshotTemporalAtual()
        val horaStr = snap.dataHoraFormatada.substringAfter(" ", snap.dataHoraFormatada)
        val horaInt = horaStr.substringBefore(":").toIntOrNull() ?: 12
        val sessao = when (horaInt) {
            in 10..17 -> "B3 & NY (sobreposição)"
            in 9..9 -> "Abertura B3"
            in 18..20 -> "After / NY"
            in 4..8 -> "Sessão Europeia"
            else -> "Cripto 24h / Global"
        }

        root.addView(criarTickerSessao(context, sessao, horaStr))
        root.addView(criarCardResumoMonitoramento(context, listaUnica, horaStr, onAtualizarMercado, onFeedbackStatus))

        val cardGrafico = card(context, "#2962FF")
        val txtAtivo = TextView(context).apply {
            text = "${foco.ifBlank { "ATIVO" }} · $timeframeSelecionado"
            textSize = 13f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val rowHeader = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(context, 6))
            addView(txtAtivo)
        }
        fun redesenhar() { chartView.postInvalidate(); chartView.invalidate() }
        rowHeader.addView(pill(context, "fx", Color.parseColor("#38BDF8")) {
            TradingViewProWorkspaceEngine.abrirModalIndicadoresTv(context) { redesenhar() }
        })
        rowHeader.addView(pill(context, "Script", Color.parseColor("#00E5FF")) {
            IndicatorScriptEngine.abrirEditorScript(context) { msg -> redesenhar(); onFeedbackStatus(msg) }
        })
        rowHeader.addView(pill(context, "Tema", Color.parseColor("#CBD5E1")) {
            val temas = TemaGraficoTv.values()
            val prox = temas[(temas.indexOf(TradingViewProWorkspaceEngine.temaAtual) + 1) % temas.size]
            TradingViewProWorkspaceEngine.temaAtual = prox
            redesenhar()
            onFeedbackStatus("Tema: ${prox.nome}")
        })
        rowHeader.addView(pill(context, "⛶", Color.parseColor("#00E676")) {
            ChartFullscreenAndLiveNewsAddon.abrirGraficoEmTelaCheia(
                context, chartView, txtAtivo.text.toString().substringBefore(" ·"), onTrocarTimeframe
            )
        })
        cardGrafico.addView(rowHeader)

        val tfViews = mutableListOf<TextView>()
        fun pintarTfs() {
            tfViews.forEach { tv ->
                val sel = tv.tag as? String == "selecionado"
                tv.setTextColor(if (sel) Color.WHITE else Color.parseColor("#787B86"))
                tv.background = GradientDrawable().apply {
                    cornerRadius = dp(context, 6).toFloat()
                    setColor(if (sel) Color.parseColor("#2962FF") else Color.parseColor("#131A2A"))
                }
            }
        }
        val rowTfs = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(context, 6))
        }
        for (tf in MarketData.TIMEFRAMES) {
            val selecionado = tf.rotulo.equals(timeframeSelecionado, true)
            val tv = TextView(context).apply {
                text = tf.rotulo
                textSize = 10.5f
                gravity = Gravity.CENTER
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setPadding(dp(context, 4), dp(context, 5), dp(context, 4), dp(context, 5))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    .apply { setMargins(2, 0, 2, 0) }
                tag = if (selecionado) "selecionado" else "normal"
                setOnClickListener {
                    timeframeSelecionado = tf.rotulo
                    tfViews.forEach { v -> v.tag = if (v.text.toString() == timeframeSelecionado) "selecionado" else "normal" }
                    pintarTfs()
                    txtAtivo.text = "${txtAtivo.text.toString().substringBefore(" ·").trim()} · $timeframeSelecionado"
                    onTrocarTimeframe(tf.id)
                    redesenhar()
                }
            }
            tfViews.add(tv)
            rowTfs.addView(tv)
        }
        pintarTfs()
        cardGrafico.addView(rowTfs)

        chartView.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 295)
        ).apply { setMargins(0, 0, 0, dp(context, 6)) }
        cardGrafico.addView(chartView)

        val rowTools = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(
            "Fibo" to {
                ChartProAnalyticsOverlay.mostrarFibonacciAuto = !ChartProAnalyticsOverlay.mostrarFibonacciAuto
                try { com.seuprojeto.copilot.domain.rpg.ProgressionMissionsAndPlansEngine.registrarProgressoMissaoReal(context, "D_GRAF", 1) } catch (_: Exception) {}
                redesenhar(); onFeedbackStatus(if (ChartProAnalyticsOverlay.mostrarFibonacciAuto) "Fibonacci ativado" else "Fibonacci desativado")
            },
            "EMA" to {
                ChartProAnalyticsOverlay.mostrarEma9e21 = !ChartProAnalyticsOverlay.mostrarEma9e21
                try { com.seuprojeto.copilot.domain.rpg.ProgressionMissionsAndPlansEngine.registrarProgressoMissaoReal(context, "D_GRAF", 1) } catch (_: Exception) {}
                redesenhar(); onFeedbackStatus(if (ChartProAnalyticsOverlay.mostrarEma9e21) "EMA 9/21 ativada" else "EMA 9/21 desativada")
            },
            "Vela $estiloVelaSelecionado" to {
                val formatos = listOf("Candles", "Heikin", "Area", "Barras")
                val prox = formatos[(formatos.indexOf(estiloVelaSelecionado) + 1) % formatos.size]
                estiloVelaSelecionado = prox
                onTrocarFormato(prox)
                redesenhar()
            },
            "Limpar" to {
                ChartProAnalyticsOverlay.mostrarFibonacciAuto = false
                IndicatorScriptEngine.limparTodosScripts(context)
                TradingViewProWorkspaceEngine.limparIndicadoresTv()
                redesenhar()
                onFeedbackStatus("Indicadores/overlays limpos")
            }
        ).forEach { (lbl, act) ->
            rowTools.addView(TextView(context).apply {
                text = lbl
                textSize = 10.5f
                gravity = Gravity.CENTER
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(Color.parseColor("#CBD5E1"))
                setPadding(dp(context, 4), dp(context, 6), dp(context, 4), dp(context, 6))
                background = GradientDrawable().apply {
                    cornerRadius = dp(context, 6).toFloat()
                    setColor(Color.parseColor("#131A2A"))
                    setStroke(1, Color.parseColor("#233862"))
                }
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    .apply { setMargins(2, 0, 2, 0) }
                setOnClickListener { act() }
            })
        }
        cardGrafico.addView(rowTools)
        root.addView(cardGrafico)

        root.addView(criarCardGridAtivos(context, listaUnica, txtAtivo, timeframeSelecionado, onSelecionarAtivo, ativosCustomSimbolos, onAdicionarAtivo, onRemoverAtivo, onFeedbackStatus))
        root.addView(TraderInstitutionalToolsAddon.criarCalendarioEconomicoCompacto(context, scope))
        root.addView(criarCardCompliance(context, onAbrirPlataformaExterna))
        return root
    }

    private fun criarTickerSessao(context: Context, sessao: String, horaStr: String): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 6))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 8).toFloat()
                setColor(Color.parseColor("#0A1120"))
                setStroke(1, Color.parseColor("#1E3254"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, dp(context, 8)) }
            addView(TextView(context).apply {
                text = "● $sessao"
                textSize = 10.5f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(Color.parseColor("#00E676"))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
        }
    }

    private fun criarCardResumoMonitoramento(
        context: Context,
        ativos: List<AtivoGridLinha>,
        horaStr: String,
        onAtualizarMercado: () -> Unit,
        onFeedbackStatus: (String) -> Unit
    ): LinearLayout {
        val card = card(context, "#1E3254")
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(context).apply {
            text = "Monitor de Mercado"
            textSize = 12.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        header.addView(TextView(context).apply {
            text = "Atualizar"
            textSize = 10.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.parseColor("#00E5FF"))
            setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 6))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 8).toFloat()
                setColor(Color.parseColor("#132038"))
                setStroke(1, Color.parseColor("#1E3254"))
            }
            setOnClickListener {
                onFeedbackStatus("Atualizando cotações do mercado...")
                onAtualizarMercado()
            }
        })
        card.addView(header)

        val validas = ativos.mapNotNull { a -> parsePct(a.variacaoPct)?.let { a to it } }
        val altas = validas.count { it.second > 0.0 }
        val baixas = validas.count { it.second < 0.0 }
        val neutras = (ativos.size - altas - baixas).coerceAtLeast(0)
        val melhor = validas.maxByOrNull { it.second }
        val pior = validas.minByOrNull { it.second }

        val resumo = TextView(context).apply {
            text = "Ativos: ${ativos.size} · Altas: $altas · Baixas: $baixas · Neutras: $neutras"
            textSize = 10.5f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, dp(context, 6), 0, dp(context, 8))
        }
        card.addView(resumo)

        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(metricBox(context, "Maior alta", melhor?.first?.simbolo ?: "--", melhor?.first?.variacaoPct ?: "--", "#00E676", 1f))
        row.addView(metricBox(context, "Maior baixa", pior?.first?.simbolo ?: "--", pior?.first?.variacaoPct ?: "--", "#FF5252", 1f))
        card.addView(row)
        return card
    }

    private fun criarCardGridAtivos(
        context: Context,
        listaUnica: List<AtivoGridLinha>,
        txtAtivo: TextView,
        timeframeAtual: String,
        onSelecionarAtivo: (String) -> Unit,
        ativosCustomSimbolos: Set<String>,
        onAdicionarAtivo: ((String, String, String) -> Unit)?,
        onRemoverAtivo: ((String) -> Unit)?,
        onFeedbackStatus: (String) -> Unit
    ): LinearLayout {
        val cardRobo = card(context, "#233862")
        cardRobo.addView(TextView(context).apply {
            text = "Lista de Ativos · Pesquisa & Monitoramento"
            textSize = 12.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, dp(context, 6))
        })

        val edtBusca = EditText(context).apply {
            hint = "Pesquisar ativo (símbolo ou categoria)..."
            textSize = 11f
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#64748B"))
            setSingleLine(true)
            setPadding(dp(context, 10), dp(context, 8), dp(context, 10), dp(context, 8))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 8).toFloat()
                setColor(Color.parseColor("#0A101D"))
                setStroke(1, Color.parseColor("#1E3254"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, dp(context, 8)) }
        }
        cardRobo.addView(edtBusca)

        val formAdd = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = android.view.View.GONE
            setPadding(0, 0, 0, dp(context, 8))
        }
        fun miniEdt(hint: String, peso: Float) = EditText(context).apply {
            this.hint = hint; textSize = 10.5f; setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#64748B")); setSingleLine(true)
            setPadding(dp(context, 8), dp(context, 6), dp(context, 8), dp(context, 6))
            background = GradientDrawable().apply { cornerRadius = dp(context, 6).toFloat(); setColor(Color.parseColor("#0A101D")); setStroke(1, Color.parseColor("#1E3254")) }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, peso).apply { setMargins(2, 0, 2, 0) }
        }
        val edtNovoSimbolo = miniEdt("Símbolo", 1.1f)
        val edtNovaCat = miniEdt("Categoria", 0.9f)
        val edtNovoYahoo = miniEdt("Yahoo opc.", 1.0f)
        val rowAdd1 = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        rowAdd1.addView(edtNovoSimbolo); rowAdd1.addView(edtNovaCat); rowAdd1.addView(edtNovoYahoo)
        formAdd.addView(rowAdd1)
        val btnSalvarAtivo = TextView(context).apply {
            text = "Salvar Ativo"; textSize = 11f; gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setTextColor(Color.WHITE)
            setPadding(dp(context, 8), dp(context, 8), dp(context, 8), dp(context, 8))
            background = GradientDrawable().apply { cornerRadius = dp(context, 8).toFloat(); setColor(Color.parseColor("#2962FF")) }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, dp(context, 6), 0, 0) }
        }
        formAdd.addView(btnSalvarAtivo)
        formAdd.addView(TextView(context).apply {
            text = "Catálogo: deixe Yahoo vazio. Custom: informe símbolo Yahoo (ex: PETR4.SA)."
            textSize = 9.5f; setTextColor(Color.parseColor("#64748B")); setPadding(0, dp(context, 4), 0, 0)
        })
        cardRobo.addView(formAdd)

        val rowAcoesLista = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, dp(context, 8)) }
        val btnToggleAdd = TextView(context).apply {
            text = "+ Adicionar Ativo"; textSize = 10.5f; gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setTextColor(Color.parseColor("#00E676"))
            setPadding(dp(context, 8), dp(context, 7), dp(context, 8), dp(context, 7))
            background = GradientDrawable().apply { cornerRadius = dp(context, 7).toFloat(); setColor(Color.parseColor("#132038")); setStroke(1, Color.parseColor("#00E676")) }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(0, 0, dp(context, 4), 0) }
            setOnClickListener { formAdd.visibility = if (formAdd.visibility == android.view.View.VISIBLE) android.view.View.GONE else android.view.View.VISIBLE }
        }
        val txtContagem = TextView(context).apply {
            text = "${listaUnica.size} ativos"; textSize = 10.5f; gravity = Gravity.CENTER_VERTICAL or Gravity.END
            typeface = Typeface.MONOSPACE; setTextColor(Color.parseColor("#94A3B8"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        rowAcoesLista.addView(btnToggleAdd); rowAcoesLista.addView(txtContagem)
        cardRobo.addView(rowAcoesLista)

        val rowFiltros = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, dp(context, 8)) }
        val tabela = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val filtroViews = mutableListOf<TextView>()
        val categorias = listOf("Todos") + listaUnica.map { it.categoria }.distinct()
        var categoriaAtual = "Todos"
        var buscaAtual = ""

        fun renderTabela() {
            tabela.removeAllViews()
            val header = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(context, 8), dp(context, 6), dp(context, 8), dp(context, 6))
                background = GradientDrawable().apply { setColor(Color.parseColor("#132038")); setStroke(1, Color.parseColor("#1E3254")) }
                addView(celula(context, "ATIVO", 1.0f, Gravity.START, Color.parseColor("#38BDF8")))
                addView(celula(context, "ÚLTIMO", 1.0f, Gravity.END, Color.parseColor("#38BDF8")))
                addView(celula(context, "VAR %", 0.8f, Gravity.END, Color.parseColor("#38BDF8")))
                addView(celula(context, "SINAL", 0.7f, Gravity.END, Color.parseColor("#38BDF8")))
                addView(celula(context, "Ação", 0.5f, Gravity.CENTER, Color.parseColor("#38BDF8")))
            }
            tabela.addView(header)
            val q = buscaAtual.trim().uppercase()
            val filtrados = listaUnica.filter { item ->
                (categoriaAtual == "Todos" || item.categoria.equals(categoriaAtual, true)) &&
                (q.isBlank() || item.simbolo.uppercase().contains(q) || item.categoria.uppercase().contains(q))
            }.distinctBy { it.simbolo.uppercase() }
            txtContagem.text = "${filtrados.size}/${listaUnica.size} ativos"
            if (filtrados.isEmpty()) {
                tabela.addView(TextView(context).apply {
                    text = "Nenhum ativo encontrado para o filtro/pesquisa."
                    textSize = 11f; setTextColor(Color.parseColor("#94A3B8"))
                    setPadding(dp(context, 8), dp(context, 10), dp(context, 8), dp(context, 10))
                })
                return
            }
            filtrados.forEachIndexed { idx, item ->
                val pct = parsePct(item.variacaoPct)
                val corVar = when {
                    (pct ?: 0.0) > 0.0 -> Color.parseColor("#00E676")
                    (pct ?: 0.0) < 0.0 -> Color.parseColor("#FF5252")
                    else -> Color.parseColor("#94A3B8")
                }
                val isCustom = ativosCustomSimbolos.contains(item.simbolo.uppercase())
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(context, 36)
                    setPadding(dp(context, 8), dp(context, 5), dp(context, 8), dp(context, 5))
                    background = GradientDrawable().apply { setColor(if (idx % 2 == 0) Color.parseColor("#0B1220") else Color.parseColor("#0F182B")); setStroke(1, Color.parseColor("#1E3254")) }
                    addView(celula(context, item.simbolo, 1.0f, Gravity.START, Color.WHITE))
                    addView(celula(context, item.precoFormatado, 1.0f, Gravity.END, Color.parseColor("#E2E8F0")))
                    addView(celula(context, item.variacaoPct, 0.8f, Gravity.END, corVar))
                    addView(celula(context, item.momentumSinal, 0.7f, Gravity.END, Color.parseColor("#94A3B8")))
                    setOnClickListener { txtAtivo.text = "${item.simbolo} · ${txtAtivo.text.toString().substringAfter(" · ", timeframeAtual)}"; onSelecionarAtivo(item.simbolo) }
                }
                val acao = TextView(context).apply {
                    text = if (isCustom) "X" else ">"
                    textSize = 11f; gravity = Gravity.CENTER; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                    setTextColor(if (isCustom) Color.parseColor("#FF5252") else Color.parseColor("#38BDF8"))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.5f)
                    setOnClickListener {
                        if (isCustom) onRemoverAtivo?.invoke(item.simbolo) ?: onFeedbackStatus("Remoção indisponível.")
                        else { txtAtivo.text = "${item.simbolo} · ${txtAtivo.text.toString().substringAfter(" · ", timeframeAtual)}"; onSelecionarAtivo(item.simbolo) }
                    }
                }
                row.addView(acao)
                tabela.addView(row)
            }
        }

        for (cat in categorias) {
            val tv = TextView(context).apply {
                text = cat; textSize = 10f; gravity = Gravity.CENTER
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setPadding(dp(context, 4), dp(context, 6), dp(context, 4), dp(context, 6))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(2, 0, 2, 0) }
                setOnClickListener {
                    categoriaAtual = cat
                    filtroViews.forEach { v ->
                        val s = v.text.toString() == cat
                        v.setTextColor(if (s) Color.WHITE else Color.parseColor("#94A3B8"))
                        v.background = GradientDrawable().apply { cornerRadius = dp(context, 6).toFloat(); setColor(if (s) Color.parseColor("#2962FF") else Color.parseColor("#0A101D")) }
                    }
                    renderTabela()
                }
            }
            filtroViews.add(tv); rowFiltros.addView(tv)
        }
        cardRobo.addView(rowFiltros)
        cardRobo.addView(tabela)
        filtroViews.firstOrNull()?.performClick()

        edtBusca.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { buscaAtual = s?.toString().orEmpty(); renderTabela() }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })

        btnSalvarAtivo.setOnClickListener {
            val simbolo = edtNovoSimbolo.text.toString().trim().uppercase()
            val categoria = edtNovaCat.text.toString().trim().ifBlank { "CUSTOM" }.uppercase()
            val yahoo = edtNovoYahoo.text.toString().trim()
            if (simbolo.isBlank()) { Toast.makeText(context, "Informe o símbolo.", Toast.LENGTH_SHORT).show(); return@setOnClickListener }
            if (onAdicionarAtivo == null) { onFeedbackStatus("Adição indisponível."); return@setOnClickListener }
            onAdicionarAtivo.invoke(simbolo, categoria, yahoo)
            edtNovoSimbolo.text?.clear(); edtNovaCat.text?.clear(); edtNovoYahoo.text?.clear()
            onFeedbackStatus("Ativo $simbolo adicionado.")
        }

        return cardRobo
    }

    private fun criarCardCompliance(context: Context, onAbrirPlataformaExterna: () -> Unit): LinearLayout {
        val legal = card(context, "#1E3254")
        legal.addView(TextView(context).apply {
            text = "Terminal Analítico · Conformidade"
            textSize = 11.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.parseColor("#00E676"))
        })
        legal.addView(TextView(context).apply {
            text = "Dados educacionais/analíticos. Sem recomendação de investimento e sem ordem real automática."
            textSize = 10f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, dp(context, 4), 0, dp(context, 8))
        })
        legal.addView(TextView(context).apply {
            text = "Abrir Plataforma Externa"
            textSize = 11f
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(dp(context, 8), dp(context, 8), dp(context, 8), dp(context, 8))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 8).toFloat()
                setColor(Color.parseColor("#2962FF"))
            }
            setOnClickListener { onAbrirPlataformaExterna() }
        })
        return legal
    }

    private fun parsePct(raw: String): Double? {
        val clean = raw.replace("%", "").replace(",", ".").trim()
        return clean.toDoubleOrNull()
    }

    private fun pill(context: Context, rotulo: String, cor: Int, onClick: () -> Unit) = TextView(context).apply {
        text = rotulo
        textSize = 10.5f
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        setTextColor(cor)
        setPadding(dp(context, 8), dp(context, 5), dp(context, 8), dp(context, 5))
        background = GradientDrawable().apply {
            cornerRadius = dp(context, 6).toFloat()
            setColor(Color.parseColor("#182032"))
            setStroke(1, Color.parseColor("#2A3958"))
        }
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(dp(context, 4), 0, 0, 0) }
        setOnClickListener { onClick() }
    }

    private fun metricBox(context: Context, k: String, v: String, pct: String, cor: String, peso: Float): LinearLayout {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 8), dp(context, 6), dp(context, 8), dp(context, 6))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 8).toFloat()
                setColor(tema.bgInput())
                setStroke(1, tema.borderCard())
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, peso).apply { setMargins(2, 0, 2, 0) }
            addView(TextView(context).apply { text = k; textSize = 9.5f; setTextColor(tema.textSecondary()) })
            addView(TextView(context).apply { text = v; textSize = 11.5f; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setTextColor(tema.textPrimary()) })
            addView(TextView(context).apply { text = pct; textSize = 10.5f; typeface = Typeface.MONOSPACE; setTextColor(Color.parseColor(cor)) })
        }
    }

    private fun celula(context: Context, texto: String, peso: Float, gravidade: Int, cor: Int) =
        TextView(context).apply {
            text = texto
            textSize = 10.5f
            gravity = gravidade
            setTextColor(cor)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, peso)
        }

    private fun card(context: Context, borda: String) = LinearLayout(context).apply {
        val temaCard = AppGlobalThemeEngine.obterTemaAtual(context)
        orientation = LinearLayout.VERTICAL
        setPadding(dp(context, 10), dp(context, 9), dp(context, 10), dp(context, 9))
        background = GradientDrawable().apply {
            cornerRadius = dp(context, 12).toFloat()
            setColor(temaCard.bgCard())
            setStroke(dp(context, 2), Color.parseColor(borda))
        }
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(0, 0, 0, dp(context, 8)) }
    }
}
