package com.seuprojeto.copilot.automation.engine

import android.content.Context
import android.os.Environment
import com.seuprojeto.copilot.domain.rpg.RollerCoinStyleRackAndXpEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object AutonomousAgenticWorkspaceEngine {

    private const val PREFS_DEV = "copilot_mobile_dev_studio_v1"

    fun obterWorkspaceRaiz(context: Context): File =
        File(context.filesDir, "copilot_workspace").apply { mkdirs() }

    fun obterProjetoAtual(context: Context): File {
        val sp = context.getSharedPreferences(PREFS_DEV, Context.MODE_PRIVATE)
        val nome = sp.getString("projeto_ativo", "default_workspace")?.trim().orEmpty()
            .ifEmpty { "default_workspace" }
        return File(obterWorkspaceRaiz(context), nome).apply { mkdirs() }
    }

    /**
     * Executa o loop autônomo multi-agente (Arquiteto -> Construtor -> Revisor -> Empacotador):
     * Cria projetos completos com múltiplos arquivos reais a partir de uma única instrução.
     */
    suspend fun processarWorkspaceAutonomo(
        context: Context,
        entradaRaw: String,
        onProgressoAoVivo: (String) -> Unit,
        chamarIa: suspend (systemPrompt: String, userPrompt: String) -> String,
        sessaoIdx: Int = 0
    ): String? {
        val cmd = entradaRaw.trim()
        val low = cmd.lowercase()

        // 1. CONSTRUÇÃO AUTÔNOMA MULTI-ARQUIVO (/build <objetivo> ou /criar <objetivo>)
        if (low.startsWith("/build ") || low.startsWith("/criar ") || low.startsWith("/agent ")) {
            val objetivo = cmd.substringAfter(" ").trim()
            if (objetivo.isEmpty()) {
                return "Uso: /build <descreva o sistema, app, site ou automação completa que deseja criar>"
            }
            return executarPipelineMultiAgente(context, objetivo, onProgressoAoVivo, chamarIa, sessaoIdx)
        }

        // 2. ÁRVORE COMPLETA DO WORKSPACE (/tree ou tree)
        if (low == "/tree" || low == "tree" || low == "/arquivos") {
            return listarArvoreWorkspace(context)
        }

        // 3. TROCAR OU LISTAR PROJETOS (/cd <projeto> ou /projetos)
        if (low == "/projetos") {
            val raiz = obterWorkspaceRaiz(context)
            val dirs = raiz.listFiles()?.filter { it.isDirectory }?.map { it.name }.orEmpty()
            val ativo = obterProjetoAtual(context).name
            return if (dirs.isEmpty()) {
                "Nenhum projeto criado ainda. Use '/build <ideia>' ou '/projeto <nome> <stack>'."
            } else {
                "📁 Projetos no Workspace (Ativo: $ativo):\n" +
                    dirs.joinToString("\n") { if (it == ativo) "  ▶ $it (ativo)" else "  • $it" }
            }
        }
        if (low.startsWith("/cd ")) {
            val alvo = cmd.substringAfter(" ").trim().replace(Regex("[^a-zA-Z0-9_-]"), "_")
            if (alvo.isNotEmpty()) {
                context.getSharedPreferences(PREFS_DEV, Context.MODE_PRIVATE)
                    .edit().putString("projeto_ativo", alvo).apply()
                val dir = obterProjetoAtual(context)
                return "📂 Projeto ativo alterado para: ${dir.name} (${dir.listFiles()?.size ?: 0} itens)."
            }
        }

        // 4. EXPORTAR PROJETO REAL PARA DOWNLOADS (.ZIP) (/exportar)
        if (low == "/exportar" || low == "/zip") {
            return exportarProjetoParaDownloadsZip(context)
        }

        // 5. REFATORAÇÃO GLOBAL NO PROJETO (/refatorar <instrução>)
        if (low.startsWith("/refatorar ")) {
            val instrucao = cmd.substringAfter(" ").trim()
            if (instrucao.isEmpty()) return "Uso: /refatorar <melhoria para aplicar nos arquivos do projeto>"
            return refatorarProjetoAtual(context, instrucao, onProgressoAoVivo, chamarIa)
        }

        return null
    }

    private suspend fun executarPipelineMultiAgente(
        context: Context,
        objetivo: String,
        onProgressoAoVivo: (String) -> Unit,
        chamarIa: suspend (String, String) -> String,
        sessaoIdx: Int = 0
    ): String = withContext(Dispatchers.IO) {
        onProgressoAoVivo("🧠 [Agente Arquiteto] Planejando estrutura de arquivos para: \"$objetivo\"...")
        com.seuprojeto.copilot.ui.design.TaskProgressAndEtaTelemetryEngine
            .atualizarProgresso(12, "Arquiteto planejando estrutura...")

        val sysArquiteto = """
            Você é um Arquiteto de Software Sênior. Dado um objetivo, retorne ESTRITAMENTE um array JSON válido contendo de 2 a 5 caminhos de arquivos necessários para construir o projeto completo.
            Exemplo exato de resposta: ["index.html", "style.css", "app.js", "README.md"]
            Não escreva texto fora do array JSON.
        """.trimIndent()

        val planoBruto = chamarIa(sysArquiteto, "Objetivo do projeto: $objetivo")
        val planoValido = respostaIaValida(planoBruto)
        val listaArquivos = extrairListaArquivosJson(planoBruto)
        if (!planoValido) {
            onProgressoAoVivo("⚠️ [Arquiteto] Provedor sem resposta válida — usando estrutura padrão (index.html, style.css, app.js, README.md).")
        }

        // Isolamento por sessão do Terminal: builds paralelos não escrevem na mesma pasta.
        val prefixoSessao = if (sessaoIdx > 0) "s${sessaoIdx + 1}_" else ""
        val nomeProjeto = prefixoSessao + objetivo
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(24)
            .ifEmpty { "projeto_ia_${System.currentTimeMillis() % 10000}" }

        val projDir = File(obterWorkspaceRaiz(context), nomeProjeto).apply { mkdirs() }
        context.getSharedPreferences(PREFS_DEV, Context.MODE_PRIVATE)
            .edit().putString("projeto_ativo", nomeProjeto).apply()

        val relatorio = mutableListOf<String>()
        val contextoJaGerado = StringBuilder()

        for ((idx, relPath) in listaArquivos.withIndex()) {
            onProgressoAoVivo("⚡ [Agente Construtor ${idx + 1}/${listaArquivos.size}] Escrevendo $relPath...")
            val pctArquivo = 20 + (((idx + 1).toFloat() / listaArquivos.size) * 75).toInt()
            com.seuprojeto.copilot.ui.design.TaskProgressAndEtaTelemetryEngine
                .atualizarProgresso(pctArquivo, "Gerando $relPath (${idx + 1}/${listaArquivos.size})")

            val sysBuilder = """
                Você é um Engenheiro Full-Stack Sênior. Escreva o código completo, limpo e pronto para produção do arquivo '$relPath' para o projeto '$nomeProjeto'.
                Regras:
                1. Retorne APENAS o conteúdo puro do arquivo, sem blocos markdown (```) e sem comentários introdutórios.
                2. Garanta total integração com os outros arquivos do projeto: ${listaArquivos.joinToString(", ")}.
            """.trimIndent()

            val promptArq = buildString {
                appendLine("Objetivo geral: $objetivo")
                appendLine("Arquivo atual a gerar: $relPath")
                if (contextoJaGerado.isNotEmpty()) {
                    appendLine("\nResumo dos arquivos já gerados neste projeto:\n$contextoJaGerado")
                }
            }

            val brutoIa = chamarIa(sysBuilder, promptArq)
            if (!respostaIaValida(brutoIa)) {
                relatorio.add("  ✗ $relPath (provedor sem resposta válida; arquivo não gravado)")
                onProgressoAoVivo("⚠️ [Construtor] Sem resposta válida para $relPath — mantendo arquivo anterior intacto.")
                continue
            }
            val codigo = limparMarkdown(brutoIa)
            if (codigo.isNotBlank()) {
                val fileOut = File(projDir, relPath.replace('\\', '/'))
                if (!fileOut.canonicalPath.startsWith(projDir.canonicalPath + File.separator)) {
                    relatorio.add("  ✗ $relPath (caminho bloqueado fora do projeto)")
                    continue
                }
                fileOut.parentFile?.mkdirs()
                fileOut.writeText(codigo + "\n", Charsets.UTF_8)
                relatorio.add("  ✓ $relPath (${codigo.lines().size} linhas · ${fileOut.length()} bytes)")
                contextoJaGerado.appendLine("- $relPath: ${codigo.lines().take(12).joinToString(" | ").take(240)}")
            } else {
                relatorio.add("  ✗ $relPath (resposta vazia; arquivo não gravado)")
            }
        }

        val gerados = relatorio.count { it.contains("✓") }
        if (gerados == 0) {
            // Nada foi gravado: não premia XP nem finge sucesso. Apaga a pasta vazia criada.
            if (projDir.listFiles().isNullOrEmpty()) projDir.delete()
            return@withContext buildString {
                appendLine("⚠️ [WORKSPACE] Nenhum arquivo pôde ser gerado para: \"$objetivo\"")
                appendLine("O provedor de IA ativo não respondeu com conteúdo válido.")
                appendLine("Tente trocar de modelo com '/modelo groq' ou '/modelo qwen' e repetir o '/build'.")
                relatorio.forEach { appendLine(it) }
            }.trim()
        }

        val xpMsg = RollerCoinStyleRackAndXpEngine.registrarAtividadeComPoder(
            context = context,
            nomeAcao = "Build Multi-Arquivo: $nomeProjeto",
            poderBonusGhz = 450,
            xpBase = 35,
            cpGanho = 30
        )

        buildString {
            appendLine("🚀 [WORKSPACE AUTÔNOMO CONCLUÍDO] Projeto: $nomeProjeto")
            appendLine("Arquivos gerados no armazenamento real:")
            relatorio.forEach { appendLine(it) }
            if (xpMsg.isNotEmpty()) appendLine("\n⚡ Evolução: $xpMsg")
            appendLine("\n💡 Próximos comandos:")
            appendLine("  • '/ver ${listaArquivos.first()}' (inspecionar código)")
            appendLine("  • '/git commit \"feat: build inicial $nomeProjeto\"' (versionar)")
            appendLine("  • '/git push usuario/$nomeProjeto' (enviar ao GitHub)")
            appendLine("  • '/exportar' (salvar .ZIP na pasta Downloads do Android)")
        }.trim()
    }

    private suspend fun refatorarProjetoAtual(
        context: Context,
        instrucao: String,
        onProgressoAoVivo: (String) -> Unit,
        chamarIa: suspend (String, String) -> String
    ): String = withContext(Dispatchers.IO) {
        val projDir = obterProjetoAtual(context)
        val arquivos = projDir.walkTopDown()
            .filter { it.isFile && !it.name.startsWith(".") && it.length() < 40_000L }
            .take(5)
            .toList()

        if (arquivos.isEmpty()) {
            return@withContext "Nenhum arquivo encontrado em '${projDir.name}' para refatorar."
        }

        val alterados = mutableListOf<String>()
        for (arq in arquivos) {
            val rel = arq.relativeTo(projDir).path
            onProgressoAoVivo("🔧 [Agente Revisor] Refatorando $rel...")
            val atual = arq.readText(Charsets.UTF_8)
            val brutoIa = chamarIa(
                "Você é um revisor de código sênior. Aplique a melhoria solicitada mantendo o arquivo completo e funcional. Retorne APENAS o código puro sem ```.",
                "Arquivo: $rel\nMelhoria solicitada: $instrucao\n\nCódigo atual:\n$atual"
            )
            if (!respostaIaValida(brutoIa)) {
                onProgressoAoVivo("⚠️ [Revisor] Sem resposta válida para $rel — arquivo preservado.")
                continue
            }
            val novoCodigo = limparMarkdown(brutoIa)
            if (novoCodigo.isNotBlank()) {
                arq.writeText(novoCodigo + "\n", Charsets.UTF_8)
                alterados.add("  ✓ $rel (${novoCodigo.lines().size} linhas)")
            }
        }

        return@withContext if (alterados.isEmpty()) {
            "⚠️ Refatoração não aplicada em '${projDir.name}': o provedor de IA não retornou conteúdo válido.\n" +
                "Troque de modelo com '/modelo groq' ou '/modelo qwen' e repita '/refatorar $instrucao'."
        } else {
            "✨ Refatoração concluída em '${projDir.name}':\n" + alterados.joinToString("\n")
        }
    }

    private fun listarArvoreWorkspace(context: Context): String {
        val projDir = obterProjetoAtual(context)
        val todos = projDir.walkTopDown().toList()
        if (todos.size <= 1) return "📂 Projeto '${projDir.name}' está vazio."

        return buildString {
            appendLine("🌳 Estrutura do Projeto: ${projDir.name}")
            todos.drop(1).forEach { f ->
                val rel = f.relativeTo(projDir).path
                val nivel = rel.count { it == '/' || it == '\\' }
                val indent = "  ".repeat(nivel)
                if (f.isDirectory) {
                    appendLine("$indent📁 ${f.name}/")
                } else {
                    appendLine("$indent📄 ${f.name} (${f.length()} B)")
                }
            }
        }.trim()
    }

    private fun exportarProjetoParaDownloadsZip(context: Context): String {
        return try {
            val projDir = obterProjetoAtual(context)
            val arquivos = projDir.walkTopDown().filter { it.isFile }.toList()
            if (arquivos.isEmpty()) return "⚠️ Projeto '${projDir.name}' vazio."

            val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            downloads.mkdirs()
            val zipFile = File(downloads, "${projDir.name}_copilot.zip")
            ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                for (arq in arquivos) {
                    val entryName = arq.relativeTo(projDir).path.replace("\\", "/")
                    zos.putNextEntry(ZipEntry(entryName))
                    zos.write(arq.readBytes())
                    zos.closeEntry()
                }
            }
            "📦 Projeto exportado com sucesso para:\n${zipFile.absolutePath} (${arquivos.size} arquivos)"
        } catch (e: Exception) {
            "⚠️ Erro ao exportar ZIP: ${e.message}"
        }
    }

    private fun extrairListaArquivosJson(raw: String): List<String> {
        try {
            val inicio = raw.indexOf('[')
            val fim = raw.lastIndexOf(']')
            if (inicio >= 0 && fim > inicio) {
                val arr = JSONArray(raw.substring(inicio, fim + 1))
                val out = mutableListOf<String>()
                for (i in 0 until arr.length()) {
                    val item = arr.optString(i).trim().removePrefix("/")
                    if (item.isNotEmpty() && !item.contains("..")) out.add(item)
                }
                if (out.isNotEmpty()) return out.take(5)
            }
        } catch (_: Exception) {}
        return listOf("index.html", "style.css", "app.js", "README.md")
    }

    private fun limparMarkdown(raw: String): String {
        val linhas = raw.trim().lines()
        val filtradas = linhas.filterNot { it.trim().startsWith("```") }
        return filtradas.joinToString("\n").trim()
    }

    /**
     * Evita gravar mensagens de erro do roteador como se fossem código-fonte.
     * Respostas curtas contendo marcadores de falha são rejeitadas.
     */
    private fun respostaIaValida(texto: String?): Boolean {
        val t = texto?.trim().orEmpty()
        if (t.length < 2) return false
        if (t.length > 800) return true
        val baixo = t.lowercase()
        val marcadores = listOf(
            "sem resposta dos provedores",
            "verifique sua conexão",
            "verifique sua conexao",
            "nenhum provedor",
            "nenhuma chave",
            "erro de rede",
            "falha na chamada",
            "nao foi possivel",
            "não foi possível",
            "tente novamente",
            "serviço indisponível",
            "servico indisponivel"
        )
        return marcadores.none { baixo.contains(it) }
    }
}
