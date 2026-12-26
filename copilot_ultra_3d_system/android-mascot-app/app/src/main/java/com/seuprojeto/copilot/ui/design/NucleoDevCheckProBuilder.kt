package com.seuprojeto.copilot.ui.design

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.Sensor
import android.hardware.SensorManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.*
import android.provider.Settings
import android.view.Gravity
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.seuprojeto.copilot.MascotOverlayService
import com.seuprojeto.copilot.automation.engine.BrazilianTemporalChronosEngine
import com.seuprojeto.copilot.data.memory.CentralEventHub
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import kotlin.math.sqrt

object NucleoDevCheckProBuilder {

    private val subAbas = listOf("Painel", "Hardware", "Sistema", "Bateria", "Rede", "Sensores", "Benchmarks")
    private var subAbaAtiva = "Painel"

    private fun dp(context: Context, v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    /**
     * Constrói a aba Núcleo completa no estilo DevCheck Pro (100% dados reais do dispositivo + Copilot Ao Vivo).
     */
    fun construirAbaNucleoDevCheck(
        context: Context,
        onAlternarMascote: () -> Unit,
        onFalarAgora: () -> Unit
    ): LinearLayout {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 16))
        }

        val scrollTabs = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, 0, 0, dp(context, 8))
        }
        val rowTabs = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val tabViews = mutableListOf<TextView>()
        val contentHost = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        fun renderizarSubAba(nomeAba: String) {
            contentHost.removeAllViews()
            when (nomeAba) {
                "Painel" -> montarSubAbaPainel(context, contentHost, onAlternarMascote, onFalarAgora)
                "Hardware" -> montarSubAbaHardware(context, contentHost)
                "Sistema" -> montarSubAbaSistema(context, contentHost)
                "Bateria" -> montarSubAbaBateria(context, contentHost)
                "Rede" -> montarSubAbaRede(context, contentHost)
                "Sensores" -> montarSubAbaSensores(context, contentHost)
                "Benchmarks" -> montarSubAbaBenchmarks(context, contentHost)
            }
            runCatching { AppGlobalThemeEngine.aplicarTemaNaHierarquia(context, contentHost) }
        }

        for (nome in subAbas) {
            val tv = TextView(context).apply {
                text = nome.uppercase()
                textSize = 10.5f
                gravity = Gravity.CENTER
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setPadding(dp(context, 12), dp(context, 7), dp(context, 12), dp(context, 7))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, dp(context, 6), 0) }

                setOnClickListener {
                    subAbaAtiva = nome
                    val tema = AppGlobalThemeEngine.obterTemaAtual(context)
                    tabViews.forEach { item ->
                        val sel = item.text.toString().equals(subAbaAtiva, ignoreCase = true)
                        item.setTextColor(if (sel) (if (tema.isLight) Color.parseColor("#04101C") else tema.textPrimary()) else tema.textSecondary())
                        item.background = GradientDrawable().apply {
                            cornerRadius = dp(context, 8).toFloat()
                            setColor(if (sel) tema.accent() else tema.bgInput())
                            setStroke(1, if (sel) tema.accent() else tema.borderCard())
                        }
                    }
                    renderizarSubAba(nome)
                }
            }
            tabViews.add(tv)
            rowTabs.addView(tv)
        }
        scrollTabs.addView(rowTabs)
        root.addView(scrollTabs)
        root.addView(contentHost)

        tabViews.firstOrNull { it.text.toString().equals(subAbaAtiva, true) }?.performClick()
            ?: tabViews.firstOrNull()?.performClick()

        return root
    }

    private fun montarSubAbaPainel(
        context: Context,
        host: LinearLayout,
        onAlternarMascote: () -> Unit,
        onFalarAgora: () -> Unit
    ) {
        val cardCopilot = criarCardDc(context, "#00E5FF")
        val horaRj = BrazilianTemporalChronosEngine.obterSnapshotTemporalAtual().dataHoraFormatada
        val overlayAtivo = MascotOverlayService.instance != null

        cardCopilot.addView(TextView(context).apply {
            text = "COPILOT AO VIVO"
            textSize = 12f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.parseColor("#00E5FF"))
        })

        val rowBtns = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(context, 8), 0, 0)
        }
        rowBtns.addView(criarBotaoDc(context, "Falar Agora", "") {
            onFalarAgora()
        })
        rowBtns.addView(criarBotaoDc(context, "Atualizar", "#0F2922") {
            host.removeAllViews()
            montarSubAbaPainel(context, host, onAlternarMascote, onFalarAgora)
            runCatching { AppGlobalThemeEngine.aplicarTemaNaHierarquia(context, host) }
        })
        cardCopilot.addView(rowBtns)

        val prefsMascote = context.getSharedPreferences("copilot_prefs", Context.MODE_PRIVATE)
        val overlayPermitido = android.provider.Settings.canDrawOverlays(context)
        val prefHab = prefsMascote.getBoolean("mascote_overlay_habilitado", true)
        val servicoAtivo = MascotOverlayService.instance != null
        val mascoteOn = overlayPermitido && prefHab && servicoAtivo
        val btnMascoteTopo = TextView(context).apply {
            text = when {
                !overlayPermitido -> "Liberar Sobreposição do Mascote (Permissão)"
                mascoteOn -> "Mascote Flutuante: ON (toque para desligar)"
                else -> "Mascote Flutuante: OFF (toque para ligar)"
            }
            textSize = 11.5f
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(if (mascoteOn) Color.parseColor("#04101C") else AppGlobalThemeEngine.obterTemaAtual(context).textPrimary())
            setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 9).toFloat()
                setColor(
                    when {
                        !overlayPermitido -> Color.parseColor("#B45309")
                        mascoteOn -> Color.parseColor("#00E676")
                        else -> Color.parseColor("#1E3A8A")
                    }
                )
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, dp(context, 8), 0, 0) }
            setOnClickListener {
                if (!android.provider.Settings.canDrawOverlays(context)) {
                    val intent = Intent(
                        android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        android.net.Uri.parse("package:${context.packageName}")
                    ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                    context.startActivity(intent)
                } else {
                    val ativoAgora = MascotOverlayService.instance != null
                    val novoEstado = !ativoAgora
                    // Persiste junto com o AutoRevive: sem isso o onResume relançava o mascote desligado.
                    prefsMascote.edit().putBoolean("mascote_overlay_habilitado", novoEstado).apply()
                    runCatching { com.seuprojeto.copilot.AutoRevive.marcarDesejado(context, novoEstado) }
                    if (!novoEstado) {
                        context.stopService(Intent(context, MascotOverlayService::class.java))
                        text = "Mascote Flutuante: OFF (toque para ligar)"
                        setTextColor(AppGlobalThemeEngine.obterTemaAtual(context).textPrimary())
                        (background as? GradientDrawable)?.setColor(Color.parseColor("#1E3A8A"))
                    } else {
                        val svc = Intent(context, MascotOverlayService::class.java)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(svc) else context.startService(svc)
                        text = "Mascote Flutuante: ON (toque para desligar)"
                        setTextColor(Color.parseColor("#04101C"))
                        (background as? GradientDrawable)?.setColor(Color.parseColor("#00E676"))
                    }
                }
            }
        }
        cardCopilot.addView(btnMascoteTopo)
        host.addView(cardCopilot)

        val cardCpu = criarCardDc(context, "#1E3254")
        val numCores = Runtime.getRuntime().availableProcessors()
        cardCpu.addView(TextView(context).apply {
            text = "CPU · $numCores NÚCLEOS (${Build.HARDWARE.uppercase()})"
            textSize = 11.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(AppGlobalThemeEngine.obterTemaAtual(context).textPrimary())
            setPadding(0, 0, 0, dp(context, 6))
        })

        for (rowIdx in 0 until (numCores + 1) / 2) {
            val rowCores = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 0, 0, dp(context, 5))
            }
            for (col in 0 until 2) {
                val coreId = rowIdx * 2 + col
                if (coreId >= numCores) break
                val curMhz = lerFreqCoreMhz(coreId, "scaling_cur_freq")
                val maxMhz = lerFreqCoreMhz(coreId, "cpuinfo_max_freq").coerceAtLeast(1)
                val pct = if (curMhz > 0) ((curMhz * 100) / maxMhz).coerceIn(5, 100) else 0

                    val temaCore = AppGlobalThemeEngine.obterTemaAtual(context)
                    val boxCore = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dp(context, 8), dp(context, 6), dp(context, 8), dp(context, 6))
                        background = GradientDrawable().apply {
                            cornerRadius = dp(context, 7).toFloat()
                            setColor(temaCore.bgInput())
                            setStroke(1, temaCore.borderCard())
                        }
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        setMargins(2, 0, 2, 0)
                    }
                    val tvCore = TextView(context).apply {
                        text = if (curMhz > 0) "Core $coreId: $curMhz MHz" else "Core $coreId: Idle"
                        textSize = 10.5f
                        typeface = Typeface.MONOSPACE
                        setTextColor(if (curMhz > 0) Color.parseColor("#00E676") else Color.parseColor("#94A3B8"))
                    }
                    val pbCore = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
                        max = 100
                        progress = pct
                        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 5)).apply {
                            setMargins(0, dp(context, 4), 0, 0)
                        }
                    }
                    addView(tvCore)
                    addView(pbCore)
                    runCatching {
                        com.seuprojeto.copilot.automation.engine.RealtimeLivePulseClockEngine.registrarCoreCpuAoVivo(coreId, tvCore, pbCore)
                    }
                }
                rowCores.addView(boxCore)
            }
            cardCpu.addView(rowCores)
        }
        host.addView(cardCpu)

        val cardMem = criarCardDc(context, "#1E3254")
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val ramTotalMb = mi.totalMem / (1024L * 1024L)
        val ramLivreMb = mi.availMem / (1024L * 1024L)
        val ramUsadaMb = (ramTotalMb - ramLivreMb).coerceAtLeast(0L)
        val ramPct = if (ramTotalMb > 0) ((ramUsadaMb * 100) / ramTotalMb).toInt() else 0

        val stat = StatFs(Environment.getDataDirectory().path)
        val diskTotalGb = (stat.blockCountLong * stat.blockSizeLong) / (1024.0 * 1024.0 * 1024.0)
        val diskLivreGb = (stat.availableBlocksLong * stat.blockSizeLong) / (1024.0 * 1024.0 * 1024.0)
        val diskUsadoGb = (diskTotalGb - diskLivreGb).coerceAtLeast(0.0)
        val diskPct = if (diskTotalGb > 0) ((diskUsadoGb * 100.0) / diskTotalGb).toInt() else 0

        val temaMem = AppGlobalThemeEngine.obterTemaAtual(context)
        val tvRam = TextView(context).apply {
            text = "MEMÓRIA RAM: $ramUsadaMb MB / $ramTotalMb MB ($ramPct%)"
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTextColor(temaMem.textPrimary())
        }
        val pbRam = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = ramPct
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 7)).apply {
                setMargins(0, dp(context, 4), 0, dp(context, 10))
            }
        }
        val tvDisk = TextView(context).apply {
            text = "ARMAZENAMENTO: ${"%.1f".format(diskUsadoGb)} GB / ${"%.1f".format(diskTotalGb)} GB ($diskPct%)"
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.parseColor("#38BDF8"))
        }
        val pbDisk = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = diskPct
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 7)).apply {
                setMargins(0, dp(context, 4), 0, 0)
            }
        }
        cardMem.addView(tvRam); cardMem.addView(pbRam); cardMem.addView(tvDisk); cardMem.addView(pbDisk)
        runCatching { com.seuprojeto.copilot.automation.engine.RealtimeLivePulseClockEngine.registrarRamEDiscoAoVivo(tvRam, pbRam, tvDisk, pbDisk) }
        host.addView(cardMem)

        val uptimeSec = SystemClock.elapsedRealtime() / 1000L
        val horas = uptimeSec / 3600L
        val mins = (uptimeSec % 3600L) / 60L
        val cardUptime = criarCardDc(context, "#1E3254")
        val rowUptime = criarLinhaSpec(context, "Tempo de Atividade (Uptime)", "${horas}h ${mins}m")
        val tvUptimeVal = rowUptime.findViewWithTag<TextView>("spec_value")
        cardUptime.addView(rowUptime)
        runCatching { com.seuprojeto.copilot.automation.engine.RealtimeLivePulseClockEngine.registrarBateriaCompletaAoVivo(null, null, null, tvUptimeVal) }
        host.addView(cardUptime)
    }

    private fun montarSubAbaHardware(context: Context, host: LinearLayout) {
        val dm = context.resources.displayMetrics
        val card = criarCardDc(context, "#1E3254")
        card.addView(TextView(context).apply {
            text = "ESPECIFICAÇÕES DE HARDWARE & TELA"
            textSize = 12f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.parseColor("#00E5FF"))
            setPadding(0, 0, 0, dp(context, 6))
        })
        val socModel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MODEL else Build.HARDWARE
        val specs = listOf(
            "Plataforma / SoC" to socModel,
            "Arquitetura ABI" to Build.SUPPORTED_ABIS.joinToString(", "),
            "Núcleos Lógicos" to "${Runtime.getRuntime().availableProcessors()} Cores",
            "Placa (Board)" to Build.BOARD,
            "Resolução Tela" to "${dm.widthPixels} x ${dm.heightPixels} px",
            "Densidade (DPI)" to "${dm.densityDpi} dpi (${dm.density}x)"
        )
        specs.forEach { (k, v) -> card.addView(criarLinhaSpec(context, k, v)) }

        // Telemetria viva de fluidez: taxa do display x FPS real entregue à tela.
        DisplayRefreshRateAndVsyncEngine.detectarTaxaDisplay(context)
        val tvFluidez = TextView(context).apply {
            text = DisplayRefreshRateAndVsyncEngine.resumoTelemetria()
            textSize = 10.5f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.parseColor("#00E676"))
            setPadding(dp(context, 6), dp(context, 6), dp(context, 6), dp(context, 6))
            background = GradientDrawable().apply {
                setColor(Color.argb(170, 8, 20, 16))
                setStroke(1, Color.parseColor("#1E3254"))
            }
        }
        card.addView(tvFluidez)
        val handlerFluidez = Handler(Looper.getMainLooper())
        val tickFluidez = object : Runnable {
            override fun run() {
                tvFluidez.text = DisplayRefreshRateAndVsyncEngine.resumoTelemetria()
                handlerFluidez.postDelayed(this, 1_000L)
            }
        }
        tvFluidez.addOnAttachStateChangeListener(object : android.view.View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: android.view.View) {
                handlerFluidez.removeCallbacks(tickFluidez)
                handlerFluidez.post(tickFluidez)
            }

            override fun onViewDetachedFromWindow(v: android.view.View) {
                handlerFluidez.removeCallbacks(tickFluidez)
            }
        })
        host.addView(card)
    }

    private fun montarSubAbaSistema(context: Context, host: LinearLayout) {
        val card = criarCardDc(context, "#1E3254")
        card.addView(TextView(context).apply {
            text = "SISTEMA OPERACIONAL & KERNEL"
            textSize = 12f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.parseColor("#00E5FF"))
            setPadding(0, 0, 0, dp(context, 6))
        })
        val patch = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Build.VERSION.SECURITY_PATCH else "N/D"
        val specs = listOf(
            "Dispositivo" to "${Build.MANUFACTURER} ${Build.MODEL}",
            "Codinome" to Build.DEVICE,
            "Versão Android" to "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            "Patch de Segurança" to patch,
            "Kernel Linux" to (System.getProperty("os.version") ?: "N/D"),
            "Bootloader" to Build.BOOTLOADER,
            "Sobreposição Tela" to if (Settings.canDrawOverlays(context)) "Liberada" else "Pendente",
            "Permissões Máximas" to runCatching {
                val d = com.seuprojeto.copilot.automation.engine.AutonomousSelfHealingAndEcoGovernor
                    .auditarPermissoesMaximasAndroid(context)
                "${d.totalConcedidas}/${d.totalPossiveis}"
            }.getOrDefault("N/D"),
            "Modo Eco Real" to runCatching {
                com.seuprojeto.copilot.automation.engine.AutonomousSelfHealingAndEcoGovernor.ultimoStatusTermico
            }.getOrDefault("N/D")
        )
        specs.forEach { (k, v) -> card.addView(criarLinhaSpec(context, k, v)) }

        host.addView(card)
    }

    private fun montarSubAbaBateria(context: Context, host: LinearLayout) {
        fun lerBat(): List<Pair<String, String>> {
            val intentBat = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = intentBat?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intentBat?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val pct = if (level >= 0 && scale > 0) (level * 100 / scale) else -1
            val tempDec = intentBat?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
            val voltage = intentBat?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
            val tech = intentBat?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY) ?: "Li-ion"
            val statusInt = intentBat?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val statusStr = when (statusInt) {
                BatteryManager.BATTERY_STATUS_CHARGING -> "Carregando"
                BatteryManager.BATTERY_STATUS_FULL -> "Carga Completa"
                BatteryManager.BATTERY_STATUS_DISCHARGING -> "Descarregando"
                BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Não carregando"
                else -> "Em uso"
            }
            val plugged = when (intentBat?.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1) ?: -1) {
                BatteryManager.BATTERY_PLUGGED_AC -> "AC"
                BatteryManager.BATTERY_PLUGGED_USB -> "USB"
                BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
                else -> "Não conectado"
            }
            val health = when (intentBat?.getIntExtra(BatteryManager.EXTRA_HEALTH, -1) ?: -1) {
                BatteryManager.BATTERY_HEALTH_GOOD -> "Boa"
                BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Superaquecida"
                BatteryManager.BATTERY_HEALTH_DEAD -> "Ruim"
                BatteryManager.BATTERY_HEALTH_COLD -> "Fria"
                else -> "N/D"
            }
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
            val correnteUa = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
            val correnteMa = correnteUa / 1000
            val capRem = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER) / 1000 // uAh->mAh
            return listOf(
                "Nível" to if (pct >= 0) "$pct%" else "N/D",
                "Status" to statusStr,
                "Fonte" to plugged,
                "Saúde" to health,
                "Temperatura" to "${"%.1f".format(tempDec / 10f)} °C",
                "Voltagem" to "${voltage} mV",
                "Corrente instantânea" to "$correnteMa mA",
                "Carga restante (estim.)" to if (capRem > 0) "$capRem mAh" else "N/D",
                "Tecnologia" to tech
            )
        }

        val card = criarCardDc(context, "#1E3254")
        card.addView(TextView(context).apply {
            text = "TELEMETRIA DE BATERIA EM TEMPO REAL"
            textSize = 12f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.parseColor("#00E676"))
            setPadding(0, 0, 0, dp(context, 6))
        })
        val containerSpecs = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        fun render() {
            containerSpecs.removeAllViews()
            lerBat().forEach { (k, v) -> containerSpecs.addView(criarLinhaSpec(context, k, v)) }
        }
        render()
        card.addView(containerSpecs)
        card.addView(criarBotaoDc(context, "Atualizar leitura", "#00E676") { render() })
        host.addView(card)
    }

    private fun montarSubAbaRede(context: Context, host: LinearLayout) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.activeNetwork
        val caps = cm.getNetworkCapabilities(net)
        val tipoRede = when {
            caps == null -> "Desconectado"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi Conectado"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Dados Móveis (4G/5G)"
            else -> "Rede Ativa"
        }
        val ipLocal = obterIpLocalIpv4()

        val card = criarCardDc(context, "#1E3254")
        card.addView(TextView(context).apply {
            text = "CONECTIVIDADE & INTERFACES DE REDE"
            textSize = 12f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.parseColor("#38BDF8"))
            setPadding(0, 0, 0, dp(context, 6))
        })

        val specs = listOf(
            "Status de Conexão" to tipoRede,
            "Endereço IPv4 Local" to ipLocal,
            "Downstream Estimado" to "${(caps?.linkDownstreamBandwidthKbps ?: 0) / 1000} Mbps",
            "Upstream Estimado" to "${(caps?.linkUpstreamBandwidthKbps ?: 0) / 1000} Mbps"
        )
        specs.forEach { (k, v) -> card.addView(criarLinhaSpec(context, k, v)) }
        host.addView(card)
    }

    private fun montarSubAbaSensores(context: Context, host: LinearLayout) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val listaSensores = sm.getSensorList(Sensor.TYPE_ALL)

        val card = criarCardDc(context, "#1E3254")
        card.addView(TextView(context).apply {
            text = "SENSORES DETECTADOS (${listaSensores.size} SENSORES)"
            textSize = 12f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.parseColor("#00E5FF"))
            setPadding(0, 0, 0, dp(context, 6))
        })

        listaSensores.take(25).forEach { s ->
            card.addView(criarLinhaSpec(context, s.name, "${s.vendor} (${s.power} mA)"))
        }
        host.addView(card)
    }

    private fun montarSubAbaBenchmarks(context: Context, host: LinearLayout) {
        val card = criarCardDc(context, "#00E5FF")
        card.addView(TextView(context).apply {
            text = "BENCHMARK REAL DO APARELHO"
            textSize = 12f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(AppGlobalThemeEngine.obterTemaAtual(context).textPrimary())
            setPadding(0, 0, 0, dp(context, 6))
        })

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
        val mi = android.app.ActivityManager.MemoryInfo(); am.getMemoryInfo(mi)
        val ramLivreMb = mi.availMem / (1024 * 1024)
        val ramTotalMb = mi.totalMem / (1024 * 1024)
        val cores = Runtime.getRuntime().availableProcessors()

        val txtInfo = TextView(context).apply {
            text = "Device: ${Build.MANUFACTURER} ${Build.MODEL}\nCPU: ${Build.HARDWARE} · $cores núcleos lógicos\nRAM: ${ramLivreMb}MB livre / ${ramTotalMb}MB total\nAndroid: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
            textSize = 10.5f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, 0, 0, dp(context, 8))
        }
        card.addView(txtInfo)

        val txtResultadoBench = TextView(context).apply {
            text = "Pronto para executar teste real: CPU (sqrt 1.5M), memória (alocação 8MB) e disco (1MB write/read no cache)."
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.parseColor("#CBD5E1"))
            setPadding(0, 0, 0, dp(context, 8))
        }
        card.addView(txtResultadoBench)

        var benchEmAndamento = false
        val btnBench = criarBotaoDc(context, "Executar Benchmark Real 10/10 (CPU+Disco+RAM)", "#2962FF") {
            if (benchEmAndamento) {
                android.widget.Toast.makeText(context, "Benchmark ja em execucao...", android.widget.Toast.LENGTH_SHORT).show()
                return@criarBotaoDc
            }
            benchEmAndamento = true
            txtResultadoBench.text = "Executando benchmark real 10/10 (CPU+Disco+RAM)..."
            txtResultadoBench.setTextColor(Color.parseColor("#FCD34D"))
            Thread {
                val linhas = StringBuilder()
                try {
                    val tCpu = SystemClock.elapsedRealtime()
                    var acc = 0.0
                    for (i in 1..2_000_000) acc += sqrt(i.toDouble())
                    val cpuMs = (SystemClock.elapsedRealtime() - tCpu).coerceAtLeast(1L)
                    val mOps = (2_000_000.0 / cpuMs).toInt()

                    val tMem = SystemClock.elapsedRealtime()
                    val buf = ByteArray(16 * 1024 * 1024)
                    for (i in buf.indices step 4096) buf[i] = (i % 127).toByte()
                    val memMs = (SystemClock.elapsedRealtime() - tMem).coerceAtLeast(1L)
                    val memChecksum = buf[0].toInt() + buf[buf.size - 1].toInt()

                    val tDisk = SystemClock.elapsedRealtime()
                    val fTmp = File(context.cacheDir, "bench_io.bin")
                    val bloco = ByteArray(2 * 1024 * 1024) { 0x5A }
                    fTmp.writeBytes(bloco)
                    val lido = fTmp.readBytes().size
                    fTmp.delete()
                    val diskMs = (SystemClock.elapsedRealtime() - tDisk).coerceAtLeast(1L)

                    val scoreCpu = ((2_000_000.0 / cpuMs) * 10.0).toInt()
                    val memMbS = "%.1f".format(16.0 / (memMs / 1000.0))
                    val velDiskMb = "%.1f".format((lido / (1024.0 * 1024.0)) / (diskMs / 1000.0))
                    val scoreTotal = (scoreCpu * 0.6 + (16.0 / memMs * 1000 * 10) * 0.2 + (lido / 1024.0 / 1024.0 / (diskMs / 1000.0) * 10) * 0.2).toInt()

                    linhas.append("CPU: $scoreCpu pts ($cpuMs ms \u2022 $mOps Mops/s)\n")
                    linhas.append("Mem\u00F3ria: $memMbS MB/s ($memMs ms, chk=$memChecksum)\n")
                    linhas.append("Disco cache: $velDiskMb MB/s ($diskMs ms)\n")
                    linhas.append("Score total: $scoreTotal pts")
                } catch (e: Exception) {
                    linhas.append("Falha no benchmark: ${e.message}")
                }
                txtResultadoBench.post {
                    txtResultadoBench.text = linhas.toString()
                    val temaAgora = AppGlobalThemeEngine.obterTemaAtual(context)
                    txtResultadoBench.setTextColor(if (temaAgora.isLight) Color.parseColor("#15803D") else Color.parseColor("#00E676"))
                    benchEmAndamento = false
                }
            }.start()
        }
        // Antes o botão nascia com width=0 (peso 1 dentro de card vertical) e ficava invisível.
        btnBench.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(0, 0, 0, dp(context, 8)) }
        card.addView(btnBench)

        // ---- Teste real de rede: latência (ping HTTP) + download medido ----
        val txtResultadoRede = TextView(context).apply {
            text = "Pronto para medir a rede real: latência HTTP e velocidade de download (Cloudflare)."
            textSize = 10.5f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, 0, 0, dp(context, 8))
        }
        card.addView(txtResultadoRede)

        var redeEmAndamento = false
        val btnRede = criarBotaoDc(context, "Executar Teste Real de Rede (Latência + Download)", "#00A86B") {
            if (redeEmAndamento) {
                android.widget.Toast.makeText(context, "Teste de rede ja em execucao...", android.widget.Toast.LENGTH_SHORT).show()
                return@criarBotaoDc
            }
            redeEmAndamento = true
            txtResultadoRede.text = "Executando teste real de rede..."
            txtResultadoRede.setTextColor(Color.parseColor("#FCD34D"))
            Thread {
                val sb = StringBuilder()
                try {
                    val tPing = SystemClock.elapsedRealtime()
                    val connPing = (java.net.URL("https://www.google.com/generate_204").openConnection() as java.net.HttpURLConnection).apply {
                        connectTimeout = 6000
                        readTimeout = 6000
                        requestMethod = "GET"
                    }
                    connPing.inputStream.use { it.readBytes() }
                    connPing.disconnect()
                    val pingMs = (SystemClock.elapsedRealtime() - tPing).coerceAtLeast(1L)

                    val bytesAlvo = 1_000_000
                    val tDown = SystemClock.elapsedRealtime()
                    val connDown = (java.net.URL("https://speed.cloudflare.com/__down?bytes=$bytesAlvo").openConnection() as java.net.HttpURLConnection).apply {
                        connectTimeout = 8000
                        readTimeout = 15000
                        requestMethod = "GET"
                    }
                    var baixados = 0L
                    connDown.inputStream.use { input ->
                        val buf = ByteArray(32 * 1024)
                        var n: Int
                        while (true) {
                            n = input.read(buf)
                            if (n <= 0) break
                            baixados += n
                        }
                    }
                    connDown.disconnect()
                    val downMs = (SystemClock.elapsedRealtime() - tDown).coerceAtLeast(1L)
                    val mbps = "%.2f".format((baixados / (1024.0 * 1024.0)) / (downMs / 1000.0))
                    sb.append("Lat\u00EAncia HTTP: $pingMs ms\n")
                    sb.append("Download: $mbps MB/s (${baixados / 1024} KB em $downMs ms)\n")
                    sb.append("Status: rede operacional \u2705")
                } catch (e: Exception) {
                    sb.append("Falha no teste de rede: ${e.message}")
                }
                txtResultadoRede.post {
                    txtResultadoRede.text = sb.toString()
                    val temaAgora = AppGlobalThemeEngine.obterTemaAtual(context)
                    txtResultadoRede.setTextColor(if (temaAgora.isLight) Color.parseColor("#0F766E") else Color.parseColor("#22D3EE"))
                    redeEmAndamento = false
                }
            }.start()
        }
        btnRede.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        card.addView(btnRede)

        host.addView(card)
    }

    private fun lerFreqCoreMhz(coreId: Int, arquivo: String): Int {
        return try {
            val f = File("/sys/devices/system/cpu/cpu$coreId/cpufreq/$arquivo")
            if (f.exists() && f.canRead()) (f.readText().trim().toLong() / 1000L).toInt() else -1
        } catch (_: Exception) {
            -1
        }
    }

    private fun obterIpLocalIpv4(): String {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val intf = interfaces.nextElement()
                val addrs = intf.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (!addr.isLoopbackAddress && addr is Inet4Address) {
                        return addr.hostAddress ?: "N/D"
                    }
                }
            }
            "N/D"
        } catch (_: Exception) {
            "N/D"
        }
    }

    private fun criarCardDc(context: Context, corBordaHex: String): LinearLayout {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 10).toFloat()
                setColor(tema.bgCard())
                setStroke(dp(context, 2), tema.borderCard())
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, dp(context, 8)) }
        }
    }

    private fun criarLinhaSpec(context: Context, chave: String, valor: String): LinearLayout {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(context, 6), dp(context, 5), dp(context, 6), dp(context, 5))
            background = GradientDrawable().apply {
                setColor(tema.bgInput())
                setStroke(1, tema.borderCard())
            }
            addView(TextView(context).apply {
                text = chave
                textSize = 10.5f
                setTextColor(tema.textSecondary())
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(TextView(context).apply {
                text = valor
                textSize = 10.5f
                gravity = Gravity.END
                typeface = Typeface.MONOSPACE
                setTextColor(tema.textPrimary())
                tag = "spec_value"
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f)
            })
        }
    }

    private fun criarBotaoDc(context: Context, rotulo: String, corBgHex: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = rotulo
            textSize = 10.5f
            AppGlobalThemeEngine.estilizarBotaoPadrao(
                context,
                this,
                AppGlobalThemeEngine.EstiloBotaoApp.PRIMARIO
            )
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(2, 0, 2, 0)
            }
            setOnClickListener { onClick() }
        }
    }
}

