/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System - RollerCoinArenaFullSuite
 * DESENVOLVEDOR & AUTOR: Henrique De Carvalho
 * CONTATO / WHATSAPP: +55 (21) 98315-8911
 * E-MAIL: rickjax123@gmail.com
 * PROPRIEDADE INTELECTUAL EXCLUSIVA - TODOS OS DIREITOS RESERVADOS
 * ============================================================================
 *
 * Painel da Arena no estilo "rack virtual": HUD My Power, distribuição de
 * poder (XP x CP), eletricidade em 5 células + recarga diária, sala de 4
 * slots de rigs e 3 mini-desafios rápidos. Gamificação local, sem dinheiro
 * real e sem criptomoedas.
 */

package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.seuprojeto.copilot.domain.rpg.RollerCoinStyleRackAndXpEngine

object RollerCoinArenaFullSuite {

    private const val PREFS_RC_UI = "copilot_rollercoin_ui_v14"

    /** Atualizadores vivos do HUD (uma instância por montagem da Arena). */
    private val atualizadores =
        java.util.Collections.synchronizedList(mutableListOf<() -> Unit>())

    /** Chamado após uma tarefa real para o HUD refletir poder/XP/CP na hora. */
    fun notificarAtualizacaoGlobal() {
        atualizadores.toList().forEach { bloco -> runCatching { bloco() } }
    }

    private fun registrarAtualizador(bloco: () -> Unit) {
        atualizadores.add(bloco)
    }

    /** Remove o atualizador ao desanexar a Arena: evita acúmulo de views antigas. */
    private fun desregistrarAtualizador(bloco: () -> Unit) {
        atualizadores.remove(bloco)
    }

    private fun dp(context: Context, v: Int): Int =
        (v * context.resources.displayMetrics.density).toInt()

    fun criarPainelRollerCoinCompleto(
        context: Context,
        onAtualizarVitrine3D: () -> Unit
    ): LinearLayout {
        RollerCoinStyleRackAndXpEngine.garantirEstadoInicial(context)
        val spUi = context.getSharedPreferences(PREFS_RC_UI, Context.MODE_PRIVATE)
        val container = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        // Declarada antes dos listeners; recebe o corpo após a montagem da UI.
        lateinit var sincronizarHudSala: () -> Unit
        // Evita reconstruir a grade de rigs a cada tick (sem piscar).
        var ultimaAssinaturaRigs = ""

        // ---------------- 1. HUD MY POWER ----------------
        val cardPower = criarCardRc(context, "#00E5FF")
        cardPower.addView(titulo(context, "⚡ MY POWER · RACK & EVOLUÇÃO"))

        val txtPoderTotal = TextView(context).apply {
            textSize = 18f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setTextColor(Color.parseColor("#00E5FF"))
            setPadding(0, dp(context, 4), 0, dp(context, 2))
        }
        val txtDetalhePower = TextView(context).apply {
            textSize = 10.5f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.parseColor("#94A3B8"))
        }
        cardPower.addView(txtPoderTotal)
        cardPower.addView(txtDetalhePower)

