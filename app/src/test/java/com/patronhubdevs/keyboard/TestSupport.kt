package com.patronhubdevs.keyboard

import com.patronhubdevs.keyboard.ime.EditorProfile
import com.patronhubdevs.keyboard.ime.InputLogic
import com.patronhubdevs.keyboard.ime.LogicConfig
import com.patronhubdevs.keyboard.ime.ShiftState
import com.patronhubdevs.keyboard.keyboard.Key
import com.patronhubdevs.keyboard.keyboard.KeyType
import com.patronhubdevs.keyboard.keyboard.KeyboardMode
import com.patronhubdevs.keyboard.suggestions.LearnedWords
import com.patronhubdevs.keyboard.language.EnglishDictionary
import com.patronhubdevs.keyboard.language.FilipinoDictionary
import com.patronhubdevs.keyboard.language.LanguageMode
import com.patronhubdevs.keyboard.language.Lexicon
import com.patronhubdevs.keyboard.language.VocabularyManager
import com.patronhubdevs.keyboard.suggestions.SuggestionResult

const val TYPE_TEXT = 0x1
const val CAP_SENTENCES = 0x4000
const val CAP_WORDS = 0x2000
const val CAP_CHARS = 0x1000
const val MULTI_LINE = 0x20000
const val NO_SUGGESTIONS = 0x80000

private fun lex(lang: String, vararg words: Pair<String, Int>, blocked: Set<String> = emptySet()): Lexicon =
    Lexicon.of(lang, words.map { (w, score) ->
        Lexicon.Entry(w, score / 4, if (w in blocked) Lexicon.FLAG_COMMON or Lexicon.FLAG_BLOCKED else Lexicon.FLAG_COMMON)
    })

/** Small English lexicon for logic tests (scores on the old 0..1000 scale, stored as 0..255). */
fun miniEnglish(): Lexicon = lex(
    "en",
    "the" to 990, "hello" to 750, "help" to 780, "world" to 700, "you" to 1000, "your" to 900, "are" to 950,
    "there" to 850, "their" to 800, "they" to 900, "this" to 940, "that" to 950, "have" to 930, "what" to 940,
    "going" to 800, "good" to 850, "morning" to 700, "because" to 780, "friend" to 720, "tomorrow" to 700,
    "people" to 800, "a" to 980, "i" to 996, "is" to 970, "it" to 975, "to" to 985, "and" to 980, "don't" to 860,
    "I'm" to 900, "keyboard" to 500, "damn" to 600, "test" to 700, "testing" to 600, "word" to 700,
    blocked = setOf("damn"),
)

fun miniFilipino(): Lexicon = lex(
    "fil", "salamat" to 600, "kumusta" to 400, "maganda" to 520, "ang" to 1000, "hindi" to 900, "ako" to 880, "po" to 700,
)

fun miniVocabulary(learned: LearnedWords = LearnedWords(), mode: LanguageMode = LanguageMode.ENGLISH): VocabularyManager =
    VocabularyManager(learned).apply {
        install(EnglishDictionary(miniEnglish()), FilipinoDictionary(miniFilipino()))
        this.mode = mode
    }

/** A logic + fake editor + real engine wired together the way the service does it. */
class Harness(
    initial: String = "",
    inputType: Int = TYPE_TEXT or CAP_SENTENCES,
    imeOptions: Int = 0,
    config: LogicConfig = LogicConfig(),
    language: String = "en",
    mode: LanguageMode = if (language == "fil") LanguageMode.FILIPINO else LanguageMode.ENGLISH,
) : InputLogic.Listener {
    val editor = FakeEditor(initial)
    val learned = LearnedWords()
    val engine = miniVocabulary(learned, mode)
    var now = 10_000L
    val logic = InputLogic(editor, engine, this) { now }
    var suggestions: SuggestionResult? = null
    var suggestionEvents = 0
    var mode: KeyboardMode = KeyboardMode.LETTERS

    init {
        logic.config = config
        logic.startInput(EditorProfile.from(inputType, imeOptions))
    }

    override fun onSuggestions(result: SuggestionResult?) { suggestions = result; if (result != null) suggestionEvents++ }
    override fun onShiftChanged(state: ShiftState) {}
    override fun onModeChanged(mode: KeyboardMode) { this.mode = mode }

    /** Reports the editor's selection back, as the framework does after every edit. */
    fun sync() = logic.onSelectionChanged(editor.selStart, editor.selEnd, editor.candidatesEnd)

    /**
     * The user moves the cursor (tap or selection). The service reports this through
     * onCursorMovedExternally() for every selection update that is not an echo of our own edits.
     */
    fun userMove(start: Int, end: Int = start): Harness {
        editor.select(start, end)
        logic.onCursorMovedExternally()
        sync()
        return this
    }

    fun type(s: String): Harness {
        for (ch in s) {
            now += 150
            when (ch) {
                '\b' -> logic.onBackspace()
                '\n' -> logic.onEnter()
                else -> logic.onChar(ch.toString())
            }
            sync()
        }
        return this
    }

    fun key(type: KeyType): Harness { now += 150; logic.onKey(Key(type)); sync(); return this }
    fun shift(): Harness = key(KeyType.SHIFT)
    val text: String get() = editor.toString()
}
