/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System - SocialCommunityCard
 * DESENVOLVEDOR & AUTOR: Henrique De Carvalho
 * CONTATO / WHATSAPP: +55 (21) 98315-8911
 * E-MAIL: rickjax123@gmail.com
 * PROPRIEDADE INTELECTUAL EXCLUSIVA - TODOS OS DIREITOS RESERVADOS
 * ============================================================================
 */

package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.seuprojeto.copilot.CopilotDesignSystem
import com.seuprojeto.copilot.domain.rpg.MasterProgressionSystem
import com.seuprojeto.copilot.services.external.SocialMultiverseBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SocialCommunityCard(
    context: Context,
    private val urlHubNuvem: String,
    private val linkDownloadApk: String = "https://github.com/apolopanda500/copilot-ultra-3d-system/releases"
) : LinearLayout(context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var jobFeed: kotlinx.coroutines.Job? = null
    private val txtObjetivoNivel: TextView
    private val txtMeuPerfil: TextView
    private val txtListaPilotos: TextView
    private val txtMuralGlobal: TextView
    private val inputApelido: EditText
    private val inputMensagemSocial: EditText

    init {
        orientation = VERTICAL
        setPadding(
            CopilotDesignSystem.dp(context, 16), 0,
            CopilotDesignSystem.dp(context, 16), CopilotDesignSystem.dp(context, 16)
        )
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        setBackgroundColor(tema.bgRoot())

        val card = CopilotDesignSystem.createCard(context)
        addView(card)

        card.addView(CopilotDesignSystem.createSectionTitle(context, "🎯 SUA COMUNIDADE"))

        // 1. Objetivo de nível real
        txtObjetivoNivel = CopilotDesignSystem.createSecondaryText(context, "Carregando objetivo…").apply {
            setTextColor(CopilotDesignSystem.COLOR_TEXT)
            textSize = 12f
        }
        card.addView(txtObjetivoNivel)

        // 2. Identidade única + compartilhamento
        txtMeuPerfil = TextView(context).apply {
            setTextColor(CopilotDesignSystem.COLOR_ULTRA)
            textSize = 11f
            typeface = Typeface.DEFAULT
            setTextColor(CopilotDesignSystem.COLOR_ULTRA)
            setPadding(0, CopilotDesignSystem.dp(context, 8), 0, CopilotDesignSystem.dp(context, 4))
        }
        card.addView(txtMeuPerfil)

        inputApelido = EditText(context).apply {
            hint = "Seu apelido público (ex: Comandante_RJ)"
            setText(SocialMultiverseBridge.obterApelido(context))
            setTextColor(tema.textPrimary())
            setHintTextColor(tema.textSecondary())
            setBackgroundColor(tema.bgInput())
            setPadding(CopilotDesignSystem.dp(context, 12), CopilotDesignSystem.dp(context, 10), CopilotDesignSystem.dp(context, 12), CopilotDesignSystem.dp(context, 10))
        }
        card.addView(inputApelido)

        card.addView(
            CopilotDesignSystem.createPrimaryButton(
                context, "💾 SALVAR APELIDO & SINCRONIZAR",
                CopilotDesignSystem.COLOR_SUCCESS
            ) {
                SocialMultiverseBridge.salvarApelido(context, inputApelido.text.toString())
                atualizarDadosNaTela()
                Toast.makeText(context, "Apelido atualizado!", Toast.LENGTH_SHORT).show()
            }
        )

        card.addView(
            CopilotDesignSystem.createPrimaryButton(
                context, "📲 COMPARTILHAR APP (LINK APK)",
                CopilotDesignSystem.COLOR_PRIMARY
            ) {
                val texto = "Baixe o Copilot Ultra 3D System e jogue comigo!\nDownload: $linkDownloadApk"
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, texto)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(Intent.createChooser(intent, "Compartilhar Copilot Ultra 3D").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            }
        )

        // 3. Pilotos online agora
        card.addView(CopilotDesignSystem.createSectionTitle(context, "🌐 ONLINE AGORA"))
        txtListaPilotos = CopilotDesignSystem.createSecondaryText(context, "Buscando jogadores online…").apply {
            typeface = Typeface.DEFAULT
            textSize = 11f
        }
        card.addView(txtListaPilotos)

        // 4. Mural ao vivo
        card.addView(CopilotDesignSystem.createSectionTitle(context, "💬 MURAL DA TURMA"))
        txtMuralGlobal = CopilotDesignSystem.createSecondaryText(context, "Nenhuma mensagem por enquanto.").apply {
            textSize = 11f
        }
        card.addView(txtMuralGlobal)

        inputMensagemSocial = EditText(context).apply {
            hint = "Escreva algo para a turma..."
            setTextColor(tema.textPrimary())
            setHintTextColor(tema.textSecondary())
            setBackgroundColor(tema.bgInput())
            setPadding(CopilotDesignSystem.dp(context, 12), CopilotDesignSystem.dp(context, 10), CopilotDesignSystem.dp(context, 12), CopilotDesignSystem.dp(context, 10))
        }
        card.addView(inputMensagemSocial)

        card.addView(
            CopilotDesignSystem.createPrimaryButton(
                context, "🚀 ENVIAR (+20 XP)",
                CopilotDesignSystem.COLOR_ULTRA
            ) {
                val msg = inputMensagemSocial.text.toString().trim()
                if (msg.isNotEmpty()) {
                    scope.launch {
                        val ok = SocialMultiverseBridge.enviarInteracao(
                            context = context,
                            urlHub = urlHubNuvem,
                            destinatarioId = "TODOS",
                            tipo = "MENSAGEM",
                            conteudo = msg
                        )
                        if (ok) {
                            inputMensagemSocial.setText("")
                            com.seuprojeto.copilot.automation.engine.UnifiedEcosystemRouter
                                .registrarEventoRealEAtualizarTudo(
                                    context,
                                    MasterProgressionSystem.EventoReal.INTERACAO_SOCIAL,
                                    "Mensagem enviada"
                                )
                            atualizarDadosNaTela()
                            Toast.makeText(context, "Mensagem enviada! (+20 XP)", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Sem conexão agora.", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        )

        atualizarDadosNaTela()
    }

    override fun onDetachedFromWindow() {
        scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        super.onDetachedFromWindow()
    }

    fun atualizarDadosNaTela() {
        val obj = MasterProgressionSystem.obterPatenteAtual(context)
        val xpAtual = MasterProgressionSystem.obterXpAtual(context)
        val meuId = SocialMultiverseBridge.obterIdUnicoUsuario(context)
        val meuApelido = SocialMultiverseBridge.obterApelido(context)

        txtObjetivoNivel.text =
            "🏆 Nível ${obj.nivel}/25 — ${obj.titulo}\n" +
            "📊 $xpAtual / ${obj.xpNecessario} XP\n" +
            "🎯 Desafio: ${obj.requisitoDesafio}"

        txtMeuPerfil.text = "Você: $meuApelido"

        jobFeed?.cancel()
        jobFeed = scope.launch {
            val feed = SocialMultiverseBridge.sincronizarFeedSocial(context, urlHubNuvem)
            withContext(Dispatchers.Main) {
                if (feed == null) {
                    txtListaPilotos.text = "Sem conexão agora."
                } else {
                    val onlineArr = feed.optJSONArray("usuarios_online")
                    if (onlineArr == null || onlineArr.length() == 0) {
                        txtListaPilotos.text = "Nenhum outro piloto online neste instante."
                    } else {
                        val sb = StringBuilder()
                        for (i in 0 until onlineArr.length()) {
                            val u = onlineArr.getJSONObject(i)
                            sb.append("● ${u.optString("apelido")} — Nível ${u.optInt("nivel")}\n")
                        }
                        txtListaPilotos.text = sb.toString().trim()
                    }

                    val muralArr = feed.optJSONArray("mural_global")
                    if (muralArr != null && muralArr.length() > 0) {
                        val sbMural = StringBuilder()
                        for (i in 0 until minOf(muralArr.length(), 5)) {
                            val m = muralArr.getJSONObject(i)
                            sbMural.append("[${m.optString("hora")}] ${m.optString("remetente_nome")}: ${m.optString("conteudo")}\n")
                        }
                        txtMuralGlobal.text = sbMural.toString().trim()
                    }
                }
            }
        }
    }
}