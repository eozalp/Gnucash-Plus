package com.example.ui.util

import androidx.compose.runtime.Immutable
import com.example.model.Account
import com.example.model.SplitType
import com.example.model.TransactionWithSplits

enum class SuggestionMatchSource {
    TITLE,
    NOTE,
    ACCOUNT,
    MEMO
}

/**
 * A ranked past-transaction suggestion produced by full-text search over ledger history,
 * carrying all settings needed to prefill a new/edited transaction with one tap.
 */
@Immutable
data class TransactionSuggestion(
    val transaction: TransactionWithSplits,
    val displayTitle: String,
    val fromAccountId: String?,
    val toAccountId: String?,
    val transferAccountId: String?,
    val isCreditOnPrimary: Boolean?,
    val isMultiSplit: Boolean,
    val primaryAmountMicros: Long,
    val currencyCode: String,
    val usageCount: Int,
    val lastTimestamp: Long,
    val matchesContextAccount: Boolean,
    val matchSource: SuggestionMatchSource,
    val accountSummaryPath: String
)

/**
 * Turkish-diacritic-insensitive, multi-token full-text search engine over past transactions.
 * Searches across description, notes, split memos, and full account paths, groups identical
 * recurring patterns, and ranks by match quality + active account context + frequency + recency.
 */
object TransactionSuggestionEngine {

    private val whitespaceRegex = Regex("""\s+""")

