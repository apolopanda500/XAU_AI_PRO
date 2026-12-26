package com.seuprojeto.copilot.automation.engine

import android.content.Context
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import com.seuprojeto.copilot.ui.design.ChartRealScriptEngine
import com.seuprojeto.copilot.ui.design.ChartScriptAndDrawingEngine
import java.io.File

object GitHubCopilotInlineEngine {

    private val SUGESTOES_INLINE = linkedMapOf(
        "vamos operar" to "Vamos analisar o ativo em foco no gráfico",
        "crie um" to "Crie um script Python para analisar tendência e volume",
        "olhe o" to "Olhe o tempo e clima da região agora",
        "concluir" to "Concluir tarefas e coletas na tela atual",
        "@workspace" to "@workspace revise os arquivos e sugira melhorias",
        "@market" to "@market trace suporte, resistência e simulação no gráfico",
        "@screen" to "@screen leia o que está aberto na tela e me ajude",
        "@terminal" to "@terminal corrija o último erro",
        "/explain" to "/explain ",
        "/fix" to "/fix ",
        "/tests" to "/tests "
    )

    fun sugerirComplementoInline(textoDigitado: String): String? {
        val limpo = textoDigitado.lowercase().trimStart()
        if (limpo.length < 4) return null
        val match = SUGESTOES_INLINE.entries.firstOrNull { (chave, completo) ->
            (chave.startsWith(limpo) || completo.lowercase().startsWith(limpo)) &&
                completo.length > textoDigitado.length
        }
        return match?.value
    }

    fun expandirContextoMencoes(context: Context, entradaUsuario: String, ultimoLogTerminal: String = ""): String {
        var promptEnriquecido = entradaUsuario
        val workspaceDir = File(context.filesDir, "copilot_workspace")

        if (entradaUsuario.contains("@workspace", ignoreCase = true)) {
            val arquivos = if (workspaceDir.exists()) {
                workspaceDir.walkTopDown()
                    .filter { it.isFile && !it.name.startsWith(".") && !it.path.contains(".lixeira") }
                    .map { f ->
                        val rel = runCatching { f.relativeTo(workspaceDir).path.replace('\\', '/') }.getOrDefault(f.name)
                        "$rel (${f.length()}b)"
                    }
                    .take(25)
                    .joinToString(", ")
                    .ifEmpty { "vazio" }
            } else "vazio"
            promptEnriquecido += "\n[Contexto @workspace]: [$arquivos]."
        }

        if (entradaUsuario.contains("@market", ignoreCase = true)) {
            val setups = ChartScriptAndDrawingEngine.simulacoesOrdens.size
            val linhasLegado = ChartScriptAndDrawingEngine.linhasTendencia.size
            val scriptsReais = runCatching { ChartRealScriptEngine.listarScriptsAtivos(context).map { it.titulo } }.getOrDefault(emptyList())
            val scriptsLegado = ChartScriptAndDrawingEngine.scriptsAplicados.map { it.nome }
            val todosScripts = (scriptsReais + scriptsLegado).distinct()
            promptEnriquecido += "\n[Contexto @market]: estudos=$linhasLegado, setups=$setups, scripts=$todosScripts."
        }

        if (entradaUsuario.contains("@screen", ignoreCase = true)) {
            val textoTela = SafeReadingGuard.ultimoTextoValidoTela.take(450).ifBlank { "nenhuma tela externa lida ainda" }
            promptEnriquecido += "\n[Contexto @screen]: '$textoTela'."
        }

        if (entradaUsuario.contains("@terminal", ignoreCase = true)) {
            val logEfetivo = ultimoLogTerminal.ifBlank {
                runCatching {
                    val aba = PersistentTerminalDaemon.abaAtivaVinculada()
                    PersistentTerminalDaemon.obterLogAba(context, aba).lines().takeLast(12).joinToString("\n")
                }.getOrDefault("")
            }
            if (logEfetivo.isNotBlank()) {
                promptEnriquecido += "\n[Contexto @terminal]: '${logEfetivo.take(450)}'."
            }
        }

        return promptEnriquecido
    }

    fun traduzirSlashCommandCopilot(cmd: String): String? {
        val limpo = cmd.trim()
        val low = limpo.lowercase()

        fun extrairAlvo(prefixo: String): String = limpo.substring(prefixo.length).trim()

        return when {
            low == "/explain" || low.startsWith("/explain ") -> {
                val alvo = extrairAlvo("/explain")
                if (alvo.isEmpty()) {
                    "Liste os arquivos do workspace e explique de forma clara o que o arquivo mais recente faz."
                } else {
                    "Leia o arquivo '$alvo' no workspace e explique de forma clara o que faz."
                }
            }
            low == "/fix" || low.startsWith("/fix ") -> {
                val alvo = extrairAlvo("/fix")
                if (alvo.isEmpty()) {
                    "Audite o arquivo mais recente no workspace, identifique bugs ou falhas e salve a versão corrigida."
                } else {
                    "Analise o arquivo '$alvo' no workspace, corrija bugs/falhas e salve a versão corrigida."
                }
            }
            low == "/tests" || low.startsWith("/tests ") -> {
                val alvo = extrairAlvo("/tests")
                if (alvo.isEmpty()) {
                    "Leia o arquivo de código mais recente no workspace e crie testes unitários completos para validar suas funções."
                } else {
                    "Leia o arquivo '$alvo' no workspace e crie testes unitários completos para validar as funções."
                }
            }
            else -> null
        }
    }
}
