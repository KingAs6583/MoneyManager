package com.fidluc.moneymanager.feature.qalab

import android.content.Context
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.core.achievements.AchievementEngine
import com.fidluc.moneymanager.core.automation.StartupCatchUpEngine
import com.fidluc.moneymanager.core.datastore.AppConfigDataStore
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TestSettingsViewModelTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var appConfigDataStore: AppConfigDataStore
    private lateinit var appSettingsDataStore: AppSettingsDataStore
    private lateinit var achievementEngine: AchievementEngine
    private lateinit var startupCatchUpEngine: StartupCatchUpEngine
    private lateinit var viewModel: TestSettingsViewModel

    @Before
    override fun setUp() {
        super.setUp()
        val context = ApplicationProvider.getApplicationContext<Context>()
        appConfigDataStore = AppConfigDataStore(context)
        appSettingsDataStore = AppSettingsDataStore(context)

        val transactionRepo = TransactionRepository(
            ledgerDao = ledgerDao,
            accountDao = accountDao,
            investmentTradeDao = investmentTradeDao,
            investmentDao = investmentDao,
            ledgerAnalyticsDao = ledgerAnalyticsDao
        )
        achievementEngine = AchievementEngine(
            appConfigDataStore = appConfigDataStore,
            appSettingsDataStore = appSettingsDataStore,
            accountDao = accountDao,
            debtLoanDao = debtLoanDao,
            investmentTradeDao = investmentTradeDao,
            assetDao = assetDao,
            ledgerDao = ledgerDao,
            envelopeDao = envelopeDao,
            investmentDao = investmentDao,
            dispatcher = testDispatcher
        )
        startupCatchUpEngine = StartupCatchUpEngine(
            appConfigDataStore = appConfigDataStore,
            envelopeDao = envelopeDao,
            accountDao = accountDao,
            recurringTransactionDao = recurringTransactionDao,
            transactionRepository = transactionRepo,
            defaultDispatcher = testDispatcher
        )

        viewModel = TestSettingsViewModel(
            database = db,
            appConfigDataStore = appConfigDataStore,
            achievementEngine = achievementEngine,
            startupCatchUpEngine = startupCatchUpEngine,
            appContext = null
        )
    }

    @After
    override fun tearDown() {
        viewModel.viewModelScope.cancel()
        super.tearDown()
    }

    @Test
    fun toggleLoggingAndStatusMessage_updateControlsState() = runTest {
        viewModel.toggleLogging(false)
        assertFalse(viewModel.qaControlsState.first().isLoggingEnabled)
        assertTrue(viewModel.statusMessage.first().contains("silenced", ignoreCase = true))

        viewModel.toggleLogging(true)
        assertTrue(viewModel.qaControlsState.first().isLoggingEnabled)
        assertTrue(viewModel.statusMessage.first().contains("enabled", ignoreCase = true))
    }

    @Test
    fun runLedgerParityAndEnvelopePoolAudits_passOnCleanDb() = runTest {
        viewModel.runLedgerParityAudit()
        val ledgerAudits = viewModel.auditResultsListState.first { it.isNotEmpty() }
        assertTrue(ledgerAudits.last().passed)
        viewModel.qaControlsState.first { !it.isBusy }
        assertNotNull(viewModel.statusMessage.first())

        viewModel.runEnvelopePoolAudit()
        val status = viewModel.statusMessage.first()
        assertNotNull(status)
        assertTrue(viewModel.auditResultsListState.value.last().passed)
    }

    @Test
    fun setStreakAndOnboarding_updateGamificationState() = runTest {
        viewModel.setStreakDays(7)
        assertTrue(
            viewModel.statusMessage.first().contains("7", ignoreCase = true)
        )

        viewModel.setOnboardingCompleted(false)
        assertTrue(
            viewModel.statusMessage.first().contains("reset", ignoreCase = true)
        )

        val gamification =
            viewModel.gamificationState.first { it.currentStreakDays == 7 && !it.isOnboardingCompleted }
        assertEquals(7, gamification.currentStreakDays)
        assertFalse(gamification.isOnboardingCompleted)

        viewModel.resetAllMilestones()
        assertTrue(
            viewModel.statusMessage.first().contains("reset", ignoreCase = true)
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun simulateTimeJump_rejectsOutOfRangeDays() {
        viewModel.simulateTimeJump(days = 0)
    }
}
