/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System
 * DESENVOLVEDOR & AUTOR: Henrique De Carvalho
 * CONTATO / WHATSAPP: +55 (21) 98315-8911
 * E-MAIL: rickjax123@gmail.com
 * PROPRIEDADE INTELECTUAL EXCLUSIVA - TODOS OS DIREITOS RESERVADOS
 * ============================================================================
 * CENTRAL DE ATIVIDADES — eventos reais em linguagem humana, sem cara de terminal.
 * ============================================================================
 */
package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.seuprojeto.copilot.CopilotDesignSystem
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub

class ActivityCenterCard(context: Context) : LinearLayout(context) {

    private var filtroSelecionado: CategoriaEvento? = null
    private val listaContainer: LinearLayout
    private val filtrosRow: LinearLayout

    private val renderPendente = Runnable { renderizarEventos() }
    // Debounce de 150ms: rajadas de eventos não reconstruem as linhas várias vezes por frame.
    private val aoAtualizar: () -> Unit = {
        removeCallbacks(renderPendente)
        postDelayed(renderPendente, 150L)
    }

    init {
        orientation = VERTICAL
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val dp8 = CopilotDesignSystem.dp(context, 8)
        val dp14 = CopilotDesignSystem.dp(context, 14)

        val card = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(dp14, dp14, dp14, dp14)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = CopilotDesignSystem.dp(context, 16).toFloat()
                setColor(tema.bgCard())
                setStroke(1, tema.borderCard())
            }
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, dp8, 0, dp14)
            }
        }
        addView(card)

        val topBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        topBar.addView(TextView(context).apply {
            text = "📋 CENTRAL DE ATIVIDADES AO VIVO"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(tema.textPrimary())
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        })
        topBar.addView(TextView(context).apply {
            text = "Limpar"
            textSize = 12f
            setTextColor(tema.textSecondary())
            setPadding(dp8, 4, dp8, 4)
            setOnClickListener { CentralEventHub.limparTudo() }
        })
        card.addView(topBar)

        val scroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, dp8, 0, dp8)
        }
        filtrosRow = LinearLayout(context).apply { orientation = HORIZONTAL }
        scroll.addView(filtrosRow)
        card.addView(scroll)

        listaContainer = LinearLayout(context).apply { orientation = VERTICAL }
        card.addView(listaContainer)

        renderizarFiltros()
        renderizarEventos()
        CentralEventHub.inscreverAtualizacao(aoAtualizar)
    }

    override fun onDetachedFromWindow() {
        runCatching { CentralEventHub.desinscreverAtualizacao(aoAtualizar) }
        super.onDetachedFromWindow()
    }

    private fun renderizarFiltros() {
        filtrosRow.removeAllViews()
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val abas = listOf(
            "Tudo" to null,
            "Ordens" to CategoriaEvento.ORDEM_REAL,
            "Mercado" to CategoriaEvento.MERCADO_MT5,
            "IA & Voz" to CategoriaEvento.IA_VOZ,
            "Conquistas" to CategoriaEvento.SOCIAL_RPG,
            "Alertas" to CategoriaEvento.ALERTA
        )
        abas.forEach { (nome, cat) ->
            val ativo = filtroSelecionado == cat
            filtrosRow.addView(TextView(context).apply {
                text = nome
                textSize = 12f
                setTypeface(null, if (ativo) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(
                    when {
                        ativo && tema.isLight -> Color.WHITE
                        ativo -> Color.parseColor("#04101C")
                        else -> tema.textPrimary()
                    }
                )
                setPadding(26, 10, 26, 10)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 30f
                    setColor(if (ativo) tema.accent() else tema.bgInput())
                    setStroke(1, if (ativo) tema.accentAlt() else tema.borderCard())
                }
                layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                    setMargins(0, 0, 10, 0)
                }
                setOnClickListener {
                    filtroSelecionado = cat
                    renderizarFiltros()
                    renderizarEventos()
                }
            })
        }
    }

    private fun renderizarEventos() {
        listaContainer.removeAllViews()
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val eventos = CentralEventHub.listarPorFiltro(filtroSelecionado, limite = 15)
            .filter { it.categoria != CategoriaEvento.SISTEMA || filtroSelecionado == null }

        if (eventos.isEmpty()) {
            listaContainer.addView(TextView(context).apply {
                text = "Nenhuma atividade recente registrada."
                textSize = 12.5f
                setTextColor(tema.textSecondary())
                setPadding(8, 16, 8, 16)
            })
            return
        }

        eventos.forEach { ev ->
            val (icone, corDestaque) = when (ev.categoria) {
                CategoriaEvento.MERCADO_MT5 -> "📈" to (if (tema.isLight) "#15803D" else "#00E676")
                CategoriaEvento.IA_VOZ -> "🤖" to (if (tema.isLight) "#0284C7" else "#00E5FF")
                CategoriaEvento.SOCIAL_RPG -> "🎮" to (if (tema.isLight) "#B45309" else "#FFD600")
                CategoriaEvento.ORDEM_REAL -> "💹" to (if (tema.isLight) "#15803D" else "#22C55E")
                CategoriaEvento.ALERTA -> "⚠️" to "#DC2626"
                CategoriaEvento.SISTEMA -> "⚙️" to (if (tema.isLight) "#475569" else "#94A3B8")
            }

            val resumo = if (ev.detalhe.isBlank()) ev.titulo else "${ev.titulo} · ${ev.detalhe}"
            val itemRow = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(12, 6, 12, 6)
                minimumHeight = 30
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 10f
                    setColor(tema.bgInput())
                    setStroke(1, tema.borderCard())
                }
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    setMargins(0, 3, 0, 3)
                }
            }

            itemRow.addView(TextView(context).apply {
                text = icone
                textSize = 12f
                setPadding(0, 0, 8, 0)
            })

            itemRow.addView(TextView(context).apply {
                text = resumo
                textSize = 11.5f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(Color.parseColor(corDestaque))
                layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            })

            itemRow.addView(TextView(context).apply {
                text = ev.horaBr
                textSize = 10.5f
                setTextColor(tema.textSecondary())
                setPadding(8, 0, 0, 0)
            })

            listaContainer.addView(itemRow)
        }
    }
}
