package com.seuprojeto.copilot.automation.engine

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.StatFs
import java.io.File
import java.util.Locale

object OfflineResilienceAndLocalEngine {

    private const val PREFS_OFFLINE_CACHE = "copilot_offline_cache_v14"

    fun temInternetAtiva(context: Context): Boolean {
        return try {
            val appCtx = context.applicationContext
            val cm = appCtx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            val temTransporte = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            val validada = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            } else true
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && temTransporte && validada
        } catch (_: Exception) {
            false
        }
    }

    fun salvarCacheLocal(context: Context, chave: String, valor: String) {
        if (valor.isBlank()) return
        context.applicationContext.getSharedPreferences(PREFS_OFFLINE_CACHE, Context.MODE_PRIVATE)
            .edit()
            .putString("cache_$chave", valor.take(32_000))
            .putLong("ts_$chave", System.currentTimeMillis())
            .apply()
    }

    fun lerCacheLocal(context: Context, chave: String, maxIdadeMs: Long = Long.MAX_VALUE): String? {
        val sp = context.applicationContext.getSharedPreferences(PREFS_OFFLINE_CACHE, Context.MODE_PRIVATE)
        val valor = sp.getString("cache_$chave", null) ?: return null
        if (maxIdadeMs != Long.MAX_VALUE) {
            val ts = sp.getLong("ts_$chave", 0L)
            if (ts <= 0L || (System.currentTimeMillis() - ts) > maxIdadeMs) return null
        }
        return valor
    }

    fun processarSolicitacaoOffline(context: Context, entrada: String): String {
        val appCtx = context.applicationContext
        val cmd = entrada.trim()
        val low = cmd.lowercase(Locale.ROOT)
        val snapTempo = BrazilianTemporalChronosEngine.obterSnapshotTemporalAtual()
        val horaRj = snapTempo.dataHoraFormatada

        val exprLimpa = cmd.replaceFirst(Regex("^(calcular|calc)\\s*", RegexOption.IGNORE_CASE), "").trim()
        if (exprLimpa.matches(Regex("^[0-9+\\-*/().,\\s×÷]+$")) && exprLimpa.any { it in "+-*/×÷" }) {
            return "🧮 MODO OFFLINE · CALCULADORA LOCAL\n• ${GoogleUniversalAssistantTools.calcularExpressao(exprLimpa)}"
        }

        if (low.contains("hora") || low.contains("data") || low.contains("dia") || low.contains("relógio") || low.contains("relogio")) {
            return "🕒 MODO OFFLINE · RELÓGIO LOCAL\n• Horário Oficial (Rio de Janeiro): $horaRj (${snapTempo.diaSemana})"
        }

        if (low.contains("bateria") || low.contains("ram") || low.contains("memória") || low.contains("memoria") ||
            low.contains("hardware") || low.contains("sistema") || low.contains("status")) {
            return gerarDiagnosticoHardwareOffline(appCtx, horaRj)
        }

        if (low.contains("arquivo") || low.contains("pasta") || low.contains("workspace") || low.contains("projetos")) {
            val ws = File(appCtx.filesDir, "copilot_workspace").apply { mkdirs() }
            val arqs = ws.walkTopDown().filter { it.isFile && !it.path.contains(".lixeira") }.toList()
            val lista = if (arqs.isEmpty()) "• Nenhum arquivo criado ainda."
            else arqs.take(20).joinToString("\n") { f -> "• ${f.relativeTo(ws).path.replace('\\', '/')} (${f.length()} bytes)" }
            return "📁 MODO OFFLINE · WORKSPACE LOCAL (${arqs.size} arquivo(s))\n$lista"
        }

        val lembrancas = runCatching {
            SemanticVectorMemoryEngine.buscarContextoRelevante(appCtx, cmd, 3)
                .joinToString("\n") { "• [${it.categoria}] ${it.conteudo.take(180)}" }
        }.getOrDefault("")
        if (lembrancas.isNotBlank()) {
            return "🧠 MODO OFFLINE · MEMÓRIA LOCAL ENCONTRADA\n$lembrancas"
        }

        return """
            📴 Sem internet agora, então não consigo consultar a IA online nem cotações ao vivo.
            Ainda consigo resolver localmente:
            • Arquivos e shell: ls, cat <arquivo>, grep <termo>, pwd, testar
            • Criação local: /canvas <nome> <código>, /foto <tema>, /audio <texto>, /video <tema>
            • Sistema: status, bateria, limpar sistema, /backup
            • Cálculo: qualquer expressão (ex.: (1450 * 0.12) + 85)
            • Ajustes: lanterna, timer e calculadora
        """.trimIndent()
    }

    private fun gerarDiagnosticoHardwareOffline(context: Context, horaRj: String): String {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val mi = ActivityManager.MemoryInfo().also { am?.getMemoryInfo(it) }
        val ramLivreMb = mi.availMem / (1024L * 1024L)
        val ramTotalMb = mi.totalMem / (1024L * 1024L)
        val intentBat = runCatching { context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }.getOrNull()
        val batPct = intentBat?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val tempC = (intentBat?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10.0
        val stat = StatFs(context.filesDir.path)
        val livreGb = String.format(Locale.US, "%.1f", (stat.availableBlocksLong * stat.blockSizeLong) / (1024.0 * 1024.0 * 1024.0))

        return String.format(
            Locale.US,
            "🔬 DIAGNÓSTICO LOCAL OFFLINE · RJ %s\n• Dispositivo: %s %s (Android %s)\n• CPU: %d núcleos (%s)\n• Memória RAM: %d MB livres de %d MB\n• Armazenamento Livre: %s GB\n• Bateria: %d%% (%.1f °C)",
            horaRj, Build.MANUFACTURER, Build.MODEL, Build.VERSION.RELEASE,
            Runtime.getRuntime().availableProcessors(), Build.HARDWARE,
            ramLivreMb, ramTotalMb, livreGb, batPct, tempC
        )
    }
}
