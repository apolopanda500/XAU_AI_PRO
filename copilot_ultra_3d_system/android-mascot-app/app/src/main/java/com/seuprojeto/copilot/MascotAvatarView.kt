/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System
 * DESENVOLVEDOR & AUTOR: Henrique De Carvalho
 * CONTATO / WHATSAPP: +55 (21) 98315-8911
 * E-MAIL: rickjax123@gmail.com
 * PROPRIEDADE INTELECTUAL EXCLUSIVA - TODOS OS DIREITOS RESERVADOS
 * ============================================================================
 */

package com.seuprojeto.copilot

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.view.View
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Mascote desenhado em Canvas (mesma arte do Copilot antigo: robo com visor,
 * aura e anel de energia). Nao usa SurfaceView/Filament, portanto:
 *  - nao existe o "quadrado preto" atras do personagem;
 *  - o toque e o arrasto funcionam normalmente;
 *  - a janela pode passear por toda a tela.
 */
class MascotAvatarView(context: Context) : View(context) {
    /** Ação cotidiana atual (Cafe, Lendo, Sono...) — definida pelo LivingCompanionCycle. Ancorada ao corpo. */
    var acaoCotidianaAtual: com.seuprojeto.copilot.ui.design.AcaoCotidianaMascote =
        com.seuprojeto.copilot.ui.design.AcaoCotidianaMascote.LENDO_DADOS

    /** Altura do topo REAL da cabeça desenhada (px, relativa à janela do overlay). */
    fun topoRealDaCabecaPx(): Float {
        val r = min(width, height) * 0.255f * CopilotSettings.fatorTamanhoMascote
        return (height * 0.54f) - r * 1.2f
    }

    /** Arma e acrobacia atuais (ancoradas ao corpo no desenho). */
    var armaEquipada: com.seuprojeto.copilot.ui.design.MascotWeaponsAndMovesFX.ArmaMascote =
        com.seuprojeto.copilot.ui.design.MascotWeaponsAndMovesFX.ArmaMascote.LAMINA_PLASMA
    private var movimentoAtual: com.seuprojeto.copilot.ui.design.MascotWeaponsAndMovesFX.MovimentoDivertido =
        com.seuprojeto.copilot.ui.design.MascotWeaponsAndMovesFX.MovimentoDivertido.NENHUM
    private var inicioMovimentoNs: Long = 0L
    private val DURACAO_MOVIMENTO_NS = 2_200_000_000L

    /** Dispara um movimento divertido ancorado ao corpo (dura ~1.4s). */
    fun dispararMovimento(movimento: com.seuprojeto.copilot.ui.design.MascotWeaponsAndMovesFX.MovimentoDivertido) {
        movimentoAtual = movimento
        inicioMovimentoNs = System.nanoTime()
        invalidate()
    }

    private fun progressoMovimentoAtual(): Float {
        if (inicioMovimentoNs == 0L) return 1f
        val p = (System.nanoTime() - inicioMovimentoNs).toFloat() / DURACAO_MOVIMENTO_NS
        return if (p >= 1f) {
            movimentoAtual = com.seuprojeto.copilot.ui.design.MascotWeaponsAndMovesFX.MovimentoDivertido.NENHUM
            inicioMovimentoNs = 0L
            1f
        } else p.coerceIn(0f, 1f)
    }


    val pose = MascotPose()

    var tipo: TiposMascote = TiposMascote.ROBO
    var genero: GeneroMascote = GeneroMascote.MASCULINO
    var paleta: MascoteArte.Paleta = MascoteArte.PALETAS[0]
    var olhosFechados: Boolean = false
    var humor: String = "neutro"

    /** Fator que normaliza a escala pedida pelos controladores (0.85 / 1.0 / 1.18...). */
    var baseScale: Float = 1f

    /** Índice da silhueta corporal (0-11) — define a geometria base do mascote. */
    var tipoSilhuetaIdx: Int = 0

    /** Modo minimizado: desenha apenas o rosto do mascote (espiao do canto). */
    var minimalMode: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    /** Canto da bolha quando minimizado (0=sup-esq, 1=sup-dir, 2=inf-esq, 3=inf-dir). */
    var minimalCorner: Int = 0
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private var phase = 0f
    private var cacheNivelDim = 1
    private var cacheDimAtiva = com.seuprojeto.copilot.ui.design.DimensaoVisualAtiva.DIM_3D
    private var cacheDimTsMs = 0L

