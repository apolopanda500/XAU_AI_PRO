/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Memória Viva Real — 10/10)
 * ============================================================================
 */

package com.seuprojeto.copilot

import android.content.Context

object LivingMemory {

    private const val PREFS = "copilot_living_memory"

    private fun p(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Registra um aprendizado/observação real fechando a conexão SQLite imediatamente. */
    fun registrar(ctx: Context, categoria: String, texto: String) {
        if (texto.isBlank()) return
        val appCtx = ctx.applicationContext
        val db = NeuralMemoryDatabase(appCtx)
        try {
            db.storeMemory(categoria, texto)
        } catch (_: Exception) {
            return
        } finally {
            runCatching { db.close() }
        }
        val chave = "aprendizados_${MissionEngine.hojeSP()}"
        val pref = p(appCtx)
        pref.edit().putInt(chave, pref.getInt(chave, 0) + 1).apply()
    }

    fun aprendizadosHoje(ctx: Context): Int =
        p(ctx).getInt("aprendizados_${MissionEngine.hojeSP()}", 0)

    fun resumoRecente(ctx: Context, limite: Int = 8): List<String> {
        val db = NeuralMemoryDatabase(ctx.applicationContext)
        return try {
            db.getRecentMemories(limite)
        } catch (_: Exception) {
            emptyList()
        } finally {
            runCatching { db.close() }
        }
    }

    /**
     * Fecha o ciclo diário com um resumo 100% baseado em eventos reais e poda chaves antigas.
     */
    @Synchronized
    fun garantirDigestDiario(ctx: Context) {
        val appCtx = ctx.applicationContext
        val pref = p(appCtx)
        val hoje = MissionEngine.hojeSP()
        val chave = "digest_$hoje"
        if (pref.getBoolean(chave, false)) return

        val ads = MissionEngine.progresso(appCtx, "ads", MissionPeriodo.DIA)
        val tarefas = MissionEngine.progresso(appCtx, "tarefas", MissionPeriodo.DIA)
        val comandos = MissionEngine.progresso(appCtx, "cmds", MissionPeriodo.DIA)
        val xp = MissionEngine.progresso(appCtx, "xp", MissionPeriodo.DIA)
        val apps = MissionEngine.appsDistintos(appCtx, MissionPeriodo.DIA)

        if (ads + tarefas + comandos + xp + apps > 0) {
            val texto = "Dia $hoje em São Paulo: $ads anúncios fechados, " +
                "$tarefas recompensas coletadas, $apps apps diferentes, " +
                "$comandos comandos executados e $xp XP."
            val db = NeuralMemoryDatabase(appCtx)
            try {
                db.storeMemory("DIGEST_DIARIO", texto)
            } catch (_: Exception) {
                return
            } finally {
                runCatching { db.close() }
            }
        }

        val chaveAprendHoje = "aprendizados_$hoje"
        val editor = pref.edit().putBoolean(chave, true)
        for (k in pref.all.keys) {
            if ((k.startsWith("digest_") && k != chave) ||
                (k.startsWith("aprendizados_") && k != chaveAprendHoje)
            ) {
                editor.remove(k)
            }
        }
        editor.apply()
    }

    /** Resumo curto para o painel: o que o Copilot aprendeu hoje. */
    fun resumoDoDia(ctx: Context): String {
        val appCtx = ctx.applicationContext
        val ads = MissionEngine.progresso(appCtx, "ads", MissionPeriodo.DIA)
        val tarefas = MissionEngine.progresso(appCtx, "tarefas", MissionPeriodo.DIA)
        val apps = MissionEngine.appsDistintos(appCtx, MissionPeriodo.DIA)
        val comandos = MissionEngine.progresso(appCtx, "cmds", MissionPeriodo.DIA)
        val xp = MissionEngine.progresso(appCtx, "xp", MissionPeriodo.DIA)
        if (ads + tarefas + apps + comandos + xp == 0) {
            return "Ainda sem eventos hoje. Use o celular normalmente que eu registro tudo."
        }
        return "$ads anúncios · $tarefas recompensas · $apps apps · $comandos comandos · $xp XP"
    }
}
