package com.patronhubdevs.keyboard.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.patronhubdevs.keyboard.language.LanguageMode
import com.patronhubdevs.keyboard.settings.KeyShape
import com.patronhubdevs.keyboard.settings.KeyboardSettings
import com.patronhubdevs.keyboard.settings.SettingsStore
import com.patronhubdevs.keyboard.settings.ShortcutCodec
import com.patronhubdevs.keyboard.settings.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.File
import java.io.IOException

/** Keyboard preferences, stored locally with Jetpack DataStore. */
class SettingsRepository(private val store: DataStore<Preferences>) : SettingsStore {

    override val settings: Flow<KeyboardSettings> = store.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { read(it) }
        .distinctUntilChanged()

    override suspend fun update(transform: (KeyboardSettings) -> KeyboardSettings) {
        store.edit { prefs -> write(transform(read(prefs)), prefs) }
    }

    companion object {
        // 1.0/1.1 keys, read once for migration and removed on the next write.
        private val LEGACY_LANGS = stringSetPreferencesKey("languages")
        private val LEGACY_CURRENT_LANG = stringPreferencesKey("current_language")
        private val LANGUAGE_MODE = stringPreferencesKey("language_mode")
        private val LANGUAGE_KEY = booleanPreferencesKey("language_key")
        private val PREDICTIONS = booleanPreferencesKey("predictions")
        private val NUMBER_ROW = booleanPreferencesKey("number_row")
        private val HEIGHT = floatPreferencesKey("height_scale")
        private val BORDERS = booleanPreferencesKey("key_borders")
        private val SHAPE = stringPreferencesKey("key_shape")
        private val POPUP = booleanPreferencesKey("key_popup")
        private val HINTS = booleanPreferencesKey("key_hints")
        private val SOUND = booleanPreferencesKey("sound")
        private val HAPTIC = booleanPreferencesKey("haptic")
        private val AUTO_CAP = booleanPreferencesKey("auto_capitalize")
        private val AUTO_CORRECT = booleanPreferencesKey("auto_correct")
        private val SUGGEST = booleanPreferencesKey("suggestions")
        private val DOUBLE_SPACE = booleanPreferencesKey("double_space_period")
        private val LEARN = booleanPreferencesKey("learn_words")
        private val THEME = stringPreferencesKey("theme")
        private val DICTIONARY = stringSetPreferencesKey("personal_dictionary")
        private val SHORTCUTS = stringPreferencesKey("shortcuts")

        @Volatile private var instance: SettingsRepository? = null

        /** One DataStore per file per process, as DataStore requires. */
        fun create(context: Context): SettingsRepository = instance ?: synchronized(this) {
            instance ?: SettingsRepository(
                PreferenceDataStoreFactory.create(
                    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
                    scope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
                    produceFile = { context.applicationContext.preferencesDataStoreFile("keyboard_settings") },
                ),
            ).also { instance = it }
        }

        /** For tests: a repository backed by an arbitrary file. */
        fun forFile(scope: CoroutineScope, file: () -> File): SettingsRepository =
            SettingsRepository(PreferenceDataStoreFactory.create(scope = scope, produceFile = file))

        fun read(p: Preferences): KeyboardSettings {
            val d = KeyboardSettings()
            val legacy = KeyboardSettings.migrateLegacyLanguages(p[LEGACY_LANGS])
            return KeyboardSettings(
                languageMode = LanguageMode.fromCode(p[LANGUAGE_MODE]) ?: legacy?.first ?: d.languageMode,
                languageKey = p[LANGUAGE_KEY] ?: legacy?.second ?: d.languageKey,
                predictions = p[PREDICTIONS] ?: d.predictions,
                numberRow = p[NUMBER_ROW] ?: d.numberRow,
                heightScale = (p[HEIGHT] ?: d.heightScale).coerceIn(KeyboardSettings.MIN_HEIGHT_SCALE, KeyboardSettings.MAX_HEIGHT_SCALE),
                keyBorders = p[BORDERS] ?: d.keyBorders,
                keyShape = p[SHAPE]?.let { s -> KeyShape.entries.firstOrNull { it.name == s } } ?: d.keyShape,
                keyPopup = p[POPUP] ?: d.keyPopup,
                keyHints = p[HINTS] ?: d.keyHints,
                sound = p[SOUND] ?: d.sound,
                haptic = p[HAPTIC] ?: d.haptic,
                autoCapitalize = p[AUTO_CAP] ?: d.autoCapitalize,
                autoCorrect = p[AUTO_CORRECT] ?: d.autoCorrect,
                suggestions = p[SUGGEST] ?: d.suggestions,
                doubleSpacePeriod = p[DOUBLE_SPACE] ?: d.doubleSpacePeriod,
                learnWords = p[LEARN] ?: d.learnWords,
                theme = p[THEME]?.let { s -> ThemeMode.entries.firstOrNull { it.name == s } } ?: d.theme,
                personalDictionary = p[DICTIONARY] ?: d.personalDictionary,
                shortcuts = ShortcutCodec.decode(p[SHORTCUTS]),
            )
        }

        fun write(s: KeyboardSettings, p: MutablePreferences) {
            p.remove(LEGACY_LANGS)
            p.remove(LEGACY_CURRENT_LANG)
            p[LANGUAGE_MODE] = s.languageMode.code
            p[LANGUAGE_KEY] = s.languageKey
            p[PREDICTIONS] = s.predictions
            p[NUMBER_ROW] = s.numberRow
            p[HEIGHT] = s.heightScale.coerceIn(KeyboardSettings.MIN_HEIGHT_SCALE, KeyboardSettings.MAX_HEIGHT_SCALE)
            p[BORDERS] = s.keyBorders
            p[SHAPE] = s.keyShape.name
            p[POPUP] = s.keyPopup
            p[HINTS] = s.keyHints
            p[SOUND] = s.sound
            p[HAPTIC] = s.haptic
            p[AUTO_CAP] = s.autoCapitalize
            p[AUTO_CORRECT] = s.autoCorrect
            p[SUGGEST] = s.suggestions
            p[DOUBLE_SPACE] = s.doubleSpacePeriod
            p[LEARN] = s.learnWords
            p[THEME] = s.theme.name
            p[DICTIONARY] = s.personalDictionary
            p[SHORTCUTS] = ShortcutCodec.encode(s.shortcuts)
        }
    }
}
