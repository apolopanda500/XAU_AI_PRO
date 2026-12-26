/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Portão Único de Interação — 10/10)
 * ============================================================================
 */
package com.seuprojeto.copilot

import android.content.Context
import com.seuprojeto.copilot.automation.engine.CopilotMasterStopController

object CopilotInteractionGuard {

    /** Nenhum clique/toque/digitação automático sem consentimento explícito. */
    fun podeAgirNaTela(ctx: Context): Boolean {
        val appCtx = ctx.applicationContext
        CopilotSettings.init(appCtx)
        if (CopilotCoreState.isSystemPaused) return false
        if (CopilotMasterStopController.foiParadoManualmente(appCtx)) return false
        return CopilotSettings.permiteAcoesAutomaticas
    }

    /** A janela do mascote captura toques apenas se o humano quiser. */
    fun podeCapturarToques(ctx: Context): Boolean {
        val appCtx = ctx.applicationContext
        CopilotSettings.init(appCtx)
        if (CopilotMasterStopController.foiParadoManualmente(appCtx)) return false
        return CopilotSettings.mascoteInterceptaToques
    }
}
