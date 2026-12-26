package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.seuprojeto.copilot.domain.rpg.MasterProgressionSystem
import kotlin.math.cos
import kotlin.math.sin

/**
 * Efeitos 3D do mascote escalonados por nível REAL (1..25).
 * Quanto maior o nível, mais camadas visuais: aura, anéis, cometas,
 * partículas, raios elétricos e coroa estelar.
 */
data class EstagioVisualNivel(
    val estagio: Int,
    val nomeEstilo: String,
    val corPrimariaHex: String,
    val corSecundariaHex: String,
    val qtdAneisOrbitais: Int,
    val temAuraHexagonal: Boolean,
    val temHaloSuperior: Boolean,
    val temParticulasAscendentes: Boolean,
    val qtdCometasPorAnel: Int = 0,
    val temRaiosEletricos: Boolean = false,
    val temCoroaEstelar: Boolean = false,
    val intensidadeGlow: Float = 1f
)

object LevelEvolution3DVisualSystem {

    fun obterEstagioPorNivel(nivelReal: Int): EstagioVisualNivel = when {
        nivelReal >= 25 -> EstagioVisualNivel(
            8, "Ascensão Singular 25/25", "#FFFFFF", "#FF3DBE",
            6, true, true, true, 2, true, true, 1.9f
        )
        nivelReal >= 20 -> EstagioVisualNivel(
            7, "Imperador Quântico", "#FFD600", "#FF3DBE",
            5, true, true, true, 2, true, true, 1.6f
        )
        nivelReal >= 16 -> EstagioVisualNivel(
            6, "Sentinela Estelar", "#A855F7", "#00E5FF",
            4, true, true, true, 2, true, false, 1.4f
        )
        nivelReal >= 12 -> EstagioVisualNivel(
            5, "Singularidade Ômega", "#00E5FF", "#FFD600",
            3, true, true, true, 1, false, true, 1.3f
        )
        nivelReal >= 8 -> EstagioVisualNivel(
            4, "Soberano Astral", "#38BDF8", "#D500F9",
            3, true, true, true, 1, false, false, 1.2f
        )
        nivelReal >= 5 -> EstagioVisualNivel(
            3, "Guardião Quântico", "#00E5FF", "#00E676",
            2, true, false, false, 1, false, false, 1.0f
        )
        nivelReal >= 3 -> EstagioVisualNivel(
            2, "Sentinela Ciano", "#00E5FF", "#2962FF",
            1, false, false, false, 1, false, false, 0.9f
        )
        else -> EstagioVisualNivel(
            1, "Núcleo Tático", "#00B8D4", "#1E3A5F",
            0, false, false, false, 0, false, false, 0.8f
        )
    }

    // Paint/Path/Rect reutilizados por frame (desenho imediato sequencial, sem retenção).
    private val paintGlowReuse = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val paintStrokeReuse = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val paintFillReuse = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val pathReuse = Path()
    private val rectReuse = RectF()

    /** Desenha os anéis com cometas orbitando (usado atrás e na frente do corpo). */
    private fun desenharAneis(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        raioBase: Float,
        tempoSeg: Float,
        cor1: Int,
        cor2: Int,
        est: EstagioVisualNivel,
        frente: Boolean
    ) {
        val paintCometa = paintGlowReuse.apply { style = Paint.Style.FILL; shader = null }
        for (i in 0 until est.qtdAneisOrbitais) {
            val rot = if (i == 0) -22f else if (i == 1) 24f else (i - 1) * 18f
            val rx = raioBase * (1.35f + i * 0.14f)
            val ry = raioBase * (0.34f + i * 0.05f)
            val corAnel = if (i % 2 == 0) cor1 else cor2
            val save = canvas.save()
            canvas.rotate(rot, cx, cy)
            Engine3DLightingAndDepth.desenharAnelOrbital3D(
                canvas, cx, cy + i * 4f, rx, ry,
                tempoSeg * (1f + est.estagio * 0.06f) + i * 1.4f, corAnel, frente
            )

            // Cometas de energia percorrendo o anel.
            val cometas = minOf(2, est.qtdCometasPorAnel)
            for (c in 0 until cometas) {
                val ang = Math.toRadians(
                    (tempoSeg * (70.0 + c * 30.0) + c * 180.0 + i * 40.0)
                )
                val px = cx + (rx * cos(ang)).toFloat()
                val py = cy + i * 4f + (ry * sin(ang)).toFloat()
                val rBase = raioBase * (0.020f + est.estagio * 0.003f)
                paintCometa.color = Color.argb(70, Color.red(corAnel), Color.green(corAnel), Color.blue(corAnel))
                canvas.drawCircle(px, py, rBase * 2.6f, paintCometa)
                paintCometa.color = corAnel
                canvas.drawCircle(px, py, rBase, paintCometa)
            }
            canvas.restoreToCount(save)
        }
    }

