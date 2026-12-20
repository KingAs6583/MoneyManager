package com.fidluc.moneymanager.feature.investments

import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.AssetRepository
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.InvestmentRepository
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
class InvestmentsViewModelTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var investmentRepository: InvestmentRepository
    private lateinit var assetRepository: AssetRepository
    private lateinit var accountRepository: AccountRepository
    private lateinit var transactionRepository: TransactionRepository
    private lateinit var envelopeRepository: EnvelopeRepository
    private lateinit var debtLoanRepository: DebtLoanRepository
    private lateinit var viewModel: InvestmentsViewModel

    private var brokerAccountId: Long = 0

    @Before
    override fun setUp() {
        super.setUp()
        accountRepository = AccountRepository(accountDao)
        transactionRepository =
            TransactionRepository(ledgerDao, accountDao, investmentTradeDao, investmentDao)
        envelopeRepository = EnvelopeRepository(envelopeDao)
        assetRepository = AssetRepository(assetDao, ledgerDao, accountDao, debtLoanDao)
        debtLoanRepository = DebtLoanRepository(debtLoanDao, accountDao, ledgerDao)
        investmentRepository =
            InvestmentRepository(investmentDao, investmentTradeDao, ledgerDao, accountDao)

        runBlocking {
            brokerAccountId = accountRepository.createAccount(
                name = "Zerodha Demat",
                type = AccountType.ASSET,
                subType = AccountSubType.BROKERAGE
            )
        }

        viewModel = InvestmentsViewModel(
            investmentRepository = investmentRepository,
            assetRepository = assetRepository,
            accountRepository = accountRepository,
            transactionRepository = transactionRepository,
            envelopeRepository = envelopeRepository,
            debtLoanRepository = debtLoanRepository
        )
    }

    @After
    override fun tearDown() {
        runBlocking {
            viewModel.viewModelScope.coroutineContext[Job]?.cancelAndJoin()
        }
        super.tearDown()
    }

    @Test
    fun overviewTabUiState_aggregatesPortfolioMetricsSafely() = runTest {
        val state = viewModel.overviewTabUiState.first()
        assertNotNull(state)
        assertEquals(0.0, state.totalPortfolioValue, 0.001)
        assertEquals(0.0, state.totalAssets, 0.001)
    }

    @Test
    fun equityHoldingsState_aggregatesHoldingsAccurately() = runTest {
        // Insert Long-Term holding: 10 INFY @ 1500 (Value: 15,000)
        investmentDao.insertPosition(
            InvestmentPositionEntity(
                accountId = brokerAccountId,
                symbol = "INFY",
                name = "Infosys Ltd",
                assetType = "EQUITY",
                intentTag = IntentTag.LONG_TERM,
                quantity = 10.0,
                averageBuyPrice = 1500.0,
                currentPrice = 1600.0,
                unrealizedPnl = 1000.0
            )
        )

        val positions = investmentRepository.observePositionsByIntent(IntentTag.LONG_TERM).first()
        assertEquals(1, positions.size)
        assertEquals("INFY", positions[0].symbol)
        assertEquals(10.0, positions[0].quantity, 0.001)
    }

    @Test
    fun updateMarketPrice_updatesPositionAndRecalculatesPnl() = runTest {
        val posId = investmentDao.insertPosition(
            InvestmentPositionEntity(
                accountId = brokerAccountId,
                symbol = "WIPRO",
                name = "Wipro Ltd",
                quantity = 100.0,
                averageBuyPrice = 400.0,
                currentPrice = 400.0,
                unrealizedPnl = 0.0
            )
        )

        investmentRepository.updatePrice(positionId = posId, newPrice = 450.0)

        val updated = investmentDao.getPositionById(posId)
        assertEquals(450.0, updated?.currentPrice ?: 0.0, 0.001)
        assertEquals(5000.0, updated?.unrealizedPnl ?: 0.0, 0.001)
    }
}
