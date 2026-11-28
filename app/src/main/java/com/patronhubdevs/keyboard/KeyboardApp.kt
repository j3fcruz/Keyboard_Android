package com.patronhubdevs.keyboard

import android.app.Application
import com.patronhubdevs.keyboard.clipboard.ClipboardHistory
import com.patronhubdevs.keyboard.data.RecentEmoji
import com.patronhubdevs.keyboard.data.SettingsRepository
import com.patronhubdevs.keyboard.data.TextFileStore
import com.patronhubdevs.keyboard.settings.SettingsStore
import com.patronhubdevs.keyboard.suggestions.LearnedWords
import com.patronhubdevs.keyboard.language.LearnedBigrams
import com.patronhubdevs.keyboard.language.VocabularyManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

/** Process-wide objects shared by the keyboard service and the settings screens. */
class KeyboardApp : Application() {
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val settingsStore: SettingsStore by lazy { SettingsRepository.create(this) }
    val clipboardHistory = ClipboardHistory()
    val learnedWords = LearnedWords()
    val learnedBigrams = LearnedBigrams()
    /** The offline English–Filipino language engine. */
    val vocabulary: VocabularyManager by lazy { VocabularyManager(learnedWords, learnedBigrams) }

    private val learnedFile by lazy { TextFileStore(File(noBackupFilesDir, "learned_words.txt")) }
    private val bigramFile by lazy { TextFileStore(File(noBackupFilesDir, "learned_bigrams.txt")) }
    private var emojiSaveJob: Job? = null
    val recentEmoji: RecentEmoji by lazy {
        RecentEmoji(TextFileStore(File(noBackupFilesDir, "recent_emoji.txt")), persist = { write ->
            // Coalesce bursts of taps into one write, off the main thread (KB-10).
            emojiSaveJob?.cancel()
            emojiSaveJob = appScope.launch(Dispatchers.IO) { delay(500); write() }
        })
    }

    private var loadJob: Job? = null

    /** How long the bundled dictionaries took to load (ms), shown in Settings › About. */
    @Volatile var lastLoadMillis: Long = -1
        private set
    private var saveJob: Job? = null

    /** Loads dictionaries and learned words once, in the background. */
    @Synchronized fun ensureLoaded() {
        if (loadJob != null) return
        loadJob = appScope.launch {
            learnedWords.load(learnedFile.read())
            learnedBigrams.load(bigramFile.read())
            recentEmoji.preload()
            learnedWords.onChanged = { scheduleSave() }
            learnedBigrams.onChanged = { scheduleSave() }
            val started = System.nanoTime()
            vocabulary.load { path -> assets.open(path) }
            lastLoadMillis = (System.nanoTime() - started) / 1_000_000
        }
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = appScope.launch(Dispatchers.IO) {
            delay(1500)
            learnedFile.write(learnedWords.serialize())
            bigramFile.write(learnedBigrams.serialize())
        }
    }

    /** Deletes every word the keyboard learned from typing. */
    fun clearLearnedWords() {
        learnedWords.clear()
        learnedBigrams.clear()
        saveJob?.cancel()
        appScope.launch(Dispatchers.IO) { learnedFile.delete(); bigramFile.delete() }
    }

    companion object {
        fun from(app: Application): KeyboardApp = app as KeyboardApp
    }
}
