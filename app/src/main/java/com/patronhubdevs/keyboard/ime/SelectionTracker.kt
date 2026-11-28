package com.patronhubdevs.keyboard.ime

/**
 * Tracks where the cursor should be after the edits this keyboard sent, so that
 * onUpdateSelection callbacks that arrive late (after we already sent more edits) are not
 * mistaken for the user moving the cursor. Without this, fast typing could drop the word
 * being composed out of correction.
 */
class SelectionTracker {
    var cursor: Int = -1
        private set
    private var composeStart: Int = -1

    val known: Boolean get() = cursor >= 0

    fun reset(selStart: Int, selEnd: Int) {
        cursor = if (selStart >= 0 && selStart == selEnd) selStart else -1
        composeStart = -1
    }

    private fun base(): Int = if (composeStart >= 0) composeStart else cursor

    fun onCommit(length: Int) {
        if (!known) return
        cursor = base() + length
        composeStart = -1
    }

    fun onCompose(length: Int) {
        if (!known) return
        val b = base()
        composeStart = b
        cursor = b + length
    }

    fun onFinishComposing() { composeStart = -1 }

    fun onDelete(count: Int) {
        if (!known) return
        cursor = maxOf(0, cursor - count)
    }

    /** Called when we did something whose effect on the cursor we cannot predict. */
    fun invalidate() { cursor = -1; composeStart = -1 }

    /**
     * True when an update is a stale echo of our own earlier edits rather than a cursor
     * move by the user.
     */
    fun isBelated(newSelStart: Int, newSelEnd: Int, candidatesEnd: Int): Boolean {
        if (!known || newSelStart != newSelEnd) return false
        if (newSelStart == cursor) return true
        if (composeStart < 0) return false
        val inRange = newSelStart in composeStart..cursor
        val consistent = newSelStart == candidatesEnd || (candidatesEnd < 0 && newSelStart == composeStart)
        return inRange && consistent
    }
}
