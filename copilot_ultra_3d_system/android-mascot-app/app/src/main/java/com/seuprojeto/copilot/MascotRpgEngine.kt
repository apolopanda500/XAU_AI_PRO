/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (RPG Character & Wardrobe Engine — 10/10)
 * ============================================================================
 */

package com.seuprojeto.copilot

import android.content.Context
import java.util.Locale

enum class MascotGender(val label: String) {
    MASCULINE("Masculino"),
    FEMININE("Feminino")
}

enum class SkinTier {
    NORMAL,
    ULTRA
}

enum class RpgMascotSkin(
    val fileName: String,
    val title: String,
    val gender: MascotGender,
    val tier: SkinTier,
    val level: Int,
    val scale: Float,
    val powerEmoji: String
) {
    // ==================== MASCULINO: MODO NORMAL (5 skins) ====================
    M_CASUAL_01("mascote_m_normal_01.glb", "Aprendiz Urbano", MascotGender.MASCULINE, SkinTier.NORMAL, 1, 1.18f, "\uD83D\uDE0E"),
    M_CASUAL_02("mascote_m_normal_02.glb", "Aprendiz Avançado", MascotGender.MASCULINE, SkinTier.NORMAL, 2, 1.20f, "\uD83D\uDE0E"),
    M_CASUAL_03("mascote_m_normal_03.glb", "Aprendiz Experiente", MascotGender.MASCULINE, SkinTier.NORMAL, 3, 1.22f, "\uD83D\uDE0E"),
    M_CASUAL_04("mascote_m_normal_04.glb", "Aprendiz Master", MascotGender.MASCULINE, SkinTier.NORMAL, 4, 1.24f, "\uD83D\uDE0E"),
    M_CASUAL_05("mascote_m_normal_05.glb", "Aprendiz Lendário", MascotGender.MASCULINE, SkinTier.NORMAL, 5, 1.26f, "\uD83D\uDE0E"),

    // --- MASCULINO: MODO ULTRA (3 skins) ---
    M_TITAN_05("mascote_m_ultra_05.glb", "Cavaleiro Titânio", MascotGender.MASCULINE, SkinTier.ULTRA, 5, 1.38f, "\uD83D\uDEE1\uFE0F"),
    M_TITAN_08("mascote_m_ultra_08.glb", "Cavaleiro Supremo", MascotGender.MASCULINE, SkinTier.ULTRA, 8, 1.45f, "\uD83D\uDEE1\uFE0F"),
    M_TITAN_10("mascote_m_ultra_10.glb", "Cavaleiro Divino", MascotGender.MASCULINE, SkinTier.ULTRA, 10, 1.55f, "\uD83D\uDEE1\uFE0F"),

    // --- FEMININO: MODO NORMAL (5 skins) ---
    F_CASUAL_01("mascote_f_normal_01.glb", "Exploradora Tech", MascotGender.FEMININE, SkinTier.NORMAL, 1, 1.18f, "\u2728"),
    F_CASUAL_02("mascote_f_normal_02.glb", "Exploradora Experiente", MascotGender.FEMININE, SkinTier.NORMAL, 2, 1.20f, "\u2728"),
    F_CASUAL_03("mascote_f_normal_03.glb", "Exploradora Lendária", MascotGender.FEMININE, SkinTier.NORMAL, 3, 1.22f, "\u2728"),
    F_CASUAL_04("mascote_f_normal_04.glb", "Exploradora Suprema", MascotGender.FEMININE, SkinTier.NORMAL, 4, 1.24f, "\u2728"),
    F_CASUAL_05("mascote_f_normal_05.glb", "Exploradora Mitológica", MascotGender.FEMININE, SkinTier.NORMAL, 5, 1.26f, "\u2728"),

    // --- FEMININO: MODO ULTRA (3 skins) ---
    F_VALKYRIE_05("mascote_f_ultra_05.glb", "Valquíria Obsidian", MascotGender.FEMININE, SkinTier.ULTRA, 5, 1.38f, "\u2694\uFE0F"),
    F_VALKYRIE_09("mascote_f_ultra_09.glb", "Valquíria Divina", MascotGender.FEMININE, SkinTier.ULTRA, 9, 1.48f, "\u2694\uFE0F"),
    F_EMPRESS_10("mascote_f_ultra_10.glb", "Imperatriz Neon", MascotGender.FEMININE, SkinTier.ULTRA, 10, 1.55f, "\uD83D\uDD25")
}

