package com.seuprojeto.copilot.domain.rpg

import android.content.Context
import org.robolectric.RuntimeEnvironment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Valida a curva de progressao de 25 niveis, o limite tatico de 3 habilidades
 * e os contadores auditaveis do MasterProgressionSystem.
 */
@RunWith(RobolectricTestRunner::class)
class MasterProgressionTest {

    private val PREFS = "copilot_master_progression_v6"

    @Before
    fun setUp() {
        val ctx = RuntimeEnvironment.getApplication()
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun estadoInicialENivel1XpZero() {
        val ctx = RuntimeEnvironment.getApplication()
        assertEquals(1, MasterProgressionSystem.obterNivel(ctx))
        assertEquals(0, MasterProgressionSystem.obterXpAtual(ctx))
        assertTrue(MasterProgressionSystem.obterPatenteAtual(ctx).titulo.isNotBlank())
    }

    @Test
    fun turnoCompletoSobeDeNivelEJContadorAuditavel() {
        val ctx = RuntimeEnvironment.getApplication()
        repeat(5) { MasterProgressionSystem.processarEventoReal(ctx, MasterProgressionSystem.EventoReal.TURNO_COMPLETO) }
        assertEquals(5, MasterProgressionSystem.obterValorContador(ctx, "cnt_turnos"))
        // 5 turnos x 60 XP = 300 XP > 250 necessarios para o nivel 2
        assertTrue("esperava nivel >= 2 apos 5 turnos", MasterProgressionSystem.obterNivel(ctx) >= 2)
        assertTrue(MasterProgressionSystem.obterNivel(ctx) <= 25)
    }

    @Test
    fun habilidadesLimitadasA3Simultaneas() {
        val ctx = RuntimeEnvironment.getApplication()
        // Equipa 3 habilidades - deve aceitar
        assertTrue(MasterProgressionSystem.alternarHabilidadeEquipada(ctx, "SK_FOCO_XP"))
        assertTrue(MasterProgressionSystem.alternarHabilidadeEquipada(ctx, "SK_RADAR_PRO"))
        assertTrue(MasterProgressionSystem.alternarHabilidadeEquipada(ctx, "SK_VOZ_ULTRA"))
        // 4a habilidade diferente deve ser recusada
        assertTrue(!MasterProgressionSystem.alternarHabilidadeEquipada(ctx, "SK_TRADER_EDGE"))
        assertEquals(3, MasterProgressionSystem.obterHabilidadesEquipadas(ctx).size)
        // Depois de desequipar uma, pode equipar outra
        assertTrue(MasterProgressionSystem.alternarHabilidadeEquipada(ctx, "SK_FOCO_XP"))
        assertTrue(MasterProgressionSystem.alternarHabilidadeEquipada(ctx, "SK_TRADER_EDGE"))
        assertEquals(3, MasterProgressionSystem.obterHabilidadesEquipadas(ctx).size)
    }

    @Test
    fun conquistasDesbloqueiamPorContadorReal() {
        val ctx = RuntimeEnvironment.getApplication()
        val conquista = MasterProgressionSystem.CONQUISTAS.firstOrNull { it.contadorKey == "cnt_turnos" }
        if (conquista != null) {
            repeat(conquista.metaNumerica) {
                MasterProgressionSystem.processarEventoReal(ctx, MasterProgressionSystem.EventoReal.TURNO_COMPLETO)
            }
            assertTrue(MasterProgressionSystem.obterIdsConquistasDesbloqueadas(ctx).contains(conquista.id))
        } else {
            // Sem conquista definida para turnos - apenas garante ausencia de crash
            repeat(3) { MasterProgressionSystem.processarEventoReal(ctx, MasterProgressionSystem.EventoReal.TURNO_COMPLETO) }
        }
    }
}
