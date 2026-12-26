package com.seuprojeto.copilot.ui.design

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Hub inspirado em clientes SSH modernos (hosts/snippets/histórico), implementado de forma local e segura.
 * Não armazena senhas em texto claro; apenas metadados de conexão e snippets.
 */
object TermiusInspiredTerminalHub {

    private const val PREFS = "copilot_termius_hub_v1"
    private const val KEY_HOSTS = "hosts_json"
    private const val KEY_SNIPPETS = "snippets_json"

    private fun dp(context: Context, v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    fun abrirHosts(context: Context, onExecutarComando: (String) -> Unit) {
        val hosts = carregarHosts(context)
        val labels = hosts.map { h -> "${h.optString("label")} · ${h.optString("user")}@${h.optString("host")}:${h.optInt("port", 22)}" }
            .toMutableList()
        labels.add("+ Adicionar host")
        AlertDialog.Builder(context)
            .setTitle("Hosts / SSH")
            .setItems(labels.toTypedArray()) { _, which ->
                if (which == hosts.size) {
                    abrirDialogoNovoHost(context, onExecutarComando)
                } else {
                    abrirAcoesHost(context, hosts[which], onExecutarComando)
                }
            }
            .setNegativeButton("Fechar", null)
            .show()
    }

    private fun abrirAcoesHost(context: Context, host: JSONObject, onExecutarComando: (String) -> Unit) {
        val label = host.optString("label")
        val user = host.optString("user")
        val h = host.optString("host")
        val port = host.optInt("port", 22)
        val alvo = if (user.isNotBlank()) "$user@$h:$port" else "$h:$port"
        val acoes = arrayOf("Testar conectividade SSH", "Copiar alvo", "Inserir /ssh ping", "Editar host", "Remover host")
        AlertDialog.Builder(context)
            .setTitle(label.ifBlank { alvo })
            .setItems(acoes) { _, i ->
                when (i) {
                    0 -> testarHost(context, h, port)
                    1 -> {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("host", alvo))
                        android.widget.Toast.makeText(context, "Host copiado.", android.widget.Toast.LENGTH_SHORT).show()
                    }
                    2 -> onExecutarComando("/ssh $alvo")
                    3 -> abrirDialogoEditarHost(context, host)
                    4 -> removerHost(context, host)
                }
            }
            .setNegativeButton("Voltar", null)
            .show()
    }

