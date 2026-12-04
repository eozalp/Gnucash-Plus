package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ai.LlmPromptAndParser
import com.example.model.Account
import com.example.model.AccountType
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
        assertEquals("GnuCash Pocket", appName)
    }

    @Test
    fun `llm parser parses markdown fenced single Turkish proposal`() {
        val raw = """
            ```json
            {
              "title": "Migros Market",
              "amount": "1.250,50 TL",
              "currency": "TL",
              "fromAccountId": "acc_card_try",
              "toAccountId": "acc_market",
              "note": "Haftalık mutfak",
              "confidence": 0.94,
              "reasoning": "Kredi kartından market harcaması."
            }
            ```
        """.trimIndent()

        val proposals = LlmPromptAndParser.parseProposals(
            rawLlmOutput = raw,
            sourceMemoId = "m1",
            sourceText = "Migros'tan kredi kartı ile 1250.50 TL alışveriş",
            accounts = sampleAccounts,
            defaultCurrency = "TRY"
        )

        assertEquals(1, proposals.size)
        val p = proposals.first()
        assertEquals("Migros Market", p.title)
        assertEquals(125050L, p.amountCents)
        assertEquals("TRY", p.currencyCode)
        assertEquals("acc_card_try", p.fromAccountId)
        assertEquals("acc_market", p.toAccountId)
        assertTrue(p.confidence > 0.9f)
    }

    @Test
    fun `llm parser parses multi-transaction JSON array and resolves account names`() {
        val raw = """
            [
              {
                "title": "Kahve",
                "amount": 180,
                "currency": "TRY",
                "fromAccount": "Cüzdan (TL)",
                "toAccount": "Restoran & Kafe",
                "reasoning": "Nakit kafe harcaması"
              },
              {
                "title": "Dolar Alımı",
                "amount": 100.00,
                "currency": "dolar",
                "fromAccountId": "acc_cash_try",
                "toAccountId": "acc_usd_bank",
                "reasoning": "TL'den USD hesabına transfer"
              }
            ]
        """.trimIndent()

        val proposals = LlmPromptAndParser.parseProposals(
            rawLlmOutput = raw,
            sourceMemoId = "m2",
            sourceText = "180 TL kahve içtim ve 100 dolar aldım",
            accounts = sampleAccounts,
            defaultCurrency = "TRY"
        )

        assertEquals(2, proposals.size)
        assertEquals("acc_cash_try", proposals[0].fromAccountId)
        assertEquals("acc_cafe", proposals[0].toAccountId)
        assertEquals(18000L, proposals[0].amountCents)

        assertEquals("USD", proposals[1].currencyCode)
        assertEquals("acc_cash_try", proposals[1].fromAccountId)
        assertEquals("acc_usd_bank", proposals[1].toAccountId)
        assertEquals(10000L, proposals[1].amountCents)
    }
}
