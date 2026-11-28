package com.patronhubdevs.keyboard.suggestions

/** The words before the one being typed, as the keyboard sees them. */
data class WordContext(
    /** Previous word (as typed), or null at the start of a sentence or field. */
    val previous: String? = null,
    /** True when the next word starts a sentence. */
    val sentenceStart: Boolean = true,
) {
    companion object {
        val START = WordContext()
    }
}

/** What the keyboard shows for the word being typed, or for the next word (prediction). */
data class SuggestionResult(
    val typed: String,
    /** Ranked candidates, never containing [typed] itself. */
    val suggestions: List<String>,
    /** Replacement that auto-correction would apply, or null. */
    val autoCorrect: String?,
    val typedIsValid: Boolean,
    /** True for next-word predictions (nothing typed yet). */
    val isPrediction: Boolean = false,
) {
    /** Left / centre / right labels for the suggestion strip; centre is what is emphasised. */
    fun slots(autoCorrectEnabled: Boolean): List<String?> {
        if (isPrediction) return listOf(suggestions.getOrNull(1), suggestions.getOrNull(0), suggestions.getOrNull(2))
        val rest = ArrayList<String>(suggestions)
        return if (autoCorrectEnabled && autoCorrect != null) {
            rest.remove(autoCorrect)
            listOf(typed, autoCorrect, rest.getOrNull(0))
        } else if (typedIsValid) {
            listOf(rest.getOrNull(0), typed, rest.getOrNull(1))
        } else {
            listOf(typed, rest.getOrNull(0), rest.getOrNull(1))
        }
    }

    companion object {
        fun predictions(words: List<String>) = SuggestionResult("", words, null, true, isPrediction = true)
    }
}

/** The part of the language engine the input logic depends on (lets tests supply a fake). */
interface WordSource {
    fun suggest(typed: String, context: WordContext = WordContext.START): SuggestionResult
    /** Up to three likely next words; empty when there is nothing useful to offer. */
    fun predict(context: WordContext): List<String> = emptyList()
    fun expandShortcut(typed: String): String?
    /** Implicitly observed word (committed while typing), with the word before it. */
    fun learn(word: String, previous: String? = null)
    /** Explicitly kept word (picked verbatim, or an auto-correction the user undid). */
    fun confirm(word: String)
    /** A word was committed (any source); updates language context. Never stores anything. */
    fun observe(word: String) {}
    /** A new field or input session starts. */
    fun reset() {}
}
