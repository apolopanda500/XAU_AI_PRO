package com.seuprojeto.copilot.automation.engine

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import com.seuprojeto.copilot.ui.design.DisplayRefreshRateAndVsyncEngine
import com.seuprojeto.copilot.ui.design.Mt5ProfitMarketSuiteBuilder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class DiagnosticoPermissoesAndroid(
    val sobreposicao: Boolean,
    val acessibilidade: Boolean,
    val bateriaSemRestricao: Boolean,
    val microfone: Boolean,
    val camera: Boolean,
    val notificacoes: Boolean,
    val totalConcedidas: Int,
    val totalPossiveis: Int
)

/**
 * Governador autônomo do app (v13 Master).
 *
 * - Economia real de bateria: alterna entre 60–144 Hz e 30 FPS + polling espaçado.
 * - Auto-regeneração: ao reconectar, renova calendário TTL, retoma stream e limpa
 *   temporários antigos; verifica a última release oficial no GitHub.
 * - Auditoria das permissões máximas do Android e atalho para a tela exata.
 * - Higiene de espaço preservando workspace, chaves e backups.
 */
object AutonomousSelfHealingAndEcoGovernor {

    private const val LIMIAR_BATERIA_ECO = 25
    private const val LIMIAR_TEMP_ECO = 41.5
    private const val REPO_GITHUB = "apolopanda500/copilot-ultra-3d-system"

    private var networkCallbackRegistrado = false
    private var receiverBateriaRegistrado = false
    private var estavaOffline = false
    private val govScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    var modoEcoAtivo: Boolean = false
        private set

    @Volatile
    var fatorFpsEco: Float = 1.0f
        private set

    @Volatile
    var ultimoStatusTermico: String = "PERFORMANCE MÁXIMA"
        private set

    @Volatile
    var ultimaReleaseRemota: String = ""
        private set

