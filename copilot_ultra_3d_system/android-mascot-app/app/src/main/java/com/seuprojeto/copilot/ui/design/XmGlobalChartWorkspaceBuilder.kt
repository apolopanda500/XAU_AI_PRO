package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import com.seuprojeto.copilot.MiniChartView

/**
 * Workspace estilo XM Global (barra superior única + dock lateral retrátil +
 * HUD compacto VENDER/COMPRAR), adaptado às APIs reais do projeto
 * ([FerramentaEstudoGrafico], [ChartInteractiveDrawingToolsEngine]).
 * Ativa o cabeçalho compacto de 1 linha do [MiniChartView].
 */
object XmGlobalChartWorkspaceBuilder {

    private fun dp(context: Context, v: Int): Int =
        (v * context.resources.displayMetrics.density).toInt()

    private fun bgCard(cor: Int, borda: Int, raioDp: Int = 6, context: Context): GradientDrawable =
        GradientDrawable().apply {
            cornerRadius = dp(context, raioDp).toFloat()
            setColor(cor)
            setStroke(1, borda)
        }

    fun criarWorkspaceXmGlobal(
        context: Context,
        chartView: MiniChartView,
        simboloAtual: String,
        timeframeAtual: String,
        onSelecionarTimeframe: (String) -> Unit,
        onAbrirIndicadores: () -> Unit,
        onOrdemRapida: (isCompra: Boolean) -> Unit,
        onAbrirCopilot: () -> Unit = {},
        onTrocarSimbolo: (String) -> Unit = {},
        onAlternarTelaCheia: () -> Unit
    ): LinearLayout {
        chartView.modoCabecalhoCompactoXm = true
        val corFundoBarra = Color.parseColor("#131722")
        val corPainel = Color.parseColor("#1E222D")
        val corBorda = Color.parseColor("#2A2E39")
        val corTexto = Color.parseColor("#D1D4DC")
        val corSub = Color.parseColor("#787B86")
        val corAtivo = Color.parseColor("#2962FF")

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(corFundoBarra)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
        }

