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

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

class CopilotAccessibilityService : AccessibilityService() {

    companion object {
        var instance: CopilotAccessibilityService? = null
    }

    // Motor gamer: um único loop, ligado ao modo JOGAR_P2E / Piloto Integral.
    private var gamerEngine: com.seuprojeto.copilot.automation.engine.GamePlayAndLearnEngine? = null

    private var volDownCount = 0
    private var lastVolTime = 0L
    private var lastSoMMap: SoMVisualTagger.TagMap? = null

    // Executor e cliente HTTP reutilizados: zero thread/cliente órfãos por screenshot/kill-switch.
    private val screenshotExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val killSwitchClient = OkHttpClient()

    private fun reciclarSeguro(node: AccessibilityNodeInfo?) {
        if (node == null || android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) return
        @Suppress("DEPRECATION")
        runCatching { node.recycle() }
    }

    // --- Autopilot 24/7 + faxina de anúncios com espera ---
    private val adHandler = Handler(Looper.getMainLooper())
    private var adPkg: String? = null
    private var adCls: String? = null
    private var adTitulo: CharSequence? = null

    // Ciclo de trabalho autônomo (estudo + missões + vídeos + anúncios)
    private val trabalhoHandler = Handler(Looper.getMainLooper())
    private val trabalhoLoop = object : Runnable {
        override fun run() {
            try {
                if (CopilotInteractionGuard.podeAgirNaTela(applicationContext)) {
                    CicloTrabalho.tick(this@CopilotAccessibilityService)
                }
            } catch (_: Exception) {
            }
            trabalhoHandler.postDelayed(this, 2_000L)
        }
    }

    /** Varre a tela a cada 3 s para apertar PLAY/coletar mesmo sem eventos de acessibilidade. */
    private val tarefasHandler = Handler(Looper.getMainLooper())
    private val tarefasLoop = object : Runnable {
        override fun run() {
            try {
                val permite = CopilotInteractionGuard.podeAgirNaTela(applicationContext) &&
                    ModosTrabalho.permiteTarefas(applicationContext)
                val root = rootInActiveWindow
                val pkg = root?.packageName?.toString()
                val motivo = WatchToEarnEngine.motivoPausa(applicationContext)
                android.util.Log.d("TAREFAS_LOOP", "permite=$permite root=${root != null} pkg=$pkg pausa=$motivo")
                if (permite && root != null) {
                    val agiu = WatchToEarnEngine.tryAdvance(root, pkg, applicationContext)
                    android.util.Log.d("TAREFAS_LOOP", "tryAdvance=$agiu")
                    if (agiu) ScreenEventLog.registrar("TAREFA", pkg ?: "ação automática")
                }
                reciclarSeguro(root)
            } catch (e: Exception) {
                android.util.Log.e("TAREFAS_LOOP", "erro: ${e.message}")
            }
            tarefasHandler.postDelayed(this, 3_000L)
        }
    }

    private val heartbeat = object : Runnable {
        override fun run() {
            if (CopilotInteractionGuard.podeAgirNaTela(applicationContext)) {
                AutopilotEngine.ciclo(applicationContext)
                tentarFecharAnuncioAtual()
            }
            adHandler.postDelayed(this, 60_000L)
        }
    }

