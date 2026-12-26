/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Motor de Partículas — 10/10)
 * ============================================================================
 * Auto-pausa o loop quando não há partículas ativas (zero gasto em repouso)
 * e limpa automaticamente os callbacks em onDetachedFromWindow().
 * ============================================================================
 */
package com.seuprojeto.copilot

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class MascotParticleView(context: Context) : View(context) {

    data class Particle(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var life: Float,
        val maxLife: Float,
        val color: Int,
        val size: Float,
        val tipo: Tipo
    )

    enum class Tipo { ESTRELA, CORACAO, FOGO, CONFETE, FUMACA, BRILHO }

    private val particles = ArrayList<Particle>(64)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val handler = Handler(Looper.getMainLooper())
    private var running = false
    private var lastFrameElapsedMs = 0L

    private val tick = object : Runnable {
        override fun run() {
            if (!running || !isAttachedToWindow) {
                running = false
                return
            }
            val now = SystemClock.elapsedRealtime()
            val dt = if (lastFrameElapsedMs == 0L) 0.016f
            else ((now - lastFrameElapsedMs) / 1000f).coerceIn(0.004f, 0.05f)
            lastFrameElapsedMs = now

            update(dt)
            invalidate()

            if (particles.isEmpty()) {
                running = false
                lastFrameElapsedMs = 0L
            } else {
                handler.postDelayed(this, 16L)
            }
        }
    }

    fun iniciar() {
        if (running || particles.isEmpty()) return
        running = true
        lastFrameElapsedMs = SystemClock.elapsedRealtime()
        handler.post(tick)
    }

    fun parar() {
        running = false
        lastFrameElapsedMs = 0L
        handler.removeCallbacks(tick)
    }

    override fun onDetachedFromWindow() {
        parar()
        particles.clear()
        super.onDetachedFromWindow()
    }

    fun emitir(cx: Float, cy: Float, tipo: Tipo, quantidade: Int = 20) {
        if (particles.size > 180) {
            particles.subList(0, particles.size - 150).clear()
        }
        repeat(quantidade.coerceIn(1, 60)) {
            val ang = Random.nextFloat() * Math.PI.toFloat() * 2f
            val vel = 2f + Random.nextFloat() * 6f
            val cor = when (tipo) {
                Tipo.ESTRELA -> Color.parseColor("#FCD34D")
                Tipo.CORACAO -> Color.parseColor("#EC4899")
                Tipo.FOGO -> Color.parseColor("#EF4444")
                Tipo.CONFETE -> CORES_CONFETE.random()
                Tipo.FUMACA -> Color.parseColor("#94A3B8")
                Tipo.BRILHO -> Color.WHITE
            }
            particles.add(
                Particle(
                    x = cx,
                    y = cy,
                    vx = cos(ang) * vel,
                    vy = sin(ang) * vel - 2f,
                    life = 1f,
                    maxLife = 0.6f + Random.nextFloat() * 0.6f,
                    color = cor,
                    size = 2f + Random.nextFloat() * 4f,
                    tipo = tipo
                )
            )
        }
        iniciar()
    }

    private fun update(dt: Float) {
        val step = dt * 60f
        val it = particles.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.x += p.vx * step
            p.y += p.vy * step
            p.vy += 0.15f * step
            p.life -= dt / p.maxLife
            if (p.life <= 0f) it.remove()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (particles.isEmpty()) return
        for (p in particles) {
            paint.color = p.color
            paint.alpha = (p.life * 255).toInt().coerceIn(0, 255)
            when (p.tipo) {
                Tipo.ESTRELA -> {
                    canvas.save()
                    canvas.translate(p.x, p.y)
                    canvas.rotate(p.life * 360f)
                    val s = p.size
                    canvas.drawRect(-s, -s / 4f, s, s / 4f, paint)
                    canvas.drawRect(-s / 4f, -s, s / 4f, s, paint)
                    canvas.restore()
                }
                else -> canvas.drawCircle(p.x, p.y, p.size, paint)
            }
        }
    }

    fun explodir(cx: Float, cy: Float, tipo: Tipo = Tipo.CONFETE) = emitir(cx, cy, tipo, 30)
    fun estrelas(cx: Float, cy: Float) = emitir(cx, cy, Tipo.ESTRELA, 15)
    fun fogo(cx: Float, cy: Float) = emitir(cx, cy, Tipo.FOGO, 25)
    fun coracoes(cx: Float, cy: Float) = emitir(cx, cy, Tipo.CORACAO, 12)

    companion object {
        private val CORES_CONFETE = intArrayOf(
            Color.parseColor("#38BDF8"),
            Color.parseColor("#22C55E"),
            Color.parseColor("#F59E0B"),
            Color.parseColor("#EC4899")
        )
    }
}
