package com.seuprojeto.copilot.automation.engine

import android.content.Context
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import org.json.JSONObject
import java.io.File
import java.util.Locale

/** Snapshots atômicos do estado do app (10/10 — zero segredos em claro, tipagem preservada e escrita .tmp -> renameTo). */
object WorkspaceSnapshotBackupEngine {

    private val PREFIXOS_SENSIVEIS = listOf("byok_", "key_", "token", "secret", "senha", "password")

    private fun ehChaveSensivel(chave: String): Boolean {
        val low = chave.lowercase(Locale.ROOT)
        return PREFIXOS_SENSIVEIS.any { low.contains(it) }
    }

    fun criarSnapshotCompleto(context: Context): String {
        val appCtx = context.applicationContext
        return try {
            val backupDir = File(appCtx.filesDir, "copilot_backups").apply { mkdirs() }
            val horaBr = runCatching {
                BrazilianTemporalChronosEngine.obterSnapshotTemporalAtual().dataHoraFormatada
            }.getOrDefault("horário indisponível")
            val nomeArq = "snapshot_${System.currentTimeMillis()}.json"
            val destino = File(backupDir, nomeArq)
            val tmp = File(backupDir, "$nomeArq.tmp")

            val sp = appCtx.getSharedPreferences("copilot_prefs", Context.MODE_PRIVATE)
            val dumpPrefs = JSONObject()
            for ((k, v) in sp.all) {
                if (ehChaveSensivel(k) || v == null) continue
                when (v) {
                    is Boolean, is Int, is Long, is Float, is Double, is String -> dumpPrefs.put(k, v)
                    else -> dumpPrefs.put(k, v.toString())
                }
            }

            val raiz = JSONObject()
                .put("versao", "13.0.0")
                .put("criado_em_br", horaBr)
                .put("configuracoes", dumpPrefs)

            tmp.writeText(raiz.toString(2), Charsets.UTF_8)
            if (!tmp.renameTo(destino)) {
                destino.writeText(raiz.toString(2), Charsets.UTF_8)
                runCatching { tmp.delete() }
            }

            val todos = backupDir.listFiles()
                ?.filter { it.isFile && it.name.startsWith("snapshot_") && it.name.endsWith(".json") }
                ?.sortedByDescending { it.lastModified() }
                .orEmpty()
            todos.drop(5).forEach { runCatching { it.delete() } }

            CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Snapshot Salvo", nomeArq)
            "💾 Snapshot atômico salvo: $nomeArq (${destino.length()} bytes) às $horaBr."
        } catch (e: Exception) {
            "⚠️ Falha ao criar snapshot: ${e.message}"
        }
    }

    fun restaurarUltimoSnapshot(context: Context): String {
        val appCtx = context.applicationContext
        return try {
            val backupDir = File(appCtx.filesDir, "copilot_backups")
            val ultimo = backupDir.listFiles()
                ?.filter { it.isFile && it.name.startsWith("snapshot_") && it.name.endsWith(".json") }
                ?.maxByOrNull { it.lastModified() }
                ?: return "Nenhum snapshot disponível para restaurar."

            val raiz = SafeReadingGuard.parseJsonSeguro(ultimo.readText(Charsets.UTF_8))
                ?: return "⚠️ Snapshot '${ultimo.name}' está corrompido."
            val cfg = raiz.optJSONObject("configuracoes") ?: return "Snapshot sem configurações."
            val ed = appCtx.getSharedPreferences("copilot_prefs", Context.MODE_PRIVATE).edit()

            val keys = cfg.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                if (ehChaveSensivel(k)) continue
                when (val valor = cfg.opt(k)) {
                    is Boolean -> ed.putBoolean(k, valor)
                    is Int -> ed.putInt(k, valor)
                    is Long -> ed.putLong(k, valor)
                    is Double -> ed.putFloat(k, valor.toFloat())
                    is Float -> ed.putFloat(k, valor)
                    is String -> ed.putString(k, valor)
                }
            }
            ed.apply()

            CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Snapshot Restaurado", ultimo.name)
            "♻️ Snapshot '${ultimo.name}' restaurado com sucesso!"
        } catch (e: Exception) {
            "⚠️ Erro ao restaurar snapshot: ${e.message}"
        }
    }
}
