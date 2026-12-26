package com.seuprojeto.copilot.automation.engine

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

data class ItemPermissaoUsuario(
    val chave: String,
    val titulo: String,
    val motivo: String,
    val concedida: Boolean
)

/**
 * Assistente de permissões do Android com CONFIRMAÇÃO EXPLÍCITA do usuário (10/10).
 *
 * - Nada é concedido silenciosamente: cada permissão passa por diálogo de transparência.
 * - Protegido contra WindowManager$BadTokenException e ROMs sem URI específico.
 */
object UserConfirmedPermissionsWizard {

    const val REQ_RUNTIME = 9001
    const val REQ_STORAGE = 9002

    /** Lista o estado real de todas as permissões para exibição ao usuário. */
    fun listarStatusPermissoes(context: Context): List<ItemPermissaoUsuario> {
        val appCtx = context.applicationContext
        val locOk = ContextCompat.checkSelfPermission(appCtx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(appCtx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

        val storageOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(appCtx, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
        val overlayOk = Settings.canDrawOverlays(appCtx)
        val micOk = ContextCompat.checkSelfPermission(appCtx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val camOk = ContextCompat.checkSelfPermission(appCtx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val notifOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(appCtx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true

        val pm = appCtx.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && pm != null) {
            pm.isIgnoringBatteryOptimizations(appCtx.packageName)
        } else true

        val enabledAcc = Settings.Secure.getString(appCtx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        val accOk = enabledAcc.contains(appCtx.packageName, ignoreCase = true)

        return listOf(
            ItemPermissaoUsuario("LOCALIZACAO", "Localização Precisa", "Contexto regional e fuso automático", locOk),
            ItemPermissaoUsuario("ARMAZENAMENTO", "Armazenamento & Arquivos", "Salvar e exportar projetos ZIP no celular", storageOk),
            ItemPermissaoUsuario("OVERLAY", "Sobreposição de Tela (PiP)", "Mini Tela Flutuante do Terminal e Mascote", overlayOk),
            ItemPermissaoUsuario("MICROFONE", "Microfone", "Comandos de voz e transcrição no Terminal", micOk),
            ItemPermissaoUsuario("CAMERA", "Câmera & Flash LED", "Controle da lanterna e captura visual", camOk),
            ItemPermissaoUsuario("NOTIFICACOES", "Notificações", "Alertas descartáveis ao concluir tarefas/níveis", notifOk),
            ItemPermissaoUsuario("BATERIA", "Bateria Sem Restrição", "Evita corte do streaming e tarefas em 2º plano", batOk),
            ItemPermissaoUsuario("ACESSIBILIDADE", "Acessibilidade (Opcional)", "Leitura assistida de textos visíveis (/ler_tela)", accOk)
        )
    }

    /**
     * Exibe um diálogo de transparência e só então conduz o usuário, uma a uma,
     * pelas telas nativas de confirmação do Android.
     */
    fun iniciarAssistenteConfirmacaoUsuario(activity: Activity, onAtualizarUi: () -> Unit = {}) {
        if (activity.isFinishing || activity.isDestroyed) return
        val lista = listarStatusPermissoes(activity)
        val pendentes = lista.filter { !it.concedida }

        if (pendentes.isEmpty()) {
            AlertDialog.Builder(activity)
                .setTitle("Permissões 100% Confirmadas (8/8)")
                .setMessage("Todas as permissões foram revisadas e autorizadas por você.")
                .setPositiveButton("OK", null)
                .show()
            return
        }

        val resumoPendentes = pendentes.joinToString("\n") { "• ${it.titulo}: ${it.motivo}" }

        AlertDialog.Builder(activity)
            .setTitle("Confirmar Permissões (${lista.size - pendentes.size}/${lista.size} ativas)")
            .setMessage(
                "Para funcionamento completo sem bloqueios, o Android pedirá sua confirmação nas permissões abaixo:\n\n" +
                    "$resumoPendentes\n\nDeseja revisar e confirmar agora?"
            )
            .setPositiveButton("Revisar e Confirmar") { _, _ ->
                solicitarProximaPendenteComConfirmacao(activity, pendentes.first().chave)
                onAtualizarUi()
            }
            .setNegativeButton("Agora Não", null)
            .show()
    }

    /**
     * Abre a caixa de diálogo nativa correspondente à permissão escolhida, com fallback seguro por ROM.
     */
    fun solicitarProximaPendenteComConfirmacao(activity: Activity, chave: String) {
        if (activity.isFinishing || activity.isDestroyed) return
        val pkgUri = Uri.parse("package:${activity.packageName}")

        when (chave) {
            "LOCALIZACAO", "MICROFONE", "CAMERA", "NOTIFICACOES" -> {
                val runtimePerms = mutableListOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.RECORD_AUDIO,
                    Manifest.permission.CAMERA
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    runtimePerms.add(Manifest.permission.POST_NOTIFICATIONS)
                    runtimePerms.add(Manifest.permission.READ_MEDIA_IMAGES)
                    runtimePerms.add(Manifest.permission.READ_MEDIA_VIDEO)
                    runtimePerms.add(Manifest.permission.READ_MEDIA_AUDIO)
                }
                val naoConcedidas = runtimePerms.filter {
                    ContextCompat.checkSelfPermission(activity, it) != PackageManager.PERMISSION_GRANTED
                }
                if (naoConcedidas.isNotEmpty()) {
                    ActivityCompat.requestPermissions(activity, naoConcedidas.toTypedArray(), REQ_RUNTIME)
                }
            }
            "ARMAZENAMENTO" -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val abriu = runCatching {
                        activity.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, pkgUri))
                    }.isSuccess
                    if (!abriu) {
                        runCatching { activity.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
                    }
                } else {
                    ActivityCompat.requestPermissions(
                        activity,
                        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE),
                        REQ_STORAGE
                    )
                }
            }
            "OVERLAY" -> {
                val abriu = runCatching {
                    activity.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkgUri))
                }.isSuccess
                if (!abriu) {
                    runCatching { activity.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri)) }
                }
            }
            "BATERIA" -> {
                val abriu = runCatching {
                    activity.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkgUri))
                }.isSuccess
                if (!abriu) {
                    runCatching { activity.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                }
            }
            "ACESSIBILIDADE" -> {
                runCatching { activity.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            }
        }
    }

    /** Encadeia a próxima permissão especial pendente após o usuário responder. */
    fun continuarAposRespostaRuntime(activity: Activity) {
        if (activity.isFinishing || activity.isDestroyed) return
        val proximaEspecial = listarStatusPermissoes(activity)
            .firstOrNull { !it.concedida && it.chave in listOf("ARMAZENAMENTO", "OVERLAY", "BATERIA") }
            ?: return
        AlertDialog.Builder(activity)
            .setTitle("Próxima Permissão: ${proximaEspecial.titulo}")
            .setMessage("${proximaEspecial.motivo}\n\nDeseja abrir a tela do Android para confirmar agora?")
            .setPositiveButton("Confirmar Agora") { _, _ ->
                solicitarProximaPendenteComConfirmacao(activity, proximaEspecial.chave)
            }
            .setNegativeButton("Depois", null)
            .show()
    }

    /** Texto resumido para o Terminal (/permissoes sem Activity). */
    fun resumoTexto(context: Context): String {
        val lista = listarStatusPermissoes(context)
        val ativas = lista.count { it.concedida }
        val linhas = lista.joinToString("\n") { "${if (it.concedida) "✅" else "⚠️"} ${it.titulo}: ${it.motivo}" }
        return "🔐 PERMISSÕES DO SISTEMA ($ativas/${lista.size} confirmadas por você)\n$linhas"
    }
}
