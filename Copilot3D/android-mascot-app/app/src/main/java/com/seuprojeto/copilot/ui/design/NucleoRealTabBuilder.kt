package com.seuprojeto.copilot.ui.design

import android.app.ActivityManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.seuprojeto.copilot.CopilotAccessibilityService
import com.seuprojeto.copilot.CopilotInteractionGuard
import com.seuprojeto.copilot.MascotOverlayService
import com.seuprojeto.copilot.automation.engine.BrazilianTemporalChronosEngine
import com.seuprojeto.copilot.automation.engine.NetworkAndVpnPilotEngine
import com.seuprojeto.copilot.data.memory.CentralEventHub

object NucleoRealTabBuilder {

    private val handlerVivo = Handler(Looper.getMainLooper())
    private var tickerAtivo: Runnable? = null

    private fun dp(context: Context, v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    fun construirAbaNucleoReal(
        context: Context,
        onAlternarMascote: () -> Unit,
        onAcionarVoz: () -> Unit,
        onConsultarHubReal: (TextView) -> Unit
    ): LinearLayout {
        pararAtualizacaoAoVivo()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 10), dp(context, 8), dp(context, 10), dp(context, 16))
        }

        val cardAoVivo = criarCard(context, true)
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(context, 6))
        }
        header.addView(TextView(context).apply {
            text = "COPILOT AO VIVO"
            textSize = 13.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        val badge = TextView(context).apply {
            textSize = 10.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(dp(context, 8), dp(context, 3), dp(context, 8), dp(context, 3))
        }
        header.addView(badge)
        cardAoVivo.addView(header)

        val txtSub = TextView(context).apply { textSize = 11.5f; setTextColor(Color.parseColor("#CBD5E1")); setPadding(0, 0, 0, dp(context, 4)) }
        val txtDetalhe = TextView(context).apply { textSize = 10.5f; typeface = Typeface.MONOSPACE; setTextColor(Color.parseColor("#38BDF8")); setPadding(0, 0, 0, dp(context, 10)) }
        cardAoVivo.addView(txtSub)
        cardAoVivo.addView(txtDetalhe)

        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val btnMascote = criarBotao(context, "Ativar Mascote", Color.parseColor("#00E5FF"), Color.parseColor("#0D263B")) { onAlternarMascote() }
        val btnVoz = criarBotao(context, "Falar Agora", Color.WHITE, Color.parseColor("#2962FF")) { onAcionarVoz() }
        row.addView(btnMascote); row.addView(btnVoz)
        cardAoVivo.addView(row)
        root.addView(cardAoVivo)

        val cardStatus = criarCard(context, false)
        val headerStatus = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, dp(context, 8)) }
        headerStatus.addView(TextView(context).apply { text = "STATUS DO COPILOT"; textSize = 13f; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setTextColor(Color.WHITE); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) })
        val txtHub = TextView(context).apply { text = "Consultando..."; textSize = 10.5f; typeface = Typeface.MONOSPACE; setTextColor(Color.parseColor("#38BDF8")) }
        val btnSync = TextView(context).apply {
            text = "Atualizar"; textSize = 10.5f; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setTextColor(Color.parseColor("#00E5FF"))
            setPadding(dp(context, 8), dp(context, 4), dp(context, 8), dp(context, 4))
            background = GradientDrawable().apply { cornerRadius = dp(context, 6).toFloat(); setColor(Color.parseColor("#11223A")); setStroke(1, Color.parseColor("#1E3A5F")) }
            setOnClickListener { txtHub.text = "Sincronizando..."; onConsultarHubReal(txtHub) }
        }
        headerStatus.addView(btnSync); cardStatus.addView(headerStatus)

        val txtIa = TextView(context); val txtSeg = TextView(context); val txtHw = TextView(context); val txtTempo = TextView(context)
        cardStatus.addView(criarLinha(context, "Motor IA", txtIa, true))
        cardStatus.addView(criarLinha(context, "Hub Nuvem", txtHub, false))
        cardStatus.addView(criarLinha(context, "Seguranca", txtSeg, true))
        cardStatus.addView(criarLinha(context, "Hardware", txtHw, false))
        cardStatus.addView(criarLinha(context, "Cronos RJ", txtTempo, true))
        root.addView(cardStatus)
        onConsultarHubReal(txtHub)

        val cardEventos = criarCard(context, false)
        cardEventos.addView(TextView(context).apply { text = "Atividades Reais Registradas"; textSize = 12.5f; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setTextColor(Color.WHITE); setPadding(0, 0, 0, dp(context, 8)) })
        val listaEventos = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        cardEventos.addView(listaEventos); root.addView(cardEventos)

        fun atualizar() {
            val overlay = MascotOverlayService.instance != null
            val acess = try { CopilotAccessibilityService.instance != null } catch (_: Exception) { false }
            val podeTocar = CopilotInteractionGuard.podeCapturarToques(context)
            val snap = BrazilianTemporalChronosEngine.obterSnapshotTemporalAtual()

            if (overlay) { badge.text = "FLUTUANTE ATIVO"; badge.setTextColor(Color.parseColor("#00E676")); badge.background = GradientDrawable().apply { cornerRadius = dp(context,6).toFloat(); setColor(Color.parseColor("#0B291E")) }; btnMascote.text = "Ocultar Mascote" }
            else { badge.text = "EM STANDBY"; badge.setTextColor(Color.parseColor("#38BDF8")); badge.background = GradientDrawable().apply { cornerRadius = dp(context,6).toFloat(); setColor(Color.parseColor("#0E2238")) }; btnMascote.text = "Ativar Mascote" }

            txtSub.text = if (overlay) "Assistente visivel na tela." else "Nucleo pronto em segundo plano."
            txtDetalhe.text = "Acessibilidade: ${if (acess) "Conectada" else "Desligada"} · Toques: ${if (podeTocar) "Autorizados" else "Pass-Through"}"

            val sp = context.getSharedPreferences("copilot_free_models_2026", Context.MODE_PRIVATE)
            txtIa.text = sp.getString("modelo_ativo_nome", "Pollinations Coder (Zero-Key)") ?: "Zero-Key"; txtIa.setTextColor(Color.parseColor("#00E676"))
            txtSeg.text = if (podeTocar) "Opt-In Ativo" else "Bloqueio Seguro"; txtSeg.setTextColor(Color.parseColor("#00E5FF"))
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager; val mi = ActivityManager.MemoryInfo(); am.getMemoryInfo(mi)
            val ramLivre = mi.availMem / (1024L * 1024L)
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager; val bat = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            txtHw.text = "RAM Livre: ${ramLivre} MB · Bateria: $bat%"; txtHw.setTextColor(Color.parseColor("#E2E8F0"))
            val hRest = snap.minutosRestantesNoDia / 60; val mRest = snap.minutosRestantesNoDia % 60
            txtTempo.text = "${snap.dataHoraFormatada} (Fecha em ${hRest}h ${mRest}m)"; txtTempo.setTextColor(Color.parseColor("#38BDF8"))
            txtHw.text = "${txtHw.text} · ${NetworkAndVpnPilotEngine.obterDiagnosticoRedeCompleto(context)}"

            listaEventos.removeAllViews()
            val recentes = CentralEventHub.listarEventosRecentes(15)
                .distinctBy { "${it.titulo}|${it.detalhe}" }
                .take(6)
            if (recentes.isEmpty()) {
                listaEventos.addView(TextView(context).apply { text = "Aguardando primeira acao."; textSize = 11f; setTextColor(Color.parseColor("#64748B")) })
            } else {
                for (ev in recentes) {
                    listaEventos.addView(TextView(context).apply { text = "[${ev.horaBr}] ${ev.titulo}: ${ev.detalhe}"; textSize = 11f; setTextColor(Color.parseColor("#CBD5E1")); setPadding(0, dp(context,4), 0, dp(context,4)) })
                }
            }
        }
        atualizar()
        val loop = object : Runnable { override fun run() { if (root.isAttachedToWindow) { atualizar(); handlerVivo.postDelayed(this, 3000L) } } }
        tickerAtivo = loop
        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) { handlerVivo.removeCallbacks(loop); handlerVivo.postDelayed(loop, 3000L) }
            override fun onViewDetachedFromWindow(v: View) { handlerVivo.removeCallbacks(loop) }
        })
        return root
    }

    fun pararAtualizacaoAoVivo() { tickerAtivo?.let { handlerVivo.removeCallbacks(it) }; tickerAtivo = null }

    private fun criarCard(context: Context, destaque: Boolean): LinearLayout {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 12).toFloat()
                setColor(tema.bgCard())
                setStroke(dp(context, 2), if (destaque) tema.accent() else tema.borderCard())
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, dp(context, 8)) }
        }
    }

    private fun criarLinha(context: Context, chave: String, valor: TextView, par: Boolean): LinearLayout {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(context, 34)
            setPadding(dp(context, 8), dp(context, 6), dp(context, 8), dp(context, 6))
            background = GradientDrawable().apply {
                setColor(if (par) tema.bgInput() else tema.bgCard())
                setStroke(1, tema.borderCard())
            }
            addView(TextView(context).apply {
                text = chave
                textSize = 11.5f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(tema.textSecondary())
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.75f)
            })
            valor.apply {
                textSize = 11f
                gravity = Gravity.END
                typeface = Typeface.MONOSPACE
                setTextColor(tema.textPrimary())
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.5f)
            }
            addView(valor)
        }
    }

    private fun criarBotao(context: Context, rotulo: String, corTexto: Int, corFundo: Int, onClick: () -> Unit): TextView {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val primario = corFundo == Color.parseColor("#2962FF")
        return TextView(context).apply {
            text = rotulo
            textSize = 11.5f
            AppGlobalThemeEngine.estilizarBotaoPadrao(
                context,
                this,
                if (primario) AppGlobalThemeEngine.EstiloBotaoApp.PRIMARIO else AppGlobalThemeEngine.EstiloBotaoApp.SECUNDARIO
            )
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(3, 0, 3, 0)
            }
            setOnClickListener { onClick() }
        }
    }
}
