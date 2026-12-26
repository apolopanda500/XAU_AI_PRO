/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System - NextGenSilhouetteRenderer (v2.0)
 * DESENVOLVEDOR & AUTOR: Henrique De Carvalho
 * CONTATO / WHATSAPP: +55 (21) 98315-8911
 * E-MAIL: rickjax123@gmail.com
 * PROPRIEDADE INTELECTUAL EXCLUSIVA - TODOS OS DIREITOS RESERVADOS
 * ============================================================================
 *
 * Motor de renderização de silhuetas Next-Gen (v2.0): 12 geometrias corporais
 * fundamentalmente distintas, nonapenas variações de cor. Cada tipo tem seu
 * próprio contorno base, estrutura de acessórios e comportamento visual.
 *
 * Este renderer substitui o desenho "cabeça + corpo redondo genérico" por
 * silhuetas únicas: asas integradas, caudas alongadas, visores mecânicas,
 * capas fluidas, exoesqueletos, aura espiritual, etc.
 *
 * Integração:
 * - Usa MascoteArte.SILHUETAS_POR_TIPO para geometria base
 * - Recebe estado físico do NextGenVisualEngine para inclinação/olhar
 * - Desenha acessórios específicos por tipo (asas, caudas, chifres, capas)
 * - Aplica shaders de material simples pero de alto impacto visual
 */

package com.seuprojeto.copilot

import android.graphics.*
import com.seuprojeto.copilot.domain.rpg.FaseVida
import com.seuprojeto.copilot.ui.design.ExclusiveBodyVariantsFX
import kotlin.math.cos
import kotlin.math.sin

object NextGenSilhouetteRenderer {

    // Caches de frame para evitar alocação por desenho (crítico para 60 FPS)
    private val crestPath = Path()
    private val rimClipPath = Path()
    private val crestPaintCached = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaintCached = Paint(Paint.ANTI_ALIAS_FLAG)
    private var crestGradient: LinearGradient? = null
    private var crestGradientKey: Int = 0
    private var rimGradient: LinearGradient? = null
    private val rimMatrixCached = android.graphics.Matrix()
    private val tempPathCached = Path()
    private val TIPOS_HUMANOIDES = setOf(
        TiposMascote.ROBO, TiposMascote.ASTRONAUTA, TiposMascote.NINJA,
        TiposMascote.SAMURAI, TiposMascote.CIBORGUE, TiposMascote.MAGO
    )

    /** Pinturas reutilizadas para evitar allocates no onDraw */
    private val paintCorpo = Paint(Paint.ANTI_ALIAS_FLAG)
    private val paintLinha = Paint(Paint.ANTI_ALIAS_FLAG)
    private val paintSec = Paint(Paint.ANTI_ALIAS_FLAG)
    private val paintNeon = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val paintFill = Paint(Paint.ANTI_ALIAS_FLAG)