    private fun abrirDialogoNovoHost(context: Context, onExecutarComando: (String) -> Unit) {
        val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(context, 16), dp(context, 8), dp(context, 16), 0) }
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        fun campo(hint: String): EditText = EditText(context).apply {
            this.hint = hint
            setTextColor(tema.textPrimary())
            setHintTextColor(tema.textSecondary())
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 8).toFloat()
                setColor(tema.bgInput())
                setStroke(1, tema.borderCard())
            }
            setPadding(dp(context, 8), dp(context, 6), dp(context, 8), dp(context, 6))
        }
        val nome = campo("Nome (ex: VPS Prod)")
        val user = campo("Usuário (ex: root)")
        val host = campo("Host/IP (ex: 1.2.3.4)")
        val port = campo("Porta (padrão 22)").apply { setText("22") }
        box.addView(nome); box.addView(user); box.addView(host); box.addView(port)
        AlertDialog.Builder(context)
            .setTitle("Novo host SSH")
            .setView(box)
            .setPositiveButton("Salvar") { _, _ ->
                val h = host.text.toString().trim()
                if (h.isBlank()) return@setPositiveButton
                val obj = JSONObject().apply {
                    put("label", nome.text.toString().trim().ifBlank { h })
                    put("user", user.text.toString().trim())
                    put("host", h)
                    put("port", port.text.toString().trim().toIntOrNull() ?: 22)
                }
                val arr = JSONArray(carregarHosts(context).map { it })
                arr.put(obj)
                salvarHosts(context, arr)
                android.widget.Toast.makeText(context, "Host salvo.", android.widget.Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("Salvar e testar") { _, _ ->
                val h = host.text.toString().trim()
                if (h.isBlank()) return@setNeutralButton
                val p = port.text.toString().trim().toIntOrNull() ?: 22
                val obj = JSONObject().apply {
                    put("label", nome.text.toString().trim().ifBlank { h })
                    put("user", user.text.toString().trim())
                    put("host", h)
                    put("port", p)
                }
                val arr = JSONArray(carregarHosts(context).map { it })
                arr.put(obj)
                salvarHosts(context, arr)
                testarHost(context, h, p)
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun mostrarMsgHost(context: Context, titulo: String, msg: String) {
        // Handler na main thread funciona com qualquer Context (Activity, wrapper, dialog).
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            runCatching {
                AlertDialog.Builder(context).setTitle(titulo).setMessage(msg).setPositiveButton("OK", null).show()
            }
        }
    }

    private fun abrirDialogoEditarHost(context: Context, hostAntigo: JSONObject) {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(context, 16), dp(context, 8), dp(context, 16), 0) }
        fun campoEd(hint: String, valor: String): EditText = EditText(context).apply {
            this.hint = hint
            setText(valor)
            setTextColor(tema.textPrimary())
            setHintTextColor(tema.textSecondary())
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 8).toFloat()
                setColor(tema.bgInput())
                setStroke(1, tema.borderCard())
            }
            setPadding(dp(context, 8), dp(context, 6), dp(context, 8), dp(context, 6))
        }
        val nome = campoEd("Nome (ex: VPS Prod)", hostAntigo.optString("label"))
        val user = campoEd("Usuário (ex: root)", hostAntigo.optString("user"))
        val hostF = campoEd("Host/IP (ex: 1.2.3.4)", hostAntigo.optString("host"))
        val portF = campoEd("Porta (padrão 22)", hostAntigo.optInt("port", 22).toString())
        box.addView(nome); box.addView(user); box.addView(hostF); box.addView(portF)
        AlertDialog.Builder(context)
            .setTitle("Editar host SSH")
            .setView(box)
            .setPositiveButton("Salvar") { _, _ ->
                val hNovo = hostF.text.toString().trim()
                if (hNovo.isBlank() || hNovo.contains("..") || hNovo.contains(" ")) return@setPositiveButton
                val arr = JSONArray()
                carregarHosts(context).forEach { atual ->
                    val mesmo = atual.optString("label") == hostAntigo.optString("label") &&
                        atual.optString("host") == hostAntigo.optString("host") &&
                        atual.optString("user") == hostAntigo.optString("user")
                    if (mesmo) {
                        arr.put(JSONObject().apply {
                            put("label", nome.text.toString().trim().ifBlank { hNovo })
                            put("user", user.text.toString().trim())
                            put("host", hNovo)
                            put("port", portF.text.toString().trim().toIntOrNull() ?: 22)
                        })
                    } else {
                        arr.put(atual)
                    }
                }
                salvarHosts(context, arr)
                android.widget.Toast.makeText(context, "Host atualizado.", android.widget.Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun testarHost(context: Context, host: String, port: Int) {
        val hLimpo = host.trim()
        if (hLimpo.isBlank() || hLimpo.contains("..") || hLimpo.contains(" ") || port !in 1..65535) {
            mostrarMsgHost(context, "Teste de host", "⚠️ Host inválido: informe IP/hostname e porta válidos (sem espaços).")
            return
        }
        Thread {
            val msg = try {
                Socket().use { s -> s.connect(InetSocketAddress(hLimpo, port), 5000); "✅ SSH/TCP acessível: $hLimpo:$port" }
            } catch (e: Exception) {
                "⚠️ Sem conexão: $hLimpo:$port (${e.javaClass.simpleName})"
            }
            mostrarMsgHost(context, "Teste de host", msg)
        }.start()
    }

    fun abrirSnippets(context: Context, onExecutarComando: (String) -> Unit) {
        val snippets = carregarSnippets(context)
        val labels = snippets.map { s -> s.optString("label") }.toMutableList()
        labels.add("+ Novo snippet")
        AlertDialog.Builder(context)
            .setTitle("Snippets / Comandos salvos")
            .setItems(labels.toTypedArray()) { _, which ->
                if (which == snippets.size) abrirDialogoNovoSnippet(context)
                else {
                    val s = snippets[which]
                    val cmd = s.optString("cmd")
                    val opcoes = arrayOf("Executar", "Copiar", "Remover")
                    AlertDialog.Builder(context).setTitle(s.optString("label")).setMessage(cmd)
                        .setItems(opcoes) { _, i ->
                            when (i) {
                                0 -> onExecutarComando(cmd)
                                1 -> {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                    cm.setPrimaryClip(android.content.ClipData.newPlainText("snippet", cmd))
                                    android.widget.Toast.makeText(context, "Snippet copiado.", android.widget.Toast.LENGTH_SHORT).show()
                                }
                                2 -> removerSnippet(context, s)
                            }
                        }.setNegativeButton("Fechar", null).show()
                }
            }
            .setNegativeButton("Fechar", null)
            .show()
    }

    private fun abrirDialogoNovoSnippet(context: Context) {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(context, 16), dp(context, 8), dp(context, 16), 0) }
        val nome = EditText(context).apply {
            hint = "Nome do snippet"
            setTextColor(tema.textPrimary())
            setHintTextColor(tema.textSecondary())
            background = GradientDrawable().apply { cornerRadius = dp(context, 8).toFloat(); setColor(tema.bgInput()); setStroke(1, tema.borderCard()) }
            setPadding(dp(context, 8), dp(context, 6), dp(context, 8), dp(context, 6))
        }
        val cmd = EditText(context).apply {
            hint = "Comando (ex: ls -la / uname -a)"
            setTextColor(tema.textPrimary())
            setHintTextColor(tema.textSecondary())
            background = GradientDrawable().apply { cornerRadius = dp(context, 8).toFloat(); setColor(tema.bgInput()); setStroke(1, tema.borderCard()) }
            setPadding(dp(context, 8), dp(context, 6), dp(context, 8), dp(context, 6))
        }
        box.addView(nome); box.addView(cmd)
        AlertDialog.Builder(context).setTitle("Novo snippet").setView(box)
            .setPositiveButton("Salvar") { _, _ ->
                val c = cmd.text.toString().trim()
                if (c.isBlank()) return@setPositiveButton
                val obj = JSONObject().apply { put("label", nome.text.toString().trim().ifBlank { c.take(24) }); put("cmd", c) }
                val arr = JSONArray(carregarSnippets(context).map { it })
                arr.put(obj)
                salvarSnippets(context, arr)
                android.widget.Toast.makeText(context, "Snippet salvo.", android.widget.Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun carregarHosts(context: Context): List<JSONObject> = carregarArray(context, KEY_HOSTS)
    private fun carregarSnippets(context: Context): List<JSONObject> = carregarArray(context, KEY_SNIPPETS)

    private fun carregarArray(context: Context, key: String): List<JSONObject> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(key, "[]") ?: "[]"
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { runCatching { arr.getJSONObject(it) }.getOrNull() }
        }.getOrElse { emptyList() }
    }

    private fun salvarHosts(context: Context, arr: JSONArray) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_HOSTS, arr.toString()).apply()
    }

    private fun salvarSnippets(context: Context, arr: JSONArray) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_SNIPPETS, arr.toString()).apply()
    }

    private fun removerHost(context: Context, host: JSONObject) {
        val arr = JSONArray(carregarHosts(context).filterNot { it.toString() == host.toString() }.map { it })
        salvarHosts(context, arr)
    }

    private fun removerSnippet(context: Context, snippet: JSONObject) {
        val arr = JSONArray(carregarSnippets(context).filterNot { it.toString() == snippet.toString() }.map { it })
        salvarSnippets(context, arr)
    }
}