        // 1. Barra superior única ocupando 100% da largura: controles roláveis à esquerda,
        //    🤖 Copilot + ⛶ Minimizar fixos na extrema direita (zero vão vazio ao lado).
        val topBarContainer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(corFundoBarra)
            setPadding(dp(context, 8), 0, dp(context, 8), 0)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(context, 36)
            )
        }
        val topBarScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.MATCH_PARENT,
                1f
            )
        }
        val topBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        fun divisorVertical(): View = View(context).apply {
            setBackgroundColor(corBorda)
            layoutParams = LinearLayout.LayoutParams(1, dp(context, 18)).apply {
                setMargins(dp(context, 6), 0, dp(context, 6), 0)
            }
        }

        fun botaoToolbar(texto: String, destaque: Boolean = false, onClick: (View) -> Unit): TextView =
            TextView(context).apply {
                text = texto
                textSize = 11f
                typeface = Typeface.create("sans-serif", if (destaque) Typeface.BOLD else 0)
                setTextColor(if (destaque) Color.WHITE else corTexto)
                gravity = Gravity.CENTER
                maxLines = 1
                setPadding(dp(context, 7), dp(context, 4), dp(context, 7), dp(context, 4))
                if (destaque) background = bgCard(corAtivo, corAtivo, 5, context)
                setOnClickListener { onClick(it) }
            }

        var txtPrecoVender: TextView? = null
        var txtPrecoComprar: TextView? = null

        val txtAtivo = TextView(context).apply {
            text = "$simboloAtual ▾"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(dp(context, 4), 0, dp(context, 4), 0)
        }
        // Seletor de ativo dentro da tela cheia (troca carrega velas reais do novo símbolo).
        txtAtivo.setOnClickListener {
            val simbolos = com.seuprojeto.copilot.MarketData.UNIVERSO.values.flatten().map { it.first }.distinct()
            android.app.AlertDialog.Builder(context)
                .setTitle("Ativo")
                .setItems(simbolos.toTypedArray()) { _, idx ->
                    txtAtivo.text = "${simbolos[idx]} ▾"
                    // HUD volta a "--" até o primeiro tick/candle do novo ativo (sem preço velho).
                    txtPrecoVender?.text = "--"
                    txtPrecoComprar?.text = "--"
                    onTrocarSimbolo(simbolos[idx])
                }
                .setNegativeButton("Fechar", null)
                .show()
        }
        topBar.addView(txtAtivo)
        topBar.addView(divisorVertical())

        lateinit var btnTf: TextView
        btnTf = botaoToolbar("$timeframeAtual ▾") { anchor ->
            mostrarPopoverTimeframes(context, anchor, timeframeAtual) { novoTf ->
                btnTf.text = "$novoTf ▾"
                onSelecionarTimeframe(novoTf)
            }
        }
        topBar.addView(btnTf)
        topBar.addView(divisorVertical())

        val btnEstiloVela = botaoToolbar("🕯") {
            val atual = TradingViewProFeaturesEngine.formatoAtual
            TradingViewProFeaturesEngine.formatoAtual = when (atual) {
                FormatoGraficoTv.CANDLES -> FormatoGraficoTv.BARRAS_OHLC
                FormatoGraficoTv.BARRAS_OHLC -> FormatoGraficoTv.AREA_LINHA
                else -> FormatoGraficoTv.CANDLES
            }
            chartView.invalidate()
        }
        topBar.addView(btnEstiloVela)
        topBar.addView(divisorVertical())

        topBar.addView(botaoToolbar("ƒx Indicadores") {
            MexcIndicatorsProModalBuilder.abrirModalIndicadoresMexc(context) {
                chartView.invalidarCacheCalorLateral()
                chartView.postInvalidate(); chartView.invalidate()
            }
        })
        topBar.addView(divisorVertical())

        // Botão Display ▾ (estilo MEXC Futures: Posições, TP/SL, Countdown, Calor, Liquidações)
        topBar.addView(botaoToolbar("👁 Display ▾") { anchor ->
            mostrarPopoverDisplayMexc(context, anchor, chartView)
        })
        topBar.addView(divisorVertical())

        // Botão Reset Rápido (escala AUTO + câmera de volta ao ao vivo)
        topBar.addView(botaoToolbar("⟲ Reset") {
            chartView.resetarParaTempoRealTradingView()
        })
        topBar.addView(divisorVertical())

        // Botão Snapshot (captura o gráfico e abre a folha de compartilhamento)
        topBar.addView(botaoToolbar("📷") {
            capturarECompartilharSnapshot(context, chartView)
        })
        topBar.addView(divisorVertical())

        topBarScroll.addView(topBar)
        topBarContainer.addView(topBarScroll)

        // Mascote in-chart (flutuante) — criado aqui para o botão fixo poder acioná-lo.
        val mascoteFs = com.seuprojeto.copilot.ChartMascotAiCompanion(context, chartView).apply {
            visibility = android.view.View.GONE
            posicionarNoCanto(direita = true)
        }

        // Bloco direito fixo (fora do scroll): sempre visível, encostado na borda direita.
        topBarContainer.addView(divisorVertical())
        topBarContainer.addView(botaoToolbar("🤖 IA") { mascoteFs.alternarVisibilidade() })
        topBarContainer.addView(View(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(context, 4), 1)
        })
        topBarContainer.addView(botaoToolbar("🤖 Copilot") { onAbrirCopilot() })
        topBarContainer.addView(View(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(context, 4), 1)
        })
        topBarContainer.addView(botaoToolbar("⤢ Minimizar", destaque = true) { onAlternarTelaCheia() })
        root.addView(topBarContainer)
        root.addView(View(context).apply {
            setBackgroundColor(corBorda)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
        })

        // 2. Corpo: dock lateral esquerdo + gráfico central
        val bodyContainer = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        // removeView seguro: na tela cheia o mesmo chartView pode vir de outro container.
        (chartView.parent as? android.view.ViewGroup)?.removeView(chartView)
        val chartHostFs = FrameLayout(context).apply {
            // FrameLayout ignora peso: altura 0 colapsava o gráfico na tela cheia.
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        chartHostFs.addView(chartView, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
        // Mascote dentro do gráfico também na Tela Cheia (arrastável, não bloqueia gestos).
        chartHostFs.addView(mascoteFs)
        bodyContainer.addView(chartHostFs)

        val hudOrdens = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(context, 44), dp(context, 30), 0, 0) // respeita dock + cabeçalho compacto (24dp)
        }

        fun criarCaixaOrdem(titulo: String, corBg: Int, isCompra: Boolean): LinearLayout =
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = bgCard(corBg, corBg, 4, context)
                setPadding(dp(context, 10), dp(context, 3), dp(context, 10), dp(context, 3))
                addView(TextView(context).apply {
                    text = titulo
                    textSize = 9.5f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(Color.WHITE)
                })
                val txtPreco = TextView(context).apply {
                    text = "--"
                    textSize = 9.5f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(Color.WHITE)
                    maxLines = 1
                }
                addView(txtPreco)
                if (isCompra) txtPrecoComprar = txtPreco else txtPrecoVender = txtPreco
                setOnClickListener { onOrdemRapida(isCompra) }
            }

        hudOrdens.addView(criarCaixaOrdem("VENDER", Color.parseColor("#D32F2F"), isCompra = false))
        hudOrdens.addView(View(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(context, 6), 1)
        })
        hudOrdens.addView(criarCaixaOrdem("COMPRAR", Color.parseColor("#00897B"), isCompra = true))
        bodyContainer.addView(hudOrdens, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ))

        // Bid/Ask ao vivo dentro das caixas VENDER/COMPRAR, tick a tick (encadeia o listener anterior).
        val prevListener = chartView.onPrecoAoVivoListener
        chartView.onPrecoAoVivoListener = { preco, varPct ->
            prevListener?.invoke(preco, varPct)
            if (preco.isFinite() && preco > 0.0) {
                val spread = (preco * 0.0002).coerceAtLeast(if (preco >= 100.0) 0.10 else 0.0002)
                val fmt = if (preco >= 100.0) "%,.2f" else "%.4f"
                txtPrecoVender?.text = String.format(java.util.Locale.US, fmt, preco - spread * 0.5)
                txtPrecoComprar?.text = String.format(java.util.Locale.US, fmt, preco + spread * 0.5)
            }
        }

        // 3. Dock lateral esquerdo retrátil (36dp)
        val dockWrapper = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(corFundoBarra)
            layoutParams = FrameLayout.LayoutParams(
                dp(context, 38),
                FrameLayout.LayoutParams.MATCH_PARENT,
                Gravity.START
            )
        }
        val dockScroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val dockLista = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(context, 6), 0, dp(context, 6))
        }
        val botoesDock = mutableListOf<TextView>()
        fun atualizarSelecaoDock(selecionado: TextView?) {
            for (b in botoesDock) {
                val ativo = b === selecionado
                b.background = if (ativo) bgCard(corAtivo, corAtivo, 5, context) else null
                b.setTextColor(if (ativo) Color.WHITE else corTexto)
            }
        }
        fun itemDock(icone: String, desc: String, onClick: (TextView) -> Unit): TextView {
            val tv = TextView(context).apply {
                text = icone
                textSize = 14f
                gravity = Gravity.CENTER
                contentDescription = desc
                setTextColor(corTexto)
                layoutParams = LinearLayout.LayoutParams(dp(context, 30), dp(context, 30)).apply {
                    setMargins(0, dp(context, 3), 0, dp(context, 3))
                }
                setOnClickListener { onClick(this) }
            }
            botoesDock.add(tv)
            return tv
        }

        val btnCursor = itemDock("↖", "Navegar") { btn ->
            ChartInteractiveDrawingToolsEngine.selecionarFerramenta(FerramentaEstudoGrafico.NAVEGAR)
            atualizarSelecaoDock(btn)
            chartView.invalidate()
        }
        atualizarSelecaoDock(btnCursor)
        dockLista.addView(btnCursor)

        dockLista.addView(itemDock("✛", "Régua de Medição") { btn ->
            ChartInteractiveDrawingToolsEngine.selecionarFerramenta(FerramentaEstudoGrafico.REGUA)
            atualizarSelecaoDock(btn)
        })

        dockLista.addView(itemDock("💬", "Callout de Texto") { btn ->
            ChartInteractiveDrawingToolsEngine.selecionarFerramenta(FerramentaEstudoGrafico.TEXTO_CALLOUT)
            atualizarSelecaoDock(btn)
        })

        dockLista.addView(itemDock("╱", "Linhas & Vetores") { btn ->
            mostrarPopoverCategoria(
                context = context,
                anchor = btn,
                titulo = "LINHAS & VETORES",
                opcoes = listOf(
                    "╱  Linha de Tendência" to FerramentaEstudoGrafico.LINHA_TENDENCIA,
                    "↗  Raio Estendido" to FerramentaEstudoGrafico.RAIO_TENDENCIA,
                    "⇔  Linha Estendida" to FerramentaEstudoGrafico.LINHA_ESTENDIDA,
                    "ℹ  Linha de Informação" to FerramentaEstudoGrafico.LINHA_INFO,
                    "∠  Ângulo de Tendência" to FerramentaEstudoGrafico.ANGULO_TENDENCIA,
                    "—  Linha Horizontal" to FerramentaEstudoGrafico.LINHA_HORIZONTAL,
                    "→  Raio Horizontal" to FerramentaEstudoGrafico.RAIO_HORIZONTAL,
                    "|  Linha Vertical" to FerramentaEstudoGrafico.LINHA_VERTICAL,
                    "✛  Cruz de Posição" to FerramentaEstudoGrafico.CRUZ_POSICAO,
                    "➤  Seta de Direção" to FerramentaEstudoGrafico.SETA_DIRECAO
                )
            ) { tipo ->
                ChartInteractiveDrawingToolsEngine.selecionarFerramenta(tipo)
                atualizarSelecaoDock(btn)
            }
        })

        dockLista.addView(itemDock("☰", "Fibonacci & Volume") { btn ->
            mostrarPopoverCategoria(
                context = context,
                anchor = btn,
                titulo = "FIBONACCI & VOLUME",
                opcoes = listOf(
                    "☰  Retração Fibonacci" to FerramentaEstudoGrafico.FIBONACCI,
                    "↗  Extensão Fibonacci 3P" to FerramentaEstudoGrafico.FIB_EXTENSAO,
                    "◢  Leque de Fibonacci" to FerramentaEstudoGrafico.FIB_FAN,
                    "∠  Leque de Gann" to FerramentaEstudoGrafico.GANN_FAN,
                    "∿  VWAP Ancorado" to FerramentaEstudoGrafico.VWAP_ANCORADO
                )
            ) { tipo ->
                ChartInteractiveDrawingToolsEngine.selecionarFerramenta(tipo)
                atualizarSelecaoDock(btn)
            }
        })

        dockLista.addView(itemDock("▭", "Smart Money & Canais") { btn ->
            mostrarPopoverCategoria(
                context = context,
                anchor = btn,
                titulo = "SMART MONEY & CANAIS",
                opcoes = listOf(
                    "▭  Order Block / FVG 50%" to FerramentaEstudoGrafico.SMC_ORDER_BLOCK,
                    "▭  Zona Oferta/Demanda" to FerramentaEstudoGrafico.RETANGULO_ZONA,
                    "▦  Faixa de Preço e Tempo" to FerramentaEstudoGrafico.FAIXA_PRECO_TEMPO,
                    "▥  Canal Paralelo" to FerramentaEstudoGrafico.CANAL_PARALELO,
                    "≣  Canal de Regressão" to FerramentaEstudoGrafico.CANAL_REGRESSAO,
                    "Ψ  Garfo de Andrews" to FerramentaEstudoGrafico.PITCHFORK_ANDREWS,
                    "Ψ  Garfo de Schiff" to FerramentaEstudoGrafico.PITCHFORK_SCHIFF
                )
            ) { tipo ->
                ChartInteractiveDrawingToolsEngine.selecionarFerramenta(tipo)
                atualizarSelecaoDock(btn)
            }
        })

        dockLista.addView(itemDock("∿", "Ondas & Harmônicos") { btn ->
            mostrarPopoverCategoria(
                context = context,
                anchor = btn,
                titulo = "ONDAS & HARMÔNICOS",
                opcoes = listOf(
                    "∿  Ondas de Elliott (0-5)" to FerramentaEstudoGrafico.ONDAS_ELLIOTT,
                    "◇  Padrão Harmônico XABCD" to FerramentaEstudoGrafico.PADRAO_XABCD
                )
            ) { tipo ->
                ChartInteractiveDrawingToolsEngine.selecionarFerramenta(tipo)
                atualizarSelecaoDock(btn)
            }
        })

        dockLista.addView(itemDock("⇅", "Posição Compra/Venda") { btn ->
            mostrarPopoverCategoria(
                context = context,
                anchor = btn,
                titulo = "PROJEÇÃO DE ORDEM",
                opcoes = listOf(
                    "▲  Posição Comprada (Long)" to FerramentaEstudoGrafico.POSICAO_LONG,
                    "▼  Posição Vendida (Short)" to FerramentaEstudoGrafico.POSICAO_SHORT
                )
            ) { tipo ->
                ChartInteractiveDrawingToolsEngine.selecionarFerramenta(tipo)
                atualizarSelecaoDock(btn)
            }
        })

        dockLista.addView(View(context).apply {
            setBackgroundColor(corBorda)
            layoutParams = LinearLayout.LayoutParams(dp(context, 22), 1).apply {
                setMargins(0, dp(context, 6), 0, dp(context, 6))
            }
        })

        lateinit var btnIma: TextView
        btnIma = itemDock("🧲", "Imã Magnético OHLC") {
            ChartInteractiveDrawingToolsEngine.snapMagneticoAtivo =
                !ChartInteractiveDrawingToolsEngine.snapMagneticoAtivo
            val ativo = ChartInteractiveDrawingToolsEngine.snapMagneticoAtivo
            btnIma.background = if (ativo) bgCard(corAtivo, corAtivo, 5, context) else null
        }
        if (ChartInteractiveDrawingToolsEngine.snapMagneticoAtivo) {
            btnIma.background = bgCard(corAtivo, corAtivo, 5, context)
        }
        dockLista.addView(btnIma)

        dockLista.addView(itemDock("🗑", "Excluir Estudo") {
            if (!ChartInteractiveDrawingToolsEngine.excluirEstudoSelecionado()) {
                ChartInteractiveDrawingToolsEngine.limparEstudosDoSimbolo(simboloAtual)
            }
            ChartInteractiveDrawingToolsEngine.selecionarFerramenta(FerramentaEstudoGrafico.NAVEGAR)
            atualizarSelecaoDock(btnCursor)
            chartView.invalidate()
        })

        dockScroll.addView(dockLista)
        dockWrapper.addView(dockScroll)
        bodyContainer.addView(dockWrapper)

        val btnToggleDock = TextView(context).apply {
            text = "◀"
            textSize = 10f
            gravity = Gravity.CENTER
            setTextColor(corSub)
            background = bgCard(corPainel, corBorda, 4, context)
            setPadding(dp(context, 6), dp(context, 4), dp(context, 6), dp(context, 4))
            setOnClickListener {
                val visivel = dockWrapper.visibility == View.VISIBLE
                dockWrapper.visibility = if (visivel) View.GONE else View.VISIBLE
                hudOrdens.setPadding(dp(context, if (visivel) 10 else 44), dp(context, 30), 0, 0)
                text = if (visivel) "▶" else "◀"
            }
        }
        bodyContainer.addView(btnToggleDock, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.START
        ).apply { setMargins(dp(context, 4), 0, 0, dp(context, 22)) })

        root.addView(bodyContainer)
        return root
    }

    private fun mostrarPopoverTimeframes(
        context: Context,
        anchor: View,
        tfAtual: String,
        onEscolher: (String) -> Unit
    ) {
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = bgCard(Color.parseColor("#1E222D"), Color.parseColor("#2A2E39"), 6, context)
            setPadding(0, dp(context, 6), 0, dp(context, 6))
        }
        val grupos = listOf(
            "MINUTOS" to listOf("1m" to "1 minuto", "5m" to "5 minutos", "10m" to "10 minutos", "15m" to "15 minutos", "30m" to "30 minutos"),
            "HORAS" to listOf("1H" to "1 hora", "2H" to "2 horas", "4H" to "4 horas", "12H" to "12 horas"),
            "DIAS" to listOf("1D" to "1 dia", "1Sem" to "1 semana", "1Mês" to "1 mês")
        )
        var popup: PopupWindow? = null
        for ((tituloGrupo, itens) in grupos) {
            container.addView(TextView(context).apply {
                text = tituloGrupo
                textSize = 9f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor("#787B86"))
                setPadding(dp(context, 12), dp(context, 6), dp(context, 12), dp(context, 3))
            })
            for ((codigo, rotulo) in itens) {
                val selecionado = codigo.equals(tfAtual, ignoreCase = true)
                container.addView(TextView(context).apply {
                    text = rotulo
                    textSize = 11.5f
                    typeface = if (selecionado) Typeface.DEFAULT_BOLD else Typeface.SANS_SERIF
                    setTextColor(if (selecionado) Color.parseColor("#131722") else Color.parseColor("#D1D4DC"))
                    setBackgroundColor(if (selecionado) Color.WHITE else Color.TRANSPARENT)
                    setPadding(dp(context, 12), dp(context, 6), dp(context, 16), dp(context, 6))
                    setOnClickListener {
                        popup?.dismiss()
                        onEscolher(codigo)
                    }
                })
            }
        }
        popup = PopupWindow(container, dp(context, 150), LinearLayout.LayoutParams.WRAP_CONTENT, true).apply {
            elevation = dp(context, 8).toFloat()
            showAsDropDown(anchor, 0, dp(context, 4))
        }
    }

    private fun mostrarPopoverCategoria(
        context: Context,
        anchor: View,
        titulo: String,
        opcoes: List<Pair<String, FerramentaEstudoGrafico>>,
        onSelecionar: (FerramentaEstudoGrafico) -> Unit
    ) {
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = bgCard(Color.parseColor("#1E222D"), Color.parseColor("#2A2E39"), 6, context)
            setPadding(0, dp(context, 6), 0, dp(context, 6))
        }
        container.addView(TextView(context).apply {
            text = titulo
            textSize = 9f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#787B86"))
            setPadding(dp(context, 12), dp(context, 4), dp(context, 12), dp(context, 4))
        })
        var popup: PopupWindow? = null
        for ((rotulo, tipo) in opcoes) {
            container.addView(TextView(context).apply {
                text = rotulo
                textSize = 11.5f
                setTextColor(Color.parseColor("#D1D4DC"))
                setPadding(dp(context, 12), dp(context, 7), dp(context, 16), dp(context, 7))
                setOnClickListener {
                    popup?.dismiss()
                    onSelecionar(tipo)
                }
            })
        }
        popup = PopupWindow(container, dp(context, 210), LinearLayout.LayoutParams.WRAP_CONTENT, true).apply {
            elevation = dp(context, 8).toFloat()
            showAsDropDown(anchor, dp(context, 40), -anchor.height)
        }
    }

    /** Popover 👁 Display ▾ estilo MEXC: Posições, TP/SL, Countdown, Calor e Liquidações. */
    private fun mostrarPopoverDisplayMexc(
        context: Context,
        anchor: View,
        chartView: MiniChartView,
        onEstadoMudou: () -> Unit = {}
    ) {
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = bgCard(Color.parseColor("#1E222D"), Color.parseColor("#2A2E39"), 6, context)
            setPadding(0, dp(context, 6), 0, dp(context, 6))
        }

        data class ItemDisplay(val rotulo: String, val get: () -> Boolean, val set: (Boolean) -> Unit)

        val itens = listOf(
            ItemDisplay(
                "Posições Abertas",
                { ChartInteractiveOrderLinesEngine.mostrarPosicoes },
                { ChartInteractiveOrderLinesEngine.mostrarPosicoes = it }
            ),
            ItemDisplay(
                "TP / SL Arrastável",
                { ChartInteractiveOrderLinesEngine.mostrarTpSl },
                { ChartInteractiveOrderLinesEngine.mostrarTpSl = it }
            ),
            ItemDisplay(
                "Countdown da Vela",
                { ChartInteractiveOrderLinesEngine.mostrarCountdownVela },
                { ChartInteractiveOrderLinesEngine.mostrarCountdownVela = it }
            ),
            ItemDisplay(
                "Calor Lateral",
                { chartView.mostrarCalorLateral },
                { ativo ->
                    chartView.mostrarCalorLateral = ativo
                    chartView.invalidarCacheCalorLateral()
                    chartView.postInvalidate(); chartView.invalidate()
                }
            ),
            ItemDisplay(
                "Liquidações no Gráfico",
                { TradingViewProWorkspaceEngine.isIndicadorAtivo("LIQUIDACOES") },
                { ativo ->
                    TradingViewProWorkspaceEngine.setLiquidacoesAtivo(ativo)
                    chartView.invalidarCacheCalorLateral()
                    chartView.postInvalidate(); chartView.invalidate()
                }
            )
        )

        lateinit var renderItens: () -> Unit
        renderItens = {
            container.removeAllViews()
            for (item in itens) {
                val ligado = item.get()
                container.addView(TextView(context).apply {
                    text = (if (ligado) "☑  " else "☐  ") + item.rotulo
                    textSize = 11.5f
                    setTextColor(if (ligado) Color.WHITE else Color.parseColor("#787B86"))
                    setPadding(dp(context, 12), dp(context, 7), dp(context, 16), dp(context, 7))
                    setOnClickListener {
                        item.set(!ligado)
                        renderItens()
                        onEstadoMudou()
                        chartView.invalidate()
                    }
                })
            }
        }
        renderItens()

        PopupWindow(container, dp(context, 200), LinearLayout.LayoutParams.WRAP_CONTENT, true).apply {
            elevation = dp(context, 8).toFloat()
            showAsDropDown(anchor, 0, dp(context, 4))
        }
    }

    /** Snapshot do gráfico (cacheDir/snapshots via FileProvider) + folha de compartilhamento. */
    private fun capturarECompartilharSnapshot(context: Context, chartView: MiniChartView) {
        runCatching {
            val w = chartView.width
            val h = chartView.height
            if (w <= 0 || h <= 0) return
            val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(bmp)
            chartView.draw(c)
            val pasta = java.io.File(context.cacheDir, "snapshots").apply { mkdirs() }
            val arq = java.io.File(pasta, "chart_${System.currentTimeMillis()}.png")
            arq.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            val uri = androidx.core.content.FileProvider.getUriForFile(
                context, "${context.packageName}.fileprovider", arq
            )
            val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(android.content.Intent.EXTRA_STREAM, uri)
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(
                android.content.Intent.createChooser(intent, "Compartilhar snapshot")
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
