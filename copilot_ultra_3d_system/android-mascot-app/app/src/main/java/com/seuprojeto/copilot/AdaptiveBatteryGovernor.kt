/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Battery Governor & Modo Economia 10/10)
 * ============================================================================
 */
package com.seuprojeto.copilot

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.BatteryManager
import android.os.PowerManager
import android.provider.Settings

object AdaptiveBatteryGovernor {
    private const val PREFS = "copilot_battery_prefs"
    private const val KEY_ECO_MODE = "eco_mode_enabled"
    private const val KEY_AUTO_ECO = "auto_eco_enabled"
    private const val KEY_AUTO_TRIGGERED = "eco_auto_triggered"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val appCtx = context.applicationContext
        return try {
            val pm = appCtx.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
            pm.isIgnoringBatteryOptimizations(appCtx.packageName)
        } catch (_: Exception) {
            false
        }
    }

    fun requestIgnoreBatteryOptimizations(context: Context) {
        val appCtx = context.applicationContext
        val abriuDireto = runCatching {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:${appCtx.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appCtx.startActivity(intent)
        }.isSuccess

        if (!abriuDireto) {
            runCatching {
                appCtx.startActivity(
                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    fun isEcoModeEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ECO_MODE, false)

    fun isAutoEcoEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_ECO, true)

    fun setAutoEcoEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_ECO, enabled).apply()
        if (enabled) evaluateAutoEco(context)
    }

    fun setEcoBatteryMode(context: Context, enabled: Boolean, ativadoAutomaticamente: Boolean = false) {
        val appCtx = context.applicationContext
        prefs(appCtx).edit()
            .putBoolean(KEY_ECO_MODE, enabled)
            .putBoolean(KEY_AUTO_TRIGGERED, enabled && ativadoAutomaticamente)
            .apply()

        MascotOverlayService.instance?.setEcoMode(enabled)
        if (enabled) {
            runCatching { System.gc() }
            runCatching { NeuralMemoryDatabase(appCtx).storeMemory("POWER", "Modo economia de bateria ativado") }
        } else {
            runCatching { NeuralMemoryDatabase(appCtx).storeMemory("POWER", "Modo economia de bateria desativado") }
        }
    }

    fun toggleEcoBatteryMode(context: Context): Boolean {
        val next = !isEcoModeEnabled(context)
        setEcoBatteryMode(context, next, ativadoAutomaticamente = false)
        return next
    }

    fun getBatteryLevel(context: Context): Int {
        return try {
            val bm = context.applicationContext.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.coerceIn(0, 100) ?: -1
        } catch (_: Exception) {
            -1
        }
    }

    fun isCharging(context: Context): Boolean {
        return try {
            val bm = context.applicationContext.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            bm?.isCharging ?: true
        } catch (_: Exception) {
            true
        }
    }

    /**
     * Avalia automaticamente o modo economia sem sobrescrever escolha manual do usuário:
     * - ativa abaixo de 20% sem carregamento
     * - desativa quando >= 35% ou carregando somente se foi ativado automaticamente
     */
    fun evaluateAutoEco(context: Context): Boolean {
        val appCtx = context.applicationContext
        val level = getBatteryLevel(appCtx)
        val charging = isCharging(appCtx)
        val eco = isEcoModeEnabled(appCtx)
        if (level < 0 || !isAutoEcoEnabled(appCtx)) return eco

        if (level <= 20 && !charging && !eco) {
            setEcoBatteryMode(appCtx, enabled = true, ativadoAutomaticamente = true)
            return true
        }
        val foiAutomatico = prefs(appCtx).getBoolean(KEY_AUTO_TRIGGERED, false)
        if (eco && foiAutomatico && (charging || level >= 35)) {
            setEcoBatteryMode(appCtx, enabled = false, ativadoAutomaticamente = false)
            return false
        }
        return isEcoModeEnabled(appCtx)
    }

    fun resumoCurto(context: Context): String {
        val level = getBatteryLevel(context)
        val charging = isCharging(context)
        val eco = isEcoModeEnabled(context)
        val auto = isAutoEcoEnabled(context)
        val bat = if (level >= 0) "$level%" else "N/D"
        val estado = when {
            charging -> "carregando"
            level in 0..20 -> "bateria baixa"
            else -> "normal"
        }
        return "🔋 Bateria $bat ($estado) · Economia ${if (eco) "ON" else "OFF"}${if (auto) " · Auto" else ""}"
    }
}
