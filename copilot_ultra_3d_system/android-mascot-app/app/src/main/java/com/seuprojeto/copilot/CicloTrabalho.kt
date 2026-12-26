/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Ciclo de trabalho autônomo)
 * DESENVOLVEDOR & AUTOR: Henrique De Carvalho
 * CONTATO / WHATSAPP: +55 (21) 98315-8911
 * E-MAIL: rickjax123@gmail.com
 * PROPRIEDADE INTELECTUAL EXCLUSIVA - TODOS OS DIREITOS RESERVADOS
 * ============================================================================
 * Trabalha de verdade dentro de apps de vídeos/recompensas instalados:
 *  1) ESTUDA a árvore de acessibilidade e monta o mapa da plataforma;
 *  2) aprende as seções (missões, tarefas, ganhos, baús, check-in);
 *  3) executa o ciclo: assiste vídeo -> avança -> coleta -> fecha anúncio;
 *  4) registra cada ação em log (tag CopilotTask), memória viva e missões.
 * Travas: nunca toca em instalar/comprar/pagar/sacar/login/sair; respeita
 * a espera dos anúncios; para sozinho no fim do turno.
 * ============================================================================
 */

package com.seuprojeto.copilot

import android.content.Context
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import org.json.JSONObject

object CicloTrabalho {

    private const val PREFS = "copilot_ciclo"
    private const val TAG = "CopilotTask"
    private const val DURACAO_PADRAO_MIN = 0 // 0 = sem limite de tempo
    private const val INTERVALO_ACAO_MS = 3_200L
    private const val INTERVALO_SWIPE_MS = 28_000L
    private const val COOLDOWN_REABRIR_MS = 120_000L

    private val PACOTES_PROIBIDOS = listOf(
        "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger",
        "org.telegram.messenger.web", "com.instagram.android", "com.facebook.katana",
        "com.facebook.orca", "com.google.android.apps.messaging", "com.android.mms",
        "com.samsung.android.messaging", "com.twitter.android", "com.snapchat.android"
    )

    private fun p(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun reciclarRaiz(node: android.view.accessibility.AccessibilityNodeInfo?) {
        if (node == null || android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) return
        @Suppress("DEPRECATION")
        runCatching { node.recycle() }
    }

    /**
     * Build novo instalado = contadores zerados (mede só o turno atual).
     * Evita somar números de versões diferentes no mesmo histórico.
     */
    fun verificarVersao(ctx: Context) {
        val atual = try {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).lastUpdateTime
        } catch (_: Exception) {
            0L
        }
        if (atual == 0L) return
        val salvo = p(ctx).getLong("apk_update", 0L)
        if (salvo != atual) {
            p(ctx).edit()
                .putLong("apk_update", atual)
                .putBoolean("ativo", false)
                .putLong("fim", 0L)
                .putLong("cooldown_ate", 0L)
                .putInt("videos", 0).putInt("cliques", 0)
                .putInt("ads", 0).putInt("recompensas", 0).putInt("secoes", 0)
                .putString("historico", "")
                .apply()
        }
    }

    // ------------------------------------------------------------------
    // ESTADO
    // ------------------------------------------------------------------
    fun ativo(ctx: Context): Boolean {
        if (!p(ctx).getBoolean("ativo", false)) return false
        val fim = p(ctx).getLong("fim", 0L)
        if (fim > 0L && System.currentTimeMillis() >= fim) {
            // Ciclos renováveis: se as condições permitirem, renova o turno automaticamente.
            if (CopilotSettings.tarefasAuto && !CopilotCoreState.isSystemPaused && !energiaBaixa(ctx)) {
                iniciar(ctx, DURACAO_PADRAO_MIN)
                log(ctx, "TURNO RENOVADO · sem limite de tempo · ciclo contínuo")
                LivingMemory.registrar(ctx, "TURNO", "Turno renovado automaticamente (ciclo contínuo).")
                return true
            }
            parar(ctx, "turno concluído")
            return false
        }
        return true
    }

    fun iniciar(ctx: Context, minutos: Int = DURACAO_PADRAO_MIN): Boolean {
        HumanIdleWatcher.marcarAutonomia()
        val agora = System.currentTimeMillis()
        val fim = if (minutos <= 0) 0L else agora + minutos * 60_000L
        p(ctx).edit()
            .putBoolean("ativo", true)
            .putLong("inicio", agora)
            .putLong("fim", fim)
            .putInt("videos", 0)
            .putInt("cliques", 0)
            .putInt("ads", 0)
            .putInt("recompensas", 0)
            .putInt("secoes", 0)
            .putLong("ultima_acao", 0L)
            .putLong("ultimo_swipe", 0L)
            .putInt("sem_arvore", 0)
            .apply()
        val dur = if (minutos <= 0) "sem limite de tempo" else "${minutos}min"
        log(ctx, "TURNO INICIADO · $dur · alvo: ${TarefasAutomaticas.rotuloGenerico(ctx)}")
        LivingMemory.registrar(ctx, "TURNO", "Turno autônomo iniciado ($dur).")
        return true
    }

