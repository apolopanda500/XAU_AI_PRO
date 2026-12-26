package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.seuprojeto.copilot.CopilotSettings
import com.seuprojeto.copilot.MascotAvatarView
import com.seuprojeto.copilot.MascotOverlayService
import com.seuprojeto.copilot.domain.rpg.MasterProgressionSystem
import com.seuprojeto.copilot.domain.rpg.RollerCoinStyleRackAndXpEngine
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

data class NoHabilidadeQuantica(
    val id: String,
    val nome: String,
    val nivelRequerido: Int,
    val bonusDescricao: String,
    val anguloGraus: Float,
    val raioOrbitaFator: Float,
    val corHex: String
)

/**
 * View Canvas 60 FPS que desenha a Árvore de Habilidades Quântica 3D com nós orbitais interativos.
 */
class QuantumSkillTree3DView(
    context: Context,
    private val onNoSelecionado: (NoHabilidadeQuantica, Boolean) -> Unit
) : View(context) {

    private var faseAnim = 0f
    private var ultimoFrameNs = 0L
    private val paintLinha = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val paintNo = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val paintTexto = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    }

    // 15 Nós Dimensionais: 3D (1-4) · 4D (5-9) · 5D (10-20)
    val nosQuanticos = listOf(
        NoHabilidadeQuantica("Q_CORE", "Núcleo Neural", 1, "+15% Eficiência de Poder Base", 270f, 0.20f, "#00E5FF"),
        NoHabilidadeQuantica("Q_SYNAPSE", "Sinapse Turbo", 2, "+2.50 TH/s em Comandos IA", 342f, 0.20f, "#38BDF8"),
        NoHabilidadeQuantica("Q_SHIELD", "Escudo Quântico", 3, "-30% Consumo de Bateria Diária", 54f, 0.20f, "#00E676"),
        NoHabilidadeQuantica("Q_CHRONOS", "Pulso Cronos", 4, "+20% XP por Tempo de Uso", 126f, 0.20f, "#22D3EE"),
        NoHabilidadeQuantica("Q_MALHA3D", "Malha 3D", 4, "+10% Estabilidade Visual 3D", 198f, 0.20f, "#67E8F9"),

        NoHabilidadeQuantica("Q_OVERCLOCK", "Overclock PS5", 5, "Multiplicador Global +0.50x", 306f, 0.33f, "#A855F7"),
        NoHabilidadeQuantica("Q_HOLO", "Matriz Holos", 6, "+35% Poder em Scripts & Shell", 18f, 0.33f, "#818CF8"),
        NoHabilidadeQuantica("Q_DOBRA4D", "Dobra Temporal 4D", 7, "+25% Velocidade de Resposta", 90f, 0.33f, "#C084FC"),
        NoHabilidadeQuantica("Q_VORTEX", "Vórtice Estelar", 8, "+15.00 TH/s Permanente", 162f, 0.33f, "#10B981"),
        NoHabilidadeQuantica("Q_FUSION", "Fusão Fotônica", 9, "Multiplicador Global +1.00x", 234f, 0.33f, "#EC4899"),

        NoHabilidadeQuantica("Q_OMEGA5D", "Singularidade 5D", 10, "Reator Ômega +50.00 TH/s", 330f, 0.46f, "#F43F5E"),
        NoHabilidadeQuantica("Q_ASTRAL", "Domínio Astral", 12, "Eficiência Elétrica Travada 100%", 30f, 0.46f, "#C084FC"),
        NoHabilidadeQuantica("Q_HORIZON", "Horizonte de Eventos", 14, "+120.00 TH/s Permanente", 90f, 0.46f, "#FB7185"),
        NoHabilidadeQuantica("Q_COSMIC", "Núcleo Cósmico", 17, "Multiplicador Global +2.00x", 150f, 0.46f, "#F59E0B"),
        NoHabilidadeQuantica("Q_ASCEND", "Ascensão Ômega 5D", 20, "Poder Supremo +250.00 TH/s", 210f, 0.46f, "#FACC15")
    )

    private val posicoesNos = mutableMapOf<String, PointF>()
    private var noFocadoId = "Q_CORE"

    init {
        // GPU dedicada + loop acoplado ao VSYNC real (60–144 Hz, 30 FPS em eco).
        com.seuprojeto.copilot.ui.design.DisplayRefreshRateAndVsyncEngine.otimizarViewParaGpu(this)
        com.seuprojeto.copilot.ui.design.DisplayRefreshRateAndVsyncEngine.vincularLoopVsync(this) { dt ->
            faseAnim = (faseAnim + dt * 55f) % 360f
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val isLightQ = AppGlobalThemeEngine.obterTemaAtual(context).isLight
        val corFeixeAtivo = if (isLightQ) Color.parseColor("#0284C7") else Color.parseColor("#00E5FF")
        val corFeixeInativo = if (isLightQ) Color.argb(70, 71, 85, 105) else Color.argb(55, 148, 163, 184)
        val corTextoNo = if (isLightQ) Color.parseColor("#0F172A") else Color.WHITE
        val corFundoCentro = if (isLightQ) Color.parseColor("#E2E8F0") else Color.parseColor("#111D38")

        val cx = w / 2f
        val cy = h / 2f
        val minDim = minOf(w, h)
        val nivelAtual = RollerCoinStyleRackAndXpEngine.obterEstadoHud(context).nivel

        val dimAtiva = GamerEngine3D4D5DCore.obterDimensaoSelecionada(context, nivelAtual)
        GamerEngine3D4D5DCore.renderizarCampoDimensional(
            canvas = canvas, cx = cx, cy = cy, minDim = minDim,
            faseDeg = faseAnim, nivelAtual = nivelAtual, dimensao = dimAtiva
        )

        // Núcleo central com nível
        val pulso = 1f + 0.08f * sin(Math.toRadians(faseAnim.toDouble())).toFloat()
        val rCore = minDim * (0.072f + (nivelAtual.coerceAtMost(15) * 0.0012f)) * pulso
        paintNo.color = if (isLightQ) Color.argb(60, 2, 132, 199) else Color.argb(65, 0, 229, 255)
        canvas.drawCircle(cx, cy, rCore * 1.55f, paintNo)
        paintNo.color = if (isLightQ) corFeixeAtivo else (if (nivelAtual >= 10) Color.parseColor("#FACC15") else Color.parseColor("#00E5FF"))
        canvas.drawCircle(cx, cy, rCore, paintNo)
        paintTexto.textSize = minDim * 0.032f
        paintTexto.color = corTextoNo
        canvas.drawText("NV.$nivelAtual", cx, cy + (paintTexto.textSize * 0.35f), paintTexto)

        posicoesNos.clear()
        val desbloqueadosPos = mutableListOf<PointF>()

        for (no in nosQuanticos) {
            val osc = sin(Math.toRadians((faseAnim + no.nivelRequerido * 25).toDouble())) * 3.0
            val rad = Math.toRadians(no.anguloGraus + osc)
            val nx = cx + (minDim * no.raioOrbitaFator * cos(rad)).toFloat()
            val ny = cy + (minDim * no.raioOrbitaFator * 0.84f * sin(rad)).toFloat()
            val pt = PointF(nx, ny)
            posicoesNos[no.id] = pt

            val desbloqueado = nivelAtual >= no.nivelRequerido
            if (desbloqueado) desbloqueadosPos.add(pt)
            val corNo = if (desbloqueado) {
                if (isLightQ && no.corHex.equals("#00E5FF", true)) corFeixeAtivo else Color.parseColor(no.corHex)
            } else Color.parseColor(if (isLightQ) "#94A3B8" else "#334155")

            paintLinha.strokeWidth = if (desbloqueado) 3f else 1.2f
            paintLinha.color = if (desbloqueado) {
                Color.argb(175, Color.red(corNo), Color.green(corNo), Color.blue(corNo))
            } else {
                corFeixeInativo
            }
            canvas.drawLine(cx, cy, nx, ny, paintLinha)

            if (desbloqueado && nivelAtual >= 4) {
                val tPulse = ((faseAnim / 60f + no.nivelRequerido * 0.17f) % 1f)
                val px = cx + (nx - cx) * tPulse
                val py = cy + (ny - cy) * tPulse
                paintNo.color = Color.WHITE
                canvas.drawCircle(px, py, 2.6f, paintNo)
            }
        }

        if (nivelAtual >= 8 && desbloqueadosPos.size >= 2) {
            paintLinha.strokeWidth = 1.5f
            paintLinha.color = Color.argb(95, 192, 132, 252)
            for (i in 0 until desbloqueadosPos.size - 1) {
                canvas.drawLine(
                    desbloqueadosPos[i].x, desbloqueadosPos[i].y,
                    desbloqueadosPos[i + 1].x, desbloqueadosPos[i + 1].y,
                    paintLinha
                )
            }
        }

        for (no in nosQuanticos) {
            val pt = posicoesNos[no.id] ?: continue
            val desbloqueado = nivelAtual >= no.nivelRequerido
            val corNo = if (desbloqueado) Color.parseColor(no.corHex) else Color.parseColor("#334155")
            val rNo = minDim * (if (no.raioOrbitaFator < 0.28f) 0.036f else 0.033f)

            if (desbloqueado && nivelAtual >= 7) {
                paintLinha.strokeWidth = 1.2f
                paintLinha.color = Color.argb(120, Color.red(corNo), Color.green(corNo), Color.blue(corNo))
                canvas.drawCircle(pt.x, pt.y, rNo * 1.35f, paintLinha)
            }
            if (no.id == noFocadoId) {
                paintLinha.strokeWidth = 2.4f
                paintLinha.color = Color.WHITE
                canvas.drawCircle(pt.x, pt.y, rNo * 1.28f, paintLinha)
            }
            paintNo.color = corNo
            canvas.drawCircle(pt.x, pt.y, rNo, paintNo)

            val focado = no.id == noFocadoId
            paintTexto.textSize = minDim * (if (focado) 0.024f else 0.019f)
            paintTexto.color = when {
                focado -> Color.WHITE
                desbloqueado -> Color.parseColor("#D6F3FF")
                else -> Color.parseColor("#7B8BA5")
            }
            val nomeCurto = if (focado) {
                when { no.nome.length <= 12 -> no.nome; no.nome.contains(" ") -> no.nome.split(" ").take(2).joinToString(" "); else -> no.nome.take(12) }
            } else {
                when (no.id) {
                    "Q_CORE" -> "Núcleo"; "Q_SYNAPSE" -> "Sinapse"; "Q_SHIELD" -> "Escudo"; "Q_CHRONOS" -> "Cronos"; "Q_MALHA3D" -> "Malha 3D"
                    "Q_OVERCLOCK" -> "Overclock"; "Q_HOLO" -> "Holos"; "Q_DOBRA4D" -> "Dobra 4D"; "Q_VORTEX" -> "Vórtice"; "Q_FUSION" -> "Fusão"
                    "Q_OMEGA5D" -> "Omega 5D"; "Q_ASTRAL" -> "Astral"; "Q_HORIZON" -> "Horizonte"; "Q_COSMIC" -> "Cósmico"; "Q_ASCEND" -> "Ascensão"
                    else -> no.nome.take(8)
                }
            }
            val yLabel = if (pt.y < cy) pt.y - rNo - paintTexto.textSize * 0.45f else pt.y + rNo + paintTexto.textSize * 1.05f
            canvas.drawText(nomeCurto, pt.x, yLabel, paintTexto)
        }

        // Fase e repintura avançadas pelo loop VSYNC (ver init).
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN) {
            val nivelAtual = RollerCoinStyleRackAndXpEngine.obterEstadoHud(context).nivel
            for (no in nosQuanticos) {
                val p = posicoesNos[no.id] ?: continue
                if (hypot(event.x - p.x, event.y - p.y) <= width * 0.085f) {
                    noFocadoId = no.id
                    onNoSelecionado(no, nivelAtual >= no.nivelRequerido)
                    invalidate()
                    return true
                }
            }
        }
        return super.onTouchEvent(event)
    }
}

