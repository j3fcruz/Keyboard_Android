package com.patronhubdevs.keyboard.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityNodeProvider
import com.patronhubdevs.keyboard.ime.EnterAction
import com.patronhubdevs.keyboard.ime.ShiftState
import com.patronhubdevs.keyboard.theme.KeyboardPalette
import java.util.Locale

/**
 * Draws a [KeyboardLayout] and turns touches into key events. A single custom view keeps
 * startup fast and memory low compared with one view per key.
 */
@SuppressLint("ViewConstructor")
class KeyboardView(context: Context) : View(context) {

    interface Listener {
        fun onKeyDown(key: Key)
        fun onKey(key: Key)
        /** Long-press alternate (accented letter, digit, symbol) chosen. */
        fun onAlternate(text: String)
        /** Fired repeatedly while backspace is held; [word] once held long. */
        fun onBackspaceRepeat(word: Boolean)
        fun onSpaceLongPress()
        /** Space-bar drag: positive moves the cursor right. */
        fun onCursorDrag(steps: Int)
        fun onPreview(state: KeyPreview?)
    }

    /** What the overlay should draw above the keyboard; coordinates are in this view. */
    data class KeyPreview(
        val keyBounds: RectF,
        val label: String,
        val alternates: List<String> = emptyList(),
        val selected: Int = -1,
        /** Present when [alternates] is shown; shared with hit-testing. */
        val geometry: AlternatesGeometry? = null,
    )

    private class PlacedKey(val key: Key, val bounds: RectF)

    private class Tracker(val placed: PlacedKey, val downX: Float) {
        val token = Any()
        var alternatesShown = false
        var geometry: AlternatesGeometry? = null
        var selected = 0
        var cursorDragging = false
        var dragAnchorX = 0f
        var repeats = 0
        var cancelled = false
    }

    var listener: Listener? = null

    private var layout: KeyboardLayout? = null
    private val placed = ArrayList<PlacedKey>()
    private val trackers = HashMap<Int, Tracker>()
    private val handler = Handler(Looper.getMainLooper())

    private var palette = KeyboardPalette.LIGHT
    private var shift = ShiftState.OFF
    private var enterAction = EnterAction.NONE
    private var borders = true
    private var radiusPx = dp(8f)
    private var popupsEnabled = true
    private var hintsEnabled = true
    /** Space available above this view inside the preview overlay (the toolbar height). */
    var topHeadroomPx: Float = 0f

    var rowHeightPx: Int = dp(52f).toInt()
        set(value) { if (field != value) { field = value; requestLayout() } }

    /** Virtual accessibility node per key (KB-02). */
    private val accessibility = VirtualViewAccessibility(
        this,
        object : VirtualViewAccessibility.Items {
            override fun count(): Int = placed.size
            override fun bounds(id: Int, out: Rect) { placed[id].bounds.roundOut(out) }
            override fun label(id: Int): CharSequence = KeyDescriptions.describe(placed[id].key, shift, enterAction)
            override fun at(x: Float, y: Float): Int = keyAt(x, y)?.let { placed.indexOf(it) } ?: -1
            override fun activate(id: Int) {
                val key = placed.getOrNull(id)?.key ?: return
                listener?.onKeyDown(key)
                listener?.onKey(key)
            }
        },
        liftToType = true,
    )

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    override fun getAccessibilityNodeProvider(): AccessibilityNodeProvider = accessibility

    override fun dispatchHoverEvent(event: MotionEvent): Boolean =
        accessibility.onHover(event) || super.dispatchHoverEvent(event)

    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gap = dp(3f)
    private val vGap = dp(5f)
    private val padTop = dp(4f)
    private val padBottom = dp(6f)

    fun setKeyboard(newLayout: KeyboardLayout) {
        cancelAll()
        layout = newLayout
        placeKeys()
        requestLayout()
        invalidate()
        accessibility.onItemsChanged()
    }

