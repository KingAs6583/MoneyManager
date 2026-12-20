package com.fidluc.moneymanager.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import com.fidluc.moneymanager.BuildConfig
import com.fidluc.moneymanager.data.database.converter.RoomTypeConverters
import com.fidluc.moneymanager.data.database.dao.AccountDao
import com.fidluc.moneymanager.data.database.dao.AccountFiscalSnapshotDao
import com.fidluc.moneymanager.data.database.dao.AssetDao
import com.fidluc.moneymanager.data.database.dao.DebtLoanDao
import com.fidluc.moneymanager.data.database.dao.EnvelopeDao
import com.fidluc.moneymanager.data.database.dao.ExportMetadataDao
import com.fidluc.moneymanager.data.database.dao.GoalDao
import com.fidluc.moneymanager.data.database.dao.ImportBatchDao
import com.fidluc.moneymanager.data.database.dao.InvestmentDao
import com.fidluc.moneymanager.data.database.dao.InvestmentTradeDao
import com.fidluc.moneymanager.data.database.dao.LedgerAnalyticsDao
import com.fidluc.moneymanager.data.database.dao.LedgerDao
import com.fidluc.moneymanager.data.database.dao.RecurringTransactionDao
import com.fidluc.moneymanager.data.database.dao.StagedImportDao
import com.fidluc.moneymanager.data.database.dao.TaxTemplateDao
import com.fidluc.moneymanager.data.database.dao.TransactionBookmarkDao
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AccountFiscalSnapshotEntity
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.CorporateActionEntity
import com.fidluc.moneymanager.data.database.entity.DebtLoanEntity
import com.fidluc.moneymanager.data.database.entity.DepreciationScheduleEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity
import com.fidluc.moneymanager.data.database.entity.ExportMetadataEntity
import com.fidluc.moneymanager.data.database.entity.GoalEntity
import com.fidluc.moneymanager.data.database.entity.ImportBatchEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.entity.MerchantRuleEntity
import com.fidluc.moneymanager.data.database.entity.RecurringTransactionEntity
import com.fidluc.moneymanager.data.database.entity.StagedTransactionEntity
import com.fidluc.moneymanager.data.database.entity.TaxTemplateEntity
import com.fidluc.moneymanager.data.database.entity.TransactionBookmarkEntity
import com.fidluc.moneymanager.data.database.entity.TransactionFtsEntity
import com.fidluc.moneymanager.data.database.migration.DatabaseMigrations
import com.fidluc.moneymanager.data.database.migration.GoalToEnvelopeMigration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Data holder for database metrics displayed in Developer & QA settings.
 */
data class DatabaseStats(
    val accountsCount: Int = 0,
    val journalEntriesCount: Int = 0,
    val ledgerLegsCount: Int = 0,
    val assetHoldingsCount: Int = 0,
    val investmentPositionsCount: Int = 0,
    val investmentTradesCount: Int = 0,
    val envelopesCount: Int = 0,
    val debtLoansCount: Int = 0,
    val goalsCount: Int = 0,
    val recurringCount: Int = 0,
    val stagedTransactionsCount: Int = 0,
    val merchantRulesCount: Int = 0,
    val categoriesCount: Int = 0
)

/**
 * MoneyManager Room Database holding all 21 double-entry financial, envelope budgeting,
 * recurring schedule, goal, portfolio tracking, and statement staging entities.
 */
@Database(
    entities = [
        AccountEntity::class,
        JournalEntryEntity::class,
        LedgerEntryEntity::class,
        EnvelopeEntity::class,
        EnvelopeRuleEntity::class,
        EnvelopeTransactionEntity::class,
        AssetHoldingEntity::class,
        DepreciationScheduleEntity::class,
        InvestmentPositionEntity::class,
        CorporateActionEntity::class,
        DebtLoanEntity::class,
        ImportBatchEntity::class,
        TransactionFtsEntity::class,
        RecurringTransactionEntity::class,
        GoalEntity::class,
        TransactionBookmarkEntity::class,
        AccountFiscalSnapshotEntity::class,
        InvestmentTradeEntity::class,
        TaxTemplateEntity::class,
        StagedTransactionEntity::class,
        MerchantRuleEntity::class,
        ExportMetadataEntity::class
    ],
    version = 1,
    exportSchema = true
)
@TypeConverters(RoomTypeConverters::class)
abstract class MoneyManagerDatabase : RoomDatabase() {

    abstract fun accountDao(): AccountDao
    abstract fun accountFiscalSnapshotDao(): AccountFiscalSnapshotDao
    abstract fun ledgerDao(): LedgerDao
    abstract fun ledgerAnalyticsDao(): LedgerAnalyticsDao
    abstract fun envelopeDao(): EnvelopeDao
    abstract fun assetDao(): AssetDao
    abstract fun investmentDao(): InvestmentDao
    abstract fun investmentTradeDao(): InvestmentTradeDao
    abstract fun debtLoanDao(): DebtLoanDao
    abstract fun importBatchDao(): ImportBatchDao
    abstract fun recurringTransactionDao(): RecurringTransactionDao
    abstract fun goalDao(): GoalDao
    abstract fun transactionBookmarkDao(): TransactionBookmarkDao
    abstract fun taxTemplateDao(): TaxTemplateDao
    abstract fun stagedImportDao(): StagedImportDao
    abstract fun exportMetadataDao(): ExportMetadataDao

