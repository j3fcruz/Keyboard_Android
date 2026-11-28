package com.patronhubdevs.keyboard.language

import com.patronhubdevs.keyboard.suggestions.LearnedWords

/**
 * Decides whether a typed word is already correct. Valid in *any* source means it is kept as
 * typed, whatever the language mode: a Filipino word typed in English mode, or an English
 * word in a Filipino sentence, is never auto-corrected away.
 */
class WordValidator(
    private val english: () -> EnglishDictionary?,
    private val filipino: () -> FilipinoDictionary?,
    private val personal: PersonalDictionary,
    private val learned: LearnedWords,
) {
    enum class Source { PERSONAL, LEARNED, ENGLISH, FILIPINO, FILIPINO_MORPHOLOGY }

    /**
     * Every source that recognises [lower] (empty = unknown). Filipino affix analysis is only
     * trusted when Filipino is in use ([allowMorphology]); in English mode only listed
     * Filipino words are protected, so English typos are not excused as Filipino forms.
     */
    fun sources(lower: String, allowMorphology: Boolean = true): Set<Source> {
        val out = HashSet<Source>(4)
        if (personal.contains(lower)) out += Source.PERSONAL
        if (learned.isKnown(lower)) out += Source.LEARNED
        if (english()?.isValid(lower) == true) out += Source.ENGLISH
        val fil = filipino()
        if (fil != null) {
            if (fil.find(lower) >= 0) out += Source.FILIPINO
            else if (allowMorphology && fil.rootOf(lower) != null) out += Source.FILIPINO_MORPHOLOGY
        }
        return out
    }

    fun isValid(lower: String, allowMorphology: Boolean = true): Boolean = sources(lower, allowMorphology).isNotEmpty()
}
