package com.seuprojeto.copilot.ui.design

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.seuprojeto.copilot.automation.engine.GoogleUniversalAssistantTools

/** Dock inferior compacto: entrada unificada (barras fixas de comando removidas). */
object TerminalFullSpaceDockBuilder {

    private fun dp(context: Context, v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    fun criarDockCompletoTerminal(
        context: Context,
        campoInput: EditText,
        onAnexarArquivo: () -> Unit,
        onExecutarComando: (String) -> Unit,
        onObterUltimoOutput: () -> String,
        onLimparVisorAba: () -> Unit,
        onNotificarStatus: (String) -> Unit
    ): LinearLayout {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val corDockFundo = if (tema.isLight) tema.bgInput() else Color.parseColor("#0A101D")
        val corDockBorda = if (tema.isLight) tema.borderCard() else Color.parseColor("#1E3254")
        val corTextoInput = if (tema.isLight) tema.textPrimary() else Color.WHITE
        val corHint = if (tema.isLight) Color.parseColor("#64748B") else Color.parseColor("#7A8BA3")
        val corBtnFundo = if (tema.isLight) tema.bgCard() else Color.parseColor("#111C30")
        val corBtnBorda = if (tema.isLight) tema.borderCard() else Color.parseColor("#1E3A5F")
        val corAcento = tema.accent()

        val dock = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 6), dp(context, 4), dp(context, 6), dp(context, 4))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 10).toFloat()
                setColor(corDockFundo)
                setStroke(dp(context, 1), corDockBorda)
            }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, dp(context, 4), 0, 0) }
        }

        val rowInput = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val btnAnexo = TextView(context).apply {
            text = "Anexo"; textSize = 11f; gravity = Gravity.CENTER; setTextColor(corAcento); setPadding(dp(context, 8), dp(context, 7), dp(context, 8), dp(context, 7))
            background = GradientDrawable().apply { cornerRadius = dp(context, 8).toFloat(); setColor(corBtnFundo); setStroke(1, corBtnBorda) }
            setOnClickListener { onAnexarArquivo() }
        }
        val btnHist = TextView(context).apply {
            text = "↑"; textSize = 13f; gravity = Gravity.CENTER; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setTextColor(if (tema.isLight) tema.textSecondary() else Color.parseColor("#94A3B8")); setPadding(dp(context, 7), dp(context, 7), dp(context, 7), dp(context, 7))
            background = GradientDrawable().apply { cornerRadius = dp(context, 7).toFloat(); setColor(corBtnFundo) }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(dp(context, 4), 0, 0, 0) }
            setOnClickListener { TerminalSuperPowerAddon.obterComandoAnterior()?.let { anterior -> campoInput.setText(anterior); campoInput.setSelection(anterior.length) } }
        }
        campoInput.apply {
            hint = "Comando, pedido ou /ajuda..."; textSize = 12.5f; setTextColor(corTextoInput); setHintTextColor(corHint); background = null
            setPadding(dp(context, 8), dp(context, 6), dp(context, 6), dp(context, 6)); imeOptions = EditorInfo.IME_ACTION_SEND
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            maxLines = 1; isSingleLine = true
            setOnEditorActionListener { _, actionId, _ -> if (actionId == EditorInfo.IME_ACTION_SEND || actionId == EditorInfo.IME_ACTION_DONE) { val cmd = text.toString().trim(); if (cmd.isNotEmpty()) { setText(""); onExecutarComando(cmd) }; true } else false }
            setOnKeyListener { _, keyCode, event -> if (keyCode == android.view.KeyEvent.KEYCODE_ENTER && event.action == android.view.KeyEvent.ACTION_DOWN) { val cmd = text.toString().trim(); if (cmd.isNotEmpty()) { setText(""); onExecutarComando(cmd) }; true } else false }
        }
        val btnEnviar = TextView(context).apply {
            text = "Enviar"; textSize = 11.5f; gravity = Gravity.CENTER; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setTextColor(if (tema.isLight) Color.WHITE else Color.parseColor("#04101C")); setPadding(dp(context, 13), dp(context, 7), dp(context, 13), dp(context, 7))
            background = GradientDrawable().apply { cornerRadius = dp(context, 8).toFloat(); setColor(corAcento) }
            setOnClickListener { val cmd = campoInput.text.toString().trim(); if (cmd.isNotEmpty()) { campoInput.setText(""); onExecutarComando(cmd) } }
        }
        val btnLimparInput = TextView(context).apply {
            text = "✕"; textSize = 12f; gravity = Gravity.CENTER; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setTextColor(if (tema.isLight) tema.textSecondary() else Color.parseColor("#94A3B8")); setPadding(dp(context, 7), dp(context, 7), dp(context, 7), dp(context, 7))
            background = GradientDrawable().apply { cornerRadius = dp(context, 7).toFloat(); setColor(corBtnFundo) }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(dp(context, 4), 0, 0, 0) }
            visibility = View.GONE
            setOnClickListener { campoInput.setText(""); visibility = View.GONE }
        }
        campoInput.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                btnLimparInput.visibility = if (s.isNullOrEmpty()) View.GONE else View.VISIBLE
            }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })
        rowInput.addView(btnAnexo); rowInput.addView(btnHist); rowInput.addView(campoInput); rowInput.addView(btnLimparInput); rowInput.addView(btnEnviar); dock.addView(rowInput)
        return dock
    }
}