    /** Raios elétricos que estalam ao redor do corpo (estágios altos). */
    private fun desenharRaios(canvas: Canvas, cx: Float, cy: Float, raioBase: Float, tempoSeg: Float, cor: Int) {
        val p = paintStrokeReuse.apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
            shader = null
            clearShadowLayer()
            color = Color.argb(170, Color.red(cor), Color.green(cor), Color.blue(cor))
        }
        val path = pathReuse.apply { reset() }
        for (k in 0 until 4) {
            val ang = Math.toRadians(k * 90.0 + tempoSeg * 40.0)
            val x0 = cx + (raioBase * 1.15f * cos(ang)).toFloat()
            val y0 = cy + (raioBase * 1.15f * sin(ang)).toFloat()
            val x1 = cx + (raioBase * 1.65f * cos(ang + 0.16)).toFloat()
            val y1 = cy + (raioBase * 1.65f * sin(ang + 0.16)).toFloat()
            val mx = (x0 + x1) / 2f + sin(tempoSeg * 9f + k) * raioBase * 0.16f
            val my = (y0 + y1) / 2f + cos(tempoSeg * 11f + k) * raioBase * 0.16f
            path.moveTo(x0, y0)
            path.lineTo(mx, my)
            path.lineTo(x1, y1)
        }
        canvas.drawPath(path, p)
    }

    fun desenharEfeitosNivelTraseiros(context: Context, canvas: Canvas, cx: Float, cy: Float, raioBase: Float, tempoSeg: Float) {
        val est = obterEstagioPorNivel(MasterProgressionSystem.obterNivel(context))
        val cor1 = Color.parseColor(est.corPrimariaHex)
        val cor2 = Color.parseColor(est.corSecundariaHex)

        // Brilho de fundo que cresce com o nível.
        val raioGlow = raioBase * (1.7f + est.estagio * 0.08f)
        val glow = paintGlowReuse.apply {
            style = Paint.Style.FILL
            shader = RadialGradient(
                cx, cy, raioGlow.coerceAtLeast(1f),
                intArrayOf(
                    Color.argb((38 * est.intensidadeGlow).toInt().coerceIn(0, 120), Color.red(cor1), Color.green(cor1), Color.blue(cor1)),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0.15f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, raioGlow, glow)

        if (est.temAuraHexagonal) {
            val pulso = 1f + sin(tempoSeg * 2.8f) * 0.05f
            val rHex = raioBase * 1.48f * pulso
            val hex = pathReuse.apply { reset() }
            for (i in 0 until 6) {
                val ang = Math.toRadians(i * 60.0 + tempoSeg * 18.0)
                val hx = cx + cos(ang).toFloat() * rHex
                val hy = cy + sin(ang).toFloat() * rHex
                if (i == 0) hex.moveTo(hx, hy) else hex.lineTo(hx, hy)
            }
            hex.close()
            val fill = paintFillReuse.apply {
                style = Paint.Style.FILL
                shader = RadialGradient(
                    cx, cy, rHex.coerceAtLeast(1f),
                    intArrayOf(Color.argb(48, Color.red(cor1), Color.green(cor1), Color.blue(cor1)), Color.TRANSPARENT),
                    floatArrayOf(0.2f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            val stroke = paintStrokeReuse.apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.6f
                shader = null
                clearShadowLayer()
                color = Color.argb(95, Color.red(cor1), Color.green(cor1), Color.blue(cor1))
            }
            canvas.drawPath(hex, fill)
            canvas.drawPath(hex, stroke)
        }

        desenharAneis(canvas, cx, cy, raioBase, tempoSeg, cor1, cor2, est, frente = true)

        if (est.temRaiosEletricos) {
            desenharRaios(canvas, cx, cy, raioBase, tempoSeg, cor2)
        }
    }

    fun desenharEfeitosNivelFrontais(context: Context, canvas: Canvas, cx: Float, cyCorpo: Float, cyCabeca: Float, raioBase: Float, tempoSeg: Float) {
        val est = obterEstagioPorNivel(MasterProgressionSystem.obterNivel(context))
        val cor1 = Color.parseColor(est.corPrimariaHex)
        val cor2 = Color.parseColor(est.corSecundariaHex)

        desenharAneis(canvas, cx, cyCorpo, raioBase, tempoSeg, cor1, cor2, est, frente = false)

        if (est.temHaloSuperior) {
            val halo = paintStrokeReuse.apply {
                style = Paint.Style.STROKE
                strokeWidth = 2.8f
                shader = null
                color = cor2
                setShadowLayer(10f, 0f, 0f, cor2)
            }
            // Halo duplo a partir do estágio 5.
            val halos = if (est.estagio >= 5) 2 else 1
            for (h in 0 until halos) {
                val flutuarY = cyCabeca - raioBase * (0.92f + h * 0.12f) + sin(tempoSeg * 4f + h) * 3f
                val largura = raioBase * (0.42f - h * 0.08f)
                halo.strokeWidth = 2.8f - h * 0.6f
                rectReuse.set(cx - largura, flutuarY - 6f, cx + largura, flutuarY + 6f)
                canvas.drawOval(rectReuse, halo)
            }
        }

        if (est.temParticulasAscendentes) {
            val p = paintFillReuse.apply { color = cor2; shader = null; clearShadowLayer() }
            val qtd = 6 + est.estagio * 2
            for (i in 0 until qtd) {
                val ciclo = (tempoSeg * 0.9f + i * 0.17f) % 1f
                val px = cx + sin(i * 2.1f + ciclo * 4f) * raioBase * 0.95f
                val py = cyCorpo + raioBase * 0.6f - ciclo * raioBase * 1.8f
                p.alpha = ((1f - ciclo) * 210).toInt().coerceIn(0, 255)
                p.color = if (i % 2 == 0) cor2 else cor1
                canvas.drawCircle(px, py, (3.2f + est.estagio * 0.3f) * (1f - ciclo * 0.4f), p)
            }
        }

        // Coroa estelar orbitando a cabeça (estágios altos).
        if (est.temCoroaEstelar) {
            val pEstrela = paintFillReuse.apply { color = cor1; shader = null; clearShadowLayer() }
            val qtd = 8
            for (i in 0 until qtd) {
                val ang = Math.toRadians(i * (360.0 / qtd) + tempoSeg * 55.0)
                val px = cx + (raioBase * 0.62f * cos(ang)).toFloat()
                val py = cyCabeca + (raioBase * 0.22f * sin(ang)).toFloat()
                pEstrela.alpha = 150 + (100 * (0.5f + 0.5f * sin(tempoSeg * 3f + i))).toInt()
                canvas.drawCircle(px, py, 2.4f + est.estagio * 0.2f, pEstrela)
            }
        }

        if (est.temRaiosEletricos) {
            desenharRaios(canvas, cx, cyCorpo, raioBase * 0.9f, tempoSeg + 0.7f, cor2)
        }
    }
}
