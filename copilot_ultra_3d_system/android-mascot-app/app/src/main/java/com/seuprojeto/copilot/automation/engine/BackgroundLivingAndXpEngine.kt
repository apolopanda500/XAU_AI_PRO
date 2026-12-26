package com.seuprojeto.copilot.automation.engine

import android.content.Context
import android.os.PowerManager
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import com.seuprojeto.copilot.domain.rpg.MasterProgressionSystem
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object BackgroundLivingAndXpEngine {

    private const val PREFS = "copilot_living_xp_v12"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var jobSegundoPlano: Job? = null
    private var partialWakeLock: PowerManager.WakeLock? = null

    fun iniciarVidaEmSegundoPlano(context: Context) {
        val appCtx = context.applicationContext
        if (CopilotMasterStopController.foiParadoManualmente(appCtx)) return
        if (jobSegundoPlano?.isActive == true) return
        adquirirWakeLockLeve(appCtx)
        jobSegundoPlano = scope.launch {
            var ciclos15Min = 0
            while (isActive && !CopilotMasterStopController.foiParadoManualmente(appCtx)) {
                val intervaloMs = if (NotificationAndBatteryOptimizer.modoEconomiaAtivo) 120_000L else 60_000L
                delay(intervaloMs)
                if (CopilotMasterStopController.foiParadoManualmente(appCtx)) break
                val minutosAdicionados = (intervaloMs / 60_000L).toInt().coerceAtLeast(1)
                registrarMinutosReaisAtivos(appCtx, minutosAdicionados)
                ciclos15Min += minutosAdicionados
                if (ciclos15Min >= 15) {
                    ciclos15Min = 0
                    try {
                        MasterProgressionSystem.registrarEvento(appCtx, MasterProgressionSystem.EventoReal.CONSULTA_IA)
                    } catch (_: Exception) {}
                    registrarAprendizadoDiarioReal(appCtx, "Parceria ativa contínua: +XP por experiência real.")
                    try { com.seuprojeto.copilot.data.memory.CloudProgressSyncEngine.autoSyncSilenciosoSeNecessario(appCtx) } catch (_: Exception) {}
                }
            }
        }
    }

    fun registrarAprendizadoDiarioReal(context: Context, licaoReal: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val fusoSp = java.util.TimeZone.getTimeZone("America/Sao_Paulo")
        val hoje = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = fusoSp }.format(Date())
        val hora = SimpleDateFormat("HH:mm", Locale.getDefault()).apply { timeZone = fusoSp }.format(Date())
        val arr = try { JSONArray(prefs.getString("diario_aprendizados_json", "[]")) } catch (_: Exception) { JSONArray() }
        val entrada = JSONObject().apply {
            put("data", hoje)
            put("hora", hora)
            put("licao", licaoReal.take(160))
        }
        arr.put(entrada)
        val enxuto = JSONArray()
        val inicio = (arr.length() - 60).coerceAtLeast(0)
        for (i in inicio until arr.length()) enxuto.put(arr.get(i))
        prefs.edit()
            .putString("diario_aprendizados_json", enxuto.toString())
            .putInt("total_licoes_aprendidas", prefs.getInt("total_licoes_aprendidas", 0) + 1)
            .apply()
    }

    fun obterResumoExperienciaReal(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val totalMinutos = prefs.getLong("total_minutos_ativos", 0L)
        val horas = totalMinutos / 60L
        val mins = totalMinutos % 60L
        val licoes = prefs.getInt("total_licoes_aprendidas", 0)
        val nivel = try { MasterProgressionSystem.obterNivel(context) } catch (_: Exception) { 1 }
        val xp = try { MasterProgressionSystem.obterXpAtual(context) } catch (_: Exception) { 0 }
        return "Nível $nivel · $xp XP · ${horas}h ${mins}m ativos · $licoes aprendizados"
    }

    private fun registrarMinutosReaisAtivos(context: Context, minutos: Int) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val atual = prefs.getLong("total_minutos_ativos", 0L)
        prefs.edit().putLong("total_minutos_ativos", atual + minutos).apply()
    }

    private fun adquirirWakeLockLeve(context: Context) {
        try {
            if (partialWakeLock?.isHeld == true) return
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            partialWakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "CopilotUltra3D::LivingBackgroundLock")?.apply {
                setReferenceCounted(false)
                acquire(10 * 60 * 1000L)
            }
        } catch (_: Exception) {}
    }

    fun encerrar() {
        jobSegundoPlano?.cancel()
        jobSegundoPlano = null
        try { if (partialWakeLock?.isHeld == true) partialWakeLock?.release() } catch (_: Exception) {}
        partialWakeLock = null
    }
}
