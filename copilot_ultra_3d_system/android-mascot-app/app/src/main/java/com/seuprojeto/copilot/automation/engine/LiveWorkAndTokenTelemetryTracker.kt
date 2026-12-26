package com.seuprojeto.copilot.automation.engine

import android.app.ActivityManager
import android.content.Context
import android.os.SystemClock
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import com.seuprojeto.copilot.ui.design.DynamicIslandPillHudOverlay
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

data class SnapshotTrabalhoETokens(
    val emExecucao: Boolean,
    val nomeTrabalhoAtual: String,
    val etapaAtual: String,
    val progressoPct: Int,
    val tokensEntradaSessao: Long,
    val tokensSaidaSessao: Long,
    val tokensPorSegundo: Float,
    val ultimoTrabalhoConcluido: String,
    val tempoUltimaExecucaoSeg: Float
)

object LiveWorkAndTokenTelemetryTracker {

    private const val PREFS_TELEMETRY = "copilot_live_tokens_work_v12"
    private val lockTokens = Any()
    private val geradorIdExecucao = AtomicLong(0L)

    @Volatile private var execucaoAtivaId: Long = 0L
    @Volatile private var emExecucao: Boolean = false
    @Volatile private var nomeTrabalhoAtual: String = ""
    @Volatile private var etapaAtual: String = ""
    @Volatile private var progressoPct: Int = 0
    @Volatile private var inicioTrabalhoMs: Long = 0L
    @Volatile private var ultimoTokensPorSeg: Float = 0f

    /** Estimativa real de tokens (~4 caracteres por token em PT/Código). */
    fun estimarTokens(texto: String): Long {
        if (texto.isBlank()) return 0L
        return ((texto.trim().length + 3) / 4L).coerceAtLeast(1L)
    }

    /** Inicia o acompanhamento em tempo real de um trabalho e retorna seu ID único. */
    @Synchronized
    fun iniciarTrabalho(
        context: Context,
        nomeTrabalho: String,
        etapaInicial: String,
        promptEntrada: String = ""
    ): Long {
        val appCtx = context.applicationContext
        val novoId = geradorIdExecucao.incrementAndGet()
        execucaoAtivaId = novoId
        emExecucao = true
        nomeTrabalhoAtual = nomeTrabalho.trim().ifEmpty { "Processando solicitação" }
        etapaAtual = etapaInicial.trim()
        progressoPct = 10
        inicioTrabalhoMs = SystemClock.elapsedRealtime()

        val tokIn = estimarTokens(promptEntrada)
        if (tokIn > 0L) {
            adicionarTokensEntrada(appCtx, tokIn)
        }

        notificarEstadoAtual(appCtx)
        return novoId
    }

    /** Atualiza a % real de progresso e a etapa atual enquanto o trabalho está rodando. */
    @Synchronized
    fun atualizarEtapaEProgresso(
        context: Context,
        novaEtapa: String,
        novoProgressoPct: Int,
        idExecucao: Long = execucaoAtivaId
    ) {
        if (!emExecucao || idExecucao != execucaoAtivaId) return
        etapaAtual = novaEtapa.trim()
        progressoPct = novoProgressoPct.coerceIn(1, 99)
        notificarEstadoAtual(context.applicationContext)
    }

    /** Finaliza o trabalho atual, contabiliza tokens reais de saída e calcula tok/s. */
    @Synchronized
    fun concluirTrabalho(
        context: Context,
        respostaSaida: String,
        idExecucao: Long = execucaoAtivaId
    ) {
        val appCtx = context.applicationContext
        if (idExecucao != execucaoAtivaId) return

        val tokOut = estimarTokens(respostaSaida)
        if (tokOut > 0L) {
            adicionarTokensSaida(appCtx, tokOut)
        }

        val duracaoMs = if (inicioTrabalhoMs > 0L) {
            (SystemClock.elapsedRealtime() - inicioTrabalhoMs).coerceAtLeast(1L)
        } else 1L
        val duracaoSeg = duracaoMs / 1000f

        if (tokOut > 0L) {
            ultimoTokensPorSeg = tokOut / duracaoSeg
        }

        val trabalhoFinalizado = nomeTrabalhoAtual.ifEmpty { "Tarefa" }
        emExecucao = false
        progressoPct = 100
        etapaAtual = String.format(Locale.US, "Concluído em %.2fs", duracaoSeg)

        appCtx.getSharedPreferences(PREFS_TELEMETRY, Context.MODE_PRIVATE)
            .edit()
            .putString("ultimo_trabalho", trabalhoFinalizado)
            .putFloat("ultimo_tempo_seg", duracaoSeg)
            .apply()

        CentralEventHub.registrar(
            CategoriaEvento.SISTEMA,
            "Concluído: $trabalhoFinalizado",
            String.format(Locale.US, "+%d tok · %.2fs (%.1f tok/s)", tokOut, duracaoSeg, ultimoTokensPorSeg)
        )

        notificarEstadoAtual(appCtx)
    }