    fun search(
        query: String,
        allTransactions: List<TransactionWithSplits>,
        accountMap: Map<String, Account>,
        fullPathMap: Map<String, String>,
        primaryAccountId: String? = null,
        excludeTransactionId: String? = null,
        maxResults: Int = 6
    ): List<TransactionSuggestion> {
        val normQuery = AccountSearchUtils.normalize(query)
        if (normQuery.isEmpty() || allTransactions.isEmpty()) return emptyList()
        val tokens = normQuery.split(whitespaceRegex).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return emptyList()

        data class PatternBucket(
            var latestTxn: TransactionWithSplits,
            var count: Int,
            var bestScore: Int,
            var bestMatchSource: SuggestionMatchSource
        )

        val buckets = LinkedHashMap<String, PatternBucket>(32)

        for (txn in allTransactions) {
            if (excludeTransactionId != null && txn.id == excludeTransactionId) continue
            if (txn.splits.size < 2) continue

            val cleanTitle = txn.title.trim()
            val cleanNote = txn.note.trim()
            if (cleanTitle.isEmpty() && cleanNote.isEmpty()) continue

            val normTitle = AccountSearchUtils.normalize(cleanTitle)
            val normNote = AccountSearchUtils.normalize(cleanNote)
            val normAccounts = AccountSearchUtils.normalize(
                txn.splits.joinToString(" ") { s ->
                    fullPathMap[s.accountId] ?: accountMap[s.accountId]?.name.orEmpty()
                }
            )
            val normMemos = AccountSearchUtils.normalize(
                txn.splits.mapNotNull { it.memo.trim().takeIf(String::isNotEmpty) }.joinToString(" ")
            )

            // Every whitespace-separated token must match somewhere in the transaction's full text
            val allTokensMatch = tokens.all { tok ->
                normTitle.contains(tok) ||
                    normNote.contains(tok) ||
                    normAccounts.contains(tok) ||
                    normMemos.contains(tok)
            }
            if (!allTokensMatch) continue

            val allInTitle = normTitle.isNotEmpty() && tokens.all { normTitle.contains(it) }
            val anyInTitle = normTitle.isNotEmpty() && tokens.any { normTitle.contains(it) }
            val titleWords = if (normTitle.isNotEmpty()) normTitle.split(whitespaceRegex) else emptyList()

            val matchScore: Int
            val matchSource: SuggestionMatchSource
            when {
                normTitle == normQuery -> {
                    matchScore = 130
                    matchSource = SuggestionMatchSource.TITLE
                }
                normTitle.startsWith(normQuery) -> {
                    matchScore = 100
                    matchSource = SuggestionMatchSource.TITLE
                }
                allInTitle && tokens.all { tok -> titleWords.any { w -> w.startsWith(tok) } } -> {
                    matchScore = 82
                    matchSource = SuggestionMatchSource.TITLE
                }
                allInTitle -> {
                    matchScore = 65
                    matchSource = SuggestionMatchSource.TITLE
                }
                anyInTitle -> {
                    matchScore = 44
                    matchSource = SuggestionMatchSource.TITLE
                }
                normNote.isNotEmpty() && tokens.any { normNote.contains(it) } -> {
                    matchScore = 30
                    matchSource = SuggestionMatchSource.NOTE
                }
                normMemos.isNotEmpty() && tokens.any { normMemos.contains(it) } -> {
                    matchScore = 26
                    matchSource = SuggestionMatchSource.MEMO
                }
                else -> {
                    matchScore = 22
                    matchSource = SuggestionMatchSource.ACCOUNT
                }
            }

            val isMultiSplit = txn.splits.size > 2
            val patternKey = if (!isMultiSplit) {
                val creditId = txn.splits.firstOrNull { it.type == SplitType.CREDIT }?.accountId.orEmpty()
                val debitId = txn.splits.firstOrNull { it.type == SplitType.DEBIT }?.accountId.orEmpty()
                "$normTitle|2|$creditId|$debitId"
            } else {
                val splitSig = txn.splits
                    .map { "${it.accountId}:${it.type.name}" }
                    .sorted()
                    .joinToString(",")
                "$normTitle|m|$splitSig"
            }

            val existing = buckets[patternKey]
            if (existing == null) {
                buckets[patternKey] = PatternBucket(
                    latestTxn = txn,
                    count = 1,
                    bestScore = matchScore,
                    bestMatchSource = matchSource
                )
            } else {
                existing.count++
                if (txn.timestamp > existing.latestTxn.timestamp) {
                    existing.latestTxn = txn
                }
                if (matchScore > existing.bestScore) {
                    existing.bestScore = matchScore
                    existing.bestMatchSource = matchSource
                }
            }
        }

        if (buckets.isEmpty()) return emptyList()

        return buckets.values
            .map { bucket ->
                val txn = bucket.latestTxn
                val isMultiSplit = txn.splits.size > 2
                val creditSplit = txn.splits.firstOrNull { it.type == SplitType.CREDIT }
                val debitSplit = txn.splits.firstOrNull { it.type == SplitType.DEBIT }
                val primarySplit = primaryAccountId?.let { pid ->
                    txn.splits.firstOrNull { it.accountId == pid }
                }
                val matchesContext = primarySplit != null

                val transferAccId = when {
                    isMultiSplit -> null
                    primarySplit != null -> txn.splits.firstOrNull { it.accountId != primaryAccountId }?.accountId
                    else -> debitSplit?.accountId ?: creditSplit?.accountId
                }
                val isCreditOnPrimary = when {
                    primarySplit != null -> primarySplit.type == SplitType.CREDIT
                    else -> null
                }

                val summaryPath = when {
                    isMultiSplit -> txn.splits
                        .mapNotNull { accountMap[it.accountId]?.name }
                        .distinct()
                        .take(3)
                        .joinToString(" · ")
                    primarySplit != null && transferAccId != null ->
                        fullPathMap[transferAccId] ?: accountMap[transferAccId]?.name.orEmpty()
                    creditSplit != null && debitSplit != null -> {
                        val fromLabel = accountMap[creditSplit.accountId]?.name ?: creditSplit.accountId
                        val toLabel = fullPathMap[debitSplit.accountId] ?: accountMap[debitSplit.accountId]?.name ?: debitSplit.accountId
                        "$fromLabel → $toLabel"
                    }
                    else -> ""
                }

                val displayCurr = primarySplit?.currencyCode?.ifBlank { txn.primaryCurrencyCode }
                    ?: txn.primaryCurrencyCode
                val amountMicros = primarySplit?.effectiveAmountMicros ?: txn.totalAmountMicros

                val contextBonus = if (matchesContext) 30 else 0
                val frequencyBonus = minOf(bucket.count, 20) * 2
                val totalScore = bucket.bestScore + contextBonus + frequencyBonus

                totalScore to TransactionSuggestion(
                    transaction = txn,
                    displayTitle = txn.title.trim().ifBlank { txn.note.trim() },
                    fromAccountId = creditSplit?.accountId,
                    toAccountId = debitSplit?.accountId,
                    transferAccountId = transferAccId,
                    isCreditOnPrimary = isCreditOnPrimary,
                    isMultiSplit = isMultiSplit,
                    primaryAmountMicros = amountMicros,
                    currencyCode = displayCurr,
                    usageCount = bucket.count,
                    lastTimestamp = txn.timestamp,
                    matchesContextAccount = matchesContext,
                    matchSource = bucket.bestMatchSource,
                    accountSummaryPath = summaryPath
                )
            }
            .sortedWith(
                compareByDescending<Pair<Int, TransactionSuggestion>> { it.first }
                    .thenByDescending { it.second.lastTimestamp }
            )
            .take(maxResults)
            .map { it.second }
    }
}
