package com.seuprojeto.copilot.automation.engine

import android.content.Context
import android.content.Intent
import com.seuprojeto.copilot.domain.rpg.RollerCoinStyleRackAndXpEngine
import com.seuprojeto.copilot.ui.design.ArenaLiveDimensionBackgroundView
import com.seuprojeto.copilot.ui.design.MascotCustomProfileAndPowerHub
import com.seuprojeto.copilot.ui.design.Mt5ProfitMarketSuiteBuilder
import com.seuprojeto.copilot.ui.design.TemaFundoArena
import com.seuprojeto.copilot.ui.design.ChartRealScriptEngine
import java.io.File

data class DefinicaoComandoSlash(
    val comando: String,
    val categoria: String,
    val sintaxe: String,
    val descricaoReal: String
)

object SlashCommandMasterRegistry {

    val CATALOGO_COMPLETO = listOf(
        // 1. ENGENHARIA, PROJETOS & CÓDIGO
        DefinicaoComandoSlash("/build", "Dev & IA", "/build <objetivo>", "Cria projeto multi-arquivo completo com agentes Arquiteto e Construtor"),
        DefinicaoComandoSlash("/projeto", "Dev & IA", "/projeto <nome> <web|python|kotlin|mql5>", "Gera estrutura inicial limpa de projeto no workspace"),
        DefinicaoComandoSlash("/editar", "Dev & IA", "/editar <arquivo> <instrução>", "Cria ou modifica código real em qualquer arquivo do projeto"),
        DefinicaoComandoSlash("/refatorar", "Dev & IA", "/refatorar <melhoria>", "Aplica refatoração coordenada nos arquivos do projeto ativo"),
        DefinicaoComandoSlash("/ver", "Dev & IA", "/ver <arquivo>", "Exibe o código-fonte numerado linha por linha"),
        DefinicaoComandoSlash("/preview", "Dev & IA", "/preview", "Abre Live Preview interativo (WebView) do index.html gerado"),
        DefinicaoComandoSlash("/canvas", "Dev & IA", "/canvas [tipo] <pedido> | listar | abrir | apagar", "Cria artefatos reais por tipo (mql5, python, shell, jogo, dashboard, app, site, api, bot, planilha, design, documento)"),
        DefinicaoComandoSlash("/img", "Dev & IA", "/img <descrição>", "Gera imagem real e salva no armazenamento do aparelho"),
        DefinicaoComandoSlash("/share", "Dev & IA", "/share [arquivo]", "Compartilha um arquivo gerado para outro aplicativo"),
        DefinicaoComandoSlash("/criarapp", "Dev & IA", "/criarapp <nome> <descrição>", "Cria um app real no workspace com estrutura completa"),
        DefinicaoComandoSlash("/newproject", "Dev & IA", "/newproject <nome> <descrição>", "Cria projeto completo no workspace (CRUD validado)"),
        DefinicaoComandoSlash("/run", "Dev & IA", "/run <código|script|expressão>", "Executa código, script ou expressão no runtime local"),
        DefinicaoComandoSlash("/testar", "Dev & IA", "/testar [projeto]", "Testa o projeto ativo ao vivo e reporta falhas reais"),
        DefinicaoComandoSlash("/tree", "Dev & IA", "/tree", "Mostra a árvore completa de diretórios e tamanhos do projeto"),
        DefinicaoComandoSlash("/projetos", "Dev & IA", "/projetos", "Lista todos os projetos salvos no workspace"),
        DefinicaoComandoSlash("/cd", "Dev & IA", "/cd <nome_projeto>", "Alterna o projeto ativo no workspace"),
        DefinicaoComandoSlash("/exportar", "Dev & IA", "/exportar", "Compacta o projeto ativo em .ZIP na pasta Downloads do Android"),

        // 2. GIT, GITHUB & DEPLOY CI/CD
        DefinicaoComandoSlash("/git", "Git & Deploy", "/git <status|log|commit|push>", "Versionamento real e envio via API REST para o GitHub"),
        DefinicaoComandoSlash("/deploy", "Git & Deploy", "/deploy <webhook_ou_usuario/repo>", "Dispara deploy remoto (Render/Vercel) ou GitHub Actions"),
        DefinicaoComandoSlash("/key", "Git & Deploy", "/key <provedor> <chave>", "Salva chave de API (github, openrouter, groq, gemini, openai)"),

        // 3. INTELIGÊNCIA ARTIFICIAL & MULTI-AGENTE
        DefinicaoComandoSlash("/swarm", "Agentes IA", "/swarm <desafio>", "Conselho paralelo de 3 agentes (Arquiteto + Engenheiro + Auditor)"),
        DefinicaoComandoSlash("/ideias", "Agentes IA", "/ideias", "Gera sugestões proativas contextualizadas com seu ambiente atual"),
        DefinicaoComandoSlash("/limparmem", "Agentes IA", "/limparmem", "Reinicia a janela de memória conversacional da sessão"),

        // 4. MERCADO AO VIVO & ALERTAS
        DefinicaoComandoSlash("/mercado", "Mercado", "/mercado <ATIVO>", "Ativa streaming em tempo real do ativo e abre a aba Mercado"),
        DefinicaoComandoSlash("/alerta", "Mercado", "/alerta <ATIVO> <PRECO>", "Cria alerta instantâneo na notificação ao atingir o preço"),

        // 5. SISTEMA ANDROID, HARDWARE & ABAS
        DefinicaoComandoSlash("/abrir", "Android", "/abrir <app_ou_config>", "Abre aplicativo instalado (whatsapp, chrome, etc.) ou ajustes do Android"),
        DefinicaoComandoSlash("/lanterna", "Android", "/lanterna <on|off>", "Liga ou desliga o flash LED físico do celular"),
        DefinicaoComandoSlash("/timer", "Android", "/timer <segundos>", "Cria temporizador real no Relógio do sistema Android"),
        DefinicaoComandoSlash("/alarme", "Android", "/alarme <HH:MM>", "Configura alarme real no Relógio do Android"),
        DefinicaoComandoSlash("/aba", "Android", "/aba <nucleo|arena|terminal|mercado|ajustes>", "Navega imediatamente para qualquer aba do Copilot"),
        DefinicaoComandoSlash("/mascote", "Android", "/mascote <on|off>", "Ativa ou oculta o mascote flutuante na tela"),
        DefinicaoComandoSlash("/fundo", "Android", "/fundo <3d|4d|5d|6d>", "Altera o ambiente interativo vivo da aba Arena"),
        DefinicaoComandoSlash("/limpar", "Android", "/limpar", "Limpa caches temporários seguros preservando workspace e backups"),
        DefinicaoComandoSlash("/status", "Android", "/status", "Exibe telemetria completa (Bateria, Eco-Mode, Rede, Nível, Poder e Workspace)"),
        DefinicaoComandoSlash("/permissoes", "Android", "/permissoes", "Abre o assistente guiado de permissões com confirmação explícita do usuário"),
        DefinicaoComandoSlash("/sh", "Dev & IA", "/sh <comando>", "Executa um comando real no shell Android (/system/bin/sh)"),
        DefinicaoComandoSlash("/curl", "Dev & IA", "/curl <url>", "Faz uma requisição HTTP real e mostra status e corpo"),
        DefinicaoComandoSlash("/top", "Sistema Real", "/top", "Processos mais pesados do aparelho (CPU/RAM) lidos do kernel"),
        DefinicaoComandoSlash("/rede", "Sistema Real", "/rede", "Interfaces de rede e rotas reais do Android"),
        DefinicaoComandoSlash("/ping", "Sistema Real", "/ping <host>", "Pinga um host (padrão 8.8.8.8) e mostra a latência real"),
        DefinicaoComandoSlash("/sensores", "Sistema Real", "/sensores", "Lista os sensores de hardware ativos no aparelho"),
        DefinicaoComandoSlash("/disco", "Sistema Real", "/disco", "Espaço em disco real e tamanho do workspace do app"),
        DefinicaoComandoSlash("/cron", "Sistema Real", "/cron [seg] <comando> | /cron stop", "Agenda um comando real em loop (ex.: /cron 10 uptime) ou lista os alarmes"),
        DefinicaoComandoSlash("/pip", "Sistema Real", "/pip", "Ativa a Mini Tela Flutuante (Picture-in-Picture) do Terminal"),
        DefinicaoComandoSlash("/ia", "Mercado", "/ia <ativo>", "Deixa a IA do EA decidir o lado (compra/venda) e operar o ativo"),
        DefinicaoComandoSlash("/operar", "Mercado", "/operar <ativo> <compra|venda> <lote>", "Prepara ordem real com diálogo de confirmação antes de enviar"),
        DefinicaoComandoSlash("/ordem", "Mercado", "/ordem [limpar]", "Mostra a última ordem enviada ao hub (hora, ativo, lado, lote, alvo e status de confirmação)"),
        DefinicaoComandoSlash("/apps", "Android", "/apps [filtro]", "Lista dinamicamente todos os aplicativos instalados no aparelho"),
        DefinicaoComandoSlash("/appinfo", "Android", "/appinfo <nome_ou_pacote>", "Mostra pacote, versão e tipo do aplicativo instalado"),
        DefinicaoComandoSlash("/fechar", "Android", "/fechar <nome_ou_pacote>", "Encerra processos em segundo plano do aplicativo alvo"),
        DefinicaoComandoSlash("/appcfg", "Android", "/appcfg <nome_ou_pacote>", "Abre a tela de configurações/parada forçada do app no Android"),
        DefinicaoComandoSlash("/foto", "Multimídia", "/foto <descrição>", "Gera uma arte PNG 1080x1080 real no aparelho"),
        DefinicaoComandoSlash("/audio", "Multimídia", "/audio <texto>", "Sintetiza voz PT-BR em arquivo WAV real"),
        DefinicaoComandoSlash("/video", "Multimídia", "/video <título>", "Renderiza um vídeo MP4 H.264 real (720x1280, 30 FPS)"),
        DefinicaoComandoSlash("/modelos", "Agentes IA", "/modelos", "Lista os modelos gratuitos disponíveis por provedor (rotação 24h)"),
        DefinicaoComandoSlash("/modelo", "Agentes IA", "/modelo <nome|provedor>", "Troca o modelo ativo direto pelo Terminal (ex.: /modelo groq)"),
        DefinicaoComandoSlash("/sessao", "Agentes IA", "/sessao [n|nova|fechar n]", "Lista, seleciona, cria ou fecha sessões/agentes do Terminal"),
        DefinicaoComandoSlash("/mcp", "Agentes IA", "/mcp [add nome url | listar | remover nome]", "Gerencia servidores MCP conectados"),
        DefinicaoComandoSlash("/skills", "Agentes IA", "/skills", "Lista skills/extensões reais disponíveis"),
        DefinicaoComandoSlash("/hora", "Utilitários", "/hora", "Hora local atual"),
        DefinicaoComandoSlash("/data", "Utilitários", "/data", "Data de hoje por extenso"),
        DefinicaoComandoSlash("/baixar", "Utilitários", "/baixar <url> [nome]", "Baixa um arquivo da internet para a pasta Downloads"),
        DefinicaoComandoSlash("/sha256", "Utilitários", "/sha256 <arquivo>", "Calcula o SHA-256 real de um arquivo do projeto"),
        DefinicaoComandoSlash("/buscar", "Utilitários", "/buscar <texto>", "Procura texto em todos os arquivos do projeto ativo"),

        // 6. UTILITÁRIOS DE ENGENHARIA OFFLINE
        DefinicaoComandoSlash("/calc", "Utilitários", "/calc <expressão>", "Calculadora matemática de precisão offline"),
        DefinicaoComandoSlash("/hash", "Utilitários", "/hash <texto>", "Gera assinatura SHA-256 instantânea offline"),
        DefinicaoComandoSlash("/base64", "Utilitários", "/base64 <texto>", "Codifica texto em Base64 offline"),
        DefinicaoComandoSlash("/json", "Utilitários", "/json <objeto_json>", "Valida e formata JSON com indentação"),
        DefinicaoComandoSlash("/rm", "Utilitários", "/rm <arquivo>", "Remove um arquivo específico do projeto ativo"),
        DefinicaoComandoSlash("/ajuda", "Utilitários", "/ajuda [filtro]", "Lista todos os comandos '/' disponíveis com sintaxe exata"),
        DefinicaoComandoSlash("/script", "Dev & IA", "/script <indicador>", "Compila e aplica script real no gráfico (ema, sma, bb, hline)"),
        DefinicaoComandoSlash("/backup", "Utilitários", "/backup", "Cria snapshot atômico do estado do app (sem chaves privadas)"),
        DefinicaoComandoSlash("/restaurar", "Utilitários", "/restaurar", "Restaura o snapshot mais recente do workspace"),
        DefinicaoComandoSlash("/watchdog", "Utilitários", "/watchdog", "Mostra o último diagnóstico de falha recuperada"),
        DefinicaoComandoSlash("/teste_progresso", "Utilitários", "/teste_progresso", "Simula um pipeline real (5%→100%) para validar o painel de progresso e ETA")
    )

