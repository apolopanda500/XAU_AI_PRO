package com.seuprojeto.copilot.ui.design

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

data class EstadoProgressoTarefa(
    val nomeTarefa: String,
    val etapaAtual: String,
    val percentual: Int, // 0..100
    val decorridoSeg: Double,
    val restanteSeg: Int,
    val ativo: Boolean
)

/**
 * Motor de Telemetria de Progresso & ETA em Tempo Real.
 *
 * Mede o tempo real já gasto e projeta o tempo restante a partir da fração
 * concluída (ETA = decorrido/fracao - decorrido). Expõe um painel visual
 * compacto (%, barra e ETA) que se adapta aos 4 temas globais.
 *
 * Thread-safe: qualquer thread pode chamar iniciar/atualizar/concluir; a
 * notificação aos listeners é sempre repostada na thread principal.
 */
object TaskProgressAndEtaTelemetryEngine {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = mutableListOf<(EstadoProgressoTarefa) -> Unit>()

    @Volatile private var inicioTarefaMs: Long = 0L
    @Volatile private var tarefaAtualNome: String = ""
    @Volatile private var ultimoEstado: EstadoProgressoTarefa? = null
    private var tokenExecucao: Int = 0

    fun registrarListener(listener: (EstadoProgressoTarefa) -> Unit) {
        synchronized(listeners) { if (!listeners.contains(listener)) listeners.add(listener) }
        // Reentrega o estado atual para painéis criados no meio da execução.
        ultimoEstado?.let { est -> safePost { runCatching { listener(est) } } }
    }

    fun removerListener(listener: (EstadoProgressoTarefa) -> Unit) {
        synchronized(listeners) { listeners.remove(listener) }
    }

    fun estaAtivo(): Boolean = inicioTarefaMs != 0L

    /** Inicia o rastreamento de uma nova tarefa (ex.: "/build", "/swarm", "Assistente IA"). */
    @Synchronized
    fun iniciarTarefa(nomeTarefa: String, etapaInicial: String = "Inicializando pipeline...") {
        tokenExecucao++
        inicioTarefaMs = System.currentTimeMillis()
        tarefaAtualNome = nomeTarefa.ifBlank { "Tarefa" }
        emitir(
            EstadoProgressoTarefa(
                nomeTarefa = tarefaAtualNome,
                etapaAtual = etapaInicial,
                percentual = 5,
                decorridoSeg = 0.0,
                restanteSeg = -1,
                ativo = true
            )
        )
    }

    /**
     * Atualiza a porcentagem (1..99) e recalcula o tempo restante (ETA) com base
     * na velocidade real das etapas já concluídas. Não faz nada se nenhuma
     * tarefa estiver em andamento (evita "barras fantasmas").
     */
    @Synchronized
    fun atualizarProgresso(percentualRaw: Int, etapaDescricao: String) {
        if (inicioTarefaMs == 0L) return
        val pct = percentualRaw.coerceIn(1, 99)
        val agora = System.currentTimeMillis()
        val decorridoMs = (agora - inicioTarefaMs).coerceAtLeast(100L)
        val decorridoSeg = decorridoMs / 1000.0

        val fracao = pct / 100.0
        val totalEstimadoMs = (decorridoMs / fracao).toLong()
        val restanteSeg = (((totalEstimadoMs - decorridoMs).coerceAtLeast(0L)) / 1000L).toInt()

        emitir(
            EstadoProgressoTarefa(
                nomeTarefa = tarefaAtualNome.ifEmpty { "Processando" },
                etapaAtual = etapaDescricao,
                percentual = pct,
                decorridoSeg = decorridoSeg,
                restanteSeg = restanteSeg,
                ativo = true
            )
        )
    }

