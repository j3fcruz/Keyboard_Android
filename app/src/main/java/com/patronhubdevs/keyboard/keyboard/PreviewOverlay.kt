package com.patronhubdevs.keyboard.keyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import com.patronhubdevs.keyboard.theme.KeyboardPalette

/**
 * Transparent view over the whole input area that draws key previews and the long-press
 * alternates panel, so previews of the top row can extend into the toolbar area.
 */
class PreviewOverlay(context: Context) : View(context) {
    private var preview: KeyboardView.KeyPreview? = null
    private var offsetX = 0f
    private var offsetY = 0f
    private var palette = KeyboardPalette.LIGHT
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val r = RectF()

    init {
        isClickable = false
        isFocusable = false
    }

    /**
     * The overlay must never decide the keyboard's height. A plain View asked to "wrap" takes
     * all the space offered, which made the IME window fill the whole screen with the keys
     * pinned to the top. Report zero unless given an exact size; FrameLayout then re-measures
     * this MATCH_PARENT child to exactly the height of the toolbar + keys.
     */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        fun size(spec: Int) = if (MeasureSpec.getMode(spec) == MeasureSpec.EXACTLY) MeasureSpec.getSize(spec) else 0
        setMeasuredDimension(size(widthMeasureSpec), size(heightMeasureSpec))
    }

    fun setPalette(p: KeyboardPalette) { palette = p; invalidate() }

    fun show(p: KeyboardView.KeyPreview?, fromView: View) {
        preview = p
        if (p != null) {
            val a = IntArray(2); val b = IntArray(2)
            fromView.getLocationInWindow(a); getLocationInWindow(b)
            offsetX = (a[0] - b[0]).toFloat(); offsetY = (a[1] - b[1]).toFloat()
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val p = preview ?: return
        val kb = RectF(p.keyBounds).apply { offset(offsetX, offsetY) }
        val corner = kb.height() * 0.18f
        if (p.alternates.isEmpty()) {
            val w = kb.width() * 1.25f; val h = kb.height() * 1.25f
            val left = (kb.centerX() - w / 2).coerceIn(0f, width - w)
            val top = maxOf(0f, kb.top - h - kb.height() * 0.08f)
            r.set(left, top, left + w, top + h)
            bubble(canvas, r, corner)
            text.color = palette.text
            text.textSize = kb.height() * 0.6f
            center(canvas, p.label, r)
            return
        }
        val g = p.geometry ?: return
        val panel = g.panel
        r.set(panel.left + offsetX - 4f, panel.top + offsetY - 4f, panel.right + offsetX + 4f, panel.bottom + offsetY + 4f)
        bubble(canvas, r, corner)
        text.textSize = g.cellHeight * 0.45f
        for (i in 0 until g.count) {
            val c = g.cell(i)
            val cr = RectF(c.left + offsetX, c.top + offsetY, c.right + offsetX, c.bottom + offsetY)
            if (i == p.selected) {
                paint.color = palette.popupSelected
                canvas.drawRoundRect(RectF(cr.left + 3f, cr.top + 3f, cr.right - 3f, cr.bottom - 3f), corner, corner, paint)
                text.color = palette.onAccent
            } else {
                text.color = palette.text
            }
            center(canvas, p.alternates[i], cr)
        }
    }

    private fun bubble(canvas: Canvas, rect: RectF, corner: Float) {
        paint.color = palette.shadow
        canvas.drawRoundRect(rect.left, rect.top + 3f, rect.right, rect.bottom + 3f, corner, corner, paint)
        paint.color = palette.popup
        canvas.drawRoundRect(rect, corner, corner, paint)
    }

    private fun center(canvas: Canvas, s: String, rect: RectF) {
        val fm = text.fontMetrics
        canvas.drawText(s, rect.centerX(), rect.centerY() - (fm.ascent + fm.descent) / 2f, text)
    }
}
