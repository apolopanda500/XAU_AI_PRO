package com.seuprojeto.copilot.domain.rpg

import android.content.Context
import android.os.SystemClock
import com.seuprojeto.copilot.MascotOverlayService
import com.seuprojeto.copilot.automation.engine.BrazilianTemporalChronosEngine
import com.seuprojeto.copilot.automation.engine.RealtimeNotificationCommandCenter
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import com.seuprojeto.copilot.ui.design.LevelEvolution3DVisualSystem
import org.json.JSONArray
import org.json.JSONObject

data class RigVirtualItem(
    val id: String,
    val nome: String,
    val poderBaseGhz: Int,
    val custoCp: Int,
    val raridade: String
)

data class EstadoRollerCoinHud(
    val nivel: Int,
    val xpAtualNoNivel: Int,
    val xpMetaNivel: Int,
    val pctNivel: Int,
    val poderTotalFormatado: String,
    val poderPermanenteGhz: Int,
    val poderTemporarioGhz: Int,
    val bateriaPct: Int,
    val computePoints: Int,
    val streakDias: Int,
    val minutosUsoHoje: Int,
    val rigsEquipadosIds: List<String>,
    val estagioVisualNome: String
)

object RollerCoinStyleRackAndXpEngine {

    private const val PREFS_RC = "copilot_rollercoin_xp_v13"
    private const val COOLDOWN_ACAO_MS = 20_000L

    @Volatile private var ultimoCreditoAcaoMs = 0L
    @Volatile private var ultimoHeartbeatUsoMs = 0L
    private val travaCredito = Any()

    val CATALOGO_RIGS = listOf(
        // Bancada Alpha (Slots 1 a 4)
        RigVirtualItem("RIG_NANO", "Reator Pulse 3D", 15_000, 0, "3D"),                // 15.00 TH/s
        RigVirtualItem("RIG_TURBO", "Turbina Dual-Core X", 85_000, 300, "3D+"),         // 85.00 TH/s
        RigVirtualItem("RIG_QUANTUM", "Matriz Quântica 3D", 350_000, 950, "Quântico"),  // 350.00 TH/s
        RigVirtualItem("RIG_TESSERACT", "Núcleo Tesseract 4D", 1_200_000, 2_200, "4D"), // 1.20 PH/s
        // Bancada Ômega (Slots 5 a 8)
        RigVirtualItem("RIG_VORTEX", "Vórtice Estelar 4D", 3_500_000, 4_500, "4D+"),    // 3.50 PH/s
        RigVirtualItem("RIG_PHOTON", "Forja Fotônica 5D", 9_000_000, 8_000, "5D"),      // 9.00 PH/s
        RigVirtualItem("RIG_ASTRAL", "Portal Astral 5D", 25_000_000, 14_000, "5D+"),    // 25.00 PH/s
        RigVirtualItem("RIG_OMEGA", "Singularidade Ômega 6D", 80_000_000, 25_000, "6D") // 80.00 PH/s
    )

    fun calcularMetaXpParaNivel(nivel: Int): Int {
        val n = nivel.coerceAtLeast(1)
        return 250 + ((n - 1) * (n - 1) * 150)
    }

    fun calcularProgressoReal(xpTotal: Int): Triple<Int, Int, Int> {
        var nivel = 1
        var restante = xpTotal.coerceAtLeast(0)
        while (true) {
            val meta = calcularMetaXpParaNivel(nivel)
            if (restante < meta) {
                return Triple(nivel, restante, meta)
            }
            restante -= meta
            nivel++
        }
    }

    fun garantirEstadoInicial(context: Context) {
        val sp = context.getSharedPreferences(PREFS_RC, Context.MODE_PRIVATE)
        if (!sp.getBoolean("inicializado_rc", false)) {
            val rigsIniciais = JSONArray().put("RIG_NANO").toString()
            val hoje = obterDataHojeRj()
            sp.edit()
                .putBoolean("inicializado_rc", true)
                .putString("rigs_possuidos_json", rigsIniciais)
                .putString("rigs_equipados_json", rigsIniciais)
                .putInt("bateria_pct", 100)
                .putInt("compute_points", 0)
                .putInt("streak_dias", 1)
                .putString("ultimo_dia_recarga_rj", hoje)
                .putString("boosts_ativos_json", "[]")
                .apply()
        }
        atualizarDecaimentoDiarioBateria(context)
    }

