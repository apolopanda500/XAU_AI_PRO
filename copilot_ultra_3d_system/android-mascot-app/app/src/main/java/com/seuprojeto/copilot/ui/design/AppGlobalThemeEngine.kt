package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView

enum class TemaGlobalApp(
    val id: String,
    val nomeExibicao: String,
    val bgRootHex: String,
    val bgCardHex: String,
    val bgInputHex: String,
    val bgBarHex: String,
    val borderCardHex: String,
    val accentHex: String,
    val accentAltHex: String,
    val textPrimaryHex: String,
    val textSecondaryHex: String,
    val isLight: Boolean
) {
    PADRAO_CYBER(
        id = "THEME_PADRAO",
        nomeExibicao = "Padrão Cyber",
        bgRootHex = "#070B14",
        bgCardHex = "#0C1324",
        bgInputHex = "#0A101D",
        bgBarHex = "#090E1A",
        borderCardHex = "#1E3254",
        accentHex = "#00E5FF",
        accentAltHex = "#38BDF8",
        textPrimaryHex = "#F1F5F9",
        textSecondaryHex = "#94A3B8",
        isLight = false
    ),
    ULTRA_DARK(
        id = "THEME_DARK",
        nomeExibicao = "Ultra Dark",
        bgRootHex = "#000000",
        bgCardHex = "#0A0A0D",
        bgInputHex = "#141418",
        bgBarHex = "#050507",
        borderCardHex = "#27272A",
        accentHex = "#A855F7",
        accentAltHex = "#EC4899",
        textPrimaryHex = "#FAFAFA",
        textSecondaryHex = "#A1A1AA",
        isLight = false
    ),
    ROBOTICO_TACTICAL(
        id = "THEME_ROBOTIC",
        nomeExibicao = "Robótico",
        bgRootHex = "#080C07",
        bgCardHex = "#10170E",
        bgInputHex = "#0C120B",
        bgBarHex = "#0A0F09",
        borderCardHex = "#253D1E",
        accentHex = "#FACC15",
        accentAltHex = "#00E676",
        textPrimaryHex = "#ECFCCB",
        textSecondaryHex = "#A3E635",
        isLight = false
    ),
    CLARO_LIGHT(
        id = "THEME_LIGHT",
        nomeExibicao = "Claro (Light)",
        bgRootHex = "#EEF2F6",
        bgCardHex = "#FFFFFF",
        bgInputHex = "#E2E8F0",
        bgBarHex = "#FFFFFF",
        borderCardHex = "#CBD5E1",
        accentHex = "#0284C7",
        accentAltHex = "#0F766E",
        textPrimaryHex = "#0F172A",
        textSecondaryHex = "#475569",
        isLight = true
    ),
    AMARELO_SOLAR(
        id = "THEME_YELLOW",
        nomeExibicao = "Amarelo Solar",
        bgRootHex = "#FFF8E1",
        bgCardHex = "#FFFDF5",
        bgInputHex = "#FFF3C4",
        bgBarHex = "#FFF6D6",
        borderCardHex = "#F2D27A",
        accentHex = "#B45309",
        accentAltHex = "#D97706",
        textPrimaryHex = "#3A2A00",
        textSecondaryHex = "#7A5A12",
        isLight = true
    ),
    ROSA_SUAVE(
        id = "THEME_PINK",
        nomeExibicao = "Rosa Suave",
        bgRootHex = "#FFF1F5",
        bgCardHex = "#FFF9FB",
        bgInputHex = "#FFE4EC",
        bgBarHex = "#FFF5F8",
        borderCardHex = "#F9B8CC",
        accentHex = "#BE185D",
        accentAltHex = "#DB2777",
        textPrimaryHex = "#4A1230",
        textSecondaryHex = "#8A3A5C",
        isLight = true
    );

    fun bgRoot(): Int = Color.parseColor(bgRootHex)
    fun bgCard(): Int = Color.parseColor(bgCardHex)
    fun bgInput(): Int = Color.parseColor(bgInputHex)
    fun bgBar(): Int = Color.parseColor(bgBarHex)
    fun borderCard(): Int = Color.parseColor(borderCardHex)
    fun accent(): Int = Color.parseColor(accentHex)
    fun accentAlt(): Int = Color.parseColor(accentAltHex)
    fun textPrimary(): Int = Color.parseColor(textPrimaryHex)
    fun textSecondary(): Int = Color.parseColor(textSecondaryHex)
}

object AppGlobalThemeEngine {

    private const val PREFS = "copilot_prefs"
    private const val KEY_TEMA_GLOBAL = "app_tema_global_id"

