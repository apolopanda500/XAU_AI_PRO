package com.seuprojeto.copilot.automation.engine

import android.Manifest
import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.seuprojeto.copilot.MainActivity
import com.seuprojeto.copilot.ui.design.DeviceFullMonitorAndShareBar
import com.seuprojeto.copilot.ui.design.DynamicIslandPillHudOverlay

object RealtimeNotificationCommandCenter {
    const val CHANNEL_ID = "copilot_realtime_hud_channel"
    const val CHANNEL_FGS_ID = "copilot_servico_minimo"
    const val NOTIFICATION_ID = 1001
    const val ACTION_NOTIF_VOZ = "com.seuprojeto.copilot.ACTION_NOTIF_VOZ"
    const val ACTION_NOTIF_MONITOR = "com.seuprojeto.copilot.ACTION_NOTIF_MONITOR"
    const val ACTION_NOTIF_PARAR = "com.seuprojeto.copilot.ACTION_NOTIF_PARAR"
    const val ACTION_NOTIF_REPLY = "com.seuprojeto.copilot.ACTION_NOTIF_REPLY"
    const val KEY_REMOTE_CMD = "key_remote_cmd_input"

    private val IDS_LEGADOS = listOf(1, 2, 10, 100, 101, 200, 999, 1002)

    @Volatile var notificacaoFixaSuprimida = false
        private set

    @Volatile private var progressoAtual = -1
    @Volatile private var tituloTarefaAtual = ""
    @Volatile private var detalheTarefaAtual = ""

