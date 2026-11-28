# KeyBoard

Offline, privacy-first Android keyboard (IME) by **PatronHubDevs IT Services**.
Package `com.patronhubdevs.keyboard` · Kotlin · Jetpack Compose + Material 3 (settings) · MVVM · minSdk 26.

## Features
- Full QWERTY with shift, caps lock (double-tap shift), auto-capitalisation, backspace with repeat and word-delete on long hold.
- Symbols (`?123`), secondary symbols (`=\<`), optional number row, numeric and phone pads chosen from the field type.
- Long-press alternates: digits on the top row, accents, `ñ`, punctuation, currency (₱ first).
- **PatronHubDevs Offline Language Engine** (`docs/LANGUAGE_ENGINE.md`): built-in English (~131k words) and Filipino (~16.7k words + affix analysis) dictionaries; modes English / Filipino / English + Filipino (Taglish); keyboard-aware auto-correction with undo; next-word suggestions; all on the device.
- Personal dictionary, text shortcuts, words learned locally from typing.
- Emoji picker with recents; clipboard panel that reads the clipboard only when opened.
- Space-bar drag moves the cursor; long-press space opens the keyboard switcher.
- Light / dark / system theme, keyboard height 80–130 %, key borders, key shape.
- Editor awareness: password, e-mail, URL, number, phone, date, multi-line, search/go/send/next/done actions, “no suggestions” and incognito (`IME_FLAG_NO_PERSONALIZED_LEARNING`) fields.

## Build
Requirements: Android Studio Ladybug or newer (or JDK 17 + Android SDK 35), internet access for the first Gradle sync.

```powershell
.\gradlew.bat testDebugUnitTest     # unit tests
.\gradlew.bat assembleDebug         # app\build\outputs\apk\debug\app-debug.apk
.\gradlew.bat assembleRelease       # needs keystore.properties to be signed
```
`gradlew`, `gradlew.bat` and `gradle/wrapper/gradle-wrapper.jar` are the stock Gradle 8.9 wrapper files.
If you already have an Android project with its own version catalog, keep your versions; this
project needs AGP ≥ 8.6 (compileSdk 35), Kotlin 2.x with the Compose compiler plugin.

### Build hardening (run once, on a connected machine)
```powershell
powershell -ExecutionPolicy Bypass -File tools\harden-gradle.ps1
```
Pins the Gradle distribution checksum, regenerates the wrapper from Gradle itself and writes
`gradle/verification-metadata.xml`. Review the diff before committing.

Every `assemble<Variant>` and `check` also runs `check<Variant>ManifestPermissions`, which fails if
the merged manifest gains an unexpected permission. CI: `.github/workflows/android.yml`.

### Versioning
- `version.properties` is the only place the version is set (`versionName`, `versionCode`).
  Settings › About shows it as “Version 1.1.0 (build 2)”, with that version's What's New.
- Each version needs an entry in `CHANGELOG.md` and `ui/ReleaseNotes.kt`; `VersioningTest` fails if one is missing.
- `tools\package-source.ps1` builds `dist\PatronHubDevsKeyboard-v<version>-build<code>.zip` (+ `.sha256`) from the last commit.

### Release signing
Create `keystore.properties` in the project root (it is git-ignored):
```
storeFile=release.jks
storePassword=…
keyAlias=…
keyPassword=…
```
Without it `assembleRelease` produces an unsigned, minified APK.

Official releases also get an integrity manifest: see `docs/RELEASE_INTEGRITY.md` and `tools/release/`.

## Install and enable
1. `adb install -r app/build/outputs/apk/debug/app-debug.apk` (or copy the APK to the phone and open it).
2. Open **KeyBoard** from the launcher.
3. Tap **Enable keyboard** → switch on *KeyBoard* → accept Android's standard warning.
4. Tap **Select keyboard** and choose it. Use the “Try the keyboard here” field.

On Xiaomi / MIUI / HyperOS the path is also *Settings › Additional settings › Languages & input › Manage keyboards*.

## Project layout
See `docs/ARCHITECTURE.md`. Privacy: `docs/PRIVACY.md`. Tests: `docs/TEST_REPORT.md`. Limits: `docs/KNOWN_LIMITATIONS.md`.

## Language data
`tools/language/` rebuilds the dictionary assets from pinned inputs:
```sh
tools/language/fetch_inputs.sh      # Debian/Ubuntu or WSL: downloads and verifies the inputs
python3 tools/language/build_language_assets.py
```
Sources, licences and coverage: `tools/language/SOURCES.md`.

## Licences
App code © PatronHubDevs IT Services. Language assets in `app/src/main/assets/dict` are separate data files under their sources' terms:
`en.phlex` SCOWL licence + CC BY-SA 4.0 (FrequencyWords ranking); `fil.phlex` **GPL-2.0-or-later** (tl-wordlist; source in `third_party/tl-wordlist`) + CC BY-SA 4.0;
`en.bigrams`/`fil.bigrams` CC BY-SA 4.0 (Universal Dependencies). See Settings › About › Open-source licenses.
