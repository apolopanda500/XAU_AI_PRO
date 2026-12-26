package com.seuprojeto.copilot

import android.os.SystemClock
import android.view.Choreographer
import android.view.WindowManager
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin

/** Controlador de posição do mascote: movimento 100% GPU via translationX/Y,
 *  consolidando no WindowManager apenas ao final do trajeto. */
class SmoothMascotMotionController(
    private val windowManager: WindowManager,
    private val overlayView: android.view.View,
    private val layoutParams: WindowManager.LayoutParams
) {
    private val choreographer = Choreographer.getInstance()
    private var rodando = false
    private var frameAgendado = false
    private var ultimoCallbackMovimentoMs = 0L
    private var jaAncoradoNoDock = false

    private var posAtualX = layoutParams.x.toFloat()
    private var posAtualY = layoutParams.y.toFloat()
    var destinoX = posAtualX
    var destinoY = posAtualY
    var arrastandoPeloUsuario = false
        set(valor) {
            field = valor
            if (valor) {
                jaAncoradoNoDock = false
                agendarProximoFrame()
            }
        }
    /** Fonte única no canto: quando DOCKED_SENTINEL, não anima sozinho; ancora. */
    var isDockedProvider: (() -> Boolean)? = null
    var onAnchorRequested: (() -> Unit)? = null

    private var origemX = posAtualX
    private var origemY = posAtualY
    private var inicioViagemMs = SystemClock.elapsedRealtime()
    private var duracaoViagemMs = 3200f

    /** Arco vertical do "salto" e inclinação direcional (movimento orgânico). */
    private var alturaArcoPx = 0f
    private var inclinacaoMaxGraus = 0f
    private var direcaoX = 0f
    private var callbackChegadaEspecifico: (() -> Unit)? = null

    private companion object {
        const val DURACAO_MINIMA_MS = 700L
        const val DURACAO_MAXIMA_MS = 2200L
        const val VELOCIDADE_HUMANA_PX_POR_SEG = 260f
        const val FOLGA_CANTO_PX = 6f
    }

    var emMovimento = false
        private set
    var onChegou: (() -> Unit)? = null
    var onMovimento: (() -> Unit)? = null
    /** Fornece limites REAIS (WindowMetrics), que acompanham rotação — displayMetrics não acompanha. */
    var screenBoundsProvider: (() -> Pair<Int, Int>)? = null

    private fun tamanhosTela(): Pair<Int, Int> = screenBoundsProvider?.invoke()?.let { (w, h) ->
        if (w > 0 && h > 0) w to h else null
    } ?: (overlayView.resources.displayMetrics.widthPixels to
            overlayView.resources.displayMetrics.heightPixels)

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            frameAgendado = false
            if (!rodando) return
            if (arrastandoPeloUsuario) {
                overlayView.translationX = 0f
                overlayView.translationY = 0f
                posAtualX = layoutParams.x.toFloat()
                posAtualY = layoutParams.y.toFloat()
                emMovimento = false
                agendarProximoFrame()
                return
            }
            if (isDockedProvider?.invoke() == true) {
                if (emMovimento) consolidarPosicaoFinal()
                emMovimento = false
                callbackChegadaEspecifico = null
                overlayView.translationX = 0f; overlayView.translationY = 0f
                overlayView.rotation = 0f; overlayView.scaleX = 1f; overlayView.scaleY = 1f
                if (!jaAncoradoNoDock) {
                    jaAncoradoNoDock = true
                    try { onAnchorRequested?.invoke() } catch (_: Exception) {}
                }
                // Não reagenda o Choreographer: 0 FPS em repouso no canto até novo movimento/arraste.
                return
            }
            jaAncoradoNoDock = false

            if (emMovimento) {
                val decorrido = (SystemClock.elapsedRealtime() - inicioViagemMs).toFloat()
                val t = (decorrido / duracaoViagemMs).coerceIn(0f, 1f)
                val e = interpolacaoQuinticHumana(t)
                // Arco suave: sobe no meio do trajeto e volta a zero nas extremidades.
                val arco = -alturaArcoPx * sin((t * Math.PI).toDouble()).toFloat()
                val inclinacao = inclinacaoMaxGraus * sin((t * Math.PI).toDouble()).toFloat()
                posAtualX = origemX + (destinoX - origemX) * e
                posAtualY = origemY + (destinoY - origemY) * e + arco

                // GPU-only durante o trajeto: sem updateViewLayout por frame.
                overlayView.translationX = posAtualX - layoutParams.x
                overlayView.translationY = posAtualY - layoutParams.y
                overlayView.rotation = if (direcaoX >= 0f) inclinacao else -inclinacao
                val respirar = 1f + 0.018f * sin((t * Math.PI * 2.0).toDouble()).toFloat()
                overlayView.scaleX = respirar
                overlayView.scaleY = 2f - respirar

                val agora = SystemClock.elapsedRealtime()
                if (agora - ultimoCallbackMovimentoMs > 60) {
                    ultimoCallbackMovimentoMs = agora
                    try { onMovimento?.invoke() } catch (_: Exception) {}
                }

                if (t >= 1f) {
                    consolidarPosicaoFinal()
                }
            }
            agendarProximoFrame()
        }
    }

    /**
     * Só mantém o Choreographer ativo enquanto há animação real (movimento, arrasto ou
     * dock). Fica totalmente parado quando o mascote está ocioso, eliminando o consumo
     * de 60fps em segundo plano.
     */
    private fun agendarProximoFrame() {
        if (!rodando || frameAgendado) return
        val precisaAnimar = emMovimento || arrastandoPeloUsuario
        if (!precisaAnimar) return
        frameAgendado = true
        choreographer.postFrameCallback(frameCallback)
    }

    private fun consolidarPosicaoFinal() {
        posAtualX = destinoX
        posAtualY = destinoY
        layoutParams.x = destinoX.toInt()
        layoutParams.y = destinoY.toInt()
        overlayView.translationX = 0f
        overlayView.translationY = 0f
        overlayView.rotation = 0f
        overlayView.scaleX = 1f
        overlayView.scaleY = 1f
        try { windowManager.updateViewLayout(overlayView, layoutParams) } catch (_: Exception) {}
        if (emMovimento) {
            emMovimento = false
            val especifico = callbackChegadaEspecifico
            callbackChegadaEspecifico = null
            try { especifico?.invoke() } catch (_: Exception) {}
            try { onChegou?.invoke() } catch (_: Exception) {}
        }
    }

    /** Easing quinto simétrico: acelera e freia sem ultrapassar a borda (ideal nos cantos). */
    private fun interpolacaoQuinticHumana(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return if (x < 0.5f) 16f * x * x * x * x * x
        else 1f - (-2f * x + 2f) * (-2f * x + 2f) * (-2f * x + 2f) * (-2f * x + 2f) * (-2f * x + 2f) / 2f
    }

    /** Mantido para compatibilidade: overshoot controlado usado em feedbacks curtos. */
    fun easeOutBack(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        val c1 = 1.20158f
        val c3 = c1 + 1f
        val p = x - 1f
        return 1f + c3 * p * p * p + c1 * p * p
    }

    fun iniciar() {
        if (rodando) return
        rodando = true
        jaAncoradoNoDock = false
        agendarProximoFrame()
    }

    fun moverPara(x: Float, y: Float, aoChegar: (() -> Unit)? = null) {
        if (com.seuprojeto.copilot.automation.engine.NotificationAndBatteryOptimizer.modoEconomiaAtivo) {
            aoChegar?.invoke()
            return
        }
        if (isDockedProvider?.invoke() == true && !arrastandoPeloUsuario) {
            emMovimento = false; callbackChegadaEspecifico = null
            overlayView.translationX = 0f; overlayView.translationY = 0f
            overlayView.rotation = 0f; overlayView.scaleX = 1f; overlayView.scaleY = 1f
            try { onAnchorRequested?.invoke() } catch (_: Exception) {}
            aoChegar?.invoke()
            return
        }
        val posRealX = layoutParams.x + overlayView.translationX
        val posRealY = layoutParams.y + overlayView.translationY
        if (emMovimento && x == destinoX && y == destinoY) {
            callbackChegadaEspecifico = aoChegar ?: callbackChegadaEspecifico
            return
        }
        origemX = posRealX
        origemY = posRealY
        posAtualX = posRealX
        posAtualY = posRealY
        val (cx, cy) = limitarAoCanto(x, y)
        destinoX = cx
        destinoY = cy
        val dx = cx - origemX
        val dy = cy - origemY
        val distancia = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        duracaoViagemMs = calcularDuracaoTrajetoHumano(dx, dy).toFloat()
        alturaArcoPx = (distancia * 0.07f).coerceIn(4f, 26f)
        direcaoX = dx
        // Inclinação maior em trajetos longos e horizontais; nos cantos é discreta.
        inclinacaoMaxGraus = (abs(dx) / 45f).coerceIn(0f, 5f)
        callbackChegadaEspecifico = aoChegar
        inicioViagemMs = SystemClock.elapsedRealtime()
        emMovimento = true
        agendarProximoFrame()
    }

    fun calcularDuracaoTrajetoHumano(dx: Float, dy: Float): Long {
        val distanciaPx = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        val msCalculado = ((distanciaPx / VELOCIDADE_HUMANA_PX_POR_SEG) * 1000f).toLong()
        return msCalculado.coerceIn(DURACAO_MINIMA_MS, DURACAO_MAXIMA_MS)
    }

    /** Mantem o mascote totalmente visivel, com folga nos cantos. */
    fun limitarAoCanto(x: Float, y: Float): Pair<Float, Float> {
        val (telaW, telaH) = tamanhosTela()
        val larguraTela = telaW.toFloat()
        val alturaTela = telaH.toFloat()
        val largura = layoutParams.width.coerceAtLeast(1).toFloat()
        val altura = layoutParams.height.coerceAtLeast(1).toFloat()
        val minX = FOLGA_CANTO_PX
        val minY = FOLGA_CANTO_PX
        val maxX = (larguraTela - largura - FOLGA_CANTO_PX).coerceAtLeast(minX)
        val maxY = (alturaTela - altura - FOLGA_CANTO_PX).coerceAtLeast(minY)
        return x.coerceIn(minX, maxX) to y.coerceIn(minY, maxY)
    }

    /** Encaixa suavemente em um canto (TOP_START/TOP_END/BOTTOM_START/BOTTOM_END/CENTER). */
    fun irParaCanto(canto: String) {
        val (telaW, telaH) = tamanhosTela()
        val larguraTela = telaW.toFloat()
        val alturaTela = telaH.toFloat()
        val largura = layoutParams.width.coerceAtLeast(1).toFloat()
        val altura = layoutParams.height.coerceAtLeast(1).toFloat()
        val (x, y) = when (canto.uppercase()) {
            "TOP_START", "SUPERIOR_ESQUERDO" -> FOLGA_CANTO_PX to FOLGA_CANTO_PX
            "TOP_END", "SUPERIOR_DIREITO" -> (larguraTela - largura - FOLGA_CANTO_PX) to FOLGA_CANTO_PX
            "BOTTOM_START", "INFERIOR_ESQUERDO" -> FOLGA_CANTO_PX to (alturaTela - altura - FOLGA_CANTO_PX)
            "BOTTOM_END", "INFERIOR_DIREITO" -> (larguraTela - largura - FOLGA_CANTO_PX) to (alturaTela - altura - FOLGA_CANTO_PX)
            else -> ((larguraTela - largura) / 2f) to ((alturaTela - altura) / 2f)
        }
        moverPara(x, y)
    }

    /** Reencaixa o mascote na nova orientação, sem perder posição relativa nem áudio. */
    fun sincronizarLimites(larguraTela: Int, alturaTela: Int) {
        val margem = FOLGA_CANTO_PX
        val maxX = (larguraTela - layoutParams.width - margem).coerceAtLeast(margem)
        val maxY = (alturaTela - layoutParams.height - margem).coerceAtLeast(margem)
        val cx = layoutParams.x.toFloat().coerceIn(margem, maxX)
        val cy = layoutParams.y.toFloat().coerceIn(margem, maxY)
        layoutParams.x = cx.toInt()
        layoutParams.y = cy.toInt()
        posAtualX = cx; posAtualY = cy
        destinoX = cx; destinoY = cy
        origemX = cx; origemY = cy
        emMovimento = false
        callbackChegadaEspecifico = null
        overlayView.translationX = 0f
        overlayView.translationY = 0f
        overlayView.rotation = 0f
        overlayView.scaleX = 1f
        overlayView.scaleY = 1f
    }

    fun sincronizarPosicaoAposArraste(x: Int, y: Int) {
        val (cx, cy) = limitarAoCanto(x.toFloat(), y.toFloat())
        posAtualX = cx; posAtualY = cy
        destinoX = cx; destinoY = cy
        origemX = cx; origemY = cy
        layoutParams.x = cx.toInt(); layoutParams.y = cy.toInt()
        emMovimento = false
        inicioViagemMs = SystemClock.elapsedRealtime()
        overlayView.translationX = 0f
        overlayView.translationY = 0f
        overlayView.rotation = 0f
        overlayView.scaleX = 1f
        overlayView.scaleY = 1f
        callbackChegadaEspecifico = null
    }

    fun setEconomiaAtiva(ativa: Boolean) {
        if (ativa && emMovimento) {
            layoutParams.x = (layoutParams.x + overlayView.translationX).toInt()
            layoutParams.y = (layoutParams.y + overlayView.translationY).toInt()
            overlayView.translationX = 0f
            overlayView.translationY = 0f
            overlayView.rotation = 0f
            overlayView.scaleX = 1f
            overlayView.scaleY = 1f
            callbackChegadaEspecifico = null
            posAtualX = layoutParams.x.toFloat()
            posAtualY = layoutParams.y.toFloat()
            destinoX = posAtualX; destinoY = posAtualY
            emMovimento = false
            try { windowManager.updateViewLayout(overlayView, layoutParams) } catch (_: Exception) {}
        }
    }

    fun parar() {
        rodando = false
        frameAgendado = false
        choreographer.removeFrameCallback(frameCallback)
    }
}
