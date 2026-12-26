/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Design System Unificado 2026/2027 — 10/10)
 * ============================================================================
 */
package com.seuprojeto.copilot

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.seuprojeto.copilot.ui.design.AppGlobalThemeEngine
import com.seuprojeto.copilot.ui.design.CopilotProPolishSystem

object CopilotDesignSystem {

    val COLOR_BG          = Color.parseColor("#090D16")
    val COLOR_SURFACE     = Color.parseColor("#101827")
    val COLOR_SURFACE_ALT = Color.parseColor("#0C1422")
    val COLOR_BORDER      = Color.parseColor("#243041")
    val COLOR_BORDER_SOFT = Color.parseColor("#1A2636")
    val COLOR_PRIMARY     = Color.parseColor("#38BDF8")
    val COLOR_ULTRA       = Color.parseColor("#F59E0B")
    val COLOR_SUCCESS     = Color.parseColor("#22C55E")
    val COLOR_ALERT       = Color.parseColor("#EF4444")
    val COLOR_TEXT        = Color.parseColor("#F8FAFC")
    val COLOR_TEXT_MUTED  = Color.parseColor("#9FB0C7")

    private val REGEX_NUMERICO = Regex("^[+\\-]?[0-9.,%/:xX\\s]+.*$")

    fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()

