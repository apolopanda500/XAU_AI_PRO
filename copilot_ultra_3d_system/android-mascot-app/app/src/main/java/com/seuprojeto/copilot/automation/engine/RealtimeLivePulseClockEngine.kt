package com.seuprojeto.copilot.automation.engine

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.os.SystemClock
import android.widget.ProgressBar
import android.widget.TextView
import com.seuprojeto.copilot.domain.rpg.RollerCoinStyleRackAndXpEngine
import com.seuprojeto.copilot.ui.design.DynamicIslandPillHudOverlay
import java.io.File
import java.lang.ref.WeakReference
import java.util.Locale

/**
 * Pulso central em tempo real (10/10):
 * - WeakReference em todas as views para zero memory leak
 * - Evita walkTopDown() de disco todo segundo na Main Thread (cache de 5s)
 * - Respeita modo limpo de notificações (sem barra fixa com app aberto)
 */
object RealtimeLivePulseClockEngine {

    private val handler = Handler(Looper.getMainLooper())
    private val handlerPreco = Handler(Looper.getMainLooper())

    @Volatile private var rodando = false
    @Volatile private var onlineCache = true
    private var contadorSegundos = 0
    private var qtdArqsWorkspaceCache = 0
    private var appContext: Context? = null

    private val precoRunnable = object : Runnable {
        override fun run() {
            if (!rodando) return
            if (onlineCache) {
                runCatching { onPulsoPrecoRapido?.invoke() }
            }
            handlerPreco.postDelayed(this, 300L)
        }
    }

    private val viewsRelogio = mutableListOf<WeakReference<TextView>>()
    private val viewsCpuCore = mutableMapOf<Int, WeakReference<TextView>>()
    private val barsCpuCore = mutableMapOf<Int, WeakReference<ProgressBar>>()

    private var viewRamTexto: WeakReference<TextView>? = null
    private var barRam: WeakReference<ProgressBar>? = null
    private var viewDiscoTexto: WeakReference<TextView>? = null
    private var barDisco: WeakReference<ProgressBar>? = null
    private var viewBateriaLive: WeakReference<TextView>? = null
    private var viewVoltagemLive: WeakReference<TextView>? = null
    private var viewCorrenteLive: WeakReference<TextView>? = null
    private var viewUptimeLive: WeakReference<TextView>? = null

    private var viewArenaPowerLive: WeakReference<TextView>? = null
    private var viewArenaDetalheLive: WeakReference<TextView>? = null
    private var viewArenaXpLive: WeakReference<TextView>? = null

    private var viewTerminalStatusLive: WeakReference<TextView>? = null
    private var viewAjustesWorkspaceLive: WeakReference<TextView>? = null

    private var onPulsoMercadoOnline: (() -> Unit)? = null
    private var onPulsoPrecoRapido: (() -> Unit)? = null

    fun registrarRelogioAoVivo(tv: TextView) {
        viewsRelogio.removeAll { it.get() == null }
        viewsRelogio.add(WeakReference(tv))
    }

    fun registrarCoreCpuAoVivo(coreId: Int, tv: TextView, pb: ProgressBar) {
        viewsCpuCore[coreId] = WeakReference(tv)
        barsCpuCore[coreId] = WeakReference(pb)
    }

    fun registrarRamEDiscoAoVivo(tvRam: TextView?, pbRam: ProgressBar?, tvDisco: TextView?, pbDisco: ProgressBar?) {
        if (tvRam != null) viewRamTexto = WeakReference(tvRam)
        if (pbRam != null) barRam = WeakReference(pbRam)
        if (tvDisco != null) viewDiscoTexto = WeakReference(tvDisco)
        if (pbDisco != null) barDisco = WeakReference(pbDisco)
    }

    fun registrarBateriaCompletaAoVivo(
        tvBat: TextView?,
        tvVolt: TextView?,
        tvCurr: TextView?,
        tvUptime: TextView?
    ) {
        if (tvBat != null) viewBateriaLive = WeakReference(tvBat)
        if (tvVolt != null) viewVoltagemLive = WeakReference(tvVolt)
        if (tvCurr != null) viewCorrenteLive = WeakReference(tvCurr)
        if (tvUptime != null) viewUptimeLive = WeakReference(tvUptime)
    }

    fun registrarArenaAoVivo(tvPower: TextView?, tvDetalhe: TextView?, tvXp: TextView?) {
        if (tvPower != null) viewArenaPowerLive = WeakReference(tvPower)
        if (tvDetalhe != null) viewArenaDetalheLive = WeakReference(tvDetalhe)
        if (tvXp != null) viewArenaXpLive = WeakReference(tvXp)
    }

