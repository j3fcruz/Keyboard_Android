package com.patronhubdevs.keyboard.ui

import android.content.Intent
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.patronhubdevs.keyboard.language.LanguageMode
import com.patronhubdevs.keyboard.settings.KeyShape
import com.patronhubdevs.keyboard.settings.KeyboardSettings
import com.patronhubdevs.keyboard.settings.ShortcutList
import com.patronhubdevs.keyboard.settings.ThemeMode
import com.patronhubdevs.keyboard.settings.WordList
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import java.util.Locale

@Composable
private fun ScrollColumn(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) { content() }
}

@Composable
private fun Body(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
}

// ---- Home ---------------------------------------------------------------------------

@Composable
fun HomeScreen(go: (Screen) -> Unit) {
    val context = LocalContext.current
    var state by remember { mutableStateOf(SetupState.read(context)) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) state = SetupState.read(context) }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    var tryText by remember { mutableStateOf("") }

    ScrollColumn {
        if (!state.enabled || !state.selected) {
            Card(Modifier.fillMaxWidth().padding(16.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Set up your keyboard", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "1. Enable KeyBoard in Android settings. Android shows a standard warning " +
                            "that any keyboard can collect what you type; this keyboard keeps everything on your " +
                            "device and has no internet access.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(
                        onClick = { context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
                        enabled = !state.enabled,
                    ) { Text(if (state.enabled) "Enabled ✓" else "Enable keyboard") }
                    Text("2. Choose it as your current keyboard.", style = MaterialTheme.typography.bodyMedium)
                    Button(
                        onClick = { context.getSystemService(InputMethodManager::class.java)?.showInputMethodPicker() },
                        enabled = state.enabled && !state.selected,
                    ) { Text(if (state.selected) "Selected ✓" else "Select keyboard") }
                }
            }
        }
        OutlinedTextField(
            value = tryText,
            onValueChange = { tryText = it },
            label = { Text("Try the keyboard here") },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        )
        NavRow("Preferences", "Typing, correction, sound and vibration") { go(Screen.PREFERENCES) }
        NavRow("Languages", "English, Filipino, Taglish") { go(Screen.LANGUAGES) }
        NavRow("Appearance", "Theme, height, key style") { go(Screen.APPEARANCE) }
        NavRow("Personal dictionary") { go(Screen.DICTIONARY) }
        NavRow("Text shortcuts") { go(Screen.SHORTCUTS) }
        NavRow("Privacy", "Offline. Learned words and local data") { go(Screen.PRIVACY) }
        NavRow("About") { go(Screen.ABOUT) }
    }
}

// ---- Preferences --------------------------------------------------------------------

@Composable
fun PreferencesScreen(s: KeyboardSettings, vm: SettingsViewModel, go: (Screen) -> Unit) = ScrollColumn {
    SectionHeader("Keys")
    SwitchRow("Number row", "Always show 1–0 above the letters", s.numberRow) { v -> vm.update { it.copy(numberRow = v) } }
    SwitchRow("Pop-up on key press", null, s.keyPopup) { v -> vm.update { it.copy(keyPopup = v) } }
    SwitchRow("Long-press hints", "Show digits on the top row keys", s.keyHints) { v -> vm.update { it.copy(keyHints = v) } }
    SwitchRow("Sound on key press", null, s.sound) { v -> vm.update { it.copy(sound = v) } }
    SwitchRow("Vibrate on key press", "Uses the system touch-feedback setting", s.haptic) { v -> vm.update { it.copy(haptic = v) } }
    SectionHeader("Text correction")
    SwitchRow("Show suggestions", null, s.suggestions) { v -> vm.update { it.copy(suggestions = v) } }
    SwitchRow("Next-word suggestions", "After a word, suggest the next one", s.predictions, enabled = s.suggestions) { v ->
        vm.update { it.copy(predictions = v) }
    }
    SwitchRow("Auto-correction", "Fix obvious typos when you press space or punctuation. Backspace undoes it.", s.autoCorrect) { v ->
        vm.update { it.copy(autoCorrect = v) }
    }
    SwitchRow("Auto-capitalization", null, s.autoCapitalize) { v -> vm.update { it.copy(autoCapitalize = v) } }
    SwitchRow("Double-space period", "Double-tap space to type a period and a space", s.doubleSpacePeriod) { v ->
        vm.update { it.copy(doubleSpacePeriod = v) }
    }
    SwitchRow("Learn new words", "Remember words you type often (stored on this device only)", s.learnWords) { v ->
        vm.update { it.copy(learnWords = v) }
    }
    NavRow("Personal dictionary", "${s.personalDictionary.size} words") { go(Screen.DICTIONARY) }
    NavRow("Text shortcuts", "${s.shortcuts.size} shortcuts") { go(Screen.SHORTCUTS) }
    SectionHeader("Always on")
    Body("In password, e-mail, web address, number and \"no suggestions\" fields, suggestions, auto-correction and learning are switched off automatically.")
}

