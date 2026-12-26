/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Ciclo de Vida — 10/10)
 * ============================================================================
 * Cadeia contínua de domínios com renovação diária no horário de Brasília.
 * ============================================================================
 */
package com.seuprojeto.copilot

import android.content.Context
import android.content.SharedPreferences
import android.util.Log

object CicloVida {

    private const val TAG = "CicloVida"
    private const val PREFS = "copilot_vida"

    enum class Dominio(val rotulo: String) {
        TRABALHO("Trabalho"),
        APRENDIZADO("Aprendizado"),
        ANUNCIOS("Anúncios"),
        MISSOES("Missões"),
        SOCIAL("Social"),
        SAUDE("Saúde"),
        NEGOCIOS("Negócios")
    }

    private val ORDEM = listOf(
        Dominio.TRABALHO, Dominio.MISSOES, Dominio.ANUNCIOS,
        Dominio.APRENDIZADO, Dominio.SOCIAL, Dominio.SAUDE, Dominio.NEGOCIOS
    )

    private fun p(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized
    fun dominioAtual(ctx: Context): Dominio {
        val appCtx = ctx.applicationContext
        val prefs = p(appCtx)
        val dia = MissionEngine.hojeSP()
        if (prefs.getString("dia", "") != dia) {
            prefs.edit()
                .putString("dia", dia)
                .putInt("idx_dominio", 0)
                .putLong("ciclos", 0L)
                .putLong("ultima_rotacao", System.currentTimeMillis())
                .apply()
            runCatching { LivingMemory.registrar(appCtx, "VIDA", "Novo dia $dia — ciclo renovado.") }
            return ORDEM[0]
        }
        val idx = prefs.getInt("idx_dominio", 0).coerceIn(0, ORDEM.size - 1)
        return ORDEM[idx]
    }

    @Synchronized
    fun avancarDominio(ctx: Context) {
        val appCtx = ctx.applicationContext
        dominioAtual(appCtx) // garante virada diária antes de incrementar
        val prefs = p(appCtx)
        val novoIdx = (prefs.getInt("idx_dominio", 0) + 1) % ORDEM.size
        val novoCiclo = prefs.getLong("ciclos", 0L) + 1L
        prefs.edit()
            .putInt("idx_dominio", novoIdx)
            .putLong("ciclos", novoCiclo)
            .putLong("ultima_rotacao", System.currentTimeMillis())
            .apply()
        Log.i(TAG, "domínio → ${ORDEM[novoIdx].rotulo} · ciclo $novoCiclo")
    }

    fun ciclosInfinitos(ctx: Context): Long = p(ctx).getLong("ciclos", 0L)

    fun resumo(ctx: Context): String {
        val appCtx = ctx.applicationContext
        val d = dominioAtual(appCtx)
        return "Domínio: ${d.rotulo} · ciclos: ${ciclosInfinitos(appCtx)} · dia: ${MissionEngine.hojeSP()}"
    }
}
