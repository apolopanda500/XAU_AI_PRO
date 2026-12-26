/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Estado Central — 10/10)
 * ============================================================================
 */

package com.seuprojeto.copilot

enum class CopilotMode { NORMAL, ULTRA_SECRET }

object CopilotCoreState {

    @Volatile
    var isSystemPaused: Boolean = false

    @Volatile
    private var modeListener: ((CopilotMode) -> Unit)? = null

    @Volatile
    private var modoAtual: CopilotMode = CopilotMode.NORMAL

    /** Modo visual real (NORMAL/ULTRA_SECRET); a trava de segurança é isSystemPaused, separada. */
    var currentMode: CopilotMode
        get() = modoAtual
        set(novo) {
            modoAtual = novo
            CopilotSettings.modoUltra = novo == CopilotMode.ULTRA_SECRET
            modeListener?.invoke(novo)
        }

    fun registerModeListener(l: (CopilotMode) -> Unit) {
        modeListener = l
    }

    fun unregisterModeListener() {
        modeListener = null
    }

    fun toggleUltraSecretMode(onChanged: (CopilotMode) -> Unit) {
        // Alterna só o modo visual; isSystemPaused (trava de segurança) fica intacta.
        val novo = if (modoAtual == CopilotMode.ULTRA_SECRET) CopilotMode.NORMAL else CopilotMode.ULTRA_SECRET
        currentMode = novo
        onChanged(novo)
    }
}
