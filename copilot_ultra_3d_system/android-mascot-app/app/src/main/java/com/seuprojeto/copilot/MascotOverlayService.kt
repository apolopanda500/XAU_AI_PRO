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

import com.seuprojeto.copilot.ui.design.MascotCornerAnchorController

import com.seuprojeto.copilot.R

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.app.NotificationCompat
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import io.github.sceneview.SceneView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import com.seuprojeto.copilot.automation.engine.AlwaysOnlineLiveEngine
import com.seuprojeto.copilot.automation.engine.LiveCloudStatus
import com.seuprojeto.copilot.automation.engine.UnifiedEcosystemRouter
import com.seuprojeto.copilot.automation.engine.LivingCompanionCycle
import com.seuprojeto.copilot.automation.engine.LocalOfflineLlmRunner
import com.seuprojeto.copilot.automation.engine.RealActionAndThoughtEngine
import com.seuprojeto.copilot.automation.engine.SmartWorkModesEngine
import com.seuprojeto.copilot.automation.engine.AutoAppModeMatcher
import com.seuprojeto.copilot.domain.rpg.MasterProgressionSystem
import java.io.IOException
import java.util.regex.Pattern

class MascotOverlayService : Service() {

    // Lifecycle artificial para o sceneview renderizar dentro de um Service (sem Activity)
    private object ServiceLifecycleOwner : androidx.lifecycle.LifecycleOwner {
        private val registry = androidx.lifecycle.LifecycleRegistry(this).apply {
            currentState = androidx.lifecycle.Lifecycle.State.RESUMED
        }
        override val lifecycle: androidx.lifecycle.Lifecycle
            get() = registry
    }

    companion object {
        var instance: MascotOverlayService? = null

        /** Redesenha imediatamente o mascote flutuante ao trocar Corpo/Classe/Emblema. */
        fun atualizarAparenciaAoVivo() {
            instance?.let { srv ->
                try { android.os.Handler(android.os.Looper.getMainLooper()).post {
                    try { if (srv::avatarView.isInitialized) { srv.avatarView.aplicarAparenciaSalva(); srv.avatarView.invalidate() } } catch (_: Exception) {}
                    try { srv.rootContainer.invalidate() } catch (_: Exception) {}
                } } catch (_: Exception) {}
            }
        }
        const val ACTION_STOP = "com.seuprojeto.copilot.ACTION_STOP"
        const val ACTION_SPEAK = "com.seuprojeto.copilot.ACTION_SPEAK"
        const val ACTION_OPEN = "com.seuprojeto.copilot.ACTION_OPEN"
        // Interruptor compartilhado (importado do mascote-copilot): watchdog desarmavel.
        @Volatile var watchdogArmed: Boolean = true
        fun disarmWatchdog() { watchdogArmed = false }
        fun armWatchdog() { watchdogArmed = true }

        /** True enquanto a Activity principal está visível (notificação fixa suprimida). */
        @Volatile private var appEmPrimeiroPlano: Boolean = false
        @Volatile private var notificacaoFgsAtiva: Boolean = false

        /** Envia uma ordem real pelo mesmo canal de nuvem do comando de voz. */
        fun enviarOrdemReal(payload: String, context: Context? = null) {
            val svc = instance
            val ctx: Context? = context ?: svc
            if (svc != null && !CopilotSettings.autoInteligencia) {
                // Modo local: enviarParaNuvem retorna antes do HTTP, entao a ordem nao sai do aparelho.
                ctx?.let {
                    com.seuprojeto.copilot.automation.engine.UltimaOrdemRegistro.registrar(
                        it, payload, com.seuprojeto.copilot.automation.engine.UltimaOrdemRegistro.STATUS_LOCAL
                    )
                }
                svc.enviarParaNuvem(payload, false)
                return
            }
            if (svc == null) {
                // Sem servico ativo a ordem nao sai do aparelho: registra a tentativa para /ordem.
                ctx?.let {
                    com.seuprojeto.copilot.automation.engine.UltimaOrdemRegistro.registrar(
                        it,
                        payload,
                        com.seuprojeto.copilot.automation.engine.UltimaOrdemRegistro.STATUS_FALHOU
                    )
                }
                return
            }
            com.seuprojeto.copilot.automation.engine.UltimaOrdemRegistro.registrar(
                svc,
                payload,
                com.seuprojeto.copilot.automation.engine.UltimaOrdemRegistro.STATUS_ENVIADO
            )
            svc.enviarParaNuvem(payload, false)
        }

        /** Remove a notificação fixa da bandeja sem matar o foreground service (app em primeiro plano). */
        /** Consulta segura: app em primeiro plano (pílula em overlay só deve aparecer em background). */
        fun isAppEmPrimeiroPlano(): Boolean = appEmPrimeiroPlano

        fun ocultarNotificacaoFixa() {
            val svc = instance ?: return
            appEmPrimeiroPlano = true
            try { svc.stopForeground(STOP_FOREGROUND_DETACH) } catch (_: Exception) {}
            try { com.seuprojeto.copilot.automation.engine.RealtimeNotificationCommandCenter.suprimirNotificacaoFixa(svc) } catch (_: Exception) {}
            try {
                val nm = svc.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
                nm.cancel(1001)
            } catch (_: Exception) {}
        }

        /** Reanexa a notificação mínima ao voltar para segundo plano (exigência do Android). */
        fun restaurarNotificacaoFixa() {
            val svc = instance ?: return
            appEmPrimeiroPlano = false
            try { com.seuprojeto.copilot.automation.engine.RealtimeNotificationCommandCenter.reativarNotificacaoFixa(svc) } catch (_: Exception) {}
            try { svc.startImmortalNotification(); notificacaoFgsAtiva = true } catch (_: Exception) {}
        }
    }

