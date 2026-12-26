package com.seuprojeto.copilot.data.memory

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SafeReadingGuardTest {

    @Test
    fun parseJsonSeguroRejeitaHtmlEAceitaJsonValido() {
        assertNull(SafeReadingGuard.parseJsonSeguro(null))
        assertNull(SafeReadingGuard.parseJsonSeguro(""))
        assertNull(SafeReadingGuard.parseJsonSeguro("<html><body>502 Bad Gateway</body></html>"))

        val obj = SafeReadingGuard.parseJsonSeguro(")]}',\n{\"status\":\"online\",\"versao\":13}")
        assertNotNull(obj)
        assertEquals("online", obj!!.optString("status"))
        assertEquals(13, obj.optInt("versao"))

        val arr = SafeReadingGuard.parseJsonArraySeguro("[1, 2, 3]")
        assertNotNull(arr)
        assertEquals(3, arr!!.length())
        assertNull(SafeReadingGuard.parseJsonArraySeguro("{\"nao\":\"array\"}"))
    }

    @Test
    fun tryComLeituraExecutaBlocoSemBloqueio() {
        val res = SafeReadingGuard.tryComLeitura { 42 }
        assertEquals(42, res)
    }
}
