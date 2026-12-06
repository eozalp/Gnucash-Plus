package com.example.data.repository

import com.example.ai.SmartLedgerParser
import com.example.data.local.AccountEntity
import com.example.data.local.ExchangeRateEntity
import com.example.data.local.GnuCashDao
import com.example.data.local.HistoricalRateEntity
import com.example.data.local.MerchantRuleEntity
import com.example.data.local.PendingAiProposalEntity
import com.example.data.local.ScheduledTransactionEntity
import com.example.data.local.SplitEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.VoiceMemoEntity
import com.example.model.Account
import com.example.model.BalanceSide
import com.example.model.ExchangeRate
import com.example.model.PendingAiProposal
import com.example.model.ScheduledTransaction
import com.example.model.Split
import com.example.model.SplitType
import com.example.model.SupportedCurrencies
import com.example.model.TransactionWithSplits
import com.example.model.VoiceMemo
import com.example.model.VoiceMemoStatus
import androidx.room.withTransaction
import com.example.data.importexport.GnuCashImportSummary
import com.example.data.importexport.ImportMode
import com.example.data.importexport.ImportPhase
import com.example.data.importexport.ImportProgressUpdate
import com.example.data.importexport.ParsedGnuCashBook
import com.example.data.local.AppDatabase
import com.example.ui.i18n.AppLanguage
import com.example.ui.util.CurrencyUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.BufferedWriter
import java.io.FilterOutputStream
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.io.Writer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.GZIPOutputStream

data class HistoricalLedgerExample(
    val title: String,
    val fromAccountId: String,
    val toAccountId: String,
    val currencyCode: String
)

enum class ExportFormat(
    val shortLabel: String,
    val extension: String,
    val mimeType: String
) {
    GNUCASH_GZIP("GnuCash (.gnucash)", "gnucash", "application/x-gzip"),
    GNUCASH_XML("XML (.xml)", "xml", "application/xml"),
    QIF("QIF (.qif)", "qif", "application/octet-stream"),
    CSV("CSV (.csv)", "csv", "text/csv");

    fun defaultFileName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        return "alvetak_ledger_$stamp.$extension"
    }
}

enum class ExportPhase {
    LOADING,
    WRITING,
    FINALIZING
}

data class ExportProgressUpdate(
    val phase: ExportPhase,
    val progress: Float,
    val itemsWritten: Int = 0,
    val totalItems: Int = 0
)

data class GnuCashExportSummary(
    val format: ExportFormat,
    val accountsExported: Int,
    val transactionsExported: Int,
    val splitsExported: Int,
    val bytesWritten: Long,
    val durationMs: Long
)

data class ExportPreviewResult(
    val text: String,
    val isTruncated: Boolean,
    val accountsCount: Int,
    val transactionsCount: Int,
    val splitsCount: Int
)

private class CountingOutputStream(out: OutputStream) : FilterOutputStream(out) {
    @Volatile
    var bytesWritten: Long = 0L
        private set

    override fun write(b: Int) {
        out.write(b)
        bytesWritten++
    }

    override fun write(b: ByteArray, off: Int, len: Int) {
        out.write(b, off, len)
        bytesWritten += len
    }
}

