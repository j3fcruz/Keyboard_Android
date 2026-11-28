package com.patronhubdevs.keyboard.theme

/** Colours of the keyboard window (ARGB ints, used by the IME's custom views). */
data class KeyboardPalette(
    val background: Int,
    val key: Int,
    val keyPressed: Int,
    val functionalKey: Int,
    val accent: Int,
    val onAccent: Int,
    val text: Int,
    val hint: Int,
    val border: Int,
    val shadow: Int,
    val popup: Int,
    val popupSelected: Int,
    val isDark: Boolean,
) {
    companion object {
        val LIGHT = KeyboardPalette(
            background = 0xFFECEFF3.toInt(),
            key = 0xFFFFFFFF.toInt(),
            keyPressed = 0xFFD9DEE5.toInt(),
            functionalKey = 0xFFD3D9E1.toInt(),
            accent = 0xFF2B5FD9.toInt(),
            onAccent = 0xFFFFFFFF.toInt(),
            text = 0xFF1C1F24.toInt(),
            hint = 0xFF6A717C.toInt(),
            border = 0xFFC9CFD8.toInt(),
            shadow = 0x22000000,
            popup = 0xFFFFFFFF.toInt(),
            popupSelected = 0xFF2B5FD9.toInt(),
            isDark = false,
        )
        val DARK = KeyboardPalette(
            background = 0xFF17191D.toInt(),
            key = 0xFF2B2E34.toInt(),
            keyPressed = 0xFF3B3F47.toInt(),
            functionalKey = 0xFF22252A.toInt(),
            accent = 0xFF6E9BF5.toInt(),
            onAccent = 0xFF0E1420.toInt(),
            text = 0xFFE7E9EC.toInt(),
            hint = 0xFF9AA1AB.toInt(),
            border = 0xFF3A3E46.toInt(),
            shadow = 0x44000000,
            popup = 0xFF33373E.toInt(),
            popupSelected = 0xFF6E9BF5.toInt(),
            isDark = true,
        )
    }
}
