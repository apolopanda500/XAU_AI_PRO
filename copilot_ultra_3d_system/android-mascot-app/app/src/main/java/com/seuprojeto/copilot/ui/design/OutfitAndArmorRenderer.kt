package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.graphics.*
import com.seuprojeto.copilot.CopilotSettings
import com.seuprojeto.copilot.MascotRoupas
import kotlin.math.sin

/**
 * Trajes reais desenhados sobre o tronco/ombros/peitoral do mascote.
 * Mapeia os IDs do app (CopilotSettings.roupaId / MascotRoupa) para os 8 looks
 * estruturados, para que o seletor existente mude a VESTIMENTA de verdade.
 */
enum class TrajeMascote(val id: String, val nome: String) {
    PADRAO_NUCLEO("TRAJE_PADRAO", "Nucleo Base"),
    TERNO_TRADER("TRAJE_TRADER", "Terno Executivo de Mercado"),
    ARMADURA_MECHA("TRAJE_MECHA", "Armadura Titanio MK-IV"),
    MANTO_ARCANO("TRAJE_ARCANO", "Manto Runico Celestial"),
    KIMONO_CYBER("TRAJE_NINJA", "Traje Tatico Shinobi"),
    TRAJE_ESPACIAL("TRAJE_ASTRO", "Traje Orbital Espacial"),
    JAQUETA_NEON("TRAJE_CYBER", "Jaqueta Cyberpunk 2099"),
    ARMADURA_SOBERANA("TRAJE_OMEGA", "Regalia Imperial Omega")
}

object OutfitAndArmorRenderer {

    @Volatile
    private var trajeCache: TrajeMascote? = null

    private val paintTecido = Paint(Paint.ANTI_ALIAS_FLAG)
    private val paintDetalhe = Paint(Paint.ANTI_ALIAS_FLAG)
    private val paintBorda = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    // Geometria reutilizada por frame (desenho imediato sequencial, sem retenção entre painéis).
    private val pathTraje1 = Path()
    private val pathTraje2 = Path()
    private val rectTraje = RectF()
    private val rectTrajeBounds = RectF()
    private val rectTrajeTmp = RectF()

    /** Mapeia o id de roupa salvo no app para o look renderizado. */
    private fun mapear(roupaId: String): TrajeMascote = when (roupaId.trim().lowercase()) {
        "", "aventureiro", "piloto" -> if (roupaId == "piloto") TrajeMascote.TRAJE_ESPACIAL else TrajeMascote.JAQUETA_NEON
        "cozinheiro" -> TrajeMascote.PADRAO_NUCLEO
        "cavaleiro", "super_heroi" -> TrajeMascote.ARMADURA_MECHA
        "bruxo", "senhor_tempo", "reina_elfica" -> TrajeMascote.MANTO_ARCANO
        "pirata" -> TrajeMascote.JAQUETA_NEON
        "ice_queen" -> TrajeMascote.TRAJE_ESPACIAL
        "imperador", "deus_cosmico" -> TrajeMascote.ARMADURA_SOBERANA
        else -> TrajeMascote.values().firstOrNull { it.id.equals(roupaId, ignoreCase = true) }
            ?: TrajeMascote.PADRAO_NUCLEO
    }

    /** Traje ativo (cache em memoria + leitura das preferencias). */
    fun obterTrajeAtivo(context: Context): TrajeMascote {
        trajeCache?.let { return it }
        CopilotSettings.init(context)
        val encontrado = mapear(CopilotSettings.roupaId)
        trajeCache = encontrado
        return encontrado
    }

    /** Invalida o cache (chamado pelos seletores de traje). */
    fun invalidarCache() {
        trajeCache = null
    }

    /** Equipa um traje do sistema instantaneamente (0ms, sem piscar a tela). */
    fun equiparTrajeInstantaneo(context: Context, traje: TrajeMascote) {
        trajeCache = traje
        CopilotSettings.init(context)
        CopilotSettings.roupaId = traje.id
    }

