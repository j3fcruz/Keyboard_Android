package com.patronhubdevs.keyboard.language

import java.io.InputStream
import java.util.Locale
import java.util.zip.GZIPInputStream

/** Bundled bigram counts for one language (the `.bigrams` asset). */
class BigramTable private constructor(private val next: Map<String, List<Pair<String, Int>>>) {
    val contexts: Int get() = next.size

    /** Followers of [previous] (lower case, or [START]) with counts, most frequent first. */
    fun followers(previous: String): List<Pair<String, Int>> = next[previous].orEmpty()

    companion object {
        const val START = "<s>"

        fun read(input: InputStream): BigramTable {
            val map = HashMap<String, List<Pair<String, Int>>>()
            GZIPInputStream(input).bufferedReader(Charsets.UTF_8).useLines { lines ->
                for (line in lines) {
                    val tab = line.indexOf('\t')
                    if (tab <= 0) continue
                    val items = line.substring(tab + 1).split(' ').mapNotNull { item ->
                        val colon = item.lastIndexOf(':')
                        if (colon <= 0) null else item.substring(0, colon) to (item.substring(colon + 1).toIntOrNull() ?: return@mapNotNull null)
                    }
                    map[line.substring(0, tab)] = items
                }
            }
            return BigramTable(map)
        }

        fun of(pairs: Map<String, List<Pair<String, Int>>>) = BigramTable(pairs)
    }
}

/**
 * Word pairs learned on the device from the user's own typing (never from password or other
 * sensitive fields). Stored locally by the app; cleared with "Delete learned words".
 */
class LearnedBigrams(private val max: Int = 5000) {
    /** previous word -> (next word -> count); insertion order approximates age for trimming. */
    private val byPrevious = LinkedHashMap<String, LinkedHashMap<String, Int>>()
    private var total = 0

    @Volatile var onChanged: (() -> Unit)? = null

    fun learn(previous: String, word: String) {
        if (previous.isEmpty() || word.isEmpty() || previous.length > 32 || word.length > 32) return
        synchronized(this) {
            val nexts = byPrevious.getOrPut(previous) { LinkedHashMap() }
            val old = nexts[word]
            nexts[word] = minOf(200, (old ?: 0) + 1)
            if (old == null) total++
            while (total > max) {
                val oldest = byPrevious.entries.first()
                val first = oldest.value.keys.first()
                oldest.value.remove(first)
                total--
                if (oldest.value.isEmpty()) byPrevious.remove(oldest.key)
            }
        }
        onChanged?.invoke()
    }

    @Synchronized fun followers(previous: String): List<Pair<String, Int>> =
        byPrevious[previous]?.map { it.key to it.value }.orEmpty()

    @Synchronized fun size(): Int = total

    fun clear() {
        synchronized(this) { byPrevious.clear(); total = 0 }
        onChanged?.invoke()
    }

    @Synchronized fun serialize(): String = buildString {
        for ((p, nexts) in byPrevious) for ((w, c) in nexts) append(p).append('\t').append(w).append('\t').append(c).append('\n')
    }

    @Synchronized fun load(text: String) {
        byPrevious.clear()
        total = 0
        for (line in text.lineSequence()) {
            val p = line.split('\t')
            val c = if (p.size == 3) p[2].toIntOrNull() else null
            if (c != null && c > 0 && p[0].isNotEmpty() && p[1].isNotEmpty()) {
                val nexts = byPrevious.getOrPut(p[0]) { LinkedHashMap() }
                if (nexts.put(p[1], minOf(c, 200)) == null) total++
            }
        }
    }
}

/**
 * Next-word prediction from bundled bigram tables (per language, weighted by the language
 * mode) and the user's learned word pairs. Contexts never seen give no predictions.
 * This is a frequency model, not a language model: it knows only the previous word.
 */
class NextWordPredictor(private val learned: LearnedBigrams) {
    @Volatile var english: BigramTable? = null
    @Volatile var filipino: BigramTable? = null

    data class Prediction(val word: String, val score: Float)

    fun predict(previous: String?, weights: Pair<Float, Float>, limit: Int = 3, accept: (String) -> Boolean): List<Prediction> {
        val ctx = previous?.lowercase(Locale.ROOT) ?: BigramTable.START
        val scores = HashMap<String, Float>()
        fun add(table: BigramTable?, weight: Float, key: String, factor: Float) {
            if (table == null || weight <= 0f) return
            val list = table.followers(key)
            val total = list.sumOf { it.second }.toFloat()
            if (total <= 0f) return
            for ((w, c) in list) scores.merge(w, weight * factor * (c / total), Float::plus)
        }
        add(english, weights.first, ctx, 1f)
        add(filipino, weights.second, ctx, 1f)
        // The user's own pairs weigh most: they are what this person actually writes.
        val mine = learned.followers(ctx)
        val mineTotal = mine.sumOf { it.second }.toFloat()
        for ((w, c) in mine) scores.merge(w, 1.5f * (c / maxOf(mineTotal, 2f)), Float::plus)
        // Unseen contexts get no guesses: an empty strip is better than unrelated words.
        return scores.entries.asSequence()
            .filter { accept(it.key) }
            .sortedByDescending { it.value }
            .take(limit)
            .map { Prediction(it.key, it.value) }
            .toList()
    }

    /**
     * For ranking candidates in context: a 0..1 affinity of each likely next word after
     * [previous]. Computed once per keystroke, then looked up per candidate.
     */
    fun contextScores(previous: String?, weights: Pair<Float, Float>): Map<String, Float> {
        if (previous == null) return emptyMap()
        val ctx = previous.lowercase(Locale.ROOT)
        val out = HashMap<String, Float>()
        for ((table, w) in listOf(english to weights.first, filipino to weights.second)) {
            val list = table?.followers(ctx) ?: continue
            if (w <= 0f) continue
            val total = list.sumOf { it.second }.toFloat()
            for ((word, c) in list) out.merge(word, w * c / total, ::maxOf)
        }
        for ((word, c) in learned.followers(ctx)) out.merge(word, minOf(1f, 0.5f + 0.1f * c), ::maxOf)
        return out
    }
}
