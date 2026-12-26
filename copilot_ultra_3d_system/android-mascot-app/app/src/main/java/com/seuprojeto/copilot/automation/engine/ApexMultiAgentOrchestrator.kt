package com.seuprojeto.copilot.automation.engine

import android.content.Context
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object ApexMultiAgentOrchestrator {

    suspend fun executarTarefaUnificada(
        context: Context,
        pedidoUsuario: String,
        onProgresso: (etapa: String, detalhe: String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val cmd = pedidoUsuario.trim()
        val low = cmd.lowercase()

        when {
            low.contains("crie uma foto") || low.contains("gere uma foto") || low.contains("gerar imagem") || low.contains("criar imagem") -> {
                onProgresso("STUDIO", "Gerando imagem HD...")
                val res = MultimodalStudioCreatorEngine.gerarFotoReal(context, cmd)
                return@withContext res.fold(
                    onSuccess = { "🖼️ Foto criada em Pictures/CopilotStudio/${it.name}" },
                    onFailure = { "⚠️ Falha ao gerar foto: ${it.message}" }
                )
            }
            low.contains("crie um video") || low.contains("crie um vídeo") || low.contains("gerar video") || low.contains("gerar vídeo") -> {
                onProgresso("STUDIO", "Renderizando vídeo MP4...")
                val res = MultimodalStudioCreatorEngine.gerarVideoMp4Real(context, cmd)
                return@withContext res.fold(
                    onSuccess = { "🎬 Vídeo MP4 criado em Movies/CopilotStudio/${it.name}" },
                    onFailure = { "⚠️ Falha ao gerar vídeo: ${it.message}" }
                )
            }
            low.contains("documento pdf") || low.contains("gerar pdf") || low.contains("crie um pdf") -> {
                onProgresso("STUDIO", "Gerando documento PDF...")
                val res = MultimodalStudioCreatorEngine.gerarDocumentoProfissional(context, "Relatorio_Copilot", cmd, "PDF")
                return@withContext res.fold(
                    onSuccess = { "📄 Documento criado em Downloads/CopilotDocs/${it.name}" },
                    onFailure = { "⚠️ Falha ao gerar documento: ${it.message}" }
                )
            }
            low.contains("planilha csv") || low.contains("gerar csv") -> {
                onProgresso("STUDIO", "Gerando planilha CSV...")
                val res = MultimodalStudioCreatorEngine.gerarDocumentoProfissional(context, "Planilha_Copilot", cmd, "CSV")
                return@withContext res.fold(
                    onSuccess = { "📄 Planilha criada em Downloads/CopilotDocs/${it.name}" },
                    onFailure = { "⚠️ Falha ao gerar planilha: ${it.message}" }
                )
            }
            low.contains("documento markdown") || low.contains("gerar markdown") || low.contains("arquivo md") -> {
                onProgresso("STUDIO", "Gerando Markdown...")
                val res = MultimodalStudioCreatorEngine.gerarDocumentoProfissional(context, "Documento_Copilot", cmd, "MD")
                return@withContext res.fold(
                    onSuccess = { "📄 Markdown criado em Downloads/CopilotDocs/${it.name}" },
                    onFailure = { "⚠️ Falha ao gerar markdown: ${it.message}" }
                )
            }
        }

        val workspace = File(context.filesDir, "copilot_workspace").apply { mkdirs() }
        val memoriaFile = File(workspace, "COPILOT.md")
        val memoriaAtual = if (memoriaFile.exists()) memoriaFile.readText(Charsets.UTF_8).take(1200)
        else "# COPILOT.md — Memória Arquitetural do Workspace"

        val listaArquivos = workspace.walkTopDown().filter { it.isFile && !it.name.endsWith(".bak") }
            .map { it.relativeTo(workspace).path }.take(40).toList()

        onProgresso("COMPOSER", "Analisando projeto...")

        val systemPrompt = """
            Você é o COPILOT APEX (fusão de Cursor Composer, Claude Code, Cline e OpenCode).
            Memória do Projeto (COPILOT.md):
            $memoriaAtual
            Arquivos atuais: $listaArquivos
            Responda em JSON válido:
            {
              "resumo": "decisão técnica em 1 linha",
              "arquivos": [
                {"caminho": "arquivo.ext", "conteudo": "código completo"}
              ],
              "resposta": "explicação curta ao usuário"
            }
        """.trimIndent()

        val raw = try {
            FreeModels2026Router.gerarCodigoOuResposta(context, systemPrompt, cmd)
        } catch (e: Exception) {
            return@withContext "⚠️ Falha IA: ${e.message}"
        }
        val json = extrairJson(raw) ?: return@withContext raw

        val arquivos = json.optJSONArray("arquivos") ?: JSONArray()
        val resumo = json.optString("resumo", "")
        val resposta = json.optString("resposta", "Tarefa concluída.")

        if (arquivos.length() > 0) {
            for (i in 0 until arquivos.length()) {
                val item = arquivos.optJSONObject(i) ?: continue
                val caminho = item.optString("caminho").trim().trimStart('/', '\\')
                val codigo = item.optString("conteudo")
                if (caminho.isBlank() || codigo.isBlank()) continue
                val alvo = File(workspace, caminho)
                val workspaceRoot = workspace.canonicalPath + File.separator
                val alvoCanon = alvo.canonicalPath
                if (alvoCanon != workspace.canonicalPath && !alvoCanon.startsWith(workspaceRoot)) {
                    onProgresso("BLOCK", "Caminho bloqueado (fora do workspace): $caminho")
                    continue
                }
                alvo.parentFile?.mkdirs()
                if (alvo.exists()) {
                    File(alvo.parentFile, "${alvo.name}.bak").writeText(alvo.readText(Charsets.UTF_8), Charsets.UTF_8)
                }
                alvo.writeText(codigo, Charsets.UTF_8)
                onProgresso("WRITE", "Salvo: $caminho")
            }
            if (resumo.isNotBlank()) {
                memoriaFile.appendText("\n- $resumo", Charsets.UTF_8)
            }
            CentralEventHub.registrar(CategoriaEvento.IA_VOZ, "Composer Multi-Arquivo", "${arquivos.length()} arquivo(s) salvos.")
        }

        resposta
    }

    private fun extrairJson(raw: String): JSONObject? {
        val i = raw.indexOf('{')
        val f = raw.lastIndexOf('}')
        if (i < 0 || f <= i) return null
        val candidato = raw.substring(i, f + 1)
        return com.seuprojeto.copilot.data.memory.SafeReadingGuard.parseJsonSeguro(candidato)
            ?: try { JSONObject(candidato) } catch (_: Exception) { null }
    }
}
