package com.seuprojeto.copilot.ui.design

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.seuprojeto.copilot.automation.engine.GoogleUniversalAssistantTools

object TerminalBottomDockBuilder {

    private fun dp(context: Context, v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    fun criarRodapeProfissionalTerminal(
        context: Context,
        campoInput: EditText,
        onAnexarArquivo: () -> Unit,
        onExecutarComando: (String) -> Unit,
        onObterUltimoOutput: () -> String,
        onLimparVisorAba: () -> Unit,
        onNotificarStatus: (String) -> Unit
    ): LinearLayout {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val dockRoot = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(context, 8), dp(context, 6), dp(context, 8), dp(context, 6))
            background = GradientDrawable().apply { cornerRadius = dp(context, 12).toFloat(); setColor(tema.bgCard()); setStroke(dp(context, 2), tema.borderCard()) }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, dp(context, 6), 0, 0) }
        }

        val rowInput = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, dp(context, 6)) }
        val btnAnexo = TextView(context).apply {
            text = "Anexo"; textSize = 11f; gravity = Gravity.CENTER; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setTextColor(Color.parseColor("#00E5FF"))
            setPadding(dp(context, 9), dp(context, 7), dp(context, 9), dp(context, 7)); background = GradientDrawable().apply { cornerRadius = dp(context, 8).toFloat(); setColor(AppGlobalThemeEngine.obterTemaAtual(context).bgInput()); setStroke(1, Color.parseColor("#1E3A5F")) }; setOnClickListener { onAnexarArquivo() }
        }
        campoInput.apply {
            hint = "Comando, /ajuda ou pergunte algo..."; textSize = 12.5f; setTextColor(AppGlobalThemeEngine.obterTemaAtual(context).textPrimary()); setHintTextColor(Color.parseColor("#64748B")); background = null; setPadding(dp(context, 10), dp(context, 6), dp(context, 8), dp(context, 6)); imeOptions = EditorInfo.IME_ACTION_SEND; layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            maxLines = 1; isSingleLine = true
            setOnEditorActionListener { _, actionId, _ -> if (actionId == EditorInfo.IME_ACTION_SEND || actionId == EditorInfo.IME_ACTION_DONE) { val cmd = text.toString().trim(); if (cmd.isNotEmpty()) { setText(""); onExecutarComando(cmd) }; true } else false }
            setOnKeyListener { _, keyCode, event -> if (keyCode == android.view.KeyEvent.KEYCODE_ENTER && event.action == android.view.KeyEvent.ACTION_DOWN) { val cmd = text.toString().trim(); if (cmd.isNotEmpty()) { setText(""); onExecutarComando(cmd) }; true } else false }
        }
        val btnEnviar = TextView(context).apply {
            text = "Executar"; textSize = 11.5f; gravity = Gravity.CENTER; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setTextColor(Color.parseColor("#04101C")); setPadding(dp(context, 13), dp(context, 7), dp(context, 13), dp(context, 7)); background = GradientDrawable().apply { cornerRadius = dp(context, 8).toFloat(); setColor(Color.parseColor("#00E5FF")) }
            setOnClickListener { val cmd = campoInput.text.toString().trim(); if (cmd.isNotEmpty()) { campoInput.setText(""); onExecutarComando(cmd) } }
        }
        rowInput.addView(btnAnexo); rowInput.addView(campoInput); rowInput.addView(btnEnviar); dockRoot.addView(rowInput)

        val rowTools = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        fun micro(rotulo: String, cor: Int, onClick: () -> Unit): TextView = TextView(context).apply {
            text = rotulo; textSize = 10f; gravity = Gravity.CENTER; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setTextColor(cor); setPadding(dp(context, 4), dp(context, 5), dp(context, 4), dp(context, 5)); background = GradientDrawable().apply { cornerRadius = dp(context, 6).toFloat(); setColor(AppGlobalThemeEngine.obterTemaAtual(context).bgInput()); setStroke(1, Color.parseColor("#1E3254")) }; layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(2, 0, 2, 0) }; setOnClickListener { onClick() }
        }

        rowTools.addView(micro("↑", Color.parseColor("#FACC15")) { val h = TerminalSuperPowerAddon.obterComandoAnterior(); if (h != null) { campoInput.setText(h); campoInput.setSelection(campoInput.text.length) } })
        rowTools.addView(micro("↓", Color.parseColor("#FACC15")) { val h = TerminalSuperPowerAddon.obterComandoProximo(); campoInput.setText(h); campoInput.setSelection(campoInput.text.length) })
        rowTools.addView(micro("Canvas", Color.parseColor("#38BDF8")) { abrirPrompt(context, "Criar Canvas Real", "Ex: painel_vendas") { onExecutarComando("/canvas $it") } })
        rowTools.addView(micro("Imagem", Color.parseColor("#00E5FF")) { abrirPrompt(context, "Gerar Imagem HD Real", "Descreva...") { onExecutarComando("/img $it") } })
        rowTools.addView(micro("Colar", Color.parseColor("#CBD5E1")) { val c = GoogleUniversalAssistantTools.lerTextoColar(context); if (c.isNotBlank()) campoInput.append(c) else onNotificarStatus("Area de transferencia vazia.") })
        rowTools.addView(micro("Copiar", Color.parseColor("#00E676")) { onNotificarStatus(GoogleUniversalAssistantTools.copiarTexto(context, "Copilot Output", onObterUltimoOutput())) })
        rowTools.addView(micro("Limpar", Color.parseColor("#94A3B8")) { onLimparVisorAba() })
        dockRoot.addView(rowTools); return dockRoot
    }

    private fun abrirPrompt(context: Context, titulo: String, hintTexto: String, onConfirmar: (String) -> Unit) {
        val input = EditText(context).apply { hint = hintTexto; setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10)) }
        AlertDialog.Builder(context).setTitle(titulo).setView(input).setPositiveButton("Gerar") { _, _ -> val v = input.text.toString().trim(); if (v.isNotEmpty()) onConfirmar(v) }.setNegativeButton("Cancelar", null).show()
    }
}
