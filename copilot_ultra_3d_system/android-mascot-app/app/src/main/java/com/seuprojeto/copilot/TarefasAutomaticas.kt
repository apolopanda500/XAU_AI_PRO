/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Primeiras tarefas reais — 10/10)
 * ============================================================================
 */

package com.seuprojeto.copilot

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.seuprojeto.copilot.automation.engine.CopilotMasterStopController
import java.util.Locale

object TarefasAutomaticas {

    private const val PREFS = "copilot_tarefas_auto"

    private val PACOTES_CONHECIDOS = listOf(
        "com.kwai.video",
        "com.kwai.video.lite",
        "com.bucks.drama.earn",
        "com.ss.android.ugc.trill",
        "com.zhiliaoapp.musically",
        "com.likee.video",
        "com.snackvideo",
        "com.ecoflix.reward",
        "com.cashz.rewards"
    )

    private val PALAVRAS_APP = listOf(
        "kwai", "video", "vídeo", "reward", "recompensa", "earn", "ganhe",
        "short", "drama", "coin", "moeda", "points", "pontos"
    )

    private fun p(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun appAlvo(ctx: Context): String? {
        val appCtx = ctx.applicationContext
        val pm = appCtx.packageManager
        val modo = ModosTrabalho.modoAtual(appCtx)

        ConfiguracaoApps.appDoModo(appCtx, modo)?.let {
            if (instalado(pm, it) && pm.getLaunchIntentForPackage(it) != null) return it
        }

        if (modo == ModoTrabalho.TAREFAS || modo == ModoTrabalho.AUTO_COMPLETAR) {
            PACOTES_CONHECIDOS.firstOrNull { instalado(pm, it) && pm.getLaunchIntentForPackage(it) != null }
                ?.let { return it }

            val candidatos = runCatching { pm.getInstalledApplications(0) }.getOrDefault(emptyList())
            return candidatos.firstOrNull { info ->
                if (info.packageName == appCtx.packageName) return@firstOrNull false
                if (info.packageName.startsWith("com.android.")) return@firstOrNull false
                if (pm.getLaunchIntentForPackage(info.packageName) == null) return@firstOrNull false
                val rotulo = runCatching { pm.getApplicationLabel(info).toString().lowercase(Locale.ROOT) }.getOrDefault("")
                val pacote = info.packageName.lowercase(Locale.ROOT)
                PALAVRAS_APP.any { pacote.contains(it) || rotulo.contains(it) }
            }?.packageName
        }

        return null
    }

    private fun instalado(pm: PackageManager, pacote: String): Boolean =
        runCatching { pm.getApplicationInfo(pacote, 0) }.isSuccess

    fun rotuloGenerico(ctx: Context): String {
        val appCtx = ctx.applicationContext
        val pkg = appAlvo(appCtx)
        return if (pkg != null) {
            runCatching {
                val pm = appCtx.packageManager
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            }.getOrDefault("app configurado")
        } else {
            "nenhum app configurado (configure em Núcleo)"
        }
    }

    fun emAndamento(ctx: Context): Boolean =
        p(ctx).getBoolean("em_andamento", false)

    fun iniciar(ctx: Context): String {
        val appCtx = ctx.applicationContext
        if (CopilotCoreState.isSystemPaused || CopilotMasterStopController.foiParadoManualmente(appCtx)) {
            return "Sistema em pausa manual. Libere o /stop ou retome o sistema antes de iniciar."
        }
        if (!CopilotInteractionGuard.podeAgirNaTela(appCtx)) {
            return "Interação na tela não liberada. Ative um modo de trabalho no mascote antes de iniciar."
        }
        val pkg = appAlvo(appCtx)
            ?: return "Nenhum app de vídeos/recompensas instalado. Instale um e toque de novo."
        val intent = appCtx.packageManager.getLaunchIntentForPackage(pkg)
            ?: return "O app encontrado não permite abertura direta."
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appCtx.startActivity(intent)
            p(appCtx).edit()
                .putBoolean("em_andamento", true)
                .putString("pacote", pkg)
                .putLong("inicio", System.currentTimeMillis())
                .apply()
            runCatching { ScreenEventLog.registrar("TAREFA", "turno automático iniciado") }
            runCatching { LivingMemory.registrar(appCtx, "TAREFA", "Turno automático iniciado em ${rotuloGenerico(appCtx)}.") }
            "Turno iniciado. Deixe o app aberto: eu avanço e coleto as recompensas que aparecerem."
        } catch (_: Exception) {
            "Não foi possível abrir o app agora."
        }
    }

    fun parar(ctx: Context) {
        p(ctx).edit().putBoolean("em_andamento", false).remove("inicio").apply()
    }

    fun status(ctx: Context): String {
        val appCtx = ctx.applicationContext
        if (!emAndamento(appCtx)) {
            return "Parado · alvo: ${rotuloGenerico(appCtx)}"
        }
        val inicio = p(appCtx).getLong("inicio", 0L)
        val min = if (inicio > 0L) {
            ((System.currentTimeMillis() - inicio) / 60_000L).coerceAtLeast(0L)
        } else 0L
        val coletadas = MissionEngine.progresso(appCtx, "tarefas", MissionPeriodo.DIA)
        return "Trabalhando há ${min}min · $coletadas recompensas coletadas hoje"
    }
}