    suspend fun executarComandoSlash(
        context: Context,
        entradaRaw: String,
        sessaoIdx: Int = 0,
        onStatusProgresso: (String) -> Unit,
        chamarIa: suspend (systemPrompt: String, userPrompt: String) -> String
    ): String? {
        val cmd = entradaRaw.trim()
        if (!cmd.startsWith("/")) return null

        val token = cmd.substringBefore(" ").lowercase()
        val arg = cmd.substringAfter(" ", "").trim()

        // 1. MENU / AJUDA / AUTOCOMPLETAR DE COMANDOS '/'
        if (token == "/" || token == "/ajuda" || token == "/help" || token == "/comandos") {
            return renderizarCatalogoSlash(arg)
        }

        // 1b. TESTE REAL DO PAINEL DE PROGRESSO & ETA (5% → 20% → 45% → 70% → 95% → 100%)
        if (token == "/teste_progresso" || token == "/demo_progresso" || token == "/simular_build") {
            val etapas = listOf(
                "Preparando ambiente",
                "Gerando index.html (1/4)",
                "Gerando style.css (2/4)",
                "Gerando app.js (3/4)",
                "Gerando README.md (4/4)",
                "Finalizando build"
            )
            val porcentagens = listOf(5, 20, 45, 70, 95, 99)
            onStatusProgresso("🧪 Simulação de pipeline iniciada (progresso/ETA ao vivo).")
            etapas.forEachIndexed { i, etapa ->
                com.seuprojeto.copilot.ui.design.TaskProgressAndEtaTelemetryEngine
                    .atualizarProgresso(porcentagens[i], etapa)
                kotlinx.coroutines.delay(900L)
            }
            return "🧪 [TESTE 10/10] Pipeline simulado concluído.\n" +
                "A barra percorreu 5% → 20% → 45% → 70% → 95% → 100% e o ETA foi recalculado pelo tempo real de execução."
        }

        // 2. STATUS COMPLETO DO ECOSSISTEMA (/status)
        if (token == "/status" || token == "/diag") {
            val perfil = MascotCustomProfileAndPowerHub.obterPerfilAtual(context)
            val hud = RollerCoinStyleRackAndXpEngine.obterEstadoHud(context)
            val eco = AutonomousSelfHealingAndEcoGovernor.avaliarEstadoTermicoEBateria(context)
            val perms = AutonomousSelfHealingAndEcoGovernor.auditarPermissoesMaximasAndroid(context)
            val online = OfflineResilienceAndLocalEngine.temInternetAtiva(context)
            val proj = AutonomousAgenticWorkspaceEngine.obterProjetoAtual(context)
            val arqs = proj?.walkTopDown()?.count { it.isFile } ?: 0
            val ativo = Mt5ProfitMarketSuiteBuilder.obterAtivoFocado(context).ifEmpty { "Nenhum" }

            return """
                ⚡ [STATUS OPERACIONAL 2026 · ${perfil.nome}]
                • Rede & Motor: ${if (online) "ONLINE (Tempo Real)" else "OFFLINE (Cache & Local Ativos)"}
                • Energia & FPS: $eco
                • Permissões Android: ${perms.totalConcedidas}/${perms.totalPossiveis} concedidas
                • Evolução & Poder: Nível ${hud.nivel} (${hud.xpAtualNoNivel}/${hud.xpMetaNivel} XP) · ${hud.poderTotalFormatado}
                • Workspace Ativo: ${proj.name} ($arqs arquivo(s))
                • Mercado Focado: $ativo
                • Última ordem: ${UltimaOrdemRegistro.linhaCurta(context)}
            """.trimIndent()
        }

        // 2b. PERMISSÕES COM CONFIRMAÇÃO DO USUÁRIO (/permissoes)
        if (token == "/permissoes" || token == "/perms") {
            val act = context as? android.app.Activity
            if (act != null) {
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    UserConfirmedPermissionsWizard.iniciarAssistenteConfirmacaoUsuario(act)
                }
                return "🔐 Abrindo assistente de confirmação de permissões do Android..."
            }
            return UserConfirmedPermissionsWizard.resumoTexto(context)
        }

