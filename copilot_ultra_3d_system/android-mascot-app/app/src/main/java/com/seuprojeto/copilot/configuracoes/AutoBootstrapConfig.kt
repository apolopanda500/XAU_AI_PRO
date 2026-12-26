package com.seuprojeto.copilot.configuracoes

import android.content.Context
import com.seuprojeto.copilot.CopilotSettings
import com.seuprojeto.copilot.GeneroMascote
import com.seuprojeto.copilot.automation.engine.AutoAppModeMatcher
import com.seuprojeto.copilot.automation.engine.CleanStateAndAlarmPurgeEngine
import com.seuprojeto.copilot.automation.engine.DailyAutoUpdaterAndHardwareMonitor
import com.seuprojeto.copilot.automation.engine.NotificationAndBatteryOptimizer
import com.seuprojeto.copilot.ui.design.GenderSystemReal
import com.seuprojeto.copilot.ui.design.OutfitAndArmorRenderer
import com.seuprojeto.copilot.ui.design.TrajeMascote
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object AutoBootstrapConfig {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun aplicarTudoAutomaticamente(context: Context) {
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences("copilot_bootstrap_v12", Context.MODE_PRIVATE)

        // Garante estado limpo sem alarmes ocultos (06:00) nem agendamentos presos
        runCatching { CleanStateAndAlarmPurgeEngine.purgarTodosAgendamentosOcultos(appCtx) }
        runCatching { NotificationAndBatteryOptimizer.inicializar(appCtx) }

        if (!prefs.getBoolean("setup_inicial_concluido", false)) {
            runCatching { CopilotSettings.vozAtiva = true }
            runCatching { GenderSystemReal.definirGeneroReal(appCtx, GeneroMascote.MASCULINO) }
            runCatching { OutfitAndArmorRenderer.equiparTrajeInstantaneo(appCtx, TrajeMascote.JAQUETA_NEON) }
            runCatching {
                com.seuprojeto.copilot.ui.design.AppGlobalThemeEngine.salvarTemaAtual(
                    appCtx, com.seuprojeto.copilot.ui.design.TemaGlobalApp.PADRAO_CYBER
                )
            }
            runCatching { DailyAutoUpdaterAndHardwareMonitor.alternarTemaTerminal(appCtx, "CYBER_DARK") }
            prefs.edit().putBoolean("setup_inicial_concluido", true).apply()
        }

        scope.launch {
            runCatching { AutoAppModeMatcher.sincronizarAppsAutomaticamente(appCtx) }
            runCatching { DailyAutoUpdaterAndHardwareMonitor.sincronizarCatalogoDiarioSeNecessario(appCtx) }
        }
    }
}
