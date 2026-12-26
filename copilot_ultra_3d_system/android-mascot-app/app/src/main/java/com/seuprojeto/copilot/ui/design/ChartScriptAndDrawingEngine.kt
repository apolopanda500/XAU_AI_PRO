package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class ModoDesenhoChart { NAVEGAR, LINHA_TENDENCIA, LINHA_HORIZONTAL, ORDEM_SLTP }

data class LinhaTendenciaChart(
    val id: String,
    val rotulo: String,
    val indiceInicio: Int,
    val precoInicio: Double,
    val indiceFim: Int,
    val precoFim: Double,
    val corHex: String = "#00E5FF"
)

data class SimulacaoOrdemChart(
    val id: String,
    val tipo: String,
    val precoEntrada: Double,
    val stopLoss: Double,
    val takeProfit: Double,
    val lote: Double = 0.10
)

data class IndicadorScriptCustom(
    val nome: String,
    val corHex: String,
    val valores: List<Double>
)

object ChartScriptAndDrawingEngine {

    val linhasTendencia = mutableListOf<LinhaTendenciaChart>()
    val simulacoesOrdens = mutableListOf<SimulacaoOrdemChart>()
    val scriptsAplicados = mutableListOf<IndicadorScriptCustom>()

    @Volatile var onGraficoAtualizado: (() -> Unit)? = null
    @Volatile var ultimosCloses: List<Double> = emptyList()
    @Volatile var modoDesenho: ModoDesenhoChart = ModoDesenhoChart.NAVEGAR
    @Volatile var pontoPendenteLinha: Pair<Int, Double>? = null
    @Volatile var pontoPendenteOrdem: Pair<Int, Double>? = null

    fun aplicarSetupNoGrafico(
        rotuloTendencia: String,
        idx1: Int, p1: Double,
        idx2: Int, p2: Double,
        tipoOrdem: String? = null,
        entrada: Double = 0.0,
        sl: Double = 0.0,
        tp: Double = 0.0
    ) {
        linhasTendencia.add(LinhaTendenciaChart("ln_${System.currentTimeMillis()}", rotuloTendencia, idx1, p1, idx2, p2, if ((p2 - p1) >= 0) "#22C55E" else "#EF4444"))
        if (tipoOrdem != null && entrada > 0.0) {
            simulacoesOrdens.add(SimulacaoOrdemChart("sim_${System.currentTimeMillis()}", tipoOrdem.uppercase(), entrada, sl, tp))
        }
        onGraficoAtualizado?.invoke()
    }

    fun adicionarPontoToque(indiceGlobal: Int, preco: Double): String {
        return when (modoDesenho) {
            ModoDesenhoChart.NAVEGAR -> ""
            ModoDesenhoChart.LINHA_TENDENCIA -> {
                val p1 = pontoPendenteLinha
                if (p1 == null) {
                    pontoPendenteLinha = indiceGlobal to preco
                    "Ponto 1 da linha marcado. Toque o ponto 2."
                } else {
                    val cor = if (preco >= p1.second) "#22C55E" else "#EF4444"
                    linhasTendencia.add(LinhaTendenciaChart("ln_${System.currentTimeMillis()}", "Linha tendência", p1.first, p1.second, indiceGlobal, preco, cor))
                    pontoPendenteLinha = null
                    onGraficoAtualizado?.invoke()
                    "Linha de tendência adicionada."
                }
            }
            ModoDesenhoChart.LINHA_HORIZONTAL -> {
                val fim = max(indiceGlobal + 60, ultimosCloses.size + 40)
                linhasTendencia.add(
                    LinhaTendenciaChart(
                        "ln_${System.currentTimeMillis()}",
                        "Linha horizontal ${"%.2f".format(preco)}",
                        indiceGlobal, preco, fim, preco, "#38BDF8"
                    )
                )
                onGraficoAtualizado?.invoke()
                "Linha horizontal adicionada em ${"%.2f".format(preco)}."
            }
            ModoDesenhoChart.ORDEM_SLTP -> {
                val p1 = pontoPendenteOrdem
                if (p1 == null) {
                    pontoPendenteOrdem = indiceGlobal to preco
                    "Entrada marcada. Toque para definir SL/TP."
                } else {
                    val entrada = p1.second
                    val alvo = preco
                    val buy = alvo >= entrada
                    val dist = abs(alvo - entrada).coerceAtLeast(entrada * 0.001)
                    val sl = if (buy) entrada - dist else entrada + dist
                    val tp = if (buy) entrada + dist * 2 else entrada - dist * 2
                    simulacoesOrdens.add(SimulacaoOrdemChart("sim_${System.currentTimeMillis()}", if (buy) "BUY" else "SELL", entrada, sl, tp))
                    pontoPendenteOrdem = null
                    onGraficoAtualizado?.invoke()
                    val rr = "2.0"
                    "Simulação ${if (buy) "BUY" else "SELL"} criada (RR 1:$rr). Sem ordem real."
                }
            }
        }
    }