        val barraNivel = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 8)
            ).apply { setMargins(0, dp(context, 6), 0, dp(context, 2)) }
        }
        val txtNivelRc = TextView(context).apply {
            textSize = 10f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.parseColor("#CBD5E1"))
        }
        cardPower.addView(barraNivel)
        cardPower.addView(txtNivelRc)
        runCatching {
            com.seuprojeto.copilot.automation.engine.RealtimeLivePulseClockEngine.registrarArenaAoVivo(
                txtPoderTotal, txtDetalhePower, txtNivelRc
            )
        }

        val rowDist = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(context, 8), 0, dp(context, 2))
        }
        val modosDist = listOf(
            Triple("100% XP 3D", "100% XP 3D", "Converte todo ganho em XP de evolução"),
            Triple("50% XP / 50% CP", "50% XP / 50% CP", "Divide ganho entre XP e Compute Points"),
            Triple("100% CP Rigs", "100% CP Rigs", "Converte todo ganho em CP para reatores")
        )
        var distAtual = spUi.getString("power_distribution", "50% XP / 50% CP") ?: "50% XP / 50% CP"
        val txtDistInfo = TextView(context).apply { textSize = 9f; setTextColor(Color.parseColor("#94A3B8")); setPadding(0, dp(context,4), 0, 0) }
        val distBtns = mutableListOf<Pair<String, TextView>>()

        fun pintarDist() {
            distBtns.forEach { (key, tv) ->
                val sel = key == distAtual
                tv.setTextColor(if (sel) Color.parseColor("#04101C") else Color.parseColor("#CBD5E1"))
                tv.background = GradientDrawable().apply {
                    cornerRadius = dp(context, 6).toFloat()
                    setColor(if (sel) Color.parseColor("#00E5FF") else Color.argb(170, 17, 27, 46))
                    setStroke(1, Color.parseColor("#233862"))
                }
            }
            txtDistInfo.text = modosDist.firstOrNull { it.second == distAtual }?.third ?: ""
        }
        for ((label, key, _) in modosDist) {
            val tv = TextView(context).apply {
                text = label
                textSize = 9.5f
                gravity = Gravity.CENTER
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setPadding(dp(context, 3), dp(context, 6), dp(context, 3), dp(context, 6))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    .apply { setMargins(2, 0, 2, 0) }
                setOnClickListener {
                    distAtual = key
                    spUi.edit().putString("power_distribution", key).apply()
                    pintarDist()
                }
            }
            distBtns.add(key to tv)
            rowDist.addView(tv)
        }
        pintarDist()
        cardPower.addView(txtDistInfo)
        cardPower.addView(rowDist)
        container.addView(cardPower)

        // ---------------- 2. ELETRICIDADE / RECARGA ----------------
        val cardEnergia = criarCardRc(context, "#1E3254")
        val rowEnergiaHeader = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(context, 6))
        }
        val txtEnergiaTitulo = TextView(context).apply {
            textSize = 11.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(AppGlobalThemeEngine.obterTemaAtual(context).textPrimary())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnRecharge = TextView(context).apply {
            text = "⚡ RECHARGE"
            textSize = 10.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.parseColor("#04101C"))
            setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 6))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 7).toFloat()
                setColor(Color.parseColor("#00E676"))
            }
        }
        rowEnergiaHeader.addView(txtEnergiaTitulo)
        rowEnergiaHeader.addView(btnRecharge)
        cardEnergia.addView(rowEnergiaHeader)

        val rowCelulas = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val celulasViews = (0 until 5).map {
            TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, dp(context, 14), 1f)
                    .apply { setMargins(2, 0, 2, 0) }
            }
        }
        celulasViews.forEach { rowCelulas.addView(it) }
        cardEnergia.addView(rowCelulas)
        container.addView(cardEnergia)

        // ---------------- 3. MY ROOM - 4 SLOTS ----------------
        val cardRoom = criarCardRc(context, "#233862")
        cardRoom.addView(titulo(context, "MY ROOM · SALA DE REATORES (8 SLOTS)"))
        val gridRigsContainer = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        cardRoom.addView(gridRigsContainer)
        container.addView(cardRoom)

        val txtFeedback = TextView(context).apply {
            textSize = 10.5f
            setTextColor(AppGlobalThemeEngine.obterTemaAtual(context).accent())
            setPadding(dp(context, 4), 0, dp(context, 4), dp(context, 8))
        }
        container.addView(txtFeedback)

        // ---------------- 4. PROGRESSÃO POR USO REAL (SEM MISSÕES ARTIFICIAIS) ----------------
        val temaCardUso = AppGlobalThemeEngine.obterTemaAtual(context)
        val cardUsoReal = criarCardRc(context, "#1E3254")
        cardUsoReal.addView(titulo(context, "EVOLUÇÃO POR USO REAL DO COPILOT"))
        listOf(
            "Comandos & Conversas com IA no Terminal" to "+8 XP · +6 CP",
            "Criação Real (Canvas, Áudio, Foto, Script, SSH)" to "+18 XP · +15 CP",
            "Estudo de Ativos & Calendário no Mercado" to "+6 XP · +5 CP",
            "Tempo Ativo Usando o Copilot (a cada 5 min)" to "+5 XP · +5 CP",
            "Recarga Diária de Energia (Streak)" to "+15 XP · +15 CP"
        ).forEachIndexed { idx, (acao, recompensa) ->
            cardUsoReal.addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(context, 8), dp(context, 5), dp(context, 8), dp(context, 5))
                background = GradientDrawable().apply {
                    setColor(if (idx % 2 == 0) temaCardUso.bgCard() else temaCardUso.bgInput())
                    setStroke(1, temaCardUso.borderCard())
                }
                addView(TextView(context).apply { text = acao; textSize = 10f; setTextColor(temaCardUso.textPrimary()); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.5f) })
                addView(TextView(context).apply { text = recompensa; textSize = 10f; gravity = Gravity.END; typeface = Typeface.MONOSPACE; setTextColor(Color.parseColor("#00E676")); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f) })
            })
        }
        container.addView(cardUsoReal)

