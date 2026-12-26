package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.seuprojeto.copilot.automation.engine.InstitutionalOrderflowTerminalEngine
import com.seuprojeto.copilot.automation.engine.RealtimeLiquidationRadarEngine
import java.util.Locale

data class InstitutionalCardHandles(
    val rootCard: LinearLayout,
    val atualizarDadosAoVivo: (simbolo: String) -> Unit
)

/**
 * Terminal Institucional tabular compacto (grade de células fixas 21dp,
 * sem ScrollView aninhado e sem texto cortado). Disponível para uso futuro;
 * a aba Mercado mantém o painel completo atual (DOM 10 níveis + macro).
 */
object InstitutionalOrderflowCardBuilder {

    private fun dp(context: Context, v: Int): Int =
        (v * context.resources.displayMetrics.density).toInt()

    private fun box(context: Context, fundo: Int, borda: Int, raioDp: Int = 8, strokePx: Int = 1): GradientDrawable =
        GradientDrawable().apply {
            cornerRadius = dp(context, raioDp).toFloat()
            setColor(fundo)
            setStroke(strokePx, borda)
        }

    private fun celulaTexto(
        context: Context,
        peso: Float,
        gravidade: Int,
        cor: Int,
        negrito: Boolean = false,
        sizeSp: Float = 10.5f
    ): TextView = TextView(context).apply {
        textSize = sizeSp
        gravity = gravidade
        maxLines = 1
        isSingleLine = true
        ellipsize = TextUtils.TruncateAt.END
        includeFontPadding = false
        setTextColor(cor)
        typeface = Typeface.create(Typeface.MONOSPACE, if (negrito) Typeface.BOLD else Typeface.NORMAL)
        layoutParams = if (peso > 0f) {
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, peso)
        } else {
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT)
        }
    }

    fun criarTerminalInstitucionalTabulado(context: Context): InstitutionalCardHandles {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val corCompra = Color.parseColor("#10B981")
        val corVenda = Color.parseColor("#EF4444")
        val corDestaque = Color.parseColor("#38BDF8")
        val corOuro = Color.parseColor("#FACC15")

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = box(context, tema.bgCard(), tema.borderCard(), 12, dp(context, 1))
            setPadding(dp(context, 10), dp(context, 10), dp(context, 10), dp(context, 10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, dp(context, 6), 0, dp(context, 6)) }
        }

        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 24))
        }
        val txtTitulo = celulaTexto(context, 1f, Gravity.START or Gravity.CENTER_VERTICAL, tema.textPrimary(), true, 11.5f).apply {
            // Título curto e fixo: "(DOM & FLUXO)" truncava no celular porque divide a
            // linha com o status do stream. O detalhe de referência fica no status/Mid.
            text = "🏛️ TERMINAL INSTITUCIONAL"
        }
        val txtStatusStream = celulaTexto(context, 0f, Gravity.END or Gravity.CENTER_VERTICAL, corCompra, true, 10f).apply {
            text = "● AO VIVO"
        }
        headerRow.addView(txtTitulo)
        headerRow.addView(txtStatusStream)
        card.addView(headerRow)

        val resumoRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 22))
        }
        val txtMid = celulaTexto(context, 0.75f, Gravity.START or Gravity.CENTER_VERTICAL, corDestaque, true, 10.5f)
        val txtImb = celulaTexto(context, 1.25f, Gravity.END or Gravity.CENTER_VERTICAL, tema.textPrimary(), true, 10f)
        resumoRow.addView(txtMid)
        resumoRow.addView(txtImb)
        card.addView(resumoRow)

        val barraImbContainer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 5)).apply {
                setMargins(0, dp(context, 2), 0, dp(context, 6))
            }
        }
        val barraBid = View(context).apply {
            setBackgroundColor(corCompra)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 50f)
        }
        val barraAsk = View(context).apply {
            setBackgroundColor(corVenda)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 50f)
        }
        barraImbContainer.addView(barraBid)
        barraImbContainer.addView(barraAsk)
        card.addView(barraImbContainer)

        val domBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = box(context, tema.bgInput(), tema.borderCard(), 8)
            setPadding(dp(context, 8), dp(context, 6), dp(context, 8), dp(context, 6))
        }

        val domHeader = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 20))
        }
        domHeader.addView(celulaTexto(context, 0.7f, Gravity.START or Gravity.CENTER_VERTICAL, tema.textSecondary(), true, 9.5f).apply { text = "LADO" })
        domHeader.addView(celulaTexto(context, 1.3f, Gravity.CENTER, tema.textSecondary(), true, 9.5f).apply { text = "PREÇO DOM" })
        domHeader.addView(celulaTexto(context, 1.0f, Gravity.END or Gravity.CENTER_VERTICAL, tema.textSecondary(), true, 9.5f).apply { text = "LIQUIDEZ" })
        domBox.addView(domHeader)

        data class LinhaDomUi(val lado: TextView, val preco: TextView, val valor: TextView)
        val linhasAsk = ArrayList<LinhaDomUi>(3)
        val linhasBid = ArrayList<LinhaDomUi>(3)

        fun criarLinhaDom(cor: Int): LinhaDomUi {
            val r = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 21))
            }
            val c1 = celulaTexto(context, 0.7f, Gravity.START or Gravity.CENTER_VERTICAL, cor, true, 10f)
            val c2 = celulaTexto(context, 1.3f, Gravity.CENTER, tema.textPrimary(), false, 10f)
            val c3 = celulaTexto(context, 1.0f, Gravity.END or Gravity.CENTER_VERTICAL, cor, true, 10f)
            r.addView(c1); r.addView(c2); r.addView(c3)
            domBox.addView(r)
            return LinhaDomUi(c1, c2, c3)
        }

        repeat(3) { linhasAsk.add(criarLinhaDom(corVenda)) }
        domBox.addView(View(context).apply {
            setBackgroundColor(tema.borderCard())
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1).apply {
                setMargins(0, dp(context, 2), 0, dp(context, 2))
            }
        })
        repeat(3) { linhasBid.add(criarLinhaDom(corCompra)) }
        card.addView(domBox)

        val fluxoBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = box(context, tema.bgInput(), tema.borderCard(), 8)
            setPadding(dp(context, 8), dp(context, 6), dp(context, 8), dp(context, 6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, dp(context, 6), 0, 0) }
        }

        val fluxoTopRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 21))
        }
        val txtFluxoCompra = celulaTexto(context, 1f, Gravity.START or Gravity.CENTER_VERTICAL, corCompra, true, 10f)
        val txtFluxoVenda = celulaTexto(context, 1f, Gravity.END or Gravity.CENTER_VERTICAL, corVenda, true, 10f)
        fluxoTopRow.addView(txtFluxoCompra)
        fluxoTopRow.addView(txtFluxoVenda)
        fluxoBox.addView(fluxoTopRow)

        data class LinhaLiqUi(val tipo: TextView, val par: TextView, val valor: TextView)
        val linhasLiq = ArrayList<LinhaLiqUi>(4)
        repeat(4) {
            val r = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 21))
            }
            val c1 = celulaTexto(context, 1.1f, Gravity.START or Gravity.CENTER_VERTICAL, corOuro, true, 10f)
            val c2 = celulaTexto(context, 1.0f, Gravity.CENTER, tema.textPrimary(), false, 10f)
            val c3 = celulaTexto(context, 0.9f, Gravity.END or Gravity.CENTER_VERTICAL, corDestaque, true, 10f)
            r.addView(c1); r.addView(c2); r.addView(c3)
            fluxoBox.addView(r)
            linhasLiq.add(LinhaLiqUi(c1, c2, c3))
        }
        card.addView(fluxoBox)

        fun fmtUsd(v: Double): String = when {
            v >= 1_000_000.0 -> String.format(Locale.US, "$%.2fM", v / 1_000_000.0)
            v >= 1_000.0 -> String.format(Locale.US, "$%.1fK", v / 1_000.0)
            else -> String.format(Locale.US, "$%.0f", v)
        }
        fun fmtPreco(p: Double): String = when {
            p <= 0.0 -> "---"
            p >= 100.0 -> String.format(Locale.US, "%,.2f", p)
            else -> String.format(Locale.US, "%.4f", p)
        }

        val atualizar: (String) -> Unit = { simbolo ->
            val dom = InstitutionalOrderflowTerminalEngine.obterDomSnapshot()
            val mid = InstitutionalOrderflowTerminalEngine.precoMidDom
            val imb = InstitutionalOrderflowTerminalEngine.imbalancePctDom.coerceIn(5, 95)
            // Em ativo não-cripto o book exibido é a referência BTC/USDT do stream:
            // rotular como referência evita "EURUSD com preço de 47 mil" (dado enganoso).
            val referenciaBtc = runCatching {
                Mt5ProfitMarketSuiteBuilder.domEhReferenciaCripto(simbolo)
            }.getOrDefault(false)
            txtStatusStream.text = when {
                referenciaBtc -> "• REF BTC/USDT"
                dom.isNotEmpty() -> "• $simbolo"
                else -> "• CONECTANDO"
            }
            txtStatusStream.setTextColor(if (dom.isNotEmpty()) corCompra else corOuro)
            txtMid.text = if (referenciaBtc) "BTC ref: ${fmtPreco(mid)}" else "Mid: ${fmtPreco(mid)}"
            txtImb.text = "Compra $imb% • Venda ${100 - imb}%"
            (barraBid.layoutParams as LinearLayout.LayoutParams).weight = imb.toFloat()
            (barraAsk.layoutParams as LinearLayout.LayoutParams).weight = (100 - imb).toFloat()
            barraBid.requestLayout()

            val asksTop = dom.filter { it.qtdAsk > 0.0 }.sortedBy { it.preco }.take(3).reversed()
            for (i in 0 until 3) {
                val item = asksTop.getOrNull(i)
                linhasAsk[i].lado.text = "ASK #${3 - i}"
                linhasAsk[i].preco.text = item?.let { fmtPreco(it.preco) } ?: "---"
                linhasAsk[i].valor.text = item?.let { fmtUsd(it.qtdAsk * it.preco) } ?: "$0"
            }
            val bidsTop = dom.filter { it.qtdBid > 0.0 }.sortedByDescending { it.preco }.take(3)
            for (i in 0 until 3) {
                val item = bidsTop.getOrNull(i)
                linhasBid[i].lado.text = "BID #${i + 1}"
                linhasBid[i].preco.text = item?.let { fmtPreco(it.preco) } ?: "---"
                linhasBid[i].valor.text = item?.let { fmtUsd(it.qtdBid * it.preco) } ?: "$0"
            }

            val trades = InstitutionalOrderflowTerminalEngine.obterTradesSnapshot()
            // Sem tape de trades: usa o volume real das liquidações prioritárias para
            // não exibir ▲ Compras / ▼ Vendas zerados enquanto o radar tem fluxo.
            val liqsFluxo = if (trades.isEmpty()) runCatching {
                RealtimeLiquidationRadarEngine.obterLiquidacoesPriorizadas(simbolo, 20)
            }.getOrDefault(emptyList()) else emptyList()
            val compUsd = if (trades.isNotEmpty()) trades.filter { it.isCompra }.sumOf { it.valorUsd }
            else liqsFluxo.filter { !it.isLongLiq }.sumOf { it.valorUsd }
            val vendUsd = if (trades.isNotEmpty()) trades.filter { !it.isCompra }.sumOf { it.valorUsd }
            else liqsFluxo.filter { it.isLongLiq }.sumOf { it.valorUsd }
            txtFluxoCompra.text = "▲ Compra ${fmtUsd(compUsd)}"
            txtFluxoVenda.text = "▼ Venda ${fmtUsd(vendUsd)}"

            val liqs = runCatching {
                RealtimeLiquidationRadarEngine.obterLiquidacoesPriorizadas(simbolo, 4)
            }.getOrDefault(emptyList())
            for (i in 0 until 4) {
                val l = liqs.getOrNull(i)
                if (l != null) {
                    linhasLiq[i].tipo.text = if (l.isLongLiq) "🔴 LONG LIQ" else "🟢 SHORT LIQ"
                    linhasLiq[i].tipo.setTextColor(if (l.isLongLiq) corVenda else corCompra)
                    linhasLiq[i].par.text = l.simbolo
                    linhasLiq[i].valor.text = fmtUsd(l.valorUsd)
                } else {
                    linhasLiq[i].tipo.text = if (i == 0 && liqs.isEmpty()) "Aguardando liq..." else "—"
                    linhasLiq[i].tipo.setTextColor(tema.textSecondary())
                    linhasLiq[i].par.text = "—"
                    linhasLiq[i].valor.text = "—"
                }
            }
        }
        atualizar("BTCUSD")
        return InstitutionalCardHandles(rootCard = card, atualizarDadosAoVivo = atualizar)
    }
}