    fun importarEAplicarScript(
        nomeScript: String,
        codigoOuFormula: String,
        closes: List<Double>,
        context: Context? = null
    ): String {
        if (closes.isEmpty()) return "Sem candles carregados para aplicar o script."
        val raw = codigoOuFormula.trim()
        val cmd = raw.lowercase()
        val serieCalculada: List<Double> = when {
            cmd.startsWith("{") || cmd.startsWith("[") -> parseSerieJson(raw, closes)
            cmd.contains("sma") || cmd.contains("media simples") -> calcularSma(closes, extrairPeriodo(cmd, 20))
            cmd.contains("ema") || cmd.contains("media") -> calcularEma(closes, extrairPeriodo(cmd, 21))
            cmd.contains("rsi") -> calcularRsi(closes, extrairPeriodo(cmd, 14))
            cmd.contains("bollinger") || cmd.contains("banda") -> calcularSma(closes, extrairPeriodo(cmd, 20))
            cmd.contains("vol") -> calcularSma(closes, extrairPeriodo(cmd, 20))
            else -> calcularEma(closes, 14)
        }
        val nome = nomeScript.ifBlank { "Script" }.take(28)
        scriptsAplicados.removeAll { it.nome.equals(nome, ignoreCase = true) }
        val cor = when {
            cmd.contains("rsi") -> "#A78BFA"
            cmd.contains("sma") -> "#38BDF8"
            cmd.contains("bollinger") -> "#F59E0B"
            else -> "#FFD600"
        }
        scriptsAplicados.add(IndicadorScriptCustom(nome, cor, serieCalculada))
        onGraficoAtualizado?.invoke()

        // Unificação dos motores: quando há Context, a mesma instrução também é
        // compilada no ChartRealScriptEngine (persistência + painel Camadas
        // Ativas + render no canvas), sem remover o motor interno.
        if (context != null) {
            runCatching { ChartRealScriptEngine.compilarEAdicionarScript(context, codigoOuFormula) }
        }
        return "Script '$nome' aplicado no gráfico (${serieCalculada.size} pontos)."
    }

    fun importarScriptDeArquivo(path: String, closes: List<Double>): String {
        return try {
            val f = File(path)
            if (!f.exists()) return "Arquivo não encontrado: $path"
            val conteudo = f.readText(Charsets.UTF_8)
            importarEAplicarScript(f.nameWithoutExtension, conteudo, closes)
        } catch (e: Exception) {
            "Falha ao importar arquivo: ${e.message}"
        }
    }

