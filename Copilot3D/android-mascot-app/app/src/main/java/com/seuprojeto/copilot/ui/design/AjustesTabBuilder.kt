package com.seuprojeto.copilot.ui.design

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.seuprojeto.copilot.AdaptiveBatteryGovernor
import com.seuprojeto.copilot.AccountManager
import com.seuprojeto.copilot.CopilotDesignSystem
import com.seuprojeto.copilot.CopilotSettings
import com.seuprojeto.copilot.CustomVoiceLibrary
import com.seuprojeto.copilot.MainActivity
import com.seuprojeto.copilot.MascotOverlayService
import com.seuprojeto.copilot.MascotSize
import com.seuprojeto.copilot.OnboardingWizardActivity
import com.seuprojeto.copilot.SessaoManager
import com.seuprojeto.copilot.VoiceDownloader
import com.seuprojeto.copilot.VoicePersona
import com.seuprojeto.copilot.VoiceSourceType
import kotlinx.coroutines.runBlocking

/**
 * Aba AJUSTES — configuração e permissões em um só lugar.
 */
class AjustesTabBuilder(
    private val context: Activity,
    private val onAjustesChanged: () -> Unit,
    private val onNotify: (String) -> Unit,
    private val onShowAlterarSenha: () -> Unit,
    private val onToggleUltraMode: () -> Unit,
    private val onTemaAlterado: () -> Unit = {}
) {
    private val collapsibles = mutableListOf<Pair<LinearLayout, TextView>>()

    fun build(): LinearLayout {
        val v = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                CopilotDesignSystem.dp(context, 12),
                CopilotDesignSystem.dp(context, 12),
                CopilotDesignSystem.dp(context, 12),
                CopilotDesignSystem.dp(context, 18),
            )
        }

        val master = MestreUnificadoToggleCard.criarCartaoUnificadoAjustes(
            context = context,
            onExportarBackup = {
                try {
                    val res = com.seuprojeto.copilot.automation.engine.FullAccountVaultBackupEngine.exportarBackupCompletoConta(context)
                    onNotify(res)
                } catch (e: Exception) { onNotify("Falha backup: ${e.message}") }
            },
            onRestaurarBackup = {
                try {
                    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "*/*"
                    }
                    context.startActivity(intent)
                    onNotify("Selecione o arquivo de backup para restaurar.")
                } catch (e: Exception) { onNotify("Falha restaurar: ${e.message}") }
            },
            onAbrirPrivacidade = {
                try {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/apolopanda500/copilot-ultra-3d-system"))
                    context.startActivity(intent)
                } catch (_: Exception) { onNotify("Não foi possível abrir a política.") }
            },
            onExibirMensagem = { msg -> onNotify(msg) },
            onTemaAlterado = { onTemaAlterado() }
        )
        v.addView(master)
        v.addView(buildMascoteCard())
        v.addView(buildPermissoesCard())

        v.addView(buildInteracaoCard())
        v.addView(buildEnergiaCard())
        return v
    }

    /**
     * Controle explícito do que o Copilot pode tocar. Ambos desligados por padrão:
     * o mascote apenas observa e o dedo do humano sempre chega ao app de baixo.
     */
    private fun buildInteracaoCard(): LinearLayout {
        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(CopilotDesignSystem.dp(context, 14), CopilotDesignSystem.dp(context, 10),
                CopilotDesignSystem.dp(context, 14), CopilotDesignSystem.dp(context, 14))
        }
        val acoes = CopilotSettings.permiteAcoesAutomaticas
        val toques = CopilotSettings.mascoteInterceptaToques
        body.addView(TextView(context).apply {
            text = "Segurança: por padrão o Copilot só observa. Cliques/toques automáticos e captura de toques pelo mascote exigem ativação explícita."
            textSize = 12f; setTextColor(CopilotDesignSystem.COLOR_TEXT_MUTED); setPadding(0, 2, 0, 8)
        })
        body.addView(CopilotDesignSystem.createButton(
            context,
            if (acoes) "Ações automáticas na tela: LIGADAS" else "Ações automáticas na tela: DESLIGADAS",
            if (acoes) CopilotDesignSystem.Tone.SUCCESS else CopilotDesignSystem.Tone.NEUTRAL,
            true, true
        ) {
            CopilotSettings.permiteAcoesAutomaticas = !CopilotSettings.permiteAcoesAutomaticas
            runCatching {
                com.seuprojeto.copilot.data.memory.CentralEventHub.registrar(
                    com.seuprojeto.copilot.data.memory.CategoriaEvento.SISTEMA,
                    "Ações automáticas na tela: ${if (CopilotSettings.permiteAcoesAutomaticas) "LIGADAS" else "DESLIGADAS"}",
                    "Alterado pelo usuário em Ajustes > Segurança e Toques."
                )
                com.seuprojeto.copilot.automation.engine.RealtimeNotificationCommandCenter.atualizarNotificacaoAgora(context)
            }
            onAjustesChanged()
        })
        body.addView(CopilotDesignSystem.createButton(
            context,
            if (toques) "Mascote intercepta toques: LIGADO" else "Mascote intercepta toques: DESLIGADO",
            if (toques) CopilotDesignSystem.Tone.SUCCESS else CopilotDesignSystem.Tone.NEUTRAL,
            true, true
        ) {
            CopilotSettings.mascoteInterceptaToques = !CopilotSettings.mascoteInterceptaToques
            try { MascotOverlayService.instance?.aplicarPoliticaToques() } catch (_: Exception) {}
            runCatching {
                com.seuprojeto.copilot.data.memory.CentralEventHub.registrar(
                    com.seuprojeto.copilot.data.memory.CategoriaEvento.SISTEMA,
                    "Mascote intercepta toques: ${if (CopilotSettings.mascoteInterceptaToques) "LIGADO" else "DESLIGADO"}",
                    "Alterado pelo usuário em Ajustes > Segurança e Toques."
                )
                com.seuprojeto.copilot.automation.engine.RealtimeNotificationCommandCenter.atualizarNotificacaoAgora(context)
            }
            onAjustesChanged()
        })
        return collapsible("SEGURANÇA E TOQUES", true, body)
    }

    private fun buildEnergiaCard(): LinearLayout {
        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(CopilotDesignSystem.dp(context, 14), CopilotDesignSystem.dp(context, 10),
                CopilotDesignSystem.dp(context, 14), CopilotDesignSystem.dp(context, 14))
        }
        val status = TextView(context).apply { textSize = 12f; setTextColor(CopilotDesignSystem.COLOR_TEXT_MUTED) }
        lateinit var btn: Button
        btn = CopilotDesignSystem.createButton(context, "", CopilotDesignSystem.Tone.PRIMARY, true, true) {
            com.seuprojeto.copilot.automation.engine.NotificationAndBatteryOptimizer.alternarModoEconomiaBateria(context)
            val ativoAgora = com.seuprojeto.copilot.automation.engine.NotificationAndBatteryOptimizer.modoEconomiaAtivo
            btn.text = if (ativoAgora) "⚡ Desempenho Máximo" else "🔋 Economia Inteligente"
            status.text = if (ativoAgora) "Economia Inteligente ativa: 30 FPS adaptativo, IA e voz 100% ativas." else "Desempenho Máximo ativo: animação mais fluida."
            onAjustesChanged()
        }
        val ativo = com.seuprojeto.copilot.automation.engine.NotificationAndBatteryOptimizer.modoEconomiaAtivo
        btn.text = if (ativo) "⚡ Desempenho Máximo" else "🔋 Economia Inteligente"
        status.text = if (ativo) "Economia Inteligente ativa: 30 FPS adaptativo, IA e voz 100% ativas." else "Desempenho Máximo ativo: animação mais fluida."
        body.addView(status)
        body.addView(btn)
        return collapsible("ENERGIA & DESEMPENHO", true, body)
    }

    private fun collapsible(title: String, initiallyOpen: Boolean, body: LinearLayout): LinearLayout {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val wrap = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, CopilotDesignSystem.dp(context, 10)) }
        }
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(
                CopilotDesignSystem.dp(context, 14),
                CopilotDesignSystem.dp(context, 12),
                CopilotDesignSystem.dp(context, 14),
                CopilotDesignSystem.dp(context, 12)
            )
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(tema.bgCard())
                cornerRadius = CopilotDesignSystem.dp(context, 12).toFloat()
                setStroke(CopilotDesignSystem.dp(context, 1), tema.borderCard())
            }
        }
        val titleTv = TextView(context).apply {
            text = title
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(tema.textPrimary())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val arrowTv = TextView(context).apply {
            text = if (initiallyOpen) "▲" else "▼"
            textSize = 12f
            setTextColor(tema.accent())
        }
        header.addView(titleTv)
        header.addView(arrowTv)

        body.visibility = if (initiallyOpen) android.view.View.VISIBLE else android.view.View.GONE
        header.setOnClickListener {
            val abrir = body.visibility != android.view.View.VISIBLE
            body.visibility = if (abrir) android.view.View.VISIBLE else android.view.View.GONE
            arrowTv.text = if (abrir) "▲" else "▼"
        }

        collapsibles.add(body to arrowTv)
        wrap.addView(header)
        wrap.addView(body)
        return wrap
    }

    private fun buildMascoteCard(): LinearLayout {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                CopilotDesignSystem.dp(context, 14),
                CopilotDesignSystem.dp(context, 10),
                CopilotDesignSystem.dp(context, 14),
                CopilotDesignSystem.dp(context, 14)
            )
        }

                body.addView(TextView(context).apply {
            text = "Controle de voz do mascote (IA/TTS)"
            textSize = 12f
            setTextColor(tema.textSecondary())
            setPadding(0, 2, 0, 8)
        })

        val vozAtiva = CopilotSettings.vozAtiva
        body.addView(CopilotDesignSystem.createButton(
            context,
            if (vozAtiva) "🔊 Síntese de Voz (TTS): ATIVA" else "🔇 Síntese de Voz (TTS): MUDA",
            if (vozAtiva) CopilotDesignSystem.Tone.SUCCESS else CopilotDesignSystem.Tone.NEUTRAL,
            true,
            true
        ) {
            CopilotSettings.vozAtiva = !CopilotSettings.vozAtiva
            onAjustesChanged()
        })

        return collapsible("MASCOTE & VOZ NEURAL", true, body)
    }

    private fun buildPermissoesCard(): LinearLayout {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                CopilotDesignSystem.dp(context, 14),
                CopilotDesignSystem.dp(context, 10),
                CopilotDesignSystem.dp(context, 14),
                CopilotDesignSystem.dp(context, 14)
            )
        }

        val itens = listOf(
            "Sobreposição de Tela (Overlay)" to Settings.canDrawOverlays(context),
            "Notificações" to (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else true),
            "Microfone (Voz)" to (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED),
            "Localização" to (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED),
            "Câmera / Lanterna" to (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
        )

        itens.forEach { (nome, ok) ->
            body.addView(TextView(context).apply {
                text = if (ok) "✅ $nome: Concedida" else "⚠️ $nome: Pendente"
                textSize = 12f
                setTextColor(if (ok) (if (tema.isLight) Color.parseColor("#15803D") else Color.parseColor("#00E676")) else Color.parseColor("#D97706"))
                setPadding(0, 3, 0, 3)
            })
        }

        body.addView(CopilotDesignSystem.createButton(
            context,
            "Revisar e Confirmar Permissões no Android",
            CopilotDesignSystem.Tone.PRIMARY,
            true,
            true
        ) {
            runCatching {
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}")
                )
                context.startActivity(intent)
            }
        })

        return collapsible("PERMISSÕES & ACESSOS DO SISTEMA", true, body)
    }
}
