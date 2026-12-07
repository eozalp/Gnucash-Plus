package com.example.data.repository

import com.example.data.local.AccountEntity
import com.example.data.local.ExchangeRateEntity
import com.example.data.local.ScheduledTransactionEntity
import com.example.data.local.SplitEntity
import com.example.data.local.TransactionEntity
import com.example.model.AccountType
import com.example.model.RecurrenceFrequency
import com.example.model.SplitType
import com.example.model.SupportedCurrencies
import com.example.ui.i18n.AppLanguage
import java.util.UUID

object InitialData {

    // Account IDs
    const val ID_ASSETS = "acc_assets"
    const val ID_CURR_ASSETS = "acc_curr_assets"
    const val ID_CASH_TRY = "acc_cash_try"
    const val ID_CHECKING_TRY = "acc_checking_try"
    const val ID_SAVINGS_USD = "acc_savings_usd"
    const val ID_SAVINGS_EUR = "acc_savings_eur"
    const val ID_GOLD = "acc_gold_xau"

    const val ID_LIABILITIES = "acc_liabilities"
    const val ID_CREDIT_CARDS = "acc_credit_cards"
    const val ID_VISA_TRY = "acc_visa_try"

    const val ID_INCOME = "acc_income"
    const val ID_SALARY = "acc_salary"
    const val ID_FREELANCE_USD = "acc_freelance_usd"

    const val ID_EXPENSES = "acc_expenses"
    const val ID_HOUSING = "acc_housing"
    const val ID_RENT = "acc_rent"
    const val ID_UTILITIES = "acc_utilities"
    const val ID_FOOD = "acc_food"
    const val ID_GROCERIES = "acc_groceries"
    const val ID_DINING = "acc_dining"
    const val ID_TRANSPORT = "acc_transport"
    const val ID_GAS = "acc_gas"
    const val ID_ENTERTAINMENT = "acc_entertainment"
    const val ID_SUBSCRIPTIONS = "acc_subscriptions"

    const val ID_EQUITY = "acc_equity"
    const val ID_OPENING_BALANCES = "acc_opening_balances"

    fun getDefaultExchangeRates(): List<ExchangeRateEntity> {
        val now = System.currentTimeMillis()
        return SupportedCurrencies.ALL.map {
            ExchangeRateEntity(
                currencyCode = it.code,
                rateToTry = it.defaultRateToTry,
                updatedAt = now
            )
        }
    }

