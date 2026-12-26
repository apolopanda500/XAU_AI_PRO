package com.seuprojeto.copilot.automation.engine

import android.content.Context
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

object OmniSkillsMcpPluginRegistry {

    private const val PREFS_EXT = "copilot_extensions_vault_v12"

    fun listarTodasSkillsReais(context: Context): String {
        val appCtx = context.applicationContext
        val spModels = appCtx.getSharedPreferences("copilot_free_models_2026", Context.MODE_PRIVATE)
        val modeloAtivo = spModels.getString("modelo_ativo_nome", "Pollinations Coder (Zero-Key)") ?: "Zero-Key"

        return """
            🧩 [SKILLS & PODERES ATIVOS DO COPILOT]
            
            1. 🎨 Geração Visual & Canvas:
               • criar foto <descrição>  → Gera imagem HD (Flux) e salva na galeria
               • criar script <pedido>   → Cria código completo e salva no disco
               • /canvas <nome> <pedido> → Abre editor visual com botão de envio
            
            2. 🌐 Pesquisa, Esportes & Cálculo:
               • pesquisar <assunto>     → Busca ao vivo (Wikipedia PT + Web)
               • esportes / jogos / odds → Placares e cotações reais do dia
               • calcular <expressão>    → Calculadora matemática e porcentagens
            
            3. 🤖 Motores de IA & Auto-Sync:
               • Motor Ativo: $modeloAtivo
               • modelos / /models sync  → Atualiza lista viva de IAs grátis/BYOK
            
            4. 🔌 Extensões (MCP, Plugins, Mods & Bots):
               • /mcp                    → Gerenciar servidores MCP conectados
               • /plugins e /mods        → Listar/executar plugins e mods locais
               • /bots                   → Gerenciar bots Webhook / Telegram
            
            5. 💾 Continuidade & Hardware:
               • salvar / continuar      → Auto-resume de sessões
               • backup / restaurar      → Exporta/restaura conta, XP e arquivos
               • /hw e /turbo            → Telemetria real e otimização de RAM
        """.trimIndent()
    }

    suspend fun gerenciarMcp(context: Context, argsRaw: String): String = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val args = argsRaw.trim()
        val sp = appCtx.getSharedPreferences(PREFS_EXT, Context.MODE_PRIVATE)
        val hubUrl = appCtx.getSharedPreferences("copilot_prefs", Context.MODE_PRIVATE)
            .getString("hub_url", UnifiedEcosystemRouter.URL_HUB_PRODUCAO)
            ?.ifBlank { UnifiedEcosystemRouter.URL_HUB_PRODUCAO }
            ?: UnifiedEcosystemRouter.URL_HUB_PRODUCAO

        if (args.startsWith("add ", ignoreCase = true)) {
            val partes = args.substring(4).trim().split("\\s+".toRegex(), limit = 2)
            val nome = partes.getOrElse(0) { "" }.trim()
            val url = partes.getOrElse(1) { "" }.trim()
            if (nome.isEmpty() || (!url.startsWith("http://") && !url.startsWith("https://"))) {
                return@withContext "Uso: /mcp add <nome> <https://url-do-servidor-mcp>"
            }
            val atual = SafeReadingGuard.parseJsonArraySeguro(sp.getString("mcp_servers_json", "") ?: "") ?: JSONArray()
            val novo = JSONArray()
            for (i in 0 until atual.length()) {
                val item = atual.optJSONObject(i) ?: continue
                if (!item.optString("nome").equals(nome, ignoreCase = true)) novo.put(item)
            }
            novo.put(JSONObject().put("nome", nome).put("url", url))
            sp.edit().putString("mcp_servers_json", novo.toString()).apply()
            CentralEventHub.registrar(CategoriaEvento.SISTEMA, "MCP Adicionado", "$nome ($url)")
            return@withContext "✅ Servidor MCP '$nome' conectado ($url)."
        }

        if (args.startsWith("remove ", ignoreCase = true) || args.startsWith("rm ", ignoreCase = true)) {
            val alvo = args.substringAfter(" ").trim()
            if (alvo.isEmpty()) return@withContext "Uso: /mcp remove <nome>"
            val atual = SafeReadingGuard.parseJsonArraySeguro(sp.getString("mcp_servers_json", "") ?: "") ?: JSONArray()
            val novo = JSONArray()
            var removeu = false
            for (i in 0 until atual.length()) {
                val item = atual.optJSONObject(i) ?: continue
                if (item.optString("nome").equals(alvo, ignoreCase = true)) removeu = true else novo.put(item)
            }
            if (!removeu) return@withContext "Nenhum servidor MCP encontrado com o nome '$alvo'."
            sp.edit().putString("mcp_servers_json", novo.toString()).apply()
            CentralEventHub.registrar(CategoriaEvento.SISTEMA, "MCP Removido", alvo)
            return@withContext "🗑️ Servidor MCP '$alvo' removido."
        }

