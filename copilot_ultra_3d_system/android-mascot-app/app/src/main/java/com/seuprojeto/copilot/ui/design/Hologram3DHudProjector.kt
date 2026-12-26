package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import com.seuprojeto.copilot.automation.engine.BrazilianTemporalChronosEngine
import com.seuprojeto.copilot.automation.engine.DailyAutoUpdaterAndHardwareMonitor
import com.seuprojeto.copilot.automation.engine.NetworkAndVpnPilotEngine
import kotlin.math.sin

enum class TipoHolograma3D(val id: String, val titulo: String) {
    TELEMETRIA_SISTEMA("SISTEMA", "NÚCLEO HOLOGRÁFICO 3D"),
    MERCADO_RADAR("MERCADO", "RADAR QUANTUM 3D"),
    CRONOS_CLIMA_RJ("CRONOS_RJ", "MATRIZ TEMPORAL")
}

object Hologram3DHudProjector {

    private var holoViewAtual: View? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var autoCloseRunnable: Runnable? = null

    /**
     * Projeta mini-tela 3D holografica flutuante. Pass-through (FLAG_NOT_TOUCHABLE) por padrao.
     */
    fun projetarMiniTelaHolograma3D(
        context: Context,
        windowManager: WindowManager,
        tipo: TipoHolograma3D = TipoHolograma3D.TELEMETRIA_SISTEMA,
        tituloCustom: String? = null,
        linhasCustom: List<String>? = null,
        duracaoSegundos: Int = 14
    ) {
        mainHandler.post {
            fecharHologramaSilencioso(windowManager)

            val snap = try { BrazilianTemporalChronosEngine.obterSnapshotTemporalAtual() } catch (_: Exception) { null }
            val linhasExibir = linhasCustom ?: when (tipo) {
                TipoHolograma3D.TELEMETRIA_SISTEMA -> listOf(
                    try { DailyAutoUpdaterAndHardwareMonitor.lerTelemetriaHardwareCompacta(context) } catch (_: Exception) { "Telemetria indisponivel" },
                    try { NetworkAndVpnPilotEngine.obterDiagnosticoRedeCompleto(context) } catch (_: Exception) { "Rede indisponivel" },
                    "Estado: Ativo · Proteção de Toques OK"
                )
                TipoHolograma3D.MERCADO_RADAR -> {
                    val ativo = runCatching { com.seuprojeto.copilot.MercadoFoco.simboloAtual(context) }.getOrDefault("")
                    if (ativo.isBlank()) {
                        listOf(
                            "Ativo em foco: nenhum selecionado",
                            "Abra a aba MERCADO para escolher um ativo",
                            "Horário de Brasília: ${snap?.dataHoraFormatada ?: "--"}"
                        )
                    } else {
                        val quote = runCatching {
                            com.seuprojeto.copilot.MarketData.obterQuotesCached(context)[ativo]
                        }.getOrNull()
                        listOf(
                            "Ativo: $ativo · " + (quote?.let {
                                "${com.seuprojeto.copilot.MercadoFoco.formatarPreco(it.preco)} (${com.seuprojeto.copilot.MercadoFoco.formatarVariacao(it.variacaoPct)})"
                            } ?: "sem cotação agora"),
                            "Modo: Simulação Visual (Sem Ordem Real)",
                            "Horário de Brasília: ${snap?.dataHoraFormatada ?: "--"}"
                        )
                    }
                }
                TipoHolograma3D.CRONOS_CLIMA_RJ -> listOf(
                    "Horário de Brasília · ${snap?.diaSemana ?: "--"}",
                    snap?.dataHoraFormatada ?: "--",
                    "Faltam ${(snap?.minutosRestantesNoDia ?: 0) / 60}h ${(snap?.minutosRestantesNoDia ?: 0) % 60}m para 00:00"
                )
            }

            val view = Hologram3DCanvasView(
                context = context,
                tituloHud = tituloCustom ?: tipo.titulo,
                linhasDados = linhasExibir
            )

            val dm = context.resources.displayMetrics
            val larguraHud = (dm.widthPixels * 0.68f).toInt().coerceIn(480, 760)
            val alturaHud = (165 * dm.density).toInt()

            val params = WindowManager.LayoutParams(
                larguraHud,
                alturaHud,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = ((dm.widthPixels - larguraHud) / 2).coerceAtLeast(16)
                y = (dm.heightPixels * 0.24f).toInt()
            }

            try {
                windowManager.addView(view, params)
                holoViewAtual = view
                val fecharTask = Runnable { fecharHologramaSilencioso(windowManager) }
                autoCloseRunnable = fecharTask
                mainHandler.postDelayed(fecharTask, duracaoSegundos.coerceIn(3, 60) * 1000L)
            } catch (_: Exception) {}
        }
    }

