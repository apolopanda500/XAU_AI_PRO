package com.seuprojeto.copilot;

/**
 * Estado facial e gestual do mascote em tempo real (10/10).
 */
public final class MascotExpressao {
    public float olharX = 0f;
    public float olharY = 0f;
    public float bocaAbertura = 0f;
    public float aceno = 0f;
    public float tempo = 0f;

    public void reset() {
        olharX = 0f;
        olharY = 0f;
        bocaAbertura = 0f;
        aceno = 0f;
        tempo = 0f;
    }

    public void clamp() {
        olharX = Math.max(-1f, Math.min(1f, olharX));
        olharY = Math.max(-1f, Math.min(1f, olharY));
        bocaAbertura = Math.max(0f, Math.min(1f, bocaAbertura));
        aceno = Math.max(0f, Math.min(1f, aceno));
    }
}
