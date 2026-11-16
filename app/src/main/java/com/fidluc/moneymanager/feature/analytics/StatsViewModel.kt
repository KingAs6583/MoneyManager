package com.fidluc.moneymanager.feature.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.utils.FiscalYearContext
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.database.model.LongTermSummaryTuple
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.AssetRepository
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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * High-performance, anti-god-object ViewModel powering the Stats & Financial Position Hub.
 * Architected with:
 * - Tab 1 (Overview): Real-time balance-sheet position glance (Net Worth, Assets, Liabilities, Shares P&L, Total Depreciation).
 * - Tab 2 (Breakdown): Local month stepper (< Previous | Month | Next >) for periodic living expenses & income streams.
 * - Sliced memory caching via SharingStarted.WhileSubscribed(5000L).
 * - Offloads all transformations to Dispatchers.Default.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class StatsViewModel(
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val assetRepository: AssetRepository,
    private val investmentRepository: InvestmentRepository
) : ViewModel() {

    private val monthFormat = SimpleDateFormat("MMMM yyyy", Locale.US)
    private val dateSubtitleFormat = SimpleDateFormat("d MMM yyyy", Locale.US)

    // Local Month Stepper & Domain Selection for Breakdown Tab
    private val _breakdownMonthOffset = MutableStateFlow(0)
    private val _breakdownDomain = MutableStateFlow(BreakdownDomain.EXPENSES)
    private val _selectedCategory = MutableStateFlow<CategoryBreakdownItem?>(null)
    private val _userMessage = MutableStateFlow<String?>(null)

    val userMessage: StateFlow<String?> = _userMessage.asStateFlow()

    // --- Tab 1: Overview Sliced Pipeline ---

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
        NetWorthSnapshot(
            netWorth = netWorth,
            totalAssets = totalAssets,
            totalLiabilities = totalLiabilities,
            liquidCash = liquidCash
        )
    }.flowOn(Dispatchers.Default)

    private data class MonthComparisonSnapshot(
        val label: String,
        val lastMonthIncome: Double,
        val lastMonthExpenses: Double,
        val prevMonthIncome: Double,
        val prevMonthExpenses: Double
    )

    private val monthComparisonFlow: Flow<MonthComparisonSnapshot> = run {
        val boundary = computeMonthBoundary(-1)
        combine(
            transactionRepository.observeCategoryIncomeBetween(
                boundary.startTime,
                boundary.endTime
            ),
            transactionRepository.observeCategorySpendingBetween(
                boundary.startTime,
                boundary.endTime
            ),
            transactionRepository.observeCategoryIncomeBetween(
                boundary.prevStartTime,
                boundary.prevEndTime
            ),
            transactionRepository.observeCategorySpendingBetween(
                boundary.prevStartTime,
                boundary.prevEndTime
            )
        ) { lastIncome, lastExpenses, prevIncome, prevExpenses ->
            MonthComparisonSnapshot(
                label = boundary.label,
                lastMonthIncome = lastIncome.sumOf { it.totalAmount },
                lastMonthExpenses = lastExpenses.sumOf { it.totalAmount },
                prevMonthIncome = prevIncome.sumOf { it.totalAmount },
                prevMonthExpenses = prevExpenses.sumOf { it.totalAmount }
            )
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
        val liquidCash = nwSnapshot.liquidCash
        val totalAssets = nwSnapshot.totalAssets
        val totalLiabilities = nwSnapshot.totalLiabilities

        // Digest calculations
        val digestSaved =
            (monthComp.lastMonthIncome - monthComp.lastMonthExpenses).coerceAtLeast(0.0)
        val digestSavingsRate = if (monthComp.lastMonthIncome > 0.0) {
            ((monthComp.lastMonthIncome - monthComp.lastMonthExpenses) / monthComp.lastMonthIncome) * 100.0
        } else 0.0
        val digestNetWorthDelta = monthComp.lastMonthIncome - monthComp.lastMonthExpenses

        // Liquid cash days
        val dailyBurn =
            if (monthComp.lastMonthExpenses > 0.0) (monthComp.lastMonthExpenses / 30.0) else 1.0
        val liquidCashDays = (liquidCash / dailyBurn).coerceAtLeast(0.0)
        val prevDailyBurn =
            if (monthComp.prevMonthExpenses > 0.0) (monthComp.prevMonthExpenses / 30.0) else 1.0
        val prevLiquidCashDays = (liquidCash / prevDailyBurn).coerceAtLeast(0.0)

        // Credit utilization aggregate
        val totalCreditBalance = creditCards.sumOf { it.currentBalance }
        val totalCreditLimit = creditCards.sumOf { it.creditLimit }
        val creditUtilizationPct = if (totalCreditLimit > 0.0) {
            (totalCreditBalance / totalCreditLimit) * 100.0
        } else 0.0

        // Long-term CAGR calculation
        val lt = trading.longTermSummary
        val cagrResult: Pair<Double?, Boolean> =
            if (lt.holdingCount > 0 && lt.totalCostBasis > 0.0 && lt.earliestBuyDate != null && lt.earliestBuyDate > 0) {
                val holdingDays =
                    ((System.currentTimeMillis() - lt.earliestBuyDate) / (1000.0 * 60 * 60 * 24)).coerceAtLeast(
                        1.0
                    )
                val holdingYears = holdingDays / 365.25
                if (holdingYears >= 1.0) {
                    val ratio = (lt.totalCurrentValue / lt.totalCostBasis).coerceAtLeast(0.0001)
                    val cagr = (Math.pow(ratio, 1.0 / holdingYears) - 1.0) * 100.0
                    cagr to false
                } else {
                    val simpleReturn =
                        ((lt.totalCurrentValue - lt.totalCostBasis) / lt.totalCostBasis) * 100.0
                    simpleReturn to true
                }
            } else {
                null to false
            }

        // Deterministic Financial Health Score (0-100)
        // 1. Savings Rate component (0-40 pts): 40 pts for >= 40% savings rate
        val srScore = if (digestSavingsRate > 0.0) {
            (40.0 * (digestSavingsRate / 40.0).coerceIn(0.0, 1.0))
        } else 0.0

        // 2. Liquid Runway component (0-30 pts): 30 pts for >= 180 days (6 months)
        val runwayScore = 30.0 * (liquidCashDays / 180.0).coerceIn(0.0, 1.0)

        // 3. Debt & Credit Utilization component (0-30 pts)
        val debtRatio = if (totalAssets > 0.0) (totalLiabilities / totalAssets) else 0.0
        val debtScore = 15.0 * (1.0 - debtRatio).coerceIn(0.0, 1.0)
        val creditScore = if (creditUtilizationPct <= 30.0) {
            15.0
        } else {
            15.0 * (1.0 - ((creditUtilizationPct - 30.0) / 70.0)).coerceIn(0.0, 1.0)
        }

        val totalScore = (srScore + runwayScore + debtScore + creditScore).toInt().coerceIn(0, 100)
        val (grade, statusLabel) = when {
            totalScore >= 85 -> "A+" to "Exceptional"
            totalScore >= 75 -> "A" to "Excellent"
            totalScore >= 60 -> "B" to "Strong"
            totalScore >= 45 -> "C" to "Moderate"
            else -> "D" to "Needs Attention"
        }

        StatsOverviewUiState(
            netWorth = nwSnapshot.netWorth,
            totalAssets = totalAssets,
            totalLiabilities = totalLiabilities,
            liquidCash = liquidCash,
            creditCards = creditCards,
            healthScore = totalScore,
            healthGrade = grade,
            healthStatusLabel = statusLabel,
            digestMonthLabel = monthComp.label,
            digestIncome = monthComp.lastMonthIncome,
            digestExpenses = monthComp.lastMonthExpenses,
            digestSaved = digestSaved,
            digestSavingsRate = digestSavingsRate,
            digestNetWorthDelta = digestNetWorthDelta,
            prevMonthIncome = monthComp.prevMonthIncome,
            prevMonthExpenses = monthComp.prevMonthExpenses,
            liquidCashDays = liquidCashDays,
            prevLiquidCashDays = prevLiquidCashDays,
            creditUtilizationPct = creditUtilizationPct,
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

    // --- Tab 2: Monthly Breakdown Sliced Pipeline ---

    private data class MonthBoundary(
        val offset: Int,
        val startTime: Long,
        val endTime: Long,
        val label: String,
        val dateSubtitle: String,
        val prevStartTime: Long,
        val prevEndTime: Long,
        val canGoNext: Boolean
    )

    private val monthBoundaryFlow: Flow<MonthBoundary> = _breakdownMonthOffset.map { offset ->
        computeMonthBoundary(offset)
    }.flowOn(Dispatchers.Default)

    private data class BreakdownParamTuple(
        val boundary: MonthBoundary,
        val domain: BreakdownDomain,
        val selectedCat: CategoryBreakdownItem?
    )

    val breakdownUiState: StateFlow<StatsBreakdownUiState> = combine(
        monthBoundaryFlow,
        _breakdownDomain,
        _selectedCategory
    ) { boundary, domain, selectedCat ->
        BreakdownParamTuple(boundary, domain, selectedCat)
    }.flatMapLatest { (boundary, domain, selectedCat) ->
        val expensesFlow = transactionRepository.observeCategorySpendingBetween(
            boundary.startTime,
            boundary.endTime
        )
        val incomeFlow =
            transactionRepository.observeCategoryIncomeBetween(boundary.startTime, boundary.endTime)
        val prevExpensesFlow = transactionRepository.observeCategorySpendingBetween(
            boundary.prevStartTime,
            boundary.prevEndTime
        )
        val prevIncomeFlow = transactionRepository.observeCategoryIncomeBetween(
            boundary.prevStartTime,
            boundary.prevEndTime
        )

        combine(
            expensesFlow,
            incomeFlow,
            prevExpensesFlow,
            prevIncomeFlow
        ) { currentExpenses, currentIncome, prevExpenses, prevIncome ->
            val monthlyExpenses = currentExpenses.sumOf { it.totalAmount }
            val monthlyIncome = currentIncome.sumOf { it.totalAmount }
            val netBalance = monthlyIncome - monthlyExpenses
            val daysInMonth =
                (((boundary.endTime - boundary.startTime) / (1000L * 60 * 60 * 24)) + 1).toInt()
                    .coerceAtLeast(1)
            val avgDailySpend = monthlyExpenses / daysInMonth

            val currentList =
                if (domain == BreakdownDomain.EXPENSES) currentExpenses else currentIncome
            val prevList = if (domain == BreakdownDomain.EXPENSES) prevExpenses else prevIncome
            val prevMap = prevList.associateBy { it.categoryId }
            val totalAmount =
                if (domain == BreakdownDomain.EXPENSES) monthlyExpenses else monthlyIncome

            val items = currentList.map { cat ->
                val prevAmount = prevMap[cat.categoryId]?.totalAmount ?: 0.0
                val deltaPct = if (prevAmount > 0.0) {
                    ((cat.totalAmount - prevAmount) / prevAmount) * 100.0
                } else if (cat.totalAmount > 0.0 && prevAmount == 0.0) {
                    100.0
                } else 0.0

                val pct = if (totalAmount > 0.0) ((cat.totalAmount / totalAmount) * 100.0) else 0.0

                CategoryBreakdownItem(
                    categoryId = cat.categoryId,
                    categoryName = cat.categoryName,
                    totalAmount = cat.totalAmount,
                    transactionCount = cat.transactionCount,
                    percentage = pct,
                    deltaPctVsPrev = deltaPct
                )
            }.sortedByDescending { it.totalAmount }

            StatsBreakdownUiState(
                monthLabel = boundary.label,
                dateSubtitle = boundary.dateSubtitle,
                canGoNext = boundary.canGoNext,
                domain = domain,
                items = items,
                totalAmount = totalAmount,
                selectedCategory = selectedCat,
                monthlyIncome = monthlyIncome,
                monthlyExpenses = monthlyExpenses,
                netBalance = netBalance,
                avgDailySpend = avgDailySpend,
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

    private data class MonthWindow(
        val key: String,
        val label: String
    )

    private fun getSixMonthWindows(): List<MonthWindow> {
        val shortMonthFormat = SimpleDateFormat("MMM", Locale.US)
        val keyFormat = SimpleDateFormat("yyyy-MM", Locale.US)
        val list = mutableListOf<MonthWindow>()
        val cal = Calendar.getInstance()
        cal.add(Calendar.MONTH, -5)
        for (i in 0 until 6) {
            list.add(
                MonthWindow(
                    key = keyFormat.format(cal.time),
                    label = shortMonthFormat.format(cal.time)
                )
            )
            cal.add(Calendar.MONTH, 1)
        }
        return list
    }

    private val sixMonthBoundary: Pair<Long, Long> by lazy {
        val cal = Calendar.getInstance()
        cal.add(Calendar.MONTH, -5)
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val start = cal.timeInMillis

        val calEnd = Calendar.getInstance()
        calEnd.set(Calendar.DAY_OF_MONTH, calEnd.getActualMaximum(Calendar.DAY_OF_MONTH))
        calEnd.set(Calendar.HOUR_OF_DAY, 23)
        calEnd.set(Calendar.MINUTE, 59)
        calEnd.set(Calendar.SECOND, 59)
        calEnd.set(Calendar.MILLISECOND, 999)
        val end = calEnd.timeInMillis
        start to end
    }

    val trendsUiState: StateFlow<StatsTrendsUiState> = combine(
        transactionRepository.observeMonthlySpendingBetween(
            sixMonthBoundary.first,
            sixMonthBoundary.second
        ),
        transactionRepository.observeMonthlyIncomeBetween(
            sixMonthBoundary.first,
            sixMonthBoundary.second
        )
    ) { spendingTuples, incomeTuples ->
        val spendingMap = spendingTuples.associate { it.monthKey to it.total }
        val incomeMap = incomeTuples.associate { it.monthKey to it.total }
        val windows = getSixMonthWindows()

        val points = windows.map { win ->
            val inc = incomeMap[win.key] ?: 0.0
            val exp = spendingMap[win.key] ?: 0.0
            val sr = if (inc > 0.0) ((inc - exp) / inc) * 100.0 else 0.0
            MonthlyTrendPoint(
                monthLabel = win.label,
                income = inc,
                expenses = exp,
                savingsRate = sr
            )
        }

        var bestIdx = -1
        var worstIdx = -1
        var maxSr = Double.NEGATIVE_INFINITY
        var minSr = Double.POSITIVE_INFINITY

        points.forEachIndexed { idx, pt ->
            if (pt.income > 0.0 || pt.expenses > 0.0) {
                if (pt.savingsRate > maxSr) {
                    maxSr = pt.savingsRate
                    bestIdx = idx
                }
                if (pt.savingsRate < minSr) {
                    minSr = pt.savingsRate
                    worstIdx = idx
                }
            }
        }

        StatsTrendsUiState(
            trendPoints = points,
            bestSavingsMonthIndex = bestIdx,
            worstSavingsMonthIndex = worstIdx,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = StatsTrendsUiState(isLoading = true)
    )

    // --- Tab 4: Taxation & Fiscal Snapshot Sliced Pipeline ---

    private val fyContext = FiscalYearContext()

    private val fyRange: Pair<Long, Long> by lazy {
        fyContext.getFiscalYearRange()
    }

    private val fyLabel: String by lazy {
        fyContext.getFiscalYearLabel()
    }

    val taxUiState: StateFlow<StatsTaxSnapshotUiState> = combine(
        investmentRepository.observeTradesBetween(fyRange.first, fyRange.second),
        transactionRepository.observeTransactionsForDateRange(fyRange.first, fyRange.second)
    ) { trades, txs ->
        val now = System.currentTimeMillis()
        val progress =
            ((now - fyRange.first).toFloat() / (fyRange.second - fyRange.first).toFloat()).coerceIn(
                0f,
                1f
            )

        val cgSummary = CapitalGainsTaxEngine.computeCapitalGains(trades)
        val stcg = cgSummary.equityStcg
        val ltcg = cgSummary.equityLtcg

        val estimatedTaxLiability = cgSummary.totalCapitalGainsTax

        var advanceTaxPaid = 0.0
        var tdsWithheld = 0.0

        for (item in txs) {
            val desc = item.journal.description.lowercase(Locale.ROOT)
            for (leg in item.legs) {
                if (leg.entryType == EntryType.DEBIT) {
                    val notes = leg.notes.lowercase(Locale.ROOT)
                    if (leg.accountId == 8L || desc.contains("advance tax") || notes.contains("advance tax") || desc.contains(
                            "estimated tax"
                        ) || notes.contains("estimated tax") || desc.contains("challan 280")
                    ) {
                        advanceTaxPaid += leg.amount
                    } else if (leg.accountId == 9L || desc.contains("tds") || notes.contains("tds") || notes.contains(
                            "tax deducted"
                        ) || desc.contains("withholding") || notes.contains("withholding")
                    ) {
                        tdsWithheld += leg.amount
                    }
                }
            }
        }

        val totalPrepaid = advanceTaxPaid + tdsWithheld
        val diff = estimatedTaxLiability - totalPrepaid
        val isRefundDue = diff < 0.0
        val netPayableOrRefund = kotlin.math.abs(diff)

        StatsTaxSnapshotUiState(
            fiscalYearLabel = fyLabel,
            fiscalYearProgressPct = progress,
            stcgRealized = stcg,
            ltcgRealized = ltcg,
            estimatedTaxLiability = estimatedTaxLiability,
            advanceTaxPaid = advanceTaxPaid,
            tdsWithheld = tdsWithheld,
            totalPrepaidTax = totalPrepaid,
            isRefundDue = isRefundDue,
            netPayableOrRefund = netPayableOrRefund,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = StatsTaxSnapshotUiState(isLoading = true)
    )

    // Category Drilldown Transaction History (when an item is tapped in Breakdown)
    val categoryDrilldownTransactions: StateFlow<List<JournalWithLegs>> = combine(
        monthBoundaryFlow,
        _selectedCategory
    ) { boundary, cat ->
        boundary to cat
    }.flatMapLatest { (boundary, cat) ->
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

    // --- User Actions ---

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

    // --- Private Calculation Helpers ---

    private fun computeMonthBoundary(offset: Int): MonthBoundary {
        val calendar = Calendar.getInstance()
        calendar.add(Calendar.MONTH, offset)
        calendar.set(Calendar.DAY_OF_MONTH, 1)
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)

        val start = calendar.timeInMillis
        val label = monthFormat.format(calendar.time)

        calendar.add(Calendar.MONTH, 1)
        val end = calendar.timeInMillis - 1
        val dateSub = "${dateSubtitleFormat.format(start)} - ${dateSubtitleFormat.format(end)}"

        val prevCal = (calendar.clone() as Calendar).apply {
            add(Calendar.MONTH, -2)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val prevStart = prevCal.timeInMillis
        prevCal.add(Calendar.MONTH, 1)
        val prevEnd = prevCal.timeInMillis - 1

        val canGoNext = offset < 0

        return MonthBoundary(
            offset = offset,
            startTime = start,
            endTime = end,
            label = label,
            dateSubtitle = dateSub,
            prevStartTime = prevStart,
            prevEndTime = prevEnd,
            canGoNext = canGoNext
        )
    }

    class Factory(
        private val accountRepository: AccountRepository,
        private val transactionRepository: TransactionRepository,
        private val assetRepository: AssetRepository,
        private val investmentRepository: InvestmentRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return StatsViewModel(
                accountRepository = accountRepository,
                transactionRepository = transactionRepository,
                assetRepository = assetRepository,
                investmentRepository = investmentRepository
            ) as T
        }
    }
}
