package com.fidluc.moneymanager.feature.investments

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.CorporateActionEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.entity.isInternalSecurityAccount
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.AggregatedHolding
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.InvestmentRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class StockDetailUiState(
    val holding: AggregatedHolding? = null,
    val trades: List<InvestmentTradeEntity> = emptyList(),
    val corporateActions: List<CorporateActionEntity> = emptyList(),
    val brokerAccounts: List<AccountEntity> = emptyList(),
    val bankAccounts: List<AccountEntity> = emptyList(),
    val accountNameMap: Map<Long, String> = emptyMap(),
    val isLoading: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class StockDetailViewModel(
    val symbol: String,
    private val investmentRepository: InvestmentRepository,
    private val accountRepository: AccountRepository
) : ViewModel() {

    private val _activeSymbol = MutableStateFlow(symbol)
    private val _userMessage = MutableStateFlow<String?>(null)
    val userMessage: StateFlow<String?> = _userMessage.asStateFlow()

    private val _convertedToSwingEvent = Channel<Unit>(Channel.BUFFERED)
    val convertedToSwingEvent = _convertedToSwingEvent.receiveAsFlow()

    fun clearMessage() {
        _userMessage.value = null
    }

    private val holdingFlow = _activeSymbol.flatMapLatest { activeSym ->
        combine(
            investmentRepository.observeAggregatedHoldings(null, "EQUITY"),
            investmentRepository.observeAggregatedHoldings(null, "MUTUAL_FUND"),
            investmentRepository.observeAggregatedHoldings(null, "ETF"),
            investmentRepository.observeAggregatedHoldings(null, "CRYPTO")
        ) { equities, mfs, etfs, cryptos ->
            (equities + mfs + etfs + cryptos).firstOrNull {
                it.symbol.equals(
                    activeSym,
                    ignoreCase = true
                )
            }
        }
    }.flowOn(Dispatchers.Default)

    private val tradesFlow = _activeSymbol.flatMapLatest { activeSym ->
        investmentRepository.observeTradesBySymbol(activeSym)
    }.flowOn(Dispatchers.Default)

    private val corporateActionsFlow = _activeSymbol.flatMapLatest { activeSym ->
        investmentRepository.observeCorporateActionsBySymbol(activeSym)
    }.flowOn(Dispatchers.Default)

    private val allActiveAccountsFlow = accountRepository.observeAllActiveAccounts()
        .flowOn(Dispatchers.Default)

    val uiState: StateFlow<StockDetailUiState> = combine(
        holdingFlow,
        tradesFlow,
        corporateActionsFlow,
        allActiveAccountsFlow
    ) { holding, trades, corporateActions, allAccounts ->
        val brokers =
            allAccounts.filter {
                it.type == AccountType.ASSET &&
                        it.subType == AccountSubType.BROKERAGE &&
                        !it.isInternalSecurityAccount()
            }
        val banks = allAccounts.filter {
            it.type == AccountType.ASSET && (
                    it.subType == AccountSubType.BANK ||
                            it.subType == AccountSubType.CASH
                    )
        }
        StockDetailUiState(
            holding = holding,
            trades = trades,
            corporateActions = corporateActions,
            brokerAccounts = brokers,
            bankAccounts = banks,
            accountNameMap = allAccounts.associate { it.id to it.name },
            isLoading = false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = StockDetailUiState(isLoading = true)
    )

    fun updateLtp(newPrice: Double) {
        viewModelScope.launch {
            try {
                val activeSym = _activeSymbol.value
                investmentRepository.updatePriceForSymbol(activeSym, newPrice)
                _userMessage.value = "Updated $activeSym price to $newPrice"
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to update price"
            }
        }
    }

    fun updateHoldingDetails(
        newSymbol: String,
        newName: String,
        newAssetType: String,
        newCurrentPrice: Double,
        newAverageBuyPrice: Double?
    ) {
        viewModelScope.launch {
            try {
                val oldSym = _activeSymbol.value
                val cleanNew = newSymbol.trim().uppercase()
                investmentRepository.updateHoldingDetails(
                    oldSymbol = oldSym,
                    newSymbol = cleanNew,
                    newName = newName,
                    newAssetType = newAssetType,
                    newCurrentPrice = newCurrentPrice,
                    newAverageBuyPrice = newAverageBuyPrice
                )
                _activeSymbol.value = cleanNew
                _userMessage.value = "Updated $cleanNew holding details"
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to update holding"
            }
        }
    }

    fun convertToSwingTrade() {
        viewModelScope.launch {
            try {
                val activeSym = _activeSymbol.value
                investmentRepository.convertHoldingToSwingTrade(activeSym)
                _convertedToSwingEvent.send(Unit)
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to convert holding to swing trade"
            }
        }
    }

    fun recordTrade(
        brokerId: Long,
        companyName: String,
        assetType: String,
        tradeType: TradeType,
        quantity: Double,
        price: Double,
        brokerageFee: Double,
        stt: Double,
        stampDuty: Double,
        exchangeCharges: Double,
        gst: Double,
        dpCharges: Double,
        notes: String
    ) {
        viewModelScope.launch {
            try {
                investmentRepository.recordTradeWithDoubleEntry(
                    brokerAccountId = brokerId,
                    symbol = symbol,
                    companyName = companyName,
                    assetType = assetType,
                    intentTag = IntentTag.LONG_TERM,
                    tradeType = tradeType,
                    quantity = quantity,
                    price = price,
                    brokerageFee = brokerageFee,
                    stt = stt,
                    stampDuty = stampDuty,
                    exchangeCharges = exchangeCharges,
                    gst = gst,
                    dpCharges = dpCharges,
                    tradeDate = System.currentTimeMillis(),
                    notes = notes
                )
                _userMessage.value = "Order executed successfully."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to record trade"
            }
        }
    }

    fun recordDividend(
        brokerAccountId: Long?,
        destinationBankAccountId: Long,
        grossAmount: Double,
        taxWithheld: Double,
        notes: String
    ) {
        viewModelScope.launch {
            try {
                investmentRepository.recordDividendForSymbolWithDoubleEntry(
                    symbol = symbol,
                    brokerAccountId = brokerAccountId,
                    destinationBankAccountId = destinationBankAccountId,
                    grossAmount = grossAmount,
                    taxWithheld = taxWithheld,
                    dividendDate = System.currentTimeMillis(),
                    notes = notes
                )
                _userMessage.value = "Dividend of $grossAmount recorded successfully."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to record dividend"
            }
        }
    }

    fun recordStockSplit(
        brokerAccountId: Long?,
        ratioNumerator: Double,
        ratioDenominator: Double,
        notes: String
    ) {
        viewModelScope.launch {
            try {
                investmentRepository.recordStockSplit(
                    symbol = symbol,
                    brokerAccountId = brokerAccountId,
                    ratioNumerator = ratioNumerator,
                    ratioDenominator = ratioDenominator,
                    splitDate = System.currentTimeMillis(),
                    notes = notes
                )
                _userMessage.value =
                    "Stock split ${ratioNumerator.toInt()}:${ratioDenominator.toInt()} applied."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to record stock split"
            }
        }
    }

    fun recordBonusShares(
        brokerAccountId: Long?,
        bonusRatioNumerator: Double,
        bonusRatioDenominator: Double,
        notes: String
    ) {
        viewModelScope.launch {
            try {
                investmentRepository.recordBonusShares(
                    symbol = symbol,
                    brokerAccountId = brokerAccountId,
                    bonusRatioNumerator = bonusRatioNumerator,
                    bonusRatioDenominator = bonusRatioDenominator,
                    bonusDate = System.currentTimeMillis(),
                    notes = notes
                )
                _userMessage.value =
                    "Bonus shares ${bonusRatioNumerator.toInt()}:${bonusRatioDenominator.toInt()} credited."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to record bonus shares"
            }
        }
    }

    class Factory(
        private val symbol: String,
        private val investmentRepository: InvestmentRepository,
        private val accountRepository: AccountRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(StockDetailViewModel::class.java)) {
                return StockDetailViewModel(symbol, investmentRepository, accountRepository) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
