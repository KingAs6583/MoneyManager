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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    val recurringCount: Int = 0,
    val stagedTransactionsCount: Int = 0,
    val merchantRulesCount: Int = 0,
    val categoriesCount: Int = 0
)

/**
 * MoneyManager Room Database holding all 21 double-entry financial, envelope budgeting,
 * recurring schedule, portfolio tracking, and statement staging entities.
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
            withMaintenanceMutex {
                val db = openHelper.writableDatabase
                runInTransaction {
                    clearAllTablesInTransaction(db)
                    seedMinimalistAccounts(db)
                }
                invalidationTracker.refreshVersionsAsync()
            }
        }
    }

    suspend fun resetToProductionDefaults() {
        withContext(Dispatchers.IO) {
            withMaintenanceMutex {
                val db = openHelper.writableDatabase
                runInTransaction {
                    clearAllTablesInTransaction(db)
                    DefaultDataSeeder.injectProductionDefaults(db)
                }
                invalidationTracker.refreshVersionsAsync()
            }
        }
    }

    private fun clearAllTablesInTransaction(db: SupportSQLiteDatabase) {
        db.execSQL("DELETE FROM transactions_fts")
        db.execSQL("DELETE FROM ledger_entries")
        db.execSQL("DELETE FROM envelope_transactions")
        db.execSQL("DELETE FROM envelope_rules")
        db.execSQL("DELETE FROM depreciation_schedules")
        db.execSQL("DELETE FROM corporate_actions")
        db.execSQL("DELETE FROM investment_trades")
        db.execSQL("DELETE FROM investment_positions")
        db.execSQL("DELETE FROM recurring_transactions")
        db.execSQL("DELETE FROM transaction_bookmarks")
        db.execSQL("DELETE FROM account_fiscal_snapshots")
        db.execSQL("DELETE FROM debt_loans")
        db.execSQL("DELETE FROM journal_entries")
        db.execSQL("DELETE FROM import_batches")
        db.execSQL("DELETE FROM staged_transactions")
        db.execSQL("DELETE FROM merchant_rules")
        db.execSQL("DELETE FROM tax_templates")
        db.execSQL("DELETE FROM export_metadata")
        db.execSQL("UPDATE accounts SET parent_id = NULL, default_envelope_id = NULL, default_asset_id = NULL")
        db.execSQL("DELETE FROM asset_holdings")
        db.execSQL("DELETE FROM envelopes")
        db.execSQL("DELETE FROM accounts")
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
        try {
            withMaintenanceMutex {
                val db = openHelper.writableDatabase
                db.query("PRAGMA wal_checkpoint(TRUNCATE)").close()
                db.query("PRAGMA optimize").close()
                db.execSQL("VACUUM")
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        const val DATABASE_NAME = "money_manager.db"

        val dbMaintenanceMutex = Mutex()

        suspend inline fun <T> withMaintenanceMutex(block: () -> T): T =
            dbMaintenanceMutex.withLock { block() }

        inline fun <T> withMaintenanceLockBlocking(crossinline block: () -> T): T =
            runBlocking {
                dbMaintenanceMutex.withLock { block() }
            }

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
