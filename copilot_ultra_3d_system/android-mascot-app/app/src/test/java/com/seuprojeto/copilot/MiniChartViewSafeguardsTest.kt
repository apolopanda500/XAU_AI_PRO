package com.seuprojeto.copilot

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class MiniChartViewSafeguardsTest {

    private fun chartWithCandles(n: Int = 128): MiniChartView {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val view = MiniChartView(context)
        setField(view, "opens", List(n) { 99.0 + it })
        setField(view, "highs", List(n) { 101.0 + it })
        setField(view, "lows", List(n) { 98.0 + it })
        setField(view, "closes", List(n) { 100.0 + it })
        setField(view, "volumes", List(n) { 1.0 })
        setField(view, "times", List(n) { 1_700_000_000_000L + it * 60_000L })
        return view
    }

    private fun field(target: Any, name: String): java.lang.reflect.Field =
        target.javaClass.getDeclaredField(name).apply { isAccessible = true }

    private fun setField(target: Any, name: String, value: Any) {
        field(target, name).set(target, value)
    }

    private fun getFloat(target: Any, name: String): Float = field(target, name).getFloat(target)

    private fun setFloat(target: Any, name: String, value: Float) {
        field(target, name).setFloat(target, value)
    }

    private fun callNoArg(target: Any, name: String): Any? =
        target.javaClass.getDeclaredMethod(name).apply { isAccessible = true }.invoke(target)

    @Test
    fun `window stays non degenerate and finite for invalid or extreme navigation values`() {
        val view = chartWithCandles()
        val n = 128
        val invalidValues = listOf(
            Float.NaN,
            Float.POSITIVE_INFINITY,
            Float.NEGATIVE_INFINITY,
            Float.MAX_VALUE,
            -Float.MAX_VALUE,
            -8f,
            0f,
            1_000f,
            -1_000f
        )
        val invalidVisibleCounts = listOf(
            Float.NaN,
            Float.POSITIVE_INFINITY,
            Float.NEGATIVE_INFINITY,
            Float.MAX_VALUE,
            -Float.MAX_VALUE,
            -10f,
            0f,
            1_000f
        )

        for (offset in invalidValues) {
            for (visible in invalidVisibleCounts + listOf(12f, 60f, 500f)) {
                setFloat(view, "offsetXCandles", offset)
                setFloat(view, "visibleCountFloat", visible)
                callNoArg(view, "clampOffset")

                val clampedOffset = getFloat(view, "offsetXCandles")
                val clampedVisible = getFloat(view, "visibleCountFloat")
                assertTrue("offsetXCandles não finito para offset=$offset visible=$visible", clampedOffset.isFinite())
                assertTrue("visibleCountFloat não finito para offset=$offset visible=$visible", clampedVisible.isFinite())

                val window = callNoArg(view, "janela") as Pair<*, *>
                val inicio = window.first as Int
                val fim = window.second as Int
                assertTrue("inicio negativo: $window", inicio >= 0)
                assertTrue("inicio >= fim: $window offset=$offset visible=$visible", inicio < fim)
                assertTrue("fim insuficiente: $window", fim >= 2)
                assertTrue("fim > n: $window", fim <= n)
                assertTrue("janela curta: $window offset=$offset visible=$visible", fim - inicio >= 2)
                assertTrue("inicio > fim - 2: $window", inicio <= fim - 2)
            }
        }
    }

    @Test
    fun `reversed external series is chronological before six thousand trim`() {
        val view = chartWithCandles(1)
        val n = 6005
        val base = 1_700_000_000_000L
        val invertidos = (n - 1 downTo 0)
        val opens = invertidos.map { 100.0 }
        val highs = invertidos.map { 101.0 }
        val lows = invertidos.map { 99.0 }
        val closes = invertidos.map { 100.0 }
        val volumes = invertidos.map { 1.0 }
        val times = invertidos.map { base + it * 1_000L }

        view.setCandles(opens, highs, lows, closes, volumes, times)

        @Suppress("UNCHECKED_CAST")
        val resultTimes = field(view, "times").get(view) as List<Long>
        assertEquals(6000, resultTimes.size)
        assertEquals(base + 5_000L, resultTimes.first())
        assertEquals(base + (n - 1) * 1_000L, resultTimes.last())
        assertTrue(resultTimes.zipWithNext().all { (a, b) -> a < b })
    }

    @Test
    fun `prepended history preserves camera and chronological order`() {
        val view = chartWithCandles(1)
        val inserted = 10
        val n = 100
        val base = 1_700_000_000_000L
        val existingTimes = List(n) { base + (inserted + it) * 60_000L }
        setField(view, "opens", List(n) { 100.0 })
        setField(view, "highs", List(n) { 101.0 })
        setField(view, "lows", List(n) { 99.0 })
        setField(view, "closes", List(n) { 100.0 })
        setField(view, "volumes", List(n) { 1.0 })
        setField(view, "times", existingTimes)
        setField(view, "visibleCount", 10)
        setFloat(view, "visibleCountFloat", 10f)
        setFloat(view, "offsetXCandles", 50f)
        val offsetAntes = getFloat(view, "offsetXCandles")
        val janelaAntes = callNoArg(view, "janela") as Pair<*, *>

        val antOpen = List(inserted) { 100.0 }
        val antHigh = List(inserted) { 101.0 }
        val antLow = List(inserted) { 99.0 }
        val antClose = List(inserted) { 100.0 }
        val antVol = List(inserted) { 1.0 }
        val antTimes = List(inserted) { base + it * 60_000L }
        view.anexarCandlesPassadosNoInicio(antOpen, antHigh, antLow, antClose, antVol, antTimes)

        val janelaDepois = callNoArg(view, "janela") as Pair<*, *>
        assertEquals(offsetAntes, getFloat(view, "offsetXCandles"), 0f)
        assertEquals((janelaAntes.first as Int) + inserted, janelaDepois.first as Int)
        assertEquals((janelaAntes.second as Int) + inserted, janelaDepois.second as Int)

        @Suppress("UNCHECKED_CAST")
        val resultTimes = field(view, "times").get(view) as List<Long>
        assertEquals(6000.coerceAtMost(n + inserted), resultTimes.size)
        assertTrue(resultTimes.zipWithNext().all { (a, b) -> a < b })
    }

    @Test
    fun `invalid price scale restores auto fit and resets vertical zoom`() {
        val view = chartWithCandles()
        view.measure(
            View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, 400, 300)
        setField(view, "visibleCount", 32)
        setFloat(view, "visibleCountFloat", 32f)
        setFloat(view, "zoomVertical", Float.NaN)
        setFloat(view, "offsetYPreco", Float.POSITIVE_INFINITY)
        setField(view, "precoAuto", false)
        com.seuprojeto.copilot.ui.design.ProTradingChartAddons2026.fatorZoomVerticalY = 1f

        val bitmap = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888)
        val onDraw = view.javaClass.getDeclaredMethod("onDraw", Canvas::class.java).apply { isAccessible = true }
        onDraw.invoke(view, Canvas(bitmap))

        assertEquals(1f, getFloat(view, "zoomVertical"), 0f)
        assertEquals(0f, getFloat(view, "offsetYPreco"), 0f)
    }

    @Test
    fun `chart uses no hardware clip gate and emGestoToque cannot hide content`() {
        val view = chartWithCandles()
        assertEquals(View.LAYER_TYPE_NONE, view.layerType)
        assertFalse(view.clipToOutline)

        val source = findMiniChartViewSource().readText(Charsets.UTF_8)
        assertFalse(source.contains("if (!emGestoToque"))
        assertFalse(source.contains("LAYER_TYPE_HARDWARE"))
        assertTrue(source.contains("setLayerType(android.view.View.LAYER_TYPE_NONE, null)"))
        // A única leitura de emGestoToque na renderização não pode ser usada para suprimir conteúdo.
        assertFalse(source.contains("if (!emGestoToque && flingScroller.isFinished)"))
    }

    private fun findMiniChartViewSource(): File {
        var dir = File(System.getProperty("user.dir")).absoluteFile
        repeat(6) {
            val candidate = dir.resolve("app/src/main/java/com/seuprojeto/copilot/MiniChartView.kt")
            if (candidate.isFile) return candidate
            val nested = dir.resolve("android-mascot-app/app/src/main/java/com/seuprojeto/copilot/MiniChartView.kt")
            if (nested.isFile) return nested
            dir = dir.parentFile ?: return@repeat
        }
        error("MiniChartView.kt não encontrado a partir de ${System.getProperty("user.dir")}")
    }
}
