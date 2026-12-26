package com.seuprojeto.copilot.ui.design

import android.app.AlertDialog
import android.content.Context
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.seuprojeto.copilot.automation.engine.GoogleUniversalAssistantTools
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object GoogleGlobalUtilityInjector {

    private fun dp(context: Context, v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    fun criarBarraUtilidadesGlobais(
        context: Context,
        scope: CoroutineScope,
        obterTextoContextoAtual: () -> String,
        onColarNoCampo: ((String) -> Unit)? = null,
        onResultadoPesquisa: (String) -> Unit
    ): LinearLayout {
        val bar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(context, 4), 0, dp(context, 4))
        }

        fun criarPill(rotulo: String, primario: Boolean, onClick: () -> Unit): TextView = TextView(context).apply {
            text = rotulo
            textSize = 10.5f
            AppGlobalThemeEngine.estilizarBotaoPadrao(
                context,
                this,
                if (primario) AppGlobalThemeEngine.EstiloBotaoApp.PRIMARIO else AppGlobalThemeEngine.EstiloBotaoApp.SECUNDARIO
            )
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(2, 0, 2, 0)
            }
            setOnClickListener { onClick() }
        }

        bar.addView(criarPill("Colar", false) {
            val t = GoogleUniversalAssistantTools.lerTextoColar(context)
            if (t.isNotBlank()) {
                onColarNoCampo?.invoke(t)
                onResultadoPesquisa("Texto colado (${t.length} caracteres).")
            } else {
                onResultadoPesquisa("Área de transferência vazia.")
            }
        })
        bar.addView(criarPill("Copiar", false) {
            onResultadoPesquisa(GoogleUniversalAssistantTools.copiarTexto(context, "Copilot Ultra 3D", obterTextoContextoAtual()))
        })
        bar.addView(criarPill("Enviar", false) {
            onResultadoPesquisa(GoogleUniversalAssistantTools.compartilharTexto(context, "Copilot Ultra 3D", obterTextoContextoAtual()))
        })
        bar.addView(criarPill("Pesquisar", true) {
            abrirDialogoPesquisa(context, scope, onResultadoPesquisa)
        })
        return bar
    }

    private fun abrirDialogoPesquisa(context: Context, scope: CoroutineScope, onResultado: (String) -> Unit) {
        val input = EditText(context).apply {
            hint = "Pesquisar assunto, definição ou cálculo..."
            setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10))
        }
        AlertDialog.Builder(context)
            .setTitle("Pesquisa Rápida")
            .setView(input)
            .setPositiveButton("Pesquisar") { _, _ ->
                val q = input.text.toString().trim()
                if (q.isNotEmpty()) {
                    onResultado("Pesquisando '$q'...")
                    scope.launch(Dispatchers.IO) {
                        val resp = GoogleUniversalAssistantTools.pesquisarNaWebAoVivo(context, q)
                        withContext(Dispatchers.Main) { onResultado(resp) }
                    }
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }
}
