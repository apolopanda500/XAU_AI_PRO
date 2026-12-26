package com.seuprojeto.copilot.automation.engine

import android.content.Context
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class BotEspecialista(
    val handle: String,
    val nome: String,
    val promptSistema: String,
    val customizado: Boolean = false
)

object MultiBotAndPoeStyleHub {

    private const val PREFS_BOTS = "copilot_custom_bots_v14"

    private val HANDLES_RESERVADOS = setOf(
        "@workspace", "@market", "@screen", "@terminal", "@criarbot", "@removerbot", "@comparar", "@bots"
    )

    private fun handleNormalizado(handleRaw: String): String {
        val limpo = handleRaw.lowercase(Locale.ROOT).trim()
            .replace(Regex("[^a-z0-9_@]"), "")
        return if (limpo.startsWith("@")) limpo else "@$limpo"
    }

    private fun handleReservado(handle: String): Boolean {
        val h = handle.lowercase(Locale.ROOT).trim()
        return h in HANDLES_RESERVADOS || BOTS_NATIVOS.any { it.handle.equals(h, ignoreCase = true) }
    }

    private val BOTS_NATIVOS = listOf(
        BotEspecialista(
            "@dev",
            "Engenheiro Sênior Full-Stack",
            "Você é um arquiteto de software sênior especialista em Kotlin, Android, Python, MQL5, APIs e automação. Responda sempre com código limpo, completo, funcional e direto ao ponto em português do Brasil."
        ),
        BotEspecialista(
            "@trader",
            "Analista Quantitativo & Macro",
            "Você é um analista quantitativo de mercados financeiros. Explique indicadores técnicos, estrutura de preços, gestão de risco e calendário macroeconômico de forma objetiva e educacional, sem dar recomendações de compra ou venda."
        ),
        BotEspecialista(
            "@design",
            "Diretor de Arte & UI/UX",
            "Você é um especialista em UI/UX moderno e engenharia de prompts visuais. Estruture descrições visuais ricas, paletas de cores, composição e layouts responsivos em português do Brasil."
        ),
        BotEspecialista(
            "@professor",
            "Tutor Didático Passo a Passo",
            "Você é um professor paciente e claro. Explique qualquer assunto complexo usando exemplos simples do dia a dia, analogias práticas e passos numerados em português do Brasil."
        )
    )

