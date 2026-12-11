package com.example.model

import androidx.compose.runtime.Immutable

enum class AccountType(val displayName: String, val normalBalance: BalanceSide) {
    ASSET("Assets", BalanceSide.DEBIT),
    LIABILITY("Liabilities", BalanceSide.CREDIT),
    INCOME("Income", BalanceSide.CREDIT),
    EXPENSE("Expenses", BalanceSide.DEBIT),
    EQUITY("Equity", BalanceSide.CREDIT)
}

enum class BalanceSide {
    DEBIT,
    CREDIT
}

enum class SplitType {
    DEBIT,
    CREDIT
}

enum class RecurrenceFrequency(val displayName: String, val approxDays: Int) {
    DAILY("Daily", 1),
    WEEKLY("Weekly", 7),
    BIWEEKLY("Bi-Weekly", 14),
    MONTHLY("Monthly", 30),
    YEARLY("Yearly", 365);

    /**
     * Advances [anchorMs] using true Gregorian calendar rules so monthly/yearly schedules
     * preserve their calendar day instead of drifting by 30/365-day approximations.
     */
    fun nextRunDateFrom(anchorMs: Long, preferredDayOfMonth: Int? = null): Long {
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = anchorMs }
        when (this) {
            DAILY -> cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
            WEEKLY -> cal.add(java.util.Calendar.WEEK_OF_YEAR, 1)
            BIWEEKLY -> cal.add(java.util.Calendar.WEEK_OF_YEAR, 2)
            MONTHLY -> {
                val targetDay = preferredDayOfMonth ?: cal.get(java.util.Calendar.DAY_OF_MONTH)
                cal.set(java.util.Calendar.DAY_OF_MONTH, 1)
                cal.add(java.util.Calendar.MONTH, 1)
                cal.set(
                    java.util.Calendar.DAY_OF_MONTH,
                    minOf(targetDay, cal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH))
                )
            }
            YEARLY -> {
                val targetDay = preferredDayOfMonth ?: cal.get(java.util.Calendar.DAY_OF_MONTH)
                cal.set(java.util.Calendar.DAY_OF_MONTH, 1)
                cal.add(java.util.Calendar.YEAR, 1)
                cal.set(
                    java.util.Calendar.DAY_OF_MONTH,
                    minOf(targetDay, cal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH))
                )
            }
        }
        return cal.timeInMillis
    }
}

enum class VoiceMemoStatus {
    PENDING,
    PROCESSED,
    FAILED
}

@Immutable
data class CurrencyInfo(
    val code: String,
    val symbol: String,
    val nameTr: String,
    val nameEn: String,
    val defaultRateToTry: Double,
    val isCustom: Boolean = false,
    val commoditySpace: String = "CURRENCY"
)

object SupportedCurrencies {
    val BUILT_IN: List<CurrencyInfo> = listOf(
        CurrencyInfo("TRY", "₺", "Türk Lirası", "Turkish Lira", 1.0),
        CurrencyInfo("USD", "$", "ABD Doları", "US Dollar", 34.50),
        CurrencyInfo("EUR", "€", "Euro", "Euro", 37.20),
        CurrencyInfo("GBP", "£", "İngiliz Sterlini", "British Pound", 43.80),
        CurrencyInfo("CHF", "CHF ", "İsviçre Frangı", "Swiss Franc", 39.10),
        CurrencyInfo("XAU", "gr ", "Gram Altın", "Gold (Gram)", 3050.00)
    )

    private val ISO_4217_CODES: Set<String> = setOf(
        "TRY", "USD", "EUR", "GBP", "CHF", "JPY", "CAD", "AUD", "NZD", "CNY", "HKD", "SGD",
        "SEK", "NOK", "DKK", "PLN", "CZK", "HUF", "RON", "BGN", "RUB", "UAH", "SAR", "AED",
        "QAR", "KWD", "BHD", "OMR", "ILS", "EGP", "INR", "KRW", "MXN", "BRL", "ARS", "CLP",
        "COP", "ZAR", "AZN", "GEL", "KZT", "THB", "MYR", "IDR", "PHP", "VND", "TWD", "PKR",
        "XAU", "XAG", "XPT", "XPD"
    )

    private val SANITIZE_REGEX = Regex("""[^A-Z0-9_-]""")

    private class CurrencyLookupSnapshot(
        val custom: List<CurrencyInfo>,
        val all: List<CurrencyInfo>,
        val byCodeUpper: Map<String, CurrencyInfo>,
        val codeBySymbolUpper: Map<String, String>
    )

    private fun buildSnapshot(custom: List<CurrencyInfo>): CurrencyLookupSnapshot {
        val combined = if (custom.isEmpty()) BUILT_IN else ArrayList<CurrencyInfo>(BUILT_IN.size + custom.size).apply {
            addAll(BUILT_IN)
            addAll(custom)
        }
        val byCode = HashMap<String, CurrencyInfo>(combined.size * 2)
        val bySym = HashMap<String, String>(combined.size * 2)
        for (info in combined) {
            val codeUp = info.code.uppercase(java.util.Locale.US)
            byCode[codeUp] = info
            val symUp = info.symbol.trim().uppercase(java.util.Locale.US)
            if (symUp.isNotEmpty() && symUp !in bySym) {
                bySym[symUp] = info.code
            }
        }
        return CurrencyLookupSnapshot(custom, combined, byCode, bySym)
    }

