/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Armas Equipadas & Movimentos Divertidos)
 * ============================================================================
 * O mascote SACa suas armas equipadas na mao e executa acrobacias
 * espontaneas (pirueta, golpe de espada, disparo de energia, dança, malabarismo).
 *
 * Toda desenho acontece DENTRO do frame do corpo principal (cx, cy, raio),
 * garantindo ancoragem total: onde o corpo flutuar, a arma flutua junto.
 * ============================================================================
 */
package com.seuprojeto.copilot.ui.design

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.RadialGradient
import android.graphics.Shader

object MascotWeaponsAndMovesFX {

    private val paintArma = Paint(Paint.ANTI_ALIAS_FLAG)
    private val paintBrilho = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val paintAura = Paint(Paint.ANTI_ALIAS_FLAG)
    private var auraShader: RadialGradient? = null
    private var auraKey = ""

    enum class ArmaMascote(val nome: String, val nivelMinimo: Int) {
        NENHUMA("Maos Livres", 1),
        LAMINA_PLASMA("Lamina de Plasma Ciano", 2),
        CAJADO_QUANTICO("Cajado Quantico Orbital", 4),
        CANHAO_PULSO("Canhao de Pulso Neon", 6),
        ESPADA_DRAGAO("Espada Solar do Dragao", 10),
        FOICE_OMEGA("Foice Dimensional Omega", 15);

        val ativaNoNivel: Boolean
            get() = nivelMinimo <= 10
    }

    enum class MovimentoDivertido {
        NENHUM,
        PIRUETA_360,
        GOLPE_ESPADA,
        DISPARO_ENERGIA,
        DANCINHA_VITORIA,
        MALABARISMO_ORBE,
        SALTO_ACROBATICO,
        ONDA_ENERGIA,
        DASH_LATERAL,
        GIRO_DUPLO,
        POSE_HEROI,
        TELEPORTE_FAKE,
        FLUTUAR,
        BALANCO_SUAVE,
        PULO_DUPLO
    }

