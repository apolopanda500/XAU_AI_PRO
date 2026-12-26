package com.seuprojeto.copilot.domain.rpg

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class ObjetivoNivel(
    val nivel: Int,
    val tituloPatente: String,
    val xpNecessario: Int,
    val metaClara: String,
    val recompensaDesbloqueada: String
)

data class RegistroXpReal(
    val horaBr: String,
    val fonteAcao: String,
    val xpGanho: Int
)

object RealProgressionEngine {

    private const val PREFS = "copilot_real_progression_v5"
    private const val KEY_NIVEL = "nivel_atual"
    private const val KEY_XP_ATUAL = "xp_atual"
    private const val KEY_XP_TOTAL = "xp_total_historico"
    private const val KEY_LOG = "historico_xp_real"

    val TABELA_OBJETIVOS = listOf(
        ObjetivoNivel(1, "Aprendiz Cibernético", 100, "Ativar o mascote e completar 1 turno ou interação.", "Skins Base Masculino/Feminino"),
        ObjetivoNivel(2, "Operador de Campo", 250, "Acumular 250 XP em tarefas, radar ou chat.", "Desbloqueio de Paletas Neon"),
        ObjetivoNivel(3, "Explorador Neural", 450, "Executar varreduras de radar e usar comandos de voz.", "Acessórios Orbitais Nível 1"),
        ObjetivoNivel(4, "Analista Tático", 700, "Operar nos modos TRADERS, ESTUDO ou TAREFAS.", "Classe Tática & Escudo"),
        ObjetivoNivel(5, "Especialista Autônomo", 1000, "Manter ciclos ativos e concluir missões semanais.", "Skins Raras + Aura Elemental"),
        ObjetivoNivel(6, "Estrategista Quântico", 1400, "Utilizar raciocínio paralelo e visão de tela.", "Esfera de Bloch Aprimorada"),
        ObjetivoNivel(7, "Comandante de Frota", 1900, "Interagir com outros pilotos online no Hub.", "Emblema Social & Bônus de Equipe"),
        ObjetivoNivel(8, "Guardião do Núcleo", 2500, "Manter consistência diária sem falhas.", "Armadura Lendária"),
        ObjetivoNivel(9, "Arquiteto de Elite", 3200, "Dominar automações e personalizar vozes IA.", "Asas / Propulsores Máximos"),
        ObjetivoNivel(10, "Entidade Soberana", 4000, "Atingir maestria total de XP comprovado.", "Maestria Soberana Completa Liberada")
    )

    enum class AcaoRealXp(val descricao: String, val pontos: Int) {
        TURNO_60MIN_CONCLUIDO("Ciclo real de 60 min concluído", 40),
        MISSAO_DIARIA_CONCLUIDA("Missão diária verificada", 35),
        COMANDO_VOZ_OU_IA("Consulta real respondida pela IA", 10),
        SCAN_RADAR_EXECUTADO("Varredura real de radar/tela", 15),
        INTERACAO_SOCIAL_ENVIADA("Mensagem/Presente enviado a outro piloto", 20),
        PRESENTE_XP_RECEBIDO("XP recebido de outro usuário online", 25)
    }

    fun obterNivel(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_NIVEL, 1).coerceIn(1, 10)

    fun obterXpAtual(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_XP_ATUAL, 0).coerceAtLeast(0)

    fun obterObjetivoAtual(context: Context): ObjetivoNivel {
        val lv = obterNivel(context)
        return TABELA_OBJETIVOS.firstOrNull { it.nivel == lv } ?: TABELA_OBJETIVOS.last()
    }

    /**
     * Registra XP real de uma ação comprovada, sincroniza com o MasterProgressionSystem
     * e grava no histórico auditável. Retorna true se houve subida de nível.
     */
    @Synchronized
    fun registrarAcaoReal(context: Context, acao: AcaoRealXp): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        var nivel = obterNivel(context)
        var xp = obterXpAtual(context) + acao.pontos
        val xpTotal = prefs.getInt(KEY_XP_TOTAL, 0) + acao.pontos
        var subiuNivel = false

        while (nivel < 10) {
            val metaNivel = TABELA_OBJETIVOS.first { it.nivel == nivel }.xpNecessario
            if (xp >= metaNivel) {
                xp -= metaNivel
                nivel++
                subiuNivel = true
            } else {
                break
            }
        }

        prefs.edit()
            .putInt(KEY_NIVEL, nivel)
            .putInt(KEY_XP_ATUAL, xp)
            .putInt(KEY_XP_TOTAL, xpTotal)
            .apply()

        // Mantém o sistema mestre de 25 níveis sincronizado
        runCatching { MasterProgressionSystem.adicionarXp(context, acao.pontos, acao.descricao) }

        salvarLogAuditoria(context, acao.descricao, acao.pontos)
        return subiuNivel
    }

    private fun salvarLogAuditoria(context: Context, fonte: String, pontos: Int) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val array = runCatching { JSONArray(prefs.getString(KEY_LOG, "[]")) }.getOrDefault(JSONArray())

        val sdf = SimpleDateFormat("dd/MM HH:mm:ss", Locale("pt", "BR")).apply {
            timeZone = TimeZone.getTimeZone("America/Sao_Paulo")
        }

        val item = JSONObject().apply {
            put("hora", sdf.format(Date()))
            put("fonte", fonte)
            put("xp", pontos)
        }

        val novoArray = JSONArray().apply { put(item) }
        for (i in 0 until minOf(array.length(), 19)) {
            novoArray.put(array.getJSONObject(i))
        }
        prefs.edit().putString(KEY_LOG, novoArray.toString()).apply()
    }

    fun listarUltimosGanhosReais(context: Context): List<RegistroXpReal> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val array = runCatching { JSONArray(prefs.getString(KEY_LOG, "[]")) }.getOrNull() ?: return emptyList()
        return List(array.length()) { i ->
            val obj = array.getJSONObject(i)
            RegistroXpReal(
                horaBr = obj.optString("hora", "--:--"),
                fonteAcao = obj.optString("fonte", "Ação"),
                xpGanho = obj.optInt("xp", 0)
            )
        }
    }
}
