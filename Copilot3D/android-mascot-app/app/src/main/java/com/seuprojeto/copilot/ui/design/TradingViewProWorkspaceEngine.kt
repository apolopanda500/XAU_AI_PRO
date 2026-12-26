package com.seuprojeto.copilot.ui.design

import android.app.Dialog
import android.content.Context
import android.graphics.*
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.Window
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

enum class TemaGraficoTv(val id: String, val nome: String, val corFundo: Int, val corGrade: Int, val corEixo: Int) {
    TRADINGVIEW_DARK("TV_DARK", "Terminal Gráfico Escuro", Color.parseColor("#131722"), Color.parseColor("#1E222D"), Color.parseColor("#181C27")),
    AMOLED_CYBER("AMOLED", "AMOLED Profundo", Color.parseColor("#060911"), Color.parseColor("#141E33"), Color.parseColor("#0A101D")),
    NAVY_QUANT("NAVY", "Institutional Navy", Color.parseColor("#091224"), Color.parseColor("#1A2947"), Color.parseColor("#0D182E")),
    LIGHT("LIGHT", "Terminal Grafico Claro", Color.parseColor("#FFFFFF"), Color.parseColor("#E2E8F0"), Color.parseColor("#CBD5E1"))
}

enum class FerramentaDesenhoTv(val id: String, val icone: String, val nome: String) {
    MIRA("MIRA", "⊕", "Mira OHLC"),
    TENDENCIA("TENDENCIA", "╱", "Linha Tendência"),
    HORIZONTAL("HORIZONTAL", "—", "Linha Horizontal"),
    FIBONACCI("FIBO", "📐", "Fibonacci Auto"),
    POSICAO_RR("SLTP", "⚖️", "Compra/Venda SL/TP")
}

data class IndicadorTvItem(
    val id: String,
    val nome: String,
    val categoria: String,
    val descricao: String,
    var ativo: Boolean
)

object TradingViewProWorkspaceEngine {

    var temaAtual: TemaGraficoTv = TemaGraficoTv.TRADINGVIEW_DARK
    var ferramentaAtiva: FerramentaDesenhoTv = FerramentaDesenhoTv.MIRA
    var mostrarGrade: Boolean = true
    var mostrarVolumeBase: Boolean = true
    var mostrarLinhaPrecoAtual: Boolean = true

    val LISTA_INDICADORES = mutableListOf(
        IndicadorTvItem("EMA_9", "EMA 9 (Média Rápida)", "Tendência", "Média móvel exponencial curta em ciano", true),
        IndicadorTvItem("EMA_21", "EMA 21 (Média Guia)", "Tendência", "Média móvel exponencial intermediária em laranja", true),
        IndicadorTvItem("EMA_200", "EMA 200 (Tendência Macro)", "Tendência", "Linha institucional de longo prazo", false),
        IndicadorTvItem("BB_20", "Bandas de Bollinger (20, 2)", "Volatilidade", "Canal dinâmico de desvio padrão", false),
        IndicadorTvItem("VWAP", "VWAP Ponderada", "Institucional", "Preço médio ponderado da sessão", false),
        IndicadorTvItem("RSI_14", "RSI (14)", "Oscilador", "Sub-painel com zonas 70/30", false),
        IndicadorTvItem("MACD", "MACD (12,26,9)", "Oscilador", "Histograma e linhas de momentum", false),
        IndicadorTvItem("VOL", "Volume por Candle", "Volume", "Barras verticais de volume na base", true),
        IndicadorTvItem("LIQUIDACOES", "Liquidações ao vivo (Radar)", "Fluxo", "Marcas de liquidação no preço exato + peso no calor lateral", true)
    )

    val WATCHLIST_CATEGORIAS = mapOf(
        "Cripto" to listOf("BTCUSD", "ETHUSD", "SOLUSD", "BNBUSD", "XRPUSD"),
        "Forex & Ouro" to listOf("XAUUSD", "EURUSD", "GBPUSD", "USDJPY", "USDCHF"),
        "Índices & B3" to listOf("US500", "NAS100", "WIN$", "WDO$", "PETR4")
    )

    fun isIndicadorAtivo(id: String): Boolean = LISTA_INDICADORES.firstOrNull { it.id == id }?.ativo == true

    /** Fonte única do toggle de liquidações: item da lista E flag do Radar sempre juntos. */
    fun setLiquidacoesAtivo(ativo: Boolean): Boolean {
        LISTA_INDICADORES.firstOrNull { it.id == "LIQUIDACOES" }?.ativo = ativo
        runCatching {
            com.seuprojeto.copilot.automation.engine.RealtimeLiquidationRadarEngine.exibirMarcasNoGrafico = ativo
        }
        return ativo
    }

    fun toggleLiquidacoes(): Boolean = setLiquidacoesAtivo(!isIndicadorAtivo("LIQUIDACOES"))

    fun limparIndicadoresTv() {
        LISTA_INDICADORES.forEach { it.ativo = false }
        ChartProAnalyticsOverlay.mostrarEma9e21 = false
        setLiquidacoesAtivo(false)
    }

