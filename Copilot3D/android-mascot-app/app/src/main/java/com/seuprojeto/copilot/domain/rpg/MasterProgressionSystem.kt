/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System - MasterProgressionSystem
 * DESENVOLVEDOR & AUTOR: Henrique De Carvalho
 * CONTATO / WHATSAPP: +55 (21) 98315-8911
 * E-MAIL: rickjax123@gmail.com
 * PROPRIEDADE INTELECTUAL EXCLUSIVA - TODOS OS DIREITOS RESERVADOS
 * ============================================================================
 *
 * Sistema de progressao mestre: curva exponencial de 25 niveis, conquistas
 * auditaveis, titulos equipaveis e habilidades funcionais (max. 3 ativas).
 */

package com.seuprojeto.copilot.domain.rpg

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class PatenteNivel(
    val nivel: Int,
    val titulo: String,
    val xpNecessario: Int,
    val requisitoDesafio: String,
    val habilidadeDesbloqueada: String
)

data class ConquistaMestre(
    val id: String,
    val nome: String,
    val descricao: String,
    val metaNumerica: Int,
    val contadorKey: String,
    val tituloRecompensa: String,
    val bonusXp: Int
)

data class HabilidadeSistema(
    val id: String,
    val nome: String,
    val nivelMinimo: Int,
    val efeitoReal: String
)

object MasterProgressionSystem {

    private const val PREFS = "copilot_master_progression_v6"
    private const val KEY_NIVEL = "nivel_mestre"
    private const val KEY_XP = "xp_mestre"
    private const val KEY_XP_ACUMULADO = "xp_total_vida"
    private const val KEY_TITULO_ATIVO = "titulo_equipado"
    private const val KEY_CONQUISTAS_DESBLOQUEADAS = "conquistas_ok"
    private const val KEY_HABILIDADES_EQUIPADAS = "skills_equipadas"

    // Curva exponencial por uso real: XP_Necessário(Nível) = 250 + (Nível-1)² × 150
    val NIVEIS_25 = listOf(
        PatenteNivel(1, "Recruta Neural", 250, "Use o Copilot diariamente para iniciar sua evolução.", "Pulso Base 24/7"),
        PatenteNivel(2, "Operador Iniciante", 400, "Mantenha uso real no Terminal e Mercado.", "Radar de Proximidade"),
        PatenteNivel(3, "Explorador de Dados", 850, "Acumule XP com análises e comandos reais.", "Filtro Rápido Global"),
        PatenteNivel(4, "Vigia Cibernético", 1600, "Mantenha streak e uso contínuo.", "Escudo Anti-Doze"),
        PatenteNivel(5, "Analista de Sinais", 2650, "Estude mercado e execute comandos reais.", "Leitura Óptica ML Kit"),
        PatenteNivel(6, "Tático de Campo", 4000, "Crie arquivos e use IA com consistência.", "Aceleração de Voz TTS"),
        PatenteNivel(7, "Especialista em Rede", 5650, "Uso diário contínuo e produtivo.", "Radar Social Estendido"),
        PatenteNivel(8, "Engenheiro de Fluxo", 7600, "Automatize tarefas reais no Copilot.", "Automação Multi-App"),
        PatenteNivel(9, "Caçador de Padrões", 9850, "Analise mercado e dados com frequência.", "Análise Técnica Pro"),
        PatenteNivel(10, "Veterano Ultra", 12400, "Veterano de uso real de longo prazo.", "Aura Orbital Dourada"),
        PatenteNivel(11, "Mestre de Memória", 15250, "Uso avançado contínuo do Copilot.", "Busca Semântica Profunda"),
        PatenteNivel(12, "Sentinela Implacável", 18400, "Presença diária e produtiva.", "Auto-Revive Instantâneo"),
        PatenteNivel(13, "Estrategista Quântico", 21850, "Domínio de ferramentas avançadas.", "3 Ramos Paralelos Ativos"),
        PatenteNivel(14, "Comandante de Esquadrão", 25600, "Consistência de alto nível.", "Bônus Social +15% XP"),
        PatenteNivel(15, "Guardião Criptográfico", 29650, "Uso disciplinado e seguro.", "Cofre SHA-512 Blindado"),
        PatenteNivel(16, "Arquiteto de Sistemas", 34000, "Domina fluxos reais do Copilot.", "Troca Dinâmica de Modo"),
        PatenteNivel(17, "Oráculo de Mercado", 38650, "Análise de mercado recorrente.", "Alerta de Mercado Prioritário"),
        PatenteNivel(18, "Soberano Neural", 43600, "Uso real de elite.", "Física Spring Máxima"),
        PatenteNivel(19, "Titã Cibernético", 48850, "Retenção e disciplina de longo prazo.", "Esfera de Bloch 3D"),
        PatenteNivel(20, "Grão-Mestre Ultra", 54400, "Mestre do uso diário.", "Asas / Propulsores Apex"),
        PatenteNivel(21, "Entidade Transcendente", 60250, "Consistência excepcional.", "Sincronia Nuvem Instantânea"),
        PatenteNivel(22, "Avatar Supremo", 66400, "Uso contínuo de alto valor.", "Núcleo Branco-Quente"),
        PatenteNivel(23, "Lenda Viva 24/7", 72850, "Presença lendária.", "Presença Dimensional"),
        PatenteNivel(24, "Divindade Digital", 79600, "Quase no topo da evolução.", "Coroa Soberana Ultra"),
        PatenteNivel(25, "Ômega Absoluto", 86650, "Nível máximo por uso real contínuo.", "Maestria Total Irrestrita")
    )

