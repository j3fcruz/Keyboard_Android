package com.patronhubdevs.keyboard.language

/** English vocabulary (SCOWL-based lexicon) with English-specific validity rules. */
class EnglishDictionary(val lexicon: Lexicon) {

    /** Lexicon index of [lower] if it is a known English word form, else -1. */
    fun find(lower: String): Int {
        val i = lexicon.indexOf(lower)
        if (i >= 0) return i
        // Possessives are not stored: "dog's", "james'".
        if (lower.endsWith("'s") && lower.length > 2) return lexicon.indexOf(lower.dropLast(2))
        if (lower.endsWith("s'") && lower.length > 2) return lexicon.indexOf(lower.dropLast(1))
        return -1
    }

    fun isValid(lower: String): Boolean = find(lower) >= 0
}
