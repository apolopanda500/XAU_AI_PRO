package com.seuprojeto.copilot.ui.design

import android.app.Dialog
import android.content.Context
import android.graphics.*
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.Window
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

data class ScriptPlotadoGrafico(
    val nome: String,
    val tipoLinha: String,
    val periodo: Int,
    val nivelPreco: Float?,
    val corHex: String
)

object IndicatorScriptEngine {

    val scriptsAtivos = mutableListOf<ScriptPlotadoGrafico>()

    val TEMPLATES_PRONTOS = listOf(
        "EMA 9/21" to "ema(close,9)\nema(close,21)",
        "SMA 50" to "sma(close,50)",
        "RSI 14" to "rsi(close,14)",
        "BB 20" to "bb(close,20,2)",
        "VWAP" to "vwap()",
        "MACD" to "macd(12,26,9)",
        "HLine" to "hline(0.0)"
    )

    private fun normalizarCodigo(raw: String): String {
        var c = raw.trim()
            .replace("“", "\"").replace("”", "\"").replace("’", "'")
            .replace(";", "\n")
        // correções comuns
        c = c.replace(Regex("(?i)\\bema\\s*\\(\\s*(\\d+)\\s*\\)")) { "ema(close,${it.groupValues[1]})" }
        c = c.replace(Regex("(?i)\\bsma\\s*\\(\\s*(\\d+)\\s*\\)")) { "sma(close,${it.groupValues[1]})" }
        c = c.replace(Regex("(?i)\\brsi\\s*\\(\\s*(\\d+)\\s*\\)")) { "rsi(close,${it.groupValues[1]})" }
        return c
    }

    fun compilarEPlotarScript(context: Context, codigoRaw: String): String {
        val code = normalizarCodigo(codigoRaw)
        if (code.isEmpty()) return "Digite ou cole um script antes de aplicar."
        val low = code.lowercase()
        var adicionados = 0
        val ajustes = mutableListOf<String>()
        var codeParaChartReal = code

        Regex("""ema\s*\(\s*close\s*,\s*(\d+)\s*\)""").findAll(low).forEachIndexed { idx, m ->
            val p = m.groupValues[1].toIntOrNull()?.coerceIn(2, 500) ?: 9
            scriptsAtivos.add(ScriptPlotadoGrafico("EMA($p)", "EMA", p, null, if (idx % 2 == 0) "#00E5FF" else "#FF9100"))
            adicionados++
        }
        Regex("""sma\s*\(\s*close\s*,\s*(\d+)\s*\)""").findAll(low).forEach { m ->
            val p = m.groupValues[1].toIntOrNull()?.coerceIn(2, 500) ?: 20
            scriptsAtivos.add(ScriptPlotadoGrafico("SMA($p)", "SMA", p, null, "#E040FB")); adicionados++
        }
        Regex("""rsi\s*\(\s*close\s*,\s*(\d+)\s*\)""").findAll(low).forEach { m ->
            val p = m.groupValues[1].toIntOrNull()?.coerceIn(2, 100) ?: 14
            scriptsAtivos.add(ScriptPlotadoGrafico("RSI($p)", "RSI", p, null, "#F472B6")); adicionados++
        }
        if (low.contains("bb(") || low.contains("bollinger")) {
            val p = Regex("""bb\s*\(\s*close\s*,\s*(\d+)""").find(low)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 20
            scriptsAtivos.add(ScriptPlotadoGrafico("BB($p)", "BB", p, null, "#A78BFA")); adicionados++
        }
        if (low.contains("vwap")) { scriptsAtivos.add(ScriptPlotadoGrafico("VWAP", "VWAP", 1, null, "#22D3EE")); adicionados++ }
        if (low.contains("macd")) { scriptsAtivos.add(ScriptPlotadoGrafico("MACD", "MACD", 1, null, "#60A5FA")); adicionados++ }
        if (low.contains("donchian") || (low.contains("highest") && low.contains("lowest"))) {
            val p = Regex("""(\d+)""").find(low)?.value?.toIntOrNull()?.coerceIn(5, 200) ?: 20
            scriptsAtivos.add(ScriptPlotadoGrafico("Donchian($p)", "DONCHIAN", p, null, "#2962FF")); adicionados++
        }
        Regex("""hline\s*\(\s*([\d.\-]+)\s*\)""").findAll(low).forEach { m ->
            val preco = m.groupValues[1].toFloatOrNull()
            if (preco != null) { scriptsAtivos.add(ScriptPlotadoGrafico("HLine $preco", "LINHA_FIXA", 1, preco, "#FFD600")); adicionados++ }
        }

        if (adicionados == 0) {
            // tentativa de correção automática simples
            val n = Regex("""(\d+)""").find(low)?.value?.toIntOrNull()?.coerceIn(2, 200) ?: 14
            if (low.contains("media") || low.contains("média") || low.contains("ma")) {
                scriptsAtivos.add(ScriptPlotadoGrafico("SMA($n)", "SMA", n, null, "#00E676")); adicionados++; ajustes.add("Convertido para SMA($n)")
                codeParaChartReal = "sma($n)"
            } else {
                scriptsAtivos.add(ScriptPlotadoGrafico("EMA($n)", "EMA", n, null, "#00E676")); adicionados++; ajustes.add("Script não reconhecido: aplicado EMA($n) como fallback")
                codeParaChartReal = "ema($n)"
            }
        }

        val aj = if (ajustes.isNotEmpty()) " Ajustes: ${ajustes.joinToString("; ")}" else ""
        // Espelha no armazenamento persistente unificado (ChartRealScriptEngine):
        // painel de Camadas Ativas + persistência entre sessões. O motor leve em
        // memória (scriptsAtivos) permanece; nada é removido.
        runCatching { ChartRealScriptEngine.compilarEAdicionarScript(context, codeParaChartReal) }
        return "Script aplicado ($adicionados).$aj"
    }