    val CONQUISTAS = listOf(
        ConquistaMestre("C_PRIMEIRO_PASSO", "Despertar do Núcleo", "Conclua seu 1º turno real de 60 minutos.", 1, "cnt_turnos", "O Desperto", 100),
        ConquistaMestre("C_MARATONA_24H", "Operador Incansável", "Conclua 24 turnos reais de 60 minutos.", 24, "cnt_turnos", "Senhor do Tempo", 800),
        ConquistaMestre("C_MENTE_QUANTICA", "Cérebro Hiperdimensional", "Execute 50 consultas reais de IA.", 50, "cnt_ia", "Mente Quântica", 500),
        ConquistaMestre("C_OLHO_AGUIA", "Visão Onisciente", "Execute 40 varreduras reais de radar/visão.", 40, "cnt_radar", "Olho de Águia", 450),
        ConquistaMestre("C_EMBAIXADOR", "Voz da Comunidade", "Envie 20 interações reais para outros pilotos.", 20, "cnt_social", "Embaixador Global", 400),
        ConquistaMestre("C_GUARDIAO_COFRE", "Fortaleza Pós-Quântica", "Realize 3 backups criptografados do seu progresso.", 3, "cnt_backup", "Guardião do Cofre", 350),
        ConquistaMestre("C_CACADOR_MISSOES", "Executor Implacável", "Conclua 30 missões diárias ou semanais.", 30, "cnt_missoes", "Caçador de Elite", 750)
    )

    val HABILIDADES = listOf(
        HabilidadeSistema("SK_FOCO_XP", "Sinapse Acelerada (+10% XP)", 3, "Aumenta em 10% o ganho de XP em todas as ações reais."),
        HabilidadeSistema("SK_RADAR_PRO", "Varredura Profunda", 5, "Amplia a sensibilidade dos sinais no Mini-Radar."),
        HabilidadeSistema("SK_VOZ_ULTRA", "Modulação Neural", 7, "Libera ajustes finos de timbre e personas avançadas."),
        HabilidadeSistema("SK_TRADER_EDGE", "Instinto de Mercado", 10, "Prioriza alertas da plataforma de negociação com destaque visual."),
        HabilidadeSistema("SK_AURA_APEX", "Ressonância Ômega", 15, "Ativa efeitos visuais máximos e partículas orbitais.")
    )

    enum class EventoReal(val label: String, val xpBase: Int, val contadorKey: String) {
        TURNO_COMPLETO("Turno Real (60m)", 60, "cnt_turnos"),
        MISSAO_CONCLUIDA("Missão Verificada", 50, "cnt_missoes"),
        CONSULTA_IA("Raciocínio IA/Voz", 15, "cnt_ia"),
        VARREDURA_RADAR("Scan Radar/Visão", 20, "cnt_radar"),
        INTERACAO_SOCIAL("Conexão Social", 25, "cnt_social"),
        BACKUP_PQC("Backup Pós-Quântico", 45, "cnt_backup")
    }

    fun obterNivel(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_NIVEL, 1).coerceIn(1, 25)

    fun obterXpAtual(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_XP, 0).coerceAtLeast(0)

    /** XP total vitalício (nunca subtraído nos level-ups) para HUDs de nível/global. */
    fun obterXpTotalVida(context: Context): Int {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return maxOf(sp.getInt(KEY_XP_ACUMULADO, 0), sp.getInt(KEY_XP, 0)).coerceAtLeast(0)
    }

    fun obterPatenteAtual(context: Context): PatenteNivel =
        NIVEIS_25.firstOrNull { it.nivel == obterNivel(context) } ?: NIVEIS_25.last()

    fun obterTituloAtivo(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getString(KEY_TITULO_ATIVO, null) ?: obterPatenteAtual(context).titulo
    }

