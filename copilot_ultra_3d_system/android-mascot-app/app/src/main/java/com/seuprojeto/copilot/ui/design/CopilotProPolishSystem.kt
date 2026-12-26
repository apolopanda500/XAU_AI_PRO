package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.text.TextUtils
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.seuprojeto.copilot.R

/**
 * Acabamento visual global do Copilot:
 * - cabeçalho enxuto (44dp) com marca + selo + status
 * - barra de abas profissional (42dp, indicador ciano inferior)
 * - botões compactos (32dp, raio 10dp, tipografia limpa)
 * - títulos de seção discretos
 */
object CopilotProPolishSystem {

    val FONTE_UI_LIMPA: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    val FONTE_UI_BOLD: Typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)

    const val COR_FUNDO = "#070B14"
    const val COR_BARRA = "#090E1A"
    const val COR_PRIMARIA = "#00E5FF"
    const val COR_TEXTO = "#F8FAFC"
    const val COR_TEXTO_MUTED = "#94A3B8"
    const val COR_TEXTO_SUAVE = "#CBD5E1"
    const val COR_ATIVO_FUNDO = "#0E1729"
    const val COR_ONLINE = "#00E676"

    const val ALTURA_CABECALHO_DP = 44
    const val ALTURA_ABAS_DP = 42
    const val ALTURA_BOTAO_DP = 32

    fun dp(context: Context, valor: Int): Int =
        (valor * context.resources.displayMetrics.density).toInt()

    /** 1. Cabeçalho superior limpo: selo + nome + status discreto. */
    fun criarCabecalhoSuperiorProfissional(
        context: Context,
        statusOnline: Boolean = true
    ): LinearLayout {
        val padH = dp(context, 14)
        val padV = dp(context, 6)

        val temaGlobal = AppGlobalThemeEngine.obterTemaAtual(context)
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(padH, padV, padH, padV)
            setBackgroundColor(temaGlobal.bgRoot())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(context, ALTURA_CABECALHO_DP)
            )

            val iconeMarca = ImageView(context).apply {
                setImageResource(R.drawable.ic_copilot_seal_robot)
                layoutParams = LinearLayout.LayoutParams(dp(context, 26), dp(context, 26)).apply {
                    marginEnd = dp(context, 8)
                }
            }

            val tituloApp = TextView(context).apply {
                text = "Copilot"
                textSize = 15f
                typeface = FONTE_UI_BOLD
                includeFontPadding = false
                setTextColor(temaGlobal.textPrimary())
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            val pillStatus = TextView(context).apply {
                text = if (statusOnline) "● Online" else "● Offline"
                textSize = 11f
                typeface = FONTE_UI_LIMPA
                includeFontPadding = false
                setTextColor(
                    if (statusOnline) Color.parseColor(COR_ONLINE)
                    else temaGlobal.textSecondary()
                )
                setPadding(dp(context, 10), 0, dp(context, 10), 0)
                gravity = Gravity.CENTER
                minHeight = dp(context, 24)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(context, 20).toFloat()
                    setColor(temaGlobal.bgInput())
                    setStroke(1, temaGlobal.borderCard())
                }
            }

            addView(iconeMarca)
            addView(tituloApp)
            addView(pillStatus)
        }
    }

    /** 2. Barra de abas profissional (42dp, indicador inferior ciano na aba ativa). */
    fun criarBarraAbasProfissional(
        context: Context,
        abas: List<String>,
        indiceAtivo: Int,
        onSelecionarAba: (Int) -> Unit
    ): LinearLayout {
        val barra = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(AppGlobalThemeEngine.obterTemaAtual(context).bgCard())
            setPadding(dp(context, 4), 0, dp(context, 4), 0)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(context, ALTURA_ABAS_DP)
            )
        }

        abas.forEachIndexed { idx, nome ->
            val tab = TextView(context).apply {
                text = nome
                textSize = 11.5f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                includeFontPadding = false
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            }
            aplicarEstadoAba(context, tab, idx == indiceAtivo)
            tab.setOnClickListener { onSelecionarAba(idx) }
            barra.addView(tab)
        }
        return barra
    }

    /** Repinta uma aba (ativa = destaque + barra inferior), respeitando o tema global. */
    fun aplicarEstadoAba(context: Context, view: TextView, ativa: Boolean) {
        val tema = runCatching { AppGlobalThemeEngine.obterTemaAtual(context) }.getOrNull()
        val corPrimaria = tema?.accent() ?: Color.parseColor(COR_PRIMARIA)
        val corInativa = tema?.textSecondary() ?: Color.parseColor("#64748B")
        val corFundoAtivo = when {
            tema == null -> Color.parseColor(COR_ATIVO_FUNDO)
            tema.isLight -> Color.parseColor("#E0F2FE")
            else -> tema.bgInput() // Ultra Dark/outros dark: superfície escura, não clara
        }
        view.typeface = if (ativa) FONTE_UI_BOLD else FONTE_UI_LIMPA
        view.setTextColor(if (ativa) corPrimaria else corInativa)
        view.background = if (ativa) {
            val altura = dp(context, ALTURA_ABAS_DP)
            val fundo = GradientDrawable().apply { setColor(corFundoAtivo) }
            val linha = GradientDrawable().apply { setColor(corPrimaria) }
            LayerDrawable(arrayOf(fundo, linha)).apply {
                setLayerInset(1, dp(context, 10), (altura - dp(context, 3)).coerceAtLeast(0), dp(context, 10), 0)
            }
        } else {
            GradientDrawable().apply { setColor(Color.TRANSPARENT) }
        }
    }

    /** 3. Botão compacto moderno (32dp, raio 10dp, sem gritaria). */
    fun criarBotaoCompactoPro(
        context: Context,
        rotulo: String,
        destaquePrimario: Boolean = false,
        perigo: Boolean = false,
        onClick: () -> Unit
    ): TextView {
        return TextView(context).apply {
            text = formatarRotuloElegante(rotulo)
            textSize = 11.5f
            ellipsize = TextUtils.TruncateAt.END
            includeFontPadding = false
            maxLines = 1
            estilizarBotaoCompactoPro(context, this, destaquePrimario, perigo)
            setOnClickListener { onClick() }
        }
    }
    fun estilizarBotaoCompactoPro(
        context: Context,
        view: TextView,
        destaquePrimario: Boolean = false,
        perigo: Boolean = false
    ) {
        val estilo = when {
            perigo -> AppGlobalThemeEngine.EstiloBotaoApp.PERIGO
            destaquePrimario -> AppGlobalThemeEngine.EstiloBotaoApp.PRIMARIO
            else -> AppGlobalThemeEngine.EstiloBotaoApp.SECUNDARIO
        }
        view.textSize = 11.5f
        view.includeFontPadding = false
        view.maxLines = 1
        view.ellipsize = TextUtils.TruncateAt.END
        AppGlobalThemeEngine.estilizarBotaoPadrao(context, view, estilo)
        view.minHeight = dp(context, ALTURA_BOTAO_DP)
    }
    fun criarTituloSecaoLimpo(context: Context, texto: String): TextView {
        return TextView(context).apply {
            this.text = texto.uppercase()
            textSize = 10.5f
            val tema = runCatching { AppGlobalThemeEngine.obterTemaAtual(context) }.getOrNull()
            setTextColor(tema?.textPrimary() ?: Color.parseColor(COR_TEXTO_SUAVE))
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            letterSpacing = 0.08f
            setPadding(dp(context, 2), dp(context, 10), dp(context, 2), dp(context, 4))
        }
    }
    fun formatarRotuloElegante(bruto: String): String {
        val limpo = bruto.trim()
        if (limpo.isEmpty()) return limpo
        val apenasLetras = limpo.filter { it.isLetter() }
        return if (apenasLetras.length > 4 && apenasLetras.all { it.isUpperCase() }) {
            limpo.lowercase().split(" ").joinToString(" ") { palavra ->
                palavra.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            }
        } else {
            limpo
        }
    }
}
