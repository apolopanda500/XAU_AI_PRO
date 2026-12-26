package com.seuprojeto.copilot.data.memory

import android.content.Context
import java.security.MessageDigest
import java.util.UUID

object MultiUserVaultAndProfileManager {

    private const val PREFS = "copilot_multiuser_identity_v12"
    private const val VAULT_SALT = "CopilotUltra3D_VaultSalt_v12"

    fun obterOuCriarIdUsuario(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        var id = prefs.getString("user_unique_id", null)
        if (id.isNullOrBlank()) {
            id = "PILOT-" + UUID.randomUUID().toString().substring(0, 8).uppercase()
            prefs.edit().putString("user_unique_id", id).apply()
        }
        return id
    }

    fun obterApelidoUsuario(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getString("user_nickname", obterOuCriarIdUsuario(context)) ?: "Piloto"
    }

    fun definirIdentidadeUsuario(context: Context, apelido: String, fraseSecreta: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val idBase = if (apelido.isNotBlank()) "USR-" + sha256Curto(apelido.lowercase().trim()) else obterOuCriarIdUsuario(context)
        prefs.edit()
            .putString("user_unique_id", idBase)
            .putString("user_nickname", apelido.trim().ifEmpty { idBase })
            .putString("user_secret_hash", sha256Curto(fraseSecreta.trim()))
            .apply()
    }

    /**
     * Deriva a chave do cofre. Mantida como String hex porque o
     * CloudProgressSyncEngine atual recebe String e faz o SHA-256 final
     * antes do AES-256-GCM. O hex completo (64 chars) preserva alta entropia.
     */
    fun gerarChaveCofreIndividual(context: Context, fraseDigitada: String = ""): String {
        val id = obterOuCriarIdUsuario(context)
        val segredo = fraseDigitada.trim().ifEmpty {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("user_secret_hash", id) ?: id
        }
        val material = "$VAULT_SALT|$id|$segredo"
        return MessageDigest.getInstance("SHA-256").digest(material.toByteArray(Charsets.UTF_8))
            .joinToString("") { String.format(java.util.Locale.US, "%02x", it) }
    }

    private fun sha256Curto(texto: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(texto.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { String.format(java.util.Locale.US, "%02x", it) }.take(12).uppercase()
    }
}
