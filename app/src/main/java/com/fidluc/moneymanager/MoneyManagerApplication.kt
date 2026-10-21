package com.fidluc.moneymanager

import android.app.Application
import com.fidluc.moneymanager.core.datastore.AppConfigDataStore
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.core.security.BiometricAuthManager
import com.fidluc.moneymanager.core.security.BiometricSecurityManager
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.AssetRepository
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.GoalRepository
import com.fidluc.moneymanager.data.repository.InvestmentRepository
import com.fidluc.moneymanager.data.repository.RecurringTransactionRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.MoneyManagerDatabase

/**
 * Dependency container contract decoupling ViewModel factories from direct Application class references.
 */
interface AppContainer {
    val database: MoneyManagerDatabase
    val accountRepository: AccountRepository
    val transactionRepository: TransactionRepository
    val envelopeRepository: EnvelopeRepository
    val assetRepository: AssetRepository
    val debtLoanRepository: DebtLoanRepository
    val investmentRepository: InvestmentRepository
    val recurringTransactionRepository: RecurringTransactionRepository
    val goalRepository: GoalRepository
    val transactionBookmarkRepository: com.fidluc.moneymanager.data.repository.TransactionBookmarkRepository
    val dataPortabilityRepository: com.fidluc.moneymanager.data.repository.DataPortabilityRepository
    val appSettingsDataStore: AppSettingsDataStore
    val appConfigDataStore: AppConfigDataStore
    val biometricAuthManager: BiometricAuthManager
    val biometricSecurityManager: BiometricSecurityManager
}

/**
 * Root Android Application container implementing [AppContainer].
 */
class MoneyManagerApplication : Application(), AppContainer {

    override val database: MoneyManagerDatabase by lazy {
        MoneyManagerDatabase.getInstance(this)
    }

    override val accountRepository: AccountRepository by lazy {
        AccountRepository(database.accountDao())
    }

    override val transactionRepository: TransactionRepository by lazy {
        TransactionRepository(database.ledgerDao())
    }

    override val envelopeRepository: EnvelopeRepository by lazy {
        EnvelopeRepository(database.envelopeDao())
    }

    override val assetRepository: AssetRepository by lazy {
        AssetRepository(database.assetDao())
    }

    override val debtLoanRepository: DebtLoanRepository by lazy {
        DebtLoanRepository(database.debtLoanDao(), database.accountDao(), database.ledgerDao())
    }

    override val investmentRepository: InvestmentRepository by lazy {
        InvestmentRepository(database.investmentDao())
    }

    override val recurringTransactionRepository: RecurringTransactionRepository by lazy {
        RecurringTransactionRepository(database.recurringTransactionDao())
    }

    override val goalRepository: GoalRepository by lazy {
        GoalRepository(database.goalDao())
    }

    override val transactionBookmarkRepository: com.fidluc.moneymanager.data.repository.TransactionBookmarkRepository by lazy {
        com.fidluc.moneymanager.data.repository.TransactionBookmarkRepository(
            database.transactionBookmarkDao(),
            database.ledgerDao()
        )
    }

    override val dataPortabilityRepository: com.fidluc.moneymanager.data.repository.DataPortabilityRepository by lazy {
        com.fidluc.moneymanager.data.repository.DataPortabilityRepository(database)
    }

    override val appSettingsDataStore: AppSettingsDataStore by lazy {
        AppSettingsDataStore(this)
    }

    override val appConfigDataStore: AppConfigDataStore by lazy {
        AppConfigDataStore(this)
    }

    override val biometricAuthManager: BiometricAuthManager by lazy {
        BiometricAuthManager(this)
    }

    override val biometricSecurityManager: BiometricSecurityManager by lazy {
        BiometricSecurityManager(appSettingsDataStore)
    }
}
