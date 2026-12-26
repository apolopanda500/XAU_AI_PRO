package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class FerramentaEstudoGrafico(val id: String, val nome: String, val exigeDoisPontos: Boolean) {
    NAVEGAR("NAV", "Mover", false),
    MIRA_OHLC("CROSSHAIR", "Mira", false),
    // 1. Linhas de Tendência & Vetores
    LINHA_TENDENCIA("TREND", "Tendencia", true),
    RAIO_TENDENCIA("RAY", "Raio", true),
    LINHA_ESTENDIDA("EXTLINE", "Estendida", true),
    LINHA_INFO("INFO", "Info", true),
    ANGULO_TENDENCIA("ANGLE", "Ângulo", true),
    LINHA_HORIZONTAL("HLINE", "Linha", false),
    RAIO_HORIZONTAL("HRAY", "Raio H", false),
    LINHA_VERTICAL("VLINE", "Vertical", false),
    CRUZ_POSICAO("CROSSPOS", "Cruz", false),
    SETA_DIRECAO("ARROW", "Seta", true),
    REGUA("RULER", "Régua", true),
    // 2. Canais & Garfos
    CANAL_PARALELO("CHANNEL", "Canal", true),
    CANAL_REGRESSAO("REGCHAN", "Regressão", true),
    PITCHFORK_ANDREWS("PFORK_A", "Pitchfork", true),
    PITCHFORK_SCHIFF("PFORK_S", "Schiff", true),
    // 3. Fibonacci & Gann
    FIBONACCI("FIBO", "Fibo", true),
    FIB_EXTENSAO("FIBEXT", "Ext. Fib", true),
    FIB_FAN("FIBFAN", "Leque Fib", true),
    GANN_FAN("GANN", "Gann", true),
    // 4. Smart Money & Formas
    SMC_ORDER_BLOCK("SMC_OB", "Order Block", true),
    RETANGULO_ZONA("RECT", "Caixa", true),
    FAIXA_PRECO_TEMPO("PRBOX", "Faixa P·T", true),
    VWAP_ANCORADO("AVWAP", "AVWAP", false),
    // 5. Ondas, Harmônicos, Posições & Texto
    ONDAS_ELLIOTT("ELLIOTT", "Elliott", true),
    PADRAO_XABCD("XABCD", "XABCD", true),
    TEXTO_CALLOUT("CALLOUT", "Texto", false),
    POSICAO_LONG("LONG", "Compra", false),
    POSICAO_SHORT("SHORT", "Venda", false)
}

data class EstudoDesenhado(
    val id: String = "EST_${System.nanoTime()}",
    val tipo: FerramentaEstudoGrafico,
    var idx1: Int,
    var preco1: Double,
    var idx2: Int,
    var preco2: Double,
    var preco3: Double = 0.0, // Stop Loss nas posicoes Long/Short (preco2 = Take Profit; preco1 = Entrada)
    var corHex: String = "#00E5FF",
    var espessura: Float = 2.8f,
    var idx3: Int = idx2, // 3º ponto (Pitchfork/Fib Extensão/Elliott/XABCD)
    val pontosExtras: MutableList<Pair<Int, Double>> = mutableListOf(), // Elliott (4,5) e XABCD (C,D)
    var textoNota: String = ""
)

private enum class HandleEstudo { NENHUM, P1, P2, P3, CORPO }

object ChartInteractiveDrawingToolsEngine {

    var ferramentaAtiva: FerramentaEstudoGrafico = FerramentaEstudoGrafico.NAVEGAR
    var corDesenhoAtual: String = "#00E5FF"
    var snapMagneticoAtivo: Boolean = false // Livre por padrão para ângulos exatos (30°, 45°, 60°)

    private val estudosPorAtivo = mutableMapOf<String, MutableList<EstudoDesenhado>>()
    private var rascunhoAtual: EstudoDesenhado? = null
    private var miraIdx: Int = -1
    private var miraPreco: Double = 0.0
    // Mira estilo MT5 2 estágios: Estágio 1 (ponto A) + Estágio 2 (ponto B: mede Δ velas/pontos/%).
    private var miraAnchorIdx: Int = -1
    private var miraAnchorPreco: Double = 0.0

    private var selecionadoSimbolo: String = ""
    private var selecionadoIndex: Int = -1
    private var handleAtivo: HandleEstudo = HandleEstudo.NENHUM
    private var dragUltimoIdx: Int = 0
    private var dragUltimoPreco: Double = 0.0

