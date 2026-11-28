package com.patronhubdevs.keyboard

import com.patronhubdevs.keyboard.data.RecentEmoji
import com.patronhubdevs.keyboard.data.TextFileStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** KB-10: emoji taps update memory only; disk writes are handed to the persist callback. */
class RecentEmojiTest {
    private val file = File(Files.createTempDirectory("emoji").toFile(), "recent.txt")

    @Test fun useDoesNotWriteOnTheCallingThread() {
        val deferred = ArrayList<() -> Unit>()
        val recent = RecentEmoji(TextFileStore(file), persist = { deferred += it })
        recent.use("😀"); recent.use("🎉"); recent.use("😀")
        assertEquals(listOf("😀", "🎉"), recent.list())
        assertTrue(!file.exists())
        deferred[deferred.lastIndex].invoke()
        assertEquals("😀\n🎉", file.readText())
    }

    @Test fun preloadReadsWhatWasSaved() {
        file.writeText("🇵🇭\n❤️")
        val recent = RecentEmoji(TextFileStore(file), persist = { it() })
        recent.preload()
        assertEquals(listOf("🇵🇭", "❤️"), recent.list())
        recent.clear()
        assertTrue(recent.list().isEmpty() && !file.exists())
    }
}
