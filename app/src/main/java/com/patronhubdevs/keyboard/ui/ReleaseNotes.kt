package com.patronhubdevs.keyboard.ui

/**
 * "What's new" text for Settings › About, one entry per versionName (PatronHubDevs About
 * standard: version-specific What's New). Keep in step with CHANGELOG.md.
 */
object ReleaseNotes {
    val byVersion: Map<String, List<String>> = mapOf(
        "1.5.0" to listOf(
            "About now shows this app's APK SHA-256 and signing certificate, with copy buttons.",
            "Import the official release manifest to check that this install is the released file.",
        ),
        "1.4.1" to listOf(
            "Build security improvement; no change to how the keyboard works.",
        ),
        "1.4.0" to listOf(
            "More built-in Filipino words: texting and Taglish, government IDs, food, transport, e-wallets, family, school, traditions.",
            "About 1,600 common barangay name words added.",
            "Still never changes English typing; your own dictionary is untouched.",
        ),
        "1.3.1" to listOf(
            "Fixes a build error on the Dictionary screen; no change to how it works.",
        ),
        "1.3.0" to listOf(
            "Built-in Filipino dictionary grown to about 46,500 words, ready on install.",
            "Personal dictionary: import and export TXT or CSV, duplicates skipped.",
            "Text shortcuts: import and export CSV.",
            "Large dictionaries stay fast: no lag when typing or opening the list.",
            "New launcher icon and the app is now named KeyBoard.",
        ),
        "1.2.0" to listOf(
            "Built-in English and Filipino dictionaries, fully offline.",
            "Language modes: English, Filipino, or both together for Taglish.",
            "Recognises Filipino word forms such as nagluluto and magandang.",
            "Smarter auto-correction that leaves valid words and names alone.",
            "Next-word suggestions, learned only on your device.",
        ),
        "1.1.0" to listOf(
            "The keyboard now sits at the bottom of the screen.",
            "TalkBack support for keys, suggestions and toolbar, with lift-to-type.",
            "Fixed corrections and spaces acting at the wrong place after moving the cursor.",
            "Long-press accents on the top row select the right character.",
            "Snappier typing and background saving of emoji history.",
        ),
        "1.0.0" to listOf(
            "First release of KeyBoard.",
            "QWERTY keyboard with symbols, emoji, number and phone pads.",
            "Offline suggestions and auto-correction for English and Filipino.",
            "Personal dictionary, text shortcuts and an explicit clipboard panel.",
            "Light, dark and system themes; adjustable height and key style.",
        ),
    )

    fun forVersion(versionName: String): List<String> = byVersion[versionName].orEmpty()
}
