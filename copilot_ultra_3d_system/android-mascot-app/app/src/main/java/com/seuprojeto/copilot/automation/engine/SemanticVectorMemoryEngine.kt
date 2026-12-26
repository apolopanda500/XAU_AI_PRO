package com.seuprojeto.copilot.automation.engine

import android.content.Context
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.ln
import kotlin.math.sqrt

data class DocumentoMemoriaSemantica(
    val id: String,
    val categoria: String,
    val conteudo: String,
    val timestampMs: Long
)

/** Memória semântica local (10/10): TF-IDF real + similaridade de cosseno, 100% offline e thread-safe. */
object SemanticVectorMemoryEngine {

    private const val PREFS = "copilot_semantic_memory_v1"
    private const val KEY_DOCS = "docs_vetoriais_json"
    private const val MAX_DOCS = 120
    private val lock = Any()

    private val STOPWORDS = setOf(
        "de", "da", "do", "das", "dos", "em", "no", "na", "nos", "nas",
        "um", "uma", "uns", "umas", "o", "a", "os", "as", "e", "ou",
        "que", "para", "com", "por", "como", "mais", "mas", "se", "ao",
        "the", "and", "for", "with", "this", "that", "from"
    )

    private val TERMOS_SENSIVEIS = listOf(
        "key_", "key=", "api_key", "apikey", "sk-", "gsk_", "ghp_", "github_pat_",
        "bearer ", "token", "senha", "password", "secret"
    )

    fun indexarDocumento(context: Context, categoria: String, textoRaw: String) {
        val limpo = textoRaw.trim()
        if (limpo.length < 12) return
        val low = limpo.lowercase(Locale.ROOT)
        if (TERMOS_SENSIVEIS.any { low.contains(it) }) return

        val appCtx = context.applicationContext
        synchronized(lock) {
            val sp = appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val arr = SafeReadingGuard.parseJsonArraySeguro(sp.getString(KEY_DOCS, "[]") ?: "[]") ?: JSONArray()

            val resumo = limpo.take(600)
            for (i in (arr.length() - 1) downTo maxOf(0, arr.length() - 10)) {
                if (arr.optJSONObject(i)?.optString("conteudo") == resumo) return
            }

            val agora = System.currentTimeMillis()
            val novo = JSONObject()
                .put("id", "MEM_$agora")
                .put("categoria", categoria.trim().ifEmpty { "GERAL" })
                .put("conteudo", resumo)
                .put("ts", agora)

            val filtrado = JSONArray()
            val inicio = maxOf(0, arr.length() - (MAX_DOCS - 1))
            for (i in inicio until arr.length()) {
                arr.optJSONObject(i)?.let { filtrado.put(it) }
            }
            filtrado.put(novo)

            sp.edit().putString(KEY_DOCS, filtrado.toString()).apply()
        }
    }

    fun buscarContextoRelevante(context: Context, query: String, topK: Int = 3): List<DocumentoMemoriaSemantica> {
        val tfQuery = calcularTf(query)
        if (tfQuery.isEmpty()) return emptyList()

        val appCtx = context.applicationContext
        val arr = synchronized(lock) {
            val sp = appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            SafeReadingGuard.parseJsonArraySeguro(sp.getString(KEY_DOCS, "[]") ?: "[]")
        } ?: return emptyList()

        val nDocs = arr.length()
        if (nDocs == 0) return emptyList()

        val docs = ArrayList<DocumentoMemoriaSemantica>(nDocs)
        val tfsDocs = ArrayList<Map<String, Double>>(nDocs)
        val df = mutableMapOf<String, Int>()

        for (i in 0 until nDocs) {
            val obj = arr.optJSONObject(i) ?: continue
            val conteudo = obj.optString("conteudo", "")
            if (conteudo.isBlank()) continue
            val tf = calcularTf(conteudo)
            if (tf.isEmpty()) continue

            docs.add(
                DocumentoMemoriaSemantica(
                    id = obj.optString("id"),
                    categoria = obj.optString("categoria", "GERAL"),
                    conteudo = conteudo,
                    timestampMs = obj.optLong("ts", 0L)
                )
            )
            tfsDocs.add(tf)
            for (termo in tf.keys) {
                df[termo] = (df[termo] ?: 0) + 1
            }
        }

        if (docs.isEmpty()) return emptyList()
        val totalValidos = docs.size.toDouble()

        fun aplicarIdf(tf: Map<String, Double>): Map<String, Double> {
            val out = HashMap<String, Double>(tf.size)
            for ((k, v) in tf) {
                val freqDoc = df[k] ?: 0
                val idf = ln((totalValidos + 1.0) / (freqDoc + 1.0)) + 1.0
                out[k] = v * idf
            }
            return out
        }

        val vecQuery = aplicarIdf(tfQuery)
        val ranqueados = mutableListOf<Pair<Double, DocumentoMemoriaSemantica>>()

        for (i in docs.indices) {
            val vecDoc = aplicarIdf(tfsDocs[i])
            val sim = similaridadeCosseno(vecQuery, vecDoc)
            if (sim >= 0.14) {
                ranqueados.add(sim to docs[i])
            }
        }

        ranqueados.sortByDescending { it.first }
        return ranqueados.take(topK.coerceIn(1, 20)).map { it.second }
    }

    fun quantidadeDocumentos(context: Context): Int = synchronized(lock) {
        val sp = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        SafeReadingGuard.parseJsonArraySeguro(sp.getString(KEY_DOCS, "[]") ?: "[]")?.length() ?: 0
    }

    fun contarDocumentosIndexados(context: Context): Int = quantidadeDocumentos(context)

    fun limparMemoriaVetorial(context: Context) = synchronized(lock) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(KEY_DOCS).apply()
    }

    private fun calcularTf(texto: String): Map<String, Double> {
        val tokens = texto.lowercase(Locale.ROOT)
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length >= 3 && it !in STOPWORDS }
        if (tokens.isEmpty()) return emptyMap()

        val freq = mutableMapOf<String, Double>()
        for (t in tokens) freq[t] = (freq[t] ?: 0.0) + 1.0
        val total = tokens.size.toDouble()
        freq.replaceAll { _, v -> v / total }
        return freq
    }

    private fun similaridadeCosseno(v1: Map<String, Double>, v2: Map<String, Double>): Double {
        if (v1.isEmpty() || v2.isEmpty()) return 0.0
        var dot = 0.0
        var norm1 = 0.0
        var norm2 = 0.0
        for ((k, a) in v1) {
            norm1 += a * a
            val b = v2[k]
            if (b != null) dot += a * b
        }
        for ((_, b) in v2) norm2 += b * b
        val denom = sqrt(norm1) * sqrt(norm2)
        return if (denom > 0.0) dot / denom else 0.0
    }
}
