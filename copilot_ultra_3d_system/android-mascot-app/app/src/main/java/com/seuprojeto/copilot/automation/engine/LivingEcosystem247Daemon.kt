package com.seuprojeto.copilot.automation.engine

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import com.seuprojeto.copilot.data.memory.CloudProgressSyncEngine
import com.seuprojeto.copilot.domain.rpg.MascotLifeCycle
import com.seuprojeto.copilot.domain.rpg.MasterProgressionSystem
import com.seuprojeto.copilot.domain.rpg.ProgressionMissionsAndPlansEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.TimeZone

object LivingEcosystem247Daemon {

    private const val PREFS = "copilot_vital_cycles_v12"
    private val TZ_BR = TimeZone.getTimeZone("America/Sao_Paulo")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var daemonJob: Job? = null

    @Volatile var energiaVital: Int = 100
        private set
    @Volatile var geracaoAtual: Int = 1
        private set
    @Volatile var estadoCicloAtual: String = "Ativo & Sincronizado"
        private set
    @Volatile var hubOnline: Boolean = false
        private set

    fun iniciarEcossistema247(context: Context) {
        val appCtx = context.applicationContext
        if (CopilotMasterStopController.foiParadoManualmente(appCtx)) return
        if (daemonJob?.isActive == true) return

        val prefs = appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        energiaVital = prefs.getInt("energia_vital", 100).coerceIn(10, 100)
        geracaoAtual = prefs.getInt("geracao_atual", 1).coerceAtLeast(1)

        daemonJob = scope.launch {
            var ultimoCicloTrabalhoMs = SystemClock.elapsedRealtime()
            var ultimoSyncNuvemMs = SystemClock.elapsedRealtime()
            var ultimoPingHubMs = 0L

            while (isActive && !CopilotMasterStopController.foiParadoManualmente(appCtx)) {
                val intervaloMs = if (NotificationAndBatteryOptimizer.modoEconomiaAtivo) 60_000L else 30_000L
                delay(intervaloMs)
                if (CopilotMasterStopController.foiParadoManualmente(appCtx)) break

                val agoraElapsed = SystemClock.elapsedRealtime()

                runCatching { atualizarCicloVitalERegeneracao(appCtx) }
                runCatching { BrazilianTemporalChronosEngine.verificarViradaDeCiclosBrasil(appCtx) }
                runCatching { AutonomousSoulAndStorageGuard.executarPulsoAlmaEAutoLimpeza(appCtx) }

                // Ping ao Hub a cada 2 min (ou 5 min se offline)
                val intervaloPing = if (hubOnline) 120_000L else 300_000L
                if (agoraElapsed - ultimoPingHubMs >= intervaloPing) {
                    ultimoPingHubMs = agoraElapsed
                    hubOnline = pulsarConexaoOnlineHub(appCtx)
                }

                // Ciclo real de trabalho e aprendizado a cada 5 minutos reais
                if (agoraElapsed - ultimoCicloTrabalhoMs >= 300_000L) {
                    ultimoCicloTrabalhoMs = agoraElapsed
                    runCatching { executarCicloTrabalhoEAprendizado(appCtx) }
                }

                // Auto-sync silencioso na nuvem a cada 30 minutos reais
                if (agoraElapsed - ultimoSyncNuvemMs >= 1_800_000L) {
                    ultimoSyncNuvemMs = agoraElapsed
                    runCatching { CloudProgressSyncEngine.autoSyncSilenciosoSeNecessario(appCtx) }
                }
            }
        }
    }

    private fun atualizarCicloVitalERegeneracao(context: Context) {
        val hora = Calendar.getInstance(TZ_BR).get(Calendar.HOUR_OF_DAY)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val regeneracao = when {
            NotificationAndBatteryOptimizer.modoEconomiaAtivo -> 4
            hora in 0..6 -> 5
            else -> 2
        }
        energiaVital = (energiaVital + regeneracao).coerceIn(10, 100)

        val nivel = runCatching { MasterProgressionSystem.obterNivel(context) }.getOrDefault(1)
        val geracaoVida = runCatching { MascotLifeCycle.atualizar(context).geracao }.getOrDefault(1)
        val novaGeracao = maxOf((nivel / 10) + 1, geracaoVida)

        if (novaGeracao > geracaoAtual) {
            geracaoAtual = novaGeracao
            CentralEventHub.registrar(
                CategoriaEvento.SOCIAL_RPG,
                "Renascimento & Legado",
                "Geração $geracaoAtual alcançada mantendo XP e aprendizados!"
            )
        }

        estadoCicloAtual = when (hora) {
            in 6..11 -> "Manhã • Foco & Mercado ($energiaVital%)"
            in 12..17 -> "Tarde • Produção & Código ($energiaVital%)"
            in 18..22 -> "Noite • Revisão & Aprendizado ($energiaVital%)"
            else -> "Madrugada • Regeneração & Vigília ($energiaVital%)"
        }

        prefs.edit()
            .putInt("energia_vital", energiaVital)
            .putInt("geracao_atual", geracaoAtual)
            .apply()
    }

    private fun temInternetAtiva(context: Context): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(false)
    }

    private fun pulsarConexaoOnlineHub(context: Context): Boolean {
        if (!temInternetAtiva(context)) return false
        val baseUrl = UnifiedEcosystemRouter.URL_HUB_PRODUCAO.trimEnd('/')
        val conn = runCatching {
            (URL("$baseUrl/health").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5_000
                readTimeout = 5_000
            }
        }.getOrNull() ?: return false

        return try {
            conn.responseCode in 200..299
        } catch (_: Exception) {
            false
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    private suspend fun executarCicloTrabalhoEAprendizado(context: Context) {
        runCatching { DailyAutoUpdaterAndHardwareMonitor.sincronizarCatalogoDiarioSeNecessario(context) }
        runCatching { ProgressionMissionsAndPlansEngine.registrarProgressoMissaoReal(context, "D_ATIVO", 5) }
        runCatching {
            BackgroundLivingAndXpEngine.registrarAprendizadoDiarioReal(
                context,
                "Ciclo autônomo 24/7: catálogo, memória e pulso verificados."
            )
        }
    }

    fun encerrar() {
        daemonJob?.cancel()
        daemonJob = null
    }
}
