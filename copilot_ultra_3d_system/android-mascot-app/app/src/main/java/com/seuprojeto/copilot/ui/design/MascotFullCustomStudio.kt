package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import com.seuprojeto.copilot.CopilotSettings
import com.seuprojeto.copilot.MascotAvatarView

/**
 * Estúdio 100% do zero: cada opção grava chave real e atualiza o Espelho 3D.
 * Sem duplicação com Trajes: traje base aqui usa OutfitAndArmorRenderer (fonte real).
 */
object MascotFullCustomStudio {

    private const val PREFS = "copilot_prefs"
    private var categoriaAtiva = "CORPO"

    private fun dp(context: Context, v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    private data class OpcaoReal(val label: String, val ativo: Boolean, val aplicar: () -> Unit)

    fun criarEstudioPersonalizacaoZero(
        context: Context,
        espelhoView: MascotAvatarView,
        onAplicado: (String) -> Unit
    ): LinearLayout {
        val root = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)

        val txtConfirmacao = TextView(context).apply {
            text = "Toque para personalizar em tempo real (mudança real no mascote)."
            textSize = 10.5f
            typeface = Typeface.MONOSPACE
            setTextColor(if (tema.isLight) Color.parseColor("#15803D") else Color.parseColor("#00E676"))
            setPadding(dp(context, 8), dp(context, 6), dp(context, 8), dp(context, 6))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 6).toFloat()
                setColor(tema.bgInput())
                setStroke(1, tema.borderCard())
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, dp(context, 6)) }
        }

        val categorias = listOf(
            "CORPO" to "Corpo",
            "TRAJE" to "Traje",
            "CORES" to "Cores",
            "CABECA" to "Cabeça",
            "COSTAS" to "Costas",
            "MAOS" to "Mãos"
        )

        val rowCats = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(context, 6))
        }
        val catBtns = mutableListOf<Pair<String, TextView>>()
        val gradeItens = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        fun renderizarOpcoes() {
            gradeItens.removeAllViews()
            val tema = AppGlobalThemeEngine.obterTemaAtual(context)

            val listaOpcoes: List<OpcaoReal> = when (categoriaAtiva) {
                "CORPO" -> {
                    val nomes = listOf("Robô","Gata","Dragão","Alienígena","Astronauta","Anjo","Ninja","Ciborgue","Fada","Demônio","Samurai","Mago")
                    nomes.mapIndexed { idx, nome ->
                        OpcaoReal(nome, CopilotSettings.tipoIndex == idx) {
                            CopilotSettings.tipoIndex = idx
                            com.seuprojeto.copilot.MascotCorpo.entries.getOrNull(idx)?.let { CopilotSettings.corpoId = it.id }
                            sp.edit().putInt("tipo_index", idx).putBoolean("corpo_completo_ativo", false).apply()
                        }
                    }
                }
                "TRAJE" -> {
                    val trajes = listOf(
                        "Núcleo Base" to TrajeMascote.PADRAO_NUCLEO,
                        "Valkyria Mecha" to TrajeMascote.ARMADURA_MECHA,
                        "Manto Arcano" to TrajeMascote.MANTO_ARCANO,
                        "Jaqueta Neon" to TrajeMascote.JAQUETA_NEON,
                        "Traje Orbital" to TrajeMascote.TRAJE_ESPACIAL,
                        "Kimono Cyber" to TrajeMascote.KIMONO_CYBER,
                        "Terno Executivo" to TrajeMascote.TERNO_TRADER,
                        "Soberano Ômega" to TrajeMascote.ARMADURA_SOBERANA
                    )
                    val atual = OutfitAndArmorRenderer.obterTrajeAtivo(context)
                    trajes.map { (nome, traje) ->
                        OpcaoReal(nome, atual == traje) {
                            OutfitAndArmorRenderer.equiparTrajeInstantaneo(context, traje)
                            sp.edit().putInt("traje_equipado_idx", trajes.indexOfFirst { it.second == traje }.coerceAtLeast(0)).apply()
                        }
                    }
                }
                "CORES" -> {
                    val paletas = listOf(
                        "Neon Ciano" to 0, "Pastel Rosa" to 1, "Dourado Imperial" to 2,
                        "Gelo Ártico" to 3, "Sombra Púrpura" to 4, "Floresta Matrix" to 5,
                        "Coral Rubi" to 6, "Arco-Íris Quântico" to 7, "Abismo Profundo" to 8
                    )
                    paletas.map { (nome, idx) ->
                        OpcaoReal(nome, CopilotSettings.paletaIndex == idx) {
                            CopilotSettings.paletaIndex = idx
                            sp.edit().putInt("paleta_index", idx).putBoolean("corpo_completo_ativo", false).apply()
                        }
                    }
                }
                "CABECA" -> {
                    val itens = listOf(
                        "Sem Acessório" to "NONE", "Visor Holográfico" to "VISOR", "Coroa de Energia" to "COROA",
                        "Antenas Táticas" to "ANTENAS", "Halo Orbital" to "HALO", "Chifres Nova" to "HORNS", "Diadema Arcano" to "REI_ARCANO"
                    )
                    val atual = sp.getString("gear_cabeca_id", "NONE") ?: "NONE"
                    itens.map { (nome, id) -> OpcaoReal(nome, atual == id) { sp.edit().putString("gear_cabeca_id", id).apply() } }
                }
                "COSTAS" -> {
                    val itens = listOf(
                        "Costas Limpas" to "NONE", "Asas de Energia 3D" to "ASAS", "Propulsor Orbital" to "JETPACK",
                        "Capa Dinâmica" to "CAPA", "Asas Fênix" to "FENIX", "Drone Orbital" to "DRONE", "Manto Estelar" to "MANTO_ESTELAR"
                    )
                    val atual = sp.getString("gear_costas_id", "NONE") ?: "NONE"
                    itens.map { (nome, id) -> OpcaoReal(nome, atual == id) { sp.edit().putString("gear_costas_id", id).apply() } }
                }
                else -> { // MAOS
                    val dirAtual = sp.getString("gear_mao_dir_id", "ESPADA_PLASMA") ?: "ESPADA_PLASMA"
                    val esqAtual = sp.getString("gear_mao_esq_id", "ESCUDO_HOLO") ?: "ESCUDO_HOLO"
                    listOf(
                        OpcaoReal("Mão Dir: Sem Arma", dirAtual == "NONE") { sp.edit().putString("gear_mao_dir_id", "NONE").apply() },
                        OpcaoReal("Mão Dir: Espada de Plasma", dirAtual == "ESPADA_PLASMA") { sp.edit().putString("gear_mao_dir_id", "ESPADA_PLASMA").apply() },
                        OpcaoReal("Mão Dir: Cetro de IA", dirAtual == "CETRO_IA") { sp.edit().putString("gear_mao_dir_id", "CETRO_IA").apply() },
                        OpcaoReal("Mão Esq: Livre", esqAtual == "NONE") { sp.edit().putString("gear_mao_esq_id", "NONE").apply() },
                        OpcaoReal("Mão Esq: Escudo Holo", esqAtual == "ESCUDO_HOLO") { sp.edit().putString("gear_mao_esq_id", "ESCUDO_HOLO").apply() },
                        OpcaoReal("Mão Esq: Orbe de Dados", esqAtual == "ORBE_DADOS") { sp.edit().putString("gear_mao_esq_id", "ORBE_DADOS").apply() },
                        OpcaoReal("Mão Esq: Manopla de Pulso", esqAtual == "PULSE_GAUNTLET") { sp.edit().putString("gear_mao_esq_id", "PULSE_GAUNTLET").apply() },
                        OpcaoReal("Mão Esq: Nano Drone", esqAtual == "NANO_DRONE") { sp.edit().putString("gear_mao_esq_id", "NANO_DRONE").apply() }
                    )
                }
            }

            for (r in 0 until (listaOpcoes.size + 1) / 2) {
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, 0, 0, dp(context, 5))
                }
                for (c in 0 until 2) {
                    val idx = r * 2 + c
                    if (idx >= listaOpcoes.size) break
                    val op = listaOpcoes[idx]
                    row.addView(LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(context, 10), dp(context, 8), dp(context, 10), dp(context, 8))
                        background = GradientDrawable().apply {
                            cornerRadius = dp(context, 8).toFloat()
                            setColor(if (op.ativo) tema.bgCard() else tema.bgInput())
                            setStroke(dp(context, if (op.ativo) 2 else 1), if (op.ativo) tema.accent() else tema.borderCard())
                        }
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(3, 0, 3, 0) }
                        addView(TextView(context).apply {
                            text = op.label
                            textSize = 10.5f
                            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                            setTextColor(tema.textPrimary())
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        })
                        addView(TextView(context).apply {
                            text = if (op.ativo) "ON" else "OFF"
                            textSize = 9.5f
                            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                            setTextColor(if (op.ativo) tema.accent() else tema.textSecondary())
                        })
                        setOnClickListener {
                            op.aplicar()
                            espelhoView.aplicarAparenciaSalva()
                            espelhoView.invalidate()
                            txtConfirmacao.text = "✓ Aplicado: ${op.label}"
                            txtConfirmacao.setTextColor(if (tema.isLight) Color.parseColor("#15803D") else Color.parseColor("#00E676"))
                            renderizarOpcoes()
                            onAplicado(op.label)
                        }
                    })
                }
                gradeItens.addView(row)
            }
        }

        for ((id, rotulo) in categorias) {
            val tv = TextView(context).apply {
                text = rotulo
                // 6 categorias em uma linha: 8.5sp garante "Cabeça" inteiro (antes virava "Cabeç").
                textSize = 8.5f
                maxLines = 1
                isSingleLine = true
                includeFontPadding = false
                gravity = Gravity.CENTER
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setPadding(dp(context, 1), dp(context, 8), dp(context, 1), dp(context, 8))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(2, 0, 2, 0) }
                setOnClickListener {
                    categoriaAtiva = id
                    catBtns.forEach { (k, b) ->
                        AppGlobalThemeEngine.estilizarBotaoPadrao(
                            context,
                            b,
                            if (k == categoriaAtiva) AppGlobalThemeEngine.EstiloBotaoApp.ATIVO_SELECIONADO
                            else AppGlobalThemeEngine.EstiloBotaoApp.SECUNDARIO
                        )
                    }
                    renderizarOpcoes()
                }
            }
            catBtns.add(id to tv)
            AppGlobalThemeEngine.estilizarBotaoPadrao(context, tv, AppGlobalThemeEngine.EstiloBotaoApp.SECUNDARIO)
            rowCats.addView(tv)
        }
        catBtns.firstOrNull()?.second?.performClick()

        root.addView(rowCats)
        root.addView(txtConfirmacao)
        root.addView(gradeItens)
        return root
    }
}