    private fun obterDataHojeRj(): String {
        return BrazilianTemporalChronosEngine.obterSnapshotTemporalAtual()
            .dataHoraFormatada.substringBefore(" ")
    }

    private fun atualizarDecaimentoDiarioBateria(context: Context) {
        val sp = context.getSharedPreferences(PREFS_RC, Context.MODE_PRIVATE)
        val hoje = obterDataHojeRj()
        val ultimoDia = sp.getString("ultimo_dia_recarga_rj", hoje) ?: hoje
        if (ultimoDia != hoje && !sp.getBoolean("decaimento_aplicado_$hoje", false)) {
            val batAtual = (sp.getInt("bateria_pct", 100) - 20).coerceAtLeast(20)
            sp.edit()
                .putInt("bateria_pct", batAtual)
                .putBoolean("decaimento_aplicado_$hoje", true)
                .apply()
        }
    }

    @Synchronized
    fun registrarTempoUsoAtivo(context: Context) {
        garantirEstadoInicial(context)
        val agora = SystemClock.elapsedRealtime()
        if (ultimoHeartbeatUsoMs == 0L) {
            ultimoHeartbeatUsoMs = agora
            return
        }
        val diffMs = agora - ultimoHeartbeatUsoMs
        if (diffMs >= 60_000L) {
            val minsGanhos = (diffMs / 60_000L).toInt().coerceAtMost(5)
            ultimoHeartbeatUsoMs = agora

            val sp = context.getSharedPreferences(PREFS_RC, Context.MODE_PRIVATE)
            val hoje = obterDataHojeRj()
            val chaveMinHoje = "min_uso_$hoje"
            val minAnterior = sp.getInt(chaveMinHoje, 0)
            val minNovo = minAnterior + minsGanhos
            sp.edit().putInt(chaveMinHoje, minNovo).apply()

            if ((minNovo / 5) > (minAnterior / 5)) {
                registrarAtividadeComPoder(
                    context = context,
                    nomeAcao = "Uso Contínuo (${minNovo}m hoje)",
                    poderBonusGhz = 80,
                    xpBase = 5,
                    cpGanho = 5,
                    ignorarCooldown = true
                )
            }
        }
    }

    @Synchronized
    fun recarregarEnergiaDiaria(context: Context): String {
        garantirEstadoInicial(context)
        val sp = context.getSharedPreferences(PREFS_RC, Context.MODE_PRIVATE)
        val hoje = obterDataHojeRj()
        val ultimoDiaRecarga = sp.getString("ultimo_dia_recarga_rj", "") ?: ""
        val jaRecarregouHoje = (ultimoDiaRecarga == hoje && sp.getInt("bateria_pct", 100) == 100)

        if (jaRecarregouHoje) {
            return "Energia já está em 100% hoje. Continue usando o Copilot para evoluir."
        }

        val novoStreak = if (ultimoDiaRecarga != hoje) sp.getInt("streak_dias", 1) + 1 else sp.getInt("streak_dias", 1)
        val novosCp = sp.getInt("compute_points", 0) + 15

        sp.edit()
            .putInt("bateria_pct", 100)
            .putInt("streak_dias", novoStreak)
            .putInt("compute_points", novosCp)
            .putString("ultimo_dia_recarga_rj", hoje)
            .apply()

        MasterProgressionSystem.adicionarXp(context, 15, "Presença Diária (${novoStreak}d)")
        CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Energia Recarregada", "Streak: ${novoStreak}d · +15 XP")
        return "Energia restaurada para 100%! Streak: ${novoStreak} dia(s) · +15 XP."
    }

