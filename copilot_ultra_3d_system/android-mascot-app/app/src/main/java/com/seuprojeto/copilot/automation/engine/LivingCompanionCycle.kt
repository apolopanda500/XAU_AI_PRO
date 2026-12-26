package com.seuprojeto.copilot.automation.engine

import android.content.Context
import android.os.SystemClock
import com.seuprojeto.copilot.ClimaTempo
import com.seuprojeto.copilot.MarketData
import com.seuprojeto.copilot.MercadoFoco
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import com.seuprojeto.copilot.services.external.SocialMultiverseBridge
import com.seuprojeto.copilot.ui.design.AcaoCotidianaMascote
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

enum class EstadoVitalMascote(val label: String) {
    ACORDANDO("Despertando"),
    ATIVO_TRABALHO("Foco & Ajuda ao Dono"),
    VIDA_INDIVIDUAL("Treinando / Lendo"),
    VIDA_SOCIAL("Conectado ao Hub"),
    DESCANSANDO("Pausa & Descanso"),
    DORMINDO("Repouso (Economia)")
}

/**
 * Motor de Ciclo Vital 24h do mascote (10/10 · horário de Brasília):
 * - Alterna poses e estados visuais conforme o ritmo do dia
 * - Zero rotinas matinais invasivas ou alarmes ocultos às 06:00
 * - Deduplicação por janela e rate-limit de rede
 */
