package com.seuprojeto.copilot

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.seuprojeto.copilot.automation.engine.CopilotMasterStopController
import com.seuprojeto.copilot.automation.engine.MarketIntelligenceDashboardEngine
import com.seuprojeto.copilot.configuracoes.AutoBootstrapConfig
import com.seuprojeto.copilot.configuracoes.GlobalLocalizationEngine
import com.seuprojeto.copilot.domain.rpg.GamerXpAndStreakEngine
import com.seuprojeto.copilot.domain.rpg.MascotLifeCycle
import com.seuprojeto.copilot.domain.rpg.MasterProgressionSystem
import com.seuprojeto.copilot.domain.rpg.ProgressionMissionsAndPlansEngine
import com.seuprojeto.copilot.domain.rpg.RollerCoinStyleRackAndXpEngine
import com.seuprojeto.copilot.ui.design.AppGlobalThemeEngine
import com.seuprojeto.copilot.ui.design.CopilotProPolishSystem
import com.seuprojeto.copilot.ui.design.Mt5ProfitMarketSuiteBuilder
import com.seuprojeto.copilot.ui.design.StandardTabScrollWrapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters

@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class CopilotFullSystemValidationTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        runCatching { AutoBootstrapConfig.aplicarTudoAutomaticamente(context) }
        runCatching { CopilotMasterStopController.marcarComoAtivoNovamente(context) }
    }

    @Test
    fun bateria01_segurancaCriptografiaEGuardas() {
        val segredo = "COPILOT_ULTRA_KEY_2026_!@#"
        val cifrado = CryptoVault.encrypt(segredo)
        assertTrue(cifrado.isNotBlank() && cifrado != segredo)
        assertEquals(segredo, CryptoVault.decrypt(cifrado))
        assertNull(CryptoVault.decrypt("texto_invalido_base64_curto"))

        CopilotSettings.permiteAcoesAutomaticas = false
        assertFalse(CopilotInteractionGuard.podeAgirNaTela(context))
        CopilotSettings.permiteAcoesAutomaticas = true
        CopilotCoreState.isSystemPaused = true
        assertFalse(CopilotInteractionGuard.podeAgirNaTela(context))
        CopilotCoreState.isSystemPaused = false
        assertTrue(CopilotInteractionGuard.podeAgirNaTela(context))
        CopilotSettings.permiteAcoesAutomaticas = false

        val backupRes = ProgressBackupManager.exportarBackupCriptografado(context)
        assertTrue("Falha backup: ${backupRes.exceptionOrNull()}", backupRes.isSuccess)
        val file = backupRes.getOrThrow()
        assertTrue(file.exists() && file.length() > 0L)
        val importRes = ProgressBackupManager.importarBackupCriptografado(context, file)
        assertTrue(importRes.mensagem, importRes.sucesso)
        file.delete()
    }

    @Test
    fun bateria02_cerebroLocalCalculadoraComandosEBusca() {
        assertEquals(42.0, calcularExpressao("(10 + 4) * 3") ?: 0.0, 0.001)
        assertEquals(-5.0, calcularExpressao("-(2 + 3)") ?: 0.0, 0.001)
        assertNull(calcularExpressao("10 / 0"))

        assertEquals(MascotBrain.Intencao.CALCULAR, MascotBrain.detectar("quanto da 25 vezes 4"))
        assertEquals(MascotBrain.Intencao.HORAS, MascotBrain.detectar("que horas sao agora"))
        assertEquals(MascotBrain.Intencao.DATA_HOJE, MascotBrain.detectar("qual a data de hoje"))
        assertEquals(MascotBrain.Intencao.NOTA_SALVAR, MascotBrain.detectar("salvar nota revisar stop loss"))
        assertEquals(MascotBrain.Intencao.STATUS_XP, MascotBrain.detectar("qual meu nivel e xp"))

        assertNotNull(VoiceCommandCatalog.resolver("abrir mercado"))
        assertNotNull(VoiceCommandCatalog.resolver("abrir terminal"))
        assertNotNull(VoiceCommandCatalog.resolver("no terminal /help"))
        assertTrue(VoiceCommandCatalog.comandos().size >= 35)
        assertTrue(VoiceCommandCatalog.dicasDeFala().isNotEmpty())

        GlobalSearchEngine.instance.reset()
        GlobalSearchEngine.instance.inicializar(context)
        assertTrue(GlobalSearchEngine.instance.indexedList.isNotEmpty())
        assertTrue(GlobalSearchEngine.instance.buscar("robo").isNotEmpty())
    }

    @Test
    fun bateria03_analiseTecnicaEMercado() {
        val n = 120
        val open = List(n) { 100.0 + it * 0.5 }
        val high = List(n) { 101.5 + it * 0.5 }
        val low = List(n) { 99.0 + it * 0.5 }
        val close = List(n) { 101.0 + it * 0.5 }
        val setup = TechnicalAnalysis.analisar(open, high, low, close)
        assertNotNull(setup)
        assertTrue(setup!!.ema20 > setup.ema100)
        assertTrue(setup.adx > 0.0)
        assertTrue(setup.rsi in 0.0..100.0)

        assertEquals("XAUUSD", MercadoFoco.simboloMencionado("como esta o ouro hoje"))
        assertEquals("BTCUSD", MercadoFoco.simboloMencionado("analisa bitcoin"))
        assertEquals("EURUSD", MercadoFoco.simboloMencionado("cotacao do euro"))
    }

    @Test
    fun bateria04_rpgMissoesMemoriaELocalizacao() {
        val (_, stats) = MascotGamerProgression.addXp(context, 15, "INT")
        assertTrue(stats.level in 1..10)

        MissionEngine.resetarDiaSePreciso(context)
        MissionEngine.registrar(context, "cmds", 1)
        assertTrue(MissionEngine.progresso(context, "cmds", MissionPeriodo.DIA) >= 1)
        PlanoMissoes.reconstruir(context)
        assertTrue(PlanoMissoes.resumo(context).isNotBlank())

        LivingMemory.registrar(context, "TESTE_E2E", "Validação completa 10/10")
        val recentes = LivingMemory.resumoRecente(context, 5)
        assertTrue(recentes.any { it.contains("Validação completa 10/10") })

        GlobalLocalizationEngine.carregarPreferenciaSalva(context)
        assertNotNull(GlobalLocalizationEngine.detectarIdiomaDispositivo())
        assertTrue(GlobalLocalizationEngine.texto("menu_status").isNotBlank())

        val streak = GamerXpAndStreakEngine.atualizarStreakDiario(context)
        assertTrue(streak.first >= 1)
        val ciclo = MascotLifeCycle.atualizar(context)
        assertTrue(ciclo.geracao >= 1)
        val nivel = MasterProgressionSystem.obterNivel(context)
        assertTrue(nivel in 1..25)
        val passivas = ProgressionMissionsAndPlansEngine.obterPassivasDesbloqueadas(context)
        assertTrue(passivas.isNotEmpty())
        val hud = RollerCoinStyleRackAndXpEngine.obterEstadoHud(context)
        assertTrue(hud.nivel >= 1)
    }

    @Test
    fun bateria05_temasCanvasEMercadoSemCrash() {
        val bmp = Bitmap.createBitmap(540, 900, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        // Temas: aplica e verifica paleta (Ultra Dark incluso)
        for (tema in com.seuprojeto.copilot.ui.design.TemaGlobalApp.entries) {
            AppGlobalThemeEngine.salvarTemaAtual(context, tema)
            val atual = AppGlobalThemeEngine.obterTemaAtual(context)
            assertEquals(tema.id, atual.id)
            val btn = android.widget.TextView(context)
            CopilotProPolishSystem.estilizarBotaoCompactoPro(context, btn, destaquePrimario = false)
            assertNotNull(btn.background)
        }
        AppGlobalThemeEngine.salvarTemaAtual(context, com.seuprojeto.copilot.ui.design.TemaGlobalApp.ULTRA_DARK)

        // Chart real
        val chart = MiniChartView(context)
        chart.measure(View.MeasureSpec.makeMeasureSpec(540, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY))
        chart.layout(0, 0, 540, 360)
        val n = 60
        val closes = List(n) { 47000.0 + it * 8 }
        chart.setCandles(List(n) { closes[it] - 20 }, List(n) { closes[it] + 30 }, List(n) { closes[it] - 40 }, closes, List(n) { 100.0 + it }, List(n) { System.currentTimeMillis() - (n - it) * 60_000L }, "BTCUSDT", "1H")
        chart.draw(canvas)

        // Desenho institucional (badges/zonas) não deve quebrar
        val candles = List(60) { i -> floatArrayOf(100f + i, 103f + i, 99f + i, 101f + i) }
        MarketIntelligenceDashboardEngine.desenharDashboardNoCanvas(context, canvas, "BTCUSDT", candles, 99.0, 163.0, 10f, 20f, 520f, 320f, null)

        // Wrapper de scroll padrão
        val wrapped = StandardTabScrollWrapper.envolverAbaComScrollPadrao(context, android.widget.LinearLayout(context))
        assertTrue(wrapped.childCount >= 1)
        bmp.recycle()
    }

    @Test
    fun bateria06_navegacaoRealTodasAs5AbasETelas() {
        context.getSharedPreferences("copilot_prefs", Context.MODE_PRIVATE)
            .edit().putBoolean("onboarding_completed", true).apply()

        val abas = listOf(0 to "Nucleo", 1 to "Arena", 2 to "Mercado", 3 to "Terminal", 4 to "Ajustes")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            Thread.sleep(2500L)
            for ((indice, nomeAba) in abas) {
                scenario.onActivity { activity ->
                    val ok = MainActivity.bridgeSelecionarAba(indice)
                    assertTrue("Bridge nao selecionou aba $nomeAba (instancia indisponivel)", ok)
                }
                // aguarda post do UI thread do bridge + bind da aba (timeout generoso)
                var atual = -1
                val deadlineMs = SystemClock.elapsedRealtime() + 20_000L
                while (atual != indice && SystemClock.elapsedRealtime() < deadlineMs) {
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync()
                    Thread.sleep(200L)
                    atual = MainActivity.abaAtual
                }
                assertEquals("Falha ao selecionar aba $nomeAba", indice, atual)
            }
            var views = 0
            scenario.onActivity { activity -> views = contarViews(activity.window.decorView) }
            assertTrue("MainActivity renderizou poucas views ($views)", views > 10)
        }

        ActivityScenario.launch(DashboardActivity::class.java).use { sc ->
            Thread.sleep(500L)
            var views = 0
            sc.onActivity { act -> views = contarViews(act.window.decorView) }
            assertTrue("DashboardActivity renderizou poucas views ($views)", views > 5)
        }
        ActivityScenario.launch(HistoryActivity::class.java).use { sc ->
            Thread.sleep(500L)
            var views = 0
            sc.onActivity { act -> views = contarViews(act.window.decorView) }
            assertTrue("HistoryActivity renderizou poucas views ($views)", views > 5)
        }
    }

    private fun contarViews(v: View): Int {
        if (v !is ViewGroup) return 1
        var total = 1
        for (i in 0 until v.childCount) total += contarViews(v.getChildAt(i))
        return total
    }
}
