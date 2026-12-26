package com.seuprojeto.copilot.domain.rpg

import android.content.Context
import com.seuprojeto.copilot.automation.engine.BackgroundLivingAndXpEngine
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class CicloMissao(val id: String, val labelCurto: String) {
    DIARIA("DIA", "Hoje"),
    SEMANAL("SEM", "Semana"),
    MENSAL("MES", "Mês"),
    ANUAL("ANO", "Ano")
}

data class HabilidadePassivaNivel(
    val id: String,
    val icone: String,
    val nome: String,
    val efeitoCurto: String,
    val nivelDesbloqueio: Int
)

data class MissaoTemporalReal(
    val id: String,
    val ciclo: CicloMissao,
    val tituloCurto: String,
    val meta: Int,
    val xpRecompensa: Int
)

enum class PlanoJornada(val id: String, val icone: String, val nome: String, val focoCurto: String) {
    TRADER_ELITE("TRADER", "📈", "Mercado", "Análises, setups e alertas de mercado"),
    DEV_BUILDER("DEV", "💻", "Código", "Scripts, commits e projetos IDE"),
    PRODUTIVIDADE("FOCO", "⚡", "Rotina", "Tarefas, estudos e metas diárias"),
    EXPLORADOR_247("VIVO", "🌐", "Integral", "Evolução completa em todas áreas")
}

object ProgressionMissionsAndPlansEngine {

    private const val PREFS = "copilot_missions_plans_v12"
    private val TZ_BR: TimeZone = TimeZone.getTimeZone("America/Sao_Paulo")

    val PASSIVAS_POR_NIVEL = listOf(
        HabilidadePassivaNivel("PAS_1", "⚡", "Reflexo Rápido", "-15% latência na voz", 1),
        HabilidadePassivaNivel("PAS_2", "🔋", "Núcleo Econômico", "+20% autonomia", 3),
        HabilidadePassivaNivel("PAS_3", "🧠", "Memória Firme", "+25% contexto", 5),
        HabilidadePassivaNivel("PAS_4", "📊", "Olho de Águia", "Tendências rápidas", 8),
        HabilidadePassivaNivel("PAS_5", "🛡️", "Escudo Quântico", "Auto-backup", 12),
        HabilidadePassivaNivel("PAS_6", "👑", "Maestria Suprema", "+25% XP global", 18)
    )

    val MISSOES_TEMPORAIS = listOf(
        MissaoTemporalReal("D_VOZ", CicloMissao.DIARIA, "3 comandos voz/chat", 3, 60),
        MissaoTemporalReal("D_ATIVO", CicloMissao.DIARIA, "30 min parceria ativa", 30, 80),
        MissaoTemporalReal("D_GRAF", CicloMissao.DIARIA, "1 setup no gráfico", 1, 70),
        MissaoTemporalReal("S_TAREFAS", CicloMissao.SEMANAL, "15 ações/códigos", 15, 300),
        MissaoTemporalReal("S_BACKUP", CicloMissao.SEMANAL, "2 backups salvos", 2, 200),
        MissaoTemporalReal("M_HORAS", CicloMissao.MENSAL, "20h vividas juntos", 1200, 1200),
        MissaoTemporalReal("M_PROJETOS", CicloMissao.MENSAL, "30 setups/scripts", 30, 1000),
        MissaoTemporalReal("A_LENDA", CicloMissao.ANUAL, "365 ações no ano", 365, 10000),
        MissaoTemporalReal("A_MESTRE", CicloMissao.ANUAL, "Alcançar Nível 20+", 20, 15000)
    )

    fun obterPassivasDesbloqueadas(context: Context): List<Pair<HabilidadePassivaNivel, Boolean>> {
        val nivelAtual = try { MasterProgressionSystem.obterNivel(context) } catch (_: Exception) { 1 }
        return PASSIVAS_POR_NIVEL.map { it to (nivelAtual >= it.nivelDesbloqueio) }
    }