    /** Desenha a roupa/traje real sobre o tronco e ombros com acabamento 3D. */
    fun desenharTrajeSobreCorpo(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        raio: Float,
        traje: TrajeMascote,
        corPaletaPrimaria: Int,
        corPaletaSecundaria: Int,
        faseRespiracao: Float
    ) {
        canvas.save()
        canvas.translate(cx, cy)
        // Zona segura: traje nunca cobre o rosto (rosto fica acima de y ~ 0).
        canvas.clipRect(-raio * 1.6f, raio * 0.10f, raio * 1.6f, raio * 1.6f)

        val resp = sin(faseRespiracao * 2.5f) * 2.0f
        val topT = raio * 0.24f + resp
        val botT = raio * 0.90f + resp
        val ombro = raio * 0.64f

        fun cor(hex: String) = Color.parseColor(hex)
        fun mix(a: Int, b: Int, t: Float): Int {
            val it = t.coerceIn(0f, 1f)
            return Color.argb(255,
                (Color.red(a) + (Color.red(b) - Color.red(a)) * it).toInt(),
                (Color.green(a) + (Color.green(b) - Color.green(a)) * it).toInt(),
                (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * it).toInt())
        }
        fun shade(c: Int, f: Float) = mix(c, if (f >= 0) Color.WHITE else Color.BLACK, kotlin.math.abs(f))
        fun fillGrad(rf: RectF, top: Int, bottom: Int) {
            paintTecido.shader = LinearGradient(rf.left, rf.top, rf.left, rf.bottom, top, bottom, Shader.TileMode.CLAMP)
        }
        fun clearFill() { paintTecido.shader = null; paintTecido.style = Paint.Style.FILL }
        fun stroke(c: Int, w: Float) { paintBorda.shader = null; paintBorda.style = Paint.Style.STROKE; paintBorda.color = c; paintBorda.strokeWidth = w }
        fun drawPanel(path: Path, top: Int, bottom: Int, rim: Int) {
            val b = rectTrajeBounds; path.computeBounds(b, true)
            fillGrad(b, top, bottom); paintTecido.style = Paint.Style.FILL
            canvas.drawPath(path, paintTecido); clearFill()
            stroke(shade(rim, 0.35f), 1.6f); canvas.drawPath(path, paintBorda)
        }
        fun drawRRect(rf: RectF, rad: Float, top: Int, bottom: Int, rim: Int) {
            fillGrad(rf, top, bottom); paintTecido.style = Paint.Style.FILL
            canvas.drawRoundRect(rf, rad, rad, paintTecido); clearFill()
            stroke(shade(rim, 0.35f), 1.6f); canvas.drawRoundRect(rf, rad, rad, paintBorda)
        }
        // brilho 3D superior
        fun highlight(rf: RectF, rad: Float) {
            paintDetalhe.shader = LinearGradient(rf.left, rf.top, rf.left, rf.centerY(),
                Color.argb(90, 255, 255, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP)
            paintDetalhe.style = Paint.Style.FILL
            rectTrajeTmp.set(rf.left+2, rf.top+2, rf.right-2, rf.centerY())
            canvas.drawRoundRect(rectTrajeTmp, rad, rad, paintDetalhe)
            paintDetalhe.shader = null
        }

        when (traje) {
            TrajeMascote.PADRAO_NUCLEO -> {
                // Traje base limpo com detalhes 3D (não vazio)
                val corpo = rectTraje.apply { set(-ombro * 0.95f, topT, ombro * 0.95f, botT) }
                drawRRect(corpo, 20f, shade(corPaletaSecundaria, 0.15f), shade(corPaletaSecundaria, -0.35f), corPaletaPrimaria)
                highlight(corpo, 20f)
                stroke(corPaletaPrimaria, 3f)
                canvas.drawLine(0f, topT + 4f, 0f, botT - 8f, paintBorda)
                paintDetalhe.style = Paint.Style.FILL; paintDetalhe.color = corPaletaPrimaria
                canvas.drawCircle(0f, topT + raio * 0.28f, raio * 0.07f, paintDetalhe)
                paintDetalhe.color = Color.WHITE; canvas.drawCircle(0f, topT + raio * 0.28f, raio * 0.035f, paintDetalhe)
            }

            TrajeMascote.TERNO_TRADER -> {
                val base = cor("#0B1220"); val lapela = cor("#1E293B")
                val corpo = rectTraje.apply { set(-ombro, topT, ombro, botT) }
                drawRRect(corpo, 18f, shade(base, 0.18f), shade(base, -0.25f), cor("#334155"))
                highlight(corpo, 18f)
                // lapelas
                val lE = pathTraje1.apply { reset(); moveTo(-ombro*0.05f, topT); lineTo(-ombro*0.55f, topT); lineTo(-ombro*0.18f, topT+raio*0.45f); close() }
                val lD = pathTraje2.apply { reset(); moveTo(ombro*0.05f, topT); lineTo(ombro*0.55f, topT); lineTo(ombro*0.18f, topT+raio*0.45f); close() }
                drawPanel(lE, shade(lapela,0.2f), shade(lapela,-0.2f), cor("#475569"))
                drawPanel(lD, shade(lapela,0.2f), shade(lapela,-0.2f), cor("#475569"))
                // camisa + gravata
                paintDetalhe.style = Paint.Style.FILL; paintDetalhe.color = cor("#F8FAFC")
                val camisa = pathTraje1.apply { reset(); moveTo(-raio*0.18f, topT); lineTo(raio*0.18f, topT); lineTo(0f, topT+raio*0.38f); close() }
                canvas.drawPath(camisa, paintDetalhe)
                val grav = pathTraje1.apply { reset(); moveTo(-4f,topT+4f); lineTo(4f,topT+4f); lineTo(7f,botT-raio*0.18f); lineTo(0f,botT-raio*0.08f); lineTo(-7f,botT-raio*0.18f); close() }
                drawPanel(grav, cor("#FDE047"), cor("#CA8A04"), cor("#FEF08A"))
            }

            TrajeMascote.ARMADURA_MECHA -> {
                val metal = cor("#475569"); val escuro = cor("#1E293B")
                val peit = pathTraje1.apply { reset()
                    moveTo(-ombro*1.12f, topT); lineTo(ombro*1.12f, topT)
                    lineTo(ombro*0.78f, botT); lineTo(0f, botT+raio*0.06f); lineTo(-ombro*0.78f, botT); close()
                }
                drawPanel(peit, shade(metal,0.25f), shade(escuro,-0.1f), corPaletaPrimaria)
                // ombreiras 3D (dentro da zona segura, sem cobrir rosto)
                for (lado in listOf(-1f, 1f)) {
                    val ox = lado * ombro * 0.98f
                    val omb = rectTraje.apply { set(ox - raio*0.26f, topT+raio*0.02f, ox + raio*0.26f, topT+raio*0.24f) }
                    drawRRect(omb, 10f, shade(metal,0.3f), shade(escuro,0f), corPaletaPrimaria)
                    highlight(omb, 10f)
                }
                // reator central
                paintDetalhe.style = Paint.Style.FILL
                paintDetalhe.shader = RadialGradient(0f, (topT+botT)/2f, raio*0.14f, Color.WHITE, corPaletaPrimaria, Shader.TileMode.CLAMP)
                canvas.drawCircle(0f, (topT+botT)/2f, raio*0.13f, paintDetalhe)
                paintDetalhe.shader = null
            }

            TrajeMascote.MANTO_ARCANO -> {
                val tun = pathTraje1.apply { reset()
                    moveTo(-ombro*0.9f, topT); lineTo(ombro*0.9f, topT)
                    lineTo(ombro*1.2f, botT+raio*0.1f); lineTo(-ombro*1.2f, botT+raio*0.1f); close()
                }
                drawPanel(tun, shade(corPaletaSecundaria,0.2f), shade(corPaletaSecundaria,-0.45f), cor("#C084FC"))
                highlight(rectTraje.apply { set(-ombro*0.9f, topT, ombro*0.9f, topT+raio*0.4f) }, 12f)
                // runa central
                stroke(cor("#FDE68A"), 3.2f); canvas.drawLine(0f, topT+6f, 0f, botT, paintBorda)
                stroke(cor("#FDE68A"), 2.2f); canvas.drawCircle(0f, topT+raio*0.36f, raio*0.11f, paintBorda)
                paintDetalhe.style = Paint.Style.FILL; paintDetalhe.color = Color.argb(160, 253, 230, 138)
                canvas.drawCircle(0f, topT+raio*0.36f, raio*0.05f, paintDetalhe)
            }

            TrajeMascote.KIMONO_CYBER -> {
                val corpo = rectTraje.apply { set(-ombro, topT, ombro, botT) }
                drawRRect(corpo, 16f, cor("#1F2937"), cor("#030712"), corPaletaPrimaria)
                highlight(corpo, 16f)
                // faixa diagonal (V)
                stroke(corPaletaPrimaria, 4f)
                canvas.drawLine(-ombro*0.55f, topT+2f, ombro*0.25f, botT-raio*0.18f, paintBorda)
                canvas.drawLine(ombro*0.55f, topT+2f, -ombro*0.25f, botT-raio*0.18f, paintBorda)
                // cinto neon
                paintDetalhe.style = Paint.Style.FILL; paintDetalhe.shader = LinearGradient(-ombro,0f,ombro,0f,
                    intArrayOf(Color.TRANSPARENT, corPaletaPrimaria, Color.TRANSPARENT), floatArrayOf(0f,0.5f,1f), Shader.TileMode.CLAMP)
                canvas.drawRect(-ombro, botT-raio*0.12f, ombro, botT-raio*0.05f, paintDetalhe)
                paintDetalhe.shader = null
            }

            TrajeMascote.TRAJE_ESPACIAL -> {
                val corpo = rectTraje.apply { set(-ombro*1.05f, topT, ombro*1.05f, botT) }
                drawRRect(corpo, 24f, cor("#F8FAFC"), cor("#94A3B8"), cor("#64748B"))
                highlight(corpo, 24f)
                // placa central
                val placa = rectTraje.apply { set(-raio*0.3f, topT+raio*0.1f, raio*0.3f, botT-raio*0.12f) }
                drawRRect(placa, 10f, cor("#334155"), cor("#0F172A"), cor("#38BDF8"))
                // luzes de status
                for ((i,c) in listOf(cor("#FF5252"), cor("#FFD600"), cor("#00E676")).withIndex()) {
                    paintDetalhe.style = Paint.Style.FILL; paintDetalhe.color = c
                    canvas.drawCircle(-raio*0.12f + i*raio*0.12f, topT+raio*0.22f, raio*0.035f, paintDetalhe)
                }
                stroke(cor("#38BDF8"), 2f)
                canvas.drawLine(-raio*0.2f, botT-raio*0.28f, raio*0.2f, botT-raio*0.28f, paintBorda)
            }

            TrajeMascote.JAQUETA_NEON -> {
                val corpo = rectTraje.apply { set(-ombro*1.06f, topT, ombro*1.06f, botT) }
                drawRRect(corpo, 18f, cor("#27272A"), cor("#09090B"), corPaletaPrimaria)
                highlight(corpo, 18f)
                // gola
                stroke(corPaletaPrimaria, 4.5f)
                canvas.drawLine(-ombro*0.82f, topT+1f, ombro*0.82f, topT+1f, paintBorda)
                // faixas verticais neon
                stroke(shade(corPaletaPrimaria, 0.2f), 3f)
                canvas.drawLine(-raio*0.22f, topT+8f, -raio*0.22f, botT-6f, paintBorda)
                canvas.drawLine(raio*0.22f, topT+8f, raio*0.22f, botT-6f, paintBorda)
                // bolso emissivo
                paintDetalhe.style = Paint.Style.FILL; paintDetalhe.color = Color.argb(90, Color.red(corPaletaPrimaria), Color.green(corPaletaPrimaria), Color.blue(corPaletaPrimaria))
                rectTrajeTmp.set(ombro*0.25f, topT+raio*0.35f, ombro*0.75f, topT+raio*0.55f)
                canvas.drawRoundRect(rectTrajeTmp, 6f,6f, paintDetalhe)
            }

            TrajeMascote.ARMADURA_SOBERANA -> {
                val corpo = rectTraje.apply { set(-ombro*1.12f, topT, ombro*1.12f, botT) }
                drawRRect(corpo, 20f, cor("#1F2937"), cor("#020617"), cor("#F59E0B"))
                highlight(corpo, 20f)
                stroke(cor("#FCD34D"), 3.5f)
                canvas.drawRoundRect(corpo, 20f, 20f, paintBorda)
                // brasão diamante
                val midY = (topT+botT)/2f
                val brasao = pathTraje1.apply { reset(); moveTo(0f,midY-16f); lineTo(16f,midY); lineTo(0f,midY+16f); lineTo(-16f,midY); close() }
                drawPanel(brasao, cor("#FDE68A"), cor("#D97706"), cor("#FEF9C3"))
                // linhas de poder
                stroke(Color.argb(140, 252, 211, 77), 1.8f)
                canvas.drawLine(-ombro*0.7f, topT+10f, -raio*0.2f, midY-6f, paintBorda)
                canvas.drawLine(ombro*0.7f, topT+10f, raio*0.2f, midY-6f, paintBorda)
            }
        }

        // Acabamento universal 3D: cinto, rebordo inferior, núcleo
        val cintoY = botT - raio * 0.04f
        paintDetalhe.style = Paint.Style.FILL
        paintDetalhe.shader = LinearGradient(-ombro, cintoY, ombro, cintoY,
            intArrayOf(Color.TRANSPARENT, shade(corPaletaPrimaria, 0.1f), Color.TRANSPARENT), floatArrayOf(0f,0.5f,1f), Shader.TileMode.CLAMP)
        canvas.drawRect(-ombro*0.95f, cintoY-raio*0.025f, ombro*0.95f, cintoY+raio*0.025f, paintDetalhe)
        paintDetalhe.shader = null
        paintDetalhe.color = Color.argb(200, 255, 255, 255)
        canvas.drawCircle(0f, topT + raio * 0.14f, raio * 0.028f, paintDetalhe)

        canvas.restore()
    }
}