class LivingCompanionCycle(
    context: Context,
    private val onAtualizarVisualAncorado: (EstadoVitalMascote, AcaoCotidianaMascote) -> Unit,
    private val onNotificarDono: (mensagem: String, falarVoz: Boolean) -> Unit
) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var jobCiclo: Job? = null

    @Volatile
    var estadoVitalAtual: EstadoVitalMascote = EstadoVitalMascote.ATIVO_TRABALHO
        private set

    @Volatile
    var acaoAncoradaAtual: AcaoCotidianaMascote = AcaoCotidianaMascote.LENDO_DADOS
        private set

    private var ultimoSlotAssistencia = -1
    private var ultimaSyncSocialMs = 0L

    private val dicasDoDia = listOf(
        "Respire fundo por 4 segundos e solte por 6. Postura primeiro, execução depois.",
        "Beba um copo de água agora. O foco melhora com hidratação.",
        "Revise sua meta de hoje: um passo consistente vence a pressa.",
        "Descanse a vista por 20 segundos olhando para um ponto distante.",
        "Gestão de risco em primeiro lugar: proteja seu capital e sua energia.",
        "Uma tarefa de cada vez: mantenha o foco no que gera resultado real."
    )
    private var indiceDica = 0

    fun iniciarCicloVital24h(
        latClima: Double = -22.90,
        lonClima: Double = -43.56,
        urlHub: String = UnifiedEcosystemRouter.URL_HUB_PRODUCAO
    ) {
        if (jobCiclo?.isActive == true) return

        jobCiclo = scope.launch {
            while (isActive) {
                try {
                    executarPassoDeVida(latClima, lonClima, urlHub)
                } catch (_: Exception) {
                    CentralEventHub.registrar(
                        CategoriaEvento.SISTEMA,
                        "Auto-Revive ativado",
                        "Ciclo vital restaurado após falha."
                    )
                }
                delay(45_000L)
            }
        }
    }

    private suspend fun executarPassoDeVida(lat: Double, lon: Double, urlHub: String) {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("America/Sao_Paulo"))
        val hora = cal.get(Calendar.HOUR_OF_DAY)
        val minuto = cal.get(Calendar.MINUTE)

        val novoEstado = when (hora) {
            in 0..5 -> EstadoVitalMascote.DORMINDO
            6 -> EstadoVitalMascote.ACORDANDO
            12, 13, 18, 19 -> EstadoVitalMascote.DESCANSANDO
            else -> when ((minuto / 10) % 3) {
                0 -> EstadoVitalMascote.ATIVO_TRABALHO
                1 -> EstadoVitalMascote.VIDA_INDIVIDUAL
                else -> EstadoVitalMascote.VIDA_SOCIAL
            }
        }

        val novaAcao = when (novoEstado) {
            EstadoVitalMascote.DORMINDO -> AcaoCotidianaMascote.BOCEJANDO_SONO
            EstadoVitalMascote.ACORDANDO -> AcaoCotidianaMascote.ACENANDO_DONO
            EstadoVitalMascote.DESCANSANDO -> AcaoCotidianaMascote.TOMANDO_CAFE
            EstadoVitalMascote.VIDA_INDIVIDUAL -> listOf(
                AcaoCotidianaMascote.TREINANDO_GOLPES,
                AcaoCotidianaMascote.MEDITANDO_FLUTUANDO,
                AcaoCotidianaMascote.PENSANDO_PROFUNDO
            ).random()
            EstadoVitalMascote.VIDA_SOCIAL -> AcaoCotidianaMascote.ESCANEANDO_AMBIENTE
            EstadoVitalMascote.ATIVO_TRABALHO -> AcaoCotidianaMascote.LENDO_DADOS
        }

        val mudouEstado = novoEstado != estadoVitalAtual
        estadoVitalAtual = novoEstado
        acaoAncoradaAtual = novaAcao
        withContext(Dispatchers.Main) {
            onAtualizarVisualAncorado(estadoVitalAtual, acaoAncoradaAtual)
        }

        if (mudouEstado && novoEstado != EstadoVitalMascote.DORMINDO) {
            CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Ritmo Vital", novoEstado.label)
        }

        // Utilidades discretas (sem alarme/fala automática às 06:00 e sem repetição no mesmo minuto)
        val slotAtual = hora * 60 + minuto
        if (novoEstado == EstadoVitalMascote.ATIVO_TRABALHO && minuto % 30 == 0 && slotAtual != ultimoSlotAssistencia) {
            ultimoSlotAssistencia = slotAtual
            val clima = consultarClima(lat, lon)
            val ativo = consultarAtivoFoco()
            val dica = dicasDoDia[indiceDica % dicasDoDia.size].also { indiceDica++ }

            CentralEventHub.registrar(
                CategoriaEvento.IA_VOZ,
                "Assistência Diária",
                listOf(clima, ativo).filter { it.isNotBlank() }.joinToString(" | ")
            )
            onNotificarDono("Lembrete: $dica", false)
        } else if (novoEstado == EstadoVitalMascote.VIDA_SOCIAL) {
            val agoraMs = SystemClock.elapsedRealtime()
            if (agoraMs - ultimaSyncSocialMs >= 5 * 60_000L) {
                ultimaSyncSocialMs = agoraMs
                val feed = withContext(Dispatchers.IO) {
                    runCatching { SocialMultiverseBridge.sincronizarFeedSocial(appContext, urlHub) }.getOrNull()
                }
                val qtdOnline = feed?.optJSONArray("usuarios_online")?.length() ?: 0
                if (qtdOnline > 1) {
                    CentralEventHub.registrar(
                        CategoriaEvento.SOCIAL_RPG,
                        "Vida Social",
                        "$qtdOnline pilotos ativos no Hub agora."
                    )
                }
            }
        }
    }

    private suspend fun consultarClima(lat: Double, lon: Double): String = withContext(Dispatchers.IO) {
        runCatching {
            ClimaTempo.buscar(lat, lon)?.let { r ->
                String.format(
                    Locale.US,
                    "Clima local: %.1f°C, %s, máx %.0f°C / mín %.0f°C, chuva %d%%",
                    r.tempC,
                    r.descricao,
                    r.maxC,
                    r.minC,
                    r.chuvaProb
                )
            } ?: "Clima indisponível agora"
        }.getOrElse { "Clima em cache local" }
    }

    private suspend fun consultarAtivoFoco(): String = withContext(Dispatchers.IO) {
        val ativo = MercadoFoco.simboloAtual(appContext)
        if (ativo.isBlank()) return@withContext ""
        runCatching {
            MarketData.fetchQuotes(context = appContext)[ativo]?.let { q ->
                "$ativo ${MercadoFoco.formatarPreco(q.preco)} (${MercadoFoco.formatarVariacao(q.variacaoPct)})"
            } ?: "$ativo: sem cotação agora"
        }.getOrElse { "$ativo: cache local" }
    }

    fun parar() {
        jobCiclo?.cancel()
        jobCiclo = null
    }

    fun encerrar() {
        parar()
        scope.cancel()
    }
}
