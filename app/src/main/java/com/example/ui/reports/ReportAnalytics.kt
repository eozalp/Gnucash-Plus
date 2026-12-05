package com.example.ui.reports

import com.example.data.local.HistoricalRateEntity
import com.example.model.Account
import com.example.model.AccountType
import com.example.model.BalanceSide
import com.example.model.SplitType
import com.example.model.SupportedCurrencies
import com.example.model.TransactionWithSplits
import com.example.ui.i18n.AppLanguage
import com.example.ui.util.CurrencyUtils
import com.example.ui.viewmodel.ReportPeriod
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

data class CashFlowSummary(
    val incomeCents: Long,
    val expenseCents: Long,
    val netCashFlowCents: Long,
    val savingsRatePct: Float?,
    val dailyAverageExpenseCents: Long,
    val transactionCount: Int,
    val daysInPeriod: Int
)

data class NetWorthPoint(
    val timestampMs: Long,
    val shortLabel: String,
    val detailLabel: String,
    val assetsCents: Long,
    val liabilitiesCents: Long,
    val netWorthCents: Long
)

data class NetWorthSeries(
    val points: List<NetWorthPoint>,
    val startNetWorthCents: Long,
    val endNetWorthCents: Long,
    val changeCents: Long,
    val changePct: Float?
)

data class MonthlyFlowPoint(
    val shortLabel: String,
    val fullLabel: String,
    val incomeCents: Long,
    val expenseCents: Long,
    val netCents: Long
)

data class CategoryBreakdownItem(
    val accountId: String,
    val accountName: String,
    val accountCurrency: String,
    val amountCents: Long,
    val percentage: Float,
    val transactionCount: Int,
    val avgTxnCents: Long,
    val colorHex: String
)

data class TopTransactionItem(
    val transactionId: String,
    val title: String,
    val timestampMs: Long,
    val amountBaseCents: Long,
    val nativeAmountCents: Long,
    val currencyCode: String,
    val categoryAccountId: String,
    val categoryName: String,
    val isIncome: Boolean
)

data class AccountBalancePoint(
    val timestampMs: Long,
    val shortLabel: String,
    val detailLabel: String,
    val balanceNativeCents: Long,
    val balanceBaseCents: Long
)

data class AccountActivityItem(
    val transactionId: String,
    val title: String,
    val timestampMs: Long,
    val deltaNativeCents: Long,
    val runningBalanceNativeCents: Long,
    val counterpartyName: String
)

data class AccountTimeSeriesReport(
    val account: Account,
    val points: List<AccountBalancePoint>,
    val startBalanceNativeCents: Long,
    val endBalanceNativeCents: Long,
    val deltaNativeCents: Long,
    val deltaPct: Float?,
    val inflowNativeCents: Long,
    val outflowNativeCents: Long,
    val minNativeCents: Long,
    val maxNativeCents: Long,
    val transactionCount: Int,
    val recentActivities: List<AccountActivityItem>
)

data class AccountMoverItem(
    val accountId: String,
    val accountName: String,
    val accountType: AccountType,
    val currency: String,
    val startBalanceNativeCents: Long,
    val endBalanceNativeCents: Long,
    val deltaNativeCents: Long,
    val deltaBaseCents: Long,
    val deltaPct: Float?,
    val transactionCount: Int
)

data class CurrencySlice(
    val currencyCode: String,
    val assetsNativeCents: Long,
    val liabilitiesNativeCents: Long,
    val netNativeCents: Long,
    val assetsBaseCents: Long,
    val liabilitiesBaseCents: Long,
    val netBaseCents: Long,
    val shareOfAssetsPct: Float,
    val accountCount: Int,
    val colorHex: String
)

data class CurrencyAllocationReport(
    val slices: List<CurrencySlice>,
    val totalAssetsBaseCents: Long,
    val totalLiabilitiesBaseCents: Long,
    val netWorthBaseCents: Long,
    val debtToAssetRatioPct: Float?
)

data class ReportsDashboardState(
    val isReady: Boolean = false,
    val period: ReportPeriod = ReportPeriod.THIS_MONTH,
    val rangeStartMs: Long = 0L,
    val rangeEndMs: Long = 0L,
    val categoryMode: Int = 0,
    val selectedCategoryId: String? = null,
    val inspectedAccountId: String = "",
    val inspectableAccounts: List<Account> = emptyList(),
    val cashFlow: CashFlowSummary = CashFlowSummary(0L, 0L, 0L, null, 0L, 0, 1),
    val netWorthSeries: NetWorthSeries = NetWorthSeries(emptyList(), 0L, 0L, 0L, null),
    val monthlyFlow: List<MonthlyFlowPoint> = emptyList(),
    val categoryItems: List<CategoryBreakdownItem> = emptyList(),
    val topTransactions: List<TopTransactionItem> = emptyList(),
    val accountReport: AccountTimeSeriesReport? = null,
    val accountMovers: List<AccountMoverItem> = emptyList(),
    val currencyReport: CurrencyAllocationReport = CurrencyAllocationReport(emptyList(), 0L, 0L, 0L, null),
    val historicalRatesCount: Int = 0
)

/**
 * Date-indexed historical FX lookup table.
 * For any timestamp, binary-searches the latest rate snapshot on or before that date
 * (or earliest snapshot if the transaction predates all snapshots), falling back to current ratesMap.
 */
