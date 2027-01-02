package com.fidluc.moneymanager.feature.templates

import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.TransactionBookmarkRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import com.fidluc.moneymanager.testutil.cancelViewModelsAndJoin
import com.fidluc.moneymanager.testutil.cancelViewModelsAndJoinSuspend

@OptIn(ExperimentalCoroutinesApi::class)
class CreateTemplateViewModelTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var bookmarkRepo: TransactionBookmarkRepository
    private lateinit var accountRepo: AccountRepository
    private lateinit var envelopeRepo: EnvelopeRepository
    private lateinit var viewModel: CreateTemplateViewModel

    private var bankId: Long = 0L
    private var coffeeId: Long = 0L
    private var taxId: Long = 0L

    @Before
    override fun setUp() {
        super.setUp()
        bookmarkRepo = TransactionBookmarkRepository(
            bookmarkDao = transactionBookmarkDao,
            ledgerDao = ledgerDao,
            ioDispatcher = Dispatchers.Unconfined
        )
        accountRepo = AccountRepository(accountDao, Dispatchers.Unconfined)
        envelopeRepo = EnvelopeRepository(envelopeDao, Dispatchers.Unconfined)

        runBlocking {
            bankId = accountRepo.createAccount("HDFC Bank", AccountType.ASSET, AccountSubType.BANK)
            coffeeId = accountRepo.createAccount(
                "Coffee",
                AccountType.EXPENSE,
                AccountSubType.EXPENSE_CATEGORY
            )
            taxId = accountRepo.createAccount(
                "GST Paid",
                AccountType.EXPENSE,
                AccountSubType.EXPENSE_CATEGORY
            )
        }

        viewModel = CreateTemplateViewModel(
            templateId = null,
            prefillJournalId = null,
            bookmarkRepository = bookmarkRepo,
            accountRepository = accountRepo,
            envelopeRepository = envelopeRepo,
            ledgerDao = ledgerDao
        )
    }

    @After
    override fun tearDown() {
        cancelViewModelsAndJoin(viewModel)
        super.tearDown()
    }

    @Test
    fun onSaveTemplate_validatesRequiredFieldsAndTaxAccount() = runTest {
        viewModel.uiState.first { it.accounts.isNotEmpty() }

        viewModel.onSaveTemplate()
        assertTrue(viewModel.errorMessage.first().contains("Title", ignoreCase = true))

        viewModel.onTitleChange("Morning Latte")
        viewModel.onSaveTemplate()
        assertTrue(viewModel.errorMessage.first().contains("accounts", ignoreCase = true))

        viewModel.onFromAccountChange(bankId)
        viewModel.onToAccountChange(coffeeId)
        viewModel.onToggleTax(true)
        viewModel.onTaxRateChange("18.0")
        viewModel.onSaveTemplate()
        assertTrue(viewModel.errorMessage.first().contains("Tax Account", ignoreCase = true))
    }

    @Test
    fun onSaveTemplate_persistsTemplateWithTaxAndMarksSaved() = runTest {
        viewModel.uiState.first { it.accounts.isNotEmpty() }
        viewModel.onTitleChange("Client Lunch")
        viewModel.onAmountChange("1200")
        viewModel.onFromAccountChange(bankId)
        viewModel.onToAccountChange(coffeeId)
        viewModel.onToggleTax(true)
        viewModel.onTaxRateChange("18.0")
        viewModel.onTaxAccountChange(taxId)
        viewModel.onNotesChange(" Team sync ")

        viewModel.onSaveTemplate()
        val state = viewModel.uiState.first { it.isSaved }
        assertTrue(state.isSaved)

        val saved = bookmarkRepo.observeAllBookmarks().first().single()
        assertEquals("Client Lunch", saved.title)
        assertEquals(1200.0, saved.amount, 0.001)
        assertTrue(saved.hasTax)
        assertEquals(18.0, saved.taxRate, 0.001)
        assertEquals(taxId, saved.taxAccountId)
        assertEquals("Team sync", saved.notes)
    }

    @Test
    fun onTransactionTypeChange_clearsIncompatibleAccounts() = runTest {
        viewModel.uiState.first { it.accounts.isNotEmpty() }
        viewModel.onFromAccountChange(bankId)
        viewModel.onToAccountChange(coffeeId)

        viewModel.onTransactionTypeChange("INCOME")
        val state = viewModel.uiState.value
        assertNull(state.fromAccountId)
        assertNull(state.toAccountId)
    }

    @Test
    fun onToAccountChange_awayFromLinkedLoan_clearsDebtLoanId() = runTest {
        val debtLoanRepo = com.fidluc.moneymanager.data.repository.DebtLoanRepository(
            debtLoanDao = debtLoanDao,
            accountDao = accountDao,
            ledgerDao = ledgerDao,
            ioDispatcher = Dispatchers.Unconfined
        )
        val loanId = debtLoanRepo.createLoanWithLedgerEntry(
            counterpartyName = "Axis Home Loan",
            debtType = com.fidluc.moneymanager.data.database.model.DebtType.FORMAL_LOAN,
            amount = 500_000.0,
            bankAccountId = bankId
        )
        val loanAccountId = debtLoanRepo.getDebtLoanById(loanId)!!.accountId

        val loanVm = CreateTemplateViewModel(
            templateId = null,
            prefillJournalId = null,
            bookmarkRepository = bookmarkRepo,
            accountRepository = accountRepo,
            envelopeRepository = envelopeRepo,
            ledgerDao = ledgerDao,
            debtLoanRepository = debtLoanRepo
        )
        try {
            val loan = loanVm.uiState.first { it.formalLoans.any { item -> item.id == loanId } }
                .formalLoans.first { it.id == loanId }
            loanVm.onTransactionTypeChange("TRANSFER")
            loanVm.onDebtLoanChange(loan)
            assertEquals(loanId, loanVm.uiState.value.debtLoanId)
            assertEquals(loanAccountId, loanVm.uiState.value.toAccountId)

            loanVm.onToAccountChange(coffeeId)
            assertNull(loanVm.uiState.value.debtLoanId)
            assertEquals(coffeeId, loanVm.uiState.value.toAccountId)
        } finally {
            cancelViewModelsAndJoinSuspend(loanVm)
        }
    }
}
