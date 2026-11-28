package com.patronhubdevs.keyboard.keyboard

/** Which key set is on screen. */
enum class KeyboardMode { LETTERS, SYMBOLS, SYMBOLS_ALT, NUMERIC, PHONE }

/** Field flavour that changes the bottom row of the letter layout. */
enum class FieldVariant { NORMAL, EMAIL, URL }

enum class KeyType {
    CHAR, SHIFT, BACKSPACE, ENTER, SPACE,
    MODE_SYMBOLS, MODE_SYMBOLS_ALT, MODE_LETTERS,
    EMOJI, LANGUAGE,
}

/**
 * One key. [output] is what a CHAR key types (lower case; the engine applies shift).
 * [alternates] are offered on long-press. [hint] is the small corner label.
 */
data class Key(
    val type: KeyType,
    val label: String = "",
    val output: String = label,
    val weight: Float = 1f,
    val alternates: List<String> = emptyList(),
    val hint: String? = null,
)

/** A row of keys. [sidePadding] is empty space (in key-weight units) on each side. */
data class KeyRow(val keys: List<Key>, val sidePadding: Float = 0f) {
    val totalWeight: Float get() = keys.sumOf { it.weight.toDouble() }.toFloat() + sidePadding * 2
}

data class KeyboardLayout(val mode: KeyboardMode, val rows: List<KeyRow>)
