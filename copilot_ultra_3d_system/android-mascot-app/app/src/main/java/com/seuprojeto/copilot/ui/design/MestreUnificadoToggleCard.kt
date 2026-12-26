package com.seuprojeto.copilot.ui.design

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.Build
import android.os.CountDownTimer
import android.os.StatFs
import android.provider.Settings
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import com.seuprojeto.copilot.CopilotAccessibilityService
import com.seuprojeto.copilot.MascotOverlayService
import com.seuprojeto.copilot.automation.engine.*
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import java.io.File
import java.util.Locale

object MestreUnificadoToggleCard {

    private var lanternaLigada = false
    private var timerAtivo: CountDownTimer? = null

    private fun dp(context: Context, v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    fun aplicarModoCompletoUnificado(context: Context, ativarTudo: Boolean) {
        val appCtx = context.applicationContext
        val sp = appCtx.getSharedPreferences("copilot_prefs", Context.MODE_PRIVATE)
        sp.edit()
            .putBoolean("modo_mestre_unificado_ativo", ativarTudo)
            .putBoolean("acoes_automaticas_tela", ativarTudo)
            .putBoolean("auto_resume_opencode_ativo", ativarTudo)
            .putBoolean("skills_esportes_web_ativos", ativarTudo)
            .putBoolean("monitoramento_continuo_ativo", ativarTudo)
            .apply()

        if (ativarTudo) {
            if (Settings.canDrawOverlays(appCtx)) {
                try {
                    androidx.core.content.ContextCompat.startForegroundService(appCtx, Intent(appCtx, MascotOverlayService::class.java))
                } catch (_: Exception) {}
            }
            RealtimeNotificationCommandCenter.atualizarNotificacaoAgora(context)
            CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Modo Completo Ligado", "Todos os modos unificados ativos.")
        } else {
            CopilotMasterStopController.pararCopilotCompletamente(context)
        }
    }

    /**
     * Aba Ajustes 10/10 estilo Shortcutter Quick Settings:
     * 1. Interruptor Único Mestre + Permissão Android
     * 2. Perfis de Uso (Trabalho | Casa | Foco)
     * 3. Grade de Blocos Rápidos 3x3
     * 4. Provedores/Workspace + Cofre da Conta
     */
    fun criarCartaoUnificadoAjustes(
        context: Context,
        onExportarBackup: () -> Unit,
        onRestaurarBackup: () -> Unit,
        onAbrirPrivacidade: () -> Unit,
        onExibirMensagem: (String) -> Unit = {},
        onTemaAlterado: ((TemaGlobalApp) -> Unit)? = null
    ): LinearLayout {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 10), dp(context, 8), dp(context, 10), dp(context, 18))
        }

        root.addView(criarCardSeletorTemaGlobal(context) { novoTema ->
            onTemaAlterado?.invoke(novoTema)
        })

        val sp = context.getSharedPreferences("copilot_prefs", Context.MODE_PRIVATE)
        val tudoAtivo = sp.getBoolean("modo_mestre_unificado_ativo", true)
        val overlayOk = Settings.canDrawOverlays(context)
        val accOk = CopilotAccessibilityService.instance != null

        // 1. INTERRUPTOR ÚNICO MESTRE
        val cardMestre = criarCardBase(context, destaqueCiano = true)
        val rowSwitch = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val colTextos = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
        colTextos.addView(TextView(context).apply { text = "MODO COMPLETO UNIFICADO"; textSize = 13.5f; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setTextColor(Color.WHITE) })

        fun gerarResumoStatus(ativo: Boolean): String = if (ativo) {
            "Ativo: IA, Voz, Auto-Resume, Skills, Esportes, Web.\n" +
                "Sobreposição: ${if (overlayOk) "Liberada" else "Pendente"} · Acessibilidade: ${if (accOk) "Conectada" else "Opcional"}"
        } else "Sistema pausado. Ative o interruptor para ligar todos os modos."

        val txtSubStatus = TextView(context).apply {
            text = gerarResumoStatus(tudoAtivo); textSize = 11f
            setTextColor(if (tudoAtivo) Color.parseColor("#00E676") else Color.parseColor("#94A3B8"))
            setPadding(0, dp(context, 4), dp(context, 8), 0)
        }
        colTextos.addView(txtSubStatus)

        val switchMestre = Switch(context).apply {
            isChecked = tudoAtivo
            aplicarTintSwitch(this, tudoAtivo)
            setOnCheckedChangeListener { _, isChecked ->
                aplicarTintSwitch(this, isChecked)
                aplicarModoCompletoUnificado(context, isChecked)
                txtSubStatus.text = gerarResumoStatus(isChecked)
                txtSubStatus.setTextColor(if (isChecked) Color.parseColor("#00E676") else Color.parseColor("#94A3B8"))
            }
        }
        rowSwitch.addView(colTextos); rowSwitch.addView(switchMestre); cardMestre.addView(rowSwitch)

        if (!overlayOk || !accOk) {
            cardMestre.addView(TextView(context).apply {
                text = if (!overlayOk) "Liberar Sobreposição de Tela no Android" else "Ativar Acessibilidade para Controle Total"
                textSize = 11.5f; gravity = Gravity.CENTER; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(Color.parseColor("#04101C"))
                setPadding(dp(context, 10), dp(context, 9), dp(context, 10), dp(context, 9))
                background = GradientDrawable().apply { cornerRadius = dp(context, 8).toFloat(); setColor(Color.parseColor("#00E5FF")) }
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, dp(context, 10), 0, 0) }
                setOnClickListener {
                    val intent = if (!overlayOk) Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")) else Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    try { context.startActivity(intent) } catch (_: Exception) {}
                }
            })
        }
        root.addView(cardMestre)

        // 3. GRADE DE BLOCOS RÁPIDOS 3x3
        val cardTiles = criarCardBase(context, destaqueCiano = false)
        cardTiles.addView(TextView(context).apply { text = "BLOCOS RÁPIDOS & FERRAMENTAS DO SISTEMA"; textSize = 11.5f; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setTextColor(Color.WHITE); setPadding(0, 0, 0, dp(context, 8)) })
        val blocos = listOf(
            Triple("Lanterna", "#FFD600") { alternarLanternaReal(context, onExibirMensagem) },
            Triple("Calculadora", "#00E5FF") { abrirCalculadoraRapida(context) },
            Triple("Timer 1m", "#C084FC") { iniciarTimerRapido(context, onExibirMensagem) },
            Triple("Print Tela", "#00E676") {
                val act = context as? Activity
                val res = if (act != null) CreativeMediaAndRepoForge.capturarPrintTelaAtual(act) else "Print disponível na janela principal."
                onExibirMensagem(res)
            },
            Triple("Limpar RAM", "#FF9100") { onExibirMensagem(TerminalLinksAndProjectRunner.limparSistemaReal(context)) },
            Triple("Wi-Fi / Rede", "#38BDF8") {
                val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY) else Intent(Settings.ACTION_WIFI_SETTINGS)
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try { context.startActivity(intent) } catch (_: Exception) {}
            },
            Triple("Bluetooth", "#38BDF8") { try { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {} },
            Triple("Tela & Brilho", "#CBD5E1") { try { context.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {} },
            Triple("Apps & Bateria", "#CBD5E1") { try { context.startActivity(Intent(Settings.ACTION_APPLICATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {} }
        )
        for (r in 0 until 3) {
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, dp(context, 6)) }
            for (c in 0 until 3) {
                val (nomeTile, corHex, acaoTile) = blocos[r * 3 + c]
                row.addView(TextView(context).apply {
                    text = nomeTile; textSize = 9.5f; gravity = Gravity.CENTER; maxLines = 1; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                    setTextColor(Color.parseColor(corHex)); minimumHeight = dp(context, 42)
                    setPadding(dp(context, 4), dp(context, 8), dp(context, 4), dp(context, 8))
                    background = GradientDrawable().apply { cornerRadius = dp(context, 8).toFloat(); setColor(Color.argb(170,10,16,29)); setStroke(1, Color.parseColor("#1E3254")) }
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(3, 0, 3, 0) }
                    setOnClickListener { acaoTile() }
                })
            }
            cardTiles.addView(row)
        }
        root.addView(cardTiles)

        // 4. PROVEDORES, WORKSPACE & COFRE
        val cardInfra = criarCardBase(context, destaqueCiano = false)
        val spModels = context.getSharedPreferences("copilot_free_models_2026", Context.MODE_PRIVATE)
        val modeloAtivo = spModels.getString("modelo_ativo_nome", "Pollinations Coder (Zero-Key)") ?: "Zero-Key"
        val chavesSalvasCount = spModels.all.count { it.key.startsWith("key_") && !it.value.toString().isNullOrBlank() }
        val wsDir = File(context.filesDir, "copilot_workspace").apply { mkdirs() }
        val qtdArquivos = wsDir.walkTopDown().count { it.isFile && !it.path.contains(".lixeira") }
        val stat = StatFs(context.filesDir.path)
        val livreGb = String.format(Locale.US, "%.1f", (stat.availableBlocksLong * stat.blockSizeLong) / (1024.0 * 1024.0 * 1024.0))
        val linhasInfo = listOf(
            Triple("Motor IA Ativo", modeloAtivo, Color.parseColor("#00E676")),
            Triple("Chaves BYOK", if (chavesSalvasCount > 0) "$chavesSalvasCount provedor(es) conectado(s)" else "Modo Zero-Key", Color.parseColor("#38BDF8")),
            Triple("Workspace Real", "$qtdArquivos arquivo(s) · ${livreGb} GB livres", Color.parseColor("#E2E8F0"))
        )
        linhasInfo.forEachIndexed { idx, (k, v, cor) ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(context, 32)
                setPadding(dp(context, 8), dp(context, 4), dp(context, 8), dp(context, 4))
                background = GradientDrawable().apply { setColor(if (idx % 2 == 0) Color.parseColor("#0A101D") else Color.parseColor("#0E1628")); setStroke(1, Color.parseColor("#1E3254")) }
            }
            row.addView(TextView(context).apply { text = k; textSize = 10.5f; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setTextColor(Color.parseColor("#94A3B8")); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.85f) })
            val tvVal = TextView(context).apply { text = v; textSize = 10.5f; gravity = Gravity.END; typeface = Typeface.MONOSPACE; setTextColor(cor); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.45f) }
            row.addView(tvVal)
            if (k == "Workspace Real") {
                runCatching { com.seuprojeto.copilot.automation.engine.RealtimeLivePulseClockEngine.registrarAjustesWorkspaceAoVivo(tvVal) }
            }
            cardInfra.addView(row)
        }
        root.addView(cardInfra)

        val rowConta = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        fun criarBotaoCompacto(rotulo: String, corTxt: Int, onClick: () -> Unit): TextView = TextView(context).apply {
            text = rotulo; textSize = 11f; gravity = Gravity.CENTER; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setTextColor(corTxt)
            setPadding(dp(context, 6), dp(context, 9), dp(context, 6), dp(context, 9))
            background = GradientDrawable().apply { cornerRadius = dp(context, 8).toFloat(); setColor(Color.argb(185,12,19,36)); setStroke(dp(context, 2), Color.parseColor("#1E3254")) }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(3, 0, 3, 0) }
            setOnClickListener { onClick() }
        }
        rowConta.addView(criarBotaoCompacto("Salvar Conta", Color.parseColor("#00E676"), onExportarBackup))
        rowConta.addView(criarBotaoCompacto("Restaurar", Color.parseColor("#38BDF8"), onRestaurarBackup))
        rowConta.addView(criarBotaoCompacto("Privacidade", Color.parseColor("#CBD5E1"), onAbrirPrivacidade))
        root.addView(rowConta)

        return root
    }

    private fun criarCardSeletorTemaGlobal(
        context: Context,
        onTemaAlterado: (TemaGlobalApp) -> Unit
    ): LinearLayout {
        val temaAtual = AppGlobalThemeEngine.obterTemaAtual(context)
        val density = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(temaAtual.bgCard())
                setStroke(dp(2), temaAtual.accent())
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, dp(10)) }
        }

        card.addView(TextView(context).apply {
            text = "TEMA GLOBAL DO APLICATIVO (TODAS AS ABAS)"
            textSize = 11.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(temaAtual.textPrimary())
            setPadding(0, 0, 0, dp(4))
        })

        val txtSub = TextView(context).apply {
            text = "Ativo: ${temaAtual.nomeExibicao} - Aplicado em Núcleo, Arena, Terminal, Mercado e Ajustes"
            textSize = 10f
            setTextColor(temaAtual.textSecondary())
            setPadding(0, 0, 0, dp(8))
        }
        card.addView(txtSub)

        val rowTemas1 = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val rowTemas2 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, dp(4), 0, 0)
            }
        }
        val btns = mutableListOf<Pair<TemaGlobalApp, TextView>>()

        fun pintarBotoes(selecionado: TemaGlobalApp) {
            btns.forEach { (t, tv) ->
                val ativo = (t == selecionado)
                tv.setTextColor(
                    when {
                        ativo -> if (selecionado.isLight || t.isLight) Color.WHITE else Color.parseColor("#04101C")
                        else -> selecionado.textPrimary()
                    }
                )
                tv.background = GradientDrawable().apply {
                    cornerRadius = dp(8).toFloat()
                    setColor(if (ativo) t.accent() else selecionado.bgInput())
                    setStroke(if (ativo) 2 else 1, if (ativo) t.accentAlt() else selecionado.borderCard())
                }
            }
        }

        TemaGlobalApp.entries.forEachIndexed { index, t ->
            val btn = TextView(context).apply {
                text = t.nomeExibicao
                textSize = 9.5f
                maxLines = 1
                gravity = Gravity.CENTER
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setPadding(dp(4), dp(8), dp(4), dp(8))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(2, 0, 2, 0)
                }
                setOnClickListener {
                    if (AppGlobalThemeEngine.obterTemaAtual(context) == t) return@setOnClickListener
                    AppGlobalThemeEngine.salvarTemaAtual(context, t)
                    txtSub.text = "Ativo: ${t.nomeExibicao} - Aplicado em Núcleo, Arena, Terminal, Mercado e Ajustes"
                    pintarBotoes(t)
                    onTemaAlterado(t)
                }
            }
            btns.add(t to btn)
            if (index < 3) rowTemas1.addView(btn) else rowTemas2.addView(btn)
        }
        pintarBotoes(temaAtual)
        card.addView(rowTemas1)
        card.addView(rowTemas2)

        return card
    }

    private fun alternarLanternaReal(context: Context, onFeedback: (String) -> Unit) {
        try {
            val camMgr = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val camId = camMgr.cameraIdList.firstOrNull() ?: return
            lanternaLigada = !lanternaLigada
            camMgr.setTorchMode(camId, lanternaLigada)
            onFeedback(if (lanternaLigada) "Lanterna LED ligada." else "Lanterna LED desligada.")
        } catch (e: Exception) {
            onFeedback("Lanterna indisponível neste dispositivo: ${e.message}")
        }
    }

    private fun abrirCalculadoraRapida(context: Context) {
        val input = EditText(context).apply { hint = "Ex: (1250 * 0.15) + 42"; setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10)) }
        AlertDialog.Builder(context)
            .setTitle("Calculadora Rápida")
            .setView(input)
            .setPositiveButton("Calcular") { _, _ ->
                val expr = input.text.toString().trim()
                val res = calcularExpressaoMatematica(expr)
                AlertDialog.Builder(context).setTitle("Resultado").setMessage(res).setPositiveButton("OK", null).show()
            }
            .setNegativeButton("Fechar", null)
            .show()
    }

    private fun iniciarTimerRapido(context: Context, onFeedback: (String) -> Unit) {
        timerAtivo?.cancel()
        onFeedback("Timer de 1 minuto iniciado.")
        timerAtivo = object : CountDownTimer(60_000L, 15_000L) {
            override fun onTick(millisUntilFinished: Long) {
                val seg = millisUntilFinished / 1000L
                RealtimeNotificationCommandCenter.atualizarProgressoEmTempoReal(
                    context,
                    "Timer Rápido · ${seg}s restantes",
                    "Contagem regressiva ativa",
                    (((60 - seg) * 100) / 60).toInt()
                )
            }
            override fun onFinish() {
                RealtimeNotificationCommandCenter.atualizarProgressoEmTempoReal(context, "Timer Concluído", "1 minuto finalizado!", 100)
                onFeedback("Timer de 1 minuto finalizado!")
            }
        }.start()
    }

    private fun calcularExpressaoMatematica(expr: String): String {
        val s = expr.replace(" ", "").replace(",", ".")
        if (s.isBlank()) return "Expressão vazia"
        return try {
            val result = SimpleMathParser(s).parse()
            if (result.isNaN() || result.isInfinite()) "Resultado inválido" else String.format(Locale.US, "%.8f", result).trimEnd('0').trimEnd('.')
        } catch (_: Exception) {
            "Expressão inválida"
        }
    }

    private class SimpleMathParser(private val input: String) {
        private var pos = 0
        fun parse(): Double { val v = parseExpr(); if (pos < input.length) error("Unexpected"); return v }
        private fun parseExpr(): Double { var v = parseTerm(); while (pos < input.length) { when (input[pos]) { '+' -> { pos++; v += parseTerm() }; '-' -> { pos++; v -= parseTerm() }; else -> break } }; return v }
        private fun parseTerm(): Double { var v = parseFactor(); while (pos < input.length) { when (input[pos]) { '*' -> { pos++; v *= parseFactor() }; '/' -> { pos++; val d = parseFactor(); if (d == 0.0) error("Div0"); v /= d }; '%' -> { pos++; val d = parseFactor(); if (d == 0.0) error("Div0"); v %= d }; else -> break } }; return v }
        private fun parseFactor(): Double {
            if (pos < input.length && input[pos] == '+') { pos++; return parseFactor() }
            if (pos < input.length && input[pos] == '-') { pos++; return -parseFactor() }
            if (pos < input.length && input[pos] == '(') { pos++; val v = parseExpr(); if (pos >= input.length || input[pos] != ')') error(")"); pos++; return v }
            val start = pos
            while (pos < input.length && (input[pos].isDigit() || input[pos] == '.')) pos++
            if (start == pos) error("num")
            return input.substring(start, pos).toDouble()
        }
    }

    private fun aplicarTintSwitch(sw: Switch, ligado: Boolean) {
        val corThumb = if (ligado) Color.parseColor("#00E5FF") else Color.parseColor("#64748B")
        val corTrack = if (ligado) Color.argb(115, 0, 229, 255) else Color.parseColor("#1E293B")
        sw.thumbTintList = ColorStateList.valueOf(corThumb)
        sw.trackTintList = ColorStateList.valueOf(corTrack)
    }

    private fun criarCardBase(context: Context, destaqueCiano: Boolean): LinearLayout {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 12).toFloat()
                setColor(tema.bgCard())
                setStroke(dp(context, 2), if (destaqueCiano) tema.accent() else tema.borderCard())
            }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, 0, dp(context, 8)) }
        }
    }
}
