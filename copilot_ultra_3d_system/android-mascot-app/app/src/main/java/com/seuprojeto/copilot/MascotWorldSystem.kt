/**
 * Sistema de Radar e Mapa (mundos/zonas) para o mascote flutuante (10/10).
 */
package com.seuprojeto.copilot

import android.content.Context
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class MapZone(
    val id: String,
    val name: String,
    val type: String,
    val description: String,
    val x: Float,
    val y: Float,
    val color: Int,
    val unlocked: Boolean = true
)

data class RadarPing(
    val id: String,
    val label: String,
    val kind: String,
    val severity: String,
    val distance: Float,
    val angleDeg: Float,
    val detail: String
)

object MascotWorldSystem {
    private const val PREFS = "copilot_world_map"
    private const val KEY_CUSTOM_ZONES = "custom_zones_json"

    private val DEFAULT_ZONES = listOf(
        MapZone("nucleo", "Núcleo", "home", "Centro de comando do Copilot e status geral.", 0.50f, 0.50f, 0xFF3B82F6.toInt()),
        MapZone("tarefas", "Zona de Tarefas", "tasks", "Missões, recompensas e automações.", 0.72f, 0.38f, 0xFF22C55E.toInt()),
        MapZone("mercado", "Distrito Mercado", "market", "Cotações, sinais e operações monitoradas.", 0.28f, 0.36f, 0xFFF59E0B.toInt()),
        MapZone("social", "Setor Social", "social", "Apps, mensagens e interações.", 0.68f, 0.68f, 0xFFEC4899.toInt()),
        MapZone("aprendizado", "Academia", "learning", "Memória, conhecimento e evolução.", 0.32f, 0.70f, 0xFF8B5CF6.toInt()),
        MapZone("voz", "Estúdio de Voz", "voice", "Vozes, personas e biblioteca de áudio.", 0.50f, 0.22f, 0xFF06B6D4.toInt()),
        MapZone("radar", "Torre Radar", "radar", "Varredura de eventos e alertas em tempo real.", 0.82f, 0.52f, 0xFFEF4444.toInt()),
        MapZone("sistema", "Fortaleza Sistema", "system", "Segurança, energia, permissões e saúde.", 0.18f, 0.54f, 0xFF94A3B8.toInt())
    )

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun defaultZones(): List<MapZone> = DEFAULT_ZONES

    fun zones(ctx: Context): List<MapZone> {
        val base = DEFAULT_ZONES.toMutableList()
        val raw = prefs(ctx).getString(KEY_CUSTOM_ZONES, "[]") ?: "[]"
        val arr = SafeReadingGuard.parseJsonArraySeguro(raw) ?: return base
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            base.add(
                MapZone(
                    id = o.optString("id", "custom_$i"),
                    name = o.optString("name", "Zona"),
                    type = o.optString("type", "custom"),
                    description = o.optString("description", ""),
                    x = o.optDouble("x", 0.5).toFloat().coerceIn(0f, 1f),
                    y = o.optDouble("y", 0.5).toFloat().coerceIn(0f, 1f),
                    color = o.optInt("color", 0xFF64748B.toInt()),
                    unlocked = o.optBoolean("unlocked", true)
                )
            )
        }
        return base
    }

    @Synchronized
    fun saveCustomZones(ctx: Context, custom: List<MapZone>) {
        val arr = JSONArray()
        custom.forEach { z ->
            arr.put(
                JSONObject().apply {
                    put("id", z.id)
                    put("name", z.name)
                    put("type", z.type)
                    put("description", z.description)
                    put("x", z.x.coerceIn(0f, 1f))
                    put("y", z.y.coerceIn(0f, 1f))
                    put("color", z.color)
                    put("unlocked", z.unlocked)
                }
            )
        }
        prefs(ctx).edit().putString(KEY_CUSTOM_ZONES, arr.toString()).apply()
    }

    fun scanRadar(ctx: Context, maxItems: Int = 12): List<RadarPing> {
        val appCtx = ctx.applicationContext
        val pings = ArrayList<RadarPing>(maxItems.coerceAtLeast(1))

        runCatching {
            val eventos = ScreenEventLog.snapshot().take(5)
            eventos.forEachIndexed { i, e ->
                val sev = when (e.tipo) {
                    "ADS" -> "info"
                    "MERCADO" -> "warn"
                    "TAREFA" -> "ok"
                    else -> "info"
                }
                pings.add(
                    RadarPing(
                        id = "ev_$i",
                        label = e.tipo,
                        kind = e.tipo.lowercase(Locale.ROOT),
                        severity = sev,
                        distance = (0.25f + (i * 0.12f)).coerceAtMost(0.95f),
                        angleDeg = ((i * 57) % 360).toFloat(),
                        detail = e.detalhe.take(60)
                    )
                )
            }
        }

        runCatching {
            val (feitas, total) = MissionEngine.metaDoDia(appCtx)
            val pend = (total - feitas).coerceAtLeast(0)
            pings.add(
                RadarPing(
                    "mission_daily",
                    "Missões do dia",
                    "mission",
                    if (pend == 0) "ok" else "warn",
                    if (pend == 0) 0.2f else 0.55f,
                    20f,
                    "$feitas/$total concluídas · ${MissionEngine.horasAteReset()} p/ reset"
                )
            )
        }

        runCatching {
            val tarefas = CopilotSettings.tarefasRecompensasHoje
            val ads = CopilotSettings.adsFechadosHoje
            pings.add(RadarPing("tasks", "Tarefas/Recompensas", "task", "ok", 0.4f, 120f, "Recompensas hoje: $tarefas"))
            pings.add(RadarPing("ads", "Anúncios fechados", "alert", "info", 0.5f, 210f, "Fechados hoje: $ads"))
        }

        runCatching {
            val foco = PlanoMissoes.passoAtual(appCtx)
            if (foco.isNotBlank()) {
                pings.add(RadarPing("plan", "Plano ao vivo", "task", "warn", 0.35f, 300f, foco.take(60)))
            }
        }

        runCatching {
            pings.add(
                RadarPing(
                    "voice",
                    "Voz/Persona",
                    "voice",
                    "info",
                    0.3f,
                    75f,
                    "Persona: ${CopilotSettings.voicePersona.rotulo} · Voz ativa: ${if (CopilotSettings.vozAtiva) "sim" else "não"}"
                )
            )
        }

        return pings.take(maxItems.coerceAtLeast(1))
    }

    fun mapSummary(ctx: Context): String {
        val appCtx = ctx.applicationContext
        val z = zones(appCtx)
        val unlocked = z.count { it.unlocked }
        val pings = scanRadar(appCtx)
        return "Mapa: ${z.size} zonas ($unlocked desbloqueadas) · Radar: ${pings.size} sinais ativos"
    }
}
