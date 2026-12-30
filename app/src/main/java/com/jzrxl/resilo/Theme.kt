package com.jzrxl.resilo

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color

private val LightScheme = lightColorScheme(
    primary = Color(0xFF2F6B66),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD3E8E4),
    onPrimaryContainer = Color(0xFF0E2B28),
    background = Color(0xFFF6F4EF),
    onBackground = Color(0xFF1B1C1A),
    surface = Color(0xFFFBFAF6),
    onSurface = Color(0xFF1B1C1A),
    surfaceVariant = Color(0xFFE8E5DD),
    onSurfaceVariant = Color(0xFF55574F),
    outline = Color(0xFFC9C6BC)
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF86C7BF),
    onPrimary = Color(0xFF00201D),
    primaryContainer = Color(0xFF214B46),
    onPrimaryContainer = Color(0xFFD3E8E4),
    background = Color(0xFF121413),
    onBackground = Color(0xFFE3E3DE),
    surface = Color(0xFF181A19),
    onSurface = Color(0xFFE3E3DE),
    surfaceVariant = Color(0xFF2A2D2B),
    onSurfaceVariant = Color(0xFFB2B5AD),
    outline = Color(0xFF3F4340)
)

private fun appTypography(): Typography {
    val b = UiFonts.body
    val d = UiFonts.display
    val t = Typography()
    return Typography(
        displayLarge = t.displayLarge.copy(fontFamily = d),
        displayMedium = t.displayMedium.copy(fontFamily = d),
        displaySmall = t.displaySmall.copy(fontFamily = d),
        headlineLarge = t.headlineLarge.copy(fontFamily = d),
        headlineMedium = t.headlineMedium.copy(fontFamily = d),
        headlineSmall = t.headlineSmall.copy(fontFamily = d),
        titleLarge = t.titleLarge.copy(fontFamily = b),
        titleMedium = t.titleMedium.copy(fontFamily = b),
        titleSmall = t.titleSmall.copy(fontFamily = b),
        bodyLarge = t.bodyLarge.copy(fontFamily = b),
        bodyMedium = t.bodyMedium.copy(fontFamily = b),
        bodySmall = t.bodySmall.copy(fontFamily = b),
        labelLarge = t.labelLarge.copy(fontFamily = b),
        labelMedium = t.labelMedium.copy(fontFamily = b),
        labelSmall = t.labelSmall.copy(fontFamily = b)
    )
}

@Composable
fun ReSiloTheme(dark: Boolean, content: @Composable () -> Unit) {
    val typography = remember { appTypography() }
    MaterialTheme(
        colorScheme = if (dark) DarkScheme else LightScheme,
        typography = typography,
        content = content
    )
}