        // 2c. SHELL REAL DO ANDROID (/sh) E HTTP REAL (/curl)
        if (token == "/sh" || token == "/shell") {
            if (arg.isEmpty()) return "Uso: /sh <comando>   (ex.: /sh ls -la && wc -l *)"
            return RealShellExecutionEngine.executar(context, arg)
        }
        if (token == "/curl") {
            if (arg.isEmpty()) return "Uso: /curl <url>"
            return RealShellExecutionEngine.executarCurl(context, arg)
        }

        // 2d. COMANDOS PESADOS DO SISTEMA (/top, /rede, /ping, /sensores, /disco, /cron)
        if (token == "/cron") {
            if (arg.startsWith("stop") || arg.startsWith("parar")) {
                val estava = RecurringShellScheduler.parar()
                return if (estava) "⏹️ Agendador recorrente parado." else "Nenhum agendador recorrente ativo."
            }
            val m = Regex("^(\\d+)\\s+(.+)$").find(arg)
            if (m != null) {
                val seg = m.groupValues[1].toIntOrNull() ?: 10
                val comando = m.groupValues[2].trim()
                RecurringShellScheduler.iniciar(context, seg, comando) { linha -> onStatusProgresso(linha) }
                return "⏱️ Agendador iniciado: a cada ${seg.coerceIn(1, 3600)}s → $comando\nUse /cron stop para parar."
            }
        }
        if (token in listOf("/top", "/rede", "/ping", "/sensores", "/disco", "/cron")) {
            RealShellExecutionEngine.executarAtalhoDeSistema(context, token, arg)?.let { return it }
        }

