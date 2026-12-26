package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.graphics.*
import kotlin.math.cos
import kotlin.math.sin

enum class DimensaoVisualAtiva(val codigo: String, val titulo: String, val nivelMinimo: Int) {
    DIM_3D("3D", "3D Volumétrico", 1),
    DIM_4D("4D", "4D Tesseract", 5),
    DIM_5D("5D", "5D Multiverso", 10)
}

/**
 * Motor Gráfico Gamer (Zero-GC per frame) para efeitos 3D, 4D (Hipercubo Tesseract)
 * e 5D (Portal Multiversal + Ondas de Choque + Raios Astrais) na Arena e no Mascote.
 */
object GamerEngine3D4D5DCore {

    private const val PREFS = "copilot_prefs"
    private const val KEY_DIMENSAO = "arena_dimensao_visual_ativa"

    // Pool pré-alocado de 48 partículas (evita Garbage Collector durante 60/120 FPS)
    private val partAngulos = FloatArray(48) { (it * 37.5f) % 360f }
    private val partRaios = FloatArray(48) { 0.16f + ((it * 17) % 36) / 100f }
    private val partVel = FloatArray(48) { 0.4f + ((it * 13) % 25) / 10f }

    private val paintCore = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val paintWire = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    fun obterDimensaoSelecionada(context: Context, nivelAtual: Int): DimensaoVisualAtiva {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val cod = sp.getString(KEY_DIMENSAO, "AUTO") ?: "AUTO"
        return when (cod) {
            "3D" -> DimensaoVisualAtiva.DIM_3D
            "4D" -> if (nivelAtual >= 5) DimensaoVisualAtiva.DIM_4D else DimensaoVisualAtiva.DIM_3D
            "5D" -> when {
                nivelAtual >= 10 -> DimensaoVisualAtiva.DIM_5D
                nivelAtual >= 5 -> DimensaoVisualAtiva.DIM_4D
                else -> DimensaoVisualAtiva.DIM_3D
            }
            else -> when {
                nivelAtual >= 10 -> DimensaoVisualAtiva.DIM_5D
                nivelAtual >= 5 -> DimensaoVisualAtiva.DIM_4D
                else -> DimensaoVisualAtiva.DIM_3D
            }
        }
    }

