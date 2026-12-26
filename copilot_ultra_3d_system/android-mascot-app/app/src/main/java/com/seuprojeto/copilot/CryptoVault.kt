/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Cofre Criptográfico — Android Keystore 10/10)
 * ============================================================================
 * AES-256/GCM com chave hardware-backed no Android Keystore.
 * Thread-safe, com validação de tamanho mínimo de IV e recuperação segura.
 * ============================================================================
 */

package com.seuprojeto.copilot

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object CryptoVault {

    private const val PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "copilot_vault_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val GCM_IV_BYTES = 12

    @Synchronized
    private fun getOrCreateKey(forcarRecriacao: Boolean = false): SecretKey {
        val ks = KeyStore.getInstance(PROVIDER).apply { load(null) }
        if (forcarRecriacao) {
            runCatching { ks.deleteEntry(KEY_ALIAS) }
        } else {
            (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return generator.generateKey()
    }

    /** Criptografa um texto para armazenamento seguro. Retorna Base64(IV + ciphertext). */
    @Synchronized
    fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        try {
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        } catch (_: Exception) {
            // Chave invalidada pelo SO (troca de PIN/biometria): apaga o alias e recria.
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey(forcarRecriacao = true))
        }
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val out = ByteArray(iv.size + encrypted.size)
        System.arraycopy(iv, 0, out, 0, iv.size)
        System.arraycopy(encrypted, 0, out, iv.size, encrypted.size)
        return Base64.encodeToString(out, Base64.NO_WRAP)
    }

    /** Descriptografa um texto salvo via encrypt(). Retorna null se inválido ou corrompido. */
    @Synchronized
    fun decrypt(stored: String): String? {
        if (stored.isBlank()) return null
        return try {
            val raw = Base64.decode(stored, Base64.NO_WRAP)
            if (raw.size <= GCM_IV_BYTES) return null
            val iv = raw.copyOfRange(0, GCM_IV_BYTES)
            val data = raw.copyOfRange(GCM_IV_BYTES, raw.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(data), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }
}
