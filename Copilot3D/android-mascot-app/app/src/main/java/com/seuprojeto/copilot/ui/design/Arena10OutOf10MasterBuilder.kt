package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.seuprojeto.copilot.MascotAvatarView
import com.seuprojeto.copilot.MascotOverlayService
import com.seuprojeto.copilot.automation.engine.RealtimeNotificationCommandCenter
import com.seuprojeto.copilot.automation.engine.ZeroConfigAutoBootstrap
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import com.seuprojeto.copilot.domain.rpg.MasterProgressionSystem
import java.io.File

object Arena10OutOf10MasterBuilder {

    private fun dp(context: Context, v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    fun auditarERepararCodigosVivos(context: Context): String {
        val sp = context.getSharedPreferences("copilot_prefs", Context.MODE_PRIVATE)
        var reparos = 0
        if (sp.getBoolean("corpo_completo_ativo", false)) {
            sp.edit().putBoolean("corpo_completo_ativo", false).apply(); reparos++
        }
        if (sp.getString("gear_roupa_id", "").isNullOrBlank()) {
            sp.edit().putString("gear_roupa_id", "CYBER_ARMOR").apply(); reparos++
        }
        if (sp.getString("gear_cabeca_id", "").isNullOrBlank()) {
            sp.edit().putString("gear_cabeca_id", "VISOR").apply(); reparos++
        }
        if (sp.getString("gear_costas_id", "").isNullOrBlank()) {
            sp.edit().putString("gear_costas_id", "ASAS").apply(); reparos++
        }
        listOf("plugins", "mods", "scripts", "canvas", "anexos", "audios", "recortes").forEach { sub ->
            val d = File(context.filesDir, "copilot_workspace/$sub")
            if (!d.exists()) { d.mkdirs(); reparos++ }
        }
        runCatching { ZeroConfigAutoBootstrap.inicializarDeFabrica(context) }
        runCatching { RealtimeNotificationCommandCenter.garantirCanalNotificacao(context) }
        runCatching { MascotOverlayService.instance?.aplicarConfiguracoes() }
        val msg = if (reparos > 0) "Auto-reparo: $reparos item(ns) corrigido(s) e sincronizado(s)." else "Todos os motores da Arena verificados e vivos."
        CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Auditoria Arena 3D", msg)
        return msg
    }

    fun construirAbaArena10OutOf10(
        context: Context,
        previewAvatarView: MascotAvatarView,
        onSincronizarOverlay: () -> Unit
    ): LinearLayout {
        auditarERepararCodigosVivos(context)
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 10), dp(context, 8), dp(context, 10), dp(context, 18))
        }
        val sp = context.getSharedPreferences("copilot_prefs", Context.MODE_PRIVATE)
        val cardHero = criarCard(context, true)
        val rowHero = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        sp.edit().putBoolean("corpo_completo_ativo", false).apply()
        previewAvatarView.layoutParams = LinearLayout.LayoutParams(dp(context, 112), dp(context, 128)).apply {
            setMargins(0, 0, dp(context, 12), 0)
        }
        rowHero.addView(previewAvatarView)

        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        col.addView(TextView(context).apply {
            text = "ARENA 3D & PODERES"
            textSize = 13.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(tema.textPrimary())
        })
        val txtNivel = TextView(context).apply {
            textSize = 11.5f
            typeface = Typeface.MONOSPACE
            setTextColor(tema.accent())
            setPadding(0, dp(context, 4), 0, dp(context, 4))
        }
        col.addView(txtNivel)
        val barra = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 8)).apply {
                setMargins(0, 0, 0, dp(context, 6))
            }
        }
        col.addView(barra)
        rowHero.addView(col)
        cardHero.addView(rowHero)

        fun atualizar() {
            val nivel = MasterProgressionSystem.obterNivel(context)
            val xp = MasterProgressionSystem.obterXpAtual(context)
            val patente = MasterProgressionSystem.obterPatenteAtual(context).titulo
            val est = LevelEvolution3DVisualSystem.obterEstagioPorNivel(nivel)
            val meta = MasterProgressionSystem.NIVEIS_25.firstOrNull { it.nivel == nivel }?.xpNecessario ?: 100
            val streak = context.getSharedPreferences("copilot_gamer_streak_v12", Context.MODE_PRIVATE)
                .getInt("streak_dias_consecutivos", 0)
            val mult = when {
                streak >= 7 -> "1.5x"
                streak >= 3 -> "1.2x"
                else -> "1.0x"
            }
            val pct = (xp * 100 / meta.coerceAtLeast(1)).coerceIn(0, 100)
            txtNivel.text = "Nível $nivel · $patente · $xp XP · Estilo ${est.nomeEstilo}\nProgresso $pct% · Streak ${streak}d ($mult)"
            barra.progress = pct
        }
        atualizar()

        val rowAcoes = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(context, 8), 0, 0)
        }
        rowAcoes.addView(compacto(context, "Auditar & Reparar", true) {
            auditarERepararCodigosVivos(context)
            previewAvatarView.aplicarAparenciaSalva()
            previewAvatarView.invalidate()
            onSincronizarOverlay()
        })
        cardHero.addView(rowAcoes)
        root.addView(cardHero)

        root.addView(
            MascotCustomProfileAndPowerHub.criarCardPerfilEPoderMascote(context) {
                previewAvatarView.aplicarAparenciaSalva()
                previewAvatarView.invalidate()
                onSincronizarOverlay()
            }
        )

        root.addView(
            RollerCoinArenaFullSuite.criarPainelRollerCoinCompleto(context) {
                previewAvatarView.aplicarAparenciaSalva()
                previewAvatarView.invalidate()
                onSincronizarOverlay()
            }
        )

        root.addView(
            MascotCatalogAndValidationPanel.criarPainel(context) {
                atualizar()
                previewAvatarView.aplicarAparenciaSalva()
                previewAvatarView.invalidate()
                onSincronizarOverlay()
            }
        )

        // Árvore RPG Constelação com formas próprias e gestos sincronizados no mascote
        val cardArvore = criarCard(context, false)
        cardArvore.addView(TextView(context).apply {
            text = "Árvore de Habilidades & Gestos Sincronizados"
            textSize = 12.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(tema.textPrimary())
            setPadding(0, 0, 0, dp(context, 6))
        })

        val habAtiva = RpgSkillTreeAndGestureSyncEngine.obterHabilidadeAtiva(context)
        val txtBannerSkill = TextView(context).apply {
            text = "Ativa: ${habAtiva.nome} (${habAtiva.bonusTexto}) · Gesto: ${habAtiva.gestoAtivado.titulo}"
            textSize = 11f
            setTextColor(tema.accent())
            setPadding(0, dp(context, 6), 0, 0)
        }

        val arvoreView = RpgConstellationTreeView(context) { noTocado, desbloqueado ->
            if (desbloqueado) {
                txtBannerSkill.text = "Ativa: ${noTocado.nome} (${noTocado.bonusTexto}) · Gesto: ${noTocado.gestoAtivado.titulo}"
                previewAvatarView.invalidate()
                onSincronizarOverlay()
            } else {
                txtBannerSkill.text = "🔒 ${noTocado.nome} — Requer Nível ${noTocado.nivelRequerido} (${noTocado.bonusTexto})"
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 310))
        }
        cardArvore.addView(arvoreView)
        cardArvore.addView(txtBannerSkill)
        root.addView(cardArvore)

        val cardCantos = criarCard(context, false)
        val rowCantos = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(
            "Sup. Esq" to CantoTelaMascote.SUPERIOR_ESQUERDO,
            "Sup. Dir" to CantoTelaMascote.SUPERIOR_DIREITO,
            "Inf. Esq" to CantoTelaMascote.INFERIOR_ESQUERDO,
            "Inf. Dir" to CantoTelaMascote.INFERIOR_DIREITO
        ).forEach { (lbl, enumCanto) ->
            rowCantos.addView(compacto(context, lbl, false) {
                MascotCornerAnchorController.salvarCanto(context, enumCanto)
                MascotOverlayService.instance?.reancorarMascoteNoCanto()
            })
        }
        cardCantos.addView(rowCantos)
        root.addView(cardCantos)

        val handlerArena = android.os.Handler(android.os.Looper.getMainLooper())
        val tickArena = object : Runnable {
            override fun run() {
                if (!root.isAttachedToWindow) return
                atualizar()
                handlerArena.postDelayed(this, 4000L)
            }
        }
        root.addOnAttachStateChangeListener(object : android.view.View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: android.view.View) {
                handlerArena.postDelayed(tickArena, 600L)
            }

            override fun onViewDetachedFromWindow(v: android.view.View) {
                handlerArena.removeCallbacks(tickArena)
            }
        })
        return root
    }

    private fun criarCard(context: Context, destaque: Boolean): LinearLayout {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 12).toFloat()
                setColor(tema.bgCard())
                setStroke(dp(context, if (destaque) 2 else 1), if (destaque) tema.accent() else tema.borderCard())
            }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, 0, 0, dp(context, 8))
            }
        }
    }

    private fun compacto(context: Context, rotulo: String, destaque: Boolean, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = rotulo
            textSize = 10.5f
            AppGlobalThemeEngine.estilizarBotaoPadrao(
                context,
                this,
                if (destaque) AppGlobalThemeEngine.EstiloBotaoApp.PRIMARIO else AppGlobalThemeEngine.EstiloBotaoApp.SECUNDARIO
            )
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(2, 0, 2, 0)
            }
            setOnClickListener { onClick() }
        }
    }
}
