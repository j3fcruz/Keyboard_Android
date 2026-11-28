package com.patronhubdevs.keyboard.ime

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextUtils
import android.text.TextPaint
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityNodeProvider
import com.patronhubdevs.keyboard.keyboard.VirtualViewAccessibility
import com.patronhubdevs.keyboard.keyboard.KeyIcons
import com.patronhubdevs.keyboard.theme.KeyboardPalette

/**
 * The strip above the keys. While a word is being typed it shows up to three suggestions
 * (the centre one is what space will commit); otherwise it shows the compact toolbar.
 */
@SuppressLint("ViewConstructor")
class TopBarView(context: Context) : View(context) {

    enum class Tool { EMOJI, CLIPBOARD, NUMBER_ROW, SETTINGS, HIDE }

    interface Listener {
        fun onSuggestionPicked(index: Int)
        fun onSuggestionLongPressed(index: Int)
        fun onTool(tool: Tool)
    }

    var listener: Listener? = null
    private var palette = KeyboardPalette.LIGHT
    private var slots: List<String?> = emptyList()
    private var emphasised = -1
    private var activeTool: Tool? = null
    private var numberRowOn = false
    private var pressedIndex = -1
    private var downTime = 0L

    private val leftTools = listOf(Tool.EMOJI, Tool.CLIPBOARD, Tool.NUMBER_ROW, Tool.SETTINGS)
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val icon = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val heightPx = (HEIGHT_DP * resources.displayMetrics.density).toInt()

    /** Accessible items currently shown: suggestion slot indexes, or tool indexes. */
    private fun accessibleIds(): List<Int> =
        if (showingSuggestions) (0 until 3).filter { slots.getOrNull(it) != null } else (0..leftTools.size).toList()

    private fun toolAt(i: Int): Tool = if (i < leftTools.size) leftTools[i] else Tool.HIDE

    private fun activateIndex(i: Int, longPress: Boolean) {
        if (showingSuggestions) {
            if (slots.getOrNull(i) == null) return
            if (longPress) listener?.onSuggestionLongPressed(i) else listener?.onSuggestionPicked(i)
        } else {
            listener?.onTool(toolAt(i))
        }
    }

    private val accessibility = VirtualViewAccessibility(
        this,
        object : VirtualViewAccessibility.Items {
            override fun count(): Int = accessibleIds().size
            override fun bounds(id: Int, out: Rect) {
                val i = accessibleIds()[id]
                if (showingSuggestions) {
                    val cell = width / 3f
                    out.set((i * cell).toInt(), 0, ((i + 1) * cell).toInt(), height)
                } else {
                    toolRect(i, r); r.roundOut(out)
                }
            }
            override fun label(id: Int): CharSequence {
                val i = accessibleIds()[id]
                return if (showingSuggestions) {
                    val word = slots[i].orEmpty()
                    if (i == emphasised) "$word, suggested" else word
                } else when (toolAt(i)) {
                    Tool.EMOJI -> "Emoji"
                    Tool.CLIPBOARD -> "Clipboard"
                    Tool.NUMBER_ROW -> if (numberRowOn) "Number row, on" else "Number row, off"
                    Tool.SETTINGS -> "Keyboard settings"
                    Tool.HIDE -> "Hide keyboard"
                }
            }
            override fun at(x: Float, y: Float): Int = accessibleIds().indexOf(indexAt(x))
            override fun activate(id: Int) { activateIndex(accessibleIds()[id], longPress = false) }
        },
        liftToType = false,
    )

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    override fun getAccessibilityNodeProvider(): AccessibilityNodeProvider = accessibility

    override fun dispatchHoverEvent(event: MotionEvent): Boolean =
        accessibility.onHover(event) || super.dispatchHoverEvent(event)

    fun setPalette(p: KeyboardPalette) { palette = p; setBackgroundColor(p.background); invalidate() }

    /** [items] are left/centre/right; [centreIsCommit] bolds the centre slot. */
    fun showSuggestions(items: List<String?>, centreIsCommit: Boolean) {
        slots = items
        emphasised = if (centreIsCommit) 1 else -1
        invalidate()
        accessibility.onItemsChanged()
    }

