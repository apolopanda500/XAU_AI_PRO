package com.seuprojeto.copilot.automation.engine

import android.content.Context
import android.os.SystemClock
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Agendador recorrente REAL do Terminal (10/10):
 * - Executa `/system/bin/sh` a cada N segundos sem drift acumulado de tempo
 * - Respeita CopilotMasterStopController e registra eventos no CentralEventHub
 * - Limpa estado completamente ao parar
 */
object RecurringShellScheduler {

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val lock = Any()
    private var job: Job? = null

    @Volatile var ativo: Boolean = false
        private set
    @Volatile var intervaloAtual: Int = 0
        private set
    @Volatile var comandoAtual: String = ""
        private set
    @Volatile var ciclos: Int = 0
        private set

    fun iniciar(context: Context, intervaloSeg: Int, comando: String, onLinha: (String) -> Unit): Boolean {
        val comandoLimpo = comando.trim()
            .removePrefix("/sh ")
            .removePrefix("/shell ")
            .trim()
        if (comandoLimpo.isEmpty()) return false

        val ctx = context.applicationContext
        val intervalo = intervaloSeg.coerceIn(1, 3600)
        val intervaloMs = intervalo * 1000L

        synchronized(lock) {
            pararInterno()
            ativo = true
            intervaloAtual = intervalo
            comandoAtual = comandoLimpo
            ciclos = 0

            CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Cron Iniciado (${intervalo}s)", comandoLimpo.take(60))

            job = scope.launch {
                var n = 0
                while (isActive && ativo && !CopilotMasterStopController.foiParadoManualmente(ctx)) {
                    val inicioCicloMs = SystemClock.elapsedRealtime()
                    n++
                    ciclos = n

                    val saida = RealShellExecutionEngine.executar(ctx, comandoLimpo)
                    val corpo = saida.lines()
                        .dropWhile { !it.startsWith("────") && !it.startsWith("⚡") }
                        .dropWhile { it.startsWith("────") }
                        .filter { it.isNotBlank() }
                        .take(6)
                        .joinToString(" ")
                    val resumo = if (corpo.isBlank()) "(sem saída)" else corpo

                    if (isActive && ativo) {
                        withContext(Dispatchers.Main) {
                            runCatching { onLinha("⏱️ [cron $n · ${intervalo}s] $resumo") }
                        }
                    }

                    val gastoMs = SystemClock.elapsedRealtime() - inicioCicloMs
                    val esperaRestanteMs = (intervaloMs - gastoMs).coerceAtLeast(250L)
                    delay(esperaRestanteMs)
                }
                if (CopilotMasterStopController.foiParadoManualmente(ctx)) {
                    parar()
                }
            }
        }
        return true
    }

    fun statusResumo(): String = if (ativo) {
        "⏱️ Cron ativo: '$comandoAtual' a cada ${intervaloAtual}s ($ciclos ciclo(s) executado(s))."
    } else {
        "⏸️ Nenhum agendador /cron ativo no momento."
    }

    fun parar(): Boolean = synchronized(lock) {
        val estava = pararInterno()
        if (estava) {
            CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Cron Encerrado", "Agendador parado.")
        }
        estava
    }

    private fun pararInterno(): Boolean {
        val estava = ativo
        ativo = false
        job?.cancel()
        job = null
        intervaloAtual = 0
        comandoAtual = ""
        ciclos = 0
        return estava
    }
}
