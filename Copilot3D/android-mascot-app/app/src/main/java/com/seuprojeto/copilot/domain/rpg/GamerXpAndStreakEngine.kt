package com.seuprojeto.copilot.domain.rpg

import android.content.Context
import com.seuprojeto.copilot.MascotOverlayService
import com.seuprojeto.copilot.automation.engine.RealtimeNotificationCommandCenter
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import com.seuprojeto.copilot.ui.design.LevelEvolution3DVisualSystem
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class ResultadoGanhoXpGamer(
    val xpGanhoFinal: Int,
    val porcentagemBarraGanha: Int,
    val porcentagemBarraTotal: Int,
    val nivelAtual: Int,
    val subiuDeNivel: Boolean,
    val streakDias: Int,
    val multiplicador: Float,
    val mensagemHud: String
)

object GamerXpAndStreakEngine {
    private const val PREFS_GAMER = "copilot_gamer_streak_v12"

    /**
     * Leitura + gravação do streak precisam ser atômicas: dois turnos simultâneos
     * (UI + daemon) poderiam incrementar o streak duas vezes no mesmo dia.
     */
    @Synchronized
    fun atualizarStreakDiario(context: Context): Pair<Int, Float> {
        val sp = context.getSharedPreferences(PREFS_GAMER, Context.MODE_PRIVATE)
        val tzBr = TimeZone.getTimeZone("America/Sao_Paulo")
        val agoraMs = System.currentTimeMillis()
        val hojeEpochDay = TimeUnit.MILLISECONDS.toDays(agoraMs + tzBr.getOffset(agoraMs))

        val ultimoEpochDay = sp.getLong("ultimo_epoch_day_br", -1L)
        var streak = sp.getInt("streak_dias_consecutivos", 0)

        if (ultimoEpochDay != hojeEpochDay) {
            streak = if (ultimoEpochDay > 0L && (hojeEpochDay - ultimoEpochDay) == 1L) {
                streak + 1
            } else {
                1
            }
            sp.edit()
                .putLong("ultimo_epoch_day_br", hojeEpochDay)
                .putInt("streak_dias_consecutivos", streak)
                .apply()
        }

        val mult = when {
            streak >= 7 -> 1.5f
            streak >= 3 -> 1.2f
            else -> 1.0f
        }
        return Pair(streak.coerceAtLeast(1), mult)
    }

    fun recompensarAcaoReal(context: Context, tipoAcao: String, xpBase: Int): ResultadoGanhoXpGamer {
        val (streak, mult) = atualizarStreakDiario(context)
        val xpFinal = (xpBase * mult).toInt().coerceAtLeast(1)

        val nivelAntes = MasterProgressionSystem.obterNivel(context)
        MasterProgressionSystem.adicionarXp(context, xpFinal, tipoAcao)
        val nivelDepois = MasterProgressionSystem.obterNivel(context)
        val xpTotal = MasterProgressionSystem.obterXpAtual(context)

        val subiu = nivelDepois > nivelAntes
        val metaNivel = MasterProgressionSystem.NIVEIS_25.firstOrNull { it.nivel == nivelDepois }?.xpNecessario ?: 100
        val pctGanha = ((xpFinal.toFloat() / metaNivel.coerceAtLeast(1)) * 100f).toInt().coerceIn(1, 100)
        val pctTotal = if (nivelDepois >= 25) 100 else ((xpTotal.toFloat() / metaNivel.coerceAtLeast(1)) * 100f).toInt().coerceIn(0, 100)
        val estagio = LevelEvolution3DVisualSystem.obterEstagioPorNivel(nivelDepois)

        val hud = if (subiu) {
            runCatching { MascotOverlayService.instance?.aplicarConfiguracoes() }
            RealtimeNotificationCommandCenter.atualizarProgressoEmTempoReal(
                context,
                "Arena · Nível $nivelDepois Alcançado!",
                "Novo Estilo 3D: ${estagio.nomeEstilo} · Novas habilidades RPG disponíveis.",
                100
            )
            "LEVEL UP! Nível $nivelDepois (+$xpFinal XP / +$pctGanha%). Evolução 3D: ${estagio.nomeEstilo} (Streak ${streak}d · ${mult}x)"
        } else {
            "+$xpFinal XP (+$pctGanha% Nível $nivelDepois). Progresso $pctTotal%. Streak ${streak}d (${mult}x)"
        }

        CentralEventHub.registrar(
            CategoriaEvento.SOCIAL_RPG,
            "XP +$xpFinal ($tipoAcao)",
            "Nível $nivelDepois ($pctTotal%)"
        )
        return ResultadoGanhoXpGamer(xpFinal, pctGanha, pctTotal, nivelDepois, subiu, streak, mult, hud)
    }
}
