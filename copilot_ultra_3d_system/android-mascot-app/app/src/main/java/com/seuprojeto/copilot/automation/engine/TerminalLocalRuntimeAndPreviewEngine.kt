package com.seuprojeto.copilot.automation.engine

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.webkit.WebSettings
import android.webkit.WebView
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.io.File
import java.security.MessageDigest
import java.util.Locale

/**
 * TerminalLocalRuntimeAndPreviewEngine (10/10) — Runtime local, Live Preview e Conselho Multi-Agente.
 */
object TerminalLocalRuntimeAndPreviewEngine {

    suspend fun processarRuntimeESwarm(
        context: Context,
        entradaRaw: String,
        chamarIa: suspend (systemPrompt: String, userPrompt: String) -> String
    ): String? {
        val cmd = entradaRaw.trim()
        val low = cmd.lowercase(Locale.ROOT)
        if (cmd.isEmpty()) return null

        if (low == "/preview" || low == "/visualizar" || low == "preview") {
            val projDir = AutonomousAgenticWorkspaceEngine.obterProjetoAtual(context)
            val indexHtml = File(projDir, "index.html")
            if (!indexHtml.exists()) {
                return "⚠️ Nenhum 'index.html' encontrado no projeto '${projDir.name}'. Crie um com '/build <ideia>' primeiro."
            }
            abrirModalPreviewProjetoWeb(context, projDir, indexHtml)
            return "🖥️ Abrindo Live Preview interativo de '${projDir.name}/index.html'..."
        }

        if (low.startsWith("/swarm ") || low.startsWith("/conselho ")) {
            val tema = cmd.substringAfter(" ").trim()
            if (tema.isEmpty()) {
                return "Uso: /swarm <descreva o desafio técnico ou projeto para os 3 agentes resolverem juntos>"
            }
            return executarConselhoMultiAgente(tema, chamarIa)
        }

        if (low.startsWith("/hash ")) {
            val texto = cmd.substringAfter(" ").trim()
            if (texto.isEmpty()) return "Uso: /hash <texto>"
            val sha = MessageDigest.getInstance("SHA-256").digest(texto.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(Locale.US, it) }
            return "🔐 SHA-256:\n$sha"
        }

        if (low.startsWith("/base64 ")) {
            val corpo = cmd.substringAfter(" ").trim()
            if (corpo.isEmpty()) return "Uso: /base64 <texto> ou /base64 decode <base64>"
            return if (corpo.startsWith("decode ", ignoreCase = true)) {
                val b64 = corpo.substring(7).trim()
                runCatching {
                    val dec = String(Base64.decode(b64, Base64.DEFAULT), Charsets.UTF_8)
                    "📦 Base64 Decodificado:\n$dec"
                }.getOrElse { "⚠️ Base64 inválido." }
            } else {
                val enc = Base64.encodeToString(corpo.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                "📦 Base64:\n$enc"
            }
        }

        if (low.startsWith("/json ")) {
            val rawJson = cmd.substringAfter(" ").trim()
            if (rawJson.isEmpty()) return "Uso: /json <json>"
            val formatted = if (rawJson.startsWith("[")) {
                SafeReadingGuard.parseJsonArraySeguro(rawJson)?.toString(2)
            } else {
                SafeReadingGuard.parseJsonSeguro(rawJson)?.toString(2)
            }
            return if (formatted != null) "✅ JSON Válido:\n$formatted" else "❌ JSON Inválido ou malformado."
        }

        if (low.startsWith("/run ")) {
            val alvo = cmd.substringAfter(" ").trim()
            if (alvo.isEmpty()) return "Uso: /run <expressão|json|comando>"
            return executarRunLocal(context, alvo)
        }

        return null
    }

    private suspend fun executarRunLocal(context: Context, alvo: String): String {
        val limpo = alvo.trim()
        val expr = limpo.replaceFirst(Regex("^(calcular|calc)\\s*", RegexOption.IGNORE_CASE), "").trim()
        val pareceMath = expr.matches(Regex("^[0-9+\\-*/().,\\s×÷]+$")) && expr.any { it in "+-*/×÷" }
        if (pareceMath) {
            return GoogleUniversalAssistantTools.calcularExpressao(expr)
        }
        if (limpo.startsWith("{") || limpo.startsWith("[")) {
            val formatted = if (limpo.startsWith("[")) {
                SafeReadingGuard.parseJsonArraySeguro(limpo)?.toString(2)
            } else {
                SafeReadingGuard.parseJsonSeguro(limpo)?.toString(2)
            }
            return if (formatted != null) "✅ JSON Válido:\n$formatted" else "❌ JSON Inválido ou malformado."
        }
        return try {
            val shell = CopilotCliShellEngine.tentarExecutarComandoNativoCli(context, limpo)
            if (shell.isNullOrBlank()) "Comando /run '$limpo' não reconhecido." else shell
        } catch (_: Exception) {
            "Falha no runtime local."
        }
    }

    private suspend fun executarConselhoMultiAgente(
        tema: String,
        chamarIa: suspend (systemPrompt: String, userPrompt: String) -> String
    ): String = coroutineScope {
        val arqJob = async {
            kotlinx.coroutines.withTimeoutOrNull(25_000L) {
                runCatching {
                    chamarIa("Você é o Agente Arquiteto 2026. Defina em 4 tópicos objetivos a melhor arquitetura, stack e fluxo de dados.", tema)
                }.getOrElse { "⚠️ Falha na resposta do Arquiteto: ${it.message.orEmpty().take(120)}" }
            } ?: "⏱️ Tempo limite excedido no Arquiteto (25s)."
        }
        val devJob = async {
            kotlinx.coroutines.withTimeoutOrNull(25_000L) {
                runCatching {
                    chamarIa("Você é o Agente Engenheiro Principal 2026. Forneça o núcleo de implementação prática e otimizada.", tema)
                }.getOrElse { "⚠️ Falha na resposta do Engenheiro: ${it.message.orEmpty().take(120)}" }
            } ?: "⏱️ Tempo limite excedido no Engenheiro (25s)."
        }
        val secJob = async {
            kotlinx.coroutines.withTimeoutOrNull(25_000L) {
                runCatching {
                    chamarIa("Você é o Agente Auditor de Segurança & Performance 2026. Aponte riscos, edge cases e otimizações críticas.", tema)
                }.getOrElse { "⚠️ Falha na resposta do Auditor: ${it.message.orEmpty().take(120)}" }
            } ?: "⏱️ Tempo limite excedido no Auditor (25s)."
        }

        val rArq = arqJob.await().trim().ifBlank { "Sem resposta." }
        val rDev = devJob.await().trim().ifBlank { "Sem resposta." }
        val rSec = secJob.await().trim().ifBlank { "Sem resposta." }
        """
            🧠 [CONSELHO MULTI-AGENTE 2026 · RESULTADO UNIFICADO]

            1️⃣ ARQUITETURA (@architect):
            $rArq

            2️⃣ IMPLEMENTAÇÃO (@coder):
            $rDev

            3️⃣ SEGURANÇA & PERFORMANCE (@auditor):
            $rSec
        """.trimIndent()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun abrirModalPreviewProjetoWeb(context: Context, projDir: File, indexFile: File) {
        Handler(Looper.getMainLooper()).post {
            if (context !is Activity || context.isFinishing || context.isDestroyed) {
                TerminalLinksAndProjectRunner.abrirArquivoNativoAndroid(context.applicationContext, indexFile.absolutePath)
                return@post
            }
            try {
                val webView = WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = true
                    settings.allowFileAccessFromFileURLs = false
                    settings.allowUniversalAccessFromFileURLs = false
                    settings.cacheMode = WebSettings.LOAD_NO_CACHE
                    loadUrl("file://${indexFile.absolutePath}")
                }
                AlertDialog.Builder(context)
                    .setTitle("Live Preview · ${projDir.name}")
                    .setView(webView)
                    .setPositiveButton("Fechar") { d, _ -> d.dismiss() }
                    .setOnDismissListener { runCatching { webView.destroy() } }
                    .show()
            } catch (_: Exception) {
                TerminalLinksAndProjectRunner.abrirArquivoNativoAndroid(context.applicationContext, indexFile.absolutePath)
            }
        }
    }
}
