/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Modos de Trabalho — 10/10)
 * ============================================================================
 */
package com.seuprojeto.copilot

import android.content.Context
import android.content.SharedPreferences
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class ModoTrabalho(
    val id: String,
    val rotulo: String,
    val icone: String,
    val descricao: String,
    val prioridade: Int,
    val horarioSugerido: String
) {
    LIVRE("livre", "Livre", "🚶", "Mascote ativo e observando, sem ações automáticas na tela.", 0, "Sempre"),
    TAREFAS("tarefas", "Tarefas", "🎯", "Foco em tarefas e recompensas (com segurança).", 100, "Sempre"),
    TRADERS("traders", "Trader", "📈", "Foco em mercado e acompanhamento de trading.", 90, "Sempre"),
    AUTO_COMPLETAR("auto", "Auto-completar", "⚡", "Apoio para completar ações permitidas em apps.", 80, "Sempre"),
    INTEGRAL("integral", "Integral", "🧠", "Modo completo: estudo, criativo, social (leitura), saúde e vigilância.", 60, "Sempre");

    companion object {
        private val LEGADO_INTEGRAL = setOf("estudo", "social", "saude", "criativo", "vigilancia")
        fun porId(id: String?): ModoTrabalho {
            val limpo = id?.trim()?.lowercase(Locale.ROOT) ?: return LIVRE
            return when {
                limpo == "livre" -> LIVRE
                limpo in LEGADO_INTEGRAL -> INTEGRAL
                limpo == "auto" -> TAREFAS
                else -> entries.firstOrNull { it.id == limpo } ?: LIVRE
            }
        }
    }
}

object ModosTrabalho {

    private const val PREFS = "copilot_modos_trabalho"
    private val TZ_BR = TimeZone.getTimeZone("America/Sao_Paulo")
    private val LOCALE_BR = Locale("pt", "BR")

    private fun p(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun modoAtual(ctx: Context): ModoTrabalho =
        ModoTrabalho.porId(p(ctx).getString("modo_atual", ModoTrabalho.LIVRE.id))

    @Synchronized
    fun setModo(ctx: Context, modo: ModoTrabalho) {
        val appCtx = ctx.applicationContext
        p(appCtx).edit()
            .putString("modo_atual", modo.id)
            .putLong("ultima_ativacao", System.currentTimeMillis())
            .apply()
        registrarAtivacao(appCtx, modo)

        when (modo) {
            ModoTrabalho.LIVRE -> {
                runCatching { CicloTrabalho.parar(appCtx, "modo livre") }
                runCatching { TarefasAutomaticas.parar(appCtx) }
            }
            ModoTrabalho.TAREFAS, ModoTrabalho.AUTO_COMPLETAR -> {
                runCatching { CopilotSettings.tarefasAuto = true }
            }
            else -> Unit
        }

        runCatching { LivingMemory.registrar(appCtx, "MODOS", "Modo alterado para ${modo.rotulo} (${modo.icone}).") }
        runCatching { MascotOverlayService.instance?.atualizarModoLivre() }
    }

    fun ehLivre(ctx: Context): Boolean = modoAtual(ctx) == ModoTrabalho.LIVRE

    fun ehAtivo(ctx: Context): Boolean = modoAtual(ctx) != ModoTrabalho.LIVRE

    fun podeAgirNaTela(ctx: Context): Boolean = CopilotInteractionGuard.podeAgirNaTela(ctx)

    fun permiteTarefas(ctx: Context): Boolean {
        val appCtx = ctx.applicationContext
        if (!podeAgirNaTela(appCtx)) return false
        if (ehModo(appCtx, ModoTrabalho.TAREFAS) || ehModo(appCtx, ModoTrabalho.AUTO_COMPLETAR)) return true
        return runCatching {
            com.seuprojeto.copilot.automation.engine.SmartWorkModesEngine.modoAtivo.id in setOf(
                "TAREFAS", "AUTO_COMPLETAR", "JOGAR_P2E"
            )
        }.getOrDefault(false)
    }

    fun ehModo(ctx: Context, modo: ModoTrabalho): Boolean = modoAtual(ctx) == modo

    fun modosPrincipais(): List<ModoTrabalho> = listOf(
        ModoTrabalho.LIVRE,
        ModoTrabalho.TAREFAS,
        ModoTrabalho.TRADERS,
        ModoTrabalho.INTEGRAL
    )

    fun horarioOk(ctx: Context): Boolean {
        val modo = modoAtual(ctx)
        if (modo.horarioSugerido == "Sempre") return true
        val partes = modo.horarioSugerido.split("-")
        if (partes.size != 2) return true
        return runCatching {
            val agora = Calendar.getInstance(TZ_BR)
            val minAtual = agora.get(Calendar.HOUR_OF_DAY) * 60 + agora.get(Calendar.MINUTE)
            val inicio = partes[0].split(":").let { it[0].toInt() * 60 + it[1].toInt() }
            val fim = partes[1].split(":").let { it[0].toInt() * 60 + it[1].toInt() }
            minAtual in inicio..fim
        }.getOrDefault(true)
    }

    fun resumo(ctx: Context): String {
        val appCtx = ctx.applicationContext
        val m = modoAtual(appCtx)
        val energia = runCatching { AdaptiveBatteryGovernor.resumoCurto(appCtx) }.getOrDefault("")
        val base = "${m.icone} ${m.rotulo} — ${m.descricao}"
        return if (energia.isBlank()) base else "$base\n$energia"
    }

    fun listarModos(ctx: Context): List<Pair<ModoTrabalho, Boolean>> {
        val atual = modoAtual(ctx)
        return modosPrincipais().map { it to (it == atual) }
    }

    fun desativarTodos(ctx: Context) {
        setModo(ctx, ModoTrabalho.LIVRE)
    }

    fun historico(ctx: Context, limite: Int = 10): String {
        val linhas = p(ctx).getString("historico_modos", "").orEmpty().split('\n').filter { it.isNotBlank() }
        return if (linhas.isEmpty()) "Sem histórico de modos."
        else linhas.takeLast(limite.coerceAtLeast(1)).joinToString("\n")
    }

    @Synchronized
    private fun registrarAtivacao(ctx: Context, modo: ModoTrabalho) {
        val appCtx = ctx.applicationContext
        val agora = SimpleDateFormat("HH:mm:ss", LOCALE_BR).apply { timeZone = TZ_BR }.format(Date())
        val linhas = p(appCtx).getString("historico_modos", "").orEmpty()
            .split('\n').filter { it.isNotBlank() }.toMutableList()
        linhas.add("[$agora] ${modo.icone} ${modo.rotulo}")
        p(appCtx).edit().putString("historico_modos", linhas.takeLast(40).joinToString("\n")).apply()
    }
}