    /**
     * Desenha a arma equipada na mao do mascote e aplica o movimento divertido.
     * cx/cy/raio = coordenadas relativas do corpo (0,0 = centro do corpo).
     */
    fun desenharArmaEMovimento(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        raio: Float,
        arma: ArmaMascote,
        movimento: MovimentoDivertido,
        progressoMovimento: Float, // 0.0f a 1.0f
        faseRespiracao: Float
    ) {
        canvas.save()
        canvas.translate(cx, cy)

        var anguloArmaExtra = 0f
        var escalaGolpe = 1.0f

        when (movimento) {
            MovimentoDivertido.PIRUETA_360 -> {
                canvas.rotate(progressoMovimento * 360f)
            }

            MovimentoDivertido.GOLPE_ESPADA -> {
                anguloArmaExtra = (kotlin.math.sin(progressoMovimento * kotlin.math.PI.toFloat()) * 135f)
                escalaGolpe = 1.25f
                desenharRastroCorte(canvas, raio, progressoMovimento)
            }

            MovimentoDivertido.DISPARO_ENERGIA -> {
                desenharProjetilEnergia(canvas, raio, progressoMovimento)
            }

            MovimentoDivertido.DANCINHA_VITORIA -> {
                val balanco = kotlin.math.sin(progressoMovimento * 18f) * 14f
                canvas.rotate(balanco)
                anguloArmaExtra = -35f + kotlin.math.sin(progressoMovimento * 24f) * 20f
            }

            MovimentoDivertido.MALABARISMO_ORBE -> {
                desenharMalabarismoOrbes(canvas, raio, progressoMovimento)
            }

            MovimentoDivertido.SALTO_ACROBATICO -> {
                val saltoY = -kotlin.math.sin(progressoMovimento * kotlin.math.PI.toFloat()) * (raio * 0.8f)
                canvas.translate(0f, saltoY)
                canvas.rotate(progressoMovimento * 360f)
            }

            MovimentoDivertido.NENHUM -> {
                anguloArmaExtra = kotlin.math.sin(faseRespiracao * 2f) * 8f
            }
            MovimentoDivertido.ONDA_ENERGIA -> { desenharProjetilEnergia(canvas, raio, progressoMovimento); anguloArmaExtra = -20f }
            MovimentoDivertido.DASH_LATERAL -> { canvas.translate(kotlin.math.sin(progressoMovimento * kotlin.math.PI.toFloat()) * raio * 0.8f, 0f) }
            MovimentoDivertido.GIRO_DUPLO -> { canvas.rotate(progressoMovimento * 720f) }
            MovimentoDivertido.POSE_HEROI -> { canvas.rotate(kotlin.math.sin(progressoMovimento * kotlin.math.PI.toFloat()) * -8f); anguloArmaExtra = -45f }
            MovimentoDivertido.TELEPORTE_FAKE -> { val a = if (progressoMovimento < 0.5f) 1f-progressoMovimento*2f else (progressoMovimento-0.5f)*2f; canvas.scale(0.8f+a*0.2f,0.8f+a*0.2f) }
            MovimentoDivertido.FLUTUAR -> { canvas.translate(0f, -kotlin.math.sin(progressoMovimento * kotlin.math.PI.toFloat()*2f) * raio*0.25f) }
            MovimentoDivertido.BALANCO_SUAVE -> { canvas.rotate(kotlin.math.sin(progressoMovimento * 12f) * 10f) }
            MovimentoDivertido.PULO_DUPLO -> { val t = progressoMovimento; val hop = if (t<0.5f) kotlin.math.sin(t*2f*kotlin.math.PI.toFloat()) else kotlin.math.sin((t-0.5f)*2f*kotlin.math.PI.toFloat())*0.7f; canvas.translate(0f, -hop*raio*0.9f) }
            else -> { anguloArmaExtra = kotlin.math.sin(faseRespiracao * 2f) * 8f }
        }

        // 2. Desenha a arma equipada na mao direita do mascote
        if (arma != ArmaMascote.NENHUMA && raio >= 34f) {
            canvas.save()
            canvas.translate(raio * 0.78f, raio * 0.15f)
            canvas.rotate(-25f + anguloArmaExtra)
            canvas.scale(escalaGolpe, escalaGolpe)

            // Aura de energia atrás da arma (shader cacheado)
            val aKey = "${raio.toInt()}|${arma.name}"
            if (auraShader == null || auraKey != aKey) {
                auraShader = RadialGradient(
                    0f, 0f, raio * 0.30f,
                    intArrayOf(Color.argb(45, 120, 230, 255), Color.TRANSPARENT),
                    null, Shader.TileMode.CLAMP
                )
                auraKey = aKey
            }
            paintAura.shader = auraShader
            canvas.drawCircle(0f, 0f, raio * 0.30f, paintAura)

            when (arma) {
                ArmaMascote.LAMINA_PLASMA -> desenharLaminaPlasma(canvas, raio, Color.parseColor("#00E5FF"))
                ArmaMascote.ESPADA_DRAGAO -> desenharLaminaPlasma(canvas, raio * 1.15f, Color.parseColor("#FF5252"))
                ArmaMascote.CAJADO_QUANTICO -> desenharCajadoQuantico(canvas, raio, faseRespiracao)
                ArmaMascote.CANHAO_PULSO -> desenharCanhaoPulso(canvas, raio)
                ArmaMascote.FOICE_OMEGA -> desenharFoiceOmega(canvas, raio)
                ArmaMascote.NENHUMA -> { /* nada */ }
            }
            canvas.restore()
        }

        canvas.restore()
    }

