package com.patronhubdevs.keyboard.language

import com.patronhubdevs.keyboard.suggestions.LearnedWords
import com.patronhubdevs.keyboard.suggestions.SuggestionResult
import com.patronhubdevs.keyboard.suggestions.WordContext
import com.patronhubdevs.keyboard.suggestions.WordSource
import java.io.InputStream
import java.util.Locale

/**
 * PatronHubDevs Offline Language Engine: owns the bundled dictionaries, the user's personal
 * and learned vocabulary, language detection, correction and prediction, and exposes them to
 * the keyboard as a [WordSource]. Everything runs on the device; nothing is downloaded.
 */
class VocabularyManager(
    val learned: LearnedWords = LearnedWords(),
    val learnedBigrams: LearnedBigrams = LearnedBigrams(),
) : WordSource {

    @Volatile var english: EnglishDictionary? = null
        private set
    @Volatile var filipino: FilipinoDictionary? = null
        private set

    val personal = PersonalDictionary()
    val detector = LanguageDetector()
    val predictor = NextWordPredictor(learnedBigrams)
    val validator = WordValidator({ english }, { filipino }, personal, learned)
    private val suggestions = WordSuggestionEngine(validator, SpellCorrectionEngine(), predictor, personal, learned)

    @Volatile var mode: LanguageMode = LanguageMode.AUTO

    val isLoaded: Boolean get() = english != null && filipino != null

    /** Loads the four bundled assets through [open] (an asset path -> stream function). Call off the UI thread. */
    fun load(open: (String) -> InputStream) {
        val en = open(ASSET_EN).use { Lexicon.read(it) }
        val fil = open(ASSET_FIL).use { Lexicon.read(it) }
        predictor.english = open(ASSET_EN_BIGRAMS).use { BigramTable.read(it) }
        predictor.filipino = open(ASSET_FIL_BIGRAMS).use { BigramTable.read(it) }
        en.topIndices; fil.topIndices // build the short-prefix index here, off the UI thread
        english = EnglishDictionary(en)
        filipino = FilipinoDictionary(fil)
    }

    /** For tests and tools: install already-built dictionaries. */
    fun install(english: EnglishDictionary?, filipino: FilipinoDictionary?, enBigrams: BigramTable? = null, filBigrams: BigramTable? = null) {
        predictor.english = enBigrams
        predictor.filipino = filBigrams
        this.english = english
        this.filipino = filipino
    }

    override fun suggest(typed: String, context: WordContext): SuggestionResult =
        suggestions.suggest(typed, context, mode, detector.weights(mode), detector.lean, english, filipino)

    override fun predict(context: WordContext): List<String> {
        val en = english
        val fil = filipino
        val weights = detector.weights(mode)
        return predictor.predict(context.previous, weights) { w ->
            val enOk = en?.lexicon?.indexOf(w)?.let { it >= 0 && (en.lexicon.flagsAt(it) and Lexicon.FLAG_BLOCKED) == 0 } == true
            val filOk = fil?.lexicon?.indexOf(w)?.let { it >= 0 && (fil.lexicon.flagsAt(it) and Lexicon.FLAG_BLOCKED) == 0 } == true
            (enOk && weights.first > 0f) || (filOk && weights.second > 0f) || personal.contains(w) || learned.isKnown(w)
        }.map { p -> suggestions.casePrediction(displayOf(p.word), context.sentenceStart) }
    }

    private fun displayOf(lower: String): String {
        personal.display(lower)?.let { return it }
        if (lower == "i") return "I"
        val forms = listOfNotNull(english?.lexicon, filipino?.lexicon).mapNotNull { lex ->
            lex.indexOf(lower).takeIf { it >= 0 }?.let { lex.displayAt(it) }
        }
        // "ko" (Filipino pronoun) rather than "KO"; "hindi" (no) rather than "Hindi".
        return forms.firstOrNull { it == lower } ?: forms.firstOrNull() ?: lower
    }

    override fun expandShortcut(typed: String): String? = personal.expand(typed)

    override fun learn(word: String, previous: String?) {
        val lower = word.lowercase(Locale.ROOT)
        if (!isLoaded) return
        if (!validator.isValid(lower, allowMorphology = false)) learned.learn(lower)
        if (previous != null && LearnedWords.isLearnable(lower)) {
            val prev = previous.lowercase(Locale.ROOT)
            if (LearnedWords.isLearnable(prev)) learnedBigrams.learn(prev, lower)
        }
    }

    override fun confirm(word: String) {
        val lower = word.lowercase(Locale.ROOT)
        if (!isLoaded || personal.contains(lower)) return
        if ((english?.isValid(lower) == true) || (filipino?.find(lower) ?: -1) >= 0) return
        learned.confirm(lower)
    }

    override fun observe(word: String) {
        detector.observe(validator.sources(word.lowercase(Locale.ROOT)))
    }

    override fun reset() = detector.reset()

    companion object {
        const val ASSET_EN = "dict/en.phlex"
        const val ASSET_FIL = "dict/fil.phlex"
        const val ASSET_EN_BIGRAMS = "dict/en.bigrams"
        const val ASSET_FIL_BIGRAMS = "dict/fil.bigrams"
    }
}
