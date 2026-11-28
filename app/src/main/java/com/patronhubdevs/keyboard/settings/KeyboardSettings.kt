package com.patronhubdevs.keyboard.settings

import com.patronhubdevs.keyboard.ime.LogicConfig
import com.patronhubdevs.keyboard.language.LanguageMode

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class KeyShape(val radiusDp: Float) { ROUNDED(8f), SOFT(14f), SQUARE(3f) }

/** Every user preference. Defaults here are the defaults of a fresh install. */
data class KeyboardSettings(
    /** English, Filipino, or automatic bilingual (Taglish). */
    val languageMode: LanguageMode = LanguageMode.AUTO,
    /** Show the globe key that cycles the language mode. */
    val languageKey: Boolean = true,
    /** Offer next-word predictions after a finished word. */
    val predictions: Boolean = true,
    val numberRow: Boolean = false,
    val heightScale: Float = 1f,
    val keyBorders: Boolean = true,
    val keyShape: KeyShape = KeyShape.ROUNDED,
    val keyPopup: Boolean = true,
    val keyHints: Boolean = true,
    val sound: Boolean = false,
    val haptic: Boolean = true,
    val autoCapitalize: Boolean = true,
    val autoCorrect: Boolean = true,
    val suggestions: Boolean = true,
    val doubleSpacePeriod: Boolean = true,
    val learnWords: Boolean = true,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val personalDictionary: Set<String> = emptySet(),
    val shortcuts: Map<String, String> = emptyMap(),
) {
    fun toLogicConfig(): LogicConfig = LogicConfig(
        autoCapitalize = autoCapitalize,
        autoCorrect = autoCorrect,
        suggestions = suggestions,
        doubleSpacePeriod = doubleSpacePeriod,
        learnWords = learnWords,
        predictions = predictions,
    )

    companion object {
        const val MIN_HEIGHT_SCALE = 0.8f
        const val MAX_HEIGHT_SCALE = 1.3f

        /**
         * Settings written by 1.0/1.1 stored a set of enabled languages ("en", "fil") and a
         * current language. 1.2 has one mode instead: both enabled becomes AUTO (English and
         * Filipino together, which is what the old Filipino setting already did), a single
         * enabled language becomes that language with the globe key hidden.
         * Returns null when there is nothing to migrate.
         */
        fun migrateLegacyLanguages(enabled: Set<String>?): Pair<LanguageMode, Boolean>? {
            if (enabled.isNullOrEmpty()) return null
            val en = "en" in enabled
            val fil = "fil" in enabled
            return when {
                en && fil -> LanguageMode.AUTO to true
                fil -> LanguageMode.FILIPINO to false
                en -> LanguageMode.ENGLISH to false
                else -> null
            }
        }

        /** Trims and validates a personal-dictionary entry; null if it is not acceptable. */
        fun cleanWord(raw: String): String? {
            val w = raw.trim()
            if (w.length !in 1..48 || w.any { it.isWhitespace() }) return null
            return w
        }

        /** Trims and validates a shortcut key; null if it is not acceptable. */
        fun cleanShortcut(raw: String): String? {
            val k = raw.trim().lowercase()
            if (k.length !in 1..24 || !k.all { it.isLetterOrDigit() } || !k[0].isLetter()) return null
            return k
        }
    }
}
