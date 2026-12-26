package com.seuprojeto.copilot.automation.engine

import android.content.Context
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import org.json.JSONObject
import java.io.File

object AutoSessionResumeAndEasyCommands {

    private const val ARQUIVO_AUTOSAVE = "terminal_opencode_autosave.json"

    /**
     * Salva automaticamente o estado completo de todas as abas e da sessão ativa
     * a cada interação e no onPause/onStop (estilo OpenCode auto-resume).
     */
    fun salvarEstadoAutomatico(
        context: Context,
        abaAtivaId: Int,
        logsPorAba: Map<Int, String>,
        nomesAbas: Map<Int, String>
    ) {
        try {
            val snap = runCatching { BrazilianTemporalChronosEngine.obterSnapshotTemporalAtual() }.getOrNull()
            val dataRj = snap?.dataHoraFormatada ?: java.text.SimpleDateFormat("dd/MM HH:mm", java.util.Locale.getDefault()).format(java.util.Date())
            val root = JSONObject().apply {
                put("aba_ativa_id", abaAtivaId)
                put("ultima_atividade_rj", dataRj)
                put("timestamp_ms", System.currentTimeMillis())

                val abasJson = JSONObject()
                for ((id, conteudo) in logsPorAba) {
                    abasJson.put(id.toString(), JSONObject().apply {
                        put("nome", nomesAbas[id] ?: if (id == 1) "Principal" else "Agente #$id")
                        put("log", conteudo.takeLast(24_000))
                    })
                }
                put("abas", abasJson)
            }

            val destino = File(context.filesDir, ARQUIVO_AUTOSAVE)
            destino.writeText(root.toString(), Charsets.UTF_8)
        } catch (_: Exception) {}
    }

    /**
     * Restaura automaticamente todas as abas e sessões ao abrir o app (mesmo após desligar o aparelho).
     */
    fun restaurarEstadoAutomatico(context: Context): EstadoSessaoRestaurada? {
        val arquivo = File(context.filesDir, ARQUIVO_AUTOSAVE)
        if (!arquivo.exists() || arquivo.length() == 0L) return null

        return try {
            val root = JSONObject(arquivo.readText(Charsets.UTF_8))
            val abaAtiva = root.optInt("aba_ativa_id", 1)
            val ultimaData = root.optString("ultima_atividade_rj", "")
            val abasJson = root.optJSONObject("abas") ?: return null

            val logs = mutableMapOf<Int, String>()
            val nomes = mutableMapOf<Int, String>()
            val keys = abasJson.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val id = k.toIntOrNull() ?: continue
                val obj = abasJson.getJSONObject(k)
                nomes[id] = obj.optString("nome", if (id == 1) "Principal" else "Agente #$id")
                logs[id] = obj.optString("log", "")
            }

            if (logs.isEmpty()) return null
            runCatching { CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Auto-Resume Sessão", "Restaurado de $ultimaData") }
            EstadoSessaoRestaurada(abaAtiva, ultimaData, logs, nomes)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Traduz comandos simples em português natural (sem precisar de '/') para ações técnicas reais.
     */
    fun traduzirComandoFacilParaTecnico(entradaRaw: String): String {
        val txt = entradaRaw.trim()
        val low = txt.lowercase()

        return when {
            // Ajuda amigável
            low in setOf("?", "ajuda", "comandos", "menu", "como usar", "/ajuda") -> "/help"

            // Habilidades / Skills
            low in setOf("skills", "skill", "habilidades", "poderes", "/skills", "/skill") -> "/skills"

            // Sessões & Continuidade
            low in setOf("sessoes", "sessões", "minhas sessoes", "continuar", "/sessions") -> "/sessions"
            low.startsWith("salvar sessao ") || low.startsWith("salvar sessão ") ->
                "/session save " + txt.substringAfter(" ").substringAfter(" ").trim()
            low == "salvar" || low == "salvar tudo" || low == "salvar sessao" || low == "salvar sessão" ->
                "/session save auto_${System.currentTimeMillis() / 1000}"
            low.startsWith("carregar ") || low.startsWith("retomar ") ->
                "/session load " + txt.substringAfter(" ").trim()

            // Arquivos & Pastas / Canvas
            low in setOf("arquivos", "meus arquivos", "pasta", "ver arquivos", "/files") -> "/files"
            low in setOf("canvas", "ver canvas", "meus canvas", "meus projetos", "projetos", "/canvas") -> "/canvas listar"
            low in setOf("apps", "aplicativos", "meus apps", "/apps") -> "/apps"
            low in setOf("setup", "setup btcusd", "pre-op", "pre op") -> "/setup BTCUSD"

            // Modelos de IA
            low in setOf("modelos", "ias", "trocar ia", "trocar modelo", "/models") -> "/models"

            // Backup & Restauração
            low in setOf("backup", "exportar conta", "fazer backup") -> "/backup"
            low in setOf("restaurar", "restaurar conta") -> "/restore"

            // Repositórios
            low in setOf("repositorio", "repositório", "/repositorio", "/repo") -> "/sys repo_status"

            // Pesquisa Web
            low.startsWith("pesquisar ") || low.startsWith("pesquise ") || low.startsWith("buscar ") ->
                "/search " + txt.substringAfter(" ").trim()

            // Calculadora
            low.startsWith("calcular ") || low.startsWith("quanto é ") || low.startsWith("quanto e ") ->
                "/calc " + txt.substringAfter(" ").removePrefix("é ").removePrefix("e ").trim()

            else -> txt
        }
    }
}

data class EstadoSessaoRestaurada(
    val abaAtivaId: Int,
    val ultimaAtividadeRj: String,
    val logsPorAba: Map<Int, String>,
    val nomesAbas: Map<Int, String>
)
