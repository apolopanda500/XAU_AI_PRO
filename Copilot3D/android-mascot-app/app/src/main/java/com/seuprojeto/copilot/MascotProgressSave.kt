/**
 * Persistência completa e thread-safe do perfil RPG do mascote (10/10).
 */
package com.seuprojeto.copilot

import android.content.Context
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import org.json.JSONArray
import org.json.JSONObject

data class MascotProfileState(
    var gender: String = MascotGender.MASCULINE.name,
    var appearanceId: String = "",
    var classId: String = MascotClass.GUERREIRO.id,
    var equippedSkills: MutableList<String> = mutableListOf(),
    var equippedEffects: MutableList<String> = mutableListOf(),
    var favoriteVoices: MutableList<String> = mutableListOf(),
    var unlockedAppearances: MutableSet<String> = mutableSetOf(),
    var unlockedEffects: MutableSet<String> = mutableSetOf(),
    var mapDiscoveries: MutableSet<String> = mutableSetOf(),
    var radarFilters: MutableSet<String> = mutableSetOf("task", "mission", "app", "market", "voice", "alert"),
    var notes: String = ""
)

object MascotProgressSave {
    private const val PREFS = "copilot_mascot_profile_v2"
    private const val KEY_STATE = "state_json"

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun parseState(o: JSONObject): MascotProfileState {
        val s = MascotProfileState()
        s.gender = o.optString("gender", s.gender)
        s.appearanceId = o.optString("appearanceId", s.appearanceId)
        s.classId = o.optString("classId", s.classId)
        s.notes = o.optString("notes", "").take(1000)

        fun arr(key: String): MutableList<String> {
            val a = o.optJSONArray(key) ?: JSONArray()
            return MutableList(a.length()) { i -> a.optString(i).trim() }.filter { it.isNotEmpty() }.toMutableList()
        }
        fun setArr(key: String): MutableSet<String> = arr(key).toMutableSet()

        s.equippedSkills = arr("equippedSkills")
        s.equippedEffects = arr("equippedEffects")
        s.favoriteVoices = arr("favoriteVoices")
        s.unlockedAppearances = setArr("unlockedAppearances")
        s.unlockedEffects = setArr("unlockedEffects")
        s.mapDiscoveries = setArr("mapDiscoveries")
        s.radarFilters = setArr("radarFilters").ifEmpty { s.radarFilters }
        return s
    }

    @Synchronized
    fun load(ctx: Context): MascotProfileState {
        val appCtx = ctx.applicationContext
        val raw = prefs(appCtx).getString(KEY_STATE, null)
            ?: return ensureDefaults(appCtx, MascotProfileState(), persistirSeMudar = true)
        val obj = SafeReadingGuard.parseJsonSeguro(raw)
            ?: return ensureDefaults(appCtx, MascotProfileState(), persistirSeMudar = true)
        return ensureDefaults(appCtx, parseState(obj), persistirSeMudar = false)
    }

    private fun ensureDefaults(ctx: Context, s: MascotProfileState, persistirSeMudar: Boolean): MascotProfileState {
        var alterado = persistirSeMudar
        val gender = runCatching { MascotGender.valueOf(s.gender) }.getOrElse {
            alterado = true
            s.gender = MascotGender.MASCULINE.name
            MascotGender.MASCULINE
        }
        if (s.appearanceId.isBlank()) {
            s.appearanceId = MascotAppearanceCatalog.defaultFor(gender).id
            alterado = true
        }
        if (s.unlockedAppearances.isEmpty()) {
            MascotAppearanceCatalog.byGender(MascotGender.MASCULINE).take(2).forEach { s.unlockedAppearances.add(it.id) }
            MascotAppearanceCatalog.byGender(MascotGender.FEMININE).take(2).forEach { s.unlockedAppearances.add(it.id) }
            alterado = true
        }
        if (s.unlockedEffects.isEmpty()) {
            MascotRpgCatalog.effects.take(3).forEach { s.unlockedEffects.add(it.id) }
            alterado = true
        }
        if (s.mapDiscoveries.isEmpty()) {
            MascotWorldSystem.defaultZones().forEach { s.mapDiscoveries.add(it.id) }
            alterado = true
        }
        if (alterado) save(ctx, s)
        return s
    }

    @Synchronized
    fun save(ctx: Context, s: MascotProfileState, restoredAtMs: Long? = null) {
        val appCtx = ctx.applicationContext
        runCatching {
            val o = JSONObject().apply {
                put("gender", s.gender)
                put("appearanceId", s.appearanceId)
                put("classId", s.classId)
                put("equippedSkills", JSONArray(s.equippedSkills))
                put("equippedEffects", JSONArray(s.equippedEffects))
                put("favoriteVoices", JSONArray(s.favoriteVoices))
                put("unlockedAppearances", JSONArray(s.unlockedAppearances.toList()))
                put("unlockedEffects", JSONArray(s.unlockedEffects.toList()))
                put("mapDiscoveries", JSONArray(s.mapDiscoveries.toList()))
                put("radarFilters", JSONArray(s.radarFilters.toList()))
                put("notes", s.notes.take(1000))
                put("savedAt", System.currentTimeMillis())
                if (restoredAtMs != null) put("restoredAt", restoredAtMs)
                put("level", MascotGamerProgression.getStats(appCtx).level)
            }
            prefs(appCtx).edit().putString(KEY_STATE, o.toString()).apply()
        }
    }

    @Synchronized
    fun update(ctx: Context, block: (MascotProfileState) -> Unit): MascotProfileState {
        val appCtx = ctx.applicationContext
        val s = load(appCtx)
        block(s)
        save(appCtx, s)
        return s
    }

    fun exportJson(ctx: Context): String =
        runCatching { prefs(ctx).getString(KEY_STATE, "{}") ?: "{}" }.getOrDefault("{}")

    @Synchronized
    fun importJson(ctx: Context, rawJson: String): Boolean {
        if (rawJson.length > 64_000) return false
        val appCtx = ctx.applicationContext
        val obj = SafeReadingGuard.parseJsonSeguro(rawJson.ifBlank { "{}" }) ?: return false
        return try {
            val clean = parseState(obj)
            ensureDefaults(appCtx, clean, persistirSeMudar = false)
            save(appCtx, clean, restoredAtMs = System.currentTimeMillis())
            true
        } catch (_: Exception) {
            false
        }
    }
}
