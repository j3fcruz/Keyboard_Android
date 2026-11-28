package com.patronhubdevs.keyboard

import com.patronhubdevs.keyboard.clipboard.ClipboardHistory
import com.patronhubdevs.keyboard.language.LanguageMode
import com.patronhubdevs.keyboard.language.LearnedBigrams
import com.patronhubdevs.keyboard.settings.KeyboardSettings
import com.patronhubdevs.keyboard.settings.ShortcutCodec
import com.patronhubdevs.keyboard.suggestions.LearnedWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Local data structures and settings rules (kept from the 1.1 suggestion tests). */
class CoreDataTest {
    @Test fun learnedWordsPersistAcrossSerialisation() {
        val a = LearnedWords()
        a.learn("zorblat"); assertFalse(a.isKnown("zorblat"))
        a.learn("zorblat"); assertTrue(a.isKnown("zorblat"))
        a.confirm("quux")
        a.learn("x"); a.learn("12345"); a.learn("has space")
        val b = LearnedWords().apply { load(a.serialize()) }
        assertTrue(b.isKnown("zorblat") && b.isKnown("quux"))
        assertEquals(2, b.size())
        b.clear(); assertEquals(0, b.size())
    }

    @Test fun learnedWordPairsPersistAndClear() {
        val a = LearnedBigrams()
        a.learn("salamat", "po"); a.learn("salamat", "po"); a.learn("good", "morning")
        val b = LearnedBigrams().apply { load(a.serialize()) }
        assertEquals(listOf("po" to 2), b.followers("salamat"))
        assertEquals(2, b.size())
        b.clear(); assertEquals(0, b.size())
    }

    @Test fun shortcutCodecRoundTrips() {
        val map = mapOf("omw" to "On my way!", "addr" to "Line 1\nLine 2\tTabbed \\ slash", "e" to "")
        assertEquals(map, ShortcutCodec.decode(ShortcutCodec.encode(map)))
        assertTrue(ShortcutCodec.decode(null).isEmpty() && ShortcutCodec.decode("").isEmpty())
    }

    @Test fun settingsValidationAndLanguageModes() {
        assertEquals("Juan", KeyboardSettings.cleanWord("  Juan "))
        assertNull(KeyboardSettings.cleanWord("two words"))
        assertEquals("omw", KeyboardSettings.cleanShortcut(" OMW "))
        assertNull(KeyboardSettings.cleanShortcut("o m w"))
        assertNull(KeyboardSettings.cleanShortcut("1st"))
        assertEquals(LanguageMode.AUTO, KeyboardSettings().languageMode)
        assertEquals(LanguageMode.FILIPINO, LanguageMode.ENGLISH.next())
        assertEquals(LanguageMode.AUTO, LanguageMode.FILIPINO.next())
        assertEquals(LanguageMode.ENGLISH, LanguageMode.AUTO.next())
        assertFalse(KeyboardSettings().sound)
    }

    /** Settings saved by 1.0/1.1 carry over to the 1.2 language modes. */
    @Test fun legacyLanguageSettingsMigrate() {
        assertEquals(LanguageMode.AUTO to true, KeyboardSettings.migrateLegacyLanguages(setOf("en", "fil")))
        assertEquals(LanguageMode.ENGLISH to false, KeyboardSettings.migrateLegacyLanguages(setOf("en")))
        assertEquals(LanguageMode.FILIPINO to false, KeyboardSettings.migrateLegacyLanguages(setOf("fil")))
        assertNull(KeyboardSettings.migrateLegacyLanguages(null))
        assertNull(KeyboardSettings.migrateLegacyLanguages(emptySet()))
    }

    @Test fun clipboardHistoryIsBoundedAndDeduplicated() {
        val h = ClipboardHistory(capacity = 3)
        listOf("a", "b", "a", "c", "d", "  ").forEach { h.add(it) }
        assertEquals(listOf("d", "c", "a"), h.snapshot())
        h.remove("c"); assertEquals(listOf("d", "a"), h.snapshot())
        h.clear(); assertTrue(h.snapshot().isEmpty())
    }
}
