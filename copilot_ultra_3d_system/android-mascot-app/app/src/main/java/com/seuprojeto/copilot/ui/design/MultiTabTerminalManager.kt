package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.SpannableStringBuilder
import android.view.Gravity
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import kotlinx.coroutines.Job

data class SessaoAbaTerminal(
    val id: Int,
    var titulo: String,
    val bufferSaida: SpannableStringBuilder = SpannableStringBuilder(),
    var ocupada: Boolean = false,
    var jobAtivo: Job? = null
)

class MultiTabTerminalManager(
    private val context: Context,
    private val onAbaSelecionada: (SessaoAbaTerminal) -> Unit,
    private val onEstadoMutado: (() -> Unit)? = null
) {
    private val abas = mutableListOf<SessaoAbaTerminal>()
    private var proximoId = 1
    var abaAtivaId: Int = 1
        private set

    private val barraContainer = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    val viewBarraAbas: HorizontalScrollView = HorizontalScrollView(context).apply {
        isHorizontalScrollBarEnabled = false
        setPadding(0, 2, 0, 4)
        addView(barraContainer)
    }

    init {
        criarNovaAba("Principal")
    }

    fun obterAbaAtiva(): SessaoAbaTerminal = abas.firstOrNull { it.id == abaAtivaId } ?: abas.first()

    /** Estado completo para o cofre de sessoes e para o daemon de segundo plano. */
    fun listarAbas(): List<Pair<Int, String>> = abas.map { it.id to it.titulo }

    /** Índice 0..4 da sessão ativa (para telemetria paralela do Terminal). */
    fun obterIndiceSessaoAtiva(): Int =
        abas.indexOfFirst { it.id == abaAtivaId }.coerceIn(0, 4)
    fun mapearLogs(): Map<Int, String> = abas.associate { it.id to it.bufferSaida.toString() }
    fun obterLogAba(id: Int): String = abas.firstOrNull { it.id == id }?.bufferSaida?.toString().orEmpty()
    private fun notificarMutacao() { try { onEstadoMutado?.invoke() } catch (_: Exception) {} }

    /** Recria uma aba vinda de uma sessao salva, preservando id/titulo/conteudo. */
    fun restaurarAba(id: Int, titulo: String, conteudoLog: String, ativa: Boolean) {
        if (id >= proximoId) proximoId = id + 1
        val existente = abas.firstOrNull { it.id == id }
        if (existente != null) {
            existente.titulo = titulo
            existente.bufferSaida.clear()
            existente.bufferSaida.append(conteudoLog)
        } else if (abas.size < 5) {
            val aba = SessaoAbaTerminal(id = id, titulo = titulo)
            aba.bufferSaida.append(conteudoLog)
            abas.add(aba)
        }
        if (ativa) selecionarAba(id) else { renderizarBarraAbas(); notificarMutacao() }
    }

    fun criarNovaAba(nomeOpcional: String? = null): SessaoAbaTerminal {
        if (abas.size >= 5) return obterAbaAtiva()
        val id = proximoId++
        val titulo = nomeOpcional ?: "Agente #$id"
        val nova = SessaoAbaTerminal(id = id, titulo = titulo)
        nova.bufferSaida.append("⚡ Sessão '$titulo' iniciada.\n")
        abas.add(nova)
        selecionarAba(id)
        return nova
    }

    fun selecionarAba(id: Int) {
        val alvo = abas.firstOrNull { it.id == id } ?: return
        abaAtivaId = alvo.id
        renderizarBarraAbas()
        onAbaSelecionada(alvo)
        notificarMutacao()
    }

    fun fecharAba(id: Int) {
        if (abas.size <= 1) return
        val idx = abas.indexOfFirst { it.id == id }
        if (idx >= 0) {
            abas[idx].jobAtivo?.cancel()
            abas.removeAt(idx)
            runCatching { MultiSessionWorkloadMonitor.concluirSessao(idx, "Aba fechada") }
            if (abaAtivaId == id) abaAtivaId = abas.last().id
            renderizarBarraAbas()
            onAbaSelecionada(obterAbaAtiva())
            notificarMutacao()
        }
    }

    fun marcarStatusOcupada(id: Int, ocupada: Boolean, novoTitulo: String? = null) {
        val aba = abas.firstOrNull { it.id == id } ?: return
        aba.ocupada = ocupada
        if (!novoTitulo.isNullOrBlank()) aba.titulo = novoTitulo.take(14)
        barraContainer.post { renderizarBarraAbas(); notificarMutacao() }
    }

    fun adicionarLinhaNaAba(id: Int, texto: CharSequence) {
        val aba = abas.firstOrNull { it.id == id } ?: return
        aba.bufferSaida.append(texto).append("\n")
        if (aba.id == abaAtivaId) barraContainer.post { onAbaSelecionada(aba) }
        barraContainer.post { notificarMutacao() }
    }

    fun renderizarBarraAbas() {
        barraContainer.removeAllViews()
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        abas.forEach { aba ->
            val selecionada = aba.id == abaAtivaId
            val indicador = if (aba.ocupada) "🔄 " else if (selecionada) "● " else ""
            val tabRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(16, 6, 12, 6)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 18f
                    setColor(if (selecionada) tema.bgCard() else tema.bgInput())
                    setStroke(1, if (selecionada) tema.accent() else tema.borderCard())
                }
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, 6, 0) }
            }
            val txtNome = TextView(context).apply {
                text = "$indicador${aba.titulo}"
                textSize = 11f
                maxLines = 1
                setTypeface(null, if (selecionada) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (selecionada) tema.accent() else tema.textSecondary())
                setOnClickListener { selecionarAba(aba.id) }
            }
            tabRow.addView(txtNome)
            if (abas.size > 1) {
                val btnFechar = TextView(context).apply {
                    text = "  ×"
                    textSize = 12f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(tema.textSecondary())
                    setOnClickListener { fecharAba(aba.id) }
                }
                tabRow.addView(btnFechar)
            }
            barraContainer.addView(tabRow)
        }
        if (abas.size < 5) {
            val btnNovaAba = TextView(context).apply {
                text = "+"
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(tema.accent())
                gravity = Gravity.CENTER
                setPadding(18, 5, 18, 5)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 18f
                    setColor(tema.bgInput())
                    setStroke(1, tema.borderCard())
                }
                setOnClickListener { criarNovaAba() }
            }
            barraContainer.addView(btnNovaAba)
        }
    }
}
