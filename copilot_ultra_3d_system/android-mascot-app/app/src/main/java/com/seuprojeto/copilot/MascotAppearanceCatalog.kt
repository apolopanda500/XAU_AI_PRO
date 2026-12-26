/**
 * Catálogo expandido de aparências/skins do mascote flutuante (10/10).
 * 10 aparências por gênero (masculino/feminino) + metadados para filtros.
 */
package com.seuprojeto.copilot

enum class Rarity(val label: String, val color: Int) {
    COMUM("Comum", 0xFF94A3B8.toInt()),
    INCOMUM("Incomum", 0xFF22C55E.toInt()),
    RARO("Raro", 0xFF3B82F6.toInt()),
    EPICO("Épico", 0xFFA855F7.toInt()),
    LENDARIO("Lendário", 0xFFF59E0B.toInt()),
    MITICO("Mítico", 0xFFEF4444.toInt())
}

enum class ElementTag(val label: String, val emoji: String) {
    NEUTRO("Neutro", "⚪"),
    FOGO("Fogo", "🔥"),
    AGUA("Água", "💧"),
    TERRA("Terra", "🌿"),
    AR("Ar", "💨"),
    LUZ("Luz", "✨"),
    SOMBRA("Sombra", "🌑"),
    ELETRICO("Elétrico", "⚡"),
    GELO("Gelo", "❄️"),
    TECNO("Tecno", "🤖")
}

data class MascotAppearance(
    val id: String,
    val gender: MascotGender,
    val name: String,
    val archetype: String,
    val rarity: Rarity,
    val element: ElementTag,
    val baseTipo: TiposMascote,
    val suggestedClassId: String,
    val levelReq: Int,
    val description: String
)

object MascotAppearanceCatalog {
    val masculino: List<MascotAppearance> = listOf(
        MascotAppearance("m_01_aprendiz_urbano", MascotGender.MASCULINE, "Aprendiz Urbano", "Explorador", Rarity.COMUM, ElementTag.NEUTRO, TiposMascote.ROBO, "guerreiro", 1, "Companion iniciante, ágil e versátil para tarefas do dia a dia."),
        MascotAppearance("m_02_vigia_neon", MascotGender.MASCULINE, "Vigia Neon", "Sentinela", Rarity.COMUM, ElementTag.TECNO, TiposMascote.CIBORGUE, "guardiao", 1, "Observador flutuante com foco em alertas e proteção."),
        MascotAppearance("m_03_batedor_celeste", MascotGender.MASCULINE, "Batedor Celeste", "Batedor", Rarity.INCOMUM, ElementTag.AR, TiposMascote.ASTRONAUTA, "cacador", 2, "Especialista em patrulha, radar e descoberta de oportunidades."),
        MascotAppearance("m_04_mago_circuito", MascotGender.MASCULINE, "Mago do Circuito", "Arcano Tecno", Rarity.INCOMUM, ElementTag.ELETRICO, TiposMascote.MAGO, "arcano", 3, "Canaliza energia digital para buffs e automações inteligentes."),
        MascotAppearance("m_05_samurai_chama", MascotGender.MASCULINE, "Samurai da Chama", "Duelista", Rarity.RARO, ElementTag.FOGO, TiposMascote.SAMURAI, "guerreiro", 4, "Companion ofensivo com foco em execução rápida de missões."),
        MascotAppearance("m_06_ninja_sombra", MascotGender.MASCULINE, "Ninja da Sombra", "Assassino", Rarity.RARO, ElementTag.SOMBRA, TiposMascote.NINJA, "sombra", 5, "Movimentação furtiva, ideal para automações discretas."),
        MascotAppearance("m_07_dragao_aco", MascotGender.MASCULINE, "Dragão de Aço", "Guardião", Rarity.EPICO, ElementTag.TERRA, TiposMascote.DRAGAO, "guardiao", 6, "Forma dracônica resistente com aura de defesa."),
        MascotAppearance("m_08_anao_estelar", MascotGender.MASCULINE, "Arauto Estelar", "Invocador", Rarity.EPICO, ElementTag.LUZ, TiposMascote.ALIEN, "arcano", 7, "Manipula sinais estelares para insights e navegação."),
        MascotAppearance("m_09_tita_trovao", MascotGender.MASCULINE, "Titã do Trovão", "Colosso", Rarity.LENDARIO, ElementTag.ELETRICO, TiposMascote.CIBORGUE, "guerreiro", 8, "Poder bruto e efeitos elétricos em alto nível."),
        MascotAppearance("m_10_imperador_cosmico", MascotGender.MASCULINE, "Imperador Cósmico", "Soberano", Rarity.MITICO, ElementTag.LUZ, TiposMascote.ANJO, "arcano", 10, "Aparência suprema com domínio de mapa, radar e habilidades avançadas.")
    )

