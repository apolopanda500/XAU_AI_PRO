package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.seuprojeto.copilot.CopilotSettings
import com.seuprojeto.copilot.MascotClass
import com.seuprojeto.copilot.MascotWardrobe

/**
 * ClassAndEmblemVisualOverlay
 *
 * Identidade de Classe/Emblema SEM círculos: versões anteriores desenhavam um anel
 * externo, 6 partículas orbitando e um medalhão no peito. Nas capturas reais isso
 * aparecia como "círculos em volta do mascote" e como um selo tipo "proibido".
 * Agora só um glifo pequeno, na cor da classe, preserva a identidade visual.
 * Sincroniza com `CopilotSettings.classe`. NAO mexe em guardas nem em toques.
 */
object ClassAndEmblemVisualOverlay {

    private val paintEmblema = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = android.graphics.Typeface.DEFAULT_BOLD
    }

    fun classeAtual(context: Context): MascotClass = MascotWardrobe.byId(CopilotSettings.classe)

    /** Salva classe visual + persiste + (o chamador deve invalidate + atualizarAparenciaAoVivo). */
    fun definirClasseVisual(context: Context, nomeOuIdClasse: String) {
        val id = MascotClass.entries.firstOrNull {
            it.id.equals(nomeOuIdClasse, true) || it.rotulo.equals(nomeOuIdClasse, true)
        }?.id ?: nomeOuIdClasse
        try { CopilotSettings.init(context); CopilotSettings.classe = id } catch (_: Exception) {}
    }

    @Volatile private var cacheEmblemaOverride: String? = null
    @Volatile private var cacheEmblemaCarregado = false

    fun definirEmblemaVisual(context: Context, iconeEmblema: String, corHexEmblema: String? = null) {
        val prefs = context.getSharedPreferences("copilot_emblem_override", Context.MODE_PRIVATE).edit()
            .putString("icone", iconeEmblema)
        if (!corHexEmblema.isNullOrBlank()) prefs.putString("cor", corHexEmblema)
        prefs.apply()
        cacheEmblemaOverride = iconeEmblema.ifBlank { null }
        cacheEmblemaCarregado = true
    }

    /** Desenha apenas o glifo da classe no peito — sem anel, sem partículas, sem medalhão. */
    fun desenharClasseEEmblemaNoMascote(
        context: Context,
        canvas: Canvas,
        cx: Float,
        cy: Float,
        escala: Float,
        @Suppress("UNUSED_PARAMETER") tempoSegundos: Float
    ) {
        val classe = classeAtual(context)
        val glifo = (emblemaOverride(context) ?: classe.emblema).take(2)
        if (glifo.isBlank()) return

        paintEmblema.color = classe.cor
        paintEmblema.alpha = 205
        paintEmblema.textSize = (10f * escala).coerceIn(8f, 22f)
        canvas.drawText(glifo, cx, cy + 27f * escala, paintEmblema)
        paintEmblema.alpha = 255
    }

    private fun emblemaOverride(context: Context): String? {
        if (cacheEmblemaCarregado) return cacheEmblemaOverride
        val lido = try {
            context.getSharedPreferences("copilot_emblem_override", Context.MODE_PRIVATE)
                .getString("icone", null)?.ifBlank { null }
        } catch (_: Exception) { null }
        cacheEmblemaOverride = lido
        cacheEmblemaCarregado = true
        return lido
    }
}
