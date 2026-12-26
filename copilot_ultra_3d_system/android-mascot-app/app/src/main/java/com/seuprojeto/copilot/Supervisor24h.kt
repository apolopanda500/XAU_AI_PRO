/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Supervisor 24/7 — 10/10)
 * ============================================================================
 */
package com.seuprojeto.copilot

import android.content.Context
import android.util.Log
import com.seuprojeto.copilot.automation.engine.CopilotMasterStopController

object Supervisor24h {
    private const val TAG = "Supervisor24h"
    private const val PREFS = "copilot_supervisor"

    private fun p(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Volatile var watchdogArmed = true
        private set

    @Synchronized
    fun arm(ctx: Context) {
        watchdogArmed = true
        p(ctx).edit().putBoolean("armed", true).apply()
        Log.i(TAG, "watchdog ARMADO")
    }

    @Synchronized
    fun disarm(ctx: Context) {
        watchdogArmed = false
        p(ctx).edit().putBoolean("armed", false).apply()
        Log.i(TAG, "watchdog DESARMADO (parada solicitada)")
    }

    fun isArmed(ctx: Context): Boolean {
        val atual = p(ctx).getBoolean("armed", true)
        watchdogArmed = atual
        return atual
    }

    fun verificar(ctx: Context): String {
        val appCtx = ctx.applicationContext
        if (CopilotCoreState.isSystemPaused || CopilotMasterStopController.foiParadoManualmente(appCtx)) {
            return "pausado (parada manual ativa)"
        }
        if (!isArmed(appCtx)) return "desarmado"
        val ativo = runCatching { CicloTrabalho.ativo(appCtx) }.getOrDefault(false)
        if (!ativo) {
            if (CopilotSettings.tarefasAuto) {
                arm(appCtx)
                return "re-armado (ciclo inativo)"
            }
            return "inativo (tarefas auto off)"
        }
        return "ok · ciclo ativo"
    }

    fun resumo(ctx: Context): String {
        val appCtx = ctx.applicationContext
        return "Watchdog: ${if (isArmed(appCtx)) "ARMADO" else "DESARMADO"} · ${verificar(appCtx)}"
    }
}
