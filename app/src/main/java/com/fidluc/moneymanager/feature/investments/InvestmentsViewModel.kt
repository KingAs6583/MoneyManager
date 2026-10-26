package com.fidluc.moneymanager.feature.investments

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.AccountTreeNode
import com.fidluc.moneymanager.data.repository.AssetRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.InvestmentRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.DepreciationScheduleEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountBalanceTuple
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.AssetBookValueTuple
import com.fidluc.moneymanager.data.database.model.AssetCategory
import com.fidluc.moneymanager.data.database.model.CreditCardUtilizationTuple
import com.fidluc.moneymanager.data.database.model.DepreciationMethod
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.database.model.SourceType
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.AggregatedHolding
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.data.database.model.TradeType
import com.fidluc.moneymanager.feature.investments.PortfolioMetricsUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ViewModel managing dual-intent investment portfolio holdings (LONG_TERM vs TRADING),
 * valuations, corporate actions, and capitalized asset depreciation amortization runs.
 */
class InvestmentsViewModel(
    private val investmentRepository: InvestmentRepository,
    private val assetRepository: AssetRepository,
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val envelopeRepository: EnvelopeRepository? = null
) : ViewModel() {

    private val _userMessage = MutableStateFlow<String?>(null)
    val userMessage: StateFlow<String?> = _userMessage.asStateFlow()

    private data class InvestmentFlowData(
        val longTerm: List<InvestmentPositionEntity>,
        val trading: List<InvestmentPositionEntity>,
        val totalVal: Double,
        val pnl: Double
    )

    private data class AssetFlowData(
        val assets: List<AssetBookValueTuple>,
        val pending: List<DepreciationScheduleEntity>
    )

    private data class AuxiliaryData(
        val bankAccounts: List<AccountEntity>,
        val brokerageAccounts: List<AccountEntity>,
        val loanAccounts: List<AccountEntity>,
        val assetAccounts: List<AccountEntity>,
        val envelopes: List<EnvelopeEntity>
    )

    private val investmentFlow = combine(
        investmentRepository.observePositionsByIntent(IntentTag.LONG_TERM),
        investmentRepository.observePositionsByIntent(IntentTag.TRADING),
        investmentRepository.observeTotalPortfolioValue(),
        investmentRepository.observeTotalUnrealizedPnl()
    ) { lt, tr, totalVal, pnl ->
        InvestmentFlowData(lt, tr, totalVal, pnl)
    }

    private val assetFlow = combine(
        assetRepository.observeAssetBookValues(),
        assetRepository.observePendingDepreciation()
    ) { assets, pending ->
        AssetFlowData(assets, pending)
    }

    private val auxiliaryFlow = combine(
        accountRepository.observeAllActiveAccounts(),
        envelopeRepository?.observeActiveEnvelopes() ?: flowOf(emptyList())
    ) { accounts, envs ->
        AuxiliaryData(
            bankAccounts = accounts.filter { it.type == AccountType.ASSET && (it.subType == AccountSubType.BANK || it.subType == AccountSubType.CASH) },
            brokerageAccounts = accounts.filter { it.type == AccountType.ASSET && it.subType == AccountSubType.BROKERAGE },
            loanAccounts = accounts.filter { it.type == AccountType.LIABILITY && (it.subType == AccountSubType.LOAN || it.subType == AccountSubType.CREDIT_CARD || it.subType == AccountSubType.PAYABLE) },
            assetAccounts = accounts.filter { it.type == AccountType.ASSET },
            envelopes = envs
        )
    }

    private data class NetWorthFlowData(
        val netWorth: Double,
        val totalAssets: Double,
        val totalLiabilities: Double
    )

    private val netWorthFlow = combine(
        accountRepository.observeNetWorth(),
        accountRepository.observeAccountBalances()
    ) { nw, balances ->
        val assetSum = balances
            .filter { it.accountType == AccountType.ASSET && it.includeInNetWorth }
            .sumOf { it.currentBalance }
        val liabilitySum = balances
            .filter { it.accountType == AccountType.LIABILITY }
            .sumOf { it.currentBalance }
        NetWorthFlowData(
            netWorth = nw,
            totalAssets = assetSum,
            totalLiabilities = liabilitySum
        )
    }

    // --- Sliced Tab Flows (Option B: 1 Parent ViewModel with Isolated Tab StateFlows) ---

    val overviewTabUiState: StateFlow<InvestmentsOverviewTabUiState> = combine(
        netWorthFlow,
        investmentFlow,
        assetFlow
    ) { nwData, inv, ast ->
        InvestmentsOverviewTabUiState(
            netWorth = nwData.netWorth,
            totalAssets = nwData.totalAssets + ast.assets.filter { it.includeInNetWorth }
                .sumOf { it.netBookValue } + inv.totalVal,
            totalLiabilities = nwData.totalLiabilities,
            totalPortfolioValue = inv.totalVal,
            capitalizedAssets = ast.assets,
            pendingDepreciationReviews = ast.pending,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = InvestmentsOverviewTabUiState(isLoading = true)
    )

    val capitalAssetsTabUiState: StateFlow<CapitalAssetsTabUiState> = combine(
        assetRepository.observeAssetBookValues(),
        accountRepository.observeHierarchicalTree(AccountType.ASSET)
    ) { assets, assetNodes ->
        CapitalAssetsTabUiState(
            capitalizedAssets = assets,
            assetAccounts = assetNodes,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = CapitalAssetsTabUiState(isLoading = true)
    )

    val debtsTabUiState: StateFlow<DebtsTabUiState> = combine(
        accountRepository.observeCreditCardUtilization(),
        accountRepository.observeHierarchicalTree(AccountType.LIABILITY)
    ) { cards, liabilities ->
        DebtsTabUiState(
            creditCards = cards,
            liabilityAccounts = liabilities,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = DebtsTabUiState(isLoading = true)
    )

    // Portfolio & Trading Delegate (Extracts domain operations to eliminate God ViewModel)
    val portfolioTradingDelegate = PortfolioTradingDelegate(
        investmentRepository = investmentRepository,
        coroutineScope = viewModelScope,
        onMessage = { _userMessage.value = it }
    )

    // Discrete StateFlows (Architecture Rule #2: Granular StateFlows over bloated God objects)
    val selectedBrokerId: StateFlow<Long?> = portfolioTradingDelegate.selectedBrokerId
    val selectedPortfolioChip: StateFlow<PortfolioChip> =
        portfolioTradingDelegate.selectedPortfolioChip
    val portfolioMetricsState: StateFlow<PortfolioMetricsUiState> =
        portfolioTradingDelegate.portfolioMetrics
    val equityHoldingsState: StateFlow<List<AggregatedHolding>> =
        portfolioTradingDelegate.equityHoldings
    val mutualFundsState: StateFlow<List<AggregatedHolding>> = portfolioTradingDelegate.mutualFunds
    val swingTradesState: StateFlow<List<InvestmentTradeEntity>> =
        portfolioTradingDelegate.swingTrades
    val orderBookState: StateFlow<List<InvestmentTradeEntity>> =
        portfolioTradingDelegate.orderBookTrades

    fun selectBrokerFilter(brokerId: Long?) {
        portfolioTradingDelegate.selectBrokerFilter(brokerId)
    }

    fun selectPortfolioChip(chip: PortfolioChip) {
        portfolioTradingDelegate.selectPortfolioChip(chip)
    }

    // Typed backward-compatible flow for any external consumers
    val portfolioTabUiState: StateFlow<SecuritiesPortfolioTabUiState> = combine(
        portfolioMetricsState,
        equityHoldingsState,
        mutualFundsState,
        swingTradesState,
        orderBookState
    ) { metrics, eq, mf, swings, orders ->
        SecuritiesPortfolioTabUiState(
            selectedBrokerId = selectedBrokerId.value,
            selectedChip = selectedPortfolioChip.value,
            aggregatedHoldings = eq,
            mutualFundHoldings = mf,
            swingTrades = swings,
            orderBookTrades = orders,
            totalPortfolioValue = metrics.totalPortfolioValue,
            totalInvestedAmount = metrics.totalInvestedAmount,
            totalUnrealizedPnl = metrics.totalUnrealizedPnl,
            tradingNetPnl = metrics.tradingNetPnl,
            tradingChargesPaid = metrics.tradingChargesPaid,
            winningTradesCount = metrics.winningTradesCount,
            losingTradesCount = metrics.losingTradesCount,
            openSwingTradesCount = metrics.openSwingTradesCount,
            isLoading = metrics.isLoading
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = SecuritiesPortfolioTabUiState(isLoading = true)
    )

    val auxiliaryUiState: StateFlow<InvestmentsAuxiliaryUiState> = auxiliaryFlow
        .map { aux ->
            InvestmentsAuxiliaryUiState(
                bankAccounts = aux.bankAccounts,
                brokerageAccounts = aux.brokerageAccounts,
                loanAccounts = aux.loanAccounts,
                assetAccounts = aux.assetAccounts,
                envelopes = aux.envelopes
            )
        }.flowOn(Dispatchers.Default).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = InvestmentsAuxiliaryUiState()
        )


    fun createDefaultBrokerageAccount(name: String = "Demat Brokerage Vault") {
        viewModelScope.launch {
            try {
                accountRepository.createAccount(
                    name = name,
                    type = AccountType.ASSET,
                    subType = AccountSubType.BROKERAGE
                )
                _userMessage.value = "Brokerage Vault created successfully"
            } catch (e: Exception) {
                _userMessage.value = e.message
            }
        }
    }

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
        isOpeningBalance: Boolean = false
    ) {
        viewModelScope.launch {
            try {
                val targetBrokerAccountId = if (brokerageAccountId != null) {
                    brokerageAccountId
                } else {
                    accountRepository.createAccount(
                        name = "Brokerage (${symbol.trim().uppercase()})",
                        type = AccountType.ASSET,
                        subType = AccountSubType.BROKERAGE
                    )
                }

                investmentRepository.buySecurityFromBrokerageWallet(
                    brokerageAccountId = targetBrokerAccountId,
                    symbol = symbol,
                    name = name,
                    assetType = assetType,
                    intentTag = intentTag,
                    quantity = quantity,
                    buyPrice = buyPrice,
                    brokerageFee = brokerageFee,
                    taxes = taxes,
                    isOpeningBalance = isOpeningBalance
                )
                _userMessage.value = "Security $symbol added to portfolio."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to add security"
            }
        }
    }

    fun sellSecurityPosition(
        positionId: Long,
        sharesToSell: Double,
        sellPrice: Double,
        brokerageFee: Double = 0.0,
        taxes: Double = 0.0,
        destinationAccountId: Long,
        notes: String = ""
    ) {
        viewModelScope.launch {
            try {
                investmentRepository.sellSecurityToBrokerageWallet(
                    positionId = positionId,
                    sharesToSell = sharesToSell,
                    sellPrice = sellPrice,
                    brokerageFee = brokerageFee,
                    taxes = taxes,
                    destinationAccountId = destinationAccountId,
                    notes = notes
                )
                _userMessage.value = "Sale recorded successfully."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to sell security"
            }
        }
    }

    fun updateSecurityPrice(positionId: Long, newPrice: Double) {
        viewModelScope.launch {
            try {
                investmentRepository.updatePrice(positionId, newPrice)
                _userMessage.value = "Market price updated."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to update price"
            }
        }
    }

    /**
     * Capitalize a physical asset with financing options (Down payment + Loan)
     * and optional replacement reserve sinking fund envelope.
     */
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
        loanCounterpartyName: String = ""
    ) {
        viewModelScope.launch {
            try {
                val method = if (category == AssetCategory.GOLD) DepreciationMethod.NONE else DepreciationMethod.STRAIGHT_LINE
                val effectiveLife = if (category == AssetCategory.GOLD) 0 else usefulLifeMonths

                assetRepository.capitalizeAssetWithFinancing(
                    assetName = name.trim(),
                    category = category,
                    purchaseCost = baseCost,
                    frictionalCost = frictionalCost,
                    salvageValue = salvageValue,
                    usefulLifeMonths = effectiveLife,
                    depreciationMethod = method,
                    quantity = quantity,
                    unit = unit,
                    purity = purity,
                    reserveEnvelopeId = reserveEnvelopeId,
                    includeInNetWorth = includeInNetWorth,
                    isOpeningBalance = isOpeningBalance,
                    downPaymentAmount = downPaymentAmount,
                    downPaymentAccountId = downPaymentAccountId,
                    financedAmount = financedAmount,
                    loanAccountId = loanAccountId,
                    loanCounterpartyName = loanCounterpartyName
                )
                _userMessage.value =
                    if (category == AssetCategory.GOLD) "Bullion asset \"$name\" registered." else "Asset \"$name\" capitalized successfully."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to register asset"
            }
        }
    }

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
    ) {
        registerCapitalizedAsset(
            name = name,
            category = category,
            baseCost = baseCost,
            frictionalCost = frictionalCost,
            usefulLifeMonths = amortizationMonths,
            salvageValue = salvageValue,
            quantity = quantity,
            unit = quantityUnit,
            purity = purityKarats,
            includeInNetWorth = includeInNetWorth,
            downPaymentAmount = baseCost + frictionalCost,
            downPaymentAccountId = accountId
        )
    }

    fun disposeAsset(
        assetId: Long,
        disposalType: String = "SOLD",
        grossSalePrice: Double = 0.0,
        sellingFees: Double = 0.0,
        destinationAccountId: Long? = null,
        notes: String = ""
    ) {
        viewModelScope.launch {
            try {
                assetRepository.disposeAsset(
                    assetId = assetId,
                    disposalType = disposalType,
                    grossSalePrice = grossSalePrice,
                    sellingFees = sellingFees,
                    destinationAccountId = destinationAccountId,
                    notes = notes
                )
                _userMessage.value = "Asset disposal recorded ($disposalType)."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to record disposal"
            }
        }
    }

    /**
     * User reviews and approves monthly scheduled depreciation:
     * Posts the double-entry journal entry and automatically funds the Sinking Fund envelope if linked.
     */
    fun approveDepreciation(schedule: DepreciationScheduleEntity) {
        viewModelScope.launch {
            try {
                val existingExpense = accountRepository.getAccountByName("Depreciation Expense")
                val expenseAccount = existingExpense?.id ?: accountRepository.createAccount(
                    name = "Depreciation Expense",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )

                val asset = assetRepository.getAssetById(schedule.assetId)
                    ?: throw IllegalArgumentException("Asset not found")

                val journal = JournalEntryEntity(
                    timestamp = schedule.periodTimestamp,
                    description = "Monthly Depreciation: ${asset.assetName} (Month ${schedule.periodIndex})",
                    sourceType = SourceType.DEPRECIATION
                )

                val journalId = transactionRepository.recordExpense(
                    amount = schedule.depreciationAmount,
                    fromAccountId = asset.accountId,
                    categoryAccountId = expenseAccount,
                    description = journal.description,
                    timestamp = schedule.periodTimestamp
                )

                assetRepository.markScheduleExecuted(schedule.id, journalId)

                // If asset has a Sinking Fund Envelope linked, allocate reserve funds
                if (asset.reserveEnvelopeId != null && envelopeRepository != null) {
                    envelopeRepository.allocateFunds(
                        envelopeId = asset.reserveEnvelopeId,
                        amount = schedule.depreciationAmount,
                        notes = "Depreciation Sinking Fund: ${asset.assetName}"
                    )
                }

                _userMessage.value = "Depreciation posted for ${asset.assetName}."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to post depreciation"
            }
        }
    }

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
        notes: String = ""
    ) {
        portfolioTradingDelegate.recordTrade(
            brokerAccountId = brokerAccountId,
            symbol = symbol,
            companyName = companyName,
            assetType = assetType,
            intentTag = intentTag,
            tradeType = tradeType,
            quantity = quantity,
            price = price,
            brokerageFee = brokerageFee,
            stt = stt,
            stampDuty = stampDuty,
            exchangeCharges = exchangeCharges,
            gst = gst,
            dpCharges = dpCharges,
            tradeDate = tradeDate,
            notes = notes
        )
    }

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
    ) {
        portfolioTradingDelegate.recordOpenSwingTrade(
            brokerAccountId = brokerAccountId,
            symbol = symbol,
            companyName = companyName,
            quantity = quantity,
            entryPrice = entryPrice,
            brokerageFee = brokerageFee,
            stt = stt,
            stampDuty = stampDuty,
            exchangeCharges = exchangeCharges,
            gst = gst,
            entryTimestamp = tradeDate,
            notes = notes
        )
    }

    fun closeSwingTrade(
        tradeId: Long,
        exitPrice: Double,
        exitBrokerage: Double = 0.0,
        exitStt: Double = 0.0,
        exitOtherCharges: Double = 0.0,
        destinationAccountId: Long? = null
    ) {
        portfolioTradingDelegate.closeSwingTrade(
            tradeId = tradeId,
            exitPrice = exitPrice,
            exitBrokerage = exitBrokerage,
            exitStt = exitStt,
            exitOtherCharges = exitOtherCharges
        )
    }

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
    ) {
        portfolioTradingDelegate.recordCompletedSwingTrade(
            brokerAccountId = brokerAccountId,
            symbol = symbol,
            companyName = companyName,
            quantity = quantity,
            entryPrice = entryPrice,
            exitPrice = exitPrice,
            entryTimestamp = entryTimestamp,
            exitTimestamp = exitTimestamp,
            totalCharges = totalCharges,
            notes = notes
        )
    }

    fun observeAssetMaintenanceHistory(assetId: Long): Flow<List<JournalWithLegs>> =
        transactionRepository.observeTransactionsForAsset(assetId)

    fun clearMessage() {
        _userMessage.value = null
    }

    class Factory(
        private val investmentRepository: InvestmentRepository,
        private val assetRepository: AssetRepository,
        private val accountRepository: AccountRepository,
        private val transactionRepository: TransactionRepository,
        private val envelopeRepository: EnvelopeRepository? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return InvestmentsViewModel(
                investmentRepository,
                assetRepository,
                accountRepository,
                transactionRepository,
                envelopeRepository
            ) as T
        }
    }
}
