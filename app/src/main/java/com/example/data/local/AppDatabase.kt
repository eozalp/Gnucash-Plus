package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.util.concurrent.ConcurrentHashMap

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
    version = 6,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun gnuCashDao(): GnuCashDao

    companion object {
        const val DEFAULT_DB_NAME = "gnucash_pocket.db"

        private val instances = ConcurrentHashMap<String, AppDatabase>()

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `voice_memos` (
                        `id` TEXT NOT NULL,
                        `text` TEXT NOT NULL,
                        `languageCode` TEXT NOT NULL DEFAULT 'tr',
                        `createdAt` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `errorMessage` TEXT,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_voice_memos_createdAt` ON `voice_memos` (`createdAt`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `pending_ai_proposals` (
                        `id` TEXT NOT NULL,
                        `sourceMemoId` TEXT NOT NULL,
                        `sourceText` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `fromAccountId` TEXT NOT NULL,
                        `toAccountId` TEXT NOT NULL,
                        `amountCents` INTEGER NOT NULL,
                        `currencyCode` TEXT NOT NULL,
                        `note` TEXT NOT NULL,
                        `confidence` REAL NOT NULL,
                        `reasoning` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `isSelected` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_pending_ai_proposals_createdAt` ON `pending_ai_proposals` (`createdAt`)"
                )
            }
        }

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

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `accounts` ADD COLUMN `gnuCashType` TEXT")
                db.execSQL("ALTER TABLE `accounts` ADD COLUMN `accountCode` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `accounts` ADD COLUMN `commoditySpace` TEXT NOT NULL DEFAULT 'CURRENCY'")
                db.execSQL("ALTER TABLE `accounts` ADD COLUMN `commodityScu` INTEGER NOT NULL DEFAULT 100")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `dateEntered` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `splits` ADD COLUMN `valueCents` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE `splits` SET `valueCents` = `amountCents`")
                db.execSQL("ALTER TABLE `splits` ADD COLUMN `action` TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `accounts` ADD COLUMN `isFavorite` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `splits` ADD COLUMN `amountMicros` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `splits` ADD COLUMN `valueMicros` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE `splits` SET `amountMicros` = `amountCents` * 10000, `valueMicros` = `valueCents` * 10000")
            }
        }

        fun getInstance(context: Context, dbName: String = DEFAULT_DB_NAME): AppDatabase {
            val safeName = dbName.ifBlank { DEFAULT_DB_NAME }
            return instances[safeName] ?: synchronized(this) {
                instances[safeName] ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    safeName
                )
                    .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                    .build()
                    .also { instances[safeName] = it }
            }
        }

        fun closeAndRemove(context: Context, dbName: String) {
            if (dbName == DEFAULT_DB_NAME) return
            synchronized(this) {
                instances.remove(dbName)?.close()
                context.applicationContext.deleteDatabase(dbName)
            }
        }
    }
}
