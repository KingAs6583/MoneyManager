package com.fidluc.moneymanager

import android.app.Application
import androidx.room.withTransaction
import com.fidluc.moneymanager.core.achievements.AchievementEngine
import com.fidluc.moneymanager.core.achievements.AchievementEvent
import com.fidluc.moneymanager.core.automation.StartupCatchUpEngine
import com.fidluc.moneymanager.core.datastore.AppConfigDataStore
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.core.security.BiometricAuthManager
import com.fidluc.moneymanager.core.security.BiometricSecurityManager
import com.fidluc.moneymanager.core.utils.StrictModeConfig
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import com.fidluc.moneymanager.data.database.TransactionRunner
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.AssetRepository
import com.fidluc.moneymanager.data.repository.DataPortabilityRepository
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.GoalRepository
import com.fidluc.moneymanager.data.repository.InvestmentRepository
import com.fidluc.moneymanager.data.repository.RecurringTransactionRepository
import com.fidluc.moneymanager.data.repository.StatementSandboxRepository
import com.fidluc.moneymanager.data.repository.SystemCategoryProvisioner
import com.fidluc.moneymanager.data.repository.TaxTemplateRepository
import com.fidluc.moneymanager.data.repository.TransactionBookmarkRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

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
    val transactionBookmarkRepository: TransactionBookmarkRepository
    val taxTemplateRepository: TaxTemplateRepository
    val dataPortabilityRepository: DataPortabilityRepository
    val statementSandboxRepository: StatementSandboxRepository
    val appSettingsDataStore: AppSettingsDataStore
    val appConfigDataStore: AppConfigDataStore
    val biometricAuthManager: BiometricAuthManager
    val biometricSecurityManager: BiometricSecurityManager
    val startupCatchUpEngine: StartupCatchUpEngine
    val achievementEngine: AchievementEngine
    val googleDriveBackupManager: com.fidluc.moneymanager.core.cloud.GoogleDriveBackupManager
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
        TransactionRepository(
            ledgerDao = database.ledgerDao(),
            accountDao = database.accountDao(),
            investmentTradeDao = database.investmentTradeDao(),
            investmentDao = database.investmentDao(),
            ledgerAnalyticsDao = database.ledgerAnalyticsDao(),
            database = database
        )
    }

    override val envelopeRepository: EnvelopeRepository by lazy {
        EnvelopeRepository(database.envelopeDao())
    }

    private val transactionRunner: TransactionRunner by lazy {
        object : TransactionRunner {
            override suspend fun <T> run(block: suspend () -> T): T =
                database.withTransaction { block() }
        }
    }

    override val assetRepository: AssetRepository by lazy {
        AssetRepository(
            assetDao = database.assetDao(),
            ledgerDao = database.ledgerDao(),
            accountDao = database.accountDao(),
            debtLoanDao = database.debtLoanDao(),
            transactionRunner = transactionRunner
        )
    }

    override val debtLoanRepository: DebtLoanRepository by lazy {
        DebtLoanRepository(
            debtLoanDao = database.debtLoanDao(),
            accountDao = database.accountDao(),
            ledgerDao = database.ledgerDao(),
            database = database
        )
    }

    override val investmentRepository: InvestmentRepository by lazy {
        InvestmentRepository(
            investmentDao = database.investmentDao(),
            investmentTradeDao = database.investmentTradeDao(),
            ledgerDao = database.ledgerDao(),
            accountDao = database.accountDao(),
            transactionRunner = transactionRunner
        )
    }

    override val recurringTransactionRepository: RecurringTransactionRepository by lazy {
        RecurringTransactionRepository(database.recurringTransactionDao())
    }

    override val goalRepository: GoalRepository by lazy {
        GoalRepository(database.goalDao())
    }

    override val taxTemplateRepository: TaxTemplateRepository by lazy {
        TaxTemplateRepository(
            database.taxTemplateDao(),
            appSettingsDataStore
        )
    }

    override val transactionBookmarkRepository: TransactionBookmarkRepository by lazy {
        TransactionBookmarkRepository(
            database.transactionBookmarkDao(),
            database.ledgerDao(),
            taxTemplateRepository = taxTemplateRepository,
            debtLoanRepository = debtLoanRepository,
            accountDao = database.accountDao()
        )
    }

    override val dataPortabilityRepository: DataPortabilityRepository by lazy {
        DataPortabilityRepository(database)
    }

    override val statementSandboxRepository: StatementSandboxRepository by lazy {
        StatementSandboxRepository(database)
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
        BiometricSecurityManager(context = this, appSettingsDataStore = appSettingsDataStore)
    }

    override val startupCatchUpEngine: StartupCatchUpEngine by lazy {
        StartupCatchUpEngine(
            appConfigDataStore = appConfigDataStore,
            envelopeDao = database.envelopeDao(),
            accountDao = database.accountDao(),
            recurringTransactionDao = database.recurringTransactionDao(),
            transactionRepository = transactionRepository,
            debtLoanRepository = debtLoanRepository
        )
    }

    override val achievementEngine: AchievementEngine by lazy {
        AchievementEngine(
            appConfigDataStore = appConfigDataStore,
            appSettingsDataStore = appSettingsDataStore,
            accountDao = database.accountDao(),
            debtLoanDao = database.debtLoanDao(),
            investmentTradeDao = database.investmentTradeDao(),
            assetDao = database.assetDao(),
            ledgerDao = database.ledgerDao(),
            envelopeDao = database.envelopeDao(),
            investmentDao = database.investmentDao()
        )
    }

    override val googleDriveBackupManager: com.fidluc.moneymanager.core.cloud.GoogleDriveBackupManager by lazy {
        com.fidluc.moneymanager.core.cloud.GoogleDriveBackupManager(this)
    }

    override fun onCreate() {
        super.onCreate()
        if (android.os.Build.FINGERPRINT != "robolectric") {
            StrictModeConfig.enableStrictMode(BuildConfig.DEBUG)
            CoroutineScope(Dispatchers.Default).launch {
                runCatching {
                    SystemCategoryProvisioner.normalizeExistingSystemCategories(database.accountDao())
                    startupCatchUpEngine.catchUpIfNecessary()
                    kotlinx.coroutines.delay(1200L.milliseconds)
                    achievementEngine.emitEvent(AchievementEvent.DailyAppCheck)
                    if (appSettingsDataStore.autoDriveBackupEnabledFlow.first()) {
                        com.fidluc.moneymanager.core.cloud.worker.GoogleDriveAutoBackupScheduler.schedule(
                            this@MoneyManagerApplication
                        )
                    }
                }
            }
        }
    }
}
