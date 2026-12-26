package com.seuprojeto.copilot.data.memory

import com.seuprojeto.copilot.automation.engine.AutoLanguageDetectorAndTranslator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.CopyOnWriteArrayList

enum class CategoriaEvento(val badge: String) {
    SISTEMA("APP"),
    IA_VOZ("IA"),
    MERCADO_MT5("MERCADO"),
    ORDEM_REAL("ORDEM"),
    SOCIAL_RPG("JOGO"),
    ALERTA("ALERTA")
}

data class EventoCentralizado(
    val id: Long,
    val horaBr: String,
    val categoria: CategoriaEvento,
    val titulo: String,
    val detalhe: String,
    val timestampMs: Long = System.currentTimeMillis()
)

/** Central única de logs, mensagens, status de ordens MT5 e avisos de todo o app. */
object CentralEventHub {

    private const val MAX_EVENTOS = 120
    private val listaEventos = CopyOnWriteArrayList<EventoCentralizado>()
    private val ouvintesUi = CopyOnWriteArrayList<() -> Unit>()

    private val sdfBr = SimpleDateFormat("HH:mm:ss", Locale("pt", "BR")).apply {
        timeZone = TimeZone.getTimeZone("America/Sao_Paulo")
    }

    fun registrar(categoria: CategoriaEvento, titulo: String, detalhe: String = "") {
        val tituloTraduzido = AutoLanguageDetectorAndTranslator.traduzirAutomaticamenteParaPtBr(titulo.trim())
        val detalheTraduzido = AutoLanguageDetectorAndTranslator.traduzirAutomaticamenteParaPtBr(detalhe.trim())
        val agora = System.currentTimeMillis()
        val tituloNorm = tituloTraduzido.lowercase(Locale.getDefault())

        // Filtra ticks repetitivos de cotação em background para não poluir a linha do tempo.
        if (categoria == CategoriaEvento.MERCADO_MT5) {
            if (tituloNorm.contains("cotação atualiz") || tituloNorm.contains("cotacoes atualiz") || tituloNorm.contains("cotações atualiz")) return
            if (tituloNorm == "tick" || tituloNorm == "preço atualizado" || tituloNorm == "preco atualizado") return
        }

        // Nunca deduplica transições reais de ordens financeiras (Enviado -> Executado / Recusado).
        if (categoria != CategoriaEvento.ORDEM_REAL) {
            val primeiro = listaEventos.firstOrNull()
            if (primeiro != null && primeiro.categoria == categoria && primeiro.titulo.equals(tituloTraduzido, ignoreCase = true) && (agora - primeiro.timestampMs) < 30_000L) {
                listaEventos[0] = primeiro.copy(detalhe = detalheTraduzido, horaBr = sdfBr.format(Date(agora)), timestampMs = agora)
                notificarOuvintes()
                return
            }

            val recenteIgual = listaEventos.firstOrNull { it.categoria == categoria && it.titulo.equals(tituloTraduzido, ignoreCase = true) && it.detalhe == detalheTraduzido && (agora - it.timestampMs) < 10_000L }
            if (recenteIgual != null) return
        }

        val novo = EventoCentralizado(
            id = System.nanoTime(),
            horaBr = sdfBr.format(Date(agora)),
            categoria = categoria,
            titulo = tituloTraduzido,
            detalhe = detalheTraduzido,
            timestampMs = agora
        )
        listaEventos.add(0, novo)
        while (listaEventos.size > MAX_EVENTOS) {
            listaEventos.removeAt(listaEventos.size - 1)
        }
        notificarOuvintes()
    }

    /** Registra transições reais da ponte Hub <-> EA XAU_AI_PRO sem perda de histórico. */
    fun registrarStatusOrdemMt5(orderId: String, estado: String, detalhes: String) {
        val titulo = "Ordem $orderId · ${estado.uppercase(Locale.getDefault())}"
        registrar(CategoriaEvento.ORDEM_REAL, titulo, detalhes)
    }

    fun listarEventosRecentes(limite: Int = 30): List<EventoCentralizado> = listarPorFiltro(null, limite)

    fun listarPorFiltro(filtro: CategoriaEvento? = null, limite: Int = 30): List<EventoCentralizado> {
        val base = if (filtro == null) listaEventos else listaEventos.filter { it.categoria == filtro }
        return base.take(limite)
    }

    fun limparTudo() {
        listaEventos.clear()
        registrar(CategoriaEvento.SISTEMA, "Atividades apagadas.")
    }

    fun inscreverAtualizacao(callback: () -> Unit) {
        if (callback !in ouvintesUi) ouvintesUi.add(callback)
    }

    fun desinscreverAtualizacao(callback: () -> Unit) {
        ouvintesUi.remove(callback)
    }

    private fun notificarOuvintes() {
        ouvintesUi.forEach { runCatching { it.invoke() } }
    }
}