    // Materiais cacheados (zero alocação por frame)
    private var corpoShader: android.graphics.LinearGradient? = null
    private var corpoShaderKey = ""
    private val paintContorno = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.argb(120, 255, 255, 255)
    }

    private fun clarear(cor: Int, f: Float): Int = Color.argb(
        255,
        (Color.red(cor) + (255 - Color.red(cor)) * f).toInt(),
        (Color.green(cor) + (255 - Color.green(cor)) * f).toInt(),
        (Color.blue(cor) + (255 - Color.blue(cor)) * f).toInt()
    )
    private fun escurecer(cor: Int, f: Float): Int = Color.argb(
        255,
        (Color.red(cor) * (1f - f)).toInt(),
        (Color.green(cor) * (1f - f)).toInt(),
        (Color.blue(cor) * (1f - f)).toInt()
    )

    /**
     * Mistura duas cores: `peso` é quanto da primeira (paleta do usuário) entra.
     * Mantém um resíduo da cor do tipo para o mascote continuar reconhecível.
     */
    private fun misturar(corA: Int, corB: Int, peso: Float): Int {
        val t = peso.coerceIn(0f, 1f)
        return Color.argb(
            255,
            (Color.red(corA) * t + Color.red(corB) * (1f - t)).toInt(),
            (Color.green(corA) * t + Color.green(corB) * (1f - t)).toInt(),
            (Color.blue(corA) * t + Color.blue(corB) * (1f - t)).toInt()
        )
    }

    /** Cores padrão por tipo (para quando não há paleta customizada) */
    private val coresPrimarias = mapOf(
        TiposMascote.ROBO to Color.parseColor("#00E5FF"),
        TiposMascote.GATA to Color.parseColor("#FF66C4"),
        TiposMascote.DRAGAO to Color.parseColor("#FF3D00"),
        TiposMascote.ALIEN to Color.parseColor("#00FF88"),
        TiposMascote.ASTRONAUTA to Color.parseColor("#B0BEC5"),
        TiposMascote.ANJO to Color.parseColor("#FFF59D"),
        TiposMascote.NINJA to Color.parseColor("#7C4DFF"),
        TiposMascote.CIBORGUE to Color.parseColor("#18FFFF"),
        TiposMascote.FADA to Color.parseColor("#EA80FC"),
        TiposMascote.SAMURAI to Color.parseColor("#FFAB00"),
        TiposMascote.DEMONIO to Color.parseColor("#D50000"),
        TiposMascote.MAGO to Color.parseColor("#651FFF")
    )

    /** Cores secundárias complementares (borda/acessórios) */
    private val coresSecundarias = mapOf(
        TiposMascote.ROBO to Color.parseColor("#0D47A1"),
        TiposMascote.GATA to Color.parseColor("#880E4F"),
        TiposMascote.DRAGAO to Color.parseColor("#4A0000"),
        TiposMascote.ALIEN to Color.parseColor("#004D40"),
        TiposMascote.ASTRONAUTA to Color.parseColor("#424242"),
        TiposMascote.ANJO to Color.parseColor("#FBC02D"),
        TiposMascote.NINJA to Color.parseColor("#512DA8"),
        TiposMascote.CIBORGUE to Color.parseColor("#006064"),
        TiposMascote.FADA to Color.parseColor("#AB47BC"),
        TiposMascote.SAMURAI to Color.parseColor("#EF6C00"),
        TiposMascote.DEMONIO to Color.parseColor("#B71C1C"),
        TiposMascote.MAGO to Color.parseColor("#311B92")
    )

    /** --------------------------------------------------------------
     *  DESENHO PRINCIPAL DO MASCOTE NEXT-GEN
     * -------------------------------------------------------------- */

    /** Ponto de entrada chamado do MascotAvatarView.onDraw().
     *  Desenha o mascote com silhueta corporal Next-Gen, acessórios e expressão.
     */
    fun desenharNextGen(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        tipo: TiposMascote,
        genero: GeneroMascote,
        ultraSecret: Boolean,
        fase: Float,
        olharX: Float,
        olharY: Float,
        pulsoAudio: Float,
        palette: MascoteArte.Paleta?,
        faseVida: FaseVida = FaseVida.ADULTO
    ) {
        val pal = palette ?: MascoteArte.PALETAS[0]

        canvas.save()
        canvas.translate(cx, cy)

        // --- Inclinação aerodinâmica baseada na física ---
        val inclinacao = if (ultraSecret) 30f else 0f // Modo Ultra tilt fixo
        canvas.rotate(inclinacao)

        // Escala de contenção canônica: mantém todos os 12 corpos dentro da caixa
        // padrão de traje/armadura (evita vazamento por trás do Arsenal/Trajes).
        val fatorContencao = when (tipo) {
            TiposMascote.DRAGAO, TiposMascote.ANJO, TiposMascote.FADA, TiposMascote.DEMONIO -> 0.82f
            TiposMascote.GATA, TiposMascote.SAMURAI, TiposMascote.MAGO -> 0.88f
            else -> 0.93f
        }
        canvas.scale(fatorContencao, fatorContencao)

        // --- Cores: a paleta escolhida é a fonte de verdade do material ---
        // Antes a paleta era ignorada e o corpo usava só a cor fixa do tipo,
        // por isso trocar de aparência quase não mudava nada.
        val corTipoPrim = coresPrimarias[tipo] ?: Color.WHITE
        val corTipoSec = coresSecundarias[tipo] ?: Color.WHITE
        val corPrim = if (ultraSecret) Color.parseColor("#FFD700") else misturar(pal.corpoTopo, corTipoPrim, 0.78f)
        val corSec = if (ultraSecret) Color.parseColor("#FF0055") else misturar(pal.olho, corTipoSec, 0.78f)
        val corOlho = if (ultraSecret) Color.parseColor("#FFD700") else pal.olho

        // --- 0. TRASEIRA EXCLUSIVA (asas, caudas, propulsores, runas, capas) ---
        ExclusiveBodyVariantsFX.desenharCamadaTraseiraExclusiva(
            canvas = canvas,
            cx = 0f,
            cy = 0f,
            raio = r,
            tipo = tipo,
            corPrimaria = corPrim,
            corSecundaria = corSec,
            fase = fase,
            modoUltraSecret = ultraSecret
        )

        // --- 1. SILHUETA CORPORAL (geometria base única por tipo) ---
        desenharSilhuetaCorpo(canvas, r, tipo, corPrim, corSec, genero)

        // --- 2. ACESSÓRIOS E APÊNDICES POR TIPO ---
        desenharApendices(canvas, r, tipo, corSec, fase)

        // --- 2.1 MARCA DA FASE DA VIDA (muda de verdade a cada etapa) ---
        desenharMarcaDaFase(canvas, r, faseVida, corPrim, corSec)

        // --- 3. ROSTO REATIVO + LIP-SYNC + OLHAR ---
        desenharFaceReativa(canvas, r, tipo, (genero == GeneroMascote.FEMININO), corOlho, olharX, olharY, pulsoAudio)

        // --- 3.1 TRAÇOS DE GÊNERO (diadema luminoso / ombreiras reforçadas) ---
        com.seuprojeto.copilot.ui.design.GenderSystemReal.aplicarTracosVisuaisGenero(
            canvas, 0f, 0f, r, genero, corPrim
        )

        // --- 4. ORBITAIS DE CLASSE E EFEITOS ULTRA ---
        if (ultraSecret) desenharEfeitoUltraSecreto(canvas, r, fase)

        // --- 5. CORPO COMPLETO FX: somente para tipos humanoides compatíveis ---
        // Evita "corpo por trás" ao trocar entre os 12 modelos (geometria exclusiva por tipo).
        desenharCorpoCompletoFX(canvas, r, corPrim, corSec, fase, tipo)

        // --- 6. FRONTAL EXCLUSIVA (aureolas, scan, pétalas, anéis — sobre o corpo) ---
        ExclusiveBodyVariantsFX.desenharCamadaFrontalExclusiva(
            canvas = canvas,
            cx = 0f,
            cy = 0f,
            raio = r,
            tipo = tipo,
            corPrimaria = corPrim,
            fase = fase
        )

        canvas.restore()
    }

    /** --------------------------------------------------------------
     *  1. SILHUETA CORPORAL — Geometria base única por um dos 12 tipos
     * -------------------------------------------------------------- */

    private fun desenharSilhuetaCorpo(
        canvas: Canvas,
        r: Float,
        tipo: TiposMascote,
        corPrim: Int,
        corSec: Int,
        genero: GeneroMascote = GeneroMascote.MASCULINO
    ) {
        paintCorpo.isAntiAlias = true
        // Feminino: corpo visivelmente mais esbelto (silhueta em ampulheta leve)
        val esbelto = genero == GeneroMascote.FEMININO
        if (esbelto) {
            canvas.save()
            canvas.scale(0.86f, 1.0f)
        }

        // Material com profundidade: topo claro → base escura (shader cacheado por tamanho/cor).
        val key = "${r.toInt()}|$corPrim|$corSec"
        if (corpoShader == null || corpoShaderKey != key) {
            corpoShader = android.graphics.LinearGradient(
                0f, -r * 1.1f, 0f, r * 1.1f,
                intArrayOf(clarear(corPrim, 0.45f), corPrim, escurecer(corPrim, 0.45f)),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP
            )
            corpoShaderKey = key
        }
        paintCorpo.shader = corpoShader
        paintContorno.strokeWidth = r * 0.025f

        when (tipo) {
            TiposMascote.ROBO -> desenharSilhuetaRobo(canvas, r, corPrim, corSec)
            TiposMascote.GATA -> desenharSilhuetaGata(canvas, r, corPrim, corSec)
            TiposMascote.DRAGAO -> desenharSilhuetaDragoon(canvas, r, corPrim, corSec)
            TiposMascote.ALIEN -> desenharSilhuetaAlien(canvas, r, corPrim, corSec)
            TiposMascote.ASTRONAUTA -> desenharSilhuetaAstronauta(canvas, r, corPrim, corSec)
            TiposMascote.ANJO -> desenharSilhuetaAnjo(canvas, r, corPrim, corSec)
            TiposMascote.NINJA -> desenharSilhuetaNinja(canvas, r, corPrim, corSec)
            TiposMascote.CIBORGUE -> desenharSilhueteCiborgue(canvas, r, corPrim, corSec)
            TiposMascote.FADA -> desenharSilhuetaFada(canvas, r, corPrim, corSec)
            TiposMascote.SAMURAI -> desenharSilhuetaSamurai(canvas, r, corPrim, corSec)
            TiposMascote.DEMONIO -> desenharSilhuetaDemonio(canvas, r, corPrim, corSec)
            TiposMascote.MAGO -> desenharSilhuetaMago(canvas, r, corPrim, corSec)
            else -> desenharSilhuetaPadrao(canvas, r, corPrim)
        }
        desenharAcabamentoPremiumCorpo(canvas, r, corPrim, corSec)
        paintCorpo.shader = null
        if (esbelto) canvas.restore()
        // Laço no topo da cabeça (somente feminino)
        if (esbelto) desenharLacoFeminino(canvas, r, corSec)
    }

    /** Laço/tiara feminina: dois triângulos arredondados + centro. */
    private fun desenharLacoFeminino(canvas: Canvas, r: Float, cor: Int) {
        paintFill.color = cor
        val y = -r * 0.82f
        val path = tempPathCached.apply { reset()
            moveTo(0f, y)
            lineTo(-r * 0.26f, y - r * 0.18f)
            lineTo(-r * 0.26f, y + r * 0.10f)
            close()
            moveTo(0f, y)
            lineTo(r * 0.26f, y - r * 0.18f)
            lineTo(r * 0.26f, y + r * 0.10f)
            close()
        }
        canvas.drawPath(path, paintFill)
        canvas.drawCircle(0f, y - r * 0.02f, r * 0.09f, paintFill)
    }

    /** Acabamento premium comum: volume, rim light e sombra de solo para todos os corpos. */
    private fun desenharAcabamentoPremiumCorpo(canvas: Canvas, r: Float, corPrim: Int, corSec: Int) {
        // Sombra de solo (ancora o corpo)
        paintFill.style = Paint.Style.FILL
        paintFill.color = Color.argb(55, 0, 0, 0)
        canvas.drawOval(RectF(-r * 0.62f, r * 0.78f, r * 0.62f, r * 0.98f), paintFill)

        // Highlight especular superior (volume)
        paintFill.shader = RadialGradient(
            -r * 0.18f, -r * 0.35f, r * 0.95f,
            intArrayOf(Color.argb(70, 255, 255, 255), Color.argb(18, 255, 255, 255), Color.TRANSPARENT),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(0f, 0f, r * 0.98f, paintFill)
        paintFill.shader = null

        // Rim light (borda luminosa) para separar corpo do fundo
        paintLinha.style = Paint.Style.STROKE
        paintLinha.strokeWidth = r * 0.055f
        paintLinha.color = Color.argb(90, Color.red(clarear(corSec, 0.35f)), Color.green(clarear(corSec, 0.35f)), Color.blue(clarear(corSec, 0.35f)))
        canvas.drawCircle(0f, -r * 0.02f, r * 0.86f, paintLinha)

        // Contorno interno fino (definição)
        paintLinha.strokeWidth = r * 0.018f
        paintLinha.color = Color.argb(70, 255, 255, 255)
        canvas.drawCircle(0f, -r * 0.02f, r * 0.83f, paintLinha)
    }

    /** Cabeça simétrica suave — base anatômica compartilhada pelos 12 corpos. */
    private fun caminhoCabeca(
        r: Float,
        topo: Float = -0.86f,
        tempora: Float = 0.72f,
        mandibula: Float = 0.58f,
        queixo: Float = 0.72f
    ): Path = Path().apply {
        moveTo(0f, r * topo)
        // Metade direita: testa -> têmpora -> maçã do rosto -> queixo
        cubicTo(r * tempora * 0.55f, r * topo, r * tempora, r * topo * 0.5f, r * tempora, r * 0.02f)
        cubicTo(r * tempora, r * 0.44f, r * mandibula, r * queixo * 0.8f, 0f, r * queixo)
        // Metade esquerda espelhada
        cubicTo(-r * mandibula, r * queixo * 0.8f, -r * tempora, r * 0.44f, -r * tempora, r * 0.02f)
        cubicTo(-r * tempora, r * topo * 0.5f, -r * tempora * 0.55f, r * topo, 0f, r * topo)
        close()
    }

    private fun desenharSilhuetaRobo(canvas: Canvas, r: Float, corPrim: Int, corSec: Int) {
        // Cabeça blindada: chanfros laterais, testa reta e maxilar reforçado.
        paintCorpo.style = Paint.Style.FILL
        val path = tempPathCached.apply { reset()
            moveTo(-r * 0.58f, -r * 0.74f)
            lineTo(r * 0.58f, -r * 0.74f)
            lineTo(r * 0.78f, -r * 0.52f)
            lineTo(r * 0.78f, r * 0.44f)
            lineTo(r * 0.50f, r * 0.72f)
            lineTo(-r * 0.50f, r * 0.72f)
            lineTo(-r * 0.78f, r * 0.44f)
            lineTo(-r * 0.78f, -r * 0.52f)
            close()
        }
        canvas.drawPath(path, paintCorpo)

        // Placas de orelha
        paintSec.style = Paint.Style.FILL
        paintSec.color = corSec
        canvas.drawRoundRect(RectF(-r * 0.95f, -r * 0.26f, -r * 0.74f, r * 0.28f), r * 0.08f, r * 0.08f, paintSec)
        canvas.drawRoundRect(RectF(r * 0.74f, -r * 0.26f, r * 0.95f, r * 0.28f), r * 0.08f, r * 0.08f, paintSec)

        // Testeira rebitada
        paintLinha.style = Paint.Style.STROKE
        paintLinha.strokeWidth = r * 0.035f
        paintLinha.color = corSec
        canvas.drawLine(-r * 0.52f, -r * 0.48f, r * 0.52f, -r * 0.48f, paintLinha)
        canvas.drawCircle(-r * 0.42f, -r * 0.48f, r * 0.035f, paintSec)
        canvas.drawCircle(r * 0.42f, -r * 0.48f, r * 0.035f, paintSec)

        // Visor central hexagonal
        paintFill.style = Paint.Style.FILL
        paintFill.color = corSec
        val hex = tempPathCached.apply { reset()
            val rx = r * 0.26f
            val ry = r * 0.20f
            for (i in 0..5) {
                val angle = (i * 60 - 30) * (3.14159f / 180f)
                val x = rx * cos(angle)
                val y = ry * sin(angle)
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
        canvas.drawPath(hex, paintFill)

        // Grade de ventilação no maxilar
        paintLinha.strokeWidth = r * 0.02f
        for (i in -1..1) {
            val x = r * 0.14f * i
            canvas.drawLine(x, r * 0.34f, x, r * 0.56f, paintLinha)
        }
    }

    private fun desenharSilhuetaGata(canvas: Canvas, r: Float, corPrim: Int, corSec: Int) {
        // Orelhas felinas preenchidas e integradas ao crânio; rosto suave.
        paintCorpo.style = Paint.Style.FILL
        val orelhaEsq = Path().apply {
            moveTo(-r * 0.62f, -r * 0.54f)
            cubicTo(-r * 0.72f, -r * 0.88f, -r * 0.74f, -r * 1.02f, -r * 0.66f, -r * 1.06f)
            cubicTo(-r * 0.46f, -r * 0.98f, -r * 0.30f, -r * 0.86f, -r * 0.26f, -r * 0.80f)
            close()
        }
        val orelhaDir = Path().apply {
            moveTo(r * 0.62f, -r * 0.54f)
            cubicTo(r * 0.72f, -r * 0.88f, r * 0.74f, -r * 1.02f, r * 0.66f, -r * 1.06f)
            cubicTo(r * 0.46f, -r * 0.98f, r * 0.30f, -r * 0.86f, r * 0.26f, -r * 0.80f)
            close()
        }
        canvas.drawPath(orelhaEsq, paintCorpo)
        canvas.drawPath(orelhaDir, paintCorpo)
        canvas.drawPath(caminhoCabeca(r, topo = -0.86f, tempora = 0.74f, mandibula = 0.56f, queixo = 0.74f), paintCorpo)

        // Interiores das orelhas
        paintFill.style = Paint.Style.FILL
        paintFill.color = Color.argb(150, Color.red(corSec), Color.green(corSec), Color.blue(corSec))
        canvas.drawPath(Path().apply {
            moveTo(-r * 0.60f, -r * 0.62f)
            lineTo(-r * 0.65f, -r * 0.94f)
            lineTo(-r * 0.42f, -r * 0.82f)
            close()
        }, paintFill)
        canvas.drawPath(Path().apply {
            moveTo(r * 0.60f, -r * 0.62f)
            lineTo(r * 0.65f, -r * 0.94f)
            lineTo(r * 0.42f, -r * 0.82f)
            close()
        }, paintFill)

        // Focinho e bigodes
        paintLinha.style = Paint.Style.STROKE
        paintLinha.strokeWidth = r * 0.022f
        paintLinha.color = corSec
        canvas.drawArc(RectF(-r * 0.10f, r * 0.16f, r * 0.10f, r * 0.30f), 20f, 140f, false, paintLinha)
        for (i in 0..1) {
            val dy = r * (0.22f + i * 0.08f)
            canvas.drawLine(-r * 0.16f, dy, -r * 0.46f, dy - r * 0.04f, paintLinha)
            canvas.drawLine(r * 0.16f, dy, r * 0.46f, dy - r * 0.04f, paintLinha)
        }
    }

    private fun desenharSilhuetaDragoon(canvas: Canvas, r: Float, corPrim: Int, corSec: Int) {
        // Chifres curvos em segundo plano + cabeça com maxilar largo e escamas.
        paintSec.style = Paint.Style.FILL
        paintSec.color = corSec
        canvas.drawPath(Path().apply {
            moveTo(-r * 0.54f, -r * 0.62f)
            cubicTo(-r * 0.66f, -r * 0.94f, -r * 0.88f, -r * 1.08f, -r * 1.02f, -r * 1.00f)
            cubicTo(-r * 0.90f, -r * 0.82f, -r * 0.78f, -r * 0.68f, -r * 0.60f, -r * 0.54f)
            close()
        }, paintSec)
        canvas.drawPath(Path().apply {
            moveTo(r * 0.54f, -r * 0.62f)
            cubicTo(r * 0.66f, -r * 0.94f, r * 0.88f, -r * 1.08f, r * 1.02f, -r * 1.00f)
            cubicTo(r * 0.90f, -r * 0.82f, r * 0.78f, -r * 0.68f, r * 0.60f, -r * 0.54f)
            close()
        }, paintSec)

        paintCorpo.style = Paint.Style.FILL
        canvas.drawPath(caminhoCabeca(r, topo = -0.82f, tempora = 0.72f, mandibula = 0.60f, queixo = 0.74f), paintCorpo)

        // Sobrancelhas marcadas e narinas
        paintLinha.style = Paint.Style.STROKE
        paintLinha.strokeWidth = r * 0.045f
        paintLinha.color = corSec
        canvas.drawLine(-r * 0.44f, -r * 0.36f, -r * 0.14f, -r * 0.22f, paintLinha)
        canvas.drawLine(r * 0.44f, -r * 0.36f, r * 0.14f, -r * 0.22f, paintLinha)
        paintFill.style = Paint.Style.FILL
        paintFill.color = corSec
        canvas.drawCircle(-r * 0.11f, r * 0.22f, r * 0.035f, paintFill)
        canvas.drawCircle(r * 0.11f, r * 0.22f, r * 0.035f, paintFill)

        // Escamas nas têmporas
        paintLinha.strokeWidth = r * 0.02f
        for (i in 0..2) {
            val y = -r * (0.02f + i * 0.16f)
            canvas.drawLine(-r * 0.60f, y, -r * 0.44f, y + r * 0.10f, paintLinha)
            canvas.drawLine(r * 0.60f, y, r * 0.44f, y + r * 0.10f, paintLinha)
        }
    }

    private fun desenharSilhuetaAlien(canvas: Canvas, r: Float, corPrim: Int, corSec: Int) {
        // Crânio alongado, maçãs largas, queixo fino — proporção não humana.
        paintCorpo.style = Paint.Style.FILL
        canvas.drawPath(caminhoCabeca(r, topo = -1.02f, tempora = 0.74f, mandibula = 0.34f, queixo = 0.92f), paintCorpo)

        // Placas cranianas
        paintLinha.style = Paint.Style.STROKE
        paintLinha.strokeWidth = r * 0.02f
        paintLinha.color = Color.argb(150, Color.red(corSec), Color.green(corSec), Color.blue(corSec))
        canvas.drawArc(RectF(-r * 0.54f, -r * 0.82f, r * 0.54f, -r * 0.10f), 200f, 140f, false, paintLinha)
        canvas.drawArc(RectF(-r * 0.40f, -r * 0.94f, r * 0.40f, -r * 0.34f), 205f, 130f, false, paintLinha)

        // Sensores nas têmporas
        paintFill.style = Paint.Style.FILL
        paintFill.color = corSec
        canvas.drawCircle(-r * 0.62f, -r * 0.16f, r * 0.05f, paintFill)
        canvas.drawCircle(r * 0.62f, -r * 0.16f, r * 0.05f, paintFill)
    }

    private fun desenharSilhuetaAstronauta(canvas: Canvas, r: Float, corPrim: Int, corSec: Int) {
        // Casco quase esférico e visor amplo.
        paintCorpo.style = Paint.Style.FILL
        canvas.drawPath(caminhoCabeca(r, topo = -0.94f, tempora = 0.86f, mandibula = 0.80f, queixo = 0.82f), paintCorpo)

        // Visor
        paintSec.style = Paint.Style.STROKE
        paintSec.strokeWidth = r * 0.055f
        paintSec.color = corSec
        canvas.drawRoundRect(RectF(-r * 0.56f, -r * 0.46f, r * 0.56f, r * 0.14f), r * 0.24f, r * 0.24f, paintSec)

        // Reflexo diagonal do visor
        paintLinha.style = Paint.Style.STROKE
        paintLinha.strokeWidth = r * 0.05f
        paintLinha.color = Color.argb(80, 255, 255, 255)
        canvas.drawLine(-r * 0.30f, -r * 0.30f, r * 0.06f, -r * 0.06f, paintLinha)

        // Colarinho pressurizado
        paintSec.style = Paint.Style.FILL
        canvas.drawRoundRect(RectF(-r * 0.52f, r * 0.62f, r * 0.52f, r * 0.80f), r * 0.10f, r * 0.10f, paintSec)
    }

    private fun desenharSilhuetaAnjo(canvas: Canvas, r: Float, corPrim: Int, corSec: Int) {
        // Rosto suave e auréola aberta acima da cabeça.
        paintCorpo.style = Paint.Style.FILL
        canvas.drawPath(caminhoCabeca(r, topo = -0.84f, tempora = 0.68f, mandibula = 0.50f, queixo = 0.78f), paintCorpo)

        // Auréola
        paintSec.style = Paint.Style.STROKE
        paintSec.strokeWidth = r * 0.055f
        paintSec.color = corSec
        canvas.drawOval(RectF(-r * 0.42f, -r * 1.16f, r * 0.42f, -r * 0.90f), paintSec)

        // Gola de penas
        paintLinha.style = Paint.Style.STROKE
        paintLinha.strokeWidth = r * 0.03f
        for (i in -2..2) {
            val x = r * 0.16f * i
            canvas.drawArc(
                RectF(x - r * 0.12f, r * 0.50f, x + r * 0.12f, r * 0.74f),
                200f, 140f, false, paintLinha
            )
        }
    }

    private fun desenharSilhuetaNinja(canvas: Canvas, r: Float, corPrim: Int, corSec: Int) {
        // Queixo afilado, faixa na testa e máscara cobrindo a parte inferior.
        paintCorpo.style = Paint.Style.FILL
        canvas.drawPath(caminhoCabeca(r, topo = -0.88f, tempora = 0.70f, mandibula = 0.44f, queixo = 0.84f), paintCorpo)

        // Faixa da testa com pontas soltas
        paintSec.style = Paint.Style.FILL
        paintSec.color = corSec
        canvas.drawRect(-r * 0.68f, -r * 0.46f, r * 0.68f, -r * 0.30f, paintSec)
        canvas.drawPath(Path().apply {
            moveTo(r * 0.60f, -r * 0.40f)
            lineTo(r * 0.95f, -r * 0.52f)
            lineTo(r * 0.72f, -r * 0.22f)
            close()
        }, paintSec)

        // Máscara facial inferior
        paintFill.style = Paint.Style.FILL
        paintFill.color = Color.argb(120, Color.red(corSec), Color.green(corSec), Color.blue(corSec))
        canvas.drawPath(Path().apply {
            moveTo(-r * 0.62f, -r * 0.02f)
            cubicTo(-r * 0.52f, r * 0.44f, -r * 0.24f, r * 0.78f, 0f, r * 0.84f)
            cubicTo(r * 0.24f, r * 0.78f, r * 0.52f, r * 0.44f, r * 0.62f, -r * 0.02f)
            close()
        }, paintFill)
    }

    private fun desenharSilhueteCiborgue(canvas: Canvas, r: Float, corPrim: Int, corSec: Int) {
        // Metade do rosto em placas metálicas, com circuitos e rebites.
        paintCorpo.style = Paint.Style.FILL
        canvas.drawPath(caminhoCabeca(r, topo = -0.86f, tempora = 0.74f, mandibula = 0.56f, queixo = 0.74f), paintCorpo)

        paintSec.style = Paint.Style.FILL
        paintSec.color = Color.argb(215, Color.red(corSec), Color.green(corSec), Color.blue(corSec))
        canvas.drawPath(Path().apply {
            moveTo(0f, -r * 0.80f)
            lineTo(r * 0.66f, -r * 0.54f)
            lineTo(r * 0.74f, r * 0.32f)
            lineTo(r * 0.30f, r * 0.70f)
            lineTo(0f, r * 0.72f)
            close()
        }, paintSec)

        // Circuitos
        paintLinha.style = Paint.Style.STROKE
        paintLinha.strokeWidth = r * 0.022f
        paintLinha.color = clarear(corSec, 0.45f)
        canvas.drawLine(r * 0.12f, -r * 0.42f, r * 0.52f, -r * 0.30f, paintLinha)
        canvas.drawLine(r * 0.52f, -r * 0.30f, r * 0.52f, r * 0.10f, paintLinha)
        canvas.drawLine(r * 0.20f, r * 0.28f, r * 0.56f, r * 0.16f, paintLinha)

        // Rebites
        paintFill.style = Paint.Style.FILL
        paintFill.color = Color.WHITE
        canvas.drawCircle(r * 0.16f, -r * 0.34f, r * 0.03f, paintFill)
        canvas.drawCircle(r * 0.58f, r * 0.02f, r * 0.03f, paintFill)
        canvas.drawCircle(r * 0.30f, r * 0.54f, r * 0.03f, paintFill)
    }

    private fun desenharSilhuetaFada(canvas: Canvas, r: Float, corPrim: Int, corSec: Int) {
        // Rosto em coração, orelhas pontudas e brilhos etéreos.
        paintCorpo.style = Paint.Style.FILL
        canvas.drawPath(Path().apply {
            moveTo(-r * 0.62f, -r * 0.52f)
            lineTo(-r * 1.00f, -r * 0.76f)
            lineTo(-r * 0.68f, -r * 0.06f)
            close()
        }, paintCorpo)
        canvas.drawPath(Path().apply {
            moveTo(r * 0.62f, -r * 0.52f)
            lineTo(r * 1.00f, -r * 0.76f)
            lineTo(r * 0.68f, -r * 0.06f)
            close()
        }, paintCorpo)
        canvas.drawPath(caminhoCabeca(r, topo = -0.82f, tempora = 0.72f, mandibula = 0.40f, queixo = 0.88f), paintCorpo)

        // Interior das orelhas
        paintLinha.style = Paint.Style.STROKE
        paintLinha.strokeWidth = r * 0.025f
        paintLinha.color = Color.argb(160, Color.red(corSec), Color.green(corSec), Color.blue(corSec))
        canvas.drawLine(-r * 0.66f, -r * 0.54f, -r * 0.88f, -r * 0.70f, paintLinha)
        canvas.drawLine(r * 0.66f, -r * 0.54f, r * 0.88f, -r * 0.70f, paintLinha)

        // Brilhos
        paintFill.style = Paint.Style.FILL
        paintFill.color = Color.argb(200, 255, 255, 255)
        canvas.drawCircle(-r * 0.46f, -r * 0.66f, r * 0.035f, paintFill)
        canvas.drawCircle(r * 0.46f, -r * 0.66f, r * 0.035f, paintFill)
    }

    private fun desenharSilhuetaSamurai(canvas: Canvas, r: Float, corPrim: Int, corSec: Int) {
        // Rosto firme sob um kabuto com abas laterais e crista frontal.
        paintCorpo.style = Paint.Style.FILL
        canvas.drawPath(caminhoCabeca(r, topo = -0.64f, tempora = 0.66f, mandibula = 0.56f, queixo = 0.80f), paintCorpo)

        // Domo do capacete
        paintSec.style = Paint.Style.FILL
        paintSec.color = corSec
        canvas.drawPath(Path().apply {
            moveTo(-r * 0.84f, -r * 0.24f)
            cubicTo(-r * 0.92f, -r * 0.86f, -r * 0.30f, -r * 1.02f, 0f, -r * 1.02f)
            cubicTo(r * 0.30f, -r * 1.02f, r * 0.92f, -r * 0.86f, r * 0.84f, -r * 0.24f)
            cubicTo(r * 0.50f, -r * 0.40f, -r * 0.50f, -r * 0.40f, -r * 0.84f, -r * 0.24f)
            close()
        }, paintSec)

        // Abas laterais (fukigaeshi)
        canvas.drawRoundRect(RectF(-r * 1.00f, -r * 0.34f, -r * 0.70f, r * 0.06f), r * 0.08f, r * 0.08f, paintSec)
        canvas.drawRoundRect(RectF(r * 0.70f, -r * 0.34f, r * 1.00f, r * 0.06f), r * 0.08f, r * 0.08f, paintSec)

        // Crista frontal
        paintFill.style = Paint.Style.FILL
        paintFill.color = clarear(corPrim, 0.35f)
        canvas.drawPath(Path().apply {
            moveTo(-r * 0.10f, -r * 0.92f)
            lineTo(0f, -r * 1.22f)
            lineTo(r * 0.10f, -r * 0.92f)
            close()
        }, paintFill)
    }

    private fun desenharSilhuetaDemonio(canvas: Canvas, r: Float, corPrim: Int, corSec: Int) {
        // Chifres altos, maçãs salientes e queixo em V.
        paintSec.style = Paint.Style.FILL
        paintSec.color = corSec
        canvas.drawPath(Path().apply {
            moveTo(-r * 0.50f, -r * 0.64f)
            cubicTo(-r * 0.62f, -r * 0.98f, -r * 0.86f, -r * 1.12f, -r * 1.00f, -r * 1.02f)
            cubicTo(-r * 0.86f, -r * 0.84f, -r * 0.72f, -r * 0.66f, -r * 0.56f, -r * 0.54f)
            close()
        }, paintSec)
        canvas.drawPath(Path().apply {
            moveTo(r * 0.50f, -r * 0.64f)
            cubicTo(r * 0.62f, -r * 0.98f, r * 0.86f, -r * 1.12f, r * 1.00f, -r * 1.02f)
            cubicTo(r * 0.86f, -r * 0.84f, r * 0.72f, -r * 0.66f, r * 0.56f, -r * 0.54f)
            close()
        }, paintSec)

        paintCorpo.style = Paint.Style.FILL
        canvas.drawPath(caminhoCabeca(r, topo = -0.82f, tempora = 0.74f, mandibula = 0.44f, queixo = 0.84f), paintCorpo)

        // Sobrancelhas em V
        paintLinha.style = Paint.Style.STROKE
        paintLinha.strokeWidth = r * 0.045f
        paintLinha.color = corSec
        canvas.drawLine(-r * 0.42f, -r * 0.36f, -r * 0.14f, -r * 0.22f, paintLinha)
        canvas.drawLine(r * 0.42f, -r * 0.36f, r * 0.14f, -r * 0.22f, paintLinha)
    }

    private fun desenharSilhuetaMago(canvas: Canvas, r: Float, corPrim: Int, corSec: Int) {
        // Rosto sereno, barba longa e chapéu cônico inclinado.
        paintCorpo.style = Paint.Style.FILL
        canvas.drawPath(caminhoCabeca(r, topo = -0.78f, tempora = 0.68f, mandibula = 0.52f, queixo = 0.80f), paintCorpo)

        // Barba
        paintSec.style = Paint.Style.FILL
        paintSec.color = Color.argb(220, Color.red(corSec), Color.green(corSec), Color.blue(corSec))
        canvas.drawPath(Path().apply {
            moveTo(-r * 0.48f, r * 0.34f)
            cubicTo(-r * 0.52f, r * 0.86f, -r * 0.18f, r * 1.10f, 0f, r * 1.16f)
            cubicTo(r * 0.18f, r * 1.10f, r * 0.52f, r * 0.86f, r * 0.48f, r * 0.34f)
            cubicTo(r * 0.24f, r * 0.50f, -r * 0.24f, r * 0.50f, -r * 0.48f, r * 0.34f)
            close()
        }, paintSec)

        // Chapéu cônico inclinado
        paintSec.color = corSec
        canvas.drawPath(Path().apply {
            moveTo(-r * 0.88f, -r * 0.58f)
            cubicTo(-r * 0.58f, -r * 0.74f, -r * 0.18f, -r * 0.78f, r * 0.10f, -r * 0.70f)
            lineTo(r * 0.32f, -r * 1.58f)
            cubicTo(r * 0.56f, -r * 1.06f, r * 0.80f, -r * 0.80f, r * 0.88f, -r * 0.58f)
            close()
        }, paintSec)

        // Estrela no chapéu
        paintFill.style = Paint.Style.FILL
        paintFill.color = clarear(corPrim, 0.45f)
        canvas.drawCircle(r * 0.04f, -r * 0.92f, r * 0.055f, paintFill)
    }


    private fun desenharSilhuetaPadrao(canvas: Canvas, r: Float, corPrim: Int) {
        // Fallback: círculo simples com contorno
        paintCorpo.color = corPrim
        canvas.drawCircle(0f, 0f, r, paintCorpo)
        paintLinha.color = Color.WHITE
        paintLinha.strokeWidth = r * 0.1f
        canvas.drawCircle(0f, 0f, r, paintLinha)
    }

    /**
     * Marca visual da fase da vida — cada etapa tem um detalhe próprio:
     * filhote (tufo), jovem (faíscas), adulto (núcleo), maduro (ombreiras),
     * sábio (lua prateada). Nada de círculo fechado ao redor do corpo.
     */
    private fun desenharMarcaDaFase(
        canvas: Canvas,
        r: Float,
        faseVida: FaseVida,
        corPrim: Int,
        corSec: Int
    ) {
        paintFill.shader = null
        paintFill.style = Paint.Style.FILL
        when (faseVida) {
            FaseVida.FILHOTE -> {
                // Tufo de penugem no topo da cabeça
                paintFill.color = clarear(corPrim, 0.35f)
                val tufo = Path().apply {
                    moveTo(-r * 0.10f, -r * 0.88f)
                    lineTo(0f, -r * 1.16f)
                    lineTo(r * 0.10f, -r * 0.88f)
                    close()
                }
                canvas.drawPath(tufo, paintFill)
                paintFill.color = corSec
                canvas.drawCircle(0f, -r * 1.10f, r * 0.045f, paintFill)
            }
            FaseVida.JOVEM -> {
                // Faíscas de energia nas têmporas
                paintFill.color = clarear(corPrim, 0.5f)
                canvas.drawCircle(-r * 0.78f, -r * 0.58f, r * 0.05f, paintFill)
                canvas.drawCircle(r * 0.78f, -r * 0.58f, r * 0.05f, paintFill)
            }
            FaseVida.ADULTO -> {
                // Núcleo firme no peito
                paintFill.color = Color.argb(200, 255, 255, 255)
                canvas.drawCircle(0f, r * 0.18f, r * 0.06f, paintFill)
            }
            FaseVida.MADURO -> {
                // Ombreiras marcadas
                paintSec.color = clarear(corSec, 0.25f)
                paintSec.style = Paint.Style.STROKE
                paintSec.strokeWidth = r * 0.07f
                canvas.drawArc(
                    RectF(-r * 1.02f, -r * 0.62f, r * 0.02f, r * 0.22f),
                    200f, 120f, false, paintSec
                )
                canvas.drawArc(
                    RectF(-r * 0.02f, -r * 0.62f, r * 1.02f, r * 0.22f),
                    220f, 120f, false, paintSec
                )
            }
            FaseVida.SABIO -> {
                // Lua prateada acima da cabeça (arco aberto)
                paintSec.color = Color.argb(215, 226, 232, 240)
                paintSec.style = Paint.Style.STROKE
                paintSec.strokeWidth = r * 0.06f
                canvas.drawArc(
                    RectF(-r * 0.42f, -r * 1.30f, r * 0.42f, -r * 0.86f),
                    20f, 220f, false, paintSec
                )
            }
        }
    }

    /** --------------------------------------------------------------
     *  2. APÊNDICES E ACESSÓRIOS DINÂMICOS POR TIPO
     * -------------------------------------------------------------- */

    private fun desenharApendices(canvas: Canvas, r: Float, tipo: TiposMascote, cor: Int, fase: Float) {
        if (!CopilotSettings.acessoriosCorpoAtivos) return
        when (tipo) {
            TiposMascote.ANJO, TiposMascote.FADA, TiposMascote.DRAGAO -> desenharAsasEFada(canvas, r, cor, fase)
            TiposMascote.GATA, TiposMascote.DEMONIO -> desenharCaudaGataDemonio(canvas, r, cor, fase)
            TiposMascote.ROBO, TiposMascote.CIBORGUE -> {
                // Mini telas/painéis são opcionais e independentes.
                if (CopilotSettings.miniTelasAtivas) desenharPainelaisRobo(canvas, r, cor, fase)
            }
            TiposMascote.NINJA -> desenharOrelhasNinja(canvas, r, cor, fase)
            TiposMascote.SAMURAI -> desenharCapaSamurai(canvas, r, cor, fase)
            TiposMascote.MAGO -> desenharOrbeMago(canvas, r, cor, fase)
            else -> {}
        }
    }

    private fun desenharAsasEFada(canvas: Canvas, r: Float, cor: Int, fase: Float) {
        paintNeon.color = cor
        paintNeon.strokeWidth = r * 0.04f
        val angulo = fase * 3.5f
        for (lado in listOf(-1f, 1f)) {
            canvas.save()
            canvas.scale(lado, 1f)
            canvas.rotate(angulo)
            // Asa simples como linha/patrulha saindo das costas
            canvas.drawLine(0f, -r * 0.3f, lado * r * 1.5f, r * 0.3f, paintNeon)
            canvas.restore()
        }
    }

    private fun desenharCaudaGataDemonio(canvas: Canvas, r: Float, cor: Int, fase: Float) {
        paintNeon.color = cor
        paintNeon.strokeWidth = r * 0.08f
        val path = Path().apply {
            val t = fase * 4.0f
            moveTo(0f, r * 0.6f)
            quadTo(sin(t) * r * 0.7f, r * 1.2f, cos(t) * r * 0.9f, r * 0.8f)
        }
        canvas.drawPath(path, paintNeon)
    }

    private fun desenharPainelaisRobo(canvas: Canvas, r: Float, cor: Int, fase: Float) {
        paintNeon.color = cor
        paintNeon.strokeWidth = r * 0.03f
        // Painéis laterais que "piscam" com a fase
        val fases = intArrayOf(0, 45, 90, 135)
        for (f in fases) {
            val angRad = (f + fase * 10) * (3.14159f / 180f)
            val dx = cos(angRad) * r * 0.5f
            val dy = sin(angRad) * r * 0.5f
            canvas.drawLine(-dx, -dy, dx, dy, paintNeon)
        }
    }

    private fun desenharOrelhasNinja(canvas: Canvas, r: Float, cor: Int, fase: Float) {
        paintNeon.color = cor
        paintNeon.strokeWidth = r * 0.05f
        val angulo = fase * 2f
        for (lado in listOf(-1f, 1f)) {
            canvas.save()
            canvas.scale(lado, 1f)
            canvas.rotate(angulo)
            canvas.drawLine(0f, -r * 0.3f, lado * r * 0.8f, -r * 1.0f, paintNeon)
            canvas.restore()
        }
    }

    private fun desenharCapaSamurai(canvas: Canvas, r: Float, cor: Int, fase: Float) {
        paintNeon.color = cor
        paintNeon.strokeWidth = r * 0.05f
        // Capa fluindo para trás
        val path = Path().apply {
            moveTo(0f, -r * 0.5f)
            quadTo(sin(fase * 2f) * r * 0.8f, -r * 1.2f, cos(fase * 2f) * r * 0.6f, -r * 0.8f)
        }
        canvas.drawPath(path, paintNeon)
    }

    private fun desenharOrbeMago(canvas: Canvas, r: Float, cor: Int, fase: Float) {
        paintNeon.color = cor
        paintNeon.strokeWidth = 6f
        val angulo = fase * 2.5f
        val ox = cos(angulo) * r * 0.9f
        val oy = sin(angulo) * r * 0.9f
        canvas.drawCircle(ox, oy, 12f, paintNeon)
    }

    /** --------------------------------------------------------------
     *  3. ROSTO REATIVO + LIP-SYNC + OLHAR EM TEMPO REAL
     * -------------------------------------------------------------- */

    private fun desenharFaceReativa(
        canvas: Canvas,
        r: Float,
        tipo: TiposMascote,
        feminino: Boolean,
        corNeon: Int,
        olharX: Float,
        olharY: Float,
        pulsoAudio: Float
    ) {
        // --- Olhar que segue o ponto (normalizado -1..1) ---
        paintLinha.color = Color.WHITE
        paintLinha.strokeWidth = r * 0.02f

        // Ponto central do olho (posições relativas ao corpo)
        val olhoEsqX = -r * 0.28f
        val olhoDirX = r * 0.28f
        val olhoY = -r * 0.1f

        // Aplicar offset de olhar
        val olhoEsqXOffset = olhoEsqX + (olharX * r * 0.08f)
        val olhoDirXOffset = olhoDirX + (olharX * r * 0.08f)
        val olhoEsqYOffset = olhoY + (olharY * r * 0.05f)
        val olhoDirYOffset = olhoY + (olharY * r * 0.05f)

        // Esferas dos olhos (brancas)
        paintFill.color = Color.WHITE
        canvas.drawCircle(olhoEsqXOffset, olhoEsqYOffset, r * 0.14f, paintFill)
        canvas.drawCircle(olhoDirXOffset, olhoDirYOffset, r * 0.14f, paintFill)

        // Pupilas (seguem o olhar com pequeno atraso suave)
        // Cor vem da paleta escolhida (antes era fixa por tipo e não mudava).
        paintFill.color = corNeon
        canvas.drawCircle(olhoEsqXOffset, olhoEsqYOffset, r * 0.09f, paintFill)
        canvas.drawCircle(olhoDirXOffset, olhoDirYOffset, r * 0.09f, paintFill)

        // Brilho especular: pequeno ponto de luz que dá vida ao olhar
        paintFill.color = Color.WHITE
        canvas.drawCircle(olhoEsqXOffset - r * 0.03f, olhoEsqYOffset - r * 0.035f, r * 0.028f, paintFill)
        canvas.drawCircle(olhoDirXOffset - r * 0.03f, olhoDirYOffset - r * 0.035f, r * 0.028f, paintFill)

        // --- Lip-Sync (boca pulsando com áudio) ---
        val abertura = (pulsoAudio - 1.0f).coerceIn(-0.2f, 0.3f) * r * 0.4f
        paintNeon.color = corNeon
        if (abertura > 0f) {
            canvas.drawArc(
                RectF(olhoEsqXOffset - r * 0.1f, olhoEsqYOffset + r * 0.1f,
                      olhoDirXOffset + r * 0.1f, olhoEsqYOffset + r * 0.4f + abertura),
                -45f, 90f, false, paintNeon
            )
        } else {
            // Boca fechada discreta
            canvas.drawLine(
                olhoEsqXOffset - r * 0.05f, olhoEsqYOffset + r * 0.05f,
                olhoDirXOffset + r * 0.05f, olhoEsqYOffset + r * 0.05f,
                paintNeon
            )
        }

        // --- Bochechas + cílios (somente feminino) ---
        if (feminino) {
            paintFill.color = corNeon
            canvas.drawCircle(olhoEsqXOffset - r * 0.25f, olhoEsqYOffset + r * 0.2f, r * 0.07f, paintFill)
            canvas.drawCircle(olhoDirXOffset + r * 0.25f, olhoDirYOffset + r * 0.2f, r * 0.07f, paintFill)
            // Cílios: 3 traços em cada canto externo do olho
            paintLinha.color = Color.WHITE
            paintLinha.strokeWidth = r * 0.018f
            val cantoEsqX = olhoEsqXOffset - r * 0.14f
            val cantoDirX = olhoDirXOffset + r * 0.14f
            for (i in 0 until 3) {
                val dy = (i - 1) * r * 0.05f
                canvas.drawLine(cantoEsqX, olhoEsqYOffset + dy, cantoEsqX - r * 0.07f, olhoEsqYOffset + dy - r * 0.06f, paintLinha)
                canvas.drawLine(cantoDirX, olhoDirYOffset + dy, cantoDirX + r * 0.07f, olhoDirYOffset + dy - r * 0.06f, paintLinha)
            }
        } else {
            // Sobrancelhas retas e marcadas (masculino)
            paintLinha.color = corNeon
            paintLinha.strokeWidth = r * 0.03f
            canvas.drawLine(olhoEsqXOffset - r * 0.1f, olhoEsqYOffset - r * 0.18f, olhoEsqXOffset + r * 0.1f, olhoEsqYOffset - r * 0.16f, paintLinha)
            canvas.drawLine(olhoDirXOffset - r * 0.1f, olhoDirYOffset - r * 0.16f, olhoDirXOffset + r * 0.1f, olhoDirYOffset - r * 0.18f, paintLinha)
        }

        // --- Bigode (apenas masculino) ---
        paintLinha.color = corNeon
        paintLinha.strokeWidth = r * 0.02f
        // ... bigode simplificado
    }

    /** --------------------------------------------------------------
     *  4. EFEITO MODO SECRETO ULTRA
     * -------------------------------------------------------------- */

    private fun desenharEfeitoUltraSecreto(canvas: Canvas, r: Float, fase: Float) {
        // Distorção espacial + partículas orbitais + mudança de escala
        paintNeon.color = Color.parseColor("#FFD700")
        paintNeon.strokeWidth = 3f

        // Anéis orbitais giratórios
        for (i in 0 until 3) {
            val ang = fase * 1.5f + (i * 2.09f)
            val cx = cos(ang) * r * 1.2f
            val cy = sin(ang) * r * 1.2f
            canvas.drawCircle(cx, cy, 8f, paintNeon)
        }

        // Pulsação de escala síncrona
        val escala = 1.0f + sin(fase * 3.0f) * 0.1f
        // Nota: a escala é aplicada pelo chamador (MascotAvatarView)
    }

    /** --------------------------------------------------------------
     *  5. CORPO COMPLETO FX — cabeça, braços, pernas, núcleo de energia,
     *     crista, aura interna e faíscas orbitais.
     *  Movimento sincronizado com `fase` (radianos, 0..2π).
     * -------------------------------------------------------------- */

    private fun desenharCorpoCompletoFX(
        canvas: Canvas,
        r: Float,
        corPrim: Int,
        corSec: Int,
        fase: Float,
        tipo: TiposMascote
    ) {
        // FX genérico compartilhado (pernas/crista/núcleo) só em tipos humanoides compatíveis.
        // Para os demais, a silhueta do tipo já é a geometria exclusiva (sem corpo base por trás).
        if (tipo !in TIPOS_HUMANOIDES) return

        // Misturador de alpha local (cor + alfa 0-255)
        fun comAlfa(cor: Int, alfa: Int) =
            Color.argb(alfa, Color.red(cor), Color.green(cor), Color.blue(cor))

        // ---------- 1. AURA INTERNA removida (contorno limpo) ----------

        // ---------- 2. BRAÇOS: único par, desenhado em MascotAvatarView.desenharBracos() ----------
        // (removido o par duplicado que existia aqui — braços/vashands apareciam em dobro)
        // ---------- 3. PERNAS: desativadas no FX genérico (evita sobreposição por trás nos 12 corpos) ----------

        // ---------- 4. N        // ---------- 4. NÚCLEO DE ENERGIA NO PEITO (pulsa forte) ----------
        val pulso = 1f + sin(fase * 3.2f) * 0.22f
        val coreR = r * 0.20f * pulso
        // Núcleo em camadas (sem alocação de Shader por frame)
        paintFill.color = comAlfa(corPrim, 46)
        canvas.drawCircle(0f, r * 0.33f, coreR * 2.1f, paintFill)
        paintFill.color = comAlfa(corPrim, 140)
        canvas.drawCircle(0f, r * 0.33f, coreR * 1.35f, paintFill)
        paintFill.color = comAlfa(Color.WHITE, 245)
        canvas.drawCircle(0f, r * 0.33f, coreR * 0.62f, paintFill)
        // Anel fino ao redor do núcleo (gira com a fase)
        paintNeon.color = comAlfa(Color.WHITE, 200)
        paintNeon.strokeWidth = r * 0.022f
        paintNeon.style = Paint.Style.STROKE
        canvas.drawCircle(0f, r * 0.33f, coreR * 1.25f, paintNeon)

        // ---------- 5. CRISTA: desativada no FX genérico (evita forma extra atrás/sobre cabeças dos 12 corpos) ----------

        // ---------- 6. ESTRELAS        // ---------- 6. ESTRELAS DE FAÍSCA ORBITANDO removidas (sem elementos soltos em volta) ----------

        // ---------- 7. REFLEXO VARRENDO A CABEÇA (brilho móvel) ----------
        val sweepX = sin(fase * 0.65f) * r * 0.4f
        paintNeon.color = Color.argb(150, 255, 255, 255)
        paintNeon.strokeWidth = r * 0.045f
        paintNeon.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(
            -r * 0.30f + sweepX, -r * 0.56f,
            r * 0.30f + sweepX, -r * 0.56f,
            paintNeon
        )

        // ---------- 8. SOMBRA SUAVE ANCORADA EM CIMA ----------
        // Feixe de luz vindo de cima (rim lighting) — gradiente cacheado
        if (rimGradient == null) {
            rimGradient = LinearGradient(
                0f, -0.8f, 0f, 0.8f,
                intArrayOf(
                    Color.argb(110, 255, 255, 255),
                    Color.TRANSPARENT,
                    Color.argb(70, 0, 0, 0)
                ),
                floatArrayOf(0f, 0.42f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        rimMatrixCached.reset()
        rimMatrixCached.setScale(r, r)
        rimGradient?.setLocalMatrix(rimMatrixCached)
        rimPaintCached.shader = rimGradient
        // Path de recorte circular (reutilizado, sem alocação por frame)
        rimClipPath.rewind()
        rimClipPath.addCircle(0f, 0f, r * 0.95f, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(rimClipPath)
        canvas.drawRect(-r, -r, r, r, rimPaintCached)
        canvas.restore()
    }

    /** Estrela de 4 pontas para as faíscas orbitais (desenhada pequena). */
    private fun starPath2(raio: Float): Path {
        val path = Path()
        for (i in 0 until 8) {
            val ang = Math.PI * i / 4.0
            val rad = if (i % 2 == 0) raio else raio * 0.38f
            val x = (cos(ang) * rad).toFloat()
            val y = (sin(ang) * rad).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return path
    }
}
