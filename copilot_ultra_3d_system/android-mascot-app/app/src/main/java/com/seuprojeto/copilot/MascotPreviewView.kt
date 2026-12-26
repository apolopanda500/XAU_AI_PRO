/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Pré-visualização de Trajes — 10/10)
 * ============================================================================
 */

package com.seuprojeto.copilot

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.view.View
import kotlin.math.min

class MascotPreviewView(
    context: Context,
    private val tipo: TiposMascote,
    private val genero: GeneroMascote,
    private val paleta: MascoteArte.Paleta
) : View(context) {

    private var phase = 0f
    private var animator: ValueAnimator? = null

    init {
        isClickable = false
        isFocusable = false
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    private fun startLifeLoop() {
        if (!isAttachedToWindow || visibility != VISIBLE) return
        if (animator?.isRunning == true) return
        animator?.cancel()
        animator = ValueAnimator.ofFloat(0f, (2 * Math.PI).toFloat()).apply {
            duration = 3200L
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener {
                phase = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun stopLifeLoop() {
        animator?.cancel()
        animator = null
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startLifeLoop()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE) startLifeLoop() else stopLifeLoop()
    }

    override fun onDetachedFromWindow() {
        stopLifeLoop()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val dim = min(width, height).toFloat()
        if (dim <= 0f) return
        val cx = width / 2f
        val cy = height * 0.56f
        val r = dim * 0.40f

        MascoteArte.desenhar(
            canvas, cx, cy, r,
            tipo, genero, false, "neutro", paleta,
            1f,
            phase,
            0f,
            tipo.ordinal,
            null
        )
    }
}