    private fun dp(context: Context, v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    fun abrirModalIndicadoresTv(context: Context, onRedesenharGrafico: () -> Unit) {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 14), dp(context, 14), dp(context, 14), dp(context, 14))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 12).toFloat()
                setColor(tema.bgCard())
                setStroke(2, tema.borderCard())
            }
        }
        card.addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(context).apply {
                text = "ƒx  Indicadores & Estratégias"
                textSize = 14f; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            })
            addView(TextView(context).apply {
                text = "✕"; textSize = 14f; setTextColor(Color.parseColor("#787B86"))
                setPadding(dp(context, 8), 4, 4, 4); setOnClickListener { dialog.dismiss() }
            })
        })
        val lista = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(context, 10), 0, 0) }
        for (ind in LISTA_INDICADORES) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(context, 10), dp(context, 8), dp(context, 10), dp(context, 8))
                background = GradientDrawable().apply {
                    cornerRadius = dp(context, 8).toFloat()
                    setColor(if (ind.ativo) Color.parseColor("#1E222D") else Color.parseColor("#0E111A"))
                    setStroke(1, if (ind.ativo) Color.parseColor("#2962FF") else Color.parseColor("#2A2E39"))
                }
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, 0, 0, dp(context, 6)) }
            }
            val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
            col.addView(TextView(context).apply { text = "${ind.nome} · ${ind.categoria}"; textSize = 12f; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setTextColor(Color.parseColor("#D1D4DC")) })
            col.addView(TextView(context).apply { text = ind.descricao; textSize = 10.5f; setTextColor(Color.parseColor("#787B86")) })
            val status = TextView(context).apply { text = if (ind.ativo) "ATIVO" else "OFF"; textSize = 10.5f; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setTextColor(if (ind.ativo) Color.parseColor("#2962FF") else Color.parseColor("#787B86")) }
            row.addView(col); row.addView(status)
            row.setOnClickListener {
                if (ind.id == "LIQUIDACOES") setLiquidacoesAtivo(!ind.ativo) else ind.ativo = !ind.ativo
                status.text = if (ind.ativo) "ATIVO" else "OFF"
                status.setTextColor(if (ind.ativo) Color.parseColor("#2962FF") else Color.parseColor("#787B86"))
                row.background = GradientDrawable().apply {
                    cornerRadius = dp(context, 8).toFloat()
                    setColor(if (ind.ativo) Color.parseColor("#1E222D") else Color.parseColor("#0E111A"))
                    setStroke(1, if (ind.ativo) Color.parseColor("#2962FF") else Color.parseColor("#2A2E39"))
                }
                ChartProAnalyticsOverlay.mostrarEma9e21 = isIndicadorAtivo("EMA_9") || isIndicadorAtivo("EMA_21")
                onRedesenharGrafico()
            }
            lista.addView(row)
        }
        card.addView(ScrollView(context).apply { addView(lista) })
        dialog.setContentView(card)
        dialog.window?.setLayout((context.resources.displayMetrics.widthPixels * 0.92).toInt(), -2)
        dialog.show()
    }

    private val paintGridReuse = Paint().apply { strokeWidth = 1.2f }
    private val paintLinhaAtualReuse = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 1.8f; pathEffect = DashPathEffect(floatArrayOf(6f, 6f), 0f) }
    private val paintTagBgReuse = Paint(Paint.ANTI_ALIAS_FLAG)
    private val paintTagTxtReuse = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 20f; typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD) }
    private val rectTagReuse = RectF()

    fun desenharGradeEEtiquetaPrecoAtual(
        canvas: Canvas,
        larguraCandles: Float,
        larguraTotal: Float,
        alturaGrafico: Float,
        precoAtual: Float,
        yPrecoAtual: Float,
        corAltaOuBaixa: Int
    ) {
        if (mostrarGrade) {
            paintGridReuse.color = temaAtual.corGrade
            for (i in 1..4) { val gy = (alturaGrafico / 5f) * i; canvas.drawLine(0f, gy, larguraCandles, gy, paintGridReuse) }
            for (j in 1..4) { val gx = (larguraCandles / 5f) * j; canvas.drawLine(gx, 0f, gx, alturaGrafico, paintGridReuse) }
        }
        if (mostrarLinhaPrecoAtual && yPrecoAtual in 12f..(alturaGrafico - 12f)) {
            paintLinhaAtualReuse.color = corAltaOuBaixa
            canvas.drawLine(0f, yPrecoAtual, larguraCandles, yPrecoAtual, paintLinhaAtualReuse)
            paintTagBgReuse.color = corAltaOuBaixa
            rectTagReuse.set(larguraCandles + 2f, yPrecoAtual - 15f, larguraTotal - 2f, yPrecoAtual + 15f)
            canvas.drawRoundRect(rectTagReuse, 4f, 4f, paintTagBgReuse)
            canvas.drawText("%.2f".format(precoAtual), larguraCandles + 8f, yPrecoAtual + 7f, paintTagTxtReuse)
        }
    }
}