    fun limparTodosScripts(context: Context? = null) {
        scriptsAtivos.clear()
        if (context != null) runCatching { ChartRealScriptEngine.limparTodosScripts(context) }
    }
    fun removerScript(index: Int, context: Context? = null) {
        if (index !in scriptsAtivos.indices) return
        val removido = scriptsAtivos.removeAt(index)
        if (context != null) removerNoChartReal(context, removido)
    }

    /** Remove persistente + espelho em memória de um script EMA/SMA/BB/HLine adicionado pelo Indicator. */
    fun removerScriptUnificadaPorId(context: Context, scriptId: String) {
        val persistido = runCatching {
            ChartRealScriptEngine.listarScriptsAtivos(context).firstOrNull { it.id == scriptId }
        }.getOrNull()
        if (persistido != null) {
            val tituloIndicator = persistidoTituloParaIndicador(persistido.titulo)
            val idx = scriptsAtivos.indexOfFirst { sc ->
                sc.nome == persistido.titulo ||
                    sc.nome == tituloIndicator ||
                    persistidoTitulo(sc) == persistido.titulo
            }
            if (idx >= 0) scriptsAtivos.removeAt(idx)
        }
        runCatching { ChartRealScriptEngine.removerScriptPorId(context, scriptId) }
    }

    /** Remove no armazenamento persistente a entrada espelhada por [removido]. */
    private fun removerNoChartReal(context: Context, removido: ScriptPlotadoGrafico) {
        runCatching {
            val persistidos = ChartRealScriptEngine.listarScriptsAtivos(context)
            val alvo = persistidoTitulo(removido)
            val match = persistidos.firstOrNull { it.titulo == removido.nome }
                ?: persistidos.firstOrNull { it.titulo == alvo }
                ?: persistidos.firstOrNull { persistidoTituloParaIndicador(it.titulo) == removido.nome }
            if (match != null) ChartRealScriptEngine.removerScriptPorId(context, match.id)
        }
    }

    private fun persistidoTitulo(sc: ScriptPlotadoGrafico): String {
        return when {
            sc.tipoLinha == "BB" -> sc.nome.replaceFirst("BB(", "Bollinger(")
            sc.tipoLinha == "LINHA_FIXA" -> sc.nome.replaceFirst("HLine ", "Linha ")
            else -> sc.nome
        }
    }

    private fun persistidoTituloParaIndicador(titulo: String): String {
        return when {
            titulo.startsWith("Bollinger(") -> titulo.replaceFirst("Bollinger(", "BB(")
            titulo.startsWith("Linha ") -> titulo.replaceFirst("Linha ", "HLine ")
            else -> titulo
        }
    }

