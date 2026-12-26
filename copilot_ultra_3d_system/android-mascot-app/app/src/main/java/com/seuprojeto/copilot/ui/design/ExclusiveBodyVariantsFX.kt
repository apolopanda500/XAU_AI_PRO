/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System - ExclusiveBodyVariantsFX
 * DESENVOLVEDOR & AUTOR: Henrique De Carvalho
 * CONTATO / WHATSAPP: +55 (21) 98315-8911
 * E-MAIL: rickjax123@gmail.com
 * PROPRIEDADE INTELECTUAL EXCLUSIVA - TODOS OS DIREITOS RESERVADOS
 * ============================================================================
 *
 * Variacoes Exclusivas por Arquetipo (12 tipos) — cada mascote ganha apendices
 * articulados e efeitos elementais proprios, sincronizados com a fase de
 * respiracao/movimento (fase, em radianos, 0..2PI).
 *
 * Camada traseira: desenhada ANTES do corpo (asas, caudas, propulsores,
 * circulos runicos, capas). Camada frontal: desenhada SOBRE o corpo
 * (aureolas, scans hologrificos, petalas sakura, aneis planetarios).
 */

package com.seuprojeto.copilot.ui.design

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import com.seuprojeto.copilot.CopilotSettings
import com.seuprojeto.copilot.TiposMascote
import kotlin.math.cos
import kotlin.math.sin

object ExclusiveBodyVariantsFX {

    private val paintFx = Paint(Paint.ANTI_ALIAS_FLAG)
    // Paths reutilizados por frame (desenho imediato sequencial, sem retenção entre usos).
    private val pathFx1 = Path()
    private val pathFx2 = Path()

    // Cache de shader Zero-GC: LinearGradient só é recriado quando raio ou cor
    // mudam; sem isto, cada frame (60–144 Hz) aloca shader novo.
    private var asasCelestiaisShader: android.graphics.Shader? = null
    private var asasCelestiaisRaio: Float = -1f
    private var asasCelestiaisCor: Int = 0xFFFFFFFF.toInt()
    private var asasCelestiaisCacheValido: Boolean = false
    private val paintStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    /** Misturador de alpha local (cor + alfa 0-255). */
    private fun comAlfa(cor: Int, alfa: Int) =
        Color.argb(alfa, Color.red(cor), Color.green(cor), Color.blue(cor))

    /**
     * Camada Traseira: asas, caudas, propulsores, circulos magicos e capas.
     * Desenhada ANTES do corpo (fica atras da silhueta).
     */
    fun desenharCamadaTraseiraExclusiva(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        raio: Float,
        tipo: TiposMascote,
        corPrimaria: Int,
        corSecundaria: Int,
        fase: Float,
        modoUltraSecret: Boolean = false
    ) {
        // Apêndices do tipo (asas/caudas) podem ser desligados pelo usuário.
        if (!CopilotSettings.acessoriosCorpoAtivos) return
        canvas.save()
        canvas.translate(cx, cy)

        val corAtiva = if (modoUltraSecret) Color.parseColor("#FFD700") else corPrimaria
        val corDetalhe = if (modoUltraSecret) Color.parseColor("#FF0055") else corSecundaria

        when (tipo) {
            TiposMascote.ANJO, TiposMascote.FADA -> {
                desenharAsasCelestiais(canvas, raio, corAtiva, fase, isFada = (tipo == TiposMascote.FADA))
            }
            TiposMascote.DRAGAO, TiposMascote.DEMONIO -> {
                desenharAsasDraconicasECauda(canvas, raio, corAtiva, corDetalhe, fase)
            }
            TiposMascote.GATA -> {
                desenharCaudaFelinaSinuosa(canvas, raio, corAtiva, fase)
            }
            TiposMascote.ROBO, TiposMascote.CIBORGUE, TiposMascote.ASTRONAUTA -> {
                desenharPropulsoresJetpack(canvas, raio, corAtiva, fase)
            }
            TiposMascote.MAGO, TiposMascote.ALIEN -> {
                // Círculo rúnico/portal removido: sem manchas circulares atrás do corpo.
            }
            TiposMascote.NINJA, TiposMascote.SAMURAI -> {
                desenharCapaEsvoacanteELaminas(canvas, raio, corAtiva, corDetalhe, fase)
            }
        }

        canvas.restore()
    }

