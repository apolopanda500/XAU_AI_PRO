package com.seuprojeto.copilot.automation.engine

import android.content.Context
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class ModeloUniversalInfo(
    val id: String,
    val nome: String,
    val provedorKey: String,
    val categoria: String,
    val descricao: String
)

object UniversalAiProviderHub {

    val TODOS_MODELOS = listOf(
        ModeloUniversalInfo("pollinations/openai-coder", "Pollinations Coder", "", "GRATIS_FAB", "Pronto de fábrica - Código e raciocínio sem chave"),
        ModeloUniversalInfo("pollinations/flux-hd", "Pollinations Flux HD", "", "GRATIS_FAB", "Pronto de fábrica - Geração de imagens HD sem chave"),
        ModeloUniversalInfo("local/omni-engine", "Motor Local Instantâneo", "", "GRATIS_FAB", "Pronto de fábrica - Comandos, clima RJ, hardware e arquivos"),
        ModeloUniversalInfo("gemini-2.5-flash", "Google Gemini 2.5 Flash", "gemini", "GRATIS_OPT", "Grátis no AI Studio - Texto, imagens, áudio e PDFs"),
        ModeloUniversalInfo("llama-3.3-70b-versatile", "Groq Llama 3.3 70B", "groq", "GRATIS_OPT", "Grátis no Groq - Respostas ultrarrápidas"),
        ModeloUniversalInfo("qwen/qwen-2.5-coder-32b-instruct:free", "OpenRouter Qwen Coder", "openrouter", "GRATIS_OPT", "Grátis no OpenRouter - Engenharia de software"),
        ModeloUniversalInfo("gpt-4o", "OpenAI GPT-4o", "openai", "PAGO_PRO", "Conta OpenAI - Raciocínio multimodal avançado"),
        ModeloUniversalInfo("claude-3-7-sonnet-latest", "Anthropic Claude 3.7 Sonnet", "anthropic", "PAGO_PRO", "Conta Anthropic - Arquitetura e escrita de elite"),
        ModeloUniversalInfo("gemini-2.5-pro", "Google Gemini 2.5 Pro", "gemini", "PAGO_PRO", "Conta Google Cloud/AI - Contexto longo e análise profunda"),
        ModeloUniversalInfo("grok-3", "xAI Grok 3", "xai", "PAGO_PRO", "Conta xAI - Análise direta e raciocínio técnico"),
        ModeloUniversalInfo("opencode/zen-coder", "OpenCode Zen / Agent", "opencode", "PAGO_PRO", "Conta OpenCode - Engenharia de código e terminal autônomo"),
        ModeloUniversalInfo("cline/cline-agent", "Cline AI Agent", "cline", "PAGO_PRO", "Conta Cline - Planejamento, edição multi-arquivo e CLI"),
        ModeloUniversalInfo("custom/endpoint", "Servidor Customizado / Local", "custom", "PAGO_PRO", "Qualquer URL compatível com OpenAI (Ollama, vLLM, Proxy)")
    )

    private fun normalizarEndpointChatCompletions(urlRaw: String): String {
        val u = urlRaw.trim().trimEnd('/')
        if (u.isEmpty()) return ""
        return if (u.endsWith("/chat/completions") || u.endsWith("/completions")) {
            u
        } else {
            "$u/v1/chat/completions"
        }
    }