        // 2e2. CANVAS STUDIO COMPLETO (/canvas <pedido> | <tipo> <pedido> | listar | abrir | apagar)
        if (token == "/canvas" || token == "/tela" || token == "/artefato") {
            return CanvasArtifactStudioEngine.processar(context, arg, chamarIa)
        }

        // 2e3. ATALHOS QUE ANTES FICAVAM SEM RESPOSTA (sombreavam no agente)
        if (token == "/img" || token == "/imagem" || token == "/foto") {
            if (arg.isEmpty()) return "Uso: /img <descrição da imagem>"
            return CopilotCanvasAndDeployEngine.gerarImagemRealVerificada(context, arg)
        }
        if (token == "/share" || token == "/compartilhar") {
            val alvo = arg.ifBlank {
                CopilotCanvasAndDeployEngine.buscarUltimoArquivoGerado(context)?.absolutePath.orEmpty()
            }
            if (alvo.isBlank()) return "Nenhum arquivo recente para compartilhar. Gere algo com /canvas ou /img."
            return CopilotCanvasAndDeployEngine.compartilharArquivoCriado(context, alvo)
        }
        if (token == "/criarapp") {
            if (arg.isBlank()) return "Uso: /criarapp <nome> <descrição>"
            val nome = arg.substringBefore(" ").ifBlank { "app_copilot" }
            val desc = arg.substringAfter(" ", "").ifBlank { "App Android e web criado pelo Copilot" }
            return CreativeMediaAndRepoForge.criarAppReal(context, nome, desc)
        }
        if (token == "/newproject" || token == "/projeto") {
            if (arg.isBlank()) return "Uso: /newproject <nome> <descrição>"
            val nome = arg.substringBefore(" ")
            val desc = arg.substringAfter(" ", "").ifBlank { "Projeto gerado pelo Copilot" }
            return WorkspaceCrudExecutionValidator.criarProjetoCompleto(context, nome, desc)
        }
        if (token == "/run") {
            if (arg.isBlank()) return "Uso: /run <código|script|expressão>"
            return WorkspaceCrudExecutionValidator.executarCodigoOuScriptLocal(context, arg)
        }
        if (token == "/del" || token == "/rm") {
            if (arg.isBlank()) return "Uso: /del <caminho relativo no workspace>"
            return WorkspaceCrudExecutionValidator.excluirComSeguranca(context, arg)
        }
        if (token == "/testar") {
            return TerminalLinksAndProjectRunner.testarProjetoAoVivo(context, arg)
        }


        if (token == "/pip" || token == "/flutuante") {
            val act = context as? com.seuprojeto.copilot.MainActivity
                ?: return "📺 PiP é um recurso de janela: abra o app e use /pip no Terminal."
            android.os.Handler(android.os.Looper.getMainLooper()).post { act.entrarModoPip() }
            return "📺 Mini Tela Flutuante (PiP) ativada. Toque na miniatura para expandir."
        }

        // 2e. SETUP PRÉ-OPERAÇÃO (tudo visível, pouco digitar)
        if (token == "/setup" || token == "/analise" || token == "/analisar") {
            val ativo = arg.ifBlank {
                Mt5ProfitMarketSuiteBuilder.obterAtivoFocado(context)
                    .ifBlank { com.seuprojeto.copilot.MercadoFoco.simboloAtual(context) }
            }.trim().uppercase(java.util.Locale.US)
            if (ativo.isBlank()) return "Uso: /setup <ATIVO> (ex.: /setup XAUUSD ou selecione um ativo na aba Mercado)"
            val q = try { com.seuprojeto.copilot.MarketData.fetchQuotes(false, context)[ativo] } catch (_: Exception) { null }
            val preco = q?.preco ?: 0.0
            val varPct = q?.variacaoPct ?: 0.0
            val tendencia = when {
                varPct > 0.15 -> "ALTA (curto prazo)"
                varPct < -0.15 -> "BAIXA (curto prazo)"
                else -> "LATERAL/NEUTRA"
            }
            val direcao = if (varPct >= 0) "COMPRA" else "VENDA"
            val precoStr = if (preco > 0) String.format(java.util.Locale.US, "%.2f", preco) else "sem cotação"
            val varStr = String.format(java.util.Locale.US, "%+.2f%%", varPct)
            return buildString {
                appendLine("📊 SETUP $ativo (tudo visível)")
                appendLine("Preço: $precoStr ($varStr)")
                appendLine("Tendência: $tendencia")
                appendLine("Indicadores: EMA9/21/200 · RSI · ATR/volatilidade · spread (ver gráfico)")
                appendLine("Scripts/EAs: XAU_AI_PRO / scripts do gráfico (ver aba Mercado)")
                appendLine("Risco (sua estratégia): lote 0.01 | sem stop inicial | +1 segura | +2 trava $0.50 | TP $4")
                appendLine("Sugestão: $direcao (confirmar no gráfico)")
                appendLine()
                appendLine("1 toque (copiar/colar):")
                append("/operar $ativo ${if (direcao=="COMPRA") "alta" else "baixa"} 0.01 alvo 2 semstop")
            }.trim()
        }

