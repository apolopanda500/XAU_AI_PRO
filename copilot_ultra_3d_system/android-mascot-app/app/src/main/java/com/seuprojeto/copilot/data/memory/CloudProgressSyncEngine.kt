package com.seuprojeto.copilot.data.memory

import android.content.Context
import android.util.Base64
import com.seuprojeto.copilot.automation.engine.UnifiedEcosystemRouter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

object CloudProgressSyncEngine {

    private const val PREFS_CLOUD_META = "copilot_cloud_sync_meta_v12"

    private val BUCKETS_PROGRESSO = listOf(
        "copilot_prefs",
        "copilot_living_xp_v12",
        "copilot_missions_plans_v12",
        "copilot_master_progression_v6",
        "copilot_gender_real_v10",
        "copilot_visual_v8",
        "copilot_visual_theme_v12",
        "copilot_auto_apps_v10",
        "copilot_gamer_brain_v11",
        "copilot_multiuser_identity_v12",
        "copilot_bootstrap_v12",
        "copilot_corner_anchor_v12",
        "copilot_body_shape_v12",
        "copilot_rpg_skill_tree_v2",
        "copilot_resizable_layout_v1",
        "copilot_life",
        "copilot_real_progression_v5"
    )

    suspend fun salvarProgressoOnlineCompleto(
        context: Context,
        fraseSecretaOpcional: String = "",
        silencioso: Boolean = false
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val userId = MultiUserVaultAndProfileManager.obterOuCriarIdUsuario(context)
            val apelido = MultiUserVaultAndProfileManager.obterApelidoUsuario(context)
            val chaveSecreta = MultiUserVaultAndProfileManager.gerarChaveCofreIndividual(context, fraseSecretaOpcional)

            val bucketsJson = JSONObject()
            for (bucket in BUCKETS_PROGRESSO) {
                val sp = context.getSharedPreferences(bucket, Context.MODE_PRIVATE)
                val dadosBucket = JSONObject()
                sp.all.forEach { (k, v) ->
                    if (!k.contains("token", ignoreCase = true) && !k.contains("key_", ignoreCase = true)) {
                        val tipo = when (v) {
                            is Boolean -> "B"
                            is Int -> "I"
                            is Long -> "L"
                            is Float -> "F"
                            else -> "S"
                        }
                        dadosBucket.put(k, "$tipo:$v")
                    }
                }
                bucketsJson.put(bucket, dadosBucket)
            }

            val workspace = File(context.filesDir, "copilot_workspace")
            val rulesTxt = File(workspace, ".copilotrules").takeIf { it.exists() }?.readText(Charsets.UTF_8) ?: ""
            val memMdTxt = File(workspace, "COPILOT.md").takeIf { it.exists() }?.readText(Charsets.UTF_8) ?: ""

            val envelopeCompleto = JSONObject().apply {
                put("schema", "copilot_cloud_v12")
                put("user_id", userId)
                put("apelido", apelido)
                put("atualizado_em", System.currentTimeMillis())
                put("buckets", bucketsJson)
                put("copilot_rules", rulesTxt)
                put("copilot_md", memMdTxt)
                put("sessoes_salvas", coletarSessoesParaBackup(context))
            }

            val blobCifrado = cifrarAes256Gcm(envelopeCompleto.toString(), chaveSecreta)
            val hashSlot = gerarSlotUnicoServidor(userId, chaveSecreta)
            val baseUrl = UnifiedEcosystemRouter.URL_HUB_PRODUCAO.trimEnd('/')
            val conn = (URL("$baseUrl/v7/pqc-backup").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 25_000
                readTimeout = 25_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            try {
                val payloadHttp = JSONObject().apply {
                    put("user_id", hashSlot)
                    put("apelido", apelido)
                    put("encrypted_blob", blobCifrado)
                    put("timestamp", System.currentTimeMillis())
                }
                conn.outputStream.use { it.write(payloadHttp.toString().toByteArray(Charsets.UTF_8)) }

                if (conn.responseCode in 200..299) {
                    context.getSharedPreferences(PREFS_CLOUD_META, Context.MODE_PRIVATE)
                        .edit().putLong("ultimo_save_online_ms", System.currentTimeMillis()).apply()
                    if (!silencioso) {
                        CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Progresso Salvo Online", "Nuvem sincronizada para $apelido ($userId).")
                    }
                    Result.success("☁️ Progresso de '$apelido' salvo online.")
                } else {
                    Result.failure(Exception("Servidor respondeu HTTP ${conn.responseCode}"))
                }
            } finally {
                runCatching { conn.disconnect() }
            }
        } catch (e: Exception) {
            Result.failure(Exception("Erro ao sincronizar online: ${e.message}"))
        }
    }

