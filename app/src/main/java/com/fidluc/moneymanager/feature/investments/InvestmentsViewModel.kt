package com.fidluc.moneymanager.feature.investments

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.achievements.AchievementEngine
import com.fidluc.moneymanager.core.achievements.AchievementEvent
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.DepreciationScheduleEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.isInternalSecurityAccount
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.AggregatedHolding
import com.fidluc.moneymanager.data.database.model.AssetBookValueTuple
import com.fidluc.moneymanager.data.database.model.AssetCategory
import com.fidluc.moneymanager.data.database.model.AssetWithSchedules
import com.fidluc.moneymanager.data.database.model.DepreciationMethod
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.database.model.SourceType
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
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
            kotlinx.coroutines.delay(400L)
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
        val envelopes: List<EnvelopeEntity>,
        val physicalAssets: List<AssetHoldingEntity>,
        val brokerBalances: Map<Long, Double>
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
        envelopeRepository?.observeActiveEnvelopes() ?: flowOf(emptyList()),
        assetRepository.observeActiveAssets(),
        accountRepository.observeAccountBalances()
    ) { accounts, envs, physicalAssets, balances ->
        val bankAccounts = ArrayList<AccountEntity>()
        val brokerageAccounts = ArrayList<AccountEntity>()
        val loanAccounts = ArrayList<AccountEntity>()
        val assetAccounts = ArrayList<AccountEntity>()
        val balanceMap = HashMap<Long, Double>(balances.size)
        for (b in balances) {
            balanceMap[b.accountId] = b.currentBalance
        }

        for (account in accounts) {
            if (account.type == AccountType.ASSET) {
                assetAccounts.add(account)
                when (account.subType) {
                    AccountSubType.BANK, AccountSubType.CASH -> bankAccounts.add(account)
                    AccountSubType.BROKERAGE -> {
                        if (!account.isInternalSecurityAccount()) {
                            brokerageAccounts.add(account)
                        }
                    }

                    else -> {}
                }
            } else if (account.type == AccountType.LIABILITY) {
                when (account.subType) {
                    AccountSubType.LOAN, AccountSubType.CREDIT_CARD, AccountSubType.PAYABLE -> loanAccounts.add(
                        account
                    )

                    else -> {}
                }
            }
        }

        val brokerBalances = HashMap<Long, Double>(brokerageAccounts.size)
        for (b in brokerageAccounts) {
            brokerBalances[b.id] = balanceMap[b.id] ?: 0.0
        }

        AuxiliaryData(
            bankAccounts = bankAccounts,
            brokerageAccounts = brokerageAccounts,
            loanAccounts = loanAccounts,
            assetAccounts = assetAccounts,
            envelopes = envs,
            physicalAssets = physicalAssets,
            brokerBalances = brokerBalances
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
        assetFlow,
        accountRepository.observeTotalLiquidCash()
    ) { nwData, inv, ast, liquidCash ->
        val physicalInNetWorth =
            ast.assets.filter { it.includeInNetWorth }.sumOf { it.netBookValue }
        InvestmentsOverviewTabUiState(
            netWorth = nwData.netWorth,
            totalAssets = nwData.totalAssets,
            totalLiabilities = nwData.totalLiabilities,
            totalLiquidCash = liquidCash,
            totalPortfolioValue = inv.totalVal,
            capitalizedAssets = ast.assets,
            pendingDepreciationReviews = ast.pending,
            totalPhysicalAssetValue = physicalInNetWorth,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = InvestmentsOverviewTabUiState(isLoading = true)
    )

    val capitalAssetsTabUiState: StateFlow<CapitalAssetsTabUiState> = combine(
        assetRepository.observeAssetBookValues(),
        accountRepository.observeHierarchicalTree(AccountType.ASSET),
        debouncedSearchQuery
    ) { assets, assetNodes, query ->
        InvestmentsMappers.buildCapitalAssetsTabUiState(
            assets = assets,
            assetNodes = assetNodes,
            query = query
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = CapitalAssetsTabUiState(isLoading = true)
    )

    val debtsTabUiState: StateFlow<DebtsTabUiState> = combine(
        accountRepository.observeCreditCardUtilization(),
        accountRepository.observeHierarchicalTree(AccountType.LIABILITY),
        debtLoanRepository?.observeDebtLoanSummaries() ?: flowOf(emptyList()),
        debouncedSearchQuery,
        netWorthFlow
    ) { cards, liabilities, debtSummaries, query, nwData ->
        InvestmentsMappers.buildDebtsTabUiState(
            cards = cards,
            liabilities = liabilities,
            debtSummaries = debtSummaries,
            query = query,
            totalAssets = nwData.totalAssets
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

    val equityHoldingsState: StateFlow<List<AggregatedHolding>> = combine(
        portfolioTradingDelegate.equityHoldings,
        debouncedSearchQuery
    ) { holdings, query ->
        if (query.isBlank()) holdings
        else holdings.filter {
            it.symbol.contains(query, ignoreCase = true) || it.name.contains(
                query,
                ignoreCase = true
            )
        }
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    val fixedIncomeHoldingsState: StateFlow<List<AggregatedHolding>> = combine(
        portfolioTradingDelegate.fixedIncomeHoldings,
        debouncedSearchQuery
    ) { holdings, query ->
        if (query.isBlank()) holdings
        else holdings.filter {
            it.symbol.contains(query, ignoreCase = true) || it.name.contains(
                query,
                ignoreCase = true
            )
        }
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    val mutualFundsState: StateFlow<List<AggregatedHolding>> = combine(
        portfolioTradingDelegate.mutualFunds,
        debouncedSearchQuery
    ) { funds, query ->
        if (query.isBlank()) funds
        else funds.filter {
            it.symbol.contains(query, ignoreCase = true) || it.name.contains(
                query,
                ignoreCase = true
            )
        }
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    val swingTradesState: StateFlow<List<InvestmentTradeEntity>> = combine(
        portfolioTradingDelegate.swingTrades,
        debouncedSearchQuery
    ) { trades, query ->
        if (query.isBlank()) trades
        else trades.filter {
            it.symbol.contains(
                query,
                ignoreCase = true
            ) || it.companyName.contains(query, ignoreCase = true)
        }
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    val orderBookState: StateFlow<List<InvestmentTradeEntity>> = combine(
        portfolioTradingDelegate.orderBookTrades,
        debouncedSearchQuery
    ) { orders, query ->
        if (query.isBlank()) orders
        else orders.filter {
            it.symbol.contains(
                query,
                ignoreCase = true
            ) || it.companyName.contains(query, ignoreCase = true)
        }
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    fun selectBrokerFilter(brokerId: Long?) {
        portfolioTradingDelegate.selectBrokerFilter(brokerId)
    }

    fun selectPortfolioChip(chip: PortfolioChip) {
        portfolioTradingDelegate.selectPortfolioChip(chip)
    }

    val brokerAccountsState: StateFlow<List<AccountEntity>> = auxiliaryFlow
        .map { it.brokerageAccounts }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val brokerBalancesState: StateFlow<Map<Long, Double>> = auxiliaryFlow
        .map { it.brokerBalances }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyMap()
        )

    val bankAccountsState: StateFlow<List<AccountEntity>> = auxiliaryFlow
        .map { it.bankAccounts }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val auxiliaryUiState: StateFlow<InvestmentsAuxiliaryUiState> = auxiliaryFlow
        .map { aux ->
            InvestmentsAuxiliaryUiState(
                bankAccounts = aux.bankAccounts,
                brokerageAccounts = aux.brokerageAccounts,
                loanAccounts = aux.loanAccounts,
                assetAccounts = aux.assetAccounts,
                envelopes = aux.envelopes,
                physicalAssets = aux.physicalAssets,
                brokerBalances = aux.brokerBalances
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
        isOpeningBalance: Boolean = false,
        interestRate: Double = 0.0,
        maturityDate: Long? = null,
        startDate: Long = System.currentTimeMillis(),
        compoundingFrequency: String = "QUARTERLY",
        isCumulative: Boolean = true,
        faceValue: Double = 0.0,
        payoutBankAccountId: Long? = null
    ) {
        viewModelScope.launch {
            try {
                val targetBrokerAccountId = if (brokerageAccountId != null) {
                    brokerageAccountId
                } else {
                    val defaultVaultName =
                        if (assetType == "FIXED_DEPOSIT") "Term Deposit Vault" else "Demat Brokerage Vault"
                    accountRepository.createAccount(
                        name = defaultVaultName,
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
                    currentPrice = currentPrice,
                    brokerageFee = brokerageFee,
                    taxes = taxes,
                    isOpeningBalance = isOpeningBalance,
                    purchaseDate = startDate,
                    interestRate = interestRate,
                    maturityDate = maturityDate,
                    startDate = startDate,
                    compoundingFrequency = compoundingFrequency,
                    isCumulative = isCumulative,
                    faceValue = faceValue,
                    payoutBankAccountId = payoutBankAccountId
                )
                _userMessage.value = "Security $symbol added to portfolio."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to add security"
            }
        }
    }

    fun importPortfolioHoldings(
        brokerageAccountId: Long,
        rows: List<com.fidluc.moneymanager.core.data.portability.ParsedHoldingRow>,
        mode: com.fidluc.moneymanager.core.data.portability.HoldingImportMode,
        intentTag: IntentTag = IntentTag.LONG_TERM,
        isOpeningBalance: Boolean = true,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            try {
                val result = investmentRepository.importPortfolioHoldings(
                    brokerageAccountId = brokerageAccountId,
                    rows = rows,
                    mode = mode,
                    intentTag = intentTag,
                    isOpeningBalance = isOpeningBalance
                )
                _userMessage.value =
                    "Import complete: ${result.insertedCount} added, ${result.updatedCount} updated, ${result.skippedCount} skipped."
                onComplete()
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to import holdings"
            }
        }
    }

    fun liquidateFixedIncomePosition(
        positionId: Long,
        destinationBankAccountId: Long,
        finalSettlementAmount: Double,
        settlementDate: Long = System.currentTimeMillis()
    ) {
        viewModelScope.launch {
            try {
                investmentRepository.liquidateFixedIncomePosition(
                    positionId = positionId,
                    destinationBankAccountId = destinationBankAccountId,
                    finalSettlementAmount = finalSettlementAmount,
                    settlementDate = settlementDate
                )
                _userMessage.value = "Fixed income position settled and funds credited to bank."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to settle fixed income position"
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

    fun updateSecurityPriceForSymbol(symbol: String, newPrice: Double) {
        viewModelScope.launch {
            try {
                investmentRepository.updatePriceForSymbol(symbol, newPrice)
                _userMessage.value = "Updated $symbol market price to $newPrice"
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
        loanCounterpartyName: String = "",
        depreciationMethod: DepreciationMethod = DepreciationMethod.STRAIGHT_LINE,
        expectedReturnRate: Double = 0.0,
        opportunityCostRate: Double = 0.0,
        notes: String = "",
        purchaseDate: Long = System.currentTimeMillis()
    ) {
        viewModelScope.launch {
            try {
                val isNonDepreciating =
                    category == AssetCategory.GOLD || category == AssetCategory.REAL_ESTATE
                val method =
                    if (isNonDepreciating) DepreciationMethod.NONE else depreciationMethod
                val effectiveLife = if (isNonDepreciating) 0 else usefulLifeMonths

                assetRepository.capitalizeAssetWithFinancing(
                    assetName = name.trim(),
                    category = category,
                    purchaseDate = purchaseDate,
                    purchaseCost = baseCost,
                    frictionalCost = frictionalCost,
                    salvageValue = salvageValue,
                    usefulLifeMonths = effectiveLife,
                    depreciationMethod = method,
                    quantity = quantity,
                    unit = unit,
                    purity = purity,
                    reserveEnvelopeId = reserveEnvelopeId,
                    expectedReturnRate = expectedReturnRate,
                    opportunityCostRate = opportunityCostRate,
                    includeInNetWorth = includeInNetWorth,
                    notes = notes,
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

    suspend fun getAssetById(assetId: Long) = assetRepository.getAssetById(assetId)

    suspend fun getAssetByAccountId(accountId: Long) =
        assetRepository.getAssetByAccountId(accountId)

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
    ) {
        viewModelScope.launch {
            try {
                val existing = assetRepository.getAssetById(assetId) ?: return@launch
                val updated = existing.copy(
                    assetName = name.trim(),
                    category = category,
                    salvageValue = salvageValue,
                    usefulLifeMonths = usefulLifeMonths,
                    depreciationMethod = depreciationMethod,
                    quantity = quantity,
                    unit = unit,
                    purity = purity,
                    includeInNetWorth = includeInNetWorth,
                    reserveEnvelopeId = reserveEnvelopeId,
                    notes = notes.trim()
                )
                assetRepository.updateAsset(updated)
                _userMessage.value = "Asset \"$name\" updated successfully."
                onSuccess?.invoke()
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to update asset"
            }
        }
    }

    fun updateAssetMarketRate(assetId: Long, newRate: Double) {
        if (newRate <= 0.0) {
            _userMessage.value = "Market rate must be greater than zero."
            return
        }
        viewModelScope.launch {
            try {
                val existing = assetRepository.getAssetById(assetId) ?: return@launch
                assetRepository.updateAsset(existing.copy(currentMarketRate = newRate))
                _userMessage.value = "Market rate updated."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to update market rate"
            }
        }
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

    /**
     * Batch approves all due pending depreciation schedules in chronological order.
     */
    fun approveAllPendingDepreciation(schedules: List<DepreciationScheduleEntity>) {
        viewModelScope.launch {
            try {
                var count = 0
                val existingExpense = accountRepository.getAccountByName("Depreciation Expense")
                val expenseAccount = existingExpense?.id ?: accountRepository.createAccount(
                    name = "Depreciation Expense",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )

                schedules.sortedBy { it.periodIndex }.forEach { schedule ->
                    val asset = assetRepository.getAssetById(schedule.assetId) ?: return@forEach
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

                    if (asset.reserveEnvelopeId != null && envelopeRepository != null) {
                        envelopeRepository.allocateFunds(
                            envelopeId = asset.reserveEnvelopeId,
                            amount = schedule.depreciationAmount,
                            notes = "Depreciation Sinking Fund: ${asset.assetName}"
                        )
                    }
                    count++
                }
                _userMessage.value = "Successfully posted all $count pending depreciation periods."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to post all depreciation periods"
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
        notes: String = "",
        sinkingFundAssetId: Long? = null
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
            notes = notes,
            sinkingFundAssetId = sinkingFundAssetId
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
    ) {
        portfolioTradingDelegate.closeSwingTrade(
            tradeId = tradeId,
            exitPrice = exitPrice,
            exitBrokerage = exitBrokerage,
            exitStt = exitStt,
            exitOtherCharges = exitOtherCharges,
            exitTimestamp = exitTimestamp,
            destinationAccountId = destinationAccountId,
            exitQuantity = exitQuantity,
            exitExchangeCharges = exitExchangeCharges,
            exitGst = exitGst,
            exitDpCharges = exitDpCharges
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
    ) {
        when (mode) {
            TradeEntryMode.BUY_HOLDING -> recordTrade(
                brokerAccountId = brokerId,
                symbol = symbol,
                companyName = companyName,
                assetType = assetType,
                intentTag = IntentTag.LONG_TERM,
                tradeType = TradeType.BUY,
                quantity = quantity,
                price = price,
                brokerageFee = brokerage,
                stt = stt,
                stampDuty = stampDuty,
                exchangeCharges = exchangeCharges,
                gst = gst,
                dpCharges = dpCharges,
                tradeDate = System.currentTimeMillis(),
                notes = notes,
                sinkingFundAssetId = sinkingFundAssetId
            )

            TradeEntryMode.SELL_HOLDING -> recordTrade(
                brokerAccountId = brokerId,
                symbol = symbol,
                companyName = companyName,
                assetType = assetType,
                intentTag = IntentTag.LONG_TERM,
                tradeType = TradeType.SELL,
                quantity = quantity,
                price = price,
                brokerageFee = brokerage,
                stt = stt,
                stampDuty = stampDuty,
                exchangeCharges = exchangeCharges,
                gst = gst,
                dpCharges = dpCharges,
                tradeDate = System.currentTimeMillis(),
                notes = notes,
                sinkingFundAssetId = sinkingFundAssetId
            )

            TradeEntryMode.OPEN_SWING -> recordOpenSwingTrade(
                brokerAccountId = brokerId,
                symbol = symbol,
                companyName = companyName,
                quantity = quantity,
                entryPrice = price,
                brokerageFee = brokerage,
                stt = stt,
                stampDuty = stampDuty,
                exchangeCharges = exchangeCharges,
                gst = gst,
                tradeDate = System.currentTimeMillis(),
                notes = notes
            )

            TradeEntryMode.COMPLETED_SWING -> {
                val totalCharges = com.fidluc.moneymanager.core.utils.FinancialMathUtils.roundTo(
                    brokerage + stt + stampDuty + exchangeCharges + gst + dpCharges,
                    2
                )
                recordCompletedSwingTrade(
                    brokerAccountId = brokerId,
                    symbol = symbol,
                    companyName = companyName,
                    quantity = quantity,
                    entryPrice = price,
                    exitPrice = exitPrice,
                    entryTimestamp = System.currentTimeMillis() - 86400000L,
                    exitTimestamp = System.currentTimeMillis(),
                    totalCharges = totalCharges,
                    notes = notes
                )
            }
        }
        triggerAchievementCheck()
    }

    fun observeAssetMaintenanceHistory(assetId: Long): Flow<List<JournalWithLegs>> =
        transactionRepository.observeTransactionsForAsset(assetId)

    fun observeAssetWithSchedules(assetId: Long): Flow<AssetWithSchedules?> =
        assetRepository.observeAssetWithSchedules(assetId)

    fun observeSinkingFundBasket(assetId: Long) =
        assetRepository.observeSinkingFundBasket(assetId)

    fun observeSinkingFundPositions(assetId: Long) =
        assetRepository.observeSinkingFundPositions(assetId)

    fun clearMessage() {
        _userMessage.value = null
    }

    class Factory(
        private val investmentRepository: InvestmentRepository,
        private val assetRepository: AssetRepository,
        private val accountRepository: AccountRepository,
        private val transactionRepository: TransactionRepository,
        private val envelopeRepository: EnvelopeRepository? = null,
        private val debtLoanRepository: DebtLoanRepository? = null,
        private val achievementEngine: AchievementEngine? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return InvestmentsViewModel(
                investmentRepository,
                assetRepository,
                accountRepository,
                transactionRepository,
                envelopeRepository,
                debtLoanRepository,
                achievementEngine
            ) as T
        }
    }
}
