package com.patronhubdevs.keyboard.suggestions

/**
 * Words the user typed that are not in a built-in dictionary, with a use count.
 * A word becomes "known" (suggested, never auto-corrected) once it reaches [KNOWN_AT] uses
 * or when the user explicitly confirms it. Thread-safe.
 */
class LearnedWords {
    private val counts = HashMap<String, Int>()

    /** Invoked (on the caller's thread) after any change, so a store can persist. */
    @Volatile var onChanged: (() -> Unit)? = null

    @Synchronized fun count(word: String): Int = counts[word] ?: 0

    fun isKnown(word: String): Boolean = count(word) >= KNOWN_AT

    fun learn(word: String) = bump(word, 1)

    fun confirm(word: String) = bump(word, KNOWN_AT)

    private fun bump(word: String, by: Int) {
        if (!isLearnable(word)) return
        synchronized(this) {
            val next = minOf(MAX_COUNT, (counts[word] ?: 0) + by)
            counts[word] = next
            if (counts.size > MAX_WORDS) trim()
        }
        onChanged?.invoke()
    }

    private fun trim() {
        val keep = counts.entries.sortedByDescending { it.value }.take(MAX_WORDS * 3 / 4)
            .associate { it.key to it.value }
        counts.clear()
        counts.putAll(keep)
    }

    @Synchronized fun forEachKnownWithPrefix(prefix: String, action: (String, Int) -> Unit) {
        for ((w, c) in counts) if (c >= KNOWN_AT && w.startsWith(prefix)) action(w, c)
    }

    @Synchronized fun size(): Int = counts.size

    fun clear() {
        synchronized(this) { counts.clear() }
        onChanged?.invoke()
    }

    @Synchronized fun serialize(): String = buildString {
        for ((w, c) in counts) append(w).append('\t').append(c).append('\n')
    }

    @Synchronized fun load(text: String) {
        counts.clear()
        for (line in text.lineSequence()) {
            val tab = line.indexOf('\t')
            if (tab <= 0) continue
            val c = line.substring(tab + 1).trim().toIntOrNull() ?: continue
            val w = line.substring(0, tab)
            if (isLearnable(w) && c > 0) counts[w] = minOf(c, MAX_COUNT)
        }
    }

    companion object {
        const val KNOWN_AT = 2
        private const val MAX_COUNT = 200
        private const val MAX_WORDS = 5000

        fun isLearnable(word: String): Boolean =
            word.length in 2..32 && word.all { Character.isLetter(it) || it == '\'' || it == '-' } &&
                Character.isLetter(word[0])
    }
}