    fun showToolbar(active: Tool? = null, numberRow: Boolean = numberRowOn) {
        slots = emptyList(); activeTool = active; numberRowOn = numberRow
        invalidate()
        accessibility.onItemsChanged()
    }

    val showingSuggestions: Boolean get() = slots.any { it != null }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), heightPx)
    }

    private fun toolRect(i: Int, out: RectF) {
        val cell = height.toFloat() * 1.15f
        if (i < leftTools.size) out.set(i * cell, 0f, (i + 1) * cell, height.toFloat())
        else out.set(width - cell, 0f, width.toFloat(), height.toFloat())
    }

    private val r = RectF()

    override fun onDraw(canvas: Canvas) {
        if (showingSuggestions) drawSuggestions(canvas) else drawToolbar(canvas)
    }

    private fun drawSuggestions(canvas: Canvas) {
        val cell = width / 3f
        for (i in 0 until 3) {
            val word = slots.getOrNull(i) ?: continue
            if (i == pressedIndex) {
                fill.color = palette.keyPressed
                canvas.drawRoundRect(i * cell + 4f, 6f, (i + 1) * cell - 4f, height - 6f, 16f, 16f, fill)
            }
            text.typeface = if (i == emphasised) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            text.textSize = height * 0.38f
            text.color = palette.text
            val shown = TextUtils.ellipsize(word, text, cell - 16f, TextUtils.TruncateAt.MIDDLE).toString()
            val fm = text.fontMetrics
            canvas.drawText(shown, i * cell + cell / 2, height / 2f - (fm.ascent + fm.descent) / 2, text)
            if (i < 2) {
                fill.color = palette.border
                canvas.drawRect((i + 1) * cell - 1f, height * 0.3f, (i + 1) * cell + 1f, height * 0.7f, fill)
            }
        }
    }

    private fun drawToolbar(canvas: Canvas) {
        val all = leftTools + Tool.HIDE
        for ((i, tool) in all.withIndex()) {
            toolRect(i, r)
            val active = tool == activeTool || (tool == Tool.NUMBER_ROW && numberRowOn)
            if (active || i == pressedIndex) {
                fill.color = if (active) palette.functionalKey else palette.keyPressed
                val inset = height * 0.12f
                canvas.drawRoundRect(r.left + inset, r.top + inset, r.right - inset, r.bottom - inset, height * 0.3f, height * 0.3f, fill)
            }
            val s = height * 0.6f
            val color = if (active) palette.accent else palette.hint
            when (tool) {
                Tool.EMOJI -> KeyIcons.emoji(canvas, r.centerX(), r.centerY(), s, color, icon)
                Tool.CLIPBOARD -> KeyIcons.clipboard(canvas, r.centerX(), r.centerY(), s, color, icon)
                Tool.SETTINGS -> KeyIcons.settings(canvas, r.centerX(), r.centerY(), s, color, icon)
                Tool.HIDE -> KeyIcons.hide(canvas, r.centerX(), r.centerY(), s, color, icon)
                Tool.NUMBER_ROW -> {
                    text.typeface = Typeface.DEFAULT_BOLD
                    text.textSize = height * 0.3f
                    text.color = color
                    val fm = text.fontMetrics
                    canvas.drawText("123", r.centerX(), r.centerY() - (fm.ascent + fm.descent) / 2, text)
                }
            }
        }
    }

    private fun indexAt(x: Float): Int {
        if (showingSuggestions) return (x / (width / 3f)).toInt().coerceIn(0, 2)
        for (i in 0..leftTools.size) { toolRect(i, r); if (x >= r.left && x < r.right) return i }
        return -1
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { pressedIndex = indexAt(e.x); downTime = e.eventTime; invalidate() }
            MotionEvent.ACTION_UP -> {
                val i = pressedIndex
                pressedIndex = -1
                invalidate()
                if (i >= 0 && i == indexAt(e.x)) activateIndex(i, longPress = e.eventTime - downTime > 500)
            }
            MotionEvent.ACTION_CANCEL -> { pressedIndex = -1; invalidate() }
        }
        return true
    }

    companion object {
        const val HEIGHT_DP = 44f
    }
}
