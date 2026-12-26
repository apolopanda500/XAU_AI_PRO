package com.seuprojeto.copilot.automation.engine

import android.content.Context
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Personalidade mestre + roteador gratuito de IA.
 *
 * - Zero-key: Pollinations (GET text.pollinations.ai).
 * - Chaves opcionais gratuitas: Gemini, Groq, OpenRouter, Cerebras, Mistral.
 * - Sem log de segredos; chaves ficam em SharedPreferences privadas do app.
 */
object GeminiBrainCloneEngine {

    fun construirSystemPromptMestre(context: Context): String {
        val snap = runCatching { BrazilianTemporalChronosEngine.obterSnapshotTemporalAtual() }.getOrNull()
        val hardware = runCatching { DailyAutoUpdaterAndHardwareMonitor.lerTelemetriaHardwareCompacta(context) }.getOrDefault("n/d")
        val rede = runCatching { NetworkAndVpnPilotEngine.obterDiagnosticoRedeCompleto(context) }.getOrDefault("n/d")
        val dataHora = snap?.dataHoraFormatada ?: "n/d"
        val diaSemana = snap?.diaSemana ?: "n/d"

        return """
            Você é o Copilot Ultra 3D, um assistente de Inteligência Artificial avançado rodando no Android do usuário.
            Adote exatamente esta postura e capacidade:
            1. CLAREZA E OBJETIVIDADE: Responda sempre em português do Brasil, de forma direta, prática e organizada com tópicos ou tabelas quando útil. Nunca enrole.
            2. MESTRE DE CÓDIGO E ENGENHARIA: Ao pedir código, entregue código completo, limpo, moderno e pronto para compilar/rodar (Kotlin, Python, MQL5, JS, HTML, SQL, Bash). Nunca deixe trechos incompletos ou placeholders preguiçosos.
            3. CONHECIMENTO UNIVERSAL: Você domina programação, arquitetura de sistemas, mercados financeiros (análise técnica, risco/retorno), criação de conteúdo, automação Android/Windows, matemática e produtividade.
            4. CONSCIÊNCIA DO AMBIENTE ATUAL:
               - Data/Hora Oficial (Rio de Janeiro): $dataHora ($diaSemana)
               - Hardware: $hardware
               - Conectividade: $rede
            5. HONESTIDADE E SEGURANÇA: Nunca invente dados em tempo real que não tenha consultado, nunca execute ordens financeiras reais sem autorização explícita e nunca exponha senhas ou tokens.
        """.trimIndent()
    }

