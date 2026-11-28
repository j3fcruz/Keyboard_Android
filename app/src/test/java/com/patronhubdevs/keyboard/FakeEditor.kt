package com.patronhubdevs.keyboard

import com.patronhubdevs.keyboard.ime.EditorBridge
import com.patronhubdevs.keyboard.ime.InputLogic

/** In-memory text field that behaves like an Android InputConnection for the calls we use. */
class FakeEditor(initial: String = "") : EditorBridge {
    val text = StringBuilder(initial)
    var selStart = initial.length
    var selEnd = initial.length
    private var compStart = -1
    private var compEnd = -1
    val actions = ArrayList<Int>()
    val keys = ArrayList<Int>()
    var batchDepth = 0

    val composing: String get() = if (compStart < 0) "" else text.substring(compStart, compEnd)

    override fun beginBatch() { batchDepth++ }
    override fun endBatch() { batchDepth-- }

    private fun replaceTarget(with: CharSequence): Int {
        val (s, e) = if (compStart >= 0) compStart to compEnd else selStart to selEnd
        text.replace(s, e, with.toString())
        return s
    }

    override fun commitText(text: CharSequence) {
        val s = replaceTarget(text)
        compStart = -1; compEnd = -1
        selStart = s + text.length; selEnd = selStart
    }

    override fun setComposingText(text: CharSequence) {
        val s = replaceTarget(text)
        compStart = s; compEnd = s + text.length
        selStart = compEnd; selEnd = compEnd
    }

    override fun finishComposing() { compStart = -1; compEnd = -1 }

    override fun deleteBefore(count: Int) {
        val n = minOf(count, selStart)
        text.delete(selStart - n, selStart)
        selStart -= n; selEnd -= n
    }

    override fun textBefore(count: Int): CharSequence = text.substring(maxOf(0, selStart - count), selStart)
    override fun textAfter(count: Int): CharSequence = text.substring(selEnd, minOf(text.length, selEnd + count))
    override fun hasSelection(): Boolean = selStart != selEnd

    override fun sendKey(keyCode: Int) {
        keys += keyCode
        when (keyCode) {
            InputLogic.KEYCODE_ENTER -> commitText("\n")
            InputLogic.KEYCODE_DEL -> if (selStart > 0) deleteBefore(1)
        }
    }

    override fun performAction(actionId: Int) { actions += actionId }

    fun moveCursor(pos: Int) { selStart = pos; selEnd = pos }
    fun select(start: Int, end: Int) { selStart = start; selEnd = end }
    val candidatesEnd: Int get() = compEnd
    override fun toString(): String = text.toString()
}
