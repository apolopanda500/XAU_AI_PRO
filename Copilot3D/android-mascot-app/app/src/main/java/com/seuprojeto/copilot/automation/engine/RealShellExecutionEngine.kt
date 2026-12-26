package com.seuprojeto.copilot.automation.engine

import android.content.Context
import android.os.SystemClock
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import java.io.File
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * Execução REAL no kernel Android (10/10):
 * - /sh   -> roda `/system/bin/sh -c <comando>` com timeout real de 30s mesmo se stdout travar
 * - /curl -> GET HTTP com limite estrito de leitura em RAM e disconnect garantido no finally
 */
object RealShellExecutionEngine {

    private const val MAX_CHARS = 40_000
    private val leitorPool = Executors.newCachedThreadPool()

    private fun dirProjeto(context: Context): File {
        val appCtx = context.applicationContext
        val fallback = File(appCtx.filesDir, "copilot_workspace").apply { mkdirs() }
        return runCatching {
            val proj = AutonomousAgenticWorkspaceEngine.obterProjetoAtual(appCtx)
            if (proj.exists() && proj.isDirectory) proj else fallback
        }.getOrDefault(fallback)
    }

    fun executar(context: Context, comando: String): String {
        val cmdLimpo = comando.trim()
        if (cmdLimpo.isEmpty()) return "Uso: /sh <comando>"

        val inicio = SystemClock.elapsedRealtime()
        val dir = dirProjeto(context)
        var proc: Process? = null

        return try {
            val pb = ProcessBuilder("/system/bin/sh", "-c", cmdLimpo).apply {
                directory(dir)
                redirectErrorStream(true)
            }
            val processo = pb.start().also { proc = it }

            // Lê stdout/stderr em paralelo para o timeout de 30s funcionar mesmo se o processo travar
            val tarefaLeitura = leitorPool.submit(Callable {
                val saida = StringBuilder()
                var truncado = false
                processo.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    val buf = CharArray(2048)
                    while (true) {
                        val lidos = reader.read(buf)
                        if (lidos < 0) break
                        if (saida.length < MAX_CHARS) {
                            val espaco = MAX_CHARS - saida.length
                            saida.append(buf, 0, lidos.coerceAtMost(espaco))
                        } else {
                            truncado = true
                        }
                    }
                }
                if (truncado) saida.append("\n…(saída truncada em $MAX_CHARS chars)")
                saida.toString()
            })

            // `Future.get(30s)` controla a leitura; processo nunca pode prender o app indefinidamente.
            var terminou = false
            val saidaBruta = try {
                val saidaLeitura = tarefaLeitura.get(30, TimeUnit.SECONDS)
                terminou = processo.waitFor(1, TimeUnit.SECONDS)
                if (!terminou) processo.destroyForcibly()
                saidaLeitura
            } catch (_: TimeoutException) {
                processo.destroyForcibly()
                tarefaLeitura.cancel(true)
                terminou = false
                "(processo interrompido após timeout de 30s)"
            }

            val codigo = if (terminou) runCatching { processo.exitValue() }.getOrDefault(-1) else -1
            val ms = (SystemClock.elapsedRealtime() - inicio).coerceAtLeast(1L)
            val bruto = saidaBruta.trimEnd()
            val corpo = if (bruto.isEmpty()) "(sem saída)" else bruto
            val nLinhas = if (bruto.isEmpty()) 0 else bruto.lines().size
            val nBytes = bruto.toByteArray(Charsets.UTF_8).size

            CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Shell Real (exit=$codigo)", cmdLimpo.take(60))

            buildString {
                appendLine("⚡ [SHELL REAL] $ $cmdLimpo")
                appendLine("📂 cwd: ${dir.absolutePath}")
                appendLine("🕒 ${ms}ms · ${nLinhas} linha(s) · ${nBytes} byte(s) · exit=$codigo")
                appendLine("─────────────────────────────")
                append(corpo)
            }
        } catch (e: Exception) {
            "⚠️ Falha ao executar no shell real: ${e.message}"
        } finally {
            runCatching {
                if (proc?.isAlive == true) proc?.destroyForcibly()
            }
        }
    }

    /**
     * Atalhos de sistema com sanitização estrita contra injeção de comandos.
     */
    fun executarAtalhoDeSistema(context: Context, token: String, arg: String): String? {
        val appCtx = context.applicationContext
        val cmd = when (token) {
            "/top" -> "top -b -n 1 -o PID,USER,%CPU,%MEM,ARGS 2>/dev/null | head -n 28"
            "/rede" -> "ip -brief addr 2>/dev/null; echo; ip route 2>/dev/null"
            "/ping" -> {
                val hostBruto = arg.trim().ifBlank { "8.8.8.8" }
                if (!hostBruto.matches(Regex("^[a-zA-Z0-9.-]{1,120}$"))) {
                    return "⚠️ Host inválido para /ping: informe apenas domínio ou IP (ex.: /ping 8.8.8.8)."
                }
                "ping -c 4 -W 3 $hostBruto"
            }
            "/sensores" -> "dumpsys sensorservice 2>/dev/null | head -n 45"
            "/disco" -> "df -h 2>/dev/null; echo; du -sh \"${appCtx.filesDir.absolutePath}\" 2>/dev/null"
            "/cron" -> "dumpsys alarm 2>/dev/null | grep ${appCtx.packageName} | head -n 20"
            else -> return null
        }
        return executar(appCtx, cmd)
    }

    fun executarCurl(context: Context, urlRaw: String): String {
        val limpa = urlRaw.trim()
        if (limpa.isEmpty()) return "Uso: /curl <https://url>"
        val url = if (limpa.startsWith("http://") || limpa.startsWith("https://")) limpa else "https://$limpa"
        val inicio = SystemClock.elapsedRealtime()

        val conn = runCatching {
            (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 20_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "CopilotUltra3D/13.0 (Android)")
            }
        }.getOrNull() ?: return "⚠️ URL inválida: '$url'"

        return try {
            val status = conn.responseCode
            val stream = if (status in 200..399) conn.inputStream else conn.errorStream
            val sb = StringBuilder()
            var truncado = false
            if (stream != null) {
                InputStreamReader(stream, Charsets.UTF_8).use { reader ->
                    val buf = CharArray(2048)
                    while (true) {
                        val n = reader.read(buf)
                        if (n < 0) break
                        if (sb.length < MAX_CHARS) {
                            sb.append(buf, 0, n.coerceAtMost(MAX_CHARS - sb.length))
                        } else {
                            truncado = true
                            break
                        }
                    }
                }
            }
            val ms = (SystemClock.elapsedRealtime() - inicio).coerceAtLeast(1L)
            val corpo = sb.toString()
            val cortado = if (truncado) "$corpo\n…(truncado em $MAX_CHARS chars)" else corpo

            CentralEventHub.registrar(CategoriaEvento.SISTEMA, "HTTP GET ($status)", url.take(60))

            buildString {
                appendLine("🌐 [HTTP REAL] GET $url")
                appendLine("📶 status=$status · ${ms}ms · ${corpo.toByteArray(Charsets.UTF_8).size} byte(s)")
                appendLine("─────────────────────────────")
                append(if (cortado.isBlank()) "(corpo vazio)" else cortado)
            }
        } catch (e: Exception) {
            "⚠️ Falha na conexão HTTP real: ${e.message}"
        } finally {
            runCatching { conn.disconnect() }
        }
    }
}