    fun fecharHologramaSilencioso(windowManager: WindowManager?) {
        autoCloseRunnable?.let { mainHandler.removeCallbacks(it) }
        autoCloseRunnable = null
        val v = holoViewAtual ?: return
        holoViewAtual = null
        try { windowManager?.removeViewImmediate(v) } catch (_: Exception) {}
    }

    private class Hologram3DCanvasView(
        context: Context,
        private val tituloHud: String,
        private val linhasDados: List<String>
    ) : View(context) {

        private val camera3D = Camera()
        private val matrix3D = Matrix()
        private val inicioMs = System.currentTimeMillis()

        private val paintFundoHolo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(175, 4, 18, 34)
            style = Paint.Style.FILL
        }
        private val paintBordaHolo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(220, 0, 229, 255)
            style = Paint.Style.STROKE
            strokeWidth = 2.6f
        }
        private val paintScanline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(38, 0, 229, 255)
            strokeWidth = 1.5f
        }
        private val paintGrade3D = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(45, 56, 189, 248)
            strokeWidth = 1.2f
        }
        private val paintTitulo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#00E5FF")
            textSize = 27f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        private val paintTexto = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E0F2FE")
            textSize = 22f
            typeface = Typeface.MONOSPACE
        }
        private val paintFeixe = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

        init { setLayerType(LAYER_TYPE_HARDWARE, null) }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            val t = (System.currentTimeMillis() - inicioMs) / 1000f
            val inclinacaoY = sin(t * 1.6f) * 7.5f
            val inclinacaoX = sin(t * 1.1f) * 3.5f

            paintFeixe.shader = LinearGradient(
                w * 0.5f, h, w * 0.5f, h * 0.65f,
                Color.argb(95, 0, 229, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP
            )
            val cone = Path().apply {
                moveTo(w * 0.35f, h)
                lineTo(w * 0.65f, h)
                lineTo(w * 0.92f, h * 0.72f)
                lineTo(w * 0.08f, h * 0.72f)
                close()
            }
            canvas.drawPath(cone, paintFeixe)

            canvas.save()
            camera3D.save()
            camera3D.rotateY(inclinacaoY)
            camera3D.rotateX(inclinacaoX)
            camera3D.getMatrix(matrix3D)
            camera3D.restore()
            matrix3D.preTranslate(-w / 2f, -h / 2f)
            matrix3D.postTranslate(w / 2f, h / 2f)
            canvas.concat(matrix3D)

            val pad = 18f
            val rect = RectF(pad, pad, w - pad, h - pad * 1.4f)
            canvas.drawRoundRect(rect, 18f, 18f, paintFundoHolo)

            val cols = 6
            for (c in 1 until cols) {
                val gx = rect.left + (rect.width() / cols) * c
                canvas.drawLine(gx, rect.top, gx, rect.bottom, paintGrade3D)
            }
            var sy = rect.top + 8f
            while (sy < rect.bottom) {
                canvas.drawLine(rect.left + 4f, sy, rect.right - 4f, sy, paintScanline)
                sy += 9f
            }
            canvas.drawRoundRect(rect, 18f, 18f, paintBordaHolo)
            canvas.drawText("◈ $tituloHud", rect.left + 18f, rect.top + 34f, paintTitulo)
            canvas.drawLine(rect.left + 16f, rect.top + 44f, rect.right - 16f, rect.top + 44f, paintBordaHolo)
            var yLinha = rect.top + 74f
            for (linha in linhasDados.take(3)) {
                canvas.drawText("▸ $linha", rect.left + 18f, yLinha, paintTexto)
                yLinha += 30f
            }
            canvas.restore()
            postInvalidateOnAnimation()
        }
    }
}
