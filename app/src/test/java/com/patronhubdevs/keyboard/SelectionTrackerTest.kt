package com.patronhubdevs.keyboard

import com.patronhubdevs.keyboard.ime.SelectionTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SelectionTrackerTest {
    @Test fun followsOwnEdits() {
        val t = SelectionTracker()
        t.reset(5, 5)
        t.onCompose(1); t.onCompose(2); t.onCompose(3)
        assertEquals(8, t.cursor)
        t.onCommit(3); t.onCommit(1)
        assertEquals(9, t.cursor)
        t.onDelete(2)
        assertEquals(7, t.cursor)
    }

    @Test fun lateEchoesDuringTypingAreRecognised() {
        val t = SelectionTracker()
        t.reset(0, 0)
        t.onCommit(2)          // "a "
        t.onCompose(1)         // "b" (composing 2..3)
        t.onCompose(2)         // "bc" (composing 2..4)
        // Late update from the commit: cursor 2, no composing.
        assertTrue(t.isBelated(2, 2, -1))
        // Late update from the first compose: cursor 3 at end of composing.
        assertTrue(t.isBelated(3, 3, 3))
        // Up to date.
        assertTrue(t.isBelated(4, 4, 4))
    }

    @Test fun userCursorMovesAreNotBelated() {
        val t = SelectionTracker()
        t.reset(10, 10)
        t.onCompose(4)
        assertFalse(t.isBelated(0, 0, 14))      // tapped at start of text
        assertFalse(t.isBelated(12, 12, 14))    // tapped inside the composing word
        assertFalse(t.isBelated(3, 9, -1))      // made a selection
        t.invalidate()
        assertFalse(t.isBelated(14, 14, 14))    // unknown state: always resync
    }
}
