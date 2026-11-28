package com.patronhubdevs.keyboard

import com.patronhubdevs.keyboard.ime.EditorProfile
import com.patronhubdevs.keyboard.ime.InputLogic
import com.patronhubdevs.keyboard.ime.LogicConfig
import com.patronhubdevs.keyboard.ime.ShiftState
import com.patronhubdevs.keyboard.keyboard.KeyboardMode
import com.patronhubdevs.keyboard.language.LanguageMode
import com.patronhubdevs.keyboard.language.Lexicon
import com.patronhubdevs.keyboard.language.VocabularyManager
import com.patronhubdevs.keyboard.suggestions.SuggestionResult
import com.patronhubdevs.keyboard.suggestions.WordContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The offline language engine against the dictionaries that ship in the APK
 * (app/src/main/assets/dict), loaded from local files only.
 */
class LanguageEngineTest {
    companion object {
        private fun assets(): File =
            listOf(File("src/main/assets"), File("app/src/main/assets")).first { File(it, "dict/en.phlex").exists() }

        /** Loaded once for the whole class; tests switch [VocabularyManager.mode] as needed. */
        val shared: VocabularyManager by lazy { VocabularyManager().apply { load { File(assets(), it).inputStream() } } }
    }

    private fun engine(mode: LanguageMode) = shared.apply { this.mode = mode; reset(); personal.words = emptySet(); personal.shortcuts = emptyMap() }
    private val mid = WordContext(previous = "the", sentenceStart = false)
    private fun auto(e: VocabularyManager, w: String, ctx: WordContext = mid) = e.suggest(w, ctx).autoCorrect

    // ---- dictionaries and initialisation ----

    @Test fun bundledDictionariesLoadFastFromLocalFiles() {
        val started = System.nanoTime()
        val fresh = VocabularyManager().apply { load { File(assets(), it).inputStream() } }
        val ms = (System.nanoTime() - started) / 1e6
        assertTrue(fresh.english!!.lexicon.size > 120_000)
        assertTrue(fresh.filipino!!.lexicon.size > 15_000)
        // JVM, cold. Device timing is measured in the app (Settings › About shows it).
        assertTrue("dictionary load took $ms ms", ms < 3_000)
    }

    @Test fun assetsAreCompact() {
        val total = listOf("en.phlex", "fil.phlex", "en.bigrams", "fil.bigrams").sumOf { File(assets(), "dict/$it").length() }
        assertTrue("assets $total bytes", total < 1_000_000)
    }

    @Test fun offlineByConstruction() {
        val manifest = listOf(File("src/main/AndroidManifest.xml"), File("app/src/main/AndroidManifest.xml")).first { it.exists() }.readText()
        assertFalse(manifest.contains("android.permission.INTERNET"))
        val sources = listOf(File("src/main/java"), File("app/src/main/java")).first { it.exists() }
        val networking = Regex("""java\.net\.|okhttp|HttpURLConnection|Socket\(""")
        sources.walkTopDown().filter { it.extension == "kt" }.forEach { f ->
            assertFalse("network API in ${f.name}", networking.containsMatchIn(f.readText()))
        }
    }

    // ---- validation ----

    @Test fun englishWordsAreValid() {
        val e = engine(LanguageMode.ENGLISH)
        for (w in listOf("the", "keyboard", "because", "tomorrow", "don't", "I'm", "dog's", "colour", "running", "happily", "Monday")) {
            assertNull("$w was corrected", auto(e, w))
            assertTrue(w, e.suggest(w, mid).typedIsValid)
        }
    }

    @Test fun filipinoWordsAreValidIncludingAffixedForms() {
        val e = engine(LanguageMode.FILIPINO)
        for (w in listOf("salamat", "kumusta", "maganda", "hindi", "naman", "talaga", "bahay", "kumain",
            "nagluluto", "kumakain", "magandang", "pag-asa", "pagasa", "dalawampu't", "sinulatan", "kinain")) {
            assertNull("$w was corrected", auto(e, w))
        }
    }

    @Test fun bundledFilipinoWordsAreValidAndDoNotHijackEnglishTypos() {
        val f = engine(LanguageMode.FILIPINO)
        for (w in listOf("pagsulat", "pagbili", "katedral", "arkitektura", "Pangilinan", "Quezon")) assertNull("$w was corrected", auto(f, w))
        assertTrue(shared.filipino!!.lexicon.size > 40_000)
        for (w in listOf("gcash", "charot", "sedula", "pamasahe", "nakakakilig", "Poblacion")) assertNull("$w was corrected", auto(f, w))
        val e = engine(LanguageMode.ENGLISH)
        assertEquals("hello", auto(e, "helo"))
        assertEquals("the", auto(e, "teh"))
    }

    // ---- correction ----

