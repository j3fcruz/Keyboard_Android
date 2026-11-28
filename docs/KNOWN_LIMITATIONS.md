# Known limitations (v1.5.0)

- **Not yet built with Gradle or run on a device/emulator.** See TEST_REPORT.md for exactly what was verified.
- TalkBack support (virtual key nodes, lift-to-type, spoken labels) is implemented but has not been tried with a screen reader. Emoji and clipboard panels use standard views.
- Learned words, personal dictionary and shortcuts are stored unencrypted in app-private storage (encryption deferred: it changes the on-disk format and needs approval).
- No gesture (swipe) typing, voice input, GIFs/stickers or emoji search.
- Prediction knows only the previous word (bigrams); it is not a language model. Filipino next-word data is tiny (140 contexts from a 256-sentence corpus), so Filipino predictions come mostly from word pairs learned on the device.
- Filipino vocabulary is ~47,700 forms (tl-wordlist plus bundled Pinoy Dictionary headwords, places, names, category terms and barangay words). Less common words outside the list are accepted only if the affix analyser finds a known root, otherwise they are left alone (never auto-corrected to English when they look Filipino) but are not suggested. Bundled rare words are valid and completable but never auto-correction targets.
- `fil.phlex` is GPL-2.0-or-later data (tl-wordlist). It is shipped as a separate file with its source; confirm this suits your distribution plans.
- Suggestion latency was measured on a desktop JVM only (≤ 2.3 ms per keystroke); it runs on the keyboard thread and must be profiled on a low-end phone.
- Both languages use the same QWERTY layout; `ñ` is a long-press on N.
- Vibration uses Android's keyboard haptic and follows the system touch-feedback setting; on some devices (MIUI/HyperOS) it may be weak or absent if system haptics are off.
- Emoji the system font cannot draw are hidden; skin-tone selection is not offered.
- Clipboard history is cleared when Android stops the keyboard process (by design: memory only).
- Space-bar cursor drag sends arrow-key events; a few apps handle those poorly.
- No physical-keyboard integration beyond Android defaults; no split/floating/one-handed modes.
