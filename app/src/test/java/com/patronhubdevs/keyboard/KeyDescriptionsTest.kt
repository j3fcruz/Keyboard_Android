package com.patronhubdevs.keyboard

import com.patronhubdevs.keyboard.ime.EnterAction
import com.patronhubdevs.keyboard.ime.ShiftState
import com.patronhubdevs.keyboard.keyboard.Key
import com.patronhubdevs.keyboard.keyboard.KeyDescriptions
import com.patronhubdevs.keyboard.keyboard.KeyType
import com.patronhubdevs.keyboard.keyboard.KeyboardMode
import com.patronhubdevs.keyboard.keyboard.LayoutFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** KB-02: every key on every layout has a spoken label. */
class KeyDescriptionsTest {
    @Test fun everyKeyOnEveryLayoutHasANonBlankLabel() {
        for (mode in KeyboardMode.values()) for (lang in listOf(false, true)) {
            val layout = LayoutFactory.build(LayoutFactory.Options(mode, languageKey = lang, spaceLabel = if (lang) "English" else ""))
            for (key in layout.rows.flatMap { it.keys }) {
                for (shift in ShiftState.values()) {
                    assertTrue("$mode ${key.type} '${key.label}'", KeyDescriptions.describe(key, shift, EnterAction.NONE).isNotBlank())
                }
            }
        }
    }

    @Test fun functionalKeysAndStates() {
        assertEquals("Delete", KeyDescriptions.describe(Key(KeyType.BACKSPACE), ShiftState.OFF, EnterAction.NONE))
        assertEquals("Caps lock, on", KeyDescriptions.describe(Key(KeyType.SHIFT), ShiftState.LOCKED, EnterAction.NONE))
        assertEquals("Shift, on", KeyDescriptions.describe(Key(KeyType.SHIFT), ShiftState.AUTO, EnterAction.NONE))
        assertEquals("Search", KeyDescriptions.describe(Key(KeyType.ENTER), ShiftState.OFF, EnterAction.SEARCH))
        assertEquals("Space, Filipino", KeyDescriptions.describe(Key(KeyType.SPACE, "Filipino", " "), ShiftState.OFF, EnterAction.NONE))
    }

    @Test fun lettersAndSymbols() {
        assertEquals("a", KeyDescriptions.describeChar("a", false))
        assertEquals("Capital A", KeyDescriptions.describeChar("a", true))
        assertEquals("Period", KeyDescriptions.describeChar(".", true))
        assertEquals("Peso sign", KeyDescriptions.describeChar("₱", false))
        assertEquals("7", KeyDescriptions.describeChar("7", false))
    }
}