    @Volatile
    private var snapshot: CurrencyLookupSnapshot = buildSnapshot(emptyList())

    val ALL: List<CurrencyInfo>
        get() = snapshot.all

    val DEFAULT_CODE = "TRY"

    fun setCustomCurrencies(list: List<CurrencyInfo>) {
        val builtInCodes = BUILT_IN.map { it.code }.toHashSet()
        val cleaned = list
            .map {
                val cleanCode = sanitizeCode(it.code)
                it.copy(
                    code = cleanCode,
                    isCustom = true,
                    commoditySpace = if (isIso4217(cleanCode)) "CURRENCY" else "USER"
                )
            }
            .filter { it.code.isNotBlank() && it.code !in builtInCodes }
            .distinctBy { it.code }
        snapshot = buildSnapshot(cleaned)
    }

    fun getCustomCurrencies(): List<CurrencyInfo> = snapshot.custom

    fun isIso4217(code: String?): Boolean =
        !code.isNullOrBlank() && code.trim().uppercase(java.util.Locale.US) in ISO_4217_CODES

    fun commoditySpaceFor(code: String?): String {
        val clean = code?.trim()?.uppercase(java.util.Locale.US).orEmpty()
        return if (isIso4217(clean)) "CURRENCY" else "USER"
    }

    fun sanitizeCode(raw: String?): String {
        return (raw ?: "")
            .trim()
            .uppercase(java.util.Locale.US)
            .replace(SANITIZE_REGEX, "")
            .take(10)
    }

    fun byCode(code: String?): CurrencyInfo {
        val clean = code?.trim()
        if (clean.isNullOrEmpty()) return BUILT_IN.first()
        val upper = clean.uppercase(java.util.Locale.US)
        snapshot.byCodeUpper[upper]?.let { return it }
        return CurrencyInfo(
            code = upper,
            symbol = "$upper ",
            nameTr = upper,
            nameEn = upper,
            defaultRateToTry = 1.0,
            isCustom = true,
            commoditySpace = if (upper in ISO_4217_CODES) "CURRENCY" else "USER"
        )
    }

    fun symbolFor(code: String?): String {
        val cleaned = code?.trim()
        if (cleaned.isNullOrEmpty()) return BUILT_IN.first().symbol
        val upper = cleaned.uppercase(java.util.Locale.US)
        return snapshot.byCodeUpper[upper]?.symbol ?: "$upper "
    }

    fun normalizeCode(raw: String?): String {
        val cleaned = raw?.trim()?.uppercase(java.util.Locale.US) ?: return DEFAULT_CODE
        if (cleaned.isEmpty()) return DEFAULT_CODE
        val snap = snapshot
        snap.byCodeUpper[cleaned]?.let { return it.code }
        snap.codeBySymbolUpper[cleaned]?.let { return it }
        return when (cleaned) {
            "TL", "₺", "TRY", "TURKISH LIRA", "TÜRK LİRASI", "LİRA", "LIRA" -> "TRY"
            "$", "USD", "DOLLAR", "DOLAR", "US DOLLAR" -> "USD"
            "€", "EUR", "EURO", "AVRO" -> "EUR"
            "£", "GBP", "POUND", "STERLIN", "STERLİN" -> "GBP"
            "CHF", "FRANC", "FRANK" -> "CHF"
            "XAU", "GOLD", "ALTIN", "GR", "GRAM" -> "XAU"
            else -> DEFAULT_CODE
        }
    }
}

@Immutable
data class ExchangeRate(
    val currencyCode: String,
    val rateToTry: Double,
    val updatedAt: Long = System.currentTimeMillis()
)

@Immutable
data class Account(
    val id: String,
    val name: String,
    val type: AccountType,
    val parentId: String? = null,
    val currency: String = SupportedCurrencies.DEFAULT_CODE,
    val colorHex: String? = null,
    val description: String = "",
    val isPlaceholder: Boolean = false,
    val isHidden: Boolean = false,
    val gnuCashType: String? = null,
    val accountCode: String = "",
    val commoditySpace: String = "CURRENCY",
    val commodityScu: Int = 100,
    val isFavorite: Boolean = false,
    val directBalanceCents: Long = 0L,
    val totalBalanceCents: Long = 0L,
    val totalBalanceBaseCents: Long = 0L,
    val subAccounts: List<Account> = emptyList()
)

