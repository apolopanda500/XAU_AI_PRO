/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Autopilot 24/7 — 10/10)
 * ============================================================================
 * Ciclo autônomo e honesto: só age com permissão ativa e sem pausa manual.
 * Registra memória viva, alimenta as metas do dia e limpa histórico antigo.
 * ============================================================================
 */

package com.seuprojeto.copilot

import android.content.Context
import android.os.SystemClock
import com.seuprojeto.copilot.automation.engine.CopilotMasterStopController

object AutopilotEngine {

    private const val PREFS = "copilot_autopilot"
    private const val INTERVALO_MIN_MS = 30_000L

    @Volatile
    private var ultimoCicloElapsedMs = 0L
    private val lock = Any()

    private fun p(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun ultimoCiclo(context: Context): Long = p(context).getLong("ultimo_ciclo", 0L)

    fun ciclosHoje(context: Context): Int {
        val hoje = MissionEngine.hojeSP()
        return p(context).getInt("ciclos_$hoje", 0)
    }

    /**
     * Executa um ciclo leve (rate-limit de 30s com relógio monotônico).
     * Retorna true quando realmente executou.
     */
    fun ciclo(context: Context, forcar: Boolean = false): Boolean {
        val appCtx = context.applicationContext
        if (CopilotCoreState.isSystemPaused || CopilotMasterStopController.foiParadoManualmente(appCtx)) return false
        if (!CopilotSettings.autoInteligencia) return false

        val agoraElapsed = SystemClock.elapsedRealtime()
        synchronized(lock) {
            if (!forcar && ultimoCicloElapsedMs > 0L && (agoraElapsed - ultimoCicloElapsedMs) < INTERVALO_MIN_MS) {
                return false
            }
            ultimoCicloElapsedMs = agoraElapsed
        }

        // 1) Vira o dia em São Paulo / grava a memória do dia anterior
        runCatching { MissionEngine.resetarDiaSePreciso(appCtx) }
        runCatching { LivingMemory.garantirDigestDiario(appCtx) }
        // Governança de bateria: modo eco entra/sai sozinho conforme nível/carga (ciclo de 30s).
        runCatching { AdaptiveBatteryGovernor.evaluateAutoEco(appCtx) }

        // 2) Aprende com o app em primeiro plano
        val fg = ScreenEventLog.appForeground
        if (!fg.isNullOrBlank()) {
            runCatching { MissionEngine.registrarApp(appCtx, fg) }
        }

        // 3) Atualiza contadores diários e remove chaves de dias anteriores
        val prefs = p(appCtx)
        val hoje = MissionEngine.hojeSP()
        val chaveCiclos = "ciclos_$hoje"
        val chaveMarcador = "inicio_$hoje"
        val primeiroDoDia = !prefs.getBoolean(chaveMarcador, false)

        val editor = prefs.edit()
            .putLong("ultimo_ciclo", System.currentTimeMillis())
            .putInt(chaveCiclos, prefs.getInt(chaveCiclos, 0) + 1)

        if (primeiroDoDia) {
            editor.putBoolean(chaveMarcador, true)
            for (k in prefs.all.keys) {
                if ((k.startsWith("ciclos_") && k != chaveCiclos) ||
                    (k.startsWith("inicio_") && k != chaveMarcador)
                ) {
                    editor.remove(k)
                }
            }
        }
        editor.apply()

        if (primeiroDoDia) {
            runCatching {
                LivingMemory.registrar(appCtx, "AUTOPILOT", "Autopilot 24/7 ativo em $hoje (São Paulo).")
            }
        }
        return true
    }
}
