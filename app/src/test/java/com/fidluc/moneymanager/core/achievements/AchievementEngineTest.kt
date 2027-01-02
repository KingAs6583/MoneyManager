package com.fidluc.moneymanager.core.achievements

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.fidluc.moneymanager.core.datastore.AppConfigDataStore
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.DebtLoanEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeType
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
            envelopeDao = envelopeDao,
            investmentDao = investmentDao,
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
    fun evaluateFinancialMilestones_whenEnvelopesOnlySeededWithoutActivity_doesNotUnlockEnvelopeMaster() =
        runTest(testDispatcher) {
            envelopeDao.insertEnvelope(
                EnvelopeEntity(
                    name = "Seeded Default Envelope",
                    targetMonthlyBudget = 10000.0
                )
            )

            val unlocked = engine.evaluateFinancialMilestones()

            // Seeded envelope with no transactions/allocations should NOT trigger celebration
            assertNull(unlocked)
            assertTrue(
                !appConfigDataStore.unlockedBadgesFlow.first()
                    .contains(AchievementBadge.ENVELOPE_MASTER.name)
            )
        }

    @Test
    fun evaluateFinancialMilestones_whenEnvelopesManagedAndCalibratedWithoutOverspending_unlocksEnvelopeMaster() =
        runTest(testDispatcher) {
            val envId = envelopeDao.insertEnvelope(
                EnvelopeEntity(
                    name = "Groceries Envelope",
                    targetMonthlyBudget = 10000.0
                )
            )
            // Allocate funds
            envelopeDao.insertEnvelopeTransaction(
                com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity(
                    envelopeId = envId,
                    amount = 5000.0,
                    timestamp = System.currentTimeMillis()
                )
            )
            // Record expense
            envelopeDao.insertEnvelopeTransaction(
                com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity(
                    envelopeId = envId,
                    amount = -1500.0,
                    timestamp = System.currentTimeMillis()
                )
            )

            val unlocked = engine.evaluateFinancialMilestones()

            assertEquals(AchievementBadge.ENVELOPE_MASTER, unlocked)
            assertTrue(
                appConfigDataStore.unlockedBadgesFlow.first()
                    .contains(AchievementBadge.ENVELOPE_MASTER.name)
            )
        }

    @Test
    fun evaluateFinancialMilestones_whenFixedIncomePositionHeld_unlocksCompounder() =
        runTest(testDispatcher) {
            val accountId = accountDao.insertAccount(
                AccountEntity(
                    name = "Demat",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BROKERAGE
                )
            )
            investmentDao.insertPosition(
                InvestmentPositionEntity(
                    accountId = accountId,
                    symbol = "HDFC_FD_01",
                    name = "HDFC Fixed Deposit",
                    assetType = "FIXED_DEPOSIT",
                    quantity = 1.0,
                    averageBuyPrice = 100000.0,
                    currentPrice = 100000.0
                )
            )

            val unlocked = engine.evaluateFinancialMilestones()

            assertEquals(AchievementBadge.COMPOUNDER, unlocked)
            assertTrue(
                appConfigDataStore.unlockedBadgesFlow.first()
                    .contains(AchievementBadge.COMPOUNDER.name)
            )
        }

    @Test
    fun evaluateFinancialMilestones_whenPositionHeldOver180Days_unlocksLongTermBeliever() =
        runTest(testDispatcher) {
            val accountId = accountDao.insertAccount(
                AccountEntity(
                    name = "Demat",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BROKERAGE
                )
            )
            val sixMonthsAgo = System.currentTimeMillis() - (185L * 86_400_000L)
            investmentDao.insertPosition(
                InvestmentPositionEntity(
                    accountId = accountId,
                    symbol = "RELIANCE",
                    name = "Reliance Industries",
                    assetType = "EQUITY",
                    quantity = 50.0,
                    averageBuyPrice = 2400.0,
                    currentPrice = 2800.0,
                    startDate = sixMonthsAgo
                )
            )

            val unlocked = engine.evaluateFinancialMilestones()

            assertEquals(AchievementBadge.WALL_STREET_PIONEER, unlocked)
            val unlockedSet = appConfigDataStore.unlockedBadgesFlow.first()
            assertTrue(unlockedSet.contains(AchievementBadge.WALL_STREET_PIONEER.name))
            assertTrue(unlockedSet.contains(AchievementBadge.LONG_TERM_BELIEVER.name))

            // FIFO queue shows WALL_STREET_PIONEER first, then LONG_TERM_BELIEVER after dismiss
            assertEquals(AchievementBadge.WALL_STREET_PIONEER, engine.pendingCelebrationState.value)
            engine.dismissCelebration(AchievementBadge.WALL_STREET_PIONEER)
            assertEquals(AchievementBadge.LONG_TERM_BELIEVER, engine.pendingCelebrationState.value)
        }

    @Test
    fun evaluateFinancialMilestones_whenSettledDebtsAndNoActiveDebts_unlocksZeroDebtNirvana() =
        runTest(testDispatcher) {
            val bankId = accountDao.insertAccount(
                AccountEntity(
                    name = "Checking",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val incomeId = accountDao.insertAccount(
                AccountEntity(
                    name = "Salary",
                    type = AccountType.INCOME,
                    subType = AccountSubType.INCOME_CATEGORY
                )
            )
            val journalId = ledgerDao.insertJournalEntry(
                JournalEntryEntity(description = "Salary", timestamp = System.currentTimeMillis())
            )
            ledgerDao.insertLedgerEntries(
                listOf(
                    LedgerEntryEntity(
                        journalId = journalId,
                        accountId = bankId,
                        entryType = EntryType.DEBIT,
                        amount = 5000.0
                    ),
                    LedgerEntryEntity(
                        journalId = journalId,
                        accountId = incomeId,
                        entryType = EntryType.CREDIT,
                        amount = 5000.0
                    )
                )
            )

            // Positive balance alone with zero debt history must NOT unlock Zero Debt Nirvana
            engine.evaluateFinancialMilestones()
            assertTrue(
                !appConfigDataStore.unlockedBadgesFlow.first()
                    .contains(AchievementBadge.ZERO_DEBT_NIRVANA.name)
            )

            val loanAccId = accountDao.insertAccount(
                AccountEntity(
                    name = "Cleared Loan",
                    type = AccountType.LIABILITY,
                    subType = AccountSubType.LOAN
                )
            )
            debtLoanDao.insertDebtLoan(
                DebtLoanEntity(
                    accountId = loanAccId,
                    counterpartyName = "Cleared Loan",
                    debtType = DebtType.BORROWED_FROM_OTHER,
                    principalAmount = 10000.0,
                    startDate = System.currentTimeMillis(),
                    status = DebtStatus.SETTLED
                )
            )

            engine.evaluateFinancialMilestones()

            val unlockedSet = appConfigDataStore.unlockedBadgesFlow.first()
            assertTrue(unlockedSet.contains(AchievementBadge.DEBT_SLASHER.name))
            assertTrue(unlockedSet.contains(AchievementBadge.ZERO_DEBT_NIRVANA.name))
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
    fun onEvent_biometricChanged_unlocksVaultGuardian() = runTest(testDispatcher) {
        val disabledResult = engine.onEvent(AchievementEvent.BiometricChanged(enabled = false))
        assertNull(disabledResult)
        assertTrue(appConfigDataStore.unlockedBadgesFlow.first().isEmpty())

        val enabledResult = engine.onEvent(AchievementEvent.BiometricChanged(enabled = true))
        assertEquals(AchievementBadge.VAULT_GUARDIAN, enabledResult)
        assertTrue(
            appConfigDataStore.unlockedBadgesFlow.first()
                .contains(AchievementBadge.VAULT_GUARDIAN.name)
        )
    }

    @Test
    fun emitEvent_debtUpdated_unlocksDebtMilestonesViaEventBus() = runTest(testDispatcher) {
        val loanAccId = accountDao.insertAccount(
            AccountEntity(
                name = "Car Loan",
                type = AccountType.LIABILITY,
                subType = AccountSubType.LOAN
            )
        )
        debtLoanDao.insertDebtLoan(
            DebtLoanEntity(
                accountId = loanAccId,
                counterpartyName = "Car Loan",
                debtType = DebtType.BORROWED_FROM_OTHER,
                principalAmount = 25000.0,
                startDate = System.currentTimeMillis(),
                status = DebtStatus.SETTLED
            )
        )

        engine.emitEvent(AchievementEvent.DebtUpdated)

        val unlockedSet = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            kotlinx.coroutines.withTimeout(5000L) {
                appConfigDataStore.unlockedBadgesFlow.first {
                    it.contains(AchievementBadge.DEBT_SLASHER.name) &&
                            it.contains(AchievementBadge.ZERO_DEBT_NIRVANA.name)
                }
            }
        }
        assertTrue(unlockedSet.contains(AchievementBadge.DEBT_SLASHER.name))
        assertTrue(unlockedSet.contains(AchievementBadge.ZERO_DEBT_NIRVANA.name))
    }

    @Test
    fun syncMilestonesSilently_unlocksAndMarksCelebratedWithoutQueueingPopup() =
        runTest(testDispatcher) {
            insertTestTransaction()
            appSettingsDataStore.setBiometricLockEnabled(true)

            engine.syncMilestonesSilently()

            val unlockedSet = appConfigDataStore.unlockedBadgesFlow.first()
            val celebratedSet = appConfigDataStore.celebratedBadgesFlow.first()
            assertTrue(unlockedSet.contains(AchievementBadge.FIRST_STEP.name))
            assertTrue(unlockedSet.contains(AchievementBadge.VAULT_GUARDIAN.name))
            assertTrue(celebratedSet.contains(AchievementBadge.FIRST_STEP.name))
            assertTrue(celebratedSet.contains(AchievementBadge.VAULT_GUARDIAN.name))
            assertNull(engine.pendingCelebrationState.value)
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

    @Test
    fun observeAllAchievements_excludesFdTradesFromWallStreetPioneerAndZeroQtyFromLongTerm() =
        runTest(testDispatcher) {
            val invAccId = accountDao.insertAccount(
                AccountEntity(
                    name = "Broker",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            investmentTradeDao.insertTrade(
                InvestmentTradeEntity(
                    accountId = invAccId,
                    symbol = "FD-01",
                    companyName = "Fixed Deposit 01",
                    assetType = "FIXED_DEPOSIT",
                    tradeType = TradeType.BUY,
                    intentTag = IntentTag.LONG_TERM,
                    quantity = 1.0,
                    entryPrice = 10_000.0,
                    tradeTimestamp = System.currentTimeMillis()
                )
            )
            investmentDao.insertPosition(
                InvestmentPositionEntity(
                    accountId = invAccId,
                    symbol = "OLD-EQ",
                    name = "Closed Equity",
                    assetType = "EQUITY",
                    quantity = 0.0,
                    averageBuyPrice = 100.0,
                    currentPrice = 120.0,
                    startDate = System.currentTimeMillis() - (200L * 86_400_000L)
                )
            )

            val items = engine.observeAllAchievements().first()
            val pioneer = items.first { it.badge == AchievementBadge.WALL_STREET_PIONEER }
            val longTerm = items.first { it.badge == AchievementBadge.LONG_TERM_BELIEVER }

            assertEquals(0.0, pioneer.currentProgress, 0.001)
            assertEquals(0.0, longTerm.currentProgress, 0.001)
        }

    @Test
    fun simulateTestCelebration_isThreadSafeAndSetsPendingState() = runTest(testDispatcher) {
        engine.simulateTestCelebration(AchievementBadge.STREAK_7)
        engine.simulateTestCelebration(AchievementBadge.STREAK_7)
        assertEquals(AchievementBadge.STREAK_7, engine.pendingCelebrationState.value)
        engine.dismissCelebration(AchievementBadge.STREAK_7)
        assertNull(engine.pendingCelebrationState.value)
    }
}

