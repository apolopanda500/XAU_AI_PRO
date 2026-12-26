/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System - MasterProgressionCard
 * DESENVOLVEDOR & AUTOR: Henrique De Carvalho
 * CONTATO / WHATSAPP: +55 (21) 98315-8911
 * E-MAIL: rickjax123@gmail.com
 * PROPRIEDADE INTELECTUAL EXCLUSIVA - TODOS OS DIREITOS RESERVADOS
 * ============================================================================
 */

package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.graphics.Typeface
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.seuprojeto.copilot.CopilotDesignSystem
import com.seuprojeto.copilot.configuracoes.GlobalLocalizationEngine
import com.seuprojeto.copilot.domain.rpg.MasterProgressionSystem

class MasterProgressionCard(
    context: Context,
    private val onEstadoAlterado: () -> Unit = {}
) : LinearLayout(context) {

    init {
        orientation = VERTICAL
        renderizarConteudo()
    }

    fun renderizarConteudo() {
        removeAllViews()

        val card = CopilotDesignSystem.createCard(context)
        addView(card)

        card.addView(
            CopilotDesignSystem.createSectionTitle(
                context,
                GlobalLocalizationEngine.texto("TITULO_CONQUISTAS")
            )
        )

        val patente = MasterProgressionSystem.obterPatenteAtual(context)
        val xp = MasterProgressionSystem.obterXpAtual(context)
        val tituloAtivo = MasterProgressionSystem.obterTituloAtivo(context)

        // 1. Resumo da Patente
        val txtResumo = CopilotDesignSystem.createPrimaryText(context, "").apply {
            textSize = 12f
            typeface = Typeface.DEFAULT
            text =
                "⭐ Nível ${patente.nivel}/25 — ${patente.titulo}\n" +
                "👑 Título Equipado: [$tituloAtivo]\n" +
                "📊 XP Atual: $xp / ${patente.xpNecessario} XP\n" +
                "🎯 Desafio: ${patente.requisitoDesafio}"
        }
        card.addView(txtResumo)

        // 2. Títulos desbloqueados (grid compacto)
        card.addView(CopilotDesignSystem.createSectionTitle(context, "👑 TÍTULOS DESBLOQUEADOS (TOQUE PARA EQUIPAR)"))
        val gradeTitulos = CopilotDesignSystem.createGridRow(context, 2)
        MasterProgressionSystem.listarTitulosDesbloqueados(context).forEach { titulo ->
            val equipado = titulo == tituloAtivo
            val btn = CopilotDesignSystem.createPrimaryButton(
                context,
                if (equipado) "✅ $titulo" else titulo,
                if (equipado) CopilotDesignSystem.COLOR_ULTRA else CopilotDesignSystem.COLOR_SURFACE_ALT
            ) {
                MasterProgressionSystem.equiparTitulo(context, titulo)
                renderizarConteudo()
                onEstadoAlterado()
            }
            (btn as? TextView)?.let {
                AppGlobalThemeEngine.estilizarBotaoPadrao(
                    context,
                    it,
                    if (equipado) AppGlobalThemeEngine.EstiloBotaoApp.ATIVO_SELECIONADO else AppGlobalThemeEngine.EstiloBotaoApp.SECUNDARIO
                )
            }
            gradeTitulos.addView(btn)
        }
        card.addView(gradeTitulos)

        // 3. Habilidades (máx. 3 equipadas)
        card.addView(CopilotDesignSystem.createSectionTitle(context, "⚡ HABILIDADES ATIVAS (MÁX. 3)"))
        val nivelAtual = MasterProgressionSystem.obterNivel(context)
        val equipadas = MasterProgressionSystem.obterHabilidadesEquipadas(context)

        MasterProgressionSystem.HABILIDADES.forEach { sk ->
            val liberada = nivelAtual >= sk.nivelMinimo
            val ativa = sk.id in equipadas
            val rotulo = when {
                !liberada -> "🔒 Nvl ${sk.nivelMinimo}"
                ativa -> "✅ ATIVA"
                else -> "🔓 Liberada"
            }
            card.addView(
                CopilotDesignSystem.createPrimaryButton(
                    context,
                    "$rotulo — ${sk.nome}",
                    when {
                        !liberada -> CopilotDesignSystem.COLOR_SURFACE_ALT
                        ativa -> CopilotDesignSystem.COLOR_SUCCESS
                        else -> CopilotDesignSystem.COLOR_SURFACE
                    }
                ) {
                    when {
                        !liberada -> Toast.makeText(context, "Alcance o Nível ${sk.nivelMinimo} primeiro!", Toast.LENGTH_SHORT).show()
                        !MasterProgressionSystem.alternarHabilidadeEquipada(context, sk.id) ->
                            Toast.makeText(context, "Limite de 3 habilidades ativas!", Toast.LENGTH_SHORT).show()
                        else -> { renderizarConteudo(); onEstadoAlterado() }
                    }
                }
            )
        }

        // 4. Conquistas auditáveis
        card.addView(CopilotDesignSystem.createSectionTitle(context, "🏆 CONQUISTAS REAIS"))
        val desbloqueadas = MasterProgressionSystem.obterIdsConquistasDesbloqueadas(context)
        val conquistasTxt = StringBuilder()
        MasterProgressionSystem.CONQUISTAS.forEach { c ->
            val atual = MasterProgressionSystem.obterValorContador(context, c.contadorKey)
            val status = if (c.id in desbloqueadas) "✅" else "⏳ ($atual/${c.metaNumerica})"
            conquistasTxt.append("$status ${c.nome} — +${c.bonusXp} XP [${c.tituloRecompensa}]\n")
        }
        card.addView(
            CopilotDesignSystem.createSecondaryText(context, conquistasTxt.toString().trim()).apply {
                typeface = Typeface.MONOSPACE
                textSize = 11f
            }
        )
    }
}