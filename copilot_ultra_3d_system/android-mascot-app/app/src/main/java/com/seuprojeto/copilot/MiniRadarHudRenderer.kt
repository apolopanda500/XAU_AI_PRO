package com.seuprojeto.copilot

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.SweepGradient
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * HUD de mini-radar desenhado no canvas do mascote (10/10 — Zero-GC no onDraw).
 */
object MiniRadarHudRenderer {

    private val SWEEP_SHADER = SweepGradient(
        0f, 0f,
        intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(48, 0, 229, 255)),
        floatArrayOf(0f, 0.78f, 1.0f)
    )

    private val paintAnel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
    }
    private val paintVarredura = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader = SWEEP_SHADER
    }
    private val paintPing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val paintGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    fun desenharHudRadar(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        raioExterno: Float,
        pings: List<RadarPing>,
        tempoSegundos: Float,
        modoDormirOuEconomia: Boolean
    ) {
        if (modoDormirOuEconomia || pings.isEmpty() || raioExterno <= 8f) return

        canvas.save()
        canvas.translate(cx, cy)

        paintAnel.color = Color.argb(60, 0, 229, 255)
        paintAnel.strokeWidth = maxOf(1.5f, raioExterno * 0.03f)
        canvas.drawCircle(0f, 0f, raioExterno, paintAnel)
        paintAnel.color = Color.argb(32, 0, 229, 255)
        canvas.drawCircle(0f, 0f, raioExterno * 0.66f, paintAnel)
        paintAnel.color = Color.argb(22, 0, 229, 255)
        canvas.drawCircle(0f, 0f, raioExterno * 0.38f, paintAnel)

        val anguloVarredura = (tempoSegundos * 75f) % 360f
        canvas.save()
        canvas.rotate(anguloVarredura)
        canvas.drawCircle(0f, 0f, raioExterno, paintVarredura)
        canvas.restore()

        val pulso = sin(tempoSegundos * 6.0).toFloat() * 0.5f + 0.5f
        val limite = min(10, pings.size)
        for (i in 0 until limite) {
            val ping = pings[i]
            val rad = Math.toRadians(ping.angleDeg.toDouble())
            val dist = raioExterno * ping.distance.coerceIn(0.22f, 0.92f)
            val px = (cos(rad) * dist).toFloat()
            val py = (sin(rad) * dist).toFloat()

            val sevWeight = when (ping.severity.lowercase(Locale.ROOT)) {
                "danger" -> 3
                "warn" -> 2
                else -> 1
            }
            val cor = corPorTipoESeveridade(ping.kind.ifBlank { ping.label }, ping.severity)
            val raioPonto = (2.6f + sevWeight * 1.2f) + if (sevWeight >= 3) pulso * 2.2f else pulso * 0.6f

            paintGlow.color = Color.argb(if (sevWeight >= 3) 70 else 40, Color.red(cor), Color.green(cor), Color.blue(cor))
            canvas.drawCircle(px, py, raioPonto * 2.1f, paintGlow)
            paintPing.color = cor
            canvas.drawCircle(px, py, raioPonto, paintPing)
            paintPing.color = Color.argb(180, 255, 255, 255)
            canvas.drawCircle(px - raioPonto * 0.25f, py - raioPonto * 0.25f, min(1.6f, raioPonto * 0.35f), paintPing)
        }

        canvas.restore()
    }

    private fun corPorTipoESeveridade(tipo: String, severidade: String): Int {
        if (severidade.equals("danger", true)) return Color.parseColor("#FF1744")
        if (severidade.equals("warn", true)) return Color.parseColor("#FFD600")
        val low = tipo.lowercase(Locale.ROOT)
        return when {
            low.contains("mercado") || low.contains("market") -> Color.parseColor("#00E676")
            low.contains("miss") || low.contains("mission") -> Color.parseColor("#FFD600")
            low.contains("voz") || low.contains("voice") -> Color.parseColor("#D500F9")
            low.contains("taref") || low.contains("task") -> Color.parseColor("#00B0FF")
            low.contains("ads") || low.contains("alert") -> Color.parseColor("#FF9100")
            severidade.equals("ok", true) -> Color.parseColor("#69F0AE")
            else -> Color.parseColor("#80D8FF")
        }
    }
}
