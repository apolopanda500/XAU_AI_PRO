package com.seuprojeto.copilot.automation.engine

import android.content.Context
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import com.seuprojeto.copilot.data.memory.CloudProgressSyncEngine
import com.seuprojeto.copilot.domain.rpg.MasterProgressionSystem
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.WeekFields
import java.util.Locale

data class SnapshotTemporalBrasil(
    val dataHoraFormatada: String,
    val diaSemana: String,
    val periodoDoDia: String,
    val diaDoAno: Int,
    val semanaDoAno: Int,
    val mesAtual: Int,
    val anoAtual: Int,
    val decadaAtual: Int,
    val minutosRestantesNoDia: Long
)

object BrazilianTemporalChronosEngine {

    private const val PREFS = "copilot_chronos_br_rj_v12"
    val FUSO_BRASIL_RJ: ZoneId = ZoneId.of("America/Sao_Paulo")
    private val LOCALE_BR = Locale("pt", "BR")

    private val FORMATADOR_COMPLETO = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss", LOCALE_BR)
    private val FORMATADOR_DIA = DateTimeFormatter.ofPattern("yyyy-MM-dd", LOCALE_BR)
    private val FORMATADOR_MES = DateTimeFormatter.ofPattern("yyyy-MM", LOCALE_BR)

    fun agoraBrasilRJ(): ZonedDateTime = ZonedDateTime.now(FUSO_BRASIL_RJ)

    fun obterSnapshotTemporalAtual(): SnapshotTemporalBrasil {
        val agora = agoraBrasilRJ()
        val weekFields = WeekFields.of(LOCALE_BR)
        val semana = agora.get(weekFields.weekOfWeekBasedYear())
        val ano = agora.year
        val decada = (ano / 10) * 10
        val inicioProximoDia = agora.toLocalDate().plusDays(1).atStartOfDay(FUSO_BRASIL_RJ)
        val minutosRestantes = Duration.between(agora, inicioProximoDia).toMinutes().coerceAtLeast(0L)
        val nomeDiaSemana = when (agora.dayOfWeek.value) {
            1 -> "Segunda-feira"
            2 -> "Terça-feira"
            3 -> "Quarta-feira"
            4 -> "Quinta-feira"
            5 -> "Sexta-feira"
            6 -> "Sábado"
            else -> "Domingo"
        }
        val periodo = when (agora.hour) {
            in 0..5 -> "Madrugada"
            in 6..11 -> "Manhã"
            in 12..17 -> "Tarde"
            else -> "Noite"
        }
        return SnapshotTemporalBrasil(
            dataHoraFormatada = "${agora.format(FORMATADOR_COMPLETO)} BRT (RJ)",
            diaSemana = nomeDiaSemana,
            periodoDoDia = periodo,
            diaDoAno = agora.dayOfYear,
            semanaDoAno = semana,
            mesAtual = agora.monthValue,
            anoAtual = ano,
            decadaAtual = decada,
            minutosRestantesNoDia = minutosRestantes
        )
    }

