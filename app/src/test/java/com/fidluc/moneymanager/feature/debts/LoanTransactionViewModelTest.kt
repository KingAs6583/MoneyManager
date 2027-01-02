package com.fidluc.moneymanager.feature.debts

import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import com.fidluc.moneymanager.testutil.cancelViewModelsAndJoinSuspend

@OptIn(ExperimentalCoroutinesApi::class)
class LoanTransactionViewModelTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var accountRepo: AccountRepository
    private lateinit var debtLoanRepo: DebtLoanRepository
    private var bankId: Long = 0L
    private var interestCatId: Long = 0L
    private var foreclosureCatId: Long = 0L
    private var loanId: Long = 0L
    private var loanAccountId: Long = 0L

    @Before
    override fun setUp() {
        super.setUp()
        accountRepo = AccountRepository(accountDao, Dispatchers.Unconfined)
        debtLoanRepo = DebtLoanRepository(
            debtLoanDao = debtLoanDao,
            accountDao = accountDao,
            ledgerDao = ledgerDao,
            ioDispatcher = Dispatchers.Unconfined,
            database = db
        )

        runBlocking {
            bankId = accountRepo.createAccount("HDFC Bank", AccountType.ASSET, AccountSubType.BANK)
            interestCatId = accountRepo.createAccount(
                "Interest Expense",
                AccountType.EXPENSE,
                AccountSubType.EXPENSE_CATEGORY
            )
            foreclosureCatId = accountRepo.createAccount(
                "Custom Prepayment Penalty",
                AccountType.EXPENSE,
                AccountSubType.EXPENSE_CATEGORY
            )
            loanId = debtLoanRepo.createLoanWithLedgerEntry(
                counterpartyName = "Apex Bank",
                debtType = DebtType.FORMAL_LOAN,
                amount = 100_000.0,
                bankAccountId = bankId,
                interestRate = 10.0,
                tenureMonths = 24
            )
            loanAccountId = debtLoanRepo.getDebtLoanById(loanId)!!.accountId
        }
    }

    @Test
    fun editPrefill_preservesForeclosureExpenseAccountIdAndTab() = runTest {
        val journalId = debtLoanRepo.recordLoanEmiRepayment(
            debtId = loanId,
            loanAccountId = loanAccountId,
            principalAmount = 50_000.0,
            interestAmount = 1_000.0,
            interestExpenseAccountId = interestCatId,
            bankAccountId = bankId,
            notes = "Partial prepay",
            foreclosureCharges = 500.0,
            foreclosureExpenseAccountId = foreclosureCatId
        )

        val vm = LoanTransactionViewModel(
            initialLoanId = loanId,
            editJournalId = journalId,
            initialTab = 0,
            debtLoanRepository = debtLoanRepo,
            accountRepository = accountRepo
        )
        try {
            val form = vm.formState.first { it.isEditDataReady }
            assertTrue(form.isEditDataReady)

            val prefill = vm.editPrefill.first { it != null }
            assertNotNull(prefill)
            assertEquals(50_000.0, prefill!!.principal!!, 0.001)
            assertEquals(1_000.0, prefill.interest!!, 0.001)
            assertEquals(500.0, prefill.foreclosureCharges!!, 0.001)
            assertEquals(bankId, prefill.bankAccountId)
            assertEquals(interestCatId, prefill.interestExpenseAccountId)
            assertEquals(foreclosureCatId, prefill.foreclosureExpenseAccountId)
            assertEquals(1, prefill.tab)
            assertFalse(prefill.isEditingTopUp)
        } finally {
            cancelViewModelsAndJoinSuspend(vm)
        }
    }

    @Test
    fun editPrefill_topUpLocksToTopUpTab() = runTest {
        val topUpJournalId = debtLoanRepo.recordLoanTopUp(
            debtId = loanId,
            amount = 20_000.0,
            bankAccountId = bankId,
            notes = "Top up disbursal"
        )

        val vm = LoanTransactionViewModel(
            initialLoanId = loanId,
            editJournalId = topUpJournalId,
            initialTab = 0,
            debtLoanRepository = debtLoanRepo,
            accountRepository = accountRepo
        )
        try {
            val prefill = vm.editPrefill.first { it != null }
            assertNotNull(prefill)
            assertTrue(prefill!!.isEditingTopUp)
            assertEquals(2, prefill.tab)
            assertEquals(20_000.0, prefill.principal!!, 0.001)
        } finally {
            cancelViewModelsAndJoinSuspend(vm)
        }
    }

    @Test
    fun missingEditJournalId_emitsErrorMessageAndKeepsEditNotReady() = runTest {
        val vm = LoanTransactionViewModel(
            initialLoanId = loanId,
            editJournalId = 999_999L,
            initialTab = 0,
            debtLoanRepository = debtLoanRepo,
            accountRepository = accountRepo
        )
        try {
            val message = vm.userMessage.first()
            assertTrue(message.contains("Could not load", ignoreCase = true))
            val state = vm.formState.first { it.activeLoans.isNotEmpty() || !it.isEditDataReady }
            assertFalse(state.isEditDataReady)
        } finally {
            cancelViewModelsAndJoinSuspend(vm)
        }
    }
}
