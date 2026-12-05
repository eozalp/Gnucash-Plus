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
        val ctx = LlmPromptAndParser.buildPromptContext(
            memoText = "Migros'tan 450 TL market alışverişi yaptım",
            accounts = accounts,
            language = AppLanguage.TURKISH,
            defaultCurrency = "TRY",
            maxModelTokens = 1280
        )
        assertTrue(ctx.prompt.contains("Cüzdan (TL)"))
        assertTrue(ctx.prompt.contains("Market"))
        assertFalse(ctx.prompt.contains("Varlıklar"))
        assertTrue(ctx.prompt.contains("Lang:TR"))
        assertTrue(ctx.prompt.contains("Migros"))
        assertEquals(2, ctx.indexToAccount.size)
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

        // 4. Exact MediaPipe Qwen2.5-1.5B escaped output (literal \n and \" + Turkish thousands dot 50.000 + copied "Market" title)
        val escapedMediaPipeRaw = "```json\\n{\\n  \\\"title\\\": \\\"Market\\\",\\n  \\\"amount\\\": 50.000,\\n  \\\"currency\\\": \\\"TRY\\\",\\n  \\\"from\\\": 1,\\n  \\\"to\\\": 6,\\n  \\\"note\\\": \\\"50.000 lira nakit ile gümüş erkek yüzük\\\",\\n  \\\"reasoning\\\": \\\"Cash expense\\\"\\n}\\n```"
        val indexMap = mapOf(1 to accounts[0], 6 to accounts[2])
        val p4 = LlmPromptAndParser.parseProposals(
            rawLlmOutput = escapedMediaPipeRaw,
            sourceMemoId = "m4",
            sourceText = "50.000 lira nakit ile gümüş erkek yüzük",
            accounts = accounts,
            defaultCurrency = "TRY",
            indexToAccount = indexMap
        )
        assertEquals(1, p4.size)
        assertEquals("Gümüş erkek yüzük", p4.first().title)
        assertEquals(5_000_000L, p4.first().amountCents) // 50,000.00 TRY, not 50.00!
        assertEquals("TRY", p4.first().currencyCode)
        assertEquals("acc_cash_try", p4.first().fromAccountId)
        assertEquals("acc_exp_market", p4.first().toAccountId)
    }

    @Test
    fun llmContextOptimizer_compresses500GuidAccountsAndResolvesAliases() {
        val cashGuid = "a1b2c3d4e5f60718293a4b5c6d7e8f90"
        val bakeryGuid = "f0e9d8c7b6a594837261504f3e2d1c0b"
        val accounts = mutableListOf<Account>()
        accounts.add(Account(id = cashGuid, name = "Cüzdan Nakit", type = AccountType.ASSET, currency = "TRY"))
        accounts.add(Account(id = bakeryGuid, name = "Fırın ve Market", type = AccountType.EXPENSE, currency = "TRY"))
        for (i in 1..498) {
            val hexGuid = String.format(Locale.US, "%032x", i + 1000)
            val accType = if (i % 5 == 0) AccountType.ASSET else AccountType.EXPENSE
            accounts.add(Account(id = hexGuid, name = "Diğer Hesap $i", type = accType, currency = "TRY"))
        }

        val ctx = LlmPromptAndParser.buildPromptContext(
            memoText = "500 lira ekmek aldım nakit",
            accounts = accounts,
            language = AppLanguage.TURKISH,
            defaultCurrency = "TRY",
            maxModelTokens = 1280,
            accountUsageCounts = mapOf(cashGuid to 40, bakeryGuid to 15)
        )

        // Strict realistic Turkish BPE context bounds for ekv1280 (leaves >= 420 real tokens free for JSON output!)
        assertEquals(500, ctx.totalUsableAccounts)
        assertTrue("Selected accounts must stay safely bounded (got ${ctx.selectedAccountCount})", ctx.selectedAccountCount in 20..120)
        assertTrue("Prompt must stay <= 1520 chars for Turkish BPE (got ${ctx.prompt.length})", ctx.prompt.length <= 1520)
        assertTrue("Real BPE token estimate must leave >= 400 tokens free in ekv1280 (got ${ctx.estimatedPromptTokens})", ctx.estimatedPromptTokens <= 880)
        // Raw 32-char GUIDs and redundant default currency "(TRY)" must NOT bloat the prompt
        assertFalse(ctx.prompt.contains(cashGuid))
        assertFalse(ctx.prompt.contains(bakeryGuid))
        assertFalse(ctx.prompt.contains("(TRY)"))
        // Deterministic single-amount anchor hint should be injected
        assertTrue("Prompt should include Hint:amt=500 cur=TRY", ctx.prompt.contains("Hint:amt=500 cur=TRY"))

        // Both semantically relevant accounts must be selected
        val cashAlias = ctx.indexToAccount.entries.firstOrNull { it.value.id == cashGuid }?.key
        val bakeryAlias = ctx.indexToAccount.entries.firstOrNull { it.value.id == bakeryGuid }?.key
        assertTrue("Cash account must be in context", cashAlias != null)
        assertTrue("Bakery/Market account must be in context", bakeryAlias != null)

        // Verify compact JSON keys (amt, cur, why) + numeric alias resolve straight back to exact 32-char GUIDs
        val llmJson = """{"title":"Ekmek","amt":500,"cur":"TRY","from":$cashAlias,"to":$bakeryAlias,"why":"Nakit ekmek"}"""
        val proposals = LlmPromptAndParser.parseProposals(
            rawLlmOutput = llmJson,
            sourceMemoId = "memo_500",
            sourceText = "500 lira ekmek aldım nakit",
            accounts = accounts,
            defaultCurrency = "TRY",
            indexToAccount = ctx.indexToAccount
        )
        assertEquals(1, proposals.size)
        assertEquals(cashGuid, proposals.first().fromAccountId)
        assertEquals(bakeryGuid, proposals.first().toAccountId)
        assertEquals(50000L, proposals.first().amountCents)
        assertEquals("Nakit ekmek", proposals.first().reasoning)
    }

    @Test
    fun llmContextOptimizer_buildsHierarchyTreeIncludesSiblingsAndMatchesLedgerHistory() {
        val rootExp = Account(id = "p_exp", name = "500 Giderler", type = AccountType.EXPENSE, currency = "TRY", isPlaceholder = true)
        val personalFolder = Account(id = "p_pers", name = "Kişisel", type = AccountType.EXPENSE, parentId = "p_exp", currency = "TRY", isPlaceholder = true)
        val jewelryAcc = Account(id = "a_jewelry", name = "Aksesuar ve Takı", type = AccountType.EXPENSE, parentId = "p_pers", currency = "TRY")
        val clothingSibling = Account(id = "a_clothing", name = "Giyim", type = AccountType.EXPENSE, parentId = "p_pers", currency = "TRY")
        val obscureCustomAcc = Account(id = "a_special", name = "Özel Koleksiyon", type = AccountType.EXPENSE, parentId = "p_pers", currency = "TRY")
        val rootAsset = Account(id = "p_asset", name = "100 Varlıklar", type = AccountType.ASSET, currency = "TRY", isPlaceholder = true)
        val cashFolder = Account(id = "p_cash", name = "120 Para", type = AccountType.ASSET, parentId = "p_asset", currency = "TRY", isPlaceholder = true)
        val cashAcc = Account(id = "a_cash", name = "Ev Kasası", type = AccountType.ASSET, parentId = "p_cash", currency = "TRY")
        val usdAcc = Account(id = "a_usd", name = "Dolar Kasası", type = AccountType.ASSET, parentId = "p_cash", currency = "USD")

        val accounts = mutableListOf(rootExp, personalFolder, jewelryAcc, clothingSibling, obscureCustomAcc, rootAsset, cashFolder, cashAcc, usdAcc)
        // Add 35 filler accounts -> 40 usable accounts total (fits 100% FULL_TREE inside realistic 1450-char Turkish ekv1280 budget!)
        for (i in 1..35) {
            accounts.add(
                Account(
                    id = "filler_$i",
                    name = "Kalem $i",
                    type = AccountType.EXPENSE,
                    parentId = "p_exp",
                    currency = "TRY"
                )
            )
        }

        // 1. Small/medium book fits 100% FULL_TREE & strips numbered root prefixes like '100 Varlıklar' & '500 Giderler'
        val ctxTree = LlmPromptAndParser.buildPromptContext(
            memoText = "50.000 lira nakit ile gümüş erkek yüzük",
            accounts = accounts,
            language = AppLanguage.TURKISH,
            defaultCurrency = "TRY",
            maxModelTokens = 1280
        )
        assertEquals(com.example.ai.PromptCoverageMode.FULL_TREE, ctxTree.coverageMode)
        assertEquals(100, ctxTree.coveragePercent)
        assertFalse("Numbered root '100 Varlıklar' should be stripped to save tokens", ctxTree.prompt.contains("100 Varlıklar"))
        assertFalse("Numbered root '500 Giderler' should be stripped to save tokens", ctxTree.prompt.contains("500 Giderler"))
        assertTrue("Compact tree keeps 'Kişisel:'", ctxTree.prompt.contains("Kişisel:"))
        assertTrue("Compact tree keeps '120 Para:'", ctxTree.prompt.contains("120 Para:"))
        assertTrue("Foreign currency account keeps [USD] tag", ctxTree.prompt.contains("[USD]"))
        assertTrue("Single Turkish thousands number normalized in Hint", ctxTree.prompt.contains("Hint:amt=50000 cur=TRY"))
        assertTrue("Jewelry account present", ctxTree.indexToAccount.values.any { it.id == "a_jewelry" })
        assertTrue("Sibling branch account present", ctxTree.indexToAccount.values.any { it.id == "a_clothing" })
        assertTrue("Cash source account present", ctxTree.indexToAccount.values.any { it.id == "a_cash" })

        // 2. Verify HistoricalLedgerExample injects compact Hist: line
        val history = listOf(
            com.example.ai.HistoricalLedgerExample(
                title = "Atasay Gümüş Yüzük",
                fromAccountId = "a_cash",
                toAccountId = "a_special",
                currencyCode = "TRY"
            )
        )
        val ctxHistory = LlmPromptAndParser.buildPromptContext(
            memoText = "Atasay'dan 12.000 TL hediye aldım",
            accounts = accounts,
            language = AppLanguage.TURKISH,
            defaultCurrency = "TRY",
            maxModelTokens = 1280,
            historicalExamples = history
        )
        assertTrue("Should match at least 1 historical ledger transaction", ctxHistory.matchedHistoryCount >= 1)
        assertTrue("Prompt should inject compact Hist: section", ctxHistory.prompt.contains("Hist:"))
        assertTrue("Obscure account from past ledger must be present", ctxHistory.indexToAccount.values.any { it.id == "a_special" })
    }

    @Test
    fun llmTwoStageRouter_coversMassive350AccountTreeAndRepairsInvertedFlow() {
        val accounts = mutableListOf<Account>()
        val cashAcc = Account(id = "a_cash", name = "Cüzdan", type = AccountType.ASSET, currency = "TRY")
        accounts.add(cashAcc)

        // Create 18 distinct expense folders with ~19 leaves each (~343 accounts total > single-pass ekv1280)
        val secretFolder = Account(id = "f_ziynet", name = "Ziynet", type = AccountType.EXPENSE, isPlaceholder = true, currency = "TRY")
        val secretLeaf = Account(id = "a_gumus", name = "Erkek Aksesuar", type = AccountType.EXPENSE, parentId = "f_ziynet", currency = "TRY")
        accounts.add(secretFolder)
        accounts.add(secretLeaf)

        for (f in 1..18) {
            val folderId = "f_$f"
            accounts.add(Account(id = folderId, name = "Kategori Dalı $f", type = AccountType.EXPENSE, isPlaceholder = true, currency = "TRY"))
            for (l in 1..19) {
                accounts.add(
                    Account(
                        id = "leaf_${f}_$l",
                        name = "Alt Hesap ${f}_$l",
                        type = AccountType.EXPENSE,
                        parentId = folderId,
                        currency = "TRY"
                    )
                )
            }
        }

        assertTrue(
            "344-account book must trigger 2-stage coarse-to-fine routing on ekv1280",
            LlmPromptAndParser.shouldUseTwoStageRouting(accounts, "TRY", 1280)
        )

        // Stage 1: Branch Router includes the obscure "Ziynet" folder inside strict Turkish BPE budget
        val routerCtx = LlmPromptAndParser.buildBranchRouterContext(
            memoText = "50.000 lira nakit ile gümüş erkek yüzük",
            accounts = accounts,
            defaultCurrency = "TRY",
            maxModelTokens = 1280
        )
        assertTrue("Router prompt should stay compact (< 820 real tokens, got ${routerCtx.estimatedPromptTokens})", routerCtx.estimatedPromptTokens < 820)
        val ziynetBranchId = routerCtx.branchIdToFolderKey.entries.firstOrNull { it.value.contains("Ziynet") }?.key
        assertTrue("Obscure 'Ziynet' branch must be visible in Stage-1 router", ziynetBranchId != null)

        // Verify parseRoutedBranchKeys caps noisy outputs to at most 4 branches
        val noisyIds = routerCtx.branchIdToFolderKey.keys.take(10).joinToString(",")
        val cappedKeys = LlmPromptAndParser.parseRoutedBranchKeys("""{"b":[$noisyIds]}""", routerCtx.branchIdToFolderKey, maxPicked = 4)
        assertEquals(4, cappedKeys.size)

        // Simulate LLM picking Ziynet branch in Stage 1
        val routedKeys = LlmPromptAndParser.parseRoutedBranchKeys("""{"b":[$ziynetBranchId]}""", routerCtx.branchIdToFolderKey)
        assertTrue(routedKeys.any { it.contains("Ziynet") })

        // Stage 2: Leaf grounding stays laser-focused (<= 34 accounts, <= 1500 chars) so ekv1280 NEVER truncates!
        val leafCtx = LlmPromptAndParser.buildPromptContext(
            memoText = "50.000 lira nakit ile gümüş erkek yüzük",
            accounts = accounts,
            language = AppLanguage.TURKISH,
            defaultCurrency = "TRY",
            maxModelTokens = 1280,
            prioritizedFolderKeys = routedKeys
        )
        assertEquals(com.example.ai.PromptCoverageMode.ROUTED_TWO_STAGE, leafCtx.coverageMode)
        assertTrue("Stage-2 must stay focused <= 34 accounts (got ${leafCtx.selectedAccountCount})", leafCtx.selectedAccountCount <= 34)
        assertTrue("Stage-2 prompt must stay <= 1500 chars for ekv1280 (got ${leafCtx.prompt.length})", leafCtx.prompt.length <= 1500)
        val cashIdx = leafCtx.indexToAccount.entries.first { it.value.id == "a_cash" }.key
        val leafIdx = leafCtx.indexToAccount.entries.first { it.value.id == "a_gumus" }.key

        // Verify flow-direction sanity repair when a 1.5B model accidentally swaps from/to on an expense
        val invertedJson = """{"title":"Gümüş erkek yüzük","amt":50000,"cur":"TRY","from":$leafIdx,"to":$cashIdx,"why":"Nakit"}"""
        val repaired = LlmPromptAndParser.parseProposals(
            rawLlmOutput = invertedJson,
            sourceMemoId = "m_inv",
            sourceText = "50.000 lira nakit ile gümüş erkek yüzük",
            accounts = accounts,
            defaultCurrency = "TRY",
            indexToAccount = leafCtx.indexToAccount
        )
        assertEquals(1, repaired.size)
        assertEquals("a_cash", repaired.first().fromAccountId)
        assertEquals("a_gumus", repaired.first().toAccountId)
        assertEquals(5_000_000L, repaired.first().amountCents)
    }

    @Test
    fun llmMultiItemMemo_splitsSharedContextClausesBuildsArrayPromptAndParsesMultipleWidgets() {
        val exactMemo = "hepsi nakit ile alındı. 3000 gümüş erkek yüzük 4000 gümüş kolye 400 bijuteri yüzük"
        val analysis = LlmPromptAndParser.analyzeMultiItemMemo(exactMemo)
        assertTrue("Must detect multi-item memo", analysis.isMultiItem)
        assertFalse("Independent items should not be flagged as split-payment", analysis.isSplitPayment)
        assertEquals(listOf(3000.0, 4000.0, 400.0), analysis.itemAmounts)
        assertEquals(3, analysis.subMemoClauses.size)
        assertTrue(analysis.subMemoClauses[0].contains("hepsi nakit") && analysis.subMemoClauses[0].contains("3000 gümüş erkek yüzük"))
        assertTrue(analysis.subMemoClauses[1].contains("hepsi nakit") && analysis.subMemoClauses[1].contains("4000 gümüş kolye"))
        assertTrue(analysis.subMemoClauses[2].contains("hepsi nakit") && analysis.subMemoClauses[2].contains("400 bijuteri yüzük"))

        // Split payment (total == sum of legs) -> 2 legs, not 3!
        val splitAnalysis = LlmPromptAndParser.analyzeMultiItemMemo("5000 TL yüzük aldım, 3000 nakit 2000 kredi kartı")
        assertTrue(splitAnalysis.isMultiItem)
        assertTrue(splitAnalysis.isSplitPayment)
        assertEquals(listOf(3000.0, 2000.0), splitAnalysis.itemAmounts)
        assertEquals(2, splitAnalysis.subMemoClauses.size)

        // Quantity word ('3 adet') must NOT trigger false multi-item split!
        val qtyAnalysis = LlmPromptAndParser.analyzeMultiItemMemo("3 adet gümüş yüzük 5000 lira nakit")
        assertFalse("Quantity '3 adet' should not split into 2 items", qtyAnalysis.isMultiItem)
        assertEquals(listOf(5000.0), qtyAnalysis.itemAmounts)

        // Verify prompt switches to explicit JSON ARRAY schema starting with '['
        val accounts = listOf(
            Account(id = "acc_cash", name = "Kasa Nakit", type = AccountType.ASSET, currency = "TRY"),
            Account(id = "acc_ring", name = "Erkek Yüzük", type = AccountType.ASSET, currency = "TRY"),
            Account(id = "acc_neck", name = "Gümüş Kolye", type = AccountType.ASSET, currency = "TRY"),
            Account(id = "acc_bij", name = "Bijuteri", type = AccountType.ASSET, currency = "TRY")
        )
        val promptCtx = LlmPromptAndParser.buildPromptContext(
            memoText = exactMemo,
            accounts = accounts,
            language = AppLanguage.TURKISH,
            defaultCurrency = "TRY",
            maxModelTokens = 1280
        )
        assertTrue("Multi-item prompt must demand JSON ARRAY", promptCtx.prompt.contains("JSON ARRAY of 3"))
        assertTrue("Multi-item prompt must instruct starting with '['", promptCtx.prompt.contains("Start directly with ["))
        assertTrue("Multi-item prompt must include normalized ItemAmts hint", promptCtx.prompt.contains("Hint:ItemAmts=[3000,4000,400] cur=TRY"))

        // Verify 3-element JSON array parses into 3 balanced Confirm Widgets totaling 7400 TRY
        val cashIdx = promptCtx.indexToAccount.entries.first { it.value.id == "acc_cash" }.key
        val ringIdx = promptCtx.indexToAccount.entries.first { it.value.id == "acc_ring" }.key
        val neckIdx = promptCtx.indexToAccount.entries.first { it.value.id == "acc_neck" }.key
        val bijIdx = promptCtx.indexToAccount.entries.first { it.value.id == "acc_bij" }.key
        val rawArray = """[{"title":"Gümüş erkek yüzük","amt":3000,"cur":"TRY","from":$cashIdx,"to":$ringIdx,"why":"Nakit"},{"title":"Gümüş kolye","amt":4000,"cur":"TRY","from":$cashIdx,"to":$neckIdx,"why":"Nakit"},{"title":"Bijuteri yüzük","amt":400,"cur":"TRY","from":$cashIdx,"to":$bijIdx,"why":"Nakit"}]"""
        val widgets = LlmPromptAndParser.parseProposals(
            rawLlmOutput = rawArray,
            sourceMemoId = "memo_multi",
            sourceText = exactMemo,
            accounts = accounts,
            defaultCurrency = "TRY",
            indexToAccount = promptCtx.indexToAccount
        )
        assertEquals(3, widgets.size)
        assertEquals(740_000L, widgets.sumOf { it.amountCents })
        assertTrue(widgets.all { it.fromAccountId == "acc_cash" })
        assertEquals(listOf("acc_ring", "acc_neck", "acc_bij"), widgets.map { it.toAccountId })
    }

    @Test
    fun llmActionScopeMatrix_prunesImpossibleTypesPartitionsFromToAndEnforcesFlow() {
        // Mirror a real Turkish business/jewelry Chart of Accounts (ANADOSYAv11-style)
        val pAsset = Account(id = "p_100", name = "100 Varlıklar", type = AccountType.ASSET, isPlaceholder = true)
        val pMal = Account(id = "p_110", name = "110 Mal", type = AccountType.ASSET, parentId = "p_100", isPlaceholder = true)
        val pGumus = Account(id = "p_gumus", name = "Gümüş Ürünler", type = AccountType.ASSET, parentId = "p_110", isPlaceholder = true)
        val pPara = Account(id = "p_120", name = "120 Para", type = AccountType.ASSET, parentId = "p_100", isPlaceholder = true)
        val pRec = Account(id = "p_rec", name = "@RECEIVABLE", type = AccountType.ASSET, parentId = "p_100", isPlaceholder = true)
        val pInc = Account(id = "p_300", name = "300 Gelirler", type = AccountType.INCOME, isPlaceholder = true)
        val pLiab = Account(id = "p_400", name = "400 Borçlar", type = AccountType.LIABILITY, isPlaceholder = true)
        val pExp = Account(id = "p_500", name = "500 Giderler", type = AccountType.EXPENSE, isPlaceholder = true)
        val pEq = Account(id = "p_600", name = "600 Sermaye Girişi", type = AccountType.EQUITY, isPlaceholder = true)

        val accRing = Account(id = "a_ring", name = "Erkek Yüzük", type = AccountType.ASSET, parentId = "p_gumus")
        val accCash = Account(id = "a_cash", name = "TL Kasa", type = AccountType.ASSET, parentId = "p_120")
        val accBank = Account(id = "a_bank", name = "Garanti Banka", type = AccountType.ASSET, parentId = "p_120")
        val accCustomer = Account(id = "a_cust", name = "Müşteri Ahmet", type = AccountType.ASSET, parentId = "p_rec")
        val accSales = Account(id = "a_sales", name = "Gümüş Satış Geliri", type = AccountType.INCOME, parentId = "p_300")
        val accCard = Account(id = "a_card", name = "Garanti Kredi Kartı", type = AccountType.LIABILITY, parentId = "p_400")
        val accSupplier = Account(id = "a_sup", name = "@PAYABLE Tedarikçi", type = AccountType.LIABILITY, parentId = "p_400")
        val accRent = Account(id = "a_rent", name = "Dükkan Kirası", type = AccountType.EXPENSE, parentId = "p_500")
        val accCapital = Account(id = "a_cap", name = "Kurucu Sermaye", type = AccountType.EQUITY, parentId = "p_600")

        val accounts = listOf(
            pAsset, pMal, pGumus, pPara, pRec, pInc, pLiab, pExp, pEq,
            accRing, accCash, accBank, accCustomer, accSales, accCard, accSupplier, accRent, accCapital
        )

        // 1. EXPENSE_OR_BUY: prunes INCOME, EQUITY, and @RECEIVABLE; partitions FROM (Para/Borç) vs TO (Mal/Gider)
        val buyMemo = "50.000 lira nakit ile gümüş erkek yüzük aldım"
        val buyCtx = LlmPromptAndParser.buildPromptContext(buyMemo, accounts, AppLanguage.TURKISH, "TRY", 1280)
        assertEquals(com.example.ai.FlowActionScope.EXPENSE_OR_BUY, buyCtx.actionScope)
        assertEquals(3, buyCtx.prunedAccountCount) // accCustomer, accSales, accCapital pruned!
        assertTrue(buyCtx.prompt.contains("FROM:"))
        assertTrue(buyCtx.prompt.contains("TO:"))
        assertTrue(buyCtx.prompt.contains("Pick from in FROM,to in TO."))
        assertFalse("INCOME must be pruned on purchase", buyCtx.prompt.contains("Gümüş Satış Geliri"))
        assertFalse("EQUITY must be pruned on purchase", buyCtx.prompt.contains("Kurucu Sermaye"))
        assertFalse("RECEIVABLE must be pruned on purchase", buyCtx.prompt.contains("Müşteri Ahmet"))
        val fromBlock = buyCtx.prompt.substringAfter("FROM:").substringBefore("TO:")
        val toBlock = buyCtx.prompt.substringAfter("TO:")
        assertTrue("Cash must be in FROM:", fromBlock.contains("TL Kasa"))
        assertTrue("Card/Payable must be in FROM:", fromBlock.contains("Garanti Kredi Kartı"))
        assertTrue("Inventory 'Erkek Yüzük' must be in TO:", toBlock.contains("Erkek Yüzük"))
        assertTrue("Expense 'Dükkan Kirası' must be in TO:", toBlock.contains("Dükkan Kirası"))

        // Also verify Stage-1 Router prunes INCOME/EQUITY/@RECEIVABLE before branching
        val buyRouter = LlmPromptAndParser.buildBranchRouterContext(buyMemo, accounts, "TRY", 1280)
        assertEquals(com.example.ai.FlowActionScope.EXPENSE_OR_BUY, buyRouter.actionScope)
        assertEquals(3, buyRouter.prunedAccountCount)
        assertFalse(buyRouter.prompt.contains("Kurucu Sermaye"))
        assertFalse(buyRouter.prompt.contains("Gümüş Satış Geliri"))

        // Auto-repair when small model inverts Inventory -> Cash on EXPENSE_OR_BUY
        val cashIdxBuy = buyCtx.indexToAccount.entries.first { it.value.id == "a_cash" }.key
        val ringIdxBuy = buyCtx.indexToAccount.entries.first { it.value.id == "a_ring" }.key
        val repairedInvBuy = LlmPromptAndParser.parseProposals(
            rawLlmOutput = """{"title":"Gümüş yüzük","amt":50000,"cur":"TRY","from":$ringIdxBuy,"to":$cashIdxBuy,"why":"Nakit"}""",
            sourceMemoId = "m_buy",
            sourceText = buyMemo,
            accounts = accounts,
            defaultCurrency = "TRY",
            indexToAccount = buyCtx.indexToAccount
        )
        assertEquals("a_cash", repairedInvBuy.first().fromAccountId)
        assertEquals("a_ring", repairedInvBuy.first().toAccountId)

        // 2. DEBT_PAYMENT: ONLY Liquid ASSET (FROM) -> LIABILITY (TO); prunes EXPENSE, INCOME, EQUITY, INVENTORY, RECEIVABLE!
        val debtMemo = "Garanti kredi kartı ekstresi 15.000 TL ödedim"
        val debtCtx = LlmPromptAndParser.buildPromptContext(debtMemo, accounts, AppLanguage.TURKISH, "TRY", 1280)
        assertEquals(com.example.ai.FlowActionScope.DEBT_PAYMENT, debtCtx.actionScope)
        assertEquals(5, debtCtx.prunedAccountCount)
        assertFalse(debtCtx.prompt.contains("Dükkan Kirası"))
        assertFalse(debtCtx.prompt.contains("Erkek Yüzük"))
        assertFalse(debtCtx.prompt.contains("Gümüş Satış Geliri"))
        val debtFrom = debtCtx.prompt.substringAfter("FROM:").substringBefore("TO:")
        val debtTo = debtCtx.prompt.substringAfter("TO:")
        assertTrue(debtFrom.contains("Garanti Banka"))
        assertTrue(debtTo.contains("Garanti Kredi Kartı"))
        val bankIdxDebt = debtCtx.indexToAccount.entries.first { it.value.id == "a_bank" }.key
        val cardIdxDebt = debtCtx.indexToAccount.entries.first { it.value.id == "a_card" }.key
        val repairedDebt = LlmPromptAndParser.parseProposals(
            rawLlmOutput = """{"title":"Ekstre","amt":15000,"cur":"TRY","from":$cardIdxDebt,"to":$bankIdxDebt,"why":"Ödeme"}""",
            sourceMemoId = "m_debt",
            sourceText = debtMemo,
            accounts = accounts,
            defaultCurrency = "TRY",
            indexToAccount = debtCtx.indexToAccount
        )
        assertEquals("a_bank", repairedDebt.first().fromAccountId)
        assertEquals("a_card", repairedDebt.first().toAccountId)

        // 3. INCOME_OR_SALE: prunes EXPENSE, LIABILITY, EQUITY; FROM={INCOME, INVENTORY} -> TO={LIQUID, RECEIVABLE}
        val saleMemo = "3000 TL gümüş kolye satışı nakit"
        val saleCtx = LlmPromptAndParser.buildPromptContext(saleMemo, accounts, AppLanguage.TURKISH, "TRY", 1280)
        assertEquals(com.example.ai.FlowActionScope.INCOME_OR_SALE, saleCtx.actionScope)
        assertEquals(4, saleCtx.prunedAccountCount)
        assertFalse(saleCtx.prompt.contains("Dükkan Kirası"))
        assertFalse(saleCtx.prompt.contains("Garanti Kredi Kartı"))
        assertFalse(saleCtx.prompt.contains("Kurucu Sermaye"))
        assertTrue(saleCtx.prompt.substringAfter("FROM:").substringBefore("TO:").contains("Gümüş Satış Geliri"))
        assertTrue(saleCtx.prompt.substringAfter("TO:").contains("TL Kasa"))

        // 4. COLLECTION: prunes EXPENSE, LIABILITY, EQUITY, INVENTORY; FROM={RECEIVABLE, INCOME} -> TO={LIQUID}
        val collMemo = "Müşteriden 12.000 TL tahsilat nakit"
        val collCtx = LlmPromptAndParser.buildPromptContext(collMemo, accounts, AppLanguage.TURKISH, "TRY", 1280)
        assertEquals(com.example.ai.FlowActionScope.COLLECTION, collCtx.actionScope)
        assertTrue(collCtx.prompt.substringAfter("FROM:").substringBefore("TO:").contains("Müşteri Ahmet"))
        assertTrue(collCtx.prompt.substringAfter("TO:").contains("TL Kasa"))

        // 5. TRANSFER: prunes EXPENSE, INCOME, EQUITY; uses shared ACCOUNTS: pool
        val trMemo = "Bankadan kasaya 20.000 TL çektim"
        val trCtx = LlmPromptAndParser.buildPromptContext(trMemo, accounts, AppLanguage.TURKISH, "TRY", 1280)
        assertEquals(com.example.ai.FlowActionScope.TRANSFER, trCtx.actionScope)
        assertEquals(3, trCtx.prunedAccountCount)
        assertTrue(trCtx.prompt.contains("ACCOUNTS:"))
        assertFalse(trCtx.prompt.contains("Dükkan Kirası"))
        assertFalse(trCtx.prompt.contains("Gümüş Satış Geliri"))

        // 6. EQUITY_FLOW: prunes EXPENSE, INCOME, LIABILITY
        val eqMemo = "100.000 TL sermaye girişi bankaya"
        val eqCtx = LlmPromptAndParser.buildPromptContext(eqMemo, accounts, AppLanguage.TURKISH, "TRY", 1280)
        assertEquals(com.example.ai.FlowActionScope.EQUITY_FLOW, eqCtx.actionScope)
        assertTrue(eqCtx.prompt.contains("Kurucu Sermaye"))
        assertFalse(eqCtx.prompt.contains("Dükkan Kirası"))
        assertFalse(eqCtx.prompt.contains("Garanti Kredi Kartı"))

        // 7. Bank-funded expense ("havale ile kira ödedim") stays EXPENSE_OR_BUY so Kira expense is NEVER pruned!
        val wireRentMemo = "Havale ile 18.000 TL kira ödedim"
        val wireRentCtx = LlmPromptAndParser.buildPromptContext(wireRentMemo, accounts, AppLanguage.TURKISH, "TRY", 1280)
        assertEquals(com.example.ai.FlowActionScope.EXPENSE_OR_BUY, wireRentCtx.actionScope)
        assertTrue("Kira expense must remain in TO:", wireRentCtx.prompt.substringAfter("TO:").contains("Dükkan Kirası"))
    }

    @Test
    fun llmMixedPaymentSources_splitsGroupsGuardsParentsAndSanitizesPlaceholders() {
        val exactMemo = "nakit ile 700 gümüş yüzük 800 bijuteri kolye, banka ile 600 Kehribar kolye 700 yemek"
        val analysis = LlmPromptAndParser.analyzeMultiItemMemo(exactMemo)
        assertTrue(analysis.isMultiItem)
        assertTrue("Must detect mixed payment sources (nakit vs banka)", analysis.hasMixedPaymentSources)
        assertEquals(listOf(700.0, 800.0, 600.0, 700.0), analysis.itemAmounts)
        assertEquals(4, analysis.subMemoClauses.size)
        assertTrue(analysis.subMemoClauses[0].contains("nakit", ignoreCase = true) && analysis.subMemoClauses[0].contains("700 gümüş yüzük"))
        assertTrue(analysis.subMemoClauses[1].contains("nakit", ignoreCase = true) && analysis.subMemoClauses[1].contains("800 bijuteri kolye"))
        assertFalse("Clause 2 must NOT contain 'banka ile'", analysis.subMemoClauses[1].contains("banka", ignoreCase = true))
        assertTrue(analysis.subMemoClauses[2].contains("banka", ignoreCase = true) && analysis.subMemoClauses[2].contains("600 Kehribar kolye"))
        assertFalse("Clause 3 must NOT inherit 'nakit'", analysis.subMemoClauses[2].contains("nakit", ignoreCase = true))
        assertTrue(analysis.subMemoClauses[3].contains("banka", ignoreCase = true) && analysis.subMemoClauses[3].contains("700 yemek"))
        assertFalse("Clause 4 must NOT inherit 'nakit'", analysis.subMemoClauses[3].contains("nakit", ignoreCase = true))

        // Unpunctuated spoken version must ALSO switch payment context mid-stream cleanly
        val noCommaMemo = "nakit ile 700 gümüş yüzük 800 bijuteri kolye banka ile 600 Kehribar kolye 700 yemek"
        val noCommaAnalysis = LlmPromptAndParser.analyzeMultiItemMemo(noCommaMemo)
        assertEquals(4, noCommaAnalysis.subMemoClauses.size)
        assertTrue(noCommaAnalysis.hasMixedPaymentSources)
        assertTrue(noCommaAnalysis.subMemoClauses[2].contains("banka", ignoreCase = true))
        assertFalse(noCommaAnalysis.subMemoClauses[3].contains("nakit", ignoreCase = true))

        // Mirror user's exact GnuCash book where "110 Mal" is NOT marked placeholder even though it has children!
        val accPara = Account(id = "p_120", name = "120 Para", type = AccountType.ASSET, isPlaceholder = true)
        val accNakit = Account(id = "a_nakit", name = "# 121 Nakit##", type = AccountType.ASSET, parentId = "p_120")
        val accBanka = Account(id = "a_banka", name = "Garanti Banka", type = AccountType.ASSET, parentId = "p_120")
        val accMalParent = Account(id = "a_110_mal", name = "110 Mal", type = AccountType.ASSET, isPlaceholder = false)
        val accDemirbas = Account(id = "a_demirbas", name = "Demirbaş", type = AccountType.ASSET, parentId = "a_110_mal")
        val accGumus = Account(id = "a_gumus", name = "Gümüş Yüzük", type = AccountType.ASSET, parentId = "a_110_mal")
        val accBijuteri = Account(id = "a_bijuteri", name = "Bijuteri", type = AccountType.ASSET, parentId = "a_110_mal")
        val accKehribar = Account(id = "a_kehribar", name = "Kehribar", type = AccountType.ASSET, parentId = "a_110_mal")
        val accYemek = Account(id = "a_yemek", name = "Yemek", type = AccountType.EXPENSE)
        val accounts = listOf(accPara, accNakit, accBanka, accMalParent, accDemirbas, accGumus, accBijuteri, accKehribar, accYemek)

        // Prompt MUST NOT contain angle-bracket placeholders like <3w>, <id>, <item>
        val promptCtx = LlmPromptAndParser.buildPromptContext(analysis.subMemoClauses[2], accounts, AppLanguage.TURKISH, "TRY", 1280)
        assertFalse(promptCtx.prompt.contains("<3w>"))
        assertFalse(promptCtx.prompt.contains("<id>"))
        assertFalse(promptCtx.prompt.contains("<item>"))

        // Simulate worst-case noisy 1.5B outputs (echoed <3w>, "nakit ile" title, wrong parent "110 Mal", wrong Cash on "banka ile")
        val malIdx = promptCtx.indexToAccount.entries.first { it.value.id == "a_110_mal" }.key
        val nakitIdx = promptCtx.indexToAccount.entries.first { it.value.id == "a_nakit" }.key

        val p1 = LlmPromptAndParser.parseProposals(
            rawLlmOutput = """{"title":"Gümüş yüzük","amt":700,"cur":"TRY","from":"<id>","to":"<id>","why":"<3w>"}""",
            sourceMemoId = "m1", sourceText = analysis.subMemoClauses[0], accounts = accounts, defaultCurrency = "TRY", indexToAccount = promptCtx.indexToAccount
        ).first()
        assertEquals("Gümüş yüzük", p1.title)
        assertEquals("", p1.reasoning)
        assertEquals("a_nakit", p1.fromAccountId)
        assertEquals("a_gumus", p1.toAccountId)

        val p2 = LlmPromptAndParser.parseProposals(
            rawLlmOutput = """{"title":"nakit ile","amt":800,"cur":"TRY","from":$nakitIdx,"to":$malIdx,"why":"banka ile"}""",
            sourceMemoId = "m1", sourceText = analysis.subMemoClauses[1], accounts = accounts, defaultCurrency = "TRY", indexToAccount = promptCtx.indexToAccount
        ).first()
        assertEquals("Bijuteri kolye", p2.title)
        assertEquals("", p2.reasoning)
        assertEquals("a_nakit", p2.fromAccountId)
        assertEquals("a_bijuteri", p2.toAccountId)

        val p3 = LlmPromptAndParser.parseProposals(
            rawLlmOutput = """{"title":"Kehribar kolye","amt":600,"cur":"TRY","from":$nakitIdx,"to":$malIdx,"why":"<3w>"}""",
            sourceMemoId = "m1", sourceText = analysis.subMemoClauses[2], accounts = accounts, defaultCurrency = "TRY", indexToAccount = promptCtx.indexToAccount
        ).first()
        assertEquals("Kehribar kolye", p3.title)
        assertEquals("", p3.reasoning)
        assertEquals("a_banka", p3.fromAccountId)
        assertEquals("a_kehribar", p3.toAccountId)

        val p4 = LlmPromptAndParser.parseProposals(
            rawLlmOutput = """{"title":"Nakit ile. 700 yemek","amt":700,"cur":"TRY","from":$nakitIdx,"to":$malIdx,"why":"Nakit ile. 700 yemek"}""",
            sourceMemoId = "m1", sourceText = analysis.subMemoClauses[3], accounts = accounts, defaultCurrency = "TRY", indexToAccount = promptCtx.indexToAccount
        ).first()
        assertEquals("Yemek", p4.title)
        assertEquals("a_banka", p4.fromAccountId)
        assertEquals("a_yemek", p4.toAccountId)
        assertEquals(280_000L, p1.amountCents + p2.amountCents + p3.amountCents + p4.amountCents)
    }

    @Test
    fun llmUniversalLedger_learnsBehavioralRolesDeepNestingAndEverydaySplitSpeech() {
        // 1. Completely non-jewelry multi-domain chart: Auto workshop + Bakery + Neo-bank ("Revolut") + 8-level nesting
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
        val spareParts = Account(id = "a_parts", name = "Yedek Parça", type = AccountType.ASSET, currency = "TRY")
        val card = Account(id = "a_card", name = "Corporate Visa", type = AccountType.LIABILITY, currency = "TRY")
        val electric = Account(id = "a_elec", name = "Elektrik Faturası", type = AccountType.EXPENSE, currency = "TRY")
        val accounts = listOf(l1, l2, l3, l4, l5, l6, l7, motorOil, revolut, cashBox, spareParts, card, electric)

        // Behavioral history learned from the user's own ledger (Revolut pays out often; Motor Oil & Spare Parts receive inflows)
        val flowRoles = mapOf(
            "a_revolut" to (42 to 5),
            "a_oil" to (1 to 18),
            "a_parts" to (0 to 24)
        )

        // Deep 8-level path must NOT be truncated at depth 6, and compact display preserves deepest folders
        val fullPath = LlmPromptAndParser.buildAncestorFolderPath(motorOil, accounts.associateBy { it.id })
        assertEquals("Operations>Workshop>Bay2>Drivetrain>Lubricants>Synthetic>HeavyDuty", fullPath)
        val displayFolder = LlmPromptAndParser.compactDisplayFolder(fullPath, 26)
        assertTrue("Expected tail-preserving folder, got: $displayFolder", displayFolder.endsWith("Synthetic>HeavyDuty"))

        // Prompt partitions Revolut (custom name!) into FROM: and Motor Yağı / Yedek Parça into TO: purely from ledger behavior
        val ctx = LlmPromptAndParser.buildPromptContext(
            memoText = "banka ile 4500 motor yağı",
            accounts = accounts,
            language = AppLanguage.TURKISH,
            defaultCurrency = "TRY",
            maxModelTokens = 1280,
            accountFlowRoles = flowRoles
        )
        val fromPart = ctx.prompt.substringAfter("FROM:").substringBefore("TO:")
        val toPart = ctx.prompt.substringAfter("TO:")
        assertTrue("Expected behavioral liquid Revolut in FROM:, got:\n$fromPart", fromPart.contains("Revolut"))
        assertTrue("Expected Motor Yağı in TO:, got:\n$toPart", toPart.contains("Motor Yağı"))
        assertTrue("Expected Yedek Parça in TO:, got:\n$toPart", toPart.contains("Yedek Parça"))

        // Payment-cue guard upgrades Cash -> behavioral digital liquid Revolut when memo says "banka ile"
        val cashIdx = ctx.indexToAccount.entries.first { it.value.id == "a_cash" }.key
        val oilIdx = ctx.indexToAccount.entries.first { it.value.id == "a_oil" }.key
        val parsed = LlmPromptAndParser.parseProposals(
            rawLlmOutput = """{"title":"Motor Yağı","amt":4500,"cur":"TRY","from":$cashIdx,"to":$oilIdx}""",
            sourceMemoId = "m_uni",
            sourceText = "banka ile 4500 motor yağı",
            accounts = accounts,
            defaultCurrency = "TRY",
            indexToAccount = ctx.indexToAccount,
            accountFlowRoles = flowRoles
        ).first()
        assertEquals("a_revolut", parsed.fromAccountId)
        assertEquals("a_oil", parsed.toAccountId)

        // 2. Everyday unpunctuated Turkish speech with "ve" conjunction before payment switch
        val trSpeech = LlmPromptAndParser.analyzeMultiItemMemo(
            "nakit ile 500 un 300 şeker ve banka ile 1200 elektrik faturası"
        )
        assertTrue(trSpeech.isMultiItem)
        assertTrue(trSpeech.hasMixedPaymentSources)
        assertEquals(listOf(500.0, 300.0, 1200.0), trSpeech.itemAmounts)
        assertEquals("nakit ile: 500 un", trSpeech.subMemoClauses[0])
        assertEquals("nakit ile: 300 şeker", trSpeech.subMemoClauses[1])
        assertEquals("banka ile: 1200 elektrik faturası", trSpeech.subMemoClauses[2])

        // 3. Everyday unpunctuated English speech with "and" conjunction before payment switch
        val enSpeech = LlmPromptAndParser.analyzeMultiItemMemo(
            "cash 40 groceries 15 coffee and by card 80 fuel"
        )
        assertTrue(enSpeech.isMultiItem)
        assertTrue(enSpeech.hasMixedPaymentSources)
        assertEquals(listOf(40.0, 15.0, 80.0), enSpeech.itemAmounts)
        assertEquals("cash: 40 groceries", enSpeech.subMemoClauses[0])
        assertEquals("cash: 15 coffee", enSpeech.subMemoClauses[1])
        assertEquals("by card: 80 fuel", enSpeech.subMemoClauses[2])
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
    fun hybridVoiceRouter_fastBrainHandlesSimpleAndEscalatesComplexToGiant() {
        val accounts = listOf(
            Account(id = "acc_cash", name = "Cüzdan (TL)", type = AccountType.ASSET, currency = "TRY"),
            Account(id = "acc_card", name = "Kredi Kartı", type = AccountType.LIABILITY, currency = "TRY"),
            Account(id = "acc_market", name = "Market ve Gıda", type = AccountType.EXPENSE, currency = "TRY"),
            Account(id = "acc_coffee", name = "Kafe ve Restoran", type = AccountType.EXPENSE, currency = "TRY"),
            Account(id = "acc_salary", name = "Maaş Geliri", type = AccountType.INCOME, currency = "TRY")
        )

        // 1. Simple single expense -> Fast Brain handles instantly without waking Giant
        val simpleRes = com.example.ai.HybridVoiceRouter.route(
            memoId = "m1",
            text = "500 lira ekmek",
            accounts = accounts,
            merchantRules = emptyList(),
            accountUsageCounts = mapOf("acc_cash" to 10),
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH
        )
        assertTrue("Simple bread note should be InstantProposal, got $simpleRes", simpleRes is com.example.ai.HybridRouteDecision.InstantProposal)
        val simpleProp = (simpleRes as com.example.ai.HybridRouteDecision.InstantProposal).proposal
        assertEquals(50000L, simpleProp.amountCents)
        assertEquals("TRY", simpleProp.currencyCode)
        assertEquals("acc_market", simpleProp.toAccountId)

        // 2. Learned Merchant Memory -> High confidence (>= 0.90) InstantProposal
        val learnedRules = listOf(
            com.example.data.local.MerchantRuleEntity(
                normalizedKeyword = "starbucks",
                displayTitle = "Starbucks",
                fromAccountId = "acc_card",
                toAccountId = "acc_coffee",
                currencyCode = "TRY",
                hitCount = 4,
                updatedAt = 999L
            )
        )
        val memoryRes = com.example.ai.HybridVoiceRouter.route(
            memoId = "m2",
            text = "Starbucks 185 TL",
            accounts = accounts,
            merchantRules = learnedRules,
            accountUsageCounts = emptyMap(),
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH
        )
        assertTrue(memoryRes is com.example.ai.HybridRouteDecision.InstantProposal)
        val memInstant = memoryRes as com.example.ai.HybridRouteDecision.InstantProposal
        assertTrue(memInstant.isHighConfidence)
        assertTrue(memInstant.matchedMemory)
        assertEquals("acc_card", memInstant.proposal.fromAccountId)
        assertEquals("acc_coffee", memInstant.proposal.toAccountId)

        // 3. Multiple amounts -> Escalate to Giant (MULTIPLE_AMOUNTS)
        val multiRes = com.example.ai.HybridVoiceRouter.route(
            memoId = "m3",
            text = "600 lira market 150 lira taksi",
            accounts = accounts,
            merchantRules = emptyList(),
            accountUsageCounts = emptyMap(),
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH
        )
        assertTrue(multiRes is com.example.ai.HybridRouteDecision.EscalateToGiant)
        assertEquals(
            com.example.ai.EscalationReason.MULTIPLE_AMOUNTS,
            (multiRes as com.example.ai.HybridRouteDecision.EscalateToGiant).reason
        )

        // 4. Split / compound phrasing -> Escalate to Giant (SPLIT_OR_COMPOUND)
        val splitRes = com.example.ai.HybridVoiceRouter.route(
            memoId = "m4",
            text = "1000 TL market yarısı kart kalanı nakit",
            accounts = accounts,
            merchantRules = emptyList(),
            accountUsageCounts = emptyMap(),
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH
        )
        assertTrue(splitRes is com.example.ai.HybridRouteDecision.EscalateToGiant)
        assertEquals(
            com.example.ai.EscalationReason.SPLIT_OR_COMPOUND,
            (splitRes as com.example.ai.HybridRouteDecision.EscalateToGiant).reason
        )

        // 5. No amount -> Escalate to Giant (NO_AMOUNT_DETECTED)
        val noAmtRes = com.example.ai.HybridVoiceRouter.route(
            memoId = "m5",
            text = "Bugün arkadaşımla yemek yedik",
            accounts = accounts,
            merchantRules = emptyList(),
            accountUsageCounts = emptyMap(),
            defaultCurrency = "TRY",
            language = AppLanguage.TURKISH
        )
        assertTrue(noAmtRes is com.example.ai.HybridRouteDecision.EscalateToGiant)
        assertEquals(
            com.example.ai.EscalationReason.NO_AMOUNT_DETECTED,
            (noAmtRes as com.example.ai.HybridRouteDecision.EscalateToGiant).reason
        )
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
}