    fun getDefaultAccounts(
        language: AppLanguage = AppLanguage.TURKISH,
        ledgerCurrency: String = SupportedCurrencies.DEFAULT_CODE
    ): List<AccountEntity> {
        val isTr = language == AppLanguage.TURKISH
        val curr = ledgerCurrency.trim().uppercase().ifBlank { SupportedCurrencies.DEFAULT_CODE }
        val space = SupportedCurrencies.commoditySpaceFor(curr)
        if (curr != "TRY") {
            return listOf(
                AccountEntity(ID_ASSETS, if (isTr) "Varlıklar" else "Assets", AccountType.ASSET, null, curr, "#2E7D32", isPlaceholder = true, commoditySpace = space),
                AccountEntity(ID_CURR_ASSETS, if (isTr) "Dönen Varlıklar" else "Current Assets", AccountType.ASSET, ID_ASSETS, curr, "#388E3C", isPlaceholder = true, commoditySpace = space),
                AccountEntity(ID_CASH_TRY, if (isTr) "Nakit ($curr)" else "Cash ($curr)", AccountType.ASSET, ID_CURR_ASSETS, curr, "#4CAF50", commoditySpace = space),
                AccountEntity(ID_CHECKING_TRY, if (isTr) "Banka Hesabı ($curr)" else "Checking Account ($curr)", AccountType.ASSET, ID_CURR_ASSETS, curr, "#00897B", commoditySpace = space),
                AccountEntity(ID_LIABILITIES, if (isTr) "Borçlar" else "Liabilities", AccountType.LIABILITY, null, curr, "#D84315", isPlaceholder = true, commoditySpace = space),
                AccountEntity(ID_CREDIT_CARDS, if (isTr) "Kredi Kartları" else "Credit Cards", AccountType.LIABILITY, ID_LIABILITIES, curr, "#E64A19", isPlaceholder = true, commoditySpace = space),
                AccountEntity(ID_VISA_TRY, if (isTr) "Kredi Kartı ($curr)" else "Credit Card ($curr)", AccountType.LIABILITY, ID_CREDIT_CARDS, curr, "#F4511E", commoditySpace = space),
                AccountEntity(ID_INCOME, if (isTr) "Gelirler" else "Income", AccountType.INCOME, null, curr, "#1B5E20", isPlaceholder = true, commoditySpace = space),
                AccountEntity(ID_SALARY, if (isTr) "Maaş Geliri" else "Salary Income", AccountType.INCOME, ID_INCOME, curr, "#2E7D32", commoditySpace = space),
                AccountEntity(ID_EXPENSES, if (isTr) "Giderler" else "Expenses", AccountType.EXPENSE, null, curr, "#C62828", isPlaceholder = true, commoditySpace = space),
                AccountEntity(ID_HOUSING, if (isTr) "Ev ve Konut" else "Housing", AccountType.EXPENSE, ID_EXPENSES, curr, "#D32F2F", isPlaceholder = true, commoditySpace = space),
                AccountEntity(ID_RENT, if (isTr) "Kira ve Aidat" else "Rent & HOA", AccountType.EXPENSE, ID_HOUSING, curr, "#E53935", commoditySpace = space),
                AccountEntity(ID_UTILITIES, if (isTr) "Faturalar" else "Utilities & Internet", AccountType.EXPENSE, ID_HOUSING, curr, "#EF5350", commoditySpace = space),
                AccountEntity(ID_FOOD, if (isTr) "Yeme ve İçme" else "Food & Dining", AccountType.EXPENSE, ID_EXPENSES, curr, "#AD1457", isPlaceholder = true, commoditySpace = space),
                AccountEntity(ID_GROCERIES, if (isTr) "Market Alışverişi" else "Groceries", AccountType.EXPENSE, ID_FOOD, curr, "#C2185B", commoditySpace = space),
                AccountEntity(ID_DINING, if (isTr) "Restoran ve Kahve" else "Restaurants & Coffee", AccountType.EXPENSE, ID_FOOD, curr, "#D81B60", commoditySpace = space),
                AccountEntity(ID_TRANSPORT, if (isTr) "Ulaşım" else "Transportation", AccountType.EXPENSE, ID_EXPENSES, curr, "#E65100", isPlaceholder = true, commoditySpace = space),
                AccountEntity(ID_GAS, if (isTr) "Akaryakıt ve Ulaşım" else "Fuel & Transit", AccountType.EXPENSE, ID_TRANSPORT, curr, "#F57C00", commoditySpace = space),
                AccountEntity(ID_EQUITY, if (isTr) "Özkaynak" else "Equity", AccountType.EQUITY, null, curr, "#4527A0", isPlaceholder = true, commoditySpace = space),
                AccountEntity(ID_OPENING_BALANCES, if (isTr) "Açılış Bakiyeleri" else "Opening Balances", AccountType.EQUITY, ID_EQUITY, curr, "#5E35B1", commoditySpace = space)
            )
        }
        return listOf(
            // Assets Hierarchy
            AccountEntity(
                id = ID_ASSETS,
                name = if (isTr) "Varlıklar" else "Assets",
                type = AccountType.ASSET,
                parentId = null,
                currency = "TRY",
                colorHex = "#2E7D32",
                isPlaceholder = true,
                description = if (isTr) "Tüm nakit, banka ve döviz varlıkları" else "All cash, bank and FX assets"
            ),
            AccountEntity(
                id = ID_CURR_ASSETS,
                name = if (isTr) "Dönen Varlıklar" else "Current Assets",
                type = AccountType.ASSET,
                parentId = ID_ASSETS,
                currency = "TRY",
                colorHex = "#388E3C",
                isPlaceholder = true
            ),
            AccountEntity(
                id = ID_CASH_TRY,
                name = if (isTr) "Cüzdan (Nakit TL)" else "Cash Wallet (TRY)",
                type = AccountType.ASSET,
                parentId = ID_CURR_ASSETS,
                currency = "TRY",
                colorHex = "#4CAF50",
                description = if (isTr) "Günlük fiziki TL nakit" else "Physical Turkish Lira cash"
            ),
            AccountEntity(
                id = ID_CHECKING_TRY,
                name = if (isTr) "Vadesiz TL Hesabı" else "Checking Account (TRY)",
                type = AccountType.ASSET,
                parentId = ID_CURR_ASSETS,
                currency = "TRY",
                colorHex = "#00897B",
                description = if (isTr) "Ana banka vadesiz hesabı" else "Primary Turkish bank checking account"
            ),
            AccountEntity(
                id = ID_SAVINGS_USD,
                name = if (isTr) "Dolar Hesabı (USD)" else "USD Savings Account",
                type = AccountType.ASSET,
                parentId = ID_CURR_ASSETS,
                currency = "USD",
                colorHex = "#00ACC1",
                description = if (isTr) "ABD Doları döviz birikimi" else "US Dollar FX savings"
            ),
            AccountEntity(
                id = ID_SAVINGS_EUR,
                name = if (isTr) "Euro Hesabı (EUR)" else "EUR Savings Account",
                type = AccountType.ASSET,
                parentId = ID_CURR_ASSETS,
                currency = "EUR",
                colorHex = "#0288D1",
                description = if (isTr) "Euro döviz hesabı" else "Euro FX savings"
            ),
            AccountEntity(
                id = ID_GOLD,
                name = if (isTr) "Altın Hesabı (Gram)" else "Gold Account (Gram)",
                type = AccountType.ASSET,
                parentId = ID_CURR_ASSETS,
                currency = "XAU",
                colorHex = "#F9A825",
                description = if (isTr) "Gram altın yatırımı" else "Gold gram savings"
            ),

            // Liabilities Hierarchy
            AccountEntity(
                id = ID_LIABILITIES,
                name = if (isTr) "Borçlar" else "Liabilities",
                type = AccountType.LIABILITY,
                parentId = null,
                currency = "TRY",
                colorHex = "#D84315",
                isPlaceholder = true,
                description = if (isTr) "Kredi kartları ve borçlar" else "Credit cards and money owed"
            ),
            AccountEntity(
                id = ID_CREDIT_CARDS,
                name = if (isTr) "Kredi Kartları" else "Credit Cards",
                type = AccountType.LIABILITY,
                parentId = ID_LIABILITIES,
                currency = "TRY",
                colorHex = "#E64A19",
                isPlaceholder = true
            ),
            AccountEntity(
                id = ID_VISA_TRY,
                name = if (isTr) "Kredi Kartı (TL)" else "Credit Card (TRY)",
                type = AccountType.LIABILITY,
                parentId = ID_CREDIT_CARDS,
                currency = "TRY",
                colorHex = "#F4511E",
                description = if (isTr) "Aylık harcama kredi kartı" else "Primary TRY credit card"
            ),

            // Income Hierarchy
            AccountEntity(
                id = ID_INCOME,
                name = if (isTr) "Gelirler" else "Income",
                type = AccountType.INCOME,
                parentId = null,
                currency = "TRY",
                colorHex = "#1B5E20",
                isPlaceholder = true,
                description = if (isTr) "Maaş ve ek gelirler" else "Earnings and cash receipts"
            ),
            AccountEntity(
                id = ID_SALARY,
                name = if (isTr) "Maaş Geliri" else "Salary Income",
                type = AccountType.INCOME,
                parentId = ID_INCOME,
                currency = "TRY",
                colorHex = "#2E7D32",
                description = if (isTr) "Aylık net maaş" else "Monthly employment salary"
            ),
            AccountEntity(
                id = ID_FREELANCE_USD,
                name = if (isTr) "Yurt Dışı / Freelance (USD)" else "Freelance Income (USD)",
                type = AccountType.INCOME,
                parentId = ID_INCOME,
                currency = "USD",
                colorHex = "#43A047",
                description = if (isTr) "Döviz bazlı serbest çalışma geliri" else "USD freelance projects"
            ),

            // Expenses Hierarchy
            AccountEntity(
                id = ID_EXPENSES,
                name = if (isTr) "Giderler" else "Expenses",
                type = AccountType.EXPENSE,
                parentId = null,
                currency = "TRY",
                colorHex = "#C62828",
                isPlaceholder = true,
                description = if (isTr) "Tüm günlük ve aylık harcamalar" else "All everyday and periodic expenses"
            ),
            AccountEntity(
                id = ID_HOUSING,
                name = if (isTr) "Ev ve Konut" else "Housing",
                type = AccountType.EXPENSE,
                parentId = ID_EXPENSES,
                currency = "TRY",
                colorHex = "#D32F2F",
                isPlaceholder = true
            ),
            AccountEntity(
                id = ID_RENT,
                name = if (isTr) "Kira ve Aidat" else "Rent & HOA",
                type = AccountType.EXPENSE,
                parentId = ID_HOUSING,
                currency = "TRY",
                colorHex = "#E53935",
                description = if (isTr) "Aylık ev kirası ve apartman aidatı" else "Monthly apartment rent & dues"
            ),
            AccountEntity(
                id = ID_UTILITIES,
                name = if (isTr) "Faturalar (Elektrik/Su/İnternet)" else "Utilities & Internet",
                type = AccountType.EXPENSE,
                parentId = ID_HOUSING,
                currency = "TRY",
                colorHex = "#EF5350",
                description = if (isTr) "Elektrik, su, doğalgaz ve fiber internet" else "Power, water, gas, broadband"
            ),
            AccountEntity(
                id = ID_FOOD,
                name = if (isTr) "Yeme ve İçme" else "Food & Dining",
                type = AccountType.EXPENSE,
                parentId = ID_EXPENSES,
                currency = "TRY",
                colorHex = "#AD1457",
                isPlaceholder = true
            ),
            AccountEntity(
                id = ID_GROCERIES,
                name = if (isTr) "Market Alışverişi" else "Groceries",
                type = AccountType.EXPENSE,
                parentId = ID_FOOD,
                currency = "TRY",
                colorHex = "#C2185B",
                description = if (isTr) "Migros, BİM, A101, pazar alışverişi" else "Supermarket & fresh food"
            ),
            AccountEntity(
                id = ID_DINING,
                name = if (isTr) "Restoran ve Kahve" else "Restaurants & Coffee",
                type = AccountType.EXPENSE,
                parentId = ID_FOOD,
                currency = "TRY",
                colorHex = "#D81B60",
                description = if (isTr) "Kafeler, yemek siparişi ve dışarıda yemek" else "Cafes and dining out"
            ),
            AccountEntity(
                id = ID_TRANSPORT,
                name = if (isTr) "Ulaşım" else "Transportation",
                type = AccountType.EXPENSE,
                parentId = ID_EXPENSES,
                currency = "TRY",
                colorHex = "#E65100",
                isPlaceholder = true
            ),
            AccountEntity(
                id = ID_GAS,
                name = if (isTr) "Akaryakıt ve Toplu Taşıma" else "Fuel & Transit",
                type = AccountType.EXPENSE,
                parentId = ID_TRANSPORT,
                currency = "TRY",
                colorHex = "#F57C00",
                description = if (isTr) "Benzin, İstanbulkart, taksi" else "Fuel, public transit, taxi"
            ),
            AccountEntity(
                id = ID_ENTERTAINMENT,
                name = if (isTr) "Eğlence ve Dijital" else "Entertainment & Digital",
                type = AccountType.EXPENSE,
                parentId = ID_EXPENSES,
                currency = "TRY",
                colorHex = "#6A1B9A",
                isPlaceholder = true
            ),
            AccountEntity(
                id = ID_SUBSCRIPTIONS,
                name = if (isTr) "Dijital Abonelikler" else "Subscriptions",
                type = AccountType.EXPENSE,
                parentId = ID_ENTERTAINMENT,
                currency = "TRY",
                colorHex = "#8E24AA",
                description = if (isTr) "Bulut, müzik ve dijital servisler" else "Digital services and apps"
            ),

            // Equity
            AccountEntity(
                id = ID_EQUITY,
                name = if (isTr) "Özkaynak" else "Equity",
                type = AccountType.EQUITY,
                parentId = null,
                currency = "TRY",
                colorHex = "#4527A0",
                isPlaceholder = true,
                description = if (isTr) "Açılış bakiyeleri ve net varlık" else "Opening balances / net worth"
            ),
            AccountEntity(
                id = ID_OPENING_BALANCES,
                name = if (isTr) "Açılış Bakiyeleri" else "Opening Balances",
                type = AccountType.EQUITY,
                parentId = ID_EQUITY,
                currency = "TRY",
                colorHex = "#5E35B1",
                description = if (isTr) "Başlangıç bakiyesi" else "Initial starting equity"
            )
        )
    }

