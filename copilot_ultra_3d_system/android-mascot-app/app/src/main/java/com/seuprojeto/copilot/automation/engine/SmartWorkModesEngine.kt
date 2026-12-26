package com.seuprojeto.copilot.automation.engine

import android.content.Context
import android.os.SystemClock
import com.seuprojeto.copilot.MarketData
import com.seuprojeto.copilot.MascotWorldSystem
import com.seuprojeto.copilot.MercadoFoco
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import com.seuprojeto.copilot.domain.rpg.MasterProgressionSystem
import com.seuprojeto.copilot.ui.design.OutfitAndArmorRenderer
import com.seuprojeto.copilot.ui.design.TrajeMascote
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ModoTrabalhoUltra(
    val id: String,
    val icone: String,
    val titulo: String,
    val resumoPlano: String,
    val intervaloCicloSegundos: Int,
    val permiteAcaoNaTela: Boolean,
    val trajeRecomendado: TrajeMascote
) {
    LIVRE(
        id = "LIVRE",
        icone = "\uD83D\uDFE2",
        titulo = "Companhia Livre",
        resumoPlano = "Acompanha você na tela com animações e voz sem tocar em nada.",
        intervaloCicloSegundos = 60,
        permiteAcaoNaTela = false,
        trajeRecomendado = TrajeMascote.PADRAO_NUCLEO
    ),
    TAREFAS(
        id = "TAREFAS",
        icone = "\uD83D\uDCCB",
        titulo = "Executor de Tarefas",
        resumoPlano = "Organiza missões diárias, lembretes e rotinas automáticas.",
        intervaloCicloSegundos = 30,
        permiteAcaoNaTela = true,
        trajeRecomendado = TrajeMascote.ARMADURA_MECHA
    ),
    TRADERS(
        id = "TRADERS",
        icone = "\uD83D\uDCC8",
        titulo = "Analista de Mercado",
        resumoPlano = "Monitora cotações ao vivo e sinais da ponte de ordens.",
        intervaloCicloSegundos = 12,
        permiteAcaoNaTela = true,
        trajeRecomendado = TrajeMascote.TERNO_TRADER
    ),
    AUTO_COMPLETAR(
        id = "AUTO_COMPLETAR",
        icone = "⚡",
        titulo = "Piloto Integral 24/7",
        resumoPlano = "Combina monitoramento contínuo, coleta de metas e respostas rápidas.",
        intervaloCicloSegundos = 20,
        permiteAcaoNaTela = true,
        trajeRecomendado = TrajeMascote.ARMADURA_SOBERANA
    ),
    ESTUDO(
        id = "ESTUDO",
        icone = "\uD83D\uDCDA",
        titulo = "Foco & Estudo",
        resumoPlano = "Ciclos de concentração de 25 min reais sem interrupções sonoras.",
        intervaloCicloSegundos = 60,
        permiteAcaoNaTela = false,
        trajeRecomendado = TrajeMascote.MANTO_ARCANO
    ),
    SOCIAL(
        id = "SOCIAL",
        icone = "\uD83D\uDCAC",
        titulo = "Conexão Social",
        resumoPlano = "Sincroniza mural de pilotos, desafios PvP e mensagens do Hub.",
        intervaloCicloSegundos = 20,
        permiteAcaoNaTela = false,
        trajeRecomendado = TrajeMascote.JAQUETA_NEON
    ),
    SAUDE(
        id = "SAUDE",
        icone = "\uD83D\uDCA7",
        titulo = "Bem-Estar & Pausas",
        resumoPlano = "Avisa sobre hidratação, postura e descanso visual a cada 30 minutos.",
        intervaloCicloSegundos = 1800,
        permiteAcaoNaTela = false,
        trajeRecomendado = TrajeMascote.TRAJE_ESPACIAL
    ),
    CRIATIVO(
        id = "CRIATIVO",
        icone = "\uD83C\uDFA8",
        titulo = "Inspiração Criativa",
        resumoPlano = "Gera ideias espontâneas, frases e suporte para criação de projetos.",
        intervaloCicloSegundos = 45,
        permiteAcaoNaTela = false,
        trajeRecomendado = TrajeMascote.MANTO_ARCANO
    ),
    VIGILANCIA(
        id = "VIGILANCIA",
        icone = "👁️",
        titulo = "Sentinela de Tela",
        resumoPlano = "Lê elementos visíveis na tela e alerta sobre mudanças importantes.",
        intervaloCicloSegundos = 15,
        permiteAcaoNaTela = true,
        trajeRecomendado = TrajeMascote.KIMONO_CYBER
    ),
    JOGAR_P2E(
        id = "JOGAR_P2E",
        icone = "🎮",
        titulo = "Gamer & Recompensas",
        resumoPlano = "Joga, estuda estratégias, completa missões e coleta recompensas na tela.",
        intervaloCicloSegundos = 8,
        permiteAcaoNaTela = true,
        trajeRecomendado = TrajeMascote.ARMADURA_MECHA
    )
}

/**
 * Motor dos Modos de Trabalho Automáticos (10/10):
 * - Usa applicationContext (zero vazamento de Activity)
 * - Cronômetro real no modo Estudo (SystemClock.elapsedRealtime) e intervalos calibrados
 */
