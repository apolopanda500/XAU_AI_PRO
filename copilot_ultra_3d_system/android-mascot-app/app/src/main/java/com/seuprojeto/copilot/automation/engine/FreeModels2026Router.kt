package com.seuprojeto.copilot.automation.engine

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class StatusContextoAgente(
    val modeloAtivo: String,
    val tokensUsados: Int,
    val limiteContexto: Int,
    val percentualUso: Int
)

object FreeModels2026Router {

    private const val PREFS = "copilot_free_models_2026"
    private const val LIMITE_TOKENS_PADRAO = 128_000

    /** Cadeias de modelos gratuitos por provedor. A variante escolhe qual modelo usar. */
    private val MODELOS_OPENROUTER = listOf(
        "scaledown/toolcall:free" to "OpenRouter · ToolCall (Free)"
    )
    private val MODELOS_GROQ = listOf(
        "qwen/qwen3.8-27b" to "Groq · Qwen3.8-27B (Free)",
        "openai/gpt-oss-120b" to "Groq · GPT-OSS-120B (Free)",
        "openai/gpt-oss-20b" to "Groq · GPT-OSS-20B (Free)",
        "allam-2-7b" to "Groq · ALLaM-2-7B (Free)"
    )
    private val MODELOS_CEREBRAS = listOf(
        "llama3.1-70b" to "Cerebras · Llama-3.1-70B (Free)",
        "llama3.1-8b" to "Cerebras · Llama-3.1-8B (Free)"
    )

    private const val TTL_CATALOGO_MS = 12L * 60 * 60 * 1000

