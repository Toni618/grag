package com.aegis.shield.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val InkBg = Color(0xFF0B1022)
val Violet = Color(0xFF9A8CFF)
val Mint = Color(0xFF45E3C8)
val Rose = Color(0xFFFF8FB1)
val Sky = Color(0xFF74C7FF)
val Amber = Color(0xFFFFC857)
val Danger = Color(0xFFFF6B8A)

val TextPrimary = Color(0xFFF3F6FC)
val TextSecondary = Color(0xFFA5B1CC)

private val VeroDarkScheme = darkColorScheme(
    primary = Violet,
    secondary = Mint,
    tertiary = Amber,
    error = Danger,
    background = InkBg,
    surface = Color(0xFF131A33),
    onBackground = TextPrimary,
    onSurface = TextPrimary
)

@Composable
fun AegisTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = VeroDarkScheme, content = content)
}