    suspend fun verificarViradaDeCiclosBrasil(
        context: Context,
        onNovoDiaIniciado: ((mensagemSaudacao: String) -> Unit)? = null
    ) {
        val agora = agoraBrasilRJ()
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val chaveDiaAtual = agora.format(FORMATADOR_DIA)
        val weekFields = WeekFields.of(LOCALE_BR)
        val chaveSemanaAtual = "${agora.year}-W${agora.get(weekFields.weekOfWeekBasedYear())}"
        val chaveMesAtual = agora.format(FORMATADOR_MES)
        val anoAtual = agora.year
        val decadaAtual = (anoAtual / 10) * 10

        val ultimoDia = prefs.getString("ultimo_dia_br", "") ?: ""
        val ultimaSemana = prefs.getString("ultima_semana_br", "") ?: ""
        val ultimoMes = prefs.getString("ultimo_mes_br", "") ?: ""
        val ultimoAno = prefs.getInt("ultimo_ano_br", -1)
        val ultimaDecada = prefs.getInt("ultima_decada_br", -1)

        if (ultimoDia.isEmpty()) {
            prefs.edit()
                .putString("ultimo_dia_br", chaveDiaAtual)
                .putString("ultima_semana_br", chaveSemanaAtual)
                .putString("ultimo_mes_br", chaveMesAtual)
                .putInt("ultimo_ano_br", anoAtual)
                .putInt("ultima_decada_br", decadaAtual)
                .apply()
            return
        }

        if (chaveDiaAtual != ultimoDia) {
            val diasVividos = prefs.getInt("total_dias_vividos", 1) + 1
            prefs.edit()
                .putString("ultimo_dia_br", chaveDiaAtual)
                .putInt("total_dias_vividos", diasVividos)
                .commit()
            try { CloudProgressSyncEngine.salvarProgressoOnlineCompleto(context, silencioso = true) } catch (_: Exception) {}
            try { MasterProgressionSystem.registrarEvento(context, MasterProgressionSystem.EventoReal.TURNO_COMPLETO) } catch (_: Exception) {}
            try { BackgroundLivingAndXpEngine.registrarAprendizadoDiarioReal(context, "Novo dia iniciado ($chaveDiaAtual · RJ) — Dia #$diasVividos da jornada.") } catch (_: Exception) {}
            val snap = obterSnapshotTemporalAtual()
            val saudacao = "🌅 Novo dia iniciado no Rio de Janeiro (${snap.diaSemana}, $chaveDiaAtual)! Dia #$diasVividos juntos • Missões diárias renovadas."
            CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Novo Dia Iniciado (RJ)", saudacao)
            onNovoDiaIniciado?.invoke(saudacao)
        }

        if (chaveSemanaAtual != ultimaSemana) {
            prefs.edit().putString("ultima_semana_br", chaveSemanaAtual).commit()
            CentralEventHub.registrar(CategoriaEvento.SOCIAL_RPG, "Nova Semana Iniciada", "Semana ${agora.get(weekFields.weekOfWeekBasedYear())} de $anoAtual • Metas semanais renovadas.")
        }
        if (chaveMesAtual != ultimoMes) {
            prefs.edit().putString("ultimo_mes_br", chaveMesAtual).commit()
            CentralEventHub.registrar(CategoriaEvento.SOCIAL_RPG, "Novo Mês Iniciado", "Mês ${agora.monthValue}/$anoAtual • Ciclo mensal iniciado.")
        }
        if (anoAtual != ultimoAno) {
            prefs.edit().putInt("ultimo_ano_br", anoAtual).commit()
            CentralEventHub.registrar(CategoriaEvento.SOCIAL_RPG, "Novo Ano Iniciado", "Feliz Ano Novo $anoAtual! Histórico e legado preservados.")
        }
        if (decadaAtual != ultimaDecada) {
            prefs.edit().putInt("ultima_decada_br", decadaAtual).commit()
            CentralEventHub.registrar(CategoriaEvento.SOCIAL_RPG, "Nova Década Iniciada", "Bem-vindo à década de $decadaAtual! Evolução histórica registrada.")
        }
    }

    fun gerarRelatorioTemporalParaUsuario(context: Context): String {
        val snap = obterSnapshotTemporalAtual()
        val horasFaltam = snap.minutosRestantesNoDia / 60
        val minsFaltam = snap.minutosRestantesNoDia % 60
        val diasJuntos = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("total_dias_vividos", 1)
        return "🕒 ${snap.dataHoraFormatada} · ${snap.diaSemana} (${snap.periodoDoDia}) | " +
                "Semana ${snap.semanaDoAno}, Dia ${snap.diaDoAno} de ${snap.anoAtual} (Década de ${snap.decadaAtual}). " +
                "Faltam ${horasFaltam}h ${minsFaltam}m para encerrar o dia (Dia #$diasJuntos juntos)."
    }
}
