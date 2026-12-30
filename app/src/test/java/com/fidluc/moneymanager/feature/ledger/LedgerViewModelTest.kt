package com.fidluc.moneymanager.feature.ledger

import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.SourceType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.Calendar

@OptIn(ExperimentalCoroutinesApi::class)
class LedgerViewModelTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var accountRepository: AccountRepository
    private lateinit var transactionRepository: TransactionRepository
    private lateinit var viewModel: LedgerViewModel

    @Before
    override fun setUp() {
        super.setUp()
        accountRepository = AccountRepository(accountDao)
        transactionRepository = TransactionRepository(
            ledgerDao = ledgerDao,
            accountDao = accountDao,
            investmentTradeDao = investmentTradeDao,
            investmentDao = investmentDao,
            ledgerAnalyticsDao = ledgerAnalyticsDao
        )

        viewModel = LedgerViewModel(
            transactionRepository = transactionRepository,
            accountRepository = accountRepository
        )
    }

    @After
    fun tearDownViewModel() {
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun headerUiState_initialStateIsNotNull() = runTest {
        val state = viewModel.headerUiState.first()
        assertNotNull(state)
        assertEquals(LedgerViewMode.DAY, state.viewMode)
    }

    @Test
    fun setViewMode_updatesViewModeInHeaderState() = runTest {
        viewModel.setViewMode(LedgerViewMode.MONTH)
        val state = viewModel.headerUiState.first { it.viewMode == LedgerViewMode.MONTH }
        assertEquals(LedgerViewMode.MONTH, state.viewMode)
    }

    @Test
    fun transactionsUiState_initialStateIsNotNull() = runTest {
        val state = viewModel.transactionsUiState.first()
        assertNotNull(state)
    }

    @Test
    fun kpiAndDayGroups_matchDaoCashFlowParity_acrossMixedEntries() = runTest {
        val bank = accountDao.insertAccount(
            AccountEntity(name = "HDFC", type = AccountType.ASSET, subType = AccountSubType.BANK)
        )
        val savings = accountDao.insertAccount(
            AccountEntity(name = "Savings", type = AccountType.ASSET, subType = AccountSubType.BANK)
        )
        val salary = accountDao.insertAccount(
            AccountEntity(
                name = "Salary",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )
        )
        val food = accountDao.insertAccount(
            AccountEntity(
                name = "Food",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val travel = accountDao.insertAccount(
            AccountEntity(
                name = "Travel",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )

        val cal = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 15)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val day15Ts = cal.timeInMillis
        val day16Ts = day15Ts + 86_400_000L

        // Income: 1000.0 on day 15
        transactionRepository.recordIncome(
            amount = 1000.0,
            toAccountId = bank,
            categoryAccountId = salary,
            description = "Payday",
            timestamp = day15Ts
        )
        // Split expense: 200.0 Food + 50.0 Travel on day 15
        val splitJournalId = ledgerDao.insertJournalEntry(
            JournalEntryEntity(
                timestamp = day15Ts + 1000L,
                description = "Split Dinner",
                sourceType = SourceType.MANUAL
            )
        )
        ledgerDao.insertLedgerEntries(
            listOf(
                LedgerEntryEntity(
                    journalId = splitJournalId,
                    accountId = food,
                    amount = 200.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = splitJournalId,
                    accountId = travel,
                    amount = 50.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = splitJournalId,
                    accountId = bank,
                    amount = 250.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        // Transfer: 300.0 (excluded from income/expense)
        transactionRepository.recordTransfer(
            amount = 300.0,
            fromAccountId = bank,
            toAccountId = savings,
            description = "Internal move",
            timestamp = day15Ts + 2000L
        )
        // Refund / negative expense: CREDIT 40.0 on Food
        val refundJournalId = ledgerDao.insertJournalEntry(
            JournalEntryEntity(
                timestamp = day15Ts + 3000L,
                description = "Food refund",
                sourceType = SourceType.MANUAL
            )
        )
        ledgerDao.insertLedgerEntries(
            listOf(
                LedgerEntryEntity(
                    journalId = refundJournalId,
                    accountId = bank,
                    amount = 40.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = refundJournalId,
                    accountId = food,
                    amount = 40.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        // Voided expense: 999.0 (excluded)
        val voidedId = transactionRepository.recordExpense(
            amount = 999.0,
            fromAccountId = bank,
            categoryAccountId = food,
            description = "Voided coffee",
            timestamp = day15Ts + 4000L
        )
        transactionRepository.voidTransaction(voidedId, "Test void")

        // Day 16 expense: 120.0
        transactionRepository.recordExpense(
            amount = 120.0,
            fromAccountId = bank,
            categoryAccountId = travel,
            description = "Cab",
            timestamp = day16Ts
        )

        viewModel.onSelectDateMillis(day15Ts)
        viewModel.setViewMode(LedgerViewMode.MONTH)

        val monthTxState = viewModel.transactionsUiState.first {
            !it.isLoading && it.transactions.size >= 5
        }
        val monthKpi = viewModel.kpiUiState.first { it.monthTotalIncome > 0.0 }

        // Expected: Income = 1000.0, Expense = (200 + 50 - 40 + 120) = 330.0, Net = 670.0
        assertEquals(1000.0, monthKpi.monthTotalIncome, 0.001)
        assertEquals(330.0, monthKpi.monthTotalExpense, 0.001)
        assertEquals(670.0, monthKpi.monthNetFlow, 0.001)
        assertEquals(2, monthTxState.dayGroups.size)

        // Cross-check against DAO observeDailyCashFlowBetween
        val (start, end) = DateUtils.monthRangeBoundsMillis(cal)
        val daoRows = transactionRepository.observeDailyCashFlowBetween(start, end).first()
        assertEquals(daoRows.sumOf { it.incomeAmount }, monthKpi.monthTotalIncome, 0.001)
        assertEquals(daoRows.sumOf { it.expenseAmount }, monthKpi.monthTotalExpense, 0.001)

        // DAY mode on day 15: Income = 1000.0, Expense = 210.0, Net = 790.0
        viewModel.setViewMode(LedgerViewMode.DAY)
        val dayKpi = viewModel.kpiUiState.first { it.monthTotalExpense == 210.0 }
        assertEquals(1000.0, dayKpi.monthTotalIncome, 0.001)
        assertEquals(210.0, dayKpi.monthTotalExpense, 0.001)
        assertEquals(790.0, dayKpi.monthNetFlow, 0.001)

        // VOIDED filter shows only the voided entry and keeps KPI sums at 0.0
        viewModel.onTypeFilterSelect("VOIDED")
        val voidedTx = viewModel.transactionsUiState.first {
            !it.isLoading && it.transactions.size == 1 && it.transactions[0].journal.isVoided
        }
        val voidedKpi = viewModel.kpiUiState.first { it.monthTotalIncome == 0.0 }
        assertEquals(1, voidedTx.transactions.size)
        assertEquals(0.0, voidedKpi.monthTotalIncome, 0.001)
        assertEquals(0.0, voidedKpi.monthTotalExpense, 0.001)
        assertTrue(voidedTx.dayGroups.first().dayExpense == 0.0)
    }

    @Test
    fun typeFilter_updatesKpiAndListConsistently() = runTest {
        val bank = accountDao.insertAccount(
            AccountEntity(name = "Bank", type = AccountType.ASSET, subType = AccountSubType.BANK)
        )
        val salary = accountDao.insertAccount(
            AccountEntity(
                name = "Salary",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )
        )
        val food = accountDao.insertAccount(
            AccountEntity(
                name = "Food",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val now = System.currentTimeMillis()
        transactionRepository.recordIncome(
            amount = 500.0,
            toAccountId = bank,
            categoryAccountId = salary,
            description = "Bonus",
            timestamp = now
        )
        transactionRepository.recordExpense(
            amount = 150.0,
            fromAccountId = bank,
            categoryAccountId = food,
            description = "Lunch",
            timestamp = now
        )

        viewModel.onSelectDateMillis(now)
        viewModel.onTypeFilterSelect("EXPENSE")

        val txState = viewModel.transactionsUiState.first {
            !it.isLoading && it.transactions.size == 1
        }
        val kpi =
            viewModel.kpiUiState.first { it.monthTotalIncome == 0.0 && it.monthTotalExpense == 150.0 }
        assertEquals(1, txState.transactions.size)
        assertEquals(0.0, kpi.monthTotalIncome, 0.001)
        assertEquals(150.0, kpi.monthTotalExpense, 0.001)
        assertEquals(-150.0, kpi.monthNetFlow, 0.001)
    }

    @Test
    fun crossPeriodSearch_keepsPeriodKpisScopedToActivePeriod() = runTest {
        val bank = accountDao.insertAccount(
            AccountEntity(name = "Bank", type = AccountType.ASSET, subType = AccountSubType.BANK)
        )
        val food = accountDao.insertAccount(
            AccountEntity(
                name = "Housing",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val selectedCal = Calendar.getInstance().apply {
            set(2025, Calendar.MARCH, 15, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val sameMonthOtherDayCal = (selectedCal.clone() as Calendar).apply {
            set(Calendar.DAY_OF_MONTH, 16)
        }
        val prevMonthCal = (selectedCal.clone() as Calendar).apply {
            add(Calendar.MONTH, -1)
        }

        transactionRepository.recordExpense(
            amount = 100.0,
            fromAccountId = bank,
            categoryAccountId = food,
            description = "Rent Day15",
            timestamp = selectedCal.timeInMillis
        )
        transactionRepository.recordExpense(
            amount = 200.0,
            fromAccountId = bank,
            categoryAccountId = food,
            description = "Rent Day16",
            timestamp = sameMonthOtherDayCal.timeInMillis
        )
        transactionRepository.recordExpense(
            amount = 500.0,
            fromAccountId = bank,
            categoryAccountId = food,
            description = "Rent PrevMonth",
            timestamp = prevMonthCal.timeInMillis
        )

        viewModel.onSelectDateMillis(selectedCal.timeInMillis)
        viewModel.setViewMode(LedgerViewMode.MONTH)
        viewModel.onSearchQueryChange("Rent")

        val monthTx = viewModel.transactionsUiState.first {
            !it.isLoading && it.transactions.size == 3
        }
        val monthKpi = viewModel.kpiUiState.first { it.monthTotalExpense == 300.0 }
        assertEquals(3, monthTx.transactions.size)
        assertEquals(0.0, monthKpi.monthTotalIncome, 0.001)
        assertEquals(300.0, monthKpi.monthTotalExpense, 0.001)
        assertEquals(-300.0, monthKpi.monthNetFlow, 0.001)

        viewModel.setViewMode(LedgerViewMode.DAY)
        val dayKpi = viewModel.kpiUiState.first { it.monthTotalExpense == 100.0 }
        assertEquals(0.0, dayKpi.monthTotalIncome, 0.001)
        assertEquals(100.0, dayKpi.monthTotalExpense, 0.001)
        assertEquals(-100.0, dayKpi.monthNetFlow, 0.001)
    }
}
