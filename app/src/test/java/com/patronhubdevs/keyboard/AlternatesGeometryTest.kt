package com.patronhubdevs.keyboard

import com.patronhubdevs.keyboard.keyboard.AlternatesGeometry
import com.patronhubdevs.keyboard.keyboard.Box
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** KB-11: drawing and hit-testing of the alternates panel share one geometry. */
class AlternatesGeometryTest {
    private val width = 1080f

    private fun assertCellsHitThemselves(g: AlternatesGeometry) {
        for (i in 0 until g.count) {
            val c = g.cell(i)
            assertEquals(i, g.indexAt(c.centerX, c.centerY))
        }
    }

    @Test fun unclampedPanelSitsAboveTheKey() {
        val key = Box(500f, 400f, 600f, 520f)
        val g = AlternatesGeometry.compute(11, key, width, minTop = -130f)
        assertEquals(6, g.cols); assertEquals(2, g.rows)
        assertTrue(g.panel.bottom <= key.top)
        assertCellsHitThemselves(g)
    }

    @Test fun topRowKeyWithTwoRowsIsClampedButStillConsistent() {
        // Top-row key 'o' (7 alternates) with only the toolbar height above the keyboard.
        val key = Box(800f, 10f, 900f, 130f)
        val g = AlternatesGeometry.compute(7, key, width, minTop = -130f)
        assertEquals(2, g.rows)
        assertTrue(g.panel.top >= -130f)
        assertCellsHitThemselves(g)
        // Finger still on the key selects from the row drawn nearest to it.
        val onKey = g.indexAt(key.centerX, key.centerY)
        assertTrue(onKey < g.cols)
    }

    @Test fun panelStaysInsideTheContainerHorizontally() {
        val g = AlternatesGeometry.compute(6, Box(1000f, 400f, 1080f, 520f), width, minTop = -130f)
        assertTrue(g.panel.right <= width && g.panel.left >= 0f)
        assertCellsHitThemselves(g)
    }

    @Test fun lastRowMayBePartial() {
        val g = AlternatesGeometry.compute(8, Box(500f, 400f, 600f, 520f), width, minTop = -130f)
        val beyondLast = g.cell(7).let { g.indexAt(it.right + 150f, it.centerY) }
        assertEquals(7, beyondLast)
    }
}
