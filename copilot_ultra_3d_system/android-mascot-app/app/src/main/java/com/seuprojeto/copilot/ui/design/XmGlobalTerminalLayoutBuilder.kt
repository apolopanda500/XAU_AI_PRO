package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import com.seuprojeto.copilot.MiniChartView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

data class EstadoContaXm(
    val tipoConta: String = "Demo",
    val saldo: Double = 10833.25,
    val pnlAberto: Double = -112.26,
    val ordensAbertas: Int = 2,
    val margemUsada: Double = 77.32,
    val nivelMargemPct: Double = 154319.80
)

/**
 * Terminal completo estilo XM Global (header da conta + toolbar + dock +
 * gráfico + boleta lateral + rodapé), adaptado às APIs reais do projeto.
 * A execução de ordens é SOMENTE via callback [onExecutarOrdem] do chamador —
 * este builder nunca envia ordens por conta própria.
 */
object XmGlobalTerminalLayoutBuilder {

    private val COR_BG_APP = Color.parseColor("#0F131A")
    private val COR_BG_BARRA = Color.parseColor("#131722")
    private val COR_BG_PAINEL = Color.parseColor("#1E222D")
    private val COR_BG_INPUT = Color.parseColor("#2A2E39")
    private val COR_BORDA = Color.parseColor("#2A2E39")
    private val COR_TEXTO = Color.parseColor("#D1D4DC")
    private val COR_SUBTEXTO = Color.parseColor("#787B86")
    private val COR_AZUL_XM = Color.parseColor("#2962FF")
    private val COR_VERDE_COMPRA = Color.parseColor("#089981")
    private val COR_VERMELHO_VENDA = Color.parseColor("#F23645")
    private val COR_LARANJA_DEMO = Color.parseColor("#F59E0B")

    private fun dp(context: Context, v: Int): Int =
        (v * context.resources.displayMetrics.density).toInt()

    private fun box(context: Context, corFundo: Int, corBorda: Int = corFundo, raioDp: Int = 5): GradientDrawable =
        GradientDrawable().apply {
            cornerRadius = dp(context, raioDp).toFloat()
            setColor(corFundo)
            setStroke(1, corBorda)
        }

    fun construirTerminalCompleto(
        context: Context,
        chartView: MiniChartView,
        simboloInicial: String = "BTCUSD",
        timeframeInicial: String = "5m",
        precoBidInicial: Double = 47072.65,
        precoAskInicial: Double = 47112.65,
        estadoConta: EstadoContaXm = EstadoContaXm(),
        onTrocarTimeframe: (String) -> Unit,
        onTrocarRangeRapido: (String) -> Unit,
        onExecutarOrdem: (isCompra: Boolean, quantidade: Double, isLotes: Boolean, precoLimite: Double?, usarTpSl: Boolean) -> Unit,
        onAlternarTelaCheia: () -> Unit
    ): LinearLayout {
        chartView.modoCabecalhoCompactoXm = true
        var tfAtual = timeframeInicial
        var qtdOrdem = 1.0
        var modoLotes = false
        var bidAtual = precoBidInicial
        var askAtual = precoAskInicial
        val spreadFixo = (precoAskInicial - precoBidInicial).coerceAtLeast(0.0)

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(COR_BG_APP)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
        }

