package com.patronhubdevs.keyboard.ime

import android.inputmethodservice.InputMethodService
import android.view.inputmethod.InputConnection

/** [EditorBridge] on top of the service's current InputConnection. */
class InputConnectionBridge(private val service: InputMethodService) : EditorBridge {
    val tracker = SelectionTracker()
    var selStart = -1
    var selEnd = -1

    private val ic: InputConnection? get() = service.currentInputConnection

    override fun beginBatch() { ic?.beginBatchEdit() }
    override fun endBatch() { ic?.endBatchEdit() }

    override fun commitText(text: CharSequence) {
        ic?.commitText(text, 1)
        tracker.onCommit(text.length)
    }

    override fun setComposingText(text: CharSequence) {
        ic?.setComposingText(text, 1)
        tracker.onCompose(text.length)
    }

    override fun finishComposing() {
        ic?.finishComposingText()
        tracker.onFinishComposing()
    }

    override fun deleteBefore(count: Int) {
        if (count <= 0) return
        ic?.deleteSurroundingText(count, 0)
        tracker.onDelete(count)
    }

    override fun textBefore(count: Int): CharSequence? = ic?.getTextBeforeCursor(count, 0)
    override fun textAfter(count: Int): CharSequence? = ic?.getTextAfterCursor(count, 0)
    override fun hasSelection(): Boolean = selStart >= 0 && selStart != selEnd

    override fun sendKey(keyCode: Int) {
        service.sendDownUpKeyEvents(keyCode)
        tracker.invalidate()
    }

    override fun performAction(actionId: Int) {
        ic?.performEditorAction(actionId)
        tracker.invalidate()
    }

    fun reset(start: Int, end: Int) {
        selStart = start; selEnd = end
        tracker.reset(start, end)
    }
}
