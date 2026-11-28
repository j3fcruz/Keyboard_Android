package com.patronhubdevs.keyboard.language

import com.patronhubdevs.keyboard.suggestions.EditDistance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * The user's own words (names, technical terms) and text shortcuts. Personal words are always
 * valid, never auto-corrected, offered as completions, and keep the user's capitalisation.
 *
 * Built to stay fast with tens of thousands of words, because it is consulted on every keystroke:
 * exact lookups are hash lookups, completions are a binary search over the sorted lower-case keys,
 * and correction candidates come from length buckets that are pre-filtered like the bundled
 * lexicons (see [forEachNear]). The index is immutable and swapped in whole, so readers never
 * see a half-built state.
 */
class PersonalDictionary {
    private class Index(val byLower: Map<String, String>, val keys: Array<String>, val displays: Array<String>, val byLength: Array<IntArray>)

    @Volatile private var index: Index = Index(emptyMap(), emptyArray(), emptyArray(), emptyArray())
    @Volatile private var source: Set<String>? = null
    @Volatile private var shortcutMap: Map<String, String> = emptyMap()

    var words: Set<String>
        get() = index.byLower.values.toSet()
        set(value) {
            // Settings are re-applied on every preference change; rebuilding the index is only
            // needed when the words themselves changed.
            val current = source
            if (value === current || (current != null && value == current)) return
            source = value
            index = build(value)
        }

    /**
     * Same as assigning [words], but the index is built on a background thread, so a large
     * dictionary never stalls the keyboard's UI thread. Callers resume on their own dispatcher.
     */
    suspend fun setWords(value: Set<String>) {
        val current = source
        if (value === current || (current != null && value == current)) return
        val built = withContext(Dispatchers.Default) { build(value) }
        source = value
        index = built
    }

    var shortcuts: Map<String, String>
        get() = shortcutMap
        set(value) { shortcutMap = value.mapKeys { it.key.lowercase(Locale.ROOT) } }

    fun contains(lower: String): Boolean = index.byLower.containsKey(lower)

    /** The word as the user saved it. */
    fun display(lower: String): String? = index.byLower[lower]

    fun expand(typed: String): String? = shortcutMap[typed.lowercase(Locale.ROOT)]

    /** Every personal word whose lower-case form starts with [lowerPrefix]. */
    fun forEachWithPrefix(lowerPrefix: String, action: (String) -> Unit) {
        val ix = index
        var i = lowerBound(ix.keys, lowerPrefix)
        while (i < ix.keys.size && ix.keys[i].startsWith(lowerPrefix)) {
            action(ix.displays[i])
            i++
        }
    }

    /**
     * Candidates for correcting [typedLower]: words within the length window the edit distance
     * accepts ([maxCost] + 1 letters) whose first letter is plausible for a typo (the same, an
     * accent variant, a neighbouring key, or swapped with the second letter), the same rule the
     * bundled lexicons use. The caller measures the real distance.
     */
    fun forEachNear(typedLower: String, maxCost: Float, action: (key: String, display: String) -> Unit) {
        val n = typedLower.length
        if (n == 0) return
        val ix = index
        val window = (maxCost + 1f).toInt()
        val first = typedLower[0]
        val second = if (n > 1) typedLower[1] else null
        for (len in maxOf(1, n - window)..minOf(ix.byLength.size - 1, n + window)) {
            for (i in ix.byLength[len]) {
                val key = ix.keys[i]
                val c = key[0]
                if (c != first && TypoModel.fold(c) != TypoModel.fold(first) && !EditDistance.isNear(c, first) && c != second) continue
                action(key, ix.displays[i])
            }
        }
    }

    fun all(): Collection<String> = index.displays.asList()

    val size: Int get() = index.keys.size

    private companion object {
        const val MAX_BUCKET_LENGTH = 48

        fun build(words: Set<String>): Index {
            val map = HashMap<String, String>(words.size * 2)
            for (w in words) if (w.isNotEmpty()) map[w.lowercase(Locale.ROOT)] = w
            val keys = map.keys.toTypedArray()
            keys.sort()
            val displays = Array(keys.size) { map.getValue(keys[it]) }
            val counts = IntArray(MAX_BUCKET_LENGTH + 1)
            for (k in keys) counts[minOf(k.length, MAX_BUCKET_LENGTH)]++
            val byLength = Array(MAX_BUCKET_LENGTH + 1) { IntArray(counts[it]) }
            val fill = IntArray(MAX_BUCKET_LENGTH + 1)
            for (i in keys.indices) {
                val b = minOf(keys[i].length, MAX_BUCKET_LENGTH)
                byLength[b][fill[b]++] = i
            }
            return Index(map, keys, displays, byLength)
        }

        /** First index whose key is >= [prefix]. */
        fun lowerBound(keys: Array<String>, prefix: String): Int {
            var lo = 0
            var hi = keys.size
            while (lo < hi) {
                val mid = (lo + hi) ushr 1
                if (keys[mid] < prefix) lo = mid + 1 else hi = mid
            }
            return lo
        }
    }
}