    // ------------------------------------------------------------------
    // LOOP DE VIDA (suave, sem pulos e sem repetir o mesmo movimento)
    // ------------------------------------------------------------------
    // Não usa ValueAnimator: com "escala de animação = 0" no aparelho o
    // ValueAnimator fica preso no valor final e o corpo congela. Aqui a fase
    // avança pelo delta real de tempo (limitado a 50 ms) — assim a animação
    // nunca "reseta" quando a janela é reanexada ou o frame atrasa.
    private var ultimoFrameNs = 0L
    private var ultimoDesenhoNs = 0L
    private var faseMovimento = 0f
    private var gestoAtual = -1
    private var gestoAteNs = 0L

    // Amplitudes suavizadas (transições sem corte seco entre gestos)
    private var alvoSwayX = 5f
    private var alvoSwayY = 9f
    private var alvoPulo = 0f
    private var alvoTilt = 0f
    private var alvoEstica = 0f
    private var alvoVel = 0.75f

    private var swayX = 5f
    private var swayY = 9f
    private var puloAtual = 0f
    private var tiltAtual = 0f
    private var esticaAtual = 0f
    private var velAtual = 0.75f

    // Cache de shaders (evita criar gradiente a cada frame = sem engasgo)
    private var auraShader: android.graphics.RadialGradient? = null
    private var auraShaderKey = ""
    private var brilhoShader: android.graphics.RadialGradient? = null
    private var brilhoShaderKey = ""
    private var haloShader: android.graphics.RadialGradient? = null
    private var haloShaderKey = ""
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val vidaLoop = object : Runnable {
        override fun run() {
            if (!isAttachedToWindow) return
            val agora = System.nanoTime()
            val dt = if (ultimoFrameNs == 0L) 0.0
            else ((agora - ultimoFrameNs) / 1_000_000_000.0).coerceIn(0.0, 0.05)
            ultimoFrameNs = agora

            if (gestoAteNs == 0L || agora > gestoAteNs) escolherGesto(agora)

            velAtual += (alvoVel - velAtual) * (dt * 2.0).coerceAtMost(1.0).toFloat()
            faseMovimento += dt.toFloat() * velAtual
            if (faseMovimento > 1_000_000f) faseMovimento %= (2 * Math.PI).toFloat()
            phase = faseMovimento

            val k = (dt * 2.4).coerceAtMost(1.0).toFloat()
            swayX += (alvoSwayX - swayX) * k
            swayY += (alvoSwayY - swayY) * k
            puloAtual += (alvoPulo - puloAtual) * k
            tiltAtual += (alvoTilt - tiltAtual) * k
            esticaAtual += (alvoEstica - esticaAtual) * k

            // Squash & stretch do toque (tempo real, ~820 ms)
            if (squashInicioNs != 0L) {
                val t = ((agora - squashInicioNs) / 1_000_000_000.0).toFloat()
                if (t >= 0.82f) {
                    squashX = 1f; squashY = 1f; squashInicioNs = 0L
                } else {
                    val amp = sin((t / 0.82f) * Math.PI).toFloat()
                    squashX = 1f + amp * 0.17f
                    squashY = 1f - amp * 0.15f
                }
            }

            com.seuprojeto.copilot.ui.design.DisplayRefreshRateAndVsyncEngine.registrarFrame(agora)
            // Modo Eco: desenha a ~30 FPS sem parar a lógica (fase continua avançando).
            val eco = com.seuprojeto.copilot.automation.engine.AutonomousSelfHealingAndEcoGovernor.modoEcoAtivo
            if (!eco || agora - ultimoDesenhoNs >= 33_000_000L) {
                ultimoDesenhoNs = agora
                invalidate()
            }
            postOnAnimation(this)
        }
    }

    /** Sorteia um novo jeito de se mexer — nunca repete o gesto anterior. */
    private fun escolherGesto(agoraNs: Long) {
        var novo = gestoAtual
        var tentativas = 0
        while ((novo == gestoAtual || gestoAtual < 0) && tentativas < 12) {
            novo = Random.nextInt(6)
            tentativas++
        }
        gestoAtual = novo
        val durMs: Long
        when (novo) {
            0 -> { // flutuar devagar (respiração)
                alvoSwayX = 5f; alvoSwayY = 10f; alvoPulo = 0f
                alvoTilt = 0f; alvoEstica = 0f; alvoVel = 0.55f
                durMs = Random.nextLong(4200L, 7000L)
            }
            1 -> { // balançar de um lado para o outro
                alvoSwayX = 18f; alvoSwayY = 5f; alvoPulo = 0f
                alvoTilt = 0f; alvoEstica = 0f; alvoVel = 1.1f
                durMs = Random.nextLong(3000L, 5000L)
            }
            2 -> { // pulinhos leves
                alvoSwayX = 6f; alvoSwayY = 4f; alvoPulo = 8f
                alvoTilt = 0f; alvoEstica = 0.02f; alvoVel = 1.25f
                durMs = Random.nextLong(2200L, 3400L)
            }
            3 -> { // inclinar a cabeça, curioso
                alvoSwayX = 7f; alvoSwayY = 8f; alvoPulo = 0f
                alvoTilt = if (Random.nextBoolean()) 5.5f else -5.5f
                alvoEstica = 0f; alvoVel = 0.65f
                durMs = Random.nextLong(2600L, 4200L)
            }
            4 -> { // espreguiçar (esticar o corpo)
                alvoSwayX = 4f; alvoSwayY = 6f; alvoPulo = 0f
                alvoTilt = 0f; alvoEstica = 0.05f; alvoVel = 0.5f
                durMs = Random.nextLong(2800L, 4200L)
            }
            else -> { // ondular / girar de leve
                alvoSwayX = 13f; alvoSwayY = 7f; alvoPulo = 0f
                alvoTilt = 0f; alvoEstica = -0.02f; alvoVel = 1.3f
                durMs = Random.nextLong(2600L, 4000L)
            }
        }
        gestoAteNs = agoraNs + durMs * 1_000_000L
    }

