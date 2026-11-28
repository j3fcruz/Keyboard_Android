package com.patronhubdevs.keyboard

import com.patronhubdevs.keyboard.keyboard.FieldVariant
import com.patronhubdevs.keyboard.keyboard.KeyType
import com.patronhubdevs.keyboard.keyboard.KeyboardMode
import com.patronhubdevs.keyboard.keyboard.LayoutFactory
import com.patronhubdevs.keyboard.keyboard.LayoutFactory.Options
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutFactoryTest {
    private fun outputs(o: Options) = LayoutFactory.build(o).rows.flatMap { r -> r.keys.filter { it.type == KeyType.CHAR }.map { it.output } }
    private fun types(o: Options) = LayoutFactory.build(o).rows.flatMap { r -> r.keys.map { it.type } }

    @Test fun lettersLayoutIsCompleteQwerty() {
        val o = Options(KeyboardMode.LETTERS)
        val layout = LayoutFactory.build(o)
        assertEquals(4, layout.rows.size)
        assertEquals("qwertyuiop", layout.rows[0].keys.joinToString("") { it.output })
        assertTrue(outputs(o).containsAll(('a'..'z').map { it.toString() }))
        val t = types(o)
        for (required in listOf(KeyType.SHIFT, KeyType.BACKSPACE, KeyType.ENTER, KeyType.SPACE, KeyType.MODE_SYMBOLS, KeyType.EMOJI)) {
            assertEquals(1, t.count { it == required })
        }
    }

    @Test fun everyRowHasTheSameTotalWidth() {
        for (mode in listOf(KeyboardMode.LETTERS, KeyboardMode.SYMBOLS, KeyboardMode.SYMBOLS_ALT)) {
            for (variant in FieldVariant.values()) for (lang in listOf(false, true)) for (num in listOf(false, true)) {
                val rows = LayoutFactory.build(Options(mode, variant, num, lang)).rows
                for (r in rows) assertEquals(10f, r.totalWeight)
            }
        }
    }

    @Test fun numberRowIsOptionalAndReplacesHints() {
        val without = LayoutFactory.build(Options(KeyboardMode.LETTERS))
        assertEquals("1", without.rows[0].keys[0].hint)
        assertEquals("1", without.rows[0].keys[0].alternates[0])
        val with = LayoutFactory.build(Options(KeyboardMode.LETTERS, numberRow = true))
        assertEquals(5, with.rows.size)
        assertEquals("1234567890", with.rows[0].keys.joinToString("") { it.output })
        assertEquals(null, with.rows[1].keys[0].hint)
    }

    @Test fun filipinoEnyeIsAvailableOnN() {
        val n = LayoutFactory.build(Options(KeyboardMode.LETTERS)).rows.flatMap { it.keys }.first { it.output == "n" }
        assertTrue(n.alternates.contains("ñ"))
    }

    @Test fun emailAndUrlBottomRows() {
        assertTrue(outputs(Options(KeyboardMode.LETTERS, FieldVariant.EMAIL)).contains("@"))
        assertTrue(outputs(Options(KeyboardMode.LETTERS, FieldVariant.URL)).contains("/"))
        assertFalse(outputs(Options(KeyboardMode.LETTERS)).contains("@"))
    }

    @Test fun languageKeyOnlyWhenRequested() {
        assertFalse(types(Options(KeyboardMode.LETTERS)).contains(KeyType.LANGUAGE))
        assertTrue(types(Options(KeyboardMode.LETTERS, languageKey = true)).contains(KeyType.LANGUAGE))
    }

    @Test fun symbolLayoutsLinkToEachOther() {
        assertTrue(types(Options(KeyboardMode.SYMBOLS)).containsAll(listOf(KeyType.MODE_SYMBOLS_ALT, KeyType.MODE_LETTERS)))
        assertTrue(types(Options(KeyboardMode.SYMBOLS_ALT)).containsAll(listOf(KeyType.MODE_SYMBOLS, KeyType.MODE_LETTERS)))
        assertTrue(outputs(Options(KeyboardMode.SYMBOLS)).containsAll(listOf("@", "#", "₱", "?", "!")))
    }

    @Test fun numericAndPhonePads() {
        val num = Options(KeyboardMode.NUMERIC)
        assertTrue(outputs(num).containsAll("0123456789.,-".map { it.toString() }))
        assertTrue(types(num).containsAll(listOf(KeyType.BACKSPACE, KeyType.ENTER)))
        assertTrue(outputs(Options(KeyboardMode.PHONE)).containsAll(listOf("+", "*", "#")))
    }

    @Test fun noDuplicateCharacterKeysWithinALayout() {
        for (mode in KeyboardMode.values()) {
            val out = outputs(Options(mode))
            assertEquals(out.size, out.toSet().size)
        }
    }
}
