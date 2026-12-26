package com.seuprojeto.copilot.ui.design

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

object ResizablePaneAndSubIndicatorEngine {

    private const val PREFS = "copilot_resizable_layout_v1"
    private const val HANDLE_TAG_PREFIX = "resizable_handle:"

    private fun dp(context: Context, v: Int): Int = (v * context.resources.displayMetrics.density).toInt()
    private fun dpf(context: Context, v: Float): Float = v * context.resources.displayMetrics.density

    fun obterAlturaDpSalva(context: Context, chave: String, padraoDp: Int): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("altura_dp_$chave", padraoDp)

    fun salvarAlturaDp(context: Context, chave: String, alturaDp: Int, minDp: Int, maxDp: Int) {
        val clamped = alturaDp.coerceIn(minDp, maxDp)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("altura_dp_$chave", clamped).apply()
    }

    fun obterProporcaoSubIndicadores(context: Context): Float =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getFloat("sub_indicadores_ratio", 0.26f).coerceIn(0.15f, 0.50f)

    fun salvarProporcaoSubIndicadores(context: Context, ratio: Float) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putFloat("sub_indicadores_ratio", ratio.coerceIn(0.15f, 0.50f)).apply()
    }

    // ---- Multi-Pane: pesos individuais VOL / RSI / MACD e divisórias arrastáveis ----
    private var divisorArrastandoId: String? = null
    private var dragStartYLocal: Float = 0f
    private var ratioInicialDrag: Float = 0.28f
    private var pesoAInicial: Float = 1f
    private var pesoBInicial: Float = 1f

    private val paintDivisor = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val paintPilula = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    // ---- Paints/Paths Zero-GC das camadas de cor e barras inferiores (VOL / RSI / MACD) ----
    private val paintSubZona = Paint().apply { style = Paint.Style.FILL }
    private val paintSubGradiente = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val paintSubBarraBase = Paint().apply { style = Paint.Style.FILL }
    private val paintSubBarraBorda = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.2f }
    private val paintSubLinha = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val paintSubGuia = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f
        pathEffect = DashPathEffect(floatArrayOf(6f, 6f), 0f)
    }
    private val paintSubLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    private val pathLinha1 = Path()
    private val pathLinha2 = Path()
    private val pathArea = Path()
    private val rectTmpSub = RectF()

    // Cache de RSI/MACD por chave dos closes: zeros GC de recálculo por frame no onDraw.
    private var cacheIndChave: String = ""
    private var cacheRsi14: DoubleArray = DoubleArray(0)
    private var cacheMacdPar: Pair<DoubleArray, DoubleArray> = Pair(DoubleArray(0), DoubleArray(0))

    fun obterPesoIndicador(context: Context, id: String): Float =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getFloat("peso_ind_${id.uppercase()}", 1.0f).coerceIn(0.35f, 3.0f)

    fun salvarPesoIndicador(context: Context, id: String, peso: Float) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putFloat("peso_ind_${id.uppercase()}", peso.coerceIn(0.35f, 3.0f)).apply()
    }

    fun calcularFaixasSubIndicadores(
        context: Context,
        ativosIds: List<String>,
        yTopoSubBloco: Float,
        yFundoSubBloco: Float
    ): List<Triple<String, Float, Float>> {
        if (ativosIds.isEmpty() || yFundoSubBloco <= yTopoSubBloco) return emptyList()
        val altura = yFundoSubBloco - yTopoSubBloco
        val pesos = ativosIds.map { obterPesoIndicador(context, it) }
        val soma = pesos.sum().coerceAtLeast(0.1f)
        val out = mutableListOf<Triple<String, Float, Float>>()
        var y = yTopoSubBloco
        for (i in ativosIds.indices) {
            val yFim = if (i == ativosIds.lastIndex) yFundoSubBloco else y + (pesos[i] / soma) * altura
            out.add(Triple(ativosIds[i], y, yFim))
            y = yFim
        }
        return out
    }

    fun processarArrasteDivisorInterno(
        context: Context,
        event: MotionEvent,
        ativosIds: List<String>,
        chartTop: Float,
        subTopo: Float,
        subFundo: Float,
        onAtualizarCanvas: () -> Unit
    ): Boolean {
        if (ativosIds.isEmpty() || subFundo <= subTopo) return false
        val alturaGrafico = (subFundo - chartTop).coerceAtLeast(1f)
        val alturaSub = (subFundo - subTopo).coerceAtLeast(1f)
        val faixas = calcularFaixasSubIndicadores(context, ativosIds, subTopo, subFundo)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // Divisoria principal: exatamente onde e desenhada (fim das velas).
                if (abs(event.y - subTopo) <= 16f) {
                    divisorArrastandoId = "MAIN_SUB"; dragStartYLocal = event.y
                    ratioInicialDrag = obterProporcaoSubIndicadores(context); onAtualizarCanvas(); return true
                }
                for (i in 0 until faixas.size - 1) {
                    if (abs(event.y - faixas[i].third) <= 14f) {
                        divisorArrastandoId = "SUB_$i"; dragStartYLocal = event.y
                        pesoAInicial = obterPesoIndicador(context, faixas[i].first)
                        pesoBInicial = obterPesoIndicador(context, faixas[i + 1].first)
                        onAtualizarCanvas(); return true
                    }
                }
                return false
            }
            MotionEvent.ACTION_MOVE -> {
                val id = divisorArrastandoId ?: return false
                val dy = event.y - dragStartYLocal
                if (id == "MAIN_SUB") {
                    salvarProporcaoSubIndicadores(context, ratioInicialDrag - dy / alturaGrafico)
                    onAtualizarCanvas(); return true
                }
                val idx = id.removePrefix("SUB_").toIntOrNull() ?: return false
                if (idx in 0 until faixas.size - 1) {
                    val soma = pesoAInicial + pesoBInicial
                    val delta = (dy / alturaSub) * soma
                    val novoA = (pesoAInicial + delta).coerceIn(0.35f, soma - 0.35f)
                    salvarPesoIndicador(context, faixas[idx].first, novoA)
                    salvarPesoIndicador(context, faixas[idx + 1].first, soma - novoA)
                    onAtualizarCanvas(); return true
                }
                return false
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (divisorArrastandoId != null) {
                    divisorArrastandoId = null; onAtualizarCanvas(); return true
                }
                return false
            }
        }
        return false
    }

    fun desenharDivisoresArrastaveis(
        canvas: Canvas,
        faixasSub: List<Triple<String, Float, Float>>,
        left: Float,
        right: Float,
        isLight: Boolean
    ) {
        if (faixasSub.isEmpty()) return
        faixasSub.forEachIndexed { idx, (_, yTopo, _) ->
            val id = if (idx == 0) "MAIN_SUB" else "SUB_${idx - 1}"
            val ativo = divisorArrastandoId == id
            if (ativo) {
                // Guia verde só enquanto arrasta a divisória.
                paintDivisor.color = Color.parseColor("#00E676")
                paintDivisor.strokeWidth = 2.5f
                canvas.drawLine(left, yTopo, right, yTopo, paintDivisor)
            } else {
                // Linha ultrafina quase invisível em repouso, sem pílula — zero poluição visual.
                paintDivisor.color = if (isLight) Color.argb(45, 100, 116, 139) else Color.argb(45, 148, 163, 184)
                paintDivisor.strokeWidth = 1f
                canvas.drawLine(left, yTopo, right, yTopo, paintDivisor)
            }
        }
    }

    /**
     * Desenha VOL, RSI e MACD nas faixas retornadas por [calcularFaixasSubIndicadores],
     * com camadas de cor (gradientes + zonas de regime) e barra contínua de
     * pressão/momentum no rodapé de cada subpainel. Zero-GC: Paints/Paths reutilizados.
     */
    fun desenharSubIndicadoresComCamadas(
        context: Context,
        canvas: Canvas,
        faixasSub: List<Triple<String, Float, Float>>,
        opens: List<Double>,
        closes: List<Double>,
        volumes: List<Double>,
        inicio: Int,
        fimJanela: Int,
        left: Float,
        right: Float,
        isLight: Boolean
    ) {
        if (faixasSub.isEmpty() || closes.size < 2 || right <= left) return
        val n = (fimJanela - inicio).coerceAtLeast(1)
        val slot = (right - left) / n.toFloat()
        val corpoW = max(dpf(context, 2.5f), slot * 0.74f).coerceAtMost(dpf(context, 26f))
        val barraBaseH = dpf(context, 3.8f)

        val chaveCloses = "${closes.size}_${closes.firstOrNull()}_${closes.lastOrNull()}_${closes.getOrNull(closes.size / 2)}"
        if (chaveCloses != cacheIndChave) {
            cacheIndChave = chaveCloses
            cacheRsi14 = calcularRsi(closes, 14)
            cacheMacdPar = calcularMacd(closes)
        }
        val rsiSerie = if (faixasSub.any { it.first.startsWith("RSI") }) cacheRsi14 else DoubleArray(0)
        val macdPar = if (faixasSub.any { it.first == "MACD" }) cacheMacdPar else Pair(DoubleArray(0), DoubleArray(0))

        paintSubLabel.textSize = dpf(context, 7.5f)
        paintSubLinha.strokeWidth = max(1.2f, dpf(context, 1.05f))

        for ((id, topRaw, bottomRaw) in faixasSub) {
            val top = topRaw + dpf(context, 2f)
            val bottom = bottomRaw - dpf(context, 1f)
            if (bottom - top < dpf(context, 14f)) continue

            val areaBottom = bottom - barraBaseH - dpf(context, 1.5f)
            val areaH = (areaBottom - top).coerceAtLeast(dpf(context, 8f))
            canvas.save()
            canvas.clipRect(left, top, right, bottom)
            when (id.uppercase()) {
                "VOL" -> {
                    val fimDados = min(fimJanela, min(closes.size, volumes.size))
                    val inicioDados = inicio.coerceIn(0, (fimDados - 1).coerceAtLeast(0))
                    val maxVol = if (fimDados > inicioDados) {
                        volumes.subList(inicioDados, fimDados).maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
                    } else 1.0

                    // 1. Barras de volume + zebra térmica + barra inferior de calor.
                    for (i in 0 until n) {
                        val idx = inicio + i
                        if (idx !in closes.indices || idx !in volumes.indices) continue
                        val x = left + i * slot + slot / 2f
                        val ratio = (volumes[idx] / maxVol).toFloat().coerceIn(0f, 1f)
                        val vh = ratio * areaH
                        val alta = closes[idx] >= (opens.getOrNull(idx) ?: closes[idx])
                        val media = mediaVolumeEm(volumes, idx)
                        val pico = media > 0.0 && volumes[idx] >= media * 1.8

                        if (ratio >= 0.45f) {
                            val alfaBg = (14 + ratio * 30f).toInt()
                            paintSubZona.color = if (alta) Color.argb(alfaBg, 0, 230, 118) else Color.argb(alfaBg, 255, 23, 68)
                            canvas.drawRect(x - slot / 2f, top, x + slot / 2f, areaBottom, paintSubZona)
                        }
                        if (vh > dpf(context, 0.5f)) {
                            val alfa = (85 + ratio * 155f).toInt().coerceIn(85, 240)
                            paintSubZona.color = if (alta) Color.argb(alfa, 0, 230, 118) else Color.argb(alfa, 255, 23, 68)
                            canvas.drawRect(x - corpoW / 2f, areaBottom - vh, x + corpoW / 2f, areaBottom, paintSubZona)
                            paintSubBarraBorda.color = if (pico) {
                                if (alta) Color.parseColor("#B9F6CA") else Color.parseColor("#FF8A80")
                            } else if (alta) Color.parseColor("#69F0AE") else Color.parseColor("#FF5252")
                            paintSubBarraBorda.strokeWidth = if (pico) dpf(context, 1.8f) else dpf(context, 0.9f)
                            canvas.drawLine(x - corpoW / 2f, areaBottom - vh, x + corpoW / 2f, areaBottom - vh, paintSubBarraBorda)
                        }

                        // Faixa contínua de calor/pressão no rodapé.
                        val alfaBase = (95 + ratio * 160f).toInt().coerceIn(95, 255)
                        paintSubBarraBase.color = if (alta) Color.argb(alfaBase, 0, 230, 118) else Color.argb(alfaBase, 255, 23, 68)
                        canvas.drawRect(x - slot / 2f, bottom - barraBaseH, x + slot / 2f, bottom, paintSubBarraBase)
                    }

                    // 2. MA(20) com gradiente dourado translúcido.
                    pathLinha1.reset()
                    pathArea.reset()
                    var firstX = -1f
                    var lastX = -1f
                    for (i in 0 until n) {
                        val idx = inicio + i
                        if (idx !in volumes.indices) continue
                        val media = mediaVolumeEm(volumes, idx)
                        val x = left + i * slot + slot / 2f
                        val y = areaBottom - ((media / maxVol) * areaH).toFloat()
                        if (firstX < 0f) {
                            firstX = x; pathLinha1.moveTo(x, y); pathArea.moveTo(x, areaBottom); pathArea.lineTo(x, y)
                        } else {
                            pathLinha1.lineTo(x, y); pathArea.lineTo(x, y)
                        }
                        lastX = x
                    }
                    if (firstX >= 0f && lastX > firstX) {
                        pathArea.lineTo(lastX, areaBottom); pathArea.close()
                        paintSubGradiente.shader = LinearGradient(
                            0f, top, 0f, areaBottom,
                            Color.argb(65, 245, 158, 11), Color.argb(6, 245, 158, 11), Shader.TileMode.CLAMP
                        )
                        canvas.drawPath(pathArea, paintSubGradiente)
                        paintSubGradiente.shader = null
                        paintSubLinha.color = if (isLight) Color.parseColor("#B45309") else Color.parseColor("#F59E0B")
                        canvas.drawPath(pathLinha1, paintSubLinha)
                    }
                    paintSubLabel.color = if (isLight) Color.parseColor("#334155") else Color.parseColor("#94A3B8")
                    canvas.drawText("VOL", left + dpf(context, 4f), top + dpf(context, 9f), paintSubLabel)
                }

                "RSI_14", "RSI" -> {
                    // 1. Zonas de regime: sobrecompra (70-100) e sobrevenda (0-30).
                    val y70 = top + areaH * 0.30f
                    val y50 = top + areaH * 0.50f
                    val y30 = top + areaH * 0.70f
                    paintSubZona.color = Color.argb(if (isLight) 28 else 36, 255, 23, 68)
                    canvas.drawRect(left, top, right, y70, paintSubZona)
                    paintSubZona.color = Color.argb(if (isLight) 28 else 36, 0, 230, 118)
                    canvas.drawRect(left, y30, right, areaBottom, paintSubZona)
                    paintSubGuia.color = Color.argb(75, 148, 163, 184)
                    canvas.drawLine(left, y70, right, y70, paintSubGuia)
                    canvas.drawLine(left, y50, right, y50, paintSubGuia)
                    canvas.drawLine(left, y30, right, y30, paintSubGuia)

                    // 2. Curva RSI + gradiente + barra inferior de regime.
                    pathLinha1.reset()
                    pathArea.reset()
                    var firstX = -1f
                    var lastX = -1f
                    var ultimoRsi = 50.0
                    for (i in 0 until n) {
                        val idx = inicio + i
                        if (idx !in rsiSerie.indices) continue
                        val rsi = rsiSerie[idx].coerceIn(0.0, 100.0)
                        ultimoRsi = rsi
                        val x = left + i * slot + slot / 2f
                        val y = top + (((100.0 - rsi) / 100.0) * areaH).toFloat()
                        if (firstX < 0f) {
                            firstX = x; pathLinha1.moveTo(x, y); pathArea.moveTo(x, areaBottom); pathArea.lineTo(x, y)
                        } else {
                            pathLinha1.lineTo(x, y); pathArea.lineTo(x, y)
                        }
                        lastX = x
                        paintSubBarraBase.color = when {
                            rsi >= 70.0 -> Color.parseColor("#FF1744")
                            rsi <= 30.0 -> Color.parseColor("#00E676")
                            rsi >= 50.0 -> Color.argb(170, 56, 189, 248)
                            else -> Color.argb(170, 167, 139, 250)
                        }
                        canvas.drawRect(x - slot / 2f, bottom - barraBaseH, x + slot / 2f, bottom, paintSubBarraBase)
                    }
                    if (firstX >= 0f && lastX > firstX) {
                        pathArea.lineTo(lastX, areaBottom); pathArea.close()
                        paintSubGradiente.shader = LinearGradient(
                            0f, top, 0f, areaBottom,
                            Color.argb(80, 167, 139, 250), Color.argb(8, 167, 139, 250), Shader.TileMode.CLAMP
                        )
                        canvas.drawPath(pathArea, paintSubGradiente)
                        paintSubGradiente.shader = null
                        paintSubLinha.color = if (isLight) Color.parseColor("#6D28D9") else Color.parseColor("#A78BFA")
                        canvas.drawPath(pathLinha1, paintSubLinha)
                    }
                    paintSubLabel.color = when {
                        ultimoRsi >= 70.0 -> Color.parseColor("#FF5252")
                        ultimoRsi <= 30.0 -> Color.parseColor("#00E676")
                        isLight -> Color.parseColor("#6D28D9")
                        else -> Color.parseColor("#C4B5FD")
                    }
                    canvas.drawText(
                        String.format(java.util.Locale.US, "RSI(14) %.1f", ultimoRsi),
                        left + dpf(context, 4f), top + dpf(context, 9f), paintSubLabel
                    )
                }

                "MACD" -> {
                    val macdLine = macdPar.first
                    val signalLine = macdPar.second
                    val fimDados = min(fimJanela, macdLine.size)
                    val inicioDados = inicio.coerceIn(0, (fimDados - 1).coerceAtLeast(0))
                    var maxAbs = 0.0001
                    for (idx in inicioDados until fimDados) {
                        val m = abs(macdLine[idx])
                        val s = abs(signalLine.getOrElse(idx) { 0.0 })
                        val h = abs(macdLine[idx] - signalLine.getOrElse(idx) { 0.0 })
                        maxAbs = max(maxAbs, max(m, max(s, h)))
                    }
                    val midY = top + areaH * 0.5f
                    paintSubZona.color = Color.argb(14, 0, 230, 118)
                    canvas.drawRect(left, top, right, midY, paintSubZona)
                    paintSubZona.color = Color.argb(14, 255, 23, 68)
                    canvas.drawRect(left, midY, right, areaBottom, paintSubZona)
                    paintSubGuia.color = Color.argb(80, 148, 163, 184)
                    canvas.drawLine(left, midY, right, midY, paintSubGuia)

                    pathLinha1.reset()
                    pathLinha2.reset()
                    var firstX = -1f
                    for (i in 0 until n) {
                        val idx = inicio + i
                        if (idx !in macdLine.indices) continue
                        val mVal = macdLine[idx]
                        val sVal = signalLine.getOrElse(idx) { 0.0 }
                        val hist = mVal - sVal
                        val prevHist = if (idx > 0) macdLine[idx - 1] - signalLine.getOrElse(idx - 1) { 0.0 } else hist
                        val x = left + i * slot + slot / 2f
                        val barH = ((abs(hist) / maxAbs) * (areaH * 0.46)).toFloat().coerceAtLeast(dpf(context, 0.8f))

                        // Histograma 4 cores: força e aceleração/desaceleração.
                        val corHist = if (hist >= 0.0) {
                            if (hist >= prevHist) Color.parseColor("#00E676") else Color.argb(135, 0, 230, 118)
                        } else {
                            if (hist <= prevHist) Color.parseColor("#FF1744") else Color.argb(135, 255, 23, 68)
                        }
                        paintSubZona.color = corHist
                        if (hist >= 0.0) {
                            canvas.drawRect(x - corpoW / 2f, midY - barH, x + corpoW / 2f, midY, paintSubZona)
                        } else {
                            canvas.drawRect(x - corpoW / 2f, midY, x + corpoW / 2f, midY + barH, paintSubZona)
                        }
                        paintSubBarraBase.color = corHist
                        canvas.drawRect(x - slot / 2f, bottom - barraBaseH, x + slot / 2f, bottom, paintSubBarraBase)

                        val yM = midY - ((mVal / maxAbs) * (areaH * 0.46)).toFloat()
                        val yS = midY - ((sVal / maxAbs) * (areaH * 0.46)).toFloat()
                        if (firstX < 0f) {
                            firstX = x
                            pathLinha1.moveTo(x, yM)
                            pathLinha2.moveTo(x, yS)
                        } else {
                            pathLinha1.lineTo(x, yM)
                            pathLinha2.lineTo(x, yS)
                        }
                    }
                    if (firstX >= 0f) {
                        paintSubLinha.color = Color.parseColor("#38BDF8")
                        canvas.drawPath(pathLinha1, paintSubLinha)
                        paintSubLinha.color = Color.parseColor("#F59E0B")
                        canvas.drawPath(pathLinha2, paintSubLinha)
                    }
                    paintSubLabel.color = if (isLight) Color.parseColor("#0369A1") else Color.parseColor("#38BDF8")
                    canvas.drawText("MACD(12,26,9)", left + dpf(context, 4f), top + dpf(context, 9f), paintSubLabel)
                }
            }
            canvas.restore()
        }
    }

    /** MA(20) de volume no índice informado (média progressiva no início da série). */
    private fun mediaVolumeEm(volumes: List<Double>, idx: Int): Double {
        if (idx !in volumes.indices) return 0.0
        val ini = max(0, idx - 19)
        var soma = 0.0
        for (j in ini..idx) soma += volumes[j]
        return soma / (idx - ini + 1)
    }

    /** RSI(14) com suavização de Wilder (mesma fórmula do overlay). */
    private fun calcularRsi(closes: List<Double>, periodo: Int): DoubleArray {
        val n = closes.size
        if (n == 0) return DoubleArray(0)
        val out = DoubleArray(n) { 50.0 }
        if (n <= periodo) return out
        var ganhoMedio = 0.0
        var perdaMedia = 0.0
        for (i in 1..periodo) {
            val diff = closes[i] - closes[i - 1]
            if (diff >= 0) ganhoMedio += diff else perdaMedia -= diff
        }
        ganhoMedio /= periodo
        perdaMedia /= periodo
        out[periodo] = if (perdaMedia == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + ganhoMedio / perdaMedia))
        for (i in (periodo + 1) until n) {
            val diff = closes[i] - closes[i - 1]
            val ganho = if (diff > 0) diff else 0.0
            val perda = if (diff < 0) -diff else 0.0
            ganhoMedio = (ganhoMedio * (periodo - 1) + ganho) / periodo
            perdaMedia = (perdaMedia * (periodo - 1) + perda) / periodo
            out[i] = if (perdaMedia == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + ganhoMedio / perdaMedia))
        }
        return out
    }

    /** MACD (12, 26, 9) como par (linha MACD, linha de sinal). */
    private fun calcularMacd(closes: List<Double>): Pair<DoubleArray, DoubleArray> {
        if (closes.isEmpty()) return Pair(DoubleArray(0), DoubleArray(0))
        fun ema(periodo: Int): DoubleArray {
            val k = 2.0 / (periodo + 1)
            val res = DoubleArray(closes.size)
            var prev = closes[0]
            res[0] = prev
            for (i in 1 until closes.size) {
                prev = closes[i] * k + prev * (1.0 - k)
                res[i] = prev
            }
            return res
        }
        val ema12 = ema(12)
        val ema26 = ema(26)
        val macd = DoubleArray(closes.size) { i -> ema12[i] - ema26[i] }
        val k9 = 2.0 / 10.0
        val signal = DoubleArray(closes.size)
        var es = macd[0]
        for (i in macd.indices) {
            es = macd[i] * k9 + es * (1.0 - k9)
            signal[i] = es
        }
        return Pair(macd, signal)
    }

    @SuppressLint("ClickableViewAccessibility")
    fun criarAlcaArrastavelVertical(
        context: Context,
        chaveLayout: String,
        targetView: View,
        padraoDp: Int,
        minDp: Int = 140,
        maxDp: Int = 620,
        onRedimensionado: ((Int) -> Unit)? = null
    ): LinearLayout {
        val alturaInicialDp = obterAlturaDpSalva(context, chaveLayout, padraoDp).coerceIn(minDp, maxDp)
        targetView.layoutParams = (targetView.layoutParams ?: LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(context, alturaInicialDp)
        )).apply { height = dp(context, alturaInicialDp) }

        val handleTag = HANDLE_TAG_PREFIX + chaveLayout
        val handleContainer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            setBackgroundColor(Color.TRANSPARENT)
            setPadding(0, dp(context, 4), 0, dp(context, 4))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 34))
            contentDescription = "Área invisível para redimensionar o gráfico"
            tag = handleTag
        }

        val pillGrip = View(context).apply {
            isClickable = false
            isFocusable = false
            alpha = 0.35f // visível em repouso para a alça ser descobrível; brilho total no arraste
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 6).toFloat()
                setColor(Color.parseColor("#38BDF8"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(context, 96), dp(context, 6))
        }
        // Um único filho visual e um único listener por alça.
        handleContainer.addView(pillGrip)

        // O ScrollView/ScrollViewHorizontal acima rouba o gesto se so o pai
        // imediato receber requestDisallowInterceptTouchEvent. Percorre a cadeia.
        fun travarPais(v: View, travar: Boolean) {
            var atual: android.view.ViewParent? = v.parent
            while (atual != null) {
                atual.requestDisallowInterceptTouchEvent(travar)
                val proximo: android.view.ViewParent? = when (atual) {
                    is View -> atual.getParent()
                    else -> null
                }
                if (proximo == null) break
                atual = proximo
            }
        }

        var startRawY = 0f
        var startHeightPx = 0
        var alturaAtualPx = 0
        val toque = { v: View, event: android.view.MotionEvent ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    travarPais(v, true)
                    startRawY = event.rawY
                    val alturaBase = targetView.height.takeIf { it > 0 }
                        ?: targetView.layoutParams?.height?.takeIf { it > 0 }
                        ?: dp(context, minDp)
                    startHeightPx = alturaBase.coerceAtLeast(dp(context, minDp))
                    alturaAtualPx = startHeightPx
                    pillGrip.animate().alpha(0.9f).setDuration(90L).start()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    travarPais(v, true)
                    val deltaPx = (event.rawY - startRawY).toInt()
                    val novaAlturaPx = (startHeightPx + deltaPx).coerceIn(dp(context, minDp), dp(context, maxDp))
                    alturaAtualPx = novaAlturaPx
                    targetView.layoutParams = targetView.layoutParams.apply { height = novaAlturaPx }
                    targetView.requestLayout(); targetView.postInvalidate()
                    onRedimensionado?.invoke((novaAlturaPx / context.resources.displayMetrics.density).toInt())
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    pillGrip.animate().alpha(0.35f).setDuration(150L).start()
                    val basePx = if (alturaAtualPx > 0) alturaAtualPx else targetView.height
                    val finalDp = (basePx / context.resources.displayMetrics.density).toInt()
                    salvarAlturaDp(context, chaveLayout, finalDp, minDp, maxDp)
                    travarPais(v, false)
                    true
                }
                else -> false
            }
        }
        handleContainer.setOnTouchListener(toque)

        // Limpa qualquer alça duplicada com a mesma chave em TODA a árvore: agora (se o
        // targetView já tiver pai) e no momento em que esta alça for anexada à janela.
        // Cobre rebuilds que recriam o card pai (irmãs em outro container) — nunca quadruplica.
        fun limparAlcasDuplicadasNaArvore(raiz: View?) {
            if (raiz == null) return
            val duplicadas = ArrayList<View>()
            fun percorrer(v: View) {
                if (v !== handleContainer && v.tag == handleTag) duplicadas.add(v)
                if (v is android.view.ViewGroup) {
                    for (i in 0 until v.childCount) percorrer(v.getChildAt(i))
                }
            }
            percorrer(raiz)
            duplicadas.forEach { (it.parent as? android.view.ViewGroup)?.removeView(it) }
        }
        fun raizDaArvore(v: View): View {
            var r: View = v
            while (true) {
                val p = r.parent
                if (p is View) r = p else break
            }
            return r
        }

        limparAlcasDuplicadasNaArvore(raizDaArvore(targetView))
        handleContainer.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                limparAlcasDuplicadasNaArvore(v.rootView)
            }
            override fun onViewDetachedFromWindow(v: View) {}
        })
        return handleContainer
    }

    fun criarBarraControleDimensoesGrafico(
        context: Context,
        chartView: View,
        chaveGrafico: String = "mercado_chart_principal",
        onAtualizarCanvas: () -> Unit
    ): LinearLayout {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val bar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(context, 6), dp(context, 4), dp(context, 6), dp(context, 4))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 7).toFloat()
                setColor(tema.bgInput())
                setStroke(1, tema.borderCard())
            }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, dp(context, 4), 0, dp(context, 2))
            }
        }
        val txtInfo = TextView(context).apply {
            textSize = 9.5f; typeface = Typeface.MONOSPACE; setTextColor(tema.textSecondary())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        fun atualizarLabel() {
            val hDp = obterAlturaDpSalva(context, chaveGrafico, 300)
            val subPct = (obterProporcaoSubIndicadores(context) * 100).toInt()
            txtInfo.text = "Tela: ${hDp}dp · RSI/Vol: ${subPct}%"
        }
        atualizarLabel()

        fun miniBtn(rotulo: String, @Suppress("UNUSED_PARAMETER") corHex: String, onClick: () -> Unit): TextView = TextView(context).apply {
            text = rotulo; textSize = 9.5f; maxLines = 1
            AppGlobalThemeEngine.estilizarBotaoPadrao(context, this, AppGlobalThemeEngine.EstiloBotaoApp.SECUNDARIO)
            setPadding(dp(context, 7), dp(context, 4), dp(context, 7), dp(context, 4))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(dp(context, 3), 0, 0, 0) }
            setOnClickListener { onClick(); atualizarLabel(); onAtualizarCanvas() }
        }

        bar.addView(txtInfo)
        bar.addView(miniBtn("Tela -", "#CBD5E1") {
            val novo = (obterAlturaDpSalva(context, chaveGrafico, 300) - 35).coerceIn(180, 620)
            salvarAlturaDp(context, chaveGrafico, novo, 180, 620)
            chartView.layoutParams = chartView.layoutParams.apply { height = dp(context, novo) }
            chartView.requestLayout()
        })
        bar.addView(miniBtn("Tela +", "#00E5FF") {
            val novo = (obterAlturaDpSalva(context, chaveGrafico, 300) + 35).coerceIn(180, 620)
            salvarAlturaDp(context, chaveGrafico, novo, 180, 620)
            chartView.layoutParams = chartView.layoutParams.apply { height = dp(context, novo) }
            chartView.requestLayout()
        })
        bar.addView(miniBtn("RSI/Vol -", "#CBD5E1") { salvarProporcaoSubIndicadores(context, obterProporcaoSubIndicadores(context) - 0.05f) })
        bar.addView(miniBtn("RSI/Vol +", "#00E676") { salvarProporcaoSubIndicadores(context, obterProporcaoSubIndicadores(context) + 0.05f) })
        return bar
    }
}
