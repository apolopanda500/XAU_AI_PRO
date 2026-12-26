package com.seuprojeto.copilot.automation.engine

import android.content.Context
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class ModeloDinamicoVivo(
    val id: String,
    val nomeExibicao: String,
    val provedor: String,
    val endpointUrl: String,
    val isGratuito: Boolean
)

object DynamicLiveModelsRegistry {

    private const val PREFS_MODELS = "copilot_free_models_2026"
    private const val KEY_CACHE_JSON = "modelos_vivos_cache_json"
    private const val KEY_LAST_SYNC = "modelos_vivos_last_sync_ms"

    suspend fun sincronizarModelosAoVivo(context: Context, forcar: Boolean = false): List<ModeloDinamicoVivo> =
        withContext(Dispatchers.IO) {
            val sp = context.getSharedPreferences(PREFS_MODELS, Context.MODE_PRIVATE)
            val agora = System.currentTimeMillis()
            val ultimoSync = sp.getLong(KEY_LAST_SYNC, 0L)

            if (!forcar && (agora - ultimoSync) < 6L * 3600_000L) {
                val cached = lerDoCache(sp.getString(KEY_CACHE_JSON, ""))
                if (cached.isNotEmpty()) return@withContext cached
            }

            val descobertos = mutableListOf<ModeloDinamicoVivo>()

            descobertos.addAll(buscarPollinationsAoVivo())

            val clineKey = sp.getString("key_cline", "")?.trim() ?: ""
            if (clineKey.isNotBlank()) {
                val baseCline = sp.getString("url_cline", "https://cline.bot")!!
                val modelsUrl = baseCline.trimEnd('/') + "/v1/models"
                descobertos.addAll(buscarCatalogoOpenAICompativel("cline", modelsUrl, baseCline, clineKey, apenasGratis = false))
            }

            val opencodeKey = sp.getString("key_opencode", "")?.trim() ?: ""
            if (opencodeKey.isNotBlank()) {
                val baseOc = sp.getString("url_opencode", "https://opencode.ai")!!
                val modelsUrl = baseOc.trimEnd('/') + "/v1/models"
                descobertos.addAll(buscarCatalogoOpenAICompativel("opencode", modelsUrl, baseOc, opencodeKey, apenasGratis = false))
            }

            val orKey = sp.getString("key_openrouter", "")?.trim() ?: ""
            if (orKey.isNotBlank()) {
                descobertos.addAll(
                    buscarCatalogoOpenAICompativel(
                        "openrouter", "https://openrouter.ai/api/v1/models",
                        "https://openrouter.ai", orKey, apenasGratis = true
                    )
                )
            }

            val groqKey = sp.getString("key_groq", "")?.trim() ?: ""
            if (groqKey.isNotBlank()) {
                descobertos.addAll(
                    buscarCatalogoOpenAICompativel(
                        "groq", "https://api.groq.com/openai/v1/models",
                        "https://api.groq.com", groqKey, apenasGratis = false
                    )
                )
            }

            val geminiKey = sp.getString("key_gemini", "")?.trim() ?: ""
            if (geminiKey.isNotBlank()) {
                descobertos.addAll(buscarGeminiModelsAoVivo(geminiKey))
            }

            if (descobertos.isNotEmpty()) {
                salvarNoCache(sp, descobertos, agora)
                CentralEventHub.registrar(
                    CategoriaEvento.IA_VOZ,
                    "Catalogo Vivo Sincronizado",
                    "${descobertos.size} modelo(s) atualizados em tempo real."
                )
            }

            return@withContext descobertos.ifEmpty { lerDoCache(sp.getString(KEY_CACHE_JSON, "")) }
        }

