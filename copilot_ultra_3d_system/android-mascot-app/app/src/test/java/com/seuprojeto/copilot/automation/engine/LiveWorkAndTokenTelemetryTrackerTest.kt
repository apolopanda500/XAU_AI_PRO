package com.seuprojeto.copilot.automation.engine

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LiveWorkAndTokenTelemetryTrackerTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        LiveWorkAndTokenTelemetryTracker.resetarContadoresSessao(context)
    }

    @Test
    fun estimativaTokensEFluxoCompletoDeTrabalho() {
        assertEquals(0L, LiveWorkAndTokenTelemetryTracker.estimarTokens(""))
        assertEquals(3L, LiveWorkAndTokenTelemetryTracker.estimarTokens("Copilot 3D"))

        val id = LiveWorkAndTokenTelemetryTracker.iniciarTrabalho(
            context = context,
            nomeTrabalho = "Análise BTC",
            etapaInicial = "Coletando velas",
            promptEntrada = "Analisar BTCUSD em 1H"
        )
        assertTrue(id > 0L)

        LiveWorkAndTokenTelemetryTracker.atualizarEtapaEProgresso(context, "Calculando RSI", 60, id)
        val snapMeio = LiveWorkAndTokenTelemetryTracker.obterSnapshot(context)
        assertTrue(snapMeio.emExecucao)
        assertEquals(60, snapMeio.progressoPct)

        LiveWorkAndTokenTelemetryTracker.concluirTrabalho(context, "Tendência de alta confirmada.", id)
        val snapFim = LiveWorkAndTokenTelemetryTracker.obterSnapshot(context)
        assertFalse(snapFim.emExecucao)
        assertEquals(100, snapFim.progressoPct)
        assertTrue(snapFim.tokensEntradaSessao > 0L)
        assertTrue(snapFim.tokensSaidaSessao > 0L)

        val (titulo, corpo) = LiveWorkAndTokenTelemetryTracker.formatarResumoNotificacaoReal(context)
        assertTrue(titulo.contains("Copilot 3D"))
        assertTrue(corpo.contains("Análise BTC"))
    }
}
