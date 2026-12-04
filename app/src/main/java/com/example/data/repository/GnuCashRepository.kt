package com.example.data.repository

import com.example.data.local.AccountEntity
import com.example.data.local.ExchangeRateEntity
import com.example.data.local.GnuCashDao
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
import com.example.data.importexport.GnuCashImportSummary
import com.example.data.importexport.ImportMode
import com.example.data.importexport.ParsedGnuCashBook
import com.example.ui.i18n.AppLanguage
import com.example.ui.util.CurrencyUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class ExportFormat {
    GNUCASH_XML,
    QIF,
    CSV
}

class GnuCashRepository(private val dao: GnuCashDao) {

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
        mode: ImportMode
    ): GnuCashImportSummary = withContext(Dispatchers.IO) {
        if (book.accounts.isEmpty() && book.transactions.isEmpty()) {
            throw IllegalArgumentException("No accounts or transactions found in the selected file.")
        }

        if (mode == ImportMode.REPLACE_LEDGER) {
            dao.deleteAllSplits()
            dao.deleteAllTransactions()
            dao.deleteAllAccounts()
            dao.deleteAllPendingProposals()
        }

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
                        rateToTry = known?.defaultRateToTry ?: if (code == "TRY") 1.0 else 1.0,
                        updatedAt = now
                    )
                )
            }
        }
        if (newRates.isNotEmpty()) {
            dao.insertExchangeRates(newRates)
        }

        if (book.accounts.isNotEmpty()) {
            dao.insertAccounts(book.accounts)
        }

        val splitsByTxn = book.splits.groupBy { it.transactionId }
        for (txn in book.transactions) {
            val txnSplits = splitsByTxn[txn.id] ?: emptyList()
            if (txnSplits.isNotEmpty()) {
                dao.insertTransactionWithSplits(txn, txnSplits)
            }
        }

        GnuCashImportSummary(
            formatLabel = book.formatLabel,
            accountsImported = book.accounts.size,
            transactionsImported = book.transactions.size,
            splitsImported = book.splits.size,
            currencies = book.detectedCurrencies.sorted()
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

    suspend fun updateExchangeRates(rates: Map<String, Double>) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val entities = rates.map { (code, rate) ->
            ExchangeRateEntity(
                currencyCode = code.uppercase(),
                rateToTry = if (code.equals("TRY", true)) 1.0 else rate.coerceAtLeast(0.0001),
                updatedAt = now
            )
        }
        dao.insertExchangeRates(entities)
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
                directBalanceCents = direct,
                totalBalanceCents = direct,
                totalBalanceBaseCents = directBase
            )
        }

        val accountById = baseAccounts.associateBy { it.id }
        val childrenByParent = baseAccounts.filter { it.parentId != null }.groupBy { it.parentId!! }

        fun computeTotalBaseCents(accId: String): Long {
            val acc = accountById[accId] ?: return 0L
            val children = childrenByParent[accId] ?: emptyList()
            var sum = acc.totalBalanceBaseCents
            for (child in children) {
                sum += computeTotalBaseCents(child.id)
            }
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
        fun buildTree(acc: Account): Account {
            val children = childrenByParent[acc.id]?.mapNotNull { rolledUpMap[it.id] } ?: emptyList()
            return acc.copy(subAccounts = children.map { buildTree(it) })
        }

        rolledUp.filter { it.parentId == null }.map { buildTree(it) }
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
                    reconciledState = s.reconciledState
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

    suspend fun addVoiceMemo(text: String, languageCode: String) = withContext(Dispatchers.IO) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return@withContext
        dao.insertVoiceMemo(
            VoiceMemoEntity(
                id = UUID.randomUUID().toString(),
                text = trimmed,
                languageCode = languageCode,
                createdAt = System.currentTimeMillis(),
                status = VoiceMemoStatus.PENDING
            )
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

        val splits = listOf(
            Split(
                id = UUID.randomUUID().toString(),
                transactionId = id,
                accountId = toAccountId,
                amountCents = toAmountCents,
                type = SplitType.DEBIT,
                currencyCode = toCurr,
                memo = note,
                reconciledState = "n"
            ),
            Split(
                id = UUID.randomUUID().toString(),
                transactionId = id,
                accountId = fromAccountId,
                amountCents = fromAmountCents,
                type = SplitType.CREDIT,
                currencyCode = fromCurr,
                memo = note,
                reconciledState = "n"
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
                splits = splits
            )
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
            recurrenceRule = txn.recurrenceRule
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
                reconciledState = s.reconciledState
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
                isHidden = e.isHidden
            )
        }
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
            isHidden = account.isHidden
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

    // --- Export Generators ---
    suspend fun generateExport(format: ExportFormat): String = withContext(Dispatchers.IO) {
        val accounts = dao.getAllAccounts().associateBy { it.id }
        val transactions = dao.getAllTransactions()
        val splits = dao.getAllSplits().groupBy { it.transactionId }
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

        when (format) {
            ExportFormat.QIF -> {
                val sb = StringBuilder()
                sb.append("!Type:Bank\n")
                for (txn in transactions) {
                    sb.append("D").append(dateFormat.format(Date(txn.timestamp))).append("\n")
                    sb.append("P").append(txn.title).append("\n")
                    if (txn.note.isNotBlank()) sb.append("M").append(txn.note).append("\n")
                    if (txn.transactionNumber.isNotBlank()) sb.append("N").append(txn.transactionNumber).append("\n")

                    val txnSplits = splits[txn.id] ?: emptyList()
                    val totalDebit = txnSplits.filter { it.type == SplitType.DEBIT }.sumOf { it.amountCents }
                    sb.append("T").append(String.format(Locale.US, "%.2f", totalDebit / 100.0)).append("\n")

                    for (split in txnSplits) {
                        val acc = accounts[split.accountId]
                        sb.append("S").append(acc?.name ?: "Unknown").append(" [").append(split.currencyCode).append("]\n")
                        sb.append("E").append(split.memo.ifBlank { "Split entry" }).append("\n")
                        val sign = if (split.type == SplitType.CREDIT) "-" else ""
                        sb.append("$").append(sign).append(String.format(Locale.US, "%.2f", split.amountCents / 100.0)).append("\n")
                    }
                    sb.append("^\n")
                }
                sb.toString()
            }
            ExportFormat.CSV -> {
                val sb = StringBuilder()
                sb.append("Date,Transaction ID,Number,Description,Account,Split Type,Currency,Amount,Memo,Reconciled\n")
                for (txn in transactions) {
                    val dateStr = dateFormat.format(Date(txn.timestamp))
                    val txnSplits = splits[txn.id] ?: emptyList()
                    for (split in txnSplits) {
                        val accName = accounts[split.accountId]?.name ?: "Unknown"
                        val amountStr = String.format(Locale.US, "%.2f", split.amountCents / 100.0)
                        sb.append("\"$dateStr\",")
                            .append("\"${txn.id}\",")
                            .append("\"${txn.transactionNumber}\",")
                            .append("\"${txn.title.replace("\"", "\"\"")}\",")
                            .append("\"$accName\",")
                            .append("\"${split.type.name}\",")
                            .append("\"${split.currencyCode}\",")
                            .append("\"$amountStr\",")
                            .append("\"${split.memo.replace("\"", "\"\"")}\",")
                            .append("\"${split.reconciledState}\"\n")
                    }
                }
                sb.toString()
            }
            ExportFormat.GNUCASH_XML -> {
                val sb = StringBuilder()
                sb.append("<?xml version=\"1.0\" encoding=\"utf-8\" ?>\n")
                sb.append("<gnc-v2 xmlns:gnc=\"http://www.gnucash.org/XML/gnc\" xmlns:act=\"http://www.gnucash.org/XML/act\" xmlns:trn=\"http://www.gnucash.org/XML/trn\" xmlns:split=\"http://www.gnucash.org/XML/split\" xmlns:cmdty=\"http://www.gnucash.org/XML/cmdty\">\n")
                sb.append("  <gnc:book version=\"2.0.0\">\n")
                sb.append("    <gnc:count-data cd:type=\"account\">${accounts.size}</gnc:count-data>\n")
                sb.append("    <gnc:count-data cd:type=\"transaction\">${transactions.size}</gnc:count-data>\n")

                for (acc in accounts.values) {
                    sb.append("    <gnc:account version=\"2.0.0\">\n")
                    sb.append("      <act:name>${xmlEscape(acc.name)}</act:name>\n")
                    sb.append("      <act:id type=\"guid\">${xmlEscape(acc.id)}</act:id>\n")
                    sb.append("      <act:type>${acc.type.name}</act:type>\n")
                    sb.append("      <act:commodity><cmdty:space>CURRENCY</cmdty:space><cmdty:id>${xmlEscape(acc.currency)}</cmdty:id></act:commodity>\n")
                    if (acc.description.isNotBlank()) {
                        sb.append("      <act:description>${xmlEscape(acc.description)}</act:description>\n")
                    }
                    if (acc.parentId != null) {
                        sb.append("      <act:parent type=\"guid\">${xmlEscape(acc.parentId)}</act:parent>\n")
                    }
                    if (acc.isPlaceholder) {
                        sb.append("      <act:slots><slot><slot:key>placeholder</slot:key><slot:value type=\"string\">true</slot:value></slot></act:slots>\n")
                    }
                    sb.append("    </gnc:account>\n")
                }

                for (txn in transactions) {
                    sb.append("    <gnc:transaction version=\"2.0.0\">\n")
                    sb.append("      <trn:id type=\"guid\">${xmlEscape(txn.id)}</trn:id>\n")
                    sb.append("      <trn:currency><cmdty:space>CURRENCY</cmdty:space><cmdty:id>${xmlEscape(txn.currencyCode)}</cmdty:id></trn:currency>\n")
                    sb.append("      <trn:date-posted><ts:date>${dateFormat.format(Date(txn.timestamp))} 00:00:00</ts:date></trn:date-posted>\n")
                    sb.append("      <trn:description>${xmlEscape(txn.title)}</trn:description>\n")
                    sb.append("      <trn:splits>\n")
                    val txnSplits = splits[txn.id] ?: emptyList()
                    for (split in txnSplits) {
                        val sign = if (split.type == SplitType.CREDIT) "-" else ""
                        sb.append("        <trn:split>\n")
                        sb.append("          <split:id type=\"guid\">${xmlEscape(split.id)}</split:id>\n")
                        sb.append("          <split:reconciled-state>${xmlEscape(split.reconciledState)}</split:reconciled-state>\n")
                        sb.append("          <split:value>$sign${split.amountCents}/100</split:value>\n")
                        sb.append("          <split:quantity>$sign${split.amountCents}/100</split:quantity>\n")
                        sb.append("          <split:account type=\"guid\">${xmlEscape(split.accountId)}</split:account>\n")
                        if (split.memo.isNotBlank()) sb.append("          <split:memo>${xmlEscape(split.memo)}</split:memo>\n")
                        sb.append("        </trn:split>\n")
                    }
                    sb.append("      </trn:splits>\n")
                    sb.append("    </gnc:transaction>\n")
                }

                sb.append("  </gnc:book>\n")
                sb.append("</gnc-v2>\n")
                sb.toString()
            }
        }
    }

    private fun xmlEscape(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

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
}
