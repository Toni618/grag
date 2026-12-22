package com.aegis.shield.ui.theme

import android.graphics.Typeface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily

// Persian palette: lapis (لاجورد), turquoise (فیروزه), gold (زر), flame (فروغ), ivory (عاج), cypress (سرو), pomegranate (انار)
val Lapis = Color(0xFF0F2552)
val LapisDeep = Color(0xFF081633)
val Turquoise = Color(0xFF3CC6B4)
val Gold = Color(0xFFE2B659)
val Flame = Color(0xFFF59A3D)
val Ivory = Color(0xFFF6EFDD)
val Cypress = Color(0xFF3F8F6B)
val Anar = Color(0xFFD8514A)
val Saffron = Color(0xFFF2C14E)
val LapisLight = Color(0xFF6FA8E8)

// names used across the screens
val InkBg = LapisDeep
val Mint = Turquoise
val Violet = Gold
val Rose = Anar
val Sky = LapisLight
val Amber = Saffron
val Danger = Color(0xFFE5604F)

val TextPrimary = Ivory
val TextSecondary = Color(0xFFB7BFD3)

private val Scheme = darkColorScheme(
    primary = Gold,
    secondary = Turquoise,
    tertiary = Flame,
    error = Danger,
    background = LapisDeep,
    surface = Lapis,
    onBackground = TextPrimary,
    onSurface = TextPrimary
)

@Composable
fun AegisTheme(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    // The CI build downloads Vazirmatn into assets/fonts/app.ttf. Without it the system font is used.
    val family = remember {
        try {
            FontFamily(Typeface.createFromAsset(ctx.assets, "fonts/app.ttf"))
        } catch (e: Exception) {
            FontFamily.Default
        }
    }
    MaterialTheme(colorScheme = Scheme) {
        ProvideTextStyle(TextStyle(fontFamily = family)) { content() }
    }
}
