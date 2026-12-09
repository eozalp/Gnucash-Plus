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

    const val MICROS_PER_MAJOR = 1_000_000L
    const val MICROS_PER_CENT = 10_000L

    private val DEFAULT_TR_LOCALE: Locale = Locale.forLanguageTag("tr-TR")

    private val numberFormatCache = object : ThreadLocal<HashMap<String, NumberFormat>>() {
        override fun initialValue(): HashMap<String, NumberFormat> = HashMap(8)
    }

    private val dateFormatCache = object : ThreadLocal<HashMap<String, SimpleDateFormat>>() {
        override fun initialValue(): HashMap<String, SimpleDateFormat> = HashMap(8)
    }

    private fun cachedNumberFormat(locale: Locale, maxFractionDigits: Int): NumberFormat {
        val key = "${locale.toLanguageTag()}_$maxFractionDigits"
        val map = numberFormatCache.get()!!
        return map.getOrPut(key) {
            NumberFormat.getNumberInstance(locale).apply {
                minimumFractionDigits = 2
                maximumFractionDigits = maxFractionDigits
            }
        }
    }

    private fun cachedDateFormat(pattern: String, locale: Locale): SimpleDateFormat {
        val key = "$pattern|${locale.toLanguageTag()}"
        val map = dateFormatCache.get()!!
        return map.getOrPut(key) { SimpleDateFormat(pattern, locale) }
    }

    fun centsToMicros(cents: Long): Long = cents * MICROS_PER_CENT

    fun microsToCents(micros: Long): Long {
        if (micros % MICROS_PER_CENT == 0L) return micros / MICROS_PER_CENT
        return (micros.toDouble() / MICROS_PER_CENT.toDouble()).roundToLong()
    }

    /**
     * Returns true for high-value commodities/currencies (e.g. ALT, XAU, BTC) where
     * 2 decimal places cannot represent 1 kuruş/cent accurately.
     */
    fun needsHighPrecision(currencyCode: String, ratesToTry: Map<String, Double> = emptyMap()): Boolean {
        val code = currencyCode.trim().uppercase(Locale.US)
        if (code == "XAU" || code == "XAG" || code == "XPT" || code == "XPD" || code == "BTC" || code == "ETH") {
            return true
        }
        val rate = ratesToTry[code] ?: SupportedCurrencies.byCode(code).defaultRateToTry
        return rate >= 200.0
    }

    fun formatCents(
        cents: Long,
        currencyCodeOrSymbol: String = SupportedCurrencies.DEFAULT_CODE,
        locale: Locale = DEFAULT_TR_LOCALE
    ): String {
        return formatMicros(cents * MICROS_PER_CENT, currencyCodeOrSymbol, locale)
    }

    /**
     * Formats micro-units (1 major unit = 1,000,000 micros).
     * Uses standard 2 decimal places when exact to cents (e.g. ₺100,00), and expands up to
     * 6 decimal places automatically when sub-cent precision is present (e.g. ALT 0,016129).
     */
    fun formatMicros(
        micros: Long,
        currencyCodeOrSymbol: String = SupportedCurrencies.DEFAULT_CODE,
        locale: Locale = DEFAULT_TR_LOCALE
    ): String {
        val symbol = if (isCurrencyCodeToken(currencyCodeOrSymbol)) {
            SupportedCurrencies.symbolFor(currencyCodeOrSymbol)
        } else {
            currencyCodeOrSymbol
        }
        val absMicros = abs(micros)
        val major = absMicros / MICROS_PER_MAJOR.toDouble()
        val maxFrac = if ((absMicros % MICROS_PER_CENT) != 0L) 6 else 2
        val formattedNumber = cachedNumberFormat(locale, maxFrac).format(major)
        return if (micros < 0L) "-$symbol$formattedNumber" else "$symbol$formattedNumber"
    }

    private fun isCurrencyCodeToken(value: String): Boolean {
        val len = value.length
        if (len !in 2..12) return false
        for (i in 0 until len) {
            val ch = value[i]
            if (!ch.isLetterOrDigit() && ch != '_' && ch != '-') return false
        }
        return true
    }

    /**
     * Formats a micro-unit amount as a clean dot-decimal input string for editor fields.
     * Standard fiat currencies snap to 2 decimal places (cents) so round-trips like
     * 100 TRY -> 0.016129 ALT -> 99.9998 TRY cleanly display as "100".
     */
    fun formatEditableMicros(
        micros: Long,
        currencyCode: String,
        ratesToTry: Map<String, Double> = emptyMap()
    ): String {
        val absMicros = abs(micros)
        if (absMicros == 0L) return ""
        val effectiveMicros = if (needsHighPrecision(currencyCode, ratesToTry)) {
            absMicros
        } else {
            microsToCents(absMicros) * MICROS_PER_CENT
        }
        if (effectiveMicros == 0L) return ""
        val major = effectiveMicros / MICROS_PER_MAJOR
        val frac = effectiveMicros % MICROS_PER_MAJOR
        if (frac == 0L) return major.toString()
        val fracStr = frac.toString().padStart(6, '0').trimEnd('0')
        return "$major.$fracStr"
    }

    /**
     * Converts micro-units (1 major unit = 1,000,000 micros) from [fromCurrency] to [toCurrency]
     * using [ratesToTry] where each entry represents how many TRY equal 1 unit of that currency.
     */
    fun convertMicros(
        amountMicros: Long,
        fromCurrency: String,
        toCurrency: String,
        ratesToTry: Map<String, Double>
    ): Long {
        if (fromCurrency.equals(toCurrency, ignoreCase = true) || amountMicros == 0L) {
            return amountMicros
        }
        val fromRate = ratesToTry[fromCurrency.uppercase(Locale.US)]
            ?: SupportedCurrencies.byCode(fromCurrency).defaultRateToTry
        val toRate = ratesToTry[toCurrency.uppercase(Locale.US)]
            ?: SupportedCurrencies.byCode(toCurrency).defaultRateToTry
        if (toRate <= 0.0) return amountMicros
        val inTry = amountMicros.toDouble() * fromRate
        return (inTry / toRate).roundToLong()
    }

    /**
     * Converts micro-units directly to target cents (1/100) in a single rounding step.
     */
    fun convertMicrosToCents(
        amountMicros: Long,
        fromCurrency: String,
        toCurrency: String,
        ratesToTry: Map<String, Double>
    ): Long {
        if (amountMicros == 0L) return 0L
        if (fromCurrency.equals(toCurrency, ignoreCase = true)) {
            return microsToCents(amountMicros)
        }
        val fromRate = ratesToTry[fromCurrency.uppercase(Locale.US)]
            ?: SupportedCurrencies.byCode(fromCurrency).defaultRateToTry
        val toRate = ratesToTry[toCurrency.uppercase(Locale.US)]
            ?: SupportedCurrencies.byCode(toCurrency).defaultRateToTry
        if (toRate <= 0.0) return microsToCents(amountMicros)
        val inTryCents = (amountMicros.toDouble() / MICROS_PER_CENT.toDouble()) * fromRate
        return (inTryCents / toRate).roundToLong()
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
        val fromRate = ratesToTry[fromCurrency.uppercase(Locale.US)]
            ?: SupportedCurrencies.byCode(fromCurrency).defaultRateToTry
        val toRate = ratesToTry[toCurrency.uppercase(Locale.US)]
            ?: SupportedCurrencies.byCode(toCurrency).defaultRateToTry
        if (toRate <= 0.0) return amountCents
        val inTry = amountCents.toDouble() * fromRate
        return (inTry / toRate).roundToLong()
    }

    /**
     * Returns how many units of [anchorCurrency] equal 1 unit of [currencyCode].
     * Example: if 1 USD = 35 TRY and 1 EUR = 38.5 TRY, rateRelativeTo("EUR", "USD") = 1.10.
     */
    fun rateRelativeTo(
        currencyCode: String,
        anchorCurrency: String,
        ratesToTry: Map<String, Double>
    ): Double {
        if (currencyCode.equals(anchorCurrency, ignoreCase = true)) return 1.0
        val currRate = ratesToTry[currencyCode.uppercase(Locale.US)]
            ?: SupportedCurrencies.byCode(currencyCode).defaultRateToTry
        val anchorRate = ratesToTry[anchorCurrency.uppercase(Locale.US)]
            ?: SupportedCurrencies.byCode(anchorCurrency).defaultRateToTry
        if (anchorRate <= 0.0) return currRate
        return currRate / anchorRate
    }

    /**
     * Converts a user-entered rate "1 [currencyCode] = [rateInAnchor] [anchorCurrency]"
     * into the internal TRY-anchored rate table value.
     */
    fun convertRelativeRateToTry(
        rateInAnchor: Double,
        anchorCurrency: String,
        ratesToTry: Map<String, Double>
    ): Double {
        if (!rateInAnchor.isFinite() || rateInAnchor <= 0.0) return 1.0
        if (anchorCurrency.equals("TRY", ignoreCase = true)) return rateInAnchor
        val anchorRateToTry = ratesToTry[anchorCurrency.uppercase(Locale.US)]
            ?: SupportedCurrencies.byCode(anchorCurrency).defaultRateToTry
        return rateInAnchor * anchorRateToTry
    }

    fun formatRate(
        rate: Double,
        anchorCurrency: String,
        locale: Locale = DEFAULT_TR_LOCALE
    ): String {
        val sym = SupportedCurrencies.symbolFor(anchorCurrency)
        val pattern = when {
            rate < 0.01 -> "%.6f"
            rate < 1.0 -> "%.4f"
            else -> "%.2f"
        }
        return "$sym${String.format(locale, pattern, rate)}"
    }

    fun formatDate(timestamp: Long, locale: Locale = Locale.getDefault()): String {
        return cachedDateFormat("dd MMM yyyy", locale).format(Date(timestamp))
    }

    fun formatDateTime(timestamp: Long, locale: Locale = Locale.getDefault()): String {
        return cachedDateFormat("dd MMM yyyy · HH:mm", locale).format(Date(timestamp))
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
