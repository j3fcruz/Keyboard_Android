# PatronHubDevs Offline Language Engine (1.0)

Package `com.patronhubdevs.keyboard.language`. Pure Kotlin (no Android types), unit-tested on the JVM.

| Module | Role |
| --- | --- |
| `Lexicon` | Compact sorted word store read from `.phlex` assets; prefix ranges; implicit trie walk |
| `EnglishDictionary` | English lexicon + possessive rule |
| `FilipinoDictionary` | Filipino lexicon + conservative affix analyser (prefixes, -um-/-in- infixes, reduplication, -an/-in/-han/-hin, linker -ng/-g, 't/'y clitics, hyphenated forms) |
| `PersonalDictionary` | User words (case kept, protected, suggested, correction targets) and text shortcuts |
| `WordValidator` | Is a word already correct? Any source counts, in any mode |
| `SpellCorrectionEngine` | Bounded weighted edit-distance search over the lexicon (`TypoModel` costs) |
| `WordSuggestionEngine` | Ranking, the three-slot strip, the auto-correction decision |
| `NextWordPredictor` | Bundled bigram tables + learned word pairs (`LearnedBigrams`) |
| `LanguageDetector` | Recent-language lean; adjusts ranking weights only |
| `VocabularyManager` | Loads assets, owns the modules, implements the keyboard's `WordSource` |

## Data structure choice
Evaluated: a `HashSet<String>` (simple, ~10+ MB for 130k words, no prefix search), a node trie
(fast but tens of MB of objects on the JVM), an FST (smallest, but complex to build and decode
without a library), and a **sorted packed byte array**. The packed array was chosen: keys are
ISO-8859-1 bytes back to back with an offset table, so 148,029 words take about **3.5 MB of heap**
(JVM measurement, including bigram tables and the short-prefix index). Sorting makes every
prefix a contiguous range, so the same array serves as an implicit trie for the corrector.
On disk the lists are front-coded and gzip-compressed: **477 KB** for all four assets.

## Performance (JVM, desktop; device numbers still to be measured)
- Load all assets: about 270 ms cold, 90–120 ms warm. Runs on a background coroutine at
  keyboard start; until it finishes the keyboard types normally without suggestions.
- `suggest()`: 0.01–2.3 ms per keystroke (worst: 20-letter typo). The corrector only follows
  first letters that are the typed letter, a neighbouring key, its accent-free form or the
  second letter (swap); one- and two-letter prefixes use a precomputed list of the 4,000 most
  frequent words.
- Suggestions run on the keyboard's main thread because auto-correction must be decided
  synchronously when space is pressed; the result for the last keystroke is reused at commit.

## Correction policy
Typo costs: neighbouring key 0.6, swap 0.6, missing/extra doubled letter 0.3, missing apostrophe or
hyphen 0.3, accent difference 0.2, anything else 1.0. Auto-correct only when the typed word is valid
nowhere and the best candidate is within the length-based limit (0.6 for 3 letters up to 1.8 for
7+), is common enough for short words, is not rare/informal-only, and none of these apply:
capitalised mid-sentence (name), accented letters typed on purpose, all-caps word with more than one
slip (acronym), or Filipino context with an English candidate that is distant or a word that looks
Filipino. Backspace right after a correction restores the typed word and teaches it.

## Language modes
English (English only), Filipino (Filipino first, English kept at 0.7 weight for Taglish),
Automatic (both at full weight, shifted by up to 35 % toward the language of recent words).
Validation always uses both dictionaries; Filipino affix analysis is off in English mode.
