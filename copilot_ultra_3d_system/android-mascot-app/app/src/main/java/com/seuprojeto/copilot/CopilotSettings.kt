/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Configurações Centrais — 10/10)
 * ============================================================================
 */

package com.seuprojeto.copilot

import android.content.Context
import android.content.SharedPreferences

enum class VoicePersona(
    val id: String,
    val rotulo: String,
    val pitch: Float,
    val rate: Float
) {
    ANIME("anime", "Anime", 1.35f, 1.10f),
    CINEMA("cinema", "Cinema", 0.95f, 1.02f),
    MECHA("mecha", "Mecha", 0.72f, 0.94f),
    ROBOTICO("robotico", "Robótico", 0.85f, 1.18f),
    NOVA("nova", "Nova", 1.10f, 1.05f),
    ECHO("echo", "Echo", 0.90f, 1.00f),
    FABLE("fable", "Fable", 1.05f, 0.98f),
    ONYX("onyx", "Onyx", 0.78f, 0.96f),
    SHIMMER("shimmer", "Shimmer", 1.20f, 1.12f),
    ALLOY("alloy", "Alloy", 1.00f, 1.00f),
    CORAL("coral", "Coral", 1.15f, 1.08f),
    SAGE("sage", "Sage", 0.88f, 0.97f),
    VERSE("verse", "Verse", 1.08f, 1.03f),
    RACHEL("rachel", "Rachel", 1.12f, 1.06f),
    BELLA("bella", "Bella", 1.18f, 1.10f),
    CHARLOTTE("charlotte", "Charlotte", 1.14f, 1.07f),
    SARAH("sarah", "Sarah", 1.16f, 1.09f),
    EMILY("emily", "Emily", 1.13f, 1.06f),
    LILY("lily", "Lily", 1.22f, 1.14f),
    MATILDA("matilda", "Matilda", 1.06f, 1.01f),
    ADAM("adam", "Adam", 0.82f, 0.98f),
    ARNOLD("arnold", "Arnold", 0.70f, 0.92f),
    JOSH("josh", "Josh", 0.86f, 1.00f),
    SAM("sam", "Sam", 0.92f, 1.02f),
    DANIEL("daniel", "Daniel", 0.80f, 0.95f),
    CHARLIE("charlie", "Charlie", 0.94f, 1.01f),
    JAMES("james", "James", 0.76f, 0.93f),
    GEORGE("george", "George", 0.74f, 0.91f),
    BRIAN("brian", "Brian", 0.84f, 0.99f),
    CALLUM("callum", "Callum", 0.89f, 1.00f),
    LIAM("liam", "Liam", 0.91f, 1.01f),
    FIN("fin", "Fin", 0.93f, 1.02f),
    ANTONI("antoni", "Antoni", 0.83f, 0.97f);

    companion object {
        fun porId(id: String?): VoicePersona = entries.firstOrNull { it.id == id } ?: CINEMA
    }
}

enum class MascotSize(val id: String, val rotulo: String, val fator: Float) {
    PEQUENO("pequeno", "Pequeno", 0.49f),
    PADRAO("padrao", "Padrão", 0.62f),
    GRANDE("grande", "Grande", 0.84f);

    companion object {
        fun porId(id: String?): MascotSize = entries.firstOrNull { it.id == id } ?: PADRAO
    }
}

object CopilotSettings {

    private const val PREFS = "copilot_settings"
    @Volatile private var prefs: SharedPreferences? = null
    @Volatile private var appContext: Context? = null

    fun init(context: Context) {
        val app = context.applicationContext
        if (appContext == null) appContext = app
        if (prefs == null) {
            prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        }
    }

    private fun p(): SharedPreferences {
        prefs?.let { return it }
        val ctx = appContext
        if (ctx != null) {
            val s = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            prefs = s
            return s
        }
        return InMemoryPrefs
    }

    // ---------------- VOZ ----------------
    var voicePersona: VoicePersona
        get() = VoicePersona.porId(p().getString("voice_persona", VoicePersona.CINEMA.id))
        set(v) = p().edit().putString("voice_persona", v.id).apply()

    var vozAtiva: Boolean
        get() = p().getBoolean("voz_ativa", true)
        set(v) = p().edit().putBoolean("voz_ativa", v).apply()

    // ---------------- APARÊNCIA ----------------
    var mascotSize: MascotSize
        get() = MascotSize.porId(p().getString("mascot_size", MascotSize.PADRAO.id))
        set(v) = p().edit().putString("mascot_size", v.id).apply()

