package com.seuprojeto.copilot.automation.engine

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Cache TTL Diário do Calendário Econômico (v13).
 *
 * - Cada janela diária do calendário é guardada em disco com a chave do dia
 *   oficial de Brasília (America/Sao_Paulo) + o offset navegado.
 * - TTL curto de 6 horas; a virada do dia em Brasília invalida a chave
 *   automaticamente (novo dia = nova chave = novo download).
 * - Offline: devolve o último JSON íntegro salvo, sem travar a UI.
 * - Valida o JSON antes de persistir (aceita array ou objeto).
 */
object EconomicCalendarTtlCacheEngine {

    private const val PREFS = "copilot_calendar_ttl_cache_v13"
    private const val TTL_MS = 6L * 60L * 60L * 1000L
    private const val TZ_BR = "America/Sao_Paulo"

    private val tzBr: TimeZone get() = TimeZone.getTimeZone(TZ_BR)
    private val localeBr = Locale("pt", "BR")

    private fun diaBrasilia(): String =
        SimpleDateFormat("yyyy-MM-dd", localeBr).apply { timeZone = tzBr }.format(Date())

    /** URL do TradingView para a janela de 24h do dia navegado (offset em dias). */
    fun montarUrlCalendarioDia(diaOffset: Int): String {
        val fmtUtc = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val cal = Calendar.getInstance(tzBr).apply {
            add(Calendar.DAY_OF_YEAR, diaOffset)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val de = fmtUtc.format(cal.time)
        cal.add(Calendar.DAY_OF_YEAR, 1)
        val ate = fmtUtc.format(cal.time)
        return "https://economic-calendar.tradingview.com/events?from=$de&to=$ate&countries=US,EU,GB,JP,BR,AU,CA,CH,NZ"
    }

    /**
     * JSON bruto do calendário para o dia navegado, com Cache TTL Diário.
     * Só vai à rede quando o cache expira, o dia muda ou `forcarRefresh = true`.
     */
    fun obterCalendarioDiaJson(
        context: Context,
        diaOffset: Int = 0,
        forcarRefresh: Boolean = false
    ): String {
        val chave = "dia_${diaOffset}_${diaBrasilia()}"
        val headers = mapOf(
            "User-Agent" to "Mozilla/5.0 (Linux; Android 13) CopilotUltra3D/13.0",
            "Origin" to "https://www.tradingview.com",
            "Referer" to "https://www.tradingview.com/",
            "Accept" to "application/json"
        )
        return obterJsonComTtl(context, chave, montarUrlCalendarioDia(diaOffset), headers, forcarRefresh)
    }

    /** Reserva semanal (ForexFactory) também cacheada, usada quando a fonte principal falha. */
    fun obterFallbackSemanalJson(context: Context, forcarRefresh: Boolean = false): String {
        val chave = "ff_semana_${diaBrasilia()}"
        return obterJsonComTtl(
            context = context,
            chave = chave,
            url = "https://nfs.faireconomy.media/ff_calendar_thisweek.json",
            headers = mapOf("User-Agent" to "CopilotUltra3D/13.0"),
            forcarRefresh = forcarRefresh
        )
    }

    /**
     * Busca Esta Semana + Próxima Semana e mescla em um único array cronológico.
     * Permite ver eventos futuros mesmo offline (último JSON íntegro salvo).
     */
    fun obterCalendarioCompletoComFuturo(context: Context, forcarRefresh: Boolean = false): String {
        val chave = "ff_futuro_${diaBrasilia()}"
        return obterJsonMescladoComTtl(
            context = context,
            chave = chave,
            urls = listOf(
                "https://nfs.faireconomy.media/ff_calendar_thisweek.json",
                "https://nfs.faireconomy.media/ff_calendar_nextweek.json"
            ),
            forcarRefresh = forcarRefresh
        )
    }

    private fun obterJsonMescladoComTtl(
        context: Context,
        chave: String,
        urls: List<String>,
        forcarRefresh: Boolean
    ): String {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val jsonSalvo = sp.getString("json_$chave", "") ?: ""
        val tsSalvo = sp.getLong("ts_$chave", 0L)
        val agora = System.currentTimeMillis()

        if (!forcarRefresh && jsonSalvo.isNotEmpty() && (agora - tsSalvo) in 0 until TTL_MS) {
            return jsonSalvo
        }

        val combinado = JSONArray()
        for (url in urls) {
            val baixado = baixarJson(url, mapOf("User-Agent" to "CopilotUltra3D/13.0")) ?: continue
            try {
                val arr = JSONArray(baixado)
                for (i in 0 until arr.length()) combinado.put(arr.getJSONObject(i))
            } catch (_: Exception) {}
        }

        if (combinado.length() > 0) {
            val finalStr = combinado.toString()
            sp.edit()
                .putString("json_$chave", finalStr)
                .putLong("ts_$chave", agora)
                .apply()
            return finalStr
        }
        return jsonSalvo
    }

    private fun obterJsonComTtl(
        context: Context,
        chave: String,
        url: String,
        headers: Map<String, String>,
        forcarRefresh: Boolean
    ): String {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val jsonSalvo = sp.getString("json_$chave", "") ?: ""
        val tsSalvo = sp.getLong("ts_$chave", 0L)
        val agora = System.currentTimeMillis()

        val cacheValido = !forcarRefresh &&
            jsonSalvo.isNotEmpty() &&
            (agora - tsSalvo) in 0 until TTL_MS
        if (cacheValido) return jsonSalvo

        val baixado = baixarJson(url, headers)
        if (baixado != null) {
            sp.edit()
                .putString("json_$chave", baixado)
                .putLong("ts_$chave", agora)
                .apply()
            return baixado
        }
        // Offline / feed instável: devolve o último cache íntegro.
        return jsonSalvo
    }

    private fun baixarJson(url: String, headers: Map<String, String>): String? {
        var connRef: HttpURLConnection? = null
        return try {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 12_000
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
            }.also { connRef = it }
            if (conn.responseCode != 200) return null
            val texto = conn.inputStream.bufferedReader().use { it.readText() }.trim()
            if (texto.startsWith("[")) {
                JSONArray(texto) // valida
                texto
            } else if (texto.startsWith("{")) {
                JSONObject(texto) // valida
                texto
            } else null
        } catch (_: Exception) {
            null
        } finally { runCatching { connRef?.disconnect() } }
    }

    /** Texto discreto para o selo do calendário (ex.: "TTL 12m · renova em 348m"). */
    fun obterStatusCacheTtl(context: Context, diaOffset: Int = 0): String {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val chave = "dia_${diaOffset}_${diaBrasilia()}"
        val ts = sp.getLong("ts_$chave", 0L)
        if (ts <= 0L) return "TTL: vazio"
        val minAtras = ((System.currentTimeMillis() - ts) / 60_000L).coerceAtLeast(0L)
        // Rótulo curto e único para caber ao lado do botão ↻ sem truncar.
        return if (minAtras < 1L) "TTL: agora" else "TTL: ${minAtras}m"
    }

    fun limparCache(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }
}
