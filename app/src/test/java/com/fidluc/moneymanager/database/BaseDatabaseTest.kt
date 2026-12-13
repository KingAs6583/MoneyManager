package com.fidluc.moneymanager.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import com.fidluc.moneymanager.data.database.dao.AccountDao
import com.fidluc.moneymanager.data.database.dao.AccountFiscalSnapshotDao
import com.fidluc.moneymanager.data.database.dao.AssetDao
import com.fidluc.moneymanager.data.database.dao.DebtLoanDao
import com.fidluc.moneymanager.data.database.dao.EnvelopeDao
import com.fidluc.moneymanager.data.database.dao.GoalDao
import com.fidluc.moneymanager.data.database.dao.ImportBatchDao
import com.fidluc.moneymanager.data.database.dao.InvestmentDao
import com.fidluc.moneymanager.data.database.dao.InvestmentTradeDao
import com.fidluc.moneymanager.data.database.dao.LedgerAnalyticsDao
import com.fidluc.moneymanager.data.database.dao.LedgerDao
import com.fidluc.moneymanager.data.database.dao.RecurringTransactionDao
import com.fidluc.moneymanager.data.database.dao.TaxTemplateDao
import com.fidluc.moneymanager.data.database.dao.TransactionBookmarkDao
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Base test harness providing in-memory Room database instance for all database tests.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
abstract class BaseDatabaseTest {

    protected lateinit var db: MoneyManagerDatabase
    protected lateinit var accountDao: AccountDao
    protected lateinit var accountFiscalSnapshotDao: AccountFiscalSnapshotDao
    protected lateinit var ledgerDao: LedgerDao
    protected lateinit var ledgerAnalyticsDao: LedgerAnalyticsDao
    protected lateinit var envelopeDao: EnvelopeDao
    protected lateinit var assetDao: AssetDao
    protected lateinit var investmentDao: InvestmentDao
    protected lateinit var investmentTradeDao: InvestmentTradeDao
    protected lateinit var debtLoanDao: DebtLoanDao
    protected lateinit var importBatchDao: ImportBatchDao
    protected lateinit var goalDao: GoalDao
    protected lateinit var recurringTransactionDao: RecurringTransactionDao
    protected lateinit var transactionBookmarkDao: TransactionBookmarkDao
    protected lateinit var taxTemplateDao: TaxTemplateDao

    @Before
    open fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, MoneyManagerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        accountDao = db.accountDao()
        accountFiscalSnapshotDao = db.accountFiscalSnapshotDao()
        ledgerDao = db.ledgerDao()
        ledgerAnalyticsDao = db.ledgerAnalyticsDao()
        envelopeDao = db.envelopeDao()
        assetDao = db.assetDao()
        investmentDao = db.investmentDao()
        investmentTradeDao = db.investmentTradeDao()
        debtLoanDao = db.debtLoanDao()
        importBatchDao = db.importBatchDao()
        goalDao = db.goalDao()
        recurringTransactionDao = db.recurringTransactionDao()
        transactionBookmarkDao = db.transactionBookmarkDao()
        taxTemplateDao = db.taxTemplateDao()
    }

    @After
    open fun tearDown() {
        db.close()
    }
}
