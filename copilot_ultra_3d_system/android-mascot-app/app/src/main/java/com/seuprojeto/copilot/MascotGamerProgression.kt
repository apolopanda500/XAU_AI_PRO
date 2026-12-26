/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (RPG Levels, Skills & Academy — 10/10)
 * ============================================================================
 */

package com.seuprojeto.copilot

import android.content.Context
import java.util.Locale

data class MascotStats(
    val level: Int,
    val currentXp: Int,
    val xpToNextLevel: Int,
    val statInteligencia: Int,
    val statAgilidade: Int,
    val statPrecisao: Int,
    val rankTitle: String
)

object MascotGamerProgression {
    private const val PREFS = "copilot_rpg_progression"
    private const val MIN_LEVEL = 1
    private const val MAX_LEVEL = 10

    private val levelNames = mapOf(
        1 to "Aprendiz Cibernético",
        2 to "Explorador Digital",
        3 to "Operador Tático",
        4 to "Especialista de Campo",
        5 to "Estrategista Quant",
        6 to "Comandante Neural",
        7 to "Mestre da Interface",
        8 to "Arquiteto Autônomo",
        9 to "Soberano Ultra",
        10 to "Entidade Suprema"
    )

    private val levelDescriptions = mapOf(
        1 to "Início da jornada: aprende o básico e desbloqueia aparências iniciais.",
        2 to "Ganha consistência em tarefas, radar e exploração.",
        3 to "Aprimora análise, foco e resposta a eventos.",
        4 to "Expande automações e eficiência operacional.",
        5 to "Domina estratégias e coordenação de missões.",
        6 to "Integra sistemas com alta precisão e velocidade.",
        7 to "Opera com visão avançada de mapa e radar.",
        8 to "Alcança alto nível de autonomia e controle.",
        9 to "Desbloqueia poderes e aparências raras de elite.",
        10 to "Nível máximo: acesso completo ao potencial do mascote."
    )

    private val levelRequirements = mapOf(
        1 to 100,
        2 to 200,
        3 to 350,
        4 to 500,
        5 to 700,
        6 to 900,
        7 to 1200,
        8 to 1500,
        9 to 1800,
        10 to 2500
    )

    private val SKILLS_CATALOG = listOf(
        "Caçador de Anúncios" to 1,
        "Pulso de Radar" to 1,
        "Mapa Tático Básico" to 2,
        "Sintonia Neural" to 3,
        "Barreira de Segurança" to 4,
        "Mestre de Setups" to 5,
        "Análise Avançada" to 6,
        "Orquestração Autônoma" to 7,
        "Sobrecarga Ultra" to 8,
        "Visão Total de Radar/Mapa" to 9,
        "Forma Suprema" to 10
    )

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized
    fun addXp(context: Context, xpGained: Int, attributeType: String = "INT"): Pair<Boolean, MascotStats> {
        val appCtx = context.applicationContext
        val ganho = xpGained.coerceAtLeast(0)
        val sp = prefs(appCtx)
        var level = sp.getInt("level", MIN_LEVEL).coerceIn(MIN_LEVEL, MAX_LEVEL)
        var xp = sp.getInt("xp", 0).coerceAtLeast(0) + ganho
        var statInt = sp.getInt("stat_int", 10)
        var statAgi = sp.getInt("stat_agi", 10)
        var statPre = sp.getInt("stat_pre", 10)

        when (attributeType.trim().uppercase(Locale.ROOT)) {
            "INT" -> statInt += 2
            "AGI" -> statAgi += 2
            "PRE" -> statPre += 2
        }

        var leveledUp = false
        while (level < MAX_LEVEL && xp >= requiredXP(level)) {
            xp -= requiredXP(level)
            level++
            leveledUp = true
        }
        if (level >= MAX_LEVEL) {
            level = MAX_LEVEL
            val cap = requiredXP(level)
            if (xp > cap) xp = cap
        }

        sp.edit()
            .putInt("level", level)
            .putInt("xp", xp)
            .putInt("stat_int", statInt)
            .putInt("stat_agi", statAgi)
            .putInt("stat_pre", statPre)
            .apply()

        if (ganho > 0) {
            runCatching { MascotInventory.addXpHoje(appCtx, ganho) }
            runCatching { MissionEngine.registrar(appCtx, "xp", ganho) }
        }

        return Pair(leveledUp, getStats(appCtx))
    }

    private fun requiredXP(level: Int): Int =
        levelRequirements[level.coerceIn(MIN_LEVEL, MAX_LEVEL)] ?: 100

    fun getStats(context: Context): MascotStats {
        val appCtx = context.applicationContext
        val sp = prefs(appCtx)
        val level = sp.getInt("level", MIN_LEVEL).coerceIn(MIN_LEVEL, MAX_LEVEL)
        val xp = sp.getInt("xp", 0).coerceAtLeast(0)
        return MascotStats(
            level = level,
            currentXp = xp,
            xpToNextLevel = requiredXP(level),
            statInteligencia = sp.getInt("stat_int", 10) + runCatching { MascotInventory.bonusInt(appCtx) }.getOrDefault(0),
            statAgilidade = sp.getInt("stat_agi", 10) + runCatching { MascotInventory.bonusAgi(appCtx) }.getOrDefault(0),
            statPrecisao = sp.getInt("stat_pre", 10) + runCatching { MascotInventory.bonusPre(appCtx) }.getOrDefault(0),
            rankTitle = levelNames[level] ?: "Aprendiz Cibernético"
        )
    }

    fun getUnlockedSkills(context: Context): List<Pair<String, Int>> {
        val level = getStats(context).level
        return SKILLS_CATALOG.filter { (_, req) -> level >= req }
    }

    fun getRankTitle(context: Context): String = getStats(context).rankTitle

    fun getLevelDescription(context: Context): String {
        val level = getStats(context).level
        return levelDescriptions[level] ?: "Evolua para desbloquear novos recursos."
    }
}
