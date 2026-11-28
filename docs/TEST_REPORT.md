# Test report — PatronHubDevs Keyboard

## 1.5.0 (build 8) — Release integrity (2026-11-26)

Environment: Linux container, no Android SDK, no signing key. **Gradle (test/lint/assemble) has not been run on 1.5.0.**

| Check | Result |
| --- | --- |
| `tools/release` Python tests (19), synthetic v2/v3-signed APKs: certificate parsing, manifest generation, unsigned APK refused, modified APK -> HASH MISMATCH, APK signed by another certificate -> SIGNATURE MISMATCH, missing manifest, invalid APK, exit codes | Passed |
| `ReleaseIntegrityTest` (8, JUnit 4 on the JVM): manifest parsing, mismatch/split/wrong-release logic | Passed |
| Kotlin parser reads a manifest produced by the Python tool | Passed |
| Not verified: a real apksigner-signed APK; apksigner cross-check path; `InstalledIdentityReader`, About UI, copy buttons and manifest import on a device; `make-release.ps1`; lint | Not run |

The test APKs are built to the published signing-block layout with a throwaway key; they are not produced by apksigner and would not install.

## 1.4.0 (build 6) — Category terms and barangay words (2026-11-26)

Environment as below (JVM, no Android SDK in my container). Real engine, 1.3.1 vs 1.4.0 lexicon: autocorrect differences on 2,500 simulated English typos 0, on 540 Filipino typos 0; ported assertions passed; suggest median ~1.0 ms; asset total ~580 KB. Gradle test/lint/assemble was run by the owner on 1.3.1 (all passed); **1.4.0 has not been through Gradle yet**.

## 1.3.0 (build 4) — Dictionary import/export, bundled Filipino words (2026-11-25)

Environment: Linux container, OpenJDK 21, Gradle-bundled Kotlin 2.0.21 compiler. No Android SDK, so **`./gradlew test lint assembleDebug` has not been run** and Compose/Android code is uncompiled here.

| Check | Result |
| --- | --- |
| Pure-Kotlin logic (ListTransfer, PersonalDictionary) compiled and tested on the JVM | Passed |
| Real engine, old vs new `fil.phlex`: autocorrect differences on 2,500 simulated English typos / 540 Filipino typos | 0 / 0 |
| Ported LanguageEngineTest assertions (English/Filipino typos, names, blocked words, personal words) | Passed |
| Dictionary load (cold JVM) / suggest median, 20k personal + built-in | ~280 ms / ~1.2 ms (0.26 ms lookup) |
| Assets total | ~575 KB (< 1 MB) |
| Not verified | Device timing, UI behaviour, lint, JUnit run of the new `bundledFilipinoWords…` test |

## 1.2.0 (build 3) — Offline Language Engine (2026-11-18)

Environment: Ubuntu 24.04 container, OpenJDK 21, Kotlin 2.0.21 compiler, android.jar API 34 stub, minimal JUnit-compatible runner. Google Maven unreachable, so no Gradle build.

| Check | Result |
| --- | --- |
| JVM tests, 11 classes | **PASS 120/120** |
| LanguageEngineTest against the shipped dictionaries (22 tests: EN/FIL validation, EN/FIL typos, case, names, accents, acronyms, blocked words, Taglish sentences, EN→FIL→EN switching, personal dictionary, prediction, learned pairs, password and incognito fields, offline-by-construction, load time, asset size, latency) | **PASS** |
| Android compile of all non-AndroidX sources | **PASS** exit 0 |
| Language assets rebuilt from pinned inputs | **PASS**, byte-identical; tampered input rejected |
| Dictionary load (JVM) | 274 ms cold, 88–121 ms warm; ~3.5 MB retained heap for 148,029 words |
| `suggest()` latency (JVM, desktop) | 0.01–2.3 ms per keystroke |
| Compose UI, DataStore repository, SettingsRepositoryTest, Gradle, lint, APK | **BLOCKED** (no Google Maven) |
| Device, emulator, TalkBack, on-device latency | **NOT DONE** |

---


## Phase 2 run (2026-11-17, branch phase2-hardening)

| Check | Result |
| --- | --- |
| JVM tests (9 classes, discovered automatically) | **PASS** 104/104 |
| Android compile of all non-AndroidX sources (android.jar 34 + coroutines) | **PASS** exit 0 |
| Dictionary rebuild from pinned inputs | **PASS** byte-identical SHA-256 |
| SettingsRepositoryTest, Compose/DataStore compile, Gradle, lint, assembleDebug, merged-manifest check | **BLOCKED** (no Gradle repositories in sandbox) |
| Device/emulator, TalkBack | **NOT DONE** |

Phase 1 results follow unchanged.