object ArenaPs5QuantumHubBuilder {

    private var abaInventarioAtiva = "CORPOS" // "CORPOS", "TRAJES", "APARENCIAS", "ARSENAL"

    /**
     * Fonte de verdade dos 8 trajes: cada nome exibido aponta para o traje REAL
     * renderizado pelo OutfitAndArmorRenderer. Sem este mapeamento a Arena apenas
     * marcava o item como ATIVO e o mascote não trocava de visual (bug dos trajes).
     */
    private val TRAJES_CANONICOS: List<Pair<String, TrajeMascote>> = listOf(
        "Núcleo Base" to TrajeMascote.PADRAO_NUCLEO,
        "Valkyria Mecha" to TrajeMascote.ARMADURA_MECHA,
        "Manto Arcano" to TrajeMascote.MANTO_ARCANO,
        "Jaqueta Neon" to TrajeMascote.JAQUETA_NEON,
        "Traje Orbital" to TrajeMascote.TRAJE_ESPACIAL,
        "Kimono Cyber" to TrajeMascote.KIMONO_CYBER,
        "Terno Executivo" to TrajeMascote.TERNO_TRADER,
        "Soberano Ômega" to TrajeMascote.ARMADURA_SOBERANA
    )

    /**
     * Aparências = paletas REAIS do MascoteArte lidas por aplicarAparenciaSalva()
     * via CopilotSettings.paletaIndex (chave "paleta_index"). O índice é a posição
     * em MascoteArte.PALETAS.
     */
    private val APARENCIAS_CANONICAS: List<Pair<String, Int>> = listOf(
        "Neon Ciano" to 0,
        "Pastel Rosa" to 1,
        "Dourado Imperial" to 2,
        "Gelo Ártico" to 3,
        "Sombra Púrpura" to 4,
        "Floresta Matrix" to 5,
        "Coral Rubi" to 6,
        "Arco-íris Quântico" to 7,
        "Abismo Profundo" to 8
    )

