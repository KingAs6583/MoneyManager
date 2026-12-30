package com.fidluc.moneymanager.feature.analytics

import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.InvestmentRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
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
import java.util.Calendar

@OptIn(ExperimentalCoroutinesApi::class)
class StatsViewModelTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var accountRepository: AccountRepository
    private lateinit var transactionRepository: TransactionRepository
    private lateinit var investmentRepository: InvestmentRepository
    private lateinit var healthViewModel: StatsHealthViewModel
    private lateinit var splitViewModel: StatsSplitViewModel
    private lateinit var trendsViewModel: StatsTrendsViewModel

    @Before
    override fun setUp() {
        super.setUp()
        accountRepository = AccountRepository(accountDao)
        transactionRepository =
            TransactionRepository(
                ledgerDao,
                accountDao,
                investmentTradeDao,
                investmentDao,
                ledgerAnalyticsDao = ledgerAnalyticsDao
            )
        investmentRepository =
            InvestmentRepository(investmentDao, investmentTradeDao, ledgerDao, accountDao)

        healthViewModel = StatsHealthViewModel(
            accountRepository = accountRepository,
            transactionRepository = transactionRepository,
            investmentRepository = investmentRepository
        )
        splitViewModel = StatsSplitViewModel(transactionRepository = transactionRepository)
        trendsViewModel = StatsTrendsViewModel(transactionRepository = transactionRepository)
    }

    @After
    fun tearDownViewModel() {
        healthViewModel.viewModelScope.cancel()
        splitViewModel.viewModelScope.cancel()
        trendsViewModel.viewModelScope.cancel()
    }

    private fun monthMidTimestamp(monthOffset: Int, dayOfMonth: Int = 10): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.add(Calendar.MONTH, monthOffset)
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val today = Calendar.getInstance()
        val safeDay = if (monthOffset == 0) {
            minOf(dayOfMonth, today.get(Calendar.DAY_OF_MONTH)).coerceAtLeast(1)
        } else {
            minOf(dayOfMonth, maxDay)
        }
        cal.set(Calendar.DAY_OF_MONTH, safeDay)
        cal.set(Calendar.HOUR_OF_DAY, 12)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    private suspend fun seedBasicLedger(): Triple<Long, Long, Long> {
        val bankId = accountRepository.createAccount(
            name = "Main Bank",
            type = AccountType.ASSET,
            subType = AccountSubType.BANK
        )
        val equityId = accountRepository.createAccount(
            name = "Opening Capital",
            type = AccountType.EQUITY,
            subType = AccountSubType.CAPITAL
        )
        val salaryId = accountRepository.createAccount(
            name = "Salary",
            type = AccountType.INCOME,
            subType = AccountSubType.INCOME_CATEGORY
        )
        val diningId = accountRepository.createAccount(
            name = "Dining",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        )
        transactionRepository.setOrUpdateOpeningBalance(
            accountId = bankId,
            amount = 100_000.0,
            openingEquityAccountId = equityId,
            accountName = "Main Bank",
            accountType = AccountType.ASSET
        )
        // Last month: 80k income, 20k expense -> 75% savings rate
        transactionRepository.recordIncome(
            amount = 80_000.0,
            toAccountId = bankId,
            categoryAccountId = salaryId,
            description = "Salary M-1",
            timestamp = monthMidTimestamp(-1, 5)
        )
        transactionRepository.recordExpense(
            amount = 20_000.0,
            fromAccountId = bankId,
            categoryAccountId = diningId,
            description = "Dinner M-1",
            timestamp = monthMidTimestamp(-1, 10)
        )
        // Current month: 50k income, 12k expense
        transactionRepository.recordIncome(
            amount = 50_000.0,
            toAccountId = bankId,
            categoryAccountId = salaryId,
            description = "Salary M0",
            timestamp = monthMidTimestamp(0, 1)
        )
        transactionRepository.recordExpense(
            amount = 12_000.0,
            fromAccountId = bankId,
            categoryAccountId = diningId,
            description = "Bistro M0",
            timestamp = monthMidTimestamp(0, 1)
        )
        return Triple(bankId, salaryId, diningId)
    }

    @Test
    fun breakdownDomainState_defaultsToExpenses() = runTest {
        val domain = splitViewModel.breakdownDomainState.first()
        assertEquals(BreakdownDomain.EXPENSES, domain)
    }

    @Test
    fun selectedCategoryState_defaultsToNull() = runTest {
        val category = splitViewModel.selectedCategoryState.first()
        assertEquals(null, category)
    }

    @Test
    fun healthViewModel_computesDigestZeroLimitCreditCardAndTrajectorySwitch() = runTest {
        seedBasicLedger()
        accountRepository.createAccount(
            name = "Zero Limit Card",
            type = AccountType.LIABILITY,
            subType = AccountSubType.CREDIT_CARD
        )

        val state6M =
            healthViewModel.overviewUiState.first { !it.isLoading && it.digestIncome > 0.0 }
        assertEquals(80_000.0, state6M.digestIncome, 0.01)
        assertEquals(20_000.0, state6M.digestExpenses, 0.01)
        assertEquals(75.0, state6M.digestSavingsRate, 0.01)
        assertFalse(state6M.isMtdFallback)
        // Neutral credit score (10/15) when card exists with creditLimit = 0.0
        assertEquals(10, state6M.scoreBreakdown.creditPts)
        assertEquals(TrendsTimeframe.SIX_M, state6M.trajectoryTimeframe)

        healthViewModel.setTrajectoryTimeframe(TrendsTimeframe.TWELVE_M)
        val state12M = healthViewModel.overviewUiState.first {
            !it.isLoading && it.trajectoryTimeframe == TrendsTimeframe.TWELVE_M
        }
        assertEquals(12, state12M.netWorthTrajectory.monthLabels.size)

        // Unsupported CUSTOM timeframe should be ignored by health trajectory
        healthViewModel.setTrajectoryTimeframe(TrendsTimeframe.CUSTOM)
        assertEquals(
            TrendsTimeframe.TWELVE_M,
            healthViewModel.overviewUiState.value.trajectoryTimeframe
        )
    }

    @Test
    fun splitViewModel_switchesDomainsPresetsBaselineAndDrilldown() = runTest {
        val (_, _, diningId) = seedBasicLedger()

        val expState = splitViewModel.breakdownUiState.first {
            !it.isLoading && it.items.isNotEmpty()
        }
        assertEquals(12_000.0, expState.totalAmount, 0.01)
        assertEquals(50_000.0, expState.monthlyIncome, 0.01)

        // Select category -> drilldown populates and clear resets
        val diningItem = expState.items.first { it.categoryId == diningId }
        splitViewModel.selectCategory(diningItem)
        val drilldown = splitViewModel.categoryDrilldownTransactions.first { it.isNotEmpty() }
        assertEquals(1, drilldown.size)
        assertTrue(drilldown.first().journal.description.equals("Bistro M0", ignoreCase = true))

        // Re-selecting same category toggles off
        splitViewModel.selectCategory(diningItem)
        assertNull(splitViewModel.selectedCategoryState.value)

        // Switch domain to INCOME
        splitViewModel.setBreakdownDomain(BreakdownDomain.INCOME)
        val incState = splitViewModel.breakdownUiState.first {
            !it.isLoading && it.domain == BreakdownDomain.INCOME && it.items.isNotEmpty()
        }
        assertEquals(50_000.0, incState.totalAmount, 0.01)

        // Comparison baseline & period preset
        splitViewModel.setBreakdownDomain(BreakdownDomain.EXPENSES)
        splitViewModel.setSplitPeriodPreset(SplitPeriodPreset.QUARTER)
        splitViewModel.setSplitComparisonBaseline(ComparisonBaseline.LAST_YEAR)
        val qState = splitViewModel.breakdownUiState.first {
            !it.isLoading &&
                    it.domain == BreakdownDomain.EXPENSES &&
                    it.preset == SplitPeriodPreset.QUARTER &&
                    it.comparisonBaseline == ComparisonBaseline.LAST_YEAR
        }
        assertEquals("vs last year", qState.comparisonLabel)
    }

    @Test
    fun trendsViewModel_handlesTimeframesExpansionAndCustomComparison() = runTest {
        seedBasicLedger()

        val sixM = trendsViewModel.trendsUiState.first {
            !it.isLoading && it.hasData && it.timeframe == TrendsTimeframe.SIX_M
        }
        assertEquals(6, sixM.trendPoints.size)

        // Switch to 3M
        trendsViewModel.setTrendsTimeframe(TrendsTimeframe.THREE_M)
        val threeM = trendsViewModel.trendsUiState.first {
            !it.isLoading && it.timeframe == TrendsTimeframe.THREE_M && it.trendPoints.size == 3
        }

        // Expand last trend point (current month) and verify biggest purchase
        val currentPoint = threeM.trendPoints.last()
        trendsViewModel.toggleExpandTrendPoint(currentPoint)
        val expanded = trendsViewModel.expandedTrendDetail.first { it.key == currentPoint.monthKey }
        assertNotNull(expanded.biggestPurchase)
        assertEquals(12_000.0, expanded.biggestPurchase!!.amount, 0.01)

        // Toggle off same point
        trendsViewModel.toggleExpandTrendPoint(currentPoint)
        val collapsed = trendsViewModel.expandedTrendDetail.first { it.key.isNullOrEmpty() }
        assertTrue(collapsed.topCategories.isEmpty())

        // Custom Period A vs Period B comparison
        val startA = monthMidTimestamp(0, 1) - 86_400_000L
        val endA = monthMidTimestamp(0, 1) + 86_400_000L
        val startB = monthMidTimestamp(-1, 1)
        val endB = monthMidTimestamp(-1, 20)
        trendsViewModel.setTrendsCustomComparison(
            labelA = "Cur",
            startA = startA,
            endA = endA,
            labelB = "Prev",
            startB = startB,
            endB = endB
        )
        val compState = trendsViewModel.trendsUiState.first { it.customPeriodComparison != null }
        val comp = compState.customPeriodComparison!!
        assertEquals("Cur", comp.labelA)
        assertEquals("Prev", comp.labelB)
        assertEquals(50_000.0 - 80_000.0, comp.incomeDelta, 0.01)
        assertEquals(12_000.0 - 20_000.0, comp.expenseDelta, 0.01)

        trendsViewModel.clearTrendsCustomComparison()
        val cleared = trendsViewModel.trendsUiState.first { it.customPeriodComparison == null }
        assertNull(cleared.customPeriodComparison)
    }

    @Test
    fun healthViewModel_refundOnlyActivity_setsHasFinancialActivityTrue() = runTest {
        val bankId = accountRepository.createAccount(
            name = "Refund Bank",
            type = AccountType.ASSET,
            subType = AccountSubType.BANK
        )
        val shoppingId = accountRepository.createAccount(
            name = "Shopping",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        )
        // Only a refund (CREDIT expense, DEBIT bank) in last month -> net expense -500, bank +500
        ledgerDao.insertBalancedTransaction(
            com.fidluc.moneymanager.data.database.entity.JournalEntryEntity(
                timestamp = monthMidTimestamp(-1, 10),
                description = "Store Refund"
            ),
            listOf(
                com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 500.0,
                    entryType = com.fidluc.moneymanager.data.database.model.EntryType.DEBIT
                ),
                com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                    journalId = 0,
                    accountId = shoppingId,
                    amount = 500.0,
                    entryType = com.fidluc.moneymanager.data.database.model.EntryType.CREDIT
                )
            )
        )

        val state =
            healthViewModel.overviewUiState.first { !it.isLoading && it.digestExpenses < 0.0 }
        assertTrue(state.scoreBreakdown.hasFinancialActivity)
        assertEquals(-500.0, state.digestExpenses, 0.01)
    }

    @Test
    fun healthViewModel_mixedConfiguredAndZeroLimitCreditCards_scoresConfiguredCardsOnly() =
        runTest {
            val bankId = accountDao.insertAccount(
                AccountEntity(
                    name = "Salary Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val configuredCardId = accountDao.insertAccount(
                AccountEntity(
                    name = "HDFC Card",
                    type = AccountType.LIABILITY,
                    subType = AccountSubType.CREDIT_CARD,
                    creditLimit = 100_000.0
                )
            )
            accountDao.insertAccount(
                AccountEntity(
                    name = "Unconfigured Card",
                    type = AccountType.LIABILITY,
                    subType = AccountSubType.CREDIT_CARD,
                    creditLimit = 0.0
                )
            )
            val expenseId = accountDao.insertAccount(
                AccountEntity(
                    name = "Groceries",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )
            ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(
                    timestamp = monthMidTimestamp(-1, 10),
                    description = "Card Spend"
                ),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = expenseId,
                        amount = 20_000.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = configuredCardId,
                        amount = 20_000.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )
            ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(
                    timestamp = monthMidTimestamp(-1, 11),
                    description = "Bank Funding"
                ),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankId,
                        amount = 50_000.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = expenseId,
                        amount = 50_000.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )

            val state = healthViewModel.overviewUiState.first {
                !it.isLoading && it.creditCards.size == 2 && it.creditUtilizationPct > 0.0
            }
            assertEquals(20.0, state.creditUtilizationPct, 0.01)
            assertEquals(15, state.scoreBreakdown.creditPts)
        }
}
