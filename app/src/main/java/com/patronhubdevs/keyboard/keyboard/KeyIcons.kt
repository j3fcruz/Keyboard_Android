package com.patronhubdevs.keyboard.keyboard

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.patronhubdevs.keyboard.ime.EnterAction
import com.patronhubdevs.keyboard.ime.ShiftState

/** Small line icons drawn directly on the canvas (no bitmap or font dependency). */
object KeyIcons {
    private val path = Path()
    private val rect = RectF()

    private fun stroke(p: Paint, color: Int, w: Float) {
        p.reset(); p.isAntiAlias = true; p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND
        p.color = color; p.strokeWidth = w
    }

    fun shift(c: Canvas, cx: Float, cy: Float, s: Float, state: ShiftState, color: Int, p: Paint) {
        stroke(p, color, s * 0.09f)
        val h = s * 0.5f
        path.reset()
        path.moveTo(cx, cy - h * 0.9f)
        path.lineTo(cx + h * 0.85f, cy)
        path.lineTo(cx + h * 0.38f, cy)
        path.lineTo(cx + h * 0.38f, cy + h * 0.6f)
        path.lineTo(cx - h * 0.38f, cy + h * 0.6f)
        path.lineTo(cx - h * 0.38f, cy)
        path.lineTo(cx - h * 0.85f, cy)
        path.close()
        if (state != ShiftState.OFF) {
            p.style = Paint.Style.FILL_AND_STROKE
        }
        c.drawPath(path, p)
        if (state == ShiftState.LOCKED) {
            p.style = Paint.Style.STROKE
            c.drawLine(cx - h * 0.4f, cy + h * 0.95f, cx + h * 0.4f, cy + h * 0.95f, p)
        }
    }

    fun backspace(c: Canvas, cx: Float, cy: Float, s: Float, color: Int, p: Paint) {
        stroke(p, color, s * 0.08f)
        val w = s * 0.5f; val h = s * 0.32f
        path.reset()
        path.moveTo(cx - w, cy)
        path.lineTo(cx - w * 0.45f, cy - h)
        path.lineTo(cx + w, cy - h)
        path.lineTo(cx + w, cy + h)
        path.lineTo(cx - w * 0.45f, cy + h)
        path.close()
        c.drawPath(path, p)
        val x = cx + w * 0.28f; val d = h * 0.42f
        c.drawLine(x - d, cy - d, x + d, cy + d, p)
        c.drawLine(x - d, cy + d, x + d, cy - d, p)
    }

    fun enter(c: Canvas, cx: Float, cy: Float, s: Float, action: EnterAction, color: Int, p: Paint) {
        stroke(p, color, s * 0.09f)
        val h = s * 0.42f
        when (action) {
            EnterAction.SEARCH -> {
                c.drawCircle(cx - h * 0.15f, cy - h * 0.15f, h * 0.5f, p)
                c.drawLine(cx + h * 0.22f, cy + h * 0.22f, cx + h * 0.7f, cy + h * 0.7f, p)
            }
            EnterAction.SEND -> {
                path.reset()
                path.moveTo(cx - h * 0.8f, cy - h * 0.75f)
                path.lineTo(cx + h * 0.85f, cy)
                path.lineTo(cx - h * 0.8f, cy + h * 0.75f)
                path.lineTo(cx - h * 0.45f, cy)
                path.close()
                c.drawPath(path, p)
            }
            EnterAction.DONE -> {
                path.reset()
                path.moveTo(cx - h * 0.7f, cy)
                path.lineTo(cx - h * 0.2f, cy + h * 0.5f)
                path.lineTo(cx + h * 0.75f, cy - h * 0.5f)
                c.drawPath(path, p)
            }
            EnterAction.GO, EnterAction.NEXT -> arrow(c, cx, cy, h, 1f, p)
            EnterAction.PREVIOUS -> arrow(c, cx, cy, h, -1f, p)
            EnterAction.NONE -> {
                path.reset()
                path.moveTo(cx + h * 0.7f, cy - h * 0.7f)
                path.lineTo(cx + h * 0.7f, cy + h * 0.1f)
                path.lineTo(cx - h * 0.75f, cy + h * 0.1f)
                c.drawPath(path, p)
                path.reset()
                path.moveTo(cx - h * 0.35f, cy - h * 0.3f)
                path.lineTo(cx - h * 0.75f, cy + h * 0.1f)
                path.lineTo(cx - h * 0.35f, cy + h * 0.5f)
                c.drawPath(path, p)
            }
        }
    }

