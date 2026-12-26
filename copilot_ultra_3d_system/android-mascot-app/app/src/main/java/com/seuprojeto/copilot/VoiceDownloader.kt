/**
 * Gerenciador de vozes baixadas/importadas (registro local e metadados — 10/10).
 */
package com.seuprojeto.copilot

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import java.io.File
import java.security.MessageDigest
import java.util.Locale

enum class StatusDownload {
    AGUARDANDO, BAIXANDO, CONCLUIDO, FALHOU, JA_EXISTE
}

data class BaixadoVoceMetadata(
    val voiceId: String,
    val rotulo: String,
    val pitch: Float = 1.0f,
    val rate: Float = 1.0f,
    val provedor: String = "download_customizado",
    val source: String = "",
    val sha256: String = ""
)

object VoiceDownloader {

    private fun sanitizarId(raw: String): String =
        raw.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_").trim('.').take(48)
            .ifEmpty { "voice_${System.currentTimeMillis()}" }

    fun voicesDir(context: Context): File =
        File(context.applicationContext.filesDir, "voices").apply { mkdirs() }

    @Volatile private var receptorRegistrado = false
    private val downloadsPendentes = mutableMapOf<Long, Pair<String, String>>()

    /** Quando o DownloadManager conclui, promove a voz de URL para LOCAL_FILE offline-first. */
    private fun registrarReceptorConclusao(appCtx: Context, downloadId: Long, safeId: String, nome: String) {
        synchronized(downloadsPendentes) { downloadsPendentes[downloadId] = safeId to nome }
        if (receptorRegistrado) return
        receptorRegistrado = true
        val receptor = object : android.content.BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: android.content.Intent) {
                val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
                if (id < 0L) return
                val (sId, rot) = synchronized(downloadsPendentes) { downloadsPendentes.remove(id) } ?: return
                val destino = File(appCtx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "copilot_voices/$sId.voice")
                if (destino.exists() && destino.length() > 0L) {
                    val hash = calcularHashSHA256(destino) ?: ""
                    registrarNovaVoce(
                        appCtx,
                        BaixadoVoceMetadata(sId, rot, source = destino.absolutePath, sha256 = hash, provedor = "download_local"),
                        asLocalFile = true
                    )
                }
            }
        }
        val filtro = android.content.IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
        runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                appCtx.registerReceiver(receptor, filtro, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                appCtx.registerReceiver(receptor, filtro)
            }
        }
    }

    fun calcularHashSHA256(arquivo: File): String? = try {
        val digest = MessageDigest.getInstance("SHA-256")
        arquivo.inputStream().use { input ->
            val buf = ByteArray(8192)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        digest.digest().joinToString("") { String.format(Locale.US, "%02x", it) }
    } catch (e: Exception) {
        runCatching {
            CentralEventHub.registrar(CategoriaEvento.ALERTA, "Falha ao calcular hash da voz", e.message ?: "erro")
        }
        null
    }

    fun registrarNovaVoce(context: Context, metadata: BaixadoVoceMetadata, asLocalFile: Boolean = false) {
        val appCtx = context.applicationContext
        try {
            val tipo = if (asLocalFile) VoiceSourceType.LOCAL_FILE else VoiceSourceType.URL
            val idSeguro = sanitizarId(metadata.voiceId)
            val profile = CustomVoiceProfile(
                id = idSeguro,
                name = metadata.rotulo.trim().ifBlank { idSeguro },
                sourceType = tipo,
                source = metadata.source.trim().ifBlank { idSeguro },
                provider = metadata.provedor,
                language = "pt-BR",
                tags = listOf("custom", "download"),
                funVoice = metadata.rotulo.contains("fun", true) || metadata.rotulo.contains("engra", true),
                notes = "Registrada por VoiceDownloader" +
                    if (metadata.sha256.isNotBlank()) " · sha256:${metadata.sha256.take(12)}" else ""
            )
            CustomVoiceLibrary.addImported(appCtx, profile)
            CustomVoiceLibrary.select(appCtx, profile)
            runCatching {
                val persona = VoicePersona.entries.firstOrNull {
                    it.id.equals(profile.name, true) || it.rotulo.equals(profile.name, true)
                }
                if (persona != null) CopilotSettings.voicePersona = persona
            }
            runCatching {
                CentralEventHub.registrar(CategoriaEvento.IA_VOZ, "Voz registrada", profile.id)
            }
        } catch (e: Exception) {
            runCatching {
                CentralEventHub.registrar(CategoriaEvento.ALERTA, "Erro ao registrar voz", e.message ?: "erro")
            }
        }
    }

    fun iniciarDownload(context: Context, voiceId: String, url: String, rotulo: String? = null): StatusDownload {
        val appCtx = context.applicationContext
        return try {
            val safeId = sanitizarId(voiceId)
            val nome = rotulo?.trim().takeUnless { it.isNullOrEmpty() } ?: safeId
            val destino = File(voicesDir(appCtx), "$safeId.voice")
            if (destino.exists() && destino.length() > 0L) {
                val hash = calcularHashSHA256(destino) ?: ""
                registrarNovaVoce(
                    appCtx,
                    BaixadoVoceMetadata(safeId, nome, source = destino.absolutePath, sha256 = hash, provedor = "local_existente"),
                    asLocalFile = true
                )
                return StatusDownload.JA_EXISTE
            }

            val urlLimpa = url.trim()
            if (urlLimpa.isEmpty()) {
                registrarNovaVoce(
                    appCtx,
                    BaixadoVoceMetadata(safeId, nome, source = "", provedor = "custom_url"),
                    asLocalFile = false
                )
                return StatusDownload.CONCLUIDO
            }

            val uri = runCatching { Uri.parse(urlLimpa) }.getOrNull()
            val esquemaValido = uri?.scheme?.lowercase(Locale.ROOT) in setOf("http", "https")
            val dm = if (esquemaValido) appCtx.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager else null

            if (dm != null && uri != null) {
                runCatching {
                    val req = DownloadManager.Request(uri)
                        .setTitle("Voz: $nome")
                        .setDescription("Baixando voz personalizada para o Copilot Ultra")
                        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                        .setAllowedOverMetered(true)
                        .setAllowedOverRoaming(true)
                    req.setDestinationInExternalFilesDir(appCtx, Environment.DIRECTORY_DOWNLOADS, "copilot_voices/$safeId.voice")
                    val downloadId = dm.enqueue(req)
                    registrarReceptorConclusao(appCtx, downloadId, safeId, nome)
                }.onFailure {
                    runCatching {
                        CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Download indisponivel; URL registrada", it.message ?: "erro")
                    }
                }
            }

            registrarNovaVoce(
                appCtx,
                BaixadoVoceMetadata(safeId, nome, source = urlLimpa, provedor = "download_url"),
                asLocalFile = false
            )
            if (dm != null) StatusDownload.BAIXANDO else StatusDownload.CONCLUIDO
        } catch (e: Exception) {
            runCatching {
                CentralEventHub.registrar(CategoriaEvento.ALERTA, "Falha ao iniciar download de voz", e.message ?: "erro")
            }
            StatusDownload.FALHOU
        }
    }
}

fun baixarNovaVoce(
    context: Context,
    voiceId: String,
    url: String,
    rotulo: String? = null
) {
    VoiceDownloader.iniciarDownload(context, voiceId, url, rotulo)
}

object VoiceDownloaderInstance {
    @Suppress("UNUSED_PARAMETER")
    fun get(context: Context): VoiceDownloader = VoiceDownloader
}