// ---------------- SINCRONIZAÇÃO AO VIVO ----------------
        sincronizarHudSala = {
            val hud = RollerCoinStyleRackAndXpEngine.obterEstadoHud(context)
            txtPoderTotal.text = hud.poderTotalFormatado
            txtDetalhePower.text = "Base: ${hud.poderPermanenteGhz} GH/s · Boost 24h: +${hud.poderTemporarioGhz} GH/s\n" +
                "💎 CP: ${hud.computePoints} · 🔥 Streak: ${hud.streakDias}d · Uso hoje: ${hud.minutosUsoHoje}m"
            txtNivelRc.text = "Nível ${hud.nivel} (${hud.estagioVisualNome}) · ${hud.xpAtualNoNivel}/${hud.xpMetaNivel} XP"
            barraNivel.progress = hud.pctNivel

            txtEnergiaTitulo.text = "🔋 Eletricidade: ${hud.bateriaPct}% (eficiência do poder)"
            val celulasAtivas = (hud.bateriaPct / 20).coerceIn(0, 5)
            celulasViews.forEachIndexed { idx, viewCel ->
                val ligada = idx < celulasAtivas
                viewCel.background = GradientDrawable().apply {
                    cornerRadius = dp(context, 4).toFloat()
                    setColor(
                        when {
                            !ligada -> Color.parseColor("#182236")
                            hud.bateriaPct >= 60 -> Color.parseColor("#00E676")
                            else -> Color.parseColor("#FF9100")
                        }
                    )
                }
            }

            // Reconstrói a grade SOMENTE quando o conjunto de rigs equipados muda.
            // Antes o CP entrava na assinatura e a cada ganho de CP a grade era
            // recriada, causando o "pulo" da página durante o auto-refresh.
            val assinaturaRigs = hud.rigsEquipadosIds.joinToString("|")
            if (assinaturaRigs != ultimaAssinaturaRigs) {
                ultimaAssinaturaRigs = assinaturaRigs
                gridRigsContainer.removeAllViews()
                val totalSlots = minOf(8, RollerCoinStyleRackAndXpEngine.CATALOGO_RIGS.size)
                for (r in 0 until (totalSlots + 1) / 2) {
                val rowSlots = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, 0, 0, dp(context, 6))
                }
                for (c in 0 until 2) {
                    val idxRig = r * 2 + c
                    if (idxRig >= totalSlots) break
                    val rig = RollerCoinStyleRackAndXpEngine.CATALOGO_RIGS.getOrNull(idxRig) ?: break
                    val equipado = hud.rigsEquipadosIds.contains(rig.id)
                    val slotCard = LinearLayout(context).apply {
                        val temaSlot = AppGlobalThemeEngine.obterTemaAtual(context)
                        orientation = LinearLayout.VERTICAL
                        setPadding(dp(context, 8), dp(context, 8), dp(context, 8), dp(context, 8))
                        background = GradientDrawable().apply {
                            cornerRadius = dp(context, 10).toFloat()
                            setColor(if (equipado) temaSlot.bgCard() else temaSlot.bgInput())
                            setStroke(dp(context, if (equipado) 2 else 1), if (equipado) temaSlot.accent() else temaSlot.borderCard())
                        }
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(3, 0, 3, 0) }

                        addView(TextView(context).apply {
                            text = if (equipado) "● ${rig.nome}" else "○ ${rig.nome}"
                            textSize = 10.5f
                            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                            setTextColor(if (equipado) temaSlot.textPrimary() else temaSlot.textSecondary())
                            maxLines = 1
                        })
                        val pStr = when {
                            rig.poderBaseGhz >= 1_000_000L -> "%.2f PH/s".format(rig.poderBaseGhz / 1_000_000.0)
                            rig.poderBaseGhz >= 1_000L -> "%.2f TH/s".format(rig.poderBaseGhz / 1_000.0)
                            else -> "${rig.poderBaseGhz} GH/s"
                        }
                        addView(TextView(context).apply {
                            text = "+$pStr · ${rig.raridade}"
                            textSize = 9.5f
                            typeface = Typeface.MONOSPACE
                            setTextColor(if (equipado) Color.parseColor("#38BDF8") else Color.parseColor("#64748B"))
                            setPadding(0, dp(context, 2), 0, dp(context, 4))
                        })
                        addView(android.widget.ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
                            max = 100
                            progress = if (equipado) 100 else 0
                            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 5)).apply { setMargins(0, 0, 0, dp(context, 4)) }
                            progressDrawable?.setTint(if (equipado) Color.parseColor("#00E5FF") else Color.parseColor("#334155"))
                        })
                        addView(TextView(context).apply {
                            text = if (equipado) "ATIVO NO RACK · ${pStr}" else "EQUIPAR · ${rig.custoCp} CP"
                            textSize = 9f
                            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                            setTextColor(if (equipado) Color.parseColor("#00E676") else Color.parseColor("#FFD600"))
                        })
                        setOnClickListener {
                            txtFeedback.text = RollerCoinStyleRackAndXpEngine.desbloquearOuEquiparRig(context, rig.id)
                            sincronizarHudSala()
                            onAtualizarVitrine3D()
                        }
                    }
                    rowSlots.addView(slotCard)
                }
                gridRigsContainer.addView(rowSlots)
            }
            }
        }

        btnRecharge.setOnClickListener {
            txtFeedback.text = RollerCoinStyleRackAndXpEngine.recarregarEnergiaDiaria(context)
            sincronizarHudSala()
            onAtualizarVitrine3D()
        }

        // Mantém o HUD sincronizado ao reabrir a aba e após tarefas reais.
        val blocoAtualizador: () -> Unit = { sincronizarHudSala() }
        registrarAtualizador(blocoAtualizador)
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        var ultimaAssinaturaHud = ""
        val tick = object : Runnable {
            override fun run() {
                if (!container.isAttachedToWindow) return
                // Só sincroniza quando algo realmente mudou: evita re-layout/refresh
                // contínuo da página (era o que fazia a Arena "se mexer sozinha").
                val hud = RollerCoinStyleRackAndXpEngine.obterEstadoHud(context)
                val assinaturaHud = "${hud.nivel}#${hud.xpAtualNoNivel}#${hud.pctNivel}#" +
                    "${hud.poderTotalFormatado}#${hud.poderPermanenteGhz}#${hud.poderTemporarioGhz}#" +
                    "${hud.bateriaPct}#${hud.computePoints}#${hud.streakDias}#${hud.minutosUsoHoje}#" +
                    hud.rigsEquipadosIds.joinToString("|")
                if (assinaturaHud != ultimaAssinaturaHud) {
                    ultimaAssinaturaHud = assinaturaHud
                    sincronizarHudSala()
                }
                handler.postDelayed(this, 3000L)
            }
        }
        container.addOnAttachStateChangeListener(object : android.view.View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: android.view.View) {
                handler.postDelayed(tick, 1200L)
            }

            override fun onViewDetachedFromWindow(v: android.view.View) {
                handler.removeCallbacks(tick)
                desregistrarAtualizador(blocoAtualizador)
            }
        })

        sincronizarHudSala()
        return container
    }

    private fun titulo(context: Context, texto: String) = TextView(context).apply {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        text = texto
        textSize = 12.5f
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        setTextColor(tema.textPrimary())
        setPadding(0, 0, 0, dp(context, 6))
    }

    private fun criarCardRc(context: Context, corBordaHex: String): LinearLayout =
        object : LinearLayout(context) {
            private val pFx = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            private val gradMatrix = android.graphics.Matrix()
            private var cachedShader: android.graphics.LinearGradient? = null
            private var lastW = 0f
            private var lastH = 0f
            private var faseFx = (Math.random() * 360).toFloat()
            private var lastFx = 0L
            override fun dispatchDraw(canvas: android.graphics.Canvas) {
                val w = width.toFloat(); val h = height.toFloat()
                if (w > 0f && h > 0f) {
                    if (cachedShader == null || w != lastW || h != lastH) {
                        lastW = w; lastH = h
                        cachedShader = android.graphics.LinearGradient(0f, 0f, w, h,
                            intArrayOf(android.graphics.Color.argb(24, 0, 229, 255), android.graphics.Color.TRANSPARENT, android.graphics.Color.argb(20, 250, 204, 21)),
                            floatArrayOf(0f, 0.5f, 1f), android.graphics.Shader.TileMode.CLAMP)
                    }
                    val shift = (kotlin.math.sin(Math.toRadians(faseFx.toDouble())).toFloat() * w * 0.12f)
                    gradMatrix.setTranslate(shift, 0f)
                    cachedShader?.setLocalMatrix(gradMatrix)
                    pFx.shader = cachedShader
                    canvas.drawRoundRect(0f, 0f, w, h, dp(context,12).toFloat(), dp(context,12).toFloat(), pFx)
                    pFx.shader = null
                }
                super.dispatchDraw(canvas)
                val now = System.currentTimeMillis()
                if (isAttachedToWindow && isShown && now - lastFx > 66L) {
                    lastFx = now; faseFx = (faseFx + 2.0f) % 360f
                    postInvalidateOnAnimation()
                } else if (isAttachedToWindow && isShown) postInvalidateOnAnimation()
            }
        }.apply {
            val tema = AppGlobalThemeEngine.obterTemaAtual(context)
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 12).toFloat()
                setColor(tema.bgCard())
                setStroke(dp(context, 2), tema.borderCard())
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, dp(context, 8)) }
        }
}
