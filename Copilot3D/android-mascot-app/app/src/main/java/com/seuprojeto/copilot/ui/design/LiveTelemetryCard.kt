package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.BatteryManager
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File

class LiveTelemetryCard(context: Context) : LinearLayout(context) {

    private val titulo: TextView
    private val txtStatusHardware: TextView
    private val txtStatusIa: TextView

    init {
        orientation = VERTICAL
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val d = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        setPadding(dp(14), dp(12), dp(14), dp(12))
        background = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(tema.bgCard())
            setStroke(1, tema.borderCard())
        }

        titulo = TextView(context).apply {
            text = "📡 TELEMETRIA AO VIVO"
            setTextColor(tema.accent())
            textSize = 13f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        }

        txtStatusHardware = TextView(context).apply {
            setTextColor(tema.textPrimary())
            textSize = 12f
            setPadding(0, dp(6), 0, dp(4))
        }

        txtStatusIa = TextView(context).apply {
            setTextColor(tema.textSecondary())
            textSize = 11.5f
        }

        addView(titulo)
        addView(txtStatusHardware)
        addView(txtStatusIa)

        atualizarTelemetria(totalMemoriasVetoriais = 0, online = true)
    }

    fun atualizarTelemetria(totalMemoriasVetoriais: Int, online: Boolean) {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        (background as? GradientDrawable)?.apply {
            setColor(tema.bgCard())
            setStroke(1, tema.borderCard())
        }
        titulo.setTextColor(tema.accent())
        txtStatusHardware.setTextColor(tema.textPrimary())
        txtStatusIa.setTextColor(tema.textSecondary())

        val intent = runCatching { context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }.getOrNull()
        val nivelBat = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, 100) ?: 100
        val tempCelsius = ((intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 300) ?: 300) / 10f)

        val pastaBrain = File(context.filesDir, "brain")
        val modeloOfflinePresente = runCatching {
            pastaBrain.listFiles()?.any { f ->
                val ext = f.extension.lowercase()
                (ext == "bin" || ext == "task") && f.length() > 10_000_000L
            } ?: false
        }.getOrDefault(false)

        val ramos = when {
            tempCelsius >= 41.5f || nivelBat <= 15 -> 1
            nivelBat <= 40 -> 2
            else -> 3
        }
        val vsyncInfo = DisplayRefreshRateAndVsyncEngine.resumoTelemetria()

        txtStatusHardware.text =
            "🔋 Bateria: $nivelBat%  |  🌡️ Temp: ${String.format(java.util.Locale.US, "%.1f", tempCelsius)}°C\n🎞️ $vsyncInfo"

        val redeLabel = if (online) "🌐 Online (Tempo Real)" else "📴 Offline (Autônomo)"
        val llmLabel = if (modeloOfflinePresente) "✅ LLM Local (.bin/.task)" else "⚡ Roteador Dinâmico Ativo"

        txtStatusIa.text =
            "$redeLabel  |  ⚛️ Ramos: ${ramos}x\n" +
            "🧠 Cérebro: $llmLabel  |  🧬 Vetores: $totalMemoriasVetoriais"
    }
}
