package com.seuprojeto.copilot

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.View.OnTouchListener
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.seuprojeto.copilot.ui.design.ChartMascotSetupEngine
import kotlin.math.abs

/**
 * Companheiro do gráfico: mascote vivo dentro da área do candle (aba Mercado e Tela Cheia).
 *
 * O overlay não interfere nos gestos do gráfico: só consome toque dentro do próprio
 * cartão (mascote/bolha/chips). Ele MONTA o cenário, anima simulação/operação e
 * tenta aplicar o desenho na plataforma de negociação instalada — nenhuma ordem
 * real é enviada por aqui.
 */
class ChartMascotAiCompanion(
    context: Context,
    private val chart: MiniChartView
) : FrameLayout(context) {

    private val cartao = LinearLayout(context)
    private val coluna = LinearLayout(context)
    private val avatar = MascotAvatarView(context)
    private val bolha = TextView(context)
    private val linhaChips = LinearLayout(context)
    private val btnSetup = chip("⚡ Setup", "#00E5FF")
    private val btnSimular = chip("▶ Simular", "#A855F7")
    private val btnAoVivo = chip("● Ao vivo", "#22C55E")
    private val btnCorretora = chip("🏦 Corretora", "#F59E0B")
    private val btnLimpar = chip("✕", "#64748B")

    /** Dica discreta que fica junto do mascote quando o painel está fechado. */
    private val badgeDica = TextView(context)

    private var painelAberto = false
    private var setupAtual: SetupMascote? = null

    private fun dp(v: Float): Int = (v * resources.displayMetrics.density).toInt()

    init {
        setWillNotDraw(true)
        isClickable = false
        clipChildren = false
        clipToPadding = false

        cartao.orientation = LinearLayout.HORIZONTAL
        cartao.gravity = Gravity.CENTER_VERTICAL
        cartao.background = GradientDrawable().apply {
            cornerRadius = dp(14f).toFloat()
            setColor(Color.parseColor("#E60B1524"))
            setStroke(dp(1f), Color.parseColor("#4D00E5FF"))
        }
        cartao.setPadding(dp(5f), dp(5f), dp(5f), dp(5f))
        cartao.isClickable = true

        avatar.layoutParams = LinearLayout.LayoutParams(dp(46f), dp(46f))
        avatar.baseScale = 0.8f
        avatar.humor = "focado"
        avatar.contentDescription = "Mascote do gráfico. Toque para abrir o copiloto de setups."

        badgeDica.apply {
            text = "⚡ IA"
            textSize = 9f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#04101C"))
            background = GradientDrawable().apply {
                cornerRadius = dp(8f).toFloat()
                setColor(Color.parseColor("#00E5FF"))
            }
            setPadding(dp(6f), dp(3f), dp(6f), dp(3f))
        }

        coluna.apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4f), 0, dp(6f), 0)
            layoutParams = LinearLayout.LayoutParams(dp(200f), ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        bolha.apply {
            text = dicaInicial()
            textSize = 10.5f
            setTextColor(Color.parseColor("#E2E8F0"))
            typeface = Typeface.DEFAULT
            maxWidth = dp(196f)
            maxLines = 5
            setLineSpacing(0f, 1.05f)
        }
        linhaChips.apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.START
            setPadding(0, dp(4f), 0, 0)
        }
        val linha1 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.START
        }
        val linha2 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.START
            setPadding(0, dp(3f), 0, 0)
        }
        linha1.addView(btnSetup)
        linha1.addView(btnSimular)
        linha1.addView(btnAoVivo)
        linha2.addView(btnCorretora)
        linha2.addView(btnLimpar)
        linhaChips.addView(linha1)
        linhaChips.addView(linha2)
        coluna.addView(bolha)
        coluna.addView(linhaChips)

        // Ordem: painel (esquerda) -> dica -> mascote (direita, sempre visível).
        cartao.addView(coluna)
        cartao.addView(badgeDica)
        cartao.addView(avatar)
        val lpBadge = badgeDica.layoutParams as? LinearLayout.LayoutParams
        lpBadge?.setMargins(0, 0, dp(2f), 0)
        addView(cartao, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.BOTTOM or Gravity.START
            setMargins(dp(6f), dp(6f), dp(6f), dp(6f))
        })

        btnSetup.setOnClickListener { montarSetup() }
        btnSimular.setOnClickListener { simular() }
        btnAoVivo.setOnClickListener { iniciarAoVivo() }
        btnCorretora.setOnClickListener { abrirCorretora() }
        btnLimpar.setOnClickListener { limpar() }

        // O gráfico avisa cada fase da operação encenada; o mascote reage.
        chart.onFaseOperacaoMascote = { fase -> aoMudarFase(fase) }

        // Arrasto pelo mascote/bolha; chips continuam clicáveis normalmente.
        instalarArrasto(avatar)
        instalarArrasto(bolha)
        instalarArrasto(badgeDica)
        avatar.setOnClickListener { alternarPainel() }
        badgeDica.setOnClickListener { alternarPainel() }

        aplicarEstadoDoPainel()
    }

    private fun dicaInicial(): String =
        "Oi! Sou seu copiloto de gráfico. Toque em ⚡ Setup que eu leio EMA, RSI, volume e swing e monto o cenário."

    /**
     * Mostra/oculta o cartão flutuante do copiloto. Ele nasce OCULTO nos hosts
     * (aba Mercado e Tela Cheia) e só aparece quando o usuário toca no botão
     * "🤖 IA" — assim deixa de ficar fixo atrapalhando os candles.
     */
    fun alternarVisibilidade(): Boolean {
        val mostrar = visibility != View.VISIBLE
        visibility = if (mostrar) View.VISIBLE else View.GONE
        if (mostrar) {
            painelAberto = true
            aplicarEstadoDoPainel()
        }
        return mostrar
    }

    fun estaVisivel(): Boolean = visibility == View.VISIBLE

    private fun aplicarEstadoDoPainel() {
        coluna.visibility = if (painelAberto) View.VISIBLE else View.GONE
        bolha.visibility = if (painelAberto) View.VISIBLE else View.GONE
        linhaChips.visibility = if (painelAberto) View.VISIBLE else View.GONE
        badgeDica.visibility = if (painelAberto) View.GONE else View.VISIBLE
        val lado = dp(if (painelAberto) 58f else 46f)
        avatar.layoutParams = LinearLayout.LayoutParams(lado, lado)
        // Reserva espaço no topo do gráfico para o HUD de fases não ficar sob o painel.
        chart.definirInsetTopoMascote(if (painelAberto) 122f else 0f)
        if (painelAberto) avatar.falar(700L)
    }

    private fun chip(rotulo: String, corHex: String): TextView = TextView(context).apply {
        text = rotulo
        textSize = 9.5f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setTextColor(Color.parseColor("#04101C"))
        background = GradientDrawable().apply {
            cornerRadius = dp(7f).toFloat()
            setColor(Color.parseColor(corHex))
        }
        setPadding(dp(7f), dp(3f), dp(7f), dp(3f))
        val lp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        lp.setMargins(0, 0, dp(4f), 0)
        layoutParams = lp
    }

    private fun instalarArrasto(alvo: View) {
        alvo.setOnTouchListener(object : OnTouchListener {
            private var inicioX = 0f
            private var inicioY = 0f
            private var downRawX = 0f
            private var downRawY = 0f
            private var arrastando = false

            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        inicioX = cartao.translationX
                        inicioY = cartao.translationY
                        downRawX = e.rawX
                        downRawY = e.rawY
                        arrastando = false
                        cartao.animate().cancel()
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = e.rawX - downRawX
                        val dy = e.rawY - downRawY
                        if (abs(dx) > dp(6f) || abs(dy) > dp(6f)) arrastando = true
                        if (arrastando) moverCartao(inicioX + dx, inicioY + dy)
                        return true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (!arrastando) v.performClick()
                        return true
                    }
                }
                return false
            }
        })
    }

    private fun moverCartao(x: Float, y: Float) {
        val larguraPai = (parent as? View)?.width?.toFloat() ?: width.toFloat()
        val alturaPai = (parent as? View)?.height?.toFloat() ?: height.toFloat()
        val maxX = (larguraPai - cartao.width - dp(12f).toFloat()).coerceAtLeast(0f)
        val maxY = (alturaPai - cartao.height - dp(12f).toFloat()).coerceAtLeast(0f)
        cartao.translationX = x.coerceIn(-dp(4f).toFloat(), maxX)
        cartao.translationY = y.coerceIn(-dp(4f).toFloat(), maxY)
    }

    /** Ancora o cartão no canto escolhido (direita e vertical) sem bloquear o gráfico. */
    fun posicionarNoCanto(direita: Boolean, vertical: Int = Gravity.BOTTOM, deslocamentoYDp: Float = 0f) {
        (cartao.layoutParams as? LayoutParams)?.let { lp ->
            lp.gravity = vertical or if (direita) Gravity.END else Gravity.START
            cartao.layoutParams = lp
        }
        if (deslocamentoYDp != 0f) cartao.translationY = dp(deslocamentoYDp).toFloat()
    }

    private fun alternarPainel() {
        painelAberto = !painelAberto
        if (painelAberto && setupAtual == null) bolha.text = dicaInicial()
        aplicarEstadoDoPainel()
    }

    /** Abre o painel automaticamente quando há um resultado novo para mostrar. */
    private fun garantirPainelAberto() {
        if (!painelAberto) {
            painelAberto = true
            aplicarEstadoDoPainel()
        }
    }

    /** Lê o gráfico e monta um cenário real; devolve null se ainda não há candles suficientes. */
    fun montarSetup(): SetupMascote? {
        garantirPainelAberto()
        val series = chart.obterSnapshotParaIA()
        if (series == null || series.closes.size < 40) {
            bolha.text = "Ainda estou carregando os candles. Aguarde a conexão do gráfico."
            return null
        }
        val tf = runCatching { chart.rotuloTimeframeAtual() }.getOrDefault("")
        val setup = ChartMascotSetupEngine.montar(series, tf) ?: run {
            bolha.text = "Sem dados suficientes para um cenário confiável agora."
            return null
        }
        setupAtual = setup
        chart.aplicarSetupMascote(setup)
        avatar.dispararMovimento(com.seuprojeto.copilot.ui.design.MascotWeaponsAndMovesFX.MovimentoDivertido.POSE_HEROI)
        avatar.falar(1200L)
        bolha.text = resumo(setup)
        return setup
    }

    /**
     * Simulação probabilística real (Monte Carlo sobre os retornos reais): a cada
     * toque um cenário novo é gerado — movimentos, caminhos e resultados nunca se
     * repetem; nada é enviado ao mercado.
     */
    fun simular() {
        val setup = setupAtual ?: montarSetup() ?: return
        garantirPainelAberto()
        val cenario = chart.iniciarSimulacaoMascote()
        bolha.text = if (cenario == null) {
            "Ainda não tenho retornos suficientes para simular com rigor. Aguarde mais candles e toque de novo."
        } else {
            buildString {
                if (setup.operavel) append("Simulação ${setup.direcao} ${setup.simbolo}: ")
                else append("Simulação de cenário neutro: ")
                append("${cenario.amostras} caminhos reais · ")
                append("alvo1 ${cenario.probAlvo1}% · alvo2 ${cenario.probAlvo2}% · stop ${cenario.probStop}% · lateral ${cenario.probNeutro}%.")
                append(" Nada é enviado ao mercado.")
            }
        }
        avatar.humor = "animado"
        avatar.dispararMovimento(com.seuprojeto.copilot.ui.design.MascotWeaponsAndMovesFX.MovimentoDivertido.SALTO_ACROBATICO)
    }

    /**
     * Encena uma operação ao vivo completa dentro do gráfico — abrir, segurar,
     * mover stop até o breakeven, bater alvo 1, realizar parcial, buscar alvo 2 e
     * encerrar. Ritmo, recuos, caminho e efeitos são sorteados a cada execução;
     * nenhuma ordem real é enviada.
     */
    fun iniciarAoVivo() {
        val setup = setupAtual ?: montarSetup() ?: return
        if (!setup.operavel) {
            garantirPainelAberto()
            bolha.text = "Sem gatilho definido agora. Monte um setup com direção e alvo para eu encenar a operação."
            return
        }
        garantirPainelAberto()
        chart.iniciarOperacaoAoVivo()
        bolha.text = "Operação ao vivo SIMULADA: abrindo ${setup.direcao} em ${setup.simbolo}..."
        avatar.humor = "focado"
        avatar.dispararMovimento(com.seuprojeto.copilot.ui.design.MascotWeaponsAndMovesFX.MovimentoDivertido.POSE_HEROI)
    }

    /** Reação do mascote a cada fase da operação encenada no gráfico. */
    private fun aoMudarFase(fase: FaseOperacaoMascote) {
        garantirPainelAberto()
        val setup = setupAtual
        val mov = when (fase) {
            FaseOperacaoMascote.ABRINDO -> com.seuprojeto.copilot.ui.design.MascotWeaponsAndMovesFX.MovimentoDivertido.POSE_HEROI
            FaseOperacaoMascote.SEGURANDO -> com.seuprojeto.copilot.ui.design.MascotWeaponsAndMovesFX.MovimentoDivertido.DASH_LATERAL
            FaseOperacaoMascote.MOVENDO_STOP -> com.seuprojeto.copilot.ui.design.MascotWeaponsAndMovesFX.MovimentoDivertido.PIRUETA_360
            FaseOperacaoMascote.ALVO1 -> com.seuprojeto.copilot.ui.design.MascotWeaponsAndMovesFX.MovimentoDivertido.DASH_LATERAL
            FaseOperacaoMascote.REALIZANDO -> com.seuprojeto.copilot.ui.design.MascotWeaponsAndMovesFX.MovimentoDivertido.DANCINHA_VITORIA
            FaseOperacaoMascote.ALVO2 -> com.seuprojeto.copilot.ui.design.MascotWeaponsAndMovesFX.MovimentoDivertido.SALTO_ACROBATICO
            FaseOperacaoMascote.FECHADO -> com.seuprojeto.copilot.ui.design.MascotWeaponsAndMovesFX.MovimentoDivertido.POSE_HEROI
        }
        avatar.dispararMovimento(mov)
        avatar.humor = when (fase) {
            FaseOperacaoMascote.ALVO1, FaseOperacaoMascote.ALVO2, FaseOperacaoMascote.FECHADO -> "feliz"
            FaseOperacaoMascote.ABRINDO, FaseOperacaoMascote.MOVENDO_STOP -> "focado"
            else -> "animado"
        }
        val alvo1 = setup?.let { fmt(it.alvo1) } ?: ""
        val alvo2 = setup?.let { fmt(it.alvo2) } ?: ""
        val entrada = setup?.let { fmt(it.entrada) } ?: ""
        bolha.text = when (fase) {
            FaseOperacaoMascote.ABRINDO -> "Abrindo a posição simulada em $entrada. Operação visual, sem ordem real."
            FaseOperacaoMascote.SEGURANDO -> "Posição aberta e sob controle. Segurando o risco."
            FaseOperacaoMascote.MOVENDO_STOP -> "Movi o stop para o breakeven: risco zerado."
            FaseOperacaoMascote.ALVO1 -> "Rumo ao alvo 1 em $alvo1. Segurando a posição."
            FaseOperacaoMascote.REALIZANDO -> "Alvo 1 batido em $alvo1! Realizando parcial para garantir o lucro."
            FaseOperacaoMascote.ALVO2 -> "Rumo ao alvo 2 em $alvo2. Stop no breakeven, risco zerado."
            FaseOperacaoMascote.FECHADO -> "Alvo 2 batido em $alvo2. Operação encerrada no verde — nada foi enviado ao mercado."
        }
    }

    /**
     * Botão neutro "Corretora": detecta os apps de negociação instalados no
     * aparelho, copia/envia o cenário (tentativa de aplicar a simulação) e abre
     * o app escolhido pelo usuário.
     */
    fun abrirCorretora() {
        val setup = setupAtual ?: montarSetup() ?: return
        garantirPainelAberto()
        val lista = BrokerAppsDetector.detectar(context)

        // 1) Copia o cenário para colar na plataforma e tenta enfileirar no hub.
        copiarParaClipboard(resumoParaClipboard(setup))
        Mt5ChartBridgeClient.enviarSetup(context, setup) { ok, msg ->
            if (!ok) bolha.text = "Cenário copiado para a área de transferência. $msg"
        }

        // 2) Abre a corretora instalada (ou oferece a escolha quando há várias).
        if (lista.isEmpty()) {
            bolha.text = "Cenário copiado. Não encontrei corretora instalada — instale o app da sua plataforma de negociação e eu abro em 1 toque."
            avatar.humor = "neutro"
            return
        }
        if (lista.size == 1) {
            val corretora = lista.first()
            val abriu = BrokerAppsDetector.abrir(context, corretora.pacote)
            bolha.text = if (abriu) "Cenário copiado. Abrindo ${corretora.nome}..."
            else "Cenário copiado. Não consegui abrir ${corretora.nome}."
            avatar.humor = "animado"
            avatar.dispararMovimento(com.seuprojeto.copilot.ui.design.MascotWeaponsAndMovesFX.MovimentoDivertido.DASH_LATERAL)
            return
        }
        AlertDialog.Builder(context)
            .setTitle("Abrir corretora")
            .setItems(lista.map { it.nome }.toTypedArray()) { _, indice ->
                val corretora = lista[indice]
                BrokerAppsDetector.abrir(context, corretora.pacote)
                bolha.text = "Cenário copiado. Abrindo ${corretora.nome}..."
                avatar.dispararMovimento(com.seuprojeto.copilot.ui.design.MascotWeaponsAndMovesFX.MovimentoDivertido.SALTO_ACROBATICO)
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun resumoParaClipboard(s: SetupMascote): String = buildString {
        append("CENÁRIO COPILOT — ${s.simbolo} ${s.timeframe}\n")
        append("Direção: ${s.direcao}\n")
        append("Entrada: ${fmt(s.entrada)}\n")
        append("Stop: ${fmt(s.stop)}\n")
        append("Alvo 1: ${fmt(s.alvo1)} (R:R ${fmt(s.rr1)})\n")
        append("Alvo 2: ${fmt(s.alvo2)} (R:R ${fmt(s.rr2)})\n")
        append("Confiança: ${s.confianca}%\n")
        append(s.racional)
    }

    private fun copiarParaClipboard(texto: String) {
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("Cenário Copilot", texto))
        }
    }

    fun limpar() {
        setupAtual = null
        chart.limparSetupMascote()
        Mt5ChartBridgeClient.limparGrafico(context, runCatching { chart.simboloAtual() }.getOrDefault("XAUUSD")) { _, _ -> }
        bolha.text = "Cenário limpo do gráfico e da plataforma. Quando quiser, monto outro."
    }

    private fun resumo(s: SetupMascote): String = buildString {
        if (s.operavel) {
            append("${s.direcao} ${s.simbolo}: entrada ${fmt(s.entrada)} · stop ${fmt(s.stop)} · ")
            append("alvo1 ${fmt(s.alvo1)} (R:R ${fmt(s.rr1)}) · alvo2 ${fmt(s.alvo2)} (R:R ${fmt(s.rr2)}). ")
        } else {
            append("Sem gatilho em ${s.simbolo}: aguardar rompimento da faixa de decisão. ")
        }
        append("Confiança ${s.confianca}%.")
        s.confluencias.take(2).forEach { append("$it. ") }
        append("Toque em ▶ Simular, ● Ao vivo ou 🏦 Corretora.")
    }

    private fun fmt(v: Double): String = String.format(java.util.Locale.US, "%.2f", v)
}
