package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.seuprojeto.copilot.CopilotDesignSystem

object AppThemeAndBadgesRenderer {

    private class GradeSutilDrawable(
        private val corLinha: Int,
        private val espacoPx: Int
    ) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = corLinha
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }

        override fun draw(canvas: Canvas) {
            val b = bounds
            if (b.width() <= 0 || b.height() <= 0) return
            var x = b.left + espacoPx
            while (x < b.right) {
                canvas.drawLine(x.toFloat(), b.top.toFloat(), x.toFloat(), b.bottom.toFloat(), paint)
                x += espacoPx
            }
            var y = b.top + espacoPx
            while (y < b.bottom) {
                canvas.drawLine(b.left.toFloat(), y.toFloat(), b.right.toFloat(), y.toFloat(), paint)
                y += espacoPx
            }
        }

        override fun setAlpha(alpha: Int) { paint.alpha = alpha }
        override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter }
        @Deprecated("sem opacity util", ReplaceWith("PixelFormat.TRANSLUCENT"))
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private fun comAlfa(cor: Int, alfa: Int): Int =
        Color.argb(alfa, Color.red(cor), Color.green(cor), Color.blue(cor))

    private fun clarear(cor: Int, fator: Float): Int {
        val r = (Color.red(cor) + (255 - Color.red(cor)) * fator).toInt().coerceIn(0, 255)
        val g = (Color.green(cor) + (255 - Color.green(cor)) * fator).toInt().coerceIn(0, 255)
        val b = (Color.blue(cor) + (255 - Color.blue(cor)) * fator).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    fun criarPlanoDeFundo(context: Context, destaque: Boolean = false): Drawable {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val rad = CopilotDesignSystem.dp(context, if (destaque) 14 else 12).toFloat()

        val cores = if (tema.isLight) {
            intArrayOf(tema.bgCard(), tema.bgInput(), tema.bgCard())
        } else if (destaque) {
            intArrayOf(Color.parseColor("#12233B"), Color.parseColor("#0B1526"), Color.parseColor("#070D18"))
        } else {
            intArrayOf(Color.parseColor("#111C2E"), Color.parseColor("#0B1220"), Color.parseColor("#090F1B"))
        }

        val fundo = GradientDrawable(GradientDrawable.Orientation.TL_BR, cores).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = rad
            setStroke(
                CopilotDesignSystem.dp(context, 1),
                if (destaque) tema.accent() else tema.borderCard()
            )
        }
        val grade = GradeSutilDrawable(
            comAlfa(tema.accent(), if (tema.isLight) 22 else if (destaque) 18 else 12),
            CopilotDesignSystem.dp(context, 18)
        )
        return LayerDrawable(arrayOf(fundo, grade))
    }

    fun criarSeloMedalhao(
        context: Context,
        rotulo: String,
        simbolo: String,
        cor: Int,
        desbloqueado: Boolean
    ): LinearLayout {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val dp = { v: Int -> CopilotDesignSystem.dp(context, v) }
        val tamanho = dp(38)
        val halo = dp(6)

        val celula = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            contentDescription = "selo_${rotulo}_${if (desbloqueado) "desbloqueado" else "bloqueado"}"
        }

        val moldura = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(tamanho + halo * 2, tamanho + halo * 2)
        }

        moldura.addView(View(context).apply {
            background = if (desbloqueado) {
                GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(comAlfa(cor, 110), comAlfa(cor, 0))).apply {
                    shape = GradientDrawable.OVAL
                }
            } else {
                GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(comAlfa(tema.borderCard(), 45))
                }
            }
            layoutParams = FrameLayout.LayoutParams(tamanho + halo * 2, tamanho + halo * 2, Gravity.CENTER)
        })

        moldura.addView(TextView(context).apply {
            text = simbolo
            textSize = 15f
            gravity = Gravity.CENTER
            includeFontPadding = false
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(if (desbloqueado) Color.WHITE else tema.textSecondary())
            background = if (desbloqueado) {
                GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(clarear(cor, 0.45f), cor)).apply {
                    shape = GradientDrawable.OVAL
                    setStroke(dp(2), comAlfa(Color.WHITE, 210))
                }
            } else {
                GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(tema.bgInput())
                    setStroke(dp(1), tema.borderCard())
                }
            }
            layoutParams = FrameLayout.LayoutParams(tamanho, tamanho, Gravity.CENTER)
        })
        celula.addView(moldura)

        celula.addView(TextView(context).apply {
            text = rotulo
            textSize = 9f
            gravity = Gravity.CENTER
            includeFontPadding = false
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(if (desbloqueado) tema.textPrimary() else tema.textSecondary())
            setPadding(0, dp(2), 0, 0)
        })
        return celula
    }

    fun criarFileiraSelos(
        context: Context,
        selos: List<Triple<String, String, Int>>,
        nivel: Int,
        desbloqueadosPorNivel: List<Int>
    ): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        contentDescription = "vitrine_selos_medalhao"
        setPadding(0, CopilotDesignSystem.dp(context, 6), 0, CopilotDesignSystem.dp(context, 2))
        selos.forEachIndexed { i, (rotulo, simbolo, cor) ->
            val nv = desbloqueadosPorNivel.getOrElse(i) { i + 1 }
            addView(
                criarSeloMedalhao(context, rotulo, simbolo, cor, nivel >= nv),
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            )
        }
    }
}