    fun registrarTerminalStatusAoVivo(tvStatus: TextView) {
        viewTerminalStatusLive = WeakReference(tvStatus)
    }

    fun registrarAjustesWorkspaceAoVivo(tvWs: TextView) {
        viewAjustesWorkspaceLive = WeakReference(tvWs)
    }

    fun definirCallbackAtualizacaoMercado(callback: (() -> Unit)?) {
        onPulsoMercadoOnline = callback
    }

    fun definirCallbackPrecoRapido(callback: (() -> Unit)?) {
        onPulsoPrecoRapido = callback
    }

    fun iniciarPulsoTempoReal(context: Context) {
        if (rodando) return
        rodando = true
        val appCtx = context.applicationContext
        appContext = appCtx

        val tickRunnable = object : Runnable {
            override fun run() {
                if (!rodando) return
                contadorSegundos++

                atualizarTodasAsAbas1Segundo(appCtx, recalcularArquivos = (contadorSegundos % 5 == 1))

                if (contadorSegundos % 15 == 0) {
                    if (onlineCache) {
                        runCatching { onPulsoMercadoOnline?.invoke() }
                    }
                    runCatching { RollerCoinStyleRackAndXpEngine.registrarTempoUsoAtivo(appCtx) }
                }

                if (contadorSegundos % 5 == 0) {
                    runCatching { NotificationAndBatteryOptimizer.atualizarNotificacaoPersistente(appCtx) }
                }

                handler.postDelayed(this, 1_000L)
            }
        }
        handler.removeCallbacksAndMessages(null)
        handler.post(tickRunnable)
        handlerPreco.removeCallbacks(precoRunnable)
        handlerPreco.postDelayed(precoRunnable, 300L)
    }

    fun pausarPulsoTempoReal() {
        rodando = false
        handler.removeCallbacksAndMessages(null)
        handlerPreco.removeCallbacks(precoRunnable)
        handlerPreco.removeCallbacksAndMessages(null)
        contadorSegundos = 0
        qtdArqsWorkspaceCache = 0
        onlineCache = true
        appContext = null
        onPulsoMercadoOnline = null
        onPulsoPrecoRapido = null
        viewsRelogio.clear()
        viewsCpuCore.clear()
        barsCpuCore.clear()
        viewRamTexto = null
        barRam = null
        viewDiscoTexto = null
        barDisco = null
        viewBateriaLive = null
        viewVoltagemLive = null
        viewCorrenteLive = null
        viewUptimeLive = null
        viewArenaPowerLive = null
        viewArenaDetalheLive = null
        viewArenaXpLive = null
        viewTerminalStatusLive = null
        viewAjustesWorkspaceLive = null
    }

