package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import com.example.model.Account
import com.example.model.AccountType

// Alvetak Ledger — Human-Optimized Botanical Ledger Palette
// Designed for retinal comfort, WCAG AA/AAA readability, low OLED halation,
// zero red-on-dark chromostereopsis, and colorblind-distinguishable semantics.

// Core Brand & Header Tokens (Calm Botanical Pine & Warm Honey Ochre)
val GnuCashGreen = Color(0xFF236B46)             // Refined Botanical Pine TopBar & Drawer Header (6.2:1 w/ white)
val GnuCashGreenDark = Color(0xFF174B30)         // Deep Forest Pine Anchor
val GnuCashOrange = Color(0xFFDF8F35)            // Warm Honey-Ochre FAB, Active Tab Underline & Focus Accent
val GnuCashRedHeader = Color(0xFFB53D37)         // Dignified Terracotta-Crimson Expense Header (5.4:1 w/ white)

// Warm Pine-Charcoal Dark Surfaces (Reduced OLED Halation & Clear Spatial Hierarchy)
val GnuCashDarkBg = Color(0xFF141816)            // Primary Dark Canvas
val GnuCashDarkDrawer = Color(0xFF1B201D)        // Drawer & Recessed Surface
val GnuCashDarkCard = Color(0xFF232926)          // Account / Transaction Card Surface
val GnuCashDarkCardElevated = Color(0xFF2C332F)  // Elevated Interactive Card / Input
val GnuCashDarkDivider = Color(0xFF343D37)       // Soft Hairline Divider

// Split-Editor Calculator Keycap Palette (Tactile Warm Pine Harmony)
val GnuCashCalcBg = Color(0xFF161A18)
val GnuCashCalcNumber = Color(0xFF282E2A)        // Warm Slate-Pine Number Key
val GnuCashCalcOperator = Color(0xFF4F7A5E)      // Botanical Sage Operator Key (÷ × - +)
val GnuCashCalcUtility = Color(0xFF3E4A3D)       // Muted Moss Utility Key (AC, ⌫)
val GnuCashCalcEquals = Color(0xFF6B8A49)        // Warm Olive-Gold Equals Key (=)

// Semantic Brand & Vault Tokens
val ForestGreenPrimary = Color(0xFF236B46)
val ForestGreenSecondary = Color(0xFF174B30)
val EmeraldLight = Color(0xFF5CD191)
val EmeraldContainer = Color(0xFFD2EEDD)
val OnEmeraldContainer = Color(0xFF0A2A1A)

val DeepVaultDark = Color(0xFF152D20)
val DeepVaultMid = Color(0xFF215239)
val DeepVaultBright = Color(0xFF2D6E4C)

val GoldenCoin = Color(0xFFDF8F35)
val GoldContainer = Color(0xFFFBF0DF)
val GoldShimmer = Color(0xFFF2CFA0)
val AmberAccent = Color(0xFFDF8F35)

// Warm Alabaster Paper Light Mode Surfaces (Low-Glare Ledger Paper)
val BackgroundLight = Color(0xFFF5F4EE)
val SurfaceLight = Color(0xFFFCFBF8)
val SurfaceVariantLight = Color(0xFFECECE4)
val OutlineLight = Color(0xFFD5DBD4)

// Dark Mode Surface Hierarchy
val DarkBackground = GnuCashDarkBg
val DarkSurfaceLowest = Color(0xFF101412)
val DarkSurface = GnuCashDarkDrawer
val DarkSurfaceContainer = GnuCashDarkCard
val DarkSurfaceVariant = Color(0xFF2A312D)
val DarkSurfaceHighest = Color(0xFF363E3A)
val DarkOutline = Color(0xFF525F57)
val DarkOutlineVariant = GnuCashDarkDivider
val DarkPrimary = Color(0xFF5CD191)
val DarkOnPrimary = Color(0xFF062313)

// Perceptually Balanced Semantic Financial Colors
// (Cool-leaning emerald vs warm-leaning coral for strong deuteranopia/protanopia separation)
val IncomeGreen = Color(0xFF4BBF82)              // Balanced Cool Mint-Emerald (positive / inflow)
val ExpenseRed = Color(0xFFE86F68)               // Soft Coral-Rose (zero dark-mode chromostereopsis!)
val TransferBlue = Color(0xFF5DA9E9)             // Calm Cerulean-Sky (info / sync / transfers)
val AssetTeal = Color(0xFF3FB8A9)                // Balanced Seafoam-Teal (assets)
val LiabilityOrange = Color(0xFFE5AB4A)          // Warm Honey-Amber (liabilities)
val EquityPurple = Color(0xFF9F94DE)             // Soft Periwinkle-Violet (equity / capital)

