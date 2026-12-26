package com.seuprojeto.copilot.ui.design

import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.sin

/** Iluminação e perspectiva 3D real Zero-GC para cards, gráficos e mascote. */
object Engine3DLightingAndDepth {

    // Scratch reutilizado a cada frame (60–144 Hz): zero alocação no loop de desenho.
    private val paintSombra = Paint(Paint.ANTI_ALIAS_FLAG)
    private val paintAnel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.6f
    }
    private val paintPart = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val rectTmp = RectF()
    private val cameraTmp = Camera()
    private val matrixTmp = Matrix()
    private var cachedSombraShader: RadialGradient? = null
    private var lastSombraCx = Float.NaN
    private var lastSombraBaseY = Float.NaN
    private var lastSombraRxKey = Int.MIN_VALUE

    fun desenharSombraFlutuacao3D(canvas: Canvas, cx: Float, baseY: Float, raio: Float, faseFlutuacao: Float) {
        val escalaSombra = 1f - (sin(faseFlutuacao) * 0.14f)
        val rx = (raio * 0.85f * escalaSombra).coerceAtLeast(1f)
        val ry = (raio * 0.20f * escalaSombra).coerceAtLeast(1f)
        val rxKey = (rx * 2f).toInt()
        if (cachedSombraShader == null || cx != lastSombraCx || baseY != lastSombraBaseY || rxKey != lastSombraRxKey) {
            lastSombraCx = cx
            lastSombraBaseY = baseY
            lastSombraRxKey = rxKey
            cachedSombraShader = RadialGradient(
                cx, baseY, rx,
                intArrayOf(Color.argb(130, 0, 229, 255), Color.argb(55, 0, 140, 255), Color.TRANSPARENT),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        paintSombra.shader = cachedSombraShader
        rectTmp.set(cx - rx, baseY - ry, cx + rx, baseY + ry)
        canvas.drawOval(rectTmp, paintSombra)
        paintSombra.shader = null
    }

    fun criarShaderEsfera3D(cx: Float, cy: Float, raio: Float, corBase: Int, corBrilho: Int): Shader {
        val luzX = cx - raio * 0.35f
        val luzY = cy - raio * 0.38f
        val corSombraProfunda = Color.rgb(
            (Color.red(corBase) * 0.28f).toInt(),
            (Color.green(corBase) * 0.32f).toInt(),
            (Color.blue(corBase) * 0.45f).toInt()
        )
        return RadialGradient(
            luzX, luzY, (raio * 1.45f).coerceAtLeast(1f),
            intArrayOf(corBrilho, corBase, corSombraProfunda),
            floatArrayOf(0.0f, 0.48f, 1.0f),
            Shader.TileMode.CLAMP
        )
    }

    /**
     * Função disponível para superfícies 3D. No mascote canônico ela NÃO é usada:
     * a regra do projeto proíbe anel externo e partículas orbitais extras.
     */
    fun desenharAnelOrbital3D(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        raioX: Float,
        raioY: Float,
        anguloTempo: Float,
        corNeon: Int,
        apenasMetadeTraseira: Boolean
    ) {
        paintAnel.color = Color.argb(if (apenasMetadeTraseira) 85 else 195, Color.red(corNeon), Color.green(corNeon), Color.blue(corNeon))
        rectTmp.set(cx - raioX, cy - raioY, cx + raioX, cy + raioY)
        val startAngle = if (apenasMetadeTraseira) 180f else 0f
        canvas.drawArc(rectTmp, startAngle, 180f, false, paintAnel)

        val rad = anguloTempo * 2.2f
        val sen = sin(rad)
        val naFrente = sen >= 0f
        if (naFrente != apenasMetadeTraseira) {
            val px = cx + cos(rad) * raioX
            val py = cy + sen * raioY
            val raioParticula = if (naFrente) 5.2f else 3.0f
            paintPart.setShadowLayer(8f, 0f, 0f, corNeon)
            canvas.drawCircle(px, py, raioParticula, paintPart)
        }
    }

    fun aplicarPerspectiva3D(canvas: Canvas, cx: Float, cy: Float, rotXDeg: Float, rotYDeg: Float) {
        matrixTmp.reset()
        cameraTmp.save()
        cameraTmp.rotateX(rotXDeg)
        cameraTmp.rotateY(rotYDeg)
        cameraTmp.getMatrix(matrixTmp)
        cameraTmp.restore()
        matrixTmp.preTranslate(-cx, -cy)
        matrixTmp.postTranslate(cx, cy)
        canvas.concat(matrixTmp)
    }
}