    fun getDefaultTransactions(
        language: AppLanguage = AppLanguage.TURKISH,
        ledgerCurrency: String = SupportedCurrencies.DEFAULT_CODE
    ): List<Pair<TransactionEntity, List<SplitEntity>>> {
        val curr = ledgerCurrency.trim().uppercase().ifBlank { SupportedCurrencies.DEFAULT_CODE }
        if (curr != "TRY") {
            return emptyList()
        }
        val isTr = language == AppLanguage.TURKISH
        val now = System.currentTimeMillis()
        val dayMs = 86400000L
        val list = mutableListOf<Pair<TransactionEntity, List<SplitEntity>>>()

        // 1. Opening TRY balances
        val t1Id = "txn_opening_try"
        list.add(
            TransactionEntity(
                id = t1Id,
                title = if (isTr) "Açılış Bakiyesi (TL)" else "Opening Balance (TRY)",
                timestamp = now - (14 * dayMs),
                note = if (isTr) "Başlangıç TL hesap bakiyeleri" else "Initial TRY balances",
                currencyCode = "TRY"
            ) to listOf(
                SplitEntity(UUID.randomUUID().toString(), t1Id, ID_CHECKING_TRY, 4850000L, SplitType.DEBIT, "TRY", "Vadesiz TL", "y"),
                SplitEntity(UUID.randomUUID().toString(), t1Id, ID_CASH_TRY, 350000L, SplitType.DEBIT, "TRY", "Nakit TL", "y"),
                SplitEntity(UUID.randomUUID().toString(), t1Id, ID_OPENING_BALANCES, 5200000L, SplitType.CREDIT, "TRY", "Açılış Özkaynak", "y")
            )
        )

        // 2. Opening FX USD & EUR balances
        val t1FxId = "txn_opening_usd"
        list.add(
            TransactionEntity(
                id = t1FxId,
                title = if (isTr) "Açılış Döviz Bakiyesi (USD)" else "Opening FX Balance (USD)",
                timestamp = now - (13 * dayMs),
                note = if (isTr) "Dolar birikim başlangıcı" else "Initial USD savings",
                currencyCode = "USD"
            ) to listOf(
                SplitEntity(UUID.randomUUID().toString(), t1FxId, ID_SAVINGS_USD, 120000L, SplitType.DEBIT, "USD", "USD Savings", "y"),
                SplitEntity(UUID.randomUUID().toString(), t1FxId, ID_OPENING_BALANCES, 4140000L, SplitType.CREDIT, "TRY", "TRY Equivalent", "y")
            )
        )

        val t1EurId = "txn_opening_eur"
        list.add(
            TransactionEntity(
                id = t1EurId,
                title = if (isTr) "Açılış Döviz Bakiyesi (EUR)" else "Opening FX Balance (EUR)",
                timestamp = now - (13 * dayMs) + 3600000L,
                note = if (isTr) "Euro birikim başlangıcı" else "Initial EUR savings",
                currencyCode = "EUR"
            ) to listOf(
                SplitEntity(UUID.randomUUID().toString(), t1EurId, ID_SAVINGS_EUR, 65000L, SplitType.DEBIT, "EUR", "EUR Savings", "y"),
                SplitEntity(UUID.randomUUID().toString(), t1EurId, ID_OPENING_BALANCES, 2418000L, SplitType.CREDIT, "TRY", "TRY Equivalent", "y")
            )
        )

        // 3. Monthly Salary
        val t2Id = "txn_salary"
        list.add(
            TransactionEntity(
                id = t2Id,
                title = if (isTr) "Aylık Maaş Ödemesi" else "Monthly Salary",
                timestamp = now - (10 * dayMs),
                note = if (isTr) "Banka havalesi" else "Direct deposit",
                transactionNumber = "EFT-9021",
                currencyCode = "TRY"
            ) to listOf(
                SplitEntity(UUID.randomUUID().toString(), t2Id, ID_CHECKING_TRY, 6500000L, SplitType.DEBIT, "TRY", "Net Maaş", "c"),
                SplitEntity(UUID.randomUUID().toString(), t2Id, ID_SALARY, 6500000L, SplitType.CREDIT, "TRY", "Maaş Geliri", "c")
            )
        )

        // 4. Rent
        val t3Id = "txn_rent"
        list.add(
            TransactionEntity(
                id = t3Id,
                title = if (isTr) "Ev Kirası ve Aidat" else "Apartment Rent & HOA",
                timestamp = now - (8 * dayMs),
                note = if (isTr) "EFT ile kira ödemesi" else "Monthly rent transfer",
                currencyCode = "TRY"
            ) to listOf(
                SplitEntity(UUID.randomUUID().toString(), t3Id, ID_RENT, 2250000L, SplitType.DEBIT, "TRY", "Kira", "c"),
                SplitEntity(UUID.randomUUID().toString(), t3Id, ID_CHECKING_TRY, 2250000L, SplitType.CREDIT, "TRY", "Vadesiz TL", "c")
            )
        )

        // 5. Market Groceries
        val t4Id = "txn_groceries"
        list.add(
            TransactionEntity(
                id = t4Id,
                title = if (isTr) "Migros Market Alışverişi" else "Migros Supermarket",
                timestamp = now - (5 * dayMs),
                note = if (isTr) "Haftalık mutfak alışverişi" else "Weekly groceries",
                currencyCode = "TRY"
            ) to listOf(
                SplitEntity(UUID.randomUUID().toString(), t4Id, ID_GROCERIES, 285050L, SplitType.DEBIT, "TRY", "Market", "c"),
                SplitEntity(UUID.randomUUID().toString(), t4Id, ID_VISA_TRY, 285050L, SplitType.CREDIT, "TRY", "Kredi Kartı", "c")
            )
        )

        // 6. Utilities
        val t5Id = "txn_utilities"
        list.add(
            TransactionEntity(
                id = t5Id,
                title = if (isTr) "Elektrik ve Fiber İnternet" else "Electricity & Fiber Internet",
                timestamp = now - (3 * dayMs),
                note = if (isTr) "Otomatik fatura ödemesi" else "Auto-pay utility bills",
                currencyCode = "TRY"
            ) to listOf(
                SplitEntity(UUID.randomUUID().toString(), t5Id, ID_UTILITIES, 168000L, SplitType.DEBIT, "TRY", "Faturalar", "n"),
                SplitEntity(UUID.randomUUID().toString(), t5Id, ID_CHECKING_TRY, 168000L, SplitType.CREDIT, "TRY", "Vadesiz TL", "n")
            )
        )

        // 7. Coffee & Dining
        val t6Id = "txn_coffee"
        list.add(
            TransactionEntity(
                id = t6Id,
                title = if (isTr) "Kahve ve Öğle Yemeği" else "Coffee & Lunch",
                timestamp = now - dayMs,
                note = if (isTr) "Nakit ödeme" else "Paid in cash",
                currencyCode = "TRY"
            ) to listOf(
                SplitEntity(UUID.randomUUID().toString(), t6Id, ID_DINING, 42000L, SplitType.DEBIT, "TRY", "Yeme İçme", "n"),
                SplitEntity(UUID.randomUUID().toString(), t6Id, ID_CASH_TRY, 42000L, SplitType.CREDIT, "TRY", "Nakit TL", "n")
            )
        )

        return list
    }

