package com.fidluc.moneymanager.feature.debts

import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import com.fidluc.moneymanager.testutil.cancelViewModelsAndJoinSuspend

@OptIn(ExperimentalCoroutinesApi::class)
class PersonDebtDetailViewModelTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var debtLoanRepository: DebtLoanRepository
    private lateinit var accountRepository: AccountRepository
    private lateinit var transactionRepository: TransactionRepository

    @Before
    override fun setUp() {
        super.setUp()
        debtLoanRepository =
            DebtLoanRepository(debtLoanDao, accountDao, ledgerDao, ioDispatcher = testDispatcher)
        accountRepository = AccountRepository(accountDao, ioDispatcher = testDispatcher)
        transactionRepository = TransactionRepository(
            ledgerDao = ledgerDao,
            accountDao = accountDao,
            investmentTradeDao = investmentTradeDao,
            investmentDao = investmentDao,
            ioDispatcher = testDispatcher,
            ledgerAnalyticsDao = ledgerAnalyticsDao,
            database = db
        )
    }

    @Test
    fun receivableUiState_mapsRepaymentToInflowAndLendingToOutflow() = runTest(testDispatcher) {
        val bankId = accountRepository.createAccount(
            name = "HDFC Bank",
            type = AccountType.ASSET,
            subType = AccountSubType.BANK
        )
        val rahulId = accountRepository.createAccount(
            name = "Lent: Rahul",
            type = AccountType.ASSET,
            subType = AccountSubType.RECEIVABLE
        )

        // Lend 500 from Bank -> Rahul (Debit Receivable, Credit Bank)
        transactionRepository.recordTransfer(
            amount = 500.0,
            fromAccountId = bankId,
            toAccountId = rahulId,
            description = "Lent to Rahul"
        )
        // Rahul repays 150 into Bank (Debit Bank, Credit Receivable)
        transactionRepository.recordTransfer(
            amount = 150.0,
            fromAccountId = rahulId,
            toAccountId = bankId,
            description = "Repayment from Rahul"
        )

        val vm = PersonDebtDetailViewModel(
            debtLoanId = null,
            accountId = rahulId,
            debtLoanRepository = debtLoanRepository,
            accountRepository = accountRepository,
            transactionRepository = transactionRepository
        )
        try {
            val state = vm.detailState.first { it.transactions.size == 2 }
            assertEquals(150.0, state.periodInflow, 0.001)
            assertEquals(500.0, state.periodOutflow, 0.001)
        } finally {
            cancelViewModelsAndJoinSuspend(vm)
        }
    }

    @Test
    fun receivableUiState_excludesInternalReinstatementDebitFromOutflow() =
        runTest(testDispatcher) {
            val bankId = accountRepository.createAccount(
                name = "HDFC Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
            val rahulId = accountRepository.createAccount(
                name = "Lent: Rahul",
                type = AccountType.ASSET,
                subType = AccountSubType.RECEIVABLE
            )
            val recoveryIncomeId = accountRepository.createAccount(
                name = "Bad Debt Recovery",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )

            // External lending of 500
            transactionRepository.recordTransfer(
                amount = 500.0,
                fromAccountId = bankId,
                toAccountId = rahulId,
                description = "Lent to Rahul"
            )
            // Bad debt recovery journal: reinstate receivable against Bad Debt Recovery income, then settle via Bank.
            val now = System.currentTimeMillis()
            ledgerDao.insertBalancedTransaction(
                journal = com.fidluc.moneymanager.data.database.entity.JournalEntryEntity(
                    timestamp = now,
                    description = "Bad Debt Recovery: Rahul"
                ),
                legs = listOf(
                    com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                        journalId = 0L,
                        accountId = rahulId,
                        amount = 200.0,
                        entryType = com.fidluc.moneymanager.data.database.model.EntryType.DEBIT
                    ),
                    com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                        journalId = 0L,
                        accountId = recoveryIncomeId,
                        amount = 200.0,
                        entryType = com.fidluc.moneymanager.data.database.model.EntryType.CREDIT
                    ),
                    com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                        journalId = 0L,
                        accountId = bankId,
                        amount = 200.0,
                        entryType = com.fidluc.moneymanager.data.database.model.EntryType.DEBIT
                    ),
                    com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                        journalId = 0L,
                        accountId = rahulId,
                        amount = 200.0,
                        entryType = com.fidluc.moneymanager.data.database.model.EntryType.CREDIT
                    )
                )
            )

            val vm = PersonDebtDetailViewModel(
                debtLoanId = null,
                accountId = rahulId,
                debtLoanRepository = debtLoanRepository,
                accountRepository = accountRepository,
                transactionRepository = transactionRepository
            )
            try {
                val state = vm.detailState.first { it.transactions.size == 2 }
                assertEquals(500.0, state.periodOutflow, 0.001)
                assertEquals(200.0, state.periodInflow, 0.001)
            } finally {
                cancelViewModelsAndJoinSuspend(vm)
            }
        }

    @Test
    fun missingDebtLoanId_emitsUserMessage() = runTest(testDispatcher) {
        val vm = PersonDebtDetailViewModel(
            debtLoanId = 999_999L,
            accountId = null,
            debtLoanRepository = debtLoanRepository,
            accountRepository = accountRepository,
            transactionRepository = transactionRepository
        )
        try {
            val msg = vm.userMessage.first()
            assertTrue(msg.contains("Could not find", ignoreCase = true))
        } finally {
            cancelViewModelsAndJoinSuspend(vm)
        }
    }
}
