package com.seuprojeto.copilot.ui.design

import android.app.AlertDialog
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.Window
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.seuprojeto.copilot.automation.engine.ZeroConfigAutoBootstrap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class InfoModeloTerminal(
    val id: String,
    val nome: String,
    val provedorKey: String, // "" = Zero-Key
    val descricaoClara: String,
    val exigeChaveOpcional: Boolean
)

object TerminalModelsShowcasePanel {

    val CATALOGO_COMPLETO_MODELOS = listOf(
        InfoModeloTerminal("pollinations/openai-coder", "Pollinations Coder", "", "Código, perguntas e ajuda geral — Pronto sem cadastro", false),
        InfoModeloTerminal("pollinations/flux-hd", "Pollinations Flux HD", "", "Geração de imagens HD — Pronto sem cadastro", false),
        InfoModeloTerminal("local/omni-engine", "Motor Local Instantâneo", "", "Clima RJ, hardware, arquivos, comandos locais", false),
        InfoModeloTerminal("gemini-2.5-flash", "Google Gemini 2.5 Flash", "gemini", "Texto/código avançado; multimodal com chave gratuita do AI Studio", true),
        InfoModeloTerminal("llama-3.3-70b-versatile", "Groq Llama 3.3 70B", "groq", "Respostas rápidas (chave gratuita Groq)", true),
        InfoModeloTerminal("qwen/qwen-2.5-coder-32b-instruct:free", "OpenRouter Qwen Coder 32B", "openrouter", "Engenharia/código (chave gratuita OpenRouter)", true),
        InfoModeloTerminal("cline/default", "Cline AI Agent", "cline", "Automação de código, CLI e tarefas em repositório (Chave Cline)", true),
        InfoModeloTerminal("opencode/default", "OpenCode Console", "opencode", "Modelos GPT/Claude via OpenCode Console (Chave OpenCode)", true),
        InfoModeloTerminal("gpt-4o", "OpenAI GPT-4o", "openai", "Raciocínio multimodal avançado (Chave OpenAI)", true),
        InfoModeloTerminal("claude-3-7-sonnet-latest", "Anthropic Claude 3.7", "anthropic", "Arquitetura e escrita técnica de alta precisão (Chave Anthropic)", true),
        InfoModeloTerminal("grok-3", "xAI Grok 3", "xai", "Análise direta e raciocínio técnico (Chave xAI)", true),
        InfoModeloTerminal("huggingface/auto", "HuggingFace Inference", "huggingface", "Modelos abertos hospedados (Chave HuggingFace)", true),
        InfoModeloTerminal("cerebras/llama-3.3-70b", "Cerebras Ultra-Fast", "cerebras", "Inferência em altíssima velocidade (Chave Cerebras)", true),
        InfoModeloTerminal("github/gpt-4o", "GitHub Models (GPT-4o / Llama)", "github", "Usa seu token GitHub (Classic ou Fine-Grained) para inferência IA + Push/Deploy", true)
    )

