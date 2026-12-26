/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Camada de Inteligência do ciclo — 10/10)
 * ============================================================================
 * Raciocínio local determinístico para decidir o próximo passo do ciclo:
 * espera/anúncio > coleta > missão prioritária > seção > assistir > avançar > pausa.
 * ============================================================================
 */

package com.seuprojeto.copilot

object CopilotInteligencia {

    enum class Acao(val rotulo: String, val prioridade: Int) {
        ESPERA_AD("aguardar/fechar anúncio", 110),
        COLETAR("coletar recompensa", 100),
        MISSAO("missão", 90),
        SECAO("abrir seção", 70),
        ASSISTIR("assistir vídeo", 55),
        AVANCAR("avançar feed", 40),
        PAUSA("pausar ciclo", 0)
    }

    fun escolher(
        coleta: Boolean,
        missao: Boolean,
        secao: Boolean,
        assistir: Boolean,
        avancar: Boolean,
        ad: Boolean,
        boost: Boolean,
        pausado: Boolean = false,
        modoLivre: Boolean = false
    ): Acao {
        if (pausado || modoLivre) return Acao.PAUSA
        if (ad) return Acao.ESPERA_AD
        if (coleta) return Acao.COLETAR
        if (missao) return Acao.MISSAO
        if (secao) return Acao.SECAO
        if (assistir) return Acao.ASSISTIR
        if (avancar || boost) return Acao.AVANCAR
        return Acao.PAUSA
    }

    fun escolherEntreCandidatas(candidatas: Collection<Acao>): Acao =
        candidatas.maxByOrNull { it.prioridade } ?: Acao.PAUSA
}
