/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Onboarding Humano & Wizard de Permissoes)
 * DESENVOLVEDOR & AUTOR: Henrique De Carvalho
 * CONTATO / WHATSAPP: +55 (21) 98315-8911
 * E-MAIL: rickjax123@gmail.com
 * PROPRIEDADE INTELECTUAL EXCLUSIVA - TODOS OS DIREITOS RESERVADOS
 * ============================================================================
 */
package com.seuprojeto.copilot

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

class OnboardingWizardActivity : AppCompatActivity() {

    private var stepIndex = 0
    private lateinit var container: LinearLayout
    private lateinit var progressRow: LinearLayout
    private var previewView: MascotAvatarView? = null

    private val totalPassos = 4

    private val corFundo = Color.parseColor("#070B14")
    private val corCard = Color.parseColor("#0F172A")
    private val corBorda = Color.parseColor("#1E293B")
    private val corPrimaria = Color.parseColor("#38BDF8")
    private val corTexto = Color.parseColor("#F1F5F9")
    private val corMuted = Color.parseColor("#94A3B8")

    private fun enableImmersiveFullscreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.show(WindowInsetsCompat.Type.statusBars())
        controller.hide(WindowInsetsCompat.Type.navigationBars())
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableImmersiveFullscreen()
        RealTimeSelfHealing.installGlobalCrashShield(this)
        CopilotSettings.init(this)