    fun setShiftState(state: ShiftState) { if (shift != state) { shift = state; invalidate(); accessibility.onItemsChanged() } }
    fun setEnterAction(action: EnterAction) { if (enterAction != action) { enterAction = action; invalidate(); accessibility.onItemsChanged() } }

    fun setAppearance(p: KeyboardPalette, keyBorders: Boolean, radiusDp: Float, popups: Boolean, hints: Boolean) {
        palette = p; borders = keyBorders; radiusPx = dp(radiusDp); popupsEnabled = popups; hintsEnabled = hints
        setBackgroundColor(p.background)
        invalidate()
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val rows = layout?.rows?.size ?: 4
        setMeasuredDimension(w, (padTop + padBottom).toInt() + rows * rowHeightPx)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) { placeKeys(); accessibility.onItemsChanged() }

    private fun placeKeys() {
        placed.clear()
        val l = layout ?: return
        val w = width.toFloat()
        if (w <= 0f) return
        val side = dp(3f)
        var top = padTop
        for (row in l.rows) {
            val unit = (w - side * 2) / row.totalWeight
            var x = side + row.sidePadding * unit
            for (key in row.keys) {
                val kw = key.weight * unit
                placed += PlacedKey(key, RectF(x + gap, top + vGap / 2, x + kw - gap, top + rowHeightPx - vGap / 2))
                x += kw
            }
            top += rowHeightPx
        }
    }

    // ---- drawing ---------------------------------------------------------------------

    override fun onDraw(canvas: Canvas) {
        val pressed = trackers.values.map { it.placed }.toSet()
        for (pk in placed) drawKey(canvas, pk, pk in pressed)
    }

    private fun isFunctional(t: KeyType) = t != KeyType.CHAR && t != KeyType.SPACE && t != KeyType.ENTER

    private fun drawKey(canvas: Canvas, pk: PlacedKey, isPressed: Boolean) {
        val b = pk.bounds
        val key = pk.key
        val fill = when {
            key.type == KeyType.ENTER -> palette.accent
            isPressed -> palette.keyPressed
            isFunctional(key.type) -> palette.functionalKey
            else -> palette.key
        }
        if (borders) {
            keyPaint.style = Paint.Style.FILL
            keyPaint.color = palette.shadow
            canvas.drawRoundRect(b.left, b.top + dp(1f), b.right, b.bottom + dp(1f), radiusPx, radiusPx, keyPaint)
        }
        keyPaint.style = Paint.Style.FILL
        keyPaint.color = if (key.type == KeyType.ENTER && isPressed) blend(palette.accent, palette.text) else fill
        if (borders || key.type == KeyType.ENTER || isPressed) {
            canvas.drawRoundRect(b, radiusPx, radiusPx, keyPaint)
        }
        val cx = b.centerX(); val cy = b.centerY()
        val iconSize = minOf(b.height(), b.width()) * 0.62f
        val fg = if (key.type == KeyType.ENTER) palette.onAccent else palette.text
        when (key.type) {
            KeyType.SHIFT -> KeyIcons.shift(canvas, cx, cy, iconSize, shift, fg, iconPaint)
            KeyType.BACKSPACE -> KeyIcons.backspace(canvas, cx, cy, iconSize, fg, iconPaint)
            KeyType.ENTER -> KeyIcons.enter(canvas, cx, cy, iconSize, enterAction, fg, iconPaint)
            KeyType.EMOJI -> KeyIcons.emoji(canvas, cx, cy, iconSize, fg, iconPaint)
            KeyType.LANGUAGE -> KeyIcons.globe(canvas, cx, cy, iconSize, fg, iconPaint)
            KeyType.SPACE -> if (key.label.isNotEmpty()) {
                textPaint.typeface = Typeface.DEFAULT
                textPaint.textSize = b.height() * 0.28f
                textPaint.color = palette.hint
                drawCentered(canvas, key.label, cx, cy)
            }
            KeyType.MODE_SYMBOLS, KeyType.MODE_SYMBOLS_ALT, KeyType.MODE_LETTERS -> {
                textPaint.typeface = Typeface.DEFAULT_BOLD
                textPaint.textSize = b.height() * 0.3f
                textPaint.color = fg
                drawCentered(canvas, key.label, cx, cy)
            }
            KeyType.CHAR -> {
                val label = displayLabel(key)
                textPaint.typeface = Typeface.DEFAULT
                textPaint.textSize = b.height() * if (label.length > 1) 0.34f else 0.42f
                textPaint.color = fg
                drawCentered(canvas, label, cx, cy)
                val hint = key.hint
                if (hintsEnabled && hint != null) {
                    textPaint.textSize = b.height() * 0.22f
                    textPaint.color = palette.hint
                    canvas.drawText(hint, b.right - b.width() * 0.2f, b.top + b.height() * 0.3f, textPaint)
                }
            }
        }
    }

