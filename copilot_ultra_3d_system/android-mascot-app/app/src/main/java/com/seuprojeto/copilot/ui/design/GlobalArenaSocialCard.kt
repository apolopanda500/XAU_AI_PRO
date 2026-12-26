package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.seuprojeto.copilot.CopilotDesignSystem
import com.seuprojeto.copilot.automation.engine.V7HyperModules
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import com.seuprojeto.copilot.domain.rpg.MasterProgressionSystem
import com.seuprojeto.copilot.services.external.SocialMultiverseBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Card da Aba Nucleo: Ranking Global ao vivo, Criar/Entrar em Cla,
 * Desafio PvP assincrono e Backup Zero-Knowledge na nuvem.
 */
class GlobalArenaSocialCard(
    context: Context,
    private val urlHubNuvem: String
) : LinearLayout(context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val rankingHeader: LinearLayout
    private val rankingContainer: LinearLayout
    private val inputNomeCla: EditText
    private val inputAlvoDuelo: EditText
    private val inputMetaDuelo: EditText

    init {
        orientation = VERTICAL
        val card = CopilotDesignSystem.createCard(context)
        addView(card)

        card.addView(CopilotDesignSystem.createSectionTitle(context, "RANKING GLOBAL AO VIVO"))

        rankingHeader = criarCabecalhoRanking(context)
        rankingContainer = LinearLayout(context).apply { orientation = VERTICAL }
        card.addView(rankingHeader)
        card.addView(rankingContainer)

        card.addView(
            CopilotDesignSystem.createButton(
                context, "ATUALIZAR RANKING", CopilotDesignSystem.Tone.NEUTRAL, true, true
            ) { atualizarRanking() }
        )

        card.addView(CopilotDesignSystem.createSectionTitle(context, "SEU ESQUADRÃO"))
        inputNomeCla = criarCampo(context, "Nome do esquadrão")
        card.addView(inputNomeCla)
        card.addView(
            CopilotDesignSystem.createButton(
                context, "CRIAR / ENTRAR (+100 XP)", CopilotDesignSystem.Tone.NEUTRAL, true, true
            ) {
                val tag = inputNomeCla.text.toString().trim()
                if (tag.isNotEmpty()) {
                    scope.launch {
                        val ok = postJson(
                            "/v7/cla/criar",
                            JSONObject().apply {
                                put("nome_cla", tag)
                                put("lider_id", SocialMultiverseBridge.obterIdUnicoUsuario(context))
                                put("lider_nome", SocialMultiverseBridge.obterApelido(context))
                            }
                        )
                        if (ok) {
                            Toast.makeText(context, "Você entrou no esquadrão!", Toast.LENGTH_SHORT).show()
                            atualizarRanking()
                        } else {
                            Toast.makeText(context, "Não deu para entrar agora.", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        )

        card.addView(CopilotDesignSystem.createSectionTitle(context, "DESAFIOS"))
        inputAlvoDuelo = criarCampo(context, "Nome do rival")
        card.addView(inputAlvoDuelo)
        inputMetaDuelo = criarCampo(context, "Qual é o desafio?")
        card.addView(inputMetaDuelo)
        card.addView(
            CopilotDesignSystem.createButton(
                context, "DESAFIAR (+50 XP)", CopilotDesignSystem.Tone.PRIMARY, true, true
            ) {
                val alvo = inputAlvoDuelo.text.toString().trim().uppercase()
                val meta = inputMetaDuelo.text.toString().trim()
                if (alvo.isNotEmpty() && meta.isNotEmpty()) {
                    scope.launch {
                        val ok = postJson(
                            "/v7/duelo/desafiar",
                            JSONObject().apply {
                                put("desafiante_id", SocialMultiverseBridge.obterIdUnicoUsuario(context))
                                put("desafiante_nome", SocialMultiverseBridge.obterApelido(context))
                                put("alvo_id", alvo)
                                put("meta_descricao", meta)
                                put("xp_apostado", 50)
                            }
                        )
                        if (ok) {
                            inputMetaDuelo.setText("")
                            runCatching {
                                MasterProgressionSystem.registrarEvento(
                                    context,
                                    MasterProgressionSystem.EventoReal.INTERACAO_SOCIAL
                                )
                            }
                            Toast.makeText(context, "Desafio enviado!", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Não deu para enviar.", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        )

        // Backup fica exclusivamente na aba Ajustes (sem duplicar aqui).

        atualizarRanking()
    }

    fun atualizarRanking() {
        scope.launch {
            val json = getJson("/v7/ranking")
            withContext(Dispatchers.Main) {
                val arr = json?.optJSONArray("ranking_top_20")
                rankingContainer.removeAllViews()
                if (arr == null || arr.length() == 0) {
                    val tema = AppGlobalThemeEngine.obterTemaAtual(context)
                    rankingContainer.addView(
                        TextView(context).apply {
                            text = "Ninguém no ranking ainda."
                            textSize = 12f
                            typeface = Typeface.DEFAULT
                            setTextColor(tema.textSecondary())
                            setPadding(12, 12, 12, 12)
                        }
                    )
                    return@withContext
                }
                for (i in 0 until arr.length()) {
                    val item = arr.getJSONObject(i)
                    val pos = i + 1
                    rankingContainer.addView(criarLinhaRanking(context, pos, item))
                }
            }
        }
    }

    private fun criarCabecalhoRanking(ctx: Context): LinearLayout = LinearLayout(ctx).apply {
        val tema = AppGlobalThemeEngine.obterTemaAtual(ctx)
        orientation = LinearLayout.HORIZONTAL
        setPadding(10, 8, 10, 8)
        background = CopilotDesignSystem.createCard(ctx).background
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            setMargins(0, 0, 0, 2)
        }
        fun cel(texto: String, weight: Float, cor: Int): TextView = TextView(ctx).apply {
            text = texto
            textSize = 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(cor)
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, weight)
        }
        addView(cel("#", 0.5f, tema.accent()))
        addView(cel("JOGADOR", 2.6f, tema.textSecondary()))
        addView(cel("NÍVEL", 0.8f, tema.textSecondary()))
        addView(cel("XP", 1.4f, tema.textSecondary()))
        addView(cel("ESQUADRÃO", 1.6f, tema.textSecondary()))
    }

    private fun criarLinhaRanking(ctx: Context, pos: Int, item: JSONObject): LinearLayout =
        LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(10, 7, 10, 7)
            val tema = AppGlobalThemeEngine.obterTemaAtual(ctx)
            val fundo = if (pos % 2 == 0) tema.bgCard() else tema.bgInput()
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                cornerRadius = CopilotDesignSystem.dp(ctx, 8).toFloat()
                setColor(fundo)
                setStroke(1, tema.borderCard())
            }
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, 2, 0, 2)
            }
            val corPos = when (pos) {
                1 -> Color.parseColor(if (tema.isLight) "#B45309" else "#FFD600")
                2 -> Color.parseColor(if (tema.isLight) "#475569" else "#C0C0C0")
                3 -> Color.parseColor(if (tema.isLight) "#B45309" else "#CD7F32")
                else -> tema.accent()
            }
            fun cel(texto: String, weight: Float, cor: Int, bold: Boolean = false): TextView =
                TextView(ctx).apply {
                    text = texto
                    textSize = 11.5f
                    typeface = if (bold) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT
                    setTextColor(cor)
                    layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, weight)
                    maxLines = 1
                }
            addView(cel(if (pos <= 3) listOf("①", "②", "③")[pos - 1] else "$pos", 0.5f, corPos, true))
            addView(cel(item.optString("apelido", "piloto"), 2.6f, tema.textPrimary(), true))
            addView(cel("${item.optInt("nivel", 1)}", 0.8f, if (tema.isLight) Color.parseColor("#6D28D9") else Color.parseColor("#7C4DFF")))
            addView(cel("${item.optInt("xp", 0)}", 1.4f, if (tema.isLight) Color.parseColor("#15803D") else Color.parseColor("#00E676")))
            addView(cel(item.optString("cla", "—"), 1.6f, tema.accent()))
        }

    private fun criarCampo(context: Context, dica: String): EditText {
        val tema = AppGlobalThemeEngine.obterTemaAtual(context)
        return EditText(context).apply {
            hint = dica
            setTextColor(tema.textPrimary())
            setHintTextColor(tema.textSecondary())
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = CopilotDesignSystem.dp(context, 8).toFloat()
                setColor(tema.bgInput())
                setStroke(1, tema.borderCard())
            }
            setPadding(24, 18, 24, 18)
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, 4, 0, 6)
            }
        }
    }

    private suspend fun getJson(path: String): JSONObject? = withContext(Dispatchers.IO) {
        try {
            val conn = (URL("${urlHubNuvem.trimEnd('/')}$path").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 8000
            }
            if (conn.responseCode in 200..299) {
                SafeReadingGuard.parseJsonSeguro(
                    conn.inputStream.bufferedReader().use { it.readText() }
                )
            } else null
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun postJson(path: String, body: JSONObject): Boolean = withContext(Dispatchers.IO) {
        try {
            val conn = (URL("${urlHubNuvem.trimEnd('/')}$path").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 6000
                readTimeout = 8000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            conn.responseCode in 200..299
        } catch (_: Exception) {
            false
        }
    }

    override fun onDetachedFromWindow() {
        scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        super.onDetachedFromWindow()
    }
}
