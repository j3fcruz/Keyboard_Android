# Changelog — PatronHubDevs Keyboard

Newest first. Version numbers match `version.properties` and Settings › About.

## 1.5.0 (build 8) — 2026-11-26

- Release integrity: Settings › About now has a *PatronHubDevs Release Integrity* section with this installation's APK SHA-256 and signing-certificate SHA-256 (computed on the device), copy buttons, release information and verification instructions. Importing the official release manifest gives a real comparison result; until then the status honestly says "Not checked".
- New `tools/release/`: `apk_integrity.py` writes a machine-readable release manifest and report from the final signed APK and verifies any APK against a trusted manifest; `make-release.ps1` runs the whole release. See `docs/RELEASE_INTEGRITY.md`.
- No change to the package ID, signing configuration or permissions.

## 1.4.1 (build 7) — 2026-11-26

- Build security: `distributionSha256Sum` is now pinned in `gradle/wrapper/gradle-wrapper.properties` for gradle-8.9-bin.zip (value from gradle.org/release-checksums). Gradle, plugin and dependency versions, and the wrapper JAR, are unchanged (the JAR's SHA-256 matches the published Gradle 8.9 wrapper JAR value).

## 1.4.0 (build 6) — 2026-11-26

- Built-in Filipino dictionary extended to about 47,700 words with hand-written everyday terms by category: Taglish and texting (charot, nakakakilig, sana-all), government and ID terms (PhilHealth, Pag-IBIG, cedula), Filipino food and brands, transport and commuting, money and e-wallets (GCash, padala, sahod), family and kinship, school and work, faith and traditions, region and language names, plus about 1,600 common barangay name words (Poblacion, Bagumbayan …). As before, these are accepted as correctly spelled and offered as completions, never used as auto-correction targets, and short ones close to common English words are left out (0 differences in 2,500 simulated English typos).

## 1.3.1 (build 5) — 2026-11-25

- Fixed: build failed lint (`ProduceStateDoesNotAssignValue`) on the Dictionary screen. The sorted word list is now produced with a `LaunchedEffect` off the main thread; behaviour is unchanged.

## 1.3.0 (build 4) — 2026-11-25

- Personal dictionary: import from .txt or .csv and export to .txt or .csv. Duplicates are skipped whatever the capitalisation, and adding a word by hand follows the same rule.
- Text shortcuts: import and export as CSV (`shortcut,expands_to`). New shortcuts are added; for ones that already exist with a different expansion you choose to keep yours or replace them. Files go through Android's file picker, so the app still needs no permissions.
- Large personal dictionaries stay fast: indexed lookup and correction on the typing path (index built off the main thread), a lazy Dictionary screen with search and "Remove all", and import/export parsing off the main thread.
- Built-in Filipino dictionary grown from about 16,700 to about 46,500 words, available as soon as the app is installed: Pinoy Dictionary headwords (pagsulat, pagbili, katedral, arkitektura …), Philippine province, city/municipality and region names (PSGC), and common surnames, given names, brands, food and slang. The new words are accepted as correctly spelled and offered as completions, but are never auto-correction targets, and words one slip away from a common English word were left out, so English typing is not affected (0 differences in 2,500 simulated English typos). Importing your own CSV into the Personal dictionary works as before and sits on top of the built-in words.\n- New launcher icon: vector adaptive icon (gradient background, keyboard foreground), Android 13+ themed monochrome layer, dedicated round icon. Source SVG and 512 px Play Store icon in `docs/branding/`.

## 1.2.0 (build 3) — 2026-11-18

- New PatronHubDevs Offline Language Engine: built-in English (about 131,000 words) and Filipino (about 16,700 words) dictionaries, no downloads.
- Three language modes: English, Filipino, and English + Filipino (automatic, Taglish). The globe key cycles them; existing settings carry over.
- Filipino affixed forms are recognised (for example nagluluto, kumakain, magandang).
- Smarter auto-correction: keyboard-aware typo costs, word frequency, the previous word; never corrects valid English or Filipino words, names in mid-sentence, acronyms or accented spellings.
- Next-word suggestions after each word, learned from your own typing on the device (never in password or private fields). Can be turned off.
- About shows the language engine and dictionary versions; licences list every dataset.

## 1.1.0 (build 2) — 2026-11-17

- Keyboard now sits at the bottom of the screen; it no longer fills the whole screen with the keys at the top.
- TalkBack support: every key, suggestion and toolbar button is announced; lift-to-type.
- Fixed: undoing a correction, the space after a picked suggestion and the double-space period no longer act at a different place after you move the cursor.
- Long-press accents on the top row now select the accent under your finger.
- Faster word end (one fewer dictionary lookup); emoji history saved in the background.
- Clipboard panel shows a preview of very long clips (paste still inserts everything).
- Build: merged-manifest permission check, CI workflow, Gradle hardening script, pinned dictionary sources.

## 1.0.0 (build 1) — 2026-11-17

- First release: QWERTY keyboard with symbols, emoji, number and phone pads.
- Offline suggestions and auto-correction for English and Filipino.
- Personal dictionary, text shortcuts and an explicit clipboard panel.
- Light, dark and system themes; adjustable height and key style.
