package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        AccountEntity::class,
        TransactionEntity::class,
        SplitEntity::class,
        ScheduledTransactionEntity::class,
        ExchangeRateEntity::class,
        VoiceMemoEntity::class,
        PendingAiProposalEntity::class,
        MerchantRuleEntity::class,
        HistoricalRateEntity::class
    ],
    version = 3,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun gnuCashDao(): GnuCashDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `merchant_rules` (
                        `normalizedKeyword` TEXT NOT NULL,
                        `displayTitle` TEXT NOT NULL,
                        `fromAccountId` TEXT NOT NULL,
                        `toAccountId` TEXT NOT NULL,
                        `currencyCode` TEXT NOT NULL,
                        `hitCount` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`normalizedKeyword`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_merchant_rules_hitCount` ON `merchant_rules` (`hitCount`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `historical_rates` (
                        `dateKey` TEXT NOT NULL,
                        `currencyCode` TEXT NOT NULL,
                        `rateToTry` REAL NOT NULL,
                        PRIMARY KEY(`dateKey`, `currencyCode`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_historical_rates_currencyCode` ON `historical_rates` (`currencyCode`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_historical_rates_dateKey` ON `historical_rates` (`dateKey`)"
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "gnucash_pocket.db"
                )
                    .addMigrations(MIGRATION_2_3)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
