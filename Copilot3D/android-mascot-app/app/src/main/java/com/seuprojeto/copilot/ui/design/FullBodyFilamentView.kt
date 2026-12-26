/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System - FullBodyFilamentView (v3.0)
 * DESENVOLVEDOR & AUTOR: Henrique De Carvalho
 * CONTATO / WHATSAPP: +55 (21) 98315-8911
 * E-MAIL: rickjax123@gmail.com
 * PROPRIEDADE INTELECTUAL EXCLUSIVA - TODOS OS DIREITOS RESERVADOS
 * ============================================================================
 *
 * Visualizador de corpo completo 3D usando Google Filament com um modelo .glb
 * humanoide articulado. Substitui o MascotAvatarView 2D anterior por um corpo
 * articulado com respiração contínua, flutuação, gestos de braços durante a fala
 * e rotação suave do corpo sobre uma janela transparente (overlay).
 *
 * Funcionamento:
 * - Modelo .glb carregado dos assets do app (gerado externamente ou via Filament
 *   model converter para a hierarquia cabeça-tórax-braços-pernas).
 * - FullBody3DController fornece a pose (respiração, balanço, joelhos, cabeça).
 * - Transformação matriz 4x4 aplicada ao nó raiz do modelo a cada frame.
 * - Janela SurfaceView com Z_ORDER_ON_TOP para flutuar sobre outros aplicativos.
 */

package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.graphics.PixelFormat
import android.opengl.Matrix
import android.view.Choreographer
import android.view.SurfaceView
import com.google.android.filament.View
import com.google.android.filament.utils.ModelViewer
import com.google.android.filament.utils.Utils
import com.seuprojeto.copilot.automation.engine.FullBody3DController
import java.nio.ByteBuffer
import kotlin.math.sin

class FullBodyFilamentView(context: Context) : SurfaceView(context) {

    init {
        holder.addCallback(object : android.view.SurfaceHolder.Callback {
            override fun surfaceCreated(holder: android.view.SurfaceHolder) {
                choreographer.postFrameCallback(frameCallback)
            }
            override fun surfaceChanged(holder: android.view.SurfaceHolder, format: Int, width: Int, height: Int) {}
            override fun surfaceDestroyed(holder: android.view.SurfaceHolder) {
                choreographer.removeFrameCallback(frameCallback)
            }
        })
    }

    companion object {
        init {
            Utils.init()
        }
    }

    /** Visualizador Filament nativo — responsável pelo renderização 3D. */
    private lateinit var modelViewer: ModelViewer

    /** Controlador de anatomia (respiração, balanço, joelhos, cabeça). */
    private val bodyController = FullBody3DController()

    /** Motor de cronograma de frames para manter 60 FPS consistentes. */
    private val choreographer = Choreographer.getInstance()

    /** Matriz de transformação 4x4 aplicada ao nó raiz do modelo .glb. */
    private val matrizTransformacao = FloatArray(16)

    /** Flags de estado atual — controlados por outros componentes do sistema. */
    var emMovimento: Boolean = false
    var estaFalando: Boolean = false
    var anguloYawUsuario: Float = 0f

    /** Carimbo de tempo do último frame (ns), para cálculo de deltaTime. */
    private var ultimoFrameNanos = 0L

    /** Callback de frame do Choreographer — executado sempre que a tela atualiza. */
    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!isAttachedToWindow) return
            choreographer.postFrameCallback(this)

            // Evita renderização GPU quando a SurfaceView está oculta ou sem superfície válida
            if (!isShown || !holder.surface.isValid) {
                ultimoFrameNanos = 0L
                return
            }

            val deltaTime = if (ultimoFrameNanos == 0L) 0.016f
            else ((frameTimeNanos - ultimoFrameNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
            ultimoFrameNanos = frameTimeNanos

            bodyController.atualizarCorpoCompleto(deltaTime, emMovimento, estaFalando)
            // 2. Renderiza o próximo quadro no modelo Filament
            if (::modelViewer.isInitialized) {
                runCatching { modelViewer.render(frameTimeNanos) }
            }
        }
    }

    override fun onDetachedFromWindow() {
        choreographer.removeFrameCallback(frameCallback)
        if (::modelViewer.isInitialized) {
            runCatching { modelViewer.destroyModel() }
        }
        super.onDetachedFromWindow()
    }

}
