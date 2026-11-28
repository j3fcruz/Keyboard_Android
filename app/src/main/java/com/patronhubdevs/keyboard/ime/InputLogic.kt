package com.patronhubdevs.keyboard.ime

import com.patronhubdevs.keyboard.keyboard.Key
import com.patronhubdevs.keyboard.keyboard.KeyType
import com.patronhubdevs.keyboard.keyboard.KeyboardMode
import com.patronhubdevs.keyboard.suggestions.SuggestionResult
import com.patronhubdevs.keyboard.suggestions.WordContext
import com.patronhubdevs.keyboard.suggestions.WordSource
import java.text.BreakIterator
import java.util.Locale

enum class ShiftState { OFF, ON, AUTO, LOCKED }

/** Typing preferences the logic cares about. */
data class LogicConfig(
    val autoCapitalize: Boolean = true,
    val autoCorrect: Boolean = true,
    val suggestions: Boolean = true,
    val doubleSpacePeriod: Boolean = true,
    val learnWords: Boolean = true,
    /** Offer likely next words after a word is finished. */
    val predictions: Boolean = true,
)

/**
 * The keyboard engine: turns key presses into editor operations. It has no Android UI or
 * framework dependencies, which keeps it deterministic and unit-testable.
 *
 * The word being typed is kept as "composing text" so it can be suggested on and corrected
 * when a separator arrives. In fields where that is not appropriate (passwords, e-mail,
 * URLs, numbers, "no suggestions") every character is committed directly and nothing is
 * suggested, corrected or learned.
 */
