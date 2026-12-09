package com.example.model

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
    fun nextRunDateFrom(anchorMs: Long): Long {
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = anchorMs }
        when (this) {
            DAILY -> cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
            WEEKLY -> cal.add(java.util.Calendar.WEEK_OF_YEAR, 1)
            BIWEEKLY -> cal.add(java.util.Calendar.WEEK_OF_YEAR, 2)
            MONTHLY -> cal.add(java.util.Calendar.MONTH, 1)
            YEARLY -> cal.add(java.util.Calendar.YEAR, 1)
        }
        return cal.timeInMillis
    }
}

enum class VoiceMemoStatus {
    PENDING,
    PROCESSED,
    FAILED
}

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

    @Volatile
    private var customCurrencies: List<CurrencyInfo> = emptyList()

    val ALL: List<CurrencyInfo>
        get() = BUILT_IN + customCurrencies

    val DEFAULT_CODE = "TRY"

    fun setCustomCurrencies(list: List<CurrencyInfo>) {
        val builtInCodes = BUILT_IN.map { it.code }.toHashSet()
        customCurrencies = list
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
    }

    fun getCustomCurrencies(): List<CurrencyInfo> = customCurrencies

    fun isIso4217(code: String?): Boolean =
        !code.isNullOrBlank() && code.trim().uppercase() in ISO_4217_CODES

    fun commoditySpaceFor(code: String?): String {
        val clean = code?.trim()?.uppercase().orEmpty()
        return if (isIso4217(clean)) "CURRENCY" else "USER"
    }

    fun sanitizeCode(raw: String?): String {
        return (raw ?: "")
            .trim()
            .uppercase()
            .replace(Regex("""[^A-Z0-9_-]"""), "")
            .take(10)
    }

    fun byCode(code: String?): CurrencyInfo {
        val clean = code?.trim()
        if (clean.isNullOrEmpty()) return BUILT_IN.first()
        return ALL.firstOrNull { it.code.equals(clean, ignoreCase = true) }
            ?: CurrencyInfo(
                code = clean.uppercase(),
                symbol = "${clean.uppercase()} ",
                nameTr = clean.uppercase(),
                nameEn = clean.uppercase(),
                defaultRateToTry = 1.0,
                isCustom = true,
                commoditySpace = commoditySpaceFor(clean)
            )
    }

    fun symbolFor(code: String?): String {
        val cleaned = code?.trim()
        if (cleaned.isNullOrEmpty()) return BUILT_IN.first().symbol
        val known = ALL.firstOrNull { it.code.equals(cleaned, ignoreCase = true) }
        return known?.symbol ?: "${cleaned.uppercase()} "
    }

    fun normalizeCode(raw: String?): String {
        val cleaned = raw?.trim()?.uppercase() ?: return DEFAULT_CODE
        if (cleaned.isEmpty()) return DEFAULT_CODE
        // Check exact match against built-in + user-created custom currencies first
        ALL.firstOrNull { it.code.equals(cleaned, ignoreCase = true) }?.let { return it.code }
        ALL.firstOrNull { it.symbol.trim().equals(cleaned, ignoreCase = true) }?.let { return it.code }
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

data class ExchangeRate(
    val currencyCode: String,
    val rateToTry: Double,
    val updatedAt: Long = System.currentTimeMillis()
)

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
            val debitVal = splits.filter { it.type == SplitType.DEBIT }.sumOf { it.effectiveValueMicros }
            return if (debitVal > 0L) debitVal else splits.filter { it.type == SplitType.DEBIT }.sumOf { it.effectiveAmountMicros }
        }

    val totalAmountCents: Long
        get() {
            val debitVal = splits.filter { it.type == SplitType.DEBIT }.sumOf { it.valueCents }
            return if (debitVal > 0L) debitVal else splits.filter { it.type == SplitType.DEBIT }.sumOf { it.amountCents }
        }

    val primaryCurrencyCode: String
        get() = currencyCode.ifBlank {
            splits.firstOrNull { it.type == SplitType.DEBIT }?.currencyCode ?: SupportedCurrencies.DEFAULT_CODE
        }

    val isBalanced: Boolean
        get() {
            if (splits.size < 2) return false
            // GnuCash core double-entry invariant: SUM(split:value) == 0 in transaction currency (checked at micro precision)
            val debitValMicros = splits.filter { it.type == SplitType.DEBIT }.sumOf { it.effectiveValueMicros }
            val creditValMicros = splits.filter { it.type == SplitType.CREDIT }.sumOf { it.effectiveValueMicros }
            if (debitValMicros == creditValMicros && debitValMicros > 0L) return true
            // Fallback for zero-value adjustment/note splits where all splits are 0 (valid balanced zero-entry in GnuCash)
            if (debitValMicros == 0L && creditValMicros == 0L && splits.all { it.effectiveAmountMicros == 0L && it.effectiveValueMicros == 0L }) {
                return true
            }
            val distinctCurrencies = splits.map { it.currencyCode }.distinct()
            if (distinctCurrencies.size == 1) {
                val debits = splits.filter { it.type == SplitType.DEBIT }.sumOf { it.effectiveAmountMicros }
                val credits = splits.filter { it.type == SplitType.CREDIT }.sumOf { it.effectiveAmountMicros }
                return debits == credits && debits > 0L
            }
            // Cross-currency splits: if explicit GnuCash split:value was recorded and differs from native quantity,
            // it MUST balance in transaction currency above. Otherwise (legacy pre-v4 DB rows or manual FX splits
            // storing native currency amounts without a separate value column), require both sides > 0.
            if (splits.any { it.effectiveValueMicros != it.effectiveAmountMicros }) return false
            val hasDebit = splits.any { it.type == SplitType.DEBIT && it.effectiveAmountMicros > 0L }
            val hasCredit = splits.any { it.type == SplitType.CREDIT && it.effectiveAmountMicros > 0L }
            return hasDebit && hasCredit
        }
}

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

data class VoiceMemo(
    val id: String,
    val text: String,
    val languageCode: String = "tr",
    val createdAt: Long = System.currentTimeMillis(),
    val status: VoiceMemoStatus = VoiceMemoStatus.PENDING,
    val errorMessage: String? = null
)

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