    // Cache leve do radar para HUD (evita varredura pesada a cada frame)
    private var cachedRadarPings: List<RadarPing> = emptyList()
    private var lastRadarScanMs = 0L

    /** Estado de expressão em tempo real (olhar, boca, braço). */
    val expressao = MascotExpressao()

    // Alvo do olhar (normalizado -1..1) e relógios das reações
    private var alvoOlharX = 0f
    private var alvoOlharY = 0f
    private var acenoAteMs = 0L
    private var bocaAteMs = 0L
    private val tempoInicioNs = System.nanoTime()
    private val uiHandler = Handler(Looper.getMainLooper())

    // --- "Vida" do mascote ---
    private val blinkHandler = Handler(Looper.getMainLooper())
    private var blinkRunnable: Runnable? = null

    /** Escala elastica (squash & stretch) aplicada aos toques/arrasto. */
    private var squashX = 1f
    private var squashY = 1f
    private var squashInicioNs = 0L

    private val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val specPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bracoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val maoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    init {
        setBackgroundColor(Color.TRANSPARENT)
        // GPU: o Canvas do mascote é redesenhado a 60 FPS — aceleração de hardware
        // evita que o compositor faça esse trabalho por software (engasgos/lentidão).
        setLayerType(android.view.View.LAYER_TYPE_HARDWARE, null)
        // NAO pode ser clicavel: se consumir o DOWN, o OnTouchListener do container
        // (arrasto/toques) nunca recebe o evento e o mascote fica preso no lugar.
        isClickable = false
        isFocusable = false
        isLongClickable = false
        // Aplica a aparencia salva (tipo, paleta, genero e tamanho)
        aplicarAparenciaSalva()
        startLifeLoop()
        startBlinkLoop()
    }

    /** Pisca os olhos periodicamente para parecer vivo. */
    private fun startBlinkLoop() {
        blinkRunnable?.let { blinkHandler.removeCallbacks(it) }
        val r = object : Runnable {
            override fun run() {
                olhosFechados = true
                invalidate()
                blinkHandler.postDelayed({
                    olhosFechados = false
                    invalidate()
                }, 130L)
                blinkHandler.postDelayed(this, 2400L + Random.nextLong(2000L))
            }
        }
        blinkRunnable = r
        blinkHandler.postDelayed(r, 900L)
    }

    /** Elasticidade squash & stretch: o mascote "sente" cada toque. */
    fun squashAndStretch() {
        // Controlado pelo loop de vida (tempo real) — não depende de animações do sistema
        squashInicioNs = System.nanoTime()
        invalidate()
    }

    // =====================================================================
    // EXPRESSÃO EM TEMPO REAL (olhar, aceno e lip-sync)
    // =====================================================================

    /** Olha para um ponto da tela (coordenadas absolutas em pixels). */
    fun olharPara(telaX: Float, telaY: Float) {
        if (width <= 0 || height <= 0) return
        val loc = IntArray(2)
        getLocationOnScreen(loc)
        val cx = loc[0] + width / 2f
        val cy = loc[1] + height * 0.54f
        alvoOlharX = ((telaX - cx) / (width * 1.4f)).coerceIn(-1f, 1f)
        alvoOlharY = ((telaY - cy) / (height * 1.4f)).coerceIn(-1f, 1f)
        uiHandler.removeCallbacks(voltarOlhar)
        uiHandler.postDelayed(voltarOlhar, 3400L) // olhar fixa mais tempo no ponto
        invalidate()
    }

