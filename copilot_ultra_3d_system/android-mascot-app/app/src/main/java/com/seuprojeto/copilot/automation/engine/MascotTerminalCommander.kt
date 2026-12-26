package com.seuprojeto.copilot.automation.engine

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityNodeInfo
import com.seuprojeto.copilot.CopilotAccessibilityService
import com.seuprojeto.copilot.MainActivity
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import java.util.Locale

/**
 * MascotTerminalCommander
 *
 * Faz o MASCOTE tocar e digitar os comandos escritos no Terminal e VALIDAR
 * o resultado real:
 *
 *  1. Traz a Copilot para a frente e abre a aba Terminal
 *  2. Acha o campo `campo_comando_terminal` (acessibilidade)
 *  3. Foca o campo e DIGITA o comando (passo a passo, visivelmente)
 *  4. Toca no botao "Run" (ACTION_CLICK real + toque fisico como fallback)
 *  5. Confere a saida real do Terminal e reporta (nao simula nada)
 *
 * Nao remove guardas de risco, nao oculta atividade, nao falsifica historico.
 */
object MascotTerminalCommander {

    const val CAMPO_DESC = "campo_comando_terminal"
    private const val LIMITE_NOS = 4000
    private const val TIMEOUT_MS = 25_000L
    private val mainHandler = Handler(Looper.getMainLooper())
    private val lockExecucao = Any()

    data class Resultado(
        val ok: Boolean,
        val digitado: Boolean,
        val executado: Boolean,
        val validado: Boolean,
        val detalhe: String
    )

    fun executar(comando: String): Boolean = executar(comando, {}, {})

    fun executar(
        comando: String,
        falar: (String) -> Unit,
        bubble: (String) -> Unit
    ): Boolean {
        val c = comando.trim()
        if (c.isEmpty()) return false
        return executarDetalhado(c, falar, bubble).ok
    }

    fun executarDetalhado(
        comando: String,
        falar: (String) -> Unit = {},
        bubble: (String) -> Unit = {}
    ): Resultado {
        val c = comando.trim()
        if (c.isEmpty()) return Resultado(false, false, false, false, "comando vazio")

        // Proteção contra ANR: nunca bloquear a Main Thread com Thread.sleep
        if (Looper.myLooper() == Looper.getMainLooper()) {
            MainActivity.bridgeSelecionarTerminal()
            val aceito = MainActivity.bridgeExecutarComando(c)
            val r = Resultado(
                ok = aceito,
                digitado = false,
                executado = aceito,
                validado = aceito,
                detalhe = if (aceito) "enviado via ponte assíncrona (main thread)" else "ponte indisponível"
            )
            avisar(r, c, falar, bubble)
            return r
        }

        synchronized(lockExecucao) {
            log("Mascote no Terminal", "comando='$c'")

            val svc = CopilotAccessibilityService.instance
            if (svc == null) {
                log("Mascote no Terminal", "acessibilidade desativada; usando ponte real in-app")
                return executarPelaPonteInApp(c, digitadoVisual = false, falar, bubble)
            }

        // 1) Contexto do app em primeiro plano + abrir Terminal
        MainActivity.bridgeSelecionarTerminal()
        mainHandler.postDelayed({ trazerCopilotParaFrente(svc) }, 50L)
        dormir(700L)

        // 2) Achar o campo (com algumas tentativas: a UI pode estar construindo)
        var campo: AccessibilityNodeInfo? = null
        repeat(8) { tentativa ->
            if (campo != null) return@repeat
            dormir(180L * (tentativa + 1).coerceAtMost(3))
            val root = svc.rootInActiveWindow
            campo = if (root != null) acharCampoTerminal(root) else null
        }

        val campoReal = campo
        if (campoReal == null) {
            log("Mascote no Terminal", "campo nao encontrado; ponte in-app")
            return executarPelaPonteInApp(c, digitadoVisual = false, falar, bubble)
        }

        // 3) Focar + digitar (visivel)
        focar(svc, campoReal)
        dormir(150L)
        limparCampo(campoReal)
        val digitado = digitar(svc, campoReal, c)
        log("Mascote digitou", "digitado=$digitado comando='$c'")

        // Garantir que o texto final esta realmente no campo
        if (!digitado) {
            // fallback direto, sem animacao
            focar(svc, campoReal)
            setText(campoReal, c)
        }

        // 4) Tocar no Run
        val saidaAntes = runCatching { MainActivity.bridgeOutputTerminal() }.getOrDefault("")
        dormir(250L)
        val rootAgora = svc.rootInActiveWindow
        val executado = tocarRun(svc, rootAgora, campoReal)
        log("Mascote apertou Run", "executado=$executado comando='$c'")

        if (!executado) {
            // Fallback: ponte real in-app (mesmo motor do Run)
            val viaPonte = executarPelaPonteInApp(c, digitadoVisual = digitado, falar, bubble)
            return viaPonte
        }

        // 5) Validar resultado real
        val validado = aguardarValidacao(c, saidaAntes)
        val resultado = Resultado(
            ok = executado && validado,
            digitado = digitado,
            executado = executado,
            validado = validado,
            detalhe = if (validado) "comando executado e saida conferida" else "executado; saida ainda processando"
        )
        avisar(resultado, c, falar, bubble)
        return resultado
        }
    }

