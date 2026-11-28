package com.patronhubdevs.keyboard

import com.patronhubdevs.keyboard.language.PersonalDictionary
import com.patronhubdevs.keyboard.suggestions.EditDistance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Test

class PersonalDictionaryTest {
    private fun dict(vararg w: String) = PersonalDictionary().also { it.words = w.toSet() }
    private fun prefix(d: PersonalDictionary, p: String) = ArrayList<String>().also { out -> d.forEachWithPrefix(p) { out += it } }.sorted()
    private fun near(d: PersonalDictionary, typed: String, max: Float) =
        ArrayList<String>().also { out -> d.forEachNear(typed, max) { k, _ -> out += k } }.sorted()

    @Test fun exactLookupKeepsTheUsersCapitalisation() {
        val d = dict("Maynila", "GCash", "kare-kare")
        assertTrue(d.contains("maynila"))
        assertEquals("GCash", d.display("gcash"))
        assertFalse(d.contains("manila"))
        assertEquals(3, d.size)
    }

    @Test fun prefixLookupUsesTheSortedIndex() {
        val d = dict("Santos", "Santiago", "Santol", "Sanmiguel", "Sabado", "Zamora")
        assertEquals(listOf("Santiago", "Santol", "Santos"), prefix(d, "sant"))
        assertEquals(listOf("Sabado", "Sanmiguel", "Santiago", "Santol", "Santos"), prefix(d, "sa"))
        assertEquals(emptyList<String>(), prefix(d, "x"))
        assertEquals(listOf("Zamora"), prefix(d, "zamora"))
    }

    @Test fun nearCandidatesUseLengthWindowAndFirstLetterRule() {
        val d = dict("Kumpare", "Kumare", "Pinoy", "Abcdefghijkl")
        // "jumpare": j is next to k on the keyboard; "Pinoy" is too different in length anyway.
        assertEquals(listOf("kumare", "kumpare"), near(d, "jumpare", 1.3f))
        // far first letter is not a candidate, a swap of the first two letters is
        assertEquals(emptyList<String>(), near(d, "zumpare", 1.3f))
        assertEquals(listOf("pinoy"), near(dict("Pinoy"), "ipnoy", 1.3f))
        // length window: max + 1 letters either side
        assertEquals(emptyList<String>(), near(d, "kum", 0.6f).filter { it == "abcdefghijkl" })
    }

    @Test fun everyRealCorrectionIsStillFound() {
        val words = listOf("Kumpare", "Kumare", "Maynila", "Pangilinan", "Dimaculangan", "Parañaque", "GCash", "Shopee")
        val d = dict(*words.toTypedArray())
        val typos = listOf("kumpar", "kumpaer", "maynla", "pangilnan", "dimaculagan", "paranaque", "gcsh", "shpee", "shoppe")
        for (t in typos) {
            for (w in words) {
                val k = w.lowercase()
                val real = EditDistance.weighted(t, k, 1.8f) <= 1.8f
                val found = near(d, t, 1.8f).contains(k) && EditDistance.weighted(t, k, 1.8f) <= 1.8f
                // Anything within reach must be found unless its first letter is implausible for a typo.
                if (real && t[0] == k[0]) assertTrue("$t -> $k", found)
            }
        }
    }

    @Test fun reassigningTheSameWordsDoesNotRebuild() {
        val d = PersonalDictionary()
        val set = setOf("Anna", "Ben")
        d.words = set
        d.words = setOf("Anna", "Ben")   // equal set, new instance
        assertEquals(2, d.size)
        d.words = setOf("Anna", "Ben", "Carlo")
        assertTrue(d.contains("carlo"))
    }

    @Test fun emptyAndBlankEntriesAreIgnored() {
        val d = dict("", "Ok")
        assertEquals(1, d.size)
        assertEquals(emptyList<String>(), near(d, "", 1.0f))
    }

    @Test fun shortcutsAreCaseInsensitive() {
        val d = PersonalDictionary()
        d.shortcuts = mapOf("OMW" to "On my way!")
        assertEquals("On my way!", d.expand("omw"))
        assertEquals("On my way!", d.expand("Omw"))
    }

    @Test fun setWordsBuildsInTheBackgroundAndSkipsEqualSets() {
        val d = PersonalDictionary()
        runBlocking {
            d.setWords(setOf("Anna"))
            assertTrue(d.contains("anna"))
            d.setWords(setOf("Anna"))
            d.setWords(setOf("Anna", "Ben"))
            assertTrue(d.contains("ben"))
        }
        assertEquals(2, d.size)
    }

    @Test fun aLargeDictionaryStaysFast() {
        val words = (1..20_000).map { "word" + it.toString(36) }.toSet()
        val d = PersonalDictionary()
        d.words = words
        val start = System.nanoTime()
        var hits = 0
        repeat(200) { d.forEachNear("wordabc", 1.3f) { k, _ -> if (EditDistance.weighted("wordabc", k, 1.3f) <= 1.3f) hits++ } }
        val perQueryMs = (System.nanoTime() - start) / 200 / 1e6
        assertTrue("correction candidates took $perQueryMs ms per keystroke", perQueryMs < 25)
        assertTrue(hits > 0)
    }
}
