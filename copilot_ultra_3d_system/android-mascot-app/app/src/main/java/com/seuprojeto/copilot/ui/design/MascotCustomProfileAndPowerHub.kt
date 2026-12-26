package com.seuprojeto.copilot.ui.design

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import com.seuprojeto.copilot.domain.rpg.RollerCoinStyleRackAndXpEngine

data class PerfilMascoteUsuario(
    val nome: String,
    val titulo: String,
    val especialidade: String,
    val lema: String
)

object MascotCustomProfileAndPowerHub {

    private const val PREFS_PERFIL = "copilot_mascot_custom_profile_v1"

    private val ESPECIALIDADES = listOf(
        "Tático & Alta Performance",
        "Analítico & Direto",
        "Criativo & Visionário",
        "Mentor Didático"
    )

    private fun dp(context: Context, v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    fun obterPerfilAtual(context: Context): PerfilMascoteUsuario {
        val sp = context.getSharedPreferences(PREFS_PERFIL, Context.MODE_PRIVATE)
        return PerfilMascoteUsuario(
            nome = sp.getString("mascote_nome", "Copilot Ultra")?.trim().takeIf { !it.isNullOrEmpty() } ?: "Copilot Ultra",
            titulo = sp.getString("mascote_titulo", "Guardião Neural 3D")?.trim().takeIf { !it.isNullOrEmpty() } ?: "Guardião Neural 3D",
            especialidade = sp.getString("mascote_especialidade", ESPECIALIDADES.first()) ?: ESPECIALIDADES.first(),
            lema = sp.getString("mascote_lema", "Pronto para operar 24/7")?.trim().takeIf { !it.isNullOrEmpty() } ?: "Pronto para operar 24/7"
        )
    }

    fun salvarPerfil(context: Context, nome: String, titulo: String, especialidade: String, lema: String) {
        val sp = context.getSharedPreferences(PREFS_PERFIL, Context.MODE_PRIVATE)
        sp.edit()
            .putString("mascote_nome", nome.trim().ifEmpty { "Copilot Ultra" })
            .putString("mascote_titulo", titulo.trim().ifEmpty { "Guardião Neural 3D" })
            .putString("mascote_especialidade", especialidade.trim().ifEmpty { ESPECIALIDADES.first() })
            .putString("mascote_lema", lema.trim().ifEmpty { "Pronto para operar 24/7" })
            .apply()
        CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Perfil do Mascote Atualizado", "${nome.trim()} · ${titulo.trim()}")
    }

    fun obterDiretrizDePersonalidadeIa(context: Context): String {
        val p = obterPerfilAtual(context)
        return "Seu nome personalizado pelo usuário é '${p.nome}' (Título: ${p.titulo}). Atue com foco em '${p.especialidade}' de forma clara, objetiva e prestativa. Lema: '${p.lema}'."
    }

    fun criarCardPerfilEPoderMascote(context: Context, onPerfilAtualizado: () -> Unit): LinearLayout {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 12).toFloat()
                setColor(tema.bgCard())
                setStroke(dp(context, 2), tema.accent())
            }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, 0, dp(context, 8)) }
        }

        val rowTop = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val colInfo = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
        val txtNome = TextView(context).apply { textSize = 15f; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setTextColor(tema.textPrimary()) }
        val txtTitulo = TextView(context).apply { textSize = 11f; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setTextColor(tema.accent()); setPadding(0, dp(context, 2), 0, dp(context, 2)) }
        val txtEspecialidade = TextView(context).apply { textSize = 10f; setTextColor(tema.textSecondary()) }
        colInfo.addView(txtNome); colInfo.addView(txtTitulo); colInfo.addView(txtEspecialidade)

        val btnEditar = TextView(context).apply {
            text = "Editar Perfil"; textSize = 10.5f; gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        }
        AppGlobalThemeEngine.estilizarBotaoPadrao(context, btnEditar, AppGlobalThemeEngine.EstiloBotaoApp.PRIMARIO)
        rowTop.addView(colInfo); rowTop.addView(btnEditar); card.addView(rowTop)

        val txtPoderBoost = TextView(context).apply {
            textSize = 10.5f; typeface = Typeface.MONOSPACE; setTextColor(if (tema.isLight) Color.parseColor("#15803D") else Color.parseColor("#00E676"))
            setPadding(dp(context, 8), dp(context, 6), dp(context, 8), dp(context, 6))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 7).toFloat()
                setColor(tema.bgInput())
                setStroke(1, tema.borderCard())
            }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, dp(context, 8), 0, 0) }
        }
        card.addView(txtPoderBoost)

        var ultimaAssinaturaCard = ""
        fun sincronizarCard(): Boolean {
            val perfil = obterPerfilAtual(context)
            val hud = runCatching { RollerCoinStyleRackAndXpEngine.obterEstadoHud(context) }.getOrNull()
            val nivel = hud?.nivel ?: 1
            val streak = hud?.streakDias ?: 1
            val poder = hud?.poderTotalFormatado ?: "0 GH/s"
            // Fórmula CANÔNICA, idêntica ao RollerCoinStyleRackAndXpEngine.
            val multPoder = 1.0 + (nivel * 0.25) + (streak * 0.10)
            val assinatura = "${perfil.nome}#${perfil.titulo}#${perfil.especialidade}#${perfil.lema}#" +
                "$nivel#$streak#$poder"
            if (assinatura == ultimaAssinaturaCard) return false
            ultimaAssinaturaCard = assinatura
            txtNome.text = perfil.nome
            txtTitulo.text = "${perfil.titulo} · Nível $nivel"
            txtEspecialidade.text = "${perfil.especialidade} · \"${perfil.lema}\""
            txtPoderBoost.text = "Poder Total: $poder  |  Multiplicador Quântico: ${"%.2f".format(multPoder)}x"
            return true
        }

        btnEditar.setOnClickListener { abrirDialogEditarPerfil(context) { sincronizarCard(); onPerfilAtualizado() } }
        sincronizarCard()

        // Atualização ao vivo somente quando anexado e com mudança real de estado.
        val handlerCard = android.os.Handler(android.os.Looper.getMainLooper())
        val tickCard = object : Runnable {
            override fun run() {
                if (!card.isAttachedToWindow) return
                sincronizarCard()
                handlerCard.postDelayed(this, 2500L)
            }
        }
        card.addOnAttachStateChangeListener(object : android.view.View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: android.view.View) {
                handlerCard.postDelayed(tickCard, 1500L)
            }

            override fun onViewDetachedFromWindow(v: android.view.View) {
                handlerCard.removeCallbacks(tickCard)
            }
        })
        return card
    }

    private fun abrirDialogEditarPerfil(context: Context, onSalvo: () -> Unit) {
        val atual = obterPerfilAtual(context)
        val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(context, 16), dp(context, 10), dp(context, 16), dp(context, 6)) }
        val edtNome = EditText(context).apply { hint = "Nome do Mascote (ex: Atlas, Orion, Valkyria)"; setText(atual.nome) }
        val edtTitulo = EditText(context).apply { hint = "Título / Patente (ex: Guardião Neural 3D)"; setText(atual.titulo) }
        val spinnerEsp = Spinner(context).apply { adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, ESPECIALIDADES); setSelection(ESPECIALIDADES.indexOf(atual.especialidade).coerceAtLeast(0)) }
        val edtLema = EditText(context).apply { hint = "Frase / Lema do Mascote"; setText(atual.lema) }
        box.addView(TextView(context).apply { text = "Nome do Mascote:"; textSize = 11f }); box.addView(edtNome)
        box.addView(TextView(context).apply { text = "Título / Patente:"; textSize = 11f; setPadding(0, dp(context, 6), 0, 0) }); box.addView(edtTitulo)
        box.addView(TextView(context).apply { text = "Especialidade Operacional:"; textSize = 11f; setPadding(0, dp(context, 6), 0, 0) }); box.addView(spinnerEsp)
        box.addView(TextView(context).apply { text = "Lema:"; textSize = 11f; setPadding(0, dp(context, 6), 0, 0) }); box.addView(edtLema)

        AlertDialog.Builder(context).setTitle("Editar Perfil do Mascote").setView(box)
            .setPositiveButton("Salvar Perfil") { _, _ ->
                salvarPerfil(context, edtNome.text.toString(), edtTitulo.text.toString(), spinnerEsp.selectedItem?.toString() ?: ESPECIALIDADES.first(), edtLema.text.toString())
                onSalvo()
            }.setNegativeButton("Cancelar", null).show()
    }
}
