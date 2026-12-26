/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Relógio de Presença Humana — 10/10)
 * ============================================================================
 */

package com.seuprojeto.copilot

import android.os.SystemClock

object HumanIdleWatcher {

    @Volatile
    var lastHumanTouchMs: Long = System.currentTimeMillis()
        private set

    @Volatile
    private var lastHumanElapsedMs: Long = SystemClock.elapsedRealtime()

    @Volatile
    private var ownPackage: String = "com.seuprojeto.copilot"

    @Volatile
    var autonomoAtivo = false
        private set

    fun marcarAutonomia() {
        autonomoAtivo = true
    }

    fun marcarFimAutonomia() {
        autonomoAtivo = false
    }

    fun configure(packageName: String) {
        val limpo = packageName.trim()
        if (limpo.isNotEmpty()) ownPackage = limpo
    }

    fun markHuman() {
        lastHumanTouchMs = System.currentTimeMillis()
        lastHumanElapsedMs = SystemClock.elapsedRealtime()
    }

    fun markHumanIfExternal(packageName: CharSequence?): Boolean {
        val pkg = packageName?.toString().orEmpty()
        if (pkg.isNotEmpty() && pkg == ownPackage) return false
        if (autonomoAtivo) return false
        markHuman()
        return true
    }

    fun segundosSemHumano(): Long =
        ((SystemClock.elapsedRealtime() - lastHumanElapsedMs) / 1000L).coerceAtLeast(0L)

    fun minutosSemHumano(): Int = (segundosSemHumano() / 60L).toInt()

    fun devePassearLivre(): Boolean {
        if (!CopilotSettings.modoLivreQuandoOcioso) return false
        return minutosSemHumano() >= CopilotSettings.minutosParaLivre
    }

    fun resumo(): String {
        val s = segundosSemHumano()
        return when {
            s < 60L -> "humano ativo agora"
            s < 3600L -> "${s / 60L} min sem toque"
            else -> "${s / 3600L} h ${(s % 3600L) / 60L} min sem toque"
        }
    }
}
