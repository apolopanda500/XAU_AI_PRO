/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Roupas e Guarda-roupa do Mascote — 10/10)
 * ============================================================================
 */

package com.seuprojeto.copilot

enum class MascotRoupa(
    val id: String,
    val rotulo: String,
    val descricao: String,
    val corPredominante: String,
    val nivelMinimo: Int = 1,
) {
    AVENTUREIRO("aventureiro", "Aventureiro", "roupa de explorador com mochila", "marrom e verde", 1),
    PILOTO("piloto", "Piloto", "macacão de voo com capacete", "laranja e branco", 1),
    COZINHEIRO("cozinheiro", "Cozinheiro", "touca branca e avental", "branco", 1),

    CAVALHEIRO("cavaleiro", "Cavaleiro", "armadura medieval com capa", "prata e vermelho", 3),
    BRUXO("bruxo", "Bruxo", "toga com capuz e varinha", "roxo e preto", 3),
    PIRATA("pirata", "Pirata", "roupa de pirata com tapa-olho e chapéu", "preto e dourado", 5),
    SUPER_HEROI("super_heroi", "Super-Herói", "capa e traje com emblema", "azul e vermelho", 5),

    SENHOR_TEMPO("senhor_tempo", "Senhor do Tempo", "toga com relógios e engrenagens", "dourado e azul", 7),
    ICE_QUEEN("ice_queen", "Rainha do Gelo", "vestido de gelo e cristal", "azul claro e branco", 7),
    REINA_ELFICA("reina_elfica", "Rainha Élfica", "vestido folhado com arco e flecha", "verde esmeralda", 9),
    IMPERADOR("imperador", "Imperador", "armadura imperial com cetro", "roxo e ouro", 9),
    DEUS_COSMICO("deus_cosmico", "Deus Cósmico", "toga estelar com galáxia no tecido", "preto estrelado", 10),
}

object MascotRoupas {
    fun porId(id: String?): MascotRoupa {
        if (id.isNullOrBlank()) return MascotRoupa.AVENTUREIRO
        val limpo = id.trim()
        return MascotRoupa.entries.firstOrNull { it.id.equals(limpo, ignoreCase = true) }
            ?: MascotRoupa.AVENTUREIRO
    }

    fun desbloqueadasPara(nivel: Int): List<MascotRoupa> =
        MascotRoupa.entries.filter { it.nivelMinimo <= nivel }.sortedBy { it.nivelMinimo }

    fun promptComCorpo(roupa: MascotRoupa, corpo: MascotCorpo): String =
        "cute 3D mascot character, ${corpo.rotulo}, wearing ${roupa.descricao}, color ${roupa.corPredominante}, full body, clean background, high quality, game asset"
}
