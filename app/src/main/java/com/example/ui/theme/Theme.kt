package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val LocalHideBalances = compositionLocalOf { false }

fun String.maskIfPrivate(hidden: Boolean): String = if (hidden) "••••" else this

/**
 * Theme-adaptive semantic financial colors guaranteeing WCAG AA/AAA text contrast
 * in both Dark Mode (high-luminance pastel-vivid, zero chromostereopsis) and
 * Light Mode (rich ink-depth tones on warm alabaster paper).
 */
@Immutable
data class FinanceColors(
    val income: Color,
    val expense: Color,
    val transfer: Color,
    val asset: Color,
    val liability: Color,
    val equity: Color,
    val warning: Color,
    val accent: Color,
    val onDarkCardIncome: Color = OnVaultIncomeTint,
    val onDarkCardExpense: Color = OnVaultExpenseTint
)

private val DarkFinanceColors = FinanceColors(
    income = IncomeGreenDark,
    expense = ExpenseRedDark,
    transfer = TransferBlueDark,
    asset = AssetTealDark,
    liability = LiabilityAmberDark,
    equity = EquityVioletDark,
    warning = LiabilityAmberDark,
    accent = GnuCashOrange
)

private val LightFinanceColors = FinanceColors(
    income = IncomeGreenLight,
    expense = ExpenseRedLight,
    transfer = TransferBlueLight,
    asset = AssetTealLight,
    liability = LiabilityAmberLight,
    equity = EquityVioletLight,
    warning = LiabilityAmberLight,
    accent = Color(0xFFC4731B)
)

val LocalFinanceColors = staticCompositionLocalOf { DarkFinanceColors }

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF5CD191),
    onPrimary = Color(0xFF062313),
    primaryContainer = Color(0xFF193C28),
    onPrimaryContainer = Color(0xFFD0F0DC),
    secondary = Color(0xFF8AD6A9),
    onSecondary = Color(0xFF0B2818),
    secondaryContainer = Color(0xFF1E3729),
    onSecondaryContainer = Color(0xFFD0F0DC),
    tertiary = TransferBlueDark,
    onTertiary = Color(0xFF062336),
    tertiaryContainer = Color(0xFF122F44),
    onTertiaryContainer = Color(0xFFC8E6FB),
    background = Color(0xFF141816),
    onBackground = Color(0xFFE6ECE8),
    surface = Color(0xFF1B201D),
    onSurface = Color(0xFFE6ECE8),
    surfaceVariant = Color(0xFF2A312D),
    onSurfaceVariant = Color(0xFFA3B0A8),
    surfaceContainerLowest = Color(0xFF101412),
    surfaceContainerLow = Color(0xFF1B201D),
    surfaceContainer = Color(0xFF232926),
    surfaceContainerHigh = Color(0xFF2C332F),
    surfaceContainerHighest = Color(0xFF363E3A),
    outline = Color(0xFF525F57),
    outlineVariant = Color(0xFF343D37),
    inverseSurface = Color(0xFFE5EBE7),
    inverseOnSurface = Color(0xFF181D1A),
    inversePrimary = GnuCashGreen,
    error = ExpenseRedDark,
    onError = Color(0xFF380907),
    errorContainer = Color(0xFF4D1E1C),
    onErrorContainer = Color(0xFFFFD6D3)
)

private val LightColorScheme = lightColorScheme(
    primary = GnuCashGreen,
    onPrimary = Color(0xFFFCFBF8),
    primaryContainer = Color(0xFFD2EEDD),
    onPrimaryContainer = Color(0xFF0A2A1A),
    secondary = Color(0xFF327A54),
    onSecondary = Color(0xFFFCFBF8),
    secondaryContainer = Color(0xFFDCEEE2),
    onSecondaryContainer = Color(0xFF0E301D),
    tertiary = TransferBlueLight,
    onTertiary = Color(0xFFFCFBF8),
    tertiaryContainer = Color(0xFFDCEEFB),
    onTertiaryContainer = Color(0xFF0C385E),
    background = BackgroundLight,
    onBackground = Color(0xFF18201B),
    surface = SurfaceLight,
    onSurface = Color(0xFF18201B),
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = Color(0xFF536058),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8F7F2),
    surfaceContainer = SurfaceLight,
    surfaceContainerHigh = Color(0xFFECECE4),
    surfaceContainerHighest = Color(0xFFE3E4DA),
    outline = Color(0xFFAEB7B0),
    outlineVariant = Color(0xFFD7DCD5),
    inverseSurface = Color(0xFF222824),
    inverseOnSurface = Color(0xFFE8EDE9),
    inversePrimary = Color(0xFF7CD9A6),
    error = ExpenseRedLight,
    onError = Color(0xFFFCFBF8),
    errorContainer = Color(0xFFFBDAD7),
    onErrorContainer = Color(0xFF6B1814)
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
    val financeColors = if (darkTheme) DarkFinanceColors else LightFinanceColors

    CompositionLocalProvider(LocalFinanceColors provides financeColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = AppShapes,
            content = content
        )
    }
}
