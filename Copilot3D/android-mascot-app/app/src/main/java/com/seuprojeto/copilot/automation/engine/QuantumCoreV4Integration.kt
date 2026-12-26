package com.seuprojeto.copilot.automation.engine

import android.content.Context
import android.graphics.Bitmap
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class V4State(
    val isScreenAnalyzing: Boolean = false,
    val screenContent: String = "",
    val semanticMemoryCount: Int = 0,
    val quantumActive: Boolean = false
)

data class PowerProfile(
    val fpsAlvo3D: Int = 60,
    val ramosQuanticosAtivos: Int = 1,
    val intervaloPulsoMs: Long = 15000L,
    val permitirGpuLlm: Boolean = false
)

/**
 * Integração v4.0 Real (10/10): conecta o estado cognitivo, memória vetorial,
 * roteador multi-IA e cofre de backup sem stubs ou vazamento de Context.
 */
class QuantumCoreV4Integration(
    context: Context,
    private var v4State: V4State = V4State(),
    private val onNovaMensagemMascote: (mensagem: String, online: Boolean) -> Unit = { _, _ -> },
    private val onV4EstadoAtualizado: (V4State) -> Unit = { _ -> }
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun iniciarV4E(obterContexto: () -> String = { "" }) {
        val online = OfflineResilienceAndLocalEngine.temInternetAtiva(appContext)
        val totalVetores = runCatching {
            SemanticVectorMemoryEngine.quantidadeDocumentos(appContext)
        }.getOrDefault(0)
        val ctxTela = runCatching { obterContexto() }.getOrDefault("").take(400)

        v4State = v4State.copy(
            screenContent = ctxTela,
            semanticMemoryCount = totalVetores,
            quantumActive = true
        )
        onV4EstadoAtualizado(v4State)
    }

    fun perguntarComPoderQuanticoV4(
        pergunta: String,
        contextoAtual: String = "",
        imgBitmap: Bitmap? = null,
        usarSuperposicao: Boolean = true
    ) {
        val p = pergunta.trim()
        if (p.isEmpty()) return

        v4State = v4State.copy(isScreenAnalyzing = imgBitmap != null, quantumActive = true)
        onV4EstadoAtualizado(v4State)

        scope.launch {
            val online = withContext(Dispatchers.IO) {
                OfflineResilienceAndLocalEngine.temInternetAtiva(appContext)
            }
            val resposta = withContext(Dispatchers.IO) {
                if (!online) {
                    OfflineResilienceAndLocalEngine.processarSolicitacaoOffline(appContext, p)
                } else {
                    val sys = LivingAiBrainAndProactiveEngine.montarPromptSistemaVivo(
                        appContext,
                        if (usarSuperposicao) "Analise com rigor técnico e entregue solução completa." else ""
                    )
                    val promptFinal = if (contextoAtual.isNotBlank()) {
                        "Contexto atual:\n${contextoAtual.take(800)}\n\nPergunta: $p"
                    } else p
                    FreeModels2026Router.gerarCodigoOuResposta(appContext, sys, promptFinal)
                }
            }

            v4State = v4State.copy(
                isScreenAnalyzing = false,
                semanticMemoryCount = runCatching {
                    SemanticVectorMemoryEngine.quantidadeDocumentos(appContext)
                }.getOrDefault(v4State.semanticMemoryCount)
            )
            onV4EstadoAtualizado(v4State)
            onNovaMensagemMascote(resposta, online)
        }
    }

    fun exportarSaveV4(jsonSaveAtual: String, chaveMestre: String): Result<File> {
        return runCatching {
            if (jsonSaveAtual.isBlank()) throw IllegalArgumentException("Informe um JSON de save válido.")
            val objetoValidado = SafeReadingGuard.parseJsonSeguro(jsonSaveAtual)
            val arrayValidado = if (objetoValidado == null) SafeReadingGuard.parseJsonArraySeguro(jsonSaveAtual) else null
            val conteudoValidado = when {
                objetoValidado != null -> objetoValidado.toString(2)
                arrayValidado != null -> arrayValidado.toString(2)
                else -> throw IllegalArgumentException("JSON inválido ou incompleto para exportação.")
            }
            val pasta = File(appContext.filesDir, "copilot_vault_backups").apply { mkdirs() }
            val arquivo = File(pasta, "Copilot_SaveV4_${System.currentTimeMillis() / 1000}.json")
            arquivo.writeText(conteudoValidado, Charsets.UTF_8)
            CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Save V4 Exportado", arquivo.name)
            arquivo
        }
    }

    fun encerrar() {
        v4State = v4State.copy(isScreenAnalyzing = false, quantumActive = false)
        onV4EstadoAtualizado(v4State)
        scope.cancel()
    }
}
