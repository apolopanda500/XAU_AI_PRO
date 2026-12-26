package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.view.View
import android.widget.LinearLayout
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ResizablePaneAndSubIndicatorEngineTest {

    @Test
    fun `recreating handle keeps only one handle per layout key`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bar = LinearLayout(context)
        val target = View(context)
        bar.addView(target)
        val chaveLayout = "mercado_chart_principal_test"

        val primeira = ResizablePaneAndSubIndicatorEngine.criarAlcaArrastavelVertical(
            context = context,
            chaveLayout = chaveLayout,
            targetView = target,
            padraoDp = 295,
            minDp = 180,
            maxDp = 620
        )
        bar.addView(primeira)
        val handleTag = primeira.tag

        val segunda = ResizablePaneAndSubIndicatorEngine.criarAlcaArrastavelVertical(
            context = context,
            chaveLayout = chaveLayout,
            targetView = target,
            padraoDp = 295,
            minDp = 180,
            maxDp = 620
        )
        bar.addView(segunda)

        val alcas = (0 until bar.childCount)
            .map { bar.getChildAt(it) }
            .filter { it.tag == handleTag }

        assertEquals(1, alcas.size)
        assertSame(segunda, alcas.single())
    }

    @Test
    fun `handle has one visual grip and non clickable child`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bar = LinearLayout(context)
        val target = View(context)
        bar.addView(target)

        val handle = ResizablePaneAndSubIndicatorEngine.criarAlcaArrastavelVertical(
            context = context,
            chaveLayout = "mercado_chart_principal_test_single_grip",
            targetView = target,
            padraoDp = 295,
            minDp = 180,
            maxDp = 620
        )

        assertEquals(1, handle.childCount)
        assertEquals(false, handle.getChildAt(0).isClickable)
        assertEquals(false, handle.getChildAt(0).isFocusable)
    }
}