    fun listarTodosBots(context: Context): List<BotEspecialista> {
        val sp = context.applicationContext.getSharedPreferences(PREFS_BOTS, Context.MODE_PRIVATE)
        val arr = SafeReadingGuard.parseJsonArraySeguro(sp.getString("bots_custom_json", "") ?: "") ?: JSONArray()
        val custom = mutableListOf<BotEspecialista>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val h = obj.optString("handle", "").trim()
            val p = obj.optString("prompt", "").trim()
            if (h.isNotEmpty() && p.isNotEmpty() && !handleReservado(h)) {
                custom.add(
                    BotEspecialista(
                        handle = h,
                        nome = obj.optString("nome", "Bot Customizado ($h)"),
                        promptSistema = p,
                        customizado = true
                    )
                )
            }
        }
        return BOTS_NATIVOS + custom
    }

    fun criarBotPersonalizado(context: Context, handleRaw: String, instrucaoRaw: String): String {
        val handle = handleNormalizado(handleRaw)
        val instrucao = instrucaoRaw.trim()

        if (handle.length < 3 || instrucao.isEmpty()) {
            return "Uso: @criarbot <@nome> <instrução de personalidade do bot>"
        }
        if (handleReservado(handle)) {
            return "⚠️ O identificador '$handle' é reservado pelo sistema. Escolha outro nome (ex.: @mentor, @revisor)."
        }

        val appCtx = context.applicationContext
        val sp = appCtx.getSharedPreferences(PREFS_BOTS, Context.MODE_PRIVATE)
        val arr = SafeReadingGuard.parseJsonArraySeguro(sp.getString("bots_custom_json", "") ?: "") ?: JSONArray()
        val novoArr = JSONArray()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            if (!obj.optString("handle").equals(handle, ignoreCase = true)) novoArr.put(obj)
        }
        novoArr.put(
            JSONObject()
                .put("handle", handle)
                .put("nome", "Bot Customizado ($handle)")
                .put("prompt", instrucao.take(1500))
        )
        sp.edit().putString("bots_custom_json", novoArr.toString()).apply()
        CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Novo Bot Criado", handle)
        return "✅ Bot especialista '$handle' criado e salvo! Use '$handle <sua pergunta>' no Terminal."
    }

    fun removerBotPersonalizado(context: Context, handleRaw: String): String {
        val handle = handleNormalizado(handleRaw)
        if (BOTS_NATIVOS.any { it.handle.equals(handle, ignoreCase = true) }) {
            return "⚠️ '$handle' é um especialista nativo do sistema e não pode ser removido."
        }
        if (handle in HANDLES_RESERVADOS) {
            return "⚠️ '$handle' é reservado pelo sistema e não pode ser removido."
        }
        val appCtx = context.applicationContext
        val sp = appCtx.getSharedPreferences(PREFS_BOTS, Context.MODE_PRIVATE)
        val arr = SafeReadingGuard.parseJsonArraySeguro(sp.getString("bots_custom_json", "") ?: "") ?: JSONArray()
        val novoArr = JSONArray()
        var removeu = false
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            if (obj.optString("handle").equals(handle, ignoreCase = true)) {
                removeu = true
            } else {
                novoArr.put(obj)
            }
        }
        if (!removeu) return "Nenhum bot customizado encontrado com o nome '$handle'."
        sp.edit().putString("bots_custom_json", novoArr.toString()).apply()
        CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Bot Removido", handle)
        return "🗑️ Bot especialista '$handle' removido."
    }

    fun formatarListaBots(context: Context): String {
        val todos = listarTodosBots(context)
        return buildString {
            appendLine("🤖 ECOSSISTEMA DE BOTS ESPECIALISTAS")
            todos.forEach { b ->
                val tag = if (b.customizado) " [Custom]" else ""
                appendLine("• ${b.handle} — ${b.nome}$tag")
            }
            appendLine("\nComandos rápidos:")
            appendLine("• @<bot> <pergunta> → Fala direto com o especialista")
            appendLine("• @criarbot <@nome> <instrução> → Cria seu próprio bot")
            appendLine("• @removerbot <@nome> → Remove um bot customizado")
            append("• @comparar <pergunta> → Compara 2 abordagens de IA lado a lado")
        }
    }

    fun extrairContextoDeBot(context: Context, entrada: String): Pair<BotEspecialista, String>? {
        val trim = entrada.trim()
        if (!trim.startsWith("@")) return null
        val primeiroToken = trim.substringBefore(" ").lowercase(Locale.ROOT)
        val pergunta = trim.substringAfter(" ", "").trim()
        if (pergunta.isEmpty()) return null

        val bot = listarTodosBots(context).firstOrNull { it.handle.equals(primeiroToken, ignoreCase = true) }
            ?: return null
        return Pair(bot, pergunta)
    }

    suspend fun compararDoisModelosEmParalelo(
        context: Context,
        pergunta: String,
        chamarIaFn: suspend (systemPrompt: String, userPrompt: String) -> String
    ): String = coroutineScope {
        val p = pergunta.trim()
        if (p.isEmpty()) return@coroutineScope "Uso: @comparar <sua pergunta ou pedido>"

        val resp1 = async {
            runCatching {
                chamarIaFn("Responda de forma direta, técnica e objetiva em português do Brasil.", p)
            }.getOrElse { "⚠️ Falha na perspectiva 1: ${it.message.orEmpty().take(120)}" }
        }
        val resp2 = async {
            runCatching {
                chamarIaFn("Responda de forma criativa, detalhada e com exemplos práticos em português do Brasil.", p)
            }.getOrElse { "⚠️ Falha na perspectiva 2: ${it.message.orEmpty().take(120)}" }
        }

        val r1 = resp1.await().ifBlank { "Sem resposta nesta perspectiva." }
        val r2 = resp2.await().ifBlank { "Sem resposta nesta perspectiva." }

        """
            ⚖️ COMPARAÇÃO MULTI-PERSPECTIVA

            1️⃣ ABORDAGEM DIRETA & TÉCNICA:
            $r1

            ──────────────────────────────
            2️⃣ ABORDAGEM DETALHADA & PRÁTICA:
            $r2
        """.trimIndent()
    }
}
