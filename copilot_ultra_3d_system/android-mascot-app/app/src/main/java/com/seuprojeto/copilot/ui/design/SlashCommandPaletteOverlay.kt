package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import com.seuprojeto.copilot.automation.engine.DefinicaoComandoSlash
import com.seuprojeto.copilot.automation.engine.SlashCommandMasterRegistry

/**
 * Palette de comandos '/' estilo OpenCode, exibida como PopupWindow acima do input
 * para evitar conflito com o ScrollView da aba.
 */
object SlashCommandPaletteOverlay {

    private fun dp(context: Context, v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    fun criarEVincularPalette(
        context: Context,
        edtInput: EditText,
        onExecutarImediato: (String) -> Unit
    ): View {
        val anchor = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, 0)
            visibility = View.GONE
        }

        val listaRows = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(context, 4), 0, dp(context, 4))
        }

        val scrollLista = object : ScrollView(context) {
            override fun onInterceptTouchEvent(ev: android.view.MotionEvent): Boolean {
                parent?.requestDisallowInterceptTouchEvent(true)
                return super.onInterceptTouchEvent(ev)
            }
            override fun onTouchEvent(ev: android.view.MotionEvent): Boolean {
                parent?.requestDisallowInterceptTouchEvent(true)
                return super.onTouchEvent(ev)
            }
        }.apply {
            isVerticalScrollBarEnabled = true
            isScrollbarFadingEnabled = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            addView(listaRows)
        }

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 8).toFloat()
                setColor(AppGlobalThemeEngine.obterTemaAtual(context).bgCard())
                setStroke(dp(context, 1), AppGlobalThemeEngine.obterTemaAtual(context).borderCard())
            }
            addView(scrollLista, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(context, 240)
            ))
        }

        val popup = PopupWindow(
            container,
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            false
        ).apply {
            isOutsideTouchable = true
            isTouchable = true
            elevation = dp(context, 8).toFloat()
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
            inputMethodMode = PopupWindow.INPUT_METHOD_NEEDED
        }

        fun dismiss() { if (popup.isShowing) popup.dismiss() }

        fun mostrarOuAtualizar() {
            if (!popup.isShowing) {
                // mostra acima do input
                val loc = IntArray(2)
                edtInput.getLocationOnScreen(loc)
                val yOffset = -(dp(context, 240) + edtInput.height + dp(context, 8))
                popup.width = edtInput.width.coerceAtLeast(dp(context, 280))
                popup.showAsDropDown(edtInput, 0, yOffset)
            }
        }

        fun renderizar(queryRaw: String) {
            listaRows.removeAllViews()
            val tema = AppGlobalThemeEngine.obterTemaAtual(context)
            (container.background as? GradientDrawable)?.apply {
                setColor(tema.bgCard())
                setStroke(dp(context, 1), tema.borderCard())
            }
            val filtro = queryRaw.trim().lowercase()
            if (!filtro.startsWith("/") || filtro.contains(" ")) { dismiss(); return }

            val termo = filtro.removePrefix("/")
            val matches: List<DefinicaoComandoSlash> = if (termo.isEmpty()) {
                SlashCommandMasterRegistry.CATALOGO_COMPLETO
            } else {
                SlashCommandMasterRegistry.CATALOGO_COMPLETO.filter { item ->
                    item.comando.removePrefix("/").startsWith(termo) ||
                        item.comando.contains(termo) ||
                        item.descricaoReal.lowercase().contains(termo)
                }
            }
            if (matches.isEmpty()) { dismiss(); return }

            matches.forEachIndexed { idx, def ->
                val focado = idx == 0
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    isClickable = true
                    isFocusable = true
                    setPadding(dp(context, 14), dp(context, 12), dp(context, 14), dp(context, 12))
                    setBackgroundColor(if (focado) tema.accent() else Color.TRANSPARENT)
                }
                row.addView(TextView(context).apply {
                    text = def.comando
                    textSize = 13f
                    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                    setTextColor(
                        if (focado) (if (tema.isLight) Color.WHITE else Color.parseColor("#04101C"))
                        else tema.textPrimary()
                    )
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.38f)
                })
                row.addView(TextView(context).apply {
                    text = def.descricaoReal
                    textSize = 11.5f
                    maxLines = 1
                    typeface = Typeface.MONOSPACE
                    setTextColor(
                        if (focado) (if (tema.isLight) Color.WHITE else Color.parseColor("#04101C"))
                        else tema.textSecondary()
                    )
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.62f)
                })
                row.setOnClickListener {
                    dismiss()
                    val precisaArgumento = def.sintaxe.contains("<")
                    if (precisaArgumento) {
                        val preenchido = "${def.comando} "
                        edtInput.setText(preenchido)
                        edtInput.setSelection(preenchido.length)
                        edtInput.requestFocus()
                    } else {
                        edtInput.setText("")
                        onExecutarImediato(def.comando)
                    }
                }
                listaRows.addView(row)
            }

            mostrarOuAtualizar()
        }

        edtInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                renderizar(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        edtInput.setOnFocusChangeListener { _, hasFocus -> if (!hasFocus) dismiss() }
        edtInput.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) { dismiss() }
        })

        return anchor
    }
}
