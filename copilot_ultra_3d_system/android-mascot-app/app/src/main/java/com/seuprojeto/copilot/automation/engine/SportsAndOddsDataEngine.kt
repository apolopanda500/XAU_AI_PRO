package com.seuprojeto.copilot.automation.engine

import android.content.Context
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

object SportsAndOddsDataEngine {

    suspend fun consultarEsportesAoVivo(context: Context, consultaRaw: String): String = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val low = consultaRaw.lowercase(Locale.ROOT).trim()

        val (ligaSlug, nomeLiga, sportOddsKey) = when {
            low.contains("nba") || low.contains("basquete") ->
                Triple("basketball/nba", "NBA (Basquete)", "basketball_nba")
            low.contains("champions") || low.contains("uefa") ->
                Triple("soccer/uefa.champions", "UEFA Champions League", "soccer_uefa_champs_league")
            low.contains("premier") || low.contains("ingles") || low.contains("inglês") ->
                Triple("soccer/eng.1", "Premier League", "soccer_epl")
            low.contains("libertadores") ->
                Triple("soccer/conmebol.libertadores", "CONMEBOL Libertadores", "soccer_conmebol_copa_libertadores")
            else ->
                Triple("soccer/bra.1", "Campeonato Brasileiro Série A", "soccer_brazil_campeonato")
        }

        val sb = StringBuilder("⚽ [ESPORTES AO VIVO · $nomeLiga]\n")
        var encontrouJogos = false

        val conn = runCatching {
            val url = URL("https://site.api.espn.com/apis/site/v2/sports/$ligaSlug/scoreboard")
            (url.openConnection() as HttpURLConnection).apply {
                setRequestProperty("User-Agent", "CopilotUltra3D/13.0")
                connectTimeout = 10_000
                readTimeout = 12_000
            }
        }.getOrNull()

        if (conn != null) {
            try {
                if (conn.responseCode == 200) {
                    val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val json = SafeReadingGuard.parseJsonSeguro(raw)
                    val events = json?.optJSONArray("events")
                    if (events != null && events.length() > 0) {
                        for (i in 0 until events.length().coerceAtMost(10)) {
                            val ev = events.optJSONObject(i) ?: continue
                            val nomeJogo = ev.optString("shortName", ev.optString("name", ""))
                            val statusObj = ev.optJSONObject("status")?.optJSONObject("type")
                            val estado = statusObj?.optString("shortDetail", "").orEmpty()

                            val comp = ev.optJSONArray("competitions")?.optJSONObject(0)
                            val competitors = comp?.optJSONArray("competitors")
                            val c0 = competitors?.optJSONObject(0)
                            val c1 = competitors?.optJSONObject(1)

                            val casaObj = when {
                                c0?.optString("homeAway") == "home" -> c0
                                c1?.optString("homeAway") == "home" -> c1
                                else -> c0
                            }
                            val foraObj = if (casaObj === c1) c0 else c1
                            val timeCasa = casaObj?.optJSONObject("team")?.optString("abbreviation", "").orEmpty()
                            val placarCasa = casaObj?.optString("score", "0").orEmpty()
                            val timeFora = foraObj?.optJSONObject("team")?.optString("abbreviation", "").orEmpty()
                            val placarFora = foraObj?.optString("score", "0").orEmpty()

                            if (timeCasa.isNotBlank() && timeFora.isNotBlank()) {
                                sb.appendLine("• $timeCasa $placarCasa x $placarFora $timeFora  ($estado)")
                            } else if (nomeJogo.isNotBlank()) {
                                sb.appendLine("• $nomeJogo  ($estado)")
                            }
                            encontrouJogos = true
                        }
                    }
                }
            } catch (_: Exception) {
            } finally {
                runCatching { conn.disconnect() }
            }
        }

        if (!encontrouJogos) {
            sb.appendLine("ℹ️ Nenhum jogo programado neste momento para $nomeLiga.")
        }

        val sp = appCtx.getSharedPreferences("copilot_free_models_2026", Context.MODE_PRIVATE)
        val oddsKey = sp.getString("key_odds", "")?.trim().orEmpty()
        if (oddsKey.isNotBlank() && (low.contains("odds") || low.contains("cotac") || low.contains("cotaç") || low.contains("bet"))) {
            val oddsTexto = buscarOddsReais(oddsKey, sportOddsKey)
            if (oddsTexto.isNotBlank()) {
                sb.appendLine("\n📊 [COTAÇÕES INFORMATIVAS · THE ODDS API]")
                sb.append(oddsTexto)
            }
        } else if (low.contains("odds") || low.contains("bet")) {
            sb.appendLine("\n💡 Dica: Para ver cotações (1X2) ao vivo, cadastre uma chave gratuita de the-odds-api.com com: /key odds SUA_CHAVE")
        }

        sb.append("\n\n🛡️ Dados puramente informativos e estatísticos (sem execução de apostas).")
        CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Consulta Esportes", nomeLiga)
        return@withContext sb.toString().trim()
    }

    private fun buscarOddsReais(apiKey: String, sportKey: String): String {
        val conn = runCatching {
            val url = URL("https://api.the-odds-api.com/v4/sports/$sportKey/odds/?apiKey=$apiKey&regions=eu&markets=h2h&oddsFormat=decimal")
            (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 12_000
            }
        }.getOrNull() ?: return ""

        return try {
            if (conn.responseCode != 200) return ""
            val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val arr = SafeReadingGuard.parseJsonArraySeguro(raw) ?: return ""
            val out = StringBuilder()
            for (i in 0 until arr.length().coerceAtMost(5)) {
                val game = arr.optJSONObject(i) ?: continue
                val home = game.optString("home_team", "")
                val away = game.optString("away_team", "")
                val book = game.optJSONArray("bookmakers")?.optJSONObject(0)
                val outcomes = book?.optJSONArray("markets")?.optJSONObject(0)?.optJSONArray("outcomes")
                if (outcomes != null && outcomes.length() >= 2) {
                    val listaOdds = (0 until outcomes.length()).mapNotNull { idx ->
                        val o = outcomes.optJSONObject(idx) ?: return@mapNotNull null
                        "${o.optString("name")}: ${String.format(Locale.US, "%.2f", o.optDouble("price", 0.0))}"
                    }.joinToString(" | ")
                    if (listaOdds.isNotEmpty()) out.appendLine("• $home vs $away → $listaOdds")
                }
            }
            out.toString().trim()
        } catch (_: Exception) {
            ""
        } finally {
            runCatching { conn.disconnect() }
        }
    }
}
