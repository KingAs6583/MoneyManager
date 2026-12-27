package com.fidluc.moneymanager.feature.portability

import android.app.Application
import android.content.Context
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.DataPortabilityRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DataPortabilityViewModelTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var application: Application
    private lateinit var appSettingsDataStore: AppSettingsDataStore
    private lateinit var portabilityRepo: DataPortabilityRepository
    private lateinit var accountRepo: AccountRepository
    private lateinit var transactionRepo: TransactionRepository
    private lateinit var viewModel: DataPortabilityViewModel

    @Before
    override fun setUp() {
        super.setUp()
        application = ApplicationProvider.getApplicationContext<Context>() as Application
        appSettingsDataStore = AppSettingsDataStore(application)
        portabilityRepo = DataPortabilityRepository(db, Dispatchers.Unconfined)
        accountRepo = AccountRepository(accountDao, Dispatchers.Unconfined)
        transactionRepo = TransactionRepository(
            ledgerDao = ledgerDao,
            accountDao = accountDao,
            investmentTradeDao = investmentTradeDao,
            investmentDao = investmentDao,
            ledgerAnalyticsDao = ledgerAnalyticsDao
        )

        runBlocking {
            accountRepo.createAccount("HDFC Bank", AccountType.ASSET, AccountSubType.BANK)
            accountRepo.createAccount(
                "Dining",
                AccountType.EXPENSE,
                AccountSubType.EXPENSE_CATEGORY
            )
        }

        viewModel = DataPortabilityViewModel(
            application = application,
            dataPortabilityRepository = portabilityRepo,
            accountRepository = accountRepo,
            transactionRepository = transactionRepo,
            appSettingsDataStore = appSettingsDataStore,
            googleDriveBackupManager = null
        )
    }

    @After
    override fun tearDown() {
        viewModel.viewModelScope.cancel()
        super.tearDown()
    }

    @Test
    fun backupSummaryState_countsFinancialAccountsAndCategoriesSeparately() = runTest {
        val summary =
            viewModel.backupSummaryState.first { it.activeAccountCount > 0 || it.categoryCount > 0 }
        assertEquals(1, summary.activeAccountCount)
        assertEquals(1, summary.categoryCount)
        assertEquals(0, summary.transactionCount)
        assertFalse(summary.isEncryptionEnabled)
        assertTrue(summary.fiscalYearLabel.startsWith("FY "))
    }

    @Test
    fun setEncryptionEnabledAndClearBackupProgress_updateState() = runTest {
        viewModel.setEncryptionEnabled(true)
        assertTrue(viewModel.backupSummaryState.first { it.isEncryptionEnabled }.isEncryptionEnabled)

        viewModel.clearBackupProgress()
        val progress = viewModel.backupProgressState.value
        assertFalse(progress.isProcessing)
        assertFalse(progress.isError)
        assertFalse(progress.isSuccess)
    }

    @Test
    fun driveBackupState_defaultsDisconnectedWhenManagerAbsent() = runTest {
        val driveState = viewModel.driveBackupState.first()
        assertFalse(driveState.isDriveConnected)
        assertNull(driveState.driveAccountEmail)
        assertTrue(driveState.driveBackups.isEmpty())
    }

    @Test
    fun backupToUserFolderNow_withoutWorkspaceSelectedEmitsPrompt() = runTest {
        viewModel.backupToUserFolderNow()
        val msg = viewModel.userMessage.first()
        assertTrue(msg.contains("workspace folder", ignoreCase = true))
        assertNotNull(viewModel.lastExportedFile)
        viewModel.clearLastExportedFile()
        assertNull(viewModel.lastExportedFile.value)
    }
}
