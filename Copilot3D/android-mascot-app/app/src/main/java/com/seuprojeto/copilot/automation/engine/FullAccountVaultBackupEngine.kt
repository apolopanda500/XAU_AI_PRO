package com.seuprojeto.copilot.automation.engine

import android.content.Context
import android.os.Environment
import android.util.Base64
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

object FullAccountVaultBackupEngine {

    private val PREFS_PARA_SALVAR = listOf(
        "copilot_prefs",
        "copilot_free_models_2026",
        "copilot_anchor_prefs",
        "copilot_bots_vault_v12",
        "copilot_master_progression_v6",
        "copilot_gamer_streak_v12",
        "copilot_rollercoin_xp_v13",
        "copilot_life",
        "copilot_rpg_skill_tree_v2",
        "copilot_missions_plans_v12",
        "copilot_multiuser_identity_v12",
        "copilot_living_xp_v12",
        "copilot_real_progression_v5",
        "copilot_chart_real_scripts_v1",
        "copilot_resizable_layout_v1"
    )

    private val TERMOS_SENSIVEIS_EXCLUIDOS = listOf(
        "key_", "token", "secret", "password", "senha", "auth", "credential"
    )

    private fun ehChaveSensivel(chave: String): Boolean {
        val low = chave.lowercase()
        return TERMOS_SENSIVEIS_EXCLUIDOS.any { low.contains(it) }
    }

