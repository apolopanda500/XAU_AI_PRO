package com.seuprojeto.copilot.configuracoes

import android.content.Context
import com.seuprojeto.copilot.automation.engine.AutoLanguageDetectorAndTranslator
import java.util.Locale

object GlobalLocalizationEngine {

    private const val PREFS = "copilot_prefs"
    private const val KEY_IDIOMA = "app_idioma_preferido"

    enum class IdiomaSuportado { PT, EN, ES }

    @Volatile
    private var idiomaOverride: IdiomaSuportado? = null

    fun definirIdiomaPreferido(context: Context, idioma: IdiomaSuportado?) {
        idiomaOverride = idioma
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_IDIOMA, idioma?.name ?: "AUTO")
            .apply()
    }

    fun carregarPreferenciaSalva(context: Context) {
        val salvo = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_IDIOMA, "PT") ?: "PT"
        idiomaOverride = IdiomaSuportado.entries.firstOrNull { it.name == salvo }
    }

    fun detectarIdiomaDispositivo(): IdiomaSuportado {
        idiomaOverride?.let { return it }
        val lang = Locale.getDefault().language.lowercase(Locale.US)
        return when {
            lang.startsWith("es") -> IdiomaSuportado.ES
            lang.startsWith("en") -> IdiomaSuportado.EN
            else -> IdiomaSuportado.PT
        }
    }

    fun texto(chave: String): String {
        val idioma = detectarIdiomaDispositivo()
        return dicionario[chave]?.get(idioma) ?: dicionario[chave]?.get(IdiomaSuportado.PT) ?: chave
    }

    /** Traduz mensagens dinâmicas externas (logs, calendário, avisos) quando o idioma ativo é PT. */
    fun traduzirDinamico(textoExterno: String): String {
        return if (detectarIdiomaDispositivo() == IdiomaSuportado.PT) {
            AutoLanguageDetectorAndTranslator.traduzirAutomaticamenteParaPtBr(textoExterno)
        } else {
            textoExterno
        }
    }

    private val dicionario = mapOf(
        "ABA_NUCLEO" to mapOf(IdiomaSuportado.PT to "Núcleo", IdiomaSuportado.EN to "Core", IdiomaSuportado.ES to "Núcleo"),
        "ABA_ARENA" to mapOf(IdiomaSuportado.PT to "Arena", IdiomaSuportado.EN to "Arena", IdiomaSuportado.ES to "Arena"),
        "ABA_TERMINAL" to mapOf(IdiomaSuportado.PT to "Terminal", IdiomaSuportado.EN to "Terminal", IdiomaSuportado.ES to "Terminal"),
        "ABA_MERCADO" to mapOf(IdiomaSuportado.PT to "Mercado", IdiomaSuportado.EN to "Market", IdiomaSuportado.ES to "Mercado"),
        "ABA_AJUSTES" to mapOf(IdiomaSuportado.PT to "Ajustes", IdiomaSuportado.EN to "Settings", IdiomaSuportado.ES to "Ajustes"),
        "BTN_ATUALIZAR" to mapOf(IdiomaSuportado.PT to "Atualizar", IdiomaSuportado.EN to "Refresh", IdiomaSuportado.ES to "Actualizar"),
        "BTN_ENVIAR_ORDEM" to mapOf(IdiomaSuportado.PT to "Enviar Ordem", IdiomaSuportado.EN to "Send Order", IdiomaSuportado.ES to "Enviar Orden"),
        "TITULO_CONQUISTAS" to mapOf(
            IdiomaSuportado.PT to "🏅 Títulos, Conquistas & Habilidades",
            IdiomaSuportado.EN to "🏅 Titles, Achievements & Skills",
            IdiomaSuportado.ES to "🏅 Títulos, Logros y Habilidades"
        ),
        "BTN_COMPARTILHAR" to mapOf(
            IdiomaSuportado.PT to "📲 Compartilhar App",
            IdiomaSuportado.EN to "📲 Share App",
            IdiomaSuportado.ES to "📲 Compartir App"
        )
    )
}
