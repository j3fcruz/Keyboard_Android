package com.patronhubdevs.keyboard

import com.patronhubdevs.keyboard.ime.CapsMode
import com.patronhubdevs.keyboard.ime.EditorProfile
import com.patronhubdevs.keyboard.ime.EnterAction
import com.patronhubdevs.keyboard.keyboard.FieldVariant
import com.patronhubdevs.keyboard.keyboard.KeyboardMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorProfileTest {
    @Test fun plainTextAllowsEverything() {
        val p = EditorProfile.from(TYPE_TEXT or CAP_SENTENCES, 0)
        assertEquals(KeyboardMode.LETTERS, p.baseMode)
        assertTrue(p.allowSuggestions && p.allowAutoCorrect && p.allowLearning)
        assertEquals(CapsMode.SENTENCES, p.capsMode)
        assertFalse(p.isPassword)
    }

    @Test fun allPasswordVariationsAreSensitive() {
        val types = listOf(TYPE_TEXT or 0x80, TYPE_TEXT or 0x90, TYPE_TEXT or 0xe0, 0x2 or 0x10)
        for (t in types) {
            val p = EditorProfile.from(t or CAP_SENTENCES, 0)
            assertTrue(p.isPassword)
            assertFalse(p.allowSuggestions || p.allowAutoCorrect || p.allowLearning)
            assertEquals(CapsMode.NONE, p.capsMode)
        }
    }

    @Test fun emailAndUrlVariants() {
        val email = EditorProfile.from(TYPE_TEXT or 0x20, 0)
        assertEquals(FieldVariant.EMAIL, email.variant)
        assertFalse(email.allowAutoCorrect)
        assertEquals(FieldVariant.EMAIL, EditorProfile.from(TYPE_TEXT or 0xd0, 0).variant)
        val url = EditorProfile.from(TYPE_TEXT or 0x10, 0)
        assertEquals(FieldVariant.URL, url.variant)
        assertFalse(url.allowSuggestions)
    }

    @Test fun numberPhoneAndDateFields() {
        assertEquals(KeyboardMode.NUMERIC, EditorProfile.from(0x2, 0).baseMode)
        assertEquals(KeyboardMode.NUMERIC, EditorProfile.from(0x2 or 0x2000, 0).baseMode) // decimal
        assertEquals(KeyboardMode.PHONE, EditorProfile.from(0x3, 0).baseMode)
        assertEquals(KeyboardMode.NUMERIC, EditorProfile.from(0x4, 0).baseMode)
        assertFalse(EditorProfile.from(0x2, 0).allowSuggestions)
    }

    @Test fun enterActions() {
        assertEquals(EnterAction.GO, EditorProfile.from(TYPE_TEXT, 2).action)
        assertEquals(EnterAction.SEARCH, EditorProfile.from(TYPE_TEXT, 3).action)
        assertEquals(EnterAction.SEND, EditorProfile.from(TYPE_TEXT, 4).action)
        assertEquals(EnterAction.NEXT, EditorProfile.from(TYPE_TEXT, 5).action)
        assertEquals(EnterAction.DONE, EditorProfile.from(TYPE_TEXT, 6).action)
        assertEquals(EnterAction.PREVIOUS, EditorProfile.from(TYPE_TEXT, 7).action)
        assertEquals(EnterAction.NONE, EditorProfile.from(TYPE_TEXT, 0).action)
        assertEquals(EnterAction.NONE, EditorProfile.from(TYPE_TEXT, 1).action)
        // IME_FLAG_NO_ENTER_ACTION wins (multi-line chat boxes).
        assertEquals(EnterAction.NONE, EditorProfile.from(TYPE_TEXT or MULTI_LINE, 0x40000000 or 4).action)
        // Extra flag bits do not disturb the action.
        assertEquals(EnterAction.SEARCH, EditorProfile.from(TYPE_TEXT, 0x2000000 or 3).action)
    }

    @Test fun multilineNoSuggestionsIncognitoAndNull() {
        assertTrue(EditorProfile.from(TYPE_TEXT or MULTI_LINE, 0).isMultiline)
        assertFalse(EditorProfile.from(TYPE_TEXT, 0).isMultiline)
        assertFalse(EditorProfile.from(TYPE_TEXT or NO_SUGGESTIONS, 0).allowSuggestions)
        val incognito = EditorProfile.from(TYPE_TEXT, 0x1000000)
        assertTrue(incognito.allowSuggestions)
        assertFalse(incognito.allowLearning)
        val raw = EditorProfile.from(0, 0)
        assertTrue(raw.rawKeyEvents)
        assertFalse(raw.allowSuggestions)
    }

    @Test fun capsModes() {
        assertEquals(CapsMode.WORDS, EditorProfile.from(TYPE_TEXT or CAP_WORDS, 0).capsMode)
        assertEquals(CapsMode.CHARACTERS, EditorProfile.from(TYPE_TEXT or CAP_CHARS, 0).capsMode)
        assertEquals(CapsMode.NONE, EditorProfile.from(TYPE_TEXT, 0).capsMode)
    }
}
