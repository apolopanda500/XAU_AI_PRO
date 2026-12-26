package com.seuprojeto.copilot.automation.engine

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class ResumoSessaoSalva(val nome: String, val dataHora: String, val totalAbas: Int, val resumoPreview: String)

/** TerminalSessionVault (10/10): salvar/restaurar sessões completas multi-aba + workspace com segurança. */
object TerminalSessionVault {

    private val TZ_BR = TimeZone.getTimeZone("America/Sao_Paulo")
    private val mainHandler = Handler(Looper.getMainLooper())
    private val lock = Any()

    private fun pasta(context: Context): File =
        File(context.applicationContext.filesDir, "copilot_saved_sessions").apply { mkdirs() }

    @Volatile private var snapshotAbas: List<Pair<Int, String>> = listOf(1 to "Principal")
    @Volatile private var snapshotAbaAtiva: Int = 1
    @Volatile private var snapshotLogs: Map<Int, String> = emptyMap()
    @Volatile var restauradorUi: ((id: Int, titulo: String, conteudoLog: String, isAtiva: Boolean) -> Unit)? = null

    /** Chamado pela UI sempre que abas/logs mudam, para que /session capture o estado real. */
    fun registrarEstadoAbas(abas: List<Pair<Int, String>>, abaAtivaId: Int, logs: Map<Int, String> = emptyMap()) {
        snapshotAbas = abas.toList()
        snapshotAbaAtiva = abaAtivaId.coerceAtLeast(1)
        snapshotLogs = logs.toMap()
    }

    /** Salva usando o estado capturado da UI (sem tocar na UI da thread de IO). */
    fun salvarSessaoComEstadoAtual(context: Context, nomeSessaoRaw: String): Result<String> =
        salvarSessaoCompleta(context.applicationContext, nomeSessaoRaw, snapshotAbas, snapshotAbaAtiva)

    /** Restaura e delega a recriação das abas na Main Thread com segurança. */
    fun restaurarSessaoComUi(context: Context, nomeSessaoRaw: String): Result<String> =
        restaurarSessaoSalva(context.applicationContext, nomeSessaoRaw) { id, titulo, log, ativa ->
            mainHandler.post {
                runCatching { restauradorUi?.invoke(id, titulo, log, ativa) }
            }
        }

