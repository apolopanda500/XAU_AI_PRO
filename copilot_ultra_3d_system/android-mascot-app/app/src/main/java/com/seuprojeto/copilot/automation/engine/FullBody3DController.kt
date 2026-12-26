/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System - FullBody3DController (v3.0)
 * DESENVOLVEDOR & AUTOR: Henrique De Carvalho
 * CONTATO / WHATSAPP: +55 (21) 98315-8911
 * E-MAIL: rickjax123@gmail.com
 * PROPRIEDADE INTELECTUAL EXCLUSIVA - TODOS OS DIREITOS RESERVADOS
 * ============================================================================
 */
package com.seuprojeto.copilot.automation.engine

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

data class FullBodyPoseState(
    /** Fase da respiração torácica (-0.035f a +0.035f), ciclo ~16 respirações/min. */
    var respiracaoTorax: Float = 0f,
    /** Balanço do braço esquerdo em graus (-28f a +28f). */
    var balancoBracoEsq: Float = 0f,
    /** Balanço do braço direito em graus (-28f a +28f). */
    var balancoBracoDir: Float = 0f,
    /** Flexão dos joelhos em graus (0f a 15f). */
    var flexaoJoelhos: Float = 0f,
    /** Inclinação da cabeça no eixo X (pitch) em graus (-25f a +25f). */
    var inclinacaoCabecaX: Float = 0f,
    /** Inclinação da cabeça no eixo Y (yaw) em graus (-25f a +25f). */
    var inclinacaoCabecaY: Float = 0f,
    /** Flutuação vertical geral do corpo em pixels. */
    var flutuacaoVertical: Float = 0f
)

/**
 * Controlador de pose corporal completo (Zero-GC, independente de FPS).
 * Gerencia respiração, flutuação, balanço de braços, flexão de joelhos
 * e micro-movimentos de cabeça sincronizados com fala e deslocamento.
 */
class FullBody3DController {

    val pose = FullBodyPoseState()
    private var tempo = 0f

    companion object {
        private const val TWO_PI = (2.0 * PI).toFloat()
        private const val PERIODO_WRAP = TWO_PI * 120f
    }

    /** Atualiza todos os parâmetros de pose a cada frame (deltaTime em segundos). */
    fun atualizarCorpoCompleto(deltaTime: Float, emMovimento: Boolean, falando: Boolean) {
        val dt = deltaTime.coerceIn(0.0005f, 0.05f)
        tempo = (tempo + dt) % PERIODO_WRAP

        // Suavização exponencial independente da taxa de atualização (60–144 Hz)
        val alpha = 1f - exp(-10f * dt)

        // 1. Respiração torácica (~16 rpm) e flutuação gravitacional
        val alvoResp = sin(tempo * 1.7f) * 0.035f
        val alvoFlut = sin(tempo * 2.2f) * 12f
        pose.respiracaoTorax += (alvoResp - pose.respiracaoTorax) * alpha
        pose.flutuacaoVertical += (alvoFlut - pose.flutuacaoVertical) * alpha

        // 2. Braços, joelhos e cabeça conforme movimento e fala
        val alvoBracoEsq: Float
        val alvoBracoDir: Float
        val alvoJoelhos: Float
        val alvoCabecaX: Float
        val alvoCabecaY: Float

        if (emMovimento) {
            alvoBracoEsq = sin(tempo * 6f) * 28f
            alvoBracoDir = -sin(tempo * 6f) * 28f
            alvoJoelhos = (cos(tempo * 6f) * 15f).coerceAtLeast(0f)
            alvoCabecaX = sin(tempo * 6f) * 3.5f
            alvoCabecaY = cos(tempo * 3f) * 6f
        } else {
            val gestoFala = if (falando) sin(tempo * 9f) * 14f else 0f
            alvoBracoEsq = sin(tempo * 1.5f) * 4f + gestoFala
            alvoBracoDir = -sin(tempo * 1.5f) * 4f - gestoFala
            alvoJoelhos = sin(tempo * 1.7f) * 3f
            alvoCabecaX = if (falando) sin(tempo * 7.5f) * 6f else sin(tempo * 1.1f) * 2.5f
            alvoCabecaY = if (falando) cos(tempo * 4.2f) * 8f else sin(tempo * 0.8f) * 5f
        }

        pose.balancoBracoEsq += (alvoBracoEsq - pose.balancoBracoEsq) * alpha
        pose.balancoBracoDir += (alvoBracoDir - pose.balancoBracoDir) * alpha
        pose.flexaoJoelhos += (alvoJoelhos - pose.flexaoJoelhos) * alpha
        pose.inclinacaoCabecaX = (pose.inclinacaoCabecaX + (alvoCabecaX - pose.inclinacaoCabecaX) * alpha).coerceIn(-25f, 25f)
        pose.inclinacaoCabecaY = (pose.inclinacaoCabecaY + (alvoCabecaY - pose.inclinacaoCabecaY) * alpha).coerceIn(-25f, 25f)
    }

    fun resetarPose() {
        tempo = 0f
        pose.respiracaoTorax = 0f
        pose.balancoBracoEsq = 0f
        pose.balancoBracoDir = 0f
        pose.flexaoJoelhos = 0f
        pose.inclinacaoCabecaX = 0f
        pose.inclinacaoCabecaY = 0f
        pose.flutuacaoVertical = 0f
    }
}
