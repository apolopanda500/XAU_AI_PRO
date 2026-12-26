package com.seuprojeto.copilot.automation.engine

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings

data class AppInstaladoInfo(
    val nomeExibicao: String,
    val pacote: String,
    val versao: String,
    val isSistema: Boolean
)

/**
 * Motor Dinâmico de Leitura de Aplicativos Instalados (Zero hardcode / Zero apps fixos).
 * Descobre qualquer app instalado no aparelho via PackageManager em tempo real.
 */
object DynamicInstalledAppsEngine {

    /** Varre dinamicamente todos os aplicativos lançáveis instalados no dispositivo. */
    fun listarAppsInstaladosDinamicamente(context: Context, filtroRaw: String = ""): List<AppInstaladoInfo> {
        val pm = context.packageManager
        val filtro = filtroRaw.trim().lowercase()

        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }

        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, 0)
        }

        val vistos = mutableSetOf<String>()
        val resultado = mutableListOf<AppInstaladoInfo>()

        for (ri in resolveInfos) {
            val pkg = ri.activityInfo?.packageName ?: continue
            if (!vistos.add(pkg)) continue

            val label = ri.loadLabel(pm)?.toString()?.trim().orEmpty().ifEmpty { pkg }
            if (filtro.isNotEmpty() && !label.lowercase().contains(filtro) && !pkg.lowercase().contains(filtro)) {
                continue
            }

            val appInfo = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getApplicationInfo(pkg, 0)
                }
            } catch (_: Exception) { null }

            val ver = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0L)).versionName ?: "1.0"
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, 0).versionName ?: "1.0"
                }
            } catch (_: Exception) { "1.0" }

            val isSys = ((appInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM) != 0
            resultado.add(AppInstaladoInfo(label, pkg, ver, isSys))
        }

        return resultado.sortedBy { it.nomeExibicao.lowercase() }
    }

    /** Localiza e abre dinamicamente qualquer aplicativo instalado pelo nome ou pacote. */
    fun abrirAppPorBuscaDinamica(context: Context, consulta: String): String {
        val termo = consulta.trim()
        if (termo.isEmpty()) return "Uso: /abrir <nome_do_app_ou_pacote>"

        val apps = listarAppsInstaladosDinamicamente(context, termo)
        val escolhido = apps.firstOrNull { it.nomeExibicao.equals(termo, true) }
            ?: apps.firstOrNull { it.pacote.equals(termo, true) }
            ?: apps.firstOrNull()
            ?: return "⚠️ Nenhum aplicativo correspondente a '$termo' foi encontrado instalado neste aparelho."

        val launchIntent = context.packageManager.getLaunchIntentForPackage(escolhido.pacote)
            ?: return "⚠️ O aplicativo '${escolhido.nomeExibicao}' (${escolhido.pacote}) não possui tela inicial lançável."

        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(launchIntent)
            "🚀 Abrindo '${escolhido.nomeExibicao}' (${escolhido.pacote} · v${escolhido.versao})..."
        } catch (e: Exception) {
            "⚠️ Falha ao abrir '${escolhido.nomeExibicao}': ${e.message}"
        }
    }

    /** Exibe detalhes técnicos reais do aplicativo encontrado dinamicamente. */
    fun inspecionarAppDinamico(context: Context, consulta: String): String {
        val termo = consulta.trim()
        if (termo.isEmpty()) return "Uso: /appinfo <nome_do_app_ou_pacote>"

        val apps = listarAppsInstaladosDinamicamente(context, termo)
        val alvo = apps.firstOrNull()
            ?: return "⚠️ Aplicativo '$termo' não encontrado neste dispositivo."

        val rodando = try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            @Suppress("DEPRECATION")
            am.runningAppProcesses?.any { it.processName.startsWith(alvo.pacote) } == true
        } catch (_: Exception) { false }

        return """
            📦 [INSPEÇÃO DE APLICATIVO]
            • Nome: ${alvo.nomeExibicao}
            • Pacote: ${alvo.pacote}
            • Versão: ${alvo.versao}
            • Tipo: ${if (alvo.isSistema) "Sistema Android" else "Instalado pelo Usuário"}
            • Em execução: ${if (rodando) "SIM (processo ativo)" else "Não no momento"}
        """.trimIndent()
    }

    /**
     * Encerra processos em segundo plano do app alvo (via ActivityManager) ou abre
     * a tela oficial de detalhes do aplicativo para parada forçada limpa pelo usuário.
     */
    fun encerrarOuGerenciarApp(context: Context, consulta: String, abrirTelaSistema: Boolean = false): String {
        val termo = consulta.trim()
        if (termo.isEmpty()) return "Uso: /fechar <nome_do_app_ou_pacote>"

        val apps = listarAppsInstaladosDinamicamente(context, termo)
        val alvo = apps.firstOrNull()
            ?: return "⚠️ Aplicativo '$termo' não encontrado instalado neste aparelho."

        if (alvo.pacote == context.packageName) {
            return "⚠️ Use o botão voltar ou o gerenciador do sistema para encerrar o próprio Copilot."
        }

        try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            @Suppress("DEPRECATION")
            am.killBackgroundProcesses(alvo.pacote)
        } catch (_: Exception) {}

        if (abrirTelaSistema) {
            val it = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${alvo.pacote}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(it)
            return "⚙️ Processos de fundo de '${alvo.nomeExibicao}' encerrados e tela de gerenciamento aberta."
        }

        return "🛑 Sinal de encerramento em segundo plano enviado para '${alvo.nomeExibicao}' (${alvo.pacote}).\n" +
            "Dica: Use '/appcfg ${alvo.nomeExibicao}' para abrir a tela do Android e Forçar Parada."
    }
}
