package com.fidluc.moneymanager.feature.investments.portfolio

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.core.utils.SingleFlightGuard
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.CorporateActionEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.entity.isInternalSecurityAccount
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.AggregatedHolding
import com.fidluc.moneymanager.data.database.model.CorporateActionType
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.data.database.model.TradeType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.InvestmentRepository
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class StockDetailUiState(
    val holding: AggregatedHolding? = null,
    val trades: ImmutableList<InvestmentTradeEntity> = persistentListOf(),
    val corporateActions: ImmutableList<CorporateActionEntity> = persistentListOf(),
    val brokerAccounts: ImmutableList<AccountEntity> = persistentListOf(),
    val bankAccounts: ImmutableList<AccountEntity> = persistentListOf(),
    val accountNameMap: ImmutableMap<Long, String> = persistentMapOf(),
    val realizedPnl: Double = 0.0,
    val totalDividends: Double = 0.0,
    val hasLinkedTrades: Boolean = false,
    val isLoading: Boolean = false
) {
    val totalReturn: Double
        get() = (holding?.unrealizedPnl ?: 0.0) + realizedPnl + totalDividends
}

@OptIn(ExperimentalCoroutinesApi::class)
class StockDetailViewModel(
    val symbol: String,
    private val investmentRepository: InvestmentRepository,
    accountRepository: AccountRepository,
    assetType: String? = null
) : ViewModel() {

    private val _activeSymbol = MutableStateFlow(symbol)
    private val _activeAssetType = MutableStateFlow(assetType)
    private val _userMessage = Channel<String>(Channel.BUFFERED)
    val userMessage: Flow<String> = _userMessage.receiveAsFlow()

    private val _convertedToSwingEvent = Channel<Unit>(Channel.BUFFERED)
    val convertedToSwingEvent = _convertedToSwingEvent.receiveAsFlow()

    private val _corporateActionCompletedEvent = Channel<Unit>(Channel.BUFFERED)
    val corporateActionCompletedEvent = _corporateActionCompletedEvent.receiveAsFlow()
    private val mutationGuard = SingleFlightGuard()

    private fun normalizeAssetType(raw: String?): String? =
        raw?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }

    private data class ResolvedHolding(
        val symbol: String,
        val resolvedAssetType: String?,
        val holding: AggregatedHolding?
    )

    private val resolvedHoldingFlow: Flow<ResolvedHolding> =
        combine(_activeSymbol, _activeAssetType) { activeSym, activeType ->
            activeSym to normalizeAssetType(activeType)
        }.flatMapLatest { (activeSym, normalizedActiveType) ->
            investmentRepository.observeAggregatedHoldings(
                brokerAccountId = null,
                assetTypes = listOf("EQUITY", "MUTUAL_FUND", "ETF", "CRYPTO")
            ).map { holdings ->
                val matching = holdings.filter { it.symbol.equals(activeSym, ignoreCase = true) }
                val holding = if (normalizedActiveType != null) {
                    matching.firstOrNull {
                        it.assetType.equals(
                            normalizedActiveType,
                            ignoreCase = true
                        )
                    }
                } else {
                    matching.firstOrNull { it.assetType.equals("EQUITY", ignoreCase = true) }
                        ?: matching.firstOrNull()
                }
                val resolvedType = normalizeAssetType(holding?.assetType) ?: normalizedActiveType
                ResolvedHolding(
                    symbol = activeSym,
                    resolvedAssetType = resolvedType,
                    holding = holding
                )
            }
        }.flowOn(Dispatchers.Default)
            .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), replay = 1)

    private val tradesFlow = _activeSymbol.flatMapLatest { activeSym ->
        investmentRepository.observeTradesBySymbol(activeSym)
    }.flowOn(Dispatchers.Default)

    private val resolvedSymbolAndAssetTypeFlow =
        resolvedHoldingFlow
            .map { it.symbol to it.resolvedAssetType }
            .distinctUntilChanged()

    private val corporateActionsFlow =
        resolvedSymbolAndAssetTypeFlow.flatMapLatest { (activeSym, resolvedAssetType) ->
            if (!resolvedAssetType.isNullOrBlank()) {
                investmentRepository.observeCorporateActionsBySymbolAndAssetType(
                    activeSym,
                    resolvedAssetType
                )
            } else {
                investmentRepository.observeCorporateActionsBySymbol(activeSym)
            }
        }.flowOn(Dispatchers.Default)

    private val orphanedDividendTotalFlow =
        resolvedSymbolAndAssetTypeFlow.flatMapLatest { (activeSym, resolvedAssetType) ->
            investmentRepository.observeOrphanedDividendTotalBySymbol(activeSym, resolvedAssetType)
    }.flowOn(Dispatchers.Default)

    private val allAccountsFlow = accountRepository.observeAllAccountsIncludingArchived()
        .flowOn(Dispatchers.Default)

    val uiState: StateFlow<StockDetailUiState> = combine(
        resolvedHoldingFlow,
        tradesFlow,
        corporateActionsFlow,
        orphanedDividendTotalFlow,
        allAccountsFlow
    ) { resolved, trades, corporateActions, orphanedDividendTotal, allAccounts ->
        val holding = resolved.holding
        val selectedAssetType = resolved.resolvedAssetType
        val activeAccounts = allAccounts.filter { it.isActive }
        val brokers =
            activeAccounts.filter {
                it.type == AccountType.ASSET &&
                        it.subType == AccountSubType.BROKERAGE &&
                        !it.isInternalSecurityAccount()
            }
        val banks = activeAccounts.filter {
            it.type == AccountType.ASSET && (
                    it.subType == AccountSubType.BANK ||
                            it.subType == AccountSubType.CASH
                    )
        }
        val scopedTrades = if (selectedAssetType != null) {
            trades.filter { normalizeAssetType(it.assetType) == selectedAssetType }
        } else {
            trades
        }
        val realizedPnl = scopedTrades
            .filter {
                it.tradeStatus == TradeStatus.CLOSED &&
                        (it.intentTag == IntentTag.TRADING || it.tradeType == TradeType.SELL)
            }
            .sumOf { it.netPnl }
        val actionDividends = corporateActions
            .filter { it.actionType == CorporateActionType.DIVIDEND }
            .sumOf { it.cashAmount }
        val totalDividends = actionDividends + orphanedDividendTotal
        StockDetailUiState(
            holding = holding,
            trades = scopedTrades.toImmutableList(),
            corporateActions = corporateActions.toImmutableList(),
            brokerAccounts = brokers.toImmutableList(),
            bankAccounts = banks.toImmutableList(),
            accountNameMap = allAccounts.associate { it.id to it.name }.toImmutableMap(),
            realizedPnl = realizedPnl,
            totalDividends = totalDividends,
            hasLinkedTrades = scopedTrades.isNotEmpty(),
            isLoading = false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = StockDetailUiState(isLoading = true)
    )

    fun updateLtp(newPrice: Double): Boolean {
        if (!mutationGuard.tryAcquire()) {
            _userMessage.trySend("Another operation is in progress. Please try again.")
            return false
        }
        viewModelScope.launch {
            try {
                val activeSym = _activeSymbol.value
                val currentType = _activeAssetType.value ?: uiState.value.holding?.assetType
                investmentRepository.updatePriceForSymbol(
                    symbol = activeSym,
                    newPrice = newPrice,
                    assetType = currentType
                )
                _userMessage.trySend("Updated $activeSym price to $newPrice")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to update price")
            } finally {
                mutationGuard.release()
            }
        }
        return true
    }

    fun updateHoldingDetails(
        newSymbol: String,
        newName: String,
        newAssetType: String,
        newCurrentPrice: Double,
        newAverageBuyPrice: Double?
    ): Boolean {
        if (!mutationGuard.tryAcquire()) {
            _userMessage.trySend("Another operation is in progress. Please try again.")
            return false
        }
        viewModelScope.launch {
            try {
                val oldSym = _activeSymbol.value
                val cleanNew = newSymbol.trim().uppercase()
                val originalType = _activeAssetType.value ?: uiState.value.holding?.assetType
                investmentRepository.updateHoldingDetails(
                    oldSymbol = oldSym,
                    newSymbol = cleanNew,
                    newName = newName,
                    newAssetType = newAssetType,
                    newCurrentPrice = newCurrentPrice,
                    newAverageBuyPrice = newAverageBuyPrice,
                    originalAssetType = originalType
                )
                _activeSymbol.value = cleanNew
                _activeAssetType.value = newAssetType
                _userMessage.trySend("Updated $cleanNew holding details")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to update holding")
            } finally {
                mutationGuard.release()
            }
        }
        return true
    }

    fun convertToSwingTrade(): Boolean {
        if (!mutationGuard.tryAcquire()) {
            _userMessage.trySend("Another operation is in progress. Please try again.")
            return false
        }
        viewModelScope.launch {
            try {
                val activeSym = _activeSymbol.value
                val currentType = _activeAssetType.value ?: uiState.value.holding?.assetType
                investmentRepository.convertHoldingToSwingTrade(activeSym, currentType)
                _convertedToSwingEvent.send(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to convert holding to swing trade")
            } finally {
                mutationGuard.release()
            }
        }
        return true
    }

    fun recordDividend(
        brokerAccountId: Long?,
        destinationBankAccountId: Long,
        grossAmount: Double,
        taxWithheld: Double,
        notes: String,
        actionDate: Long = System.currentTimeMillis()
    ) {
        if (!mutationGuard.tryAcquire()) return
        viewModelScope.launch {
            try {
                investmentRepository.recordDividendForSymbolWithDoubleEntry(
                    symbol = _activeSymbol.value,
                    brokerAccountId = brokerAccountId,
                    destinationBankAccountId = destinationBankAccountId,
                    grossAmount = grossAmount,
                    taxWithheld = taxWithheld,
                    dividendDate = actionDate,
                    notes = notes,
                    assetType = _activeAssetType.value
                )
                _userMessage.trySend("Dividend of $grossAmount recorded successfully.")
                _corporateActionCompletedEvent.send(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to record dividend")
            } finally {
                mutationGuard.release()
            }
        }
    }

    fun recordStockSplit(
        brokerAccountId: Long?,
        ratioNumerator: Double,
        ratioDenominator: Double,
        notes: String,
        actionDate: Long = System.currentTimeMillis()
    ) {
        if (!mutationGuard.tryAcquire()) return
        viewModelScope.launch {
            try {
                val latestTradeTs = tradesFlow.first()
                    .filter { trade ->
                        val typeMatch = _activeAssetType.value.isNullOrBlank() ||
                                trade.assetType.equals(_activeAssetType.value, ignoreCase = true)
                        val brokerMatch =
                            brokerAccountId == null || trade.accountId == brokerAccountId
                        typeMatch && brokerMatch
                    }
                    .maxOfOrNull { it.tradeTimestamp }
                if (latestTradeTs != null && actionDate < latestTradeTs) {
                    _userMessage.trySend(
                        "Cannot apply a stock split dated before the latest trade for this position."
                    )
                    return@launch
                }
                investmentRepository.recordStockSplit(
                    symbol = _activeSymbol.value,
                    brokerAccountId = brokerAccountId,
                    ratioNumerator = ratioNumerator,
                    ratioDenominator = ratioDenominator,
                    splitDate = actionDate,
                    notes = notes,
                    assetType = _activeAssetType.value
                )
                _userMessage.trySend(
                    "Stock split ${ratioNumerator.toInt()}:${ratioDenominator.toInt()} applied."
                )
                _corporateActionCompletedEvent.send(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to record stock split")
            } finally {
                mutationGuard.release()
            }
        }
    }

    fun recordBonusShares(
        brokerAccountId: Long?,
        bonusRatioNumerator: Double,
        bonusRatioDenominator: Double,
        notes: String,
        actionDate: Long = System.currentTimeMillis()
    ) {
        if (!mutationGuard.tryAcquire()) return
        viewModelScope.launch {
            try {
                val latestTradeTs = tradesFlow.first()
                    .filter { trade ->
                        val typeMatch = _activeAssetType.value.isNullOrBlank() ||
                                trade.assetType.equals(_activeAssetType.value, ignoreCase = true)
                        val brokerMatch =
                            brokerAccountId == null || trade.accountId == brokerAccountId
                        typeMatch && brokerMatch
                    }
                    .maxOfOrNull { it.tradeTimestamp }
                if (latestTradeTs != null && actionDate < latestTradeTs) {
                    _userMessage.trySend(
                        "Cannot apply a bonus issue dated before the latest trade for this position."
                    )
                    return@launch
                }
                investmentRepository.recordBonusShares(
                    symbol = _activeSymbol.value,
                    brokerAccountId = brokerAccountId,
                    bonusRatioNumerator = bonusRatioNumerator,
                    bonusRatioDenominator = bonusRatioDenominator,
                    bonusDate = actionDate,
                    notes = notes,
                    assetType = _activeAssetType.value
                )
                _userMessage.trySend(
                    "Bonus shares ${bonusRatioNumerator.toInt()}:${bonusRatioDenominator.toInt()} credited."
                )
                _corporateActionCompletedEvent.send(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to record bonus shares")
            } finally {
                mutationGuard.release()
            }
        }
    }

    companion object {
        fun Factory(
            symbol: String,
            investmentRepository: InvestmentRepository,
            accountRepository: AccountRepository,
            assetType: String? = null
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                StockDetailViewModel(symbol, investmentRepository, accountRepository, assetType)
            }
        }
    }
}
