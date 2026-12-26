package com.seuprojeto.copilot.automation.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartCommandIntentParserTest {

    @Test
    fun normalizaComandosNaturaisEmPortugues() {
        assertEquals("", SmartCommandIntentParser.normalizarComandoNatural("   "))
        assertEquals("/ajuda", SmartCommandIntentParser.normalizarComandoNatural("o que você faz"))
        assertEquals("/git status", SmartCommandIntentParser.normalizarComandoNatural("meu repositório"))
        assertEquals("/img dragao dourado", SmartCommandIntentParser.normalizarComandoNatural("crie uma imagem de um dragao dourado"))
        assertEquals("/canvas script criar script ema 50", SmartCommandIntentParser.normalizarComandoNatural("criar script ema 50"))
        assertEquals("/search cotacao bitcoin", SmartCommandIntentParser.normalizarComandoNatural("pesquise cotacao bitcoin"))
        assertEquals("/calc (10 + 5) * 2", SmartCommandIntentParser.normalizarComandoNatural("quanto é (10 + 5) * 2"))
        assertEquals("/backup", SmartCommandIntentParser.normalizarComandoNatural("fazer backup"))
        assertTrue(SmartCommandIntentParser.normalizarComandoNatural("criar app de tarefas").startsWith("/criarapp "))
    }
}