// High-Contrast Adaptive Pairs (used by LocalFinanceColors in Theme.kt)
val IncomeGreenDark = Color(0xFF5CD191)          // 8.1:1 on #232926
val IncomeGreenLight = Color(0xFF1D7A4B)         // 5.3:1 on #FCFBF8
val ExpenseRedDark = Color(0xFFF27A72)           // 6.2:1 on #232926
val ExpenseRedLight = Color(0xFFC43A33)          // 5.5:1 on #FCFBF8
val TransferBlueDark = Color(0xFF6CB4EE)         // 7.2:1 on #232926
val TransferBlueLight = Color(0xFF1C6BB0)        // 5.4:1 on #FCFBF8
val AssetTealDark = Color(0xFF4DC7B8)            // 7.6:1 on #232926
val AssetTealLight = Color(0xFF0E7870)           // 5.2:1 on #FCFBF8
val LiabilityAmberDark = Color(0xFFEDB655)       // 8.8:1 on #232926
val LiabilityAmberLight = Color(0xFFB56812)      // 4.6:1 on #FCFBF8
val EquityVioletDark = Color(0xFFB0A4EC)         // 7.3:1 on #232926
val EquityVioletLight = Color(0xFF5E4BB3)        // 6.3:1 on #FCFBF8
val OnVaultIncomeTint = Color(0xFF9CEAC0)        // Crisp readable mint on dark vault hero cards
val OnVaultExpenseTint = Color(0xFFFBB8B2)       // Crisp readable coral-blush on dark vault hero cards

/**
 * Resolves the GnuCash-style color strip / accent for an [Account].
 * Honors custom `colorHex` imported from GnuCash XML; falls back to human-balanced type hues.
 */
fun resolveAccountAccentColor(account: Account?): Color {
    if (account == null) return GnuCashGreen
    val hex = account.colorHex?.trim()
    if (!hex.isNullOrBlank()) {
        val parsed = runCatching {
            Color(android.graphics.Color.parseColor(if (hex.startsWith("#")) hex else "#$hex"))
        }.getOrNull()
        if (parsed != null) return parsed
    }
    return when (account.type) {
        AccountType.EXPENSE -> ExpenseRed
        AccountType.INCOME -> IncomeGreen
        AccountType.LIABILITY -> LiabilityOrange
        AccountType.EQUITY -> EquityPurple
        AccountType.ASSET -> AssetTeal
    }
}

/**
 * Resolves the TopAppBar background color when drilling into a specific [Account],
 * toned for low-glare readability with crisp white foreground icons and titles.
 */
fun resolveAccountHeaderBarColor(account: Account?): Color {
    if (account == null) return GnuCashGreen
    val hex = account.colorHex?.trim()
    if (!hex.isNullOrBlank()) {
        val parsed = runCatching {
            Color(android.graphics.Color.parseColor(if (hex.startsWith("#")) hex else "#$hex"))
        }.getOrNull()
        // Avoid near-white or near-black custom colors on TopAppBar
        if (parsed != null) {
            val lum = 0.2126f * parsed.red + 0.7152f * parsed.green + 0.0722f * parsed.blue
            if (lum in 0.07f..0.55f) return parsed
        }
    }
    return when (account.type) {
        AccountType.EXPENSE -> GnuCashRedHeader
        AccountType.INCOME -> GnuCashGreen
        AccountType.LIABILITY -> Color(0xFFB5601A)  // Deep Warm Ochre-Rust (5.1:1 w/ white)
        AccountType.EQUITY -> Color(0xFF475C6C)     // Calm Slate-Blue (6.8:1 w/ white)
        AccountType.ASSET -> GnuCashGreen
    }
}

/**
 * Distinct semantic accent color per [AccountType] for Smart Entry suggestion chips,
 * inline quick-pickers, and live preview account badges.
 */
fun accountTypeChipAccent(type: AccountType): Color = when (type) {
    AccountType.ASSET -> AssetTeal
    AccountType.LIABILITY -> LiabilityOrange
    AccountType.EXPENSE -> ExpenseRed
    AccountType.INCOME -> IncomeGreen
    AccountType.EQUITY -> EquityPurple
}

/**
 * High-contrast solid fill (WCAG AA with white foreground text) for the leftmost
 * Enter-armed account chip in Smart Entry, preserving each [AccountType]'s color identity.
 */
fun accountTypeChipPrimaryFill(type: AccountType): Color = when (type) {
    AccountType.ASSET -> Color(0xFF0E746C)      // Deep Calm Teal
    AccountType.LIABILITY -> Color(0xFFB55D18)  // Deep Burnt Ochre
    AccountType.EXPENSE -> Color(0xFFB53D37)    // Deep Terracotta Crimson
    AccountType.INCOME -> GnuCashGreen          // Deep Botanical Pine
    AccountType.EQUITY -> Color(0xFF5647A8)     // Deep Indigo-Violet
}
