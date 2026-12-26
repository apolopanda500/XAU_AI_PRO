/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Dashboard Executivo — 10/10)
 * ============================================================================
 */

package com.seuprojeto.copilot

import android.app.Activity
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import com.seuprojeto.copilot.ui.design.AppGlobalThemeEngine
import java.util.Locale

class DashboardActivity : Activity() {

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
        renderizarDashboard()
    }

    override fun onResume() {
        super.onResume()
        renderizarDashboard()
    }

    private fun renderizarDashboard() {
        if (!::rootContainer.isInitialized) return
        rootContainer.removeAllViews()

        val stats = MascotGamerProgression.getStats(this)
        val energiaTxt = runCatching { AdaptiveBatteryGovernor.resumoCurto(this) }.getOrDefault("N/D")
        val resumoDia = runCatching { LivingMemory.resumoDoDia(this) }.getOrDefault("Sem resumo do dia.")
        val fpsAlvo = MascotOverlayService.instance?.getCurrentTargetFps() ?: 60f

        val card = CopilotDesignSystem.createCard(this)
        card.addView(CopilotDesignSystem.createSectionTitle(this, "Dashboard Copilot"))
        card.addView(
            CopilotDesignSystem.createStructuredTable(
                this,
                listOf(
                    "Indicador" to "Valor Atual",
                    "Nível & XP" to "Nível ${stats.level} · ${stats.currentXp}/${stats.xpToNextLevel} XP",
                    "Patente" to stats.rankTitle,
                    "Energia" to energiaTxt,
                    "FPS Alvo 3D" to String.format(Locale.US, "%.0f FPS", fpsAlvo)
                )
            )
        )
        card.addView(
            CopilotDesignSystem.createSecondaryText(this, "Hoje: $resumoDia").apply {
                setPadding(
                    CopilotDesignSystem.dp(this@DashboardActivity, 4),
                    CopilotDesignSystem.dp(this@DashboardActivity, 8),
                    CopilotDesignSystem.dp(this@DashboardActivity, 4),
                    CopilotDesignSystem.dp(this@DashboardActivity, 2)
                )
            }
        )
        rootContainer.addView(card)
        rootContainer.addView(
            CopilotDesignSystem.createGhostButton(this, "Fechar") { finish() }
        )
    }
}
