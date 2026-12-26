package com.seuprojeto.copilot.automation.engine

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Locale

object NetworkAndVpnPilotEngine {

    /**
     * Lê o estado real de Wi-Fi, Dados Móveis, validação de internet, Bluetooth e Túnel VPN ativo.
     */
    fun obterDiagnosticoRedeCompleto(context: Context): String {
        val appCtx = context.applicationContext
        val cm = appCtx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val net = cm?.activeNetwork
        val caps = cm?.getNetworkCapabilities(net)

        val validada = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        val sufixoVal = when {
            caps == null -> ""
            validada -> " (validado)"
            else -> " (local / internet não validada)"
        }

        val tipoConexao = when {
            caps == null -> "Sem conexão"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi conectado$sufixoVal"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Dados Móveis (4G/5G)$sufixoVal"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Cabo Ethernet$sufixoVal"
            else -> "Rede ativa$sufixoVal"
        }

        val vpnAtiva = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        val btManager = appCtx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val btAtivo = runCatching {
            btManager?.adapter?.state == BluetoothAdapter.STATE_ON
        }.getOrDefault(false)

        return "📡 Rede: $tipoConexao | VPN: ${if (vpnAtiva) "Ativa (Túnel protegido)" else "Desligada"} | Bluetooth: ${if (btAtivo) "Ligado" else "Desligado"}"
    }

    /**
     * Mede a latência real (ping TCP em ms) com relógio monotônico e fallback de DNS.
     */
    suspend fun testarLatenciaRealMs(): String = withContext(Dispatchers.IO) {
        val alvos = listOf("1.1.1.1" to "Cloudflare", "8.8.8.8" to "Google DNS")
        for ((host, nome) in alvos) {
            val ms = runCatching {
                val inicio = SystemClock.elapsedRealtime()
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host, 53), 2_500)
                }
                (SystemClock.elapsedRealtime() - inicio).coerceAtLeast(1L)
            }.getOrNull()

            if (ms != null) {
                return@withContext "⚡ Ping real: ${ms}ms ($nome respondendo)"
            }
        }
        "⚠️ Sem resposta de internet externa no momento."
    }

    /**
     * Abre o painel rápido do Android para Wi-Fi, Dados Móveis ou Bluetooth com fallback seguro.
     */
    fun abrirPainelConectividade(context: Context, comando: String): String {
        val appCtx = context.applicationContext
        val low = comando.lowercase(Locale.ROOT)
        return when {
            low.contains("bluetooth") -> {
                abrirIntentSegura(appCtx, Settings.ACTION_BLUETOOTH_SETTINGS, Settings.ACTION_SETTINGS)
                CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Rede", "Painel Bluetooth aberto")
                "🔵 Abrindo painel de Bluetooth."
            }
            low.contains("dados moveis") || low.contains("dados móveis") || low.contains("rede movel") || low.contains("4g") || low.contains("5g") -> {
                val principal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Settings.Panel.ACTION_INTERNET_CONNECTIVITY
                } else {
                    Settings.ACTION_DATA_ROAMING_SETTINGS
                }
                abrirIntentSegura(appCtx, principal, Settings.ACTION_WIRELESS_SETTINGS, Settings.ACTION_SETTINGS)
                CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Rede", "Painel Dados Móveis aberto")
                "📶 Abrindo controle de Dados Móveis e Internet."
            }
            else -> {
                val principal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Settings.Panel.ACTION_WIFI
                } else {
                    Settings.ACTION_WIFI_SETTINGS
                }
                abrirIntentSegura(appCtx, principal, Settings.ACTION_WIFI_SETTINGS, Settings.ACTION_WIRELESS_SETTINGS)
                CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Rede", "Painel Wi-Fi aberto")
                "📡 Abrindo controle de Wi-Fi."
            }
        }
    }

    private fun abrirIntentSegura(
        context: Context,
        acaoPrincipal: String,
        acaoFallback: String,
        acaoFallbackExtra: String? = null
    ) {
        val acoes = listOfNotNull(acaoPrincipal, acaoFallback, acaoFallbackExtra).distinct()
        for (acao in acoes) {
            val aberto = runCatching {
                context.startActivity(Intent(acao).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.isSuccess
            if (aberto) return
        }
    }

    /**
     * Abre o cliente VPN instalado (ou descobre dinamicamente qualquer cliente VPN no aparelho).
     */
    fun abrirClienteVpnInstalado(context: Context, pacotePreferido: String = ""): String {
        val appCtx = context.applicationContext
        val pm = appCtx.packageManager

        val pacotePreferidoLimpo = pacotePreferido.trim()
        val pacotesVpnInstalados = runCatching {
            val intentVpn = Intent(VpnService.SERVICE_INTERFACE)
            pm.queryIntentServices(intentVpn, 0)
                .mapNotNull { it.serviceInfo?.packageName }
                .filter { it != appCtx.packageName }
                .distinct()
        }.getOrDefault(emptyList())

        fun launchIntent(pacote: String): Intent? = runCatching {
            pm.getLaunchIntentForPackage(pacote)
        }.getOrNull()

        val pacoteAlvo = if (pacotePreferidoLimpo.isNotEmpty() && launchIntent(pacotePreferidoLimpo) != null) {
            pacotePreferidoLimpo
        } else {
            pacotesVpnInstalados.firstOrNull { launchIntent(it) != null }.orEmpty()
        }

        if (pacoteAlvo.isNotEmpty()) {
            val launch = pm.getLaunchIntentForPackage(pacoteAlvo)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (launch != null && runCatching { appCtx.startActivity(launch) }.isSuccess) {
                val labelApp = runCatching {
                    val info = pm.getApplicationInfo(pacoteAlvo, 0)
                    pm.getApplicationLabel(info).toString()
                }.getOrDefault(pacoteAlvo)
                CentralEventHub.registrar(CategoriaEvento.SISTEMA, "VPN", "Cliente $labelApp aberto")
                return "🛡️ Abrindo $labelApp para gerenciar o túnel VPN."
            }
        }

        abrirIntentSegura(appCtx, Settings.ACTION_VPN_SETTINGS, Settings.ACTION_WIRELESS_SETTINGS)
        return "🛡️ Abrindo configurações nativas de VPN do Android."
    }
}
