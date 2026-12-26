package com.seuprojeto.copilot.ui.design

import android.content.Context

/**
 * Camada central de localização e padronização terminológica (PT-BR / EN / ES).
 * Mantém uma única fonte de verdade para rótulos de navegação e status,
 * eliminando strings soltas e termos técnicos inconsistentes.
 */
object UnifiedLocalizationAndGlossaryEngine {

    private const val PREFS = "copilot_prefs"
    private const val KEY_IDIOMA = "app_idioma_codigo" // "PT", "EN", "ES"

    fun obterIdioma(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_IDIOMA, "PT")?.uppercase()?.takeIf { it in IDIOMAS } ?: "PT"

    fun definirIdioma(context: Context, codigo: String) {
        val lang = codigo.uppercase()
        if (lang !in IDIOMAS) return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_IDIOMA, lang).apply()
    }

    fun texto(context: Context, chave: String): String {
        val lang = obterIdioma(context)
        return DICIONARIO[chave]?.get(lang)
            ?: DICIONARIO[chave]?.get("PT")
            ?: chave
    }

    private val IDIOMAS = setOf("PT", "EN", "ES")

    private val DICIONARIO = mapOf(
        "tab_nucleo" to mapOf("PT" to "Núcleo", "EN" to "Core", "ES" to "Núcleo"),
        "tab_arena" to mapOf("PT" to "Arena", "EN" to "Arena", "ES" to "Arena"),
        "tab_terminal" to mapOf("PT" to "Terminal", "EN" to "Terminal", "ES" to "Terminal"),
        "tab_mercado" to mapOf("PT" to "Mercado", "EN" to "Market", "ES" to "Mercado"),
        "tab_ajustes" to mapOf("PT" to "Ajustes", "EN" to "Settings", "ES" to "Ajustes"),
        "status_online" to mapOf(
            "PT" to "ONLINE · TEMPO REAL",
            "EN" to "ONLINE · REAL-TIME",
            "ES" to "EN LÍNEA · TIEMPO REAL"
        ),
        "status_offline" to mapOf(
            "PT" to "OFFLINE · CACHE LOCAL",
            "EN" to "OFFLINE · LOCAL CACHE",
            "ES" to "SIN CONEXIÓN · CACHÉ"
        ),
        "disclaimer_mercado" to mapOf(
            "PT" to "Análise técnica e macroeconômica educacional · Sem execução de ordens reais",
            "EN" to "Educational technical & macro analysis · No live order execution",
            "ES" to "Análisis técnico y macro educativo · Sin ejecución de órdenes reales"
        ),
        "eco_ativo" to mapOf(
            "PT" to "ECO REAL ATIVO",
            "EN" to "REAL ECO ACTIVE",
            "ES" to "ECO REAL ACTIVO"
        ),
        "performance_maxima" to mapOf(
            "PT" to "PERFORMANCE MÁXIMA",
            "EN" to "MAX PERFORMANCE",
            "ES" to "MÁXIMO RENDIMIENTO"
        )
    )
}
