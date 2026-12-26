package com.seuprojeto.copilot.automation.engine

import android.content.Context
import com.seuprojeto.copilot.CopilotAccessibilityService
import com.seuprojeto.copilot.MainActivity
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer
import java.util.Locale

/**
 * UniversalVoiceIntentBridge (10/10)
 *
 * - Estágio 1 (<5ms): Piloto universal Android real (apps, alarme, clique, rolagem, digitação).
 * - Estágio 2: Cérebro semântico -> JSON estruturado -> ação real auditada.
 * - Segurança estrita: nunca abre ordem real, nem dispara push/deploy/commit por voz livre.
 */
object UniversalVoiceIntentBridge {

    private val PREFIXOS_BLOQUEADOS_VOZ = listOf(
        "/operar", "/git push", "/git commit", "/deploy", "/build-apk", "/rm", "/kill"
    )

    suspend fun interpretarEExecutarFalaLivre(
        context: Context,
        falaOriginal: String,
        falarResposta: (String) -> Unit
    ) {
        val appCtx = context.applicationContext
        val fala = falaOriginal.trim()
        if (fala.isEmpty()) return

        // 1) Estágio 1 (instantâneo <5ms): piloto universal Android real
        val acaoAndroid = try {
            UniversalAndroidAppPilot.executarAcaoUniversal(
                context = appCtx,
                service = CopilotAccessibilityService.instance,
                comando = fala
            )
        } catch (_: Exception) {
            ""
        }
        if (acaoAndroid.isNotBlank()) {
            falarResposta(acaoAndroid.take(220))
            return
        }

        // 2) Estágio 2: cérebro semântico universal -> JSON estruturado -> ação real
        val systemPrompt = """
            Você é o núcleo de compreensão de voz do Copilot no Android (estilo Google Assistente), pt-BR.
            Traduza a fala do usuário em UMA ação real deste catálogo. Responda APENAS JSON válido, nada mais:
            {
              "acao": "ABRIR_ABA | ABRIR_APP | ALARME | CLIMA | HORA | MERCADO | TERMINAL | CLIQUE_TELA | CONVERSA",
              "parametro": "valor exato (0..4 aba; nome do app; HH:MM; ativo; comando; texto do botão)",
              "fala_curta": "resposta natural curta em português do Brasil"
            }
            Abas: 0=Núcleo, 1=Arena, 2=Mercado, 3=Terminal, 4=Ajustes.
            NUNCA invente ordem real, pagamento, segredo, push/deploy. Se não for ação do app, use CONVERSA.
        """.trimIndent()

        val respostaIa = try {
            FreeModels2026Router.gerarCodigoOuResposta(appCtx, systemPrompt, fala)
        } catch (_: Exception) {
            ""
        }

        val json = extrairJson(respostaIa)
        if (json == null) {
            falarResposta(respostaIa.ifBlank { "Não consegui interpretar agora; tente reformular." }.take(220))
            return
        }

        val acao = json.optString("acao", "CONVERSA").uppercase(Locale.US)
        val param = json.optString("parametro", "").trim()
        val falaCurta = json.optString("fala_curta", "Feito!").ifBlank { "Feito!" }

        runCatching {
            CentralEventHub.registrar(CategoriaEvento.IA_VOZ, "Voz semântica ($acao)", "$fala -> $param")
        }

        when (acao) {
            "ABRIR_ABA" -> {
                val idx = param.toIntOrNull()?.coerceIn(0, 4) ?: detectarIndiceAba(param.ifBlank { fala })
                MainActivity.bridgeSelecionarAba(idx)
                falarResposta(falaCurta)
            }
            "ABRIR_APP" -> {
                val ok = runCatching {
                    SystemAppAndAlarmController.abrirQualquerAppPorNome(appCtx, param.ifBlank { fala })
                }.getOrDefault(false)
                falarResposta(if (ok) falaCurta else "Não encontrei esse aplicativo instalado.")
            }
            "ALARME" -> {
                val res = runCatching {
                    SystemAppAndAlarmController.configurarAlarmesDaFrase(appCtx, param.ifBlank { fala })
                }.getOrDefault("Não consegui configurar o alarme.")
                falarResposta(res.take(220))
            }
            "CLIMA" -> {
                val clima = try {
                    withContext(Dispatchers.IO) { consultarClimaRealOpenMeteoRJ() }
                } catch (_: Exception) {
                    "Sem conexão para verificar o clima no momento."
                }
                falarResposta(clima)
            }
            "HORA" -> {
                val rel = runCatching {
                    BrazilianTemporalChronosEngine.gerarRelatorioTemporalParaUsuario(appCtx)
                }.getOrDefault("")
                falarResposta(rel.ifBlank { falaCurta }.take(220))
            }
            "MERCADO" -> {
                MainActivity.bridgeSelecionarAba(2)
                val comandoMercado = param.ifBlank { "analise mercado" }
                if (ehComandoBloqueadoPorVoz(comandoMercado)) {
                    falarResposta("Abrindo a aba Mercado. Ordens reais exigem confirmação manual.")
                    return
                }
                try {
                    val out = CopilotProAgentCore(appCtx).processarEntradaUnificada(comandoMercado) { _, _, _ -> }
                    falarResposta(out.take(180).ifBlank { falaCurta })
                } catch (_: Exception) {
                    falarResposta(falaCurta)
                }
            }
            "TERMINAL" -> {
                MainActivity.bridgeSelecionarAba(3)
                val cmdTerm = param.ifBlank { fala }
                if (ehComandoBloqueadoPorVoz(cmdTerm)) {
                    falarResposta("Abrindo o Terminal. Comandos de deploy, push ou remoção exigem execução direta.")
                    return
                }
                try {
                    val out = CopilotProAgentCore(appCtx).processarEntradaUnificada(cmdTerm) { _, _, _ -> }
                    falarResposta(out.take(180).ifBlank { falaCurta })
                } catch (_: Exception) {
                    falarResposta(falaCurta)
                }
            }
            "CLIQUE_TELA" -> {
                val clicou = runCatching {
                    ScreenAutomationEngine.clicarPorTexto(CopilotAccessibilityService.instance, param)
                }.getOrDefault(false)
                falarResposta(if (clicou) falaCurta else "Não encontrei '$param' na tela atual.")
            }
            else -> falarResposta(falaCurta)
        }
    }

