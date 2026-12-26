package com.seuprojeto.copilot.automation.engine

import android.content.Context
import com.seuprojeto.copilot.data.memory.MultiUserVaultAndProfileManager
import java.io.File

/** CopilotCliShellEngine: comandos CLI nativos <5ms + historico + !! + &&. PT-BR. Nao esconde nada; nao apaga fora do workspace. */
object CopilotCliShellEngine {

    private const val PREFS_CLI = "copilot_cli_history_v12"
    private var diretorioRelativoAtual: String = ""

    /** Resolve [rel] dentro do workspace; null se canonicalPath escapar da raiz (anti path-traversal). */
    private fun resolverSeguroNoWorkspace(workspaceRoot: File, dirAtual: File, rel: String): File? {
        val base = if (rel.isEmpty()) dirAtual else File(dirAtual, rel)
        val raizCanon = workspaceRoot.canonicalPath
        val baseCanon = runCatching { base.canonicalPath }.getOrNull() ?: return null
        return if (baseCanon == raizCanon || baseCanon.startsWith(raizCanon + File.separator)) base else null
    }

    val BANNER_INICIAL_CLINE_STYLE = """
              ▄▄▄▄▄▄
            ▄████████▄
           ██  ▀▀  ▀▀ ██
           ██  ▄▄▄▄▄▄ ██
            ▀████████▀
        Como posso ajudar hoje?
    Use / para comandos, @ para arquivos
    """.trimIndent()

    fun tentarExecutarComandoNativoCli(context: Context, entradaBruta: String): String? {
        val cmd = entradaBruta.trim(); if (cmd.isEmpty()) return ""
        registrarNoHistorico(context, cmd)

        if (cmd == "!!") { val ultimo = obterHistorico(context).dropLast(1).lastOrNull() ?: return "Historico vazio."; return tentarExecutarComandoNativoCli(context, ultimo) ?: "Repetindo: $ultimo" }
        if (cmd.contains(" && ")) { val partes = cmd.split(" && ").map { it.trim() }.filter { it.isNotEmpty() }; return partes.joinToString("\n") { parte -> tentarExecutarComandoNativoCli(context, parte) ?: "-> Encaminhado ao agente: $parte" } }

        val workspaceRoot = File(context.filesDir, "copilot_workspace").apply { mkdirs() }
        val dirAtual = if (diretorioRelativoAtual.isEmpty()) workspaceRoot else File(workspaceRoot, diretorioRelativoAtual)
        val tokens = cmd.split(Regex("\\s+"), limit = 2); val bin = tokens[0].lowercase(); val arg = tokens.getOrNull(1)?.trim() ?: ""

        return when (bin) {
            "pwd", "onde" -> "/copilot_workspace/$diretorioRelativoAtual".trimEnd('/')
            "ls", "dir", "listar" -> {
                val alvo = resolverSeguroNoWorkspace(workspaceRoot, dirAtual, arg) ?: return "Caminho fora do workspace: '$arg'"
                if (!alvo.exists()) return "Pasta nao encontrada: '$arg'"
                val itens = alvo.listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name })) ?: emptyList()
                if (itens.isEmpty()) "(pasta vazia)" else itens.joinToString("\n") { f -> if (f.isDirectory) "[pasta] ${f.name}/" else "[arquivo] ${f.name} (${f.length()} B)" }
            }
            "cd", "entrar" -> {
                if (arg.isEmpty() || arg == "~" || arg == "/") { diretorioRelativoAtual = ""; return "/copilot_workspace" }
                if (arg == "..") { diretorioRelativoAtual = diretorioRelativoAtual.substringBeforeLast('/', ""); return "/copilot_workspace/$diretorioRelativoAtual".trimEnd('/') }
                val destino = File(dirAtual, arg).canonicalFile
                if (!destino.path.startsWith(workspaceRoot.canonicalPath) || !destino.isDirectory) return "Pasta invalida: '$arg'"
                diretorioRelativoAtual = destino.relativeTo(workspaceRoot).path.replace('\\', '/'); "/copilot_workspace/$diretorioRelativoAtual"
            }
            "mkdir", "pasta" -> { if (arg.isEmpty()) return "Uso: mkdir <nome_da_pasta>"; val nova = resolverSeguroNoWorkspace(workspaceRoot, dirAtual, arg) ?: return "Caminho fora do workspace: '$arg'"; if (nova.mkdirs()) "Pasta criada: ${nova.name}" else "Nao foi possivel criar '$arg'." }
            "cat", "type", "ler" -> { if (arg.isEmpty()) return "Uso: ler <arquivo>"; val f = resolverSeguroNoWorkspace(workspaceRoot, dirAtual, arg) ?: return "Caminho fora do workspace: '$arg'"; if (!f.exists() || !f.isFile) return "Arquivo nao encontrado: '$arg'"; f.readLines(Charsets.UTF_8).mapIndexed { i, l -> (i + 1).toString().padStart(3, ' ') + " | " + l }.joinToString("\n") }
            "touch", "criar" -> { if (arg.isEmpty()) return "Uso: criar <arquivo>"; val lowArg = arg.lowercase(); val pareceNatural = listOf("foto", "fotos", "imagem", "script", "video", "vídeo", "pdf", "projeto", "relatorio", "relatório", "documento", "musica", "música", "apresenta", "audio", "áudio", "selo", "icone", "ícone", "logo", "print", "screenshot", "recorte", "repositorio", "repositório", "app", "site").any { lowArg.contains(it) } || lowArg.startsWith("tirar print") || lowArg.startsWith("testar") || (arg.contains(" ") && arg.length > 24); if (pareceNatural) return null; val f = resolverSeguroNoWorkspace(workspaceRoot, dirAtual, arg) ?: return "Caminho fora do workspace: '$arg'"; f.parentFile?.mkdirs(); if (!f.exists()) f.writeText("", Charsets.UTF_8); "Arquivo criado: ${f.name}" }
            "grep", "buscar" -> { if (arg.isEmpty()) return "Uso: buscar <termo>"; val hits = workspaceRoot.walkTopDown().filter { it.isFile }.flatMap { file -> file.readLines().mapIndexedNotNull { idx, line -> if (line.contains(arg, true)) "${file.relativeTo(workspaceRoot).path}:${idx + 1}: ${line.trim()}" else null } }.take(25).joinToString("\n"); hits.ifEmpty { "Nenhuma ocorrencia para '$arg'." } }
            "history", "historico" -> { val hist = obterHistorico(context); if (hist.isEmpty()) "Sem historico ainda." else hist.mapIndexed { idx, h -> "${idx + 1}  $h" }.joinToString("\n") }
            "whoami", "perfil" -> { val id = MultiUserVaultAndProfileManager.obterApelidoUsuario(context); val snap = BrazilianTemporalChronosEngine.obterSnapshotTemporalAtual(); "$id · ${snap.dataHoraFormatada}" }
            else -> null
        }
    }

    fun registrarNoHistorico(context: Context, comando: String) {
        val prefs = context.getSharedPreferences(PREFS_CLI, Context.MODE_PRIVATE); val lista = obterHistorico(context).toMutableList()
        if (lista.lastOrNull() != comando) { lista.add(comando); if (lista.size > 50) lista.removeAt(0); prefs.edit().putString("cmd_history_lines", lista.joinToString("\u001F")).apply() }
    }

    fun obterHistorico(context: Context): List<String> {
        val raw = context.getSharedPreferences(PREFS_CLI, Context.MODE_PRIVATE).getString("cmd_history_lines", "") ?: ""; return if (raw.isEmpty()) emptyList() else raw.split("\u001F")
    }
}
