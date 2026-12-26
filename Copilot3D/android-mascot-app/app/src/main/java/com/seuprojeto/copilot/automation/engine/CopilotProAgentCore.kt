package com.seuprojeto.copilot.automation.engine

import android.content.Context
import com.seuprojeto.copilot.DynamicEndpointManager
import com.seuprojeto.copilot.MarketData
import com.seuprojeto.copilot.MiniChartView
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class CopilotProAgentCore(private val context: Context) {

    private val workspaceDir = File(context.filesDir, "copilot_workspace").apply { mkdirs() }
    private val checkpointsDir = File(context.filesDir, "copilot_checkpoints").apply { mkdirs() }
    private val rulesFile = File(workspaceDir, ".copilotrules")

    private val beforeToolHooks = mutableListOf<(tool: String, alvo: String) -> Boolean>()
    private val afterToolHooks = mutableListOf<(tool: String, alvo: String, sucesso: Boolean) -> Unit>()

    init { registrarHooksPadraoDeSeguranca() }

    private fun registrarHooksPadraoDeSeguranca() {
        beforeToolHooks.add { tool, alvo ->
            if (tool == "shell") {
                val bloqueados = listOf("rm -rf", "reboot", "format", "su ", "dd if=")
                bloqueados.none { alvo.lowercase().contains(it) }
            } else true
        }
        afterToolHooks.add { tool, alvo, sucesso ->
            if (tool == "write_file" || tool == "git_push") {
                CentralEventHub.registrar(
                    CategoriaEvento.IA_VOZ,
                    if (sucesso) "Agente IDE: $tool" else "Falha: $tool",
                    alvo
                )
            }
        }
    }

    /**
     * Wrapper público: executa a tarefa real e, se houve trabalho de verdade,
     * credita Poder 24h + XP + Compute Points no rack (RollerCoin-style).
     * Não premia saudações nem entrada vazia.
     */
    suspend fun processarEntradaUnificada(
        entrada: String,
        sessaoIdx: Int = 0,
        onStreamPasso: (badge: String, titulo: String, detalhe: String) -> Unit
    ): String {
        val cmdTrim = entrada.trim()
        val cmdLow = cmdTrim.lowercase()

        if (cmdTrim.isNotEmpty()) {
            LivingAiBrainAndProactiveEngine.registrarTurno("user", cmdTrim)
        }

        // Telemetria de progresso/ETA em tempo real (painel do Terminal e PiP).
        val tituloTelemetria = if (cmdTrim.startsWith("/")) {
            cmdTrim.substringBefore(" ").uppercase()
        } else {
            "Assistente IA"
        }
        com.seuprojeto.copilot.ui.design.TaskProgressAndEtaTelemetryEngine
            .iniciarTarefa(tituloTelemetria, "Analisando solicitação...")
        com.seuprojeto.copilot.ui.design.MultiSessionWorkloadMonitor
            .iniciarSessao(sessaoIdx, tituloTelemetria, "Analisando solicitação...")

        try {

        // Brainstorm vivo / ideias proativas
        if (cmdLow == "ideias" || cmdLow == "/ideias" || cmdLow == "sugestoes" ||
            cmdLow == "sugestões" || cmdLow == "o que fazer" || cmdLow == "me de ideias" ||
            cmdLow == "me dê ideias" || cmdLow == "brainstorm"
        ) {
            val brainstorm = LivingAiBrainAndProactiveEngine.gerarBrainstormVivo(context)
            LivingAiBrainAndProactiveEngine.registrarTurno("assistant", brainstorm)
            return brainstorm
        }

        // Frases compostas: "abrir X, operar Y" → executa em sequência, uma ação por vez.
        if (!cmdTrim.startsWith("/")) {
            val acoes = dividirAcoesCompostas(cmdTrim)
            if (acoes.size > 1) {
                val partes = mutableListOf<String>()
                for (acao in acoes) {
                    onStreamPasso("AÇÃO", "Executando", acao.take(90))
                    val resultado = processarEntradaUnificada(acao, sessaoIdx, onStreamPasso)
                    partes.add("▶ $acao\n$resultado")
                }
                return partes.joinToString("\n\n")
            }
        }

        // Comandos '/' determinísticos (registry central)
        if (cmdTrim.startsWith("/")) {
            com.seuprojeto.copilot.ui.design.TaskProgressAndEtaTelemetryEngine
                .atualizarProgresso(25, "Executando pipeline ${cmdTrim.substringBefore(" ")}...")
            SlashCommandMasterRegistry.executarComandoSlash(
                context = context,
                entradaRaw = cmdTrim,
                sessaoIdx = sessaoIdx,
                onStatusProgresso = { msg ->
                    val pct = when {
                        msg.contains("1/4") || msg.contains("1/3") -> 35
                        msg.contains("2/4") || msg.contains("2/3") -> 58
                        msg.contains("3/4") || msg.contains("3/3") -> 80
                        msg.contains("4/4") -> 94
                        else -> 50
                    }
                    com.seuprojeto.copilot.ui.design.MultiSessionWorkloadMonitor
                        .atualizarSessao(sessaoIdx, pct, msg.take(48))
                    onStreamPasso("CMD", "Progresso", msg)
                },
                chamarIa = { sys, usr ->
                    com.seuprojeto.copilot.ui.design.MultiSessionWorkloadMonitor
                        .atualizarSessao(sessaoIdx, 62, "Gerando com IA...")
                    FreeModels2026Router.gerarCodigoOuResposta(context, sys, usr)
                }
            )?.let { resSlash ->
                LivingAiBrainAndProactiveEngine.registrarTurno("assistant", resSlash)
                return resSlash
            }
        }

        // Ações reais no Android/abas/hardware (antes de qualquer IA)
        RealSystemActionExecutor.tentarExecutarAcaoReal(context, cmdTrim)?.let { resultadoAcaoReal ->
            LivingAiBrainAndProactiveEngine.registrarTurno("assistant", resultadoAcaoReal)
            return resultadoAcaoReal
        }

        if (cmdLow == "@bots" || cmdLow == "/bots" || cmdLow == "bots") {
            val out = MultiBotAndPoeStyleHub.formatarListaBots(context)
            LivingAiBrainAndProactiveEngine.registrarTurno("assistant", out)
            return out
        }

        // 🔔 Alertas de preço em tempo real (v13)
        if (cmdLow == "/alertas" || cmdLow == "@alertas") {
            return MultiAssetRealtimeStreamEngine.listarAlertas(context)
        }
        if (cmdLow == "/alerta" || cmdLow == "@alerta") {
            return "Uso: /alerta <ATIVO> <PREÇO_ALVO> [acima|abaixo]\n" +
                "Ex.: /alerta BTCUSD 98500  ·  /alerta EURUSD abaixo 1.0850\n" +
                "Também: /alerta limpar  ·  /alerta remover <ATIVO>  ·  /alertas"
        }
        if (cmdLow.startsWith("/alerta ") || cmdLow.startsWith("@alerta ")) {
            val args = cmdTrim.substringAfter(" ").trim()
            val partes = args.split(Regex("\\s+")).filter { it.isNotBlank() }
            val sub = partes.firstOrNull()?.lowercase().orEmpty()
            if (sub == "limpar" || sub == "remover" || sub == "lista" || sub == "listar") {
                return when (sub) {
                    "limpar" -> MultiAssetRealtimeStreamEngine.limparAlertas(context)
                    "remover" -> {
                        val alvo = partes.getOrNull(1).orEmpty()
                        if (alvo.isBlank()) "Uso: /alerta remover <ATIVO>"
                        else MultiAssetRealtimeStreamEngine.removerAlerta(context, alvo)
                    }
                    else -> MultiAssetRealtimeStreamEngine.listarAlertas(context)
                }
            }
            val simbolo = partes.firstOrNull()?.uppercase().orEmpty()
            var direcaoAcima = true
            var alvoStr = partes.getOrNull(1).orEmpty()
            if (alvoStr.equals("acima", true) || alvoStr.equals("abaixo", true)) {
                direcaoAcima = alvoStr.equals("acima", true)
                alvoStr = partes.getOrNull(2).orEmpty()
            } else if (partes.getOrNull(2).equals("acima", true) || partes.getOrNull(2).equals("abaixo", true)) {
                direcaoAcima = partes.getOrNull(2).equals("acima", true)
            }
            val alvo = alvoStr.replace(",", ".").toDoubleOrNull()
            if (simbolo.isBlank() || alvo == null || alvo <= 0.0) {
                return "Uso: /alerta <ATIVO> <PREÇO_ALVO> [acima|abaixo] — ex.: /alerta BTCUSD 98500"
            }
            return MultiAssetRealtimeStreamEngine.definirAlertaPreco(context, simbolo, alvo, direcaoAcima)
        }

        if (cmdLow == "@removerbot" || cmdLow == "/removerbot") {
            return "Uso: @removerbot <@nome>"
        }
        if (cmdLow.startsWith("@removerbot ") || cmdLow.startsWith("/removerbot ")) {
            val args = cmdTrim.substringAfter(" ").trim()
            val handle = args.substringBefore(" ").trim()
            if (handle.isBlank()) return "Uso: @removerbot <@nome>"
            return MultiBotAndPoeStyleHub.removerBotPersonalizado(context, handle)
        }

        if (cmdLow.startsWith("@criarbot ") || cmdLow.startsWith("/criarbot ")) {
            val args = cmdTrim.substringAfter(" ").trim()
            val handle = args.substringBefore(" ")
            val instrucao = args.substringAfter(" ", "")
            return MultiBotAndPoeStyleHub.criarBotPersonalizado(context, handle, instrucao)
        }

        if (cmdLow.startsWith("@comparar ") || cmdLow.startsWith("/comparar ")) {
            val pergunta = cmdTrim.substringAfter(" ").trim()
            if (!OfflineResilienceAndLocalEngine.temInternetAtiva(context)) {
                return "MODO OFFLINE - @comparar indisponivel sem internet.\n\n" + OfflineResilienceAndLocalEngine.processarSolicitacaoOffline(context, pergunta)
            }
            return MultiBotAndPoeStyleHub.compararDoisModelosEmParalelo(context, pergunta) { sysPrompt, userPrompt ->
                FreeModels2026Router.gerarCodigoOuResposta(context, sysPrompt, userPrompt)
            }
        }

        MultiBotAndPoeStyleHub.extrairContextoDeBot(context, cmdTrim)?.let { (bot, perguntaBot) ->
            if (!OfflineResilienceAndLocalEngine.temInternetAtiva(context)) {
                return "BOT ESPECIALISTA [${bot.nome} (${bot.handle})] - MODO OFFLINE\n" +
                    OfflineResilienceAndLocalEngine.processarSolicitacaoOffline(context, perguntaBot)
            }
            val respEspecialista = FreeModels2026Router.gerarCodigoOuResposta(
                context = context,
                systemPrompt = bot.promptSistema,
                userPrompt = perguntaBot
            )
            return "BOT ESPECIALISTA [${bot.nome} (${bot.handle})]\n$respEspecialista"
        }

        val shell = try {
            com.seuprojeto.copilot.ui.design.TermuxStyleExtraKeysAndShell
                .executarComandoShellEstiloTermux(context, entrada)
        } catch (_: Exception) { null }
        if (shell != null) {
            val hud = try {
                com.seuprojeto.copilot.domain.rpg.RollerCoinStyleRackAndXpEngine
                    .registrarAtividadeComPoder(context, "Shell: ${entrada.take(40)}", 120, 15, 10)
            } catch (_: Exception) { "" }
            return if (hud.isNotBlank()) "$shell\n\n$hud" else shell
        }
        val resultado = processarEntradaUnificadaInterno(entrada, sessaoIdx, onStreamPasso)
        com.seuprojeto.copilot.ui.design.TaskProgressAndEtaTelemetryEngine
            .atualizarProgresso(70, "Consolidando resposta...")
        val saida = try {
            val low = entrada.trim().lowercase()
            val semRecompensa = setOf("oi", "ola", "olá", "bom dia", "boa tarde", "boa noite", "obrigado", "ok", "teste")
            if (resultado.isBlank() || low.length < 8 || semRecompensa.contains(low)) {
                resultado
            } else {
                val poderGhz = 150 + entrada.length.coerceAtMost(150)
                val hud = com.seuprojeto.copilot.domain.rpg.RollerCoinStyleRackAndXpEngine
                    .registrarAtividadeComPoder(
                        context = context,
                        nomeAcao = "Tarefa: ${entrada.take(60)}",
                        poderBonusGhz = poderGhz,
                        xpBase = 20,
                        cpGanho = 15
                    )
                "$resultado\n\n$hud"
            }
        } catch (_: Exception) {
            resultado
        }
        LivingAiBrainAndProactiveEngine.registrarTurno("assistant", saida)
        return saida
        } finally {
            com.seuprojeto.copilot.ui.design.TaskProgressAndEtaTelemetryEngine
                .concluirTarefa("Concluído")
            com.seuprojeto.copilot.ui.design.MultiSessionWorkloadMonitor
                .concluirSessao(sessaoIdx, "Concluído")
        }
    }

    private suspend fun processarEntradaUnificadaInterno(
        entrada: String,
        sessaoIdx: Int = 0,
        onStreamPasso: (badge: String, titulo: String, detalhe: String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        var cmd = entrada.trim()
        if (cmd.isEmpty()) return@withContext ""
        // Facilidade universal: apelidos de 1-2 palavras, erros de digitacao e frases de parada.
        try {
            val facilitada = UniversalEasyCommandAssistant.normalizarEFacilitarEntrada(cmd)
            if (facilitada.isNotBlank()) cmd = facilitada
        } catch (_: Exception) {}
        try {
            val facil = AutoSessionResumeAndEasyCommands.traduzirComandoFacilParaTecnico(cmd)
            if (facil.isNotBlank()) cmd = facil
        } catch (_: Exception) {}
        // GitHub Copilot-style slash/mention expansion
        try {
            val traduzido = GitHubCopilotInlineEngine.traduzirSlashCommandCopilot(cmd)
            if (traduzido != null) cmd = traduzido
        } catch (_: Exception) {}
        try { cmd = GitHubCopilotInlineEngine.expandirContextoMencoes(context, cmd, "") } catch (_: Exception) {}

        val lowCmd = cmd.lowercase().trim()

        // Workspace agêntico multi-arquivo (/build, /criar, /refatorar, /tree, /projetos, /cd, /exportar)
        AutonomousAgenticWorkspaceEngine.processarWorkspaceAutonomo(
            context = context,
            entradaRaw = cmd,
            onProgressoAoVivo = { msg -> onStreamPasso("WORKSPACE", "Agente", msg) },
            chamarIa = { sys, usr ->
                FreeModels2026Router.gerarCodigoOuResposta(context, sys, usr)
            },
            sessaoIdx = sessaoIdx
        )?.let { return@withContext it }

        // Mobile Dev Studio & Git/Deploy (/projeto, /editar, /ver, /git ..., /deploy)
        TerminalCodingAndGitDeployEngine.processarComandoDev(
            context = context,
            entradaRaw = cmd,
            gerarCodigoComIa = { sys, usr ->
                FreeModels2026Router.gerarCodigoOuResposta(
                    context = context,
                    systemPrompt = "Você é um compilador/gerador de código limpo. Retorne apenas código-fonte válido.",
                    userPrompt = usr
                )
            }
        )?.let { return@withContext it }

        when {
            // CreativeMediaAndRepoForge: artefatos reais verificados, não texto simulado.
            lowCmd.startsWith("/img") || lowCmd.startsWith("/foto") ||
                lowCmd.startsWith("criar foto") || lowCmd.startsWith("criar fotos") ||
                lowCmd.startsWith("crie uma foto") || lowCmd.startsWith("crie uma imagem") ||
                lowCmd.startsWith("criar imagem") || lowCmd.startsWith("gerar imagem") ||
                lowCmd.startsWith("gerar foto") || lowCmd.startsWith("gerar fotos") -> {
                val prefixo = listOf("/img", "/foto", "criar foto", "criar fotos", "crie uma foto", "crie uma imagem", "criar imagem", "gerar imagem", "gerar foto", "gerar fotos").firstOrNull { lowCmd.startsWith(it) }.orEmpty()
                val desc = if (prefixo.isBlank()) cmd.substringAfter(" ").trim() else cmd.substring(prefixo.length).trim()
                onStreamPasso("CREATIVE", "Gerando foto HD real", desc.take(160))
                val msg = CreativeMediaAndRepoForge.gerarArteVisualProfissional(context, "FOTO", desc)
                onStreamPasso("CREATIVE", "Foto", msg.take(1600))
                return@withContext msg
            }
            lowCmd.startsWith("criar selo") || lowCmd.startsWith("gerar selo") || lowCmd.startsWith("criar logo") || lowCmd.startsWith("gerar logo") -> {
                val prefixo = listOf("criar selo", "gerar selo", "criar logo", "gerar logo").firstOrNull { lowCmd.startsWith(it) }.orEmpty()
                val tipo = if (prefixo.contains("logo")) "LOGO" else "SELO"
                val desc = cmd.substring(prefixo.length).trim()
                val msg = CreativeMediaAndRepoForge.gerarArteVisualProfissional(context, tipo, desc)
                onStreamPasso("CREATIVE", tipo, msg.take(1600))
                return@withContext msg
            }
            lowCmd.startsWith("criar icone") || lowCmd.startsWith("criar ícone") || lowCmd.startsWith("gerar icone") || lowCmd.startsWith("gerar ícone") || lowCmd.startsWith("criar icon") -> {
                val prefixo = listOf("criar icone", "criar ícone", "gerar icone", "gerar ícone", "criar icon").firstOrNull { lowCmd.startsWith(it) }.orEmpty()
                val desc = cmd.substring(prefixo.length).trim()
                val msg = CreativeMediaAndRepoForge.gerarArteVisualProfissional(context, "ICONE", desc)
                onStreamPasso("CREATIVE", "Ícone", msg.take(1600))
                return@withContext msg
            }
            lowCmd.startsWith("criar audio") || lowCmd.startsWith("criar áudio") || lowCmd.startsWith("gerar audio") || lowCmd.startsWith("gerar áudio") -> {
                val prefixo = listOf("criar audio", "criar áudio", "gerar audio", "gerar áudio").firstOrNull { lowCmd.startsWith(it) }.orEmpty()
                val texto = cmd.substring(prefixo.length).trim()
                val msg = CreativeMediaAndRepoForge.gerarAudioRealWav(context, texto)
                onStreamPasso("CREATIVE", "Áudio WAV", msg.take(1600))
                return@withContext msg
            }
            lowCmd.startsWith("criar video") || lowCmd.startsWith("criar vídeo") || lowCmd.startsWith("gerar video") || lowCmd.startsWith("gerar vídeo") || lowCmd.startsWith("crie um video") || lowCmd.startsWith("crie um vídeo") -> {
                val prefixo = listOf("criar video", "criar vídeo", "gerar video", "gerar vídeo", "crie um video", "crie um vídeo").firstOrNull { lowCmd.startsWith(it) }.orEmpty()
                val desc = cmd.substring(prefixo.length).trim()
                val msg = CreativeMediaAndRepoForge.gerarVideoAnimadoMp4Real(context, desc)
                onStreamPasso("CREATIVE", "Vídeo MP4", msg.take(1600))
                return@withContext msg
            }
            lowCmd == "recortar" || lowCmd.startsWith("recortar ") || lowCmd.startsWith("recorte ") || lowCmd.startsWith("recorte circular") -> {
                val circular = lowCmd.startsWith("recorte circular") || lowCmd.contains("circular")
                val prefixo = if (lowCmd.startsWith("recorte circular")) "recorte circular" else if (lowCmd.startsWith("recorte")) "recorte" else "recortar"
                val alvo = cmd.substring(prefixo.length).trim()
                val msg = CreativeMediaAndRepoForge.recortarImagemReal(context, alvo, circular)
                onStreamPasso("CREATIVE", "Recorte", msg.take(1600))
                return@withContext msg
            }
            lowCmd == "tirar print" || lowCmd == "print da tela" || lowCmd == "screenshot" || lowCmd == "/print" -> {
                val activity = context as? android.app.Activity
                val msg = if (activity == null) "Print real exige Activity ativa no Terminal." else CreativeMediaAndRepoForge.capturarPrintTelaAtual(activity)
                onStreamPasso("CREATIVE", "Print", msg.take(1600))
                return@withContext msg
            }
            lowCmd.startsWith("criar repositorio") || lowCmd.startsWith("criar repositório") || lowCmd.startsWith("/criarrepo") -> {
                val prefixo = listOf("criar repositorio", "criar repositório", "/criarrepo").firstOrNull { lowCmd.startsWith(it) }.orEmpty()
                val resto = cmd.substring(prefixo.length).trim()
                val nome = resto.substringBefore(" ").ifBlank { "projeto_copilot" }
                val desc = resto.substringAfter(" ", "").trim().ifBlank { "Projeto criado pelo Copilot" }
                val msg = CreativeMediaAndRepoForge.criarRepositorioRealGitHub(context, nome, desc)
                onStreamPasso("CREATIVE", "Repositório", msg.take(1600))
                return@withContext msg
            }
            lowCmd.startsWith("criar app") || lowCmd.startsWith("/criarapp") -> {
                val prefixo = if (lowCmd.startsWith("/criarapp")) "/criarapp" else "criar app"
                val resto = cmd.substring(prefixo.length).trim()
                val nome = resto.substringBefore(" ").ifBlank { "app_copilot" }
                val desc = resto.substringAfter(" ", "").trim().ifBlank { "App Android e web criado pelo Copilot" }
                val msg = CreativeMediaAndRepoForge.criarAppReal(context, nome, desc)
                onStreamPasso("CREATIVE", "App", msg.take(1600))
                return@withContext msg
            }
            // TerminalLinksAndProjectRunner: teste vivo, limpeza real e abertura física.
            lowCmd == "testar" || lowCmd == "/testar" || lowCmd.startsWith("testar projeto") || lowCmd.startsWith("/testar ") -> {
                val prefixo = if (lowCmd.startsWith("testar projeto")) "testar projeto" else if (lowCmd.startsWith("/testar")) "/testar" else "testar"
                val alvo = cmd.substring(prefixo.length).trim()
                val msg = TerminalLinksAndProjectRunner.testarProjetoAoVivo(context, alvo)
                onStreamPasso("TEST", "Teste vivo", msg.take(1600))
                return@withContext msg
            }
            lowCmd == "limpar sistema" || lowCmd == "limpar memoria" || lowCmd == "limpar memória" || lowCmd == "/limpar" -> {
                val msg = TerminalLinksAndProjectRunner.limparSistemaReal(context)
                onStreamPasso("SYSTEM", "Limpeza real", msg.take(1600))
                return@withContext msg
            }
            lowCmd.startsWith("abrir ") && !lowCmd.startsWith("abrir app") && !lowCmd.startsWith("abrir novo") && !lowCmd.startsWith("abrir pasta") -> {
                val rawAlvo = cmd.substringAfter(" ").trim()
                val app = context.applicationContext
                val ws = java.io.File(app.filesDir, "copilot_workspace").apply { mkdirs() }
                val resolved = if (rawAlvo.startsWith("~/")) rawAlvo.replaceFirst("~/", app.filesDir.absolutePath + java.io.File.separator) else rawAlvo
                val existe = OmniFileUniverseEngine.localizarArquivoGlobal(app, resolved) != null || TerminalLinksAndProjectRunner.resolverCaminho(ws, app.filesDir, resolved) != null
                if (existe) {
                    val msg = TerminalLinksAndProjectRunner.abrirArquivoNativoAndroid(app, resolved)
                    onStreamPasso("FILE", "Abrir arquivo", msg.take(800))
                    return@withContext msg
                }
            }
            lowCmd == "/help" || lowCmd == "/ajuda" || lowCmd == "ajuda" || lowCmd == "?" -> {
                val msg = com.seuprojeto.copilot.ui.design.TerminalUserHelper.gerarGuiaComandosRapido()
                onStreamPasso("HELP", "Guia rápido", msg)
                return@withContext msg
            }
            lowCmd == "/repositorio" || lowCmd.startsWith("/repositorio ") || lowCmd == "/repo" || lowCmd.startsWith("/repo ") -> {
                val sp = context.getSharedPreferences("copilot_free_models_2026", Context.MODE_PRIVATE)
                val repo = sp.getString("github_repo", "")?.ifBlank { sp.getString("repo_url", "") ?: "" } ?: ""
                val tokenOk = sp.getString("key_github", "")?.isNotBlank() == true
                val msg = buildString {
                    appendLine("=== REPOSITÓRIO CONFIGURADO ===")
                    appendLine("Repo: ${if (repo.isBlank()) "(não configurado)" else repo}")
                    appendLine("Token GitHub: ${if (tokenOk) "configurado (mascarado)" else "não configurado"}")
                    appendLine()
                    appendLine("Comandos:")
                    appendLine("  /git status | /git clone <url> | /git pull | /git push")
                    appendLine("  /key github <token>  (salvar token)")
                    appendLine("  /canvas <nome> <pedido>  (gerar artefato)")
                }.trim()
                onStreamPasso("REPO", "Repositório", msg)
                return@withContext msg
            }
            cmd.startsWith("/img ") || cmd.startsWith("/imagem ") -> {
                val prompt = cmd.substringAfter(" ").trim()
                onStreamPasso("IMG", "Gerando imagem", prompt.take(120))
                val msg = com.seuprojeto.copilot.automation.engine.CopilotCanvasAndDeployEngine.gerarImagemRealVerificada(context, prompt)
                onStreamPasso("IMG", "Imagem", msg.take(1600))
                return@withContext msg
            }
            cmd.startsWith("/canvas ") -> {
                val resto = cmd.substringAfter(" ").trim()
                val titulo = resto.substringBefore(" ").ifBlank { "canvas" }
                val pedido = resto.substringAfter(" ", resto)
                onStreamPasso("CANVAS", "Criando canvas", titulo)
                val msg = com.seuprojeto.copilot.automation.engine.CopilotCanvasAndDeployEngine.criarEAbrirCanvas(context, titulo, pedido)
                onStreamPasso("CANVAS", "Canvas", msg.take(1600))
                return@withContext msg
            }
            cmd.startsWith("/share") -> {
                val alvo = cmd.removePrefix("/share").trim()
                val path = if (alvo.isBlank()) com.seuprojeto.copilot.automation.engine.CopilotCanvasAndDeployEngine.buscarUltimoArquivoGerado(context)?.absolutePath.orEmpty() else alvo
                val msg = com.seuprojeto.copilot.automation.engine.CopilotCanvasAndDeployEngine.compartilharArquivoCriado(context, path)
                onStreamPasso("SHARE", "Compartilhar", msg.take(800))
                return@withContext msg
            }
            lowCmd == "/fibo" || lowCmd.contains("fibonacci") -> {
                com.seuprojeto.copilot.ui.design.ChartProAnalyticsOverlay.mostrarFibonacciAuto = !com.seuprojeto.copilot.ui.design.ChartProAnalyticsOverlay.mostrarFibonacciAuto
                val st = if (com.seuprojeto.copilot.ui.design.ChartProAnalyticsOverlay.mostrarFibonacciAuto) "ativada" else "desativada"
                val msg = "Fibonacci automática $st no gráfico."
                onStreamPasso("CHART", "Fibonacci", msg)
                return@withContext msg
            }
            lowCmd == "/ema" || lowCmd.contains("médias móveis") || lowCmd.contains("medias moveis") -> {
                com.seuprojeto.copilot.ui.design.ChartProAnalyticsOverlay.mostrarEma9e21 = !com.seuprojeto.copilot.ui.design.ChartProAnalyticsOverlay.mostrarEma9e21
                val st = if (com.seuprojeto.copilot.ui.design.ChartProAnalyticsOverlay.mostrarEma9e21) "ativadas" else "desativadas"
                val msg = "Médias móveis EMA 9/21 $st no gráfico."
                onStreamPasso("CHART", "EMA", msg)
                return@withContext msg
            }
            cmd.startsWith("/models sync") -> return@withContext sincronizarModelos(onStreamPasso)
            cmd.startsWith("/models") -> return@withContext gerenciarModelosGratuitos(onStreamPasso)
            cmd.startsWith("/key") -> return@withContext configurarChaveIaGratuita(cmd, onStreamPasso)
            cmd.startsWith("/search", ignoreCase = true) -> return@withContext GoogleUniversalAssistantTools.pesquisarNaWebAoVivo(context, cmd.substringAfter(" ").trim())
            cmd.startsWith("pesquisar", ignoreCase = true) || cmd.startsWith("busque", ignoreCase = true) -> return@withContext GoogleUniversalAssistantTools.pesquisarNaWebAoVivo(context, cmd.substringAfter(" ").trim())
            cmd.startsWith("/calc", ignoreCase = true) -> return@withContext GoogleUniversalAssistantTools.calcularExpressao(cmd.substringAfter(" ").trim())
            cmd.lowercase().startsWith("quanto e ") || cmd.lowercase().startsWith("quanto é ") -> return@withContext GoogleUniversalAssistantTools.calcularExpressao(cmd.substringAfter(" ").removePrefix("e ").removePrefix("é ").trim())
            cmd.lowercase() == "/copy" || cmd.lowercase() == "copiar resposta" -> return@withContext GoogleUniversalAssistantTools.copiarTexto(context, "Copilot", PersistentTerminalDaemon.obterLogAba(context, 1).lines().lastOrNull { it.isNotBlank() } ?: "")
            cmd.lowercase() == "/share" || cmd.lowercase() == "compartilhar resposta" -> return@withContext GoogleUniversalAssistantTools.compartilharTexto(context, "Copilot", PersistentTerminalDaemon.obterLogAba(context, 1).lines().takeLast(6).joinToString("\n"))
            cmd.lowercase() == "/skills" || cmd.lowercase() == "/skill" || cmd.lowercase() in setOf("skills","habilidades","poderes") -> return@withContext OmniSkillsMcpPluginRegistry.listarTodasSkillsReais(context)
            cmd.lowercase() == "/motores" || cmd.lowercase() == "/engines" || cmd.lowercase() == "motores" -> return@withContext OmniSkillsMcpPluginRegistry.listarMotoresAtivos(context)
            cmd.lowercase().startsWith("/plugins") || cmd.lowercase() == "plugins" -> return@withContext OmniSkillsMcpPluginRegistry.listarOuCriarExtensaoLocal(context, "plugins", cmd.removePrefix("/plugins").removePrefix("plugins").trim())
            cmd.lowercase().startsWith("/mods") || cmd.lowercase() == "mods" -> return@withContext OmniSkillsMcpPluginRegistry.listarOuCriarExtensaoLocal(context, "mods", cmd.removePrefix("/mods").removePrefix("mods").trim())
            cmd.lowercase().startsWith("/scripts") || cmd.lowercase() == "scripts" -> return@withContext OmniSkillsMcpPluginRegistry.listarOuCriarExtensaoLocal(context, "scripts", cmd.removePrefix("/scripts").removePrefix("scripts").trim())
            cmd.lowercase() == "/esportes" || cmd.lowercase() == "/odds" || cmd.lowercase().startsWith("esportes") || cmd.lowercase().startsWith("jogos") || cmd.lowercase().startsWith("placares") || cmd.lowercase().contains("brasileirao") || cmd.lowercase().contains("brasileirão") || cmd.lowercase().startsWith("nba") || cmd.lowercase().startsWith("odds") -> return@withContext SportsAndOddsDataEngine.consultarEsportesAoVivo(context, cmd)
            cmd.lowercase().startsWith("/browser") || cmd.lowercase().startsWith("navegar ") -> return@withContext AndroidExternalExecutionBridge.abrirNoNavegadorReal(context, cmd.removePrefix("/browser").removePrefix("navegar").trim())
            cmd.lowercase().startsWith("/acesso") -> return@withContext AndroidExternalExecutionBridge.diagnosticarELiberarPermissoes(context, cmd.lowercase().contains("liberar"))
            cmd.lowercase() == "/testes" || cmd.lowercase() == "rodar testes reais" -> return@withContext AndroidExternalExecutionBridge.executarBateriaTestesReais(context)
            cmd.lowercase().startsWith("abrir novo terminal") || cmd.lowercase().startsWith("abrir nova aba") || cmd.lowercase().startsWith("novo terminal") -> return@withContext "Nova aba de terminal aberta e pronta."
            cmd.lowercase().startsWith("abrir pasta local") || cmd.lowercase().startsWith("abrir meus arquivos") || cmd.lowercase().startsWith("abrir workspace") -> return@withContext "Arquivos do workspace:\n" + (java.io.File(context.filesDir, "copilot_workspace").listFiles()?.joinToString("\n") { "[arquivo] " + it.name } ?: "(vazio)")
            cmd.lowercase().startsWith("criar selo") || cmd.lowercase().startsWith("gerar selo") -> return@withContext CreativeMediaAndRepoForge.gerarArteVisualProfissional(context, "SELO", cmd.substringAfter("selo").trim())
            cmd.lowercase().startsWith("criar icone") || cmd.lowercase().startsWith("criar ícone") || cmd.lowercase().startsWith("gerar icone") || cmd.lowercase().startsWith("gerar ícone") -> return@withContext CreativeMediaAndRepoForge.gerarArteVisualProfissional(context, "ICONE", cmd.substringAfter("cone").trim())
            cmd.lowercase().startsWith("criar logo") || cmd.lowercase().startsWith("gerar logo") || cmd.lowercase().startsWith("criar logotipo") -> return@withContext CreativeMediaAndRepoForge.gerarArteVisualProfissional(context, "LOGO", cmd.substringAfter("logo").trim())
            cmd.lowercase().startsWith("criar sticker") || cmd.lowercase().startsWith("criar figurinha") || cmd.lowercase().startsWith("criar adesivo") -> return@withContext CreativeMediaAndRepoForge.gerarArteVisualProfissional(context, "STICKER", cmd.substringAfter(" ").substringAfter(" ").trim())
            cmd.lowercase().startsWith("criar audio") || cmd.lowercase().startsWith("criar áudio") || cmd.lowercase().startsWith("gerar audio") || cmd.lowercase().startsWith("gerar áudio") -> return@withContext CreativeMediaAndRepoForge.gerarAudioRealWav(context, cmd.substringAfter("audio").replace("áudio", "audio").substringAfter("udio").trim().ifBlank { cmd.substringAfter(" ").trim() })
            cmd.lowercase().startsWith("tirar print") || cmd.lowercase().startsWith("print da tela") || cmd.lowercase().startsWith("captura de tela") || cmd.lowercase().startsWith("screenshot") -> return@withContext CreativeMediaAndRepoForge.capturarPrintTelaAtual(context)
            cmd.lowercase().startsWith("recortar ") || cmd.lowercase().startsWith("recorte ") -> {
                val circular = cmd.lowercase().contains("circular")
                val alvo = cmd.replace("recortar", "", true).replace("recorte", "", true).replace("circular", "", true).trim()
                return@withContext CreativeMediaAndRepoForge.recortarImagemReal(context, alvo, circular)
            }
            cmd.lowercase().startsWith("criar repositorio") || cmd.lowercase().startsWith("criar repositório") || cmd.lowercase().startsWith("criar repo") -> return@withContext CreativeMediaAndRepoForge.criarRepositorioRealGitHub(context, cmd.substringAfter("repositorio").substringAfter("repositório").substringAfter("repo").trim())
            cmd.lowercase().startsWith("criar app") || cmd.lowercase().startsWith("criar aplicativo") || cmd.lowercase().startsWith("criar projeto") -> {
                val resto = cmd.substringAfter("app").substringAfter("aplicativo").substringAfter("projeto").trim()
                val nome = resto.substringBefore(" ").ifBlank { "CopilotApp" }
                val desc = resto.substringAfter(" ", resto)
                return@withContext CreativeMediaAndRepoForge.criarAppScaffold(context, nome, desc)
            }
            cmd.lowercase().startsWith("/img") || cmd.lowercase().startsWith("/foto") || cmd.lowercase().startsWith("criar foto") || cmd.lowercase().startsWith("criar imagem") || cmd.lowercase().startsWith("gerar imagem") -> return@withContext CopilotCanvasAndDeployEngine.gerarImagemRealVerificada(context, cmd.substringAfter(" ").trim())
            cmd.lowercase().startsWith("/canvas") -> return@withContext CopilotCanvasAndDeployEngine.criarEAbrirCanvas(context, "canvas", cmd.substringAfter(" ").trim())
            cmd.lowercase().startsWith("criar script") || cmd.lowercase().startsWith("gerar script") -> return@withContext CopilotCanvasAndDeployEngine.criarEAbrirCanvas(context, "script_gerado", cmd.substringAfter(" ").trim())
            cmd.lowercase() == "/backup" -> return@withContext FullAccountVaultBackupEngine.exportarBackupCompletoConta(context)
            cmd.lowercase().startsWith("/restore") -> return@withContext FullAccountVaultBackupEngine.restaurarBackupCompletoConta(context, cmd.substringAfter(" ").trim().ifBlank { "Copilot_Conta_Completa" })
            cmd.lowercase().startsWith("/mcp") || cmd.lowercase() == "mcp" -> {
                val args = cmd.removePrefix("/mcp").removePrefix("mcp").trim()
                return@withContext if (args.startsWith("add ", true) || args.isBlank()) OmniSkillsMcpPluginRegistry.gerenciarMcp(context, args) else inspecionarServidoresMcp(onStreamPasso)
            }
            cmd.startsWith("/undo") || cmd.startsWith("/checkpoint") -> return@withContext restaurarUltimoCheckpoint(onStreamPasso)
            cmd.startsWith("/rules") -> return@withContext atualizarRegrasProjeto(cmd.removePrefix("/rules").trim(), onStreamPasso)
            cmd.startsWith("/compact") -> return@withContext compactarContexto(onStreamPasso)
            cmd.startsWith("/push") -> return@withContext executarPushRapido(cmd, onStreamPasso)
            cmd.startsWith("/theme") -> return@withContext alternarTema(onStreamPasso)
            cmd.startsWith("/sys") || cmd.startsWith("/battery") -> return@withContext telemetriaSistema(onStreamPasso)
            cmd.startsWith("/script") || cmd.startsWith("/setup") -> return@withContext executarComandoGrafico(cmd, onStreamPasso)
            cmd.startsWith("/stop") -> {
                try { CopilotMasterStopController.pararCopilotCompletamente(context, false) } catch (_: Exception) {}
                val msg = "Copilot encerrado com segurança."
                onStreamPasso("STOP", "Parada total", msg)
                return@withContext msg
            }
            cmd.startsWith("/tree") -> {
                val msg = try { CopilotIdeProFeatures.listarArvoreWorkspace(context) } catch (e: Exception) { "Erro: ${e.message}" }
                onStreamPasso("IDE", "Workspace", msg)
                return@withContext msg
            }
            cmd.startsWith("/open ") || cmd.startsWith("/extract ") || lowCmd.startsWith("abrir arquivo ") || lowCmd.startsWith("extrair ") -> {
                val alvo = cmd.substringAfter(" ").trim()
                val msg = try { OmniFileUniverseEngine.processarArquivoUniversal(context, alvo, compartilharSocial = false) } catch (e: Exception) { "Erro: ${e.message}" }
                onStreamPasso("FILE", "Abrir/Extrair", msg.take(4000))
                return@withContext msg.take(4000)
            }
            cmd.startsWith("/share ") || lowCmd.startsWith("compartilhar ") -> {
                val alvo = cmd.substringAfter(" ").trim()
                val msg = try { OmniFileUniverseEngine.processarArquivoUniversal(context, alvo, compartilharSocial = true) } catch (e: Exception) { "Erro: ${e.message}" }
                onStreamPasso("FILE", "Compartilhar", msg.take(4000))
                return@withContext msg.take(4000)
            }
            cmd.startsWith("/zip") -> {
                val res = try { CopilotIdeProFeatures.exportarWorkspaceParaZip(context) } catch (e: Exception) { Result.failure(e) }
                val msg = res.fold({ "ZIP criado: ${it.absolutePath}" }, { "Erro ZIP: ${it.message}" })
                onStreamPasso("IDE", "Exportar ZIP", msg)
                return@withContext msg
            }
            cmd.startsWith("/map") -> {
                val msg = try { PolyglotBigProjectEngine.gerarMapaEstruturalProjetoGrande(context) } catch (e: Exception) { "Erro: ${e.message}" }
                onStreamPasso("IDE", "RepoMap", msg)
                return@withContext msg
            }
            cmd.startsWith("/save") -> {
                val frase = cmd.removePrefix("/save").trim()
                val res = try { com.seuprojeto.copilot.data.memory.CloudProgressSyncEngine.salvarProgressoOnlineCompleto(context, frase, false) } catch (e: Exception) { Result.failure(e) }
                val msg = res.fold({ it }, { it.message ?: "Falha ao salvar." })
                onStreamPasso("CLOUD", "Salvar progresso", msg)
                return@withContext msg
            }
            cmd.startsWith("/load") || cmd.startsWith("/restore") -> {
                val args = cmd.removePrefix("/load").removePrefix("/restore").trim()
                val parts = args.split(" ", limit = 2)
                val apelido = parts.getOrNull(0).orEmpty()
                val frase = parts.getOrNull(1).orEmpty()
                val res = try { com.seuprojeto.copilot.data.memory.CloudProgressSyncEngine.restaurarProgressoOnlineCompleto(context, apelido, frase) } catch (e: Exception) { Result.failure(e) }
                val msg = res.fold({ it }, { it.message ?: "Falha ao restaurar." })
                onStreamPasso("CLOUD", "Restaurar progresso", msg)
                return@withContext msg
            }
            cmd.startsWith("/clean") || cmd.startsWith("/limparcache") -> {
                val msg = try { AutonomousSoulAndStorageGuard.executarFaxinaRigorosaDeEspaco(context) } catch (e: Exception) { "Falha faxina: ${e.message}" }
                onStreamPasso("SYSTEM", "Auto-faxina", msg)
                return@withContext msg
            }
            cmd.startsWith("/ps") -> {
                val msg = try { PersistentTerminalDaemon.listarSubProcessosVivos() } catch (e: Exception) { "Falha /ps: ${e.message}" }
                onStreamPasso("PS", "Sub-processos vivos", msg)
                return@withContext msg
            }
            cmd.startsWith("/kill") -> {
                val arg = cmd.removePrefix("/kill").trim()
                val msg = if (arg.equals("all", true) || arg.equals("todos", true)) {
                    try {
                        PersistentTerminalDaemon.encerrarTodosSubProcessos(context)
                        "Todos os sub-processos em segundo plano foram encerrados."
                    } catch (e: Exception) { "Falha /kill all: ${e.message}" }
                } else {
                    val pid = arg.toIntOrNull()
                    when {
                        pid == null -> "Uso: /kill <pid> ou /kill all. Veja os PIDs com /ps."
                        try { pid?.let { PersistentTerminalDaemon.encerrarSubProcesso(it) } == true } catch (_: Exception) { false } ->
                            "Sub-processo $pid encerrado; as outras abas seguem ativas."
                        else -> "PID $pid nao encontrado. Use /ps para listar."
                    }
                }
                onStreamPasso("KILL", "Controle de processos", msg)
                return@withContext msg
            }
            cmd.startsWith("/window") -> {
                val msg = try {
                    withContext(Dispatchers.Main) {
                        com.seuprojeto.copilot.ui.design.DesktopMultiWindowWorkspace.abrirSegundaJanelaSimultanea(context, 3)
                    }
                    "Segunda janela do Copilot aberta ao lado (aba Terminal). Use o botao do Android para dividir/redimensionar."
                } catch (e: Exception) { "Nao foi possivel abrir a janela: ${e.message}" }
                onStreamPasso("WINDOW", "Multi-janela", msg)
                return@withContext msg
            }
            cmd.startsWith("/sessions") -> {
                val msg = try { TerminalSessionVault.listarSessoesDisponiveis(context) } catch (e: Exception) { "Falha /sessions: ${e.message}" }
                onStreamPasso("VAULT", "Sessoes salvas", msg)
                return@withContext msg
            }
            cmd.startsWith("/skills") || cmd.startsWith("/skill") -> {
                val msg = buildString {
                    appendLine("=== HABILIDADES DO COPILOT ===")
                    appendLine("• Voz/Áudio: /voz, /ouvir, /falar")
                    appendLine("• Visão/Imagem: /img <prompt>, anexar foto + pedir melhoria")
                    appendLine("• Canvas/Script: /canvas <nome> <pedido>, criar script ...")
                    appendLine("• Pesquisa: /search <tema>, /web")
                    appendLine("• Backup/Vault: /backup, /restore, /session save|load")
                    appendLine("• Hardware/Rede: /hw, /net, /turbo")
                    appendLine("• Bots/Automação: /auto, /pilot, /skills")
                }.trim()
                onStreamPasso("SKILLS", "Habilidades", msg)
                return@withContext msg
            }
            cmd.startsWith("/session") -> {
                val resto = cmd.removePrefix("/session").trim()
                val partes = resto.split(Regex("\\s+"), limit = 2)
                val acao = partes.getOrNull(0).orEmpty().lowercase()
                val nome = partes.getOrNull(1).orEmpty()
                val msg = when (acao) {
                    "save" -> runCatching { TerminalSessionVault.salvarSessaoComEstadoAtual(context, nome).fold({ it }, { "Falha ao salvar: ${it.message}" }) }.getOrElse { "Falha ao salvar: ${it.message}" }
                    "load" -> runCatching { TerminalSessionVault.restaurarSessaoComUi(context, nome).fold({ it }, { "Falha ao restaurar: ${it.message}" }) }.getOrElse { "Falha ao restaurar: ${it.message}" }
                    "", "list", "ls" -> runCatching { TerminalSessionVault.listarSessoesSalvas(context).fold({ it }, { "Falha: ${it.message}" }) }.getOrElse { "Falha: ${it.message}" }
                    else -> runCatching { TerminalSessionVault.salvarSessaoComEstadoAtual(context, resto).fold({ it }, { "Falha ao salvar: ${it.message}" }) }.getOrElse { "Falha ao salvar: ${it.message}" }
                }
                onStreamPasso("VAULT", "Cofre de sessoes", msg)
                return@withContext msg
            }
            cmd.startsWith("/clone") -> {
                val repo = cmd.removePrefix("/clone").trim().split(Regex("\\s+")).firstOrNull().orEmpty()
                val msg = if (repo.isBlank()) {
                    "Uso: /clone usuario/repositorio"
                } else {
                    iniciarTarefaPesada("clone $repo") { emitir ->
                        val res = HeavyEngineeringAndMediaForge.clonarRepositorioGitHub(context, repo, onProgresso = emitir)
                        emitir(res.fold({ it }, { "Falha: ${it.message}" }))
                    }
                }
                onStreamPasso("FORGE", "Clone GitHub", msg)
                return@withContext msg
            }
            cmd.startsWith("/build-apk") -> {
                val msg = iniciarTarefaPesada("build APK nuvem") { emitir ->
                    val res = HeavyEngineeringAndMediaForge.dispararBuildApkNaNuvem(context)
                    emitir(res.fold({ it }, { "Falha: ${it.message}" }))
                }
                onStreamPasso("FORGE", "Build APK", msg)
                return@withContext msg
            }
            cmd.startsWith("/audio") -> {
                val texto = cmd.removePrefix("/audio").trim()
                val msg = if (texto.isBlank()) {
                    "Uso: /audio <texto para falar>"
                } else {
                    iniciarTarefaPesada("audio WAV") { emitir ->
                        val res = HeavyEngineeringAndMediaForge.gerarArquivoAudioReal(context, texto)
                        emitir(res.fold({ "Audio WAV pronto: ${it.absolutePath}" }, { "Falha: ${it.message}" }))
                    }
                }
                onStreamPasso("FORGE", "Audio WAV", msg)
                return@withContext msg
            }
            cmd.startsWith("/fixtext") -> {
                val texto = cmd.removePrefix("/fixtext").trim()
                val msg = if (texto.isBlank()) {
                    "Uso: /fixtext <texto ou codigo>"
                } else {
                    iniciarTarefaPesada("auto-ajuste de escrita") { emitir ->
                        val corrigido = HeavyEngineeringAndMediaForge.corrigirEAjustarEscrita(context, texto)
                        emitir("Versao corrigida:\n$corrigido")
                    }
                }
                onStreamPasso("FORGE", "Auto-ajuste", msg)
                return@withContext msg
            }
            cmd.startsWith("/newproject ") -> {
                val partes = cmd.removePrefix("/newproject ").trim().split(Regex("\\s+"), limit = 2)
                val nome = partes.getOrElse(0) { "projeto_copilot" }
                val desc = partes.getOrElse(1) { "Projeto gerado pelo Copilot" }
                val msg = try { WorkspaceCrudExecutionValidator.criarProjetoCompleto(context, nome, desc) } catch (e: Exception) { "Falha: ${e.message}" }
                onStreamPasso("CRUD", "Projeto", msg)
                return@withContext msg
            }
            cmd.startsWith("/run ") -> {
                val msg = try { WorkspaceCrudExecutionValidator.executarCodigoOuScriptLocal(context, cmd.removePrefix("/run ")) } catch (e: Exception) { "Falha: ${e.message}" }
                onStreamPasso("RUN", "Execucao", msg)
                return@withContext msg
            }
            cmd.startsWith("/del ") || cmd.startsWith("/rm ") -> {
                val msg = try { WorkspaceCrudExecutionValidator.excluirComSeguranca(context, cmd.substringAfter(" ")) } catch (e: Exception) { "Falha: ${e.message}" }
                onStreamPasso("CRUD", "Exclusao segura", msg)
                return@withContext msg
            }
            lowCmd == "/validate" || cmd.startsWith("/validate ") -> {
                val alvo = if (lowCmd == "/validate") "" else cmd.removePrefix("/validate ").trim()
                val msg = try { WorkspaceCrudExecutionValidator.validarProjetoOuArquivo(context, alvo) } catch (e: Exception) { "Falha: ${e.message}" }
                onStreamPasso("CRUD", "Validacao", msg)
                return@withContext msg
            }
            lowCmd == "/net" || lowCmd.contains("diagnostico de rede") || lowCmd.contains("minha internet") -> {
                val status = try { NetworkAndVpnPilotEngine.obterDiagnosticoRedeCompleto(context) } catch (e: Exception) { "Rede: ${e.message}" }
                val ping = try { NetworkAndVpnPilotEngine.testarLatenciaRealMs() } catch (_: Exception) { "" }
                val msg = listOf(status, ping).filter { it.isNotBlank() }.joinToString("\n")
                onStreamPasso("NET", "Rede", msg)
                return@withContext msg
            }
            lowCmd.contains("abrir wifi") || lowCmd.contains("abrir wi-fi") || lowCmd.contains("abrir bluetooth") || lowCmd.contains("dados moveis") -> {
                val msg = try { NetworkAndVpnPilotEngine.abrirPainelConectividade(context, cmd) } catch (e: Exception) { "Falha: ${e.message}" }
                onStreamPasso("NET", "Conectividade", msg)
                return@withContext msg
            }
            lowCmd.contains("abrir vpn") || lowCmd.contains("sockslite") -> {
                val msg = try { NetworkAndVpnPilotEngine.abrirClienteVpnInstalado(context) } catch (e: Exception) { "Falha: ${e.message}" }
                onStreamPasso("NET", "VPN", msg)
                return@withContext msg
            }
            cmd.startsWith("/macro ") -> {
                val msg = try { HyperAutomationMacrosEngine.executarMacroSequencial(context, cmd.removePrefix("/macro ")) { } } catch (e: Exception) { "Falha macro: ${e.message}" }
                onStreamPasso("MACRO", "Macro", msg)
                return@withContext msg
            }
            lowCmd == "/readscreen" || lowCmd.contains("leia a tela") || lowCmd.contains("ler a tela") -> {
                val msg = try { HyperAutomationMacrosEngine.extrairTextoCompletoDaTelaAtual() } catch (e: Exception) { "Falha: ${e.message}" }
                onStreamPasso("VISION", "Tela", msg)
                return@withContext msg
            }
            lowCmd == "/fixclip" || lowCmd.contains("corrigir o que copiei") || lowCmd.contains("corrigir area de transferencia") -> {
                val clip = try { HyperAutomationMacrosEngine.lerAreaTransferencia(context) } catch (_: Exception) { "Área de transferência vazia." }
                if (clip == "Área de transferência vazia.") { onStreamPasso("CLIP", "Clipboard", clip); return@withContext clip }
                val ajustado = try { HeavyEngineeringAndMediaForge.corrigirEAjustarEscrita(context, clip) } catch (e: Exception) { "Falha: ${e.message}" }
                try { HyperAutomationMacrosEngine.copiarParaAreaTransferencia(context, "Copilot Corrigido", ajustado) } catch (_: Exception) {}
                val msg = "Texto corrigido e copiado para colar:\n$ajustado"
                onStreamPasso("CLIP", "Corrigido", msg)
                return@withContext msg
            }
            lowCmd.startsWith("/council ") || lowCmd.startsWith("conselho ") -> {
                val msg = try { OmniQuantum3DAndCouncilEngine.consultarConselhoMultiIA(context, cmd.substringAfter(" ")) } catch (e: Exception) { "Falha conselho: ${e.message}" }
                onStreamPasso("COUNCIL", "Conselho Multi-IA", msg)
                return@withContext msg
            }
            lowCmd == "/holo" || lowCmd.startsWith("/holo ") || lowCmd.contains("holograma") -> {
                if (lowCmd.contains("off") || lowCmd.contains("fechar")) {
                    try { com.seuprojeto.copilot.ui.design.Hologram3DHudProjector.fecharHologramaSilencioso(null) } catch (_: Exception) {}
                    val msg = "Projecao holografica 3D encerrada."
                    onStreamPasso("HOLO", "Holograma", msg)
                    return@withContext msg
                }
                val tipo = when {
                    lowCmd.contains("mercado") || lowCmd.contains("btc") -> com.seuprojeto.copilot.ui.design.TipoHolograma3D.MERCADO_RADAR
                    lowCmd.contains("rj") || lowCmd.contains("hora") || lowCmd.contains("clima") -> com.seuprojeto.copilot.ui.design.TipoHolograma3D.CRONOS_CLIMA_RJ
                    else -> com.seuprojeto.copilot.ui.design.TipoHolograma3D.TELEMETRIA_SISTEMA
                }
                val srv = try { com.seuprojeto.copilot.MascotOverlayService.instance } catch (_: Exception) { null }
                val msg = if (srv != null) srv.projetarHolograma3D(tipo) else "Ative primeiro o mascote em Nucleo > Mascote para projetar o holograma 3D."
                onStreamPasso("HOLO", "Holograma", msg)
                return@withContext msg
            }
            lowCmd == "/vidas" || lowCmd.contains("status das vidas") || lowCmd.contains("ciclos vitais") -> {
                val msg = try { OmniQuantum3DAndCouncilEngine.obterEstadoVidasECiclos(context) } catch (e: Exception) { "Falha vidas: ${e.message}" }
                onStreamPasso("LIFE", "Ciclos Vitais", msg)
                return@withContext msg
            }
            lowCmd == "/hw" || lowCmd == "/raiox" || lowCmd.contains("raio x") -> {
                val msg = try { OmniSystemAndAppCatalogEngine.lerRaioXCompletoSistema(context) } catch (e: Exception) { "Falha hw: ${e.message}" }
                onStreamPasso("HW", "Raio-X", msg)
                return@withContext msg
            }
            lowCmd == "/apps" || lowCmd.startsWith("/apps ") || lowCmd.contains("listar apps") || lowCmd.contains("apps instalados") -> {
                val filtro = if (lowCmd.startsWith("/apps ")) cmd.removePrefix("/apps ").trim() else ""
                val msg = try { OmniSystemAndAppCatalogEngine.listarAppsPorDominio(context, filtro) } catch (e: Exception) { "Falha apps: ${e.message}" }
                onStreamPasso("APPS", "Catalogo", msg)
                return@withContext msg
            }
            lowCmd.startsWith("/gps ") || lowCmd.startsWith("rota para ") || lowCmd.startsWith("navegar para ") -> {
                val destino = cmd.substringAfter(" ").removePrefix("para ").trim()
                val msg = try { OmniSystemAndAppCatalogEngine.iniciarNavegacaoGps(context, destino) } catch (e: Exception) { "Falha gps: ${e.message}" }
                onStreamPasso("GPS", "Navegacao", msg)
                return@withContext msg
            }
            lowCmd == "/turbo" || lowCmd.contains("limpeza profunda") || lowCmd.contains("otimizar celular") || lowCmd.contains("otimizar sistema") -> {
                val msg = try { ProSystemAndCodeOptimizerEngine.executarLimpezaProfundaPro(context) } catch (e: Exception) { "Falha turbo: ${e.message}" }
                onStreamPasso("TURBO", "Otimizacao Pro", msg)
                return@withContext msg
            }
            lowCmd == "/optimize" || lowCmd.startsWith("/optimize ") || lowCmd.contains("otimizar projeto") || lowCmd.contains("otimizar codigo") -> {
                val alvo = if (lowCmd.startsWith("/optimize ")) cmd.removePrefix("/optimize ").trim() else ""
                val msg = try { ProSystemAndCodeOptimizerEngine.auditarEOtimizarProjeto(context, alvo) } catch (e: Exception) { "Falha optimize: ${e.message}" }
                onStreamPasso("OPT", "Projeto", msg)
                return@withContext msg
            }
            lowCmd == "/bot" || lowCmd.startsWith("/bot ") -> {
                val args = cmd.removePrefix("/bot").removePrefix("/BOT").trim()
                val tokens = args.split("\\s+".toRegex(), limit = 3)
                val sub = tokens.getOrElse(0) { "" }.lowercase()
                val msg = try {
                    when (sub) {
                        "telegram" -> BotForgeAndConnectorEngine.conectarBotTelegram(
                            context,
                            tokens.getOrElse(1) { "" },
                            tokens.getOrElse(2) { "" }
                        )
                        "chatid" -> BotForgeAndConnectorEngine.vincularChatIdTelegram(
                            context,
                            tokens.getOrElse(1) { "" }
                        )
                        "webhook" -> BotForgeAndConnectorEngine.conectarBotWebhook(
                            context,
                            tokens.getOrElse(1) { "webhook" },
                            tokens.getOrElse(2) { "" }
                        )
                        "send" -> BotForgeAndConnectorEngine.enviarMensagemBot(
                            context,
                            args.removePrefix("send").removePrefix("SEND").trim()
                        )
                        "push" -> BotForgeAndConnectorEngine.enviarMensagemBot(
                            context,
                            tokens.getOrElse(2) { "" },
                            nomeWebhook = tokens.getOrElse(1) { "" }
                        )
                        "criar", "create" -> BotForgeAndConnectorEngine.criarCodigoBotCompleto(
                            context,
                            tokens.getOrElse(1) { "telegram" },
                            tokens.getOrElse(2) { "Automacao inteligente" }
                        )
                        else -> BotForgeAndConnectorEngine.ajuda()
                    }
                } catch (e: Exception) { "Falha bot: ${e.message}" }
                onStreamPasso("BOT", "Bots", msg)
                return@withContext msg
            }
        }

        // Roteamento local-first: clima real (Open-Meteo) e diagnóstico do sistema
        // nunca dependem do LLM. Respondem com selo de origem [API]/[LOCAL].
        if (ehConsultaClima(lowCmd)) return@withContext responderClima(lowCmd, onStreamPasso)
        if (ehDiagnosticoLocal(lowCmd)) return@withContext diagnosticoLocal(onStreamPasso)

        // Ação real determinística: executa no app com dados já disponíveis, sem pedir formulário.
        if (ehAcaoNaturalDeterministica(lowCmd)) {
            return@withContext acaoNaturalDeterministica(cmd, lowCmd, onStreamPasso)
        }

        if (cmd.contains("@web", true)) {
            val q = cmd.replace("@web", "", true).trim().ifBlank { cmd }
            val web = try { CopilotIdeProFeatures.pesquisarReferenciaWeb(q) } catch (e: Exception) { "Web indisponível: ${e.message}" }
            onStreamPasso("WEB", "Referência", web)
            return@withContext "@web: $web"
        }
        // Piloto universal Android (abrir apps, clicar, digitar, rolar, alarmes, timers, settings)
        try {
            val acao = UniversalAndroidAppPilot.executarAcaoUniversal(
                context,
                try { com.seuprojeto.copilot.CopilotAccessibilityService.instance } catch (_: Exception) { null },
                cmd
            )
            if (acao.isNotBlank()) {
                onStreamPasso("PILOT", "Android", acao)
                return@withContext acao
            }
        } catch (_: Exception) {}

        val sug = try { com.seuprojeto.copilot.ui.design.TerminalUserHelper.sugestaoParaComandoDesconhecido(cmd) } catch (_: Exception) { null }
        if (sug != null) {
            onStreamPasso("HELP", "Comando", sug)
            return@withContext sug
        }
        val low = cmd.lowercase()
        if (low.contains("limpe o cache") || low.contains("limpar cache") || low.contains("otimize a memoria") || low.contains("otimizar memoria") || low.contains("auto faxina") || low.contains("autofaxina")) {
            val msg = try { AutonomousSoulAndStorageGuard.executarFaxinaRigorosaDeEspaco(context) } catch (e: Exception) { "Falha faxina: ${e.message}" }
            onStreamPasso("SYSTEM", "Auto-faxina", msg)
            return@withContext msg
        }
        if (low.contains("que horas") || low.contains("que dia") || low.contains("quanto falta para acabar o dia") ||
            low.contains("qual semana") || low.contains("qual ano") || low.contains("data de hoje") ||
            low.contains("horario do brasil") || low.contains("horario rj") || low.contains("fuso") ||
            low.contains("que mes estamos") || low.contains("decada") || low.contains("que ano estamos")) {
            val rel = try { BrazilianTemporalChronosEngine.gerarRelatorioTemporalParaUsuario(context) } catch (e: Exception) { "Falha relogio: ${e.message}" }
            onStreamPasso("CHRONOS", "Horario RJ", rel)
            return@withContext rel
        }
        if (low in setOf("faça você pra mim", "faca voce pra mim", "faça pra mim", "faca pra mim", "faz você", "faz voce", "faz pra mim", "resolve pra mim")) {
            val msg = "Posso fazer agora. Me diga exatamente qual tarefa, arquivo ou script você quer que eu crie/execute no seu workspace atual."
            onStreamPasso("ASK", "Preciso do objetivo", msg)
            return@withContext msg
        }
        val pedeImagem = low.contains("criar foto") || low.contains("criar fotos") || low.contains("gere uma foto") || low.contains("gerar foto") || low.contains("gerar fotos") ||
            low.contains("criar imagem") || low.contains("gerar imagem") || low.contains("gere uma imagem") || low.contains("crie uma imagem") ||
            low.contains("/img ")
        if (pedeImagem) {
            onStreamPasso("IMG", "Gerando imagem real", cmd.take(160))
            return@withContext try {
                CopilotCanvasAndDeployEngine.gerarImagemRealVerificada(context, cmd)
            } catch (e: Exception) { "Erro ao gerar imagem: ${e.message}" }
        }
        val pedeCriarScript = low.contains("criar script") || low.contains("gerar script") || low.contains("crie um script") || low.contains("gere um script") || low.contains("criar scripts")
        if (pedeCriarScript) {
            onStreamPasso("SCRIPT", "Gerando script real", cmd.take(160))
            return@withContext try {
                val resCanvas = CopilotCanvasAndDeployEngine.criarEAbrirCanvas(context, "script_gerado", cmd)
                val resPlot = runCatching { com.seuprojeto.copilot.ui.design.IndicatorScriptEngine.compilarEPlotarScript(context, cmd) }.getOrNull()
                if (!resPlot.isNullOrBlank()) "$resCanvas\n\n$resPlot" else resCanvas
            } catch (e: Exception) { "Erro ao gerar script: ${e.message}" }
        }
        if (low.contains("script") || low.contains("tend\u00eancia") || low.contains("tendencia") || low.contains("simular compra") || low.contains("simular venda") || low.contains("setup no gr\u00e1fico") || low.contains("setup no grafico")) {
            return@withContext executarComandoGrafico(cmd, onStreamPasso)
        }
        if (low.contains("crie um video") || low.contains("crie um v\u00eddeo") || low.contains("gerar video") || low.contains("gerar v\u00eddeo") ||
            low.contains("documento pdf") || low.contains("gerar pdf") || low.contains("crie um pdf") ||
            low.contains("planilha csv") || low.contains("gerar csv") || low.contains("documento markdown") || low.contains("gerar markdown") ||
            low.contains("projeto completo") || low.contains("multi-arquivo") || low.contains("multi arquivo")) {
            return@withContext try {
                ApexMultiAgentOrchestrator.executarTarefaUnificada(context, cmd) { etapa, detalhe -> onStreamPasso(etapa, "Apex", detalhe) }
            } catch (e: Exception) { "Erro Apex: ${e.message}" }
        }

        val regrasAtivas = if (rulesFile.exists()) rulesFile.readText(Charsets.UTF_8) else "Código limpo, seguro e funcional."
        val arquivosReais = workspaceDir.listFiles()?.filter { it.isFile && !it.name.startsWith(".") }?.take(12)?.joinToString(", ") { it.name }?.ifBlank { "nenhum arquivo criado ainda" } ?: "nenhum arquivo criado ainda"
        val ativoSel = com.seuprojeto.copilot.MercadoFoco.simboloAtual(context)
        val contextoMercadoDinamico = if (ativoSel.isNotEmpty()) "Ativo em foco selecionado pelo usuário: $ativoSel." else "Nenhum ativo em foco definido pelo usuário no momento."
        val personalidadeMestre = runCatching { GeminiBrainCloneEngine.construirSystemPromptMestre(context) }.getOrDefault("")
        val systemPrompt = """
            $personalidadeMestre

            VOCÊ TAMBÉM É O COPILOT PRO AGENT (arquitetura unificada OpenCode + Cline no Android).
            Regras do Projeto (.copilotrules): $regrasAtivas
            Arquivos reais no workspace: $arquivosReais
            Contexto de mercado: $contextoMercadoDinamico

            DIRETRIZ CRÍTICA: Nunca cite ativos financeiros nem crie scripts de mercado sem solicitação explícita do usuário na mensagem atual. Liste apenas arquivos realmente gravados no dispositivo.

            QUALIDADE DA RESPOSTA:
            - Português do Brasil, direto, específico e sem preâmbulo ("claro", "com certeza", "vou ajudar").
            - Responda de fato a pergunta; não devolva apenas status de ferramenta.
            - Não repita a pergunta, não invente dados e não prometa o que não executou.
            - Se faltar um dado essencial, peça somente esse dado em uma frase.
            - Use o ativo em foco quando existir; nunca escolha um ativo por conta própria.
            - "pensamento": 1–2 frases curtas em primeira pessoa dizendo o que entendeu e o próximo passo.
            - "final": a resposta completa e pronta para o usuário (texto, código ou confirmação real).

            FORMATO OBRIGATÓRIO: responda SOMENTE em JSON válido:
            {
              "pensamento": "o que entendeu e o próximo passo",
              "passos": [
                {"tool": "read_file|write_file|search|mcp_hub|git_push|final", "alvo": "caminho ou endpoint", "conteudo": "código completo ou resposta"}
              ]
            }
            Use "final" com a resposta completa quando não precisar editar arquivos.
        """.trimIndent()

        if (!OfflineResilienceAndLocalEngine.temInternetAtiva(context)) {
            val offline = OfflineResilienceAndLocalEngine.processarSolicitacaoOffline(context, cmd)
            onStreamPasso("OFFLINE", "Modo offline", offline.take(1600))
            return@withContext offline
        }
        onStreamPasso("PLAN", "Analisando tarefa...", cmd)
        val promptVivo = LivingAiBrainAndProactiveEngine.montarPromptSistemaVivo(context, systemPrompt)
        val respostaIa = FreeModels2026Router.gerarCodigoOuResposta(context, promptVivo, cmd)
        val planoJson = extrairJson(respostaIa)

        if (planoJson == null) {
            // fallback: encaminha para hub/neural quando não é plano de código local
            val hub = chamarHubNeural(cmd)
            /*
                NUNCA devolve o texto fixo de "provedores gratuitos de IA oscilaram"
                como resposta final do usuario. Esse texto e de FALHA de infraestrutura
                (todos os provedores livres falharam), nao e resposta da IA. So entra no
                caminho fixo se o hub neural tambem nao devolver conteudo — e nesse caso
                devolve uma mensagem honesta de indisponibilidade, nunca um texto generico
                disfarçado de resposta.
            */
            val out = hub ?: respostaIa.let { fix ->
                if (fix.contains("Os provedores gratuitos de IA oscilaram")) {
                    "A IA ainda nao conseguiu responder agora. A rede pode estar instavel — tente novamente em instantes. Se o problema persistir, configure uma chave gratuita via /key gemini|groq|openrouter|cerebras|mistral|huggingface <chave>."
                } else fix
            }
            val outLimpo = limparRespostaTerminal(out)
            onStreamPasso("AGENT", "Resposta", outLimpo.take(1600))
            return@withContext outLimpo
        }

        val pensamento = planoJson.optString("pensamento").trim()
        if (pensamento.isNotBlank()) onStreamPasso("THINK", "Pensamento", pensamento.take(400))

        val passos = planoJson.optJSONArray("passos") ?: JSONArray()
        val resumoFinal = StringBuilder()
        var respostaFinal: String? = null

        for (i in 0 until passos.length()) {
            val p = passos.optJSONObject(i) ?: continue
            val tool = p.optString("tool")
            val alvo = p.optString("alvo")
            val conteudo = p.optString("conteudo")

            if (beforeToolHooks.any { !it(tool, alvo) }) {
                onStreamPasso("HOOK", "Bloqueado por segurança", "$tool → $alvo")
                continue
            }

            var ok = true
            when (tool) {
                "read_file" -> {
                    val f = resolverNoWorkspace(alvo)
                    val txt = when {
                        f == null -> "Caminho bloqueado fora do workspace: $alvo"
                        f.exists() -> f.readText(Charsets.UTF_8)
                        else -> "Arquivo não encontrado: $alvo"
                    }
                    onStreamPasso("READ", alvo, txt.take(1200))
                    resumoFinal.appendLine(if (f == null) "⛔ Bloqueado: $alvo" else "📄 Lido: $alvo")
                }
                "write_file" -> {
                    val f = resolverNoWorkspace(alvo)
                    if (f == null) {
                        onStreamPasso("WRITE", "Bloqueado fora do workspace: $alvo", "")
                        resumoFinal.appendLine("⛔ Caminho bloqueado: $alvo")
                    } else {
                        criarCheckpointAntesDeEditar(alvo, "Antes de editar $alvo")
                        f.parentFile?.mkdirs()
                        f.writeText(conteudo, Charsets.UTF_8)
                        onStreamPasso("WRITE", "Salvo + Checkpoint: $alvo", conteudo.take(1200))
                        resumoFinal.appendLine("✅ Editado: $alvo")
                    }
                }
                "search" -> {
                    val hits = workspaceDir.walkTopDown().filter { it.isFile }.flatMap { file ->
                        file.readLines().mapIndexedNotNull { idx, line ->
                            if (line.contains(alvo, ignoreCase = true)) "${file.name}:${idx + 1}: ${line.trim()}" else null
                        }
                    }.take(20).joinToString("\n")
                    onStreamPasso("GREP", "Busca: $alvo", hits.ifEmpty { "Sem ocorrências." })
                    resumoFinal.appendLine(hits.ifEmpty { "Sem ocorrências para $alvo" })
                }
                "mcp_hub" -> {
                    val respMcp = chamarMcpRemotoNoHub(alvo, conteudo)
                    onStreamPasso("MCP", alvo, respMcp)
                    resumoFinal.appendLine("🔌 MCP ($alvo): $respMcp")
                }
                "git_push" -> {
                    val pushRes = GitHubApiDirectEngine.commitEPushArquivoReal(
                        context = context,
                        ownerRepo = "apolopanda500/copilot-ultra-3d-system",
                        caminhoNoRepo = alvo,
                        conteudoArquivo = conteudo,
                        mensagemCommit = "feat(copilot-ide): atualiza $alvo via agente mobile"
                    )
                    ok = pushRes.isSuccess
                    val msgPush = pushRes.getOrElse { it.message ?: "Erro" }
                    onStreamPasso("GIT", "Push → $alvo", msgPush)
                    resumoFinal.appendLine("🚀 $msgPush")
                }
                "final" -> {
                    onStreamPasso("DONE", "Concluído", conteudo.take(1600))
                    if (conteudo.isNotBlank()) respostaFinal = conteudo
                    resumoFinal.appendLine(conteudo)
                }
            }
            afterToolHooks.forEach { it(tool, alvo, ok) }
        }

        if (FreeModels2026Router.statusAtual.percentualUso >= 82) compactarContexto(onStreamPasso)
        val saidaFinal = respostaFinal?.takeIf { it.isNotBlank() }
            ?: resumoFinal.toString().trim().ifEmpty { pensamento.ifBlank { respostaIa } }
        limparRespostaTerminal(saidaFinal)
    }

    /** Remove rótulos técnicos e normaliza espaços da resposta exibida no terminal. */
    private fun limparRespostaTerminal(bruta: String): String {
        var t = bruta.replace("\r\n", "\n").trim()
        listOf("Resposta:", "resposta:", "Pensamento:", "pensamento:").firstOrNull { t.startsWith(it) }
            ?.let { t = t.removePrefix(it).trim() }
        t = t.replace(Regex("[ \t]+\n"), "\n")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
        return t
    }

    // =====================================================================
    // CLIMA REAL E DIAGNÓSTICO LOCAL — determinísticos, sem passar pelo LLM
    // =====================================================================

    private fun ehConsultaClima(low: String): Boolean {
        if (low.contains("clima") || low.contains("previsao") || low.contains("previsão") ||
            low.contains("temperatura") || low.contains("chuva") ||
            low.contains("como esta o tempo") || low.contains("como está o tempo")
        ) return true
        return low.contains("tempo") && (
            low.contains("hoje") || low.contains("agora") || low.contains("regiao") ||
            low.contains("região") || low.contains("cidade") || low.contains("vai fazer") ||
            low.contains("fazer")
        )
    }

    /** Coordenadas locais por cidade; padrão Rio de Janeiro (Campo Grande) conforme solicitado. */
    private fun coordenadasClima(low: String): Triple<String, Double, Double> = when {
        low.contains("campo grande") || low.contains("rio de janeiro") ||
            low.contains(" rj") || low.contains("rj ") || low.endsWith("rj") ->
            Triple("Rio de Janeiro · RJ", -22.90, -43.56)
        low.contains("sao paulo") || low.contains("são paulo") ||
            low.contains(" sp") || low.endsWith("sp") ->
            Triple("São Paulo · SP", -23.55, -46.63)
        low.contains("brasilia") || low.contains("brasília") ->
            Triple("Brasília · DF", -15.79, -47.88)
        low.contains("belo horizonte") || low.contains(" bh") ->
            Triple("Belo Horizonte · MG", -19.92, -43.94)
        else -> Triple("Rio de Janeiro · RJ", -22.90, -43.56)
    }

    private fun responderClima(low: String, onStream: (String, String, String) -> Unit): String {
        val (rotulo, lat, lon) = coordenadasClima(low)
        val r = try { com.seuprojeto.copilot.ClimaTempo.buscar(lat, lon) } catch (_: Exception) { null }
        val msg = if (r != null) {
            "Clima agora · $rotulo\n" + com.seuprojeto.copilot.ClimaTempo.dicaSaida(r)
        } else {
            "Não consegui consultar o clima agora ($rotulo). Verifique a conexão e tente novamente."
        }
        onStream("CLIMA", "Clima · $rotulo", msg)
        return msg
    }

    private fun ehDiagnosticoLocal(low: String): Boolean =
        low.contains("diagnostico") || low.contains("diagnóstico") ||
        low.contains("status do sistema") || low.contains("status do terminal") ||
        low.contains("status das apis") || low.contains("status da api") ||
        low.contains("apis gratis") || low.contains("apis grátis") || low.contains("api gratis") ||
        low.contains("saude do sistema") || low.contains("saúde do sistema")

    private fun diagnosticoLocal(onStream: (String, String, String) -> Unit): String {
        val sys = try { telemetriaSistema(onStream) } catch (e: Exception) { "Falha telemetria: ${e.message}" }
        val modelos = try { FreeModels2026Router.matrizSaudeGratuita(context) } catch (e: Exception) { "Falha modelos: ${e.message}" }
        val ps = try { PersistentTerminalDaemon.listarSubProcessosVivos() } catch (e: Exception) { "Falha /ps: ${e.message}" }
        val msg = buildString {
            appendLine("[DIAGNÓSTICO LOCAL — sem LLM]")
            appendLine()
            appendLine("[LOCAL] Sistema")
            appendLine(sys)
            appendLine()
            appendLine("[LOCAL] Modelos e APIs grátis")
            appendLine(modelos)
            appendLine()
            appendLine("[LOCAL] Processos")
            appendLine(ps)
        }.trim()
        onStream("DIAG", "Diagnóstico local", msg.take(1600))
        return msg
    }

    // =====================================================================
    // AÇÕES NATURAIS DETERMINÍSTICAS — menos digitação, mais execução real
    // =====================================================================

    /**
     * Divide frases compostas em ações independentes ("abrir X, operar Y").
     * Só divide quando TODOS os segmentos começam por um verbo de ação conhecido,
     * evitando quebrar descrições normais ("um app de notas, com calendário").
     */
    private fun dividirAcoesCompostas(texto: String): List<String> {
        val verbos = listOf(
            "abrir", "abre", "fechar", "feche", "operar", "opera", "ir para",
            "pesquisar", "pesquise", "mercado", "grafico", "gráfico", "timer",
            "temporizador", "alarme", "foto", "video", "vídeo", "audio", "áudio",
            "executar", "rodar", "tocar", "pausar", "ligar", "desligar", "status"
        )
        val regexVerbo = "(abrir|abre|fechar|feche|operar|opera|ir para|pesquisar|pesquise|mercado|gr[aá]fico|timer|temporizador|alarme|foto|v[ií]deo|[aá]udio|executar|rodar|tocar|pausar|ligar|desligar|status)\\b"
        val normalizado = texto.replace(
            Regex("(?i)\\s+e\\s+(?=$regexVerbo)"),
            ", "
        )
        val brutos = normalizado
            .split(Regex("\\s*[;,]\\s*|\\s+depois\\s+", RegexOption.IGNORE_CASE))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (brutos.size <= 1) return listOf(texto.trim())
        val todosAcao = brutos.all { seg -> verbos.any { seg.lowercase().startsWith(it) } }
        return if (todosAcao) brutos.take(4) else listOf(texto.trim())
    }

    private fun ehAcaoNaturalDeterministica(low: String): Boolean {        val intencaoMercado = low.contains("analise") || low.contains("análise") ||
            low.contains("cotacao") || low.contains("cotação") ||
            low.contains("preco") || low.contains("preço") ||
            low.contains("mercado") || low.contains("grafico") || low.contains("gráfico") ||
            low.contains("como esta") || low.contains("como está") ||
            low.contains("quanto esta") || low.contains("quanto está") ||
            low.contains("operar") || low.contains("setup") ||
            low.contains("sl/tp") || low.contains("tendencia") || low.contains("tendência")
        if (intencaoMercado && com.seuprojeto.copilot.MercadoFoco.simboloMencionado(low) != null) return true
        return low.contains("analise mercado") || low.contains("analisar mercado") || low.contains("analise o mercado") ||
            low.contains("analise o grafico") || low.contains("analise o gráfico") ||
            low.contains("como esta o btc") || low.contains("como está o btc") ||
            low.contains("preco do btc") || low.contains("preço do btc") ||
            low.contains("cotacao do btc") || low.contains("cotação do btc") || low.contains("btc agora") ||
            low.contains("desenhe tendencia") || low.contains("desenhe tendência") ||
            low.contains("trace tendencia") || low.contains("trace tendência") ||
            low.contains("arrastar cruz") || low.contains("mover cruz") || low.contains("crosshair") ||
            low.contains("cruz no grafico") || low.contains("cruz no gráfico") ||
            low.contains("sl/tp") || low.contains("sl tp") || low.contains("simule sl") || low.contains("simular sl") ||
            low.contains("vamos operar") || low.contains("quero operar") || low.contains("alvos curtos") || low.contains("operar btc")
    }

    private fun acaoNaturalDeterministica(
        cmd: String,
        low: String,
        onStream: (String, String, String) -> Unit
    ): String {
        when {
            low.contains("arrastar cruz") || low.contains("mover cruz") || low.contains("crosshair") ||
            low.contains("cruz no grafico") || low.contains("cruz no gráfico") -> {
                val ok = try { MiniChartView.mostrarCruzNoCentro() } catch (_: Exception) { false }
                val msg = if (ok) {
                    "Cruz ativada no centro do gráfico. Arraste o dedo para medir preço e tempo."
                } else {
                    "Abra a aba MERCADO e aguarde o gráfico carregar; a cruz será ativada lá."
                }
                onStream("CHART", "Crosshair", msg)
                return msg
            }
            low.contains("vamos operar") || low.contains("quero operar") || low.contains("alvos curtos") -> {
                val msg = analisarEMarcarMercado(onStream, com.seuprojeto.copilot.MercadoFoco.simboloMencionado(low))
                onStream("CHART", "Setup aplicado", msg)
                return msg
            }
            else -> {
                val mencionado = com.seuprojeto.copilot.MercadoFoco.simboloMencionado(low)
                if (mencionado != null) {
                    val pedeAnalise = low.contains("analise") || low.contains("análise") ||
                        low.contains("tendencia") || low.contains("tendência") ||
                        low.contains("setup") || low.contains("desenhe") || low.contains("trace")
                    if (pedeAnalise) {
                        val msg = analisarEMarcarMercado(onStream, mencionado)
                        onStream("CHART", "Análise aplicada", msg)
                        return msg
                    }
                    val q = try { MarketData.fetchQuotes(false, context)[mencionado] } catch (_: Exception) { null }
                    val msg = if (q != null) {
                        "$mencionado: ${fmtNum(q.preco)} (${fmtPct(q.variacaoPct)}). Cotação real carregada no app."
                    } else {
                        "Sem cotação de $mencionado neste instante. Abra a aba MERCADO para atualizar."
                    }
                    onStream("MERCADO", "$mencionado ao vivo", msg)
                    return msg
                }
                val msg = analisarEMarcarMercado(onStream)
                onStream("CHART", "Análise aplicada", msg)
                return msg
            }
        }
    }

    /** Lê o ativo/timeframe reais do app, analisa e desenha o setup — sem ordem real. */
    private fun analisarEMarcarMercado(
        onStream: (String, String, String) -> Unit,
        ativoOverride: String? = null
    ): String {
        val prefs = context.getSharedPreferences("copilot_setup_prefs", Context.MODE_PRIVATE)
        val ativo = ativoOverride?.trim()?.takeIf { it.isNotEmpty() }
            ?: com.seuprojeto.copilot.MercadoFoco.simboloAtual(context)
        val tf = prefs.getString("tf_ativo", "1d") ?: "1d"
        if (ativo.isBlank()) {
            val msg = "Nenhum ativo em foco ainda. Abra a aba MERCADO e selecione um ativo; eu leio os candles e desenho o setup automaticamente."
            onStream("MERCADO", "Defina o ativo", msg)
            return msg
        }
        val candles = try { MarketData.fetchCandles(ativo, tf, false, context = context) } catch (_: Exception) { null }
        if (candles != null && candles.close.size >= 5) {
            val closes = candles.close
            val ult = closes.last()
            val ref = closes[(closes.size - 6).coerceAtLeast(0)]
            val alta = ult >= ref
            val entrada = ult

            // SL/TP adaptados à volatilidade real (ATR aproximado de 14 candles).
            val janela = 14
            val highs = candles.high.takeLast(janela)
            val lows = candles.low.takeLast(janela)
            val atr = if (highs.size >= 5 && highs.size == lows.size) {
                highs.indices.map { (highs[it] - lows[it]).coerceAtLeast(0.0) }.average()
            } else 0.0
            val base = if (atr > 0.0 && atr / ult < 0.05) atr else ult * 0.003
            val sl = if (alta) entrada - base * 1.2 else entrada + base * 1.2
            val tp = if (alta) entrada + base * 2.0 else entrada - base * 2.0
            val idx1 = (closes.size - 20).coerceAtLeast(0)
            try {
                com.seuprojeto.copilot.ui.design.ChartScriptAndDrawingEngine.aplicarSetupNoGrafico(
                    rotuloTendencia = if (alta) "Tendência de alta" else "Tendência de baixa",
                    idx1 = idx1, p1 = closes[idx1],
                    idx2 = closes.lastIndex, p2 = closes.last(),
                    tipoOrdem = if (alta) "BUY" else "SELL",
                    entrada = entrada, sl = sl, tp = tp
                )
            } catch (_: Exception) {}
            val precoFmt: (Double) -> String = { com.seuprojeto.copilot.MercadoFoco.formatarPreco(it) }
            val msg = "$ativo $tf: último ${precoFmt(ult)} (${fmtPct(if (ref != 0.0) (ult - ref) / ref * 100.0 else 0.0)}), " +
                "tendência de ${if (alta) "alta" else "baixa"}. Setup desenhado no gráfico: " +
                "entrada ${precoFmt(entrada)} · SL ${precoFmt(sl)} · TP ${precoFmt(tp)}. " +
                "Distâncias calculadas pela volatilidade recente, sem ordem real."
            onStream("MERCADO", "Análise $ativo", msg)
            return msg
        }
        val q = try { MarketData.fetchQuotes(false, context)[ativo] } catch (_: Exception) { null }
        return if (q != null) {
            "$ativo: ${fmtNum(q.preco)} (${fmtPct(q.variacaoPct)}). Cotação real obtida; sem candles para desenhar setup ainda."
        } else {
            "Aguardando dados de $ativo na aba MERCADO. Nenhuma informação precisa ser digitada."
        }
    }

    /** Enfileira trabalho pesado no daemon (PID proprio, teto de 5 e timeout de 10 min). */
    private fun iniciarTarefaPesada(nomeTarefa: String, bloco: suspend (emitir: (String) -> Unit) -> Unit): String {
        val aba = PersistentTerminalDaemon.abaAtivaVinculada()
        val pid = try {
            PersistentTerminalDaemon.lancarSubProcessoVivo(context, aba, nomeTarefa, bloco)
        } catch (e: Exception) {
            return "Nao foi possivel iniciar '$nomeTarefa': ${e.message.orEmpty().take(160)}"
        }
        return if (pid > 0) {
            "Tarefa '$nomeTarefa' rodando em segundo plano (PID $pid · aba #$aba). Acompanhe com /ps e encerre com /kill $pid."
        } else {
            "Limite de ${PersistentTerminalDaemon.MAX_PROCESSOS} sub-processos atingido. Encerre um com /kill <pid> ou use /kill all."
        }
    }

    /** Sugestão proativa exibida ao abrir o Terminal: ativo real, MT5 e último evento. */
    fun sugestaoContextualTerminal(): String {
        val prefs = context.getSharedPreferences("copilot_setup_prefs", Context.MODE_PRIVATE)
        val ativo = com.seuprojeto.copilot.MercadoFoco.simboloAtual(context)
        val tf = prefs.getString("tf_ativo", "1d") ?: "1d"
        if (ativo.isBlank()) {
            return "Sugestão: analise mercado · defina o ativo em foco na aba MERCADO para uma leitura precisa."
        }
        val q = try { MarketData.fetchQuotes(false, context)[ativo] } catch (_: Exception) { null }
        val preco = q?.let { " · ${fmtNum(it.preco)} (${fmtPct(it.variacaoPct)})" } ?: ""
        val ultimo = try { CentralEventHub.listarPorFiltro(null, 1).firstOrNull() } catch (_: Exception) { null }
        val evento = ultimo?.let { " · último: ${it.titulo.take(44)}" } ?: ""
        return "Sugestão: analise mercado · $ativo $tf$preco · Plataforma ${statusMt5Compacto()}$evento"
    }

    private fun statusMt5Compacto(): String = try {
        val base = DynamicEndpointManager.getUrl(context).trimEnd('/')
        val req = okhttp3.Request.Builder().url("$base/mt5/status")
            .addHeader("x-token", DynamicEndpointManager.getToken(context)).get().build()
        okhttp3.OkHttpClient.Builder()
            .connectTimeout(3, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(4, java.util.concurrent.TimeUnit.SECONDS)
            .build().newCall(req).execute().use { res ->
                if (!res.isSuccessful) return "em espera"
                val json = JSONObject(res.body?.string().orEmpty().ifEmpty { "{}" })
                when {
                    json.optBoolean("emergency_stop", false) -> "pausado"
                    json.optInt("fila_mt5", 0) > 0 -> "fila ${json.optInt("fila_mt5", 0)}"
                    else -> "conectado"
                }
            }
    } catch (_: Exception) { "em espera" }

    private fun fmtNum(v: Double): String = String.format(java.util.Locale.US, "%,.2f", v)
    private fun fmtPct(v: Double): String = "${if (v >= 0) "+" else ""}${fmtNum(v)}%"

    private fun criarCheckpointAntesDeEditar(caminhoRelativo: String, descricao: String) {
        val alvo = resolverNoWorkspace(caminhoRelativo) ?: return
        val anterior = if (alvo.exists()) alvo.readText(Charsets.UTF_8) else ""
        val id = "ckpt_${System.currentTimeMillis()}"
        val obj = JSONObject().apply {
            put("id", id)
            put("caminho", caminhoRelativo)
            put("anterior", anterior)
            put("descricao", descricao)
        }
        File(checkpointsDir, "$id.json").writeText(obj.toString(), Charsets.UTF_8)
    }

    private fun restaurarUltimoCheckpoint(onStream: (String, String, String) -> Unit): String {
        val ultimo = checkpointsDir.listFiles()?.maxByOrNull { it.lastModified() }
            ?: return "Nenhum checkpoint disponível para restaurar."
        val json = JSONObject(ultimo.readText(Charsets.UTF_8))
        val caminho = json.getString("caminho")
        val anterior = json.getString("anterior")
        val alvo = resolverNoWorkspace(caminho)
            ?: return "Caminho do checkpoint bloqueado fora do workspace: $caminho"
        if (anterior.isEmpty()) alvo.delete() else alvo.writeText(anterior, Charsets.UTF_8)
        ultimo.delete()
        val msg = "Checkpoint restaurado: $caminho"
        onStream("UNDO", "Rollback Concluído", msg)
        return msg
    }

    /**
     * Entrada pública do /key para o Terminal: usa exatamente a mesma lógica
     * de salvamento de chaves do agente (sem streaming de passos).
     */
    fun configurarChaveDoTerminal(cmd: String): String = configurarChaveIaGratuita(cmd) { _, _, _ -> }

    private fun configurarChaveIaGratuita(cmd: String, onStream: (String, String, String) -> Unit): String {
        val parts = cmd.trim().split(Regex("\\s+"), limit = 3)
        val provider = parts.getOrNull(1)?.lowercase()?.trim().orEmpty()
        val raw = parts.getOrNull(2)?.trim().orEmpty()
        if (provider.isBlank() || provider == "status" || provider == "list") {
            val msg = FreeModels2026Router.matrizSaudeGratuita(context) +
                "\n\nUso: /key <gemini|groq|openrouter|cerebras|mistral|huggingface|github|github_classic|openai|anthropic|xai|opencode|cline|custom|limpar> <chave|valor>" +
                "\nOpcional: /key opencode CHAVE|https://endpoint/v1/chat/completions|modelo" +
                "\nSem chave: Pollinations zero-key continua ativo."
            onStream("KEY", "Chaves IA", msg)
            return msg
        }
        if (provider == "limpar" || provider == "reset") {
            context.getSharedPreferences("copilot_free_models_2026", Context.MODE_PRIVATE).edit()
                .remove("key_gemini").remove("key_groq").remove("key_openrouter").remove("key_cerebras")
                .remove("key_mistral").remove("key_huggingface").remove("key_github")
                .remove("key_openai").remove("key_anthropic").remove("key_xai")
                .remove("key_opencode").remove("key_cline").remove("key_custom")
                .remove("url_opencode").remove("model_opencode").remove("url_cline").remove("model_cline")
                .remove("url_custom").remove("model_custom")
                .putString("modelo_ativo_id", "pollinations/openai-coder")
                .putString("modelo_ativo_nome", "Pollinations Coder (Zero-Key)")
                .putBoolean("modo_zero_key_ativo", true)
                .apply()
            val msg = "Chaves opcionais removidas. Modo Zero-Key ativo."
            onStream("KEY", "Reset", msg)
            return msg
        }
        if (raw.isBlank()) {
            val msg = "Informe a chave: /key $provider <chave>"
            onStream("KEY", "Chave ausente", msg)
            return msg
        }
        val segs = raw.split("|")
        val key = segs.getOrNull(0)?.trim().orEmpty()
        val url = segs.getOrNull(1)?.trim().orEmpty()
        val model = segs.getOrNull(2)?.trim().orEmpty()
        when (provider) {
            "gemini", "google" -> FreeModels2026Router.salvarChavesOpcionaisGratuitas(context, geminiKey = key)
            "groq" -> FreeModels2026Router.salvarChavesOpcionaisGratuitas(context, groqKey = key)
            "openrouter", "or" -> FreeModels2026Router.salvarChavesOpcionaisGratuitas(context, openRouterKey = key)
            "cerebras" -> FreeModels2026Router.salvarChavesOpcionaisGratuitas(context, cerebrasKey = key)
            "huggingface", "hf" -> FreeModels2026Router.salvarChavesOpcionaisGratuitas(context, huggingfaceKey = key)
            "mistral" -> FreeModels2026Router.salvarChavesOpcionaisGratuitas(context, mistralKey = key)
            "github" -> FreeModels2026Router.salvarChavesOpcionaisGratuitas(context, githubToken = key)
            "openai" -> FreeModels2026Router.salvarChavesOpcionaisGratuitas(context, openaiKey = key)
            "anthropic", "claude" -> FreeModels2026Router.salvarChavesOpcionaisGratuitas(context, anthropicKey = key)
            "xai", "grok" -> FreeModels2026Router.salvarChavesOpcionaisGratuitas(context, xaiKey = key)
            "opencode" -> FreeModels2026Router.salvarChavesOpcionaisGratuitas(context, opencodeKey = key, opencodeUrl = url, opencodeModel = model)
            "cline" -> FreeModels2026Router.salvarChavesOpcionaisGratuitas(context, clineKey = key, clineUrl = url, clineModel = model)
            "custom" -> FreeModels2026Router.salvarChavesOpcionaisGratuitas(context, customKey = key, customUrl = url, customModel = model)
            else -> {
                val msg = "Provedor desconhecido: $provider. Use gemini|groq|openrouter|cerebras|mistral|huggingface|github|github_classic|openai|anthropic|xai|opencode|cline|custom|limpar."
                onStream("KEY", "Provedor inválido", msg)
                return msg
            }
        }
        val masked = if (key.length <= 8) "****" else key.take(4) + "..." + key.takeLast(4)
        val msg = "Chave $provider configurada ($masked). Valor não exibido em log."
        onStream("KEY", "Chave configurada", "Provedor $provider configurado.")
        return msg
    }

    private fun gerenciarModelosGratuitos(onStream: (String, String, String) -> Unit): String {
        val st = FreeModels2026Router.statusAtual
        val saude = FreeModels2026Router.matrizSaudeGratuita(context)
        val info = "Modelo: ${st.modeloAtivo}\nContexto: ${st.percentualUso}% (${st.tokensUsados}/${st.limiteContexto})\n\n$saude\n\nConfigurar chave: /key <gemini|groq|openrouter|cerebras|mistral> <chave>"
        onStream("MODELS", "Roteador Gratuito 2026", info)
        return info
    }

    private fun inspecionarServidoresMcp(onStream: (String, String, String) -> Unit): String {
        val resp = chamarMcpRemotoNoHub("/health", "")
        val texto = "MCP Local: [read_file, write_file, search, checkpoint, git_push]\nMCP Hub: $resp"
        onStream("MCP", "Ferramentas MCP", texto)
        return texto
    }

    private fun atualizarRegrasProjeto(novaRegra: String, onStream: (String, String, String) -> Unit): String {
        if (novaRegra.isBlank()) {
            val atual = if (rulesFile.exists()) rulesFile.readText() else "Nenhuma regra definida. Use: /rules <instrucao>"
            onStream("RULES", ".copilotrules", atual)
            return atual
        }
        rulesFile.appendText("\n- $novaRegra", Charsets.UTF_8)
        onStream("RULES", "Regra Adicionada", novaRegra)
        return "Regra salva: $novaRegra"
    }

    private suspend fun sincronizarModelos(onStream: (String, String, String) -> Unit): String {
        return try {
            val modelos = com.seuprojeto.copilot.automation.engine.DynamicLiveModelsRegistry.sincronizarModelosAoVivo(context, forcar = true)
            val msg = "Catálogo vivo sincronizado: ${modelos.size} modelo(s) descobertos.\n" +
                modelos.take(12).joinToString("\n") { "• ${it.nomeExibicao}${if (it.isGratuito) " [free]" else ""}" }
            onStream("MODELS", "Sync ao vivo", msg)
            msg
        } catch (e: Exception) { "Falha sync: ${e.message}" }
    }

    private fun alternarTema(onStream: (String, String, String) -> Unit): String {
        val tema = com.seuprojeto.copilot.automation.engine.DailyAutoUpdaterAndHardwareMonitor.alternarTemaTerminal(context)
        val msg = "Tema: ${tema.nome}"
        onStream("THEME", "Terminal", msg)
        return msg
    }

    private fun telemetriaSistema(onStream: (String, String, String) -> Unit): String {
        val hw = com.seuprojeto.copilot.automation.engine.DailyAutoUpdaterAndHardwareMonitor.lerTelemetriaHardwareCompacta(context)
        val bat = com.seuprojeto.copilot.automation.engine.NotificationAndBatteryOptimizer.gerarRelatorioRealBateriaDiaADia(context)
        val st = FreeModels2026Router.statusAtual
        val msg = "$hw\n$bat\nModelo: ${st.modeloAtivo} · Contexto: ${st.percentualUso}%"
        onStream("SYS", "Telemetria", msg)
        return msg
    }

    private fun executarComandoGrafico(cmd: String, onStream: (String, String, String) -> Unit): String {
        val low = cmd.lowercase()
        val closes = com.seuprojeto.copilot.ui.design.ChartScriptAndDrawingEngine.ultimosCloses
        if (low.startsWith("/script")) {
            val spec = cmd.removePrefix("/script").trim().ifEmpty { "ema 21" }
            val msg = when {
                spec.startsWith("url ", true) || spec.startsWith("http://", true) || spec.startsWith("https://", true) -> {
                    val url = spec.removePrefix("url").removePrefix("URL").trim()
                    com.seuprojeto.copilot.ui.design.ChartScriptAndDrawingEngine.importarScriptDeUrl(url, closes)
                }
                spec.startsWith("file ", true) || spec.startsWith("arquivo ", true) || spec.startsWith("path ", true) -> {
                    val path = spec.substringAfter(" ").trim()
                    com.seuprojeto.copilot.ui.design.ChartScriptAndDrawingEngine.importarScriptDeArquivo(path, closes)
                }
                else -> com.seuprojeto.copilot.ui.design.ChartScriptAndDrawingEngine.importarEAplicarScript("Script ${spec.take(24)}", spec, closes)
            }
            onStream("CHART", "Script aplicado", msg)
            return msg
        }
        if (low.contains("limpar") && (low.contains("gráfico") || low.contains("grafico") || low.contains("desenho"))) {
            com.seuprojeto.copilot.ui.design.ChartScriptAndDrawingEngine.limparTodosDesenhosESimulacoes()
            onStream("CHART", "Gráfico limpo", "Desenhos e simulações removidos.")
            return "Gráfico limpo."
        }
        if (closes.size >= 5) {
            val ult = closes.last()
            val prev = closes[(closes.size - 6).coerceAtLeast(0)]
            val buy = ult >= prev
            val entrada = ult
            val sl = if (buy) ult * 0.997 else ult * 1.003
            val tp = if (buy) ult * 1.006 else ult * 0.994
            val idx1 = (closes.size - 20).coerceAtLeast(0)
            val idx2 = closes.lastIndex
            com.seuprojeto.copilot.ui.design.ChartScriptAndDrawingEngine.aplicarSetupNoGrafico(
                rotuloTendencia = if (buy) "Tendência de alta" else "Tendência de baixa",
                idx1 = idx1, p1 = closes[idx1],
                idx2 = idx2, p2 = closes[idx2],
                tipoOrdem = if (buy) "BUY" else "SELL",
                entrada = entrada, sl = sl, tp = tp
            )
            val msg = "Setup ${if (buy) "BUY" else "SELL"} simulado no gráfico (entrada ${"%.2f".format(entrada)}, SL ${"%.2f".format(sl)}, TP ${"%.2f".format(tp)}). Sem ordem real."
            onStream("CHART", "Setup aplicado", msg)
            return msg
        }
        val msg = "Sem candles suficientes para traçar setup. Abra a aba Mercado e aguarde carregar o ativo."
        onStream("CHART", "Gráfico", msg)
        return msg
    }

    private fun compactarContexto(onStream: (String, String, String) -> Unit): String {
        FreeModels2026Router.resetarContextoSessao()
        val msg = "Contexto compactado (0% usado)."
        onStream("COMPACT", "Memória Otimizada", msg)
        return msg
    }

    /** Resolve caminho dentro de copilot_workspace; null se canonicalPath escapar (anti path-traversal de IA). */
    private fun resolverNoWorkspace(caminhoRel: String): File? {
        val limpo = caminhoRel.trim().trimStart('/').replace('\\', '/')
        if (limpo.isEmpty()) return null
        val alvo = File(workspaceDir, limpo)
        val raizCanon = workspaceDir.canonicalPath
        val alvoCanon = runCatching { alvo.canonicalPath }.getOrNull() ?: return null
        return if (alvoCanon.startsWith(raizCanon + File.separator)) alvo else null
    }

    private suspend fun executarPushRapido(cmd: String, onStream: (String, String, String) -> Unit): String {
        val partes = cmd.split(" ", limit = 3)
        val arquivo = partes.getOrNull(1) ?: return "Uso: /push caminho/arquivo \"mensagem\""
        val msgCommit = partes.getOrNull(2)?.trim('"') ?: "update: $arquivo via Copilot Mobile"
        val f = resolverNoWorkspace(arquivo) ?: return "Caminho bloqueado fora do workspace: $arquivo"
        if (!f.exists()) return "Arquivo não encontrado no workspace: $arquivo"
        val res = GitHubApiDirectEngine.commitEPushArquivoReal(
            context, "apolopanda500/copilot-ultra-3d-system", arquivo, f.readText(Charsets.UTF_8), msgCommit
        )
        val out = res.getOrElse { it.message ?: "Erro no push" }
        onStream("GIT", "Commit & Push", out)
        return out
    }

    private fun chamarHubNeural(cmd: String): String? {
        var connRef: HttpURLConnection? = null
        return try {
            val base = UnifiedEcosystemRouter.URL_HUB_PRODUCAO.trimEnd('/')
            val json = JSONObject().apply {
                put("instrucao", cmd)
                put("mensagem", cmd)
                put("canal", "copilot_agent_android")
                put("usuario", "celular")
            }
            val conn = (URL("$base/neural/executar").openConnection() as HttpURLConnection).apply {
                connectTimeout = 10000
                readTimeout = 35000
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }.also { connRef = it }
            conn.outputStream.use { it.write(json.toString().toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode in 200..299) {
                val raw = conn.inputStream.bufferedReader().use { it.readText() }
                try { JSONObject(raw).optString("resposta", raw).ifBlank { raw } } catch (_: Exception) { raw }
            } else null
        } catch (_: Exception) { null } finally { runCatching { connRef?.disconnect() } }
    }

    private fun chamarMcpRemotoNoHub(path: String, payloadJson: String): String {
        var connRef: HttpURLConnection? = null
        return try {
            val base = UnifiedEcosystemRouter.URL_HUB_PRODUCAO.trimEnd('/')
            val rota = if (path.startsWith("/")) path else "/$path"
            val conn = (URL("$base$rota").openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 8000
                requestMethod = if (payloadJson.isBlank()) "GET" else "POST"
                if (payloadJson.isNotBlank()) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
            }.also { connRef = it }
            if (payloadJson.isNotBlank()) conn.outputStream.use { it.write(payloadJson.toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode in 200..299) conn.inputStream.bufferedReader().use { it.readText() }.take(800)
            else "HTTP ${conn.responseCode}"
        } catch (e: Exception) { "Offline (${e.message})" } finally { runCatching { connRef?.disconnect() } }
    }

    private fun extrairJson(raw: String): JSONObject? {
        val i = raw.indexOf('{')
        val f = raw.lastIndexOf('}')
        if (i < 0 || f <= i) return null
        return try { JSONObject(raw.substring(i, f + 1)) } catch (_: Exception) { null }
    }
}
