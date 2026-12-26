package com.seuprojeto.copilot.ui.design

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.seuprojeto.copilot.LivingMemory
import com.seuprojeto.copilot.MissionEngine
import com.seuprojeto.copilot.NeuralMemoryDatabase
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * Calendário diário ultra-compacto: mostra apenas 1 dia por vez, sempre iniciando
 * na data real de hoje (America/Sao_Paulo), com navegação ◀ Anterior | Próximo ▶
 * e subpágina do dia (missões, resumo, notas) logo abaixo.
 */
object CompactDailyCalendarBuilder {

    private const val PREFS = "copilot_calendar_notes_v1"
    private val TZ_SP = TimeZone.getTimeZone("America/Sao_Paulo")
    private val LOCALE_BR = Locale("pt", "BR")

    private fun dp(context: Context, v: Int): Int =
        (v * context.resources.displayMetrics.density).toInt()

    private fun box(context: Context, fundo: Int, borda: Int, raioDp: Int = 8, strokePx: Int = 1): GradientDrawable =
        GradientDrawable().apply {
            cornerRadius = dp(context, raioDp).toFloat()
            setColor(fundo)
            setStroke(strokePx, borda)
        }

    private fun hojeSp(): Calendar = Calendar.getInstance(TZ_SP).apply {
        set(Calendar.HOUR_OF_DAY, 12)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }

    private fun chaveDia(cal: Calendar): String = String.format(
        Locale.US,
        "%04d-%02d-%02d",
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH) + 1,
        cal.get(Calendar.DAY_OF_MONTH)
    )

    private fun mesmoDia(a: Calendar, b: Calendar): Boolean =
        a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)

    fun criarCalendarioDiarioCompacto(context: Context): LinearLayout {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val diaFoco = hojeSp()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = box(context, tema.bgCard(), tema.borderCard(), 10, dp(context, 1))
            setPadding(dp(context, 10), dp(context, 8), dp(context, 10), dp(context, 8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, dp(context, 4), 0, dp(context, 4)) }
        }

        val navBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val btnAnterior = TextView(context).apply {
            text = "◀ Anterior"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(tema.textPrimary())
            background = box(context, tema.bgInput(), tema.borderCard(), 7)
            setPadding(dp(context, 8), dp(context, 5), dp(context, 8), dp(context, 5))
        }

        val txtDataCentral = TextView(context).apply {
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(tema.accent())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(dp(context, 4), 0, dp(context, 4), 0)
            }
        }

        val btnProximo = TextView(context).apply {
            text = "Próximo ▶"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(tema.textPrimary())
            background = box(context, tema.bgInput(), tema.borderCard(), 7)
            setPadding(dp(context, 8), dp(context, 5), dp(context, 8), dp(context, 5))
        }

        navBar.addView(btnAnterior)
        navBar.addView(txtDataCentral)
        navBar.addView(btnProximo)
        root.addView(navBar)

        val listaDiaContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(context, 6), 0, dp(context, 4))
        }
        root.addView(listaDiaContainer)

        val footerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val btnVoltarHoje = TextView(context).apply {
            text = "📍 Voltar para Hoje"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            background = box(context, Color.parseColor("#0284C7"), Color.parseColor("#38BDF8"), 7)
            setPadding(dp(context, 9), dp(context, 4), dp(context, 9), dp(context, 4))
            visibility = View.GONE
        }

        val espaco = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        }

        val btnAddNota = TextView(context).apply {
            text = "+ Nota neste dia"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            background = box(context, Color.parseColor("#059669"), Color.parseColor("#10B981"), 7)
            setPadding(dp(context, 9), dp(context, 4), dp(context, 9), dp(context, 4))
        }

        footerRow.addView(btnVoltarHoje)
        footerRow.addView(espaco)
        footerRow.addView(btnAddNota)
        root.addView(footerRow)

        val fmtData = SimpleDateFormat("dd/MM/yyyy · EEE", LOCALE_BR).apply { timeZone = TZ_SP }

        lateinit var renderizarDia: () -> Unit
        renderizarDia = {
            val hojeAgora = hojeSp()
            val ehHoje = mesmoDia(diaFoco, hojeAgora)

            val ontem = (hojeAgora.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, -1) }
            val amanha = (hojeAgora.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }

            val prefixo = when {
                ehHoje -> "HOJE"
                mesmoDia(diaFoco, ontem) -> "ONTEM"
                mesmoDia(diaFoco, amanha) -> "AMANHÃ"
                else -> if (diaFoco.before(hojeAgora)) "PASSADO" else "FUTURO"
            }

            txtDataCentral.text = "$prefixo · ${fmtData.format(diaFoco.time).replaceFirstChar { it.uppercase() }}"
            txtDataCentral.setTextColor(if (ehHoje) Color.parseColor("#00E5FF") else tema.textPrimary())
            btnVoltarHoje.visibility = if (ehHoje) View.GONE else View.VISIBLE

            listaDiaContainer.removeAllViews()
            val registros = obterRegistrosDoDia(context, diaFoco)
            if (registros.isEmpty()) {
                listaDiaContainer.addView(TextView(context).apply {
                    text = "Nenhum evento ou nota registrada para este dia."
                    textSize = 11.5f
                    setTextColor(tema.textSecondary())
                    setPadding(dp(context, 2), dp(context, 4), dp(context, 2), dp(context, 4))
                })
            } else {
                for (item in registros) {
                    listaDiaContainer.addView(TextView(context).apply {
                        text = "• $item"
                        textSize = 11.5f
                        setTextColor(tema.textPrimary())
                        setPadding(dp(context, 2), dp(context, 2), dp(context, 2), dp(context, 2))
                    })
                }
            }
        }

        btnAnterior.setOnClickListener {
            diaFoco.add(Calendar.DAY_OF_MONTH, -1)
            renderizarDia()
        }

        btnProximo.setOnClickListener {
            diaFoco.add(Calendar.DAY_OF_MONTH, 1)
            renderizarDia()
        }

        btnVoltarHoje.setOnClickListener {
            diaFoco.time = hojeSp().time
            renderizarDia()
        }

        btnAddNota.setOnClickListener {
            val chave = chaveDia(diaFoco)
            val edt = EditText(context).apply {
                hint = "Anotar compromisso ou tarefa para $chave..."
            }
            AlertDialog.Builder(context)
                .setTitle("Nota em $chave")
                .setView(edt)
                .setPositiveButton("Salvar") { _, _ ->
                    val texto = edt.text.toString().trim()
                    if (texto.isNotEmpty()) {
                        salvarNotaNoDia(context, chave, texto)
                        renderizarDia()
                    }
                }
                .setNegativeButton("Cancelar", null)
                .show()
        }

        // Re-sincroniza ao voltar para a aba: notas/missões de outras abas aparecem na hora.
        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) { renderizarDia() }
            override fun onViewDetachedFromWindow(v: View) {}
        })

        renderizarDia()
        return root
    }

    private fun salvarNotaNoDia(context: Context, chaveData: String, texto: String) {
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val arr = SafeReadingGuard.parseJsonArraySeguro(prefs.getString("notas_$chaveData", "[]")) ?: JSONArray()
        val hora = SimpleDateFormat("HH:mm", LOCALE_BR).apply { timeZone = TZ_SP }.format(System.currentTimeMillis())
        arr.put(JSONObject().apply {
            put("hora", hora)
            put("texto", texto.take(300))
        })
        prefs.edit().putString("notas_$chaveData", arr.toString()).apply()
        runCatching { LivingMemory.registrar(appCtx, "CALENDARIO", "[$chaveData] $texto") }
    }

    private fun obterRegistrosDoDia(context: Context, dia: Calendar): List<String> {
        val appCtx = context.applicationContext
        val chave = chaveDia(dia)
        val out = mutableListOf<String>()
        val prefs = appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val arr = SafeReadingGuard.parseJsonArraySeguro(prefs.getString("notas_$chave", "[]"))
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add("[${o.optString("hora")}] ${o.optString("texto")}")
            }
        }
        if (mesmoDia(dia, hojeSp())) {
            runCatching {
                val (feitas, total) = MissionEngine.metaDoDia(appCtx)
                out.add("Missões de hoje: $feitas/$total concluídas")
            }
            runCatching {
                val resumo = LivingMemory.resumoDoDia(appCtx)
                if (resumo.isNotBlank()) out.add(resumo)
            }
        }
        runCatching {
            val db = NeuralMemoryDatabase(appCtx)
            try {
                db.getRecentMemories(40).filter { it.contains(chave) }.forEach { out.add(it) }
            } finally {
                runCatching { db.close() }
            }
        }
        return out
    }
}