    fun parar(ctx: Context, motivo: String = "parado") {
        HumanIdleWatcher.marcarFimAutonomia()
        if (!p(ctx).getBoolean("ativo", false)) return
        val resumo = statusCurto(ctx)
        p(ctx).edit()
            .putBoolean("ativo", false)
            .putString("resumo", resumo)
            .putLong("cooldown_ate", System.currentTimeMillis() + 10 * 60_000L)
            .apply()
        log(ctx, "TURNO ENCERRADO · $motivo · $resumo")
        LivingMemory.registrar(ctx, "TURNO", "Turno encerrado ($motivo): $resumo")
        ScreenEventLog.registrar("TAREFA", "turno encerrado · $resumo")
    }

    fun registrarAd(ctx: Context) {
        if (!p(ctx).getBoolean("ativo", false)) return
        p(ctx).edit().putInt("ads", p(ctx).getInt("ads", 0) + 1).apply()
        log(ctx, "ANÚNCIO FECHADO · total ${p(ctx).getInt("ads", 0)}")
    }

    fun minutosRestantes(ctx: Context): Long {
        val fim = p(ctx).getLong("fim", 0L)
        if (fim <= 0L) return -1L
        return ((fim - System.currentTimeMillis()) / 60_000L).coerceAtLeast(0)
    }

    fun statusCurto(ctx: Context): String {
        val pref = p(ctx)
        return "vídeos ${pref.getInt("videos", 0)} · anúncios ${pref.getInt("ads", 0)} · " +
            "recompensas ${pref.getInt("recompensas", 0)} · cliques ${pref.getInt("cliques", 0)} · " +
            "seções ${pref.getInt("secoes", 0)} · missões 100% ${pref.getInt("missoes_100", 0)}"
    }

    private fun energiaBaixa(ctx: Context): Boolean {
        val nivel = AdaptiveBatteryGovernor.getBatteryLevel(ctx)
        return nivel in 0..20
    }

    /** Verdadeiro quando algum app está tocando áudio/vídeo em mídia (música, YouTube etc.). */
    private fun midiaTocando(ctx: Context): Boolean = try {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
        am.isMusicActive
    } catch (_: Exception) {
        false
    }

    private fun motivoPausa(ctx: Context): String? = when {
        !CopilotSettings.tarefasAuto -> "tarefas automáticas desligadas"
        CopilotCoreState.isSystemPaused -> "sistema pausado"
        energiaBaixa(ctx) -> "bateria baixa (<=20%)"
        else -> null
    }

    fun status(ctx: Context): String {
        val pref = p(ctx)
        if (!pref.getBoolean("ativo", false)) {
            val r = pref.getString("resumo", "").orEmpty()
            val pausa = motivoPausa(ctx)
            val base = if (r.isBlank()) "Turno parado — toque em ▶ Turno para começar" else "Turno parado · último: $r"
            return if (pausa != null) "$base · pausa: $pausa" else base
        }
        val pausa = motivoPausa(ctx)
        val rest = minutosRestantes(ctx)
        val tempo = if (rest < 0) "sem limite de tempo" else "${rest}min restantes"
        val base = "Trabalhando · $tempo · ${statusCurto(ctx)}"
        return if (pausa != null) "$base · aguardando: $pausa" else base
    }


    fun mapaAprendido(ctx: Context): String {
        val mapa = p(ctx).getString("mapa", "{}").orEmpty()
        return try {
            val json = JSONObject(mapa)
            val chaves = json.keys().asSequence().toList()
            if (chaves.isEmpty()) {
                "Nada estudado ainda."
            } else {
                chaves.take(12).joinToString(" . ") { k -> "$k (${json.optInt(k)})" }
            }
        } catch (_: Exception) {
            "Mapa em construcao."
        }
    }