    private fun adicionarTokensEntrada(context: Context, tokens: Long) = synchronized(lockTokens) {
        val sp = context.getSharedPreferences(PREFS_TELEMETRY, Context.MODE_PRIVATE)
        val atual = sp.getLong("tokens_in_total", 0L)
        sp.edit().putLong("tokens_in_total", atual + tokens).apply()
    }

    private fun adicionarTokensSaida(context: Context, tokens: Long) = synchronized(lockTokens) {
        val sp = context.getSharedPreferences(PREFS_TELEMETRY, Context.MODE_PRIVATE)
        val atual = sp.getLong("tokens_out_total", 0L)
        sp.edit().putLong("tokens_out_total", atual + tokens).apply()
    }

    fun resetarContadoresSessao(context: Context) = synchronized(lockTokens) {
        context.applicationContext.getSharedPreferences(PREFS_TELEMETRY, Context.MODE_PRIVATE)
            .edit()
            .putLong("tokens_in_total", 0L)
            .putLong("tokens_out_total", 0L)
            .apply()
        ultimoTokensPorSeg = 0f
    }

    fun obterSnapshot(context: Context): SnapshotTrabalhoETokens {
        val sp = context.applicationContext.getSharedPreferences(PREFS_TELEMETRY, Context.MODE_PRIVATE)
        return SnapshotTrabalhoETokens(
            emExecucao = emExecucao,
            nomeTrabalhoAtual = nomeTrabalhoAtual,
            etapaAtual = etapaAtual,
            progressoPct = progressoPct,
            tokensEntradaSessao = sp.getLong("tokens_in_total", 0L),
            tokensSaidaSessao = sp.getLong("tokens_out_total", 0L),
            tokensPorSegundo = ultimoTokensPorSeg,
            ultimoTrabalhoConcluido = sp.getString("ultimo_trabalho", "Aguardando primeira tarefa")
                ?: "Aguardando primeira tarefa",
            tempoUltimaExecucaoSeg = sp.getFloat("ultimo_tempo_seg", 0f)
        )
    }

    /** Formata o resumo real para a notificação em background e para o Monitor. */
    fun formatarResumoNotificacaoReal(context: Context): Pair<String, String> {
        val snap = obterSnapshot(context)
        val totalTok = snap.tokensEntradaSessao + snap.tokensSaidaSessao

        return if (snap.emExecucao) {
            val titulo = "⚡ ${snap.nomeTrabalhoAtual} · ${snap.progressoPct}%"
            val corpo = "${snap.etapaAtual}\nTokens: ${snap.tokensEntradaSessao} in / ${snap.tokensSaidaSessao} out (Total: $totalTok tok)"
            Pair(titulo, corpo)
        } else {
            val hw = runCatching { DailyAutoUpdaterAndHardwareMonitor.lerTelemetriaHardwareCompacta(context) }
                .getOrDefault("Monitor ativo")
            val velStr = if (snap.tokensPorSegundo > 0f) {
                String.format(Locale.US, " · %.1f tok/s", snap.tokensPorSegundo)
            } else ""
            val titulo = "Copilot 3D · $totalTok tokens$velStr"
            val corpo = String.format(
                Locale.US,
                "Último: %s (%.2fs)\n%s",
                snap.ultimoTrabalhoConcluido,
                snap.tempoUltimaExecucaoSeg,
                hw
            )
            Pair(titulo, corpo)
        }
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

    private fun notificarEstadoAtual(context: Context) {
        runCatching { DynamicIslandPillHudOverlay.atualizarConteudoPill(context) }

        // Mantém a bandeja do Android limpa quando o app está aberto em primeiro plano
        val appEmPrimeiroPlano = appEstaEmPrimeiroPlano(context) ||
            runCatching { com.seuprojeto.copilot.MascotOverlayService.isAppEmPrimeiroPlano() }.getOrDefault(false)

        // Regra de tela limpa: nada fixo com o app aberto; bandeja mínima só em background.
        if (appEmPrimeiroPlano) {
            runCatching { RealtimeNotificationCommandCenter.suprimirNotificacaoFixa(context) }
            return
        }

        val (titulo, corpo) = formatarResumoNotificacaoReal(context)
        val pct = if (emExecucao) progressoPct else -1
        runCatching { RealtimeNotificationCommandCenter.atualizarProgressoEmTempoReal(context, titulo, corpo, pct) }
    }
}
