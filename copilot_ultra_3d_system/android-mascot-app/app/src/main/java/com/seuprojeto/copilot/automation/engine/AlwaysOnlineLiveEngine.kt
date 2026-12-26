/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System - AlwaysOnlineLiveEngine
 * DESENVOLVEDOR & AUTOR: Henrique De Carvalho
 * CONTATO / WHATSAPP: +55 (21) 98315-8911
 * E-MAIL: rickjax123@gmail.com
 * PROPRIEDADE INTELECTUAL EXCLUSIVA - TODOS OS DIREITOS RESERVADOS
 * ============================================================================
 *
 * Motor de Presenca Continua 100% Online e Viva (24/7):
 * 1) Monitor de Rede Reativo (NetworkCallback) — detecta troca/recuperacao de
 *    Wi-Fi/4G/5G no milissegundo e dispara sincronia imediata.
 * 2) Heartbeat VIVO a cada 10s — envia telemetria (modo, nivel RPG, XP) para o
 *    Hub na nuvem e recebe comandos/alertas em tempo real (MT5, sinais, etc.).
 * 3) Roteamento Online-First — resiliente a rede instavel: rede de seguranca
 *    local fica por conta do app, nunca derruba o servico.
 */

package com.seuprojeto.copilot.automation.engine

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class LiveCloudStatus(
    val conectadoInternet: Boolean,
    val hubNuvemAtivo: Boolean,
    val latenciaMs: Long,
    val ultimoPulsoTimestamp: Long
)

class AlwaysOnlineLiveEngine(
    private val context: Context,
    private val urlHubNuvem: String,
    private val onStatusAlterado: (LiveCloudStatus) -> Unit,
    private val onComandoRemotoRecebido: (comando: String, payload: String) -> Unit
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private var jobHeartbeat: Job? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    @Volatile
    var isOnlineAgora: Boolean = verificarRedeImediata()
        private set

    fun iniciarModoSempreOnline(obterTelemetriaJson: () -> JSONObject) {
        registrarMonitorRedeTempoReal(obterTelemetriaJson)
        iniciarLoopHeartbeatVivo(obterTelemetriaJson)
    }

    private fun registrarMonitorRedeTempoReal(obterTelemetriaJson: () -> JSONObject) {
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                isOnlineAgora = true
                // Rede voltou: pulso imediato para a nuvem, sem esperar o ciclo de 10s
                scope.launch {
                    try {
                        enviarHeartbeatParaNuvem(obterTelemetriaJson())
                    } catch (_: Exception) {}
                }
            }

            override fun onLost(network: Network) {
                isOnlineAgora = verificarRedeImediata()
                scope.launch { notificarUi(hubAtivo = false, latencia = -1L) }
            }
        }

        try {
            connectivityManager.registerNetworkCallback(request, networkCallback!!)
        } catch (_: Exception) {
            // Sem permissao/callback indisponivel: o loop de 10s continua funcionando
        }
    }

    private fun iniciarLoopHeartbeatVivo(obterTelemetriaJson: () -> JSONObject) {
        if (jobHeartbeat?.isActive == true) return

        jobHeartbeat = scope.launch {
            while (isActive) {
                if (verificarRedeImediata()) {
                    isOnlineAgora = true
                    try {
                        enviarHeartbeatParaNuvem(obterTelemetriaJson())
                    } catch (_: Exception) {
                        notificarUi(hubAtivo = false, latencia = -1L)
                    }
                } else {
                    isOnlineAgora = false
                    notificarUi(hubAtivo = false, latencia = -1L)
                }
                // Pulso vivo a cada 10 segundos em tempo real
                delay(10_000L)
            }
        }
    }

    private suspend fun enviarHeartbeatParaNuvem(telemetria: JSONObject) {
        val inicio = System.currentTimeMillis()
        var conn: HttpURLConnection? = null
        try {
            val endpoint = "${urlHubNuvem.trimEnd('/')}/heartbeat"
            val token = try {
                val prefs = context.getSharedPreferences("copilot_prefs", Context.MODE_PRIVATE)
                prefs.getString("byok_copilot_hub_token", null) ?: prefs.getString("copilot_hub_token", null)
            } catch (_: Exception) { null }
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 6000
                readTimeout = 8000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                if (!token.isNullOrBlank()) setRequestProperty("X-Copilot-Token", token)
            }

            val corpo = JSONObject().apply {
                put("dispositivo", com.seuprojeto.copilot.services.external.SocialMultiverseBridge.obterIdUnicoUsuario(context))
                put("status", "VIVO_ONLINE")
                put("timestamp", System.currentTimeMillis())
                put("telemetria", telemetria)
            }

            conn.outputStream.use { it.write(corpo.toString().toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            val latencia = System.currentTimeMillis() - inicio

            if (code in 200..299) {
                val respostaTexto = conn.inputStream.bufferedReader().use { it.readText() }
                notificarUi(hubAtivo = true, latencia = latencia)
                processarComandosDaNuvem(respostaTexto)
            } else {
                notificarUi(hubAtivo = false, latencia = latencia)
            }
        } catch (_: Exception) {
            notificarUi(hubAtivo = false, latencia = -1L)
        } finally {
            try { conn?.disconnect() } catch (_: Exception) {}
        }
    }

    private suspend fun processarComandosDaNuvem(respostaJson: String) {
        try {
            val json = com.seuprojeto.copilot.data.memory.SafeReadingGuard.parseJsonSeguro(respostaJson) ?: return
            if (json.has("comando") && !json.isNull("comando")) {
                val cmd = json.getString("comando")
                val payload = json.optString("payload", "")
                withContext(Dispatchers.Main) {
                    onComandoRemotoRecebido(cmd, payload)
                }
            }
        } catch (_: Exception) {
            // Resposta sem comando/nao JSON: ignora silenciosamente
        }
    }

    private suspend fun notificarUi(hubAtivo: Boolean, latencia: Long) {
        val status = LiveCloudStatus(
            conectadoInternet = isOnlineAgora,
            hubNuvemAtivo = hubAtivo,
            latenciaMs = latencia,
            ultimoPulsoTimestamp = System.currentTimeMillis()
        )
        withContext(Dispatchers.Main) {
            onStatusAlterado(status)
        }
    }

    private fun verificarRedeImediata(): Boolean {
        val net = connectivityManager.activeNetwork ?: return false
        val caps = connectivityManager.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
               caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    fun encerrar() {
        jobHeartbeat?.cancel()
        scope.cancel()
        try {
            networkCallback?.let { connectivityManager.unregisterNetworkCallback(it) }
        } catch (_: Exception) {}
        networkCallback = null
    }
}
