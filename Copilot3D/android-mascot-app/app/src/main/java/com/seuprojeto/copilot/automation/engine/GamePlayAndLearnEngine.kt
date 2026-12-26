package com.seuprojeto.copilot.automation.engine

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import com.seuprojeto.copilot.domain.rpg.MasterProgressionSystem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Motor de Visão & Execução Gamer.
 *
 * Lê os controles reais da tela pela ÁRVORE DE ACESSIBILIDADE (equivale à visão
 * óptica sem depender de bibliotecas externas), consulta a IA para decidir a
 * jogada e memoriza o que funcionou em cada jogo (memória vetorial simplificada
 * em SharedPreferences). Respeita a trava de segurança do ScreenActionAgent:
 * no modo LIVRE apenas observa e dá dicas — nunca toca na tela.
 */
class GamePlayAndLearnEngine(
    private val context: Context,
    private val consultarIaEstrategica: suspend (prompt: String, contexto: String) -> String,
    private val onFeedbackMascote: (mensagem: String, falar: Boolean) -> Unit,
    /** Analisador de imagem opcional (ML Kit / Hub). Vazio = usa só acessibilidade. */
    private val analisarImagem: (suspend (Bitmap) -> String)? = null
) {

    private val prefs = context.getSharedPreferences("copilot_gamer_brain_v11", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var jobJogoAtivo: Job? = null

    private val acoesPrioritarias = listOf(
        "claim", "collect", "coletar", "resgatar", "reward", "recompensa",
        "battle", "fight", "batalhar", "attack", "atacar", "start", "play", "jogar",
        "mine", "minerar", "harvest", "colher", "plant", "plantar", "craft", "upgrade",
        "daily", "diario", "quest", "missao", "spin", "open", "abrir", "next", "continuar"
    )

    fun iniciarSessaoGamerAutonoma(
        service: AccessibilityService?,
        obterModoAtual: () -> String,
        capturarTelaAtual: () -> Bitmap? = { null }
    ) {
        if (jobJogoAtivo?.isActive == true) return
        jobJogoAtivo = scope.launch {
            while (isActive) {
                val modo = obterModoAtual()
                if (modo.equals("JOGAR_P2E", true) || modo.equals("AUTO_COMPLETAR", true)) {
                    runCatching {
                        executarTurnoDeJogoReal(service, modo, capturarTelaAtual())
                    }
                }
                delay(7_000L)
            }
        }
    }

    private suspend fun executarTurnoDeJogoReal(
        service: AccessibilityService?,
        modo: String,
        bitmapTela: Bitmap?
    ) {
        val rootNode = service?.rootInActiveWindow ?: return
        val pacoteJogo = rootNode.packageName?.toString() ?: "navegador_web_game"
        if (context != null && pacoteJogo == context.packageName) return

        val botoes = mutableListOf<Pair<String, Rect>>()
        mapearBotoesNaTela(rootNode, botoes, 0)

        val textoVisual = buildString {
            append(botoes.joinToString(" | ") { it.first })
            if (bitmapTela != null && analisarImagem != null) {
                val extra = withContext(Dispatchers.IO) { runCatching { analisarImagem?.invoke(bitmapTela) ?: "" }.getOrDefault("") }
                if (extra.isNotBlank()) append(" | ").append(extra.take(300))
            }
        }
        if (textoVisual.isBlank()) return

        val conhecimentoPrevio = prefs.getString("estrategia_$pacoteJogo", "Ainda estudando as regras deste jogo.")
            ?: "Ainda estudando as regras deste jogo."

        val alvoDireto = botoes.firstOrNull { (label, _) ->
            val low = label.lowercase()
            acoesPrioritarias.any { chave -> low.contains(chave) }
        }

        if (alvoDireto != null) {
            val (nomeBotao, bounds) = alvoDireto
            val cx = bounds.centerX().toFloat()
            val cy = bounds.centerY().toFloat()
            if (ScreenActionAgent.tocarCoordenadaSegura(service, modo, cx, cy)) {
                registrarAprendizado(
                    pacoteJogo,
                    "Botão '$nomeBotao' em (${cx.toInt()}, ${cy.toInt()}) gera progresso/recompensa."
                )
                runCatching {
                    MasterProgressionSystem.processarEventoReal(
                        context, MasterProgressionSystem.EventoReal.MISSAO_CONCLUIDA
                    )
                }
                CentralEventHub.registrar(
                    CategoriaEvento.IA_VOZ,
                    "Jogada Executada ($pacoteJogo)",
                    "Ação '$nomeBotao' realizada com sucesso."
                )
                onFeedbackMascote("🎮 Joguei: '$nomeBotao' (+50 XP)", false)
                return
            }
        }

        // Sem botão óbvio: estuda a tela e aprende a melhor estratégia
        val prompt = """
            Você está jogando e estudando o jogo: $pacoteJogo.
            O que você já aprendeu: $conhecimentoPrevio
            Elementos visíveis agora: ${textoVisual.take(350)}
            Botões detectados: ${botoes.take(10).map { it.first }}
            Qual é a melhor ação para ganhar recompensas e completar objetivos? Responda em 1 frase curta, em português, sem emojis.
        """.trimIndent()

        val decisao = withContext(Dispatchers.IO) {
            runCatching { consultarIaEstrategica(prompt, "Modo=$modo") }.getOrDefault("")
        }.trim()

        if (decisao.isNotBlank()) {
            registrarAprendizado(pacoteJogo, decisao)
            CentralEventHub.registrar(CategoriaEvento.IA_VOZ, "Estudo de Jogo ($pacoteJogo)", decisao)
            onFeedbackMascote("🧠 Estratégia: $decisao", false)
        }
    }

    private fun mapearBotoesNaTela(
        node: AccessibilityNodeInfo?,
        lista: MutableList<Pair<String, Rect>>,
        profundidade: Int
    ) {
        if (node == null || profundidade > 15 || lista.size >= 25) return
        val texto = (node.text?.toString() ?: node.contentDescription?.toString() ?: "").trim()
        if (texto.isNotEmpty() && (node.isClickable || node.parent?.isClickable == true)) {
            val rect = Rect()
            node.getBoundsInScreen(rect)
            if (rect.width() > 20 && rect.height() > 20) lista.add(texto to rect)
        }
        for (i in 0 until node.childCount) {
            val filho = try { node.getChild(i) } catch (_: Exception) { null }
            mapearBotoesNaTela(filho, lista, profundidade + 1)
        }
    }

    private fun registrarAprendizado(pacoteJogo: String, licao: String) {
        val valor = licao.take(180)
        val historico = JSONObject(prefs.getString("memoria_jogos_json", "{}"))
        historico.put(pacoteJogo, valor)
        prefs.edit()
            .putString("estrategia_$pacoteJogo", valor)
            .putString("memoria_jogos_json", historico.toString())
            .apply()
    }

    fun encerrar() {
        jobJogoAtivo?.cancel()
        jobJogoAtivo = null
    }
}
