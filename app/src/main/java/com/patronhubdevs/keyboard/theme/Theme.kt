package com.patronhubdevs.keyboard.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.patronhubdevs.keyboard.settings.ThemeMode

private val Light = lightColorScheme(
    primary = Color(0xFF2B5FD9),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE5FF),
    onPrimaryContainer = Color(0xFF0B1E4D),
    secondary = Color(0xFF545F71),
    background = Color(0xFFF7F8FA),
    surface = Color(0xFFF7F8FA),
    surfaceVariant = Color(0xFFE3E7ED),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF9DB8FF),
    onPrimary = Color(0xFF0B1E4D),
    primaryContainer = Color(0xFF213F8A),
    onPrimaryContainer = Color(0xFFDCE5FF),
    secondary = Color(0xFFBCC7DB),
    background = Color(0xFF131518),
    surface = Color(0xFF131518),
    surfaceVariant = Color(0xFF2A2E35),
)

@Composable
fun PatronTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(colorScheme = if (dark) Dark else Light, typography = Typography(), content = content)
}
