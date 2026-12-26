package com.seuprojeto.copilot.automation.engine

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import kotlinx.coroutines.delay
import java.util.Locale

object SystemAppAndAlarmController {

    fun abrirQualquerAppPorNome(context: Context, nomeFalado: String): Boolean {
        val appCtx = context.applicationContext
        val alvo = nomeFalado.lowercase(Locale.ROOT)
            .replace(Regex("\\b(abrir|abra|iniciar|execute|o|a|meu|minha|app|aplicativo)\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (alvo.isEmpty()) return false

        val pm = appCtx.packageManager
        val intentPrincipal = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val appsInstalados = runCatching { pm.queryIntentActivities(intentPrincipal, 0) }
            .getOrDefault(emptyList())

        val candidatos = appsInstalados.mapNotNull { info ->
            val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
            if (pkg == appCtx.packageName) return@mapNotNull null
            val label = runCatching { info.loadLabel(pm).toString().trim() }.getOrDefault(pkg)
            val labelLow = label.lowercase(Locale.ROOT)
            val pkgLow = pkg.lowercase(Locale.ROOT)

            val prioridade = when {
                labelLow == alvo -> 1
                labelLow.startsWith(alvo) -> 2
                labelLow.contains(alvo) -> 3
                pkgLow.endsWith(".$alvo") -> 4
                pkgLow.contains(alvo) -> 5
                else -> return@mapNotNull null
            }
            Triple(prioridade, label, pkg)
        }.sortedBy { it.first }

        val vencedor = candidatos.firstOrNull() ?: return false
        val (_, nomeReal, pkgVencedor) = vencedor

        val launchIntent = pm.getLaunchIntentForPackage(pkgVencedor)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return false

        return try {
            appCtx.startActivity(launchIntent)
            CentralEventHub.registrar(CategoriaEvento.SISTEMA, "App Aberto", nomeReal)
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun configurarAlarmesDaFrase(context: Context, frase: String): String {
        val appCtx = context.applicationContext
        val regexHorarios = Regex("\\b([01]?\\d|2[0-3])[:hH]([0-5]\\d)?\\b")
        val matches = regexHorarios.findAll(frase).toList()

        if (matches.isEmpty()) {
            val abriu = abrirQualquerAppPorNome(appCtx, "relógio") ||
                abrirQualquerAppPorNome(appCtx, "relogio") ||
                abrirQualquerAppPorNome(appCtx, "clock")
            return if (abriu) "⏰ Abrindo o aplicativo Relógio." else "Não encontrei o aplicativo Relógio."
        }

        val horariosCriados = mutableListOf<String>()
        matches.forEachIndexed { idx, match ->
            val hora = match.groupValues[1].toIntOrNull() ?: return@forEachIndexed
            val minuto = match.groupValues[2].toIntOrNull() ?: 0
            val rotulo = "Copilot Alarme ${idx + 1}"

            val configurado = dispararIntentAlarme(appCtx, hora, minuto, rotulo, skipUi = true) ||
                dispararIntentAlarme(appCtx, hora, minuto, rotulo, skipUi = false)

            if (configurado) {
                horariosCriados.add(String.format(Locale.US, "%02d:%02d", hora, minuto))
                if (matches.size > 1) delay(450L)
            }
        }

        return if (horariosCriados.isNotEmpty()) {
            val lista = horariosCriados.joinToString(" e ")
            CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Alarmes Configurados", lista)
            "⏰ Configurei ${horariosCriados.size} alarme(s) para $lista no Relógio."
        } else {
            "⚠️ Não foi possível programar o alarme neste aparelho."
        }
    }

    private fun dispararIntentAlarme(
        appCtx: Context,
        hora: Int,
        minuto: Int,
        rotulo: String,
        skipUi: Boolean
    ): Boolean {
        val intentAlarme = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hora)
            putExtra(AlarmClock.EXTRA_MINUTES, minuto)
            putExtra(AlarmClock.EXTRA_MESSAGE, rotulo)
            putExtra(AlarmClock.EXTRA_SKIP_UI, skipUi)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            appCtx.startActivity(intentAlarme)
            true
        }.getOrDefault(false)
    }
}