    private val adFaxina = object : Runnable {
        override fun run() {
            if (!CopilotInteractionGuard.podeAgirNaTela(applicationContext)) return
            val fechou = tentarFecharAnuncioAtual()
            if (!fechou && AdSweeper.emEspera()) adHandler.postDelayed(this, 1_000L)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        // Garante que o AdSweeper/Ads nao chamem CopilotSettings sem init (NPE)
        CopilotSettings.init(applicationContext)
        // Build novo instalado: zera os contadores do turno (medição honesta).
        CicloTrabalho.verificarVersao(applicationContext)
        // Mascote sempre presente: se a sobreposição está liberada, mantém o serviço vivo.
        if (android.provider.Settings.canDrawOverlays(applicationContext)) {
            try {
                val svc = Intent(applicationContext, MascotOverlayService::class.java)
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    startForegroundService(svc)
                } else {
                    startService(svc)
                }
            } catch (_: Exception) {}
        }
        // 24/7: dia vira às 00:00 de São Paulo; mascote é revivido se cair.
        MissionEngine.resetarDiaSePreciso(applicationContext)
        LivingMemory.garantirDigestDiario(applicationContext)
        AutoRevive.agendar(applicationContext)
        adHandler.removeCallbacks(heartbeat)
        adHandler.postDelayed(heartbeat, 10_000L)
        trabalhoHandler.removeCallbacks(trabalhoLoop)
        trabalhoHandler.postDelayed(trabalhoLoop, 5_000L)
        tarefasHandler.removeCallbacks(tarefasLoop)
        tarefasHandler.postDelayed(tarefasLoop, 3_000L)

        // Motor Gamer (visão pela árvore de acessibilidade + memória de estratégia).
        try {
            com.seuprojeto.copilot.automation.engine.SmartWorkModesEngine.carregarEstadoInicial(applicationContext)
            gamerEngine = com.seuprojeto.copilot.automation.engine.GamePlayAndLearnEngine(
                context = applicationContext,
                consultarIaEstrategica = { prompt, _ ->
                    when {
                        prompt.contains("claim", true) -> "Resgate as recompensas disponíveis antes de iniciar nova missão."
                        prompt.contains("battle", true) -> "Entre na batalha com energia cheia e escolha a carta de maior sinergia."
                        prompt.contains("harvest", true) || prompt.contains("plant", true) -> "Colha primeiro e replante em seguida para manter o ciclo de recursos."
                        else -> "Colete os recursos visíveis e conclua as missões diárias antes de gastar energia."
                    }
                },
                onFeedbackMascote = { mensagem, _ ->
                    MascotOverlayService.instance?.showBubble(mensagem)
                }
            )
            gamerEngine?.iniciarSessaoGamerAutonoma(
                service = this,
                obterModoAtual = {
                    // Sem consentimento o modo efetivo é LIVRE: o loop gamer
                    // continua observando, mas nunca dispara gesto/clique na tela.
                    if (CopilotInteractionGuard.podeAgirNaTela(applicationContext)) {
                        com.seuprojeto.copilot.automation.engine.SmartWorkModesEngine.modoAtivo.id
                    } else {
                        "LIVRE"
                    }
                }
            )
        } catch (_: Exception) {}
    }

    override fun onDestroy() {
        adHandler.removeCallbacks(heartbeat)
        adHandler.removeCallbacks(adFaxina)
        trabalhoHandler.removeCallbacks(trabalhoLoop)
        tarefasHandler.removeCallbacks(tarefasLoop)
        try { gamerEngine?.encerrar() } catch (_: Exception) {}
        gamerEngine = null
        super.onDestroy()
    }

    // Reconstrói o mapa de tags sob demanda (chamado pelo mascote antes de voltar a agir)
    fun rebuildSoMMap(): String {
        val root: AccessibilityNodeInfo = rootInActiveWindow ?: return lastSoMMap?.description ?: ""
        // tryLock: se outra varredura estiver em andamento, ignora o frame em vez de travar a Main Thread
        val resultado = com.seuprojeto.copilot.data.memory.SafeReadingGuard.tryComLeitura {
            runCatching { SoMVisualTagger.buildInteractiveTagMap(root) }.getOrNull()
        }
        val map = resultado ?: return lastSoMMap?.description ?: ""
        lastSoMMap = map
        return map.description
    }

    fun currentTagMap(): SoMVisualTagger.TagMap? = lastSoMMap

    // Swipe de cima para baixo (rolar a tela para baixo)
    fun performSwipe(startX: Float, startY: Float, endX: Float, endY: Float, durationMs: Long = 300L) {
        val coords = listOf(startX, startY, endX, endY)
        if (coords.any { it.isNaN() || it.isInfinite() }) return
        val dm = resources.displayMetrics
        fun cx(v: Float) = v.coerceIn(1f, (dm.widthPixels - 1).coerceAtLeast(1).toFloat())
        fun cy(v: Float) = v.coerceIn(1f, (dm.heightPixels - 1).coerceAtLeast(1).toFloat())
        val path = Path().apply {
            moveTo(cx(startX), cy(startY))
            lineTo(cx(endX), cy(endY))
        }
        val dur = durationMs.coerceIn(80L, 1500L)
        val stroke = GestureDescription.StrokeDescription(path, 0L, dur)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        dispatchGesture(gesture, null, null)
    }

