package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import com.seuprojeto.copilot.CopilotSettings
import com.seuprojeto.copilot.GeneroMascote
import com.seuprojeto.copilot.MascotGender
import com.seuprojeto.copilot.MascotOverlayService
import com.seuprojeto.copilot.MascotRpgEngine

/**
 * GenderSystemReal — fachada única de verdade para o gênero do mascote.
 *
 * Não mantém prefs nem cache próprios: lê e grava em CopilotSettings.genero
 * (fonte canônica persistida) e mantém MascotRpgEngine em sincronia para as skins.
 * Ao trocar, aplica imediatamente no overlay (corpo + skin + traços do rosto).
 */
object GenderSystemReal {

    private val paintTraco = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.5f
        strokeCap = Paint.Cap.ROUND
    }

    private val paintDetalhe = Paint(Paint.ANTI_ALIAS_FLAG)

    /** Gênero atual, sempre coerente com a fonte canônica. */
    fun obterGeneroAtual(context: Context): GeneroMascote {
        CopilotSettings.init(context)
        return if (CopilotSettings.genero.equals("feminino", ignoreCase = true)) {
            GeneroMascote.FEMININO
        } else {
            GeneroMascote.MASCULINO
        }
    }

    /**
     * Troca de verdade o gênero: fonte canônica + skin RPG + aplicação imediata no mascote.
     * Funciona nas duas direções, sem cache preso.
     */
    fun definirGeneroReal(context: Context, novoGenero: GeneroMascote) {
        CopilotSettings.init(context)
        val feminino = novoGenero == GeneroMascote.FEMININO
        CopilotSettings.genero = if (feminino) "feminino" else "masculino"
        MascotRpgEngine.setGender(
            context,
            if (feminino) MascotGender.FEMININE else MascotGender.MASCULINE
        )
        // Aplica no overlay: troca a skin e redesenha o corpo/rosto agora.
        try {
            MascotOverlayService.instance?.aplicarGeneroAtual()
        } catch (_: Exception) {
        }
    }

    /**
     * Traços visuais distintos por gênero: diadema luminoso (feminino) / ombreiras (masculino).
     * Complementa corpo esbelto, cílios e laço desenhados no renderizador.
     */
    fun aplicarTracosVisuaisGenero(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        raio: Float,
        genero: GeneroMascote,
        corPrimaria: Int
    ) {
        canvas.save()
        canvas.translate(cx, cy)

        if (genero == GeneroMascote.FEMININO) {
            paintDetalhe.color = corPrimaria
            val tiara = Path().apply {
                moveTo(-raio * 0.28f, -raio * 0.36f)
                lineTo(0f, -raio * 0.48f)
                lineTo(raio * 0.28f, -raio * 0.36f)
                lineTo(0f, -raio * 0.41f)
                close()
            }
            canvas.drawPath(tiara, paintDetalhe)
        } else {
            paintTraco.color = corPrimaria
            paintTraco.strokeWidth = 4f
            canvas.drawLine(-raio * 0.62f, -raio * 0.02f, -raio * 0.34f, -raio * 0.06f, paintTraco)
            canvas.drawLine(raio * 0.62f, -raio * 0.02f, raio * 0.34f, -raio * 0.06f, paintTraco)
        }

        canvas.restore()
    }
}
