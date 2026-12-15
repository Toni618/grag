package com.aegis.shield.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val ObsidianBg = Color(0xFF07090F)
val SurfaceCard = Color(0xFF101522)
val SurfaceElevated = Color(0xFF171E31)
val BorderSubtle = Color(0xFF242F49)

val CyberCyan = Color(0xFF00E5FF)
val EmeraldSafe = Color(0xFF00FFA3)
val AmberWarn = Color(0xFFFFB800)
val CrimsonAlert = Color(0xFFFF3B6B)

val TextPrimary = Color(0xFFF3F6FC)
val TextSecondary = Color(0xFF94A3B8)

private val AegisDarkScheme = darkColorScheme(
    primary = CyberCyan,
    secondary = EmeraldSafe,
    tertiary = AmberWarn,
    error = CrimsonAlert,
    background = ObsidianBg,
    surface = SurfaceCard,
    onBackground = TextPrimary,
    onSurface = TextPrimary
)

@Composable
fun AegisTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AegisDarkScheme,
        content = content
    )
}
