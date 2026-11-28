package com.patronhubdevs.keyboard

import com.patronhubdevs.keyboard.ui.ReleaseNotes
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Properties

/** Keeps version.properties, CHANGELOG.md and the About screen's What's New in step. */
class VersioningTest {
    private fun root(): File = listOf(File("."), File("..")).first { File(it, "version.properties").exists() }

    private val props = Properties().apply { File(root(), "version.properties").inputStream().use { load(it) } }
    private val name = props.getProperty("versionName").trim()
    private val code = props.getProperty("versionCode").trim()

    @Test fun versionIsWellFormed() {
        assertTrue("versionName '$name'", Regex("""\d+\.\d+\.\d+""").matches(name))
        assertTrue("versionCode '$code'", (code.toIntOrNull() ?: 0) > 0)
    }

    @Test fun currentVersionHasReleaseNotes() {
        assertTrue("ReleaseNotes has no entry for $name", ReleaseNotes.forVersion(name).isNotEmpty())
        val changelog = File(root(), "CHANGELOG.md").readText()
        assertTrue("CHANGELOG.md has no '## $name (build $code)'", changelog.contains("## $name (build $code)"))
    }
}