    /**
     * Camada Frontal: aureolas, scan holográfico, petalas elementais e aneis.
     * Desenhada SOBRE o corpo (apos o rim light e a cabeca).
     */
    fun desenharCamadaFrontalExclusiva(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        raio: Float,
        tipo: TiposMascote,
        corPrimaria: Int,
        fase: Float
    ) {
        // Efeitos frontais do tipo também respeitam o modo "silhueta limpa".
        if (!CopilotSettings.acessoriosCorpoAtivos) return
        canvas.save()
        canvas.translate(cx, cy)

        when (tipo) {
            TiposMascote.ANJO -> {
                // Aureola dourada flutuante acima da cabeca (com glow)
                val flutuarAureola = sin(fase * 2f) * 6f
                paintStroke.color = Color.parseColor("#FFD700")
                paintStroke.strokeWidth = 5f
                canvas.drawOval(
                    RectF(-raio * 0.55f, -raio * 1.52f + flutuarAureola, raio * 0.55f, -raio * 1.24f + flutuarAureola),
                    paintStroke
                )
                paintStroke.strokeWidth = 10f
                paintStroke.color = Color.argb(120, 255, 255, 200)
                canvas.drawOval(
                    RectF(-raio * 0.55f, -raio * 1.52f + flutuarAureola, raio * 0.55f, -raio * 1.24f + flutuarAureola),
                    paintStroke
                )
            }
            TiposMascote.FADA -> {
                // Poeira estelar ascendente (brilhos menores que orbitam subindo)
                for (i in 0 until 6) {
                    val angulo = i * 1.047f + fase * 0.8f
                    val altura = ((fase * 1.7f + i * 0.6f) % (2.4f * Math.PI.toFloat())) * raio * 0.42f
                    val px = cos(angulo) * raio * 0.55f
                    val py = -raio * 0.95f - (altura - raio * 0.35f)
                    val alpha = (200 - (altura * 45f)).toInt().coerceIn(30, 220)
                    paintFx.color = Color.argb(alpha, 234, 128, 252) // rosa-magenta fenrico
                    canvas.save()
                    canvas.translate(px, py)
                    canvas.rotate(fase * 60f + i * 30f)
                    canvas.drawCircle(0f, 0f, 4.5f, paintFx)
                    canvas.restore()
                }
            }
            TiposMascote.ROBO, TiposMascote.CIBORGUE -> {
                // Linha de scanner holográfico vertical cruzando a silhueta
                // (desligável em "Mini telas/HUD").
                if (CopilotSettings.miniTelasAtivas) {
                    val scanY = sin(fase * 2.5f) * (raio * 0.65f)
                    paintStroke.color = comAlfa(corPrimaria, 150)
                    paintStroke.strokeWidth = 3f
                    canvas.drawLine(-raio * 0.7f, scanY, raio * 0.7f, scanY, paintStroke)
                    // Brilho lateral da linha de scaneamento
                    paintStroke.color = comAlfa(Color.WHITE, 160)
                    paintStroke.strokeWidth = 1.2f
                    canvas.drawLine(-raio * 0.7f, scanY, raio * 0.7f, scanY, paintStroke)
                }
            }
            TiposMascote.DRAGAO, TiposMascote.DEMONIO -> {
                // Brasas incandescentes subindo dos ombros
                for (i in 0 until 5) {
                    val t = (fase * 1.6f + i * 0.9f) % (2f * Math.PI.toFloat())
                    val px = (i - 2f) * raio * 0.42f + sin(t) * raio * 0.1f
                    val py = -raio * 0.25f - (t % 2f) * raio * 0.33f
                    val alpha = (255f - t * 115f).toInt().coerceIn(0, 255)
                    paintFx.color = Color.argb(alpha, 255, 183, 77) // laranja brasa
                    canvas.drawCircle(px, py, 3.5f + sin(t * 2f) * 2f, paintFx)
                }
            }
            TiposMascote.GATA -> {
                // Bigodes neon com brilho (energia felina)
                paintStroke.color = comAlfa(Color.WHITE, 200)
                paintStroke.strokeWidth = 1.6f
                val whiskerX = raio * 0.28f
                val whiskerTop = -raio * 0.22f
                for (lado in listOf(-1f, 1f)) {
                    for (off in listOf(0f, 0.09f, 0.18f)) {
                        val y0 = whiskerTop + off * raio
                        val y1 = y0 + sin(fase * 2.2f + off * 25f) * raio * 0.045f
                        canvas.drawLine(lado * whiskerX, y0, lado * raio * 0.92f, y1, paintStroke)
                    }
                }
                // Ondas sonoras de "ronronar" subindo pela lateral (brilho rosa)
                paintStroke.color = Color.argb(150, 255, 102, 196)
                for (i in 0 until 2) {
                    val raioOnda = raio * (0.35f + i * 0.22f) + sin(fase * 2.4f + i) * 3f
                    canvas.drawArc(
                        RectF(-raioOnda, raio * 0.35f - raioOnda * 0.4f, raioOnda, raio * 0.35f + raioOnda * 0.4f),
                        200f, 140f, false, paintStroke
                    )
                }
            }
            TiposMascote.MAGO, TiposMascote.ALIEN -> {
                // Glifos/runas arcanas flutuando em espiral em volta do corpo
                for (i in 0 until 6) {
                    val ang = fase * 1.35f + i * 1.047f
                    val raioOrbita = raio * 1.05f + sin(fase * 2f + i) * 6f
                    val px = cos(ang) * raioOrbita
                    val py = sin(ang) * raioOrbita * 0.8f
                    val alpha = (120 + sin(fase * 2.6f + i * 2f) * 85f).toInt().coerceIn(40, 210)
                    paintFx.color = if (tipo == TiposMascote.ALIEN)
                        Color.argb(alpha, 0, 255, 136)      // verde alienígena
                    else
                        Color.argb(alpha, 163, 111, 255)    // violeta arcano
                    canvas.save()
                    canvas.translate(px, py)
                    canvas.rotate(fase * 80f + i * 60f)
                    canvas.drawRect(-3.5f, -3.5f, 3.5f, 3.5f, paintFx)
                    canvas.restore()
                }
            }
            TiposMascote.NINJA, TiposMascote.SAMURAI -> {
                // Petalas de sakura / fas a cortar o ar, cruzando a tela
                paintFx.color = Color.parseColor("#FF80AB")
                for (i in 0 until 4) {
                    val px = cos(fase * 1.8f + i * 1.5f) * raio * 1.3f
                    val py = sin(fase * 1.4f + i * 1.9f) * raio * 1.1f
                    canvas.save()
                    canvas.translate(px, py)
                    canvas.rotate(fase * 90f + i * 45f)
                    canvas.drawOval(RectF(-7f, -4f, 7f, 4f), paintFx)
                    canvas.restore()
                }
                // Laminas de energia cruzadas (x de corte neon)
                paintStroke.strokeCap = Paint.Cap.ROUND
                paintStroke.strokeWidth = 3.5f
                val alpha = (150 + sin(fase * 3f) * 60f).toInt().coerceIn(80, 220)
                paintStroke.color = Color.argb(alpha, 255, 255, 255)
                val corte = raio * 0.62f
                canvas.drawLine(-corte, -corte, corte, corte, paintStroke)
                canvas.drawLine(corte, -corte, -corte, corte, paintStroke)
            }
            TiposMascote.ASTRONAUTA -> {
                // Anel planetário removido: nada de círculo/oval em volta do corpo.
                // Fica só o brilho do visor, desenhado junto da silhueta.
            }
            else -> {}
        }

        canvas.restore()
    }

