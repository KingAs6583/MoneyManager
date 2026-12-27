package com.fidluc.moneymanager.feature.analytics

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.MoneyManagerDateRangeSheet
import com.fidluc.moneymanager.core.ui.components.RootHubTopBar
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.icons.ReceiptLong
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.feature.analytics.components.BreakdownTabContent
import com.fidluc.moneymanager.feature.analytics.components.CategoryTransactionSheet
import com.fidluc.moneymanager.feature.analytics.components.StatsOverviewTabContent
import com.fidluc.moneymanager.feature.analytics.components.TrendsTabContent
import kotlinx.coroutines.launch

/**
 * Dedicated 3-Tab Stats & Analytics Hub screen (Health, Split, Trends)
 * with focused per-tab ViewModels and deferred WhileSubscribed(5000L) collection.
 */
private val STATS_TABS = listOf("Health", "Split", "Trends")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    modifier: Modifier = Modifier,
    healthViewModel: StatsHealthViewModel,
    splitViewModel: StatsSplitViewModel,
    trendsViewModel: StatsTrendsViewModel,
    onNavigateToTransactionDetail: (Long) -> Unit = {},
    onNavigateToTaxAndPnl: () -> Unit = {},
    onNavigateToTradingPnL: () -> Unit = {},
    onNavigateToFinancialReports: () -> Unit = {},
    contentPadding: PaddingValues = PaddingValues()
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, healthViewModel, splitViewModel, trendsViewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                healthViewModel.refreshCurrentPeriod()
                splitViewModel.refreshCurrentPeriod()
                trendsViewModel.refreshCurrentPeriod()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val tabs = STATS_TABS
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    var rangeSheetTarget by remember { mutableStateOf<StatsRangeTarget?>(null) }
    val pendingCompareRangeA by trendsViewModel.pendingCompareRangeA.collectAsStateWithLifecycle()
    val pendingCompareRangeB by trendsViewModel.pendingCompareRangeB.collectAsStateWithLifecycle()

    AppScreenContainer(
        topBar = {
            RootHubTopBar(
                title = "Stats",
                showPrivacyToggle = true,
                actions = {
                    InfoIconButton(
                        topic = when (pagerState.currentPage) {
                            0 -> HelpTopic.STATS_OVERVIEW
                            else -> HelpTopic.STATS_BREAKDOWN
                        },
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(onClick = onNavigateToFinancialReports) {
                        Icon(
                            imageVector = Icons.Outlined.ReceiptLong,
                            contentDescription = "Financial Reports & Tax Statements"
                        )
                    }
                }
            )
        },
        snackbarHostState = snackbarHostState,
        contentPadding = contentPadding,
        modifier = modifier.fillMaxSize()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Short & Sweet 3-Tab Navigation Bar
            SecondaryTabRow(
                selectedTabIndex = pagerState.currentPage,
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.primary,
                divider = {},
                modifier = Modifier.fillMaxWidth()
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = pagerState.currentPage == index,
                        onClick = {
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(index)
                            }
                        },
                        text = {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                                fontWeight = if (pagerState.currentPage == index) FontWeight.Bold else FontWeight.Medium,
                                color = if (pagerState.currentPage == index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // HorizontalPager reading sliced states as low as possible
            HorizontalPager(
                state = pagerState,
                key = { it },
                modifier = Modifier.fillMaxSize()
            ) { page ->
                when (page) {
                    0 -> {
                        val overviewState by healthViewModel.overviewUiState.collectAsStateWithLifecycle()
                        StatsOverviewTabContent(
                            state = overviewState,
                            onSelectTrajectoryTimeframe = {
                                healthViewModel.setTrajectoryTimeframe(
                                    it
                                )
                            },
                            onNavigateToTradingPnL = onNavigateToTradingPnL,
                            onNavigateToTaxAndPnl = onNavigateToTaxAndPnl
                        )
                    }

                    1 -> {
                        val breakdownState by splitViewModel.breakdownUiState.collectAsStateWithLifecycle()
                        BreakdownTabContent(
                            state = breakdownState,
                            onPreviousMonth = { splitViewModel.previousMonth() },
                            onNextMonth = { splitViewModel.nextMonth() },
                            onSelectPreset = { splitViewModel.setSplitPeriodPreset(it) },
                            onRequestCustomRange = {
                                rangeSheetTarget = StatsRangeTarget.SPLIT_PRIMARY
                            },
                            onSelectComparisonBaseline = {
                                splitViewModel.setSplitComparisonBaseline(
                                    it
                                )
                            },
                            onRequestCustomCompRange = {
                                rangeSheetTarget = StatsRangeTarget.SPLIT_COMPARISON
                            },
                            onToggleDomain = { splitViewModel.setBreakdownDomain(it) },
                            onSelectCategory = { splitViewModel.selectCategory(it) }
                        )
                    }

                    2 -> {
                        val trendsState by trendsViewModel.trendsUiState.collectAsStateWithLifecycle()
                        val expandedDetail by trendsViewModel.expandedTrendDetail.collectAsStateWithLifecycle()
                        TrendsTabContent(
                            state = trendsState,
                            expandedDetail = expandedDetail,
                            onSelectTimeframe = { trendsViewModel.setTrendsTimeframe(it) },
                            onRequestCustomRange = {
                                rangeSheetTarget = StatsRangeTarget.TRENDS_TIMEFRAME
                            },
                            onToggleExpandPoint = { trendsViewModel.toggleExpandTrendPoint(it) },
                            onRequestCustomComparison = {
                                rangeSheetTarget = StatsRangeTarget.TRENDS_COMPARE_A
                            },
                            onRequestEditCompareA = {
                                rangeSheetTarget = StatsRangeTarget.TRENDS_COMPARE_A_ONLY
                            },
                            onRequestEditCompareB = {
                                rangeSheetTarget = StatsRangeTarget.TRENDS_COMPARE_B
                            },
                            onClearCustomComparison = { trendsViewModel.clearTrendsCustomComparison() },
                            onOpenMonthInSplit = { monthOffset ->
                                splitViewModel.setBreakdownMonthOffset(monthOffset)
                                coroutineScope.launch { pagerState.animateScrollToPage(1) }
                            }
                        )
                    }
                }
            }
        }

        // Category Drilldown Transaction History Bottom Sheet (Lazy on-demand reading without triggering Breakdown queries)
        val activeCategory by splitViewModel.selectedCategoryState.collectAsStateWithLifecycle()
        activeCategory?.let { category ->
            val activeDomain by splitViewModel.breakdownDomainState.collectAsStateWithLifecycle()
            val drilldownTransactions by splitViewModel.categoryDrilldownTransactions.collectAsStateWithLifecycle()
            val categoryTrendBars by splitViewModel.selectedCategoryTrendBars.collectAsStateWithLifecycle()
            CategoryTransactionSheet(
                category = category,
                domain = activeDomain,
                transactions = drilldownTransactions,
                trendBars = categoryTrendBars,
                onDismiss = { splitViewModel.clearCategoryFilter() },
                onNavigateToTransactionDetail = onNavigateToTransactionDetail
            )
        }

        rangeSheetTarget?.let { target ->
            val initialRange = when (target) {
                StatsRangeTarget.TRENDS_COMPARE_A_ONLY -> pendingCompareRangeA
                StatsRangeTarget.TRENDS_COMPARE_B -> pendingCompareRangeB
                else -> null
            }
            MoneyManagerDateRangeSheet(
                title = when (target) {
                    StatsRangeTarget.SPLIT_PRIMARY -> "Select Split Date Range"
                    StatsRangeTarget.SPLIT_COMPARISON -> "Select Comparison Period"
                    StatsRangeTarget.TRENDS_TIMEFRAME -> "Select Trends Date Range"
                    StatsRangeTarget.TRENDS_COMPARE_A,
                    StatsRangeTarget.TRENDS_COMPARE_A_ONLY -> "Select Period A"

                    StatsRangeTarget.TRENDS_COMPARE_B -> "Select Period B"
                },
                confirmLabel = if (target == StatsRangeTarget.TRENDS_COMPARE_A) "Next: Period B" else "Apply",
                initialStartMillis = initialRange?.first,
                initialEndMillis = initialRange?.second,
                onDismiss = {
                    rangeSheetTarget = null
                },
                onConfirm = { startMillis, endMillis ->
                    when (target) {
                        StatsRangeTarget.SPLIT_PRIMARY -> {
                            splitViewModel.setSplitCustomRange(startMillis, endMillis)
                            rangeSheetTarget = null
                        }

                        StatsRangeTarget.SPLIT_COMPARISON -> {
                            splitViewModel.setSplitComparisonBaseline(
                                baseline = ComparisonBaseline.CUSTOM,
                                customCompStart = startMillis,
                                customCompEnd = endMillis
                            )
                            rangeSheetTarget = null
                        }

                        StatsRangeTarget.TRENDS_TIMEFRAME -> {
                            trendsViewModel.setTrendsCustomRange(startMillis, endMillis)
                            rangeSheetTarget = null
                        }

                        StatsRangeTarget.TRENDS_COMPARE_A -> {
                            trendsViewModel.updatePendingCompareRangeA(startMillis, endMillis)
                            rangeSheetTarget = StatsRangeTarget.TRENDS_COMPARE_B
                        }

                        StatsRangeTarget.TRENDS_COMPARE_A_ONLY -> {
                            val newA = startMillis to endMillis
                            trendsViewModel.updatePendingCompareRangeA(newA.first, newA.second)
                            val rangeB = pendingCompareRangeB
                            if (rangeB != null) {
                                val labelA =
                                    "${
                                        DateUtils.formatDate(
                                            newA.first,
                                            "d MMM",
                                            java.util.Locale.US
                                        )
                                    }-${
                                        DateUtils.formatDate(
                                            newA.second,
                                            "d MMM",
                                            java.util.Locale.US
                                        )
                                    }"
                                val labelB =
                                    "${
                                        DateUtils.formatDate(
                                            rangeB.first,
                                            "d MMM",
                                            java.util.Locale.US
                                        )
                                    }-${
                                        DateUtils.formatDate(
                                            rangeB.second,
                                            "d MMM",
                                            java.util.Locale.US
                                        )
                                    }"
                                trendsViewModel.setTrendsCustomComparison(
                                    labelA = labelA,
                                    startA = newA.first,
                                    endA = newA.second,
                                    labelB = labelB,
                                    startB = rangeB.first,
                                    endB = rangeB.second
                                )
                            }
                            rangeSheetTarget = null
                        }

                        StatsRangeTarget.TRENDS_COMPARE_B -> {
                            val newB = startMillis to endMillis
                            trendsViewModel.updatePendingCompareRangeB(newB.first, newB.second)
                            val rangeA = pendingCompareRangeA
                            if (rangeA != null) {
                                val labelA =
                                    "${
                                        DateUtils.formatDate(
                                            rangeA.first,
                                            "d MMM",
                                            java.util.Locale.US
                                        )
                                    }-${
                                        DateUtils.formatDate(
                                            rangeA.second,
                                            "d MMM",
                                            java.util.Locale.US
                                        )
                                    }"
                                val labelB =
                                    "${
                                        DateUtils.formatDate(
                                            newB.first,
                                            "d MMM",
                                            java.util.Locale.US
                                        )
                                    }-${
                                        DateUtils.formatDate(
                                            newB.second,
                                            "d MMM",
                                            java.util.Locale.US
                                        )
                                    }"
                                trendsViewModel.setTrendsCustomComparison(
                                    labelA = labelA,
                                    startA = rangeA.first,
                                    endA = rangeA.second,
                                    labelB = labelB,
                                    startB = newB.first,
                                    endB = newB.second
                                )
                            }
                            rangeSheetTarget = null
                        }
                    }
                }
            )
        }
    }
}

private enum class StatsRangeTarget {
    SPLIT_PRIMARY,
    SPLIT_COMPARISON,
    TRENDS_TIMEFRAME,
    TRENDS_COMPARE_A,
    TRENDS_COMPARE_A_ONLY,
    TRENDS_COMPARE_B
}
