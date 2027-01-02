package com.fidluc.moneymanager.feature.accounts

import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import com.fidluc.moneymanager.testutil.cancelViewModelsAndJoin
import com.fidluc.moneymanager.testutil.cancelViewModelsAndJoinSuspend

@OptIn(ExperimentalCoroutinesApi::class)
class AccountDetailViewModelTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var accountRepository: AccountRepository
    private lateinit var transactionRepository: TransactionRepository
    private lateinit var envelopeRepository: EnvelopeRepository
    private lateinit var viewModel: AccountDetailViewModel
    private var accountId: Long = 0L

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
        envelopeRepository = EnvelopeRepository(envelopeDao)

        runBlocking {
            accountId = accountRepository.createAccount(
                name = "HDFC Checking",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        }

        viewModel = AccountDetailViewModel(
            accountId = accountId,
            accountRepository = accountRepository,
            transactionRepository = transactionRepository,
            envelopeRepository = envelopeRepository
        )
    }

    @After
    fun tearDownViewModel() {
        cancelViewModelsAndJoin(viewModel)
    }

    @Test
    fun headerUiState_observesAccountDetailsCorrectly() = runTest {
        val state = viewModel.headerUiState.first { it.account != null }
        assertNotNull(state.account)
        assertEquals("HDFC Checking", state.account?.name)
        assertEquals(0.0, state.balance, 0.001)
    }

    @Test
    fun headerUiState_computesOpeningAndClosingCarryOverInMonthAndHidesInAllTime() = runTest {
        val foodId = accountRepository.createAccount(
            name = "Food",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        )
        val salaryId = accountRepository.createAccount(
            name = "Salary",
            type = AccountType.INCOME,
            subType = AccountSubType.INCOME_CATEGORY
        )

        val cal = java.util.Calendar.getInstance()
        cal.set(java.util.Calendar.DAY_OF_MONTH, 10)
        val currentMonthTs = cal.timeInMillis
        cal.add(java.util.Calendar.MONTH, -1)
        val prevMonthTs = cal.timeInMillis

        // Previous month: +10,000 income
        transactionRepository.recordIncome(
            amount = 10000.0,
            toAccountId = accountId,
            categoryAccountId = salaryId,
            description = "Last Month Salary",
            timestamp = prevMonthTs
        )
        // Current month: -2,500 expense
        transactionRepository.recordExpense(
            amount = 2500.0,
            fromAccountId = accountId,
            categoryAccountId = foodId,
            envelopeId = null,
            description = "Groceries",
            timestamp = currentMonthTs
        )

        viewModel.setViewMode(AccountDetailViewMode.MONTH)
        val monthState = viewModel.headerUiState.first {
            it.viewMode == AccountDetailViewMode.MONTH && it.openingBalance > 0.0
        }
        assertEquals(true, monthState.showCarryOver)
        assertEquals(10000.0, monthState.openingBalance, 0.01)
        assertEquals(7500.0, monthState.closingBalance, 0.01)

        viewModel.setViewMode(AccountDetailViewMode.ALL_TIME)
        val allTimeState = viewModel.headerUiState.first {
            it.viewMode == AccountDetailViewMode.ALL_TIME
        }
        assertEquals(false, allTimeState.showCarryOver)
    }

    @Test
    fun payablePersonAccount_defaultsToMonthAndShowsYouOweInShareText() = runTest {
        val payableId = accountRepository.createAccount(
            name = "Rahul",
            type = AccountType.LIABILITY,
            subType = AccountSubType.PAYABLE
        )
        val cashId = accountRepository.createAccount(
            name = "Cash",
            type = AccountType.ASSET,
            subType = AccountSubType.CASH
        )
        transactionRepository.recordTransfer(
            amount = 1500.0,
            fromAccountId = payableId,
            toAccountId = cashId,
            description = "Borrowed from Rahul"
        )

        val personVm = AccountDetailViewModel(
            accountId = payableId,
            accountRepository = accountRepository,
            transactionRepository = transactionRepository,
            envelopeRepository = envelopeRepository
        )
        try {
            val state = personVm.headerUiState.first {
                it.account != null && it.viewMode == AccountDetailViewMode.MONTH && it.balance > 0.0
            }
            assertEquals(true, state.isPersonAccount)
            assertEquals(AccountDetailViewMode.MONTH, state.viewMode)
            val shareText = personVm.buildShareableStatementText("₹")
            org.junit.Assert.assertTrue(
                "Expected 'You Owe' in share text for positive PAYABLE balance, got:\n$shareText",
                shareText.contains("You Owe: ₹1,500.00")
            )
        } finally {
            cancelViewModelsAndJoinSuspend(personVm)
        }
    }

    @Test
    fun payCreditCardBill_validatesAccountAndNonFiniteAmount() = runTest {
        viewModel.payCreditCardBill(fromBankAccountId = 0L, amount = 100.0, notes = "")
        assertEquals(
            "Please select a source bank or cash account.",
            viewModel.userMessage.first()
        )

        viewModel.payCreditCardBill(
            fromBankAccountId = accountId,
            amount = Double.POSITIVE_INFINITY,
            notes = ""
        )
        assertEquals(
            "Payment amount must be greater than zero.",
            viewModel.userMessage.first()
        )
    }

    @Test
    fun dayModeLabel_respectsSettingsDateFormatFlow() = runTest {
        val patternFlow = MutableStateFlow("yyyy-MM-dd")
        val formattedVm = AccountDetailViewModel(
            accountId = accountId,
            accountRepository = accountRepository,
            transactionRepository = transactionRepository,
            envelopeRepository = envelopeRepository,
            dateFormatPatternFlow = patternFlow
        )
        try {
            val state = formattedVm.headerUiState.first {
                it.selectedDateLabel.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))
            }
            assertEquals(AccountDetailViewMode.DAY, state.viewMode)
        } finally {
            cancelViewModelsAndJoinSuspend(formattedVm)
        }
    }
}
