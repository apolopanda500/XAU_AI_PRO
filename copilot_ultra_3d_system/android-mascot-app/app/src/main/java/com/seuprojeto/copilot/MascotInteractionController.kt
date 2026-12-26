package com.seuprojeto.copilot

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import com.seuprojeto.copilot.data.memory.HumanMirroringEngine
import io.github.sceneview.math.Rotation
import kotlin.math.hypot

class MascotInteractionController(
    context: Context,
    private val windowManager: WindowManager,
    private val rootContainer: View,
    private val params: WindowManager.LayoutParams,
    private val visualEngine: MascotVisualEngine,
    private val presenceController: MascotPresenceController,
    private val onMicRequest: () -> Unit = {},
    private val onAnnounceStatus: () -> Unit = {},
    private val onGrab: () -> Unit = {},
    private val onRelease: () -> Unit = {},
    /** 2 toques: ativa comando por voz. */
    private val onMicAtivado: () -> Unit = {},
    private val onToggleRestCorner: () -> Unit = {},
    private val isResting: () -> Boolean = { false },
    /** 1 toque: abre mini teclado para comando escrito. */
    private val onSingleTap: () -> Unit = {},
    /** Soltar após arraste: ancora no canto mais próximo. */
    private val onSnapToCorner: (() -> Unit)? = null,
) {
    private val appContext = context.applicationContext
    private var initialX = 0
    private var initialY = 0
    private var initialTouchX = 0f
    private var initialTouchY = 0f
    private var downTimeMs = 0L
    private var isDragging = false
    private var longPressDisparado = false

    private val mainHandler = Handler(Looper.getMainLooper())
    private var contadorToques = 0
    private var processarToques: Runnable? = null

    private fun screenBounds(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = windowManager.currentWindowMetrics.bounds
            b.width() to b.height()
        } else {
            @Suppress("DEPRECATION")
            val dm = DisplayMetrics().also { windowManager.defaultDisplay.getRealMetrics(it) }
            dm.widthPixels to dm.heightPixels
        }
    }

    private fun marginPx(): Int = (12 * appContext.resources.displayMetrics.density).toInt()

    private fun clampX(x: Int, width: Int): Int {
        val (sw, _) = screenBounds()
        val m = marginPx()
        return x.coerceIn(m, (sw - width - m).coerceAtLeast(m))
    }

    private fun clampY(y: Int, height: Int): Int {
        val (_, sh) = screenBounds()
        val m = marginPx()
        return y.coerceIn(m, (sh - height - m).coerceAtLeast(m))
    }

    private fun snapToNearestCorner() {
        if (onSnapToCorner != null) {
            runCatching { onSnapToCorner?.invoke() }
            return
        }
        runCatching {
            val (sw, sh) = screenBounds()
            val margin = (16 * appContext.resources.displayMetrics.density).toInt()
            val maxX = (sw - params.width - margin).coerceAtLeast(margin)
            val maxY = (sh - params.height - margin).coerceAtLeast(margin)
            val centerX = params.x + params.width / 2
            val centerY = params.y + params.height / 2
            params.x = if (centerX < sw / 2) margin else maxX
            params.y = if (centerY < sh / 2) margin else maxY
            windowManager.updateViewLayout(rootContainer, params)
        }
    }

    private fun registrarToqueLimpo() {
        contadorToques++
        processarToques?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable {
            processarToques = null
            val total = contadorToques
            contadorToques = 0
            runCatching {
                when {
                    total >= 2 -> onMicAtivado()
                    else -> onSingleTap()
                }
            }
        }
        processarToques = runnable
        mainHandler.postDelayed(runnable, 320L)
    }

    private val gestureDetector = GestureDetector(appContext, object : GestureDetector.SimpleOnGestureListener() {
        override fun onSingleTapConfirmed(e: MotionEvent): Boolean = true
        override fun onDoubleTap(e: MotionEvent): Boolean = true
        override fun onLongPress(e: MotionEvent) {
            longPressDisparado = true
        }
    })

    @SuppressLint("ClickableViewAccessibility")
    fun attachToView() {
        rootContainer.setOnTouchListener { _, event ->
            gestureDetector.onTouchEvent(event)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downTimeMs = SystemClock.uptimeMillis()
                    val realX = (params.x + rootContainer.translationX).toInt()
                    val realY = (params.y + rootContainer.translationY).toInt()
                    params.x = realX
                    params.y = realY
                    rootContainer.translationX = 0f
                    rootContainer.translationY = 0f
                    runCatching { windowManager.updateViewLayout(rootContainer, params) }
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isDragging = false
                    longPressDisparado = false
                    runCatching { visualEngine.avatarView.acenar(500L) }
                    onGrab()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (hypot(dx.toDouble(), dy.toDouble()) > 12.0) {
                        // Virou arraste: cancela o tap pendente para o teclado não abrir no meio do movimento.
                        processarToques?.let { mainHandler.removeCallbacks(it) }
                        processarToques = null
                        contadorToques = 0
                        isDragging = true
                        params.x = clampX(initialX + dx, params.width)
                        params.y = clampY(initialY + dy, params.height)
                        runCatching { windowManager.updateViewLayout(rootContainer, params) }
                        val tiltY = (dx * 0.12f).coerceIn(-30f, 30f)
                        val tiltZ = (-dx * 0.05f).coerceIn(-15f, 15f)
                        runCatching { visualEngine.activeNode?.rotation = Rotation(0f, tiltY, tiltZ) }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    onRelease()
                    val duracaoToqueMs = SystemClock.uptimeMillis() - downTimeMs
                    runCatching { HumanMirroringEngine(appContext).observarGestoEHorario(duracaoToqueMs, "TOQUE") }
                    if (!isDragging && !longPressDisparado && event.actionMasked == MotionEvent.ACTION_UP) {
                        runCatching { rootContainer.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
                        registrarToqueLimpo()
                    } else if (isDragging) {
                        runCatching { visualEngine.activeNode?.rotation = Rotation(0f, 0f, 0f) }
                        snapToNearestCorner()
                        runCatching { visualEngine.avatarView.squashAndStretch() }
                    }
                    true
                }
                else -> false
            }
        }
    }

    fun detach() {
        processarToques?.let { mainHandler.removeCallbacks(it) }
        processarToques = null
        contadorToques = 0
        rootContainer.setOnTouchListener(null)
    }
}