        val sb = StringBuilder("🔌 [SERVIDORES MCP CONECTADOS]\n")
        val statusHub = testarPingUrl(hubUrl)
        sb.appendLine("• Hub Principal: $hubUrl [$statusHub]")

        val arr = SafeReadingGuard.parseJsonArraySeguro(sp.getString("mcp_servers_json", "") ?: "") ?: JSONArray()
        if (arr.length() == 0) {
            sb.appendLine("• Nenhum servidor MCP adicional cadastrado.")
        } else {
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val nome = item.optString("nome")
                val url = item.optString("url")
                if (nome.isBlank() || url.isBlank()) continue
                val statusHttp = testarPingUrl(url)
                sb.appendLine("• $nome → $url [$statusHttp]")
            }
        }
        sb.append("\nComandos: /mcp add <nome> <https://url> | /mcp remove <nome>")
        return@withContext sb.toString()
    }

    fun listarOuCriarExtensaoLocal(context: Context, tipoPasta: String, argsRaw: String): String {
        val appCtx = context.applicationContext
        val pastaSegura = tipoPasta.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_").ifEmpty { "extensoes" }
        val dir = File(appCtx.filesDir, "copilot_workspace/$pastaSegura").apply { mkdirs() }
        val dirCanon = dir.canonicalPath
        val args = argsRaw.trim()

        if (args.startsWith("criar ", ignoreCase = true)) {
            val partes = args.substring(6).trim().split("\\s+".toRegex(), limit = 2)
            val nome = partes.getOrElse(0) { "ext_${System.currentTimeMillis() / 1000}" }
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .trim('.')
                .ifEmpty { "ext_${System.currentTimeMillis() / 1000}" }
            val conteudo = partes.getOrElse(1) { "// $pastaSegura criado pelo Copilot" }
            val nomeFinal = if (nome.contains(".")) nome else "$nome.json"
            val arquivo = File(dir, nomeFinal)
            if (!arquivo.canonicalPath.startsWith(dirCanon + File.separator)) {
                return "⚠️ Nome de arquivo inválido."
            }
            arquivo.writeText(conteudo, Charsets.UTF_8)
            CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Novo $pastaSegura", arquivo.absolutePath)
            return "✅ $pastaSegura salvo em:\n${arquivo.absolutePath}"
        }

        val arquivos = dir.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() } ?: emptyList()
        if (arquivos.isEmpty()) {
            return "📦 Pasta '$pastaSegura' vazia (${dir.absolutePath}).\nCrie um novo com: /$pastaSegura criar <nome> <conteúdo> ou peça 'criar script ...'"
        }

        val sb = StringBuilder("📦 [${pastaSegura.uppercase(Locale.US)} INSTALADOS (${arquivos.size})]\n")
        arquivos.forEachIndexed { idx, f ->
            sb.appendLine("${idx + 1}. ${f.name} (${(f.length() / 1024L).coerceAtLeast(1L)} KB)")
            sb.appendLine("   ${f.absolutePath}")
        }
        return sb.toString().trim()
    }

    fun listarMotoresAtivos(context: Context): String {
        val appCtx = context.applicationContext
        val spModels = appCtx.getSharedPreferences("copilot_free_models_2026", Context.MODE_PRIVATE)
        val iaAtiva = spModels.getString("modelo_ativo_nome", "Pollinations Coder (Zero-Key)") ?: "Zero-Key"

        return """
            ⚙️ [MOTORES REAIS EM OPERAÇÃO]
            • Motor IA Principal: $iaAtiva (Auto-Sync Vivo)
            • Motor Visual HD: Pollinations Flux Engine (1024x1024)
            • Motor Gráfico Analítico: Pro Chart + EMA/Fibonacci + IndicatorScript
            • Motor Pesquisa Web: Wikipedia PT REST + DuckDuckGo Instant
            • Motor Persistência: RealStorageVault + Auto-Resume
            • Motor Cronos & Hardware: America/Sao_Paulo + Kernel CPU/RAM/Bat
        """.trimIndent()
    }

    private fun testarPingUrl(urlStr: String): String {
        val conn = runCatching {
            (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4_000
                readTimeout = 4_000
                setRequestProperty("User-Agent", "CopilotUltra3D/13.0")
            }
        }.getOrNull() ?: return "URL Inválida"

        return try {
            val code = conn.responseCode
            if (code in 200..499) "HTTP $code" else "HTTP $code (Instável)"
        } catch (_: Exception) {
            "Offline/Timeout"
        } finally {
            runCatching { conn.disconnect() }
        }
    }
}