    fun equiparTitulo(context: Context, titulo: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_TITULO_ATIVO, titulo).apply()
    }

    fun listarTitulosDesbloqueados(context: Context): List<String> {
        val nivelAtual = obterNivel(context)
        val titulosPorNivel = NIVEIS_25.filter { it.nivel <= nivelAtual }.map { it.titulo }
        val desbloqueadasIds = obterIdsConquistasDesbloqueadas(context)
        val titulosPorConquista = CONQUISTAS.filter { it.id in desbloqueadasIds }.map { it.tituloRecompensa }
        return (titulosPorNivel + titulosPorConquista).distinct()
    }

    fun obterIdsConquistasDesbloqueadas(context: Context): Set<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(KEY_CONQUISTAS_DESBLOQUEADAS, emptySet()) ?: emptySet()

    fun obterValorContador(context: Context, contadorKey: String): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(contadorKey, 0)

    fun alternarHabilidadeEquipada(context: Context, skillId: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val atuais = (prefs.getStringSet(KEY_HABILIDADES_EQUIPADAS, emptySet()) ?: emptySet()).toMutableSet()
        if (skillId in atuais) {
            atuais.remove(skillId)
        } else {
            if (atuais.size >= 3) return false // Limite tático de 3 habilidades ativas
            atuais.add(skillId)
        }
        prefs.edit().putStringSet(KEY_HABILIDADES_EQUIPADAS, atuais).apply()
        return true
    }

    fun obterHabilidadesEquipadas(context: Context): Set<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(KEY_HABILIDADES_EQUIPADAS, emptySet()) ?: emptySet()

    @Synchronized
    fun adicionarXp(context: Context, xpGanhoRaw: Int, motivo: String = "") {
        val xpGanho = xpGanhoRaw.coerceAtLeast(1)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        var nivel = obterNivel(context)
        var xp = obterXpAtual(context) + xpGanho
        val xpTotalVida = prefs.getInt(KEY_XP_ACUMULADO, 0) + xpGanho
        while (nivel < 25) {
            val meta = NIVEIS_25.first { it.nivel == nivel }.xpNecessario
            if (xp >= meta) { xp -= meta; nivel++ } else break
        }
        prefs.edit().putInt(KEY_NIVEL, nivel).putInt(KEY_XP, xp).putInt(KEY_XP_ACUMULADO, xpTotalVida)
            .putString("ultimo_motivo_xp", motivo.take(120)).apply()
    }

    /** Alias semântico: registra evento real e concede XP/conquistas. */
    fun registrarEvento(context: Context, evento: EventoReal): List<String> =
        processarEventoReal(context, evento)

    /**
     * Registra progresso real, verifica conquistas e sobe nível.
     * Retorna lista de novidades (Level Up / Conquista) para notificar o usuário.
     */
    @Synchronized
    fun processarEventoReal(context: Context, evento: EventoReal): List<String> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val novidades = mutableListOf<String>()

        // 1. Incrementa contador real auditável
        val novoValorContador = prefs.getInt(evento.contadorKey, 0) + 1
        prefs.edit().putInt(evento.contadorKey, novoValorContador).apply()

        // 2. Calcula XP (com bônus de habilidade equipada se for SK_FOCO_XP)
        val skills = obterHabilidadesEquipadas(context)
        val multiplicador = if ("SK_FOCO_XP" in skills) 1.10 else 1.0
        var xpGanho = (evento.xpBase * multiplicador).toInt()

        // 3. Verifica conquistas reais alcançadas agora
        val conquistasJaObtidas = obterIdsConquistasDesbloqueadas(context).toMutableSet()
        for (c in CONQUISTAS) {
            if (c.contadorKey == evento.contadorKey && c.id !in conquistasJaObtidas && novoValorContador >= c.metaNumerica) {
                conquistasJaObtidas.add(c.id)
                xpGanho += c.bonusXp
                novidades.add("🏅 CONQUISTA: ${c.nome} (+${c.bonusXp} XP | Título '${c.tituloRecompensa}')")
            }
        }

        // 4. Aplica XP na curva exponencial de 25 níveis
        var nivel = obterNivel(context)
        var xp = obterXpAtual(context) + xpGanho
        val xpTotalVida = prefs.getInt(KEY_XP_ACUMULADO, 0) + xpGanho
        while (nivel < 25) {
            val meta = NIVEIS_25.first { it.nivel == nivel }.xpNecessario
            if (xp >= meta) {
                xp -= meta
                nivel++
                val novaPatente = NIVEIS_25.first { it.nivel == nivel }
                novidades.add("⬆️ NÍVEL $nivel ALCANÇADO: ${novaPatente.titulo} (Desbloqueou: ${novaPatente.habilidadeDesbloqueada})")
            } else {
                break
            }
        }

        prefs.edit()
            .putInt(KEY_NIVEL, nivel)
            .putInt(KEY_XP, xp)
            .putInt(KEY_XP_ACUMULADO, xpTotalVida)
            .putStringSet(KEY_CONQUISTAS_DESBLOQUEADAS, conquistasJaObtidas)
            .apply()

        return novidades
    }
}