    private val voltarOlhar = Runnable {
        alvoOlharX = 0f
        alvoOlharY = 0f
        invalidate()
    }

    /** Acena com o braço (comemoração / "vim aqui"). */
    fun acenar(duracaoMs: Long = 900L) {
        acenoAteMs = System.currentTimeMillis() + duracaoMs.coerceIn(300L, 5000L)
        invalidate()
    }

    /** Anima a boca como se estivesse falando (usado pelo TTS). */
    fun falar(duracaoMs: Long) {
        bocaAteMs = System.currentTimeMillis() + duracaoMs.coerceIn(300L, 8000L)
        invalidate()
    }

    /** Liga/desliga a boca animada (estado de fala do motor de voz). */
    fun bocaFalando(ativo: Boolean) {
        bocaAteMs = if (ativo) System.currentTimeMillis() + 500L else 0L
        invalidate()
    }

    /** Le tipo/paleta/genero do armazenamento e redesenha. */
    fun aplicarAparenciaSalva() {
        CopilotSettings.init(context)
        runCatching { com.seuprojeto.copilot.ui.design.MascotArmorAndGearRenderer.normalizarSlotsEquipados(context) }
        val nivel = MascotGamerProgression.getStats(context).level.coerceIn(1, 10)
        // Modo automatico (tipoIndex < 0): trava no visual atual.
        // Antes a aparencia "pulava" sozinha a cada XP ganho (nivel 01->10).
        if (CopilotSettings.tipoIndex < 0) {
            val tipos = TiposMascote.values()
            val idx = ((nivel - 1) * (tipos.size - 1) / 9).coerceIn(0, tipos.size - 1)
            CopilotSettings.tipoIndex = idx // congela: so muda se o usuario trocar
            tipo = tipos[idx]
        } else {
            val tipos = TiposMascote.values()
            tipo = tipos.getOrElse(CopilotSettings.tipoIndex) { TiposMascote.ROBO }
        }
        genero = com.seuprojeto.copilot.ui.design.GenderSystemReal.obterGeneroAtual(context)
        val ultra = CopilotCoreState.currentMode == CopilotMode.ULTRA_SECRET
        paleta = when {
            CopilotSettings.paletaIndex >= 0 ->
                MascoteArte.PALETAS.getOrElse(CopilotSettings.paletaIndex) { MascoteArte.PALETAS[0] }
            ultra -> PALETA_ULTRA
            else -> {
                val paletas = MascoteArte.PALETAS
                val idx = ((nivel - 1) * (paletas.size - 1) / 9).coerceIn(0, paletas.size - 1)
                CopilotSettings.paletaIndex = idx // congela: so muda se o usuario trocar
                paletas.getOrElse(idx) { MascoteArte.PALETAS[0] }
            }
        }
        invalidate()
    }

    private fun startLifeLoop() {
        removeCallbacks(vidaLoop)
        ultimoFrameNs = 0L   // evita salto de fase ao reanexar a janela
        postOnAnimation(vidaLoop)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // Reancora as animações quando a janela do overlay é reanexada
        // (evita o mascote "travado" depois de trocar de modo/tela).
        startLifeLoop()
        startBlinkLoop()
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(vidaLoop)
        blinkRunnable?.let { blinkHandler.removeCallbacks(it) }
        blinkRunnable = null
        uiHandler.removeCallbacksAndMessages(null)
        super.onDetachedFromWindow()
    }

