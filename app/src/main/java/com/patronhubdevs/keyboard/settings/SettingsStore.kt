package com.patronhubdevs.keyboard.settings

import kotlinx.coroutines.flow.Flow

/** Source of truth for preferences; implemented with DataStore in the data layer. */
interface SettingsStore {
    val settings: Flow<KeyboardSettings>
    suspend fun update(transform: (KeyboardSettings) -> KeyboardSettings)
}