    private fun arrow(c: Canvas, cx: Float, cy: Float, h: Float, dir: Float, p: Paint) {
        c.drawLine(cx - dir * h * 0.75f, cy, cx + dir * h * 0.75f, cy, p)
        path.reset()
        path.moveTo(cx + dir * h * 0.2f, cy - h * 0.55f)
        path.lineTo(cx + dir * h * 0.75f, cy)
        path.lineTo(cx + dir * h * 0.2f, cy + h * 0.55f)
        c.drawPath(path, p)
    }

    fun emoji(c: Canvas, cx: Float, cy: Float, s: Float, color: Int, p: Paint) {
        stroke(p, color, s * 0.075f)
        val r = s * 0.4f
        c.drawCircle(cx, cy, r, p)
        rect.set(cx - r * 0.5f, cy - r * 0.35f, cx + r * 0.5f, cy + r * 0.55f)
        c.drawArc(rect, 20f, 140f, false, p)
        p.style = Paint.Style.FILL
        c.drawCircle(cx - r * 0.35f, cy - r * 0.25f, r * 0.1f, p)
        c.drawCircle(cx + r * 0.35f, cy - r * 0.25f, r * 0.1f, p)
    }

    fun globe(c: Canvas, cx: Float, cy: Float, s: Float, color: Int, p: Paint) {
        stroke(p, color, s * 0.07f)
        val r = s * 0.4f
        c.drawCircle(cx, cy, r, p)
        rect.set(cx - r * 0.45f, cy - r, cx + r * 0.45f, cy + r)
        c.drawOval(rect, p)
        c.drawLine(cx - r, cy, cx + r, cy, p)
    }

    fun clipboard(c: Canvas, cx: Float, cy: Float, s: Float, color: Int, p: Paint) {
        stroke(p, color, s * 0.075f)
        val w = s * 0.32f; val h = s * 0.42f
        rect.set(cx - w, cy - h * 0.8f, cx + w, cy + h)
        c.drawRoundRect(rect, s * 0.06f, s * 0.06f, p)
        rect.set(cx - w * 0.45f, cy - h, cx + w * 0.45f, cy - h * 0.6f)
        c.drawRoundRect(rect, s * 0.04f, s * 0.04f, p)
        c.drawLine(cx - w * 0.5f, cy - h * 0.05f, cx + w * 0.5f, cy - h * 0.05f, p)
        c.drawLine(cx - w * 0.5f, cy + h * 0.4f, cx + w * 0.2f, cy + h * 0.4f, p)
    }

    fun settings(c: Canvas, cx: Float, cy: Float, s: Float, color: Int, p: Paint) {
        stroke(p, color, s * 0.075f)
        val r = s * 0.27f
        c.drawCircle(cx, cy, r, p)
        c.drawCircle(cx, cy, r * 0.38f, p)
        for (i in 0 until 8) {
            val a = Math.toRadians(i * 45.0)
            val x1 = cx + (r * Math.cos(a)).toFloat(); val y1 = cy + (r * Math.sin(a)).toFloat()
            val x2 = cx + (r * 1.42f * Math.cos(a)).toFloat(); val y2 = cy + (r * 1.42f * Math.sin(a)).toFloat()
            c.drawLine(x1, y1, x2, y2, p)
        }
    }

    fun hide(c: Canvas, cx: Float, cy: Float, s: Float, color: Int, p: Paint) {
        stroke(p, color, s * 0.08f)
        val h = s * 0.3f
        path.reset()
        path.moveTo(cx - h, cy - h * 0.4f)
        path.lineTo(cx, cy + h * 0.5f)
        path.lineTo(cx + h, cy - h * 0.4f)
        c.drawPath(path, p)
    }

    fun close(c: Canvas, cx: Float, cy: Float, s: Float, color: Int, p: Paint) {
        stroke(p, color, s * 0.08f)
        val d = s * 0.25f
        c.drawLine(cx - d, cy - d, cx + d, cy + d, p)
        c.drawLine(cx - d, cy + d, cx + d, cy - d, p)
    }
}
