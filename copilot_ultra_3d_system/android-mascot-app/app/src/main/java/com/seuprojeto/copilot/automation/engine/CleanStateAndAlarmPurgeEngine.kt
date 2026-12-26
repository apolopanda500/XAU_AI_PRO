package com.seuprojeto.copilot.automation.engine

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.job.JobScheduler
import android.content.Context
import android.content.Intent
import androidx.work.WorkManager
import com.seuprojeto.copilot.ReviveReceiver

/**
 * Limpador geral de agendamentos residuais.
 *
 * Cancela alarmes, jobs e tarefas em segundo plano herdados de versões
 * anteriores para que o app NUNCA acorde ou fale sozinho em horários
 * pré-programados. É chamado no início do MainActivity.onCreate().
 */
object CleanStateAndAlarmPurgeEngine {

    /** Request code do alarme periódico do AutoRevive (mascote 24/7). */
    private const val RC_AUTO_REVIVE = 4711

    fun purgarTodosAgendamentosOcultos(context: Context) {
        val appCtx = context.applicationContext

        // 1. Cancela todas as tarefas pendentes do WorkManager.
        try {
            WorkManager.getInstance(appCtx).cancelAllWork()
            WorkManager.getInstance(appCtx).pruneWork()
        } catch (_: Exception) {}

        // 2. Cancela todos os jobs agendados no JobScheduler do app.
        try {
            val js = appCtx.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler
            js?.cancelAll()
        } catch (_: Exception) {}

        // 3. Cancela o alarme periódico de revive do mascote (15 min).
        try {
            val am = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            val flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            val piRevive = PendingIntent.getBroadcast(
                appCtx,
                RC_AUTO_REVIVE,
                Intent(appCtx, ReviveReceiver::class.java),
                flags
            )
            if (piRevive != null) {
                am?.cancel(piRevive)
                piRevive.cancel()
            }
            // 4. Cancela PendingIntents residuais ligados à MainActivity.
            val baseIntent = Intent(appCtx, Class.forName("com.seuprojeto.copilot.MainActivity"))
            for (code in (0..20) + (100..110) + listOf(600, 1001, 2026)) {
                val pi = PendingIntent.getBroadcast(appCtx, code, baseIntent, flags)
                if (pi != null) {
                    am?.cancel(pi)
                    pi.cancel()
                }
            }
        } catch (_: Exception) {}

        // 5. Desativa flags de rotina automática salvas em versões anteriores.
        appCtx.getSharedPreferences("copilot_prefs", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("rotina_matinal_ativa", false)
            .putBoolean("fala_automatica_ativa", false)
            .putBoolean("auto_briefing_06h", false)
            .apply()
    }
}
