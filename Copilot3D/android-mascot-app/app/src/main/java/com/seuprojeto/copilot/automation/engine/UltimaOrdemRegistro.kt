package com.seuprojeto.copilot.automation.engine

import android.content.Context
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Registro LOCAL da última ordem enviada pelo Copilot (/operar).
 *
 * Existe apenas para responder "a ordem saiu?" enquanto o hub não devolve a
 * confirmação da plataforma. Não guarda chave, saldo, ticket nem dado de conta — só o
 * payload de envio, o horário e o status do disparo.
 */
object UltimaOrdemRegistro {

    const val STATUS_ENVIADO = "enviado ao hub (sem confirmação da plataforma)"
    const val STATUS_FALHOU = "não enviado (serviço do mascote inativo)"
    const val STATUS_LOCAL = "não enviado (modo local ativo)"
    const val STATUS_REDE = "falha de rede (não chegou ao hub)"

    private const val PREF = "copilot_ultima_ordem"
    private const val K_HORA = "hora_ms"
    private const val K_PAYLOAD = "payload"
    private const val K_STATUS = "status"

    private val TZ_BR = TimeZone.getTimeZone("America/Sao_Paulo")

    data class Ordem(val horaMs: Long, val payload: String, val status: String)

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    /** Grava o disparo. Chamado no exato momento do envio (ou da falha de envio). */
    fun registrar(context: Context, payload: String, status: String) {
        val pLimpo = payload.trim()
        if (pLimpo.isEmpty()) return
        runCatching {
            prefs(context).edit()
                .putLong(K_HORA, System.currentTimeMillis())
                .putString(K_PAYLOAD, pLimpo.take(500))
                .putString(K_STATUS, status)
                .apply()
            val ativo = campo(pLimpo, "ativo") ?: "?"
            CentralEventHub.registrar(CategoriaEvento.MERCADO_MT5, "Ordem ($ativo)", status)
        }
    }

    fun limpar(context: Context) {
        runCatching {
            prefs(context).edit().clear().apply()
        }
    }

    /** Refina o status depois da resposta HTTP, sem apagar payload nem horário originais. */
    fun atualizarStatus(context: Context, status: String) {
        runCatching {
            val p = prefs(context)
            if (p.getLong(K_HORA, 0L) <= 0L) return
            p.edit().putString(K_STATUS, status).apply()
            val payload = p.getString(K_PAYLOAD, "").orEmpty()
            val ativo = campo(payload, "ativo") ?: "?"
            CentralEventHub.registrar(CategoriaEvento.MERCADO_MT5, "Status Ordem ($ativo)", status)
        }
    }

    /** Traduz o código HTTP do hub para um status honesto (o hub exige token: 401). */
    fun statusDoHttp(codigo: Int): String = when {
        codigo == 401 || codigo == 403 -> "hub recusou ($codigo - exige token)"
        codigo == 5203 -> "hub sem mercado (5203)"
        codigo in 200..299 -> "hub recebeu; aguardando confirmação da plataforma"
        else -> "hub recusou (HTTP $codigo)"
    }

    fun ler(context: Context): Ordem? {
        val p = prefs(context)
        val hora = p.getLong(K_HORA, 0L)
        val payload = p.getString(K_PAYLOAD, "").orEmpty()
        if (hora <= 0L || payload.isBlank()) return null
        return Ordem(hora, payload, p.getString(K_STATUS, "").orEmpty())
    }

    /** Extrai o token seguinte a uma chave do payload ("ativo", "lote", "alvo_usd"...). */
    private fun campo(payload: String, chave: String): String? {
        val partes = payload.split(" ").filter { it.isNotBlank() }
        val i = partes.indexOf(chave)
        return if (i >= 0) partes.getOrNull(i + 1) else null
    }

    private fun lado(payload: String): String =
        payload.split(" ").filter { it.isNotBlank() }.getOrNull(2)?.uppercase(Locale.US).orEmpty().ifBlank { "?" }

    private fun horaFormatada(ms: Long): String =
        SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale("pt", "BR")).apply { timeZone = TZ_BR }.format(Date(ms))

    /** Uma linha curta para encaixar no /status. */
    fun linhaCurta(context: Context): String {
        val o = ler(context) ?: return "nenhuma ordem enviada neste aparelho"
        val ativo = campo(o.payload, "ativo") ?: "?"
        val lote = campo(o.payload, "lote") ?: "?"
        val hora = SimpleDateFormat("HH:mm:ss", Locale("pt", "BR")).apply { timeZone = TZ_BR }.format(Date(o.horaMs))
        return "${lado(o.payload)} $ativo $lote · $hora · ${o.status}"
    }

    /** Bloco completo exibido pelo /ordem. */
    fun resumo(context: Context): String {
        val o = ler(context) ?: return "🧾 Nenhuma ordem registrada neste aparelho ainda.\n" +
            "Use /operar <ativo> <compra|venda> <lote> para preparar e enviar."

        val ativo = campo(o.payload, "ativo") ?: "?"
        val lote = campo(o.payload, "lote") ?: "?"
        val alvoUsd = campo(o.payload, "alvo_usd")
        val tpPts = campo(o.payload, "tppts")
        val slPts = campo(o.payload, "slpts")
        val semStop = o.payload.contains("sem_stop")

        val alvoTxt = when {
            alvoUsd != null -> "Alvo: $alvoUsd USD"
            tpPts != null -> "TP: $tpPts pts"
            else -> "Alvo: não definido (manual)"
        }
        val slTxt = when {
            slPts != null -> "SL: $slPts pts"
            semStop -> "SL: SEM STOP"
            else -> "SL: não informado"
        }

        return buildString {
            appendLine("🧾 ÚLTIMA ORDEM ENVIADA (registro local do Copilot)")
            appendLine("• Hora: ${horaFormatada(o.horaMs)} (Brasília)")
            appendLine("• Ativo: $ativo · Lado: ${lado(o.payload)} · Lote: $lote")
            appendLine("• $alvoTxt")
            appendLine("• $slTxt")
            appendLine("• Status: ${o.status}")
            appendLine("• Payload: ${o.payload}")
            appendLine()
            appendLine("⚠️ Isto registra o ENVIO, não a confirmação de execução da plataforma.")
            appendLine("   Posição, preço e P/L reais: plataforma → aba Negociação/Trade.")
            append("/ordem limpar  → apaga este registro")
        }
    }
}