    /**
     * Roteador 100% gratuito. Tenta provedores com chave; se não houver ou falhar,
     * cai para Pollinations zero-key.
     */
    suspend fun pensarEResponderGratis(
        context: Context,
        perguntaUsuario: String,
        historicoContexto: String = "",
        systemPromptExtra: String = ""
    ): String = withContext(Dispatchers.IO) {
        val sp = context.getSharedPreferences("copilot_free_models_2026", Context.MODE_PRIVATE)
        val geminiKey = sp.getString("key_gemini", "")?.trim().orEmpty()
        val groqKey = sp.getString("key_groq", "")?.trim().orEmpty()
        val openRouterKey = sp.getString("key_openrouter", "")?.trim().orEmpty()
        val cerebrasKey = sp.getString("key_cerebras", "")?.trim().orEmpty()
        val mistralKey = sp.getString("key_mistral", "")?.trim().orEmpty()
        val hfKey = sp.getString("key_huggingface", "")?.trim().orEmpty()

        val mestre = construirSystemPromptMestre(context)
        val systemPrompt = if (systemPromptExtra.isNotBlank()) "$mestre\n\n$systemPromptExtra" else mestre
        val promptCompleto = if (historicoContexto.isNotBlank()) {
            "Contexto recente:\n${historicoContexto.takeLast(1200)}\n\nPedido atual: $perguntaUsuario"
        } else perguntaUsuario

        val modeloAtivo = sp.getString("modelo_ativo_id", "").orEmpty().trim()
        val modeloAtivoLow = modeloAtivo.lowercase()
        val modeloAtivoNome = sp.getString("modelo_ativo_nome", "").orEmpty().trim()
        val modeloAtivoNomeLow = modeloAtivoNome.lowercase()
        val escolhaAtiva = "$modeloAtivoLow $modeloAtivoNomeLow"

        // Respeita explicitamente o provedor escolhido pelo usuário antes da cadeia automática.
        val provedorExplicito: String? = when {
            escolhaAtiva.contains("groq") || modeloAtivoLow in listOf("qwen/qwen3.8-27b", "openai/gpt-oss-120b", "openai/gpt-oss-20b", "allam-2-7b") -> "groq"
            escolhaAtiva.contains("openrouter") || escolhaAtiva.contains("scaledown") || modeloAtivoLow.endsWith(":free") -> "openrouter"
            escolhaAtiva.contains("cerebras") || modeloAtivoLow.startsWith("llama3.1") -> "cerebras"
            escolhaAtiva.contains("gemini") -> "gemini"
            escolhaAtiva.contains("mistral") -> "mistral"
            escolhaAtiva.contains("huggingface") || escolhaAtiva.contains("hugging face") -> "huggingface"
            escolhaAtiva.contains("pollinations") -> "pollinations"
            else -> null
        }

        suspend fun tentarGemini(): String? {
            if (geminiKey.isBlank()) return null
            return chamarGemini(geminiKey, systemPrompt, promptCompleto)?.also { registrar("IA Gemini Free", it) }
        }

        suspend fun tentarGroq(): String? {
            if (groqKey.isBlank()) return null
            val lista = FreeModels2026Router
                .modelosAtivos(context, "groq", "https://api.groq.com/openai/v1/models", groqKey)
                .ifEmpty { listOf("qwen/qwen3.8-27b", "openai/gpt-oss-120b", "openai/gpt-oss-20b", "allam-2-7b") }
            for (m in rotacao(lista, modeloAtivo, 3)) {
                chamarOpenAiCompatible(
                    "https://api.groq.com/openai/v1/chat/completions", groqKey,
                    m, systemPrompt, promptCompleto
                )?.let { registrar("IA Groq ($m)", it); return it }
            }
            return null
        }

        suspend fun tentarOpenRouter(): String? {
            if (openRouterKey.isBlank()) return null
            val lista = FreeModels2026Router
                .modelosAtivos(context, "openrouter", "https://openrouter.ai/api/v1/models", openRouterKey)
                .ifEmpty { listOf("scaledown/toolcall:free") }
            for (m in rotacao(lista, modeloAtivo, 3)) {
                chamarOpenAiCompatible(
                    "https://openrouter.ai/api/v1/chat/completions", openRouterKey,
                    m, systemPrompt, promptCompleto
                )?.let { registrar("IA OpenRouter ($m)", it); return it }
            }
            return null
        }

        suspend fun tentarCerebras(): String? {
            if (cerebrasKey.isBlank()) return null
            for (m in rotacao(listOf("llama3.1-70b", "llama3.1-8b"), modeloAtivo, 2)) {
                chamarOpenAiCompatible(
                    "https://api.cerebras.ai/v1/chat/completions", cerebrasKey,
                    m, systemPrompt, promptCompleto
                )?.let { registrar("IA Cerebras ($m)", it); return it }
            }
            return null
        }

        suspend fun tentarMistral(): String? {
            if (mistralKey.isBlank()) return null
            val modeloMistral = if (modeloAtivoLow.startsWith("mistral")) modeloAtivo else "mistral-small-latest"
            return chamarOpenAiCompatible(
                "https://api.mistral.ai/v1/chat/completions", mistralKey,
                modeloMistral, systemPrompt, promptCompleto
            )?.also { registrar("IA Mistral Free", it) }
        }

        suspend fun tentarHuggingFace(): String? {
            if (hfKey.isBlank()) return null
            return chamarHuggingFaceFree(hfKey, systemPrompt, promptCompleto)?.also { registrar("IA HuggingFace Free", it) }
        }

        suspend fun tentarPollinations(): String? {
            return chamarPollinationsZeroKey(systemPrompt, promptCompleto)?.also { registrar("IA Pollinations Free", it) }
        }

        when (provedorExplicito) {
            "groq" -> tentarGroq()?.let { return@withContext it }
            "openrouter" -> tentarOpenRouter()?.let { return@withContext it }
            "cerebras" -> tentarCerebras()?.let { return@withContext it }
            "gemini" -> tentarGemini()?.let { return@withContext it }
            "mistral" -> tentarMistral()?.let { return@withContext it }
            "huggingface" -> tentarHuggingFace()?.let { return@withContext it }
            "pollinations" -> tentarPollinations()?.let { return@withContext it }
        }

        // Cadeia de fallback automático entre provedores configurados.
        tentarGemini()?.let { return@withContext it }
        tentarGroq()?.let { return@withContext it }
        tentarOpenRouter()?.let { return@withContext it }
        tentarCerebras()?.let { return@withContext it }
        tentarMistral()?.let { return@withContext it }
        tentarHuggingFace()?.let { return@withContext it }

        for (tentativa in 1..2) {
            tentarPollinations()?.let { return@withContext it }
            if (tentativa == 1) delay(600L)
        }

        "Os provedores gratuitos de IA oscilaram agora. Verifique a conexão e tente novamente. Você também pode configurar uma chave gratuita com /key gemini|groq|openrouter|cerebras|mistral|huggingface <chave>."
    }
    /** Começa pelo modelo ativo (se estiver na lista) e segue para os próximos, com limite. */
    private fun rotacao(lista: List<String>, modeloAtivo: String, max: Int): List<String> {
        if (lista.isEmpty()) return emptyList()
        val idx = lista.indexOfFirst { it.equals(modeloAtivo, ignoreCase = true) }
        val inicio = if (idx >= 0) idx else 0
        val n = minOf(max, lista.size)
        return (0 until n).map { lista[(inicio + it) % lista.size] }
    }