// ---- Appearance ---------------------------------------------------------------------

@Composable
fun AppearanceScreen(s: KeyboardSettings, vm: SettingsViewModel) = ScrollColumn {
    SectionHeader("Theme")
    ChoiceRows(listOf(ThemeMode.SYSTEM to "Follow system", ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark"), s.theme) { v ->
        vm.update { it.copy(theme = v) }
    }
    SectionHeader("Size")
    var height by remember(s.heightScale) { mutableStateOf(s.heightScale) }
    SliderRow(
        "Keyboard height", height, KeyboardSettings.MIN_HEIGHT_SCALE..KeyboardSettings.MAX_HEIGHT_SCALE,
        String.format(Locale.ROOT, "%d%%", Math.round(height * 100)),
    ) { v ->
        height = v
        vm.update { it.copy(heightScale = v) }
    }
    SectionHeader("Keys")
    SwitchRow("Key borders", "Draw each key as a raised tile", s.keyBorders) { v -> vm.update { it.copy(keyBorders = v) } }
    ChoiceRows(listOf(KeyShape.ROUNDED to "Rounded keys", KeyShape.SOFT to "Extra-round keys", KeyShape.SQUARE to "Square keys"), s.keyShape) { v ->
        vm.update { it.copy(keyShape = v) }
    }
}

// ---- Languages ----------------------------------------------------------------------

@Composable
fun LanguagesScreen(s: KeyboardSettings, vm: SettingsViewModel) = ScrollColumn {
    SectionHeader("Typing language")
    ChoiceRows(
        listOf(
            LanguageMode.AUTO to "English + Filipino (automatic, Taglish)",
            LanguageMode.ENGLISH to "English",
            LanguageMode.FILIPINO to "Filipino",
        ),
        s.languageMode,
    ) { v -> vm.update { it.copy(languageMode = v) } }
    Body("Automatic follows what you type, word by word, so English and Filipino can be mixed in one sentence. A valid word in either language is never auto-corrected, whatever the mode.")
    Body("English: suggestions and corrections in English. Filipino: Filipino first, with English still offered for Taglish.")
    SectionHeader("Keyboard")
    SwitchRow("Language key", "Globe key next to the space bar cycles the modes", s.languageKey) { v -> vm.update { it.copy(languageKey = v) } }
    Body("All dictionaries are built into the app and work offline. Long-press N for ñ. Long-press the space bar to switch to another keyboard app.")
}

// ---- Personal dictionary ------------------------------------------------------------

@Composable
fun DictionaryScreen(s: KeyboardSettings, vm: SettingsViewModel) {
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val text = vm.readImportText(uri)
            message = if (text == null) {
                "That file could not be read. Use a plain text or CSV file under 1 MB."
            } else {
                vm.importWords(text).message("words")
            }
        }
    }
    fun saver(csv: Boolean): (android.net.Uri?) -> Unit = { uri ->
        if (uri != null) scope.launch {
            val words = s.personalDictionary
            val ok = vm.writeExport(uri, withContext(Dispatchers.Default) { WordList.export(words, csv) })
            message = if (ok) "Exported ${words.size} words." else "The file could not be written."
        }
    }
    val exportTxt = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain"), saver(false))
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv"), saver(true))

    // Sorting and filtering tens of thousands of words happens off the main thread, and only the
    // rows on screen are composed (LazyColumn), so a large dictionary opens and scrolls smoothly.
    var sorted by remember { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(s.personalDictionary) {
        val words = s.personalDictionary
        sorted = withContext(Dispatchers.Default) { words.sortedWith(String.CASE_INSENSITIVE_ORDER) }
    }
    val shown = remember(sorted, query) {
        val q = query.trim()
        if (q.isEmpty()) sorted else sorted.filter { it.contains(q, ignoreCase = true) }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = input, onValueChange = { input = it; error = false },
                    label = { Text("Add a word") }, singleLine = true, isError = error,
                    supportingText = { if (error) Text("One word, no spaces") }, modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { if (vm.addWord(input)) input = "" else error = true }) { Text("Add") }
            }
        }
        item { Body("Words here are never auto-corrected and appear as suggestions. Tip: long-press a word you typed in the suggestion bar to add it.") }
        item {
            TransferBar(
                onImport = { picker.launch(arrayOf("*/*")) },
                exports = listOf("TXT (one word per line)" to { exportTxt.launch("keyboard-dictionary.txt") }, "CSV (spreadsheet)" to { exportCsv.launch("keyboard-dictionary.csv") }),
                exportEnabled = s.personalDictionary.isNotEmpty(),
            )
        }
        item { Body("Import a .txt (one word per line) or .csv file. A word you already have is skipped, whatever its capitalisation, and your version is kept. Up to ${WordList.MAX_WORDS} words.") }
        if (s.personalDictionary.isEmpty()) {
            item { Body("No words yet.") }
        } else {
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = query, onValueChange = { query = it },
                        label = { Text("Search ${s.personalDictionary.size} words") }, singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { confirmClear = true }) { Text("Remove all") }
                }
            }
            if (query.isNotBlank()) item { Body("${shown.size} of ${s.personalDictionary.size} words match.") }
        }
        items(shown, key = { it }) { w ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(w, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = { vm.removeWord(w) }) { Text("Remove") }
            }
        }
    }
    MessageDialog("Personal dictionary", message) { message = null }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Remove all ${s.personalDictionary.size} words?") },
            text = { Text("This empties your personal dictionary. Text shortcuts are not affected. Export first if you want a backup.") },
            confirmButton = { TextButton(onClick = { confirmClear = false; vm.update { it.copy(personalDictionary = emptySet()) } }) { Text("Remove all") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}

// ---- Shortcuts ----------------------------------------------------------------------

@Composable
fun ShortcutsScreen(s: KeyboardSettings, vm: SettingsViewModel) = ScrollColumn {
    var key by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<ShortcutList.Parsed?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val raw = vm.readImportText(uri)
            if (raw == null) {
                message = "That file could not be read. Use a CSV file under 1 MB."
            } else {
                val parsed = withContext(Dispatchers.Default) { ShortcutList.parse(raw) }
                if (ShortcutList.plan(s.shortcuts, parsed).conflicts.isEmpty()) {
                    message = vm.importShortcuts(parsed, false).message("shortcuts")
                } else {
                    pending = parsed
                }
            }
        }
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) scope.launch {
            val ok = vm.writeExport(uri, withContext(Dispatchers.Default) { ShortcutList.export(s.shortcuts) })
            message = if (ok) "Exported ${s.shortcuts.size} shortcuts." else "The file could not be written."
        }
    }
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = key, onValueChange = { key = it; error = false }, singleLine = true, isError = error,
            label = { Text("Shortcut (e.g. omw)") },
            supportingText = { if (error) Text("Letters and digits, starting with a letter; expansion required") },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(value = text, onValueChange = { text = it; error = false }, label = { Text("Expands to") }, modifier = Modifier.fillMaxWidth())
        Button(onClick = { if (vm.addShortcut(key, text)) { key = ""; text = "" } else error = true }) { Text("Add shortcut") }
    }
    Body("Type the shortcut and press space; it is replaced by the expansion. Press backspace right after to undo.")
    TransferBar(
        onImport = { picker.launch(arrayOf("*/*")) },
        exports = listOf("CSV" to { exporter.launch("keyboard-shortcuts.csv") }),
        exportEnabled = s.shortcuts.isNotEmpty(),
    )
    Body("CSV with two columns: shortcut and expands_to (a header row is optional). New shortcuts are added; you choose what happens to ones that already exist.")
    MessageDialog("Text shortcuts", message) { message = null }
    pending?.let { parsed ->
        val n = ShortcutList.plan(s.shortcuts, parsed).conflicts.size
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("$n shortcuts already exist") },
            text = { Text("The file has a different expansion for $n shortcuts you already have. Replace yours, or keep yours and add only the new ones? Tap outside to cancel.") },
            confirmButton = { TextButton(onClick = { pending = null; scope.launch { message = vm.importShortcuts(parsed, true).message("shortcuts") } }) { Text("Replace mine") } },
            dismissButton = { TextButton(onClick = { pending = null; scope.launch { message = vm.importShortcuts(parsed, false).message("shortcuts") } }) { Text("Keep mine") } },
        )
    }
    if (s.shortcuts.isEmpty()) Body("No shortcuts yet.")
    for ((k, v) in s.shortcuts.entries.sortedBy { it.key }) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(k, style = MaterialTheme.typography.titleSmall)
                Text(v, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
            }
            TextButton(onClick = { vm.removeShortcut(k) }) { Text("Remove") }
        }
    }
}

