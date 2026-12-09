package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.model.AccountType
import com.example.model.RecurrenceFrequency
import com.example.model.SplitType
import com.example.model.SupportedCurrencies
import com.example.model.VoiceMemoStatus

@Entity(
    tableName = "accounts",
    indices = [Index("parentId")]
)
data class AccountEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: AccountType,
    val parentId: String? = null,
    val currency: String = SupportedCurrencies.DEFAULT_CODE,
    val colorHex: String? = null,
    val description: String = "",
    val isPlaceholder: Boolean = false,
    val isHidden: Boolean = false,
    val gnuCashType: String? = null,
    val accountCode: String = "",
    val commoditySpace: String = "CURRENCY",
    val commodityScu: Int = 100,
    val isFavorite: Boolean = false
)

@Entity(
    tableName = "transactions",
    indices = [Index("timestamp")]
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    val title: String,
    val timestamp: Long,
    val note: String = "",
    val transactionNumber: String = "",
    val currencyCode: String = SupportedCurrencies.DEFAULT_CODE,
    val isRecurring: Boolean = false,
    val recurrenceRule: String? = null,
    val dateEntered: Long = 0L
)

@Entity(
    tableName = "splits",
    foreignKeys = [
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["transactionId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("transactionId"), Index("accountId")]
)
data class SplitEntity(
    @PrimaryKey val id: String,
    val transactionId: String,
    val accountId: String,
    val amountCents: Long,
    val type: SplitType,
    val currencyCode: String = SupportedCurrencies.DEFAULT_CODE,
    val memo: String = "",
    val reconciledState: String = "n",
    val valueCents: Long = amountCents,
    val action: String = "",
    val amountMicros: Long = 0L,
    val valueMicros: Long = 0L
) {
    val effectiveAmountMicros: Long
        get() = if (amountMicros > 0L) amountMicros else amountCents * 10_000L

    val effectiveValueMicros: Long
        get() = if (valueMicros > 0L) valueMicros else valueCents * 10_000L
}

@Entity(tableName = "scheduled_transactions")
data class ScheduledTransactionEntity(
    @PrimaryKey val id: String,
    val templateTitle: String,
    val frequency: RecurrenceFrequency,
    val startDate: Long,
    val nextRunDate: Long,
    val lastRunDate: Long? = null,
    val fromAccountId: String,
    val toAccountId: String,
    val amountCents: Long,
    val currencyCode: String = SupportedCurrencies.DEFAULT_CODE,
    val isEnabled: Boolean = true,
    val note: String = ""
)

@Entity(tableName = "exchange_rates")
data class ExchangeRateEntity(
    @PrimaryKey val currencyCode: String,
    val rateToTry: Double,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "voice_memos",
    indices = [Index("createdAt")]
)
data class VoiceMemoEntity(
    @PrimaryKey val id: String,
    val text: String,
    val languageCode: String = "tr",
    val createdAt: Long = System.currentTimeMillis(),
    val status: VoiceMemoStatus = VoiceMemoStatus.PENDING,
    val errorMessage: String? = null
)

@Entity(
    tableName = "pending_ai_proposals",
    indices = [Index("createdAt")]
)
data class PendingAiProposalEntity(
    @PrimaryKey val id: String,
    val sourceMemoId: String,
    val sourceText: String,
    val title: String,
    val fromAccountId: String,
    val toAccountId: String,
    val amountCents: Long,
    val currencyCode: String = SupportedCurrencies.DEFAULT_CODE,
    val note: String = "",
    val confidence: Float = 0.85f,
    val reasoning: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val isSelected: Boolean = true
)

@Entity(
    tableName = "merchant_rules",
    indices = [Index("hitCount")]
)
data class MerchantRuleEntity(
    @PrimaryKey val normalizedKeyword: String,
    val displayTitle: String,
    val fromAccountId: String,
    val toAccountId: String,
    val currencyCode: String = SupportedCurrencies.DEFAULT_CODE,
    val hitCount: Int = 1,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "historical_rates",
    primaryKeys = ["dateKey", "currencyCode"],
    indices = [Index("currencyCode"), Index("dateKey")]
)
data class HistoricalRateEntity(
    val dateKey: String, // YYYY-MM-DD
    val currencyCode: String,
    val rateToTry: Double
)