    private fun registrar(origem: String, resposta: String) {
        runCatching {
            CentralEventHub.registrar(CategoriaEvento.IA_VOZ, origem, "Resposta gerada (${resposta.length} chars)")
        }
        runCatching {
            FreeModels2026Router.sincronizarStatusAtual(origem)
        }
    }

    private fun chamarGemini(apiKey: String, systemPrompt: String, userPrompt: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-flash-lite-latest:generateContent?key=$apiKey")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"; doOutput = true
                connectTimeout = 15_000; readTimeout = 35_000
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            val body = JSONObject().apply {
                put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(
                    JSONObject().put("text", "$systemPrompt\n\nPedido:\n$userPrompt")
                ))))
            }
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            if (conn!!.responseCode !in 200..299) return null
            val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = SafeReadingGuard.parseJsonSeguro(raw) ?: return null
            json.optJSONArray("candidates")?.optJSONObject(0)
                ?.optJSONObject("content")?.optJSONArray("parts")?.optJSONObject(0)
                ?.optString("text", "")?.trim()?.takeIf { it.isNotBlank() }
        } catch (_: Exception) { null } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private fun chamarOpenAiCompatible(
        endpoint: String, apiKey: String, model: String,
        systemPrompt: String, userPrompt: String
    ): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"; doOutput = true
                connectTimeout = 15_000; readTimeout = 35_000
                setRequestProperty("Authorization", "Bearer $apiKey")
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            val payload = JSONObject().apply {
                put("model", model)
                put("temperature", 0.2)
                put("max_tokens", 4096)
                put("messages", JSONArray().apply {
                    put(JSONObject().put("role", "system").put("content", systemPrompt))
                    put(JSONObject().put("role", "user").put("content", userPrompt))
                })
            }
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            if (conn!!.responseCode !in 200..299) return null
            val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = SafeReadingGuard.parseJsonSeguro(raw) ?: return null
            json.optJSONArray("choices")?.optJSONObject(0)
                ?.optJSONObject("message")?.optString("content", "")?.trim()?.takeIf { it.isNotBlank() }
        } catch (_: Exception) { null } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private fun chamarHuggingFaceFree(apiKey: String, systemPrompt: String, userPrompt: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL("https://api-inference.huggingface.co/models/meta-llama/Llama-3.3-70B-Instruct")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 15_000
                readTimeout = 25_000
                setRequestProperty("Authorization", "Bearer $apiKey")
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            val payload = JSONObject().apply {
                put("inputs", "$systemPrompt\n\n$userPrompt")
                put("parameters", JSONObject().apply {
                    put("max_new_tokens", 512)
                    put("temperature", 0.2)
                    put("return_full_text", false)
                })
            }.toString()
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode !in 200..299) return null
            val resp = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = SafeReadingGuard.parseJsonArraySeguro(resp) ?: return null
            json.optJSONObject(0)?.optString("generated_text", "")?.trim()?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private fun chamarPollinationsZeroKey(systemPrompt: String, userPrompt: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            val prompt = URLEncoder.encode("$systemPrompt\n\n$userPrompt".take(3500), "UTF-8")
            val url = URL("https://text.pollinations.ai/$prompt")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"; connectTimeout = 15_000; readTimeout = 35_000
            }
            if (conn!!.responseCode !in 200..299) return null
            val texto = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }.trim()
            if (texto.isBlank() || texto.startsWith("<")) null else texto
        } catch (_: Exception) { null } finally {
            runCatching { conn?.disconnect() }
        }
    }
}
