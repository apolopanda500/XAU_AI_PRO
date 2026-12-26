/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Gráfico de CANDLES operacional - OHLC real)
 * DESENVOLVEDOR & AUTOR: Henrique De Carvalho
 * CONTATO / WHATSAPP: +55 (21) 98315-8911
 * E-MAIL: rickjax123@gmail.com
 * PROPRIEDADE INTELECTUAL EXCLUSIVA - TODOS OS DIREITOS RESERVADOS
 * ============================================================================
 * Gráfico reconstruído para uso operacional (estilo terminal de mercado):
 *  - Cabeçalho com ativo, preço vivo, variação % e OHLC do candle em foco
 *  - Eixo de preço à direita + etiqueta de preço vivo colorida
 *  - Eixo de tempo real (datas das velas) na base
 *  - Volume com escala própria e separador
 *  - Médias móveis EMA9 / EMA21 (toque na legenda liga/desliga)
 *  - Crosshair completo (linha vertical, horizontal, preço e data)
 *  - Pan (arrastar), zoom (pinça de 2 dedos) e "◀ AO VIVO"
 *  - Fontes escaladas por densidade (texto legível em qualquer tela)
 *  - Estado vazio claro (sem dados/rede) em vez de tela em branco
 * ============================================================================
 */

package com.seuprojeto.copilot

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.widget.OverScroller
import com.seuprojeto.copilot.ui.design.CenarioSimulado
import com.seuprojeto.copilot.ui.design.ChartMascotSimulationEngine
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Gráfico de velas japonesas operacional, com dados OHLC reais e navegação por toque. */
data class CandleOhlcSimples(val open: Float, val high: Float, val low: Float, val close: Float)

class MiniChartView(
    context: Context,
    symbolInicial: String = "XAUUSD"
) : View(context) {

    @Volatile private var symbol: String = symbolInicial.trim().ifBlank { "XAUUSD" }

    // ---------------- Dados ----------------
    private var opens: List<Double> = emptyList()
    private var highs: List<Double> = emptyList()
    private var lows: List<Double> = emptyList()
    private var closes: List<Double> = emptyList()
    private var volumes: List<Double> = emptyList()
    private var times: List<Long> = emptyList()
    private var fonte: String = ""
    private var rotuloTf: String = ""
    private var intraday: Boolean = false

    // ---------------- Estado de navegação (câmera livre estilo TradingView) ----------------
    private var visibleCount = 60
    private var visibleCountFloat = 60f       // escala contínua do pinch (sem saltos de 1 vela)
    private var offsetXCandles = 0f        // Câmera livre: 0 = live, >0 = passado, <0 = futuro
    private var panRestante = 0f          // sobra fracionária do arrasto (pan fino)
    private var crosshairX = -1f
    private var crosshairY = -1f
    private var mostrarCrosshair = false
    private var arrastandoCrosshair = false
    private var longPressAtivo = false
    private val longPressRunnable = Runnable {
        if (!isPinching && !arrastandoEixoPreco) {
            val modoLp = try { com.seuprojeto.copilot.ui.design.ChartScriptAndDrawingEngine.modoDesenho } catch (_: Exception) { com.seuprojeto.copilot.ui.design.ModoDesenhoChart.NAVEGAR }
            if (modoLp == com.seuprojeto.copilot.ui.design.ModoDesenhoChart.NAVEGAR) {
                mostrarCrosshair = true
                arrastandoCrosshair = true
                longPressAtivo = true
                crosshairX = lastTouchXDown.coerceIn(padLeft, (width - axisW).toFloat())
                crosshairY = lastTouchYDown.coerceIn(lastTopo, (height - dp(22f)).toFloat())
                try { performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS) } catch (_: Exception) {}
                invalidate()
            }
        }
    }
    private var lastTouchXDown = 0f
    private var lastTouchYDown = 0f
    private var mostrarMedias = true

    // ---------------- Escala de preço livre (eixo direito estilo TradingView) ----------------
    private var offsetYPreco = 0f          // Offset vertical livre da escala de preço
    private var zoomHorizontal = 1.0f      // Largura dos candles (pinch horizontal)
    private var zoomVertical = 1.0f        // Escala de altura dos candles (arraste no eixo/pinch)
    private var precoAuto: Boolean = true
    private var usuarioNavegandoPassado = false

    // ---------------- Modo VIVO / LIVRE ----------------
    // VIVO: câmera travada na borda ao vivo (qualquer arrasto destrava).
    // LIVRE: navegação livre; os dados continuam em tempo real.
    // Não existe retorno automático por tempo.
    @Volatile private var seguirAoVivoSempre: Boolean = false

    /** Tela cheia limpa estilo MT5/XM: sem HUD/heatmap/tags/bolhas sobre as velas (só o gráfico). */
    @Volatile var modoTelaCheiaLimpa: Boolean = false
    /** Liga/desliga somente o calor lateral (sem ativar VPVR/overlays no meio das velas). */
    @Volatile var mostrarCalorLateral: Boolean = true

    /** Cabeçalho interno de 1 linha estilo XM/TradingView (quando usado com a barra superior XM). */
    @Volatile var modoCabecalhoCompactoXm: Boolean = false

    /** Callback disparado a cada tick ao vivo para atualizar Bid/Ask na boleta XM. */
    var onPrecoAoVivoListener: ((precoAtual: Double, variacaoPct: Double) -> Unit)? = null

    /** Callbacks de gestão visual de ordens no gráfico (arraste de TP/SL e fechamento). */
    var onAlterarTpSlListener: ((ordemId: String, novoTp: Double?, novoSl: Double?) -> Unit)? = null
    var onFecharPosicaoListener: ((ordemId: String) -> Unit)? = null

    /** Disparado quando o usuário arrasta até perto da borda esquerda do histórico carregado. */
    var onCarregarMaisHistoricoListener: ((primeiroTimestampMs: Long) -> Unit)? = null
    @Volatile private var carregandoMaisHistorico = false
    @Volatile private var ultimoTimestampSolicitado = 0L
    private val aoVivoSempreRect = RectF()
    // Último preço recebido por streaming (tick a tick), se houver.
    @Volatile private var ultimoPrecoVivo: Double = 0.0
    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var arrastandoEixoPreco = false
    private var isPinching = false
    private var ultimoToqueMs = 0L
    private var ultimoToqueX = 0f
    private var ultimoToqueY = 0f
    private val autoRect = RectF()
    private var lastMaxVal = 1.0
    private var lastMinVal = 0.0
    private var lastTopo = 0f
    private var lastPrecoH = 1f
    private var lastInicio = 0
    private var lastFimDados = 0
    private var lastFimJanela = 0

    // Inércia do pan (rolagem "solta", como terminal/TradingView)
    private var velocityTracker: VelocityTracker? = null
    private val flingScroller = OverScroller(context).apply {
        setFriction(0.008f) // deslize longo e suave igual TradingView / XM Global
    }
    private var lastFlingX = 0
    private val flingRunnable = object : Runnable {
        override fun run() {
            if (flingScroller.computeScrollOffset()) {
                val x = flingScroller.currX
                aplicarPanPixels((x - lastFlingX).toFloat())
                lastFlingX = x
                postOnAnimation(this)
            }
        }
    }

    private var lastPanX = 0f
    private var lastPanY = 0f
    private var downX = 0f
    private var downY = 0f
    private var downTime = 0L
    private var gestoDefinido = false      // já decidiu entre pan horizontal / rolagem vertical
    private var gestoVertical = false      // dedo desceu/saiu pela página: deixa o ScrollView rolar
    private var arrastou = false           // houve movimento real (não é toque)

    private val touchSlop = android.view.ViewConfiguration.get(context).scaledTouchSlop.toFloat()

    private val aoVivoRect = RectF()
    private val legendaEmaRect = RectF()
    // Árvore dobrável de indicadores estilo MEXC (▾ EMA / ▾ VOL com valores ao vivo).
    private var legendaArvoreExpandida = true
    private val legendaArvoreRect = RectF()

    // ---------------- Densidade / medidas ----------------
    private val d = resources.displayMetrics.density
    private fun dp(v: Float) = v * d

    // ---------------- Para gestos de rolagem vertical sobre o gráfico ----------------