        // CAMADA 1: header da conta e do ativo
        val headerConta = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(COR_BG_BARRA)
            setPadding(dp(context, 10), dp(context, 4), dp(context, 10), dp(context, 4))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 38))
        }
        headerConta.addView(TextView(context).apply {
            text = "XM"
            textSize = 15f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, 0, dp(context, 10), 0)
        })
        val pillConta = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = box(context, COR_BG_PAINEL, COR_BORDA, 6)
            setPadding(dp(context, 8), dp(context, 3), dp(context, 8), dp(context, 3))
        }
        pillConta.addView(TextView(context).apply {
            text = estadoConta.tipoConta
            textSize = 9.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.BLACK)
            background = box(context, COR_LARANJA_DEMO, COR_LARANJA_DEMO, 4)
            setPadding(dp(context, 5), dp(context, 1), dp(context, 5), dp(context, 1))
        })
        pillConta.addView(TextView(context).apply {
            val sinal = if (estadoConta.pnlAberto >= 0) "+" else ""
            text = String.format(Locale.US, "  $%,.2f  %s$%.2f ▾", estadoConta.saldo, sinal, estadoConta.pnlAberto)
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        })
        headerConta.addView(pillConta)

        val ativoBox = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(context, 12), 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        ativoBox.addView(TextView(context).apply {
            text = simboloInicial
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        })
        if (estadoConta.ordensAbertas > 0) {
            ativoBox.addView(TextView(context).apply {
                text = String.format(Locale.US, "  %d  $%.2f", estadoConta.ordensAbertas, estadoConta.pnlAberto)
                textSize = 10f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (estadoConta.pnlAberto >= 0) COR_VERDE_COMPRA else COR_VERMELHO_VENDA)
                background = box(context, COR_BG_PAINEL, COR_BORDA, 10)
                setPadding(dp(context, 7), dp(context, 2), dp(context, 7), dp(context, 2))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(dp(context, 8), 0, 0, 0) }
            })
        }
        headerConta.addView(ativoBox)

        headerConta.addView(TextView(context).apply {
            text = "⛶"
            textSize = 14f
            setTextColor(COR_TEXTO)
            setPadding(dp(context, 8), dp(context, 4), dp(context, 8), dp(context, 4))
            setOnClickListener { onAlternarTelaCheia() }
        })

        lateinit var painelOrdemDireito: LinearLayout
        val btnNegociacao = TextView(context).apply {
            text = "Negociação"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#131722"))
            background = box(context, Color.WHITE, Color.WHITE, 5)
            setPadding(dp(context, 10), dp(context, 5), dp(context, 10), dp(context, 5))
            setOnClickListener {
                painelOrdemDireito.visibility =
                    if (painelOrdemDireito.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            }
        }
        headerConta.addView(btnNegociacao)
        root.addView(headerConta)
        root.addView(View(context).apply {
            setBackgroundColor(COR_BORDA)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
        })

        // CAMADA 2: toolbar do gráfico
        val toolbarScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            setBackgroundColor(COR_BG_BARRA)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 34))
        }
        val toolbar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(context, 8), 0, dp(context, 8), 0)
        }

        fun sep(): View = View(context).apply {
            setBackgroundColor(COR_BORDA)
            layoutParams = LinearLayout.LayoutParams(1, dp(context, 16)).apply {
                setMargins(dp(context, 6), 0, dp(context, 6), 0)
            }
        }

        fun itemToolbar(rotulo: String, onClick: (View) -> Unit): TextView = TextView(context).apply {
            text = rotulo
            textSize = 11f
            setTextColor(COR_TEXTO)
            setPadding(dp(context, 7), dp(context, 4), dp(context, 7), dp(context, 4))
            setOnClickListener { onClick(it) }
        }

        lateinit var btnTimeframe: TextView
        btnTimeframe = itemToolbar("$tfAtual ▾") { anchor ->
            abrirPopoverTimeframesXm(context, anchor, tfAtual) { escolhido ->
                tfAtual = escolhido
                btnTimeframe.text = "$escolhido ▾"
                onTrocarTimeframe(escolhido)
            }
        }
        toolbar.addView(btnTimeframe)
        toolbar.addView(sep())

        toolbar.addView(itemToolbar("🕯") {
            TradingViewProFeaturesEngine.formatoAtual = when (TradingViewProFeaturesEngine.formatoAtual) {
                FormatoGraficoTv.CANDLES -> FormatoGraficoTv.BARRAS_OHLC
                FormatoGraficoTv.BARRAS_OHLC -> FormatoGraficoTv.AREA_LINHA
                else -> FormatoGraficoTv.CANDLES
            }
            chartView.invalidate()
        })
        toolbar.addView(sep())

        toolbar.addView(itemToolbar("ƒx Indicadores") { anchor ->
            abrirModalIndicadoresXm(context, anchor) { chartView.invalidate() }
        })
        toolbar.addView(sep())

        var btnCalor: TextView? = null
        btnCalor = itemToolbar("🔥 Calor") {
            chartView.mostrarCalorLateral = !chartView.mostrarCalorLateral
            btnCalor?.setTextColor(if (chartView.mostrarCalorLateral) Color.parseColor("#FACC15") else COR_TEXTO)
            chartView.invalidarCacheCalorLateral()
        }
        btnCalor.setTextColor(if (chartView.mostrarCalorLateral) Color.parseColor("#FACC15") else COR_TEXTO)
        toolbar.addView(btnCalor)
        toolbar.addView(sep())

        toolbar.addView(itemToolbar("↶") {
            ChartInteractiveDrawingToolsEngine.excluirEstudoSelecionado()
            chartView.invalidate()
        })
        toolbarScroll.addView(toolbar)
        root.addView(toolbarScroll)
        root.addView(View(context).apply {
            setBackgroundColor(COR_BORDA)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
        })

        // CAMADAS 3+4+5: dock esquerdo + gráfico + boleta direita
        val areaPrincipal = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }

        val dockEsquerdo = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(COR_BG_BARRA)
            layoutParams = LinearLayout.LayoutParams(dp(context, 36), LinearLayout.LayoutParams.MATCH_PARENT)
        }
        val dockScroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val dockItems = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(context, 4), 0, dp(context, 4))
        }
        val listaBtnsDock = mutableListOf<TextView>()
        fun marcarDock(alvo: TextView?) {
            for (b in listaBtnsDock) {
                val ativo = b === alvo
                b.background = if (ativo) box(context, COR_AZUL_XM, COR_AZUL_XM, 5) else null
                b.setTextColor(if (ativo) Color.WHITE else COR_TEXTO)
            }
        }
        fun btnDock(simbolo: String, acao: (TextView) -> Unit): TextView = TextView(context).apply {
            text = simbolo
            textSize = 13.5f
            gravity = Gravity.CENTER
            setTextColor(COR_TEXTO)
            layoutParams = LinearLayout.LayoutParams(dp(context, 28), dp(context, 28)).apply {
                setMargins(0, dp(context, 2), 0, dp(context, 2))
            }
            setOnClickListener { acao(this) }
            listaBtnsDock.add(this)
        }
        val btnCursor = btnDock("↖") {
            ChartInteractiveDrawingToolsEngine.selecionarFerramenta(FerramentaEstudoGrafico.NAVEGAR)
            marcarDock(it)
            chartView.invalidate()
        }
        marcarDock(btnCursor)
        dockItems.addView(btnCursor)
        dockItems.addView(btnDock("✛") {
            ChartInteractiveDrawingToolsEngine.selecionarFerramenta(FerramentaEstudoGrafico.REGUA)
            marcarDock(it)
        })
        dockItems.addView(btnDock("╱") { anchor ->
            abrirPopoverFerramentasXm(
                context, anchor, "LINHAS",
                listOf(
                    "╱  Linha de Tendência" to FerramentaEstudoGrafico.LINHA_TENDENCIA,
                    "↗  Raio" to FerramentaEstudoGrafico.RAIO_TENDENCIA,
                    "—  Linha Horizontal" to FerramentaEstudoGrafico.LINHA_HORIZONTAL
                )
            ) { tipo ->
                ChartInteractiveDrawingToolsEngine.selecionarFerramenta(tipo)
                marcarDock(anchor)
            }
        })
        dockItems.addView(btnDock("☰") {
            ChartInteractiveDrawingToolsEngine.selecionarFerramenta(FerramentaEstudoGrafico.FIBONACCI)
            marcarDock(it)
        })
        dockItems.addView(btnDock("▭") { anchor ->
            abrirPopoverFerramentasXm(
                context, anchor, "FORMAS E ZONAS",
                listOf(
                    "▭  Retângulo / Zona S&D" to FerramentaEstudoGrafico.RETANGULO_ZONA,
                    "▭  Canal Paralelo" to FerramentaEstudoGrafico.CANAL_PARALELO
                )
            ) { tipo ->
                ChartInteractiveDrawingToolsEngine.selecionarFerramenta(tipo)
                marcarDock(anchor)
            }
        })
        dockItems.addView(btnDock("⇅") { anchor ->
            abrirPopoverFerramentasXm(
                context, anchor, "PROJEÇÃO DE ORDEM",
                listOf(
                    "▲  Posição Comprada (Long)" to FerramentaEstudoGrafico.POSICAO_LONG,
                    "▼  Posição Vendida (Short)" to FerramentaEstudoGrafico.POSICAO_SHORT
                )
            ) { tipo ->
                ChartInteractiveDrawingToolsEngine.selecionarFerramenta(tipo)
                marcarDock(anchor)
            }
        })
        lateinit var btnIma: TextView
        btnIma = btnDock("🧲") {
            ChartInteractiveDrawingToolsEngine.snapMagneticoAtivo = !ChartInteractiveDrawingToolsEngine.snapMagneticoAtivo
            btnIma.background = if (ChartInteractiveDrawingToolsEngine.snapMagneticoAtivo) box(context, COR_AZUL_XM, COR_AZUL_XM, 5) else null
        }
        if (ChartInteractiveDrawingToolsEngine.snapMagneticoAtivo) btnIma.background = box(context, COR_AZUL_XM, COR_AZUL_XM, 5)
        dockItems.addView(btnIma)
        dockItems.addView(btnDock("🗑") {
            if (!ChartInteractiveDrawingToolsEngine.excluirEstudoSelecionado()) {
                ChartInteractiveDrawingToolsEngine.limparEstudosDoSimbolo(simboloInicial)
            }
            ChartInteractiveDrawingToolsEngine.selecionarFerramenta(FerramentaEstudoGrafico.NAVEGAR)
            marcarDock(btnCursor)
            chartView.invalidate()
        })
        dockScroll.addView(dockItems)
        dockEsquerdo.addView(dockScroll)
        areaPrincipal.addView(dockEsquerdo)
        areaPrincipal.addView(View(context).apply {
            setBackgroundColor(COR_BORDA)
            layoutParams = LinearLayout.LayoutParams(1, LinearLayout.LayoutParams.MATCH_PARENT)
        })

        // Área central: gráfico + HUD + barra de períodos rápidos
        val colunaCentro = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
        }
        val frameGrafico = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        frameGrafico.addView(chartView, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        lateinit var txtHudBid: TextView
        lateinit var txtHudAsk: TextView
        val hudOrdensGrafico = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(context, 10), dp(context, 30), 0, 0)
        }
        fun boxOrdemHud(titulo: String, preco: Double, cor: Int, isCompra: Boolean, destinoPreco: (TextView) -> Unit): LinearLayout =
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = box(context, cor, cor, 4)
                setPadding(dp(context, 8), dp(context, 2), dp(context, 8), dp(context, 2))
                val txtPreco = TextView(context).apply {
                    text = String.format(Locale.US, "%,.2f", preco)
                    textSize = 9.5f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(Color.WHITE)
                }
                destinoPreco(txtPreco)
                addView(txtPreco)
                addView(TextView(context).apply {
                    text = titulo
                    textSize = 7.5f
                    setTextColor(Color.WHITE)
                })
                setOnClickListener {
                    onExecutarOrdem(isCompra, qtdOrdem, modoLotes, null, false)
                }
            }

        hudOrdensGrafico.addView(boxOrdemHud("VENDER", bidAtual, COR_VERMELHO_VENDA, false) { txtHudBid = it })
        hudOrdensGrafico.addView(TextView(context).apply {
            text = String.format(Locale.US, "%.0f", abs(askAtual - bidAtual))
            textSize = 8.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            background = box(context, COR_BG_PAINEL, COR_BORDA, 3)
            setPadding(dp(context, 4), dp(context, 2), dp(context, 4), dp(context, 2))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(context, 3), 0, dp(context, 3), 0) }
        })
        hudOrdensGrafico.addView(boxOrdemHud("COMPRAR", askAtual, COR_VERDE_COMPRA, true) { txtHudAsk = it })
        frameGrafico.addView(hudOrdensGrafico, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ))

        frameGrafico.addView(TextView(context).apply {
            text = "◀"
            textSize = 9.5f
            setTextColor(COR_SUBTEXTO)
            background = box(context, COR_BG_PAINEL, COR_BORDA, 4)
            setPadding(dp(context, 6), dp(context, 3), dp(context, 6), dp(context, 3))
            setOnClickListener {
                val vis = dockEsquerdo.visibility == View.VISIBLE
                dockEsquerdo.visibility = if (vis) View.GONE else View.VISIBLE
                text = if (vis) "▶" else "◀"
            }
        }, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.START
        ).apply { setMargins(dp(context, 6), 0, 0, dp(context, 22)) })
        colunaCentro.addView(frameGrafico)

        val barraPeriodos = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(COR_BG_BARRA)
            setPadding(dp(context, 8), dp(context, 2), dp(context, 8), dp(context, 2))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 24))
        }
        for (p in listOf("1H", "1D", "1W", "1M", "3M", "1Y", "MAX")) {
            barraPeriodos.addView(TextView(context).apply {
                text = p
                textSize = 9.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(COR_TEXTO)
                setPadding(dp(context, 6), dp(context, 2), dp(context, 6), dp(context, 2))
                setOnClickListener {
                    chartView.aplicarPeriodoRapidoXm(p)
                    onTrocarRangeRapido(p)
                }
            })
        }
        barraPeriodos.addView(View(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        })
        val horaUtc = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        barraPeriodos.addView(TextView(context).apply {
            text = "$horaUtc UTC-3  |  %  log  auto"
            textSize = 9.5f
            setTextColor(COR_SUBTEXTO)
        })
        colunaCentro.addView(barraPeriodos)
        areaPrincipal.addView(colunaCentro)
        areaPrincipal.addView(View(context).apply {
            setBackgroundColor(COR_BORDA)
            layoutParams = LinearLayout.LayoutParams(1, LinearLayout.LayoutParams.MATCH_PARENT)
        })

        // CAMADA 5: boleta lateral direita (ordem com 1 clique via callback)
        painelOrdemDireito = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(COR_BG_BARRA)
            setPadding(dp(context, 8), dp(context, 8), dp(context, 8), dp(context, 8))
            layoutParams = LinearLayout.LayoutParams(dp(context, 195), LinearLayout.LayoutParams.MATCH_PARENT)
        }
        val linha1Clique = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(context, 8))
        }
        linha1Clique.addView(TextView(context).apply {
            text = "Ordem com 1 clique"
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        // Desligado por padrão: tocar em VENDER/COMPRAR só seleciona o lado;
        // o envio exige o toque explícito em "Colocar ordem..." (com confirmação no chamador).
        val switch1Clique = Switch(context).apply { isChecked = false }
        linha1Clique.addView(switch1Clique)
        painelOrdemDireito.addView(linha1Clique)

        var ladoCompraSelecionado = true
        lateinit var btnColocarOrdem: TextView
        lateinit var txtBoletaBid: TextView
        lateinit var txtBoletaAsk: TextView
        val rowBotoesBoleta = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        fun atualizarBotaoPrincipalBoleta() {
            val precoRef = if (ladoCompraSelecionado) askAtual else bidAtual
            val acaoTxt = if (ladoCompraSelecionado) "Colocar ordem de compra" else "Colocar ordem de venda"
            btnColocarOrdem.text = String.format(Locale.US, "%s\n%,.2f", acaoTxt, precoRef)
            btnColocarOrdem.background = box(
                context,
                if (ladoCompraSelecionado) COR_VERDE_COMPRA else COR_VERMELHO_VENDA,
                if (ladoCompraSelecionado) COR_VERDE_COMPRA else COR_VERMELHO_VENDA,
                6
            )
        }
        val btnVenderBoleta = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = box(context, COR_BG_PAINEL, COR_VERMELHO_VENDA, 5)
            setPadding(dp(context, 6), dp(context, 6), dp(context, 6), dp(context, 6))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(TextView(context).apply { text = "VENDER"; textSize = 8.5f; setTextColor(COR_SUBTEXTO) })
            txtBoletaBid = TextView(context).apply {
                text = String.format(Locale.US, "%,.2f", bidAtual)
                textSize = 11f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE)
            }
            addView(txtBoletaBid)
            setOnClickListener {
                ladoCompraSelecionado = false
                atualizarBotaoPrincipalBoleta()
                if (switch1Clique.isChecked) onExecutarOrdem(false, qtdOrdem, modoLotes, null, false)
            }
        }
        val btnComprarBoleta = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = box(context, COR_VERDE_COMPRA, COR_VERDE_COMPRA, 5)
            setPadding(dp(context, 6), dp(context, 6), dp(context, 6), dp(context, 6))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(TextView(context).apply { text = "COMPRAR"; textSize = 8.5f; setTextColor(Color.WHITE) })
            txtBoletaAsk = TextView(context).apply {
                text = String.format(Locale.US, "%,.2f", askAtual)
                textSize = 11f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE)
            }
            addView(txtBoletaAsk)
            setOnClickListener {
                ladoCompraSelecionado = true
                atualizarBotaoPrincipalBoleta()
                if (switch1Clique.isChecked) onExecutarOrdem(true, qtdOrdem, modoLotes, null, false)
            }
        }
        rowBotoesBoleta.addView(btnVenderBoleta)
        rowBotoesBoleta.addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(dp(context, 6), 1) })
        rowBotoesBoleta.addView(btnComprarBoleta)
        painelOrdemDireito.addView(rowBotoesBoleta)

        val tabsQtd = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            background = box(context, COR_BG_PAINEL, COR_BORDA, 5)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 26)).apply {
                setMargins(0, dp(context, 8), 0, dp(context, 6))
            }
        }
        lateinit var tabQuantidade: TextView
        lateinit var tabLotes: TextView
        lateinit var txtValorQtd: TextView
        fun atualizarAbasQtd() {
            tabQuantidade.background = if (!modoLotes) box(context, COR_BG_INPUT, COR_BORDA, 4) else null
            tabLotes.background = if (modoLotes) box(context, COR_BG_INPUT, COR_BORDA, 4) else null
            txtValorQtd.text = if (modoLotes) String.format(Locale.US, "%.2f Lote(s)", qtdOrdem)
            else String.format(Locale.US, "%.0f Token(s)", qtdOrdem)
        }
        tabQuantidade = TextView(context).apply {
            text = "Quantidade"; textSize = 10f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { modoLotes = false; qtdOrdem = 1.0; atualizarAbasQtd() }
        }
        tabLotes = TextView(context).apply {
            text = "Lotes"; textSize = 10f; gravity = Gravity.CENTER; setTextColor(COR_TEXTO)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { modoLotes = true; qtdOrdem = 0.01; atualizarAbasQtd() }
        }
        tabsQtd.addView(tabQuantidade)
        tabsQtd.addView(tabLotes)
        painelOrdemDireito.addView(tabsQtd)

        val stepperQtd = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = box(context, COR_BG_PAINEL, COR_BORDA, 5)
            setPadding(dp(context, 8), dp(context, 6), dp(context, 8), dp(context, 6))
        }
        stepperQtd.addView(TextView(context).apply {
            text = "−"; textSize = 15f; setTextColor(COR_TEXTO); setPadding(dp(context, 6), 0, dp(context, 6), 0)
            setOnClickListener {
                val passo = if (modoLotes) 0.01 else 1.0
                qtdOrdem = (qtdOrdem - passo).coerceAtLeast(passo)
                atualizarAbasQtd()
            }
        })
        txtValorQtd = TextView(context).apply {
            text = "1 Token(s)"; textSize = 11f; typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER; setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        stepperQtd.addView(txtValorQtd)
        stepperQtd.addView(TextView(context).apply {
            text = "+"; textSize = 15f; setTextColor(COR_TEXTO); setPadding(dp(context, 6), 0, dp(context, 6), 0)
            setOnClickListener {
                val passo = if (modoLotes) 0.01 else 1.0
                qtdOrdem += passo
                atualizarAbasQtd()
            }
        })
        painelOrdemDireito.addView(stepperQtd)
        atualizarAbasQtd()

        painelOrdemDireito.addView(TextView(context).apply {
            text = String.format(Locale.US, "Requisito de margem  $%.2f", estadoConta.margemUsada)
            textSize = 9.5f
            setTextColor(COR_SUBTEXTO)
            setPadding(0, dp(context, 6), 0, dp(context, 8))
        })
        val switchOrdemPendente = Switch(context).apply {
            text = "Ordem pendente"
            textSize = 10f
            setTextColor(COR_TEXTO)
        }
        val switchTpSl = Switch(context).apply {
            text = "TP / SL"
            textSize = 10f
            setTextColor(COR_TEXTO)
        }
        painelOrdemDireito.addView(switchOrdemPendente)
        painelOrdemDireito.addView(switchTpSl)
        painelOrdemDireito.addView(View(context).apply {
            layoutParams = LinearLayout.LayoutParams(1, 0, 1f)
        })

        btnColocarOrdem = TextView(context).apply {
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(dp(context, 8), dp(context, 10), dp(context, 8), dp(context, 10))
            setOnClickListener {
                onExecutarOrdem(ladoCompraSelecionado, qtdOrdem, modoLotes, null, switchTpSl.isChecked)
            }
        }
        atualizarBotaoPrincipalBoleta()
        painelOrdemDireito.addView(btnColocarOrdem)
        areaPrincipal.addView(painelOrdemDireito)
        root.addView(areaPrincipal)

        // Preço vivo tick-a-tick na boleta/HUD via listener do MiniChartView.
        chartView.onPrecoAoVivoListener = { preco, _ ->
            bidAtual = preco
            askAtual = preco + spreadFixo
            runCatching {
                txtHudBid.text = String.format(Locale.US, "%,.2f", bidAtual)
                txtHudAsk.text = String.format(Locale.US, "%,.2f", askAtual)
                txtBoletaBid.text = String.format(Locale.US, "%,.2f", bidAtual)
                txtBoletaAsk.text = String.format(Locale.US, "%,.2f", askAtual)
                atualizarBotaoPrincipalBoleta()
            }
        }

        // CAMADA 6: rodapé de métricas da conta
        root.addView(View(context).apply {
            setBackgroundColor(COR_BORDA)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
        })
        val capital = estadoConta.saldo + estadoConta.pnlAberto
        val margemLivre = (capital - estadoConta.margemUsada).coerceAtLeast(0.0)
        val rodapeConta = TextView(context).apply {
            text = String.format(
                Locale.US,
                "Saldo: $%,.2f   Capital: $%,.2f   Margem Livre: $%,.2f   Margem: $%,.2f   Nível de Margem: %,.2f%%",
                estadoConta.saldo, capital, margemLivre, estadoConta.margemUsada, estadoConta.nivelMargemPct
            )
            textSize = 9.5f
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setBackgroundColor(COR_BG_BARRA)
            setTextColor(COR_SUBTEXTO)
            setPadding(dp(context, 10), dp(context, 3), dp(context, 10), dp(context, 3))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 22))
        }
        root.addView(rodapeConta)
        return root
    }

    private fun abrirPopoverTimeframesXm(context: Context, anchor: View, atual: String, onSelect: (String) -> Unit) {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = box(context, COR_BG_PAINEL, COR_BORDA, 6)
            setPadding(0, dp(context, 4), 0, dp(context, 4))
        }
        val grupos = listOf(
            "MINUTOS" to listOf("1m" to "1 minuto", "5m" to "5 minutos", "15m" to "15 minutos", "30m" to "30 minutos"),
            "HORAS" to listOf("1H" to "1 hora", "4H" to "4 horas"),
            "DIAS" to listOf("1D" to "1 dia", "1W" to "1 semana", "1M" to "1 mês")
        )
        var pop: PopupWindow? = null
        for ((titulo, itens) in grupos) {
            box.addView(TextView(context).apply {
                text = titulo; textSize = 8.5f; typeface = Typeface.DEFAULT_BOLD; setTextColor(COR_SUBTEXTO)
                setPadding(dp(context, 12), dp(context, 5), dp(context, 12), dp(context, 2))
            })
            for ((cod, nome) in itens) {
                val sel = cod.equals(atual, true)
                box.addView(TextView(context).apply {
                    text = nome; textSize = 11f
                    setTextColor(if (sel) Color.BLACK else COR_TEXTO)
                    setBackgroundColor(if (sel) Color.WHITE else Color.TRANSPARENT)
                    setPadding(dp(context, 12), dp(context, 5), dp(context, 16), dp(context, 5))
                    setOnClickListener { pop?.dismiss(); onSelect(cod) }
                })
            }
        }
        pop = PopupWindow(box, dp(context, 145), LinearLayout.LayoutParams.WRAP_CONTENT, true).apply {
            elevation = 16f
            showAsDropDown(anchor, 0, dp(context, 4))
        }
    }

    private fun abrirPopoverFerramentasXm(
        context: Context,
        anchor: View,
        titulo: String,
        itens: List<Pair<String, FerramentaEstudoGrafico>>,
        onSelect: (FerramentaEstudoGrafico) -> Unit
    ) {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = box(context, COR_BG_PAINEL, COR_BORDA, 6)
            setPadding(0, dp(context, 4), 0, dp(context, 4))
        }
        box.addView(TextView(context).apply {
            text = titulo; textSize = 8.5f; typeface = Typeface.DEFAULT_BOLD; setTextColor(COR_SUBTEXTO)
            setPadding(dp(context, 12), dp(context, 4), dp(context, 12), dp(context, 4))
        })
        var pop: PopupWindow? = null
        for ((rotulo, tipo) in itens) {
            box.addView(TextView(context).apply {
                text = rotulo; textSize = 11f; setTextColor(COR_TEXTO)
                setPadding(dp(context, 12), dp(context, 6), dp(context, 16), dp(context, 6))
                setOnClickListener { pop?.dismiss(); onSelect(tipo) }
            })
        }
        pop = PopupWindow(box, dp(context, 200), LinearLayout.LayoutParams.WRAP_CONTENT, true).apply {
            elevation = 16f
            showAsDropDown(anchor, dp(context, 36), -anchor.height)
        }
    }

    private fun abrirModalIndicadoresXm(context: Context, anchor: View, onToggle: () -> Unit) {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = box(context, COR_BG_PAINEL, COR_BORDA, 8)
            setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10))
        }
        box.addView(TextView(context).apply {
            text = "Indicadores"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, dp(context, 6))
        })
        val busca = EditText(context).apply {
            hint = "Pesquisar indicador..."
            textSize = 11f
            setTextColor(Color.WHITE)
            setHintTextColor(COR_SUBTEXTO)
            background = box(context, COR_BG_INPUT, COR_BORDA, 5)
            setPadding(dp(context, 8), dp(context, 5), dp(context, 8), dp(context, 5))
        }
        box.addView(busca)
        val listaContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(context, 6), 0, 0)
        }
        fun renderLista(filtro: String) {
            listaContainer.removeAllViews()
            val itens = TradingViewProWorkspaceEngine.LISTA_INDICADORES.filter {
                filtro.isBlank() || it.nome.contains(filtro, true) || it.id.contains(filtro, true)
            }
            for (ind in itens) {
                listaContainer.addView(TextView(context).apply {
                    text = (if (ind.ativo) "✓  " else "    ") + ind.nome
                    textSize = 11.5f
                    setTextColor(if (ind.ativo) Color.parseColor("#38BDF8") else COR_TEXTO)
                    setPadding(dp(context, 6), dp(context, 6), dp(context, 6), dp(context, 6))
                    setOnClickListener {
                        ind.ativo = !ind.ativo
                        if (ind.id == "LIQUIDACOES") {
                            com.seuprojeto.copilot.automation.engine.RealtimeLiquidationRadarEngine.exibirMarcasNoGrafico = ind.ativo
                        }
                        renderLista(busca.text.toString())
                        onToggle()
                    }
                })
            }
        }
        renderLista("")
        busca.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                renderLista(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        box.addView(listaContainer)
        PopupWindow(box, dp(context, 240), dp(context, 280), true).apply {
            elevation = 20f
            showAsDropDown(anchor, 0, dp(context, 4))
        }
    }
}