object MascotRpgEngine {
    private const val PREFS = "copilot_rpg_prefs"
    private const val MIN_LEVEL = 1
    private const val MAX_LEVEL = 10

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun getSelectedGender(context: Context): MascotGender {
        val saved = prefs(context).getString("gender", MascotGender.MASCULINE.name).orEmpty()
        return runCatching { MascotGender.valueOf(saved) }.getOrDefault(MascotGender.MASCULINE)
    }

    fun setGender(context: Context, gender: MascotGender) {
        val appCtx = context.applicationContext
        prefs(appCtx).edit()
            .putString("gender", gender.name)
            .putInt("skin_index", 1)
            .remove("skin_override")
            .apply()
        // Sincroniza o perfil persistido (fonte única do estado visual do mascote).
        runCatching { MascotProgressSave.update(appCtx) { it.gender = gender.name } }
    }

    fun getCurrentSkin(context: Context, mode: CopilotMode): RpgMascotSkin {
        val appCtx = context.applicationContext
        val gender = getSelectedGender(appCtx)
        val tierWanted = if (mode == CopilotMode.ULTRA_SECRET) SkinTier.ULTRA else SkinTier.NORMAL

        val pool = RpgMascotSkin.entries.filter { it.gender == gender && it.tier == tierWanted }
        if (pool.isEmpty()) {
            return RpgMascotSkin.entries.firstOrNull { it.gender == gender } ?: RpgMascotSkin.entries.first()
        }

        val sp = prefs(appCtx)
        val override = sp.getInt("skin_override", -1)
        if (override in pool.indices) {
            return pool[override]
        }

        val level = MascotGamerProgression.getStats(appCtx).level.coerceIn(MIN_LEVEL, MAX_LEVEL)
        val idxConfidence = (level - 1).toFloat() / (MAX_LEVEL - 1).toFloat()
        val idx = (idxConfidence * (pool.size - 1)).toInt().coerceIn(0, pool.size - 1)
        sp.edit().putInt("skin_override", idx).apply()
        return pool[idx]
    }

    fun nextSkinInTier(context: Context, mode: CopilotMode): RpgMascotSkin {
        val appCtx = context.applicationContext
        val gender = getSelectedGender(appCtx)
        val tierWanted = if (mode == CopilotMode.ULTRA_SECRET) SkinTier.ULTRA else SkinTier.NORMAL
        val pool = RpgMascotSkin.entries.filter { it.gender == gender && it.tier == tierWanted }

        if (pool.isEmpty()) return getCurrentSkin(appCtx, mode)

        val atual = getCurrentSkin(appCtx, mode)
        val atualIdx = pool.indexOf(atual).coerceAtLeast(0)
        val proximo = (atualIdx + 1) % pool.size

        prefs(appCtx).edit().putInt("skin_override", proximo).apply()
        return pool[proximo]
    }

    fun getLevelSuffix(context: Context): String {
        val level = MascotGamerProgression.getStats(context).level
        return String.format(Locale.US, "-Lv%02d", level)
    }

    fun resetSkinPrefs(context: Context) {
        prefs(context).edit()
            .remove("skin_override")
            .putString("gender", MascotGender.MASCULINE.name)
            .putInt("skin_index", 1)
            .apply()
    }

    fun getAvailableSkins(context: Context): List<RpgMascotSkin> {
        val gender = getSelectedGender(context)
        return RpgMascotSkin.entries.filter { it.gender == gender && it.tier == SkinTier.NORMAL }
    }

    fun getSkinByIndex(context: Context, gender: MascotGender, tier: SkinTier, index: Int): RpgMascotSkin {
        val pool = RpgMascotSkin.entries.filter { it.gender == gender && it.tier == tier }
        if (pool.isEmpty()) return getCurrentSkin(context, CopilotMode.NORMAL)
        return pool[index.coerceIn(0, pool.size - 1)]
    }

    fun getNextSkin(context: Context, gender: MascotGender, tier: SkinTier, current: RpgMascotSkin): RpgMascotSkin {
        val pool = RpgMascotSkin.entries.filter { it.gender == gender && it.tier == tier }
        if (pool.isEmpty()) return current
        val atualIdx = pool.indexOf(current).coerceAtLeast(0)
        return pool[(atualIdx + 1) % pool.size]
    }

    fun getPreviousSkin(context: Context, gender: MascotGender, tier: SkinTier, current: RpgMascotSkin): RpgMascotSkin {
        val pool = RpgMascotSkin.entries.filter { it.gender == gender && it.tier == tier }
        if (pool.isEmpty()) return current
        val atualIdx = pool.indexOf(current).coerceAtLeast(0)
        return pool[if (atualIdx - 1 < 0) pool.size - 1 else atualIdx - 1]
    }
}
