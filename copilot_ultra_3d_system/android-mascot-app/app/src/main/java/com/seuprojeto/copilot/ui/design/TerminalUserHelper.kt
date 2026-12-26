package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView

data class AtalhoTerminalUsuario(
    val rotuloCurto: String,
    val comandoReal: String,
    val preencheSemEnviar: Boolean = false
)

object TerminalUserHelper {

    val ATALHOS_INTELIGENTES = listOf(
        AtalhoTerminalUsuario("❓ Ajuda", "/help", false),
        AtalhoTerminalUsuario("📈 Mercado", "analise mercado", false),
        AtalhoTerminalUsuario("🌤️ Clima", "clima agora", false),
        AtalhoTerminalUsuario("💻 Código", "Crie um script Python ", true),
        AtalhoTerminalUsuario("🤖 Modelos", "/models", false),
        AtalhoTerminalUsuario("↩️ Desfazer", "/undo", false),
        AtalhoTerminalUsuario("🎨 Tema", "/theme", false),
        AtalhoTerminalUsuario("🔋 Sistema", "/sys", false),
        AtalhoTerminalUsuario("🧵 Processos", "/ps", false),
        AtalhoTerminalUsuario("🪟 Janela", "/window", false),
        AtalhoTerminalUsuario("💾 Sessões", "/sessions", false),
        AtalhoTerminalUsuario("🚀 Projeto", "/projeto ", true)
    )

    fun gerarBoasVindasInterativa(apelidoUsuario: String): String {
        return "🚀 Terminal pronto, $apelidoUsuario!\n" +
            "• \"analise mercado\" → lê o ativo em foco e monta contexto no gráfico\n" +
            "• \"clima agora\" → consulta clima real\n" +
            "• \"crie arquivo app.py\" → gera código/arquivo\n" +
            "• \"/help\" → lista comandos e exemplos"
    }

    fun gerarGuiaComandosRapido(): String {
        val basico = buildString {
            appendLine("📘 Guia rápido do Terminal")
            appendLine("Comandos: /help · /models · /mcp · /rules · /undo · /compact")
            appendLine("Sistema: /sys · /battery · /ps · /kill <pid|all> · /stop")
            appendLine("Sessões: /session save|load <nome> · /sessions · /window")
            appendLine("Arquivos/código: /push <caminho> \"msg\" · /clone usuario/repo · /build-apk")
            appendLine("Gráfico: /script ema 21 · /setup · /theme")
            appendLine("Mídia/texto: /audio texto · /fixtext texto")
        }.trim()
        val facil = try {
            com.seuprojeto.copilot.automation.engine.UniversalEasyCommandAssistant.gerarCartaoBoasVindasFacil()
        } catch (_: Exception) { "" }
        val extra = if (facil.isBlank()) "" else "\n\n$facil"
        return basico + extra + "\n\nDica: descreva o objetivo com contexto (ativo, arquivo, ação)."
    }

    fun criarBarraAtalhosUsuario(
        context: Context,
        onPreencherCampo: (texto: String) -> Unit,
        onExecutarDireto: (comando: String) -> Unit
    ): HorizontalScrollView {
        val scroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, 4, 0, 6)
        }
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        ATALHOS_INTELIGENTES.forEach { atalho ->
            val chip = TextView(context).apply {
                text = atalho.rotuloCurto
                contentDescription = "terminal_atalho_" + atalho.comandoReal.replace(Regex("[^a-zA-Z0-9]"), "_").take(36)
                importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_YES
                textSize = 11f
                maxLines = 1
                setTypeface(null, Typeface.BOLD)
                AppGlobalThemeEngine.estilizarBotaoPadrao(
                    context,
                    this,
                    AppGlobalThemeEngine.EstiloBotaoApp.SECUNDARIO
                )
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, 10, 0) }
                setOnClickListener {
                    if (atalho.preencheSemEnviar) onPreencherCampo(atalho.comandoReal)
                    else onExecutarDireto(atalho.comandoReal)
                }
            }
            row.addView(chip)
        }
        scroll.addView(row)
        return scroll
    }

    fun sugestaoParaComandoDesconhecido(cmd: String): String? {
        val c = cmd.trim().lowercase()
        if (!c.startsWith("/")) return null
        val known = listOf(
            "/help", "/models", "/mcp", "/rules", "/undo", "/compact", "/push", "/theme", "/sys", "/battery",
            "/script", "/setup", "/backup", "/stop", "/time", "/save", "/load", "/clean", "/ps", "/kill",
            "/window", "/session", "/sessions", "/clone", "/build-apk", "/audio", "/fixtext", "/zip", "/tree", "/open", "/map",
            "/projeto", "/projetos", "/editar", "/codigo", "/ver", "/git", "/deploy", "/preview", "/swarm",
            "/hash", "/base64", "/json", "/run", "/ssh"
        )
        if (known.any { c == it || c.startsWith("$it ") }) return null
        val token = c.substringBefore(' ')
        val sugestao = known.minByOrNull { levenshtein(token, it) }
        val dist = sugestao?.let { levenshtein(token, it) } ?: Int.MAX_VALUE
        return if (sugestao != null && dist <= 3) {
            "Comando não reconhecido: `$token`. Você quis dizer `$sugestao`? Use `/help` para ver comandos válidos."
        } else {
            "Comando não reconhecido: `$token`. Use `/help` para ver comandos válidos ou escreva em linguagem natural o que você quer fazer."
        }
    }

    private fun levenshtein(a: String, b: String): Int {
        val dp = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) dp[i][0] = i
        for (j in 0..b.length) dp[0][j] = j
        for (i in 1..a.length) for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            dp[i][j] = minOf(dp[i - 1][j] + 1, dp[i][j - 1] + 1, dp[i - 1][j - 1] + cost)
        }
        return dp[a.length][b.length]
    }
}
