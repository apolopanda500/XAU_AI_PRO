package com.seuprojeto.copilot.ui.design

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.SystemClock
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.seuprojeto.copilot.MarketData
import com.seuprojeto.copilot.MascotOverlayService
import com.seuprojeto.copilot.MiniChartView
import com.seuprojeto.copilot.automation.engine.InstitutionalOrderflowTerminalEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL

object ChartFullscreenAndLiveNewsAddon {

    /** True enquanto a tela cheia do gráfico está aberta (a aba Mercado não deve escrever no gráfico). */
    fun telaCheiaAtiva(): Boolean = dialogTelaCheiaAtivo?.isShowing == true

    @Volatile
    private var dialogTelaCheiaAtivo: Dialog? = null

    private fun dp(context: Context, v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    fun criarCardNoticiasTempoReal(
        context: Context,
        scope: CoroutineScope
    ): LinearLayout {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 10), dp(context, 9), dp(context, 10), dp(context, 9))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 12).toFloat()
                setColor(tema.bgCard())
                setStroke(dp(context, 2), tema.borderCard())
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, dp(context, 8)) }
        }
        card.addView(TextView(context).apply {
            text = "Notícias do Mercado"
            textSize = 12f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(tema.textPrimary())
        })
        val lista = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        card.addView(lista)

        lista.addView(TextView(context).apply {
            text = "Buscando manchetes..."
            textSize = 10.5f
            setTextColor(tema.textSecondary())
        })

        scope.launch(Dispatchers.IO) {
            val itens = mutableListOf<Pair<String, String>>()
            val conn = runCatching {
                val url = URL("https://news.google.com/rss/search?q=economia+mercado+financeiro&hl=pt-BR&gl=BR&ceid=BR:pt-419")
                (url.openConnection() as HttpURLConnection).apply {
                    setRequestProperty("User-Agent", "CopilotUltra3D/13.0")
                    connectTimeout = 7_000
                    readTimeout = 9_000
                }
            }.getOrNull()

            if (conn != null) {
                try {
                    if (conn.responseCode == 200) {
                        val xml = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                        val parser = XmlPullParserFactory.newInstance().newPullParser()
                        parser.setInput(StringReader(xml))
                        var dentro = false
                        var titulo = ""
                        var link = ""
                        var ev = parser.eventType
                        while (ev != XmlPullParser.END_DOCUMENT && itens.size < 6) {
                            val tag = parser.name ?: ""
                            when (ev) {
                                XmlPullParser.START_TAG -> {
                                    if (tag == "item") dentro = true
                                    else if (dentro && tag == "title") titulo = runCatching { parser.nextText().trim() }.getOrDefault("")
                                    else if (dentro && tag == "link") link = runCatching { parser.nextText().trim() }.getOrDefault("")
                                }
                                XmlPullParser.END_TAG -> {
                                    if (tag == "item" && titulo.isNotBlank() && link.isNotBlank()) {
                                        itens.add(titulo to link)
                                        dentro = false
                                        titulo = ""
                                        link = ""
                                    }
                                }
                            }
                            ev = parser.next()
                        }
                    }
                } catch (_: Exception) {
                } finally {
                    runCatching { conn.disconnect() }
                }
            }

            withContext(Dispatchers.Main) {
                if (!card.isAttachedToWindow) return@withContext
                lista.removeAllViews()
                if (itens.isEmpty()) {
                    lista.addView(TextView(context).apply {
                        text = "Sem manchetes no momento (offline)."
                        textSize = 10.5f
                        setTextColor(tema.textSecondary())
                    })
                } else {
                    itens.forEach { (titulo, link) ->
                        lista.addView(TextView(context).apply {
                            text = com.seuprojeto.copilot.automation.engine.AutoLanguageDetectorAndTranslator
                                .traduzirAutomaticamenteParaPtBr(titulo)
                            textSize = 10.5f
                            setTextColor(tema.textPrimary())
                            setPadding(dp(context, 4), dp(context, 5), dp(context, 4), dp(context, 5))
                            setOnClickListener {
                                runCatching {
                                    com.seuprojeto.copilot.automation.engine.AndroidExternalExecutionBridge
                                        .abrirNoNavegadorReal(context, link)
                                }
                            }
                        })
                    }
                }
            }
        }
        return card
    }

    /**
     * Tela cheia 100% dedicada apenas ao gráfico limpo (estilo MT5 / XM Global Mobile).
     */
    fun abrirGraficoEmTelaCheia(
        context: Context,
        chartView: MiniChartView,
        simboloAtual: String,
        onTrocarTimeframe: (String) -> Unit,
        onAbrirIndicadores: () -> Unit = {
            MexcIndicatorsProModalBuilder.abrirModalIndicadoresMexc(context) {
                chartView.invalidarCacheCalorLateral()
                chartView.postInvalidate(); chartView.invalidate()
            }
        },
        onAbrirScripts: () -> Unit = {
            ChartRealScriptEngine.abrirEditorDiretoNoGrafico(context) {
                chartView.postInvalidate(); chartView.invalidate()
            }
        },
        onSincronizarAoSair: () -> Unit = {},
        onSelecionarSimbolo: (String) -> Unit = {}
    ) {
        // Proteção contra dupla abertura (dois toques rápidos no ⛶).
        if (dialogTelaCheiaAtivo?.isShowing == true) return

        // Ativo em foco na Tela Cheia: nunca vazio. Se o chamador não passou símbolo,
        // herda o que já está desenhado no gráfico (evita topo sem nome e gráfico "morto").
        var simboloFs = chartView.simboloAtual().trim().ifBlank { simboloAtual.trim().uppercase() }
        var forcarCandlesAgora = false
        val simboloAberturaFs = simboloFs

        val parentOriginal = chartView.parent as? ViewGroup ?: return
        val indexOriginal = parentOriginal.indexOfChild(chartView)
        val paramsOriginais = chartView.layoutParams
        val activity = context as? Activity
        val orientacaoOriginal = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED

        val mascoteEstavaVisivel = MascotOverlayService.instance != null
        runCatching { MascotOverlayService.instance?.atualizarVisibilidadePorAba(false) }

        chartView.atualizarSimbolo(simboloFs)
        // false: Liquidações/Sinais/Display funcionam livremente (cada camada tem toggle próprio).
        chartView.modoTelaCheiaLimpa = false
        parentOriginal.removeView(chartView)

        val bgFundo = Color.parseColor("#060A12")
        val bgBarra = Color.parseColor("#0B111E")
        val bordaSutil = Color.parseColor("#182234")
        val cianoAtivo = Color.parseColor("#00E5FF")
        val verdeMt5 = Color.parseColor("#00C853")

        val dialog = Dialog(context, android.R.style.Theme_NoTitleBar_Fullscreen)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setCancelable(true)
        dialog.setCanceledOnTouchOutside(false)
        dialogTelaCheiaAtivo = dialog

        val root = FrameLayout(context).apply {
            setBackgroundColor(bgFundo)
            clipChildren = false
            clipToPadding = false
        }

        val main = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bgFundo)
            clipChildren = false
            clipToPadding = false
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val sys = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            main.setPadding(sys.left, sys.top, sys.right, sys.bottom)
            insets
        }

        fun aplicarEstiloPill(tv: TextView, corTexto: Int, corFundo: Int, bordaCor: Int = bordaSutil) {
            tv.setTextColor(corTexto)
            tv.background = GradientDrawable().apply {
                cornerRadius = dp(context, 5).toFloat()
                setColor(corFundo)
                setStroke(1, bordaCor)
            }
        }

        fun pill(rotulo: String, corTexto: Int, corFundo: Int, onClick: () -> Unit): TextView {
            return TextView(context).apply {
                text = rotulo
                textSize = 10.5f
                includeFontPadding = false
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER
                minHeight = dp(context, 28)
                minWidth = dp(context, 30)
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setPadding(dp(context, 7), dp(context, 3), dp(context, 7), dp(context, 3))
                aplicarEstiloPill(this, corTexto, corFundo)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, dp(context, 4), 0) }
                isClickable = true
                isEnabled = true
                isFocusable = false
                setOnClickListener { runCatching { onClick() } }
            }
        }

        // Painel rápido do Copilot (criar scripts/setups/editar linhas) dentro da tela cheia.
        val copilotPanel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setBackgroundColor(bgBarra)
            setPadding(dp(context, 10), dp(context, 8), dp(context, 10), dp(context, 8))
            layoutParams = FrameLayout.LayoutParams(
                dp(context, 300),
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.END or Gravity.TOP
            ).apply { topMargin = dp(context, 48) }
            elevation = dp(context, 8).toFloat()
        }
        val cmdRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val inputCmd = android.widget.EditText(context).apply {
            hint = "ema(50) · hline(47800) · limpar"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
            textSize = 12f
            setSingleLine(true)
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 6).toFloat()
                setColor(Color.parseColor("#111827"))
                setStroke(1, bordaSutil)
            }
            setPadding(dp(context, 8), dp(context, 6), dp(context, 8), dp(context, 6))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnAplicarCmd = pill("Aplicar", Color.parseColor("#04101C"), cianoAtivo) {
            val cmd = inputCmd.text?.toString().orEmpty().trim()
            if (cmd.isNotEmpty()) {
                if (cmd.equals("limpar", true)) {
                    runCatching { ChartRealScriptEngine.limparTodosScripts(context) }
                } else {
                    runCatching { ChartRealScriptEngine.compilarEAdicionarScript(context, cmd) }
                }
                chartView.postInvalidate(); chartView.invalidate()
            }
        }
        cmdRow.addView(inputCmd)
        cmdRow.addView(btnAplicarCmd)
        val copilotHead = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(context, 6))
        }
        copilotHead.addView(TextView(context).apply {
            text = "Copilot IA"
            textSize = 13f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        copilotHead.addView(pill("✕", Color.WHITE, Color.parseColor("#DC2626")) {
            copilotPanel.visibility = View.GONE
        })
        copilotPanel.addView(copilotHead)
        copilotPanel.addView(TextView(context).apply {
            text = "Digite um comando e toque Aplicar: ema(50), hline(47800) ou limpar."
            textSize = 10.5f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, 0, 0, dp(context, 6))
        })
        copilotPanel.addView(cmdRow)

        val quickRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(context, 4), 0, 0)
        }
        quickRow.addView(pill("⚡ Setup", Color.parseColor("#04101C"), verdeMt5) {
            val c = chartView.obterCandlesAtuais() // Triple(highs, lows, closes)
            val msg = ChartInteractiveDrawingToolsEngine.criarSetupAutomatico(simboloFs, c.first, c.second, c.third)
            android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
            chartView.postInvalidate(); chartView.invalidate()
        })
        quickRow.addView(pill("Cor", cianoAtivo, Color.parseColor("#111827")) { ChartInteractiveDrawingToolsEngine.ciclarCorSelecionado(simboloFs); chartView.postInvalidate() })
        quickRow.addView(pill("Espessura", Color.WHITE, Color.parseColor("#111827")) { ChartInteractiveDrawingToolsEngine.alternarEspessuraEstudoSelecionado(simboloFs); chartView.postInvalidate() })
        quickRow.addView(pill("Preço", Color.parseColor("#FACC15"), Color.parseColor("#111827")) { ChartInteractiveDrawingToolsEngine.abrirEditorPrecoExato(context, simboloFs) { chartView.postInvalidate() } })
        quickRow.addView(pill("Duplicar", Color.parseColor("#38BDF8"), Color.parseColor("#111827")) { ChartInteractiveDrawingToolsEngine.clonarEstudoSelecionado(simboloFs, 0.0); chartView.postInvalidate() })
        quickRow.addView(pill("Excluir", Color.WHITE, Color.parseColor("#DC2626")) { ChartInteractiveDrawingToolsEngine.excluirEstudoSelecionado(simboloFs); chartView.postInvalidate() })
        val quickScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(quickRow)
        }
        copilotPanel.addView(quickScroll)

        val extraRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(context, 4), 0, 0)
        }
        extraRow.addView(pill("✕ Sair", Color.parseColor("#04101C"), verdeMt5) { dialog.dismiss() })
        var emPaisagemFs = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val btnGirarFs = pill(if (emPaisagemFs) "Retrato" else "Girar", Color.WHITE, Color.parseColor("#1E3A8A")) {}
        btnGirarFs.setOnClickListener {
            emPaisagemFs = !emPaisagemFs
            activity?.requestedOrientation = if (emPaisagemFs) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            btnGirarFs.text = if (emPaisagemFs) "Retrato" else "Girar"
            ViewCompat.requestApplyInsets(root)
        }
        extraRow.addView(btnGirarFs)
        extraRow.addView(pill("AUTO", verdeMt5, Color.parseColor("#111827")) {
            chartView.resetarParaTempoRealTradingView()
            chartView.postInvalidate(); chartView.invalidate()
        })
        copilotPanel.addView(extraRow)

        val formatoAntes = TradingViewProFeaturesEngine.formatoAtual
        TradingViewProFeaturesEngine.formatoAtual = FormatoGraficoTv.CANDLES

        val tfInicialCanonFs = MarketData.timeframeIdCanonico(
            context.getSharedPreferences("copilot_setup_prefs", Context.MODE_PRIVATE)
                .getString("tf_ativo", "1h") ?: "1h"
        )
        val rotuloAtualFs = chartView.rotuloTimeframeAtual().ifBlank {
            runCatching { MarketData.timeframe(tfInicialCanonFs).rotulo }.getOrDefault(tfInicialCanonFs)
        }
        val workspaceXm = XmGlobalChartWorkspaceBuilder.criarWorkspaceXmGlobal(
            context = context,
            chartView = chartView,
            simboloAtual = simboloFs,
            timeframeAtual = rotuloAtualFs,
            onSelecionarTimeframe = { tf ->
                // Salva TF e força reload local. NÃO chama o callback externo aqui porque
                // no Mercado ele reconstrói a aba inteira (cria outro chartView) e
                // dessincroniza o fullscreen que está segurando este chartView.
                runCatching {
                    val tfId = MarketData.timeframeIdCanonico(tf)
                    context.getSharedPreferences("copilot_setup_prefs", Context.MODE_PRIVATE)
                        .edit().putString("tf_ativo", tfId).apply()
                }
                forcarCandlesAgora = true
                chartView.postInvalidate(); chartView.invalidate()
            },
            onAbrirIndicadores = { onAbrirIndicadores() },
            onOrdemRapida = { isCompra ->
                val ladoTxt = if (isCompra) "COMPRA" else "VENDA"
                android.app.AlertDialog.Builder(context)
                    .setTitle("Confirmar ordem — $ladoTxt")
                    .setMessage("$ladoTxt a mercado em $simboloFs?\n\nA execução real exige conexão com a plataforma ativa. Nada será enviado agora.")
                    .setPositiveButton("Confirmar") { _, _ ->
                        android.widget.Toast.makeText(context, "Ordem simulada registrada (sem envio).", android.widget.Toast.LENGTH_SHORT).show()
                    }
                    .setNegativeButton("Cancelar", null)
                    .show()
            },
            onAbrirCopilot = {
                copilotPanel.visibility = if (copilotPanel.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            },
            onAlternarTelaCheia = { dialog.dismiss() },
            onTrocarSimbolo = { novo ->
                simboloFs = novo.trim().uppercase()
                // Persiste JÁ: o loop da aba Mercado também escreve neste mesmo gráfico.
                // Sem isso ele recarregava o ativo antigo e contaminava a série nova.
                runCatching { Mt5ProfitMarketSuiteBuilder.salvarAtivoFocado(context, simboloFs) }
                chartView.atualizarSimbolo(simboloFs)
                forcarCandlesAgora = true
                chartView.postInvalidate(); chartView.invalidate()
            }
        )

        chartView.elevation = 0f
        chartView.translationZ = 0f
        chartView.isClickable = true
        chartView.modoTelaCheiaLimpa = false
        main.addView(workspaceXm)
        root.addView(main)
        root.addView(copilotPanel)


        // Loop ao vivo dedicado (nunca congela na tela cheia).
        var ultimoRefreshCandlesMs = 0L
        val sync = object : Runnable {
            override fun run() {
                if (!dialog.isShowing) return
                val agora = SystemClock.elapsedRealtime()
                val tfAtivo = MarketData.timeframeIdCanonico(
                    context.getSharedPreferences("copilot_setup_prefs", Context.MODE_PRIVATE)
                        .getString("tf_ativo", "1h") ?: "1h"
                )
                val precisaCandles = forcarCandlesAgora || (agora - ultimoRefreshCandlesMs) >= 6_000L
                if (precisaCandles) ultimoRefreshCandlesMs = agora
                forcarCandlesAgora = false

                // Tick imediato do mid real do DOM (sem rede) quando o stream está ativo.
                // Guarda de escala: mid de referência (BTC no DOM de forex) nunca entra no gráfico.
                val mid = InstitutionalOrderflowTerminalEngine.precoMidDom
                if (mid > 0.0) {
                    val ultimoClose = chartView.obterCandlesAtuais().third.lastOrNull() ?: 0.0
                    val razaoMid = if (ultimoClose > 0.0) mid / ultimoClose else 0.0
                    if (ultimoClose <= 0.0 || razaoMid in 0.5..2.0) {
                        runCatching { chartView.atualizarPrecoAoVivo(mid) }
                    }
                }

                Thread {
                    val candles = if (precisaCandles) {
                        runCatching {
                            MarketData.fetchCandles(simboloFs, tfAtivo, force = true, context = context.applicationContext)
                        }.getOrNull()?.takeIf { it.valido }
                            ?: runCatching {
                                MarketData.fetchCandles(simboloFs, tfAtivo, force = false, context = context.applicationContext)
                            }.getOrNull()?.takeIf { it.valido }
                    } else null
                    val quote = if (candles == null && mid <= 0.0) {
                        val yahooSym = MarketData.UNIVERSO.values.flatten()
                            .firstOrNull { it.first.equals(simboloFs, true) }?.second ?: simboloFs
                        runCatching { MarketData.fetchQuoteCustom(simboloFs, yahooSym) }.getOrNull()
                    } else null

                    chartView.post {
                        if (!dialog.isShowing) return@post
                        if (candles != null && candles.valido) {
                            val rotulo = runCatching { MarketData.timeframe(candles.timeframe).rotulo }
                                .getOrDefault(tfAtivo)
                            // Nunca apaga crosshair/mira nem prende a câmera no sync de 6s.
                            chartView.atualizarDadosSemPrenderCamera(
                                candles.open, candles.high, candles.low, candles.close,
                                candles.volume, candles.times, candles.fonte, rotulo
                            )
                            // Notifica HUD/listeners com o fechamento atual (escala do símbolo vigente).
                            candles.close.lastOrNull()?.let { ultimo ->
                                runCatching { chartView.atualizarPrecoAoVivo(ultimo) }
                            }
                        } else if (quote != null && quote.preco > 0.0) {
                            chartView.atualizarPrecoAoVivo(quote.preco)
                        }
                        chartView.postInvalidate()
                        chartView.invalidate()
                    }
                }.start()

                chartView.postDelayed(this, 1_000L)
            }
        }
        chartView.postDelayed(sync, 250L)

        dialog.setContentView(root)
        dialog.window?.let { win ->
            WindowCompat.setDecorFitsSystemWindows(win, false)
            win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            win.setBackgroundDrawableResource(android.R.color.transparent)
            win.clearFlags(
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            )
            win.addFlags(WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                win.attributes = win.attributes.apply {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                win.insetsController?.let { ctrl ->
                    ctrl.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                    ctrl.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                }
            } else {
                @Suppress("DEPRECATION")
                win.decorView.systemUiVisibility = (
                    View.SYSTEM_UI_FLAG_FULLSCREEN
                        or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    )
            }
        }

        dialog.setOnDismissListener {
            dialogTelaCheiaAtivo = null
            chartView.removeCallbacks(sync)
            chartView.modoTelaCheiaLimpa = false
            chartView.modoCabecalhoCompactoXm = false
            TradingViewProFeaturesEngine.formatoAtual = formatoAntes
            chartView.parent?.requestDisallowInterceptTouchEvent(false)
            activity?.requestedOrientation = orientacaoOriginal
            (chartView.parent as? ViewGroup)?.removeView(chartView)
            chartView.layoutParams = paramsOriginais
            if (indexOriginal in 0..parentOriginal.childCount) {
                parentOriginal.addView(chartView, indexOriginal)
            } else {
                parentOriginal.addView(chartView)
            }
            chartView.invalidarCacheCalorLateral()
            if (mascoteEstavaVisivel) {
                runCatching { MascotOverlayService.instance?.atualizarVisibilidadePorAba(true) }
            }
            // Voltou com outro ativo: persiste o foco e avisa quem chamou (aba reconstrói com o novo símbolo).
            if (simboloFs.isNotBlank() && !simboloFs.equals(simboloAberturaFs, ignoreCase = true)) {
                runCatching { Mt5ProfitMarketSuiteBuilder.salvarAtivoFocado(context, simboloFs) }
                runCatching { onSelecionarSimbolo(simboloFs) }
            }
            runCatching { onSincronizarAoSair() }
        }

        dialog.show()
        ViewCompat.requestApplyInsets(root)
    }
}

