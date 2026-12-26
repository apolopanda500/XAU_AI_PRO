package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.sqrt

data class ScriptPlotAtivo(
    val id: String,
    val titulo: String,
    val tipo: String,
    val periodo: Int,
    val precoNivel: Double,
    val corHex: String,
    val espessura: Float = 2.4f
)

object ChartRealScriptEngine {

    private const val PREFS = "copilot_chart_real_scripts_v1"
    private const val KEY_SCRIPTS = "scripts_ativos_json"

    private val paintLinha = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.4f
        strokeCap = Paint.Cap.ROUND
    }
    private val paintLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 18f
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    private val pathPlot = Path()
    private val pathUpper = Path()
    private val pathLower = Path()

    @Volatile private var cacheScripts: List<ScriptPlotAtivo>? = null

    private fun invalidarCache() {
        cacheScripts = null
    }

    fun listarScriptsAtivos(context: Context): List<ScriptPlotAtivo> {
        cacheScripts?.let { return it }
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_SCRIPTS, "[]") ?: "[]"
        val out = mutableListOf<ScriptPlotAtivo>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(
                    ScriptPlotAtivo(
                        id = o.getString("id"),
                        titulo = o.getString("titulo"),
                        tipo = o.getString("tipo"),
                        periodo = o.optInt("periodo", 20),
                        precoNivel = o.optDouble("precoNivel", 0.0),
                        corHex = o.optString("corHex", "#00E5FF"),
                        espessura = o.optDouble("espessura", 2.4).toFloat().coerceIn(1f, 5f)
                    )
                )
            }
        } catch (_: Exception) {}
        cacheScripts = out
        return out
    }

    /** Remove apenas 1 script pelo ID (botão ✕ do painel de Camadas Ativas). */
    fun removerScriptPorId(context: Context, scriptId: String) {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val arr = runCatching { JSONArray(sp.getString(KEY_SCRIPTS, "[]")) }.getOrDefault(JSONArray())
        val novo = JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optString("id") != scriptId) novo.put(o)
        }
        sp.edit().putString(KEY_SCRIPTS, novo.toString()).apply()
        invalidarCache()
    }

    /** Edita período/nível e/ou cor de um script ativo individualmente (botão Config). */
    fun atualizarParametroScript(
        context: Context,
        scriptId: String,
        novoPeriodoOuNivel: Double,
        novaCorHex: String? = null
    ) {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val arr = runCatching { JSONArray(sp.getString(KEY_SCRIPTS, "[]")) }.getOrDefault(JSONArray())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optString("id") != scriptId) continue
            if (o.optString("tipo") == "HLINE") {
                o.put("precoNivel", novoPeriodoOuNivel)
                o.put("titulo", "Linha $novoPeriodoOuNivel")
            } else {
                val per = novoPeriodoOuNivel.toInt().coerceIn(2, 500)
                o.put("periodo", per)
                val tipo = o.optString("tipo")
                o.put("titulo", "$tipo($per)")
            }
            if (!novaCorHex.isNullOrBlank()) o.put("corHex", novaCorHex)
        }
        sp.edit().putString(KEY_SCRIPTS, arr.toString()).apply()
        invalidarCache()
    }

    fun limparTodosScripts(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_SCRIPTS, "[]").apply()
        invalidarCache()
    }

    /**
     * Compila e ativa um script real no gráfico a partir de comandos Pine/Script ou linguagem natural.
     * Exemplos suportados: ema(50), plot(ema(21), color=#00E676), sma(100), hline(1.0850), bb(20), limpar.
     */
    fun compilarEAdicionarScript(context: Context, codigoRaw: String, espessura: Float? = null): String {
        val cmd = codigoRaw.trim()
        val espessuraSegura = (espessura ?: 2.4f).coerceIn(1f, 5f)
        if (cmd.isEmpty()) {
            return "Digite uma instrução de script (ex: ema(50), sma(200), bb(20) ou hline(95000))."
        }

        if (cmd.equals("limpar", true) || cmd.equals("clear", true)) {
            limparTodosScripts(context)
            return "🧹 Todos os scripts removidos do gráfico."
        }

        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val arr = try { JSONArray(sp.getString(KEY_SCRIPTS, "[]")) } catch (_: Exception) { JSONArray() }
        val linhas = cmd.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val adicionados = mutableListOf<String>()

        for (linha in linhas) {
            val low = linha.lowercase()
            val corDetectada = Regex("#[0-9a-fA-F]{6}").find(linha)?.value
                ?: when {
                    low.contains("red") || low.contains("vermelh") -> "#FF5252"
                    low.contains("green") || low.contains("verd") -> "#00E676"
                    low.contains("yellow") || low.contains("amarel") || low.contains("ouro") -> "#FACC15"
                    low.contains("purple") || low.contains("rox") -> "#A855F7"
                    else -> listOf("#00E5FF", "#00E676", "#FACC15", "#EC4899", "#38BDF8")[arr.length() % 5]
                }

            val numExtraido = Regex("([0-9]+(?:[.,][0-9]+)?)").find(linha)?.value?.replace(",", ".")?.toDoubleOrNull()

            when {
                low.contains("hline") || low.contains("linha") || low.contains("suporte") || low.contains("resistencia") -> {
                    val nivel = numExtraido ?: continue
                    val id = "HLINE_${System.nanoTime()}"
                    val titulo = "Linha $nivel"
                    arr.put(
                        JSONObject()
                            .put("id", id)
                            .put("titulo", titulo)
                            .put("tipo", "HLINE")
                            .put("periodo", 0)
                            .put("precoNivel", nivel)
                            .put("corHex", corDetectada)
                    )
                    adicionados.add(titulo)
                }
                low.contains("sma") || low.contains("mms") -> {
                    val per = (numExtraido?.toInt() ?: 20).coerceIn(2, 500)
                    val id = "SMA_${per}_${System.nanoTime() % 10000}"
                    val titulo = "SMA($per)"
                    arr.put(
                        JSONObject()
                            .put("id", id)
                            .put("titulo", titulo)
                            .put("tipo", "SMA")
                            .put("periodo", per)
                            .put("precoNivel", 0.0)
                            .put("corHex", corDetectada)
                            .put("espessura", espessuraSegura.toDouble())
                    )
                    adicionados.add(titulo)
                }
                low.contains("bb") || low.contains("bollinger") -> {
                    val per = (numExtraido?.toInt() ?: 20).coerceIn(5, 200)
                    val id = "BB_${per}_${System.nanoTime() % 10000}"
                    val titulo = "Bollinger($per)"
                    arr.put(
                        JSONObject()
                            .put("id", id)
                            .put("titulo", titulo)
                            .put("tipo", "BB")
                            .put("periodo", per)
                            .put("precoNivel", 0.0)
                            .put("corHex", corDetectada)
                    )
                    adicionados.add(titulo)
                }
                else -> {
                    val per = (numExtraido?.toInt() ?: 21).coerceIn(2, 500)
                    val id = "EMA_${per}_${System.nanoTime() % 10000}"
                    val titulo = "EMA($per)"
                    arr.put(
                        JSONObject()
                            .put("id", id)
                            .put("titulo", titulo)
                            .put("tipo", "EMA")
                            .put("periodo", per)
                            .put("precoNivel", 0.0)
                            .put("corHex", corDetectada)
                    )
                    adicionados.add(titulo)
                }
            }
        }

        if (adicionados.isEmpty()) {
            return "Sintaxe não reconhecida. Use: ema(50), sma(200), bb(20) ou hline(1.0950)."
        }

        sp.edit().putString(KEY_SCRIPTS, arr.toString()).apply()
        invalidarCache()
        return "✅ Script plotado no gráfico: ${adicionados.joinToString(", ")}"
    }

    fun abrirEditorDiretoNoGrafico(context: Context, onAtualizarGrafico: (String) -> Unit) {
        val ativos = listarScriptsAtivos(context)
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 20, 36, 10)
        }

        box.addView(TextView(context).apply {
            text = "Scripts ativos no gráfico: ${if (ativos.isEmpty()) "Nenhum" else ativos.joinToString { it.titulo }}\n" +
                "Exemplos: ema(50), sma(200), bb(20), hline(98000)"
            textSize = 11.5f
            setPadding(0, 0, 0, 14)
        })

        val edtCodigo = EditText(context).apply {
            hint = "Digite o script (ex: ema(50) #00E676)"
            minLines = 2
        }
        box.addView(edtCodigo)

        android.app.AlertDialog.Builder(context)
            .setTitle("Editor de Scripts · Gráfico Ao Vivo")
            .setView(box)
            .setPositiveButton("Aplicar no Gráfico") { _, _ ->
                val res = compilarEAdicionarScript(context, edtCodigo.text.toString())
                onAtualizarGrafico(res)
            }
            .setNeutralButton("Limpar Todos") { _, _ ->
                limparTodosScripts(context)
                onAtualizarGrafico("🧹 Scripts limpos do gráfico.")
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    fun renderizarScriptsSobreCandles(
        context: Context,
        canvas: Canvas,
        closes: List<Double>,
        startIdx: Int,
        endIdx: Int,
        minPreco: Double,
        maxPreco: Double,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float
    ) {
        if (closes.size < 2 || endIdx <= startIdx || maxPreco <= minPreco) return
        val scripts = listarScriptsAtivos(context)
        if (scripts.isEmpty()) return

        val chartW = right - left
        val chartH = bottom - top
        val visCount = (endIdx - startIdx).coerceAtLeast(1)

        fun precoParaY(p: Double): Float {
            val norm = ((p - minPreco) / (maxPreco - minPreco)).toFloat()
            return bottom - (norm * chartH)
        }

        for (sc in scripts) {
            val cor = runCatching { Color.parseColor(sc.corHex) }.getOrDefault(Color.CYAN)
            paintLinha.color = cor
            paintLinha.strokeWidth = sc.espessura.coerceIn(1f, 5f)
            paintLabel.color = cor

            if (sc.tipo == "HLINE" && sc.precoNivel in minPreco..maxPreco) {
                val y = precoParaY(sc.precoNivel)
                paintLinha.pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
                canvas.drawLine(left, y, right, y, paintLinha)
                paintLinha.pathEffect = null
                canvas.drawText(sc.titulo, left + 10f, (y - 5f).coerceAtLeast(top + 18f), paintLabel)
                continue
            }

            if (sc.tipo == "BB") {
                val (mid, up, lo) = calcularBollinger(closes, sc.periodo)
                pathPlot.reset(); pathUpper.reset(); pathLower.reset()
                var ini = false
                var ultY = 0f
                for (i in startIdx until endIdx) {
                    if (i >= mid.size || mid[i].isNaN()) continue
                    val x = left + ((i - startIdx + 0.5f) / visCount) * chartW
                    val ym = precoParaY(mid[i]).coerceIn(top, bottom)
                    val yu = precoParaY(up[i]).coerceIn(top, bottom)
                    val yl = precoParaY(lo[i]).coerceIn(top, bottom)
                    ultY = ym
                    if (!ini) {
                        pathPlot.moveTo(x, ym); pathUpper.moveTo(x, yu); pathLower.moveTo(x, yl); ini = true
                    } else {
                        pathPlot.lineTo(x, ym); pathUpper.lineTo(x, yu); pathLower.lineTo(x, yl)
                    }
                }
                if (ini) {
                    canvas.drawPath(pathPlot, paintLinha)
                    paintLinha.strokeWidth = (sc.espessura * 0.6f).coerceAtLeast(0.8f)
                    canvas.drawPath(pathUpper, paintLinha)
                    canvas.drawPath(pathLower, paintLinha)
                    paintLinha.strokeWidth = sc.espessura
                    val ultimoValor = mid.indices.lastOrNull { mid[it].isFinite() }?.let { mid[it] } ?: 0.0
                    canvas.drawText(
                        "${sc.titulo} ${"%.1f".format(ultimoValor)}",
                        right - 120f,
                        (ultY - 6f).coerceAtLeast(top + 18f),
                        paintLabel
                    )
                }
                continue
            }

            val serie = if (sc.tipo == "SMA") calcularSma(closes, sc.periodo) else calcularEma(closes, sc.periodo)
            pathPlot.reset()
            var iniciou = false
            var ultY = 0f
            var ultValor = 0.0
            for (i in startIdx until endIdx) {
                if (i >= serie.size) break
                val v = serie[i]
                if (v.isNaN()) continue
                val x = left + ((i - startIdx + 0.5f) / visCount) * chartW
                val y = precoParaY(v).coerceIn(top, bottom)
                ultY = y
                ultValor = v
                if (!iniciou) {
                    pathPlot.moveTo(x, y)
                    iniciou = true
                } else {
                    pathPlot.lineTo(x, y)
                }
            }
            if (iniciou) {
                canvas.drawPath(pathPlot, paintLinha)
                canvas.drawText(
                    "${sc.titulo} ${"%.1f".format(ultValor)}",
                    right - 120f,
                    (ultY - 6f).coerceAtLeast(top + 18f),
                    paintLabel
                )
            }
        }
    }

    private fun calcularEma(dados: List<Double>, periodo: Int): DoubleArray {
        val out = DoubleArray(dados.size) { Double.NaN }
        if (dados.isEmpty()) return out
        val k = 2.0 / (periodo + 1.0)
        var ema = dados[0]
        out[0] = ema
        for (i in 1 until dados.size) {
            ema = dados[i] * k + ema * (1.0 - k)
            out[i] = ema
        }
        return out
    }

    private fun calcularSma(dados: List<Double>, periodo: Int): DoubleArray {
        val out = DoubleArray(dados.size) { Double.NaN }
        val p = periodo.coerceAtLeast(1)
        var soma = 0.0
        for (i in dados.indices) {
            soma += dados[i]
            if (i >= p) soma -= dados[i - p]
            if (i >= p - 1) out[i] = soma / p
        }
        return out
    }

    private fun calcularBollinger(
        dados: List<Double>,
        periodo: Int
    ): Triple<DoubleArray, DoubleArray, DoubleArray> {
        val mid = DoubleArray(dados.size) { Double.NaN }
        val up = DoubleArray(dados.size) { Double.NaN }
        val lo = DoubleArray(dados.size) { Double.NaN }
        val p = periodo.coerceAtLeast(2)
        for (i in dados.indices) {
            if (i < p - 1) continue
            var soma = 0.0
            for (j in i - p + 1..i) soma += dados[j]
            val media = soma / p
            var vari = 0.0
            for (j in i - p + 1..i) {
                val d = dados[j] - media
                vari += d * d
            }
            val dp = sqrt(vari / p)
            mid[i] = media
            up[i] = media + 2.0 * dp
            lo[i] = media - 2.0 * dp
        }
        return Triple(mid, up, lo)
    }
}
