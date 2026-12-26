/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Integração Gratuita Pollinations.ai — 10/10)
 * ============================================================================
 */
package com.seuprojeto.copilot

import java.net.URLEncoder

object PollinationsFree {
    private const val BASE = "https://pollinations.ai"

    private fun encodePath(valor: String): String =
        URLEncoder.encode(valor.trim(), "UTF-8").replace("+", "%20")

    private fun encodeQuery(valor: String): String =
        URLEncoder.encode(valor.trim(), "UTF-8")

    /** URL de imagem gratuita para avatar/roupa/corpo do mascote. */
    fun imagemUrl(prompt: String, model: String = "tongyi-mai/z-image-turbo"): String {
        val mod = model.trim().ifEmpty { "tongyi-mai/z-image-turbo" }
        val limpo = prompt.trim().take(450)
        return "$BASE/image/${encodePath(limpo)}?model=${encodeQuery(mod)}&width=512&height=512"
    }

    /** URL de voz TTS gratuita (endpoint oficial: /{texto}?model=openai-audio&voice=...). */
    fun vozUrl(texto: String, voz: String = "nova"): String {
        val v = voz.trim().ifEmpty { "nova" }
        val limpo = texto.trim().take(500)
        return "$BASE/${encodePath(limpo)}?model=openai-audio&voice=${encodeQuery(v)}"
    }

    /** URL de modelo 3D gratuito (corpo do mascote). */
    fun modelo3DUrl(prompt: String): String =
        "$BASE/${encodePath(prompt.trim().take(400))}?model=microsoft%2Ftrellis-2&resolution=low"

    /** Prompt padrão para gerar roupas/corpos variados do mascote. */
    fun promptMascote(tipo: String, roupa: String, cor: String): String =
        "cute 3D mascot character, $tipo style, wearing $roupa, color $cor, full body, clean background, high quality, game asset"

    /** Lista de vozes gratuitas (Pollinations/OpenAI-compatible). */
    val VOZES_GRATIS = listOf(
        "alloy", "echo", "fable", "onyx", "nova", "shimmer", "ash", "ballad", "coral",
        "sage", "verse", "rachel", "bella", "charlotte", "sarah", "emily", "lily",
        "matilda", "adam", "arnold", "josh", "sam", "daniel", "charlie", "james",
        "george", "brian", "callum", "liam", "fin", "antoni"
    )
}