    val feminino: List<MascotAppearance> = listOf(
        MascotAppearance("f_01_exploradora_tech", MascotGender.FEMININE, "Exploradora Tech", "Exploradora", Rarity.COMUM, ElementTag.NEUTRO, TiposMascote.GATA, "cacador", 1, "Companion inicial curiosa, ótima para aprendizado e coleta."),
        MascotAppearance("f_02_fada_pixel", MascotGender.FEMININE, "Fada Pixel", "Suporte", Rarity.COMUM, ElementTag.LUZ, TiposMascote.FADA, "medico", 1, "Leve e luminosa, focada em suporte e feedback positivo."),
        MascotAppearance("f_03_guardia_aurora", MascotGender.FEMININE, "Guardiã da Aurora", "Guardião", Rarity.INCOMUM, ElementTag.GELO, TiposMascote.ASTRONAUTA, "guardiao", 2, "Proteção e estabilidade com temática aurora."),
        MascotAppearance("f_04_arcanista_lunar", MascotGender.FEMININE, "Arcanista Lunar", "Arcana", Rarity.INCOMUM, ElementTag.SOMBRA, TiposMascote.MAGO, "arcano", 3, "Magia lunar para análise, foco e estratégia."),
        MascotAppearance("f_05_valquiria_vento", MascotGender.FEMININE, "Valquíria do Vento", "Guerreira", Rarity.RARO, ElementTag.AR, TiposMascote.ANJO, "guerreiro", 4, "Alta mobilidade flutuante e presença de batalha."),
        MascotAppearance("f_06_ninja_sakura", MascotGender.FEMININE, "Ninja Sakura", "Assassina", Rarity.RARO, ElementTag.TERRA, TiposMascote.NINJA, "sombra", 5, "Precisão e discrição com estilo floral-tech."),
        MascotAppearance("f_07_draconica_rubi", MascotGender.FEMININE, "Dracônica Rubi", "Dracônica", Rarity.EPICO, ElementTag.FOGO, TiposMascote.DRAGAO, "guerreiro", 6, "Poder dracônico com efeitos flamejantes."),
        MascotAppearance("f_08_oraculo_nebulosa", MascotGender.FEMININE, "Oráculo da Nebulosa", "Oráculo", Rarity.EPICO, ElementTag.AGUA, TiposMascote.ALIEN, "arcano", 7, "Visão ampliada para radar, mapa e previsão de tarefas."),
        MascotAppearance("f_09_imperatriz_prisma", MascotGender.FEMININE, "Imperatriz Prisma", "Soberana", Rarity.LENDARIO, ElementTag.LUZ, TiposMascote.FADA, "medico", 8, "Aparência radiante com buffs de suporte e cura visual."),
        MascotAppearance("f_10_deusa_sintetica", MascotGender.FEMININE, "Deusa Sintética", "Divindade", Rarity.MITICO, ElementTag.TECNO, TiposMascote.CIBORGUE, "arcano", 10, "Forma suprema com domínio total de sistemas e efeitos.")
    )

    private val allCached: List<MascotAppearance> by lazy { masculino + feminino }

    private val byIdMap: Map<String, MascotAppearance> by lazy { allCached.associateBy { it.id } }

    fun all(): List<MascotAppearance> = allCached

    fun byGender(g: MascotGender?): List<MascotAppearance> = when (g) {
        MascotGender.MASCULINE -> masculino
        MascotGender.FEMININE -> feminino
        null -> allCached
    }

    fun byId(id: String?): MascotAppearance? =
        if (id.isNullOrBlank()) null else byIdMap[id]

    fun defaultFor(g: MascotGender): MascotAppearance = byGender(g).first()
}
