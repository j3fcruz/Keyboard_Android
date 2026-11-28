package com.patronhubdevs.keyboard.language

import com.patronhubdevs.keyboard.suggestions.EditDistance

/**
 * Finds dictionary words within a small weighted edit distance of what was typed.
 *
 * The search walks the [Lexicon] as an implicit trie with one dynamic-programming row per
 * letter (optimal string alignment with [TypoModel] costs) and abandons a branch as soon as
 * its whole row exceeds the budget, so it visits a few thousand prefixes instead of every word.
 */
class SpellCorrectionEngine {

    data class Hit(val lexicon: Lexicon, val index: Int, val cost: Float)

    /** All entries of [lexicon] within [maxCost] of [typed] (lower case). */
    fun search(lexicon: Lexicon, typed: String, maxCost: Float, limit: Int = 400): List<Hit> {
        val m = typed.length
        if (m == 0 || lexicon.size == 0) return emptyList()
        val t = typed.toCharArray()
        val hits = ArrayList<Hit>()
        // rows[d] = costs of aligning a d-letter dictionary prefix with every typed prefix.
        val rows = Array(MAX_DEPTH + 1) { FloatArray(m + 1) }
        val path = CharArray(MAX_DEPTH + 1)
        val first = rows[0]
        first[0] = 0f
        for (j in 1..m) first[j] = first[j - 1] + TypoModel.extra(t[j - 1], if (j > 1) t[j - 2] else null)

        fun walk(from: Int, to: Int, depth: Int) {
            if (hits.size >= limit) return
            // Exact-length entry at this node.
            if (from < to && lexicon.length(from) == depth && rows[depth][m] <= maxCost) {
                hits += Hit(lexicon, from, rows[depth][m])
            }
            if (depth >= MAX_DEPTH) return
            lexicon.childGroups(from, to, depth) { b, start, end ->
                val c = b.toChar()
                // Typos rarely change the first letter beyond a neighbouring key, an accent or a
                // swap with the second letter; skipping other first letters keeps the walk small.
                if (depth == 0 && c != t[0] && TypoModel.fold(c) != TypoModel.fold(t[0]) &&
                    !EditDistance.isNear(c, t[0]) && !(m > 1 && c == t[1])
                ) return@childGroups
                path[depth] = c
                val prev = rows[depth]
                val row = rows[depth + 1]
                val prevWanted = if (depth > 0) path[depth - 1] else null
                row[0] = prev[0] + TypoModel.missing(c, prevWanted)
                var best = row[0]
                for (j in 1..m) {
                    val tc = t[j - 1]
                    var v = prev[j - 1] + TypoModel.substitution(tc, c)
                    val ins = prev[j] + TypoModel.missing(c, prevWanted)
                    if (ins < v) v = ins
                    val del = row[j - 1] + TypoModel.extra(tc, if (j > 1) t[j - 2] else null)
                    if (del < v) v = del
                    if (j > 1 && depth > 0 && tc == path[depth - 1] && t[j - 2] == c && tc != c) {
                        val tr = rows[depth - 1][j - 2] + TypoModel.TRANSPOSE
                        if (tr < v) v = tr
                    }
                    row[j] = v
                    if (v < best) best = v
                }
                if (best <= maxCost) walk(start, end, depth + 1)
            }
        }

        walk(0, lexicon.size, 0)
        return hits
    }

    companion object {
        private const val MAX_DEPTH = 40
    }
}
