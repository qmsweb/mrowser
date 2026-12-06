package com.nova.browser.ui

import android.app.AlertDialog
import android.content.Context
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import com.nova.browser.R
import java.util.Locale

/**
 * The one screen-dimming dialog, shared by the native player, the page controls and (through the
 * same value model) the channel panel. The SeekBar takes focus on opening, so the remote's
 * LEFT/RIGHT changes the level immediately; each step is reported through [onChanged] for live
 * persistence.
 */
object DimDialog {

    /** Shows the picker for a current 0..90 level. Returns the dialog so a caller may dismiss it. */
    fun show(context: Context, current: Int, onChanged: (Int) -> Unit): AlertDialog {
        val builder = AlertDialog.Builder(context)
        // The custom panel must come from the themed context, or the dialog's own styles are lost.
        val themed = builder.context
        val density = themed.resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        val box = LinearLayout(themed).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(2), dp(6), dp(2), dp(2))
        }

        val value = TextView(themed).apply {
            text = valueLabel(themed, current)
            setTextColor(themed.getColor(R.color.accent))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
            // Tabular figures keep the value from shifting while the bar moves.
            fontFeatureSettings = "tnum"
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        val bar = SeekBar(themed).apply {
            max = DimOverlay.MAX_PERCENT
            progress = current.coerceIn(0, DimOverlay.MAX_PERCENT)
            // A TV remote should not need twenty presses for the whole range.
            keyProgressIncrement = STEP
            isFocusable = true
            setPadding(dp(8), dp(10), dp(8), dp(10))
        }

        val hint = TextView(themed).apply {
            text = themed.getString(R.string.dim_hint)
            setTextColor(themed.getColor(R.color.text_secondary))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dp(4), dp(10), dp(4), 0)
        }

        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val level = progress.coerceIn(0, DimOverlay.MAX_PERCENT)
                value.text = valueLabel(themed, level)
                onChanged(level)
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        box.addView(value, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        box.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        box.addView(hint, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val dialog = builder
            .setTitle(R.string.dim_title)
            .setView(box)
            .setPositiveButton(R.string.close, null)
            .create()
        dialog.setOnShowListener { bar.requestFocus() }
        dialog.show()
        // requestFocus before the window is attached can no-op; the posted call is the real one.
        bar.post { if (dialog.isShowing) bar.requestFocus() }
        return dialog
    }

    /** "NN%" with Western digits whatever the app's locale is. */
    private fun valueLabel(context: Context, percent: Int): String =
        String.format(Locale.US, context.getString(R.string.dim_value), percent.coerceIn(0, DimOverlay.MAX_PERCENT))

    private const val STEP = 5
}