        val scroll = ScrollView(this).apply {
            setBackgroundColor(corFundo)
            isFillViewport = true
            clipToPadding = false
        }
        container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 60, 40, 72)
        }
        scroll.addView(container)
        setContentView(scroll)

        // Edge-to-edge: sem este inset o título ficava atrás da barra de status.
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(scroll) { v, insets ->
            val topo = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
            v.setPadding(0, topo, 0, 0)
            insets
        }

        renderHeader()
        renderStep(stepIndex)
    }

    // ================= HEADER / PROGRESSO =================
    private fun renderHeader() {
        val marca = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        marca.addView(TextView(this).apply {
            text = "●"
            textSize = 10f
            setTextColor(corPrimaria)
            setPadding(0, 0, 8, 0)
        })
        marca.addView(TextView(this).apply {
            text = "COPILOT ULTRA 3D"
            textSize = 13f
            letterSpacing = 0.12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(corPrimaria)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        marca.addView(TextView(this).apply {
            text = "2026"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(corMuted)
        })
        container.addView(marca)

        container.addView(TextView(this).apply {
            text = "Seu companheiro 3D\npara o dia a dia"
            textSize = 27f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(corTexto)
            setLineSpacing(0f, 1.05f)
            setPadding(0, 18, 0, 10)
        })

        container.addView(TextView(this).apply {
            text = "Ele vê a sua tela, conversa por voz e evolui junto com você."
            textSize = 13.5f
            setTextColor(corMuted)
            setLineSpacing(0f, 1.2f)
            setPadding(0, 0, 0, 22)
        })

        progressRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            weightSum = totalPassos.toFloat()
            setPadding(0, 0, 0, 26)
        }
        container.addView(progressRow)
        atualizarProgresso()
    }

    private fun atualizarProgresso() {
        progressRow.removeAllViews()
        for (i in 0 until totalPassos) {
            val ativo = i <= stepIndex
            progressRow.addView(View(this).apply {
                background = GradientDrawable().apply {
                    setColor(if (ativo) corPrimaria else Color.parseColor("#1E293B"))
                    cornerRadius = 999f
                }
                layoutParams = LinearLayout.LayoutParams(0, 6, 1f).apply {
                    setMargins(0, 0, if (i < totalPassos - 1) 8 else 0, 0)
                }
            })
        }
        container.addView(TextView(this).apply {
            id = 9001
            text = "Passo ${stepIndex + 1} de $totalPassos"
            textSize = 11f
            setTextColor(corMuted)
            setPadding(0, 10, 0, 22)
        })
    }

    private fun renderStep(step: Int) {
        stepIndex = step
        // Remove tudo depois do header (marca, título, subtítulo, progresso e rótulo)
        while (container.childCount > 5) {
            container.removeViewAt(container.childCount - 1)
        }
        // Atualiza barra + rótulo do passo
        progressRow.removeAllViews()
        for (i in 0 until totalPassos) {
            val ativo = i <= stepIndex
            progressRow.addView(View(this).apply {
                background = GradientDrawable().apply {
                    setColor(if (ativo) corPrimaria else Color.parseColor("#1E293B"))
                    cornerRadius = 999f
                }
                layoutParams = LinearLayout.LayoutParams(0, 6, 1f).apply {
                    setMargins(0, 0, if (i < totalPassos - 1) 8 else 0, 0)
                }
            })
        }
        (container.getChildAt(4) as? TextView)?.text = "Passo ${stepIndex + 1} de $totalPassos"

        when (step) {
            0 -> stepBoasVindas()
            1 -> stepTutorial()
            2 -> stepPermissoes()
            3 -> stepConcluir()
            else -> finish()
        }
    }

    /** Abre uma Intent de ajustes respeitando ROMs que bloqueiam telas específicas. */
    private fun abrirIntentComFallback(primaria: Intent, fallback: Intent? = null) {
        val abriu = runCatching { startActivity(primaria) }.isSuccess
        if (!abriu && fallback != null) {
            runCatching { startActivity(fallback) }
        }
    }

    // ========= Etapa 1: Boas-Vindas & Identidade =========
    private fun stepBoasVindas() {
        val hero = card(0)
        hero.addView(TextView(this).apply {
            text = "Oi! Eu sou o HC 👋"
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(corTexto)
        })

        val preview = runCatching { criarPreview() }.getOrNull()
        if (preview != null) {
            previewView = preview
            hero.addView(preview, LinearLayout.LayoutParams(dp(230), dp(200)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                setMargins(0, 6, 0, 6)
            })
            // O preview do onboarding e uma area normal do app (nao e overlay):
            // pode reagir ao toque sem precisar liberar a guarda de interceptacao.
            preview.setOnClickListener {
                preview.acenar(900L)
                preview.squashAndStretch()
                preview.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
            }
            hero.addView(TextView(this).apply {
                text = "Toque no HC: ele acena e reage."
                textSize = 12f
                setTextColor(corMuted)
                gravity = Gravity.CENTER
            })
        }

        hero.addView(TextView(this).apply {
            text = "Vou aprender seu jeito, cuidar da sua tela e te ajudar todos os dias."
            textSize = 13f
            setTextColor(corMuted)
            setLineSpacing(0f, 1.2f)
            setPadding(0, 0, 0, 6)
        })
        container.addView(hero)

        val beneficios = card(0)
        beneficios.addView(rotuloSecao("O QUE ELE FAZ POR VOCÊ"))
        addBeneficio(beneficios, "👀", "Vê e organiza", "Fecha anúncios, encontra atalhos e cuida da sua tela.")
        addBeneficio(beneficios, "🎙️", "Conversa com você", "Fala, ouve e responde por voz quando você chamar.")
        addBeneficio(beneficios, "📈", "Evolui todo dia", "Ganha XP, muda de fase da vida e fica mais inteligente.")
        container.addView(beneficios)

        val escolha = card(0)
        escolha.addView(rotuloSecao("ESCOLHA SEU MASCOTE"))
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            weightSum = 2f
            setPadding(0, 4, 0, 0)
        }
        row.addView(botaoGenero("♂️ Masculino", Color.parseColor("#1D4ED8"), GeneroMascote.MASCULINO),
            LinearLayout.LayoutParams(0, dp(104), 1f).apply { setMargins(0, 0, 6, 0) })
        row.addView(botaoGenero("♀️ Feminino", Color.parseColor("#BE185D"), GeneroMascote.FEMININO),
            LinearLayout.LayoutParams(0, dp(104), 1f).apply { setMargins(6, 0, 0, 0) })
        escolha.addView(row)

        escolha.addView(TextView(this).apply {
            text = "Dá para trocar quando quiser, sem perder nada do seu progresso."
            textSize = 11f
            setTextColor(corMuted)
            setPadding(0, 12, 0, 0)
        })
        container.addView(escolha)

        container.addView(botaoPrimario("COMEÇAR") { renderStep(1) })
    }

    private fun criarPreview(): MascotAvatarView {
        return MascotAvatarView(this).apply {
            runCatching { aplicarAparenciaSalva() }
            runCatching {
                armaEquipada = com.seuprojeto.copilot.ui.design.MascotWeaponsAndMovesFX.ArmaMascote.NENHUMA
            }
            // Preview interativo: diferente do overlay, nao intercepta toques de terceiros.
            isClickable = true
            isFocusable = true
        }
    }

    private fun botaoGenero(rotulo: String, cor: Int, genero: GeneroMascote): Button =
        Button(this).apply {
            val generoRpg = if (genero == GeneroMascote.FEMININO) MascotGender.FEMININE else MascotGender.MASCULINE
            val selecionado = runCatching { MascotRpgEngine.getSelectedGender(this@OnboardingWizardActivity) == generoRpg }.getOrDefault(false)
            isAllCaps = false
            text = if (selecionado) "✓ $rotulo" else rotulo
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            backgroundTintList = null
            stateListAnimator = null
            elevation = 0f
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(
                clarear(cor, 0.18f), cor
            )).apply {
                cornerRadius = dp(18).toFloat()
                setStroke(dp(if (selecionado) 2 else 1), if (selecionado) Color.parseColor("#FFFFFF") else clarear(cor, 0.4f))
            }
            setOnClickListener {
                com.seuprojeto.copilot.ui.design.GenderSystemReal.definirGeneroReal(
                    this@OnboardingWizardActivity, genero
                )
                runCatching { previewView?.acenar(900L) }
                renderStep(0)
            }
        }

    // ========= Etapa 2: Tutorial =========
    private fun stepTutorial() {
        container.addView(card(0).apply {
            addView(rotuloSecao("GESTOS BÁSICOS"))
            addView(TextView(this@OnboardingWizardActivity).apply {
                text = "Tudo acontece direto na tela, sem abrir menu."
                textSize = 12.5f
                setTextColor(corMuted)
                setPadding(0, 0, 0, 6)
            })
        })
        container.addView(gestoCard("👆", "1 toque", "O mascote reage com carinho e animação."))
        container.addView(gestoCard("✋", "Arrastar", "Mova o mascote e solte no canto para ele descansar ali."))
        container.addView(gestoCard("🎙️", "2 toques", "Abre o microfone — fale com o HC (só no seu toque)."))
        container.addView(gestoCard("🤏", "3 toques", "Acrobacia especial com frase de efeito."))
        container.addView(gestoCard("👀", "Toque no rosto espiando", "Traz o mascote inteiro de volta para a tela."))

        val dica = card(0).apply {
            addView(rotuloSecao("DICA DE AMIGO"))
            addView(TextView(this@OnboardingWizardActivity).apply {
                text = "Quanto mais você conversa com ele, mais ele aprende e mais bonito fica."
                textSize = 12.5f
                setTextColor(corTexto)
                setLineSpacing(0f, 1.2f)
            })
        }
        container.addView(dica)

        container.addView(botaoPrimario("PRÓXIMO: LIBERAR PODERES") { renderStep(2) })
    }

    // ========= Etapa 3: Checklist de Permissões =========
    private var checklistResumo: TextView? = null
    private val checklistStatus = mutableListOf<Pair<TextView, () -> Boolean>>()

    private fun stepPermissoes() {
        val intro = card(0).apply {
            addView(rotuloSecao("LIBERAR PODERES"))
            addView(TextView(this@OnboardingWizardActivity).apply {
                text = "Toque em cada item. Quando ficar verde (✓), o mascote consegue agir de verdade na sua tela."
                textSize = 12.5f
                setTextColor(corMuted)
                setLineSpacing(0f, 1.2f)
            })
        }
        checklistResumo = TextView(this).apply {
            textSize = 13.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#FCD34D"))
            setPadding(0, 12, 0, 0)
        }
        intro.addView(checklistResumo)
        container.addView(intro)

        checklistStatus.clear()

        val pkgUri = Uri.parse("package:$packageName")
        val appDetailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri)

        fun addRow(
            emoji: String,
            titulo: String,
            detalhe: String,
            rotuloAcao: String,
            status: () -> Boolean,
            onClick: () -> Unit
        ) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                setOnClickListener { onClick() }
                setPadding(dp(18), dp(16), dp(18), dp(16))
                background = GradientDrawable().apply {
                    setColor(corCard)
                    cornerRadius = dp(18).toFloat()
                    setStroke(dp(1), corBorda)
                }
                layoutParams = LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    setMargins(0, 0, 0, 10)
                }
            }
            row.addView(TextView(this).apply {
                text = emoji
                textSize = 20f
                setPadding(0, 0, dp(12), 0)
            })
            val info = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            info.addView(TextView(this).apply {
                text = titulo; textSize = 13f; setTextColor(corTexto); typeface = Typeface.DEFAULT_BOLD
            })
            info.addView(TextView(this).apply {
                text = detalhe; textSize = 10.5f; setTextColor(corMuted); setPadding(0, 3, 0, 0)
                setLineSpacing(0f, 1.15f)
            })
            info.addView(TextView(this).apply {
                text = "→ $rotuloAcao"; textSize = 10.5f; setTextColor(corPrimaria); setPadding(0, 6, 0, 0)
            })
            val statusTxt = TextView(this).apply {
                text = "…"; textSize = 20f; setPadding(dp(12), 0, 0, 0)
            }
            row.addView(info)
            row.addView(statusTxt)
            container.addView(row)
            checklistStatus.add(statusTxt to status)
        }

        addRow("🎙️", "Microfone & voz",
            "Para ouvir você, responder por voz e entender comandos.",
            "Permitir microfone",
            { ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED }
        ) { ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 100) }

        addRow("🔔", "Notificações",
            "Para avisar de alertas, sinais e emergências do mercado.",
            "Permitir notificações",
            {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                    ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                else androidx.core.app.NotificationManagerCompat.from(this).areNotificationsEnabled()
            }
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
            } else {
                abrirIntentComFallback(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
                    appDetailsIntent
                )
            }
        }

        addRow("🪟", "Flutuar sobre outros apps",
            "É o coração do Copilot: o mascote fica na tela com você.",
            "Permitir sobreposição",
            { Settings.canDrawOverlays(this) }
        ) {
            abrirIntentComFallback(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkgUri),
                appDetailsIntent
            )
        }

        addRow("👀", "Olhos & mãos (acessibilidade)",
            "Permite ver a tela, fechar anúncios e clicar por você.",
            "Abrir acessibilidade",
            {
                val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
                enabled?.contains(packageName) == true
            }
        ) { abrirIntentComFallback(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), Intent(Settings.ACTION_SETTINGS)) }

        addRow("🔋", "Energia 24/7",
            "Impede o Android de apagar o mascote quando a tela fica ociosa.",
            "Liberar bateria",
            {
                val pm = getSystemService(POWER_SERVICE) as PowerManager
                pm.isIgnoringBatteryOptimizations(packageName)
            }
        ) {
            abrirIntentComFallback(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkgUri),
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            )
        }

        atualizarChecklist()

        container.addView(botaoSecundario("VERIFICAR DE NOVO ↻") { atualizarChecklist() })
        container.addView(botaoPrimario("PRÓXIMO: CONCLUIR") { renderStep(3) })
    }

    private fun atualizarChecklist() {
        var ok = 0
        for ((txt, provider) in checklistStatus) {
            val ativado = try { provider() } catch (_: Exception) { false }
            txt.text = if (ativado) "✓" else "○"
            txt.setTextColor(if (ativado) Color.parseColor("#22C55E") else Color.parseColor("#F59E0B"))
            if (ativado) ok++
        }
        checklistResumo?.text = when (ok) {
            checklistStatus.size -> "✅ $ok de ${checklistStatus.size} prontos — tudo liberado!"
            0 -> "○ 0 de ${checklistStatus.size} ativos — toque nos itens acima"
            else -> "● $ok de ${checklistStatus.size} ativos — faltam ${checklistStatus.size - ok}"
        }
    }

    // ========= Etapa 4: Concluir =========
    private fun stepConcluir() {
        val hero = card(0)
        hero.gravity = Gravity.CENTER_HORIZONTAL
        hero.addView(TextView(this).apply {
            text = "✓"
            textSize = 44f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#22C55E"))
        })
        hero.addView(TextView(this).apply {
            text = "Tudo pronto!"
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(corTexto)
            gravity = Gravity.CENTER
            setPadding(0, 4, 0, 6)
        })
        hero.addView(TextView(this).apply {
            text = "Seu mascote já pode viver com você."
            textSize = 13f
            setTextColor(corMuted)
            gravity = Gravity.CENTER
        })
        container.addView(hero)

        val lista = card(0)
        lista.addView(rotuloSecao("O QUE JÁ ESTÁ PRONTO"))
        addBeneficio(lista, "🪟", "Mascote flutuante", "Ele aparece sobre qualquer app.")
        addBeneficio(lista, "🧠", "Memória e evolução", "Seu progresso fica salvo e continua crescendo.")
        addBeneficio(lista, "🛡️", "Proteção de tela", "Ele observa e ajuda sem atrapalhar.")
        container.addView(lista)

        container.addView(botaoPrimario("ENTRAR NO COPILOT") {
            getSharedPreferences("copilot_prefs", Context.MODE_PRIVATE)
                .edit().putBoolean("onboarding_completed", true).apply()
            if (Settings.canDrawOverlays(this)) {
                runCatching {
                    ContextCompat.startForegroundService(this, Intent(this, MascotOverlayService::class.java))
                }
            }
            startActivity(Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            })
            finish()
        })
    }

    // ========= Helpers Visuais =========
    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun clarear(cor: Int, f: Float): Int = Color.rgb(
        (Color.red(cor) + (255 - Color.red(cor)) * f).toInt().coerceIn(0, 255),
        (Color.green(cor) + (255 - Color.green(cor)) * f).toInt().coerceIn(0, 255),
        (Color.blue(cor) + (255 - Color.blue(cor)) * f).toInt().coerceIn(0, 255)
    )

    private fun card(espacoTopo: Int): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(16), dp(18), dp(16))
        background = GradientDrawable().apply {
            setColor(corCard)
            cornerRadius = dp(22).toFloat()
            setStroke(dp(1), corBorda)
        }
        layoutParams = LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            setMargins(0, espacoTopo, 0, dp(12))
        }
    }

    private fun rotuloSecao(texto: String): TextView = TextView(this).apply {
        text = texto
        textSize = 11f
        letterSpacing = 0.08f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(corPrimaria)
        setPadding(0, 0, 0, dp(10))
    }

    private fun addBeneficio(card: LinearLayout, emoji: String, titulo: String, detalhe: String) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, dp(6))
        }
        row.addView(TextView(this).apply {
            text = emoji
            textSize = 18f
            setPadding(0, 0, dp(12), 0)
        })
        val info = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        info.addView(TextView(this).apply {
            text = titulo; textSize = 13f; setTextColor(corTexto); typeface = Typeface.DEFAULT_BOLD
        })
        info.addView(TextView(this).apply {
            text = detalhe; textSize = 11f; setTextColor(corMuted); setPadding(0, 2, 0, 0)
            setLineSpacing(0f, 1.15f)
        })
        row.addView(info)
        card.addView(row)
    }

    private fun gestoCard(emoji: String, gesto: String, desc: String): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(14))
            background = GradientDrawable().apply {
                setColor(corCard)
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), corBorda)
            }
            layoutParams = LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, 0, 0, dp(10))
            }
        }
        card.addView(TextView(this).apply {
            text = emoji
            textSize = 20f
            setPadding(0, 0, dp(12), 0)
        })
        val info = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        info.addView(TextView(this).apply {
            text = gesto; textSize = 13f; setTextColor(corTexto); typeface = Typeface.DEFAULT_BOLD
        })
        info.addView(TextView(this).apply {
            text = desc; textSize = 11.5f; setTextColor(corMuted); setPadding(0, 2, 0, 0)
            setLineSpacing(0f, 1.15f)
        })
        card.addView(info)
        return card
    }

    private fun botaoPrimario(label: String, onClick: () -> Unit): Button = Button(this).apply {
        isAllCaps = false
        text = label
        textSize = 14f
        typeface = Typeface.DEFAULT_BOLD
        letterSpacing = 0.04f
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        backgroundTintList = null
        stateListAnimator = null
        elevation = 0f
        background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(
            Color.parseColor("#0EA5E9"), Color.parseColor("#2563EB")
        )).apply {
            cornerRadius = dp(18).toFloat()
        }
        layoutParams = LinearLayout.LayoutParams(-1, dp(56)).apply {
            setMargins(0, dp(6), 0, dp(8))
        }
        setOnClickListener { onClick() }
    }

    private fun botaoSecundario(label: String, onClick: () -> Unit): Button = Button(this).apply {
        isAllCaps = false
        text = label
        textSize = 13f
        setTextColor(corTexto)
        gravity = Gravity.CENTER
        backgroundTintList = null
        stateListAnimator = null
        elevation = 0f
        background = GradientDrawable().apply {
            setColor(Color.parseColor("#1E293B"))
            cornerRadius = dp(18).toFloat()
            setStroke(dp(1), Color.parseColor("#334155"))
        }
        layoutParams = LinearLayout.LayoutParams(-1, dp(50)).apply {
            setMargins(0, dp(6), 0, dp(6))
        }
        setOnClickListener { onClick() }
    }

    override fun onResume() {
        super.onResume()
        if (stepIndex == 2) {
            atualizarChecklist()
        }
    }

    override fun onDestroy() {
        previewView = null
        super.onDestroy()
    }
}
