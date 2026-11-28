package com.patronhubdevs.keyboard.suggestions

/**
 * Keyboard-aware edit distance (optimal string alignment). Slips that are likely on a touch
 * QWERTY keyboard cost less than arbitrary edits:
 *  - hitting a neighbouring key, swapping two letters, missing or doubling a repeated letter.
 */
object EditDistance {
    private const val SUB_NEAR = 0.6f
    private const val SUB_FAR = 1.0f
    private const val TRANSPOSE = 0.6f
    private const val REPEAT = 0.3f
    private const val INDEL = 1.0f

    private val rows = arrayOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
    private val offsets = floatArrayOf(0f, 0.5f, 1.5f)
    private val near = Array(26) { BooleanArray(26) }

    init {
        for (r1 in rows.indices) for (c1 in rows[r1].indices) {
            for (r2 in rows.indices) for (c2 in rows[r2].indices) {
                val dx = (c1 + offsets[r1]) - (c2 + offsets[r2])
                val dy = (r1 - r2).toFloat()
                if (dx * dx + dy * dy <= 1.3f * 1.3f) {
                    near[rows[r1][c1] - 'a'][rows[r2][c2] - 'a'] = true
                }
            }
        }
    }

    fun isNear(a: Char, b: Char): Boolean =
        a in 'a'..'z' && b in 'a'..'z' && near[a - 'a'][b - 'a']

    /** Distance from what was [typed] to a dictionary [word]; [Float.MAX_VALUE] if above [max]. */
    fun weighted(typed: String, word: String, max: Float): Float {
        val n = typed.length
        val m = word.length
        if (kotlin.math.abs(n - m) > max + 1f) return Float.MAX_VALUE
        var prev2 = FloatArray(m + 1)
        var prev = FloatArray(m + 1)
        var cur = FloatArray(m + 1)
        for (j in 1..m) prev[j] = prev[j - 1] + if (j > 1 && word[j - 1] == word[j - 2]) REPEAT else INDEL
        for (i in 1..n) {
            val tc = typed[i - 1]
            cur[0] = prev[0] + if (i > 1 && tc == typed[i - 2]) REPEAT else INDEL
            var rowMin = cur[0]
            for (j in 1..m) {
                val wc = word[j - 1]
                val sub = prev[j - 1] + when {
                    tc == wc -> 0f
                    isNear(tc, wc) -> SUB_NEAR
                    else -> SUB_FAR
                }
                // Typed has an extra character.
                val del = prev[j] + if (i > 1 && tc == typed[i - 2]) REPEAT else INDEL
                // Typed is missing a character of the word.
                val ins = cur[j - 1] + if (j > 1 && wc == word[j - 2]) REPEAT else INDEL
                var best = minOf(sub, del, ins)
                if (i > 1 && j > 1 && tc == word[j - 2] && typed[i - 2] == wc && tc != wc) {
                    best = minOf(best, prev2[j - 2] + TRANSPOSE)
                }
                cur[j] = best
                if (best < rowMin) rowMin = best
            }
            if (rowMin > max) return Float.MAX_VALUE
            val t = prev2; prev2 = prev; prev = cur; cur = t
        }
        return if (prev[m] > max) Float.MAX_VALUE else prev[m]
    }
}
