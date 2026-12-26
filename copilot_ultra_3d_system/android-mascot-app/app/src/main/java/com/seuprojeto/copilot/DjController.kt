/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Controle de MP3 / DJ / Mídia — 10/10)
 * ============================================================================
 */

package com.seuprojeto.copilot

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.media.AudioManager
import android.os.SystemClock
import android.view.KeyEvent
import java.util.Locale

object DjController {

    private fun am(ctx: Context): AudioManager =
        ctx.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    @Volatile
    private var ultimaTeclaMidiaElapsedMs = 0L

    /** Anti-repeat com relógio monotônico: impede play/pause alternar múltiplas vezes na mesma frase. */
    fun permitirTeclaMidiaAgora(): Boolean {
        val agora = SystemClock.elapsedRealtime()
        if (agora - ultimaTeclaMidiaElapsedMs < 1_500L) return false
        ultimaTeclaMidiaElapsedMs = agora
        return true
    }

    // ---------- Teclas de mídia (play/pause/next/prev) ----------
    fun enviarTeclaMidia(ctx: Context, keyCode: Int) {
        val appCtx = ctx.applicationContext
        try {
            val audio = am(appCtx)
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        } catch (_: Exception) {
            runCatching {
                val down = Intent(Intent.ACTION_MEDIA_BUTTON).apply {
                    putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
                }
                val up = Intent(Intent.ACTION_MEDIA_BUTTON).apply {
                    putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_UP, keyCode))
                }
                appCtx.sendOrderedBroadcast(down, null)
                appCtx.sendOrderedBroadcast(up, null)
            }
        }
    }

    fun playPause(ctx: Context) = enviarTeclaMidia(ctx, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
    fun proxima(ctx: Context) = enviarTeclaMidia(ctx, KeyEvent.KEYCODE_MEDIA_NEXT)
    fun anterior(ctx: Context) = enviarTeclaMidia(ctx, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
    fun pararMidia(ctx: Context) = enviarTeclaMidia(ctx, KeyEvent.KEYCODE_MEDIA_STOP)

    // ---------- Volume ----------
    fun volumeMais(ctx: Context) = runCatching {
        am(ctx).adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
    }

    fun volumeMenos(ctx: Context) = runCatching {
        am(ctx).adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
    }

    fun volumeMaximo(ctx: Context) = runCatching {
        val audio = am(ctx)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC), AudioManager.FLAG_SHOW_UI)
    }

    fun volumeMinimo(ctx: Context) = runCatching {
        am(ctx).setStreamVolume(AudioManager.STREAM_MUSIC, 1, AudioManager.FLAG_SHOW_UI)
    }

    fun volumeMudo(ctx: Context) = runCatching {
        am(ctx).adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI)
    }

    fun volumeDesmutar(ctx: Context) = runCatching {
        am(ctx).adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, AudioManager.FLAG_SHOW_UI)
    }

    fun volumeNivel(ctx: Context): Int = runCatching {
        val audio = am(ctx)
        val atual = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        if (max > 0) (atual * 100) / max else 0
    }.getOrDefault(0)

    fun volumeDefinirPercentual(ctx: Context, pct: Int) = runCatching {
        val audio = am(ctx)
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val alvo = ((pct.coerceIn(0, 100) / 100.0) * max).toInt().coerceIn(0, max)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, alvo, AudioManager.FLAG_SHOW_UI)
    }

    // ---------- MODO DJ ----------
    @Volatile
    private var prefs: SharedPreferences? = null

    private fun p(ctx: Context): SharedPreferences {
        prefs?.let { return it }
        return ctx.applicationContext.getSharedPreferences("copilot_dj", Context.MODE_PRIVATE).also {
            prefs = it
        }
    }

    fun init(ctx: Context) {
        p(ctx)
    }

    var modoDjAtivo: Boolean
        get() = prefs?.getBoolean("modo_dj", false) ?: false
        set(v) { prefs?.edit()?.putBoolean("modo_dj", v)?.apply() }

    /** Persistência garantida mesmo antes de init(ctx) explícito (usa p(ctx)). */
    fun isModoDjAtivo(ctx: Context): Boolean = p(ctx).getBoolean("modo_dj", false)

    fun setModoDjAtivo(ctx: Context, ativo: Boolean) {
        p(ctx).edit().putBoolean("modo_dj", ativo).apply()
    }

    private val HYPE = listOf(
        "Aqui é surreal! Sobe o som!",
        "Que batida é essa, galera!",
        "Vem com tudo! O DJ chegou!",
        "Isso aqui vai ficar gravado na história!",
        "Sobe o volume que a festa é garantida!",
        "É só sucesso! Tocando o melhor do mundo!",
        "Ninguém fica sentado hoje!",
        "Segura a onda! DJ na área!",
        "A noite é nossa!",
        "Vai ficar gostoso esse áudio!"
    )

    private val VINHETA = listOf(
        "Relógio na mão: meia hora de música sem parar!",
        "Vai tocar sucesso atrás de sucesso!",
        "Vocês estão ouvindo a rádio mascote!",
        "DJ digital ao vivo, com qualidade profissional!",
        "Aqui é o sonho sonoro!"
    )

    fun vinheta(): String = VINHETA.random()
    fun hype(): String = HYPE.random()

    /** Frase de locução adaptada ao pedido ("vinheta", "galera", "madrugada" → variações). */
    fun fraseDj(pedido: String): String {
        val t = pedido.lowercase(Locale.ROOT).trim()
        return when {
            t.contains("vinheta") || t.contains("jingle") -> vinheta()
            t.contains("madrugada") || t.contains("amanhecer") -> "A madrugada é nossa! ${hype()}"
            t.contains("publico cante") || t.contains("público cante") -> "Canta junto com a gente! ${hype()}"
            t.contains("galera") || t.contains("publico") || t.contains("público") -> HYPE.random()
            else -> HYPE.random()
        }
    }
}
