package com.patronhubdevs.keyboard

import com.patronhubdevs.keyboard.data.SettingsRepository
import com.patronhubdevs.keyboard.language.LanguageMode
import com.patronhubdevs.keyboard.settings.KeyShape
import com.patronhubdevs.keyboard.settings.KeyboardSettings
import com.patronhubdevs.keyboard.settings.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** Settings persistence through real DataStore files (JVM, no device needed). */
class SettingsRepositoryTest {
    private val dir: File = Files.createTempDirectory("kbsettings").toFile()

    private fun <T> withRepo(block: suspend (SettingsRepository) -> T): T = runBlocking {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        try {
            block(SettingsRepository.forFile(scope) { File(dir, "settings.preferences_pb") })
        } finally {
            // DataStore releases its file when its scope completes; wait for that instead of sleeping (KB-14).
            scope.coroutineContext.job.cancelAndJoin()
        }
    }

    @Test fun freshInstallUsesDefaults() {
        assertEquals(KeyboardSettings(), withRepo { it.settings.first() })
    }

    @Test fun everyPreferenceSurvivesARestart() {
        val changed = KeyboardSettings(
            languageMode = LanguageMode.FILIPINO,
            languageKey = false,
            predictions = false,
            numberRow = true, heightScale = 1.2f, keyBorders = false, keyShape = KeyShape.SQUARE,
            keyPopup = false, keyHints = false, sound = true, haptic = false, autoCapitalize = false,
            autoCorrect = false, suggestions = false, doubleSpacePeriod = false, learnWords = false,
            theme = ThemeMode.DARK, personalDictionary = setOf("PatronHubDevs", "Juan"),
            shortcuts = mapOf("omw" to "On my way!", "addr" to "Line 1\nLine 2"),
        )
        withRepo { it.update { changed } }
        assertEquals(changed, withRepo { it.settings.first() })
    }

    @Test fun outOfRangeHeightIsClamped() {
        withRepo { r -> r.update { it.copy(heightScale = 5f) } }
        assertEquals(KeyboardSettings.MAX_HEIGHT_SCALE, withRepo { it.settings.first().heightScale })
    }
}