    suspend fun restaurarProgressoOnlineCompleto(
        context: Context,
        apelidoOuIdUsuario: String = "",
        fraseSecretaOpcional: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            if (apelidoOuIdUsuario.isNotBlank()) {
                MultiUserVaultAndProfileManager.definirIdentidadeUsuario(context, apelidoOuIdUsuario, fraseSecretaOpcional)
            }
            val userId = MultiUserVaultAndProfileManager.obterOuCriarIdUsuario(context)
            val chaveSecreta = MultiUserVaultAndProfileManager.gerarChaveCofreIndividual(context, fraseSecretaOpcional)
            val hashSlot = gerarSlotUnicoServidor(userId, chaveSecreta)
            val baseUrl = UnifiedEcosystemRouter.URL_HUB_PRODUCAO.trimEnd('/')
            val conn = (URL("$baseUrl/v7/pqc-backup/$hashSlot").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 25_000
                readTimeout = 25_000
            }
            try {
                if (conn.responseCode !in 200..299) {
                    return@withContext Result.failure(Exception("Nenhum progresso online encontrado para este usuário."))
                }
                val respJson = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                val blobCifrado = respJson.optString("encrypted_blob", "")
                if (blobCifrado.isBlank()) return@withContext Result.failure(Exception("Backup online vazio."))

                val jsonDecifrado = decifrarAes256Gcm(blobCifrado, chaveSecreta)
                val envelope = JSONObject(jsonDecifrado)
                val buckets = envelope.optJSONObject("buckets") ?: JSONObject()

                for (bucket in BUCKETS_PROGRESSO) {
                    val dados = buckets.optJSONObject(bucket) ?: continue
                    val editor = context.getSharedPreferences(bucket, Context.MODE_PRIVATE).edit()
                    val keys = dados.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val raw = dados.getString(k)
                        val tipo = raw.substringBefore(":")
                        val valor = raw.substringAfter(":")
                        when (tipo) {
                            "B" -> editor.putBoolean(k, valor.toBoolean())
                            "I" -> valor.toIntOrNull()?.let { editor.putInt(k, it) }
                            "L" -> valor.toLongOrNull()?.let { editor.putLong(k, it) }
                            "F" -> valor.toFloatOrNull()?.let { editor.putFloat(k, it) }
                            else -> editor.putString(k, valor)
                        }
                    }
                    editor.commit()
                }

                val workspace = File(context.filesDir, "copilot_workspace").apply { mkdirs() }
                val rules = envelope.optString("copilot_rules", "")
                if (rules.isNotBlank()) File(workspace, ".copilotrules").writeText(rules, Charsets.UTF_8)
                val memMd = envelope.optString("copilot_md", "")
                if (memMd.isNotBlank()) File(workspace, "COPILOT.md").writeText(memMd, Charsets.UTF_8)

                val sessoes = envelope.optJSONArray("sessoes_salvas") ?: JSONArray()
                if (sessoes.length() > 0) {
                    val pastaSessoes = File(context.filesDir, "copilot_saved_sessions").apply { mkdirs() }
                    for (i in 0 until sessoes.length()) {
                        val item = sessoes.optJSONObject(i) ?: continue
                        val nome = item.optString("nome").replace(Regex("[^a-zA-Z0-9_.-]"), "_")
                        val conteudo = item.optString("conteudo")
                        if (nome.isNotBlank() && conteudo.isNotBlank()) {
                            File(pastaSessoes, nome).writeText(conteudo, Charsets.UTF_8)
                        }
                    }
                }

                val apelidoRestaurado = envelope.optString("apelido", userId)
                CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Progresso Online Restaurado", "Perfil '$apelidoRestaurado' carregado.")
                Result.success("✅ Progresso online de '$apelidoRestaurado' restaurado.")
            } finally {
                runCatching { conn.disconnect() }
            }
        } catch (e: Exception) {
            Result.failure(Exception("Falha ao restaurar progresso online: ${e.message}"))
        }
    }

    suspend fun autoSyncSilenciosoSeNecessario(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_CLOUD_META, Context.MODE_PRIVATE)
        val ultimo = prefs.getLong("ultimo_save_online_ms", 0L)
        if (System.currentTimeMillis() - ultimo >= 30 * 60 * 1000L) {
            salvarProgressoOnlineCompleto(context, silencioso = true)
        }
    }

    /** Inclui até 8 sessões recentes do TerminalSessionVault no envelope cifrado. */
    private fun coletarSessoesParaBackup(context: Context): JSONArray {
        val arr = JSONArray()
        val pasta = File(context.filesDir, "copilot_saved_sessions")
        val arquivos = pasta.listFiles()?.filter { it.isFile && it.extension == "json" }
            ?.sortedByDescending { it.lastModified() }?.take(8) ?: return arr
        for (arquivo in arquivos) {
            try {
                val texto = arquivo.readText(Charsets.UTF_8)
                    .replace(Regex("Bearer\\s+[A-Za-z0-9._-]+", RegexOption.IGNORE_CASE), "Bearer [REDACTED]")
                    .take(12_000)
                arr.put(JSONObject().apply {
                    put("nome", arquivo.name.replace(Regex("[^a-zA-Z0-9_.-]"), "_"))
                    put("conteudo", texto)
                })
            } catch (_: Exception) {}
        }
        return arr
    }

    private fun gerarSlotUnicoServidor(userId: String, chave: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest("$userId:$chave".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { String.format(java.util.Locale.US, "%02x", it) }.take(32)
    }

    private fun cifrarAes256Gcm(texto: String, senha: String): String {
        val key = SecretKeySpec(MessageDigest.getInstance("SHA-256").digest(senha.toByteArray(Charsets.UTF_8)), "AES")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val enc = cipher.doFinal(texto.toByteArray(Charsets.UTF_8))
        val out = ByteArray(iv.size + enc.size)
        System.arraycopy(iv, 0, out, 0, iv.size)
        System.arraycopy(enc, 0, out, iv.size, enc.size)
        return Base64.encodeToString(out, Base64.NO_WRAP)
    }

    private fun decifrarAes256Gcm(b64: String, senha: String): String {
        val data = Base64.decode(b64, Base64.NO_WRAP)
        val key = SecretKeySpec(MessageDigest.getInstance("SHA-256").digest(senha.toByteArray(Charsets.UTF_8)), "AES")
        val iv = data.copyOfRange(0, 12)
        val enc = data.copyOfRange(12, data.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return String(cipher.doFinal(enc), Charsets.UTF_8)
    }
}
