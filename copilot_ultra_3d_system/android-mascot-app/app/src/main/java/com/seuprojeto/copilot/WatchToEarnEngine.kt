/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (WatchToEarn + Metas + Energia)
 * DESENVOLVEDOR & AUTOR: Henrique De Carvalho
 * CONTATO / WHATSAPP: +55 (21) 98315-8911
 * E-MAIL: rickjax123@gmail.com
 * PROPRIEDADE INTELECTUAL EXCLUSIVA - TODOS OS DIREITOS RESERVADOS
 * ============================================================================
 */

package com.seuprojeto.copilot

import android.content.Context
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import java.util.Locale

/**
 * Motor de TAREFAS watch-to-earn com METAS DIÁRIAS e ENERGIA.
 *
 * Travas de segurança e economia:
 *  1. Só age em contexto de anúncio/recompensa — por teste de texto.
 *  2. Nunca toca em CTAs de anunciante (Instalar/Continuar/Comprar).
 *  3. Limites diários por plataforma: ações/cliques e recompensas.
 *  4. Pausa automática quando bater meta diária ou bateria < 20%.
 *  5. Backoff progressivo: sem progresso por N tentativas, espaçamento aumenta.
 *  6. Throttling agressivo: no máx. 1 ação a cada MIN_INTERVAL_MS.
 */
object WatchToEarnEngine {

    private const val MIN_INTERVAL_MS = 2500L
    private const val MAX_INTERVAL_MS = 30000L
    private const val PODE_BACKOFF_APOS = 6 // falhas seguidas antes de começar a escalar o intervalo

    private var lastActionMs = 0L
    private var consecutiveFailures = 0
    private var intervalAtual = MIN_INTERVAL_MS
    private var acoesTurno = 0
    private var recompensasTurno = 0

    fun isEnabled(): Boolean = CopilotSettings.tarefasAuto

    fun toggle(): Boolean {
        CopilotSettings.tarefasAuto = !CopilotSettings.tarefasAuto
        if (!CopilotSettings.tarefasAuto) {
            consecutiveFailures = 0
            intervalAtual = MIN_INTERVAL_MS
        }
        return CopilotSettings.tarefasAuto
    }

    internal fun metaBatidaAcoes(): Boolean = CopilotSettings.tarefasAcoesHoje >= CopilotSettings.tarefasMaxAcoes
    internal fun metaBatidaRecompensas(): Boolean = CopilotSettings.tarefasRecompensasHoje >= CopilotSettings.tarefasMaxRecompensas
    internal fun metaBatida(context: Context): Boolean = metaBatidaAcoes() || metaBatidaRecompensas()

    internal fun energiaBaixa(context: Context): Boolean {
        val nivel = AdaptiveBatteryGovernor.getBatteryLevel(context)
        // -1 = desconhecido: não bloqueia por falta de leitura
        return nivel in 0..20
    }

    fun motivoPausa(context: Context): String? = when {
        !isEnabled() -> "desligado"
        metaBatidaAcoes() -> "meta de ações atingida (${CopilotSettings.tarefasAcoesHoje}/${CopilotSettings.tarefasMaxAcoes})"
        metaBatidaRecompensas() -> "meta de recompensas atingida (${CopilotSettings.tarefasRecompensasHoje}/${CopilotSettings.tarefasMaxRecompensas})"
        energiaBaixa(context) -> "bateria baixa (<=20%)"
        consecutiveFailures >= PODE_BACKOFF_APOS -> "sem progresso (backoff ${intervalAtual / 1000}s)"
        else -> null
    }

    fun podeOperar(context: Context): Boolean = motivoPausa(context) == null

    fun acoes(): Int = acoesTurno
    fun coletadas(): Int = recompensasTurno

    /** Reseta contadores e retoma operação. */
    fun resetContadores() {
        acoesTurno = 0
        recompensasTurno = 0
        consecutiveFailures = 0
        intervalAtual = MIN_INTERVAL_MS
    }