    /**
     * Lista de modelos de chat realmente disponíveis no provedor (descoberta + cache de 12h).
     * Evita catálogo fixo envelhecido: quando o provedor descontinua um modelo, ele sai da lista.
     */
    fun modelosAtivos(context: Context, provedor: String, endpointModelos: String, apiKey: String): List<String> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val chaveCache = "catalogo_${provedor}_json"
        val chaveTs = "catalogo_${provedor}_ts"
        val agora = System.currentTimeMillis()
        val ts = prefs.getLong(chaveTs, 0L)
        if (agora - ts in 1..TTL_CATALOGO_MS) {
            val cache = prefs.getString(chaveCache, "").orEmpty()
            val lista = runCatching {
                val arr = JSONArray(cache)
                List(arr.length()) { arr.getString(it) }
            }.getOrDefault(emptyList())
            if (lista.isNotEmpty()) return lista
        }
        var connRef: HttpURLConnection? = null
        return try {
            val conn = (URL(endpointModelos).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 12_000
                setRequestProperty("Authorization", "Bearer $apiKey")
            }.also { connRef = it }
            if (conn.responseCode !in 200..299) return emptyList()
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val arr = json.optJSONArray("data") ?: return emptyList()
            val ids = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val id = arr.optJSONObject(i)?.optString("id").orEmpty().trim()
                if (id.isBlank()) continue
                if (provedor == "openrouter" && !id.endsWith(":free")) continue
                val baixo = id.lowercase()
                if (provedor == "groq" && listOf("whisper", "orpheus", "prompt-guard", "tts", "guard", "embed").any { baixo.contains(it) }) continue
                ids.add(id)
            }
            if (ids.isNotEmpty()) {
                prefs.edit().putString(chaveCache, JSONArray(ids).toString()).putLong(chaveTs, agora).apply()
            }
            ids
        } catch (_: Exception) {
            emptyList()
        } finally { runCatching { connRef?.disconnect() } }
    }

    /**
     * Tenta o modelo ativo primeiro e, se ele falhar (ex.: descontinuado), roda para os próximos.
     * Quando o ativo pertence a este provedor, o primeiro que responder passa a ser o ativo.
     */
    private fun chamarComRotacao(
        prefs: android.content.SharedPreferences,
        modeloAtivoId: String,
        lista: List<String>,
        variante: Int,
        provedor: String,
        chamar: (String) -> String?
    ): String? {
        if (lista.isEmpty()) return null
        val idxAtivo = lista.indexOfFirst { it == modeloAtivoId }
        val inicio = if (idxAtivo >= 0) idxAtivo else Math.floorMod(variante, lista.size)
        val tentativas = minOf(3, lista.size)
        for (k in 0 until tentativas) {
            val modelo = lista[(inicio + k) % lista.size]
            val resp = comRetry { chamar(modelo) }
            if (!resp.isNullOrBlank()) {
                statusAtual = StatusContextoAgente("$provedor · $modelo", 0, LIMITE_TOKENS_PADRAO, 0)
                if (idxAtivo >= 0) {
                    prefs.edit()
                        .putString("modelo_ativo_id", modelo)
                        .putString("modelo_ativo_nome", "$provedor · $modelo")
                        .apply()
                }
                return resp
            }
        }
        return null
    }

    @Volatile
    var statusAtual = StatusContextoAgente("Pollinations-Coder (Grátis)", 0, LIMITE_TOKENS_PADRAO, 0)
        private set

    /** Sincroniza o nome do modelo ativo sem tocar no histórico de tokens da sessão. */
    fun sincronizarStatusAtual(modeloAtualizado: String) {
        statusAtual = statusAtual.copy(modeloAtivo = modeloAtualizado)
    }

    fun salvarChavesOpcionaisGratuitas(
        context: Context,
        openRouterKey: String = "",
        groqKey: String = "",
        geminiKey: String = "",
        cerebrasKey: String = "",
        huggingfaceKey: String = "",
        githubToken: String = "",
        mistralKey: String = "",
        openaiKey: String = "",
        anthropicKey: String = "",
        xaiKey: String = "",
        opencodeKey: String = "",
        clineKey: String = "",
        customKey: String = "",
        customUrl: String = "",
        customModel: String = "",
        opencodeUrl: String = "",
        opencodeModel: String = "",
        clineUrl: String = "",
        clineModel: String = ""
    ) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().apply {
            if (openRouterKey.isNotBlank()) putString("key_openrouter", openRouterKey.trim())
            if (groqKey.isNotBlank()) putString("key_groq", groqKey.trim())
            if (geminiKey.isNotBlank()) putString("key_gemini", geminiKey.trim())
            if (cerebrasKey.isNotBlank()) putString("key_cerebras", cerebrasKey.trim())
            if (huggingfaceKey.isNotBlank()) putString("key_huggingface", huggingfaceKey.trim())
            if (githubToken.isNotBlank()) putString("key_github", githubToken.trim())
            if (mistralKey.isNotBlank()) putString("key_mistral", mistralKey.trim())
            if (openaiKey.isNotBlank()) putString("key_openai", openaiKey.trim())
            if (anthropicKey.isNotBlank()) putString("key_anthropic", anthropicKey.trim())
            if (xaiKey.isNotBlank()) putString("key_xai", xaiKey.trim())
            if (opencodeKey.isNotBlank()) putString("key_opencode", opencodeKey.trim())
            if (clineKey.isNotBlank()) putString("key_cline", clineKey.trim())
            if (customKey.isNotBlank()) putString("key_custom", customKey.trim())
            if (customUrl.isNotBlank()) putString("url_custom", customUrl.trim())
            if (customModel.isNotBlank()) putString("model_custom", customModel.trim())
            if (opencodeUrl.isNotBlank()) putString("url_opencode", opencodeUrl.trim())
            if (opencodeModel.isNotBlank()) putString("model_opencode", opencodeModel.trim())
            if (clineUrl.isNotBlank()) putString("url_cline", clineUrl.trim())
            if (clineModel.isNotBlank()) putString("model_cline", clineModel.trim())
            apply()
        }
    }

    suspend fun gerarCodigoOuResposta(
        context: Context,
        systemPrompt: String,
        userPrompt: String,
        variante: Int = 0
    ): String = withContext(Dispatchers.IO) {
        val systemPromptFinal = runCatching { val perfil = com.seuprojeto.copilot.ui.design.MascotCustomProfileAndPowerHub.obterDiretrizDePersonalidadeIa(context); if (perfil.isBlank()) systemPrompt else systemPrompt + "\n\n" + perfil }.getOrDefault(systemPrompt)
        // Delega para o cerebro unificado (GeminiBrainCloneEngine) com system prompt do chamador
        // (inclui formato JSON/ferramentas quando vindo do CopilotProAgentCore).
        val respostaClone = try {
            GeminiBrainCloneEngine.pensarEResponderGratis(
                context = context,
                perguntaUsuario = userPrompt,
                historicoContexto = "",
                systemPromptExtra = systemPromptFinal
            )
        } catch (_: Exception) { "" }
        if (respostaClone.isNotBlank() && !respostaClone.startsWith("Os provedores gratuitos de IA oscilaram")) {
            return@withContext respostaClone
        }

        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val tokensEstimadosEntrada = ((systemPrompt.length + userPrompt.length) / 4).coerceAtLeast(1)

        val modeloAtivoId = prefs.getString("modelo_ativo_id", "") ?: ""
        // BYOK / provedores configuráveis (mantêm systemPrompt do chamador intacto)
        val openaiKey = prefs.getString("key_openai", "") ?: ""
        if (openaiKey.isNotBlank() && (modeloAtivoId.startsWith("gpt-") || modeloAtivoId.startsWith("openai"))) {
            comRetry { chamarOpenAiCompatible("https://api.openai.com/v1/chat/completions", openaiKey, modeloAtivoId.ifBlank { "gpt-4o-mini" }, "OpenAI", systemPromptFinal, userPrompt, tokensEstimadosEntrada) }?.let { return@withContext it }
        }
        val anthropicKey = prefs.getString("key_anthropic", "") ?: ""
        if (anthropicKey.isNotBlank() && (modeloAtivoId.startsWith("claude-") || modeloAtivoId.startsWith("anthropic"))) {
            comRetry { chamarAnthropic("https://api.anthropic.com/v1/messages", anthropicKey, modeloAtivoId.removePrefix("anthropic/").ifBlank { "claude-3-5-sonnet-latest" }, "Anthropic", systemPromptFinal, userPrompt, tokensEstimadosEntrada) }?.let { return@withContext it }
        }
        val xaiKey = prefs.getString("key_xai", "") ?: ""
        if (xaiKey.isNotBlank() && (modeloAtivoId.startsWith("grok-") || modeloAtivoId.startsWith("xai"))) {
            comRetry { chamarOpenAiCompatible("https://api.x.ai/v1/chat/completions", xaiKey, modeloAtivoId.ifBlank { "grok-3-mini" }, "xAI", systemPromptFinal, userPrompt, tokensEstimadosEntrada) }?.let { return@withContext it }
        }
        val opencodeKey = prefs.getString("key_opencode", "") ?: ""
        if (opencodeKey.isNotBlank() && modeloAtivoId.startsWith("opencode")) {
            val ocUrl = prefs.getString("url_opencode", "")?.ifBlank { "https://opencode.ai/v1/chat/completions" } ?: "https://opencode.ai/v1/chat/completions"
            val ocModel = prefs.getString("model_opencode", "")?.ifBlank { "gpt-4.1-mini" } ?: "gpt-4.1-mini"
            val isClaude = ocModel.startsWith("claude-", true)
            val resp = if (isClaude) comRetry { chamarAnthropic("https://opencode.ai/inference/anthropic/v1/messages", opencodeKey, ocModel, "OpenCode", systemPromptFinal, userPrompt, tokensEstimadosEntrada) }
                       else comRetry { chamarOpenAiCompatible(ocUrl, opencodeKey, ocModel, "OpenCode", systemPromptFinal, userPrompt, tokensEstimadosEntrada) }
            resp?.let { return@withContext it }
        }
        val clineKey = prefs.getString("key_cline", "") ?: ""
        if (clineKey.isNotBlank() && modeloAtivoId.startsWith("cline")) {
            val clUrl = prefs.getString("url_cline", "")?.ifBlank { "https://api.cline.bot/v1/chat/completions" } ?: "https://api.cline.bot/v1/chat/completions"
            val clModel = prefs.getString("model_cline", "")?.ifBlank { "cline-free/nemotron-3.5-super-vl" } ?: "cline-free/nemotron-3.5-super-vl"
            comRetry { chamarOpenAiCompatible(clUrl, clineKey, clModel, "Cline", systemPromptFinal, userPrompt, tokensEstimadosEntrada) }?.let { return@withContext it }
        }
        val githubKey = prefs.getString("key_github", "")?.ifBlank { prefs.getString("key_github_classic", "") ?: "" } ?: ""
        if (githubKey.isNotBlank() && (modeloAtivoId.startsWith("github") || modeloAtivoId.startsWith("github/"))) {
            val ghModel = when {
                modeloAtivoId.startsWith("github/") -> modeloAtivoId.removePrefix("github/")
                else -> prefs.getString("model_github", "")?.ifBlank { "gpt-4o" } ?: "gpt-4o"
            }
            comRetry { chamarOpenAiCompatible("https://models.github.ai/inference/chat/completions", githubKey, ghModel.ifBlank { "gpt-4o" }, "GitHub Models", systemPromptFinal, userPrompt, tokensEstimadosEntrada) }?.let { return@withContext it }
        }
        val customKey = prefs.getString("key_custom", "") ?: ""
        if (customKey.isNotBlank() && modeloAtivoId.startsWith("custom")) {
            val cuUrl = prefs.getString("url_custom", "") ?: ""
            val cuModel = prefs.getString("model_custom", "")?.ifBlank { "default" } ?: "default"
            if (cuUrl.isNotBlank()) comRetry { chamarOpenAiCompatible(cuUrl, customKey, cuModel, "Custom", systemPromptFinal, userPrompt, tokensEstimadosEntrada) }?.let { return@withContext it }
        }

        val orKey = prefs.getString("key_openrouter", "") ?: ""
        if (orKey.isNotBlank()) {
            val lista = modelosAtivos(context, "openrouter", "https://openrouter.ai/api/v1/models", orKey).ifEmpty { MODELOS_OPENROUTER.map { it.first } }
            chamarComRotacao(prefs, modeloAtivoId, lista, variante, "openrouter") { modelo ->
                chamarOpenAiCompatible(
                    endpoint = "https://openrouter.ai/api/v1/chat/completions",
                    apiKey = orKey,
                    model = modelo,
                    nomeExibicao = "OpenRouter · $modelo",
                    system = systemPromptFinal,
                    user = userPrompt,
                    tokensEntrada = tokensEstimadosEntrada
                )
            }?.let { return@withContext it }
        }

        val groqKey = prefs.getString("key_groq", "") ?: ""
        if (groqKey.isNotBlank()) {
            val lista = modelosAtivos(context, "groq", "https://api.groq.com/openai/v1/models", groqKey).ifEmpty { MODELOS_GROQ.map { it.first } }
            chamarComRotacao(prefs, modeloAtivoId, lista, variante, "groq") { modelo ->
                chamarOpenAiCompatible(
                    endpoint = "https://api.groq.com/openai/v1/chat/completions",
                    apiKey = groqKey,
                    model = modelo,
                    nomeExibicao = "Groq · $modelo",
                    system = systemPromptFinal,
                    user = userPrompt,
                    tokensEntrada = tokensEstimadosEntrada
                )
            }?.let { return@withContext it }
        }

        val cerebrasKey = prefs.getString("key_cerebras", "") ?: ""
        if (cerebrasKey.isNotBlank()) {
            val lista = MODELOS_CEREBRAS.map { it.first }
            chamarComRotacao(prefs, modeloAtivoId, lista, variante, "cerebras") { modelo ->
                chamarOpenAiCompatible(
                    endpoint = "https://api.cerebras.ai/v1/chat/completions",
                    apiKey = cerebrasKey,
                    model = modelo,
                    nomeExibicao = "Cerebras · $modelo",
                    system = systemPromptFinal,
                    user = userPrompt,
                    tokensEntrada = tokensEstimadosEntrada
                )
            }?.let { return@withContext it }
        }

        val mistralKey = prefs.getString("key_mistral", "") ?: ""
        if (mistralKey.isNotBlank()) {
            comRetry {
                chamarOpenAiCompatible(
                    endpoint = "https://api.mistral.ai/v1/chat/completions",
                    apiKey = mistralKey,
                    model = "mistral-small-latest",
                    nomeExibicao = "Mistral · Small (Free Tier)",
                    system = systemPromptFinal,
                    user = userPrompt,
                    tokensEntrada = tokensEstimadosEntrada
                )
            }?.let { return@withContext it }
        }

val geminiKey = prefs.getString("key_gemini", "") ?: ""
        if (geminiKey.isNotBlank()) {
            comRetry { chamarGeminiGratuito(geminiKey, systemPromptFinal, userPrompt, tokensEstimadosEntrada) }
                ?.let { return@withContext it }
        }

        comRetry { chamarPollinationsSemChave(systemPromptFinal, userPrompt, tokensEstimadosEntrada) }
            ?: "Sem resposta dos provedores gratuitos no momento. Verifique sua conexão."
    }

    /**
     * Fronteira unificada do roteador: qualquer consumidor do Terminal chama esta funcao.
     * Delega para o pipeline completo de provedores gratuitos + BYOK com fallback honesto.
     */
    suspend fun gerarRespostaComFallback(context: Context, userPrompt: String, systemPrompt: String): String =
        gerarCodigoOuResposta(context, systemPrompt, userPrompt)

    /** Uma nova tentativa automática quando a chamada gratuita oscila (timeout/rede). */
    private fun <T> comRetry(bloco: () -> T?): T? {
        bloco()?.let { return it }
        try { Thread.sleep(400L) } catch (_: InterruptedException) { Thread.currentThread().interrupt() }
        return bloco()
    }

    /**
     * Matriz de saúde das rotas gratuitas. Mostra apenas se a chave existe,
     * nunca o valor. Usada pelo diagnóstico local sem depender de LLM.
     */
    /**
     * Catálogo de modelos gratuitos por provedor (comando /modelos do Terminal).
     * Modelos ":free" rotacionam periodicamente (janela de 24h em vários provedores),
     * por isso a lista é lida do estado atual do roteador a cada chamada.
     */
    fun catalogoModelosGratuitos(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        fun tem(k: String) = (prefs.getString(k, "") ?: "").isNotBlank()
        val st = statusAtual
        return buildString {
            appendLine("🧠 MODELOS GRATUITOS DISPONÍVEIS")
            appendLine("Modelo ativo agora: ${st.modeloAtivo}")
            appendLine()
            appendLine("• Pollinations (zero-key, sempre disponível):")
            appendLine("   - openai-coder · openai (texto/código) · flux (imagem)")
            appendLine("• OpenRouter (:free rotativo 24h) [${if (tem("key_openrouter")) "chave ok" else "sem chave"}]")
            MODELOS_OPENROUTER.forEach { appendLine("   - ${it.second}  (${it.first})") }
            appendLine("• Groq (free tier) [${if (tem("key_groq")) "chave ok" else "sem chave"}]")
            MODELOS_GROQ.forEach { appendLine("   - ${it.second}  (${it.first})") }
            appendLine("• Cerebras (free tier) [${if (tem("key_cerebras")) "chave ok" else "sem chave"}]")
            MODELOS_CEREBRAS.forEach { appendLine("   - ${it.second}  (${it.first})") }
            appendLine("• Outros com chave: Gemini, HuggingFace, Mistral, OpenAI, Anthropic, xAI, OpenCode, Cline, Custom")
            appendLine()
            append("Os modelos ':free' rodam em janelas rotativas (≈24h) e são regenerados: ")
            append("se um falhar, o roteador tenta o próximo automaticamente. Use /key para configurar chaves.")
        }
    }

    /**
     * Troca o modelo ativo por busca textual (comando /modelo do Terminal).
     * Ex.: /modelo groq · /modelo qwen · /modelo pollinations (volta ao zero-key).
     */
    fun definirModeloAtivoPorBusca(context: Context, busca: String): String {
        val termo = busca.trim().lowercase()
        if (termo.isBlank()) return "Uso: /modelo <nome ou provedor>   (ex.: /modelo groq)"
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (termo.contains("pollinations") || termo.contains("zero")) {
            prefs.edit()
                .putString("modelo_ativo_id", "pollinations/openai-coder")
                .putString("modelo_ativo_nome", "Pollinations Coder (Zero-Key)")
                .putBoolean("modo_zero_key_ativo", true)
                .apply()
            return "✅ Modelo ativo: Pollinations Coder (Zero-Key)"
        }
        val candidatos = MODELOS_OPENROUTER + MODELOS_GROQ + MODELOS_CEREBRAS
        val achado = candidatos.firstOrNull {
            it.second.lowercase().contains(termo) || it.first.lowercase().contains(termo)
        } ?: return "Nenhum modelo corresponde a '$busca'. Use /modelos para ver a lista."
        prefs.edit()
            .putString("modelo_ativo_id", achado.first)
            .putString("modelo_ativo_nome", achado.second)
            .putBoolean("modo_zero_key_ativo", false)
            .apply()
        statusAtual = StatusContextoAgente(achado.second, 0, LIMITE_TOKENS_PADRAO, 0)
        return "✅ Modelo ativo: ${achado.second}  (${achado.first})"
    }

    fun matrizSaudeGratuita(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        fun estado(k: String) = if ((prefs.getString(k, "") ?: "").isNotBlank()) "chave configurada" else "sem chave"
        val st = statusAtual
        return buildString {
            appendLine("Modelo ativo: ${st.modeloAtivo} · contexto ${st.percentualUso}%")
            appendLine("- OpenRouter (:free): ${estado("key_openrouter")}")
            appendLine("- Groq: ${estado("key_groq")}")
            appendLine("- Cerebras: ${estado("key_cerebras")}")
            appendLine("- HuggingFace: ${estado("key_huggingface")}")
            appendLine("- Gemini: ${estado("key_gemini")}")
            appendLine("- Mistral: ${estado("key_mistral")}")
            appendLine("- OpenAI: ${estado("key_openai")}")
            appendLine("- Anthropic: ${estado("key_anthropic")}")
            appendLine("- xAI: ${estado("key_xai")}")
            appendLine("- OpenCode: ${estado("key_opencode")}")
            appendLine("- Cline: ${estado("key_cline")}")
            appendLine("- Custom: ${estado("key_custom")}")
            appendLine("- Pollinations (zero-key): pronto (sem chave)")
            append("BYOK ativo preserva systemPrompt/planner JSON do agente.")
        }
    }


    private fun chamarOpenAiCompatible(
        endpoint: String,
        apiKey: String,
        model: String,
        nomeExibicao: String,
        system: String,
        user: String,
        tokensEntrada: Int
    ): String? {
        var connRef: HttpURLConnection? = null
        return try {
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 35_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Authorization", "Bearer $apiKey")
            }.also { connRef = it }
            val payload = JSONObject().apply {
                put("model", model)
                put("temperature", 0.2)
                put("max_tokens", 4096)
                put("messages", JSONArray().apply {
                    put(JSONObject().put("role", "system").put("content", system))
                    put(JSONObject().put("role", "user").put("content", user))
                })
            }
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode in 200..299) {
                val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                val texto = json.getJSONArray("choices").getJSONObject(0)
                    .getJSONObject("message").getString("content").trim()
                atualizarTelemetriaTokens(nomeExibicao, tokensEntrada + (texto.length / 4))
                texto
            } else null
        } catch (_: Exception) {
            null
        } finally { runCatching { connRef?.disconnect() } }
    }

    private fun chamarAnthropic(
        endpoint: String,
        apiKey: String,
        model: String,
        nomeExibicao: String,
        system: String,
        user: String,
        tokensEntrada: Int
    ): String? {
        var connRef: HttpURLConnection? = null
        return try {
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 45_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("x-api-key", apiKey)
                setRequestProperty("anthropic-version", "2023-06-01")
            }.also { connRef = it }
            val payload = JSONObject().apply {
                put("model", model)
                put("max_tokens", 2048)
                put("system", system)
                put("messages", JSONArray().apply {
                    put(JSONObject().put("role", "user").put("content", user))
                })
            }
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode in 200..299) {
                val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                val texto = json.optJSONArray("content")?.optJSONObject(0)?.optString("text", "")?.trim().orEmpty()
                if (texto.isBlank()) return null
                atualizarTelemetriaTokens(nomeExibicao, tokensEntrada + (texto.length / 4))
                texto
            } else null
        } catch (_: Exception) { null } finally { runCatching { connRef?.disconnect() } }
    }

    private fun chamarGeminiGratuito(
        apiKey: String,
        system: String,
        user: String,
        tokensEntrada: Int
    ): String? {
        var connRef: HttpURLConnection? = null
        return try {
            val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-flash-lite-latest:generateContent?key=$apiKey")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 35_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }.also { connRef = it }
            val body = JSONObject().apply {
                put("contents", JSONArray().apply {
                    put(JSONObject().put("parts", JSONArray().apply {
                        put(JSONObject().put("text", "$system\n\nPedido:\n$user"))
                    }))
                })
            }
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode in 200..299) {
                val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                val texto = json.getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts").getJSONObject(0)
                    .getString("text").trim()
                atualizarTelemetriaTokens("Gemini 2.5 Flash (Free)", tokensEntrada + (texto.length / 4))
                texto
            } else null
        } catch (_: Exception) {
            null
        } finally { runCatching { connRef?.disconnect() } }
    }

    private fun chamarPollinationsSemChave(system: String, user: String, tokensEntrada: Int): String? {
        var connRef: HttpURLConnection? = null
        return try {
            val prompt = URLEncoder.encode("$system\n\n$user", "UTF-8")
            val url = URL("https://text.pollinations.ai/$prompt")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 35_000
            }.also { connRef = it }
            if (conn.responseCode in 200..299) {
                val texto = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }.trim()
                if (texto.isNotBlank() && !texto.startsWith("<")) {
                    atualizarTelemetriaTokens("Pollinations AI (Zero-Key Free)", tokensEntrada + (texto.length / 4))
                    texto
                } else null
            } else null
        } catch (_: Exception) {
            null
        } finally { runCatching { connRef?.disconnect() } }
    }

    private fun atualizarTelemetriaTokens(modelo: String, novosTokens: Int) {
        val acumulado = (statusAtual.tokensUsados + novosTokens).coerceAtMost(LIMITE_TOKENS_PADRAO)
        val pct = ((acumulado * 100.0) / LIMITE_TOKENS_PADRAO).toInt().coerceIn(0, 100)
        statusAtual = StatusContextoAgente(modelo, acumulado, LIMITE_TOKENS_PADRAO, pct)
    }

    fun resetarContextoSessao() {
        statusAtual = statusAtual.copy(tokensUsados = 0, percentualUso = 0)
    }
}
