package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val LocalHideBalances = compositionLocalOf { false }

fun String.maskIfPrivate(hidden: Boolean): String = if (hidden) "••••" else this

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF4CAF50),
    onPrimary = Color(0xFF062109),
    primaryContainer = Color(0xFF1D3F22),
    onPrimaryContainer = Color(0xFFC8E6C9),
    secondary = Color(0xFF81C784),
    onSecondary = Color(0xFF0B240E),
    secondaryContainer = Color(0xFF1F3824),
    onSecondaryContainer = Color(0xFFC8E6C9),
    tertiary = TransferBlue,
    onTertiary = Color(0xFF042536),
    tertiaryContainer = Color(0xFF0E2C3F),
    onTertiaryContainer = Color(0xFFBAE6FD),
    background = Color(0xFF161817),
    onBackground = Color(0xFFECEFED),
    surface = Color(0xFF1D201E),
    onSurface = Color(0xFFECEFED),
    surfaceVariant = Color(0xFF2B2F2C),
    onSurfaceVariant = Color(0xFFA8B0AA),
    surfaceContainerLowest = Color(0xFF121413),
    surfaceContainerLow = Color(0xFF1E211F),
    surfaceContainer = Color(0xFF2A2D2B),
    surfaceContainerHigh = Color(0xFF333734),
    surfaceContainerHighest = Color(0xFF3C413E),
    outline = Color(0xFF525A54),
    outlineVariant = Color(0xFF363C38),
    inverseSurface = Color(0xFFE6ECE7),
    inverseOnSurface = Color(0xFF191D1A),
    inversePrimary = GnuCashGreen,
    error = ExpenseRed,
    onError = Color.White,
    errorContainer = Color(0xFF4A1818),
    onErrorContainer = Color(0xFFFFCDD2)
)

private val LightColorScheme = lightColorScheme(
    primary = GnuCashGreen,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD7EED9),
    onPrimaryContainer = Color(0xFF0A2E12),
    secondary = Color(0xFF388E3C),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCEEDC),
    onSecondaryContainer = Color(0xFF0E3314),
    tertiary = Color(0xFF0284C7),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE0F2FE),
    onTertiaryContainer = Color(0xFF0C4A6E),
    background = Color(0xFFF3F5F3),
    onBackground = Color(0xFF161A17),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF161A17),
    surfaceVariant = Color(0xFFE9EEE9),
    onSurfaceVariant = Color(0xFF566058),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F9F7),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFEEF2EE),
    surfaceContainerHighest = Color(0xFFE4EAE4),
    outline = Color(0xFFB5BEB6),
    outlineVariant = Color(0xFFD8E0D9),
    inverseSurface = Color(0xFF232824),
    inverseOnSurface = Color(0xFFECEFED),
    inversePrimary = Color(0xFF81C784),
    error = Color(0xFFD32F2F),
    onError = Color.White,
    errorContainer = Color(0xFFFFCDD2),
    onErrorContainer = Color(0xFF7F1D1D)
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content
    )
}
