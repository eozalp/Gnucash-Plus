package com.example

import com.example.ai.InlineMathEvaluator
import com.example.ai.SmartLedgerParser
import com.example.data.importexport.GnuCashImporter
import com.example.data.local.HistoricalRateEntity
import com.example.data.repository.ExportFormat
import com.example.data.repository.GnuCashRepository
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

    @Test
    fun importExport_singlePassSha256AndSemicolonCsvWithValueColumn() {
        val csv = """
            Date;Transaction ID;Description;Full Account Name;Split Type;Currency;Amount;Value;Memo;Reconciled
            2025-06-15;tx1;Coffee;Expenses:Food;DEBIT;USD;10,00;350,00;Morning;n
            2025-06-15;tx1;Coffee;Assets:Cash;CREDIT;TRY;-350,00;-350,00;Morning;n
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val expectedSha = com.example.data.backup.LedgerBackupManager
            .computeStreamSha256(java.io.ByteArrayInputStream(csv)).first

        val parsed = GnuCashImporter.parseStream(
            inputStream = java.io.ByteArrayInputStream(csv),
            fileName = "shop_ledger.csv",
            defaultCurrency = "TRY"
        )
        assertEquals("CSV", parsed.formatLabel)
        assertEquals(expectedSha, parsed.sourceSha256)
        assertEquals(csv.size.toLong(), parsed.sourceBytes)
        assertEquals(1, parsed.transactions.size)
        assertEquals(2, parsed.splits.size)

        val usdSplit = parsed.splits.first { it.currencyCode == "USD" }
        assertEquals(1000L, usdSplit.amountCents)
        assertEquals(35000L, usdSplit.valueCents)
    }

    @Test
    fun importExport_gdateSlotPreservesExactCalendarDay() {
        val xml = """
            <?xml version="1.0" encoding="utf-8" ?>
            <gnc-v2 xmlns:gnc="http://www.gnucash.org/XML/gnc"
                    xmlns:act="http://www.gnucash.org/XML/act"
                    xmlns:cmdty="http://www.gnucash.org/XML/cmdty"
                    xmlns:trn="http://www.gnucash.org/XML/trn"
                    xmlns:ts="http://www.gnucash.org/XML/ts"
                    xmlns:split="http://www.gnucash.org/XML/split"
                    xmlns:slot="http://www.gnucash.org/XML/slot">
              <gnc:book version="2.0.0">
                <gnc:account version="2.0.0">
                  <act:name>Root Account</act:name>
                  <act:id type="guid">00000000000000000000000000000001</act:id>
                  <act:type>ROOT</act:type>
                </gnc:account>
                <gnc:account version="2.0.0">
                  <act:name>Cash</act:name>
                  <act:id type="guid">00000000000000000000000000000002</act:id>
                  <act:type>ASSET</act:type>
                  <act:commodity><cmdty:space>CURRENCY</cmdty:space><cmdty:id>TRY</cmdty:id></act:commodity>
                  <act:parent type="guid">00000000000000000000000000000001</act:parent>
                </gnc:account>
                <gnc:account version="2.0.0">
                  <act:name>Food</act:name>
                  <act:id type="guid">00000000000000000000000000000003</act:id>
                  <act:type>EXPENSE</act:type>
                  <act:commodity><cmdty:space>CURRENCY</cmdty:space><cmdty:id>TRY</cmdty:id></act:commodity>
                  <act:parent type="guid">00000000000000000000000000000001</act:parent>
                </gnc:account>
                <gnc:transaction version="2.0.0">
                  <trn:id type="guid">00000000000000000000000000000010</trn:id>
                  <trn:currency><cmdty:space>CURRENCY</cmdty:space><cmdty:id>TRY</cmdty:id></trn:currency>
                  <trn:date-posted><ts:date>2025-06-14 23:00:00 +0000</ts:date></trn:date-posted>
                  <trn:description>Midnight Sale</trn:description>
                  <trn:slots>
                    <slot>
                      <slot:key>date-posted</slot:key>
                      <slot:value type="gdate"><gdate>2025-06-15</gdate></slot:value>
                    </slot>
                  </trn:slots>
                  <trn:splits>
                    <trn:split>
                      <split:id type="guid">00000000000000000000000000000011</split:id>
                      <split:value>10000/100</split:value>
                      <split:quantity>10000/100</split:quantity>
                      <split:account type="guid">00000000000000000000000000000003</split:account>
                    </trn:split>
                    <trn:split>
                      <split:id type="guid">00000000000000000000000000000012</split:id>
                      <split:value>-10000/100</split:value>
                      <split:quantity>-10000/100</split:quantity>
                      <split:account type="guid">00000000000000000000000000000002</split:account>
                    </trn:split>
                  </trn:splits>
                </gnc:transaction>
              </gnc:book>
            </gnc-v2>
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val parsed = GnuCashImporter.parseStream(
            inputStream = java.io.ByteArrayInputStream(xml),
            fileName = "test.gnucash",
            defaultCurrency = "TRY"
        )
        assertEquals(1, parsed.transactions.size)
        val cal = Calendar.getInstance().apply { timeInMillis = parsed.transactions[0].timestamp }
        assertEquals(2025, cal.get(Calendar.YEAR))
        assertEquals(Calendar.JUNE, cal.get(Calendar.MONTH))
        assertEquals(15, cal.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun smartInput_perBlockAndPerLegIndependentDates() {
        val cash = Account(id = "cash", name = "Nakit", type = AccountType.ASSET, currency = "TRY")
        val bank = Account(id = "bank", name = "Banka", type = AccountType.ASSET, currency = "TRY")
        val food = Account(id = "food", name = "Yemek", type = AccountType.EXPENSE, currency = "TRY")
        val road = Account(id = "road", name = "Yol", type = AccountType.EXPENSE, currency = "TRY")
        val accounts = listOf(cash, bank, food, road)

        val fixedNow = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 14, 11, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        fun dayOfMonth(ts: Long): Int = Calendar.getInstance().apply { timeInMillis = ts }.get(Calendar.DAY_OF_MONTH)

        // 1. Separate `:` blocks with different dates (`^bugun` vs `^dun`)
        val colonRes = SmartLedgerParser.parse(
            memoId = "m_dates_colon",
            text = "nakit -> 800 yemek ^bugun : banka -> 200 yol ^dun",
            accounts = accounts,
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH,
            nowMs = fixedNow
        )
        assertEquals(2, colonRes.proposals.size)
        assertEquals(14, dayOfMonth(colonRes.proposals[0].createdAt))
        assertEquals(13, dayOfMonth(colonRes.proposals[1].createdAt))

        // 2. `^dun` in block 1 must NOT bleed into block 2 after `:`
        val noBleedRes = SmartLedgerParser.parse(
            memoId = "m_dates_nobleed",
            text = "nakit -> 800 yemek ^dun : banka -> 200 yol",
            accounts = accounts,
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH,
            nowMs = fixedNow
        )
        assertEquals(2, noBleedRes.proposals.size)
        assertEquals(13, dayOfMonth(noBleedRes.proposals[0].createdAt))
        assertEquals(14, dayOfMonth(noBleedRes.proposals[1].createdAt))

        // 3. Per-leg dates inside `+` split on the same line
        val plusRes = SmartLedgerParser.parse(
            memoId = "m_dates_plus",
            text = "nakit -> 800 yemek ^bugun + 200 yol ^dun",
            accounts = accounts,
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH,
            nowMs = fixedNow
        )
        assertEquals(2, plusRes.proposals.size)
        assertEquals(14, dayOfMonth(plusRes.proposals[0].createdAt))
        assertEquals(13, dayOfMonth(plusRes.proposals[1].createdAt))
    }

    @Test
    fun gnuCashXml_preservesBookAndRootGuids_rehomesRootSplits_andExportsChronologically() {
        val bookGuid = "2955aee0254e4b9391ff8e07c942bdf6"
        val rootGuid = "a6cb26f377e4ecbd6d5122484a4e283b"
        val cashGuid = "378e092ed7a348408c8f68390a1624e7"
        val xml = """
            <?xml version="1.0" encoding="utf-8" ?>
            <gnc-v2 xmlns:gnc="http://www.gnucash.org/XML/gnc"
                    xmlns:book="http://www.gnucash.org/XML/book"
                    xmlns:act="http://www.gnucash.org/XML/act"
                    xmlns:cmdty="http://www.gnucash.org/XML/cmdty"
                    xmlns:trn="http://www.gnucash.org/XML/trn"
                    xmlns:ts="http://www.gnucash.org/XML/ts"
                    xmlns:split="http://www.gnucash.org/XML/split"
                    xmlns:slot="http://www.gnucash.org/XML/slot">
              <gnc:book version="2.0.0">
                <book:id type="guid">$bookGuid</book:id>
                <gnc:account version="2.0.0">
                  <act:name>Root Account</act:name>
                  <act:id type="guid">$rootGuid</act:id>
                  <act:type>ROOT</act:type>
                </gnc:account>
                <gnc:account version="2.0.0">
                  <act:name>Bank</act:name>
                  <act:id type="guid">$cashGuid</act:id>
                  <act:type>CASH</act:type>
                  <act:commodity><cmdty:space>CURRENCY</cmdty:space><cmdty:id>TRY</cmdty:id></act:commodity>
                  <act:parent type="guid">$rootGuid</act:parent>
                </gnc:account>
                <gnc:transaction version="2.0.0">
                  <trn:id type="guid">00000000000000000000000000000022</trn:id>
                  <trn:currency><cmdty:space>CURRENCY</cmdty:space><cmdty:id>TRY</cmdty:id></trn:currency>
                  <trn:date-posted><ts:date>2026-12-14 12:00:00 +0000</ts:date></trn:date-posted>
                  <trn:description>Newer Txn</trn:description>
                  <trn:splits>
                    <trn:split>
                      <split:id type="guid">00000000000000000000000000000121</split:id>
                      <split:value>50000/100</split:value>
                      <split:quantity>50000/100</split:quantity>
                      <split:account type="guid">$cashGuid</split:account>
                    </trn:split>
                    <trn:split>
                      <split:id type="guid">00000000000000000000000000000122</split:id>
                      <split:value>-50000/100</split:value>
                      <split:quantity>-50000/100</split:quantity>
                      <split:account type="guid">$rootGuid</split:account>
                    </trn:split>
                  </trn:splits>
                </gnc:transaction>
                <gnc:transaction version="2.0.0">
                  <trn:id type="guid">00000000000000000000000000000011</trn:id>
                  <trn:currency><cmdty:space>CURRENCY</cmdty:space><cmdty:id>TRY</cmdty:id></trn:currency>
                  <trn:date-posted><ts:date>2025-03-03 00:00:00 +0000</ts:date></trn:date-posted>
                  <trn:description>Older Txn</trn:description>
                  <trn:splits>
                    <trn:split>
                      <split:id type="guid">00000000000000000000000000000111</split:id>
                      <split:value>124500/100</split:value>
                      <split:quantity>124500/100</split:quantity>
                      <split:account type="guid">$rootGuid</split:account>
                    </trn:split>
                    <trn:split>
                      <split:id type="guid">00000000000000000000000000000112</split:id>
                      <split:value>-124500/100</split:value>
                      <split:quantity>-124500/100</split:quantity>
                      <split:account type="guid">$cashGuid</split:account>
                    </trn:split>
                  </trn:splits>
                </gnc:transaction>
              </gnc:book>
            </gnc-v2>
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val parsed = GnuCashImporter.parseStream(
            inputStream = xml.inputStream(),
            fileName = "compat.gnucash",
            defaultCurrency = "TRY"
        )
        assertEquals(bookGuid, parsed.sourceBookGuid)
        assertEquals(rootGuid, parsed.sourceRootAccountGuid)
        // Both transactions must keep both legs (root splits re-homed to hidden Imbalance-TRY)
        assertEquals(2, parsed.transactions.size)
        assertEquals(4, parsed.splits.size)

        val out = java.io.StringWriter()
        GnuCashRepository.writeExportToWriter(
            format = ExportFormat.GNUCASH_XML,
            writer = out,
            accountsList = parsed.accounts,
            accountsById = parsed.accounts.associateBy { it.id },
            transactions = parsed.transactions,
            splitsByTxn = parsed.splits.groupBy { it.transactionId },
            bookId = "local_book_id",
            bookGuidOverride = parsed.sourceBookGuid,
            rootGuidOverride = parsed.sourceRootAccountGuid
        )
        val exported = out.toString()
        assertTrue(exported.contains("<book:id type=\"guid\">$bookGuid</book:id>"))
        assertTrue(exported.contains("<act:id type=\"guid\">$rootGuid</act:id>"))
        // Older transaction must be exported before Newer transaction (canonical chronological order)
        val olderIdx = exported.indexOf("Older Txn")
        val newerIdx = exported.indexOf("Newer Txn")
        assertTrue("Expected chronological order (Older before Newer)", olderIdx in 1 until newerIdx)
    }
}
