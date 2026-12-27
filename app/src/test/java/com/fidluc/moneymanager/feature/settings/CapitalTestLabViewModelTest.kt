package com.fidluc.moneymanager.feature.settings

import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.AssetRepository
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.InvestmentRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import com.fidluc.moneymanager.feature.qalab.CapitalTestLabViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CapitalTestLabViewModelTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var accountRepository: AccountRepository
    private lateinit var transactionRepository: TransactionRepository
    private lateinit var assetRepository: AssetRepository
    private lateinit var debtLoanRepository: DebtLoanRepository
    private lateinit var investmentRepository: InvestmentRepository
    private lateinit var envelopeRepository: EnvelopeRepository
    private lateinit var viewModel: CapitalTestLabViewModel

    @Before
    override fun setUp() {
        super.setUp()
        accountRepository = AccountRepository(accountDao)
        transactionRepository =
            TransactionRepository(ledgerDao, accountDao, investmentTradeDao, investmentDao)
        assetRepository = AssetRepository(assetDao, ledgerDao, accountDao, debtLoanDao)
        debtLoanRepository = DebtLoanRepository(debtLoanDao, accountDao, ledgerDao)
        investmentRepository =
            InvestmentRepository(investmentDao, investmentTradeDao, ledgerDao, accountDao)
        envelopeRepository = EnvelopeRepository(envelopeDao)

        viewModel = CapitalTestLabViewModel(
            accountRepository = accountRepository,
            transactionRepository = transactionRepository,
            assetRepository = assetRepository,
            debtLoanRepository = debtLoanRepository,
            investmentRepository = investmentRepository,
            envelopeRepository = envelopeRepository
        )
    }

    @Test
    fun seedAndClearQaCapitalData_managesSampleRecordsSafely() = runTest {
        viewModel.seedSampleCapitalData()

        val seedStatus = viewModel.statusMessage.first { !it.isNullOrBlank() }
        assertTrue(
            "Expected seeded confirmation but was: $seedStatus",
            seedStatus?.startsWith("Seeded") == true
        )

        val assets = assetRepository.observeActiveAssets().first()
        assertTrue(assets.any { it.assetName.startsWith("QA-CAP:") })

        viewModel.clearQaCapitalData()

        val clearStatus = viewModel.statusMessage.first { it?.startsWith("Cleared") == true }
        assertTrue(clearStatus?.isNotBlank() == true)

        val clearedAssets = assetRepository.observeActiveAssets().first()
        assertTrue(clearedAssets.none { it.assetName.startsWith("QA-CAP:") })
    }

    @Test
    fun simulateCalibrateEnvelope_allocatesFundsAndPostsExpense() = runTest {
        val envId = envelopeRepository.createEnvelope(
            name = "Test Bucket",
            colorHex = "#3B82F6",
            iconName = "envelope",
            targetMonthlyBudget = 5000.0
        )
        accountRepository.createAccount(
            name = "Cash Wallet",
            type = AccountType.ASSET,
            subType = AccountSubType.CASH
        )
        accountRepository.createAccount(
            name = "Food Category",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        )

        // Directly allocate and record expense to verify envelope balances
        envelopeRepository.allocateFunds(
            envelopeId = envId,
            amount = 1500.0,
            notes = "Test Allocation",
            enforcePoolLimit = false
        )
        val accounts = accountRepository.observeAllActiveAccounts().first()
        val cash = accounts.first { it.subType == AccountSubType.CASH }
        val exp = accounts.first { it.subType == AccountSubType.EXPENSE_CATEGORY }

        transactionRepository.recordExpense(
            amount = 500.0,
            fromAccountId = cash.id,
            categoryAccountId = exp.id,
            description = "Test Expense",
            envelopeId = envId
        )

        val balance = envelopeRepository.observeEnvelopeBalance(envId).first()
        assertNotNull(balance)
        assertEquals(1500.0, balance?.totalAllocated ?: 0.0, 0.001)
        assertEquals(500.0, balance?.totalSpent ?: 0.0, 0.001)
        assertEquals(1000.0, balance?.currentBalance ?: 0.0, 0.001)
    }
}