    /** Marca a tarefa como 100% e recolhe o painel após ~1,8s. */
    @Synchronized
    fun concluirTarefa(resumoFinal: String = "Concluído") {
        val decorridoSeg = if (inicioTarefaMs > 0L) {
            (System.currentTimeMillis() - inicioTarefaMs) / 1000.0
        } else 0.0
        val nome = tarefaAtualNome.ifEmpty { "Tarefa" }

        emitir(
            EstadoProgressoTarefa(
                nomeTarefa = nome,
                etapaAtual = "%s (%.1fs)".format(resumoFinal, decorridoSeg),
                percentual = 100,
                decorridoSeg = decorridoSeg,
                restanteSeg = 0,
                ativo = true
            )
        )

        inicioTarefaMs = 0L
        tarefaAtualNome = ""
        val meuToken = tokenExecucao
        mainHandler.postDelayed({
            if (tokenExecucao == meuToken && inicioTarefaMs == 0L) {
                emitir(
                    EstadoProgressoTarefa(
                        nomeTarefa = "",
                        etapaAtual = "",
                        percentual = 0,
                        decorridoSeg = 0.0,
                        restanteSeg = 0,
                        ativo = false
                    )
                )
            }
        }, 1800L)
    }

    private fun emitir(estado: EstadoProgressoTarefa) {
        ultimoEstado = estado
        safePost {
            val copia: List<(EstadoProgressoTarefa) -> Unit>
            synchronized(listeners) { copia = listeners.toList() }
            copia.forEach { runCatching { it(estado) } }
        }
    }

    private fun safePost(bloco: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) bloco()
        else mainHandler.post { runCatching(bloco) }
    }

    /**
     * Constrói o painel compacto de progresso/ETA para acoplar acima da caixa
     * de entrada do Terminal ou da Mini Tela Flutuante.
     */
    fun criarPainelProgressoAoVivo(context: Context): LinearLayout {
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
            ).apply { setMargins(dp(4), dp(2), dp(4), dp(4)) }
        }

        val rowHeader = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(5))
        }

        val txtEtapa = TextView(context).apply {
            textSize = 10.5f
            maxLines = 1
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(tema.textPrimary())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val txtPctEta = TextView(context).apply {
            textSize = 10f
            maxLines = 1
            typeface = Typeface.MONOSPACE
            setTextColor(tema.accent())
        }

        rowHeader.addView(txtEtapa)
        rowHeader.addView(txtPctEta)
        card.addView(rowHeader)

        val trilhaBarra = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            background = GradientDrawable().apply {
                cornerRadius = dp(4).toFloat()
                setColor(tema.bgInput())
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(6)
            )
        }

        val preenchimentoBarra = View(context).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(4).toFloat()
                setColor(tema.accent())
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.05f)
        }
        val espacoRestanteBarra = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.95f)
        }
        trilhaBarra.addView(preenchimentoBarra)
        trilhaBarra.addView(espacoRestanteBarra)
        card.addView(trilhaBarra)

        val verdeConcluido = Color.parseColor("#00E676")

        val listener: (EstadoProgressoTarefa) -> Unit = { est ->
            if (!est.ativo) {
                card.visibility = View.GONE
            } else {
                val tAtual = AppGlobalThemeEngine.obterTemaAtual(context)
                card.visibility = View.VISIBLE
                (card.background as? GradientDrawable)?.apply {
                    setColor(tAtual.bgCard())
                    setStroke(dp(1), if (est.percentual >= 100) verdeConcluido else tAtual.accent())
                }
                txtEtapa.setTextColor(tAtual.textPrimary())
                txtEtapa.text = "⚡ ${est.nomeTarefa}: ${est.etapaAtual}"

                val etaStr = when {
                    est.percentual >= 100 -> "100% · Concluído"
                    est.restanteSeg < 0 -> "${est.percentual}% · Calculando..."
                    est.restanteSeg == 0 -> "${est.percentual}% · Finalizando..."
                    else -> "${est.percentual}% · ~${est.restanteSeg}s restantes"
                }
                txtPctEta.setTextColor(if (est.percentual >= 100) verdeConcluido else tAtual.accent())
                txtPctEta.text = etaStr

                val wFill = (est.percentual / 100f).coerceIn(0.03f, 1.0f)
                val wEmpty = (1f - wFill).coerceAtLeast(0.001f)
                (preenchimentoBarra.layoutParams as LinearLayout.LayoutParams).weight = wFill
                (espacoRestanteBarra.layoutParams as LinearLayout.LayoutParams).weight = wEmpty
                (preenchimentoBarra.background as? GradientDrawable)?.setColor(
                    if (est.percentual >= 100) verdeConcluido else tAtual.accent()
                )
                preenchimentoBarra.requestLayout()
                espacoRestanteBarra.requestLayout()
            }
        }

        registrarListener(listener)
        card.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) { removerListener(listener) }
        })
        return card
    }
}
