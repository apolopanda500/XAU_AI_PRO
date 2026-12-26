/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Biblioteca de Vozes — 10/10)
 * ============================================================================
 */
package com.seuprojeto.copilot

import android.content.Context
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class VoiceSourceType { BUILTIN, URL, LOCAL_FILE, PROVIDER }

data class CustomVoiceProfile(
    val id: String,
    val name: String,
    val sourceType: VoiceSourceType,
    val source: String,
    val provider: String = "",
    val language: String = "pt-BR",
    val tags: List<String> = emptyList(),
    val funVoice: Boolean = false,
    val notes: String = ""
)

object CustomVoiceLibrary {
    private const val PREFS = "copilot_voice_library"
    private const val KEY_VOICES = "voices_json"
    private const val KEY_SELECTED = "selected_voice_id"
    private val lock = Any()

    val webSources: List<Pair<String, String>> = listOf(
        "ElevenLabs" to "https://elevenlabs.io (TTS de alta qualidade, vozes e clonagem; APIs e biblioteca)",
        "PlayHT" to "https://play.ht (TTS realista, múltiplos idiomas e vozes)",
        "Murf AI" to "https://murf.ai (vozes para narração e personagens)",
        "LOVO / Genny" to "https://lovo.ai (vozes criativas e personagens)",
        "Uberduck" to "https://uberduck.ai (vozes divertidas/personagens, TTS e música)",
        "FakeYou" to "https://fakeyou.com (vozes de personagens/comunidade, uso conforme termos)",
        "Coqui TTS" to "https://github.com (open-source, modelos locais/baixáveis)",
        "Piper TTS" to "https://github.com (open-source rápido, vozes ONNX locais)",
        "Bark" to "https://github.com (open-source, voz e efeitos, local)",
        "Tortoise TTS" to "https://github.com (open-source, alta qualidade, local)",
        "AllTalk TTS" to "https://github.com (servidor local com múltiplos engines)",
        "OpenVoice" to "https://github.com (clonagem/controle de voz, open-source)",
        "Voice.ai" to "https://voice.ai (voz em tempo real e biblioteca; verificar licenças)",
        "Pollinations Audio" to "https://pollinations.ai (TTS gratuito via endpoint de áudio, já integrado no projeto)",
        "Puter AI TTS" to "https://puter.com (TTS via providers integráveis, já referenciado no projeto)"
    )

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun builtInProfiles(): List<CustomVoiceProfile> = VoicePersona.entries.map {
        CustomVoiceProfile(
            id = "builtin_${it.id}",
            name = it.rotulo,
            sourceType = VoiceSourceType.BUILTIN,
            source = it.id,
            provider = "android_tts_persona",
            tags = listOf("built-in", "persona"),
            funVoice = it.pitch >= 1.15f || it.pitch <= 0.85f,
            notes = "Persona local (pitch/rate)"
        )
    }

    fun loadCustom(ctx: Context): MutableList<CustomVoiceProfile> = synchronized(lock) {
        val out = mutableListOf<CustomVoiceProfile>()
        val raw = prefs(ctx).getString(KEY_VOICES, "[]") ?: "[]"
        val arr = SafeReadingGuard.parseJsonArraySeguro(raw) ?: return@synchronized out
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val tags = mutableListOf<String>()
            val ta = o.optJSONArray("tags") ?: JSONArray()
            for (j in 0 until ta.length()) {
                val tag = ta.optString(j).trim()
                if (tag.isNotEmpty()) tags.add(tag)
            }
            out.add(
                CustomVoiceProfile(
                    id = o.optString("id", "v_$i"),
                    name = o.optString("name", "Voz"),
                    sourceType = runCatching {
                        VoiceSourceType.valueOf(o.optString("sourceType", "URL"))
                    }.getOrDefault(VoiceSourceType.URL),
                    source = o.optString("source", ""),
                    provider = o.optString("provider", ""),
                    language = o.optString("language", "pt-BR"),
                    tags = tags,
                    funVoice = o.optBoolean("funVoice", false),
                    notes = o.optString("notes", "")
                )
            )
        }
        return@synchronized out
    }

    fun saveCustom(ctx: Context, list: List<CustomVoiceProfile>) = synchronized(lock) {
        val arr = JSONArray()
        list.forEach { v ->
            arr.put(JSONObject().apply {
                put("id", v.id)
                put("name", v.name)
                put("sourceType", v.sourceType.name)
                put("source", v.source)
                put("provider", v.provider)
                put("language", v.language)
                put("tags", JSONArray(v.tags))
                put("funVoice", v.funVoice)
                put("notes", v.notes)
            })
        }
        prefs(ctx).edit().putString(KEY_VOICES, arr.toString()).apply()
    }

    fun allProfiles(ctx: Context): List<CustomVoiceProfile> = builtInProfiles() + loadCustom(ctx)

    fun selectedId(ctx: Context): String {
        val fallback = "builtin_${CopilotSettings.voicePersona.id}"
        return prefs(ctx).getString(KEY_SELECTED, fallback) ?: fallback
    }

    fun select(ctx: Context, profile: CustomVoiceProfile) {
        val appCtx = ctx.applicationContext
        prefs(appCtx).edit().putString(KEY_SELECTED, profile.id).apply()
        if (profile.sourceType == VoiceSourceType.BUILTIN) {
            val personaId = profile.source.removePrefix("builtin_")
            CopilotSettings.voicePersona = VoicePersona.porId(personaId)
        }
    }

    fun addImported(ctx: Context, profile: CustomVoiceProfile) = synchronized(lock) {
        // LOCAL_FILE inválido (relativo, com ".." ou inexistente) nunca persiste:
        // evita quebrar a reprodução depois por Scoped Storage (Android 11+).
        if (profile.sourceType == VoiceSourceType.LOCAL_FILE && !isLocalFileAvailable(profile)) return@synchronized
        val list = loadCustom(ctx)
        list.removeAll { it.id == profile.id }
        list.add(0, profile)
        saveCustom(ctx, list)
    }

    fun remove(ctx: Context, id: String) = synchronized(lock) {
        val appCtx = ctx.applicationContext
        val list = loadCustom(appCtx).filterNot { it.id == id }
        saveCustom(appCtx, list)
        if (selectedId(appCtx) == id) {
            prefs(appCtx).edit()
                .putString(KEY_SELECTED, "builtin_${CopilotSettings.voicePersona.id}")
                .apply()
        }
    }

    fun isLocalFileAvailable(profile: CustomVoiceProfile): Boolean {
        if (profile.sourceType != VoiceSourceType.LOCAL_FILE || profile.source.isBlank()) return false
        // Só caminhos absolutos sem travessia: nada de relativos/".." fora do alcance do app.
        if (!File(profile.source).isAbsolute || profile.source.contains("..")) return false
        return runCatching {
            val f = File(profile.source)
            f.exists() && f.isFile && f.length() > 0L
        }.getOrDefault(false)
    }
}
