package com.seuprojeto.copilot.ui.design

import android.view.View
import android.widget.ScrollView
import android.widget.TextView
import java.util.WeakHashMap

/** Auto-scroll estável com debounce: não volta ao topo e não acumula filas durante streaming. */
object TerminalSmoothScrollController {

    private class ScrollState(
        var pendenteImediato: Runnable? = null,
        var pendenteReforco: Runnable? = null
    )

    private val estadosPorScroll = WeakHashMap<ScrollView, ScrollState>()

    fun usuarioEstaNoFinal(scrollView: ScrollView): Boolean {
        val child = scrollView.getChildAt(0) ?: return true
        val diff = child.bottom - (scrollView.height + scrollView.scrollY)
        return diff <= 140
    }

    fun rolarParaFinalComSeguranca(scrollView: ScrollView, textView: TextView, forcar: Boolean = true) {
        if (!forcar && !usuarioEstaNoFinal(scrollView)) return

        val state = estadosPorScroll.getOrPut(scrollView) { ScrollState() }
        state.pendenteImediato?.let { scrollView.removeCallbacks(it) }
        state.pendenteReforco?.let { scrollView.removeCallbacks(it) }

        val rImediato = Runnable {
            val child = scrollView.getChildAt(0) ?: return@Runnable
            val destinoY = (child.height - scrollView.height).coerceAtLeast(0)
            scrollView.scrollTo(0, destinoY)
        }

        val rReforco = Runnable {
            val child2 = scrollView.getChildAt(0) ?: return@Runnable
            val destinoY2 = (child2.height - scrollView.height).coerceAtLeast(0)
            if (scrollView.scrollY != destinoY2) {
                scrollView.scrollTo(0, destinoY2)
            }
        }

        state.pendenteImediato = rImediato
        state.pendenteReforco = rReforco

        scrollView.post(rImediato)
        scrollView.postDelayed(rReforco, 45L)
    }

    fun vincularAncoraComTeclado(scrollView: ScrollView, textView: TextView) {
        val layoutListener = View.OnLayoutChangeListener { _, _, _, _, bottom, _, _, _, oldBottom ->
            if (bottom < oldBottom) {
                rolarParaFinalComSeguranca(scrollView, textView, forcar = true)
            }
        }
        scrollView.addOnLayoutChangeListener(layoutListener)
        scrollView.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) {
                scrollView.removeOnLayoutChangeListener(layoutListener)
                estadosPorScroll.remove(scrollView)?.let { st ->
                    st.pendenteImediato?.let { scrollView.removeCallbacks(it) }
                    st.pendenteReforco?.let { scrollView.removeCallbacks(it) }
                }
            }
        })
    }
}
