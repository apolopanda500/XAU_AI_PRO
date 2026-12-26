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
import com.seuprojeto.copilot.MascotOverlayService
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import com.seuprojeto.copilot.domain.rpg.MasterProgressionSystem

object ArenaInventoryTabBuilder {

    private val CORPOS_CANONICOS_12 = listOf(
        "Mini Robô", "Gata Cyber", "Mecha Pro", "Drone Orbital",
        "Raposa Neon", "Núcleo Astral", "Sentinela", "Titã V2",
        "Espectro", "Guardião", "Ciborgue", "Fênix 3D"
    )

    private val PALETAS_CANONICAS = listOf(
        "Ciano Neon" to "#00E5FF",
        "Esmeralda" to "#00E676",
        "Âmbar Solar" to "#FF9100",
        "Violeta Quântico" to "#D500F9",
        "Azul Royal" to "#2962FF",
        "Carmesim" to "#FF1744"
    )

    private val CLASSES_EMBLEMAS = listOf(
        "Estrategista", "Engenheiro", "Guardião", "Explorador"
    )

    private fun dp(context: Context, v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    fun construirAbaArenaCompleta(
        context: Context,
        previewAvatarView: MascotAvatarView,
        onAtualizarOverlayFlutuante: () -> Unit
    ): LinearLayout {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 10), dp(context, 8), dp(context, 10), dp(context, 16))
        }

        val sp = context.getSharedPreferences("copilot_prefs", Context.MODE_PRIVATE)

        val cardVitrine = criarCardArena(context, destaqueCiano = true)
        val rowVitrine = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        previewAvatarView.layoutParams = LinearLayout.LayoutParams(dp(context, 104), dp(context, 118)).apply {
            setMargins(0, 0, dp(context, 12), 0)
        }
        rowVitrine.addView(previewAvatarView)

        val colStats = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val nivelReal = MasterProgressionSystem.obterNivel(context)
        val xpReal = MasterProgressionSystem.obterXpAtual(context)
        val patenteReal = MasterProgressionSystem.obterPatenteAtual(context).titulo
        val classeAtual = sp.getString("classe_mascote_ativa", "Estrategista") ?: "Estrategista"

        val txtTituloStatus = TextView(context).apply {
            text = "🏟️ ARENA & INVENTÁRIO"
            textSize = 13f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(tema.textPrimary())
        }
        val txtNivelXp = TextView(context).apply {
            text = "Nível $nivelReal · $patenteReal ($xpReal XP)"
            textSize = 11.5f
            typeface = Typeface.MONOSPACE
            setTextColor(if (tema.isLight) Color.parseColor("#0284C7") else Color.parseColor("#00E5FF"))
            setPadding(0, dp(context, 4), 0, dp(context, 4))
        }
        val txtEquipado = TextView(context).apply {
            val idxCorpo = CopilotSettings.tipoIndex.coerceAtLeast(0).coerceIn(0, CORPOS_CANONICOS_12.lastIndex)
            text = "Equipado: ${CORPOS_CANONICOS_12[idxCorpo]} · $classeAtual"
            textSize = 11f
            setTextColor(tema.textSecondary())
        }

        colStats.addView(txtTituloStatus)
        colStats.addView(txtNivelXp)
        colStats.addView(txtEquipado)
        rowVitrine.addView(colStats)
        cardVitrine.addView(rowVitrine)
        root.addView(cardVitrine)

        val cardInventario = criarCardArena(context, destaqueCiano = false)
        cardInventario.addView(TextView(context).apply {
            text = "🎒 Inventário de Corpos (12 Modelos Canônicos)"
            textSize = 12.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(tema.textPrimary())
            setPadding(0, 0, 0, dp(context, 8))
        })

        val corpoButtons = mutableListOf<TextView>()
        fun atualizarSelecaoCorpoUI(idxAtivo: Int) {
            corpoButtons.forEachIndexed { i, tv ->
                AppGlobalThemeEngine.estilizarBotaoPadrao(
                    context,
                    tv,
                    if (i == idxAtivo) AppGlobalThemeEngine.EstiloBotaoApp.ATIVO_SELECIONADO
                    else AppGlobalThemeEngine.EstiloBotaoApp.SECUNDARIO
                )
            }
            val classeNow = sp.getString("classe_mascote_ativa", "Estrategista") ?: "Estrategista"
            txtEquipado.text = "Equipado: ${CORPOS_CANONICOS_12[idxAtivo]} · $classeNow"
        }

        for (linha in 0 until 3) {
            val rowGrid = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 0, 0, dp(context, 6))
            }
            for (col in 0 until 4) {
                val idx = linha * 4 + col
                val nomeCorpo = CORPOS_CANONICOS_12[idx]
                val btnCorpo = TextView(context).apply {
                    text = nomeCorpo
                    textSize = 10.5f
                    gravity = Gravity.CENTER
                    typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                    minHeight = dp(context, 38)
                    setPadding(dp(context, 4), dp(context, 6), dp(context, 4), dp(context, 6))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(2, 0, 2, 0) }
                    setOnClickListener {
                        sp.edit().putBoolean("corpo_completo_ativo", false).apply()
                        CopilotSettings.tipoIndex = idx
                        previewAvatarView.aplicarAparenciaSalva()
                        previewAvatarView.invalidate()
                        onAtualizarOverlayFlutuante()
                        atualizarSelecaoCorpoUI(idx)
                        CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Corpo Equipado", nomeCorpo)
                    }
                }
                corpoButtons.add(btnCorpo)
                rowGrid.addView(btnCorpo)
            }
            cardInventario.addView(rowGrid)
        }
        atualizarSelecaoCorpoUI(CopilotSettings.tipoIndex.coerceAtLeast(0).coerceIn(0, 11))
        root.addView(cardInventario)

        val cardEstilo = criarCardArena(context, destaqueCiano = false)
        cardEstilo.addView(TextView(context).apply {
            text = "🎨 Paletas de Energia, Classe & Gênero"
            textSize = 12.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(tema.textPrimary())
            setPadding(0, 0, 0, dp(context, 8))
        })

        val paletaButtons = mutableListOf<TextView>()
        fun atualizarSelecaoPaletaUI(idxPaleta: Int) {
            paletaButtons.forEachIndexed { i, tv ->
                val sel = (i == idxPaleta)
                val corHex = PALETAS_CANONICAS[i].second
                tv.setTextColor(
                    when {
                        sel && tema.isLight -> Color.WHITE
                        sel -> Color.parseColor("#04101C")
                        else -> tema.textPrimary()
                    }
                )
                tv.background = GradientDrawable().apply {
                    cornerRadius = dp(context, 8).toFloat()
                    setColor(if (sel) tema.accent() else tema.bgInput())
                    setStroke(dp(context, if (sel) 2 else 1), Color.parseColor(corHex))
                }
            }
        }

        for (r in 0 until 2) {
            val rowPal = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, dp(context, 6)) }
            for (c in 0 until 3) {
                val pIdx = r * 3 + c
                val (nomePal, _) = PALETAS_CANONICAS[pIdx]
                val btnPal = TextView(context).apply {
                    text = "• $nomePal"
                    textSize = 10.5f
                    gravity = Gravity.CENTER
                    typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                    setPadding(dp(context, 6), dp(context, 7), dp(context, 6), dp(context, 7))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(2, 0, 2, 0) }
                    setOnClickListener {
                        CopilotSettings.paletaIndex = pIdx
                        previewAvatarView.aplicarAparenciaSalva()
                        previewAvatarView.invalidate()
                        onAtualizarOverlayFlutuante()
                        atualizarSelecaoPaletaUI(pIdx)
                    }
                }
                paletaButtons.add(btnPal)
                rowPal.addView(btnPal)
            }
            cardEstilo.addView(rowPal)
        }
        atualizarSelecaoPaletaUI(CopilotSettings.paletaIndex.coerceIn(0, PALETAS_CANONICAS.lastIndex))

        val rowClasses = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(context, 4), 0, dp(context, 6)) }
        val classButtons = mutableListOf<TextView>()
        fun atualizarClasseUI(ativa: String) {
            classButtons.forEach { tv ->
                val sel = (tv.text.toString() == ativa)
                AppGlobalThemeEngine.estilizarBotaoPadrao(
                    context,
                    tv,
                    if (sel) AppGlobalThemeEngine.EstiloBotaoApp.ATIVO_SELECIONADO
                    else AppGlobalThemeEngine.EstiloBotaoApp.SECUNDARIO
                )
            }
        }
        for (cls in CLASSES_EMBLEMAS) {
            val btnCls = TextView(context).apply {
                text = cls
                textSize = 10.5f
                gravity = Gravity.CENTER
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setPadding(dp(context, 4), dp(context, 7), dp(context, 4), dp(context, 7))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(2, 0, 2, 0) }
                setOnClickListener {
                    sp.edit().putString("classe_mascote_ativa", cls).apply()
                    atualizarClasseUI(cls)
                    previewAvatarView.invalidate()
                    onAtualizarOverlayFlutuante()
                    val idxCorpo = CopilotSettings.tipoIndex.coerceAtLeast(0).coerceIn(0, 11)
                    txtEquipado.text = "Equipado: ${CORPOS_CANONICOS_12[idxCorpo]} · $cls"
                }
            }
            classButtons.add(btnCls)
            rowClasses.addView(btnCls)
        }
        atualizarClasseUI(classeAtual)
        cardEstilo.addView(rowClasses)

        val rowGenero = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val btnMasc = TextView(context).apply { text = "♂ Masculino"; textSize = 11f; gravity = Gravity.CENTER; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setPadding(dp(context,8),dp(context,7),dp(context,8),dp(context,7)); layoutParams = LinearLayout.LayoutParams(0,-2,1f).apply { setMargins(2,0,2,0) } }
        val btnFem = TextView(context).apply { text = "♀ Feminino"; textSize = 11f; gravity = Gravity.CENTER; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setPadding(dp(context,8),dp(context,7),dp(context,8),dp(context,7)); layoutParams = LinearLayout.LayoutParams(0,-2,1f).apply { setMargins(2,0,2,0) } }
        fun atualizarGeneroUI(isFem: Boolean) {
            AppGlobalThemeEngine.estilizarBotaoPadrao(
                context, btnMasc,
                if (!isFem) AppGlobalThemeEngine.EstiloBotaoApp.ATIVO_SELECIONADO
                else AppGlobalThemeEngine.EstiloBotaoApp.SECUNDARIO
            )
            AppGlobalThemeEngine.estilizarBotaoPadrao(
                context, btnFem,
                if (isFem) AppGlobalThemeEngine.EstiloBotaoApp.ATIVO_SELECIONADO
                else AppGlobalThemeEngine.EstiloBotaoApp.SECUNDARIO
            )
        }
        btnMasc.setOnClickListener { sp.edit().putBoolean("mascote_feminino", false).apply(); atualizarGeneroUI(false); previewAvatarView.aplicarAparenciaSalva(); onAtualizarOverlayFlutuante() }
        btnFem.setOnClickListener { sp.edit().putBoolean("mascote_feminino", true).apply(); atualizarGeneroUI(true); previewAvatarView.aplicarAparenciaSalva(); onAtualizarOverlayFlutuante() }
        atualizarGeneroUI(sp.getBoolean("mascote_feminino", false))
        rowGenero.addView(btnMasc); rowGenero.addView(btnFem)
        cardEstilo.addView(rowGenero)
        root.addView(cardEstilo)

        val cardCantos = criarCardArena(context, destaqueCiano = false)
        cardCantos.addView(TextView(context).apply { text = "📐 Posição Ancorada na Tela (4 Cantos)"; textSize = 12.5f; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setTextColor(tema.textPrimary()); setPadding(0,0,0,dp(context,8)) })
        val cantosLista = listOf(
            "↖ Sup. Esq" to CantoTelaMascote.SUPERIOR_ESQUERDO,
            "↗ Sup. Dir" to CantoTelaMascote.SUPERIOR_DIREITO,
            "↙ Inf. Esq" to CantoTelaMascote.INFERIOR_ESQUERDO,
            "↘ Inf. Dir" to CantoTelaMascote.INFERIOR_DIREITO
        )
        val cantoButtons = mutableListOf<Pair<CantoTelaMascote, TextView>>()
        fun atualizarCantosUI(cantoAtivo: CantoTelaMascote) {
            cantoButtons.forEach { (c, tv) ->
                AppGlobalThemeEngine.estilizarBotaoPadrao(
                    context,
                    tv,
                    if (c == cantoAtivo) AppGlobalThemeEngine.EstiloBotaoApp.ATIVO_SELECIONADO
                    else AppGlobalThemeEngine.EstiloBotaoApp.SECUNDARIO
                )
            }
        }
        val rowCantos = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        for ((label, cantoEnum) in cantosLista) {
            val btnCanto = TextView(context).apply {
                text = label; textSize = 10.5f; gravity = Gravity.CENTER; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setPadding(dp(context,4), dp(context,8), dp(context,4), dp(context,8))
                layoutParams = LinearLayout.LayoutParams(0,-2,1f).apply { setMargins(2,0,2,0) }
                setOnClickListener {
                    MascotCornerAnchorController.salvarCanto(context, cantoEnum)
                    atualizarCantosUI(cantoEnum)
                    MascotOverlayService.instance?.reancorarMascoteNoCanto()
                }
            }
            cantoButtons.add(cantoEnum to btnCanto)
            rowCantos.addView(btnCanto)
        }
        atualizarCantosUI(MascotCornerAnchorController.obterCantoSalvo(context))
        cardCantos.addView(rowCantos)
        root.addView(cardCantos)

        val cardArsenal = criarCardArena(context, destaqueCiano = false)
        cardArsenal.addView(TextView(context).apply { text = "Arsenal: Roupas, Visores & Asas 3D"; textSize = 12.5f; typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD); setTextColor(tema.textPrimary()); setPadding(0,0,0,dp(context,8)) })
        fun rowSel(titulo: String, opcoes: List<Pair<String,String>>, key: String, def: String) {
            cardArsenal.addView(TextView(context).apply { text = titulo; textSize = 11f; setTextColor(tema.textSecondary()); setPadding(0,dp(context,4),0,dp(context,4)) })
            val r = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            val btns = mutableListOf<Pair<String, TextView>>()
            fun refresh(sel: String) {
                btns.forEach { (id, tv) ->
                    AppGlobalThemeEngine.estilizarBotaoPadrao(
                        context,
                        tv,
                        if (id == sel) AppGlobalThemeEngine.EstiloBotaoApp.ATIVO_SELECIONADO
                        else AppGlobalThemeEngine.EstiloBotaoApp.SECUNDARIO
                    )
                }
            }
            opcoes.forEach { (id, nome) ->
                val b = TextView(context).apply {
                    text = nome; textSize = 10f; gravity = android.view.Gravity.CENTER; typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)
                    setPadding(dp(context,4), dp(context,6), dp(context,4), dp(context,6))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(2,0,2,0) }
                    setOnClickListener { sp.edit().putString(key, id).apply(); refresh(id); previewAvatarView.invalidate(); onAtualizarOverlayFlutuante() }
                }
                btns.add(id to b); r.addView(b)
            }
            refresh(sp.getString(key, def) ?: def)
            cardArsenal.addView(r)
        }
        rowSel("Traje / Armadura", listOf("CYBER_ARMOR" to "Cyber Titan", "ARCANO_CLOAK" to "Manto Quântico", "EXO_GOLD" to "Exo Solar", "STEALTH" to "Sombra Neon"), "gear_roupa_id", "CYBER_ARMOR")
        rowSel("Cabeça / Visor", listOf("VISOR" to "Visor Holo", "COROA" to "Coroa Energia", "ANTENAS" to "Antenas", "NONE" to "Sem Visor"), "gear_cabeca_id", "VISOR")
        rowSel("Costas / Propulsão", listOf("ASAS" to "Asas 3D", "JETPACK" to "Jetpack", "CAPA" to "Capa", "NONE" to "Limpo"), "gear_costas_id", "ASAS")
        root.addView(cardArsenal)

        return root
    }

    private fun criarCardArena(context: Context, destaqueCiano: Boolean): LinearLayout {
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