    private fun atualizarTodasAsAbas1Segundo(context: Context, recalcularArquivos: Boolean) {
        val online = OfflineResilienceAndLocalEngine.temInternetAtiva(context)
        onlineCache = online
        val snapTempo = BrazilianTemporalChronosEngine.obterSnapshotTemporalAtual()
        val horaSegundos = snapTempo.dataHoraFormatada.substringAfter(" ")
        val statusNet = if (online) "ONLINE" else "OFFLINE"

        viewsRelogio.removeAll { it.get() == null }
        viewsRelogio.forEach { it.get()?.text = "$horaSegundos · $statusNet" }
        runCatching { DynamicIslandPillHudOverlay.atualizarConteudoPill(context) }

        // Núcleo: CPU cores (somente se alguma view estiver viva)
        if (viewsCpuCore.any { it.value.get() != null }) {
            val numCores = Runtime.getRuntime().availableProcessors()
            for (c in 0 until numCores) {
                val tv = viewsCpuCore[c]?.get() ?: continue
                val pb = barsCpuCore[c]?.get()
                val curMhz = lerFreqMhz(c, "scaling_cur_freq")
                val maxMhz = lerFreqMhz(c, "cpuinfo_max_freq").coerceAtLeast(1)
                val pct = if (curMhz > 0) ((curMhz * 100) / maxMhz).coerceIn(5, 100) else 0
                tv.text = if (curMhz > 0) "Core $c: $curMhz MHz" else "Core $c: Idle"
                pb?.progress = pct
            }
        }

        // Núcleo: RAM
        viewRamTexto?.get()?.let { tvRam ->
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            if (am != null) {
                val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
                val totalMb = mi.totalMem / (1024L * 1024L)
                val livreMb = mi.availMem / (1024L * 1024L)
                val usadaMb = (totalMb - livreMb).coerceAtLeast(0L)
                val pct = if (totalMb > 0) ((usadaMb * 100) / totalMb).toInt() else 0
                tvRam.text = "MEMÓRIA RAM: $usadaMb MB / $totalMb MB ($pct%)"
                barRam?.get()?.progress = pct
            }
        }

        // Disco (calculado apenas quando alguma view que exibe disco está viva)
        val precisaDisco = viewDiscoTexto?.get() != null ||
            viewTerminalStatusLive?.get() != null ||
            viewAjustesWorkspaceLive?.get() != null

        var diskLivreGb = 0.0
        if (precisaDisco) {
            val stat = StatFs(Environment.getDataDirectory().path)
            val diskTotalGb = (stat.blockCountLong * stat.blockSizeLong) / (1024.0 * 1024.0 * 1024.0)
            diskLivreGb = (stat.availableBlocksLong * stat.blockSizeLong) / (1024.0 * 1024.0 * 1024.0)
            val diskUsadoGb = (diskTotalGb - diskLivreGb).coerceAtLeast(0.0)
            val diskPct = if (diskTotalGb > 0) ((diskUsadoGb * 100.0) / diskTotalGb).toInt() else 0

            viewDiscoTexto?.get()?.let { tvDisk ->
                tvDisk.text = String.format(
                    Locale.US,
                    "ARMAZENAMENTO: %.1f GB / %.1f GB (%d%%)",
                    diskUsadoGb,
                    diskTotalGb,
                    diskPct
                )
                barDisco?.get()?.progress = diskPct
            }
        }

        // Uptime
        viewUptimeLive?.get()?.let { tvUp ->
            val sec = SystemClock.elapsedRealtime() / 1000L
            tvUp.text = String.format(Locale.US, "%02dh %02dm %02ds", sec / 3600L, (sec % 3600L) / 60L, sec % 60L)
        }

        // Bateria
        if (viewBateriaLive?.get() != null || viewVoltagemLive?.get() != null || viewCorrenteLive?.get() != null) {
            val intentBat = runCatching { context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }.getOrNull()
            val lvl = intentBat?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val tempC = (intentBat?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10.0
            val volt = intentBat?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            val currMa = (bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0) / 1000
            viewBateriaLive?.get()?.text = String.format(Locale.US, "%d%% (%.1f °C)", lvl, tempC)
            viewVoltagemLive?.get()?.text = "$volt mV"
            viewCorrenteLive?.get()?.text = "$currMa mA"
        }

        // Arena
        if (viewArenaPowerLive?.get() != null || viewArenaDetalheLive?.get() != null || viewArenaXpLive?.get() != null) {
            val hud = RollerCoinStyleRackAndXpEngine.obterEstadoHud(context)
            viewArenaPowerLive?.get()?.text = hud.poderTotalFormatado
            viewArenaDetalheLive?.get()?.text =
                "Base: ${hud.poderPermanenteGhz} GH/s · Boost 24h: +${hud.poderTemporarioGhz} GH/s · CP: ${hud.computePoints} · 🔥 ${hud.streakDias}d"
            viewArenaXpLive?.get()?.text =
                "Nível ${hud.nivel} · ${hud.xpAtualNoNivel}/${hud.xpMetaNivel} XP (${hud.pctNivel}%) · Uso hoje: ${hud.minutosUsoHoje}m"
        }

        // Terminal & Ajustes (com cache de contagem de arquivos de 5s para evitar I/O todo segundo)
        val tvTerm = viewTerminalStatusLive?.get()
        val tvAjustes = viewAjustesWorkspaceLive?.get()
        if (tvTerm != null || tvAjustes != null) {
            if (recalcularArquivos) {
                val wsDir = File(context.filesDir, "copilot_workspace").apply { mkdirs() }
                qtdArqsWorkspaceCache = wsDir.walkTopDown().count { it.isFile && !it.path.contains(".lixeira") }
            }
            val snapWork = LiveWorkAndTokenTelemetryTracker.obterSnapshot(context)
            val totalTok = snapWork.tokensEntradaSessao + snapWork.tokensSaidaSessao
            tvTerm?.text = String.format(
                Locale.US,
                "Arqs: %d · Tokens: %d · Livre: %.1fGB · %s",
                qtdArqsWorkspaceCache,
                totalTok,
                diskLivreGb,
                statusNet
            )
            tvAjustes?.text = String.format(
                Locale.US,
                "%d arquivo(s) · %.1f GB livres (%s)",
                qtdArqsWorkspaceCache,
                diskLivreGb,
                statusNet
            )
        }
    }

    private fun lerFreqMhz(coreId: Int, arq: String): Int {
        return try {
            val f = File("/sys/devices/system/cpu/cpu$coreId/cpufreq/$arq")
            if (f.exists() && f.canRead()) (f.readText().trim().toLong() / 1000L).toInt() else -1
        } catch (_: Exception) {
            -1
        }
    }
}