    fun getDefaultScheduled(
        language: AppLanguage = AppLanguage.TURKISH,
        ledgerCurrency: String = SupportedCurrencies.DEFAULT_CODE
    ): List<ScheduledTransactionEntity> {
        val curr = ledgerCurrency.trim().uppercase().ifBlank { SupportedCurrencies.DEFAULT_CODE }
        if (curr != "TRY") return emptyList()
        val isTr = language == AppLanguage.TURKISH
        val now = System.currentTimeMillis()
        val dayMs = 86400000L
        return listOf(
            ScheduledTransactionEntity(
                id = "sched_salary",
                templateTitle = if (isTr) "Aylık Maaş Yatırımı" else "Monthly Salary Deposit",
                frequency = RecurrenceFrequency.MONTHLY,
                startDate = now,
                nextRunDate = now + (20 * dayMs),
                fromAccountId = ID_SALARY,
                toAccountId = ID_CHECKING_TRY,
                amountCents = 6500000L,
                currencyCode = "TRY",
                note = if (isTr) "Düzenli maaş" else "Recurring salary"
            ),
            ScheduledTransactionEntity(
                id = "sched_rent",
                templateTitle = if (isTr) "Aylık Ev Kirası" else "Monthly Rent",
                frequency = RecurrenceFrequency.MONTHLY,
                startDate = now,
                nextRunDate = now + (22 * dayMs),
                fromAccountId = ID_CHECKING_TRY,
                toAccountId = ID_RENT,
                amountCents = 2250000L,
                currencyCode = "TRY",
                note = if (isTr) "Düzenli kira" else "Recurring rent"
            ),
            ScheduledTransactionEntity(
                id = "sched_subs",
                templateTitle = if (isTr) "Bulut & Dijital Abonelik" else "Cloud & Digital Subscriptions",
                frequency = RecurrenceFrequency.MONTHLY,
                startDate = now,
                nextRunDate = now + (5 * dayMs),
                fromAccountId = ID_VISA_TRY,
                toAccountId = ID_SUBSCRIPTIONS,
                amountCents = 34990L,
                currencyCode = "TRY",
                note = if (isTr) "Aylık abonelikler" else "Monthly subscriptions"
            )
        )
    }
}