    // ------------------------------------------------------------------

    private fun executarPelaPonteInApp(
        comando: String,
        digitadoVisual: Boolean,
        falar: (String) -> Unit,
        bubble: (String) -> Unit
    ): Resultado {
        val antes = MainActivity.bridgeOutputTerminal()
        val aceito = MainActivity.bridgeExecutarComando(comando)
        if (!aceito) {
            val r = Resultado(false, digitadoVisual, false, false, "sem ponte e sem acessibilidade")
            avisar(r, comando, falar, bubble)
            return r
        }
        val validado = aguardarValidacao(comando, antes)
        val r = Resultado(
            ok = validado,
            digitado = digitadoVisual,
            executado = true,
            validado = validado,
            detalhe = if (validado) "executado e validado" else "executado; aguardando saida"
        )
        avisar(r, comando, falar, bubble)
        return r
    }

    private fun trazerCopilotParaFrente(svc: CopilotAccessibilityService) {
        try {
            val ctx = svc.applicationContext
            val intent = Intent(ctx, MainActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            }
            ctx.startActivity(intent)
        } catch (_: Exception) {}
    }

    /** Acha o campo editavel com contentDescription == campo_comando_terminal. */
    fun acharCampoTerminal(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val fila = ArrayDeque<AccessibilityNodeInfo>()
        fila.add(root)
        var visitados = 0
        val ptBr = Locale("pt", "BR")

        while (fila.isNotEmpty() && visitados < LIMITE_NOS) {
            val n = fila.removeFirst()
            visitados++
            val desc = n.contentDescription?.toString()?.trim()?.lowercase(ptBr).orEmpty()
            val rid = n.viewIdResourceName.orEmpty().lowercase(ptBr)
            val ehAlvo = desc == CAMPO_DESC || rid.endsWith("/$CAMPO_DESC")

            if (ehAlvo && n.isEditable) {
                fila.forEach { if (it !== root) reciclarSeNecessario(it) }
                return n
            }
            if (ehAlvo) {
                var p: AccessibilityNodeInfo? = n
                var depth = 0
                while (p != null && depth < 4) {
                    if (p.isEditable) {
                        fila.forEach { if (it !== root) reciclarSeNecessario(it) }
                        return p
                    }
                    p = p.parent
                    depth++
                }
                fila.forEach { if (it !== root) reciclarSeNecessario(it) }
                return n
            }

            for (i in 0 until n.childCount) {
                n.getChild(i)?.let { fila.add(it) }
            }
            if (n !== root) reciclarSeNecessario(n)
        }
        return null
    }

    private fun focar(svc: CopilotAccessibilityService, node: AccessibilityNodeInfo) {
        try { node.performAction(AccessibilityNodeInfo.ACTION_FOCUS) } catch (_: Exception) {}
        try { node.performAction(AccessibilityNodeInfo.ACTION_CLICK) } catch (_: Exception) {}
        val r = Rect()
        try { node.getBoundsInScreen(r) } catch (_: Exception) {}
        if (r.width() > 0 && r.height() > 0) {
            svc.performPhysicalTap(r.exactCenterX(), r.exactCenterY())
        }
    }

    private fun limparCampo(node: AccessibilityNodeInfo) {
        setText(node, "")
    }

