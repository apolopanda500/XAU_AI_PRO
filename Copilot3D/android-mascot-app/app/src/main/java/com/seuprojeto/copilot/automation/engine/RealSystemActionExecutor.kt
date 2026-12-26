package com.seuprojeto.copilot.automation.engine

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.seuprojeto.copilot.MainActivity
import com.seuprojeto.copilot.MascotOverlayService
import com.seuprojeto.copilot.ui.design.ArenaLiveDimensionBackgroundView
import com.seuprojeto.copilot.ui.design.Mt5ProfitMarketSuiteBuilder
import com.seuprojeto.copilot.ui.design.TemaFundoArena
import java.util.Locale

object RealSystemActionExecutor {

    private var lanternaLigada = false

    /**
     * Intercepta comandos de ação e executa efeitos reais no sistema Android e nas abas do Copilot.
     * Retorna a confirmação da ação executada, ou null se for uma conversa comum para a IA.
     */
    fun tentarExecutarAcaoReal(context: Context, entradaRaw: String): String? {
        val appCtx = context.applicationContext
        val cmd = entradaRaw.trim()
        val low = cmd.lowercase(Locale.US)

        // 1. AÇÕES REAIS DE HARDWARE DO ANDROID (LANTERNA, ALARME, TIMER)
        if (low == "ligar lanterna" || low == "lanterna on" || low == "acender lanterna") {
            return alternarLanternaReal(appCtx, true)
        }
        if (low == "desligar lanterna" || low == "lanterna off" || low == "apagar lanterna") {
            return alternarLanternaReal(appCtx, false)
        }
        if (low.startsWith("timer ") || low.startsWith("temporizador ")) {
            val segs = low.substringAfter(" ").filter { it.isDigit() }.toIntOrNull() ?: 60
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, segs)
                putExtra(AlarmClock.EXTRA_MESSAGE, "Timer Copilot")
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return try {
                appCtx.startActivity(intent)
                "⏱️ Timer real de ${segs}s criado e aberto no Relógio do Android."
            } catch (_: Exception) {
                "⚠️ Não foi possível abrir o app de Relógio neste dispositivo."
            }
        }
        if (low.startsWith("alarme ")) {
            val horaMin = low.substringAfter(" ").trim()
            val partes = horaMin.split(":")
            val h = partes.getOrNull(0)?.toIntOrNull()
            val m = partes.getOrNull(1)?.toIntOrNull() ?: 0
            if (h != null && h in 0..23 && m in 0..59) {
                val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                    putExtra(AlarmClock.EXTRA_HOUR, h)
                    putExtra(AlarmClock.EXTRA_MINUTES, m)
                    putExtra(AlarmClock.EXTRA_MESSAGE, "Alarme Copilot")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                return try {
                    appCtx.startActivity(intent)
                    "⏰ Alarme real configurado para %02d:%02d no sistema Android.".format(h, m)
                } catch (_: Exception) {
                    "⚠️ Erro ao configurar alarme no sistema."
                }
            }
        }

        // 2. ABRIR APLICATIVOS EXTERNOS E CONFIGURAÇÕES REAIS DO CELULAR
        if (low.startsWith("abrir ")) {
            val alvo = limparAlvoApp(cmd.trim().substringAfter(" ", ""))
            if (alvo.isEmpty()) return null
            // Arquivo existente tem prioridade sobre aplicativo de mesmo nome.
            if (OmniFileUniverseEngine.localizarArquivoGlobal(appCtx, alvo) != null) {
                return OmniFileUniverseEngine.processarArquivoUniversal(appCtx, alvo, compartilharSocial = false)
            }
            // App instalado? Resolve dinamicamente pelo PackageManager (sem mapa fixo).
            val porPacote = DynamicInstalledAppsEngine.listarAppsInstaladosDinamicamente(appCtx, alvo)
            if (porPacote.isNotEmpty()) {
                return DynamicInstalledAppsEngine.abrirAppPorBuscaDinamica(appCtx, alvo)
            }
            return abrirAppOuConfiguracaoReal(appCtx, alvo.lowercase(Locale.US))
        }
        if (low.startsWith("fechar ")) {
            val alvo = limparAlvoApp(cmd.trim().substringAfter(" ", ""))
            return DynamicInstalledAppsEngine.encerrarOuGerenciarApp(appCtx, alvo, abrirTelaSistema = false)
        }