    fun salvarChaveProvedor(context: Context, provedorRaw: String, valorRaw: String): String {
        val appCtx = context.applicationContext
        val prov = provedorRaw.lowercase(Locale.ROOT).trim()
        val valor = valorRaw.trim()
        if (valor.isEmpty()) return "Informe a API Key. Exemplo: /key openai sk-..."

        val sp = appCtx.getSharedPreferences("copilot_free_models_2026", Context.MODE_PRIVATE).edit()
        return when (prov) {
            "openai", "gpt" -> {
                sp.putString("key_openai", valor)
                    .putString("modelo_ativo_id", "gpt-4o")
                    .putString("modelo_ativo_nome", "OpenAI GPT-4o (Pro)")
                    .apply()
                "Chave OpenAI salva e ativada (GPT-4o)!"
            }
            "anthropic", "claude" -> {
                sp.putString("key_anthropic", valor)
                    .putString("modelo_ativo_id", "claude-3-7-sonnet-latest")
                    .putString("modelo_ativo_nome", "Claude 3.7 Sonnet (Pro)")
                    .apply()
                "Chave Anthropic salva e ativada (Claude 3.7 Sonnet)!"
            }
            "xai", "grok" -> {
                sp.putString("key_xai", valor)
                    .putString("modelo_ativo_id", "grok-3")
                    .putString("modelo_ativo_nome", "xAI Grok 3 (Pro)")
                    .apply()
                "Chave xAI salva e ativada (Grok 3)!"
            }
            "gemini", "google" -> {
                sp.putString("key_gemini", valor)
                    .putString("modelo_ativo_id", "gemini-2.5-flash")
                    .putString("modelo_ativo_nome", "Google Gemini 2.5")
                    .apply()
                "Chave Google Gemini salva e ativada!"
            }
            "groq" -> {
                sp.putString("key_groq", valor)
                    .putString("modelo_ativo_id", "llama-3.3-70b-versatile")
                    .putString("modelo_ativo_nome", "Groq Llama 3.3 70B")
                    .apply()
                "Chave Groq salva e ativada!"
            }
            "openrouter", "or" -> {
                sp.putString("key_openrouter", valor)
                    .putString("modelo_ativo_id", "qwen/qwen-2.5-coder-32b-instruct:free")
                    .putString("modelo_ativo_nome", "OpenRouter")
                    .apply()
                "Chave OpenRouter salva e ativada!"
            }
            "opencode" -> {
                val partes = valor.split("|")
                val chave = partes.getOrElse(0) { "" }.trim()
                val urlCustom = partes.getOrElse(1) { "https://opencode.ai" }.trim()
                val modCustom = partes.getOrElse(2) { "gpt-5.4-mini" }.trim()
                if (chave.isEmpty()) return "Informe a API Key do OpenCode."
                sp.putString("key_opencode", chave)
                    .putString("url_opencode", urlCustom)
                    .putString("model_opencode", modCustom)
                    .putString("modelo_ativo_id", "opencode/$modCustom")
                    .putString("modelo_ativo_nome", "OpenCode ($modCustom)")
                    .apply()
                "Chave OpenCode salva e ativada ($modCustom)!"
            }
            "cline" -> {
                val partes = valor.split("|")
                val chave = partes.getOrElse(0) { "" }.trim()
                val urlCustom = partes.getOrElse(1) { "https://cline.bot" }.trim()
                val modCustom = partes.getOrElse(2) { "cline-free/nemotron-3.5-super-vl" }.trim()
                if (chave.isEmpty()) return "Informe a API Key do Cline."
                sp.putString("key_cline", chave)
                    .putString("url_cline", urlCustom)
                    .putString("model_cline", modCustom)
                    .putString("modelo_ativo_id", "cline/$modCustom")
                    .putString("modelo_ativo_nome", "Cline ($modCustom)")
                    .apply()
                "Chave Cline salva e ativada ($modCustom)!"
            }
            "custom" -> {
                val partes = valor.split("|")
                val url = partes.getOrElse(0) { "" }.trim()
                val key = partes.getOrElse(1) { "no-key" }.trim().ifEmpty { "no-key" }
                val mod = partes.getOrElse(2) { "default" }.trim().ifEmpty { "default" }
                if (!url.startsWith("http://") && !url.startsWith("https://")) {
                    return "Uso: /key custom https://seu-servidor|sua-chave|nome-modelo"
                }
                sp.putString("custom_url", url)
                    .putString("key_custom", key)
                    .putString("custom_model", mod)
                    .putString("modelo_ativo_id", "custom/endpoint")
                    .putString("modelo_ativo_nome", "Custom ($mod)")
                    .apply()
                "Endpoint customizado '$mod' salvo e ativado!"
            }
            "limpar", "reset" -> {
                sp.remove("key_gemini").remove("key_groq").remove("key_openrouter")
                    .remove("key_openai").remove("key_anthropic").remove("key_xai")
                    .remove("key_opencode").remove("key_cline").remove("key_custom")
                    .putString("modelo_ativo_id", "pollinations/openai-coder")
                    .putString("modelo_ativo_nome", "Pollinations Coder (Zero-Key)")
                    .apply()
                "Chaves opcionais removidas. Copilot voltou para o modo automático Zero-Key."
            }
            else -> "Provedores aceitos: openai, anthropic, gemini, groq, openrouter, xai, opencode, cline, custom (ou '/key limpar')."
        }
    }

    suspend fun executarNoModeloAtivo(context: Context, prompt: String, systemPrompt: String): String = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val sp = appCtx.getSharedPreferences("copilot_free_models_2026", Context.MODE_PRIVATE)
        val modeloId = sp.getString("modelo_ativo_id", "pollinations/openai-coder") ?: "pollinations/openai-coder"