    fun tick(svc: CopilotAccessibilityService) {
        val ctx = svc.applicationContext
        batida(ctx)
        if (CopilotCoreState.isSystemPaused) {
            logUmaVez(ctx, "pausado", "ciclo em espera · sistema pausado")
            p(ctx).edit().putString("motivo_pausa", "sistema pausado").apply()
            return
        }
        // Modo livre: nunca age sozinho; para qualquer turno em andamento.
        if (ModosTrabalho.ehLivre(ctx)) {
            if (ativo(ctx)) parar(ctx, "modo livre")
            logUmaVez(ctx, "modo_livre", "modo livre · mascote observa sem tocar")
            p(ctx).edit().putString("motivo_pausa", "modo livre (normal)").apply()
            return
        }
        if (!CopilotSettings.tarefasAuto) {
            logUmaVez(ctx, "desligado", "ciclo em espera · tarefas automáticas desligadas")
            p(ctx).edit().putString("motivo_pausa", "tarefas automáticas desligadas").apply()
            return
        }
        // Humano em app pessoal/mídia (YouTube, música, etc.): não interfere nem reabre apps.
        val raiz = svc.rootInActiveWindow
        val pkg = raiz?.packageName?.toString()
        reciclarRaiz(raiz)
        if (pkg != null && AdSweeper.ehAppPessoal(pkg)) {
            if (ativo(ctx)) parar(ctx, "app pessoal em uso")
            p(ctx).edit().putString("motivo_pausa", "app pessoal em uso").apply()
            return
        }
        if (midiaTocando(ctx)) {
            logUmaVez(ctx, "midia", "áudio/vídeo ativo · não interfere na reprodução")
            p(ctx).edit().putString("motivo_pausa", "mídia ativa").apply()
            return
        }
        if (energiaBaixa(ctx)) {
            logUmaVez(ctx, "energia", "ciclo em espera · bateria baixa (<=20%) para proteger autonomia")
            p(ctx).edit().putString("motivo_pausa", "bateria baixa (<=20%)").apply()
            return
        }
        p(ctx).edit().remove("motivo_pausa").apply()

        // Nunca age dentro de mensageiros/redes sociais
        if (pkg != null && PACOTES_PROIBIDOS.any { pkg.startsWith(it) }) {
            logUmaVez(ctx, "proibido", "app de mensagem na tela · não toco em nada")
            return
        }
        // Correção de segurança: sem automação de toques/gestos nesta build.
        if (!ativo(ctx)) return
    }

    private fun log(ctx: Context, texto: String) {
        Log.i(TAG, texto)
        ScreenEventLog.registrar("TAREFA", texto.take(80))
        val pref = p(ctx)
        val historico = pref.getString("historico", "").orEmpty().split('\n')
            .filter { it.isNotBlank() }.toMutableList()
        val hms = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale("pt", "BR"))
            .format(java.util.Date())
        historico.add("$hms $texto")
        while (historico.size > 60) historico.removeAt(0)
        pref.edit().putString("historico", historico.joinToString("\n")).apply()
    }

    private var ultimoLogChave = ""
    private var ultimoLogMs = 0L

    private fun logUmaVez(ctx: Context, chave: String, texto: String) {
        val agora = SystemClock.elapsedRealtime()
        if (chave == ultimoLogChave && agora - ultimoLogMs < 30_000L) return
        ultimoLogChave = chave
        ultimoLogMs = agora
        log(ctx, texto)
    }

    private var ultimaBatida = 0L

    /** Prova de vida a cada 60s: o ciclo está rodando e em que estado. */
    private fun batida(ctx: Context) {
        val agora = SystemClock.elapsedRealtime()
        if (agora - ultimaBatida < 60_000L) return
        ultimaBatida = agora
        val estado = if (ativo(ctx)) "ATIVO" else "ocioso"
        Log.i(TAG, "batida · $estado · alvo ${TarefasAutomaticas.appAlvo(ctx)}")
        if (ativo(ctx)) CicloVida.avancarDominio(ctx)
    }

    fun missoesResumo(ctx: Context): String {
        val pref = p(ctx)
        val mapa = try {
            JSONObject(pref.getString("missoes", "{}").orEmpty())
        } catch (_: Exception) {
            return "Sem missões lidas ainda."
        }
        if (mapa.length() == 0) return "Sem missões lidas ainda."
        val lista = mapa.keys().asSequence().mapNotNull { mapa.optJSONObject(it) }.toList()
            .sortedByDescending { it.optDouble("score", 0.0) }
        val foco = pref.getString("foco_missao", "").orEmpty()
        return lista.take(5).joinToString("\n") { o ->
            val f = o.optInt("feito"); val a = o.optInt("alvo")
            val pct = if (a > 0) (f * 100 / a) else 0
            val marca = if (foco.isNotBlank() && o.optString("titulo").startsWith(foco.take(12))) "★ " else "• "
            "$marca${o.optString("titulo").take(34)} · $pct% · ${"%.0f".format(o.optDouble("valor"))}"
        } + "\nConcluídas em 100%: ${pref.getInt("missoes_100", 0)}"
    }

    fun historico(ctx: Context, limite: Int = 12): String {
        val linhas = p(ctx).getString("historico", "").orEmpty().split('\n')
            .filter { it.isNotBlank() }
        return if (linhas.isEmpty()) "Sem ações registradas ainda."
        else linhas.takeLast(limite).joinToString("\n")
    }
}