    @Test fun englishTyposAreCorrected() {
        val e = engine(LanguageMode.ENGLISH)
        val cases = mapOf(
            "teh" to "the", "helo" to "hello", "becuase" to "because", "freind" to "friend", "recieve" to "receive",
            "tommorow" to "tomorrow", "peopel" to "people", "thier" to "their", "whcih" to "which",
            "definately" to "definitely", "goimg" to "going", "thabk" to "thank", "adn" to "and", "waht" to "what",
            "yuo" to "you", "dont" to "don't", "im" to "I'm", "keyboad" to "keyboard",
        )
        for ((typo, want) in cases) assertEquals(typo, want, auto(e, typo))
    }

    @Test fun filipinoTyposAreCorrected() {
        val e = engine(LanguageMode.FILIPINO)
        val cases = mapOf("salamta" to "salamat", "salmat" to "salamat", "kumsta" to "kumusta", "magnda" to "maganda", "hindl" to "hindi")
        for ((typo, want) in cases) assertEquals(typo, want, auto(e, typo))
    }

    @Test fun correctionKeepsCase() {
        val e = engine(LanguageMode.AUTO)
        assertEquals("The", e.suggest("Teh", WordContext.START).autoCorrect)
        assertEquals("THE", e.suggest("TEH", WordContext.START).autoCorrect)
        assertEquals("Salamat", e.suggest("Salamta", WordContext.START).autoCorrect)
    }

    @Test fun properNamesAndAccentsAreNotCorrected() {
        val e = engine(LanguageMode.AUTO)
        // Capitalised mid-sentence: treat as a name.
        for (w in listOf("Jhunrey", "Kristelle", "Bagumbayan", "Patronio")) assertNull(w, auto(e, w))
        assertNull(auto(e, "niño"))
        assertNull(auto(e, "NASA"))
    }

    @Test fun unknownFilipinoLookingWordsAreNotForcedIntoEnglish() {
        val e = engine(LanguageMode.FILIPINO)
        for (w in listOf("nakakainis", "kinikilig", "pinagsabihan", "nagkakagulo")) {
            val a = auto(e, w)
            assertTrue("$w -> $a", a == null || !shared.english!!.isValid(a.lowercase()) || shared.filipino!!.isValid(a.lowercase()))
        }
    }

    @Test fun blockedWordsAreNeverSuggestedOrPredicted() {
        val e = engine(LanguageMode.AUTO)
        for (p in listOf("fuc", "shi", "bitc", "gag", "putang")) {
            val r = e.suggest(p, mid)
            val all = r.suggestions + listOfNotNull(r.autoCorrect)
            assertFalse("$p -> $all", all.any { w -> listOf("fuck", "shit", "bitch", "gago", "putangina").any { w.lowercase().startsWith(it) } })
        }
    }

    // ---- Taglish ----

    @Test fun languageDetectionShiftsRankingButKeepsBothLanguages() {
        val e = engine(LanguageMode.AUTO)
        listOf("ang", "ganda", "ng", "bahay", "mo").forEach { e.observe(it) }
        assertTrue(e.detector.lean > 0.25f)
        val w = e.detector.weights(LanguageMode.AUTO)
        assertTrue(w.second > w.first && w.first > 0f)
        listOf("this", "is", "really", "good").forEach { e.observe(it) }
        assertTrue(e.detector.lean < 0f)
    }

    @Test fun taglishSentencesKeepEveryValidWord() {
        val sentences = listOf(
            "ang ganda ng weather today",
            "sobrang busy ko sa work kaya hindi ako nakapunta",
            "can you send mo na lang yung file",
            "salamat po sa help ninyo",
            "nag-meeting kami kanina about the project",
            "mamaya na lang tayo mag-usap after class",
        )
        for (s in sentences) assertEquals(s, typeWithRealEngine(LanguageMode.AUTO, s).trimEnd())
    }

    @Test fun englishToFilipinoAndBackInOneSentence() {
        val out = typeWithRealEngine(LanguageMode.AUTO, "I love you mahal kita teh best ka talaga ")
        assertEquals("I love you mahal kita the best ka talaga ", out)
        val back = typeWithRealEngine(LanguageMode.AUTO, "kumsta ka na and how are you ")
        assertEquals("kumusta ka na and how are you ", back)
    }

    @Test fun filipinoSentencesWithTypos() {
        assertEquals("salamat po sa inyo ", typeWithRealEngine(LanguageMode.FILIPINO, "salamta po sa inyo "))
        assertEquals("maganda ang bahay mo ", typeWithRealEngine(LanguageMode.FILIPINO, "magnda ang bahay mo "))
    }

    // ---- personal dictionary ----