    fun registrarAtividadeComPoder(
        context: Context,
        nomeAcao: String,
        poderBonusGhz: Int,
        xpBase: Int,
        cpGanho: Int,
        ignorarCooldown: Boolean = false
    ): String {
        garantirEstadoInicial(context)
        val agoraElapsed = SystemClock.elapsedRealtime()
        val sp = context.getSharedPreferences(PREFS_RC, Context.MODE_PRIVATE)
        val agora = System.currentTimeMillis()
        val expiraEm = agora + (24L * 60L * 60L * 1000L)

        // Cooldown + crédito de CP/boost em uma seção crítica curta: dois turnos
        // concorrentes (UI + daemon) não podem creditar a mesma ação duas vezes.
        val (xpFinal, cpFinal) = synchronized(travaCredito) {
            if (!ignorarCooldown && (agoraElapsed - ultimoCreditoAcaoMs) < COOLDOWN_ACAO_MS) {
                return ""
            }
            ultimoCreditoAcaoMs = agoraElapsed

            val arr = JSONArray(sp.getString("boosts_ativos_json", "[]"))
            val limpo = JSONArray()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                if (obj.optLong("expira_ms", 0L) > agora) limpo.put(obj)
            }
            limpo.put(JSONObject().put("ghz", poderBonusGhz).put("expira_ms", expiraEm))

            val batPct = sp.getInt("bateria_pct", 100)
            val multiplicadorBat = (batPct / 100f).coerceIn(0.2f, 1.0f)
            var xpCalculado = (xpBase * multiplicadorBat).toInt().coerceAtLeast(1)
            var cpCalculado = cpGanho
            val dist = context.getSharedPreferences("copilot_ui_prefs", Context.MODE_PRIVATE)
                .getString("power_distribution", "50% XP / 50% CP") ?: "50% XP / 50% CP"
            when (dist) {
                "100% XP 3D" -> { xpCalculado += cpCalculado; cpCalculado = 0 }
                "100% CP Rigs" -> { cpCalculado += xpCalculado; xpCalculado = 0 }
                else -> { /* 50/50 */ }
            }
            xpCalculado = xpCalculado.coerceAtLeast(0)
            val novosCp = sp.getInt("compute_points", 0) + cpCalculado

            sp.edit()
                .putString("boosts_ativos_json", limpo.toString())
                .putInt("compute_points", novosCp)
                .apply()

            xpCalculado to cpCalculado
        }

        val xpAntes = MasterProgressionSystem.obterXpTotalVida(context)
        val (nivelAntes, _, _) = calcularProgressoReal(xpAntes)

        // Distribuição "100% CP Rigs" zera o XP: não concede XP fantasma de 1.
        if (xpFinal > 0) {
            MasterProgressionSystem.adicionarXp(context, xpFinal, nomeAcao)
        }

        val xpDepois = MasterProgressionSystem.obterXpTotalVida(context)
        val (nivelDepois, _, _) = calcularProgressoReal(xpDepois)
        val hud = obterEstadoHud(context)

        if (nivelDepois > nivelAntes) {
            runCatching { MascotOverlayService.instance?.aplicarConfiguracoes() }
            RealtimeNotificationCommandCenter.atualizarProgressoEmTempoReal(
                context,
                "LEVEL UP! Nível $nivelDepois (${hud.estagioVisualNome})",
                "Evolução conquistada pelo uso diário · ${hud.poderTotalFormatado}",
                100
            )
            return "LEVEL UP! Nível $nivelDepois (${hud.estagioVisualNome})! (+$xpFinal XP · ${hud.xpAtualNoNivel}/${hud.xpMetaNivel} XP)"
        }

