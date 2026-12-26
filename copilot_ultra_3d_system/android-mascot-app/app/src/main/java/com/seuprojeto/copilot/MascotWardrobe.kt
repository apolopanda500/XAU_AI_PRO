/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Guarda-roupa / Classes RPG — 10/10)
 * ============================================================================
 */

package com.seuprojeto.copilot

enum class MascotClass(val id: String, val rotulo: String, val cor: Int, val emblema: String) {
    GUERREIRO("guerreiro", "Guerreiro", 0xFFEF4444.toInt(), "⚔"),
    ARCANO("arcano", "Arcano", 0xFF8B5CF6.toInt(), "✦"),
    SOMBRA("sombra", "Sombra", 0xFF334155.toInt(), "☾"),
    GUARDIAO("guardiao", "Guardião", 0xFF3B82F6.toInt(), "🛡"),
    CACADOR("cacador", "Caçador", 0xFF22C55E.toInt(), "🏹"),
    MEDICO("medico", "Médico", 0xFF10B981.toInt(), "⚕"),
    ENGENHEIRO("engenheiro", "Engenheiro", 0xFFF59E0B.toInt(), "⚙"),
    BERSERKER("berserker", "Berserker", 0xFFDC2626.toInt(), "🔥"),
    PALADINO("paladino", "Paladino", 0xFFEAB308.toInt(), "☀"),
    ASSASSINO("assassino", "Assassino", 0xFF1F2937.toInt(), "🗡")
}

object MascotWardrobe {
    private val porIdMap: Map<String, MascotClass> by lazy {
        MascotClass.entries.associateBy { it.id }
    }

    fun byId(id: String?): MascotClass {
        if (id.isNullOrBlank()) return MascotClass.GUERREIRO
        val limpo = id.trim()
        return porIdMap[limpo.lowercase(java.util.Locale.ROOT)]
            ?: MascotClass.entries.firstOrNull { it.rotulo.equals(limpo, ignoreCase = true) }
            ?: MascotClass.GUERREIRO
    }
}