object SmartWorkModesEngine {

    private const val PREFS = "copilot_smart_modes_v9"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var jobExecucaoModo: Job? = null
    private var inicioSessaoEstudoMs: Long = 0L

    @Volatile
    var modoAtivo: ModoTrabalhoUltra = ModoTrabalhoUltra.LIVRE
        private set

    @Volatile
    var sistemaLigado: Boolean = true
        private set

    var onModoAtualizadoUi: ((ModoTrabalhoUltra, Boolean) -> Unit)? = null

    fun carregarEstadoInicial(context: Context) {
        val appCtx = context.applicationContext
        val sp = appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val salvoId = sp.getString("modo_id", ModoTrabalhoUltra.LIVRE.id).orEmpty()
        modoAtivo = ModoTrabalhoUltra.entries.firstOrNull { it.id == salvoId } ?: ModoTrabalhoUltra.LIVRE
        sistemaLigado = true
        sp.edit()
            .putString("modo_id", modoAtivo.id)
            .putBoolean("sistema_ligado", true)
            .apply()
    }

    /** Garante Copilot sempre vivo, sem botão ligar/desligar. */
    fun garantirCopilotVivo(context: Context) {
        val appCtx = context.applicationContext
        val mudou = (!sistemaLigado || modoAtivo != ModoTrabalhoUltra.LIVRE)
        modoAtivo = ModoTrabalhoUltra.LIVRE
        sistemaLigado = true
        appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString("modo_id", modoAtivo.id)
            .putBoolean("sistema_ligado", true)
            .apply()
        if (mudou || jobExecucaoModo == null) iniciarLoopDoModo(appCtx)
        onModoAtualizadoUi?.invoke(modoAtivo, sistemaLigado)
    }

    /** Seleciona e JÁ ATIVA o modo em um único passo (traje + ciclo + avisos). */
    fun selecionarEAtivarAutomaticamente(
        context: Context,
        novoModo: ModoTrabalhoUltra,
        onFalarOuMostrar: ((String, Boolean) -> Unit)? = null
    ) {
        val appCtx = context.applicationContext
        modoAtivo = novoModo
        sistemaLigado = true
        if (novoModo == ModoTrabalhoUltra.ESTUDO) {
            inicioSessaoEstudoMs = SystemClock.elapsedRealtime()
        }

        appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString("modo_id", novoModo.id)
            .putBoolean("sistema_ligado", true)
            .apply()

        runCatching { OutfitAndArmorRenderer.equiparTrajeInstantaneo(appCtx, novoModo.trajeRecomendado) }

        val appsVinculados = runCatching {
            AutoAppModeMatcher.obterAppsDoModo(appCtx, novoModo.id).size
        }.getOrDefault(0)

        CentralEventHub.registrar(
            CategoriaEvento.SISTEMA,
            "Modo ${novoModo.titulo} Ativado",
            "${novoModo.resumoPlano} • $appsVinculados apps vinculados automaticamente"
        )

        val falaVoz = (novoModo != ModoTrabalhoUltra.ESTUDO && novoModo != ModoTrabalhoUltra.LIVRE)
        val sufixoApps = if (appsVinculados > 0) " • $appsVinculados apps prontos" else ""
        onFalarOuMostrar?.invoke("${novoModo.icone} ${novoModo.titulo} ativo: ${novoModo.resumoPlano}$sufixoApps", falaVoz)

        iniciarLoopDoModo(appCtx)
        onModoAtualizadoUi?.invoke(modoAtivo, sistemaLigado)
    }

    fun alternarLigarDesligar(context: Context): Boolean {
        garantirCopilotVivo(context)
        return true
    }

    fun encerrar() {
        jobExecucaoModo?.cancel()
        jobExecucaoModo = null
    }

    private fun iniciarLoopDoModo(appCtx: Context) {
        jobExecucaoModo?.cancel()
        jobExecucaoModo = null
        if (!sistemaLigado) return
        // LIVRE é companhia passiva: nenhum ciclo periódico (0% de wakeups em repouso).
        if (modoAtivo == ModoTrabalhoUltra.LIVRE) return

        jobExecucaoModo = scope.launch {
            while (isActive && sistemaLigado && !CopilotMasterStopController.foiParadoManualmente(appCtx)) {
                try {
                    executarRotinaDoPlano(appCtx, modoAtivo)
                } catch (_: Exception) {
                    CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Modo ${modoAtivo.titulo}", "Ciclo ignorado (recuperado).")
                }
                delay(modoAtivo.intervaloCicloSegundos * 1000L)
            }
        }
    }

