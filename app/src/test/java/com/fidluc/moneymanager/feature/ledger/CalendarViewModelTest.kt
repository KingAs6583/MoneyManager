package com.fidluc.moneymanager.feature.ledger

import android.content.Context
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import com.fidluc.moneymanager.data.repository.RecurringTransactionRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CalendarViewModelTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var appSettingsDataStore: AppSettingsDataStore
    private lateinit var transactionRepository: TransactionRepository
    private lateinit var accountRepository: AccountRepository
    private lateinit var recurringTransactionRepository: RecurringTransactionRepository
    private lateinit var debtLoanRepository: DebtLoanRepository
    private lateinit var viewModel: CalendarViewModel

    @Before
    override fun setUp() {
        super.setUp()
        val context = ApplicationProvider.getApplicationContext<Context>()
        appSettingsDataStore = AppSettingsDataStore(context)
        transactionRepository =
            TransactionRepository(
                ledgerDao,
                accountDao,
                investmentTradeDao,
                investmentDao,
                ledgerAnalyticsDao = ledgerAnalyticsDao
            )
        accountRepository = AccountRepository(accountDao)
        recurringTransactionRepository = RecurringTransactionRepository(recurringTransactionDao)
        debtLoanRepository = DebtLoanRepository(debtLoanDao, accountDao, ledgerDao)

        viewModel = CalendarViewModel(
            initialYearMonthMillis = System.currentTimeMillis(),
            transactionRepository = transactionRepository,
            accountRepository = accountRepository,
            recurringTransactionRepository = recurringTransactionRepository,
            debtLoanRepository = debtLoanRepository,
            appSettingsDataStore = appSettingsDataStore
        )
    }

    @After
    fun tearDownViewModel() {
        runBlocking {
            viewModel.viewModelScope.coroutineContext[Job]?.cancelAndJoin()
        }
    }

    @Test
    fun headerUiState_initialStateIsNotNull() = runTest {
        val state = viewModel.headerUiState.first()
        assertNotNull(state)
        assertNotNull(state.monthLabel)
    }

    @Test
    fun toggleTransactions_updatesHeaderUiState() = runTest {
        viewModel.toggleTransactions()
        val state = viewModel.headerUiState.first { !it.showTransactions }
        assertEquals(false, state.showTransactions)
    }

    @Test
    fun toggleShowAll_enablesRecurringAndDueDatesAndProjectsGrid() = runTest {
        val bankId = accountRepository.createAccount(
            name = "Bank",
            type = com.fidluc.moneymanager.data.database.model.AccountType.ASSET,
            subType = com.fidluc.moneymanager.data.database.model.AccountSubType.BANK
        )
        val expenseId = accountRepository.createAccount(
            name = "Rent",
            type = com.fidluc.moneymanager.data.database.model.AccountType.EXPENSE,
            subType = com.fidluc.moneymanager.data.database.model.AccountSubType.EXPENSE_CATEGORY
        )
        val now = System.currentTimeMillis()
        recurringTransactionRepository.createRecurring(
            com.fidluc.moneymanager.data.database.entity.RecurringTransactionEntity(
                title = "Monthly Rent",
                amount = 15000.0,
                fromAccountId = bankId,
                toAccountId = expenseId,
                frequency = com.fidluc.moneymanager.data.database.model.RecurrenceFrequency.MONTHLY,
                nextDueDate = now
            )
        )

        viewModel.toggleShowAll()
        val header = viewModel.headerUiState.first { it.isAllEnabled }
        assertEquals(true, header.showRecurring)
        assertEquals(true, header.showDueDates)

        val grid = viewModel.gridUiState.first { g -> g.cells.any { it.recurringCount > 0 } }
        assertEquals(42, grid.cells.size)

        val matchingCell = grid.cells.first { it.recurringCount > 0 }
        viewModel.selectDay(matchingCell.dayStartMillis, matchingCell.dateKey)
        val sheet = viewModel.daySheetUiState.first { it != null && it.recurringItems.isNotEmpty() }
        assertNotNull(sheet)
        assertEquals("Monthly Rent", sheet!!.recurringItems.first().title)

        viewModel.dismissDaySheet()
        val dismissed = viewModel.daySheetUiState.first { it == null }
        assertEquals(null, dismissed)
    }

    @Test
    fun onClockOrTimezoneChanged_preservesMonthAndRebuildsBoundsAndLabelForNewTimezone() = runTest {
        val originalTz = java.util.TimeZone.getDefault()
        try {
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Asia/Kolkata"))
            val dec2026Cal = java.util.Calendar.getInstance().apply {
                set(2026, java.util.Calendar.DECEMBER, 15, 12, 0, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }
            val tzViewModel = CalendarViewModel(
                initialYearMonthMillis = dec2026Cal.timeInMillis,
                transactionRepository = transactionRepository,
                accountRepository = accountRepository,
                recurringTransactionRepository = recurringTransactionRepository,
                debtLoanRepository = debtLoanRepository,
                appSettingsDataStore = appSettingsDataStore
            )
            try {
                val initialHeader = tzViewModel.headerUiState.first { it.monthLabel.isNotEmpty() }
                assertEquals("December 2026", initialHeader.monthLabel)

                java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("America/Los_Angeles"))
                tzViewModel.onClockOrTimezoneChanged()

                val updatedHeader = tzViewModel.headerUiState.first {
                    it.monthMillis != initialHeader.monthMillis
                }
                assertEquals("December 2026", updatedHeader.monthLabel)

                val checkCal = java.util.Calendar.getInstance().apply {
                    timeInMillis = updatedHeader.monthMillis
                }
                assertEquals(2026, checkCal.get(java.util.Calendar.YEAR))
                assertEquals(java.util.Calendar.DECEMBER, checkCal.get(java.util.Calendar.MONTH))
                assertEquals(1, checkCal.get(java.util.Calendar.DAY_OF_MONTH))
                assertEquals(0, checkCal.get(java.util.Calendar.HOUR_OF_DAY))
                assertEquals(0, checkCal.get(java.util.Calendar.MINUTE))
            } finally {
                runBlocking {
                    tzViewModel.viewModelScope.coroutineContext[Job]?.cancelAndJoin()
                }
            }
        } finally {
            java.util.TimeZone.setDefault(originalTz)
        }
    }
}