    @Test fun personalWordsAreProtectedSuggestedAndCorrectedTowards() {
        val e = engine(LanguageMode.AUTO)
        e.personal.words = setOf("PatronHubDevs", "Jhunrey", "kubectl")
        assertNull(auto(e, "kubectl"))
        assertTrue(e.suggest("patr", mid).suggestions.contains("PatronHubDevs"))
        assertEquals("PatronHubDevs", auto(e, "patronhubdev"))
        e.personal.shortcuts = mapOf("omw" to "On my way!")
        assertEquals("On my way!", e.expandShortcut("omw"))
    }

    // ---- prediction ----

    @Test fun nextWordPredictionUsesThePreviousWord() {
        val e = engine(LanguageMode.ENGLISH)
        assertTrue(e.predict(WordContext("thank", false)).contains("you"))
        assertTrue(e.predict(WordContext("how", false)).containsAll(listOf("much", "to")))
        val start = e.predict(WordContext.START)
        assertTrue(start.isNotEmpty() && start.all { it[0].isUpperCase() })
        assertTrue(e.predict(WordContext("zzzqqq", false)).isEmpty())
    }

    @Test fun learnedWordPairsArePredicted() {
        val e = VocabularyManager().apply {
            install(shared.english, shared.filipino)
            mode = LanguageMode.AUTO
        }
        repeat(2) { e.learn("po", "salamat") }
        assertEquals("po", e.predict(WordContext("salamat", false)).firstOrNull())
    }

    @Test fun predictionsAppearAfterSpaceAndCanBePicked() {
        val h = RealHarness(LanguageMode.ENGLISH)
        h.type("thank ")
        assertTrue(h.last?.isPrediction == true)
        assertTrue(h.last!!.suggestions.contains("you"))
        h.logic.pickSuggestion("you")
        assertEquals("thank you ", h.editor.toString())
    }

    @Test fun passwordFieldsGetNoPredictionCorrectionOrLearning() {
        val h = RealHarness(LanguageMode.AUTO, inputType = TYPE_TEXT or 0x80)
        h.type("thank teh salamta ")
        assertEquals("thank teh salamta ", h.editor.toString())
        assertEquals(0, h.events)
        assertEquals(0, h.vocabulary.learnedBigrams.size())
        assertEquals(0, h.vocabulary.learned.size())
    }

    @Test fun incognitoFieldsSuggestButDoNotLearn() {
        val h = RealHarness(LanguageMode.AUTO, imeOptions = 0x1000000)
        h.type("salamat po salamat po ")
        assertEquals(0, h.vocabulary.learnedBigrams.size())
    }

    @Test fun suggestionLatencyIsInteractive() {
        val e = engine(LanguageMode.AUTO)
        val words = listOf("t", "th", "becuase", "definately", "salamta", "xqzvk", "internationalisation", "kumsta")
        repeat(5) { words.forEach { e.suggest(it, mid) } }
        val start = System.nanoTime()
        repeat(20) { words.forEach { e.suggest(it, mid) } }
        val perCallMs = (System.nanoTime() - start) / 1e6 / (20 * words.size)
        // Coarse JVM guard; device latency must be profiled on hardware.
        assertTrue("suggest() took $perCallMs ms per call", perCallMs < 25.0)
    }

    // ---- helpers: the real engine behind the real keyboard logic ----

    private class RealHarness(mode: LanguageMode, inputType: Int = TYPE_TEXT, imeOptions: Int = 0) : InputLogic.Listener {
        val vocabulary = VocabularyManager().apply { install(shared.english, shared.filipino, BigramsHolder.en, BigramsHolder.fil); this.mode = mode }
        val editor = FakeEditor()
        val logic = InputLogic(editor, vocabulary, this)
        var last: SuggestionResult? = null
        var events = 0

        init {
            logic.config = LogicConfig(autoCapitalize = false)
            logic.startInput(EditorProfile.from(inputType, imeOptions))
        }

        override fun onSuggestions(result: SuggestionResult?) { last = result; if (result != null) events++ }
        override fun onShiftChanged(state: ShiftState) {}
        override fun onModeChanged(mode: KeyboardMode) {}

        fun type(s: String) {
            for (c in s) {
                logic.onChar(c.toString())
                logic.onSelectionChanged(editor.selStart, editor.selEnd, editor.candidatesEnd)
            }
        }
    }

    private object BigramsHolder {
        val en = shared.predictor.english
        val fil = shared.predictor.filipino
    }

    private fun typeWithRealEngine(mode: LanguageMode, text: String): String {
        val h = RealHarness(mode)
        h.type(if (text.endsWith(" ")) text else "$text ")
        return h.editor.toString()
    }

    @Suppress("unused")
    private fun flagsOf(lex: Lexicon, w: String) = lex.flagsAt(lex.indexOf(w))
}
