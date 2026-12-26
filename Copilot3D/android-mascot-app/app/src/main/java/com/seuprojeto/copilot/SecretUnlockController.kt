/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Secret Unlock Controller — 10/10)
 * ============================================================================
 */

package com.seuprojeto.copilot

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.MotionEvent
import io.github.sceneview.math.Rotation
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

class SecretUnlockController(
    context: Context,
    private val visualEngine: MascotVisualEngine,
    private val onProgressReaction: (step: Int, emoji: String) -> Unit,
    private val onModeUnlocked: (CopilotMode) -> Unit
) {
    private val appContext = context.applicationContext
    private var taps = 0
    private var lastTapElapsedMs = 0L
    private val tapTimeoutMs = 1400L

    private val clearClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()
    }

    private fun isInBottomLeftCorner(winX: Int, winY: Int, height: Int): Boolean {
        // Android 11+: WindowMetrics reflete a janela real (tela cheia/rotação), não só displayMetrics.
        val (larguraTela, alturaTela) = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            val wm = appContext.getSystemService(android.content.Context.WINDOW_SERVICE) as? android.view.WindowManager
            val b = wm?.currentWindowMetrics?.bounds
            if (b != null) b.width() to b.height()
            else appContext.resources.displayMetrics.let { it.widthPixels to it.heightPixels }
        } else {
            appContext.resources.displayMetrics.let { it.widthPixels to it.heightPixels }
        }
        val inLeft = winX <= (larguraTela * 0.25)
        val inBottom = (winY + height) >= (alturaTela * 0.75)
        return inLeft && inBottom
    }

    fun registerTouch(event: MotionEvent, winX: Int, winY: Int, @Suppress("UNUSED_PARAMETER") width: Int, height: Int): Boolean {
        if (event.action != MotionEvent.ACTION_UP) return false
        if (!isInBottomLeftCorner(winX, winY, height)) {
            taps = 0
            return false
        }

        val now = SystemClock.elapsedRealtime()
        taps = if (now - lastTapElapsedMs > tapTimeoutMs) 1 else taps + 1
        lastTapElapsedMs = now

        when (taps) {
            5 -> {
                vibrate(90L)
                visualEngine.activeNode.rotation = Rotation(0f, 25f, 0f)
                visualEngine.spawnEmojiReaction("5️⃣ 🔓")
                onProgressReaction(5, "5")
            }
            6 -> {
                vibrate(130L)
                visualEngine.activeNode.rotation = Rotation(-15f, -30f, 0f)
                visualEngine.spawnEmojiReaction("6️⃣ ⚡")
                onProgressReaction(6, "6")
            }
            7 -> {
                vibrate(180L)
                visualEngine.activeNode.rotation = Rotation(15f, 30f, 0f)
                visualEngine.spawnEmojiReaction("7️⃣ 🔥")
                onProgressReaction(7, "7")
            }
            8 -> {
                taps = 0
                vibrate(500L)
                val wasUltra = CopilotCoreState.currentMode == CopilotMode.ULTRA_SECRET
                CopilotCoreState.currentMode = CopilotMode.NORMAL
                if (wasUltra) clearMt5PendingQueue()
                visualEngine.syncSkinWithCurrentMode(CopilotCoreState.currentMode)
                visualEngine.activeNode.scale = visualEngine.scaled(1f)
                visualEngine.playBow()
                visualEngine.spawnEmojiReaction("8️⃣ 🛡️")
                onModeUnlocked(CopilotCoreState.currentMode)
            }
        }
        return taps >= 5
    }

    private fun vibrate(ms: Long) {
        runCatching {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return@runCatching
            if (!vib.hasVibrator()) return@runCatching
            vib.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    private fun clearMt5PendingQueue() {
        runCatching {
            val url = "${DynamicEndpointManager.getUrl(appContext)}/mt5/clear"
            val req = Request.Builder().url(url)
                .addHeader("x-token", DynamicEndpointManager.getToken(appContext))
                .post("{}".toRequestBody("application/json".toMediaType()))
                .build()
            clearClient.newCall(req).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {}
                override fun onResponse(call: Call, response: Response) {
                    response.close()
                }
            })
        }
    }
}
