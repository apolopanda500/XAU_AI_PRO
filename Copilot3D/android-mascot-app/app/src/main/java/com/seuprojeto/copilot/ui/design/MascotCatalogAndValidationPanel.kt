/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System - MascotCatalogAndValidationPanel
 * DESENVOLVEDOR & AUTOR: Henrique De Carvalho
 * CONTATO / WHATSAPP: +55 (21) 98315-8911
 * E-MAIL: rickjax123@gmail.com
 * PROPRIEDADE INTELECTUAL EXCLUSIVA - TODOS OS DIREITOS RESERVADOS
 * ============================================================================
 *
 * Catálogo completo do mascote dentro da Arena: gênero, 12 corpos, 12 trajes,
 * 20 aparências (10M + 10F), equipamentos (traje/armadura, cabeça e costas),
 * missões diárias com resgate XP e checklist de validação 10/10.
 *
 * Gamificação local: nenhum item é comprado com dinheiro real. Desbloqueios
 * usam apenas nível/XP conquistados por uso real do app e missões.
 */

package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.seuprojeto.copilot.CopilotSettings
import com.seuprojeto.copilot.GeneroMascote
import com.seuprojeto.copilot.MascotAppearanceCatalog
import com.seuprojeto.copilot.MascotCorpos
import com.seuprojeto.copilot.MascotGamerProgression
import com.seuprojeto.copilot.MascotInventory
import com.seuprojeto.copilot.MascotProgressSave
import com.seuprojeto.copilot.MascotRoupas
import com.seuprojeto.copilot.TiposMascote
import com.seuprojeto.copilot.domain.rpg.MasterProgressionSystem
import com.seuprojeto.copilot.domain.rpg.RollerCoinStyleRackAndXpEngine

object MascotCatalogAndValidationPanel {

    private fun dp(context: Context, v: Int): Int =
        (v * context.resources.displayMetrics.density).toInt()

    private const val FUNDO = "#0C1324"
    private const val BORDA = "#233862"
    private const val CIANO = "#00E5FF"
    private const val VERDE = "#00E676"
    private const val AMBAR = "#FFD600"
    private const val CINZA = "#94A3B8"

    fun criarPainel(
        context: Context,
        onAtualizarVitrine3D: () -> Unit
    ): LinearLayout {
        CopilotSettings.init(context)
        val prefs = context.getSharedPreferences("copilot_arena_catalogo_v1", Context.MODE_PRIVATE)
        val root = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }


        val temaCard = AppGlobalThemeEngine.obterTemaAtual(context)
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 12).toFloat()
                setColor(temaCard.bgCard())
                setStroke(dp(context, 2), temaCard.borderCard())
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, dp(context, 8)) }
        }
        root.addView(card)

        card.addView(chipTitulo(context, "CATÁLOGO DO MASCOTE • VALIDAÇÃO 10/10"))

        val txtChecklist = TextView(context).apply {
            textSize = 10.5f
            typeface = Typeface.MONOSPACE
            setTextColor(temaCard.textSecondary())
            setPadding(0, 0, 0, dp(context, 6))
        }
        card.addView(txtChecklist)

        fun atualizarTudo() {
            txtChecklist.text = checklistTexto(context)
            onAtualizarVitrine3D()
        }

        // ---------------- GÊNERO ----------------
        card.addView(linhaTitulo(context, "Gênero do mascote"))
        val rowGenero = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        lateinit var pintarGeneros: () -> Unit
        val generoAtual = GenderSystemReal.obterGeneroAtual(context)
        val btnGeneros = mutableListOf<TextView>()
        listOf(
            GeneroMascote.MASCULINO to "♂ Masculino",
            GeneroMascote.FEMININO to "♀ Feminino"
        ).forEach { (genero, rotulo) ->
            val btn = TextView(context).apply {
                text = rotulo
                textSize = 10.5f
                gravity = Gravity.CENTER
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setPadding(dp(context, 4), dp(context, 8), dp(context, 4), dp(context, 8))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    .apply { setMargins(3, 0, 3, 0) }
                setOnClickListener {
                    GenderSystemReal.definirGeneroReal(context, genero)
                    prefs.edit().putString("feedback", "Gênero aplicado: $rotulo").apply()
                    pintarGeneros()
                    atualizarTudo()
                }
            }
            btnGeneros.add(btn)
            rowGenero.addView(btn)
        }
        fun atualizarBotoesGenero() {
            val atual = GenderSystemReal.obterGeneroAtual(context)
            btnGeneros.forEachIndexed { idx, btn ->
                val sel = (idx == 0) == (atual == GeneroMascote.MASCULINO)
                btn.setTextColor(if (sel) Color.parseColor("#04101C") else Color.parseColor("#CBD5E1"))
                btn.background = GradientDrawable().apply {
                    cornerRadius = dp(context, 7).toFloat()
                    setColor(Color.parseColor(if (sel) CIANO else "#111B2E"))
                    setStroke(1, AppGlobalThemeEngine.obterTemaAtual(context).borderCard())
                }
            }
        }
        pintarGeneros = { atualizarBotoesGenero() }
        pintarGeneros()
        card.addView(rowGenero)

        // ---------------- CORPOS (12) ----------------
        val nivelGamer = runCatching { MascotGamerProgression.getStats(context).level }.getOrDefault(1)
        card.addView(linhaTitulo(context, "Corpos (${MascotCorpos.desbloqueadosPara(nivelGamer).size}/${com.seuprojeto.copilot.MascotCorpo.entries.size} liberados · nível $nivelGamer)"))
        card.addView(linhaChips(context) { linha ->
            com.seuprojeto.copilot.MascotCorpo.entries.forEach { corpo ->
                val liberado = corpo.nivelMinimo <= nivelGamer
                val atual = CopilotSettings.corpoId == corpo.id
                linha.addView(chip(context, "${if (atual) "● " else ""}${corpo.rotulo} · Nv.${corpo.nivelMinimo}", atual, liberado) {
                    if (atual) return@chip
                    if (!liberado) {
                        prefs.edit().putString("feedback", "🔒 ${corpo.rotulo} exige nível ${corpo.nivelMinimo}.").apply()
                        atualizarTudo()
                        return@chip
                    }
                    CopilotSettings.corpoId = corpo.id
                    prefs.edit().putBoolean("corpo_completo_ativo", false).putString("feedback", "Corpo equipado: ${corpo.rotulo}").apply()
                    atualizarTudo()
                })
            }
        })

        // ---------------- ROUPAS (12) ----------------
        card.addView(linhaTitulo(context, "Trajes/Roupas (${MascotRoupas.desbloqueadasPara(nivelGamer).size}/${com.seuprojeto.copilot.MascotRoupa.entries.size} liberados)"))
        card.addView(linhaChips(context) { linha ->
            com.seuprojeto.copilot.MascotRoupa.entries.forEach { roupa ->
                val liberado = roupa.nivelMinimo <= nivelGamer
                val atual = CopilotSettings.roupaId == roupa.id
                linha.addView(chip(context, "${if (atual) "● " else ""}${roupa.rotulo} · Nv.${roupa.nivelMinimo}", atual, liberado) {
                    if (atual) return@chip
                    if (!liberado) {
                        prefs.edit().putString("feedback", "🔒 ${roupa.rotulo} exige nível ${roupa.nivelMinimo}.").apply()
                        atualizarTudo()
                        return@chip
                    }
                    CopilotSettings.roupaId = roupa.id
                    prefs.edit().putString("feedback", "Traje equipado: ${roupa.rotulo}").apply()
                    atualizarTudo()
                })
            }
        })

        // ---------------- APARÊNCIAS (20) ----------------
        card.addView(linhaTitulo(context, "Aparências do catálogo (20 = 10M + 10F)"))
        card.addView(linhaChips(context) { linha ->
            MascotAppearanceCatalog.all().forEach { ap ->
                val perfil = runCatching { MascotProgressSave.load(context) }.getOrNull()
                val desbloqueada = perfil?.unlockedAppearances?.contains(ap.id) == true
                val liberadaPorNivel = ap.levelReq <= nivelGamer
                val atual = perfil?.appearanceId == ap.id
                val rotulo = "${if (atual) "● " else ""}${if (ap.gender == com.seuprojeto.copilot.MascotGender.FEMININE) "♀" else "♂"} ${ap.name} · Nv.${ap.levelReq}"
                linha.addView(chip(context, rotulo, atual, desbloqueada || liberadaPorNivel) {
                    if (atual) return@chip
                    if (!liberadaPorNivel && !desbloqueada) {
                        prefs.edit().putString("feedback", "🔒 ${ap.name} exige nível ${ap.levelReq}.").apply()
                        atualizarTudo()
                        return@chip
                    }
                    runCatching {
                        MascotProgressSave.update(context) { s ->
                            s.unlockedAppearances.add(ap.id)
                            s.appearanceId = ap.id
                            s.gender = ap.gender.name
                        }
                        CopilotSettings.tipoIndex = TiposMascote.entries.indexOf(ap.baseTipo)
                        prefs.edit().putBoolean("corpo_completo_ativo", false).putString("feedback", "Aparência equipada: ${ap.name}").apply()
                    }.onFailure {
                        prefs.edit().putString("feedback", "Falha ao aplicar aparência: ${it.message}").apply()
                    }
                    atualizarTudo()
                })
            }
        })

        // ---------------- EQUIPAMENTOS ----------------
        card.addView(linhaTitulo(context, "Equipamentos (traje, cabeça e costas)"))
        card.addView(linhaChips(context) { linha ->
            ConjuntoRoupaMascote.entries.forEach { item ->
                val atual = prefs.getString("gear_roupa_id", "CYBER_ARMOR") == item.id
                linha.addView(chip(context, "${if (atual) "● " else ""}${item.nome}", atual, true) {
                    prefs.edit().putString("gear_roupa_id", item.id)
                        .putString("feedback", "Traje: ${item.nome}").apply()
                    atualizarTudo()
                })
            }
        })
        card.addView(linhaChips(context) { linha ->
            AcessorioCabecaMascote.entries.forEach { item ->
                val atual = prefs.getString("gear_cabeca_id", "VISOR") == item.id
                linha.addView(chip(context, "${if (atual) "● " else ""}${item.nome}", atual, true) {
                    prefs.edit().putString("gear_cabeca_id", item.id)
                        .putString("feedback", "Cabeça: ${item.nome}").apply()
                    atualizarTudo()
                })
            }
        })
        card.addView(linhaChips(context) { linha ->
            CostasAsasMascote.entries.forEach { item ->
                val atual = prefs.getString("gear_costas_id", "ASAS") == item.id
                linha.addView(chip(context, "${if (atual) "● " else ""}${item.nome}", atual, true) {
                    prefs.edit().putString("gear_costas_id", item.id)
                        .putString("feedback", "Costas: ${item.nome}").apply()
                    atualizarTudo()
                })
            }
        })

                // Progressão por uso real do Copilot (missões artificiais removidas)

