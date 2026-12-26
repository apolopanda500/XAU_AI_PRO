package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.os.Build
import android.view.View
import android.view.WindowManager

enum class CantoTelaMascote(val id: String, val nome: String) {
    INFERIOR_DIREITO("INF_DIR", "Inf. Direito"),
    INFERIOR_ESQUERDO("INF_ESQ", "Inf. Esquerdo"),
    SUPERIOR_DIREITO("SUP_DIR", "Sup. Direito"),
    SUPERIOR_ESQUERDO("SUP_ESQ", "Sup. Esquerdo");

    val ehEsquerda: Boolean get() = this == INFERIOR_ESQUERDO || this == SUPERIOR_ESQUERDO
    val ehTopo: Boolean get() = this == SUPERIOR_ESQUERDO || this == SUPERIOR_DIREITO
}

/**
 * MascotCornerAnchorController
 *
 * Mascote parado/discreto num canto (nao passeia sozinho atrapalhando leitura),
 * respeita margens REAIS do sistema (status bar, barra de navegacao, recorte),
 * opacidade serena em repouso, desperta ao ser acionado.
 *
 * v12.1.0:
 *  - Margens calculadas por WindowInsets (nunca mais 104dp/84dp chutados, que
 *    deixavam o mascote "quase" no canto e flutuando no meio da tela).
 *  - Ancoragem usa o tamanho BASE da janela: balao/nuvem nao desloca o mascote
 *    do canto (era a origem do "salto" ao falar perto da borda).
 *  - Arrastar e soltar escolhe o canto MAIS PROXIMO de onde o dedo soltou e
 *    persiste essa escolha (antes voltava sempre ao canto salvo anteriormente).
 */
object MascotCornerAnchorController {

    private const val PREFS = "copilot_corner_anchor_v13"
    private const val ALPHA_REPOUSO = 0.85f

    /** Respiro visual entre o mascote e a borda util da tela. */
    private const val MARGEM_DP = 10f

    /**
     * Faixa reservada acima da barra de navegacao inferior para o mascote nao
     * cobrir a barra de abas do app (Nucleo/Arena/Terminal/Mercado/Ajustes).
     */
    private const val MARGEM_INFERIOR_EXTRA_DP = 96f

    fun obterCantoSalvo(context: Context): CantoTelaMascote {
        val id = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString("canto_ativo", CantoTelaMascote.INFERIOR_DIREITO.id)
        return CantoTelaMascote.entries.firstOrNull { it.id == id } ?: CantoTelaMascote.INFERIOR_DIREITO
    }

