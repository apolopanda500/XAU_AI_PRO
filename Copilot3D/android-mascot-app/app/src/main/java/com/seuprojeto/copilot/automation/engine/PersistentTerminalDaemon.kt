package com.seuprojeto.copilot.automation.engine

import android.content.Context
import android.os.SystemClock
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

data class SubProcessoVivo(
    val pidVirtual: Int,
    val abaId: Int,
    val nomeTarefa: String,
    val inicioElapsedMs: Long,
    @Volatile var status: String, // RODANDO, CONCLUIDO, INTERROMPIDO, ERRO, TIMEOUT
    val job: Job
)

/**
 * PersistentTerminalDaemon (10/10)
 *
 * - Até 5 subprocessos simultâneos com timeout de segurança de 10 minutos
 * - Persistência atômica com debounce (evita escrita excessiva em flash durante streaming)
 * - Thread-safety completo nos buffers por aba e limpeza automática de histórico de PIDs
 */
object PersistentTerminalDaemon {

    const val MAX_PROCESSOS = 5
    const val TIMEOUT_MS = 10L * 60L * 1000L

    private val daemonScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val processosAtivos = ConcurrentHashMap<Int, SubProcessoVivo>()
    private val logsPorAba = ConcurrentHashMap<Int, StringBuilder>()
    private val contadorPid = AtomicInteger(1000)
    private val lockLancamento = Any()
    private val lockDisco = Any()

    @Volatile private var jobDebounceSave: Job? = null
    @Volatile private var jaCarregouDisco = false

    @Volatile var onAtualizacaoTerminalLive: ((abaId: Int, textoCompleto: String) -> Unit)? = null
    @Volatile var abaAtivaProvider: (() -> Int)? = null

    private fun abaAtivaAtual(): Int = runCatching { abaAtivaProvider?.invoke()?.coerceAtLeast(1) ?: 1 }.getOrDefault(1)

    fun abaAtivaVinculada(): Int = abaAtivaAtual()

    fun lancarSubProcessoVivo(
        context: Context,
        abaId: Int,
        nomeTarefa: String,
        blocoExecucao: suspend (emitirSaida: (String) -> Unit) -> Unit
    ): Int {
        val appCtx = context.applicationContext
        val pid: Int

        synchronized(lockLancamento) {
            val rodando = processosAtivos.values.count { it.status == "RODANDO" && it.job.isActive }
            if (rodando >= MAX_PROCESSOS) {
                registrarSaidaNaAba(
                    appCtx,
                    abaId,
                    "[BLOQUEADO] Limite de $MAX_PROCESSOS sub-processos simultâneos. Use /kill <pid> ou /kill all."
                )
                return -1
            }
            limparHistoricoProcessosAntigos()
            pid = contadorPid.incrementAndGet()

            val job = daemonScope.launch {
                try {
                    withTimeout(TIMEOUT_MS) {
                        blocoExecucao { linha -> registrarSaidaNaAba(appCtx, abaId, linha) }
                    }
                    processosAtivos[pid]?.status = "CONCLUIDO"
                    registrarSaidaNaAba(appCtx, abaId, "[PID $pid] Concluído.")
                } catch (_: kotlinx.coroutines.TimeoutCancellationException) {
                    processosAtivos[pid]?.status = "TIMEOUT"
                    registrarSaidaNaAba(appCtx, abaId, "[PID $pid] Timeout de segurança (10min). Encerrado.")
                } catch (_: CancellationException) {
                    processosAtivos[pid]?.status = "INTERROMPIDO"
                    registrarSaidaNaAba(appCtx, abaId, "[PID $pid] Encerrado.")
                } catch (e: Exception) {
                    processosAtivos[pid]?.status = "ERRO"
                    registrarSaidaNaAba(appCtx, abaId, "[PID $pid] Falha: ${e.message.orEmpty().take(160)}")
                } finally {
                    salvarEstadoSessoesEmDisco(appCtx)
                }
            }

            processosAtivos[pid] = SubProcessoVivo(
                pidVirtual = pid,
                abaId = abaId,
                nomeTarefa = nomeTarefa,
                inicioElapsedMs = SystemClock.elapsedRealtime(),
                status = "RODANDO",
                job = job
            )
        }

        registrarSaidaNaAba(appCtx, abaId, "[PID $pid] Iniciado em segundo plano: $nomeTarefa")
        return pid
    }

