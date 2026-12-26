/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Vozes IA Gratuitas do Mascote — 10/10)
 * ============================================================================
 */

package com.seuprojeto.copilot

import org.json.JSONObject
import java.net.URLEncoder

enum class ProvedorVozGratis(val id: String, val rotulo: String) {
    POLLINATIONS("pollinations", "Pollinations.ai (TTS gratuito)"),
    PUTER_POLLY("puter_polly", "Puter.ai / AWS Polly"),
    PUTER_GEMINI("puter_gemini", "Puter.ai / Google Gemini TTS"),
    PUTER_XAI("puter_xai", "Puter.ai / xAI Grok TTS"),
    PUTER_SPEECHIFY("puter_speechify", "Puter.ai / Speechify"),
}

object MascotVozes {

    val VOZES_POLLINATIONS = listOf(
        "alloy", "echo", "fable", "onyx", "nova", "shimmer",
        "ash", "ballad", "coral", "sage", "verse",
        "rachel", "bella", "charlotte", "sarah", "emily", "lily",
        "matilda", "adam", "arnold", "josh", "sam", "daniel",
        "charlie", "james", "george", "brian", "callum", "liam",
        "fin", "antoni"
    )

    val VOZES_PUTER_POLLY = listOf(
        "Joanna", "Matthew", "Ivy", "Joey", "Justin", "Kendra", "Kimberly", "Salli"
    )

    val VOZES_PUTER_GEMINI = listOf(
        "Puck", "Charon", "Kore", "Fenrir", "Aoede"
    )

    val VOZES_PUTER_XAI = listOf(
        "eve", "ara", "rex", "sal", "leo"
    )

    val VOZES_PUTER_SPEECHIFY = listOf(
        "geffen_32", "dominic_32", "harper_32", "hugh_32", "imogen_32"
    )

    private val todasAsVozesCached: List<String> by lazy {
        VOZES_POLLINATIONS + VOZES_PUTER_POLLY + VOZES_PUTER_GEMINI +
            VOZES_PUTER_XAI + VOZES_PUTER_SPEECHIFY
    }

    fun todasAsVozes(): List<String> = todasAsVozesCached

    fun vozesDe(provedor: ProvedorVozGratis): List<String> = when (provedor) {
        ProvedorVozGratis.POLLINATIONS -> VOZES_POLLINATIONS
        ProvedorVozGratis.PUTER_POLLY -> VOZES_PUTER_POLLY
        ProvedorVozGratis.PUTER_GEMINI -> VOZES_PUTER_GEMINI
        ProvedorVozGratis.PUTER_XAI -> VOZES_PUTER_XAI
        ProvedorVozGratis.PUTER_SPEECHIFY -> VOZES_PUTER_SPEECHIFY
    }

    fun vozParaCorpo(corpo: MascotCorpo): String = when (corpo) {
        MascotCorpo.ROBO_PEQUENO -> "Joey"
        MascotCorpo.GATA_FOFINHA -> "nova"
        MascotCorpo.DRAGAO_MIRIM -> "onyx"
        MascotCorpo.ALIEN_VERDE -> "Puck"
        MascotCorpo.ASTRONAUTA_ESPACO -> "Matthew"
        MascotCorpo.ANJO_LUMINOSO -> "Charon"
        MascotCorpo.NINJA_SOMBRA -> "ash"
        MascotCorpo.CIBORGUE_DOURADO -> "Kendra"
        MascotCorpo.FADA_NATUREZA -> "bella"
        MascotCorpo.SAMURAI_ETERNO -> "james"
        MascotCorpo.DEMONIO_FOGO -> "rex"
        MascotCorpo.MAGO_COSMICO -> "Aoede"
    }

    fun urlTtsPollinations(texto: String, voz: String): String {
        val limpo = texto.trim().take(500)
        val pathTexto = URLEncoder.encode(limpo, "UTF-8").replace("+", "%20")
        val queryVoz = URLEncoder.encode(voz.trim().ifEmpty { "nova" }, "UTF-8")
        // Endpoint oficial de áudio: https://pollinations.ai/{texto}?model=openai-audio&voice=...
        return "https://pollinations.ai/$pathTexto?model=openai-audio&voice=$queryVoz"
    }

    fun configTtsPuter(texto: String, voz: String, provedor: ProvedorVozGratis): String {
        val engine = when (provedor) {
            ProvedorVozGratis.PUTER_POLLY -> "polly"
            ProvedorVozGratis.PUTER_GEMINI -> "gemini"
            ProvedorVozGratis.PUTER_XAI -> "xai"
            ProvedorVozGratis.PUTER_SPEECHIFY -> "speechify"
            ProvedorVozGratis.POLLINATIONS -> "polly"
        }
        val textoJs = JSONObject.quote(texto)
        val vozJs = JSONObject.quote(voz)
        return """
        puter.ai.txt2speech($textoJs, {
          voice: $vozJs,
          engine: "$engine",
          provider: "${provedor.id}"
        })
        """.trimIndent()
    }
}