    /**
     * Arsenal = equipamentos REAIS desenhados pelo MascotArmorAndGearRenderer.
     * Cada item write na chave do seu slot (roupa, cabeça, costas, mão dir/esq).
     * Slots diferentes são independentes, então vários itens podem ficar ATIVOS.
     */
    private val ARSENAL_CANONICO: List<Triple<String, String, String>> = listOf(
        Triple("Armadura Cyber Titan", "gear_roupa_id", "CYBER_ARMOR"),
        Triple("Manto Quântico", "gear_roupa_id", "ARCANO_CLOAK"),
        Triple("Exoesqueleto Solar", "gear_roupa_id", "EXO_GOLD"),
        Triple("Traje Sombra Neon", "gear_roupa_id", "STEALTH"),
        Triple("Comandante Mecha", "gear_roupa_id", "MECHA_CMD"),
        Triple("Caçador do Vazio", "gear_roupa_id", "VOID_HUNTER"),
        Triple("Sentinela Ártica", "gear_roupa_id", "ARCTIC_SENTINEL"),
        Triple("Ronin Carmesim", "gear_roupa_id", "CRIMSON_RONIN"),
        Triple("Visor Holográfico", "gear_cabeca_id", "VISOR"),
        Triple("Coroa de Energia", "gear_cabeca_id", "COROA"),
        Triple("Antenas Táticas", "gear_cabeca_id", "ANTENAS"),
        Triple("Halo Orbital", "gear_cabeca_id", "HALO"),
        Triple("Chifres Nova", "gear_cabeca_id", "HORNS"),
        Triple("Diadema Arcano", "gear_cabeca_id", "REI_ARCANO"),
        Triple("Asas de Energia 3D", "gear_costas_id", "ASAS"),
        Triple("Propulsor Orbital", "gear_costas_id", "JETPACK"),
        Triple("Capa Dinâmica", "gear_costas_id", "CAPA"),
        Triple("Asas Fênix", "gear_costas_id", "FENIX"),
        Triple("Drone Orbital", "gear_costas_id", "DRONE"),
        Triple("Manto Estelar", "gear_costas_id", "MANTO_ESTELAR"),
        Triple("Espada de Plasma", "gear_mao_dir_id", "ESPADA_PLASMA"),
        Triple("Cetro de IA", "gear_mao_dir_id", "CETRO_IA"),
        Triple("Escudo Holo", "gear_mao_esq_id", "ESCUDO_HOLO"),
        Triple("Orbe de Dados", "gear_mao_esq_id", "ORBE_DADOS"),
        Triple("Manopla de Pulso", "gear_mao_esq_id", "PULSE_GAUNTLET"),
        Triple("Nano Drone", "gear_mao_esq_id", "NANO_DRONE")
    )

