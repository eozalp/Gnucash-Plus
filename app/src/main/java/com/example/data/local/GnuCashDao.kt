package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import com.example.model.VoiceMemoStatus
import kotlinx.coroutines.flow.Flow

data class AccountUsageCount(
    val accountId: String,
    val usageCount: Int
)

data class AccountLastUsed(
    val accountId: String,
    val lastUsedAt: Long
)

@Dao
interface GnuCashDao {

    // --- Accounts ---
    @Query("SELECT * FROM accounts ORDER BY type ASC, name ASC")
    fun getAllAccountsFlow(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts ORDER BY type ASC, name ASC")
    suspend fun getAllAccounts(): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE id = :id LIMIT 1")
    suspend fun getAccountById(id: String): AccountEntity?

    @Upsert
    suspend fun insertAccount(account: AccountEntity)

    @Upsert
    suspend fun insertAccounts(accounts: List<AccountEntity>)

    @Update
    suspend fun updateAccount(account: AccountEntity)

    @Delete
    suspend fun deleteAccount(account: AccountEntity)

    @Query("UPDATE accounts SET isFavorite = :isFavorite WHERE id = :accountId")
    suspend fun setAccountFavorite(accountId: String, isFavorite: Boolean)

    @Query("SELECT COUNT(*) FROM accounts")
    suspend fun getAccountCount(): Int

    @Query("SELECT COUNT(*) FROM accounts WHERE parentId = :parentId")
    suspend fun getChildAccountCount(parentId: String): Int

    // --- Transactions ---
    @Query("SELECT * FROM transactions ORDER BY timestamp DESC")
    fun getAllTransactionsFlow(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY timestamp DESC")
    suspend fun getAllTransactions(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getTransactionById(id: String): TransactionEntity?

    @Upsert
    suspend fun insertTransaction(transaction: TransactionEntity)

    @Upsert
    suspend fun insertTransactions(transactions: List<TransactionEntity>)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteTransactionById(id: String)

    // --- Splits ---
    @Query("SELECT * FROM splits")
    fun getAllSplitsFlow(): Flow<List<SplitEntity>>

    @Query("SELECT * FROM splits")
    suspend fun getAllSplits(): List<SplitEntity>

    @Query("SELECT * FROM splits WHERE transactionId = :transactionId")
    suspend fun getSplitsForTransaction(transactionId: String): List<SplitEntity>

    @Query("SELECT * FROM splits WHERE accountId = :accountId")
    fun getSplitsForAccountFlow(accountId: String): Flow<List<SplitEntity>>

    @Upsert
    suspend fun insertSplits(splits: List<SplitEntity>)

    @Query("DELETE FROM splits WHERE transactionId = :transactionId")
    suspend fun deleteSplitsForTransaction(transactionId: String)

    @Query("DELETE FROM splits WHERE transactionId IN (:transactionIds)")
    suspend fun deleteSplitsForTransactions(transactionIds: List<String>)

    @Query("UPDATE splits SET reconciledState = :state WHERE id = :splitId")
    suspend fun updateSplitReconciledState(splitId: String, state: String)

    @Query("SELECT accountId, COUNT(*) AS usageCount FROM splits GROUP BY accountId")
    suspend fun getAccountUsageCounts(): List<AccountUsageCount>

    @Query("SELECT DISTINCT transactionId FROM splits WHERE accountId = :accountId")
    suspend fun getTransactionIdsForAccount(accountId: String): List<String>

    @Query(
        """
        SELECT s.accountId AS accountId, MAX(t.timestamp) AS lastUsedAt
        FROM splits s
        INNER JOIN transactions t ON s.transactionId = t.id
        GROUP BY s.accountId
        ORDER BY lastUsedAt DESC
        """
    )
    fun getAccountLastUsedFlow(): Flow<List<AccountLastUsed>>

    @Transaction
    suspend fun insertTransactionWithSplits(
        transaction: TransactionEntity,
        splits: List<SplitEntity>
    ) {
        deleteSplitsForTransaction(transaction.id)
        insertTransaction(transaction)
        insertSplits(splits)
    }

    @Transaction
    suspend fun importBookAtomic(
        replaceExisting: Boolean,
        rates: List<ExchangeRateEntity>,
        accounts: List<AccountEntity>,
        transactions: List<TransactionEntity>,
        splits: List<SplitEntity>
    ) {
        if (replaceExisting) {
            deleteAllSplits()
            deleteAllTransactions()
            deleteAllAccounts()
            deleteAllPendingProposals()
            deleteAllScheduledTransactions()
            deleteAllHistoricalRates()
        }
        if (rates.isNotEmpty()) {
            rates.chunked(200).forEach { insertExchangeRates(it) }
        }
        if (accounts.isNotEmpty()) {
            accounts.chunked(400).forEach { insertAccounts(it) }
        }
        if (transactions.isNotEmpty()) {
            if (!replaceExisting) {
                transactions.map { it.id }.chunked(500).forEach { deleteSplitsForTransactions(it) }
            }
            transactions.chunked(400).forEach { insertTransactions(it) }
        }
        val validTxnIds = transactions.mapTo(HashSet(transactions.size)) { it.id }
        val validSplits = splits.filter { it.transactionId in validTxnIds }
        if (validSplits.isNotEmpty()) {
            validSplits.chunked(400).forEach { insertSplits(it) }
        }
    }

    // --- Scheduled Transactions ---
    @Query("SELECT * FROM scheduled_transactions ORDER BY nextRunDate ASC")
    fun getScheduledTransactionsFlow(): Flow<List<ScheduledTransactionEntity>>

    @Query("SELECT * FROM scheduled_transactions")
    suspend fun getAllScheduledTransactions(): List<ScheduledTransactionEntity>

    @Query("SELECT * FROM scheduled_transactions WHERE isEnabled = 1 AND nextRunDate <= :nowMs ORDER BY nextRunDate ASC")
    suspend fun getDueScheduledTransactions(nowMs: Long): List<ScheduledTransactionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScheduledTransaction(scheduled: ScheduledTransactionEntity)

    @Update
    suspend fun updateScheduledTransaction(scheduled: ScheduledTransactionEntity)

    @Query("DELETE FROM scheduled_transactions WHERE id = :id")
    suspend fun deleteScheduledTransaction(id: String)

    // --- Exchange Rates ---
    @Query("SELECT * FROM exchange_rates ORDER BY currencyCode ASC")
    fun getExchangeRatesFlow(): Flow<List<ExchangeRateEntity>>

    @Query("SELECT * FROM exchange_rates")
    suspend fun getAllExchangeRates(): List<ExchangeRateEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExchangeRates(rates: List<ExchangeRateEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExchangeRate(rate: ExchangeRateEntity)

    // --- Voice Memos (Daily Queue) ---
    @Query("SELECT * FROM voice_memos ORDER BY createdAt DESC")
    fun getVoiceMemosFlow(): Flow<List<VoiceMemoEntity>>

    @Query("SELECT * FROM voice_memos WHERE status = :status ORDER BY createdAt ASC")
    suspend fun getVoiceMemosByStatus(status: VoiceMemoStatus): List<VoiceMemoEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVoiceMemo(memo: VoiceMemoEntity)

    @Update
    suspend fun updateVoiceMemo(memo: VoiceMemoEntity)

    @Query("DELETE FROM voice_memos WHERE id = :id")
    suspend fun deleteVoiceMemo(id: String)

    @Query("DELETE FROM voice_memos WHERE status = :status")
    suspend fun deleteVoiceMemosByStatus(status: VoiceMemoStatus)

    // --- Pending AI Proposals (Confirm Widgets) ---
    @Query("SELECT * FROM pending_ai_proposals ORDER BY createdAt ASC")
    fun getPendingProposalsFlow(): Flow<List<PendingAiProposalEntity>>

    @Query("SELECT * FROM pending_ai_proposals ORDER BY createdAt ASC")
    suspend fun getAllPendingProposals(): List<PendingAiProposalEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPendingProposal(proposal: PendingAiProposalEntity)

    @Update
    suspend fun updatePendingProposal(proposal: PendingAiProposalEntity)

    @Query("DELETE FROM pending_ai_proposals WHERE id = :id")
    suspend fun deletePendingProposal(id: String)

    @Query("DELETE FROM pending_ai_proposals")
    suspend fun deleteAllPendingProposals()

    // --- Reset ---
    @Query("DELETE FROM splits")
    suspend fun deleteAllSplits()

    @Query("DELETE FROM transactions")
    suspend fun deleteAllTransactions()

    @Query("DELETE FROM accounts")
    suspend fun deleteAllAccounts()

    @Query("DELETE FROM scheduled_transactions")
    suspend fun deleteAllScheduledTransactions()

    @Query("DELETE FROM voice_memos")
    suspend fun deleteAllVoiceMemos()

    // --- Learned Merchant Memory (Fast Brain) ---
    @Query("SELECT * FROM merchant_rules ORDER BY hitCount DESC, updatedAt DESC")
    fun getMerchantRulesFlow(): Flow<List<MerchantRuleEntity>>

    @Query("SELECT * FROM merchant_rules ORDER BY hitCount DESC, updatedAt DESC")
    suspend fun getAllMerchantRules(): List<MerchantRuleEntity>

    @Query("SELECT * FROM merchant_rules WHERE normalizedKeyword = :keyword LIMIT 1")
    suspend fun getMerchantRule(keyword: String): MerchantRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMerchantRule(rule: MerchantRuleEntity)

    @Query("DELETE FROM merchant_rules")
    suspend fun deleteAllMerchantRules()

    // --- Historical Exchange Rates (Date-Indexed FX Snapshots) ---
    @Query("SELECT * FROM historical_rates ORDER BY dateKey ASC")
    fun getHistoricalRatesFlow(): Flow<List<HistoricalRateEntity>>

    @Query("DELETE FROM historical_rates")
    suspend fun deleteAllHistoricalRates()

    @Query("SELECT * FROM historical_rates ORDER BY dateKey ASC")
    suspend fun getAllHistoricalRates(): List<HistoricalRateEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistoricalRates(rates: List<HistoricalRateEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistoricalRate(rate: HistoricalRateEntity)
}
