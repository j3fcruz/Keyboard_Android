package com.patronhubdevs.keyboard.language

/**
 * Filipino vocabulary (tl-wordlist lexicon) plus a conservative affix analyser, so inflected
 * forms of known roots are accepted even when the word list does not spell them out
 * ("nagluluto" -> luto, "sinulatan" -> sulat, "magandang" -> maganda).
 *
 * The analyser only ever *accepts* words; it never proposes forms, so it cannot introduce
 * invented vocabulary into suggestions.
 */
class FilipinoDictionary(val lexicon: Lexicon) {

    fun find(lower: String): Int = lexicon.indexOf(lower)

    fun isValid(lower: String): Boolean = find(lower) >= 0 || rootOf(lower) != null

    /** A known root that [lower] is an affixed form of, or null. Exact words return null. */
    fun rootOf(lower: String): String? {
        if (lower.length < 4) return null
        // Clitic contractions: "dalawampu't", "ako'y".
        if (lower.endsWith("'t") || lower.endsWith("'y")) {
            val base = lower.dropLast(2)
            return if (isKnownRoot(base) || rootOf(base) != null) base else null
        }
        // Hyphenated: "pag-asa" (whole word checked by the caller), "magandang-maganda", "nag-aaral".
        if ('-' in lower) {
            val parts = lower.split('-').filter { it.isNotEmpty() }
            if (parts.isNotEmpty() && parts.all { isKnownRoot(it) || rootOf(it) != null || it in AFFIX_PARTS }) {
                return parts.firstOrNull { isKnownRoot(it) } ?: parts.last()
            }
        }
        val seen = HashSet<String>()
        var frontier = listOf(lower)
        repeat(MAX_STEPS) {
            val next = ArrayList<String>()
            for (w in frontier) {
                for (c in reductions(w)) {
                    if (c.length < MIN_ROOT || !seen.add(c)) continue
                    if (isKnownRoot(c)) return c
                    next += c
                }
            }
            if (next.isEmpty()) return null
            frontier = next
        }
        return null
    }

    private fun isKnownRoot(w: String): Boolean {
        val i = lexicon.indexOf(w)
        // Rare entries (bundled supplementary words, places, names) are spelled correctly but are not
        // roots: letting them anchor affix analysis would excuse English typos as Filipino forms.
        return i >= 0 && (lexicon.flagsAt(i) and (Lexicon.FLAG_BLOCKED or Lexicon.FLAG_RARE)) == 0
    }

    /** One-step affix removals. */
    private fun reductions(w: String): List<String> {
        val out = ArrayList<String>(8)
        for (p in PREFIXES) if (w.length > p.length + 2 && w.startsWith(p)) out += w.substring(p.length)
        // Infixes after the first consonant: s-um-ulat, s-in-ulat.
        if (w.length > 4 && w[0] !in VOWELS) {
            val rest = w.substring(1)
            if (rest.startsWith("um") || rest.startsWith("in")) out += w[0] + rest.substring(2)
        }
        // Reduplicated first syllable: luluto -> luto, aaral -> aral.
        if (w.length >= 5) {
            if (w[0] in VOWELS && w[1] == w[0]) out += w.substring(1)
            if (w[0] !in VOWELS && w[1] in VOWELS && w[2] == w[0] && w[3] == w[1]) out += w.substring(2)
        }
        for (s in SUFFIXES) if (w.length > s.length + 2 && w.endsWith(s)) out += w.dropLast(s.length)
        // Linker: "magandang" -> "maganda", "tradisyong" -> "tradisyon".
        if (w.length > 4 && w.endsWith("ng") && w[w.length - 3] in VOWELS) out += w.dropLast(2)
        if (w.length > 4 && w.endsWith("g") && w[w.length - 2] == 'n') out += w.dropLast(1)
        return out
    }

    companion object {
        private const val MAX_STEPS = 4
        private const val MIN_ROOT = 3
        private val VOWELS = setOf('a', 'e', 'i', 'o', 'u')
        private val PREFIXES = listOf(
            "makapag", "nakapag", "ipinag", "pinag", "pakiki", "makiki", "nakiki", "pagka", "magka", "nagka",
            "makipag", "nakipag", "ipag", "ipa", "ika", "taga", "maka", "naka", "paki", "maki", "naki",
            "mag", "nag", "pag", "mang", "nang", "pang", "mam", "nam", "pam", "man", "nan", "pan",
            "um", "in", "ma", "na", "pa", "ka", "i",
        )
        private val SUFFIXES = listOf("han", "hin", "an", "in", "nan", "nin")
        private val AFFIX_PARTS = setOf("pag", "mag", "nag", "pa", "ka", "ma", "na", "i", "taga", "pang", "pinag")
    }
}