    fun garantirCanal(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val appCtx = context.applicationContext
            val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        "Copilot • Progresso e Comando",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Progresso em tempo real e ações rápidas"
                        setShowBadge(false)
                    }
                )
            }
            if (nm.getNotificationChannel(CHANNEL_FGS_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_FGS_ID,
                        "Copilot • Serviço em execução",
                        NotificationManager.IMPORTANCE_MIN
                    ).apply {
                        description = "Mantém o serviço ativo de forma discreta em segundo plano."
                        setShowBadge(false)
                        setSound(null, null)
                        enableVibration(false)
                    }
                )
            }
        }
    }

    /** Suprime totalmente a notificação fixa (usado quando o app está em primeiro plano). */
    fun suprimirNotificacaoFixa(context: Context) {
        notificacaoFixaSuprimida = true
        val appCtx = context.applicationContext
        runCatching {
            val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(NOTIFICATION_ID)
            IDS_LEGADOS.forEach { nm.cancel(it) }
            nm.activeNotifications?.forEach { sbn ->
                if (sbn.packageName == appCtx.packageName) {
                    nm.cancel(sbn.tag, sbn.id)
                }
            }
        }
    }

    /** Reativa a permissão de notificação mínima ao ir para segundo plano. */
    fun reativarNotificacaoFixa(context: Context) {
        notificacaoFixaSuprimida = false
        atualizarNotificacaoAgora(context.applicationContext)
    }

    fun garantirCanalNotificacao(context: Context) = garantirCanal(context)

    fun atualizarProgressoEmTempoReal(context: Context, titulo: String, etapa: String, porcentagem: Int) {
        if (porcentagem < 0) {
            progressoAtual = -1
            tituloTarefaAtual = titulo
            detalheTarefaAtual = etapa
        } else {
            progressoAtual = porcentagem.coerceIn(0, 100)
            tituloTarefaAtual = titulo
            detalheTarefaAtual = etapa
        }
        atualizarNotificacaoAgora(context.applicationContext)
    }

    fun encerrarProgresso(context: Context) {
        progressoAtual = -1
        tituloTarefaAtual = ""
        detalheTarefaAtual = ""
        atualizarNotificacaoAgora(context.applicationContext)
    }

    fun construirNotificacao(context: Context): Notification = construirNotificacaoUnica(context)

    fun construirNotificacaoUnica(
        context: Context,
        tituloCustom: String? = null,
        textoCurtoCustom: String? = null,
        progressoPct: Int? = null
    ): Notification {
        val appCtx = context.applicationContext
        garantirCanal(appCtx)

        val flagsPi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }

        val openIntent = Intent(appCtx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val piAbrir = PendingIntent.getActivity(appCtx, 10, openIntent, flagsPi)
        val piVoz = PendingIntent.getBroadcast(appCtx, 11, Intent(appCtx, NotificationCommandReceiver::class.java).setAction(ACTION_NOTIF_VOZ), flagsPi)
        val piMonitor = PendingIntent.getBroadcast(appCtx, 12, Intent(appCtx, NotificationCommandReceiver::class.java).setAction(ACTION_NOTIF_MONITOR), flagsPi)
        val piParar = PendingIntent.getBroadcast(appCtx, 13, Intent(appCtx, NotificationCommandReceiver::class.java).setAction(ACTION_NOTIF_PARAR), flagsPi)

        val flagsReply = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val piReply = PendingIntent.getBroadcast(appCtx, 14, Intent(appCtx, NotificationCommandReceiver::class.java).setAction(ACTION_NOTIF_REPLY), flagsReply)
        val remoteInput = RemoteInput.Builder(KEY_REMOTE_CMD).setLabel("Comando ao Copilot...").build()
        val actionReply = NotificationCompat.Action.Builder(android.R.drawable.ic_menu_send, "Comando", piReply)
            .addRemoteInput(remoteInput)
            .build()

        val (tituloLive, corpoLive) = runCatching {
            LiveWorkAndTokenTelemetryTracker.formatarResumoNotificacaoReal(appCtx)
        }.getOrDefault("Copilot 3D" to "Monitor ativo")

        val progressoEfetivo = progressoPct ?: progressoAtual
        val temProgresso = progressoEfetivo in 0..99
        val titulo = tituloCustom ?: tituloTarefaAtual.ifBlank { tituloLive }
        val corpo = textoCurtoCustom ?: detalheTarefaAtual.ifBlank { corpoLive }

        val builder = NotificationCompat.Builder(appCtx, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(titulo)
            .setContentText(corpo)
            .setStyle(NotificationCompat.BigTextStyle().bigText(corpo))
            .setContentIntent(piAbrir)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .addAction(actionReply)
            .addAction(android.R.drawable.ic_btn_speak_now, "Voz", piVoz)
            .addAction(android.R.drawable.ic_menu_info_details, "Monitor", piMonitor)
            .addAction(android.R.drawable.ic_delete, "Parar", piParar)

        if (temProgresso) builder.setProgress(100, progressoEfetivo, false) else builder.setProgress(0, 0, false)
        return builder.build()
    }

    /**
     * Notificação estritamente mínima para manter o foreground service ativo em background.
     */
    fun construirNotificacaoMinima(context: Context): Notification {
        val appCtx = context.applicationContext
        garantirCanal(appCtx)

        val flagsPi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val openIntent = Intent(appCtx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val piAbrir = PendingIntent.getActivity(appCtx, 10, openIntent, flagsPi)

        return NotificationCompat.Builder(appCtx, CHANNEL_FGS_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Copilot 3D")
            .setContentText("Ativo em segundo plano")
            .setContentIntent(piAbrir)
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()
    }

    private fun appEstaEmPrimeiroPlano(context: Context): Boolean {
        return runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
            val procs = am.runningAppProcesses ?: return false
            procs.any {
                it.processName == context.packageName &&
                    it.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
            }
        }.getOrDefault(false)
    }

    private fun podePostarNotificacao(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun atualizarNotificacaoAgora(context: Context) {
        val appCtx = context.applicationContext
        try {
            // Sem notificação fixa enquanto o app está aberto em primeiro plano
            if (notificacaoFixaSuprimida || appEstaEmPrimeiroPlano(appCtx)) {
                suprimirNotificacaoFixa(appCtx)
                runCatching { DynamicIslandPillHudOverlay.atualizarConteudoPill(appCtx) }
                return
            }
            if (!podePostarNotificacao(appCtx)) return
            val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            IDS_LEGADOS.forEach { runCatching { nm.cancel(it) } }
            runCatching {
                nm.activeNotifications?.forEach { sbn ->
                    if (sbn.id != NOTIFICATION_ID && sbn.packageName == appCtx.packageName) {
                        runCatching { nm.cancel(sbn.tag, sbn.id) }
                    }
                }
            }
            // Em background: usa notificação mínima discreta, exceto quando há progresso ativo
            val notif = if (progressoAtual in 0..99) {
                construirNotificacaoUnica(appCtx)
            } else {
                construirNotificacaoMinima(appCtx)
            }
            nm.notify(NOTIFICATION_ID, notif)
            runCatching { DynamicIslandPillHudOverlay.atualizarConteudoPill(appCtx) }
        } catch (_: SecurityException) {
        }
    }
}

class NotificationCommandReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appCtx = context.applicationContext
        when (intent.action) {
            RealtimeNotificationCommandCenter.ACTION_NOTIF_MONITOR -> {
                runCatching { DeviceFullMonitorAndShareBar.avancarMonitoramentoDispositivo(appCtx) }
                RealtimeNotificationCommandCenter.atualizarNotificacaoAgora(appCtx)
            }
            RealtimeNotificationCommandCenter.ACTION_NOTIF_VOZ -> {
                val launch = Intent(appCtx, MainActivity::class.java).apply {
                    putExtra("acionar_voz_imediata", true)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                }
                appCtx.startActivity(launch)
            }
            RealtimeNotificationCommandCenter.ACTION_NOTIF_PARAR -> {
                runCatching { CopilotMasterStopController.pararCopilotCompletamente(appCtx) }
            }
            RealtimeNotificationCommandCenter.ACTION_NOTIF_REPLY -> {
                val bundle = RemoteInput.getResultsFromIntent(intent)
                val cmd = bundle?.getCharSequence(RealtimeNotificationCommandCenter.KEY_REMOTE_CMD)?.toString()?.trim()
                if (!cmd.isNullOrEmpty()) {
                    runCatching { PersistentTerminalDaemon.registrarSaidaNaAba(appCtx, 1, "[Notificação] $ $cmd") }
                    val launch = Intent(appCtx, MainActivity::class.java).apply {
                        putExtra("comando_externo_notificacao", cmd)
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    }
                    appCtx.startActivity(launch)
                }
                RealtimeNotificationCommandCenter.atualizarNotificacaoAgora(appCtx)
            }
        }
    }
}
