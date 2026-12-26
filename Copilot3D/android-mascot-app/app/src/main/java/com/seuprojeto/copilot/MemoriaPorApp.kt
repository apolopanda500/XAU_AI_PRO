/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Memória por App — 10/10)
 * ============================================================================
 */
package com.seuprojeto.copilot

import android.content.Context
import android.content.SharedPreferences
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object MemoriaPorApp {
    private const val PREFS = "copilot_memoria_app"
    private val TZ_BR = TimeZone.getTimeZone("America/Sao_Paulo")
    private val LOCALE_BR = Locale("pt", "BR")

    private fun p(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    data class Licao(val app: String, val acao: String, val resultado: String, val ts: Long)

    @Synchronized
    fun registrar(ctx: Context, app: String, acao: String, resultado: String) {
        val appLimpo = app.trim()
        if (appLimpo.isEmpty() || acao.isBlank()) return
        val appCtx = ctx.applicationContext
        val key = "licoes_$appLimpo"
        val arr = SafeReadingGuard.parseJsonArraySeguro(p(appCtx).getString(key, "[]")) ?: JSONArray()
        arr.put(
            JSONObject().apply {
                put("acao", acao.trim().take(200))
                put("resultado", resultado.trim().take(200))
                put("ts", System.currentTimeMillis())
            }
        )
        val trimmed = if (arr.length() > 50) {
            JSONArray().also { n ->
                for (i in arr.length() - 50 until arr.length()) n.put(arr.opt(i))
            }
        } else arr

        p(appCtx).edit().putString(key, trimmed.toString()).apply()
        runCatching { LivingMemory.registrar(appCtx, "APP:$appLimpo", "$acao → $resultado") }
    }

    fun licoes(ctx: Context, app: String, limite: Int = 10): List<Licao> {
        val appLimpo = app.trim()
        if (appLimpo.isEmpty()) return emptyList()
        val arr = SafeReadingGuard.parseJsonArraySeguro(p(ctx).getString("licoes_$appLimpo", "[]")) ?: return emptyList()
        val out = ArrayList<Licao>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out.add(Licao(appLimpo, o.optString("acao"), o.optString("resultado"), o.optLong("ts")))
        }
        return out.takeLast(limite.coerceAtLeast(1))
    }

    fun xpPorApp(ctx: Context, app: String): Int {
        val appLimpo = app.trim()
        return if (appLimpo.isEmpty()) 0 else p(ctx).getInt("xp_$appLimpo", 0)
    }

    @Synchronized
    fun addXp(ctx: Context, app: String, xp: Int) {
        val appLimpo = app.trim()
        val ganho = xp.coerceAtLeast(0)
        if (appLimpo.isEmpty() || ganho == 0) return
        val appCtx = ctx.applicationContext
        p(appCtx).edit().putInt("xp_$appLimpo", xpPorApp(appCtx, appLimpo) + ganho).apply()
    }

    fun resumo(ctx: Context, app: String): String {
        val appCtx = ctx.applicationContext
        val l = licoes(appCtx, app, 5)
        val xp = xpPorApp(appCtx, app)
        val fmt = SimpleDateFormat("HH:mm", LOCALE_BR).apply { timeZone = TZ_BR }
        return "App: $app · XP: $xp · lições: ${l.size}\n" +
            l.joinToString("\n") { "  [${fmt.format(Date(it.ts))}] ${it.acao} → ${it.resultado}" }
    }

    fun todosApps(ctx: Context): List<String> =
        p(ctx).all.keys.filter { it.startsWith("licoes_") }.map { it.removePrefix("licoes_") }.sorted()
}