    const val ESCALA_MASCOTE_MIN = 0.35f
    const val ESCALA_MASCOTE_MAX = 1.30f

    var mascotScale: Float
        get() = p().getFloat("mascot_scale", Float.NaN)
        set(v) = p().edit().putFloat("mascot_scale", v.coerceIn(ESCALA_MASCOTE_MIN, ESCALA_MASCOTE_MAX)).apply()

    val fatorTamanhoMascote: Float
        get() {
            val s = mascotScale
            return if (s.isNaN()) mascotSize.fator else s.coerceIn(ESCALA_MASCOTE_MIN, ESCALA_MASCOTE_MAX)
        }

    var genero: String
        get() = p().getString("genero", "masculino") ?: "masculino"
        set(v) = p().edit().putString("genero", v).apply()

    var paletaIndex: Int
        get() = p().getInt("paleta_index", -1)
        set(v) = p().edit().putInt("paleta_index", v).apply()

    var tipoIndex: Int
        get() = p().getInt("tipo_index", -1)
        set(v) = p().edit().putInt("tipo_index", v).apply()

    var acessoriosCorpoAtivos: Boolean
        get() = p().getBoolean("acessorios_corpo_ativos", true)
        set(v) = p().edit().putBoolean("acessorios_corpo_ativos", v).apply()

    var miniTelasAtivas: Boolean
        get() = p().getBoolean("mini_telas_ativas", true)
        set(v) = p().edit().putBoolean("mini_telas_ativas", v).apply()

    var classe: String
        get() = p().getString("classe", MascotClass.GUERREIRO.id) ?: MascotClass.GUERREIRO.id
        set(v) = p().edit().putString("classe", v).apply()

    var corpoId: String
        get() = p().getString("corpo_id", "") ?: ""
        set(v) = p().edit().putString("corpo_id", v).apply()

    var roupaId: String
        get() = p().getString("roupa_id", "") ?: ""
        set(v) = p().edit().putString("roupa_id", v).apply()

    // ---------------- COMPORTAMENTO ----------------
    var autoInteligencia: Boolean
        get() = p().getBoolean("auto_inteligencia", true)
        set(v) = p().edit().putBoolean("auto_inteligencia", v).apply()

    var permiteAcoesAutomaticas: Boolean
        get() = p().getBoolean("permite_acoes_automaticas", false)
        set(v) = p().edit().putBoolean("permite_acoes_automaticas", v).apply()

    var mascoteInterceptaToques: Boolean
        get() = p().getBoolean("mascote_intercepta_toques", false)
        set(v) = p().edit().putBoolean("mascote_intercepta_toques", v).apply()

    var fecharAnuncios: Boolean
        get() = p().getBoolean("fechar_anuncios", true)
        set(v) = p().edit().putBoolean("fechar_anuncios", v).apply()

    var segundosEsperaAnuncio: Int
        get() = p().getInt("ads_espera_segundos", 0)
        set(v) = p().edit().putInt("ads_espera_segundos", v).apply()

    var modoLivreQuandoOcioso: Boolean
        get() = p().getBoolean("livre_ocioso", true)
        set(v) = p().edit().putBoolean("livre_ocioso", v).apply()

    var minutosParaLivre: Int
        get() = p().getInt("minutos_livre", 10)
        set(v) = p().edit().putInt("minutos_livre", v.coerceIn(1, 120)).apply()

    var passeioTotal: Boolean
        get() = p().getBoolean("passeio_total", true)
        set(v) = p().edit().putBoolean("passeio_total", v).apply()

    var tarefasAuto: Boolean
        get() = p().getBoolean("tarefas_auto", true)
        set(v) = p().edit().putBoolean("tarefas_auto", v).apply()

    var wakeWordAtivo: Boolean
        get() = p().getBoolean("wake_word_ativo", false)
        set(v) = p().edit().putBoolean("wake_word_ativo", v).apply()

    var modoTesteAtivo: Boolean
        get() = p().getBoolean("modo_teste_ativo", false)
        set(v) = p().edit().putBoolean("modo_teste_ativo", v).apply()

    var tarefasMaxAcoes: Int
        get() = p().getInt("tarefas_max_acoes", 500)
        set(v) = p().edit().putInt("tarefas_max_acoes", v.coerceIn(1, 5000)).apply()