    // Arsenal e Trajes desacoplados: Trajes controlam vestimenta base, Arsenal controla acessórios.

    private val ARSENAL_DEFAULTS = mapOf(
        "gear_roupa_id" to "CYBER_ARMOR",
        "gear_cabeca_id" to "VISOR",
        "gear_costas_id" to "ASAS",
        "gear_mao_dir_id" to "ESPADA_PLASMA",
        "gear_mao_esq_id" to "ESCUDO_HOLO"
    )

    private fun dp(context: Context, v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    /**
     * Constrói a aba Arena completa no estilo PS5 Next-Gen:
     * 1. Perfil Editável + Espelho 3D Ao Vivo + Inventário Único Tabular (sem botões técnicos)
     * 2. Árvore de Habilidades Quântica 3D Interativa
     * 3. Motores de Poder Avançados (TH/s -> PH/s -> EH/s) + Sala de Reatores
     */
    fun construirArenaPs5Completa(
        context: Context,
        previewAvatarView: MascotAvatarView,
        onSincronizarOverlay: () -> Unit
    ): View {
        val bgView = ArenaLiveDimensionBackgroundView(context)
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 18))
        }

        // =========================================================================
        // 1. CARD DE PERFIL EDITÁVEL DO MASCOTE (NOME, TÍTULO, ESPECIALIDADE)
        // =========================================================================
        root.addView(
            MascotCustomProfileAndPowerHub.criarCardPerfilEPoderMascote(context) {
                previewAvatarView.aplicarAparenciaSalva()
                previewAvatarView.invalidate()
            }
        )

        // Seletor de ambiente vivo 3D/4D/5D/6D
        root.addView(ArenaLiveDimensionBackgroundView.criarSeletorFundoVivoArena(context, bgView))

        // =========================================================================
        // 2. ESTÚDIO PS5: ESPELHO 3D AO VIVO + INVENTÁRIO ÚNICO TABULAR
        // =========================================================================
        val cardEstudio = criarCardPs5(context, "#00E5FF")

        val txtEstudioHead = TextView(context).apply {
            text = "ESTÚDIO 3D & INVENTÁRIO UNIFICADO"
            textSize = 12f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(AppGlobalThemeEngine.obterTemaAtual(context).textPrimary())
            setPadding(0, 0, 0, dp(context, 6))
        }
        cardEstudio.addView(txtEstudioHead)

        // Espelho 3D ao vivo mantido colado ao inventário para visualização imediata
        (previewAvatarView.parent as? android.view.ViewGroup)?.removeView(previewAvatarView)
        previewAvatarView.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(context, 195)
        ).apply { setMargins(0, 0, 0, dp(context, 8)) }
        previewAvatarView.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor("#0F1B33"), Color.parseColor("#060A14"))
        ).apply {
            cornerRadius = dp(context, 10).toFloat()
            setStroke(1, Color.parseColor("#254E7A"))
        }
        cardEstudio.addView(previewAvatarView)
        cardEstudio.addView(
            ResizablePaneAndSubIndicatorEngine.criarAlcaArrastavelVertical(
                context = context,
                chaveLayout = "arena_espelho_3d_v2",
                targetView = previewAvatarView,
                padraoDp = 195,
                minDp = 150,
                maxDp = 420
            ) { previewAvatarView.postInvalidate() }
        )

        // Estúdio 100% do zero: controles reais, sem duplicação Traje/Arsenal.
        val studioView = MascotFullCustomStudio.criarEstudioPersonalizacaoZero(
            context = context,
            espelhoView = previewAvatarView,
            onAplicado = {
                onSincronizarOverlay()
            }
        )
        cardEstudio.addView(studioView)

        // ---- Personalização: ligar/desligar apêndices fixos do corpo ----
        val rowAcessorios = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(context, 8), 0, 0)
        }
        fun estilizarToggle(tv: TextView, ativo: Boolean) {
            tv.setTextColor(if (ativo) Color.parseColor("#04101C") else Color.parseColor("#CBD5E1"))
            tv.background = GradientDrawable().apply {
                cornerRadius = dp(context, 7).toFloat()
                setColor(if (ativo) Color.parseColor("#00E676") else Color.parseColor("#0A101D"))
                setStroke(1, Color.parseColor("#233862"))
            }
        }
        fun criarToggle(
            rotulo: String,
            lerAtivo: () -> Boolean,
            aoAlternar: (Boolean) -> Unit
        ): TextView = TextView(context).apply {
            textSize = 9.5f
            maxLines = 1
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(dp(context, 6), dp(context, 7), dp(context, 6), dp(context, 7))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(2, 0, 2, 0)
            }
            val ativo = lerAtivo()
            text = "$rotulo: ${if (ativo) "ON" else "OFF"}"
            estilizarToggle(this, ativo)
            setOnClickListener {
                val novo = !lerAtivo()
                aoAlternar(novo)
                text = "$rotulo: ${if (novo) "ON" else "OFF"}"
                estilizarToggle(this, novo)
                previewAvatarView.aplicarAparenciaSalva()
                previewAvatarView.invalidate()
                onSincronizarOverlay()
            }
        }
        rowAcessorios.addView(criarToggle("Acessórios do corpo", { CopilotSettings.acessoriosCorpoAtivos }) {
            CopilotSettings.acessoriosCorpoAtivos = it
        })
        rowAcessorios.addView(criarToggle("Mini telas / HUD", { CopilotSettings.miniTelasAtivas }) {
            CopilotSettings.miniTelasAtivas = it
        })
        cardEstudio.addView(rowAcessorios)
        root.addView(cardEstudio)

        // =========================================================================
        // 3. ÁRVORE DE HABILIDADES QUÂNTICA 3D INTERATIVA
        // =========================================================================
        val cardQuantumTree = criarCardPs5(context, "#A855F7")
        cardQuantumTree.addView(TextView(context).apply {
            text = "ÁRVORE DE HABILIDADES QUÂNTICA 3D"
            textSize = 12f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(AppGlobalThemeEngine.obterTemaAtual(context).textPrimary())
            setPadding(0, 0, 0, dp(context, 6))
        })
        val txtDetalheNo = TextView(context).apply {
            text = "Núcleo Neural (Nível 1) · +15% Eficiência de Poder Base — ATIVO"
            textSize = 10.5f
            typeface = Typeface.MONOSPACE
            setTextColor(AppGlobalThemeEngine.obterTemaAtual(context).accent())
            setPadding(dp(context, 8), dp(context, 6), dp(context, 8), dp(context, 6))
            background = GradientDrawable().apply {
                val tema = AppGlobalThemeEngine.obterTemaAtual(context)
                cornerRadius = dp(context, 7).toFloat()
                setColor(tema.bgInput())
                setStroke(1, tema.borderCard())
            }
        }
        // Seletor de dimensão visual 3D/4D/5D
        val rowDim = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0,0,0,dp(context,6)) }
        fun btnDim(label:String, cod:String, minNv:Int): TextView = TextView(context).apply {
            text = label; textSize = 9.5f; gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(dp(context,6),dp(context,7),dp(context,6),dp(context,7))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(2,0,2,0) }
            fun pintar(){
                val nivelAtual = RollerCoinStyleRackAndXpEngine.obterEstadoHud(context).nivel
                val dim = GamerEngine3D4D5DCore.obterDimensaoSelecionada(context, nivelAtual)
                val tema = AppGlobalThemeEngine.obterTemaAtual(context)
                val sel = dim.codigo == cod
                val locked = nivelAtual < minNv
                setTextColor(
                    if (sel) (if (tema.isLight) Color.WHITE else Color.parseColor("#04101C"))
                    else if (locked) tema.textSecondary() else tema.textPrimary()
                )
                background = GradientDrawable().apply {
                    cornerRadius = dp(context,7).toFloat()
                    setColor(if (sel) tema.accent() else tema.bgInput())
                    setStroke(1, if (sel) tema.accent() else tema.borderCard())
                }
            }
            pintar()
            setOnClickListener {
                val nv = RollerCoinStyleRackAndXpEngine.obterEstadoHud(context).nivel
                if (nv < minNv) { android.widget.Toast.makeText(context, "Requer Nv.$minNv para $label", android.widget.Toast.LENGTH_SHORT).show(); return@setOnClickListener }
                GamerEngine3D4D5DCore.definirDimensaoPreferida(context, cod)
                rowDim.post { for(i in 0 until rowDim.childCount) (rowDim.getChildAt(i) as? TextView)?.performClick() }
                previewAvatarView.invalidate()
            }
        }
        val b3 = btnDim("3D Volumétrico","3D",1)
        val b4 = btnDim("4D Tesseract","4D",5)
        val b5 = btnDim("5D Multiverso","5D",10)
        // simple repaint: replace listeners with proper ones
        fun repintarDimBtns(){
            val nv = RollerCoinStyleRackAndXpEngine.obterEstadoHud(context).nivel
            val dim = GamerEngine3D4D5DCore.obterDimensaoSelecionada(context,nv)
            val tema = AppGlobalThemeEngine.obterTemaAtual(context)
            listOf(Triple(b3,"3D",1),Triple(b4,"4D",5),Triple(b5,"5D",10)).forEach { (tv,cod,minNv)->
                val sel = dim.codigo==cod; val locked = nv<minNv
                tv.setTextColor(
                    if (sel) (if (tema.isLight) Color.WHITE else Color.parseColor("#04101C"))
                    else if (locked) tema.textSecondary() else tema.textPrimary()
                )
                tv.background = GradientDrawable().apply {
                    cornerRadius = dp(context,7).toFloat()
                    setColor(if (sel) tema.accent() else tema.bgInput())
                    setStroke(1, if (sel) tema.accent() else tema.borderCard())
                }
            }
        }
        fun wire(tv:TextView,cod:String,minNv:Int,label:String){
            tv.setOnClickListener {
                val nv = RollerCoinStyleRackAndXpEngine.obterEstadoHud(context).nivel
                if (nv < minNv) { android.widget.Toast.makeText(context, "Requer Nv.$minNv para $label", android.widget.Toast.LENGTH_SHORT).show(); return@setOnClickListener }
                GamerEngine3D4D5DCore.definirDimensaoPreferida(context,cod); repintarDimBtns(); previewAvatarView.invalidate()
            }
        }
        wire(b3,"3D",1,"3D Volumétrico"); wire(b4,"4D",5,"4D Tesseract"); wire(b5,"5D",10,"5D Multiverso")
        repintarDimBtns()
        rowDim.addView(b3); rowDim.addView(b4); rowDim.addView(b5)
        cardQuantumTree.addView(rowDim)

        val txtResumoQuantum = TextView(context).apply {
            textSize = 10f
            typeface = Typeface.MONOSPACE
            setTextColor(AppGlobalThemeEngine.obterTemaAtual(context).textSecondary())
            setPadding(0, 0, 0, dp(context, 4))
        }
        fun atualizarResumoQuantum() {
            val hud = RollerCoinStyleRackAndXpEngine.obterEstadoHud(context)
            val listaNos = RpgSkillTreeAndGestureSyncEngine.ARVORE_RPG_COMPLETA
            val desbloq = listaNos.count { hud.nivel >= it.nivelRequerido }
            val faltaXp = (hud.xpMetaNivel - hud.xpAtualNoNivel).coerceAtLeast(0)
            txtResumoQuantum.text = "Nv.${hud.nivel} • ${desbloq}/${listaNos.size} nós ativos • ${hud.poderTotalFormatado} • faltam $faltaXp XP"
        }
        atualizarResumoQuantum()

        val habInicial = RpgSkillTreeAndGestureSyncEngine.obterHabilidadeAtiva(context)
        val txtBannerHabilidade = TextView(context).apply {
            text = "Habilidade Ativa: ${habInicial.nome} (${habInicial.bonusTexto})\nGesto Sincronizado: ${habInicial.gestoAtivado.titulo}"
            textSize = 10.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(AppGlobalThemeEngine.obterTemaAtual(context).accent())
            setPadding(dp(context, 10), dp(context, 8), dp(context, 10), dp(context, 8))
            background = GradientDrawable().apply {
                val temaLocal = AppGlobalThemeEngine.obterTemaAtual(context)
                cornerRadius = dp(context, 8).toFloat()
                setColor(temaLocal.bgInput())
                setStroke(1, temaLocal.borderCard())
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, dp(context, 6)) }
        }
        cardQuantumTree.addView(txtBannerHabilidade)
        val quantumView = RpgConstellationTreeView(context) { noTocado, desbloqueado ->
            if (desbloqueado) {
                txtBannerHabilidade.text =
                    "Habilidade Ativa: ${noTocado.nome} (${noTocado.bonusTexto})\nGesto Sincronizado: ${noTocado.gestoAtivado.titulo}"
                txtDetalheNo.text = "${noTocado.nome} • ${noTocado.bonusTexto} [ATIVO]"
                txtDetalheNo.setTextColor(Color.parseColor(if (AppGlobalThemeEngine.obterTemaAtual(context).isLight) "#15803D" else "#00E676"))
                previewAvatarView.invalidate()
                runCatching { com.seuprojeto.copilot.MascotOverlayService.atualizarAparenciaAoVivo() }
            } else {
                txtBannerHabilidade.text =
                    "🔒 ${noTocado.nome} — Requer Nível ${noTocado.nivelRequerido}\n${noTocado.bonusTexto}"
                txtDetalheNo.text = "${noTocado.nome} • REQUER NÍVEL ${noTocado.nivelRequerido}"
                txtDetalheNo.setTextColor(Color.parseColor("#F59E0B"))
            }
            atualizarResumoQuantum()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(context, 340)
            ).apply { setMargins(0, 0, 0, dp(context, 6)) }
        }
        cardQuantumTree.addView(quantumView)
        cardQuantumTree.addView(
            ResizablePaneAndSubIndicatorEngine.criarAlcaArrastavelVertical(
                context = context,
                chaveLayout = "arena_quantum_tree",
                targetView = quantumView,
                padraoDp = 360,
                minDp = 200,
                maxDp = 520
            ) { quantumView.postInvalidate() }
        )
        cardQuantumTree.addView(txtResumoQuantum)
        cardQuantumTree.addView(txtDetalheNo)
        root.addView(cardQuantumTree)

        // =========================================================================
        // 4. MOTORES DE PODER & SALA DE REATORES (ROLLERCOIN SUITE)
        // =========================================================================
        root.addView(
            RollerCoinArenaFullSuite.criarPainelRollerCoinCompleto(context) {
                previewAvatarView.aplicarAparenciaSalva()
                previewAvatarView.invalidate()
                onSincronizarOverlay()
            }
        )

        val frame = android.widget.FrameLayout(context)
        frame.addView(root, android.widget.FrameLayout.LayoutParams(android.widget.FrameLayout.LayoutParams.MATCH_PARENT, android.widget.FrameLayout.LayoutParams.WRAP_CONTENT))
        frame.tag = bgView // bg fixo extraído pelo wrapper
        return frame
    }

    private fun criarCardPs5(context: Context, corBordaHex: String): LinearLayout {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        return object : LinearLayout(context) {
            private val pFx = Paint(Paint.ANTI_ALIAS_FLAG)
            private var faseFx = (Math.random() * 360).toFloat()
            private var lastFx = 0L
            override fun dispatchDraw(canvas: Canvas) {
                val w = width.toFloat(); val h = height.toFloat()
                if (w > 0f && h > 0f) {
                    val shift = (Math.sin(Math.toRadians(faseFx.toDouble())).toFloat() * w * 0.15f)
                    pFx.shader = LinearGradient(0f, 0f, w, h,
                        intArrayOf(Color.argb(28, 0, 229, 255), Color.TRANSPARENT, Color.argb(22, 168, 85, 247)),
                        floatArrayOf(0f, 0.5f + shift / (w * 2f), 1f), Shader.TileMode.CLAMP)
                    canvas.drawRoundRect(0f, 0f, w, h, dp(context,14).toFloat(), dp(context,14).toFloat(), pFx)
                    pFx.shader = null
                }
                super.dispatchDraw(canvas)
                val now = System.currentTimeMillis()
                if (isAttachedToWindow && isShown && now - lastFx > 66L) {
                    lastFx = now; faseFx = (faseFx + 2.2f) % 360f
                    postInvalidateOnAnimation()
                } else if (isAttachedToWindow && isShown) {
                    postInvalidateOnAnimation()
                }
            }
        }.apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 14).toFloat()
                if (tema.isLight) {
                    setColor(tema.bgCard())
                    setStroke(dp(context, 2), tema.borderCard())
                } else {
                    setColor(Color.argb(175, 11, 18, 34))
                    setStroke(dp(context, 2), Color.parseColor(corBordaHex))
                }
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, dp(context, 10)) }
        }
    }
}
