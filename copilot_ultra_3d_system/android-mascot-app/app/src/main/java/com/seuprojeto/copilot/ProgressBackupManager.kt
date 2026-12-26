package com.seuprojeto.copilot

import android.content.Context
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.Locale

data class BackupImportResult(
    val sucesso: Boolean,
    val mensagem: String,
    val payloadJson: String? = null
)

/**
 * Exporta/importa MascotProgressSave criptografado via CryptoVault (10/10),
 * com sanitização recursiva, schema/versionamento, checksum SHA-256 e rollback.
 */
object ProgressBackupManager {

    private const val SCHEMA_VERSION = 1
    private const val SCHEMA_NAME = "copilot_mascot_profile_backup"
    private val CHAVES_SENSIVEIS = setOf(
        "COPILOT_TOKEN", "ApiToken", "x-token", "token", "password", "senha",
        "secret", "apiKey", "apikey", "salt", "iv", "authorization"
    )

    private fun pastaBackups(context: Context): File {
        val appCtx = context.applicationContext
        val base = appCtx.getExternalFilesDir(null) ?: appCtx.filesDir
        return File(base, "backups").apply { if (!exists()) mkdirs() }
    }

    fun exportarBackupCriptografado(
        context: Context,
        jsonPerfilSave: String = MascotProgressSave.exportJson(context),
        criptografarFunc: (String) -> String = { CryptoVault.encrypt(it) },
        nomeArquivo: String = "copilot_ultra_backup_v${SCHEMA_VERSION}_${System.currentTimeMillis()}.enc"
    ): Result<File> {
        val appCtx = context.applicationContext
        return try {
            val raizObj = SafeReadingGuard.parseJsonSeguro(jsonPerfilSave.ifBlank { "{}" })
                ?: return Result.failure(IllegalArgumentException("JSON de perfil inválido."))
            val jsonLimpo = sanitizarJson(raizObj)
            val payloadString = jsonLimpo.toString()
            val sha256 = calcularSha256(payloadString)

            val envelope = JSONObject().apply {
                put("schemaName", SCHEMA_NAME)
                put("schemaVersion", SCHEMA_VERSION)
                put("timestamp", System.currentTimeMillis())
                put("checksumSha256", sha256)
                put("payload", payloadString)
            }

            val conteudoCriptografado = criptografarFunc(envelope.toString())
            val nomeSeguro = nomeArquivo.replace(Regex("[^a-zA-Z0-9._-]"), "_").trim('.').ifBlank {
                "copilot_ultra_backup_v${SCHEMA_VERSION}.enc"
            }
            val arquivoDestino = File(pastaBackups(appCtx), nomeSeguro)
            arquivoDestino.writeText(conteudoCriptografado, Charsets.UTF_8)

            Result.success(arquivoDestino)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun importarBackupCriptografado(
        context: Context,
        arquivoBackup: File,
        descriptografarFunc: (String) -> String? = { CryptoVault.decrypt(it) },
        onAplicarSaveValidado: (String) -> Boolean = { payload -> MascotProgressSave.importJson(context.applicationContext, payload) }
    ): BackupImportResult {
        val appCtx = context.applicationContext
        if (!arquivoBackup.exists() || !arquivoBackup.isFile || arquivoBackup.length() == 0L) {
            return BackupImportResult(false, "Arquivo de backup inválido ou vazio.")
        }

        val snapshotAnterior = runCatching { MascotProgressSave.exportJson(appCtx) }.getOrDefault("{}")

        return try {
            val textoCriptografado = arquivoBackup.readText(Charsets.UTF_8)
            val textoClaro = descriptografarFunc(textoCriptografado)
                ?: return BackupImportResult(false, "Não foi possível descriptografar (chave/dispositivo diferente ou arquivo inválido).")

            val envelope = SafeReadingGuard.parseJsonSeguro(textoClaro)
                ?: return BackupImportResult(false, "Envelope de backup inválido ou corrompido.")
            val schemaName = envelope.optString("schemaName", "")
            val versao = envelope.optInt("schemaVersion", -1)
            if (schemaName.isNotBlank() && schemaName != SCHEMA_NAME) {
                return BackupImportResult(false, "Tipo de backup incompatível.")
            }
            if (versao < 1 || versao > SCHEMA_VERSION) {
                return BackupImportResult(false, "Versão de backup incompatível (v$versao).")
            }

            val payload = envelope.optString("payload", "")
            val checksumEsperado = envelope.optString("checksumSha256", "")
            val checksumAtual = calcularSha256(payload)

            if (payload.isBlank() || checksumEsperado.isBlank() || !checksumEsperado.equals(checksumAtual, ignoreCase = true)) {
                return BackupImportResult(false, "Falha de integridade: backup corrompido ou adulterado.")
            }

            val aplicado = onAplicarSaveValidado(payload)
            if (aplicado) {
                BackupImportResult(true, "Progresso restaurado com sucesso!", payload)
            } else {
                runCatching { MascotProgressSave.importJson(appCtx, snapshotAnterior) }
                BackupImportResult(false, "Rollback executado: erro ao aplicar dados no save.")
            }
        } catch (e: Exception) {
            runCatching { MascotProgressSave.importJson(appCtx, snapshotAnterior) }
            BackupImportResult(false, "Erro ao importar backup: ${e.message ?: "formato inválido"}")
        }
    }

    fun listarBackups(context: Context): List<File> {
        val dir = pastaBackups(context)
        return dir.listFiles { f -> f.isFile && f.extension.equals("enc", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    private fun sanitizarJson(origem: JSONObject): JSONObject {
        val limpo = JSONObject()
        val keys = origem.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (CHAVES_SENSIVEIS.any { k.contains(it, ignoreCase = true) }) continue
            val valor = origem.opt(k) ?: continue
            limpo.put(
                k,
                when (valor) {
                    is JSONObject -> sanitizarJson(valor)
                    is JSONArray -> sanitizarJsonArray(valor)
                    else -> valor
                }
            )
        }
        return limpo
    }

    private fun sanitizarJsonArray(origem: JSONArray): JSONArray {
        val limpo = JSONArray()
        for (i in 0 until origem.length()) {
            when (val item = origem.opt(i)) {
                is JSONObject -> limpo.put(sanitizarJson(item))
                is JSONArray -> limpo.put(sanitizarJsonArray(item))
                null -> Unit
                else -> limpo.put(item)
            }
        }
        return limpo
    }

    private fun calcularSha256(texto: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(texto.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { String.format(Locale.US, "%02x", it) }
    }
}
