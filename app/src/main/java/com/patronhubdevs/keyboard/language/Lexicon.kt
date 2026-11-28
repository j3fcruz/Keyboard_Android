package com.patronhubdevs.keyboard.language

import java.io.DataInputStream
import java.io.InputStream
import java.util.zip.GZIPInputStream

/**
 * Read-only word list in a compact, sorted, packed form (the `.phlex` asset).
 *
 * Keys are lower-case ISO-8859-1 bytes stored back to back ([keys] + [offsets]), which keeps
 * a 130,000-word English list in about 2 MB of heap instead of the 10+ MB a `String` per word
 * would take. Because the keys are sorted, every prefix is a contiguous range, so the array
 * doubles as an implicit trie: [childGroups] enumerates the next letters under a prefix,
 * which is what the spelling corrector walks.
 */
class Lexicon private constructor(
    val language: String,
    private val keys: ByteArray,
    private val offsets: IntArray,
    private val scores: ByteArray,
    private val flags: ByteArray,
    private val displays: Map<Int, String>,
) {
    val size: Int get() = offsets.size - 1

    fun length(i: Int): Int = offsets[i + 1] - offsets[i]

    /** Byte (0..255) of entry [i] at [pos], or -1 past its end. */
    fun byteAt(i: Int, pos: Int): Int {
        val start = offsets[i]
        return if (pos < offsets[i + 1] - start) keys[start + pos].toInt() and 0xFF else -1
    }

    /** True if entry [i] starts with [prefix] (lower case), without allocating. */
    fun startsWith(i: Int, prefix: String): Boolean {
        val start = offsets[i]
        if (offsets[i + 1] - start < prefix.length) return false
        for (k in prefix.indices) if ((keys[start + k].toInt() and 0xFF) != prefix[k].code) return false
        return true
    }

    fun keyAt(i: Int): String = String(keys, offsets[i], length(i), Charsets.ISO_8859_1)

    /** How the word is written: "monday" -> "Monday", "iphone" -> "iPhone", otherwise the key. */
    fun displayAt(i: Int): String {
        displays[i]?.let { return it }
        val k = keyAt(i)
        return if ((flagsAt(i) and FLAG_PROPER) != 0) k.replaceFirstChar { it.uppercaseChar() } else k
    }

    /** Relative frequency 0..1. */
    fun scoreAt(i: Int): Float = (scores[i].toInt() and 0xFF) / 255f

    fun flagsAt(i: Int): Int = flags[i].toInt() and 0xFF

    /** Index of a lower-case word, or -1. */
    fun indexOf(word: String): Int {
        val target = encode(word) ?: return -1
        var lo = 0
        var hi = size - 1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val c = compare(mid, target, target.size)
            if (c == 0 && length(mid) == target.size) return mid
            if (c < 0 || (c == 0 && length(mid) < target.size)) lo = mid + 1 else hi = mid - 1
        }
        return -1
    }

    fun contains(word: String): Boolean = indexOf(word) >= 0

    /**
     * The [TOP_COUNT] most frequent non-blocked, non-rare entries, most frequent first. Used for
     * one- and two-letter prefixes, whose full ranges hold thousands of words. Built on first
     * use; [VocabularyManager.load] warms it on the loading thread.
     */
    val topIndices: IntArray by lazy {
        (0 until size).filter { (flagsAt(it) and (FLAG_BLOCKED or FLAG_RARE)) == 0 }
            .sortedByDescending { scores[it].toInt() and 0xFF }
            .take(TOP_COUNT).toIntArray()
    }

    /** Entries whose key starts with [prefix], as an index range [first, last). */
    fun prefixRange(prefix: String): IntRange {
        val p = encode(prefix) ?: return IntRange.EMPTY
        val start = lowerBound(p)
        var lo = start
        var hi = size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (compare(mid, p, p.size) <= 0) lo = mid + 1 else hi = mid
        }
        return start until lo
    }

    /**
     * Calls [visit] for each distinct byte at [depth] within [from, to) — all entries in the
     * range must share their first [depth] bytes — with the sub-range holding that byte.
     * The entry exactly [depth] long, if any, comes first in the range and is skipped.
     */
    inline fun childGroups(from: Int, to: Int, depth: Int, visit: (byte: Int, start: Int, end: Int) -> Unit) {
        var i = from
        if (i < to && length(i) == depth) i++
        while (i < to) {
            val b = byteAt(i, depth)
            var lo = i + 1
            var hi = to
            while (lo < hi) {
                val mid = (lo + hi) ushr 1
                if (byteAt(mid, depth) <= b) lo = mid + 1 else hi = mid
            }
            visit(b, i, lo)
            i = lo
        }
    }

    private fun lowerBound(p: ByteArray): Int {
        var lo = 0
        var hi = size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            val c = compare(mid, p, p.size)
            if (c < 0 || (c == 0 && length(mid) < p.size)) lo = mid + 1 else hi = mid
        }
        return lo
    }

    /** Compares the first min(len, n) bytes of entry [i] with [p]; shorter-equal counts as equal. */
    private fun compare(i: Int, p: ByteArray, n: Int): Int {
        val start = offsets[i]
        val len = offsets[i + 1] - start
        val m = minOf(len, n)
        for (k in 0 until m) {
            val a = keys[start + k].toInt() and 0xFF
            val b = p[k].toInt() and 0xFF
            if (a != b) return a - b
        }
        return 0
    }

    companion object {
        const val FLAG_COMMON = 1
        const val FLAG_STANDARD = 2
        const val FLAG_RARE = 4
        const val FLAG_CORPUS = 8
        const val FLAG_PROPER = 16
        const val FLAG_BLOCKED = 32
        const val FLAG_STEM = 64
        const val TOP_COUNT = 4000

        /** Lower-case ISO-8859-1 bytes, or null if the word has characters outside it. */
        fun encode(word: String): ByteArray? {
            val out = ByteArray(word.length)
            for (i in word.indices) {
                val c = word[i]
                if (c.code > 255) return null
                out[i] = c.code.toByte()
            }
            return out
        }

        /** Reads a gzip-compressed `.phlex` stream (see tools/language/build_language_assets.py). */
        fun read(input: InputStream): Lexicon {
            val inp = DataInputStream(GZIPInputStream(input.buffered(64 * 1024), 64 * 1024).buffered(64 * 1024))
            val magic = ByteArray(4)
            inp.readFully(magic)
            require(String(magic, Charsets.US_ASCII) == "PHLX") { "Not a .phlex lexicon" }
            val version = inp.readUnsignedByte()
            require(version == 1) { "Unsupported .phlex version $version" }
            val lang = ByteArray(inp.readUnsignedByte()).also { inp.readFully(it) }
            val count = inp.readInt()
            val offsets = IntArray(count + 1)
            val scores = ByteArray(count)
            val flags = ByteArray(count)
            var buf = ByteArray(maxOf(1024, count * 10))
            var used = 0
            val prev = ByteArray(256)
            var prevLen = 0
            for (i in 0 until count) {
                val shared = inp.readUnsignedByte()
                val suffix = inp.readUnsignedByte()
                require(shared <= prevLen) { "Corrupt lexicon at entry $i" }
                inp.readFully(prev, shared, suffix)
                prevLen = shared + suffix
                if (used + prevLen > buf.size) buf = buf.copyOf(maxOf(buf.size * 2, used + prevLen))
                System.arraycopy(prev, 0, buf, used, prevLen)
                offsets[i] = used
                used += prevLen
                scores[i] = inp.readByte()
                flags[i] = inp.readByte()
            }
            offsets[count] = used
            val displayCount = inp.readInt()
            val displays = HashMap<Int, String>(displayCount * 2)
            repeat(displayCount) {
                val index = inp.readInt()
                val bytes = ByteArray(inp.readUnsignedByte()).also { inp.readFully(it) }
                displays[index] = String(bytes, Charsets.ISO_8859_1)
            }
            return Lexicon(String(lang, Charsets.US_ASCII), buf.copyOf(used), offsets, scores, flags, displays)
        }

        /** Builds a lexicon in memory (tests, small word lists). [score] is 0..255. */
        fun of(language: String, entries: List<Entry>): Lexicon {
            val sorted = entries.distinctBy { it.word.lowercase() }
                .mapNotNull { e -> encode(e.word.lowercase())?.let { it to e } }
                .sortedWith { a, b -> compareBytes(a.first, b.first) }
            val keys = ArrayList<Byte>()
            val offsets = IntArray(sorted.size + 1)
            val scores = ByteArray(sorted.size)
            val flags = ByteArray(sorted.size)
            val displays = HashMap<Int, String>()
            sorted.forEachIndexed { i, (bytes, e) ->
                offsets[i] = keys.size
                bytes.forEach { keys.add(it) }
                scores[i] = e.score.coerceIn(0, 255).toByte()
                var f = e.flags
                if (e.word != e.word.lowercase()) {
                    f = f or FLAG_PROPER
                    if (e.word != e.word.lowercase().replaceFirstChar { it.uppercaseChar() }) displays[i] = e.word
                }
                flags[i] = f.toByte()
            }
            offsets[sorted.size] = keys.size
            return Lexicon(language, keys.toByteArray(), offsets, scores, flags, displays)
        }

        private fun compareBytes(a: ByteArray, b: ByteArray): Int {
            for (i in 0 until minOf(a.size, b.size)) {
                val d = (a[i].toInt() and 0xFF) - (b[i].toInt() and 0xFF)
                if (d != 0) return d
            }
            return a.size - b.size
        }
    }

    data class Entry(val word: String, val score: Int, val flags: Int = FLAG_COMMON)
}