---

Date: 2026-11-17. Environment: Linux sandbox, OpenJDK 21, Kotlin 2.0.21 compiler. **No Android SDK, Gradle repositories (google(), mavenCentral()) or emulator were reachable**, so the verification below is partial.

| Check | Result |
|---|---|
| Unit tests for engine, layouts, editor rules, suggestions, selection tracking (88 tests, run with kotlinc + a minimal JUnit-compatible runner against the real source files) | **PASS** 88/88 |
| Compile of every non-AndroidX source (IME service, views, panels, data, engine) against `android.jar` API 34 + kotlinx-coroutines | **PASS** (0 errors, 0 warnings) |
| Compose UI, ViewModel and DataStore repository compile | **BLOCKED** — AndroidX artifacts not downloadable here |
| `SettingsRepositoryTest` (settings persistence via DataStore) | **BLOCKED** — written, not run; runs with `gradlew testDebugUnitTest` |
| `./gradlew assembleDebug` / `assembleRelease` | **BLOCKED** — not run |
| APK install, enabling the IME, typing on device/emulator | **NOT DONE** |

## Coverage of the requested areas
- Character insertion, cursor insertion, selection replacement, rapid typing without duplication — `InputLogicTest`
- Backspace (composing, committed, selection, emoji ZWJ/flag sequences, empty field key event, whole-word) — `InputLogicTest`
- Shift, double-tap caps lock, slow second tap, auto-caps (sentences, words, characters, newline, dismiss, setting off) — `InputLogicTest`
- Symbols / secondary symbols / return to letters — `InputLogicTest`, `LayoutFactoryTest`
- Emoji and pasted text insertion — `InputLogicTest`
- Enter: editor action, multi-line newline, key event — `InputLogicTest`, `EditorProfileTest`
- Editor input types incl. all password variations, e-mail, URL, number, phone, date, no-suggestions, incognito, raw (`TYPE_NULL`) — `EditorProfileTest`, `InputLogicTest`
- Suggestions, auto-correction (15 real typos on the shipped dictionaries), case preservation, valid words untouched, undo, contractions, blocked words, Filipino/Taglish, performance (< 25 ms per lookup) — `SuggestionEngineTest`, `InputLogicTest`
- Shortcuts, personal dictionary, learning on/off, persistence of learned words — `InputLogicTest`, `SuggestionEngineTest`
- Settings persistence — `SettingsRepositoryTest` (not yet executed, see above)
- Lifecycle: finish/restart input, switching fields with different rules, orientation-style restart, cursor moved by the user, late selection updates — `InputLogicTest`, `SelectionTrackerTest`

## To complete verification on your machine
```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
adb install -r app\build\outputs\apk\debug\app-debug.apk
```
Then enable the keyboard and try: plain text, a password field, an e-mail field, a number field, a search box, a chat app (multi-line + send), rotate while typing, open emoji and clipboard, change theme and height in Settings while the keyboard is open.

