/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Histórico Real de Ações — 10/10)
 * ============================================================================
 */
package com.seuprojeto.copilot

import android.app.Activity
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import com.seuprojeto.copilot.data.memory.CentralEventHub
import com.seuprojeto.copilot.ui.design.AppGlobalThemeEngine

class HistoryActivity : Activity() {

    private lateinit var rootContainer: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val tema = AppGlobalThemeEngine.obterTemaAtual(this)
        val scroll = ScrollView(this).apply {
            setBackgroundColor(tema.bgRoot())
            fitsSystemWindows = true
        }
        val pad = CopilotDesignSystem.dp(this, 14)
        rootContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        scroll.addView(rootContainer)
        setContentView(scroll)
        renderizarHistorico()
    }

    override fun onResume() {
        super.onResume()
        renderizarHistorico()
    }

    private fun renderizarHistorico() {
        if (!::rootContainer.isInitialized) return
        rootContainer.removeAllViews()

        val card = CopilotDesignSystem.createCard(this)
        card.addView(CopilotDesignSystem.createSectionTitle(this, "Histórico de Ações"))
        card.addView(
            CopilotDesignSystem.createSecondaryText(
                this,
                "Últimos anúncios fechados, comandos de voz, mercado e ações do sistema."
            )
        )

        val eventos = runCatching { CentralEventHub.listarEventosRecentes(25) }.getOrDefault(emptyList())
        if (eventos.isEmpty()) {
            card.addView(
                CopilotDesignSystem.createSecondaryText(this, "Nenhuma ação registrada nesta sessão ainda.")
            )
        } else {
            val linhas = mutableListOf("Categoria / Hora" to "Evento Registrado")
            eventos.forEach { ev ->
                linhas.add("${ev.categoria.badge} · ${ev.horaBr}" to "${ev.titulo}: ${ev.detalhe}")
            }
            card.addView(CopilotDesignSystem.createStructuredTable(this, linhas))
        }

        rootContainer.addView(card)
        rootContainer.addView(
            CopilotDesignSystem.createGhostButton(this, "Fechar") { finish() }
        )
    }
}
