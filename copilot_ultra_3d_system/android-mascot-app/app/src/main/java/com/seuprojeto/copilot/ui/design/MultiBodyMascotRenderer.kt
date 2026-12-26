package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.sin

enum class TipoCorpoMascote(val id: String, val nome: String) {
    MINI_ROBO_HUMANOIDE("ROBO_HUMANOIDE", "Mini Robo"),
    MECHA_SENTINEL("MECHA_SENTINEL", "Mecha Guardiao"),
    DRONE_ORBIT("DRONE_ORBIT", "Drone Orbital"),
    CYBER_FOX("CYBER_FOX", "Cyber Raposa"),
    ASTRAL_CORE("ASTRAL_CORE", "Nucleo Astral")
}

/** Overlay legado desativado: corpo/cor canonicos ficam em MascotAvatarView/TiposMascote. */
object MultiBodyMascotRenderer {

    private const val PREFS = "copilot_body_shape_v12"

    private val paintCorpo = Paint(Paint.ANTI_ALIAS_FLAG)
    private val paintBorda = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3.2f }
    private val paintVisor = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#060B16"); style = Paint.Style.FILL }
    private val paintLuz = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    fun obterCorpoAtual(context: Context): TipoCorpoMascote {
        val id = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("tipo_corpo", TipoCorpoMascote.MINI_ROBO_HUMANOIDE.id)
        return TipoCorpoMascote.entries.firstOrNull { it.id == id } ?: TipoCorpoMascote.MINI_ROBO_HUMANOIDE
    }

    fun definirCorpo(context: Context, tipo: TipoCorpoMascote) {
        // Mantem apenas a preferencia, mas NAO ativa o overlay legado que escondia
        // o corpo/cor selecionados no avatar Canvas (sistema canonico: TiposMascote).
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("tipo_corpo", tipo.id)
            .putBoolean("corpo_completo_ativo", false)
            .commit()
    }

    /** Overlay legado desativado: corpo/cor canonicos ficam em MascotAvatarView/TiposMascote. */
    fun deveDesenharCorpoCompleto(context: Context): Boolean = false

    fun desenharCorpoCompleto(
        canvas: Canvas, cx: Float, cy: Float, escala: Float, tempoSegundos: Float,
        ativoFalando: Boolean, tipo: TipoCorpoMascote, corPrimaria: Int, corSecundaria: Int
    ) {
        val respiracao = sin(tempoSegundos * 2.4f) * 3.5f * escala
        val acenoBraco = if (ativoFalando) sin(tempoSegundos * 9f) * 16f else sin(tempoSegundos * 2f) * 4f
        paintCorpo.color = corSecundaria; paintBorda.color = corPrimaria; paintLuz.color = corPrimaria

        canvas.save(); canvas.translate(cx, cy + respiracao)
        when (tipo) {
            TipoCorpoMascote.MINI_ROBO_HUMANOIDE, TipoCorpoMascote.MECHA_SENTINEL -> {
                val larguraTronco = if (tipo == TipoCorpoMascote.MECHA_SENTINEL) 38f * escala else 30f * escala
                val alturaTronco = 42f * escala
                val pernaW = 11f * escala; val pernaH = 30f * escala; val topPernas = alturaTronco * 0.45f
                canvas.drawRoundRect(RectF(-larguraTronco * 0.65f, topPernas, -larguraTronco * 0.65f + pernaW, topPernas + pernaH), 8f, 8f, paintCorpo)
                canvas.drawRoundRect(RectF(-larguraTronco * 0.65f, topPernas, -larguraTronco * 0.65f + pernaW, topPernas + pernaH), 8f, 8f, paintBorda)
                canvas.drawRoundRect(RectF(larguraTronco * 0.65f - pernaW, topPernas, larguraTronco * 0.65f, topPernas + pernaH), 8f, 8f, paintCorpo)
                canvas.drawRoundRect(RectF(larguraTronco * 0.65f - pernaW, topPernas, larguraTronco * 0.65f, topPernas + pernaH), 8f, 8f, paintBorda)
                val bracoW = 10f * escala; val bracoH = 32f * escala
                canvas.save(); canvas.translate(-larguraTronco - 6f * escala, -alturaTronco * 0.35f); canvas.rotate(6f)
                canvas.drawRoundRect(RectF(-bracoW / 2f, 0f, bracoW / 2f, bracoH), 8f, 8f, paintCorpo)
                canvas.drawRoundRect(RectF(-bracoW / 2f, 0f, bracoW / 2f, bracoH), 8f, 8f, paintBorda); canvas.restore()
                canvas.save(); canvas.translate(larguraTronco + 6f * escala, -alturaTronco * 0.35f); canvas.rotate(-10f - acenoBraco)
                canvas.drawRoundRect(RectF(-bracoW / 2f, 0f, bracoW / 2f, bracoH), 8f, 8f, paintCorpo)
                canvas.drawRoundRect(RectF(-bracoW / 2f, 0f, bracoW / 2f, bracoH), 8f, 8f, paintBorda); canvas.restore()
                val rectTronco = RectF(-larguraTronco, -alturaTronco * 0.5f, larguraTronco, alturaTronco * 0.5f)
                canvas.drawRoundRect(rectTronco, 16f * escala, 16f * escala, paintCorpo)
                canvas.drawRoundRect(rectTronco, 16f * escala, 16f * escala, paintBorda)
                canvas.drawCircle(0f, 0f, 8f * escala, paintLuz)
                val cabecaW = 34f * escala; val cabecaH = 28f * escala; val cyCabeca = -alturaTronco * 0.5f - cabecaH - 6f * escala
                val rectCabeca = RectF(-cabecaW, cyCabeca - cabecaH, cabecaW, cyCabeca + cabecaH)
                canvas.drawRoundRect(rectCabeca, 18f * escala, 18f * escala, paintCorpo); canvas.drawRoundRect(rectCabeca, 18f * escala, 18f * escala, paintBorda)
                canvas.drawLine(0f, cyCabeca - cabecaH, 0f, cyCabeca - cabecaH - 14f * escala, paintBorda); canvas.drawCircle(0f, cyCabeca - cabecaH - 16f * escala, 5f * escala, paintLuz)
                val rectVisor = RectF(-cabecaW * 0.76f, cyCabeca - cabecaH * 0.45f, cabecaW * 0.76f, cyCabeca + cabecaH * 0.45f)
                canvas.drawRoundRect(rectVisor, 10f * escala, 10f * escala, paintVisor)
                canvas.drawCircle(-12f * escala, cyCabeca, 5.5f * escala, paintLuz); canvas.drawCircle(12f * escala, cyCabeca, 5.5f * escala, paintLuz)
            }
            TipoCorpoMascote.DRONE_ORBIT -> {
                val r = 42f * escala
                canvas.drawCircle(0f, -10f * escala, r, paintCorpo); canvas.drawCircle(0f, -10f * escala, r, paintBorda)
                canvas.drawOval(RectF(-r * 1.35f, -20f * escala, r * 1.35f, 4f * escala), paintBorda)
                canvas.drawCircle(0f, -12f * escala, 14f * escala, paintVisor); canvas.drawCircle(0f, -12f * escala, 7f * escala, paintLuz)
            }
            TipoCorpoMascote.CYBER_FOX -> {
                val r = 36f * escala
                val orelhaEsq = Path().apply { moveTo(-r * 0.7f, -r * 0.5f); lineTo(-r * 0.9f, -r * 1.45f); lineTo(-r * 0.15f, -r * 0.8f); close() }
                val orelhaDir = Path().apply { moveTo(r * 0.7f, -r * 0.5f); lineTo(r * 0.9f, -r * 1.45f); lineTo(r * 0.15f, -r * 0.8f); close() }
                canvas.drawPath(orelhaEsq, paintCorpo); canvas.drawPath(orelhaEsq, paintBorda); canvas.drawPath(orelhaDir, paintCorpo); canvas.drawPath(orelhaDir, paintBorda)
                canvas.drawCircle(0f, -14f * escala, r, paintCorpo); canvas.drawCircle(0f, -14f * escala, r, paintBorda)
                canvas.drawCircle(-12f * escala, -14f * escala, 5f * escala, paintLuz); canvas.drawCircle(12f * escala, -14f * escala, 5f * escala, paintLuz)
            }
            TipoCorpoMascote.ASTRAL_CORE -> {
                val r = 40f * escala
                val losango = Path().apply { moveTo(0f, -r * 1.3f); lineTo(r, -10f * escala); lineTo(0f, r * 1.1f); lineTo(-r, -10f * escala); close() }
                canvas.drawPath(losango, paintCorpo); canvas.drawPath(losango, paintBorda); canvas.drawCircle(0f, -10f * escala, 10f * escala, paintLuz)
            }
        }
        canvas.restore()
    }
}
