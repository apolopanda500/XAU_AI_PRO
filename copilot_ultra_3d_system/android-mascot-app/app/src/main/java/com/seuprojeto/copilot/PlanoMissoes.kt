/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Mini-plano ao vivo de missões — 10/10)
 * ============================================================================
 */

package com.seuprojeto.copilot

import android.content.Context
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import org.json.JSONArray
import org.json.JSONObject

object PlanoMissoes {

    private const val PREFS = "copilot_ciclo"
    private const val KEY_PLANO = "plano_json"
    private const val KEY_CONCLUIDAS_HOJE = "plano_concluidas_hoje"
    private const val KEY_DIA = "plano_dia"

    data class Passo(
        val titulo: String,
        val feito: Int,
        val alvo: Int,
        val valor: Double,
        val score: Double,
        val concluida: Boolean,
    )

    private fun p(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized
    fun reconstruir(ctx: Context) {
        val appCtx = ctx.applicationContext
        val pref = p(appCtx)
        val mapa = SafeReadingGuard.parseJsonSeguro(pref.getString("missoes", "{}").orEmpty()) ?: return
        if (mapa.length() == 0) return

        val passos = mapa.keys().asSequence()
            .mapNotNull { mapa.optJSONObject(it) }
            .filter { it.optInt("alvo", 0) > 0 }
            .map { o ->
                val feito = o.optInt("feito")
                val alvo = o.optInt("alvo")
                Passo(
                    titulo = o.optString("titulo").take(60),
                    feito = feito,
                    alvo = alvo,
                    valor = o.optDouble("valor", 0.0),
                    score = o.optDouble("score", 0.0),
                    concluida = feito >= alvo,
                )
            }
            .sortedWith(compareBy({ it.concluida }, { -it.score }))
            .take(8)
            .toList()

        val hoje = MissionEngine.hojeSP()
        val editor = pref.edit()
        if (pref.getString(KEY_DIA, "") != hoje) {
            editor.putString(KEY_DIA, hoje).putInt(KEY_CONCLUIDAS_HOJE, 0)
        }

        val arr = JSONArray()
        passos.forEach { s ->
            arr.put(
                JSONObject().apply {
                    put("titulo", s.titulo)
                    put("feito", s.feito)
                    put("alvo", s.alvo)
                    put("valor", s.valor)
                    put("score", s.score)
                    put("concluida", s.concluida)
                }
            )
        }
        editor.putString(KEY_PLANO, arr.toString()).apply()
    }

    @Synchronized
    fun registrarConclusao(ctx: Context, titulo: String) {
        val appCtx = ctx.applicationContext
        val pref = p(appCtx)
        val hoje = MissionEngine.hojeSP()
        val atual = if (pref.getString(KEY_DIA, "") == hoje) pref.getInt(KEY_CONCLUIDAS_HOJE, 0) else 0
        pref.edit()
            .putString(KEY_DIA, hoje)
            .putInt(KEY_CONCLUIDAS_HOJE, atual + 1)
            .apply()
        runCatching { ScreenEventLog.registrar("TAREFA", "plano · concluída: ${titulo.take(40)}") }
    }

    fun resumo(ctx: Context): String {
        val pref = p(ctx)
        val raw = pref.getString(KEY_PLANO, "").orEmpty()
        if (raw.isBlank()) return "Plano ao vivo: aguardando leitura da página de missões…"
        val arr = SafeReadingGuard.parseJsonArraySeguro(raw) ?: return "Plano ao vivo: montando…"
        if (arr.length() == 0) return "Plano ao vivo: nenhuma missão com valor detectada ainda."

        val foco = pref.getString("foco_missao", "").orEmpty().trim()
        val sb = StringBuilder()
        var pendentes = 0
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val feito = o.optInt("feito")
            val alvo = o.optInt("alvo")
            val pct = if (alvo > 0) (feito * 100 / alvo) else 0
            val titulo = o.optString("titulo").take(38)
            val concluida = o.optBoolean("concluida")
            if (!concluida) pendentes++
            val ehFoco = foco.isNotEmpty() && titulo.startsWith(foco.take(12), ignoreCase = true)
            val marca = when {
                concluida -> "✅"
                ehFoco -> "▶"
                else -> "○"
            }
            sb.append("$marca $pct% · $titulo\n")
        }
        val feitasHoje = if (pref.getString(KEY_DIA, "") == MissionEngine.hojeSP()) {
            pref.getInt(KEY_CONCLUIDAS_HOJE, 0)
        } else 0
        sb.append("— $pendentes pendente(s) · $feitasHoje concluída(s) hoje")
        return sb.toString().trimEnd()
    }

    fun passoAtual(ctx: Context): String =
        p(ctx).getString("foco_missao", "").orEmpty().ifBlank { "nenhuma oferta priorizada" }
}
