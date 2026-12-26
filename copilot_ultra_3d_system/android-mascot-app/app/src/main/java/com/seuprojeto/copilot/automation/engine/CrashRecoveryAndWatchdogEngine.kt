package com.seuprojeto.copilot.automation.engine

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/** Intercepta exceções não tratadas, grava diagnóstico em PT-BR e preserva o estado. */
object CrashRecoveryAndWatchdogEngine {

    private var instalado = false

    fun instalarWatchdogGlobal(context: Context) {
        if (instalado) return
        val appCtx = context.applicationContext
        val handlerAnterior = Thread.getDefaultUncaughtExceptionHandler()

        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val horaBr = runCatching {
                    BrazilianTemporalChronosEngine.obterSnapshotTemporalAtual().dataHoraFormatada
                }.getOrDefault("horário indisponível")
                val msgTraduzida = AutoLanguageDetectorAndTranslator
                    .traduzirAutomaticamenteParaPtBr(
                        throwable.message ?: throwable.javaClass.simpleName
                    )

                val logFile = File(appCtx.filesDir, "crash_recovery.log")
                logFile.writeText(
                    "[$horaBr] Thread: ${thread.name}\nCausa: $msgTraduzida\nDetalhes:\n${sw.toString().take(3500)}",
                    Charsets.UTF_8
                )
            } catch (_: Exception) {}

            handlerAnterior?.uncaughtException(thread, throwable)
        }
        instalado = true
    }

    fun obterUltimoDiagnosticoRecuperacao(context: Context): String {
        val f = File(context.filesDir, "crash_recovery.log")
        return if (f.exists() && f.length() > 0) {
            AutoLanguageDetectorAndTranslator.traduzirAutomaticamenteParaPtBr(
                f.readText(Charsets.UTF_8)
            )
        } else {
            "✅ Nenhuma falha crítica registrada. Sistema operando estável."
        }
    }

    fun limparLogRecuperacao(context: Context) {
        File(context.filesDir, "crash_recovery.log").delete()
    }
}
