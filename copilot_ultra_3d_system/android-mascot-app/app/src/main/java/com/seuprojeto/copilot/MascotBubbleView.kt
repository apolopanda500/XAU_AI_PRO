/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Pensamentos e Falas Flutuantes — 10/10)
 * ============================================================================
 */

package com.seuprojeto.copilot

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.TextView
import com.seuprojeto.copilot.ui.design.AppGlobalThemeEngine

class MascotBubbleView(context: Context, texto: String) : FrameLayout(context) {

    private val textoView = TextView(context)
    private val d = resources.displayMetrics.density
    private var animSet: AnimatorSet? = null
    private var runnableSaida: Runnable? = null
    private var runnableFim: Runnable? = null

    private val duracaoVisivelMs = 4_800L
    private val duracaoFadeSaidaMs = 380L

    init {
        isClickable = false
        isFocusable = false
        clipToPadding = false

        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        textoView.text = texto
        textoView.textSize = 15f
        textoView.setTextColor(tema.textPrimary())
        textoView.typeface = Typeface.DEFAULT_BOLD
        textoView.setPadding((d * 18).toInt(), (d * 12).toInt(), (d * 18).toInt(), (d * 12).toInt())
        textoView.maxLines = 5
        textoView.maxWidth = (context.resources.displayMetrics.widthPixels * 0.86f).toInt()
        textoView.setLineSpacing(0f, 1.22f)
        textoView.gravity = Gravity.CENTER
        textoView.elevation = (d * 6).toFloat()
        textoView.background = GradientDrawable().apply {
            setColor(tema.bgCard())
            setStroke((d * 1.5f).toInt().coerceAtLeast(1), tema.accent())
            cornerRadius = d * 20f
        }
        addView(textoView, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER))
    }

    fun animarEDesaparecer(aoFim: (() -> Unit)? = null) {
        cancelarTimers()
        val rFim = Runnable {
            runCatching { aoFim?.invoke() }
        }
        val rSaida = Runnable {
            runCatching {
                val fade = ObjectAnimator.ofFloat(this, "alpha", alpha, 0f).setDuration(duracaoFadeSaidaMs)
                val subida = ObjectAnimator.ofFloat(this, "translationY", translationY, translationY - 30f).setDuration(duracaoFadeSaidaMs)
                animSet = AnimatorSet().apply {
                    playTogether(fade, subida)
                    start()
                }
            }
            postDelayed(rFim, duracaoFadeSaidaMs)
        }
        runnableFim = rFim
        runnableSaida = rSaida
        postDelayed(rSaida, (duracaoVisivelMs - duracaoFadeSaidaMs).coerceAtLeast(300L))
    }

    private fun cancelarTimers() {
        runnableSaida?.let { removeCallbacks(it) }
        runnableFim?.let { removeCallbacks(it) }
        runnableSaida = null
        runnableFim = null
        runCatching { animSet?.cancel() }
        animSet = null
    }

    override fun onDetachedFromWindow() {
        cancelarTimers()
        super.onDetachedFromWindow()
    }
}