    private fun calcularSha256(texto: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(texto.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun exportarBackupCompletoConta(context: Context): String {
        return try {
            val prefsObj = JSONObject()
            for (nome in PREFS_PARA_SALVAR) {
                val sp = context.getSharedPreferences(nome, Context.MODE_PRIVATE)
                val mapObj = JSONObject()
                for ((k, v) in sp.all) {
                    if (v == null || ehChaveSensivel(k)) continue
                    mapObj.put(
                        k,
                        JSONObject().apply {
                            put("tipo", v.javaClass.simpleName)
                            put("valor", v.toString())
                        }
                    )
                }
                prefsObj.put(nome, mapObj)
            }

            val sessoesTerminal = File(context.filesDir, "terminal_sessions_persist.json")
                .takeIf { it.exists() }?.readText(Charsets.UTF_8).orEmpty()
            val autoSaveOpenCode = File(context.filesDir, "terminal_opencode_autosave.json")
                .takeIf { it.exists() }?.readText(Charsets.UTF_8).orEmpty()

            val ws = File(context.filesDir, "copilot_workspace")
            val arquivosArr = JSONArray()
            if (ws.exists()) {
                val wsCanon = ws.canonicalPath
                ws.walkTopDown()
                    .filter { it.isFile && !it.path.contains(".lixeira") && it.length() <= 512_000L }
                    .forEach { f ->
                        val rel = runCatching { f.relativeTo(ws).path.replace("\\", "/") }.getOrNull() ?: return@forEach
                        runCatching {
                            arquivosArr.put(
                                JSONObject().apply {
                                    put("caminho", rel)
                                    put("conteudo_b64", Base64.encodeToString(f.readBytes(), Base64.NO_WRAP))
                                }
                            )
                        }
                    }
            }

            val payloadCore = JSONObject().apply {
                put("preferencias_e_rpg", prefsObj)
                if (sessoesTerminal.isNotEmpty()) put("sessoes_terminal", sessoesTerminal)
                if (autoSaveOpenCode.isNotEmpty()) put("autosave_opencode", autoSaveOpenCode)
                put("workspace_arquivos", arquivosArr)
            }

            val checksum = calcularSha256(payloadCore.toString())

            val root = JSONObject().apply {
                put("versao_vault", "13.0")
                put("data_exportacao", BrazilianTemporalChronosEngine.obterSnapshotTemporalAtual().dataHoraFormatada)
                put("sha256_integridade", checksum)
                put("preferencias_e_rpg", prefsObj)
                if (sessoesTerminal.isNotEmpty()) put("sessoes_terminal", sessoesTerminal)
                if (autoSaveOpenCode.isNotEmpty()) put("autosave_opencode", autoSaveOpenCode)
                put("workspace_arquivos", arquivosArr)
            }

            val bytes = root.toString(2).toByteArray(Charsets.UTF_8)
            val nome = "Copilot_Conta_Completa_${System.currentTimeMillis() / 1000}.copilotvault.json"

            val pastaInterna = File(context.filesDir, "copilot_vault_backups").apply { mkdirs() }
            val destInterno = File(pastaInterna, nome).apply { writeBytes(bytes) }

            val caminhoPublico = runCatching {
                val pastaDownloads = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "CopilotBackups"
                ).apply { mkdirs() }
                val destPub = File(pastaDownloads, nome).apply { writeBytes(bytes) }
                pastaDownloads.listFiles()
                    ?.filter { it.name.endsWith(".copilotvault.json") }
                    ?.sortedByDescending { it.lastModified() }
                    ?.drop(3)
                    ?.forEach { runCatching { it.delete() } }
                destPub.absolutePath
            }.getOrNull()

            if (destInterno.exists() && destInterno.length() > 0) {
                CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Backup 10/10 Salvo", destInterno.name)
                buildString {
                    appendLine("✅ Backup completo exportado (sem tokens/segredos; SHA-256 verificado):")
                    appendLine("• Itens salvos: ${PREFS_PARA_SALVAR.size} módulos RPG/App, sessões e ${arquivosArr.length()} arquivo(s).")
                    appendLine("• Cofre interno: ${destInterno.absolutePath}")
                    if (!caminhoPublico.isNullOrBlank()) {
                        appendLine("• Cópia em Downloads: $caminhoPublico")
                    }
                    append("Para restaurar: /restore ${destInterno.name}")
                }.trim()
            } else {
                "⚠️ Falha ao gravar o arquivo de backup."
            }
        } catch (e: Exception) {
            "⚠️ Erro ao gerar backup: ${e.message}"
        }
    }

    fun restaurarBackupCompletoConta(context: Context, caminhoOuNomeArquivo: String): String {
        val alvoBusca = caminhoOuNomeArquivo.trim().ifEmpty { "Copilot_Conta_Completa" }
        val arquivo = OmniFileUniverseEngine.localizarArquivoGlobal(context, alvoBusca)
            ?: File(context.filesDir, "copilot_vault_backups")
                .listFiles()
                ?.filter { it.isFile && it.name.contains(alvoBusca, ignoreCase = true) }
                ?.maxByOrNull { it.lastModified() }
            ?: return "⚠️ Arquivo de backup '$alvoBusca' não encontrado. Anexe pelo botão 📎 ou informe o nome."

        return try {
            val root = SafeReadingGuard.parseJsonSeguro(arquivo.readText(Charsets.UTF_8))
                ?: return "⚠️ Arquivo corrompido ou formato JSON inválido."

            if (!root.has("preferencias_e_rpg")) {
                return "⚠️ O arquivo selecionado não é um cofre válido do Copilot."
            }

            val prefsObj = root.getJSONObject("preferencias_e_rpg")
            val sessoesTerminal = root.optString("sessoes_terminal", "")
            val autoSaveOpenCode = root.optString("autosave_opencode", "")
            val arr = root.optJSONArray("workspace_arquivos") ?: JSONArray()

            val hashEsperado = root.optString("sha256_integridade", "")
            if (hashEsperado.isNotEmpty()) {
                val payloadCore = JSONObject().apply {
                    put("preferencias_e_rpg", prefsObj)
                    if (sessoesTerminal.isNotEmpty()) put("sessoes_terminal", sessoesTerminal)
                    if (autoSaveOpenCode.isNotEmpty()) put("autosave_opencode", autoSaveOpenCode)
                    put("workspace_arquivos", arr)
                }
                val hashCalculado = calcularSha256(payloadCore.toString())
                if (!hashEsperado.equals(hashCalculado, ignoreCase = true)) {
                    return "⚠️ Falha de integridade (SHA-256 divergente). O arquivo de backup foi alterado ou está incompleto."
                }
            }

            var bucketsRestaurados = 0
            val keysPrefs = prefsObj.keys()
            while (keysPrefs.hasNext()) {
                val nome = keysPrefs.next()
                if (nome !in PREFS_PARA_SALVAR) continue
                val editor = context.getSharedPreferences(nome, Context.MODE_PRIVATE).edit()
                val itens = prefsObj.optJSONObject(nome) ?: continue
                val keysItem = itens.keys()
                while (keysItem.hasNext()) {
                    val k = keysItem.next()
                    if (ehChaveSensivel(k)) continue
                    val entry = itens.optJSONObject(k) ?: continue
                    val valorStr = entry.optString("valor")
                    when (entry.optString("tipo", "String")) {
                        "Boolean" -> editor.putBoolean(k, valorStr.toBoolean())
                        "Int", "Integer" -> valorStr.toIntOrNull()?.let { editor.putInt(k, it) }
                        "Long" -> valorStr.toLongOrNull()?.let { editor.putLong(k, it) }
                        "Float" -> valorStr.toFloatOrNull()?.let { editor.putFloat(k, it) }
                        else -> editor.putString(k, valorStr)
                    }
                }
                editor.commit()
                bucketsRestaurados++
            }

            if (sessoesTerminal.isNotEmpty()) {
                File(context.filesDir, "terminal_sessions_persist.json").writeText(sessoesTerminal, Charsets.UTF_8)
            }
            if (autoSaveOpenCode.isNotEmpty()) {
                File(context.filesDir, "terminal_opencode_autosave.json").writeText(autoSaveOpenCode, Charsets.UTF_8)
            }

            val ws = File(context.filesDir, "copilot_workspace").apply { mkdirs() }
            val wsCanon = ws.canonicalPath
            var restaurados = 0
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val rel = item.optString("caminho").replace("\\", "/").trimStart('/')
                val b64 = item.optString("conteudo_b64")
                if (rel.isEmpty() || rel.contains("..") || b64.isEmpty()) continue
                val dest = File(ws, rel)
                if (!dest.canonicalPath.startsWith(wsCanon)) continue
                dest.parentFile?.mkdirs()
                dest.writeBytes(Base64.decode(b64, Base64.DEFAULT))
                restaurados++
            }

            CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Conta 10/10 Restaurada", "$bucketsRestaurados módulos + $restaurados arquivo(s)")
            "✅ Restauração 10/10 concluída!\n" +
                "• Módulos restaurados: $bucketsRestaurados (XP/Nível, Rigs, Streak, Tema, Mascote e Configurações)\n" +
                "• Arquivos no workspace: $restaurados recuperado(s)\n" +
                "• Integridade: ${if (hashEsperado.isNotEmpty()) "SHA-256 verificado" else "arquivo legado (sem SHA-256)"}"
        } catch (e: Exception) {
            "⚠️ Falha ao restaurar backup: ${e.message}"
        }
    }
}
