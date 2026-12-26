package com.seuprojeto.copilot.automation.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.seuprojeto.copilot.CopilotAccessibilityService
import com.seuprojeto.copilot.CopilotInteractionGuard
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object AndroidExternalExecutionBridge {

    fun abrirNoNavegadorReal(context: Context, destinoRaw: String): String {
        val limpo = destinoRaw.trim()
        if (limpo.isEmpty()) return "Uso: /browser <url ou termo de busca>"

        val urlFinal = if (limpo.startsWith("http://") || limpo.startsWith("https://")) {
            limpo
        } else if (limpo.contains(".") && !limpo.contains(" ")) {
            "https://$limpo"
        } else {
            "https://www.google.com/search?q=${URLEncoder.encode(limpo, "UTF-8")}"
        }

        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(urlFinal)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Navegador Aberto", urlFinal)
            "🌐 Abrindo no navegador do Android:\n$urlFinal"
        } catch (e: Exception) {
            "⚠️ Não foi possível abrir o navegador: ${e.message}"
        }
    }

    fun diagnosticarELiberarPermissoes(context: Context, abrirTelaConfig: Boolean = false): String {
        val overlayOk = Settings.canDrawOverlays(context)
        val acessibilidadeOk = CopilotAccessibilityService.instance != null
        val acoesAutoOk = CopilotInteractionGuard.podeAgirNaTela(context)

        if (abrirTelaConfig) {
            try {
                val intent = if (!overlayOk) {
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                } else {
                    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                }.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                context.startActivity(intent)
            } catch (_: Exception) {}
        }

        return """
            🔐 [STATUS DE ACESSO & PODER NO ANDROID]
            • Sobreposição de Tela (Overlay): ${if (overlayOk) "✅ LIBERADA" else "⚠️ PENDENTE"}
            • Serviço de Acessibilidade (Controlar Apps): ${if (acessibilidadeOk) "✅ CONECTADO" else "⚠️ DESLIGADO (Ative em Ajustes > Acessibilidade)"}
            • Permissão de Ações na Tela (Opt-In): ${if (acoesAutoOk) "✅ AUTORIZADA" else "🔒 BLOQUEADA POR SEGURANÇA (Ative na aba Ajustes)"}
            • Armazenamento & Arquivos Locais: ✅ LIBERADO (${context.filesDir.absolutePath})
            
            Para abrir as permissões do Android agora, digite: /acesso liberar
        """.trimIndent()
    }

    suspend fun executarBateriaTestesReais(context: Context): String = withContext(Dispatchers.IO) {
        val sb = StringBuilder("🧪 [BATERIA DE TESTES REAIS NO DISPOSITIVO]\n")

        val testeFile = File(context.cacheDir, "teste_integridade_${System.currentTimeMillis()}.tmp")
        val diskOk = try {
            testeFile.writeText("OK_REAL", Charsets.UTF_8)
            val lido = testeFile.readText(Charsets.UTF_8) == "OK_REAL"
            testeFile.delete()
            lido
        } catch (_: Exception) { false }
        sb.appendLine("1. Armazenamento Físico (R/W): ${if (diskOk) "✅ PASS" else "❌ FAIL"}")

        val netStatus = try {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL("https://www.google.com/generate_204").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5_000
                    readTimeout = 5_000
                }
                val code = conn.responseCode
                if (code in 200..299 || code == 204) "PASS (HTTP $code)" else "WARN HTTP $code"
            } finally {
                conn?.disconnect()
            }
        } catch (e: Exception) { "FAIL (${e.javaClass.simpleName})" }
        sb.appendLine("2. Conectividade Externa: $netStatus")

        val hubUrl = context.getSharedPreferences("copilot_prefs", Context.MODE_PRIVATE)
            .getString("hub_url", "https://copilot-ultra-3d-hub.onrender.com") ?: ""
        val hubStatus = try {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL("$hubUrl/health").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10_000
                    readTimeout = 12_000
                }
                val code = conn.responseCode
                if (code == 200) "PASS (Online)" else "WARN HTTP $code"
            } finally {
                conn?.disconnect()
            }
        } catch (_: Exception) { "FAIL (Cold-start / Timeout)" }
        sb.appendLine("3. Hub Nuvem ($hubUrl): $hubStatus")

        val overlayOk = Settings.canDrawOverlays(context)
        val accOk = CopilotAccessibilityService.instance != null
        sb.appendLine("4. Overlay Flutuante: ${if (overlayOk) "✅ PASS" else "⚠️ Sem permissão"}")
        sb.appendLine("5. Acessibilidade Cross-App: ${if (accOk) "✅ CONECTADA" else "ℹ️ Desligada no Android"}")

        CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Testes Reais E2E", "Disco=$diskOk | Net=$netStatus")
        return@withContext sb.toString().trim()
    }
}
