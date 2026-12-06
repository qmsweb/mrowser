package com.nova.browser.ui

import android.content.Context
import android.graphics.Color
import android.util.AttributeSet
import android.view.View

/**
 * A full-size black sheet whose alpha lowers the perceived brightness of everything drawn under
 * it. It is deliberately inert: no focus, no click and no touch consumption, so the D-pad and the
 * cursor keep working on the surface below.
 */
class DimOverlay @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    init {
        setBackgroundColor(Color.BLACK)
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        visibility = GONE
    }

    /**
     * [percent] is 0..[MAX_PERCENT]; 0 hides the sheet entirely (no needless overdraw), and
     * anything above it becomes a partly transparent black layer.
     */
    fun apply(percent: Int) {
        val level = percent.coerceIn(0, MAX_PERCENT)
        alpha = level / 100f
        visibility = if (level > 0) VISIBLE else GONE
    }

    companion object {
        /** The darkest the viewer may go: full black would hide the picture entirely. */
        const val MAX_PERCENT = 90
    }
}
