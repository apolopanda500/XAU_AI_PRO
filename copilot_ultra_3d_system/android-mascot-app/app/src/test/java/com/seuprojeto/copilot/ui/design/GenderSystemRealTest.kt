package com.seuprojeto.copilot.ui.design

import android.content.Context
import com.seuprojeto.copilot.CopilotSettings
import com.seuprojeto.copilot.GeneroMascote
import com.seuprojeto.copilot.MascotGender
import com.seuprojeto.copilot.MascotRpgEngine
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * Testes reais do sistema de genero do mascote (Plano v11.0.0-master - Fase 2, Agente A).
 *
 * Valida a alternancia via enum GeneroMascote nas duplas direcionais
 * (Masculino <-> Feminino), a persistencia na fonte canonica (CopilotSettings.genero)
 * e a sincronizacao imediata com o MascotRpgEngine (skin por genero).
 */
@RunWith(RobolectricTestRunner::class)
class GenderSystemRealTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
    }

    @Test
    fun obterGeneroAtualRetornaMasculinoPorPadrao() {
        assertEquals(GeneroMascote.MASCULINO, GenderSystemReal.obterGeneroAtual(context))
    }

    @Test
    fun trocaGeneroBidirecionalFemininoParaMasculino() {
        GenderSystemReal.definirGeneroReal(context, GeneroMascote.FEMININO)
        assertEquals(GeneroMascote.FEMININO, GenderSystemReal.obterGeneroAtual(context))
        assertEquals("feminino", CopilotSettings.genero)

        GenderSystemReal.definirGeneroReal(context, GeneroMascote.MASCULINO)
        assertEquals(GeneroMascote.MASCULINO, GenderSystemReal.obterGeneroAtual(context))
        assertEquals("masculino", CopilotSettings.genero)
    }

    @Test
    fun definirGeneroRealSincronizaSkinNoRpgEngine() {
        GenderSystemReal.definirGeneroReal(context, GeneroMascote.FEMININO)
        assertEquals(MascotGender.FEMININE, MascotRpgEngine.getSelectedGender(context))

        GenderSystemReal.definirGeneroReal(context, GeneroMascote.MASCULINO)
        assertEquals(MascotGender.MASCULINE, MascotRpgEngine.getSelectedGender(context))
    }
}
