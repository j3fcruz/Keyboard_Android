package com.patronhubdevs.keyboard.language

import com.patronhubdevs.keyboard.suggestions.EditDistance
import com.patronhubdevs.keyboard.suggestions.LearnedWords
import com.patronhubdevs.keyboard.suggestions.SuggestionResult
import com.patronhubdevs.keyboard.suggestions.WordContext
import java.util.Locale

/**
 * Builds the suggestion strip and the auto-correction decision for the word being typed:
 * completions (prefix), corrections (weighted edit distance), personal and learned words,
 * ranked by frequency, language weight and the previous word.
 *
 * Auto-correction is deliberately conservative. A word is never replaced when it is valid in
 * any dictionary, is a personal or learned word, looks like a proper name in mid-sentence,
 * is an all-caps acronym, contains digits or symbols, or (in Filipino context) when the only
 * candidate is a distant English word.
 */
class WordSuggestionEngine(
    private val validator: WordValidator,
    private val spell: SpellCorrectionEngine,
    private val predictor: NextWordPredictor,
    private val personal: PersonalDictionary,
    private val learned: LearnedWords,
) {
    private enum class Case { LOWER, CAPITALIZED, UPPER, MIXED }

    private class Candidate(var display: String, var rank: Float, var eligible: Boolean, var cost: Float, var english: Boolean)

    fun suggest(
        typed: String,
        context: WordContext,
        mode: LanguageMode,
        weights: Pair<Float, Float>,
        filipinoLean: Float,
        english: EnglishDictionary?,
        filipino: FilipinoDictionary?,
    ): SuggestionResult {
        if (typed.isEmpty()) return SuggestionResult(typed, emptyList(), null, true)
        val lower = typed.lowercase(Locale.ROOT)
        val case = caseOf(typed)

        personal.expand(typed)?.let { return SuggestionResult(typed, listOf(it), null, true) }

        val hasSymbols = typed.any { !Character.isLetter(it) && it != '\'' && it != '-' }
        val valid = hasSymbols || validator.isValid(lower, allowMorphology = mode != LanguageMode.ENGLISH)
        val properNoun = Character.isUpperCase(typed[0]) && !context.sentenceStart && case != Case.UPPER
        val acronym = case == Case.UPPER && typed.length in 2..5
        // A deliberately typed accent ("niño", "café") means the user chose this spelling.
        val accented = typed.any { it.code > 127 && Character.isLetter(it) }
        val affinity = predictor.contextScores(context.previous, weights)

        val found = HashMap<String, Candidate>()
        fun offer(key: String, display: String, rank: Float, eligible: Boolean, cost: Float, isEnglish: Boolean) {
            if (key == lower) return
            val old = found[key]
            if (old == null) {
                found[key] = Candidate(display, rank, eligible, cost, isEnglish)
            } else {
                // Prefer the ordinary lower-case word ("hindi" = no) over a proper noun with
                // the same spelling from the other language ("Hindi"), else the better-ranked form.
                if (display == key && old.display != key) old.display = display
                else if (rank > old.rank && old.display != key) old.display = display
                if (rank > old.rank) old.rank = rank
                if (eligible && (!old.eligible || cost < old.cost)) { old.eligible = true; old.cost = cost; old.english = isEnglish }
            }
        }

        val sources = listOfNotNull(
            english?.lexicon?.let { Triple(it, weights.first, true) },
            filipino?.lexicon?.let { Triple(it, weights.second, false) },
        ).filter { it.second > 0f }

        // Completions.
        for ((lex, weight, isEnglish) in sources) {
            val range: Iterable<Int> = if (lower.length <= 2) {
                lex.topIndices.filter { lex.startsWith(it, lower) }
            } else {
                lex.prefixRange(lower)
            }
            var scanned = 0
            for (i in range) {
                if (++scanned > MAX_PREFIX_SCAN) break
                val f = lex.flagsAt(i)
                if ((f and Lexicon.FLAG_BLOCKED) != 0) continue
                if ((f and Lexicon.FLAG_RARE) != 0 && lower.length < 4) continue
                val extra = lex.length(i) - lower.length
                val key = lex.keyAt(i)
                val rank = weight * lex.scoreAt(i) - 0.03f * extra + 0.25f * (affinity[key] ?: 0f)
                offer(key, lex.displayAt(i), rank, false, Float.MAX_VALUE, isEnglish)
            }
        }
        personal.forEachWithPrefix(lower) { w -> offer(w.lowercase(Locale.ROOT), w, 0.9f, false, Float.MAX_VALUE, false) }
        learned.forEachKnownWithPrefix(lower) { w, c -> offer(w, w, 0.5f + minOf(c, 10) * 0.04f, false, Float.MAX_VALUE, false) }

        // Corrections.
        var auto: String? = null
        if (!valid && lower.length >= 2) {
            CONTRACTIONS[lower]?.let { offer(it.lowercase(Locale.ROOT), it, 2f, true, 0.3f, true) }
            if (lower.length >= 3) {
                val budget = searchBudget(lower.length)
                val limit = autoLimit(lower.length)
                val minScore = minAutoScore(lower.length)
                for ((lex, weight, isEnglish) in sources) {
                    for (hit in spell.search(lex, lower, budget)) {
                        val i = hit.index
                        val f = lex.flagsAt(i)
                        if ((f and Lexicon.FLAG_BLOCKED) != 0) continue
                        val base = lex.scoreAt(i)
                        val key = lex.keyAt(i)
                        var rank = weight * base + 0.3f - 0.4f * hit.cost + 0.25f * (affinity[key] ?: 0f)
                        if (key[0] != lower[0] && !EditDistance.isNear(key[0], lower[0])) rank -= 0.15f
                        val eligible = hit.cost <= limit && base >= minScore && weight >= 0.5f &&
                            (f and Lexicon.FLAG_RARE) == 0 && !((f and Lexicon.FLAG_CORPUS) != 0 && key.length <= 3)
                        offer(key, lex.displayAt(i), rank, eligible, hit.cost, isEnglish)
                    }
                }
                // Personal words are both protected and reachable by correction.
                personal.forEachNear(lower, limit) { k, w ->
                    val d = EditDistance.weighted(lower, k, limit)
                    if (d <= limit) offer(k, w, 0.8f - 0.4f * d, true, d, false)
                }
            }
            val filipinoContext = mode == LanguageMode.FILIPINO || (mode == LanguageMode.AUTO && filipinoLean > 0.25f)
            val best = found.values.filter { it.eligible }.maxByOrNull { it.rank }
            // In Filipino context an unknown word that looks Filipino is not turned into English,
            // and English corrections must be close (one slip).
            val protectFilipino = filipinoContext && best != null && best.english &&
                (best.cost > 1.0f || FILIPINO_SHAPE.containsMatchIn(lower))
            // All-caps short words may be acronyms: only fix a single slip (e.g. caps-lock "TEH").
            if (best != null && !properNoun && !accented && !(acronym && best.cost > TypoModel.SUB_NEAR) && !protectFilipino) {
                auto = best.display
            }
        }
        if (lower == "i" && case == Case.LOWER && english != null) auto = "I"

        val ranked = found.entries.sortedByDescending { it.value.rank }.take(MAX_SUGGESTIONS)
            .map { applyCase(it.value.display, case) }.filter { it != typed }.distinct()
        val autoCased = auto?.let { applyCase(it, case) }?.takeIf { it != typed }
        return SuggestionResult(typed, ranked, autoCased, valid && autoCased == null)
    }

    private fun searchBudget(len: Int): Float = when {
        len <= 3 -> 1.0f
        len <= 5 -> 1.6f
        else -> 2.0f
    }

    private fun autoLimit(len: Int): Float = when {
        len <= 3 -> 0.6f
        len == 4 -> 1.0f
        len <= 6 -> 1.3f
        else -> 1.8f
    }

    /** Short words are only corrected towards very common words. */
    private fun minAutoScore(len: Int): Float = when {
        len <= 3 -> 0.6f
        len == 4 -> 0.45f
        else -> 0.3f
    }

    private fun caseOf(s: String): Case {
        val letters = s.filter { Character.isLetter(it) }
        if (letters.isEmpty()) return Case.LOWER
        val upper = letters.count { Character.isUpperCase(it) }
        return when {
            upper == 0 -> Case.LOWER
            upper == letters.length && letters.length > 1 -> Case.UPPER
            upper == 1 && Character.isUpperCase(s[0]) -> Case.CAPITALIZED
            else -> Case.MIXED
        }
    }

    private fun applyCase(display: String, case: Case): String {
        val base = if (display == "i" || display.startsWith("i'")) "I" + display.substring(1) else display
        return when (case) {
            Case.LOWER, Case.MIXED -> base
            Case.CAPITALIZED -> base.replaceFirstChar { it.titlecase(Locale.ROOT) }
            Case.UPPER -> base.uppercase(Locale.ROOT)
        }
    }

    /** Capitalises a prediction when the next word starts a sentence. */
    fun casePrediction(display: String, sentenceStart: Boolean): String =
        applyCase(display, if (sentenceStart) Case.CAPITALIZED else Case.LOWER)

    companion object {
        private const val MAX_SUGGESTIONS = 6
        private const val MAX_PREFIX_SCAN = 40_000

        /** Letter patterns typical of Filipino and rare in English. */
        private val FILIPINO_SHAPE = Regex("^(mga|nga|ng|nag|mag|pag|naka|maka|ipag|pinag)|ng$|(aa|ii|uu)|^.[ui]m[aeiou]|(han|hin)$")

        /** Apostrophe-less spellings too short for the general corrector. */
        val CONTRACTIONS: Map<String, String> = mapOf(
            "im" to "I'm", "ive" to "I've", "id" to "I'd", "youre" to "you're", "theyre" to "they're",
        )
    }
}
