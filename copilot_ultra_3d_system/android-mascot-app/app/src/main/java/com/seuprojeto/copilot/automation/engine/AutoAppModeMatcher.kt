package com.seuprojeto.copilot.automation.engine

import android.content.Context
import android.content.pm.PackageManager
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub

/**
 * Detector Automático de Apps por Modo — zero configuração manual.
 *  1. Varre os pacotes instalados e classifica por modo (PackageManager).
 *  2. Aprende em tempo real quais apps você abre com cada modo ativo.
 */
object AutoAppModeMatcher {

    private const val PREFS = "copilot_auto_apps_v10"

    private val REGRAS_DETECCAO = mapOf(
        "TRADERS" to listOf(
            "metatrader", "binance", "tradingview", "investing", "coin", "crypto",
            "broker", "corretora", "btg", "nuinvest", "rico", "clear", "profit"
        ),
        "ESTUDO" to listOf(
            "kindle", "duolingo", "coursera", "udemy", "alura", "pdf", "docs",
            "translate", "tradutor", "classroom", "anki", "wikipedia", "notion"
        ),
        "SOCIAL" to listOf(
            "whatsapp", "telegram", "discord", "instagram", "twitter", "x.android",
            "reddit", "linkedin", "tiktok", "messenger"
        ),
        "TAREFAS" to listOf(
            "calendar", "agenda", "keep", "todo", "trello", "asana", "gmail",
            "outlook", "drive", "sheets", "excel", "clock", "alarme"
        ),
        "SAUDE" to listOf(
            "health", "saude", "fitness", "strava", "workout", "sleep", "sono",
            "water", "agua", "medit"
        ),
        "CRIATIVO" to listOf(
            "canva", "capcut", "lightroom", "snapseed", "sketch", "music",
            "spotify", "youtube", "editor", "photo", "camera"
        ),
        "JOGAR_P2E" to listOf(
            "game", "jogo", "playtoearn", "axie", "pixels", "sunflower", "rollercoin",
            "splinterlands", "wildforest", "atlas", "sandbox", "illuvium", "ronin",
            "phantom", "metamask", "ton", "solana", "rpg", "arena", "quest", "miner"
        )
    )

    @Volatile
    private var cacheMapaModos: Map<String, Set<String>>? = null

    private fun mapaVazio(): MutableMap<String, MutableSet<String>> =
        listOf("LIVRE", "TAREFAS", "TRADERS", "AUTO_COMPLETAR", "ESTUDO", "SOCIAL", "SAUDE", "CRIATIVO", "VIGILANCIA", "JOGAR_P2E")
            .associateWith { mutableSetOf<String>() }
            .toMutableMap()

    /** Escaneia o aparelho e vincula automaticamente todos os apps compatíveis a cada modo. */
    fun sincronizarAppsAutomaticamente(context: Context): Map<String, Set<String>> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val mapa = mapaVazio()

        // 1. Carrega associações já aprendidas pelo uso real
        mapa.keys.forEach { modo ->
            mapa[modo]?.addAll(prefs.getStringSet("auto_apps_$modo", emptySet()) ?: emptySet())
        }

        // 2. Varre os apps instalados e classifica automaticamente
        try {
            val pm = context.packageManager
            val instalados = pm.getInstalledApplications(PackageManager.GET_META_DATA)
            for (appInfo in instalados) {
                val pkg = appInfo.packageName.lowercase()
                if (pkg == context.packageName.lowercase()) continue

                val nomeApp = try {
                    pm.getApplicationLabel(appInfo).toString().lowercase()
                } catch (_: Exception) {
                    pkg
                }

                for ((modo, palavrasChave) in REGRAS_DETECCAO) {
                    if (palavrasChave.any { chave -> pkg.contains(chave) || nomeApp.contains(chave) }) {
                        mapa[modo]?.add(appInfo.packageName)
                        mapa["AUTO_COMPLETAR"]?.add(appInfo.packageName)
                        mapa["VIGILANCIA"]?.add(appInfo.packageName)
                    }
                }
            }
        } catch (_: Exception) {}

        // 3. Persiste silenciosamente
        val editor = prefs.edit()
        mapa.forEach { (modo, pkgs) -> editor.putStringSet("auto_apps_$modo", pkgs) }
        editor.apply()

        val snapshot = mapa.mapValues { it.value.toSet() }
        cacheMapaModos = snapshot
        return snapshot
    }

    /**
     * Aprende sozinho em tempo real: se você abrir um app com um modo ativo,
     * o Copilot vincula esse app automaticamente àquele modo para os próximos usos.
     */
    fun aprenderAppEmUsoNoModoAtual(context: Context, packageNameAtivo: String, modoAtual: String) {
        if (packageNameAtivo.isBlank() || packageNameAtivo == context.packageName) return
        if (modoAtual == "LIVRE" || packageNameAtivo.startsWith("com.android.systemui")) return

        val atual = cacheMapaModos?.get(modoAtual)?.toMutableSet()
            ?: sincronizarAppsAutomaticamente(context)[modoAtual]?.toMutableSet()
            ?: mutableSetOf()

        if (atual.add(packageNameAtivo)) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putStringSet("auto_apps_$modoAtual", atual).apply()
            cacheMapaModos = cacheMapaModos?.toMutableMap()?.apply { put(modoAtual, atual) }

            CentralEventHub.registrar(
                CategoriaEvento.SISTEMA,
                "App Vinculado Automaticamente",
                "$packageNameAtivo associado ao modo $modoAtual"
            )
        }
    }

    /** Retorna os apps vinculados ao modo (auto-detecta na primeira chamada). */
    fun obterAppsDoModo(context: Context, modo: String): Set<String> {
        val mapa = cacheMapaModos ?: sincronizarAppsAutomaticamente(context)
        return mapa[modo] ?: emptySet()
    }
}
