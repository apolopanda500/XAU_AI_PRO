package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket

object TermuxStyleExtraKeysAndShell {

    private fun dp(context: Context, v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    fun criarBarraTeclasExtrasTermux(
        context: Context,
        campoInput: EditText,
        onCancelarOuEsc: () -> Unit
    ): HorizontalScrollView {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val scroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, dp(context, 4), 0, dp(context, 4))
        }

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val teclas = listOf(
            "ESC", "TAB", "/", "-", "|", "&&", "~", "↑", "↓", "HOME", "END"
        )

        for (tecla in teclas) {
            val btn = TextView(context).apply {
                text = tecla
                textSize = 10.5f
                gravity = Gravity.CENTER
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                setTextColor(
                    when (tecla) {
                        "ESC" -> Color.parseColor("#FF5252")
                        "↑", "↓", "HOME", "END" -> Color.parseColor("#00E5FF")
                        else -> tema.textPrimary()
                    }
                )
                setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 6))
                background = GradientDrawable().apply {
                    cornerRadius = dp(context, 5).toFloat()
                    setColor(tema.bgInput())
                    setStroke(1, tema.borderCard())
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, dp(context, 4), 0) }

                setOnClickListener {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    when (tecla) {
                        "ESC" -> {
                            campoInput.setText("")
                            onCancelarOuEsc()
                        }
                        "TAB" -> inserirNoCursor(campoInput, "    ")
                        "↑" -> {
                            TerminalSuperPowerAddon.obterComandoAnterior()?.let { ant ->
                                campoInput.setText(ant)
                                campoInput.setSelection(ant.length)
                            }
                        }
                        "↓" -> {
                            val prox = TerminalSuperPowerAddon.obterComandoProximo()
                            campoInput.setText(prox)
                            campoInput.setSelection(prox.length)
                        }
                        "HOME" -> campoInput.setSelection(0)
                        "END" -> campoInput.setSelection(campoInput.text.length)
                        else -> inserirNoCursor(campoInput, tecla)
                    }
                }
            }
            row.addView(btn)
        }

        scroll.addView(row)
        return scroll
    }

    private fun inserirNoCursor(editText: EditText, texto: String) {
        val inicio = editText.selectionStart.coerceAtLeast(0)
        val fim = editText.selectionEnd.coerceAtLeast(0)
        editText.text.replace(minOf(inicio, fim), maxOf(inicio, fim), texto)
    }

    /** Sandbox: resolve caminho relativo apenas dentro do workspace (bloqueia ../ e absolutos). */
    private fun resolverSeguroNoWorkspace(ws: File, alvoRel: String): File? {
        val limpo = alvoRel.trim().trim('"', '\'')
        if (limpo.isEmpty()) return null
        val candidato = File(ws, limpo)
        val wsCanon = ws.canonicalPath
        val candCanon = runCatching { candidato.canonicalPath }.getOrNull() ?: return null
        return if (candCanon.startsWith(wsCanon + File.separator)) candidato else null
    }

    suspend fun executarComandoShellEstiloTermux(context: Context, linhaRaw: String): String? = withContext(Dispatchers.IO) {
        val cmd = linhaRaw.trim()
        val low = cmd.lowercase()
        val ws = File(context.filesDir, "copilot_workspace").apply { mkdirs() }

        return@withContext when {
            low == "pwd" -> ws.absolutePath
            low == "whoami" -> "copilot@android-shell"
            low == "uname -a" || low == "uname" ->
                "Linux ${android.os.Build.HARDWARE} ${System.getProperty("os.version")} ${android.os.Build.SUPPORTED_ABIS.firstOrNull() ?: "aarch64"} Android"

            low == "ls" || low == "ls -la" || low == "ls -l" -> {
                val itens = ws.listFiles()?.sortedBy { it.name } ?: emptyList()
                if (itens.isEmpty()) "(diretorio vazio)"
                else itens.joinToString("\n") { f ->
                    val tipo = if (f.isDirectory) "drwxr-xr-x" else "-rw-r--r--"
                    val tam = if (f.isDirectory) "<DIR>" else "${f.length()}B"
                    "$tipo  ${tam.padStart(8)}  ${f.name}"
                }
            }

            low.startsWith("cat ") -> {
                val alvo = cmd.substringAfter(" ").trim()
                val arq = resolverSeguroNoWorkspace(ws, alvo)
                    ?: return@withContext "cat: $alvo: Acesso negado fora do workspace"
                if (arq.exists() && arq.isFile) arq.readText(Charsets.UTF_8).take(10_000)
                else "cat: $alvo: Arquivo ou diretorio inexistente"
            }

            low.startsWith("wc ") -> {
                val alvo = cmd.substringAfterLast(" ").trim()
                val arq = resolverSeguroNoWorkspace(ws, alvo)
                    ?: return@withContext "wc: $alvo: Acesso negado fora do workspace"
                if (arq.exists() && arq.isFile) {
                    val txt = arq.readText(Charsets.UTF_8)
                    val linhas = txt.lines().size
                    val palavras = txt.split(Regex("\\s+")).count { it.isNotBlank() }
                    val bytes = arq.length()
                    "  $linhas  $palavras  $bytes  ${arq.name}"
                } else "wc: $alvo: Arquivo nao encontrado"
            }

            low.startsWith("grep ") -> {
                val partes = cmd.removePrefix("grep ").trim().split(Regex("\\s+"), limit = 2)
                val termo = partes.getOrElse(0) { "" }.trim('"', '\'')
                if (termo.isEmpty()) return@withContext "Uso: grep <termo> [arquivo]"
                val matches = mutableListOf<String>()
                ws.walkTopDown().filter { it.isFile }.forEach { f ->
                    try {
                        f.readLines(Charsets.UTF_8).forEachIndexed { idx, linha ->
                            if (linha.contains(termo, ignoreCase = true) && matches.size < 40) {
                                matches.add("${f.name}:${idx + 1}: ${linha.trim()}")
                            }
                        }
                    } catch (_: Exception) {}
                }
                if (matches.isEmpty()) "grep: nenhuma ocorrencia para '$termo' no workspace."
                else matches.joinToString("\n")
            }

            low.startsWith("/ssh ") || low.startsWith("ssh ") -> {
                val hostPort = cmd.substringAfter(" ").substringAfter("@").trim()
                val host = hostPort.substringBefore(":")
                val port = hostPort.substringAfter(":", "22").toIntOrNull() ?: 22
                if (host.isEmpty()) return@withContext "Uso: /ssh usuario@host:22 (verifica conectividade SSH real)"
                try {
                    val sock = Socket()
                    sock.connect(InetSocketAddress(host, port), 5_000)
                    sock.close()
                    "SSH Reachable: porta $port aberta em $host (pronto para sessao autorizada)."
                } catch (e: Exception) {
                    "SSH Unreachable ($host:$port): ${e.message}"
                }
            }

            else -> null
        }
    }
}