    var tarefasMaxRecompensas: Int
        get() = p().getInt("tarefas_max_recompensas", 200)
        set(v) = p().edit().putInt("tarefas_max_recompensas", v.coerceIn(1, 5000)).apply()

    var modoBoost: Boolean
        get() = p().getBoolean("modo_boost", true)
        set(v) = p().edit().putBoolean("modo_boost", v).apply()

    private fun podarContadoresAntigos() {
        val hoje = MissionEngine.hojeSP()
        if (p().getString("contador_dia", null) != hoje) {
            p().edit()
                .putString("contador_dia", hoje)
                .putInt("tarefas_acoes_hoje", 0)
                .putInt("tarefas_recompensas_hoje", 0)
                .putInt("ads_fechados_hoje", 0)
                .apply()
        }
    }

    var tarefasAcoesHoje: Int
        get() { podarContadoresAntigos(); return p().getInt("tarefas_acoes_hoje", 0) }
        set(v) { podarContadoresAntigos(); p().edit().putInt("tarefas_acoes_hoje", v).apply() }

    var tarefasRecompensasHoje: Int
        get() { podarContadoresAntigos(); return p().getInt("tarefas_recompensas_hoje", 0) }
        set(v) { podarContadoresAntigos(); p().edit().putInt("tarefas_recompensas_hoje", v).apply() }

    var adsFechadosHoje: Int
        get() { podarContadoresAntigos(); return p().getInt("ads_fechados_hoje", 0) }
        set(v) { podarContadoresAntigos(); p().edit().putInt("ads_fechados_hoje", v).apply() }

    var modoUltra: Boolean
        get() = p().getBoolean("modo_ultra", false)
        set(v) = p().edit().putBoolean("modo_ultra", v).apply()

    fun obterTipoIndex(context: Context): Int {
        init(context)
        return tipoIndex
    }

    fun salvarTipoIndex(context: Context, index: Int) {
        init(context)
        tipoIndex = index
    }

    fun definirModoAtivo(context: Context, ativo: Boolean) {
        context.applicationContext.getSharedPreferences("copilot_prefs", Context.MODE_PRIVATE)
            .edit().putBoolean("modo_mestre_unificado_ativo", ativo).putBoolean("modo_ativo", ativo).apply()
    }

    fun salvarPreferenciasSegurasPadrao(context: Context) {
        context.applicationContext.getSharedPreferences("copilot_prefs", Context.MODE_PRIVATE)
            .edit().putBoolean("acoes_automaticas_tela", false).apply()
    }
}

private object InMemoryPrefs : SharedPreferences {
    private val map = HashMap<String, Any?>()

    override fun contains(key: String): Boolean = map.containsKey(key)
    override fun getAll(): MutableMap<String, *> = HashMap(map)
    override fun edit(): SharedPreferences.Editor = DummyEditor(HashMap(map))
    override fun getBoolean(key: String, defValue: Boolean): Boolean = map[key] as? Boolean ?: defValue
    override fun getFloat(key: String, defValue: Float): Float = map[key] as? Float ?: defValue
    override fun getInt(key: String, defValue: Int): Int = map[key] as? Int ?: defValue
    override fun getLong(key: String, defValue: Long): Long = map[key] as? Long ?: defValue
    override fun getString(key: String, defValue: String?): String? = map[key] as? String ?: defValue
    override fun getStringSet(key: String, defValue: MutableSet<String>?): MutableSet<String>? =
        (map[key] as? Set<*>)?.filterIsInstance<String>()?.toMutableSet() ?: defValue
    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}

    private class DummyEditor(private val data: HashMap<String, Any?>) : SharedPreferences.Editor {
        override fun clear(): SharedPreferences.Editor = apply { data.clear() }
        override fun remove(key: String): SharedPreferences.Editor = apply { data.remove(key) }
        override fun putBoolean(key: String, value: Boolean): SharedPreferences.Editor = apply { data[key] = value }
        override fun putFloat(key: String, value: Float): SharedPreferences.Editor = apply { data[key] = value }
        override fun putInt(key: String, value: Int): SharedPreferences.Editor = apply { data[key] = value }
        override fun putLong(key: String, value: Long): SharedPreferences.Editor = apply { data[key] = value }
        override fun putString(key: String, value: String?): SharedPreferences.Editor = apply { data[key] = value }
        override fun putStringSet(key: String, values: MutableSet<String>?): SharedPreferences.Editor = apply { data[key] = values }
        override fun commit(): Boolean = true
        override fun apply() {
            map.clear()
            map.putAll(data)
        }
    }
}