        val respostaPro = when {
            modeloId.startsWith("gpt-") -> {
                val k = sp.getString("key_openai", "")?.trim().orEmpty()
                if (k.isNotBlank()) chamarPadraoOpenAI(normalizarEndpointChatCompletions("https://api.openai.com"), k, modeloId, systemPrompt, prompt) else ""
            }
            modeloId.startsWith("claude-") -> {
                val k = sp.getString("key_anthropic", "")?.trim().orEmpty()
                if (k.isNotBlank()) chamarAnthropicClaude(k, modeloId, systemPrompt, prompt) else ""
            }
            modeloId.startsWith("grok-") -> {
                val k = sp.getString("key_xai", "")?.trim().orEmpty()
                if (k.isNotBlank()) chamarPadraoOpenAI(normalizarEndpointChatCompletions("https://api.x.ai"), k, modeloId, systemPrompt, prompt) else ""
            }
            modeloId.startsWith("opencode/") -> {
                val k = sp.getString("key_opencode", "")?.trim().orEmpty()
                val u = sp.getString("url_opencode", "https://opencode.ai")?.trim().orEmpty()
                val m = sp.getString("model_opencode", "gpt-5.4-mini")?.trim().orEmpty()
                if (k.isNotBlank() && u.isNotBlank()) {
                    chamarPadraoOpenAI(normalizarEndpointChatCompletions(u), k, m, systemPrompt, prompt)
                } else ""
            }
            modeloId.startsWith("cline/") -> {
                val k = sp.getString("key_cline", "")?.trim().orEmpty()
                val u = sp.getString("url_cline", "https://cline.bot")?.trim().orEmpty()
                val m = sp.getString("model_cline", "cline-free/nemotron-3.5-super-vl")?.trim().orEmpty()
                if (k.isNotBlank() && u.isNotBlank()) {
                    chamarPadraoOpenAI(normalizarEndpointChatCompletions(u), k, m, systemPrompt, prompt)
                } else ""
            }
            modeloId == "custom/endpoint" -> {
                val u = sp.getString("custom_url", "")?.trim().orEmpty()
                val k = sp.getString("key_custom", "no-key")?.trim().orEmpty()
                val m = sp.getString("custom_model", "default")?.trim().orEmpty()
                if (u.isNotBlank()) {
                    chamarPadraoOpenAI(normalizarEndpointChatCompletions(u), k, m, systemPrompt, prompt)
                } else ""
            }
            else -> ""
        }

        if (respostaPro.isNotBlank()) {
            CentralEventHub.registrar(CategoriaEvento.IA_VOZ, "Modelo Pro ($modeloId)", "Resposta concluída")
            return@withContext respostaPro
        }

        return@withContext GeminiBrainCloneEngine.pensarEResponderGratis(
            context = appCtx,
            perguntaUsuario = prompt,
            historicoContexto = "",
            systemPromptExtra = systemPrompt
        )
    }

    private fun chamarPadraoOpenAI(endpoint: String, apiKey: String, model: String, system: String, user: String): String {
        val conn = runCatching {
            (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 20_000
                readTimeout = 35_000
                if (apiKey.isNotBlank() && apiKey != "no-key") {
                    setRequestProperty("Authorization", "Bearer $apiKey")
                }
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }.getOrNull() ?: return ""

        return try {
            val msgs = JSONArray()
                .put(JSONObject().put("role", "system").put("content", system))
                .put(JSONObject().put("role", "user").put("content", user))
            val body = JSONObject()
                .put("model", model)
                .put("messages", msgs)
                .toString()
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode !in 200..299) return ""
            val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = SafeReadingGuard.parseJsonSeguro(raw) ?: return ""
            json.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.optString("content", "")?.trim().orEmpty()
        } catch (_: Exception) {
            ""
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    private fun chamarAnthropicClaude(apiKey: String, model: String, system: String, user: String): String {
        val conn = runCatching {
            (URL("https://api.anthropic.com/v1/messages").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 20_000
                readTimeout = 35_000
                setRequestProperty("x-api-key", apiKey)
                setRequestProperty("anthropic-version", "2023-06-01")
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }.getOrNull() ?: return ""

        return try {
            val body = JSONObject()
                .put("model", model)
                .put("max_tokens", 2048)
                .put("system", system)
                .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", user)))
                .toString()
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode !in 200..299) return ""
            val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = SafeReadingGuard.parseJsonSeguro(raw) ?: return ""
            json.optJSONArray("content")?.optJSONObject(0)?.optString("text", "")?.trim().orEmpty()
        } catch (_: Exception) {
            ""
        } finally {
            runCatching { conn.disconnect() }
        }
    }
}
