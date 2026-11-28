package com.patronhubdevs.keyboard.settings

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.Locale

/**
 * Import and export of the personal dictionary (TXT or CSV) and text shortcuts (CSV).
 * Pure Kotlin, no Android types, so it is unit-tested on the JVM. Reading and writing the
 * chosen file is done by the caller through Android's file picker.
 */
data class ImportSummary(
    val added: Int = 0,
    val replaced: Int = 0,
    val duplicates: Int = 0,
    val invalid: Int = 0,
    val overLimit: Int = 0,
) {
    fun message(noun: String): String {
        val parts = ArrayList<String>()
        if (added > 0) parts += "Added $added $noun"
        if (replaced > 0) parts += "Replaced $replaced"
        if (duplicates > 0) parts += "$duplicates already existed"
        if (invalid > 0) parts += "$invalid skipped (not valid)"
        if (overLimit > 0) parts += "$overLimit not added (limit reached)"
        return if (parts.isEmpty()) "Nothing to import." else parts.joinToString(". ") + "."
    }
}

/** Reads a whole imported file into text and writes CSV the way spreadsheets expect it. */
object ListCodec {
    const val MAX_IMPORT_BYTES = 1_000_000
    const val BOM = "\uFEFF"

    /**
     * UTF-8 (with or without BOM) or UTF-16 with BOM; anything that is not valid UTF-8 is read
     * as Windows-1252, which is what Excel's "CSV" export produces on Windows. Returns null for
     * binary data (an .xlsx or image picked by mistake).
     */
    fun decode(bytes: ByteArray): String? {
        if (bytes.size >= 2) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            if (b0 == 0xFF && b1 == 0xFE) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            if (b0 == 0xFE && b1 == 0xFF) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        if (bytes.any { it.toInt() == 0 }) return null
        val text = try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes)).toString()
        } catch (e: CharacterCodingException) {
            String(bytes, windows1252())
        }
        return text.removePrefix(BOM)
    }

    private fun windows1252(): Charset = try { Charset.forName("windows-1252") } catch (e: Exception) { Charsets.ISO_8859_1 }
}

/** RFC 4180 CSV: quoted fields, doubled quotes, embedded commas and line breaks. */
object Csv {
    /** The first line decides: comma, semicolon (European Excel) or tab. */
    fun detectDelimiter(text: String): Char {
        var best = ','
        var bestCount = 0
        val firstLine = text.lineSequence().firstOrNull { it.isNotBlank() } ?: return best
        for (d in charArrayOf(',', ';', '\t')) {
            var inQuotes = false
            var n = 0
            for (c in firstLine) {
                if (c == '"') {
                    inQuotes = !inQuotes
                } else if (c == d && !inQuotes) {
                    n++
                }
            }
            if (n > bestCount) { best = d; bestCount = n }
        }
        return best
    }

    /** Blank lines are skipped. */
    fun parse(text: String, delimiter: Char = detectDelimiter(text)): List<List<String>> {
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var rowQuoted = false

        fun endCell() { row.add(cell.toString()); cell.setLength(0) }
        fun endRow() {
            endCell()
            if (!(row.size == 1 && row[0].isBlank() && !rowQuoted)) rows.add(row)
            row = ArrayList()
            rowQuoted = false
        }

        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') { cell.append('"'); i++ } else inQuotes = false
                } else cell.append(c)
            } else when {
                c == '"' && cell.isEmpty() -> { inQuotes = true; rowQuoted = true }
                c == delimiter -> endCell()
                c == '\r' -> { if (i + 1 < text.length && text[i + 1] == '\n') i++; endRow() }
                c == '\n' -> endRow()
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty() || rowQuoted) endRow()
        return rows
    }

    /** Comma-separated, CRLF line ends, quoting only where needed. */
    fun write(rows: List<List<String>>): String =
        rows.joinToString(separator = "\r\n", postfix = "\r\n") { r -> r.joinToString(",") { quote(it) } }

    private fun quote(s: String): String {
        val needs = s.any { it == ',' || it == '"' || it == '\n' || it == '\r' } || s.startsWith(' ') || s.endsWith(' ')
        return if (needs) "\"" + s.replace("\"", "\"\"") + "\"" else s
    }
}

/** Personal dictionary: TXT (one word per line) or CSV. Case-insensitive, no duplicates. */
object WordList {
    const val MAX_WORDS = 20_000
    private val HEADERS = setOf("word", "words", "keyword", "keywords", "term", "terms")

    class Parsed(val words: List<String>, val invalid: Int, val duplicatesInFile: Int)
    class Merge(val result: Set<String>, val summary: ImportSummary)

    /**
     * Without a header every cell of every row is a word, so one-per-line files and
     * comma-separated lists both work. With a header (word, keyword, ...) only that column is read.
     */
    fun parse(text: String): Parsed {
        val rows = Csv.parse(text)
        var column = -1
        var start = 0
        if (rows.isNotEmpty()) {
            val idx = rows[0].indexOfFirst { it.trim().lowercase(Locale.ROOT) in HEADERS }
            if (idx >= 0) { column = idx; start = 1 }
        }
        val seen = HashSet<String>()
        val out = ArrayList<String>()
        var invalid = 0
        var dup = 0
        for (r in rows.subList(start, rows.size)) {
            val cells = if (column >= 0) listOfNotNull(r.getOrNull(column)) else r
            for (raw in cells) {
                if (raw.isBlank()) continue
                val w = KeyboardSettings.cleanWord(raw)
                if (w == null) { invalid++; continue }
                if (seen.add(w.lowercase(Locale.ROOT))) out.add(w) else dup++
            }
        }
        return Parsed(out, invalid, dup)
    }

