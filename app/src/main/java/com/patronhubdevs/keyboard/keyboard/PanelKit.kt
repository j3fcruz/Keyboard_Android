package com.patronhubdevs.keyboard.keyboard

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.widget.TextView
import com.patronhubdevs.keyboard.theme.KeyboardPalette

/** Small helpers for the programmatic emoji / clipboard panels. */
object PanelKit {
    fun dp(context: Context, v: Float): Int = (v * context.resources.displayMetrics.density).toInt()

    fun rounded(color: Int, radiusPx: Float): GradientDrawable =
        GradientDrawable().apply { setColor(color); cornerRadius = radiusPx }

    fun chip(context: Context, label: String, palette: KeyboardPalette, filled: Boolean = false): TextView =
        TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(if (filled) palette.onAccent else palette.text)
            val h = dp(context, 14f); val v = dp(context, 8f)
            setPadding(h, v, h, v)
            background = rounded(if (filled) palette.accent else palette.functionalKey, dp(context, 18f).toFloat())
            isClickable = true
        }
}
