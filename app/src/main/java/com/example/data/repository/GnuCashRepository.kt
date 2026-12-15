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
import com.example.data.git.CommitOrigin
import com.example.data.git.DiffEntityKind
import com.example.data.git.DiffOpKind
import com.example.data.git.LedgerCommit
import com.example.data.git.LedgerDiffOp
import com.example.data.git.LedgerGitStore
import com.example.data.git.LedgerStateSnapshot
import com.example.data.git.TransactionSnapshot
import com.example.data.git.semanticallyEquals
import com.example.data.importexport.GnuCashImportSummary
import com.example.data.importexport.ImportMode
import com.example.data.importexport.ImportPhase
import com.example.data.importexport.ImportProgressUpdate
import com.example.data.importexport.ParsedGnuCashBook
import com.example.data.local.AppDatabase
import com.example.ui.i18n.AppLanguage
import com.example.ui.util.CurrencyUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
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
    val mimeType: String,
    val isGzip: Boolean = false,
    val isGnuCashXml: Boolean = false
) {
    GNUCASH_GZIP("GnuCash (.gnucash)", "gnucash", "application/x-gnucash", isGzip = true, isGnuCashXml = true),
    GNUCASH_GNCA("GnuCash Pocket (.gnca)", "gnca", "application/x-gnucash", isGzip = true, isGnuCashXml = true),
    GNUCASH_XML("GnuCash XML (.xml)", "xml", "application/xml", isGzip = false, isGnuCashXml = true),
    QIF("QIF (.qif)", "qif", "application/qif"),
    CSV("CSV (.csv)", "csv", "text/csv"),
    INTERACTIVE_HTML("Interactive Report (.html)", "html", "text/html");

    fun defaultFileName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        return "gnucash_pocket_plus_$stamp.$extension"
    }

    fun suggestedFileName(linkedFileName: String?, incremental: Boolean = false): String {
        if (incremental || linkedFileName.isNullOrBlank()) return defaultFileName()
        val base = linkedFileName
            .replace(
                Regex("""(\.gnucash\.gz|\.gnca\.gz|\.xml\.gz|\.gnucash|\.gnca|\.xml|\.qif|\.csv|\.txt|\.gz)$""", RegexOption.IGNORE_CASE),
                ""
            )
            .trim()
            .ifEmpty { "gnucash_pocket_plus" }
        return "$base.$extension"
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

sealed class AccountDeleteResult {
    data class Deleted(val accountName: String, val deletedTransactionsCount: Int) : AccountDeleteResult()
    data class BlockedHasChildren(val accountName: String, val childCount: Int) : AccountDeleteResult()
    data object NotFound : AccountDeleteResult()
}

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

@OptIn(ExperimentalCoroutinesApi::class)
class GnuCashRepository(
    private val dao: GnuCashDao,
    private val db: AppDatabase? = null,
    private val gitStore: LedgerGitStore? = null,
    private val gitBookId: String? = null
) {

    // Incremented after bulk Room transactions commit so WAL readers & InvalidationTracker
    // always re-query fresh committed rows for transactions, splits, and accounts.
    private val bulkDataEpoch = MutableStateFlow(0L)

    private fun recordDiffCommit(
        origin: CommitOrigin,
        message: String,
        ops: List<LedgerDiffOp>
    ): LedgerCommit? {
        val store = gitStore ?: return null
        val bookId = gitBookId?.takeIf { it.isNotBlank() } ?: return null
        if (ops.isEmpty()) return null
        return runCatching {
            store.appendCommit(bookId = bookId, origin = origin, message = message, ops = ops)
        }.getOrNull()
    }

    private fun formatTxnDiffLabel(txn: TransactionEntity, splits: List<SplitEntity>): String {
        val debitSum = splits.filter { it.type == SplitType.DEBIT }.sumOf { it.valueCents }
        val amt = debitSum.takeIf { it > 0L } ?: splits.maxOfOrNull { it.amountCents } ?: 0L
        val formatted = String.format(Locale.US, "%.2f", amt / 100.0)
        val cleanTitle = txn.title.trim().ifBlank { "Transaction" }
        return "$cleanTitle · $formatted ${txn.currencyCode}"
    }

    suspend fun captureStateSnapshot(): LedgerStateSnapshot = withContext(Dispatchers.IO) {
        LedgerStateSnapshot(
            accounts = dao.getAllAccounts(),
            transactions = dao.getAllTransactions(),
            splits = dao.getAllSplits()
        )
    }

    /**
     * Applies a list of semantic [LedgerDiffOp] patches atomically (used by single-commit Revert).
     * Ordering guarantees foreign-key integrity: add/update accounts -> add/update txns -> delete txns -> delete accounts.
     */
    suspend fun applyDiffOps(
        ops: List<LedgerDiffOp>,
        origin: CommitOrigin,
        message: String
    ): LedgerCommit? = withContext(Dispatchers.IO) {
        if (ops.isEmpty()) return@withContext null
        val applyBlock: suspend () -> Unit = {
            // 1. Add / Update accounts first
            ops.filter { it.entityKind == DiffEntityKind.ACCOUNT && it.opKind != DiffOpKind.DELETE }
                .forEach { op -> op.afterAccount?.let { dao.insertAccount(it) } }

            // 2. Add / Update transactions + splits
            ops.filter { it.entityKind == DiffEntityKind.TRANSACTION && it.opKind != DiffOpKind.DELETE }
                .forEach { op ->
                    op.afterTxn?.let { snap ->
                        dao.insertTransactionWithSplits(snap.transaction, snap.splits)
                    }
                }

            // 3. Delete transactions + splits
            ops.filter { it.entityKind == DiffEntityKind.TRANSACTION && it.opKind == DiffOpKind.DELETE }
                .forEach { op ->
                    dao.deleteSplitsForTransaction(op.entityId)
                    dao.deleteTransactionById(op.entityId)
                }

            // 4. Delete accounts last
            ops.filter { it.entityKind == DiffEntityKind.ACCOUNT && it.opKind == DiffOpKind.DELETE }
                .forEach { op ->
                    dao.getAccountById(op.entityId)?.let { dao.deleteAccount(it) }
                }
        }
        if (db != null) {
            db.withTransaction { applyBlock() }
        } else {
            applyBlock()
        }
        recordDiffCommit(origin = origin, message = message, ops = ops)
    }

    suspend fun initializeIfNeeded(
        language: AppLanguage = AppLanguage.TURKISH,
        ledgerCurrency: String = SupportedCurrencies.DEFAULT_CODE
    ) = withContext(Dispatchers.IO) {
        if (dao.getAllExchangeRates().isEmpty()) {
            dao.insertExchangeRates(InitialData.getDefaultExchangeRates())
        }
        if (dao.getAccountCount() == 0) {
            resetToDefaultData(language, ledgerCurrency)
        }
    }

    suspend fun resetToDefaultData(
        language: AppLanguage = AppLanguage.TURKISH,
        ledgerCurrency: String = SupportedCurrencies.DEFAULT_CODE
    ) = withContext(Dispatchers.IO) {
        dao.deleteAllSplits()
        dao.deleteAllTransactions()
        dao.deleteAllAccounts()
        dao.deleteAllScheduledTransactions()
        dao.deleteAllPendingProposals()
        dao.deleteAllVoiceMemos()

        dao.insertExchangeRates(InitialData.getDefaultExchangeRates())
        dao.insertAccounts(InitialData.getDefaultAccounts(language, ledgerCurrency))

        for ((txn, splits) in InitialData.getDefaultTransactions(language, ledgerCurrency)) {
            dao.insertTransactionWithSplits(txn, splits)
        }

        for (sched in InitialData.getDefaultScheduled(language, ledgerCurrency)) {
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

        val validImportedTxnIds = txnsWithSplits.mapTo(HashSet(txnsWithSplits.size)) { it.id }
        val validSplits = book.splits.filter { it.transactionId in validImportedTxnIds }
        val droppedSplitsCount = (book.splits.size - validSplits.size).coerceAtLeast(0)

        if (db != null) {
            db.withTransaction {
                if (replaceExisting) {
                    dao.deleteAllSplits()
                    dao.deleteAllTransactions()
                    dao.deleteAllAccounts()
                    dao.deleteAllPendingProposals()
                    dao.deleteAllScheduledTransactions()
                    dao.deleteAllHistoricalRates()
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
                    if (!replaceExisting) {
                        // In MERGE_LEDGER mode, batch-clear old splits of updated transactions before upserting new splits
                        // so changed/regenerated split GUIDs never leave duplicate splits behind.
                        txnsWithSplits.map { it.id }.chunked(500).forEach { ids ->
                            dao.deleteSplitsForTransactions(ids)
                        }
                    }
                    txnsWithSplits.chunked(500).forEach {
                        dao.insertTransactions(it)
                        reportSaveChunk(it.size)
                    }
                }
                if (validSplits.isNotEmpty()) {
                    validSplits.chunked(500).forEach {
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
                splits = validSplits
            )
            if (book.historicalRates.isNotEmpty()) {
                dao.insertHistoricalRates(book.historicalRates)
            }
        }

        db?.invalidationTracker?.refreshVersionsAsync()
        bulkDataEpoch.value = bulkDataEpoch.value + 1L

        onProgress?.invoke(
            ImportProgressUpdate(
                phase = ImportPhase.SAVING,
                progress = 1.0f,
                accountsCount = book.accounts.size,
                transactionsCount = txnsWithSplits.size,
                splitsCount = validSplits.size
            )
        )

        GnuCashImportSummary(
            formatLabel = book.formatLabel,
            accountsImported = book.accounts.size,
            transactionsImported = txnsWithSplits.size,
            splitsImported = validSplits.size,
            currencies = book.detectedCurrencies.sorted(),
            durationMs = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(1L),
            droppedSplitsCount = droppedSplitsCount
        )
    }

    // --- Exchange Rates ---
    val exchangeRatesFlow: Flow<List<ExchangeRate>> = bulkDataEpoch.flatMapLatest {
        dao.getExchangeRatesFlow()
            .map { entities ->
                if (entities.isEmpty()) {
                    SupportedCurrencies.ALL.map { ExchangeRate(it.code, it.defaultRateToTry) }
                } else {
                    entities.map { ExchangeRate(it.currencyCode, it.rateToTry, it.updatedAt) }
                }
            }
    }.flowOn(Dispatchers.Default)

    suspend fun getRatesMap(): Map<String, Double> = withContext(Dispatchers.IO) {
        val dbRates = dao.getAllExchangeRates()
        if (dbRates.isEmpty()) {
            SupportedCurrencies.ALL.associate { it.code to it.defaultRateToTry }
        } else {
            dbRates.associate { it.currencyCode to it.rateToTry }
        }
    }

    val historicalRatesFlow: Flow<List<HistoricalRateEntity>> = bulkDataEpoch.flatMapLatest {
        dao.getHistoricalRatesFlow()
    }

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

        val nonAlphaRegex = Regex("[^a-z]+")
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
            val tokens = normTitleAscii.split(nonAlphaRegex).filter { it.length >= 4 && it !in stopWords }.distinct()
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

    data class AccountsBundle(
        val tree: List<Account> = emptyList(),
        val flat: List<Account> = emptyList()
    )

    /**
     * Single-pass shared flow computing BOTH the rolled-up account tree and flat accounts from a single
     * Room subscription and one split-balance pass (cuts DB reads and balance math in half on every write).
     */
    fun observeAccountsBundle(baseCurrencyFlow: Flow<String>): Flow<AccountsBundle> = bulkDataEpoch.flatMapLatest {
        combine(
            dao.getAllAccountsFlow(),
            dao.getAllSplitsFlow(),
            exchangeRatesFlow,
            baseCurrencyFlow
        ) { accountEntities, splits, ratesList, baseCurrency ->
            val ratesMap = HashMap<String, Double>(ratesList.size * 2 + 2)
            for (r in ratesList) {
                ratesMap[r.currencyCode] = r.rateToTry
            }
            val directBalancesMicros = computeDirectBalancesMicros(accountEntities, splits, ratesMap)

            val baseAccounts = ArrayList<Account>(accountEntities.size)
            val accountById = HashMap<String, Account>(accountEntities.size * 2)
            for (entity in accountEntities) {
                val directMicros = directBalancesMicros[entity.id] ?: 0L
                val direct = CurrencyUtils.microsToCents(directMicros)
                val directBase = CurrencyUtils.convertMicrosToCents(directMicros, entity.currency, baseCurrency, ratesMap)
                val acc = Account(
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
                baseAccounts.add(acc)
                accountById[acc.id] = acc
            }

            val childrenByParent = HashMap<String, MutableList<Account>>()
            for (acc in baseAccounts) {
                val pid = acc.parentId
                if (pid != null && pid != acc.id && pid in accountById) {
                    childrenByParent.getOrPut(pid) { ArrayList() }.add(acc)
                }
            }

            val memoTotalBase = HashMap<String, Long>(baseAccounts.size * 2)
            val visiting = HashSet<String>()

            fun computeTotalBaseCents(accId: String): Long {
                memoTotalBase[accId]?.let { return it }
                if (!visiting.add(accId)) return 0L
                val acc = accountById[accId]
                var sum = acc?.totalBalanceBaseCents ?: 0L
                val children = childrenByParent[accId]
                if (children != null) {
                    for (i in children.indices) {
                        sum += computeTotalBaseCents(children[i].id)
                    }
                }
                visiting.remove(accId)
                memoTotalBase[accId] = sum
                return sum
            }

            val rolledUp = ArrayList<Account>(baseAccounts.size)
            val rolledUpMap = HashMap<String, Account>(baseAccounts.size * 2)
            for (acc in baseAccounts) {
                val totalBase = computeTotalBaseCents(acc.id)
                val totalNative = if (childrenByParent[acc.id].isNullOrEmpty()) {
                    acc.directBalanceCents
                } else {
                    CurrencyUtils.convertCents(totalBase, baseCurrency, acc.currency, ratesMap)
                }
                val updated = acc.copy(
                    totalBalanceCents = totalNative,
                    totalBalanceBaseCents = totalBase
                )
                rolledUp.add(updated)
                rolledUpMap[updated.id] = updated
            }

            val treeVisiting = HashSet<String>()
            fun buildTree(acc: Account, depth: Int = 0): Account {
                if (depth > 20 || !treeVisiting.add(acc.id)) return acc.copy(subAccounts = emptyList())
                val rawChildren = childrenByParent[acc.id]
                val builtChildren = if (rawChildren.isNullOrEmpty()) {
                    emptyList()
                } else {
                    val out = ArrayList<Account>(rawChildren.size)
                    for (i in rawChildren.indices) {
                        val child = rolledUpMap[rawChildren[i].id] ?: continue
                        out.add(buildTree(child, depth + 1))
                    }
                    out
                }
                treeVisiting.remove(acc.id)
                return acc.copy(subAccounts = builtChildren)
            }

            val tree = ArrayList<Account>()
            for (acc in rolledUp) {
                if (acc.parentId == null || acc.parentId == acc.id || acc.parentId !in accountById) {
                    tree.add(buildTree(acc))
                }
            }
            AccountsBundle(tree = tree, flat = rolledUp)
        }
    }.flowOn(Dispatchers.Default)

    // --- Observable Accounts with Multi-Currency Rollup ---
    fun observeAccountsTree(baseCurrencyFlow: Flow<String>): Flow<List<Account>> =
        observeAccountsBundle(baseCurrencyFlow).map { it.tree }

    fun observeFlatAccounts(baseCurrencyFlow: Flow<String>): Flow<List<Account>> =
        observeAccountsBundle(baseCurrencyFlow).map { it.flat }

    private fun computeDirectBalancesMicros(
        accountEntities: List<AccountEntity>,
        splits: List<SplitEntity>,
        ratesMap: Map<String, Double>
    ): Map<String, Long> {
        val directBalances = HashMap<String, Long>(accountEntities.size * 2)
        val accountMap = HashMap<String, AccountEntity>(accountEntities.size * 2)
        for (i in accountEntities.indices) {
            val acc = accountEntities[i]
            accountMap[acc.id] = acc
        }
        for (i in splits.indices) {
            val split = splits[i]
            val acc = accountMap[split.accountId] ?: continue
            val current = directBalances[acc.id] ?: 0L
            val amountInAccountCurrencyMicros = CurrencyUtils.convertMicros(
                split.effectiveAmountMicros,
                split.currencyCode,
                acc.currency,
                ratesMap
            )
            val isNormalDebit = acc.type.normalBalance == BalanceSide.DEBIT
            val delta = if (isNormalDebit) {
                if (split.type == SplitType.DEBIT) amountInAccountCurrencyMicros else -amountInAccountCurrencyMicros
            } else {
                if (split.type == SplitType.CREDIT) amountInAccountCurrencyMicros else -amountInAccountCurrencyMicros
            }
            directBalances[acc.id] = current + delta
        }
        return directBalances
    }

    // --- Observable Transactions with Splits ---
    val transactionsFlow: Flow<List<TransactionWithSplits>> = bulkDataEpoch.flatMapLatest {
        combine(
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
                        action = s.action,
                        amountMicros = s.amountMicros,
                        valueMicros = s.valueMicros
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

    suspend fun acceptProposal(proposal: PendingAiProposal): Boolean = withContext(Dispatchers.IO) {
        if (proposal.amountCents <= 0L ||
            proposal.fromAccountId.isBlank() ||
            proposal.toAccountId.isBlank() ||
            proposal.fromAccountId == proposal.toAccountId
        ) {
            return@withContext false
        }
        if (dao.getAccountById(proposal.fromAccountId) == null || dao.getAccountById(proposal.toAccountId) == null) {
            return@withContext false
        }
        saveSimpleTransfer(
            title = proposal.title.trim(),
            timestamp = proposal.createdAt,
            note = proposal.note.trim(),
            fromAccountId = proposal.fromAccountId,
            toAccountId = proposal.toAccountId,
            amountCents = proposal.amountCents,
            currencyCode = proposal.currencyCode
        )
        if (proposal.title.isNotBlank()) {
            learnMerchantRule(
                title = proposal.title.trim(),
                fromAccountId = proposal.fromAccountId,
                toAccountId = proposal.toAccountId,
                currencyCode = proposal.currencyCode
            )
        }
        dao.deletePendingProposal(proposal.id)
        true
    }

    suspend fun acceptProposalsBatch(proposals: List<PendingAiProposal>): Int = withContext(Dispatchers.IO) {
        var accepted = 0
        for (p in proposals) {
            if (acceptProposal(p)) accepted++
        }
        accepted
    }

    // --- Ledger CRUD Operations ---
    suspend fun saveSimpleTransfer(
        id: String = newGnuCashGuid(),
        title: String,
        timestamp: Long,
        note: String,
        fromAccountId: String,
        toAccountId: String,
        amountCents: Long,
        currencyCode: String = SupportedCurrencies.DEFAULT_CODE,
        transactionNumber: String = "",
        amountMicros: Long = 0L
    ) = withContext(Dispatchers.IO) {
        val inputMicros = if (amountMicros > 0L) amountMicros else CurrencyUtils.centsToMicros(amountCents)
        require(inputMicros > 0L) { "Transfer amount must be positive." }
        require(fromAccountId.isNotBlank() && toAccountId.isNotBlank()) { "Source and destination accounts are required." }
        require(fromAccountId != toAccountId) { "Source and destination accounts must be different." }

        val ratesMap = getRatesMap()
        val fromAcc = dao.getAccountById(fromAccountId)
        val toAcc = dao.getAccountById(toAccountId)
        val fromCurr = fromAcc?.currency?.ifBlank { currencyCode } ?: currencyCode
        val toCurr = toAcc?.currency?.ifBlank { currencyCode } ?: currencyCode

        val toAmountMicros = CurrencyUtils.convertMicros(inputMicros, currencyCode, toCurr, ratesMap)
        val fromAmountMicros = CurrencyUtils.convertMicros(inputMicros, currencyCode, fromCurr, ratesMap)
        val toAmountCents = CurrencyUtils.microsToCents(toAmountMicros)
        val fromAmountCents = CurrencyUtils.microsToCents(fromAmountMicros)

        // GnuCash compatibility guard:
        // When user enters an amount in an external Input Currency (e.g. USD or custom BTC)
        // for two accounts sharing a native currency (e.g. TRY -> TRY), automatically convert
        // and persist natively in the accounts' currency so the .gnucash ledger stays 100% pure.
        val (effectiveTxnCurrency, effectiveValueMicros) = when {
            fromCurr.equals(toCurr, ignoreCase = true) -> fromCurr to toAmountMicros
            currencyCode.equals(toCurr, ignoreCase = true) -> toCurr to toAmountMicros
            currencyCode.equals(fromCurr, ignoreCase = true) -> fromCurr to fromAmountMicros
            else -> toCurr to toAmountMicros
        }
        val effectiveValueCents = CurrencyUtils.microsToCents(effectiveValueMicros)
        val nowMs = System.currentTimeMillis()

        val splits = listOf(
            Split(
                id = newGnuCashGuid(),
                transactionId = id,
                accountId = toAccountId,
                amountCents = toAmountCents,
                type = SplitType.DEBIT,
                currencyCode = toCurr,
                memo = note,
                reconciledState = "n",
                valueCents = effectiveValueCents,
                amountMicros = toAmountMicros,
                valueMicros = effectiveValueMicros
            ),
            Split(
                id = newGnuCashGuid(),
                transactionId = id,
                accountId = fromAccountId,
                amountCents = fromAmountCents,
                type = SplitType.CREDIT,
                currencyCode = fromCurr,
                memo = note,
                reconciledState = "n",
                valueCents = effectiveValueCents,
                amountMicros = fromAmountMicros,
                valueMicros = effectiveValueMicros
            )
        )
        saveTransaction(
            TransactionWithSplits(
                id = id,
                title = title,
                timestamp = timestamp,
                note = note,
                transactionNumber = transactionNumber,
                currencyCode = effectiveTxnCurrency,
                dateEntered = nowMs,
                splits = splits
            )
        )
        learnMerchantRule(
            title = title,
            fromAccountId = fromAccountId,
            toAccountId = toAccountId,
            currencyCode = effectiveTxnCurrency
        )
    }

    suspend fun saveTransaction(txn: TransactionWithSplits) = withContext(Dispatchers.IO) {
        require(txn.splits.size >= 2) {
            "Double-entry violation: a transaction must have at least 2 splits."
        }
        require(txn.splits.all {
            it.amountCents >= 0L && it.valueCents >= 0L &&
                it.effectiveAmountMicros >= 0L && it.effectiveValueMicros >= 0L
        }) {
            "Split amounts and values must be non-negative."
        }
        require(txn.isBalanced) {
            "Double-entry violation: debits and credits must balance."
        }

        val beforeTxnEntity = dao.getTransactionById(txn.id)
        val beforeSplits = if (beforeTxnEntity != null) dao.getSplitsForTransaction(txn.id) else emptyList()
        val beforeSnap = beforeTxnEntity?.let { TransactionSnapshot(it, beforeSplits) }
        val nowMs = System.currentTimeMillis()

        val splitEntities = txn.splits.map { s ->
            val amtMicros = s.effectiveAmountMicros
            val valMicros = s.effectiveValueMicros
            SplitEntity(
                id = if (s.id.isBlank()) newGnuCashGuid() else s.id,
                transactionId = txn.id,
                accountId = s.accountId,
                amountCents = CurrencyUtils.microsToCents(amtMicros),
                type = s.type,
                currencyCode = s.currencyCode,
                memo = s.memo,
                reconciledState = s.reconciledState,
                valueCents = CurrencyUtils.microsToCents(valMicros),
                action = s.action,
                amountMicros = amtMicros,
                valueMicros = valMicros
            )
        }
        val candidateEntity = TransactionEntity(
            id = txn.id,
            title = txn.title,
            timestamp = txn.timestamp,
            note = txn.note,
            transactionNumber = txn.transactionNumber,
            currencyCode = txn.currencyCode,
            isRecurring = txn.isRecurring,
            recurrenceRule = txn.recurrenceRule,
            dateEntered = if (txn.dateEntered > 0L) txn.dateEntered else nowMs
        )
        val changedExisting = beforeSnap != null && !beforeSnap.semanticallyEquals(TransactionSnapshot(candidateEntity, splitEntities))
        val entity = if (changedExisting) {
            candidateEntity.copy(dateEntered = nowMs)
        } else {
            candidateEntity
        }
        dao.insertTransactionWithSplits(entity, splitEntities)

        val afterSnap = TransactionSnapshot(entity, splitEntities)
        val afterLabel = formatTxnDiffLabel(entity, splitEntities)
        if (beforeSnap == null) {
            recordDiffCommit(
                origin = CommitOrigin.LOCAL_EDIT,
                message = "+ $afterLabel",
                ops = listOf(
                    LedgerDiffOp(
                        entityKind = DiffEntityKind.TRANSACTION,
                        entityId = entity.id,
                        opKind = DiffOpKind.ADD,
                        summaryLabel = afterLabel,
                        beforeTxn = null,
                        afterTxn = afterSnap
                    )
                )
            )
        } else if (!beforeSnap.semanticallyEquals(afterSnap)) {
            val beforeLabel = formatTxnDiffLabel(beforeSnap.transaction, beforeSnap.splits)
            recordDiffCommit(
                origin = CommitOrigin.LOCAL_EDIT,
                message = "~ $afterLabel",
                ops = listOf(
                    LedgerDiffOp(
                        entityKind = DiffEntityKind.TRANSACTION,
                        entityId = entity.id,
                        opKind = DiffOpKind.UPDATE,
                        summaryLabel = afterLabel,
                        detailText = "$beforeLabel → $afterLabel",
                        beforeTxn = beforeSnap,
                        afterTxn = afterSnap
                    )
                )
            )
        }
    }

    suspend fun deleteTransaction(transactionId: String) = withContext(Dispatchers.IO) {
        val beforeTxnEntity = dao.getTransactionById(transactionId)
        val beforeSplits = if (beforeTxnEntity != null) dao.getSplitsForTransaction(transactionId) else emptyList()
        dao.deleteSplitsForTransaction(transactionId)
        dao.deleteTransactionById(transactionId)

        if (beforeTxnEntity != null) {
            val beforeLabel = formatTxnDiffLabel(beforeTxnEntity, beforeSplits)
            recordDiffCommit(
                origin = CommitOrigin.LOCAL_EDIT,
                message = "- $beforeLabel",
                ops = listOf(
                    LedgerDiffOp(
                        entityKind = DiffEntityKind.TRANSACTION,
                        entityId = transactionId,
                        opKind = DiffOpKind.DELETE,
                        summaryLabel = beforeLabel,
                        beforeTxn = TransactionSnapshot(beforeTxnEntity, beforeSplits),
                        afterTxn = null
                    )
                )
            )
        }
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

    val accountLastUsedFlow: Flow<Map<String, Long>> = bulkDataEpoch.flatMapLatest {
        dao.getAccountLastUsedFlow()
            .map { list -> list.associate { it.accountId to it.lastUsedAt } }
    }.flowOn(Dispatchers.Default)

    suspend fun setAccountFavorite(accountId: String, isFavorite: Boolean) = withContext(Dispatchers.IO) {
        val before = dao.getAccountById(accountId)
        dao.setAccountFavorite(accountId, isFavorite)
        if (before != null && before.isFavorite != isFavorite) {
            val after = before.copy(isFavorite = isFavorite)
            val label = "${after.name} (${after.currency})"
            recordDiffCommit(
                origin = CommitOrigin.LOCAL_EDIT,
                message = "~ $label",
                ops = listOf(
                    LedgerDiffOp(
                        entityKind = DiffEntityKind.ACCOUNT,
                        entityId = after.id,
                        opKind = DiffOpKind.UPDATE,
                        summaryLabel = label,
                        detailText = if (isFavorite) "★ Favorite" else "☆ Unfavorite",
                        beforeAccount = before,
                        afterAccount = after
                    )
                )
            )
        }
    }

    suspend fun saveAccount(account: Account) = withContext(Dispatchers.IO) {
        val id = if (account.id.isBlank()) newGnuCashGuid() else account.id
        val before = dao.getAccountById(id)
        val entity = AccountEntity(
            id = id,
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
        val label = "${entity.name} (${entity.currency})"
        if (before == null) {
            recordDiffCommit(
                origin = CommitOrigin.LOCAL_EDIT,
                message = "+ $label",
                ops = listOf(
                    LedgerDiffOp(
                        entityKind = DiffEntityKind.ACCOUNT,
                        entityId = entity.id,
                        opKind = DiffOpKind.ADD,
                        summaryLabel = label,
                        beforeAccount = null,
                        afterAccount = entity
                    )
                )
            )
        } else if (!before.semanticallyEquals(entity)) {
            recordDiffCommit(
                origin = CommitOrigin.LOCAL_EDIT,
                message = "~ $label",
                ops = listOf(
                    LedgerDiffOp(
                        entityKind = DiffEntityKind.ACCOUNT,
                        entityId = entity.id,
                        opKind = DiffOpKind.UPDATE,
                        summaryLabel = label,
                        detailText = "${before.name} (${before.currency}) → $label",
                        beforeAccount = before,
                        afterAccount = entity
                    )
                )
            )
        }
    }

    suspend fun deleteAccount(accountId: String): AccountDeleteResult = withContext(Dispatchers.IO) {
        val acc = dao.getAccountById(accountId) ?: return@withContext AccountDeleteResult.NotFound
        val childCount = dao.getChildAccountCount(accountId)
        if (childCount > 0) {
            return@withContext AccountDeleteResult.BlockedHasChildren(acc.name, childCount)
        }

        val affectedTxnIds = dao.getTransactionIdsForAccount(accountId)
        val deletedTxnOps = mutableListOf<LedgerDiffOp>()

        val deleteBlock: suspend () -> Unit = {
            for (txnId in affectedTxnIds) {
                val txnEntity = dao.getTransactionById(txnId) ?: continue
                val txnSplits = dao.getSplitsForTransaction(txnId)
                dao.deleteSplitsForTransaction(txnId)
                dao.deleteTransactionById(txnId)
                deletedTxnOps.add(
                    LedgerDiffOp(
                        entityKind = DiffEntityKind.TRANSACTION,
                        entityId = txnId,
                        opKind = DiffOpKind.DELETE,
                        summaryLabel = formatTxnDiffLabel(txnEntity, txnSplits),
                        beforeTxn = TransactionSnapshot(txnEntity, txnSplits),
                        afterTxn = null
                    )
                )
            }
            dao.deleteAccount(acc)
        }

        if (db != null) {
            db.withTransaction { deleteBlock() }
        } else {
            deleteBlock()
        }

        val label = "${acc.name} (${acc.currency})"
        val allOps = deletedTxnOps + LedgerDiffOp(
            entityKind = DiffEntityKind.ACCOUNT,
            entityId = acc.id,
            opKind = DiffOpKind.DELETE,
            summaryLabel = label,
            beforeAccount = acc,
            afterAccount = null
        )
        recordDiffCommit(
            origin = CommitOrigin.LOCAL_EDIT,
            message = if (deletedTxnOps.isEmpty()) "- $label" else "- $label (+${deletedTxnOps.size} txns)",
            ops = allOps
        )
        AccountDeleteResult.Deleted(acc.name, deletedTxnOps.size)
    }

    suspend fun updateSplitReconciledState(splitId: String, nextState: String) = withContext(Dispatchers.IO) {
        val targetSplit = dao.getAllSplits().firstOrNull { it.id == splitId }
        val beforeTxn = targetSplit?.let { dao.getTransactionById(it.transactionId) }
        val beforeSplits = targetSplit?.let { dao.getSplitsForTransaction(it.transactionId) }.orEmpty()

        dao.updateSplitReconciledState(splitId, nextState)

        if (targetSplit != null && beforeTxn != null && targetSplit.reconciledState != nextState) {
            val afterSplits = beforeSplits.map {
                if (it.id == splitId) it.copy(reconciledState = nextState) else it
            }
            val label = formatTxnDiffLabel(beforeTxn, afterSplits)
            recordDiffCommit(
                origin = CommitOrigin.LOCAL_EDIT,
                message = "~ $label",
                ops = listOf(
                    LedgerDiffOp(
                        entityKind = DiffEntityKind.TRANSACTION,
                        entityId = beforeTxn.id,
                        opKind = DiffOpKind.UPDATE,
                        summaryLabel = label,
                        detailText = "Reconcile: ${targetSplit.reconciledState} → $nextState",
                        beforeTxn = TransactionSnapshot(beforeTxn, beforeSplits),
                        afterTxn = TransactionSnapshot(beforeTxn, afterSplits)
                    )
                )
            )
        }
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
        if (sched.amountCents <= 0L || sched.fromAccountId == sched.toAccountId) {
            return@withContext
        }
        if (dao.getAccountById(sched.fromAccountId) == null || dao.getAccountById(sched.toAccountId) == null) {
            return@withContext
        }

        val now = System.currentTimeMillis()
        val preferredDay = java.util.Calendar.getInstance().apply {
            timeInMillis = sched.startDate.takeIf { it > 0L } ?: now
        }.get(java.util.Calendar.DAY_OF_MONTH)

        var nextDate = sched.frequency.nextRunDateFrom(sched.nextRunDate.takeIf { it > 0L } ?: now, preferredDay)
        var guard = 0
        while (nextDate <= now && guard < 120) {
            nextDate = sched.frequency.nextRunDateFrom(nextDate, preferredDay)
            guard++
        }
        if (nextDate <= now) {
            nextDate = sched.frequency.nextRunDateFrom(now, preferredDay)
        }

        val execBlock: suspend () -> Unit = {
            saveSimpleTransfer(
                title = sched.templateTitle,
                timestamp = now,
                note = sched.note.ifBlank { "Scheduled" },
                fromAccountId = sched.fromAccountId,
                toAccountId = sched.toAccountId,
                amountCents = sched.amountCents,
                currencyCode = sched.currencyCode
            )
            dao.updateScheduledTransaction(sched.copy(lastRunDate = now, nextRunDate = nextDate))
        }
        if (db != null) db.withTransaction { execBlock() } else execBlock()
    }

    /**
     * Automatically posts any enabled scheduled transactions whose [nextRunDate] has arrived,
     * advancing each schedule using true Gregorian calendar intervals without drifting.
     */
    suspend fun processDueScheduledTransactions(nowMs: Long = System.currentTimeMillis()): Int = withContext(Dispatchers.IO) {
        val dueList = dao.getDueScheduledTransactions(nowMs)
        if (dueList.isEmpty()) return@withContext 0
        var executedCount = 0

        for (sched in dueList) {
            if (sched.amountCents <= 0L || sched.fromAccountId == sched.toAccountId) continue
            if (dao.getAccountById(sched.fromAccountId) == null || dao.getAccountById(sched.toAccountId) == null) {
                continue
            }
            val preferredDay = java.util.Calendar.getInstance().apply {
                timeInMillis = sched.startDate.takeIf { it > 0L } ?: sched.nextRunDate
            }.get(java.util.Calendar.DAY_OF_MONTH)

            val processOne: suspend () -> Unit = {
                var runDate = sched.nextRunDate
                var lastPostedDate = sched.lastRunDate
                var runsForThisSchedule = 0
                while (runDate <= nowMs && runsForThisSchedule < 12) {
                    saveSimpleTransfer(
                        title = sched.templateTitle,
                        timestamp = runDate,
                        note = sched.note.ifBlank { "Scheduled" },
                        fromAccountId = sched.fromAccountId,
                        toAccountId = sched.toAccountId,
                        amountCents = sched.amountCents,
                        currencyCode = sched.currencyCode
                    )
                    lastPostedDate = runDate
                    executedCount++
                    runsForThisSchedule++
                    runDate = sched.frequency.nextRunDateFrom(runDate, preferredDay)
                }
                // If schedule was extremely overdue (>12 cycles), skip ahead past now so it doesn't loop forever
                var advanceGuard = 0
                while (runDate <= nowMs && advanceGuard < 120) {
                    runDate = sched.frequency.nextRunDateFrom(runDate, preferredDay)
                    advanceGuard++
                }
                if (runDate <= nowMs) {
                    runDate = sched.frequency.nextRunDateFrom(nowMs, preferredDay)
                }
                dao.updateScheduledTransaction(sched.copy(lastRunDate = lastPostedDate, nextRunDate = runDate))
            }
            if (db != null) db.withTransaction { processOne() } else processOne()
        }
        executedCount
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
        bookGuidOverride: String? = null,
        rootGuidOverride: String? = null,
        onProgress: ((ExportProgressUpdate) -> Unit)? = null
    ): GnuCashExportSummary = withContext(Dispatchers.IO) {
        val startedAt = System.currentTimeMillis()
        onProgress?.invoke(ExportProgressUpdate(ExportPhase.LOADING, 0.05f))

        // Read a single consistent SQLite snapshot so concurrent writes never produce a torn export
        suspend fun loadSnapshot() = Triple(
            dao.getAllAccounts(),
            dao.getAllTransactions(),
            dao.getAllSplits() to resolveExportPrices()
        )
        val (accountsList, allTransactions, splitsAndPrices) = if (db != null) {
            db.withTransaction { loadSnapshot() }
        } else {
            loadSnapshot()
        }
        val accountsById = accountsList.associateBy { it.id }
        val transactions = filterTransactionsForExport(allTransactions, sinceTimestampMs)
        val txnIds = transactions.map { it.id }.toHashSet()
        val allSplits = splitsAndPrices.first.filter { it.transactionId in txnIds }
        val splitsByTxn = allSplits.groupBy { it.transactionId }
        val priceEntries = splitsAndPrices.second

        val totalWorkItems = (
            (if (format.isGnuCashXml) accountsList.size else 0) +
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

        val bufferedOut = BufferedOutputStream(outputStream, 64 * 1024)
        val countingOut = CountingOutputStream(bufferedOut)
        val gzipOut: GZIPOutputStream? = if (format.isGzip) {
            GZIPOutputStream(countingOut, 64 * 1024)
        } else {
            null
        }
        val targetOut: OutputStream = gzipOut ?: countingOut

        val writer = BufferedWriter(OutputStreamWriter(targetOut, Charsets.UTF_8), 64 * 1024)
        try {
            writeExportToWriter(
                format = format,
                writer = writer,
                accountsList = accountsList,
                accountsById = accountsById,
                transactions = transactions,
                splitsByTxn = splitsByTxn,
                historicalPrices = priceEntries,
                bookId = bookId,
                bookGuidOverride = bookGuidOverride,
                rootGuidOverride = rootGuidOverride,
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
            gzipOut?.finish()
            gzipOut?.flush()
            countingOut.flush()
            bufferedOut.flush()
        } finally {
            writer.close()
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
        // Read a single consistent SQLite snapshot so concurrent writes never produce a torn export
        suspend fun loadSnapshot() = Triple(
            dao.getAllAccounts(),
            dao.getAllTransactions(),
            dao.getAllSplits() to resolveExportPrices()
        )
        val (accountsList, allTransactions, splitsAndPrices) = if (db != null) {
            db.withTransaction { loadSnapshot() }
        } else {
            loadSnapshot()
        }
        val accountsById = accountsList.associateBy { it.id }
        val transactions = filterTransactionsForExport(allTransactions, sinceTimestampMs)
        val txnIds = transactions.map { it.id }.toHashSet()
        val allSplits = splitsAndPrices.first.filter { it.transactionId in txnIds }
        val splitsByTxn = allSplits.groupBy { it.transactionId }
        val priceEntries = splitsAndPrices.second

        val sb = StringBuilder(minOf(maxChars + 512, 20_000))
        val previewFormat = if (format.isGnuCashXml) ExportFormat.GNUCASH_XML else format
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

    suspend fun computeIntegrityReport(): com.example.data.backup.LedgerIntegrityReport = withContext(Dispatchers.IO) {
        val accounts = dao.getAllAccounts()
        val transactions = dao.getAllTransactions()
        val splits = dao.getAllSplits()
        com.example.data.backup.LedgerBackupManager.computeLedgerIntegrity(accounts, transactions, splits)
    }

    private fun filterTransactionsForExport(
        allTransactions: List<TransactionEntity>,
        sinceTimestampMs: Long?
    ): List<TransactionEntity> {
        if (sinceTimestampMs == null || sinceTimestampMs <= 0L) return allTransactions
        val modifiedIds = HashSet<String>()
        val store = gitStore
        val bId = gitBookId?.takeIf { it.isNotBlank() }
        if (store != null && bId != null) {
            runCatching {
                store.loadCommits(bId, limit = 600)
                    .filter { it.timestampMs > sinceTimestampMs }
                    .forEach { commit ->
                        commit.ops
                            .filter { it.entityKind == DiffEntityKind.TRANSACTION && it.opKind != DiffOpKind.DELETE }
                            .forEach { op ->
                                modifiedIds.add(op.entityId)
                                modifiedIds.add(toGnuCashGuid(op.entityId))
                            }
                    }
            }
        }
        return allTransactions.filter { txn ->
            txn.timestamp > sinceTimestampMs ||
                txn.dateEntered > sinceTimestampMs ||
                txn.id in modifiedIds ||
                toGnuCashGuid(txn.id) in modifiedIds
        }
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
            bookGuidOverride: String? = null,
            rootGuidOverride: String? = null,
            maxChars: Int = Int.MAX_VALUE,
            currentLength: (() -> Int)? = null,
            onItemProgress: ((Int) -> Unit)? = null
        ): Boolean {
            val utc = java.util.TimeZone.getTimeZone("UTC")
            val localDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val utcDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = utc }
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
                    fun qifSafe(s: String): String = s.replace("\r\n", " ").replace('\r', ' ').replace('\n', ' ')
                    writer.write("!Type:Bank\n")
                    for (txn in transactions) {
                        if (hitLimit()) return true
                        writer.write("D")
                        writer.write(localDateFormat.format(Date(txn.timestamp)))
                        writer.write("\nP")
                        writer.write(qifSafe(txn.title))
                        writer.write("\n")
                        if (txn.note.isNotBlank()) {
                            writer.write("M")
                            writer.write(qifSafe(txn.note))
                            writer.write("\n")
                        }
                        if (txn.transactionNumber.isNotBlank()) {
                            writer.write("N")
                            writer.write(qifSafe(txn.transactionNumber))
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
                            writer.write(qifSafe(buildColonPath(split.accountId)))
                            writer.write("\n")
                            if (split.memo.isNotBlank()) {
                                writer.write("E")
                                writer.write(qifSafe(split.memo))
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
                    fun csvSafe(s: String): String = s.replace("\r\n", " ").replace('\r', ' ').replace('\n', ' ').replace("\"", "\"\"")
                    writer.write("Date,Transaction ID,Number,Description,Full Account Name,Split Type,Currency,Amount,Value,Memo,Reconciled\n")
                    for (txn in transactions) {
                        if (hitLimit()) return true
                        val dateStr = localDateFormat.format(Date(txn.timestamp))
                        val safeTitle = csvSafe(txn.title)
                        val txnSplits = splitsByTxn[txn.id] ?: emptyList()
                        for (split in txnSplits) {
                            val accName = csvSafe(buildColonPath(split.accountId))
                            val signedAmount = if (split.type == SplitType.CREDIT) -split.amountCents else split.amountCents
                            val effectiveValue = if (split.valueCents > 0L) split.valueCents else split.amountCents
                            val signedValue = if (split.type == SplitType.CREDIT) -effectiveValue else effectiveValue
                            writer.write("\"")
                            writer.write(dateStr)
                            writer.write("\",\"")
                            writer.write(txn.id)
                            writer.write("\",\"")
                            writer.write(csvSafe(txn.transactionNumber))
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
                            writer.write(csvSafe(split.memo))
                            writer.write("\",\"")
                            writer.write(sanitizeReconciledState(split.reconciledState))
                            writer.write("\"\n")
                        }
                        tickProgress()
                    }
                    return false
                }

                ExportFormat.GNUCASH_XML, ExportFormat.GNUCASH_GZIP, ExportFormat.GNUCASH_GNCA, ExportFormat.INTERACTIVE_HTML -> {
                    val bookGuid = bookGuidOverride?.takeIf { it.isNotBlank() }?.let { toGnuCashGuid(it) }
                        ?: toGnuCashGuid("alvetak-book-$bookId")
                    val rootGuid = rootGuidOverride?.takeIf { it.isNotBlank() }?.let { toGnuCashGuid(it) }
                        ?: toGnuCashGuid("alvetak-root-$bookId")

                    // Filter out any accidental ROOT account row so the file always has exactly one ROOT account
                    val rootSourceIds = accountsList
                        .filter {
                            it.gnuCashType.equals("ROOT", ignoreCase = true) ||
                                it.name.equals("Root Account", ignoreCase = true)
                        }
                        .map { it.id }
                        .toHashSet()
                    val nonRootAccounts = accountsList.filter { it.id !in rootSourceIds }
                    val nonRootById = nonRootAccounts.associateBy { it.id }

                    // Order accounts parent-before-child so GnuCash Desktop & GnuCash Pocket resolve parent GUIDs in 1 pass
                    val orderedAccounts = orderAccountsTopologically(nonRootAccounts, nonRootById)
                    val exportedAccountIds = orderedAccounts.map { it.id }.toHashSet()

                    // Pre-filter transactions to those with at least one valid split pointing to an exported account
                    val exportableTransactions = ArrayList<Pair<TransactionEntity, List<SplitEntity>>>(transactions.size)
                    for (txn in transactions) {
                        val validSplits = (splitsByTxn[txn.id] ?: emptyList()).filter { it.accountId in exportedAccountIds }
                        if (validSplits.isNotEmpty()) {
                            exportableTransactions.add(txn to validSplits)
                        }
                    }
                    // Export in canonical chronological order (oldest -> newest) matching GnuCash Desktop & GnuCash Pocket
                    exportableTransactions.sortWith(
                        compareBy<Pair<TransactionEntity, List<SplitEntity>>> { it.first.timestamp }
                            .thenBy { it.first.dateEntered }
                            .thenBy { it.first.id }
                    )

                    val bookCurrency = orderedAccounts
                        .asSequence()
                        .map { it.currency.trim() }
                        .filter { it.isNotBlank() }
                        .groupingBy { it }
                        .eachCount()
                        .entries
                        .sortedWith(
                            compareByDescending<Map.Entry<String, Int>> { it.value }
                                .thenByDescending { if (SupportedCurrencies.isIso4217(it.key)) 1 else 0 }
                        )
                        .firstOrNull()?.key
                        ?: exportableTransactions.firstOrNull { it.first.currencyCode.isNotBlank() }?.first?.currencyCode
                        ?: SupportedCurrencies.DEFAULT_CODE
                    val usedAccountCurrencies = orderedAccounts.map { it.currency.uppercase(Locale.US) }.toHashSet()

                    // Detect accounts/currencies carrying sub-cent micro-unit splits (e.g. ALT/XAU/BTC)
                    // so exported GnuCash XML preserves exact 6-decimal fractions without 2-decimal rounding loss.
                    val subCentAccounts = HashSet<String>()
                    val subCentCurrencies = HashSet<String>()
                    for ((txn, txnSplits) in exportableTransactions) {
                        val txnCurr = txn.currencyCode.ifBlank { bookCurrency }
                        for (split in txnSplits) {
                            if (split.effectiveAmountMicros % CurrencyUtils.MICROS_PER_CENT != 0L) {
                                subCentAccounts.add(split.accountId)
                                val accCurr = nonRootById[split.accountId]?.currency?.ifBlank { txnCurr } ?: txnCurr
                                subCentCurrencies.add(accCurr.uppercase(Locale.US))
                            }
                            if (split.effectiveValueMicros % CurrencyUtils.MICROS_PER_CENT != 0L) {
                                subCentCurrencies.add(txnCurr.uppercase(Locale.US))
                            }
                        }
                    }

                    // Filter historical prices strictly so commodity != currency, dates/rates are valid,
                    // and non-ISO custom view/input currencies never pollute GnuCash's ISO4217 pricedb
                    val validPrices = historicalPrices.filter { p ->
                        val code = p.currencyCode.uppercase(Locale.US)
                        code.isNotBlank() &&
                            code != "TRY" &&
                            (SupportedCurrencies.isIso4217(code) || code in usedAccountCurrencies) &&
                            p.rateToTry.isFinite() &&
                            p.rateToTry > 0.0 &&
                            isValidIsoDateKey(p.dateKey)
                    }

                    // Collect unique non-template commodities and track SCU/fractions
                    val commodities = linkedSetOf<Pair<String, String>>()
                    val commodityScuMap = HashMap<Pair<String, String>, Int>()
                    commodities.add(SupportedCurrencies.commoditySpaceFor(bookCurrency) to bookCurrency)
                    for (acc in orderedAccounts) {
                        val id = acc.currency.ifBlank { bookCurrency }
                        val rawSpace = normalizeCommoditySpace(acc.commoditySpace)
                        val space = if (rawSpace == "CURRENCY" && !SupportedCurrencies.isIso4217(id)) {
                            "USER"
                        } else {
                            rawSpace
                        }
                        if (!space.equals("template", ignoreCase = true)) {
                            val key = space to id
                            commodities.add(key)
                            if (acc.commodityScu > 0) {
                                commodityScuMap.putIfAbsent(key, acc.commodityScu)
                            }
                        }
                    }
                    for ((txn, _) in exportableTransactions) {
                        val id = txn.currencyCode.ifBlank { bookCurrency }
                        commodities.add(SupportedCurrencies.commoditySpaceFor(id) to id)
                    }
                    if (validPrices.isNotEmpty()) {
                        commodities.add("CURRENCY" to "TRY")
                        for (p in validPrices) {
                            commodities.add(SupportedCurrencies.commoditySpaceFor(p.currencyCode) to p.currencyCode)
                        }
                    }

                    writer.write("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n")
                    writer.write(
                        "<gnc-v2\n" +
                            "     xmlns:gnc=\"http://www.gnucash.org/XML/gnc\"\n" +
                            "     xmlns:act=\"http://www.gnucash.org/XML/act\"\n" +
                            "     xmlns:book=\"http://www.gnucash.org/XML/book\"\n" +
                            "     xmlns:cd=\"http://www.gnucash.org/XML/cd\"\n" +
                            "     xmlns:cmdty=\"http://www.gnucash.org/XML/cmdty\"\n" +
                            "     xmlns:price=\"http://www.gnucash.org/XML/price\"\n" +
                            "     xmlns:slot=\"http://www.gnucash.org/XML/slot\"\n" +
                            "     xmlns:split=\"http://www.gnucash.org/XML/split\"\n" +
                            "     xmlns:sx=\"http://www.gnucash.org/XML/sx\"\n" +
                            "     xmlns:trn=\"http://www.gnucash.org/XML/trn\"\n" +
                            "     xmlns:ts=\"http://www.gnucash.org/XML/ts\"\n" +
                            "     xmlns:fs=\"http://www.gnucash.org/XML/fs\"\n" +
                            "     xmlns:bgt=\"http://www.gnucash.org/XML/bgt\"\n" +
                            "     xmlns:recurrence=\"http://www.gnucash.org/XML/recurrence\"\n" +
                            "     xmlns:lot=\"http://www.gnucash.org/XML/lot\"\n" +
                            "     xmlns:addr=\"http://www.gnucash.org/XML/addr\"\n" +
                            "     xmlns:billterm=\"http://www.gnucash.org/XML/billterm\"\n" +
                            "     xmlns:bt-days=\"http://www.gnucash.org/XML/bt-days\"\n" +
                            "     xmlns:bt-prox=\"http://www.gnucash.org/XML/bt-prox\"\n" +
                            "     xmlns:cust=\"http://www.gnucash.org/XML/cust\"\n" +
                            "     xmlns:employee=\"http://www.gnucash.org/XML/employee\"\n" +
                            "     xmlns:entry=\"http://www.gnucash.org/XML/entry\"\n" +
                            "     xmlns:invoice=\"http://www.gnucash.org/XML/invoice\"\n" +
                            "     xmlns:job=\"http://www.gnucash.org/XML/job\"\n" +
                            "     xmlns:order=\"http://www.gnucash.org/XML/order\"\n" +
                            "     xmlns:owner=\"http://www.gnucash.org/XML/owner\"\n" +
                            "     xmlns:taxtable=\"http://www.gnucash.org/XML/taxtable\"\n" +
                            "     xmlns:tte=\"http://www.gnucash.org/XML/tte\"\n" +
                            "     xmlns:vendor=\"http://www.gnucash.org/XML/vendor\">\n"
                    )
                    writer.write("  <gnc:count-data cd:type=\"book\">1</gnc:count-data>\n")
                    writer.write("  <gnc:book version=\"2.0.0\">\n")
                    writer.write("    <book:id type=\"guid\">$bookGuid</book:id>\n")
                    writer.write("    <gnc:count-data cd:type=\"commodity\">${commodities.size}</gnc:count-data>\n")
                    writer.write("    <gnc:count-data cd:type=\"account\">${orderedAccounts.size + 1}</gnc:count-data>\n")
                    writer.write("    <gnc:count-data cd:type=\"transaction\">${exportableTransactions.size}</gnc:count-data>\n")
                    if (validPrices.isNotEmpty()) {
                        writer.write("    <gnc:count-data cd:type=\"price\">${validPrices.size}</gnc:count-data>\n")
                    }

                    for ((space, id) in commodities) {
                        if (hitLimit()) return true
                        val baseFraction = if (space == "CURRENCY") {
                            currencyFraction(id)
                        } else {
                            commodityScuMap[space to id] ?: 100
                        }
                        val fraction = if (id.uppercase(Locale.US) in subCentCurrencies) {
                            maxOf(baseFraction, 1_000_000)
                        } else {
                            baseFraction
                        }
                        writer.write("    <gnc:commodity version=\"2.0.0\">\n")
                        writer.write("      <cmdty:space>${xmlEscape(space)}</cmdty:space>\n")
                        writer.write("      <cmdty:id>${xmlEscape(id)}</cmdty:id>\n")
                        writer.write("      <cmdty:fraction>$fraction</cmdty:fraction>\n")
                        writer.write("    </gnc:commodity>\n")
                    }

                    // Mandatory GnuCash template commodity (expected by GnuCash Desktop & GnuCash Pocket)
                    writer.write("    <gnc:commodity version=\"2.0.0\">\n")
                    writer.write("      <cmdty:space>template</cmdty:space>\n")
                    writer.write("      <cmdty:id>template</cmdty:id>\n")
                    writer.write("      <cmdty:name>template</cmdty:name>\n")
                    writer.write("      <cmdty:xcode>template</cmdty:xcode>\n")
                    writer.write("      <cmdty:fraction>1</cmdty:fraction>\n")
                    writer.write("    </gnc:commodity>\n")

                    if (validPrices.isNotEmpty()) {
                        writer.write("    <gnc:pricedb version=\"1\">\n")
                        for (price in validPrices) {
                            if (hitLimit()) return true
                            val rawNum = kotlin.math.round(price.rateToTry * 10000.0).toLong().coerceAtLeast(1L)
                            val divisor = gcd(rawNum, 10000L)
                            val num = rawNum / divisor
                            val den = 10000L / divisor
                            val priceGuid = toGnuCashGuid("price_${price.dateKey}_${price.currencyCode}")
                            writer.write("      <price>\n")
                            writer.write("        <price:id type=\"guid\">$priceGuid</price:id>\n")
                            writer.write("        <price:commodity>\n")
                            writer.write("          <cmdty:space>${xmlEscape(SupportedCurrencies.commoditySpaceFor(price.currencyCode))}</cmdty:space>\n")
                            writer.write("          <cmdty:id>${xmlEscape(price.currencyCode)}</cmdty:id>\n")
                            writer.write("        </price:commodity>\n")
                            writer.write("        <price:currency>\n")
                            writer.write("          <cmdty:space>CURRENCY</cmdty:space>\n")
                            writer.write("          <cmdty:id>TRY</cmdty:id>\n")
                            writer.write("        </price:currency>\n")
                            writer.write("        <price:time>\n")
                            writer.write("          <ts:date>${xmlEscape(price.dateKey)} 00:00:00 +0000</ts:date>\n")
                            writer.write("        </price:time>\n")
                            writer.write("        <price:source>user:price</price:source>\n")
                            writer.write("        <price:type>last</price:type>\n")
                            writer.write("        <price:value>$num/$den</price:value>\n")
                            writer.write("      </price>\n")
                        }
                        writer.write("    </gnc:pricedb>\n")
                    }

                    val rootSpace = SupportedCurrencies.commoditySpaceFor(bookCurrency)
                    // Mandatory GnuCash Root Account (compatible with GnuCash Desktop 2.6–5.x & GnuCash Pocket)
                    writer.write("    <gnc:account version=\"2.0.0\">\n")
                    writer.write("      <act:name>Root Account</act:name>\n")
                    writer.write("      <act:id type=\"guid\">$rootGuid</act:id>\n")
                    writer.write("      <act:type>ROOT</act:type>\n")
                    writer.write("      <act:commodity>\n")
                    writer.write("        <cmdty:space>${xmlEscape(rootSpace)}</cmdty:space>\n")
                    writer.write("        <cmdty:id>${xmlEscape(bookCurrency)}</cmdty:id>\n")
                    writer.write("      </act:commodity>\n")
                    writer.write("      <act:commodity-scu>${currencyFraction(bookCurrency)}</act:commodity-scu>\n")
                    writer.write("    </gnc:account>\n")

                    for (acc in orderedAccounts) {
                        if (hitLimit()) return true
                        val accGuid = toGnuCashGuid(acc.id)
                        val parentGuid = if (acc.parentId != null && acc.parentId in exportedAccountIds && acc.parentId != acc.id) {
                            toGnuCashGuid(acc.parentId)
                        } else {
                            rootGuid
                        }
                        val gncType = sanitizeGnuCashAccountType(acc.gnuCashType, acc.type)
                        val accCurrency = acc.currency.ifBlank { bookCurrency }
                        val rawSpace = normalizeCommoditySpace(acc.commoditySpace)
                        val space = if (rawSpace == "CURRENCY" && !SupportedCurrencies.isIso4217(accCurrency)) {
                            "USER"
                        } else {
                            rawSpace
                        }
                        val baseScu = if (acc.commodityScu > 0) acc.commodityScu else currencyFraction(accCurrency)
                        val scu = if (acc.id in subCentAccounts || accCurrency.uppercase(Locale.US) in subCentCurrencies) {
                            maxOf(baseScu, 1_000_000)
                        } else {
                            baseScu
                        }
                        val gncColor = formatGnuCashRgbColor(acc.colorHex)

                        writer.write("    <gnc:account version=\"2.0.0\">\n")
                        writer.write("      <act:name>${xmlEscape(acc.name)}</act:name>\n")
                        writer.write("      <act:id type=\"guid\">$accGuid</act:id>\n")
                        writer.write("      <act:type>${xmlEscape(gncType)}</act:type>\n")
                        writer.write("      <act:commodity>\n")
                        writer.write("        <cmdty:space>${xmlEscape(space)}</cmdty:space>\n")
                        writer.write("        <cmdty:id>${xmlEscape(accCurrency)}</cmdty:id>\n")
                        writer.write("      </act:commodity>\n")
                        writer.write("      <act:commodity-scu>$scu</act:commodity-scu>\n")
                        if (acc.accountCode.isNotBlank()) {
                            writer.write("      <act:code>${xmlEscape(acc.accountCode)}</act:code>\n")
                        }
                        if (acc.description.isNotBlank()) {
                            writer.write("      <act:description>${xmlEscape(acc.description)}</act:description>\n")
                        }
                        if (acc.isPlaceholder || acc.isHidden || acc.isFavorite || gncColor != null) {
                            writer.write("      <act:slots>\n")
                            if (acc.isPlaceholder) {
                                writer.write("        <slot>\n")
                                writer.write("          <slot:key>placeholder</slot:key>\n")
                                writer.write("          <slot:value type=\"string\">true</slot:value>\n")
                                writer.write("        </slot>\n")
                            }
                            if (acc.isHidden) {
                                writer.write("        <slot>\n")
                                writer.write("          <slot:key>hidden</slot:key>\n")
                                writer.write("          <slot:value type=\"string\">true</slot:value>\n")
                                writer.write("        </slot>\n")
                            }
                            if (gncColor != null) {
                                writer.write("        <slot>\n")
                                writer.write("          <slot:key>color</slot:key>\n")
                                writer.write("          <slot:value type=\"string\">${xmlEscape(gncColor)}</slot:value>\n")
                                writer.write("        </slot>\n")
                            }
                            if (acc.isFavorite) {
                                writer.write("        <slot>\n")
                                writer.write("          <slot:key>favorite</slot:key>\n")
                                writer.write("          <slot:value type=\"string\">true</slot:value>\n")
                                writer.write("        </slot>\n")
                            }
                            writer.write("      </act:slots>\n")
                        }
                        writer.write("      <act:parent type=\"guid\">$parentGuid</act:parent>\n")
                        writer.write("    </gnc:account>\n")
                        tickProgress()
                    }

                    for ((txn, txnSplits) in exportableTransactions) {
                        if (hitLimit()) return true
                        val txnGuid = toGnuCashGuid(txn.id)
                        val txnCurrency = txn.currencyCode.ifBlank { bookCurrency }
                        val txnNeedsMicro = txnSplits.any {
                            it.effectiveValueMicros % CurrencyUtils.MICROS_PER_CENT != 0L
                        }
                        val txnFraction = if (txnNeedsMicro || txnCurrency.uppercase(Locale.US) in subCentCurrencies) {
                            maxOf(currencyFraction(txnCurrency), 1_000_000)
                        } else {
                            currencyFraction(txnCurrency)
                        }
                        val postedDate = Date(txn.timestamp)
                        val enteredDate = Date(if (txn.dateEntered > 0L) txn.dateEntered else txn.timestamp)
                        val postedDateOnly = utcDateFormat.format(postedDate)
                        val txnSpace = SupportedCurrencies.commoditySpaceFor(txnCurrency)

                        writer.write("    <gnc:transaction version=\"2.0.0\">\n")
                        writer.write("      <trn:id type=\"guid\">$txnGuid</trn:id>\n")
                        writer.write("      <trn:currency>\n")
                        writer.write("        <cmdty:space>${xmlEscape(txnSpace)}</cmdty:space>\n")
                        writer.write("        <cmdty:id>${xmlEscape(txnCurrency)}</cmdty:id>\n")
                        writer.write("      </trn:currency>\n")
                        if (txn.transactionNumber.isNotBlank()) {
                            writer.write("      <trn:num>${xmlEscape(txn.transactionNumber)}</trn:num>\n")
                        }
                        writer.write("      <trn:date-posted>\n")
                        writer.write("        <ts:date>${dateTimeFormat.format(postedDate)} +0000</ts:date>\n")
                        writer.write("      </trn:date-posted>\n")
                        writer.write("      <trn:date-entered>\n")
                        writer.write("        <ts:date>${dateTimeFormat.format(enteredDate)} +0000</ts:date>\n")
                        writer.write("      </trn:date-entered>\n")
                        writer.write("      <trn:description>${xmlEscape(txn.title)}</trn:description>\n")
                        writer.write("      <trn:slots>\n")
                        writer.write("        <slot>\n")
                        writer.write("          <slot:key>date-posted</slot:key>\n")
                        writer.write("          <slot:value type=\"gdate\">\n")
                        writer.write("            <gdate>$postedDateOnly</gdate>\n")
                        writer.write("          </slot:value>\n")
                        writer.write("        </slot>\n")
                        if (txn.note.isNotBlank()) {
                            writer.write("        <slot>\n")
                            writer.write("          <slot:key>notes</slot:key>\n")
                            writer.write("          <slot:value type=\"string\">${xmlEscape(txn.note)}</slot:value>\n")
                            writer.write("        </slot>\n")
                        }
                        writer.write("      </trn:slots>\n")
                        writer.write("      <trn:splits>\n")
                        for (split in txnSplits) {
                            val sign = if (split.type == SplitType.CREDIT) -1L else 1L
                            val splitGuid = toGnuCashGuid(split.id)
                            val splitAccGuid = toGnuCashGuid(split.accountId)
                            val splitAcc = nonRootById[split.accountId]
                            val splitAccCurr = splitAcc?.currency?.ifBlank { txnCurrency } ?: txnCurrency
                            val baseSplitScu = splitAcc?.commodityScu?.takeIf { it > 0 }
                                ?: currencyFraction(splitAccCurr)
                            val splitNeedsMicro = split.effectiveAmountMicros % CurrencyUtils.MICROS_PER_CENT != 0L
                            val splitAccScu = if (splitNeedsMicro || split.accountId in subCentAccounts || splitAccCurr.uppercase(Locale.US) in subCentCurrencies) {
                                maxOf(baseSplitScu, 1_000_000)
                            } else {
                                baseSplitScu
                            }
                            val effectiveValueMicros = if (split.effectiveValueMicros > 0L) split.effectiveValueMicros else split.effectiveAmountMicros
                            val valueStr = formatMicrosAsGnuCashFraction(sign * effectiveValueMicros, txnFraction)
                            val qtyStr = formatMicrosAsGnuCashFraction(sign * split.effectiveAmountMicros, splitAccScu)

                            writer.write("        <trn:split>\n")
                            writer.write("          <split:id type=\"guid\">$splitGuid</split:id>\n")
                            if (split.memo.isNotBlank()) {
                                writer.write("          <split:memo>${xmlEscape(split.memo)}</split:memo>\n")
                            }
                            if (split.action.isNotBlank()) {
                                writer.write("          <split:action>${xmlEscape(split.action)}</split:action>\n")
                            }
                            writer.write("          <split:reconciled-state>${sanitizeReconciledState(split.reconciledState)}</split:reconciled-state>\n")
                            writer.write("          <split:value>$valueStr</split:value>\n")
                            writer.write("          <split:quantity>$qtyStr</split:quantity>\n")
                            writer.write("          <split:account type=\"guid\">$splitAccGuid</split:account>\n")
                            writer.write("        </trn:split>\n")
                        }
                        writer.write("      </trn:splits>\n")
                        writer.write("    </gnc:transaction>\n")
                        tickProgress()
                    }

                    writer.write("  </gnc:book>\n")
                    writer.write("</gnc-v2>\n")
                    return false
                }
            }
        }

        private fun normalizeCommoditySpace(raw: String): String {
            val trimmed = raw.trim()
            return if (trimmed.isEmpty() || trimmed.equals("ISO4217", ignoreCase = true)) "CURRENCY" else trimmed
        }

        private fun currencyFraction(code: String): Int = when (code.trim().uppercase(Locale.US)) {
            "JPY", "KRW", "VND", "CLP", "HUF", "ISK", "RWF", "UGX", "PYG" -> 1
            "KWD", "BHD", "OMR", "JOD", "TND", "IQD", "LYD" -> 1000
            else -> 100
        }

        private fun formatMicrosAsGnuCashFraction(signedMicros: Long, denominator: Int): String {
            val den = denominator.coerceAtLeast(1)
            if (den == 1_000_000) return "$signedMicros/1000000"
            if (den == 100) {
                val cents = CurrencyUtils.microsToCents(signedMicros)
                return "$cents/100"
            }
            if (den == 1) {
                val rounded = kotlin.math.round(signedMicros / 1_000_000.0).toLong()
                return "$rounded/1"
            }
            val scaled = kotlin.math.round((signedMicros / 1_000_000.0) * den).toLong()
            return "$scaled/$den"
        }

        private fun formatGnuCashRgbColor(raw: String?): String? {
            val trimmed = raw?.trim() ?: return null
            if (trimmed.isEmpty() || trimmed.equals("Not Set", ignoreCase = true)) return null
            val rgbMatch = Regex("""^rgb\(\s*(\d{1,3})\s*,\s*(\d{1,3})\s*,\s*(\d{1,3})\s*\)$""", RegexOption.IGNORE_CASE)
                .matchEntire(trimmed)
            if (rgbMatch != null) {
                val r = rgbMatch.groupValues[1].toIntOrNull()?.coerceIn(0, 255) ?: return null
                val g = rgbMatch.groupValues[2].toIntOrNull()?.coerceIn(0, 255) ?: return null
                val b = rgbMatch.groupValues[3].toIntOrNull()?.coerceIn(0, 255) ?: return null
                return "rgb($r,$g,$b)"
            }
            val hex = trimmed.removePrefix("#")
            val rgbHex = when (hex.length) {
                6 -> hex
                8 -> hex.substring(2) // strip alpha from #AARRGGBB
                else -> return null
            }
            val r = rgbHex.substring(0, 2).toIntOrNull(16) ?: return null
            val g = rgbHex.substring(2, 4).toIntOrNull(16) ?: return null
            val b = rgbHex.substring(4, 6).toIntOrNull(16) ?: return null
            return "rgb($r,$g,$b)"
        }

        private fun isValidIsoDateKey(dateKey: String): Boolean {
            if (dateKey.length != 10 || dateKey[4] != '-' || dateKey[7] != '-') return false
            for (i in dateKey.indices) {
                if (i == 4 || i == 7) continue
                if (dateKey[i] !in '0'..'9') return false
            }
            return true
        }

        private fun gcd(a: Long, b: Long): Long {
            var x = kotlin.math.abs(a)
            var y = kotlin.math.abs(b)
            while (y != 0L) {
                val t = x % y
                x = y
                y = t
            }
            return x.coerceAtLeast(1L)
        }

        private fun sanitizeReconciledState(raw: String): String {
            val code = raw.trim().lowercase(Locale.US)
            return if (code in setOf("n", "c", "y", "f", "v")) code else "n"
        }

        private fun sanitizeGnuCashAccountType(rawGncType: String?, fallback: com.example.model.AccountType): String {
            val validTypes = setOf(
                "BANK", "CASH", "CREDIT", "ASSET", "LIABILITY", "STOCK", "MUTUAL",
                "CURRENCY", "INCOME", "EXPENSE", "EQUITY", "RECEIVABLE", "PAYABLE", "TRADING"
            )
            val upper = rawGncType?.trim()?.uppercase(Locale.US)
            return if (upper != null && upper in validTypes) upper else fallback.name
        }

        fun newGnuCashGuid(): String =
            UUID.randomUUID().toString().replace("-", "").lowercase(Locale.US)

        fun toGnuCashGuid(rawId: String): String {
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

    private fun isIllegalXml10Char(ch: Char): Boolean {
        val code = ch.code
        return (code in 0x00..0x08) || code == 0x0B || code == 0x0C || (code in 0x0E..0x1F) || code == 0xFFFE || code == 0xFFFF
    }

    private fun xmlEscape(text: String): String {
        var needsEscape = false
        for (ch in text) {
            if (ch == '&' || ch == '<' || ch == '>' || ch == '"' || ch == '\'' || isIllegalXml10Char(ch)) {
                needsEscape = true
                break
            }
        }
        if (!needsEscape) return text
        val sb = StringBuilder(text.length + 16)
        for (ch in text) {
            if (isIllegalXml10Char(ch)) continue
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