    fun definirDimensaoPreferida(context: Context, codigo: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DIMENSAO, codigo.uppercase())
            .apply()
    }

    /**
     * Renderiza o campo dimensional completo (3D, 4D Tesseract ou 5D Multiverso) no Canvas.
     */
    fun renderizarCampoDimensional(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        minDim: Float,
        faseDeg: Float,
        nivelAtual: Int,
        dimensao: DimensaoVisualAtiva
    ) {
        val corNebula = when (dimensao) {
            DimensaoVisualAtiva.DIM_5D -> Color.parseColor("#2A1042")
            DimensaoVisualAtiva.DIM_4D -> Color.parseColor("#181B44")
            DimensaoVisualAtiva.DIM_3D -> Color.parseColor("#0D1B36")
        }
        // Glow radial suave (sem quadrado opaco) para não criar borda escura no mascote
        paintCore.shader = RadialGradient(
            cx, cy, minDim * 0.58f,
            intArrayOf(Color.argb(90, Color.red(corNebula), Color.green(corNebula), Color.blue(corNebula)), Color.TRANSPARENT),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, minDim * 0.58f, paintCore)
        paintCore.shader = null

        val qtdParticulas = when (dimensao) {
            DimensaoVisualAtiva.DIM_5D -> 48
            DimensaoVisualAtiva.DIM_4D -> 32
            DimensaoVisualAtiva.DIM_3D -> 18
        }
        for (i in 0 until qtdParticulas) {
            val ang = Math.toRadians((partAngulos[i] + faseDeg * partVel[i] * 0.25).toDouble())
            val r = minDim * partRaios[i]
            val px = cx + (r * cos(ang)).toFloat()
            val py = cy + (r * 0.74f * sin(ang)).toFloat()
            val alpha = (95 + ((i * 29 + faseDeg.toInt()) % 145)).coerceIn(70, 240)
            paintCore.color = when {
                dimensao == DimensaoVisualAtiva.DIM_5D && i % 3 == 0 -> Color.argb(alpha, 250, 204, 21)
                dimensao != DimensaoVisualAtiva.DIM_3D && i % 2 == 0 -> Color.argb(alpha, 192, 132, 252)
                else -> Color.argb(alpha, 0, 229, 255)
            }
            canvas.drawCircle(px, py, if (i % 5 == 0) 2.4f else 1.4f, paintCore)
        }

        val aneis = when (dimensao) {
            DimensaoVisualAtiva.DIM_5D -> 4
            DimensaoVisualAtiva.DIM_4D -> 3
            DimensaoVisualAtiva.DIM_3D -> 2
        }
        for (a in 1..aneis) {
            val rx = minDim * (0.15f + a * 0.075f)
            val ry = rx * 0.60f
            paintWire.strokeWidth = if (a == aneis) 2.4f else 1.5f
            paintWire.color = when (dimensao) {
                DimensaoVisualAtiva.DIM_5D -> Color.argb(120, 250, 204, 21)
                DimensaoVisualAtiva.DIM_4D -> Color.argb(115, 168, 85, 247)
                DimensaoVisualAtiva.DIM_3D -> Color.argb(95, 0, 229, 255)
            }
            canvas.save()
            val dir = if (a % 2 == 0) 0.5f else -0.4f
            canvas.rotate((faseDeg * dir) + a * 26f, cx, cy)
            canvas.drawOval(RectF(cx - rx, cy - ry, cx + rx, cy + ry), paintWire)
            canvas.restore()
        }

        if (dimensao == DimensaoVisualAtiva.DIM_4D || dimensao == DimensaoVisualAtiva.DIM_5D) {
            desenharTesseract4D(
                canvas = canvas, cx = cx, cy = cy,
                raioBase = minDim * 0.165f, faseDeg = faseDeg,
                corHex = if (dimensao == DimensaoVisualAtiva.DIM_5D) "#FACC15" else "#A855F7"
            )
        }

        if (dimensao == DimensaoVisualAtiva.DIM_5D) {
            val ondaProg = (faseDeg % 120f) / 120f
            val rOnda = minDim * (0.09f + ondaProg * 0.36f)
            paintWire.strokeWidth = (3.2f * (1f - ondaProg)).coerceAtLeast(0.8f)
            paintWire.color = Color.argb(((1f - ondaProg) * 180).toInt(), 236, 72, 153)
            canvas.drawCircle(cx, cy, rOnda, paintWire)

            paintWire.strokeWidth = 1.8f
            for (r in 0 until 16) {
                val angR = Math.toRadians((r * 22.5 + faseDeg * 0.7))
                paintWire.color = Color.argb(110, 250, 204, 21)
                canvas.drawLine(
                    cx + (minDim * 0.085f * cos(angR)).toFloat(),
                    cy + (minDim * 0.085f * sin(angR)).toFloat(),
                    cx + (minDim * 0.185f * cos(angR)).toFloat(),
                    cy + (minDim * 0.185f * sin(angR)).toFloat(),
                    paintWire
                )
            }
        }
    }

    private fun desenharTesseract4D(
        canvas: Canvas, cx: Float, cy: Float, raioBase: Float, faseDeg: Float, corHex: String
    ) {
        val rad = Math.toRadians(faseDeg.toDouble())
        val resp4D = 0.48f + 0.12f * sin(rad * 1.5).toFloat()
        val extX = FloatArray(4); val extY = FloatArray(4)
        val intX = FloatArray(4); val intY = FloatArray(4)
        for (i in 0 until 4) {
            val aExt = rad + i * (Math.PI / 2.0)
            extX[i] = cx + (raioBase * cos(aExt)).toFloat()
            extY[i] = cy + (raioBase * 0.72f * sin(aExt)).toFloat()
            val aInt = -rad * 1.35 + i * (Math.PI / 2.0)
            intX[i] = cx + (raioBase * resp4D * cos(aInt)).toFloat()
            intY[i] = cy + (raioBase * resp4D * 0.72f * sin(aInt)).toFloat()
        }
        val cor = Color.parseColor(corHex)
        paintWire.strokeWidth = 2.0f
        paintWire.color = Color.argb(185, Color.red(cor), Color.green(cor), Color.blue(cor))
        for (i in 0 until 4) {
            val next = (i + 1) % 4
            canvas.drawLine(extX[i], extY[i], extX[next], extY[next], paintWire)
            canvas.drawLine(intX[i], intY[i], intX[next], intY[next], paintWire)
            canvas.drawLine(extX[i], extY[i], intX[i], intY[i], paintWire)
        }
    }
}
