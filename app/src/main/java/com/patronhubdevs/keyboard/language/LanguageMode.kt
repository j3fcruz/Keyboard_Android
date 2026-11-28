package com.patronhubdevs.keyboard.language

/** Which language(s) the keyboard predicts and corrects towards. */
enum class LanguageMode(val code: String, val label: String) {
    ENGLISH("en", "English"),
    FILIPINO("fil", "Filipino"),
    /** Bilingual: English and Filipino together, including Taglish within one sentence. */
    AUTO("auto", "English + Filipino");

    fun next(): LanguageMode = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromCode(code: String?): LanguageMode? = entries.firstOrNull { it.code == code }
    }
}