    /**
     * Centro REAL de um elemento marcado pela tag [id] (Set-of-Mark).
     * Usado para o mascote VOAR até o local exato do toque antes de apertar.
     */
    fun tagCenter(tagId: Int): Pair<Float, Float>? {
        val nodeInfo = lastSoMMap?.nodes?.get(tagId) ?: return null
        val rect = Rect()
        // tryLock: não trava a Main Thread se outra varredura estiver lendo a árvore agora
        val leuRect = com.seuprojeto.copilot.data.memory.SafeReadingGuard.tryComLeitura {
            runCatching { nodeInfo.getBoundsInScreen(rect) }.isSuccess
        } ?: return null
        if (!leuRect || rect.width() <= 0 || rect.height() <= 0) return null
        return rect.exactCenterX() to rect.exactCenterY()
    }

    // Executa clique exato na posição do elemento com a tag [id]
    fun clickByTagId(tagId: Int): Boolean {
        val centro = tagCenter(tagId) ?: return false
        performPhysicalTap(centro.first, centro.second)
        return true
    }

    // Digita texto em um campo editável identificado pela tag [id]
    fun setTextOnTag(tagId: Int, text: String): Boolean {
        val nodeInfo = lastSoMMap?.nodes?.get(tagId) ?: return false
        if (!nodeInfo.isEditable) return false
        val args = android.os.Bundle().apply {
            putCharSequence(
                AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                text
            )
        }
        return nodeInfo.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (CopilotCoreState.isSystemPaused) return

        // Log real de apps em primeiro plano (para o painel NÚCLEO)
        if (event != null && event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            ScreenEventLog.registrarAppForeground(event.packageName?.toString())
            MissionEngine.registrarApp(applicationContext, event.packageName?.toString())
            try {
                com.seuprojeto.copilot.automation.engine.AutoAppModeMatcher.aprenderAppEmUsoNoModoAtual(
                    this,
                    event.packageName?.toString() ?: "",
                    com.seuprojeto.copilot.automation.engine.SmartWorkModesEngine.modoAtivo.id
                )
            } catch (_: Exception) {}
        }

        // Presença humana: qualquer interação em OUTRO app conta como "o humano está aqui".
        if (event != null) {
            when (event.eventType) {
                AccessibilityEvent.TYPE_VIEW_CLICKED,
                AccessibilityEvent.TYPE_VIEW_SCROLLED,
                AccessibilityEvent.TYPE_VIEW_LONG_CLICKED,
                AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED,
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> HumanIdleWatcher.markHumanIfExternal(event.packageName)
            }
            // Cada clique real na tela: o mascote olha para o ponto e reage.
            if (event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
                val ponto = runCatching {
                    val b = Rect()
                    val src = event.source
                    src?.getBoundsInScreen(b)
                    val centro = if (b.width() > 0 && b.height() > 0) b.exactCenterX() to b.exactCenterY() else null
                    reciclarSeguro(src)
                    centro
                }.getOrNull()
                MascotOverlayService.instance?.reagirAClique(ponto?.first, ponto?.second)
            }
        }

        val root: AccessibilityNodeInfo = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString()

        // Ações autônomas na tela só quando um modo de trabalho está ATIVADO pelo humano.
        // No modo LIVRE: observa/entende, mas não toca/fecha/clica sozinho.
        if (ModosTrabalho.podeAgirNaTela(applicationContext)) {
            // Faxina de anúncios chatos: detecta, aguarda os segundos configurados e fecha.
            if (event != null && (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
                        event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED)) {
                if (tentarFecharAnuncio(root, pkg, event.className?.toString(), event.text.joinToString(" "))) {
                    reciclarSeguro(root)
                    return
                }

                // 2. Tarefas de recompensa: coleta / PLAY / avança vídeos (modos TAREFAS/1-toque).
                //    Também corre com o turno ATIVO — é exatamente aí que o play precisa ser apertado.
                if (ModosTrabalho.permiteTarefas(applicationContext)) {
                    val avancou = WatchToEarnEngine.tryAdvance(root, pkg, applicationContext)
                    if (avancou) {
                        ScreenEventLog.registrar("TAREFA", pkg ?: "recompensa coletada")
                        MissionEngine.registrar(applicationContext, "tarefas", 1)
                        LivingMemory.registrar(applicationContext, "TAREFA", "Recompensa coletada em ${pkg ?: "app"}.")
                        reciclarSeguro(root)
                        return
                    }
                }
            }
        }
        reciclarSeguro(root)
    }