    private val paintLinha = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.6f; strokeCap = Paint.Cap.ROUND }
    private val paintFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val paintAlca = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val paintTexto = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 24f; typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD) }
    private val paintSel = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f; color = Color.WHITE; pathEffect = DashPathEffect(floatArrayOf(8f, 6f), 0f) }
    private val rectTmp = RectF()
    private val canalPathTmp = Path()

    fun isModoEstudoTravado(): Boolean = ferramentaAtiva != FerramentaEstudoGrafico.NAVEGAR
    fun temSelecao(): Boolean = selecionadoIndex >= 0
    fun limparSelecao() {
        selecionadoIndex = -1
        handleAtivo = HandleEstudo.NENHUM
        arrastandoEstudo = false
    }

    fun listarEstudosDoAtivo(simbolo: String): List<EstudoDesenhado> = estudosPorAtivo[simbolo.uppercase(Locale.US)]?.toList().orEmpty()

    fun desfazerUltimoEstudo(simbolo: String) {
        val lista = estudosPorAtivo[simbolo.uppercase(Locale.US)] ?: return
        if (lista.isNotEmpty()) lista.removeAt(lista.lastIndex)
        rascunhoAtual = null
        limparSelecao()
    }

    fun removerEstudo(simbolo: String, index: Int) {
        val chave = simbolo.uppercase(Locale.US)
        val lista = estudosPorAtivo[chave] ?: return
        if (index !in lista.indices) return
        lista.removeAt(index)
        rascunhoAtual = null
        if (selecionadoSimbolo == chave) limparSelecao()
        if (lista.isEmpty()) estudosPorAtivo.remove(chave)
    }

    fun removerEstudoPorId(simbolo: String, id: String) {
        val chave = simbolo.uppercase(Locale.US)
        val lista = estudosPorAtivo[chave] ?: return
        val idx = lista.indexOfFirst { it.id == id }
        if (idx < 0) return
        lista.removeAt(idx)
        rascunhoAtual = null
        if (selecionadoSimbolo == chave) limparSelecao()
        if (lista.isEmpty()) estudosPorAtivo.remove(chave)
    }

    fun limparEstudosDoAtivo(simbolo: String) {
        estudosPorAtivo[simbolo.uppercase(Locale.US)]?.clear()
        rascunhoAtual = null
        miraIdx = -1
        limparSelecao()
    }

    fun excluirSelecionado(simbolo: String) {
        val chave = simbolo.uppercase(Locale.US)
        val lista = estudosPorAtivo[chave] ?: return
        if (selecionadoIndex in lista.indices) lista.removeAt(selecionadoIndex)
        limparSelecao()
    }

    fun ciclarCorSelecionado(simbolo: String) {
        val lista = estudosPorAtivo[simbolo.uppercase(Locale.US)] ?: return
        val est = lista.getOrNull(selecionadoIndex) ?: return
        val cores = listOf("#00E5FF", "#FF5252", "#00E676", "#FACC15", "#A855F7", "#FFFFFF")
        val idx = (cores.indexOf(est.corHex.uppercase(Locale.US)).let { if (it < 0) 0 else it } + 1) % cores.size
        est.corHex = cores[idx]
    }

    fun obterEstudoSelecionado(simbolo: String): EstudoDesenhado? =
        estudosPorAtivo[simbolo.uppercase(Locale.US)]?.getOrNull(selecionadoIndex)

    fun selecionadoId(simbolo: String): String? = obterEstudoSelecionado(simbolo)?.id

    fun alternarEspessuraEstudoSelecionado(simbolo: String): Boolean {
        val est = obterEstudoSelecionado(simbolo) ?: return false
        est.espessura = when {
            est.espessura < 2.2f -> 2.8f
            est.espessura < 3.8f -> 4.5f
            else -> 1.6f
        }
        return true
    }

    fun clonarEstudoSelecionado(simbolo: String, offsetPreco: Double): Boolean {
        val chave = simbolo.uppercase(Locale.US)
        val lista = estudosPorAtivo[chave] ?: return false
        val atual = obterEstudoSelecionado(simbolo) ?: return false
        val delta = if (offsetPreco != 0.0) offsetPreco else abs(atual.preco1 * 0.002).coerceAtLeast(0.0005)
        val clone = atual.copy(
            id = "EST_${System.nanoTime()}",
            idx1 = atual.idx1 + 2,
            idx2 = atual.idx2 + 2,
            idx3 = atual.idx3 + 2,
            preco1 = atual.preco1 - delta,
            preco2 = atual.preco2 - delta,
            preco3 = if (atual.preco3 != 0.0) atual.preco3 - delta else 0.0,
            pontosExtras = atual.pontosExtras.map { (it.first + 2) to (it.second - delta) }.toMutableList()
        )
        lista.add(clone)
        selecionadoSimbolo = chave
        selecionadoIndex = lista.lastIndex
        return true
    }

    fun excluirEstudoSelecionado(simbolo: String): Boolean {
        val chave = simbolo.uppercase(Locale.US)
        val lista = estudosPorAtivo[chave] ?: return false
        if (selecionadoIndex !in lista.indices) return false
        lista.removeAt(selecionadoIndex)
        limparSelecao()
        return true
    }

    /** Atalho estilo XM: ativa uma ferramenta (limpa seleção/rascunho ao trocar). */
    fun selecionarFerramenta(tipo: FerramentaEstudoGrafico) {
        ferramentaAtiva = tipo
        rascunhoAtual = null
        handleAtivo = HandleEstudo.NENHUM
        arrastandoEstudo = false
        if (tipo != FerramentaEstudoGrafico.NAVEGAR) limparSelecao()
    }

    /** Exclui o estudo selecionado (qualquer ativo) — atalho da lixeira/dock XM. */
    fun excluirEstudoSelecionado(): Boolean = excluirEstudoSelecionado(selecionadoSimbolo)

    /** Alias estilo XM para [limparEstudosDoAtivo]. */
    fun limparEstudosDoSimbolo(simbolo: String) = limparEstudosDoAtivo(simbolo)

    /** Plota automaticamente Suporte, Resistência e Linha de Tendência reais a partir dos candles. */
    fun criarSetupAutomatico(
        simbolo: String,
        highs: List<Double>,
        lows: List<Double>,
        closes: List<Double>
    ): String {
        val n = minOf(highs.size, lows.size, closes.size)
        if (n < 10) return "Aguardando candles para gerar setup."
        val chave = simbolo.uppercase(Locale.US)
        val lista = estudosPorAtivo.getOrPut(chave) { mutableListOf() }
        val ini = (n - 40).coerceAtLeast(0)
        var maxIdx = ini
        var minIdx = ini
        for (i in ini until n) {
            if (highs[i] > highs[maxIdx]) maxIdx = i
            if (lows[i] < lows[minIdx]) minIdx = i
        }
        val res = highs[maxIdx]
        val sup = lows[minIdx]
        lista.add(EstudoDesenhado(tipo = FerramentaEstudoGrafico.LINHA_HORIZONTAL, idx1 = maxIdx, preco1 = res, idx2 = n - 1, preco2 = res, corHex = "#FF5252"))
        lista.add(EstudoDesenhado(tipo = FerramentaEstudoGrafico.LINHA_HORIZONTAL, idx1 = minIdx, preco1 = sup, idx2 = n - 1, preco2 = sup, corHex = "#00E676"))
        lista.add(EstudoDesenhado(tipo = FerramentaEstudoGrafico.LINHA_TENDENCIA, idx1 = minIdx, preco1 = sup, idx2 = n + 6, preco2 = closes.last(), corHex = "#00E5FF"))
        selecionadoSimbolo = chave
        selecionadoIndex = lista.lastIndex
        return "Setup plotado: Resistência ${formatPreco(res)} · Suporte ${formatPreco(sup)} · LTA."
    }

    fun abrirEditorPrecoExato(context: Context, simbolo: String, onAtualizado: () -> Unit) {
        val est = obterEstudoSelecionado(simbolo) ?: return
        val edt = android.widget.EditText(context).apply {
            setText(if (est.preco1 >= 100.0) String.format(Locale.US, "%.2f", est.preco1) else String.format(Locale.US, "%.5f", est.preco1))
            hint = "Preço exato (ex: 98500.00)"
        }
        android.app.AlertDialog.Builder(context)
            .setTitle("Editar Preço Exato · ${est.tipo.nome}")
            .setView(edt)
            .setPositiveButton("Aplicar") { _, _ ->
                val novo = edt.text.toString().replace(",", ".").toDoubleOrNull()
                if (novo != null && novo > 0.0) {
                    val delta = novo - est.preco1
                    est.preco1 = novo
                    est.preco2 += delta
                    if (est.preco3 != 0.0) est.preco3 += delta
                    onAtualizado()
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    var ultimoToqueX: Float = -1f
    var ultimoToqueY: Float = -1f
    var arrastandoEstudo: Boolean = false

    /**
     * Mapeamento 100% livre (360°, qualquer largura/altura):
     * Não prende X em `0..highs.lastIndex` nem Y em `minPreco..maxPreco`,
     * permitindo inclinar linhas em 60°/85° e estender para o futuro ou fora da janela.
     */
    private fun mapTouchLivre(
        event: MotionEvent,
        startIdx: Int,
        endIdx: Int,
        minPreco: Double,
        maxPreco: Double,
        highs: List<Double>,
        lows: List<Double>,
        opens: List<Double> = emptyList(),
        closes: List<Double> = emptyList(),
        left: Float,
        top: Float,
        right: Float,
        bottom: Float
    ): Pair<Int, Double> {
        val chartW = (right - left).coerceAtLeast(1f)
        val chartH = (bottom - top).coerceAtLeast(1f)
        val visCount = (endIdx - startIdx).coerceAtLeast(1)
        val idxLivre = startIdx + (((event.x - left) / chartW) * visCount).roundToInt()
        var precoLivre = (maxPreco - (((event.y - top) / chartH) * (maxPreco - minPreco)))
            .coerceAtLeast(0.0000001)
        val range = (maxPreco - minPreco)
        if (snapMagneticoAtivo && handleAtivo != HandleEstudo.CORPO && range > 0.0 &&
            idxLivre in highs.indices && idxLivre in lows.indices
        ) {
            // Snap magnético OHLC: encaixa em Máxima, Mínima, Abertura ou Fechamento
            // da vela mais próxima quando o toque está perto da ponta no eixo de preço.
            val pxRange = range
            fun yDaLinha(preco: Double): Float =
                bottom - (((preco - minPreco) / pxRange).toFloat() * chartH)
            val candidatos = arrayOf(
                highs[idxLivre] to yDaLinha(highs[idxLivre]),
                lows[idxLivre] to yDaLinha(lows[idxLivre]),
                (opens.getOrNull(idxLivre) ?: closes.getOrElse(idxLivre) { highs[idxLivre] }) to
                    yDaLinha(opens.getOrNull(idxLivre) ?: closes.getOrElse(idxLivre) { highs[idxLivre] }),
                (closes.getOrNull(idxLivre) ?: highs[idxLivre]) to
                    yDaLinha(closes.getOrNull(idxLivre) ?: highs[idxLivre])
            )
            var melhorPreco = precoLivre
            var menorDist = 22f
            for ((p, yLinha) in candidatos) {
                val dist = abs(event.y - yLinha)
                if (p.isFinite() && p > 0.0 && dist < menorDist) {
                    menorDist = dist
                    melhorPreco = p
                }
            }
            precoLivre = melhorPreco
        }
        return idxLivre to precoLivre
    }

    private fun idxParaX(idx: Int, startIdx: Int, visCount: Int, left: Float, chartW: Float): Float =
        left + ((idx - startIdx + 0.5f) / visCount) * chartW

    private fun precoParaY(p: Double, minPreco: Double, maxPreco: Double, top: Float, chartH: Float): Float =
        (top + chartH) - (((p - minPreco) / (maxPreco - minPreco)).toFloat() * chartH)

    private fun hitHandle(x: Float, y: Float, hx: Float, hy: Float, r: Float = 72f): Boolean =
        kotlin.math.hypot((x - hx).toDouble(), (y - hy).toDouble()) <= r

    private fun distSegmento(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val dx = bx - ax; val dy = by - ay
        val len2 = dx * dx + dy * dy
        val t = if (len2 == 0f) 0f else (((px - ax) * dx + (py - ay) * dy) / len2).coerceIn(0f, 1f)
        val cx = ax + t * dx; val cy = ay + t * dy
        return kotlin.math.hypot((px - cx).toDouble(), (py - cy).toDouble()).toFloat()
    }

    private fun encontrarHit(
        lista: List<EstudoDesenhado>, x: Float, y: Float,
        startIdx: Int, visCount: Int, minPreco: Double, maxPreco: Double,
        left: Float, top: Float, chartW: Float, chartH: Float
    ): Pair<Int, HandleEstudo> {
        // 1º: Prioridade absoluta às alças das pontas (P1 / P2) para girar ângulos livres
        for (i in lista.indices.reversed()) {
            val e = lista[i]
            val x1 = idxParaX(e.idx1, startIdx, visCount, left, chartW)
            val y1 = precoParaY(e.preco1, minPreco, maxPreco, top, chartH)
            val x2 = idxParaX(e.idx2, startIdx, visCount, left, chartW)
            val y2 = precoParaY(e.preco2, minPreco, maxPreco, top, chartH)
            if (e.tipo != FerramentaEstudoGrafico.LINHA_HORIZONTAL) {
                if (hitHandle(x, y, x1, y1)) return i to HandleEstudo.P1
                if (hitHandle(x, y, x2, y2)) return i to HandleEstudo.P2
                if ((e.tipo == FerramentaEstudoGrafico.POSICAO_LONG || e.tipo == FerramentaEstudoGrafico.POSICAO_SHORT) && e.preco3 != 0.0) {
                    val y3 = precoParaY(e.preco3, minPreco, maxPreco, top, chartH)
                    if (hitHandle(x, y, x1, y3)) return i to HandleEstudo.P3
                }
                if (e.tipo == FerramentaEstudoGrafico.PITCHFORK_ANDREWS ||
                    e.tipo == FerramentaEstudoGrafico.PITCHFORK_SCHIFF ||
                    e.tipo == FerramentaEstudoGrafico.FIB_EXTENSAO ||
                    e.tipo == FerramentaEstudoGrafico.ONDAS_ELLIOTT ||
                    e.tipo == FerramentaEstudoGrafico.PADRAO_XABCD
                ) {
                    val x3 = idxParaX(e.idx3, startIdx, visCount, left, chartW)
                    val y3 = precoParaY(e.preco3, minPreco, maxPreco, top, chartH)
                    if (hitHandle(x, y, x3, y3)) return i to HandleEstudo.P3
                }
            }
        }
        // 2º: Corpo da linha/caixa apenas se tocou bem em cima (16px) — nunca rouba o pan do gráfico!
        for (i in lista.indices.reversed()) {
            val e = lista[i]
            val x1 = idxParaX(e.idx1, startIdx, visCount, left, chartW)
            val y1 = precoParaY(e.preco1, minPreco, maxPreco, top, chartH)
            val x2 = idxParaX(e.idx2, startIdx, visCount, left, chartW)
            val y2 = precoParaY(e.preco2, minPreco, maxPreco, top, chartH)
            when (e.tipo) {
                FerramentaEstudoGrafico.LINHA_HORIZONTAL -> {
                    if (abs(y - y1) <= 16f) return i to HandleEstudo.CORPO
                }

                FerramentaEstudoGrafico.LINHA_TENDENCIA,
                FerramentaEstudoGrafico.RAIO_TENDENCIA,
                FerramentaEstudoGrafico.FIBONACCI,
                FerramentaEstudoGrafico.CANAL_PARALELO -> {
                    if (distSegmento(x, y, x1, y1, x2, y2) <= 16f) return i to HandleEstudo.CORPO
                }
                FerramentaEstudoGrafico.POSICAO_LONG,
                FerramentaEstudoGrafico.POSICAO_SHORT -> {
                    val y3 = precoParaY(e.preco3, minPreco, maxPreco, top, chartH)
                    val l = min(x1, x2) - 16f; val r = max(x1, x2) + 16f
                    val t = min(y1, min(y2, y3)) - 16f; val b = max(y1, max(y2, y3)) + 16f
                    if (x in l..r && y in t..b) return i to HandleEstudo.CORPO
                }
                FerramentaEstudoGrafico.RETANGULO_ZONA,
                FerramentaEstudoGrafico.SMC_ORDER_BLOCK,
                FerramentaEstudoGrafico.FAIXA_PRECO_TEMPO,
                FerramentaEstudoGrafico.REGUA -> {
                    val l = min(x1, x2); val r = max(x1, x2); val t = min(y1, y2); val b = max(y1, y2)
                    val naBorda = (x in (l - 14f)..(r + 14f) && (abs(y - t) <= 14f || abs(y - b) <= 14f)) ||
                        (y in (t - 14f)..(b + 14f) && (abs(x - l) <= 14f || abs(x - r) <= 14f))
                    if (naBorda) return i to HandleEstudo.CORPO
                }
                FerramentaEstudoGrafico.RAIO_HORIZONTAL -> {
                    if (abs(y - y1) <= 16f) return i to HandleEstudo.CORPO
                }
                FerramentaEstudoGrafico.LINHA_VERTICAL -> {
                    if (abs(x - x1) <= 16f) return i to HandleEstudo.CORPO
                }
                FerramentaEstudoGrafico.CRUZ_POSICAO -> {
                    if (abs(x - x1) <= 16f || abs(y - y1) <= 16f) return i to HandleEstudo.CORPO
                }
                FerramentaEstudoGrafico.LINHA_ESTENDIDA,
                FerramentaEstudoGrafico.LINHA_INFO,
                FerramentaEstudoGrafico.ANGULO_TENDENCIA,
                FerramentaEstudoGrafico.SETA_DIRECAO,
                FerramentaEstudoGrafico.CANAL_REGRESSAO,
                FerramentaEstudoGrafico.PITCHFORK_ANDREWS,
                FerramentaEstudoGrafico.PITCHFORK_SCHIFF,
                FerramentaEstudoGrafico.FIB_EXTENSAO,
                FerramentaEstudoGrafico.FIB_FAN,
                FerramentaEstudoGrafico.GANN_FAN,
                FerramentaEstudoGrafico.ONDAS_ELLIOTT,
                FerramentaEstudoGrafico.PADRAO_XABCD,
                FerramentaEstudoGrafico.VWAP_ANCORADO,
                FerramentaEstudoGrafico.TEXTO_CALLOUT -> {
                    if (distSegmento(x, y, x1, y1, x2, y2) <= 16f) return i to HandleEstudo.CORPO
                }
                else -> {}
            }
        }
        return -1 to HandleEstudo.NENHUM
    }

    fun processarToqueSelecaoOuEdicao(
        event: MotionEvent,
        simbolo: String,
        startIdx: Int,
        endIdx: Int,
        minPreco: Double,
        maxPreco: Double,
        highs: List<Double>,
        lows: List<Double>,
        opens: List<Double> = emptyList(),
        closes: List<Double> = emptyList(),
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        onEstadoMudou: () -> Unit
    ): Boolean {
        val chave = simbolo.uppercase(Locale.US)
        val lista = estudosPorAtivo[chave] ?: return false
        if (maxPreco <= minPreco || endIdx <= startIdx) return false
        // Pinch (2º dedo): aborta imediatamente qualquer arrasto de estudo para não arrastar linhas junto com o zoom
        if (event.actionMasked == MotionEvent.ACTION_POINTER_DOWN || event.pointerCount >= 2) {
            if (handleAtivo != HandleEstudo.NENHUM || arrastandoEstudo) {
                handleAtivo = HandleEstudo.NENHUM
                arrastandoEstudo = false
                onEstadoMudou()
            }
            return false
        }
        val chartW = (right - left).coerceAtLeast(1f)
        val chartH = (bottom - top).coerceAtLeast(1f)
        val visCount = (endIdx - startIdx).coerceAtLeast(1)
        val (idxLivre, precoLivre) = mapTouchLivre(event, startIdx, endIdx, minPreco, maxPreco, highs, lows, opens, closes, left, top, right, bottom)
        ultimoToqueX = event.x
        ultimoToqueY = event.y

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                handleAtivo = HandleEstudo.NENHUM
                arrastandoEstudo = false
                val (hitIdx, hitHandle) = encontrarHit(lista, event.x, event.y, startIdx, visCount, minPreco, maxPreco, left, top, chartW, chartH)
                if (hitIdx >= 0) {
                    selecionadoSimbolo = chave
                    selecionadoIndex = hitIdx
                    handleAtivo = hitHandle
                    arrastandoEstudo = hitHandle != HandleEstudo.NENHUM
                    dragUltimoIdx = idxLivre
                    dragUltimoPreco = precoLivre
                    onEstadoMudou()
                    return true
                } else {
                    if (selecionadoIndex >= 0) {
                        limparSelecao()
                        onEstadoMudou()
                    }
                    return false
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (handleAtivo == HandleEstudo.NENHUM || !arrastandoEstudo) return false
                val est = lista.getOrNull(selecionadoIndex) ?: run {
                    handleAtivo = HandleEstudo.NENHUM
                    arrastandoEstudo = false
                    return false
                }
                val dIdx = idxLivre - dragUltimoIdx
                val dPreco = precoLivre - dragUltimoPreco
                when (handleAtivo) {
                    HandleEstudo.P1 -> { est.idx1 = idxLivre; est.preco1 = precoLivre }
                    HandleEstudo.P2 -> { est.idx2 = idxLivre; est.preco2 = precoLivre }
                    HandleEstudo.P3 -> {
                        if (est.tipo == FerramentaEstudoGrafico.POSICAO_LONG || est.tipo == FerramentaEstudoGrafico.POSICAO_SHORT) {
                            est.preco3 = precoLivre
                        } else {
                            est.idx3 = idxLivre; est.preco3 = precoLivre
                        }
                    }
                    HandleEstudo.CORPO -> {
                        est.idx1 += dIdx; est.idx2 += dIdx; est.idx3 += dIdx
                        est.preco1 += dPreco; est.preco2 += dPreco
                        if (est.preco3 != 0.0) est.preco3 += dPreco
                        for (k in est.pontosExtras.indices) {
                            val pt = est.pontosExtras[k]
                            est.pontosExtras[k] = (pt.first + dIdx) to (pt.second + dPreco)
                        }
                    }
                    HandleEstudo.NENHUM -> {}
                }
                dragUltimoIdx = idxLivre
                dragUltimoPreco = precoLivre
                onEstadoMudou()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val estavaArrastando = handleAtivo != HandleEstudo.NENHUM || arrastandoEstudo
                handleAtivo = HandleEstudo.NENHUM
                arrastandoEstudo = false
                if (estavaArrastando) {
                    onEstadoMudou()
                    return true
                }
            }
        }
        return false
    }

    fun processarToqueEstudo(
        event: MotionEvent,
        simbolo: String,
        startIdx: Int,
        endIdx: Int,
        minPreco: Double,
        maxPreco: Double,
        highs: List<Double>,
        lows: List<Double>,
        opens: List<Double> = emptyList(),
        closes: List<Double> = emptyList(),
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        onEstadoMudou: () -> Unit
    ): Boolean {
        if (ferramentaAtiva == FerramentaEstudoGrafico.NAVEGAR) {
            return processarToqueSelecaoOuEdicao(
                event, simbolo, startIdx, endIdx, minPreco, maxPreco, highs, lows,
                opens, closes, left, top, right, bottom, onEstadoMudou
            )
        }
        if (maxPreco <= minPreco || endIdx <= startIdx) return false
        val (idxLivre, precoLivre) = mapTouchLivre(event, startIdx, endIdx, minPreco, maxPreco, highs, lows, opens, closes, left, top, right, bottom)

        if (ferramentaAtiva == FerramentaEstudoGrafico.MIRA_OHLC) {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    miraIdx = idxLivre; miraPreco = precoLivre
                    miraAnchorIdx = idxLivre; miraAnchorPreco = precoLivre
                    onEstadoMudou()
                }
                MotionEvent.ACTION_MOVE -> { miraIdx = idxLivre; miraPreco = precoLivre; onEstadoMudou() }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { onEstadoMudou() }
            }
            return true
        }

        val chave = simbolo.uppercase(Locale.US)
        val lista = estudosPorAtivo.getOrPut(chave) { mutableListOf() }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!ferramentaAtiva.exigeDoisPontos) {
                    when (ferramentaAtiva) {
                        FerramentaEstudoGrafico.POSICAO_LONG, FerramentaEstudoGrafico.POSICAO_SHORT -> {
                            val ehLong = ferramentaAtiva == FerramentaEstudoGrafico.POSICAO_LONG
                            val entrada = precoLivre.coerceAtLeast(0.0000001)
                            val deltaInicial = (maxPreco - minPreco).coerceAtLeast(abs(entrada) * 0.001).coerceAtLeast(0.0001) * 0.08
                            val stop = if (ehLong) entrada - deltaInicial else entrada + deltaInicial
                            val tp = if (ehLong) entrada + deltaInicial * 2.5 else entrada - deltaInicial * 2.5
                            val idxFim = min(max(0, highs.size - 1), idxLivre + 12)
                            lista.add(
                                EstudoDesenhado(
                                    tipo = ferramentaAtiva,
                                    idx1 = idxLivre,
                                    preco1 = entrada,
                                    idx2 = idxFim,
                                    preco2 = tp,
                                    preco3 = stop,
                                    corHex = if (ehLong) "#00E676" else "#FF1744"
                                )
                            )
                        }
                        else -> {
                            // 1 ponto: Horizontal/Raio H/Vertical/Cruz/AVWAP/Callout (tipo = ferramenta ativa)
                            lista.add(EstudoDesenhado(tipo = ferramentaAtiva, idx1 = idxLivre, preco1 = precoLivre, idx2 = idxLivre, preco2 = precoLivre, corHex = corDesenhoAtual))
                        }
                    }
                    selecionadoSimbolo = chave; selecionadoIndex = lista.lastIndex
                    ferramentaAtiva = FerramentaEstudoGrafico.NAVEGAR
                    onEstadoMudou()
                } else {
                    val rasc = EstudoDesenhado(tipo = ferramentaAtiva, idx1 = idxLivre, preco1 = precoLivre, idx2 = idxLivre, preco2 = precoLivre, corHex = corDesenhoAtual)
                    val rangeCriacao = (maxPreco - minPreco).coerceAtLeast(0.0000001)
                    when (ferramentaAtiva) {
                        FerramentaEstudoGrafico.PITCHFORK_ANDREWS,
                        FerramentaEstudoGrafico.PITCHFORK_SCHIFF,
                        FerramentaEstudoGrafico.FIB_EXTENSAO -> {
                            rasc.preco3 = precoLivre + rangeCriacao * 0.08
                            rasc.idx3 = idxLivre
                        }
                        FerramentaEstudoGrafico.ONDAS_ELLIOTT,
                        FerramentaEstudoGrafico.PADRAO_XABCD -> {
                            val step = maxOf(2, (endIdx - startIdx).coerceAtLeast(1) / 14)
                            rasc.idx2 = idxLivre + step; rasc.preco2 = precoLivre + rangeCriacao * 0.12
                            rasc.idx3 = idxLivre + step * 2; rasc.preco3 = precoLivre + rangeCriacao * 0.04
                            rasc.pontosExtras.add((idxLivre + step * 3) to (precoLivre + rangeCriacao * 0.18))
                            rasc.pontosExtras.add((idxLivre + step * 4) to (precoLivre + rangeCriacao * 0.09))
                        }
                        else -> {}
                    }
                    rascunhoAtual = rasc
                    onEstadoMudou()
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                rascunhoAtual?.let { r -> r.idx2 = idxLivre; r.preco2 = precoLivre; onEstadoMudou() }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                rascunhoAtual?.let { r ->
                    r.idx2 = idxLivre; r.preco2 = precoLivre
                    lista.add(r)
                    selecionadoSimbolo = chave; selecionadoIndex = lista.lastIndex
                    rascunhoAtual = null
                    ferramentaAtiva = FerramentaEstudoGrafico.NAVEGAR
                    onEstadoMudou()
                }
                return true
            }
        }
        return true
    }

    fun desenharEstudosNoCanvas(
        canvas: Canvas,
        simbolo: String,
        startIdx: Int,
        endIdx: Int,
        minPreco: Double,
        maxPreco: Double,
        opens: List<Double>,
        highs: List<Double>,
        lows: List<Double>,
        closes: List<Double>,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        volumes: List<Double> = emptyList()
    ) {
        if (maxPreco <= minPreco || endIdx <= startIdx) return
        val chartW = right - left
        val chartH = bottom - top
        val visCount = (endIdx - startIdx).coerceAtLeast(1)
        // Sem clamp em yOf: permite desenhar linhas diagonais/60° perfeitamente retas mesmo quando uma ponta sai da tela
        fun xOf(idx: Int): Float = idxParaX(idx, startIdx, visCount, left, chartW)
        fun yOf(p: Double): Float = precoParaY(p, minPreco, maxPreco, top, chartH)

        canvas.save()
        canvas.clipRect(left, top, right, bottom)

        val chave = simbolo.uppercase(Locale.US)
        val lista = estudosPorAtivo[chave].orEmpty()
        val todos = lista + listOfNotNull(rascunhoAtual)

        for ((i, est) in todos.withIndex()) {
            val cor = try { Color.parseColor(est.corHex) } catch (_: Exception) { Color.CYAN }
            val sel = (est !== rascunhoAtual && i == selecionadoIndex && selecionadoSimbolo == chave)
            paintLinha.color = cor
            paintLinha.strokeWidth = if (sel) (est.espessura + 0.8f) else est.espessura
            paintLinha.pathEffect = null
            val x1 = xOf(est.idx1); val y1 = yOf(est.preco1)
            val x2 = xOf(est.idx2); val y2 = yOf(est.preco2)

            when (est.tipo) {
                FerramentaEstudoGrafico.LINHA_HORIZONTAL -> {
                    if (y1 in (top - 20f)..(bottom + 20f)) {
                        val precoAtual = closes.lastOrNull() ?: 0.0
                        val distPct = if (precoAtual > 0.0) ((est.preco1 - precoAtual) / precoAtual) * 100.0 else 0.0
                        val distPips = if (precoAtual > 0.0) (est.preco1 - precoAtual) / tamanhoPip(simbolo, precoAtual) else 0.0
                        val rangeAqui = maxPreco - minPreco
                        val tocando = precoAtual > 0.0 && abs(precoAtual - est.preco1) <= (rangeAqui * 0.002).coerceAtLeast(1e-9)
                        val corLinhaSalva = paintLinha.color
                        val espSalva = paintLinha.strokeWidth
                        if (tocando) { paintLinha.color = Color.parseColor("#FACC15"); paintLinha.strokeWidth += 1.4f }
                        canvas.drawLine(left, y1, right, y1, paintLinha)
                        paintLinha.color = corLinhaSalva
                        paintLinha.strokeWidth = espSalva

                        // Tag no eixo direito + distância % e pips/pontos até o preço atual + alerta ao tocar.
                        paintTexto.textSize = 20f
                        paintTexto.color = if (tocando) Color.parseColor("#FACC15") else cor
                        val rotulo = String.format(Locale.US, "%s %+.2f%% %+d p", formatPreco(est.preco1), distPct, distPips.roundToInt())
                        val larguraTag = paintTexto.measureText(rotulo) + 16f
                        val tagLeft = right - 6f - larguraTag
                        paintFill.color = if (tocando) Color.argb(235, 60, 45, 5) else Color.argb(235, 10, 16, 29)
                        rectTmp.set(tagLeft, y1 - 13f, right - 4f, y1 + 13f)
                        canvas.drawRoundRect(rectTmp, 6f, 6f, paintFill)
                        canvas.drawText(rotulo, tagLeft + 8f, y1 + 5f, paintTexto)
                        if (sel) { desenharAlcaGrande(canvas, left + 22f, y1, cor); desenharAlcaGrande(canvas, right - 22f, y1, cor) }
                    }
                }

                FerramentaEstudoGrafico.LINHA_TENDENCIA, FerramentaEstudoGrafico.RAIO_TENDENCIA -> {
                    var xFim = x2
                    var yFim = y2
                    if (est.tipo == FerramentaEstudoGrafico.RAIO_TENDENCIA && abs(x2 - x1) > 2f) {
                        val m = (y2 - y1) / (x2 - x1)
                        xFim = if (x2 >= x1) right else left
                        yFim = y1 + m * (xFim - x1)
                    }
                    canvas.drawLine(x1, y1, xFim, yFim, paintLinha)
                    if (sel) canvas.drawLine(x1, y1, xFim, yFim, paintSel)
                    if (sel) {
                        val angulo = Math.toDegrees(kotlin.math.atan2((y1 - y2).toDouble(), (x2 - x1).toDouble()))
                        val diffPct = if (est.preco1 != 0.0) ((est.preco2 - est.preco1) / est.preco1) * 100.0 else 0.0
                        val info = String.format(Locale.US, "%+.2f%% · %.1f°", diffPct, angulo)
                        desenharBadge(canvas, (x1 + x2) * 0.5f, min(y1, y2) - 14f, info, cor, top)
                        desenharAlcaGrande(canvas, x1, y1, cor)
                        desenharAlcaGrande(canvas, x2, y2, cor)
                    } else {
                        desenharAlca(canvas, x1, y1, cor)
                        desenharAlca(canvas, x2, y2, cor)
                    }
                }
                FerramentaEstudoGrafico.RETANGULO_ZONA -> {
                    val rLeft = min(x1, x2); val rRight = max(x1, x2)
                    val rTop = min(y1, y2); val rBot = max(y1, y2)
                    paintFill.color = Color.argb(if (sel) 58 else 42, Color.red(cor), Color.green(cor), Color.blue(cor))
                    canvas.drawRect(rLeft, rTop, rRight, rBot, paintFill)
                    canvas.drawRect(rLeft, rTop, rRight, rBot, paintLinha)
                    // Linha média da zona (50% equilibrium).
                    paintSel.color = Color.argb(150, Color.red(cor), Color.green(cor), Color.blue(cor))
                    canvas.drawLine(rLeft, (rTop + rBot) * 0.5f, rRight, (rTop + rBot) * 0.5f, paintSel)
                    if (sel) {
                        paintSel.color = Color.WHITE
                        canvas.drawRect(rLeft, rTop, rRight, rBot, paintSel)
                        desenharAlcaGrande(canvas, x1, y1, cor)
                        desenharAlcaGrande(canvas, x2, y2, cor)
                    } else {
                        desenharAlca(canvas, x1, y1, cor)
                        desenharAlca(canvas, x2, y2, cor)
                    }
                }
                FerramentaEstudoGrafico.FIBONACCI -> {
                    val xMin = min(x1, x2)
                    val xMax = max(x2, max(x1 + 120f, right - 65f))
                    val niveis = listOf(0.0, 0.236, 0.382, 0.5, 0.618, 0.786, 1.0)
                    val coresNiveis = listOf("#94A3B8", "#F87171", "#FBBF24", "#34D399", "#38BDF8", "#A78BFA", "#94A3B8")
                    val diff = est.preco2 - est.preco1
                    // Zona OTE (61.8% - 78.6%) sombreada estilo institucional.
                    val p618 = est.preco1 + diff * 0.618
                    val p786 = est.preco1 + diff * 0.786
                    paintFill.color = Color.argb(32, 56, 189, 248)
                    rectTmp.set(xMin, min(yOf(p618), yOf(p786)), xMax, max(yOf(p618), yOf(p786)))
                    canvas.drawRect(rectTmp, paintFill)
                    // Diagonal guia tracejada.
                    paintSel.color = Color.argb(120, 245, 158, 11)
                    canvas.drawLine(x1, y1, x2, y2, paintSel)
                    for ((ni, nv) in niveis.withIndex()) {
                        val corNv = try { Color.parseColor(coresNiveis[ni]) } catch (_: Exception) { cor }
                        val pNv = est.preco1 + diff * nv
                        val yNv = yOf(pNv)
                        paintLinha.color = corNv
                        paintLinha.strokeWidth = if (nv == 0.5 || nv == 0.618) 2.6f else 1.5f
                        canvas.drawLine(xMin, yNv, xMax, yNv, paintLinha)
                        paintTexto.textSize = 20f; paintTexto.color = corNv
                        canvas.drawText(String.format(Locale.US, "%.1f%% (%s)", nv * 100, formatPreco(pNv)), xMin + 6f, yNv - 4f, paintTexto)
                    }
                    paintLinha.strokeWidth = if (sel) (est.espessura + 0.8f) else est.espessura
                    paintLinha.color = cor
                    if (sel) {
                        paintSel.color = Color.WHITE
                        canvas.drawRect(xMin, min(y1, y2), xMax, max(y1, y2), paintSel)
                        desenharAlcaGrande(canvas, x1, y1, cor)
                        desenharAlcaGrande(canvas, x2, y2, cor)
                    } else {
                        desenharAlca(canvas, x1, y1, cor)
                        desenharAlca(canvas, x2, y2, cor)
                    }
                }
                FerramentaEstudoGrafico.CANAL_PARALELO -> {
                    val dxC = x2 - x1
                    val dyC = y2 - y1
                    val lenC = kotlin.math.hypot(dxC.toDouble(), dyC.toDouble()).toFloat().coerceAtLeast(1f)
                    val offset = max(24f, lenC * 0.12f)
                    val nx = -dyC / lenC * offset
                    val ny = dxC / lenC * offset
                    val ax1 = x1 + nx; val ay1 = y1 + ny; val ax2 = x2 + nx; val ay2 = y2 + ny
                    val bx1 = x1 - nx; val by1 = y1 - ny; val bx2 = x2 - nx; val by2 = y2 - ny
                    // Canal equidistante: duas paralelas + linha central tracejada + preenchimento translúcido.
                    canvas.drawLine(ax1, ay1, ax2, ay2, paintLinha)
                    canvas.drawLine(bx1, by1, bx2, by2, paintLinha)
                    canalPathTmp.reset()
                    canalPathTmp.moveTo(ax1, ay1); canalPathTmp.lineTo(ax2, ay2)
                    canalPathTmp.lineTo(bx2, by2); canalPathTmp.lineTo(bx1, by1); canalPathTmp.close()
                    paintFill.color = Color.argb(30, Color.red(cor), Color.green(cor), Color.blue(cor))
                    canvas.drawPath(canalPathTmp, paintFill)
                    paintSel.color = Color.argb(150, Color.red(cor), Color.green(cor), Color.blue(cor))
                    canvas.drawLine(x1, y1, x2, y2, paintSel)
                    if (sel) {
                        desenharAlcaGrande(canvas, x1, y1, cor)
                        desenharAlcaGrande(canvas, x2, y2, cor)
                    } else {
                        desenharAlca(canvas, x1, y1, cor)
                        desenharAlca(canvas, x2, y2, cor)
                    }
                }
                FerramentaEstudoGrafico.REGUA -> {
                    paintFill.color = Color.argb(48, Color.red(cor), Color.green(cor), Color.blue(cor))
                    canvas.drawRect(min(x1, x2), min(y1, y2), max(x1, x2), max(y1, y2), paintFill)
                    paintSel.color = cor
                    canvas.drawRect(min(x1, x2), min(y1, y2), max(x1, x2), max(y1, y2), paintSel)
                    val delta = est.preco2 - est.preco1
                    val pct = if (est.preco1 != 0.0) (delta / est.preco1) * 100.0 else 0.0
                    val velas = abs(est.idx2 - est.idx1) + 1
                    val info = String.format(Locale.US, "%s%.2f (%.2f%%) · %dv", if (delta >= 0) "+" else "", delta, pct, velas)
                    paintFill.color = Color.argb(215, 10, 16, 29)
                    val lblY = (min(y1, y2) - 4f).coerceAtLeast(top + 36f)
                    rectTmp.set(min(x1, x2) + 4f, lblY - 30f, min(x1, x2) + 300f, lblY)
                    canvas.drawRoundRect(rectTmp, 6f, 6f, paintFill)
                    paintTexto.textSize = 19f; paintTexto.color = Color.WHITE
                    canvas.drawText(info, min(x1, x2) + 12f, lblY - 7f, paintTexto)
                    if (sel) {
                        desenharAlcaGrande(canvas, x1, y1, cor)
                        desenharAlcaGrande(canvas, x2, y2, cor)
                    } else {
                        desenharAlca(canvas, x1, y1, cor)
                        desenharAlca(canvas, x2, y2, cor)
                    }
                }
                FerramentaEstudoGrafico.POSICAO_LONG, FerramentaEstudoGrafico.POSICAO_SHORT -> {
                    val l = min(x1, x2)
                    val r = max(x2, x1 + 90f)
                    val ySl = yOf(est.preco3)
                    // Zona de lucro (verde) e de stop (vermelho), entrada no meio.
                    paintFill.color = Color.argb(55, 0, 230, 118)
                    rectTmp.set(l, min(y1, y2), r, max(y1, y2))
                    canvas.drawRect(rectTmp, paintFill)
                    paintFill.color = Color.argb(55, 255, 23, 68)
                    rectTmp.set(l, min(y1, ySl), r, max(y1, ySl))
                    canvas.drawRect(rectTmp, paintFill)
                    paintLinha.color = Color.WHITE
                    paintLinha.strokeWidth = 2.4f
                    canvas.drawLine(l, y1, r, y1, paintLinha)
                    val risco = abs(est.preco1 - est.preco3).coerceAtLeast(0.0000001)
                    val retorno = abs(est.preco2 - est.preco1)
                    val rr = retorno / risco
                    val pctTp = if (est.preco1 != 0.0) ((est.preco2 - est.preco1) / est.preco1) * 100.0 else 0.0
                    val pctSl = if (est.preco1 != 0.0) ((est.preco3 - est.preco1) / est.preco1) * 100.0 else 0.0
                    desenharBadge(
                        canvas, (l + r) * 0.5f, y1 - 8f,
                        String.format(Locale.US, "R/R 1:%.2f · TP %+.2f%% · SL %+.2f%%", rr, pctTp, pctSl),
                        if (est.tipo == FerramentaEstudoGrafico.POSICAO_LONG) Color.parseColor("#00E676") else Color.parseColor("#FF1744"),
                        top, right
                    )
                    val corTp = Color.parseColor("#00E676")
                    val corSl = Color.parseColor("#FF1744")
                    if (sel) {
                        desenharAlcaGrande(canvas, x1, y1, Color.WHITE)
                        desenharAlcaGrande(canvas, x2, y2, corTp)
                        desenharAlcaGrande(canvas, x1, ySl, corSl)
                    } else {
                        desenharAlca(canvas, x1, y1, Color.WHITE)
                        desenharAlca(canvas, x2, y2, corTp)
                        desenharAlca(canvas, x1, ySl, corSl)
                    }
                }
                else -> {}
            }
        }

        if (ferramentaAtiva == FerramentaEstudoGrafico.MIRA_OHLC && closes.isNotEmpty()) {
            val idxSafe = miraIdx.coerceIn(0, closes.lastIndex)
            val mx = xOf(idxSafe).coerceIn(left, right)
            val my = yOf(miraPreco).coerceIn(top, bottom)
            paintLinha.color = Color.argb(170, 226, 232, 240)
            paintLinha.strokeWidth = 1.6f
            paintLinha.pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
            canvas.drawLine(mx, top, mx, bottom, paintLinha)
            canvas.drawLine(left, my, right, my, paintLinha)
            paintLinha.pathEffect = null
            val o = opens.getOrElse(idxSafe) { closes[idxSafe] }
            val h = highs.getOrElse(idxSafe) { closes[idxSafe] }
            val l = lows.getOrElse(idxSafe) { closes[idxSafe] }
            val c = closes[idxSafe]
            val fmt = if (abs(c) >= 100.0) "%.2f" else "%.5f"
            val info = String.format(Locale.US, "O:$fmt H:$fmt L:$fmt C:$fmt", o, h, l, c)
            paintFill.color = Color.argb(215, 10, 16, 29)
            val tw = paintTexto.apply { textSize = 22f }.measureText(info)
            rectTmp.set(left + 8f, top + 8f, left + 18f + tw, top + 42f)
            canvas.drawRoundRect(rectTmp, 8f, 8f, paintFill)
            paintTexto.color = Color.parseColor("#00E5FF")
            canvas.drawText(info, left + 14f, top + 32f, paintTexto)

            // Estágio 2 (MT5): medição entre a âncora do DOWN e a mira atual.
            if (miraAnchorIdx in closes.indices && (miraAnchorIdx != idxSafe || miraPreco != miraAnchorPreco)) {
                val ax = xOf(miraAnchorIdx).coerceIn(left, right)
                val ay = yOf(miraAnchorPreco).coerceIn(top, bottom)
                paintLinha.color = Color.argb(200, 0, 229, 255)
                paintLinha.strokeWidth = 1.8f
                paintLinha.pathEffect = DashPathEffect(floatArrayOf(8f, 6f), 0f)
                canvas.drawLine(ax, ay, mx, my, paintLinha)
                paintLinha.pathEffect = null
                val dPreco = closes[idxSafe] - closes[miraAnchorIdx]
                val pctMed = if (closes[miraAnchorIdx] != 0.0) dPreco / closes[miraAnchorIdx] * 100.0 else 0.0
                val velasMed = abs(idxSafe - miraAnchorIdx)
                val txtMed = String.format(Locale.US, "Δ %+.2f%% · Δ %d velas", pctMed, velasMed)
                desenharBadge(canvas, (ax + mx) * 0.5f, min(ay, my) - 10f, txtMed, Color.parseColor("#00E5FF"), top)
            }
        }

        canvas.restore()
    }

    private fun desenharAlcaGrande(canvas: Canvas, x: Float, y: Float, cor: Int) {
        paintAlca.color = Color.argb(85, Color.red(cor), Color.green(cor), Color.blue(cor))
        canvas.drawCircle(x, y, 24f, paintAlca)
        paintAlca.color = Color.WHITE; canvas.drawCircle(x, y, 12f, paintAlca)
        paintAlca.color = cor; canvas.drawCircle(x, y, 8f, paintAlca)
    }

    private fun desenharAlca(canvas: Canvas, x: Float, y: Float, cor: Int) {
        paintAlca.color = Color.WHITE; canvas.drawCircle(x, y, 9f, paintAlca)
        paintAlca.color = cor; canvas.drawCircle(x, y, 6f, paintAlca)
    }

    /** Tamanho de pip/ponto aproximado por símbolo (JPY/Forex/XAU/XAG/crypto). */
    private fun tamanhoPip(simbolo: String, precoRef: Double): Double {
        val s = simbolo.uppercase(Locale.US).replace("-", "").replace("/", "").replace("_", "")
        val base = if (precoRef.isFinite() && precoRef > 0.0) precoRef else 1.0
        return when {
            s.contains("JPY") -> 0.01
            s.startsWith("XAU") || s.contains("GOLD") || s.startsWith("OURO") -> 0.01
            s.startsWith("XAG") || s.startsWith("PRATA") -> 0.001
            s.endsWith("USDT") || s.endsWith("USD") || s.endsWith("USDC") -> when {
                s.startsWith("BTC") || s.startsWith("ETH") || s.startsWith("SOL") || s.startsWith("BNB") -> 1.0
                else -> if (base >= 1000.0) 1.0 else if (base >= 1.0) 0.01 else 0.0001
            }
            // Forex típico (EURUSD, GBPUSD, USDJPY tratado acima, etc.)
            s.length == 6 -> 0.0001
            else -> if (base >= 1000.0) 0.01 else if (base >= 1.0) 0.0001 else 0.00001
        }
    }

    /** Badge compacto (fundo arredondado + texto) para etiquetas de medida sobre objetos. */
    private fun desenharBadge(canvas: Canvas, xCenter: Float, yBase: Float, texto: String, cor: Int, top: Float, limiteDir: Float = Float.POSITIVE_INFINITY) {
        paintTexto.textSize = 19f
        val tw = paintTexto.measureText(texto)
        val padH = 10f
        val h = 28f
        // Nunca deixar o badge vazar para baixo do eixo/calor lateral direito:
        // em caixas perto da borda viva o texto era cortado ("TP +20% · SI…").
        val maxLeft = (limiteDir - tw - padH * 2f).coerceAtLeast(4f)
        val left = (xCenter - tw / 2f - padH).coerceIn(4f, maxLeft)
        val right = left + tw + padH * 2
        val yT = (yBase - h).coerceAtLeast(top + 34f)
        paintFill.color = Color.argb(230, 10, 16, 29)
        rectTmp.set(left, yT, right, yT + h)
        canvas.drawRoundRect(rectTmp, 6f, 6f, paintFill)
        paintTexto.color = cor
        canvas.drawText(texto, left + padH, yT + h - 8f, paintTexto)
    }

    private fun formatPreco(p: Double): String = if (abs(p) >= 100) String.format(Locale.US, "%.2f", p) else String.format(Locale.US, "%.5f", p)
}
