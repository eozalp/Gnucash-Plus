package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ai.ParseInputStyle
import com.example.ai.SmartLedgerParser
import com.example.model.Account
import com.example.model.AccountType
import com.example.ui.i18n.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private val sampleAccounts = listOf(
        Account(id = "acc_cash_try", name = "Cüzdan (TL)", type = AccountType.ASSET, currency = "TRY"),
        Account(id = "acc_card_try", name = "Kredi Kartı", type = AccountType.LIABILITY, currency = "TRY"),
        Account(id = "acc_usd_bank", name = "Dolar Hesabı", type = AccountType.ASSET, currency = "USD"),
        Account(id = "acc_market", name = "Market", type = AccountType.EXPENSE, currency = "TRY"),
        Account(id = "acc_cafe", name = "Restoran & Kafe", type = AccountType.EXPENSE, currency = "TRY")
    )

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("GnuCash Pocket Plus", appName)
    }

    @Test
    fun `smart parser handles shorthand arrow syntax with note`() {
        val result = SmartLedgerParser.parse(
            memoId = "m1",
            text = "kredi kartı -> market 1250.50 TL // Haftalık mutfak",
            accounts = sampleAccounts,
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH
        )

        assertTrue(result.isSuccess)
        assertEquals(ParseInputStyle.SHORTHAND_SYNTAX, result.style)
        assertEquals(1, result.proposals.size)
        val p = result.proposals.first()
        assertEquals(125050L, p.amountCents)
        assertEquals("TRY", p.currencyCode)
        assertEquals("acc_card_try", p.fromAccountId)
        assertEquals("acc_market", p.toAccountId)
        assertEquals("Haftalık mutfak", p.note)
        assertTrue(p.confidence >= 0.85f)
    }

    @Test
    fun `smart parser parses multi-item Turkish note with currency detection`() {
        val result = SmartLedgerParser.parse(
            memoId = "m2",
            text = "@cüzdan 180 TL kahve + 450 TL market",
            accounts = sampleAccounts,
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH
        )

        assertTrue(result.isSuccess)
        assertEquals(2, result.proposals.size)
        assertEquals("acc_cash_try", result.proposals[0].fromAccountId)
        assertEquals("acc_cafe", result.proposals[0].toAccountId)
        assertEquals(18000L, result.proposals[0].amountCents)

        assertEquals("acc_cash_try", result.proposals[1].fromAccountId)
        assertEquals("acc_market", result.proposals[1].toAccountId)
        assertEquals(45000L, result.proposals[1].amountCents)
    }
}
