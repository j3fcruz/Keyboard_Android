package com.patronhubdevs.keyboard.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.patronhubdevs.keyboard.KeyboardApp
import com.patronhubdevs.keyboard.settings.ImportSummary
import com.patronhubdevs.keyboard.settings.KeyboardSettings
import com.patronhubdevs.keyboard.settings.ListCodec
import com.patronhubdevs.keyboard.settings.ShortcutList
import com.patronhubdevs.keyboard.settings.WordList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val app = KeyboardApp.from(application)

    /** null until the stored settings have been read (avoids flashing defaults). */
    val settings: StateFlow<KeyboardSettings?> = app.settingsStore.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun update(transform: (KeyboardSettings) -> KeyboardSettings) {
        viewModelScope.launch { app.settingsStore.update(transform) }
    }

    fun addWord(raw: String): Boolean {
        val w = KeyboardSettings.cleanWord(raw) ?: return false
        update { it.copy(personalDictionary = WordList.add(it.personalDictionary, w)) }
        return true
    }

    fun removeWord(word: String) = update { it.copy(personalDictionary = it.personalDictionary - word) }

    fun addShortcut(rawKey: String, expansion: String): Boolean {
        val k = KeyboardSettings.cleanShortcut(rawKey) ?: return false
        if (expansion.isBlank()) return false
        update { it.copy(shortcuts = it.shortcuts + (k to expansion)) }
        return true
    }

    fun removeShortcut(key: String) = update { it.copy(shortcuts = it.shortcuts - key) }

    fun learnedWordCount(): Int = app.learnedWords.size() + app.learnedBigrams.size()

    fun clearLearnedWords() = app.clearLearnedWords()

    fun clearRecentEmoji() = app.recentEmoji.clear()

    // ---- Import / export (files chosen through Android's file picker; no storage permission) ----

    /** The chosen file as text, or null if it is unreadable, binary or larger than 1 MB. */
    suspend fun readImportText(uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(8192)
                var total = 0
                while (true) {
                    val n = input.read(chunk)
                    if (n < 0) break
                    total += n
                    if (total > ListCodec.MAX_IMPORT_BYTES) return@withContext null
                    buffer.write(chunk, 0, n)
                }
                ListCodec.decode(buffer.toByteArray())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    suspend fun writeExport(uri: Uri, text: String): Boolean = withContext(Dispatchers.IO) {
        try {
            getApplication<Application>().contentResolver.openOutputStream(uri, "wt")?.use {
                it.write(text.toByteArray(Charsets.UTF_8))
                true
            } ?: false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
    }

    suspend fun importWords(text: String): ImportSummary {
        val parsed = withContext(Dispatchers.Default) { WordList.parse(text) }
        var summary = ImportSummary()
        app.settingsStore.update { cur ->
            val m = WordList.merge(cur.personalDictionary, parsed)
            summary = m.summary
            cur.copy(personalDictionary = m.result)
        }
        return summary
    }

    suspend fun importShortcuts(parsed: ShortcutList.Parsed, replace: Boolean): ImportSummary {
        var summary = ImportSummary()
        app.settingsStore.update { cur ->
            val (merged, sum) = ShortcutList.apply(cur.shortcuts, ShortcutList.plan(cur.shortcuts, parsed), replace)
            summary = sum
            cur.copy(shortcuts = merged)
        }
        return summary
    }
}