class GnuCashRepository(
    private val dao: GnuCashDao,
    private val db: AppDatabase? = null
) {

    suspend fun initializeIfNeeded(language: AppLanguage = AppLanguage.TURKISH) = withContext(Dispatchers.IO) {
        if (dao.getAllExchangeRates().isEmpty()) {
            dao.insertExchangeRates(InitialData.getDefaultExchangeRates())
        }
        if (dao.getAccountCount() == 0) {
            resetToDefaultData(language)
        }
    }

    suspend fun resetToDefaultData(language: AppLanguage = AppLanguage.TURKISH) = withContext(Dispatchers.IO) {
        dao.deleteAllSplits()
        dao.deleteAllTransactions()
        dao.deleteAllAccounts()
        dao.deleteAllScheduledTransactions()
        dao.deleteAllPendingProposals()
        dao.deleteAllVoiceMemos()

        dao.insertExchangeRates(InitialData.getDefaultExchangeRates())
        dao.insertAccounts(InitialData.getDefaultAccounts(language))

        for ((txn, splits) in InitialData.getDefaultTransactions(language)) {
            dao.insertTransactionWithSplits(txn, splits)
        }

        for (sched in InitialData.getDefaultScheduled(language)) {
            dao.insertScheduledTransaction(sched)
        }
    }

    suspend fun importParsedBook(
        book: ParsedGnuCashBook,
        mode: ImportMode,
        startedAtMs: Long = System.currentTimeMillis(),
        onProgress: ((ImportProgressUpdate) -> Unit)? = null
    ): GnuCashImportSummary = withContext(Dispatchers.IO) {
        if (book.accounts.isEmpty() && book.transactions.isEmpty()) {
            throw IllegalArgumentException("No accounts or transactions found in the selected file.")
        }

        onProgress?.invoke(
            ImportProgressUpdate(
                phase = ImportPhase.SAVING,
                progress = 0.72f,
                accountsCount = book.accounts.size,
                transactionsCount = book.transactions.size,
                splitsCount = book.splits.size
            )
        )

        // Ensure all detected currencies exist in exchange_rates table
        val existingRates = dao.getAllExchangeRates().associateBy { it.currencyCode.uppercase() }
        val newRates = mutableListOf<ExchangeRateEntity>()
        val now = System.currentTimeMillis()
        for (curr in book.detectedCurrencies) {
            val code = curr.uppercase()
            if (code !in existingRates) {
                val known = SupportedCurrencies.ALL.firstOrNull { it.code == code }
                newRates.add(
                    ExchangeRateEntity(
                        currencyCode = code,
                        rateToTry = known?.defaultRateToTry ?: 1.0,
                        updatedAt = now
                    )
                )
            }
        }

        val validTxnIds = book.splits.map { it.transactionId }.toHashSet()
        val txnsWithSplits = book.transactions.filter { it.id in validTxnIds }
        val replaceExisting = (mode == ImportMode.REPLACE_LEDGER)

        val totalRows = (newRates.size + book.accounts.size + txnsWithSplits.size + book.splits.size).coerceAtLeast(1)
        var savedRows = 0
        var lastEmitMs = 0L

        fun reportSaveChunk(chunkSize: Int, force: Boolean = false) {
            savedRows += chunkSize
            val nowMs = System.currentTimeMillis()
            if (force || nowMs - lastEmitMs >= 80L) {
                lastEmitMs = nowMs
                val frac = (savedRows.toFloat() / totalRows.toFloat()).coerceIn(0f, 1f)
                onProgress?.invoke(
                    ImportProgressUpdate(
                        phase = ImportPhase.SAVING,
                        progress = 0.72f + frac * 0.27f,
                        accountsCount = book.accounts.size,
                        transactionsCount = txnsWithSplits.size,
                        splitsCount = book.splits.size
                    )
                )
            }
        }

        if (db != null) {
            db.withTransaction {
                if (replaceExisting) {
                    dao.deleteAllSplits()
                    dao.deleteAllTransactions()
                    dao.deleteAllAccounts()
                    dao.deleteAllPendingProposals()
                }
                if (newRates.isNotEmpty()) {
                    newRates.chunked(250).forEach {
                        dao.insertExchangeRates(it)
                        reportSaveChunk(it.size)
                    }
                }
                if (book.accounts.isNotEmpty()) {
                    book.accounts.chunked(500).forEach {
                        dao.insertAccounts(it)
                        reportSaveChunk(it.size)
                    }
                }
                if (txnsWithSplits.isNotEmpty()) {
                    txnsWithSplits.chunked(500).forEach {
                        dao.insertTransactions(it)
                        reportSaveChunk(it.size)
                    }
                }
                if (book.splits.isNotEmpty()) {
                    book.splits.chunked(500).forEach {
                        dao.insertSplits(it)
                        reportSaveChunk(it.size)
                    }
                }
                if (book.historicalRates.isNotEmpty()) {
                    book.historicalRates.chunked(500).forEach {
                        dao.insertHistoricalRates(it)
                    }
                }
            }
        } else {
            dao.importBookAtomic(
                replaceExisting = replaceExisting,
                rates = newRates,
                accounts = book.accounts,
                transactions = txnsWithSplits,
                splits = book.splits
            )
            if (book.historicalRates.isNotEmpty()) {
                dao.insertHistoricalRates(book.historicalRates)
            }
        }

        onProgress?.invoke(
            ImportProgressUpdate(
                phase = ImportPhase.SAVING,
                progress = 1.0f,
                accountsCount = book.accounts.size,
                transactionsCount = txnsWithSplits.size,
                splitsCount = book.splits.size
            )
        )

        GnuCashImportSummary(
            formatLabel = book.formatLabel,
            accountsImported = book.accounts.size,
            transactionsImported = txnsWithSplits.size,
            splitsImported = book.splits.size,
            currencies = book.detectedCurrencies.sorted(),
            durationMs = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(1L)
        )
    }

    // --- Exchange Rates ---
    val exchangeRatesFlow: Flow<List<ExchangeRate>> = dao.getExchangeRatesFlow()
        .map { entities ->
            if (entities.isEmpty()) {
                SupportedCurrencies.ALL.map { ExchangeRate(it.code, it.defaultRateToTry) }
            } else {
                entities.map { ExchangeRate(it.currencyCode, it.rateToTry, it.updatedAt) }
            }
        }
        .flowOn(Dispatchers.Default)

    suspend fun getRatesMap(): Map<String, Double> = withContext(Dispatchers.IO) {
        val dbRates = dao.getAllExchangeRates()
        if (dbRates.isEmpty()) {
            SupportedCurrencies.ALL.associate { it.code to it.defaultRateToTry }
        } else {
            dbRates.associate { it.currencyCode to it.rateToTry }
        }
    }

    val historicalRatesFlow: Flow<List<HistoricalRateEntity>> = dao.getHistoricalRatesFlow()

    val merchantRulesFlow: Flow<List<MerchantRuleEntity>> = dao.getMerchantRulesFlow()

    suspend fun getAllMerchantRules(): List<MerchantRuleEntity> = withContext(Dispatchers.IO) {
        dao.getAllMerchantRules()
    }

    data class LedgerGroundingBundle(
        val examples: List<HistoricalLedgerExample>,
        val accountKeywords: Map<String, List<String>>,
        val accountFlowRoles: Map<String, Pair<Int, Int>> = emptyMap()
    )

    /**
     * Single-pass scan over the user's ledger building:
     * 1. Deduplicated newest-first [HistoricalLedgerExample] pairs (title -> from -> to)
     * 2. Per-account top recurring payee tokens ([accountKeywords]) across ALL splits (including multi-split txns)
     * 3. Universal behavioral flow profiles ([accountFlowRoles]: outflowCreditCount to inflowDebitCount)
     *    so ANY custom account in ANY domain (bakery, auto shop, SaaS, personal, retail) self-classifies
     *    as a payment source vs acquirable target purely from the user's own ledger behavior.
     */
    suspend fun getLedgerGroundingBundle(
        exampleLimit: Int = 800,
        maxKeywordsPerAccount: Int = 6
    ): LedgerGroundingBundle = withContext(Dispatchers.IO) {
        val txns = dao.getAllTransactions()
        if (txns.isEmpty()) return@withContext LedgerGroundingBundle(emptyList(), emptyMap(), emptyMap())
        val splitsByTxn = dao.getAllSplits().groupBy { it.transactionId }
        val trLocale = Locale("tr", "TR")
        val seenPairs = HashSet<String>(exampleLimit * 2)
        val titleCounts = HashMap<String, Int>()
        val examples = ArrayList<HistoricalLedgerExample>(exampleLimit.coerceAtMost(txns.size))
        val accTokenFreq = HashMap<String, HashMap<String, Int>>()
        val outflowCounts = HashMap<String, Int>()
        val inflowCounts = HashMap<String, Int>()
        val stopWords = setOf(
            "tl", "try", "lira", "usd", "eur", "ile", "icin", "bir", "ve", "bu", "odeme",
            "harcama", "islem", "transfer", "havale", "eft", "nakit", "kart", "kredi", "banka",
            "payment", "expense", "transfer", "cash", "card", "the", "and", "for"
        )

        for (txn in txns) {
            val cleanTitle = txn.title.trim()
            val splits = splitsByTxn[txn.id] ?: continue
            if (splits.size < 2) continue

            // Accumulate universal behavioral flow direction across ALL splits (supports multi-split transactions!)
            for (s in splits) {
                if (s.type == SplitType.CREDIT) {
                    outflowCounts[s.accountId] = (outflowCounts[s.accountId] ?: 0) + 1
                } else {
                    inflowCounts[s.accountId] = (inflowCounts[s.accountId] ?: 0) + 1
                }
            }

            if (cleanTitle.length < 2) continue
            val creditSplits = splits.filter { it.type == SplitType.CREDIT }
            val debitSplits = splits.filter { it.type == SplitType.DEBIT }
            val fromSplit = creditSplits.maxByOrNull { it.amountCents } ?: continue
            val toSplit = debitSplits.maxByOrNull { it.amountCents } ?: continue
            if (fromSplit.accountId == toSplit.accountId) continue

            // Accumulate recurring payee tokens for EVERY destination split (not only the largest split)
            val normTitleAscii = SmartLedgerParser.normalizeText(cleanTitle)
            val tokens = normTitleAscii.split(Regex("[^a-z]+")).filter { it.length >= 4 && it !in stopWords }.distinct()
            if (tokens.isNotEmpty()) {
                for (ds in debitSplits) {
                    val freqMap = accTokenFreq.getOrPut(ds.accountId) { HashMap() }
                    for (tok in tokens) {
                        freqMap[tok] = (freqMap[tok] ?: 0) + 1
                    }
                }
            }

            if (examples.size < exampleLimit) {
                val normTitle = cleanTitle.lowercase(trLocale)
                val pairKey = "$normTitle|${fromSplit.accountId}|${toSplit.accountId}"
                if (seenPairs.add(pairKey)) {
                    val currentTitleCount = titleCounts[normTitle] ?: 0
                    if (currentTitleCount < 2) {
                        titleCounts[normTitle] = currentTitleCount + 1
                        examples.add(
                            HistoricalLedgerExample(
                                title = cleanTitle,
                                fromAccountId = fromSplit.accountId,
                                toAccountId = toSplit.accountId,
                                currencyCode = toSplit.currencyCode.ifBlank { fromSplit.currencyCode }
                            )
                        )
                    }
                }
            }
        }

        val keywordsByAccount = accTokenFreq.mapValues { (_, freqs) ->
            freqs.entries
                .sortedByDescending { it.value }
                .take(maxKeywordsPerAccount)
                .map { it.key }
        }
        val allFlowAccIds = outflowCounts.keys + inflowCounts.keys
        val flowRoles = allFlowAccIds.associateWith { id ->
            (outflowCounts[id] ?: 0) to (inflowCounts[id] ?: 0)
        }
        LedgerGroundingBundle(
            examples = examples,
            accountKeywords = keywordsByAccount,
            accountFlowRoles = flowRoles
        )
    }

    suspend fun getRecentLedgerExamples(limit: Int = 800): List<HistoricalLedgerExample> =
        getLedgerGroundingBundle(exampleLimit = limit).examples

    suspend fun clearMerchantRules() = withContext(Dispatchers.IO) {
        dao.deleteAllMerchantRules()
    }

    suspend fun learnMerchantRule(
        title: String,
        fromAccountId: String,
        toAccountId: String,
        currencyCode: String
    ) = withContext(Dispatchers.IO) {
        val keyword = SmartLedgerParser.extractMerchantKeyword(title).ifBlank { return@withContext }
        val existing = dao.getMerchantRule(keyword)
        val now = System.currentTimeMillis()
        dao.insertMerchantRule(
            MerchantRuleEntity(
                normalizedKeyword = keyword,
                displayTitle = title.trim().ifBlank { keyword },
                fromAccountId = fromAccountId,
                toAccountId = toAccountId,
                currencyCode = currencyCode.uppercase(Locale.US),
                hitCount = (existing?.hitCount ?: 0) + 1,
                updatedAt = now
            )
        )
    }

    suspend fun updateExchangeRates(
        rates: Map<String, Double>,
        source: String = "MANUAL",
        dateKey: String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    ) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val entities = rates.map { (code, rate) ->
            ExchangeRateEntity(
                currencyCode = code.uppercase(Locale.US),
                rateToTry = if (code.equals("TRY", true)) 1.0 else rate.coerceAtLeast(0.0001),
                updatedAt = now
            )
        }
        dao.insertExchangeRates(entities)

        val historySnapshots = entities
            .filter { it.currencyCode != "TRY" }
            .map {
                HistoricalRateEntity(
                    dateKey = dateKey,
                    currencyCode = it.currencyCode,
                    rateToTry = it.rateToTry
                )
            }
        if (historySnapshots.isNotEmpty()) {
            dao.insertHistoricalRates(historySnapshots)
        }
    }

    // --- Observable Accounts with Multi-Currency Rollup ---
    fun observeAccountsTree(baseCurrencyFlow: Flow<String>): Flow<List<Account>> = combine(
        dao.getAllAccountsFlow(),
        dao.getAllSplitsFlow(),
        exchangeRatesFlow,
        baseCurrencyFlow
    ) { accountEntities, splits, ratesList, baseCurrency ->
        val ratesMap = ratesList.associate { it.currencyCode to it.rateToTry }
        val directBalances = computeDirectBalances(accountEntities, splits, ratesMap)

        val baseAccounts = accountEntities.map { entity ->
            val direct = directBalances[entity.id] ?: 0L
            val directBase = CurrencyUtils.convertCents(direct, entity.currency, baseCurrency, ratesMap)
            Account(
                id = entity.id,
                name = entity.name,
                type = entity.type,
                parentId = entity.parentId,
                currency = entity.currency,
                colorHex = entity.colorHex,
                description = entity.description,
                isPlaceholder = entity.isPlaceholder,
                isHidden = entity.isHidden,
                gnuCashType = entity.gnuCashType,
                accountCode = entity.accountCode,
                commoditySpace = entity.commoditySpace,
                commodityScu = entity.commodityScu,
                isFavorite = entity.isFavorite,
                directBalanceCents = direct,
                totalBalanceCents = direct,
                totalBalanceBaseCents = directBase
            )
        }

        val accountById = baseAccounts.associateBy { it.id }
        val childrenByParent = baseAccounts
            .filter { it.parentId != null && it.parentId != it.id && it.parentId in accountById }
            .groupBy { it.parentId!! }

        // Memoized O(N) bottom-up rollup with cycle protection
        val memoTotalBase = HashMap<String, Long>(baseAccounts.size)
        val visiting = HashSet<String>()

        fun computeTotalBaseCents(accId: String): Long {
            memoTotalBase[accId]?.let { return it }
            if (!visiting.add(accId)) return 0L // Break any parent cycle safely
            val acc = accountById[accId]
            var sum = acc?.totalBalanceBaseCents ?: 0L
            val children = childrenByParent[accId] ?: emptyList()
            for (child in children) {
                sum += computeTotalBaseCents(child.id)
            }
            visiting.remove(accId)
            memoTotalBase[accId] = sum
            return sum
        }

        val rolledUp = baseAccounts.map { acc ->
            val totalBase = computeTotalBaseCents(acc.id)
            val totalNative = if (childrenByParent[acc.id].isNullOrEmpty()) {
                acc.directBalanceCents
            } else {
                CurrencyUtils.convertCents(totalBase, baseCurrency, acc.currency, ratesMap)
            }
            acc.copy(
                totalBalanceCents = totalNative,
                totalBalanceBaseCents = totalBase
            )
        }

        val rolledUpMap = rolledUp.associateBy { it.id }
        val treeVisiting = HashSet<String>()
        fun buildTree(acc: Account, depth: Int = 0): Account {
            if (depth > 20 || !treeVisiting.add(acc.id)) return acc.copy(subAccounts = emptyList())
            val children = childrenByParent[acc.id]?.mapNotNull { rolledUpMap[it.id] } ?: emptyList()
            val builtChildren = children.map { buildTree(it, depth + 1) }
            treeVisiting.remove(acc.id)
            return acc.copy(subAccounts = builtChildren)
        }

        // Include true roots AND any orphaned accounts whose parentId is missing from the table
        rolledUp
            .filter { it.parentId == null || it.parentId == it.id || it.parentId !in accountById }
            .map { buildTree(it) }
    }.flowOn(Dispatchers.Default)

    fun observeFlatAccounts(baseCurrencyFlow: Flow<String>): Flow<List<Account>> = combine(
        dao.getAllAccountsFlow(),
        dao.getAllSplitsFlow(),
        exchangeRatesFlow,
        baseCurrencyFlow
    ) { accountEntities, splits, ratesList, baseCurrency ->
        val ratesMap = ratesList.associate { it.currencyCode to it.rateToTry }
        val directBalances = computeDirectBalances(accountEntities, splits, ratesMap)

        accountEntities.map { entity ->
            val direct = directBalances[entity.id] ?: 0L
            val directBase = CurrencyUtils.convertCents(direct, entity.currency, baseCurrency, ratesMap)
            Account(
                id = entity.id,
                name = entity.name,
                type = entity.type,
                parentId = entity.parentId,
                currency = entity.currency,
                colorHex = entity.colorHex,
                description = entity.description,
                isPlaceholder = entity.isPlaceholder,
                isHidden = entity.isHidden,
                gnuCashType = entity.gnuCashType,
                accountCode = entity.accountCode,
                commoditySpace = entity.commoditySpace,
                commodityScu = entity.commodityScu,
                isFavorite = entity.isFavorite,
                directBalanceCents = direct,
                totalBalanceCents = direct,
                totalBalanceBaseCents = directBase
            )
        }
    }.flowOn(Dispatchers.Default)

    private fun computeDirectBalances(
        accountEntities: List<AccountEntity>,
        splits: List<SplitEntity>,
        ratesMap: Map<String, Double>
    ): Map<String, Long> {
        val directBalances = mutableMapOf<String, Long>()
        val accountMap = accountEntities.associateBy { it.id }
        for (split in splits) {
            val acc = accountMap[split.accountId] ?: continue
            val current = directBalances.getOrDefault(acc.id, 0L)
            val amountInAccountCurrency = CurrencyUtils.convertCents(
                split.amountCents,
                split.currencyCode,
                acc.currency,
                ratesMap
            )
            val isNormalDebit = acc.type.normalBalance == BalanceSide.DEBIT
            val delta = if (isNormalDebit) {
                if (split.type == SplitType.DEBIT) amountInAccountCurrency else -amountInAccountCurrency
            } else {
                if (split.type == SplitType.CREDIT) amountInAccountCurrency else -amountInAccountCurrency
            }
            directBalances[acc.id] = current + delta
        }
        return directBalances
    }

    // --- Observable Transactions with Splits ---
    val transactionsFlow: Flow<List<TransactionWithSplits>> = combine(
        dao.getAllTransactionsFlow(),
        dao.getAllSplitsFlow()
    ) { txns, splits ->
        val splitsByTxn = splits.groupBy { it.transactionId }
        txns.map { entity ->
            val txnSplits = splitsByTxn[entity.id]?.map { s ->
                Split(
                    id = s.id,
                    transactionId = s.transactionId,
                    accountId = s.accountId,
                    amountCents = s.amountCents,
                    type = s.type,
                    currencyCode = s.currencyCode,
                    memo = s.memo,
                    reconciledState = s.reconciledState,
                    valueCents = s.valueCents,
                    action = s.action
                )
            } ?: emptyList()

            TransactionWithSplits(
                id = entity.id,
                title = entity.title,
                timestamp = entity.timestamp,
                note = entity.note,
                transactionNumber = entity.transactionNumber,
                currencyCode = entity.currencyCode,
                isRecurring = entity.isRecurring,
                recurrenceRule = entity.recurrenceRule,
                dateEntered = entity.dateEntered,
                splits = txnSplits
            )
        }
    }.flowOn(Dispatchers.Default)

    // --- Scheduled Transactions ---
    val scheduledTransactionsFlow: Flow<List<ScheduledTransaction>> = dao.getScheduledTransactionsFlow()
        .map { list ->
            list.map { e ->
                ScheduledTransaction(
                    id = e.id,
                    templateTitle = e.templateTitle,
                    frequency = e.frequency,
                    startDate = e.startDate,
                    nextRunDate = e.nextRunDate,
                    lastRunDate = e.lastRunDate,
                    fromAccountId = e.fromAccountId,
                    toAccountId = e.toAccountId,
                    amountCents = e.amountCents,
                    currencyCode = e.currencyCode,
                    isEnabled = e.isEnabled,
                    note = e.note
                )
            }
        }
        .flowOn(Dispatchers.Default)

    // --- Voice Memos & AI Proposals ---
    val voiceMemosFlow: Flow<List<VoiceMemo>> = dao.getVoiceMemosFlow()
        .map { list ->
            list.map {
                VoiceMemo(
                    id = it.id,
                    text = it.text,
                    languageCode = it.languageCode,
                    createdAt = it.createdAt,
                    status = it.status,
                    errorMessage = it.errorMessage
                )
            }
        }
        .flowOn(Dispatchers.Default)

    val pendingProposalsFlow: Flow<List<PendingAiProposal>> = dao.getPendingProposalsFlow()
        .map { list ->
            list.map {
                PendingAiProposal(
                    id = it.id,
                    sourceMemoId = it.sourceMemoId,
                    sourceText = it.sourceText,
                    title = it.title,
                    fromAccountId = it.fromAccountId,
                    toAccountId = it.toAccountId,
                    amountCents = it.amountCents,
                    currencyCode = it.currencyCode,
                    note = it.note,
                    confidence = it.confidence,
                    reasoning = it.reasoning,
                    createdAt = it.createdAt,
                    isSelected = it.isSelected
                )
            }
        }
        .flowOn(Dispatchers.Default)

    suspend fun getPendingVoiceMemos(): List<VoiceMemo> = withContext(Dispatchers.IO) {
        dao.getVoiceMemosByStatus(VoiceMemoStatus.PENDING).map {
            VoiceMemo(it.id, it.text, it.languageCode, it.createdAt, it.status, it.errorMessage)
        }
    }

    suspend fun addVoiceMemo(text: String, languageCode: String): VoiceMemo? = withContext(Dispatchers.IO) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return@withContext null
        val entity = VoiceMemoEntity(
            id = UUID.randomUUID().toString(),
            text = trimmed,
            languageCode = languageCode,
            createdAt = System.currentTimeMillis(),
            status = VoiceMemoStatus.PENDING
        )
        dao.insertVoiceMemo(entity)
        VoiceMemo(
            id = entity.id,
            text = entity.text,
            languageCode = entity.languageCode,
            createdAt = entity.createdAt,
            status = entity.status,
            errorMessage = entity.errorMessage
        )
    }

    suspend fun updateVoiceMemo(memo: VoiceMemo) = withContext(Dispatchers.IO) {
        dao.updateVoiceMemo(
            VoiceMemoEntity(
                id = memo.id,
                text = memo.text,
                languageCode = memo.languageCode,
                createdAt = memo.createdAt,
                status = memo.status,
                errorMessage = memo.errorMessage
            )
        )
    }

    suspend fun deleteVoiceMemo(id: String) = withContext(Dispatchers.IO) {
        dao.deleteVoiceMemo(id)
    }

    suspend fun clearProcessedVoiceMemos() = withContext(Dispatchers.IO) {
        dao.deleteVoiceMemosByStatus(VoiceMemoStatus.PROCESSED)
    }

    suspend fun savePendingProposal(proposal: PendingAiProposal) = withContext(Dispatchers.IO) {
        dao.insertPendingProposal(proposal.toEntity())
    }

    suspend fun updatePendingProposal(proposal: PendingAiProposal) = withContext(Dispatchers.IO) {
        dao.updatePendingProposal(proposal.toEntity())
    }

    suspend fun deletePendingProposal(id: String) = withContext(Dispatchers.IO) {
        dao.deletePendingProposal(id)
    }

    suspend fun deleteAllPendingProposals() = withContext(Dispatchers.IO) {
        dao.deleteAllPendingProposals()
    }

    suspend fun acceptProposal(proposal: PendingAiProposal) = withContext(Dispatchers.IO) {
        saveSimpleTransfer(
            title = proposal.title,
            timestamp = proposal.createdAt,
            note = proposal.note.ifBlank { proposal.sourceText },
            fromAccountId = proposal.fromAccountId,
            toAccountId = proposal.toAccountId,
            amountCents = proposal.amountCents,
            currencyCode = proposal.currencyCode
        )
        learnMerchantRule(
            title = proposal.sourceText.ifBlank { proposal.title },
            fromAccountId = proposal.fromAccountId,
            toAccountId = proposal.toAccountId,
            currencyCode = proposal.currencyCode
        )
        dao.deletePendingProposal(proposal.id)
    }

    suspend fun acceptProposalsBatch(proposals: List<PendingAiProposal>) = withContext(Dispatchers.IO) {
        for (p in proposals) {
            acceptProposal(p)
        }
    }

    // --- Ledger CRUD Operations ---
    suspend fun saveSimpleTransfer(
        id: String = UUID.randomUUID().toString(),
        title: String,
        timestamp: Long,
        note: String,
        fromAccountId: String,
        toAccountId: String,
        amountCents: Long,
        currencyCode: String = SupportedCurrencies.DEFAULT_CODE,
        transactionNumber: String = ""
    ) = withContext(Dispatchers.IO) {
        val ratesMap = getRatesMap()
        val fromAcc = dao.getAccountById(fromAccountId)
        val toAcc = dao.getAccountById(toAccountId)
        val fromCurr = fromAcc?.currency ?: currencyCode
        val toCurr = toAcc?.currency ?: currencyCode

        val toAmountCents = CurrencyUtils.convertCents(amountCents, currencyCode, toCurr, ratesMap)
        val fromAmountCents = CurrencyUtils.convertCents(amountCents, currencyCode, fromCurr, ratesMap)
        val nowMs = System.currentTimeMillis()

        val splits = listOf(
            Split(
                id = UUID.randomUUID().toString(),
                transactionId = id,
                accountId = toAccountId,
                amountCents = toAmountCents,
                type = SplitType.DEBIT,
                currencyCode = toCurr,
                memo = note,
                reconciledState = "n",
                valueCents = amountCents
            ),
            Split(
                id = UUID.randomUUID().toString(),
                transactionId = id,
                accountId = fromAccountId,
                amountCents = fromAmountCents,
                type = SplitType.CREDIT,
                currencyCode = fromCurr,
                memo = note,
                reconciledState = "n",
                valueCents = amountCents
            )
        )
        saveTransaction(
            TransactionWithSplits(
                id = id,
                title = title,
                timestamp = timestamp,
                note = note,
                transactionNumber = transactionNumber,
                currencyCode = currencyCode,
                dateEntered = nowMs,
                splits = splits
            )
        )
        learnMerchantRule(
            title = title,
            fromAccountId = fromAccountId,
            toAccountId = toAccountId,
            currencyCode = currencyCode
        )
    }

    suspend fun saveTransaction(txn: TransactionWithSplits) = withContext(Dispatchers.IO) {
        val entity = TransactionEntity(
            id = txn.id,
            title = txn.title,
            timestamp = txn.timestamp,
            note = txn.note,
            transactionNumber = txn.transactionNumber,
            currencyCode = txn.currencyCode,
            isRecurring = txn.isRecurring,
            recurrenceRule = txn.recurrenceRule,
            dateEntered = if (txn.dateEntered > 0L) txn.dateEntered else System.currentTimeMillis()
        )
        val splitEntities = txn.splits.map { s ->
            SplitEntity(
                id = if (s.id.isBlank()) UUID.randomUUID().toString() else s.id,
                transactionId = txn.id,
                accountId = s.accountId,
                amountCents = s.amountCents,
                type = s.type,
                currencyCode = s.currencyCode,
                memo = s.memo,
                reconciledState = s.reconciledState,
                valueCents = s.valueCents,
                action = s.action
            )
        }
        dao.insertTransactionWithSplits(entity, splitEntities)
    }

    suspend fun deleteTransaction(transactionId: String) = withContext(Dispatchers.IO) {
        dao.deleteSplitsForTransaction(transactionId)
        dao.deleteTransactionById(transactionId)
    }

    suspend fun getAllAccountsSnapshot(): List<Account> = withContext(Dispatchers.IO) {
        dao.getAllAccounts().map { e ->
            Account(
                id = e.id,
                name = e.name,
                type = e.type,
                parentId = e.parentId,
                currency = e.currency,
                colorHex = e.colorHex,
                description = e.description,
                isPlaceholder = e.isPlaceholder,
                isHidden = e.isHidden,
                gnuCashType = e.gnuCashType,
                accountCode = e.accountCode,
                commoditySpace = e.commoditySpace,
                commodityScu = e.commodityScu,
                isFavorite = e.isFavorite
            )
        }
    }

    suspend fun getAccountUsageCounts(): Map<String, Int> = withContext(Dispatchers.IO) {
        dao.getAccountUsageCounts().associate { it.accountId to it.usageCount }
    }

    val accountLastUsedFlow: Flow<Map<String, Long>> = dao.getAccountLastUsedFlow()
        .map { list -> list.associate { it.accountId to it.lastUsedAt } }
        .flowOn(Dispatchers.Default)

    suspend fun setAccountFavorite(accountId: String, isFavorite: Boolean) = withContext(Dispatchers.IO) {
        dao.setAccountFavorite(accountId, isFavorite)
    }

    suspend fun saveAccount(account: Account) = withContext(Dispatchers.IO) {
        val entity = AccountEntity(
            id = if (account.id.isBlank()) UUID.randomUUID().toString() else account.id,
            name = account.name,
            type = account.type,
            parentId = account.parentId,
            currency = account.currency,
            colorHex = account.colorHex,
            description = account.description,
            isPlaceholder = account.isPlaceholder,
            isHidden = account.isHidden,
            gnuCashType = account.gnuCashType,
            accountCode = account.accountCode,
            commoditySpace = account.commoditySpace,
            commodityScu = account.commodityScu,
            isFavorite = account.isFavorite
        )
        dao.insertAccount(entity)
    }

    suspend fun deleteAccount(accountId: String) = withContext(Dispatchers.IO) {
        val acc = dao.getAccountById(accountId) ?: return@withContext
        dao.deleteAccount(acc)
    }

    suspend fun updateSplitReconciledState(splitId: String, nextState: String) = withContext(Dispatchers.IO) {
        dao.updateSplitReconciledState(splitId, nextState)
    }

    suspend fun saveScheduledTransaction(sched: ScheduledTransaction) = withContext(Dispatchers.IO) {
        val entity = ScheduledTransactionEntity(
            id = if (sched.id.isBlank()) UUID.randomUUID().toString() else sched.id,
            templateTitle = sched.templateTitle,
            frequency = sched.frequency,
            startDate = sched.startDate,
            nextRunDate = sched.nextRunDate,
            lastRunDate = sched.lastRunDate,
            fromAccountId = sched.fromAccountId,
            toAccountId = sched.toAccountId,
            amountCents = sched.amountCents,
            currencyCode = sched.currencyCode,
            isEnabled = sched.isEnabled,
            note = sched.note
        )
        dao.insertScheduledTransaction(entity)
    }

    suspend fun deleteScheduledTransaction(id: String) = withContext(Dispatchers.IO) {
        dao.deleteScheduledTransaction(id)
    }

    suspend fun executeScheduledTransaction(schedId: String) = withContext(Dispatchers.IO) {
        val scheds = dao.getAllScheduledTransactions()
        val sched = scheds.firstOrNull { it.id == schedId } ?: return@withContext

        val now = System.currentTimeMillis()
        saveSimpleTransfer(
            title = sched.templateTitle,
            timestamp = now,
            note = sched.note.ifBlank { "Scheduled" },
            fromAccountId = sched.fromAccountId,
            toAccountId = sched.toAccountId,
            amountCents = sched.amountCents,
            currencyCode = sched.currencyCode
        )

        val nextDate = now + (sched.frequency.approxDays * 86400000L)
        dao.updateScheduledTransaction(sched.copy(lastRunDate = now, nextRunDate = nextDate))
    }

    // --- Streaming Export Engine ---

    /**
     * High-throughput streaming export directly to an OutputStream (SAF file URI).
     * Never builds giant Strings in RAM — safe for books with tens of thousands of transactions.
     */
    suspend fun exportToStream(
        format: ExportFormat,
        outputStream: OutputStream,
        sinceTimestampMs: Long? = null,
        bookId: String = "alvetak-ledger-book-v2",
        onProgress: ((ExportProgressUpdate) -> Unit)? = null
    ): GnuCashExportSummary = withContext(Dispatchers.IO) {
        val startedAt = System.currentTimeMillis()
        onProgress?.invoke(ExportProgressUpdate(ExportPhase.LOADING, 0.05f))

        val accountsList = dao.getAllAccounts()
        val accountsById = accountsList.associateBy { it.id }
        val allTransactions = dao.getAllTransactions()
        val transactions = if (sinceTimestampMs != null && sinceTimestampMs > 0L) {
            allTransactions.filter { it.timestamp > sinceTimestampMs }
        } else {
            allTransactions
        }
        val txnIds = transactions.map { it.id }.toHashSet()
        val allSplits = dao.getAllSplits().filter { it.transactionId in txnIds }
        val splitsByTxn = allSplits.groupBy { it.transactionId }
        val priceEntries = resolveExportPrices()

        val totalWorkItems = (
            (if (format == ExportFormat.GNUCASH_XML || format == ExportFormat.GNUCASH_GZIP) accountsList.size else 0) +
                transactions.size
            ).coerceAtLeast(1)

        onProgress?.invoke(
            ExportProgressUpdate(
                phase = ExportPhase.WRITING,
                progress = 0.12f,
                itemsWritten = 0,
                totalItems = totalWorkItems
            )
        )

        val countingOut = CountingOutputStream(BufferedOutputStream(outputStream, 64 * 1024))
        val targetOut: OutputStream = if (format == ExportFormat.GNUCASH_GZIP) {
            GZIPOutputStream(countingOut, 64 * 1024)
        } else {
            countingOut
        }

        BufferedWriter(OutputStreamWriter(targetOut, Charsets.UTF_8), 64 * 1024).use { writer ->
            writeExportToWriter(
                format = format,
                writer = writer,
                accountsList = accountsList,
                accountsById = accountsById,
                transactions = transactions,
                splitsByTxn = splitsByTxn,
                historicalPrices = priceEntries,
                bookId = bookId,
                maxChars = Int.MAX_VALUE,
                onItemProgress = { written ->
                    val frac = (written.toFloat() / totalWorkItems.toFloat()).coerceIn(0f, 1f)
                    onProgress?.invoke(
                        ExportProgressUpdate(
                            phase = ExportPhase.WRITING,
                            progress = 0.12f + frac * 0.82f,
                            itemsWritten = written,
                            totalItems = totalWorkItems
                        )
                    )
                }
            )
            onProgress?.invoke(
                ExportProgressUpdate(
                    phase = ExportPhase.FINALIZING,
                    progress = 0.96f,
                    itemsWritten = totalWorkItems,
                    totalItems = totalWorkItems
                )
            )
            writer.flush()
        }

        onProgress?.invoke(
            ExportProgressUpdate(
                phase = ExportPhase.FINALIZING,
                progress = 1.0f,
                itemsWritten = totalWorkItems,
                totalItems = totalWorkItems
            )
        )

        GnuCashExportSummary(
            format = format,
            accountsExported = accountsList.size,
            transactionsExported = transactions.size,
            splitsExported = allSplits.size,
            bytesWritten = countingOut.bytesWritten,
            durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
        )
    }

    /**
     * Fast, bounded preview generator (defaults to 16 KB cap) so opening the Export modal
     * is instant even on large GnuCash books and never crashes Compose or Android Clipboard.
     */
    suspend fun generateExportPreview(
        format: ExportFormat,
        maxChars: Int = 16_000,
        sinceTimestampMs: Long? = null
    ): ExportPreviewResult = withContext(Dispatchers.IO) {
        val accountsList = dao.getAllAccounts()
        val accountsById = accountsList.associateBy { it.id }
        val allTransactions = dao.getAllTransactions()
        val transactions = if (sinceTimestampMs != null && sinceTimestampMs > 0L) {
            allTransactions.filter { it.timestamp > sinceTimestampMs }
        } else {
            allTransactions
        }
        val txnIds = transactions.map { it.id }.toHashSet()
        val allSplits = dao.getAllSplits().filter { it.transactionId in txnIds }
        val splitsByTxn = allSplits.groupBy { it.transactionId }
        val priceEntries = resolveExportPrices()

        val sb = StringBuilder(minOf(maxChars + 512, 20_000))
        val previewFormat = if (format == ExportFormat.GNUCASH_GZIP) ExportFormat.GNUCASH_XML else format
        val truncated = writeExportToWriter(
            format = previewFormat,
            writer = object : Writer() {
                override fun write(cbuf: CharArray, off: Int, len: Int) {
                    val remaining = maxChars - sb.length
                    if (remaining > 0) {
                        sb.append(cbuf, off, minOf(len, remaining))
                    }
                }
                override fun flush() = Unit
                override fun close() = Unit
            },
            accountsList = accountsList,
            accountsById = accountsById,
            transactions = transactions,
            splitsByTxn = splitsByTxn,
            historicalPrices = priceEntries,
            maxChars = maxChars,
            currentLength = { sb.length },
            onItemProgress = null
        )

        ExportPreviewResult(
            text = sb.toString(),
            isTruncated = truncated,
            accountsCount = accountsList.size,
            transactionsCount = transactions.size,
            splitsCount = allSplits.size
        )
    }

    suspend fun generateExport(format: ExportFormat): String = withContext(Dispatchers.IO) {
        generateExportPreview(format, maxChars = 250_000).text
    }

    private suspend fun resolveExportPrices(): List<HistoricalRateEntity> {
        val history = dao.getAllHistoricalRates()
        if (history.isNotEmpty()) return history
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        return dao.getAllExchangeRates()
            .filter { it.currencyCode != "TRY" && it.rateToTry > 0.0 }
            .map {
                HistoricalRateEntity(
                    dateKey = today,
                    currencyCode = it.currencyCode,
                    rateToTry = it.rateToTry
                )
            }
    }

    private fun PendingAiProposal.toEntity() = PendingAiProposalEntity(
        id = id,
        sourceMemoId = sourceMemoId,
        sourceText = sourceText,
        title = title,
        fromAccountId = fromAccountId,
        toAccountId = toAccountId,
        amountCents = amountCents,
        currencyCode = currencyCode,
        note = note,
        confidence = confidence,
        reasoning = reasoning,
        createdAt = createdAt,
        isSelected = isSelected
    )

    companion object {
        /**
         * Writes formatted ledger data incrementally to [writer].
         * Returns true if output was truncated at [maxChars].
         */
        internal fun writeExportToWriter(
            format: ExportFormat,
            writer: Writer,
            accountsList: List<AccountEntity>,
            accountsById: Map<String, AccountEntity>,
            transactions: List<TransactionEntity>,
            splitsByTxn: Map<String, List<SplitEntity>>,
            historicalPrices: List<HistoricalRateEntity> = emptyList(),
            bookId: String = "alvetak-ledger-book-v2",
            maxChars: Int = Int.MAX_VALUE,
            currentLength: (() -> Int)? = null,
            onItemProgress: ((Int) -> Unit)? = null
        ): Boolean {
            val utc = java.util.TimeZone.getTimeZone("UTC")
            val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = utc }
            val dateTimeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply { timeZone = utc }
            var writtenItems = 0
            var lastEmitMs = 0L

            fun buildColonPath(accId: String): String {
                val chain = ArrayList<String>(4)
                var curr = accountsById[accId]
                var guard = 0
                while (curr != null && guard < 16) {
                    chain.add(curr.name)
                    curr = curr.parentId?.let { accountsById[it] }
                    guard++
                }
                if (chain.isEmpty()) return "Unknown"
                chain.reverse()
                return chain.joinToString(":")
            }

            fun tickProgress() {
                writtenItems++
                if (onItemProgress != null && (writtenItems % 100 == 0)) {
                    val now = System.currentTimeMillis()
                    if (now - lastEmitMs >= 80L) {
                        lastEmitMs = now
                        onItemProgress(writtenItems)
                    }
                }
            }

            fun hitLimit(): Boolean = currentLength != null && currentLength() >= maxChars

            when (format) {
                ExportFormat.QIF -> {
                    writer.write("!Type:Bank\n")
                    for (txn in transactions) {
                        if (hitLimit()) return true
                        writer.write("D")
                        writer.write(dateFormat.format(Date(txn.timestamp)))
                        writer.write("\nP")
                        writer.write(txn.title)
                        writer.write("\n")
                        if (txn.note.isNotBlank()) {
                            writer.write("M")
                            writer.write(txn.note)
                            writer.write("\n")
                        }
                        if (txn.transactionNumber.isNotBlank()) {
                            writer.write("N")
                            writer.write(txn.transactionNumber)
                            writer.write("\n")
                        }
                        val txnSplits = splitsByTxn[txn.id] ?: emptyList()
                        val totalDebit = txnSplits.filter { it.type == SplitType.DEBIT }.sumOf {
                            if (it.valueCents > 0L) it.valueCents else it.amountCents
                        }
                        writer.write("T")
                        writer.write(formatCentsDecimal(totalDebit))
                        writer.write("\n")

                        for (split in txnSplits) {
                            writer.write("S")
                            writer.write(buildColonPath(split.accountId))
                            writer.write("\n")
                            if (split.memo.isNotBlank()) {
                                writer.write("E")
                                writer.write(split.memo)
                                writer.write("\n")
                            }
                            writer.write("$")
                            if (split.type == SplitType.CREDIT) writer.write("-")
                            writer.write(formatCentsDecimal(split.amountCents))
                            writer.write("\n")
                        }
                        writer.write("^\n")
                        tickProgress()
                    }
                    return false
                }

                ExportFormat.CSV -> {
                    writer.write("Date,Transaction ID,Number,Description,Full Account Name,Split Type,Currency,Amount,Value,Memo,Reconciled\n")
                    for (txn in transactions) {
                        if (hitLimit()) return true
                        val dateStr = dateFormat.format(Date(txn.timestamp))
                        val safeTitle = txn.title.replace("\"", "\"\"")
                        val txnSplits = splitsByTxn[txn.id] ?: emptyList()
                        for (split in txnSplits) {
                            val accName = buildColonPath(split.accountId).replace("\"", "\"\"")
                            val signedAmount = if (split.type == SplitType.CREDIT) -split.amountCents else split.amountCents
                            val effectiveValue = if (split.valueCents > 0L) split.valueCents else split.amountCents
                            val signedValue = if (split.type == SplitType.CREDIT) -effectiveValue else effectiveValue
                            writer.write("\"")
                            writer.write(dateStr)
                            writer.write("\",\"")
                            writer.write(txn.id)
                            writer.write("\",\"")
                            writer.write(txn.transactionNumber.replace("\"", "\"\""))
                            writer.write("\",\"")
                            writer.write(safeTitle)
                            writer.write("\",\"")
                            writer.write(accName)
                            writer.write("\",\"")
                            writer.write(split.type.name)
                            writer.write("\",\"")
                            writer.write(split.currencyCode)
                            writer.write("\",\"")
                            writer.write(formatCentsDecimal(signedAmount))
                            writer.write("\",\"")
                            writer.write(formatCentsDecimal(signedValue))
                            writer.write("\",\"")
                            writer.write(split.memo.replace("\"", "\"\""))
                            writer.write("\",\"")
                            writer.write(sanitizeReconciledState(split.reconciledState))
                            writer.write("\"\n")
                        }
                        tickProgress()
                    }
                    return false
                }

                ExportFormat.GNUCASH_XML, ExportFormat.GNUCASH_GZIP -> {
                    val bookGuid = toGnuCashGuid("alvetak-book-$bookId")
                    val rootGuid = toGnuCashGuid("alvetak-root-$bookId")
                    val bookCurrency = accountsList.firstOrNull { it.currency.isNotBlank() }?.currency
                        ?: transactions.firstOrNull { it.currencyCode.isNotBlank() }?.currencyCode
                        ?: SupportedCurrencies.DEFAULT_CODE

                    // Collect unique commodities used across accounts, transactions, and prices
                    val commodities = linkedSetOf<Pair<String, String>>()
                    commodities.add("CURRENCY" to bookCurrency)
                    for (acc in accountsList) {
                        val space = normalizeCommoditySpace(acc.commoditySpace)
                        val id = acc.currency.ifBlank { SupportedCurrencies.DEFAULT_CODE }
                        commodities.add(space to id)
                    }
                for (txn in transactions) {
                    val id = txn.currencyCode.ifBlank { SupportedCurrencies.DEFAULT_CODE }
                    commodities.add("CURRENCY" to id)
                }
                for (p in historicalPrices) {
                    if (p.currencyCode.isNotBlank()) commodities.add("CURRENCY" to p.currencyCode)
                    commodities.add("CURRENCY" to "TRY")
                }

                // Order accounts parent-before-child so GnuCash Desktop always resolves parent GUIDs in 1 pass
                val orderedAccounts = orderAccountsTopologically(accountsList, accountsById)

                writer.write("<?xml version=\"1.0\" encoding=\"utf-8\" ?>\n")
                writer.write(
                    "<gnc-v2\n" +
                        "     xmlns:gnc=\"http://www.gnucash.org/XML/gnc\"\n" +
                        "     xmlns:act=\"http://www.gnucash.org/XML/act\"\n" +
                        "     xmlns:book=\"http://www.gnucash.org/XML/book\"\n" +
                        "     xmlns:cd=\"http://www.gnucash.org/XML/cd\"\n" +
                        "     xmlns:cmdty=\"http://www.gnucash.org/XML/cmdty\"\n" +
                        "     xmlns:price=\"http://www.gnucash.org/XML/price\"\n" +
                        "     xmlns:recurrence=\"http://www.gnucash.org/XML/recurrence\"\n" +
                        "     xmlns:slot=\"http://www.gnucash.org/XML/slot\"\n" +
                        "     xmlns:split=\"http://www.gnucash.org/XML/split\"\n" +
                        "     xmlns:sx=\"http://www.gnucash.org/XML/sx\"\n" +
                        "     xmlns:trn=\"http://www.gnucash.org/XML/trn\"\n" +
                        "     xmlns:ts=\"http://www.gnucash.org/XML/ts\">\n"
                )
                writer.write("<gnc:count-data cd:type=\"book\">1</gnc:count-data>\n")
                writer.write("<gnc:book version=\"2.0.0\">\n")
                writer.write("  <book:id type=\"guid\">$bookGuid</book:id>\n")
                writer.write("  <gnc:count-data cd:type=\"commodity\">${commodities.size}</gnc:count-data>\n")
                writer.write("  <gnc:count-data cd:type=\"account\">${orderedAccounts.size + 1}</gnc:count-data>\n")
                writer.write("  <gnc:count-data cd:type=\"transaction\">${transactions.size}</gnc:count-data>\n")
                if (historicalPrices.isNotEmpty()) {
                    writer.write("  <gnc:count-data cd:type=\"price\">${historicalPrices.size}</gnc:count-data>\n")
                }

                for ((space, id) in commodities) {
                    if (hitLimit()) return true
                    writer.write("  <gnc:commodity version=\"2.0.0\">\n")
                    writer.write("    <cmdty:space>${xmlEscape(space)}</cmdty:space>\n")
                    writer.write("    <cmdty:id>${xmlEscape(id)}</cmdty:id>\n")
                    writer.write("  </gnc:commodity>\n")
                }

                if (historicalPrices.isNotEmpty()) {
                    writer.write("  <gnc:pricedb version=\"1\">\n")
                    for (price in historicalPrices) {
                        if (hitLimit()) return true
                        val scaledNum = kotlin.math.round(price.rateToTry * 10000.0).toLong().coerceAtLeast(1L)
                        val priceGuid = toGnuCashGuid("price_${price.dateKey}_${price.currencyCode}")
                        writer.write("    <price>\n")
                        writer.write("      <price:id type=\"guid\">$priceGuid</price:id>\n")
                        writer.write("      <price:commodity>\n")
                        writer.write("        <cmdty:space>CURRENCY</cmdty:space>\n")
                        writer.write("        <cmdty:id>${xmlEscape(price.currencyCode)}</cmdty:id>\n")
                        writer.write("      </price:commodity>\n")
                        writer.write("      <price:currency>\n")
                        writer.write("        <cmdty:space>CURRENCY</cmdty:space>\n")
                        writer.write("        <cmdty:id>TRY</cmdty:id>\n")
                        writer.write("      </price:currency>\n")
                        writer.write("      <price:time>\n")
                        writer.write("        <ts:date>${xmlEscape(price.dateKey)} 00:00:00 +0000</ts:date>\n")
                        writer.write("      </price:time>\n")
                        writer.write("      <price:source>user:price</price:source>\n")
                        writer.write("      <price:type>last</price:type>\n")
                        writer.write("      <price:value>$scaledNum/10000</price:value>\n")
                        writer.write("    </price>\n")
                    }
                    writer.write("  </gnc:pricedb>\n")
                }

                // Mandatory GnuCash Root Account (compatible with GnuCash Desktop 2.6–5.x & GnuCash Android)
                writer.write("  <gnc:account version=\"2.0.0\">\n")
                writer.write("    <act:name>Root Account</act:name>\n")
                writer.write("    <act:id type=\"guid\">$rootGuid</act:id>\n")
                writer.write("    <act:type>ROOT</act:type>\n")
                writer.write("    <act:commodity>\n")
                writer.write("      <cmdty:space>CURRENCY</cmdty:space>\n")
                writer.write("      <cmdty:id>${xmlEscape(bookCurrency)}</cmdty:id>\n")
                writer.write("    </act:commodity>\n")
                writer.write("    <act:commodity-scu>100</act:commodity-scu>\n")
                writer.write("  </gnc:account>\n")

                for (acc in orderedAccounts) {
                    if (hitLimit()) return true
                    val accGuid = toGnuCashGuid(acc.id)
                    val parentGuid = if (acc.parentId != null && acc.parentId in accountsById && acc.parentId != acc.id) {
                        toGnuCashGuid(acc.parentId)
                    } else {
                        rootGuid
                    }
                    val gncType = sanitizeGnuCashAccountType(acc.gnuCashType, acc.type)
                    val space = normalizeCommoditySpace(acc.commoditySpace)
                    val scu = acc.commodityScu.coerceAtLeast(1)
                    val cleanColor = acc.colorHex?.trim()?.takeIf {
                        it.isNotEmpty() && !it.equals("Not Set", ignoreCase = true)
                    }

                    writer.write("  <gnc:account version=\"2.0.0\">\n")
                    writer.write("    <act:name>${xmlEscape(acc.name)}</act:name>\n")
                    writer.write("    <act:id type=\"guid\">$accGuid</act:id>\n")
                    writer.write("    <act:type>${xmlEscape(gncType)}</act:type>\n")
                    writer.write("    <act:commodity>\n")
                    writer.write("      <cmdty:space>${xmlEscape(space)}</cmdty:space>\n")
                    writer.write("      <cmdty:id>${xmlEscape(acc.currency)}</cmdty:id>\n")
                    writer.write("    </act:commodity>\n")
                    writer.write("    <act:commodity-scu>$scu</act:commodity-scu>\n")
                    if (acc.accountCode.isNotBlank()) {
                        writer.write("    <act:code>${xmlEscape(acc.accountCode)}</act:code>\n")
                    }
                    if (acc.description.isNotBlank()) {
                        writer.write("    <act:description>${xmlEscape(acc.description)}</act:description>\n")
                    }
                    if (acc.isPlaceholder || acc.isHidden || acc.isFavorite || cleanColor != null) {
                        writer.write("    <act:slots>\n")
                        if (acc.isPlaceholder) {
                            writer.write("      <slot>\n")
                            writer.write("        <slot:key>placeholder</slot:key>\n")
                            writer.write("        <slot:value type=\"string\">true</slot:value>\n")
                            writer.write("      </slot>\n")
                        }
                        if (acc.isHidden) {
                            writer.write("      <slot>\n")
                            writer.write("        <slot:key>hidden</slot:key>\n")
                            writer.write("        <slot:value type=\"string\">true</slot:value>\n")
                            writer.write("      </slot>\n")
                        }
                        if (acc.isFavorite) {
                            writer.write("      <slot>\n")
                            writer.write("        <slot:key>favorite</slot:key>\n")
                            writer.write("        <slot:value type=\"string\">true</slot:value>\n")
                            writer.write("      </slot>\n")
                        }
                        if (cleanColor != null) {
                            writer.write("      <slot>\n")
                            writer.write("        <slot:key>color</slot:key>\n")
                            writer.write("        <slot:value type=\"string\">${xmlEscape(cleanColor)}</slot:value>\n")
                            writer.write("      </slot>\n")
                        }
                        writer.write("    </act:slots>\n")
                    }
                    writer.write("    <act:parent type=\"guid\">$parentGuid</act:parent>\n")
                    writer.write("  </gnc:account>\n")
                    tickProgress()
                }

                for (txn in transactions) {
                    if (hitLimit()) return true
                    val txnGuid = toGnuCashGuid(txn.id)
                    val postedDate = Date(txn.timestamp)
                    val enteredDate = Date(if (txn.dateEntered > 0L) txn.dateEntered else txn.timestamp)
                    val postedDateOnly = dateFormat.format(postedDate)

                    writer.write("  <gnc:transaction version=\"2.0.0\">\n")
                    writer.write("    <trn:id type=\"guid\">$txnGuid</trn:id>\n")
                    writer.write("    <trn:currency>\n")
                    writer.write("      <cmdty:space>CURRENCY</cmdty:space>\n")
                    writer.write("      <cmdty:id>${xmlEscape(txn.currencyCode)}</cmdty:id>\n")
                    writer.write("    </trn:currency>\n")
                    if (txn.transactionNumber.isNotBlank()) {
                        writer.write("    <trn:num>${xmlEscape(txn.transactionNumber)}</trn:num>\n")
                    }
                    writer.write("    <trn:date-posted>\n")
                    writer.write("      <ts:date>${dateTimeFormat.format(postedDate)} +0000</ts:date>\n")
                    writer.write("    </trn:date-posted>\n")
                    writer.write("    <trn:date-entered>\n")
                    writer.write("      <ts:date>${dateTimeFormat.format(enteredDate)} +0000</ts:date>\n")
                    writer.write("    </trn:date-entered>\n")
                    writer.write("    <trn:description>${xmlEscape(txn.title)}</trn:description>\n")
                    writer.write("    <trn:slots>\n")
                    writer.write("      <slot>\n")
                    writer.write("        <slot:key>date-posted</slot:key>\n")
                    writer.write("        <slot:value type=\"gdate\">\n")
                    writer.write("          <gdate>$postedDateOnly</gdate>\n")
                    writer.write("        </slot:value>\n")
                    writer.write("      </slot>\n")
                    if (txn.note.isNotBlank()) {
                        writer.write("      <slot>\n")
                        writer.write("        <slot:key>notes</slot:key>\n")
                        writer.write("        <slot:value type=\"string\">${xmlEscape(txn.note)}</slot:value>\n")
                        writer.write("      </slot>\n")
                    }
                    writer.write("    </trn:slots>\n")
                    writer.write("    <trn:splits>\n")
                    val txnSplits = splitsByTxn[txn.id] ?: emptyList()
                    for (split in txnSplits) {
                        val sign = if (split.type == SplitType.CREDIT) "-" else ""
                        val splitGuid = toGnuCashGuid(split.id)
                        val splitAccGuid = toGnuCashGuid(split.accountId)
                        val effectiveValueCents = if (split.valueCents > 0L) {
                            split.valueCents
                        } else if (split.currencyCode.equals(txn.currencyCode, ignoreCase = true)) {
                            split.amountCents
                        } else {
                            split.valueCents
                        }
                        writer.write("      <trn:split>\n")
                        writer.write("        <split:id type=\"guid\">$splitGuid</split:id>\n")
                        if (split.memo.isNotBlank()) {
                            writer.write("        <split:memo>${xmlEscape(split.memo)}</split:memo>\n")
                        }
                        if (split.action.isNotBlank()) {
                            writer.write("        <split:action>${xmlEscape(split.action)}</split:action>\n")
                        }
                        writer.write("        <split:reconciled-state>${sanitizeReconciledState(split.reconciledState)}</split:reconciled-state>\n")
                        writer.write("        <split:value>$sign$effectiveValueCents/100</split:value>\n")
                        writer.write("        <split:quantity>$sign${split.amountCents}/100</split:quantity>\n")
                        writer.write("        <split:account type=\"guid\">$splitAccGuid</split:account>\n")
                        writer.write("      </trn:split>\n")
                    }
                    writer.write("    </trn:splits>\n")
                    writer.write("  </gnc:transaction>\n")
                    tickProgress()
                }

                writer.write("</gnc:book>\n")
                writer.write("</gnc-v2>\n")
                return false
            }
        }
    }

    private fun normalizeCommoditySpace(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.isEmpty() || trimmed.equals("ISO4217", ignoreCase = true)) "CURRENCY" else trimmed
    }

    private fun sanitizeReconciledState(raw: String): String {
        val code = raw.trim().lowercase(Locale.US)
        return if (code in setOf("n", "c", "y", "f", "v")) code else "n"
    }

    private fun sanitizeGnuCashAccountType(rawGncType: String?, fallback: com.example.model.AccountType): String {
        val validTypes = setOf(
            "BANK", "CASH", "CREDIT", "ASSET", "LIABILITY", "STOCK", "MUTUAL",
            "INCOME", "EXPENSE", "EQUITY", "RECEIVABLE", "PAYABLE", "TRADING"
        )
        val upper = rawGncType?.trim()?.uppercase(Locale.US)
        return if (upper != null && upper in validTypes) upper else fallback.name
    }

    private fun toGnuCashGuid(rawId: String): String {
        val trimmed = rawId.trim()
        if (trimmed.length == 32 && trimmed.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
            return trimmed.lowercase(Locale.US)
        }
        val stripped = trimmed.replace("-", "")
        if (stripped.length == 32 && stripped.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
            return stripped.lowercase(Locale.US)
        }
        return UUID.nameUUIDFromBytes(trimmed.toByteArray(Charsets.UTF_8)).toString().replace("-", "")
    }

    private fun orderAccountsTopologically(
        accounts: List<AccountEntity>,
        byId: Map<String, AccountEntity>
    ): List<AccountEntity> {
        val ordered = ArrayList<AccountEntity>(accounts.size)
        val visited = HashSet<String>(accounts.size * 2)
        val visiting = HashSet<String>()

        fun visit(acc: AccountEntity) {
            if (acc.id in visited || !visiting.add(acc.id)) return
            val parentId = acc.parentId
            if (parentId != null && parentId != acc.id) {
                byId[parentId]?.let { visit(it) }
            }
            visiting.remove(acc.id)
            visited.add(acc.id)
            ordered.add(acc)
        }

        for (acc in accounts) {
            visit(acc)
        }
        return ordered
    }

    /** Fast zero-Formatter decimal conversion from cents (e.g., 12345 -> "123.45"). */
    private fun formatCentsDecimal(cents: Long): String {
        val absVal = kotlin.math.abs(cents)
        val whole = absVal / 100L
        val frac = absVal % 100L
        val prefix = if (cents < 0) "-" else ""
        return if (frac < 10) "$prefix$whole.0$frac" else "$prefix$whole.$frac"
    }

    private fun xmlEscape(text: String): String {
        var needsEscape = false
        for (ch in text) {
            if (ch == '&' || ch == '<' || ch == '>' || ch == '"' || ch == '\'') {
                needsEscape = true
                break
            }
        }
        if (!needsEscape) return text
        val sb = StringBuilder(text.length + 16)
        for (ch in text) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
        }
    }
}
