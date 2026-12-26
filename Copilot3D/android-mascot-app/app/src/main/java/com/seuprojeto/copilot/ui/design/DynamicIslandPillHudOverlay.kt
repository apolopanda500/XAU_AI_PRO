package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.CountDownTimer
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.seuprojeto.copilot.MainActivity
import com.seuprojeto.copilot.MascotOverlayService
import com.seuprojeto.copilot.ScreenEventLog
import com.seuprojeto.copilot.automation.engine.BrazilianTemporalChronosEngine
import com.seuprojeto.copilot.automation.engine.LiveWorkAndTokenTelemetryTracker
import com.seuprojeto.copilot.automation.engine.NotificationCommandReceiver
import com.seuprojeto.copilot.automation.engine.RealtimeNotificationCommandCenter

object DynamicIslandPillHudOverlay {

    private var pillWindowView: LinearLayout? = null
    private var expandido = false
    private var timerRegressivo: CountDownTimer? = null
    private var textoTimerAtivo: String? = null
    private val uiHandler = Handler(Looper.getMainLooper())
    private var refreshLoop: Runnable? = null

    private fun dp(context: Context, v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    /**
     * Exibe ou atualiza a Pílula Dinâmica (Dynamic Island) no topo central da tela.
     * Instância única no WindowManager; toques fora da pílula passam livremente.
     */
    /** Pílula flutuante NÃO fica presa com o app aberto; só aparece em background. */
    private fun appAberto(context: Context): Boolean {
        val porAcessibilidade = runCatching {
            ScreenEventLog.appForeground == context.packageName
        }.getOrDefault(false)
        val porServico = runCatching { MascotOverlayService.isAppEmPrimeiroPlano() }.getOrDefault(false)
        return porAcessibilidade || porServico
    }

    fun exibirOuAtualizarDynamicPill(context: Context) {
        if (!Settings.canDrawOverlays(context)) return

        if (appAberto(context)) {
            removerDynamicPill(context)
            return
        }

        val sp = context.getSharedPreferences("copilot_prefs", Context.MODE_PRIVATE)
        if (!sp.getBoolean("modo_mestre_unificado_ativo", true)) {
            removerDynamicPill(context)
            return
        }

        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        if (pillWindowView == null) {
            val novaPill = construirViewPill(context)
            val params = criarLayoutParamsPill(context, expandido)
            try {
                wm.addView(novaPill, params)
                pillWindowView = novaPill
                iniciarLoopAtualizacao(context)
            } catch (_: Exception) {}
        } else {
            atualizarConteudoPill(context)
        }
    }

    fun removerDynamicPill(context: Context) {
        refreshLoop?.let { uiHandler.removeCallbacks(it) }
        refreshLoop = null
        timerRegressivo?.cancel()
        timerRegressivo = null
        textoTimerAtivo = null
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        pillWindowView?.let { v ->
            try { wm.removeViewImmediate(v) } catch (_: Exception) {}
        }
        pillWindowView = null
        expandido = false
    }

    private fun criarLayoutParamsPill(context: Context, isExpanded: Boolean): WindowManager.LayoutParams {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val largura = if (isExpanded) dp(context, 324) else dp(context, 176)
        val altura = if (isExpanded) WindowManager.LayoutParams.WRAP_CONTENT else dp(context, 34)

        return WindowManager.LayoutParams(
            largura,
            altura,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(context, 8)
        }
    }

    private fun construirViewPill(context: Context): LinearLayout {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val corFundoBtn = tema.bgInput()
        val corBordaBtn = tema.borderCard()
        val corTextoBtn = tema.textPrimary()
        val corTextoSec = tema.textSecondary()
        val corAccent = tema.accent()
        val corSobreAccent = if (tema.isLight) Color.WHITE else Color.parseColor("#04101C")

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(context, 12), dp(context, 6), dp(context, 12), dp(context, 6))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 20).toFloat()
                setColor(tema.bgCard())
                setStroke(dp(context, 2), tema.accent())
            }
        }

        val rowCompact = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val dotStatus = TextView(context).apply {
            text = "●"
            textSize = 10f
            setTextColor(if (tema.isLight) Color.parseColor("#15803D") else Color.parseColor("#00E676"))
            setPadding(0, 0, dp(context, 6), 0)
        }

        val txtCompactInfo = TextView(context).apply {
            tag = "txt_pill_compact"
            text = "Copilot 3D"
            textSize = 11f
            maxLines = 1
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(tema.textPrimary())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val txtBadgeRight = TextView(context).apply {
            tag = "txt_pill_badge"
            text = "100%"
            textSize = 10f
            typeface = Typeface.MONOSPACE
            setTextColor(tema.accent())
        }

        rowCompact.addView(dotStatus)
        rowCompact.addView(txtCompactInfo)
        rowCompact.addView(txtBadgeRight)
        root.addView(rowCompact)

        val expandedPanel = LinearLayout(context).apply {
            tag = "panel_pill_expanded"
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, dp(context, 8), 0, dp(context, 4))
        }

        val txtDetalheLive = TextView(context).apply {
            tag = "txt_pill_detalhe"
            textSize = 10.5f
            typeface = Typeface.MONOSPACE
            setTextColor(tema.textSecondary())
            setPadding(0, 0, 0, dp(context, 6))
        }
        expandedPanel.addView(txtDetalheLive)

        val progressBar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            tag = "prog_pill_bar"
            max = 100
            progress = 100
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 6)).apply {
                setMargins(0, 0, 0, dp(context, 8))
            }
        }
        expandedPanel.addView(progressBar)

        val rowActions = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }

        fun criarBtnPill(rotulo: String, corBg: Int, corTxt: Int, corBorda: Int, onClick: () -> Unit): TextView {
            return TextView(context).apply {
                text = rotulo
                textSize = 10f
                gravity = Gravity.CENTER
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(corTxt)
                setPadding(dp(context, 6), dp(context, 6), dp(context, 6), dp(context, 6))
                background = GradientDrawable().apply {
                    cornerRadius = dp(context, 8).toFloat()
                    setColor(corBg)
                    setStroke(dp(context, 1), corBorda)
                }
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(2, 0, 2, 0)
                }
                setOnClickListener { onClick() }
            }
        }

        rowActions.addView(criarBtnPill("Abrir App", corAccent, corSobreAccent, tema.accentAlt()) {
            alternarExpansao(context, false)
            try {
                context.startActivity(Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                })
            } catch (_: Exception) {}
        })

        rowActions.addView(criarBtnPill("Voz", corFundoBtn, corTextoBtn, corBordaBtn) {
            alternarExpansao(context, false)
            try {
                context.sendBroadcast(Intent(context, NotificationCommandReceiver::class.java).apply {
                    action = RealtimeNotificationCommandCenter.ACTION_NOTIF_VOZ
                })
            } catch (_: Exception) {}
        })

        rowActions.addView(criarBtnPill("Timer 1m", corFundoBtn, corTextoBtn, corBordaBtn) {
            iniciarTimerNaDynamicIsland(context)
        })

        rowActions.addView(criarBtnPill("Fechar", corFundoBtn, corTextoSec, corBordaBtn) {
            alternarExpansao(context, false)
        })

        expandedPanel.addView(rowActions)
        root.addView(expandedPanel)

        root.setOnClickListener { alternarExpansao(context, !expandido) }
        return root
    }

    private fun alternarExpansao(context: Context, expandir: Boolean) {
        expandido = expandir
        val view = pillWindowView ?: return
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

        view.findViewWithTag<LinearLayout>("panel_pill_expanded")?.visibility =
            if (expandido) View.VISIBLE else View.GONE

        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        view.background = GradientDrawable().apply {
            cornerRadius = dp(context, if (expandido) 18 else 20).toFloat()
            setColor(tema.bgCard())
            setStroke(dp(context, 2), tema.accent())
        }

        try {
            wm.updateViewLayout(view, criarLayoutParamsPill(context, expandido))
        } catch (_: Exception) {}
        atualizarConteudoPill(context)
    }

    private fun iniciarTimerNaDynamicIsland(context: Context) {
        timerRegressivo?.cancel()
        timerRegressivo = object : CountDownTimer(60_000L, 1_000L) {
            override fun onTick(ms: Long) {
                val seg = ms / 1000L
                textoTimerAtivo = "00:${seg.toString().padStart(2, '0')}"
                atualizarConteudoPill(context)
            }
            override fun onFinish() {
                textoTimerAtivo = null
                atualizarConteudoPill(context)
            }
        }.start()
    }

    fun atualizarConteudoPill(context: Context) {
        // Requisito de tela limpa: pílula só aparece em background; com o app em
        // primeiro plano, qualquer instância é removida imediatamente.
        if (appAberto(context)) {
            removerDynamicPill(context)
            return
        }

        val view = pillWindowView ?: return
        val snapWork = LiveWorkAndTokenTelemetryTracker.obterSnapshot(context)
        val totalTok = snapWork.tokensEntradaSessao + snapWork.tokensSaidaSessao
        val horaRj = BrazilianTemporalChronosEngine.obterSnapshotTemporalAtual().dataHoraFormatada.substringAfter(" ").take(5)

        val txtCompact = view.findViewWithTag<TextView>("txt_pill_compact")
        val txtBadge = view.findViewWithTag<TextView>("txt_pill_badge")
        val txtDetalhe = view.findViewWithTag<TextView>("txt_pill_detalhe")
        val progBar = view.findViewWithTag<ProgressBar>("prog_pill_bar")

        when {
            snapWork.emExecucao -> {
                txtCompact?.text = snapWork.nomeTrabalhoAtual.take(18)
                txtBadge?.text = "${snapWork.progressoPct}%"
                txtDetalhe?.text = "${snapWork.etapaAtual}\nTokens: ${snapWork.tokensEntradaSessao} in / ${snapWork.tokensSaidaSessao} out"
                progBar?.progress = snapWork.progressoPct.coerceIn(0, 100)
            }
            textoTimerAtivo != null -> {
                txtCompact?.text = "Timer Ativo"
                txtBadge?.text = textoTimerAtivo
                txtDetalhe?.text = "Contagem regressiva em andamento · $horaRj"
                progBar?.progress = 100
            }
            else -> {
                txtCompact?.text = "Copilot · $horaRj"
                txtBadge?.text = "${totalTok}t"
                txtDetalhe?.text = "Último: ${snapWork.ultimoTrabalhoConcluido}\nTokens Sessão: $totalTok tok · Pronto"
                progBar?.progress = 100
            }
        }
    }

    private fun iniciarLoopAtualizacao(context: Context) {
        refreshLoop?.let { uiHandler.removeCallbacks(it) }
        val r = object : Runnable {
            override fun run() {
                if (pillWindowView != null) {
                    atualizarConteudoPill(context)
                    uiHandler.postDelayed(this, 3_000L)
                }
            }
        }
        refreshLoop = r
        uiHandler.postDelayed(r, 3_000L)
    }
}