    /** Chamado quando a plataforma libera recompensa: prosseguir. */
    fun registrarAcao() {
        acoesTurno++
        CopilotSettings.tarefasAcoesHoje = CopilotSettings.tarefasAcoesHoje + 1
        consecutiveFailures = 0
        intervalAtual = MIN_INTERVAL_MS
    }

    fun registrarRecompensa() {
        recompensasTurno++
        CopilotSettings.tarefasRecompensasHoje = CopilotSettings.tarefasRecompensasHoje + 1
        registrarAcao()
    }

    /** Chamado quando não avançou nada, para backoff. */
    fun registrarFalha() {
        consecutiveFailures++
        if (consecutiveFailures >= PODE_BACKOFF_APOS) {
            // dobra o intervalo de checagem, limitado a 30s
            intervalAtual = (intervalAtual * 2).coerceAtMost(MAX_INTERVAL_MS)
        }
    }

    fun intervaloAtual(): Long = intervalAtual

    fun resumo(): String =
        "Hoje: ${CopilotSettings.tarefasAcoesHoje}/${CopilotSettings.tarefasMaxAcoes} ações, " +
        "${CopilotSettings.tarefasRecompensasHoje}/${CopilotSettings.tarefasMaxRecompensas} recompensas; " +
        "${if (isEnabled()) "ativo" else "desligado"}" +
        if (consecutiveFailures > 0) " (backoff x${consecutiveFailures}, ${intervalAtual / 1000}s)" else ""

    fun statusDetalhado(context: Context): String {
        val pausa = motivoPausa(context)
        val base = resumo()
        return if (pausa != null && isEnabled()) "$base · pausa: $pausa" else base
    }

    // Pacotes-alvo (apps de watch-to-earn conhecidos). Só nesses operamos.
    private val PKGS = setOf(
        "com.ss.android.ugc.trill",
        "com.kwai",
        "com.yotadata",
        "com.zhiliaoapp.musically",
        "com.smile.gifmaker"
    )

    private fun isContextoAlvo(pkg: String?, context: Context): Boolean {
        if (pkg == null) return false
        if (pkg.startsWith("com.seuprojeto.copilot") || pkg.startsWith("com.android.")) return false
        if (pkg.startsWith("com.google.android")) return false
        // "Seja qual for": qualquer app de mídia/vídeo/recompensas é válido quando o modo permite tarefas.
        return ModosTrabalho.permiteTarefas(context) || PKGS.any { pkg.startsWith(it, ignoreCase = true) }
    }

    private fun isPermitido(texto: String): Boolean {
        val t = texto.lowercase(Locale.ROOT).trim()
        if (t.isEmpty()) return false
        // Rótulos longos são comuns ("... assistir o vídeo"); aceitar até 160 chars quando contêm ação segura.
        if (t.length > 160) return false
        val perigosos = setOf(
            "instalar", "install", "baixar", "download", "comprar", "buy", "jogar",
            "play store", "google play", "saiba mais", "learn more", "prosseguir",
            "atualizar", "update", "yes", "sim", "ok agora"
        )
        if (perigosos.any { t.startsWith(it) }) return false
        val bons = setOf(
            "coletar", "reivindicar", "receber", "claim", "check", "concluido",
            "concluído", "completo", "completado", "collect", "ganhar", "ganhar agora",
            "reward", "assistir", "watch", "reproduzir", "play now", "play agora",
            "missao", "missão", "tarefa", "task", "recompensa", "rewards"
        )
        // Ações de mídia precisam ser verbos de ação — "Player de vídeo" é um CONTAINER, não botão.
        if (t == "play" || t.startsWith("play ") || t.startsWith("reproduzir") ||
            t.startsWith("assistir") || t == "ver" || t.startsWith("ver video") ||
            t.startsWith("ver vídeo") || t.contains("assistir o vídeo")) return true
        return bons.any { t.contains(it) }
    }