    fun importarScriptDeUrl(url: String, closes: List<Double>): String {
        return try {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000; readTimeout = 12000
                setRequestProperty("User-Agent", "CopilotUltra3D/1.0")
            }
            val code = conn.responseCode
            if (code !in 200..299) return "Falha URL HTTP $code"
            val conteudo = conn.inputStream.bufferedReader().use { it.readText() }.take(120_000)
            val nome = url.substringAfterLast('/').substringBefore('?').ifBlank { "ScriptURL" }
            importarEAplicarScript(nome, conteudo, closes)
        } catch (e: Exception) {
            "Falha ao importar URL: ${e.message}"
        }
    }

    fun limparTodosDesenhosESimulacoes() {
        linhasTendencia.clear(); simulacoesOrdens.clear(); scriptsAplicados.clear()
        pontoPendenteLinha = null; pontoPendenteOrdem = null
        onGraficoAtualizado?.invoke()
    }

    private fun extrairPeriodo(cmd: String, padrao: Int): Int = Regex("\\d+").find(cmd)?.value?.toIntOrNull()?.coerceIn(2, 200) ?: padrao

    private fun parseSerieJson(raw: String, closes: List<Double>): List<Double> {
        return try {
            if (raw.startsWith("[")) {
                val arr = JSONArray(raw)
                List(arr.length()) { i -> arr.optDouble(i) }
            } else {
                val obj = JSONObject(raw)
                val arr = obj.optJSONArray("valores") ?: obj.optJSONArray("values") ?: obj.optJSONArray("data") ?: JSONArray()
                if (arr.length() > 0) List(arr.length()) { i -> arr.optDouble(i) } else calcularEma(closes, 14)
            }
        } catch (_: Exception) { calcularEma(closes, 14) }
    }

    internal fun calcularSma(dados: List<Double>, periodo: Int): List<Double> {
        val p = periodo.coerceAtLeast(1)
        return dados.indices.map { i ->
            val ini = (i - p + 1).coerceAtLeast(0)
            dados.subList(ini, i + 1).average()
        }
    }

    internal fun calcularEma(dados: List<Double>, periodo: Int): List<Double> {
        if (dados.isEmpty()) return emptyList()
        val p = periodo.coerceAtLeast(1)
        val k = 2.0 / (p + 1)
        var ema = dados.first()
        return dados.map { preco -> ema = preco * k + ema * (1 - k); ema }
    }

    private fun calcularRsi(dados: List<Double>, periodo: Int): List<Double> {
        if (dados.size < 2) return dados.map { 50.0 }
        val p = periodo.coerceAtLeast(2)
        val out = MutableList(dados.size) { 50.0 }
        var gain = 0.0; var loss = 0.0
        for (i in 1 until dados.size) {
            val ch = dados[i] - dados[i - 1]
            val g = max(ch, 0.0); val l = max(-ch, 0.0)
            if (i <= p) { gain += g; loss += l; if (i == p) { gain /= p; loss /= p } }
            else { gain = (gain * (p - 1) + g) / p; loss = (loss * (p - 1) + l) / p }
            val rs = if (loss == 0.0) 100.0 else gain / loss
            out[i] = 100.0 - (100.0 / (1.0 + rs))
        }
        // normalize RSI 0-100 into price-scale overlay is tricky; keep raw for separate axis? We overlay as scaled indicator.
        // Scale to fit near closes range for simple overlay.
        val cMin = dados.minOrNull() ?: 0.0; val cMax = dados.maxOrNull() ?: 1.0; val cR = (cMax - cMin).coerceAtLeast(0.0001)
        return out.map { cMin + (it / 100.0) * cR }
    }

    fun desenharSobreGrafico(
        canvas: Canvas,
        visiveisCount: Int,
        indiceInicialVisivel: Int,
        precoParaY: (Double) -> Float,
        stepX: Float,
        larguraAreaGrafico: Float,
        paintTexto: Paint
    ) {
        val paintBoxTp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val paintBoxSl = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val paintBorda = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 2.2f; style = Paint.Style.STROKE }
        val paintScript = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 2.8f; style = Paint.Style.STROKE }
        val paintPillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val paintPillBorda = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.4f }
        val paintPillTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = paintTexto.textSize
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        val paintDash = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = 1.6f; style = Paint.Style.STROKE; pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
            // Cor adaptada ao tema ativo: deriva da cor do texto (já ajustado por
            // AppGlobalThemeEngine em cada tema) com alfa reduzido. Fundo claro
            // recebe traço escuro; fundo escuro recebe traço claro. Antes era
            // #88FFFFFF fixo (invisível em CLARO_LIGHT/AMARELO_SOLAR/ROSA_SUAVE).
            val baseTxt = paintTexto.color
            color = if (Color.alpha(baseTxt) == 0) {
                Color.parseColor("#8894A3B8")
            } else {
                Color.argb(
                    minOf(Color.alpha(baseTxt), 0x88),
                    Color.red(baseTxt), Color.green(baseTxt), Color.blue(baseTxt)
                )
            }
        }

        for (sim in simulacoesOrdens.toList()) {
            val yEntrada = precoParaY(sim.precoEntrada)
            val yTp = precoParaY(sim.takeProfit)
            val ySl = precoParaY(sim.stopLoss)
            val xInicio = larguraAreaGrafico * 0.52f
            val xFim = larguraAreaGrafico - 8f
            paintBoxTp.color = Color.argb(44, 0, 230, 118)
            paintBoxSl.color = Color.argb(44, 255, 46, 84)
            canvas.drawRect(xInicio, min(yEntrada, yTp), xFim, max(yEntrada, yTp), paintBoxTp)
            canvas.drawRect(xInicio, min(yEntrada, ySl), xFim, max(yEntrada, ySl), paintBoxSl)
            paintBorda.color = Color.parseColor("#00E676"); canvas.drawLine(xInicio, yTp, xFim, yTp, paintBorda)
            paintBorda.color = Color.parseColor("#FF2E54"); canvas.drawLine(xInicio, ySl, xFim, ySl, paintBorda)
            paintBorda.color = Color.parseColor("#00E5FF"); canvas.drawLine(xInicio, yEntrada, xFim, yEntrada, paintBorda)
            canvas.drawLine(padLeftSafe(xInicio), yEntrada, xInicio, yEntrada, paintDash)
            val risco = abs(sim.precoEntrada - sim.stopLoss).coerceAtLeast(0.0001)
            val retorno = abs(sim.takeProfit - sim.precoEntrada)
            val rr = "%.2f".format(retorno / risco)
            val txtLado = sim.tipo
            val txtRR = "RR 1:$rr"
            val txtTp = "TP ${fmt(sim.takeProfit)}"
            val txtSl = "SL ${fmt(sim.stopLoss)}"
            val padPill = 6f
            val pillH = paintTexto.textSize + 8f
            val pillR = 4f

            fun desenharPill(texto: String, xRef: Float, centroY: Float, alinhamentoDireita: Boolean, corBordaPill: Int) {
                val pillW = paintPillTxt.measureText(texto) + padPill * 2f
                val xEsq = if (alinhamentoDireita) xRef - pillW else xRef
                val top = centroY - pillH / 2f
                paintPillBg.color = Color.parseColor("#CC0F172A")
                canvas.drawRoundRect(xEsq, top, xEsq + pillW, top + pillH, pillR, pillR, paintPillBg)
                paintPillBorda.color = corBordaPill
                canvas.drawRoundRect(xEsq, top, xEsq + pillW, top + pillH, pillR, pillR, paintPillBorda)
                val baseTxt = top + pillH / 2f - (paintPillTxt.descent() + paintPillTxt.ascent()) / 2f
                canvas.drawText(texto, xEsq + padPill, baseTxt, paintPillTxt)
            }

            // BUY/SELL ancorado à esquerda e RR à direita da linha: nunca se encavalem.
            val yLado = min(yEntrada, yTp) - pillH / 2f - 4f
            desenharPill(txtLado, xInicio + 8f, yLado, alinhamentoDireita = false, corBordaPill = Color.parseColor("#00E5FF"))
            desenharPill(txtRR, xFim - 2f, yLado, alinhamentoDireita = true, corBordaPill = Color.parseColor("#00E5FF"))

            // TP e SL em pílulas próprias, legíveis no tema claro e no escuro.
            desenharPill(txtTp, xInicio + 8f, yTp - pillH / 2f - 4f, alinhamentoDireita = false, corBordaPill = Color.parseColor("#00E676"))
            desenharPill(txtSl, xInicio + 8f, ySl + pillH / 2f + 4f, alinhamentoDireita = false, corBordaPill = Color.parseColor("#FF2E54"))
        }

        for (linha in linhasTendencia.toList()) {
            val x1 = ((linha.indiceInicio - indiceInicialVisivel) + 0.5f) * stepX
            val y1 = precoParaY(linha.precoInicio)
            val x2 = ((linha.indiceFim - indiceInicialVisivel) + 0.5f) * stepX
            val y2 = precoParaY(linha.precoFim)
            paintBorda.color = try { Color.parseColor(linha.corHex) } catch (_: Exception) { Color.parseColor("#00E5FF") }
            canvas.drawLine(x1, y1, x2, y2, paintBorda)
            canvas.drawCircle(x1, y1, 5f, paintBorda)
            canvas.drawCircle(x2, y2, 5f, paintBorda)
            canvas.drawText(linha.rotulo, x2 + 8f, y2 - 6f, paintTexto)
        }

        for (script in scriptsAplicados.toList()) {
            if (script.valores.isEmpty()) continue
            paintScript.color = try { Color.parseColor(script.corHex) } catch (_: Exception) { Color.parseColor("#FFD600") }
            val path = Path()
            var iniciou = false
            for (idxVisivel in 0 until visiveisCount) {
                val idxGlobal = indiceInicialVisivel + idxVisivel
                if (idxGlobal in script.valores.indices) {
                    val px = (idxVisivel + 0.5f) * stepX
                    val py = precoParaY(script.valores[idxGlobal])
                    if (!iniciou) { path.moveTo(px, py); iniciou = true } else path.lineTo(px, py)
                }
            }
            if (iniciou) canvas.drawPath(path, paintScript)
        }

        // Ponto pendente de desenho
        val pend = pontoPendenteLinha
        if (pend != null) {
            val x = ((pend.first - indiceInicialVisivel) + 0.5f) * stepX
            val y = precoParaY(pend.second)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFD600"); style = Paint.Style.FILL }
            canvas.drawCircle(x, y, 8f, p)
        }
        val pendO = pontoPendenteOrdem
        if (pendO != null) {
            val x = ((pendO.first - indiceInicialVisivel) + 0.5f) * stepX
            val y = precoParaY(pendO.second)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#00E5FF"); style = Paint.Style.FILL }
            canvas.drawCircle(x, y, 8f, p)
        }
    }

    private fun padLeftSafe(x: Float): Float = max(0f, x - 120f)
    private fun fmt(v: Double): String = if (abs(v) >= 1000) "%.2f".format(v) else if (abs(v) >= 1) "%.3f".format(v) else "%.5f".format(v)
}

