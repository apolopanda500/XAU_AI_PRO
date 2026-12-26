package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.cos
import kotlin.math.sin

enum class FormaNoRpg { CIRCULO, DIAMANTE, HEXAGONO, ESCUDO, ESTRELA_OMEGA }

enum class GestoMascoteHabilidade(val codigo: String, val titulo: String) {
    PADRAO("IDLE_BREATHE", "Respiração Tática"),
    SCAN_NEURAL("SCAN_NEURAL", "Varredura Holográfica"),
    OVERCLOCK_SURGE("OVERCLOCK_SURGE", "Sobrecarga de Reator"),
    ASTRAL_LEVITATION("ASTRAL_LEVITATION", "Levitação & Escudo Astral"),
    ASCENSAO_OMEGA("ASCENSAO_OMEGA", "Aura Suprema Ômega")
}

data class HabilidadeRpgNode(
    val id: String,
    val nome: String,
    val ramo: String, // "NEURAL", "REATOR", "ASTRAL", "OMEGA"
    val nivelRequerido: Int,
    val bonusTexto: String,
    val forma: FormaNoRpg,
    val gestoAtivado: GestoMascoteHabilidade,
    val posXNorm: Float,
    val posYNorm: Float,
    val paiId: String?,
    val corHex: String
)

/**
 * Árvore de Habilidades RPG completa (3 constelações + núcleo ômega) com
 * formas geométricas próprias por nó e gestos sincronizados no mascote.
 */
object RpgSkillTreeAndGestureSyncEngine {

