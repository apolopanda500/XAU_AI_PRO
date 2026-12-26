package com.seuprojeto.copilot.automation.engine

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Build
import android.os.SystemClock
import com.seuprojeto.copilot.CopilotInteractionGuard
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub

/**
 * Agente Autônomo de Fluxo em Tela (10/10).
 *
 * - Guarda absoluta: Modo LIVRE nunca toca na tela sozinho.
 * - Valida limites de tela, NaN/Infinity e rate-limit mínimo entre gestos.
 * - Zero exceções não tratadas no dispatchGesture.
 */
object ScreenActionAgent {

    @Volatile
    private var ultimoGestoElapsedMs = 0L
    private const val COOLDOWN_GESTO_MS = 180L

    /** Executa fluxo assistido somente fora do modo LIVRE. */
    fun modoPermiteExecucao(modoAtual: String): Boolean =
        modoAtual.isNotBlank() && !modoAtual.equals("LIVRE", ignoreCase = true)

    private fun coordenadaValidaNaTela(service: AccessibilityService, x: Float, y: Float): Boolean {
        if (!x.isFinite() || !y.isFinite() || x < 0f || y < 0f) return false
        val dm = service.resources.displayMetrics
        return x <= dm.widthPixels.toFloat() && y <= dm.heightPixels.toFloat()
    }

    /** Dispara um toque físico seguro via AccessibilityService (bloqueado no modo LIVRE). */
    fun tocarCoordenadaSegura(
        service: AccessibilityService?,
        modoAtual: String,
        x: Float,
        y: Float,
        duracaoMs: Long = 60L
    ): Boolean {
        if (!modoPermiteExecucao(modoAtual)) return false
        if (service == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        if (!CopilotInteractionGuard.podeAgirNaTela(service.applicationContext)) return false
        if (!coordenadaValidaNaTela(service, x, y)) return false

        val agora = SystemClock.elapsedRealtime()
        if (agora - ultimoGestoElapsedMs < COOLDOWN_GESTO_MS) return false

        val path = Path().apply { moveTo(x, y) }
        val gesture = runCatching {
            GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0L, duracaoMs.coerceIn(30L, 400L)))
                .build()
        }.getOrNull() ?: return false

        val despachado = runCatching { service.dispatchGesture(gesture, null, null) }.getOrDefault(false)
        if (despachado) {
            ultimoGestoElapsedMs = agora
            runCatching {
                CentralEventHub.registrar(
                    CategoriaEvento.SISTEMA,
                    "Toque Assistido",
                    "Coordenada (${x.toInt()}, ${y.toInt()}) · Modo=$modoAtual"
                )
            }
        }
        return despachado
    }

    /** Dispara um deslize físico seguro entre dois pontos válidos da tela (bloqueado no modo LIVRE). */
    fun deslizarSeguro(
        service: AccessibilityService?,
        modoAtual: String,
        xInicio: Float,
        yInicio: Float,
        xFim: Float,
        yFim: Float,
        duracaoMs: Long = 260L
    ): Boolean {
        if (!modoPermiteExecucao(modoAtual)) return false
        if (service == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        if (!CopilotInteractionGuard.podeAgirNaTela(service.applicationContext)) return false
        if (!coordenadaValidaNaTela(service, xInicio, yInicio) || !coordenadaValidaNaTela(service, xFim, yFim)) {
            return false
        }

        val agora = SystemClock.elapsedRealtime()
        if (agora - ultimoGestoElapsedMs < COOLDOWN_GESTO_MS) return false

        val path = Path().apply {
            moveTo(xInicio, yInicio)
            lineTo(xFim, yFim)
        }
        val gesture = runCatching {
            GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0L, duracaoMs.coerceIn(100L, 1000L)))
                .build()
        }.getOrNull() ?: return false

        val despachado = runCatching { service.dispatchGesture(gesture, null, null) }.getOrDefault(false)
        if (despachado) {
            ultimoGestoElapsedMs = agora
        }
        return despachado
    }

    /** Volta à tela anterior com as mesmas proteções e rate-limit dos gestos. */
    fun pressionarVoltarSeguro(service: AccessibilityService?, modoAtual: String): Boolean {
        if (!modoPermiteExecucao(modoAtual)) return false
        if (service == null) return false
        if (!CopilotInteractionGuard.podeAgirNaTela(service.applicationContext)) return false

        val agora = SystemClock.elapsedRealtime()
        if (agora - ultimoGestoElapsedMs < COOLDOWN_GESTO_MS) return false

        val executado = runCatching { service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK) }.getOrDefault(false)
        if (executado) {
            ultimoGestoElapsedMs = agora
            runCatching {
                CentralEventHub.registrar(
                    CategoriaEvento.SISTEMA,
                    "Voltar Assistido",
                    "Modo=$modoAtual"
                )
            }
        }
        return executado
    }
}
