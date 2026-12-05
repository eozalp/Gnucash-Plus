package com.example.ui.util

import androidx.compose.ui.graphics.Color
import com.example.model.AccountType
import com.example.model.SupportedCurrencies
import com.example.ui.theme.AssetTeal
import com.example.ui.theme.EquityPurple
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.LiabilityOrange
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

object CurrencyUtils {

    fun formatCents(
        cents: Long,
        currencyCodeOrSymbol: String = SupportedCurrencies.DEFAULT_CODE,
        locale: Locale = Locale("tr", "TR")
    ): String {
        val symbol = if (currencyCodeOrSymbol.length in 2..12 && currencyCodeOrSymbol.all { it.isLetterOrDigit() || it == '_' || it == '-' }) {
            SupportedCurrencies.symbolFor(currencyCodeOrSymbol)
        } else {
            currencyCodeOrSymbol
        }
        val absCents = abs(cents)
        val major = absCents / 100.0
        val formatter = NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
        val formatted = "$symbol${formatter.format(major)}"
        return if (cents < 0) "-$formatted" else formatted
    }

    /**
     * Converts minor units (cents/kuruş) from [fromCurrency] to [toCurrency] using [ratesToTry] map
     * where each entry represents how many TRY equal 1 unit of that currency.
     */
    fun convertCents(
        amountCents: Long,
        fromCurrency: String,
        toCurrency: String,
        ratesToTry: Map<String, Double>
    ): Long {
        if (fromCurrency.equals(toCurrency, ignoreCase = true) || amountCents == 0L) {
            return amountCents
        }
        val fromRate = ratesToTry[fromCurrency.uppercase()]
            ?: SupportedCurrencies.byCode(fromCurrency).defaultRateToTry
        val toRate = ratesToTry[toCurrency.uppercase()]
            ?: SupportedCurrencies.byCode(toCurrency).defaultRateToTry
        if (toRate <= 0.0) return amountCents
        val inTry = amountCents.toDouble() * fromRate
        return (inTry / toRate).roundToLong()
    }

    fun formatDate(timestamp: Long, locale: Locale = Locale.getDefault()): String {
        val sdf = SimpleDateFormat("dd MMM yyyy", locale)
        return sdf.format(Date(timestamp))
    }

    fun formatDateTime(timestamp: Long, locale: Locale = Locale.getDefault()): String {
        val sdf = SimpleDateFormat("dd MMM yyyy · HH:mm", locale)
        return sdf.format(Date(timestamp))
    }

    fun getAccountTypeColor(type: AccountType): Color {
        return when (type) {
            AccountType.ASSET -> AssetTeal
            AccountType.LIABILITY -> LiabilityOrange
            AccountType.INCOME -> IncomeGreen
            AccountType.EXPENSE -> ExpenseRed
            AccountType.EQUITY -> EquityPurple
        }
    }
}
