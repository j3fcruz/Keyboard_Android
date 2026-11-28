package com.patronhubdevs.keyboard

import com.patronhubdevs.keyboard.ime.InputLogic
import com.patronhubdevs.keyboard.ime.LogicConfig
import com.patronhubdevs.keyboard.ime.ShiftState
import com.patronhubdevs.keyboard.keyboard.KeyType
import com.patronhubdevs.keyboard.keyboard.KeyboardMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InputLogicTest {
    private val plain = TYPE_TEXT // no auto-caps flags

    // ---- character insertion ----

    @Test fun typesCharactersInOrder() {
        val h = Harness(inputType = plain).type("hello world")
        assertEquals("hello world", h.text)
        assertEquals(0, h.editor.batchDepth)
    }

    @Test fun wordIsComposedUntilSeparator() {
        val h = Harness(inputType = plain).type("hel")
        assertEquals("hel", h.editor.composing)
        h.type(" ")
        assertEquals("", h.editor.composing)
    }

    @Test fun rapidTypingProducesNoDuplicates() {
        val h = Harness(inputType = plain)
        val sentence = "the people are going there because they have good friend "
        repeat(20) { h.type(sentence) }
        assertEquals(sentence.repeat(20), h.text)
    }

    @Test fun insertsAtCursorInMiddleOfText() {
        val h = Harness(initial = "ab cd", inputType = plain)
        h.userMove(2)
        h.type("X")
        assertEquals("abX cd", h.text)
    }

    @Test fun midWordTypingIsNeverCorrected() {
        val h = Harness(initial = "heo", inputType = plain)
        h.userMove(2)
        h.type("l")
        h.userMove(4)
        assertEquals("helo", h.text)
    }

    @Test fun typingReplacesSelection() {
        val h = Harness(initial = "good morning", inputType = plain)
        h.userMove(0, 4)
        h.type("a")
        assertEquals("a morning", h.text)
    }

    // ---- backspace ----

    @Test fun backspaceRemovesComposingCharacters() {
        val h = Harness(inputType = plain).type("help\b\b")
        assertEquals("he", h.text)
        assertEquals("he", h.editor.composing)
        h.type("\b\b\b")
        assertEquals("", h.text)
    }

    @Test fun backspaceDeletesCommittedText() {
        val h = Harness(initial = "good day", inputType = plain).type("\b\b\b")
        assertEquals("good ", h.text)
    }

    @Test fun backspaceDeletesSelection() {
        val h = Harness(initial = "good morning", inputType = plain)
        h.userMove(4, 12)
        h.type("\b")
        assertEquals("good", h.text)
    }

    @Test fun backspaceDeletesWholeEmojiSequences() {
        val family = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67" // man+ZWJ+woman+ZWJ+girl
        val flag = "\uD83C\uDDF5\uD83C\uDDED" // PH flag
        val h = Harness(initial = "a\uD83D\uDE00$flag$family", inputType = plain)
        h.type("\b"); assertEquals("a\uD83D\uDE00$flag", h.text)
        h.type("\b"); assertEquals("a\uD83D\uDE00", h.text)
        h.type("\b"); assertEquals("a", h.text)
    }

    @Test fun backspaceOnEmptyFieldSendsDeleteKey() {
        val h = Harness(inputType = plain).type("\b")
        assertEquals(listOf(InputLogic.KEYCODE_DEL), h.editor.keys)
    }

    @Test fun wordBackspaceRemovesWholeWord() {
        val h = Harness(initial = "good morning ", inputType = plain)
        h.logic.onBackspace(wholeWord = true)
        assertEquals("good ", h.text)
    }

    // ---- shift and caps lock ----

    @Test fun shiftCapitalisesOneLetter() {
        val h = Harness(inputType = plain).shift().type("ab")
        assertEquals("Ab", h.text)
        assertEquals(ShiftState.OFF, h.logic.shift)
    }

    @Test fun doubleTapShiftLocksCaps() {
        val h = Harness(inputType = plain).shift().shift()
        assertEquals(ShiftState.LOCKED, h.logic.shift)
        h.type("abc ")
        assertEquals("ABC ", h.text)
        h.shift()
        assertEquals(ShiftState.OFF, h.logic.shift)
        h.type("d")
        assertEquals("ABC d", h.text)
    }

    @Test fun slowSecondShiftTapTurnsShiftOff() {
        val h = Harness(inputType = plain).shift()
        h.now += 2_000
        h.shift()
        assertEquals(ShiftState.OFF, h.logic.shift)
    }

    @Test fun autoCapitalisesSentences() {
        val h = Harness()
        assertEquals(ShiftState.AUTO, h.logic.shift)
        h.type("good. the")
        assertEquals("Good. The", h.text)
    }

    @Test fun autoCapitalisesAfterNewline() {
        val h = Harness(inputType = TYPE_TEXT or CAP_SENTENCES or MULTI_LINE).type("good\nthe")
        assertEquals("Good\nThe", h.text)
    }

    @Test fun autoCapCanBeDismissedWithShift() {
        val h = Harness().shift().type("a")
        assertEquals("a", h.text)
    }

    @Test fun autoCapOffSettingIsRespected() {
        val h = Harness(config = LogicConfig(autoCapitalize = false)).type("good. the")
        assertEquals("good. the", h.text)
    }

    @Test fun capWordsAndCapCharactersModes() {
        assertEquals("Good World", Harness(inputType = TYPE_TEXT or CAP_WORDS).type("good world").text)
        assertEquals("GOOD", Harness(inputType = TYPE_TEXT or CAP_CHARS).type("good").text)
    }

    // ---- symbols ----

    @Test fun symbolModeSwitchesAndReturnsAfterSpace() {
        val h = Harness(inputType = plain).type("good")
        h.key(KeyType.MODE_SYMBOLS)
        assertEquals(KeyboardMode.SYMBOLS, h.mode)
        h.type("!")
        assertEquals(KeyboardMode.SYMBOLS, h.mode)
        h.type(" ")
        assertEquals(KeyboardMode.LETTERS, h.mode)
        assertEquals("good! ", h.text)
    }

    @Test fun secondarySymbolsAndBackToLetters() {
        val h = Harness(inputType = plain)
        h.key(KeyType.MODE_SYMBOLS).key(KeyType.MODE_SYMBOLS_ALT)
        assertEquals(KeyboardMode.SYMBOLS_ALT, h.mode)
        h.type("€")
        h.key(KeyType.MODE_LETTERS)
        assertEquals(KeyboardMode.LETTERS, h.mode)
        assertEquals("€", h.text)
    }

    @Test fun digitsInsideAWordStayInTheWord() {
        assertEquals("b4 ", Harness(inputType = plain).type("b4 ").text)
    }

    // ---- emoji / verbatim text ----

    @Test fun emojiInsertionCommitsPendingWordUncorrected() {
        val h = Harness(inputType = plain).type("helo")
        h.logic.onText("\uD83D\uDE00"); h.sync()
        assertEquals("helo\uD83D\uDE00", h.text)
        assertEquals("", h.editor.composing)
    }

    @Test fun pastedTextIsInsertedVerbatim() {
        val h = Harness(inputType = plain)
        h.logic.onText("Teh quick\nbrown"); h.sync()
        assertEquals("Teh quick\nbrown", h.text)
    }

    // ---- enter ----

    @Test fun enterPerformsEditorAction() {
        val h = Harness(inputType = plain, imeOptions = 3 /* SEARCH */).type("test\n")
        assertEquals(listOf(3), h.editor.actions)
        assertEquals("test", h.text)
    }

    @Test fun enterInsertsNewlineInMultilineField() {
        val h = Harness(inputType = plain or MULTI_LINE, imeOptions = 0x40000000 or 4).type("a\nb")
        assertEquals("a\nb", h.text)
        assertTrue(h.editor.actions.isEmpty())
    }

    @Test fun enterSendsKeyEventWhenNoActionAndSingleLine() {
        val h = Harness(inputType = plain).type("a\n")
        assertEquals(listOf(InputLogic.KEYCODE_ENTER), h.editor.keys)
    }

    // ---- suggestions and auto-correction ----

    @Test fun suggestionsAppearWhileTyping() {
        val h = Harness(inputType = plain).type("he")
        val s = assertNotNullAnd(h.suggestions)
        assertTrue(s.suggestions.contains("hello"))
        assertTrue(s.suggestions.contains("help"))
    }

    @Test fun pickingSuggestionCommitsWordAndSpace() {
        val h = Harness(inputType = plain).type("hel")
        h.logic.pickSuggestion("hello"); h.sync()
        assertEquals("hello ", h.text)
        h.type(".")
        assertEquals("hello.", h.text)
    }

    @Test fun spaceAfterPickedSuggestionIsNotDoubled() {
        val h = Harness(inputType = plain).type("hel")
        h.logic.pickSuggestion("hello"); h.sync()
        h.type(" world")
        assertEquals("hello world", h.text)
    }

    @Test fun autoCorrectsOnSpace() {
        assertEquals("the ", Harness(inputType = plain).type("teh ").text)
        assertEquals("hello ", Harness(inputType = plain).type("helo ").text)
        assertEquals("because ", Harness(inputType = plain).type("becuase ").text)
    }

    @Test fun autoCorrectsOnPunctuationAndEnter() {
        assertEquals("the.", Harness(inputType = plain).type("teh.").text)
        assertEquals("the\n", Harness(inputType = plain or MULTI_LINE).type("teh\n").text)
    }

    @Test fun autoCorrectKeepsCapitalisation() {
        assertEquals("The ", Harness().type("teh ").text)
        val h = Harness(inputType = plain).shift().shift().type("teh ")
        assertEquals("THE ", h.text)
    }

    @Test fun validWordsAreNotCorrected() {
        assertEquals("help test word ", Harness(inputType = plain).type("help test word ").text)
    }

    @Test fun backspaceUndoesAutoCorrectionAndLearnsWord() {
        val h = Harness(inputType = plain).type("teh \b")
        assertEquals("teh ", h.text)
        assertTrue(h.learned.isKnown("teh"))
        h.type("teh ")
        assertEquals("teh teh ", h.text)
    }

    @Test fun autoCorrectOffSettingIsRespected() {
        val h = Harness(inputType = plain, config = LogicConfig(autoCorrect = false)).type("teh ")
        assertEquals("teh ", h.text)
    }

    @Test fun suggestionsOffHidesStripButStillCorrects() {
        val h = Harness(inputType = plain, config = LogicConfig(suggestions = false)).type("teh")
        assertNull(h.suggestions)
        h.type(" ")
        assertEquals("the ", h.text)
    }

    @Test fun contractionsAndPronounI() {
        assertEquals("don't ", Harness(inputType = plain).type("dont ").text)
        assertEquals("I'm ", Harness(inputType = plain).type("im ").text)
        assertEquals("I ", Harness(inputType = plain).type("i ").text)
    }

    @Test fun blockedWordsAreAcceptedButNeverSuggested() {
        val h = Harness(inputType = plain).type("dam")
        assertFalse(assertNotNullAnd(h.suggestions).suggestions.contains("damn"))
        h.type("n ")
        assertEquals("damn ", h.text)
    }

    @Test fun doubleSpaceInsertsPeriod() {
        assertEquals("Good. ", Harness().type("good  ").text)
        assertEquals("good  ", Harness(inputType = plain, config = LogicConfig(doubleSpacePeriod = false)).type("good  ").text)
    }

    @Test fun textShortcutExpandsAndCanBeUndone() {
        val h = Harness(inputType = plain)
        h.engine.personal.shortcuts = mapOf("omw" to "On my way!")
        h.type("omw ")
        assertEquals("On my way! ", h.text)
        h.type("\b")
        assertEquals("omw ", h.text)
    }

    @Test fun personalDictionaryWordsAreValidAndSuggested() {
        val h = Harness(inputType = plain)
        h.engine.personal.words = setOf("PatronHubDevs")
        h.type("patr")
        assertTrue(assertNotNullAnd(h.suggestions).suggestions.contains("PatronHubDevs"))
        h.type("onhubdevs ")
        assertEquals("patronhubdevs ", h.text)
    }

    @Test fun repeatedUnknownWordIsLearnedAndNoLongerCorrected() {
        val h = Harness(inputType = plain, config = LogicConfig(autoCorrect = false)).type("zorblat zorblat ")
        assertTrue(h.learned.isKnown("zorblat"))
    }

    @Test fun filipinoWordsAreValidInFilipinoMode() {
        assertEquals("salamat po ", Harness(inputType = plain, language = "fil").type("salamat po ").text)
        assertEquals("salamat ", Harness(inputType = plain, language = "fil").type("salamta ").text)
        // English still works in Filipino (Taglish) mode.
        assertEquals("hello ", Harness(inputType = plain, language = "fil").type("hello ").text)
    }

    // ---- sensitive and special fields ----

    @Test fun passwordFieldHasNoComposingSuggestionsCorrectionOrLearning() {
        val h = Harness(inputType = TYPE_TEXT or 0x80 /* PASSWORD */).type("teh zorblat zorblat ")
        assertEquals("teh zorblat zorblat ", h.text)
        assertEquals("", h.editor.composing)
        assertEquals(0, h.suggestionEvents)
        assertEquals(0, h.learned.size())
        assertEquals(ShiftState.OFF, h.logic.shift)
    }

    @Test fun noSuggestionsFlagAndEmailAndUrlTypeDirectly() {
        for (type in listOf(TYPE_TEXT or NO_SUGGESTIONS, TYPE_TEXT or 0x20, TYPE_TEXT or 0x10)) {
            val h = Harness(inputType = type).type("teh  ")
            assertEquals("teh  ", h.text)
            assertEquals(0, h.suggestionEvents)
        }
    }

    @Test fun incognitoFieldSuggestsButDoesNotLearn() {
        val h = Harness(inputType = plain, imeOptions = 0x1000000).type("zorblat zorblat he")
        assertNotNull(h.suggestions)
        assertEquals(0, h.learned.size())
    }

    @Test fun learningOffSettingIsRespected() {
        val h = Harness(inputType = plain, config = LogicConfig(learnWords = false)).type("zorblat zorblat ")
        assertEquals(0, h.learned.size())
    }

    @Test fun numericFieldTypesDigitsDirectly() {
        val h = Harness(inputType = 0x2 /* NUMBER */).type("12.5")
        assertEquals("12.5", h.text)
        assertEquals(KeyboardMode.NUMERIC, h.mode)
        assertEquals(0, h.suggestionEvents)
    }

    // ---- lifecycle, cursor movement, orientation ----

    @Test fun cursorMoveFinishesComposingWithoutLosingText() {
        val h = Harness(initial = "good ", inputType = plain).type("hel")
        h.userMove(0)
        assertEquals("", h.editor.composing)
        assertNull(h.suggestions)
        h.type("x")
        assertEquals("xgood hel", h.text)
    }

    @Test fun recapturesWordAfterDeletingSpace() {
        val h = Harness(inputType = plain).type("hel \b")
        h.type("o ")
        assertEquals("hello ", h.text)
    }

    @Test fun restartingInputDropsStateAndDoesNotDuplicate() {
        val h = Harness(inputType = plain).type("hel")
        // The service calls finishComposingText + finishInput when the view goes away,
        // and startInput again afterwards (also what happens across an orientation change).
        h.editor.finishComposing(); h.logic.finishInput()
        h.logic.startInput(com.patronhubdevs.keyboard.ime.EditorProfile.from(plain, 0))
        assertEquals("", h.logic.composingText)
        h.type("p me ")
        assertEquals("help me ", h.text)
    }

    @Test fun modeAndShiftResetOnNewField() {
        val h = Harness(inputType = plain).shift().shift()
        h.key(KeyType.MODE_SYMBOLS)
        h.logic.startInput(com.patronhubdevs.keyboard.ime.EditorProfile.from(plain, 0))
        assertEquals(KeyboardMode.LETTERS, h.mode)
        assertEquals(ShiftState.OFF, h.logic.shift)
    }

    @Test fun switchingBetweenFieldsKeepsEachFieldsRules() {
        val h = Harness(inputType = plain).type("teh")
        h.editor.finishComposing(); h.logic.finishInput()
        h.logic.startInput(com.patronhubdevs.keyboard.ime.EditorProfile.from(TYPE_TEXT or 0x80, 0))
        h.type(" teh ")
        assertEquals("teh teh ", h.text)
    }

    // ---- Phase 2 regressions: per-word state must not survive a user cursor move (KB-03..05) ----

    @Test fun autoCorrectUndoDoesNotFireAfterCursorMove() {
        val h = Harness(initial = "say the ", inputType = plain).type("teh ")
        assertEquals("say the the ", h.text)
        h.userMove(8).type("\b")
        assertEquals("say the", h.text.substring(0, 7))
        assertEquals("say thethe ", h.text) // ordinary backspace removed the space before the cursor
    }

    @Test fun spaceIsNotSwallowedAfterPickThenCursorMove() {
        val h = Harness(initial = "a b", inputType = plain)
        h.userMove(0).type("hel")
        h.logic.pickSuggestion("hello"); h.sync()
        assertEquals("hello a b", h.text)
        h.userMove(h.text.length - 1).type(" ")
        assertEquals("hello a  b", h.text)
    }

    @Test fun noDoubleSpacePeriodAfterCursorMove() {
        val h = Harness(initial = "x yz", inputType = plain)
        h.userMove(4).type(" ")
        h.userMove(2).type(" ")
        assertEquals("x  yz ", h.text)
    }

    @Test fun undoStillWorksWithoutCursorMove() {
        assertEquals("teh ", Harness(inputType = plain).type("teh \b").text)
    }

    private fun <T> assertNotNullAnd(value: T?): T {
        assertNotNull(value)
        return value!!
    }
}
