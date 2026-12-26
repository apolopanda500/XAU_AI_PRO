package com.seuprojeto.copilot.automation.engine

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.seuprojeto.copilot.CopilotSettings
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import com.seuprojeto.copilot.domain.rpg.MasterProgressionSystem
import com.seuprojeto.copilot.services.external.SocialMultiverseBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.LinkedHashSet

object UnifiedEcosystemRouter {

    const val URL_HUB_PRODUCAO = "https://onrender.com"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val mensagensJaEntregues = LinkedHashSet<String>()

    @Volatile
    var onNotificarMascoteUi: ((mensagem: String, falarVoz: Boolean) -> Unit)? = null

    @Volatile
    var onAtualizarCardsTela: (() -> Unit)? = null

    @Volatile
    var onAcionarVozViaNotificacao: (() -> Unit)? = null

    fun limparCallbacksUi() {
        onNotificarMascoteUi = null
        onAtualizarCardsTela = null
        onAcionarVozViaNotificacao = null
    }

    private fun notificarNaMainThread(mensagem: String, falarVoz: Boolean) {
        val podeFalar = falarVoz && CopilotSettings.vozAtiva
        if (Looper.myLooper() == Looper.getMainLooper()) {
            runCatching { onNotificarMascoteUi?.invoke(mensagem, podeFalar) }
        } else {
            mainHandler.post { runCatching { onNotificarMascoteUi?.invoke(mensagem, podeFalar) } }
        }
    }

    private fun atualizarCardsNaMainThread() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            runCatching { onAtualizarCardsTela?.invoke() }
        } else {
            mainHandler.post { runCatching { onAtualizarCardsTela?.invoke() } }
        }
    }

    /**
     * Ponto único para registrar qualquer conquista real, evoluir nível e avisar o mascote (10/10).
     * Retorna true se houve subida de nível.
     */
    fun registrarEventoRealEAtualizarTudo(
        context: Context,
        evento: MasterProgressionSystem.EventoReal,
        detalheOpcional: String? = null
    ): Boolean {
        val appCtx = context.applicationContext
        val novidades = MasterProgressionSystem.registrarEvento(appCtx, evento)
        val xpAtual = MasterProgressionSystem.obterXpAtual(appCtx)

        novidades.filter { it.startsWith("⬆️ NÍVEL") }.forEach { n ->
            notificarNaMainThread("🏆 $n", true)
        }
        novidades.filter { it.startsWith("🏅") }.forEach { n ->
            notificarNaMainThread(n, true)
        }

        if (novidades.isEmpty() && !detalheOpcional.isNullOrBlank()) {
            notificarNaMainThread("✨ +${evento.xpBase} XP • $detalheOpcional", false)
        } else if (novidades.isEmpty()) {
            notificarNaMainThread("✨ +${evento.xpBase} XP ($xpAtual XP total)", false)
        }

        atualizarCardsNaMainThread()
        return novidades.any { it.startsWith("⬆️ NÍVEL") }
    }

    /**
     * Monta o pacote oficial de telemetria real enviado a cada pulso para o Hub.
     */
    fun gerarPayloadTelemetriaReal(context: Context, modoAtual: String): JSONObject {
        val appCtx = context.applicationContext
        val patente = MasterProgressionSystem.obterPatenteAtual(appCtx)
        return JSONObject().apply {
            put("apelido", SocialMultiverseBridge.obterApelido(appCtx))
            put("modo", modoAtual)
            put("nivelRpg", patente.nivel)
            put("patente", patente.titulo)
            put("xpAtual", MasterProgressionSystem.obterXpAtual(appCtx))
            put("xpProximoNivel", patente.xpNecessario)
            put("metaAtual", patente.requisitoDesafio)
        }
    }

    /**
     * Verifica mensagens diretas enviadas por outros usuários online sem duplicar entregas.
     */
    fun verificarMensagensDeOutrosPilotos(context: Context, urlHub: String = URL_HUB_PRODUCAO) {
        val appCtx = context.applicationContext
        scope.launch {
            val feed = runCatching { SocialMultiverseBridge.sincronizarFeedSocial(appCtx, urlHub) }.getOrNull()
                ?: return@launch
            val diretas = feed.optJSONArray("novas_mensagens_diretas") ?: return@launch

            for (i in 0 until diretas.length()) {
                val msgObj = diretas.optJSONObject(i) ?: continue
                val remetente = msgObj.optString("remetente_nome", "Piloto")
                val tipo = msgObj.optString("tipo", "MENSAGEM")
                val conteudo = msgObj.optString("conteudo", "").trim()
                if (conteudo.isEmpty()) continue

                val assinatura = msgObj.optString("id", "${remetente}_${tipo}_${conteudo.hashCode()}")
                val inedita = synchronized(mensagensJaEntregues) {
                    if (assinatura in mensagensJaEntregues) false
                    else {
                        if (mensagensJaEntregues.size >= 80) {
                            mensagensJaEntregues.iterator().let { if (it.hasNext()) { it.next(); it.remove() } }
                        }
                        mensagensJaEntregues.add(assinatura)
                        true
                    }
                }
                if (!inedita) continue

                if (tipo == "PRESENTE_XP") {
                    withContext(Dispatchers.Main) {
                        registrarEventoRealEAtualizarTudo(
                            appCtx,
                            MasterProgressionSystem.EventoReal.INTERACAO_SOCIAL,
                            "Presente recebido de $remetente!"
                        )
                    }
                }

                CentralEventHub.registrar(CategoriaEvento.SOCIAL_RPG, "Direta de $remetente", conteudo.take(120))
                notificarNaMainThread("💬 Mensagem de $remetente: $conteudo", true)
            }
        }
    }
}
