/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Log de eventos da tela em tempo real — 10/10)
 * ============================================================================
 */

package com.seuprojeto.copilot

import android.os.SystemClock

object ScreenEventLog {

    data class Evento(val tipo: String, val detalhe: String, val ts: Long)

    private val lock = Any()
    private val eventos = ArrayDeque<Evento>(44)
    private var ultimoElapsedMs = 0L

    @Volatile var appForeground: String? = null
        private set

    fun registrar(tipo: String, detalhe: String = "") {
        val tipoLimpo = tipo.trim()
        if (tipoLimpo.isEmpty()) return
        val detLimpo = detalhe.trim().take(200)
        val agoraElapsed = SystemClock.elapsedRealtime()

        synchronized(lock) {
            val topo = eventos.firstOrNull()
            if (topo != null && topo.tipo == tipoLimpo && topo.detalhe == detLimpo &&
                (agoraElapsed - ultimoElapsedMs) < 2_000L
            ) {
                return
            }
            ultimoElapsedMs = agoraElapsed
            if (eventos.size >= 40) eventos.removeLast()
            eventos.addFirst(Evento(tipoLimpo, detLimpo, System.currentTimeMillis()))
        }
    }

    fun registrarAppForeground(pacote: String?) {
        val pkg = pacote?.trim().orEmpty()
        if (pkg.isEmpty()) return
        val mudou = appForeground != pkg
        appForeground = pkg
        if (mudou) registrar("APP", pkg)
    }

    fun snapshot(): List<Evento> = synchronized(lock) { eventos.toList() }

    fun limpar() = synchronized(lock) {
        eventos.clear()
        ultimoElapsedMs = 0L
    }
}