    /* ================================================================
     *  ASAS CELESTIAIS (anjo e fada) — batimento assimétrico suave
     * ================================================================ */
    private fun desenharAsasCelestiais(canvas: Canvas, raio: Float, cor: Int, fase: Float, isFada: Boolean) {
        val batimento = sin(fase * 3.2f) * 16f

        if (!asasCelestiaisCacheValido || asasCelestiaisRaio != raio || asasCelestiaisCor != cor) {
            asasCelestiaisShader = LinearGradient(
                0f, -raio, raio * 2f, raio,
                intArrayOf(Color.argb(210, 255, 255, 255), comAlfa(cor, 110)),
                null, Shader.TileMode.CLAMP
            )
            asasCelestiaisRaio = raio
            asasCelestiaisCor = cor
            asasCelestiaisCacheValido = true
        }
        paintFx.shader = asasCelestiaisShader

        for (lado in listOf(-1f, 1f)) {
            canvas.save()
            canvas.scale(lado, 1f)
            canvas.rotate(batimento)

            // Asa Superior (fingers alongados)
            val asaSup = pathFx1.apply { reset()
                moveTo(raio * 0.25f, -raio * 0.1f)
                cubicTo(raio * 1.2f, -raio * 1.4f, raio * 2.2f, -raio * 0.8f, raio * 1.95f, raio * 0.15f)
                quadTo(raio * 1.1f, raio * 0.25f, raio * 0.25f, raio * 0.1f)
                close()
            }
            canvas.drawPath(asaSup, paintFx)

            // Asa Inferior (maior e mais destacada para Fada)
            val escalaInf = if (isFada) 1.0f else 0.72f
            val asaInf = pathFx1.apply { reset()
                moveTo(raio * 0.25f, raio * 0.1f)
                quadTo(raio * 1.5f * escalaInf, raio * 0.4f, raio * 1.35f * escalaInf, raio * 1.05f * escalaInf)
                quadTo(raio * 0.7f, raio * 0.85f, raio * 0.25f, raio * 0.25f)
                close()
            }
            canvas.drawPath(asaInf, paintFx)
            canvas.restore()
        }
        paintFx.shader = null
    }

