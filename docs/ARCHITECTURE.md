# Architecture

```
ime/          InputMethodService, editor integration, keyboard engine
  PatronKeyboardService   lifecycle, view wiring, settings → engine
  InputLogic              all text behaviour (pure Kotlin, unit-tested)
  EditorProfile           EditorInfo → rules for the field (pure, unit-tested)
  EditorBridge / InputConnectionBridge   the only place that touches InputConnection
  SelectionTracker        filters late onUpdateSelection echoes during fast typing
  TopBarView, Feedback    suggestion strip / toolbar, haptics and sound
keyboard/     key model, layouts (LayoutFactory), KeyboardView (single canvas view), PreviewOverlay, icons
suggestions/  Dictionary, keyboard-aware EditDistance, SuggestionEngine, LearnedWords
languages/    Language (English, Filipino)
clipboard/    ClipboardHistory (memory only), ClipboardPanel
emoji/        EmojiData, EmojiPanel
settings/     KeyboardSettings model, SettingsStore interface, ShortcutCodec
data/         SettingsRepository (DataStore), TextFileStore, RecentEmoji, DictionaryLoader
ui/           Compose settings screens + SettingsViewModel (MVVM)
theme/        KeyboardPalette (IME views), PatronTheme (Compose Material 3)
KeyboardApp   process-wide objects shared by the IME and settings
```

## Key decisions
- **Engine separated from Android.** `InputLogic` talks to an `EditorBridge`; tests drive it with an in-memory editor, the service with `InputConnection`. Layouts, editor rules and suggestions are also pure Kotlin.
- **Composing text.** The current word is composing text, so it can be suggested on and corrected at a separator. In fields where learning or correction is inappropriate characters are committed directly.
- **Correction is conservative.** Short words need a very common target; mid-word edits are never corrected; backspace immediately after a correction restores the typed word and teaches it.
- **One canvas view for keys.** Faster startup and lower memory than a view per key. Compose is used for Settings, not the key surface, to keep the IME light.
- **Settings via DataStore**, observed as a Flow by the service; edits from Settings apply live.
- **Orientation/config changes.** The service rebuilds views but keeps `InputLogic`, so typing state is not lost; `onStartInputView(restarting)` re-applies layout and theme.
- **No full-screen extract mode** in landscape.
