package com.seuprojeto.copilot.ui.design

import android.widget.ScrollView
import android.widget.TextView

/** Utilidades Terminal 10/10. Não usa fullScroll antes da remedida. */
object TerminalPower10Engine {

    fun rolarParaFinal(scrollView: ScrollView?, textView: TextView?, forcar: Boolean = true) {
        if (scrollView == null || textView == null) return
        TerminalSmoothScrollController.rolarParaFinalComSeguranca(scrollView, textView, forcar)
    }

    fun vincularAutoScroll(scrollView: ScrollView?, textView: TextView?) {
        if (scrollView == null || textView == null) return
        TerminalSmoothScrollController.vincularAncoraComTeclado(scrollView, textView)
    }
}