    /** Tenta fechar o anúncio atual de forma automática (sem espera manual). */
    private fun tentarFecharAnuncio(
        root: AccessibilityNodeInfo,
        pkg: String?,
        cls: String?,
        titulo: CharSequence?
    ): Boolean {
        if (!CopilotInteractionGuard.podeAgirNaTela(applicationContext)) return false
        if (!CopilotSettings.fecharAnuncios) return false
        val dm = resources.displayMetrics
        val tocado = AdSweeper.tentarFechar(
            root = root,
            pkg = pkg,
            cls = cls,
            titulo = titulo,
            larguraTela = dm.widthPixels,
            alturaTela = dm.heightPixels,
            ctx = applicationContext
        ) { x, y ->
            MascotOverlayService.instance?.flyToAndTouch(x, y) { performPhysicalTap(x, y) }
                ?: performPhysicalTap(x, y)
        }
        if (tocado != null) {
            ScreenEventLog.registrar("ADS", pkg ?: "anuncio fechado")
            CopilotSettings.adsFechadosHoje = CopilotSettings.adsFechadosHoje + 1
            MissionEngine.registrar(applicationContext, "ads", 1)
            CicloTrabalho.registrarAd(applicationContext)
            LivingMemory.registrar(applicationContext, "ADS", "Anúncio fechado em ${pkg ?: "app"} (\"$tocado\").")
            // Ganho de XP por fechar anuncio (+15 AGI) e evolucao visual se subir de nivel.
            val (leveledUp, stats) = MascotGamerProgression.addXp(this, 15, "AGI")
            if (leveledUp) {
                MascotOverlayService.instance?.aplicarConfiguracoes()
                MascotOverlayService.instance?.falar(
                    "Subi para o nivel ${stats.level}. ${MascotGamerProgression.getStats(this).rankTitle}."
                )
            }
            adHandler.removeCallbacks(adFaxina)
            AdSweeper.resetarEspera()
            return true
        }
        // Guarda o contexto e agenda a rechecagem automática (X só aparece depois).
        if (AdSweeper.emEspera()) {
            adPkg = pkg
            adCls = cls
            adTitulo = titulo
            if (AdSweeper.consumirDeteccaoNova()) {
                ScreenEventLog.registrar(
                    "ADS",
                    "anúncio detectado · aguardando ${CopilotSettings.segundosEsperaAnuncio}s"
                )
            }
            adHandler.removeCallbacks(adFaxina)
            adHandler.postDelayed(adFaxina, 1_000L)
        }
        return false
    }

    /** Rechecagem do anúncio já detectado (usada pelo watchdog de 1s). */
    private fun tentarFecharAnuncioAtual(): Boolean {
        val root = rootInActiveWindow ?: return false
        val pkg = adPkg ?: root.packageName?.toString()
        val fechou = tentarFecharAnuncio(root, pkg, adCls, adTitulo)
        reciclarSeguro(root)
        return fechou
    }

