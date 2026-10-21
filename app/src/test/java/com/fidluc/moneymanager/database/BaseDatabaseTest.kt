package com.fidluc.moneymanager.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.fidluc.moneymanager.database.dao.AccountDao
import com.fidluc.moneymanager.database.dao.AssetDao
import com.fidluc.moneymanager.database.dao.DebtLoanDao
import com.fidluc.moneymanager.database.dao.EnvelopeDao
import com.fidluc.moneymanager.database.dao.ImportBatchDao
import com.fidluc.moneymanager.database.dao.InvestmentDao
import com.fidluc.moneymanager.database.dao.LedgerDao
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
    protected lateinit var ledgerDao: LedgerDao
    protected lateinit var envelopeDao: EnvelopeDao
    protected lateinit var assetDao: AssetDao
    protected lateinit var investmentDao: InvestmentDao
    protected lateinit var debtLoanDao: DebtLoanDao
    protected lateinit var importBatchDao: ImportBatchDao

    @Before
    open fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, MoneyManagerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        accountDao = db.accountDao()
        ledgerDao = db.ledgerDao()
        envelopeDao = db.envelopeDao()
        assetDao = db.assetDao()
        investmentDao = db.investmentDao()
        debtLoanDao = db.debtLoanDao()
        importBatchDao = db.importBatchDao()
    }

    @After
    open fun tearDown() {
        db.close()
    }
}