    private fun drawCentered(canvas: Canvas, text: String, cx: Float, cy: Float) {
        val fm = textPaint.fontMetrics
        canvas.drawText(text, cx, cy - (fm.ascent + fm.descent) / 2f, textPaint)
    }

    private fun blend(a: Int, b: Int): Int {
        fun ch(c: Int, s: Int) = (c shr s) and 0xFF
        fun mix(s: Int) = (ch(a, s) * 0.8f + ch(b, s) * 0.2f).toInt() shl s
        return (0xFF shl 24) or mix(16) or mix(8) or mix(0)
    }

    private fun upper(): Boolean = shift != ShiftState.OFF

    fun displayLabel(key: Key): String =
        if (upper() && key.label.length == 1 && Character.isLetter(key.label[0])) key.label.uppercase(Locale.ROOT) else key.label

    private fun displayAlt(s: String): String =
        if (upper() && s.length == 1 && Character.isLetter(s[0])) s.uppercase(Locale.ROOT) else s

    // ---- touch -----------------------------------------------------------------------

    private fun keyAt(x: Float, y: Float): PlacedKey? {
        var best: PlacedKey? = null
        var bestD = Float.MAX_VALUE
        for (pk in placed) {
            val b = pk.bounds
            val dx = when { x < b.left -> b.left - x; x > b.right -> x - b.right; else -> 0f }
            val dy = when { y < b.top -> b.top - y; y > b.bottom -> y - b.bottom; else -> 0f }
            val d = dx * dx + dy * dy
            if (d < bestD) { bestD = d; best = pk }
        }
        return if (bestD <= dp(24f) * dp(24f)) best else null
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val idx = e.actionIndex
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                // Fast typists roll: a new finger completes the previous key immediately.
                for (id in trackers.keys.toList()) {
                    val t = trackers[id] ?: continue
                    if (!t.alternatesShown && !t.cursorDragging && t.placed.key.type == KeyType.CHAR) release(id, commit = true)
                }
                down(e.getPointerId(idx), e.getX(idx), e.getY(idx))
            }
            MotionEvent.ACTION_MOVE -> for (i in 0 until e.pointerCount) move(e.getPointerId(i), e.getX(i), e.getY(i))
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> release(e.getPointerId(idx), commit = true)
            MotionEvent.ACTION_CANCEL -> cancelAll()
        }
        return true
    }

    private fun down(id: Int, x: Float, y: Float) {
        val pk = keyAt(x, y) ?: return
        val t = Tracker(pk, x)
        trackers[id] = t
        listener?.onKeyDown(pk.key)
        when (pk.key.type) {
            KeyType.BACKSPACE -> {
                listener?.onKey(pk.key)
                schedule(t, REPEAT_START_MS) { repeatBackspace(id) }
            }
            KeyType.SPACE -> schedule(t, LONG_PRESS_MS * 2) {
                val tr = trackers[id]
                if (tr != null && !tr.cursorDragging) { tr.cancelled = true; listener?.onSpaceLongPress(); release(id, false) }
            }
            KeyType.CHAR -> {
                showPreview(t)
                if (pk.key.alternates.isNotEmpty()) schedule(t, LONG_PRESS_MS) { showAlternates(id) }
            }
            else -> Unit
        }
        invalidate()
    }

    private fun repeatBackspace(id: Int) {
        val t = trackers[id] ?: return
        t.repeats++
        listener?.onBackspaceRepeat(word = t.repeats > WORD_DELETE_AFTER)
        listener?.onKeyDown(t.placed.key)
        schedule(t, if (t.repeats > WORD_DELETE_AFTER) REPEAT_WORD_MS else REPEAT_MS) { repeatBackspace(id) }
    }

    private fun move(id: Int, x: Float, y: Float) {
        val t = trackers[id] ?: return
        val key = t.placed.key
        if (t.alternatesShown) {
            val g = t.geometry ?: return
            val sel = g.indexAt(x, y)
            if (sel != t.selected) { t.selected = sel; showAlternatesPreview(t) }
            return
        }
        if (key.type == KeyType.SPACE) {
            val step = dp(14f)
            if (!t.cursorDragging && kotlin.math.abs(x - t.downX) > dp(18f)) {
                t.cursorDragging = true
                t.dragAnchorX = x
                handler.removeCallbacksAndMessages(t.token)
            }
            if (t.cursorDragging) {
                val steps = ((x - t.dragAnchorX) / step).toInt()
                if (steps != 0) { listener?.onCursorDrag(steps); t.dragAnchorX += steps * step }
            }
        }
    }

    private fun release(id: Int, commit: Boolean) {
        val t = trackers.remove(id) ?: return
        handler.removeCallbacksAndMessages(t.token)
        if (commit && !t.cancelled && !t.cursorDragging) {
            val key = t.placed.key
            when {
                t.alternatesShown -> key.alternates.getOrNull(t.selected)?.let { listener?.onAlternate(displayAlt(it)) }
                key.type == KeyType.BACKSPACE -> Unit // acted on press
                else -> listener?.onKey(key)
            }
        }
        if (trackers.isEmpty()) listener?.onPreview(null) else trackers.values.lastOrNull()?.let { showPreview(it) }
        invalidate()
    }

    fun cancelAll() {
        handler.removeCallbacksAndMessages(null)
        trackers.clear()
        listener?.onPreview(null)
        invalidate()
    }

    override fun onDetachedFromWindow() {
        cancelAll()
        super.onDetachedFromWindow()
    }

    private fun schedule(t: Tracker, delay: Long, action: () -> Unit) {
        handler.postAtTime(Runnable { action() }, t.token, SystemClock.uptimeMillis() + delay)
    }

    private fun showPreview(t: Tracker) {
        if (!popupsEnabled || t.placed.key.type != KeyType.CHAR) { listener?.onPreview(null); return }
        listener?.onPreview(KeyPreview(RectF(t.placed.bounds), displayLabel(t.placed.key)))
    }

    private fun showAlternates(id: Int) {
        val t = trackers[id] ?: return
        val b = t.placed.bounds
        t.geometry = AlternatesGeometry.compute(
            t.placed.key.alternates.size, Box(b.left, b.top, b.right, b.bottom), width.toFloat(), -topHeadroomPx,
        )
        t.alternatesShown = true
        t.selected = 0
        showAlternatesPreview(t)
        listener?.onKeyDown(t.placed.key)
    }

    private fun showAlternatesPreview(t: Tracker) {
        listener?.onPreview(
            KeyPreview(
                RectF(t.placed.bounds), displayLabel(t.placed.key),
                t.placed.key.alternates.map { displayAlt(it) }, t.selected, t.geometry,
            ),
        )
    }

    companion object {
        private const val LONG_PRESS_MS = 300L
        private const val REPEAT_START_MS = 400L
        private const val REPEAT_MS = 50L
        private const val REPEAT_WORD_MS = 160L
        private const val WORD_DELETE_AFTER = 20
    }
}
