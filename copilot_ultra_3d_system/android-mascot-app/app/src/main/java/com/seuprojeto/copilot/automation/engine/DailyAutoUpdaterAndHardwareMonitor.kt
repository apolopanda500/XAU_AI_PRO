package com.seuprojeto.copilot.automation.engine

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.Process
import android.os.StatFs
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class TemaTerminalIde(
    val id: String,
    val nome: String,
    val fundoHex: String,
    val textoHex: String,
    val destaqueHex: String,
    val erroHex: String
)

object DailyAutoUpdaterAndHardwareMonitor {

    private const val PREFS = "copilot_daily_sync_v11"

    val TEMAS_TERMINAL = listOf(
        TemaTerminalIde("CYBER_DARK", "Cyber Dark", "#070B14", "#E2E8F0", "#00E5FF", "#FF5252"),
        TemaTerminalIde("MATRIX_GREEN", "Matrix Green", "#040D07", "#B9F6CA", "#00E676", "#FF1744"),
        TemaTerminalIde("DRACULA_PRO", "Dracula Pro", "#13111C", "#F8F8F2", "#BD93F9", "#FF5555"),
        TemaTerminalIde("AMBER_RETRO", "Amber Console", "#0F0A04", "#FFE082", "#FFB300", "#FF3D00")
    )

    @Volatile
    var temaTerminalAtual: TemaTerminalIde = TEMAS_TERMINAL.first()
        private set

    fun alternarTemaTerminal(context: Context, idTema: String? = null): TemaTerminalIde {
        val idxAtual = TEMAS_TERMINAL.indexOfFirst { it.id == temaTerminalAtual.id }
        val proximo = if (idTema != null) {
            TEMAS_TERMINAL.firstOrNull { it.id == idTema } ?: TEMAS_TERMINAL.first()
        } else {
            TEMAS_TERMINAL[((idxAtual + 1) % TEMAS_TERMINAL.size + TEMAS_TERMINAL.size) % TEMAS_TERMINAL.size]
        }
        temaTerminalAtual = proximo
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString("tema_terminal", proximo.id).apply()
        return proximo
    }

