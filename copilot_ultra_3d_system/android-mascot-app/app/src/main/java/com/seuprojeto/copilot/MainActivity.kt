/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Dashboard AAA 2026/2027 - 4 Abas)
 * DESENVOLVEDOR & AUTOR: Henrique De Carvalho
 * CONTATO / WHATSAPP: +55 (21) 98315-8911
 * E-MAIL: rickjax123@gmail.com
 * PROPRIEDADE INTELECTUAL EXCLUSIVA - TODOS OS DIREITOS RESERVADOS
 * ============================================================================
 */
package com.seuprojeto.copilot

import android.Manifest
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.os.Handler
import android.os.Looper
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import okhttp3.Callback
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException

class MainActivity : AppCompatActivity() {

    private var badgeAnexoView: TextView? = null

    private val seletorArquivoUniversalLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val anexo = com.seuprojeto.copilot.automation.engine.UniversalAttachmentAndAiBridge.importarUriSelecionada(this, uri)
            runOnUiThread {
                if (anexo != null) {
                    badgeAnexoView?.apply {
                        text = "📎 ${anexo.nomeArquivo}  ✕"
                        visibility = android.view.View.VISIBLE
                    }
                } else {
                    badgeAnexoView?.apply {
                        text = "⚠️ Falha ao importar anexo"
                        visibility = android.view.View.VISIBLE
                    }
                }
            }
        }
    }

    companion object {
        @Volatile
        private var instancia: MainActivity? = null

        /** Aba visivel agora (0=Nucleo 1=Arena 2=Mercado 3=Terminal 4=Ajustes). */
        @Volatile
        var abaAtual: Int = 0

        /** O mascote flutuante fica oculto enquanto a vitrine 3D da Arena esta aberta. */
        fun estaNaAbaArena(): Boolean = abaAtual == 1

        /** A tela principal esta viva e pode executar comandos no Terminal real. */
        fun bridgeAtiva(): Boolean = instancia != null

        /** Traz o Terminal para frente (usado pelo mascote antes de tocar e digitar). */
        fun bridgeSelecionarTerminal(): Boolean {
            val a = instancia ?: return false
            a.runOnUiThread { try { a.selectTab(3) } catch (_: Exception) {} }
            return true
        }

        /** Seleciona qualquer aba por indice real (0=Nucleo 1=Arena 2=Mercado 3=Terminal 4=Ajustes). */
        fun bridgeSelecionarAba(index: Int): Boolean {
            val a = instancia ?: return false
            a.runOnUiThread { try { a.selectTab(index) } catch (_: Exception) {} }
            return true
        }

        /** Executa o comando pelo mesmo motor do botao Run (sem simular nada). */
        fun bridgeExecutarComando(cmd: String): Boolean {
            val a = instancia ?: return false
            val executor = a.executorTerminalBridge ?: return false
            a.runOnUiThread { try { executor(cmd) } catch (_: Exception) {} }
            return true
        }

        /** Saida atual do Terminal (para o mascote conferir o resultado real). */
        fun bridgeOutputTerminal(): String =
            try { instancia?.leitorOutputTerminal?.invoke().orEmpty() } catch (_: Exception) { "" }

        /** Devolve ao mascote o campo de comando para digitacao assistida. */
        fun bridgeCampoTerminal(): android.widget.EditText? = instancia?.campoTerminalBridge
    }

    private var executorTerminalBridge: ((String) -> Unit)? = null
    private var leitorOutputTerminal: (() -> String)? = null
    private var campoTerminalBridge: android.widget.EditText? = null

    // Mensagens tecnicas/genéricas do dashboard (escondidas por padrão).
    // Mude para true se quiser rever as telas de desenvolvimento.

    private var currentTab: Int = 0

    /** Reflow sem recriar a Activity: guarda a última orientação aplicada. */
    private var ultimaOrientacaoLandscape: Boolean? = null

    /** Guarda do último modo aplicado na aba Mercado (evita rebuild fantasma no toque). */
    private var ultimoModoMercado: String? = null
    /** Immersive é idempotente: reaplicar a cada toque/resume fazia a tela recortar. */
    private var immersiveAplicado = false

    /** Colunas da Arena — padrão compacto 4 (landscape também 4, tiles mais baixos). */
    private fun colunasArena(): Int = 4

    /** Altura do tile da Arena recalculada na rotação (paisagem mais baixa). */
    private fun alturaTileArena(): Int =
        if (resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) 40 else 46

    private lateinit var tabInicio: android.view.View
    private lateinit var tabArena: android.view.View
    private lateinit var tabMercado: android.view.View
    private lateinit var tabAjustes: android.view.View
    private lateinit var tabTerminal: android.view.View

    private lateinit var tabBtnInicio: TextView
    private lateinit var tabBtnArena: TextView
    private lateinit var tabBtnMercado: TextView
    private lateinit var tabBtnAjustes: TextView
    private lateinit var tabBtnTerminal: TextView

    private lateinit var uiModePill: TextView
    private var ultimoCliqueModoUltraMs: Long = 0L
    private lateinit var txtMascotState: TextView
    private lateinit var txtHeroResumo: TextView
    private lateinit var txtStatusMascote: TextView
    private lateinit var txtStatusXp: TextView
    private lateinit var txtAppList: TextView
    private lateinit var txtTarefasStatus: TextView
    private var telaRefresher: Runnable? = null
    private var periodoMissoes: MissionPeriodo = MissionPeriodo.DIA


    /** Status bar sempre visível; barra de navegação pode minimizar (aparece por gesto). */
    private fun enableImmersiveFullscreen() {
        if (immersiveAplicado) return
        immersiveAplicado = true
        // Layout fullscreen SEM recortar conteudo sob as barras do sistema (nada escondido/cortado).
        WindowCompat.setDecorFitsSystemWindows(window, true)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.show(WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.navigationBars())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Primeira linha: purga alarmes/jobs residuais para o app nunca acordar sozinho.
        runCatching { com.seuprojeto.copilot.automation.engine.CleanStateAndAlarmPurgeEngine.purgarTodosAgendamentosOcultos(this) }
        instancia = this
        // Watchdog v13: intercepta exceções não tratadas e grava diagnóstico em PT-BR.
        runCatching { com.seuprojeto.copilot.automation.engine.CrashRecoveryAndWatchdogEngine.instalarWatchdogGlobal(this) }
        // VSYNC 60–144 Hz + aceleração de GPU na janela principal.
        runCatching { com.seuprojeto.copilot.ui.design.DisplayRefreshRateAndVsyncEngine.habilitarAltaTaxaAtualizacao(this) }
        // Governador autônomo: eco real de bateria, auto-regeneração e permissões.
        runCatching { com.seuprojeto.copilot.automation.engine.AutonomousSelfHealingAndEcoGovernor.iniciarObservadorAutonomo(this) }
        enableImmersiveFullscreen()
        RealTimeSelfHealing.installGlobalCrashShield(this)
        CopilotSettings.init(this)
        // Abrir o app é intenção explícita do humano: libera o portão que o botão
        // "Parar" fechou. Ações na tela continuam exigindo opt-in nos Ajustes.
        try { com.seuprojeto.copilot.automation.engine.CopilotMasterStopController
            .marcarComoAtivoNovamente(this) } catch (_: Exception) {}
        try { com.seuprojeto.copilot.configuracoes.AutoBootstrapConfig.aplicarTudoAutomaticamente(this) } catch (_: Exception) {}
        try { com.seuprojeto.copilot.automation.engine.ZeroConfigAutoBootstrap.inicializarDeFabrica(this) } catch (_: Exception) {}
        HumanIdleWatcher.configure(packageName)

        // (xp_debug removida: sem atalhos de XP para terceiros — evolução é sempre por ações reais)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            androidx.core.content.ContextCompat.checkSelfPermission(
                this, android.Manifest.permission.POST_NOTIFICATIONS
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            androidx.core.app.ActivityCompat.requestPermissions(
                this, arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 101
            )
        }

        // Segurança padrão: sessão encerrada + conta existe + senha exigida → volta para o login
        if (AccountManager.accountExiste(this) && AccountManager.exigirSenha(this) && !AccountManager.sessaoAtiva(this)) {
            startActivity(Intent(this, LoginActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            })
            finish()
            return
        }

        // Onboarding: se o setup ainda nao foi concluido, redireciona
        val onboarded = getSharedPreferences("copilot_prefs", Context.MODE_PRIVATE)
            .getBoolean("onboarding_completed", false)
        if (!onboarded || !Settings.canDrawOverlays(this)) {
            startActivity(Intent(this, OnboardingWizardActivity::class.java))
            finish()
            return
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(CopilotDesignSystem.COLOR_BG)
        }

        root.addView(buildTopAppBar())
        root.addView(android.view.View(this).apply {
            setBackgroundColor(Color.parseColor("#1E293B"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                CopilotDesignSystem.dp(this@MainActivity, 1)
            )
        })
        root.addView(buildTabContentContainer())
        root.addView(buildBottomNavBar())

        setContentView(root)

        // Segunda janela (split-screen) pode pedir para abrir direto no Terminal.
        try {
            val abaForcada = intent.getIntExtra("aba_inicial_forcada", -1)
            if (abaForcada in 0..4) selectTab(abaForcada)
            val abrirAba = intent.getIntExtra("abrir_aba_index", -1)
            if (abrirAba in 0..4) selectTab(abrirAba)
        } catch (_: Exception) {}

        // Android 15 (targetSdk=35) força edge-to-edge: setDecorFitsSystemWindows é ignorado.
        // Sem este inset a barra de abas ficava DENTRO da nav bar do sistema e cada toque
        // abria "Recentes"/Home (a tela parecia recortar sozinha). Reserva o espaço real.
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            val gestos = insets.getInsets(WindowInsetsCompat.Type.systemGestures())
            // statusBars: empurra o cabecalho "Copilot" para baixo do relogio/bateria; respeita nav inferior/lateral.
            val status = insets.getInsets(WindowInsetsCompat.Type.statusBars())
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(
                maxOf(nav.left, gestos.left, bars.left),
                maxOf(status.top, bars.top),
                maxOf(nav.right, gestos.right, bars.right),
                maxOf(nav.bottom, gestos.bottom, bars.bottom, ime.bottom)
            )
            insets
        }
        ViewCompat.requestApplyInsets(root)
        root.requestApplyInsets()

        // Sincroniza UI de todas as abas em tempo real (mascote, gesto, service, etc.)
        CopilotCoreState.registerModeListener { modo ->
            atualizarStatusPainel()
            // CORREÇÃO: reconstruir a aba Mercado a cada evento fazia a tela "recortar"
            // no toque (ScrollView trocada + scroll restaurado depois). Só reconstrói
            // quando o MODO muda de fato e a aba está visível.
            val idModo = modo.name
            if (idModo != ultimoModoMercado && ::tabMercado.isInitialized &&
                tabMercado.visibility == android.view.View.VISIBLE) {
                ultimoModoMercado = idModo
                try { recarregarAbaMercado() } catch (_: Exception) {}
            }
        }

        // Gamificação RollerCoin-style: inicializa rack/bateria e converte uso ativo em XP.
        try {
            val rc = com.seuprojeto.copilot.domain.rpg.RollerCoinStyleRackAndXpEngine
            rc.garantirEstadoInicial(this)
            rc.registrarTempoUsoAtivo(this)
        } catch (_: Exception) {}

        selectTab(0)
        agendarPrimeiraTarefaDoDia()
    }

    /**
     * Autonomia 24/7: uma vez por dia (após o login humano), abre o app de
     * tarefas instalado e inicia o turno. Só quando o usuário permitiu, a
     * acessibilidade está ligada e nada está rodando ainda.
     */
    private fun agendarPrimeiraTarefaDoDia() {
        if (!CopilotSettings.tarefasAuto) return
        if (!isAccessibilityEnabled()) return
        if (TarefasAutomaticas.emAndamento(this)) return
        val prefs = getSharedPreferences("copilot_tarefas_auto", Context.MODE_PRIVATE)
        val chave = "auto_${MissionEngine.hojeSP()}"
        if (prefs.getBoolean(chave, false)) return
        Handler(Looper.getMainLooper()).postDelayed({
            if (isFinishing || isDestroyed) return@postDelayed
            if (TarefasAutomaticas.emAndamento(this)) return@postDelayed
            val msg = TarefasAutomaticas.iniciar(this)
            val abriu = !msg.startsWith("Nenhum") && !msg.startsWith("O app") && !msg.startsWith("Não")
            if (abriu) {
                CicloTrabalho.iniciar(this, 0)
                prefs.edit().putBoolean(chave, true).apply()
                MascotOverlayService.instance?.showBubble("▶️ tarefas de hoje iniciadas")
            }
        }, 4000L)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val abaDestino = intent.getIntExtra("abrir_aba_index", -1)
        if (abaDestino in 0..4) {
            selectTab(abaDestino)
        }
    }

    override fun onDestroy() {
        if (instancia === this) {
            instancia = null
            executorTerminalBridge = null
            leitorOutputTerminal = null
            campoTerminalBridge = null
            abaAtual = 0
            try { com.seuprojeto.copilot.MascotOverlayService.instance?.atualizarVisibilidadePorAba(true) } catch (_: Exception) {}
        }
        telaRefresher?.let { Handler(Looper.getMainLooper()).removeCallbacks(it) }
        telaRefresher = null
        super.onDestroy()
        CopilotCoreState.unregisterModeListener()
    }

    override fun onResume() {
        super.onResume()
        try { aplicarTemaGlobalEmTodoApp() } catch (_: Exception) {}
        enableImmersiveFullscreen()
        garantirOverlayFlutuante()
        // App visível: remove a notificação fixa da bandeja (fica só em segundo plano).
        try { MascotOverlayService.ocultarNotificacaoFixa() } catch (_: Exception) {}
        // Volta do background: oculta só na Arena, mostra nas demais abas.
        try {
            val sp = getSharedPreferences("copilot_prefs", Context.MODE_PRIVATE)
            val modoAtivo = sp.getBoolean("modo_mestre_unificado_ativo", true)
            val overlayHab = sp.getBoolean("mascote_overlay_habilitado", true)
            val mostrar = modoAtivo && overlayHab && (abaAtual != 1) && android.provider.Settings.canDrawOverlays(this)
            MascotOverlayService.instance?.atualizarVisibilidadePorAba(mostrar)
        } catch (_: Exception) {}
        atualizarStatusPainel()
        // Reavalia bateria/temperatura (eco real) ao voltar para o app.
        runCatching { com.seuprojeto.copilot.automation.engine.AutonomousSelfHealingAndEcoGovernor.avaliarEstadoTermicoEBateria(this) }
        // Retoma o stream em milissegundos do ativo em foco após voltar do background.
        runCatching { com.seuprojeto.copilot.ui.design.Mt5ProfitMarketSuiteBuilder.retomarStreamFocado(this) }
        // Retoma o radar de liquidações se ele já estava ativo antes de minimizar.
        runCatching { com.seuprojeto.copilot.automation.engine.RealtimeLiquidationRadarEngine.retomarRadar(this) }
        runCatching { com.seuprojeto.copilot.domain.rpg.RollerCoinStyleRackAndXpEngine.registrarTempoUsoAtivo(this) }
        runCatching {
            com.seuprojeto.copilot.automation.engine.RealtimeLivePulseClockEngine.definirCallbackPrecoRapido {
                runCatching { com.seuprojeto.copilot.ui.design.Mt5ProfitMarketSuiteBuilder.atualizarPrecoRapidoFocado(this@MainActivity) }
            }
            com.seuprojeto.copilot.automation.engine.RealtimeLivePulseClockEngine.definirCallbackAtualizacaoMercado {
                Thread {
                    runCatching {
                        val quotes = MarketData.fetchQuotes(false, this@MainActivity)
                        val prefs = getSharedPreferences("copilot_setup_prefs", Context.MODE_PRIVATE)
                        val customAtivos = carregarAtivosCustomMercado(prefs)
                        val quotesCustom = mutableMapOf<String, MarketData.Quote>()
                        customAtivos.forEach { (simbolo, _, yahoo) ->
                            if (yahoo.isNotBlank()) runCatching { MarketData.fetchQuoteCustom(simbolo, yahoo) }.getOrNull()?.let { quotesCustom[simbolo.uppercase()] = it }
                        }
                        val ativosBase = MarketData.UNIVERSO.entries.flatMap { (grupo, lista) ->
                            lista.map { (nome, _) ->
                                val q = quotes[nome] ?: quotesCustom[nome.uppercase()]
                                com.seuprojeto.copilot.ui.design.AtivoGridLinha(nome, grupo, q?.let { fmtPreco(it.preco) } ?: "--", q?.let { "%.2f%%".format(it.variacaoPct) } ?: "--", if ((q?.variacaoPct ?: 0.0) >= 0.0) "Momentum" else "Pressao")
                            }
                        }
                        val ativosCustom = customAtivos.filter { c -> ativosBase.none { it.simbolo.equals(c.first, true) } }.map { (nome, categoria, yahoo) ->
                            val q = quotes[nome] ?: quotesCustom[nome.uppercase()] ?: if (yahoo.isBlank()) null else runCatching { MarketData.fetchQuoteCustom(nome, yahoo) }.getOrNull()
                            com.seuprojeto.copilot.ui.design.AtivoGridLinha(nome, categoria.ifBlank { "CUSTOM" }, q?.let { fmtPreco(it.preco) } ?: "--", q?.let { "%.2f%%".format(it.variacaoPct) } ?: "--", if (q == null) "Sem dado" else if (q.variacaoPct >= 0.0) "Momentum" else "Pressao")
                        }
                        val ativos = (ativosBase + ativosCustom).distinctBy { it.simbolo.trim().uppercase() }
                        runOnUiThread { com.seuprojeto.copilot.ui.design.Mt5ProfitMarketSuiteBuilder.atualizarValoresAoVivoSemScroll(this@MainActivity, ativos) }
                        runCatching { com.seuprojeto.copilot.ui.design.Mt5ProfitMarketSuiteBuilder.atualizarGraficoTempoReal(this@MainActivity, false) }
                    }
                }.start()
            }
            com.seuprojeto.copilot.automation.engine.RealtimeLivePulseClockEngine.iniciarPulsoTempoReal(this)
        }
    }

    /**
     * Entra no modo Picture-in-Picture: a janela vira a mini tela flutuante
     * (estilo YouTube Premium) e continua exibindo o Terminal ao vivo.
     */
    fun entrarModoPip(): Boolean {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O) return false
        return try {
            val params = android.app.PictureInPictureParams.Builder()
                .setAspectRatio(android.util.Rational(16, 9))
                .build()
            enterPictureInPictureMode(params)
        } catch (_: Exception) { false }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        // Na mini tela o conteúdo já é reduzido pelo sistema; mantém o Terminal legível.
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == com.seuprojeto.copilot.automation.engine.UserConfirmedPermissionsWizard.REQ_RUNTIME ||
            requestCode == com.seuprojeto.copilot.automation.engine.UserConfirmedPermissionsWizard.REQ_STORAGE
        ) {
            try {
                com.seuprojeto.copilot.automation.engine.UserConfirmedPermissionsWizard
                    .continuarAposRespostaRuntime(this)
            } catch (_: Exception) {}
        }
    }

    override fun onPause() {
        // App indo para segundo plano: reativa a notificação mínima do serviço.
        try { MascotOverlayService.restaurarNotificacaoFixa() } catch (_: Exception) {}
        runCatching { com.seuprojeto.copilot.automation.engine.RealtimeLivePulseClockEngine.pausarPulsoTempoReal() }
        // Encerra o stream em milissegundos ao minimizar (bateria/dados).
        runCatching { com.seuprojeto.copilot.automation.engine.MultiAssetRealtimeStreamEngine.pararStream() }
        runCatching { com.seuprojeto.copilot.automation.engine.RealtimeLiquidationRadarEngine.pararRadar() }
        try {
            val tm = terminalTabManager
            if (tm != null) {
                val abas = tm.listarAbas()
                val nomes = abas.toMap()
                com.seuprojeto.copilot.automation.engine.AutoSessionResumeAndEasyCommands.salvarEstadoAutomatico(this, tm.abaAtivaId, tm.mapearLogs(), nomes)
            }
        } catch (_: Exception) {}
        // Ao sair do app direto da aba Arena, mostra o mascote flutuante na Home.
        try {
            val sp = getSharedPreferences("copilot_prefs", Context.MODE_PRIVATE)
            val modoAtivo = sp.getBoolean("modo_mestre_unificado_ativo", true)
            val overlayHab = sp.getBoolean("mascote_overlay_habilitado", true)
            if (modoAtivo && overlayHab && android.provider.Settings.canDrawOverlays(this)) {
                MascotOverlayService.instance?.atualizarVisibilidadePorAba(true)
            }
        } catch (_: Exception) {}
        super.onPause()
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        try {
            // Reflow suave SEM reiniciar a Activity: o terminal, o áudio e o serviço
            // do mascote permanecem exatamente onde estão (configChanges no Manifest).
            val isLandscape = newConfig.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
            val mudouOrientacao = ultimaOrientacaoLandscape != isLandscape
            ultimaOrientacaoLandscape = isLandscape

            // 1) Recalcula colunas/altura da Arena quando a orientação realmente muda.
            if (mudouOrientacao && ::tabArena.isInitialized && tabArena.visibility == android.view.View.VISIBLE) {
                recarregarAbaArena()
            }

            // 2) Gráfico: ajusta altura direto no layout, sem recriar o View (mantém candles/zoom).
            if (::tabMercado.isInitialized && tabMercado.visibility == android.view.View.VISIBLE) {
                val alturaDp = if (isLandscape) 150 else 220
                val alturaPx = CopilotDesignSystem.dp(this, alturaDp)
                (tabMercado as? android.view.ViewGroup)?.let { group ->
                    percorrerEAdjustarGrafico(group, alturaPx)
                }
            }

            // 3) Limites da janela do mascote acompanham a nova orientação sem parar áudio.
            try { MascotOverlayService.instance?.recalcularLimitesJanela() } catch (_: Exception) {}

            // Reavalia insets da nova orientação (uma vez) — sem recortar o conteúdo.
            immersiveAplicado = false
            findViewById<android.view.View>(android.R.id.content)?.requestLayout()
            window?.decorView?.post { enableImmersiveFullscreen() }
        } catch (_: Exception) {}
    }

    /** Ajusta somente a altura do MiniChartView recursivamente, preservando seus dados. */
    private fun percorrerEAdjustarGrafico(group: android.view.ViewGroup, alturaPx: Int) {
        for (i in 0 until group.childCount) {
            val filho = group.getChildAt(i)
            if (filho is com.seuprojeto.copilot.MiniChartView) {
                val lp = filho.layoutParams
                if (lp != null && lp.height != alturaPx) {
                    lp.height = alturaPx
                    filho.layoutParams = lp
                    filho.postInvalidateOnAnimation()
                }
            } else if (filho is android.view.ViewGroup) {
                percorrerEAdjustarGrafico(filho, alturaPx)
            }
        }
    }

    // =====================================================================
    // Top App Bar
    // =====================================================================
    private fun buildTopAppBar(): LinearLayout {
        // Cabeçalho enxuto de 44dp: selo + "Copilot" + status discreto.
        return try {
            com.seuprojeto.copilot.ui.design.CopilotProPolishSystem
                .criarCabecalhoSuperiorProfissional(this, statusOnline = true)
        } catch (_: Exception) {
            LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundColor(Color.parseColor("#070B14"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    CopilotDesignSystem.dp(this@MainActivity, 44)
                )
            }
        }
    }

    // =====================================================================
    // Container das 4 abas + bottom nav bar
    // =====================================================================
    private fun buildTabContentContainer(): FrameLayout {
        val frame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0
            ).apply { weight = 1f }
        }

        tabInicio = buildTabInicio()
        tabArena = buildTabArenaRpgContent()
        tabMercado = buildTabMercadoSave()
        tabAjustes = buildScrollTabOf(buildTabAjustesContent())
        tabTerminal = buildScrollTabOf(buildTabTerminalContent()).apply { layoutParams = android.widget.FrameLayout.LayoutParams(android.widget.FrameLayout.LayoutParams.MATCH_PARENT, android.widget.FrameLayout.LayoutParams.MATCH_PARENT) }

        frame.addView(tabInicio)
        frame.addView(tabArena)
        frame.addView(tabMercado)
        frame.addView(tabAjustes)
        frame.addView(tabTerminal)
        return frame
    }

    private fun buildBottomNavBar(): LinearLayout {
        // Barra profissional de 42dp: rótulos limpos + indicador ciano inferior.
        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor(com.seuprojeto.copilot.ui.design.CopilotProPolishSystem.COR_BARRA))
            setPadding(
                CopilotDesignSystem.dp(this@MainActivity, 4), 0,
                CopilotDesignSystem.dp(this@MainActivity, 4), 0
            )
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                CopilotDesignSystem.dp(this@MainActivity, com.seuprojeto.copilot.ui.design.CopilotProPolishSystem.ALTURA_ABAS_DP)
            )
        }
        tabBtnInicio = buildTabButton("Núcleo", 0)
        tabBtnArena = buildTabButton("Arena", 1)
        tabBtnTerminal = buildTabButton("Terminal", 3)
        tabBtnMercado = buildTabButton("Mercado", 2)
        tabBtnAjustes = buildTabButton("Ajustes", 4)

        nav.addView(tabBtnInicio, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        nav.addView(tabBtnArena, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        nav.addView(tabBtnTerminal, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        nav.addView(tabBtnMercado, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        nav.addView(tabBtnAjustes, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        return nav
    }

    private fun buildTabButton(label: String, tabIndex: Int): TextView = TextView(this).apply {
        text = label
        textSize = 11.5f
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
        includeFontPadding = false
        gravity = Gravity.CENTER
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
        com.seuprojeto.copilot.ui.design.CopilotProPolishSystem.aplicarEstadoAba(this@MainActivity, this, false)
        setOnClickListener { selectTab(tabIndex) }
    }

    private fun selectTab(index: Int) {
        currentTab = index
        abaAtual = index
        tabInicio.visibility = if (index == 0) android.view.View.VISIBLE else android.view.View.GONE
        tabArena.visibility = if (index == 1) android.view.View.VISIBLE else android.view.View.GONE
        tabMercado.visibility = if (index == 2) android.view.View.VISIBLE else android.view.View.GONE
        tabTerminal.visibility = if (index == 3) android.view.View.VISIBLE else android.view.View.GONE
        tabAjustes.visibility = if (index == 4) android.view.View.VISIBLE else android.view.View.GONE

        val polish = com.seuprojeto.copilot.ui.design.CopilotProPolishSystem
        polish.aplicarEstadoAba(this, tabBtnInicio, index == 0)
        polish.aplicarEstadoAba(this, tabBtnArena, index == 1)
        polish.aplicarEstadoAba(this, tabBtnMercado, index == 2)
        polish.aplicarEstadoAba(this, tabBtnTerminal, index == 3)
        polish.aplicarEstadoAba(this, tabBtnAjustes, index == 4)

        // Arena tem vitrine 3D própria: esconde o overlay flutuante para não duplicar o mascote.
        try {
            com.seuprojeto.copilot.MascotOverlayService.instance
                ?.atualizarVisibilidadePorAba(index != 1)
        } catch (_: Exception) {}
    }

    // =====================================================================
    // ABA 1: NÚCLEO
    // =====================================================================
    /** Card recolhível simples: título clicável abre/fecha o conteúdo. */
    private fun collapsibleOf(
        titulo: String,
        expandidoInicial: Boolean,
        conteudo: android.view.View
    ): android.view.View {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        var expandido = expandidoInicial
        val cabecalho = TextView(this).apply {
            text = titulo
            textSize = 13f
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(CopilotDesignSystem.COLOR_PRIMARY)
            setPadding(22, CopilotDesignSystem.dp(this@MainActivity, 12), 22, CopilotDesignSystem.dp(this@MainActivity, 12))
        }
        conteudo.visibility = if (expandido) android.view.View.VISIBLE else android.view.View.GONE
        cabecalho.setOnClickListener {
            expandido = !expandido
            conteudo.visibility = if (expandido) android.view.View.VISIBLE else android.view.View.GONE
        }
        root.addView(cabecalho)
        root.addView(conteudo)
        return root
    }

    private fun buildTabInicio(): android.view.View {
        val scroll = StableScrollView(this).apply {
            setBackgroundColor(CopilotDesignSystem.COLOR_BG)
            isFillViewport = true
        }
        val nucleoView = com.seuprojeto.copilot.ui.design.NucleoDevCheckProBuilder.construirAbaNucleoDevCheck(
            context = this,
            onAlternarMascote = {
                selectTab(1)
            },
            onFalarAgora = {
            try { MascotOverlayService.instance?.falarAgora() } catch (_: Exception) { aviso("Voz indisponivel no momento.") }
        }
        )
        scroll.addView(nucleoView)
        val content = scroll.getChildAt(0)
        return if (content != null) com.seuprojeto.copilot.ui.design.StandardTabScrollWrapper.aplicarBarraLateralEmScrollView(this, scroll, content, android.graphics.Color.TRANSPARENT, com.seuprojeto.copilot.ui.design.ArenaLiveDimensionBackgroundView(this)) else scroll
    }
    // =====================================================================
    // ABA 2: ARENA RPG
    // =====================================================================
    // =====================================================================
    // ABA 2: ARENA RPG
    // =====================================================================
    /** Wrapper de rolagem para abas de conteúdo simples. */
    private fun buildScrollTabOf(content: LinearLayout): android.view.View {
        return com.seuprojeto.copilot.ui.design.StandardTabScrollWrapper.envolverAbaComScrollPadrao(
            context = this,
            conteudoAba = content,
            exibirBotaoRapido = true,
            corFundo = android.graphics.Color.TRANSPARENT,
            viewFundoFixa = com.seuprojeto.copilot.ui.design.ArenaLiveDimensionBackgroundView(this)
        )
    }

    private fun buildTabArenaRpgContent(): android.view.View {
        val previewAvatar = MascotAvatarView(this).apply {
            runCatching { aplicarAparenciaSalva() }
            isClickable = false
            isFocusable = false
        }
        val arenaView = com.seuprojeto.copilot.ui.design.ArenaPs5QuantumHubBuilder.construirArenaPs5Completa(
            context = this,
            previewAvatarView = previewAvatar,
            onSincronizarOverlay = {
                try { MascotOverlayService.instance?.aplicarConfiguracoes() } catch (_: Exception) {}
                try { com.seuprojeto.copilot.automation.engine.RealtimeNotificationCommandCenter.atualizarNotificacaoAgora(this) } catch (_: Exception) {}
            }
        )
        val bgArena = (arenaView.tag as? com.seuprojeto.copilot.ui.design.ArenaLiveDimensionBackgroundView)
        val wrapped = com.seuprojeto.copilot.ui.design.StandardTabScrollWrapper.envolverAbaComScrollPadrao(
            context = this,
            conteudoAba = arenaView,
            exibirBotaoRapido = true,
            corFundo = android.graphics.Color.TRANSPARENT,
            viewFundoFixa = bgArena
        )
        if (bgArena != null) {
            wrapped.setOnTouchListener { _, ev ->
                if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN || ev.actionMasked == android.view.MotionEvent.ACTION_MOVE) {
                    bgArena.registrarPulsoToque(ev.x, ev.y)
                }
                false
            }
        }
        return wrapped
    }


    // buildGenderButton REMOVIDO — agora usa createPillButton padronizado

    // =====================================================================
    // ABA 3: MERCADO UNIVERSAL — cotações, candles, calendário e notícias REAIS
    // =====================================================================

    private var mercadoGeracao = 0
    private fun fmtPreco(v: Double): String = when {
        v >= 1000 -> "%,.0f".format(v)
        v >= 100 -> "%,.2f".format(v)
        else -> "%.4f".format(v)
    }

    private fun carregarAtivosCustomMercado(prefs: android.content.SharedPreferences): List<Triple<String, String, String>> {
        val raw = prefs.getString("mercado_custom_ativos_json", "[]").orEmpty()
        return runCatching {
            val arr = org.json.JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val s = o.optString("s", "").trim().uppercase()
                if (s.isBlank()) return@mapNotNull null
                Triple(s, o.optString("c", "CUSTOM").trim().uppercase().ifBlank { "CUSTOM" }, o.optString("y", "").trim())
            }
        }.getOrElse { emptyList() }
    }

    private fun salvarAtivosCustomMercado(prefs: android.content.SharedPreferences, itens: List<Triple<String, String, String>>) {
        val arr = org.json.JSONArray()
        itens.distinctBy { it.first.uppercase() }.forEach { (s, c, y) ->
            arr.put(org.json.JSONObject().put("s", s).put("c", c).put("y", y))
        }
        prefs.edit().putString("mercado_custom_ativos_json", arr.toString()).apply()
    }

    private fun adicionarAtivoCustomMercado(prefs: android.content.SharedPreferences, simbolo: String, categoria: String, yahoo: String) {
        val atual = carregarAtivosCustomMercado(prefs).toMutableList()
        val s = simbolo.trim().uppercase()
        if (s.isBlank()) return
        atual.removeAll { it.first.equals(s, true) }
        atual.add(Triple(s, categoria.trim().uppercase().ifBlank { "CUSTOM" }, yahoo.trim()))
        salvarAtivosCustomMercado(prefs, atual)
    }

    private fun removerAtivoCustomMercado(prefs: android.content.SharedPreferences, simbolo: String) {
        val atual = carregarAtivosCustomMercado(prefs).filterNot { it.first.equals(simbolo, true) }
        salvarAtivosCustomMercado(prefs, atual)
    }

    private fun buildTabMercadoSave(): android.view.View {
        val scroll = StableScrollView(this).apply { setBackgroundColor(CopilotDesignSystem.COLOR_BG) }
        val geracao = ++mercadoGeracao
        val quotes = runCatching { MarketData.obterQuotesCached(this) }.getOrElse { emptyMap() }
        val prefs = getSharedPreferences("copilot_setup_prefs", Context.MODE_PRIVATE)
        val customAtivos = carregarAtivosCustomMercado(prefs)
        val customSimbolos = customAtivos.map { it.first.uppercase() }.toSet()
        val simboloFoco = prefs.getString("foco_ativo", null).orEmpty().ifBlank {
            MarketData.UNIVERSO.values.firstOrNull()?.firstOrNull()?.first.orEmpty()
        }
        val tfAtual = prefs.getString("tf_ativo", "1d") ?: "1d"
        val quotesCustom = mutableMapOf<String, MarketData.Quote>()
        customAtivos.forEach { (simbolo, _, yahoo) ->
            if (yahoo.isNotBlank()) {
                runCatching { MarketData.fetchQuoteCustom(simbolo, yahoo) }.getOrNull()?.let { quotesCustom[simbolo.uppercase()] = it }
            }
        }
        val ativosBase = MarketData.UNIVERSO.entries.flatMap { (grupo, lista) ->
            lista.map { (nome, _) ->
                val q = quotes[nome] ?: quotesCustom[nome.uppercase()]
                com.seuprojeto.copilot.ui.design.AtivoGridLinha(
                    simbolo = nome,
                    categoria = grupo,
                    precoFormatado = q?.let { fmtPreco(it.preco) } ?: "--",
                    variacaoPct = q?.let { "%.2f%%".format(it.variacaoPct) } ?: "--",
                    momentumSinal = if ((q?.variacaoPct ?: 0.0) >= 0.0) "Momentum" else "Pressao"
                )
            }
        }
        val ativosCustom = customAtivos
            .filter { c -> ativosBase.none { it.simbolo.equals(c.first, true) } }
            .map { (nome, categoria, yahoo) ->
                val q = quotes[nome] ?: quotesCustom[nome.uppercase()] ?: if (yahoo.isBlank()) null else runCatching { MarketData.fetchQuoteCustom(nome, yahoo) }.getOrNull()
                com.seuprojeto.copilot.ui.design.AtivoGridLinha(
                    simbolo = nome,
                    categoria = categoria.ifBlank { "CUSTOM" },
                    precoFormatado = q?.let { fmtPreco(it.preco) } ?: "--",
                    variacaoPct = q?.let { "%.2f%%".format(it.variacaoPct) } ?: "--",
                    momentumSinal = if (q == null) "Sem dado" else if (q.variacaoPct >= 0.0) "Momentum" else "Pressao"
                )
            }
        val ativos = (ativosBase + ativosCustom).distinctBy { it.simbolo.trim().uppercase() }
        val chartView = MiniChartView(this, simboloFoco).apply {
            // Scroll infinito para o passado: ao encostar ~50 velas da borda esquerda,
            // baixa até 1.000 candles anteriores em segundo plano (cache até 6.000).
            onCarregarMaisHistoricoListener = { primeiroTsMs ->
                val simAtual = com.seuprojeto.copilot.ui.design.Mt5ProfitMarketSuiteBuilder
                    .obterAtivoFocado(this@MainActivity, simboloFoco)
                    .ifBlank { simboloFoco }
                val tfCarregar = MarketData.timeframeIdCanonico(
                    prefs.getString("tf_ativo", tfAtual) ?: tfAtual
                )
                val yahooOvr = customAtivos.firstOrNull { it.first.equals(simAtual, true) }?.third
                val geracaoSolicitada = mercadoGeracao

                Thread {
                    val loteAntigo = runCatching {
                        MarketData.fetchCandlesAnteriores(simAtual, tfCarregar, primeiroTsMs, yahooOvr)
                    }.getOrNull()
                    runOnUiThread {
                        if (geracaoSolicitada == mercadoGeracao && !isFinishing && !isDestroyed) {
                            if (loteAntigo != null && loteAntigo.valido && loteAntigo.times.isNotEmpty()) {
                                anexarCandlesPassadosNoInicio(
                                    loteAntigo.open, loteAntigo.high, loteAntigo.low,
                                    loteAntigo.close, loteAntigo.volume, loteAntigo.times
                                )
                            } else {
                                anexarCandlesPassadosNoInicio(
                                    emptyList(), emptyList(), emptyList(),
                                    emptyList(), emptyList(), emptyList()
                                )
                            }
                        }
                    }
                }.start()
            }
        }
        val mercado = com.seuprojeto.copilot.ui.design.Mt5ProfitMarketSuiteBuilder.construirPaginaMercadoMt5Profit(
            context = this,
            scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main),
            chartView = chartView,
            ativosDinamicos = ativos,
            ativosCustomSimbolos = customSimbolos,
            onSelecionarAtivo = { simbolo ->
                prefs.edit().putString("foco_ativo", simbolo).apply()
                runCatching { com.seuprojeto.copilot.domain.rpg.RollerCoinStyleRackAndXpEngine.registrarAtividadeComPoder(this, "Análise de Mercado", 60, 6, 5) }
                recarregarAbaMercado()
            },
            onAdicionarAtivo = { simbolo, categoria, yahoo ->
                adicionarAtivoCustomMercado(prefs, simbolo, categoria, yahoo)
                recarregarAbaMercado()
            },
            onRemoverAtivo = { simbolo ->
                removerAtivoCustomMercado(prefs, simbolo)
                recarregarAbaMercado()
            },
            onTrocarTimeframe = { tf ->
                prefs.edit().putString("tf_ativo", com.seuprojeto.copilot.MarketData.timeframeIdCanonico(tf)).apply()
                runCatching { com.seuprojeto.copilot.domain.rpg.RollerCoinStyleRackAndXpEngine.registrarAtividadeComPoder(this, "Análise de Mercado", 60, 6, 5) }
                recarregarAbaMercado()
            },
            onTrocarFormato = { fmt ->
                com.seuprojeto.copilot.ui.design.TradingViewProFeaturesEngine.formatoAtual = when (fmt) {
                    "Heikin" -> com.seuprojeto.copilot.ui.design.FormatoGraficoTv.HEIKIN_ASHI
                    "Área", "Area" -> com.seuprojeto.copilot.ui.design.FormatoGraficoTv.AREA_LINHA
                    "Barras" -> com.seuprojeto.copilot.ui.design.FormatoGraficoTv.BARRAS_OHLC
                    else -> com.seuprojeto.copilot.ui.design.FormatoGraficoTv.CANDLES
                }
                chartView.invalidate(); aviso("Formato $fmt")
            },
            onAtualizarMercado = { recarregarAbaMercado() },
            onFeedbackStatus = { msg -> aviso(msg) },
            timeframeAtivo = tfAtual
        )
        scroll.removeAllViews(); scroll.addView(mercado)

        // Cotações frescas em segundo plano (a abertura usou só o cache instantâneo).
        Thread {
            runCatching {
                val freshQuotes = MarketData.fetchQuotes(false, this@MainActivity)
                if (freshQuotes.isNotEmpty()) {
                    val freshAtivos = MarketData.UNIVERSO.entries.flatMap { (grupo, lista) ->
                        lista.map { (nome, _) ->
                            val q = freshQuotes[nome]
                            com.seuprojeto.copilot.ui.design.AtivoGridLinha(
                                simbolo = nome,
                                categoria = grupo,
                                precoFormatado = q?.let { fmtPreco(it.preco) } ?: "--",
                                variacaoPct = q?.let { "%.2f%%".format(it.variacaoPct) } ?: "--",
                                momentumSinal = if ((q?.variacaoPct ?: 0.0) >= 0.0) "Momentum" else "Pressao"
                            )
                        }
                    }
                    runOnUiThread {
                        if (geracao == mercadoGeracao && !isFinishing && !isDestroyed) {
                            com.seuprojeto.copilot.ui.design.Mt5ProfitMarketSuiteBuilder.atualizarValoresAoVivoSemScroll(this@MainActivity, freshAtivos)
                        }
                    }
                }
            }
        }.start()

        // Velas e pivôs reais do ativo/timeframe em foco — carregamento fora da UI thread.
        Thread {
            val yahooOverride = customAtivos.firstOrNull { it.first.equals(simboloFoco, true) }?.third?.takeIf { it.isNotBlank() }
            val candles = runCatching { MarketData.fetchCandles(simboloFoco, tfAtual, force = false, yahooSymbolOverride = yahooOverride, context = this@MainActivity) }.getOrNull()
                ?: return@Thread
            if (!candles.valido) return@Thread
            val rotulo = runCatching { MarketData.timeframe(candles.timeframe).rotulo }.getOrDefault(tfAtual.uppercase())
            Handler(Looper.getMainLooper()).post {
                if (geracao != mercadoGeracao || isFinishing || isDestroyed) return@post
                runCatching {
                    chartView.atualizarSimbolo(simboloFoco)
                    chartView.setCandles(
                        candles.open, candles.high, candles.low, candles.close,
                        candles.volume, candles.times, candles.fonte, rotulo
                    )
                    com.seuprojeto.copilot.ui.design.TraderInstitutionalToolsAddon.atualizarPivos(
                        mercado, candles.high.last(), candles.low.last(), candles.close.last()
                    )
                    chartView.postInvalidate()
                }
            }
        }.start()
        val content = scroll.getChildAt(0)
        return if (content != null) com.seuprojeto.copilot.ui.design.StandardTabScrollWrapper.aplicarBarraLateralEmScrollView(this, scroll, content, android.graphics.Color.TRANSPARENT, com.seuprojeto.copilot.ui.design.ArenaLiveDimensionBackgroundView(this)) else scroll
    }

    /** Recarrega a aba Mercado (mantém a seleção da aba atual). */
    private fun recarregarAbaMercado() {
        val parent = tabMercado.parent as? FrameLayout ?: return
        // Mantém a posição de rolagem: trocar timeframe/ativo não deve voltar ao topo
        val scrollInterno = (tabMercado as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).map { g.getChildAt(it) }.filterIsInstance<ScrollView>().firstOrNull() ?: g.findViewWithTag<ScrollView>("scroll_interno") }
        val scrollAnterior = scrollInterno?.scrollY ?: tabMercado.scrollY
        val novo = buildTabMercadoSave()
        // Sem flash: adiciona a nova aba por cima e só depois remove a antiga
        parent.addView(novo)
        parent.removeView(tabMercado)
        tabMercado = novo
        selectTab(currentTab)
        novo.post { val si = (novo as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).map { g.getChildAt(it) }.filterIsInstance<ScrollView>().firstOrNull() }; (si ?: (novo as? ScrollView))?.scrollTo(0, scrollAnterior) }
    }

    /** Envia comando de texto livre para o Hub (/neural/executar). */
    private fun abrirMetaTrader() {
        try {
            val corretora = BrokerAppsDetector.detectar(this).firstOrNull()
            if (corretora != null) {
                BrokerAppsDetector.abrir(this, corretora.pacote)
            } else {
                aviso("Plataforma de negociação não encontrada neste aparelho.")
            }
        } catch (_: Exception) {
            aviso("Não foi possível abrir a plataforma de negociação.")
        }
    }

    // ========== ABA TERMINAL / AGENTE / MCP / PC / ANDROID ==========
    private var terminalTabManager: com.seuprojeto.copilot.ui.design.MultiTabTerminalManager? = null
    private var terminalHeaderHandles: com.seuprojeto.copilot.ui.design.TerminalHeaderHandles? = null
    /** Sugestão contextual chamada ao abrir a aba Terminal (preenchida em buildTabTerminalContent). */
    /** Próximos passos em 1 toque, atualizados após cada comando do Terminal. */
    private var terminalAjudaAberta = false
    private fun appendTerminalLog(line: String) {
        val ts = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date())
        val txt = "[" + ts + "] " + line + "\n"
        val mgr = terminalTabManager
        if (mgr != null) {
            val aba = mgr.obterAbaAtiva()
            aba.bufferSaida.append(txt)
            if (aba.bufferSaida.length > 12000) aba.bufferSaida.delete(0, aba.bufferSaida.length - 9000)
            try {
                val abas = mgr.listarAbas(); val nomes = abas.toMap()
                com.seuprojeto.copilot.automation.engine.AutoSessionResumeAndEasyCommands.salvarEstadoAutomatico(this, mgr.abaAtivaId, mgr.mapearLogs(), nomes)
            } catch (_: Exception) {}
        }
    }
    private fun terminalLogText(): String {
        val mgr = terminalTabManager ?: return ""
        return mgr.obterAbaAtiva().bufferSaida.toString()
    }
    private fun clearTerminalLog() {
        val mgr = terminalTabManager ?: return
        mgr.obterAbaAtiva().bufferSaida.clear()
    }

    private val terminalHistory = mutableListOf<String>()

    private fun buildTabTerminalContent(): LinearLayout {
        val v = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
            setPadding(CopilotDesignSystem.dp(this@MainActivity,14), CopilotDesignSystem.dp(this@MainActivity,12), CopilotDesignSystem.dp(this@MainActivity,14), CopilotDesignSystem.dp(this@MainActivity,8))
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
        }

        val temaTerminal = com.seuprojeto.copilot.ui.design.AppGlobalThemeEngine.obterTemaAtual(this)
        fun card(): LinearLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = android.graphics.drawable.GradientDrawable().apply {
                if (temaTerminal.isLight) {
                    setColor(temaTerminal.bgCard())
                    setStroke(CopilotDesignSystem.dp(this@MainActivity,1), temaTerminal.borderCard())
                } else {
                    setColor(android.graphics.Color.argb(175, 15, 23, 36))
                    setStroke(CopilotDesignSystem.dp(this@MainActivity,1), Color.parseColor("#1E2D42"))
                }
                cornerRadius = CopilotDesignSystem.dp(this@MainActivity,16).toFloat()
            }
            setPadding(CopilotDesignSystem.dp(this@MainActivity,14), CopilotDesignSystem.dp(this@MainActivity,14), CopilotDesignSystem.dp(this@MainActivity,14), CopilotDesignSystem.dp(this@MainActivity,14))
            layoutParams = LinearLayout.LayoutParams(-1,-2).apply { bottomMargin = CopilotDesignSystem.dp(this@MainActivity,12) }
        }
        fun label(t:String, sz:Float=12f, c:Int=CopilotDesignSystem.COLOR_TEXT_MUTED, bold:Boolean=false): TextView = TextView(this).apply {
            text=t; textSize=sz; setTextColor(c); if(bold) setTypeface(typeface, android.graphics.Typeface.BOLD); setLineSpacing(0f,1.2f)
        }

        val terminalHeader = com.seuprojeto.copilot.ui.design.TerminalRealHeaderBuilder.criarCabecalhoTerminalReal(this) { novoModelo ->
            appendTerminalLog("[IA] Modelo ativo alterado para: $novoModelo")
        }
        terminalHeaderHandles = terminalHeader
        v.addView(terminalHeader.container)

        val ide = card()
        var outRef: TextView? = null
        var registrarEstadoTerminalFn: (() -> Unit)? = null
        val tabMgr = com.seuprojeto.copilot.ui.design.MultiTabTerminalManager(this, { aba ->
            try { outRef?.text = if (aba.bufferSaida.isEmpty()) "Pronto. Envie sua pergunta ou comando." else aba.bufferSaida.toString().takeLast(12000) } catch (_: Exception) {}
            registrarEstadoTerminalFn?.invoke()
        }, { registrarEstadoTerminalFn?.invoke() })
        terminalTabManager = tabMgr
        ide.addView(tabMgr.viewBarraAbas)
        val tabsRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; layoutParams = LinearLayout.LayoutParams(-1,-2).apply { topMargin = CopilotDesignSystem.dp(this@MainActivity,2) } }
        val out = TextView(this).apply {
            text = "Pronto. Envie sua pergunta ou comando."
            textSize = 12f; typeface = android.graphics.Typeface.MONOSPACE
            setTextColor(if (temaTerminal.isLight) temaTerminal.textPrimary() else Color.parseColor("#B7F7C6"))
            setPadding(CopilotDesignSystem.dp(this@MainActivity,12), CopilotDesignSystem.dp(this@MainActivity,12), CopilotDesignSystem.dp(this@MainActivity,12), CopilotDesignSystem.dp(this@MainActivity,12))
            setTextIsSelectable(true)
            movementMethod = android.text.method.LinkMovementMethod.getInstance()
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            setLineSpacing(0f, 1.18f)
        }
        outRef = out
        var alturaTerminalPct = getSharedPreferences("copilot_terminal_ui", MODE_PRIVATE).getFloat("altura_pct", 0.16f).coerceIn(0.12f, 0.72f)
        lateinit var outScroll: ScrollView
        fun aplicarAlturaTerminal() {
            val h = (resources.displayMetrics.heightPixels * alturaTerminalPct).toInt().coerceAtLeast(CopilotDesignSystem.dp(this@MainActivity, 120))
            val lp = outScroll.layoutParams
            lp.height = h
            outScroll.layoutParams = lp
        }
        outScroll = ScrollView(this).apply {
            addView(out)
            isFillViewport = true
            background = com.seuprojeto.copilot.ui.design.ClineStyleTerminalBackgroundAndBlocks.criarFundoGradeCline(this@MainActivity)
            setPadding(CopilotDesignSystem.dp(this@MainActivity,2), CopilotDesignSystem.dp(this@MainActivity,2), CopilotDesignSystem.dp(this@MainActivity,2), CopilotDesignSystem.dp(this@MainActivity,2))
            layoutParams = LinearLayout.LayoutParams(-1, (resources.displayMetrics.heightPixels * alturaTerminalPct).toInt()).apply {
                topMargin = CopilotDesignSystem.dp(this@MainActivity,10)
            }
            setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_MOVE -> {
                        var p = v.parent
                        while (p != null) { p.requestDisallowInterceptTouchEvent(true); p = p.parent }
                    }
                    android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                        var p = v.parent
                        while (p != null) { p.requestDisallowInterceptTouchEvent(false); p = p.parent }
                    }
                }
                false
            }
        }
        if (terminalLogText().isEmpty()) {
            out.text = ""
        }
        var ultimoSalvoTerminal = ""
        fun refreshOut() {
            val tl = terminalLogText()
            val abaAtiva = tabMgr.obterAbaAtiva()
            val sufixo = if (abaAtiva.ocupada) "\n⌛ trabalhando..." else ""
            val texto = if (tl.isEmpty()) "Pronto. Envie sua pergunta ou comando." else (tl.takeLast(12000) + sufixo)
            out.setText(com.seuprojeto.copilot.ui.design.TerminalSyntaxColorizer.colorirConsole(texto, temaTerminal.isLight), android.widget.TextView.BufferType.SPANNABLE)
            terminalHeaderHandles?.atualizarDadosReais?.invoke(tabMgr.abaAtivaId, tl.length, ultimoSalvoTerminal)
            com.seuprojeto.copilot.ui.design.TerminalPower10Engine.rolarParaFinal(outScroll, out, forcar = abaAtiva.ocupada)
        }
        com.seuprojeto.copilot.ui.design.TerminalSmoothScrollController.vincularAncoraComTeclado(outScroll, out)
        // Ponte UI <-> daemon em segundo plano / cofre de sessões (sem tocar na UI fora da thread principal).
        fun registrarEstadoTerminal() {
            try {
                com.seuprojeto.copilot.automation.engine.TerminalSessionVault.registrarEstadoAbas(
                    tabMgr.listarAbas(), tabMgr.abaAtivaId, tabMgr.mapearLogs()
                )
            } catch (_: Exception) {}
            try {
                val abas = tabMgr.listarAbas()
                val nomes = abas.toMap()
                com.seuprojeto.copilot.automation.engine.AutoSessionResumeAndEasyCommands.salvarEstadoAutomatico(this@MainActivity, tabMgr.abaAtivaId, tabMgr.mapearLogs(), nomes)
                ultimoSalvoTerminal = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date())
                terminalHeaderHandles?.atualizarDadosReais?.invoke(tabMgr.abaAtivaId, terminalLogText().length, ultimoSalvoTerminal)
            } catch (_: Exception) {}
        }
        registrarEstadoTerminalFn = { registrarEstadoTerminal() }
        registrarEstadoTerminal()

        // Live refresh enquanto ocupado: mostra progresso em tempo real
        val handlerLive = android.os.Handler(android.os.Looper.getMainLooper())
        val tickLive = object : Runnable {
            override fun run() {
                try {
                    if (tabMgr.obterAbaAtiva().ocupada) refreshOut()
                    registrarEstadoTerminal()
                } catch (_: Exception) {}
                handlerLive.postDelayed(this, 350L)
            }
        }
        handlerLive.postDelayed(tickLive, 350L)
        out.addOnAttachStateChangeListener(object : android.view.View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: android.view.View) {}
            override fun onViewDetachedFromWindow(v: android.view.View) { handlerLive.removeCallbacks(tickLive) }
        })

        com.seuprojeto.copilot.automation.engine.PersistentTerminalDaemon.abaAtivaProvider = { tabMgr.abaAtivaId }
        val tamanhosDaemonPorAba = mutableMapOf<Int, Int>()
        com.seuprojeto.copilot.automation.engine.PersistentTerminalDaemon.onAtualizacaoTerminalLive = { abaId, textoCompleto ->
            runOnUiThread {
                val inicio = tamanhosDaemonPorAba[abaId] ?: 0
                val trechoNovo = if (textoCompleto.length >= inicio) textoCompleto.substring(inicio) else textoCompleto
                tamanhosDaemonPorAba[abaId] = textoCompleto.length
                if (trechoNovo.isNotBlank()) tabMgr.adicionarLinhaNaAba(abaId, trechoNovo.trimEnd())
                registrarEstadoTerminal()
                if (tabMgr.abaAtivaId == abaId) {
                    refreshOut()
                    com.seuprojeto.copilot.ui.design.TerminalPower10Engine.rolarParaFinal(outScroll, out, forcar = true)
                }
            }
        }
        com.seuprojeto.copilot.automation.engine.TerminalSessionVault.restauradorUi = { id, titulo, conteudoLog, ativa ->
            runOnUiThread {
                tabMgr.restaurarAba(id, titulo, conteudoLog, ativa)
                registrarEstadoTerminal()
                refreshOut()
            }
        }
        try {
            val estadoSalvo = com.seuprojeto.copilot.automation.engine.AutoSessionResumeAndEasyCommands.restaurarEstadoAutomatico(this@MainActivity)
            if (estadoSalvo != null) {
                val ids = estadoSalvo.logsPorAba.keys.sorted()
                ids.forEach { id ->
                    val nome = estadoSalvo.nomesAbas[id] ?: if (id == 1) "Principal" else "Agente #$id"
                    val log = estadoSalvo.logsPorAba[id] ?: ""
                    tabMgr.restaurarAba(id, nome, log, id == estadoSalvo.abaAtivaId)
                }
                registrarEstadoTerminal()
                
                appendTerminalLog("🔄 Sessão restaurada automaticamente (última atividade: ${estadoSalvo.ultimaAtividadeRj} · RJ). Continue de onde parou.")
                refreshOut()
            }
        } catch (_: Exception) {}

        fun renderLogs() {
            try {
                val ev = com.seuprojeto.copilot.data.memory.CentralEventHub.listarPorFiltro(null, 50).joinToString("\n") { e -> "[${e.categoria}] ${e.titulo}: ${e.detalhe}" }
                val scr = com.seuprojeto.copilot.ScreenEventLog.snapshot().takeLast(30).joinToString("\n")
                out.setText(com.seuprojeto.copilot.ui.design.TerminalSyntaxColorizer.colorirConsole("=== LOGS UNIFICADOS ===\n-- CentralEventHub --\n${ev.ifBlank { "(vazio)" }}\n\n-- ScreenEventLog --\n${scr.ifBlank { "(vazio)" }}", temaTerminal.isLight), android.widget.TextView.BufferType.SPANNABLE)
            } catch (e: Exception) { out.setText(com.seuprojeto.copilot.ui.design.TerminalSyntaxColorizer.colorirConsole("ERRO logs: ${e.message}", temaTerminal.isLight), android.widget.TextView.BufferType.SPANNABLE) }
        }
        fun renderArquivosReais() {
            try {
                val dirs = mutableListOf<java.io.File>()
                dirs.add(java.io.File(filesDir, "copilot_workspace"))
                dirs.add(java.io.File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_PICTURES), "CopilotStudio"))
                dirs.add(java.io.File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS), "CopilotBackups"))
                val ssb = android.text.SpannableStringBuilder()
                ssb.append("=== ARQUIVOS REAIS ===\n(Toque no caminho para Ler/Canvas/Compartilhar)\n")
                var total = 0
                for (dir in dirs) {
                    ssb.append("\n[").append(dir.absolutePath).append("]\n")
                    val files = dir.walkTopDown().maxDepth(2).filter { it.isFile }.sortedByDescending { it.lastModified() }.take(25).toList()
                    if (files.isEmpty()) { ssb.append("  (vazio)\n"); continue }
                    for (f in files) {
                        total++
                        val kb = (f.length() / 1024.0)
                        val dt = java.text.SimpleDateFormat("dd/MM HH:mm", java.util.Locale.getDefault()).format(java.util.Date(f.lastModified()))
                        ssb.append("  - ").append(f.name).append("  (").append(String.format(java.util.Locale.US, "%.1f", kb)).append(" KB, ").append(dt).append(")\n")
                        val pathStart = ssb.length
                        ssb.append("    ").append(f.absolutePath).append("\n")
                        val pathEnd = ssb.length - 1
                        val pathStr = f.absolutePath
                        ssb.setSpan(android.text.style.ForegroundColorSpan(android.graphics.Color.parseColor("#FACC15")), pathStart, pathEnd, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                        ssb.setSpan(object : android.text.style.ClickableSpan() {
                            override fun onClick(widget: android.view.View) {
                                com.seuprojeto.copilot.ui.design.TerminalSuperPowerAddon.abrirAcoesArquivoReal(widget.context, pathStr) { preview ->
                                    appendTerminalLog(preview); refreshOut()
                                }
                            }
                            override fun updateDrawState(ds: android.text.TextPaint) { ds.color = android.graphics.Color.parseColor("#FACC15"); ds.isUnderlineText = true }
                        }, pathStart, pathEnd, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                }
                if (total == 0) ssb.append("\nNenhum arquivo encontrado ainda. Use /img ou /canvas para gerar.")
                out.setText(ssb, android.widget.TextView.BufferType.SPANNABLE)
            } catch (e: Exception) {
                out.setText(com.seuprojeto.copilot.ui.design.TerminalSyntaxColorizer.colorirConsole("ERRO ao listar arquivos: ${e.message}", temaTerminal.isLight), android.widget.TextView.BufferType.SPANNABLE)
            }
        }
        fun setMode(m: String) { if (m == "LOGS") renderLogs() else if (m == "ARQUIVOS") renderArquivosReais() else refreshOut() }
        // Cores adaptativas ao tema (claro/escuro) para os botões de modo do Terminal.
        val corBtnFundo = if (temaTerminal.isLight) temaTerminal.bgInput() else Color.parseColor("#111B2A")
        val corBtnBorda = if (temaTerminal.isLight) temaTerminal.borderCard() else Color.parseColor("#24364D")
        val corBtnTexto = if (temaTerminal.isLight) temaTerminal.textPrimary() else Color.parseColor("#B6C7DD")
        val corBtnSel = temaTerminal.accent()
        val corBtnSelTexto = if (temaTerminal.isLight) Color.WHITE else Color.WHITE
        fun modeBtn(t:String): Button = Button(this).apply {
            text=t; isAllCaps=false; textSize=11f; setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = android.graphics.drawable.GradientDrawable().apply { setColor(corBtnFundo); cornerRadius = CopilotDesignSystem.dp(this@MainActivity,10).toFloat(); setStroke(CopilotDesignSystem.dp(this@MainActivity,1), corBtnBorda) }
            setTextColor(corBtnTexto)
            layoutParams = LinearLayout.LayoutParams(0, CopilotDesignSystem.dp(this@MainActivity,36), 1f).apply { marginEnd = CopilotDesignSystem.dp(this@MainActivity,6) }
            setOnClickListener {
                for (i in 0 until tabsRow.childCount) { val b=tabsRow.getChildAt(i) as? Button ?: continue; val sel=b.text.toString()==t; b.setTextColor(if(sel) corBtnSelTexto else corBtnTexto); (b.background as? android.graphics.drawable.GradientDrawable)?.setColor(if(sel) corBtnSel else corBtnFundo) }
                setMode(t)
            }
        }
        val bOut=modeBtn("OUTPUT"); val bLogs=modeBtn("LOGS"); val bFiles=modeBtn("ARQUIVOS"); (bFiles.layoutParams as LinearLayout.LayoutParams).marginEnd=0
        tabsRow.addView(bOut); tabsRow.addView(bLogs); tabsRow.addView(bFiles)
        ide.addView(tabsRow)

        val rowResize = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL; layoutParams = LinearLayout.LayoutParams(-1,-2).apply { topMargin = CopilotDesignSystem.dp(this@MainActivity,6) } }
        fun btnTam(txt:String, onClick:()->Unit) = TextView(this).apply {
            text = txt; textSize = 11f; setTextColor(Color.parseColor("#9FB3C8"))
            setPadding(CopilotDesignSystem.dp(this@MainActivity,10), CopilotDesignSystem.dp(this@MainActivity,4), CopilotDesignSystem.dp(this@MainActivity,10), CopilotDesignSystem.dp(this@MainActivity,4))
            background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = CopilotDesignSystem.dp(this@MainActivity,8).toFloat(); setColor(Color.parseColor("#121C2E")); setStroke(1, Color.parseColor("#29405F")) }
            setOnClickListener { onClick() }
        }
        val lblTam = TextView(this).apply { text = "Tamanho do terminal"; textSize = 10f; setTextColor(Color.parseColor("#7FA3C7")); layoutParams = LinearLayout.LayoutParams(0,-2,1f) }
        val btnMenos = btnTam("A-") {
            alturaTerminalPct = (alturaTerminalPct - 0.06f).coerceIn(0.12f, 0.72f)
            getSharedPreferences("copilot_terminal_ui", MODE_PRIVATE).edit().putFloat("altura_pct", alturaTerminalPct).apply()
            aplicarAlturaTerminal()
        }
        val btnMais = btnTam("A+") {
            alturaTerminalPct = (alturaTerminalPct + 0.06f).coerceIn(0.12f, 0.72f)
            getSharedPreferences("copilot_terminal_ui", MODE_PRIVATE).edit().putFloat("altura_pct", alturaTerminalPct).apply()
            aplicarAlturaTerminal()
        }
        rowResize.addView(lblTam); rowResize.addView(btnMenos); rowResize.addView(btnMais)
        ide.addView(rowResize)
        ide.addView(outScroll)


        val input = android.widget.EditText(this).apply {
            hint = "Digite um comando..."
            // Campo explicitamente focável e identificável por acessibilidade/uiautomator.
            contentDescription = "campo_comando_terminal"
            isFocusable = true
            isFocusableInTouchMode = true
            importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_YES
            setTextColor(if (temaTerminal.isLight) temaTerminal.textPrimary() else Color.parseColor("#E6EDF7"))
            setHintTextColor(if (temaTerminal.isLight) Color.parseColor("#64748B") else Color.parseColor("#6B829E"))
            textSize = 14f; typeface = android.graphics.Typeface.MONOSPACE; minLines = 2; maxLines = 5
            setPadding(CopilotDesignSystem.dp(this@MainActivity,14), CopilotDesignSystem.dp(this@MainActivity,12), CopilotDesignSystem.dp(this@MainActivity,14), CopilotDesignSystem.dp(this@MainActivity,12))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(if (temaTerminal.isLight) temaTerminal.bgInput() else Color.parseColor("#0B1624"))
                cornerRadius = CopilotDesignSystem.dp(this@MainActivity,12).toFloat()
                setStroke(CopilotDesignSystem.dp(this@MainActivity,1), if (temaTerminal.isLight) temaTerminal.borderCard() else Color.parseColor("#24415F"))
            }
            layoutParams = LinearLayout.LayoutParams(-1,-2).apply { topMargin = CopilotDesignSystem.dp(this@MainActivity,6) }
        }
        val agent = com.seuprojeto.copilot.automation.engine.CopilotProAgentCore(this)
        fun runCmd(cmd: String) {
            // Estagio 0: facilitacao + comando nativo CLI instantaneo (<5ms, sem IA)
            val bruta = cmd.trim()
            val c0 = com.seuprojeto.copilot.automation.engine.UniversalEasyCommandAssistant.normalizarEFacilitarEntrada(bruta)
            var c = com.seuprojeto.copilot.automation.engine.SmartCommandIntentParser.normalizarComandoNatural(c0)
            if (c.isEmpty()) return
            try {
                val nativo = com.seuprojeto.copilot.automation.engine.CopilotCliShellEngine.tentarExecutarComandoNativoCli(this@MainActivity, c)
                if (nativo != null) {
                    val logCmd = if (c.trim().lowercase().startsWith("/key ")) { val ps = c.trim().split("\\s+".toRegex(), 3); if (ps.size >= 3) "${ps[0]} ${ps[1]} ********" else c } else c
                    appendTerminalLog("$ " + logCmd); appendTerminalLog(nativo); setMode("OUTPUT"); refreshOut(); return
                }
            } catch (_: Exception) {}
            com.seuprojeto.copilot.ui.design.TerminalSuperPowerAddon.registrarNoHistorico(c)
            var cLow = c.lowercase()
            if (cLow.startsWith("/bg ")) {
                val bgCmd = c.removePrefix("/bg ").trim()
                appendTerminalLog("$ /bg $bgCmd")
                val msg = com.seuprojeto.copilot.ui.design.TerminalSuperPowerAddon.executarEmSegundoPlano(this@MainActivity, kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main), bgCmd, { one ->
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        var r = ""
                        agent.processarEntradaUnificada(one) { badge, titulo, detalhe ->
                            r += "[$badge] $titulo${if (detalhe.isNotBlank()) ": $detalhe" else ""}\n"
                        }
                        r.ifBlank { "Concluído." }
                    }
                }) { done -> runOnUiThread { appendTerminalLog(done); refreshOut() } }
                appendTerminalLog(msg); refreshOut(); return
            }
            if (c.contains("&&")) {
                appendTerminalLog("$ " + c)
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                    val res = com.seuprojeto.copilot.ui.design.TerminalSuperPowerAddon.executarPipelineComCronometro(this@MainActivity, c) { one ->
                        var r = ""
                        agent.processarEntradaUnificada(one) { badge, titulo, detalhe ->
                            r += "[$badge] $titulo${if (detalhe.isNotBlank()) ": $detalhe" else ""}\n"
                        }
                        r.ifBlank { "Concluído." }
                    }
                    runOnUiThread { appendTerminalLog(res); refreshOut() }
                }
                return
            }
            if (cLow.contains("novo terminal") || cLow.contains("nova aba terminal") || cLow.contains("abrir novo terminal") || cLow == "nova aba") {
                runOnUiThread {
                    val aba = tabMgr.criarNovaAba("Aba ${tabMgr.listarAbas().size + 1}")
                    appendTerminalLog("[OK] Nova aba de terminal aberta: ${aba.titulo}")
                    registrarEstadoTerminal(); refreshOut()
                }
                return
            }
            if (cLow.contains("abrir pasta local") || cLow.contains("meus arquivos") || cLow.contains("abrir workspace") || cLow.contains("pasta do workspace")) {
                runOnUiThread {
                    try {
                        val dir = java.io.File(filesDir, "copilot_workspace").apply { mkdirs() }
                        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW)
                        intent.setDataAndType(android.net.Uri.parse(dir.absolutePath), "resource/folder")
                        intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        try { startActivity(intent) } catch (_: Exception) {
                            val i2 = android.content.Intent(android.content.Intent.ACTION_GET_CONTENT).apply { type = "*/*"; addCategory(android.content.Intent.CATEGORY_OPENABLE) }
                            startActivity(android.content.Intent.createChooser(i2, "Abrir arquivos"))
                        }
                        appendTerminalLog("[OK] Pasta local: ${dir.absolutePath}")
                    } catch (e: Exception) { appendTerminalLog("[ERRO] ${e.message}") }
                    refreshOut()
                }
                return
            }
            if (cLow == "/help" || cLow == "/ajuda" || cLow == "ajuda" || cLow == "?") {
                c = "Explique de forma objetiva o que você pode fazer neste terminal agora e como posso começar. Responda de forma dinâmica e curta."
                cLow = c.lowercase()
            }
            if (cLow == "/sessao" || cLow == "/sessoes" || cLow == "/session") {
                val lista = tabMgr.listarAbas()
                val corpo = lista.mapIndexed { i, p -> "${if (p.first == tabMgr.abaAtivaId) "▶" else " •"} ${i + 1}. ${p.second}" }.joinToString("\n")
                appendTerminalLog("🗂️ Sessões (${lista.size}/5):\n$corpo\n\nUso: /sessao 2 · /sessao nova · /sessao fechar 3")
                refreshOut(); return
            }
            if (cLow.startsWith("/sessao ") || cLow.startsWith("/sessoes ")) {
                val arg = c.substringAfter(" ").trim()
                val argLow = arg.lowercase()
                when {
                    argLow == "nova" || argLow == "novo" -> {
                        val aba = tabMgr.criarNovaAba()
                        appendTerminalLog("Sessão ativa: ${aba.titulo}")
                    }
                    argLow.startsWith("nova ") -> {
                        val aba = tabMgr.criarNovaAba(arg.substringAfter(" ").trim())
                        appendTerminalLog("Sessão ativa: ${aba.titulo}")
                    }
                    argLow.startsWith("fechar") || argLow.startsWith("close") -> {
                        val n = argLow.filter { it.isDigit() }.toIntOrNull()
                        val alvo = if (n != null) tabMgr.listarAbas().getOrNull(n - 1)?.first else tabMgr.abaAtivaId
                        if (alvo != null) tabMgr.fecharAba(alvo)
                    }
                    else -> {
                        val n = argLow.removePrefix("#").toIntOrNull()
                        val aba = (if (n != null) tabMgr.listarAbas().getOrNull(n - 1) else null)
                            ?: tabMgr.listarAbas().firstOrNull { it.second.lowercase().contains(argLow) }
                        if (aba != null) {
                            tabMgr.selecionarAba(aba.first)
                            appendTerminalLog("Sessão ativa: ${aba.second}")
                        } else {
                            appendTerminalLog("Sessão não encontrada: '$arg'. Use /sessao para listar.")
                        }
                    }
                }
                registrarEstadoTerminal(); refreshOut(); return
            }
            if (cLow == "/new" || cLow.startsWith("/new ")) {
                val nome = c.removePrefix("/new").removePrefix("/NEW").trim().ifBlank { null }
                val aba = tabMgr.criarNovaAba(nome)
                appendTerminalLog("Nova aba: ${aba.titulo}")
                registrarEstadoTerminal()
                refreshOut(); return
            }
            if (cLow == "/close" || cLow.startsWith("/close ")) {
                val alvo = c.substringAfter(" ", "").trim().toIntOrNull() ?: tabMgr.abaAtivaId
                tabMgr.fecharAba(alvo)
                registrarEstadoTerminal()
                refreshOut(); return
            }
            terminalHistory.add(0, c); while (terminalHistory.size > 20) terminalHistory.removeAt(terminalHistory.lastIndex)
            val anexoPendente = com.seuprojeto.copilot.automation.engine.UniversalAttachmentAndAiBridge.obterAnexoPendente()
            val isImagemAnexo = anexoPendente?.mimeType?.startsWith("image/") == true
            val pedeMelhoriaImg = isImagemAnexo && listOf("melhorar", "melhore", "refazer", "refaca", "transformar", "versao 3d", "versão 3d", "aprimorar", "melhorar imagem").any { cLow.contains(it) }
            if (pedeMelhoriaImg && anexoPendente != null) {
                com.seuprojeto.copilot.automation.engine.UniversalAttachmentAndAiBridge.limparAnexoPendente()
                runOnUiThread { badgeAnexoView?.visibility = android.view.View.GONE; badgeAnexoView?.text = "" }
                appendTerminalLog("$ " + c + " [📎 ${anexoPendente.nomeArquivo}]")
                appendTerminalLog("[IMG] Gerando nova versão aprimorada...")
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                    val prompt = "Improve and regenerate as high quality 3D render: ${c}. Reference attached image: ${anexoPendente.arquivoLocal.absolutePath}"
                    val res = com.seuprojeto.copilot.automation.engine.CopilotCanvasAndDeployEngine.gerarImagemRealVerificada(this@MainActivity, prompt)
                    runOnUiThread { appendTerminalLog(res); refreshOut() }
                }
                return
            }
            val cmdParaAgente = if (anexoPendente != null) {
                com.seuprojeto.copilot.automation.engine.UniversalAttachmentAndAiBridge.limparAnexoPendente()
                runOnUiThread { badgeAnexoView?.visibility = android.view.View.GONE; badgeAnexoView?.text = "" }
                buildString {
                    appendLine("[ANEXO IMPORTADO PELO USUÁRIO]")
                    appendLine("Nome: ${anexoPendente.nomeArquivo}")
                    appendLine("MIME: ${anexoPendente.mimeType}")
                    appendLine("Caminho local: ${anexoPendente.arquivoLocal.absolutePath}")
                    appendLine(anexoPendente.resumoContextoIa)
                    appendLine()
                    appendLine("[PEDIDO DO USUÁRIO]")
                    append(c.ifBlank { "Analise este anexo e sugira a próxima ação." })
                }
            } else c
            val abaExecId = tabMgr.abaAtivaId
            val logCmd2 = if (c.trim().lowercase().startsWith("/key ")) { val ps = c.trim().split("\\s+".toRegex(), 3); if (ps.size >= 3) "${ps[0]} ${ps[1]} ********" else c } else c
            appendTerminalLog("$ " + if (anexoPendente != null) "${logCmd2.ifBlank { "(anexo)" }} [📎 ${anexoPendente.nomeArquivo}]" else logCmd2)
            registrarEstadoTerminal()
            try { com.seuprojeto.copilot.MissionEngine.registrar(this@MainActivity, "cmds", 1) } catch (_: Exception) {}
            setMode("OUTPUT"); refreshOut()
            tabMgr.marcarStatusOcupada(abaExecId, true)
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                val respostaAcumulada = StringBuilder()
                var idExecucaoTrabalho = 0L
                try {
                    idExecucaoTrabalho = com.seuprojeto.copilot.automation.engine.LiveWorkAndTokenTelemetryTracker.iniciarTrabalho(
                        this@MainActivity,
                        c.take(36).ifBlank { "Comando terminal" },
                        "Processando requisição...",
                        cmdParaAgente
                    )
                    val retornoAgente = agent.processarEntradaUnificada(cmdParaAgente, sessaoIdx = tabMgr.obterIndiceSessaoAtiva()) { badge, titulo, detalhe ->
                        val line = "[$badge] $titulo${if (detalhe.isNotBlank()) ": $detalhe" else ""}"
                        respostaAcumulada.appendLine(line)
                        runOnUiThread {
                            tabMgr.adicionarLinhaNaAba(abaExecId, line)
                            registrarEstadoTerminal()
                            if (tabMgr.abaAtivaId == abaExecId) { refreshOut(); com.seuprojeto.copilot.ui.design.TerminalPower10Engine.rolarParaFinal(outScroll, out, forcar = true) }
                            terminalHeaderHandles?.atualizarDadosReais?.invoke(tabMgr.abaAtivaId, terminalLogText().length, ultimoSalvoTerminal)
                        }
                    }
                    // Anexa o resumo de Poder/XP/CP gerado por tarefas reais.
                    val linhasPoder = retornoAgente.lines().filter {
                        it.startsWith("⚡") || it.startsWith("🏆 LEVEL UP")
                    }
                    if (linhasPoder.isNotEmpty()) {
                        val bloco = linhasPoder.joinToString("\n")
                        respostaAcumulada.appendLine(bloco)
                        runOnUiThread {
                            tabMgr.adicionarLinhaNaAba(abaExecId, bloco)
                            registrarEstadoTerminal()
                            if (tabMgr.abaAtivaId == abaExecId) { refreshOut(); com.seuprojeto.copilot.ui.design.TerminalPower10Engine.rolarParaFinal(outScroll, out, forcar = true) }
                        }
                        com.seuprojeto.copilot.ui.design.RollerCoinArenaFullSuite.notificarAtualizacaoGlobal()
                    }
                    // Anexa a resposta final do agente (antes só linhas ⚡/🏆 apareciam;
                    // respostas de /build, /ver, IA etc. ficavam invisíveis no visor).
                    val respostaVisivel = retornoAgente.lines()
                        .filterNot { it.startsWith("⚡") || it.startsWith("🏆 LEVEL UP") }
                        .joinToString("\n")
                        .trim()
                    if (respostaVisivel.isNotBlank()) {
                        respostaAcumulada.appendLine(respostaVisivel)
                        runOnUiThread {
                            tabMgr.adicionarLinhaNaAba(abaExecId, respostaVisivel)
                            registrarEstadoTerminal()
                            if (tabMgr.abaAtivaId == abaExecId) {
                                refreshOut()
                                com.seuprojeto.copilot.ui.design.TerminalPower10Engine.rolarParaFinal(outScroll, out, forcar = true)
                            }
                        }
                    }
                    com.seuprojeto.copilot.automation.engine.LiveWorkAndTokenTelemetryTracker.concluirTrabalho(
                        this@MainActivity,
                        respostaAcumulada.toString(),
                        idExecucao = idExecucaoTrabalho
                    )
                } catch (e: Exception) {
                    val detalhe = e.message.orEmpty().take(280)
                    if (idExecucaoTrabalho > 0L) {
                        com.seuprojeto.copilot.automation.engine.LiveWorkAndTokenTelemetryTracker.concluirTrabalho(
                            this@MainActivity,
                            "ERRO: $detalhe",
                            idExecucao = idExecucaoTrabalho
                        )
                    }
                    runOnUiThread {
                        tabMgr.adicionarLinhaNaAba(abaExecId, "ERRO: $detalhe")
                        registrarFalhaTerminal("Terminal: falha ao executar comando", detalhe)
                    }
                }
                runOnUiThread {
                    tabMgr.marcarStatusOcupada(abaExecId, false)
                    if (tabMgr.abaAtivaId == abaExecId) { refreshOut(); com.seuprojeto.copilot.ui.design.TerminalPower10Engine.rolarParaFinal(outScroll, out, forcar = true) }
                    terminalHeaderHandles?.atualizarDadosReais?.invoke(tabMgr.abaAtivaId, terminalLogText().length, ultimoSalvoTerminal)
                    registrarEstadoTerminal()
                }
            }
        }

        // Ponte real usada pelo mascote: mesmo motor do botao Run.
        executorTerminalBridge = { cmd -> try { runCmd(cmd) } catch (_: Exception) {} }
        leitorOutputTerminal = { terminalLogText() }
        campoTerminalBridge = input

        badgeAnexoView = TextView(this).apply {
            text = ""
            textSize = 12f
            setTextColor(Color.parseColor("#00E5FF"))
            visibility = android.view.View.GONE
            setPadding(8, 6, 8, 6)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.parseColor("#102235"))
                cornerRadius = CopilotDesignSystem.dp(this@MainActivity, 8).toFloat()
                setStroke(CopilotDesignSystem.dp(this@MainActivity, 1), Color.parseColor("#1E88E5"))
            }
            setOnClickListener {
                com.seuprojeto.copilot.automation.engine.UniversalAttachmentAndAiBridge.limparAnexoPendente()
                visibility = android.view.View.GONE
                text = ""
            }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = CopilotDesignSystem.dp(this@MainActivity, 4) }
        }
        ide.addView(badgeAnexoView)

        (input.parent as? android.view.ViewGroup)?.removeView(input)
        val planRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL; layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = CopilotDesignSystem.dp(this@MainActivity,6) } }
        planRow.addView(TextView(this).apply { text = "Modo agente:"; textSize = 10f; setTextColor(Color.parseColor("#94A3B8")); layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
        planRow.addView(com.seuprojeto.copilot.ui.design.ClineStyleTerminalBackgroundAndBlocks.criarAlternadorPlanejarAgirCline(this) { isPlan ->
            appendTerminalLog(if (isPlan) "📋 Modo PLANEJAR ativo: o agente detalhará o plano antes de agir." else "⚡ Modo AGIR ativo: execução direta habilitada.")
            refreshOut()
        })
        ide.addView(planRow)

        val slashPaletteView = com.seuprojeto.copilot.ui.design.SlashCommandPaletteOverlay.criarEVincularPalette(
            context = this,
            edtInput = input,
            onExecutarImediato = { comandoDireto -> runCmd(comandoDireto) }
        )
        ide.addView(slashPaletteView)

        val painelProgressoTerminal = com.seuprojeto.copilot.ui.design.TaskProgressAndEtaTelemetryEngine.criarPainelProgressoAoVivo(this)
        ide.addView(painelProgressoTerminal)

        // Painel paralelo das 5 sessões do Terminal (%, ETA e carga real do aparelho).
        val painelMultiSessaoTerminal = com.seuprojeto.copilot.ui.design.MultiSessionWorkloadMonitor.criarPainelMultiSessaoAoVivo(this)
        ide.addView(painelMultiSessaoTerminal)

        val dock = com.seuprojeto.copilot.ui.design.TerminalFullSpaceDockBuilder.criarDockCompletoTerminal(
            context = this,
            campoInput = input,
            onAnexarArquivo = { try { seletorArquivoUniversalLauncher.launch(arrayOf("*/*")) } catch (_: Exception) {} },
            onExecutarComando = { cmd -> runCmd(cmd) },
            onObterUltimoOutput = { terminalLogText().takeLast(4000) },
            onLimparVisorAba = { clearTerminalLog(); refreshOut() },
            onNotificarStatus = { msg -> try { android.widget.Toast.makeText(this, msg, android.widget.Toast.LENGTH_SHORT).show() } catch (_: Exception) {} }
        )
        // barras fixas removidas (termux/dock extra)
        ide.addView(dock)

        // Chips rápidos do Terminal (agente vivo + workspace + git/deploy)
        val chipsScroll = android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = CopilotDesignSystem.dp(this@MainActivity, 6)
            }
        }
        val chipsRapidos = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        chipsRapidos.addView(CopilotDesignSystem.createButton(this, "🗑️ Limpar", CopilotDesignSystem.Tone.NEUTRAL, false, true) {
            try { clearTerminalLog(); refreshOut() } catch (_: Exception) {}
        }.apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = CopilotDesignSystem.dp(this@MainActivity, 8)
            }
        })
        listOf(
            "/ajuda" to "/ajuda",
            "💡 Ideias" to "ideias",
            "/build" to "/build ",
            "/swarm" to "/swarm ",
            "/preview" to "/preview",
            "/editar" to "/editar ",
            "/tree" to "/tree",
            "/exportar" to "/exportar",
            "/git push" to "/git push ",
            "/status" to "/status",
            "/ordem" to "/ordem",
            "/mercado" to "/mercado "
        ).forEach { (label, cmd) ->
            chipsRapidos.addView(CopilotDesignSystem.createButton(this, label, CopilotDesignSystem.Tone.NEUTRAL, false, true) {
                input.setText(cmd); runCmd(cmd)
            }.apply {
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = CopilotDesignSystem.dp(this@MainActivity, 8)
                }
            })
        }
        chipsScroll.addView(chipsRapidos)
        // Fileira de chips removida: o autocompletar "/" do dock cobre os mesmos atalhos.
        // ide.addView(chipsScroll)

        v.addView(ide)
        bOut.performClick()

        fun chip(label:String, cmd:String): android.view.View = CopilotDesignSystem.createButton(this, label, CopilotDesignSystem.Tone.NEUTRAL, false, true) { input.setText(cmd); runCmd(cmd) }.apply {
            layoutParams = LinearLayout.LayoutParams(0,-2,1f).apply { marginEnd = CopilotDesignSystem.dp(this@MainActivity,8); bottomMargin = CopilotDesignSystem.dp(this@MainActivity,8) }
        }
        fun chipsCard(title:String, items: List<Pair<String,String>>): LinearLayout {
            val c = card(); c.addView(label(title, 13f, Color.parseColor("#93C5FD"), true))
            var row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; layoutParams = LinearLayout.LayoutParams(-1,-2).apply { topMargin = CopilotDesignSystem.dp(this@MainActivity,8) } }
            var count = 0
            items.forEach { (l,cmd) -> if (count == 2) { c.addView(row); row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }; count = 0 }; row.addView(chip(l,cmd)); count++ }
            if (count>0) c.addView(row)
            return c
        }

        // AGENTE / IDE removido: comandos /models /mcp /rules /undo /compact ficam na faixa de chips acima + agente real no Terminal
        // MT5/mercado removido do Terminal - pertence à aba Mercado.

        return v
    }


    private fun buildTabAjustesContent(): LinearLayout =
        com.seuprojeto.copilot.ui.design.AjustesTabBuilder(
            context = this,
            onAjustesChanged = ::recarregarAbaAjustes,
            onNotify = ::aviso,
            onShowAlterarSenha = ::mostrarDialogoAlterarSenha,
            onToggleUltraMode = ::toggleUltraMode,
            onTemaAlterado = { aplicarTemaGlobalEmTodoApp() }
        ).build()

    // buildVoiceButton REMOVIDO — agora usa createPillButton padronizado

    /** Botão de liga/desliga com estado visível (verde = ativo). */
    private fun buildToggleButton(label: String, ativo: Boolean, onClick: () -> Unit): Button =
        Button(this).apply {
            isAllCaps = false
            text = "${if (ativo) "✅" else "⬜"} $label"
            textSize = 12f
            setTextColor(CopilotDesignSystem.COLOR_TEXT)
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setPadding(
                CopilotDesignSystem.dp(this@MainActivity, 14), 0,
                CopilotDesignSystem.dp(this@MainActivity, 14), 0
            )
            background = GradientDrawable().apply {
                setColor(if (ativo) Color.parseColor("#134E4A") else Color.parseColor("#0D1424"))
                cornerRadius = CopilotDesignSystem.dp(this@MainActivity, 12).toFloat()
                setStroke(
                    CopilotDesignSystem.dp(this@MainActivity, 1),
                    if (ativo) Color.parseColor("#10B981") else CopilotDesignSystem.COLOR_BORDER
                )
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                CopilotDesignSystem.dp(this@MainActivity, 52)
            ).apply { setMargins(0, CopilotDesignSystem.dp(this@MainActivity, 6), 0, 0) }
            setOnClickListener { onClick() }
        }

    /** Troca a aba Ajustes por uma versão atualizada (reflete o estado salvo). */
    /** Diálogo de alteração de senha (atual → nova → confirmar). */
    fun aplicarTemaGlobalEmTodoApp() {
        val tema = com.seuprojeto.copilot.ui.design.AppGlobalThemeEngine.obterTemaAtual(this)
        try {
            window.statusBarColor = tema.bgBar()
            window.navigationBarColor = tema.bgBar()
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                val mask = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                window.insetsController?.setSystemBarsAppearance(if (tema.isLight) mask else 0, mask)
            }
        } catch (_: Exception) {}

        try {
            val tvEnum = com.seuprojeto.copilot.ui.design.TemaGraficoTv.entries
            com.seuprojeto.copilot.ui.design.TradingViewProWorkspaceEngine.temaAtual = if (tema.isLight) {
                tvEnum.firstOrNull { it.name.contains("LIGHT", true) } ?: tvEnum.last()
            } else {
                tvEnum.firstOrNull { it.name.contains("DARK", true) } ?: tvEnum.first()
            }
        } catch (_: Exception) {}

        try { recarregarAbaAjustes() } catch (_: Exception) {}
        try {
            val root = window.decorView.findViewById<android.view.ViewGroup>(android.R.id.content)
            com.seuprojeto.copilot.ui.design.AppGlobalThemeEngine.aplicarTemaNaHierarquia(this, root)
            // Garantia global: qualquer View adicionada depois (refresh de rede, rebuild de
            // subpagina, resposta assincrona) ja nasce/recebe o tema ativo no mesmo instante.
            com.seuprojeto.copilot.ui.design.AppGlobalThemeEngine.vincularAutoTemaEmContainerDinamico(this, root)
            fun fixTituloCopilot(v: android.view.View) {
                if (v is android.widget.TextView && v.text?.toString()?.trim().equals("Copilot", true)) {
                    v.setTextColor(tema.textPrimary())
                }
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) fixTituloCopilot(v.getChildAt(i))
            }
            fixTituloCopilot(root)
        } catch (_: Exception) {}
        try { selectTab(currentTab) } catch (_: Exception) {}
    }

    private fun mostrarDialogoAlterarSenha() {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 8)
        }
        fun campo(dica: String) = EditText(this).apply {
            hint = dica
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            setTextColor(CopilotDesignSystem.COLOR_TEXT)
            setPadding(24, 16, 24, 16)
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, 0, 0, 10) }
        }
        val atual = campo("Senha atual")
        val nova = campo("Nova senha (mín. 6 caracteres)")
        val confirmar = campo("Confirmar nova senha")
        container.addView(atual); container.addView(nova); container.addView(confirmar)
        android.app.AlertDialog.Builder(this)
            .setTitle("Alterar senha")
            .setView(container)
            .setPositiveButton("Salvar") { _, _ ->
                val a = atual.text.toString(); val n = nova.text.toString(); val c = confirmar.text.toString()
                when {
                    n.length < 6 -> aviso("A nova senha deve ter pelo menos 6 caracteres.")
                    n != c -> aviso("A confirmação não bate com a nova senha.")
                    !AccountManager.trocarSenha(this, a, n) -> aviso("Senha atual incorreta.")
                    else -> aviso("Senha alterada com sucesso.")
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    /** Registra no painel LOGS falhas de foco/exceção do Terminal. */
    private fun registrarFalhaTerminal(titulo: String, detalhe: String) {
        com.seuprojeto.copilot.data.memory.CentralEventHub.registrar(
            com.seuprojeto.copilot.data.memory.CategoriaEvento.ALERTA,
            titulo,
            detalhe.take(180)
        )
    }

    private fun aviso(texto: String) {
        android.widget.Toast.makeText(this, texto, android.widget.Toast.LENGTH_LONG).show()
        com.seuprojeto.copilot.data.memory.CentralEventHub.registrar(
            com.seuprojeto.copilot.data.memory.CategoriaEvento.ALERTA,
            "Aviso",
            texto.take(140)
        )
    }

    /** Recarrega a aba Arena preservando rolagem do inventário interno. */
    private fun recarregarAbaArena() {
        val parent = tabArena.parent as? FrameLayout ?: return
        val scrollInternoAnt = (tabArena as? android.view.ViewGroup)?.let { findFirstScrollView(it)?.scrollY } ?: 0
        val novo = buildTabArenaRpgContent()
        parent.addView(novo)
        parent.removeView(tabArena)
        tabArena = novo
        selectTab(currentTab)
        novo.post { (novo as? android.view.ViewGroup)?.let { findFirstScrollView(it)?.scrollTo(0, scrollInternoAnt) } }
    }

    private fun findFirstScrollView(root: android.view.ViewGroup): ScrollView? {
        for (i in 0 until root.childCount) {
            val c = root.getChildAt(i)
            if (c is ScrollView) return c
            if (c is android.view.ViewGroup) findFirstScrollView(c)?.let { return it }
        }
        return null
    }

    private fun recarregarAbaAjustes() {
        val parent = tabAjustes.parent as? FrameLayout ?: return
        val scrollYAnt = tabAjustes.scrollY
        val novo = buildScrollTabOf(buildTabAjustesContent())
        parent.addView(novo)
        parent.removeView(tabAjustes)
        tabAjustes = novo
        selectTab(currentTab)
        novo.post { novo.scrollTo(0, scrollYAnt) }
    }


    
    /** Troca a aba Núcleo por uma versão atualizada (preserva a rolagem). */
    private fun recarregarAbaInicio() {
        val parent = tabInicio.parent as? FrameLayout ?: return
        val scrollYAnt = tabInicio.scrollY
        val novo = buildTabInicio()
        // Sem flash: adiciona a nova aba por cima e só depois remove a antiga
        parent.addView(novo)
        parent.removeView(tabInicio)
        tabInicio = novo
        selectTab(currentTab)
        novo.post { novo.scrollTo(0, scrollYAnt) }
    }

    /** Troca a aba fundida Arena & Ajustes por uma versão atualizada (preserva a posição de rolagem atual). */
    
    // =====================================================================
    // Painel de status
    // =====================================================================
    /** Alterna Normal/Ultra sincronizando modo + preferência + visual. */
        /** Modo simplificado: sem Ultra. */
    private fun toggleUltraMode() {
        CopilotCoreState.currentMode = CopilotMode.NORMAL
        CopilotSettings.modoUltra = false
        MascotOverlayService.instance?.aplicarConfiguracoes()
        MascotOverlayService.instance?.reanimarCorpo()
        atualizarStatusPainel()
    }

    private fun garantirOverlayFlutuante() {
        try {
            if (!Settings.canDrawOverlays(this)) return
            if (MascotOverlayService.instance != null) return
            val sp = getSharedPreferences("copilot_prefs", Context.MODE_PRIVATE)
            if (!sp.getBoolean("mascote_overlay_habilitado", true)) return
            val svc = Intent(this, MascotOverlayService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(svc)
            } else {
                startService(svc)
            }
        } catch (_: Exception) {}
    }

    private fun atualizarStatusPainel() {
        val mascotAtivo = MascotOverlayService.instance != null

        if (::uiModePill.isInitialized) {
            uiModePill.text = "MODO NORMAL"
            uiModePill.setTextColor(CopilotDesignSystem.COLOR_PRIMARY)
            uiModePill.background = android.graphics.drawable.GradientDrawable().apply {
                setColor(android.graphics.Color.parseColor("#14202E"))
                cornerRadius = CopilotDesignSystem.dp(this@MainActivity, 20).toFloat()
                setStroke(CopilotDesignSystem.dp(this@MainActivity, 1), CopilotDesignSystem.COLOR_PRIMARY)
            }
        }

        if (::txtMascotState.isInitialized) {
            txtMascotState.text = if (mascotAtivo) "Mascote ativo na tela" else "Mascote recolhido"
            txtMascotState.setTextColor(if (mascotAtivo) CopilotDesignSystem.COLOR_SUCCESS else CopilotDesignSystem.COLOR_TEXT_MUTED)
        }
    }

    private fun atualizarAppsELogs() {
        if (::txtHeroResumo.isInitialized) {
            val fgPkg = ScreenEventLog.appForeground
            txtHeroResumo.text = if (fgPkg != null)
                "Agora você está no ${appLabel(fgPkg)}"
            else
                "Tudo pronto quando você estiver."
        }

        if (::txtTarefasStatus.isInitialized) {
            txtTarefasStatus.text = CicloTrabalho.status(this)
        }

    }

    private fun appLabel(pacote: String): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pacote, 0)).toString()
    } catch (_: Exception) { pacote.substringAfterLast('.') }

    private fun isAccessibilityEnabled(): Boolean {
        val enabledServices = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabledServices.contains(packageName)
    }
}

