package com.patronhubdevs.keyboard.data

import java.io.File

/**
 * A small private text file in the app's no-backup directory. Writes go to a temporary
 * file first and are then renamed, so a crash never leaves a half-written file.
 */
class TextFileStore(private val file: File) {
    fun read(): String = try { if (file.exists()) file.readText() else "" } catch (e: Exception) { "" }

    @Synchronized fun write(text: String) {
        try {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
        } catch (e: Exception) {
            // Losing a learned word is harmless; never crash the keyboard over it.
        }
    }

    fun delete() { file.delete() }
}
