package com.patronhubdevs.keyboard.language

/**
 * Tracks which language the user has recently been writing, word by word, and turns it into
 * gentle weights for ranking. It never decides validity and never forces a word into one
 * language; in AUTO mode both languages stay fully available, only their order shifts.
 */
class LanguageDetector {
    /** -1 = clearly English lately, +1 = clearly Filipino lately. */
    var lean: Float = 0f
        private set

    fun reset() { lean = 0f }

    fun observe(sources: Set<WordValidator.Source>) {
        val en = WordValidator.Source.ENGLISH in sources
        val fil = WordValidator.Source.FILIPINO in sources || WordValidator.Source.FILIPINO_MORPHOLOGY in sources
        lean = when {
            fil && !en -> lean * DECAY + STEP
            en && !fil -> lean * DECAY - STEP
            else -> lean * NEUTRAL_DECAY
        }.coerceIn(-1f, 1f)
    }

    /** Ranking weights (english, filipino) for [mode]. */
    fun weights(mode: LanguageMode): Pair<Float, Float> = when (mode) {
        LanguageMode.ENGLISH -> 1f to 0f
        LanguageMode.FILIPINO -> TAGLISH_SECONDARY to 1f
        LanguageMode.AUTO -> {
            val shift = 0.35f * lean
            (1f - maxOf(0f, shift)) to (1f + minOf(0f, shift))
        }
    }

    companion object {
        private const val DECAY = 0.6f
        private const val STEP = 0.4f
        private const val NEUTRAL_DECAY = 0.85f
        /** English still offered in Filipino mode (Taglish), ranked below Filipino. */
        const val TAGLISH_SECONDARY = 0.7f
    }
}