    suspend fun resetDatabase() {
        seedDemoData()
    }

    suspend fun seedDemoData() {
        if (!BuildConfig.DEBUG) {
            throw SecurityException("Demo seeding is disabled in release builds")
        }
        withContext(Dispatchers.IO) {
            val db = openHelper.writableDatabase
            db.execSQL("PRAGMA foreign_keys = OFF;")
            try {
                clearAllTables()
            } finally {
                db.execSQL("PRAGMA foreign_keys = ON;")
            }
            seedMinimalistAccounts(db)
        }
    }

    suspend fun resetToProductionDefaults() {
        withContext(Dispatchers.IO) {
            val db = openHelper.writableDatabase
            db.execSQL("PRAGMA foreign_keys = OFF;")
            try {
                clearAllTables()
            } finally {
                db.execSQL("PRAGMA foreign_keys = ON;")
            }
            DefaultDataSeeder.injectProductionDefaults(db)
        }
    }

    suspend fun getDatabaseStats(): DatabaseStats = withContext(Dispatchers.IO) {
        val db = openHelper.readableDatabase
        fun count(table: String): Int = runCatching {
            db.query("SELECT COUNT(*) FROM $table").use { cursor ->
                if (cursor.moveToFirst()) cursor.getInt(0) else 0
            }
        }.getOrDefault(0)

        DatabaseStats(
            accountsCount = count("accounts"),
            journalEntriesCount = count("journal_entries"),
            ledgerLegsCount = count("ledger_entries"),
            assetHoldingsCount = count("asset_holdings"),
            investmentPositionsCount = count("investment_positions"),
            investmentTradesCount = count("investment_trades"),
            envelopesCount = count("envelopes"),
            debtLoansCount = count("debt_loans"),
            goalsCount = count("financial_goals"),
            recurringCount = count("recurring_transactions"),
            stagedTransactionsCount = count("staged_transactions"),
            merchantRulesCount = count("merchant_rules"),
            categoriesCount = runCatching {
                db.query(
                    "SELECT COUNT(*) FROM accounts WHERE type IN ('INCOME', 'EXPENSE') AND is_active = 1"
                ).use { cursor ->
                    if (cursor.moveToFirst()) cursor.getInt(0) else 0
                }
            }.getOrDefault(0)
        )
    }

    /**
     * Executes non-destructive SQLite maintenance:
     * - Checkpoints and truncates WAL log to reclaim disk space.
     * - Optimizes internal query indexes.
     * - Runs VACUUM outside active transactions to defragment SQLite pages.
     */
    suspend fun optimizeDatabase(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val db = openHelper.writableDatabase
            db.query("PRAGMA wal_checkpoint(TRUNCATE)").close()
            db.query("PRAGMA optimize").close()
            db.execSQL("VACUUM")
        }
    }

    companion object {
        const val DATABASE_NAME = "money_manager.db"

        @Volatile
        private var INSTANCE: MoneyManagerDatabase? = null

        fun getInstance(context: Context): MoneyManagerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context).also { INSTANCE = it }
            }
        }

        fun resetInstance(context: Context): MoneyManagerDatabase {
            return synchronized(this) {
                try {
                    INSTANCE?.close()
                } catch (e: Exception) {
                    // Ignored if already closed
                }
                INSTANCE = null
                buildDatabase(context).also { INSTANCE = it }
            }
        }

        fun closeInstance() {
            synchronized(this) {
                try {
                    INSTANCE?.close()
                } catch (e: Exception) {
                    // Ignored
                }
                INSTANCE = null
            }
        }

        private fun buildDatabase(context: Context): MoneyManagerDatabase {
            val builder = Room.databaseBuilder(
                context.applicationContext,
                MoneyManagerDatabase::class.java,
                DATABASE_NAME
            )
                .addMigrations(*DatabaseMigrations.ALL_MIGRATIONS)
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        DefaultDataSeeder.injectProductionDefaults(db)
                    }

                    override fun onOpen(db: SupportSQLiteDatabase) {
                        super.onOpen(db)
                        GoalToEnvelopeMigration.migrateUnlinkedGoalsIfNeeded(db)
                    }
                })
            if (BuildConfig.DEBUG) {
                builder.fallbackToDestructiveMigration(dropAllTables = true)
            }
            return builder.build()
        }

        /**
         * Delegates database seeding to [DatabaseSeeder] on database creation and reset.
         */
        internal fun seedMinimalistAccounts(db: SupportSQLiteDatabase) {
            DatabaseSeeder.seedDatabase(db)
        }
    }
}