    /** Adds the new words; a word already present in any capitalisation is skipped, and yours is kept. */
    fun merge(existing: Set<String>, parsed: Parsed): Merge {
        val known = HashSet<String>()
        for (w in existing) known.add(w.lowercase(Locale.ROOT))
        val result = LinkedHashSet(existing)
        var added = 0
        var dup = parsed.duplicatesInFile
        var over = 0
        for (w in parsed.words) {
            val k = w.lowercase(Locale.ROOT)
            if (k in known) { dup++; continue }
            if (result.size >= MAX_WORDS) { over++; continue }
            known.add(k)
            result.add(w)
            added++
        }
        return Merge(result, ImportSummary(added = added, duplicates = dup, invalid = parsed.invalid, overLimit = over))
    }

    /** One word, ignoring capitalisation duplicates. */
    fun add(existing: Set<String>, word: String): Set<String> =
        if (existing.any { it.equals(word, ignoreCase = true) }) existing else existing + word

    fun export(words: Collection<String>, csv: Boolean): String {
        val sorted = words.sortedWith(String.CASE_INSENSITIVE_ORDER)
        return if (csv) {
            ListCodec.BOM + Csv.write(listOf(listOf("word")) + sorted.map { listOf(it) })
        } else if (sorted.isEmpty()) "" else sorted.joinToString("\n", postfix = "\n")
    }
}

/** Text shortcuts as CSV with the header `shortcut,expands_to`. */
object ShortcutList {
    const val MAX_SHORTCUTS = 2_000
    const val MAX_EXPANSION = 1_000
    private val KEY_HEADERS = setOf("shortcut", "shortcuts", "abbreviation", "trigger", "key")
    private val VALUE_HEADERS = setOf("expands_to", "expandsto", "expansion", "expands", "text", "replacement", "phrase")

    class Parsed(val entries: Map<String, String>, val invalid: Int, val duplicatesInFile: Int)

    /** What an import would do against the current shortcuts. */
    class Plan(
        val additions: Map<String, String>,
        /** Existing shortcut -> the different expansion the file offers. */
        val conflicts: Map<String, String>,
        val identical: Int,
        val invalid: Int,
        val duplicatesInFile: Int,
        val overLimit: Int,
    )

    fun parse(text: String): Parsed {
        val delimiter = Csv.detectDelimiter(text)
        val rows = Csv.parse(text, delimiter)
        var start = 0
        if (rows.isNotEmpty() && isHeader(rows[0])) start = 1
        val out = LinkedHashMap<String, String>()
        var invalid = 0
        var dup = 0
        for (r in rows.subList(start, rows.size)) {
            if (r.size < 2) { invalid++; continue }
            val key = KeyboardSettings.cleanShortcut(r[0])
            // An unquoted comma inside the expansion splits it; put the pieces back together.
            val extra = r.subList(2, r.size)
            val expansion = if (extra.all { it.isBlank() }) r[1] else (listOf(r[1]) + extra).joinToString(delimiter.toString())
            if (key == null || expansion.isBlank() || expansion.length > MAX_EXPANSION) { invalid++; continue }
            if (key in out) dup++ else out[key] = expansion
        }
        return Parsed(out, invalid, dup)
    }

    private fun isHeader(r: List<String>): Boolean {
        if (r.isEmpty() || r[0].trim().lowercase(Locale.ROOT) !in KEY_HEADERS) return false
        if (r.size < 2) return true
        return r[1].trim().lowercase(Locale.ROOT).replace(' ', '_') in VALUE_HEADERS
    }

    fun plan(existing: Map<String, String>, parsed: Parsed): Plan {
        val current = existing.mapKeys { it.key.lowercase(Locale.ROOT) }
        val additions = LinkedHashMap<String, String>()
        val conflicts = LinkedHashMap<String, String>()
        var identical = 0
        var over = 0
        for ((k, v) in parsed.entries) {
            val have = current[k]
            when {
                have == null -> {
                    if (current.size + additions.size >= MAX_SHORTCUTS) over++ else additions[k] = v
                }
                have == v -> identical++
                else -> conflicts[k] = v
            }
        }
        return Plan(additions, conflicts, identical, parsed.invalid, parsed.duplicatesInFile, over)
    }

    /** New shortcuts are always added. Conflicting ones replace yours only when [replace] is true. */
    fun apply(existing: Map<String, String>, plan: Plan, replace: Boolean): Pair<Map<String, String>, ImportSummary> {
        val result = LinkedHashMap(existing)
        result.putAll(plan.additions)
        if (replace) result.putAll(plan.conflicts)
        val summary = ImportSummary(
            added = plan.additions.size,
            replaced = if (replace) plan.conflicts.size else 0,
            duplicates = plan.identical + plan.duplicatesInFile + if (replace) 0 else plan.conflicts.size,
            invalid = plan.invalid,
            overLimit = plan.overLimit,
        )
        return result to summary
    }

    fun export(shortcuts: Map<String, String>): String =
        ListCodec.BOM + Csv.write(
            listOf(listOf("shortcut", "expands_to")) + shortcuts.entries.sortedBy { it.key }.map { listOf(it.key, it.value) },
        )
}
