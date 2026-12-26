/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Clima & Tempo — 10/10)
 * ============================================================================
 * 100% grátis via Open-Meteo (sem API Key), com timeouts e disconnect garantido.
 * ============================================================================
 */
package com.seuprojeto.copilot

import android.os.SystemClock
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

object ClimaTempo {

    data class Resumo(
        val tempC: Double,
        val ventoKmh: Double,
        val codigo: Int,
        val descricao: String,
        val maxC: Double,
        val minC: Double,
        val chuvaProb: Int
    )

    private const val CACHE_TTL_MS = 10 * 60_000L
    @Volatile private var cacheResumo: Resumo? = null
    @Volatile private var cacheChave: String = ""
    @Volatile private var cacheMs: Long = 0L

    private fun codigoParaTexto(c: Int): String = when (c) {
        0 -> "Céu limpo ☀️"
        1, 2, 3 -> "Parcialmente nublado ⛅"
        45, 48 -> "Neblina 🌫️"
        51, 53, 55 -> "Garoa 🌦️"
        56, 57 -> "Garoa congelante 🌨️"
        61, 63, 65 -> "Chuva 🌧️"
        66, 67 -> "Chuva congelante 🌨️"
        71, 73, 75 -> "Neve ❄️"
        77 -> "Grãos de neve 🌨️"
        80, 81, 82 -> "Pancadas de chuva 🌦️"
        85, 86 -> "Pancadas de neve 🌨️"
        95 -> "Tempestade ⛈️"
        96, 99 -> "Tempestade com granizo ⛈️"
        else -> "Tempo variável 🌤️"
    }

    fun buscar(lat: Double = -22.90, lon: Double = -43.56, forcarAtualizacao: Boolean = false): Resumo? {
        val chave = String.format(Locale.US, "%.2f_%.2f", lat, lon)
        val agora = SystemClock.elapsedRealtime()
        val salvo = cacheResumo
        if (!forcarAtualizacao && salvo != null && chave == cacheChave && (agora - cacheMs) < CACHE_TTL_MS) {
            return salvo
        }
        val urlStr = String.format(
            Locale.US,
            "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f" +
                "&current=temperature_2m,weather_code,wind_speed_10m" +
                "&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
                "&timezone=America%%2FSao_Paulo&forecast_days=1",
            lat,
            lon
        )
        val conn = runCatching {
            (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6_000
                readTimeout = 8_000
                setRequestProperty("User-Agent", "CopilotUltra3D/13.0")
            }
        }.getOrNull() ?: return salvo

        return try {
            if (conn.responseCode !in 200..299) return salvo
            val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = SafeReadingGuard.parseJsonSeguro(raw) ?: return salvo
            val cur = json.optJSONObject("current") ?: return salvo
            val daily = json.optJSONObject("daily") ?: return salvo

            val temp = cur.optDouble("temperature_2m", Double.NaN)
            val code = cur.optInt("weather_code", -1)
            val vento = cur.optDouble("wind_speed_10m", 0.0)
            val maxC = daily.optJSONArray("temperature_2m_max")?.optDouble(0, temp) ?: temp
            val minC = daily.optJSONArray("temperature_2m_min")?.optDouble(0, temp) ?: temp
            val chuva = daily.optJSONArray("precipitation_probability_max")?.optInt(0, 0) ?: 0
            if (temp.isNaN()) return salvo

            val novo = Resumo(temp, vento, code, codigoParaTexto(code), maxC, minC, chuva)
            cacheResumo = novo
            cacheChave = chave
            cacheMs = agora
            novo
        } catch (_: Exception) {
            salvo
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    fun dicaSaida(r: Resumo): String {
        val sb = StringBuilder()
        sb.append("🌡️ ${r.tempC.toInt()}°C (${r.minC.toInt()}–${r.maxC.toInt()}°C) · ${r.descricao}")
        if (r.chuvaProb >= 60) sb.append("\n☔ Leve guarda-chuva (chuva ${r.chuvaProb}%).")
        if (r.ventoKmh >= 30) sb.append("\n💨 Vento forte (${r.ventoKmh.toInt()} km/h).")
        if (r.tempC <= 15) sb.append("\n🧥 Frio: casaco.")
        if (r.tempC >= 30) sb.append("\n☀️ Calor: hidrate-se.")
        return sb.toString()
    }
}