    fun performPhysicalTap(x: Float, y: Float) {
        if (x.isNaN() || y.isNaN() || x <= 0f || y <= 0f) return
        val dm = resources.displayMetrics
        val cx = x.coerceIn(1f, (dm.widthPixels - 1).coerceAtLeast(1).toFloat())
        val cy = y.coerceIn(1f, (dm.heightPixels - 1).coerceAtLeast(1).toFloat())
        val path = Path().apply { moveTo(cx, cy) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 55L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        dispatchGesture(gesture, null, null)
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN && event.action == KeyEvent.ACTION_DOWN) {
            val now = System.currentTimeMillis()
            volDownCount = if (now - lastVolTime < 800L) volDownCount + 1 else 1
            lastVolTime = now

            if (volDownCount >= 3) {
                volDownCount = 0
                CopilotCoreState.currentMode = CopilotMode.NORMAL
                CopilotCoreState.isSystemPaused = true
                val url = "${DynamicEndpointManager.getUrl(this)}/emergency/kill"
                val req = Request.Builder().url(url)
                    .post("{}".toRequestBody("application/json".toMediaType()))
                    .build()
                killSwitchClient.newCall(req).enqueue(object : Callback {
                    override fun onFailure(call: okhttp3.Call, e: IOException) {}
                    override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                        response.close()
                    }
                })
                return true
            }
        }
        return super.onKeyEvent(event)
    }

    /** Captura de tela real via acessibilidade (API 30+). Salva em Pictures/CopilotUltra3D. */
    fun tirarScreenshot(): Boolean {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) return false
        var ok = false
        val latch = java.util.concurrent.CountDownLatch(1)
        try {
            takeScreenshot(0, screenshotExecutor,
                object : android.accessibilityservice.AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(result: android.accessibilityservice.AccessibilityService.ScreenshotResult) {
                        try {
                            val bitmap = android.graphics.Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)
                            if (bitmap != null) {
                                val values = android.content.ContentValues().apply {
                                    put(android.provider.MediaStore.Images.Media.DISPLAY_NAME,
                                        "COPILOT_${System.currentTimeMillis()}.png")
                                    put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png")
                                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                                        put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/CopilotUltra3D")
                                        put(android.provider.MediaStore.Images.Media.IS_PENDING, 1)
                                    }
                                }
                                val uri = contentResolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                                if (uri != null) {
                                    contentResolver.openOutputStream(uri)?.use { out ->
                                        bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
                                    }
                                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                                        values.clear()
                                        values.put(android.provider.MediaStore.Images.Media.IS_PENDING, 0)
                                        contentResolver.update(uri, values, null, null)
                                    }
                                    ok = true
                                }
                                bitmap.recycle()
                                result.hardwareBuffer.close()
                            }
                        } catch (_: Exception) { ok = false }
                        latch.countDown()
                    }
                    override fun onFailure(errorCode: Int) {
                        latch.countDown()
                    }
                })
            latch.await(3, java.util.concurrent.TimeUnit.SECONDS)
        } catch (_: Exception) {
            return false
        }
        return ok
    }

    /**
     * Visão real: captura a tela e retorna imagem em Base64 (JPEG) para enviar à IA.
     * Usado pelo comando "ver/analisar a tela" (hub aceita imagem_b64).
     */
    fun capturarScreenshotBase64(): String? {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) return null
        var base64: String? = null
        val latch = java.util.concurrent.CountDownLatch(1)
        try {
            takeScreenshot(0, screenshotExecutor,
                object : android.accessibilityservice.AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(result: android.accessibilityservice.AccessibilityService.ScreenshotResult) {
                        try {
                            val hw = android.graphics.Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)
                            if (hw != null) {
                                // Hardware buffer -> software bitmap para comprimir
                                val sw = hw.copy(android.graphics.Bitmap.Config.ARGB_8888, false)
                                hw.recycle()
                                result.hardwareBuffer.close()
                                val bmp = sw ?: return
                                // Reduz resolução para caber no payload da nuvem (máx ~1280px no lado maior)
                                val maxSide = 1280
                                val w = bmp.width
                                val h = bmp.height
                                val scaled = if (w > maxSide || h > maxSide) {
                                    val ratio = minOf(maxSide.toFloat() / w, maxSide.toFloat() / h)
                                    android.graphics.Bitmap.createScaledBitmap(bmp, (w * ratio).toInt().coerceAtLeast(1), (h * ratio).toInt().coerceAtLeast(1), true)
                                } else bmp
                                val baos = java.io.ByteArrayOutputStream()
                                scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 72, baos)
                                base64 = android.util.Base64.encodeToString(baos.toByteArray(), android.util.Base64.NO_WRAP)
                                if (scaled !== bmp) scaled.recycle()
                                bmp.recycle()
                            } else {
                                try { result.hardwareBuffer.close() } catch (_: Exception) {}
                            }
                        } catch (_: Exception) {}
                        latch.countDown()
                    }
                    override fun onFailure(errorCode: Int) {
                        latch.countDown()
                    }
                })
            latch.await(4, java.util.concurrent.TimeUnit.SECONDS)
        } catch (_: Exception) {
            return null
        }
        return base64
    }

    override fun onInterrupt() {
        instance = null
    }
}
