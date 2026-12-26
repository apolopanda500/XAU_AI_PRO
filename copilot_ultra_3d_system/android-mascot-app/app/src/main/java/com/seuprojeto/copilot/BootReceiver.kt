/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Boot & Package Update Receiver — 10/10)
 * ============================================================================
 */

package com.seuprojeto.copilot

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.seuprojeto.copilot.automation.engine.ZeroConfigAutoBootstrap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == "android.intent.action.QUICKBOOT_POWERON" ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            // goAsync(): o sistema não encerra o processo no meio da inicialização matinal.
            val pendingResult = goAsync()
            val appCtx = context.applicationContext
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    runCatching { CopilotSettings.init(appCtx) }
                    runCatching { ZeroConfigAutoBootstrap.inicializarDeFabrica(appCtx) }
                    runCatching { MissionEngine.resetarDiaSePreciso(appCtx) }
                    runCatching { LivingMemory.garantirDigestDiario(appCtx) }
                    runCatching { AutoRevive.agendar(appCtx) }
                    runCatching { AutoRevive.garantirServicos(appCtx) }
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