    private val receiverBateria = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val ctx = context?.applicationContext ?: return
            aplicarEstadoTermicoEBateria(ctx)
        }
    }

    /** Inicia observadores de rede e bateria (idempotente). */
    fun iniciarObservadorAutonomo(context: Context) {
        val appCtx = context.applicationContext
        aplicarEstadoTermicoEBateria(appCtx)
        registrarReceiverBateria(appCtx)
        registrarNetworkCallback(appCtx)
    }

    private fun registrarReceiverBateria(context: Context) {
        if (receiverBateriaRegistrado) return
        try {
            ContextCompat.registerReceiver(
                context,
                receiverBateria,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            receiverBateriaRegistrado = true
        } catch (_: Exception) {}
    }

    private fun registrarNetworkCallback(context: Context) {
        if (networkCallbackRegistrado) return
        try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            estavaOffline = !OfflineResilienceAndLocalEngine.temInternetAtiva(context)

            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()

            cm.registerNetworkCallback(req, object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    if (estavaOffline) {
                        estavaOffline = false
                        executarCicloRegenerativoOnline(context)
                    }
                }

                override fun onLost(network: Network) {
                    if (!OfflineResilienceAndLocalEngine.temInternetAtiva(context)) {
                        estavaOffline = true
                        MultiAssetRealtimeStreamEngine.pararStream()
                        CentralEventHub.registrar(
                            CategoriaEvento.SISTEMA,
                            "Modo Offline Assumido",
                            "Operando com cache local, shell, áudio e motor determinístico."
                        )
                    }
                }
            })
            networkCallbackRegistrado = true
        } catch (_: Exception) {}
    }

    /** Avalia bateria, temperatura e PowerSaveMode e aplica o modo adequado. */
    fun avaliarEstadoTermicoEBateria(context: Context): String {
        aplicarEstadoTermicoEBateria(context.applicationContext)
        return ultimoStatusTermico
    }

    private fun aplicarEstadoTermicoEBateria(context: Context) {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val nivel = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 } ?: 100

        val intentBat = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val status = intentBat?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val carregando = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val tempC = (intentBat?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 300) ?: 300) / 10.0

        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val economiaSistema = pm.isPowerSaveMode

        val eco = !carregando && (economiaSistema || nivel <= LIMIAR_BATERIA_ECO || tempC >= LIMIAR_TEMP_ECO)
        if (eco != modoEcoAtivo) {
            modoEcoAtivo = eco
            aplicarPoliticaDeConsumo()
            CentralEventHub.registrar(
                CategoriaEvento.SISTEMA,
                if (eco) "Modo Eco Real Ativado" else "Performance Máxima",
                if (eco) "30 FPS, polling espaçado (15 s) e partículas reduzidas — IA e voz seguem ativas."
                else "Renderização 60–144 Hz e streaming em tempo real."
            )
        }
        fatorFpsEco = if (eco) 0.5f else 1.0f
        ultimoStatusTermico = if (eco) {
            "ECO REAL ATIVO ($nivel% · ${"%.1f".format(tempC)}°C · 30 FPS otimizado)"
        } else {
            "PERFORMANCE MÁXIMA ($nivel% · ${"%.1f".format(tempC)}°C · 60–144 Hz)"
        }
    }

    private fun aplicarPoliticaDeConsumo() {
        DisplayRefreshRateAndVsyncEngine.definirFpsAlvo(if (modoEcoAtivo) 30 else 0)
        MultiAssetRealtimeStreamEngine.intervaloFastPollMs = if (modoEcoAtivo) 15_000L else 1_200L
        MultiAssetRealtimeStreamEngine.intervaloAlertaMs = if (modoEcoAtivo) 15_000L else 2_000L
    }

    /**
     * Ciclo regenerativo disparado quando a internet retorna:
     * calendário TTL, stream do ativo em foco, limpeza de temporários e update check.
     */
    fun executarCicloRegenerativoOnline(context: Context) {
        val appCtx = context.applicationContext
        govScope.launch {
            try {
                EconomicCalendarTtlCacheEngine.obterCalendarioDiaJson(appCtx, 0, forcarRefresh = true)

                // Só retoma o stream se a UI do Mercado estiver montada: preserva o callback da tela.
                runCatching { Mt5ProfitMarketSuiteBuilder.retomarStreamFocado(appCtx) }

                limparTemporariosSeguros(appCtx)

                val infoUpdate = verificarUltimaReleaseGitHub()
                ultimaReleaseRemota = infoUpdate

                CentralEventHub.registrar(
                    CategoriaEvento.SISTEMA,
                    "Auto-Regeneração Concluída",
                    "Streaming e Calendário TTL sincronizados." +
                        if (infoUpdate.isNotBlank()) " $infoUpdate" else ""
                )
                runCatching { RealtimeNotificationCommandCenter.atualizarNotificacaoAgora(appCtx) }
            } catch (_: Exception) {}
        }
    }

    /** Limpa apenas temporários (cacheDir e *.tmp antigos), preservando workspace e backups. */
    fun limparTemporariosSeguros(context: Context): String {
        var bytesLiberados = 0L
        val agora = System.currentTimeMillis()
        val umDiaMs = 24L * 60L * 60L * 1000L
        val protegidos = listOf("copilot_workspace", "copilot_checkpoints", "backups")

        context.cacheDir?.walkTopDown()?.forEach { f ->
            if (!f.isFile) return@forEach
            val caminho = f.absolutePath
            if (protegidos.any { caminho.contains(it, ignoreCase = true) }) return@forEach
            val antigo = agora - f.lastModified() > umDiaMs
            if (antigo || f.name.endsWith(".tmp")) {
                val tam = f.length()
                if (runCatching { f.delete() }.getOrDefault(false)) bytesLiberados += tam
            }
        }
        val kb = bytesLiberados / 1024L
        return "Limpeza concluída: ${kb} KB de temporários removidos (Workspace e Backups intactos)."
    }

    /** Audita as permissões avançadas do Android. */
    fun auditarPermissoesMaximasAndroid(context: Context): DiagnosticoPermissoesAndroid {
        val overlay = Settings.canDrawOverlays(context)
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val batLivre = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            pm.isIgnoringBatteryOptimizations(context.packageName)
        } else true

        val mic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val cam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val notif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true

        val enabledServices = Settings.Secure.getString(
            context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: ""
        val acess = enabledServices.contains(context.packageName, ignoreCase = true)

        val lista = listOf(overlay, acess, batLivre, mic, cam, notif)
        return DiagnosticoPermissoesAndroid(
            sobreposicao = overlay,
            acessibilidade = acess,
            bateriaSemRestricao = batLivre,
            microfone = mic,
            camera = cam,
            notificacoes = notif,
            totalConcedidas = lista.count { it },
            totalPossiveis = lista.size
        )
    }

    /** Abre a tela exata de configuração da permissão pedida. */
    fun abrirConfiguracaoPermissao(context: Context, tipo: String) {
        val intent = when (tipo.uppercase()) {
            "OVERLAY" -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
            "BATERIA" -> Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
            "ACESSIBILIDADE" -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            else -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        }.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        try { context.startActivity(intent) } catch (_: Exception) {}
    }

    /** Consulta a última release oficial no GitHub Releases (silencioso). */
    fun verificarUltimaReleaseGitHub(): String {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL("https://api.github.com/repos/$REPO_GITHUB/releases/latest")
            conn = (url.openConnection() as HttpURLConnection).apply {
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "CopilotUltra3D/13.0")
                connectTimeout = 5_000
                readTimeout = 5_000
            }
            if (conn.responseCode != 200) return ""
            val obj = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val tag = obj.optString("tag_name", "")
            if (tag.isNotEmpty()) "Release remota: $tag" else ""
        } catch (_: Exception) {
            ""
        } finally {
            conn?.disconnect()
        }
    }
}
