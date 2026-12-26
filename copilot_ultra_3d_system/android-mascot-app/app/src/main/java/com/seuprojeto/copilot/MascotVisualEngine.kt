/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Motor Visual do Mascote — 10/10)
 * ============================================================================
 */

package com.seuprojeto.copilot

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.TextView
import io.github.sceneview.math.Position
import io.github.sceneview.math.Rotation
import io.github.sceneview.math.Scale

class MascotVisualEngine(
    context: Context,
    private val container: FrameLayout,
    val avatarView: MascotAvatarView,
    private val onExpandWindow: (() -> Unit)? = null
) {
    private val appContext = context.applicationContext
    val activeNode: MascotPose = avatarView.pose
    val baseScale: Float = 0.60f

    private val mainHandler = Handler(Looper.getMainLooper())

    private fun rodarNaMain(acao: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) acao() else mainHandler.post(acao)
    }
    private val historicoEmojis = ArrayDeque<String>()

    fun emojiVivo(candidatos: List<String>): String {
        if (candidatos.isEmpty()) return "✨"
        val disponiveis = candidatos.filter { it !in historicoEmojis }
        val escolhido = if (disponiveis.isNotEmpty()) disponiveis.random() else candidatos.random()
        if (historicoEmojis.size >= 8) historicoEmojis.removeLast()
        historicoEmojis.addFirst(escolhido)
        return escolhido
    }

    fun applySkin(skin: RpgMascotSkin, onLoaded: (() -> Unit)? = null) {
        val executar = Runnable {
            avatarView.baseScale = baseScale
            avatarView.setSkin(skin)
            activeNode.scale = Scale(1f, 1f, 1f)
            activeNode.rotation = Rotation(0f, 0f, 0f)
            activeNode.position = Position(0f, 0f, 0f)
            activeNode.playAnimation("Idle", 1f, true)
            avatarView.invalidate()
            spawnEmojiReaction(skin.powerEmoji)
            onLoaded?.invoke()
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            executar.run()
        } else {
            mainHandler.post(executar)
        }
    }

    fun playIdleSafely(node: MascotPose? = activeNode) {
        node?.playAnimation("Idle", 1f, true)
        avatarView.olhosFechados = false
        avatarView.humor = "neutro"
        avatarView.invalidate()
    }

    fun scaled(factor: Float): Scale = Scale(factor, factor, factor)

    @Suppress("UNUSED_PARAMETER")
    fun syncSkinWithCurrentMode(mode: CopilotMode) {
        avatarView.aplicarAparenciaSalva()
        avatarView.olhosFechados = false
        avatarView.humor = "neutro"
    }

    fun cycleNextSkinInCurrentMode(): RpgMascotSkin {
        CopilotSettings.init(appContext)
        val tipos = TiposMascote.entries
        val atual = CopilotSettings.tipoIndex
        val base = if (atual >= 0) atual else {
            val nivel = MascotGamerProgression.getStats(appContext).level.coerceIn(1, 10)
            ((nivel - 1) * (tipos.size - 1) / 9).coerceIn(0, tipos.size - 1)
        }
        val novo = ((base + 1) % tipos.size + tipos.size) % tipos.size
        CopilotSettings.tipoIndex = novo
        avatarView.aplicarAparenciaSalva()
        spawnEmojiReaction("👕")
        return MascotRpgEngine.getCurrentSkin(appContext, CopilotCoreState.currentMode)
    }

    fun syncGender(gender: MascotGender) {
        MascotRpgEngine.setGender(appContext, gender)
        syncSkinWithCurrentMode(CopilotCoreState.currentMode)
    }

    fun cycleNextNormalSkin(): String = cycleNextSkinInCurrentMode().title

    fun spawnEmojiReaction(emoji: String) {
        if (Looper.myLooper() != Looper.getMainLooper()) { mainHandler.post { spawnEmojiReaction(emoji) }; return }
        if (!container.isAttachedToWindow || container.width == 0 || container.height == 0) return
        runCatching { onExpandWindow?.invoke() }

        val emojiView = TextView(appContext).apply {
            text = emoji
            textSize = 46f
            setShadowLayer(9f, 0f, 4f, Color.BLACK)
        }

        val lp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            leftMargin = ((container.width / 2) - 42).coerceAtLeast(0)
            topMargin = (container.height * 0.30f).toInt().coerceAtLeast(0)
        }

        container.addView(emojiView, lp)

        val moveUp = ObjectAnimator.ofFloat(emojiView, "translationY", 0f, -280f)
        val fadeOut = ObjectAnimator.ofFloat(emojiView, "alpha", 1f, 0f)
        val scaleX = ObjectAnimator.ofFloat(emojiView, "scaleX", 0.6f, 1.35f, 1.0f)
        val scaleY = ObjectAnimator.ofFloat(emojiView, "scaleY", 0.6f, 1.35f, 1.0f)
        val wobble = ObjectAnimator.ofFloat(emojiView, "rotation", -18f, 16f, -10f, 6f, -2f, 0f)

        AnimatorSet().apply {
            playTogether(moveUp, fadeOut, scaleX, scaleY, wobble)
            duration = 2_650L
            interpolator = DecelerateInterpolator()
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    runCatching { container.removeView(emojiView) }
                }
            })
            start()
        }
        mainHandler.postDelayed({ runCatching { container.removeView(emojiView) } }, 3_000L)
    }

    fun moveToBezier(targetX: Float, targetY: Float, onEnd: (() -> Unit)? = null) {
        if (Looper.myLooper() != Looper.getMainLooper()) { mainHandler.post { moveToBezier(targetX, targetY, onEnd) }; return }
        val view = avatarView
        val path = Path().apply {
            moveTo(view.x, view.y)
            quadTo(
                (view.x + targetX) / 2f,
                view.y - 120f,
                targetX,
                targetY
            )
        }
        ObjectAnimator.ofFloat(view, View.X, View.Y, path).apply {
            duration = 420L
            interpolator = AccelerateDecelerateInterpolator()
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    onEnd?.invoke()
                }
            })
            start()
        }
    }

    fun reactToBodyTouch(relativeY: Float) {
        avatarView.acenar(1200L)
        avatarView.squashAndStretch()
        val funEmojisTopo = listOf("\u2764\uFE0F", "\uD83D\uDE0D", "\u2B50", "\u2728", "\uD83D\uDC98")
        val funEmojisPeito = listOf("\uD83C\uDF99\uFE0F", "\uD83C\uDFA4", "\uD83D\uDC43", "\uD83D\uDC41\uFE0F", "\uD83D\uDDE3\uFE0F")
        val funEmojisPernas = listOf("\u26A1", "\uD83E\uDD38", "\uD83D\uDD25", "\uD83D\uDCAA", "\uD83D\uDC9B")
        when {
            relativeY < 0.35f -> {
                spawnEmojiReaction(emojiVivo(funEmojisTopo))
                activeNode.rotation = Rotation(10f, 20f, 0f)
                avatarView.humor = "aberto"
            }
            relativeY <= 0.70f -> {
                spawnEmojiReaction(emojiVivo(funEmojisPeito))
                activeNode.rotation = Rotation(0f, -15f, 0f)
                avatarView.humor = "neutro"
            }
            else -> {
                spawnEmojiReaction(emojiVivo(funEmojisPernas))
                activeNode.position = Position(0f, -0.35f, 0f)
                avatarView.humor = "aberto"
            }
        }
        avatarView.invalidate()

        mainHandler.postDelayed({
            activeNode.rotation = Rotation(0f, 0f, 0f)
            activeNode.position = Position(0f, 0f, 0f)
            avatarView.humor = "neutro"
            avatarView.invalidate()
        }, 900L)
    }

    fun playWave() {
        if (Looper.myLooper() != Looper.getMainLooper()) { mainHandler.post { playWave() }; return }
        mainHandler.removeCallbacksAndMessages(null)
        spawnEmojiReaction("👋")
        avatarView.acenar(1600L)
        activeNode.rotation = Rotation(10f, 28f, 0f)
        mainHandler.postDelayed({ activeNode.rotation = Rotation(10f, -28f, 0f) }, 180L)
        mainHandler.postDelayed({ activeNode.rotation = Rotation(10f, 28f, 0f) }, 360L)
        mainHandler.postDelayed({ activeNode.rotation = Rotation(0f, 0f, 0f) }, 620L)
    }

    fun playDance() {
        if (Looper.myLooper() != Looper.getMainLooper()) { mainHandler.post { playDance() }; return }
        mainHandler.removeCallbacksAndMessages(null)
        spawnEmojiReaction("💃")
        avatarView.acenar(2400L)
        var count = 0
        val tick = object : Runnable {
            override fun run() {
                count += 1
                val lado = if (count % 2 == 0) 18f else -18f
                val z = (Math.sin(count * 0.9) * 10.0).toFloat()
                activeNode.rotation = Rotation(22f, lado, z)
                if (count < 10) mainHandler.postDelayed(this, 140L)
                else activeNode.rotation = Rotation(0f, 0f, 0f)
            }
        }
        mainHandler.post(tick)
    }

    fun playBow() {
        if (Looper.myLooper() != Looper.getMainLooper()) { mainHandler.post { playBow() }; return }
        spawnEmojiReaction("🙇")
        activeNode.rotation = Rotation(55f, 0f, 0f)
        mainHandler.postDelayed({ activeNode.rotation = Rotation(0f, 0f, 0f) }, 620L)
    }

    fun playJump() {
        if (Looper.myLooper() != Looper.getMainLooper()) { mainHandler.post { playJump() }; return }
        spawnEmojiReaction("🦘")
        avatarView.squashAndStretch()
        mainHandler.postDelayed({ avatarView.squashAndStretch() }, 240L)
        mainHandler.postDelayed({ avatarView.squashAndStretch() }, 480L)
    }

    fun playSpin() {
        if (Looper.myLooper() != Looper.getMainLooper()) { mainHandler.post { playSpin() }; return }
        mainHandler.removeCallbacksAndMessages(null)
        spawnEmojiReaction("🌀")
        val base = activeNode.scale
        val big = Scale(base.x * 1.25f, base.y * 1.25f, base.z * 1.25f)
        val frames = 12
        for (i in 0..frames) {
            mainHandler.postDelayed({
                val t = i / frames.toFloat()
                val angulo = t * 360f
                val flip = if (t < 0.5f) t * 2f else (1f - t) * 2f
                activeNode.rotation = Rotation(0f, angulo, if (t < 0.5f) 12f * flip else -12f * flip)
                activeNode.scale = Scale(
                    base.x + (big.x - base.x) * flip,
                    base.y + (big.y - base.y) * flip,
                    base.z + (big.z - base.z) * flip
                )
                avatarView.invalidate()
            }, i * 45L)
        }
        mainHandler.postDelayed({
            activeNode.rotation = Rotation(0f, 0f, 0f)
            activeNode.scale = base
            avatarView.invalidate()
        }, frames * 45L + 60L)
    }

    fun playEmojiRain() {
        val chuva = listOf("🎉", "✨", "💖", "🌟", "💫", "⭐", "🥳", "💛", "💜", "💙", "🎊", "😄")
        for (i in 0 until 10) {
            mainHandler.postDelayed({ spawnEmojiReaction(emojiVivo(chuva)) }, i * 140L)
        }
        avatarView.squashAndStretch()
    }

    fun playTransformUltra() {
        if (Looper.myLooper() != Looper.getMainLooper()) { mainHandler.post { playTransformUltra() }; return }
        mainHandler.removeCallbacksAndMessages(null)
        spawnEmojiReaction("⚡")
        val base = activeNode.scale
        val cargas = listOf(0.85f, 0.72f, 0.85f, 0.72f, 0.9f)
        cargas.forEachIndexed { i, f ->
            mainHandler.postDelayed({
                activeNode.scale = Scale(base.x * f, base.y * f, base.z * f)
                activeNode.rotation = Rotation(0f, 0f, if (i % 2 == 0) 8f else -8f)
                avatarView.invalidate()
            }, i * 100L)
        }
        val passos = 16
        for (i in 0..passos) {
            mainHandler.postDelayed({
                val t = i / passos.toFloat()
                val angulo = t * 720f
                val pico = if (t < 0.5f) t * 2f else (1f - t) * 2f
                val mult = 1f + 0.6f * pico
                activeNode.rotation = Rotation(if (pico > 0.5f) 25f else 0f, angulo, 0f)
                activeNode.scale = Scale(base.x * mult, base.y * mult, base.z * mult)
                avatarView.invalidate()
            }, 500L + i * 70L)
        }
        mainHandler.postDelayed({
            spawnEmojiReaction("👑")
            listOf("👑", "✨", "🌟", "💛", "👑", "💫", "✨", "⭐").forEachIndexed { i, e ->
                mainHandler.postDelayed({ spawnEmojiReaction(e) }, i * 130L)
            }
            activeNode.rotation = Rotation(0f, 0f, 0f)
            activeNode.scale = Scale(base.x * 1.1f, base.y * 1.1f, base.z * 1.1f)
            avatarView.invalidate()
        }, 1700L)
        mainHandler.postDelayed({
            activeNode.scale = base
            avatarView.invalidate()
        }, 3200L)
    }

    fun encerrar() {
        mainHandler.removeCallbacksAndMessages(null)
    }
}