// ---------------- FEEDBACK + CHECKLIST ----------------
        val txtFeedback = TextView(context).apply {
            textSize = 10.5f
            setTextColor(Color.parseColor(VERDE))
            setPadding(0, dp(context, 6), 0, dp(context, 2))
        }
        card.addView(txtFeedback)

        val btnValidar = TextView(context).apply {
            text = "🧪 REVALIDAR 10/10"
            textSize = 11f
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.parseColor("#04101C"))
            setPadding(0, dp(context, 9), 0, dp(context, 9))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 8).toFloat()
                setColor(Color.parseColor(CIANO))
            }
            setOnClickListener {
                txtFeedback.text = checklistTexto(context)
                atualizarTudo()
            }
        }
        card.addView(btnValidar)

        txtChecklist.text = checklistTexto(context)
        txtFeedback.text = prefs.getString("feedback", "") ?: ""

        // Mantém missões e checklist sincronizados com o uso real do app.
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        val tick = object : Runnable {
            override fun run() {
                if (!root.isAttachedToWindow) return
                if (!root.isShown) {
                    handler.postDelayed(this, 3000L)
                    return
                }
                txtChecklist.text = checklistTexto(context)
                txtFeedback.text = prefs.getString("feedback", "") ?: ""
                pintarGeneros()
                handler.postDelayed(this, 3000L)
            }
        }
        root.addOnAttachStateChangeListener(object : android.view.View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: android.view.View) {
                handler.postDelayed(tick, 800L)
            }

            override fun onViewDetachedFromWindow(v: android.view.View) {
                handler.removeCallbacks(tick)
            }
        })
        return root
    }

    /** Checklist real (estado do app), não um texto fixo. */
    fun checklistTexto(context: Context): String {
        CopilotSettings.init(context)
        val hud = runCatching { RollerCoinStyleRackAndXpEngine.obterEstadoHud(context) }.getOrNull()
        val perfil = runCatching { MascotProgressSave.load(context) }.getOrNull()
        val nivelGamer = runCatching { MascotGamerProgression.getStats(context).level }.getOrDefault(1)
        val itens = listOf(
            "Poder/HUD do rack ativo" to (hud != null),
            "Rig equipado no rack" to (hud?.rigsEquipadosIds?.isNotEmpty() == true),
            "Bateria e streak válidos" to ((hud?.bateriaPct ?: 0) in 1..100 && (hud?.streakDias ?: 0) >= 1),
            "Gênero definido" to CopilotSettings.genero.isNotBlank(),
            "Corpo do mascote equipado" to (CopilotSettings.corpoId.isNotBlank() || CopilotSettings.tipoIndex >= 0),
            "Traje/roupa equipado" to CopilotSettings.roupaId.isNotBlank(),
            "Aparência do catálogo ativa" to (perfil?.appearanceId?.isNotBlank() == true),
            "Equipamento do inventário ativo" to MascotInventory.equipados(context).isNotEmpty(),
            "Habilidade RPG equipada" to (RpgSkillTreeAndGestureSyncEngine.obterHabilidadeAtiva(context).id.isNotBlank()),
            "XP/ nível real (sem clique vazio)" to (MasterProgressionSystem.obterXpAtual(context) > 0 && nivelGamer >= 1)
        )
        val aprovados = itens.count { it.second }
        val linhas = itens.map { (nome, ok) -> "${if (ok) "✅" else "⬜"} $nome" }
        return "Checklist $aprovados/10\n" + linhas.joinToString("\n")
    }

    private fun linhaTitulo(context: Context, texto: String) = TextView(context).apply {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        text = texto
        textSize = 10.5f
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        setTextColor(tema.textSecondary())
        setPadding(0, dp(context, 8), 0, dp(context, 3))
    }

    private fun chipTitulo(context: Context, texto: String) = TextView(context).apply {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        text = texto
        textSize = 12.5f
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        setTextColor(tema.textPrimary())
    }

    private fun linhaChips(context: Context, build: (LinearLayout) -> Unit): HorizontalScrollView {
        val linha = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        build(linha)
        return HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(linha)
        }
    }

    private fun chip(
        context: Context,
        texto: String,
        selecionado: Boolean,
        habilitado: Boolean,
        onClick: () -> Unit
    ) = TextView(context).apply {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        text = texto
        textSize = 9.5f
        gravity = Gravity.CENTER
        typeface = Typeface.create("sans-serif-medium", if (selecionado) Typeface.BOLD else Typeface.NORMAL)
        setTextColor(
            when {
                selecionado -> if (tema.isLight) Color.WHITE else Color.parseColor("#04101C")
                !habilitado -> tema.textSecondary()
                else -> tema.textPrimary()
            }
        )
        setPadding(dp(context, 8), dp(context, 6), dp(context, 8), dp(context, 6))
        background = GradientDrawable().apply {
            cornerRadius = dp(context, 7).toFloat()
            setColor(
                when {
                    selecionado -> tema.accent()
                    !habilitado -> tema.bgInput()
                    else -> tema.bgCard()
                }
            )
            setStroke(1, if (selecionado) tema.accent() else tema.borderCard())
        }
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(2, 0, 4, dp(context, 4)) }
        setOnClickListener { onClick() }
    }
}
