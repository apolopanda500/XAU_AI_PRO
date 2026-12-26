package com.seuprojeto.copilot.ui.design

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import com.seuprojeto.copilot.CopilotSettings

/**
 * Acoes cotidianas do mascote desenhadas ancoradas ao corpo no mesmo canvas
 * (mesmas coordenadas cx/cy/raio apos o translate do MascotAvatarView).
 * Assim, quando o mascote flutua ou e arrastado, tudo acompanha junto.
 */

enum class AcaoCotidianaMascote(val label: String) {
    LENDO_DADOS("Lendo dados"),
    TOMANDO_CAFE("Tomando cafe"),
    MEDITANDO_FLUTUANDO("Meditando"),
    PENSANDO_PROFUNDO("Pensando"),
    TREINANDO_GOLPES("Treinando"),
    ESCANEANDO_AMBIENTE("Escaneando"),
    BOCEJANDO_SONO("Dormindo / Zzz"),
    ACENANDO_DONO("Acenando")
}

object DailyLifeActionsFX {

    private val pCorpo = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pLinha = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val pTexto = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }

    fun desenharAcaoCotidiana(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        acao: AcaoCotidianaMascote,
        fase: Float
    ) {
        canvas.save()
        when (acao) {
            // Telas holográficas/radar respeitam o toggle "Mini telas / HUD":
            // desligado = nada de janela flutuante fixa ao lado do mascote.
            AcaoCotidianaMascote.LENDO_DADOS ->
                if (CopilotSettings.miniTelasAtivas) desenharHolograma(canvas, cx, cy, r, fase)
            AcaoCotidianaMascote.TOMANDO_CAFE -> desenharCafe(canvas, cx, cy, r, fase)
            AcaoCotidianaMascote.MEDITANDO_FLUTUANDO -> {
                // Sem anéis/ovais de meditação embaixo do mascote (contorno limpos)
            }
            AcaoCotidianaMascote.PENSANDO_PROFUNDO -> desenharPensamentos(canvas, cx, cy, r, fase)
            AcaoCotidianaMascote.TREINANDO_GOLPES -> desenharTreino(canvas, cx, cy, r, fase)
            AcaoCotidianaMascote.ESCANEANDO_AMBIENTE ->
                if (CopilotSettings.miniTelasAtivas) desenharRadar(canvas, cx, cy, r, fase)
            AcaoCotidianaMascote.BOCEJANDO_SONO -> desenharSono(canvas, cx, cy, r, fase)
            AcaoCotidianaMascote.ACENANDO_DONO -> desenharAceno(canvas, cx, cy, r, fase)
        }
        canvas.restore()
    }

    private fun desenharHolograma(canvas: Canvas, cx: Float, cy: Float, r: Float, fase: Float) {
        val hw = r * 1.05f
        val hh = r * 0.72f
        val ox = cx + r * 0.95f
        val oy = cy - r * 0.28f
        pCorpo.style = Paint.Style.FILL
        pCorpo.color = Color.argb(56, 0, 229, 255)
        canvas.drawRoundRect(RectF(ox, oy, ox + hw, oy + hh), r * 0.12f, r * 0.12f, pCorpo)
        pLinha.color = Color.argb(220, 0, 229, 255)
        pLinha.strokeWidth = r * 0.035f
        canvas.drawRoundRect(RectF(ox, oy, ox + hw, oy + hh), r * 0.12f, r * 0.12f, pLinha)
        // Linhas de dados rolando
        pLinha.strokeWidth = r * 0.03f
        for (i in 0 until 3) {
            val frac = ((fase * 1.7f + i * 0.33f) % 1f)
            val y = oy + hh * (0.25f + frac * 0.5f)
            val w = hw * (0.55f + 0.35f * kotlin.math.sin((fase + i) * 2.1f))
            pLinha.alpha = (255 * (1f - kotlin.math.abs(frac - 0.5f))).toInt().coerceIn(60, 230)
            canvas.drawLine(ox + hw * 0.12f, y, ox + hw * 0.12f + w, y, pLinha)
        }
        pLinha.alpha = 255
    }

    private fun desenharCafe(canvas: Canvas, cx: Float, cy: Float, r: Float, fase: Float) {
        val cupW = r * 0.52f
        val cupH = r * 0.36f
        val ox = cx + r * 0.62f
        val oy = cy + r * 0.28f
        // Vapor
        pLinha.color = Color.argb(180, 226, 232, 240)
        pLinha.strokeWidth = r * 0.035f
        for (i in 0 until 2) {
            val sx = ox + cupW * (0.3f + i * 0.4f)
            val path = Path()
            val base = oy - r * 0.06f
            path.moveTo(sx, base)
            for (k in 1..6) {
                val yy = base - (k / 6f) * r * 0.3f
                val xx = sx + kotlin.math.sin(fase * 3f + i * 2f + k * 0.9f) * r * 0.05f
                path.lineTo(xx, yy)
            }
            canvas.drawPath(path, pLinha)
        }
        // Xicara
        pCorpo.style = Paint.Style.FILL
        pCorpo.color = Color.parseColor("#E2E8F0")
        canvas.drawRoundRect(RectF(ox, oy, ox + cupW, oy + cupH), r * 0.09f, r * 0.09f, pCorpo)
        // Alca
        pLinha.color = Color.parseColor("#CBD5E1")
        pLinha.strokeWidth = r * 0.06f
        canvas.drawArc(RectF(ox + cupW - r * 0.02f, oy + cupH * 0.18f, ox + cupW + r * 0.3f, oy + cupH * 0.82f),
            -70f, 140f, false, pLinha)
    }

    private fun desenharMeditacao(canvas: Canvas, cx: Float, cy: Float, r: Float, fase: Float) {
        pLinha.color = Color.argb(170, 124, 77, 255)
        for (i in 0 until 3) {
            val p = ((fase * 0.9f + i * 0.33f) % 1f)
            val raio = r * (0.6f + p * 1.15f)
            pLinha.strokeWidth = r * (0.07f - p * 0.05f)
            pLinha.alpha = (200 * (1f - p)).toInt().coerceIn(20, 200)
            canvas.drawCircle(cx, cy + r * 0.35f, raio, pLinha)
        }
        pLinha.alpha = 255
    }

    private fun desenharPensamentos(canvas: Canvas, cx: Float, cy: Float, r: Float, fase: Float) {
        pCorpo.style = Paint.Style.FILL
        for (i in 0 until 3) {
            val p = ((fase * 0.6f) + i * 0.33f) % 1f
            val px = cx + r * 0.72f + i * r * 0.16f
            val py = cy - r * 0.55f - p * r * 0.45f
            pCorpo.color = Color.argb((140 + 90 * p).toInt(), 255, 255, 255)
            canvas.drawCircle(px, py, r * (0.055f + i * 0.035f), pCorpo)
        }
    }

    private fun desenharTreino(canvas: Canvas, cx: Float, cy: Float, r: Float, fase: Float) {
        pLinha.color = Color.argb(215, 255, 214, 0)
        pLinha.strokeWidth = r * 0.085f
        for (i in 0 until 2) {
            canvas.save()
            canvas.rotate(kotlin.math.sin(fase * 2.4f + i * Math.PI.toFloat()) * 28f, cx, cy)
            canvas.drawArc(RectF(cx - r * 1.35f, cy - r * 0.8f, cx + r * 1.35f, cy + r * 0.8f),
                if (i == 0) 205f else 25f, 65f, false, pLinha)
            canvas.restore()
        }
    }

    private fun desenharRadar(canvas: Canvas, cx: Float, cy: Float, r: Float, fase: Float) {
        val angulo = fase * 160f
        canvas.save()
        canvas.rotate(angulo, cx, cy - r * 0.15f)
        val path = Path()
        path.moveTo(cx, cy - r * 0.15f)
        path.lineTo(cx + r * 2.1f, cy - r * 0.15f - r * 0.62f)
        path.lineTo(cx + r * 2.1f, cy - r * 0.15f + r * 0.62f)
        path.close()
        pCorpo.style = Paint.Style.FILL
        pCorpo.color = Color.argb(46, 0, 229, 255)
        canvas.drawPath(path, pCorpo)
        canvas.restore()
        // Anel do radar
        pLinha.color = Color.argb(120, 0, 229, 255)
        pLinha.strokeWidth = r * 0.03f
        canvas.drawCircle(cx, cy - r * 0.15f, r * 1.9f, pLinha)
    }

    private fun desenharSono(canvas: Canvas, cx: Float, cy: Float, r: Float, fase: Float) {
        pTexto.color = Color.argb(235, 148, 163, 184)
        for (i in 0 until 3) {
            val p = ((fase * 0.75f) + i * 0.35f) % 1f
            val px = cx + r * 0.75f + i * r * 0.3f
            val py = cy - r * 0.45f - p * r * 0.6f
            pTexto.textSize = r * (0.24f + i * 0.12f)
            pTexto.alpha = (255 * (1f - p * 0.75f)).toInt().coerceIn(40, 255)
            canvas.drawText("Z", px, py, pTexto)
        }
        pTexto.alpha = 255
    }

    private fun desenharAceno(canvas: Canvas, cx: Float, cy: Float, r: Float, fase: Float) {
        pLinha.color = Color.argb(230, 0, 230, 118)
        pLinha.strokeWidth = r * 0.05f
        val baseX = cx + r * 1.15f
        val baseY = cy - r * 0.25f
        val amp = kotlin.math.sin(fase * 5f) * r * 0.16f
        for (i in 0 until 3) {
            val angulo = -35f + i * 35f + amp * 2f
            val len = r * 0.34f
            val rad = Math.toRadians(angulo.toDouble())
            canvas.drawLine(
                baseX, baseY,
                baseX + (kotlin.math.cos(rad) * len).toFloat(),
                baseY + (kotlin.math.sin(rad) * len).toFloat(),
                pLinha
            )
        }
    }
}
