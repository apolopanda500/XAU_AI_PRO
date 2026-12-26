/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Auto-reviver sob demanda — 10/10)
 * ============================================================================
 * Recoloca o mascote na tela quando desejado pelo usuário (sem alarmes ocultos
 * em horários pré-programados) e garante a virada diária de missões/memória.
 * ============================================================================
 */

package com.seuprojeto.copilot

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.seuprojeto.copilot.automation.engine.CopilotMasterStopController

object AutoRevive {

    private const val PREFS = "copilot_revive"
    private const val RC = 4711

    private fun p(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** O usuário quer o mascote na tela? (persistido entre reinícios) */
    fun desejado(ctx: Context): Boolean = p(ctx).getBoolean("mascote_ativo", false)

    fun marcarDesejado(ctx: Context, ativo: Boolean) {
        val appCtx = ctx.applicationContext
        p(appCtx).edit().putBoolean("mascote_ativo", ativo).apply()
        if (ativo) {
            agendar(appCtx)
            garantirServicos(appCtx)
        } else {
            cancelar(appCtx)
        }
    }

    private fun pending(ctx: Context): PendingIntent {
        val appCtx = ctx.applicationContext
        val i = Intent(appCtx, ReviveReceiver::class.java)
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        return PendingIntent.getBroadcast(appCtx, RC, i, flags)
    }

    fun agendar(ctx: Context) {
        // Sem alarme periódico em horários pré-programados; limpa eventuais alarmes legados.
        cancelar(ctx.applicationContext)
    }

    fun cancelar(ctx: Context) {
        val appCtx = ctx.applicationContext
        runCatching {
            val am = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            am?.cancel(pending(appCtx))
        }
    }

    /** Recoloca o mascote na tela se ele era desejado e não foi parado manualmente. */
    fun garantirServicos(ctx: Context): Boolean {
        val appCtx = ctx.applicationContext
        runCatching { MissionEngine.resetarDiaSePreciso(appCtx) }
        runCatching { LivingMemory.garantirDigestDiario(appCtx) }

        if (!desejado(appCtx)) return false
        if (CopilotCoreState.isSystemPaused || CopilotMasterStopController.foiParadoManualmente(appCtx)) return false
        if (!Settings.canDrawOverlays(appCtx)) return false
        if (MascotOverlayService.instance != null) return true

        // Android 12+: iniciar FGS em background pode lançar
        // ForegroundServiceStartNotAllowedException — nunca crashar o processo.
        return try {
            val i = Intent(appCtx, MascotOverlayService::class.java)
            ContextCompat.startForegroundService(appCtx, i)
            true
        } catch (_: IllegalStateException) {
            false
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }
}

class ReviveReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val appCtx = context.applicationContext
        AutoRevive.garantirServicos(appCtx)
        AutopilotEngine.ciclo(appCtx, forcar = true)
    }
}
