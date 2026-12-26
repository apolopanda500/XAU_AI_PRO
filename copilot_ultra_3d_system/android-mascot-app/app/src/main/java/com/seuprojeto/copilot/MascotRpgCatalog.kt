/**
 * Catálogo RPG expandido: classes, habilidades, efeitos e filtros (10/10).
 */
package com.seuprojeto.copilot

data class RpgClassDef(
    val id: String,
    val name: String,
    val role: String,
    val emblema: String,
    val color: Int,
    val description: String,
    val baseStats: Map<String, Int>,
    val tags: List<String>
)

data class RpgSkillDef(
    val id: String,
    val name: String,
    val classId: String?,
    val levelReq: Int,
    val cooldownSec: Int,
    val description: String,
    val effect: String
)

data class RpgEffectDef(
    val id: String,
    val name: String,
    val type: String,
    val rarity: Rarity,
    val description: String,
    val visualHint: String
)

data class RpgFilterState(
    val gender: MascotGender? = null,
    val classId: String? = null,
    val rarity: Rarity? = null,
    val element: ElementTag? = null,
    val onlyUnlocked: Boolean = false,
    val query: String = ""
)

object MascotRpgCatalog {
    val classes: List<RpgClassDef> = listOf(
        RpgClassDef("guerreiro", "Guerreiro", "Dano/Execução", "⚔", 0xFFEF4444.toInt(), "Foco em ação rápida, pressão e conclusão de objetivos.", mapOf("ATK" to 8, "DEF" to 5, "SPD" to 5), listOf("combate", "missões")),
        RpgClassDef("arcano", "Arcano", "Controle/Análise", "✦", 0xFF8B5CF6.toInt(), "Usa inteligência e efeitos mágicos para otimizar decisões.", mapOf("INT" to 9, "DEF" to 4, "SPD" to 4), listOf("magia", "análise")),
        RpgClassDef("sombra", "Sombra", "Furtividade/Precisão", "☾", 0xFF334155.toInt(), "Especialista em agir com discrição e precisão.", mapOf("SPD" to 8, "ATK" to 6, "INT" to 4), listOf("furtivo", "precisão")),
        RpgClassDef("guardiao", "Guardião", "Defesa/Proteção", "🛡", 0xFF3B82F6.toInt(), "Protege o usuário, o sistema e a estabilidade da operação.", mapOf("DEF" to 9, "HP" to 8, "ATK" to 3), listOf("defesa", "segurança")),
        RpgClassDef("cacador", "Caçador", "Rastreamento/Radar", "🏹", 0xFF22C55E.toInt(), "Rastreia oportunidades, eventos e alvos em mapa/radar.", mapOf("SPD" to 7, "INT" to 6, "ATK" to 5), listOf("radar", "busca")),
        RpgClassDef("medico", "Médico", "Suporte/Recuperação", "⚕", 0xFF10B981.toInt(), "Suporte, cura de estados e manutenção da performance.", mapOf("SUP" to 9, "INT" to 6, "DEF" to 4), listOf("suporte", "cura")),
        RpgClassDef("engenheiro", "Engenheiro", "Automação/Tecnologia", "⚙", 0xFFF97316.toInt(), "Constrói rotinas, otimiza módulos e automações.", mapOf("INT" to 8, "TEC" to 9, "DEF" to 4), listOf("automação", "tech")),
        RpgClassDef("bardo", "Bardo", "Motivação/Social", "♪", 0xFFEC4899.toInt(), "Aumenta moral, engajamento e feedback interativo.", mapOf("CHA" to 9, "SUP" to 6, "SPD" to 4), listOf("social", "buff"))
    )

    val skills: List<RpgSkillDef> = listOf(
        RpgSkillDef("scan_radar", "Pulso de Radar", "cacador", 1, 20, "Faz varredura de eventos próximos e atualiza o radar.", "radar_scan"),
        RpgSkillDef("mapa_tatico", "Mapa Tático", "cacador", 3, 45, "Destaca zonas com maior prioridade no mapa.", "map_highlight"),
        RpgSkillDef("golpe_rapido", "Golpe Rápido", "guerreiro", 1, 15, "Acelera execução de uma tarefa imediata.", "task_burst"),
        RpgSkillDef("barreira", "Barreira", "guardiao", 2, 30, "Ativa proteção contra ações inseguras.", "shield"),
        RpgSkillDef("cura_sistema", "Cura de Sistema", "medico", 2, 30, "Recupera estabilidade e reduz estados de erro.", "heal"),
        RpgSkillDef("oraculo", "Oráculo", "arcano", 3, 40, "Sugere melhor rota com base em histórico e contexto.", "insight"),
        RpgSkillDef("passo_sombra", "Passo Sombrio", "sombra", 2, 25, "Executa ação discreta com menor interferência.", "stealth"),
        RpgSkillDef("overclock", "Overclock", "engenheiro", 4, 60, "Aumenta temporariamente eficiência de automações.", "overclock"),
        RpgSkillDef("canto_moral", "Canção de Moral", "bardo", 1, 35, "Buff visual/sonoro de motivação.", "morale_buff"),
        RpgSkillDef("teleporte_seguro", "Salto Seguro", null, 5, 50, "Reposiciona o mascote flutuante para zona segura.", "safe_jump")
    )

    val effects: List<RpgEffectDef> = listOf(
        RpgEffectDef("aura_neon", "Aura Neon", "aura", Rarity.COMUM, "Brilho constante ao redor do mascote.", "glow"),
        RpgEffectDef("trilha_estelar", "Trilha Estelar", "trail", Rarity.INCOMUM, "Rastro de partículas ao flutuar.", "trail"),
        RpgEffectDef("escudo_hex", "Escudo Hex", "shield", Rarity.RARO, "Campo protetor geométrico.", "shield"),
        RpgEffectDef("pulso_radar", "Pulso Radar", "scan", Rarity.RARO, "Ondas de varredura circular.", "radar"),
        RpgEffectDef("chama_heroica", "Chama Heroica", "burst", Rarity.EPICO, "Explosão visual de energia.", "burst"),
        RpgEffectDef("cura_luminosa", "Cura Luminosa", "heal", Rarity.EPICO, "Partículas de recuperação.", "heal"),
        RpgEffectDef("tempestade_arcana", "Tempestade Arcana", "buff", Rarity.LENDARIO, "Aura mágica intensa com raios.", "arcane"),
        RpgEffectDef("singularidade", "Singularidade", "burst", Rarity.MITICO, "Efeito supremo de distorção e brilho.", "void")
    )

    private val classesById: Map<String, RpgClassDef> by lazy { classes.associateBy { it.id } }
    private val skillsById: Map<String, RpgSkillDef> by lazy { skills.associateBy { it.id } }
    private val effectsById: Map<String, RpgEffectDef> by lazy { effects.associateBy { it.id } }

    fun classById(id: String?): RpgClassDef? = if (id.isNullOrBlank()) null else classesById[id.trim()]
    fun skillById(id: String?): RpgSkillDef? = if (id.isNullOrBlank()) null else skillsById[id.trim()]
    fun effectById(id: String?): RpgEffectDef? = if (id.isNullOrBlank()) null else effectsById[id.trim()]
}
