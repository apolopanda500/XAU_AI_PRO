/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Controlador de Presença — 10/10)
 * ============================================================================
 */

package com.seuprojeto.copilot

import android.animation.ValueAnimator
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import io.github.sceneview.math.Rotation
import io.github.sceneview.math.Scale
import kotlin.math.sin
import kotlin.random.Random

enum class PresenceState {
    FREE_ROAMING,     // Movimentos 100% liberados
    DOCKED_SENTINEL   // Estacionado vivo na borda (respira/pisca, mas não anda)
}

class MascotPresenceController(
    @Suppress("unused") private val windowManager: WindowManager,
    private val rootContainer: View,
    private val params: WindowManager.LayoutParams,
    private val screenWidthProvider: () -> Int,
    private val baseScaleProvider: () -> Float = { 1f },
    /** Movimento único via SmoothMascotMotionController (sem spring paralelo). */
    private val onMoverSuave: (x: Float, y: Float) -> Unit = { _, _ -> }
) {
    @Volatile
    var currentState: PresenceState = PresenceState.DOCKED_SENTINEL
        private set

    private var lifePulseAnimator: ValueAnimator? = null
    private var glanceAnimator: ValueAnimator? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var glanceRunnable: Runnable? = null

    private val screenWidth: Int get() = screenWidthProvider().coerceAtLeast(1)

    private fun poseScale(factor: Float): Scale {
        val s = baseScaleProvider() * factor
        return Scale(s, s, s)
    }

    /** Alterna entre Parado Vivo (DOCKED) e Movimento Livre (FREE) com 1 toque. */
    fun togglePresenceState(mascotNode: MascotPose?, onStateChanged: (PresenceState) -> Unit) {
        if (currentState == PresenceState.FREE_ROAMING) {
            enterDockedSentinelMode(mascotNode)
        } else {
            enterFreeRoamingMode(mascotNode)
        }
        onStateChanged(currentState)
    }

    /** 1. Entra em Modo Estacionado Vivo (borda, compacto, mas vivo). */
    fun enterDockedSentinelMode(mascotNode: MascotPose?) {
        currentState = PresenceState.DOCKED_SENTINEL

        val isLeftCloser = (params.x + params.width / 2) < (screenWidth / 2)
        val visivel = (params.width * 0.42f).toInt().coerceAtLeast(48)
        val targetEdgeX = if (isLeftCloser) {
            -(params.width - visivel).toFloat()
        } else {
            (screenWidth - visivel).toFloat()
        }
        onMoverSuave(targetEdgeX, params.y.toFloat())

        rootContainer.animate().cancel()
        rootContainer.animate().alpha(0.78f).setDuration(300L).start()
        mascotNode?.scale = poseScale(0.85f)
        val watchAngle = if (isLeftCloser) 22f else -22f
        mascotNode?.rotation = Rotation(0f, watchAngle, 0f)

        startOrganicIdleLife(mascotNode)
    }

    /** 2. Libera todos os movimentos novamente ao tocar nele. */
    fun enterFreeRoamingMode(mascotNode: MascotPose?) {
        currentState = PresenceState.FREE_ROAMING

        rootContainer.animate().cancel()
        rootContainer.animate().alpha(1.0f).setDuration(250L).start()
        mascotNode?.scale = poseScale(1.0f)
        mascotNode?.rotation = Rotation(0f, 0f, 0f)

        val pullInsideX = when {
            params.x < 0 -> 40f
            params.x > screenWidth - params.width -> (screenWidth - params.width - 40).coerceAtLeast(0).toFloat()
            else -> params.x.toFloat()
        }
        onMoverSuave(pullInsideX, params.y.toFloat())

        startOrganicIdleLife(mascotNode)
    }

    /** 3. Pulso de vida orgânico (nunca parece morto, mesmo estacionado). */
    fun startOrganicIdleLife(mascotNode: MascotPose?) {
        stopOrganicIdleLife()
        if (mascotNode == null) return

        val ecoAtivo = runCatching { AdaptiveBatteryGovernor.isEcoModeEnabled(rootContainer.context) }.getOrDefault(false)
        lifePulseAnimator = ValueAnimator.ofFloat(0f, (2 * Math.PI).toFloat()).apply {
            duration = if (ecoAtivo) 6400L else 3200L
            repeatCount = ValueAnimator.INFINITE
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                val phase = anim.animatedValue as Float
                val breathOffset = 1f + sin(phase) * 0.015f
                val k = if (currentState == PresenceState.DOCKED_SENTINEL) 0.85f else 1.0f
                val s = baseScaleProvider() * k
                mascotNode.scale = Scale(s, s * breathOffset, s)
            }
            start()
        }

        val r = object : Runnable {
            override fun run() {
                if (!rootContainer.isAttachedToWindow) return
                triggerNaturalGlance(mascotNode)
                val next = Random.nextLong(3000L, 6000L)
                mainHandler.postDelayed(this, next)
            }
        }
        glanceRunnable = r
        mainHandler.postDelayed(r, 2500L)
    }

    private fun triggerNaturalGlance(mascotNode: MascotPose) {
        glanceAnimator?.cancel()
        val baseRotation = if (currentState == PresenceState.DOCKED_SENTINEL) {
            if (params.x + params.width / 2 < screenWidth / 2) 22f else -22f
        } else 0f

        val glanceY = Random.nextFloat() * 10f - 5f
        val glanceX = Random.nextFloat() * 6f - 3f

        glanceAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 700L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                val p = anim.animatedValue as Float
                val ease = sin(p * Math.PI.toFloat())
                mascotNode.rotation = Rotation(
                    glanceX * ease,
                    baseRotation + glanceY * ease,
                    0f
                )
            }
            start()
        }
    }

    fun stopOrganicIdleLife() {
        runCatching { rootContainer.animate().cancel() }
        lifePulseAnimator?.cancel()
        lifePulseAnimator = null
        glanceAnimator?.cancel()
        glanceAnimator = null
        glanceRunnable?.let { mainHandler.removeCallbacks(it) }
        glanceRunnable = null
    }
}