class HistoricalRateLookup(
    historicalRates: List<HistoricalRateEntity>,
    private val fallbackRates: Map<String, Double>
) {
    private data class DatedRate(val timestampMs: Long, val rateToTry: Double)

    private val seriesByCurrency: Map<String, List<DatedRate>> = buildMap {
        if (historicalRates.isEmpty()) return@buildMap
        val grouped = historicalRates.groupBy { it.currencyCode.uppercase(Locale.US) }
        for ((code, list) in grouped) {
            val sorted = list.mapNotNull { entry ->
                val ts = parseIsoDateEndOfDay(entry.dateKey) ?: return@mapNotNull null
                if (entry.rateToTry <= 0.0) return@mapNotNull null
                DatedRate(ts, entry.rateToTry)
            }.sortedBy { it.timestampMs }
            if (sorted.isNotEmpty()) put(code, sorted)
        }
    }

    fun rateToTryAt(currencyCode: String, timestampMs: Long): Double {
        val code = currencyCode.uppercase(Locale.US)
        if (code == "TRY") return 1.0
        val series = seriesByCurrency[code]
        if (series.isNullOrEmpty()) {
            return fallbackRates[code] ?: SupportedCurrencies.byCode(code).defaultRateToTry
        }
        // Binary search for largest index with series[idx].timestampMs <= timestampMs
        var low = 0
        var high = series.lastIndex
        var best = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (series[mid].timestampMs <= timestampMs) {
                best = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return if (best >= 0) series[best].rateToTry else series.first().rateToTry
    }

    fun convertCentsAt(
        amountCents: Long,
        fromCurrency: String,
        toCurrency: String,
        timestampMs: Long
    ): Long {
        if (amountCents == 0L) return 0L
        val from = fromCurrency.uppercase(Locale.US)
        val to = toCurrency.uppercase(Locale.US)
        if (from == to) return amountCents
        val fromRate = rateToTryAt(from, timestampMs)
        val toRate = rateToTryAt(to, timestampMs)
        if (toRate <= 0.0) return amountCents
        return (amountCents.toDouble() * (fromRate / toRate)).roundToLong()
    }

    private fun parseIsoDateEndOfDay(dateKey: String): Long? {
        if (dateKey.length < 10 || dateKey[4] != '-' || dateKey[7] != '-') return null
        val y = dateKey.substring(0, 4).toIntOrNull() ?: return null
        val m = dateKey.substring(5, 7).toIntOrNull() ?: return null
        val d = dateKey.substring(8, 10).toIntOrNull() ?: return null
        if (m !in 1..12 || d !in 1..31) return null
        return GregorianCalendar(y, m - 1, d, 23, 59, 59).timeInMillis
    }
}

/**
 * Pure-Kotlin financial analytics engine for GnuCash Pocket.
 * Computes multi-currency cash flow KPIs, historical net worth trajectories,
 * per-account balance time-series, category drill-downs, and currency wealth allocation.
 */
object ReportAnalytics {

    private val EXPENSE_PALETTE = listOf(
        "#DC2626", "#EA580C", "#D97706", "#DB2777",
        "#7C3AED", "#0284C7", "#0D9488", "#4F46E5"
    )

    private val INCOME_PALETTE = listOf(
        "#0B5D4B", "#16A34A", "#059669", "#0D9488",
        "#2563EB", "#D97706", "#7C3AED", "#0891B2"
    )

    private val CURRENCY_PALETTE = listOf(
        "#0B5D4B", "#F2B705", "#2563EB", "#7C3AED",
        "#0D9488", "#EA580C", "#DB2777"
    )

    private val MONTHS_TR = listOf("Oca", "Şub", "Mar", "Nis", "May", "Haz", "Tem", "Ağu", "Eyl", "Eki", "Kas", "Ara")
    private val MONTHS_EN = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    fun resolvePeriodRange(
        period: ReportPeriod,
        allTransactions: List<TransactionWithSplits>,
        nowMs: Long = System.currentTimeMillis(),
        customRange: Pair<Long, Long>? = null
    ): Pair<Long, Long> {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        return when (period) {
            ReportPeriod.THIS_MONTH -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                zeroTime(cal)
                val start = cal.timeInMillis
                cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
                endOfDay(cal)
                start to min(cal.timeInMillis, nowMs)
            }
            ReportPeriod.LAST_MONTH -> {
                cal.add(Calendar.MONTH, -1)
                cal.set(Calendar.DAY_OF_MONTH, 1)
                zeroTime(cal)
                val start = cal.timeInMillis
                cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
                endOfDay(cal)
                start to cal.timeInMillis
            }
            ReportPeriod.LAST_3_MONTHS -> {
                cal.add(Calendar.MONTH, -3)
                zeroTime(cal)
                cal.timeInMillis to nowMs
            }
            ReportPeriod.LAST_6_MONTHS -> {
                cal.add(Calendar.MONTH, -6)
                zeroTime(cal)
                cal.timeInMillis to nowMs
            }
            ReportPeriod.THIS_YEAR -> {
                cal.set(Calendar.DAY_OF_YEAR, 1)
                zeroTime(cal)
                cal.timeInMillis to nowMs
            }
            ReportPeriod.LAST_12_MONTHS -> {
                cal.add(Calendar.YEAR, -1)
                zeroTime(cal)
                cal.timeInMillis to nowMs
            }
            ReportPeriod.ALL_TIME -> {
                val earliest = allTransactions.minOfOrNull { it.timestamp }
                val start = if (earliest != null && earliest > 0L) {
                    earliest
                } else {
                    cal.add(Calendar.MONTH, -6)
                    zeroTime(cal)
                    cal.timeInMillis
                }
                val latest = max(nowMs, allTransactions.maxOfOrNull { it.timestamp } ?: nowMs)
                start to latest
            }
            ReportPeriod.CUSTOM -> {
                if (customRange != null) {
                    val low = min(customRange.first, customRange.second)
                    val high = max(customRange.first, customRange.second)
                    val startCal = Calendar.getInstance().apply {
                        timeInMillis = low
                        zeroTime(this)
                    }
                    val endCal = Calendar.getInstance().apply {
                        timeInMillis = high
                        endOfDay(this)
                    }
                    startCal.timeInMillis to endCal.timeInMillis
                } else {
                    cal.set(Calendar.DAY_OF_MONTH, 1)
                    zeroTime(cal)
                    val start = cal.timeInMillis
                    val endCal = Calendar.getInstance().apply {
                        timeInMillis = nowMs
                        endOfDay(this)
                    }
                    start to endCal.timeInMillis
                }
            }
        }
    }

    fun computeCashFlowSummary(
        transactions: List<TransactionWithSplits>,
        accounts: List<Account>,
        range: Pair<Long, Long>,
        ratesMap: Map<String, Double>,
        baseCurrency: String,
        historicalRates: List<HistoricalRateEntity> = emptyList()
    ): CashFlowSummary {
        val fx = HistoricalRateLookup(historicalRates, ratesMap)
        val accMap = accounts.associateBy { it.id }
        var income = 0L
        var expense = 0L
        var txnCount = 0

        for (txn in transactions) {
            if (txn.timestamp !in range.first..range.second) continue
            txnCount++
            for (split in txn.splits) {
                val acc = accMap[split.accountId] ?: continue
                val converted = fx.convertCentsAt(split.amountCents, split.currencyCode, baseCurrency, txn.timestamp)
                when (acc.type) {
                    AccountType.INCOME -> {
                        income += if (split.type == SplitType.CREDIT) converted else -converted
                    }
                    AccountType.EXPENSE -> {
                        expense += if (split.type == SplitType.DEBIT) converted else -converted
                    }
                    else -> Unit
                }
            }
        }

        val safeIncome = max(0L, income)
        val safeExpense = max(0L, expense)
        val net = safeIncome - safeExpense
        val savingsRate = if (safeIncome > 0L) ((net.toFloat() / safeIncome.toFloat()) * 100f) else null
        val days = (((range.second - range.first) / 86_400_000L).toInt() + 1).coerceAtLeast(1)
        val dailyAvg = safeExpense / days

        return CashFlowSummary(
            incomeCents = safeIncome,
            expenseCents = safeExpense,
            netCashFlowCents = net,
            savingsRatePct = savingsRate,
            dailyAverageExpenseCents = dailyAvg,
            transactionCount = txnCount,
            daysInPeriod = days
        )
    }

    /**
     * Computes historical Net Worth, Total Assets, and Total Liabilities at evenly-spaced
     * checkpoints across [range]. Runs in O(T log T + B) time.
     */
    fun computeNetWorthSeries(
        transactions: List<TransactionWithSplits>,
        accounts: List<Account>,
        period: ReportPeriod,
        range: Pair<Long, Long>,
        ratesMap: Map<String, Double>,
        baseCurrency: String,
        language: AppLanguage,
        historicalRates: List<HistoricalRateEntity> = emptyList()
    ): NetWorthSeries {
        val fx = HistoricalRateLookup(historicalRates, ratesMap)
        val checkpoints = buildCheckpoints(period, range.first, range.second)
        val accMap = accounts.associateBy { it.id }
        val sortedTxns = transactions.sortedBy { it.timestamp }

        // Track native balance per Asset/Liability account so each checkpoint is valued at that date's FX rate
        val runningNativeByAcc = HashMap<String, Long>(accounts.size)
        var txnIndex = 0
        val points = ArrayList<NetWorthPoint>(checkpoints.size)

        val spanDays = (((range.second - range.first) / 86_400_000L).toInt() + 1).coerceAtLeast(1)

        for (cp in checkpoints) {
            while (txnIndex < sortedTxns.size && sortedTxns[txnIndex].timestamp <= cp) {
                val txn = sortedTxns[txnIndex]
                for (split in txn.splits) {
                    val acc = accMap[split.accountId] ?: continue
                    if (acc.type != AccountType.ASSET && acc.type != AccountType.LIABILITY) continue
                    val amountInAcc = fx.convertCentsAt(split.amountCents, split.currencyCode, acc.currency, txn.timestamp)
                    val deltaInAcc = signedDelta(acc.type, split.type, amountInAcc)
                    runningNativeByAcc[acc.id] = runningNativeByAcc.getOrDefault(acc.id, 0L) + deltaInAcc
                }
                txnIndex++
            }

            var assetsAtCp = 0L
            var liabsAtCp = 0L
            for ((accId, nativeBal) in runningNativeByAcc) {
                if (nativeBal == 0L) continue
                val acc = accMap[accId] ?: continue
                val baseVal = fx.convertCentsAt(nativeBal, acc.currency, baseCurrency, cp)
                if (acc.type == AccountType.ASSET) assetsAtCp += baseVal else liabsAtCp += baseVal
            }

            points.add(
                NetWorthPoint(
                    timestampMs = cp,
                    shortLabel = formatCheckpointShort(cp, period, language, spanDays),
                    detailLabel = formatCheckpointDetail(cp, language),
                    assetsCents = assetsAtCp,
                    liabilitiesCents = liabsAtCp,
                    netWorthCents = assetsAtCp - liabsAtCp
                )
            )
        }

        val startNw = points.firstOrNull()?.netWorthCents ?: 0L
        val endNw = points.lastOrNull()?.netWorthCents ?: 0L
        val change = endNw - startNw
        val changePct = if (startNw != 0L) (change.toFloat() / abs(startNw).toFloat()) * 100f else null

        return NetWorthSeries(
            points = points,
            startNetWorthCents = startNw,
            endNetWorthCents = endNw,
            changeCents = change,
            changePct = changePct
        )
    }

    /**
     * Computes monthly Income, Expense, and Net bars dynamically (6 months for short periods,
     * up to 12 months for yearly / all-time periods).
     */
    fun computeMonthlyCashFlow(
        transactions: List<TransactionWithSplits>,
        accounts: List<Account>,
        period: ReportPeriod,
        ratesMap: Map<String, Double>,
        baseCurrency: String,
        language: AppLanguage,
        nowMs: Long = System.currentTimeMillis(),
        historicalRates: List<HistoricalRateEntity> = emptyList(),
        customRange: Pair<Long, Long>? = null
    ): List<MonthlyFlowPoint> {
        val fx = HistoricalRateLookup(historicalRates, ratesMap)
        val monthNames = if (language == AppLanguage.TURKISH) MONTHS_TR else MONTHS_EN
        val accMap = accounts.associateBy { it.id }

        val buckets = ArrayList<Triple<Long, Long, Pair<String, String>>>()
        if (period == ReportPeriod.CUSTOM && customRange != null) {
            val rangeStart = min(customRange.first, customRange.second)
            val rangeEnd = max(customRange.first, customRange.second)
            val spanDays = (((rangeEnd - rangeStart) / 86_400_000L).toInt() + 1).coerceAtLeast(1)

            if (spanDays <= 35) {
                // Sub-month or short custom range: bucket into crisp daily/multi-day intervals (up to 7 bars)
                val bucketCount = when {
                    spanDays <= 1 -> 1
                    spanDays <= 7 -> spanDays
                    else -> 7
                }
                val startCal = Calendar.getInstance().apply {
                    timeInMillis = rangeStart
                    zeroTime(this)
                }
                for (i in 0 until bucketCount) {
                    val bStartDayOffset = (i * spanDays) / bucketCount
                    val bEndDayOffset = (((i + 1) * spanDays) / bucketCount - 1).coerceAtLeast(bStartDayOffset)
                    val sCal = (startCal.clone() as Calendar).apply {
                        add(Calendar.DAY_OF_YEAR, bStartDayOffset)
                        zeroTime(this)
                    }
                    val eCal = (startCal.clone() as Calendar).apply {
                        add(Calendar.DAY_OF_YEAR, bEndDayOffset)
                        endOfDay(this)
                    }
                    val bStart = max(sCal.timeInMillis, rangeStart)
                    val bEnd = min(eCal.timeInMillis, rangeEnd)
                    val sDay = sCal.get(Calendar.DAY_OF_MONTH)
                    val sMon = monthNames[sCal.get(Calendar.MONTH)]
                    val sYr = sCal.get(Calendar.YEAR)
                    val eDay = eCal.get(Calendar.DAY_OF_MONTH)
                    val eMon = monthNames[eCal.get(Calendar.MONTH)]
                    val eYr = eCal.get(Calendar.YEAR)
                    val shortLbl = "$sDay $sMon"
                    val fullLbl = if (bStartDayOffset == bEndDayOffset) {
                        "$sDay $sMon $sYr"
                    } else if (sYr == eYr) {
                        "$sDay $sMon – $eDay $eMon $eYr"
                    } else {
                        "$sDay $sMon $sYr – $eDay $eMon $eYr"
                    }
                    buckets.add(Triple(bStart, bEnd, shortLbl to fullLbl))
                }
            } else {
                // Multi-month custom range: calendar months covering [rangeStart, rangeEnd], capped to 12 most recent months in range
                val cursor = Calendar.getInstance().apply {
                    timeInMillis = rangeStart
                    set(Calendar.DAY_OF_MONTH, 1)
                    zeroTime(this)
                }
                val endMarker = Calendar.getInstance().apply {
                    timeInMillis = rangeEnd
                    set(Calendar.DAY_OF_MONTH, 1)
                    zeroTime(this)
                }
                val allMonthBuckets = ArrayList<Triple<Long, Long, Pair<String, String>>>()
                var guard = 0
                while (!cursor.after(endMarker) && guard < 120) {
                    guard++
                    val mStart = cursor.timeInMillis
                    val mIdx = cursor.get(Calendar.MONTH)
                    val year = cursor.get(Calendar.YEAR)
                    val mEndCal = (cursor.clone() as Calendar).apply {
                        set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
                        endOfDay(this)
                    }
                    val clippedStart = max(mStart, rangeStart)
                    val clippedEnd = min(mEndCal.timeInMillis, rangeEnd)
                    val shortLbl = if (cursor.get(Calendar.YEAR) != endMarker.get(Calendar.YEAR)) {
                        "${monthNames[mIdx]} '${year % 100}"
                    } else {
                        monthNames[mIdx]
                    }
                    allMonthBuckets.add(Triple(clippedStart, clippedEnd, shortLbl to "${monthNames[mIdx]} $year"))
                    cursor.add(Calendar.MONTH, 1)
                }
                val trimmed = if (allMonthBuckets.size > 12) allMonthBuckets.takeLast(12) else allMonthBuckets
                buckets.addAll(trimmed)
            }
        } else {
            val monthCount = when (period) {
                ReportPeriod.THIS_MONTH, ReportPeriod.LAST_MONTH, ReportPeriod.LAST_3_MONTHS -> 6
                ReportPeriod.LAST_6_MONTHS -> 6
                ReportPeriod.THIS_YEAR, ReportPeriod.LAST_12_MONTHS, ReportPeriod.ALL_TIME, ReportPeriod.CUSTOM -> 12
            }
            for (i in (monthCount - 1) downTo 0) {
                val c = Calendar.getInstance().apply {
                    timeInMillis = nowMs
                    set(Calendar.DAY_OF_MONTH, 1)
                    add(Calendar.MONTH, -i)
                    zeroTime(this)
                }
                val start = c.timeInMillis
                val mIdx = c.get(Calendar.MONTH)
                val year = c.get(Calendar.YEAR)
                c.set(Calendar.DAY_OF_MONTH, c.getActualMaximum(Calendar.DAY_OF_MONTH))
                endOfDay(c)
                val end = c.timeInMillis
                buckets.add(Triple(start, end, monthNames[mIdx] to "${monthNames[mIdx]} $year"))
            }
        }

        if (buckets.isEmpty()) return emptyList()

        val incomes = LongArray(buckets.size)
        val expenses = LongArray(buckets.size)
        val minStart = buckets.first().first
        val maxEnd = buckets.last().second

        for (txn in transactions) {
            if (txn.timestamp < minStart || txn.timestamp > maxEnd) continue
            val bIdx = buckets.indexOfFirst { txn.timestamp in it.first..it.second }
            if (bIdx < 0) continue
            for (split in txn.splits) {
                val acc = accMap[split.accountId] ?: continue
                val converted = fx.convertCentsAt(split.amountCents, split.currencyCode, baseCurrency, txn.timestamp)
                if (acc.type == AccountType.INCOME) {
                    incomes[bIdx] += if (split.type == SplitType.CREDIT) converted else -converted
                } else if (acc.type == AccountType.EXPENSE) {
                    expenses[bIdx] += if (split.type == SplitType.DEBIT) converted else -converted
                }
            }
        }

        return buckets.mapIndexed { idx, bucket ->
            val inc = max(0L, incomes[idx])
            val exp = max(0L, expenses[idx])
            MonthlyFlowPoint(
                shortLabel = bucket.third.first,
                fullLabel = bucket.third.second,
                incomeCents = inc,
                expenseCents = exp,
                netCents = inc - exp
            )
        }
    }

    /**
     * Breakdown by EXPENSE or INCOME category account, with transaction counts & averages.
     */
    fun computeCategoryBreakdown(
        transactions: List<TransactionWithSplits>,
        accounts: List<Account>,
        targetType: AccountType,
        range: Pair<Long, Long>,
        ratesMap: Map<String, Double>,
        baseCurrency: String,
        historicalRates: List<HistoricalRateEntity> = emptyList()
    ): List<CategoryBreakdownItem> {
        val fx = HistoricalRateLookup(historicalRates, ratesMap)
        val accMap = accounts.associateBy { it.id }
        val sums = mutableMapOf<String, Long>()
        val counts = mutableMapOf<String, Int>()
        val palette = if (targetType == AccountType.INCOME) INCOME_PALETTE else EXPENSE_PALETTE

        for (txn in transactions) {
            if (txn.timestamp !in range.first..range.second) continue
            val seenInTxn = mutableSetOf<String>()
            for (split in txn.splits) {
                val acc = accMap[split.accountId] ?: continue
                if (acc.type != targetType) continue
                val converted = fx.convertCentsAt(split.amountCents, split.currencyCode, baseCurrency, txn.timestamp)
                val signed = if (targetType == AccountType.EXPENSE) {
                    if (split.type == SplitType.DEBIT) converted else -converted
                } else {
                    if (split.type == SplitType.CREDIT) converted else -converted
                }
                sums[acc.id] = sums.getOrDefault(acc.id, 0L) + signed
                if (seenInTxn.add(acc.id)) {
                    counts[acc.id] = counts.getOrDefault(acc.id, 0) + 1
                }
            }
        }

        val positiveEntries = sums.entries.filter { it.value > 0L }.sortedByDescending { it.value }
        val total = positiveEntries.sumOf { it.value }
        if (total <= 0L) return emptyList()

        return positiveEntries.mapIndexed { idx, (accId, amount) ->
            val acc = accMap[accId]
            val count = counts.getOrDefault(accId, 1).coerceAtLeast(1)
            CategoryBreakdownItem(
                accountId = accId,
                accountName = acc?.name ?: "Unknown",
                accountCurrency = acc?.currency ?: baseCurrency,
                amountCents = amount,
                percentage = amount.toFloat() / total.toFloat(),
                transactionCount = count,
                avgTxnCents = amount / count,
                colorHex = palette[idx % palette.size]
            )
        }
    }

    /**
     * Top transactions in the selected period, optionally filtered by a specific category account.
     */
    fun computeTopTransactions(
        transactions: List<TransactionWithSplits>,
        accounts: List<Account>,
        targetType: AccountType,
        range: Pair<Long, Long>,
        ratesMap: Map<String, Double>,
        baseCurrency: String,
        filterCategoryAccountId: String? = null,
        limit: Int = 8,
        historicalRates: List<HistoricalRateEntity> = emptyList()
    ): List<TopTransactionItem> {
        val fx = HistoricalRateLookup(historicalRates, ratesMap)
        val accMap = accounts.associateBy { it.id }
        val result = mutableListOf<TopTransactionItem>()

        for (txn in transactions) {
            if (txn.timestamp !in range.first..range.second) continue
            val matchingSplits = txn.splits.filter { split ->
                val acc = accMap[split.accountId]
                acc != null && acc.type == targetType &&
                    (filterCategoryAccountId == null || acc.id == filterCategoryAccountId)
            }
            if (matchingSplits.isEmpty()) continue

            val primarySplit = matchingSplits.maxByOrNull { it.amountCents } ?: continue
            val primaryAcc = accMap[primarySplit.accountId] ?: continue
            val totalBase = matchingSplits.sumOf { s ->
                fx.convertCentsAt(s.amountCents, s.currencyCode, baseCurrency, txn.timestamp)
            }
            val totalNative = matchingSplits.sumOf { it.amountCents }

            result.add(
                TopTransactionItem(
                    transactionId = txn.id,
                    title = txn.title,
                    timestampMs = txn.timestamp,
                    amountBaseCents = totalBase,
                    nativeAmountCents = totalNative,
                    currencyCode = primarySplit.currencyCode,
                    categoryAccountId = primaryAcc.id,
                    categoryName = primaryAcc.name,
                    isIncome = targetType == AccountType.INCOME
                )
            )
        }

        return result.sortedByDescending { it.amountBaseCents }.take(limit)
    }

    /**
     * Computes full balance evolution over time for a single inspected account
     * (in both native account currency and base currency) + period inflow/outflow + recent moves.
     */
    fun computeAccountTimeSeries(
        account: Account,
        transactions: List<TransactionWithSplits>,
        accounts: List<Account>,
        period: ReportPeriod,
        range: Pair<Long, Long>,
        ratesMap: Map<String, Double>,
        baseCurrency: String,
        language: AppLanguage,
        historicalRates: List<HistoricalRateEntity> = emptyList()
    ): AccountTimeSeriesReport {
        val fx = HistoricalRateLookup(historicalRates, ratesMap)
        val accMap = accounts.associateBy { it.id }
        val checkpoints = buildCheckpoints(period, range.first, range.second)
        val relevantTxns = transactions
            .filter { txn -> txn.splits.any { it.accountId == account.id } }
            .sortedBy { it.timestamp }

        var runningNative = 0L
        var txnIndex = 0
        val points = ArrayList<AccountBalancePoint>(checkpoints.size)

        var inflowNative = 0L
        var outflowNative = 0L
        var periodTxnCount = 0
        val activities = mutableListOf<AccountActivityItem>()

        // Pre-compute running balance for activities in period
        var activityRunning = 0L
        for (txn in relevantTxns) {
            var deltaForTxn = 0L
            for (split in txn.splits) {
                if (split.accountId != account.id) continue
                val inAccCurr = fx.convertCentsAt(split.amountCents, split.currencyCode, account.currency, txn.timestamp)
                deltaForTxn += signedDelta(account.type, split.type, inAccCurr)
            }
            activityRunning += deltaForTxn
            if (txn.timestamp in range.first..range.second) {
                periodTxnCount++
                if (deltaForTxn >= 0L) inflowNative += deltaForTxn else outflowNative += abs(deltaForTxn)
                val otherSplit = txn.splits.firstOrNull { it.accountId != account.id }
                val otherName = otherSplit?.let { accMap[it.accountId]?.name } ?: ""
                activities.add(
                    AccountActivityItem(
                        transactionId = txn.id,
                        title = txn.title,
                        timestampMs = txn.timestamp,
                        deltaNativeCents = deltaForTxn,
                        runningBalanceNativeCents = activityRunning,
                        counterpartyName = otherName
                    )
                )
            }
        }

        val spanDays = (((range.second - range.first) / 86_400_000L).toInt() + 1).coerceAtLeast(1)

        for (cp in checkpoints) {
            while (txnIndex < relevantTxns.size && relevantTxns[txnIndex].timestamp <= cp) {
                val txn = relevantTxns[txnIndex]
                for (split in txn.splits) {
                    if (split.accountId != account.id) continue
                    val inAccCurr = fx.convertCentsAt(split.amountCents, split.currencyCode, account.currency, txn.timestamp)
                    runningNative += signedDelta(account.type, split.type, inAccCurr)
                }
                txnIndex++
            }
            val baseEq = fx.convertCentsAt(runningNative, account.currency, baseCurrency, cp)
            points.add(
                AccountBalancePoint(
                    timestampMs = cp,
                    shortLabel = formatCheckpointShort(cp, period, language, spanDays),
                    detailLabel = formatCheckpointDetail(cp, language),
                    balanceNativeCents = runningNative,
                    balanceBaseCents = baseEq
                )
            )
        }

        val startBal = points.firstOrNull()?.balanceNativeCents ?: 0L
        val endBal = points.lastOrNull()?.balanceNativeCents ?: 0L
        val delta = endBal - startBal
        val deltaPct = if (startBal != 0L) (delta.toFloat() / abs(startBal).toFloat()) * 100f else null
        val minVal = points.minOfOrNull { it.balanceNativeCents } ?: 0L
        val maxVal = points.maxOfOrNull { it.balanceNativeCents } ?: 0L

        return AccountTimeSeriesReport(
            account = account,
            points = points,
            startBalanceNativeCents = startBal,
            endBalanceNativeCents = endBal,
            deltaNativeCents = delta,
            deltaPct = deltaPct,
            inflowNativeCents = inflowNative,
            outflowNativeCents = outflowNative,
            minNativeCents = minVal,
            maxNativeCents = maxVal,
            transactionCount = periodTxnCount,
            recentActivities = activities.reversed().take(12)
        )
    }

    /**
     * Ranks accounts by largest balance movement during [range] so users can quickly spot
     * biggest gainers/spenders and tap any row to inspect its time-series chart.
     */
    fun computeAccountMovers(
        accounts: List<Account>,
        transactions: List<TransactionWithSplits>,
        range: Pair<Long, Long>,
        ratesMap: Map<String, Double>,
        baseCurrency: String,
        historicalRates: List<HistoricalRateEntity> = emptyList()
    ): List<AccountMoverItem> {
        val fx = HistoricalRateLookup(historicalRates, ratesMap)
        val eligible = accounts.filter { !it.isPlaceholder && !it.isHidden }
        val accMap = eligible.associateBy { it.id }

        val startBalances = mutableMapOf<String, Long>()
        val periodDeltas = mutableMapOf<String, Long>()
        val periodCounts = mutableMapOf<String, Int>()

        for (txn in transactions) {
            val isBefore = txn.timestamp < range.first
            val isDuring = txn.timestamp in range.first..range.second
            if (!isBefore && !isDuring) continue

            val seenAccs = mutableSetOf<String>()
            for (split in txn.splits) {
                val acc = accMap[split.accountId] ?: continue
                val inAccCurr = fx.convertCentsAt(split.amountCents, split.currencyCode, acc.currency, txn.timestamp)
                val delta = signedDelta(acc.type, split.type, inAccCurr)
                if (isBefore) {
                    startBalances[acc.id] = startBalances.getOrDefault(acc.id, 0L) + delta
                } else {
                    periodDeltas[acc.id] = periodDeltas.getOrDefault(acc.id, 0L) + delta
                    if (seenAccs.add(acc.id)) {
                        periodCounts[acc.id] = periodCounts.getOrDefault(acc.id, 0) + 1
                    }
                }
            }
        }

        return eligible.mapNotNull { acc ->
            val count = periodCounts.getOrDefault(acc.id, 0)
            val deltaNative = periodDeltas.getOrDefault(acc.id, 0L)
            if (count == 0 && deltaNative == 0L) return@mapNotNull null

            val startNative = startBalances.getOrDefault(acc.id, 0L)
            val endNative = startNative + deltaNative
            val deltaBase = fx.convertCentsAt(deltaNative, acc.currency, baseCurrency, range.second)
            val deltaPct = if (startNative != 0L) (deltaNative.toFloat() / abs(startNative).toFloat()) * 100f else null

            AccountMoverItem(
                accountId = acc.id,
                accountName = acc.name,
                accountType = acc.type,
                currency = acc.currency,
                startBalanceNativeCents = startNative,
                endBalanceNativeCents = endNative,
                deltaNativeCents = deltaNative,
                deltaBaseCents = deltaBase,
                deltaPct = deltaPct,
                transactionCount = count
            )
        }.sortedByDescending { abs(it.deltaBaseCents) }
    }

    /**
     * Multi-currency wealth allocation across Assets & Liabilities.
     */
    fun computeCurrencyAllocation(
        accounts: List<Account>,
        ratesMap: Map<String, Double>,
        baseCurrency: String
    ): CurrencyAllocationReport {
        val balanceSheetAccounts = accounts.filter {
            !it.isPlaceholder && (it.type == AccountType.ASSET || it.type == AccountType.LIABILITY)
        }

        val grouped = balanceSheetAccounts.groupBy { it.currency.uppercase() }
        var totalAssetsBase = 0L
        var totalLiabilitiesBase = 0L

        val rawSlices = grouped.entries.map { (curr, accs) ->
            val assetsNative = accs.filter { it.type == AccountType.ASSET }.sumOf { it.directBalanceCents }
            val liabsNative = accs.filter { it.type == AccountType.LIABILITY }.sumOf { it.directBalanceCents }
            val assetsBase = CurrencyUtils.convertCents(assetsNative, curr, baseCurrency, ratesMap)
            val liabsBase = CurrencyUtils.convertCents(liabsNative, curr, baseCurrency, ratesMap)
            totalAssetsBase += assetsBase
            totalLiabilitiesBase += liabsBase

            CurrencySlice(
                currencyCode = curr,
                assetsNativeCents = assetsNative,
                liabilitiesNativeCents = liabsNative,
                netNativeCents = assetsNative - liabsNative,
                assetsBaseCents = assetsBase,
                liabilitiesBaseCents = liabsBase,
                netBaseCents = assetsBase - liabsBase,
                shareOfAssetsPct = 0f,
                accountCount = accs.size,
                colorHex = "#0B5D4B"
            )
        }.sortedByDescending { abs(it.assetsBaseCents) + abs(it.liabilitiesBaseCents) }

        val denom = rawSlices.sumOf { max(0L, it.assetsBaseCents) }.coerceAtLeast(1L)
        val finalized = rawSlices.mapIndexed { idx, slice ->
            slice.copy(
                shareOfAssetsPct = (max(0L, slice.assetsBaseCents).toFloat() / denom.toFloat()),
                colorHex = CURRENCY_PALETTE[idx % CURRENCY_PALETTE.size]
            )
        }

        val debtRatio = if (totalAssetsBase > 0L) {
            (max(0L, totalLiabilitiesBase).toFloat() / totalAssetsBase.toFloat()) * 100f
        } else null

        return CurrencyAllocationReport(
            slices = finalized,
            totalAssetsBaseCents = totalAssetsBase,
            totalLiabilitiesBaseCents = totalLiabilitiesBase,
            netWorthBaseCents = totalAssetsBase - totalLiabilitiesBase,
            debtToAssetRatioPct = debtRatio
        )
    }

    private fun signedDelta(accountType: AccountType, splitType: SplitType, amount: Long): Long {
        val isNormalDebit = accountType.normalBalance == BalanceSide.DEBIT
        return if (isNormalDebit) {
            if (splitType == SplitType.DEBIT) amount else -amount
        } else {
            if (splitType == SplitType.CREDIT) amount else -amount
        }
    }

    private fun buildCheckpoints(period: ReportPeriod, startMs: Long, endMs: Long): List<Long> {
        val safeEnd = max(endMs, startMs + 3_600_000L)
        val spanDays = (((safeEnd - startMs) / 86_400_000L).toInt() + 1).coerceAtLeast(1)
        val count = when (period) {
            ReportPeriod.THIS_MONTH, ReportPeriod.LAST_MONTH -> 12
            ReportPeriod.LAST_3_MONTHS -> 13
            ReportPeriod.LAST_6_MONTHS -> 12
            ReportPeriod.THIS_YEAR, ReportPeriod.LAST_12_MONTHS -> 12
            ReportPeriod.ALL_TIME -> 14
            ReportPeriod.CUSTOM -> when {
                spanDays <= 1 -> 2
                spanDays <= 14 -> (spanDays + 1).coerceAtMost(14)
                spanDays <= 95 -> 12
                spanDays <= 365 -> 12
                else -> 14
            }
        }
        val step = (safeEnd - startMs).toDouble() / (count - 1).coerceAtLeast(1)
        return (0 until count).map { i ->
            if (i == count - 1) safeEnd else startMs + (step * i).toLong()
        }
    }

    private fun formatCheckpointShort(
        ts: Long,
        period: ReportPeriod,
        language: AppLanguage,
        spanDays: Int = 30
    ): String {
        val cal = Calendar.getInstance().apply { timeInMillis = ts }
        val months = if (language == AppLanguage.TURKISH) MONTHS_TR else MONTHS_EN
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val month = months[cal.get(Calendar.MONTH)]
        val yr = cal.get(Calendar.YEAR) % 100
        return when (period) {
            ReportPeriod.THIS_MONTH, ReportPeriod.LAST_MONTH -> "$day $month"
            ReportPeriod.LAST_3_MONTHS -> "$day $month"
            ReportPeriod.ALL_TIME -> "$month '$yr"
            ReportPeriod.CUSTOM -> when {
                spanDays <= 120 -> "$day $month"
                spanDays <= 365 -> month
                else -> "$month '$yr"
            }
            else -> month
        }
    }

    private fun formatCheckpointDetail(ts: Long, language: AppLanguage): String {
        val cal = Calendar.getInstance().apply { timeInMillis = ts }
        val months = if (language == AppLanguage.TURKISH) MONTHS_TR else MONTHS_EN
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val month = months[cal.get(Calendar.MONTH)]
        val year = cal.get(Calendar.YEAR)
        return "$day $month $year"
    }

    private fun zeroTime(cal: Calendar) {
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
    }

    private fun endOfDay(cal: Calendar) {
        cal.set(Calendar.HOUR_OF_DAY, 23)
        cal.set(Calendar.MINUTE, 59)
        cal.set(Calendar.SECOND, 59)
        cal.set(Calendar.MILLISECOND, 999)
    }
}
