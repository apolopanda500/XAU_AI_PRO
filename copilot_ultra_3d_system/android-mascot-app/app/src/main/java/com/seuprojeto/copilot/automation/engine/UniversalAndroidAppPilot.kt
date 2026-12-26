package com.seuprojeto.copilot.automation.engine

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.Settings
import android.view.accessibility.AccessibilityNodeInfo
import com.seuprojeto.copilot.CopilotInteractionGuard
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale

object UniversalAndroidAppPilot {

    suspend fun executarAcaoUniversal(
        context: Context,
        service: AccessibilityService?,
        comando: String
    ): String {
        val appCtx = context.applicationContext
        val low = normalizar(comando)

        if (low.startsWith("abrir ") || low.startsWith("abra ") || low.startsWith("iniciar ")) {
            val nomeApp = comando.substringAfter(" ").trim()
            val apelido = when (normalizar(nomeApp)) {
                "zap", "whats" -> "whatsapp"
                "insta" -> "instagram"
                "face" -> "facebook"
                "yt", "tube" -> "youtube"
                "mt5" -> "metatrader"
                "config", "ajustes" -> "config"
                "galeria", "fotos" -> "galeria"
                else -> nomeApp
            }
            return if (SystemAppAndAlarmController.abrirQualquerAppPorNome(appCtx, apelido)) {
                "🚀 Abrindo $nomeApp..."
            } else {
                "Não encontrei '$nomeApp' instalado."
            }
        }

        if (low.startsWith("pesquisar ") || low.startsWith("buscar ") || low.startsWith("procurar ")) {
            val termo = comando.substringAfter(" ").trim()
            if (termo.isEmpty()) return "Informe o termo para pesquisar."
            if (digitarNoCampoFocadoOuBusca(appCtx, service, termo)) {
                CentralEventHub.registrar(CategoriaEvento.IA_VOZ, "Busca no App", termo)
                return "🔍 Pesquisando '$termo' na tela atual."
            }
            return try {
                val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=${URLEncoder.encode(termo, "UTF-8")}")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                appCtx.startActivity(webIntent)
                "🌐 Pesquisando '$termo' no navegador."
            } catch (e: Exception) {
                "⚠️ Falha ao abrir navegador: ${e.message}"
            }
        }

        if (low.startsWith("clicar em ") || low.startsWith("clique em ") || low.startsWith("tocar em ") || low.startsWith("toque em ")) {
            val alvo = comando.substringAfter(" em ").trim()
            val ok = ScreenAutomationEngine.clicarPorTexto(service, alvo)
            return if (ok) "👆 Cliquei em '$alvo'." else "Não encontrei '$alvo' visível na tela."
        }

        if (low.startsWith("escrever ") || low.startsWith("escreva ") || low.startsWith("digitar ") || low.startsWith("digite ")) {
            val textoParaDigitar = comando.substringAfter(" ").trim()
            val ok = digitarNoCampoFocadoOuBusca(appCtx, service, textoParaDigitar)
            return if (ok) "⌨️ Texto inserido." else "Nenhum campo de texto ativo encontrado."
        }

        when {
            low == "voltar" || low == "volte" -> {
                if (service == null || !CopilotInteractionGuard.podeAgirNaTela(appCtx)) return "⚠️ Ação bloqueada pelo controle de segurança."
                service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                return "↩️ Voltando."
            }
            low.contains("tela inicial") || low == "home" || low.contains("ir para inicio") -> {
                if (service == null || !CopilotInteractionGuard.podeAgirNaTela(appCtx)) return "⚠️ Ação bloqueada pelo controle de segurança."
                service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
                return "🏠 Tela inicial."
            }
            low.contains("rolar para baixo") || low.contains("descer tela") -> {
                return if (rolarTela(service, paraBaixo = true)) "⬇️ Rolando para baixo." else "⚠️ Não foi possível rolar a tela."
            }
            low.contains("rolar para cima") || low.contains("subir tela") -> {
                return if (rolarTela(service, paraBaixo = false)) "⬆️ Rolando para cima." else "⚠️ Não foi possível rolar a tela."
            }
        }

        if (low.contains("alarme") || low.contains("despertador")) {
            return SystemAppAndAlarmController.configurarAlarmesDaFrase(appCtx, comando)
        }
        if (low.contains("timer") || low.contains("temporizador") || low.contains("cronometro")) {
            val minutos = Regex("\\d+").find(low)?.value?.toIntOrNull()?.coerceIn(1, 1440) ?: 5
            val criado = dispararTimerSeguro(appCtx, minutos * 60, skipUi = true) ||
                dispararTimerSeguro(appCtx, minutos * 60, skipUi = false)
            return if (criado) "⏱️ Timer de $minutos minuto(s) iniciado." else "⚠️ Não foi possível iniciar o timer neste dispositivo."
        }

        when {
            low.contains("wi-fi") || low.contains("wifi") -> {
                runCatching { appCtx.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                return "📶 Configurações de Wi-Fi."
            }
            low.contains("bluetooth") -> {
                runCatching { appCtx.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                return "🔵 Configurações de Bluetooth."
            }
            low.contains("configuracoes do celular") || low.contains("ajustes do android") || low == "configuracoes" || low == "configurações" -> {
                runCatching { appCtx.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                return "⚙️ Configurações do Android."
            }
        }

        return ""
    }

    private fun dispararTimerSeguro(appCtx: Context, segundos: Int, skipUi: Boolean): Boolean {
        val intentTimer = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, segundos)
            putExtra(AlarmClock.EXTRA_MESSAGE, "Copilot Timer")
            putExtra(AlarmClock.EXTRA_SKIP_UI, skipUi)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            appCtx.startActivity(intentTimer)
            true
        }.getOrDefault(false)
    }

    private fun digitarNoCampoFocadoOuBusca(appCtx: Context, service: AccessibilityService?, texto: String): Boolean {
        if (service == null || !CopilotInteractionGuard.podeAgirNaTela(appCtx)) return false
        val root = service.rootInActiveWindow ?: return false
        val focado = runCatching { root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }.getOrNull()
        val alvo = if (focado != null && focado.isEditable && !focado.isPassword) {
            focado
        } else {
            reciclar(focado)
            encontrarPrimeiroEditavel(root, profundidade = 0)
        } ?: return false

        return try {
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, texto)
            }
            runCatching { alvo.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args) }.getOrDefault(false)
        } finally {
            reciclar(alvo)
        }
    }

    private fun encontrarPrimeiroEditavel(node: AccessibilityNodeInfo?, profundidade: Int): AccessibilityNodeInfo? {
        if (node == null || profundidade > 16 || node.isPassword) return null
        if (node.isEditable && node.isVisibleToUser) return node
        for (i in 0 until node.childCount) {
            val filho = runCatching { node.getChild(i) }.getOrNull() ?: continue
            val achado = encontrarPrimeiroEditavel(filho, profundidade + 1)
            if (achado != null) {
                if (achado !== filho) reciclar(filho)
                return achado
            }
            reciclar(filho)
        }
        return null
    }

    private fun rolarTela(service: AccessibilityService?, paraBaixo: Boolean): Boolean {
        if (service == null) return false
        val dm = service.resources.displayMetrics
        val cx = dm.widthPixels / 2f
        val yInicio = if (paraBaixo) dm.heightPixels * 0.72f else dm.heightPixels * 0.28f
        val yFim = if (paraBaixo) dm.heightPixels * 0.28f else dm.heightPixels * 0.72f
        return ScreenActionAgent.deslizarSeguro(service, "AUTO_COMPLETAR", cx, yInicio, cx, yFim, 320L)
    }

    private fun reciclar(node: AccessibilityNodeInfo?) {
        if (node != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            @Suppress("DEPRECATION")
            runCatching { node.recycle() }
        }
    }

    private fun normalizar(s: String): String {
        return Normalizer.normalize(s.lowercase(Locale.ROOT).trim(), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
    }
}