    private lateinit var wm: WindowManager
    private lateinit var params: WindowManager.LayoutParams
    private lateinit var rootContainer: LinearLayout
    private var rootContainerView: android.view.View? = null
    private lateinit var corpoContainer: FrameLayout
    private lateinit var avatarView: MascotAvatarView
    private var wifiLock: WifiManager.WifiLock? = null
    private val sharedHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(12, java.util.concurrent.TimeUnit.SECONDS)
            .build()
    }
    private var minimized = false
    private var resting = false
    private var beforeMinWidth = 260
    private var beforeMinHeight = 340
    private var beforeMinX = 80
    private var beforeMinY = 260
    private lateinit var visualEngine: MascotVisualEngine
    private var cicloVital: com.seuprojeto.copilot.automation.engine.LivingCompanionCycle? = null
    private var autonomiaLoop: com.seuprojeto.copilot.automation.engine.LiveMascotAutonomyLoop? = null
    private var realEngine: RealActionAndThoughtEngine? = null
    private var bolhaAtual: MascotBubbleView? = null
    private var miniInputView: android.view.View? = null
    private var miniInputParams: WindowManager.LayoutParams? = null
    // Container UNIFICADO (LinearLayout vertical): nuvem em cima, mascote embaixo,
    // irmãos na MESMA janela — o Android mantém colados sem recalcular x/y da bolha.
    private var baseWinW = 0
    private var baseWinH = 0
    private var bolhaAlturaAtual = 0
    private var bolhaLarguraAdicional = 0
    // Geometria EXATA antes da expansão do balão: restaura sem acumular desvio no canto.
    private var bolhaSavedX = 0
    private var bolhaSavedY = 0
    private var bolhaSavedWidth = 0
    private var bolhaSavedHeight = 0
    private lateinit var interactionController: MascotInteractionController
    private lateinit var presenceController: MascotPresenceController
    private lateinit var audioEngine: SmartAudioCopilotEngine
    private lateinit var hudView: MascotReactionHudView
    private lateinit var memoryDb: NeuralMemoryDatabase
    private var skeletalAnimator: MascotSkeletalAnimator? = null
    // Animacoes de "voo" ate um alvo (usadas pela IA). Ficam em campos para poder
    // CANCELAR quando o humano pega o mascote com o dedo.
    private var flightXAnim: SpringAnimation? = null
    private var flightYAnim: SpringAnimation? = null
    private var aoChegarVoo: (() -> Unit)? = null
    private var currentTargetFps: Float = 60f
    private var motionController: SmoothMascotMotionController? = null

    // Cache do ultimo pulso online/vivo (para LiveTelemetryCard/HUD)
    @Volatile var telemetryStatusCache: LiveCloudStatus? = null
    private var alwaysOnline: AlwaysOnlineLiveEngine? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Garantia extra: se o sistema reiniciou o serviço via startForegroundService,
        // precisamos estar em foreground imediatamente.
        if (!notificacaoFgsAtiva) {
            try { startImmortalNotification() } catch (_: Throwable) {}
        }
        if (intent?.action == ACTION_STOP) {
            // "Parar" precisa valer para os autômatos, não só para a janela.
            try {
                com.seuprojeto.copilot.automation.engine.CopilotMasterStopController
                    .pararCopilotCompletamente(this, false)
            } catch (_: Exception) {}
            AutoRevive.marcarDesejado(this, false)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onCreate() {
        super.onCreate()
        // CRÍTICO (API 26+/34): quando iniciado via startForegroundService(), o
        // startForeground() PRECISA acontecer dentro de ~5s. Fazemos isso ANTES de
        // qualquer init pesado para evitar ForegroundServiceDidNotStartInTimeException.
        startImmortalNotification()
        try { com.seuprojeto.copilot.automation.engine.LivingEcosystem247Daemon.iniciarEcossistema247(applicationContext) } catch (_: Exception) {}
        RealTimeSelfHealing.installGlobalCrashShield(this)
        instance = this
        try { com.seuprojeto.copilot.configuracoes.AutoBootstrapConfig.aplicarTudoAutomaticamente(this) } catch (_: Exception) {}
        try { com.seuprojeto.copilot.automation.engine.NotificationAndBatteryOptimizer.inicializar(this) } catch (_: Exception) {}
        com.seuprojeto.copilot.automation.engine.UnifiedEcosystemRouter.onAcionarVozViaNotificacao = {
            try { if (::audioEngine.isInitialized) { audioEngine.aplicarPersona(); audioEngine.liberarParaEscutaManual(); audioEngine.listenOnceManual() } } catch (_: Exception) {}
        }
        com.seuprojeto.copilot.automation.engine.NotificationAndBatteryOptimizer.onEstadoEconomiaAlterado = { ativo ->
            try { setTargetFps(if (ativo) 30f else 60f) } catch (_: Exception) {}
            try { motionController?.setEconomiaAtiva(ativo) } catch (_: Exception) {}
        }
        // Pilula Dinamica flutuante removida por solicitacao: limpa qualquer residuo.
        try { com.seuprojeto.copilot.ui.design.DynamicIslandPillHudOverlay.removerDynamicPill(this) } catch (_: Exception) {}
        DynamicEndpointManager.syncFromCloud(this)
        // 24/7: se o Android matar o serviço, o alarme revive. Dia vira às 00:00 de SP.
        AutoRevive.marcarDesejado(this, true)
        MissionEngine.resetarDiaSePreciso(this)
        LivingMemory.garantirDigestDiario(this)
        // Ciclo de vida: avalia a fase (filhote → sábio) e renova no fim, sem apagar progresso.
        runCatching { com.seuprojeto.copilot.domain.rpg.MascotLifeCycle.atualizar(this) }

        wm = getSystemService(WINDOW_SERVICE) as WindowManager

        // Descobre a maior taxa de atualizacao suportada pela tela (ate 120Hz)
        val maxRefreshRate = discoverMaxRefreshRate()

        // Janela minima: envolve so a silhueta do corpo do mascote.
        // Pass-through por padrao: o dedo do humano vai para o app de baixo.
        // So ligamos a captura se "Mascote intercepta toques" for ativado.
        params = WindowManager.LayoutParams(
            150,
            195,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            // Spawn no canto inferior direito para não cobrir a aba/telas centrais
            val margin = (10 * resources.displayMetrics.density).toInt()
            x = (realScreenWidth() - 150 - margin).coerceAtLeast(0)
            y = (realScreenHeight() - 195 - margin).coerceAtLeast(0)
            // Desbloqueia 120 FPS reais (ou o maximo da tela)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            preferredRefreshRate = maxRefreshRate
            }
        }

        // Tamanho base do mascote (mantém o desenho idêntico ao da janela anterior)
        baseWinW = params.width
        baseWinH = params.height

        // Container ÚNICO da janela: LinearLayout vertical com a NUVEM no topo e o
        // MASCOTE logo abaixo. Irmãos na mesma janela => movem juntos no mesmo frame,
        // sem calcular x/y separados nem gravity conflitante.
        rootContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            isClickable = false
            isFocusable = false
            clipChildren = false
            clipToPadding = false
        }
        rootContainer.setBackgroundColor(Color.TRANSPARENT)

        // Corpo: FrameLayout mantém avatar + HUD de partículas sobrepostos.
        corpoContainer = FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(baseWinW, baseWinH).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            }
        }
        avatarView = MascotAvatarView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        corpoContainer.addView(avatarView)

        // Banco de memoria local (SQLite) + HUD de particulas de energia
        memoryDb = NeuralMemoryDatabase(this)
        hudView = MascotReactionHudView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        corpoContainer.addView(hudView)
        rootContainer.addView(corpoContainer)

        // Detecção automática de apps por modo (zero configuração manual)
        try {
            AutoAppModeMatcher.sincronizarAppsAutomaticamente(applicationContext)
        } catch (_: Exception) {}

        visualEngine = MascotVisualEngine(this, corpoContainer, avatarView) { expandWindowForEmoji() }

        // Ciclo vital 24h: acorda/trabalha/descansa/dorme, clima+mercado em tempo real.
        // Toda animação cotidiana fica ancorada ao corpo do avatar (DailyLifeActionsFX).
        try {
            cicloVital = LivingCompanionCycle(
                context = this,
                onAtualizarVisualAncorado = { _, acao ->
                    if (::avatarView.isInitialized) avatarView.acaoCotidianaAtual = acao
                },
                onNotificarDono = { mensagem, falarVoz ->
                    try { showBubble(mensagem) } catch (_: Exception) {}
                    if (falarVoz) try { audioEngine.speak(mensagem) } catch (_: Exception) {}
                }
            ).also {
                it.iniciarCicloVital24h(urlHub = com.seuprojeto.copilot.automation.engine.UnifiedEcosystemRouter.URL_HUB_PRODUCAO)
            }
        } catch (_: Exception) {}

        // Motor Real (Anti-Repetição + Ações Reais): só pensa/executa sobre fatos reais
        try {
            val mirror = com.seuprojeto.copilot.data.memory.HumanMirroringEngine(this)
            val llm = LocalOfflineLlmRunner(this)
            realEngine = RealActionAndThoughtEngine(
                context = this,
                humanMirror = mirror,
                consultarIaReal = { prompt, ctx ->
                    com.seuprojeto.copilot.automation.engine.SmartConnectivityBrain
                        .consultarComPrioridadeOnline(
                            context = this@MascotOverlayService,
                            prompt = prompt,
                            contextoSistema = ctx,
                            executarOfflineQuandoPreciso = { p, c ->
                                runCatching { llm.gerarRespostaOffline("$p\nContexto: $c", "") }.getOrElse { "" }
                            }
                        )
                },
                onExecutarMovimentoUnico = { movimento, acao ->
                    if (::avatarView.isInitialized) {
                        avatarView.dispararMovimento(movimento)
                        avatarView.acaoCotidianaAtual = acao
                    }
                },
                onExibirPensamentoReal = { texto, falar ->
                    try {
                        if (!CopilotCoreState.isSystemPaused) {
                            showBubble(texto)
                            if (falar && ::audioEngine.isInitialized) audioEngine.speak(texto)
                        }
                    } catch (_: Exception) {}
                }
            ).also {
                it.iniciarOperacaoRealTempoReal(
                    obterModoAtual = { SmartWorkModesEngine.modoAtivo.id },
                    obterTextoTelaAtual = {
                        ScreenEventLog.snapshot().take(3).joinToString(" | ") { ev -> ev.detalhe.take(90) }
                    }
                )
            }
        } catch (_: Exception) {}

        // Motor de audio unificado: wake-word + TTS anti-eco + convivencia com outros apps
        audioEngine = SmartAudioCopilotEngine(this) { comandoLimpo ->
            val cmd = comandoLimpo.trim()
            val roteamentoAgente = cmd.startsWith("/") || cmd.contains("git", true) || cmd.contains("commit", true) ||
                cmd.contains("push", true) || cmd.contains("arquivo", true) || cmd.contains("código", true) ||
                cmd.contains("codigo", true) || cmd.contains("workspace", true) || cmd.contains("/models", true)
            if (roteamentoAgente) {
                showBubble("🤖 Agente: processando...")
                serviceScope.launch {
                    try {
                        val agente = com.seuprojeto.copilot.automation.engine.CopilotProAgentCore(this@MascotOverlayService)
                        val resp = agente.processarEntradaUnificada(cmd) { badge, titulo, detalhe ->
                            try { com.seuprojeto.copilot.data.memory.CentralEventHub.registrar(com.seuprojeto.copilot.data.memory.CategoriaEvento.IA_VOZ, "[$badge] $titulo", detalhe) } catch (_: Exception) {}
                        }
                        val fala = resp.take(280).ifBlank { "Concluído." }
                        try { showBubble(fala.take(140)) } catch (_: Exception) {}
                        try { audioEngine.speak(fala) } catch (_: Exception) {}
                    } catch (e: Exception) {
                        try { showBubble("Erro no agente: ${e.message.orEmpty().take(80)}") } catch (_: Exception) {}
                    }
                }
            } else {
                WakeCommandDispatcher.dispatch(
                    context = this,
                    comando = comandoLimpo,
                    voiceEngine = audioEngine,
                    onSendToCloud = { cmd2: String, visao: Boolean -> enviarParaNuvem(cmd2, visao) }
                )
            }
        }
        audioEngine.onSpeakingStateChanged = { falando -> setTalkingState(falando) }
        audioEngine.onWakeWordDetected = { onWakeWordAlert() }
        // Modo manual: microfone NUNCA abre sozinho — somente no duplo toque no mascote.
        CopilotSettings.wakeWordAtivo = false
        audioEngine.stopWakeWord()

        presenceController = MascotPresenceController(
            windowManager = wm,
            rootContainer = rootContainer,
            params = params,
            screenWidthProvider = { realScreenWidth() },
            baseScaleProvider = { visualEngine.baseScale },
            onMoverSuave = { x, y -> motionController?.moverPara(x, y) }
        )

        // WifiLock suave: impede o Android de desligar o radio Wi-Fi durante o sono
        // profundo enquanto o motor Always-Online mantem a ponte viva com a nuvem.
        try {
            val wifiManager = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            @Suppress("DEPRECATION")
            wifiLock = wifiManager?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "CopilotUltra:AlwaysOnlineLock")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (_: Exception) { /* sem wifi/permissions: o heartbeat segue mesmo assim */ }

        // Motor ALWAYS-ONLINE: pulso continuo a cada 10s com a nuvem (heartbeat +
        // telemetria real + fila de comandos da ponte MT5). Reconecta automaticamente
        // quando a rede oscila (NetworkCallback + loop tolerante a falhas).
        try {
            UnifiedEcosystemRouter.onNotificarMascoteUi = { mensagem, falar ->
                try { showBubble(mensagem) } catch (_: Exception) {}
                if (falar) try { audioEngine.speak(mensagem) } catch (_: Exception) {}
            }
            alwaysOnline = AlwaysOnlineLiveEngine(
                context = applicationContext,
                urlHubNuvem = UnifiedEcosystemRouter.URL_HUB_PRODUCAO,
                onStatusAlterado = { status ->
                    telemetryStatusCache = status
                    if (status.hubNuvemAtivo) try {
                        UnifiedEcosystemRouter.verificarMensagensDeOutrosPilotos(applicationContext)
                    } catch (_: Exception) {}
                },
                onComandoRemotoRecebido = { comando, payload ->
                    try { com.seuprojeto.copilot.data.memory.CentralEventHub.registrar(
                        com.seuprojeto.copilot.data.memory.CategoriaEvento.MERCADO_MT5,
                        "Comando remoto: ${comando.uppercase().trim()}",
                        payload
                    ) } catch (_: Exception) {}
                    val cmd = comando.uppercase().trim()
                    when (cmd) {
                        "FALAR" -> {
                            try { showBubble("🎙️ $payload") } catch (_: Exception) {}
                            try { audioEngine.speak(payload) } catch (_: Exception) {}
                        }
                        "ALERTA" -> {
                            try { showBubble("🚨 ALERTA: $payload") } catch (_: Exception) {}
                            try { visualEngine.spawnEmojiReaction("⚡") } catch (_: Exception) {}
                            try { audioEngine.speak("Atenção: $payload") } catch (_: Exception) {}
                        }
                        "MODO" -> {
                            // Troca de modo remota não liga automação por conta própria.
                            if (CopilotInteractionGuard.podeAgirNaTela(applicationContext)) {
                                val alvo = ModoTrabalho.porId(payload.trim().lowercase())
                                ModosTrabalho.setModo(applicationContext, alvo)
                                val aviso = "Modo alterado remotamente para ${alvo.rotulo}."
                                try { showBubble("⚙️ $aviso") } catch (_: Exception) {}
                                try { audioEngine.speak(aviso) } catch (_: Exception) {}
                            } else {
                                android.util.Log.d("CLOUD_ACTION", "MODO remoto ignorado: sem consentimento")
                            }
                        }
                        "RADAR" -> {
                            val sinais = try { MascotWorldSystem.scanRadar(applicationContext) } catch (_: Exception) { emptyList() }
                            val resumo = if (sinais.isEmpty()) {
                                "Radar limpo. Nenhum alerta critico no momento."
                            } else {
                                "Radar detectou ${sinais.size} sinais ativos. Principal: ${sinais.first().label} — ${sinais.first().detail}."
                            }
                            try { showBubble("📡 $resumo") } catch (_: Exception) {}
                            try { audioEngine.speak(resumo) } catch (_: Exception) {}
                            try { UnifiedEcosystemRouter.registrarEventoRealEAtualizarTudo(applicationContext, MasterProgressionSystem.EventoReal.VARREDURA_RADAR, "Varredura remota") } catch (_: Exception) {}
                        }
                        else -> {
                            try { showBubble("📩 $payload") } catch (_: Exception) {}
                        }
                    }
                }
            )
            alwaysOnline?.iniciarModoSempreOnline {
                UnifiedEcosystemRouter.gerarPayloadTelemetriaReal(
                    applicationContext,
                    ModosTrabalho.modoAtual(applicationContext).id
                )
            }
        } catch (_: Exception) {
            // Falha silenciosa: o servico de mascote continua funcionando offline-first
        }

        // Controlador de movimento suave (~60 FPS via Choreographer): aceleracao
        // amortecida exponencial + micro-flutuação orgânica (respiração/passarela).
        motionController = SmoothMascotMotionController(wm, rootContainer, params).apply {
            // Limites reais da tela: acompanham rotação mesmo quando displayMetrics é stale.
            screenBoundsProvider = { realScreenWidth() to realScreenHeight() }
            isDockedProvider = {
                try { presenceController.currentState == PresenceState.DOCKED_SENTINEL } catch (_: Exception) { false }
            }
            onAnchorRequested = {
                try {
                    MascotCornerAnchorController.ancorarNoCanto(
                        this@MascotOverlayService, wm, rootContainer, params,
                        larguraBase = baseWinW, alturaBase = baseWinH
                    )
                } catch (_: Exception) {}
            }
            onChegou = {
                onChegadaAoDestino()
                aoChegarVoo?.invoke()
                aoChegarVoo = null
                setTargetFps(if (com.seuprojeto.copilot.automation.engine.NotificationAndBatteryOptimizer.modoEconomiaAtivo) 30f else 60f)
            }
        }
        motionController?.iniciar()
        try { motionController?.setEconomiaAtiva(com.seuprojeto.copilot.automation.engine.NotificationAndBatteryOptimizer.modoEconomiaAtivo) } catch (_: Exception) {}
        try { setTargetFps(if (com.seuprojeto.copilot.automation.engine.NotificationAndBatteryOptimizer.modoEconomiaAtivo) 30f else 60f) } catch (_: Exception) {}

        interactionController = MascotInteractionController(
            context = this,
            windowManager = wm,
            rootContainer = rootContainer,
            params = params,
            visualEngine = visualEngine,
            presenceController = presenceController,
            onMicAtivado = {
                try {
                    if (resting) wakeFromRest()
                    if (!CopilotSettings.vozAtiva) {
                        showBubble("Microfone desligado. Ative em Ajustes > Voz.")
                    } else {
                        audioEngine.aplicarPersona()
                        audioEngine.liberarParaEscutaManual()
                        audioEngine.listenOnceManual()
                        showBubble(if (audioEngine.isCurrentlyListening) "Ouvindo... fale agora." else "Microfone ocupado. Tente de novo.")
                    }
                } catch (_: Exception) { showBubble("Nao foi possivel abrir o microfone.") }
            },
            onAnnounceStatus = { mostrarStatusEmBolha() },
            onGrab = {
                cancelFlight()
                motionController?.arrastandoPeloUsuario = true
                if (resting) wakeFromRest()
            },
            onRelease = {
                motionController?.arrastandoPeloUsuario = false
                motionController?.sincronizarPosicaoAposArraste(params.x, params.y)
            },
            onToggleRestCorner = { if (resting) wakeFromRest() else restInCorner() },
            isResting = { resting },
            onSingleTap = {
                try { if (resting) wakeFromRest() } catch (_: Exception) {}
                try { mostrarMiniTecladoComando() } catch (_: Exception) { showBubble("Nao foi possivel abrir o teclado.") }
            },
            onSnapToCorner = {
                try {
                    MascotCornerAnchorController.ancorarNoCantoMaisProximo(
                        this@MascotOverlayService, wm, rootContainer, params,
                        larguraBase = baseWinW, alturaBase = baseWinH
                    )
                    motionController?.sincronizarPosicaoAposArraste(params.x, params.y)
                } catch (_: Exception) {}
            }
        )

        interactionController.attachToView()
        try { CopilotSettings.mascoteInterceptaToques = true } catch (_: Exception) {}
        try { aplicarPoliticaToques() } catch (_: Exception) {}

        // Carrega a skin inicial do modo Normal
        CoroutineScope(Dispatchers.Main).launch {
            visualEngine.applySkin(
                MascotRpgEngine.getCurrentSkin(applicationContext, CopilotCoreState.currentMode)
            ) {
                visualEngine.activeNode?.let {
                    skeletalAnimator = MascotSkeletalAnimator(it)
                    presenceController.startOrganicIdleLife(it)
                }
            }
        }

        anexarViewUnicaNoWindowManager(rootContainer, params)

        // Mascote parado/discreto no canto; desperta ao ser acionado. Nunca esconde acoes nem sai da tela.
        try {
            val sw = realScreenWidth(); val sh = realScreenHeight()
            com.seuprojeto.copilot.ui.design.MascotCornerAnchorController.ancorarNoCanto(
                this@MascotOverlayService, wm, rootContainer, params,
                larguraBase = baseWinW, alturaBase = baseWinH
            )
            // A vitrine 3D da Arena já exibe o corpo: não duplica o mascote flutuante.
            val naArenaInicial = try { com.seuprojeto.copilot.MainActivity.estaNaAbaArena() } catch (_: Exception) { false }
            rootContainer.visibility = if (naArenaInicial) android.view.View.GONE else android.view.View.VISIBLE
            android.util.Log.i("MascotAba", "inicial visivel=${!naArenaInicial}")
            motionController?.sincronizarLimites(sw, sh)
        } catch (_: Exception) {}

        // Modo livre por padrão: mascote fantasma (não atrapalha toques)
        atualizarModoLivre()

        // Relogio de presenca humana: depois de N minutos sem ninguem tocar no
        // celular, o mascote passeia sozinho pela tela e comenta o ambiente.
        CopilotSettings.init(this)
        HumanIdleWatcher.configure(packageName)
        // Modo Ultra removido: o app sempre sobe em modo único (NORMAL).
        CopilotCoreState.currentMode = CopilotMode.NORMAL
        CopilotSettings.modoUltra = false
        audioEngine.aplicarPersona()
        iniciarPasseioOcioso()
        agendarEmojiPensamento()
        iniciarWatchdog()
    }

    // =====================================================================
    // PASSEIO LIVRE QUANDO O HUMANO SOME (>= 10 min sem toque)
    // =====================================================================

    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceJob = kotlinx.coroutines.SupervisorJob()
    private val serviceScope = kotlinx.coroutines.CoroutineScope(serviceJob + kotlinx.coroutines.Dispatchers.IO)
    private val passeioHandler = Handler(Looper.getMainLooper())
    private var passeioRunnable: Runnable? = null
    private var ultimaFalaOciosaMs = 0L
    private var caminhando = false

    // Watchdog interno (flag compartilhada watchdogArmed): monitora saúde do serviço
    private val watchdogHandler = Handler(Looper.getMainLooper())
    private var watchdogRunnable: Runnable? = null

    private fun iniciarPasseioOcioso() {
        // DESATIVADO autonomous roaming: mascote parado/discreto no canto; so reancora. Nunca cruza a tela sozinho.
        pararPasseioOcioso()
        if (minimized) return
        try {
            if (!CopilotCoreState.isSystemPaused && !minimized) {
                MascotCornerAnchorController.ancorarNoCanto(
                    this, wm, rootContainer, params,
                    larguraBase = baseWinW, alturaBase = baseWinH
                )
            }
        } catch (_: Exception) {}
    }

    private fun pararPasseioOcioso() {
        passeioRunnable?.let { passeioHandler.removeCallbacks(it) }
        passeioRunnable = null
    }

    /** Move a janela para um ponto aleatorio VALIDO da tela inteira (deslize suave via Choreographer). */
    private fun darUmPasseio() {
        if (minimized) return // rosto escondido não passeia
        if (caminhando) return
        caminhando = true
        val largura = realScreenWidth()
        val altura = realScreenHeight()
        val maxX = (largura - params.width).coerceAtLeast(0)
        val maxY = (altura - params.height).coerceAtLeast(0)

        // "passeioTotal" usa a tela inteira; senão mantém a faixa superior
        val alvoY = if (CopilotSettings.passeioTotal) (0..maxY).random()
        else (0..(maxY * 0.45f).toInt().coerceAtLeast(0)).random()
        val alvoX = (0..maxX).random()

        // Evita saltos minúsculos (parece nervoso)
        if (Math.abs(alvoX - params.x) < 120 && Math.abs(alvoY - params.y) < 120) {
            caminhando = false
            return
        }

        // Movimento suave continuo via Choreographer (~60 FPS):
        // aceleracao amortecida exponencial + micro-flutuacao organica (respiracao/passo).
        visualEngine.activeNode?.playAnimation("Walk", 1f, true)
        if (::avatarView.isInitialized) avatarView.olharPara(alvoX.toFloat(), alvoY.toFloat())

        flightXAnim?.cancel(); flightYAnim?.cancel()
        flightXAnim = null; flightYAnim = null

        // O dedo manda: garante que o mascote esta liberado para andar
        motionController?.arrastandoPeloUsuario = false
    }

    /** Chamado uma unica vez quando o mascote atinge o destino do passeio. */
    private fun onChegadaAoDestino() {
        caminhando = false
        try { visualEngine.activeNode?.rotation = io.github.sceneview.math.Rotation(0f, 0f, 0f) } catch (_: Exception) {}
        visualEngine.playIdleSafely()
    }

    /** Silencio proposital — o usuário nao quer o copiloto falando sem ele acionar. */
    private fun comentarSeOcioso() {
        // Nenhum audio automatico. Somente o usuario dispara as falas.
    }

    // =====================================================================
    // OUVIDOS (wake-word) + WATCHDOG + VISÃO
    // =====================================================================

    /** Microfone contínuo desativado: o mascote só escuta no duplo toque (push-to-talk). */
    fun aplicarWakeWord() {
        if (!::audioEngine.isInitialized) return
        try { audioEngine.stopWakeWord() } catch (_: Exception) {}
    }

    // iniciarWakeWordSePermitido REMOVIDA: escuta contínua/wake-word não existe mais;
    // o microfone só abre no duplo toque no mascote (push-to-talk).

    private fun iniciarWatchdog() {
        pararWatchdog()
        val r = object : Runnable {
            override fun run() {
                try {
                    if (watchdogArmed) {
                        // Saúde do overlay: se a view sumiu, tenta reanexar
                        try {
                            if (::rootContainer.isInitialized && rootContainer.parent == null && ::params.isInitialized) {
                                anexarViewUnicaNoWindowManager(rootContainer, params)
                            }
                        } catch (_: Exception) {}
                        // Ouvidos: aguarda palavra-chave "Mascote" quando possível (sem mídia, voz ativa).
                        try {
                            if (::audioEngine.isInitialized && audioEngine.isWakeWordActive()) {
                                audioEngine.stopWakeWord()
                            }
                        } catch (_: Exception) {}
                        // Garante que AutoRevive continue agendado enquanto serviço desejado
                        try { AutoRevive.marcarDesejado(applicationContext, true) } catch (_: Exception) {}
                    }
                } catch (_: Exception) {}
                watchdogHandler.postDelayed(this, 5_000L)
            }
        }
        watchdogRunnable = r
        watchdogHandler.postDelayed(r, 5_000L)
    }

    private fun pararWatchdog() {
        watchdogRunnable?.let { watchdogHandler.removeCallbacks(it) }
        watchdogRunnable = null
    }

    private fun realScreenHeight(): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return wm.currentWindowMetrics.bounds.height()
        }
        @Suppress("DEPRECATION")
        val dm = android.util.DisplayMetrics()
        wm.defaultDisplay.getRealMetrics(dm)
        return dm.heightPixels
    }

    // --- Ghost Mode: toques atravessam o mascote e vao para o app de fundo ---

    // Captura a maior taxa de atualizacao suportada pelo display
    private fun discoverMaxRefreshRate(): Float {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val wmDisplay = display ?: return 60f
                val modes = wmDisplay.supportedModes
                if (modes.isNullOrEmpty()) return 60f
                modes.maxOfOrNull { it.refreshRate } ?: 60f
            } else {
                60f
            }
        } catch (_: Exception) {
            60f
        }
    }

    // --- Modo Economia de Bateria: reduz FPS e reduz renderizacao ---
    private var isEco = false

    fun setEcoMode(enabled: Boolean) {
        isEco = enabled
        currentTargetFps = if (enabled) 15f else if (AdaptiveBatteryGovernor.isEcoModeEnabled(this)) 15f else 60f
        try {
            rootContainer.alpha = if (enabled) 0.75f else 1.0f
        } catch (_: Exception) {
        }
        applySurfaceFrameRate(currentTargetFps)
    }

    fun getCurrentTargetFps(): Float = currentTargetFps

    fun setTargetFps(fps: Float) {
        currentTargetFps = fps.coerceIn(15f, 120f)
        applySurfaceFrameRate(currentTargetFps)
    }

    private fun applySurfaceFrameRate(fps: Float) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        // O sceneview 2.x expõe Surface via camada Filament nativa; tentamos varios caminhos
        try {
            val surface = getSceneSurfaceReflective() ?: return
            surface.setFrameRate(fps, android.view.Surface.FRAME_RATE_COMPATIBILITY_DEFAULT)
        } catch (_: Exception) {
            // Versao do sceneview nao expoe a Surface publica — ignorar silenciosamente
        }
    }

    private fun getSceneSurfaceReflective(): android.view.Surface? {
        // O mascote agora e desenhado em Canvas (sem SurfaceView/Filament).
        return null
    }

    fun isEcoMode(): Boolean = isEco

    /** Primitiva de baixo nível: passThrough=true => FLAG_NOT_TOUCHABLE. */
    private fun setTouchPassThrough(passThrough: Boolean) {
        if (passThrough) {
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        } else {
            params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        }
        // Transparencia de repouso preservada: o modo pass-through nao pode devolver opacidade total.
        rootContainer.alpha = if (passThrough) 0.85f else 1.0f
        try { wm.updateViewLayout(rootContainer, params) } catch (_: Exception) {}
    }

    /**
     * Única fonte da verdade sobre captura de toques. Chamada após voo, bolha,
     * rotação, troca de modo e expansão da janela — nenhum desses caminhos pode
     * devolver o mascote ao modo "tocável" por conta própria.
     */
    fun aplicarPoliticaToques() {
        setTouchPassThrough(!CopilotInteractionGuard.podeCapturarToques(this))
    }

    /** Atualiza estado visual/interação do mascote conforme modo. */
    fun atualizarModoLivre() {
        aplicarPoliticaToques()
        try { rootContainer.alpha = if (resting || !CopilotInteractionGuard.podeCapturarToques(this)) 0.85f else 1.0f } catch (_: Exception) {}
    }

    /**
     * Arena: oculta overlay para não duplicar a vitrine 3D.
     * Demais abas/telas: mostra mascote flutuante quando permitido.
     */
    fun atualizarVisibilidadePorAba(visivel: Boolean) {
        try {
            if (!::rootContainer.isInitialized) return
            val permitido = android.provider.Settings.canDrawOverlays(this)
            val overlayHab = getSharedPreferences("copilot_prefs", Context.MODE_PRIVATE).getBoolean("mascote_overlay_habilitado", true)
            val deveMostrar = visivel && permitido && overlayHab
            rootContainer.visibility = if (deveMostrar) android.view.View.VISIBLE else android.view.View.GONE
            if (deveMostrar) {
                setTouchPassThrough(!CopilotInteractionGuard.podeCapturarToques(this))
            } else {
                setTouchPassThrough(true)
            }
            android.util.Log.i("MascotAba", "overlay visivel=$deveMostrar")
        } catch (_: Exception) {}
    }

    /** Reancora imediatamente no canto escolhido na Arena (sem passear). */
    fun reancorarMascoteNoCanto() {
        // Nunca reancora com a janela expandida pelo balão: era o salto ao trocar de canto.
        try { removerBolha() } catch (_: Exception) {}
        try {
            MascotCornerAnchorController.ancorarNoCanto(
                this@MascotOverlayService, wm, rootContainer, params,
                larguraBase = baseWinW, alturaBase = baseWinH
            )
        } catch (_: Exception) {}
        android.util.Log.i("MascotGeom", "CANTO final=${params.width}x${params.height} @(${params.x},${params.y})")
    }

    /** Redesenha o avatar após troca de corpo na Arena. */
    fun atualizarCorpoMascote() {
        try { if (::avatarView.isInitialized) avatarView.invalidate() } catch (_: Exception) {}
        try { rootContainer.invalidate() } catch (_: Exception) {}
    }

    /** Feedback expressivo quando o usuario aciona o mascote por voz, toque, chip ou notificacao. */
    fun despertarMascoteAcionado() {
        try { MascotCornerAnchorController.despertarAoAcionar(rootContainer) } catch (_: Exception) {}
        try { if (::avatarView.isInitialized) avatarView.acenar(800L) } catch (_: Exception) {}
    }

    fun pararWakeWord() {
        try { if (::audioEngine.isInitialized) audioEngine.stopWakeWord() } catch (_: Exception) {}
    }

    // --- Presenca viva: wake-word, estacionar/liberar ---

    fun onWakeWordAlert() {
        try {
            visualEngine.spawnEmojiReaction("\uD83D\uDC42") // ouvido
            hudView.burstParticles(14)
            try { wakeUpAndRoam() } catch (_: Exception) {}
            showBubble("Te ouvi! 👂")
        } catch (t: Throwable) {
            com.seuprojeto.copilot.data.memory.CentralEventHub.registrar(
                com.seuprojeto.copilot.data.memory.CategoriaEvento.ALERTA,
                "Falha no alerta de wake-word",
                t.message ?: "erro desconhecido"
            )
        }
    }

    fun wakeUpAndRoam() {
        if (minimized) return
        // Acionado pelo humano: desperta no canto com expressão, sem passear pela tela.
        aplicarPoliticaToques()
        try { MascotCornerAnchorController.despertarAoAcionar(rootContainer) } catch (_: Exception) {}
        try { if (::avatarView.isInitialized) avatarView.acenar(900L) } catch (_: Exception) {}
        setTargetFps(60f)
        visualEngine.spawnEmojiReaction("\uD83D\uDC42")
        hudView.burstParticles(14)
        showBubble("To aqui! \uD83D\uDC42")
    }

    // --- Expansão temporária da janela do overlay para o emoji subir inteiro ---
    private var emojiWindowExpanded = false
    private var emojiSavedX = 0
    private var emojiSavedY = 0
    private var emojiSavedHeight = 0

    private fun expandWindowForEmoji() {
        if (emojiWindowExpanded) return
        emojiWindowExpanded = true
        emojiSavedX = params.x
        emojiSavedY = params.y
        emojiSavedHeight = params.height
        // Janela cresce para cima: área extra precisa ser transparente ao toque.
        setTouchPassThrough(true)
        val expandPx = (170 * resources.displayMetrics.density).toInt()
        params.y = (params.y - expandPx).coerceAtLeast(0)
        params.height = emojiSavedHeight + (emojiSavedY - params.y)
        try { wm.updateViewLayout(rootContainer, params) } catch (_: Exception) {}
        Handler(Looper.getMainLooper()).postDelayed({
            params.x = emojiSavedX
            params.y = emojiSavedY
            params.height = emojiSavedHeight
            try { wm.updateViewLayout(rootContainer, params) } catch (_: Exception) {}
            aplicarPoliticaToques()
            emojiWindowExpanded = false
        }, 3_000L)
    }

    // --- CANTOS: um único sistema (4 cantos). Peek paralelo removido. ---
    /** Compatibilidade: o antigo "modo borda" é hoje o mesmo estado de canto. */
    val isMascoteMinimizadoBorda: Boolean get() = false

    /** Canto mais próximo da posição atual (0=sup-esq, 1=sup-dir, 2=inf-esq, 3=inf-dir). */
    private fun cantoMaisProximo(): Int {
        val sw = realScreenWidth()
        val sh = realScreenHeight()
        val esquerda = params.x + params.width / 2f < sw / 2f
        val topo = params.y + params.height / 2f < sh / 2f
        return when {
            esquerda && topo -> 0
            !esquerda && topo -> 1
            esquerda && !topo -> 2
            else -> 3
        }
    }

    /** Cantos removidos: mascote permanece visível na tela. */
    fun alternarMinimizarNaBorda() {
        if (minimized) restoreFromCorner()
    }

    /**
     * Nuvem = PRIMEIRO filho do LinearLayout vertical (topo); o corpo é o segundo.
     * O bottomMargin negativo encosta a ponta da nuvem na cabeça do mascote.
     *
     * A janela ÚNICA cresce e se desloca UMA VEZ para compensar a nuvem, mantendo
     * o mascote na mesma posição da tela. Nunca mexemos na origem/gravity da bolha.
     */
    private fun adicionarNuvemNaJanelaUnica(bolha: MascotBubbleView, altura: Int) {
        val encoste = (36 * resources.displayMetrics.density).toInt()
        val deslocamento = (altura - encoste).coerceAtLeast(0)
        val novaLargura = maxOf(baseWinW, bolha.measuredWidth)

        bolha.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = -encoste
        }

        bolhaSavedX = params.x
        bolhaSavedY = params.y
        bolhaSavedWidth = params.width
        bolhaSavedHeight = params.height
        bolhaLarguraAdicional = novaLargura - baseWinW
        bolhaAlturaAtual = deslocamento
        params.width = novaLargura
        params.height = baseWinH + deslocamento
        // Valida espaço/limites: a janela expandida nunca sai da tela.
        val sw = realScreenWidth()
        val sh = realScreenHeight()
        params.x = (params.x - bolhaLarguraAdicional / 2).coerceIn(0, (sw - novaLargura).coerceAtLeast(0))
        params.y = (params.y - deslocamento).coerceIn(0, (sh - params.height).coerceAtLeast(0))

        rootContainer.addView(bolha, 0) // nuvem acima do corpo
        // Nuvem nao deve bloquear toques do mascote quando interacao esta ativa.
        if (!CopilotInteractionGuard.podeCapturarToques(this)) setTouchPassThrough(true)
        try { wm.updateViewLayout(rootContainer, params) } catch (_: Exception) {}
        android.util.Log.i("MascotGeom", "ABRIR bolha=$altura params=${params.width}x${params.height} @(${params.x},${params.y}) saved=${bolhaSavedWidth}x${bolhaSavedHeight}")
    }

    /** Devolve a janela única ao tamanho original quando a nuvem sai. */
    private fun removerNuvemDaJanelaUnica() {
        if (bolhaAlturaAtual == 0 && bolhaLarguraAdicional == 0 &&
            bolhaSavedWidth == 0 && bolhaSavedHeight == 0) return
        // Restauração exata (antes: x + larguraAdicional/2 acumulava desvio a cada balão,
        // fazendo o mascote "pular" de lugar ao trocar de canto).
        val sw = realScreenWidth()
        val sh = realScreenHeight()
        // Geometria CANÔNICA: a versão anterior restaurava bolhaSavedWidth/Height,
        // que herdava expansões de ciclos anteriores (247 -> 257 -> 383 px).
        val largura = baseWinW.coerceAtLeast(1)
        val altura = baseWinH.coerceAtLeast(1)
        params.width = largura
        params.height = altura
        params.x = bolhaSavedX.coerceIn(0, (sw - largura).coerceAtLeast(0))
        params.y = bolhaSavedY.coerceIn(0, (sh - altura).coerceAtLeast(0))
        bolhaAlturaAtual = 0
        bolhaLarguraAdicional = 0
        bolhaSavedWidth = 0
        bolhaSavedHeight = 0
        // Aplica a geometria restaurada na janela real (sem isto o WindowManager
        // mantinha a altura expandida do balão: 383px em vez de 247px).
        try { wm.updateViewLayout(rootContainer, params) } catch (_: Exception) {}
        android.util.Log.i("MascotGeom", "FECHAR bolha params=${params.width}x${params.height} @(${params.x},${params.y})")
        // Restaura também a política de toques: o balão usou pass-through por segurança,
        // mas ao sair o opt-in do usuário volta a valer (antes ficava DESLIGADO sozinho).
        aplicarPoliticaToques()
    }

    /**
     * Balão de fala/pensamento acima do mascote (legível por ~4,8 s).
     * Nuvem e mascote são irmãos na MESMA janela: zero descolamento e zero atraso.
     */
    fun mostrarMiniTecladoComando() {
        try { mainHandler.post { mostrarMiniTecladoComandoInternal() } } catch (_: Exception) { mostrarMiniTecladoComandoInternal() }
    }

    private fun mostrarMiniTecladoComandoInternal() {
        try {
            if (miniInputView != null) {
                miniInputView?.findViewById<android.widget.EditText>(android.R.id.edit)?.requestFocus()
                return
            }
            val dm = resources.displayMetrics
            val density = dm.density
            val pad = (12 * density).toInt()
            val card = android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                setPadding(pad, pad, pad, pad)
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 16f * density
                    setColor(android.graphics.Color.parseColor("#F21A2333"))
                    setStroke((1 * density).toInt(), android.graphics.Color.parseColor("#55B4D7FF"))
                }
            }
            val title = android.widget.TextView(this).apply {
                text = "Comando do Copilot"
                setTextColor(android.graphics.Color.parseColor("#E6F3FF"))
                textSize = 13f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            }
            val input = android.widget.EditText(this).apply {
                id = android.R.id.edit
                hint = "Digite um comando..."
                setHintTextColor(android.graphics.Color.parseColor("#88B4D7FF"))
                setTextColor(android.graphics.Color.WHITE)
                textSize = 14f
                isSingleLine = true
                imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEND
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
            }
            val row = android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.END
            }
            fun mkBtn(label: String, bg: String): android.widget.TextView = android.widget.TextView(this).apply {
                text = label
                setTextColor(android.graphics.Color.WHITE)
                textSize = 13f
                setPadding((14 * density).toInt(), (8 * density).toInt(), (14 * density).toInt(), (8 * density).toInt())
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 12f * density
                    setColor(android.graphics.Color.parseColor(bg))
                }
            }
            val btnCancel = mkBtn("Fechar", "#334155")
            val btnSend = mkBtn("Enviar", "#2563EB")
            val lpBtn = android.widget.LinearLayout.LayoutParams(android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginStart = (8 * density).toInt()
            }
            row.addView(btnCancel, android.widget.LinearLayout.LayoutParams(android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT))
            row.addView(btnSend, lpBtn)
            card.addView(title)
            card.addView(input, android.widget.LinearLayout.LayoutParams(android.widget.LinearLayout.LayoutParams.MATCH_PARENT, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT))
            card.addView(row, android.widget.LinearLayout.LayoutParams(android.widget.LinearLayout.LayoutParams.MATCH_PARENT, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (8 * density).toInt() })

            fun enviar() {
                val cmd = input.text?.toString()?.trim().orEmpty()
                fecharMiniTecladoComando()
                if (cmd.isNotBlank()) executarComandoPorTexto(cmd)
            }
            btnCancel.setOnClickListener { fecharMiniTecladoComando() }
            btnSend.setOnClickListener { enviar() }
            input.setOnEditorActionListener { _, actionId, _ ->
                if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEND || actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE) { enviar(); true } else false
            }

            val type = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
            val p = WindowManager.LayoutParams(
                (dm.widthPixels * 0.86f).toInt().coerceAtMost((420 * density).toInt()),
                WindowManager.LayoutParams.WRAP_CONTENT,
                type,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                android.graphics.PixelFormat.TRANSLUCENT
            ).apply {
                gravity = android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL
                y = (96 * density).toInt()
                softInputMode = WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            }
            wm.addView(card, p)
            miniInputView = card
            miniInputParams = p
            input.post {
                input.requestFocus()
                try {
                    val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
                    imm.showSoftInput(input, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
                } catch (_: Exception) {}
            }
        } catch (e: Exception) {
            try { showBubble("Falha ao abrir mini teclado: ${e.message}") } catch (_: Exception) {}
        }
    }

    fun fecharMiniTecladoComando() {
        try {
            val v = miniInputView ?: return
            try {
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
                imm.hideSoftInputFromWindow(v.windowToken, 0)
            } catch (_: Exception) {}
            try { wm.removeView(v) } catch (_: Exception) {}
        } catch (_: Exception) {}
        miniInputView = null
        miniInputParams = null
    }

    /**
     * Comando escrito no mini teclado do mascote.
     *
     * Regra: NUNCA executa "no vazio". O comando e a resposta aparecem:
     *  1) no Terminal real (aba ativa) via ponte do MainActivity, que e o mesmo
     *     motor do botao Run;
     *  2) no log persistente (PersistentTerminalDaemon), sobrevive a fechar o app;
     *  3) no logcat (tag MascotCmd) para diagnostico.
     * Se a tela principal nao estiver viva, o servico executa direto e grava a
     * saida no terminal persistente mesmo assim.
     */
    private fun executarComandoPorTexto(cmd: String) {
        val comando = cmd.trim()
        if (comando.isBlank()) return
        val abaId = try { com.seuprojeto.copilot.automation.engine.PersistentTerminalDaemon.abaAtivaVinculada() } catch (_: Exception) { 1 }

        android.util.Log.i("MascotCmd", "COMANDO ESCRITO (aba $abaId): $comando")
        try { com.seuprojeto.copilot.automation.engine.PersistentTerminalDaemon.registrarSaidaNaAba(this, abaId, "$ $comando") } catch (_: Exception) {}
        try { showBubble("$ $comando") } catch (_: Exception) {}

        // Traz o app/Terminal para frente para o usuario VER a execucao.
        try {
            val i = android.content.Intent(this, com.seuprojeto.copilot.MainActivity::class.java).apply {
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            }
            startActivity(i)
        } catch (e: Exception) { android.util.Log.w("MascotCmd", "Nao abriu MainActivity: ${e.message}") }
        try { com.seuprojeto.copilot.MainActivity.bridgeSelecionarTerminal() } catch (_: Exception) {}

        // Ponte do Terminal (mesmo motor do botao Run), com pequenas tentativas
        // porque a Activity pode estar terminando de subir.
        tentarExecutarPelaPonte(comando, abaId, tentativa = 0)
    }

    private fun tentarExecutarPelaPonte(comando: String, abaId: Int, tentativa: Int) {
        val ok = try { com.seuprojeto.copilot.MainActivity.bridgeExecutarComando(comando) } catch (_: Exception) { false }
        if (ok) {
            android.util.Log.i("MascotCmd", "Enviado ao Terminal da Activity (tentativa $tentativa)")
            return
        }
        if (tentativa < 4) {
            try { mainHandler.postDelayed({ tentarExecutarPelaPonte(comando, abaId, tentativa + 1) }, 450L) } catch (_: Exception) {}
            return
        }
        android.util.Log.w("MascotCmd", "Activity indisponivel; executando no servico e gravando no terminal persistente")
        executarComandoNoServico(comando, abaId)
    }

    /** Fallback: executa no proprio servico e grava cada passo no terminal persistente. */
    private fun executarComandoNoServico(comando: String, abaId: Int) {
        serviceScope.launch {
            try {
                val agente = com.seuprojeto.copilot.automation.engine.CopilotProAgentCore(this@MascotOverlayService)
                val resp = agente.processarEntradaUnificada(comando) { badge, titulo, detalhe ->
                    val linha = "[$badge] $titulo${if (detalhe.isNotBlank()) ": $detalhe" else ""}"
                    try { com.seuprojeto.copilot.automation.engine.PersistentTerminalDaemon.registrarSaidaNaAba(this@MascotOverlayService, abaId, linha) } catch (_: Exception) {}
                    try { com.seuprojeto.copilot.data.memory.CentralEventHub.registrar(com.seuprojeto.copilot.data.memory.CategoriaEvento.IA_VOZ, "[$badge] $titulo", detalhe) } catch (_: Exception) {}
                }
                val texto = resp.trim().ifBlank { "Concluido." }
                try { com.seuprojeto.copilot.automation.engine.PersistentTerminalDaemon.registrarSaidaNaAba(this@MascotOverlayService, abaId, texto) } catch (_: Exception) {}
                android.util.Log.i("MascotCmd", "SAIDA: ${texto.take(500)}")
                try { mainHandler.post { showBubble(texto.take(160)) } } catch (_: Exception) {}
                try { audioEngine.speak(texto.take(280)) } catch (_: Exception) {}
            } catch (e: Exception) {
                val erro = "ERRO: ${e.message.orEmpty().take(200)}"
                android.util.Log.e("MascotCmd", erro, e)
                try { com.seuprojeto.copilot.automation.engine.PersistentTerminalDaemon.registrarSaidaNaAba(this@MascotOverlayService, abaId, erro) } catch (_: Exception) {}
                try { mainHandler.post { showBubble(erro.take(120)) } } catch (_: Exception) {}
            }
        }
    }

    fun showBubble(texto: String) {
        if (texto.isBlank()) return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            showBubbleInterno(texto)
        } else {
            mainHandler.post { showBubbleInterno(texto) }
        }
    }

    private fun showBubbleInterno(texto: String) {
        try {
            if (texto.isBlank() || instance !== this) return
            android.util.Log.i("MascotOverlay", "BOLHA: $texto")
            removerBolha()

            val dm = resources.displayMetrics
            val larguraMax = (realScreenWidth() * 0.86f).toInt().coerceAtMost((560f * dm.density).toInt())
            val bolha = MascotBubbleView(this, texto)
            bolha.alpha = 0f

            bolha.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(larguraMax, android.view.View.MeasureSpec.AT_MOST),
                android.view.View.MeasureSpec.makeMeasureSpec(dm.heightPixels, android.view.View.MeasureSpec.AT_MOST)
            )
            val altura = bolha.measuredHeight.coerceAtLeast(56)
            adicionarNuvemNaJanelaUnica(bolha, altura)
            bolhaAtual = bolha

            bolha.animate().alpha(1f).setDuration(220L).start()
            bolha.animarEDesaparecer { removerBolha(bolha) }
            com.seuprojeto.copilot.data.memory.CentralEventHub.registrar(
                com.seuprojeto.copilot.data.memory.CategoriaEvento.SISTEMA,
                "Nuvem unificada exibida",
                "${bolha.measuredWidth}x$altura na janela única"
            )
        } catch (e: Exception) {
            com.seuprojeto.copilot.data.memory.CentralEventHub.registrar(
                com.seuprojeto.copilot.data.memory.CategoriaEvento.ALERTA,
                "Falha ao mostrar a nuvem",
                e.message ?: "erro desconhecido"
            )
        }
    }

    /** Remove a nuvem atual (sem afetar o mascote). */
    private fun removerBolha(alvo: MascotBubbleView? = null) {
        val atual = bolhaAtual ?: return
        val b = alvo ?: atual
        // Callback tardio de um balão já substituído: não pode restaurar a geometria
        // do balão novo (era o que fazia a janela crescer e o mascote saltar).
        if (b !== atual) return
        try { b.animate().cancel() } catch (_: Exception) {}
        try { rootContainer.removeView(b) } catch (_: Exception) {}
        bolhaAtual = null
        removerNuvemDaJanelaUnica()
    }

    /** Agendador de emojis de pensamento fora de hora. */
    private fun agendarEmojiPensamento() {
        mainHandler.postDelayed({
            if (instance !== this) return@postDelayed
            try {
                if (!CopilotCoreState.isSystemPaused && !minimized) {
                    val emojis = listOf("\uD83D\uDCAD", "\uD83E\uDD14", "✨", "\uD83C\uDFAE", "⚡", "\uD83D\uDCA1", "\uD83E\uDDE0")
                    visualEngine.spawnEmojiReaction(visualEngine.emojiVivo(emojis))
                }
            } catch (_: Exception) {}
            agendarEmojiPensamento()
        }, 45_000L)
    }

    fun dockToEdge() {
        // Usa o MESMO modo de canto (rosto visível preso na borda).
        /* cantos removidos */
        setTargetFps(30f)
        hudView.setVoiceActivity(false)
    }

    // --- Lip-Sync: chamado durante a fala ---
    fun setTalkingState(falando: Boolean) {
        if (falando) {
            try {
                visualEngine.activeNode?.playAnimation("Talk", 1f, true)
            } catch (_: Exception) {
                visualEngine.playIdleSafely()
            }
        } else {
            visualEngine.playIdleSafely()
        }
        if (::avatarView.isInitialized) avatarView.bocaFalando(falando)
        hudView.setVoiceActivity(falando)
    }

    fun isSkeletalReady(): Boolean = skeletalAnimator != null

    /** Avança o traje 3D visível do mascote (usado pelo botão de trocar aparência). */
    fun cycleSkin(): String? = try {
        visualEngine.cycleNextNormalSkin()
    } catch (_: Exception) {
        null
    }

    /** Danca o mascote. */
    fun dance() = try { visualEngine.playDance() } catch (_: Exception) {}

    /** Acena o mascote. */
    fun wave() = try { visualEngine.playWave() } catch (_: Exception) {}

    /** Faz reverencia. */
    fun bow() = try { visualEngine.playBow() } catch (_: Exception) {}

    /** Pulo elastico. */
    fun jump() = try { visualEngine.playJump() } catch (_: Exception) {}

    /** Reaplica aparencia/voz/tamanho escolhidos nos Ajustes (sem reiniciar). */
    fun aplicarConfiguracoes() {
        try {
            avatarView.aplicarAparenciaSalva()
            visualEngine.syncSkinWithCurrentMode(CopilotCoreState.currentMode)
            audioEngine.aplicarPersona()
        } catch (e: Exception) {
            android.util.Log.e("MascotOverlay", "aplicarConfiguracoes falhou", e)
        }
    }

    /** Abre o microfone por um toque (push-to-talk) — nunca espontâneo. */
    fun falarAgora() {
        try {
            if (!::audioEngine.isInitialized) return
            audioEngine.aplicarPersona()
            audioEngine.liberarParaEscutaManual()
            audioEngine.listenOnceManual()
            showBubble("🎙️ Ouvindo você... fale agora.")
        } catch (e: Exception) {
            android.util.Log.e("MascotOverlay", "falarAgora falhou", e)
        }
    }

    /** Aplica o gênero canônico agora: troca a skin e redesenha corpo/rosto. */
    fun aplicarGeneroAtual() {
        try {
            visualEngine.applySkin(
                MascotRpgEngine.getCurrentSkin(applicationContext, CopilotCoreState.currentMode)
            )
            avatarView.aplicarAparenciaSalva()
        } catch (e: Exception) {
            android.util.Log.e("MascotOverlay", "aplicarGeneroAtual falhou", e)
        }
    }

    /** Dá um "reset" visível no corpo do mascote (usado ao alternar Ultra/Normal). */
    fun reanimarCorpo() {
        try {
            avatarView.aplicarAparenciaSalva()
            avatarView.squashAndStretch()
            avatarView.acenar(1400L)
            visualEngine.playIdleSafely()
            visualEngine.spawnEmojiReaction("✨")
            setTargetFps(60f)
        } catch (_: Exception) {
        }
    }


    private fun restInCorner() {
        try {
            android.util.Log.i("MascotGeom", "DESCANSO entrada ${params.width}x${params.height} @(${params.x},${params.y})")
            resting = true
            minimized = false
            pararPasseioOcioso()
            motionController?.parar()
            // Salva a geometria EXATA para o despertar nao inflar a janela.
            beforeMinWidth = params.width.coerceAtLeast(1)
            beforeMinHeight = params.height.coerceAtLeast(1)
            beforeMinX = params.x
            beforeMinY = params.y
            // Mantem o corpo inteiro: o quadrado de 80dp cortava o mascote e
            // era a origem do "movimento bugado" ao sair do descanso.
            params.width = baseWinW.coerceAtLeast(1)
            params.height = baseWinH.coerceAtLeast(1)
            try { removerBolha() } catch (_: Exception) {}
            try {
                MascotCornerAnchorController.ancorarNoCanto(
                    this@MascotOverlayService, wm, rootContainer, params,
                    MascotCornerAnchorController.obterCantoSalvo(this@MascotOverlayService),
                    larguraBase = baseWinW, alturaBase = baseWinH
                )
            } catch (_: Exception) {}
            showBubble("Descansando. Toque 1x para voltar.")
            try { avatarView.acenar(600L) } catch (_: Exception) {}
        } catch (_: Exception) {}
    }

    private fun wakeFromRest() {
        try {
            android.util.Log.i("MascotGeom", "VOLTA before=${beforeMinWidth}x${beforeMinHeight} atual=${params.width}x${params.height} @(${params.x},${params.y})")
            resting = false
            // Antes: beforeMinWidth/Height nunca eram salvos no descanso e ainda
            // recebiam minimos de 120dp/160dp -> janela inchada (383px) e salto.
            try { removerBolha() } catch (_: Exception) {}
            params.width = baseWinW.coerceAtLeast(1)
            params.height = baseWinH.coerceAtLeast(1)
            try { wm.updateViewLayout(rootContainer, params) } catch (_: Exception) {}
            // Volta exatamente ao canto salvo, com a geometria base — sem deriva.
            try {
                MascotCornerAnchorController.ancorarNoCanto(
                    this@MascotOverlayService, wm, rootContainer, params,
                    MascotCornerAnchorController.obterCantoSalvo(this@MascotOverlayService),
                    larguraBase = baseWinW, alturaBase = baseWinH
                )
            } catch (_: Exception) {}
            motionController?.iniciar()
            motionController?.sincronizarPosicaoAposArraste(params.x, params.y)
            iniciarPasseioOcioso()
            showBubble("Voltei! Em movimento normal.")
            try { avatarView.squashAndStretch() } catch (_: Exception) {}
        } catch (_: Exception) {}
    }
    /** Encaixa o mascote em UM dos 4 cantos, com tamanho e posição validados. */
    fun minimizeToCorner(corner: Int) {
        val c = corner.coerceIn(0, 3)
        if (!minimized) {
            beforeMinWidth = params.width
            beforeMinHeight = params.height
            beforeMinX = params.x
            beforeMinY = params.y
        }
        minimized = true

        val sw = realScreenWidth()
        val sh = realScreenHeight()
        val face = (72f * resources.displayMetrics.density).toInt()
            .coerceIn(96, (minOf(sw, sh) / 3).coerceAtLeast(96))

        params.width = face
        params.height = face
        // Canto seguro: respeita status bar / barra de navegacao em vez de
        // encostar em (0,0) ou (0, sh) e ficar escondido atras do sistema.
        val cantoMin = when (c) {
            0 -> com.seuprojeto.copilot.ui.design.CantoTelaMascote.SUPERIOR_ESQUERDO
            1 -> com.seuprojeto.copilot.ui.design.CantoTelaMascote.SUPERIOR_DIREITO
            2 -> com.seuprojeto.copilot.ui.design.CantoTelaMascote.INFERIOR_ESQUERDO
            else -> com.seuprojeto.copilot.ui.design.CantoTelaMascote.INFERIOR_DIREITO
        }
        val (mx, my) = com.seuprojeto.copilot.ui.design.MascotCornerAnchorController.calcularDestino(
            this@MascotOverlayService, wm, params, cantoMin, face, face
        )
        params.x = mx.coerceIn(0, (sw - face).coerceAtLeast(0))
        params.y = my.coerceIn(0, (sh - face).coerceAtLeast(0))

        avatarView.minimalCorner = c
        avatarView.minimalMode = true
        try { removerBolha() } catch (_: Exception) {}
        try { wm.updateViewLayout(rootContainer, params) } catch (_: Exception) {}
        motionController?.sincronizarPosicaoAposArraste(params.x, params.y)
        avatarView.invalidate()
    }

    /** Volta do canto para a tela, sempre dentro dos limites visíveis. */
    fun restoreFromCorner() {
        if (!minimized) return
        minimized = false
        avatarView.minimalMode = false

        val sw = realScreenWidth()
        val sh = realScreenHeight()
        val largura = beforeMinWidth.coerceAtLeast(96)
        val altura = beforeMinHeight.coerceAtLeast(96)
        val margem = (16f * resources.displayMetrics.density).toInt()
        params.width = largura
        params.height = altura
        val maxX = (sw - largura).coerceAtLeast(0)
        val maxY = (sh - altura).coerceAtLeast(0)
        val xDesejado = if (beforeMinX in 0..maxX) beforeMinX else margem.coerceAtMost(maxX)
        val yDesejado = if (beforeMinY in 0..maxY) beforeMinY else margem.coerceAtMost(maxY)
        params.x = xDesejado.coerceIn(0, maxX)
        params.y = yDesejado.coerceIn(0, maxY)

        try { wm.updateViewLayout(rootContainer, params) } catch (_: Exception) {}
        motionController?.sincronizarPosicaoAposArraste(params.x, params.y)
        reanimarCorpo()
        avatarView.invalidate()
    }

    fun isMinimized(): Boolean = minimized

    /** Fala o status do sistema (nível, XP, modo, tamanho) — usado pelo duplo toque e pelo comando "status". */
    /** Status em BOLHA (sem voz) — usado pelo toque; no comando de voz o dispatcher fala normalmente. */
    fun mostrarStatusEmBolha() {
        try {
            val stats = MascotGamerProgression.getStats(applicationContext)
            val modo = if (CopilotCoreState.currentMode == CopilotMode.ULTRA_SECRET) "Ultra" else "Normal"
            showBubble("Nv ${stats.level} · ${stats.currentXp} XP · $modo · ${CopilotSettings.mascotSize.rotulo}")
        } catch (_: Exception) {}
    }

    fun announceStatus() {
        try {
            wakeUpAndRoam()
            val stats = MascotGamerProgression.getStats(applicationContext)
            val modo = if (CopilotCoreState.currentMode == CopilotMode.ULTRA_SECRET) "Ultra" else "Normal"
            val posicao = if (minimized) "espiando no canto" else "solto na tela"
            audioEngine.speak("Sistema: nível ${stats.level} com ${stats.currentXp} de XP. Modo $modo. Tamanho ${CopilotSettings.mascotSize.rotulo}. Posição: $posicao.")
        } catch (_: Exception) {
        }
    }

    /** Consulta /health do Hub e fala o estado da nuvem/fila MT5 (sem consumir a fila). */
    fun announceConnectionStatus() {
        try {
            val url = DynamicEndpointManager.getUrl(this)
            sharedHttpClient.newCall(Request.Builder().url("$url/health").get().build()).enqueue(object : okhttp3.Callback {
                override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
                    Handler(Looper.getMainLooper()).post {
                        audioEngine.speak("Hub offline ou sem rede agora.")
                    }
                }
                override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                    response.use { res ->
                        val body = res.body?.string().orEmpty()
                        val fila = org.json.JSONObject(body.ifEmpty { "{}" }).optInt("fila_mt5", -1)
                        val modo = CopilotCoreState.currentMode.name
                        Handler(Looper.getMainLooper()).post {
                            audioEngine.speak(if (fila >= 0) "Hub online. Fila de comandos: $fila pendentes. Modo $modo." else "Hub respondeu algo estranho.")
                        }
                    }
                }
            })
        } catch (_: Exception) {
            audioEngine.speak("Erro ao consultar o hub.")
        }
    }

    /** Fala uma frase (usado pelos botoes de voz dos Ajustes). */
    fun falar(texto: String) {
        try {
            audioEngine.aplicarPersona()
            audioEngine.speak(texto)
            // Lip-sync: a boca acompanha o tempo estimado da fala.
            if (::avatarView.isInitialized) {
                avatarView.falar((texto.length * 85L).coerceIn(900L, 7000L))
                avatarView.acenar(900L)
            }
        } catch (_: Exception) {
        }
    }

    /**
     * O humano tocou em algum lugar da tela: o mascote olha para o ponto,
     * acena e reage. Chamado a cada clique real capturado pela acessibilidade.
     */
    fun reagirAClique(telaX: Float?, telaY: Float?) {
        if (!::avatarView.isInitialized) return
        if (telaX != null && telaY != null) avatarView.olharPara(telaX, telaY)
        avatarView.acenar(800L)
    }

    /** Largura REAL da tela (acompanha a rotacao; displayMetrics nao acompanha). */
    private fun realScreenWidth(): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return wm.currentWindowMetrics.bounds.width()
        }
        @Suppress("DEPRECATION")
        val dm = android.util.DisplayMetrics()
        wm.defaultDisplay.getRealMetrics(dm)
        return dm.widthPixels
    }

    /**
     * Rotação Vertical ↔ Horizontal sem reiniciar o serviço: recalcula os limites
     * da janela com WindowMetrics reais, reencaixa o mascote e mantém áudio/estado.
     * Chamada por MainActivity.onConfigurationChanged().
     */
    fun recalcularLimitesJanela() {
        if (!::wm.isInitialized || !::rootContainer.isInitialized || !::params.isInitialized) return
        try {
            flightXAnim?.cancel()
            flightYAnim?.cancel()
            flightXAnim = null
            flightYAnim = null
            val sw = realScreenWidth()
            val sh = realScreenHeight()
            val margem = (8f * resources.displayMetrics.density).toInt().coerceAtLeast(4)
            motionController?.screenBoundsProvider = { realScreenWidth() to realScreenHeight() }
            motionController?.sincronizarLimites(sw, sh)
            params.width = params.width.coerceAtMost(sw - margem * 2).coerceAtLeast(1)
            params.height = params.height.coerceAtMost(sh - margem * 2).coerceAtLeast(1)
            params.x = params.x.coerceIn(margem, (sw - params.width - margem).coerceAtLeast(margem))
            params.y = params.y.coerceIn(margem, (sh - params.height - margem).coerceAtLeast(margem))
            wm.updateViewLayout(rootContainer, params)
            aplicarPoliticaToques()
        } catch (_: Exception) {}
    }

    /**
     * O humano pegou o mascote: para qualquer voo automatico em andamento para
     * que o dedo mande (sem "briga" entre o arrasto e a animacao).
     */
    fun cancelFlight() {
        flightXAnim?.cancel()
        flightYAnim?.cancel()
        flightXAnim = null
        flightYAnim = null
        aplicarPoliticaToques()
        setTargetFps(60f)
    }

    /** Feedback visual: ponto de toque do Copilot na tela. */
    private fun mostrarToqueCopilot(tx: Float, ty: Float) {
        try {
            val dot = android.view.View(this).apply {
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(android.graphics.Color.parseColor("#66F59E0B"))
                    setStroke((4 * resources.displayMetrics.density).toInt(), android.graphics.Color.parseColor("#FFF59E0B"))
                }
                alpha = 0f
            }
            val size = (44 * resources.displayMetrics.density).toInt()
            val lp = android.view.WindowManager.LayoutParams(
                size, size,
                android.view.WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                android.graphics.PixelFormat.TRANSLUCENT
            ).apply {
                gravity = android.view.Gravity.TOP or android.view.Gravity.START
                x = (tx - size / 2f).toInt().coerceAtLeast(0)
                y = (ty - size / 2f).toInt().coerceAtLeast(0)
            }
            wm.addView(dot, lp)
            dot.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(120L).withEndAction {
                dot.animate().alpha(0f).scaleX(1.8f).scaleY(1.8f).setDuration(420L).withEndAction {
                    try { wm.removeView(dot) } catch (_: Exception) {}
                }.start()
            }.start()
        } catch (_: Exception) {}
    }

    /** Animação/feedback em cada execução real do Copilot. */
    private fun animarExecucaoCopilot(acao: String) {
        try { com.seuprojeto.copilot.ui.design.MascotCornerAnchorController.despertarAoAcionar(rootContainer) } catch (_: Exception) {}
        try {
            val movimentos = arrayOf(
                com.seuprojeto.copilot.ui.design.MascotWeaponsAndMovesFX.MovimentoDivertido.PIRUETA_360,
                com.seuprojeto.copilot.ui.design.MascotWeaponsAndMovesFX.MovimentoDivertido.SALTO_ACROBATICO,
                com.seuprojeto.copilot.ui.design.MascotWeaponsAndMovesFX.MovimentoDivertido.ONDA_ENERGIA,
                com.seuprojeto.copilot.ui.design.MascotWeaponsAndMovesFX.MovimentoDivertido.POSE_HEROI,
                com.seuprojeto.copilot.ui.design.MascotWeaponsAndMovesFX.MovimentoDivertido.DANCINHA_VITORIA,
                com.seuprojeto.copilot.ui.design.MascotWeaponsAndMovesFX.MovimentoDivertido.DASH_LATERAL,
                com.seuprojeto.copilot.ui.design.MascotWeaponsAndMovesFX.MovimentoDivertido.FLUTUAR,
                com.seuprojeto.copilot.ui.design.MascotWeaponsAndMovesFX.MovimentoDivertido.GIRO_DUPLO
            )
            val emojis = arrayOf("\u2728", "\u26A1", "\uD83D\uDCAB", "\uD83C\uDFAF", "\u2705", "\uD83D\uDE80", "\uD83E\uDD16", "\uD83D\uDD25")
            val seed = kotlin.math.abs(acao.hashCode())
            val movimento = movimentos[seed % movimentos.size]
            val emoji = emojis[seed % emojis.size]

            if (::avatarView.isInitialized) {
                avatarView.animate().cancel()
                avatarView.animate().scaleX(0.94f).scaleY(1.06f).setDuration(80L).withEndAction {
                    avatarView.animate().scaleX(1f).scaleY(1f).setDuration(160L).start()
                }.start()
                runCatching { avatarView.squashAndStretch() }
                runCatching { avatarView.acenar(700L) }
                runCatching { avatarView.dispararMovimento(movimento) }
            }
            runCatching { visualEngine.spawnEmojiReaction(emoji) }
            showBubble(acao)
        } catch (_: Exception) {}
    }

    fun flyToAndTouch(tx: Float, ty: Float, onArrive: () -> Unit) {
        if (minimized) { onArrive(); return }

        val density = resources.displayMetrics.density
        // Destino: mascote centrado no toque, mas TOTALMENTE dentro da tela (cantos incluidos)
        val screenW = realScreenWidth().toFloat()
        val screenH = realScreenHeight().toFloat()
        val folga = 6f
        val destX = (tx - params.width / 2f).coerceIn(folga, (screenW - params.width - folga).coerceAtLeast(folga))
        val destY = (ty - params.height / 2f).coerceIn(folga, (screenH - params.height - folga).coerceAtLeast(folga))

        // 120 FPS durante o voo (zero ghosting), restaura depois
        setTargetFps(120f)
        setTouchPassThrough(true)

        // Pose de voo + olhar para o alvo
        skeletalAnimator?.animateFlyingPose(tx - params.x)
        if (::avatarView.isInitialized) avatarView.olharPara(tx, ty)

        val startX = params.x.toFloat()
        val startY = params.y.toFloat()

        var concluido = false

        // Um unico progresso sincronizado para X e Y (sem dessincronia entre eixos)
        val progresso = SpringAnimation(FloatValueHolder(0f)).apply {
            spring = SpringForce(1f).apply {
                stiffness = SpringForce.STIFFNESS_MEDIUM
                // Sem quique: o mascote "pousa" no alvo em vez de oscilar/ghostear.
                dampingRatio = SpringForce.DAMPING_RATIO_NO_BOUNCY
            }
            addUpdateListener { _, v, _ ->
                val clamped = v.coerceIn(0f, 1f)
                params.x = (startX + (destX - startX) * clamped).toInt()
                params.y = (startY + (destY - startY) * clamped).toInt()
                // Inclinação direcional suave durante o voo, zerada ao pousar.
                if (::avatarView.isInitialized) {
                    avatarView.rotation = ((destX - startX) / 28f).coerceIn(-5f, 5f) *
                        kotlin.math.sin((clamped * Math.PI).toDouble()).toFloat()
                }
                try { wm.updateViewLayout(rootContainer, params) } catch (_: Exception) {}
            }
            addEndListener { _, _, _, _ ->
                if (concluido) return@addEndListener
                concluido = true
                // assentar exatamente no destino final (canto seguro)
                params.x = destX.toInt()
                params.y = destY.toInt()
                if (::avatarView.isInitialized) avatarView.rotation = 0f
                try { wm.updateViewLayout(rootContainer, params) } catch (_: Exception) {}
                // Toque "real": micro-vibração ao pousar no botão/alvo.
                try {
                    rootContainer.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM)
                } catch (_: Exception) {}

                // Feedback de "apertar o botao": recuo + impacto + ripple no alvo + emoji
                if (::avatarView.isInitialized) {
                    avatarView.animate().cancel()
                    avatarView.animate().scaleX(0.88f).scaleY(0.88f).setDuration(70L).withEndAction {
                        avatarView.animate().scaleX(1f).scaleY(1f).setDuration(120L).start()
                    }.start()
                }
                skeletalAnimator?.animateTouchAction(tx, params.x.toFloat()) {
                    aplicarPoliticaToques()
                    visualEngine.spawnEmojiReaction(emojiParaAcao(tx.toString()))
                    if (::avatarView.isInitialized) { avatarView.acenar(900L); avatarView.squashAndStretch() }
                    mostrarToqueCopilot(tx, ty)
                    onArrive()
                    Handler(Looper.getMainLooper()).postDelayed({
                        aplicarPoliticaToques()
                        skeletalAnimator?.resetToIdlePose()
                        setTargetFps(60f)
                    }, 280L)
                } ?: run {
                    aplicarPoliticaToques()
                    visualEngine.spawnEmojiReaction("\uD83E\uDD16")
                    if (::avatarView.isInitialized) avatarView.acenar(700L)
                    mostrarToqueCopilot(tx, ty)
                    onArrive()
                    Handler(Looper.getMainLooper()).postDelayed({
                        aplicarPoliticaToques()
                        skeletalAnimator?.resetToIdlePose()
                        setTargetFps(60f)
                    }, 200L)
                }
            }
            start()
        }
        flightXAnim = progresso
        flightYAnim = progresso
    }

    // emoji por contexto (leve variacao visual)
    private fun emojiParaAcao(seed: String): String {
        val set = arrayOf("\u2728", "\uD83D\uDE80", "\uD83D\uDCAB", "\uD83C\uDFAF", "\u26A1", "\u2705", "\uD83E\uDD16")
        return set[(kotlin.math.abs(seed.hashCode()) % set.size + set.size) % set.size]
    }

    private fun enviarParaNuvem(texto: String, incluirVisao: Boolean = false) {
        // Sem "inteligencia automatica" o copilot responde pelas regras locais.
        if (!CopilotSettings.autoInteligencia) {
            audioEngine.speak("Modo local ativo. Vou seguir as regras do aparelho.")
            visualEngine.playIdleSafely()
            return
        }
        // Pose "trabalhando" enquanto a IA processa
        skeletalAnimator?.animateWorkingLoop()

        // Ordem real: a resposta HTTP precisa atualizar o registro de /ordem (401, 5203, rede).
        val ehOrdem = texto.trim().startsWith("ABRIR ORDEM", ignoreCase = true)

        // Ordem real: caminho DETERMINISTICO (sem LLM / sem modo ULTRA).
        // Enfileira em /mt5/ordem do hub e quem executa e o EA (estrategia + guardas).
        if (ehOrdem) {
            enviarOrdemDeterministica(texto)
            return
        }

        Thread {
            try {
                // Reconstrói o mapa Set-of-Mark da tela atual (se a acessibilidade estiver ativa)
                val tagMapDescription = CopilotAccessibilityService.instance?.rebuildSoMMap().orEmpty()

                val url = "${DynamicEndpointManager.getUrl(this)}/neural/executar"
                val token = DynamicEndpointManager.getToken(this)
                val payload = JSONObject().apply {
                    put("modo", CopilotCoreState.currentMode.name)
                    put("texto", texto)
                    put("ui_tree", tagMapDescription)
                    // Visão real: screenshot em base64 enviado ao hub (aceita imagem_b64)
                    if (incluirVisao) {
                        try {
                            val img = CopilotAccessibilityService.instance?.capturarScreenshotBase64()
                            if (!img.isNullOrBlank()) put("imagem_b64", img)
                        } catch (_: Exception) {}
                    }
                }
                val req = Request.Builder().url(url)
                    .addHeader("x-token", token)
                    .post(payload.toString().toRequestBody("application/json".toMediaType()))
                    .build()
                sharedHttpClient.newCall(req).enqueue(object : Callback {
                    override fun onFailure(call: okhttp3.Call, e: IOException) {
                        if (ehOrdem) {
                            com.seuprojeto.copilot.automation.engine.UltimaOrdemRegistro.atualizarStatus(
                                this@MascotOverlayService,
                                com.seuprojeto.copilot.automation.engine.UltimaOrdemRegistro.STATUS_REDE
                            )
                        }
                        Handler(Looper.getMainLooper()).post {
                            skeletalAnimator?.resetToIdlePose()
                            audioEngine.speak("Erro de rede na nuvem.")
                        }
                    }
                    override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                        val httpCode = response.code
                        val bodyStr = try { response.body?.string() ?: "{}" } catch (_: Exception) { "{}" }
                        try { response.close() } catch (_: Exception) {}

                        if (ehOrdem) {
                            com.seuprojeto.copilot.automation.engine.UltimaOrdemRegistro.atualizarStatus(
                                this@MascotOverlayService,
                                com.seuprojeto.copilot.automation.engine.UltimaOrdemRegistro.statusDoHttp(httpCode)
                            )
                        }

                        val jsonResp = runCatching { JSONObject(bodyStr) }.getOrDefault(JSONObject())
                        val resp = jsonResp.optString("resposta", "")

                        // Ordem real: registra status no hub e faz polling curto do desfecho MT5.
                        if (ehOrdem) {
                            val orderId = jsonResp.optString("order_id", jsonResp.optString("id", jsonResp.optString("ticket", "")))
                                .ifBlank { "LOCAL-${System.currentTimeMillis()}" }
                            val statusInicial = if (httpCode in 200..299) "ENVIADO AO HUB" else "ERRO HTTP $httpCode"
                            val detalheInicial = if (httpCode in 200..299) {
                                "Aguardando leitura do EA XAU_AI_PRO (verifique allowlist WebRequest)."
                            } else {
                                "Hub respondeu HTTP $httpCode."
                            }
                            runCatching {
                                com.seuprojeto.copilot.data.memory.CentralEventHub.registrarStatusOrdemMt5(orderId, statusInicial, detalheInicial)
                            }

                            if (httpCode in 200..299) {
                                val baseUrl = DynamicEndpointManager.getUrl(this@MascotOverlayService).trimEnd('/')
                                val tokenHub = DynamicEndpointManager.getToken(this@MascotOverlayService)
                                for (tentativa in 1..4) {
                                    try { Thread.sleep(1500L) } catch (_: Exception) {}
                                    val respStatus = runCatching {
                                        val conn = (java.net.URL("$baseUrl/mt5/status/$orderId").openConnection() as java.net.HttpURLConnection).apply {
                                            requestMethod = "GET"
                                            connectTimeout = 5_000
                                            readTimeout = 5_000
                                            if (tokenHub.isNotBlank()) setRequestProperty("x-token", tokenHub)
                                        }
                                        try {
                                            if (conn.responseCode in 200..299) {
                                                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                                            } else null
                                        } finally {
                                            runCatching { conn.disconnect() }
                                        }
                                    }.getOrNull() ?: continue

                                    val jsonStatus = com.seuprojeto.copilot.data.memory.SafeReadingGuard.parseJsonSeguro(respStatus) ?: continue
                                    val estadoMt5 = jsonStatus.optString("status", "").uppercase()
                                    val ticket = jsonStatus.optString("ticket", "")
                                    val motivo = jsonStatus.optString("reason", jsonStatus.optString("error", ""))
                                    when {
                                        estadoMt5 in listOf("EXECUTED", "FILLED", "OK") -> {
                                            val info = "Ticket #$ticket".trim()
                                            runCatching { com.seuprojeto.copilot.data.memory.CentralEventHub.registrarStatusOrdemMt5(orderId, "EXECUTADO NA PLATAFORMA", info) }
                                            runCatching { com.seuprojeto.copilot.automation.engine.UltimaOrdemRegistro.atualizarStatus(this@MascotOverlayService, "EXECUTADO NA PLATAFORMA | $info") }
                                            break
                                        }
                                        estadoMt5 in listOf("REJECTED", "ERROR", "BLOCKED") -> {
                                            val motivoPt = com.seuprojeto.copilot.automation.engine.AutoLanguageDetectorAndTranslator.traduzirAutomaticamenteParaPtBr(motivo.ifBlank { "Bloqueado pelo RiskCenter/Mercado fechado" })
                                            runCatching { com.seuprojeto.copilot.data.memory.CentralEventHub.registrarStatusOrdemMt5(orderId, "RECUSADO NA PLATAFORMA", motivoPt) }
                                            runCatching { com.seuprojeto.copilot.automation.engine.UltimaOrdemRegistro.atualizarStatus(this@MascotOverlayService, "RECUSADO NA PLATAFORMA | $motivoPt") }
                                            break
                                        }
                                    }
                                }
                            }
                        }

                        // Animators/TTS so podem rodar na thread principal - nunca na thread do OkHttp
                        Handler(Looper.getMainLooper()).post {
                            processarRespostaDaNuvem(resp)
                        }
                    }
                })
            } catch (_: Exception) {
                Handler(Looper.getMainLooper()).post {
                    skeletalAnimator?.resetToIdlePose()
                    audioEngine.speak("Falha ao preparar o envio para a nuvem.")
                }
            }
        }.start()
    }

    /**
     * Ordem real por caminho DETERMINISTICO: POST /mt5/ordem no hub.
     *
     * O hub apenas ENFILEIRA {acao, ativo, volume, sl_pontos, tp_pontos}; quem
     * executa e o EA XAU_AI_PRO em /mt5/pull, aplicando a estrategia e as guardas
     * de risco do motor (lote, TP e SL calculados pelo proprio EA). Nao depende
     * de LLM nem do modo ULTRA. O token do hub vai no header x-token.
     */
    private fun enviarOrdemDeterministica(texto: String) {
        Thread {
            val tokens = texto.uppercase().split(Regex("\\s+")).filter { it.isNotBlank() }
            fun campo(chave: String): String? {
                val i = tokens.indexOf(chave)
                return if (i >= 0) tokens.getOrNull(i + 1) else null
            }
            val iOrdem = tokens.indexOf("ORDEM")
            // 06/12/2026 - REGRA DO DONO: "EU NAO SEI BUY OU SELL, quero a IA
            // decidindo". AI_ENTRY (aliases IA/AUTO) nao traz lado: o EA decide
            // o lado pelo pipeline dele. BUY/SELL continuam a existir, mas o
            // caminho normal passa a ser "deixa a IA escolher".
            val acaoBruto = (if (iOrdem >= 0) tokens.getOrNull(iOrdem + 1) else tokens.getOrNull(2))
                ?.uppercase()
            val acao = when (acaoBruto) {
                "BUY", "SELL", "CLOSE_ALL" -> acaoBruto
                "AI_ENTRY", "IA", "AUTO", "AUTO_ENTRY" -> "AI_ENTRY"
                else -> null
            }
            val ativo = campo("ATIVO").orEmpty().trim('/')
            val volume = if (acao == "AI_ENTRY") 0.0
                         else (campo("LOTE") ?: "0.01").replace(",", ".").toDoubleOrNull() ?: 0.01
            val sl = campo("SLPTS")?.toIntOrNull() ?: 0
            val tp = campo("TPPTS")?.toIntOrNull() ?: 0

            com.seuprojeto.copilot.automation.engine.UltimaOrdemRegistro.registrar(
                this@MascotOverlayService, texto,
                com.seuprojeto.copilot.automation.engine.UltimaOrdemRegistro.STATUS_ENVIADO
            )

            if (acao.isNullOrBlank() || ativo.isBlank()) {
                com.seuprojeto.copilot.automation.engine.UltimaOrdemRegistro.atualizarStatus(
                    this@MascotOverlayService, "payload invalido (sem acao/ativo)"
                )
                Handler(Looper.getMainLooper()).post {
                    skeletalAnimator?.resetToIdlePose()
                    audioEngine.speak("Ordem invalida: faltou lado ou ativo.")
                }
                return@Thread
            }

            val baseUrl = DynamicEndpointManager.getUrl(this@MascotOverlayService).trimEnd('/')
            val token = DynamicEndpointManager.getToken(this@MascotOverlayService)
            val corpo = JSONObject().apply {
                put("acao", acao)
                put("ativo", ativo)
                put("volume", volume)
                put("sl_pontos", sl)
                put("tp_pontos", tp)
            }
            try {
                val req = Request.Builder().url("$baseUrl/mt5/ordem")
                    .addHeader("x-token", token)
                    .post(corpo.toString().toRequestBody("application/json".toMediaType()))
                    .build()
                sharedHttpClient.newCall(req).execute().use { response ->
                    val httpCode = response.code
                    val bodyStr = try { response.body?.string() ?: "{}" } catch (_: Exception) { "{}" }
                    val jsonResp = runCatching { JSONObject(bodyStr) }.getOrDefault(JSONObject())
                    val orderId = jsonResp.optString("id", "")

                    com.seuprojeto.copilot.automation.engine.UltimaOrdemRegistro.atualizarStatus(
                        this@MascotOverlayService,
                        if (httpCode in 200..299) "ENFILEIRADA NO HUB (aguardando EA)"
                        else com.seuprojeto.copilot.automation.engine.UltimaOrdemRegistro.statusDoHttp(httpCode)
                    )
                    runCatching {
                        com.seuprojeto.copilot.data.memory.CentralEventHub.registrarStatusOrdemMt5(
                            orderId.ifBlank { "LOCAL-${System.currentTimeMillis()}" },
                            if (httpCode in 200..299) "ENFILEIRADA NO HUB" else "ERRO HTTP $httpCode",
                            if (httpCode in 200..299)
                                "o EA consome em /mt5/pull e aplica estrategia/guardas"
                            else "hub respondeu HTTP $httpCode"
                        )
                    }
                    if (orderId.isNotBlank() && httpCode in 200..299) {
                        consultarDesfechoOrdem(baseUrl, token, orderId)
                    }
                }
            } catch (_: Exception) {
                com.seuprojeto.copilot.automation.engine.UltimaOrdemRegistro.atualizarStatus(
                    this@MascotOverlayService,
                    com.seuprojeto.copilot.automation.engine.UltimaOrdemRegistro.STATUS_REDE
                )
                Handler(Looper.getMainLooper()).post {
                    skeletalAnimator?.resetToIdlePose()
                    audioEngine.speak("Erro de rede ao enviar a ordem.")
                }
                return@Thread
            }
            Handler(Looper.getMainLooper()).post {
                skeletalAnimator?.resetToIdlePose()
                audioEngine.speak("Ordem enfileirada. O EA aplica a estrategia.")
            }
        }.start()
    }

    /** Polling curto do desfecho no hub (PENDENTE -> ENTREGUE_EA). */
    private fun consultarDesfechoOrdem(baseUrl: String, token: String, orderId: String) {
        for (tentativa in 1..4) {
            try { Thread.sleep(1500L) } catch (_: Exception) {}
            val resp = runCatching {
                val conn = (java.net.URL("$baseUrl/mt5/status/$orderId").openConnection() as java.net.HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 5_000
                    readTimeout = 5_000
                    if (token.isNotBlank()) setRequestProperty("x-token", token)
                }
                try {
                    if (conn.responseCode in 200..299) {
                        conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    } else null
                } finally {
                    runCatching { conn.disconnect() }
                }
            }.getOrNull() ?: continue

            val json = com.seuprojeto.copilot.data.memory.SafeReadingGuard.parseJsonSeguro(resp) ?: continue
            when (json.optString("status", "").uppercase()) {
                "ENTREGUE_EA" -> {
                    runCatching {
                        com.seuprojeto.copilot.data.memory.CentralEventHub.registrarStatusOrdemMt5(
                            orderId, "ENTREGUE AO EA", "o EA ja consumiu a ordem da fila"
                        )
                    }
                    runCatching {
                        com.seuprojeto.copilot.automation.engine.UltimaOrdemRegistro.atualizarStatus(
                            this@MascotOverlayService, "ENTREGUE AO MOTOR (execucao na plataforma)"
                        )
                    }
                    return
                }
            }
        }
    }

    // Processa as tags de acao devolvidas pela nuvem e executa uma a uma
    private fun processarRespostaDaNuvem(resp: String) {        // Comando remoto só vira toque/clique/digitação com consentimento ativo.
        if (!CopilotInteractionGuard.podeAgirNaTela(this)) {
            android.util.Log.d("CLOUD_ACTION", "ignorado: ações automáticas na tela desligadas")
            return
        }
        val clickPattern = Regex("\\[CLICK_TAG:(\\d+)\\]")
        val typePattern = Regex("\\[TYPE_TAG:(\\d+):([^\\]]*)\\]")
        val scrollPattern = Regex("\\[SCROLL_DOWN\\]")
        val donePattern = Regex("\\[DONE\\]")

        // 1) [TAP:x,y] - toque direto antigo (fallback)
        val m = Pattern.compile("\\[TAP:(\\d+),(\\d+)\\]").matcher(resp)
        if (m.find()) {
            val tx = m.group(1)!!.toFloat()
            val ty = m.group(2)!!.toFloat()
            Handler(Looper.getMainLooper()).post {
                animarExecucaoCopilot("Toque na tela")
                flyToAndTouch(tx, ty) {
                    mostrarToqueCopilot(tx, ty)
                    CopilotAccessibilityService.instance?.performPhysicalTap(tx, ty)
                }
            }
        }

        // 2) [CLICK_TAG:id] - clique exato pelo mapa Set-of-Mark
        for (match in clickPattern.findAll(resp)) {
            val tagId = match.groupValues[1].toIntOrNull() ?: continue
            Handler(Looper.getMainLooper()).post {
                animarExecucaoCopilot("Clique #$tagId")
                val alvo = CopilotAccessibilityService.instance?.tagCenter(tagId)
                if (alvo != null) {
                    // Voa até o CENTRO do botão e só então aperta — interação "real".
                    flyToAndTouch(alvo.first, alvo.second) {
                        CopilotAccessibilityService.instance?.clickByTagId(tagId)
                    }
                } else {
                    CopilotAccessibilityService.instance?.clickByTagId(tagId)
                }
            }
        }

        // 3) [TYPE_TAG:id:texto] - digitacao automatica em campo editavel
        for (match in typePattern.findAll(resp)) {
            val tagId = match.groupValues[1].toIntOrNull() ?: continue
            val txt = match.groupValues[2]
            Handler(Looper.getMainLooper()).post {
                animarExecucaoCopilot("Digitando")
                val alvo = CopilotAccessibilityService.instance?.tagCenter(tagId)
                if (alvo != null) {
                    flyToAndTouch(alvo.first, alvo.second) {
                        CopilotAccessibilityService.instance?.setTextOnTag(tagId, txt)
                    }
                } else {
                    CopilotAccessibilityService.instance?.setTextOnTag(tagId, txt)
                }
            }
        }

        // 3b) [TERMINAL:comando] - mascote abre Terminal, toca, digita e valida
        val terminalPattern = Regex("\\[TERMINAL:([^\\]]*)\\]")
        for (match in terminalPattern.findAll(resp)) {
            val comandoTerm = match.groupValues[1].trim().ifBlank { "/help" }
            Handler(Looper.getMainLooper()).post {
                animarExecucaoCopilot("Mascote no Terminal")
                Thread {
                    try {
                        com.seuprojeto.copilot.automation.engine.MascotTerminalCommander.executarDetalhado(
                            comando = comandoTerm,
                            falar = { fala -> try { audioEngine.speak(fala) } catch (_: Exception) {} },
                            bubble = { b -> try { showBubble(b.take(140)) } catch (_: Exception) {} }
                        )
                    } catch (_: Exception) {}
                }.start()
            }
        }

        // 4) [SCROLL_DOWN] - rolar para baixo
        if (scrollPattern.containsMatchIn(resp)) {
            Handler(Looper.getMainLooper()).post {
                animarExecucaoCopilot("Rolando tela")
                val sw = resources.displayMetrics.widthPixels
                val sh = resources.displayMetrics.heightPixels
                CopilotAccessibilityService.instance?.performSwipe(
                    startX = sw / 2f,
                    startY = sh * 0.8f,
                    endX = sw / 2f,
                    endY = sh * 0.2f,
                    durationMs = 300L
                )
            }
        }

        // 5) [DONE] - marcou a tarefa como concluida, cancela estado de trabalho
        if (donePattern.containsMatchIn(resp)) {
            Handler(Looper.getMainLooper()).post {
                skeletalAnimator?.resetToIdlePose()
            }
        }

        // Limpa todas as tags de acao do texto e fala o restante
        var fala = resp
            .replace(Regex("\\[TAP:\\d+,\\d+\\]"), "")
            .replace(Regex("\\[CLICK_TAG:\\d+\\]"), "")
            .replace(Regex("\\[TYPE_TAG:\\d+:[^\\]]*\\]"), "")
            .replace(Regex("\\[TERMINAL:[^\\]]*\\]"), "")
            .replace(Regex("\\[SCROLL_DOWN\\]"), "")
            .replace(Regex("\\[DONE\\]"), "")
            .trim()
        if (fala.isNotEmpty()) audioEngine.speak(fala)

        Handler(Looper.getMainLooper()).postDelayed({
            skeletalAnimator?.resetToIdlePose()
        }, 500L)
    }

    private fun startImmortalNotification() {
        // PRAZO CRITICO (~5s do startForegroundService): primeiro canal + notificacao
        // MINIMOS inline (binder direto, zero engine), startForeground imediato.
        // O caminho rico do RealtimeNotificationCommandCenter so roda depois que o
        // foreground esta garantido — nunca na frente do prazo.
        val notifLean: android.app.Notification = try {
            try {
                val nm0 = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm0.getNotificationChannel("copilot_24_7") == null) {
                    nm0.createNotificationChannel(
                        android.app.NotificationChannel("copilot_24_7", "Copilot 24/7", android.app.NotificationManager.IMPORTANCE_LOW)
                    )
                }
            } catch (_: Exception) {}
            try {
                NotificationCompat.Builder(this, "copilot_24_7")
                    .setContentTitle("Copilot Vivo").setContentText("Ativo")
                    .setSmallIcon(R.drawable.ic_launcher_custom).setOngoing(true)
                    .build()
            } catch (_: Exception) {
                NotificationCompat.Builder(this, "copilot_24_7")
                    .setContentTitle("Copilot").setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setOngoing(true).build()
            }
        } catch (_: Exception) {
            NotificationCompat.Builder(this, "copilot_24_7")
                .setContentTitle("Copilot").setSmallIcon(android.R.drawable.ic_dialog_info)
                .setOngoing(true).build()
        }
        val micGranted = androidx.core.content.ContextCompat.checkSelfPermission(this, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val fgsType = if (micGranted)
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        else ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE

        fun doStart(notif: android.app.Notification, type: Int): Boolean {
            return try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) startForeground(1001, notif, type)
                else startForeground(1001, notif)
                true
            } catch (t: Throwable) {
                android.util.Log.w("MascotFGS", "startForeground falhou type=$type", t)
                false
            }
        }

        var ok = doStart(notifLean, fgsType) ||
            doStart(notifLean, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) ||
            doStart(notifLean, 0)
        if (!ok) {
            // Ultimo recurso: notificacao/canal do engine (FGS dedicado).
            try {
                val notifEngine = com.seuprojeto.copilot.automation.engine.RealtimeNotificationCommandCenter.construirNotificacaoMinima(this)
                ok = doStart(notifEngine, fgsType) ||
                    doStart(notifEngine, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } catch (t: Throwable) {
                android.util.Log.w("MascotFGS", "notificacao engine falhou", t)
            }
        }
        notificacaoFgsAtiva = ok
        // So apos o foreground garantido: canais ricos do engine (fora do prazo).
        try { com.seuprojeto.copilot.automation.engine.RealtimeNotificationCommandCenter.garantirCanal(this) } catch (_: Exception) {}

        // Pilula Dinamica flutuante removida por solicitacao: limpa qualquer residuo.
        try { com.seuprojeto.copilot.ui.design.DynamicIslandPillHudOverlay.removerDynamicPill(this) } catch (_: Exception) {}

        // Se o app já está em primeiro plano, oculta imediatamente a notificação mínima.
        if (appEmPrimeiroPlano) {
            try { stopForeground(STOP_FOREGROUND_DETACH) } catch (_: Exception) {}
            try { com.seuprojeto.copilot.automation.engine.RealtimeNotificationCommandCenter.suprimirNotificacaoFixa(this) } catch (_: Exception) {}
        }
    }

    fun projetarHolograma3D(tipo: com.seuprojeto.copilot.ui.design.TipoHolograma3D = com.seuprojeto.copilot.ui.design.TipoHolograma3D.TELEMETRIA_SISTEMA): String {
        return try {
            if (!::wm.isInitialized) return "Overlay nao inicializado."
            com.seuprojeto.copilot.ui.design.Hologram3DHudProjector.projetarMiniTelaHolograma3D(this, wm, tipo)
            "Mini-tela holografica 3D (${tipo.titulo}) projetada (pass-through ativo)."
        } catch (e: Exception) { "Falha holograma: ${e.message}" }
    }

    private fun anexarViewUnicaNoWindowManager(novaView: android.view.View, params: android.view.WindowManager.LayoutParams) {
        rootContainerView?.let { antiga -> try { wm.removeViewImmediate(antiga) } catch (_: Exception) {} }
        try { if (novaView.parent != null) (novaView.parent as? android.view.ViewGroup)?.removeView(novaView) } catch (_: Exception) {}
        if (!android.provider.Settings.canDrawOverlays(this)) {
            rootContainerView = null
            try { novaView.visibility = android.view.View.GONE } catch (_: Exception) {}
            return
        }
        try {
            wm.addView(novaView, params)
            rootContainerView = novaView
            val naArena = try { com.seuprojeto.copilot.MainActivity.estaNaAbaArena() } catch (_: Exception) { false }
            // Respeita o toggle "Mascote Flutuante": se o usuário desligou, NÃO desenha
            // o robô sobre o app mesmo que o serviço tenha sido revivido por um alarme.
            val prefHab = getSharedPreferences("copilot_prefs", Context.MODE_PRIVATE)
                .getBoolean("mascote_overlay_habilitado", true)
            novaView.visibility = if (naArena || !prefHab) android.view.View.GONE else android.view.View.VISIBLE
        } catch (_: Exception) {
            rootContainerView = null
            try { novaView.visibility = android.view.View.GONE } catch (_: Exception) {}
        }
    }

    override fun onDestroy() {
        try { com.seuprojeto.copilot.ui.design.DynamicIslandPillHudOverlay.removerDynamicPill(this) } catch (_: Exception) {}
        try { fecharMiniTecladoComando() } catch (_: Exception) {}
        try { com.seuprojeto.copilot.ui.design.Hologram3DHudProjector.fecharHologramaSilencioso(if (::wm.isInitialized) wm else null) } catch (_: Exception) {}
        try { com.seuprojeto.copilot.automation.engine.LivingEcosystem247Daemon.encerrar() } catch (_: Exception) {}
        super.onDestroy()
        pararPasseioOcioso()
        motionController?.parar()
        try { realEngine?.encerrar() } catch (_: Exception) {}
        try { cicloVital?.encerrar() } catch (_: Exception) {}
        try { alwaysOnline?.encerrar() } catch (_: Exception) {}
        pararWatchdog()
        try { if (::presenceController.isInitialized) presenceController.stopOrganicIdleLife() } catch (_: Exception) {}
        try { if (::audioEngine.isInitialized) audioEngine.stopWakeWord() } catch (_: Exception) {}
        try { if (wifiLock?.isHeld == true) wifiLock?.release() } catch (_: Exception) {}
        wifiLock = null
        try { if (::interactionController.isInitialized) interactionController.detach() } catch (_: Exception) {}
        try { if (::memoryDb.isInitialized) memoryDb.close() } catch (_: Exception) {}
        runCatching { serviceJob.cancel() }
        mainHandler.removeCallbacksAndMessages(null)
        removerBolha()
        try { wm.removeViewImmediate(rootContainerView ?: rootContainer) } catch (_: Exception) {}
        rootContainerView = null
        try { audioEngine.shutdown() } catch (_: Exception) {}
        instance = null
    }
}
