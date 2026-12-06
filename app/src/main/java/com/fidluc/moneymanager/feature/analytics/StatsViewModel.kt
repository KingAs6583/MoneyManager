package com.fidluc.moneymanager.feature.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.core.utils.FiscalYearContext
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.database.model.LongTermSummaryTuple
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.InvestmentRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.feature.tax.engine.CapitalGainsTaxEngine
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
import kotlin.math.abs

/**
 * Sliced, memory-efficient ViewModel powering the 4-tab Stats & Analytics Hub
 * (Health, Split, Trends, Tax) with deferred WhileSubscribed(5000L) pipelines.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class StatsViewModel(
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val investmentRepository: InvestmentRepository
) : ViewModel() {

    private val _breakdownMonthOffset = MutableStateFlow(0)
    private val _breakdownDomain = MutableStateFlow(BreakdownDomain.EXPENSES)
    private val _selectedCategory = MutableStateFlow<CategoryBreakdownItem?>(null)
    private val _userMessage = MutableStateFlow<String?>(null)

    val userMessage: StateFlow<String?> = _userMessage.asStateFlow()
    val selectedCategoryState: StateFlow<CategoryBreakdownItem?> = _selectedCategory.asStateFlow()
    val breakdownDomainState: StateFlow<BreakdownDomain> = _breakdownDomain.asStateFlow()

    // --- Tab 1: Health Overview Sliced Pipeline ---

    private data class NetWorthSnapshot(
        val netWorth: Double,
        val totalAssets: Double,
        val totalLiabilities: Double,
        val liquidCash: Double
    )

    private val netWorthSnapshotFlow: Flow<NetWorthSnapshot> = combine(
        accountRepository.observeNetWorth(),
        accountRepository.observeAccountBalances(),
        accountRepository.observeTotalLiquidCash()
    ) { netWorth, balances, liquidCash ->
        val totalAssets = balances
            .filter { it.accountType == AccountType.ASSET && it.includeInNetWorth }
            .sumOf { it.currentBalance }
        val totalLiabilities = balances
            .filter { it.accountType == AccountType.LIABILITY }
            .sumOf { it.currentBalance }
        NetWorthSnapshot(netWorth, totalAssets, totalLiabilities, liquidCash)
    }.flowOn(Dispatchers.Default)

    private data class MonthComparisonSnapshot(
        val label: String,
        val lastMonthIncome: Double,
        val lastMonthExpenses: Double,
        val prevMonthIncome: Double,
        val prevMonthExpenses: Double,
        val isMtdFallback: Boolean
    )

    private val monthComparisonFlow: Flow<MonthComparisonSnapshot> = run {
        val lastClosed = StatsDateHelper.computeMonthBoundary(-1)
        val currentMtd = StatsDateHelper.computeMonthBoundary(0)
        combine(
            transactionRepository.observeCategoryIncomeBetween(
                lastClosed.startTime,
                lastClosed.endTime
            ),
            transactionRepository.observeCategorySpendingBetween(
                lastClosed.startTime,
                lastClosed.endTime
            ),
            transactionRepository.observeCategoryIncomeBetween(
                lastClosed.prevStartTime,
                lastClosed.prevEndTime
            ),
            transactionRepository.observeCategorySpendingBetween(
                lastClosed.prevStartTime,
                lastClosed.prevEndTime
            ),
            combine(
                transactionRepository.observeCategoryIncomeBetween(
                    currentMtd.startTime,
                    currentMtd.endTime
                ),
                transactionRepository.observeCategorySpendingBetween(
                    currentMtd.startTime,
                    currentMtd.endTime
                )
            ) { mtdInc, mtdExp -> mtdInc.sumOf { it.totalAmount } to mtdExp.sumOf { it.totalAmount } }
        ) { lastInc, lastExp, prevInc, prevExp, (mtdIncome, mtdExpenses) ->
            val lastIncome = lastInc.sumOf { it.totalAmount }
            val lastExpenses = lastExp.sumOf { it.totalAmount }
            val useMtd =
                lastIncome == 0.0 && lastExpenses == 0.0 && (mtdIncome > 0.0 || mtdExpenses > 0.0)
            if (useMtd) {
                MonthComparisonSnapshot(
                    label = currentMtd.label,
                    lastMonthIncome = mtdIncome,
                    lastMonthExpenses = mtdExpenses,
                    prevMonthIncome = lastIncome,
                    prevMonthExpenses = lastExpenses,
                    isMtdFallback = true
                )
            } else {
                MonthComparisonSnapshot(
                    label = lastClosed.label,
                    lastMonthIncome = lastIncome,
                    lastMonthExpenses = lastExpenses,
                    prevMonthIncome = prevInc.sumOf { it.totalAmount },
                    prevMonthExpenses = prevExp.sumOf { it.totalAmount },
                    isMtdFallback = false
                )
            }
        }
    }.flowOn(Dispatchers.Default)

    private data class TradingIntelSnapshot(
        val swingRealizedPnl: Double,
        val swingClosedTradeCount: Int,
        val longTermSummary: LongTermSummaryTuple
    )

    private val tradingIntelFlow: Flow<TradingIntelSnapshot> = combine(
        investmentRepository.observeSwingRealizedNetPnl(),
        investmentRepository.observeWinningTradesCount(),
        investmentRepository.observeLosingTradesCount(),
        investmentRepository.observeLongTermHoldingsSummary()
    ) { swingPnl, winningCount, losingCount, ltSummary ->
        TradingIntelSnapshot(
            swingRealizedPnl = swingPnl,
            swingClosedTradeCount = winningCount + losingCount,
            longTermSummary = ltSummary
        )
    }.flowOn(Dispatchers.Default)

    val overviewUiState: StateFlow<StatsOverviewUiState> = combine(
        netWorthSnapshotFlow,
        monthComparisonFlow,
        tradingIntelFlow,
        accountRepository.observeCreditCardUtilization()
    ) { nwSnapshot, monthComp, trading, creditCards ->
        val digestSaved =
            (monthComp.lastMonthIncome - monthComp.lastMonthExpenses).coerceAtLeast(0.0)
        val digestSavingsRate = if (monthComp.lastMonthIncome > 0.0) {
            ((monthComp.lastMonthIncome - monthComp.lastMonthExpenses) / monthComp.lastMonthIncome) * 100.0
        } else {
            0.0
        }
        val digestNetWorthDelta = monthComp.lastMonthIncome - monthComp.lastMonthExpenses

        val liquidCashDays = StatsHealthCalculator.computeLiquidRunwayDays(
            liquidCash = nwSnapshot.liquidCash,
            monthlyExpenses = monthComp.lastMonthExpenses
        )

        val totalCreditBalance = creditCards.sumOf { it.currentBalance.coerceAtLeast(0.0) }
        val totalCreditLimit = creditCards.sumOf { it.creditLimit }
        val creditUtilizationPct = if (totalCreditLimit > 0.0) {
            (totalCreditBalance / totalCreditLimit) * 100.0
        } else {
            0.0
        }

        val lt = trading.longTermSummary
        val cagrResult = StatsHealthCalculator.computeLongTermReturn(lt)
        val health = StatsHealthCalculator.computeHealthScore(
            savingsRate = digestSavingsRate,
            liquidCashDays = liquidCashDays,
            totalAssets = nwSnapshot.totalAssets,
            totalLiabilities = nwSnapshot.totalLiabilities,
            creditUtilizationPct = creditUtilizationPct
        )

        StatsOverviewUiState(
            netWorth = nwSnapshot.netWorth,
            totalAssets = nwSnapshot.totalAssets,
            totalLiabilities = nwSnapshot.totalLiabilities,
            liquidCash = nwSnapshot.liquidCash,
            creditCards = creditCards,
            healthScore = health.score,
            healthGrade = health.grade,
            healthStatusLabel = health.statusLabel,
            digestMonthLabel = monthComp.label,
            digestIncome = monthComp.lastMonthIncome,
            digestExpenses = monthComp.lastMonthExpenses,
            digestSaved = digestSaved,
            digestSavingsRate = digestSavingsRate,
            digestNetWorthDelta = digestNetWorthDelta,
            prevMonthIncome = monthComp.prevMonthIncome,
            prevMonthExpenses = monthComp.prevMonthExpenses,
            liquidCashDays = liquidCashDays,
            creditUtilizationPct = creditUtilizationPct,
            isMtdFallback = monthComp.isMtdFallback,
            swingRealizedPnl = trading.swingRealizedPnl,
            swingClosedTradeCount = trading.swingClosedTradeCount,
            longTermCagr = cagrResult.first,
            longTermHoldingCount = lt.holdingCount,
            longTermCostBasis = lt.totalCostBasis,
            longTermCurrentValue = lt.totalCurrentValue,
            isSimpleReturn = cagrResult.second,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = StatsOverviewUiState(isLoading = true)
    )

    // --- Tab 2: Monthly Category Breakdown Sliced Pipeline ---

    private val monthBoundaryFlow: Flow<MonthBoundary> = _breakdownMonthOffset
        .map { offset -> StatsDateHelper.computeMonthBoundary(offset) }
        .flowOn(Dispatchers.Default)

    val breakdownUiState: StateFlow<StatsBreakdownUiState> = combine(
        monthBoundaryFlow,
        _breakdownDomain
    ) { boundary, domain -> boundary to domain }
        .flatMapLatest { (boundary, domain) ->
            combine(
                transactionRepository.observeCategorySpendingBetween(
                    boundary.startTime,
                    boundary.endTime
                ),
                transactionRepository.observeCategoryIncomeBetween(
                    boundary.startTime,
                    boundary.endTime
                ),
                transactionRepository.observeCategorySpendingBetween(
                    boundary.prevStartTime,
                    boundary.prevEndTime
                ),
                transactionRepository.observeCategoryIncomeBetween(
                    boundary.prevStartTime,
                    boundary.prevEndTime
                )
            ) { currentExpenses, currentIncome, prevExpenses, prevIncome ->
                val monthlyExpenses = currentExpenses.sumOf { it.totalAmount }
                val monthlyIncome = currentIncome.sumOf { it.totalAmount }
                val daysInMonth =
                    (((boundary.endTime - boundary.startTime) / (1000L * 60 * 60 * 24)) + 1)
                        .toInt()
                        .coerceAtLeast(1)

                val currentList =
                    if (domain == BreakdownDomain.EXPENSES) currentExpenses else currentIncome
                val prevList = if (domain == BreakdownDomain.EXPENSES) prevExpenses else prevIncome
                val totalAmount =
                    if (domain == BreakdownDomain.EXPENSES) monthlyExpenses else monthlyIncome
                val items =
                    StatsHealthCalculator.buildBreakdownItems(currentList, prevList, totalAmount)

                StatsBreakdownUiState(
                    monthLabel = boundary.label,
                    dateSubtitle = boundary.dateSubtitle,
                    canGoNext = boundary.canGoNext,
                    domain = domain,
                    items = items,
                    totalAmount = totalAmount,
                    monthlyIncome = monthlyIncome,
                    monthlyExpenses = monthlyExpenses,
                    netBalance = monthlyIncome - monthlyExpenses,
                    avgDailySpend = monthlyExpenses / daysInMonth,
                    daysInMonth = daysInMonth,
                    isLoading = false
                )
            }
        }.flowOn(Dispatchers.Default).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = StatsBreakdownUiState(isLoading = true)
        )

    // --- Tab 3: 6-Month Trends Sliced Pipeline ---

    private val sixMonthSchedule: SixMonthSchedule by lazy {
        StatsDateHelper.computeSixMonthSchedule()
    }

    val trendsUiState: StateFlow<StatsTrendsUiState> = combine(
        transactionRepository.observeMonthlySpendingBetween(
            sixMonthSchedule.startTime,
            sixMonthSchedule.endTime
        ),
        transactionRepository.observeMonthlyIncomeBetween(
            sixMonthSchedule.startTime,
            sixMonthSchedule.endTime
        )
    ) { spendingTuples, incomeTuples ->
        StatsHealthCalculator.buildTrendsUiState(sixMonthSchedule, spendingTuples, incomeTuples)
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = StatsTrendsUiState(isLoading = true)
    )

    // --- Tab 4: Taxation & Fiscal Snapshot Sliced Pipeline ---

    private val fyContext = FiscalYearContext()
    private val fyRange: Pair<Long, Long> by lazy { fyContext.getFiscalYearRange() }
    private val fyLabel: String by lazy { fyContext.getFiscalYearLabel() }

    val taxUiState: StateFlow<StatsTaxSnapshotUiState> = combine(
        investmentRepository.observeTradesBetween(fyRange.first, fyRange.second),
        transactionRepository.observePrepaidTaxTotalsBetween(fyRange.first, fyRange.second)
    ) { trades, prepaidTotals ->
        val now = System.currentTimeMillis()
        val progress =
            ((now - fyRange.first).toFloat() / (fyRange.second - fyRange.first).toFloat()).coerceIn(
                0f,
                1f
            )

        val cgSummary = CapitalGainsTaxEngine.computeCapitalGains(trades)
        val estimatedTaxLiability = cgSummary.totalCapitalGainsTax
        val totalPrepaid = prepaidTotals.advanceTaxPaid + prepaidTotals.tdsWithheld
        val diff = estimatedTaxLiability - totalPrepaid
        val nextDue = StatsDateHelper.computeNextAdvanceTaxDue(now)

        StatsTaxSnapshotUiState(
            fiscalYearLabel = fyLabel,
            fiscalYearProgressPct = progress,
            stcgRealized = cgSummary.equityStcg,
            ltcgRealized = cgSummary.equityLtcg,
            estimatedTaxLiability = estimatedTaxLiability,
            advanceTaxPaid = prepaidTotals.advanceTaxPaid,
            tdsWithheld = prepaidTotals.tdsWithheld,
            totalPrepaidTax = totalPrepaid,
            isRefundDue = diff < 0.0,
            netPayableOrRefund = abs(diff),
            nextDueDateLabel = nextDue.dueDateLabel,
            daysUntilNextDue = nextDue.daysUntilDue,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = StatsTaxSnapshotUiState(isLoading = true)
    )

    val categoryDrilldownTransactions: StateFlow<List<JournalWithLegs>> = combine(
        monthBoundaryFlow,
        _selectedCategory
    ) { boundary, cat -> boundary to cat }
        .flatMapLatest { (boundary, cat) ->
            if (cat == null) {
                flowOf(emptyList())
            } else {
                transactionRepository.observeTransactionsForAccountInRange(
                    accountId = cat.categoryId,
                    startTime = boundary.startTime,
                    endTime = boundary.endTime,
                    limit = 50
                )
            }
        }.flowOn(Dispatchers.Default).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    fun previousMonth() {
        _breakdownMonthOffset.value -= 1
        _selectedCategory.value = null
    }

    fun nextMonth() {
        if (_breakdownMonthOffset.value < 0) {
            _breakdownMonthOffset.value += 1
            _selectedCategory.value = null
        }
    }

    fun setBreakdownDomain(domain: BreakdownDomain) {
        _breakdownDomain.value = domain
        _selectedCategory.value = null
    }

    fun selectCategory(item: CategoryBreakdownItem?) {
        _selectedCategory.value =
            if (_selectedCategory.value?.categoryId == item?.categoryId) null else item
    }

    fun clearCategoryFilter() {
        _selectedCategory.value = null
    }

    fun clearUserMessage() {
        _userMessage.value = null
    }

    companion object {
        @Suppress("FunctionName")
        fun Factory(
            accountRepository: AccountRepository,
            transactionRepository: TransactionRepository,
            investmentRepository: InvestmentRepository
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                StatsViewModel(
                    accountRepository = accountRepository,
                    transactionRepository = transactionRepository,
                    investmentRepository = investmentRepository
                )
            }
        }
    }
}