private fun sp(v: Float) = v * d * 0.96f

    private val headerH get() = if (modoCabecalhoCompactoXm) dp(4f) else dp(62f)
    private val timeAxisH get() = dp(18f)
    private val axisW get() = dp(58f)
    // Na tela cheia XM o dock lateral (38dp) flutua sobre o gráfico: desloca o desenho.
    private val padLeft get() = dp(8f) + if (modoCabecalhoCompactoXm) dp(38f) else 0f

    // ---------------- Paints ----------------
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2A2E39"); strokeWidth = max(1f, d * 0.7f); style = Paint.Style.STROKE
    }
    private val gridVerticalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1E222D"); strokeWidth = max(1f, d * 0.6f); style = Paint.Style.STROKE
    }
    private val separadorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#223044"); strokeWidth = max(1f, d * 0.8f); style = Paint.Style.STROKE
    }
    private val altaPaint = Paint().apply {
        color = Color.parseColor("#00E676"); style = Paint.Style.FILL
    }
    private val baixaPaint = Paint().apply {
        color = Color.parseColor("#FF1744"); style = Paint.Style.FILL
    }
    private val pavioAlta = Paint().apply {
        color = Color.parseColor("#69F0AE"); strokeWidth = max(1.4f, d * 1.15f); style = Paint.Style.STROKE
    }
    private val pavioBaixa = Paint().apply {
        color = Color.parseColor("#FF5252"); strokeWidth = max(1.4f, d * 1.15f); style = Paint.Style.STROKE
    }
    private val volAltaPaint = Paint().apply {
        color = Color.parseColor("#5500E676"); style = Paint.Style.FILL
    }
    private val volBaixaPaint = Paint().apply {
        color = Color.parseColor("#55FF1744"); style = Paint.Style.FILL
    }

    // Bolhas de cluster de volume (candles >= 1.8x a média) — paints reutilizados (zero-GC).
    // Calor lateral estilo Live BTC (paints reutilizados, zero-GC por frame).
    private val lateralHeatBgPaint = Paint().apply { style = Paint.Style.FILL }
    private val lateralHeatBorderPaint = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 1f }
    private val lateralHeatTxtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(7.5f)
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.LEFT
    }

    private val bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val bubbleTxtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; isFakeBoldText = true; textAlign = Paint.Align.CENTER
    }

    private val volMediaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F59E0B"); strokeWidth = max(1f, d * 0.8f); style = Paint.Style.STROKE
    }
    private val ema9Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F59E0B"); strokeWidth = max(1.4f, d * 1.1f)
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
    }
    private val ema21Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#A78BFA"); strokeWidth = max(1.4f, d * 1.1f)
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F8FAFC"); textSize = sp(12f); isFakeBoldText = true
    }
    private val smallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#9FB0C7"); textSize = sp(8.5f)
    }
    private val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#B4C4DA"); textSize = sp(9.5f); textAlign = Paint.Align.RIGHT
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
    }
    private val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#8A9BB3"); textSize = sp(8.5f); textAlign = Paint.Align.CENTER
    }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FCD34D"); textSize = sp(21f); isFakeBoldText = true
    }
    private val ohlcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E2E8F0"); textSize = sp(9f)
        typeface = android.graphics.Typeface.MONOSPACE
    }
    private val changePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(11f); isFakeBoldText = true
    }
    private val volumeLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#7C93B2"); textSize = sp(8f); isFakeBoldText = true
    }
    private val linhaPrecoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#38BDF8"); strokeWidth = max(1f, d * 0.8f); style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(dp(6f), dp(5f)), 0f)
    }
    private val crosshairPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#9FB3C8"); strokeWidth = max(1f, d * 0.8f); style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(dp(4f), dp(4f)), 0f)
    }
    private val tagBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val tagTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textSize = sp(9f); isFakeBoldText = true; textAlign = Paint.Align.CENTER
    }
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val mediaPath = Path()

    // Zero-GC no onDraw: paints/formatters/rect reutilizados durante pan, pinch e streaming.
    private val rectTmp = RectF()
    private val bordaFramePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = dp(1.2f) }
    private val axisBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val bordaEixoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = dp(1.2f) }
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = dp(1f) }
    private val linhaAtualPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = max(1f, d * 0.7f)
        pathEffect = DashPathEffect(floatArrayOf(dp(4f), dp(3f)), 0f)
    }
    private val tagRightTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textSize = sp(8.5f); typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.RIGHT
    }
    private val clockPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E2E8F0"); textSize = sp(7.0f)
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD); textAlign = Paint.Align.RIGHT
    }
    private val clockBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val scrollBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val scrollFgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val comparePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = max(1.5f, d * 1.2f); color = Color.parseColor("#FF9100") }

    // Throttle de ticks de rede: durante gesto (pan/pinch) redesenha a cada frame;
    // fora de gesto, agrupa ticks em ~15 FPS (65 ms) em vez de invalidar a cada pacote.
    private var emGestoToque = false
    private var ultimoFundoAplicado: Int = Int.MIN_VALUE
    private var tickInvalidatePend = false
    private val tickInvalidateRunnable = Runnable {
        tickInvalidatePend = false
        postInvalidateOnAnimation()
    }

    private fun invalidateCoalescedDeTick() {
        if (emGestoToque) {
            postInvalidateOnAnimation()
            return
        }
        if (tickInvalidatePend) return
        tickInvalidatePend = true
        postDelayed(tickInvalidateRunnable, 65L)
    }
    private val chipCenterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val emptyTitlePaint = Paint(textPaint).apply { textSize = sp(13f); color = Color.parseColor("#F87171") }
    private val areaFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val areaLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = max(1.8f, d * 1.4f); color = Color.parseColor("#00E5FF") }
    private val areaPath = Path()
    private val areaFillPath = Path()
    private val crosshairTimePaint = Paint(timePaint).apply { color = Color.WHITE }
    private val footerPaint = Paint(smallPaint).apply { color = Color.parseColor("#64748B") }
    private val fmtAno = SimpleDateFormat("yyyy", Locale.US)
    private val fmtClock = SimpleDateFormat("HH:mm:ss", Locale.US)

    private val fmtData = SimpleDateFormat("dd/MM", Locale.getDefault())
    private val fmtDataAno = SimpleDateFormat("MM/yy", Locale.getDefault())
    private val fmtDataHora = SimpleDateFormat("dd/MM/yy", Locale.getDefault())
    private val fmtHora = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val fmtDataHoraIntra = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())

    // Pinch nativo do sistema (ScaleGestureDetector): foco exato entre os dedos,
    // sem zona morta (Float e Int com o mesmo limite) e sem tremor de sensor capacitivo.
    private var lastPinchFocusX = 0f
    private var lastPinchFocusY = 0f

    private val scaleDetector = android.view.ScaleGestureDetector(
        context,
        object : android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: android.view.ScaleGestureDetector): Boolean {
                pararFling()
                removeCallbacks(longPressRunnable)
                isPinching = true
                gestoDefinido = true
                arrastou = true
                arrastandoCrosshair = false
                longPressAtivo = false
                visibleCountFloat = visibleCount.toFloat()
                lastPinchFocusX = detector.focusX
                lastPinchFocusY = detector.focusY
                return true
            }

            override fun onScale(detector: android.view.ScaleGestureDetector): Boolean {
                if (closes.size < 2) return false
                val factorBruto = detector.scaleFactor
                if (!factorBruto.isFinite() || factorBruto <= 0.01f) return false
                val spanX = detector.currentSpanX.coerceAtLeast(dp(16f))
                val prevSpanX = detector.previousSpanX.coerceAtLeast(dp(16f))
                val spanY = detector.currentSpanY.coerceAtLeast(dp(16f))
                val prevSpanY = detector.previousSpanY.coerceAtLeast(dp(16f))
                val scaleGeral = detector.scaleFactor.coerceIn(0.80f, 1.25f)

                val razao = detector.currentSpanX / detector.currentSpanY.coerceAtLeast(1f)
                val fxBruto = when {
                    razao > 2.4f -> (spanX / prevSpanX).coerceIn(0.80f, 1.25f)
                    razao < 0.42f -> 1f
                    else -> scaleGeral
                }
                val fyBruto = when {
                    razao < 0.42f -> (spanY / prevSpanY).coerceIn(0.80f, 1.25f)
                    razao > 2.4f -> 1f
                    else -> 1f + (scaleGeral - 1f) * 0.65f
                }
                val fx = fxBruto.takeIf { it.isFinite() && it > 0f } ?: 1f
                val fy = fyBruto.takeIf { it.isFinite() && it > 0f } ?: 1f

                // Zoom horizontal contínuo ancorado no foco (mesmo limite Float/Int: sem zona morta).
                val minVis = 12f
                val maxVis = max(12, closes.size.coerceAtMost(500)).toFloat()
                val antesVis = visibleCountFloat
                visibleCountFloat = (visibleCountFloat / fx).coerceIn(minVis, maxVis)
                val novoInt = visibleCountFloat.roundToInt().coerceIn(minVis.toInt(), maxVis.toInt())
                val chartW = (width - padLeft - axisW).toFloat().coerceAtLeast(1f)
                val fracFocoX = ((detector.focusX - padLeft) / chartW).coerceIn(0f, 1f)
                if (novoInt != visibleCount) {
                    offsetXCandles += (antesVis - visibleCountFloat) * (1f - fracFocoX)
                    visibleCount = novoInt
                    clampOffset()
                }

                if (abs(fy - 1f) > 0.001f) {
                    zoomVertical = (zoomVertical * fy).coerceIn(0.25f, 20f)
                    precoAuto = false
                }

                val mdx = detector.focusX - lastPinchFocusX
                val mdy = detector.focusY - lastPinchFocusY
                if (abs(mdx) > 0.1f) {
                    aplicarPanPixels(mdx)
                    usuarioNavegandoPassado = true
                }
                if (abs(mdy) > 0.1f && zoomVertical.isFinite() && zoomVertical != 0f) {
                    val precoH = precoAltura()
                    if (precoH > 0f) {
                        offsetYPreco = (offsetYPreco + (mdy / precoH) * (1f / zoomVertical)).coerceIn(-6f, 6f)
                        precoAuto = false
                    }
                }

                lastPinchFocusX = detector.focusX
                lastPinchFocusY = detector.focusY
                invalidate()
                return true
            }

            override fun onScaleEnd(detector: android.view.ScaleGestureDetector) {
                isPinching = false
                panRestante = 0f
                velocityTracker?.clear()
            }
        }
    ).apply { isQuickScaleEnabled = false }

    init {
        // Sem camada de hardware: em Dialog redimensionado (tela cheia) o buffer de camada
        // pode ser descartado durante o gesto e o gráfico piscar/sumir até soltar o dedo.
        setLayerType(android.view.View.LAYER_TYPE_NONE, null)
        // Fundo opaco próprio sincronizado com corFundo no onDraw (sem descarte de buffer no HWUI).
        setBackgroundColor(Color.parseColor("#0B1220"))
        isClickable = true
        isFocusable = false
        setWillNotDraw(false)
        instanciaVisivel = java.lang.ref.WeakReference(this)
        restaurarCallbackGrafico()
        // Gestos: 1 dedo pan/crosshair, 2 dedos pan+zoom X/Y, duplo toque reseta/crosshair.
        setOnTouchListener { _, event ->
            scaleDetector.onTouchEvent(event)
            if (scaleDetector.isInProgress || event.pointerCount >= 2 || isPinching) {
                parent?.requestDisallowInterceptTouchEvent(true)
                if (event.actionMasked == MotionEvent.ACTION_POINTER_UP && event.pointerCount - 1 <= 1) {
                    val remIdx = if (event.actionIndex == 0) 1 else 0
                    if (remIdx < event.pointerCount) {
                        lastPanX = event.getX(remIdx)
                        lastPanY = event.getY(remIdx)
                        downX = lastPanX
                        downY = lastPanY
                    }
                    isPinching = false
                    panRestante = 0f
                    velocityTracker?.clear()
                } else if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                    emGestoToque = false
                    isPinching = false
                    arrastou = false
                    panRestante = 0f
                    velocityTracker?.recycle()
                    velocityTracker = null
                    parent?.requestDisallowInterceptTouchEvent(false)
                }
                return@setOnTouchListener true
            }

            // 0º: Arraste de TP / SL ou clique em Fechar Posição direto no gráfico
            if (com.seuprojeto.copilot.ui.design.ChartInteractiveOrderLinesEngine.processarToqueOrdens(
                    event = event,
                    simbolo = symbol.ifBlank { "ATIVO" },
                    minPreco = lastMinVal,
                    maxPreco = lastMaxVal,
                    top = lastTopo,
                    bottom = lastTopo + lastPrecoH,
                    onAlterarTpSl = { id, tp, sl -> onAlterarTpSlListener?.invoke(id, tp, sl) },
                    onFecharPosicao = { id -> onFecharPosicaoListener?.invoke(id) },
                    onInvalidate = { invalidate() }
                )
            ) {
                removeCallbacks(longPressRunnable)
                parent?.requestDisallowInterceptTouchEvent(true)
                return@setOnTouchListener true
            }

            // 1º: Estudos/desenho têm prioridade total sobre as divisórias invisíveis.
            // Assim, arrastar P1/P2/P3 perto da base das velas nunca é roubado pela divisória.
            run {
                val rightChart = (width - axisW).toFloat()
                val bottomChart = lastTopo + lastPrecoH
                val consumido = com.seuprojeto.copilot.ui.design.ChartInteractiveDrawingToolsEngine.processarToqueEstudo(
                    event = event,
                    simbolo = symbol.ifBlank { "ATIVO" },
                    startIdx = lastInicio,
                    endIdx = if (lastFimJanela > lastInicio) lastFimJanela else lastFimDados,
                    minPreco = lastMinVal,
                    maxPreco = lastMaxVal,
                    highs = highs,
                    lows = lows,
                    opens = opens,
                    closes = closes,
                    left = padLeft,
                    top = lastTopo,
                    right = rightChart,
                    bottom = bottomChart
                ) { invalidate() }
                if (consumido) {
                    removeCallbacks(longPressRunnable)
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return@setOnTouchListener true
                }
            }

            // 2º: Divisórias internas (Velas ↔ VOL ↔ RSI ↔ MACD) somente fora do modo estudo.
            if (!com.seuprojeto.copilot.ui.design.ChartInteractiveDrawingToolsEngine.isModoEstudoTravado()) {
                val subTopo = lastTopo + lastPrecoH
                val subFundo = height.toFloat() - timeAxisH
                val subs = buildList {
                    if (runCatching { com.seuprojeto.copilot.ui.design.TradingViewProWorkspaceEngine.isIndicadorAtivo("VOL") }.getOrDefault(true)) add("VOL")
                    if (runCatching { com.seuprojeto.copilot.ui.design.TradingViewProWorkspaceEngine.isIndicadorAtivo("RSI_14") }.getOrDefault(false)) add("RSI")
                    if (runCatching { com.seuprojeto.copilot.ui.design.TradingViewProWorkspaceEngine.isIndicadorAtivo("MACD") }.getOrDefault(false)) add("MACD")
                }
                if (com.seuprojeto.copilot.ui.design.ResizablePaneAndSubIndicatorEngine.processarArrasteDivisorInterno(
                        context, event, subs, lastTopo, subTopo, subFundo
                    ) { invalidate() }
                ) {
                    removeCallbacks(longPressRunnable)
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return@setOnTouchListener true
                }
            }

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    emGestoToque = true
                    pararFling()
                    velocityTracker?.recycle()
                    velocityTracker = VelocityTracker.obtain().apply { addMovement(event) }
                    lastPanX = event.x; lastPanY = event.y; downX = event.x; downY = event.y
                    downTime = System.currentTimeMillis()
                    gestoDefinido = false; gestoVertical = false; arrastou = false; isPinching = false
                    arrastandoEixoPreco = width > 0 && event.x >= width - axisW - dp(6f)
                    arrastandoCrosshair = false; longPressAtivo = false
                    lastTouchXDown = event.x; lastTouchYDown = event.y
                    removeCallbacks(longPressRunnable)
                    if (!arrastandoEixoPreco && !com.seuprojeto.copilot.ui.design.ChartInteractiveDrawingToolsEngine.isModoEstudoTravado() && !com.seuprojeto.copilot.ui.design.ChartInteractiveDrawingToolsEngine.temSelecao()) postDelayed(longPressRunnable, 420L)
                    // Dentro do gráfico: captura gestos (pan/zoom/linhas). Para rolar a página, use a margem fora do gráfico.
                    parent?.requestDisallowInterceptTouchEvent(true)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    velocityTracker?.addMovement(event)
                    if (event.pointerCount >= 2) { isPinching = true; gestoDefinido = true; return@setOnTouchListener true }
                    if (isPinching) { lastPanX = event.x; lastPanY = event.y; return@setOnTouchListener true }
                    val dxTotal = event.x - downX; val dyTotal = event.y - downY
                    if (!arrastandoCrosshair && (abs(dxTotal) > touchSlop || abs(dyTotal) > touchSlop)) removeCallbacks(longPressRunnable)
                    if (arrastandoCrosshair) {
                        gestoDefinido = true; arrastou = true
                        crosshairX = event.x.coerceIn(padLeft, (width - axisW).toFloat())
                        crosshairY = event.y.coerceIn(lastTopo, (height - dp(22f)).toFloat())
                        lastPanX = event.x; lastPanY = event.y; invalidate(); return@setOnTouchListener true
                    }
                    if (!gestoDefinido) {
                        if (abs(dxTotal) > touchSlop || abs(dyTotal) > touchSlop) { gestoDefinido = true; arrastou = true; if (!longPressAtivo) mostrarCrosshair = false }
                        else return@setOnTouchListener true
                    }
                    val dxPasso = event.x - lastPanX; val dyPasso = event.y - lastPanY
                    if (arrastandoEixoPreco) {
                        // Arrasto na coluna de preço = UM único zoom vertical (exponencial).
                        // Puxar para baixo afasta a escala (zoom out); para cima aproxima.
                        // Antes o gesto mexia em dois fatores opostos e brigava consigo mesmo.
                        if (abs(dyPasso) > 0f) {
                            val fator = kotlin.math.exp((dyPasso / dp(200f)).toDouble()).toFloat()
                            zoomVertical = (zoomVertical / fator).coerceIn(0.2f, 25f)
                            precoAuto = false
                            invalidate()
                        }
                    } else {
                        if (abs(dxPasso) > 0f) { aplicarPanPixels(dxPasso); usuarioNavegandoPassado = true }
                        if (abs(dyPasso) > 0f) {
                            val precoH = precoAltura()
                            if (precoH > 0f) { offsetYPreco += (dyPasso / precoH) * (1f / zoomVertical); offsetYPreco = offsetYPreco.coerceIn(-8f, 8f); precoAuto = false }
                        }
                        if (abs(dxPasso) > 0f || abs(dyPasso) > 0f) invalidate()
                    }
                    lastPanX = event.x; lastPanY = event.y; true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    emGestoToque = false
                    removeCallbacks(longPressRunnable)
                    val wasCrosshairDrag = arrastandoCrosshair
                    val wasPinching = isPinching
                    isPinching = false
                    val actionUp = event.actionMasked == MotionEvent.ACTION_UP
                    if (actionUp) velocityTracker?.addMovement(event)
                    val vx = if (actionUp) velocityTracker?.let { it.computeCurrentVelocity(1000, 6000f); it.xVelocity } ?: 0f else 0f
                    velocityTracker?.recycle(); velocityTracker = null
                    val dt = System.currentTimeMillis() - downTime
                    val tapX = event.x; val tapY = event.y
                    val foiToque = actionUp && !arrastou && !wasPinching && dt < 320L && abs(tapX - downX) < touchSlop && abs(tapY - downY) < touchSlop
                    val agoraMs = System.currentTimeMillis()
                    val duploToque = foiToque && agoraMs - ultimoToqueMs < 320L && abs(tapX - ultimoToqueX) < touchSlop * 2f && abs(tapY - ultimoToqueY) < touchSlop * 2f
                    if (duploToque) {
                        if (mostrarCrosshair) { mostrarCrosshair = false; arrastandoCrosshair = false; invalidate() } else resetEscalaPreco()
                        ultimoToqueMs = 0L
                    } else if (foiToque) {
                        ultimoToqueMs = agoraMs; ultimoToqueX = tapX; ultimoToqueY = tapY
                        when {
                            aoVivoSempreRect.contains(tapX, tapY) -> {
                                if (seguirAoVivoSempre) {
                                    // Destrava a câmera sem mexer nos dados.
                                    seguirAoVivoSempre = false
                                    invalidate()
                                } else {
                                    seguirAoVivoSempre = true
                                    irAoVivo()
                                }
                            }
                            autoRect.contains(tapX, tapY) -> resetEscalaPreco()
                            offsetXCandles != -8f && aoVivoRect.contains(tapX, tapY) -> irAoVivo()
                            legendaArvoreRect.contains(tapX, tapY) -> {
                                legendaArvoreExpandida = !legendaArvoreExpandida
                                invalidate()
                            }
                            legendaEmaRect.contains(tapX, tapY) -> {
                                val novo = !(com.seuprojeto.copilot.ui.design.TradingViewProWorkspaceEngine.isIndicadorAtivo("EMA_9") || com.seuprojeto.copilot.ui.design.TradingViewProWorkspaceEngine.isIndicadorAtivo("EMA_21"))
                                com.seuprojeto.copilot.ui.design.TradingViewProWorkspaceEngine.LISTA_INDICADORES.find { it.id == "EMA_9" }?.ativo = novo
                                com.seuprojeto.copilot.ui.design.TradingViewProWorkspaceEngine.LISTA_INDICADORES.find { it.id == "EMA_21" }?.ativo = novo
                                com.seuprojeto.copilot.ui.design.ChartProAnalyticsOverlay.mostrarEma9e21 = novo
                                mostrarMedias = novo; invalidate()
                            }
                            else -> {
                                val slot = slotWidth(); val (inicio, fim) = janela()
                                val modo = try { com.seuprojeto.copilot.ui.design.ChartScriptAndDrawingEngine.modoDesenho } catch (_: Exception) { com.seuprojeto.copilot.ui.design.ModoDesenhoChart.NAVEGAR }
                                if (slot > 0f && fim > inicio) {
                                    val idx = inicio + ((tapX - padLeft) / slot).toInt().coerceIn(0, fim - inicio - 1)
                                    val modoDesenho = modo != com.seuprojeto.copilot.ui.design.ModoDesenhoChart.NAVEGAR
                                    val idxSafe = if (modoDesenho) idx.coerceIn(0, (fim - 1).coerceAtLeast(0)) else idx.coerceIn(0, (closes.size - 1).coerceAtLeast(0))
                                    if (modoDesenho) {
                                        val preco = lastMaxVal - ((tapY - lastTopo) / lastPrecoH.coerceAtLeast(1f)) * (lastMaxVal - lastMinVal)
                                        val msg = try {
                                            com.seuprojeto.copilot.ui.design.ChartScriptAndDrawingEngine.adicionarPontoToque(idxSafe, preco)
                                        } catch (_: Exception) { "" }
                                        if (msg.isNotBlank()) {
                                            android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                        invalidate()
                                    } else { crosshairX = tapX; crosshairY = tapY; mostrarCrosshair = true; invalidate() }
                                }
                            }
                        }
                    }
                    if (actionUp && !wasPinching && arrastou && !wasCrosshairDrag) iniciarFling(vx)
                    gestoDefinido = false; gestoVertical = false; arrastou = false
                    arrastandoEixoPreco = false; arrastandoCrosshair = false; longPressAtivo = false
                    panRestante = 0f
                    parent?.requestDisallowInterceptTouchEvent(false)
                    true
                }
                else -> false
            }
        }
    }

    private fun restaurarCallbackGrafico() {
        runCatching { com.seuprojeto.copilot.ui.design.ChartScriptAndDrawingEngine.onGraficoAtualizado = { postInvalidateOnAnimation() } }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        restaurarCallbackGrafico()
    }

    override fun onDetachedFromWindow() {
        pararFling()
        velocityTracker?.recycle()
        velocityTracker = null
        removeCallbacks(longPressRunnable)
        removeCallbacks(tickInvalidateRunnable)
        removeCallbacks(loopSimulacao)
        tickInvalidatePend = false
        emGestoToque = false
        runCatching { com.seuprojeto.copilot.ui.design.ChartScriptAndDrawingEngine.onGraficoAtualizado = null }
        super.onDetachedFromWindow()
    }

    /** Rótulo do timeframe dos candles atualmente exibidos (ex.: "1m", "1H", "1D"). */
    fun rotuloTimeframeAtual(): String = rotuloTf

    // Calor lateral (estilo Live BTC): faixas térmicas com valores reais DENTRO da coluna do eixo,
    // sem poluir o meio das velas. Cache de 1s (clusters do DOM são recalculados por chamada).
    private val lateralHeatYs = FloatArray(16)
    private var lateralHeatCount = 0

    private class BinPerfilReal(
        val precoLow: Double,
        val precoHigh: Double,
        val total: Double,
        val compra: Double,
        val venda: Double
    )
    private var perfilRealCache: List<BinPerfilReal> = emptyList()
    private var perfilRealDensMax: Double = 0.0
    private var perfilRealPocIdx: Int = -1
    private var perfilRealChave: String = ""
    private var perfilRealUltimaAtualizacaoMs: Long = 0L

    /** Marcas/peso de liquidações só aparecem com o item LIQUIDACOES ativo E a flag do Radar ligada. */
    private fun liquidacoesExibicaoAtiva(): Boolean {
        val wsOk = runCatching {
            com.seuprojeto.copilot.ui.design.TradingViewProWorkspaceEngine.LISTA_INDICADORES
                .firstOrNull { it.id == "LIQUIDACOES" }?.ativo
        }.getOrNull() ?: true
        val radarOk = runCatching {
            com.seuprojeto.copilot.automation.engine.RealtimeLiquidationRadarEngine.exibirMarcasNoGrafico
        }.getOrDefault(true)
        return wsOk && radarOk
    }

    /** Força reconstrução imediata do perfil térmico (chamar ao alternar Calor/Liquidações). */
    fun invalidarCacheCalorLateral() {
        perfilRealChave = ""
        perfilRealUltimaAtualizacaoMs = 0L
        invalidate()
    }

    // ---------------- Mascote dentro do gráfico (setup + simulação) ----------------
    @Volatile private var setupMascoteAtivo: SetupMascote? = null
    @Volatile private var simulacaoMascoteAtiva = false
    private var simulacaoInicioMs = 0L
    /** Início do ciclo atual; ao fim, o motor RE-AMOSTRA um cenário novo (IA viva). */
    private var simulacaoCicloMs = 0L

    /** Cenário probabilístico da última simulação (Monte Carlo sobre os retornos reais). */
    @Volatile private var cenarioSimulacao: CenarioSimulado? = null

    private val loopSimulacao = object : Runnable {
        override fun run() {
            if (!simulacaoMascoteAtiva) return
            val agora = android.os.SystemClock.uptimeMillis()
            // Motor real contínuo: a cada ciclo o Monte Carlo roda de novo sobre os
            // candles atuais, gerando caminhos e probabilidades inéditos.
            if (agora - simulacaoCicloMs >= 6200L) {
                regenerarCenarioSimulacao()
            }
            invalidate()
            postOnAnimation(this)
        }
    }

    /** Re-executa o motor Monte Carlo com os candles reais do momento. */
    private fun regenerarCenarioSimulacao() {
        val setup = setupMascoteAtivo ?: return
        val series = obterSnapshotParaIA() ?: return
        cenarioSimulacao = runCatching {
            ChartMascotSimulationEngine.simular(series, setup)
        }.getOrNull()
        simulacaoCicloMs = android.os.SystemClock.uptimeMillis()
        simulacaoInicioMs = simulacaoCicloMs
    }

    // ---- Operação ao vivo (encenação visual, nenhuma ordem real) ----
    @Volatile private var operacaoAoVivoAtiva = false
    private var operacaoInicioMs = 0L
    @Volatile private var faseOperacaoAtual: FaseOperacaoMascote? = null
    /** Ritmo e variante sorteados a cada execução: a cena nunca é idêntica à anterior. */
    private var operacaoDuracaoMs = 16000L
    private var operacaoVariante = 0
    private var operacaoFaseLimites: FloatArray = floatArrayOf(0.07f, 0.28f, 0.44f, 0.56f, 0.72f, 0.90f)

    /** Callback disparado a cada mudança de fase para o mascote gesticular/falar. */
    var onFaseOperacaoMascote: ((FaseOperacaoMascote) -> Unit)? = null

    /** Deslocamento (dp) do topo reservado ao painel do mascote, para o HUD não ficar escondido. */
    @Volatile private var hudInsetTopoDp = 0f

    fun definirInsetTopoMascote(dp: Float) {
        hudInsetTopoDp = dp.coerceIn(0f, 180f)
        invalidate()
    }

    private val loopOperacao = object : Runnable {
        override fun run() {
            if (!operacaoAoVivoAtiva) return
            val progresso = operacaoProgresso()
            val fase = faseOperacaoPara(progresso)
            if (fase != faseOperacaoAtual) {
                faseOperacaoAtual = fase
                runCatching { onFaseOperacaoMascote?.invoke(fase) }
            }
            invalidate()
            if (progresso >= 1f) {
                postDelayed({
                    if (operacaoAoVivoAtiva && operacaoProgresso() >= 1f) {
                        operacaoAoVivoAtiva = false
                        invalidate()
                    }
                }, 1400L)
                return
            }
            postOnAnimation(this)
        }
    }

    fun simboloAtual(): String = symbol

    /** Instantâneo imutável das séries para o motor de IA do mascote (null se faltam candles). */
    fun obterSnapshotParaIA(): SeriesIA? {
        val total = minOf(opens.size, highs.size, lows.size, closes.size)
        if (total < 30) return null
        // Usa a JANELA VISÍVEL do gráfico: o setup/stop/alvos precisam caber na tela
        // e refletir exatamente as velas que o usuário está vendo.
        var ini = 0
        var fim = total
        if (lastFimDados > 0) {
            val fimVisivel = lastFimDados.coerceIn(2, total)
            val iniVisivel = lastInicio.coerceIn(0, fimVisivel - 2)
            if (fimVisivel - iniVisivel >= 30) {
                ini = iniVisivel
                fim = fimVisivel
            }
        }
        val n = fim - ini
        if (n < 30) return null
        val vols = if (volumes.size >= fim) volumes.subList(ini, fim).toList() else List(n) { 0.0 }
        return SeriesIA(
            opens = opens.subList(ini, fim).toList(),
            highs = highs.subList(ini, fim).toList(),
            lows = lows.subList(ini, fim).toList(),
            closes = closes.subList(ini, fim).toList(),
            volumes = vols,
            simbolo = symbol.uppercase(Locale.US)
        )
    }

    /** Aplica o cenário do mascote: zonas de risco/retorno, entrada, stop e alvos. */
    fun aplicarSetupMascote(setup: SetupMascote) {
        setupMascoteAtivo = setup
        simulacaoMascoteAtiva = false
        cenarioSimulacao = null
        pararOperacaoAoVivo()
        removeCallbacks(loopSimulacao)
        invalidate()
    }

    /**
     * Gera um cenário NOVO a cada toque (semente aleatória) e anima os caminhos
     * Monte Carlo sobre o gráfico. Nunca repete a mesma simulação.
     */
    fun iniciarSimulacaoMascote(): CenarioSimulado? {
        val setup = setupMascoteAtivo ?: return null
        pararOperacaoAoVivo()
        val series = obterSnapshotParaIA()
        cenarioSimulacao = series?.let {
            runCatching { ChartMascotSimulationEngine.simular(it, setup) }.getOrNull()
        }
        simulacaoMascoteAtiva = true
        simulacaoInicioMs = android.os.SystemClock.uptimeMillis()
        simulacaoCicloMs = simulacaoInicioMs
        removeCallbacks(loopSimulacao)
        postOnAnimation(loopSimulacao)
        invalidate()
        return cenarioSimulacao
    }

    fun cenarioSimulado(): CenarioSimulado? = cenarioSimulacao

    /**
     * Encena uma operação ao vivo completa — abrir, segurar, mover stop até o
     * breakeven, bater alvo 1, realizar parcial, buscar alvo 2 e encerrar.
     * É execução VISUAL: nenhuma ordem é enviada por este método.
     */
    fun iniciarOperacaoAoVivo() {
        val setup = setupMascoteAtivo ?: return
        if (!setup.operavel) return
        simulacaoMascoteAtiva = false
        removeCallbacks(loopSimulacao)
        operacaoAoVivoAtiva = true
        operacaoInicioMs = android.os.SystemClock.uptimeMillis()
        faseOperacaoAtual = null
        // Sorteia ritmo, recuos e variante: cada operação é única.
        val rnd = kotlin.random.Random(System.nanoTime())
        operacaoDuracaoMs = 13500L + rnd.nextLong(6500L)
        operacaoVariante = rnd.nextInt(1000)
        val a = 0.05f + rnd.nextFloat() * 0.05f
        val b = a + 0.16f + rnd.nextFloat() * 0.10f
        val c = b + 0.10f + rnd.nextFloat() * 0.08f
        val d = c + 0.08f + rnd.nextFloat() * 0.06f
        val e = d + 0.12f + rnd.nextFloat() * 0.08f
        val f = e + 0.12f + rnd.nextFloat() * 0.06f
        operacaoFaseLimites = floatArrayOf(
            a.coerceAtMost(0.12f),
            b.coerceAtMost(0.42f),
            c.coerceAtMost(0.58f),
            d.coerceAtMost(0.70f),
            e.coerceAtMost(0.84f),
            f.coerceAtMost(0.95f)
        )
        removeCallbacks(loopOperacao)
        postOnAnimation(loopOperacao)
        invalidate()
    }

    fun pararOperacaoAoVivo() {
        operacaoAoVivoAtiva = false
        removeCallbacks(loopOperacao)
        faseOperacaoAtual = null
        invalidate()
    }

    fun operacaoAoVivoEmUso(): Boolean = operacaoAoVivoAtiva

    private fun operacaoProgresso(): Float {
        if (!operacaoAoVivoAtiva) return 0f
        val decorrido = (android.os.SystemClock.uptimeMillis() - operacaoInicioMs).toFloat()
        return (decorrido / operacaoDuracaoMs.toFloat()).coerceIn(0f, 1f)
    }

    /** Converte o progresso [0..1] na fase da encenação (limites sorteados por execução). */
    private fun faseOperacaoPara(t: Float): FaseOperacaoMascote {
        val lim = operacaoFaseLimites
        return when {
            t < lim[0] -> FaseOperacaoMascote.ABRINDO
            t < lim[1] -> FaseOperacaoMascote.SEGURANDO
            t < lim[2] -> FaseOperacaoMascote.MOVENDO_STOP
            t < lim[3] -> FaseOperacaoMascote.ALVO1
            t < lim[4] -> FaseOperacaoMascote.REALIZANDO
            t < lim[5] -> FaseOperacaoMascote.ALVO2
            else -> FaseOperacaoMascote.FECHADO
        }
    }

    fun limparSetupMascote() {
        setupMascoteAtivo = null
        simulacaoMascoteAtiva = false
        cenarioSimulacao = null
        pararOperacaoAoVivo()
        removeCallbacks(loopSimulacao)
        invalidate()
    }

    fun setupMascoteEmUso(): SetupMascote? = setupMascoteAtivo

    // Paints reutilizados (zero-GC no loop de simulação)
    private val setupFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val setupStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val setupTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.MONOSPACE
        textAlign = Paint.Align.RIGHT
    }
    private val setupTagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val setupPathTmp = Path()
    private val setupDashEffect = DashPathEffect(floatArrayOf(10f, 7f), 0f)

    /**
     * Desenha o cenário do mascote sobre o gráfico real: zonas de risco/retorno,
     * entrada, stop, alvos e a projeção animada da simulação.
     */
    private fun desenharSetupMascote(
        canvas: Canvas,
        setup: SetupMascote,
        precoParaY: (Double) -> Double,
        xDoIndice: (Int) -> Float,
        ultimoIdx: Int,
        direita: Float,
        topo: Float,
        base: Float
    ) {
        if (ultimoIdx < 0) return
        val larguraZona = (direita - padLeft).coerceAtLeast(dp(140f))
        val xFim = (direita - dp(3f)).coerceAtLeast(padLeft + dp(70f))
        val limiteEsq = padLeft + dp(10f)
        val xIni = (xFim - larguraZona * 0.46f)
            .coerceAtLeast(limiteEsq)
            .coerceAtMost((xFim - dp(40f)).coerceAtLeast(limiteEsq))
        val margem = dp(3f)
        fun y(v: Double): Float = precoParaY(v).toFloat().coerceIn(topo + margem, base - margem)

        val compra = setup.direcao == "COMPRA"
        val venda = setup.direcao == "VENDA"
        val yEntrada = y(setup.entrada)
        val yStop = y(setup.stop)
        val yAlvo1 = y(setup.alvo1)
        val yAlvo2 = y(setup.alvo2)

        // Zonas: vermelho translúcido = risco, verde translúcido = retorno.
        // Durante a simulação as zonas ficam mais fracas para os caminhos da IA dominarem a leitura.
        val aZona = if (simulacaoMascoteAtiva || operacaoAoVivoAtiva) 0.4f else 1f
        setupFillPaint.color = Color.argb((46 * aZona).toInt(), 239, 68, 68)
        canvas.drawRect(xIni, min(yEntrada, yStop), xFim, max(yEntrada, yStop), setupFillPaint)
        setupFillPaint.color = Color.argb((40 * aZona).toInt(), 16, 185, 129)
        canvas.drawRect(xIni, min(yEntrada, yAlvo1), xFim, max(yEntrada, yAlvo1), setupFillPaint)
        setupFillPaint.color = Color.argb((22 * aZona).toInt(), 34, 197, 94)
        canvas.drawRect(xIni, min(yAlvo1, yAlvo2), xFim, max(yAlvo1, yAlvo2), setupFillPaint)

        val densidade = resources.displayMetrics.density

        // Linhas de entrada / stop / alvos.
        setupStrokePaint.pathEffect = null
        setupStrokePaint.strokeWidth = 1.7f * densidade
        setupStrokePaint.color = Color.parseColor("#E2E8F0")
        canvas.drawLine(xIni, yEntrada, xFim, yEntrada, setupStrokePaint)

        setupStrokePaint.pathEffect = setupDashEffect
        setupStrokePaint.strokeWidth = 1.25f * densidade
        if (!operacaoAoVivoAtiva) {
            setupStrokePaint.color = Color.parseColor("#F87171")
            canvas.drawLine(xIni, yStop, xFim, yStop, setupStrokePaint)
        }
        setupStrokePaint.color = Color.parseColor("#34D399")
        canvas.drawLine(xIni, yAlvo1, xFim, yAlvo1, setupStrokePaint)
        setupStrokePaint.color = Color.parseColor("#22C55E")
        canvas.drawLine(xIni, yAlvo2, xFim, yAlvo2, setupStrokePaint)
        setupStrokePaint.pathEffect = null

        // Etiquetas de preço à direita (fundo escuro + cor do nível).
        setupTextPaint.textSize = 8.2f * densidade
        fun etiqueta(texto: String, y: Float, cor: Int) {
            val largura = setupTextPaint.measureText(texto) + dp(8f)
            val altura = 11f * densidade
            setupTagPaint.color = Color.argb(215, 9, 17, 29)
            val r = RectF(xFim - largura, y - altura / 2f, xFim, y + altura / 2f)
            canvas.drawRoundRect(r, dp(2.5f), dp(2.5f), setupTagPaint)
            setupTextPaint.color = cor
            canvas.drawText(texto, xFim - dp(4f), y + setupTextPaint.textSize * 0.34f, setupTextPaint)
        }
        etiqueta("ENTRADA ${fmtPrice(setup.entrada)}", yEntrada, Color.parseColor("#F8FAFC"))
        if (!operacaoAoVivoAtiva) etiqueta("STOP ${fmtPrice(setup.stop)}", yStop, Color.parseColor("#FCA5A5"))
        etiqueta("TP1 ${fmtPrice(setup.alvo1)}", yAlvo1, Color.parseColor("#6EE7B7"))
        etiqueta("TP2 ${fmtPrice(setup.alvo2)}", yAlvo2, Color.parseColor("#86EFAC"))

        // Simulação probabilística (Monte Carlo) — caminhos novos a cada execução.
        if (simulacaoMascoteAtiva) {
            val cenario = cenarioSimulacao
            if (cenario != null) {
                desenharSimulacaoProbabilistica(canvas, setup, cenario, { v -> y(v) }, xIni, xFim, topo, base)
            } else {
                desenharProjecaoFallback(canvas, setup, { v -> y(v) }, xIni, xFim, topo, compra, venda)
            }
        }

        // Operação ao vivo encenada (abrir, segurar, mover stop, realizar, encerrar).
        if (operacaoAoVivoAtiva) {
            desenharOperacaoAoVivo(canvas, setup, cenarioSimulacao, { v -> y(v) }, xIni, xFim, topo, base)
        }
    }

    /** Projeção simples de reserva quando o motor probabilístico não conseguiu amostrar. */
    private fun desenharProjecaoFallback(
        canvas: Canvas,
        setup: SetupMascote,
        precoY: (Double) -> Float,
        xIni: Float,
        xFim: Float,
        topo: Float,
        compra: Boolean,
        venda: Boolean
    ) {
        val densidade = resources.displayMetrics.density
        val decorrido = (android.os.SystemClock.uptimeMillis() - simulacaoInicioMs).toFloat()
        val t = ((decorrido % 5600f) / 4200f).coerceIn(0f, 1f)
        val corProj = when {
            compra -> Color.parseColor("#22D3EE")
            venda -> Color.parseColor("#F472B6")
            else -> Color.parseColor("#FBBF24")
        }
        val pontos = 26
        setupPathTmp.reset()
        var xAnt = xIni
        var yAnt = precoY(setup.entrada).toFloat()
        for (i in 0..pontos) {
            val f = t * i / pontos
            val preco = when {
                f <= 0.55f -> setup.entrada + (setup.alvo1 - setup.entrada) * (f / 0.55f)
                else -> setup.alvo1 + (setup.alvo2 - setup.alvo1) * ((f - 0.55f) / 0.45f)
            }
            val onda = Math.sin((f * 22f).toDouble()) * setup.risco * 0.06
            val x = xIni + (xFim - xIni) * f
            val yy = precoY(preco + onda).toFloat()
            if (i == 0) setupPathTmp.moveTo(x, yy) else setupPathTmp.lineTo(x, yy)
            xAnt = x; yAnt = yy
        }
        setupStrokePaint.pathEffect = null
        setupStrokePaint.strokeWidth = 7f * densidade
        setupStrokePaint.color = Color.argb(38, Color.red(corProj), Color.green(corProj), Color.blue(corProj))
        canvas.drawPath(setupPathTmp, setupStrokePaint)
        setupStrokePaint.strokeWidth = 1.7f * densidade
        setupStrokePaint.color = corProj
        canvas.drawPath(setupPathTmp, setupStrokePaint)
        setupFillPaint.color = Color.argb(90, Color.red(corProj), Color.green(corProj), Color.blue(corProj))
        canvas.drawCircle(xAnt, yAnt, dp(6f), setupFillPaint)
        setupFillPaint.color = Color.WHITE
        canvas.drawCircle(xAnt, yAnt, dp(2.4f), setupFillPaint)
    }

    /**
     * Desenha dezenas de caminhos Monte Carlo gerados a partir dos retornos REAIS
     * do ativo, com o caminho médio em destaque e as probabilidades do motor.
     */
    private fun desenharSimulacaoProbabilistica(
        canvas: Canvas,
        setup: SetupMascote,
        cenario: CenarioSimulado,
        precoY: (Double) -> Float,
        xIni: Float,
        xFim: Float,
        topo: Float,
        base: Float
    ) {
        val densidade = resources.displayMetrics.density
        val passos = cenario.passos.coerceAtLeast(2)
        val largura = (xFim - xIni).coerceAtLeast(1f)
        fun clampY(v: Float): Float = v.coerceIn(topo + dp(5f), base - dp(5f))
        fun xDe(s: Int): Float = xIni + largura * (s.toFloat() / (passos - 1))
        fun yDe(p: Double): Float = clampY(precoY(p).toFloat())

        val decorrido = (android.os.SystemClock.uptimeMillis() - simulacaoInicioMs).toFloat()
        val ciclo = decorrido % 7200f
        val tRevelar = (ciclo / 5200f).coerceIn(0.16f, 1f)

        val compra = setup.direcao != "VENDA"
        val corBase = Color.parseColor(if (compra) "#22D3EE" else "#F472B6")
        val amostrasVisiveis = (cenario.caminhos.size * tRevelar).toInt().coerceAtLeast(2)

        setupStrokePaint.pathEffect = null
        setupStrokePaint.strokeCap = Paint.Cap.ROUND
        val pontosDesenho = 18

        // Caminhos individuais: translúcidos, verde quando terminam no lucro, rosa no prejuízo.
        for (i in 0 until amostrasVisiveis) {
            val caminho = cenario.caminhos.getOrNull(i) ?: continue
            if (caminho.size < 2) continue
            val final = caminho[caminho.lastIndex]
            val ganho = if (setup.direcao == "VENDA") final < setup.entrada else final > setup.entrada
            val cor = when {
                !setup.operavel -> corBase
                ganho -> Color.parseColor("#34D399")
                else -> Color.parseColor("#FB7185")
            }
            setupStrokePaint.color = Color.argb(40, Color.red(cor), Color.green(cor), Color.blue(cor))
            setupStrokePaint.strokeWidth = 1.05f * densidade
            setupPathTmp.reset()
            var primeiro = true
            val ultimo = (((caminho.size - 1) * tRevelar).toInt()).coerceIn(1, caminho.lastIndex)
            for (k in 0..pontosDesenho) {
                val s = (ultimo * k / pontosDesenho).coerceIn(0, caminho.lastIndex)
                val xx = xDe((passos - 1) * s / caminho.lastIndex.coerceAtLeast(1))
                val yy = yDe(caminho[s])
                if (primeiro) { setupPathTmp.moveTo(xx, yy); primeiro = false } else setupPathTmp.lineTo(xx, yy)
            }
            canvas.drawPath(setupPathTmp, setupStrokePaint)
        }

        // Caminho médio com brilho.
        val medio = cenario.caminhoMedio
        if (medio.size >= 2) {
            setupPathTmp.reset()
            var primeiro = true
            for (k in 0..pontosDesenho) {
                val s = ((medio.size - 1) * k / pontosDesenho).coerceIn(0, medio.lastIndex)
                val xx = xDe((passos - 1) * s / medio.lastIndex.coerceAtLeast(1))
                val yy = yDe(medio[s])
                if (primeiro) { setupPathTmp.moveTo(xx, yy); primeiro = false } else setupPathTmp.lineTo(xx, yy)
            }
            setupStrokePaint.strokeWidth = 7f * densidade
            setupStrokePaint.color = Color.argb(52, Color.red(corBase), Color.green(corBase), Color.blue(corBase))
            canvas.drawPath(setupPathTmp, setupStrokePaint)
            setupStrokePaint.strokeWidth = 2.4f * densidade
            setupStrokePaint.color = corBase
            canvas.drawPath(setupPathTmp, setupStrokePaint)

            // Cabeça luminosa acompanhando a revelação.
            val idxCabeca = (((medio.size - 1) * tRevelar).toInt()).coerceIn(0, medio.lastIndex)
            val xc = xDe((passos - 1) * idxCabeca / medio.lastIndex.coerceAtLeast(1))
            val yc = yDe(medio[idxCabeca])
            setupFillPaint.color = Color.argb(70, Color.red(corBase), Color.green(corBase), Color.blue(corBase))
            canvas.drawCircle(xc, yc, dp(7.5f), setupFillPaint)
            setupFillPaint.color = Color.WHITE
            canvas.drawCircle(xc, yc, dp(2.8f), setupFillPaint)
        }

        // Selo com as probabilidades reais do motor.
        setupTextPaint.textAlign = Paint.Align.LEFT
        setupTextPaint.textSize = 8.0f * densidade
        val selo = "IA MONTE CARLO ${cenario.amostras}x · TP1 ${cenario.probAlvo1}% · TP2 ${cenario.probAlvo2}% · STOP ${cenario.probStop}%"
        val larguraSelo = (setupTextPaint.measureText(selo) + dp(12f)).coerceAtMost(largura + dp(4f))
        val ySelo = topo + dp(12f) + dp(hudInsetTopoDp)
        setupTagPaint.color = Color.argb(220, 7, 13, 24)
        canvas.drawRoundRect(
            RectF(xIni, ySelo - dp(8f), xIni + larguraSelo, ySelo + dp(8f)),
            dp(4f), dp(4f), setupTagPaint
        )
        setupTextPaint.color = corBase
        canvas.drawText(selo, xIni + dp(6f), ySelo + setupTextPaint.textSize * 0.34f, setupTextPaint)

        // Provável desfecho com destaque.
        setupTextPaint.textSize = 7.6f * densidade
        val provavel = "Provável: ${cenario.caminhoProvavel} · σ ${String.format(Locale.US, "%.4f", cenario.volatilidadeBarra)}"
        setupTextPaint.color = Color.parseColor("#FFD54F")
        canvas.drawText(provavel, xIni + dp(6f), ySelo + dp(17f), setupTextPaint)
        setupTextPaint.textAlign = Paint.Align.RIGHT
    }

    /**
     * Encenação ao vivo: posição abrindo, stop subindo até o breakeven, alvo 1,
     * realização parcial, alvo 2 e encerramento — com brilho, pulsos, partículas
     * e barra de progresso. Tudo visual; nenhuma ordem real é enviada.
     */
    private fun desenharOperacaoAoVivo(
        canvas: Canvas,
        setup: SetupMascote,
        cenario: CenarioSimulado?,
        precoY: (Double) -> Float,
        xIni: Float,
        xFim: Float,
        topo: Float,
        base: Float
    ) {
        if (!setup.operavel) return
        val densidade = resources.displayMetrics.density
        val t = operacaoProgresso()
        val fase = faseOperacaoPara(t)
        val compra = setup.direcao == "COMPRA"
        val dir = if (compra) 1.0 else -1.0
        val risco = setup.risco.coerceAtLeast(1e-9)
        val rr2 = setup.rr2.coerceIn(0.4, 20.0)
        val largura = (xFim - xIni).coerceAtLeast(1f)
        fun clampY(v: Float): Float = v.coerceIn(topo + dp(5f), base - dp(5f))
        fun yDe(p: Double): Float = clampY(precoY(p).toFloat())

        // Micro-variações sorteadas por execução (recuos, tremor, pulso).
        val rnd = kotlin.random.Random(operacaoVariante.toLong())
        val recuo1 = 0.04 + rnd.nextDouble() * 0.10
        val recuo2 = 0.04 + rnd.nextDouble() * 0.09
        val tremor = 0.02 + rnd.nextDouble() * 0.05
        val faseLbl = when (fase) {
            FaseOperacaoMascote.ABRINDO -> "ABRINDO POSIÇÃO"
            FaseOperacaoMascote.SEGURANDO -> "SEGURANDO POSIÇÃO"
            FaseOperacaoMascote.MOVENDO_STOP -> "STOP → BREAKEVEN"
            FaseOperacaoMascote.ALVO1 -> "RUMO AO ALVO 1"
            FaseOperacaoMascote.REALIZANDO -> "REALIZANDO PARCIAL"
            FaseOperacaoMascote.ALVO2 -> "RUMO AO ALVO 2"
            FaseOperacaoMascote.FECHADO -> "OPERAÇÃO ENCERRADA"
        }

        val lim = operacaoFaseLimites
        fun pf(inicio: Float, fim: Float): Float =
            ((t - inicio) / (fim - inicio).coerceAtLeast(0.0001f)).coerceIn(0f, 1f)

        // Preço encenado em múltiplos de R (com recuos e tremor para parecer vivo).
        val fracao: Double = when (fase) {
            FaseOperacaoMascote.ABRINDO -> 0.04 * pf(0f, lim[0])
            FaseOperacaoMascote.SEGURANDO -> {
                val p = pf(lim[0], lim[1])
                -recuo1 * Math.sin(p * Math.PI) + 0.02 + 0.34 * p
            }
            FaseOperacaoMascote.MOVENDO_STOP -> 0.34 + 0.16 * pf(lim[1], lim[2])
            FaseOperacaoMascote.ALVO1 -> 0.50 + (setup.rr1.coerceAtLeast(0.5) - 0.50) * pf(lim[2], lim[3])
            FaseOperacaoMascote.REALIZANDO -> {
                val p = pf(lim[3], lim[4])
                setup.rr1.coerceAtLeast(0.5) + 0.06 - recuo2 * Math.sin(p * Math.PI) * 0.6
            }
            FaseOperacaoMascote.ALVO2 -> {
                val p = pf(lim[4], lim[5])
                (setup.rr1 + 0.06) + (rr2 - (setup.rr1 + 0.06)) * p
            }
            FaseOperacaoMascote.FECHADO -> rr2
        }
        val onda = Math.sin(t * 42.0 + operacaoVariante) * tremor
        val precoAtual = setup.entrada + dir * (fracao + onda) * risco
        val xAtual = xIni + largura * t.coerceIn(0.02f, 0.98f)
        val yAtual = yDe(precoAtual)

        // Stop vivo: sai do stop original e caminha até o breakeven quando o mascote move.
        val fracStop: Double = when {
            fase == FaseOperacaoMascote.ABRINDO || fase == FaseOperacaoMascote.SEGURANDO -> -1.0
            fase == FaseOperacaoMascote.MOVENDO_STOP -> -1.0 + pf(lim[1], lim[2])
            else -> 0.0
        }
        val precoStop = setup.entrada + dir * fracStop * risco
        val yStop = yDe(precoStop)

        val verde = Color.parseColor("#22C55E")
        val vermelho = Color.parseColor("#EF4444")
        val ouro = Color.parseColor("#F59E0B")
        val azul = Color.parseColor("#22D3EE")
        val corFase = when (fase) {
            FaseOperacaoMascote.ALVO1, FaseOperacaoMascote.ALVO2, FaseOperacaoMascote.FECHADO -> verde
            FaseOperacaoMascote.MOVENDO_STOP -> ouro
            FaseOperacaoMascote.REALIZANDO -> azul
            else -> if (compra) azul else Color.parseColor("#F472B6")
        }

        // Área de lucro/prejuízo entre a entrada e o preço atual.
        val lucro = (precoAtual - setup.entrada) * dir
        setupFillPaint.color = if (lucro >= 0)
            Color.argb(34, Color.red(verde), Color.green(verde), Color.blue(verde))
        else Color.argb(30, Color.red(vermelho), Color.green(vermelho), Color.blue(vermelho))
        canvas.drawRect(xIni, min(yDe(setup.entrada), yAtual), xAtual, max(yDe(setup.entrada), yAtual), setupFillPaint)

        // Stop com brilho (mais forte enquanto está sendo movido).
        setupStrokePaint.pathEffect = setupDashEffect
        setupStrokePaint.strokeWidth = (if (fase == FaseOperacaoMascote.MOVENDO_STOP) 3.4f else 1.6f) * densidade
        setupStrokePaint.color = if (fase == FaseOperacaoMascote.MOVENDO_STOP) ouro else Color.parseColor("#F87171")
        canvas.drawLine(xIni, yStop, xFim, yStop, setupStrokePaint)
        setupStrokePaint.pathEffect = null

        // Etiqueta viva do stop (SL fixo -> SL/BE após mover para o breakeven).
        setupTextPaint.textAlign = Paint.Align.RIGHT
        setupTextPaint.textSize = 7.8f * densidade
        val tagStop = if (fracStop >= 0.0) "SL/BE ${fmtPrice(precoStop)}" else "SL ${fmtPrice(precoStop)}"
        val larguraTagStop = setupTextPaint.measureText(tagStop) + dp(8f)
        setupTagPaint.color = Color.argb(225, 9, 17, 29)
        canvas.drawRoundRect(
            RectF(xFim - larguraTagStop, yStop - dp(5.5f), xFim, yStop + dp(5.5f)),
            dp(2.5f), dp(2.5f), setupTagPaint
        )
        setupTextPaint.color = if (fracStop >= 0.0) ouro else Color.parseColor("#FCA5A5")
        canvas.drawText(tagStop, xFim - dp(4f), yStop + setupTextPaint.textSize * 0.34f, setupTextPaint)

        // Linhas dos alvos piscam ao serem atingidas.
        val pisca = (Math.sin(t * 70.0) * 0.5 + 0.5).toFloat()
        setupStrokePaint.strokeWidth = 1.5f * densidade
        setupStrokePaint.color = if (t >= lim[2]) Color.argb(190 + (65 * pisca).toInt(), 52, 211, 153)
        else Color.argb(120, 52, 211, 153)
        canvas.drawLine(xIni, yDe(setup.alvo1), xFim, yDe(setup.alvo1), setupStrokePaint)
        setupStrokePaint.color = if (t >= lim[4]) Color.argb(190 + (65 * pisca).toInt(), 34, 197, 94)
        else Color.argb(120, 34, 197, 94)
        canvas.drawLine(xIni, yDe(setup.alvo2), xFim, yDe(setup.alvo2), setupStrokePaint)

        // Rastro do preço até o marcador.
        setupStrokePaint.strokeWidth = 2.2f * densidade
        setupStrokePaint.color = Color.argb(120, Color.red(corFase), Color.green(corFase), Color.blue(corFase))
        canvas.drawLine(xIni, yDe(setup.entrada), xAtual, yAtual, setupStrokePaint)

        // Anéis pulsantes no marcador da posição.
        for (k in 0 until 3) {
            val faseAnel = ((t * 3.0 + k / 3.0) % 1.0).toFloat()
            val raio = dp(4f + 18f * faseAnel)
            setupStrokePaint.strokeWidth = 1.6f * densidade
            setupStrokePaint.color = Color.argb(((1f - faseAnel) * 150).toInt(), Color.red(corFase), Color.green(corFase), Color.blue(corFase))
            canvas.drawCircle(xAtual, yAtual, raio, setupStrokePaint)
        }
        setupFillPaint.color = Color.argb(60, Color.red(corFase), Color.green(corFase), Color.blue(corFase))
        canvas.drawCircle(xAtual, yAtual, dp(8f), setupFillPaint)
        setupFillPaint.color = corFase
        canvas.drawCircle(xAtual, yAtual, dp(4.2f), setupFillPaint)
        setupFillPaint.color = Color.WHITE
        canvas.drawCircle(xAtual, yAtual, dp(1.6f), setupFillPaint)

        // Partículas de impacto quando alvo 1 / alvo 2 são batidos e no encerramento.
        fun explosao(cx: Float, cy: Float, intensidade: Float, cor: Int) {
            if (intensidade <= 0f || intensidade >= 1f) return
            setupFillPaint.color = Color.argb(((1f - intensidade) * 210).toInt(), Color.red(cor), Color.green(cor), Color.blue(cor))
            val raioBase = dp(6f) + dp(28f) * intensidade
            for (p in 0 until 14) {
                val ang = (p * (360.0 / 14.0) + operacaoVariante) * Math.PI / 180.0
                val raio = raioBase * (0.65f + 0.35f * ((p * 37) % 7) / 7f)
                canvas.drawCircle(cx + (Math.cos(ang) * raio).toFloat(), cy + (Math.sin(ang) * raio).toFloat(), dp(1.8f), setupFillPaint)
            }
        }
        explosao(xIni + largura * lim[3], yDe(setup.alvo1), (t - lim[2]) / 0.16f, verde)
        explosao(xIni + largura * lim[5], yDe(setup.alvo2), (t - lim[4] - 0.10f) / 0.18f, verde)
        explosao(xFim - dp(4f), yDe(setup.alvo2), (t - lim[5]) / 0.22f, ouro)

        // Etiqueta flutuante com o R atual.
        val rAtual = lucro / risco
        setupTextPaint.textAlign = Paint.Align.LEFT
        setupTextPaint.textSize = 8.6f * densidade
        val txtR = (if (rAtual >= 0) "+" else "") + String.format(Locale.US, "%.2fR", rAtual)
        val larguraR = setupTextPaint.measureText(txtR) + dp(10f)
        val xEtiqueta = (xAtual - larguraR / 2f).coerceIn(xIni, xFim - larguraR)
        val yEtiqueta = (yAtual - dp(20f)).coerceIn(topo + dp(8f), base - dp(20f))
        setupTagPaint.color = Color.argb(225, 8, 13, 24)
        canvas.drawRoundRect(RectF(xEtiqueta, yEtiqueta - dp(7f), xEtiqueta + larguraR, yEtiqueta + dp(7f)), dp(4f), dp(4f), setupTagPaint)
        setupTextPaint.color = if (rAtual >= 0) verde else vermelho
        canvas.drawText(txtR, xEtiqueta + dp(5f), yEtiqueta + setupTextPaint.textSize * 0.34f, setupTextPaint)

        // HUD da fase + barra de progresso.
        setupTextPaint.textSize = 8.4f * densidade
        val hud = "● $faseLbl"
        val larguraHud = setupTextPaint.measureText(hud) + dp(12f)
        val xHud = xIni
        val yHud = (topo + dp(24f) + dp(hudInsetTopoDp)).coerceAtMost(base - dp(14f))
        setupTagPaint.color = Color.argb(228, 7, 13, 24)
        canvas.drawRoundRect(RectF(xHud, yHud - dp(8f), xHud + larguraHud, yHud + dp(8f)), dp(4f), dp(4f), setupTagPaint)
        setupTextPaint.color = corFase
        canvas.drawText(hud, xHud + dp(6f), yHud + setupTextPaint.textSize * 0.34f, setupTextPaint)

        val yBarra = yHud + dp(13f)
        val larguraBarra = (largura - dp(20f)).coerceAtLeast(dp(40f))
        setupFillPaint.color = Color.argb(120, 30, 41, 59)
        canvas.drawRoundRect(RectF(xIni, yBarra, xIni + larguraBarra, yBarra + dp(3f)), dp(2f), dp(2f), setupFillPaint)
        setupFillPaint.color = corFase
        canvas.drawRoundRect(RectF(xIni, yBarra, xIni + larguraBarra * t, yBarra + dp(3f)), dp(2f), dp(2f), setupFillPaint)

        // Marcações de alvo/stop batidos na barra.
        setupTextPaint.textAlign = Paint.Align.RIGHT
        setupTextPaint.textSize = 7.6f * densidade
        if (fase == FaseOperacaoMascote.FECHADO) {
            val fecho = "✓ ENCERRADA ${String.format(Locale.US, "%.2fR", rr2)}"
            val lf = setupTextPaint.measureText(fecho) + dp(12f)
            val yf = (yHud + dp(30f)).coerceAtMost(base - dp(10f))
            setupTagPaint.color = Color.argb(232, 6, 30, 20)
            canvas.drawRoundRect(RectF(xFim - lf, yf - dp(8f), xFim, yf + dp(8f)), dp(4f), dp(4f), setupTagPaint)
            setupTextPaint.color = Color.parseColor("#6EE7B7")
            canvas.drawText(fecho, xFim - dp(6f), yf + setupTextPaint.textSize * 0.34f, setupTextPaint)
        } else if (cenario != null) {
            val prob = "TP1 ${cenario.probAlvo1}% · TP2 ${cenario.probAlvo2}% · STOP ${cenario.probStop}%"
            setupTextPaint.color = Color.parseColor("#94A3B8")
            canvas.drawText(prob, xFim, base - dp(8f), setupTextPaint)
        }
        setupTextPaint.textAlign = Paint.Align.RIGHT
    }

    /** Reconstrói (somente quando os dados mudam) o perfil ancorado em níveis reais de preço. */
    private fun reconstruirPerfilRealSeNecessario() {
        val liqAtiva = liquidacoesExibicaoAtiva()
        if (closes.isEmpty() || highs.isEmpty() || lows.isEmpty()) {
            perfilRealCache = emptyList()
            perfilRealDensMax = 0.0
            perfilRealPocIdx = -1
            return
        }

        val volSum = if (volumes.isEmpty()) 0.0 else volumes.sumOf { if (it.isFinite()) it else 0.0 }
        val iniVisivel = lastInicio.coerceIn(0, (closes.size - 2).coerceAtLeast(0))
        val fimVisivel = if (lastFimDados in (iniVisivel + 2)..closes.size) lastFimDados else closes.size
        val hiMax = highs.subList(iniVisivel, fimVisivel).maxOrNull() ?: 0.0
        val loMin = lows.subList(iniVisivel, fimVisivel).minOrNull() ?: 0.0
        val isLightTheme = runCatching {
            com.seuprojeto.copilot.ui.design.AppGlobalThemeEngine.obterTemaAtual(context).isLight
        }.getOrDefault(false)
        val chaveDados = "${symbol}_${closes.size}_${closes.lastOrNull()}_${hiMax}_${loMin}_${volSum}_${closes.lastIndex}_liq:$liqAtiva" +
            "_visibleCount:$visibleCount _jan:$iniVisivel-$fimVisivel _light:$isLightTheme"

        val agora = System.currentTimeMillis()
        if (chaveDados == perfilRealChave && perfilRealCache.isNotEmpty()) return
        // Atualiza liquidações/clusters/DOM reais ao menos a cada 700ms mesmo sem novo candle.
        if (chaveDados == perfilRealChave && (agora - perfilRealUltimaAtualizacaoMs) < 700L && perfilRealCache.isNotEmpty()) return
        perfilRealChave = chaveDados
        perfilRealUltimaAtualizacaoMs = agora

        val globalMin = loMin
        val globalMax = hiMax
        val globalRange = globalMax - globalMin
        if (globalRange <= 0.0 || !globalRange.isFinite()) return

        val numBins = 96
        val binStep = globalRange / numBins
        val somaTotal = DoubleArray(numBins)
        val somaCompra = DoubleArray(numBins)
        val somaVenda = DoubleArray(numBins)

        // 1. Volume-at-price real APENAS sobre a janela visível: somar todas as velas
        // carregadas projetava o volume de fora da tela nas bordas (bins 0/95 inchados)
        // e deslocava o POC para uma faixa arbitrária.
        for (i in iniVisivel until fimVisivel) {
            val lo = lows.getOrNull(i) ?: closes[i]
            val hi = highs.getOrNull(i) ?: closes[i]
            val precoRef = closes[i].coerceAtLeast(1.0)
            val volVela = volumes.getOrNull(i) ?: 0.0
            val peso = when {
                volVela > 0.0 && volVela.isFinite() -> volVela * precoRef
                hi > lo -> (hi - lo) * precoRef
                else -> precoRef
            }
            if (peso <= 0.0 || !peso.isFinite()) continue
            val bLo = (((lo - globalMin) / binStep).toInt()).coerceIn(0, numBins - 1)
            val bHi = (((hi - globalMin) / binStep).toInt()).coerceIn(0, numBins - 1)
            val qtd = (bHi - bLo + 1).coerceAtLeast(1)
            val compra = closes[i] >= (opens.getOrNull(i) ?: closes[i])
            val fatia = peso / qtd
            for (b in bLo..bHi) {
                somaTotal[b] += fatia
                if (compra) somaCompra[b] += fatia else somaVenda[b] += fatia
            }
        }

        // 2. Liquidações reais + clusters + DOM ancorados no preço exato.
        fun adicionarNivelFixo(preco: Double, valorUsd: Double, peso: Double, compra: Boolean) {
            if (preco !in globalMin..globalMax || valorUsd <= 0.0 || !valorUsd.isFinite()) return
            val b = (((preco - globalMin) / binStep).toInt()).coerceIn(0, numBins - 1)
            val v = valorUsd * peso
            somaTotal[b] += v
            if (compra) somaCompra[b] += v else somaVenda[b] += v
        }
        val baseAtivo = symbol.replace("-", "").replace("/", "").uppercase(Locale.US)
            .removeSuffix("USDT").removeSuffix("USD")
        if (liqAtiva) {
            runCatching {
                val liqs = com.seuprojeto.copilot.automation.engine.RealtimeLiquidationRadarEngine.obterUltimasLiquidacoes()
                val filtradas = liqs.filter { baseAtivo.isEmpty() || it.simbolo.startsWith(baseAtivo, ignoreCase = true) }
                for (item in (if (filtradas.isNotEmpty()) filtradas else liqs)) {
                    adicionarNivelFixo(item.preco, item.valorUsd, 8.0, compra = !item.isLongLiq)
                }
            }
        }
        runCatching {
            for (c in com.seuprojeto.copilot.automation.engine.InstitutionalOrderflowTerminalEngine.obterClustersSnapshot()) {
                adicionarNivelFixo(c.preco, c.valorUsd, 5.0, compra = c.isShortLiq)
            }
        }
        runCatching {
            for (n in com.seuprojeto.copilot.automation.engine.InstitutionalOrderflowTerminalEngine.obterDomSnapshot()) {
                adicionarNivelFixo(n.preco, n.qtdBid * n.preco, 2.5, compra = true)
                adicionarNivelFixo(n.preco, n.qtdAsk * n.preco, 2.5, compra = false)
            }
        }

        fun suavizar(v: DoubleArray): DoubleArray {
            val out = DoubleArray(numBins)
            for (b in 0 until numBins) {
                var s = 0.0
                var w = 0.0
                for (k in -1..1) {
                    val j = b + k
                    if (j in 0 until numBins) {
                        val pp = if (k == 0) 2.0 else 1.0
                        s += v[j] * pp
                        w += pp
                    }
                }
                out[b] = if (w > 0.0) s / w else 0.0
            }
            return out
        }
        val totS = suavizar(somaTotal)
        val compS = suavizar(somaCompra)
        val vendS = suavizar(somaVenda)

        var maxD = 0.0
        var poc = -1
        val lista = ArrayList<BinPerfilReal>(numBins)
        for (b in 0 until numBins) {
            val pLow = globalMin + b * binStep
            val pHigh = pLow + binStep
            if (totS[b] > maxD) {
                maxD = totS[b]
                poc = b
            }
            lista.add(BinPerfilReal(pLow, pHigh, totS[b], compS[b], vendS[b]))
        }
        perfilRealCache = lista
        perfilRealDensMax = maxD
        perfilRealPocIdx = poc
    }

    /** Calor das zonas reais de acumulação/distribuição dentro da barra lateral direita. */
    /** Calor das zonas reais de acumulação/distribuição dentro da barra lateral direita (100% preenchido e translúcido). */
    private fun desenharCalorNaBarraLateral(
        canvas: Canvas,
        axisLeft: Float,
        axisRight: Float,
        topo: Float,
        precoBottom: Float,
        minVal: Double,
        maxVal: Double,
        barraBottom: Float = precoBottom,
        faixasSub: List<Triple<String, Float, Float>> = emptyList()
    ) {
        lateralHeatCount = 0
        val range = maxVal - minVal
        if (range <= 0.0 || precoBottom <= topo || axisRight <= axisLeft + dp(4f)) return
        val precoH = precoBottom - topo

        reconstruirPerfilRealSeNecessario()
        val bins = perfilRealCache
        val densMax = perfilRealDensMax
        if (bins.isEmpty() || densMax <= 0.0) return

        val isLight = runCatching {
            com.seuprojeto.copilot.ui.design.AppGlobalThemeEngine.obterTemaAtual(context).isLight
        }.getOrDefault(false)

        fun yPreco(v: Double): Float = (topo + ((maxVal - v) / range) * precoH).toFloat()

        fun corPerfil(t: Float): Int {
            val x = t.coerceIn(0f, 1f)
            return when {
                x < 0.28f -> misturarCor(Color.parseColor("#6D28D9"), Color.parseColor("#A855F7"), x / 0.28f)
                x < 0.50f -> misturarCor(Color.parseColor("#A855F7"), Color.parseColor("#0284C7"), (x - 0.28f) / 0.22f)
                x < 0.68f -> misturarCor(Color.parseColor("#0284C7"), Color.parseColor("#089981"), (x - 0.50f) / 0.18f)
                x < 0.85f -> misturarCor(Color.parseColor("#089981"), Color.parseColor("#EAB308"), (x - 0.68f) / 0.17f)
                else -> misturarCor(Color.parseColor("#EAB308"), Color.parseColor("#F23645"), (x - 0.85f) / 0.15f)
            }
        }

        fun aplicarSombraSeEscuro() {
            if (isLight) lateralHeatTxtPaint.clearShadowLayer()
            else lateralHeatTxtPaint.setShadowLayer(dp(2.5f), 0f, 0f, Color.BLACK)
        }

        val ribbonW = dp(2.8f)
        val liqVisivel = liquidacoesExibicaoAtiva()
        val limiarZona = densMax * 0.55

        canvas.save()
        canvas.clipRect(axisLeft, topo, axisRight, barraBottom)

        // 0. CAMADA BASE 100% DE PONTA A PONTA (topo -> barraBottom):
        //    Elimina 100% do preto em qualquer nível distante ou zoom out extremo, mantendo transparência suave.
        val corBase = corPerfil(0.16f)
        lateralHeatBgPaint.color = Color.argb(if (isLight) 24 else 46, Color.red(corBase), Color.green(corBase), Color.blue(corBase))
        rectTmp.set(axisLeft, topo, axisRight, barraBottom)
        canvas.drawRect(rectTmp, lateralHeatBgPaint)

        // Ribbons sutis contínuos nas bordas esquerda (vermelho) e direita (verde) em toda a barra.
        // Com Liquidações desligadas, somem na hora — fica só o perfil térmico de volume.
        if (liqVisivel) {
            val alfaRibbonBase = if (isLight) 28 else 38
            lateralHeatBgPaint.color = Color.argb(alfaRibbonBase, 242, 54, 69)
            rectTmp.set(axisLeft, topo, axisLeft + ribbonW, barraBottom)
            canvas.drawRect(rectTmp, lateralHeatBgPaint)

            lateralHeatBgPaint.color = Color.argb(alfaRibbonBase, 8, 153, 129)
            rectTmp.set(axisRight - ribbonW, topo, axisRight, barraBottom)
            canvas.drawRect(rectTmp, lateralHeatBgPaint)
        }

        // Degradê suave de continuidade entre o topo da barra e a máxima histórica (globalMax),
        // e entre a mínima histórica (globalMin) e o fundo do gráfico (precoBottom).
        val yGlobalMax = yPreco(bins.last().precoHigh).coerceIn(topo, precoBottom)
        val yGlobalMin = yPreco(bins.first().precoLow).coerceIn(topo, precoBottom)

        if (yGlobalMax > topo + dp(1f)) {
            val topBin = bins.last()
            val tTop = max(Math.pow((topBin.total / densMax).coerceIn(0.0, 1.0), 0.50).toFloat(), 0.22f)
            val corTop = corPerfil(tTop)
            lateralHeatBgPaint.shader = android.graphics.LinearGradient(
                0f, topo, 0f, yGlobalMax,
                Color.argb(if (isLight) 22 else 44, Color.red(corBase), Color.green(corBase), Color.blue(corBase)),
                Color.argb(if (isLight) 48 else 85, Color.red(corTop), Color.green(corTop), Color.blue(corTop)),
                android.graphics.Shader.TileMode.CLAMP
            )
            rectTmp.set(axisLeft, topo, axisRight, yGlobalMax)
            canvas.drawRect(rectTmp, lateralHeatBgPaint)
            lateralHeatBgPaint.shader = null
        }

        if (precoBottom > yGlobalMin + dp(1f)) {
            val botBin = bins.first()
            val tBot = max(Math.pow((botBin.total / densMax).coerceIn(0.0, 1.0), 0.50).toFloat(), 0.22f)
            val corBot = corPerfil(tBot)
            lateralHeatBgPaint.shader = android.graphics.LinearGradient(
                0f, yGlobalMin, 0f, precoBottom,
                Color.argb(if (isLight) 48 else 85, Color.red(corBot), Color.green(corBot), Color.blue(corBot)),
                Color.argb(if (isLight) 24 else 48, Color.red(corBase), Color.green(corBase), Color.blue(corBase)),
                android.graphics.Shader.TileMode.CLAMP
            )
            rectTmp.set(axisLeft, yGlobalMin, axisRight, precoBottom)
            canvas.drawRect(rectTmp, lateralHeatBgPaint)
            lateralHeatBgPaint.shader = null
        }

        // 1. Bins ancorados na faixa real de preço [precoLow..precoHigh] (mais transparentes: alfa 48..145)
        val totalArr = DoubleArray(bins.size) { bins[it].total }
        for (i in bins.indices) {
            val bin = bins[i]
            if (bin.precoHigh < minVal || bin.precoLow > maxVal) continue
            val yTop = yPreco(bin.precoHigh).coerceIn(topo, precoBottom)
            val yBot = yPreco(bin.precoLow).coerceIn(topo, precoBottom)
            if (yBot <= yTop) continue

            val bruto = bin.total / densMax
            val t = max(Math.pow(bruto, 0.50).toFloat(), 0.16f)
            val cor = corPerfil(t)
            val alfa = if (isLight) (28 + 64f * t).toInt().coerceIn(26, 95) else (48 + 96f * t).toInt().coerceIn(45, 145)
            lateralHeatBgPaint.color = Color.argb(alfa, Color.red(cor), Color.green(cor), Color.blue(cor))
            rectTmp.set(axisLeft, yTop, axisRight, yBot + 0.6f)
            canvas.drawRect(rectTmp, lateralHeatBgPaint)

            // Ribbons direcionais ancorados no preço (liquidacoes) — suprimidos com LIQUIDACOES off
            if (liqVisivel && bin.total > 0.0) {
                val shareV = (bin.venda / bin.total).toFloat().coerceIn(0f, 1f)
                val shareC = (bin.compra / bin.total).toFloat().coerceIn(0f, 1f)
                val intBase = (bin.total / densMax).toFloat().coerceIn(0f, 1f)
                if (shareV > 0.08f) {
                    lateralHeatBgPaint.color = Color.argb((45 + 110 * shareV * intBase).toInt().coerceIn(30, 165), 242, 54, 69)
                    rectTmp.set(axisLeft, yTop, axisLeft + ribbonW, yBot + 0.6f)
                    canvas.drawRect(rectTmp, lateralHeatBgPaint)
                }
                if (shareC > 0.08f) {
                    lateralHeatBgPaint.color = Color.argb((45 + 110 * shareC * intBase).toInt().coerceIn(30, 165), 8, 153, 129)
                    rectTmp.set(axisRight - ribbonW, yTop, axisRight, yBot + 0.6f)
                    canvas.drawRect(rectTmp, lateralHeatBgPaint)
                }
            }

            // Zona de acumulação real > 55% do pico (sutil e translúcida)
            if (bin.total >= limiarZona) {
                lateralHeatBgPaint.color = Color.argb(if (isLight) 14 else 20, 234, 179, 8)
                rectTmp.set(axisLeft, yTop, axisRight, yBot)
                canvas.drawRect(rectTmp, lateralHeatBgPaint)
            }

            // Linha do POC real
            if (i == perfilRealPocIdx) {
                val yPoc = (yTop + yBot) * 0.5f
                lateralHeatBorderPaint.color = if (isLight) Color.parseColor("#B45309") else Color.argb(200, 251, 191, 36)
                lateralHeatBorderPaint.strokeWidth = dp(1.4f)
                canvas.drawLine(axisLeft, yPoc, axisRight, yPoc, lateralHeatBorderPaint)
            }
        }

        // 2. Parte inferior da barra lateral 100% sincronizada com os valores reais de VOL / RSI / MACD
        if (barraBottom > precoBottom + dp(2f)) {
            val faixasReais = if (faixasSub.isNotEmpty()) {
                faixasSub
            } else {
                // Fallback: detecta os sub-indicadores ativos mesmo sem faixas passadas pelo chamador.
                val ativos = buildList {
                    val vOn = runCatching { com.seuprojeto.copilot.ui.design.TradingViewProWorkspaceEngine.isIndicadorAtivo("VOL") }.getOrDefault(true)
                    val rOn = runCatching { com.seuprojeto.copilot.ui.design.TradingViewProWorkspaceEngine.isIndicadorAtivo("RSI_14") || com.seuprojeto.copilot.ui.design.TradingViewProWorkspaceEngine.isIndicadorAtivo("RSI") }.getOrDefault(false)
                    val mOn = runCatching { com.seuprojeto.copilot.ui.design.TradingViewProWorkspaceEngine.isIndicadorAtivo("MACD") }.getOrDefault(false)
                    if (vOn && volumes.isNotEmpty() && volumes.any { it > 0 }) add("VOL")
                    if (rOn) add("RSI")
                    if (mOn) add("MACD")
                }
                if (ativos.isNotEmpty()) {
                    com.seuprojeto.copilot.ui.design.ResizablePaneAndSubIndicatorEngine.calcularFaixasSubIndicadores(
                        context, ativos, precoBottom, barraBottom
                    )
                } else emptyList()
            }

            if (faixasReais.isEmpty()) {
                // Sem sub-indicadores: degradê contínuo até o rodapé total (sem buraco no canto).
                val corBaseInf = corPerfil(0.18f)
                lateralHeatBgPaint.color = Color.argb(if (isLight) 26 else 52, Color.red(corBaseInf), Color.green(corBaseInf), Color.blue(corBaseInf))
                rectTmp.set(axisLeft, precoBottom, axisRight, barraBottom)
                canvas.drawRect(rectTmp, lateralHeatBgPaint)
            } else {
                val ultIdx = (closes.size - 1).coerceAtLeast(0)
                val ultAlta = closes.getOrElse(ultIdx) { 0.0 } >= opens.getOrElse(ultIdx) { 0.0 }
                val maxLargTexto = (axisRight - axisLeft) - dp(6f)

                fun desenharTextoAjustado(txt: String, x: Float, y: Float, cor: Int, spBase: Float) {
                    lateralHeatTxtPaint.textSize = sp(spBase)
                    lateralHeatTxtPaint.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                    aplicarSombraSeEscuro()
                    lateralHeatTxtPaint.color = cor
                    val larg = lateralHeatTxtPaint.measureText(txt)
                    if (larg > maxLargTexto && larg > 0f) {
                        lateralHeatTxtPaint.textSize = (lateralHeatTxtPaint.textSize * (maxLargTexto / larg)).coerceAtLeast(sp(4.5f))
                    }
                    canvas.drawText(txt, x, y, lateralHeatTxtPaint)
                    lateralHeatTxtPaint.clearShadowLayer()
                }

                for ((subId, subTopRaw, subBotRaw) in faixasReais) {
                    val sTop = subTopRaw.coerceAtLeast(precoBottom)
                    val sBot = subBotRaw.coerceAtMost(barraBottom)
                    val faixaH = sBot - sTop
                    if (faixaH < dp(6f)) continue

                    lateralHeatBorderPaint.color = if (isLight) Color.parseColor("#CBD5E1") else Color.argb(130, 148, 163, 184)
                    lateralHeatBorderPaint.strokeWidth = dp(0.9f)
                    canvas.drawLine(axisLeft, sTop, axisRight, sTop, lateralHeatBorderPaint)

                    val cy = (sTop + sBot) * 0.5f
                    val cabeDuasLinhas = faixaH >= dp(20f)

                    when (subId.uppercase(Locale.US)) {
                        "VOL" -> {
                            val volAtual = volumes.getOrElse(ultIdx) { 0.0 }
                            val iniM = max(0, ultIdx - 19)
                            var somaM = 0.0
                            for (j in iniM..ultIdx) somaM += volumes.getOrElse(j) { 0.0 }
                            val mediaM = (somaM / (ultIdx - iniM + 1)).coerceAtLeast(0.0001)
                            val mult = (volAtual / mediaM).coerceIn(0.1, 9.9)
                            val tVol = (mult / 2.5).toFloat().coerceIn(0.22f, 1f)

                            val corVol = if (ultAlta) Color.parseColor("#089981") else Color.parseColor("#F23645")
                            lateralHeatBgPaint.shader = android.graphics.LinearGradient(
                                axisLeft, sTop, axisRight, sBot,
                                Color.argb(if (isLight) 30 else (55 + 80 * tVol).toInt(), Color.red(corVol), Color.green(corVol), Color.blue(corVol)),
                                Color.argb(if (isLight) 16 else (28 + 45 * tVol).toInt(), 30, 41, 59),
                                android.graphics.Shader.TileMode.CLAMP
                            )
                            rectTmp.set(axisLeft, sTop, axisRight, sBot)
                            canvas.drawRect(rectTmp, lateralHeatBgPaint)
                            lateralHeatBgPaint.shader = null

                            lateralHeatBgPaint.color = Color.argb(195, Color.red(corVol), Color.green(corVol), Color.blue(corVol))
                            if (ultAlta) rectTmp.set(axisRight - ribbonW, sTop, axisRight, sBot)
                            else rectTmp.set(axisLeft, sTop, axisLeft + ribbonW, sBot)
                            canvas.drawRect(rectTmp, lateralHeatBgPaint)

                            val precoRef = closes.getOrElse(ultIdx) { 1.0 }
                            val simUp = symbol.uppercase(Locale.US)
                            val ehUsd = simUp.endsWith("USD") || simUp.endsWith("USDT")
                            val volValor = if (ehUsd) volAtual * precoRef else volAtual
                            val volRealFmt = if (volValor > 0.0) {
                                (if (ehUsd) "$" else "") + fmtVolume(volValor)
                            } else {
                                "VOL ${fmtVolume(mediaM)}"
                            }
                            val multFmt = String.format(Locale.US, "VOL %.1fx", mult)
                            val corTxtVol = if (isLight) {
                                if (ultAlta) Color.parseColor("#065F46") else Color.parseColor("#991B1B")
                            } else {
                                if (ultAlta) Color.parseColor("#6EE7B7") else Color.parseColor("#FCA5A5")
                            }
                            val corSubVol = if (isLight) Color.parseColor("#92400E") else Color.parseColor("#FDE047")

                            if (cabeDuasLinhas) {
                                desenharTextoAjustado(volRealFmt, axisLeft + dp(3.5f), cy - dp(1.5f), corTxtVol, 6.4f)
                                desenharTextoAjustado(multFmt, axisLeft + dp(3.5f), cy + dp(7.5f), corSubVol, 5.5f)
                            } else {
                                desenharTextoAjustado("$volRealFmt · ${String.format(Locale.US, "%.1fx", mult)}", axisLeft + dp(3.5f), cy + dp(2.5f), corTxtVol, 5.8f)
                            }
                        }

                        "RSI", "RSI_14" -> {
                            val rsiVal = calcularRsiAtualRapido(closes, 14)
                            val (corRsi, tagZona) = when {
                                rsiVal >= 70.0 -> Color.parseColor("#F23645") to "SOBRECOMPRA"
                                rsiVal <= 30.0 -> Color.parseColor("#089981") to "SOBREVENDA"
                                rsiVal >= 50.0 -> Color.parseColor("#0284C7") to "COMPRA"
                                else -> Color.parseColor("#7C3AED") to "VENDA"
                            }
                            lateralHeatBgPaint.shader = android.graphics.LinearGradient(
                                0f, sTop, 0f, sBot,
                                Color.argb(if (isLight) 42 else 90, Color.red(corRsi), Color.green(corRsi), Color.blue(corRsi)),
                                Color.argb(if (isLight) 18 else 40, Color.red(corRsi), Color.green(corRsi), Color.blue(corRsi)),
                                android.graphics.Shader.TileMode.CLAMP
                            )
                            rectTmp.set(axisLeft, sTop, axisRight, sBot)
                            canvas.drawRect(rectTmp, lateralHeatBgPaint)
                            lateralHeatBgPaint.shader = null

                            val yNivelRsi = sTop + (((100.0 - rsiVal.coerceIn(0.0, 100.0)) / 100.0) * faixaH).toFloat()
                            lateralHeatBorderPaint.color = if (isLight) Color.parseColor("#0F172A") else Color.WHITE
                            lateralHeatBorderPaint.strokeWidth = dp(1.2f)
                            canvas.drawLine(axisLeft, yNivelRsi, axisRight, yNivelRsi, lateralHeatBorderPaint)

                            val rsiTxt = String.format(Locale.US, "RSI %.1f", rsiVal)
                            val corRsiTxt = if (isLight) Color.parseColor("#0F172A") else Color.WHITE
                            val corRsiTag = if (isLight) Color.parseColor("#1E3A8A") else Color.parseColor("#FDE047")
                            if (cabeDuasLinhas) {
                                desenharTextoAjustado(rsiTxt, axisLeft + dp(3.5f), cy - dp(1.5f), corRsiTxt, 6.5f)
                                desenharTextoAjustado(tagZona, axisLeft + dp(3.5f), cy + dp(7.5f), corRsiTag, 5.2f)
                            } else {
                                desenharTextoAjustado(rsiTxt, axisLeft + dp(3.5f), cy + dp(2.5f), corRsiTxt, 6.0f)
                            }
                        }

                        "MACD" -> {
                            val (macdV, sigV) = calcularMacdAtualRapido(closes)
                            val histV = macdV - sigV
                            val pos = histV >= 0.0
                            val corMacd = if (pos) Color.parseColor("#089981") else Color.parseColor("#F23645")

                            lateralHeatBgPaint.shader = android.graphics.LinearGradient(
                                0f, sTop, 0f, sBot,
                                Color.argb(if (isLight) 40 else 85, Color.red(corMacd), Color.green(corMacd), Color.blue(corMacd)),
                                Color.argb(if (isLight) 16 else 35, 15, 23, 42),
                                android.graphics.Shader.TileMode.CLAMP
                            )
                            rectTmp.set(axisLeft, sTop, axisRight, sBot)
                            canvas.drawRect(rectTmp, lateralHeatBgPaint)
                            lateralHeatBgPaint.shader = null

                            val histFmt = if (abs(histV) >= 10.0) String.format(Locale.US, "%+.1f", histV) else String.format(Locale.US, "%+.3f", histV)
                            val corTxtMacd = if (isLight) {
                                if (pos) Color.parseColor("#065F46") else Color.parseColor("#991B1B")
                            } else {
                                if (pos) Color.parseColor("#6EE7B7") else Color.parseColor("#FCA5A5")
                            }
                            val corSubMacd = if (isLight) Color.parseColor("#1E40AF") else Color.parseColor("#93C5FD")
                            if (cabeDuasLinhas) {
                                desenharTextoAjustado("H $histFmt", axisLeft + dp(3.5f), cy - dp(1.5f), corTxtMacd, 6.2f)
                                desenharTextoAjustado("MACD", axisLeft + dp(3.5f), cy + dp(7.5f), corSubMacd, 5.4f)
                            } else {
                                desenharTextoAjustado("M $histFmt", axisLeft + dp(3.5f), cy + dp(2.5f), corTxtMacd, 5.8f)
                            }
                        }
                    }
                }
            }
        }

        // 3. Rótulos dos picos reais (ancorados no preço exato) + POC
        val peaks = ArrayList<Int>()
        for (i in 1 until bins.size - 1) {
            if (totalArr[i] > totalArr[i - 1] && totalArr[i] >= totalArr[i + 1] && totalArr[i] > densMax * 0.14) {
                peaks.add(i)
            }
        }
        if (perfilRealPocIdx in bins.indices && !peaks.contains(perfilRealPocIdx)) peaks.add(perfilRealPocIdx)
        if (peaks.isEmpty()) peaks.add(totalArr.indices.maxByOrNull { totalArr[it] } ?: 0)
        val pocBin = perfilRealPocIdx

        lateralHeatTxtPaint.textSize = sp(6.3f)
        lateralHeatTxtPaint.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        aplicarSombraSeEscuro()
        val passoTexto = dp(12f)
        var ultimoY = Float.NEGATIVE_INFINITY
        for (bi in peaks.sortedByDescending { totalArr[it] }.take(12)) {
            val bin = bins[bi]
            val pMid = (bin.precoLow + bin.precoHigh) * 0.5
            if (pMid !in minVal..maxVal) continue
            val y = yPreco(pMid)
            if (y < topo + dp(5f) || y > precoBottom - dp(5f)) continue
            if (abs(y - ultimoY) < passoTexto) continue
            var colide = false
            for (k in 0 until lateralHeatCount) {
                if (abs(y - lateralHeatYs[k]) < passoTexto) { colide = true; break }
            }
            if (colide) continue
            val valor = bin.total
            val t = Math.pow((valor / densMax).coerceIn(0.0, 1.0), 0.50).toFloat()
            val corTxt = if (isLight) {
                when {
                    bi == pocBin -> Color.parseColor("#92400E")
                    t >= 0.72f -> Color.parseColor("#B45309")
                    t >= 0.42f -> Color.parseColor("#065F46")
                    else -> Color.parseColor("#1E293B")
                }
            } else {
                when {
                    bi == pocBin -> Color.parseColor("#FBBF24")
                    t >= 0.72f -> Color.parseColor("#FDE047")
                    t >= 0.42f -> Color.parseColor("#4ADE80")
                    else -> Color.parseColor("#E9D5FF")
                }
            }
            var txt = when {
                valor >= 1_000_000_000.0 -> String.format(Locale.US, "$%.1fB", valor / 1_000_000_000.0)
                valor >= 1_000_000.0 -> String.format(Locale.US, "$%.1fM", valor / 1_000_000.0)
                valor >= 1_000.0 -> String.format(Locale.US, "$%.0fK", valor / 1_000.0)
                else -> String.format(Locale.US, "$%.0f", valor)
            }
            if (bi == pocBin) txt = "POC $txt"
            lateralHeatTxtPaint.color = corTxt
            val base = y - (lateralHeatTxtPaint.descent() + lateralHeatTxtPaint.ascent()) / 2f
            canvas.drawText(txt, axisLeft + dp(2.5f), base, lateralHeatTxtPaint)
            if (lateralHeatCount < lateralHeatYs.size) {
                lateralHeatYs[lateralHeatCount] = y
                lateralHeatCount++
            }
            ultimoY = y
        }

        // 4. High / Low reais da sessão
        if (highs.isNotEmpty() && lows.isNotEmpty()) {
            val highSessao = highs.maxOrNull() ?: maxVal
            val lowSessao = lows.minOrNull() ?: minVal
            lateralHeatTxtPaint.textSize = sp(5.8f)
            fun rotuloFaixa(preco: Double, rotulo: String, cor: Int) {
                if (preco !in minVal..maxVal) return
                val y = yPreco(preco)
                if (y < topo + dp(5f) || y > precoBottom - dp(5f)) return
                for (k in 0 until lateralHeatCount) {
                    if (abs(y - lateralHeatYs[k]) < passoTexto) return
                }
                lateralHeatTxtPaint.color = cor
                val txt = "$rotulo ${fmtPrice(preco)}"
                var larg = lateralHeatTxtPaint.measureText(txt)
                val maxLarg = (axisRight - axisLeft) - dp(4f)
                if (larg > maxLarg && maxLarg > 0f) {
                    lateralHeatTxtPaint.textSize = (lateralHeatTxtPaint.textSize * (maxLarg / larg)).coerceAtLeast(sp(4.0f))
                    larg = lateralHeatTxtPaint.measureText(txt)
                }
                val base = y - (lateralHeatTxtPaint.descent() + lateralHeatTxtPaint.ascent()) / 2f
                canvas.drawText(txt, axisRight - dp(2f) - larg, base, lateralHeatTxtPaint)
                if (lateralHeatCount < lateralHeatYs.size) {
                    lateralHeatYs[lateralHeatCount] = y
                    lateralHeatCount++
                }
            }
            rotuloFaixa(highSessao, "High", if (isLight) Color.parseColor("#0369A1") else Color.parseColor("#38BDF8"))
            rotuloFaixa(lowSessao, "Low", if (isLight) Color.parseColor("#B91C1C") else Color.parseColor("#F87171"))
        }

        lateralHeatTxtPaint.clearShadowLayer()
        canvas.restore()
    }

    /** RSI(14) atual de Wilder em O(n) sem alocações (só escalares). */
    private fun calcularRsiAtualRapido(closes: List<Double>, periodo: Int): Double {
        val n = closes.size
        if (n <= periodo) return 50.0
        var ganhoMedio = 0.0
        var perdaMedia = 0.0
        for (i in 1..periodo) {
            val diff = closes[i] - closes[i - 1]
            if (diff >= 0) ganhoMedio += diff else perdaMedia -= diff
        }
        ganhoMedio /= periodo
        perdaMedia /= periodo
        for (i in (periodo + 1) until n) {
            val diff = closes[i] - closes[i - 1]
            val g = if (diff > 0) diff else 0.0
            val p = if (diff < 0) -diff else 0.0
            ganhoMedio = (ganhoMedio * (periodo - 1) + g) / periodo
            perdaMedia = (perdaMedia * (periodo - 1) + p) / periodo
        }
        return if (perdaMedia == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + ganhoMedio / perdaMedia))
    }

    /** MACD atual (linha + sinal) em O(n) sem alocações (só escalares). */
    private fun calcularMacdAtualRapido(closes: List<Double>): Pair<Double, Double> {
        if (closes.isEmpty()) return 0.0 to 0.0
        val k12 = 2.0 / 13.0
        val k26 = 2.0 / 27.0
        val k9 = 2.0 / 10.0
        var e12 = closes[0]
        var e26 = closes[0]
        var sig = 0.0
        for (i in 1 until closes.size) {
            val c = closes[i]
            e12 = c * k12 + e12 * (1.0 - k12)
            e26 = c * k26 + e26 * (1.0 - k26)
            val m = e12 - e26
            sig = m * k9 + sig * (1.0 - k9)
        }
        return (e12 - e26) to sig
    }

    /** Interpolação linear entre duas cores ARGB (usada no gradiente do perfil de calor). */
    private fun misturarCor(de: Int, para: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        val a = (Color.alpha(de) + (Color.alpha(para) - Color.alpha(de)) * f).toInt()
        val r = (Color.red(de) + (Color.red(para) - Color.red(de)) * f).toInt()
        val g = (Color.green(de) + (Color.green(para) - Color.green(de)) * f).toInt()
        val b = (Color.blue(de) + (Color.blue(para) - Color.blue(de)) * f).toInt()
        return Color.argb(a, r, g, b)
    }

    /** Candles atualmente exibidos (highs, lows, closes) para setups automáticos do Copilot. */
    fun obterCandlesAtuais(): Triple<List<Double>, List<Double>, List<Double>> = Triple(highs, lows, closes)

    fun obterPenultimoCandleOuNull(): CandleOhlcSimples? {
        val n = minOf(opens.size, highs.size, lows.size, closes.size)
        if (n < 2) return null
        val i = n - 2
        return CandleOhlcSimples(opens[i].toFloat(), highs[i].toFloat(), lows[i].toFloat(), closes[i].toFloat())
    }

    fun obterEstadoInteligenciaAtual(): com.seuprojeto.copilot.automation.engine.EstadoInteligenciaMercado? {
        val n = minOf(opens.size, highs.size, lows.size, closes.size)
        if (n < 15) return null
        val janela = ArrayList<FloatArray>(40)
        val inicio = (n - 40).coerceAtLeast(0)
        for (i in inicio until n) {
            janela.add(floatArrayOf(opens[i].toFloat(), highs[i].toFloat(), lows[i].toFloat(), closes[i].toFloat()))
        }
        return com.seuprojeto.copilot.automation.engine.MarketIntelligenceDashboardEngine.analisarEstruturaMercado(janela)
    }

    fun setCandles(
        open: List<Double>,
        high: List<Double>,
        low: List<Double>,
        close: List<Double>,
        volume: List<Double> = emptyList(),
        candlesTimes: List<Long>? = null,
        fonteNome: String? = null,
        timeframeRotulo: String? = null
    ) {
        // Guarda: resposta vazia/truncada do provedor não pode apagar o gráfico atual
        // (antes a série sumia e sobravam só as EMAs, com escala de preço errada).
        if (close.size < 2) return
        // Guarda: alinha tudo no menor tamanho comum (evita IndexOutOfBounds)
        var n = minOf(open.size, high.size, low.size, close.size)
        // Descarta velas discrepantes de outro ativo (ex.: 1 candle EURUSD 1.08 misturado no BTC 47k):
        // mediana dos closes; fora de [mediana/5, mediana*5] sai da lista.
        var openF = open; var highF = high; var lowF = low; var closeF = close
        var volumeF = volume; var timesF = candlesTimes
        if (n >= 4) {
            val ordenados = close.subList(0, n).sorted()
            val mediana = ordenados[ordenados.size / 2]
            if (mediana > 0.0) {
                val idxValidos = (0 until n).filter { val c = close[it]; c >= mediana / 5.0 && c <= mediana * 5.0 }
                if (idxValidos.size >= 2 && idxValidos.size < n) {
                    openF = idxValidos.map { open[it] }; highF = idxValidos.map { high[it] }
                    lowF = idxValidos.map { low[it] }; closeF = idxValidos.map { close[it] }
                    volumeF = if (volume.size >= n) idxValidos.map { volume[it] } else emptyList()
                    timesF = if ((candlesTimes?.size ?: 0) >= n) idxValidos.map { candlesTimes?.getOrNull(it) ?: 0L } else emptyList()
                    n = closeF.size
                }
            }
        }

        // Sem ordenar antes do recorte, uma série invertida perderia o presente e manteria o passado errado.
        val timesParaOrdenar = timesF
        if (n > 1 && timesParaOrdenar != null && timesParaOrdenar.size >= n) {
            val indicesCronologicos = (0 until n).sortedBy { timesParaOrdenar[it] }
            if (indicesCronologicos != (0 until n).toList()) {
                val openOrdenado = indicesCronologicos.map { openF[it] }
                val highOrdenado = indicesCronologicos.map { highF[it] }
                val lowOrdenado = indicesCronologicos.map { lowF[it] }
                val closeOrdenado = indicesCronologicos.map { closeF[it] }
                val volumeOrdenado = if (volumeF.size >= n) indicesCronologicos.map { volumeF[it] } else emptyList()
                val timesOrdenado = indicesCronologicos.map { timesParaOrdenar[it] }
                openF = openOrdenado; highF = highOrdenado; lowF = lowOrdenado; closeF = closeOrdenado
                volumeF = volumeOrdenado; timesF = timesOrdenado
            }
        }

        val corte = max(0, n - 6000)
        atualizarDadosSemPrenderCamera(
            openF.subList(corte, n),
            highF.subList(corte, n),
            lowF.subList(corte, n),
            closeF.subList(corte, n),
            if (volumeF.size >= n) volumeF.subList(corte, n) else emptyList(),
            if ((timesF?.size ?: 0) >= n) (timesF?.subList(corte, n) ?: emptyList()) else emptyList(),
            fonteNome,
            timeframeRotulo
        )
        // Duas últimas velas muito próximas ⇒ gráfico intradiário (eixo mostra hora)
        intraday = times.size >= 2 && (times.last() - times[times.size - 2]) in 1..(12L * 60 * 60 * 1000)
        mostrarCrosshair = false
        visibleCount = visibleCount.coerceIn(12, max(12, closes.size))
        visibleCountFloat = visibleCount.toFloat()
        clampOffset()
        invalidate()
    }

    /**
     * Troca o símbolo exibido no cabeçalho e descarta candles antigos de outro ativo,
     * evitando o bug de EURUSD no título com preço do Bitcoin e variação absurda.
     */
    fun atualizarSimbolo(novoSimbolo: String) {
        val limpo = novoSimbolo.trim()
        if (limpo.isEmpty() || symbol.equals(limpo, ignoreCase = true)) return
        symbol = limpo
        opens = emptyList(); highs = emptyList(); lows = emptyList()
        closes = emptyList(); volumes = emptyList(); times = emptyList()
        // Preço vivo é do ativo anterior: não pode virar etiqueta/linha do novo.
        ultimoPrecoVivo = 0.0
        // Limpa o cache térmico ancorado: nunca exibe picos do ativo anterior.
        perfilRealChave = ""
        perfilRealCache = emptyList()
        perfilRealDensMax = 0.0
        perfilRealPocIdx = -1
        offsetXCandles = -8f
        // Câmera nova para o novo ativo: sem isso, offset/zoom do símbolo anterior
        // degenera a janela (ex.: só 2 velas visíveis após trocar na tela cheia).
        usuarioNavegandoPassado = false
        visibleCountFloat = 65f
        // Setup/simulação do mascote pertence ao ativo anterior: limpar evita overlay
        // com preços fora de escala no novo ativo.
        setupMascoteAtivo = null
        simulacaoMascoteAtiva = false
        cenarioSimulacao = null
        operacaoAoVivoAtiva = false
        faseOperacaoAtual = null
        removeCallbacks(loopSimulacao)
        removeCallbacks(loopOperacao)
        resetEscalaPreco()
        invalidate()
    }

    /** Ajusta o zoom da janela pelo seletor rápido inferior estilo XM (1H, 1D, 1W, 1M, 3M, 1Y, MAX). */
    fun aplicarPeriodoRapidoXm(codigo: String) {
        val total = closes.size.coerceAtLeast(12)
        val alvo = when (codigo.uppercase(Locale.US)) {
            "1H" -> 20
            "1D" -> 48
            "1W" -> 80
            "1M" -> 110
            "3M" -> 140
            "1Y", "MAX" -> total
            else -> 60
        }.coerceIn(12, total)
        visibleCount = alvo
        visibleCountFloat = alvo.toFloat()
        offsetXCandles = -8f
        usuarioNavegandoPassado = false
        precoAuto = true
        resetEscalaPreco()
        invalidate()
    }

    /** Atualiza último candle em tempo real com preço atual (sem refetch). */
    fun atualizarPrecoAoVivo(preco: Double) {
        if (closes.isEmpty() || preco <= 0.0) return
        // Guarda anti-corrupção: tick de outro ativo (ex.: mid BTC do DOM num gráfico EURUSD)
        // jamais pode reescrever o último candle com preço de outra escala.
        val refClose = closes.lastOrNull() ?: 0.0
        if (refClose > 0.0) {
            val razao = preco / refClose
            // Guarda anti-corrupção: tick de outro ativo (ex.: mid BTC do DOM num
            // gráfico EURUSD) jamais pode reescrever o último candle com preço de
            // outra escala. Variação real de um único tick é sempre < 1%, então
            // 0,9–1,1 rejeita troca de ativo sem descartar movimento legítimo.
            if (razao > 1.1 || razao < 0.9) return
        }
        ultimoPrecoVivo = preco
        // Notifica boleta XM (VENDER/COMPRAR) a cada tick, sem recarregar a tela.
        val refAbertura = opens.firstOrNull() ?: preco
        val varSessao = if (refAbertura > 0.0) ((preco - refAbertura) / refAbertura) * 100.0 else 0.0
        runCatching { onPrecoAoVivoListener?.invoke(preco, varSessao) }
        val nowMs = System.currentTimeMillis()
        val last = closes.lastIndex
        val intervalMs = when {
            times.size >= 2 -> (times.last() - times[times.size - 2]).takeIf { it in 30_000L..7L*24*60*60*1000 } ?: inferIntervalMs()
            else -> inferIntervalMs()
        }
        val lastTime = times.getOrNull(last) ?: 0L
        if (lastTime > 0L && nowMs >= lastTime + intervalMs) {
            // novo candle no tempo certo
            val aligned = lastTime + ((nowMs - lastTime) / intervalMs) * intervalMs
            opens = (opens.toMutableList().also { it.add(preco) })
            highs = (highs.toMutableList().also { it.add(preco) })
            lows = (lows.toMutableList().also { it.add(preco) })
            closes = (closes.toMutableList().also { it.add(preco) })
            volumes = (volumes.toMutableList().also { it.add(0.0) })
            times = (times.toMutableList().also { it.add(aligned) })
            if (closes.size > 320) {
                val corte = closes.size - 320
                opens = opens.drop(corte); highs = highs.drop(corte); lows = lows.drop(corte); closes = closes.drop(corte)
                volumes = if (volumes.size > corte) volumes.drop(corte) else volumes
                times = if (times.size > corte) times.drop(corte) else times
            }
            // VIVO: novo candle mantém a câmera na borda ao vivo.
            // LIVRE: mantém a mesma janela visível (não puxa a tela).
            if (seguirAoVivoSempre) offsetXCandles = -8f
            else if (offsetXCandles != -8f) offsetXCandles += 1f
            clampOffset()
            invalidateCoalescedDeTick()
            return
        }
        fun setAt(list: List<Double>, idx: Int, v: Double): List<Double> {
            val m = if (list is MutableList<Double>) list else list.toMutableList()
            m[idx] = v
            return m
        }
        closes = setAt(closes, last, preco)
        if (last in highs.indices) highs = setAt(highs, last, maxOf(highs[last], preco))
        if (last in lows.indices) lows = setAt(lows, last, minOf(lows[last], preco))
        invalidateCoalescedDeTick()
    }

    private fun inferIntervalMs(): Long {
        val tf = rotuloTf.trim().lowercase()
        return when {
            tf.contains("1m") -> 60_000L
            tf.contains("5m") -> 5 * 60_000L
            tf.contains("15") -> 15 * 60_000L
            tf.contains("1h") || tf.contains("60") -> 60 * 60_000L
            tf.contains("4h") || tf.contains("240") -> 4 * 60 * 60_000L
            tf.contains("1d") || tf.contains("d") -> 24 * 60 * 60_000L
            tf.contains("1w") || tf.contains("w") || tf.contains("s") -> 7 * 24 * 60 * 60_000L
            else -> 60_000L
        }
    }

    /**
     * Atualiza os candles SEM prender a câmera (estilo TradingView):
     * se o usuário estiver navegando (offset fora do live ou futuro), preserva o offset;
     * senão, acompanha automaticamente o candle atual (AUTO).
     */
    fun atualizarDadosSemPrenderCamera(
        open: List<Double>,
        high: List<Double>,
        low: List<Double>,
        close: List<Double>,
        volume: List<Double> = emptyList(),
        candlesTimes: List<Long>? = null,
        fonteNome: String? = null,
        timeframeRotulo: String? = null
    ) {
        val tinhaCandles = closes.size
        val n = minOf(open.size, high.size, low.size, close.size)
        val temTimesNovos = (candlesTimes?.size ?: 0) >= n && n > 0
        // Preserva o histórico já anexado à esquerda (paginação) que a série nova ainda não contém:
        // sem isso, o sync de 6s descartaria todos os lotes antigos já carregados.
        val headKeep = if (temTimesNovos && times.isNotEmpty() && closes.isNotEmpty()) {
            val primeiroNovo = candlesTimes!!.take(n).filter { it > 0L }.minOrNull() ?: 0L
            if (primeiroNovo > 0L) {
                val idxHead = times.indexOfFirst { it >= primeiroNovo }
                if (idxHead < 0) times.size else idxHead
            } else 0
        } else 0
        val corte = max(0, n - 6000)
        val nNovo = n - corte
        val headIni = minOf(max(0, headKeep + nNovo - 6000), headKeep)
        opens = opens.subList(headIni, headKeep) + open.subList(corte, n)
        highs = highs.subList(headIni, headKeep) + high.subList(corte, n)
        lows = lows.subList(headIni, headKeep) + low.subList(corte, n)
        closes = closes.subList(headIni, headKeep) + close.subList(corte, n)
        try { com.seuprojeto.copilot.ui.design.ChartScriptAndDrawingEngine.ultimosCloses = closes } catch (_: Exception) {}
        volumes = if (volume.size >= n) {
            val headVol = if (volumes.size >= tinhaCandles && tinhaCandles > 0) {
                volumes.subList(headIni, headKeep)
            } else {
                List(headKeep - headIni) { 0.0 }
            }
            headVol + volume.subList(corte, n)
        } else emptyList()
        times = if (temTimesNovos) {
            times.subList(headIni, headKeep) + candlesTimes!!.subList(corte, n)
        } else emptyList()
        garantirOrdemCrescenteInterna()
        fonte = fonteNome.orEmpty()
        rotuloTf = timeframeRotulo.orEmpty()
        // Duas últimas velas muito próximas ⇒ gráfico intradiário (eixo mostra hora)
        intraday = times.size >= 2 && (times.last() - times[times.size - 2]) in 1..(12L * 60 * 60 * 1000)

        // Câmera: em VIVO acompanha a borda; em LIVRE nunca puxa a tela.
        if (seguirAoVivoSempre || !usuarioNavegandoPassado) {
            offsetXCandles = -8f
        } else if (closes.size > tinhaCandles) {
            offsetXCandles += (closes.size - tinhaCandles).toFloat()
        }
        clampOffset()
        invalidate()
    }

    private fun clampOffset() {
        val n = closes.size
        if (!offsetXCandles.isFinite()) offsetXCandles = 0f
        if (n <= 0) {
            offsetXCandles = 0f
            return
        }

        val maxVis = max(12, n.coerceAtMost(500)).toFloat().coerceAtLeast(12f)
        val minVis = 10f
        if (!visibleCountFloat.isFinite()) {
            visibleCountFloat = maxVis
        } else {
            visibleCountFloat = visibleCountFloat.coerceIn(minVis, maxVis)
        }

        if (offsetXCandles == -8f) {
            // Sentinela "Ao Vivo" (margem futura fixa). Com série curta (todos os dados
            // cabem na janela), a margem empurraria as velas para fora pela esquerda.
            if (n.toFloat() <= visibleCountFloat * 1.5f) offsetXCandles = 0f
            return
        }
        val vis = visibleCountFloat.coerceIn(minVis, maxVis)
        val minOff = -(vis * 0.45f)
        val maxOff = (n - vis).coerceAtLeast(0f)
        offsetXCandles = offsetXCandles.coerceIn(minOff, maxOff)
    }

    /** Dispara o carregamento do lote anterior ao encostar perto da borda esquerda (uma vez por timestamp). */
    private fun dispararCarregamentoHistoricoSeNecessario() {
        val listener = onCarregarMaisHistoricoListener ?: return
        val (inicioAtual, _) = janela()
        val primeiroTs = times.firstOrNull() ?: 0L
        if (inicioAtual <= 50 && primeiroTs > 0L && !carregandoMaisHistorico &&
            primeiroTs != ultimoTimestampSolicitado && closes.size in 60 until 6000
        ) {
            carregandoMaisHistorico = true
            ultimoTimestampSolicitado = primeiroTs
            listener.invoke(primeiroTs)
        }
    }

    /** Garante times[0] mais antigo -> times.last() mais recente, mantendo todos os arrays alinhados. */
    private fun garantirOrdemCrescenteInterna() {
        val n = opens.size
        if (n < 2 || highs.size != n || lows.size != n || closes.size != n || times.size != n) return
        val indicesCronologicos = (0 until n).sortedBy { times[it] }
        if (indicesCronologicos == (0 until n).toList()) return

        val volumesAlinhados = volumes.size == n
        opens = indicesCronologicos.map { opens[it] }
        highs = indicesCronologicos.map { highs[it] }
        lows = indicesCronologicos.map { lows[it] }
        closes = indicesCronologicos.map { closes[it] }
        volumes = if (volumesAlinhados) indicesCronologicos.map { volumes[it] } else volumes
        times = indicesCronologicos.map { times[it] }
    }

    /**
     * Anexa candles antigos à esquerda preservando a câmera: ordena o lote por timestamp
     * crescente (s/ms normalizados), mantém só ts < primeiro atual e capa em 6.000 cortando
     * o passado mais distante. Como as posições são medidas a partir da direita
     * (n - idx), antepor NÃO desloca o candle em análise — offsetXCandles fica intacto.
     * Chamadas com lista vazia apenas liberam a trava de carregamento.
     */
    fun anexarCandlesPassadosNoInicio(
        antOpen: List<Double>,
        antHigh: List<Double>,
        antLow: List<Double>,
        antClose: List<Double>,
        antVol: List<Double>,
        antTimes: List<Long>
    ) {
        carregandoMaisHistorico = false
        if (antClose.isEmpty() || times.isEmpty() || closes.isEmpty()) return

        val primeiroAtualRaw = times.first()
        val primeiroAtualMs = if (primeiroAtualRaw in 1..9_999_999_999L) primeiroAtualRaw * 1000L else primeiroAtualRaw

        data class Velha(val t: Long, val o: Double, val h: Double, val l: Double, val c: Double, val v: Double)
        val nAnt = minOf(antOpen.size, antHigh.size, antLow.size, antClose.size, antTimes.size)
        val lote = ArrayList<Velha>(nAnt)
        for (i in 0 until nAnt) {
            val rawT = antTimes[i]
            val tMs = if (rawT in 1..9_999_999_999L) rawT * 1000L else rawT
            if (tMs <= 0L || tMs >= primeiroAtualMs) continue
            val c = antClose[i]
            if (!c.isFinite() || c <= 0.0) continue
            lote.add(
                Velha(
                    t = tMs,
                    o = antOpen[i].takeIf { it.isFinite() && it > 0.0 } ?: c,
                    h = antHigh[i].takeIf { it.isFinite() && it > 0.0 } ?: c,
                    l = antLow[i].takeIf { it.isFinite() && it > 0.0 } ?: c,
                    c = c,
                    v = antVol.getOrElse(i) { 0.0 }.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
                )
            )
        }

        val ordenadas = lote.sortedBy { it.t }.distinctBy { it.t }
        if (ordenadas.isEmpty()) return

        val volAlinhado = volumes.size >= closes.size && closes.isNotEmpty()
        val novoOpen = ArrayList<Double>(ordenadas.size + opens.size)
        val novoHigh = ArrayList<Double>(ordenadas.size + highs.size)
        val novoLow = ArrayList<Double>(ordenadas.size + lows.size)
        val novoClose = ArrayList<Double>(ordenadas.size + closes.size)
        val novoVol = ArrayList<Double>(ordenadas.size + volumes.size)
        val novoTimes = ArrayList<Long>(ordenadas.size + times.size)

        for (v in ordenadas) {
            novoOpen.add(v.o); novoHigh.add(v.h); novoLow.add(v.l)
            novoClose.add(v.c); novoVol.add(v.v); novoTimes.add(v.t)
        }
        novoOpen.addAll(opens); novoHigh.addAll(highs); novoLow.addAll(lows)
        novoClose.addAll(closes)
        if (volAlinhado) novoVol.addAll(volumes)
        novoTimes.addAll(times)

        // Limita em 6.000 candles descartando apenas os mais antigos (índice 0), nunca o presente.
        val excesso = (novoClose.size - 6000).coerceAtLeast(0)
        opens = if (excesso > 0) novoOpen.subList(excesso, novoOpen.size).toList() else novoOpen
        highs = if (excesso > 0) novoHigh.subList(excesso, novoHigh.size).toList() else novoHigh
        lows = if (excesso > 0) novoLow.subList(excesso, novoLow.size).toList() else novoLow
        closes = if (excesso > 0) novoClose.subList(excesso, novoClose.size).toList() else novoClose
        volumes = when {
            !volAlinhado -> emptyList()
            excesso > 0 -> novoVol.subList(excesso, novoVol.size).toList()
            else -> novoVol
        }
        times = if (excesso > 0) novoTimes.subList(excesso, novoTimes.size).toList() else novoTimes

        try { com.seuprojeto.copilot.ui.design.ChartScriptAndDrawingEngine.ultimosCloses = closes } catch (_: Exception) {}
        clampOffset()
        invalidarCacheCalorLateral()
    }

    /** Pan sub-pixel 100% contínuo: 1px de dedo = 1px exato no gráfico (igual TradingView / MT5). */
    private fun aplicarPanPixels(dxPixels: Float) {
        val slot = slotWidth()
        if (slot <= 0f) return
        if (seguirAoVivoSempre) seguirAoVivoSempre = false
        offsetXCandles += (dxPixels / slot)
        usuarioNavegandoPassado = true
        clampOffset()
        dispararCarregamentoHistoricoSeNecessario()
        postInvalidateOnAnimation()
    }

    /** Inicia a rolagem com inércia após soltar o dedo (rolagem solta, estilo terminal). */
    private fun iniciarFling(vx: Float) {
        // Mesma direção do arrasto: dx > 0 (dedo para a direita) aumenta offsetXCandles (passado).
        val vxSegura = vx.coerceIn(-7500f, 7500f)
        if (abs(vxSegura) < 120f) return
        pararFling()
        lastFlingX = 0
        val limite = (slotWidth() * max(1, closes.size) * 6f).toInt().coerceAtLeast(2000)
        flingScroller.fling(0, 0, vxSegura.toInt(), 0, -limite, limite, 0, 0)
        postOnAnimation(flingRunnable)
    }

    private fun pararFling() {
        removeCallbacks(flingRunnable)
        if (!flingScroller.isFinished) flingScroller.forceFinished(true)
    }

    /** Algum sub-indicador (VOL com dados, RSI ou MACD) realmente desenhado abaixo das velas? */
    private fun temAlgumSubIndicadorAtivo(): Boolean {
        val volOn = runCatching {
            com.seuprojeto.copilot.ui.design.TradingViewProWorkspaceEngine.isIndicadorAtivo("VOL")
        }.getOrDefault(true) && volumes.isNotEmpty() && volumes.any { it > 0.0 }
        val rsiOn = runCatching {
            com.seuprojeto.copilot.ui.design.TradingViewProWorkspaceEngine.isIndicadorAtivo("RSI_14") ||
                com.seuprojeto.copilot.ui.design.TradingViewProWorkspaceEngine.isIndicadorAtivo("RSI")
        }.getOrDefault(false)
        val macdOn = runCatching {
            com.seuprojeto.copilot.ui.design.TradingViewProWorkspaceEngine.isIndicadorAtivo("MACD")
        }.getOrDefault(false)
        return volOn || rsiOn || macdOn
    }

    /** Altura útil da área de preço (sem cabeçalho, eixo de tempo e sub-indicadores). */
    private fun precoAltura(): Float {
        val h = height.toFloat()
        if (h <= 0f) return 0f
        val topo = headerH
        val utilH = (h - topo - timeAxisH).coerceAtLeast(dp(60f))
        // Sem sub-indicadores: velas ocupam 100% da área útil até o eixo de datas (zero faixa vazia).
        if (!temAlgumSubIndicadorAtivo()) return utilH
        val ratioSub = com.seuprojeto.copilot.ui.design.ResizablePaneAndSubIndicatorEngine.obterProporcaoSubIndicadores(context)
        val volH = (h - topo - timeAxisH) * ratioSub
        val precoBottom = h - timeAxisH - (volH + dp(4f))
        return max(dp(40f), precoBottom - topo)
    }

    /** Volta apenas a escala de preço ao enquadramento automático (chip AUTO / duplo toque). */
    fun resetEscalaPreco() {
        offsetYPreco = 0f
        zoomVertical = 1f
        precoAuto = true
        runCatching { com.seuprojeto.copilot.ui.design.ProTradingChartAddons2026.fatorZoomVerticalY = 1f }
        invalidate()
    }

    /** Reseta câmera (tempo) + escala de preço para o tempo real. */
    fun resetarParaTempoRealTradingView() {
        irAoVivo()
        resetEscalaPreco()
    }

    /** Janela com margem extra de 1 vela nas pontas para permitir corte sub-pixel contínuo.
     *  Nunca retorna janela degenerada (inicio >= fim): durante pan/pinch o clamp roda aqui
     *  antes de qualquer leitura, então nada some no meio do gesto. */
    private fun janela(): Pair<Int, Int> {
        val n = closes.size
        if (n <= 0) return 0 to 0
        if (n == 1) return 0 to 1
        clampOffset()

        val safeVisibleCountFloat = if (visibleCountFloat.isFinite()) {
            visibleCountFloat
        } else {
            max(12, n.coerceAtMost(500)).toFloat()
        }
        val safeOffsetXCandles = if (offsetXCandles.isFinite()) offsetXCandles else 0f
        val visInt = kotlin.math.ceil(safeVisibleCountFloat.toDouble()).toInt().coerceIn(2, max(2, n))
        val fimDesejado = kotlin.math.ceil((n - safeOffsetXCandles).toDouble()).toInt() + 1
        val fim = fimDesejado.coerceIn(2, max(2, n))
        val inicio = (fim - visInt - 2).coerceIn(0, (fim - 2).coerceAtLeast(0))
        // Garantia dura: nenhuma janela degenerada durante pan/pinch pode suprimir o onDraw.
        return inicio.coerceAtLeast(0).coerceAtMost((fim - 2).coerceAtLeast(0)) to fim
    }

    private fun slotWidth(): Float {
        if (width <= 0) return 0f
        val chartW = (width - padLeft - axisW).toFloat().coerceAtLeast(1f)
        return (chartW / visibleCountFloat.coerceAtLeast(2f)).coerceAtLeast(1f)
    }

    private fun fmtPrice(v: Double): String = when {
        v >= 10_000 -> String.format(Locale.US, "%,.0f", v)
        v >= 1000 -> String.format(Locale.US, "%,.1f", v)
        v >= 10 -> String.format(Locale.US, "%.2f", v)
        else -> String.format(Locale.US, "%.4f", v)
    }

    /** Arredonda o passo da escala para 1/2/2,5/5 x 10^n (rótulos limpos, estilo MT5/TradingView). */
    private fun passoBonito(bruto: Double): Double {
        if (!bruto.isFinite() || bruto <= 0.0) return 0.0000001
        val magnitude = Math.pow(10.0, kotlin.math.floor(kotlin.math.log10(bruto)))
        val norm = bruto / magnitude
        val nice = when {
            norm <= 1.0 -> 1.0
            norm <= 2.0 -> 2.0
            norm <= 2.5 -> 2.5
            norm <= 5.0 -> 5.0
            else -> 10.0
        }
        return nice * magnitude
    }

    private fun fmtVolume(v: Double): String = when {
        v >= 1_000_000_000 -> String.format(Locale.US, "%.1fB", v / 1_000_000_000)
        v >= 1_000_000 -> String.format(Locale.US, "%.1fM", v / 1_000_000)
        v >= 1_000 -> String.format(Locale.US, "%.1fK", v / 1_000)
        else -> String.format(Locale.US, "%.0f", v)
    }

    private fun labelTempo(ms: Long): String {
        if (ms <= 0L) return ""
        if (intraday) return fmtHora.format(Date(ms))
        val anoAtual = fmtAno.format(Date()).toIntOrNull()
        val anoVela = fmtAno.format(Date(ms)).toIntOrNull()
        return if (anoAtual != null && anoVela != null && anoAtual != anoVela) fmtDataAno.format(Date(ms))
        else fmtData.format(Date(ms))
    }

    private fun ema(valores: List<Double>, periodo: Int): List<Double> {
        if (valores.isEmpty()) return emptyList()
        val k = 2.0 / (periodo + 1)
        val out = ArrayList<Double>(valores.size)
        var prev = valores.first()
        out.add(prev)
        for (i in 1 until valores.size) {
            prev = valores[i] * k + prev * (1 - k)
            out.add(prev)
        }
        return out
    }

    // Cache Zero-GC das EMAs da árvore de legendas: durante pan/pinch os closes não mudam,
    // então recalcular 3 séries de até 6.000 itens a cada frame é desperdício puro.
    private var emaCacheChave: String = ""
    private val emaCachePorPeriodo = HashMap<Int, List<Double>>(4)

    private fun emaCached(periodo: Int): List<Double> {
        val chave = "${closes.size}_${closes.firstOrNull()}_${closes.lastOrNull()}"
        if (chave != emaCacheChave) {
            emaCacheChave = chave
            emaCachePorPeriodo.clear()
        }
        return emaCachePorPeriodo.getOrPut(periodo) { ema(closes, periodo) }
    }

        /** Não expande por conta própria; respeita EXACTLY/AT_MOST do pai (altura fixa no Terminal). */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val hMode = MeasureSpec.getMode(heightMeasureSpec)
        val hSize = MeasureSpec.getSize(heightMeasureSpec)
        val hFinal = if (hMode == MeasureSpec.EXACTLY || hMode == MeasureSpec.AT_MOST) {
            hSize
        } else {
            dp(300f).toInt()
        }
        setMeasuredDimension(w, hFinal)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        // Blindagem de estado: NaN/Infinity de pinch/pan rápido nunca chega aos cálculos abaixo.
        val nTotalSeg = closes.size
        val maxVisSeg = max(12, nTotalSeg.coerceAtMost(500)).toFloat()
        // Sem dados (ex.: logo após trocar de símbolo), NÃO encolher o zoom: o clamp
        // temporário para <=12 nunca mais voltava e deformava a janela da série nova.
        if (nTotalSeg > 0) {
            if (!visibleCountFloat.isFinite() || visibleCountFloat < 6f) {
                visibleCountFloat = min(65, nTotalSeg).toFloat().coerceAtLeast(6f)
            } else {
                visibleCountFloat = visibleCountFloat.coerceIn(6f, maxVisSeg)
            }
        }
        if (!zoomVertical.isFinite() || zoomVertical <= 0.05f) zoomVertical = 1f
        else zoomVertical = zoomVertical.coerceIn(0.15f, 12f)
        if (!offsetYPreco.isFinite()) offsetYPreco = 0f
        if (!offsetXCandles.isFinite()) offsetXCandles = 0f

        val tema = runCatching { com.seuprojeto.copilot.ui.design.TradingViewProWorkspaceEngine.temaAtual }.getOrNull()
        val isLightTheme = runCatching { com.seuprojeto.copilot.ui.design.AppGlobalThemeEngine.obterTemaAtual(context).isLight }.getOrDefault(false)
        val corFundo = if (isLightTheme) Color.parseColor("#FFFFFF") else Color.parseColor("#0B1220")
        if (corFundo != ultimoFundoAplicado) {
            ultimoFundoAplicado = corFundo
            setBackgroundColor(corFundo)
        }
        val corGrade = if (isLightTheme) Color.parseColor("#E2E8F0") else Color.parseColor("#1E293B")
        val corEixo = if (isLightTheme) Color.parseColor("#F8FAFC") else Color.parseColor("#070D17")
        // Contraste do cabeçalho/OHLC/eixo de tempo: escuro no tema claro, claro no tema escuro.
        textPaint.color = if (isLightTheme) Color.parseColor("#0F172A") else Color.parseColor("#F8FAFC")
        ohlcPaint.color = if (isLightTheme) Color.parseColor("#334155") else Color.parseColor("#CBD5E1")
        timePaint.color = if (isLightTheme) Color.parseColor("#475569") else Color.parseColor("#94A3B8")
        smallPaint.color = if (isLightTheme) Color.parseColor("#334155") else Color.parseColor("#9FB0C7")
        footerPaint.color = if (isLightTheme) Color.parseColor("#64748B") else Color.parseColor("#64748B")
        gridPaint.color = if (isLightTheme) Color.parseColor("#EEF2F6") else Color.argb(38, 148, 163, 184)
        gridVerticalPaint.color = gridPaint.color
        separadorPaint.color = corGrade
        bgPaint.shader = null
        bgPaint.color = corFundo
        rectTmp.set(0f, 0f, w, h)
        canvas.drawRoundRect(rectTmp, dp(10f), dp(10f), bgPaint)
        // Borda/grade externa do gráfico (visível em volta de toda a área).
        bordaFramePaint.color = corGrade
        rectTmp.set(dp(1f), dp(1f), w - dp(1f), h - dp(1f))
        canvas.drawRoundRect(rectTmp, dp(10f), dp(10f), bordaFramePaint)

        if (closes.size < 2) {
            android.util.Log.w("MiniChartView", "onDraw sem candles: symbol=$symbol size=${closes.size} emGesto=$emGestoToque")
            canvas.drawText(symbol, padLeft, dp(24f), textPaint)
            canvas.drawText("SEM DADOS DE CANDLES", padLeft, h / 2f - dp(6f), emptyTitlePaint)
            canvas.drawText("Verifique a conexao e toque em ATUALIZAR.", padLeft, h / 2f + dp(14f), smallPaint)
            val radarStTxt = runCatching { com.seuprojeto.copilot.automation.engine.RealtimeLiquidationRadarEngine.statusRadarTexto }.getOrDefault("Desconectado")
            val txtAguardar = when {
                radarStTxt.contains("AO VIVO", ignoreCase = true) -> "Aguardando dados de mercado... (Radar AO VIVO ativo)"
                radarStTxt.contains("Conectando", ignoreCase = true) || radarStTxt.contains("Reconectando", ignoreCase = true) -> "Aguardando dados de mercado... (Radar reconectando)"
                radarStTxt.contains("Falha", ignoreCase = true) || radarStTxt.contains("Sem internet", ignoreCase = true) -> "Sem dados de mercado — radar offline. Toque em ATUALIZAR."
                else -> "Aguardando dados de mercado..."
            }
            canvas.drawText(txtAguardar, padLeft, h / 2f + dp(32f), smallPaint)
            return
        }

        val right = w - axisW
        val (inicio, fim) = janela()
        if (fim - inicio < 2) return
        val fimDados = fim.coerceAtMost(closes.size)
        val inicioDados = inicio.coerceAtLeast(0).coerceAtMost((closes.size - 2).coerceAtLeast(0))
        if (fimDados - inicioDados < 2) return

        // Auto-fit vertical: calcula min/max APENAS sobre as velas visíveis para que
        // o pan horizontal nunca faça os candles fugirem da tela.
        // Percentil 3/97 em vez de mínimo/máximo absoluto: um único candle corrompido
        // (wick de 70.000 num BTC de 47.900) esticava o eixo inteiro e esmagava as velas.
        val lowsVisiveis = lows.subList(inicioDados, fimDados).sorted()
        val highsVisiveis = highs.subList(inicioDados, fimDados).sorted()
        fun percentil(ordenados: List<Double>, p: Double): Double =
            ordenados[((ordenados.size - 1) * p).toInt().coerceIn(0, ordenados.size - 1)]
        var autoMin = percentil(lowsVisiveis, 0.03)
        var autoMax = percentil(highsVisiveis, 0.97)
        // O candle em foco sempre entra na janela (nunca some atrás do recorte).
        val fechoVisivel = closes[(fimDados - 1).coerceIn(inicioDados, fimDados - 1)]
        autoMin = minOf(autoMin, fechoVisivel)
        autoMax = maxOf(autoMax, fechoVisivel)
        if (!autoMin.isFinite() || !autoMax.isFinite() || autoMax <= autoMin) {
            autoMin = lows.subList(inicioDados, fimDados).min()
            autoMax = highs.subList(inicioDados, fimDados).max()
        }
        val autoRange = max(0.0000001, autoMax - autoMin)
        val visMid = (autoMax + autoMin) * 0.5
        val visHalf = (autoRange * 0.56) /
            com.seuprojeto.copilot.ui.design.ProTradingChartAddons2026.fatorZoomVerticalY.toDouble()
        val autoMaxFit = visMid + visHalf
        val autoMinFit = visMid - visHalf
        val topo = headerH
        val baseTotal = h

        val volAtivo = runCatching { com.seuprojeto.copilot.ui.design.TradingViewProWorkspaceEngine.isIndicadorAtivo("VOL") }.getOrDefault(true)
        val rsiAtivo = runCatching { com.seuprojeto.copilot.ui.design.TradingViewProWorkspaceEngine.isIndicadorAtivo("RSI_14") }.getOrDefault(false)
        val macdAtivo = runCatching { com.seuprojeto.copilot.ui.design.TradingViewProWorkspaceEngine.isIndicadorAtivo("MACD") }.getOrDefault(false)
        val temVolume = volAtivo && volumes.size >= closes.size && volumes.subList(inicioDados, fimDados).any { it > 0 }
        val temSubPaineis = temVolume || rsiAtivo || macdAtivo
        val ratioSub = com.seuprojeto.copilot.ui.design.ResizablePaneAndSubIndicatorEngine.obterProporcaoSubIndicadores(context)
        val volH = if (temSubPaineis) (baseTotal - topo - timeAxisH) * ratioSub else 0f
        val precoBottom = baseTotal - timeAxisH - (if (temSubPaineis) volH + dp(4f) else 0f)
        val precoH = max(dp(40f), precoBottom - topo)
        val volumeTop = precoBottom + dp(4f)
        val volumeBottom = baseTotal - timeAxisH

        // Escala de preço livre: zoom vertical + deslocamento (arrasto no eixo direito)
        val rangeBase = max(0.0000001, (autoMaxFit - autoMinFit) / zoomVertical)
        val centro = visMid + offsetYPreco * (autoMaxFit - autoMinFit)
        val (maxAjustado, minAjustado) = com.seuprojeto.copilot.ui.design.ProTradingChartAddons2026
            .aplicarZoomVertical(centro + rangeBase / 2.0, centro - rangeBase / 2.0)
        var maxVal = maxAjustado
        var minVal = minAjustado
        // Guarda: escala inválida/invertida durante pan/zoom vertical volta ao auto-fit (nunca some).
        if (!minVal.isFinite() || !maxVal.isFinite() || maxVal <= minVal) {
            minVal = autoMinFit
            maxVal = autoMaxFit
            zoomVertical = 1f
            offsetYPreco = 0f
        }
        val range = max(0.0000001, maxVal - minVal)

        lastMaxVal = maxVal; lastMinVal = minVal; lastTopo = topo; lastPrecoH = precoH
        lastInicio = inicio; lastFimDados = fimDados; lastFimJanela = fim
        fun yOf(v: Double) = topo + ((maxVal - v) / range) * precoH

        val chartW = (right - padLeft).coerceAtLeast(1f)
        // Slot pela janela real (fim-inicio): com série curta, visibleCountFloat clampa
        // para baixo e desalinhava velas x volume; a janela é a fonte única do desenho.
        val slot = chartW / (fim - inicio).coerceAtLeast(2).toFloat()
        val nTotal = closes.size
        // Posição X exata (sub-pixel) da borda direita dos dados na tela:
        val xBordaDados = right + (offsetXCandles * slot)
        fun xOfIdx(idx: Int): Float = xBordaDados - ((nTotal - idx) * slot) + slot * 0.5f
        val n = (fim - inicio).coerceAtLeast(1) // inclui espaço futuro
        // Velas robustas estilo live (nunca palitos finos invisíveis).
        val corpoW = max(dp(3.5f), slot * 0.78f).coerceAtMost(dp(28f))

        // ---------------- Coluna de preço (fundo) + chip AUTO ----------------
        val isLightAxis = isLightTheme
        if (isLightAxis) {
            // Paleta oficial TradingView / XM Global Light
            altaPaint.color = Color.parseColor("#089981")
            baixaPaint.color = Color.parseColor("#F23645")
            pavioAlta.color = Color.parseColor("#089981")
            pavioBaixa.color = Color.parseColor("#F23645")
            pavioAlta.strokeWidth = max(1.4f, d * 1.1f)
            pavioBaixa.strokeWidth = max(1.4f, d * 1.1f)
            volMediaPaint.color = Color.parseColor("#D97706")
            ema9Paint.color = Color.parseColor("#0284C7")
            ema21Paint.color = Color.parseColor("#7C3AED")
        } else {
            // Paleta oficial TradingView / XM Global Dark
            altaPaint.color = Color.parseColor("#089981")
            baixaPaint.color = Color.parseColor("#F23645")
            pavioAlta.color = Color.parseColor("#26A69A")
            pavioBaixa.color = Color.parseColor("#EF5350")
            pavioAlta.strokeWidth = max(1.4f, d * 1.15f)
            pavioBaixa.strokeWidth = max(1.4f, d * 1.15f)
            volMediaPaint.color = Color.parseColor("#F59E0B")
            ema9Paint.color = Color.parseColor("#38BDF8")
            ema21Paint.color = Color.parseColor("#A78BFA")
        }
        axisBgPaint.color = corEixo
        canvas.drawRect(right, topo, w, baseTotal, axisBgPaint)
        bordaEixoPaint.color = corGrade
        bordaEixoPaint.strokeWidth = dp(1f)
        canvas.drawLine(right, topo, right, baseTotal, bordaEixoPaint)

        // Calor com valores reais dentro da barra lateral (igual à Live BTC);
        // no modo limpo MT5/XM (tela cheia) fica desligado pelo toggle 🔥.
        val subsAtivosLateral = buildList {
            if (temVolume) add("VOL")
            if (rsiAtivo) add("RSI")
            if (macdAtivo) add("MACD")
        }
        val faixasSubLateral = if (subsAtivosLateral.isNotEmpty()) {
            com.seuprojeto.copilot.ui.design.ResizablePaneAndSubIndicatorEngine.calcularFaixasSubIndicadores(
                context, subsAtivosLateral, precoBottom, baseTotal - timeAxisH
            )
        } else emptyList()
        val fundoTotalView = height.toFloat()
        if (mostrarCalorLateral) desenharCalorNaBarraLateral(
            canvas = canvas,
            axisLeft = right,
            axisRight = w,
            topo = topo,
            precoBottom = precoBottom,
            minVal = minVal,
            maxVal = maxVal,
            barraBottom = fundoTotalView,
            faixasSub = faixasSubLateral
        )

        // Canto inferior direito (faixa do eixo de tempo): divisória + selo TF · BRT estilo TradingView.
        val timeAxisTop = baseTotal - timeAxisH
        if (fundoTotalView > timeAxisTop + dp(4f)) {
            lateralHeatBorderPaint.color = if (isLightAxis) Color.parseColor("#CBD5E1") else Color.parseColor("#24324A")
            lateralHeatBorderPaint.strokeWidth = dp(0.9f)
            canvas.drawLine(right, timeAxisTop, w, timeAxisTop, lateralHeatBorderPaint)

            lateralHeatTxtPaint.textSize = sp(6.2f)
            lateralHeatTxtPaint.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            lateralHeatTxtPaint.clearShadowLayer()
            lateralHeatTxtPaint.color = if (isLightAxis) Color.parseColor("#475569") else Color.parseColor("#94A3B8")
            val tagCanto = "${rotuloTimeframeAtual().ifBlank { "1D" }} · BRT"
            val largTag = lateralHeatTxtPaint.measureText(tagCanto)
            val xTag = right + ((w - right - largTag) * 0.5f).coerceAtLeast(dp(2f))
            val yTag = (timeAxisTop + fundoTotalView) * 0.5f - (lateralHeatTxtPaint.descent() + lateralHeatTxtPaint.ascent()) * 0.5f
            canvas.drawText(tagCanto, xTag, yTag, lateralHeatTxtPaint)
        }

        // ---------------- Grid horizontal + eixo de preço à direita ----------------
        // Grid horizontal + eixo de preço à direita.
        val precoAtual = closes[fimDados - 1]
        val yAtualReal = yOf(precoAtual).toFloat()
        val yPrecoAtualTag = yAtualReal
            .coerceIn(topo + dp(10f), precoBottom - dp(10f))
        val corAtual = if (fimDados >= 2 && precoAtual >= closes[fimDados - 2]) {
            if (isLightAxis) Color.parseColor("#15803D") else Color.parseColor("#00E676")
        } else {
            if (isLightAxis) Color.parseColor("#B91C1C") else Color.parseColor("#FF1744")
        }

        // Linha horizontal + verticais discretos; estilo MT5/XM com etiqueta atual no eixo direito.
        tickPaint.color = if (isLightAxis) Color.parseColor("#0284C7") else Color.parseColor("#24324A")
        tickPaint.strokeWidth = dp(1f)
        axisPaint.color = if (isLightAxis) Color.parseColor("#5B6B82") else Color.parseColor("#8FA3BF")
        axisPaint.textSize = sp(9.5f)
        gridPaint.color = if (isLightAxis) Color.parseColor("#EEF2F6") else Color.argb(38, 148, 163, 184)
        gridVerticalPaint.color = gridPaint.color
        run {
            // Quantidade de divisões se adapta à altura útil e ao zoom atual:
            // quanto mais afastado o zoom, menos rótulos e com valores "redondos".
            val alvoDivisoes = (precoH / dp(34f)).toInt().coerceIn(2, 8)
            val passo = passoBonito(range / alvoDivisoes.toDouble())
            val alturaTexto = axisPaint.textSize + dp(5f)
            var ultimoY = -1e9f
            var ultimoTexto = ""
            var guarda = 0
            var valor = kotlin.math.ceil(minVal / passo) * passo
            if (valor <= minVal) valor += passo
            while (valor < maxVal && guarda < 60) {
                guarda++
                val y = yOf(valor).toFloat()
                if (y in (topo + dp(1f))..(precoBottom - dp(1f))) {
                    canvas.drawLine(padLeft, y, right, y, gridPaint)
                    canvas.drawLine(right, y, right + dp(3f), y, tickPaint)
                    val rotulo = fmtPrice(valor)
                    // Folga maior abaixo da etiqueta: ali fica o relógio em ms sob o badge.
                    val longeDaEtiqueta = y < yPrecoAtualTag - dp(18f) || y > yPrecoAtualTag + dp(26f)
                    val longeDoAnterior = kotlin.math.abs(y - ultimoY) >= alturaTexto
                    var pertoDoCalor = false
                    for (hi in 0 until lateralHeatCount) {
                        if (kotlin.math.abs(y - lateralHeatYs[hi]) < dp(9f)) { pertoDoCalor = true; break }
                    }
                    if (longeDaEtiqueta && longeDoAnterior && !pertoDoCalor && rotulo != ultimoTexto) {
                        canvas.drawText(rotulo, w - dp(5f), y + dp(3f), axisPaint)
                        ultimoY = y
                        ultimoTexto = rotulo
                    }
                }
                valor += passo
            }
        }

        // Preço atual destacado: linha pontilhada; a etiqueta única é desenhada
        // depois em "Linha do último preço + etiqueta viva" (evita etiqueta dupla).
        if (yAtualReal in topo..precoBottom) {
            linhaAtualPaint.color = Color.argb(185, Color.red(corAtual), Color.green(corAtual), Color.blue(corAtual))
            canvas.drawLine(padLeft, yAtualReal, right, yAtualReal, linhaAtualPaint)
        }
        canvas.drawLine(right, yPrecoAtualTag, right + dp(3f), yPrecoAtualTag, tickPaint.apply { color = corAtual; strokeWidth = dp(1.2f) })

        // ---------------- Grid vertical + eixo de tempo (datas reais) ----------------
        val passosTempo = 4
        var lastTimeLabel = ""
        var lastTimeX = -9999f
        for (i in 0..passosTempo) {
            val rel = if (passosTempo == 0) 0 else (n - 1) * i / passosTempo
            val x = padLeft + rel * slot + slot / 2f
            canvas.drawLine(x, topo, x, precoBottom, gridVerticalPaint)
            val idx = inicio + rel
            if (idx in times.indices) {
                val label = labelTempo(times[idx])
                val tw = timePaint.measureText(label)
                if (label.isNotBlank() && label != lastTimeLabel && x - lastTimeX > tw * 0.75f) {
                    canvas.drawText(label, x, baseTotal - dp(5.5f), timePaint)
                    lastTimeLabel = label
                    lastTimeX = x
                }
            }
        }

        // ---------------- Histograma de volume + média de volume ----------------
        // Barra de rolagem horizontal (posição real da janela)
        run {
            val trackTop = baseTotal - dp(2.5f)
            val trackBot = baseTotal - dp(0.5f)
            val trackLeft = padLeft
            val trackRight = right
            val total = closes.size.coerceAtLeast(1)
            val vis = (fim - inicio).coerceAtLeast(1)
            val maxOffset = (total - vis).coerceAtLeast(0).toFloat()
            val offsetClamped = offsetXCandles.coerceIn(0f, maxOffset)
            val visibleRatio = (vis.toFloat() / (total.toFloat() + (vis * 0.7f))).coerceIn(0.08f, 1f)
            val trackW = (trackRight - trackLeft).coerceAtLeast(1f)
            val thumbW = (trackW * visibleRatio).coerceAtLeast(dp(28f))
            val progress = if (maxOffset > 0f) 1f - (offsetClamped / maxOffset) else 1f
            val thumbLeft = trackLeft + ((trackW - thumbW) * progress).coerceIn(0f, (trackW - thumbW).coerceAtLeast(0f))
            val bg = scrollBgPaint.apply { color = Color.argb(90, 148, 163, 184) }
            val fg = scrollFgPaint.apply { color = if (seguirAoVivoSempre || offsetXCandles <= 0f) Color.parseColor("#00E5FF") else Color.parseColor("#94A3B8") }
            rectTmp.set(trackLeft, trackTop, trackRight, trackBot)
            canvas.drawRoundRect(rectTmp, dp(2f), dp(2f), bg)
            rectTmp.set(thumbLeft, trackTop, thumbLeft + thumbW, trackBot)
            canvas.drawRoundRect(rectTmp, dp(2f), dp(2f), fg)
        }

        // Bolhas de absorção sobre as velas (volume >= 1.8x a média 20).
        // VOL/RSI/MACD em si são desenhados nas faixas próprias pelo
        // ResizablePaneAndSubIndicatorEngine.desenharSubIndicadoresComCamadas.
        if (temVolume && slot >= dp(5f) && !modoTelaCheiaLimpa) {
            val maxVol = volumes.subList(inicioDados, fimDados).max().coerceAtLeast(1.0)
            val simboloTexto = symbol.uppercase()
            val ehParUsd = simboloTexto.endsWith("USD") || simboloTexto.endsWith("USDT")
            bubbleTxtPaint.textSize = sp(7f)
            canvas.save()
            canvas.clipRect(padLeft, topo, right, precoBottom)
            for (i in 0 until n) {
                val idx = inicio + i
                if (idx !in volumes.indices || idx !in closes.indices) continue
                val vol = volumes[idx]
                if (vol <= 0.0) continue
                val iniM = max(0, idx - 19)
                var soma = 0.0
                for (j in iniM..idx) if (j in volumes.indices) soma += volumes[j]
                val media = soma / (idx - iniM + 1)
                if (media <= 0.0 || vol < media * 1.8) continue
                val xB = xOfIdx(idx)
                val yB = yOf(closes[idx]).toFloat()
                val raio = (kotlin.math.sqrt(vol / maxVol) * dp(12f).toDouble()).toFloat().coerceIn(dp(5f), dp(13f))
                val altaB = closes[idx] >= opens[idx]
                bubblePaint.color = if (altaB) Color.argb(85, 0, 230, 118) else Color.argb(85, 255, 23, 68)
                canvas.drawCircle(xB, yB, raio, bubblePaint)
                val textoBolha = if (ehParUsd) "\$" + fmtVolume(vol * closes[idx]) else fmtVolume(vol)
                val baseBolha = yB - (bubbleTxtPaint.descent() + bubbleTxtPaint.ascent()) / 2f
                canvas.drawText(textoBolha, xB, baseBolha, bubbleTxtPaint)
            }
            canvas.restore()
        }

        // Clip estrito: velas/pavios nunca invadem cabeçalho nem subgráficos no pan/zoom.
        canvas.save()
        canvas.clipRect(padLeft, topo, right, precoBottom)

        // ---------------- Candles / Formatos TradingView ----------------
        val formatoTv = try { com.seuprojeto.copilot.ui.design.TradingViewProFeaturesEngine.formatoAtual } catch (_: Exception) { com.seuprojeto.copilot.ui.design.FormatoGraficoTv.CANDLES }
        if (formatoTv == com.seuprojeto.copilot.ui.design.FormatoGraficoTv.AREA_LINHA) {
            areaPath.reset(); areaFillPath.reset()
            var primeiroX = -1f; var ultimoX = -1f
            for (i in 0 until n) {
                val idx = inicio + i
                if (idx !in closes.indices) continue
                val x = xOfIdx(idx)
                val y = yOf(closes[idx]).toFloat()
                if (primeiroX < 0f) {
                    primeiroX = x; areaPath.moveTo(x, y); areaFillPath.moveTo(x, precoBottom); areaFillPath.lineTo(x, y)
                } else { areaPath.lineTo(x, y); areaFillPath.lineTo(x, y) }
                ultimoX = x
            }
            if (primeiroX >= 0f && ultimoX > primeiroX) {
                areaFillPath.lineTo(ultimoX, precoBottom); areaFillPath.close()
                areaFillPaint.shader = android.graphics.LinearGradient(0f, topo, 0f, precoBottom, Color.argb(80,0,229,255), Color.TRANSPARENT, android.graphics.Shader.TileMode.CLAMP)
                canvas.drawPath(areaFillPath, areaFillPaint)
                areaFillPaint.shader = null
                canvas.drawPath(areaPath, areaLinePaint)
            }
        } else {
            for (i in 0 until n) {
                val idx = inicio + i
                if (idx !in closes.indices) continue
                val x = xOfIdx(idx)
                // Zero-GC: vela fora da área visível nem pavio nem corpo desenha (zoom-out amplo).
                if (x + corpoW < padLeft || x - corpoW > right) continue
                val yo = yOf(opens[idx]); val yc = yOf(closes[idx])
                val yh = yOf(highs[idx]); val yl = yOf(lows[idx])
                val alta = closes[idx] >= opens[idx]
                val pCor = if (alta) pavioAlta else pavioBaixa
                canvas.drawLine(x, yh.toFloat(), x, yl.toFloat(), pCor)
                if (formatoTv == com.seuprojeto.copilot.ui.design.FormatoGraficoTv.BARRAS_OHLC) {
                    canvas.drawLine(x - corpoW / 2f, yo.toFloat(), x, yo.toFloat(), pCor)
                    canvas.drawLine(x, yc.toFloat(), x + corpoW / 2f, yc.toFloat(), pCor)
                } else {
                    val tt = min(yo, yc); val bb = max(yo, yc)
                    canvas.drawRect(x - corpoW / 2f, tt.toFloat(), x + corpoW / 2f, tt.toFloat() + max(dp(1f), (bb - tt).toFloat()), if (alta) altaPaint else baixaPaint)
                }
            }
        }
        canvas.restore()

        // EMAs desenhadas pelo ChartProAnalyticsOverlay (fonte única) para evitar duplicação/persistência.

                // ---------------- Compare overlay ----------------
        try {
            val cmp = com.seuprojeto.copilot.ui.design.TradingViewProFeaturesEngine.serieComparadaNormalizada
            if (cmp.isNotEmpty()) {
                mediaPath.reset(); var iniCmp=false
                for (i in 0 until n) {
                    val idxC = inicio + i
                    if (idxC !in cmp.indices) continue
                    val x = xOfIdx(idxC)
                    val y = yOf(cmp[idxC]).toFloat()
                    if (!iniCmp) { mediaPath.moveTo(x,y); iniCmp=true } else mediaPath.lineTo(x,y)
                }
                if (iniCmp) canvas.drawPath(mediaPath, comparePaint)
            }
        } catch (_: Exception) {}

