package com.patronhubdevs.keyboard.keyboard

/** Builds every key layout. Pure Kotlin so it can be unit tested on the JVM. */
object LayoutFactory {

    data class Options(
        val mode: KeyboardMode,
        val variant: FieldVariant = FieldVariant.NORMAL,
        val numberRow: Boolean = false,
        val languageKey: Boolean = false,
        val spaceLabel: String = "",
    )

    private val accents: Map<String, List<String>> = mapOf(
        "a" to listOf("á", "à", "â", "ä", "ã", "å", "æ"),
        "e" to listOf("é", "è", "ê", "ë"),
        "i" to listOf("í", "ì", "î", "ï"),
        "o" to listOf("ó", "ò", "ô", "ö", "õ", "ø"),
        "u" to listOf("ú", "ù", "û", "ü"),
        "n" to listOf("ñ"),
        "c" to listOf("ç"),
        "s" to listOf("ß"),
        "y" to listOf("ý", "ÿ"),
    )

    private const val DIGITS = "1234567890"

    fun build(o: Options): KeyboardLayout = when (o.mode) {
        KeyboardMode.LETTERS -> letters(o)
        KeyboardMode.SYMBOLS -> symbols(o)
        KeyboardMode.SYMBOLS_ALT -> symbolsAlt(o)
        KeyboardMode.NUMERIC -> numeric()
        KeyboardMode.PHONE -> phone()
    }

    private fun char(c: String, alternates: List<String> = emptyList(), hint: String? = null) =
        Key(KeyType.CHAR, c, c, 1f, alternates, hint)

    private fun chars(s: String): List<Key> = s.map { char(it.toString()) }

    private fun digitRow(): KeyRow = KeyRow(chars(DIGITS))

    private fun letters(o: Options): KeyboardLayout {
        val rows = ArrayList<KeyRow>()
        if (o.numberRow) rows += digitRow()

        val top = "qwertyuiop".mapIndexed { i, ch ->
            val c = ch.toString()
            val acc = accents[c].orEmpty()
            if (o.numberRow) char(c, acc)
            else char(c, listOf(DIGITS[i].toString()) + acc, DIGITS[i].toString())
        }
        rows += KeyRow(top)
        rows += KeyRow("asdfghjkl".map { char(it.toString(), accents[it.toString()].orEmpty()) }, 0.5f)
        rows += KeyRow(
            listOf(Key(KeyType.SHIFT, weight = 1.5f)) +
                "zxcvbnm".map { char(it.toString(), accents[it.toString()].orEmpty()) } +
                Key(KeyType.BACKSPACE, weight = 1.5f),
        )
        rows += bottomRow(o, Key(KeyType.MODE_SYMBOLS, "?123", weight = 1.5f), withExtras = true)
        return KeyboardLayout(KeyboardMode.LETTERS, rows)
    }

    private fun bottomRow(o: Options, modeKey: Key, withExtras: Boolean): KeyRow {
        val period = char(".", listOf(",", "?", "!", "'", "\"", ":", ";", "-", "@", "(", ")"))
        val enter = Key(KeyType.ENTER, weight = 1.5f)
        val keys = ArrayList<Key>()
        keys += modeKey
        when {
            !withExtras -> {
                keys += char(",")
                keys += Key(KeyType.SPACE, o.spaceLabel, " ", 5f)
            }
            o.variant == FieldVariant.EMAIL -> {
                keys += char("@")
                keys += Key(KeyType.SPACE, o.spaceLabel, " ", 5f)
            }
            o.variant == FieldVariant.URL -> {
                keys += char("/", listOf(":", "-", "_", "?", "=", "&"))
                keys += Key(KeyType.SPACE, o.spaceLabel, " ", 5f)
            }
            else -> {
                keys += Key(KeyType.EMOJI)
                if (o.languageKey) keys += Key(KeyType.LANGUAGE)
                keys += char(",")
                keys += Key(KeyType.SPACE, o.spaceLabel, " ", if (o.languageKey) 3f else 4f)
            }
        }
        keys += period
        keys += enter
        return KeyRow(keys)
    }

    private fun symbols(o: Options): KeyboardLayout {
        val row2 = listOf(
            char("@"), char("#"), char("₱", listOf("$", "€", "£", "¥", "¢")), char("_"), char("&"),
            char("-", listOf("–", "—", "·")), char("+", listOf("±")), char("("), char(")"), char("/"),
        )
        val row3 = listOf(Key(KeyType.MODE_SYMBOLS_ALT, "=\\<", weight = 1.5f)) +
            listOf(
                char("*"), char("\"", listOf("“", "”", "„")), char("'", listOf("‘", "’")),
                char(":"), char(";"), char("!", listOf("¡")), char("?", listOf("¿")),
            ) + Key(KeyType.BACKSPACE, weight = 1.5f)
        return KeyboardLayout(
            KeyboardMode.SYMBOLS,
            listOf(
                digitRow(), KeyRow(row2), KeyRow(row3),
                bottomRow(o, Key(KeyType.MODE_LETTERS, "ABC", weight = 1.5f), withExtras = false),
            ),
        )
    }

    private fun symbolsAlt(o: Options): KeyboardLayout {
        val row3 = listOf(Key(KeyType.MODE_SYMBOLS, "?123", weight = 1.5f)) +
            chars("<>[]%©™") + Key(KeyType.BACKSPACE, weight = 1.5f)
        return KeyboardLayout(
            KeyboardMode.SYMBOLS_ALT,
            listOf(
                KeyRow(chars("~`|•√π÷×¶∆")), KeyRow(chars("£€$¢^°={}\\")), KeyRow(row3),
                bottomRow(o, Key(KeyType.MODE_LETTERS, "ABC", weight = 1.5f), withExtras = false),
            ),
        )
    }

    private fun numeric(): KeyboardLayout = KeyboardLayout(
        KeyboardMode.NUMERIC,
        listOf(
            KeyRow(chars("123") + char("-", listOf("+", "/", "*"))),
            KeyRow(chars("456") + Key(KeyType.SPACE, "", " ")),
            KeyRow(chars("789") + Key(KeyType.BACKSPACE)),
            KeyRow(listOf(char(","), char("0"), char("."), Key(KeyType.ENTER))),
        ),
    )

    private fun phone(): KeyboardLayout = KeyboardLayout(
        KeyboardMode.PHONE,
        listOf(
            KeyRow(chars("123") + char("-", listOf("(", ")", "/", "."))),
            KeyRow(chars("456") + char("+", listOf(",", ";", " "))),
            KeyRow(chars("789") + Key(KeyType.BACKSPACE)),
            KeyRow(listOf(char("*"), char("0"), char("#"), Key(KeyType.ENTER))),
        ),
    )
}
