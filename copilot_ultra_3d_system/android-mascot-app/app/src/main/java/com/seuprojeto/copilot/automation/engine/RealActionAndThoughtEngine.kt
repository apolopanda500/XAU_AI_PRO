package com.seuprojeto.copilot.automation.engine

import android.content.Context
import android.os.BatteryManager
import android.os.SystemClock
import com.seuprojeto.copilot.CopilotSettings
import com.seuprojeto.copilot.MarketData
import com.seuprojeto.copilot.MercadoFoco
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import com.seuprojeto.copilot.data.memory.HumanMirroringEngine
import com.seuprojeto.copilot.domain.rpg.MasterProgressionSystem
import com.seuprojeto.copilot.services.external.SocialMultiverseBridge
import com.seuprojeto.copilot.ui.design.AcaoCotidianaMascote
import com.seuprojeto.copilot.ui.design.MascotWeaponsAndMovesFX.MovimentoDivertido
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.ArrayDeque
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * Motor de Pensamentos & Ações Reais (10/10):
 *  - Filas embaralhadas sem reposição
 *  - Checa cooldown antes de gastar tokens de IA
 *  - Zero balões/falas matinais invasivas às 06:00
 *  - Ativa economia real de bateria uma única vez quando <= 20%
 */
class RealActionAndThoughtEngine(
    context: Context,
    private val humanMirror: HumanMirroringEngine,
    private val consultarIaReal: suspend (prompt: String, contexto: String) -> String,
    private val onExecutarMovimentoUnico: (MovimentoDivertido, AcaoCotidianaMascote) -> Unit,
    private val onExibirPensamentoReal: (texto: String, falarVoz: Boolean) -> Unit
) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var jobVivo: Job? = null

    private val filaMovimentos = ArrayDeque<MovimentoDivertido>()
    private val filaAcoes = ArrayDeque<AcaoCotidianaMascote>()
    private val ultimosPensamentos = ArrayDeque<String>(25)

    private val ultimoPrecoPorAtivo = mutableMapOf<String, Double>()
    private var ultimaMensagemSocialId: String = ""
    private var ultimoTextoTela: String = ""
    private var ciclosDesdeUltimoBackup: Int = 0
    private var ultimoXpVisto: Int = -1
    private var ultimoNivelVisto: Int = -1
    private var ultimoBalaoElapsedMs: Long = 0L
    private var jaAvisouBateriaBaixa: Boolean = false

    fun iniciarOperacaoRealTempoReal(
        obterModoAtual: () -> String,
        obterTextoTelaAtual: () -> String,
        urlHub: String = UnifiedEcosystemRouter.URL_HUB_PRODUCAO
    ) {
        if (jobVivo?.isActive == true) return

        jobVivo = scope.launch {
            while (isActive) {
                try {
                    executarCicloRealUnico(obterModoAtual(), obterTextoTelaAtual(), urlHub)
                } catch (_: Exception) {
                    CentralEventHub.registrar(
                        CategoriaEvento.SISTEMA,
                        "Motor Real",
                        "Ciclo ignorado (recuperado automaticamente)."
                    )
                }
                delay(18_000L)
            }
        }
    }

    private suspend fun executarCicloRealUnico(modo: String, textoTela: String, urlHub: String) {
        val movUnico = proximoMovimentoSemRepetir()
        val acaoUnica = proximaAcaoSemRepetir()
        withContext(Dispatchers.Main) {
            onExecutarMovimentoUnico(movUnico, acaoUnica)
        }

        val fatoRealExecutado = executarTarefaRealNoSistema(textoTela, urlHub) ?: return

        // Verifica cooldown ANTES de consultar IA (economia real de tokens e rede)
        val agoraElapsed = SystemClock.elapsedRealtime()
        if (ultimoBalaoElapsedMs > 0L && (agoraElapsed - ultimoBalaoElapsedMs) < 180_000L) {
            return
        }

        val perfilDono = humanMirror.gerarPromptDeEspelhamentoHumano()
        val proibidas = ultimosPensamentos.take(8).joinToString(" | ")

        val promptVivo = """
            Fato real que acabou de acontecer: $fatoRealExecutado
            $perfilDono
            Escreva UM único pensamento em português do Brasil, em primeira pessoa, com no máximo 12 palavras.
            Reaja apenas a esse fato real, de forma natural e específica.
            Proibido: listas, emojis, aspas, jargão de sistema, frases de assistente
            ("estou aqui para ajudar", "como posso ajudar", "sistemas operacionais") e repetir/parafrasear: [$proibidas].
        """.trimIndent()

        val pensamentoBruto = withContext(Dispatchers.IO) {
            runCatching { consultarIaReal(promptVivo, "Modo=$modo") }.getOrDefault("")
        }.trim()

        val pensamentoLimpo = limparPensamento(pensamentoBruto)
        val pensamento = when {
            pensamentoLimpo.isNotBlank() && !padraoGenerico(pensamentoLimpo) -> pensamentoLimpo
            else -> gerarPensamentoContextualReal(
                modo = modo,
                nivel = runCatching { MasterProgressionSystem.obterNivel(appContext) }.getOrDefault(1),
                xp = runCatching { MasterProgressionSystem.obterXpAtual(appContext) }.getOrDefault(0)
            )
        }.trim()

        if (pensamento.isNotBlank() && !isFraseRepetida(pensamento)) {
            registrarPensamentoUnico(pensamento)
            ultimoBalaoElapsedMs = SystemClock.elapsedRealtime()
            CentralEventHub.registrar(CategoriaEvento.IA_VOZ, "Ação & Pensamento Real", pensamento)
            val falar = CopilotSettings.vozAtiva && (modo != "LIVRE" && modo != "ESTUDO")
            withContext(Dispatchers.Main) {
                onExibirPensamentoReal(pensamento, falar)
            }
        }
    }

    private suspend fun executarTarefaRealNoSistema(textoTela: String, urlHub: String): String? {
        ciclosDesdeUltimoBackup++

        val feed = withContext(Dispatchers.IO) {
            runCatching { SocialMultiverseBridge.sincronizarFeedSocial(appContext, urlHub) }.getOrNull()
        }
        val mural = feed?.optJSONArray("mural_global")
        if (mural != null && mural.length() > 0) {
            val topo = mural.optJSONObject(0)
            if (topo != null) {
                val assinaturaMsg = "${topo.optString("hora")}_${topo.optString("remetente_nome")}"
                if (assinaturaMsg != ultimaMensagemSocialId &&
                    topo.optString("remetente_id") != SocialMultiverseBridge.obterIdUnicoUsuario(appContext)
                ) {
                    ultimaMensagemSocialId = assinaturaMsg
                    val autor = topo.optString("remetente_nome")
                    val msg = topo.optString("conteudo")
                    CentralEventHub.registrar(CategoriaEvento.SOCIAL_RPG, "Recebido de $autor", msg)
                    return "O piloto $autor acabou de enviar no mural global: '$msg'"
                }
            }
        }

        val ativoFoco = MercadoFoco.simboloAtual(appContext)
        if (ativoFoco.isNotBlank()) {
            val quote = buscarQuoteReal(ativoFoco)
            if (quote != null && quote.preco > 0.0) {
                val anterior = ultimoPrecoPorAtivo[ativoFoco] ?: 0.0
                val variacaoPct = if (anterior > 0.0) (quote.preco - anterior) / anterior * 100.0 else 0.0
                if (anterior > 0.0 && kotlin.math.abs(variacaoPct) >= 0.12) {
                    ultimoPrecoPorAtivo[ativoFoco] = quote.preco
                    val direcao = if (variacaoPct > 0) "subiu" else "caiu"
                    val pctFmt = MercadoFoco.formatarVariacao(kotlin.math.abs(variacaoPct))
                    val precoFmt = MercadoFoco.formatarPreco(quote.preco)
                    CentralEventHub.registrar(
                        CategoriaEvento.MERCADO_MT5,
                        "Movimento real · $ativoFoco",
                        "$ativoFoco $direcao $pctFmt -> $precoFmt"
                    )
                    return "O $ativoFoco $direcao $pctFmt e agora está em $precoFmt."
                }
                ultimoPrecoPorAtivo[ativoFoco] = quote.preco
            }
        }

        if (ciclosDesdeUltimoBackup >= 100) {
            ciclosDesdeUltimoBackup = 0
            val nivel = runCatching { MasterProgressionSystem.obterNivel(appContext) }.getOrDefault(1)
            val xp = runCatching { MasterProgressionSystem.obterXpAtual(appContext) }.getOrDefault(0)
            if (xp != ultimoXpVisto || nivel != ultimoNivelVisto) {
                ultimoXpVisto = xp
                ultimoNivelVisto = nivel
                val saveJson = """{"nivel":$nivel,"xp":$xp,"ts":${System.currentTimeMillis()}}"""
                val okBackup = runCatching {
                    V7HyperModules.sincronizarBackupZeroKnowledge(
                        appContext, urlHub, saveJson, SocialMultiverseBridge.obterIdUnicoUsuario(appContext) + "_PQC"
                    )
                }.getOrDefault(false)
                if (okBackup) {
                    CentralEventHub.registrar(
                        CategoriaEvento.SISTEMA,
                        "Progresso salvo",
                        "Progresso Nível $nivel ($xp XP) salvo na nuvem."
                    )
                    return "Acabei de salvar um backup criptografado real do seu Nível $nivel na nuvem."
                }
            }
        }

        val bm = appContext.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val batPct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 100
        if (batPct in 1..20 && !jaAvisouBateriaBaixa) {
            jaAvisouBateriaBaixa = true
            if (!NotificationAndBatteryOptimizer.modoEconomiaAtivo) {
                NotificationAndBatteryOptimizer.alternarModoEconomiaBateria(appContext)
            }
            return "A bateria do aparelho está em $batPct%, ativei o modo de economia inteligente."
        } else if (batPct > 25) {
            jaAvisouBateriaBaixa = false
        }

        val trechoLimpo = textoTela.trim().take(90)
        if (trechoLimpo.length > 15 && trechoLimpo != ultimoTextoTela) {
            ultimoTextoTela = trechoLimpo
            return "Você está interagindo agora com: '$trechoLimpo'."
        }

        return null
    }

    private fun gerarPensamentoContextualReal(modo: String, nivel: Int, xp: Int): String {
        val hora = Calendar.getInstance(TimeZone.getTimeZone("America/Sao_Paulo")).get(Calendar.HOUR_OF_DAY)
        val ativo = MercadoFoco.simboloAtual(appContext)
        return when {
            modo == "TRADERS" && ativo.isNotBlank() ->
                listOf(
                    "De olho no $ativo e no risco da sessão.",
                    "Leitura do $ativo aberta — sem pressa.",
                    "Risco primeiro: o $ativo continua no radar."
                ).random()
            modo == "TRADERS" ->
                listOf("Mercado no radar, sem ativo fixado ainda.", "Abrindo leitura de mercado.").random()
            modo == "JOGAR_P2E" ->
                listOf("Turno em andamento — de olho nas recompensas.", "Lendo a tela do jogo.").random()
            modo == "ESTUDO" ->
                listOf("Foco ativo — ambiente limpo.", "Concentração total no que importa agora.").random()
            hora in 8..11 ->
                listOf(
                    "Ritmo firme — Nível $nivel, $xp XP.",
                    "Um passo consistente de cada vez.",
                    "Tudo organizado por aqui."
                ).random()
            hora in 12..17 ->
                listOf(
                    "Tarde rendendo — pronto para o próximo comando.",
                    "Meio do dia: checando o essencial.",
                    "Tarde estável, seguimos."
                ).random()
            hora in 18..22 ->
                listOf(
                    "Noite tranquila — sistemas estáveis.",
                    "Revisando o essencial do dia.",
                    "Tudo em ordem por aqui."
                ).random()
            else -> "" // Madrugada e início da manhã (00h–07h): silêncio total
        }
    }

    private fun limparPensamento(bruto: String): String {
        var t = bruto.replace("\r\n", "\n").trim()
        val rotulos = listOf("Pensamento:", "pensamento:", "Resposta:", "resposta:", "Fato:", "fato:")
        rotulos.firstOrNull { t.startsWith(it) }?.let { t = t.removePrefix(it).trim() }
        t = t.trim('"', '\'', '`', ' ')
        Regex("(?<=[.!?])\\s+").split(t).firstOrNull()?.let { t = it.trim() }
        if (t.length > 140) t = t.take(137).trimEnd() + "…"
        return t
    }

    private fun padraoGenerico(texto: String): Boolean {
        if (texto.isBlank()) return true
        val low = texto.lowercase(Locale.ROOT)
        return listOf(
            "operando localmente", "modo offline", "sigo acompanhando",
            "estou aqui para", "como posso ajudar", "em que posso ajudar",
            "sou seu assistente", "assistente virtual", "não tenho acesso",
            "nao tenho acesso", "não posso ajudar", "nao posso ajudar",
            "provedores gratuitos"
        ).any { low.contains(it) }
    }

    private fun proximoMovimentoSemRepetir(): MovimentoDivertido {
        if (filaMovimentos.isEmpty()) {
            filaMovimentos.addAll(
                MovimentoDivertido.entries
                    .filter { it != MovimentoDivertido.NENHUM }
                    .shuffled()
            )
        }
        return filaMovimentos.removeFirst()
    }

    private fun proximaAcaoSemRepetir(): AcaoCotidianaMascote {
        if (filaAcoes.isEmpty()) {
            filaAcoes.addAll(AcaoCotidianaMascote.entries.shuffled())
        }
        return filaAcoes.removeFirst()
    }

    private fun isFraseRepetida(nova: String): Boolean {
        val normNova = nova.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
        return ultimosPensamentos.any { antiga ->
            val normAntiga = antiga.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
            normNova == normAntiga || (normNova.length > 12 && normAntiga.contains(normNova.take(15)))
        }
    }

    private fun registrarPensamentoUnico(frase: String) {
        if (ultimosPensamentos.size >= 25) ultimosPensamentos.removeLast()
        ultimosPensamentos.addFirst(frase)
    }

    private suspend fun buscarQuoteReal(ativo: String): MarketData.Quote? = withContext(Dispatchers.IO) {
        runCatching { MarketData.fetchQuotes(context = appContext)[ativo] }.getOrNull()
    }

    fun parar() {
        jobVivo?.cancel()
        jobVivo = null
    }

    fun encerrar() {
        parar()
        scope.cancel()
    }
}
