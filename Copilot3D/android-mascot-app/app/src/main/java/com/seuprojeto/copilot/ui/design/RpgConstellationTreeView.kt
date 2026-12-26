package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import com.seuprojeto.copilot.domain.rpg.RollerCoinStyleRackAndXpEngine
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Árvore de Constelações RPG interativa: desenha os ramos, o fluxo de energia
 * entre os nós e cada habilidade com sua forma geométrica própria.
 */
class RpgConstellationTreeView(
    context: Context,
    private val onHabilidadeSelecionada: (HabilidadeRpgNode, Boolean) -> Unit
) : View(context) {

    private var fase = 0f
    private var visivelAlca = true
    private val paintLinha = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val paintFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val pathEscudoReuso = Path()
    private val paintTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    }
    private val mapaPosicoes = mutableMapOf<String, PointF>()

    init {
        DisplayRefreshRateAndVsyncEngine.otimizarViewParaGpu(this)
        DisplayRefreshRateAndVsyncEngine.vincularLoopVsync(this) { dt ->
            if (visivelAlca) fase = (fase + 55f * dt) % 3600f
        }
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        visivelAlca = visibility == VISIBLE
        if (visivelAlca) invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val nivelAtual = RollerCoinStyleRackAndXpEngine.obterEstadoHud(context).nivel
        val ativaAtual = RpgSkillTreeAndGestureSyncEngine.obterHabilidadeAtiva(context)

        canvas.drawColor(if (tema.isLight) Color.parseColor("#F1F5F9") else Color.parseColor("#070C18"))

        mapaPosicoes.clear()
        for (no in RpgSkillTreeAndGestureSyncEngine.ARVORE_RPG_COMPLETA) {
            mapaPosicoes[no.id] = PointF(w * no.posXNorm, h * no.posYNorm)
        }

        // Conexões pai -> filho com fluxo de energia nos caminhos desbloqueados
        for (no in RpgSkillTreeAndGestureSyncEngine.ARVORE_RPG_COMPLETA) {
            val paiId = no.paiId ?: continue
            val p1 = mapaPosicoes[paiId] ?: continue
            val p2 = mapaPosicoes[no.id] ?: continue
            val desbloqueado = nivelAtual >= no.nivelRequerido
            val corNo = Color.parseColor(no.corHex)

            paintLinha.strokeWidth = if (desbloqueado) 3.2f else 1.5f
            paintLinha.color = if (desbloqueado) {
                Color.argb(190, Color.red(corNo), Color.green(corNo), Color.blue(corNo))
            } else {
                if (tema.isLight) Color.parseColor("#CBD5E1") else Color.parseColor("#1E293B")
            }
            canvas.drawLine(p1.x, p1.y, p2.x, p2.y, paintLinha)

            if (desbloqueado) {
                val t = ((fase / 70f + no.nivelRequerido * 0.13f) % 1f)
                paintFill.color = if (tema.isLight) tema.accent() else Color.WHITE
                canvas.drawCircle(p1.x + (p2.x - p1.x) * t, p1.y + (p2.y - p1.y) * t, 3.2f, paintFill)
            }
        }

        val rBase = minOf(w, h) * 0.048f
        for (no in RpgSkillTreeAndGestureSyncEngine.ARVORE_RPG_COMPLETA) {
            val pt = mapaPosicoes[no.id] ?: continue
            val desbloqueado = nivelAtual >= no.nivelRequerido
            val selecionada = (no.id == ativaAtual.id)
            val corNo = if (desbloqueado) Color.parseColor(no.corHex) else Color.parseColor("#475569")

            if (selecionada) {
                val pulso = 1.32f + 0.12f * sin(Math.toRadians(fase * 2.0)).toFloat()
                paintLinha.strokeWidth = 2.6f
                paintLinha.color = if (tema.isLight) tema.textPrimary() else Color.WHITE
                canvas.drawCircle(pt.x, pt.y, rBase * pulso, paintLinha)
            }

            paintFill.color = corNo
            when (no.forma) {
                FormaNoRpg.CIRCULO -> canvas.drawCircle(pt.x, pt.y, rBase * 1.15f, paintFill)
                FormaNoRpg.DIAMANTE -> canvas.drawPath(
                    RpgSkillTreeAndGestureSyncEngine.criarPathPoligono(pt.x, pt.y, rBase * 1.25f, 4, 0f), paintFill
                )
                FormaNoRpg.HEXAGONO -> canvas.drawPath(
                    RpgSkillTreeAndGestureSyncEngine.criarPathPoligono(pt.x, pt.y, rBase * 1.22f, 6, 30f), paintFill
                )
                FormaNoRpg.ESCUDO -> {
                    pathEscudoReuso.reset()
                    pathEscudoReuso.apply {
                        moveTo(pt.x - rBase, pt.y - rBase * 0.9f)
                        lineTo(pt.x + rBase, pt.y - rBase * 0.9f)
                        lineTo(pt.x + rBase * 0.85f, pt.y + rBase * 0.3f)
                        lineTo(pt.x, pt.y + rBase * 1.25f)
                        lineTo(pt.x - rBase * 0.85f, pt.y + rBase * 0.3f)
                        close()
                    }
                    canvas.drawPath(pathEscudoReuso, paintFill)
                }
                FormaNoRpg.ESTRELA_OMEGA -> canvas.drawPath(
                    RpgSkillTreeAndGestureSyncEngine.criarPathPoligono(pt.x, pt.y, rBase * 1.35f, 8, fase * 0.4f), paintFill
                )
            }

            paintTxt.textSize = rBase * 0.68f
            paintTxt.color = if (desbloqueado) Color.parseColor("#04101C") else Color.WHITE
            canvas.drawText("${no.nivelRequerido}", pt.x, pt.y + paintTxt.textSize * 0.36f, paintTxt)

            paintTxt.textSize = rBase * 0.56f
            paintTxt.color = if (desbloqueado) tema.textPrimary() else tema.textSecondary()
            canvas.drawText(no.nome, pt.x, pt.y + rBase * 1.35f + paintTxt.textSize, paintTxt)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            val nivelAtual = RollerCoinStyleRackAndXpEngine.obterEstadoHud(context).nivel
            for (no in RpgSkillTreeAndGestureSyncEngine.ARVORE_RPG_COMPLETA) {
                val pt = mapaPosicoes[no.id] ?: continue
                if (hypot(event.x - pt.x, event.y - pt.y) <= width * 0.085f) {
                    val desbloqueado = nivelAtual >= no.nivelRequerido
                    if (desbloqueado) {
                        RpgSkillTreeAndGestureSyncEngine.ativarHabilidadeEGesto(context, no)
                        performClick()
                    }
                    onHabilidadeSelecionada(no, desbloqueado)
                    invalidate()
                    return true
                }
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