    private fun dp(context: Context, v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    /** Modelos Groq gratuitos prioritários, exibidos no topo quando descobertos/configurados. */
    private val MODELOS_GROQ_PRIORIDADE = listOf(
        "llama-3.3-70b-versatile",
        "qwen/qwen3.8-27b",
        "openai/gpt-oss-120b"
    )

    fun criarBarraSeletorModelosTerminal(
        context: Context,
        onModeloAlterado: (String) -> Unit
    ): TextView {
        val sp = context.getSharedPreferences("copilot_free_models_2026", Context.MODE_PRIVATE)
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val nomeAtual = sp.getString("modelo_ativo_nome", "Pollinations Coder (Zero-Key)") ?: "Pollinations Coder (Zero-Key)"
        return TextView(context).apply {
            text = "🤖 IA: $nomeAtual  •  Ver modelos ▾"
            textSize = 11.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(tema.accent())
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 6))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(context, 8).toFloat()
                setColor(tema.bgCard())
                setStroke(dp(context, 1), tema.borderCard())
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, dp(context, 6)) }
            setOnClickListener {
                abrirPainelTodosModelos(context) { novoNome ->
                    text = "🤖 IA: $novoNome  •  Ver modelos ▾"
                    onModeloAlterado(novoNome)
                }
            }
        }
    }

    fun abrirPainelTodosModelos(context: Context, onModeloSelecionado: (String) -> Unit) {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val sp = context.getSharedPreferences("copilot_free_models_2026", Context.MODE_PRIVATE)
        val modeloAtivoId = sp.getString("modelo_ativo_id", "pollinations/openai-coder") ?: ""

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 14), dp(context, 14), dp(context, 14), dp(context, 14))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 14).toFloat()
                setColor(tema.bgCard())
                setStroke(dp(context, 2), tema.borderCard())
            }
        }

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(context).apply {
                text = "Modelos de IA disponíveis"
                textSize = 14f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(tema.textPrimary())
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(TextView(context).apply {
                text = "✕"
                textSize = 14f
                setTextColor(tema.textSecondary())
                setPadding(dp(context, 8), dp(context, 4), dp(context, 4), dp(context, 4))
                setOnClickListener { dialog.dismiss() }
            })
        }
        card.addView(header)
        card.addView(TextView(context).apply {
            text = "Zero-Key = pronto de fábrica. Chave opcional = grátis pelo provedor, você cola sua própria chave."
            textSize = 11f
            setTextColor(tema.textSecondary())
            setPadding(0, dp(context, 4), 0, dp(context, 10))
        })

        val btnSync = TextView(context).apply {
            text = "🔄 Sincronizar Modelos Ao Vivo"
            textSize = 11f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(tema.accent())
            gravity = Gravity.CENTER
            setPadding(dp(context, 10), dp(context, 8), dp(context, 10), dp(context, 8))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 8).toFloat()
                setColor(tema.bgInput())
                setStroke(1, tema.borderCard())
            }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(context, 8) }
        }
        card.addView(btnSync)

        val lista = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val scrollLista = ScrollView(context).apply {
            addView(lista)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (context.resources.displayMetrics.heightPixels * 0.58).toInt()
            )
        }

        fun renderModelos() {
            lista.removeAllViews()
            val todos = mutableListOf<InfoModeloTerminal>()
            todos.addAll(CATALOGO_COMPLETO_MODELOS)
            val cache = sp.getString("modelos_vivos_cache_json", "").orEmpty()
            if (cache.isNotBlank()) {
                runCatching {
                    val arr = org.json.JSONArray(cache)
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val id = o.optString("id")
                        if (id.isBlank() || todos.any { it.id == id }) continue
                        todos.add(
                            InfoModeloTerminal(
                                id = id,
                                nome = o.optString("nomeExibicao", id),
                                provedorKey = o.optString("provedor", ""),
                                descricaoClara = if (o.optBoolean("isGratuito", false)) "Modelo descoberto ao vivo (gratuito)" else "Modelo descoberto ao vivo",
                                exigeChaveOpcional = !o.optBoolean("isGratuito", false)
                            )
                        )
                    }
                }
            }

            // Prioridade: modelos Groq gratuitos pedidos pelo usuário, quando já descobertos.
            todos.sortWith(
                compareBy(
                    { mod -> if (mod.provedorKey == "groq" && mod.id in MODELOS_GROQ_PRIORIDADE) 0 else 1 },
                    { mod -> if (mod.exigeChaveOpcional) 1 else 0 },
                    { mod -> mod.nome.lowercase() }
                )
            )

            for (mod in todos) {
                val chaveSalva = !mod.exigeChaveOpcional || sp.getString("key_${mod.provedorKey}", "").orEmpty().isNotBlank()
                val isAtivo = modeloAtivoId == mod.id || sp.getString("modelo_ativo_id", "") == mod.id
                val isPrioridadeGroq = mod.provedorKey == "groq" && mod.id in MODELOS_GROQ_PRIORIDADE
                val badge = when {
                    isAtivo -> "● ATIVO"
                    isPrioridadeGroq && !mod.exigeChaveOpcional -> "✓ GROQ GRÁTIS"
                    isPrioridadeGroq && chaveSalva -> "✓ GROQ PRONTA"
                    isPrioridadeGroq -> "GROQ GRÁTIS (opcional)"
                    !mod.exigeChaveOpcional -> "✓ PRONTO (SEM CHAVE)"
                    chaveSalva -> "✓ CHAVE CONFIGURADA"
                    else -> "+ CHAVE GRÁTIS OPCIONAL"
                }
                val corBadge = when {
                    isPrioridadeGroq -> tema.accent()
                    isAtivo || !mod.exigeChaveOpcional || chaveSalva -> if (tema.isLight) Color.parseColor("#15803D") else Color.parseColor("#00E676")
                    else -> tema.accentAlt()
                }

                val item = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(context, 10), dp(context, 8), dp(context, 10), dp(context, 8))
                    background = GradientDrawable().apply {
                        cornerRadius = dp(context, 10).toFloat()
                        setColor(if (isAtivo) tema.bgInput() else tema.bgCard())
                        setStroke(dp(context, if (isAtivo) 2 else 1), if (isAtivo) tema.accent() else tema.borderCard())
                    }
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                        .apply { setMargins(0, 0, 0, dp(context, 6)) }

                    addView(LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        addView(TextView(context).apply {
                            text = mod.nome
                            textSize = 12.5f
                            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                            setTextColor(tema.textPrimary())
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        })
                        addView(TextView(context).apply {
                            text = badge
                            textSize = 10f
                            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                            setTextColor(corBadge)
                        })
                    })
                    addView(TextView(context).apply {
                        text = mod.descricaoClara
                        textSize = 11f
                        setTextColor(tema.textSecondary())
                        setPadding(0, dp(context, 3), 0, 0)
                    })
                    setOnClickListener {
                        if (!mod.exigeChaveOpcional || chaveSalva) {
                            sp.edit().putString("modelo_ativo_id", mod.id).putString("modelo_ativo_nome", mod.nome)
                                .putBoolean("modo_zero_key_ativo", !mod.exigeChaveOpcional).apply()
                            onModeloSelecionado(mod.nome)
                            dialog.dismiss()
                        } else {
                            dialog.dismiss()
                            abrirDialogoChaveOpcional(context, mod, onModeloSelecionado)
                        }
                    }
                }
                lista.addView(item)
            }
        }

        renderModelos()
        btnSync.setOnClickListener {
            btnSync.text = "Sincronizando..."
            btnSync.isEnabled = false
            CoroutineScope(Dispatchers.IO).launch {
                runCatching { com.seuprojeto.copilot.automation.engine.DynamicLiveModelsRegistry.sincronizarModelosAoVivo(context, forcar = true) }
                withContext(Dispatchers.Main) {
                    if (dialog.isShowing) {
                        btnSync.text = "🔄 Sincronizar Modelos Ao Vivo"
                        btnSync.isEnabled = true
                        renderModelos()
                    }
                }
            }
        }

        card.addView(scrollLista)
        dialog.setContentView(card)
        dialog.window?.setLayout((context.resources.displayMetrics.widthPixels * 0.92).toInt(), LinearLayout.LayoutParams.WRAP_CONTENT)
        dialog.show()
    }

    private fun abrirDialogoChaveOpcional(context: Context, modelo: InfoModeloTerminal, onAtivado: (String) -> Unit) {
        val input = EditText(context).apply { hint = "Cole sua chave gratuita (${modelo.provedorKey})" }
        val builder = AlertDialog.Builder(context)
            .setTitle("Ativar ${modelo.nome}")
            .setMessage("${modelo.descricaoClara}\n\nOpcional: cole sua chave. Ou cancele para continuar no modo Zero-Key.")
            .setView(input)
            .setPositiveButton("Salvar e ativar") { _, _ ->
                val chave = input.text.toString().trim()
                if (chave.isNotEmpty()) {
                    ZeroConfigAutoBootstrap.configurarChaveOpcionalUsuario(context, modelo.provedorKey, chave)
                    context.getSharedPreferences("copilot_free_models_2026", Context.MODE_PRIVATE).edit()
                        .putString("modelo_ativo_id", modelo.id)
                        .putString("modelo_ativo_nome", modelo.nome)
                        .putBoolean("modo_zero_key_ativo", false)
                        .apply()
                    onAtivado(modelo.nome)
                }
            }
            .setNegativeButton("Continuar Zero-Key", null)
        if (modelo.provedorKey.isNotBlank()) {
            builder.setNeutralButton("Remover chave") { _, _ ->
                runCatching { ZeroConfigAutoBootstrap.configurarChaveOpcionalUsuario(context, modelo.provedorKey, "") }
                context.getSharedPreferences("copilot_free_models_2026", Context.MODE_PRIVATE).edit()
                    .putBoolean("modo_zero_key_ativo", true)
                    .apply()
                android.widget.Toast.makeText(context, "Chave removida — modo Zero-Key ativo.", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
        builder.show()
    }
}
