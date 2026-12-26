package com.seuprojeto.copilot.automation.engine

import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import com.seuprojeto.copilot.MascotOverlayService
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub

object CopilotMasterStopController {

    const val ACTION_PARAR_COPILOT_TOTAL = "com.seuprojeto.copilot.ACTION_PARAR_COPILOT_TOTAL"

    fun pararCopilotCompletamente(context: Context, fecharTelaApp: Boolean = false) {
        val appCtx = context.applicationContext
        // TRAVA DE SEGURANCA: encerrar TODOS sub-processos + servicos (kill-switch). Nao oculta nada.
        try { PersistentTerminalDaemon.encerrarTodosSubProcessos(appCtx) } catch (_: Exception) {}
        try { LivingEcosystem247Daemon.encerrar() } catch (_: Exception) {}
        try { BackgroundLivingAndXpEngine.encerrar() } catch (_: Exception) {}
        appCtx.getSharedPreferences("copilot_master_control", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("parado_manualmente", true)
            .commit()

        CentralEventHub.registrar(
            CategoriaEvento.SISTEMA,
            "Copilot Encerrado",
            "Serviço, overlay e motores parados manualmente pelo usuário."
        )

        // Antes só a janela parava: os laços de acessibilidade continuavam clicando.
        com.seuprojeto.copilot.CopilotCoreState.isSystemPaused = true
        try { com.seuprojeto.copilot.TarefasAutomaticas.parar(appCtx) } catch (_: Exception) {}
        try { com.seuprojeto.copilot.CicloTrabalho.parar(appCtx, "parada manual") } catch (_: Exception) {}
        try { com.seuprojeto.copilot.AutoRevive.marcarDesejado(appCtx, false) } catch (_: Exception) {}
        try { com.seuprojeto.copilot.AutoRevive.cancelar(appCtx) } catch (_: Exception) {}
        try { LivingEcosystem247Daemon.encerrar() } catch (_: Exception) {}
        try { appCtx.stopService(Intent(appCtx, MascotOverlayService::class.java)) } catch (_: Exception) {}
        try {
            val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(NotificationAndBatteryOptimizer.NOTIFICATION_ID)
        } catch (_: Exception) {}

        if (fecharTelaApp && context is Activity) {
            context.finishAffinity()
        }
    }

    fun marcarComoAtivoNovamente(context: Context) {
        context.applicationContext.getSharedPreferences("copilot_master_control", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("parado_manualmente", false)
            .commit()
        com.seuprojeto.copilot.CopilotCoreState.isSystemPaused = false
    }

    fun foiParadoManualmente(context: Context): Boolean {
        return context.applicationContext.getSharedPreferences("copilot_master_control", Context.MODE_PRIVATE)
            .getBoolean("parado_manualmente", false)
    }
}
