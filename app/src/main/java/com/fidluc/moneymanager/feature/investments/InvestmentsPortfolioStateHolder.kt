package com.fidluc.moneymanager.feature.investments

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.DepreciationScheduleEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.entity.isInternalSecurityAccount
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.AggregatedHolding
import com.fidluc.moneymanager.data.database.model.AssetBookValueTuple
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.AssetRepository
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.InvestmentRepository
import com.fidluc.moneymanager.feature.investments.trading.PortfolioTradingDelegate
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn

/**
 * Isolates reactive portfolio, net-worth, asset, and debt StateFlow pipelines
 * from [InvestmentsViewModel] to keep the ViewModel focused and under 400 lines.
 */
internal class InvestmentsPortfolioStateHolder(
    investmentRepository: InvestmentRepository,
    assetRepository: AssetRepository,
    accountRepository: AccountRepository,
    envelopeRepository: EnvelopeRepository?,
    debtLoanRepository: DebtLoanRepository?,
    portfolioTradingDelegate: PortfolioTradingDelegate,
    assetsQuery: Flow<String>,
    debtsQuery: Flow<String>,
    portfolioQuery: Flow<String>,
    scope: CoroutineScope
) {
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

    private data class NetWorthFlowData(
        val netWorth: Double,
        val totalAssets: Double,
        val totalLiabilities: Double
    )

    private val accountBalancesFlow = accountRepository.observeAccountBalances()
        .shareIn(
            scope = scope,
            started = SharingStarted.WhileSubscribed(5000L),
            replay = 1
        )

    private val assetBookValuesFlow = assetRepository.observeAssetBookValues()
        .shareIn(
            scope = scope,
            started = SharingStarted.WhileSubscribed(5000L),
            replay = 1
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
        assetBookValuesFlow,
        assetRepository.observePendingDepreciation()
    ) { assets, pending ->
        AssetFlowData(assets, pending)
    }

    private val auxiliaryFlow = combine(
        accountRepository.observeAllActiveAccounts(),
        envelopeRepository?.observeActiveEnvelopes() ?: flowOf(emptyList()),
        assetRepository.observeActiveAssets(),
        accountBalancesFlow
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
                        if (!account.isInternalSecurityAccount()) brokerageAccounts.add(account)
                    }

                    else -> {}
                }
            } else if (account.type == AccountType.LIABILITY) {
                when (account.subType) {
                    AccountSubType.LOAN, AccountSubType.CREDIT_CARD, AccountSubType.PAYABLE -> {
                        loanAccounts.add(account)
                    }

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

    private val netWorthFlow = combine(
        accountRepository.observeNetWorth(),
        accountBalancesFlow
    ) { nw, balances ->
        val assetSum = balances
            .filter { it.accountType == AccountType.ASSET && it.includeInNetWorth }
            .sumOf { it.currentBalance }
        val liabilitySum = balances
            .filter { it.accountType == AccountType.LIABILITY && it.includeInNetWorth }
            .sumOf { it.currentBalance }
        NetWorthFlowData(netWorth = nw, totalAssets = assetSum, totalLiabilities = liabilitySum)
    }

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
            capitalizedAssets = ast.assets.toImmutableList(),
            pendingDepreciationReviews = ast.pending.toImmutableList(),
            totalPhysicalAssetValue = physicalInNetWorth,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = scope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = InvestmentsOverviewTabUiState(isLoading = true)
    )

    val capitalAssetsTabUiState: StateFlow<CapitalAssetsTabUiState> = combine(
        assetBookValuesFlow,
        assetRepository.observeDisposedAssets(),
        accountRepository.observeHierarchicalTree(AccountType.ASSET),
        assetsQuery
    ) { assets, disposedAssets, assetNodes, query ->
        InvestmentsMappers.buildCapitalAssetsTabUiState(
            assets = assets,
            assetNodes = assetNodes,
            query = query,
            disposedAssets = disposedAssets
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = scope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = CapitalAssetsTabUiState(isLoading = true)
    )

    private val localDayFlow: Flow<Long> = flow {
        while (true) {
            val now = System.currentTimeMillis()
            val startOfToday = com.fidluc.moneymanager.core.utils.DateUtils.startOfTodayMillis()
            emit(startOfToday)
            val cal = java.util.Calendar.getInstance().apply {
                timeInMillis = startOfToday
                add(java.util.Calendar.DAY_OF_YEAR, 1)
            }
            val delayMs = (cal.timeInMillis - now).coerceAtLeast(1_000L)
            delay(delayMs)
        }
    }.distinctUntilChanged()

    val debtsTabUiState: StateFlow<DebtsTabUiState> = combine(
        combine(
            accountRepository.observeCreditCardUtilization(),
            accountRepository.observeHierarchicalTree(AccountType.LIABILITY),
            debtLoanRepository?.observeDebtLoanSummaries() ?: flowOf(emptyList()),
            ::Triple
        ),
        debtsQuery,
        netWorthFlow,
        localDayFlow
    ) { (cards, liabilities, debtSummaries), query, nwData, localDayMillis ->
        InvestmentsMappers.buildDebtsTabUiState(
            cards = cards,
            liabilities = liabilities,
            debtSummaries = debtSummaries,
            query = query,
            totalAssets = nwData.totalAssets,
            nowMillis = localDayMillis
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = scope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = DebtsTabUiState(isLoading = true)
    )

    val equityHoldingsState: StateFlow<List<AggregatedHolding>> = combine(
        portfolioTradingDelegate.equityHoldings,
        portfolioQuery
    ) { holdings, query -> filterHoldings(holdings, query) }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val fixedIncomeHoldingsState: StateFlow<List<AggregatedHolding>> = combine(
        portfolioTradingDelegate.fixedIncomeHoldings,
        portfolioQuery
    ) { holdings, query -> filterHoldings(holdings, query) }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val mutualFundsState: StateFlow<List<AggregatedHolding>> = combine(
        portfolioTradingDelegate.mutualFunds,
        portfolioQuery
    ) { funds, query -> filterHoldings(funds, query) }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val swingTradesState: StateFlow<List<InvestmentTradeEntity>> = combine(
        portfolioTradingDelegate.swingTrades,
        portfolioQuery
    ) { trades, query -> filterTrades(trades, query) }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val orderBookState: StateFlow<List<InvestmentTradeEntity>> = combine(
        portfolioTradingDelegate.orderBookTrades,
        portfolioQuery
    ) { orders, query -> filterTrades(orders, query) }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val brokerAccountsState: StateFlow<List<AccountEntity>> = auxiliaryFlow
        .map { it.brokerageAccounts }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val brokerBalancesState: StateFlow<Map<Long, Double>> = auxiliaryFlow
        .map { it.brokerBalances }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.WhileSubscribed(5000L), emptyMap())

    val bankAccountsState: StateFlow<List<AccountEntity>> = auxiliaryFlow
        .map { it.bankAccounts }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val auxiliaryUiState: StateFlow<InvestmentsAuxiliaryUiState> = auxiliaryFlow
        .map { aux ->
            InvestmentsAuxiliaryUiState(
                bankAccounts = aux.bankAccounts.toImmutableList(),
                brokerageAccounts = aux.brokerageAccounts.toImmutableList(),
                loanAccounts = aux.loanAccounts.toImmutableList(),
                assetAccounts = aux.assetAccounts.toImmutableList(),
                envelopes = aux.envelopes.toImmutableList(),
                physicalAssets = aux.physicalAssets.toImmutableList(),
                brokerBalances = aux.brokerBalances.toImmutableMap()
            )
        }.flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.WhileSubscribed(5000L), InvestmentsAuxiliaryUiState())

    private fun filterHoldings(
        holdings: List<AggregatedHolding>,
        query: String
    ): List<AggregatedHolding> = if (query.isBlank()) holdings else holdings.filter {
        it.symbol.contains(query, ignoreCase = true) || it.name.contains(query, ignoreCase = true)
    }

    private fun filterTrades(
        trades: List<InvestmentTradeEntity>,
        query: String
    ): List<InvestmentTradeEntity> = if (query.isBlank()) trades else trades.filter {
        it.symbol.contains(query, ignoreCase = true) ||
                it.companyName.contains(query, ignoreCase = true)
    }
}
