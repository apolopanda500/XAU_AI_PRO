package com.seuprojeto.copilot

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import java.io.File
import java.util.Locale

/**
 * Player local thread-safe para vozes personalizadas/baixadas (10/10).
 * Fallback para TTS é responsabilidade do chamador.
 */
class LocalVoicePlayer(context: Context) {

    @Suppress("unused")
    private val appContext = context.applicationContext
    private val lock = Any()
    private var mediaPlayer: MediaPlayer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val extensoesSuportadas = setOf("wav", "mp3", "ogg", "m4a", "aac", "3gp", "flac")

    fun validarArquivoVoz(caminho: String?): Boolean {
        if (caminho.isNullOrBlank()) return false
        return runCatching {
            val arquivo = File(caminho)
            arquivo.exists() && arquivo.isFile && arquivo.length() > 0L &&
                arquivo.extension.lowercase(Locale.ROOT) in extensoesSuportadas
        }.getOrDefault(false)
    }

    fun reproduzirOuFallback(
        caminhoArquivoLocal: String?,
        textoFallback: String,
        modoLivreSilencioso: Boolean,
        onAcionarTtsFallback: (String) -> Unit,
        onInicioFala: (audioSessionId: Int) -> Unit = {},
        onFimFala: () -> Unit = {}
    ) {
        if (modoLivreSilencioso) return
        pararInterno()

        if (validarArquivoVoz(caminhoArquivoLocal)) {
            val mp = MediaPlayer()
            synchronized(lock) {
                mediaPlayer = mp
            }
            try {
                mp.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .build()
                )
                mp.setDataSource(caminhoArquivoLocal!!)
                mp.setOnPreparedListener { prepared ->
                    val aindaAtivo = synchronized(lock) { mediaPlayer === prepared }
                    if (!aindaAtivo) {
                        liberarMediaPlayer(prepared)
                        return@setOnPreparedListener
                    }
                    try {
                        val sid = runCatching { prepared.audioSessionId }.getOrDefault(0)
                        onInicioFala(sid)
                        prepared.start()
                    } catch (_: Exception) {
                        pararInterno()
                        mainHandler.post { onAcionarTtsFallback(textoFallback) }
                    }
                }
                mp.setOnCompletionListener {
                    pararInterno()
                    onFimFala()
                }
                mp.setOnErrorListener { _, _, _ ->
                    pararInterno()
                    mainHandler.post { onAcionarTtsFallback(textoFallback) }
                    true
                }
                mp.prepareAsync()
                return
            } catch (_: Exception) {
                pararInterno()
            }
        }

        onAcionarTtsFallback(textoFallback)
    }

    fun parar() {
        pararInterno()
    }

    private fun pararInterno() {
        val alvo = synchronized(lock) {
            val atual = mediaPlayer
            mediaPlayer = null
            atual
        }
        liberarMediaPlayer(alvo)
    }

    private fun liberarMediaPlayer(mp: MediaPlayer?) {
        if (mp == null) return
        runCatching { if (mp.isPlaying) mp.stop() }
        runCatching { mp.reset() }
        runCatching { mp.release() }
    }
}
