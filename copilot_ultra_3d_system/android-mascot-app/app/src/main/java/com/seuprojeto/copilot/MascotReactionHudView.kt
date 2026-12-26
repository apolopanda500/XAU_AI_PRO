/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (HUD de Reações — 10/10 Zero-Overhead)
 * ============================================================================
 */
package com.seuprojeto.copilot

import android.content.Context
import android.view.View

class MascotReactionHudView(context: Context) : View(context) {

    @Volatile
    private var isListeningOrSpeaking = false

    init {
        isClickable = false
        isFocusable = false
        visibility = GONE
    }

    fun setVoiceActivity(active: Boolean) {
        isListeningOrSpeaking = active
    }

    fun isVoiceActive(): Boolean = isListeningOrSpeaking

    fun burstParticles(@Suppress("UNUSED_PARAMETER") count: Int = 18) {
        // Mantido como no-op leve: contorno do mascote permanece 100% limpo sem pontos soltos.
    }
}
