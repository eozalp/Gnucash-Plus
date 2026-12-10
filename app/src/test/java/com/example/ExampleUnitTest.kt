package com.example

import com.example.ai.InlineMathEvaluator
import com.example.ai.ParseInputStyle
import com.example.ai.SmartAutocompleteEngine
import com.example.ai.SmartLedgerParser
import com.example.ai.SuggestionKind
import com.example.data.local.MerchantRuleEntity
import com.example.data.repository.HistoricalLedgerExample
import com.example.model.Account
import com.example.model.AccountType
import com.example.model.BalanceSide
import com.example.model.Split
import com.example.model.SplitType
import com.example.model.SupportedCurrencies
import com.example.model.TransactionWithSplits
import com.example.ui.i18n.AppLanguage
import com.example.ui.theme.maskIfPrivate
import com.example.ui.util.CurrencyUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class ExampleUnitTest {

    @Test
    fun currencyFormatting_formatsBothTurkishAndUsLocales() {
        val trLocale = Locale.forLanguageTag("tr-TR")
        assertEquals("₺1.250,75", CurrencyUtils.formatCents(125075L, "TRY", trLocale))
        assertEquals("-₺5,00", CurrencyUtils.formatCents(-500L, "TRY", trLocale))

        assertEquals("$12.50", CurrencyUtils.formatCents(1250L, "USD", Locale.US))
        assertEquals("-$5.00", CurrencyUtils.formatCents(-500L, "$", Locale.US))
        assertEquals("€0.00", CurrencyUtils.formatCents(0L, "EUR", Locale.US))
        assertEquals("$1,250.75", CurrencyUtils.formatCents(125075L, "$", Locale.US))
    }

    @Test
    fun currencyConversion_convertsBetweenTryUsdEurAndXau() {
        val rates = mapOf(
            "TRY" to 1.0,
            "USD" to 35.0,
            "EUR" to 40.0,
            "XAU" to 3000.0
        )
        // $10.00 (1000 cents) -> ₺350.00 (35000 kuruş)
        assertEquals(35000L, CurrencyUtils.convertCents(1000L, "USD", "TRY", rates))
        // ₺400.00 (40000 kuruş) -> €10.00 (1000 cents)
        assertEquals(1000L, CurrencyUtils.convertCents(40000L, "TRY", "EUR", rates))
        // $100.00 -> €87.50 (100 * 35 / 40 = 87.50)
        assertEquals(8750L, CurrencyUtils.convertCents(10000L, "USD", "EUR", rates))
        // 1 gr gold (100 minor units) -> ₺3,000.00 (300000 kuruş)
        assertEquals(300000L, CurrencyUtils.convertCents(100L, "XAU", "TRY", rates))
        // Same currency is identity
        assertEquals(12345L, CurrencyUtils.convertCents(12345L, "TRY", "TRY", rates))
    }

    @Test
    fun supportedCurrencies_normalizesTurkishAndEnglishAliases() {
        assertEquals("TRY", SupportedCurrencies.normalizeCode("TL"))
        assertEquals("TRY", SupportedCurrencies.normalizeCode("₺"))
        assertEquals("TRY", SupportedCurrencies.normalizeCode("türk lirası"))
        assertEquals("USD", SupportedCurrencies.normalizeCode("dolar"))
        assertEquals("USD", SupportedCurrencies.normalizeCode("$"))
        assertEquals("EUR", SupportedCurrencies.normalizeCode("euro"))
        assertEquals("XAU", SupportedCurrencies.normalizeCode("altın"))
        assertEquals("GBP", SupportedCurrencies.normalizeCode("sterlin"))
    }

    @Test
    fun doubleEntryTransaction_verifiesBalanceSameAndCrossCurrency() {
        val balancedTxn = TransactionWithSplits(
            id = "t1",
            title = "Market",
            timestamp = 1000L,
            currencyCode = "TRY",
            splits = listOf(
                Split("s1", "t1", "acc_groceries", 50000L, SplitType.DEBIT, "TRY"),
                Split("s2", "t1", "acc_cash", 50000L, SplitType.CREDIT, "TRY")
            )
        )
        assertTrue(balancedTxn.isBalanced)
        assertEquals(50000L, balancedTxn.totalAmountCents)

        val unbalancedTxn = TransactionWithSplits(
            id = "t2",
            title = "Erroneous",
            timestamp = 1000L,
            currencyCode = "TRY",
            splits = listOf(
                Split("s1", "t2", "acc_groceries", 5000L, SplitType.DEBIT, "TRY"),
                Split("s2", "t2", "acc_cash", 3000L, SplitType.CREDIT, "TRY")
            )
        )
        assertFalse(unbalancedTxn.isBalanced)

        val crossCurrencyTxn = TransactionWithSplits(
            id = "t3",
            title = "USD Exchange",
            timestamp = 1000L,
            currencyCode = "USD",
            splits = listOf(
                Split("s1", "t3", "acc_usd_bank", 10000L, SplitType.DEBIT, "USD"),
                Split("s2", "t3", "acc_try_bank", 360000L, SplitType.CREDIT, "TRY")
            )
        )
        assertTrue(crossCurrencyTxn.isBalanced)
    }

    @Test
    fun smartParser_shorthandArrowsTagsNestedPathsAndNotes() {
        val accounts = listOf(
            Account(id = "root_a", name = "100 Varlıklar", type = AccountType.ASSET, isPlaceholder = true),
            Account(id = "money", name = "120 Para", type = AccountType.ASSET, parentId = "root_a", isPlaceholder = true),
            Account(id = "cash", name = "121 Nakit", type = AccountType.ASSET, parentId = "money", currency = "TRY"),
            Account(id = "bank", name = "122 Banka", type = AccountType.ASSET, parentId = "money", currency = "TRY"),
            Account(id = "inv", name = "110 Mal", type = AccountType.ASSET, parentId = "root_a", isPlaceholder = true),
            Account(id = "ring", name = "Gümüş Erkek Yüzük", type = AccountType.ASSET, parentId = "inv", currency = "TRY"),
            Account(id = "bijuteri", name = "Bijuteri Yüzük", type = AccountType.ASSET, parentId = "inv", currency = "TRY"),
            Account(id = "card", name = "Kredi Kartı", type = AccountType.LIABILITY, currency = "TRY"),
            Account(id = "food", name = "Yemek", type = AccountType.EXPENSE, currency = "TRY"),
            Account(id = "market", name = "Market", type = AccountType.EXPENSE, currency = "TRY"),
            Account(id = "salary", name = "Maaş Geliri", type = AccountType.INCOME, currency = "TRY")
        )

        // 1. Forward arrow: `nakit -> yemek 450`
        val r1 = SmartLedgerParser.parse("m1", "nakit -> yemek 450", accounts, "TRY", AppLanguage.TURKISH)
        assertTrue(r1.isSuccess)
        assertEquals(ParseInputStyle.SHORTHAND_SYNTAX, r1.style)
        assertEquals(1, r1.proposals.size)
        assertEquals("cash", r1.proposals[0].fromAccountId)
        assertEquals("food", r1.proposals[0].toAccountId)
        assertEquals(45000L, r1.proposals[0].amountCents)

        // 2. Reverse arrow: `yemek <- kart 450`
        val r2 = SmartLedgerParser.parse("m2", "yemek <- kart 450", accounts, "TRY", AppLanguage.TURKISH)
        assertTrue(r2.isSuccess)
        assertEquals("card", r2.proposals[0].fromAccountId)
        assertEquals("food", r2.proposals[0].toAccountId)
        assertEquals(45000L, r2.proposals[0].amountCents)

        // 3. Nested path with `>` + multiple items with `+` + note `//`
        val r3 = SmartLedgerParser.parse(
            "m3",
            "banka -> 110 mal>gümüş erkek yüzük 700 + bijuteri 800 // toptan alım",
            accounts,
            "TRY",
            AppLanguage.TURKISH
        )
        assertTrue(r3.isSuccess)
        assertEquals(2, r3.proposals.size)
        assertEquals("bank", r3.proposals[0].fromAccountId)
        assertEquals("ring", r3.proposals[0].toAccountId)
        assertEquals(70000L, r3.proposals[0].amountCents)
        assertEquals("toptan alım", r3.proposals[0].note)
        assertEquals("bank", r3.proposals[1].fromAccountId)
        assertEquals("bijuteri", r3.proposals[1].toAccountId)
        assertEquals(80000L, r3.proposals[1].amountCents)

        // 4. `@source` mixed groups in one line
        val r4 = SmartLedgerParser.parse(
            "m4",
            "@nakit 700 gümüş yüzük + 800 bijuteri, @banka 600 yemek",
            accounts,
            "TRY",
            AppLanguage.TURKISH
        )
        assertTrue(r4.isSuccess)
        assertEquals(3, r4.proposals.size)
        assertEquals("cash", r4.proposals[0].fromAccountId)
        assertEquals("ring", r4.proposals[0].toAccountId)
        assertEquals("cash", r4.proposals[1].fromAccountId)
        assertEquals("bijuteri", r4.proposals[1].toAccountId)
        assertEquals("bank", r4.proposals[2].fromAccountId)
        assertEquals("food", r4.proposals[2].toAccountId)

        // 5. `#target` + `@source` + `// note`
        val r5 = SmartLedgerParser.parse(
            "m5",
            "450 migros @kart #market // haftalık",
            accounts,
            "TRY",
            AppLanguage.TURKISH
        )
        assertTrue(r5.isSuccess)
        assertEquals("card", r5.proposals[0].fromAccountId)
        assertEquals("market", r5.proposals[0].toAccountId)
        assertEquals(45000L, r5.proposals[0].amountCents)
        assertEquals("haftalık", r5.proposals[0].note)

        // 6. `+income` prefix
        val r6 = SmartLedgerParser.parse("m6", "+50000 maaş #banka", accounts, "TRY", AppLanguage.TURKISH)
        assertTrue(r6.isSuccess)
        assertEquals("salary", r6.proposals[0].fromAccountId)
        assertEquals("bank", r6.proposals[0].toAccountId)
        assertEquals(5_000_000L, r6.proposals[0].amountCents)

        // 7. Transfer arrow
        val r7 = SmartLedgerParser.parse("m7", "transfer 5000 banka -> nakit", accounts, "TRY", AppLanguage.TURKISH)
        assertTrue(r7.isSuccess)
        assertEquals("bank", r7.proposals[0].fromAccountId)
        assertEquals("cash", r7.proposals[0].toAccountId)
        assertEquals(500_000L, r7.proposals[0].amountCents)
    }

    @Test
    fun accountTypeNormalBalances_areCorrect() {
        assertEquals(BalanceSide.DEBIT, AccountType.ASSET.normalBalance)
        assertEquals(BalanceSide.DEBIT, AccountType.EXPENSE.normalBalance)
        assertEquals(BalanceSide.CREDIT, AccountType.LIABILITY.normalBalance)
        assertEquals(BalanceSide.CREDIT, AccountType.INCOME.normalBalance)
        assertEquals(BalanceSide.CREDIT, AccountType.EQUITY.normalBalance)
    }

    @Test
    fun gnuCashImporter_parsesFractionAndQifAndCsv() {
        assertEquals(-45050L, com.example.data.importexport.GnuCashImporter.parseGnuCashFractionToCents("-45050/100"))
        assertEquals(1500L, com.example.data.importexport.GnuCashImporter.parseGnuCashFractionToCents("15/1"))

        val qif = """
            !Account
            NVadesiz TL
            TBank
            ^
            !Type:Bank
            D2026-12-01
            PMigros
            T-450.50
            LMarket
            MMutfak alışverişi
            ^
        """.trimIndent()
        val qifBook = com.example.data.importexport.GnuCashImporter.parseStream(
            qif.byteInputStream(),
            "backup.qif",
            "TRY"
        )
        assertEquals("QIF", qifBook.formatLabel)
        assertEquals(1, qifBook.transactions.size)
        assertEquals(2, qifBook.splits.size)
        assertEquals("Migros", qifBook.transactions.first().title)

        val csv = """
            Date,Transaction ID,Number,Description,Account,Split Type,Currency,Amount,Memo,Reconciled
            "2026-12-02","txn_1","","Kahve","Restoran","DEBIT","TRY","180.00","Latte","n"
            "2026-12-02","txn_1","","Kahve","Cüzdan (TL)","CREDIT","TRY","180.00","Latte","n"
        """.trimIndent()
        val csvBook = com.example.data.importexport.GnuCashImporter.parseStream(
            csv.byteInputStream(),
            "export.csv",
            "TRY"
        )
        assertEquals("CSV", csvBook.formatLabel)
        assertEquals(2, csvBook.accounts.size)
        assertEquals(1, csvBook.transactions.size)
        assertEquals(2, csvBook.splits.size)
    }

    @Test
    fun gnuCashImporter_parsesGzippedGnuCashXml() {
        val xml = """
            <?xml version="1.0" encoding="utf-8" ?>
            <gnc-v2 xmlns:gnc="http://www.gnucash.org/XML/gnc" xmlns:act="http://www.gnucash.org/XML/act" xmlns:trn="http://www.gnucash.org/XML/trn" xmlns:split="http://www.gnucash.org/XML/split" xmlns:cmdty="http://www.gnucash.org/XML/cmdty" xmlns:ts="http://www.gnucash.org/XML/ts">
              <gnc:book version="2.0.0">
                <gnc:account version="2.0.0">
                  <act:name>Root Account</act:name>
                  <act:id type="guid">root-1</act:id>
                  <act:type>ROOT</act:type>
                </gnc:account>
                <gnc:account version="2.0.0">
                  <act:name>Banka TL</act:name>
                  <act:id type="guid">acc-bank</act:id>
                  <act:type>BANK</act:type>
                  <act:commodity><cmdty:space>CURRENCY</cmdty:space><cmdty:id>TRY</cmdty:id></act:commodity>
                  <act:parent type="guid">root-1</act:parent>
                </gnc:account>
                <gnc:account version="2.0.0">
                  <act:name>Market</act:name>
                  <act:id type="guid">acc-market</act:id>
                  <act:type>EXPENSE</act:type>
                  <act:commodity><cmdty:space>CURRENCY</cmdty:space><cmdty:id>TRY</cmdty:id></act:commodity>
                  <act:parent type="guid">root-1</act:parent>
                </gnc:account>
                <gnc:transaction version="2.0.0">
                  <trn:id type="guid">txn-1</trn:id>
                  <trn:currency><cmdty:space>CURRENCY</cmdty:space><cmdty:id>TRY</cmdty:id></trn:currency>
                  <trn:date-posted><ts:date>2026-12-03 10:30:00 +0300</ts:date></trn:date-posted>
                  <trn:description>Migros Alışveriş</trn:description>
                  <trn:splits>
                    <trn:split>
                      <split:id type="guid">sp-1</split:id>
                      <split:reconciled-state>c</split:reconciled-state>
                      <split:value>62550/100</split:value>
                      <split:quantity>62550/100</split:quantity>
                      <split:account type="guid">acc-market</split:account>
                    </trn:split>
                    <trn:split>
                      <split:id type="guid">sp-2</split:id>
                      <split:reconciled-state>c</split:reconciled-state>
                      <split:value>-62550/100</split:value>
                      <split:quantity>-62550/100</split:quantity>
                      <split:account type="guid">acc-bank</split:account>
                    </trn:split>
                  </trn:splits>
                </gnc:transaction>
              </gnc:book>
            </gnc-v2>
        """.trimIndent()

        // Compress with GZIP just like desktop GnuCash .gnucash files
        val baos = java.io.ByteArrayOutputStream()
        java.util.zip.GZIPOutputStream(baos).use { it.write(xml.toByteArray(Charsets.UTF_8)) }

        val book = com.example.data.importexport.GnuCashImporter.parseStream(
            baos.toByteArray().inputStream(),
            "my_finances.gnucash",
            "TRY"
        )
        assertEquals("GnuCash XML", book.formatLabel)
        // Root account stripped, 2 real accounts detached to parentId = null
        assertEquals(2, book.accounts.size)
        assertTrue(book.accounts.all { it.parentId == null })
        assertEquals(1, book.transactions.size)
        assertEquals("Migros Alışveriş", book.transactions.first().title)
        assertEquals(2, book.splits.size)
        assertEquals(62550L, book.splits.first { it.type == SplitType.DEBIT }.amountCents)
        assertEquals(62550L, book.splits.first { it.type == SplitType.CREDIT }.amountCents)
    }

    @Test
    fun smartParser_handlesNaturalTurkishAndEnglishMultiItemAndMixedSources() {
        val accPara = Account(id = "p_120", name = "120 Para", type = AccountType.ASSET, isPlaceholder = true)
        val accNakit = Account(id = "a_nakit", name = "# 121 Nakit##", type = AccountType.ASSET, parentId = "p_120")
        val accBanka = Account(id = "a_banka", name = "Garanti Banka", type = AccountType.ASSET, parentId = "p_120")
        val accCard = Account(id = "a_card", name = "Credit Card", type = AccountType.LIABILITY)
        val accMalParent = Account(id = "a_110_mal", name = "110 Mal", type = AccountType.ASSET, isPlaceholder = false)
        val accGumusRing = Account(id = "a_ring", name = "Gümüş Erkek Yüzük", type = AccountType.ASSET, parentId = "a_110_mal")
        val accGumusNeck = Account(id = "a_neck", name = "Gümüş Kolye", type = AccountType.ASSET, parentId = "a_110_mal")
        val accBijuteri = Account(id = "a_bijuteri", name = "Bijuteri", type = AccountType.ASSET, parentId = "a_110_mal")
        val accKehribar = Account(id = "a_kehribar", name = "Kehribar", type = AccountType.ASSET, parentId = "a_110_mal")
        val accYemek = Account(id = "a_yemek", name = "Yemek", type = AccountType.EXPENSE)
        val accGroceries = Account(id = "a_groceries", name = "Groceries", type = AccountType.EXPENSE, currency = "USD")
        val accCoffee = Account(id = "a_coffee", name = "Coffee & Cafe", type = AccountType.EXPENSE, currency = "USD")
        val accFuel = Account(id = "a_fuel", name = "Fuel", type = AccountType.EXPENSE, currency = "USD")
        val accCashUsd = Account(id = "a_cash_usd", name = "Cash Wallet", type = AccountType.ASSET, currency = "USD")

        val trAccounts = listOf(
            accPara, accNakit, accBanka, accMalParent, accGumusRing, accGumusNeck, accBijuteri, accKehribar, accYemek
        )

        // 1. Shared-source Turkish multi-item sentence
        val sharedRes = SmartLedgerParser.parse(
            memoId = "m_shared",
            text = "hepsi nakit ile alındı. 3000 gümüş erkek yüzük 4000 gümüş kolye 400 bijuteri yüzük",
            accounts = trAccounts,
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH
        )
        assertTrue(sharedRes.isSuccess)
        assertEquals(3, sharedRes.proposals.size)
        assertEquals(740_000L, sharedRes.proposals.sumOf { it.amountCents })
        assertTrue(sharedRes.proposals.all { it.fromAccountId == "a_nakit" })
        assertEquals(listOf("a_ring", "a_neck", "a_bijuteri"), sharedRes.proposals.map { it.toAccountId })

        // 2. Mixed payment sources (nakit vs banka) in one Turkish sentence
        val mixedTr = SmartLedgerParser.parse(
            memoId = "m_mixed_tr",
            text = "nakit ile 700 gümüş yüzük 800 bijuteri kolye, banka ile 600 kehribar kolye 700 yemek",
            accounts = trAccounts,
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH
        )
        assertTrue(mixedTr.isSuccess)
        assertEquals(4, mixedTr.proposals.size)
        assertEquals(listOf(70_000L, 80_000L, 60_000L, 70_000L), mixedTr.proposals.map { it.amountCents })
        assertEquals(listOf("a_nakit", "a_nakit", "a_banka", "a_banka"), mixedTr.proposals.map { it.fromAccountId })
        assertEquals(listOf("a_ring", "a_bijuteri", "a_kehribar", "a_yemek"), mixedTr.proposals.map { it.toAccountId })

        // 3. Mixed payment sources in everyday English speech
        val enAccounts = listOf(accCashUsd, accCard, accGroceries, accCoffee, accFuel)
        val mixedEn = SmartLedgerParser.parse(
            memoId = "m_mixed_en",
            text = "cash 40 groceries 15 coffee and by card 80 fuel",
            accounts = enAccounts,
            defaultCurrency = "USD",
            language = AppLanguage.ENGLISH
        )
        assertTrue(mixedEn.isSuccess)
        assertEquals(3, mixedEn.proposals.size)
        assertEquals(listOf(4_000L, 1_500L, 8_000L), mixedEn.proposals.map { it.amountCents })
        assertEquals(listOf("a_cash_usd", "a_cash_usd", "a_card"), mixedEn.proposals.map { it.fromAccountId })
        assertEquals(listOf("a_groceries", "a_coffee", "a_fuel"), mixedEn.proposals.map { it.toAccountId })
    }

    @Test
    fun smartParser_handlesSplitPaymentsTurkishAndEnglish() {
        val accounts = listOf(
            Account(id = "a_cash", name = "Cüzdan Nakit", type = AccountType.ASSET, currency = "TRY"),
            Account(id = "a_card", name = "Kredi Kartı", type = AccountType.LIABILITY, currency = "TRY"),
            Account(id = "a_market", name = "Market ve Gıda", type = AccountType.EXPENSE, currency = "TRY"),
            Account(id = "a_dinner", name = "Dining & Restaurants", type = AccountType.EXPENSE, currency = "USD"),
            Account(id = "a_cash_en", name = "Cash", type = AccountType.ASSET, currency = "USD"),
            Account(id = "a_card_en", name = "Visa Card", type = AccountType.LIABILITY, currency = "USD")
        )

        // 1. Half-and-rest Turkish split payment
        val halfTr = SmartLedgerParser.parse(
            memoId = "m_half_tr",
            text = "1000 market yarısı kart kalanı nakit",
            accounts = accounts,
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH
        )
        assertTrue(halfTr.isSuccess)
        assertEquals(2, halfTr.proposals.size)
        assertEquals(100_000L, halfTr.proposals.sumOf { it.amountCents })
        assertEquals(listOf(50_000L, 50_000L), halfTr.proposals.map { it.amountCents })
        assertEquals(setOf("a_card", "a_cash"), halfTr.proposals.map { it.fromAccountId }.toSet())
        assertTrue(halfTr.proposals.all { it.toAccountId == "a_market" })

        // 2. Explicit amounts Turkish split payment (5000 = 3000 + 2000 -> 2 widgets, not 3)
        val explicitTr = SmartLedgerParser.parse(
            memoId = "m_exp_tr",
            text = "5000 TL market, 3000 nakit 2000 kartla",
            accounts = accounts,
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH
        )
        assertTrue(explicitTr.isSuccess)
        assertEquals(2, explicitTr.proposals.size)
        assertEquals(listOf(300_000L, 200_000L), explicitTr.proposals.map { it.amountCents })
        assertEquals(listOf("a_cash", "a_card"), explicitTr.proposals.map { it.fromAccountId })
        assertTrue(explicitTr.proposals.all { it.toAccountId == "a_market" })

        // 3. English "rest" split payment
        val splitEn = SmartLedgerParser.parse(
            memoId = "m_split_en",
            text = "1000 dinner 300 cash rest card",
            accounts = accounts,
            defaultCurrency = "USD",
            language = AppLanguage.ENGLISH
        )
        assertTrue(splitEn.isSuccess)
        assertEquals(2, splitEn.proposals.size)
        assertEquals(listOf(30_000L, 70_000L), splitEn.proposals.map { it.amountCents })
        assertEquals(listOf("a_cash_en", "a_card_en"), splitEn.proposals.map { it.fromAccountId })
        assertTrue(splitEn.proposals.all { it.toAccountId == "a_dinner" })
    }

    @Test
    fun smartParser_universalBehavioralRolesDeepNestedTreesAndSpokenNumbers() {
        val l1 = Account(id = "l1", name = "Operations", type = AccountType.ASSET, isPlaceholder = true)
        val l2 = Account(id = "l2", name = "Workshop", type = AccountType.ASSET, parentId = "l1", isPlaceholder = true)
        val l3 = Account(id = "l3", name = "Bay2", type = AccountType.ASSET, parentId = "l2", isPlaceholder = true)
        val l4 = Account(id = "l4", name = "Drivetrain", type = AccountType.ASSET, parentId = "l3", isPlaceholder = true)
        val l5 = Account(id = "l5", name = "Lubricants", type = AccountType.ASSET, parentId = "l4", isPlaceholder = true)
        val l6 = Account(id = "l6", name = "Synthetic", type = AccountType.ASSET, parentId = "l5", isPlaceholder = true)
        val l7 = Account(id = "l7", name = "HeavyDuty", type = AccountType.ASSET, parentId = "l6", isPlaceholder = true)
        val motorOil = Account(id = "a_oil", name = "Motor Yağı 5W30", type = AccountType.ASSET, parentId = "l7", currency = "TRY")

        val revolut = Account(id = "a_revolut", name = "Revolut", type = AccountType.ASSET, currency = "TRY")
        val cashBox = Account(id = "a_cash", name = "Kasa Nakit", type = AccountType.ASSET, currency = "TRY")
        val bakery = Account(id = "a_bakery", name = "Ekmek ve Fırın", type = AccountType.EXPENSE, currency = "TRY")
        val rent = Account(id = "a_rent", name = "Rent", type = AccountType.EXPENSE, currency = "USD")
        val checking = Account(id = "a_checking", name = "Checking Bank", type = AccountType.ASSET, currency = "USD")
        val accounts = listOf(l1, l2, l3, l4, l5, l6, l7, motorOil, revolut, cashBox, bakery, rent, checking)

        // Behavioral history: Revolut acts as funding outflow source; Motor Yağı receives inflows
        val flowRoles = mapOf(
            "a_revolut" to (42 to 5),
            "a_oil" to (1 to 18)
        )

        // 1. Deep 8-level path + behavioral neo-bank "Revolut" resolved by "banka ile"
        val deepPathRes = SmartLedgerParser.parse(
            memoId = "m_uni_1",
            text = "banka ile 4500 motor yağı",
            accounts = accounts,
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH,
            accountFlowRoles = flowRoles
        )
        assertTrue(deepPathRes.isSuccess)
        assertEquals(1, deepPathRes.proposals.size)
        assertEquals("a_revolut", deepPathRes.proposals.first().fromAccountId)
        assertEquals("a_oil", deepPathRes.proposals.first().toAccountId)
        assertEquals(450_000L, deepPathRes.proposals.first().amountCents)

        // 2. Spoken Turkish number words ("beş yüz lira ekmek")
        val spokenTr = SmartLedgerParser.parse(
            memoId = "m_spoken_tr",
            text = "nakit beş yüz lira ekmek",
            accounts = accounts,
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH
        )
        assertTrue(spokenTr.isSuccess)
        assertEquals(50_000L, spokenTr.proposals.first().amountCents)
        assertEquals("a_cash", spokenTr.proposals.first().fromAccountId)
        assertEquals("a_bakery", spokenTr.proposals.first().toAccountId)

        // 3. Spoken English number words ("two hundred dollars rent")
        val spokenEn = SmartLedgerParser.parse(
            memoId = "m_spoken_en",
            text = "two hundred dollars rent",
            accounts = accounts,
            defaultCurrency = "USD",
            language = AppLanguage.ENGLISH
        )
        assertTrue(spokenEn.isSuccess)
        assertEquals(20_000L, spokenEn.proposals.first().amountCents)
        assertEquals("USD", spokenEn.proposals.first().currencyCode)
        assertEquals("a_rent", spokenEn.proposals.first().toAccountId)
    }

    @Test
    fun gnuCashImporter_emitsLiveProgressAndParsesFastIsoDates() {
        val xml = """
            <?xml version="1.0" encoding="utf-8" ?>
            <gnc-v2 xmlns:gnc="http://www.gnucash.org/XML/gnc" xmlns:act="http://www.gnucash.org/XML/act" xmlns:trn="http://www.gnucash.org/XML/trn" xmlns:split="http://www.gnucash.org/XML/split" xmlns:cmdty="http://www.gnucash.org/XML/cmdty" xmlns:ts="http://www.gnucash.org/XML/ts">
              <gnc:book version="2.0.0">
                <gnc:account version="2.0.0">
                  <act:name>Banka</act:name>
                  <act:id type="guid">a1</act:id>
                  <act:type>BANK</act:type>
                  <act:commodity><cmdty:space>CURRENCY</cmdty:space><cmdty:id>TRY</cmdty:id></act:commodity>
                </gnc:account>
                <gnc:account version="2.0.0">
                  <act:name>Gıda</act:name>
                  <act:id type="guid">a2</act:id>
                  <act:type>EXPENSE</act:type>
                  <act:commodity><cmdty:space>CURRENCY</cmdty:space><cmdty:id>TRY</cmdty:id></act:commodity>
                </gnc:account>
                <gnc:transaction version="2.0.0">
                  <trn:id type="guid">t1</trn:id>
                  <trn:currency><cmdty:space>CURRENCY</cmdty:space><cmdty:id>TRY</cmdty:id></trn:currency>
                  <trn:date-posted><ts:date>2026-11-15 14:25:00 +0300</ts:date></trn:date-posted>
                  <trn:description>Fırın</trn:description>
                  <trn:splits>
                    <trn:split><split:id type="guid">s1</split:id><split:value>25000/100</split:value><split:quantity>25000/100</split:quantity><split:account type="guid">a2</split:account></trn:split>
                    <trn:split><split:id type="guid">s2</split:id><split:value>-25000/100</split:value><split:quantity>-25000/100</split:quantity><split:account type="guid">a1</split:account></trn:split>
                  </trn:splits>
                </gnc:transaction>
              </gnc:book>
            </gnc-v2>
        """.trimIndent()

        val baos = java.io.ByteArrayOutputStream()
        java.util.zip.GZIPOutputStream(baos).use { it.write(xml.toByteArray(Charsets.UTF_8)) }
        val bytes = baos.toByteArray()

        val updates = mutableListOf<com.example.data.importexport.ImportProgressUpdate>()
        val book = com.example.data.importexport.GnuCashImporter.parseStream(
            inputStream = bytes.inputStream(),
            fileName = "fast.gnucash",
            defaultCurrency = "TRY",
            totalBytesHint = bytes.size.toLong(),
            onProgress = { updates.add(it) }
        )

        assertEquals(2, book.accounts.size)
        assertEquals(1, book.transactions.size)
        assertTrue(updates.any { it.phase == com.example.data.importexport.ImportPhase.READING })
        assertTrue(updates.any { it.phase == com.example.data.importexport.ImportPhase.PARSING })
        assertEquals(2, updates.last().accountsCount)
        assertEquals(1, updates.last().transactionsCount)
        assertEquals(2, updates.last().splitsCount)
        assertTrue(book.transactions.first().timestamp > 0L)
    }

    @Test
    fun reportAnalytics_computesNetWorthAccountEvolutionAndCurrencyAllocation() {
        val now = 1_796_000_000_000L // deterministic epoch
        val dayMs = 86_400_000L
        val rates = mapOf("TRY" to 1.0, "USD" to 35.0)

        val bankTry = Account(id = "a_bank", name = "Banka TL", type = AccountType.ASSET, currency = "TRY", directBalanceCents = 800_000L)
        val bankUsd = Account(id = "a_usd", name = "Dolar Hesabı", type = AccountType.ASSET, currency = "USD", directBalanceCents = 10_000L) // $100 = 3500 TL
        val cardTry = Account(id = "a_card", name = "Kredi Kartı", type = AccountType.LIABILITY, currency = "TRY", directBalanceCents = 200_000L)
        val salaryInc = Account(id = "a_inc", name = "Maaş", type = AccountType.INCOME, currency = "TRY")
        val marketExp = Account(id = "a_exp", name = "Market", type = AccountType.EXPENSE, currency = "TRY")
        val accounts = listOf(bankTry, bankUsd, cardTry, salaryInc, marketExp)

        val txns = listOf(
            // Salary +10,000 TL into Bank 20 days ago
            TransactionWithSplits(
                id = "t1", title = "Maaş", timestamp = now - 20 * dayMs, currencyCode = "TRY",
                splits = listOf(
                    Split("s1", "t1", "a_bank", 1_000_000L, SplitType.DEBIT, "TRY"),
                    Split("s2", "t1", "a_inc", 1_000_000L, SplitType.CREDIT, "TRY")
                )
            ),
            // Groceries 2,000 TL paid from Bank 10 days ago
            TransactionWithSplits(
                id = "t2", title = "Migros", timestamp = now - 10 * dayMs, currencyCode = "TRY",
                splits = listOf(
                    Split("s3", "t2", "a_exp", 200_000L, SplitType.DEBIT, "TRY"),
                    Split("s4", "t2", "a_bank", 200_000L, SplitType.CREDIT, "TRY")
                )
            ),
            // Groceries 2,000 TL paid with Credit Card 5 days ago
            TransactionWithSplits(
                id = "t3", title = "Carrefour", timestamp = now - 5 * dayMs, currencyCode = "TRY",
                splits = listOf(
                    Split("s5", "t3", "a_exp", 200_000L, SplitType.DEBIT, "TRY"),
                    Split("s6", "t3", "a_card", 200_000L, SplitType.CREDIT, "TRY")
                )
            )
        )

        val range = (now - 25 * dayMs) to now

        val cashFlow = com.example.ui.reports.ReportAnalytics.computeCashFlowSummary(txns, accounts, range, rates, "TRY")
        assertEquals(1_000_000L, cashFlow.incomeCents)
        assertEquals(400_000L, cashFlow.expenseCents)
        assertEquals(600_000L, cashFlow.netCashFlowCents)
        assertEquals(60f, cashFlow.savingsRatePct!!, 0.1f)

        val nwSeries = com.example.ui.reports.ReportAnalytics.computeNetWorthSeries(
            txns, accounts, com.example.ui.viewmodel.ReportPeriod.LAST_3_MONTHS, range, rates, "TRY", AppLanguage.TURKISH
        )
        assertTrue(nwSeries.points.size >= 10)
        // End assets = 800,000 kuruş (bank), liabilities = 200,000 kuruş (card), net worth = 600,000 kuruş
        assertEquals(800_000L, nwSeries.points.last().assetsCents)
        assertEquals(200_000L, nwSeries.points.last().liabilitiesCents)
        assertEquals(600_000L, nwSeries.points.last().netWorthCents)

        val accReport = com.example.ui.reports.ReportAnalytics.computeAccountTimeSeries(
            bankTry, txns, accounts, com.example.ui.viewmodel.ReportPeriod.LAST_3_MONTHS, range, rates, "TRY", AppLanguage.TURKISH
        )
        assertEquals(0L, accReport.startBalanceNativeCents)
        assertEquals(800_000L, accReport.endBalanceNativeCents)
        assertEquals(1_000_000L, accReport.inflowNativeCents)
        assertEquals(200_000L, accReport.outflowNativeCents)
        assertEquals(2, accReport.transactionCount)

        val categories = com.example.ui.reports.ReportAnalytics.computeCategoryBreakdown(
            txns, accounts, AccountType.EXPENSE, range, rates, "TRY"
        )
        assertEquals(1, categories.size)
        assertEquals("a_exp", categories.first().accountId)
        assertEquals(400_000L, categories.first().amountCents)
        assertEquals(2, categories.first().transactionCount)

        val currencyAlloc = com.example.ui.reports.ReportAnalytics.computeCurrencyAllocation(accounts, rates, "TRY")
        // Assets: 800,000 TRY + 10,000 USD (= 350,000 TRY) = 1,150,000 TRY
        assertEquals(1_150_000L, currencyAlloc.totalAssetsBaseCents)
        assertEquals(200_000L, currencyAlloc.totalLiabilitiesBaseCents)
        assertEquals(950_000L, currencyAlloc.netWorthBaseCents)
        assertEquals(2, currencyAlloc.slices.size)
    }

    @Test
    fun reportAnalytics_customDateRangeFiltersAndBucketsAccurately() {
        val bank = Account(id = "a_bank", name = "Bank", type = AccountType.ASSET, currency = "TRY")
        val income = Account(id = "a_inc", name = "Salary", type = AccountType.INCOME, currency = "TRY")
        val food = Account(id = "a_food", name = "Food", type = AccountType.EXPENSE, currency = "TRY")
        val accounts = listOf(bank, income, food)
        val rates = mapOf("TRY" to 1.0)

        fun dayMs(year: Int, monthZeroBased: Int, day: Int): Long =
            java.util.GregorianCalendar(year, monthZeroBased, day, 12, 0, 0).timeInMillis

        val txns = listOf(
            // Outside range (Jan 15)
            TransactionWithSplits(
                id = "t_before", title = "Early", timestamp = dayMs(2026, 0, 15), currencyCode = "TRY",
                splits = listOf(
                    Split("s1", "t_before", "a_food", 50_000L, SplitType.DEBIT, "TRY"),
                    Split("s2", "t_before", "a_bank", 50_000L, SplitType.CREDIT, "TRY")
                )
            ),
            // Inside range (Feb 5)
            TransactionWithSplits(
                id = "t_in_1", title = "Salary Feb", timestamp = dayMs(2026, 1, 5), currencyCode = "TRY",
                splits = listOf(
                    Split("s3", "t_in_1", "a_bank", 300_000L, SplitType.DEBIT, "TRY"),
                    Split("s4", "t_in_1", "a_inc", 300_000L, SplitType.CREDIT, "TRY")
                )
            ),
            // Inside range (Feb 10)
            TransactionWithSplits(
                id = "t_in_2", title = "Groceries", timestamp = dayMs(2026, 1, 10), currencyCode = "TRY",
                splits = listOf(
                    Split("s5", "t_in_2", "a_food", 75_000L, SplitType.DEBIT, "TRY"),
                    Split("s6", "t_in_2", "a_bank", 75_000L, SplitType.CREDIT, "TRY")
                )
            ),
            // Outside range (Mar 20)
            TransactionWithSplits(
                id = "t_after", title = "Late", timestamp = dayMs(2026, 2, 20), currencyCode = "TRY",
                splits = listOf(
                    Split("s7", "t_after", "a_food", 90_000L, SplitType.DEBIT, "TRY"),
                    Split("s8", "t_after", "a_bank", 90_000L, SplitType.CREDIT, "TRY")
                )
            )
        )

        val customRange = com.example.ui.reports.ReportAnalytics.resolvePeriodRange(
            period = com.example.ui.viewmodel.ReportPeriod.CUSTOM,
            allTransactions = txns,
            customRange = dayMs(2026, 1, 1) to dayMs(2026, 1, 12)
        )

        val summary = com.example.ui.reports.ReportAnalytics.computeCashFlowSummary(txns, accounts, customRange, rates, "TRY")
        assertEquals(300_000L, summary.incomeCents)
        assertEquals(75_000L, summary.expenseCents)
        assertEquals(2, summary.transactionCount)
        assertEquals(12, summary.daysInPeriod)

        // Short custom range (<= 35 days) creates up to 7 sub-interval bars covering only custom range
        val shortBars = com.example.ui.reports.ReportAnalytics.computeMonthlyCashFlow(
            transactions = txns,
            accounts = accounts,
            period = com.example.ui.viewmodel.ReportPeriod.CUSTOM,
            ratesMap = rates,
            baseCurrency = "TRY",
            language = AppLanguage.TURKISH,
            customRange = customRange
        )
        assertEquals(7, shortBars.size)
        assertEquals(300_000L, shortBars.sumOf { it.incomeCents })
        assertEquals(75_000L, shortBars.sumOf { it.expenseCents })

        // Multi-month custom range (Jan 1 -> Mar 31) creates 3 monthly buckets
        val multiMonthRange = com.example.ui.reports.ReportAnalytics.resolvePeriodRange(
            period = com.example.ui.viewmodel.ReportPeriod.CUSTOM,
            allTransactions = txns,
            customRange = dayMs(2026, 0, 1) to dayMs(2026, 2, 31)
        )
        val monthBars = com.example.ui.reports.ReportAnalytics.computeMonthlyCashFlow(
            transactions = txns,
            accounts = accounts,
            period = com.example.ui.viewmodel.ReportPeriod.CUSTOM,
            ratesMap = rates,
            baseCurrency = "TRY",
            language = AppLanguage.TURKISH,
            customRange = multiMonthRange
        )
        assertEquals(3, monthBars.size)
        assertEquals(50_000L, monthBars[0].expenseCents)
        assertEquals(75_000L, monthBars[1].expenseCents)
        assertEquals(90_000L, monthBars[2].expenseCents)

        val nwSeries = com.example.ui.reports.ReportAnalytics.computeNetWorthSeries(
            txns, accounts, com.example.ui.viewmodel.ReportPeriod.CUSTOM, customRange, rates, "TRY", AppLanguage.TURKISH
        )
        assertTrue(nwSeries.points.size >= 2)
    }

    @Test
    fun smartParser_learnedMerchantMemoryHistoricalPayeesAndGracefulErrors() {
        val accounts = listOf(
            Account(id = "acc_cash", name = "Cüzdan (TL)", type = AccountType.ASSET, currency = "TRY"),
            Account(id = "acc_card", name = "Kredi Kartı", type = AccountType.LIABILITY, currency = "TRY"),
            Account(id = "acc_market", name = "Market ve Gıda", type = AccountType.EXPENSE, currency = "TRY"),
            Account(id = "acc_coffee", name = "Kafe ve Restoran", type = AccountType.EXPENSE, currency = "TRY"),
            Account(id = "acc_fuel", name = "Akaryakıt", type = AccountType.EXPENSE, currency = "TRY")
        )

        // 1. Learned Merchant Memory -> High confidence (>= 0.90) instant match
        val learnedRules = listOf(
            MerchantRuleEntity(
                normalizedKeyword = "starbucks",
                displayTitle = "Starbucks",
                fromAccountId = "acc_card",
                toAccountId = "acc_coffee",
                currencyCode = "TRY",
                hitCount = 4,
                updatedAt = 999L
            )
        )
        val memRes = SmartLedgerParser.parse(
            memoId = "m1",
            text = "Starbucks 185 TL",
            accounts = accounts,
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH,
            merchantRules = learnedRules
        )
        assertTrue(memRes.isSuccess)
        assertEquals(1, memRes.proposals.size)
        assertEquals("acc_card", memRes.proposals[0].fromAccountId)
        assertEquals("acc_coffee", memRes.proposals[0].toAccountId)
        assertEquals(18500L, memRes.proposals[0].amountCents)
        assertTrue("Learned memory should achieve >= 0.90 confidence", memRes.proposals[0].confidence >= SmartLedgerParser.AUTO_RECORD_CONFIDENCE_THRESHOLD)

        // 2. Historical ledger example grounds an arbitrary merchant ("Opet")
        val hist = listOf(
            HistoricalLedgerExample("Opet", "acc_card", "acc_fuel", "TRY")
        )
        val histRes = SmartLedgerParser.parse(
            memoId = "m2",
            text = "Opet 1200 TL",
            accounts = accounts,
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH,
            historicalExamples = hist
        )
        assertTrue(histRes.isSuccess)
        assertEquals("acc_card", histRes.proposals[0].fromAccountId)
        assertEquals("acc_fuel", histRes.proposals[0].toAccountId)

        // 3. No amount detected -> returns helpful bilingual error instead of crashing
        val noAmt = SmartLedgerParser.parse(
            memoId = "m3",
            text = "Bugün arkadaşımla yemek yedik",
            accounts = accounts,
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH
        )
        assertFalse(noAmt.isSuccess)
        assertTrue(noAmt.errorMessage(AppLanguage.TURKISH)!!.isNotBlank())
        assertTrue(noAmt.errorMessage(AppLanguage.ENGLISH)!!.isNotBlank())
    }

    @Test
    fun exchangeRateService_parsesTcmbXmlAndFrankfurterJson() {
        val sampleTcmbXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Tarih_Date Date="12/04/2026">
              <Currency CurrencyCode="USD">
                <Unit>1</Unit>
                <ForexBuying>35.1000</ForexBuying>
                <ForexSelling>35.2500</ForexSelling>
              </Currency>
              <Currency CurrencyCode="EUR">
                <Unit>1</Unit>
                <ForexBuying>38.4000</ForexBuying>
                <ForexSelling>38.6000</ForexSelling>
              </Currency>
              <Currency CurrencyCode="JPY">
                <Unit>100</Unit>
                <ForexBuying>23.0000</ForexBuying>
                <ForexSelling>23.5000</ForexSelling>
              </Currency>
            </Tarih_Date>
        """.trimIndent()

        val tcmb = com.example.data.fx.ExchangeRateService.parseTcmbXml(sampleTcmbXml)
        assertEquals(35.25, tcmb["USD"]!!, 0.001)
        assertEquals(38.60, tcmb["EUR"]!!, 0.001)
        assertEquals(0.235, tcmb["JPY"]!!, 0.001)

        val sampleFrankfurter = """{"amount":1.0,"base":"TRY","date":"2026-12-04","rates":{"USD":0.025,"EUR":0.02}}"""
        val ecb = com.example.data.fx.ExchangeRateService.parseFrankfurterJson(sampleFrankfurter)
        assertEquals(40.0, ecb["USD"]!!, 0.01)
        assertEquals(50.0, ecb["EUR"]!!, 0.01)
    }

    @Test
    fun reportAnalytics_usesDateIndexedHistoricalFxRates() {
        val accounts = listOf(
            Account(id = "a_usd", name = "USD Bank", type = AccountType.ASSET, currency = "USD"),
            Account(id = "a_exp", name = "Travel", type = AccountType.EXPENSE, currency = "USD")
        )
        val cal2024 = java.util.GregorianCalendar(2024, java.util.Calendar.JUNE, 15, 12, 0).timeInMillis
        val cal2026 = java.util.GregorianCalendar(2026, java.util.Calendar.JUNE, 15, 12, 0).timeInMillis
        val txns = listOf(
            TransactionWithSplits(
                id = "t_2024", title = "2024 Flight", timestamp = cal2024, currencyCode = "USD",
                splits = listOf(
                    Split("s1", "t_2024", "a_exp", 10_000L, SplitType.DEBIT, "USD"), // $100 @ 30 TRY = 3,000 TRY
                    Split("s2", "t_2024", "a_usd", 10_000L, SplitType.CREDIT, "USD")
                )
            ),
            TransactionWithSplits(
                id = "t_2026", title = "2026 Flight", timestamp = cal2026, currencyCode = "USD",
                splits = listOf(
                    Split("s3", "t_2026", "a_exp", 10_000L, SplitType.DEBIT, "USD"), // $100 @ 40 TRY = 4,000 TRY
                    Split("s4", "t_2026", "a_usd", 10_000L, SplitType.CREDIT, "USD")
                )
            )
        )
        val historical = listOf(
            com.example.data.local.HistoricalRateEntity(dateKey = "2024-01-01", currencyCode = "USD", rateToTry = 30.0),
            com.example.data.local.HistoricalRateEntity(dateKey = "2026-01-01", currencyCode = "USD", rateToTry = 40.0)
        )
        val currentRates = mapOf("TRY" to 1.0, "USD" to 45.0)

        val summary = com.example.ui.reports.ReportAnalytics.computeCashFlowSummary(
            transactions = txns,
            accounts = accounts,
            range = (cal2024 - 86_400_000L) to (cal2026 + 86_400_000L),
            ratesMap = currentRates,
            baseCurrency = "TRY",
            historicalRates = historical
        )
        // Must be 3,000 TRY + 4,000 TRY = 7,000 TRY (700,000 kuruş), NOT 9,000 TRY using today's 45.0 rate!
        assertEquals(700_000L, summary.expenseCents)
    }

    @Test
    fun gnuCashImporter_parsesPricedbHistoricalRates() {
        val xml = """
            <?xml version="1.0" encoding="utf-8" ?>
            <gnc-v2 xmlns:gnc="http://www.gnucash.org/XML/gnc" xmlns:act="http://www.gnucash.org/XML/act" xmlns:cmdty="http://www.gnucash.org/XML/cmdty" xmlns:price="http://www.gnucash.org/XML/price" xmlns:ts="http://www.gnucash.org/XML/ts">
              <gnc:book version="2.0.0">
                <gnc:pricedb version="1">
                  <price>
                    <price:id type="guid">p-1</price:id>
                    <price:commodity><cmdty:space>CURRENCY</cmdty:space><cmdty:id>USD</cmdty:id></price:commodity>
                    <price:currency><cmdty:space>CURRENCY</cmdty:space><cmdty:id>TRY</cmdty:id></price:currency>
                    <price:time><ts:date>2025-05-10 00:00:00 +0000</ts:date></price:time>
                    <price:source>TCMB</price:source>
                    <price:value>385000/10000</price:value>
                  </price>
                </gnc:pricedb>
                <gnc:account version="2.0.0">
                  <act:name>Banka</act:name>
                  <act:id type="guid">a1</act:id>
                  <act:type>BANK</act:type>
                  <act:commodity><cmdty:space>CURRENCY</cmdty:space><cmdty:id>TRY</cmdty:id></act:commodity>
                </gnc:account>
              </gnc:book>
            </gnc-v2>
        """.trimIndent()

        val book = com.example.data.importexport.GnuCashImporter.parseStream(
            xml.byteInputStream(),
            "book_with_prices.xml",
            "TRY"
        )
        assertEquals(1, book.historicalRates.size)
        val price = book.historicalRates.first()
        assertEquals("2025-05-10", price.dateKey)
        assertEquals("USD", price.currencyCode)
        assertEquals(38.5, price.rateToTry, 0.0001)
    }

    @Test
    fun accountSearchUtils_matchesTurkishDiacriticsAndMultiTokenQueries() {
        val parent = Account(id = "p_exp", name = "Giderler", type = AccountType.EXPENSE, currency = "TRY", isPlaceholder = true)
        val food = Account(id = "a_food", name = "Gıda ve Öğle Yemeği", type = AccountType.EXPENSE, parentId = "p_exp", currency = "TRY")
        val walletUsd = Account(id = "a_usd", name = "Cüzdan Şahsi", type = AccountType.ASSET, currency = "USD")
        val parentMap = com.example.ui.util.AccountSearchUtils.buildParentNameMap(listOf(parent, food, walletUsd))

        // Turkish diacritics: gida -> Gıda, ogle -> Öğle, cuzdan sahsi -> Cüzdan Şahsi
        assertTrue(com.example.ui.util.AccountSearchUtils.matchesAccount(food, "gida ogle", parentMap[food.id].orEmpty(), "Giderler"))
        assertTrue(com.example.ui.util.AccountSearchUtils.matchesAccount(food, "giderler yemegi", parentMap[food.id].orEmpty(), "Giderler"))
        assertTrue(com.example.ui.util.AccountSearchUtils.matchesAccount(walletUsd, "cuzdan usd", "", "Varlıklar"))
        assertFalse(com.example.ui.util.AccountSearchUtils.matchesAccount(walletUsd, "cuzdan eur", "", "Varlıklar"))
    }

    @Test
    fun inlineMathEvaluator_evaluatesComplexExpressionsAndIntegratesWithSmartParser() {
        assertEquals(1430.0, InlineMathEvaluator.evaluateExpression("3*450+80")!!, 0.001)
        assertEquals(2100.0, InlineMathEvaluator.evaluateExpression("(5000-800)/2")!!, 0.001)
        assertEquals(900.0, InlineMathEvaluator.evaluateExpression("1000-10%")!!, 0.001)
        assertEquals(531.0, InlineMathEvaluator.evaluateExpression("450+18%")!!, 0.001)
        assertEquals(3000.0, InlineMathEvaluator.evaluateExpression("1.500*2")!!, 0.001)
        assertEquals(50.0, InlineMathEvaluator.evaluateExpression("12,5*4")!!, 0.001)

        // Protects dates and comments while evaluating real math
        val pre = InlineMathEvaluator.preprocessInlineMath("nakit -> yemek 3*150+40 // 12/04/2026 2+2")
        assertEquals("nakit -> yemek 490 // 12/04/2026 2+2", pre.resolvedText)
        assertEquals(1, pre.evaluations.size)
        assertEquals("490", pre.evaluations.first().formattedResult)

        // End-to-end multi-item inline math inside SmartLedgerParser
        val accounts = listOf(
            Account(id = "a_cash", name = "Nakit", type = AccountType.ASSET, currency = "TRY"),
            Account(id = "a_ring", name = "Gümüş Yüzük", type = AccountType.ASSET, currency = "TRY"),
            Account(id = "a_neck", name = "Gümüş Kolye", type = AccountType.ASSET, currency = "TRY")
        )
        val res = SmartLedgerParser.parse(
            memoId = "m_math",
            text = "@nakit 2*1250 yüzük + (1000-20%)*2 kolye",
            accounts = accounts,
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH
        )
        assertTrue(res.isSuccess)
        assertEquals(2, res.proposals.size)
        assertEquals(2, res.mathEvaluations.size)
        assertEquals(250_000L, res.proposals[0].amountCents) // 2500.00
        assertEquals(160_000L, res.proposals[1].amountCents) // 1600.00
        assertEquals("a_cash", res.proposals[0].fromAccountId)
        assertEquals("a_ring", res.proposals[0].toAccountId)
        assertEquals("a_neck", res.proposals[1].toAccountId)

        // Active math at cursor detection for calculator '=' key
        val text = "@nakit 3*450+80"
        val active = InlineMathEvaluator.findActiveMathAtCursor(text, text.length)
        assertTrue(active != null)
        assertEquals("1430", active!!.formattedResult)
    }

    @Test
    fun smartAutocompleteEngine_suggestsSourcesTargetsNestedDrilldownAndMerchants() {
        val pMal = Account(id = "p_mal", name = "110 Mal", type = AccountType.ASSET, isPlaceholder = true)
        val ring = Account(id = "a_ring", name = "Gümüş Yüzük", type = AccountType.ASSET, parentId = "p_mal")
        val bij = Account(id = "a_bij", name = "Bijuteri", type = AccountType.ASSET, parentId = "p_mal")
        val cash = Account(id = "a_cash", name = "Nakit", type = AccountType.ASSET)
        val bank = Account(id = "a_bank", name = "Garanti Banka", type = AccountType.ASSET)
        val coffee = Account(id = "a_coffee", name = "Kafe ve Kahve", type = AccountType.EXPENSE)
        val accounts = listOf(pMal, ring, bij, cash, bank, coffee)
        val rules = listOf(
            MerchantRuleEntity(
                normalizedKeyword = "starbucks",
                displayTitle = "Starbucks",
                fromAccountId = "a_bank",
                toAccountId = "a_coffee",
                currencyCode = "TRY",
                hitCount = 6,
                updatedAt = 1000L
            )
        )

        // 1. Empty input suggests quick-start funding sources
        val starters = SmartAutocompleteEngine.suggest("", 0, accounts, rules)
        assertTrue(starters.any { it.label == "@Nakit" })
        assertTrue(starters.any { it.label == "@Garanti Banka" && it.insertText == "@\"Garanti Banka\" " })

        // 2. `@gar` filters to Garanti Banka with exact quoted insertion
        val atSugs = SmartAutocompleteEngine.suggest("@gar", 4, accounts, rules)
        assertTrue(atSugs.isNotEmpty())
        assertEquals("@\"Garanti Banka\" ", atSugs.first().insertText)

        // 3. Nested folder drill-down `110 mal>` lists its child accounts
        val nestedText = "nakit -> 110 mal>"
        val nestedSugs = SmartAutocompleteEngine.suggest(nestedText, nestedText.length, accounts, rules)
        assertTrue("Expected child accounts under 110 Mal", nestedSugs.any { it.label == "Gümüş Yüzük" })
        assertTrue("Expected child accounts under 110 Mal", nestedSugs.any { it.label == "Bijuteri" })

        // 4. Old merchant entries are NOT offered in autocomplete or starter suggestions
        assertTrue(starters.none { it.kind == SuggestionKind.MERCHANT_RULE })
        val merchSugs = SmartAutocompleteEngine.suggest("@nakit 180 sta", 14, accounts, rules)
        assertTrue(merchSugs.none { it.kind == SuggestionKind.MERCHANT_RULE })

        // 5. Quote-aware nested drill-down inside `@"110 Mal>` preserves opening quote & replaces full tag cleanly
        val quotedPath = "@\"110 Mal>"
        val quotedCtx = SmartAutocompleteEngine.suggestWithContext(quotedPath, quotedPath.length, accounts, rules)
        assertTrue(quotedCtx.suggestions.any { it.label == "Gümüş Yüzük" && it.insertText == "@\"110 Mal>Gümüş Yüzük\" " })

        // 6. Date sigil autocomplete on `^`
        val dateCtx = SmartAutocompleteEngine.suggestWithContext("@nakit 450 yemek ^", 18, accounts, rules)
        assertEquals("Tarih", dateCtx.contextLabel)
        assertTrue(dateCtx.suggestions.any { it.label == "^dün" && it.kind == SuggestionKind.DATE_SHORTCUT })

        // 7. Guided next-step suggestions after `@Nakit `
        val guidedCtx = SmartAutocompleteEngine.suggestWithContext("@Nakit ", 7, accounts, rules)
        assertEquals("Sonraki", guidedCtx.contextLabel)
        assertTrue(guidedCtx.suggestions.any { it.kind == SuggestionKind.ACTION_HINT && it.insertText == "-> " })
    }

    @Test
    fun smartLedgerParserV2_handlesSymmetricSplitsAutoRemainderDateSigilAndInteractiveRewrites() {
        val cash = Account(id = "a_cash", name = "Nakit", type = AccountType.ASSET, currency = "TRY")
        val card = Account(id = "a_card", name = "Kredi Kartı", type = AccountType.LIABILITY, currency = "TRY")
        val ring = Account(id = "a_ring", name = "Gümüş Yüzük", type = AccountType.ASSET, currency = "TRY")
        val rent = Account(id = "a_rent", name = "Kira", type = AccountType.EXPENSE, currency = "TRY")
        val market = Account(id = "a_market", name = "Market", type = AccountType.EXPENSE, currency = "TRY")
        val accounts = listOf(cash, card, ring, rent, market)

        val fixedNow = 1_775_347_200_000L // fixed reference timestamp

        // 1. N ➔ 1 multi-source split payment with `?` auto-remainder: `3000 nakit + ? kart -> 5000 yüzük`
        val splitPay = SmartLedgerParser.parse(
            memoId = "m_n_to_1",
            text = "3000 nakit + ? kart -> 5000 yüzük ^dün // toptan",
            accounts = accounts,
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH,
            nowMs = fixedNow
        )
        assertTrue(splitPay.isSuccess)
        assertEquals(2, splitPay.proposals.size)
        assertEquals("a_cash", splitPay.proposals[0].fromAccountId)
        assertEquals("a_ring", splitPay.proposals[0].toAccountId)
        assertEquals(300_000L, splitPay.proposals[0].amountCents)
        assertEquals("a_card", splitPay.proposals[1].fromAccountId)
        assertEquals("a_ring", splitPay.proposals[1].toAccountId)
        assertEquals(200_000L, splitPay.proposals[1].amountCents) // auto-calculated remainder 5000 - 3000
        assertEquals("toptan", splitPay.proposals[0].note)
        assertTrue(splitPay.resolvedDate != null)
        assertTrue(splitPay.proposals[0].createdAt < fixedNow)

        // 2. 1 ➔ N budget distribution with `?` auto-remainder: `@nakit 5000 -> 1800 kira + ? market`
        val budgetSplit = SmartLedgerParser.parse(
            memoId = "m_1_to_n",
            text = "@nakit 5000 -> 1800 kira + ? market",
            accounts = accounts,
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH,
            nowMs = fixedNow
        )
        assertTrue(budgetSplit.isSuccess)
        assertEquals(2, budgetSplit.proposals.size)
        assertEquals("a_cash", budgetSplit.proposals[0].fromAccountId)
        assertEquals("a_rent", budgetSplit.proposals[0].toAccountId)
        assertEquals(180_000L, budgetSplit.proposals[0].amountCents)
        assertEquals("a_market", budgetSplit.proposals[1].toAccountId)
        assertEquals(320_000L, budgetSplit.proposals[1].amountCents) // auto-calculated remainder 5000 - 1800

        // 3. Quantity × unit inline math (`3x1250`) + composable `@` & `#` with `->`
        val qtyMath = SmartLedgerParser.parse(
            memoId = "m_qty",
            text = "@nakit -> #\"Gümüş Yüzük\" 3x1250 ^-2g",
            accounts = accounts,
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH,
            nowMs = fixedNow
        )
        assertTrue(qtyMath.isSuccess)
        assertEquals(1, qtyMath.proposals.size)
        assertEquals(375_000L, qtyMath.proposals[0].amountCents)
        assertEquals("a_cash", qtyMath.proposals[0].fromAccountId)
        assertEquals("a_ring", qtyMath.proposals[0].toAccountId)
        assertTrue(qtyMath.resolvedDate != null && qtyMath.resolvedDate!!.labelTr.contains("2 gün önce"))

        // 4. Interactive Preview text rewriters (`SmartSyntaxEditor`)
        assertEquals(
            "@\"Kredi Kartı\" -> #market 450 // not",
            com.example.ui.components.SmartSyntaxEditor.replaceSourceAccount("@nakit -> #market 450 // not", "Kredi Kartı")
        )
        assertEquals(
            "@nakit -> #Kira 450",
            com.example.ui.components.SmartSyntaxEditor.replaceTargetAccount("@nakit -> #market 450", "Kira")
        )
        assertEquals(
            "@nakit <- #market 450",
            com.example.ui.components.SmartSyntaxEditor.swapFlowDirection("@nakit -> #market 450", "Nakit", "Market")
        )
        assertEquals(
            "@nakit -> #market 450 ^dün // not",
            com.example.ui.components.SmartSyntaxEditor.setDateSigil("@nakit -> #market 450 // not", "^dün")
        )
    }

    @Test
    fun smartKeyboardAdvisor_autoSwitchesBetweenTextAndCalculatorWithoutFighting() {
        // 1. Picking a source account (`@"121 Nakit" `) stays calmly in TEXT so user can accept `-> Akış`
        //    without premature keyboard bounce; then `->` opens CALCULATOR.
        val afterSource = com.example.ai.SmartKeyboardAdvisor.recommendMode(
            newText = "@\"121 Nakit\" ",
            newCursorPos = 13,
            currentMode = com.example.ai.SmartKeyboardMode.TEXT,
            trigger = com.example.ai.SmartInputTrigger.PICKED_SUGGESTION,
            previousText = "",
            previousCursorPos = 0,
            suggestionKind = SuggestionKind.SOURCE_ACCOUNT,
            insertedText = "@\"121 Nakit\" "
        )
        assertEquals(com.example.ai.SmartKeyboardMode.TEXT, afterSource)

        // 2. Typing digits & math on calculator stays in CALCULATOR
        val duringCalc = com.example.ai.SmartKeyboardAdvisor.recommendMode(
            newText = "@\"121 Nakit\" 3*150",
            newCursorPos = 18,
            currentMode = com.example.ai.SmartKeyboardMode.CALCULATOR,
            trigger = com.example.ai.SmartInputTrigger.CALC_KEY,
            insertedText = "0"
        )
        assertEquals(com.example.ai.SmartKeyboardMode.CALCULATOR, duringCalc)

        // 3. Tapping Space on calculator right after an amount (with NO target yet) flips to TEXT
        val afterCalcSpaceNeedsTarget = com.example.ai.SmartKeyboardAdvisor.recommendMode(
            newText = "@\"121 Nakit\" 3000 ",
            newCursorPos = 18,
            currentMode = com.example.ai.SmartKeyboardMode.CALCULATOR,
            trigger = com.example.ai.SmartInputTrigger.CALC_SPACE,
            insertedText = " "
        )
        assertEquals(com.example.ai.SmartKeyboardMode.TEXT, afterCalcSpaceNeedsTarget)

        // 3b. Tapping Space on calculator when leg ALREADY has target stays calmly in CALCULATOR
        val afterCalcSpaceAlreadyComplete = com.example.ai.SmartKeyboardAdvisor.recommendMode(
            newText = "@\"121 Nakit\" -> #Yemek 3000 ",
            newCursorPos = 28,
            currentMode = com.example.ai.SmartKeyboardMode.CALCULATOR,
            trigger = com.example.ai.SmartInputTrigger.CALC_SPACE,
            insertedText = " "
        )
        assertEquals(com.example.ai.SmartKeyboardMode.CALCULATOR, afterCalcSpaceAlreadyComplete)

        // 4. Picking a numbered target leaf account AFTER amount is already present stays in TEXT
        val afterTargetWithAmount = com.example.ai.SmartKeyboardAdvisor.recommendMode(
            newText = "@\"121 Nakit\" 3000 110 Mal ",
            newCursorPos = 26,
            currentMode = com.example.ai.SmartKeyboardMode.TEXT,
            trigger = com.example.ai.SmartInputTrigger.PICKED_SUGGESTION,
            previousText = "@\"121 Nakit\" 3000 ",
            previousCursorPos = 18,
            suggestionKind = SuggestionKind.TARGET_ACCOUNT,
            insertedText = "110 Mal "
        )
        assertEquals(com.example.ai.SmartKeyboardMode.TEXT, afterTargetWithAmount)

        // 5. Picking a numbered target account when NO amount exists yet switches to CALCULATOR
        val afterTargetNoAmount = com.example.ai.SmartKeyboardAdvisor.recommendMode(
            newText = "@\"121 Nakit\" -> 110 Mal ",
            newCursorPos = 24,
            currentMode = com.example.ai.SmartKeyboardMode.TEXT,
            trigger = com.example.ai.SmartInputTrigger.PICKED_SUGGESTION,
            previousText = "@\"121 Nakit\" -> ",
            previousCursorPos = 16,
            suggestionKind = SuggestionKind.TARGET_ACCOUNT,
            insertedText = "110 Mal "
        )
        assertEquals(com.example.ai.SmartKeyboardMode.CALCULATOR, afterTargetNoAmount)

        // 6. Tapping `+` split operator after an entry switches to CALCULATOR for the next leg's price
        val afterSplitPlus = com.example.ai.SmartKeyboardAdvisor.recommendMode(
            newText = "@nakit 3000 yüzük + ",
            newCursorPos = 20,
            currentMode = com.example.ai.SmartKeyboardMode.TEXT,
            trigger = com.example.ai.SmartInputTrigger.INSERTED_OPERATOR,
            previousText = "@nakit 3000 yüzük",
            operatorSymbol = "+"
        )
        assertEquals(com.example.ai.SmartKeyboardMode.CALCULATOR, afterSplitPlus)

        // 7. Tapping text operators (`:`, `#`, `//`, `>`, `@`, `?`) switches back to TEXT; `->` switches to CALCULATOR (`val #target` flow); `^` preserves current mode
        for (op in listOf(":", "#", "//", ">", "@", "?")) {
            val mode = com.example.ai.SmartKeyboardAdvisor.recommendMode(
                newText = "@nakit $op",
                newCursorPos = 7 + op.length,
                currentMode = com.example.ai.SmartKeyboardMode.CALCULATOR,
                trigger = com.example.ai.SmartInputTrigger.INSERTED_OPERATOR,
                operatorSymbol = op
            )
            assertEquals("Operator $op should switch to TEXT", com.example.ai.SmartKeyboardMode.TEXT, mode)
        }
        val arrowToCalc = com.example.ai.SmartKeyboardAdvisor.recommendMode(
            newText = "@nakit -> ",
            newCursorPos = 10,
            currentMode = com.example.ai.SmartKeyboardMode.TEXT,
            trigger = com.example.ai.SmartInputTrigger.INSERTED_OPERATOR,
            operatorSymbol = "->"
        )
        assertEquals("Operator -> should switch to CALCULATOR for val #target", com.example.ai.SmartKeyboardMode.CALCULATOR, arrowToCalc)
        val dateOpPreservesCalc = com.example.ai.SmartKeyboardAdvisor.recommendMode(
            newText = "@nakit 450 ^",
            newCursorPos = 12,
            currentMode = com.example.ai.SmartKeyboardMode.CALCULATOR,
            trigger = com.example.ai.SmartInputTrigger.INSERTED_OPERATOR,
            operatorSymbol = "^"
        )
        assertEquals(com.example.ai.SmartKeyboardMode.CALCULATOR, dateOpPreservesCalc)

        // 8. Typing unambiguous math (`yemek 3*`) opens CALCULATOR, while `-` (starting `->`) stays in TEXT!
        val mathTyped = com.example.ai.SmartKeyboardAdvisor.recommendMode(
            newText = "yemek 3*",
            newCursorPos = 8,
            currentMode = com.example.ai.SmartKeyboardMode.TEXT,
            trigger = com.example.ai.SmartInputTrigger.TYPED_TEXT,
            previousText = "yemek 3",
            previousCursorPos = 7
        )
        assertEquals(com.example.ai.SmartKeyboardMode.CALCULATOR, mathTyped)

        val typingArrowHyphen = com.example.ai.SmartKeyboardAdvisor.recommendMode(
            newText = "@nakit 500 -",
            newCursorPos = 12,
            currentMode = com.example.ai.SmartKeyboardMode.TEXT,
            trigger = com.example.ai.SmartInputTrigger.TYPED_TEXT,
            previousText = "@nakit 500 ",
            previousCursorPos = 11
        )
        assertEquals(com.example.ai.SmartKeyboardMode.TEXT, typingArrowHyphen)

        // 9. Typing plain words or `@nakit ` on system keyboard NEVER interrupts typing
        val midPhrase = com.example.ai.SmartKeyboardAdvisor.recommendMode(
            newText = "gümüş ",
            newCursorPos = 6,
            currentMode = com.example.ai.SmartKeyboardMode.TEXT,
            trigger = com.example.ai.SmartInputTrigger.TYPED_TEXT,
            previousText = "gümüş",
            previousCursorPos = 5
        )
        assertEquals(com.example.ai.SmartKeyboardMode.TEXT, midPhrase)

        val typedTagSpace = com.example.ai.SmartKeyboardAdvisor.recommendMode(
            newText = "@nakit ",
            newCursorPos = 7,
            currentMode = com.example.ai.SmartKeyboardMode.TEXT,
            trigger = com.example.ai.SmartInputTrigger.TYPED_TEXT,
            previousText = "@nakit",
            previousCursorPos = 6
        )
        assertEquals(com.example.ai.SmartKeyboardMode.TEXT, typedTagSpace)

        // 10. Typing inside `//` note or `^` date sigil stays in TEXT even with math symbols
        val noteMath = com.example.ai.SmartKeyboardAdvisor.recommendMode(
            newText = "@nakit 450 yemek // 3*",
            newCursorPos = 22,
            currentMode = com.example.ai.SmartKeyboardMode.TEXT,
            trigger = com.example.ai.SmartInputTrigger.TYPED_TEXT
        )
        assertEquals(com.example.ai.SmartKeyboardMode.TEXT, noteMath)

        // 11. Calendar picker suggestion exists on `^` and bare `^` is cleanly replaced by setDateSigil
        val dateSuggestions = SmartAutocompleteEngine.suggestWithContext(
            "@nakit 450 ^",
            12,
            listOf(Account(id = "a1", name = "Nakit", type = AccountType.ASSET))
        )
        assertEquals(SmartAutocompleteEngine.DATE_CALENDAR_PICKER_ID, dateSuggestions.suggestions.first().id)
        assertEquals(
            "@nakit 450 ^15.11",
            com.example.ui.components.SmartSyntaxEditor.setDateSigil("@nakit 450 ^", "^15.11")
        )

        // 12. Cursor repositioning NEVER hijacks keyboard mode unless moving inside `/ desc` or `// note`
        val cursorOnWordFromCalc = com.example.ai.SmartKeyboardAdvisor.recommendMode(
            newText = "@nakit 850 Yemek",
            newCursorPos = 13, // inside "Yemek"
            currentMode = com.example.ai.SmartKeyboardMode.CALCULATOR,
            trigger = com.example.ai.SmartInputTrigger.CURSOR_MOVED
        )
        assertEquals(com.example.ai.SmartKeyboardMode.CALCULATOR, cursorOnWordFromCalc)

        val cursorOnAmountFromText = com.example.ai.SmartKeyboardAdvisor.recommendMode(
            newText = "@nakit 850 Yemek",
            newCursorPos = 9, // inside "850"
            currentMode = com.example.ai.SmartKeyboardMode.TEXT,
            trigger = com.example.ai.SmartInputTrigger.CURSOR_MOVED
        )
        assertEquals(com.example.ai.SmartKeyboardMode.TEXT, cursorOnAmountFromText)

        val cursorIntoNoteFromCalc = com.example.ai.SmartKeyboardAdvisor.recommendMode(
            newText = "@nakit -> 850 #Yemek // Fiş",
            newCursorPos = 25, // inside "// Fiş"
            currentMode = com.example.ai.SmartKeyboardMode.CALCULATOR,
            trigger = com.example.ai.SmartInputTrigger.CURSOR_MOVED
        )
        assertEquals(com.example.ai.SmartKeyboardMode.TEXT, cursorIntoNoteFromCalc)

        // 13. Tight inline addition (`450+`) opens CALCULATOR; standalone currency does NOT force numpad
        val tightInlinePlus = com.example.ai.SmartKeyboardAdvisor.recommendMode(
            newText = "@nakit 450+",
            newCursorPos = 11,
            currentMode = com.example.ai.SmartKeyboardMode.TEXT,
            trigger = com.example.ai.SmartInputTrigger.TYPED_TEXT
        )
        assertEquals(com.example.ai.SmartKeyboardMode.CALCULATOR, tightInlinePlus)

        val standaloneCurrency = com.example.ai.SmartKeyboardAdvisor.recommendMode(
            newText = "@nakit ₺",
            newCursorPos = 8,
            currentMode = com.example.ai.SmartKeyboardMode.TEXT,
            trigger = com.example.ai.SmartInputTrigger.TYPED_TEXT
        )
        assertEquals(com.example.ai.SmartKeyboardMode.TEXT, standaloneCurrency)

        // 14. Picking a target chip directly from CALCULATOR when amount already exists hands off to TEXT
        val pickTargetFromCalcAfterAmount = com.example.ai.SmartKeyboardAdvisor.recommendMode(
            newText = "@nakit 850 #Yemek ",
            newCursorPos = 18,
            currentMode = com.example.ai.SmartKeyboardMode.CALCULATOR,
            trigger = com.example.ai.SmartInputTrigger.PICKED_SUGGESTION,
            previousText = "@nakit 850 ",
            previousCursorPos = 11,
            suggestionKind = SuggestionKind.TARGET_ACCOUNT,
            insertedText = "#Yemek "
        )
        assertEquals(com.example.ai.SmartKeyboardMode.TEXT, pickTargetFromCalcAfterAmount)

        // 15. AC numeric token range finder targets only the number at cursor, never accounts or full draft
        val numRange = com.example.ai.SmartKeyboardAdvisor.findNumericTokenRangeAtCursor(
            text = "@Banka -> 850 #Elektrik + 1250",
            cursorPos = 30
        )
        assertEquals(26..29, numRange)
        assertNull(
            com.example.ai.SmartKeyboardAdvisor.findNumericTokenRangeAtCursor(
                text = "@\"121 Nakit\" -> #Market",
                cursorPos = 5
            )
        )
    }

    @Test
    fun smartKeyboardAdvisor_progressiveNextSlotPrediction_coversAllFlows() {
        val advisor = com.example.ai.SmartKeyboardAdvisor
        val textMode = com.example.ai.SmartKeyboardMode.TEXT
        val calcMode = com.example.ai.SmartKeyboardMode.CALCULATOR

        // 1. `@banka ->` (typed WITHOUT trailing space!) immediately opens CALCULATOR
        assertEquals(
            com.example.ai.SmartNextSlot.AMOUNT,
            advisor.predictNextSlot("@banka ->")
        )
        assertEquals(
            calcMode,
            advisor.recommendMode(
                newText = "@banka ->",
                newCursorPos = 9,
                currentMode = textMode,
                trigger = com.example.ai.SmartInputTrigger.TYPED_TEXT,
                previousText = "@banka -",
                previousCursorPos = 8
            )
        )
        assertTrue(advisor.needsLeadingSpaceBeforeCalculatorInput("@banka ->"))
        assertFalse(advisor.needsLeadingSpaceBeforeCalculatorInput("@banka -> "))

        // 1b. `@banka -> ` and `@banka ->  ` and Unicode `→` also open CALCULATOR
        for (variant in listOf("@banka -> ", "@banka ->  ", "@banka =>", "@banka →")) {
            assertEquals(
                calcMode,
                advisor.recommendMode(
                    newText = variant,
                    newCursorPos = variant.length,
                    currentMode = textMode,
                    trigger = com.example.ai.SmartInputTrigger.TYPED_TEXT
                )
            )
        }

        // 2. Budget-first `550 ` on calculator hands off to TEXT (for `@source` / `#target`)
        assertEquals(
            com.example.ai.SmartNextSlot.SOURCE_OR_TARGET,
            advisor.predictNextSlot("550 ")
        )
        assertEquals(
            textMode,
            advisor.recommendMode(
                newText = "550 ",
                newCursorPos = 4,
                currentMode = calcMode,
                trigger = com.example.ai.SmartInputTrigger.CALC_SPACE,
                insertedText = " "
            )
        )
        // And typing `550 ` on system keyboard stays in TEXT
        assertEquals(
            textMode,
            advisor.recommendMode(
                newText = "550 ",
                newCursorPos = 4,
                currentMode = textMode,
                trigger = com.example.ai.SmartInputTrigger.TYPED_TEXT,
                previousText = "550",
                previousCursorPos = 3
            )
        )

        // 3. Budget-first split flow: `550 @banka ->` opens CALCULATOR, then `550 @banka -> 300 ` -> TEXT
        assertEquals(
            calcMode,
            advisor.recommendMode(
                newText = "550 @banka ->",
                newCursorPos = 13,
                currentMode = textMode,
                trigger = com.example.ai.SmartInputTrigger.TYPED_TEXT
            )
        )
        assertEquals(
            com.example.ai.SmartNextSlot.TARGET_ACCOUNT,
            advisor.predictNextSlot("550 @banka -> 300 ")
        )
        assertEquals(
            textMode,
            advisor.recommendMode(
                newText = "550 @banka -> 300 ",
                newCursorPos = 18,
                currentMode = calcMode,
                trigger = com.example.ai.SmartInputTrigger.CALC_SPACE
            )
        )
        // Picking a single target when LHS already has budget `550 @banka -> #market ` completes in TEXT
        assertEquals(
            textMode,
            advisor.recommendMode(
                newText = "550 @banka -> #market ",
                newCursorPos = 22,
                currentMode = calcMode,
                trigger = com.example.ai.SmartInputTrigger.PICKED_SUGGESTION,
                previousText = "550 @banka -> ",
                previousCursorPos = 14,
                suggestionKind = SuggestionKind.TARGET_ACCOUNT,
                insertedText = "#market "
            )
        )
        // Picking target on 2nd split leg with no amount yet (`550 @banka -> 300 #market + #kahve `) -> CALCULATOR
        assertEquals(
            calcMode,
            advisor.recommendMode(
                newText = "550 @banka -> 300 #market + #kahve ",
                newCursorPos = 35,
                currentMode = textMode,
                trigger = com.example.ai.SmartInputTrigger.PICKED_SUGGESTION,
                previousText = "550 @banka -> 300 #market + ",
                previousCursorPos = 28,
                suggestionKind = SuggestionKind.TARGET_ACCOUNT,
                insertedText = "#kahve "
            )
        )

        // 4. Reverse flow `<-`:
        //    - `#market <-` (no amount on LHS) -> CALCULATOR
        //    - `550 #market <-` (LHS already has amount) -> TEXT for `@source`
        //    - `#market <- 550 ` (Space after amount on RHS) -> TEXT for `@source`
        //    - `#market <- @banka ` (picked source with no amount yet) -> CALCULATOR
        assertEquals(
            calcMode,
            advisor.recommendMode(
                newText = "#market <-",
                newCursorPos = 10,
                currentMode = textMode,
                trigger = com.example.ai.SmartInputTrigger.TYPED_TEXT
            )
        )
        assertEquals(
            calcMode,
            advisor.recommendMode(
                newText = "#market <- ",
                newCursorPos = 11,
                currentMode = textMode,
                trigger = com.example.ai.SmartInputTrigger.INSERTED_OPERATOR,
                operatorSymbol = "<-"
            )
        )
        assertEquals(
            textMode,
            advisor.recommendMode(
                newText = "550 #market <- ",
                newCursorPos = 15,
                currentMode = calcMode,
                trigger = com.example.ai.SmartInputTrigger.INSERTED_OPERATOR,
                operatorSymbol = "<-"
            )
        )
        assertEquals(
            com.example.ai.SmartNextSlot.SOURCE_ACCOUNT,
            advisor.predictNextSlot("#market <- 550 ")
        )
        assertEquals(
            textMode,
            advisor.recommendMode(
                newText = "#market <- 550 ",
                newCursorPos = 15,
                currentMode = calcMode,
                trigger = com.example.ai.SmartInputTrigger.CALC_SPACE
            )
        )
        assertEquals(
            calcMode,
            advisor.recommendMode(
                newText = "#market <- @banka ",
                newCursorPos = 18,
                currentMode = textMode,
                trigger = com.example.ai.SmartInputTrigger.PICKED_SUGGESTION,
                previousText = "#market <- ",
                previousCursorPos = 11,
                suggestionKind = SuggestionKind.SOURCE_ACCOUNT,
                insertedText = "@banka "
            )
        )

        // 5. Split `+`, remainder `+ ?`, and colon multi-source `:`
        assertEquals(
            calcMode,
            advisor.recommendMode(
                newText = "@banka -> 300 #market +",
                newCursorPos = 23,
                currentMode = textMode,
                trigger = com.example.ai.SmartInputTrigger.TYPED_TEXT
            )
        )
        assertEquals(
            textMode,
            advisor.recommendMode(
                newText = "550 @banka -> 300 #market + ? ",
                newCursorPos = 30,
                currentMode = calcMode,
                trigger = com.example.ai.SmartInputTrigger.PICKED_SUGGESTION,
                suggestionKind = SuggestionKind.ACTION_HINT,
                insertedText = "+ ? "
            )
        )
        assertEquals(
            com.example.ai.SmartNextSlot.SOURCE_ACCOUNT,
            advisor.predictNextSlot("@banka -> 300 #market : ")
        )

        // 6. External / template draft loading routes progressively
        assertEquals(
            calcMode,
            advisor.recommendMode(
                newText = "@banka -> ",
                newCursorPos = 10,
                currentMode = textMode,
                trigger = com.example.ai.SmartInputTrigger.DRAFT_LOADED
            )
        )
        assertEquals(
            textMode,
            advisor.recommendMode(
                newText = "550 ",
                newCursorPos = 4,
                currentMode = calcMode,
                trigger = com.example.ai.SmartInputTrigger.DRAFT_LOADED
            )
        )
    }

    @Test
    fun gnuCashXml_1to1RoundTrip_preservesAllMetadataAndSkipsTemplates() {
        val rootGuid = "00000000000000000000000000000001"
        val bankGuid = "11111111111111111111111111111111"
        val usdGuid = "22222222222222222222222222222222"
        val goldGuid = "33333333333333333333333333333333"
        val tradingGuid = "44444444444444444444444444444444"
        val expGuid = "55555555555555555555555555555555"
        val txnGuid = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
        val s1Guid = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"
        val s2Guid = "cccccccccccccccccccccccccccccccc"

        val sampleXml = """
            <?xml version="1.0" encoding="utf-8" ?>
            <gnc-v2
                 xmlns:gnc="http://www.gnucash.org/XML/gnc"
                 xmlns:act="http://www.gnucash.org/XML/act"
                 xmlns:book="http://www.gnucash.org/XML/book"
                 xmlns:cd="http://www.gnucash.org/XML/cd"
                 xmlns:cmdty="http://www.gnucash.org/XML/cmdty"
                 xmlns:slot="http://www.gnucash.org/XML/slot"
                 xmlns:split="http://www.gnucash.org/XML/split"
                 xmlns:sx="http://www.gnucash.org/XML/sx"
                 xmlns:trn="http://www.gnucash.org/XML/trn"
                 xmlns:ts="http://www.gnucash.org/XML/ts">
              <gnc:count-data cd:type="book">1</gnc:count-data>
              <gnc:book version="2.0.0">
                <book:id type="guid">99999999999999999999999999999999</book:id>
                <gnc:account version="2.0.0">
                  <act:name>Root Account</act:name>
                  <act:id type="guid">$rootGuid</act:id>
                  <act:type>ROOT</act:type>
                </gnc:account>
                <gnc:account version="2.0.0">
                  <act:name>Vadesiz Banka</act:name>
                  <act:id type="guid">$bankGuid</act:id>
                  <act:type>BANK</act:type>
                  <act:commodity><cmdty:space>CURRENCY</cmdty:space><cmdty:id>TRY</cmdty:id></act:commodity>
                  <act:commodity-scu>100</act:commodity-scu>
                  <act:code>102.01</act:code>
                  <act:description>Ana TL hesabı</act:description>
                  <act:slots>
                    <slot><slot:key>color</slot:key><slot:value type="string">rgb(16,185,129)</slot:value></slot>
                  </act:slots>
                  <act:parent type="guid">$rootGuid</act:parent>
                </gnc:account>
                <gnc:account version="2.0.0">
                  <act:name>USD Hesabı</act:name>
                  <act:id type="guid">$usdGuid</act:id>
                  <act:type>BANK</act:type>
                  <act:commodity><cmdty:space>CURRENCY</cmdty:space><cmdty:id>USD</cmdty:id></act:commodity>
                  <act:commodity-scu>100</act:commodity-scu>
                  <act:parent type="guid">$rootGuid</act:parent>
                </gnc:account>
                <gnc:account version="2.0.0">
                  <act:name>Gram Altın</act:name>
                  <act:id type="guid">$goldGuid</act:id>
                  <act:type>ASSET</act:type>
                  <act:commodity><cmdty:space>NONCURRENCY</cmdty:space><cmdty:id>GRAM</cmdty:id></act:commodity>
                  <act:commodity-scu>1000</act:commodity-scu>
                  <act:slots>
                    <slot><slot:key>placeholder</slot:key><slot:value type="string">true</slot:value></slot>
                  </act:slots>
                  <act:parent type="guid">$rootGuid</act:parent>
                </gnc:account>
                <gnc:account version="2.0.0">
                  <act:name>Trading</act:name>
                  <act:id type="guid">$tradingGuid</act:id>
                  <act:type>TRADING</act:type>
                  <act:commodity><cmdty:space>CURRENCY</cmdty:space><cmdty:id>TRY</cmdty:id></act:commodity>
                  <act:parent type="guid">$rootGuid</act:parent>
                </gnc:account>
                <gnc:account version="2.0.0">
                  <act:name>Yemek</act:name>
                  <act:id type="guid">$expGuid</act:id>
                  <act:type>EXPENSE</act:type>
                  <act:commodity><cmdty:space>CURRENCY</cmdty:space><cmdty:id>TRY</cmdty:id></act:commodity>
                  <act:parent type="guid">$rootGuid</act:parent>
                </gnc:account>
                <gnc:transaction version="2.0.0">
                  <trn:id type="guid">$txnGuid</trn:id>
                  <trn:currency><cmdty:space>CURRENCY</cmdty:space><cmdty:id>TRY</cmdty:id></trn:currency>
                  <trn:num>INV-42</trn:num>
                  <trn:date-posted><ts:date>2026-11-20 10:30:00 +0000</ts:date></trn:date-posted>
                  <trn:date-entered><ts:date>2026-11-20 10:35:00 +0000</ts:date></trn:date-entered>
                  <trn:description>Döviz Alımı</trn:description>
                  <trn:slots>
                    <slot><slot:key>notes</slot:key><slot:value type="string">Kur 34.50</slot:value></slot>
                  </trn:slots>
                  <trn:splits>
                    <trn:split>
                      <split:id type="guid">$s1Guid</split:id>
                      <split:memo>100 USD giriş</split:memo>
                      <split:action>Buy</split:action>
                      <split:reconciled-state>c</split:reconciled-state>
                      <split:value>345000/100</split:value>
                      <split:quantity>10000/100</split:quantity>
                      <split:account type="guid">$usdGuid</split:account>
                      <split:slots>
                        <slot><slot:key>online_id</slot:key><slot:value type="string">0/1</slot:value></slot>
                      </split:slots>
                    </trn:split>
                    <trn:split>
                      <split:id type="guid">$s2Guid</split:id>
                      <split:reconciled-state>y</split:reconciled-state>
                      <split:value>-345000/100</split:value>
                      <split:quantity>-345000/100</split:quantity>
                      <split:account type="guid">$bankGuid</split:account>
                    </trn:split>
                  </trn:splits>
                </gnc:transaction>
                <gnc:template-transactions>
                  <gnc:account version="2.0.0">
                    <act:name>Template Root</act:name>
                    <act:id type="guid">dddddddddddddddddddddddddddddddd</act:id>
                    <act:type>ROOT</act:type>
                  </gnc:account>
                  <gnc:account version="2.0.0">
                    <act:name>Fake Sched Acc</act:name>
                    <act:id type="guid">eeeeeeeeeeeeeeeeeeeeeeeeeeeeeeee</act:id>
                    <act:type>BANK</act:type>
                    <act:commodity><cmdty:space>template</cmdty:space><cmdty:id>template</cmdty:id></act:commodity>
                  </gnc:account>
                  <gnc:transaction version="2.0.0">
                    <trn:id type="guid">ffffffffffffffffffffffffffffffff</trn:id>
                    <trn:currency><cmdty:space>CURRENCY</cmdty:space><cmdty:id>TRY</cmdty:id></trn:currency>
                    <trn:date-posted><ts:date>2026-12-01 00:00:00 +0000</ts:date></trn:date-posted>
                    <trn:description>Scheduled Template Should Be Skipped</trn:description>
                    <trn:splits>
                      <trn:split>
                        <split:id type="guid">1234567890abcdef1234567890abcdef</split:id>
                        <split:value>0/1</split:value>
                        <split:quantity>0/1</split:quantity>
                        <split:account type="guid">eeeeeeeeeeeeeeeeeeeeeeeeeeeeeeee</split:account>
                      </trn:split>
                    </trn:splits>
                  </gnc:transaction>
                </gnc:template-transactions>
                <gnc:schedxaction version="2.0.0">
                  <sx:id type="guid">abcdef1234567890abcdef1234567890</sx:id>
                  <sx:name>Kira Planlı</sx:name>
                </gnc:schedxaction>
              </gnc:book>
            </gnc-v2>
        """.trimIndent()

        // 1. Import GnuCash XML
        val book = com.example.data.importexport.GnuCashImporter.parseStream(
            sampleXml.byteInputStream(),
            "desktop_book.gnucash",
            "TRY"
        )

        // Templates and ROOT account must NOT pollute live accounts/transactions
        assertEquals(5, book.accounts.size)
        assertEquals(1, book.transactions.size)
        assertEquals(2, book.splits.size)

        val bank = book.accounts.first { it.id == bankGuid }
        assertEquals("BANK", bank.gnuCashType)
        assertEquals("102.01", bank.accountCode)
        assertEquals("#10B981", bank.colorHex)
        assertEquals(null, bank.parentId) // direct child of Root normalized to null

        val gold = book.accounts.first { it.id == goldGuid }
        assertEquals("GRAM", gold.currency)
        assertEquals("NONCURRENCY", gold.commoditySpace)
        assertEquals(1000, gold.commodityScu)
        assertTrue(gold.isPlaceholder)

        val trading = book.accounts.first { it.id == tradingGuid }
        assertEquals(AccountType.EQUITY, trading.type)
        assertEquals("TRADING", trading.gnuCashType)
        assertTrue(trading.isHidden)

        val txn = book.transactions.first()
        assertEquals(txnGuid, txn.id)
        assertEquals("INV-42", txn.transactionNumber)
        assertEquals("Kur 34.50", txn.note)
        assertTrue(txn.dateEntered > txn.timestamp)

        // Verify <split:slots> did NOT overwrite <split:value> and both value/quantity preserved
        val usdSplit = book.splits.first { it.id == s1Guid }
        assertEquals(345_000L, usdSplit.valueCents)
        assertEquals(10_000L, usdSplit.amountCents)
        assertEquals("USD", usdSplit.currencyCode)
        assertEquals("Buy", usdSplit.action)
        assertEquals("c", usdSplit.reconciledState)

        val bankSplit = book.splits.first { it.id == s2Guid }
        assertEquals(345_000L, bankSplit.valueCents)
        assertEquals(345_000L, bankSplit.amountCents)
        assertEquals(SplitType.CREDIT, bankSplit.type)

        // Multi-currency transaction must evaluate as balanced in transaction currency (TRY)
        val domainTxn = TransactionWithSplits(
            id = txn.id,
            title = txn.title,
            timestamp = txn.timestamp,
            dateEntered = txn.dateEntered,
            note = txn.note,
            currencyCode = txn.currencyCode,
            transactionNumber = txn.transactionNumber,
            splits = book.splits.map {
                Split(it.id, it.transactionId, it.accountId, it.amountCents, it.type, it.currencyCode, it.memo, it.reconciledState, it.valueCents, it.action)
            }
        )
        assertTrue("Multi-currency GnuCash txn must balance via split:value", domainTxn.isBalanced)
        assertEquals(345_000L, domainTxn.totalAmountCents)
        assertEquals("TRY", domainTxn.primaryCurrencyCode)

        // 2. Export back to 1:1 GnuCash XML
        val sw = java.io.StringWriter()
        com.example.data.repository.GnuCashRepository.writeExportToWriter(
            format = com.example.data.repository.ExportFormat.GNUCASH_XML,
            writer = sw,
            accountsList = book.accounts,
            accountsById = book.accounts.associateBy { it.id },
            transactions = book.transactions,
            splitsByTxn = book.splits.groupBy { it.transactionId }
        )
        val exportedXml = sw.toString()
        assertTrue(exportedXml.contains("<book:id type=\"guid\">"))
        assertTrue(exportedXml.contains("<act:type>ROOT</act:type>"))
        assertTrue(exportedXml.contains("<act:type>BANK</act:type>"))
        assertTrue(exportedXml.contains("<act:type>TRADING</act:type>"))
        assertTrue(exportedXml.contains("<act:code>102.01</act:code>"))
        assertTrue(exportedXml.contains("<split:value>345000/100</split:value>"))
        assertTrue(exportedXml.contains("<split:quantity>10000/100</split:quantity>"))
        assertTrue(exportedXml.contains("<split:action>Buy</split:action>"))
        assertTrue(exportedXml.contains("<slot:key>notes</slot:key>"))

        // 3. Re-import exported XML -> lossless 1:1 round-trip
        val reimported = com.example.data.importexport.GnuCashImporter.parseStream(
            exportedXml.byteInputStream(),
            "reexported.gnucash",
            "TRY"
        )
        assertEquals(book.accounts.size, reimported.accounts.size)
        assertEquals(book.transactions.size, reimported.transactions.size)
        assertEquals(book.splits.size, reimported.splits.size)

        val reBank = reimported.accounts.first { it.id == bankGuid }
        assertEquals(bank.gnuCashType, reBank.gnuCashType)
        assertEquals(bank.accountCode, reBank.accountCode)
        assertEquals(bank.colorHex, reBank.colorHex)

        val reGold = reimported.accounts.first { it.id == goldGuid }
        assertEquals("GRAM", reGold.currency)
        assertEquals("NONCURRENCY", reGold.commoditySpace)
        assertEquals(1000, reGold.commodityScu)

        val reTxn = reimported.transactions.first()
        assertEquals(txn.id, reTxn.id)
        assertEquals(txn.timestamp, reTxn.timestamp)
        assertEquals(txn.dateEntered, reTxn.dateEntered)
        assertEquals(txn.note, reTxn.note)
        assertEquals(txn.transactionNumber, reTxn.transactionNumber)

        val reUsdSplit = reimported.splits.first { it.id == s1Guid }
        assertEquals(345_000L, reUsdSplit.valueCents)
        assertEquals(10_000L, reUsdSplit.amountCents)
        assertEquals("Buy", reUsdSplit.action)
        assertEquals("c", reUsdSplit.reconciledState)
    }

    @Test
    fun smartParser_quotedAccountWithNumbersAndHash_neverExtractsInnerDigits() {
        val numberedCash = Account(id = "a_121", name = "# 121 Nakit##", type = AccountType.ASSET, currency = "TRY")
        val food = Account(id = "a_food", name = "Yemek", type = AccountType.EXPENSE, currency = "TRY")
        val market = Account(id = "a_market", name = "Market", type = AccountType.EXPENSE, currency = "TRY")
        val accounts = listOf(numberedCash, food, market)

        // 1. Mid-typing multi-leg input from user screenshot: `@"# 121 Nakit##" 850 -> Yemek 89 + `
        // `121` inside quotes MUST NEVER be extracted as an amount!
        val midTyping = SmartLedgerParser.parse(
            memoId = "m_quoted_1",
            text = "@\"# 121 Nakit##\" 850 -> Yemek 89 + ",
            accounts = accounts,
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH
        )
        assertTrue(midTyping.isSuccess)
        assertEquals(1, midTyping.proposals.size)
        assertEquals("a_121", midTyping.proposals[0].fromAccountId)
        assertEquals("a_food", midTyping.proposals[0].toAccountId)
        assertEquals(8_900L, midTyping.proposals[0].amountCents)

        // 2. Completing the split with `? Market` computes exact remainder 850 - 89 = 761 TL
        val withRemainder = SmartLedgerParser.parse(
            memoId = "m_quoted_2",
            text = "@\"# 121 Nakit##\" 850 -> Yemek 89 + ? Market",
            accounts = accounts,
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH
        )
        assertTrue(withRemainder.isSuccess)
        assertEquals(2, withRemainder.proposals.size)
        assertEquals("a_121", withRemainder.proposals[0].fromAccountId)
        assertEquals("a_food", withRemainder.proposals[0].toAccountId)
        assertEquals(8_900L, withRemainder.proposals[0].amountCents)
        assertEquals("a_121", withRemainder.proposals[1].fromAccountId)
        assertEquals("a_market", withRemainder.proposals[1].toAccountId)
        assertEquals(76_100L, withRemainder.proposals[1].amountCents)

        // 3. Autocomplete automatically quotes account names containing digits or `#`
        val sug = SmartAutocompleteEngine.suggest("@121", 4, accounts, emptyList())
        assertTrue(sug.any { it.insertText == "@\"# 121 Nakit##\" " })
    }

    @Test
    fun gnuCashGzipAndXml_roundTrip_preservesFavoritesEmptyDescriptionsPricesAndBalancedValues() {
        val parentGuid = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
        val cashGuid = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"
        val foodGuid = "cccccccccccccccccccccccccccccccc"
        val txnGuid = "dddddddddddddddddddddddddddddddd"
        val s1Guid = "11111111111111111111111111111111"
        val s2Guid = "22222222222222222222222222222222"

        val parentAcc = com.example.data.local.AccountEntity(
            id = parentGuid,
            name = "Expenses",
            type = AccountType.EXPENSE,
            parentId = null,
            currency = "TRY",
            colorHex = null,
            isPlaceholder = true,
            gnuCashType = "EXPENSE",
            commoditySpace = "ISO4217",
            isFavorite = false
        )
        val cashAcc = com.example.data.local.AccountEntity(
            id = cashGuid,
            name = "Wallet",
            type = AccountType.ASSET,
            parentId = null,
            currency = "TRY",
            colorHex = "#2E7D32",
            gnuCashType = "CASH",
            commoditySpace = "CURRENCY",
            isFavorite = true
        )
        val foodAcc = com.example.data.local.AccountEntity(
            id = foodGuid,
            name = "Food",
            type = AccountType.EXPENSE,
            parentId = parentGuid,
            currency = "TRY",
            colorHex = null,
            gnuCashType = "EXPENSE",
            isFavorite = false
        )
        val accounts = listOf(parentAcc, cashAcc, foodAcc)
        val txn = com.example.data.local.TransactionEntity(
            id = txnGuid,
            title = "",
            timestamp = 1765000000000L,
            note = "Coffee run",
            transactionNumber = "104",
            currencyCode = "TRY",
            dateEntered = 1765000000000L
        )
        val splits = listOf(
            com.example.data.local.SplitEntity(
                id = s1Guid,
                transactionId = txnGuid,
                accountId = foodGuid,
                amountCents = 15_000L,
                type = SplitType.DEBIT,
                currencyCode = "TRY",
                reconciledState = "y",
                valueCents = 0L
            ),
            com.example.data.local.SplitEntity(
                id = s2Guid,
                transactionId = txnGuid,
                accountId = cashGuid,
                amountCents = 15_000L,
                type = SplitType.CREDIT,
                currencyCode = "TRY",
                reconciledState = "n",
                valueCents = 15_000L
            )
        )
        val prices = listOf(
            com.example.data.local.HistoricalRateEntity(
                dateKey = "2026-12-06",
                currencyCode = "USD",
                rateToTry = 35.42
            )
        )

        val xmlWriter = java.io.StringWriter()
        com.example.data.repository.GnuCashRepository.writeExportToWriter(
            format = com.example.data.repository.ExportFormat.GNUCASH_XML,
            writer = xmlWriter,
            accountsList = accounts,
            accountsById = accounts.associateBy { it.id },
            transactions = listOf(txn),
            splitsByTxn = mapOf(txnGuid to splits),
            historicalPrices = prices,
            bookId = "test_drive_book"
        )
        val xml = xmlWriter.toString()

        assertTrue(xml.contains("<gnc:count-data cd:type=\"price\">1</gnc:count-data>"))
        assertTrue(xml.contains("<slot:key>favorite</slot:key>"))
        assertTrue(xml.contains("<cmdty:space>CURRENCY</cmdty:space>"))
        assertFalse(xml.contains("ISO4217"))
        assertTrue(xml.contains("<split:value>15000/100</split:value>"))
        assertTrue(xml.contains("<split:value>-15000/100</split:value>"))

        val gzipOut = java.io.ByteArrayOutputStream()
        java.util.zip.GZIPOutputStream(gzipOut).use { gz ->
            gz.write(xml.toByteArray(Charsets.UTF_8))
        }
        val parsed = com.example.data.importexport.GnuCashImporter.parseStream(
            inputStream = java.io.ByteArrayInputStream(gzipOut.toByteArray()),
            fileName = "drive_ledger.gnucash",
            defaultCurrency = "TRY"
        )

        assertTrue(parsed.wasGzip)
        assertEquals("GnuCash XML", parsed.formatLabel)
        assertEquals(3, parsed.accounts.size)
        assertEquals(1, parsed.transactions.size)
        assertEquals(2, parsed.splits.size)
        assertEquals(1, parsed.historicalRates.size)

        val reCash = parsed.accounts.first { it.id == cashGuid }
        assertTrue(reCash.isFavorite)
        assertEquals("#2E7D32", reCash.colorHex)
        assertEquals("CASH", reCash.gnuCashType)

        val reFood = parsed.accounts.first { it.id == foodGuid }
        assertFalse(reFood.isFavorite)
        assertEquals(null, reFood.colorHex)
        assertEquals(parentGuid, reFood.parentId)

        val reTxn = parsed.transactions.first()
        assertEquals("", reTxn.title)
        assertEquals("Coffee run", reTxn.note)
        assertEquals("104", reTxn.transactionNumber)

        val reDebit = parsed.splits.first { it.id == s1Guid }
        assertEquals(15_000L, reDebit.valueCents)
        assertEquals(15_000L, reDebit.amountCents)
        assertEquals("y", reDebit.reconciledState)

        assertEquals("USD", parsed.historicalRates.first().currencyCode)
        assertEquals(35.42, parsed.historicalRates.first().rateToTry, 0.001)
    }

    @Test
    fun gnuCashQifAndCsvExport_emitFullColonAccountPathsAndSignedAmounts() {
        val expRoot = com.example.data.local.AccountEntity("a1", "Expenses", AccountType.EXPENSE, null, "TRY", isPlaceholder = true)
        val food = com.example.data.local.AccountEntity("a2", "Food", AccountType.EXPENSE, "a1", "TRY")
        val cash = com.example.data.local.AccountEntity("a3", "Cash", AccountType.ASSET, null, "TRY")
        val accounts = listOf(expRoot, food, cash)
        val txn = com.example.data.local.TransactionEntity("t1", "Lunch", 1765000000000L, currencyCode = "TRY")
        val splits = listOf(
            com.example.data.local.SplitEntity("s1", "t1", "a2", 5_000L, SplitType.DEBIT, "TRY", valueCents = 5_000L),
            com.example.data.local.SplitEntity("s2", "t1", "a3", 5_000L, SplitType.CREDIT, "TRY", valueCents = 5_000L)
        )

        val qifWriter = java.io.StringWriter()
        com.example.data.repository.GnuCashRepository.writeExportToWriter(
            format = com.example.data.repository.ExportFormat.QIF,
            writer = qifWriter,
            accountsList = accounts,
            accountsById = accounts.associateBy { it.id },
            transactions = listOf(txn),
            splitsByTxn = mapOf("t1" to splits)
        )
        val qif = qifWriter.toString()
        assertTrue(qif.contains("SExpenses:Food\n"))
        assertFalse(qif.contains("[TRY]"))

        val csvWriter = java.io.StringWriter()
        com.example.data.repository.GnuCashRepository.writeExportToWriter(
            format = com.example.data.repository.ExportFormat.CSV,
            writer = csvWriter,
            accountsList = accounts,
            accountsById = accounts.associateBy { it.id },
            transactions = listOf(txn),
            splitsByTxn = mapOf("t1" to splits)
        )
        val csv = csvWriter.toString()
        assertTrue(csv.contains("\"Expenses:Food\""))
        assertTrue(csv.contains("\"50.00\""))
        assertTrue(csv.contains("\"-50.00\""))
    }

    @Test
    fun gnuCashPocketSchema_fullCompatibilityAndNamespaceValidation() {
        val rootDupGuid = "00000000000000000000000000000001"
        val assetGuid = "11fa67ab80d2e7862fecf31fc390c5c2"
        val gbpAccGuid = "a8508cc9ea344d92824e4b46a02fa7b1"
        val cashGuid = "b687a487849470c25e0ff5aaad6a522b"
        val txnGuid = "76577f38a1f144e2858fb91718a57661"
        val orphanTxnGuid = "99999999999999999999999999999999"

        val accounts = listOf(
            // Accidental duplicate ROOT account must be filtered out
            com.example.data.local.AccountEntity(
                id = rootDupGuid,
                name = "Root Account",
                type = AccountType.ASSET,
                parentId = null,
                currency = "TRY",
                gnuCashType = "ROOT"
            ),
            com.example.data.local.AccountEntity(
                id = assetGuid,
                name = "100 Varlıklar",
                type = AccountType.ASSET,
                parentId = rootDupGuid,
                currency = "TRY",
                colorHex = "#1469EB",
                description = "Assets",
                gnuCashType = "ASSET"
            ),
            com.example.data.local.AccountEntity(
                id = gbpAccGuid,
                name = "GBP",
                type = AccountType.ASSET,
                parentId = assetGuid,
                currency = "TRY",
                gnuCashType = "CURRENCY"
            ),
            com.example.data.local.AccountEntity(
                id = cashGuid,
                name = "# 121 Nakit##",
                type = AccountType.ASSET,
                parentId = assetGuid,
                currency = "TRY",
                colorHex = "rgb(43, 138, 109)",
                gnuCashType = "CASH",
                isFavorite = true
            )
        )

        val txns = listOf(
            com.example.data.local.TransactionEntity(
                id = txnGuid,
                title = "Ptt",
                timestamp = 1783510972000L,
                note = "Transfer note",
                currencyCode = "TRY",
                dateEntered = 1783510972000L
            ),
            // Orphan transaction pointing to a deleted account must be excluded from count-data & body
            com.example.data.local.TransactionEntity(
                id = orphanTxnGuid,
                title = "Orphan",
                timestamp = 1783510972000L,
                currencyCode = "TRY"
            )
        )

        val splits = mapOf(
            txnGuid to listOf(
                com.example.data.local.SplitEntity("3f9761f40f1147d1860bab98008316f7", txnGuid, gbpAccGuid, 10_000L, SplitType.DEBIT, "TRY", valueCents = 10_000L),
                com.example.data.local.SplitEntity("c9776b43e73e489c962da447f5a777ff", txnGuid, cashGuid, 10_000L, SplitType.CREDIT, "TRY", valueCents = 10_000L)
            ),
            orphanTxnGuid to listOf(
                com.example.data.local.SplitEntity("88888888888888888888888888888888", orphanTxnGuid, "missing_account_id", 5_000L, SplitType.DEBIT, "TRY", valueCents = 5_000L)
            )
        )

        val prices = listOf(
            // Self-price TRY->TRY must be filtered out
            com.example.data.local.HistoricalRateEntity("2026-07-08", "TRY", 1.0),
            com.example.data.local.HistoricalRateEntity("2026-07-08", "USD", 35.42)
        )

        val sw = java.io.StringWriter()
        com.example.data.repository.GnuCashRepository.writeExportToWriter(
            format = com.example.data.repository.ExportFormat.GNUCASH_GNCA,
            writer = sw,
            accountsList = accounts,
            accountsById = accounts.associateBy { it.id },
            transactions = txns,
            splitsByTxn = splits,
            historicalPrices = prices,
            bookId = "anadosya_v11"
        )
        val xml = sw.toString()

        // 1. Validate XML namespaces strictly with a namespace-aware SAX parser
        val nsFactory = javax.xml.parsers.SAXParserFactory.newInstance().apply {
            isNamespaceAware = true
        }
        nsFactory.newSAXParser().parse(
            java.io.ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)),
            org.xml.sax.helpers.DefaultHandler()
        )

        // 2. Verify exact GnuCash Pocket / Desktop structure
        assertTrue(xml.startsWith("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"))
        assertTrue(xml.contains("xmlns:vendor=\"http://www.gnucash.org/XML/vendor\""))
        assertTrue(xml.contains("<cmdty:fraction>100</cmdty:fraction>"))
        assertTrue(xml.contains("<cmdty:space>template</cmdty:space>"))
        assertTrue(xml.contains("<cmdty:xcode>template</cmdty:xcode>"))
        assertTrue(xml.contains("<gnc:count-data cd:type=\"account\">4</gnc:count-data>")) // 1 Root + 3 non-root
        assertTrue(xml.contains("<gnc:count-data cd:type=\"transaction\">1</gnc:count-data>")) // orphan excluded
        assertTrue(xml.contains("<gnc:count-data cd:type=\"price\">1</gnc:count-data>")) // TRY->TRY excluded
        assertEquals(1, Regex("<act:type>ROOT</act:type>").findAll(xml).count())
        assertTrue(xml.contains("<act:type>CURRENCY</act:type>"))
        assertTrue(xml.contains("<slot:value type=\"string\">rgb(20,105,235)</slot:value>"))
        assertTrue(xml.contains("<slot:value type=\"string\">rgb(43,138,109)</slot:value>"))
        assertFalse(xml.contains("#1469EB"))

        // 3. Verify ExportFormat MIME types & filenames never produce .gz
        assertEquals("application/x-gnucash", com.example.data.repository.ExportFormat.GNUCASH_GZIP.mimeType)
        assertEquals("application/x-gnucash", com.example.data.repository.ExportFormat.GNUCASH_GNCA.mimeType)
        assertEquals("ANADOSYAv11.gnucash", com.example.data.repository.ExportFormat.GNUCASH_GZIP.suggestedFileName("ANADOSYAv11.gnucash.gz"))
        assertEquals("ANADOSYAv11.gnca", com.example.data.repository.ExportFormat.GNUCASH_GNCA.suggestedFileName("ANADOSYAv11.txt"))
        assertEquals("ANADOSYAv11.xml", com.example.data.repository.ExportFormat.GNUCASH_XML.suggestedFileName("ANADOSYAv11.gnucash"))

        // 4. Verify GnuCashImporter handles GZIP .gnca AND stray preamble before <?xml
        val preambleXml = "alvtk\r\n\r\n$xml"
        val parsedPreamble = com.example.data.importexport.GnuCashImporter.parseStream(
            inputStream = java.io.ByteArrayInputStream(preambleXml.toByteArray(Charsets.UTF_8)),
            fileName = "ANADOSYAv11.txt",
            defaultCurrency = "TRY"
        )
        assertEquals(3, parsedPreamble.accounts.size)
        assertEquals(1, parsedPreamble.transactions.size)
        assertEquals("CURRENCY", parsedPreamble.accounts.first { it.id == gbpAccGuid }.gnuCashType)
        assertEquals("#1469EB", parsedPreamble.accounts.first { it.id == assetGuid }.colorHex)
        assertEquals("#2B8A6D", parsedPreamble.accounts.first { it.id == cashGuid }.colorHex)
    }

    @Test
    fun ledgerBackupManager_verifiesValidGzipAndRejectsCorruptedFiles() {
        val tempDir = java.nio.file.Files.createTempDirectory("alvetak_backup_verify_test").toFile()
        try {
            val accCash = com.example.data.local.AccountEntity(
                id = "a1000000000000000000000000000001",
                name = "Nakit",
                type = AccountType.ASSET,
                gnuCashType = "CASH",
                currency = "TRY"
            )
            val accExp = com.example.data.local.AccountEntity(
                id = "a1000000000000000000000000000002",
                name = "Market",
                type = AccountType.EXPENSE,
                gnuCashType = "EXPENSE",
                currency = "TRY"
            )
            val txn = com.example.data.local.TransactionEntity(
                id = "t1000000000000000000000000000001",
                title = "Migros",
                timestamp = 1710000000000L,
                currencyCode = "TRY"
            )
            val splits = mapOf(
                txn.id to listOf(
                    com.example.data.local.SplitEntity("s1", txn.id, accExp.id, 15000L, SplitType.DEBIT, "TRY", valueCents = 15000L),
                    com.example.data.local.SplitEntity("s2", txn.id, accCash.id, 15000L, SplitType.CREDIT, "TRY", valueCents = 15000L)
                )
            )
            val sw = java.io.StringWriter()
            com.example.data.repository.GnuCashRepository.writeExportToWriter(
                format = com.example.data.repository.ExportFormat.GNUCASH_GZIP,
                writer = sw,
                accountsList = listOf(accCash, accExp),
                accountsById = listOf(accCash, accExp).associateBy { it.id },
                transactions = listOf(txn),
                splitsByTxn = splits,
                historicalPrices = emptyList(),
                bookId = "book_verify"
            )
            val validXmlBytes = sw.toString().toByteArray(Charsets.UTF_8)

            // 1. Valid GZIP .gnucash passes full verification
            val validGzip = java.io.File(tempDir, "valid.gnucash")
            java.io.FileOutputStream(validGzip).use { fos ->
                java.util.zip.GZIPOutputStream(fos).use { gz -> gz.write(validXmlBytes) }
            }
            val verified = com.example.data.backup.LedgerBackupManager.verifyExportFile(
                file = validGzip,
                format = com.example.data.repository.ExportFormat.GNUCASH_GZIP,
                requireAtLeastOneAccount = true
            )
            assertEquals(2, verified.verifiedAccounts)
            assertEquals(1, verified.verifiedTransactions)
            assertEquals(64, verified.sha256.length)
            assertTrue(verified.sizeBytes > 0L)

            // 2. Truncated GZIP file is rejected before touching destination Drive file
            val truncatedGzip = java.io.File(tempDir, "truncated.gnucash")
            val rawBytes = validGzip.readBytes()
            truncatedGzip.writeBytes(rawBytes.copyOf(rawBytes.size - 12))
            var truncatedFailed = false
            try {
                com.example.data.backup.LedgerBackupManager.verifyExportFile(
                    file = truncatedGzip,
                    format = com.example.data.repository.ExportFormat.GNUCASH_GZIP,
                    requireAtLeastOneAccount = true
                )
            } catch (_: Throwable) {
                truncatedFailed = true
            }
            assertTrue("Truncated GZIP file must fail verification", truncatedFailed)

            // 3. Empty file is rejected
            val emptyFile = java.io.File(tempDir, "empty.gnucash").apply { createNewFile() }
            var emptyFailed = false
            try {
                com.example.data.backup.LedgerBackupManager.verifyExportFile(
                    file = emptyFile,
                    format = com.example.data.repository.ExportFormat.GNUCASH_GZIP,
                    requireAtLeastOneAccount = true
                )
            } catch (_: Throwable) {
                emptyFailed = true
            }
            assertTrue("Empty file must fail verification", emptyFailed)

            // 4. Malformed XML inside valid GZIP is rejected
            val badXmlGzip = java.io.File(tempDir, "badxml.gnucash")
            java.io.FileOutputStream(badXmlGzip).use { fos ->
                java.util.zip.GZIPOutputStream(fos).use { gz ->
                    gz.write("<gnc-v2><gnc:book><unclosed>".toByteArray(Charsets.UTF_8))
                }
            }
            var badXmlFailed = false
            try {
                com.example.data.backup.LedgerBackupManager.verifyExportFile(
                    file = badXmlGzip,
                    format = com.example.data.repository.ExportFormat.GNUCASH_GZIP,
                    requireAtLeastOneAccount = true
                )
            } catch (_: Throwable) {
                badXmlFailed = true
            }
            assertTrue("Malformed XML must fail verification", badXmlFailed)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun ledgerBackupManager_computesLedgerIntegrityAccurately() {
        val acc1 = com.example.data.local.AccountEntity("a1", "Nakit", AccountType.ASSET, currency = "TRY")
        val acc2 = com.example.data.local.AccountEntity("a2", "Yemek", AccountType.EXPENSE, currency = "TRY")
        val t1 = com.example.data.local.TransactionEntity("t1", "Öğle", 1000L, currencyCode = "TRY")
        val balancedSplits = listOf(
            com.example.data.local.SplitEntity("s1", "t1", "a2", 25000L, SplitType.DEBIT, "TRY", valueCents = 25000L),
            com.example.data.local.SplitEntity("s2", "t1", "a1", 25000L, SplitType.CREDIT, "TRY", valueCents = 25000L)
        )
        val healthy = com.example.data.backup.LedgerBackupManager.computeLedgerIntegrity(
            accounts = listOf(acc1, acc2),
            transactions = listOf(t1),
            splits = balancedSplits
        )
        assertTrue(healthy.isHealthy)
        assertEquals(0, healthy.unbalancedTransactionCount)
        assertEquals(0, healthy.orphanedSplitCount)

        // Add an unbalanced transaction + an orphaned split referencing a missing account
        val t2 = com.example.data.local.TransactionEntity("t2", "Hatalı", 2000L, currencyCode = "TRY")
        val brokenSplits = balancedSplits + listOf(
            com.example.data.local.SplitEntity("s3", "t2", "a2", 10000L, SplitType.DEBIT, "TRY", valueCents = 10000L),
            com.example.data.local.SplitEntity("s4", "t2", "missing_acc", 7500L, SplitType.CREDIT, "TRY", valueCents = 7500L)
        )
        val unhealthy = com.example.data.backup.LedgerBackupManager.computeLedgerIntegrity(
            accounts = listOf(acc1, acc2),
            transactions = listOf(t1, t2),
            splits = brokenSplits
        )
        assertFalse(unhealthy.isHealthy)
        assertEquals(1, unhealthy.unbalancedTransactionCount)
        assertEquals(1, unhealthy.orphanedSplitCount)
    }

    @Test
    fun ledgerBackupManager_managesRollingSnapshotsPruningAndSha256ConflictDetection() {
        val tempDir = java.nio.file.Files.createTempDirectory("alvetak_snapshot_test").toFile()
        try {
            val bookId = "book_alpha"
            val bookDir = com.example.data.backup.LedgerBackupManager.bookBackupDir(tempDir, bookId)
            bookDir.mkdirs()

            // Before any snapshot exists, daily backup should be due
            assertTrue(com.example.data.backup.LedgerBackupManager.shouldCreateDailySnapshot(tempDir, bookId, nowMs = 10_000_000L))

            // Create 6 snapshots: 2 manual (oldest) + 4 automatic (newer)
            val baseTs = 1_700_000_000_000L
            java.io.File(bookDir, "${baseTs + 1000}_manual_10a_5t_aaaa1111.gnucash").writeText("m1")
            java.io.File(bookDir, "${baseTs + 2000}_manual_10a_6t_aaaa2222.gnucash").writeText("m2")
            java.io.File(bookDir, "${baseTs + 3000}_daily_10a_7t_bbbb1111.gnucash").writeText("d1")
            java.io.File(bookDir, "${baseTs + 4000}_predrive_10a_8t_bbbb2222.gnucash").writeText("p1")
            java.io.File(bookDir, "${baseTs + 5000}_daily_10a_9t_bbbb3333.gnucash").writeText("d2")
            java.io.File(bookDir, "${baseTs + 6000}_predrive_10a_10t_bbbb4444.gnucash").writeText("p2")

            val beforePrune = com.example.data.backup.LedgerBackupManager.listSnapshots(tempDir, bookId)
            assertEquals(6, beforePrune.size)
            assertEquals("bbbb4444", beforePrune.first().sha256Short)
            assertEquals(com.example.data.backup.BackupTrigger.PRE_DRIVE_SAVE, beforePrune.first().trigger)

            // Daily backup not due 1 hour after latest, due 25 hours after latest
            assertFalse(com.example.data.backup.LedgerBackupManager.shouldCreateDailySnapshot(tempDir, bookId, nowMs = baseTs + 6000 + 3_600_000L))
            assertTrue(com.example.data.backup.LedgerBackupManager.shouldCreateDailySnapshot(tempDir, bookId, nowMs = baseTs + 6000 + 90_000_000L))

            // Prune down to 4 snapshots -> oldest automatic snapshots pruned while manual ones are preserved
            com.example.data.backup.LedgerBackupManager.pruneSnapshots(tempDir, bookId, maxToKeep = 4)
            val afterPrune = com.example.data.backup.LedgerBackupManager.listSnapshots(tempDir, bookId)
            assertEquals(4, afterPrune.size)
            assertTrue(afterPrune.any { it.sha256Short == "aaaa1111" })
            assertTrue(afterPrune.any { it.sha256Short == "aaaa2222" })

            // SHA-256 external modification detection
            val (hashA, sizeA) = com.example.data.backup.LedgerBackupManager.computeStreamSha256(
                java.io.ByteArrayInputStream("gnucash-desktop-v1".toByteArray())
            )
            val (hashB, sizeB) = com.example.data.backup.LedgerBackupManager.computeStreamSha256(
                java.io.ByteArrayInputStream("gnucash-desktop-v2-edited".toByteArray())
            )
            assertEquals(18L, sizeA)
            assertEquals(25L, sizeB)
            assertFalse("External edit must yield a different SHA-256 digest", hashA == hashB)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun customCurrencies_registerNormalizeAndResolveCommoditySpaceSafely() {
        try {
            SupportedCurrencies.setCustomCurrencies(
                listOf(
                    com.example.model.CurrencyInfo(
                        code = "JPY",
                        symbol = "¥",
                        nameTr = "Japon Yeni",
                        nameEn = "Japanese Yen",
                        defaultRateToTry = 0.23,
                        isCustom = true,
                        commoditySpace = SupportedCurrencies.commoditySpaceFor("JPY")
                    ),
                    com.example.model.CurrencyInfo(
                        code = "CEYREK",
                        symbol = "Ç ",
                        nameTr = "Çeyrek Altın",
                        nameEn = "Quarter Gold",
                        defaultRateToTry = 5200.0,
                        isCustom = true,
                        commoditySpace = SupportedCurrencies.commoditySpaceFor("CEYREK")
                    )
                )
            )

            assertTrue(SupportedCurrencies.ALL.any { it.code == "JPY" && it.isCustom })
            assertTrue(SupportedCurrencies.ALL.any { it.code == "CEYREK" && it.isCustom })
            assertEquals("¥", SupportedCurrencies.symbolFor("JPY"))
            assertEquals("Ç ", SupportedCurrencies.symbolFor("CEYREK"))
            assertEquals("CEYREK", SupportedCurrencies.normalizeCode("ceyrek"))
            // Standard ISO 4217 code uses CURRENCY space; non-ISO custom commodity uses USER space
            assertEquals("CURRENCY", SupportedCurrencies.commoditySpaceFor("JPY"))
            assertEquals("CURRENCY", SupportedCurrencies.commoditySpaceFor("USD"))
            assertEquals("USER", SupportedCurrencies.commoditySpaceFor("CEYREK"))
            assertEquals("USER", SupportedCurrencies.commoditySpaceFor("BTC"))
        } finally {
            SupportedCurrencies.setCustomCurrencies(emptyList())
        }
    }

    @Test
    fun manualRatesAndAutoConversion_workAcrossLockedLedgersAndCustomCurrencies() {
        try {
            SupportedCurrencies.setCustomCurrencies(
                listOf(
                    com.example.model.CurrencyInfo(
                        code = "BTC",
                        symbol = "₿",
                        nameTr = "Bitcoin",
                        nameEn = "Bitcoin",
                        defaultRateToTry = 3_500_000.0,
                        isCustom = true,
                        commoditySpace = "USER"
                    )
                )
            )
            // Anchor table in TRY: 1 USD = 35 TRY, 1 EUR = 38.5 TRY, 1 BTC = 3,500,000 TRY
            val rates = mapOf(
                "TRY" to 1.0,
                "USD" to 35.0,
                "EUR" to 38.5,
                "BTC" to 3_500_000.0
            )

            // Relative rates quoted against a USD-locked ledger
            assertEquals(1.0, CurrencyUtils.rateRelativeTo("USD", "USD", rates), 0.0001)
            assertEquals(1.10, CurrencyUtils.rateRelativeTo("EUR", "USD", rates), 0.0001)
            assertEquals(100_000.0, CurrencyUtils.rateRelativeTo("BTC", "USD", rates), 0.01)

            // Convert a manual rate entered relative to USD back to TRY-anchored table
            val eurToTry = CurrencyUtils.convertRelativeRateToTry(1.20, "USD", rates)
            assertEquals(42.0, eurToTry, 0.0001)

            // Input in USD ($100.00 = 10_000 cents) -> auto-converted & saved in TRY ledger (350_000 kuruş)
            val savedTryCents = CurrencyUtils.convertCents(10_000L, "USD", "TRY", rates)
            assertEquals(350_000L, savedTryCents)

            // Read back in View Currency = EUR -> 3500 TRY / 38.5 = 90.91 EUR (9_091 cents)
            val viewedEurCents = CurrencyUtils.convertCents(savedTryCents, "TRY", "EUR", rates)
            assertEquals(9_091L, viewedEurCents)

            // Read back in View Currency = BTC -> 3500 TRY / 3,500,000 = 0.001 BTC -> 0.10 cents -> rounds to 0 or 100000 TRY = 3 cents
            val largeTryCents = 3_500_000_00L // 3,500,000 TRY = 1.00 BTC
            assertEquals(100L, CurrencyUtils.convertCents(largeTryCents, "TRY", "BTC", rates))
        } finally {
            SupportedCurrencies.setCustomCurrencies(emptyList())
        }
    }

    @Test
    fun gnuCashExport_excludesUnusedCustomViewInputCurrenciesFromPricedb() {
        val tempDir = java.nio.file.Files.createTempDirectory("alvetak_custom_curr_export").toFile()
        try {
            SupportedCurrencies.setCustomCurrencies(
                listOf(
                    com.example.model.CurrencyInfo(
                        code = "CEYREK",
                        symbol = "Ç ",
                        nameTr = "Çeyrek Altın",
                        nameEn = "Quarter Gold",
                        defaultRateToTry = 5200.0,
                        isCustom = true,
                        commoditySpace = "USER"
                    )
                )
            )
            val accCash = com.example.data.local.AccountEntity(
                id = "a1000000000000000000000000000011",
                name = "Nakit",
                type = AccountType.ASSET,
                gnuCashType = "CASH",
                currency = "TRY"
            )
            val accExp = com.example.data.local.AccountEntity(
                id = "a1000000000000000000000000000012",
                name = "Market",
                type = AccountType.EXPENSE,
                gnuCashType = "EXPENSE",
                currency = "TRY"
            )
            val txn = com.example.data.local.TransactionEntity(
                id = "t1000000000000000000000000000011",
                title = "Kahve",
                timestamp = 1710000000000L,
                currencyCode = "TRY"
            )
            val splits = mapOf(
                txn.id to listOf(
                    com.example.data.local.SplitEntity("s11", txn.id, accExp.id, 15000L, SplitType.DEBIT, "TRY", valueCents = 15000L),
                    com.example.data.local.SplitEntity("s12", txn.id, accCash.id, 15000L, SplitType.CREDIT, "TRY", valueCents = 15000L)
                )
            )
            val histPrices = listOf(
                com.example.data.local.HistoricalRateEntity("2026-12-06", "USD", 35.0),
                com.example.data.local.HistoricalRateEntity("2026-12-06", "CEYREK", 5200.0)
            )
            val sw = java.io.StringWriter()
            com.example.data.repository.GnuCashRepository.writeExportToWriter(
                format = com.example.data.repository.ExportFormat.GNUCASH_XML,
                writer = sw,
                accountsList = listOf(accCash, accExp),
                accountsById = listOf(accCash, accExp).associateBy { it.id },
                transactions = listOf(txn),
                splitsByTxn = splits,
                historicalPrices = histPrices,
                bookId = "book_custom_test"
            )
            val xml = sw.toString()
            // ISO currency USD is preserved in pricedb; unused custom non-ISO CEYREK must NOT pollute GnuCash XML
            assertTrue("ISO 4217 price entry should remain in pricedb", xml.contains("<cmdty:id>USD</cmdty:id>"))
            assertFalse("Unused custom currency CEYREK must not pollute GnuCash pricedb", xml.contains("<cmdty:id>CEYREK</cmdty:id>"))

            val xmlFile = java.io.File(tempDir, "clean_export.xml").apply { writeText(xml) }
            val verified = com.example.data.backup.LedgerBackupManager.verifyExportFile(
                file = xmlFile,
                format = com.example.data.repository.ExportFormat.GNUCASH_XML,
                requireAtLeastOneAccount = true
            )
            assertEquals(2, verified.verifiedAccounts)
            assertEquals(1, verified.verifiedTransactions)
        } finally {
            SupportedCurrencies.setCustomCurrencies(emptyList())
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun ledgerBook_detectStorageKindIdentifiesLocalDriveNetworkMountsAndCloud() {
        assertEquals(
            com.example.data.local.LinkedStorageKind.LOCAL_DEVICE,
            com.example.data.local.LedgerBook.detectStorageKind(
                "content://com.android.externalstorage.documents/document/primary%3ADocuments%2Fmybook.gnucash"
            )
        )
        assertEquals(
            com.example.data.local.LinkedStorageKind.LOCAL_DEVICE,
            com.example.data.local.LedgerBook.detectStorageKind(
                "content://com.android.providers.downloads.documents/document/123"
            )
        )
        assertEquals(
            com.example.data.local.LinkedStorageKind.GOOGLE_DRIVE,
            com.example.data.local.LedgerBook.detectStorageKind(
                "content://com.google.android.apps.docs.storage/document/acc%3D1%3Bdoc%3Dencoded"
            )
        )
        assertEquals(
            com.example.data.local.LinkedStorageKind.NETWORK_MOUNT,
            com.example.data.local.LedgerBook.detectStorageKind(
                "content://com.cxinventor.file.explorer.documents/document/smb%3A%2F%2F192.168.1.10%2Fshare%2Fledger.gnucash"
            )
        )
        assertEquals(
            com.example.data.local.LinkedStorageKind.NETWORK_MOUNT,
            com.example.data.local.LedgerBook.detectStorageKind(
                "content://org.roundsync.webdav.documents/document/finances.gnucash"
            )
        )
        assertEquals(
            com.example.data.local.LinkedStorageKind.CLOUD_PROVIDER,
            com.example.data.local.LedgerBook.detectStorageKind(
                "content://org.nextcloud.documents/document/user%2Fledger.gnucash"
            )
        )
        assertEquals(
            com.example.data.local.LinkedStorageKind.UNKNOWN,
            com.example.data.local.LedgerBook.detectStorageKind(null)
        )
    }

    @Test
    fun ledgerBook_defaultsToAutoSyncEnabledAndTracksStorageKind() {
        val book = com.example.data.local.LedgerBook(
            id = "b_cx",
            name = "NAS Ledger",
            dbName = "alvetak_book_b_cx.db",
            linkedFileUri = "content://com.cxinventor.file.explorer.documents/document/smb%2Fnas%2Fmain.gnucash",
            linkedFileName = "main.gnucash"
        )
        assertTrue(book.isLinkedToFile)
        assertTrue(book.autoSyncEnabled)
        assertFalse(book.hasUnsyncedChanges)
        assertEquals(com.example.data.local.LinkedStorageKind.NETWORK_MOUNT, book.storageKind)
        assertFalse(book.isGoogleDriveFile)

        val dirty = book.copy(hasUnsyncedChanges = true)
        assertTrue(dirty.hasUnsyncedChanges)
        assertTrue(dirty.autoSyncEnabled)
    }

    @Test
    fun ledgerThreeWayMerger_mergesDisjointEditsAndPreservesLocalTombstoneDeletes() {
        val accCash = com.example.data.local.AccountEntity(id = "acc_cash", name = "Nakit", type = AccountType.ASSET, currency = "TRY")
        val accExp = com.example.data.local.AccountEntity(id = "acc_exp", name = "Market", type = AccountType.EXPENSE, currency = "TRY")

        fun mkTxn(id: String, title: String, amountCents: Long, ts: Long): Pair<com.example.data.local.TransactionEntity, List<com.example.data.local.SplitEntity>> {
            val txn = com.example.data.local.TransactionEntity(id = id, title = title, timestamp = ts, currencyCode = "TRY")
            val splits = listOf(
                com.example.data.local.SplitEntity("s_${id}_d", id, "acc_exp", amountCents, SplitType.DEBIT, "TRY", valueCents = amountCents),
                com.example.data.local.SplitEntity("s_${id}_c", id, "acc_cash", amountCents, SplitType.CREDIT, "TRY", valueCents = amountCents)
            )
            return txn to splits
        }

        val (tSharedBase, sSharedBase) = mkTxn("t_shared", "Migros", 10_000L, 1_000L)
        val (tSharedRemote, sSharedRemote) = mkTxn("t_shared", "Migros (Desktop Edit)", 12_500L, 1_000L)
        val (tDelLocal, sDelLocal) = mkTxn("t_del_local", "Wrong Entry", 5_000L, 2_000L)
        val (tDelRemote, sDelRemote) = mkTxn("t_del_remote", "Cancelled Desktop", 7_000L, 3_000L)
        val (tLocalNew, sLocalNew) = mkTxn("t_local_new", "Kahve", 15_000L, 4_000L)
        val (tRemoteNew, sRemoteNew) = mkTxn("t_remote_new", "Elektrik", 80_000L, 5_000L)

        val base = com.example.data.git.LedgerStateSnapshot(
            accounts = listOf(accCash, accExp),
            transactions = listOf(tSharedBase, tDelLocal, tDelRemote),
            splits = sSharedBase + sDelLocal + sDelRemote
        )
        // Local deleted t_del_local and added t_local_new; left t_shared and t_del_remote untouched
        val local = com.example.data.git.LedgerStateSnapshot(
            accounts = listOf(accCash, accExp),
            transactions = listOf(tSharedBase, tDelRemote, tLocalNew),
            splits = sSharedBase + sDelRemote + sLocalNew
        )
        // Remote edited t_shared, deleted t_del_remote, added t_remote_new, still has t_del_local
        val remote = com.example.data.git.LedgerStateSnapshot(
            accounts = listOf(accCash, accExp),
            transactions = listOf(tSharedRemote, tDelLocal, tRemoteNew),
            splits = sSharedRemote + sDelLocal + sRemoteNew
        )

        val deleteCommit = com.example.data.git.LedgerCommit(
            hash = "abc1234",
            parentHash = "",
            timestampMs = 4_500L,
            origin = com.example.data.git.CommitOrigin.LOCAL_EDIT,
            message = "Delete Wrong Entry",
            ops = listOf(
                com.example.data.git.LedgerDiffOp(
                    entityKind = com.example.data.git.DiffEntityKind.TRANSACTION,
                    entityId = "t_del_local",
                    opKind = com.example.data.git.DiffOpKind.DELETE,
                    summaryLabel = "Wrong Entry",
                    beforeTxn = com.example.data.git.TransactionSnapshot(tDelLocal, sDelLocal)
                )
            )
        )

        val result = com.example.data.git.LedgerThreeWayMerger.merge(
            base = base,
            local = local,
            remote = remote,
            localUnpushedCommits = listOf(deleteCommit),
            conflictStrategy = com.example.data.git.MergeConflictStrategy.KEEP_LOCAL
        )

        assertFalse("Disjoint edits + tombstones should produce zero conflicts", result.hasConflicts)
        val mergedIds = result.mergedTransactions.map { it.id }.toSet()
        assertTrue(mergedIds.contains("t_local_new"))
        assertTrue(mergedIds.contains("t_remote_new"))
        assertTrue(mergedIds.contains("t_shared"))
        assertFalse("Locally deleted transaction must NOT resurrect", mergedIds.contains("t_del_local"))
        assertFalse("Remotely deleted transaction must be removed", mergedIds.contains("t_del_remote"))

        val mergedShared = result.mergedTransactions.first { it.id == "t_shared" }
        assertEquals("Migros (Desktop Edit)", mergedShared.title)
        assertEquals(1, result.remoteAddedCount)
        assertEquals(1, result.remoteUpdatedCount)
        assertEquals(1, result.remoteDeletedCount)
        assertEquals(1, result.localKeptCount)
        assertEquals(1, result.localDeletesPreservedCount)
    }

    @Test
    fun ledgerThreeWayMerger_detectsSameGuidConflictAndAppliesStrategy() {
        val accCash = com.example.data.local.AccountEntity(id = "acc_cash", name = "Nakit", type = AccountType.ASSET, currency = "TRY")
        val accExp = com.example.data.local.AccountEntity(id = "acc_exp", name = "Yemek", type = AccountType.EXPENSE, currency = "TRY")

        fun mkSnap(title: String, amount: Long): com.example.data.git.LedgerStateSnapshot {
            val txn = com.example.data.local.TransactionEntity(id = "t_collide", title = title, timestamp = 1_000L, currencyCode = "TRY")
            val splits = listOf(
                com.example.data.local.SplitEntity("sd", "t_collide", "acc_exp", amount, SplitType.DEBIT, "TRY", valueCents = amount),
                com.example.data.local.SplitEntity("sc", "t_collide", "acc_cash", amount, SplitType.CREDIT, "TRY", valueCents = amount)
            )
            return com.example.data.git.LedgerStateSnapshot(listOf(accCash, accExp), listOf(txn), splits)
        }

        val base = mkSnap("Öğle Yemeği", 10_000L)
        val local = mkSnap("Öğle Yemeği (Tel)", 12_000L)
        val remote = mkSnap("Öğle Yemeği (PC)", 15_000L)

        val keepLocal = com.example.data.git.LedgerThreeWayMerger.merge(
            base = base,
            local = local,
            remote = remote,
            conflictStrategy = com.example.data.git.MergeConflictStrategy.KEEP_LOCAL
        )
        assertTrue(keepLocal.hasConflicts)
        assertEquals(1, keepLocal.conflicts.size)
        assertEquals(com.example.data.git.ConflictKind.BOTH_MODIFIED, keepLocal.conflicts.first().conflictKind)
        assertEquals("Öğle Yemeği (Tel)", keepLocal.mergedTransactions.first().title)
        assertEquals(12_000L, keepLocal.mergedSplits.first { it.type == SplitType.DEBIT }.amountCents)

        val keepRemote = com.example.data.git.LedgerThreeWayMerger.merge(
            base = base,
            local = local,
            remote = remote,
            conflictStrategy = com.example.data.git.MergeConflictStrategy.KEEP_REMOTE
        )
        assertTrue(keepRemote.hasConflicts)
        assertEquals("Öğle Yemeği (PC)", keepRemote.mergedTransactions.first().title)
        assertEquals(15_000L, keepRemote.mergedSplits.first { it.type == SplitType.DEBIT }.amountCents)
    }

    @Test
    fun ledgerGitStore_appendsHashChainedCommitsTracksSyncAndBuildsRevertOps() {
        val tempDir = java.nio.file.Files.createTempDirectory("alvetak_git_test").toFile()
        try {
            val store = com.example.data.git.LedgerGitStore(tempDir)
            val bookId = "book_git_1"
            val accCash = com.example.data.local.AccountEntity(id = "a1", name = "Cüzdan", type = AccountType.ASSET, currency = "TRY")
            val accCashEdited = accCash.copy(name = "Ana Cüzdan")
            val txn = com.example.data.local.TransactionEntity(id = "t1", title = "Kahve", timestamp = 1_000L, currencyCode = "TRY")
            val splits = listOf(
                com.example.data.local.SplitEntity("s1", "t1", "a1", 8_500L, SplitType.CREDIT, "TRY", valueCents = 8_500L)
            )
            val txnSnap = com.example.data.git.TransactionSnapshot(txn, splits)

            val c1 = store.appendCommit(
                bookId = bookId,
                origin = com.example.data.git.CommitOrigin.LOCAL_EDIT,
                message = "Yeni hesap: Cüzdan",
                ops = listOf(
                    com.example.data.git.LedgerDiffOp(
                        entityKind = com.example.data.git.DiffEntityKind.ACCOUNT,
                        entityId = "a1",
                        opKind = com.example.data.git.DiffOpKind.ADD,
                        summaryLabel = "Cüzdan",
                        afterAccount = accCash
                    )
                ),
                timestampMs = 1_000L
            )

            // Sync base at c1
            store.recordSyncBase(
                bookId = bookId,
                state = com.example.data.git.LedgerStateSnapshot(listOf(accCash), emptyList(), emptyList()),
                fileSha256 = "sha_v1"
            )
            assertEquals(0, store.loadUnpushedCommits(bookId).size)
            assertEquals(1, store.loadBaseState(bookId)?.accounts?.size)

            // Make two more local commits after sync
            val c2 = store.appendCommit(
                bookId = bookId,
                origin = com.example.data.git.CommitOrigin.LOCAL_EDIT,
                message = "Hesap güncellendi: Ana Cüzdan",
                ops = listOf(
                    com.example.data.git.LedgerDiffOp(
                        entityKind = com.example.data.git.DiffEntityKind.ACCOUNT,
                        entityId = "a1",
                        opKind = com.example.data.git.DiffOpKind.UPDATE,
                        summaryLabel = "Ana Cüzdan",
                        beforeAccount = accCash,
                        afterAccount = accCashEdited
                    )
                ),
                timestampMs = 2_000L
            )
            val c3 = store.appendCommit(
                bookId = bookId,
                origin = com.example.data.git.CommitOrigin.LOCAL_EDIT,
                message = "Yeni işlem: Kahve",
                ops = listOf(
                    com.example.data.git.LedgerDiffOp(
                        entityKind = com.example.data.git.DiffEntityKind.TRANSACTION,
                        entityId = "t1",
                        opKind = com.example.data.git.DiffOpKind.ADD,
                        summaryLabel = "Kahve",
                        afterTxn = txnSnap
                    )
                ),
                timestampMs = 3_000L
            )

            assertEquals(c1.hash, c2.parentHash)
            assertEquals(c2.hash, c3.parentHash)
            assertTrue("Hash chain must validate cleanly", store.verifyChain(bookId))

            val stats = store.getStats(bookId)
            assertEquals(3, stats.commitCount)
            assertEquals(2, stats.aheadCommitCount)
            assertEquals(c3.shortHash, stats.headHashShort)
            assertTrue(stats.chainValid)
            assertTrue(stats.journalSizeBytes > 0L)

            val unpushed = store.loadUnpushedCommits(bookId)
            assertEquals(listOf(c2.hash, c3.hash), unpushed.map { it.hash })

            // Verify revert ops invert ADD -> DELETE and UPDATE -> swapped before/after
            val revertAdd = store.buildRevertOps(c3)
            assertEquals(1, revertAdd.size)
            assertEquals(com.example.data.git.DiffOpKind.DELETE, revertAdd.first().opKind)
            assertEquals("t1", revertAdd.first().entityId)

            val revertUpdate = store.buildRevertOps(c2)
            assertEquals(1, revertUpdate.size)
            assertEquals(com.example.data.git.DiffOpKind.UPDATE, revertUpdate.first().opKind)
            assertEquals("Cüzdan", revertUpdate.first().afterAccount?.name)
            assertEquals("Ana Cüzdan", revertUpdate.first().beforeAccount?.name)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun ledgerThreeWayMerger_supportsPerEntityConflictChoices() {
        val accCash = com.example.data.local.AccountEntity(id = "acc_cash", name = "Nakit", type = AccountType.ASSET, currency = "TRY")
        val accExp = com.example.data.local.AccountEntity(id = "acc_exp", name = "Yemek", type = AccountType.EXPENSE, currency = "TRY")

        fun mkTxn(id: String, title: String, amount: Long): Pair<com.example.data.local.TransactionEntity, List<com.example.data.local.SplitEntity>> {
            val t = com.example.data.local.TransactionEntity(id = id, title = title, timestamp = 1_000L, currencyCode = "TRY")
            val s = listOf(
                com.example.data.local.SplitEntity("${id}_d", id, "acc_exp", amount, SplitType.DEBIT, "TRY", valueCents = amount),
                com.example.data.local.SplitEntity("${id}_c", id, "acc_cash", amount, SplitType.CREDIT, "TRY", valueCents = amount)
            )
            return t to s
        }

        val (b1, bs1) = mkTxn("t_1", "Kahve", 5_000L)
        val (b2, bs2) = mkTxn("t_2", "Market", 20_000L)
        val base = com.example.data.git.LedgerStateSnapshot(listOf(accCash, accExp), listOf(b1, b2), bs1 + bs2)

        val (l1, ls1) = mkTxn("t_1", "Kahve (Tel)", 6_000L)
        val (l2, ls2) = mkTxn("t_2", "Market (Tel)", 22_000L)
        val local = com.example.data.git.LedgerStateSnapshot(listOf(accCash, accExp), listOf(l1, l2), ls1 + ls2)

        val (r1, rs1) = mkTxn("t_1", "Kahve (PC)", 7_000L)
        val (r2, rs2) = mkTxn("t_2", "Market (PC)", 25_000L)
        val remote = com.example.data.git.LedgerStateSnapshot(listOf(accCash, accExp), listOf(r1, r2), rs1 + rs2)

        val merged = com.example.data.git.LedgerThreeWayMerger.merge(
            base = base,
            local = local,
            remote = remote,
            conflictStrategy = com.example.data.git.MergeConflictStrategy.KEEP_LOCAL,
            perEntityStrategies = mapOf(
                "t_1" to com.example.data.git.MergeConflictStrategy.KEEP_LOCAL,
                "t_2" to com.example.data.git.MergeConflictStrategy.KEEP_REMOTE
            )
        )

        assertTrue(merged.hasConflicts)
        assertEquals(2, merged.conflicts.size)
        val tx1 = merged.mergedTransactions.first { it.id == "t_1" }
        val tx2 = merged.mergedTransactions.first { it.id == "t_2" }
        assertEquals("Kahve (Tel)", tx1.title)
        assertEquals("Market (PC)", tx2.title)
        assertEquals(6_000L, merged.mergedSplits.first { it.transactionId == "t_1" && it.type == SplitType.DEBIT }.amountCents)
        assertEquals(25_000L, merged.mergedSplits.first { it.transactionId == "t_2" && it.type == SplitType.DEBIT }.amountCents)
    }

    @Test
    fun ledgerGitStore_inMemoryCacheRemainsConsistentWithDisk() {
        val tempDir = java.nio.file.Files.createTempDirectory("alvetak_git_cache_test").toFile()
        try {
            val store = com.example.data.git.LedgerGitStore(tempDir)
            val bookId = "book_cache_1"
            val acc = com.example.data.local.AccountEntity(id = "a1", name = "Banka", type = AccountType.ASSET, currency = "TRY")
            repeat(5) { idx ->
                store.appendCommit(
                    bookId = bookId,
                    origin = com.example.data.git.CommitOrigin.LOCAL_EDIT,
                    message = "Commit $idx",
                    ops = listOf(
                        com.example.data.git.LedgerDiffOp(
                            entityKind = com.example.data.git.DiffEntityKind.ACCOUNT,
                            entityId = "a1",
                            opKind = com.example.data.git.DiffOpKind.UPDATE,
                            summaryLabel = "Banka $idx",
                            beforeAccount = acc,
                            afterAccount = acc.copy(name = "Banka $idx")
                        )
                    ),
                    timestampMs = 10_000L + idx
                )
            }
            val cachedCommits = store.loadCommits(bookId)
            assertEquals(5, cachedCommits.size)
            assertTrue(store.verifyChain(bookId))
            assertEquals(5, store.getStats(bookId).commitCount)

            val coldStore = com.example.data.git.LedgerGitStore(tempDir)
            val diskCommits = coldStore.loadCommits(bookId)
            assertEquals(cachedCommits.map { it.hash }, diskCommits.map { it.hash })
            assertTrue(coldStore.verifyChain(bookId))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun appThemeModeAndPrivacyMask_behaveDeterministically() {
        assertEquals(com.example.ui.viewmodel.AppThemeMode.SYSTEM, com.example.ui.viewmodel.AppThemeMode.fromCode("system"))
        assertEquals(com.example.ui.viewmodel.AppThemeMode.DARK, com.example.ui.viewmodel.AppThemeMode.fromCode("dark"))
        assertEquals(com.example.ui.viewmodel.AppThemeMode.LIGHT, com.example.ui.viewmodel.AppThemeMode.fromCode("light"))
        assertEquals(com.example.ui.viewmodel.AppThemeMode.DARK, com.example.ui.viewmodel.AppThemeMode.fromCode("unknown"))
        assertEquals("••••", "₺12.450,00".maskIfPrivate(true))
        assertEquals("₺12.450,00", "₺12.450,00".maskIfPrivate(false))
    }

    @Test
    fun smartParser_multiArrowChainsAndMidStreamSourceSwitching() {
        val accounts = listOf(
            Account(id = "a_bank", name = "#Banka", type = AccountType.ASSET, currency = "TRY"),
            Account(id = "a_cash", name = "Cüzdan Nakit", type = AccountType.ASSET, parentId = "a_bank", currency = "TRY"),
            Account(id = "a_ziraat", name = "Ziraat Bankası Kart", type = AccountType.LIABILITY, currency = "TRY"),
            Account(id = "a_other", name = "Diğer Gider", type = AccountType.EXPENSE, currency = "TRY"),
            Account(id = "a_elec", name = "Elektrik", type = AccountType.EXPENSE, currency = "TRY"),
            Account(id = "a_clothes", name = "Giysi", type = AccountType.EXPENSE, currency = "TRY"),
            Account(id = "a_shoes", name = "Ayakkabı", type = AccountType.EXPENSE, currency = "TRY")
        )

        // 1. Multi-arrow chain switching source mid-line + inheriting new source for trailing leg
        val chainRes = SmartLedgerParser.parse(
            memoId = "m_chain_1",
            text = """@"#Banka" -> Diğer Gider 850 + Cüzdan Nakit 550 + Elektrik 440 + @"Ziraat Bankası Kart" -> Giysi 8400 + Ayakkabı 1200""",
            accounts = accounts,
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH
        )
        assertTrue(chainRes.isSuccess)
        assertEquals(5, chainRes.proposals.size)
        assertEquals(
            listOf("a_bank", "a_bank", "a_bank", "a_ziraat", "a_ziraat"),
            chainRes.proposals.map { it.fromAccountId }
        )
        assertEquals(
            listOf("a_other", "a_cash", "a_elec", "a_clothes", "a_shoes"),
            chainRes.proposals.map { it.toAccountId }
        )
        assertEquals(
            listOf(85_000L, 55_000L, 44_000L, 840_000L, 120_000L),
            chainRes.proposals.map { it.amountCents }
        )

        // 2. Mid-stream `@source` switch without repeating `->`
        val midSwitch = SmartLedgerParser.parse(
            memoId = "m_chain_2",
            text = """@"#Banka" -> Elektrik 440 + @"Ziraat Bankası Kart" Giysi 8400""",
            accounts = accounts,
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH
        )
        assertTrue(midSwitch.isSuccess)
        assertEquals(2, midSwitch.proposals.size)
        assertEquals(listOf("a_bank", "a_ziraat"), midSwitch.proposals.map { it.fromAccountId })
        assertEquals(listOf("a_elec", "a_clothes"), midSwitch.proposals.map { it.toAccountId })

        // 3. Unrelated leading leg followed by `@source -> target`
        val leadingPlusArrow = SmartLedgerParser.parse(
            memoId = "m_chain_3",
            text = """Elektrik 440 + @"Ziraat Bankası Kart" -> Giysi 8400""",
            accounts = accounts,
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH
        )
        assertTrue(leadingPlusArrow.isSuccess)
        assertEquals(2, leadingPlusArrow.proposals.size)
        assertEquals("a_elec", leadingPlusArrow.proposals[0].toAccountId)
        assertEquals(44_000L, leadingPlusArrow.proposals[0].amountCents)
        assertEquals("a_ziraat", leadingPlusArrow.proposals[1].fromAccountId)
        assertEquals("a_clothes", leadingPlusArrow.proposals[1].toAccountId)
        assertEquals(840_000L, leadingPlusArrow.proposals[1].amountCents)

        // 4. Incomplete `#Banka >` path never leaks raw `>` or `#` syntax into title
        val cleanTitleRes = SmartLedgerParser.parse(
            memoId = "m_chain_4",
            text = """@"#Banka" -> Diğer Gider 850 + #Banka > 550""",
            accounts = accounts,
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH
        )
        assertTrue(cleanTitleRes.isSuccess)
        assertEquals(2, cleanTitleRes.proposals.size)
        assertFalse(cleanTitleRes.proposals[1].title.contains('>'))
        assertFalse(cleanTitleRes.proposals[1].title.contains("->"))

        // 5. Classic N -> 1 and 1 -> N `?` remainders remain intact
        val nToOne = SmartLedgerParser.parse(
            memoId = "m_chain_5",
            text = """3000 nakit + ? ziraat -> 5000 giysi""",
            accounts = accounts,
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH
        )
        assertTrue(nToOne.isSuccess)
        assertEquals(2, nToOne.proposals.size)
        assertEquals(listOf("a_cash", "a_ziraat"), nToOne.proposals.map { it.fromAccountId })
        assertEquals(listOf(300_000L, 200_000L), nToOne.proposals.map { it.amountCents })
        assertTrue(nToOne.proposals.all { it.toAccountId == "a_clothes" })
    }

    @Test
    fun smartParser_standardizedValTargetColonGrammarAndAutocomplete() {
        val accounts = listOf(
            Account(id = "a_bank", name = "Banka", type = AccountType.ASSET, currency = "TRY"),
            Account(id = "a_card", name = "Kredi Kartı", type = AccountType.LIABILITY, currency = "TRY"),
            Account(id = "a_elec", name = "Elektrik", type = AccountType.EXPENSE, currency = "TRY"),
            Account(id = "a_water", name = "Su", type = AccountType.EXPENSE, currency = "TRY"),
            Account(id = "a_market", name = "Market", type = AccountType.EXPENSE, currency = "TRY"),
            Account(id = "a_clothes", name = "Giysi", type = AccountType.EXPENSE, currency = "TRY")
        )

        // 1. Standardized `val @source -> val #target + ? #target : @source2 -> val #target + val #target`
        val multiSource = SmartLedgerParser.parse(
            memoId = "m_std_1",
            text = """2000 @Banka -> 850 #Elektrik + ? #Su : @"Kredi Kartı" -> 450 #Market + 1200 #Giysi""",
            accounts = accounts,
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH
        )
        assertTrue(multiSource.isSuccess)
        assertEquals(4, multiSource.proposals.size)
        assertEquals(listOf("a_bank", "a_bank", "a_card", "a_card"), multiSource.proposals.map { it.fromAccountId })
        assertEquals(listOf("a_elec", "a_water", "a_market", "a_clothes"), multiSource.proposals.map { it.toAccountId })
        assertEquals(listOf(85_000L, 115_000L, 45_000L, 120_000L), multiSource.proposals.map { it.amountCents })

        // 2. Live Budget Remainder before `?` is entered (positive remaining + over-budget)
        val partialBudget = SmartLedgerParser.parse(
            memoId = "m_std_2",
            text = "2000 @Banka -> 850 #Elektrik",
            accounts = accounts,
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH
        )
        assertTrue(partialBudget.isSuccess)
        assertNotNull(partialBudget.budgetRemainder)
        assertEquals(200_000L, partialBudget.budgetRemainder!!.budgetCents)
        assertEquals(85_000L, partialBudget.budgetRemainder!!.allocatedCents)
        assertEquals(115_000L, partialBudget.budgetRemainder!!.remainingCents)

        val overBudget = SmartLedgerParser.parse(
            memoId = "m_std_3",
            text = "1000 @Banka -> 850 #Elektrik + 400 #Su",
            accounts = accounts,
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH
        )
        assertTrue(overBudget.isSuccess)
        assertNotNull(overBudget.budgetRemainder)
        assertEquals(-25_000L, overBudget.budgetRemainder!!.remainingCents)

        // 3. Per-leg `/ description` inside `+` splits
        val perLegDesc = SmartLedgerParser.parse(
            memoId = "m_std_4",
            text = "@Banka -> 850 #Elektrik / Kasım faturası + 450 #Market / Migros // ev giderleri",
            accounts = accounts,
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH
        )
        assertTrue(perLegDesc.isSuccess)
        assertEquals(2, perLegDesc.proposals.size)
        assertEquals("Kasım faturası", perLegDesc.proposals[0].title)
        assertEquals("Migros", perLegDesc.proposals[1].title)
        assertEquals("ev giderleri", perLegDesc.proposals[0].note)
        assertEquals("ev giderleri", perLegDesc.proposals[1].note)

        // 4. Autocomplete rhythm: after `@Banka ` -> leftmost is `-> Akış`; after `2000 @Banka -> 850 ` -> `#target`; after `:` -> `@source`
        val afterSource = SmartAutocompleteEngine.suggestWithContext(
            text = "2000 @Banka ",
            cursorPos = 12,
            accounts = accounts,
            language = AppLanguage.TURKISH
        )
        assertEquals("guide_arrow", afterSource.suggestions.first().id)
        assertEquals("-> ", afterSource.suggestions.first().insertText)

        val afterAmount = SmartAutocompleteEngine.suggestWithContext(
            text = "2000 @Banka -> 850 ",
            cursorPos = 19,
            accounts = accounts,
            language = AppLanguage.TURKISH
        )
        assertTrue(afterAmount.suggestions.first().insertText.startsWith("#"))

        val afterColon = SmartAutocompleteEngine.suggestWithContext(
            text = "2000 @Banka -> 850 #Elektrik : ",
            cursorPos = 31,
            accounts = accounts,
            language = AppLanguage.TURKISH
        )
        assertTrue(afterColon.suggestions.isNotEmpty())
        assertEquals(SuggestionKind.SOURCE_ACCOUNT, afterColon.suggestions.first().kind)
        assertTrue(afterColon.suggestions.first().insertText.startsWith("@"))

        // 5. Keyboard Advisor: typing `-> ` switches to CALCULATOR; picking `+ ? ` or `: ` switches to TEXT
        val typedArrowSpace = com.example.ai.SmartKeyboardAdvisor.recommendMode(
            newText = "2000 @Banka -> ",
            newCursorPos = 15,
            currentMode = com.example.ai.SmartKeyboardMode.TEXT,
            trigger = com.example.ai.SmartInputTrigger.TYPED_TEXT,
            previousText = "2000 @Banka ->",
            previousCursorPos = 14
        )
        assertEquals(com.example.ai.SmartKeyboardMode.CALCULATOR, typedArrowSpace)

        val pickedRemainder = com.example.ai.SmartKeyboardAdvisor.recommendMode(
            newText = "2000 @Banka -> 850 #Elektrik + ? ",
            newCursorPos = 33,
            currentMode = com.example.ai.SmartKeyboardMode.CALCULATOR,
            trigger = com.example.ai.SmartInputTrigger.PICKED_SUGGESTION,
            suggestionKind = SuggestionKind.ACTION_HINT,
            insertedText = "+ ? "
        )
        assertEquals(com.example.ai.SmartKeyboardMode.TEXT, pickedRemainder)

        val pickedColon = com.example.ai.SmartKeyboardAdvisor.recommendMode(
            newText = "2000 @Banka -> 850 #Elektrik : ",
            newCursorPos = 31,
            currentMode = com.example.ai.SmartKeyboardMode.CALCULATOR,
            trigger = com.example.ai.SmartInputTrigger.PICKED_SUGGESTION,
            suggestionKind = SuggestionKind.ACTION_HINT,
            insertedText = ": "
        )
        assertEquals(com.example.ai.SmartKeyboardMode.TEXT, pickedColon)
    }

    @Test
    fun smartLedgerParser_parsesAmountsBeforeQuotedAndUnquotedNestedPaths() {
        val cashAlt = Account(id = "a_cash_alt", name = "Nakit (ALT)", type = AccountType.ASSET, currency = "ALT")
        val foodParent = Account(id = "p_food", name = "Yeme ve İçme", type = AccountType.EXPENSE, currency = "ALT", isPlaceholder = true)
        val restaurant = Account(id = "a_rest", name = "Restoran ve Kahve", type = AccountType.EXPENSE, currency = "ALT", parentId = "p_food")
        val market = Account(id = "a_mkt", name = "Market Alışverişi", type = AccountType.EXPENSE, currency = "ALT", parentId = "p_food")
        val invParent = Account(id = "p_inv", name = "110 Mal", type = AccountType.ASSET, currency = "ALT", isPlaceholder = true)
        val ring = Account(id = "a_ring", name = "Yüzük", type = AccountType.ASSET, currency = "ALT", parentId = "p_inv")
        val accounts = listOf(cashAlt, foodParent, restaurant, market, invParent, ring)

        // Exact screenshot case 1: quoted nested path without #
        val res1 = SmartLedgerParser.parse(
            memoId = "m_qpath_1",
            text = "@\"Nakit (ALT)\" -> 850 \"Yeme ve İçme>Restoran ve Kahve\"",
            accounts = accounts,
            defaultCurrency = "ALT",
            language = AppLanguage.TURKISH
        )
        assertTrue(res1.isSuccess)
        assertEquals(1, res1.proposals.size)
        assertEquals("a_cash_alt", res1.proposals[0].fromAccountId)
        assertEquals("a_rest", res1.proposals[0].toAccountId)
        assertEquals(85_000L, res1.proposals[0].amountCents)

        // Exact screenshot case 2: quoted nested path without #
        val res2 = SmartLedgerParser.parse(
            memoId = "m_qpath_2",
            text = "@\"Nakit (ALT)\" -> 520 \"Yeme ve İçme>Market Alışverişi\"",
            accounts = accounts,
            defaultCurrency = "ALT",
            language = AppLanguage.TURKISH
        )
        assertTrue(res2.isSuccess)
        assertEquals(1, res2.proposals.size)
        assertEquals("a_cash_alt", res2.proposals[0].fromAccountId)
        assertEquals("a_mkt", res2.proposals[0].toAccountId)
        assertEquals(52_000L, res2.proposals[0].amountCents)

        // Multi-leg split with # quoted nested paths and unquoted nested paths
        val res3 = SmartLedgerParser.parse(
            memoId = "m_qpath_3",
            text = "@\"Nakit (ALT)\" -> 850 #\"Yeme ve İçme>Restoran ve Kahve\" + 520 Yeme>Market",
            accounts = accounts,
            defaultCurrency = "ALT",
            language = AppLanguage.TURKISH
        )
        assertTrue(res3.isSuccess)
        assertEquals(2, res3.proposals.size)
        assertEquals(listOf("a_rest", "a_mkt"), res3.proposals.map { it.toAccountId })
        assertEquals(listOf(85_000L, 52_000L), res3.proposals.map { it.amountCents })

        // Numeric account-code prefix (`110 mal>yüzük 700`) must still ignore 110 and use 700
        val res4 = SmartLedgerParser.parse(
            memoId = "m_qpath_4",
            text = "@\"Nakit (ALT)\" -> 110 mal>yüzük 700",
            accounts = accounts,
            defaultCurrency = "ALT",
            language = AppLanguage.TURKISH
        )
        assertTrue(res4.isSuccess)
        assertEquals(1, res4.proposals.size)
        assertEquals("a_ring", res4.proposals[0].toAccountId)
        assertEquals(70_000L, res4.proposals[0].amountCents)
    }

    @Test
    fun pinSecurityHelper_saltsAndVerifiesWithoutPlaintext() {
        val hash1 = com.example.security.PinSecurityHelper.hashPin("4829")
        val hash2 = com.example.security.PinSecurityHelper.hashPin("4829")
        assertTrue(hash1.startsWith("pbkdf2_sha256\$"))
        assertFalse(hash1.contains("4829"))
        assertNotEquals("Each hash must use a unique random salt", hash1, hash2)
        assertTrue(com.example.security.PinSecurityHelper.verifyPin("4829", hash1))
        assertTrue(com.example.security.PinSecurityHelper.verifyPin("4829", hash2))
        assertFalse(com.example.security.PinSecurityHelper.verifyPin("4828", hash1))
        assertFalse(com.example.security.PinSecurityHelper.verifyPin("", hash1))
        assertFalse(com.example.security.PinSecurityHelper.verifyPin("4829", "plaintext_4829"))
        assertFalse(com.example.security.PinSecurityHelper.verifyPin("4829", null))
    }

    @Test
    fun recurrenceFrequency_nextRunDateFrom_usesTrueCalendarArithmetic() {
        // Jan 31, 2024 (leap year) + 1 month -> Feb 29, 2024
        val calLeap = java.util.Calendar.getInstance().apply {
            clear()
            set(2024, java.util.Calendar.JANUARY, 31, 9, 0, 0)
        }
        val nextLeapMonth = java.util.Calendar.getInstance().apply {
            timeInMillis = com.example.model.RecurrenceFrequency.MONTHLY.nextRunDateFrom(calLeap.timeInMillis)
        }
        assertEquals(2024, nextLeapMonth.get(java.util.Calendar.YEAR))
        assertEquals(java.util.Calendar.FEBRUARY, nextLeapMonth.get(java.util.Calendar.MONTH))
        assertEquals(29, nextLeapMonth.get(java.util.Calendar.DAY_OF_MONTH))

        // Jan 31, 2025 (non-leap year) + 1 month -> Feb 28, 2025
        val calNonLeap = java.util.Calendar.getInstance().apply {
            clear()
            set(2025, java.util.Calendar.JANUARY, 31, 9, 0, 0)
        }
        val nextNonLeapMonth = java.util.Calendar.getInstance().apply {
            timeInMillis = com.example.model.RecurrenceFrequency.MONTHLY.nextRunDateFrom(calNonLeap.timeInMillis)
        }
        assertEquals(2025, nextNonLeapMonth.get(java.util.Calendar.YEAR))
        assertEquals(java.util.Calendar.FEBRUARY, nextNonLeapMonth.get(java.util.Calendar.MONTH))
        assertEquals(28, nextNonLeapMonth.get(java.util.Calendar.DAY_OF_MONTH))

        // Feb 29, 2024 + 1 year -> Feb 28, 2025
        val calLeapDay = java.util.Calendar.getInstance().apply {
            clear()
            set(2024, java.util.Calendar.FEBRUARY, 29, 9, 0, 0)
        }
        val nextYear = java.util.Calendar.getInstance().apply {
            timeInMillis = com.example.model.RecurrenceFrequency.YEARLY.nextRunDateFrom(calLeapDay.timeInMillis)
        }
        assertEquals(2025, nextYear.get(java.util.Calendar.YEAR))
        assertEquals(java.util.Calendar.FEBRUARY, nextYear.get(java.util.Calendar.MONTH))
        assertEquals(28, nextYear.get(java.util.Calendar.DAY_OF_MONTH))
    }

    @Test
    fun gnuCashImporter_qifMultiSplit_balancesAgainstPrimaryAccount() {
        // Quicken-style multi-split bank expense (-50.00 split into -30.00 Food and -20.00 Transport)
        val quickenQif = """
            !Account
            NVadesiz Banka
            TBank
            ^
            !Type:Bank
            D2026-12-05
            PMigros & Ulaşım
            T-50.00
            SFood
            EMarket
            $-30.00
            STransport
            ETaksi
            $-20.00
            ^
        """.trimIndent()
        val parsed = com.example.data.importexport.GnuCashImporter.parseStream(
            quickenQif.byteInputStream(),
            "multi.qif",
            "TRY"
        )
        assertEquals(1, parsed.transactions.size)
        assertEquals(3, parsed.splits.size)
        val debits = parsed.splits.filter { it.type == SplitType.DEBIT }.sumOf { it.amountCents }
        val credits = parsed.splits.filter { it.type == SplitType.CREDIT }.sumOf { it.amountCents }
        assertEquals("Multi-split QIF must be strictly balanced", debits, credits)
        assertEquals(5_000L, debits)
        val bankAcc = parsed.accounts.first { it.name == "Vadesiz Banka" }
        val bankSplit = parsed.splits.first { it.accountId == bankAcc.id }
        assertEquals(SplitType.CREDIT, bankSplit.type)
        assertEquals(5_000L, bankSplit.amountCents)

        // Alvetak self-balanced QIF export round-trip must NOT duplicate a third split
        val selfBalancedQif = """
            !Type:Bank
            D2026-12-05
            PKahve
            T150.00
            SGider:Kafe
            $150.00
            SVarlık:Cüzdan
            $-150.00
            ^
        """.trimIndent()
        val parsedRoundTrip = com.example.data.importexport.GnuCashImporter.parseStream(
            selfBalancedQif.byteInputStream(),
            "alvetak.qif",
            "TRY"
        )
        assertEquals(1, parsedRoundTrip.transactions.size)
        assertEquals(2, parsedRoundTrip.splits.size)
        assertEquals(
            parsedRoundTrip.splits.filter { it.type == SplitType.DEBIT }.sumOf { it.amountCents },
            parsedRoundTrip.splits.filter { it.type == SplitType.CREDIT }.sumOf { it.amountCents }
        )
    }

    @Test
    fun gnuCashImporter_xmlPricedb_resolvesCrossCurrencyPairsToTry() {
        val xml = """
            <?xml version="1.0" encoding="utf-8" ?>
            <gnc-v2 xmlns:gnc="http://www.gnucash.org/XML/gnc"
                    xmlns:act="http://www.gnucash.org/XML/act"
                    xmlns:cmdty="http://www.gnucash.org/XML/cmdty"
                    xmlns:price="http://www.gnucash.org/XML/price"
                    xmlns:ts="http://www.gnucash.org/XML/ts">
              <gnc:book version="2.0.0">
                <gnc:pricedb version="1">
                  <price>
                    <price:commodity><cmdty:space>CURRENCY</cmdty:space><cmdty:id>USD</cmdty:id></price:commodity>
                    <price:currency><cmdty:space>CURRENCY</cmdty:space><cmdty:id>TRY</cmdty:id></price:currency>
                    <price:time><ts:date>2026-12-01 00:00:00 +0000</ts:date></price:time>
                    <price:value>3500/100</price:value>
                  </price>
                  <price>
                    <price:commodity><cmdty:space>CURRENCY</cmdty:space><cmdty:id>EUR</cmdty:id></price:commodity>
                    <price:currency><cmdty:space>CURRENCY</cmdty:space><cmdty:id>USD</cmdty:id></price:currency>
                    <price:time><ts:date>2026-12-01 00:00:00 +0000</ts:date></price:time>
                    <price:value>110/100</price:value>
                  </price>
                </gnc:pricedb>
                <gnc:account version="2.0.0">
                  <act:name>Bank</act:name>
                  <act:id type="guid">11111111111111111111111111111111</act:id>
                  <act:type>BANK</act:type>
                  <act:commodity><cmdty:space>CURRENCY</cmdty:space><cmdty:id>TRY</cmdty:id></act:commodity>
                </gnc:account>
              </gnc:book>
            </gnc-v2>
        """.trimIndent()
        val parsed = com.example.data.importexport.GnuCashImporter.parseStream(
            xml.byteInputStream(),
            "prices.gnucash",
            "TRY"
        )
        val usd = parsed.historicalRates.firstOrNull { it.currencyCode == "USD" && it.dateKey == "2026-12-01" }
        val eur = parsed.historicalRates.firstOrNull { it.currencyCode == "EUR" && it.dateKey == "2026-12-01" }
        assertNotNull(usd)
        assertNotNull("Cross-currency EUR/USD should triangulate via USD/TRY", eur)
        assertEquals(35.0, usd!!.rateToTry, 0.001)
        assertEquals(38.5, eur!!.rateToTry, 0.001)
    }

    @Test
    fun ledgerThreeWayMerger_dropsCorruptSingleSplitTransactions() {
        val accA = com.example.data.local.AccountEntity("a1", "Nakit", AccountType.ASSET, null, "TRY", null)
        val accB = com.example.data.local.AccountEntity("a2", "Market", AccountType.EXPENSE, null, "TRY", null)
        val validTxn = com.example.data.local.TransactionEntity("t_ok", "Valid", 1_000L, "", "", "TRY")
        val brokenTxn = com.example.data.local.TransactionEntity("t_bad", "Broken 1-split", 2_000L, "", "", "TRY")

        val base = com.example.data.git.LedgerStateSnapshot(
            accounts = listOf(accA, accB),
            transactions = emptyList(),
            splits = emptyList()
        )
        val local = base.copy(
            transactions = listOf(validTxn),
            splits = listOf(
                com.example.data.local.SplitEntity("s1", "t_ok", "a2", 1000L, SplitType.DEBIT, "TRY"),
                com.example.data.local.SplitEntity("s2", "t_ok", "a1", 1000L, SplitType.CREDIT, "TRY")
            )
        )
        val remote = base.copy(
            transactions = listOf(brokenTxn),
            splits = listOf(
                com.example.data.local.SplitEntity("s3", "t_bad", "a2", 500L, SplitType.DEBIT, "TRY")
            )
        )
        val merged = com.example.data.git.LedgerThreeWayMerger.merge(base, local, remote)
        assertEquals(listOf("t_ok"), merged.mergedTransactions.map { it.id })
        assertEquals(2, merged.mergedSplits.size)
    }

    @Test
    fun colonSourceBlockAfterDescriptionOrNote_triggersAutocompleteMathAndKeyboardAdvisor() {
        val accounts = listOf(
            Account(id = "cuzdan", name = "Cüzdan (Nakit TL)", type = AccountType.ASSET, currency = "TRY"),
            Account(id = "euro", name = "Euro Hesabı (EUR)", type = AccountType.ASSET, currency = "EUR"),
            Account(id = "banka", name = "Banka", type = AccountType.ASSET, currency = "TRY"),
            Account(id = "bakkal", name = "Bakkal", type = AccountType.EXPENSE, currency = "TRY")
        )

        // 1. Right after `/ hjbhj : ` -> must suggest source accounts (not suppressed by earlier `/`)
        val afterDescColon = """@"Cüzdan (Nakit TL)" -> 850 #"Euro Hesabı (EUR)" ^dün / hjbhj : """
        val sugAfterColon = SmartAutocompleteEngine.suggestWithContext(
            text = afterDescColon,
            cursorPos = afterDescColon.length,
            accounts = accounts
        )
        assertTrue(
            "Expected source suggestions right after '/ desc : '",
            sugAfterColon.suggestions.any { it.kind == SuggestionKind.SOURCE_ACCOUNT }
        )

        // 2. Exact user screenshot case: `... / hjbhj : @nakit -> b` -> must suggest target matching `b`
        val afterDescColonArrow = """@"Cüzdan (Nakit TL)" -> 850 #"Euro Hesabı (EUR)" ^dün / hjbhj : @nakit -> b"""
        val sugAfterArrow = SmartAutocompleteEngine.suggestWithContext(
            text = afterDescColonArrow,
            cursorPos = afterDescColonArrow.length,
            accounts = accounts
        )
        assertTrue(
            "Expected target suggestions for 'b' after '/ desc : @nakit -> b'",
            sugAfterArrow.suggestions.any { it.accountId == "bakkal" || it.accountId == "banka" }
        )

        // 3. Colon right after amount without space (`@banka -> 450:`) -> suggests sources with leading space
        val tightColon = "@banka -> 450:"
        val sugTightColon = SmartAutocompleteEngine.suggestWithContext(
            text = tightColon,
            cursorPos = tightColon.length,
            accounts = accounts
        )
        assertTrue(
            "Expected source suggestions after '@banka -> 450:'",
            sugTightColon.suggestions.isNotEmpty() && sugTightColon.suggestions.first().insertText.startsWith(" @")
        )

        // 4. SmartKeyboardAdvisor after `/ hjbhj : @nakit -> ` -> switches to CALCULATOR
        val afterDescArrow = """@"Cüzdan (Nakit TL)" -> 850 #"Euro Hesabı (EUR)" ^dün / hjbhj : @nakit -> """
        val mode = com.example.ai.SmartKeyboardAdvisor.recommendMode(
            newText = afterDescArrow,
            newCursorPos = afterDescArrow.length,
            currentMode = com.example.ai.SmartKeyboardMode.TEXT,
            trigger = com.example.ai.SmartInputTrigger.TYPED_TEXT
        )
        assertEquals(com.example.ai.SmartKeyboardMode.CALCULATOR, mode)

        // 5. Inline math after `// note : @nakit -> 3*150` -> evaluates to 450
        val afterNoteMath = """@banka -> 850 #bakkal // fiş : @nakit -> 3*150"""
        val activeMath = com.example.ai.InlineMathEvaluator.findActiveMathAtCursor(afterNoteMath, afterNoteMath.length)
        assertNotNull("Expected active inline math in second colon block after // note", activeMath)
        assertEquals("450", activeMath!!.formattedResult)

        // 6. Full two-block parse keeps block 1 description clean (`hjbhj`) without leaking block 2
        val fullTwoBlocks = """@"Cüzdan (Nakit TL)" -> 850 #"Euro Hesabı (EUR)" ^dün / hjbhj : @banka -> 200 #bakkal"""
        val parsed = SmartLedgerParser.parse("m_colon_desc", fullTwoBlocks, accounts)
        assertEquals(2, parsed.proposals.size)
        assertEquals("hjbhj", parsed.proposals[0].title)
        assertEquals("banka", parsed.proposals[1].fromAccountId)
        assertEquals("bakkal", parsed.proposals[1].toAccountId)
    }

    @Test
    fun smartEntry_blankDescriptionAndNoteByDefaultUnlessExplicit() {
        val accounts = listOf(
            Account(id = "banka", name = "Banka", type = AccountType.ASSET, currency = "TRY"),
            Account(id = "nakit", name = "Nakit", type = AccountType.ASSET, currency = "TRY"),
            Account(id = "market", name = "Market", type = AccountType.EXPENSE, currency = "TRY"),
            Account(id = "kahve", name = "Kahve", type = AccountType.EXPENSE, currency = "TRY")
        )

        // Simple shorthand without / or // -> both title and note MUST be blank
        val simple = SmartLedgerParser.parse("b1", "450 #market", accounts)
        assertEquals(1, simple.proposals.size)
        assertEquals("", simple.proposals[0].title)
        assertEquals("", simple.proposals[0].note)

        // Single arrow without / or // -> both blank
        val arrow = SmartLedgerParser.parse("b2", "@banka -> 450 #market", accounts)
        assertEquals(1, arrow.proposals.size)
        assertEquals("", arrow.proposals[0].title)
        assertEquals("", arrow.proposals[0].note)

        // Multi-split without / or // -> all legs blank
        val split = SmartLedgerParser.parse("b3", "@banka -> 450 #market + 120 #kahve", accounts)
        assertEquals(2, split.proposals.size)
        assertTrue(split.proposals.all { it.title.isEmpty() && it.note.isEmpty() })

        // Explicit / description ONLY -> title set, note remains blank
        val descOnly = SmartLedgerParser.parse("b4", "@banka -> 450 #market / Haftalık alışveriş", accounts)
        assertEquals("Haftalık alışveriş", descOnly.proposals[0].title)
        assertEquals("", descOnly.proposals[0].note)

        // Explicit // note ONLY -> title remains blank, note set
        val noteOnly = SmartLedgerParser.parse("b5", "@banka -> 450 #market // Fiş no: 42", accounts)
        assertEquals("", noteOnly.proposals[0].title)
        assertEquals("Fiş no: 42", noteOnly.proposals[0].note)

        // Both / desc and // note -> both set accurately
        val both = SmartLedgerParser.parse("b6", "@banka -> 450 #market / Migros // Kredi kartı puanı", accounts)
        assertEquals("Migros", both.proposals[0].title)
        assertEquals("Kredi kartı puanı", both.proposals[0].note)
    }

    @Test
    fun smartEntry_allMultiEntryEdgeCases_perLegSuffixMathMultipliersWildcardsAndGuards() {
        val accounts = listOf(
            Account(id = "cuzdan", name = "Cüzdan (Nakit TL)", type = AccountType.ASSET, currency = "TRY"),
            Account(id = "euro", name = "Euro Hesabı (EUR)", type = AccountType.ASSET, currency = "EUR"),
            Account(id = "banka", name = "Banka", type = AccountType.ASSET, currency = "TRY"),
            Account(id = "market", name = "Market", type = AccountType.EXPENSE, currency = "TRY"),
            Account(id = "kahve", name = "Kahve", type = AccountType.EXPENSE, currency = "TRY"),
            Account(id = "kira", name = "Kira", type = AccountType.EXPENSE, currency = "TRY"),
            Account(id = "elektrik", name = "Elektrik", type = AccountType.EXPENSE, currency = "TRY")
        )

        // 1. Per-leg / description + per-leg // note + per-leg inline math inside + splits
        val perLeg = SmartLedgerParser.parse(
            "e1",
            "@banka -> 450 #market / migros // fiş1 + 2*60 #kahve / starbucks // fiş2",
            accounts
        )
        assertEquals(2, perLeg.proposals.size)
        assertEquals(45_000L, perLeg.proposals[0].amountCents)
        assertEquals("migros", perLeg.proposals[0].title)
        assertEquals("fiş1", perLeg.proposals[0].note)
        assertEquals(12_000L, perLeg.proposals[1].amountCents)
        assertEquals("starbucks", perLeg.proposals[1].title)
        assertEquals("fiş2", perLeg.proposals[1].note)

        // 2. Tight `?#kira` AND `?` placed FIRST in a budgeted split
        val wildcardFirst = SmartLedgerParser.parse(
            "e2",
            "2000 @banka -> ?#kira + 850 #elektrik",
            accounts
        )
        assertEquals(2, wildcardFirst.proposals.size)
        assertEquals("kira", wildcardFirst.proposals[0].toAccountId)
        assertEquals(115_000L, wildcardFirst.proposals[0].amountCents)
        assertEquals("elektrik", wildcardFirst.proposals[1].toAccountId)
        assertEquals(85_000L, wildcardFirst.proposals[1].amountCents)

        // 3. Over-budget `?` degrades gracefully by emitting known positive legs (never crashes/drops all)
        val overBudget = SmartLedgerParser.parse(
            "e3",
            "500 @banka -> 800 #kira + ? #elektrik",
            accounts
        )
        assertEquals(1, overBudget.proposals.size)
        assertEquals("kira", overBudget.proposals[0].toAccountId)
        assertEquals(80_000L, overBudget.proposals[0].amountCents)

        // 4. Shorthand `k` / `m` multipliers (`5k @banka -> 3.5k #kira + ? #elektrik`)
        val multipliers = SmartLedgerParser.parse(
            "e4",
            "5k @banka -> 3.5k #kira + ? #elektrik",
            accounts
        )
        assertEquals(2, multipliers.proposals.size)
        assertEquals(350_000L, multipliers.proposals[0].amountCents)
        assertEquals(150_000L, multipliers.proposals[1].amountCents)

        // 5. Quote-safe currency detection: `850 tl #"Euro Hesabı (EUR)"` resolves TRY (not EUR from quoted name)
        val quoteSafeCur = SmartLedgerParser.parse(
            "e5",
            """@"Cüzdan (Nakit TL)" -> 850 tl #"Euro Hesabı (EUR)"""",
            accounts
        )
        assertEquals(1, quoteSafeCur.proposals.size)
        assertEquals("TRY", quoteSafeCur.proposals[0].currencyCode)
        assertEquals(85_000L, quoteSafeCur.proposals[0].amountCents)

        // 6. Mid-typing incomplete trailing split leg (`@banka -> 450 #market + #kahve`) preserves leg 1 cleanly
        val midTypingSplit = SmartLedgerParser.parse(
            "e6",
            "@banka -> 450 #market + #kahve",
            accounts
        )
        assertEquals(1, midTypingSplit.proposals.size)
        assertEquals("market", midTypingSplit.proposals[0].toAccountId)
        assertEquals(45_000L, midTypingSplit.proposals[0].amountCents)

        // 7. Same-account self-flow guard drops confidence so it never silently auto-records
        val selfFlow = SmartLedgerParser.parse("e7", "@banka -> 500 #banka", accounts)
        assertEquals(1, selfFlow.proposals.size)
        assertTrue(
            "Same-account flow must lower confidence <= 0.6f, was ${selfFlow.proposals[0].confidence}",
            selfFlow.proposals[0].confidence <= 0.6f
        )
    }

    @Test
    fun smartAutocomplete_splitLegErgonomicsAndEnterToSubmit() {
        val accounts = listOf(
            Account(id = "banka", name = "Banka", type = AccountType.ASSET, currency = "TRY"),
            Account(id = "market", name = "Market", type = AccountType.EXPENSE, currency = "TRY"),
            Account(id = "kahve", name = "Kahve", type = AccountType.EXPENSE, currency = "TRY")
        )

        // 1. Completed leg (`@banka -> 450 #market `) disarms Enter so Enter submits immediately
        val completed = "@banka -> 450 #market "
        val completedRes = SmartAutocompleteEngine.suggestWithContext(completed, completed.length, accounts)
        assertTrue(completedRes.suggestions.isNotEmpty())
        assertFalse("Completed leg should disarm Enter so pressing Enter submits", completedRes.isEnterArmed)

        // 2. Right after `+ ` -> offers `#Target` (and `? Kalan` when budgeted), NEVER `+ Kalem Ekle`, and arms Enter
        val afterPlus = "2000 @banka -> 450 #market + "
        val afterPlusRes = SmartAutocompleteEngine.suggestWithContext(afterPlus, afterPlus.length, accounts)
        assertTrue("After '+ ' Enter should be armed", afterPlusRes.isEnterArmed)
        assertEquals("guide_plus_remainder", afterPlusRes.suggestions.first().id)
        assertTrue(afterPlusRes.suggestions.none { it.id == "guide_split_plus" })

        // 3. Typing an amount right after `->` (`@banka -> 450`) must NOT arm a target suggestion overwriting `450`
        val midAmount = "@banka -> 450"
        val midAmountRes = SmartAutocompleteEngine.suggestWithContext(midAmount, midAmount.length, accounts)
        assertTrue("Typing digits after -> should not suggest replacement chips", midAmountRes.suggestions.isEmpty())

        // 4. Per-leg `/ desc` followed by `+ ` resumes autocomplete cleanly for leg 2
        val afterPerLegDescPlus = "@banka -> 450 #market / migros + "
        val afterPerLegRes = SmartAutocompleteEngine.suggestWithContext(afterPerLegDescPlus, afterPerLegDescPlus.length, accounts)
        assertTrue("Expected target suggestions after '/ desc + '", afterPerLegRes.suggestions.any { it.kind == SuggestionKind.TARGET_ACCOUNT })
        assertTrue(afterPerLegRes.isEnterArmed)
    }

    @Test
    fun ledgerThreeWayMerger_canonicalizesHyphenatedUuidAndSubSecondTimestampsWithoutFalseConflicts() {
        val cashGuid = "11111111111111111111111111111111"
        val marketGuid = "22222222222222222222222222222222"
        val hyphenTxnId = "550e8400-e29b-41d4-a716-446655440000"
        val canonicalTxnId = "550e8400e29b41d4a716446655440000"
        val deletedHyphenTxnId = "660e8400-e29b-41d4-a716-446655440001"
        val deletedCanonicalTxnId = "660e8400e29b41d4a716446655440001"
        val localNewTxnId = com.example.data.repository.GnuCashRepository.newGnuCashGuid()
        assertEquals(32, localNewTxnId.length)
        assertFalse(localNewTxnId.contains("-"))

        val baseCash = com.example.data.local.AccountEntity(
            id = cashGuid,
            name = "Nakit",
            type = AccountType.ASSET,
            currency = "TRY",
            colorHex = "#FF2E7D32"
        )
        val baseMarket = com.example.data.local.AccountEntity(
            id = marketGuid,
            name = "Market",
            type = AccountType.EXPENSE,
            currency = "TRY"
        )
        // Base/local have hyphenated UUID + sub-second timestamp (.456ms) + ARGB color
        val baseTxn1 = com.example.data.local.TransactionEntity(
            id = hyphenTxnId,
            title = "Kahve",
            timestamp = 1765000000456L,
            currencyCode = "TRY",
            dateEntered = 1765000000456L
        )
        val baseSplits1 = listOf(
            com.example.data.local.SplitEntity("770e8400-e29b-41d4-a716-446655440001", hyphenTxnId, marketGuid, 12_000L, SplitType.DEBIT, "TRY", valueCents = 12_000L),
            com.example.data.local.SplitEntity("770e8400-e29b-41d4-a716-446655440002", hyphenTxnId, cashGuid, 12_000L, SplitType.CREDIT, "TRY", valueCents = 12_000L)
        )
        val baseTxnDeleted = com.example.data.local.TransactionEntity(
            id = deletedHyphenTxnId,
            title = "Silinecek",
            timestamp = 1765000010999L,
            currencyCode = "TRY"
        )
        val baseSplitsDeleted = listOf(
            com.example.data.local.SplitEntity("880e8400-e29b-41d4-a716-446655440001", deletedHyphenTxnId, marketGuid, 5_000L, SplitType.DEBIT, "TRY", valueCents = 5_000L),
            com.example.data.local.SplitEntity("880e8400-e29b-41d4-a716-446655440002", deletedHyphenTxnId, cashGuid, 5_000L, SplitType.CREDIT, "TRY", valueCents = 5_000L)
        )

        val localNewTxn = com.example.data.local.TransactionEntity(
            id = localNewTxnId,
            title = "",
            timestamp = 1765000020123L,
            currencyCode = "TRY",
            dateEntered = 1765000020123L
        )
        val localNewSplits = listOf(
            com.example.data.local.SplitEntity(com.example.data.repository.GnuCashRepository.newGnuCashGuid(), localNewTxnId, marketGuid, 25_000L, SplitType.DEBIT, "TRY", valueCents = 25_000L),
            com.example.data.local.SplitEntity(com.example.data.repository.GnuCashRepository.newGnuCashGuid(), localNewTxnId, cashGuid, 25_000L, SplitType.CREDIT, "TRY", valueCents = 25_000L)
        )

        // Remote parsed from GnuCash XML: 32-hex GUIDs, second-truncated timestamps (.000ms), 6-char RGB hex
        val remoteCash = baseCash.copy(colorHex = "#2E7D32")
        val remoteTxn1 = baseTxn1.copy(id = canonicalTxnId, timestamp = 1765000000000L, dateEntered = 1765000000000L)
        val remoteSplits1 = listOf(
            com.example.data.local.SplitEntity("770e8400e29b41d4a716446655440001", canonicalTxnId, marketGuid, 12_000L, SplitType.DEBIT, "TRY", valueCents = 12_000L),
            com.example.data.local.SplitEntity("770e8400e29b41d4a716446655440002", canonicalTxnId, cashGuid, 12_000L, SplitType.CREDIT, "TRY", valueCents = 12_000L)
        )
        val remoteTxnDeleted = baseTxnDeleted.copy(id = deletedCanonicalTxnId, timestamp = 1765000010000L)
        val remoteSplitsDeleted = listOf(
            com.example.data.local.SplitEntity("880e8400e29b41d4a716446655440001", deletedCanonicalTxnId, marketGuid, 5_000L, SplitType.DEBIT, "TRY", valueCents = 5_000L),
            com.example.data.local.SplitEntity("880e8400e29b41d4a716446655440002", deletedCanonicalTxnId, cashGuid, 5_000L, SplitType.CREDIT, "TRY", valueCents = 5_000L)
        )

        val deleteCommit = com.example.data.git.LedgerCommit(
            hash = "abc1234",
            parentHash = "",
            timestampMs = 1765000030000L,
            origin = com.example.data.git.CommitOrigin.LOCAL_EDIT,
            message = "- Silinecek",
            ops = listOf(
                com.example.data.git.LedgerDiffOp(
                    entityKind = com.example.data.git.DiffEntityKind.TRANSACTION,
                    entityId = deletedHyphenTxnId,
                    opKind = com.example.data.git.DiffOpKind.DELETE,
                    summaryLabel = "Silinecek"
                )
            )
        )

        val result = com.example.data.git.LedgerThreeWayMerger.merge(
            base = com.example.data.git.LedgerStateSnapshot(
                accounts = listOf(baseCash, baseMarket),
                transactions = listOf(baseTxn1, baseTxnDeleted),
                splits = baseSplits1 + baseSplitsDeleted
            ),
            local = com.example.data.git.LedgerStateSnapshot(
                accounts = listOf(baseCash, baseMarket),
                transactions = listOf(baseTxn1, localNewTxn),
                splits = baseSplits1 + localNewSplits
            ),
            remote = com.example.data.git.LedgerStateSnapshot(
                accounts = listOf(remoteCash, baseMarket),
                transactions = listOf(remoteTxn1, remoteTxnDeleted),
                splits = remoteSplits1 + remoteSplitsDeleted
            ),
            localUnpushedCommits = listOf(deleteCommit)
        )

        assertFalse("Canonical GUID & 1s timestamp matching must produce zero conflicts", result.hasConflicts)
        assertEquals(0, result.remoteDeletedCount)
        assertEquals(1, result.localDeletesPreservedCount)
        assertEquals(2, result.mergedTransactions.size)
        assertTrue(result.mergedTransactions.any { it.id == canonicalTxnId })
        assertTrue(result.mergedTransactions.any { it.id == localNewTxnId && it.title.isEmpty() })
        assertTrue(result.mergedTransactions.none { it.id == deletedCanonicalTxnId })
    }

    @Test
    fun gnuCashGzipExportAndReimport_roundTripsNewEditedAndBlankTitleTransactionsLosslessly() {
        val cashGuid = com.example.data.repository.GnuCashRepository.newGnuCashGuid()
        val bankGuid = com.example.data.repository.GnuCashRepository.newGnuCashGuid()
        val expGuid = com.example.data.repository.GnuCashRepository.newGnuCashGuid()
        val accounts = listOf(
            com.example.data.local.AccountEntity(cashGuid, "Nakit", AccountType.ASSET, null, "TRY", gnuCashType = "CASH"),
            com.example.data.local.AccountEntity(bankGuid, "Banka", AccountType.ASSET, null, "TRY", gnuCashType = "BANK"),
            com.example.data.local.AccountEntity(expGuid, "Market", AccountType.EXPENSE, null, "TRY", gnuCashType = "EXPENSE")
        )

        val existingId = com.example.data.repository.GnuCashRepository.newGnuCashGuid()
        val addedBlankId = com.example.data.repository.GnuCashRepository.newGnuCashGuid()
        val editedBackdatedId = com.example.data.repository.GnuCashRepository.newGnuCashGuid()

        val txns = listOf(
            com.example.data.local.TransactionEntity(existingId, "İlk İşlem", 1764000000000L, currencyCode = "TRY", dateEntered = 1764000000000L),
            com.example.data.local.TransactionEntity(addedBlankId, "", 1765000000000L, note = "", currencyCode = "TRY", dateEntered = 1765000000000L),
            com.example.data.local.TransactionEntity(editedBackdatedId, "Güncellenmiş Dün", 1763000000000L, note = "Düzenlendi", currencyCode = "TRY", dateEntered = 1765000050000L)
        )
        val splitsByTxn = mapOf(
            existingId to listOf(
                com.example.data.local.SplitEntity(com.example.data.repository.GnuCashRepository.newGnuCashGuid(), existingId, expGuid, 10_000L, SplitType.DEBIT, "TRY", valueCents = 10_000L),
                com.example.data.local.SplitEntity(com.example.data.repository.GnuCashRepository.newGnuCashGuid(), existingId, cashGuid, 10_000L, SplitType.CREDIT, "TRY", valueCents = 10_000L)
            ),
            addedBlankId to listOf(
                com.example.data.local.SplitEntity(com.example.data.repository.GnuCashRepository.newGnuCashGuid(), addedBlankId, bankGuid, 85_000L, SplitType.DEBIT, "TRY", valueCents = 85_000L),
                com.example.data.local.SplitEntity(com.example.data.repository.GnuCashRepository.newGnuCashGuid(), addedBlankId, cashGuid, 85_000L, SplitType.CREDIT, "TRY", valueCents = 85_000L)
            ),
            editedBackdatedId to listOf(
                com.example.data.local.SplitEntity(com.example.data.repository.GnuCashRepository.newGnuCashGuid(), editedBackdatedId, expGuid, 42_500L, SplitType.DEBIT, "TRY", valueCents = 42_500L),
                com.example.data.local.SplitEntity(com.example.data.repository.GnuCashRepository.newGnuCashGuid(), editedBackdatedId, bankGuid, 42_500L, SplitType.CREDIT, "TRY", valueCents = 42_500L)
            )
        )

        val baos = java.io.ByteArrayOutputStream()
        java.util.zip.GZIPOutputStream(baos).use { gz ->
            java.io.OutputStreamWriter(gz, Charsets.UTF_8).use { writer ->
                com.example.data.repository.GnuCashRepository.writeExportToWriter(
                    format = com.example.data.repository.ExportFormat.GNUCASH_GZIP,
                    writer = writer,
                    accountsList = accounts,
                    accountsById = accounts.associateBy { it.id },
                    transactions = txns,
                    splitsByTxn = splitsByTxn,
                    bookId = "roundtrip_book"
                )
            }
        }

        val reimported = com.example.data.importexport.GnuCashImporter.parseStream(
            inputStream = java.io.ByteArrayInputStream(baos.toByteArray()),
            fileName = "roundtrip.gnucash",
            defaultCurrency = "TRY"
        )

        assertTrue(reimported.wasGzip)
        assertEquals(3, reimported.accounts.size)
        assertEquals(3, reimported.transactions.size)
        assertEquals(6, reimported.splits.size)

        val reBlank = reimported.transactions.first { it.id == addedBlankId }
        assertEquals("", reBlank.title)
        assertEquals("", reBlank.note)
        val reEdited = reimported.transactions.first { it.id == editedBackdatedId }
        assertEquals("Güncellenmiş Dün", reEdited.title)
        assertEquals("Düzenlendi", reEdited.note)
        assertEquals(1765000050000L, reEdited.dateEntered)
        val reEditedDebit = reimported.splits.first { it.transactionId == editedBackdatedId && it.type == SplitType.DEBIT }
        assertEquals(42_500L, reEditedDebit.amountCents)
    }

    @Test
    fun highValueCurrency_tryToAltAndBack_preservesExact100TryWithoutRoundingTo124() {
        val rates = mapOf("TRY" to 1.0, "ALT" to 6200.0)

        // 100 TRY -> ALT -> TRY must stay exactly 100.00 TRY (not 124.00 TRY from 0.02 ALT rounding)
        val try100Micros = CurrencyUtils.centsToMicros(10_000L) // 100_000_000 micros
        val altMicros = CurrencyUtils.convertMicros(try100Micros, "TRY", "ALT", rates)
        assertEquals(16_129L, altMicros) // 0.016129 ALT

        val backToTryCents = CurrencyUtils.convertMicrosToCents(altMicros, "ALT", "TRY", rates)
        assertEquals(10_000L, backToTryCents) // Exact 100.00 TRY!
        assertEquals("100", CurrencyUtils.formatEditableMicros(CurrencyUtils.convertMicros(altMicros, "ALT", "TRY", rates), "TRY", rates))

        // Smaller TRY amounts (10 TRY, 1 TRY) must also round-trip accurately through ALT
        val altFor10Try = CurrencyUtils.convertMicros(CurrencyUtils.centsToMicros(1_000L), "TRY", "ALT", rates)
        assertEquals(1_000L, CurrencyUtils.convertMicrosToCents(altFor10Try, "ALT", "TRY", rates))
        val altFor1Try = CurrencyUtils.convertMicros(CurrencyUtils.centsToMicros(100L), "TRY", "ALT", rates)
        assertEquals(100L, CurrencyUtils.convertMicrosToCents(altFor1Try, "ALT", "TRY", rates))

        // Formatting must display full sub-cent precision for ALT and normal 2 decimals for TRY
        val altFormatted = CurrencyUtils.formatMicros(altMicros, "ALT", java.util.Locale("tr", "TR"))
        assertTrue("Expected 0,016129 in formatted ALT: $altFormatted", altFormatted.contains("0,016129"))

        // GnuCash XML + GZIP export -> re-import round-trip must preserve 16129/1000000 ALT micro precision
        val altAccId = com.example.data.repository.GnuCashRepository.newGnuCashGuid()
        val expAccId = com.example.data.repository.GnuCashRepository.newGnuCashGuid()
        val txnId = com.example.data.repository.GnuCashRepository.newGnuCashGuid()

        val accounts = listOf(
            com.example.data.local.AccountEntity(altAccId, "Altın Hesabı", AccountType.ASSET, null, "ALT", "#D97706", commoditySpace = "USER", commodityScu = 100),
            com.example.data.local.AccountEntity(expAccId, "Market Alışverişi", AccountType.EXPENSE, null, "TRY", "#DC2626")
        )
        val txns = listOf(
            com.example.data.local.TransactionEntity(txnId, "Market", 1765000000000L, currencyCode = "TRY", dateEntered = 1765000000000L)
        )
        val splitsByTxn = mapOf(
            txnId to listOf(
                com.example.data.local.SplitEntity(
                    id = com.example.data.repository.GnuCashRepository.newGnuCashGuid(),
                    transactionId = txnId,
                    accountId = expAccId,
                    amountCents = 10_000L,
                    type = SplitType.DEBIT,
                    currencyCode = "TRY",
                    valueCents = 10_000L,
                    amountMicros = 100_000_000L,
                    valueMicros = 100_000_000L
                ),
                com.example.data.local.SplitEntity(
                    id = com.example.data.repository.GnuCashRepository.newGnuCashGuid(),
                    transactionId = txnId,
                    accountId = altAccId,
                    amountCents = 2L,
                    type = SplitType.CREDIT,
                    currencyCode = "ALT",
                    valueCents = 10_000L,
                    amountMicros = 16_129L,
                    valueMicros = 100_000_000L
                )
            )
        )

        val xmlWriter = java.io.StringWriter()
        com.example.data.repository.GnuCashRepository.writeExportToWriter(
            format = com.example.data.repository.ExportFormat.GNUCASH_XML,
            writer = xmlWriter,
            accountsList = accounts,
            accountsById = accounts.associateBy { it.id },
            transactions = txns,
            splitsByTxn = splitsByTxn,
            bookId = "alt_precision_book"
        )
        val exportedXml = xmlWriter.toString()
        assertTrue("Expected 1000000 fraction for ALT commodity", exportedXml.contains("<cmdty:fraction>1000000</cmdty:fraction>"))
        assertTrue("Expected exact micro fraction -16129/1000000 in split:quantity", exportedXml.contains("<split:quantity>-16129/1000000</split:quantity>"))

        val reimported = com.example.data.importexport.GnuCashImporter.parseStream(
            inputStream = exportedXml.byteInputStream(Charsets.UTF_8),
            fileName = "alt_precision.gnucash",
            defaultCurrency = "TRY"
        )
        val reAltSplit = reimported.splits.first { it.accountId == altAccId }
        assertEquals(SplitType.CREDIT, reAltSplit.type)
        assertEquals(16_129L, reAltSplit.effectiveAmountMicros)
        assertEquals(100_000_000L, reAltSplit.effectiveValueMicros)
        assertEquals(10_000L, CurrencyUtils.convertMicrosToCents(reAltSplit.effectiveAmountMicros, "ALT", "TRY", rates))
    }

    @Test
    fun gitSnapshotSerialization_preservesMicroUnitPrecisionForSubCentAltSplits() {
        val txnId = com.example.data.repository.GnuCashRepository.newGnuCashGuid()
        val split1 = com.example.data.local.SplitEntity(
            id = com.example.data.repository.GnuCashRepository.newGnuCashGuid(),
            transactionId = txnId,
            accountId = "acc_alt",
            amountCents = 2L,
            type = SplitType.CREDIT,
            currencyCode = "ALT",
            valueCents = 2L,
            amountMicros = 16_129L,
            valueMicros = 16_129L
        )
        val splitRounded = split1.copy(amountMicros = 20_000L, valueMicros = 20_000L)
        val txnEntity = com.example.data.local.TransactionEntity(txnId, "Altın Harcama", 1765000000000L, currencyCode = "ALT")
        val snap = com.example.data.git.TransactionSnapshot(transaction = txnEntity, splits = listOf(split1))
        val snapRounded = com.example.data.git.TransactionSnapshot(transaction = txnEntity, splits = listOf(splitRounded))
        assertFalse(
            "TransactionSnapshot.semanticallyEquals must distinguish 0.016129 ALT from 0.020000 ALT",
            snap.semanticallyEquals(snapRounded)
        )

        val commit = com.example.data.git.LedgerCommit(
            hash = "c_alt_micro",
            parentHash = "",
            timestampMs = 1765000000000L,
            origin = com.example.data.git.CommitOrigin.LOCAL_EDIT,
            message = "+ Altın Harcama",
            ops = listOf(
                com.example.data.git.LedgerDiffOp(
                    entityKind = com.example.data.git.DiffEntityKind.TRANSACTION,
                    entityId = txnId,
                    opKind = com.example.data.git.DiffOpKind.ADD,
                    summaryLabel = "Altın Harcama",
                    beforeTxn = null,
                    afterTxn = snap
                )
            )
        )
        val json = com.example.data.git.LedgerGitJson.commitToJsonString(commit)
        val decoded = com.example.data.git.LedgerGitJson.commitFromJsonString(json)
        val decodedSplit = decoded.ops.single().afterTxn!!.splits.single()
        assertEquals(16_129L, decodedSplit.effectiveAmountMicros)
        assertEquals(16_129L, decodedSplit.effectiveValueMicros)
    }

    @Test
    fun dateFormatUtils_yesterdayEveningViewedTodayAfternoon_displaysDunNotBugun() {
        val tz = java.util.TimeZone.getTimeZone("Europe/Istanbul")
        fun ts(year: Int, month1Based: Int, day: Int, hour: Int, minute: Int): Long =
            java.util.Calendar.getInstance(tz).apply {
                set(year, month1Based - 1, day, hour, minute, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis

        val now = ts(2026, 12, 9, 17, 9) // 9 Ara 2026, 17:09

        // Yesterday 19:30 is only 21h 39m ago, yet it is a DIFFERENT calendar day ("Dün")!
        val yesterdayEvening = ts(2026, 12, 8, 19, 30)
        assertEquals(1L, com.example.ui.util.DateFormatUtils.calendarDaysAgo(yesterdayEvening, now, tz))
        assertEquals(
            "Dün, 19:30",
            com.example.ui.util.DateFormatUtils.formatRelativeDateTime(yesterdayEvening, com.example.ui.i18n.AppLanguage.TURKISH, now, tz)
        )
        assertEquals(
            "Dün",
            com.example.ui.util.DateFormatUtils.formatRelativeShortDate(yesterdayEvening, com.example.ui.i18n.AppLanguage.TURKISH, now, tz)
        )

        // Same day early morning -> "Bugün"
        val todayEarly = ts(2026, 12, 9, 0, 5)
        assertEquals(0L, com.example.ui.util.DateFormatUtils.calendarDaysAgo(todayEarly, now, tz))
        assertEquals(
            "Bugün, 00:05",
            com.example.ui.util.DateFormatUtils.formatRelativeDateTime(todayEarly, com.example.ui.i18n.AppLanguage.TURKISH, now, tz)
        )

        // 2 calendar days ago late night (only ~41h ago) -> must be "2 gün önce", not "Dün"
        val twoDaysAgoLate = ts(2026, 12, 7, 23, 55)
        assertEquals(2L, com.example.ui.util.DateFormatUtils.calendarDaysAgo(twoDaysAgoLate, now, tz))
        assertEquals(
            "2 gün önce, 23:55",
            com.example.ui.util.DateFormatUtils.formatRelativeDateTime(twoDaysAgoLate, com.example.ui.i18n.AppLanguage.TURKISH, now, tz)
        )

        // 3 calendar days ago (6 Ara 11:45) -> "3 gün önce, 11:45"
        val threeDaysAgo = ts(2026, 12, 6, 11, 45)
        assertEquals(
            "3 gün önce, 11:45",
            com.example.ui.util.DateFormatUtils.formatRelativeDateTime(threeDaysAgo, com.example.ui.i18n.AppLanguage.TURKISH, now, tz)
        )

        // Tomorrow -> "Yarın"
        val tomorrow = ts(2026, 12, 10, 9, 0)
        assertEquals(
            "Yarın, 09:00",
            com.example.ui.util.DateFormatUtils.formatRelativeDateTime(tomorrow, com.example.ui.i18n.AppLanguage.TURKISH, now, tz)
        )
    }

    @Test
    fun transactionSuggestionEngine_fullTextSearch_matchesTurkishTitleNoteAccountAndDeduplicates() {
        val accZiraat = Account("acc_ziraat", "Ziraat", AccountType.ASSET, null, "TRY")
        val accNakit = Account("acc_nakit", "Nakit", AccountType.ASSET, null, "TRY")
        val accMutfak = Account("acc_mutfak", "Mutfak Ve Temizlik", AccountType.EXPENSE, null, "TRY")
        val accGiysi = Account("acc_giysi", "Giysi", AccountType.EXPENSE, null, "TRY")
        val accountMap = listOf(accZiraat, accNakit, accMutfak, accGiysi).associateBy { it.id }
        val fullPathMap = mapOf(
            accZiraat.id to "Varlık:Ziraat",
            accNakit.id to "Varlık:Nakit",
            accMutfak.id to "Gider:Mutfak Ve Temizlik",
            accGiysi.id to "Gider:Giysi"
        )

        fun makeTxn(id: String, title: String, note: String, ts: Long, from: String, to: String, cents: Long) =
            TransactionWithSplits(
                id = id,
                title = title,
                timestamp = ts,
                note = note,
                currencyCode = "TRY",
                splits = listOf(
                    Split("${id}_d", id, to, cents, SplitType.DEBIT, "TRY", valueCents = cents),
                    Split("${id}_c", id, from, cents, SplitType.CREDIT, "TRY", valueCents = cents)
                )
            )

        val history = listOf(
            makeTxn("t1", "toplu mutfak", "", 1765200000000L, accZiraat.id, accMutfak.id, 11_689_600L),
            makeTxn("t2", "toplu mutfak", "", 1765100000000L, accZiraat.id, accMutfak.id, 500_000L),
            makeTxn("t3", "Eda emir giysi", "kışlık mont alışverişi", 1765000000000L, accNakit.id, accGiysi.id, 500_000L),
            makeTxn("t4", "Şok Market", "", 1764900000000L, accZiraat.id, accMutfak.id, 45_000L)
        )

        // 1. Multi-token cross-field full-text search (title + account path) & deduplication
        val mutfakMatches = com.example.ui.util.TransactionSuggestionEngine.search(
            query = "toplu temizlik",
            allTransactions = history,
            accountMap = accountMap,
            fullPathMap = fullPathMap,
            primaryAccountId = accZiraat.id
        )
        assertEquals(1, mutfakMatches.size)
        val top = mutfakMatches.first()
        assertEquals("toplu mutfak", top.displayTitle)
        assertEquals(2, top.usageCount) // t1 + t2 grouped together
        assertEquals(accMutfak.id, top.transferAccountId)
        assertEquals(true, top.isCreditOnPrimary) // Harca from Ziraat
        assertEquals(116_896_000_000L, top.primaryAmountMicros) // Most recent (t1) amount preserved

        // 2. Turkish diacritic-insensitive matching ("sok" matches "Şok Market")
        val sokMatches = com.example.ui.util.TransactionSuggestionEngine.search(
            query = "sok",
            allTransactions = history,
            accountMap = accountMap,
            fullPathMap = fullPathMap,
            primaryAccountId = accZiraat.id
        )
        assertEquals(1, sokMatches.size)
        assertEquals("Şok Market", sokMatches.first().displayTitle)

        // 3. Full-text note matching ("kislik mont" matches "Eda emir giysi")
        val noteMatches = com.example.ui.util.TransactionSuggestionEngine.search(
            query = "kislik mont",
            allTransactions = history,
            accountMap = accountMap,
            fullPathMap = fullPathMap,
            primaryAccountId = accZiraat.id
        )
        assertEquals(1, noteMatches.size)
        assertEquals("Eda emir giysi", noteMatches.first().displayTitle)
        assertEquals(com.example.ui.util.SuggestionMatchSource.NOTE, noteMatches.first().matchSource)
    }
}
