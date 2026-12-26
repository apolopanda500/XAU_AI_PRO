package com.seuprojeto.copilot.automation.engine

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.seuprojeto.copilot.MarketData
import com.seuprojeto.copilot.ui.design.ChartInteractiveDrawingToolsEngine
import com.seuprojeto.copilot.ui.design.ChartRealScriptEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class V13EnginesUnitTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        ChartRealScriptEngine.limparTodosScripts(context)
        ChartInteractiveDrawingToolsEngine.limparEstudosDoAtivo("BTCUSD")
    }

    @Test
    fun scriptsEEstudosInterativosFuncionamDeVerdade() {
        val msg = ChartRealScriptEngine.compilarEAdicionarScript(context, "ema(50) #00E676")
        assertTrue(msg.contains("EMA(50)"))
        assertEquals(1, ChartRealScriptEngine.listarScriptsAtivos(context).size)

        val setupMsg = ChartInteractiveDrawingToolsEngine.criarSetupAutomatico(
            simbolo = "BTCUSD",
            highs = List(30) { 48000.0 + it * 10 },
            lows = List(30) { 47000.0 + it * 10 },
            closes = List(30) { 47500.0 + it * 10 }
        )
        assertTrue(setupMsg.contains("Setup plotado"))
        assertEquals(3, ChartInteractiveDrawingToolsEngine.listarEstudosDoAtivo("BTCUSD").size)
    }

    @Test
    fun rsi14WilderETimeframeCanonicoValidados() {
        assertEquals("1m", MarketData.timeframeIdCanonico("1m"))
        assertEquals("1mo", MarketData.timeframeIdCanonico("1M"))

        val candles = List(25) { i ->
            val base = 47000f + i * 25f
            floatArrayOf(base, base + 30f, base - 10f, base + 20f)
        }
        val estado = MarketIntelligenceDashboardEngine.analisarEstruturaMercado(candles)
        assertNotNull(estado.rsi14)
        assertTrue(estado.rsi14!! > 50.0)
        assertEquals("UP", estado.tendencia)
    }
}
