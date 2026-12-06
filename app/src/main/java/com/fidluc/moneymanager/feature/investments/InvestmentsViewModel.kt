package com.fidluc.moneymanager.feature.investments

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.core.achievements.AchievementEngine
import com.fidluc.moneymanager.core.achievements.AchievementEvent
import com.fidluc.moneymanager.core.data.portability.HoldingImportMode
import com.fidluc.moneymanager.core.data.portability.ParsedHoldingRow
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.DepreciationScheduleEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.AggregatedHolding
import com.fidluc.moneymanager.data.database.model.AssetCategory
import com.fidluc.moneymanager.data.database.model.AssetWithSchedules
import com.fidluc.moneymanager.data.database.model.DepreciationMethod
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.database.model.TradeType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.AssetRepository
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.InvestmentRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.feature.investments.components.TradeEntryMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * ViewModel managing dual-intent investment portfolio holdings (LONG_TERM vs TRADING),
 * valuations, corporate actions, and capitalized asset depreciation amortization runs.
 */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class InvestmentsViewModel(
    private val investmentRepository: InvestmentRepository,
    private val assetRepository: AssetRepository,
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val envelopeRepository: EnvelopeRepository? = null,
    private val debtLoanRepository: DebtLoanRepository? = null,
    private val achievementEngine: AchievementEngine? = null
) : ViewModel() {

    private fun triggerAchievementCheck(assetType: String = "") {
        val engine = achievementEngine ?: return
        viewModelScope.launch(Dispatchers.Default) {
            delay(400L)
            engine.emitEvent(AchievementEvent.TradeRecorded(assetType))
        }
    }

    private val _userMessage = MutableStateFlow<String?>(null)
    val userMessage: StateFlow<String?> = _userMessage.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val debouncedSearchQuery = _searchQuery
        .debounce(250L)
        .distinctUntilChanged()

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    val portfolioTradingDelegate = PortfolioTradingDelegate(
        investmentRepository = investmentRepository,
        coroutineScope = viewModelScope,
        onMessage = { _userMessage.value = it }
    )

    private val stateHolder = InvestmentsPortfolioStateHolder(
        investmentRepository = investmentRepository,
        assetRepository = assetRepository,
        accountRepository = accountRepository,
        envelopeRepository = envelopeRepository,
        debtLoanRepository = debtLoanRepository,
        portfolioTradingDelegate = portfolioTradingDelegate,
        debouncedSearchQuery = debouncedSearchQuery,
        scope = viewModelScope
    )

    private val assetDelegate = InvestmentsAssetDelegate(
        assetRepository = assetRepository,
        accountRepository = accountRepository,
        transactionRepository = transactionRepository,
        envelopeRepository = envelopeRepository,
        coroutineScope = viewModelScope,
        onMessage = { _userMessage.value = it }
    )

    private val tradeDelegate = InvestmentsTradeDelegate(
        investmentRepository = investmentRepository,
        accountRepository = accountRepository,
        portfolioTradingDelegate = portfolioTradingDelegate,
        coroutineScope = viewModelScope,
        onMessage = { _userMessage.value = it },
        onTradeRecorded = { triggerAchievementCheck(it) }
    )

    val overviewTabUiState: StateFlow<InvestmentsOverviewTabUiState> =
        stateHolder.overviewTabUiState
    val capitalAssetsTabUiState: StateFlow<CapitalAssetsTabUiState> =
        stateHolder.capitalAssetsTabUiState
    val debtsTabUiState: StateFlow<DebtsTabUiState> = stateHolder.debtsTabUiState
    val selectedBrokerId: StateFlow<Long?> = portfolioTradingDelegate.selectedBrokerId
    val selectedPortfolioChip: StateFlow<PortfolioChip> =
        portfolioTradingDelegate.selectedPortfolioChip
    val portfolioMetricsState: StateFlow<PortfolioMetricsUiState> =
        portfolioTradingDelegate.portfolioMetrics
    val equityHoldingsState: StateFlow<List<AggregatedHolding>> = stateHolder.equityHoldingsState
    val fixedIncomeHoldingsState: StateFlow<List<AggregatedHolding>> =
        stateHolder.fixedIncomeHoldingsState
    val mutualFundsState: StateFlow<List<AggregatedHolding>> = stateHolder.mutualFundsState
    val swingTradesState: StateFlow<List<InvestmentTradeEntity>> = stateHolder.swingTradesState
    val orderBookState: StateFlow<List<InvestmentTradeEntity>> = stateHolder.orderBookState
    val brokerAccountsState: StateFlow<List<AccountEntity>> = stateHolder.brokerAccountsState
    val brokerBalancesState: StateFlow<Map<Long, Double>> = stateHolder.brokerBalancesState
    val bankAccountsState: StateFlow<List<AccountEntity>> = stateHolder.bankAccountsState
    val auxiliaryUiState: StateFlow<InvestmentsAuxiliaryUiState> = stateHolder.auxiliaryUiState

    fun selectBrokerFilter(brokerId: Long?) = portfolioTradingDelegate.selectBrokerFilter(brokerId)

    fun selectPortfolioChip(chip: PortfolioChip) =
        portfolioTradingDelegate.selectPortfolioChip(chip)

    fun createDefaultBrokerageAccount(name: String = "Demat Brokerage Vault") =
        tradeDelegate.createDefaultBrokerageAccount(name)

    fun addSecurityPosition(
        symbol: String,
        name: String,
        assetType: String,
        intentTag: IntentTag,
        quantity: Double,
        buyPrice: Double,
        currentPrice: Double,
        brokerageAccountId: Long? = null,
        brokerageFee: Double = 0.0,
        taxes: Double = 0.0,
        isOpeningBalance: Boolean = false,
        interestRate: Double = 0.0,
        maturityDate: Long? = null,
        startDate: Long = System.currentTimeMillis(),
        compoundingFrequency: String = "QUARTERLY",
        isCumulative: Boolean = true,
        faceValue: Double = 0.0,
        payoutBankAccountId: Long? = null
    ) = tradeDelegate.addSecurityPosition(
        symbol, name, assetType, intentTag, quantity, buyPrice, currentPrice,
        brokerageAccountId, brokerageFee, taxes, isOpeningBalance, interestRate,
        maturityDate, startDate, compoundingFrequency, isCumulative, faceValue, payoutBankAccountId
    )

    fun importPortfolioHoldings(
        brokerageAccountId: Long,
        rows: List<ParsedHoldingRow>,
        mode: HoldingImportMode,
        intentTag: IntentTag = IntentTag.LONG_TERM,
        isOpeningBalance: Boolean = true,
        onComplete: () -> Unit = {}
    ) = tradeDelegate.importPortfolioHoldings(
        brokerageAccountId, rows, mode, intentTag, isOpeningBalance, onComplete
    )

    fun liquidateFixedIncomePosition(
        positionId: Long,
        destinationBankAccountId: Long,
        finalSettlementAmount: Double,
        settlementDate: Long = System.currentTimeMillis()
    ) = tradeDelegate.liquidateFixedIncomePosition(
        positionId, destinationBankAccountId, finalSettlementAmount, settlementDate
    )

    fun sellSecurityPosition(
        positionId: Long,
        sharesToSell: Double,
        sellPrice: Double,
        brokerageFee: Double = 0.0,
        taxes: Double = 0.0,
        destinationAccountId: Long,
        notes: String = ""
    ) = tradeDelegate.sellSecurityPosition(
        positionId, sharesToSell, sellPrice, brokerageFee, taxes, destinationAccountId, notes
    )

    fun updateSecurityPrice(positionId: Long, newPrice: Double) =
        tradeDelegate.updateSecurityPrice(positionId, newPrice)

    fun updateSecurityPriceForSymbol(symbol: String, newPrice: Double) =
        tradeDelegate.updateSecurityPriceForSymbol(symbol, newPrice)

    fun registerCapitalizedAsset(
        name: String,
        category: AssetCategory,
        baseCost: Double,
        frictionalCost: Double,
        usefulLifeMonths: Int,
        salvageValue: Double,
        quantity: Double = 1.0,
        unit: String = "UNITS",
        purity: String = "",
        includeInNetWorth: Boolean = true,
        reserveEnvelopeId: Long? = null,
        isOpeningBalance: Boolean = false,
        downPaymentAmount: Double = 0.0,
        downPaymentAccountId: Long? = null,
        financedAmount: Double = 0.0,
        loanAccountId: Long? = null,
        loanCounterpartyName: String = "",
        depreciationMethod: DepreciationMethod = DepreciationMethod.STRAIGHT_LINE,
        expectedReturnRate: Double = 0.0,
        opportunityCostRate: Double = 0.0,
        notes: String = "",
        purchaseDate: Long = System.currentTimeMillis()
    ) = assetDelegate.registerCapitalizedAsset(
        name, category, baseCost, frictionalCost, usefulLifeMonths, salvageValue,
        quantity, unit, purity, includeInNetWorth, reserveEnvelopeId, isOpeningBalance,
        downPaymentAmount, downPaymentAccountId, financedAmount, loanAccountId,
        loanCounterpartyName, depreciationMethod, expectedReturnRate, opportunityCostRate,
        notes, purchaseDate
    )

    fun capitalizeAsset(
        name: String,
        category: AssetCategory,
        baseCost: Double,
        frictionalCost: Double = 0.0,
        amortizationMonths: Int = 36,
        salvageValue: Double = 0.0,
        quantity: Double = 1.0,
        quantityUnit: String = "UNITS",
        purityKarats: String = "",
        includeInNetWorth: Boolean = true,
        accountId: Long? = null
    ) = assetDelegate.registerCapitalizedAsset(
        name = name, category = category, baseCost = baseCost, frictionalCost = frictionalCost,
        usefulLifeMonths = amortizationMonths, salvageValue = salvageValue, quantity = quantity,
        unit = quantityUnit, purity = purityKarats, includeInNetWorth = includeInNetWorth,
        downPaymentAmount = baseCost + frictionalCost, downPaymentAccountId = accountId
    )

    suspend fun getAssetById(assetId: Long) = assetDelegate.getAssetById(assetId)

    suspend fun getAssetByAccountId(accountId: Long) = assetDelegate.getAssetByAccountId(accountId)

    fun updateCapitalizedAsset(
        assetId: Long,
        name: String,
        category: AssetCategory,
        salvageValue: Double,
        usefulLifeMonths: Int,
        depreciationMethod: DepreciationMethod,
        quantity: Double,
        unit: String,
        purity: String,
        includeInNetWorth: Boolean,
        reserveEnvelopeId: Long?,
        notes: String,
        onSuccess: (() -> Unit)? = null
    ) = assetDelegate.updateCapitalizedAsset(
        assetId, name, category, salvageValue, usefulLifeMonths, depreciationMethod,
        quantity, unit, purity, includeInNetWorth, reserveEnvelopeId, notes, onSuccess
    )

    fun updateAssetMarketRate(assetId: Long, newRate: Double) =
        assetDelegate.updateAssetMarketRate(assetId, newRate)

    fun disposeAsset(
        assetId: Long,
        disposalType: String = "SOLD",
        grossSalePrice: Double = 0.0,
        sellingFees: Double = 0.0,
        destinationAccountId: Long? = null,
        notes: String = ""
    ) = assetDelegate.disposeAsset(
        assetId, disposalType, grossSalePrice, sellingFees, destinationAccountId, notes
    )

    fun approveDepreciation(schedule: DepreciationScheduleEntity) =
        assetDelegate.approveDepreciation(schedule)

    fun approveAllPendingDepreciation(schedules: List<DepreciationScheduleEntity>) =
        assetDelegate.approveAllPendingDepreciation(schedules)

    fun recordTrade(
        brokerAccountId: Long,
        symbol: String,
        companyName: String,
        assetType: String = "EQUITY",
        intentTag: IntentTag = IntentTag.LONG_TERM,
        tradeType: TradeType,
        quantity: Double,
        price: Double,
        brokerageFee: Double = 0.0,
        stt: Double = 0.0,
        stampDuty: Double = 0.0,
        exchangeCharges: Double = 0.0,
        gst: Double = 0.0,
        dpCharges: Double = 0.0,
        tradeDate: Long = System.currentTimeMillis(),
        notes: String = "",
        sinkingFundAssetId: Long? = null
    ) = portfolioTradingDelegate.recordTrade(
        brokerAccountId, symbol, companyName, assetType, intentTag, tradeType,
        quantity, price, brokerageFee, stt, stampDuty, exchangeCharges, gst, dpCharges,
        tradeDate, notes, sinkingFundAssetId
    )

    fun recordOpenSwingTrade(
        brokerAccountId: Long,
        symbol: String,
        companyName: String,
        quantity: Double,
        entryPrice: Double,
        brokerageFee: Double = 0.0,
        stt: Double = 0.0,
        stampDuty: Double = 0.0,
        exchangeCharges: Double = 0.0,
        gst: Double = 0.0,
        tradeDate: Long = System.currentTimeMillis(),
        notes: String = ""
    ) = portfolioTradingDelegate.recordOpenSwingTrade(
        brokerAccountId, symbol, companyName, quantity, entryPrice, brokerageFee,
        stt, stampDuty, exchangeCharges, gst, tradeDate, notes
    )

    fun observeTradeById(tradeId: Long): Flow<InvestmentTradeEntity?> =
        investmentRepository.observeTradeById(tradeId)

    fun closeSwingTrade(
        tradeId: Long,
        exitPrice: Double,
        exitBrokerage: Double = 0.0,
        exitStt: Double = 0.0,
        exitOtherCharges: Double = 0.0,
        destinationAccountId: Long? = null,
        exitTimestamp: Long = System.currentTimeMillis(),
        exitQuantity: Double? = null,
        exitExchangeCharges: Double = 0.0,
        exitGst: Double = 0.0,
        exitDpCharges: Double = 0.0
    ) = portfolioTradingDelegate.closeSwingTrade(
        tradeId, exitPrice, exitBrokerage, exitStt, exitOtherCharges, exitTimestamp,
        destinationAccountId, exitQuantity, exitExchangeCharges, exitGst, exitDpCharges
    )

    fun recordCompletedSwingTrade(
        brokerAccountId: Long,
        symbol: String,
        companyName: String,
        quantity: Double,
        entryPrice: Double,
        exitPrice: Double,
        entryTimestamp: Long,
        exitTimestamp: Long = System.currentTimeMillis(),
        totalCharges: Double,
        notes: String = ""
    ) = portfolioTradingDelegate.recordCompletedSwingTrade(
        brokerAccountId, symbol, companyName, quantity, entryPrice, exitPrice,
        entryTimestamp, exitTimestamp, totalCharges, notes
    )

    fun recordTradeFromMode(
        brokerId: Long,
        symbol: String,
        companyName: String,
        assetType: String,
        mode: TradeEntryMode,
        quantity: Double,
        price: Double,
        exitPrice: Double = 0.0,
        brokerage: Double = 0.0,
        stt: Double = 0.0,
        stampDuty: Double = 0.0,
        exchangeCharges: Double = 0.0,
        gst: Double = 0.0,
        dpCharges: Double = 0.0,
        notes: String = "",
        sinkingFundAssetId: Long? = null
    ) = tradeDelegate.recordTradeFromMode(
        brokerId, symbol, companyName, assetType, mode, quantity, price, exitPrice,
        brokerage, stt, stampDuty, exchangeCharges, gst, dpCharges, notes, sinkingFundAssetId
    )

    suspend fun getTradeById(tradeId: Long): InvestmentTradeEntity? =
        tradeDelegate.getTradeById(tradeId)

    fun editTradeFromMode(
        editTradeId: Long,
        brokerId: Long,
        symbol: String,
        companyName: String,
        assetType: String,
        mode: TradeEntryMode,
        quantity: Double,
        price: Double,
        brokerage: Double = 0.0,
        stt: Double = 0.0,
        stampDuty: Double = 0.0,
        exchangeCharges: Double = 0.0,
        gst: Double = 0.0,
        dpCharges: Double = 0.0,
        notes: String = "",
        sinkingFundAssetId: Long? = null,
        onSuccess: () -> Unit = {}
    ) = tradeDelegate.editTradeFromMode(
        editTradeId, brokerId, symbol, companyName, assetType, mode, quantity, price,
        brokerage, stt, stampDuty, exchangeCharges, gst, dpCharges, notes, sinkingFundAssetId,
        onSuccess
    )

    fun voidTrade(tradeId: Long, onSuccess: () -> Unit = {}) =
        tradeDelegate.voidTrade(tradeId, onSuccess)

    fun observeAssetMaintenanceHistory(assetId: Long): Flow<List<JournalWithLegs>> =
        assetDelegate.observeAssetMaintenanceHistory(assetId)

    fun observeAssetWithSchedules(assetId: Long): Flow<AssetWithSchedules?> =
        assetDelegate.observeAssetWithSchedules(assetId)

    fun observeSinkingFundBasket(assetId: Long) = assetDelegate.observeSinkingFundBasket(assetId)

    fun observeSinkingFundPositions(assetId: Long) =
        assetDelegate.observeSinkingFundPositions(assetId)

    fun clearMessage() {
        _userMessage.value = null
    }

    companion object {
        @Suppress("FunctionName")
        fun Factory(
            investmentRepository: InvestmentRepository,
            assetRepository: AssetRepository,
            accountRepository: AccountRepository,
            transactionRepository: TransactionRepository,
            envelopeRepository: EnvelopeRepository? = null,
            debtLoanRepository: DebtLoanRepository? = null,
            achievementEngine: AchievementEngine? = null
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                InvestmentsViewModel(
                    investmentRepository,
                    assetRepository,
                    accountRepository,
                    transactionRepository,
                    envelopeRepository,
                    debtLoanRepository,
                    achievementEngine
                )
            }
        }
    }
}
