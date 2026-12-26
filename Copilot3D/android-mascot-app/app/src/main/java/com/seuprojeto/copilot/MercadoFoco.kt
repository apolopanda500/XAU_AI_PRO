package com.seuprojeto.copilot

import android.content.Context
import java.text.Normalizer
import java.util.Locale

/**
 * Fonte única do ativo em foco no app (10/10).
 * Lê apenas a seleção real feita pelo usuário na aba MERCADO sem fallback fixo.
 */
object MercadoFoco {

    private const val PREFS_SETUP = "copilot_setup_prefs"
    private const val PREFS_GERAL = "copilot_prefs"

    private val RE_ACENTOS = Regex("\\p{M}+")

    private val REGRAS_SIMBOLOS: List<Pair<String, Regex>> by lazy {
        listOf(
            "XAUUSD" to listOf("xauusd", "xau", "ouro", "gold"),
            "XAGUSD" to listOf("xagusd", "xag", "prata", "silver"),
            "BTCUSD" to listOf("btcusd", "btc", "bitcoin"),
            "ETHUSD" to listOf("ethusd", "eth", "ethereum"),
            "BNBUSD" to listOf("bnbusd", "bnb", "binancecoin"),
            "SOLUSD" to listOf("solusd", "solana"),
            "XRPUSD" to listOf("xrpusd", "xrp", "ripple"),
            "ADAUSD" to listOf("adausd", "cardano"),
            "EURUSD" to listOf("eurusd", "euro"),
            "GBPUSD" to listOf("gbpusd", "libra", "gbp"),
            "USDJPY" to listOf("usdjpy", "iene", "jpy"),
            "WTI" to listOf("wti", "petroleo", "oil"),
            "Brent" to listOf("brent"),
            "NAS100" to listOf("nas100", "nasdaq"),
            "US30" to listOf("us30", "dow", "dowjones"),
            "US500" to listOf("us500", "sp500", "s&p")
        ).map { (simbolo, termos) ->
            val pattern = termos.joinToString("|") { "\\b" + Regex.escape(it) + "\\b" }
            simbolo to Regex(pattern)
        }
    }

    fun simboloAtual(context: Context): String {
        val appCtx = context.applicationContext
        val setup = appCtx.getSharedPreferences(PREFS_SETUP, Context.MODE_PRIVATE)
            .getString("foco_ativo", "").orEmpty().trim()
        if (setup.isNotEmpty()) return setup
        return appCtx.getSharedPreferences(PREFS_GERAL, Context.MODE_PRIVATE)
            .getString("simbolo_ativo_mercado", "").orEmpty().trim()
    }

    /** Mapeia menções naturais no texto para o símbolo real do universo do app. */
    fun simboloMencionado(texto: String): String? {
        if (texto.isBlank()) return null
        val low = Normalizer.normalize(texto.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(RE_ACENTOS, "")
        for ((simbolo, regex) in REGRAS_SIMBOLOS) {
            if (regex.containsMatchIn(low)) return simbolo
        }
        return null
    }

    fun formatarPreco(valor: Double): String {
        if (valor <= 0.0 || !valor.isFinite()) return "—"
        return when {
            valor >= 100.0 -> String.format(Locale.US, "%,.2f", valor)
            valor >= 1.0 -> String.format(Locale.US, "%.4f", valor)
            else -> String.format(Locale.US, "%.6f", valor)
        }
    }

    fun formatarVariacao(pct: Double): String {
        if (!pct.isFinite()) return "—"
        return (if (pct >= 0) "+" else "") + String.format(Locale.US, "%.2f", pct) + "%"
    }
}
