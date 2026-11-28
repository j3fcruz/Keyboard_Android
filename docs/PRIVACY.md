# Privacy

- **Permissions.** The app's own manifest requests none (no INTERNET) and the IME service is protected by `BIND_INPUT_METHOD`. Libraries can add entries when manifests are merged: the build task `check<Variant>ManifestPermissions` writes the merged list to `app/build/reports/permissions/` and fails the build if anything other than AndroidX's app-private `…DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` appears.
- **No networking code in the app**, and no ads, analytics, crash reporting, telemetry or cloud sync libraries. Without the INTERNET permission no code in the process can open sockets.
- **Language data is bundled.** Dictionaries and next-word tables are read-only assets in the APK; nothing is downloaded.
- **Learned word pairs** (`learned_bigrams.txt` in the no-backup folder) count which word you type after which, for next-word suggestions. Same rules as learned words: never from sensitive fields, cleared by "Delete learned words".
- **Typed text is not stored.** The only typing-derived data is the learned-words list: words not in the built-in dictionaries, kept with a use count in `noBackupFilesDir/learned_words.txt`. Never collected from password, e-mail, URL, number, “no suggestions” or incognito fields, or when *Learn new words* is off. Can be deleted in Settings › Privacy.
- **Passwords** are never composed, suggested on, corrected or learned.
- **Clipboard** is read only while the clipboard panel is open after a user tap. Kept clips are in memory only. Clips flagged sensitive (`ClipDescription.EXTRA_IS_SENSITIVE`) are masked.
- **Local storage** (DataStore settings, personal dictionary, shortcuts, learned words, recent emoji) is app-private; `allowBackup=false` and data-extraction rules exclude everything from cloud backup and device transfer.
- **Direct boot**: not direct-boot aware, so it never runs before the first unlock (Android uses the system keyboard then).
