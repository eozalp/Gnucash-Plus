package com.example.data.local

import androidx.room.TypeConverter
import com.example.model.AccountType
import com.example.model.RecurrenceFrequency
import com.example.model.SplitType
import com.example.model.VoiceMemoStatus

class Converters {
    @TypeConverter
    fun fromAccountType(type: AccountType?): String? = type?.name

    @TypeConverter
    fun toAccountType(value: String?): AccountType? =
        value?.let { runCatching { AccountType.valueOf(it) }.getOrDefault(AccountType.EXPENSE) }

    @TypeConverter
    fun fromSplitType(type: SplitType?): String? = type?.name

    @TypeConverter
    fun toSplitType(value: String?): SplitType? =
        value?.let { runCatching { SplitType.valueOf(it) }.getOrDefault(SplitType.DEBIT) }

    @TypeConverter
    fun fromRecurrence(frequency: RecurrenceFrequency?): String? = frequency?.name

    @TypeConverter
    fun toRecurrence(value: String?): RecurrenceFrequency? =
        value?.let { runCatching { RecurrenceFrequency.valueOf(it) }.getOrDefault(RecurrenceFrequency.MONTHLY) }

    @TypeConverter
    fun fromVoiceMemoStatus(status: VoiceMemoStatus?): String? = status?.name

    @TypeConverter
    fun toVoiceMemoStatus(value: String?): VoiceMemoStatus? =
        value?.let { runCatching { VoiceMemoStatus.valueOf(it) }.getOrDefault(VoiceMemoStatus.PENDING) }
}
