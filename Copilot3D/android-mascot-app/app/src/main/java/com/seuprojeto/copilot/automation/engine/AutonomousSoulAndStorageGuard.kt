package com.seuprojeto.copilot.automation.engine

import android.content.Context
import android.os.Environment
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import com.seuprojeto.copilot.domain.rpg.MasterProgressionSystem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class HumorCausalMascote(val id: String, val descricao: String) {
    FOCADO("FOCADO", "Concentrado no trabalho ou mercado"),
    ORGULHOSO("ORGULHOSO", "Animado com conquista ou meta batida"),
    CAUTELOSO("CAUTELOSO", "Atento a mudança de clima ou volatilidade"),
    SERENO_NOTURNO("SERENO", "Calmo e regenerando no período noturno (RJ)"),
    COMPANHEIRO("COMPANHEIRO", "Pronto e leve no dia a dia")
}

object AutonomousSoulAndStorageGuard {

    private const val PREFS = "copilot_soul_guard_v12"

    @Volatile
    var humorAtual: HumorCausalMascote = HumorCausalMascote.COMPANHEIRO
        private set

    private var ultimoAvisoIniciativaMs: Long = 0L

    suspend fun executarPulsoAlmaEAutoLimpeza(
        context: Context,
        onIniciativaEspontanea: ((mensagem: String, falarVoz: Boolean) -> Unit)? = null
    ) = withContext(Dispatchers.IO) {
        val snap = try { BrazilianTemporalChronosEngine.obterSnapshotTemporalAtual() } catch (_: Exception) { null }
        val horaRJ = try { BrazilianTemporalChronosEngine.agoraBrasilRJ().hour } catch (_: Exception) { 12 }

        humorAtual = when {
            horaRJ == 23 || horaRJ in 0..5 -> HumorCausalMascote.SERENO_NOTURNO
            try { NotificationAndBatteryOptimizer.lerNivelBateriaPorcento(context) <= 18 } catch (_: Exception) { false } -> HumorCausalMascote.CAUTELOSO
            else -> humorAtual
        }

        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val hojeKey = snap?.dataHoraFormatada?.substring(0, 10) ?: ""
        val ultimaFaxina = prefs.getString("ultima_faxina_dia", "") ?: ""
        if (hojeKey.isNotBlank() && (ultimaFaxina != hojeKey && (horaRJ in 1..4 || ultimaFaxina.isEmpty()))) {
            try { consolidarMemoriasDoDia(context, hojeKey) } catch (_: Exception) {}
            try { executarFaxinaRigorosaDeEspaco(context) } catch (_: Exception) {}
            prefs.edit().putString("ultima_faxina_dia", hojeKey).apply()
        }

        val agoraMs = System.currentTimeMillis()
        if (agoraMs - ultimoAvisoIniciativaMs >= 45 * 60 * 1000L && horaRJ in 7..22) {
            val batPct = try { NotificationAndBatteryOptimizer.lerNivelBateriaPorcento(context) } catch (_: Exception) { 100 }
            if (batPct <= 15 && !NotificationAndBatteryOptimizer.modoEconomiaAtivo) {
                ultimoAvisoIniciativaMs = agoraMs
                val aviso = "🔋 Bateria em $batPct%. Ativei o cuidado energético para continuarmos leves."
                try { NotificationAndBatteryOptimizer.alternarModoEconomiaBateria(context) } catch (_: Exception) {}
                try { CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Iniciativa Autônoma", aviso) } catch (_: Exception) {}
                try { onIniciativaEspontanea?.invoke(aviso, false) } catch (_: Exception) {}
            }
        }
    }

    fun registrarMarcoAutobiografico(context: Context, marco: String, novoHumor: HumorCausalMascote) {
        humorAtual = novoHumor
        val snap = try { BrazilianTemporalChronosEngine.obterSnapshotTemporalAtual() } catch (_: Exception) { null }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val arr = try { JSONArray(prefs.getString("marcos_biografia_json", "[]")) } catch (_: Exception) { JSONArray() }
        arr.put(JSONObject().apply {
            put("data_rj", snap?.dataHoraFormatada ?: "")
            put("marco", marco.take(120))
        })
        val compacto = JSONArray()
        val start = (arr.length() - 30).coerceAtLeast(0)
        for (i in start until arr.length()) compacto.put(arr.get(i))
        prefs.edit().putString("marcos_biografia_json", compacto.toString()).apply()
    }

    private fun consolidarMemoriasDoDia(context: Context, dataRJ: String) {
        try {
            val workspace = File(context.filesDir, "copilot_workspace").apply { mkdirs() }
            val bioFile = File(workspace, "COPILOT_BIO.md")
            val nivel = try { MasterProgressionSystem.obterNivel(context) } catch (_: Exception) { 1 }
            val xp = try { MasterProgressionSystem.obterXpAtual(context) } catch (_: Exception) { 0 }
            val linhaSintese = "- [$dataRJ RJ] Nível $nivel ($xp XP) • Humor: ${humorAtual.id} • Ciclos sincronizados."
            val linhasAtuais = if (bioFile.exists()) bioFile.readLines(Charsets.UTF_8).takeLast(40) else emptyList()
            val novoConteudo = (listOf("# Biografia Viva do Copilot (Compacta)") +
                    linhasAtuais.filterNot { it.startsWith("#") } +
                    linhaSintese).joinToString("\n")
            bioFile.writeText(novoConteudo, Charsets.UTF_8)
        } catch (_: Exception) {}
    }

    fun executarFaxinaRigorosaDeEspaco(context: Context): String {
        var bytesLiberados = 0L
        try {
            context.cacheDir?.walkTopDown()?.forEach { f ->
                if (f.isFile) { bytesLiberados += f.length(); runCatching { f.delete() } }
            }
        } catch (_: Exception) {}
        try {
            val ckptDir = File(context.filesDir, "copilot_checkpoints")
            if (ckptDir.exists()) {
                val antigos = ckptDir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(5) ?: emptyList()
                antigos.forEach { f -> bytesLiberados += f.length(); runCatching { f.delete() } }
            }
        } catch (_: Exception) {}
        try {
            val limite24h = System.currentTimeMillis() - (24 * 60 * 60 * 1000L)
            val workspace = File(context.filesDir, "copilot_workspace")
            if (workspace.exists()) {
                workspace.walkTopDown().filter { it.isFile && it.name.endsWith(".bak") && it.lastModified() < limite24h }
                    .forEach { f -> bytesLiberados += f.length(); runCatching { f.delete() } }
            }
        } catch (_: Exception) {}
        try {
            val backupsDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "CopilotBackups")
            if (backupsDir.exists()) {
                val sobras = backupsDir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(2) ?: emptyList()
                sobras.forEach { f -> bytesLiberados += f.length(); runCatching { f.delete() } }
            }
        } catch (_: Exception) {}

        val kbLiberados = bytesLiberados / 1024L
        try { CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Auto-Faxina Concluída", "Armazenamento otimizado (${kbLiberados} KB limpos · zero inchaço).") } catch (_: Exception) {}
        return "🧹 Memória e armazenamento otimizados (${kbLiberados} KB liberados)."
    }
}
