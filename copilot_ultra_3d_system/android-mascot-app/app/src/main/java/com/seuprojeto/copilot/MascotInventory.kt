/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Inventário RPG + Missões Diárias — 10/10)
 * ============================================================================
 */

package com.seuprojeto.copilot

import android.content.Context
import com.seuprojeto.copilot.domain.rpg.MasterProgressionSystem

data class InventarioItem(
    val id: String,
    val nome: String,
    val raridade: String,
    val slot: String,
    val descricao: String,
    val bonusInt: Int,
    val bonusAgi: Int,
    val bonusPre: Int,
    val bonusCritPct: Int,
    val crit: Int,
    val nivel: Int,
    val emblema: String
)

data class MissaoDiaria(
    val id: String,
    val titulo: String,
    val desc: String,
    val recompensaXp: Int,
    val alvo: Int,
    val progresso: () -> Int,
    val isConcluida: () -> Boolean = { progresso() >= alvo }
)

object MascotInventory {

    private const val PREFS = "copilot_rpg_progression"

    val ITENS: List<InventarioItem> = listOf(
        InventarioItem("selo_pressao", "Selo de Pressão", "Comum", "Acessório",
            "Interruptor de pressão confiável. +2 INT.", 2, 0, 0, 0, 0, 1, "◆"),
        InventarioItem("escudo_cofre", "Escudo do Cofre", "Raro", "Peito",
            "Peitoral de titânio com selo inteligente. +4 DEF.", 0, 0, 0, 0, 4, 2, "🪨"),
        InventarioItem("orbe_foco", "Orbe de Foco Neural", "Raro", "Mão",
            "Concentração amplificada pelo núcleo. +3 INT.", 3, 0, 0, 0, 0, 3, "🔮"),
        InventarioItem("manopla_helix", "Manopla Helix", "Épico", "Mão",
            "Precisão de forja cirúrgica. +4 AGI.", 0, 4, 0, 0, 0, 5, "🥊"),
        InventarioItem("asas_voltagem", "Asas de Voltagem", "Épico", "Costas",
            "Voo livre em 3D. +3 AGI. +1 PRE.", 0, 3, 1, 0, 0, 7, "🪶"),
        InventarioItem("coroa_mestre", "Coroa do Mestre", "Lendário", "Cabeça",
            "Soberania absoluta. +20% CRIT. +2 INT.", 2, 0, 0, 20, 0, 10, "👑")
    )

    private val itensPorId: Map<String, InventarioItem> by lazy { ITENS.associateBy { it.id } }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun porId(id: String): InventarioItem? = itensPorId[id]

    fun desbloqueados(level: Int): List<InventarioItem> = ITENS.filter { it.nivel <= level }