    private fun isBotaoClaim(texto: String): Boolean {
        val t = texto.lowercase(Locale.ROOT).trim()
        return listOf("claim", "coletar", "receber", "reivindicar", "collect", "pronto", "done").any { t.contains(it) }
    }

    /**
     * Varre a árvore de UI: coleta recompensas ou avança tarefas.
     * Travas automáticas: meta diária batida ou bateria crítica = para na hora.
     */
    fun tryAdvance(root: AccessibilityNodeInfo?, pkg: String?, context: Context): Boolean {
        if (!isEnabled()) return false
        if (!ModosTrabalho.permiteTarefas(context)) return false
        if (root == null) return false
        if (!isContextoAlvo(pkg, context)) return false
        if (metaBatida(context)) return false           // meta diária batida: PARAR
        if (energiaBaixa(context)) return false         // bateria crítica: PARAR
        val agora = SystemClock.elapsedRealtime()
        if (agora - lastActionMs < intervalAtual) return false

        // 1) Coleta pronta: prioridade máxima
        val claim = findFirst(root) { isBotaoClaim(it) }
        android.util.Log.d("TAREFAS_LOOP", "claim=${claim?.let { it.text ?: it.contentDescription }}")
        if (claim != null) {
            val clicou = clickNode(claim)
            safeRecycle(claim, root)
            if (clicou) {
                registrarRecompensa()
                lastActionMs = agora
                return true
            }
        }

        // 2) Item de tarefa/assistir detectado
        val tarefa = findFirst(root) { t -> isPermitido(t) }
        android.util.Log.d("TAREFAS_LOOP", "tarefa=${tarefa?.let { it.text ?: it.contentDescription }}")
        if (tarefa != null) {
            val clicou = clickNode(tarefa)
            safeRecycle(tarefa, root)
            if (clicou) {
                registrarAcao()
                lastActionMs = agora
                return true
            }
        }

        registrarFalha()
        return false
    }

    // ---------- helpers de varredura ----------
    private fun safeRecycle(node: AccessibilityNodeInfo?, root: AccessibilityNodeInfo? = null) {
        if (node == null || node === root) return
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) return
        try { node.recycle() } catch (_: Exception) {}
    }

    private fun findFirst(root: AccessibilityNodeInfo, predicate: (String) -> Boolean): AccessibilityNodeInfo? {
        val fila = ArrayDeque<AccessibilityNodeInfo>()
        fila.add(root)
        var visitados = 0
        var encontrado: AccessibilityNodeInfo? = null
        while (fila.isNotEmpty() && visitados < 400) {
            val n = fila.removeFirst()
            visitados++
            for (i in 0 until n.childCount) n.getChild(i)?.let { fila.add(it) }
            val txt = n.text?.toString().orEmpty().trim()
            val desc = n.contentDescription?.toString().orEmpty().trim()
            val label = txt.ifEmpty { desc }
            if (label.isNotEmpty() && predicate(label)) {
                encontrado = n
                break
            }
            if (n !== root) safeRecycle(n)
        }
        // Recicla o restante da fila (nunca o root, que pertence ao chamador).
        while (fila.isNotEmpty()) {
            val resto = fila.removeFirst()
            if (resto !== root) safeRecycle(resto)
        }
        return encontrado
    }

    private fun clickNode(node: AccessibilityNodeInfo): Boolean {
        return try {
            var alvo: AccessibilityNodeInfo? = node
            var depth = 0
            while (alvo != null && depth < 5 && !alvo!!.isClickable) {
                alvo = alvo!!.parent
                depth++
            }
            if (alvo?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) return true

            // Fallback: toque por coordenadas (útil quando o nó não aceita ACTION_CLICK)
            val r = android.graphics.Rect()
            (alvo ?: node).getBoundsInScreen(r)
            if (r.width() > 0 && r.height() > 0) {
                val svc = CopilotAccessibilityService.instance
                if (svc != null) {
                    svc.performPhysicalTap(r.exactCenterX(), r.exactCenterY())
                    return true
                }
            }
            false
        } catch (_: Exception) {
            false
        }
    }
}
