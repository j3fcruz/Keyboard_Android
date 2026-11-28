package com.patronhubdevs.keyboard

import com.patronhubdevs.keyboard.settings.Csv
import com.patronhubdevs.keyboard.settings.ListCodec
import com.patronhubdevs.keyboard.settings.ShortcutList
import com.patronhubdevs.keyboard.settings.WordList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListTransferTest {
    // ---- CSV ----
    @Test fun csvHandlesQuotesCommasAndLineBreaks() {
        val rows = Csv.parse("a,\"b,c\",\"say \"\"hi\"\"\"\r\n\"x\ny\",z\r\n\r\nlast,1")
        assertEquals(listOf(listOf("a", "b,c", "say \"hi\""), listOf("x\ny", "z"), listOf("last", "1")), rows)
    }

    @Test fun csvDetectsSemicolonAndTab() {
        assertEquals(listOf(listOf("a", "b")), Csv.parse("a;b"))
        assertEquals(listOf(listOf("a", "b")), Csv.parse("a\tb"))
    }

    @Test fun csvWriteThenParseRoundTrips() {
        val rows = listOf(listOf("k", "v"), listOf("addr", "Line 1\nLine 2, \"quoted\""), listOf(" pad ", "ñandú 😀"))
        assertEquals(rows, Csv.parse(Csv.write(rows)))
    }

    // ---- decoding ----
    @Test fun decodeStripsBomAndFallsBackToWindows1252() {
        assertEquals("niño", ListCodec.decode(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "niño".toByteArray(Charsets.UTF_8)))
        assertEquals("niño", ListCodec.decode("niño".toByteArray(charset("windows-1252"))))
        assertNull(ListCodec.decode(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0, 0, 0)))
    }

    // ---- dictionary ----
    @Test fun wordsTxtOnePerLineSkipsBlankAndInvalid() {
        val p = WordList.parse("Juan\n\nmaria\r\ntwo words\nJUAN\n")
        assertEquals(listOf("Juan", "maria"), p.words)
        assertEquals(1, p.invalid)
        assertEquals(1, p.duplicatesInFile)
    }

    @Test fun wordsCsvWithHeaderReadsOnlyThatColumn() {
        val p = WordList.parse("id,Word,note\n1,Kapatid,x\n2,Salamat,y")
        assertEquals(listOf("Kapatid", "Salamat"), p.words)
    }

    @Test fun wordsCsvWithoutHeaderReadsEveryCell() {
        assertEquals(listOf("a", "b", "c"), WordList.parse("a,b\nc").words)
    }

    @Test fun mergeNeverDuplicatesAnyCapitalisation() {
        val m = WordList.merge(setOf("Anna"), WordList.parse("anna\nBen\nben\nANNA"))
        assertEquals(setOf("Anna", "Ben"), m.result)
        assertEquals(1, m.summary.added)
        assertEquals(3, m.summary.duplicates)
        // importing the same file again changes nothing
        val again = WordList.merge(m.result, WordList.parse("anna\nBen"))
        assertEquals(m.result, again.result)
        assertEquals(0, again.summary.added)
    }

    @Test fun mergeStopsAtTheLimit() {
        val existing = (1..WordList.MAX_WORDS).map { "w$it" }.toSet()
        val m = WordList.merge(existing, WordList.parse("extra"))
        assertEquals(existing, m.result)
        assertEquals(1, m.summary.overLimit)
    }

    @Test fun addIgnoresCaseDuplicates() {
        assertEquals(setOf("Anna"), WordList.add(setOf("Anna"), "anna"))
        assertEquals(setOf("Anna", "Ben"), WordList.add(setOf("Anna"), "Ben"))
    }

    @Test fun wordExportRoundTripsAsTxtAndCsv() {
        val words = setOf("Zed", "alpha", "Beta")
        val txt = WordList.export(words, csv = false)
        assertEquals("alpha\nBeta\nZed\n", txt)
        assertEquals(words, WordList.parse(txt).words.toSet())
        val csv = WordList.export(words, csv = true)
        assertTrue(csv.startsWith(ListCodec.BOM + "word\r\n"))
        assertEquals(words, WordList.parse(ListCodec.decode(csv.toByteArray())!!).words.toSet())
    }

    // ---- shortcuts ----
    @Test fun shortcutsParseWithAndWithoutHeader() {
        val withHeader = ShortcutList.parse("shortcut,expands_to\nomw,On my way!\naddr,\"Line 1\nLine 2\"")
        assertEquals(mapOf("omw" to "On my way!", "addr" to "Line 1\nLine 2"), withHeader.entries)
        assertEquals(mapOf("omw" to "On my way!"), ShortcutList.parse("OMW,On my way!").entries)
    }

    @Test fun shortcutsRejectBadKeysEmptyExpansionsAndKeepFirstDuplicate() {
        val p = ShortcutList.parse("1bad,x\nok,\nsp ace,x\ngood,first\nGOOD,second\nonlyone")
        assertEquals(mapOf("good" to "first"), p.entries)
        assertEquals(4, p.invalid)
        assertEquals(1, p.duplicatesInFile)
    }

    @Test fun unquotedCommaInExpansionIsNotLost() {
        assertEquals("On my way, soon", ShortcutList.parse("omw,On my way, soon").entries["omw"])
    }

    @Test fun semicolonCsvFromEuropeanExcelImports() {
        assertEquals(mapOf("omw" to "On my way"), ShortcutList.parse("shortcut;expands_to\nomw;On my way").entries)
    }

    @Test fun shortcutImportAddsNewKeepsOrReplacesConflicts() {
        val existing = mapOf("omw" to "On my way", "brb" to "Be right back")
        val parsed = ShortcutList.parse("omw,On my way\nbrb,Back soon\nthx,Thank you")
        val plan = ShortcutList.plan(existing, parsed)
        assertEquals(mapOf("thx" to "Thank you"), plan.additions)
        assertEquals(mapOf("brb" to "Back soon"), plan.conflicts)
        assertEquals(1, plan.identical)

        val (kept, keptSummary) = ShortcutList.apply(existing, plan, replace = false)
        assertEquals("Be right back", kept["brb"])
        assertEquals("Thank you", kept["thx"])
        assertEquals(1, keptSummary.added)
        assertEquals(2, keptSummary.duplicates)

        val (replaced, replacedSummary) = ShortcutList.apply(existing, plan, replace = true)
        assertEquals("Back soon", replaced["brb"])
        assertEquals(1, replacedSummary.replaced)

        // importing the same file twice adds nothing the second time
        val second = ShortcutList.plan(replaced, parsed)
        assertTrue(second.additions.isEmpty() && second.conflicts.isEmpty())
    }

    @Test fun shortcutExportRoundTrips() {
        val map = mapOf("omw" to "On my way!", "addr" to "Line 1\nLine 2, \"x\"", "ñ1" to "ñandú 😀")
        val text = ShortcutList.export(map)
        assertTrue(text.startsWith(ListCodec.BOM + "shortcut,expands_to\r\n"))
        val parsed = ShortcutList.parse(ListCodec.decode(text.toByteArray())!!)
        assertEquals(map, parsed.entries)
        assertFalse(parsed.invalid > 0)
    }

    @Test fun summaryMessages() {
        assertEquals("Nothing to import.", com.patronhubdevs.keyboard.settings.ImportSummary().message("words"))
        assertEquals("Added 2 words. 1 already existed.", com.patronhubdevs.keyboard.settings.ImportSummary(added = 2, duplicates = 1).message("words"))
    }
}