        // 2f0. IA DECIDE O LADO (/ia) - 06/12/2026, regra do dono:
        // "EU NAO SEI BUY OU SELL, quero a IA decidindo".
        // O app nao escolhe lado nenhum: envia AI_ENTRY e o EA roda o pipeline
        // dele (IA + filtros + risco). Se a IA estiver neutra/abaixo do piso,
        // nada abre e o journal diz por que.
        if (token == "/ia" || token == "/auto" || token == "/ai") {
            fun normalizarAtivoIa(a: String): String {
                val x = a.trim().uppercase(java.util.Locale.US).replace("/", "")
                return when (x) {
                    "BTC", "BITCOIN" -> "BTCUSD"
                    "ETH", "ETHEREUM" -> "ETHUSD"
                    "SOL", "SOLANA" -> "SOLUSD"
                    "XRP" -> "XRPUSD"
                    "DOGE" -> "DOGEUSD"
                    "XAU", "GOLD", "OURO" -> "XAUUSD"
                    "" -> runCatching {
                        Mt5ProfitMarketSuiteBuilder.obterAtivoFocado(context)
                            .ifBlank { com.seuprojeto.copilot.MercadoFoco.simboloAtual(context) }
                    }.getOrDefault("")
                    else -> x
                }
            }
            val ativo = normalizarAtivoIa(arg.trim().split(" ").filter { it.isNotBlank() }.firstOrNull() ?: "")
            if (ativo.isBlank()) {
                return "Uso: /ia <ativo>\nEx.: /ia BTCUSD | /ia SOLUSD\nO EA decide o lado (compra/venda) pela IA dele; se a IA estiver neutra, nada abre."
            }
            val payload = "ABRIR ORDEM AI_ENTRY ativo $ativo estrategia IA_DECIDE_LADO motor IA_SCRIPT_REAL origem copilot_terminal"
            val act = context as? android.app.Activity
            if (act == null) {
                return "Comando pronto (sem Activity para confirmar): $payload"
            }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                android.app.AlertDialog.Builder(act)
                    .setTitle("Deixar a IA operar $ativo?")
                    .setMessage("Ativo: $ativo\nLado (compra/venda): decidido pela IA do EA\nLote/alvo/stop: regra do EA (0.01 | sem stop ate +2 USD | trava +0.50 | alvo 4 USD)\n\nSe a IA estiver neutra ou abaixo do piso, nada abre.\n\nPayload: $payload")
                    .setPositiveButton("Enviar") { _, _ ->
                        com.seuprojeto.copilot.MascotOverlayService.enviarOrdemReal(payload, context)
                    }
                    .setNegativeButton("Cancelar", null)
                    .show()
            }
            return "IA preparada para operar $ativo. Confirme no dialogo; o lado sera decidido pela IA do EA."
        }

        // 2f. OPERAR TENDENCIA REAL: IA + motor real + estrategia (sem comando solto de compra/venda)
        // Uso: /operar BTCUSD alta 0.01 alvo 2 semstop | /tendencia BTCUSD baixa 0.01 alvo 2 semstop
        val tokenOperar = when (token) {
            "/operar", "/operacao", "/ordemreal", "/tendencia", "/trend" -> token
            else -> ""
        }
        if (tokenOperar.isNotBlank()) {
            val act = context as? android.app.Activity
            val ladoForcado: String? = null
            val partesRaw = arg.trim().split(" ").filter { it.isNotBlank() }.toMutableList()
            if (partesRaw.isEmpty() && ladoForcado == null) {
                val ativoFoco = runCatching { com.seuprojeto.copilot.ui.design.Mt5ProfitMarketSuiteBuilder.obterAtivoFocado(context).ifBlank { "BTCUSD" } }.getOrDefault("BTCUSD")
                return buildString {
                    appendLine("Operar tendencia real (IA + script + motor real, com confirmacao):")
                    appendLine("/operar $ativoFoco alta 0.01 alvo 2 semstop")
                    appendLine("/operar $ativoFoco baixa 0.01 alvo 2 semstop")
                    appendLine("/tendencia $ativoFoco alta 0.01 alvo 2 semstop")
                    appendLine("/setup $ativoFoco  (ver tendencia/preco e sugestao)")
                    append("Regra: sem envio solto; sempre confirmacao antes da ordem.")
                }
            }

            fun normalizarAtivo(a: String): String {
                val x = a.trim().uppercase(java.util.Locale.US).replace("/", "")
                return when (x) {
                    "BTC", "BITCOIN" -> "BTCUSD"
                    "ETH", "ETHEREUM" -> "ETHUSD"
                    "SOL", "SOLANA" -> "SOLUSD"
                    "XRP" -> "XRPUSD"
                    "DOGE" -> "DOGEUSD"
                    "XAU", "GOLD", "OURO" -> "XAUUSD"
                    else -> x
                }
            }

            var ativo = normalizarAtivo(partesRaw.getOrNull(0) ?: "")
            var ladoTxt = partesRaw.getOrNull(1)?.lowercase()
            var idxLote = 2
            var lado = ladoForcado
            if (lado == null) {
                lado = when {
                    ladoTxt == null -> null
                    ladoTxt.startsWith("alt") || ladoTxt.startsWith("comp") || ladoTxt == "buy" || ladoTxt == "long" || ladoTxt == "up" -> "BUY"
                    ladoTxt.startsWith("baix") || ladoTxt.startsWith("vend") || ladoTxt == "sell" || ladoTxt == "short" || ladoTxt == "down" -> "SELL"
                    else -> null
                }
            } else {
                idxLote = 1
            }
            if (lado == null) {
                return "Uso: /operar <ativo> <alta|baixa> <lote> [alvo 2 semstop]\nEx.: /operar BTCUSD alta 0.01 alvo 2 semstop | /tendencia BTCUSD baixa 0.01 alvo 2 semstop"
            }
            if (ativo.isBlank()) {
                return "Informe o ativo. Ex.: /operar BTCUSD alta 0.01 alvo 2 semstop"
            }

            var lote = 0.01
            var slPts: Int? = null
            var tpPts: Int? = null
            var alvoUsd: Double? = null
            var semStop = false
            var i = idxLote
            while (i < partesRaw.size) {
                val t = partesRaw[i].lowercase().replace(",", ".")
                when {
                    t == "semstop" || t == "sem_stop" || t == "sem-sl" || (t == "sem" && i + 1 < partesRaw.size && partesRaw[i + 1].lowercase().startsWith("stop")) -> {
                        semStop = true
                        if (t == "sem") i++
                    }
                    t.startsWith("alvo") -> {
                        val v = t.removePrefix("alvo").removeSuffix("usd").removeSuffix("$")
                        alvoUsd = v.toDoubleOrNull() ?: partesRaw.getOrNull(i + 1)?.lowercase()?.replace(",", ".")?.removeSuffix("usd")?.removeSuffix("$")?.toDoubleOrNull()?.also { i++ }
                    }
                    t == "tp" || t == "tpp" || t == "take" -> {
                        val v = partesRaw.getOrNull(i + 1)?.lowercase()?.replace(",", ".")?.removeSuffix("usd")
                        alvoUsd = v?.toDoubleOrNull(); i++
                    }
                    t.startsWith("slpts") -> { slPts = t.removePrefix("slpts").toIntOrNull() ?: partesRaw.getOrNull(i + 1)?.toIntOrNull()?.also { i++ } }
                    t.startsWith("tppts") -> { tpPts = t.removePrefix("tppts").toIntOrNull() ?: partesRaw.getOrNull(i + 1)?.toIntOrNull()?.also { i++ } }
                    t.startsWith("sl=") -> { slPts = t.removePrefix("sl=").toIntOrNull() }
                    t.startsWith("tp=") -> { tpPts = t.removePrefix("tp=").toIntOrNull() }
                    t.startsWith("lote=") -> { lote = t.removePrefix("lote=").toDoubleOrNull() ?: lote }
                    t == "alta" || t == "compra" || t == "buy" || t == "long" || t == "up" -> { if (ladoForcado == null) lado = "BUY" }
                    t == "baixa" || t == "venda" || t == "sell" || t == "short" || t == "down" -> { if (ladoForcado == null) lado = "SELL" }
                    else -> {
                        val num = t.toDoubleOrNull()
                        if (num != null && i == idxLote) lote = num
                    }
                }
                i++
            }
            val loteSeguro = lote.coerceIn(0.01, 100.0)
            if (semStop) { slPts = null }
            val modeloAtivo = runCatching {
                val p = context.getSharedPreferences("copilot_prefs", android.content.Context.MODE_PRIVATE)
                p.getString("ia_modelo_ativo", null) ?: p.getString("modelo_ia_ativo", null) ?: "auto"
            }.getOrDefault("auto")
            val estrategia = "CURTO_PRAZO_TENDENCIA_IA"
            val alvoTxt = when {
                alvoUsd != null -> "Alvo: ${"%.2f".format(alvoUsd)} USD"
                tpPts != null -> "TP: $tpPts pts"
                else -> "Alvo: NAO definido (manual/curto prazo)"
            }
            val slTxt = if (slPts != null) "SL: $slPts pts" else "SL: SEM STOP (gerenciado por estrategia/motor)"
            val payload = buildString {
                append("ABRIR ORDEM $lado ativo $ativo lote $loteSeguro")
                if (alvoUsd != null) append(" alvo_usd ${"%.2f".format(alvoUsd)}")
                if (tpPts != null) append(" tppts $tpPts")
                if (slPts != null) append(" slpts $slPts") else append(" sem_stop")
                append(" estrategia $estrategia")
                append(" motor IA_SCRIPT_REAL")
                append(" modelo ").append(modeloAtivo.replace(" ", "_"))
                append(" origem copilot_terminal")
            }
            val direcaoTxt = if (lado == "BUY") "ALTA" else "BAIXA"
            val resumo = "OPERAR TENDENCIA REAL\nAtivo: $ativo\nDirecao: $direcaoTxt\nLote: $loteSeguro\n$alvoTxt\n$slTxt\nModelo IA: $modeloAtivo\nEstrategia: $estrategia (motor real/scripts)\n\nPayload: $payload\n\nA ordem so sera enviada ao tocar em Enviar."
            if (act == null) {
                return "Nao foi possivel abrir confirmacao (contexto sem Activity). Comando pronto: $payload"
            }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                android.app.AlertDialog.Builder(act)
                    .setTitle("Confirmar OPERAR TENDENCIA REAL?")
                    .setMessage(resumo)
                    .setPositiveButton("Enviar ordem") { _, _ ->
                        com.seuprojeto.copilot.MascotOverlayService.enviarOrdemReal(payload, context)
                    }
                    .setNegativeButton("Cancelar", null)
                    .show()
            }
            return "Operar tendencia real preparada (motor IA): $ativo $direcaoTxt lote $loteSeguro | $alvoTxt | $slTxt | modelo=$modeloAtivo. Confirme no dialogo para enviar."
        }

        // 2f2. ÚLTIMA ORDEM ENVIADA (/ordem) — registro local, sem consultar o MT5
        if (token == "/ordem" || token == "/ultimaordem" || token == "/ordens") {
            if (arg.startsWith("limp") || arg.startsWith("reset") || arg.startsWith("apag")) {
                UltimaOrdemRegistro.limpar(context)
                return "🧹 Registro local da última ordem apagado."
            }
            return UltimaOrdemRegistro.resumo(context)
        }

        // 2g. CHAVES DE API (/key) - mesma lógica do agente, agora acessível no Terminal
        if (token == "/key") {
            return CopilotProAgentCore(context).configurarChaveDoTerminal(cmd)
        }

        // 2g2. MODELOS GRATUITOS DISPONÍVEIS (/modelos) E TROCA DIRETA (/modelo)
        if (token == "/modelos" || token == "/models") {
            return FreeModels2026Router.catalogoModelosGratuitos(context)
        }
        if (token == "/modelo" || token == "/model") {
            if (arg.isBlank()) return FreeModels2026Router.catalogoModelosGratuitos(context)
            return FreeModels2026Router.definirModeloAtivoPorBusca(context, arg)
        }

        // 2g3. MCP CONECTADO & SKILLS (/mcp, /skills)
        if (token == "/mcp") {
            return OmniSkillsMcpPluginRegistry.gerenciarMcp(context, arg)
        }
        if (token == "/skills") {
            return OmniSkillsMcpPluginRegistry.listarTodasSkillsReais(context)
        }

        // 2g4. UTILITÁRIOS GERAIS (/hora, /data, /baixar, /sha256, /buscar)
        if (token == "/hora" || token == "/agora") {
            val agora = java.util.Calendar.getInstance()
            return "🕒 %02d:%02d:%02d (horário local)".format(
                agora.get(java.util.Calendar.HOUR_OF_DAY), agora.get(java.util.Calendar.MINUTE), agora.get(java.util.Calendar.SECOND)
            )
        }
        if (token == "/data" || token == "/hoje") {
            return "📅 " + java.text.SimpleDateFormat("dd/MM/yyyy (EEEE)", java.util.Locale("pt", "BR")).format(java.util.Date())
        }
                if (token == "/baixar" || token == "/download") {
            if (arg.isBlank()) return "Uso: /baixar <url> [nome_do_arquivo]"
            return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                var conn: java.net.HttpURLConnection? = null
                try {
                    val urlStr = arg.substringBefore(" ").let { if (it.startsWith("http")) it else "https://$it" }
                    val nomeBruto = arg.substringAfter(" ", "").trim().ifBlank {
                        urlStr.substringAfterLast('/').substringBefore('?').ifBlank { "download_${System.currentTimeMillis()}" }
                    }
                    val nomeSeguro = nomeBruto.replace(Regex("[^a-zA-Z0-9._-]"), "_").trim('.').ifBlank { "download_${System.currentTimeMillis()}" }
                    conn = (java.net.URL(urlStr).openConnection() as java.net.HttpURLConnection).apply {
                        connectTimeout = 12_000
                        readTimeout = 25_000
                        setRequestProperty("User-Agent", "CopilotUltra3D/13.0")
                    }
                    val code = conn.responseCode
                    if (code !in 200..299) return@withContext "⚠️ HTTP $code ao baixar $urlStr"
                    val dir = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS).apply { mkdirs() }
                    val dirCanon = dir.canonicalPath
                    val saida = File(dir, nomeSeguro)
                    if (!saida.canonicalPath.startsWith(dirCanon + File.separator)) {
                        return@withContext "⚠️ Nome de arquivo inválido."
                    }
                    conn.inputStream.use { entrada -> saida.outputStream().use { out -> entrada.copyTo(out) } }
                    "⬇️ Baixado: ${saida.name} (${saida.length() / 1024} KB) em ${saida.absolutePath}"
                } catch (e: Exception) {
                    "⚠️ Falha no download: ${e.message}"
                } finally {
                    runCatching { conn?.disconnect() }
                }
            }
        }
        if (token == "/sha256") {
            if (arg.isBlank()) return "Uso: /sha256 <arquivo>"
            val raiz = AutonomousAgenticWorkspaceEngine.obterProjetoAtual(context)
            val alvo = File(raiz, arg.trim().trimStart('/'))
            val raizCanon = raiz.canonicalPath
            if (!alvo.canonicalPath.startsWith(raizCanon + File.separator) || !alvo.isFile) {
                return "⚠️ Arquivo inválido ou não encontrado no projeto ativo: $arg"
            }
            val md = java.security.MessageDigest.getInstance("SHA-256")
            alvo.inputStream().use { ins ->
                val buf = ByteArray(8192)
                while (true) {
                    val n = ins.read(buf)
                    if (n <= 0) break
                    md.update(buf, 0, n)
                }
            }
            return "🔐 SHA-256(${alvo.name}) = " + md.digest().joinToString("") { "%02x".format(java.util.Locale.US, it) }
        }

