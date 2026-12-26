/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Espelhamento Comportamental Humano)
 * ============================================================================
 * Aprende vocabulario, ritmo e horarios do dono humano (localmente, sem nuvem)
 * para o mascote pensar e falar cada vez mais parecido com ele.
 * ============================================================================
 */
package com.seuprojeto.copilot.data.memory

import android.content.Context
import org.json.JSONObject
import java.util.Calendar
import java.util.TimeZone

class HumanMirroringEngine(private val context: Context) {

    private val prefs = context.getSharedPreferences("copilot_human_mirror_v8", Context.MODE_PRIVATE)

    private val stopwords = setOf(
        "para", "como", "mais", "menos", "muito", "isso", "esse", "esta", "aqui",
        "agora", "quero", "pode", "fazer", "tudo", "sobre", "entre", "quando", "onde",
        "html", "json", "http", "https", "true", "false", "null", "void"
    )

    /** Aprende vocabulario natural do usuario ignorando comandos tecnicos (/) e stopwords. */
    fun observarTextoDoDono(texto: String) {
        val limpo = texto.trim()
        if (limpo.isBlank() || limpo.startsWith("/") || limpo.startsWith("$")) return

        val palavras = limpo.lowercase()
            .replace(Regex("[^a-z0-9áéíóúãõç\\s]"), " ")
            .split("\\s+".toRegex())
            .filter { it.length >= 4 && it !in stopwords && !it.all(Char::isDigit) }

        if (palavras.isEmpty()) return

        val vocabJson = runCatching { JSONObject(prefs.getString("vocabulario_dono", "{}")) }
            .getOrDefault(JSONObject())

        for (p in palavras) {
            vocabJson.put(p, vocabJson.optInt(p, 0) + 1)
        }

        // Mantem no maximo as 120 palavras mais frequentes para nao inflar as preferencias
        val enxuto = podarVocabulario(vocabJson, 120)
        prefs.edit().putString("vocabulario_dono", enxuto.toString()).apply()
    }

    /** Registra o ritmo de interacao (toques rapidos vs. pausados) e o turno do dia favorito. */
    fun observarGestoEHorario(duracaoToqueMs: Long, modoAtivo: String) {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("America/Sao_Paulo"))
        val hora = cal.get(Calendar.HOUR_OF_DAY)
        val turno = when {
            hora in 5..11 -> "MANHA"
            hora in 12..17 -> "TARDE"
            hora in 18..23 -> "NOITE"
            else -> "MADRUGADA"
        }

        val estiloGesto = if (duracaoToqueMs < 180L) "AGIL_E_DIRETO" else "CALMO_E_OBSERVADOR"
        val chaveModo = "uso_modo_$modoAtivo"

        prefs.edit()
            .putString("turno_favorito_dono", turno)
            .putString("estilo_gesto_dono", estiloGesto)
            .putInt(chaveModo, prefs.getInt(chaveModo, 0) + 1)
            .apply()
    }

    /** Gera um perfil vivo de espelhamento para injetar no prompt da IA. */
    fun gerarPromptDeEspelhamentoHumano(): String {
        val vocabJson = runCatching { JSONObject(prefs.getString("vocabulario_dono", "{}")) }
            .getOrDefault(JSONObject())

        val topPalavras = ArrayList<Pair<String, Int>>()
        val keys = vocabJson.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            topPalavras.add(Pair(k, vocabJson.optInt(k, 1)))
        }

        val giriasFavoritas = topPalavras
            .sortedByDescending { it.second }
            .take(6)
            .joinToString(", ") { it.first }
            .ifEmpty { "foco, evoluir, bora, sistema" }

        val turno = prefs.getString("turno_favorito_dono", "NOITE")
        val gesto = prefs.getString("estilo_gesto_dono", "AGIL_E_DIRETO")

        return "Voce esta aprendendo a ser como seu dono humano. " +
            "Palavras e expressoes que seu dono mais usa: [$giriasFavoritas]. " +
            "Ritmo do seu dono: $gesto | Horario mais ativo: $turno. " +
            "Imite sutilmente o jeito de falar, os ideais e a energia do seu dono humano em 1 frase curta e natural."
    }

    private fun podarVocabulario(json: JSONObject, limite: Int): JSONObject {
        if (json.length() <= limite) return json
        val lista = mutableListOf<Pair<String, Int>>()
        val keys = json.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            lista.add(k to json.optInt(k, 1))
        }
        val novo = JSONObject()
        lista.sortedByDescending { it.second }.take(limite).forEach { (k, v) ->
            novo.put(k, v)
        }
        return novo
    }
}
