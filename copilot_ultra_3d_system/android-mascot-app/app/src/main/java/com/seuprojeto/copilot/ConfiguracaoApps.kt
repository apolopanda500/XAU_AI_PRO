/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Configuração de Apps por Modo — 10/10)
 * ============================================================================
 * O usuário escolhe qual app instalado cada modo utiliza. Sem pacotes fixos.
 * ============================================================================
 */
package com.seuprojeto.copilot

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import java.util.Locale

object ConfiguracaoApps {
    private const val PREFS = "copilot_config_apps"
    private const val CACHE_TTL_MS = 30_000L

    @Volatile private var cacheApps: List<Pair<String, String>> = emptyList()
    @Volatile private var cacheAppsMs: Long = 0L

    private fun p(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Lista apenas aplicativos reais com ícone abrível no launcher (exceto o próprio Copilot). Cache de 30s. */
    fun appsInstalados(ctx: Context, forcarAtualizacao: Boolean = false): List<Pair<String, String>> {
        val agora = SystemClock.elapsedRealtime()
        if (!forcarAtualizacao && cacheApps.isNotEmpty() && (agora - cacheAppsMs) < CACHE_TTL_MS) {
            return cacheApps
        }
        val appCtx = ctx.applicationContext
        val pm = appCtx.packageManager
        val lista = runCatching {
            pm.getInstalledApplications(0)
                .filter { it.packageName != appCtx.packageName }
                .filter { pm.getLaunchIntentForPackage(it.packageName) != null }
                .map { info ->
                    val label = runCatching { pm.getApplicationLabel(info).toString().trim() }
                        .getOrDefault(info.packageName)
                    info.packageName to label
                }
                .sortedBy { it.second.lowercase(Locale.ROOT) }
        }.getOrDefault(emptyList())
        if (lista.isNotEmpty()) {
            cacheApps = lista
            cacheAppsMs = agora
        }
        return lista
    }

    /** App configurado para um modo (ou null se não configurado). */
    fun appDoModo(ctx: Context, modo: ModoTrabalho): String? =
        p(ctx).getString("app_${modo.id}", null)

    /** Nome amigável do app configurado para um modo. */
    fun nomeAppDoModo(ctx: Context, modo: ModoTrabalho): String {
        val appCtx = ctx.applicationContext
        val pkg = appDoModo(appCtx, modo) ?: return "Não configurado"
        return runCatching {
            val info = appCtx.packageManager.getApplicationInfo(pkg, 0)
            appCtx.packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(pkg)
    }

    /** Configura o app de um modo. */
    fun configurar(ctx: Context, modo: ModoTrabalho, packageName: String) {
        val appCtx = ctx.applicationContext
        val pkgLimpo = packageName.trim()
        if (pkgLimpo.isEmpty()) return
        p(appCtx).edit().putString("app_${modo.id}", pkgLimpo).apply()
        runCatching { LivingMemory.registrar(appCtx, "CONFIG", "Modo ${modo.rotulo} → app $pkgLimpo") }
    }

    /** Remove a configuração de um modo. */
    fun remover(ctx: Context, modo: ModoTrabalho) {
        p(ctx).edit().remove("app_${modo.id}").apply()
    }

    /** Resumo de todas as configurações. */
    fun resumo(ctx: Context): String {
        val appCtx = ctx.applicationContext
        return ModoTrabalho.entries.joinToString("\n") { m ->
            "${m.icone} ${m.rotulo}: ${nomeAppDoModo(appCtx, m)}"
        }
    }
}
