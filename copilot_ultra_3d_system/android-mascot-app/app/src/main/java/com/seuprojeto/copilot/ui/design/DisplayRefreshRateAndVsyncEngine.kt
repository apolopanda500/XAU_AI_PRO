package com.seuprojeto.copilot.ui.design

import android.app.Activity
import android.content.Context
import android.os.Build
import android.view.Choreographer
import android.view.Display
import android.view.Surface
import android.view.View
import android.view.WindowManager

/**
 * Motor de Sincronização VSYNC (60 Hz a 144 Hz).
 *
 * - Pede ao Android o modo de exibição de maior taxa suportado pelo hardware.
 * - Liga aceleração de GPU em camada dedicada para Views desenhadas em Canvas.
 * - Fornece um loop de animação acoplado ao Choreographer (pulso real do VSYNC),
 *   com deltaTime por frame e limitador opcional de FPS (Modo Eco = 30 FPS).
 * - Mede o FPS real entregue à tela para telemetria (aba Núcleo).
 *
 * Nenhuma alocação é feita dentro do loop de desenho.
 */
object DisplayRefreshRateAndVsyncEngine {

    @Volatile
    var hzAtualDisplay: Float = 60f
        private set

    @Volatile
    var fpsMedidoAoVivo: Int = 60
        private set

    /**
     * Limite de FPS aplicado aos loops vinculados.
     * 0 = sem limite (usa a taxa real do display, 60–144 Hz).
     * 30 = modo econômico real.
     */
    @Volatile
    var fpsAlvo: Int = 0
        private set

    private var framesContados = 0
    private var janelaInicioNs = 0L

    /** Solicita a maior taxa de atualização suportada e ativa aceleração de hardware. */
    fun habilitarAltaTaxaAtualizacao(activity: Activity) {
        try {
            val window = activity.window ?: return
            window.addFlags(WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED)

            val display: Display? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                activity.display
            } else {
                @Suppress("DEPRECATION")
                activity.windowManager.defaultDisplay
            }

            if (display != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val melhorModo = display.supportedModes.maxByOrNull { it.refreshRate }
                if (melhorModo != null && melhorModo.refreshRate > 0f) {
                    hzAtualDisplay = melhorModo.refreshRate
                    val params = window.attributes
                    params.preferredDisplayModeId = melhorModo.modeId
                    window.attributes = params
                }
            }
        } catch (_: Exception) {}
    }

    /** Define o teto de FPS para os loops vinculados (0 = ilimitado / taxa do display). */
    fun definirFpsAlvo(fps: Int) {
        fpsAlvo = if (fps <= 0) 0 else fps.coerceIn(15, 144)
    }

    /** Ativa aceleração de GPU em camada dedicada para Views Canvas pesadas. */
    fun otimizarViewParaGpu(view: View) {
        try {
            view.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        } catch (_: Exception) {}
    }

    /**
     * Loop de animação sincronizado ao VSYNC real do hardware (60–144 FPS),
     * ativo apenas enquanto a View está anexada e visível.
     *
     * [onFrame] recebe o deltaTime em segundos (0.001..0.05) — use-o para
     * avançar fases/animações sem depender de FPS fixo.
     */
    fun vincularLoopVsync(view: View, onFrame: (deltaSec: Float) -> Unit): Choreographer.FrameCallback {
        val choreographer = Choreographer.getInstance()
        var ultimoFrameNs = 0L
        var ultimoDesenhoNs = 0L

        val callback = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (!view.isAttachedToWindow) return

                if (ultimoFrameNs == 0L) ultimoFrameNs = frameTimeNanos
                val deltaSec = ((frameTimeNanos - ultimoFrameNs) / 1_000_000_000.0)
                    .toFloat().coerceIn(0.001f, 0.05f)
                ultimoFrameNs = frameTimeNanos

                val limite = fpsAlvo
                val deveDesenhar = if (limite <= 0) {
                    true
                } else {
                    val intervaloNs = 1_000_000_000L / limite
                    if (frameTimeNanos - ultimoDesenhoNs >= intervaloNs) {
                        ultimoDesenhoNs = frameTimeNanos
                        true
                    } else false
                }

                if (deveDesenhar && view.isShown) {
                    registrarFrame(frameTimeNanos)
                    onFrame(deltaSec)
                    view.invalidate()
                }

                choreographer.postFrameCallback(this)
            }
        }

        view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                ultimoFrameNs = 0L
                ultimoDesenhoNs = 0L
                choreographer.postFrameCallback(callback)
            }

            override fun onViewDetachedFromWindow(v: View) {
                choreographer.removeFrameCallback(callback)
            }
        })

        if (view.isAttachedToWindow) choreographer.postFrameCallback(callback)
        return callback
    }

    /** Contabiliza um frame desenhado (telemetria de FPS real). */
    fun registrarFrame(frameTimeNanos: Long = System.nanoTime()) {
        if (janelaInicioNs == 0L) {
            janelaInicioNs = frameTimeNanos
            framesContados = 0
            return
        }
        framesContados++
        val decorrido = frameTimeNanos - janelaInicioNs
        if (decorrido >= 1_000_000_000L) {
            fpsMedidoAoVivo = framesContados.coerceIn(0, 240)
            framesContados = 0
            janelaInicioNs = frameTimeNanos
        }
    }

    /** Texto pronto para telemetria: "Display: 120 Hz · Render: 118 FPS". */
    fun resumoTelemetria(): String =
        "Display: ${hzAtualDisplay.toInt()} Hz · Render: ${fpsMedidoAoVivo} FPS" +
            if (fpsAlvo > 0) " · Eco ${fpsAlvo} FPS" else ""

    /** Lê a taxa real do display sem alterar a janela (para View sem Activity). */
    fun detectarTaxaDisplay(context: Context) {
        try {
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val display: Display? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                context.display
            } else {
                @Suppress("DEPRECATION")
                wm.defaultDisplay
            }
            val melhor = display?.supportedModes?.maxByOrNull { it.refreshRate } ?: return
            if (melhor.refreshRate > 0f) hzAtualDisplay = melhor.refreshRate
        } catch (_: Exception) {}
    }
}