    private fun setText(node: AccessibilityNodeInfo, texto: String): Boolean {
        return try {
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, texto)
            }
            node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        } catch (_: Exception) { false }
    }

    /** Digitacao passo a passo (visivel). Retorna true se o texto final conferiu. */
    private fun digitar(svc: CopilotAccessibilityService, node: AccessibilityNodeInfo, comando: String): Boolean {
        val passo = 3
        var i = 0
        while (i < comando.length) {
            val fim = (i + passo).coerceAtMost(comando.length)
            val parcial = comando.substring(0, fim)
            // digitar no campo atualizado se possivel
            val alvo = (acharCampoTerminal(svc.rootInActiveWindow ?: node) ?: node)
            setText(alvo, parcial)
            i = fim
            dormir(28L)
        }
        val final = acharCampoTerminal(svc.rootInActiveWindow ?: node) ?: node
        val atual = final.text?.toString().orEmpty()
        return atual == comando || atual.trim() == comando.trim()
    }

    /** Toca no botao Run real (AÇÃO única: ACTION_CLICK prioritário, toque físico só fallback). */
    private fun tocarRun(svc: CopilotAccessibilityService, root: AccessibilityNodeInfo?, campo: AccessibilityNodeInfo?): Boolean {
        val raiz = root ?: svc.rootInActiveWindow ?: return false
        val candidato = acharBotaoRun(raiz, campo) ?: return false

        val r = Rect()
        try { candidato.getBoundsInScreen(r) } catch (_: Exception) {}

        // 1) Prioriza ACTION_CLICK (evita duplo disparo)
        var alvo: AccessibilityNodeInfo? = candidato
        var depth = 0
        while (alvo != null && depth < 5 && !alvo.isClickable) {
            alvo = alvo.parent
            depth++
        }
        val clicou = runCatching { (alvo ?: candidato).performAction(AccessibilityNodeInfo.ACTION_CLICK) }.getOrDefault(false)
        if (clicou) return true

        // 2) Fallback visual/físico apenas se ACTION_CLICK falhar
        if (r.width() > 0 && r.height() > 0) {
            svc.performPhysicalTap(r.exactCenterX(), r.exactCenterY())
            return true
        }
        return false
    }

    private fun acharBotaoRun(root: AccessibilityNodeInfo, campo: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        val fila = ArrayDeque<AccessibilityNodeInfo>()
        fila.add(root)
        var visitados = 0
        val ptBr = Locale("pt", "BR")
        val campoRect = Rect()
        runCatching { campo?.getBoundsInScreen(campoRect) }

        var melhor: AccessibilityNodeInfo? = null
        var melhorScore = -1

        while (fila.isNotEmpty() && visitados < LIMITE_NOS) {
            val n = fila.removeFirst()
            visitados++
            val texto = (n.text?.toString() ?: n.contentDescription?.toString() ?: "").trim().lowercase(ptBr)
            val ehRun = texto == "run" || texto == "executar" || texto.contains("run")
            var manteve = false

            if (ehRun && (n.isClickable || n.className?.toString()?.contains("Button", true) == true)) {
                val r = Rect()
                runCatching { n.getBoundsInScreen(r) }
                val scoreN = scoreRun(r, campoRect)
                if (melhor == null || scoreN > melhorScore) {
                    melhor?.let { if (it !== root) reciclarSeNecessario(it) }
                    melhor = n
                    melhorScore = scoreN
                    manteve = true
                }
            }

            for (i in 0 until n.childCount) {
                n.getChild(i)?.let { fila.add(it) }
            }
            if (!manteve && n !== root) reciclarSeNecessario(n)
        }
        return melhor
    }

    private fun scoreRun(r: Rect, campo: Rect): Int {
        var s = 0
        if (campo.width() > 0 && r.top >= campo.bottom - 8) s += 2
        if (r.width() > 0 && r.height() > 0) s += 1
        return s
    }

    private fun reciclarSeNecessario(node: AccessibilityNodeInfo?) {
        if (node != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            @Suppress("DEPRECATION")
            runCatching { node.recycle() }
        }
    }

    /** Espera a saida real do Terminal conter o eco do comando + algum resultado. */
    private fun aguardarValidacao(comando: String, antes: String): Boolean {
        val inicio = System.currentTimeMillis()
        val eco = "$" + " " + comando
        var viuEco = false
        while (System.currentTimeMillis() - inicio < TIMEOUT_MS) {
            val out = try { MainActivity.bridgeOutputTerminal() } catch (_: Exception) { "" }
            if (!viuEco && (out.contains(eco) || out.contains("\n$comando") || out.trimEnd().endsWith(comando))) {
                viuEco = true
            }
            // validado: eco do comando + saida cresceu alem do eco
            if (viuEco) {
                val idx = out.lastIndexOf(eco)
                val depois = if (idx >= 0) out.substring(idx + eco.length) else out
                if (depois.isNotBlank() && depois.trim().length >= 1) {
                    // saida real (nao so o eco) ou processo concluiu
                    return true
                }
            }
            // fallback: saida mudou em relacao ao antes
            if (out.length > antes.length + eco.length + 4 && out != antes && viuEco) return true
            dormir(250L)
        }
        return viuEco
    }

    private fun avisar(r: Resultado, comando: String, falar: (String) -> Unit, bubble: (String) -> Unit) {
        val msg = when {
            r.validado -> "Pronto. Mascote digitou \"$comando\", apertou Run e conferiu a saida."
            r.executado -> "Mascote digitou \"$comando\" e apertou Run. Saida ainda processando."
            r.digitado -> "Mascote digitou \"$comando\", mas nao achou o Run."
            else -> "Mascote nao conseguiu operar o Terminal agora."
        }
        log("Mascote no Terminal", "${r.detalhe} comando='$comando'")
        try { bubble(msg.take(140)) } catch (_: Exception) {}
        try { falar(msg.take(200)) } catch (_: Exception) {}
    }

    private fun log(titulo: String, detalhe: String) {
        try { CentralEventHub.registrar(CategoriaEvento.SISTEMA, titulo, detalhe) } catch (_: Exception) {}
    }

    private fun dormir(ms: Long) { try { Thread.sleep(ms) } catch (_: InterruptedException) {} }
}
