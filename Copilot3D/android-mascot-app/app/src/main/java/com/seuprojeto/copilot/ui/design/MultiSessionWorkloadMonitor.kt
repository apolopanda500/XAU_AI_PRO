package com.seuprojeto.copilot.ui.design

import android.app.ActivityManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import java.util.concurrent.ConcurrentHashMap

data class StatusSessaoParalela(
    val sessaoIdx: Int, // 0..4
    val tarefa: String,
    val etapa: String,
    val percentual: Int,
    val etaSegundos: Int,
    val ativa: Boolean,
    val inicioMs: Long
)

/**
 * Monitora simultaneamente as 5 sub-abas do Terminal (Sessão 1/5 a 5/5),
 * exibindo progresso individual, ETA e carga real de memória/CPU do aparelho
 * durante builds pesados.
 */
object MultiSessionWorkloadMonitor {

    private val estados = ConcurrentHashMap<Int, StatusSessaoParalela>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = java.util.concurrent.CopyOnWriteArraySet<() -> Unit>()

    fun registrarListener(l: () -> Unit) {
        listeners.add(l)
    }

    fun removerListener(l: () -> Unit) {
        listeners.remove(l)
    }

    fun iniciarSessao(sessaoIdx: Int, tarefa: String, etapaInicial: String = "Iniciando...") {
        val idx = sessaoIdx.coerceIn(0, 4)
        estados[idx] = StatusSessaoParalela(
            sessaoIdx = idx,
            tarefa = tarefa,
            etapa = etapaInicial,
            percentual = 5,
            etaSegundos = -1,
            ativa = true,
            inicioMs = System.currentTimeMillis()
        )
        notificar()
    }

    fun atualizarSessao(sessaoIdx: Int, percentualRaw: Int, etapa: String) {
        val idx = sessaoIdx.coerceIn(0, 4)
        val atual = estados[idx] ?: return
        val pct = percentualRaw.coerceIn(1, 99)
        val decorridoMs = (System.currentTimeMillis() - atual.inicioMs).coerceAtLeast(100L)
        val totalEstMs = (decorridoMs / (pct / 100.0)).toLong()
        val eta = (((totalEstMs - decorridoMs).coerceAtLeast(0L)) / 1000L).toInt()

        estados[idx] = atual.copy(
            etapa = etapa,
            percentual = pct,
            etaSegundos = eta,
            ativa = true
        )
        notificar()
    }

    fun concluirSessao(sessaoIdx: Int, resumo: String = "Concluído") {
        val idx = sessaoIdx.coerceIn(0, 4)
        val atual = estados[idx] ?: return
        val duracaoSeg = (System.currentTimeMillis() - atual.inicioMs) / 1000.0
        estados[idx] = atual.copy(
            etapa = "$resumo (%.1fs)".format(duracaoSeg),
            percentual = 100,
            etaSegundos = 0,
            ativa = false
        )
        notificar()
    }

    fun obterTodasSessoes(): List<StatusSessaoParalela> =
        (0..4).mapNotNull { estados[it] }

    fun lerCargaAparelhoResumo(context: Context): String {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val livreMb = memInfo.availMem / (1024L * 1024L)
        val totalMb = memInfo.totalMem / (1024L * 1024L)
        val usoPct = (((totalMb - livreMb).toDouble() / totalMb.coerceAtLeast(1L)) * 100).toInt()
        val cores = Runtime.getRuntime().availableProcessors()
        val ramAppMb = (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / (1024L * 1024L)
        return "CPU: ${cores} núcleos · RAM Sistema: ${usoPct}% (${livreMb}MB livres) · App Heap: ${ramAppMb}MB"
    }

    private fun notificar() {
        mainHandler.post { listeners.toList().forEach { runCatching { it() } } }
    }

    /**
     * Painel visual ao vivo mostrando o status paralelo das 5 sessões + carga do aparelho.
     */
    fun criarPainelMultiSessaoAoVivo(context: Context): LinearLayout {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val density = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(10), dp(7), dp(10), dp(7))
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(tema.bgCard())
                setStroke(dp(1), tema.accent())
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(8), dp(2), dp(8), dp(4)) }
        }

        val txtHardware = TextView(context).apply {
            textSize = 9.5f
            typeface = Typeface.MONOSPACE
            setTextColor(tema.textSecondary())
            setPadding(0, 0, 0, dp(4))
        }
        card.addView(txtHardware)

        val rowsContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        card.addView(rowsContainer)

        fun atualizarUi() {
            val lista = obterTodasSessoes()
            val temAtiva = lista.any { it.ativa }
            if (lista.isEmpty()) {
                card.visibility = View.GONE
                return
            }

            val tAtual = AppGlobalThemeEngine.obterTemaAtual(context)
            card.visibility = View.VISIBLE
            (card.background as? GradientDrawable)?.apply {
                setColor(tAtual.bgCard())
                setStroke(dp(1), tAtual.accent())
            }
            txtHardware.setTextColor(tAtual.textSecondary())
            txtHardware.text = lerCargaAparelhoResumo(context)

            rowsContainer.removeAllViews()
            for (s in lista) {
                val linha = TextView(context).apply {
                    textSize = 10f
                    typeface = Typeface.MONOSPACE
                    val etaTxt = when {
                        !s.ativa && s.percentual == 100 -> "100% ✅"
                        s.etaSegundos < 0 -> "${s.percentual}% · calc..."
                        else -> "${s.percentual}% · ~${s.etaSegundos}s"
                    }
                    text = "[S${s.sessaoIdx + 1}/5] ${s.tarefa}: ${s.etapa} ($etaTxt)"
                    setTextColor(if (!s.ativa && s.percentual == 100) Color.parseColor("#00A86B") else tAtual.textPrimary())
                    setPadding(0, dp(2), 0, dp(2))
                }
                rowsContainer.addView(linha)
            }
            if (!temAtiva) {
                card.postDelayed({
                    if (estados.values.none { it.ativa }) card.visibility = View.GONE
                }, 6000)
            }
        }

        val listenerRef: () -> Unit = { atualizarUi() }
        registrarListener(listenerRef)
        card.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) { registrarListener(listenerRef); atualizarUi() }
            override fun onViewDetachedFromWindow(v: View) { removerListener(listenerRef) }
        })
        return card
    }
}