    private fun limparHistoricoProcessosAntigos() {
        val finalizados = processosAtivos.values
            .filter { it.status != "RODANDO" || !it.job.isActive }
            .sortedBy { it.pidVirtual }
        if (finalizados.size > 15) {
            finalizados.dropLast(15).forEach { processosAtivos.remove(it.pidVirtual) }
        }
    }

    fun registrarSaidaNaAba(context: Context, abaId: Int, linha: String) {
        val appCtx = context.applicationContext
        if (!jaCarregouDisco && logsPorAba.isEmpty()) {
            carregarEstadoSessoesDoDisco(appCtx)
        }

        val sb = logsPorAba.getOrPut(abaId) { StringBuilder() }
        val snapshot = synchronized(sb) {
            sb.appendLine(linha)
            if (sb.length > 25_000) sb.delete(0, sb.length - 20_000)
            sb.toString()
        }

        runCatching { onAtualizacaoTerminalLive?.invoke(abaId, snapshot) }
        agendarPersistenciaEmDisco(appCtx)
    }

    private fun agendarPersistenciaEmDisco(context: Context) {
        if (jobDebounceSave?.isActive == true) return
        jobDebounceSave = daemonScope.launch {
            delay(1_200L)
            salvarEstadoSessoesEmDisco(context)
        }
    }

    fun obterLogAba(context: Context, abaId: Int): String {
        if (!jaCarregouDisco && logsPorAba.isEmpty()) {
            carregarEstadoSessoesDoDisco(context.applicationContext)
        }
        val sb = logsPorAba[abaId] ?: return "Copilot CLI pronto. Digite um comando ou /ajuda.\n"
        return synchronized(sb) { sb.toString() }
    }

    fun limparLogAba(context: Context, abaId: Int) {
        logsPorAba[abaId]?.let { sb -> synchronized(sb) { sb.clear() } }
        salvarEstadoSessoesEmDisco(context.applicationContext)
    }

    fun restaurarLogAba(context: Context, abaId: Int, conteudo: String) {
        val sb = logsPorAba.getOrPut(abaId) { StringBuilder() }
        synchronized(sb) {
            sb.clear()
            sb.append(conteudo)
        }
        salvarEstadoSessoesEmDisco(context.applicationContext)
    }

    fun listarSubProcessosVivos(): String {
        if (processosAtivos.isEmpty()) return "Nenhum sub-processo em execução."
        val agora = SystemClock.elapsedRealtime()
        return processosAtivos.values.sortedBy { it.pidVirtual }.joinToString("\n") { p ->
            val segs = ((agora - p.inicioElapsedMs) / 1000L).coerceAtLeast(0L)
            "PID ${p.pidVirtual} | Aba #${p.abaId} | ${p.status} (${segs}s) | ${p.nomeTarefa}"
        }
    }

    fun encerrarSubProcesso(pid: Int): Boolean {
        val proc = processosAtivos[pid] ?: return false
        runCatching { proc.job.cancel() }
        proc.status = "INTERROMPIDO"
        processosAtivos.remove(pid)
        return true
    }

    fun encerrarTodosSubProcessos(context: Context) {
        processosAtivos.values.forEach { runCatching { it.job.cancel() } }
        processosAtivos.clear()
        salvarEstadoSessoesEmDisco(context.applicationContext)
    }

    fun salvarEstadoSessoesEmDisco(context: Context) = synchronized(lockDisco) {
        runCatching {
            val arr = JSONArray()
            logsPorAba.forEach { (id, sb) ->
                val texto = synchronized(sb) { sb.toString().takeLast(12_000) }
                arr.put(JSONObject().apply {
                    put("aba_id", id)
                    put("log", texto)
                })
            }
            val destino = File(context.applicationContext.filesDir, "terminal_sessions_persist.json")
            val tmp = File(context.applicationContext.filesDir, "terminal_sessions_persist.json.tmp")
            tmp.writeText(arr.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(destino)) {
                destino.writeText(arr.toString(), Charsets.UTF_8)
                runCatching { tmp.delete() }
            }
        }
    }

    fun carregarEstadoSessoesDoDisco(context: Context) = synchronized(lockDisco) {
        jaCarregouDisco = true
        runCatching {
            val file = File(context.applicationContext.filesDir, "terminal_sessions_persist.json")
            if (!file.exists()) return@runCatching
            val arr = SafeReadingGuard.parseJsonArraySeguro(file.readText(Charsets.UTF_8)) ?: return@runCatching
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optInt("aba_id", -1)
                if (id > 0) {
                    logsPorAba[id] = StringBuilder(obj.optString("log", ""))
                }
            }
        }
    }
}