    private val paintGesto = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
    }
    private val pathGesto = Path()
    private val rectGesto = RectF()

    private const val PREFS = "copilot_rpg_skill_tree_v2"
    private const val KEY_NO_ATIVO = "habilidade_equipada_id"
    private const val KEY_GESTO_ATIVO = "gesto_mascote_ativo"

    val ARVORE_RPG_COMPLETA = listOf(
        // NÓ RAIZ CENTRAL
        HabilidadeRpgNode("N_ROOT", "Núcleo Neural", "OMEGA", 1, "+15% Poder Base Global", FormaNoRpg.CIRCULO, GestoMascoteHabilidade.PADRAO, 0.50f, 0.52f, null, "#00E5FF"),

        // RAMO 1: NEURAL & IA (Esquerda)
        HabilidadeRpgNode("N_SYN", "Sinapse Turbo", "NEURAL", 3, "+3.50 TH/s em Comandos IA", FormaNoRpg.DIAMANTE, GestoMascoteHabilidade.SCAN_NEURAL, 0.28f, 0.42f, "N_ROOT", "#38BDF8"),
        HabilidadeRpgNode("N_HOL", "Matriz Holos", "NEURAL", 6, "+30% XP em Código & Canvas", FormaNoRpg.HEXAGONO, GestoMascoteHabilidade.SCAN_NEURAL, 0.16f, 0.28f, "N_SYN", "#00E5FF"),
        HabilidadeRpgNode("N_VIS", "Visão Espectral", "NEURAL", 9, "+50% Poder em Análise Mercado", FormaNoRpg.HEXAGONO, GestoMascoteHabilidade.SCAN_NEURAL, 0.28f, 0.16f, "N_HOL", "#22D3EE"),
        HabilidadeRpgNode("N_MIND", "Mente Colmeia", "NEURAL", 13, "Multiplicador IA +1.20x", FormaNoRpg.ESTRELA_OMEGA, GestoMascoteHabilidade.SCAN_NEURAL, 0.42f, 0.14f, "N_VIS", "#0284C7"),

        // RAMO 2: REATOR & PODER (Direita)
        HabilidadeRpgNode("R_CRO", "Pulso Cronos", "REATOR", 2, "+25% Eficiência de Energia", FormaNoRpg.DIAMANTE, GestoMascoteHabilidade.OVERCLOCK_SURGE, 0.72f, 0.42f, "N_ROOT", "#00E676"),
        HabilidadeRpgNode("R_OVC", "Overclock PS5", "REATOR", 4, "+25.00 TH/s Permanente", FormaNoRpg.HEXAGONO, GestoMascoteHabilidade.OVERCLOCK_SURGE, 0.84f, 0.28f, "R_CRO", "#10B981"),
        HabilidadeRpgNode("R_VOR", "Vórtice Estelar", "REATOR", 7, "+120.00 TH/s nos Reatores", FormaNoRpg.HEXAGONO, GestoMascoteHabilidade.OVERCLOCK_SURGE, 0.72f, 0.16f, "R_OVC", "#34D399"),
        HabilidadeRpgNode("R_FUS", "Fusão Fotônica", "REATOR", 10, "Multiplicador Rigs +1.80x", FormaNoRpg.ESTRELA_OMEGA, GestoMascoteHabilidade.OVERCLOCK_SURGE, 0.58f, 0.14f, "R_VOR", "#FACC15"),

        // RAMO 3: ESCUDO & ASTRAL
        HabilidadeRpgNode("A_SHD", "Escudo Quântico", "ASTRAL", 2, "-35% Consumo de Bateria Diária", FormaNoRpg.ESCUDO, GestoMascoteHabilidade.ASTRAL_LEVITATION, 0.34f, 0.70f, "N_ROOT", "#A855F7"),
        HabilidadeRpgNode("A_TMP", "Dobra Temporal", "ASTRAL", 5, "+40% Ganho de CP por Uso", FormaNoRpg.ESCUDO, GestoMascoteHabilidade.ASTRAL_LEVITATION, 0.66f, 0.70f, "N_ROOT", "#C084FC"),
        HabilidadeRpgNode("A_DOM", "Domínio Astral", "ASTRAL", 8, "Eficiência Travada em 100%", FormaNoRpg.HEXAGONO, GestoMascoteHabilidade.ASTRAL_LEVITATION, 0.22f, 0.84f, "A_SHD", "#EC4899"),
        HabilidadeRpgNode("A_HOR", "Horizonte 5D", "ASTRAL", 11, "+500.00 TH/s Permanente", FormaNoRpg.HEXAGONO, GestoMascoteHabilidade.ASTRAL_LEVITATION, 0.78f, 0.84f, "A_TMP", "#F43F5E"),
        HabilidadeRpgNode("O_SUP", "Ascensão Ômega", "OMEGA", 15, "Poder Supremo +2.50 PH/s & Aura Total", FormaNoRpg.ESTRELA_OMEGA, GestoMascoteHabilidade.ASCENSAO_OMEGA, 0.50f, 0.86f, "A_DOM", "#FACC15")
    )

    fun obterHabilidadeAtiva(context: Context): HabilidadeRpgNode {
        val id = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_NO_ATIVO, "N_ROOT") ?: "N_ROOT"
        return ARVORE_RPG_COMPLETA.firstOrNull { it.id == id } ?: ARVORE_RPG_COMPLETA.first()
    }

    fun ativarHabilidadeEGesto(context: Context, no: HabilidadeRpgNode) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_NO_ATIVO, no.id)
            .putString(KEY_GESTO_ATIVO, no.gestoAtivado.codigo)
            .apply()
    }

    fun obterGestoAtualMascote(context: Context): GestoMascoteHabilidade {
        val cod = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_GESTO_ATIVO, GestoMascoteHabilidade.PADRAO.codigo)
        return GestoMascoteHabilidade.values().firstOrNull { it.codigo == cod } ?: GestoMascoteHabilidade.PADRAO
    }

    /**
     * Renderiza o efeito exclusivo do gesto da habilidade ativa diretamente sobre o Mascote
     * (no Espelho 3D da Arena e no Mascote Flutuante).
     */
    fun renderizarEfeitoGestoNoMascote(
        context: Context,
        canvas: Canvas,
        cx: Float,
        cy: Float,
        raioCorpo: Float,
        faseDeg: Float
    ) {
        val gesto = obterGestoAtualMascote(context)
        if (gesto == GestoMascoteHabilidade.PADRAO) return
        val paint = paintGesto
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2.5f
        paint.pathEffect = null
        paint.shader = null
        val rad = Math.toRadians(faseDeg.toDouble())

        when (gesto) {
            GestoMascoteHabilidade.SCAN_NEURAL -> {
                paint.color = Color.argb(180, 0, 229, 255)
                val yVisor = cy - raioCorpo * 0.32f + sin(rad * 2.0).toFloat() * 4f
                canvas.drawOval(
                    RectF(cx - raioCorpo * 0.78f, yVisor - 10f, cx + raioCorpo * 0.78f, yVisor + 10f),
                    paint
                )
                paint.color = Color.argb(120, 56, 189, 248)
                canvas.drawCircle(cx, cy - raioCorpo * 0.32f, raioCorpo * 0.92f, paint)
            }
            GestoMascoteHabilidade.OVERCLOCK_SURGE -> {
                paint.color = Color.argb(190, 0, 230, 118)
                for (i in 0 until 6) {
                    val xOff = ((i - 2.5f) * raioCorpo * 0.38f)
                    val yProg = ((faseDeg * 1.8f + i * 45f) % 140f)
                    val yBase = cy + raioCorpo * 0.7f - yProg
                    canvas.drawLine(cx + xOff, yBase, cx + xOff, yBase - 22f, paint)
                }
                paint.color = Color.argb(110, 250, 204, 21)
                canvas.drawCircle(cx, cy, raioCorpo * 1.08f, paint)
            }
            GestoMascoteHabilidade.ASTRAL_LEVITATION -> {
                paint.color = Color.argb(175, 168, 85, 247)
                canvas.drawPath(criarPathPoligono(cx, cy, raioCorpo * 1.18f, 6, faseDeg * 0.6f), paint)
                paint.color = Color.argb(110, 192, 132, 252)
                canvas.drawPath(criarPathPoligono(cx, cy, raioCorpo * 1.30f, 6, -faseDeg * 0.4f), paint)
            }
            GestoMascoteHabilidade.ASCENSAO_OMEGA -> {
                paint.color = Color.argb(210, 250, 204, 21)
                canvas.drawPath(criarPathPoligono(cx, cy, raioCorpo * 1.24f, 8, faseDeg * 0.8f), paint)
                canvas.drawCircle(cx, cy - raioCorpo * 0.85f, raioCorpo * 0.36f, paint)
                paint.color = Color.argb(150, 0, 229, 255)
                canvas.drawPath(criarPathPoligono(cx, cy, raioCorpo * 1.34f, 8, -faseDeg * 0.5f), paint)
            }
            GestoMascoteHabilidade.PADRAO -> {}
        }
    }

    fun criarPathPoligono(cx: Float, cy: Float, raio: Float, lados: Int, rotDeg: Float): Path {
        pathGesto.reset()
        val rotRad = Math.toRadians(rotDeg.toDouble())
        for (i in 0 until lados) {
            val ang = rotRad + i * (2.0 * Math.PI / lados)
            val x = cx + (raio * cos(ang)).toFloat()
            val y = cy + (raio * sin(ang)).toFloat()
            if (i == 0) pathGesto.moveTo(x, y) else pathGesto.lineTo(x, y)
        }
        pathGesto.close()
        return pathGesto
    }
}
