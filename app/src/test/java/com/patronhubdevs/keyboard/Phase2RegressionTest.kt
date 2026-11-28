package com.patronhubdevs.keyboard

import com.patronhubdevs.keyboard.ime.EditorProfile
import com.patronhubdevs.keyboard.ime.InputLogic
import com.patronhubdevs.keyboard.ime.ShiftState
import com.patronhubdevs.keyboard.keyboard.KeyboardMode
import com.patronhubdevs.keyboard.settings.KeyboardSettings
import com.patronhubdevs.keyboard.suggestions.SuggestionResult
import com.patronhubdevs.keyboard.suggestions.WordContext
import com.patronhubdevs.keyboard.suggestions.WordSource
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class Phase2RegressionTest {

    // KB-15: shortcut keys must be normalised the same way the engine looks them up.
    @Test fun shortcutKeysIgnoreTheDeviceLocale() {
        val saved = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            val key = KeyboardSettings.cleanShortcut("IMO")
            assertEquals("imo", key)
            val engine = miniVocabulary().apply { personal.shortcuts = mapOf(key!! to "in my opinion") }
            assertEquals("in my opinion", engine.expandShortcut("imo"))
        } finally {
            Locale.setDefault(saved)
        }
    }

    private class CountingSource(val inner: WordSource) : WordSource by inner {
        var suggestCalls = 0
        override fun suggest(typed: String, context: WordContext): SuggestionResult { suggestCalls++; return inner.suggest(typed, context) }
    }

    private fun countingHarness(): Pair<CountingSource, Pair<FakeEditor, InputLogic>> {
        val engine = miniVocabulary()
        val source = CountingSource(engine)
        val editor = FakeEditor()
        val logic = InputLogic(editor, source, object : InputLogic.Listener {
            override fun onSuggestions(result: SuggestionResult?) {}
            override fun onShiftChanged(state: ShiftState) {}
            override fun onModeChanged(mode: KeyboardMode) {}
        })
        logic.startInput(EditorProfile.from(TYPE_TEXT, 0))
        return source to (editor to logic)
    }

    // KB-06: committing a word reuses the suggestion already computed for it.
    @Test fun commitReusesTheLastSuggestionResult() {
        val (source, pair) = countingHarness()
        val (editor, logic) = pair
        "teh ".forEach { logic.onChar(it.toString()) }
        assertEquals("the ", editor.toString())
        assertEquals(3, source.suggestCalls) // one per letter, none extra at the space
    }

    @Test fun commitStillCorrectsWhenTheStripIsOff() {
        val (source, pair) = countingHarness()
        val (editor, logic) = pair
        logic.config = logic.config.copy(suggestions = false)
        "teh ".forEach { logic.onChar(it.toString()) }
        assertEquals("the ", editor.toString())
        assertEquals(1, source.suggestCalls) // computed once, at commit
    }
}