    /* ================================================================
     *  ASAS DRACÔNICAS E CAUDA (dragao e demonio) — membrana + cauda articulada
     * ================================================================ */
    private fun desenharAsasDraconicasECauda(canvas: Canvas, raio: Float, corPele: Int, corOsso: Int, fase: Float) {
        val batimento = sin(fase * 2.6f) * 14f
        paintFx.color = comAlfa(corPele, 200)
        paintStroke.color = corOsso
        paintStroke.strokeWidth = 5f

        for (lado in listOf(-1f, 1f)) {
            canvas.save()
            canvas.scale(lado, 1f)
            canvas.rotate(batimento)

            val asaDragao = pathFx1.apply { reset()
                moveTo(raio * 0.3f, -raio * 0.1f)
                lineTo(raio * 1.5f, -raio * 1.15f)   // ponta pontiaguda
                lineTo(raio * 2.1f, -raio * 0.35f)
                quadTo(raio * 1.6f, -raio * 0.25f, raio * 1.45f, raio * 0.25f)
                quadTo(raio * 0.95f, raio * 0.05f, raio * 0.3f, raio * 0.2f)
                close()
            }
            canvas.drawPath(asaDragao, paintFx)
            canvas.drawPath(asaDragao, paintStroke)
            canvas.restore()
        }

        // Cauda articulada com ponta em seta (bezier composta)
        val balancoCauda = sin(fase * 2.2f) * raio * 0.55f
        paintStroke.strokeWidth = 12f
        val cauda = pathFx1.apply { reset()
            moveTo(0f, raio * 0.85f)
            quadTo(balancoCauda, raio * 1.55f, balancoCauda * 1.4f, raio * 1.25f)
        }
        canvas.drawPath(cauda, paintStroke)
        // Ponta em seta
        val pontaCauda = pathFx1.apply { reset()
            moveTo(balancoCauda * 1.4f, raio * 1.25f)
            lineTo(balancoCauda * 1.4f - 0.18f * raio, raio * 1.05f)
            lineTo(balancoCauda * 1.4f + 0.18f * raio, raio * 1.05f)
            close()
        }
        paintFx.color = comAlfa(corOsso, 240)
        canvas.drawPath(pontaCauda, paintFx)
    }

    /* ================================================================
     *  CAUDA FELINA SINUOSA (gata) — 3 segmentos em curva
     * ================================================================ */
    private fun desenharCaudaFelinaSinuosa(canvas: Canvas, raio: Float, cor: Int, fase: Float) {
        paintStroke.color = cor
        paintStroke.strokeWidth = 11f
        val onda1 = sin(fase * 3.0f) * raio * 0.5f
        val onda2 = cos(fase * 3.0f) * raio * 0.6f

        val cauda = pathFx1.apply { reset()
            moveTo(0f, raio * 0.85f)
            cubicTo(
                onda1, raio * 1.45f,
                -onda2, raio * 1.65f,
                onda2 * 1.25f, raio * 1.15f
            )
        }
        canvas.drawPath(cauda, paintStroke)
        // Ponto de luz na ponta da cauda
        val pontaCaudaX = onda2 * 1.25f
        val pontaCaudaY = raio * 1.15f
        paintFx.color = comAlfa(Color.WHITE, 235)
        canvas.drawCircle(pontaCaudaX, pontaCaudaY, 5f + sin(fase * 6f) * 1.5f, paintFx)
    }

