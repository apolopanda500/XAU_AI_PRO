package com.seuprojeto.copilot;

import java.util.Locale;

/**
 * TIPOS DE MASCOTE (silhuetas desenhadas no Canvas — 10/10).
 */
public enum TiposMascote {
    ROBO("Robô"),
    GATA("Gata"),
    DRAGAO("Dragão"),
    ALIEN("Alienígena"),
    ASTRONAUTA("Astronauta"),
    ANJO("Anjo"),
    NINJA("Ninja"),
    CIBORGUE("Ciborgue"),
    FADA("Fada"),
    DEMONIO("Demônio"),
    SAMURAI("Samurai"),
    MAGO("Mago");

    public final String rotulo;

    TiposMascote(String rotulo) {
        this.rotulo = rotulo;
    }

    public static TiposMascote porNome(String nome) {
        if (nome == null) return ROBO;
        String limpo = nome.trim().toUpperCase(Locale.ROOT);
        for (TiposMascote t : values()) {
            if (t.name().equals(limpo) || t.rotulo.toUpperCase(Locale.ROOT).equals(limpo)) {
                return t;
            }
        }
        return ROBO;
    }
}