        // 3. PESQUISA REAL NO NAVEGADOR / YOUTUBE / GOOGLE
        if (low.startsWith("pesquisar ") || low.startsWith("google ")) {
            val termo = cmd.substringAfter(" ").trim()
            if (termo.isNotEmpty()) {
                val uri = Uri.parse("https://www.google.com/search?q=" + Uri.encode(termo))
                return runCatching {
                    appCtx.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    "🌐 Pesquisa aberta no navegador real para: \"$termo\"."
                }.getOrElse { "⚠️ Nenhum navegador disponível para abrir a pesquisa." }
            }
        }
        if (low.startsWith("youtube ")) {
            val termo = cmd.substringAfter(" ").trim()
            if (termo.isNotEmpty()) {
                val uri = Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(termo))
                return runCatching {
                    appCtx.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    "▶️ Busca real aberta no YouTube para: \"$termo\"."
                }.getOrElse { "⚠️ Não foi possível abrir o YouTube neste dispositivo." }
            }
        }

        // 4. CONTROLE DIRETO DAS OUTRAS ABAS E DO MASCOTE DENTRO DO COPILOT
        if (low.startsWith("mercado ") || low.startsWith("grafico ") || low.startsWith("gráfico ")) {
            val ativo = cmd.substringAfter(" ").trim().uppercase(Locale.US)
            if (ativo.isNotEmpty()) {
                Mt5ProfitMarketSuiteBuilder.salvarAtivoFocado(appCtx, ativo)
                try { Mt5ProfitMarketSuiteBuilder.retomarStreamFocado(appCtx) } catch (_: Exception) {}
                navegarAbaCopilot(appCtx, 2) // Aba Mercado
                return "📈 Ativo $ativo ativado no foco de mercado e aba Mercado aberta!"
            }
        }
        if (low == "ir para arena" || low == "abrir arena") {
            navegarAbaCopilot(appCtx, 1)
            return "🎮 Navegando para a aba Arena (Estúdio 3D & Árvore Quântica)."
        }
        if (low == "ir para nucleo" || low == "ir para núcleo" || low == "abrir nucleo") {
            navegarAbaCopilot(appCtx, 0)
            return "⚡ Navegando para a aba Núcleo (Telemetria & Hardware)."
        }
        if (low == "ir para terminal" || low == "abrir terminal") {
            navegarAbaCopilot(appCtx, 3)
            return "🖥️ Navegando para a aba Terminal."
        }
        if (low == "ir para ajustes" || low == "abrir ajustes") {
            navegarAbaCopilot(appCtx, 4)
            return "⚙️ Navegando para a aba Ajustes."
        }
        if (low == "ligar mascote" || low == "ativar mascote") {
            if (!Settings.canDrawOverlays(appCtx)) {
                val it = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${appCtx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { appCtx.startActivity(it) }
                return "🔓 Abrindo permissão de sobreposição do Android para ativar o mascote na tela."
            }
            ContextCompat.startForegroundService(appCtx, Intent(appCtx, MascotOverlayService::class.java))
            MascotOverlayService.instance?.atualizarVisibilidadePorAba(true)
            return "🤖 Mascote flutuante ativado na tela do celular!"
        }
        if (low == "desligar mascote" || low == "ocultar mascote") {
            MascotOverlayService.instance?.atualizarVisibilidadePorAba(false)
            return "🔕 Mascote flutuante ocultado."
        }
        if (low.contains("fundo 6d") || low.contains("singularidade 6d")) {
            ArenaLiveDimensionBackgroundView.salvarTema(appCtx, TemaFundoArena.SINGULARIDADE_6D)
            return "🌌 Ambiente da Arena alterado para Singularidade 6D!"
        }

        // 5. LIMPEZA REAL DE ARMAZENAMENTO (cache seguro; "limpar sistema/memória" segue fluxo existente)
        if (low == "limpar cache" || low == "liberar espaco" || low == "liberar espaço") {
            return "🧹 " + AutonomousSelfHealingAndEcoGovernor.limparTemporariosSeguros(appCtx)
        }

        return null // Não é comando de ação direta -> segue para o cérebro de IA
    }

    private fun alternarLanternaReal(appCtx: Context, ligar: Boolean): String {
        return try {
            val cm = appCtx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val camComFlash = cm.cameraIdList.firstOrNull { id ->
                runCatching {
                    cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                }.getOrDefault(false)
            } ?: return "⚠️ Nenhuma câmera com flash disponível neste dispositivo."
            cm.setTorchMode(camComFlash, ligar)
            lanternaLigada = ligar
            if (ligar) "🔦 Lanterna LED do aparelho LIGADA fisicamente!" else "🌑 Lanterna LED DESLIGADA."
        } catch (e: Exception) {
            "⚠️ Permissão de câmera necessária para controlar o flash LED (${e.message})."
        }
    }

    /**
     * Normaliza o alvo de "abrir/fechar": remove "app/aplicativo", corta apêndices
     * após vírgula/ponto e vírgula e tira cortesias do fim ("por favor", "agora").
     */
    private fun limparAlvoApp(bruto: String): String {
        var t = bruto.trim().trim('"', '\'', '.', '!', '?', ':')
        t = t.substringBefore(",").substringBefore(";").trim()
        t = t.replace(Regex("^(o\\s+|a\\s+|meu\\s+|minha\\s+)?(app|aplicativo|aplicação|aplicacao|programa)\\s+", RegexOption.IGNORE_CASE), "")
        t = t.replace(Regex("\\s+(por favor|agora|pra mim|para mim|pfv)$", RegexOption.IGNORE_CASE), "")
        return t.trim()
    }

    private fun abrirAppOuConfiguracaoReal(appCtx: Context, alvo: String): String {
        val actionConfig = when {
            alvo.contains("wifi") || alvo.contains("wi-fi") -> Settings.ACTION_WIFI_SETTINGS
            alvo.contains("bluetooth") -> Settings.ACTION_BLUETOOTH_SETTINGS
            alvo.contains("tela") || alvo.contains("brilho") -> Settings.ACTION_DISPLAY_SETTINGS
            alvo.contains("bateria") -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            alvo.contains("apps") || alvo.contains("aplicativos") -> Settings.ACTION_APPLICATION_SETTINGS
            alvo.contains("config") -> Settings.ACTION_SETTINGS
            else -> null
        }
        if (actionConfig != null) {
            return runCatching {
                appCtx.startActivity(Intent(actionConfig).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                "⚙️ Abrindo configuração real do Android: $alvo."
            }.getOrElse { "⚠️ Tela de configuração indisponível nesta versão do Android." }
        }

        val pm = appCtx.packageManager
        val apps = runCatching { pm.getInstalledApplications(0) }.getOrDefault(emptyList())
        val match = apps.firstOrNull { appInfo ->
            val label = runCatching { pm.getApplicationLabel(appInfo).toString().lowercase(Locale.US) }.getOrDefault("")
            label.contains(alvo) || appInfo.packageName.lowercase(Locale.US).contains(alvo)
        }
        if (match != null) {
            val launchIntent = pm.getLaunchIntentForPackage(match.packageName)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                appCtx.startActivity(launchIntent)
                val nomeReal = pm.getApplicationLabel(match)
                return "🚀 Abrindo aplicativo real instalado: $nomeReal (${match.packageName})."
            }
        }
        return "⚠️ Aplicativo \"$alvo\" não encontrado instalado neste aparelho."
    }

    private fun navegarAbaCopilot(appCtx: Context, indexAba: Int) {
        val intent = Intent(appCtx, MainActivity::class.java).apply {
            putExtra("abrir_aba_index", indexAba)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        appCtx.startActivity(intent)
    }
}