    private fun ehComandoBloqueadoPorVoz(comando: String): Boolean {
        val low = comando.lowercase(Locale.ROOT).trim()
        return PREFIXOS_BLOQUEADOS_VOZ.any { low.startsWith(it) }
    }

    /** Provedor real de clima, grátis e sem chave: Open-Meteo (Campo Grande, Rio de Janeiro). */
    private fun consultarClimaRealOpenMeteoRJ(): String {
        val conn = runCatching {
            val url = URL(
                "https://api.open-meteo.com/v1/forecast" +
                    "?latitude=-22.90&longitude=-43.56" +
                    "&current=temperature_2m,relative_humidity_2m" +
                    "&timezone=America%2FSao_Paulo"
            )
            (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 5_000
                readTimeout = 5_000
                requestMethod = "GET"
            }
        }.getOrNull() ?: return "Sem conexão para verificar o clima no momento."

        return try {
            if (conn.responseCode == 200) {
                val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val cur = SafeReadingGuard.parseJsonSeguro(raw)?.optJSONObject("current")
                    ?: return "Não consegui ler a temperatura agora."
                val temp = cur.optDouble("temperature_2m", Double.NaN)
                val umid = if (cur.has("relative_humidity_2m")) cur.optDouble("relative_humidity_2m", Double.NaN) else Double.NaN
                if (temp.isNaN()) {
                    "Não consegui ler a temperatura agora."
                } else {
                    val u = if (umid.isNaN()) "" else ", umidade de ${umid.toInt()}%"
                    val tempFmt = String.format(Locale.US, "%.1f", temp)
                    "Agora em Campo Grande, Rio de Janeiro, faz ${tempFmt}°C$u."
                }
            } else {
                "Não consegui consultar o radar meteorológico agora."
            }
        } catch (_: Exception) {
            "Sem conexão para verificar o clima no momento."
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    /** Índice real da aba por sinônimos (0=Núcleo 1=Arena 2=Mercado 3=Terminal 4=Ajustes). */
    fun detectarIndiceAba(texto: String): Int {
        val low = normalizarTexto(texto)
        return when {
            low.contains("arena") || low.contains("roupa") || low.contains("personagem") -> 1
            low.contains("mercado") || low.contains("grafico") || low.contains("trade") -> 2
            low.contains("terminal") || low.contains("codigo") || low.contains("ide") -> 3
            low.contains("ajuste") || low.contains("config") || low.contains("settings") -> 4
            else -> 0
        }
    }

    fun normalizarTexto(s: String): String =
        Normalizer.normalize(s.lowercase(Locale.ROOT).trim(), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")

    fun extrairJson(raw: String): JSONObject? {
        val i = raw.indexOf('{')
        val f = raw.lastIndexOf('}')
        if (i < 0 || f <= i) return null
        return SafeReadingGuard.parseJsonSeguro(raw.substring(i, f + 1))
    }
}
