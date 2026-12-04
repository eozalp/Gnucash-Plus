package com.example

import com.example.ai.LlmPromptAndParser
import com.example.model.Account
import com.example.model.AccountType
import com.example.model.BalanceSide
import com.example.model.Split
import com.example.model.SplitType
import com.example.model.SupportedCurrencies
import com.example.model.TransactionWithSplits
import com.example.ui.i18n.AppLanguage
import com.example.ui.util.CurrencyUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun llmPromptBuilder_embedsChartOfAccountsAndLanguage() {
        val accounts = listOf(
            Account(id = "acc_root", name = "Varlıklar", type = AccountType.ASSET, isPlaceholder = true),
            Account(id = "acc_cash", name = "Cüzdan (TL)", type = AccountType.ASSET, currency = "TRY"),
            Account(id = "acc_market", name = "Market", type = AccountType.EXPENSE, currency = "TRY")
        )
        val prompt = LlmPromptAndParser.buildPrompt(
            memoText = "Migros'tan 450 TL market alışverişi yaptım",
            accounts = accounts,
            language = AppLanguage.TURKISH,
            defaultCurrency = "TRY"
        )
        assertTrue(prompt.contains("acc_cash"))
        assertTrue(prompt.contains("acc_market"))
        assertFalse(prompt.contains("acc_root"))
        assertTrue(prompt.contains("Turkish"))
        assertTrue(prompt.contains("Migros"))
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
    fun huggingFaceCatalog_hasTurkishModelsWithValidHttpsUrls() {
        val models = com.example.ai.HuggingFaceModelCatalog.MODELS
        assertTrue(models.isNotEmpty())
        assertTrue(models.any { !it.requiresHfLicense && it.directDownloadUrl != null })
        assertTrue(models.all { it.repoUrl.startsWith("https://huggingface.co/") })
        assertTrue(models.any { it.fileName.endsWith(".litertlm") })
        assertTrue(models.any { it.fileName.endsWith(".task") })
    }

    @Test
    fun modelFileInspector_detectsFormatsAndRejectsInvalidFiles() {
        val validSize = 20L * 1024L * 1024L

        // 1. LiteRT-LM magic header
        val litert = com.example.ai.ModelFileInspector.inspectHeader(
            fileName = "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
            sizeBytes = validSize,
            headerBytes = "LITERTLM\u0001\u0000\u0000\u0000".toByteArray(Charsets.US_ASCII)
        )
        assertTrue(litert is com.example.ai.ModelInspectionResult.Valid)
        assertEquals(
            com.example.ai.DetectedModelFormat.LITERT_LM,
            (litert as com.example.ai.ModelInspectionResult.Valid).format
        )

        // 2. MediaPipe .task ZIP header
        val taskZip = com.example.ai.ModelFileInspector.inspectHeader(
            fileName = "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv1280.task",
            sizeBytes = validSize,
            headerBytes = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00)
        )
        assertTrue(taskZip is com.example.ai.ModelInspectionResult.Valid)
        assertEquals(
            com.example.ai.DetectedModelFormat.MEDIAPIPE_TASK,
            (taskZip as com.example.ai.ModelInspectionResult.Valid).format
        )

        // 2b. MediaPipe .task.part temp file with FlatBuffer-first header (non-PK, non-TFL3)
        val taskPartFlatBuffer = com.example.ai.ModelFileInspector.inspectHeader(
            fileName = "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv1280__1_.task.part",
            sizeBytes = validSize,
            headerBytes = byteArrayOf(0x18, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00)
        )
        assertTrue(taskPartFlatBuffer is com.example.ai.ModelInspectionResult.Valid)
        assertEquals(
            com.example.ai.DetectedModelFormat.MEDIAPIPE_TASK,
            (taskPartFlatBuffer as com.example.ai.ModelInspectionResult.Valid).format
        )

        // 3. Rejects GGUF
        val gguf = com.example.ai.ModelFileInspector.inspectHeader(
            fileName = "qwen2.5-1.5b-q4_k_m.gguf",
            sizeBytes = validSize,
            headerBytes = "GGUF\u0003\u0000\u0000\u0000".toByteArray(Charsets.US_ASCII)
        )
        assertTrue(gguf is com.example.ai.ModelInspectionResult.Invalid)

        // 4. Rejects HTML error page from gated/blob HF link
        val html = com.example.ai.ModelFileInspector.inspectHeader(
            fileName = "gemma3-1b-it-int4.task",
            sizeBytes = 42_000L,
            headerBytes = "<!DOCTYPE html><html><body>401 Unauthorized</body></html>".toByteArray(Charsets.US_ASCII)
        )
        assertTrue(html is com.example.ai.ModelInspectionResult.Invalid)

        // 5. Rejects Git LFS pointer stub
        val lfsStub = com.example.ai.ModelFileInspector.inspectHeader(
            fileName = "model.litertlm",
            sizeBytes = 134L,
            headerBytes = "version https://git-lfs.github.com/spec/v1\noid sha256:abc".toByteArray(Charsets.US_ASCII)
        )
        assertTrue(lfsStub is com.example.ai.ModelInspectionResult.Invalid)

        // 6. Rejects tiny/truncated download
        val truncated = com.example.ai.ModelFileInspector.inspectHeader(
            fileName = "model.litertlm",
            sizeBytes = 512_000L,
            headerBytes = "LITERTLM\u0001\u0000\u0000\u0000".toByteArray(Charsets.US_ASCII)
        )
        assertTrue(truncated is com.example.ai.ModelInspectionResult.Invalid)

        // 7. Rejects regular .zip / .apk archives even if they have ZIP magic bytes and large size
        val apkZip = com.example.ai.ModelFileInspector.inspectHeader(
            fileName = "gnucash-pocket-debug-apk__2_.zip",
            sizeBytes = 30L * 1024L * 1024L,
            headerBytes = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00)
        )
        assertTrue(apkZip is com.example.ai.ModelInspectionResult.Invalid)
    }

    @Test
    fun localLlmEngine_normalizesHuggingFaceUrls() {
        assertEquals(
            "https://huggingface.co/litert-community/Gemma3-1B-IT/resolve/main/gemma3-1b-it-int4.litertlm",
            com.example.ai.LocalLlmEngine.normalizeHuggingFaceUrl(
                "https://huggingface.co/litert-community/Gemma3-1B-IT/blob/main/gemma3-1b-it-int4.litertlm"
            )
        )
        assertEquals(
            "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/model.litertlm",
            com.example.ai.LocalLlmEngine.normalizeHuggingFaceUrl(
                "litert-community/Qwen2.5-1.5B-Instruct/model.litertlm"
            )
        )
    }

    @Test
    fun llmParser_handlesMessySmallModelOutputs() {
        val accounts = listOf(
            Account(id = "acc_cash_try", name = "Cüzdan (TL)", type = AccountType.ASSET, currency = "TRY"),
            Account(id = "acc_card_try", name = "Kredi Kartı", type = AccountType.LIABILITY, currency = "TRY"),
            Account(id = "acc_exp_market", name = "Market ve Gıda", type = AccountType.EXPENSE, currency = "TRY")
        )

        // 1. Truncated JSON (hit ekv1280 token ceiling before closing quote & brace)
        val truncatedRaw = """
            ```json
            {"title": "Ekmek", "amount": 500, "currency": "TRY", "fromAccountId": "acc_cash_try", "toAccountId": "acc_exp_market", "reasoning": "Fırından ekmek alı
        """.trimIndent()
        val p1 = LlmPromptAndParser.parseProposals(truncatedRaw, "m1", "500 lira ekmek", accounts, "TRY")
        assertEquals(1, p1.size)
        assertEquals("Ekmek", p1.first().title)
        assertEquals(50000L, p1.first().amountCents)
        assertEquals("acc_cash_try", p1.first().fromAccountId)
        assertEquals("acc_exp_market", p1.first().toAccountId)

        // 2. <think> block + trailing comma + single quotes + trailing prose containing braces
        val thinkAndTrailing = """
            <think>User spent 500 lira on bread.</think>
            Here is the transaction:
            {'title': 'Ekmek Alışverişi', 'amount': '500 lira', 'currency': 'TL', 'fromAccountId': 'Cüzdan (TL)', 'toAccountId': 'Market',}
            Note: {bread purchase}
        """.trimIndent()
        val p2 = LlmPromptAndParser.parseProposals(thinkAndTrailing, "m2", "500 lira ekmek", accounts, "TRY")
        assertEquals(1, p2.size)
        assertEquals(50000L, p2.first().amountCents)
        assertEquals("TRY", p2.first().currencyCode)
        assertEquals("acc_cash_try", p2.first().fromAccountId)
        assertEquals("acc_exp_market", p2.first().toAccountId)

        // 3. Key-value / YAML-style output from a small 1B model
        val yamlStyle = """
            title: Ekmek
            amount: 500 TL
            currency: TRY
            fromAccountId: acc_cash_try
            toAccountId: acc_exp_market
        """.trimIndent()
        val p3 = LlmPromptAndParser.parseProposals(yamlStyle, "m3", "500 lira ekmek", accounts, "TRY")
        assertEquals(1, p3.size)
        assertEquals("Ekmek", p3.first().title)
        assertEquals(50000L, p3.first().amountCents)
        assertEquals("acc_exp_market", p3.first().toAccountId)
    }
}
