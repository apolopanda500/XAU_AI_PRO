/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Set-of-Mark Visual Grounding 2026 — 10/10)
 * ============================================================================
 */
package com.seuprojeto.copilot

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo

object SoMVisualTagger {

    data class TagMap(
        val description: String,
        val points: Map<Int, PointF>,
        val nodes: Map<Int, AccessibilityNodeInfo>
    ) {
        fun recycleAll(rootNode: AccessibilityNodeInfo? = null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return
            for (node in nodes.values) {
                if (node !== rootNode) {
                    @Suppress("DEPRECATION")
                    runCatching { node.recycle() }
                }
            }
        }
    }

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#DC2626")
        style = Paint.Style.FILL
    }
    private val txtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 20f
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    private val rectTmp = Rect()
    private val badgeTmp = RectF()

    fun buildInteractiveTagMap(rootNode: AccessibilityNodeInfo?, maxTags: Int = 120): TagMap {
        val points = LinkedHashMap<Int, PointF>()
        val nodes = LinkedHashMap<Int, AccessibilityNodeInfo>()
        val descriptionBuilder = StringBuilder()
        if (rootNode == null) return TagMap("", points, nodes)

        var currentId = 1
        var visitados = 0
        val fila = ArrayDeque<AccessibilityNodeInfo>()
        fila.add(rootNode)

        while (fila.isNotEmpty() && visitados < 600 && currentId <= maxTags) {
            val node = fila.removeFirst()
            visitados++

            var mantidoNoMapa = false
            if (node.isVisibleToUser) {
                node.getBoundsInScreen(rectTmp)
                if (rectTmp.width() > 8 && rectTmp.height() > 8 &&
                    (node.isClickable || node.isEditable)
                ) {
                    val label = node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                        ?: node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                        ?: node.className?.toString()?.substringAfterLast('.')?.takeIf { it.isNotEmpty() }
                        ?: "Elemento"

                    val cx = rectTmp.centerX()
                    val cy = rectTmp.centerY()
                    points[currentId] = PointF(cx.toFloat(), cy.toFloat())
                    nodes[currentId] = node
                    descriptionBuilder.append("[$currentId] ${label.take(60)} ($cx,$cy)\n")
                    currentId++
                    mantidoNoMapa = true
                }
            }

            if (node.isVisibleToUser) {
                for (i in 0 until node.childCount) {
                    runCatching { node.getChild(i) }.getOrNull()?.let { fila.add(it) }
                }
            }

            if (!mantidoNoMapa && node !== rootNode && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                @Suppress("DEPRECATION")
                runCatching { node.recycle() }
            }
        }

        while (fila.isNotEmpty()) {
            val restante = fila.removeFirst()
            if (restante !== rootNode && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                @Suppress("DEPRECATION")
                runCatching { restante.recycle() }
            }
        }

        return TagMap(descriptionBuilder.toString(), points, nodes)
    }

    fun annotateBitmapWithTags(
        original: Bitmap,
        tagMap: Map<Int, PointF>,
        scaleFactor: Float = 0.5f
    ): Bitmap {
        val base = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && original.config == Bitmap.Config.HARDWARE) {
            original.copy(Bitmap.Config.ARGB_8888, true)
        } else {
            original.copy(Bitmap.Config.ARGB_8888, true)
        } ?: return original

        val w = base.width.toFloat()
        val h = base.height.toFloat()
        if (w <= 0f || h <= 0f || tagMap.isEmpty()) return base

        val canvas = Canvas(base)
        val halfW = 20f
        val halfH = 14f

        for ((id, point) in tagMap) {
            val cx = (point.x * scaleFactor).coerceIn(halfW + 2f, (w - halfW - 2f).coerceAtLeast(halfW + 2f))
            val cy = (point.y * scaleFactor).coerceIn(halfH + 2f, (h - halfH - 2f).coerceAtLeast(halfH + 2f))
            badgeTmp.set(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
            canvas.drawRoundRect(badgeTmp, 5f, 5f, bgPaint)
            canvas.drawText(id.toString(), cx, cy + 7f, txtPaint)
        }
        return base
    }
}