    fun salvarCanto(context: Context, canto: CantoTelaMascote) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString("canto_ativo", canto.id).apply()
    }

    private fun limitesReais(windowManager: WindowManager): Pair<Int, Int> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = windowManager.currentWindowMetrics.bounds
            return b.width() to b.height()
        }
        @Suppress("DEPRECATION")
        val dm = android.util.DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(dm)
        return dm.widthPixels to dm.heightPixels
    }

    /**
     * Insets reais (topo/rodape) que o mascote NAO pode invadir:
     * status bar, barra de navegacao/gestos e recorte de tela.
     * Fallback por recursos do sistema quando WindowInsets nao estiver acessivel.
     */
    private fun insetsVerticais(context: Context, windowManager: WindowManager): Pair<Int, Int> {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val wi = windowManager.currentWindowMetrics.windowInsets
                val tipos = android.view.WindowInsets.Type.systemBars() or
                    android.view.WindowInsets.Type.displayCutout()
                val i = wi.getInsets(tipos)
                return i.top to i.bottom
            }
        } catch (_: Throwable) {}
        return try {
            val res = context.resources
            val idTop = res.getIdentifier("status_bar_height", "dimen", "android")
            val idBottom = res.getIdentifier("navigation_bar_height", "dimen", "android")
            val topo = if (idTop > 0) res.getDimensionPixelSize(idTop)
            else (24f * res.displayMetrics.density).toInt()
            val base = if (idBottom > 0) res.getDimensionPixelSize(idBottom)
            else (48f * res.displayMetrics.density).toInt()
            topo to base
        } catch (_: Throwable) {
            0 to 0
        }
    }

    /** Margens efetivas: (lateral, topo, base) em pixels. */
    private fun margens(context: Context, windowManager: WindowManager): Triple<Int, Int, Int> {
        val density = context.resources.displayMetrics.density
        val respiro = (MARGEM_DP * density).toInt().coerceAtLeast(6)
        val (insetTopo, insetBase) = insetsVerticais(context, windowManager)
        val extraBase = (MARGEM_INFERIOR_EXTRA_DP * density).toInt()
        val lateral = respiro
        val topo = (insetTopo + respiro).coerceAtLeast(respiro)
        val base = (insetBase + extraBase + respiro).coerceAtLeast(respiro)
        return Triple(lateral, topo, base)
    }

    /**
     * Calcula (x, y) final do canto pedido.
     *
     * @param larguraBase/alturaBase tamanho canonico do mascote. Informe o
     * tamanho base quando a janela estiver expandida por balao; 0 usa o
     * tamanho atual do layoutParams.
     */
    fun calcularDestino(
        context: Context,
        windowManager: WindowManager,
        layoutParams: WindowManager.LayoutParams,
        canto: CantoTelaMascote,
        larguraBase: Int = 0,
        alturaBase: Int = 0
    ): Pair<Int, Int> {
        val (sw, sh) = limitesReais(windowManager)
        val (margemH, margemTopo, margemBase) = margens(context, windowManager)

        val w = (if (larguraBase > 0) larguraBase else layoutParams.width).coerceAtLeast(1)
        val h = (if (alturaBase > 0) alturaBase else layoutParams.height).coerceAtLeast(1)

        val maxX = (sw - w).coerceAtLeast(0)
        val maxY = (sh - h).coerceAtLeast(0)

        val targetX = if (canto.ehEsquerda) margemH else (sw - w - margemH)
        val targetY = if (canto.ehTopo) margemTopo else (sh - h - margemBase)

        return targetX.coerceIn(0, maxX) to targetY.coerceIn(0, maxY)
    }

    /** Retorna o canto geometricamente mais proximo do centro atual do mascote. */
    fun cantoMaisProximo(
        context: Context,
        windowManager: WindowManager,
        layoutParams: WindowManager.LayoutParams,
        larguraBase: Int = 0,
        alturaBase: Int = 0
    ): CantoTelaMascote {
        val w = (if (larguraBase > 0) larguraBase else layoutParams.width).coerceAtLeast(1)
        val h = (if (alturaBase > 0) alturaBase else layoutParams.height).coerceAtLeast(1)
        val centroX = layoutParams.x + w / 2
        val centroY = layoutParams.y + h / 2
        var melhor = CantoTelaMascote.INFERIOR_DIREITO
        var melhorDist = Long.MAX_VALUE
        for (c in CantoTelaMascote.entries) {
            val (tx, ty) = calcularDestino(context, windowManager, layoutParams, c, w, h)
            val dx = (centroX - (tx + w / 2)).toLong()
            val dy = (centroY - (ty + h / 2)).toLong()
            val d = dx * dx + dy * dy
            if (d < melhorDist) { melhorDist = d; melhor = c }
        }
        return melhor
    }

    fun ancorarNoCanto(
        context: Context,
        windowManager: WindowManager,
        rootContainer: View,
        layoutParams: WindowManager.LayoutParams,
        canto: CantoTelaMascote = obterCantoSalvo(context),
        larguraBase: Int = 0,
        alturaBase: Int = 0
    ) {
        val (targetX, targetY) = calcularDestino(
            context, windowManager, layoutParams, canto, larguraBase, alturaBase
        )

        rootContainer.translationX = 0f
        rootContainer.translationY = 0f
        rootContainer.alpha = ALPHA_REPOUSO

        // Evita updateViewLayout redundante (era uma das causas do "tremidinho" no canto).
        if (layoutParams.x == targetX && layoutParams.y == targetY) return

        layoutParams.x = targetX
        layoutParams.y = targetY
        try { windowManager.updateViewLayout(rootContainer, layoutParams) } catch (_: Exception) {}
    }

    /**
     * Ancora no canto mais proximo da posicao atual e PERSISTE a escolha.
     * Usado ao soltar o arraste: o mascote "gruda" no canto natural.
     */
    fun ancorarNoCantoMaisProximo(
        context: Context,
        windowManager: WindowManager,
        rootContainer: View,
        layoutParams: WindowManager.LayoutParams,
        larguraBase: Int = 0,
        alturaBase: Int = 0
    ): CantoTelaMascote {
        val canto = cantoMaisProximo(context, windowManager, layoutParams, larguraBase, alturaBase)
        try { salvarCanto(context, canto) } catch (_: Exception) {}
        ancorarNoCanto(context, windowManager, rootContainer, layoutParams, canto, larguraBase, alturaBase)
        return canto
    }

    /** 100% presenca + animacao expressiva quando o usuario aciona (voz/toque/comando/notificacao). */
    fun despertarAoAcionar(rootContainer: View) {
        try {
            rootContainer.animate().cancel()
            rootContainer.animate()
                .alpha(1.0f).scaleX(1.06f).scaleY(1.06f).setDuration(180L)
                .withEndAction { rootContainer.animate().scaleX(1.0f).scaleY(1.0f).setDuration(160L).start() }
                .start()
            // Volta ao modo discreto logo após a resposta, sem ficar vigiando a tela.
            rootContainer.postDelayed({
                try {
                    rootContainer.animate().alpha(ALPHA_REPOUSO).setDuration(260L).start()
                } catch (_: Exception) {}
            }, 1800L)
        } catch (_: Exception) {}
    }
}