    // Paint/Path reutilizados no onDraw (desenho imediato, sem retenção entre scripts).
    private val paintScriptReuse = Paint(Paint.ANTI_ALIAS_FLAG)
    private val paintBgReuse = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(70, 15, 23, 42); style = Paint.Style.FILL }
    private val paintGuideReuse = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(80, 148, 163, 184); strokeWidth = 1f }
    private val paintSigReuse = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pathScriptReuse1 = Path()
    private val pathScriptReuse2 = Path()
    private val pathScriptReuse3 = Path()

    fun desenharScriptsNoCanvas(
        canvas: Canvas, candles: List<CandleOhlcPonto>, larguraCandles: Float, alturaGrafico: Float,
        minPreco: Float, maxPreco: Float, passoX: Float, offsetX: Float,
        pularUnificados: Boolean = false
    ) {
        if (scriptsAtivos.isEmpty() || candles.size < 3 || maxPreco <= minPreco) return
        val range = maxPreco - minPreco
        fun precoParaY(p: Float): Float = alturaGrafico - ((p - minPreco) / range) * alturaGrafico
        for (sc in scriptsAtivos) {
            if (pularUnificados && sc.tipoLinha in setOf("EMA", "SMA", "BB", "LINHA_FIXA")) continue
            val paint = paintScriptReuse.apply {
                color = try { Color.parseColor(sc.corHex) } catch (_: Exception) { Color.CYAN }
                style = Paint.Style.STROKE; strokeWidth = 2.2f; pathEffect = null
            }
            when (sc.tipoLinha) {
                "LINHA_FIXA" -> {
                    val y = precoParaY(sc.nivelPreco ?: continue)
                    if (y in 8f..(alturaGrafico - 8f)) { paint.pathEffect = DashPathEffect(floatArrayOf(10f, 6f), 0f); canvas.drawLine(0f, y, larguraCandles, y, paint) }
                }
                "EMA" -> desenharEma(canvas, candles, sc.periodo, paint, passoX, offsetX, larguraCandles, ::precoParaY)
                "SMA" -> {
                    val path = pathScriptReuse1.apply { reset() }; var started = false
                    for (i in candles.indices) { val ini = (i - sc.periodo + 1).coerceAtLeast(0); val media = candles.subList(ini, i + 1).map { it.close }.average().toFloat(); val x = offsetX + i * passoX; val y = precoParaY(media)
                        if (x in -20f..(larguraCandles + 20f)) { if (!started) { path.moveTo(x, y); started = true } else path.lineTo(x, y) } }
                    if (started) canvas.drawPath(path, paint)
                }
                "BB" -> desenharBB(canvas, candles, sc.periodo, paint, passoX, offsetX, larguraCandles, ::precoParaY)
                "VWAP" -> desenharVWAP(canvas, candles, paint, passoX, offsetX, larguraCandles, ::precoParaY)
                "RSI" -> desenharRSI(canvas, candles, sc.periodo, paint, passoX, offsetX, larguraCandles, alturaGrafico)
                "MACD" -> desenharMACD(canvas, candles, paint, passoX, offsetX, larguraCandles, alturaGrafico)
                "DONCHIAN" -> {
                    val pathSup = pathScriptReuse1.apply { reset() }; val pathInf = pathScriptReuse2.apply { reset() }; var started = false
                    for (i in candles.indices) { val ini = (i - sc.periodo + 1).coerceAtLeast(0); val slice = candles.subList(ini, i + 1); val sup = slice.maxOf { it.high }; val inf = slice.minOf { it.low }; val x = offsetX + i * passoX
                        if (x in -20f..(larguraCandles + 20f)) { if (!started) { pathSup.moveTo(x, precoParaY(sup)); pathInf.moveTo(x, precoParaY(inf)); started = true } else { pathSup.lineTo(x, precoParaY(sup)); pathInf.lineTo(x, precoParaY(inf)) } } }
                    if (started) { canvas.drawPath(pathSup, paint); canvas.drawPath(pathInf, paint) }
                }
            }
        }
    }

    private fun desenharEma(canvas: Canvas, candles: List<CandleOhlcPonto>, periodo: Int, paint: Paint, passoX: Float, offsetX: Float, limiteX: Float, precoParaY: (Float) -> Float) {
        val k = 2f / (periodo + 1f); var ema = candles.first().close; val path = pathScriptReuse1.apply { reset() }; var started = false
        candles.forEachIndexed { idx, c -> ema = c.close * k + ema * (1f - k); val x = offsetX + idx * passoX; val y = precoParaY(ema)
            if (x in -20f..(limiteX + 20f)) { if (!started) { path.moveTo(x, y); started = true } else path.lineTo(x, y) } }
        if (started) canvas.drawPath(path, paint)
    }

    private fun desenharBB(canvas: Canvas, candles: List<CandleOhlcPonto>, p: Int, paint: Paint, passoX: Float, offsetX: Float, limiteX: Float, precoParaY: (Float) -> Float) {
        if (candles.size < p) return
        val up = pathScriptReuse1.apply { reset() }; val lo = pathScriptReuse2.apply { reset() }; val mid = pathScriptReuse3.apply { reset() }; var started = false
        for (i in p - 1 until candles.size) {
            var soma=0f; for (j in i-p+1..i) soma+=candles[j].close; val m=soma/p
            var v=0f; for (j in i-p+1..i){ val d=candles[j].close-m; v+=d*d }; val sd=kotlin.math.sqrt(v/p)
            val x=offsetX+i*passoX; if (x !in -20f..limiteX+20f) continue
            val yu=precoParaY(m+2*sd); val yl=precoParaY(m-2*sd); val ym=precoParaY(m)
            if(!started){up.moveTo(x,yu);lo.moveTo(x,yl);mid.moveTo(x,ym);started=true}else{up.lineTo(x,yu);lo.lineTo(x,yl);mid.lineTo(x,ym)}
        }
        if(started){canvas.drawPath(up,paint);canvas.drawPath(lo,paint);canvas.drawPath(mid,paint)}
    }

    private fun desenharVWAP(canvas: Canvas, candles: List<CandleOhlcPonto>, paint: Paint, passoX: Float, offsetX: Float, limiteX: Float, precoParaY: (Float) -> Float) {
        val path=pathScriptReuse1.apply { reset() }; var started=false; var cumPV=0f; var cumV=0f
        candles.forEachIndexed { i,c -> val tp=(c.high+c.low+c.close)/3f; val vol=if(c.volume>0f)c.volume else 1f; cumPV+=tp*vol; cumV+=vol; val vwap=if(cumV>0f)cumPV/cumV else tp; val x=offsetX+i*passoX; val y=precoParaY(vwap)
            if(x in -20f..limiteX+20f){ if(!started){path.moveTo(x,y);started=true}else path.lineTo(x,y)} }
        if(started) canvas.drawPath(path,paint)
    }

    private fun desenharRSI(canvas: Canvas, candles: List<CandleOhlcPonto>, periodo: Int, paint: Paint, passoX: Float, offsetX: Float, limiteX: Float, altura: Float) {
        if(candles.size < periodo+2) return
        val top=altura*0.82f; val bottom=altura-4f; val h=bottom-top; if(h<16f) return
        val bg=paintBgReuse
        canvas.drawRect(8f,top,limiteX-8f,bottom,bg)
        var gain=0f; var loss=0f; for(i in 1..periodo){ val ch=candles[i].close-candles[i-1].close; if(ch>=0) gain+=ch else loss+= -ch }
        var avgG=gain/periodo; var avgL=loss/periodo; val path=pathScriptReuse1.apply { reset() }; var started=false
        for(i in periodo+1 until candles.size){ val ch=candles[i].close-candles[i-1].close; val g=if(ch>0)ch else 0f; val l=if(ch<0)-ch else 0f; avgG=(avgG*(periodo-1)+g)/periodo; avgL=(avgL*(periodo-1)+l)/periodo; val rs=if(avgL==0f)100f else avgG/avgL; val rsi=100f-(100f/(1f+rs)); val x=offsetX+i*passoX; val y=bottom-(rsi.coerceIn(0f,100f)/100f)*h; if(x in -20f..limiteX+20f){ if(!started){path.moveTo(x,y);started=true}else path.lineTo(x,y)} }
        if(started) canvas.drawPath(path,paint)
    }

    private fun desenharMACD(canvas: Canvas, candles: List<CandleOhlcPonto>, paint: Paint, passoX: Float, offsetX: Float, limiteX: Float, altura: Float) {
        if(candles.size < 35) return
        val top=altura*0.82f; val bottom=altura-4f; val h=bottom-top; if(h<16f) return
        fun emaS(p:Int):FloatArray{ val out=FloatArray(candles.size); val k=2f/(p+1f); var e=candles.first().close; for(i in candles.indices){ e=candles[i].close*k+e*(1f-k); out[i]=e }; return out }
        val e12=emaS(12); val e26=emaS(26); val macd=FloatArray(candles.size){i->e12[i]-e26[i]}; val sig=FloatArray(candles.size); val k9=2f/10f; var es=macd[0]; for(i in macd.indices){ es=macd[i]*k9+es*(1f-k9); sig[i]=es }
        var maxAbs=0.0001f; for(i in 26 until candles.size){ maxAbs=maxOf(maxAbs,kotlin.math.abs(macd[i]),kotlin.math.abs(sig[i]),kotlin.math.abs(macd[i]-sig[i])) }
        fun y(v:Float)=top+h/2f-(v/maxAbs)*(h/2f*0.9f)
        val y0=y(0f); val p0=paintGuideReuse; canvas.drawLine(8f,y0,limiteX-8f,y0,p0)
        val pm=pathScriptReuse1.apply { reset() }; val ps=pathScriptReuse2.apply { reset() }; var sm=false; var ss=false
        val pSig=paintSigReuse.apply { set(paint); color=Color.parseColor("#F97316") }
        for(i in 26 until candles.size){ val x=offsetX+i*passoX; if(x !in -20f..limiteX+20f) continue; val ym=y(macd[i]); val ys=y(sig[i]); if(!sm){pm.moveTo(x,ym);sm=true}else pm.lineTo(x,ym); if(!ss){ps.moveTo(x,ys);ss=true}else ps.lineTo(x,ys) }
        if(sm) canvas.drawPath(pm,paint); if(ss) canvas.drawPath(ps,pSig)
    }

    fun abrirEditorScript(context: Context, onScriptAplicado: (String) -> Unit) {
        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        val dp12 = (12 * context.resources.displayMetrics.density).toInt()
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp12, dp12, dp12, dp12)
            background = GradientDrawable().apply {
                cornerRadius = dp12.toFloat()
                setColor(tema.bgCard())
                setStroke(2, tema.accent())
            }
        }
        card.addView(TextView(context).apply {
            text = "Editor de Scripts (compatível + auto-correção)"
            textSize = 13.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(tema.textPrimary())
        })
        card.addView(TextView(context).apply {
            text = "Funções: ema(close,9) sma(close,20) rsi(close,14) bb(close,20,2) vwap() macd(12,26,9) donchian(20) hline(123.45)"
            textSize = 10f
            setTextColor(tema.textSecondary())
            setPadding(0, 4, 0, 8)
        })
        val editor = EditText(context).apply {
            setText(TEMPLATES_PRONTOS.first().second)
            textSize = 11.5f
            typeface = Typeface.MONOSPACE
            setTextColor(tema.textPrimary())
            background = GradientDrawable().apply {
                cornerRadius = 8f
                setColor(tema.bgInput())
                setStroke(1, tema.borderCard())
            }
            setPadding(dp12, dp12, dp12, dp12)
            minLines = 5
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, dp12, 0, dp12) }
        }
        card.addView(editor)
        val txtAtivos = TextView(context).apply {
            textSize = 10f
            setTextColor(tema.accent())
            text = "Ativos: " + if (scriptsAtivos.isEmpty()) "nenhum" else scriptsAtivos.joinToString { it.nome }
        }
        card.addView(txtAtivos)
        val rowTpl = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val scrollTpl = ScrollView(context) // not needed; use horizontal feel by wrapping
        for ((titulo, tpl) in TEMPLATES_PRONTOS.take(5)) {
            rowTpl.addView(TextView(context).apply {
                text = titulo; textSize = 10f; gravity = Gravity.CENTER; setTextColor(tema.textSecondary())
                setPadding(6, 6, 6, 6)
                background = GradientDrawable().apply {
                    cornerRadius = 8f
                    setColor(tema.bgInput())
                    setStroke(1, tema.borderCard())
                }
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(2, 0, 2, 0) }
                setOnClickListener { editor.setText(tpl) }
            })
        }
        card.addView(rowTpl)
        val rowAcoes = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp12, 0, 0) }
        fun btn(txt: String, estilo: AppGlobalThemeEngine.EstiloBotaoApp, weight: Float, onClick: () -> Unit): TextView {
            val btnView = TextView(context).apply {
                text = txt; textSize = 11f; gravity = Gravity.CENTER; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, -2, weight).apply { setMargins(0, 0, 6, 0) }
                setOnClickListener { onClick() }
            }
            AppGlobalThemeEngine.estilizarBotaoPadrao(context, btnView, estilo)
            return btnView
        }
        rowAcoes.addView(btn("Aplicar", AppGlobalThemeEngine.EstiloBotaoApp.PRIMARIO, 1.1f) { val msg = compilarEPlotarScript(context, editor.text.toString()); txtAtivos.text = "Ativos: " + if (scriptsAtivos.isEmpty()) "nenhum" else scriptsAtivos.joinToString { it.nome }; onScriptAplicado(msg) })
        rowAcoes.addView(btn("Limpar", AppGlobalThemeEngine.EstiloBotaoApp.PERIGO, 0.8f) { limparTodosScripts(context); txtAtivos.text = "Ativos: nenhum"; onScriptAplicado("Scripts removidos.") })
        rowAcoes.addView(btn("Fechar", AppGlobalThemeEngine.EstiloBotaoApp.SECUNDARIO, 0.7f) { dialog.dismiss() })
        card.addView(rowAcoes)
        dialog.setContentView(card)
        dialog.window?.setLayout((context.resources.displayMetrics.widthPixels * 0.94).toInt(), -2)
        dialog.show()
    }
}
