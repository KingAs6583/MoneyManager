package com.fidluc.moneymanager.feature.ledger

import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.RecurrenceFrequency
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.RecurringTransactionRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import com.fidluc.moneymanager.testutil.cancelViewModelsAndJoin
import com.fidluc.moneymanager.testutil.cancelViewModelsAndJoinSuspend

@OptIn(ExperimentalCoroutinesApi::class)
class CreateRecurringTransactionViewModelTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var recurringRepo: RecurringTransactionRepository
    private lateinit var accountRepo: AccountRepository
    private lateinit var envelopeRepo: EnvelopeRepository
    private lateinit var viewModel: CreateRecurringTransactionViewModel

    private var bankId: Long = 0L
    private var expenseId: Long = 0L

    @Before
    override fun setUp() {
        super.setUp()
        recurringRepo =
            RecurringTransactionRepository(recurringTransactionDao, Dispatchers.Unconfined)
        accountRepo = AccountRepository(accountDao, Dispatchers.Unconfined)
        envelopeRepo = EnvelopeRepository(envelopeDao, Dispatchers.Unconfined)

        runBlocking {
            bankId = accountRepo.createAccount("HDFC Bank", AccountType.ASSET, AccountSubType.BANK)
            expenseId = accountRepo.createAccount(
                "Rent",
                AccountType.EXPENSE,
                AccountSubType.EXPENSE_CATEGORY
            )
        }

        viewModel = CreateRecurringTransactionViewModel(
            recurringRepo = recurringRepo,
            accountRepo = accountRepo,
            envelopeRepo = envelopeRepo
        )
    }

    @After
    override fun tearDown() {
        cancelViewModelsAndJoin(viewModel)
        super.tearDown()
    }

    @Test
    fun saveRecurringRule_rejectsInvalidInputsWithErrors() = runTest {
        viewModel.saveRecurringRule(
            "",
            1000.0,
            bankId,
            expenseId,
            null,
            RecurrenceFrequency.MONTHLY,
            false
        )
        assertTrue(viewModel.errorMessage.first().contains("blank", ignoreCase = true))

        viewModel.saveRecurringRule(
            "Rent",
            0.0,
            bankId,
            expenseId,
            null,
            RecurrenceFrequency.MONTHLY,
            false
        )
        assertTrue(viewModel.errorMessage.first().contains("greater than zero", ignoreCase = true))

        viewModel.saveRecurringRule(
            "Transfer",
            500.0,
            bankId,
            bankId,
            null,
            RecurrenceFrequency.MONTHLY,
            false
        )
        assertTrue(viewModel.errorMessage.first().contains("different", ignoreCase = true))
    }

    @Test
    fun saveRecurringRule_createsRuleAndMarksSaved() = runTest {
        viewModel.saveRecurringRule(
            title = "  house rent  ",
            amount = 18_000.0,
            fromAccountId = bankId,
            toAccountId = expenseId,
            envelopeId = null,
            frequency = RecurrenceFrequency.MONTHLY,
            autoPost = true,
            nextDueDate = 10_000L
        )

        val state = viewModel.uiState.first { it.isSaved }
        assertTrue(state.isSaved)

        val all = recurringRepo.observeAllRecurring().first()
        assertEquals(1, all.size)
        assertEquals("House Rent", all.first().title)
        assertEquals(18_000.0, all.first().amount, 0.001)
        assertTrue(all.first().autoPost)
    }

    @Test
    fun editExistingRule_loadsAndUpdatesRule() = runTest {
        val id = recurringRepo.createRecurring(
            com.fidluc.moneymanager.data.database.entity.RecurringTransactionEntity(
                title = "Internet",
                amount = 799.0,
                fromAccountId = bankId,
                toAccountId = expenseId,
                frequency = RecurrenceFrequency.MONTHLY,
                nextDueDate = 5_000L
            )
        )

        val editVm = CreateRecurringTransactionViewModel(
            recurringRepo = recurringRepo,
            accountRepo = accountRepo,
            envelopeRepo = envelopeRepo,
            initialRuleId = id
        )
        try {
            val loaded = editVm.uiState.first { it.existingRule != null }
            assertEquals("Internet", loaded.existingRule?.title)

            editVm.saveRecurringRule(
                title = "Fiber Internet",
                amount = 999.0,
                fromAccountId = bankId,
                toAccountId = expenseId,
                envelopeId = null,
                frequency = RecurrenceFrequency.MONTHLY,
                autoPost = false,
                nextDueDate = 9_000L
            )
            editVm.uiState.first { it.isSaved }

            val updated = recurringRepo.getRecurringById(id)!!
            assertEquals("Fiber Internet", updated.title)
            assertEquals(999.0, updated.amount, 0.001)
        } finally {
            cancelViewModelsAndJoinSuspend(editVm)
        }
    }

    @Test
    fun editExistingRule_retainsSettledLinkedLoanIdentity() = runTest {
        val debtLoanRepo = com.fidluc.moneymanager.data.repository.DebtLoanRepository(
            debtLoanDao = debtLoanDao,
            accountDao = accountDao,
            ledgerDao = ledgerDao
        )
        val loanAccountId = accountRepo.createAccount(
            name = "Loan: Old Car",
            type = AccountType.LIABILITY,
            subType = AccountSubType.LOAN
        )
        val settledLoanId = debtLoanDao.insertDebtLoan(
            com.fidluc.moneymanager.data.database.entity.DebtLoanEntity(
                accountId = loanAccountId,
                counterpartyName = "Old Car Loan",
                debtType = com.fidluc.moneymanager.data.database.model.DebtType.FORMAL_LOAN,
                principalAmount = 100_000.0,
                startDate = 5_000L,
                status = com.fidluc.moneymanager.data.database.model.DebtStatus.SETTLED
            )
        )
        val ruleId = recurringRepo.createRecurring(
            com.fidluc.moneymanager.data.database.entity.RecurringTransactionEntity(
                title = "Old Car EMI",
                amount = 10_000.0,
                fromAccountId = bankId,
                toAccountId = loanAccountId,
                debtLoanId = settledLoanId,
                frequency = RecurrenceFrequency.MONTHLY,
                nextDueDate = 5_000L,
                autoPost = true
            )
        )

        val editVm = CreateRecurringTransactionViewModel(
            recurringRepo = recurringRepo,
            accountRepo = accountRepo,
            envelopeRepo = envelopeRepo,
            initialRuleId = ruleId,
            debtLoanRepo = debtLoanRepo
        )
        try {
            val loaded = editVm.uiState.first { it.existingLinkedLoan != null }
            assertEquals(settledLoanId, loaded.existingLinkedLoan?.id)
            assertTrue(loaded.formalLoans.none { it.id == settledLoanId })
        } finally {
            cancelViewModelsAndJoinSuspend(editVm)
        }
    }
}
