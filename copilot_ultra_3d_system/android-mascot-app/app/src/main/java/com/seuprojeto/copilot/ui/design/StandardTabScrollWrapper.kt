package com.seuprojeto.copilot.ui.design

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ScrollView
import android.widget.TextView

object StandardTabScrollWrapper {

    private fun dp(context: Context, v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    fun envolverAbaComScrollPadrao(
        context: Context,
        conteudoAba: View,
        exibirBotaoRapido: Boolean = true,
        corFundo: Int = Color.parseColor("#070B14"),
        viewFundoFixa: View? = null
    ): FrameLayout {
        val scrollView = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_ALWAYS
            addView(conteudoAba)
        }
        return construirContainerComScrollbarArrastavel(
            context = context,
            scrollView = scrollView,
            conteudoInterno = conteudoAba,
            exibirBotaoRapido = exibirBotaoRapido,
            iniciarNoFim = false,
            corFundo = corFundo,
            viewFundoFixa = viewFundoFixa
        )
    }

    /**
     * Aplica a mesma barra lateral direita arrastável (estilo PC/Mouse) em um ScrollView já existente
     * (usado na aba Terminal, mantendo o dock de comandos fixo na parte inferior).
     */
    fun aplicarBarraLateralEmScrollView(
        context: Context,
        scrollView: ScrollView,
        conteudoInterno: View,
        corFundo: Int = Color.parseColor("#070B14"),
        viewFundoFixa: View? = null
    ): FrameLayout {
        scrollView.isVerticalScrollBarEnabled = false
        return construirContainerComScrollbarArrastavel(
            context = context,
            scrollView = scrollView,
            conteudoInterno = conteudoInterno,
            exibirBotaoRapido = true,
            iniciarNoFim = true,
            corFundo = corFundo,
            viewFundoFixa = viewFundoFixa
        )
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun construirContainerComScrollbarArrastavel(
        context: Context,
        scrollView: ScrollView,
        conteudoInterno: View,
        exibirBotaoRapido: Boolean,
        iniciarNoFim: Boolean,
        corFundo: Int = Color.parseColor("#070B14"),
        viewFundoFixa: View? = null
    ): FrameLayout {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val frame = FrameLayout(context).apply {
            setBackgroundColor(if (corFundo == Color.TRANSPARENT) tema.bgRoot() else corFundo)
        }
        if (viewFundoFixa != null) {
            frame.addView(viewFundoFixa, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            scrollView.setBackgroundColor(Color.TRANSPARENT)
        }

        // Reserva 14dp à direita para que a barra lateral nunca sobreponha textos ou botões
        conteudoInterno.setPadding(
            conteudoInterno.paddingLeft,
            conteudoInterno.paddingTop,
            conteudoInterno.paddingRight + dp(context, 30),
            conteudoInterno.paddingBottom + dp(context, 64)
        )

        frame.addView(
            scrollView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        // Zona de toque ampla (18dp) na borda direita + trilha visual fina (6dp) estilo PC
        val larguraZonaToque = dp(context, 18)
        val larguraVisual = dp(context, 6)
        val alturaThumb = dp(context, 54)

        val zonaToqueLateral = FrameLayout(context).apply {
            setPadding(larguraZonaToque - larguraVisual - dp(context, 3), 0, dp(context, 3), 0)
        }

        val trilhaVisual = FrameLayout(context).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 4).toFloat()
                setColor(tema.borderCard())
            }
        }

        val thumbCursor = View(context).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 4).toFloat()
                setColor(tema.accent())
            }
        }
        trilhaVisual.addView(thumbCursor, FrameLayout.LayoutParams(larguraVisual, alturaThumb))
        zonaToqueLateral.addView(
            trilhaVisual,
            FrameLayout.LayoutParams(larguraVisual, FrameLayout.LayoutParams.MATCH_PARENT)
        )

        frame.addView(
            zonaToqueLateral,
            FrameLayout.LayoutParams(larguraZonaToque, FrameLayout.LayoutParams.MATCH_PARENT).apply {
                gravity = Gravity.END
                setMargins(0, dp(context, 6), 0, dp(context, 6))
            }
        )

        var noFim = iniciarNoFim
        val btnScrollRapido = if (exibirBotaoRapido) {
            TextView(context).apply {
                text = if (noFim) "↑ Topo" else "↓ Fim"
                textSize = 10f
                gravity = Gravity.CENTER
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(if (tema.isLight) Color.WHITE else Color.parseColor("#04101C"))
                setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 6))
                // Discreto: flutua sobre os cards, então fica menor e levemente translúcido
                // para não esconder dados do terminal institucional.
                alpha = 0.88f
                background = GradientDrawable().apply {
                    cornerRadius = dp(context, 16).toFloat()
                    setColor(tema.accent())
                }
                setOnClickListener {
                    if (noFim) {
                        scrollView.fullScroll(View.FOCUS_UP)
                        text = "↓ Fim"
                        noFim = false
                    } else {
                        scrollView.fullScroll(View.FOCUS_DOWN)
                        text = "↑ Topo"
                        noFim = true
                    }
                }
            }
        } else null

        if (btnScrollRapido != null) {
            frame.addView(
                btnScrollRapido,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    gravity = Gravity.BOTTOM or Gravity.END
                    setMargins(0, 0, dp(context, 22), dp(context, 12))
                }
            )
        }

        // Função que converte a posição Y tocada/arrastada na barra lateral em scroll real imediato
        fun aplicarArrasteNaBarra(touchY: Float) {
            val hTrilha = trilhaVisual.height.toFloat().coerceAtLeast(1f)
            val maxScroll = (conteudoInterno.height - scrollView.height).coerceAtLeast(0)
            if (maxScroll <= 0) return

            val yUtil = (touchY - (alturaThumb / 2f)).coerceIn(0f, (hTrilha - alturaThumb).coerceAtLeast(1f))
            val fracao = (yUtil / (hTrilha - alturaThumb).coerceAtLeast(1f)).coerceIn(0f, 1f)
            val destinoY = (fracao * maxScroll).toInt()

            scrollView.scrollTo(0, destinoY)
            thumbCursor.translationY = fracao * (trilhaVisual.height - alturaThumb).coerceAtLeast(0)
        }

        // Habilita clicar e arrastar na barra lateral igual a um scrollbar de PC/Mouse
        zonaToqueLateral.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                    (thumbCursor.background as? GradientDrawable)?.setColor(Color.parseColor("#00E676"))
                    aplicarArrasteNaBarra(event.y)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    aplicarArrasteNaBarra(event.y)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    (thumbCursor.background as? GradientDrawable)?.setColor(tema.accent())
                    v.parent?.requestDisallowInterceptTouchEvent(false)
                    true
                }
                else -> false
            }
        }

        // Sincroniza a posição do cursor quando o usuário rola normalmente com o dedo na tela
        scrollView.setOnScrollChangeListener { _, _, scrollY, _, _ ->
            val maxScroll = (conteudoInterno.height - scrollView.height).coerceAtLeast(1)
            val progresso = (scrollY.toFloat() / maxScroll.toFloat()).coerceIn(0f, 1f)
            val espacoTrilha = (trilhaVisual.height - alturaThumb).coerceAtLeast(0)
            thumbCursor.translationY = progresso * espacoTrilha

            if (btnScrollRapido != null) {
                noFim = progresso > 0.72f
                btnScrollRapido.text = if (noFim) "↑ Topo" else "↓ Fim"
            }
        }

        return frame
    }
}
