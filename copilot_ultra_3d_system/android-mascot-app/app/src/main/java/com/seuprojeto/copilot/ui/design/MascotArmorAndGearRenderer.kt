package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.graphics.*
import kotlin.math.sin

enum class ConjuntoRoupaMascote(val id: String, val nome: String, val corPrincipal: String, val corEnergia: String) {
    PADRAO_TACTICAL("TACTICAL", "Traje Tático Base", "#1E293B", "#00E5FF"),
    ARMADURA_CYBER("CYBER_ARMOR", "Armadura Cyber Titan", "#0F172A", "#38BDF8"),
    MANTO_ARCANO("ARCANO_CLOAK", "Manto Quântico", "#1E1B4B", "#D500F9"),
    EXOSKELETON_GOLD("EXO_GOLD", "Exoesqueleto Solar", "#27201C", "#FFD600"),
    STEALTH_NINJA("STEALTH", "Traje Sombra Neon", "#090D16", "#00E676"),
    MECHA_COMMANDER("MECHA_CMD", "Comandante Mecha", "#1F2937", "#FF5252"),
    VOID_HUNTER("VOID_HUNTER", "Caçador do Vazio", "#120826", "#B388FF"),
    ARCTIC_SENTINEL("ARCTIC_SENTINEL", "Sentinela Ártica", "#0B2239", "#80DEEA"),
    CRIMSON_RONIN("CRIMSON_RONIN", "Ronin Carmesim", "#2A0A0A", "#FF5252")
}

enum class AcessorioCabecaMascote(val id: String, val nome: String) {
    NENHUM("NONE", "Sem Acessório"),
    VISOR_HOLO("VISOR", "Visor Holográfico"),
    COROA_ENERGIA("COROA", "Coroa de Energia"),
    ANTENAS_MECHA("ANTENAS", "Antenas Táticas"),
    HALO_ORBITAL("HALO", "Halo Orbital"),
    HORNS_NOVA("HORNS", "Chifres Nova"),
    REI_ARCANO("REI_ARCANO", "Diadema Arcano")
}

enum class CostasAsasMascote(val id: String, val nome: String) {
    NENHUM("NONE", "Costas Limpas"),
    ASAS_CYBER("ASAS", "Asas de Energia 3D"),
    PROPULSOR_JET("JETPACK", "Propulsor Orbital"),
    CAPA_REAL("CAPA", "Capa Dinâmica"),
    ASAS_FENIX("FENIX", "Asas Fênix"),
    DRONE_ORBITAL("DRONE", "Drone Orbital"),
    MANTO_ESTELAR("MANTO_ESTELAR", "Manto Estelar")
}

object MascotArmorAndGearRenderer {

    /**
     * Regra de slot exclusivo (1 item por slot): normaliza IDs inválidos e garante
     * que cada slot tenha no máximo 1 equipamento válido.
     * Slots: CABECA, MAO_ESQ, COSTAS, MAO_DIR.
     */
    fun normalizarSlotsEquipados(context: Context) {
        val sp = context.getSharedPreferences("copilot_prefs", Context.MODE_PRIVATE)
        val e = sp.edit()
        var changed = false
        fun norm(key: String, def: String, valid: Set<String>) {
            val v = sp.getString(key, def) ?: def
            if (v !in valid) { e.putString(key, "NONE"); changed = true }
        }
        norm("gear_cabeca_id", "VISOR", setOf("VISOR", "COROA", "ANTENAS", "HALO", "HORNS", "REI_ARCANO", "NONE"))
        norm("gear_mao_esq_id", "ESCUDO_HOLO", setOf("ESCUDO_HOLO", "ORBE_DADOS", "PULSE_GAUNTLET", "NANO_DRONE", "ORBE", "TABLET", "NONE"))
        norm("gear_costas_id", "ASAS", setOf("ASAS", "JETPACK", "CAPA", "CAPE", "FENIX", "DRONE", "MANTO_ESTELAR", "NONE"))
        norm("gear_mao_dir_id", "ESPADA_PLASMA", setOf("ESPADA_PLASMA", "CETRO_IA", "NONE"))
        if (changed) e.apply()
    }