    fun equipados(context: Context): List<String> {
        return prefs(context).getString("equipped_items", "selo_pressao")
            ?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() && itensPorId.containsKey(it) }
            ?: emptyList()
    }

    @Synchronized
    fun equipar(context: Context, id: String): Boolean {
        val appCtx = context.applicationContext
        val item = porId(id) ?: return false
        val nivelAtual = MascotGamerProgression.getStats(appCtx).level
        if (item.nivel > nivelAtual) return false

        val atual = equipados(appCtx)
        val novo = (atual.filter { porId(it)?.slot != item.slot } + id).takeLast(6)
        prefs(appCtx).edit().putString("equipped_items", novo.joinToString(",")).apply()
        return true
    }

    @Synchronized
    fun desequipar(context: Context, id: String) {
        val appCtx = context.applicationContext
        val novo = equipados(appCtx).filterNot { it == id }
        prefs(appCtx).edit().putString("equipped_items", novo.joinToString(",")).apply()
    }

    // ---------- BÔNUS DE EQUIPAMENTO ----------

    private fun itensEquipados(context: Context): List<InventarioItem> {
        val ids = equipados(context).toSet()
        return ITENS.filter { it.id in ids }
    }

    fun bonusInt(context: Context): Int = itensEquipados(context).sumOf { it.bonusInt }
    fun bonusAgi(context: Context): Int = itensEquipados(context).sumOf { it.bonusAgi }
    fun bonusPre(context: Context): Int = itensEquipados(context).sumOf { it.bonusPre }
    fun bonusCrit(context: Context): Int = itensEquipados(context).sumOf { it.bonusCritPct }
    fun bonusDef(context: Context): Int = itensEquipados(context).sumOf { it.crit }

    // ---------- MISSÕES DIÁRIAS (HORÁRIO OFICIAL DE BRASÍLIA) ----------

    private fun hoje(): String = MissionEngine.hojeSP()

    fun xpHoje(context: Context): Int {
        val sp = prefs(context)
        val dia = hoje()
        if (sp.getString("xp_dia", null) != dia) {
            sp.edit().putString("xp_dia", dia).putInt("xp_hoje", 0).apply()
            return 0
        }
        return sp.getInt("xp_hoje", 0)
    }

    @Synchronized
    fun addXpHoje(context: Context, xp: Int) {
        val ganho = xp.coerceAtLeast(0)
        if (ganho == 0) return
        val sp = prefs(context)
        val dia = hoje()
        val atual = if (sp.getString("xp_dia", null) == dia) sp.getInt("xp_hoje", 0) else 0
        sp.edit().putString("xp_dia", dia).putInt("xp_hoje", atual + ganho).apply()
    }

    fun missoesConcluidasHoje(context: Context): List<String> {
        val sp = prefs(context)
        val dia = hoje()
        return sp.getString("missoes_$dia", null)?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
    }

    @Synchronized
    fun marcarMissaoConcluida(context: Context, id: String) {
        val sp = prefs(context)
        val dia = hoje()
        val chaveHoje = "missoes_$dia"
        val atual = missoesConcluidasHoje(context).toMutableList()
        if (!atual.contains(id)) {
            atual.add(id)
            val ed = sp.edit().putString(chaveHoje, atual.joinToString(","))
            for (k in sp.all.keys) {
                if (k.startsWith("missoes_") && k != chaveHoje) ed.remove(k)
            }
            ed.apply()
        }
    }

    @Synchronized
    fun reclamarMissao(context: Context, missao: MissaoDiaria): String {
        val appCtx = context.applicationContext
        if (missoesConcluidasHoje(appCtx).contains(missao.id)) {
            return "✅ Missão \"${missao.titulo}\" já foi resgatada hoje."
        }
        val progresso = runCatching { missao.progresso() }.getOrDefault(0)
        if (progresso < missao.alvo) {
            return "🎯 Missão \"${missao.titulo}\" em andamento: $progresso/${missao.alvo}."
        }
        marcarMissaoConcluida(appCtx, missao.id)
        runCatching {
            MasterProgressionSystem.adicionarXp(appCtx, missao.recompensaXp, "Missão diária: ${missao.titulo}")
        }
        runCatching {
            MascotGamerProgression.addXp(appCtx, missao.recompensaXp, "INT")
        }
        return "🎁 Missão \"${missao.titulo}\" resgatada · +${missao.recompensaXp} XP."
    }

    fun missoes(context: Context): List<MissaoDiaria> {
        val appCtx = context.applicationContext
        return listOf(
            MissaoDiaria(
                id = "cmd_1",
                titulo = "Execute 1 comando real no Terminal",
                desc = "Use o Terminal para uma tarefa real hoje.",
                recompensaXp = 20,
                alvo = 1,
                progresso = { MissionEngine.progresso(appCtx, "cmds", MissionPeriodo.DIA) },
            ),
            MissaoDiaria(
                id = "videos_3",
                titulo = "Assista e complete 3 vídeos",
                desc = "Complete 3 recompensas de streaming do dia.",
                recompensaXp = 25,
                alvo = 3,
                progresso = { CopilotSettings.tarefasRecompensasHoje },
            ),
            MissaoDiaria(
                id = "ads_5",
                titulo = "Feche 5 anúncios irritantes",
                desc = "Ajude a limpar a tela fechando anúncios chatos.",
                recompensaXp = 30,
                alvo = 5,
                progresso = { CopilotSettings.adsFechadosHoje },
            ),
            MissaoDiaria(
                id = "xp_60",
                titulo = "Acumule 60 XP hoje",
                desc = "Ganhe XP de qualquer fonte hoje.",
                recompensaXp = 40,
                alvo = 60,
                progresso = { xpHoje(appCtx) },
            )
        )
    }
}
