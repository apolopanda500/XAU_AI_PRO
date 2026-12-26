package com.seuprojeto.copilot.ui.design

import android.app.AlertDialog
import android.content.Context
import android.os.SystemClock
import com.seuprojeto.copilot.automation.engine.CopilotCanvasAndDeployEngine
import com.seuprojeto.copilot.automation.engine.OmniFileUniverseEngine
import com.seuprojeto.copilot.automation.engine.RealtimeNotificationCommandCenter
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object TerminalSuperPowerAddon {

    private val historicoComandos = mutableListOf<String>()
    private var cursorHistorico = -1

    fun registrarNoHistorico(comando: String) {
        val limpo = comando.trim()
        if (limpo.isEmpty() || limpo.lowercase().startsWith("/key ")) return
        synchronized(historicoComandos) {
            if (historicoComandos.lastOrNull() != limpo) {
                historicoComandos.add(limpo)
                if (historicoComandos.size > 40) historicoComandos.removeAt(0)
            }
            cursorHistorico = historicoComandos.size
        }
    }

    fun obterComandoAnterior(): String? = synchronized(historicoComandos) {
        if (historicoComandos.isEmpty()) null else {
            cursorHistorico = (cursorHistorico - 1).coerceAtLeast(0)
            historicoComandos[cursorHistorico]
        }
    }

    fun obterComandoProximo(): String = synchronized(historicoComandos) {
        if (historicoComandos.isEmpty()) "" else {
            cursorHistorico = (cursorHistorico + 1).coerceAtMost(historicoComandos.size)
            if (cursorHistorico < historicoComandos.size) historicoComandos[cursorHistorico] else ""
        }
    }

    suspend fun executarPipelineComCronometro(
        context: Context,
        linhaComandos: String,
        executorUnico: suspend (String) -> String
    ): String {
        val etapas = linhaComandos.split("&&").map { it.trim() }.filter { it.isNotEmpty() }
        if (etapas.size <= 1) {
            val t0 = SystemClock.elapsedRealtime()
            val res = executorUnico(linhaComandos)
            val segs = "%.2f".format((SystemClock.elapsedRealtime() - t0) / 1000.0)
            return "$res\n✓ Concluído em ${segs}s"
        }
        val sb = StringBuilder("⚡ Pipeline em ${etapas.size} etapas:\n")
        val inicioTotal = SystemClock.elapsedRealtime()
        etapas.forEachIndexed { idx, cmd ->
            val tEtapa = SystemClock.elapsedRealtime()
            runCatching {
                RealtimeNotificationCommandCenter.atualizarProgressoEmTempoReal(
                    context, "Pipeline Terminal (${idx + 1}/${etapas.size})", "Executando: $cmd", ((idx * 100) / etapas.size)
                )
            }
            val saida = executorUnico(cmd)
            val segEtapa = "%.2f".format((SystemClock.elapsedRealtime() - tEtapa) / 1000.0)
            sb.appendLine("\n▸ [${idx + 1}/${etapas.size}] $ $cmd (${segEtapa}s)")
            sb.appendLine(saida)
        }
        runCatching { RealtimeNotificationCommandCenter.atualizarProgressoEmTempoReal(context, "Pipeline Concluído", "Todas as etapas finalizadas", 100) }
        val totalSeg = "%.2f".format((SystemClock.elapsedRealtime() - inicioTotal) / 1000.0)
        sb.append("\n✅ Pipeline concluído em ${totalSeg}s.")
        return sb.toString()
    }

    fun executarEmSegundoPlano(
        context: Context,
        scope: CoroutineScope,
        comando: String,
        executorUnico: suspend (String) -> String,
        onConcluirNoConsole: (String) -> Unit
    ): String {
        val cmdLimpo = comando.trim()
        if (cmdLimpo.isEmpty()) return "Uso: /bg <comando>"
        scope.launch(Dispatchers.IO) {
            runCatching { RealtimeNotificationCommandCenter.atualizarProgressoEmTempoReal(context, "Tarefa em Segundo Plano", "Processando: $cmdLimpo", 35) }
            val t0 = SystemClock.elapsedRealtime()
            val resultado = executorUnico(cmdLimpo)
            val segs = "%.2f".format((SystemClock.elapsedRealtime() - t0) / 1000.0)
            runCatching { RealtimeNotificationCommandCenter.atualizarProgressoEmTempoReal(context, "Tarefa Concluída (${segs}s)", cmdLimpo, 100) }
            runCatching { CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Tarefa /bg Concluída", "$cmdLimpo (${segs}s)") }
            withContext(Dispatchers.Main) { onConcluirNoConsole("\n🔔 [BG CONCLUÍDO · ${segs}s] $ $cmdLimpo\n$resultado") }
        }
        return "⏳ Tarefa iniciada em segundo plano. Acompanhe a barra de notificações."
    }

    fun abrirAcoesArquivoReal(
        context: Context,
        caminhoArquivo: String,
        onExibirPreviaNoConsole: (String) -> Unit
    ) {
        val arquivo = OmniFileUniverseEngine.localizarArquivoGlobal(context, caminhoArquivo) ?: return
        val opcoes = arrayOf("👁️ Ler no Terminal", "🎨 Abrir no Canvas", "📤 Compartilhar")
        AlertDialog.Builder(context)
            .setTitle("${arquivo.name} (${(arquivo.length() / 1024L).coerceAtLeast(1L)} KB)")
            .setItems(opcoes) { _, qual ->
                when (qual) {
                    0 -> {
                        val ext = arquivo.extension.lowercase()
                        val conteudo = if (ext in setOf("txt", "md", "kt", "py", "js", "json", "html", "css", "mq5", "sql", "xml", "csv")) {
                            arquivo.readText(Charsets.UTF_8).take(8000)
                        } else "Arquivo binário (${arquivo.extension.uppercase()} · ${arquivo.length() / 1024L} KB)\nCaminho: ${arquivo.absolutePath}"
                        onExibirPreviaNoConsole("📄 [PRÉVIA: ${arquivo.name}]\n$conteudo")
                    }
                    1 -> {
                        val extCanvas = arquivo.extension.lowercase()
                        val textual = extCanvas in setOf("txt", "md", "kt", "kts", "py", "js", "jsx", "ts", "tsx", "json", "html", "css", "mq5", "mqh", "sql", "xml", "csv", "java", "c", "h", "cpp")
                        if (textual) {
                            val texto = runCatching { arquivo.readText(Charsets.UTF_8) }.getOrDefault("")
                            CoroutineScope(Dispatchers.Main).launch {
                                runCatching {
                                    CopilotCanvasAndDeployEngine.criarEAbrirCanvas(
                                        context,
                                        arquivo.nameWithoutExtension.take(30).ifBlank { "canvas" },
                                        texto
                                    )
                                }
                            }
                        } else {
                            runCatching { CopilotCanvasAndDeployEngine.compartilharArquivoCriado(context, arquivo.absolutePath) }
                        }
                    }
                    2 -> CopilotCanvasAndDeployEngine.compartilharArquivoCriado(context, arquivo.absolutePath)
                }
            }
            .show()
    }
}
