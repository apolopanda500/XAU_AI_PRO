package com.seuprojeto.copilot

import android.content.Context
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Ponte Android -> Hub -> EA MQL5 (CopilotChartPainter.mq5).
 * O app só ENFILEIRA o cenário; o EA anexado ao gráfico do MT5 desenha
 * entrada/stop/alvos e a projeção. Nenhuma ordem é enviada por aqui.
 */
object Mt5ChartBridgeClient {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    private val JSON = "application/json; charset=utf-8".toMediaType()

    fun enviarSetup(context: Context, setup: SetupMascote, aoConcluir: (Boolean, String) -> Unit) {
        val corpo = JSONObject().apply {
            put("simbolo", setup.simbolo)
            put("timeframe", setup.timeframe)
            put("direcao", setup.direcao)
            put("nome", setup.nome)
            put("entrada", setup.entrada)
            put("stop", setup.stop)
            put("alvo1", setup.alvo1)
            put("alvo2", setup.alvo2)
            put("confianca", setup.confianca)
            put("rr1", setup.rr1)
            put("rr2", setup.rr2)
            put("racional", setup.racional)
            put("origem", "ANDROID_MASCOTE_GRAFICO")
            put("criado_em", setup.criadoEm)
        }.toString()
        postar(context, "/grafico/desenhar", corpo) { ok, msg -> aoConcluir(ok, msg) }
    }

    fun limparGrafico(context: Context, simbolo: String, aoConcluir: (Boolean, String) -> Unit) {
        val corpo = JSONObject().apply {
            put("simbolo", simbolo.uppercase(Locale.US))
            put("acao", "LIMPAR")
            put("origem", "ANDROID_MASCOTE_GRAFICO")
        }.toString()
        postar(context, "/grafico/desenhar", corpo, aoConcluir)
    }

    private fun postar(context: Context, rota: String, corpo: String, aoConcluir: (Boolean, String) -> Unit) {
        val appCtx = context.applicationContext
        val base = DynamicEndpointManager.getUrl(appCtx).trimEnd('/')
        val token = DynamicEndpointManager.getToken(appCtx)
        val url = "$base$rota"
        val reqBuilder = Request.Builder().url(url).post(corpo.toRequestBody(JSON))
        if (token.isNotBlank()) reqBuilder.addHeader("x-token", token)
        val request = reqBuilder.build()

        runCatching {
            Thread {
                var ok = false
                var msg = "Falha ao falar com o hub"
                runCatching {
                    client.newCall(request).execute().use { resp ->
                        val txt = resp.body?.string().orEmpty()
                        ok = resp.isSuccessful
                        msg = when {
                            ok -> "Cenário enfileirado para a plataforma de negociação"
                            resp.code == 401 -> "Token do hub inválido (Ajustes > Cloud)"
                            else -> "Hub HTTP ${resp.code}: ${txt.take(120)}"
                        }
                    }
                }.onFailure { msg = "Sem conexão com o hub: ${it.message?.take(80)}" }
                android.os.Handler(android.os.Looper.getMainLooper()).post { aoConcluir(ok, msg) }
            }.apply { isDaemon = true }.start()
        }.onFailure { aoConcluir(false, "Não foi possível enviar: ${it.message}") }
    }
}