    /* ================================================================
     *  PROPULSÃO JETPACK / PROPULSOR (robo, ciborgue, astronauta)
     * ================================================================ */
    private fun desenharPropulsoresJetpack(canvas: Canvas, raio: Float, corChama: Int, fase: Float) {
        val pulsoChama = (sin(fase * 14f) * 0.25f + 0.85f)
        paintFx.color = corChama

        for (lado in listOf(-1f, 1f)) {
            val jatoX = lado * raio * 0.52f
            val jatoTop = raio * 0.82f
            val jatoBase = jatoTop + (raio * 0.55f * pulsoChama)

            // Chama cônica invertida (jato para baixo)
            val chama = pathFx1.apply { reset()
                moveTo(jatoX - 11f, jatoTop)
                lineTo(jatoX + 11f, jatoTop)
                lineTo(jatoX, jatoBase)
                close()
            }
            canvas.drawPath(chama, paintFx)
            // Núcleo branco-quente
            paintFx.color = Color.argb(230, 255, 255, 255)
            val chamaCore = pathFx1.apply { reset()
                moveTo(jatoX - 5.5f, jatoTop)
                lineTo(jatoX + 5.5f, jatoTop)
                lineTo(jatoX, jatoBase - raio * 0.18f)
                close()
            }
            canvas.drawPath(chamaCore, paintFx)
            paintFx.color = corChama
        }
    }

    /* ================================================================
     *  CÍRCULO MÁGICO RÚNICO / PORTAL (mago e alien) — girando atras
     * ================================================================ */
    private fun desenharCirculoRunicoOuPortal(canvas: Canvas, raio: Float, cor1: Int, cor2: Int, fase: Float) {
        canvas.save()
        canvas.rotate(fase * 35f)
        paintStroke.color = comAlfa(cor1, 150)
        paintStroke.strokeWidth = 3f
        canvas.drawCircle(0f, 0f, raio * 1.38f, paintStroke)

        // Estrela geométrica inscrita (Hexagrama arcano / portais)
        paintStroke.color = comAlfa(cor2, 130)
        val r = raio * 1.32f
        for (rot in listOf(0f, 60f)) {
            canvas.save()
            canvas.rotate(rot)
            val tri = pathFx1.apply { reset()
                moveTo(0f, -r)
                lineTo(r * 0.866f, r * 0.5f)
                lineTo(-r * 0.866f, r * 0.5f)
                close()
            }
            canvas.drawPath(tri, paintStroke)
            canvas.restore()
        }

        // Runas orbitando o círculo
        for (i in 0 until 8) {
            val ang = fase * 35f + i * 45f
            val px = cos(Math.toRadians(ang.toDouble())).toFloat() * raio * 1.38f
            val py = sin(Math.toRadians(ang.toDouble())).toFloat() * raio * 1.38f
            paintFx.color = comAlfa(cor1, 180)
            canvas.drawCircle(px, py, 3.2f, paintFx)
        }
        canvas.restore()
    }

    /* ================================================================
     *  CAPA ESVOACANTE E LÂMINAS (ninja e samurai) — vento + lâminas neon
     * ================================================================ */
    private fun desenharCapaEsvoacanteELaminas(canvas: Canvas, raio: Float, corCapa: Int, corLamina: Int, fase: Float) {
        val vento = sin(fase * 3.5f) * 18f
        paintFx.color = comAlfa(corCapa, 190)

        val capa = pathFx1.apply { reset()
            moveTo(-raio * 0.55f, raio * 0.1f)
            lineTo(raio * 0.55f, raio * 0.1f)
            quadTo(raio * 1.15f + vento, raio * 1.1f, raio * 0.95f + vento * 1.3f, raio * 1.45f)
            lineTo(-raio * 0.95f + vento * 0.8f, raio * 1.45f)
            quadTo(-raio * 1.15f + vento, raio * 1.1f, -raio * 0.55f, raio * 0.1f)
            close()
        }
        canvas.drawPath(capa, paintFx)

        // Laminas cruzadas de energia (das costas, escorregando)
        paintStroke.strokeWidth = 4f
        val brilhoLamina = 200 + sin(fase * 4f).toInt() * 55
        paintStroke.color = Color.argb(brilhoLamina.coerceIn(90, 255), Color.red(corLamina), Color.green(corLamina), Color.blue(corLamina))
        val corte = raio * 0.78f
        canvas.drawLine(-corte, -corte * 0.65f, corte * 0.7f, corte * 0.7f, paintStroke)
        canvas.drawLine(corte, -corte * 0.65f, -corte * 0.7f, corte * 0.7f, paintStroke)
    }
}