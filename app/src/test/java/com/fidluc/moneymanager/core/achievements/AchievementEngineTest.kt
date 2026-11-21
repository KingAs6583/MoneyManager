package com.fidluc.moneymanager.core.achievements

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.fidluc.moneymanager.core.datastore.AppConfigDataStore
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.DebtLoanEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class AchievementEngineTest : BaseDatabaseTest() {

    private lateinit var appConfigDataStore: AppConfigDataStore
    private lateinit var appSettingsDataStore: AppSettingsDataStore
    private lateinit var engine: AchievementEngine
    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    override fun setUp() {
        super.setUp()
        val context = ApplicationProvider.getApplicationContext<Context>()
        appConfigDataStore = AppConfigDataStore(context)
        appSettingsDataStore = AppSettingsDataStore(context)

        engine = AchievementEngine(
            appConfigDataStore = appConfigDataStore,
            appSettingsDataStore = appSettingsDataStore,
            accountDao = accountDao,
            debtLoanDao = debtLoanDao,
            investmentTradeDao = investmentTradeDao,
            assetDao = assetDao,
            ledgerDao = ledgerDao,
            dispatcher = testDispatcher
        )

        runTest(testDispatcher) {
            appConfigDataStore.clear()
            appSettingsDataStore.clear()
            appConfigDataStore.setOnboardingCompleted(true)
        }
    }

    private suspend fun insertTestTransaction(): Long {
        val assetAccId = accountDao.insertAccount(
            AccountEntity(name = "Bank", type = AccountType.ASSET, subType = AccountSubType.BANK)
        )
        val expenseAccId = accountDao.insertAccount(
            AccountEntity(
                name = "Groceries",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val journalId = ledgerDao.insertJournalEntry(
            JournalEntryEntity(
                description = "Groceries",
                timestamp = System.currentTimeMillis()
            )
        )
        ledgerDao.insertLedgerEntries(
            listOf(
                LedgerEntryEntity(
                    journalId = journalId,
                    accountId = expenseAccId,
                    entryType = EntryType.DEBIT,
                    amount = 100.0
                ),
                LedgerEntryEntity(
                    journalId = journalId,
                    accountId = assetAccId,
                    entryType = EntryType.CREDIT,
                    amount = 100.0
                )
            )
        )
        return journalId
    }

    @Test
    fun evaluateDailyStreak_whenNoTransactionsRecorded_doesNotUnlockOrCelebrate() =
        runTest(testDispatcher) {
            val unlocked = engine.evaluateDailyStreak()

            assertNull(unlocked)
            assertNull(engine.pendingCelebrationState.value)
            assertEquals(0, appConfigDataStore.currentStreakDaysFlow.first())
            assertTrue(appConfigDataStore.unlockedBadgesFlow.first().isEmpty())
        }

    @Test
    fun evaluateDailyStreak_whenOnboardingNotCompleted_doesNotUnlockOrCelebrate() =
        runTest(testDispatcher) {
            insertTestTransaction()
            appConfigDataStore.setOnboardingCompleted(false)

            val unlocked = engine.evaluateDailyStreak()

            assertNull(unlocked)
            assertNull(engine.pendingCelebrationState.value)
            assertEquals(0, appConfigDataStore.currentStreakDaysFlow.first())
            assertTrue(appConfigDataStore.unlockedBadgesFlow.first().isEmpty())
        }

    @Test
    fun evaluateDailyStreak_firstRun_initializesStreakAndUnlocksFirstStep() =
        runTest(testDispatcher) {
            insertTestTransaction()

            val unlockedBadge = engine.evaluateDailyStreak()

            assertEquals(AchievementBadge.FIRST_STEP, unlockedBadge)
            assertEquals(1, appConfigDataStore.currentStreakDaysFlow.first())
            assertEquals(1, appConfigDataStore.longestStreakDaysFlow.first())
            assertTrue(
                appConfigDataStore.unlockedBadgesFlow.first()
                    .contains(AchievementBadge.FIRST_STEP.name)
            )
        }

    @Test
    fun evaluateDailyStreak_sameDay_keepsStreak() = runTest(testDispatcher) {
        insertTestTransaction()
        engine.evaluateDailyStreak()
        val currentStreak = appConfigDataStore.currentStreakDaysFlow.first()

        val secondRunBadge = engine.evaluateDailyStreak()
        assertNull(secondRunBadge)
        assertEquals(currentStreak, appConfigDataStore.currentStreakDaysFlow.first())
    }

    @Test
    fun evaluateDailyStreak_yesterday_incrementsStreak() = runTest(testDispatcher) {
        insertTestTransaction()
        val yesterday = LocalDate.now().minusDays(1).toString()
        appConfigDataStore.updateStreak(
            currentStreak = 3,
            longestStreak = 5,
            date = yesterday,
            timestamp = System.currentTimeMillis() - 86400000L
        )

        engine.evaluateDailyStreak()

        assertEquals(4, appConfigDataStore.currentStreakDaysFlow.first())
        assertEquals(5, appConfigDataStore.longestStreakDaysFlow.first())
        assertTrue(engine.isTodayLoggedFlow.first())
    }

    @Test
    fun evaluateDailyStreak_twoDaysAgo_resetsStreakToOne() = runTest(testDispatcher) {
        insertTestTransaction()
        val twoDaysAgo = LocalDate.now().minusDays(2).toString()
        appConfigDataStore.updateStreak(
            currentStreak = 10,
            longestStreak = 15,
            date = twoDaysAgo,
            timestamp = System.currentTimeMillis() - 172800000L
        )

        engine.evaluateDailyStreak()

        assertEquals(1, appConfigDataStore.currentStreakDaysFlow.first())
        assertEquals(15, appConfigDataStore.longestStreakDaysFlow.first())
        assertTrue(engine.isTodayLoggedFlow.first())
    }

    @Test
    fun simulateTestCelebration_queuesCelebrationAndDismissClears() = runTest(testDispatcher) {
        assertNull(engine.pendingCelebrationState.value)

        engine.simulateTestCelebration(AchievementBadge.STREAK_7)
        assertEquals(AchievementBadge.STREAK_7, engine.pendingCelebrationState.value)

        engine.dismissCelebration(AchievementBadge.STREAK_7)
        assertNull(engine.pendingCelebrationState.value)
        assertTrue(
            appConfigDataStore.celebratedBadgesFlow.first().contains(AchievementBadge.STREAK_7.name)
        )
    }

    @Test
    fun evaluateFinancialMilestones_whenBiometricsEnabled_unlocksVaultGuardian() =
        runTest(testDispatcher) {
            appSettingsDataStore.setBiometricLockEnabled(true)

            val unlocked = engine.evaluateFinancialMilestones()

            assertEquals(AchievementBadge.VAULT_GUARDIAN, unlocked)
            assertTrue(
                appConfigDataStore.unlockedBadgesFlow.first()
                    .contains(AchievementBadge.VAULT_GUARDIAN.name)
            )
        }

    @Test
    fun evaluateFinancialMilestones_whenSettledDebts_unlocksDebtSlasher() =
        runTest(testDispatcher) {
            val accountId = accountDao.insertAccount(
                AccountEntity(
                    name = "Test Loan Account",
                    type = AccountType.LIABILITY,
                    subType = AccountSubType.LOAN
                )
            )

            debtLoanDao.insertDebtLoan(
                DebtLoanEntity(
                    accountId = accountId,
                    counterpartyName = "Bank Loan",
                    debtType = DebtType.BORROWED_FROM_OTHER,
                    principalAmount = 50000.0,
                    startDate = System.currentTimeMillis(),
                    status = DebtStatus.SETTLED
                )
            )

            val unlocked = engine.evaluateFinancialMilestones()

            assertNotNull(unlocked)
            assertTrue(
                appConfigDataStore.unlockedBadgesFlow.first()
                    .contains(AchievementBadge.DEBT_SLASHER.name)
            )
        }

    @Test
    fun forceSetStreak_updatesCurrentAndLongestStreak() = runTest(testDispatcher) {
        engine.forceSetStreak(90)

        assertEquals(90, appConfigDataStore.currentStreakDaysFlow.first())
        assertEquals(90, appConfigDataStore.longestStreakDaysFlow.first())
    }

    @Test
    fun unlockAllBadges_unlocksAllBadgesInCatalog() = runTest(testDispatcher) {
        engine.unlockAllBadges()

        val unlocked = appConfigDataStore.unlockedBadgesFlow.first()
        assertEquals(AchievementBadge.entries.size, unlocked.size)
        assertTrue(unlocked.contains(AchievementBadge.STREAK_365.name))
        assertTrue(unlocked.contains(AchievementBadge.ZERO_DEBT_NIRVANA.name))
    }

    @Test
    fun resetAllMilestones_clearsBadgesAndStreak() = runTest(testDispatcher) {
        engine.forceSetStreak(30)
        engine.unlockAllBadges()

        engine.resetAllMilestones()

        assertEquals(0, appConfigDataStore.currentStreakDaysFlow.first())
        assertTrue(appConfigDataStore.unlockedBadgesFlow.first().isEmpty())
        assertNull(engine.pendingCelebrationState.value)
    }
}

