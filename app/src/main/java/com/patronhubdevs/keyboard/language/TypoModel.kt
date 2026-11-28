package com.patronhubdevs.keyboard.language

import com.patronhubdevs.keyboard.suggestions.EditDistance

/**
 * Costs of the slips people make on a touch QWERTY keyboard, shared by every correction path.
 * One ordinary edit costs 1.0; likely slips cost less.
 */
object TypoModel {
    const val SUB_NEAR = 0.6f      // neighbouring key
    const val SUB_FAR = 1.0f
    const val SUB_ACCENT = 0.2f    // n/ñ, e/é: same letter without the accent
    const val TRANSPOSE = 0.6f     // "teh" for "the"
    const val INDEL = 1.0f
    const val REPEAT = 0.3f        // doubled or missing doubled letter
    const val PUNCT = 0.3f         // missing apostrophe or hyphen: "dont", "pagasa"

    fun fold(c: Char): Char = when (c) {
        'á', 'à', 'â', 'ä', 'ã', 'å' -> 'a'
        'é', 'è', 'ê', 'ë' -> 'e'
        'í', 'ì', 'î', 'ï' -> 'i'
        'ó', 'ò', 'ô', 'ö', 'õ' -> 'o'
        'ú', 'ù', 'û', 'ü' -> 'u'
        'ñ' -> 'n'
        'ç' -> 'c'
        else -> c
    }

    fun substitution(typed: Char, wanted: Char): Float = when {
        typed == wanted -> 0f
        fold(typed) == fold(wanted) -> SUB_ACCENT
        EditDistance.isNear(typed, wanted) -> SUB_NEAR
        else -> SUB_FAR
    }

    /** The word has [wanted] that the typing lacks ([previousWanted] is the word's letter before it). */
    fun missing(wanted: Char, previousWanted: Char?): Float = when {
        wanted == '\'' || wanted == '-' -> PUNCT
        wanted == previousWanted -> REPEAT
        else -> INDEL
    }

    /** The typing has an extra [typed] ([previousTyped] is the typed letter before it). */
    fun extra(typed: Char, previousTyped: Char?): Float = when {
        typed == previousTyped -> REPEAT
        typed == '\'' || typed == '-' -> PUNCT
        else -> INDEL
    }
}
