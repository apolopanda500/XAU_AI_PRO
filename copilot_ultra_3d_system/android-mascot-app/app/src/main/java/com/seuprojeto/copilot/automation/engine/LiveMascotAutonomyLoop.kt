package com.seuprojeto.copilot.automation.engine

import android.content.Context
import com.seuprojeto.copilot.CopilotSettings
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import com.seuprojeto.copilot.data.memory.HumanMirroringEngine
import com.seuprojeto.copilot.domain.rpg.MasterProgressionSystem
import com.seuprojeto.copilot.ui.design.MascotWeaponsAndMovesFX.ArmaMascote
import com.seuprojeto.copilot.ui.design.MascotWeaponsAndMovesFX.MovimentoDivertido
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.random.Random

/**
 * Autonomia Viva do Mascote (10/10).
 *
 * - Adapta gestos e falas curtas ao modo ativo (Mercado, Código, Foco, Livre)
 * - Filtra armas conforme o nível real alcançado no MasterProgressionSystem
 * - Nunca vaza instruções internas de prompt na fala do mascote
 */
class LiveMascotAutonomyLoop(
    context: Context,
    private val onExecutarMovimentoVisual: (MovimentoDivertido) -> Unit,
    private val onFalarEspontaneamente: (String) -> Unit,
    private val humanMirror: HumanMirroringEngine
) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var jobVida: Job? = null
    private var ultimoIndiceFrase = -1

    @Volatile
    var armaEquipadaAtual: ArmaMascote = ArmaMascote.LAMINA_PLASMA
        private set

    fun iniciarVidaPropria(obterModoAtual: () -> String) {
        if (jobVida?.isActive == true) return

        jobVida = scope.launch {
            while (isActive) {
                try {
                    executarPasso(obterModoAtual())
                } catch (_: Exception) {
                    CentralEventHub.registrar(
                        CategoriaEvento.SISTEMA,
                        "Auto-Revive ativado",
                        "Autonomia do mascote restaurada após falha."
                    )
                }
                delay(Random.nextLong(9_000L, 15_000L))
            }
        }
    }

    private fun executarPasso(modoAtual: String) {
        val movimentos = MovimentoDivertido.entries
        val escolhido = movimentos[Random.nextInt(movimentos.size)]
        onExecutarMovimentoVisual(escolhido)

        val nivelAtual = runCatching { MasterProgressionSystem.obterNivel(appContext) }.getOrDefault(1)
        val armasDisponiveis = ArmaMascote.entries.filter { nivelAtual >= it.nivelMinimo }
            .ifEmpty { listOf(ArmaMascote.LAMINA_PLASMA) }
        armaEquipadaAtual = armasDisponiveis[Random.nextInt(armasDisponiveis.size)]

        if (CopilotSettings.vozAtiva && Random.nextInt(5) == 0) {
            val frase = gerarFraseNatural(modoAtual)
            CentralEventHub.registrar(CategoriaEvento.IA_VOZ, "Pensamento Vivo", frase)
            onFalarEspontaneamente(frase)
        }
    }

    private fun gerarFraseNatural(modoAtual: String): String {
        val bancoPorModo = when (modoAtual.uppercase()) {
            "TRADERS", "MERCADO" -> listOf(
                "De olho no fluxo e nos níveis do gráfico.",
                "Gestão de risco em primeiro lugar, tudo sob controle.",
                "Acompanhando a volatilidade do ativo em foco."
            )
            "CODIGO", "DEV" -> listOf(
                "Workspace pronto para compilar e testar.",
                "Código limpo e arquitetura organizada.",
                "Pronto para o próximo commit."
            )
            "ESTUDO", "TAREFAS", "FOCO" -> listOf(
                "Foco total na meta atual, passo a passo.",
                "Ritmo constante traz resultado sólido."
            )
            else -> listOf(
                "Tudo pronto por aqui. Quando precisar, é só chamar.",
                "Sistemas estáveis e sincronizados.",
                "Observando o ambiente em tempo real."
            )
        }

        var idx = Random.nextInt(bancoPorModo.size)
        if (bancoPorModo.size > 1 && idx == ultimoIndiceFrase) {
            idx = (idx + 1) % bancoPorModo.size
        }
        ultimoIndiceFrase = idx

        // Injeta sutilmente uma palavra-chave do vocabulário aprendido sem expor o prompt interno
        val palavraChave = extrairPalavraFavoritaDoEspelhamento()
        val base = bancoPorModo[idx]
        return if (!palavraChave.isNullOrBlank() && Random.nextBoolean()) {
            "$base ($palavraChave)"
        } else {
            base
        }
    }

    private fun extrairPalavraFavoritaDoEspelhamento(): String? {
        val resumo = runCatching { humanMirror.gerarPromptDeEspelhamentoHumano() }.getOrDefault("")
        val trecho = resumo.substringAfter("[", "").substringBefore("]", "")
        return trecho.split(",")
            .map { it.trim() }
            .firstOrNull { it.length >= 4 }
    }

    fun parar() {
        jobVida?.cancel()
        jobVida = null
    }

    fun encerrar() {
        parar()
        scope.cancel()
    }
}
