package com.coffeedar.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val Cafe = Color(0xFF6F4E37)
private val CafeClaro = Color(0xFFB08968)
private val Creme = Color(0xFFFAF3E9)
private val Caramelo = Color(0xFFC98B2E)

private val LightColors = lightColorScheme(
    primary = Cafe,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEADBC8),
    onPrimaryContainer = Color(0xFF3B2A1D),
    secondary = Caramelo,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF6E4C4),
    onSecondaryContainer = Color(0xFF4A3410),
    background = Creme,
    onBackground = Color(0xFF241A12),
    surface = Color(0xFFFFFBF5),
    onSurface = Color(0xFF241A12),
    surfaceVariant = Color(0xFFEFE2D3),
    onSurfaceVariant = Color(0xFF52443A),
    outline = Color(0xFFB0A093),
)

private val DarkColors = darkColorScheme(
    primary = CafeClaro,
    onPrimary = Color(0xFF33210F),
    primaryContainer = Color(0xFF52381F),
    onPrimaryContainer = Color(0xFFF2DEC9),
    secondary = Color(0xFFE0B872),
    onSecondary = Color(0xFF3F2E0A),
    secondaryContainer = Color(0xFF5A4416),
    onSecondaryContainer = Color(0xFFFBE3B8),
    background = Color(0xFF17120E),
    onBackground = Color(0xFFEDE0D4),
    surface = Color(0xFF1F1813),
    onSurface = Color(0xFFEDE0D4),
    surfaceVariant = Color(0xFF3B302A),
    onSurfaceVariant = Color(0xFFD6C6B8),
    outline = Color(0xFF8A7A6D),
)

private val CoffeedarTypography = Typography(
    headlineSmall = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 21.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun CoffeedarTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = CoffeedarTypography,
        content = content,
    )
}