        return "+$xpFinal XP (${hud.xpAtualNoNivel}/${hud.xpMetaNivel} XP · ${hud.pctNivel}%) · +$cpFinal CP"
    }

    fun desbloquearOuEquiparRig(context: Context, rigId: String): String {
        garantirEstadoInicial(context)
        val rig = CATALOGO_RIGS.firstOrNull { it.id == rigId } ?: return "Rig não encontrado."
        val sp = context.getSharedPreferences(PREFS_RC, Context.MODE_PRIVATE)

        val possuidos = lerListaStringsSeguro(sp.getString("rigs_possuidos_json", "[]")).toMutableSet()
        val equipados = lerListaStringsSeguro(sp.getString("rigs_equipados_json", "[]")).toMutableList()
        if (!possuidos.contains(rig.id)) {
            val cpAtual = sp.getInt("compute_points", 0)
            if (cpAtual < rig.custoCp) {
                return "Faltam ${rig.custoCp - cpAtual} CP para desbloquear ${rig.nome} (use o Copilot no dia a dia para acumular CP)."
            }
            possuidos.add(rig.id)
            sp.edit().putInt("compute_points", cpAtual - rig.custoCp).apply()
        }
        if (!equipados.contains(rig.id)) {
            if (equipados.size >= 8) equipados.removeAt(0)
            equipados.add(rig.id)
        }
        sp.edit()
            .putString("rigs_possuidos_json", JSONArray(possuidos.toList()).toString())
            .putString("rigs_equipados_json", JSONArray(equipados).toString())
            .apply()
        val hud = obterEstadoHud(context)
        return "${rig.nome} (+${rig.poderBaseGhz} GH/s) equipado no Rack! Poder Total: ${hud.poderTotalFormatado}"
    }

    /** Rigs já adquiridos (persistidos em SharedPreferences). */
    fun listarRigsPossuidos(context: Context): List<String> {
        garantirEstadoInicial(context)
        val sp = context.getSharedPreferences(PREFS_RC, Context.MODE_PRIVATE)
        return lerListaStringsSeguro(sp.getString("rigs_possuidos_json", "[\"RIG_NANO\"]"))
    }

    /**
     * Alias semântico de [desbloquearOuEquiparRig] usado pela aba Arena e pelo
     * RpgConstellationTreeView: compra com CP quando ainda não possui, equipa
     * quando possui (máximo de 8 slots nas bancadas Alpha + Ômega).
     */
    fun comprarOuEquiparRig(context: Context, rigId: String): String =
        desbloquearOuEquiparRig(context, rigId)

    fun obterEstadoHud(context: Context): EstadoRollerCoinHud {
        garantirEstadoInicial(context)
        val sp = context.getSharedPreferences(PREFS_RC, Context.MODE_PRIVATE)
        val agora = System.currentTimeMillis()
        val hoje = obterDataHojeRj()
        val equipados = lerListaStringsSeguro(sp.getString("rigs_equipados_json", "[\"RIG_NANO\"]"))
        val poderPerm = equipados.sumOf { id -> CATALOGO_RIGS.firstOrNull { it.id == id }?.poderBaseGhz ?: 0 }
        var poderTemp = 0
        val arr = runCatching { JSONArray(sp.getString("boosts_ativos_json", "[]")) }.getOrDefault(JSONArray())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            if (obj.optLong("expira_ms", 0L) > agora) {
                poderTemp += obj.optInt("ghz", 0)
            }
        }
        val batPct = sp.getInt("bateria_pct", 100)
        val xpTotal = MasterProgressionSystem.obterXpTotalVida(context)
        val (nivel, xpNoNivel, metaNivel) = calcularProgressoReal(xpTotal)
        val pctNivel = if (metaNivel > 0) ((xpNoNivel * 100) / metaNivel).coerceIn(0, 100) else 0
        val streakDias = sp.getInt("streak_dias", 1)
        val multDimensional = 1.0 + (nivel * 0.35) + (streakDias * 0.15)
        val poderTotalGhz = (((poderPerm + poderTemp) * (batPct / 100f)) * multDimensional).toLong()
        val poderStr = when {
            poderTotalGhz >= 1_000_000_000_000L -> "%.2f ZH/s".format(poderTotalGhz / 1_000_000_000_000.0)
            poderTotalGhz >= 1_000_000_000L -> "%.2f EH/s".format(poderTotalGhz / 1_000_000_000.0)
            poderTotalGhz >= 1_000_000L -> "%.2f PH/s".format(poderTotalGhz / 1_000_000.0)
            poderTotalGhz >= 1_000L -> "%.2f TH/s".format(poderTotalGhz / 1_000.0)
            else -> "$poderTotalGhz GH/s"
        }
        val estagio = LevelEvolution3DVisualSystem.obterEstagioPorNivel(nivel)
        return EstadoRollerCoinHud(
            nivel = nivel,
            xpAtualNoNivel = xpNoNivel,
            xpMetaNivel = metaNivel,
            pctNivel = pctNivel,
            poderTotalFormatado = poderStr,
            poderPermanenteGhz = poderPerm,
            poderTemporarioGhz = poderTemp,
            bateriaPct = batPct,
            computePoints = sp.getInt("compute_points", 0),
            streakDias = streakDias,
            minutosUsoHoje = sp.getInt("min_uso_$hoje", 0),
            rigsEquipadosIds = equipados,
            estagioVisualNome = estagio.nomeEstilo
        )
    }

    private fun jsonParaLista(jsonStr: String?): List<String> {
        return lerListaStringsSeguro(jsonStr)
    }

    /** Le um JSONArray de strings sem estourar se o conteúdo estiver corrompido. */
    private fun lerListaStringsSeguro(raw: String?): List<String> {
        val arr = runCatching { JSONArray(raw ?: "[]") }.getOrDefault(JSONArray())
        return List(arr.length()) { i -> arr.optString(i) }.filter { it.isNotBlank() }
    }
}