    fun obterTemaAtual(context: Context): TemaGlobalApp {
        val id = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_TEMA_GLOBAL, TemaGlobalApp.PADRAO_CYBER.id)
        return TemaGlobalApp.entries.firstOrNull { it.id == id } ?: TemaGlobalApp.PADRAO_CYBER
    }

    fun salvarTemaAtual(context: Context, tema: TemaGlobalApp) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TEMA_GLOBAL, tema.id)
            .apply()
    }

    fun vincularAutoTemaEmContainerDinamico(context: Context, container: ViewGroup) {
        fun observarRecursivo(group: ViewGroup) {
            group.setOnHierarchyChangeListener(object : ViewGroup.OnHierarchyChangeListener {
                override fun onChildViewAdded(parent: View?, child: View?) {
                    if (child == null) return
                    aplicarTemaNaHierarquia(context, child)
                    child.post { aplicarTemaNaHierarquia(context, child) }
                    if (child is ViewGroup) observarRecursivo(child)
                }
                override fun onChildViewRemoved(parent: View?, child: View?) {}
            })
            for (i in 0 until group.childCount) {
                val c = group.getChildAt(i)
                if (c is ViewGroup) observarRecursivo(c)
            }
        }
        observarRecursivo(container)
        aplicarTemaNaHierarquia(context, container)
    }

    fun aplicarTemaNaHierarquia(context: Context, rootView: View) {
        val tema = obterTemaAtual(context)
        try { rootView.setBackgroundColor(tema.bgRoot()) } catch (_: Exception) {}
        try {
            percorrerEAplicar(rootView, tema, fundoPaiClaro = tema.isLight)
        } catch (_: Exception) {}
    }

    private fun luminancia(color: Int): Double {
        return (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)) / 255.0
    }

    private fun extrairCorFundo(view: View): Int? {
        val bg = view.background
        if (bg is ColorDrawable) return bg.color
        if (bg is GradientDrawable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try { bg.color?.defaultColor?.let { return it } } catch (_: Exception) {}
            try { bg.colors?.firstOrNull()?.let { return it } } catch (_: Exception) {}
        }
        // MaterialButton / AppCompatButton usam tint em vez de cor no drawable.
        if (view is android.widget.Button) {
            try {
                val tint = view.backgroundTintList?.defaultColor
                if (tint != null && tint != 0) return tint
            } catch (_: Exception) {}
        }
        return null
    }

    private fun percorrerEAplicar(view: View, tema: TemaGlobalApp, fundoPaiClaro: Boolean) {
        var fundoAtualEhClaro = fundoPaiClaro
        val corFundoOriginal = extrairCorFundo(view)

        if (view is ViewGroup) {
            val bg = view.background
            if (bg is GradientDrawable) {
                val lumOrig = corFundoOriginal?.let { luminancia(it) } ?: 0.0
                val satOrig = corFundoOriginal?.let {
                    maxOf(Color.red(it), Color.green(it), Color.blue(it)) -
                        minOf(Color.red(it), Color.green(it), Color.blue(it))
                } ?: 0
                val botaoDeDestaque = corFundoOriginal != null &&
                    Color.alpha(corFundoOriginal) > 200 && satOrig > 60 && lumOrig in 0.18..0.62
                val fundoClaroDemaisNoDark = !tema.isLight && corFundoOriginal != null &&
                    Color.alpha(corFundoOriginal) > 180 && lumOrig > 0.62 && satOrig < 70
                if (botaoDeDestaque) {
                    // Preserva botões de marca/CTA (verde/azul/âmbar/roxo) em ambos temas.
                    fundoAtualEhClaro = lumOrig > 0.52
                } else if (fundoClaroDemaisNoDark) {
                    // Ultra Dark: botões secundários/neutros claros viram superfície escura.
                    try {
                        bg.setColor(tema.bgInput())
                        bg.setStroke(2, tema.borderCard())
                        fundoAtualEhClaro = false
                    } catch (_: Exception) {}
                } else if (lumOrig < 0.25 || lumOrig > 0.78 || corFundoOriginal == null) {
                    try {
                        bg.setColor(tema.bgCard())
                        bg.setStroke(2, tema.borderCard())
                        fundoAtualEhClaro = tema.isLight
                    } catch (_: Exception) {}
                } else {
                    fundoAtualEhClaro = lumOrig > 0.52
                }
            } else if (bg is ColorDrawable) {
                val c = bg.color
                if (Color.alpha(c) > 180) {
                    val lum = luminancia(c)
                    if (tema.isLight && lum < 0.25) {
                        view.setBackgroundColor(tema.bgBar())
                        fundoAtualEhClaro = true
                    } else if (!tema.isLight && lum > 0.75) {
                        view.setBackgroundColor(tema.bgRoot())
                        fundoAtualEhClaro = false
                    } else {
                        fundoAtualEhClaro = lum > 0.52
                    }
                }
            }

            for (i in 0 until view.childCount) {
                percorrerEAplicar(view.getChildAt(i), tema, fundoAtualEhClaro)
            }
        } else if (view is EditText) {
            try {
                view.setTextColor(tema.textPrimary())
                view.setHintTextColor(tema.textSecondary())
                (view.background as? GradientDrawable)?.apply {
                    setColor(tema.bgInput())
                    setStroke(2, tema.borderCard())
                }
            } catch (_: Exception) {}
        } else if (view is TextView) {
            try {
                val corTexto = view.currentTextColor
                val bg = view.background

                if (bg is GradientDrawable && corFundoOriginal != null) {
                    val lumBg = luminancia(corFundoOriginal)
                    val satBg = maxOf(Color.red(corFundoOriginal), Color.green(corFundoOriginal), Color.blue(corFundoOriginal)) -
                        minOf(Color.red(corFundoOriginal), Color.green(corFundoOriginal), Color.blue(corFundoOriginal))
                    val destaque = Color.alpha(corFundoOriginal) > 200 && satBg > 60 && lumBg in 0.18..0.62
                    if (tema.isLight && lumBg < 0.24) {
                        bg.setColor(tema.bgInput())
                        bg.setStroke(2, tema.borderCard())
                        fundoAtualEhClaro = true
                    } else if (!tema.isLight && lumBg > 0.62 && satBg < 70 && !destaque) {
                        // Ultra Dark: botão/chip neutro claro -> superfície escura legível.
                        bg.setColor(tema.bgInput())
                        bg.setStroke(2, tema.borderCard())
                        fundoAtualEhClaro = false
                    } else {
                        fundoAtualEhClaro = lumBg > 0.52
                    }
                } else if (bg is ColorDrawable && Color.alpha(bg.color) > 180) {
                    val lumBg = luminancia(bg.color)
                    val satBg = maxOf(Color.red(bg.color), Color.green(bg.color), Color.blue(bg.color)) -
                        minOf(Color.red(bg.color), Color.green(bg.color), Color.blue(bg.color))
                    val destaque = satBg > 60 && lumBg in 0.18..0.62
                    if (tema.isLight && lumBg < 0.24) {
                        view.setBackgroundColor(tema.bgBar())
                        fundoAtualEhClaro = true
                    } else if (!tema.isLight && lumBg > 0.62 && satBg < 70 && !destaque) {
                        view.setBackgroundColor(tema.bgInput())
                        fundoAtualEhClaro = false
                    } else {
                        fundoAtualEhClaro = lumBg > 0.52
                    }
                }

                if (fundoAtualEhClaro) {
                    when (corTexto) {
                        Color.WHITE, Color.parseColor("#F1F5F9"), Color.parseColor("#E2E8F0"),
                        Color.parseColor("#FAFAFA"), Color.parseColor("#ECFCCB") ->
                            view.setTextColor(tema.textPrimary())

                        Color.parseColor("#CBD5E1"), Color.parseColor("#94A3B8"),
                        Color.parseColor("#787B86"), Color.parseColor("#64748B") ->
                            view.setTextColor(tema.textSecondary())

                        Color.parseColor("#00E5FF"), Color.parseColor("#38BDF8"), Color.parseColor("#22D3EE") ->
                            view.setTextColor(Color.parseColor("#0284C7"))

                        Color.parseColor("#00E676"), Color.parseColor("#10B981") ->
                            view.setTextColor(Color.parseColor("#15803D"))

                        Color.parseColor("#FACC15"), Color.parseColor("#FDE047"), Color.parseColor("#FEF08A"), Color.parseColor("#FF9100") ->
                            view.setTextColor(Color.parseColor("#B45309"))

                        else -> {
                            // Qualquer cor hardcoded restante: garante contraste no fundo claro.
                            val lumTextoGenerico = luminancia(corTexto)
                            if (lumTextoGenerico > 0.72) view.setTextColor(tema.textPrimary())
                            else if (lumTextoGenerico > 0.48) view.setTextColor(tema.textSecondary())
                        }
                    }
                } else {
                    val lumTexto = luminancia(corTexto)
                    if (lumTexto < 0.25) {
                        view.setTextColor(Color.WHITE)
                    }
                }
            } catch (_: Exception) {}
        }
    }

    enum class EstiloBotaoApp { PRIMARIO, SECUNDARIO, PERIGO, ATIVO_SELECIONADO }

    fun estilizarBotaoPadrao(
        context: Context,
        btn: TextView,
        estilo: EstiloBotaoApp = EstiloBotaoApp.SECUNDARIO
    ) {
        val tema = obterTemaAtual(context)
        val d = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        btn.minHeight = dp(34)
        btn.gravity = android.view.Gravity.CENTER
        btn.maxLines = 1
        btn.setPadding(dp(11), dp(6), dp(11), dp(6))
        btn.typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)

        val (corFundo, corTexto, corBorda) = when (estilo) {
            EstiloBotaoApp.PRIMARIO, EstiloBotaoApp.ATIVO_SELECIONADO -> Triple(
                tema.accent(),
                if (tema.isLight) Color.WHITE else Color.parseColor("#04101C"),
                tema.accentAlt()
            )
            EstiloBotaoApp.PERIGO -> Triple(
                Color.parseColor("#DC2626"),
                Color.WHITE,
                Color.parseColor("#991B1B")
            )
            EstiloBotaoApp.SECUNDARIO -> Triple(
                tema.bgInput(),
                tema.textPrimary(),
                tema.borderCard()
            )
        }

        btn.setTextColor(corTexto)
        btn.background = GradientDrawable().apply {
            cornerRadius = dp(8).toFloat()
            setColor(corFundo)
            setStroke(dp(1), corBorda)
        }
    }
}

