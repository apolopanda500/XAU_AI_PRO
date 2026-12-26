package com.seuprojeto.copilot;

import java.util.Locale;

/**
 * GÊNERO DO MASCOTE (10/10).
 *
 * Influencia o timbre da voz, o nome sugerido e detalhes visuais
 * (laço, cílios, bigode) desenhados no Canvas.
 */
public enum GeneroMascote {
    FEMININO("Feminino", 1.28f),
    MASCULINO("Masculino", 0.88f),
    NEUTRO("Neutro", 1.05f);

    public final String rotulo;
    public final float tomVozPadrao;

    GeneroMascote(String rotulo, float tomVozPadrao) {
        this.rotulo = rotulo;
        this.tomVozPadrao = tomVozPadrao;
    }

    public static GeneroMascote porNome(String nome) {
        if (nome == null) return NEUTRO;
        String limpo = nome.trim().toUpperCase(Locale.ROOT);
        for (GeneroMascote g : values()) {
            if (g.name().equals(limpo) || g.rotulo.toUpperCase(Locale.ROOT).equals(limpo)) {
                return g;
            }
        }
        return NEUTRO;
    }
}
