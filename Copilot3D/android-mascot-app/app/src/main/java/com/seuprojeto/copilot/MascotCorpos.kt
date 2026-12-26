/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Corpos e Variantes do Mascote — 10/10)
 * ============================================================================
 */

package com.seuprojeto.copilot

enum class MascotCorpo(
    val id: String,
    val rotulo: String,
    val promptImagem: String,
    val promptVoz: String,
    val nivelMinimo: Int = 1,
) {
    ROBO_PEQUENO("robo_pequeno", "Robô Pequeno",
        "cute 3D small robot mascot, white and blue metal, friendly, full body, clean background",
        "voz de robô suave e mecânica", 1),
    GATA_FOFINHA("gata_fofinha", "Gata Fofinha",
        "cute 3D cat girl mascot, fluffy fur, big eyes, friendly, full body, clean background",
        "voz suave e melódica de gata", 1),
    DRAGAO_MIRIM("dragao_mirim", "Dragão Mirim",
        "cute 3D baby dragon mascot, green scales, small wings, friendly, full body, clean background",
        "voz grave e gentil de dragão", 1),

    ALIEN_VERDE("alien_verde", "Alienígena Verde",
        "cute 3D alien mascot, green skin, big black eyes, antenna, friendly, full body, clean background",
        "voz etérea e misteriosa", 3),
    ASTRONAUTA_ESPACO("astronauta_espaco", "Astronauta Espacial",
        "cute 3D astronaut mascot, white space suit, helmet, floating, full body, clean background",
        "voz de comunicação espacial", 3),
    ANJO_LUMINOSO("anjo_luminoso", "Anjo Luminoso",
        "cute 3D angel mascot, white feathers, golden halo, soft glow, friendly, full body, clean background",
        "voz celestial e harmoniosa", 5),

    NINJA_SOMBRA("ninja_sombra", "Ninja da Sombra",
        "cute 3D ninja mascot, black outfit, mask, shuriken, agile pose, full body, clean background",
        "voz rápida e silenciosa", 7),
    CIBORGUE_DOURADO("ciborgue_dourado", "Ciborgue Dourado",
        "cute 3D cyborg mascot, gold and silver metal parts, glowing circuits, full body, clean background",
        "voz sintetizada poderosa", 7),
    FADA_NATUREZA("fada_natureza", "Fada da Natureza",
        "cute 3D fairy mascot, wings, flower dress, glowing dust, nature theme, full body, clean background",
        "voz delicada e mágica", 9),
    SAMURAI_ETERNO("samurai_eterno", "Samurai Eterno",
        "cute 3D samurai mascot, armor, katana, disciplined pose, full body, clean background",
        "voz grave e disciplinada", 9),
    DEMONIO_FOGO("demonio_fogo", "Demônio do Fogo",
        "cute 3D demon mascot, red skin, horns, fire aura, playful, full body, clean background",
        "voz rouca e energética", 10),
    MAGO_COSMICO("mago_cosmico", "Mago Cósmico",
        "cute 3D wizard mascot, starry robe, staff, cosmic magic, wise, full body, clean background",
        "voz sábia e misteriosa", 10),
}

object MascotCorpos {
    fun porId(id: String?): MascotCorpo {
        if (id.isNullOrBlank()) return MascotCorpo.ROBO_PEQUENO
        val limpo = id.trim()
        return MascotCorpo.entries.firstOrNull { it.id.equals(limpo, ignoreCase = true) }
            ?: MascotCorpo.ROBO_PEQUENO
    }

    fun desbloqueadosPara(nivel: Int): List<MascotCorpo> =
        MascotCorpo.entries.filter { it.nivelMinimo <= nivel }.sortedBy { it.nivelMinimo }
}
