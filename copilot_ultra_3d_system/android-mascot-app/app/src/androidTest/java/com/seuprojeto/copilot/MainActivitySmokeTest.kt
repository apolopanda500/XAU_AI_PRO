package com.seuprojeto.copilot

import android.content.Context
import android.view.View
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.ActivityTestRule
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicReference

/**
 * Smoke test instrumentado — regressao do crash historico da Arena
 * (`IllegalStateException: The specified child already has a parent`).
 *
 * Nao usa UiAutomator nem Espresso: neste aparelho o UiAutomator registra um
 * UiAutomationService separado (conflito com o `am instrument`) e o Espresso
 * exige main thread idle (o app faz trabalho continuo na criacao). Os cliques
 * sao feitos com `View.performClick()` na propria main thread.
 *
 * Pre-requisito do aparelho: permissao de sobreposicao liberada para o pacote
 * (`adb shell appops set com.seuprojeto.copilot SYSTEM_ALERT_WINDOW allow`).
 */
@RunWith(AndroidJUnit4::class)
class MainActivitySmokeTest {

    @get:Rule
    val activityRule = ActivityTestRule(MainActivity::class.java, false, false)

    private val abas = listOf("Núcleo", "Arena", "Terminal", "Mercado", "Ajustes")

    @Before
    fun prepararOnboarding() {
        val inst = InstrumentationRegistry.getInstrumentation()

        // O connectedAndroidTest reinstala o app e zera o appops. Sem sobreposicao
        // a MainActivity redireciona para o onboarding antes de montar as abas.
        inst.uiAutomation.executeShellCommand(
            "appops set com.seuprojeto.copilot SYSTEM_ALERT_WINDOW allow"
        ).close()

        // Sem este flag a MainActivity tambem redireciona para o onboarding.
        inst.targetContext
            .getSharedPreferences("copilot_prefs", Context.MODE_PRIVATE)
            .edit().putBoolean("onboarding_completed", true).commit()
    }

    /**
     * Percorre todas as abas e reabre a Arena varias vezes. Uma unica launch evita
     * o timeout do `startActivitySync` quando a fila do app esta ocupada.
     */
    @Test
    fun smokeNavegacaoEArena() {
        val activity = activityRule.launchActivity(null)

        abas.forEach { rotulo ->
            tocar(activity.window.decorView, rotulo)
            Thread.sleep(250)
        }
        check(!activity.isDestroyed) { "Activity foi destruida ao percorrer as abas" }

        // Regressao direta: buildAparenciaClassesCard() chamado repetidamente.
        repeat(3) {
            tocar(activity.window.decorView, "Arena")
            Thread.sleep(250)
        }
        check(!activity.isDestroyed) { "Activity foi destruida ao reabrir a Arena" }
    }

    private fun tocar(raiz: View, rotulo: String) {
        val encontrada = AtomicReference<View>()
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            encontrada.set(buscarPorTexto(raiz, rotulo))
        }
        val view = encontrada.get()
        check(view != null) { "Aba $rotulo nao encontrada na hierarquia" }
        InstrumentationRegistry.getInstrumentation().runOnMainSync { view.performClick() }
    }

    private fun buscarPorTexto(view: View, rotulo: String): View? {
        if (view is TextView &&
            view.text?.toString()?.trim()?.equals(rotulo, ignoreCase = true) == true
        ) return view
        if (view is android.view.ViewGroup) {
            for (i in 0 until view.childCount) {
                val filha = buscarPorTexto(view.getChildAt(i), rotulo)
                if (filha != null) return filha
            }
        }
        return null
    }
}