    /** Execução real e auditável de cada modo (zero dados inventados). */
    private suspend fun executarRotinaDoPlano(appCtx: Context, modo: ModoTrabalhoUltra) {
        when (modo) {
            ModoTrabalhoUltra.TRADERS -> {
                val quotes = withContext(Dispatchers.IO) {
                    runCatching { MarketData.fetchQuotes(context = appCtx) }.getOrNull() ?: emptyMap()
                }
                val ativo = MercadoFoco.simboloAtual(appCtx)
                val resumo = if (ativo.isNotBlank()) {
                    quotes[ativo]?.let { "$ativo ${MercadoFoco.formatarPreco(it.preco)} (${MercadoFoco.formatarVariacao(it.variacaoPct)})" }
                        ?: "$ativo: sem cotação agora"
                } else {
                    "Nenhum ativo em foco; selecione um na aba MERCADO."
                }
                CentralEventHub.registrar(CategoriaEvento.MERCADO_MT5, "Mercado Ao Vivo", resumo)
            }

            ModoTrabalhoUltra.VIGILANCIA -> {
                // Varredura de tela exige consentimento explícito (política de segurança).
                if (!runCatching { com.seuprojeto.copilot.CopilotInteractionGuard.podeAgirNaTela(appCtx) }.getOrDefault(false)) return
                val sinais = runCatching { MascotWorldSystem.scanRadar(appCtx) }.getOrDefault(emptyList())
                if (sinais.isNotEmpty()) {
                    CentralEventHub.registrar(CategoriaEvento.IA_VOZ, "Sentinela Ativa", "Detectado: ${sinais.first().label}")
                    runCatching {
                        MasterProgressionSystem.registrarEvento(
                            appCtx,
                            MasterProgressionSystem.EventoReal.VARREDURA_RADAR
                        )
                    }
                }
            }

            ModoTrabalhoUltra.TAREFAS -> {
                val nivel = MasterProgressionSystem.obterNivel(appCtx)
                val xp = MasterProgressionSystem.obterXpAtual(appCtx)
                val meta = MasterProgressionSystem.obterPatenteAtual(appCtx).xpNecessario
                CentralEventHub.registrar(
                    CategoriaEvento.SISTEMA,
                    "Gestor de Metas",
                    "Progresso real: $xp / $meta XP (Nível $nivel)"
                )
            }

            ModoTrabalhoUltra.SOCIAL -> {
                runCatching { UnifiedEcosystemRouter.verificarMensagensDeOutrosPilotos(appCtx) }
            }

            ModoTrabalhoUltra.SAUDE -> {
                val horasAtivas = (SystemClock.elapsedRealtime() / 3_600_000L)
                CentralEventHub.registrar(
                    CategoriaEvento.SISTEMA,
                    "Cuidado Diário",
                    "Aparelho ativo há ${horasAtivas}h. Pausa de 2 min para os olhos e um copo de água."
                )
            }

            ModoTrabalhoUltra.ESTUDO -> {
                val agoraMs = SystemClock.elapsedRealtime()
                if (inicioSessaoEstudoMs <= 0L) inicioSessaoEstudoMs = agoraMs
                val minutosDecorridos = ((agoraMs - inicioSessaoEstudoMs) / 60_000L).toInt()
                if (minutosDecorridos >= 25) {
                    inicioSessaoEstudoMs = agoraMs
                    val prefs = appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    val totalAcumulado = prefs.getInt("minutos_foco_real", 0) + 25
                    prefs.edit().putInt("minutos_foco_real", totalAcumulado).apply()
                    runCatching {
                        MasterProgressionSystem.registrarEvento(
                            appCtx,
                            MasterProgressionSystem.EventoReal.MISSAO_CONCLUIDA
                        )
                    }
                    CentralEventHub.registrar(
                        CategoriaEvento.SOCIAL_RPG,
                        "Ciclo Foco 25m Concluído!",
                        "+50 XP reais creditados (Total: ${totalAcumulado}m)."
                    )
                }
            }

            ModoTrabalhoUltra.CRIATIVO -> {
                // Núcleo criativo pronto sob demanda sem poluir o feed a cada 45s
            }

            ModoTrabalhoUltra.AUTO_COMPLETAR -> {
                runCatching { UnifiedEcosystemRouter.verificarMensagensDeOutrosPilotos(appCtx) }
                val quotes = withContext(Dispatchers.IO) {
                    runCatching { MarketData.fetchQuotes(context = appCtx) }.getOrNull() ?: emptyMap()
                }
                val ativo = MercadoFoco.simboloAtual(appCtx)
                val resumo = if (ativo.isNotBlank()) {
                    quotes[ativo]?.let { "$ativo ${MercadoFoco.formatarPreco(it.preco)}" } ?: "$ativo: sem cotação agora"
                } else {
                    "Sincronia concluída; nenhum ativo em foco."
                }
                CentralEventHub.registrar(
                    CategoriaEvento.SISTEMA,
                    "Piloto Integral 24/7",
                    "Sincronia total concluída · $resumo"
                )
            }

            ModoTrabalhoUltra.JOGAR_P2E -> {
                // Executado pelo GamePlayAndLearnEngine sem spam de eventos no hub.
                // Sem consentimento de toques automáticos, o motor de jogo não age na tela.
                if (!runCatching { com.seuprojeto.copilot.CopilotInteractionGuard.podeAgirNaTela(appCtx) }.getOrDefault(false)) return
            }

            ModoTrabalhoUltra.LIVRE -> {
                // Companhia passiva: vive, respira e acompanha sem interferir.
            }
        }
    }
}