    private val paintArmadura = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val paintNeonReuse = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val paintPreenchReuse = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val pathEscudoReuse = Path()
    private val rectReuse = RectF()
    private val paintBordaMetal = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.4f
    }
    private val paintBrilhoEnergia = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }

    fun desenharCamadaTraseira(
        context: Context,
        canvas: Canvas,
        cx: Float,
        cy: Float,
        raioCorpo: Float,
        tempoSeg: Float
    ) {
        val sp = context.getSharedPreferences("copilot_prefs", Context.MODE_PRIVATE)
        val costasId = sp.getString("gear_costas_id", "ASAS") ?: "ASAS"
        val roupa = obterRoupaAtiva(context)
        val corEnergia = Color.parseColor(roupa.corEnergia)
        val pulsar = 1f + sin(tempoSeg * 3.5f) * 0.06f

        when (costasId) {
            "ASAS" -> {
                paintBordaMetal.style = Paint.Style.STROKE; paintBordaMetal.strokeWidth = 2.2f; paintBordaMetal.color = corEnergia
                for (lado in listOf(-1f, 1f)) {
                    val asa = Path().apply {
                        moveTo(cx + lado * raioCorpo * 0.38f, cy - raioCorpo * 0.08f)
                        lineTo(cx + lado * raioCorpo * 1.55f * pulsar, cy - raioCorpo * 0.68f)
                        lineTo(cx + lado * raioCorpo * 1.35f, cy + raioCorpo * 0.12f)
                        lineTo(cx + lado * raioCorpo * 0.50f, cy + raioCorpo * 0.18f)
                        close()
                    }
                    paintArmadura.style = Paint.Style.FILL
                    paintArmadura.shader = LinearGradient(cx, cy-raioCorpo, cx+lado*raioCorpo*1.5f, cy+raioCorpo*0.2f,
                        Color.argb(80, Color.red(corEnergia), Color.green(corEnergia), Color.blue(corEnergia)),
                        Color.argb(25, Color.red(corEnergia), Color.green(corEnergia), Color.blue(corEnergia)), Shader.TileMode.CLAMP)
                    canvas.drawPath(asa, paintArmadura); paintArmadura.shader = null
                    canvas.drawPath(asa, paintBordaMetal)
                }
            }
            "JETPACK" -> {
                for (lado in listOf(-1f, 1f)) {
                    val tx = cx + lado * raioCorpo * 0.88f
                    val rectTurbina = RectF(tx - 10f, cy - raioCorpo * 0.22f, tx + 10f, cy + raioCorpo * 0.32f)
                    paintArmadura.style = Paint.Style.FILL
                    paintArmadura.shader = LinearGradient(tx, rectTurbina.top, tx, rectTurbina.bottom, Color.parseColor("#334155"), Color.parseColor("#0F172A"), Shader.TileMode.CLAMP)
                    canvas.drawRoundRect(rectTurbina, 6f, 6f, paintArmadura); paintArmadura.shader = null
                    paintBordaMetal.style = Paint.Style.STROKE; paintBordaMetal.strokeWidth = 1.8f; paintBordaMetal.color = corEnergia
                    canvas.drawRoundRect(rectTurbina, 6f, 6f, paintBordaMetal)
                    paintBrilhoEnergia.color = Color.argb(200, Color.red(corEnergia), Color.green(corEnergia), Color.blue(corEnergia))
                    val chamaLen = (14f + sin(tempoSeg * 14f) * 5f)
                    paintBrilhoEnergia.strokeWidth = 4f
                    canvas.drawLine(tx, rectTurbina.bottom, tx, rectTurbina.bottom + chamaLen, paintBrilhoEnergia)
                }
            }
            "CAPA" -> {
                val onda = sin(tempoSeg * 3f) * 7f
                val capa = Path().apply {
                    moveTo(cx - raioCorpo * 0.62f, cy - raioCorpo * 0.06f)
                    lineTo(cx + raioCorpo * 0.62f, cy - raioCorpo * 0.06f)
                    lineTo(cx + raioCorpo * 0.95f + onda, cy + raioCorpo * 1.05f)
                    lineTo(cx - raioCorpo * 0.95f + onda, cy + raioCorpo * 1.05f)
                    close()
                }
                paintArmadura.style = Paint.Style.FILL
                paintArmadura.shader = LinearGradient(cx, cy, cx+onda, cy+raioCorpo*1.1f, Color.parseColor(roupa.corPrincipal), Color.argb(180, 20, 20, 30), Shader.TileMode.CLAMP)
                canvas.drawPath(capa, paintArmadura); paintArmadura.shader = null
                paintBordaMetal.style = Paint.Style.STROKE; paintBordaMetal.strokeWidth = 1.8f; paintBordaMetal.color = corEnergia
                canvas.drawPath(capa, paintBordaMetal)
            }
            "FENIX" -> {
                // Asas de fogo/energia em camadas - distinta das asas cyber
                for (lado in listOf(-1f, 1f)) {
                    for (cam in 0..2) {
                        val spread = 1f - cam * 0.18f
                        val asa = Path().apply {
                            moveTo(cx + lado * raioCorpo * 0.34f, cy + raioCorpo * (0.05f + cam*0.08f))
                            quadTo(cx + lado * raioCorpo * 1.45f * spread * pulsar, cy - raioCorpo * (0.35f - cam*0.12f),
                                   cx + lado * raioCorpo * 1.15f * spread, cy + raioCorpo * (0.55f - cam*0.05f))
                            quadTo(cx + lado * raioCorpo * 0.70f * spread, cy + raioCorpo * (0.35f + cam*0.04f),
                                   cx + lado * raioCorpo * 0.34f, cy + raioCorpo * (0.18f + cam*0.06f))
                            close()
                        }
                        val a = (110 - cam * 28).coerceAtLeast(40)
                        paintArmadura.style = Paint.Style.FILL
                        paintArmadura.color = Color.argb(a, Color.red(corEnergia), (Color.green(corEnergia)*0.6f).toInt(), Color.blue(corEnergia).coerceAtMost(120))
                        canvas.drawPath(asa, paintArmadura)
                    }
                    paintBordaMetal.style = Paint.Style.STROKE; paintBordaMetal.strokeWidth = 1.5f; paintBordaMetal.color = Color.argb(170, 255, 200, 120)
                    val contorno = Path().apply {
                        moveTo(cx + lado * raioCorpo * 0.34f, cy + raioCorpo * 0.05f)
                        quadTo(cx + lado * raioCorpo * 1.45f * pulsar, cy - raioCorpo * 0.35f, cx + lado * raioCorpo * 1.15f, cy + raioCorpo * 0.55f)
                    }
                    canvas.drawPath(contorno, paintBordaMetal)
                }
            }
            "DRONE" -> {
                // Drone orbital flutuando atrás da cabeça/ombros
                val bob = sin(tempoSeg * 2.8f) * raioCorpo * 0.06f
                val dx = cx + raioCorpo * 0.95f
                val dy = cy - raioCorpo * 0.55f + bob
                paintArmadura.style = Paint.Style.FILL
                paintArmadura.shader = LinearGradient(dx, dy-10f, dx, dy+10f, Color.parseColor("#475569"), Color.parseColor("#0F172A"), Shader.TileMode.CLAMP)
                canvas.drawRoundRect(RectF(dx - 14f, dy - 8f, dx + 14f, dy + 8f), 5f, 5f, paintArmadura)
                paintArmadura.shader = null
                paintBordaMetal.style = Paint.Style.STROKE; paintBordaMetal.strokeWidth = 1.6f; paintBordaMetal.color = corEnergia
                canvas.drawRoundRect(RectF(dx - 14f, dy - 8f, dx + 14f, dy + 8f), 5f, 5f, paintBordaMetal)
                paintArmadura.style = Paint.Style.FILL; paintArmadura.color = Color.argb(220, Color.red(corEnergia), Color.green(corEnergia), Color.blue(corEnergia))
                canvas.drawCircle(dx, dy, 3.5f, paintArmadura)
                // haste até as costas
                paintBordaMetal.strokeWidth = 2f; paintBordaMetal.color = Color.argb(140, Color.red(corEnergia), Color.green(corEnergia), Color.blue(corEnergia))
                canvas.drawLine(dx - 10f, dy + 6f, cx + raioCorpo * 0.45f, cy - raioCorpo * 0.15f, paintBordaMetal)
            }
            "MANTO_ESTELAR" -> {
                val onda = sin(tempoSeg * 2.2f) * 6f
                val capa = Path().apply {
                    moveTo(cx - raioCorpo * 0.55f, cy - raioCorpo * 0.04f)
                    lineTo(cx + raioCorpo * 0.55f, cy - raioCorpo * 0.04f)
                    lineTo(cx + raioCorpo * 0.78f + onda, cy + raioCorpo * 0.95f)
                    quadTo(cx + onda, cy + raioCorpo * 1.08f, cx - raioCorpo * 0.78f + onda, cy + raioCorpo * 0.95f)
                    close()
                }
                paintArmadura.style = Paint.Style.FILL
                paintArmadura.shader = LinearGradient(cx, cy, cx, cy+raioCorpo, Color.argb(160, 30, 20, 70), Color.argb(100, 10, 10, 30), Shader.TileMode.CLAMP)
                canvas.drawPath(capa, paintArmadura); paintArmadura.shader = null
                paintBordaMetal.style = Paint.Style.STROKE; paintBordaMetal.strokeWidth = 1.4f; paintBordaMetal.color = Color.argb(160, Color.red(corEnergia), Color.green(corEnergia), Color.blue(corEnergia))
                canvas.drawPath(capa, paintBordaMetal)
                // estrelas pontuais
                paintArmadura.style = Paint.Style.FILL; paintArmadura.color = Color.argb(180, 255, 255, 255)
                for (i in 0..4) {
                    val sx = cx + sin(tempoSeg*0.7f + i)*raioCorpo*0.35f
                    val sy = cy + raioCorpo*(0.25f + i*0.14f)
                    canvas.drawCircle(sx + onda*0.3f, sy, 1.8f, paintArmadura)
                }
            }
        }
    }

    fun desenharCamadaFrontalEquipamentos(
        context: Context,
        canvas: Canvas,
        cx: Float,
        cyCorpo: Float,
        cyCabeca: Float,
        raioCorpo: Float,
        fatorEscala: Float = 1f
    ) {
        val r = raioCorpo * fatorEscala.coerceIn(0.72f, 1.08f)
        val sp = context.getSharedPreferences("copilot_prefs", Context.MODE_PRIVATE)
        val cabecaId = sp.getString("gear_cabeca_id", "VISOR") ?: "VISOR"
        // Arsenal desacoplado de Trajes: vestimenta base é controlada pela aba Trajes.
        val roupaId = "NONE"
        val temArmadura = false
        val roupa = obterRoupaAtiva(context)
        val corMetal = Color.parseColor(roupa.corPrincipal)
        val corEnergia = Color.parseColor(roupa.corEnergia)

        fun shade(c: Int, f: Float): Int {
            val t = kotlin.math.abs(f).coerceIn(0f, 1f)
            val to = if (f >= 0) Color.WHITE else Color.BLACK
            return Color.argb(Color.alpha(c),
                (Color.red(c) + (Color.red(to) - Color.red(c)) * t).toInt(),
                (Color.green(c) + (Color.green(to) - Color.green(c)) * t).toInt(),
                (Color.blue(c) + (Color.blue(to) - Color.blue(c)) * t).toInt())
        }
        fun withA(c: Int, a: Int): Int = Color.argb(a.coerceIn(0, 255), Color.red(c), Color.green(c), Color.blue(c))

        paintBordaMetal.color = corEnergia
        paintBordaMetal.style = Paint.Style.STROKE
        paintBordaMetal.strokeWidth = 2.4f

        if (temArmadura) {
            // Armadura como ACENTO 3D: não tampa o corpo do mascote, só adiciona placas/linhas.
            val topP = cyCorpo - r * 0.14f
            val botP = cyCorpo + r * 0.42f
            val midP = cyCorpo + r * 0.14f
            val paintLinha = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }

            // Ombreiras laterais (pequenas, fora da área do rosto/corpo central)
            for (lado in listOf(-1f, 1f)) {
                val ox = cx + lado * r * 0.74f
                val oy = cyCorpo - r * 0.06f
                val omb = RectF(ox - r * 0.20f, oy - r * 0.08f, ox + r * 0.20f, oy + r * 0.16f)
                paintArmadura.style = Paint.Style.FILL
                paintArmadura.shader = LinearGradient(ox, omb.top, ox, omb.bottom, withA(shade(corMetal, 0.35f), 150), withA(shade(corMetal, -0.20f), 170), Shader.TileMode.CLAMP)
                canvas.drawRoundRect(omb, 8f, 8f, paintArmadura)
                paintArmadura.shader = null
                paintLinha.strokeWidth = 2f
                paintLinha.color = withA(corEnergia, 200)
                canvas.drawRoundRect(omb, 8f, 8f, paintLinha)
                // brilho 3D
                paintLinha.strokeWidth = 1.5f
                paintLinha.color = withA(Color.WHITE, 90)
                canvas.drawLine(omb.left + 3f, omb.top + 3f, omb.right - 4f, omb.top + 3f, paintLinha)
            }

            when (roupaId) {
                "CYBER_ARMOR" -> {
                    // Placa peitoral em V translúcida + núcleo
                    val peitoral = Path().apply {
                        moveTo(cx - r * 0.38f, topP); lineTo(cx + r * 0.38f, topP)
                        lineTo(cx + r * 0.28f, midP); lineTo(cx, botP); lineTo(cx - r * 0.28f, midP); close()
                    }
                    paintArmadura.style = Paint.Style.FILL
                    paintArmadura.shader = LinearGradient(cx, topP, cx, botP, withA(shade(corMetal, 0.30f), 85), withA(shade(corMetal, -0.25f), 110), Shader.TileMode.CLAMP)
                    canvas.drawPath(peitoral, paintArmadura); paintArmadura.shader = null
                    paintLinha.strokeWidth = 2.2f; paintLinha.color = withA(corEnergia, 210); canvas.drawPath(peitoral, paintLinha)
                    paintArmadura.color = withA(corEnergia, 190); canvas.drawCircle(cx, cyCorpo + r * 0.10f, r * 0.09f, paintArmadura)
                }
                "ARCANO_CLOAK" -> {
                    // Gema central + linhas arcanas (sem placa sólida)
                    paintArmadura.style = Paint.Style.FILL
                    paintArmadura.color = withA(corEnergia, 170)
                    canvas.drawCircle(cx, cyCorpo + r * 0.08f, r * 0.10f, paintArmadura)
                    paintLinha.strokeWidth = 2f; paintLinha.color = withA(corEnergia, 160)
                    canvas.drawLine(cx - r*0.32f, topP + r*0.06f, cx, midP, paintLinha)
                    canvas.drawLine(cx + r*0.32f, topP + r*0.06f, cx, midP, paintLinha)
                    canvas.drawLine(cx, midP, cx, botP, paintLinha)
                }
                "EXO_GOLD" -> {
                    // Moldura solar com recorte central (corpo visível)
                    val frame = Path().apply {
                        moveTo(cx - r * 0.42f, topP); lineTo(cx + r * 0.42f, topP)
                        lineTo(cx + r * 0.34f, botP - r*0.05f); lineTo(cx, botP + r*0.04f)
                        lineTo(cx - r * 0.34f, botP - r*0.05f); close()
                    }
                    paintLinha.strokeWidth = 3.2f; paintLinha.color = withA(shade(corEnergia, 0.15f), 220); canvas.drawPath(frame, paintLinha)
                    paintLinha.strokeWidth = 1.4f; paintLinha.color = withA(Color.WHITE, 110); canvas.drawPath(frame, paintLinha)
                    paintArmadura.style = Paint.Style.FILL; paintArmadura.color = withA(corEnergia, 170)
                    canvas.drawCircle(cx, topP + r*0.10f, r*0.055f, paintArmadura)
                }
                "STEALTH" -> {
                    // Faixas diagonais stealth (mínimo, sem cobrir)
                    paintLinha.strokeWidth = 3f; paintLinha.color = withA(corEnergia, 150)
                    canvas.drawLine(cx - r*0.36f, topP + r*0.10f, cx - r*0.08f, botP - r*0.08f, paintLinha)
                    canvas.drawLine(cx + r*0.36f, topP + r*0.10f, cx + r*0.08f, botP - r*0.08f, paintLinha)
                    paintLinha.strokeWidth = 1.5f; paintLinha.color = withA(Color.WHITE, 70)
                    canvas.drawLine(cx - r*0.34f, topP + r*0.12f, cx - r*0.10f, botP - r*0.10f, paintLinha)
                }
                "MECHA_CMD" -> {
                    // Placas segmentadas laterais + núcleo (corpo visível no centro)
                    for (lado in listOf(-1f, 1f)) {
                        val px = cx + lado * r * 0.28f
                        val seg = RectF(px - r*0.12f, topP + r*0.02f, px + r*0.12f, botP - r*0.06f)
                        paintArmadura.style = Paint.Style.FILL
                        paintArmadura.shader = LinearGradient(px, seg.top, px, seg.bottom, withA(shade(corMetal,0.25f),95), withA(shade(corMetal,-0.20f),120), Shader.TileMode.CLAMP)
                        canvas.drawRoundRect(seg, 6f, 6f, paintArmadura); paintArmadura.shader = null
                        paintLinha.strokeWidth = 1.8f; paintLinha.color = withA(corEnergia, 180); canvas.drawRoundRect(seg, 6f, 6f, paintLinha)
                    }
                    paintArmadura.style = Paint.Style.FILL; paintArmadura.color = withA(corEnergia, 180)
                    canvas.drawCircle(cx, cyCorpo + r*0.10f, r*0.07f, paintArmadura)
                }
                "VOID_HUNTER" -> {
                    // Contorno roxo vazado + runas pontuais
                    val frame = Path().apply {
                        moveTo(cx, topP); lineTo(cx + r*0.40f, topP + r*0.18f)
                        lineTo(cx + r*0.30f, botP); lineTo(cx, botP + r*0.06f)
                        lineTo(cx - r*0.30f, botP); lineTo(cx - r*0.40f, topP + r*0.18f); close()
                    }
                    paintLinha.strokeWidth = 2.8f; paintLinha.color = withA(corEnergia, 210); canvas.drawPath(frame, paintLinha)
                    paintArmadura.style = Paint.Style.FILL; paintArmadura.color = withA(corEnergia, 150)
                    canvas.drawCircle(cx, cyCorpo + r*0.06f, r*0.05f, paintArmadura)
                }
                "ARCTIC_SENTINEL" -> {
                    // Placa cristalina translúcida com borda clara
                    val placa = Path().apply {
                        moveTo(cx - r*0.34f, topP + r*0.02f); lineTo(cx + r*0.34f, topP + r*0.02f)
                        lineTo(cx + r*0.24f, botP - r*0.02f); lineTo(cx, botP + r*0.05f)
                        lineTo(cx - r*0.24f, botP - r*0.02f); close()
                    }
                    paintArmadura.style = Paint.Style.FILL
                    paintArmadura.shader = LinearGradient(cx, topP, cx, botP, withA(Color.WHITE, 70), withA(corEnergia, 55), Shader.TileMode.CLAMP)
                    canvas.drawPath(placa, paintArmadura); paintArmadura.shader = null
                    paintLinha.strokeWidth = 2f; paintLinha.color = withA(Color.WHITE, 180); canvas.drawPath(placa, paintLinha)
                }
                "CRIMSON_RONIN" -> {
                    // Faixa peitoral horizontal + nó central (estilo ronin)
                    val faixa = RectF(cx - r*0.42f, cyCorpo - r*0.02f, cx + r*0.42f, cyCorpo + r*0.16f)
                    paintArmadura.style = Paint.Style.FILL
                    paintArmadura.shader = LinearGradient(cx, faixa.top, cx, faixa.bottom, withA(shade(corMetal,0.2f),90), withA(shade(corMetal,-0.3f),120), Shader.TileMode.CLAMP)
                    canvas.drawRoundRect(faixa, 8f, 8f, paintArmadura); paintArmadura.shader = null
                    paintLinha.strokeWidth = 2f; paintLinha.color = withA(corEnergia, 190); canvas.drawRoundRect(faixa, 8f, 8f, paintLinha)
                    paintArmadura.style = Paint.Style.FILL; paintArmadura.color = withA(corEnergia, 180)
                    canvas.drawCircle(cx, cyCorpo + r*0.07f, r*0.045f, paintArmadura)
                }
                else -> {
                    // Fallback genérico: moldura leve, corpo visível
                    val frame = Path().apply {
                        moveTo(cx - r*0.36f, topP); lineTo(cx + r*0.36f, topP)
                        lineTo(cx + r*0.26f, botP); lineTo(cx, botP + r*0.05f)
                        lineTo(cx - r*0.26f, botP); close()
                    }
                    paintArmadura.style = Paint.Style.FILL
                    paintArmadura.shader = LinearGradient(cx, topP, cx, botP, withA(shade(corMetal,0.20f),75), withA(shade(corMetal,-0.20f),100), Shader.TileMode.CLAMP)
                    canvas.drawPath(frame, paintArmadura); paintArmadura.shader = null
                    paintLinha.strokeWidth = 2f; paintLinha.color = withA(corEnergia, 190); canvas.drawPath(frame, paintLinha)
                }
            }
        }

        // Acessórios de cabeça: clip de segurança para nunca cobrir olhos/boca.
        // Slot CABECA (exclusivo): 1 item por vez, ancorado no topo da cabeça (nunca cobre olhos/boca).
        val cabecaIdSeguro = when (cabecaId) {
            "VISOR", "COROA", "ANTENAS", "HALO", "HORNS", "REI_ARCANO", "NONE" -> cabecaId
            else -> "NONE"
        }
        val topoCabeca = cyCabeca - r * 0.55f
        canvas.save()
        // Clip rígido acima da linha dos olhos para impedir sobreposição no rosto.
        canvas.clipRect(cx - r * 0.75f, cyCabeca - r * 1.25f, cx + r * 0.75f, topoCabeca)
        when (cabecaIdSeguro) {
            "VISOR" -> {
                val visorRect = RectF(cx - r * 0.48f, cyCabeca - r * 0.44f, cx + r * 0.48f, cyCabeca - r * 0.30f)
                paintArmadura.style = Paint.Style.FILL
                paintArmadura.color = withA(corEnergia, 70)
                canvas.drawRoundRect(visorRect, 8f, 8f, paintArmadura)
                paintBordaMetal.strokeWidth = 2f; paintBordaMetal.color = withA(corEnergia, 210)
                canvas.drawRoundRect(visorRect, 8f, 8f, paintBordaMetal)
            }
            "COROA" -> {
                paintArmadura.style = Paint.Style.FILL; paintArmadura.shader = LinearGradient(cx, cyCabeca-r*0.90f, cx, cyCabeca-r*0.55f, withA(shade(corEnergia,0.3f),230), withA(corEnergia,200), Shader.TileMode.CLAMP)
                val coroa = Path().apply {
                    moveTo(cx - r * 0.36f, cyCabeca - r * 0.60f)
                    lineTo(cx - r * 0.20f, cyCabeca - r * 0.86f)
                    lineTo(cx, cyCabeca - r * 0.68f)
                    lineTo(cx + r * 0.20f, cyCabeca - r * 0.86f)
                    lineTo(cx + r * 0.36f, cyCabeca - r * 0.60f)
                    close()
                }
                canvas.drawPath(coroa, paintArmadura); paintArmadura.shader = null
                paintBordaMetal.strokeWidth = 1.8f; paintBordaMetal.color = withA(Color.WHITE, 140); canvas.drawPath(coroa, paintBordaMetal)
            }
            "ANTENAS" -> {
                paintBrilhoEnergia.color = corEnergia; paintBrilhoEnergia.strokeWidth = 2.6f
                for (lado in listOf(-1f, 1f)) {
                    val bx = cx + lado * r * 0.46f
                    canvas.drawLine(bx, cyCabeca - r * 0.42f, bx + lado * r * 0.10f, cyCabeca - r * 0.84f, paintBrilhoEnergia)
                    paintArmadura.style = Paint.Style.FILL; paintArmadura.color = withA(corEnergia, 220)
                    canvas.drawCircle(bx + lado * r * 0.10f, cyCabeca - r * 0.84f, r * 0.045f, paintArmadura)
                }
            }
            "HALO" -> {
                // Halo flutuante acima da cabeça (não cobre rosto)
                paintBordaMetal.style = Paint.Style.STROKE; paintBordaMetal.strokeWidth = 3f; paintBordaMetal.color = withA(corEnergia, 210)
                canvas.drawOval(RectF(cx - r*0.34f, cyCabeca - r*0.92f, cx + r*0.34f, cyCabeca - r*0.78f), paintBordaMetal)
                paintBordaMetal.strokeWidth = 1.2f; paintBordaMetal.color = withA(Color.WHITE, 120)
                canvas.drawOval(RectF(cx - r*0.32f, cyCabeca - r*0.90f, cx + r*0.32f, cyCabeca - r*0.80f), paintBordaMetal)
            }
            "HORNS" -> {
                // Chifres pequenos nas laterais superiores, fora do rosto
                paintArmadura.style = Paint.Style.FILL
                for (lado in listOf(-1f, 1f)) {
                    val horn = Path().apply {
                        moveTo(cx + lado * r*0.30f, cyCabeca - r*0.52f)
                        quadTo(cx + lado * r*0.55f, cyCabeca - r*0.72f, cx + lado * r*0.42f, cyCabeca - r*0.90f)
                        quadTo(cx + lado * r*0.38f, cyCabeca - r*0.68f, cx + lado * r*0.22f, cyCabeca - r*0.54f)
                        close()
                    }
                    paintArmadura.shader = LinearGradient(cx, cyCabeca-r*0.90f, cx, cyCabeca-r*0.52f, withA(shade(corEnergia,0.2f),220), withA(shade(corMetal,-0.1f),210), Shader.TileMode.CLAMP)
                    canvas.drawPath(horn, paintArmadura); paintArmadura.shader = null
                    paintBordaMetal.strokeWidth = 1.5f; paintBordaMetal.color = withA(Color.WHITE, 90); canvas.drawPath(horn, paintBordaMetal)
                }
            }
            "REI_ARCANO" -> {
                // Diadema arcano fino com gema central (acima da testa)
                paintArmadura.style = Paint.Style.FILL
                paintArmadura.shader = LinearGradient(cx-r*0.45f, cyCabeca-r*0.60f, cx+r*0.45f, cyCabeca-r*0.50f, withA(corEnergia,180), withA(shade(corEnergia,0.4f),220), Shader.TileMode.CLAMP)
                val tiara = RectF(cx - r*0.44f, cyCabeca - r*0.60f, cx + r*0.44f, cyCabeca - r*0.50f)
                canvas.drawRoundRect(tiara, 6f, 6f, paintArmadura); paintArmadura.shader = null
                paintArmadura.color = withA(Color.WHITE, 210)
                canvas.drawCircle(cx, cyCabeca - r*0.55f, r*0.05f, paintArmadura)
            }
        }
        canvas.restore()
    }

    fun desenharEquipamentosNasMaosECorpo(context: Context, canvas: Canvas, cx: Float, cyCorpo: Float, raioCorpo: Float, tempoSeg: Float) {
        val sp = context.getSharedPreferences("copilot_prefs", Context.MODE_PRIVATE)
        val maoEsquerdaId = sp.getString("gear_mao_esq_id", "ESCUDO_HOLO") ?: "ESCUDO_HOLO"
        if (maoEsquerdaId == "NONE" || maoEsquerdaId.isBlank()) return
        val corEnergia = Color.parseColor(obterRoupaAtiva(context).corEnergia)
        val maoEsqX = cx - raioCorpo * 0.82f; val maoEsqY = cyCorpo + raioCorpo * 0.14f
        val paintNeon = paintNeonReuse.apply { color = corEnergia; style = Paint.Style.STROKE; strokeWidth = 2.8f; strokeCap = Paint.Cap.ROUND }
        val paintPreench = paintPreenchReuse.apply { color = Color.argb(90, Color.red(corEnergia), Color.green(corEnergia), Color.blue(corEnergia)); style = Paint.Style.FILL }
        // M\u00e3o direita (armas): desenhada pelo MascotWeaponsAndMovesFX para n\u00e3o duplicar.
        when (maoEsquerdaId) {
            "ESCUDO_HOLO" -> {
                val rEscudo = raioCorpo * 0.38f
                val escudo = pathEscudoReuse.apply { reset() }
                for (i in 0 until 6) {
                    val ang = Math.toRadians(i * 60.0 - 30.0)
                    val sx = maoEsqX + (kotlin.math.cos(ang) * rEscudo).toFloat()
                    val sy = maoEsqY + (kotlin.math.sin(ang) * rEscudo * 1.1f).toFloat()
                    if (i == 0) escudo.moveTo(sx, sy) else escudo.lineTo(sx, sy)
                }
                escudo.close()
                canvas.drawPath(escudo, paintPreench); canvas.drawPath(escudo, paintNeon)
            }
            "ORBE_DADOS" -> {
                val pulso = 1f + kotlin.math.sin(tempoSeg * 5f) * 0.10f
                canvas.drawCircle(maoEsqX, maoEsqY - 4f, 8f * pulso, paintPreench)
                canvas.drawCircle(maoEsqX, maoEsqY - 4f, 8f * pulso, paintNeon)
                paintNeon.strokeWidth = 1.4f
                canvas.drawLine(maoEsqX - 6f, maoEsqY - 4f, maoEsqX + 6f, maoEsqY - 4f, paintNeon)
                canvas.drawLine(maoEsqX, maoEsqY - 10f, maoEsqX, maoEsqY + 2f, paintNeon)
            }
            "PULSE_GAUNTLET" -> {
                val g = rectReuse.apply { set(maoEsqX - raioCorpo*0.18f, maoEsqY - raioCorpo*0.10f, maoEsqX + raioCorpo*0.18f, maoEsqY + raioCorpo*0.22f) }
                paintPreench.color = Color.argb(70, Color.red(corEnergia), Color.green(corEnergia), Color.blue(corEnergia))
                canvas.drawRoundRect(g, 6f, 6f, paintPreench)
                canvas.drawRoundRect(g, 6f, 6f, paintNeon)
                paintPreench.color = Color.argb(180, Color.red(corEnergia), Color.green(corEnergia), Color.blue(corEnergia))
                canvas.drawCircle(maoEsqX, maoEsqY + raioCorpo*0.04f, 3f + sin(tempoSeg*6f)*1f, paintPreench)
            }
            "NANO_DRONE" -> {
                val bob = sin(tempoSeg * 4f) * 3f
                val dx = maoEsqX; val dy = maoEsqY - raioCorpo * 0.28f + bob
                paintPreench.color = Color.argb(100, 30, 41, 59)
                rectReuse.set(dx-8f, dy-5f, dx+8f, dy+5f)
                canvas.drawRoundRect(rectReuse, 3f, 3f, paintPreench)
                paintNeon.strokeWidth = 1.6f; canvas.drawRoundRect(rectReuse, 3f, 3f, paintNeon)
                paintPreench.color = Color.argb(220, Color.red(corEnergia), Color.green(corEnergia), Color.blue(corEnergia))
                canvas.drawCircle(dx, dy, 2.2f, paintPreench)
            }
        }
    }

    fun obterRoupaAtiva(context: Context): ConjuntoRoupaMascote {
        val sp = context.getSharedPreferences("copilot_prefs", Context.MODE_PRIVATE)
        val id = sp.getString("gear_roupa_id", "NONE") ?: "NONE"
        return ConjuntoRoupaMascote.values().firstOrNull { it.id == id } ?: ConjuntoRoupaMascote.PADRAO_TACTICAL
    }
}
