/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (ScrollView Estável — 10/10)
 * ============================================================================
 */

package com.seuprojeto.copilot

import android.content.Context
import android.graphics.Rect
import android.util.AttributeSet
import android.view.View
import android.widget.EditText
import android.widget.ScrollView

class StableScrollView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : ScrollView(context, attrs, defStyleAttr) {

    init {
        isVerticalScrollBarEnabled = true
        // Evita NPE de ScrollBarDrawable.mutate() observado no SM-A057M (R9XY1016R6V)
        isScrollbarFadingEnabled = true
    }

    override fun requestChildFocus(child: View?, focused: View?) {
        if (focused == null || focused is EditText) {
            super.requestChildFocus(child, focused)
        }
    }

    override fun requestChildRectangleOnScreen(child: View, rectangle: Rect, immediate: Boolean): Boolean {
        return if (child is EditText || findFocus() is EditText) {
            super.requestChildRectangleOnScreen(child, rectangle, immediate)
        } else {
            false
        }
    }
}
