package com.patronhubdevs.keyboard.ime

/**
 * The few editor operations the input logic needs. The service implements this on top of
 * InputConnection; tests implement it with an in-memory text buffer.
 */
interface EditorBridge {
    fun beginBatch()
    fun endBatch()
    /** Inserts text at the cursor, replacing the composing text or the selection if any. */
    fun commitText(text: CharSequence)
    fun setComposingText(text: CharSequence)
    fun finishComposing()
    /** Deletes [count] UTF-16 units before the cursor. */
    fun deleteBefore(count: Int)
    fun textBefore(count: Int): CharSequence?
    fun textAfter(count: Int): CharSequence?
    fun hasSelection(): Boolean
    /** Sends a key down + up pair (KeyEvent.KEYCODE_*). */
    fun sendKey(keyCode: Int)
    fun performAction(actionId: Int)
}