## Raw output of the executed run
```
PASS InputLogicTest.autoCapCanBeDismissedWithShift
PASS InputLogicTest.autoCapOffSettingIsRespected
PASS InputLogicTest.autoCapitalisesAfterNewline
PASS InputLogicTest.autoCapitalisesSentences
PASS InputLogicTest.autoCorrectKeepsCapitalisation
PASS InputLogicTest.autoCorrectOffSettingIsRespected
PASS InputLogicTest.autoCorrectsOnPunctuationAndEnter
PASS InputLogicTest.autoCorrectsOnSpace
PASS InputLogicTest.backspaceDeletesCommittedText
PASS InputLogicTest.backspaceDeletesSelection
PASS InputLogicTest.backspaceDeletesWholeEmojiSequences
PASS InputLogicTest.backspaceOnEmptyFieldSendsDeleteKey
PASS InputLogicTest.backspaceRemovesComposingCharacters
PASS InputLogicTest.backspaceUndoesAutoCorrectionAndLearnsWord
PASS InputLogicTest.blockedWordsAreAcceptedButNeverSuggested
PASS InputLogicTest.capWordsAndCapCharactersModes
PASS InputLogicTest.contractionsAndPronounI
PASS InputLogicTest.cursorMoveFinishesComposingWithoutLosingText
PASS InputLogicTest.digitsInsideAWordStayInTheWord
PASS InputLogicTest.doubleSpaceInsertsPeriod
PASS InputLogicTest.doubleTapShiftLocksCaps
PASS InputLogicTest.emojiInsertionCommitsPendingWordUncorrected
PASS InputLogicTest.enterInsertsNewlineInMultilineField
PASS InputLogicTest.enterPerformsEditorAction
PASS InputLogicTest.enterSendsKeyEventWhenNoActionAndSingleLine
PASS InputLogicTest.filipinoWordsAreValidInFilipinoMode
PASS InputLogicTest.incognitoFieldSuggestsButDoesNotLearn
PASS InputLogicTest.insertsAtCursorInMiddleOfText
PASS InputLogicTest.learningOffSettingIsRespected
PASS InputLogicTest.midWordTypingIsNeverCorrected
PASS InputLogicTest.modeAndShiftResetOnNewField
PASS InputLogicTest.noSuggestionsFlagAndEmailAndUrlTypeDirectly
PASS InputLogicTest.numericFieldTypesDigitsDirectly
PASS InputLogicTest.passwordFieldHasNoComposingSuggestionsCorrectionOrLearning
PASS InputLogicTest.pastedTextIsInsertedVerbatim
PASS InputLogicTest.personalDictionaryWordsAreValidAndSuggested
PASS InputLogicTest.pickingSuggestionCommitsWordAndSpace
PASS InputLogicTest.rapidTypingProducesNoDuplicates
PASS InputLogicTest.recapturesWordAfterDeletingSpace
PASS InputLogicTest.repeatedUnknownWordIsLearnedAndNoLongerCorrected
PASS InputLogicTest.restartingInputDropsStateAndDoesNotDuplicate
PASS InputLogicTest.secondarySymbolsAndBackToLetters
PASS InputLogicTest.shiftCapitalisesOneLetter
PASS InputLogicTest.slowSecondShiftTapTurnsShiftOff
PASS InputLogicTest.spaceAfterPickedSuggestionIsNotDoubled
PASS InputLogicTest.suggestionsAppearWhileTyping
PASS InputLogicTest.suggestionsOffHidesStripButStillCorrects
PASS InputLogicTest.switchingBetweenFieldsKeepsEachFieldsRules
PASS InputLogicTest.symbolModeSwitchesAndReturnsAfterSpace
PASS InputLogicTest.textShortcutExpandsAndCanBeUndone
PASS InputLogicTest.typesCharactersInOrder
PASS InputLogicTest.typingReplacesSelection
PASS InputLogicTest.validWordsAreNotCorrected
PASS InputLogicTest.wordBackspaceRemovesWholeWord
PASS InputLogicTest.wordIsComposedUntilSeparator
PASS EditorProfileTest.allPasswordVariationsAreSensitive
PASS EditorProfileTest.capsModes
PASS EditorProfileTest.emailAndUrlVariants
PASS EditorProfileTest.enterActions
PASS EditorProfileTest.multilineNoSuggestionsIncognitoAndNull
PASS EditorProfileTest.numberPhoneAndDateFields
PASS EditorProfileTest.plainTextAllowsEverything
PASS LayoutFactoryTest.emailAndUrlBottomRows
PASS LayoutFactoryTest.everyRowHasTheSameTotalWidth
PASS LayoutFactoryTest.filipinoEnyeIsAvailableOnN
PASS LayoutFactoryTest.languageKeyOnlyWhenRequested
PASS LayoutFactoryTest.lettersLayoutIsCompleteQwerty
PASS LayoutFactoryTest.noDuplicateCharacterKeysWithinALayout
PASS LayoutFactoryTest.numberRowIsOptionalAndReplacesHints
PASS LayoutFactoryTest.numericAndPhonePads
PASS LayoutFactoryTest.symbolLayoutsLinkToEachOther
PASS SuggestionEngineTest.bundledDictionariesLoad
PASS SuggestionEngineTest.clipboardHistoryIsBoundedAndDeduplicated
PASS SuggestionEngineTest.completesPrefixes
PASS SuggestionEngineTest.correctsCommonTypos
PASS SuggestionEngineTest.editDistanceWeights
PASS SuggestionEngineTest.filipinoModeKnowsFilipinoAndEnglish
PASS SuggestionEngineTest.learnedWordsPersistAcrossSerialisation
PASS SuggestionEngineTest.leavesValidWordsAlone
PASS SuggestionEngineTest.neverSuggestsBlockedWords
PASS SuggestionEngineTest.preservesCase
PASS SuggestionEngineTest.settingsValidationAndLanguageCycling
PASS SuggestionEngineTest.shortcutCodecRoundTrips
PASS SuggestionEngineTest.stripSlotsPutTheCommitCandidateInTheCentre
PASS SuggestionEngineTest.suggestIsFastEnoughForTyping
PASS SelectionTrackerTest.followsOwnEdits
PASS SelectionTrackerTest.lateEchoesDuringTypingAreRecognised
PASS SelectionTrackerTest.userCursorMovesAreNotBelated
TOTAL pass=88 fail=0
```
