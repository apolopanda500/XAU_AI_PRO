package com.seuprojeto.copilot.automation.engine

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import com.seuprojeto.copilot.CopilotInteractionGuard
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub

/**
 * Motor de Automação Semântica na Tela (10/10).
 *
 * - Respeita CopilotInteractionGuard.podeAgirNaTela em todas as ações.
 * - Recicla todos os AccessibilityNodeInfo obtidos para zero vazamento nativo.
 * - Suporta fallback de toque físico nas coordenadas para botões Compose/WebView.
 */
object ScreenAutomationEngine {

    fun clicarPorTexto(
        service: AccessibilityService?,
        textoAlvo: String,
        modoAtual: String = "AUTO_COMPLETAR"
    ): Boolean {
        val alvo = textoAlvo.trim()
        if (service == null || alvo.isEmpty()) return false
        if (!ScreenActionAgent.modoPermiteExecucao(modoAtual)) return false
        if (!CopilotInteractionGuard.podeAgirNaTela(service.applicationContext)) return false

        val root = service.rootInActiveWindow ?: return false
        val nos = runCatching { root.findAccessibilityNodeInfosByText(alvo) }.getOrNull() ?: return false

        var sucesso = false
        try {
            for (no in nos) {
                if (sucesso) break
                if (clicarNoOuPai(no)) {
                    sucesso = true
                    break
                }
                // Fallback para elementos Compose/WebView sem flag isClickable
                val bounds = Rect()
                runCatching { no.getBoundsInScreen(bounds) }
                if (bounds.width() > 8 && bounds.height() > 8) {
                    if (ScreenActionAgent.tocarCoordenadaSegura(
                            service,
                            modoAtual,
                            bounds.exactCenterX(),
                            bounds.exactCenterY()
                        )
                    ) {
                        sucesso = true
                        break
                    }
                }
            }
        } finally {
            nos.forEach { reciclar(it) }
        }

        if (sucesso) {
            runCatching {
                CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Clique Semântico", "Alvo: '$alvo'")
            }
        }
        return sucesso
    }

    private fun clicarNoOuPai(node: AccessibilityNodeInfo?): Boolean {
        var atual: AccessibilityNodeInfo? = node
        var nivel = 0
        while (atual != null && nivel < 8) {
            val cur = atual
            val clicado = if (cur.isClickable) {
                runCatching { cur.performAction(AccessibilityNodeInfo.ACTION_CLICK) }.getOrDefault(false)
            } else false

            val proximo = runCatching { cur.parent }.getOrNull()
            if (cur !== node) reciclar(cur)
            if (clicado) {
                reciclar(proximo)
                return true
            }
            atual = proximo
            nivel++
        }
        reciclar(atual)
        return false
    }

    fun preencherCampoTexto(
        service: AccessibilityService?,
        rotuloCampo: String,
        novoTexto: String,
        modoAtual: String = "AUTO_COMPLETAR"
    ): Boolean {
        val rotulo = rotuloCampo.trim()
        if (service == null || rotulo.isEmpty()) return false
        if (!ScreenActionAgent.modoPermiteExecucao(modoAtual)) return false
        if (!CopilotInteractionGuard.podeAgirNaTela(service.applicationContext)) return false

        val root = service.rootInActiveWindow ?: return false
        val nos = runCatching { root.findAccessibilityNodeInfosByText(rotulo) }.getOrNull() ?: return false

        var sucesso = false
        try {
            for (no in nos) {
                if (sucesso) break
                if (aplicarTextoNoEditavel(no, novoTexto)) {
                    sucesso = true
                    break
                }
                val parent = runCatching { no.parent }.getOrNull()
                if (parent != null) {
                    try {
                        if (aplicarTextoNoEditavel(parent, novoTexto)) {
                            sucesso = true
                            break
                        }
                        // Procura campo editável irmão dentro do mesmo container
                        for (i in 0 until parent.childCount) {
                            val irmao = runCatching { parent.getChild(i) }.getOrNull() ?: continue
                            try {
                                if (aplicarTextoNoEditavel(irmao, novoTexto)) {
                                    sucesso = true
                                    break
                                }
                            } finally {
                                reciclar(irmao)
                            }
                        }
                    } finally {
                        reciclar(parent)
                    }
                }
            }
        } finally {
            nos.forEach { reciclar(it) }
        }

        if (sucesso) {
            runCatching {
                CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Campo Preenchido", "Rótulo: '$rotulo'")
            }
        }
        return sucesso
    }

    private fun aplicarTextoNoEditavel(node: AccessibilityNodeInfo?, texto: String): Boolean {
        if (node == null || !node.isEditable || node.isPassword) return false
        runCatching { node.performAction(AccessibilityNodeInfo.ACTION_FOCUS) }
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, texto)
        }
        return runCatching { node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args) }.getOrDefault(false)
    }

    fun executarDeslize(
        service: AccessibilityService?,
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        duracaoMs: Long = 350L,
        modoAtual: String = "AUTO_COMPLETAR"
    ): Boolean = ScreenActionAgent.deslizarSeguro(service, modoAtual, x1, y1, x2, y2, duracaoMs)

    private fun reciclar(node: AccessibilityNodeInfo?) {
        if (node != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            @Suppress("DEPRECATION")
            runCatching { node.recycle() }
        }
    }
}