    private fun desenharLaminaPlasma(canvas: Canvas, raio: Float, corLamina: Int) {
        // Cabo discreto
        paintArma.color = Color.parseColor("#334155")
        canvas.drawRoundRect(-4f, -8f, 4f, 14f, 3f, 3f, paintArma)
        // Guarda curta
        paintArma.color = Color.parseColor("#FFD600")
        canvas.drawRect(-9f, -12f, 9f, -8f, paintArma)

        // Lâmina fina com núcleo branco (sem bloco azul)
        paintArma.style = Paint.Style.STROKE
        paintArma.strokeCap = Paint.Cap.ROUND
        paintArma.strokeWidth = 7f
        paintArma.color = Color.argb(110, Color.red(corLamina), Color.green(corLamina), Color.blue(corLamina))
        canvas.drawLine(0f, -12f, 0f, -raio * 1.20f, paintArma)
        paintArma.strokeWidth = 3.5f
        paintArma.color = corLamina
        canvas.drawLine(0f, -12f, 0f, -raio * 1.22f, paintArma)
        paintArma.strokeWidth = 1.4f
        paintArma.color = Color.WHITE
        canvas.drawLine(0f, -13f, 0f, -raio * 1.14f, paintArma)
        paintArma.style = Paint.Style.FILL
        // Ponta luminosa
        paintArma.color = Color.WHITE
        canvas.drawCircle(0f, -raio * 1.24f, 2.6f, paintArma)
    }

    private fun desenharCajadoQuantico(canvas: Canvas, raio: Float, fase: Float) {
        paintArma.color = Color.parseColor("#7C4DFF")
        canvas.drawRect(-4f, -raio * 1.2f, 4f, raio * 0.6f, paintArma)

        val pulso = 10f + kotlin.math.sin(fase * 5f) * 3f
        paintArma.color = Color.parseColor("#00E5FF")
        canvas.drawCircle(0f, -raio * 1.32f, pulso, paintArma)
        paintArma.color = Color.WHITE
        canvas.drawCircle(0f, -raio * 1.32f, pulso * 0.45f, paintArma)
    }

    private fun desenharCanhaoPulso(canvas: Canvas, raio: Float) {
        paintArma.color = Color.parseColor("#1E293B")
        canvas.drawRoundRect(-10f, -raio * 0.65f, 12f, 14f, 8f, 8f, paintArma)

        paintArma.color = Color.parseColor("#00E676")
        canvas.drawCircle(1f, -raio * 0.65f, 7f, paintArma)
    }

    private fun desenharFoiceOmega(canvas: Canvas, raio: Float) {
        paintArma.color = Color.parseColor("#475569")
        canvas.drawRect(-4f, -raio * 1.3f, 4f, raio * 0.7f, paintArma)

        paintBrilho.color = Color.parseColor("#D500F9")
        paintBrilho.strokeWidth = 9f
        canvas.drawArc(
            RectF(-raio * 0.9f, -raio * 1.55f, raio * 0.3f, -raio * 0.85f),
            180f, 150f, false, paintBrilho
        )
    }

    private fun desenharRastroCorte(canvas: Canvas, raio: Float, progresso: Float) {
        val alpha = ((1f - progresso) * 200f).toInt().coerceIn(0, 255)
        paintBrilho.color = Color.argb(alpha, 0, 229, 255)
        paintBrilho.strokeWidth = 14f
        canvas.drawArc(
            RectF(-raio * 1.5f, -raio * 1.5f, raio * 1.5f, raio * 1.5f),
            -60f, 140f, false, paintBrilho
        )
    }

    private fun desenharProjetilEnergia(canvas: Canvas, raio: Float, progresso: Float) {
        val dist = raio * (0.9f + progresso * 2.2f)
        val alpha = ((1f - progresso) * 255f).toInt().coerceIn(0, 255)
        paintArma.color = Color.argb(alpha, 0, 230, 118)
        canvas.drawCircle(dist, 0f, 12f, paintArma)

        paintArma.color = Color.argb(alpha, 255, 255, 255)
        canvas.drawCircle(dist, 0f, 5f, paintArma)
    }

    private fun desenharMalabarismoOrbes(canvas: Canvas, raio: Float, progresso: Float) {
        val cores = intArrayOf(Color.CYAN, Color.YELLOW, Color.MAGENTA)
        for (i in 0..2) {
            val ang = (progresso * 6.28f) + (i * 2.09f)
            val ox = kotlin.math.cos(ang) * raio * 0.95f
            val oy = -raio * 0.9f + kotlin.math.sin(ang) * raio * 0.55f
            paintArma.color = cores[i]
            canvas.drawCircle(ox, oy, 8f, paintArma)
        }
    }
}
