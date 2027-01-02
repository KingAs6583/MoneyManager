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
import com.fidluc.moneymanager.data.database.model.InterestCalculationType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.AssetRepository
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.InvestmentRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.feature.investments.trading.PortfolioTradingDelegate
import com.fidluc.moneymanager.feature.investments.trading.components.TradeEntryMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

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
            delay(400L.milliseconds)
            engine.emitEvent(AchievementEvent.TradeRecorded(assetType))
        }
    }

    private val _userMessage = Channel<String>(Channel.BUFFERED)
    val userMessage: Flow<String> = _userMessage.receiveAsFlow()

    private val _searchQuery = MutableStateFlow("")
    private val _activeTab = MutableStateFlow(0)
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val debouncedSearchQuery = _searchQuery
        .debounce(250L.milliseconds)
        .distinctUntilChanged()

    private fun queryForTab(tabIndex: Int): Flow<String> = _activeTab
        .map { it == tabIndex }
        .distinctUntilChanged()
        .flatMapLatest { isActive ->
            if (isActive) debouncedSearchQuery else flowOf("")
        }

    fun setActiveTab(index: Int) {
        if (_activeTab.value != index) {
            _activeTab.value = index
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    val portfolioTradingDelegate = PortfolioTradingDelegate(
        investmentRepository = investmentRepository,
        coroutineScope = viewModelScope,
        onMessage = { _userMessage.trySend(it) }
    )

    private val stateHolder = InvestmentsPortfolioStateHolder(
        investmentRepository = investmentRepository,
        assetRepository = assetRepository,
        accountRepository = accountRepository,
        envelopeRepository = envelopeRepository,
        debtLoanRepository = debtLoanRepository,
        portfolioTradingDelegate = portfolioTradingDelegate,
        assetsQuery = queryForTab(1),
        debtsQuery = queryForTab(2),
        portfolioQuery = queryForTab(3),
        scope = viewModelScope
    )

    private val assetDelegate = InvestmentsAssetDelegate(
        assetRepository = assetRepository,
        accountRepository = accountRepository,
        transactionRepository = transactionRepository,
        envelopeRepository = envelopeRepository,
        coroutineScope = viewModelScope,
        onMessage = { _userMessage.trySend(it) }
    )

    private val tradeDelegate = InvestmentsTradeDelegate(
        investmentRepository = investmentRepository,
        accountRepository = accountRepository,
        portfolioTradingDelegate = portfolioTradingDelegate,
        coroutineScope = viewModelScope,
        onMessage = { _userMessage.trySend(it) },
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
    val isSubmittingAsset: StateFlow<Boolean> = assetDelegate.isSubmittingAsset
    val isDisposingAsset: StateFlow<Boolean> = assetDelegate.isDisposingAsset
    val isPostingDepreciation: StateFlow<Boolean> = assetDelegate.isPostingDepreciation
    val isUpdatingMarketRate: StateFlow<Boolean> = assetDelegate.isUpdatingMarketRate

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
        payoutBankAccountId: Long? = null,
        onSuccess: () -> Unit = {}
    ) = tradeDelegate.addSecurityPosition(
        symbol, name, assetType, intentTag, quantity, buyPrice, currentPrice,
        brokerageAccountId, brokerageFee, taxes, isOpeningBalance, interestRate,
        maturityDate, startDate, compoundingFrequency, isCumulative, faceValue, payoutBankAccountId,
        onSuccess
    )

    val isImportingHoldings: StateFlow<Boolean>
        get() = tradeDelegate.isImportingHoldings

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
        settlementDate: Long = System.currentTimeMillis(),
        isEarlyBreak: Boolean = false,
        penaltyAmount: Double = 0.0,
        onSuccess: () -> Unit = {}
    ) = tradeDelegate.liquidateFixedIncomePosition(
        positionId,
        destinationBankAccountId,
        finalSettlementAmount,
        settlementDate,
        isEarlyBreak,
        penaltyAmount,
        onSuccess
    )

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
        loanInterestRate: Double = 0.0,
        loanInterestType: InterestCalculationType = InterestCalculationType.REDUCING,
        loanTenureMonths: Int? = null,
        loanPaymentDueDay: Int? = null,
        loanEmiAmount: Double? = null,
        depreciationMethod: DepreciationMethod = DepreciationMethod.STRAIGHT_LINE,
        expectedReturnRate: Double = 0.0,
        opportunityCostRate: Double = 0.0,
        notes: String = "",
        purchaseDate: Long = System.currentTimeMillis(),
        onSuccess: () -> Unit = {}
    ) = assetDelegate.registerCapitalizedAsset(
        name, category, baseCost, frictionalCost, usefulLifeMonths, salvageValue,
        quantity, unit, purity, includeInNetWorth, reserveEnvelopeId, isOpeningBalance,
        downPaymentAmount, downPaymentAccountId, financedAmount, loanAccountId,
        loanCounterpartyName, loanInterestRate, loanInterestType, loanTenureMonths,
        loanPaymentDueDay, loanEmiAmount, depreciationMethod, expectedReturnRate,
        opportunityCostRate, notes, purchaseDate, onSuccess
    )

    suspend fun getAssetById(assetId: Long) = assetDelegate.getAssetById(assetId)

    suspend fun getAssetByAccountId(accountId: Long) = assetDelegate.getAssetByAccountId(accountId)

    suspend fun canEditPurchaseCost(assetId: Long): Boolean =
        assetDelegate.canEditPurchaseCost(assetId)

    suspend fun canEditFrictionalCost(assetId: Long): Boolean =
        assetDelegate.canEditFrictionalCost(assetId)

    suspend fun hasCapitalizationJournal(assetId: Long): Boolean =
        assetDelegate.hasCapitalizationJournal(assetId)

    suspend fun canEditPurchaseDate(assetId: Long): Boolean =
        assetDelegate.canEditPurchaseDate(assetId)

    suspend fun getLinkedLoanIdForAsset(assetId: Long): Long? =
        assetDelegate.getLinkedLoanIdForAsset(assetId)

    fun updateCapitalizedAsset(
        assetId: Long,
        name: String,
        category: AssetCategory,
        purchaseCost: Double? = null,
        salvageValue: Double,
        usefulLifeMonths: Int,
        depreciationMethod: DepreciationMethod,
        quantity: Double,
        unit: String,
        purity: String,
        includeInNetWorth: Boolean,
        reserveEnvelopeId: Long?,
        notes: String,
        purchaseDate: Long? = null,
        expectedReturnRate: Double? = null,
        opportunityCostRate: Double? = null,
        frictionalCost: Double? = null,
        onSuccess: (() -> Unit)? = null
    ) = assetDelegate.updateCapitalizedAsset(
        assetId, name, category, purchaseCost, salvageValue, usefulLifeMonths, depreciationMethod,
        quantity, unit, purity, includeInNetWorth, reserveEnvelopeId, notes, purchaseDate,
        expectedReturnRate, opportunityCostRate, frictionalCost, onSuccess
    )

    fun updateAssetMarketRate(
        assetId: Long,
        newRate: Double,
        onSuccess: () -> Unit = {}
    ) = assetDelegate.updateAssetMarketRate(assetId, newRate, onSuccess)

    fun disposeAsset(
        assetId: Long,
        disposalType: String = "SOLD",
        grossSalePrice: Double = 0.0,
        sellingFees: Double = 0.0,
        destinationAccountId: Long? = null,
        notes: String = "",
        onSuccess: () -> Unit = {}
    ) = assetDelegate.disposeAsset(
        assetId, disposalType, grossSalePrice, sellingFees, destinationAccountId, notes, onSuccess
    )

    fun approveDepreciation(schedule: DepreciationScheduleEntity) =
        assetDelegate.approveDepreciation(schedule)

    fun approveAllPendingDepreciation(schedules: List<DepreciationScheduleEntity>) =
        assetDelegate.approveAllPendingDepreciation(schedules)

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
        exitDpCharges: Double = 0.0,
        onSuccess: () -> Unit = {}
    ) = portfolioTradingDelegate.closeSwingTrade(
        tradeId, exitPrice, exitBrokerage, exitStt, exitOtherCharges, exitTimestamp,
        destinationAccountId, exitQuantity, exitExchangeCharges, exitGst, exitDpCharges,
        onSuccess = onSuccess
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
        sinkingFundAssetId: Long? = null,
        entryTimestamp: Long? = null,
        exitTimestamp: Long? = null,
        onSuccess: () -> Unit = {}
    ) = tradeDelegate.recordTradeFromMode(
        brokerId, symbol, companyName, assetType, mode, quantity, price, exitPrice,
        brokerage, stt, stampDuty, exchangeCharges, gst, dpCharges, notes, sinkingFundAssetId,
        onSuccess, entryTimestamp, exitTimestamp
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
        entryTimestamp: Long? = null,
        exitTimestamp: Long? = null,
        onSuccess: () -> Unit = {}
    ) = tradeDelegate.editTradeFromMode(
        editTradeId, brokerId, symbol, companyName, assetType, mode, quantity, price,
        brokerage, stt, stampDuty, exchangeCharges, gst, dpCharges, notes, sinkingFundAssetId,
        onSuccess, entryTimestamp, exitTimestamp
    )

    fun voidTrade(tradeId: Long, onSuccess: () -> Unit = {}) =
        tradeDelegate.voidTrade(tradeId, onSuccess)

    fun observeAssetMaintenanceHistory(assetId: Long): Flow<List<JournalWithLegs>> =
        assetDelegate.observeAssetMaintenanceHistory(assetId)

    fun observeAssetWithSchedules(assetId: Long): Flow<AssetWithSchedules?> =
        assetDelegate.observeAssetWithSchedules(assetId)

    fun observeAssetBookValueById(assetId: Long) =
        assetDelegate.observeAssetBookValueById(assetId)

    fun observeSinkingFundBasket(assetId: Long) = assetDelegate.observeSinkingFundBasket(assetId)

    companion object {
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