class InputLogic(
    private val editor: EditorBridge,
    private val words: WordSource,
    private val listener: Listener,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    interface Listener {
        fun onSuggestions(result: SuggestionResult?)
        fun onShiftChanged(state: ShiftState)
        fun onModeChanged(mode: KeyboardMode)
    }

    private class Revert(val typed: String, val committed: String, val separator: String, val learn: Boolean)

    var config: LogicConfig = LogicConfig()
        set(value) {
            val changed = field != value
            field = value
            if (changed) {
                if (!composingEnabled && composing.isNotEmpty()) {
                    composing.setLength(0)
                    editor.finishComposing()
                }
                refreshSuggestions()
                updateAutoShift()
            }
        }

    var profile: EditorProfile = EditorProfile()
        private set

    var shift: ShiftState = ShiftState.OFF
        private set

    var mode: KeyboardMode = KeyboardMode.LETTERS
        private set

    private val composing = StringBuilder()
    /** Last result computed for the composing word, reused at commit (avoids a second lookup). */
    private var lastResult: SuggestionResult? = null
    /** True while the strip shows next-word predictions (tapping one inserts it). */
    private var predictionsShown = false
    private var fragment = false
    private var pendingRevert: Revert? = null
    private var lastWasSpace = false
    private var autoSpacePending = false
    private var suppressAutoShift = false
    private var symbolTyped = false
    private var lastShiftTap = 0L

    val composingText: String get() = composing.toString()

    private val composingEnabled: Boolean
        get() = profile.allowSuggestions && !profile.rawKeyEvents &&
            (config.suggestions || config.autoCorrect)

    // ---- lifecycle -------------------------------------------------------------------

    /** A new editor (or a restart of the same one) is taking input. */
    fun startInput(newProfile: EditorProfile) {
        profile = newProfile
        resetWordState()
        words.reset()
        setMode(newProfile.baseMode, force = true)
        shift = ShiftState.OFF
        suppressAutoShift = false
        clearStrip()
        updateAutoShift(notifyAlways = true)
    }

    /** Input is ending; drop all per-word state without touching the editor. */
    fun finishInput() {
        resetWordState()
        clearStrip()
    }

    private fun resetWordState() {
        predictionsShown = false
        composing.setLength(0)
        lastResult = null
        fragment = false
        pendingRevert = null
        lastWasSpace = false
        autoSpacePending = false
        symbolTyped = false
    }

    /**
     * The cursor or selection was moved by something other than this keyboard (a tap, a
     * selection handle, the app itself). State that only makes sense right after our own
     * last edit — undo of an auto-correction, the space after a picked suggestion, the
     * double-space period — must not be applied at the new position.
     */
    fun onCursorMovedExternally() {
        pendingRevert = null
        autoSpacePending = false
        lastWasSpace = false
    }

    /** Mirrors InputMethodService.onUpdateSelection. */
    fun onSelectionChanged(newSelStart: Int, newSelEnd: Int, candidatesEnd: Int) {
        if (composing.isNotEmpty() && (newSelStart != candidatesEnd || newSelEnd != candidatesEnd)) {
            // The cursor left the word being composed (tap elsewhere, app edit, ...).
            composing.setLength(0)
            fragment = false
            editor.finishComposing()
            clearStrip()
        }
        updateAutoShift()
    }

    // ---- key handling ----------------------------------------------------------------

    fun onKey(key: Key) {
        when (key.type) {
            KeyType.CHAR, KeyType.SPACE -> onChar(key.output)
            KeyType.SHIFT -> onShift()
            KeyType.BACKSPACE -> onBackspace()
            KeyType.ENTER -> onEnter()
            KeyType.MODE_SYMBOLS -> setMode(KeyboardMode.SYMBOLS)
            KeyType.MODE_SYMBOLS_ALT -> setMode(KeyboardMode.SYMBOLS_ALT)
            KeyType.MODE_LETTERS -> setMode(KeyboardMode.LETTERS)
            KeyType.EMOJI, KeyType.LANGUAGE -> Unit // handled by the service
        }
    }

    /** A single typed character (or a long-press alternate). */
    fun onChar(text: String) {
        if (text.isEmpty()) return
        suppressAutoShift = false
        val cp = text.codePointAt(0)
        val single = Character.charCount(cp) == text.length
        if (single && isWordChar(cp)) onWordChar(text, cp) else if (single) onSeparator(text) else onText(text)
    }

    private fun isWordChar(cp: Int): Boolean =
        Character.isLetter(cp) ||
            (composing.isNotEmpty() && (cp == '\''.code || Character.isDigit(cp)))

    private fun onWordChar(text: String, cp: Int) {
        val out = if (shift != ShiftState.OFF && Character.isLetter(cp)) text.uppercase(Locale.ROOT) else text
        pendingRevert = null
        autoSpacePending = false
        lastWasSpace = false
        if (mode != KeyboardMode.LETTERS) symbolTyped = true
        if (!composingEnabled) {
            editor.commitText(out)
        } else {
            editor.beginBatch()
            if (composing.isEmpty()) recaptureWordBeforeCursor()
            composing.append(out)
            editor.setComposingText(composing)
            editor.endBatch()
            refreshSuggestions()
        }
        if (shift == ShiftState.ON || shift == ShiftState.AUTO) setShift(ShiftState.OFF)
        updateAutoShift()
    }

    /**
     * If the cursor sits right after an already committed word (for example after deleting
     * a space), take that word back into the composing text so the whole word is suggested
     * on and corrected, not just the newly typed tail.
     */
    private fun recaptureWordBeforeCursor() {
        val before = editor.textBefore(48) ?: return
        var start = before.length
        while (start > 0 && isWordPart(before[start - 1])) start--
        if (start == before.length) return
        val word = before.subSequence(start, before.length)
        if (!Character.isLetter(word[0])) return
        val after = editor.textAfter(1)
        if (!after.isNullOrEmpty() && Character.isLetterOrDigit(after[0])) {
            // In the middle of a word: compose only the new characters and never correct them.
            fragment = true
            return
        }
        if (start == 0 && before.length == 48) {
            fragment = true
            return
        }
        editor.deleteBefore(word.length)
        composing.append(word)
    }

    private fun isWordPart(c: Char): Boolean = Character.isLetterOrDigit(c) || c == '\''

    private fun onSeparator(text: String) {
        val wasComposing = composing.isNotEmpty()
        val wasAutoSpace = autoSpacePending
        var revert: Revert? = null
        editor.beginBatch()
        if (wasComposing) revert = commitComposing(correct = true, separator = text)
        val isSpace = text == " "
        var nextLastWasSpace = isSpace
        when {
            isSpace && wasAutoSpace && endsWith(" ") -> Unit // the pick already added the space
            isSpace && shouldDoubleSpacePeriod(wasComposing) -> {
                editor.deleteBefore(1)
                editor.commitText(". ")
                nextLastWasSpace = false
            }
            !isSpace && wasAutoSpace && text.length == 1 && text[0] in ATTACHING && endsWith(" ") -> {
                editor.deleteBefore(1)
                editor.commitText(text)
            }
            else -> editor.commitText(text)
        }
        editor.endBatch()

        pendingRevert = revert
        lastWasSpace = nextLastWasSpace
        autoSpacePending = false
        val showNext = isSpace
        if (mode == KeyboardMode.SYMBOLS || mode == KeyboardMode.SYMBOLS_ALT) {
            if (isSpace && symbolTyped && profile.baseMode == KeyboardMode.LETTERS) {
                setMode(KeyboardMode.LETTERS)
            } else if (!isSpace) {
                symbolTyped = true
            }
        }
        updateAutoShift()
        if (showNext) showPredictions() else clearStrip()
    }

    private fun endsWith(s: String): Boolean = editor.textBefore(s.length)?.toString() == s

    private fun shouldDoubleSpacePeriod(wasComposing: Boolean): Boolean {
        if (!config.doubleSpacePeriod || !lastWasSpace || wasComposing) return false
        if (!profile.allowSuggestions) return false
        val before = editor.textBefore(2) ?: return false
        if (before.length != 2 || before[1] != ' ') return false
        val c = before[0]
        return Character.isLetterOrDigit(c) || c == ')' || c == '"' || c == '\''
    }

    /**
     * Commits the composing word, applying a text shortcut or auto-correction when [correct]
     * is set. Returns what is needed to undo a replacement, or null if the word was kept.
     */
    private fun commitComposing(correct: Boolean, separator: String): Revert? {
        val context = contextBeforeWord()
        val typed = composing.toString()
        composing.setLength(0)
        val wasFragment = fragment
        fragment = false
        var final = typed
        var isShortcut = false
        if (correct && !wasFragment) {
            val expansion = words.expandShortcut(typed)
            if (expansion != null) {
                final = expansion
                isShortcut = true
            } else if (config.autoCorrect && profile.allowAutoCorrect) {
                suggestionFor(typed, context).autoCorrect?.let { final = it }
            }
        }
        editor.commitText(final)
        lastResult = null
        val mayLearn = config.learnWords && profile.allowLearning && !wasFragment && !isShortcut
        // A corrected word is valid, so only its word pair is learned, never the typo.
        if (mayLearn) words.learn(final, context.previous)
        if (!wasFragment) words.observe(final)
        return if (final != typed) Revert(typed, final, separator, mayLearn) else null
    }

    fun onBackspace(wholeWord: Boolean = false) {
        suppressAutoShift = false
        val revert = pendingRevert
        pendingRevert = null
        lastWasSpace = false
        autoSpacePending = false
        when {
            composing.isNotEmpty() -> {
                if (wholeWord) {
                    composing.setLength(0)
                } else {
                    val cut = composing.offsetByCodePoints(composing.length, -1)
                    composing.setLength(cut)
                }
                if (composing.isEmpty()) {
                    fragment = false
                    editor.commitText("")
                } else {
                    editor.setComposingText(composing)
                }
                refreshSuggestions()
            }
            revert != null && endsWith(revert.committed + revert.separator) -> {
                editor.beginBatch()
                editor.deleteBefore(revert.committed.length + revert.separator.length)
                editor.commitText(revert.typed + revert.separator)
                editor.endBatch()
                if (revert.learn) words.confirm(revert.typed)
            }
            editor.hasSelection() -> editor.commitText("")
            profile.rawKeyEvents -> editor.sendKey(KEYCODE_DEL)
            else -> {
                val before = editor.textBefore(if (wholeWord) 64 else 32)
                if (before.isNullOrEmpty()) {
                    editor.sendKey(KEYCODE_DEL)
                } else {
                    editor.deleteBefore(if (wholeWord) wordLength(before) else graphemeLength(before))
                }
            }
        }
        updateAutoShift()
    }

    private fun wordLength(before: CharSequence): Int {
        var i = before.length
        while (i > 0 && Character.isWhitespace(before[i - 1])) i--
        val afterSpaces = i
        while (i > 0 && isWordPart(before[i - 1])) i--
        if (i == afterSpaces) return maxOf(before.length - afterSpaces, 0) + graphemeLength(before.subSequence(0, afterSpaces))
        return before.length - i
    }

    /** Length in UTF-16 units of the last user-perceived character (handles emoji sequences). */
    private fun graphemeLength(before: CharSequence): Int {
        if (before.isEmpty()) return 0
        var s = before.toString()
        if (Character.isLowSurrogate(s[0])) s = s.substring(1)
        if (s.isEmpty()) return 1
        val it = BreakIterator.getCharacterInstance()
        it.setText(s)
        val start = it.preceding(s.length)
        val len = if (start == BreakIterator.DONE) 1 else s.length - start
        return maxOf(1, len)
    }

    fun onEnter() {
        suppressAutoShift = false
        editor.beginBatch()
        if (composing.isNotEmpty()) commitComposing(correct = true, separator = "\n")
        when {
            profile.action != EnterAction.NONE -> editor.performAction(profile.actionId)
            profile.isMultiline && !profile.rawKeyEvents -> editor.commitText("\n")
            else -> editor.sendKey(KEYCODE_ENTER)
        }
        editor.endBatch()
        pendingRevert = null
        lastWasSpace = false
        autoSpacePending = false
        if (mode != profile.baseMode && profile.baseMode == KeyboardMode.LETTERS && symbolTyped) {
            setMode(KeyboardMode.LETTERS)
        }
        clearStrip()
        updateAutoShift()
    }

    /** Inserts arbitrary text verbatim (emoji, clipboard paste, multi-character keys). */
    fun onText(text: CharSequence) {
        if (text.isEmpty()) return
        editor.beginBatch()
        if (composing.isNotEmpty()) commitComposing(correct = false, separator = "")
        editor.commitText(text)
        editor.endBatch()
        pendingRevert = null
        lastWasSpace = false
        autoSpacePending = false
        clearStrip()
        updateAutoShift()
    }

    /** Commits the word being typed exactly as typed (used before moving the cursor). */
    fun finishComposingAsTyped() {
        if (composing.isNotEmpty()) {
            composing.setLength(0)
            fragment = false
            editor.finishComposing()
            clearStrip()
        }
        pendingRevert = null
        autoSpacePending = false
        lastWasSpace = false
    }

    /** The user tapped a word on the suggestion strip. */
    fun pickSuggestion(word: String) {
        if (word.isEmpty()) return
        if (composing.isEmpty()) {
            if (predictionsShown) pickPrediction(word)
            return
        }
        val context = contextBeforeWord()
        val typed = composing.toString()
        val wasFragment = fragment
        composing.setLength(0)
        fragment = false
        editor.commitText("$word ")
        if (config.learnWords && profile.allowLearning && !wasFragment && words.expandShortcut(typed) == null) {
            if (word == typed) words.confirm(word)
            words.learn(word, context.previous)
        }
        words.observe(word)
        pendingRevert = null
        lastWasSpace = false
        autoSpacePending = true
        updateAutoShift()
        showPredictions()
    }

    private fun pickPrediction(word: String) {
        val context = contextBeforeWord()
        val cased = if (shift != ShiftState.OFF && word.isNotEmpty()) word.replaceFirstChar { it.titlecase(Locale.ROOT) } else word
        editor.commitText("$cased ")
        if (config.learnWords && profile.allowLearning) words.learn(cased, context.previous)
        words.observe(cased)
        if (shift == ShiftState.ON || shift == ShiftState.AUTO) setShift(ShiftState.OFF)
        pendingRevert = null
        lastWasSpace = false
        autoSpacePending = true
        updateAutoShift()
        showPredictions()
    }

    private fun clearStrip() {
        predictionsShown = false
        listener.onSuggestions(null)
    }

    /** Next-word predictions after a finished word (only where suggestions are allowed). */
    private fun showPredictions() {
        predictionsShown = false
        if (!config.predictions || !config.suggestions || !composingEnabled || !profile.allowSuggestions) {
            clearStrip()
            return
        }
        val next = words.predict(contextBeforeWord())
        if (next.isEmpty()) {
            clearStrip()
        } else {
            predictionsShown = true
            listener.onSuggestions(SuggestionResult.predictions(next))
        }
    }

    /**
     * The word before the cursor (excluding the word being composed) and whether the next
     * word starts a sentence. Reads at most 64 characters.
     */
    private fun contextBeforeWord(): WordContext {
        val before = editor.textBefore(64)?.toString() ?: return WordContext.START
        val text = before.substring(0, maxOf(0, before.length - composing.length))
        var i = text.length
        while (i > 0 && text[i - 1] == ' ') i--
        if (i == 0) return WordContext.START
        val last = text[i - 1]
        if (last in SENTENCE_END || last == '\n') return WordContext.START
        val end = i
        while (i > 0 && (Character.isLetter(text[i - 1]) || text[i - 1] == '\'' || text[i - 1] == '-')) i--
        if (i == end) return WordContext(previous = null, sentenceStart = false)
        return WordContext(previous = text.substring(i, end), sentenceStart = false)
    }

    // ---- shift and mode --------------------------------------------------------------

    fun onShift() {
        val now = clock()
        val quick = now - lastShiftTap <= DOUBLE_TAP_MS
        lastShiftTap = now
        when (shift) {
            ShiftState.OFF -> setShift(ShiftState.ON)
            ShiftState.ON -> if (quick) setShift(ShiftState.LOCKED) else setShift(ShiftState.OFF)
            ShiftState.AUTO -> {
                suppressAutoShift = true
                setShift(ShiftState.OFF)
            }
            ShiftState.LOCKED -> setShift(ShiftState.OFF)
        }
    }

    private fun setShift(state: ShiftState) {
        if (shift == state) return
        shift = state
        listener.onShiftChanged(state)
    }

    fun setMode(newMode: KeyboardMode, force: Boolean = false) {
        if (mode == newMode && !force) return
        mode = newMode
        symbolTyped = false
        listener.onModeChanged(newMode)
        if (newMode == KeyboardMode.LETTERS) updateAutoShift()
    }

    /** Re-evaluates automatic capitalisation from the text before the cursor. */
    fun updateAutoShift(notifyAlways: Boolean = false) {
        if (shift == ShiftState.ON || shift == ShiftState.LOCKED) {
            if (notifyAlways) listener.onShiftChanged(shift)
            return
        }
        val want = mode == KeyboardMode.LETTERS && !suppressAutoShift && config.autoCapitalize && shouldCapitalize()
        val next = if (want) ShiftState.AUTO else ShiftState.OFF
        if (next != shift) setShift(next) else if (notifyAlways) listener.onShiftChanged(shift)
    }

    private fun shouldCapitalize(): Boolean {
        when (profile.capsMode) {
            CapsMode.NONE -> return false
            CapsMode.CHARACTERS -> return true
            else -> Unit
        }
        if (composing.isNotEmpty()) return false
        val before = editor.textBefore(64) ?: return false
        if (before.isEmpty()) return true
        val last = before[before.length - 1]
        if (profile.capsMode == CapsMode.WORDS) return Character.isWhitespace(last)
        if (last == '\n') return true
        if (!Character.isWhitespace(last)) return false
        var i = before.length
        while (i > 0 && (before[i - 1] == ' ' || before[i - 1] == '\t')) i--
        if (i == 0) return true
        if (before[i - 1] == '\n') return true
        while (i > 0 && before[i - 1] in CLOSERS) i--
        return i > 0 && before[i - 1] in SENTENCE_END
    }

    private fun suggestionFor(typed: String, context: WordContext = contextBeforeWord()): SuggestionResult {
        val cached = lastResult
        if (cached != null && cached.typed == typed) return cached
        return words.suggest(typed, context).also { lastResult = it }
    }

    /** Drops the cached result, e.g. after the dictionaries, language or word lists changed. */
    fun invalidateSuggestions() {
        lastResult = null
        refreshSuggestions()
    }

    private fun refreshSuggestions() {
        if (!config.suggestions || !profile.allowSuggestions || composing.isEmpty()) {
            clearStrip()
        } else {
            predictionsShown = false
            listener.onSuggestions(suggestionFor(composing.toString()))
        }
    }

    companion object {
        const val KEYCODE_ENTER = 66
        const val KEYCODE_DEL = 67
        const val DOUBLE_TAP_MS = 400L
        private const val ATTACHING = ".,!?;:"
        private const val SENTENCE_END = ".!?"
        private const val CLOSERS = "\"')]"
    }
}