    /** Incremento atômico: UI, daemon e voz podem registrar a mesma missão juntos. */
    @Synchronized
    fun registrarProgressoMissaoReal(context: Context, idMissao: String, incremento: Int = 1) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val missao = MISSOES_TEMPORAIS.firstOrNull { it.id == idMissao } ?: return
        val chaveCicloAtual = gerarChaveTemporal(missao.ciclo)
        val chaveSalva = prefs.getString("periodo_${missao.id}", "")
        var progressoAtual = if (chaveSalva == chaveCicloAtual) prefs.getInt("prog_${missao.id}", 0) else {
            prefs.edit().putBoolean("coletada_${missao.id}", false).apply()
            0
        }
        progressoAtual = (progressoAtual + incremento).coerceIn(0, missao.meta)
        prefs.edit()
            .putString("periodo_${missao.id}", chaveCicloAtual)
            .putInt("prog_${missao.id}", progressoAtual)
            .apply()
    }

    fun obterStatusMissao(context: Context, missao: MissaoTemporalReal): Triple<Int, Boolean, Boolean> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val chaveCicloAtual = gerarChaveTemporal(missao.ciclo)
        val mesmaJanela = prefs.getString("periodo_${missao.id}", "") == chaveCicloAtual
        val prog = if (mesmaJanela) prefs.getInt("prog_${missao.id}", 0) else 0
        val coletada = if (mesmaJanela) prefs.getBoolean("coletada_${missao.id}", false) else false
        return Triple(prog, (prog >= missao.meta && !coletada), coletada)
    }

    /**
     * Coleta atômica: o teste "pronta" e a gravação de "coletada" precisam ser
     * uma única operação, senão dois toques rápidos pagam a mesma recompensa 2x.
     */
    @Synchronized
    fun coletarRecompensaMissao(context: Context, missao: MissaoTemporalReal): Boolean {
        val (_, pronta, _) = obterStatusMissao(context, missao)
        if (!pronta) return false
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("coletada_${missao.id}", true).apply()

        // XP consolidado (sem double-dip): processarEventoReal registra o contador de
        // missões/conquistas e concede o XP base do evento (50 * multiplicador de skill).
        // O delta da missão paga só a diferença para o valor declarado da missão.
        val baseEvento = MasterProgressionSystem.EventoReal.MISSAO_CONCLUIDA.xpBase
        val deltaMissao = (missao.xpRecompensa - baseEvento).coerceAtLeast(0)
        if (deltaMissao > 0) {
            try { MasterProgressionSystem.adicionarXp(context, deltaMissao, "Missão ${missao.tituloCurto}") } catch (_: Exception) {}
        }
        try { com.seuprojeto.copilot.MascotGamerProgression.addXp(context, missao.xpRecompensa, "INT") } catch (_: Exception) {}
        try { MasterProgressionSystem.processarEventoReal(context, MasterProgressionSystem.EventoReal.MISSAO_CONCLUIDA) } catch (_: Exception) {}
        try { BackgroundLivingAndXpEngine.registrarAprendizadoDiarioReal(context, "Missão ${missao.ciclo.labelCurto}: ${missao.tituloCurto}") } catch (_: Exception) {}
        CentralEventHub.registrar(CategoriaEvento.SOCIAL_RPG, "Missão Concluída", "${missao.tituloCurto} (+${missao.xpRecompensa} XP)")
        return true
    }

    fun obterPlanoAtivo(context: Context): PlanoJornada {
        val id = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("plano_jornada_id", PlanoJornada.EXPLORADOR_247.id)
        return PlanoJornada.entries.firstOrNull { it.id == id } ?: PlanoJornada.EXPLORADOR_247
    }

    fun selecionarPlanoJornada(context: Context, plano: PlanoJornada) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("plano_jornada_id", plano.id).apply()
        CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Plano Ativo", "${plano.icone} ${plano.nome}")
    }

    private fun gerarChaveTemporal(ciclo: CicloMissao): String {
        val cal = Calendar.getInstance(TZ_BR)
        val agora = Date()
        return when (ciclo) {
            CicloMissao.DIARIA -> SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TZ_BR }.format(agora)
            CicloMissao.SEMANAL -> "${cal.get(Calendar.YEAR)}-W${cal.get(Calendar.WEEK_OF_YEAR)}"
            CicloMissao.MENSAL -> SimpleDateFormat("yyyy-MM", Locale.US).apply { timeZone = TZ_BR }.format(agora)
            CicloMissao.ANUAL -> "${cal.get(Calendar.YEAR)}"
        }
    }
}