    suspend fun sincronizarCatalogoDiarioSeNecessario(
        context: Context,
        urlHub: String = UnifiedEcosystemRouter.URL_HUB_PRODUCAO,
        forcarAgora: Boolean = false
    ): List<JSONObject> = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val hoje = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val ultimaSync = prefs.getString("ultima_sync_catalogo", "")
        if (!forcarAgora && ultimaSync == hoje) {
            val salvo = prefs.getString("catalogo_json", "[]") ?: "[]"
            return@withContext converterArrayParaLista(JSONArray(salvo))
        }
        var connRef: HttpURLConnection? = null
        try {
            val endpoint = "${urlHub.trimEnd('/')}/ai/free-catalog${if (forcarAgora) "?forcar=true" else ""}"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 10000
            }.also { connRef = it }
            if (conn.responseCode == 200) {
                val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                val arr = json.optJSONArray("modelos") ?: JSONArray()
                if (arr.length() > 0) {
                    prefs.edit().putString("ultima_sync_catalogo", hoje).putString("catalogo_json", arr.toString()).apply()
                    return@withContext converterArrayParaLista(arr)
                }
            }
        } catch (_: Exception) {} finally { runCatching { connRef?.disconnect() } }
        val cache = prefs.getString("catalogo_json", "[]") ?: "[]"
        converterArrayParaLista(JSONArray(cache))
    }

    fun obterProximaChaveConta(context: Context, provedor: String): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString("contas_$provedor", "") ?: ""
        val listaChaves = raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (listaChaves.isEmpty()) return ""
        val indice = prefs.getInt("idx_conta_$provedor", 0) % listaChaves.size
        return listaChaves[indice]
    }

    fun rotacionarContaPorLimite(context: Context, provedor: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val atual = prefs.getInt("idx_conta_$provedor", 0)
        prefs.edit().putInt("idx_conta_$provedor", atual + 1).apply()
    }

    fun lerTelemetriaHardwareCompacta(context: Context): String {
        val app = context.applicationContext
        val am = app.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = am?.getProcessMemoryInfo(intArrayOf(Process.myPid()))?.firstOrNull()
        val ramPssMb = (memInfo?.totalPss ?: 0) / 1024
        val mem = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(mem)
        val ramTotalMb = (mem.totalMem / (1024 * 1024)).toInt()
        val ramAvailMb = (mem.availMem / (1024 * 1024)).toInt()
        val cpuPct = lerCargaCpuProcesso()
        val cores = Runtime.getRuntime().availableProcessors()
        val heapUsedMb = (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / (1024 * 1024)
        val heapMaxMb = Runtime.getRuntime().maxMemory() / (1024 * 1024)
        val uptimeMin = SystemClock.elapsedRealtime() / 60000
        val storage = try {
            val s = StatFs(Environment.getDataDirectory().path)
            val totalGb = (s.blockCountLong * s.blockSizeLong) / (1024 * 1024 * 1024)
            val freeGb = (s.availableBlocksLong * s.blockSizeLong) / (1024 * 1024 * 1024)
            "${freeGb}GB livre / ${totalGb}GB"
        } catch (_: Exception) { "n/d" }
        val thermal = try {
            val z = File("/sys/class/thermal")
            val temps = z.listFiles()?.filter { it.name.startsWith("thermal_zone") }
                ?.mapNotNull { tz -> runCatching { File(tz, "temp").readText().trim().toInt() / 1000 }.getOrNull() }
                ?.filter { it in 10..90 } ?: emptyList()
            if (temps.isNotEmpty()) "${temps.maxOrNull()}C" else "n/d"
        } catch (_: Exception) { "n/d" }
        val rede = try {
            val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
            val net = cm?.activeNetwork
            val caps = cm?.getNetworkCapabilities(net)
            when {
                caps == null -> "offline"
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) -> "Celular"
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                else -> "online"
            }
        } catch (_: Exception) { "n/d" }
        val alma = try { com.seuprojeto.copilot.automation.engine.AutonomousSoulAndStorageGuard.humorAtual.id } catch (_: Exception) { "n/d" }
        val chronos = try { com.seuprojeto.copilot.automation.engine.BrazilianTemporalChronosEngine.gerarRelatorioTemporalParaUsuario(app) } catch (_: Exception) { "n/d" }
        return "CPU: ${cpuPct}% (${cores}c) • RAM app: ${ramPssMb}MB • RAM sys: ${ramAvailMb}/${ramTotalMb}MB livre\n" +
            "Heap: ${heapUsedMb}/${heapMaxMb}MB • Storage: $storage • Thermal: $thermal • Rede: $rede\n" +
            "Uptime: ${uptimeMin}min • Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}) • ${Build.MODEL}\n" +
            "Alma: $alma • ${chronos}"
    }

    private fun lerCargaCpuProcesso(): Int {
        return try {
            RandomAccessFile("/proc/stat", "r").use { reader ->
                val toks = reader.readLine().split("\\s+".toRegex())
                val idle = toks[4].toLong()
                val total = toks.slice(1..7).sumOf { it.toLong() }
                (((total - idle) * 100.0) / total.coerceAtLeast(1L)).toInt().coerceIn(1, 99)
            }
        } catch (_: Exception) {
            val cores = Runtime.getRuntime().availableProcessors()
            val threadsAtivas = Thread.activeCount()
            ((threadsAtivas * 100) / (cores * 6).coerceAtLeast(1)).coerceIn(2, 65)
        }
    }

    private fun converterArrayParaLista(arr: JSONArray): List<JSONObject> {
        val out = mutableListOf<JSONObject>()
        for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out.add(it) }
        return out
    }
}