// ---- Privacy ------------------------------------------------------------------------

@Composable
fun PrivacyScreen(s: KeyboardSettings, vm: SettingsViewModel, go: (Screen) -> Unit) = ScrollColumn {
    var count by remember { mutableIntStateOf(vm.learnedWordCount()) }
    var confirm by remember { mutableStateOf(false) }
    SectionHeader("How this keyboard handles your data")
    Body("• No internet access: the app does not request the INTERNET permission, so nothing you type can be sent anywhere.")
    Body("• No ads, analytics, telemetry or cloud sync.")
    Body("• Suggestions and corrections are computed on your device from built-in word lists.")
    Body("• Passwords are never stored or learned. In password and other sensitive fields the keyboard turns off suggestions, correction and learning, and it honours apps that ask for no personalised learning.")
    Body("• The clipboard is read only when you open the clipboard panel. Clips you choose to keep stay in memory and are never written to storage.")
    Body("• Dictionaries are built into the app; nothing is downloaded. Settings, your personal dictionary, shortcuts, learned words, learned word pairs (for next-word suggestions) and recent emoji are stored in this app's private storage and are excluded from Android backups.")
    SectionHeader("Learned words")
    SwitchRow("Learn new words", null, s.learnWords) { v -> vm.update { it.copy(learnWords = v) } }
    NavRow("Delete learned words", "$count words and word pairs learned from your typing") { confirm = true }
    NavRow("Clear recent emoji") { vm.clearRecentEmoji() }
    NavRow("Privacy Policy") { go(Screen.PRIVACY_POLICY) }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Delete learned words?") },
            text = { Text("The keyboard will forget words and word pairs it learned from your typing. Your personal dictionary is kept.") },
            confirmButton = { TextButton(onClick = { vm.clearLearnedWords(); count = 0; confirm = false }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}

@Composable
fun PrivacyPolicyScreen() = ScrollColumn {
    SectionHeader("KeyBoard — Privacy Policy")
    Body("Publisher: PatronHubDevs IT Services.")
    Body("What we collect: nothing. The app has no internet permission and contains no advertising, analytics, crash-reporting or telemetry components. PatronHubDevs IT Services receives no data from this app.")
    Body("What stays on your device: your keyboard settings, personal dictionary, text shortcuts, words and word pairs learned from your typing (never from sensitive fields) and recently used emoji. They are stored in the app's private storage, excluded from backups, and removed when you uninstall the app. You can delete learned words and recent emoji in Settings › Privacy at any time.")
    Body("Import and export: a dictionary or shortcut file is read or written only when you choose it, through Android's file picker. The app gets no storage permission and cannot see other files.")
    Body("What is never stored: passwords, and the content of fields marked as passwords or as not allowing personalised learning. Text you type is not logged.")
    Body("Clipboard: read only when you open the clipboard panel; kept clips live in memory only. Content marked sensitive by Android is hidden from view.")
    Body("Permissions: the app requests no runtime permissions.")
    Body("Contact: https://patronhubdevs.com")
}
