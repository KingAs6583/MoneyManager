package com.fidluc.moneymanager.feature.tax

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.AssetRepository
import com.fidluc.moneymanager.data.repository.InvestmentRepository
import com.fidluc.moneymanager.data.repository.TaxTemplateRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import com.fidluc.moneymanager.testutil.cancelViewModelsAndJoin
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

@OptIn(ExperimentalCoroutinesApi::class)
class TaxAndPnlViewModelTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var transactionRepository: TransactionRepository
    private lateinit var accountRepository: AccountRepository
    private lateinit var investmentRepository: InvestmentRepository
    private lateinit var assetRepository: AssetRepository
    private lateinit var appSettingsDataStore: AppSettingsDataStore
    private lateinit var taxTemplateRepository: TaxTemplateRepository
    private lateinit var regimesViewModel: TaxRegimesViewModel
    private lateinit var pnlFlowsViewModel: TaxPnlFlowsViewModel

    private var cashAccountId: Long = 0
    private var incomeCatId: Long = 0
    private var expenseCatId: Long = 0

    @Before
    override fun setUp() {
        super.setUp()
        val context = ApplicationProvider.getApplicationContext<Context>()
        appSettingsDataStore = AppSettingsDataStore(context)
        taxTemplateRepository = TaxTemplateRepository(taxTemplateDao, appSettingsDataStore)
        accountRepository = AccountRepository(accountDao)
        transactionRepository =
            TransactionRepository(
                ledgerDao,
                accountDao,
                investmentTradeDao,
                investmentDao,
                ledgerAnalyticsDao = ledgerAnalyticsDao
            )
        assetRepository = AssetRepository(assetDao, ledgerDao, accountDao, debtLoanDao)
        investmentRepository =
            InvestmentRepository(investmentDao, investmentTradeDao, ledgerDao, accountDao)

        runBlocking {
            cashAccountId = accountRepository.createAccount(
                name = "Cash Wallet",
                type = AccountType.ASSET,
                subType = AccountSubType.CASH
            )
            incomeCatId = accountRepository.createAccount(
                name = "Consulting Salary",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )
            expenseCatId = accountRepository.createAccount(
                name = "Office Supplies",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        }

        regimesViewModel = TaxRegimesViewModel(
            transactionRepository = transactionRepository,
            accountRepository = accountRepository,
            investmentRepository = investmentRepository,
            appSettingsDataStore = appSettingsDataStore,
            taxTemplateRepository = taxTemplateRepository
        )
        pnlFlowsViewModel = TaxPnlFlowsViewModel(
            transactionRepository = transactionRepository,
            investmentRepository = investmentRepository,
            taxTemplateRepository = taxTemplateRepository
        )
    }

    @After
    override fun tearDown() {
        cancelViewModelsAndJoin(regimesViewModel, pnlFlowsViewModel)
        super.tearDown()
    }

    @Test
    fun pnlSummaryUiState_calculatesProfitBeforeTaxAndOperatingIncomeAccurately() = runTest {
        val now = System.currentTimeMillis()
        // Record 1,00,000 Income
        transactionRepository.recordIncome(
            amount = 100000.0,
            toAccountId = cashAccountId,
            categoryAccountId = incomeCatId,
            description = "Monthly Retainer",
            timestamp = now
        )

        // Record 25,000 Expense
        transactionRepository.recordExpense(
            amount = 25000.0,
            fromAccountId = cashAccountId,
            categoryAccountId = expenseCatId,
            description = "Printer Paper and Desk",
            timestamp = now
        )

        val state = pnlFlowsViewModel.pnlSummaryUiState.first { it.grossIncome > 0.0 }
        assertEquals(100000.0, state.grossIncome, 0.001)
        assertEquals(25000.0, state.operatingExpenses, 0.001)
        // PBT = 100,000 - 25,000 = 75,000
        assertEquals(75000.0, state.profitBeforeTax, 0.001)
    }

    @Test
    fun fiscalYearLabel_initializesAccurately() = runTest {
        val label = regimesViewModel.fiscalYearLabel.first { it.isNotBlank() }
        assertTrue(label.isNotBlank())
    }

    @Test
    fun taxProfileSummaryUiState_togglesAnnualizeAndTaxpayerType() = runTest {
        val initial = regimesViewModel.taxProfileSummaryUiState.first { !it.isLoading }
        assertEquals(TaxpayerType.SALARIED, initial.taxpayerType)
        regimesViewModel.setTaxpayerType(TaxpayerType.BUSINESS)
        val updated =
            regimesViewModel.taxProfileSummaryUiState.first { it.taxpayerType == TaxpayerType.BUSINESS }
        assertEquals(TaxpayerType.BUSINESS, updated.taxpayerType)
    }

    @Test
    fun regimeComparisonUiState_excludesCapitalGainIncomeFromComparisonProfileDeductions() =
        runTest {
            val now = System.currentTimeMillis()
            val capGainCatId = accountRepository.createAccount(
                name = com.fidluc.moneymanager.domain.investment.SystemTradingAccounts.REALIZED_CAPITAL_GAIN,
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )

            transactionRepository.recordIncome(
                amount = 800_000.0,
                toAccountId = cashAccountId,
                categoryAccountId = incomeCatId,
                description = "Annual Salary",
                timestamp = now
            )
            transactionRepository.recordIncome(
                amount = 200_000.0,
                toAccountId = cashAccountId,
                categoryAccountId = capGainCatId,
                description = "Equity LTCG",
                timestamp = now
            )

            val comparisonState = regimesViewModel.regimeComparisonUiState.first {
                !it.isLoading && it.comparison != null
            }
            val comparison = comparisonState.comparison!!
            // Verify active and comparison profiles ran with capital gain income excluded from normal-slab deductions
            assertEquals(
                800_000.0,
                comparison.oldRegime.grossIncome,
                0.001
            )
            assertEquals(
                800_000.0,
                comparison.newRegime.grossIncome,
                0.001
            )
        }
}
