package com.fidluc.moneymanager.feature.debts

import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.AssetRepository
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LoanDetailViewModelTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var accountRepo: AccountRepository
    private lateinit var debtLoanRepo: DebtLoanRepository
    private lateinit var assetRepo: AssetRepository
    private lateinit var viewModel: LoanDetailViewModel

    private var bankId: Long = 0L
    private var interestCatId: Long = 0L
    private var loanId: Long = 0L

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
        assetRepo =
            AssetRepository(assetDao, ledgerDao, accountDao, debtLoanDao, Dispatchers.Unconfined)

        runBlocking {
            bankId = accountRepo.createAccount("HDFC Bank", AccountType.ASSET, AccountSubType.BANK)
            interestCatId = accountRepo.createAccount(
                "Loan Interest",
                AccountType.EXPENSE,
                AccountSubType.EXPENSE_CATEGORY
            )
            loanId = debtLoanRepo.createLoanWithLedgerEntry(
                counterpartyName = "Car Loan",
                debtType = DebtType.BORROWED_FROM_OTHER,
                amount = 100_000.0,
                bankAccountId = bankId,
                interestRate = 9.0,
                tenureMonths = 24
            )
        }

        viewModel = LoanDetailViewModel(
            debtLoanId = loanId,
            debtLoanRepository = debtLoanRepo,
            accountRepository = accountRepo,
            assetRepository = assetRepo
        )
    }

    @After
    override fun tearDown() {
        viewModel.viewModelScope.cancel()
        super.tearDown()
    }

    @Test
    fun loanCoreState_loadsSummaryAndEligibleBanks() = runTest {
        val core = viewModel.loanCoreState.first { !it.isLoading }
        assertNotNull(core.summary)
        assertEquals("Car Loan", core.summary?.counterpartyName)
        assertEquals(0.0, core.totalPrincipalRepaid, 0.001)

        val banks = viewModel.eligibleBanks.first { it.isNotEmpty() }
        assertEquals(bankId, banks.first().id)
    }

    @Test
    fun recordLoanEmiRepayment_updatesAmortizationAndInterestPaid() = runTest {
        viewModel.loanCoreState.first { it.summary != null }

        viewModel.recordLoanEmiRepayment(
            principalAmount = 10_000.0,
            interestAmount = 750.0,
            interestExpenseAccountId = interestCatId,
            bankAccountId = bankId,
            notes = "EMI #1"
        )
        assertTrue(viewModel.userMessage.first().contains("recorded", ignoreCase = true))

        val updated = viewModel.loanCoreState.first { it.totalPrincipalRepaid > 0.0 }
        assertEquals(10_000.0, updated.totalPrincipalRepaid, 0.001)
        assertEquals(0.10f, updated.amortizationProgress, 0.001f)

        val repayment = viewModel.repaymentState.first { it.totalInterestPaid > 0.0 }
        assertEquals(750.0, repayment.totalInterestPaid, 0.001)
    }
}
