package com.fidluc.moneymanager.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import com.fidluc.moneymanager.database.converter.RoomTypeConverters
import com.fidluc.moneymanager.database.dao.AccountDao
import com.fidluc.moneymanager.database.dao.AccountFiscalSnapshotDao
import com.fidluc.moneymanager.database.dao.AssetDao
import com.fidluc.moneymanager.database.dao.DebtLoanDao
import com.fidluc.moneymanager.database.dao.EnvelopeDao
import com.fidluc.moneymanager.database.dao.GoalDao
import com.fidluc.moneymanager.database.dao.ImportBatchDao
import com.fidluc.moneymanager.database.dao.InvestmentDao
import com.fidluc.moneymanager.database.dao.LedgerDao
import com.fidluc.moneymanager.database.dao.RecurringTransactionDao
import com.fidluc.moneymanager.database.dao.TransactionBookmarkDao
import com.fidluc.moneymanager.database.entity.AccountEntity
import com.fidluc.moneymanager.database.entity.AccountFiscalSnapshotEntity
import com.fidluc.moneymanager.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.database.entity.CorporateActionEntity
import com.fidluc.moneymanager.database.entity.DebtLoanEntity
import com.fidluc.moneymanager.database.entity.DepreciationScheduleEntity
import com.fidluc.moneymanager.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.database.entity.EnvelopeRuleEntity
import com.fidluc.moneymanager.database.entity.EnvelopeTransactionEntity
import com.fidluc.moneymanager.database.entity.GoalEntity
import com.fidluc.moneymanager.database.entity.ImportBatchEntity
import com.fidluc.moneymanager.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.database.entity.RecurringTransactionEntity
import com.fidluc.moneymanager.database.entity.TransactionBookmarkEntity
import com.fidluc.moneymanager.database.entity.TransactionFtsEntity
import com.fidluc.moneymanager.database.migration.DatabaseMigrations

/**
 * MoneyManager Room Database holding all 15 double-entry financial, envelope budgeting,
 * recurring schedule, goal, and portfolio tracking entities.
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
        AccountFiscalSnapshotEntity::class
    ],
    version = 1,
    exportSchema = true
)
@TypeConverters(RoomTypeConverters::class)
abstract class MoneyManagerDatabase : RoomDatabase() {

    abstract fun accountDao(): AccountDao
    abstract fun accountFiscalSnapshotDao(): AccountFiscalSnapshotDao
    abstract fun ledgerDao(): LedgerDao
    abstract fun envelopeDao(): EnvelopeDao
    abstract fun assetDao(): AssetDao
    abstract fun investmentDao(): InvestmentDao
    abstract fun debtLoanDao(): DebtLoanDao
    abstract fun importBatchDao(): ImportBatchDao
    abstract fun recurringTransactionDao(): RecurringTransactionDao
    abstract fun goalDao(): GoalDao
    abstract fun transactionBookmarkDao(): TransactionBookmarkDao

    suspend fun resetDatabase() {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            clearAllTables()
            seedMinimalistAccounts(openHelper.writableDatabase)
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

        private fun buildDatabase(context: Context): MoneyManagerDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                MoneyManagerDatabase::class.java,
                DATABASE_NAME
            )
                .addMigrations(*DatabaseMigrations.ALL_MIGRATIONS)
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        seedMinimalistAccounts(db)
                    }
                })
                .build()
        }

        /**
         * Delegates database seeding to [DatabaseSeeder] on database creation and reset.
         */
        internal fun seedMinimalistAccounts(db: SupportSQLiteDatabase) {
            DatabaseSeeder.seedDatabase(db)
        }
    }
}