@Immutable
data class Split(
    val id: String,
    val transactionId: String,
    val accountId: String,
    val amountCents: Long,
    val type: SplitType,
    val currencyCode: String = SupportedCurrencies.DEFAULT_CODE,
    val memo: String = "",
    val reconciledState: String = "n", // 'n' = not reconciled, 'c' = cleared, 'y' = reconciled
    val valueCents: Long = amountCents,
    val action: String = "",
    val amountMicros: Long = 0L,
    val valueMicros: Long = 0L
) {
    val effectiveAmountMicros: Long
        get() = if (amountMicros > 0L) amountMicros else amountCents * 10_000L

    val effectiveValueMicros: Long
        get() = if (valueMicros > 0L) valueMicros else valueCents * 10_000L
}

@Immutable
data class TransactionWithSplits(
    val id: String,
    val title: String,
    val timestamp: Long,
    val note: String = "",
    val transactionNumber: String = "",
    val currencyCode: String = SupportedCurrencies.DEFAULT_CODE,
    val isRecurring: Boolean = false,
    val recurrenceRule: String? = null,
    val dateEntered: Long = 0L,
    val splits: List<Split> = emptyList()
) {
    val totalAmountMicros: Long
        get() {
            var debitVal = 0L
            var debitAmt = 0L
            for (i in splits.indices) {
                val s = splits[i]
                if (s.type == SplitType.DEBIT) {
                    debitVal += s.effectiveValueMicros
                    debitAmt += s.effectiveAmountMicros
                }
            }
            return if (debitVal > 0L) debitVal else debitAmt
        }

    val totalAmountCents: Long
        get() {
            var debitVal = 0L
            var debitAmt = 0L
            for (i in splits.indices) {
                val s = splits[i]
                if (s.type == SplitType.DEBIT) {
                    debitVal += s.valueCents
                    debitAmt += s.amountCents
                }
            }
            return if (debitVal > 0L) debitVal else debitAmt
        }

    val primaryCurrencyCode: String
        get() {
            if (currencyCode.isNotBlank()) return currencyCode
            for (i in splits.indices) {
                val s = splits[i]
                if (s.type == SplitType.DEBIT) return s.currencyCode
            }
            return SupportedCurrencies.DEFAULT_CODE
        }

    val isBalanced: Boolean
        get() {
            if (splits.size < 2) return false
            var debitValMicros = 0L
            var creditValMicros = 0L
            var debitAmtMicros = 0L
            var creditAmtMicros = 0L
            var allZero = true
            var anyValDiffersFromAmt = false
            var hasDebitAmt = false
            var hasCreditAmt = false
            var singleCurrency = true
            val firstCurr = splits[0].currencyCode

            for (i in splits.indices) {
                val s = splits[i]
                val v = s.effectiveValueMicros
                val a = s.effectiveAmountMicros
                if (v != 0L || a != 0L) allZero = false
                if (v != a) anyValDiffersFromAmt = true
                if (singleCurrency && s.currencyCode != firstCurr) singleCurrency = false
                if (s.type == SplitType.DEBIT) {
                    debitValMicros += v
                    debitAmtMicros += a
                    if (a > 0L) hasDebitAmt = true
                } else {
                    creditValMicros += v
                    creditAmtMicros += a
                    if (a > 0L) hasCreditAmt = true
                }
            }

            // GnuCash core double-entry invariant: SUM(split:value) == 0 in transaction currency (checked at micro precision)
            if (debitValMicros == creditValMicros && debitValMicros > 0L) return true
            // Fallback for zero-value adjustment/note splits where all splits are 0 (valid balanced zero-entry in GnuCash)
            if (debitValMicros == 0L && creditValMicros == 0L && allZero) return true
            if (singleCurrency) {
                return debitAmtMicros == creditAmtMicros && debitAmtMicros > 0L
            }
            // Cross-currency splits: if explicit GnuCash split:value was recorded and differs from native quantity,
            // it MUST balance in transaction currency above. Otherwise require both sides > 0.
            if (anyValDiffersFromAmt) return false
            return hasDebitAmt && hasCreditAmt
        }
}

@Immutable
data class ScheduledTransaction(
    val id: String,
    val templateTitle: String,
    val frequency: RecurrenceFrequency,
    val startDate: Long,
    val nextRunDate: Long,
    val lastRunDate: Long? = null,
    val fromAccountId: String,
    val toAccountId: String,
    val amountCents: Long,
    val currencyCode: String = SupportedCurrencies.DEFAULT_CODE,
    val isEnabled: Boolean = true,
    val note: String = ""
)

@Immutable
data class VoiceMemo(
    val id: String,
    val text: String,
    val languageCode: String = "tr",
    val createdAt: Long = System.currentTimeMillis(),
    val status: VoiceMemoStatus = VoiceMemoStatus.PENDING,
    val errorMessage: String? = null
)

@Immutable
data class PendingAiProposal(
    val id: String,
    val sourceMemoId: String,
    val sourceText: String,
    val title: String,
    val fromAccountId: String,
    val toAccountId: String,
    val amountCents: Long,
    val currencyCode: String = SupportedCurrencies.DEFAULT_CODE,
    val note: String = "",
    val confidence: Float = 0.85f,
    val reasoning: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val isSelected: Boolean = true
)
