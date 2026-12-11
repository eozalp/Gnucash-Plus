package com.example

import com.example.ai.InlineMathEvaluator
import com.example.ai.SmartLedgerParser
import com.example.data.importexport.GnuCashImporter
import com.example.data.local.HistoricalRateEntity
import com.example.model.Account
import com.example.model.AccountType
import com.example.model.RecurrenceFrequency
import com.example.model.Split
import com.example.model.SplitType
import com.example.model.TransactionWithSplits
import com.example.ui.i18n.AppLanguage
import com.example.ui.reports.HistoricalRateLookup
import com.example.ui.reports.ReportAnalytics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class BugSprintRegressionTest {

    @Test
    fun reportAnalytics_microUnitsPreservedForHighValueCommodities() {
        val btcAsset = Account(
            id = "acc_btc",
            name = "BTC Wallet",
            type = AccountType.ASSET,
            currency = "BTC"
        )
        val expAcc = Account(
            id = "acc_exp",
            name = "Hosting",
            type = AccountType.EXPENSE,
            currency = "BTC"
        )
        val rates = mapOf("TRY" to 1.0, "BTC" to 3_500_000.0)
        val now = 1_750_000_000_000L
        val txn = TransactionWithSplits(
            id = "t_btc",
            title = "Server",
            timestamp = now,
            currencyCode = "BTC",
            splits = listOf(
                Split("s1", "t_btc", expAcc.id, 0L, SplitType.DEBIT, "BTC", amountMicros = 4_900L, valueMicros = 4_900L),
                Split("s2", "t_btc", btcAsset.id, 0L, SplitType.CREDIT, "BTC", amountMicros = 4_900L, valueMicros = 4_900L)
            )
        )

        val summary = ReportAnalytics.computeCashFlowSummary(
            transactions = listOf(txn),
            accounts = listOf(btcAsset, expAcc),
            range = (now - 86_400_000L) to (now + 86_400_000L),
            ratesMap = rates,
            baseCurrency = "TRY"
        )
        // 0.0049 * 3,500,000 = 17,150 TRY = 1,715,000 kuruş
        assertEquals(1_715_000L, summary.expenseCents)
    }

    @Test
    fun reportAnalytics_sameDayHistoricalRateAppliesToSameDayTransaction() {
        val rateLookup = HistoricalRateLookup(
            historicalRates = listOf(
                HistoricalRateEntity(
                    dateKey = "2025-06-15",
                    currencyCode = "USD",
                    rateToTry = 40.0
                )
            ),
            fallbackRates = mapOf("TRY" to 1.0, "USD" to 35.0)
        )
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            set(2025, Calendar.JUNE, 15, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val converted = rateLookup.convertMicrosToCentsAt(
            amountMicros = 10_000_000L, // $10.00
            fromCurrency = "USD",
            toCurrency = "TRY",
            timestampMs = cal.timeInMillis
        )
        assertEquals(40_000L, converted)
    }

    @Test
    fun reportAnalytics_topTransactionsExcludesExpenseRefunds() {
        val cash = Account(id = "cash", name = "Cash", type = AccountType.ASSET, currency = "TRY")
        val food = Account(id = "food", name = "Food", type = AccountType.EXPENSE, currency = "TRY")
        val now = 1_750_000_000_000L
        val purchase = TransactionWithSplits(
            id = "t_buy",
            title = "Lunch",
            timestamp = now,
            currencyCode = "TRY",
            splits = listOf(
                Split("s1", "t_buy", food.id, 25_000L, SplitType.DEBIT, "TRY", valueCents = 25_000L),
                Split("s2", "t_buy", cash.id, 25_000L, SplitType.CREDIT, "TRY", valueCents = 25_000L)
            )
        )
        val refund = TransactionWithSplits(
            id = "t_ref",
            title = "Big Refund",
            timestamp = now + 1000L,
            currencyCode = "TRY",
            splits = listOf(
                Split("s3", "t_ref", cash.id, 90_000L, SplitType.DEBIT, "TRY", valueCents = 90_000L),
                Split("s4", "t_ref", food.id, 90_000L, SplitType.CREDIT, "TRY", valueCents = 90_000L)
            )
        )
        val top = ReportAnalytics.computeTopTransactions(
            transactions = listOf(purchase, refund),
            accounts = listOf(cash, food),
            targetType = AccountType.EXPENSE,
            range = (now - 86_400_000L) to (now + 86_400_000L),
            ratesMap = mapOf("TRY" to 1.0),
            baseCurrency = "TRY"
        )
        assertEquals(1, top.size)
        assertEquals("t_buy", top.first().transactionId)
    }

    @Test
    fun smartInput_turkishDecimalsAndLeadingZeroSubUnits() {
        assertEquals(0.5, InlineMathEvaluator.evaluateExpression("0,500")!!, 0.0001)
        assertEquals(0.5, InlineMathEvaluator.evaluateExpression("0.500")!!, 0.0001)
        assertEquals(1.0, InlineMathEvaluator.evaluateExpression("0,500 + 0,500")!!, 0.0001)

        val accounts = listOf(
            Account(id = "cash", name = "Nakit", type = AccountType.ASSET, currency = "TRY"),
            Account(id = "food", name = "Yemek", type = AccountType.EXPENSE, currency = "TRY")
        )
        val parsed = SmartLedgerParser.parse(
            memoId = "m1",
            text = "kahve 12,50, yemek 20",
            accounts = accounts,
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH
        )
        assertEquals(2, parsed.proposals.size)
        assertEquals(1250L, parsed.proposals[0].amountCents)
        assertEquals(2000L, parsed.proposals[1].amountCents)
    }

    @Test
    fun gnuCashImporter_parseCleanDecimalHandlesUsThousandsAndTurkishDecimal() {
        assertEquals(1000.0, GnuCashImporter.parseCleanDecimalOrNull("1,000")!!, 0.0001)
        assertEquals(1234567.0, GnuCashImporter.parseCleanDecimalOrNull("1,234,567")!!, 0.0001)
        assertEquals(12.5, GnuCashImporter.parseCleanDecimalOrNull("12,50")!!, 0.0001)
        assertEquals(0.5, GnuCashImporter.parseCleanDecimalOrNull("0,500")!!, 0.0001)
        assertEquals(1250.75, GnuCashImporter.parseCleanDecimalOrNull("1.250,75")!!, 0.0001)
        assertEquals(1250.75, GnuCashImporter.parseCleanDecimalOrNull("$1,250.75")!!, 0.0001)
    }

    @Test
    fun scheduledRecurrence_monthlyPreservesEndOfMonthAnchor() {
        val jan31 = Calendar.getInstance().apply {
            set(2025, Calendar.JANUARY, 31, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val feb = RecurrenceFrequency.MONTHLY.nextRunDateFrom(jan31, preferredDayOfMonth = 31)
        val febCal = Calendar.getInstance().apply { timeInMillis = feb }
        assertEquals(Calendar.FEBRUARY, febCal.get(Calendar.MONTH))
        assertEquals(28, febCal.get(Calendar.DAY_OF_MONTH))

        val mar = RecurrenceFrequency.MONTHLY.nextRunDateFrom(feb, preferredDayOfMonth = 31)
        val marCal = Calendar.getInstance().apply { timeInMillis = mar }
        assertEquals(Calendar.MARCH, marCal.get(Calendar.MONTH))
        assertEquals(31, marCal.get(Calendar.DAY_OF_MONTH))
        assertTrue(mar > feb)
    }

    @Test
    fun smartInput_dollarSignInAccountNameDoesNotHijackCurrency() {
        val kasaDollar = Account(id = "kasa_d", name = "Kasa$", type = AccountType.ASSET, currency = "TRY")
        val spacedDollar = Account(id = "nakit_d", name = "Nakit $", type = AccountType.ASSET, currency = "TRY")
        val food = Account(id = "food", name = "Yemek", type = AccountType.EXPENSE, currency = "TRY")
        val accounts = listOf(kasaDollar, spacedDollar, food)

        // Autocomplete must quote accounts containing `$` or other special parser chars
        assertEquals("@\"Kasa$\"", com.example.ai.SmartAutocompleteEngine.formatTagInsertion("@", "Kasa$"))
        assertEquals("@\"Nakit $\"", com.example.ai.SmartAutocompleteEngine.formatTagInsertion("@", "Nakit $"))

        // Quoted or unquoted @tag with `$` must NOT switch currency to USD
        val p1 = SmartLedgerParser.parse(
            memoId = "m_q",
            text = "@\"Nakit $\" 250 #Yemek",
            accounts = accounts,
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH
        )
        assertEquals(1, p1.proposals.size)
        assertEquals("TRY", p1.proposals[0].currencyCode)
        assertEquals(spacedDollar.id, p1.proposals[0].fromAccountId)

        val p2 = SmartLedgerParser.parse(
            memoId = "m_u",
            text = "@Kasa$ 250 #Yemek",
            accounts = accounts,
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH
        )
        assertEquals(1, p2.proposals.size)
        assertEquals("TRY", p2.proposals[0].currencyCode)
        assertEquals(kasaDollar.id, p2.proposals[0].fromAccountId)

        // Genuine USD amount must still detect USD
        val pUsd = SmartLedgerParser.parse(
            memoId = "m_usd",
            text = "@\"Nakit $\" 85$ #Yemek",
            accounts = accounts,
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH
        )
        assertEquals(1, pUsd.proposals.size)
        assertEquals("USD", pUsd.proposals[0].currencyCode)
        assertEquals(8500L, pUsd.proposals[0].amountCents)
    }
}
