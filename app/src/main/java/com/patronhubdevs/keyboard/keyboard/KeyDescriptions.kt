package com.patronhubdevs.keyboard.keyboard

import com.patronhubdevs.keyboard.ime.EnterAction
import com.patronhubdevs.keyboard.ime.ShiftState
import java.util.Locale

/** Spoken labels for keys (TalkBack and other accessibility services). */
object KeyDescriptions {
    private val symbolNames = mapOf(
        "." to "Period", "," to "Comma", "?" to "Question mark", "!" to "Exclamation mark",
        "'" to "Apostrophe", "\"" to "Quotation mark", "@" to "At sign", "#" to "Number sign",
        "&" to "Ampersand", "-" to "Dash", "_" to "Underscore", "/" to "Slash", "\\" to "Backslash",
        ":" to "Colon", ";" to "Semicolon", "(" to "Left parenthesis", ")" to "Right parenthesis",
        "+" to "Plus", "*" to "Asterisk", "=" to "Equals", "%" to "Percent", "₱" to "Peso sign",
        "$" to "Dollar sign", "€" to "Euro sign", "£" to "Pound sign", "~" to "Tilde", "|" to "Vertical bar",
        "<" to "Less than", ">" to "Greater than", "[" to "Left bracket", "]" to "Right bracket",
        "{" to "Left brace", "}" to "Right brace", "^" to "Caret", "`" to "Grave accent",
    )

    fun describe(key: Key, shift: ShiftState, action: EnterAction): String = when (key.type) {
        KeyType.CHAR -> describeChar(key.label, shift != ShiftState.OFF)
        KeyType.SHIFT -> when (shift) {
            ShiftState.OFF -> "Shift"
            ShiftState.ON, ShiftState.AUTO -> "Shift, on"
            ShiftState.LOCKED -> "Caps lock, on"
        }
        KeyType.BACKSPACE -> "Delete"
        KeyType.ENTER -> when (action) {
            EnterAction.NONE -> "Enter"
            EnterAction.GO -> "Go"
            EnterAction.SEARCH -> "Search"
            EnterAction.SEND -> "Send"
            EnterAction.NEXT -> "Next"
            EnterAction.DONE -> "Done"
            EnterAction.PREVIOUS -> "Previous"
        }
        KeyType.SPACE -> if (key.label.isEmpty()) "Space" else "Space, ${key.label}"
        KeyType.MODE_SYMBOLS -> "Symbols"
        KeyType.MODE_SYMBOLS_ALT -> "More symbols"
        KeyType.MODE_LETTERS -> "Letters"
        KeyType.EMOJI -> "Emoji"
        KeyType.LANGUAGE -> "Switch language"
    }

    fun describeChar(label: String, upper: Boolean): String {
        symbolNames[label]?.let { return it }
        if (label.length == 1 && Character.isLetter(label[0])) {
            return if (upper) "Capital ${label.uppercase(Locale.ROOT)}" else label
        }
        return label
    }
}
