/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Auto-Cura & Telemetria — 10/10)
 * ============================================================================
 */
package com.seuprojeto.copilot

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import com.seuprojeto.copilot.automation.engine.CopilotMasterStopController
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

object RealTimeSelfHealing {

    private val installed = AtomicBoolean(false)

    private val healClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .writeTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .build()
    }

    fun installGlobalCrashShield(context: Context) {
        if (!installed.compareAndSet(false, true)) return
        val appCtx = context.applicationContext
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()

        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            val stackTrace = runCatching { throwable.stackTraceToString().take(2000) }.getOrDefault("erro desconhecido")

            reportErrorToCloud(appCtx, thread.name, stackTrace)

            if (!CopilotCoreState.isSystemPaused &&
                !CopilotMasterStopController.foiParadoManualmente(appCtx) &&
                AutoRevive.desejado(appCtx) &&
                Settings.canDrawOverlays(appCtx)
            ) {
                agendarRevivePosCrash(appCtx)
            }

            previousHandler?.uncaughtException(thread, throwable)
        }
    }

    private fun agendarRevivePosCrash(appCtx: Context) {
        runCatching {
            val intent = Intent(appCtx, ReviveReceiver::class.java)
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pi = PendingIntent.getBroadcast(appCtx, 4712, intent, flags)
            val am = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + 1_200L, pi)
        }
    }

    private fun reportErrorToCloud(context: Context, threadName: String, trace: String) {
        runCatching {
            val url = "${DynamicEndpointManager.getUrl(context)}/neural/auto-heal"
            val token = DynamicEndpointManager.getToken(context)
            val json = JSONObject().apply {
                put("origem", "ANDROID_RUNTIME")
                put("thread", threadName)
                put("erro", trace)
            }
            val req = Request.Builder()
                .url(url)
                .addHeader("x-token", token)
                .post(json.toString().toRequestBody("application/json".toMediaType()))
                .build()

            healClient.newCall(req).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {}
                override fun onResponse(call: Call, response: Response) {
                    response.close()
                }
            })
        }
    }
}