    private fun buscarPollinationsAoVivo(): List<ModeloDinamicoVivo> {
        val lista = mutableListOf<ModeloDinamicoVivo>()
        var connRef: HttpURLConnection? = null
        try {
            val conn = (URL("https://text.pollinations.ai/models").openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
            }.also { connRef = it }
            if (conn.responseCode == 200) {
                val arr = JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
                for (i in 0 until arr.length().coerceAtMost(8)) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("name", "").ifBlank { obj.optString("id", "") }
                    val desc = obj.optString("description", id)
                    if (id.isNotBlank()) {
                        lista.add(
                            ModeloDinamicoVivo(
                                id = id,
                                nomeExibicao = "$desc (Zero-Key)",
                                provedor = "pollinations",
                                endpointUrl = "https://text.pollinations.ai",
                                isGratuito = true
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {} finally { runCatching { connRef?.disconnect() } }

        if (lista.isEmpty()) {
            lista.add(
                ModeloDinamicoVivo(
                    id = "openai",
                    nomeExibicao = "Pollinations Auto (Zero-Key)",
                    provedor = "pollinations",
                    endpointUrl = "https://text.pollinations.ai",
                    isGratuito = true
                )
            )
        }
        return lista
    }

    private fun buscarCatalogoOpenAICompativel(
        provedor: String,
        modelsUrl: String,
        chatEndpoint: String,
        apiKey: String,
        apenasGratis: Boolean
    ): List<ModeloDinamicoVivo> {
        val out = mutableListOf<ModeloDinamicoVivo>()
        var connRef: HttpURLConnection? = null
        try {
            val conn = (URL(modelsUrl).openConnection() as HttpURLConnection).apply {
                setRequestProperty("Authorization", "Bearer $apiKey")
                connectTimeout = 10_000
                readTimeout = 12_000
            }.also { connRef = it }
            if (conn.responseCode == 200) {
                val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                val data = json.optJSONArray("data") ?: return out
                for (i in 0 until data.length()) {
                    val item = data.optJSONObject(i) ?: continue
                    val id = item.optString("id", "").trim()
                    if (id.isBlank()) continue
                    val ehFree = id.contains("free", ignoreCase = true) || provedor in setOf("groq", "cline", "opencode")
                    if (apenasGratis && !ehFree) continue

                    out.add(
                        ModeloDinamicoVivo(
                            id = id,
                            nomeExibicao = "${provedor.uppercase()} - $id",
                            provedor = provedor,
                            endpointUrl = chatEndpoint,
                            isGratuito = ehFree
                        )
                    )
                    if (out.size >= 15) break
                }
            }
        } catch (_: Exception) {} finally { runCatching { connRef?.disconnect() } }
        return out
    }

    private fun buscarGeminiModelsAoVivo(apiKey: String): List<ModeloDinamicoVivo> {
        val out = mutableListOf<ModeloDinamicoVivo>()
        var connRef: HttpURLConnection? = null
        try {
            val conn = (URL("https://generativelanguage.googleapis.com/v1beta/models?key=$apiKey").openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 12_000
            }.also { connRef = it }
            if (conn.responseCode == 200) {
                val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                val models = json.optJSONArray("models") ?: return out
                for (i in 0 until models.length()) {
                    val m = models.optJSONObject(i) ?: continue
                    val methods = m.optJSONArray("supportedGenerationMethods")?.toString() ?: ""
                    if (!methods.contains("generateContent")) continue
                    val rawName = m.optString("name", "").removePrefix("models/")
                    val display = m.optString("displayName", rawName)
                    if (rawName.contains("gemini", ignoreCase = true)) {
                        out.add(
                            ModeloDinamicoVivo(
                                id = rawName,
                                nomeExibicao = "$display (Google AI)",
                                provedor = "gemini",
                                endpointUrl = "https://generativelanguage.googleapis.com/v1beta/models/$rawName:generateContent",
                                isGratuito = rawName.contains("flash", ignoreCase = true) || rawName.contains("lite", ignoreCase = true)
                            )
                        )
                    }
                    if (out.size >= 8) break
                }
            }
        } catch (_: Exception) {} finally { runCatching { connRef?.disconnect() } }
        return out
    }

    private fun salvarNoCache(sp: android.content.SharedPreferences, lista: List<ModeloDinamicoVivo>, ts: Long) {
        val arr = JSONArray()
        for (m in lista) {
            arr.put(JSONObject().apply {
                put("id", m.id)
                put("nome", m.nomeExibicao)
                put("prov", m.provedor)
                put("url", m.endpointUrl)
                put("free", m.isGratuito)
            })
        }
        sp.edit().putString(KEY_CACHE_JSON, arr.toString()).putLong(KEY_LAST_SYNC, ts).apply()
    }

    private fun lerDoCache(raw: String?): List<ModeloDinamicoVivo> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                ModeloDinamicoVivo(
                    id = o.getString("id"),
                    nomeExibicao = o.getString("nome"),
                    provedor = o.getString("prov"),
                    endpointUrl = o.getString("url"),
                    isGratuito = o.optBoolean("free", true)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