    private fun roundedBg(color: Int, radiusDp: Int, strokeColor: Int? = null, strokeDp: Int = 1): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = radiusDp.toFloat()
            if (strokeColor != null) setStroke(strokeDp, strokeColor)
        }

    private fun compactarTexto(bruto: String): String = bruto
        .replace("ATIVAR ", "")
        .replace("DESATIVAR ", "")
        .replace("CONFIGURAR ", "")
        .replace("AUTOMÁTICO", "AUTO")
        .replace("AUTOMATICO", "AUTO")
        .replace("INICIAR ", "")
        .trim()

    fun createCard(context: Context): LinearLayout = LinearLayout(context).apply {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        orientation = LinearLayout.VERTICAL
        setPadding(dp(context, 12), dp(context, 9), dp(context, 12), dp(context, 9))
        val radius = dp(context, 12).toFloat()

        if (tema.isLight) {
            background = roundedBg(tema.bgCard(), dp(context, 12), tema.borderCard(), dp(context, 1))
            elevation = dp(context, 3).toFloat()
        } else {
            val base = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(tema.bgCard(), tema.bgInput())
            ).apply {
                cornerRadius = radius
                setStroke(dp(context, 2), tema.borderCard())
            }
            val topLine = GradientDrawable().apply {
                cornerRadius = radius
                setColor(Color.TRANSPARENT)
                setStroke(dp(context, 1), Color.argb(50, Color.red(tema.accent()), Color.green(tema.accent()), Color.blue(tema.accent())))
            }
            background = LayerDrawable(arrayOf(base, topLine)).apply {
                setLayerInset(1, dp(context, 1), 0, dp(context, 1), dp(context, 1))
            }
            elevation = dp(context, 6).toFloat()
        }

        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            setMargins(0, 0, 0, dp(context, 8))
        }
    }

    fun createGridRow(context: Context, columns: Int): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        weightSum = columns.toFloat()
        gravity = Gravity.CENTER_VERTICAL
    }

    fun createStructuredTable(
        context: Context,
        rows: List<Pair<String, String>>
    ): LinearLayout = LinearLayout(context).apply {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        orientation = LinearLayout.VERTICAL
        background = roundedBg(tema.bgCard(), dp(context, 12), tema.borderCard(), dp(context, 1))
        setPadding(dp(context, 8), dp(context, 4), dp(context, 8), dp(context, 4))

        for ((index, pair) in rows.withIndex()) {
            val valueText = pair.second.trim()
            val numericLike = REGEX_NUMERICO.matches(valueText)
            val isHeader = index == 0
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(context, 36)
                setPadding(dp(context, 6), dp(context, 5), dp(context, 6), dp(context, 5))
                background = roundedBg(
                    when {
                        isHeader -> tema.bgBar()
                        index % 2 == 1 -> tema.bgInput()
                        else -> tema.bgCard()
                    },
                    dp(context, 6)
                )
            }
            row.addView(TextView(context).apply {
                text = pair.first
                textSize = 10.5f
                setTextColor(if (isHeader) tema.accent() else tema.textSecondary())
                typeface = if (isHeader) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT
                letterSpacing = 0.01f
                includeFontPadding = false
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            row.addView(TextView(context).apply {
                text = valueText
                textSize = if (isHeader) 10.5f else 11.5f
                setTextColor(if (isHeader) tema.accent() else tema.textPrimary())
                typeface = when {
                    isHeader -> Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    numericLike -> Typeface.MONOSPACE
                    else -> Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                gravity = Gravity.END
                includeFontPadding = false
                setLineSpacing(0f, 1.08f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f).apply {
                    marginStart = dp(context, 6)
                }
            })
            if (index > 0) {
                addView(View(context).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 1)).apply {
                        setMargins(0, dp(context, 1), 0, dp(context, 1))
                    }
                    setBackgroundColor(tema.borderCard())
                })
            }
            addView(row)
        }
    }

    fun createPrimaryButton(
        context: Context,
        label: String,
        bgColor: Int = COLOR_PRIMARY,
        onClick: () -> Unit
    ): Button = createButton(
        context,
        label,
        tone = toneDaCor(bgColor),
        enabled = true,
        onClick = onClick
    )

    enum class Tone { PRIMARY, SUCCESS, WARNING, DANGER, NEUTRAL }

    private fun toneDaCor(cor: Int): Tone = when (cor) {
        COLOR_SUCCESS, Color.parseColor("#22C55E"), Color.parseColor("#10B981"),
        Color.parseColor("#059669"), Color.parseColor("#134E4A") -> Tone.SUCCESS
        COLOR_ULTRA, Color.parseColor("#F59E0B"), Color.parseColor("#D97706"),
        Color.parseColor("#0EA5E9") -> Tone.WARNING
        COLOR_ALERT, Color.parseColor("#DC2626") -> Tone.DANGER
        COLOR_PRIMARY, Color.parseColor("#38BDF8") -> Tone.PRIMARY
        else -> Tone.NEUTRAL
    }

    fun createButton(
        context: Context,
        label: String,
        tone: Tone = Tone.PRIMARY,
        enabled: Boolean = true,
        compact: Boolean = false,
        onClick: () -> Unit
    ): Button = Button(context).apply {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        isAllCaps = false
        text = CopilotProPolishSystem.formatarRotuloElegante(compactarTexto(label))
        includeFontPadding = false
        isFocusable = false
        isFocusableInTouchMode = false
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END

        if (enabled) {
            CopilotProPolishSystem.estilizarBotaoCompactoPro(
                context,
                this,
                destaquePrimario = tone == Tone.PRIMARY || tone == Tone.SUCCESS,
                perigo = tone == Tone.DANGER
            )
        } else {
            textSize = 11.5f
            typeface = CopilotProPolishSystem.FONTE_UI_LIMPA
            setTextColor(tema.textSecondary())
            gravity = Gravity.CENTER
            setPadding(dp(context, 8), dp(context, 4), dp(context, 8), dp(context, 4))
            minHeight = dp(context, 29)
            background = roundedBg(tema.bgInput(), dp(context, 9), tema.borderCard(), dp(context, 1))
        }

        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            setMargins(0, dp(context, if (compact) 2 else 3), 0, dp(context, if (compact) 2 else 3))
        }
        isEnabled = enabled
        if (enabled) setOnClickListener { onClick() }
    }

    fun createChoiceChip(
        context: Context,
        label: String,
        selected: Boolean,
        accent: Int = COLOR_PRIMARY,
        onClick: () -> Unit
    ): Button = Button(context).apply {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        isAllCaps = false
        text = compactarTexto(label)
        textSize = 10.5f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        gravity = Gravity.CENTER
        includeFontPadding = false
        isFocusable = false
        isFocusableInTouchMode = false
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        minHeight = dp(context, 30)
        minWidth = 0
        backgroundTintList = null
        stateListAnimator = null
        elevation = 0f
        setPadding(dp(context, 6), dp(context, 3), dp(context, 6), dp(context, 3))
        background = if (selected) {
            GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(
                clarear(accent, 0.12f), accent
            )).apply {
                cornerRadius = dp(context, 999).toFloat()
                setStroke(dp(context, 1), clarear(accent, 0.35f))
            }
        } else {
            roundedBg(tema.bgInput(), dp(context, 999), tema.borderCard(), dp(context, 1))
        }
        setTextColor(if (selected) Color.WHITE else tema.textSecondary())
        setOnClickListener { onClick() }
    }

    private fun clarear(cor: Int, fator: Float): Int {
        val r = (Color.red(cor) + (255 - Color.red(cor)) * fator).toInt().coerceIn(0, 255)
        val g = (Color.green(cor) + (255 - Color.green(cor)) * fator).toInt().coerceIn(0, 255)
        val b = (Color.blue(cor) + (255 - Color.blue(cor)) * fator).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    fun createBadgePill(
        context: Context,
        text: String,
        isOk: Boolean
    ): TextView = TextView(context).apply {
        this.text = text
        textSize = 11f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setTextColor(if (isOk) COLOR_SUCCESS else COLOR_ULTRA)
        gravity = Gravity.CENTER
        letterSpacing = 0.01f
        setPadding(dp(context, 9), dp(context, 4), dp(context, 9), dp(context, 4))
        background = roundedBg(
            if (isOk) Color.parseColor("#10261B") else Color.parseColor("#2A2111"),
            dp(context, 999),
            if (isOk) Color.parseColor("#1F7A4D") else Color.parseColor("#8A6420"),
            dp(context, 1)
        )
    }

    fun createSectionTitle(context: Context, title: String): TextView = TextView(context).apply {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        text = CopilotProPolishSystem.formatarRotuloElegante(title)
        textSize = 11.5f
        typeface = CopilotProPolishSystem.FONTE_UI_BOLD
        setTextColor(tema.textPrimary())
        setPadding(dp(context, 2), dp(context, 2), dp(context, 2), dp(context, 2))
        includeFontPadding = false
    }

    fun createSecondaryText(context: Context, text: String): TextView = TextView(context).apply {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        this.text = compactarTexto(text)
        textSize = 11.5f
        setTextColor(tema.textSecondary())
        setLineSpacing(0f, 1.12f)
        includeFontPadding = false
    }

    fun createPrimaryText(context: Context, text: String): TextView = TextView(context).apply {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        this.text = compactarTexto(text)
        textSize = 13f
        setTextColor(tema.textPrimary())
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setLineSpacing(0f, 1.1f)
        includeFontPadding = false
    }

    fun createSelectionTile(
        context: Context,
        titulo: String,
        subtitulo: String? = null,
        selecionado: Boolean,
        accent: Int = COLOR_PRIMARY,
        onClick: () -> Unit
    ): Button = Button(context).apply {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        isAllCaps = false
        text = if (subtitulo.isNullOrBlank()) titulo else "$titulo\n$subtitulo"
        textSize = 11f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        gravity = Gravity.CENTER
        includeFontPadding = false
        setLineSpacing(0f, 1.06f)
        setTextColor(if (selecionado) Color.WHITE else tema.textPrimary())
        background = roundedBg(
            if (selecionado) (if (tema.isLight) accent else Color.parseColor("#16244A")) else tema.bgInput(),
            dp(context, 12),
            if (selecionado) accent else tema.borderCard(),
            dp(context, if (selecionado) 2 else 1)
        )
        minHeight = dp(context, 46)
        setPadding(dp(context, 5), dp(context, 4), dp(context, 5), dp(context, 4))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(context, if (subtitulo.isNullOrBlank()) 46 else 58)
        )
        setOnClickListener { onClick() }
    }

    fun createPillButton(
        context: Context,
        label: String,
        color: Int = COLOR_PRIMARY,
        selecionado: Boolean = false,
        onClick: () -> Unit
    ): Button = Button(context).apply {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        isAllCaps = false
        text = label
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
        textSize = 10f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        gravity = Gravity.CENTER
        setTextColor(if (selecionado) Color.WHITE else tema.textPrimary())
        background = roundedBg(
            if (selecionado) color else tema.bgInput(),
            dp(context, 999),
            if (selecionado) Color.argb(255, 255, 255, 255) else tema.borderCard(),
            dp(context, if (selecionado) 2 else 1)
        )
        minHeight = dp(context, 36)
        setPadding(dp(context, 3), 0, dp(context, 3), 0)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(context, 36)
        ).apply { setMargins(dp(context, 2), 0, dp(context, 2), 0) }
        setOnClickListener { onClick() }
    }

    fun createSuccessButton(
        context: Context,
        label: String,
        onClick: () -> Unit
    ): Button = createButton(context, label, tone = Tone.SUCCESS, onClick = onClick)

    fun createDangerButton(
        context: Context,
        label: String,
        onClick: () -> Unit
    ): Button = createButton(context, label, tone = Tone.DANGER, onClick = onClick)

    fun createGhostButton(
        context: Context,
        label: String,
        onClick: () -> Unit
    ): Button = createButton(context, label, tone = Tone.NEUTRAL, onClick = onClick)
}
