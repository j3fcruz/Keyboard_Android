package com.patronhubdevs.keyboard.keyboard

import kotlin.math.ceil
import kotlin.math.floor

/** Plain rectangle so the geometry can be unit tested without Android. */
data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
}

/**
 * Layout of the long-press alternates panel, in keyboard-view coordinates. The same object
 * is used to draw the panel and to hit-test the finger, so the two can never disagree.
 * Row 0 is the row nearest the key; further rows stack upwards.
 */
class AlternatesGeometry private constructor(
    val count: Int,
    val cols: Int,
    val rows: Int,
    val cellWidth: Float,
    val cellHeight: Float,
    val left: Float,
    val bottom: Float,
) {
    val panel: Box get() = Box(left, bottom - rows * cellHeight, left + cols * cellWidth, bottom)

    fun cell(index: Int): Box {
        val row = index / cols
        val col = index % cols
        return Box(
            left + col * cellWidth, bottom - (row + 1) * cellHeight,
            left + (col + 1) * cellWidth, bottom - row * cellHeight,
        )
    }

    fun indexAt(x: Float, y: Float): Int {
        val col = floor((x - left) / cellWidth).toInt().coerceIn(0, cols - 1)
        val row = floor((bottom - y) / cellHeight).toInt().coerceIn(0, rows - 1)
        return (row * cols + col).coerceAtMost(count - 1)
    }

    companion object {
        const val MAX_COLS = 6

        /**
         * [minTop] is the highest y the panel may reach (negative when there is room above
         * the keyboard view, for example the toolbar under the overlay).
         */
        fun compute(count: Int, key: Box, containerWidth: Float, minTop: Float, maxCols: Int = MAX_COLS): AlternatesGeometry {
            require(count > 0)
            val cols = minOf(count, maxCols)
            val rows = ceil(count / cols.toFloat()).toInt()
            val w = key.right - key.left
            val h = key.bottom - key.top
            val left = (key.centerX - w / 2f).coerceAtMost(containerWidth - cols * w).coerceAtLeast(0f)
            val bottom = maxOf(minTop + rows * h, key.top - h * 0.08f)
            return AlternatesGeometry(count, cols, rows, w, h, left, bottom)
        }
    }
}