// ---------------- Linha do último preço + etiqueta viva ----------------
        val ultPreco = closes[fimDados - 1]
        val ultAlta = ultPreco >= opens[fimDados - 1]
        val yUlt = yOf(ultPreco).toFloat()
        // Etiqueta viva nunca encosta na borda/timeframe: mantém 10dp de respiro.
        val yTag = yUlt.coerceIn(topo + dp(10f), precoBottom - dp(10f))
        linhaPrecoPaint.color = if (ultAlta) Color.parseColor("#00E676") else Color.parseColor("#FF1744")
        canvas.drawLine(padLeft, yUlt, right, yUlt, linhaPrecoPaint)
        tagBgPaint.color = if (ultAlta) Color.parseColor("#00C853") else Color.parseColor("#FF1744")
        rectTmp.set(w - axisW + dp(1f), yTag - dp(9f), w - dp(2f), yTag + dp(9f))
        canvas.drawRoundRect(rectTmp, dp(4f), dp(4f), tagBgPaint)
        tagTextPaint.textSize = sp(9.5f)
        canvas.drawText(fmtPrice(ultPreco), w - axisW / 2f - dp(1f), yTag + dp(3.2f), tagTextPaint)
        // Relógio em ms sob o badge, dentro da coluna do eixo (nunca sobre os rótulos da escala,
        // que já pulam a faixa yTag-18dp..yTag+26dp). Perto da borda inferior, vai para cima do badge.
        if (com.seuprojeto.copilot.ui.design.ChartInteractiveOrderLinesEngine.mostrarCountdownVela) run {
            val hh = fmtClock.format(Date())
            val clockH = dp(12f)
            var clockTop = yTag + dp(10f)
            if (clockTop + clockH > precoBottom - dp(2f)) clockTop = yTag - dp(10f) - clockH
            clockTop = clockTop.coerceAtLeast(topo)
            clockBgPaint.color = if (isLightAxis) Color.parseColor("#E2E8F0") else Color.parseColor("#0F172A")
            clockPaint.color = if (isLightAxis) Color.parseColor("#0F172A") else Color.parseColor("#E2E8F0")
            rectTmp.set(w - axisW + dp(2f), clockTop, w - dp(2f), clockTop + clockH)
            canvas.drawRoundRect(rectTmp, dp(2f), dp(2f), clockBgPaint)
            val baselineClock = rectTmp.centerY() - (clockPaint.descent() + clockPaint.ascent()) / 2f
            canvas.drawText(hh, w - dp(5f), baselineClock, clockPaint)
        }


        // ---------------- Crosshair livre (estilo TradingView, não preso aos candles) ----------------
        // Overlay analítico Pro (EMA/Fibo/MaxMin/HUD)
        try {
            val pontosOverlay = ArrayList<com.seuprojeto.copilot.ui.design.CandleOhlcPonto>(fimDados - inicioDados)
            for (idx in inicioDados until fimDados) {
                pontosOverlay.add(
                    com.seuprojeto.copilot.ui.design.CandleOhlcPonto(
                        open = opens[idx].toFloat(),
                        high = highs[idx].toFloat(),
                        low = lows[idx].toFloat(),
                        close = closes[idx].toFloat(),
                        labelTempo = if (idx in times.indices && times[idx] > 0L) labelTempo(times[idx]) else ""
                    )
                )
            }
            val toqueOverlayX: Float? = null
            val toqueOverlayY: Float? = null
            canvas.save()
            canvas.clipRect(padLeft, topo, right, precoBottom)
            canvas.translate(0f, topo)
            val maxMinAntes = com.seuprojeto.copilot.ui.design.ChartProAnalyticsOverlay.mostrarMaxMinSessao
            // MAX/MIN da sessão: só na tela cheia Live (no embutido compacto colide com badges/EMA).
            com.seuprojeto.copilot.ui.design.ChartProAnalyticsOverlay.mostrarMaxMinSessao =
                !modoTelaCheiaLimpa && height.toFloat() > dp(500f)
            val periodosEmaCfg = com.seuprojeto.copilot.ui.design.MexcIndicatorsProModalBuilder.periodosEma(context)
            val paramsBollCfg = com.seuprojeto.copilot.ui.design.MexcIndicatorsProModalBuilder.parametrosBoll(context)
            com.seuprojeto.copilot.ui.design.ChartProAnalyticsOverlay.desenharAnaliseAvancada(
                canvas = canvas,
                candles = pontosOverlay,
                larguraCandles = right,
                alturaGrafico = precoH,
                minPreco = lastMinVal.toFloat(),
                maxPreco = lastMaxVal.toFloat(),
                passoX = slot,
                offsetX = xOfIdx(inicioDados),
                toqueX = toqueOverlayX,
                toqueY = toqueOverlayY,
                isLight = isLightAxis,
                incluirSubIndicadores = false,
                emaRapida = periodosEmaCfg[0],
                emaMedia = periodosEmaCfg[1],
                emaLonga = periodosEmaCfg[2],
                bbPeriodo = paramsBollCfg.first,
                bbDesvio = paramsBollCfg.second
            )
            com.seuprojeto.copilot.ui.design.ChartProAnalyticsOverlay.mostrarMaxMinSessao = maxMinAntes
            com.seuprojeto.copilot.ui.design.IndicatorScriptEngine.desenharScriptsNoCanvas(
                canvas = canvas,
                candles = pontosOverlay,
                larguraCandles = right,
                alturaGrafico = precoH,
                minPreco = lastMinVal.toFloat(),
                maxPreco = lastMaxVal.toFloat(),
                passoX = slot,
                offsetX = xOfIdx(inicioDados),
                pularUnificados = true   // EMA/SMA/BB/HLine ja vao no ChartRealScriptEngine
            )
            canvas.restore()

            // Scripts reais (/script, EMA/SMA/BB/HLINE) desenhados sobre a area de preco
            com.seuprojeto.copilot.ui.design.ChartRealScriptEngine.renderizarScriptsSobreCandles(
                context = context,
                canvas = canvas,
                closes = closes,
                startIdx = inicio,
                endIdx = fimDados,
                minPreco = lastMinVal,
                maxPreco = lastMaxVal,
                left = padLeft,
                top = topo,
                right = right,
                bottom = precoBottom
            )

            // Cenário do mascote por cima de tudo (somente desenho; nenhuma ordem).
            setupMascoteAtivo?.let { setup ->
                runCatching {
                    desenharSetupMascote(
                        canvas = canvas,
                        setup = setup,
                        precoParaY = { v -> yOf(v) },
                        xDoIndice = { idx -> xOfIdx(idx) },
                        ultimoIdx = (fimDados - 1).coerceAtLeast(0),
                        direita = right,
                        topo = topo,
                        base = precoBottom
                    )
                }
            }
        } catch (_: Exception) {}

        var idxFocoCross = -1
        // Crosshair isolado: qualquer erro aqui nunca apaga velas/estudos já desenhados.
        if (mostrarCrosshair && crosshairX.isFinite() && crosshairY.isFinite() && crosshairX >= padLeft && crosshairX <= right) runCatching {
            val cx = crosshairX.coerceIn(padLeft, right)
            val cy = crosshairY.coerceIn(topo, volumeBottom)
            canvas.drawLine(cx, topo, cx, volumeBottom, crosshairPaint)
            canvas.drawLine(padLeft, cy, right, cy, crosshairPaint)
            val precoCross = lastMaxVal - ((cy - lastTopo) / lastPrecoH.coerceAtLeast(1f)) * (lastMaxVal - lastMinVal)
            tagBgPaint.color = Color.parseColor("#334155")
            rectTmp.set(w - axisW + dp(1f), cy - dp(9f), w - dp(2f), cy + dp(9f))
            canvas.drawRoundRect(rectTmp, dp(4f), dp(4f), tagBgPaint)
            canvas.drawText(fmtPrice(precoCross), w - axisW / 2f - dp(1f), cy + dp(3.2f), tagTextPaint)

            val rel = ((cx - padLeft) / slot).toInt().coerceIn(0, (n - 1).coerceAtLeast(0))
            val idxCand = inicio + rel
            if (idxCand in times.indices && times[idxCand] > 0L) {
                idxFocoCross = idxCand.coerceIn(inicio, (fimDados - 1).coerceAtLeast(inicio))
                val label = if (intraday) fmtDataHoraIntra.format(Date(times[idxCand]))
                else fmtDataHora.format(Date(times[idxCand]))
                val tw = timePaint.measureText(label) + dp(12f)
                tagBgPaint.color = Color.parseColor("#334155")
                rectTmp.set(cx - tw / 2f, baseTotal - timeAxisH + dp(1f), cx + tw / 2f, baseTotal - dp(1f))
                canvas.drawRoundRect(rectTmp, dp(4f), dp(4f), tagBgPaint)
                canvas.drawText(label, cx, baseTotal - dp(5.5f), crosshairTimePaint)
            } else if (idxCand in closes.indices) {
                idxFocoCross = idxCand.coerceIn(inicio, (fimDados - 1).coerceAtLeast(inicio))
            }
        }

        // ---------------- Cabeçalho operacional ----------------
        try {
            com.seuprojeto.copilot.ui.design.ChartScriptAndDrawingEngine.desenharSobreGrafico(
                canvas = canvas,
                visiveisCount = n,
                indiceInicialVisivel = inicio,
                precoParaY = { yOf(it).toFloat() },
                stepX = slot,
                larguraAreaGrafico = right,
                paintTexto = smallPaint
            )
        } catch (_: Exception) {}

        // Ferramentas interativas de estudo (Mira, Tendencia, Linha, Caixa, Fibo)
        try {
            // Alinha o motor de estudos à câmera sub-pixel: mesmos slots dos candles.
            val slotEng = chartW / visibleCount.coerceAtLeast(1).toFloat()
            val leftEng = xOfIdx(inicio) - slotEng / 2f
            val rightEng = leftEng + chartW
            com.seuprojeto.copilot.ui.design.ChartInteractiveDrawingToolsEngine.desenharEstudosNoCanvas(
                canvas = canvas,
                simbolo = symbol.ifBlank { "ATIVO" },
                startIdx = inicio,
                endIdx = inicio + visibleCount.coerceAtLeast(1),
                minPreco = lastMinVal,
                maxPreco = lastMaxVal,
                opens = opens,
                highs = highs,
                lows = lows,
                closes = closes,
                left = leftEng,
                top = topo,
                right = rightEng,
                bottom = precoBottom,
                volumes = volumes
            )
        } catch (_: Exception) {}

        // Linhas interativas de Posição Aberta + TP / SL arrastáveis (estilo MEXC / MT5)
        try {
            com.seuprojeto.copilot.ui.design.ChartInteractiveOrderLinesEngine.desenharOrdensNoGrafico(
                canvas = canvas,
                simbolo = symbol.ifBlank { "ATIVO" },
                minPreco = lastMinVal,
                maxPreco = lastMaxVal,
                left = padLeft,
                top = topo,
                right = right,
                bottom = precoBottom,
                axisRight = w
            )
        } catch (_: Exception) {}

        // Calor: removido do miolo do grafico (sem VPVR/bandas sobre as velas).
        // A unica camada termica e a barra lateral direita (desenharCalorNaBarraLateral).

        // Liquidações ao vivo (Radar Binance Futures) desenhadas no preço exato.
        // Respeita o toggle LIQUIDACOES (modal/chips) e a flag exibirMarcasNoGrafico do Radar.
        try {
            if (!modoTelaCheiaLimpa && liquidacoesExibicaoAtiva()) {
                com.seuprojeto.copilot.automation.engine.RealtimeLiquidationRadarEngine
                    .desenharMarcasLiquidacaoNoGrafico(
                        canvas, symbol, lastMinVal, lastMaxVal, padLeft, topo, right, precoBottom
                    )
            }
        } catch (_: Exception) {}

        // Terminal institucional: heatmap DOM/liquidez + sinais estruturais + supply/demand.
        // Conteúdo permanece visível durante arrasto/pinch/fling; emGestoToque não oculta indicadores.
        try {
            val candlesJanela = ArrayList<FloatArray>((fimDados - inicio).coerceAtLeast(0))
            var ci = inicio
            var primeiroReal = inicio
            var encontrouCandleReal = false
            while (ci < fimDados) {
                if (ci in opens.indices && ci in highs.indices && ci in lows.indices && ci in closes.indices) {
                    if (!encontrouCandleReal) {
                        primeiroReal = ci
                        encontrouCandleReal = true
                    }
                    candlesJanela.add(
                        floatArrayOf(
                            opens[ci].toFloat(),
                            highs[ci].toFloat(),
                            lows[ci].toFloat(),
                            closes[ci].toFloat()
                        )
                    )
                }
                ci++
            }
            if (!modoTelaCheiaLimpa && candlesJanela.isNotEmpty()) {
                val xInicioCandles = xOfIdx(primeiroReal)
                // Heatmap de bandas sobre as velas removido: o calor vive so na barra lateral.
                com.seuprojeto.copilot.automation.engine.MarketIntelligenceDashboardEngine
                    .desenharDashboardNoCanvas(
                        context = context,
                        canvas = canvas,
                        simbolo = symbol,
                        candles = candlesJanela,
                        minPreco = lastMinVal,
                        maxPreco = lastMaxVal,
                        left = padLeft,
                        top = topo,
                        right = right,
                        bottom = precoBottom,
                        onAlertaVoz = { mensagem ->
                            if (com.seuprojeto.copilot.CopilotSettings.vozAtiva) {
                                runCatching { com.seuprojeto.copilot.MascotOverlayService.instance?.falar(mensagem) }
                            }
                        },
                        passoX = slot,
                        xInicioCandles = xInicioCandles,
                        incluirHeatmap = false
                    )
            }
        } catch (_: Exception) {}

        // Sub-indicadores (VOL / RSI / MACD) nas faixas arrastáveis, com camadas
        // de cor + barra térmica/momentum no rodapé, seguidos das divisórias.
        try {
            val subs = buildList {
                if (temVolume) add("VOL")
                if (rsiAtivo) add("RSI")
                if (macdAtivo) add("MACD")
            }
            if (subs.isNotEmpty()) {
                val faixas = com.seuprojeto.copilot.ui.design.ResizablePaneAndSubIndicatorEngine.calcularFaixasSubIndicadores(
                    context, subs, precoBottom, baseTotal - timeAxisH
                )
                com.seuprojeto.copilot.ui.design.ResizablePaneAndSubIndicatorEngine.desenharSubIndicadoresComCamadas(
                    context = context,
                    canvas = canvas,
                    faixasSub = faixas,
                    opens = opens,
                    closes = closes,
                    volumes = volumes,
                    inicio = inicio,
                    fimJanela = fim,
                    left = padLeft,
                    right = right,
                    isLight = isLightAxis
                )
                com.seuprojeto.copilot.ui.design.ResizablePaneAndSubIndicatorEngine.desenharDivisoresArrastaveis(
                    canvas, faixas, padLeft, right, isLightAxis
                )
            }
        } catch (_: Exception) {}

        // Lupa de precisão enquanto arrasta uma alça de estudo
        try {
            if (com.seuprojeto.copilot.ui.design.ChartInteractiveDrawingToolsEngine.arrastandoEstudo) {
                val addon = com.seuprojeto.copilot.ui.design.ProTradingChartAddons2026
                val precoToque = lastMaxVal - ((com.seuprojeto.copilot.ui.design.ChartInteractiveDrawingToolsEngine.ultimoToqueY - topo) / lastPrecoH.coerceAtLeast(1f)) * (lastMaxVal - lastMinVal)
                addon.desenharLupaPrecisaoToque(
                    canvas,
                    com.seuprojeto.copilot.ui.design.ChartInteractiveDrawingToolsEngine.ultimoToqueX,
                    com.seuprojeto.copilot.ui.design.ChartInteractiveDrawingToolsEngine.ultimoToqueY,
                    precoToque, isLightAxis, padLeft, topo, right
                )
            }
        } catch (_: Exception) {}

        val foco = if (idxFocoCross >= 0) idxFocoCross else fimDados - 1
        val corAlta = closes[foco] >= opens[foco]
        if (modoCabecalhoCompactoXm) {
            // Cabeçalho interno suprimido na tela cheia XM (headerH=4dp): a barra superior única
            // do workspace já mostra símbolo/TF/controles — nada de faixa duplicada sobre as velas.
            val penultC = if (foco > 0) closes[foco - 1] else closes[foco]
            val varPctC = if (penultC > 0) (closes[foco] - penultC) / penultC * 100.0 else 0.0
            val tituloLinha = buildString {
                append(symbol)
                if (rotuloTf.isNotBlank()) append(" · ").append(rotuloTf)
                append("   Abr ").append(fmtPrice(opens[foco]))
                append("  Máx ").append(fmtPrice(highs[foco]))
                append("  Mín ").append(fmtPrice(lows[foco]))
                append("  Fch ").append(fmtPrice(closes[foco]))
                append(String.format(Locale.US, " (%+.2f%%)", varPctC))
            }
            val tamOrigOhlc = ohlcPaint.textSize
            ohlcPaint.textSize = sp(8.5f)
            val largMax = (right - padLeft).coerceAtLeast(dp(40f))
            val largTxt = ohlcPaint.measureText(tituloLinha)
            if (largTxt > largMax && largTxt > 0f) {
                ohlcPaint.textSize = (ohlcPaint.textSize * (largMax / largTxt)).coerceAtLeast(sp(5f))
            }
            ohlcPaint.color = if (corAlta) Color.parseColor("#00E676") else Color.parseColor("#FF5252")
            if (headerH > dp(10f)) canvas.drawText(tituloLinha, padLeft, dp(16f), ohlcPaint)
            ohlcPaint.textSize = tamOrigOhlc
        } else {
        // Título no padrão do dashboard de referência ("BTC/USD 1 HOUR TIME FRAME");
        // em largura curta volta ao formato compacto para não colidir com a fonte à direita.
        val simboloRef = run {
            val s = symbol.trim()
            val sufixos = listOf("USD", "EUR", "GBP", "JPY", "BRL")
            val suf = sufixos.firstOrNull { s.endsWith(it) && !s.endsWith("USDT") && !s.endsWith("USDC") }
            if (suf != null && s.length > suf.length + 1 && !s.contains("/")) {
                s.dropLast(suf.length) + "/" + suf
            } else {
                s
            }
        }
        val tfRef = when (rotuloTf.trim().lowercase()) {
            "1m" -> "1 MINUTE TIME FRAME"
            "3m" -> "3 MINUTES TIME FRAME"
            "5m" -> "5 MINUTES TIME FRAME"
            "10m" -> "10 MINUTES TIME FRAME"
            "15m" -> "15 MINUTES TIME FRAME"
            "30m" -> "30 MINUTES TIME FRAME"
            "1h", "60m" -> "1 HOUR TIME FRAME"
            "2h" -> "2 HOURS TIME FRAME"
            "4h" -> "4 HOURS TIME FRAME"
            "12h" -> "12 HOURS TIME FRAME"
            "1d" -> "1 DAY TIME FRAME"
            "1w" -> "1 WEEK TIME FRAME"
            "1mo", "mn" -> "1 MONTH TIME FRAME"
            else -> ""
        }
        val tituloRef = when {
            rotuloTf.isBlank() -> simboloRef
            tfRef.isNotBlank() -> "$simboloRef $tfRef"
            else -> "$simboloRef · $rotuloTf"
        }
        val tituloFinal = if (textPaint.measureText(tituloRef) > right * 0.62f) {
            if (rotuloTf.isBlank()) symbol else "$symbol · $rotuloTf"
        } else {
            tituloRef
        }
        canvas.drawText(tituloFinal, padLeft, dp(17f), textPaint)
        if (fonte.isNotBlank()) {
            canvas.drawText(fonte, right, dp(16f), footerPaint.apply { textAlign = Paint.Align.RIGHT })
        }

        valuePaint.color = if (corAlta) Color.parseColor("#00E676") else Color.parseColor("#FF1744")
        canvas.drawText(fmtPrice(closes[foco]), padLeft, dp(41f), valuePaint)

        val penult = if (foco > 0) closes[foco - 1] else closes[foco]
        val varPct = if (penult > 0) (closes[foco] - penult) / penult * 100.0 else 0.0
        val deltaAbs = closes[foco] - penult
        changePaint.color = if (varPct >= 0) Color.parseColor("#00E676") else Color.parseColor("#FF1744")
        val precoW = valuePaint.measureText(fmtPrice(closes[foco]))
        // Estilo do dashboard de referência: "+1.02% (+483.93)" — % e absoluto da mesma base (candle anterior).
        val changeTxt = (if (varPct >= 0) "▲ +" else "▼ ") + "%.2f%%".format(varPct) +
            " (" + (if (deltaAbs >= 0) "+" else "") + fmtPrice(deltaAbs) + ")"
        val changeX = padLeft + precoW + dp(8f)
        // A variação termina antes dos chips ○ LIVRE/AUTO (112dp reservados à direita).
        val larguraUtilChange = (right - dp(112f) - changeX).coerceAtLeast(dp(28f))
        var changeTxtFinal = changeTxt
        if (changePaint.measureText(changeTxtFinal) > larguraUtilChange) {
            changeTxtFinal = (if (varPct >= 0) "▲ +" else "▼ ") + "%.2f%%".format(varPct)
        }
        while (changeTxtFinal.length > 4 && changePaint.measureText(changeTxtFinal) > larguraUtilChange) {
            changeTxtFinal = changeTxtFinal.dropLast(1)
        }
        canvas.drawText(changeTxtFinal, changeX, dp(40f), changePaint)

        // OHLC do candle em foco (monoespaçado, sem colisão com o eixo)
        val ohlc = "O ${fmtPrice(opens[foco])}  H ${fmtPrice(highs[foco])}  L ${fmtPrice(lows[foco])}  C ${fmtPrice(closes[foco])}"
        canvas.drawText(ohlc, padLeft, dp(55f), ohlcPaint)
        } // fim else cabeçalho completo (3 linhas)

        // ---------------- Árvore Dobrável de Indicadores (estilo MEXC: ▾ EMA / ▾ VOL) ----------------
        run {
            val yBaseArvore = topo + dp(6f)
            val xArvore = padLeft + dp(2f)
            val corSeta = if (isLightAxis) Color.parseColor("#475569") else Color.parseColor("#94A3B8")
            val seta = if (legendaArvoreExpandida) "▾" else "▸"

            val ema9On = runCatching { com.seuprojeto.copilot.ui.design.TradingViewProWorkspaceEngine.isIndicadorAtivo("EMA_9") }.getOrDefault(false)
            val ema21On = runCatching { com.seuprojeto.copilot.ui.design.TradingViewProWorkspaceEngine.isIndicadorAtivo("EMA_21") }.getOrDefault(false)
            val ema200On = runCatching { com.seuprojeto.copilot.ui.design.TradingViewProWorkspaceEngine.isIndicadorAtivo("EMA_200") }.getOrDefault(false)
            val temEma = ema9On || ema21On || ema200On

            if (temEma || temVolume || rsiAtivo || macdAtivo) {
                val tipoOrigSmall = smallPaint.typeface
                val tamOrigSmall = smallPaint.textSize
                val corOrigSmall = smallPaint.color
                smallPaint.textSize = sp(8.2f)
                smallPaint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                var yLinha = yBaseArvore + dp(9f)
                var maxLargArvore = dp(90f)
                val larguraArvoreMax = (right - axisW - xArvore - dp(6f)).coerceAtLeast(dp(60f))
                fun desenharLinhaArvore(txt: String, cor: Int) {
                    smallPaint.color = cor
                    val original = smallPaint.textSize
                    val medida = smallPaint.measureText(txt)
                    if (medida > larguraArvoreMax && medida > 0f) {
                        smallPaint.textSize = (original * (larguraArvoreMax / medida)).coerceAtLeast(sp(5.4f))
                    }
                    canvas.drawText(txt, xArvore, yLinha, smallPaint)
                    maxLargArvore = max(maxLargArvore, smallPaint.measureText(txt) + dp(12f))
                    smallPaint.textSize = original
                }

                if (!legendaArvoreExpandida) {
                    val resumo = buildString {
                        append(seta).append(" ")
                        if (temEma) append("EMA ")
                        if (temVolume) append("VOL ")
                        if (rsiAtivo) append("RSI ")
                        if (macdAtivo) append("MACD")
                    }.trim()
                    smallPaint.color = corSeta
                    canvas.drawText(resumo, xArvore, yLinha, smallPaint)
                    maxLargArvore = max(maxLargArvore, smallPaint.measureText(resumo) + dp(12f))
                    legendaArvoreRect.set(xArvore - dp(4f), yBaseArvore, xArvore + maxLargArvore, yLinha + dp(6f))
                } else {
                    if (temEma) {
                        val perEma = com.seuprojeto.copilot.ui.design.MexcIndicatorsProModalBuilder.periodosEma(context)
                        val e9 = if (ema9On) emaCached(perEma[0]).getOrElse(foco) { closes[foco] } else null
                        val e21 = if (ema21On) emaCached(perEma[1]).getOrElse(foco) { closes[foco] } else null
                        val e200 = if (ema200On) emaCached(perEma[2]).getOrElse(foco) { closes[foco] } else null
                        val txtEma = buildString {
                            append("$seta ")
                            if (e9 != null) append("EMA${perEma[0]}:${fmtPrice(e9)}  ")
                            if (e21 != null) append("EMA${perEma[1]}:${fmtPrice(e21)}  ")
                            if (e200 != null) append("EMA${perEma[2]}:${fmtPrice(e200)}")
                        }.trim()
                        smallPaint.color = if (isLightAxis) Color.parseColor("#B45309") else Color.parseColor("#FACC15")
                        desenharLinhaArvore(txtEma, if (isLightAxis) Color.parseColor("#B45309") else Color.parseColor("#FACC15"))
                        yLinha += dp(12f)
                    }
                    if (temVolume && volumes.isNotEmpty()) {
                        val vFoco = volumes.getOrElse(foco) { 0.0 }
                        fun mediaVol(p: Int): Double {
                            val ini = max(0, foco - p + 1)
                            var s = 0.0
                            for (k in ini..foco) s += volumes.getOrElse(k) { 0.0 }
                            return s / (foco - ini + 1).coerceAtLeast(1)
                        }
                        val txtVol = "$seta VOL:${fmtVolume(vFoco)}  MA20:${fmtVolume(mediaVol(20))}"
                        desenharLinhaArvore(txtVol, if (isLightAxis) Color.parseColor("#6D28D9") else Color.parseColor("#A855F7"))
                        yLinha += dp(6f)
                    }
                    legendaArvoreRect.set(xArvore - dp(4f), yBaseArvore, xArvore + maxLargArvore, yLinha)
                }
                smallPaint.typeface = tipoOrigSmall
                smallPaint.textSize = tamOrigSmall
                smallPaint.color = corOrigSmall
            } else {
                legendaArvoreRect.setEmpty()
            }
        }

        // ---------------- Legenda EMA do topo direito removida ----------------
        // Era duplicada: a árvore de indicadores (topo esquerdo) já mostra EMA9/EMA21
        // com valores, e esta segunda legenda colidia com a etiqueta de preço vivo.
        legendaEmaRect.setEmpty()
        if (!modoCabecalhoCompactoXm) {

        // ---------------- Chip AUTO da escala de preço (barra superior, longe do eixo) ----------------
        // Fica no cabeçalho à direita, antes da coluna de preço, para nunca
        // colidir com a etiqueta viva nem com os níveis do eixo direito.
        val rotuloAuto = "AUTO"
        val autoW = dp(40f)
        val autoH = dp(18f)
        autoRect.set(
            (right - autoW - dp(2f)).coerceAtLeast(padLeft),
            dp(24f),
            right - dp(2f),
            dp(24f) + autoH
        )
        tagBgPaint.color = Color.parseColor(if (precoAuto) "#0EA5E9" else "#1E293B")
        canvas.drawRoundRect(autoRect, dp(4f), dp(4f), tagBgPaint)
        canvas.drawText(
            rotuloAuto,
            autoRect.centerX(),
            autoRect.centerY() + dp(3.2f),
            chipCenterPaint.apply {
                color = if (precoAuto) Color.WHITE else Color.parseColor("#94A3B8")
                isFakeBoldText = true
                textSize = sp(8f)
            }
        )

        // (Símbolo ↕ removido: ficava encostado no chip ○ LIVRE e poluía o cabeçalho.)
        // ---------------- Chip "VIVO" (trava de acompanhamento automático) ----------------
        val vivoW = dp(56f)
        val vivoH = autoH
        aoVivoSempreRect.set(
            (autoRect.left - vivoW - dp(4f)).coerceAtLeast(padLeft),
            dp(24f),
            (autoRect.left - dp(4f)).coerceAtLeast(padLeft + vivoW),
            dp(24f) + vivoH
        )
        tagBgPaint.color = Color.parseColor(if (seguirAoVivoSempre) "#059669" else "#334155")
        canvas.drawRoundRect(aoVivoSempreRect, dp(4f), dp(4f), tagBgPaint)
        canvas.drawText(
            if (seguirAoVivoSempre) "● VIVO" else "○ LIVRE",
            aoVivoSempreRect.centerX(),
            aoVivoSempreRect.centerY() + dp(3.2f),
            chipCenterPaint.apply {
                color = Color.WHITE
                textAlign = Paint.Align.CENTER
                isFakeBoldText = true
                textSize = sp(8f)
            }
        )
        } // fim legenda EMA + chips (modo completo)

        // ---------------- Indicador do modo de desenho ativo ----------------
        val modoDesenhoAtivo = try {
            com.seuprojeto.copilot.ui.design.ChartScriptAndDrawingEngine.modoDesenho
        } catch (_: Exception) {
            com.seuprojeto.copilot.ui.design.ModoDesenhoChart.NAVEGAR
        }
        if (modoDesenhoAtivo != com.seuprojeto.copilot.ui.design.ModoDesenhoChart.NAVEGAR) {
            val rotuloModo = when (modoDesenhoAtivo) {
                com.seuprojeto.copilot.ui.design.ModoDesenhoChart.LINHA_TENDENCIA -> "✎ TENDÊNCIA"
                com.seuprojeto.copilot.ui.design.ModoDesenhoChart.LINHA_HORIZONTAL -> "✎ HORIZONTAL"
                com.seuprojeto.copilot.ui.design.ModoDesenhoChart.ORDEM_SLTP -> "✎ ORDEM SL/TP"
                else -> ""
            }
            if (rotuloModo.isNotBlank()) {
                val twM = smallPaint.measureText(rotuloModo) + dp(14f)
                val baseM = baseTotal - timeAxisH - dp(4f)
                rectTmp.set(padLeft + dp(4f), baseM - dp(16f), padLeft + dp(4f) + twM, baseM)
                tagBgPaint.color = Color.parseColor("#7C3AED")
                canvas.drawRoundRect(rectTmp, dp(5f), dp(5f), tagBgPaint)
                canvas.drawText(rotuloModo, rectTmp.left + dp(7f), baseM - dp(5f), chipCenterPaint.apply {
                    color = Color.WHITE; isFakeBoldText = true; textAlign = Paint.Align.LEFT
                })
            }
        }

        // ---------------- Botão "◀ AO VIVO" (canto inferior direito) ----------------
        if (offsetXCandles != -8f) {
            val label = "◀ AO VIVO"
            val tw = smallPaint.measureText(label) + dp(14f)
            val base = baseTotal - timeAxisH - dp(4f)
            aoVivoRect.set(right - tw, base - dp(16f), right, base)
            tagBgPaint.color = Color.parseColor("#1D4ED8")
            canvas.drawRoundRect(aoVivoRect, dp(5f), dp(5f), tagBgPaint)
            canvas.drawText(label, aoVivoRect.left + dp(7f), base - dp(5f), chipCenterPaint.apply {
                color = Color.WHITE; isFakeBoldText = true; textAlign = Paint.Align.LEFT
            })
        } else {
            aoVivoRect.setEmpty()
        }
    }

    /** Liga/desliga o acompanhamento automático da borda ao vivo. */
    fun definirSeguirAoVivoSempre(ligado: Boolean) {
        seguirAoVivoSempre = ligado
        if (ligado) irAoVivo() else invalidate()
    }

    fun estaSeguindoAoVivoSempre(): Boolean = seguirAoVivoSempre

    /** Reposiciona para o último candle e trava a câmera no ao vivo. */
    fun irAoVivo() {
        pararFling()
        seguirAoVivoSempre = true
        offsetXCandles = -8f
        usuarioNavegandoPassado = false
        precoAuto = true
        mostrarCrosshair = false
        invalidate()
    }

    companion object {
        @Volatile
        private var instanciaVisivel: java.lang.ref.WeakReference<MiniChartView>? = null

        /** Ação real disparada pelo Terminal: mostra a cruz no centro do gráfico aberto. */
        fun mostrarCruzNoCentro(): Boolean {
            val vista = instanciaVisivel?.get() ?: return false
            if (vista.width <= 0 || vista.height <= 0) return false
            vista.mostrarCrosshair = true
            vista.crosshairX = (vista.padLeft + (vista.width - vista.axisW).toFloat()) / 2f
            vista.crosshairY = (vista.lastTopo + (vista.height - vista.dp(22f)).toFloat()) / 2f
            vista.invalidate()
            return true
        }
    }
}
