# Release integrity (PatronHubDevs Release Integrity Standard)

Goal: anyone can check that an APK is the file PatronHubDevs released, signed by the PatronHubDevs
certificate. This works only if the reference values reach the checker **by a different route than
the APK**. An APK that shows its own SHA-256 proves nothing: a modified APK would show a modified value.

## What exists

| Piece | Where | Purpose |
|---|---|---|
| Manifest generator | `tools/release/apk_integrity.py manifest` | Hashes the final **signed** APK and writes `keyboard-<version>-<code>.manifest.json` and a `.release-report.txt`. Refuses unsigned APKs. |
| Verifier | `tools/release/apk_integrity.py verify` | Compares an APK with a trusted manifest. Exit codes: 0 verified, 2 hash mismatch, 3 signature mismatch, 4 manifest missing, 5 invalid APK. |
| Release script | `tools/release/make-release.ps1` | `assembleRelease` + manifest + self-check. |
| About screen | Settings › About › *PatronHubDevs Release Integrity* | Shows this installation's APK SHA-256 and signing-certificate SHA-256 (computed on the device), copy buttons, release information, and an import for the manifest, which produces a real match/mismatch result. |

## Making an official release

1. Put `keystore.properties` in the project root (git-ignored). Never commit keys or passwords.
2. `.\tools\release\make-release.ps1` (or `.\gradlew.bat assembleRelease`, then `python tools\release\apk_integrity.py manifest --apk <signed apk> --out release`).
3. Publish the manifest on the official PatronHubDevs release page (HTTPS), **separately** from where the APK is downloaded, and keep a copy with the version tag. Record the manifest's own SHA-256 from the report.

The checksum is always taken from the final signed APK. It cannot be embedded in that APK (signing changes the bytes), and the app does not try.

## Verifying (user)

On a computer: `python apk_integrity.py verify --apk KeyBoard.apk --manifest keyboard-1.4.1-7.manifest.json`.
Expected first line: `VERIFIED — HASH AND SIGNATURE MATCH`. If `apksigner` (Android SDK build-tools) is installed it is used too,
which cryptographically validates the signature; otherwise the report says so and the certificate is read from the signing block only.
Optionally pin the publisher certificate you trust from an earlier release: `--expected-cert <sha256>`.

On the phone: About › Import release manifest. Status values: *Not checked*, *Matches manifest*, *Hash mismatch*,
*Signature mismatch*, *Manifest is for a different app or version*, *Manifest unreadable*, *Cannot compare: installed as split APKs*.

## Limits (be aware)

- The in-app comparison is only as trustworthy as the manifest you give it, and as the device: a compromised device could lie to any app.
- It compares the installed **base APK file**. Installs through a store that re-signs or splits the app will legitimately differ; use the
  store's own channel for those.
- Debug builds are signed with a debug key and never match an official manifest (the About screen says "Debug build").
- Certificate rotation: a release signed with a new certificate needs a new manifest; the old pinned certificate will report a mismatch.
- The manifest is not itself signed. Protect it by publishing over HTTPS from the official site and keeping it in the tagged release.
