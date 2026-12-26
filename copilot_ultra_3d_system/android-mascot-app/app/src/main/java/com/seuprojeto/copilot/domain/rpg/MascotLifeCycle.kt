package com.seuprojeto.copilot.domain.rpg

import android.content.Context
import com.seuprojeto.copilot.CopilotSettings
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub

/**
 * Fases da vida do mascote — começo, meio e fim, com renascimento.
 *
 * O ciclo é medido em dias corridos desde o primeiro contato:
 *  - Filhote  (3 dias)
 *  - Jovem    (8 dias)
 *  - Adulto   (20 dias)
 *  - Maduro   (30 dias)
 *  - Sábio    (39 dias)
 * Total: 100 dias por geração. Ao chegar no fim, o mascote renasce guardando
 * o legado (memória + XP) e recomeça como filhote da nova geração.
 */
enum class FaseVida(
    val titulo: String,
    val emoji: String,
    val dias: Int,
    val escala: Float
) {
    FILHOTE("Filhote", "🐣", 3, 0.86f),
    JOVEM("Jovem", "🌱", 8, 0.94f),
    ADULTO("Adulto", "🔥", 20, 1.00f),
    MADURO("Maduro", "🛡️", 30, 1.02f),
    SABIO("Sábio", "🌙", 39, 0.97f)
}

data class CicloVida(
    val fase: FaseVida,
    val diaNaFase: Int,
    val geracao: Int,
    val diasTotais: Int,
    val diasParaRenascar: Int
) {
    /** Ex.: "🔥 Adulto · dia 4 de 20 · 2ª vida" */
    fun resumo(): String {
        val vida = if (geracao <= 1) "1ª vida" else "${geracao}ª vida"
        return "${fase.emoji} ${fase.titulo} · dia $diaNaFase de ${fase.dias} · $vida"
    }

    fun diasRestantesDeVida(): Int = diasParaRenascar
}

object MascotLifeCycle {

    private const val PREFS = "copilot_life"
    private const val KEY_INICIO = "vida_inicio_ms"
    private const val KEY_GERACAO = "vida_geracao"
    private const val KEY_LEGADO = "vida_legado_dias"

    private const val DIA_MS = 24L * 60L * 60L * 1000L
    private const val INTERVALO_CACHE_MS = 60_000L

    @Volatile private var cache: CicloVida? = null
    @Volatile private var cacheEmMs: Long = 0L

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun inicioMs(context: Context): Long {
        val p = prefs(context)
        val salvo = p.getLong(KEY_INICIO, 0L)
        if (salvo > 0L) return salvo
        val agora = System.currentTimeMillis()
        p.edit().putLong(KEY_INICIO, agora).apply()
        return agora
    }

    /**
     * Lê o ciclo atual. Renova automaticamente quando o fim chega.
     * Sincronizado: duas chamadas concorrentes não podem renascer o mascote
     * duas vezes (geração duplicada + evento duplicado no hub).
     */
    @Synchronized
    fun atualizar(context: Context): CicloVida {
        CopilotSettings.init(context)
        val agora = System.currentTimeMillis()
        cache?.let { if (agora - cacheEmMs < INTERVALO_CACHE_MS) return it }

        val p = prefs(context)
        var inicio = inicioMs(context)
        var geracao = p.getInt(KEY_GERACAO, 1).coerceAtLeast(1)
        var legado = p.getInt(KEY_LEGADO, 0)

        val totalDiasCiclo = FaseVida.entries.sumOf { it.dias }
        var dias = ((agora - inicio) / DIA_MS).toInt().coerceAtLeast(0)
        var renasceu = false

        while (dias >= totalDiasCiclo) {
            dias -= totalDiasCiclo
            inicio += totalDiasCiclo * DIA_MS
            legado += totalDiasCiclo
            geracao += 1
            renasceu = true
        }

        if (renasceu) {
            p.edit()
                .putLong(KEY_INICIO, inicio)
                .putInt(KEY_GERACAO, geracao)
                .putInt(KEY_LEGADO, legado)
                .apply()
            CentralEventHub.registrar(
                CategoriaEvento.SOCIAL_RPG,
                "Renascimento",
                "Nova vida começou (${geracao}ª geração) com $legado dias de memória."
            )
        }

        var restante = dias
        var fase = FaseVida.SABIO
        var diaNaFase = 1
        for (f in FaseVida.entries) {
            if (restante < f.dias) {
                fase = f
                diaNaFase = restante + 1
                break
            }
            restante -= f.dias
        }

        val ciclo = CicloVida(
            fase = fase,
            diaNaFase = diaNaFase,
            geracao = geracao,
            diasTotais = legado + dias,
            diasParaRenascar = (totalDiasCiclo - dias).coerceAtLeast(0)
        )
        cache = ciclo
        cacheEmMs = agora
        return ciclo
    }

    /** Fase atual sem forçar recálculo a cada frame (cache de 1 min). */
    fun faseAtual(context: Context): FaseVida = atualizar(context).fase

    fun esquecerCache() {
        cache = null
        cacheEmMs = 0L
    }
}