    fun setSkin(skin: RpgMascotSkin) {
        // Genero canonico manda; skin nao sobrescreve escolha do jogador.
        genero = com.seuprojeto.copilot.ui.design.GenderSystemReal.obterGeneroAtual(context)

        // Respeita escolha manual de corpo/cor feita na Arena.
        // Antes forçava GATA/ROBO e PALETA_NORMAL/ULTRA, apagando selecao do usuario.
        val temTipoManual = try { CopilotSettings.tipoIndex >= 0 } catch (_: Exception) { false }
        val temPaletaManual = try { CopilotSettings.paletaIndex >= 0 } catch (_: Exception) { false }

        if (!temTipoManual) {
            tipo = when (skin.gender) {
                MascotGender.FEMININE -> TiposMascote.GATA
                else -> TiposMascote.ROBO
            }
        }
        if (!temPaletaManual) {
            paleta = if (skin.tier == SkinTier.ULTRA) PALETA_ULTRA else PALETA_NORMAL
        }

        // Reaplica fonte de verdade (CopilotSettings) para garantir consistencia.
        aplicarAparenciaSalva()
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        try {
            if (width == 0 || height == 0) return
            val cx = width / 2f; val cy = height * 0.56f
            val escala = (kotlin.math.min(width, height) / 180f).coerceIn(0.6f, 2.2f)
            val tempoSeg = (System.currentTimeMillis() % 100_000L) / 1000f
            // Classe + Emblema por cima (mascote classico real + arquetipos); nao redesenha corpo por cima
            com.seuprojeto.copilot.ui.design.ClassAndEmblemVisualOverlay.desenharClasseEEmblemaNoMascote(context, canvas, cx, cy, escala, tempoSeg)
        } catch (_: Exception) {}
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return

        // Relógio + aproximação suave das expressões (olhar, aceno, boca).
        val agoraMs = System.currentTimeMillis()
        expressao.tempo = ((System.nanoTime() - tempoInicioNs) / 1_000_000_000.0).toFloat()
        expressao.olharX += (alvoOlharX - expressao.olharX) * 0.22f
        expressao.olharY += (alvoOlharY - expressao.olharY) * 0.22f
        val acenoAlvo = if (agoraMs < acenoAteMs) 1f else 0f
        expressao.aceno += (acenoAlvo - expressao.aceno) * 0.18f
        expressao.bocaAbertura =
            if (agoraMs < bocaAteMs) 0.35f + 0.65f * abs(sin(expressao.tempo * 15f)) else 0f

        // Campo dimensional 3D/4D/5D atrás do mascote (cacheado para não pesar no frame)
        runCatching {
            val agora = System.currentTimeMillis()
            if (agora - cacheDimTsMs > 2000L) {
                cacheNivelDim = com.seuprojeto.copilot.domain.rpg.RollerCoinStyleRackAndXpEngine.obterEstadoHud(context).nivel
                cacheDimAtiva = com.seuprojeto.copilot.ui.design.GamerEngine3D4D5DCore.obterDimensaoSelecionada(context, cacheNivelDim)
                cacheDimTsMs = agora
            }
            com.seuprojeto.copilot.ui.design.GamerEngine3D4D5DCore.renderizarCampoDimensional(
                canvas = canvas,
                cx = width / 2f,
                cy = height / 2f,
                minDim = minOf(width, height).toFloat() * 0.52f,
                faseDeg = Math.toDegrees(phase.toDouble()).toFloat(),
                nivelAtual = cacheNivelDim,
                dimensao = cacheDimAtiva
            )
        }

        if (minimalMode) {
            drawMinimalFace(canvas)
            return
        }

        // HUD mini-radar desativado (removido ponto/elemento visual acompanhando o mascote)

        val breath = 1f + sin(phase) * 0.025f
        val factor = if (baseScale > 0f) pose.scale.x / baseScale else 1f

        val cx = width / 2f
        val cy = height * 0.54f
        // Deriva orgânica: o mascote flutua no espaço (parallax) com gestos variados.
        val driftX = sin(phase * 0.62f) * swayX
        // Gesto ativo da Árvore RPG altera fisicamente o movimento do mascote.
        val gestoAtivoMascote = runCatching {
            com.seuprojeto.copilot.ui.design.RpgSkillTreeAndGestureSyncEngine.obterGestoAtualMascote(context)
        }.getOrDefault(com.seuprojeto.copilot.ui.design.GestoMascoteHabilidade.PADRAO)
        val deslocamentoGestoY = when (gestoAtivoMascote) {
            com.seuprojeto.copilot.ui.design.GestoMascoteHabilidade.ASTRAL_LEVITATION,
            com.seuprojeto.copilot.ui.design.GestoMascoteHabilidade.ASCENSAO_OMEGA ->
                (sin(phase * 1.6f) * 12.0).toFloat()
            com.seuprojeto.copilot.ui.design.GestoMascoteHabilidade.OVERCLOCK_SURGE ->
                (sin(phase * 4.5f) * 4.0).toFloat()
            else -> 0f
        }
        val driftY = cos(phase * 0.83f) * swayY + abs(sin(phase * 1.7f)) * puloAtual + deslocamentoGestoY
        // Tamanho escolhido pelo usuario (slider continuo na aba Ajustes).
        val sizeFactor = CopilotSettings.fatorTamanhoMascote
        // Fase da vida: filhote cresce, adulto estabiliza, sabio ganha presença serena.
        val faseVida = runCatching {
            com.seuprojeto.copilot.domain.rpg.MascotLifeCycle.faseAtual(context)
        }.getOrDefault(com.seuprojeto.copilot.domain.rpg.FaseVida.ADULTO)
        val r = min(width, height) * 0.255f * factor * sizeFactor * faseVida.escala

        canvas.save()
        canvas.translate(driftX, driftY)
        // Inclinação + respiração (suave, sem reset)
        canvas.rotate(tiltAtual, cx, cy)
        val escX = (1f + esticaAtual) * squashX * breath
        val escY = (1f - esticaAtual * 0.55f) * squashY
        canvas.scale(escX, escY, cx, cy)

        // --- Atualizações de física para o renderer Next-Gen ---
        val pulsoAudio = if (bocaAteMs > agoraMs) 1.1f else 1.0f

        // Profundidade 3D sem camada duplicada; sombra real no chão.
        com.seuprojeto.copilot.ui.design.Engine3DLightingAndDepth.desenharSombraFlutuacao3D(canvas, cx, cy + r * 1.18f, r * 0.95f, phase)
        com.seuprojeto.copilot.ui.design.LevelEvolution3DVisualSystem.desenharEfeitosNivelTraseiros(context, canvas, cx, cy, r, expressao.tempo)

        // Mascote único: legado de corpo completo sempre desligado.
        val corpoCompletoAtivo = false
        if (corpoCompletoAtivo) {
            val escalaCorpo = (r / 42f).coerceIn(0.35f, 2.2f)
            runCatching { com.seuprojeto.copilot.ui.design.MascotArmorAndGearRenderer.desenharCamadaTraseira(context, canvas, cx, cy, r, expressao.tempo) }
            com.seuprojeto.copilot.ui.design.MultiBodyMascotRenderer.desenharCorpoCompleto(
                canvas = canvas,
                cx = cx,
                cy = cy,
                escala = escalaCorpo,
                tempoSegundos = expressao.tempo,
                ativoFalando = agoraMs < bocaAteMs || expressao.aceno > 0.25f,
                tipo = com.seuprojeto.copilot.ui.design.MultiBodyMascotRenderer.obterCorpoAtual(context),
                corPrimaria = paleta.olho,
                corSecundaria = paleta.corpoTopo
            )
            runCatching { com.seuprojeto.copilot.ui.design.MascotArmorAndGearRenderer.desenharCamadaFrontalEquipamentos(context, canvas, cx, cy, cy - r * 0.85f, r)
            com.seuprojeto.copilot.ui.design.MascotArmorAndGearRenderer.desenharEquipamentosNasMaosECorpo(context, canvas, cx, cy, r, expressao.tempo)
            com.seuprojeto.copilot.ui.design.LevelEvolution3DVisualSystem.desenharEfeitosNivelFrontais(context, canvas, cx, cy, cy - r * 0.85f, r, expressao.tempo) }
        } else {
            runCatching { com.seuprojeto.copilot.ui.design.MascotArmorAndGearRenderer.desenharCamadaTraseira(context, canvas, cx, cy, r, expressao.tempo) }
            // Braços genéricos removidos: evitam sobreposição por trás dos 12 corpos.
            // (NextGen/FX desenham apêndices próprios por tipo)

            // Inicializa o renderer Next-Gen (12 silhuetas distintas)
            NextGenSilhouetteRenderer.desenharNextGen(
                canvas = canvas,
                cx = cx,
                cy = cy,
                r = r,
                tipo = tipo,
                genero = genero,
                ultraSecret = CopilotCoreState.currentMode == CopilotMode.ULTRA_SECRET,
                fase = phase,
                olharX = expressao.olharX,
                olharY = expressao.olharY,
                pulsoAudio = pulsoAudio,
                palette = paleta,
                faseVida = faseVida
            )

            // Traje/roupa REAL por cima do corpo (mapeia o traje selecionado do app)
            com.seuprojeto.copilot.ui.design.OutfitAndArmorRenderer.desenharTrajeSobreCorpo(
                canvas = canvas,
                cx = cx,
                cy = cy,
                raio = r,
                traje = com.seuprojeto.copilot.ui.design.OutfitAndArmorRenderer.obterTrajeAtivo(context),
                corPaletaPrimaria = paleta.olho,
                corPaletaSecundaria = paleta.corpoTopo,
                faseRespiracao = phase
            )
            val fatorEquip = when (runCatching { tipo.name.uppercase() }.getOrDefault("")) {
                "FADA", "ALIEN" -> 0.82f
                "GATA", "NINJA" -> 0.90f
                "DRAGAO", "DEMONIO" -> 0.94f
                else -> 1f
            }
            runCatching { com.seuprojeto.copilot.ui.design.MascotArmorAndGearRenderer.desenharCamadaFrontalEquipamentos(context, canvas, cx, cy, cy - r * 0.85f, r, fatorEquip)
            com.seuprojeto.copilot.ui.design.MascotArmorAndGearRenderer.desenharEquipamentosNasMaosECorpo(context, canvas, cx, cy, r, expressao.tempo)
            com.seuprojeto.copilot.ui.design.LevelEvolution3DVisualSystem.desenharEfeitosNivelFrontais(context, canvas, cx, cy, cy - r * 0.85f, r, expressao.tempo) }

            // Armas & acrobacias ancoradas (mesmas coordenadas/fase do corpo).
            // A mão direita do Arsenal é a fonte de verdade: "Sem Arma" desequipa.
            val maoDirId = context.getSharedPreferences("copilot_prefs", Context.MODE_PRIVATE)
                .getString("gear_mao_dir_id", "ESPADA_PLASMA") ?: "ESPADA_PLASMA"
            val armaEfetiva = when (maoDirId) {
                "NONE" -> com.seuprojeto.copilot.ui.design.MascotWeaponsAndMovesFX.ArmaMascote.NENHUMA
                "CETRO_IA" -> com.seuprojeto.copilot.ui.design.MascotWeaponsAndMovesFX.ArmaMascote.CAJADO_QUANTICO
                "ESPADA_PLASMA" -> com.seuprojeto.copilot.ui.design.MascotWeaponsAndMovesFX.ArmaMascote.LAMINA_PLASMA
                else -> armaEquipada
            }
            com.seuprojeto.copilot.ui.design.MascotWeaponsAndMovesFX.desenharArmaEMovimento(
                canvas, cx, cy, r, armaEfetiva, movimentoAtual, progressoMovimentoAtual(), phase
            )
        }

        // Ação cotidiana ancorada (mesmas coordenadas/fase do corpo — acompanha o mascote)
        // Ação cotidiana ancorada (mesmas coordenadas/fase do corpo - acompanha o mascote)
        com.seuprojeto.copilot.ui.design.DailyLifeActionsFX.desenharAcaoCotidiana(
            canvas, cx, cy, r, acaoCotidianaAtual, phase
        )
        // O renderer Next-Gen já desenha a silhueta, rosto, acessórios e lip-sync.
        // Os elementos a seguir são mantidos para compatidade retro ou podem ser removidos
        // em uma versão clean v2.0. Desenhamos a aura simplificada por cima.
        
        // (Aura circular externa removida: contorno 100% limpo, sem bolha atrás do corpo)

        // (Anéis de energia na base removidos: sem círculos/ovais em volta ou embaixo do mascote)

        // (Ponto de reflexo viajando no anel removido: era outro ponto solto ciano.)

        // (Órbita de partículas 5D removida: pequenos pontos ciano flutuando
        // perto do mascote confundiam como "ponto solto de status".)

        // Brilho especular 4D: reflexo deslizante no rosto (shader em cache)
        val specAlpha = (90 + sin(phase * 0.7f + 1.2f) * 45).toInt().coerceIn(40, 135)
        val specKey = "$cx|$cy|$r"
        if (brilhoShader == null || brilhoShaderKey != specKey) {
            brilhoShader = RadialGradient(
                cx - r * 0.28f, cy - r * 0.42f, r * 0.55f,
                intArrayOf(Color.WHITE, Color.TRANSPARENT),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
            brilhoShaderKey = specKey
        }
        if (!corpoCompletoAtivo) {
            specPaint.shader = brilhoShader
            specPaint.alpha = specAlpha
            canvas.drawCircle(cx, cy - r * 0.42f, r * 0.55f, specPaint)
            specPaint.shader = null
        }

        // Efeito visual exclusivo do gesto ativo da Árvore RPG (aura/escudo/raios).
        runCatching {
            com.seuprojeto.copilot.ui.design.RpgSkillTreeAndGestureSyncEngine.renderizarEfeitoGestoNoMascote(
                context = context,
                canvas = canvas,
                cx = cx,
                cy = cy,
                raioCorpo = r,
                faseDeg = Math.toDegrees(phase.toDouble()).toFloat()
            )
        }

        canvas.restore()
    }

    // =====================================================================
    // BRAÇOS VIVOS: balançam sozinhos e comemoram quando o humano toca
    // =====================================================================
    private fun desenharBracos(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        // Braços genéricos apenas para tipos humanoides compatíveis.
        // Tipos com geometria própria usam silhueta exclusiva para evitar "corpo por trás".
        val tipoNome = runCatching { tipo.name.uppercase() }.getOrDefault("")
        val humanoideCompativel = tipoNome in setOf(
            "ROBO", "ASTRONAUTA", "NINJA", "SAMURAI", "CIBORGUE", "MAGO"
        )
        if (!humanoideCompativel) return

        val ombroY = cy + r * 0.02f
        val ombroDX = r * 0.66f
        val comprimento = r * 0.86f
        val largura = r * 0.20f

        // Aceno suavizado (0 = parado, 1 = braço levantado comemorando)
        val aceno = expressao.aceno.coerceIn(0f, 1f)
        // Balanço natural do corpo parado
        val idle = sin(phase * 0.9f) * 5f

        bracoPaint.strokeWidth = largura
        bracoPaint.color = paleta.corpoBase
        bracoPaint.strokeCap = Paint.Cap.ROUND

        // Braço esquerdo (do ponto de vista da tela)
        val anguloEsq = 18f + idle + aceno * 42f
        desenharBraco(canvas, cx - ombroDX, ombroY, comprimento, anguloEsq, -1f)
        // Braço direito: levanta e treme quando acena
        val tremida = sin(expressao.tempo * 17f) * 11f * aceno
        val anguloDir = 18f - idle + aceno * (150f + tremida)
        desenharBraco(canvas, cx + ombroDX, ombroY, comprimento, anguloDir, 1f)
    }

    /** ângulo em graus medido a partir da vertical (0 = braço caído). */
    private fun desenharBraco(
        canvas: Canvas,
        ombroX: Float,
        ombroY: Float,
        comprimento: Float,
        anguloGraus: Float,
        lado: Float
    ) {
        val rad = Math.toRadians(anguloGraus.toDouble())
        val maoX = ombroX + (sin(rad) * comprimento * lado).toFloat()
        val maoY = ombroY + (cos(rad) * comprimento).toFloat()

        canvas.drawLine(ombroX, ombroY, maoX, maoY, bracoPaint)
        maoPaint.color = paleta.corpoTopo
        canvas.drawCircle(maoX, maoY, bracoPaint.strokeWidth * 0.56f, maoPaint)
        maoPaint.color = withAlpha(paleta.contorno, 160)
        maoPaint.style = Paint.Style.STROKE
        maoPaint.strokeWidth = (bracoPaint.strokeWidth * 0.14f).coerceAtLeast(1f)
        canvas.drawCircle(maoX, maoY, bracoPaint.strokeWidth * 0.56f, maoPaint)
        maoPaint.style = Paint.Style.FILL
    }

    /**
     * Cantos unificados (0=sup-esq, 1=sup-dir, 2=inf-esq, 3=inf-dir):
     * sempre mostra o TOPO do rosto (olhos) colado na borda — sem modos diferentes,
     * sem duplicidade e sem aparência "de cabeça cortada ao contrário".
     */
    private fun drawMinimalFace(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val hr = min(w, h) * 0.60f
        val faseVida = runCatching {
            com.seuprojeto.copilot.domain.rpg.MascotLifeCycle.faseAtual(context)
        }.getOrDefault(com.seuprojeto.copilot.domain.rpg.FaseVida.ADULTO)
        val r = (hr / 0.62f) * faseVida.escala
        val fx = if (minimalCorner == 1 || minimalCorner == 3) w - hr * 0.38f else hr * 0.38f
        val headY = h * 0.42f
        val cy = headY + r * 0.42f
        canvas.save()
        // Recorte único para os 4 cantos: preserva os olhos e corta só o corpo.
        canvas.clipRect(0f, 0f, w, (h * 0.82f).coerceAtMost(h))

        val key = "$w|$h|$fx|$headY"
        if (haloShader == null || haloShaderKey != key) {
            haloShader = RadialGradient(
                fx, headY, hr * 1.15f,
                intArrayOf(Color.parseColor("#DD141B2E"), Color.TRANSPARENT),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
            haloShaderKey = key
        }
        haloPaint.shader = haloShader
        canvas.drawCircle(fx, headY, hr * 1.15f, haloPaint)

        MascoteArte.desenhar(
            canvas, fx, cy, r,
            tipo, genero, olhosFechados, humor, paleta,
            1f + sin(phase) * 0.02f,
            phase,
            pose.rotation.y,
            tipoSilhuetaIdx,
            expressao
        )
        canvas.restore()
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        (color and 0x00FFFFFF) or ((alpha.coerceIn(0, 255)) shl 24)

    private fun atualizarRadarCacheSeNecessario(agoraMs: Long) {
        if (minimalMode) return
        val eco = runCatching { AdaptiveBatteryGovernor.isEcoModeEnabled(context) }.getOrDefault(false)
        val intervalo = if (eco) 7000L else 4000L
        if (agoraMs - lastRadarScanMs < intervalo) return
        lastRadarScanMs = agoraMs
        cachedRadarPings = try {
            MascotWorldSystem.scanRadar(context, maxItems = 10)
        } catch (_: Exception) {
            cachedRadarPings
        }
    }

    companion object {
        private val PALETA_NORMAL = MascoteArte.PALETAS[0]
        private val PALETA_ULTRA = MascoteArte.PALETAS[2]
    }
}