    fun salvarSessaoCompleta(
        context: Context,
        nomeSessaoRaw: String,
        abasAtuais: List<Pair<Int, String>>,
        abaAtivaId: Int
    ): Result<String> = synchronized(lock) {
        try {
            val appCtx = context.applicationContext
            val fmtCurto = SimpleDateFormat("ddMM_HHmm", Locale.US).apply { timeZone = TZ_BR }
            val nomeLimpo = nomeSessaoRaw.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_").trim('_').take(32)
                .ifEmpty { "trabalho_" + fmtCurto.format(Date()) }

            val abasSeguras = abasAtuais.ifEmpty { listOf(1 to "Principal") }
            val arrAbas = JSONArray()
            for ((id, titulo) in abasSeguras) {
                arrAbas.put(JSONObject().apply {
                    val logReal = snapshotLogs[id] ?: PersistentTerminalDaemon.obterLogAba(appCtx, id)
                    put("id", id)
                    put("titulo", titulo)
                    put("log", logReal.takeLast(18_000))
                })
            }

            val workspace = File(appCtx.filesDir, "copilot_workspace")
            val arquivosAtivos = if (workspace.exists()) {
                workspace.walkTopDown()
                    .filter { it.isFile && !it.name.endsWith(".bak") && !it.path.contains(".lixeira") }
                    .map { it.relativeTo(workspace).path.replace('\\', '/') }
                    .take(30)
                    .toList()
            } else emptyList()

            val dataBr = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("pt", "BR")).apply { timeZone = TZ_BR }.format(Date())
            val pacote = JSONObject().apply {
                put("nome", nomeLimpo)
                put("data_hora", dataBr)
                put("aba_ativa_id", abaAtivaId)
                put("abas", arrAbas)
                put("arquivos_workspace", JSONArray(arquivosAtivos))
            }

            val dir = pasta(appCtx)
            val destino = File(dir, "$nomeLimpo.json")
            val tmp = File(dir, "$nomeLimpo.json.tmp")
            tmp.writeText(pacote.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(destino)) {
                destino.writeText(pacote.toString(), Charsets.UTF_8)
                runCatching { tmp.delete() }
            }

            dir.listFiles()
                ?.filter { it.isFile && it.name.endsWith(".json") }
                ?.sortedByDescending { it.lastModified() }
                ?.drop(15)
                ?.forEach { runCatching { it.delete() } }

            CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Sessão Salva", "Trabalho '$nomeLimpo' (${abasSeguras.size} aba(s)).")
            Result.success("✅ Sessão '$nomeLimpo' salva ($dataBr) com ${abasSeguras.size} aba(s). Use: /session load $nomeLimpo")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Resumos leves das sessões salvas para cards/listas na UI (nome, data, abas, prévia do log). */
    fun obterResumosSessoes(context: Context): List<ResumoSessaoSalva> {
        val arquivos = pasta(context.applicationContext).listFiles()
            ?.filter { it.isFile && it.name.endsWith(".json") }
            ?.sortedByDescending { it.lastModified() }
            ?: return emptyList()
        return arquivos.mapNotNull { f ->
            val j = runCatching { SafeReadingGuard.parseJsonSeguro(f.readText(Charsets.UTF_8)) }.getOrNull() ?: return@mapNotNull null
            val abas = j.optJSONArray("abas") ?: JSONArray()
            val ultimaLinha = if (abas.length() > 0) {
                abas.optJSONObject(0)?.optString("log", "")?.lines()?.lastOrNull { it.isNotBlank() }?.take(60).orEmpty()
            } else ""
            ResumoSessaoSalva(
                nome = j.optString("nome", f.nameWithoutExtension),
                dataHora = j.optString("data_hora", ""),
                totalAbas = abas.length().coerceAtLeast(1),
                resumoPreview = ultimaLinha.ifBlank { "Pronta para continuar" }
            )
        }
    }

    fun restaurarSessaoSalva(
        context: Context,
        nomeSessaoRaw: String,
        onRecriarAbaNaUi: (id: Int, titulo: String, conteudoLog: String, isAtiva: Boolean) -> Unit
    ): Result<String> = synchronized(lock) {
        try {
            val appCtx = context.applicationContext
            val nomeBusca = nomeSessaoRaw.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val dir = pasta(appCtx)
            val candidatos = dir.listFiles()?.filter { it.isFile && it.name.endsWith(".json") }.orEmpty()

            val arquivo = if (nomeBusca.isBlank()) {
                candidatos.maxByOrNull { it.lastModified() }
            } else {
                File(dir, "$nomeBusca.json").takeIf { it.exists() }
                    ?: candidatos.firstOrNull { it.nameWithoutExtension.contains(nomeBusca, ignoreCase = true) }
            }

            if (arquivo == null || !arquivo.exists()) {
                return Result.failure(Exception("Nenhuma sessão salva${if (nomeBusca.isNotBlank()) " '$nomeBusca'" else ""}."))
            }

            val json = SafeReadingGuard.parseJsonSeguro(arquivo.readText(Charsets.UTF_8))
                ?: return Result.failure(Exception("Arquivo de sessão corrompido: ${arquivo.name}"))

            val nomeReal = json.optString("nome", arquivo.nameWithoutExtension)
            val dataSalva = json.optString("data_hora", "data desconhecida")
            val abaAtivaId = json.optInt("aba_ativa_id", 1)
            val arr = json.optJSONArray("abas") ?: JSONArray()

            // Backup de emergência: snapshot do estado ATUAL antes de sobrescrever no load.
            runCatching {
                val abasBackup = JSONArray()
                for ((idB, tituloB) in snapshotAbas) {
                    val logB = snapshotLogs[idB] ?: PersistentTerminalDaemon.obterLogAba(appCtx, idB)
                    if (logB.isNotBlank()) {
                        abasBackup.put(JSONObject().apply {
                            put("id", idB); put("titulo", tituloB); put("log", logB.takeLast(18_000))
                        })
                    }
                }
                if (abasBackup.length() > 0) {
                    val pacoteBackup = JSONObject().apply {
                        put("nome", "autosave_antes_load")
                        put("data_hora", SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("pt", "BR")).apply { timeZone = TZ_BR }.format(Date()))
                        put("aba_ativa_id", snapshotAbaAtiva)
                        put("abas", abasBackup)
                    }
                    File(dir, "autosave_antes_load.json").writeText(pacoteBackup.toString(), Charsets.UTF_8)
                }
            }

            val novosLogs = mutableMapOf<Int, String>()
            val novasAbas = mutableListOf<Pair<Int, String>>()

            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val id = item.optInt("id", i + 1)
                val titulo = item.optString("titulo", "Aba $id")
                val log = item.optString("log") + "\n[Sessão '$nomeReal' restaurada de $dataSalva - pronta para continuar]\n"

                novasAbas.add(id to titulo)
                novosLogs[id] = log
                PersistentTerminalDaemon.restaurarLogAba(appCtx, id, log)
                onRecriarAbaNaUi(id, titulo, log, id == abaAtivaId)
            }

            if (novasAbas.isNotEmpty()) {
                snapshotAbas = novasAbas
                snapshotAbaAtiva = abaAtivaId
                snapshotLogs = novosLogs
            }

            CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Sessão Restaurada", "Retomando '$nomeReal'.")
            Result.success("✅ Sessão '$nomeReal' restaurada ($dataSalva). Continue de onde parou!")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun removerSessaoSalva(context: Context, nomeSessaoRaw: String): String = synchronized(lock) {
        val nomeBusca = nomeSessaoRaw.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_")
        if (nomeBusca.isEmpty()) return "Uso: /session remove <nome_da_sessao>"
        val arquivo = File(pasta(context.applicationContext), "$nomeBusca.json")
        if (!arquivo.exists()) return "Sessão '$nomeBusca' não encontrada."
        return if (arquivo.delete()) "🗑️ Sessão '$nomeBusca' removida." else "⚠️ Não foi possível remover '$nomeBusca'."
    }

    fun listarSessoesDisponiveis(context: Context): String {
        val arquivos = pasta(context.applicationContext).listFiles()
            ?.filter { it.isFile && it.name.endsWith(".json") }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
        if (arquivos.isEmpty()) return "Nenhuma sessão salva. Use: /session save meu_projeto"
        return arquivos.joinToString("\n") { f ->
            val j = runCatching { SafeReadingGuard.parseJsonSeguro(f.readText(Charsets.UTF_8)) }.getOrNull()
            if (j != null) {
                val nome = j.optString("nome", f.nameWithoutExtension)
                val qtdAbas = j.optJSONArray("abas")?.length() ?: 1
                val data = j.optString("data_hora", "")
                "• $nome ($qtdAbas aba(s), $data)"
            } else {
                "• ${f.nameWithoutExtension}"
            }
        }
    }

    fun listarSessoesSalvas(context: Context): Result<String> = runCatching { listarSessoesDisponiveis(context) }
}
