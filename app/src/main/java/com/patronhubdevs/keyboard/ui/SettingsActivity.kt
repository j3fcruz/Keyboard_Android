package com.patronhubdevs.keyboard.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.patronhubdevs.keyboard.settings.ThemeMode
import com.patronhubdevs.keyboard.theme.PatronTheme

/** Settings screens. Also the IME's settingsActivity in Android's keyboard settings. */
class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { SettingsRoot() }
    }
}

enum class Screen(val title: String) {
    HOME("KeyBoard"),
    PREFERENCES("Preferences"),
    APPEARANCE("Appearance"),
    LANGUAGES("Languages"),
    DICTIONARY("Personal dictionary"),
    SHORTCUTS("Text shortcuts"),
    PRIVACY("Privacy"),
    ABOUT("About"),
    PRIVACY_POLICY("Privacy Policy"),
    LICENSES("Open-source licenses"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsRoot(vm: SettingsViewModel = viewModel()) {
    val settings by vm.settings.collectAsState()
    val stack = rememberSaveable(
        saver = listSaver<SnapshotStateList<Screen>, String>(save = { it.map { s -> s.name } }, restore = { names -> mutableStateListOf(*names.map { Screen.valueOf(it) }.toTypedArray()) }),
    ) { mutableStateListOf(Screen.HOME) }
    val current = stack.last()
    val go: (Screen) -> Unit = remember(stack) { { s -> stack.add(s) } }
    BackHandler(enabled = stack.size > 1) { stack.removeAt(stack.size - 1) }

    PatronTheme(settings?.theme ?: ThemeMode.SYSTEM) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(current.title) },
                    navigationIcon = {
                        if (stack.size > 1) {
                            IconButton(onClick = { stack.removeAt(stack.size - 1) }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                            }
                        }
                    },
                )
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                val s = settings ?: return@Box
                when (current) {
                    Screen.HOME -> HomeScreen(go)
                    Screen.PREFERENCES -> PreferencesScreen(s, vm, go)
                    Screen.APPEARANCE -> AppearanceScreen(s, vm)
                    Screen.LANGUAGES -> LanguagesScreen(s, vm)
                    Screen.DICTIONARY -> DictionaryScreen(s, vm)
                    Screen.SHORTCUTS -> ShortcutsScreen(s, vm)
                    Screen.PRIVACY -> PrivacyScreen(s, vm, go)
                    Screen.ABOUT -> AboutScreen(go)
                    Screen.PRIVACY_POLICY -> PrivacyPolicyScreen()
                    Screen.LICENSES -> LicensesScreen()
                }
            }
        }
    }
}
