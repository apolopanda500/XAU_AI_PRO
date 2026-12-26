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
 * Calendário dinâmico por dia, sempre sincronizado com a data real em America/Sao_Paulo.
 * Qualquer dia pode ser visitado (passado / hoje / futuro); tocar abre a subpágina daquele dia.
 */
object DynamicCalendarWithDaySubpagesBuilder {

    private const val PREFS = "copilot_calendar_notes_v1"
    private val TZ_SP: TimeZone = TimeZone.getTimeZone("America/Sao_Paulo")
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

    fun criarCalendarioComSubpaginas(context: Context): LinearLayout {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val agoraReal = hojeSp()
        val mesVisivel = (agoraReal.clone() as Calendar).apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 12)
        }
        var diaSelecionado = agoraReal.clone() as Calendar

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = box(context, tema.bgCard(), tema.borderCard(), 12, dp(context, 1))
            setPadding(dp(context, 10), dp(context, 10), dp(context, 10), dp(context, 10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, dp(context, 6), 0, dp(context, 6)) }
        }

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(context, 8))
        }

        val btnAnt = TextView(context).apply {
            text = "◀"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(tema.textPrimary())
            background = box(context, tema.bgInput(), tema.borderCard(), 8)
            layoutParams = LinearLayout.LayoutParams(dp(context, 36), dp(context, 34))
        }
        val txtMesAno = TextView(context).apply {
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(tema.textPrimary())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnProx = TextView(context).apply {
            text = "▶"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(tema.textPrimary())
            background = box(context, tema.bgInput(), tema.borderCard(), 8)
            layoutParams = LinearLayout.LayoutParams(dp(context, 36), dp(context, 34))
        }
        val btnHoje = TextView(context).apply {
            text = "📍 Hoje"
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = box(context, Color.parseColor("#0284C7"), Color.parseColor("#38BDF8"), 8)
            setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                dp(context, 34)
            ).apply { setMargins(dp(context, 6), 0, 0, 0) }
        }
        header.addView(btnAnt)
        header.addView(txtMesAno)
        header.addView(btnProx)
        header.addView(btnHoje)
        root.addView(header)

        val diasSemanaRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(context, 2), 0, dp(context, 4))
        }
        for (nomeDia in listOf("Dom", "Seg", "Ter", "Qua", "Qui", "Sex", "Sáb")) {
            diasSemanaRow.addView(TextView(context).apply {
                text = nomeDia
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(tema.textSecondary())
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
        }
        root.addView(diasSemanaRow)

        val gridContainer = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        root.addView(gridContainer)

        val fmtMesAno = SimpleDateFormat("MMMM 'de' yyyy", LOCALE_BR).apply { timeZone = TZ_SP }

        fun sincronizarMesParaDia() {
            mesVisivel.set(Calendar.YEAR, diaSelecionado.get(Calendar.YEAR))
            mesVisivel.set(Calendar.MONTH, diaSelecionado.get(Calendar.MONTH))
            mesVisivel.set(Calendar.DAY_OF_MONTH, 1)
        }

        lateinit var renderizarTudo: () -> Unit

        renderizarTudo = {
            val hojeRealAtual = hojeSp()
            txtMesAno.text = fmtMesAno.format(mesVisivel.time).replaceFirstChar { it.uppercase() }
            gridContainer.removeAllViews()

            val calIter = (mesVisivel.clone() as Calendar).apply {
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 12)
            }
            val primeiroDiaSemana = calIter.get(Calendar.DAY_OF_WEEK) - 1
            val diasNoMes = calIter.getActualMaximum(Calendar.DAY_OF_MONTH)
            var diaNum = 1

            for (semana in 0 until 6) {
                if (diaNum > diasNoMes) break
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, dp(context, 2), 0, dp(context, 2))
                }
                for (col in 0 until 7) {
                    val celulaIdx = semana * 7 + col
                    if (celulaIdx < primeiroDiaSemana || diaNum > diasNoMes) {
                        row.addView(View(context).apply {
                            layoutParams = LinearLayout.LayoutParams(0, dp(context, 38), 1f)
                        })
                    } else {
                        val diaData = (mesVisivel.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, diaNum) }
                        val ehHoje = mesmoDia(diaData, hojeRealAtual)
                        val ehSel = mesmoDia(diaData, diaSelecionado)
                        val temEventos = obterRegistrosDoDia(context, diaData).isNotEmpty()
                        val cell = LinearLayout(context).apply {
                            orientation = LinearLayout.VERTICAL
                            gravity = Gravity.CENTER
                            background = when {
                                ehSel -> box(context, Color.parseColor("#0284C7"), Color.parseColor("#38BDF8"), 8, dp(context, 2))
                                ehHoje -> box(context, tema.bgInput(), Color.parseColor("#00E5FF"), 8, dp(context, 2))
                                else -> box(context, Color.TRANSPARENT, Color.TRANSPARENT, 8)
                            }
                            layoutParams = LinearLayout.LayoutParams(0, dp(context, 38), 1f).apply {
                                setMargins(dp(context, 2), 0, dp(context, 2), 0)
                            }
                            setOnClickListener {
                                diaSelecionado = diaData.clone() as Calendar
                                abrirSubpaginaDoDia(context, diaSelecionado) { novoDia ->
                                    diaSelecionado = novoDia.clone() as Calendar
                                    sincronizarMesParaDia()
                                    renderizarTudo()
                                }
                            }
                        }
                        cell.addView(TextView(context).apply {
                            text = diaNum.toString()
                            textSize = 12f
                            typeface = if (ehHoje || ehSel) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                            setTextColor(
                                when {
                                    ehSel -> Color.WHITE
                                    ehHoje -> Color.parseColor("#00E5FF")
                                    else -> tema.textPrimary()
                                }
                            )
                        })
                        cell.addView(View(context).apply {
                            visibility = if (temEventos) View.VISIBLE else View.INVISIBLE
                            background = box(context, if (ehSel) Color.WHITE else Color.parseColor("#00E676"), Color.TRANSPARENT, 4)
                            layoutParams = LinearLayout.LayoutParams(dp(context, 5), dp(context, 5)).apply { topMargin = dp(context, 1) }
                        })
                        row.addView(cell)
                        diaNum++
                    }
                }
                gridContainer.addView(row)
            }
        }

        btnAnt.setOnClickListener {
            mesVisivel.add(Calendar.MONTH, -1)
            renderizarTudo()
        }
        btnProx.setOnClickListener {
            mesVisivel.add(Calendar.MONTH, 1)
            renderizarTudo()
        }
        btnHoje.setOnClickListener {
            val h = hojeSp()
            mesVisivel.time = h.time
            mesVisivel.set(Calendar.DAY_OF_MONTH, 1)
            diaSelecionado = h
            renderizarTudo()
        }

        renderizarTudo()
        return root
    }

    fun abrirSubpaginaDoDia(
        context: Context,
        diaInicial: Calendar,
        onDiaAlterado: (Calendar) -> Unit = {}
    ) {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val diaAtual = diaInicial.clone() as Calendar
        val fmtTitulo = SimpleDateFormat("dd/MM/yyyy (EEEE)", LOCALE_BR).apply { timeZone = TZ_SP }
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(tema.bgCard())
            setPadding(dp(context, 14), dp(context, 12), dp(context, 14), dp(context, 12))
        }

        val navRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(context, 10))
        }
        val btnDiaAnt = TextView(context).apply {
            text = "◀ Dia Ant."
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(tema.textPrimary())
            background = box(context, tema.bgInput(), tema.borderCard(), 7)
            setPadding(dp(context, 8), dp(context, 5), dp(context, 8), dp(context, 5))
        }
        val txtDataTitulo = TextView(context).apply {
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(tema.accent())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnDiaProx = TextView(context).apply {
            text = "Próx. Dia ▶"
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(tema.textPrimary())
            background = box(context, tema.bgInput(), tema.borderCard(), 7)
            setPadding(dp(context, 8), dp(context, 5), dp(context, 8), dp(context, 5))
        }
        navRow.addView(btnDiaAnt)
        navRow.addView(txtDataTitulo)
        navRow.addView(btnDiaProx)
        container.addView(navRow)

        val listaDia = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        container.addView(listaDia)

        val scroll = android.widget.ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 260))
        }
        // Reusa `listaDia` dentro do scroll (remove da hierarquia provisória).
        container.removeView(listaDia)
        scroll.addView(listaDia)
        container.addView(scroll)

        fun atualizarSubpagina() {
            txtDataTitulo.text = fmtTitulo.format(diaAtual.time)
            listaDia.removeAllViews()
            val registros = obterRegistrosDoDia(context, diaAtual)
            if (registros.isEmpty()) {
                listaDia.addView(TextView(context).apply {
                    text = "Sem eventos ou anotações para esta data.\nToque em '+ Adicionar Nota' abaixo para registrar."
                    textSize = 12f
                    setTextColor(tema.textSecondary())
                    setPadding(dp(context, 4), dp(context, 12), dp(context, 4), dp(context, 12))
                })
            } else {
                for (item in registros) {
                    listaDia.addView(TextView(context).apply {
                        text = "• $item"
                        textSize = 12f
                        setTextColor(tema.textPrimary())
                        background = box(context, tema.bgInput(), tema.borderCard(), 8)
                        setPadding(dp(context, 10), dp(context, 8), dp(context, 10), dp(context, 8))
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { setMargins(0, 0, 0, dp(context, 6)) }
                    })
                }
            }
            onDiaAlterado(diaAtual.clone() as Calendar)
        }

        btnDiaAnt.setOnClickListener { diaAtual.add(Calendar.DAY_OF_MONTH, -1); atualizarSubpagina() }
        btnDiaProx.setOnClickListener { diaAtual.add(Calendar.DAY_OF_MONTH, 1); atualizarSubpagina() }
        atualizarSubpagina()

        val dialog = AlertDialog.Builder(context)
            .setTitle("Subpágina do Calendário")
            .setView(container)
            .setPositiveButton("+ Adicionar Nota") { _, _ ->
                abrirDialogoNovaNotaNoDia(context, diaAtual) { onDiaAlterado(diaAtual.clone() as Calendar) }
            }
            .setNegativeButton("Fechar", null)
            .show()
        // Garante redesenho quando o diálogo é fechado.
        dialog.setOnDismissListener { onDiaAlterado(diaAtual.clone() as Calendar) }
    }

    private fun abrirDialogoNovaNotaNoDia(context: Context, dia: Calendar, onSalvo: () -> Unit) {
        val chave = chaveDia(dia)
        val edt = EditText(context).apply { hint = "Tarefa, compromisso ou nota para $chave..." }
        AlertDialog.Builder(context)
            .setTitle("Novo registro em $chave")
            .setView(edt)
            .setPositiveButton("Salvar") { _, _ ->
                val texto = edt.text.toString().trim()
                if (texto.isNotEmpty()) {
                    salvarNotaNoDia(context, chave, texto)
                    onSalvo()
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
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
