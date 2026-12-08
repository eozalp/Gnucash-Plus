package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import com.example.model.Account
import com.example.model.AccountType

// Alvetak Ledger — Classic GnuCash Android Dark Charcoal, Forest Green & Amber Orange Palette

// Core GnuCash Brand & Accent Tokens
val GnuCashGreen = Color(0xFF2E7D32)             // Classic GnuCash TopBar & Drawer Header Green
val GnuCashGreenDark = Color(0xFF1B5E20)         // Deep GnuCash Forest Green
val GnuCashOrange = Color(0xFFFF9800)            // Classic GnuCash FAB, Active Tab Underline & Accent
val GnuCashRedHeader = Color(0xFFE51C23)         // Classic GnuCash Expense Account Header Red

// GnuCash Dark Charcoal Surfaces (Exact Screenshot Fidelity)
val GnuCashDarkBg = Color(0xFF1C1C1C)            // Main Dark Canvas
val GnuCashDarkDrawer = Color(0xFF262626)        // Drawer & Recessed Surface
val GnuCashDarkCard = Color(0xFF2E2E2E)          // Flat Account / Transaction Card
val GnuCashDarkCardElevated = Color(0xFF383838)  // Elevated Interactive Card / Input
val GnuCashDarkDivider = Color(0xFF3E3E3E)       // Crisp Hairline Divider

// GnuCash Split-Editor Calculator Keycap Palette
val GnuCashCalcBg = Color(0xFF1E1E1E)
val GnuCashCalcNumber = Color(0xFF30332E)        // Pill Number / Paren Key
val GnuCashCalcOperator = Color(0xFF6B8B6E)      // Sage Green Operator Key (÷ × - +)
val GnuCashCalcUtility = Color(0xFF4C543E)       // Olive Utility Key (AC, ⌫)
val GnuCashCalcEquals = Color(0xFF7B8B47)        // Olive-Gold Equals Key (=)

// Legacy Semantic Aliases (retained for Reports, Charts, Scheduled, Settings compatibility)
val ForestGreenPrimary = Color(0xFF2E7D32)
val ForestGreenSecondary = Color(0xFF1B5E20)
val EmeraldLight = Color(0xFF4CAF50)
val EmeraldContainer = Color(0xFFC8E6C9)
val OnEmeraldContainer = Color(0xFF0A2E12)

val DeepVaultDark = Color(0xFF1B3A24)
val DeepVaultMid = Color(0xFF2E6B38)
val DeepVaultBright = Color(0xFF388E3C)

val GoldenCoin = Color(0xFFFF9800)
val GoldContainer = Color(0xFFFFF3E0)
val GoldShimmer = Color(0xFFFFCC80)
val AmberAccent = Color(0xFFFF9800)

// Crisp Light Mode Canvas
val BackgroundLight = Color(0xFFF2F2F2)
val SurfaceLight = Color(0xFFFFFFFF)
val SurfaceVariantLight = Color(0xFFEAEAEA)
val OutlineLight = Color(0xFFD6D6D6)

// Dark Mode Tokens (Warm Charcoal Neutral Hierarchy)
val DarkBackground = GnuCashDarkBg
val DarkSurfaceLowest = Color(0xFF161616)
val DarkSurface = GnuCashDarkDrawer
val DarkSurfaceContainer = GnuCashDarkCard
val DarkSurfaceVariant = Color(0xFF333333)
val DarkSurfaceHighest = Color(0xFF404040)
val DarkOutline = Color(0xFF4E4E4E)
val DarkOutlineVariant = GnuCashDarkDivider
val DarkPrimary = Color(0xFF4CAF50)
val DarkOnPrimary = Color(0xFF0B240E)

// Semantic Financial Colors (Exact GnuCash Green / Red)
val IncomeGreen = Color(0xFF4CAF50)              // Positive / Inflow / Expense Debit Green
val ExpenseRed = Color(0xFFE53935)               // Negative / Outflow / Red Balance
val TransferBlue = Color(0xFF42A5F5)             // Info / Date Accent
val AssetTeal = Color(0xFF26A69A)                // Asset Accent
val LiabilityOrange = Color(0xFFFFB300)          // Liability Strip Amber
val EquityPurple = Color(0xFFB0BEC5)             // Equity / Capital Neutral Strip

/**
 * Resolves the GnuCash-style color strip / header accent for an [Account].
 * Honors custom `colorHex` imported from GnuCash XML; falls back to crisp GnuCash type hues.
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
        AccountType.EXPENSE -> GnuCashRedHeader
        AccountType.INCOME -> IncomeGreen
        AccountType.LIABILITY -> LiabilityOrange
        AccountType.EQUITY -> Color(0xFF90A4AE)
        AccountType.ASSET -> Color(0xFFCFD8DC)
    }
}

/**
 * Resolves the TopAppBar background color when drilling into a specific [Account],
 * matching GnuCash Android's dynamic account-colored app bar.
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
            if (lum in 0.08f..0.72f) return parsed
        }
    }
    return when (account.type) {
        AccountType.EXPENSE -> GnuCashRedHeader
        AccountType.INCOME -> GnuCashGreen
        AccountType.LIABILITY -> Color(0xFFE65100)
        AccountType.EQUITY -> Color(0xFF455A64)
        AccountType.ASSET -> GnuCashGreen
    }
}

/**
 * Distinct semantic accent color per [AccountType] for Smart Entry suggestion chips,
 * inline quick-pickers, and live preview account badges.
 */
fun accountTypeChipAccent(type: AccountType): Color = when (type) {
    AccountType.ASSET -> AssetTeal              // Teal (Cash, Bank, Assets)
    AccountType.LIABILITY -> LiabilityOrange    // Amber/Orange (Credit Cards, Debts)
    AccountType.EXPENSE -> ExpenseRed           // Crisp Red (Expenses)
    AccountType.INCOME -> IncomeGreen           // Emerald Green (Income)
    AccountType.EQUITY -> Color(0xFF9575CD)     // Soft Violet (Equity / Opening Balances)
}

/**
 * High-contrast solid fill (WCAG AA with white foreground text) for the leftmost
 * Enter-armed account chip in Smart Entry, preserving each [AccountType]'s color identity.
 */
fun accountTypeChipPrimaryFill(type: AccountType): Color = when (type) {
    AccountType.ASSET -> Color(0xFF00796B)      // Deep Teal
    AccountType.LIABILITY -> Color(0xFFD84315)  // Deep Burnt Orange
    AccountType.EXPENSE -> Color(0xFFC62828)    // Deep Red
    AccountType.INCOME -> GnuCashGreen          // Deep Forest Green
    AccountType.EQUITY -> Color(0xFF5E35B1)     // Deep Violet
}

