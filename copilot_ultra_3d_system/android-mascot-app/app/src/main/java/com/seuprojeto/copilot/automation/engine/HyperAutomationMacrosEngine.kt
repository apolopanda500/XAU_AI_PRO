package com.seuprojeto.copilot.automation.engine

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo
import com.seuprojeto.copilot.CopilotAccessibilityService
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import kotlinx.coroutines.delay

object HyperAutomationMacrosEngine {

    /**
     * PODER 1 - VISÃO DE TELA EM TEMPO REAL (lê texto visível com privacidade e zero vazamento)
     */
    fun extrairTextoCompletoDaTelaAtual(service: AccessibilityService? = CopilotAccessibilityService.instance): String {
        val root = service?.rootInActiveWindow
            ?: return "Ative o serviço de Acessibilidade do Copilot para eu ler o que está na tela."

        val textos = runCatching {
            val coletados = linkedSetOf<String>()
            coletarTextosRecursivo(root, coletados, profundidade = 0)
            coletados
        }.getOrElse { return "Leitura de tela ocupada no momento. Tente novamente em instantes." }

        return if (textos.isEmpty()) {
            "Nenhum texto legível encontrado nesta tela."
        } else {
            val compilado = textos.take(45).joinToString(" · ")
            CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Leitura de Tela", "${textos.size} blocos lidos")
            "Conteúdo visível na tela:\n$compilado"
        }
    }

    private fun coletarTextosRecursivo(
        node: AccessibilityNodeInfo?,
        out: MutableSet<String>,
        profundidade: Int
    ) {
        if (node == null || profundidade > 16 || out.size >= 60 || node.isPassword) return

        val t = node.text?.toString()?.trim()
        val d = node.contentDescription?.toString()?.trim()
        if (!t.isNullOrEmpty() && t.length in 2..160) {
            out.add(t)
        } else if (!d.isNullOrEmpty() && d.length in 2..160) {
            out.add(d)
        }

        val totalFilhos = node.childCount
        for (i in 0 until totalFilhos) {
            val filho = try { node.getChild(i) } catch (_: Exception) { null }
            if (filho != null) {
                try {
                    coletarTextosRecursivo(filho, out, profundidade + 1)
                } finally {
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                        @Suppress("DEPRECATION")
                        runCatching { filho.recycle() }
                    }
                }
            }
        }
    }

    /**
     * PODER 2 - ÁREA DE TRANSFERÊNCIA INTELIGENTE
     */
    fun lerAreaTransferencia(context: Context): String {
        return runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val texto = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
            if (texto.isEmpty()) "Área de transferência vazia." else texto
        }.getOrDefault("Área de transferência indisponível.")
    }

    fun copiarParaAreaTransferencia(context: Context, rotulo: String, texto: String): Boolean {
        if (texto.isBlank()) return false
        return runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText(rotulo, texto))
            true
        }.getOrDefault(false)
    }

    /**
     * PODER 3 - MACROS ENCADEADAS (até 12 etapas)
     * Ex: "/macro abrir whatsapp -> esperar 2s -> ler tela"
     */
    suspend fun executarMacroSequencial(
        context: Context,
        roteiroMacro: String,
        onPassoExecutado: (String) -> Unit
    ): String {
        val passos = roteiroMacro.split("->")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .take(12)

        if (passos.isEmpty()) return "Uso: /macro passo 1 -> passo 2 -> passo 3"

        val relatorio = mutableListOf<String>()
        for ((idx, passo) in passos.withIndex()) {
            val low = passo.lowercase()
            val resultadoPasso = when {
                low.startsWith("esperar ") || low.startsWith("aguardar ") -> {
                    val segs = Regex("\\d+").find(low)?.value?.toLongOrNull()?.coerceIn(1L, 15L) ?: 2L
                    delay(segs * 1000L)
                    "Aguardou ${segs}s"
                }
                low == "ler tela" || low == "/readscreen" -> extrairTextoCompletoDaTelaAtual()
                low == "colar" || low == "colar texto" || low == "paste" -> lerAreaTransferencia(context)
                low.startsWith("copiar ") -> {
                    val conteudo = passo.substring(7).trim()
                    if (copiarParaAreaTransferencia(context, "Copilot Macro", conteudo)) {
                        "Copiado para área de transferência (${conteudo.length} chars)"
                    } else {
                        "Falha ao copiar texto"
                    }
                }
                else -> {
                    val resAndroid = try {
                        UniversalAndroidAppPilot.executarAcaoUniversal(
                            context = context,
                            service = CopilotAccessibilityService.instance,
                            comando = passo
                        )
                    } catch (e: Exception) {
                        "Erro: ${e.message?.take(120)}"
                    }
                    resAndroid.ifEmpty { "Passo '$passo' processado" }
                }
            }
            val linha = "${idx + 1}. $resultadoPasso"
            relatorio.add(linha)
            onPassoExecutado(linha)
            delay(450L)
        }

        CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Macro Concluída", "${passos.size} passos executados")
        return "✅ Macro concluída (${passos.size} etapas):\n${relatorio.joinToString("\n")}"
    }
}