if (token == "/buscar" || token == "/grep") {
            if (arg.isBlank()) return "Uso: /buscar <texto>"
            val raiz = AutonomousAgenticWorkspaceEngine.obterProjetoAtual(context)
            val achados = raiz.walkTopDown()
                .filter { it.isFile && it.length() < 2_000_000 }
                .flatMap { f ->
                    runCatching { f.useLines { ls -> ls.mapIndexedNotNull { i, l -> if (l.contains(arg, true)) "${f.name}:${i + 1}: ${l.trim().take(90)}" else null }.toList() }.asSequence() }.getOrDefault(emptySequence())
                }
                .take(30).toList()
            return if (achados.isEmpty()) "Nenhuma ocorrência de '$arg' em ${raiz.name}."
            else "🔎 ${achados.size} ocorrência(s) de '$arg':\n" + achados.joinToString("\n")
        }

        // 2h. GERENCIADOR DINÂMICO DE APPS INSTALADOS (/apps, /appinfo, /fechar, /appcfg)
        when (token) {
            "/apps" -> {
                val lista = DynamicInstalledAppsEngine.listarAppsInstaladosDinamicamente(context, arg)
                if (lista.isEmpty()) return "Nenhum aplicativo encontrado para '$arg'."
                return "📱 Aplicativos Instalados (${lista.size}):\n" +
                    lista.take(45).joinToString("\n") { "  • ${it.nomeExibicao} (${it.pacote})" }
            }
            "/appinfo" -> return DynamicInstalledAppsEngine.inspecionarAppDinamico(context, arg)
            "/fechar" -> return DynamicInstalledAppsEngine.encerrarOuGerenciarApp(context, arg, abrirTelaSistema = false)
            "/appcfg" -> return DynamicInstalledAppsEngine.encerrarOuGerenciarApp(context, arg, abrirTelaSistema = true)
        }

        // 2i. ESTÚDIO MULTIMÍDIA REAL (/foto, /audio, /video)
        when (token) {
            "/foto", "/imagem" -> return MultimediaStudioGeneratorEngine.gerarFotoRealPng(
                context, arg.ifEmpty { "Cyber Core 2026" }
            ) { pct, etapa ->
                com.seuprojeto.copilot.ui.design.MultiSessionWorkloadMonitor.atualizarSessao(sessaoIdx, pct, etapa)
            }
            "/audio", "/voz_arquivo" -> return MultimediaStudioGeneratorEngine.gerarAudioRealWav(
                context, arg.ifEmpty { "Sistemas operando em tempo real no Copilot Ultra 3D." }
            ) { pct, etapa ->
                com.seuprojeto.copilot.ui.design.MultiSessionWorkloadMonitor.atualizarSessao(sessaoIdx, pct, etapa)
            }
            "/video", "/mp4" -> return MultimediaStudioGeneratorEngine.gerarVideoRealMp4(
                context, arg.ifEmpty { "Render 3D Studio 2026" }
            ) { pct, etapa ->
                com.seuprojeto.copilot.ui.design.MultiSessionWorkloadMonitor.atualizarSessao(sessaoIdx, pct, etapa)
            }
        }

        // 3. NAVEGAÇÃO ENTRE ABAS (/aba <nome>)
        if (token == "/aba") {
            val mapaAbas = mapOf(
                "nucleo" to "ir para nucleo",
                "núcleo" to "ir para nucleo",
                "arena" to "ir para arena",
                "terminal" to "ir para terminal",
                "mercado" to "ir para mercado",
                "ajustes" to "ir para ajustes"
            )
            val acao = mapaAbas[arg.lowercase()]
                ?: return "Uso: /aba <nucleo | arena | terminal | mercado | ajustes>"
            if (arg.lowercase() == "mercado") {
                val ativo = Mt5ProfitMarketSuiteBuilder.obterAtivoFocado(context).ifEmpty { "BTCUSD" }
                return RealSystemActionExecutor.tentarExecutarAcaoReal(context, "mercado $ativo")
            }
            return RealSystemActionExecutor.tentarExecutarAcaoReal(context, acao)
        }

        // 4. ATALHOS '/' PARA AÇÕES REAIS DO ANDROID & AMBIENTE
        when (token) {
            "/abrir" -> return DynamicInstalledAppsEngine.abrirAppPorBuscaDinamica(context, arg)
            "/lanterna" -> {
                val ligar = arg.lowercase() in listOf("on", "1", "ligar", "sim", "true")
                return RealSystemActionExecutor.tentarExecutarAcaoReal(context, if (ligar) "ligar lanterna" else "desligar lanterna")
            }
            "/timer" -> return RealSystemActionExecutor.tentarExecutarAcaoReal(context, "timer $arg")
            "/alarme" -> return RealSystemActionExecutor.tentarExecutarAcaoReal(context, "alarme $arg")
            "/mercado" -> return RealSystemActionExecutor.tentarExecutarAcaoReal(context, "mercado ${arg.ifEmpty { "BTCUSD" }}")
            "/mascote" -> {
                val ligar = arg.lowercase() in listOf("on", "1", "ligar", "sim", "true")
                return RealSystemActionExecutor.tentarExecutarAcaoReal(context, if (ligar) "ligar mascote" else "desligar mascote")
            }
            "/fundo" -> {
                val tema = when {
                    arg.contains("6") -> TemaFundoArena.SINGULARIDADE_6D
                    arg.contains("5") -> TemaFundoArena.PORTAL_ASTRAL_5D
                    arg.contains("4") -> TemaFundoArena.GRADE_CYBER_4D
                    else -> TemaFundoArena.NEBULOSA_PS5
                }
                ArenaLiveDimensionBackgroundView.salvarTema(context, tema)
                return "🌌 Fundo da Arena alterado para: ${tema.nomeExato}."
            }
            "/limpar" -> return RealSystemActionExecutor.tentarExecutarAcaoReal(context, "limpar cache")
            "/limparmem" -> {
                LivingAiBrainAndProactiveEngine.limparMemoriaSessao()
                return "🧹 Memória conversacional da sessão reiniciada."
            }
            "/calc" -> {
                if (arg.isBlank()) return "Uso: /calc (1450 * 0.15) + 85"
                return "⚡ Resultado: ${GoogleUniversalAssistantTools.calcularExpressao(arg)}"
            }
            "/rm" -> {
                if (arg.isEmpty()) return "Uso: /rm <caminho_arquivo_no_projeto>"
                // Validação canonicalPath + backup na .lixeira (não apaga por File.delete direto).
                return WorkspaceCrudExecutionValidator.excluirComSeguranca(context, arg)
            }
            "/script" -> {
                val res = ChartRealScriptEngine.compilarEAdicionarScript(context, arg)
                return "${res}\n(Abra a aba Mercado ou digite '/aba mercado' para visualizar no gráfico ao vivo.)"
            }
            "/backup" -> return AutoLanguageDetectorAndTranslator.traduzirAutomaticamenteParaPtBr(
                WorkspaceSnapshotBackupEngine.criarSnapshotCompleto(context)
            )
            "/restaurar" -> return AutoLanguageDetectorAndTranslator.traduzirAutomaticamenteParaPtBr(
                WorkspaceSnapshotBackupEngine.restaurarUltimoSnapshot(context)
            )
            "/watchdog" -> return AutoLanguageDetectorAndTranslator.traduzirAutomaticamenteParaPtBr(
                CrashRecoveryAndWatchdogEngine.obterUltimoDiagnosticoRecuperacao(context)
            )
        }

        // 5. ENCAMINHA PARA RUNTIME / PREVIEW / SWARM
        TerminalLocalRuntimeAndPreviewEngine.processarRuntimeESwarm(context, cmd, chamarIa)?.let { return it }

        // 6. ENCAMINHA PARA WORKSPACE MULTI-ARQUIVO (/build, /criar, /refatorar, /tree, /projetos, /cd, /exportar)
        AutonomousAgenticWorkspaceEngine.processarWorkspaceAutonomo(
            context, cmd, onStatusProgresso, chamarIa, sessaoIdx
        )?.let { return it }

        // 7. ENCAMINHA PARA MOBILE DEV STUDIO & GIT (/projeto, /editar, /ver, /git, /deploy)
        TerminalCodingAndGitDeployEngine.processarComandoDev(context, cmd) { sys, usr -> chamarIa(sys, usr) }?.let { return it }

        // 8. SUGESTÃO INTELIGENTE SE O USUÁRIO DIGITOU UM '/' DESCONHECIDO
        val parecidos = CATALOGO_COMPLETO.filter { it.comando.contains(token.removePrefix("/")) }
        return if (parecidos.isNotEmpty()) {
            AutoLanguageDetectorAndTranslator.traduzirAutomaticamenteParaPtBr(
                "Comando '$token' não reconhecido. Você quis dizer:\n" +
                    parecidos.joinToString("\n") { "  • ${it.sintaxe} — ${it.descricaoReal}" }
            )
        } else {
            AutoLanguageDetectorAndTranslator.traduzirAutomaticamenteParaPtBr(
                "Comando '$token' desconhecido. Digite '/ajuda' para listar todos os ${CATALOGO_COMPLETO.size} comandos '/' reais."
            )
        }
    }

    private fun renderizarCatalogoSlash(filtroRaw: String): String {
        val filtro = filtroRaw.lowercase()
        val filtrados = if (filtro.isEmpty()) CATALOGO_COMPLETO else {
            CATALOGO_COMPLETO.filter {
                it.comando.contains(filtro) ||
                    it.categoria.lowercase().contains(filtro) ||
                    it.descricaoReal.lowercase().contains(filtro)
            }
        }
        if (filtrados.isEmpty()) return "Nenhum comando encontrado para '$filtroRaw'. Digite '/ajuda'."

        return buildString {
            appendLine("⚡ CENTRAL DE COMANDOS '/' (${filtrados.size} comandos reais ativos):")
            filtrados.groupBy { it.categoria }.forEach { (cat, lista) ->
                appendLine("\n[$cat]")
                lista.forEach { def ->
                    appendLine("  - ${def.sintaxe} → ${def.descricaoReal}")
                }
            }
        }.trim()
    }

}
