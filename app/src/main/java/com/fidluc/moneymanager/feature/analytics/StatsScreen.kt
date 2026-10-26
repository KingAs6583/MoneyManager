package com.fidluc.moneymanager.feature.analytics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.charts.CanvasPieSlice
import com.fidluc.moneymanager.core.ui.charts.CustomCanvasPieChart
import com.fidluc.moneymanager.core.ui.charts.OceanWaveChartCard
import com.fidluc.moneymanager.core.ui.charts.WavePoint
import com.fidluc.moneymanager.core.ui.components.AccountAvatar
import com.fidluc.moneymanager.core.ui.components.EnvelopeSummaryCard
import com.fidluc.moneymanager.core.ui.components.FinancialListItem
import com.fidluc.moneymanager.core.ui.components.StatCard
import com.fidluc.moneymanager.core.ui.privacy.FinancialPrivacyFormatter
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.database.model.CategorySpendingTuple
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Dedicated Stats & Central Charting Hub screen featuring:
 * - Standard M3 TopAppBar ("Stats & Analytics")
 * - Non-overflowing 3-chip period filter ([ Month | Quarter | FY 2025-26 ])
 * - Integrated Core Chart Components (CustomCanvasPieChart & OceanWaveChartCard)
 * - Period comparison deltas (▲ +8% vs prev, ▼ -5% vs prev)
 * - Category breakdown toggle pill ([ Expenses | Income Sources ])
 */
@OptIn(ExperimentalMaterial3Api::class)
@Suppress("UnusedMaterial3ScaffoldPaddingParameter")
@Composable
fun DashboardScreen(
    viewModel: StatsViewModel,
    onNavigateToAddTransaction: (type: String) -> Unit = {},
    onNavigateToTransactionDetail: (Long) -> Unit = {},
    onNavigateToCategoryHub: () -> Unit = {},
    onNavigateToCreateAccount: () -> Unit = {},
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues()
) {
    val kpiState by viewModel.kpiUiState.collectAsStateWithLifecycle()
    val userMessage by viewModel.userMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val finColors = MaterialTheme.financialColors

    val tabs = listOf("Cash Flow", "Spending & Income", "Envelopes")
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(userMessage) {
        userMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearUserMessage()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Stats & Analytics",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    top = innerPadding.calculateTopPadding(),
                    bottom = contentPadding.calculateBottomPadding()
                )
        ) {
            // Header: Time Period Filter Chips (Clean 3 Chips: Month, Quarter, Year/FY)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp)
            ) {
                // Time Range Filter Chips (Non-Overflowing)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val activeRanges =
                        listOf(StatsTimeRange.MONTH, StatsTimeRange.QUARTER, StatsTimeRange.YEAR)
                    activeRanges.forEach { range ->
                        val isSelected = kpiState.selectedTimeRange == range
                        val chipLabel = when (range) {
                            StatsTimeRange.MONTH -> "Month"
                            StatsTimeRange.QUARTER -> "Quarter"
                            StatsTimeRange.YEAR -> {
                                if (kpiState.fiscalYearStartMonth.uppercase() == "APRIL") "FY 2025-26" else "Year"
                            }

                            else -> "Period"
                        }

                        FilterChip(
                            selected = isSelected,
                            onClick = { viewModel.selectTimeRange(range) },
                            label = {
                                Text(
                                    text = chipLabel,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = finColors.walletBlue.copy(alpha = 0.2f),
                                selectedLabelColor = finColors.walletBlue
                            ),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Previous / Next Period Navigation Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { viewModel.previousPeriod() },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Previous",
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Text(
                        text = kpiState.rangeLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    IconButton(
                        onClick = { viewModel.nextPeriod() },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Next",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

                Spacer(modifier = Modifier.height(4.dp))

                // SecondaryTabRow: Cash Flow, Spending & Income, Envelopes
                SecondaryTabRow(
                    selectedTabIndex = pagerState.currentPage,
                    containerColor = Color.Transparent,
                    contentColor = finColors.walletBlue,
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
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (pagerState.currentPage == index) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = if (pagerState.currentPage == index) finColors.walletBlue else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Content Pages
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    when (page) {
                        0 -> {
                            val kpiState by viewModel.kpiUiState.collectAsStateWithLifecycle()
                            val chartState by viewModel.chartUiState.collectAsStateWithLifecycle()
                            CashFlowTabContent(kpiState = kpiState, chartState = chartState)
                        }

                        1 -> {
                            val breakdownState by viewModel.categoryBreakdownUiState.collectAsStateWithLifecycle()
                            val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
                            val categoryTransactions by viewModel.filteredCategoryTransactions.collectAsStateWithLifecycle()
                            SpendingTabContent(
                                state = breakdownState,
                                selectedCategory = selectedCategory,
                                categoryTransactions = categoryTransactions,
                                onToggleMode = { viewModel.setCategoryBreakdownMode(it) },
                                onSelectCategory = { viewModel.selectCategory(it) },
                                onClearCategoryFilter = { viewModel.clearCategoryFilter() },
                                onNavigateToTransactionDetail = onNavigateToTransactionDetail
                            )
                        }

                        2 -> {
                            val envelopesState by viewModel.envelopeBalancesUiState.collectAsStateWithLifecycle()
                            EnvelopesTabContent(state = envelopesState)
                        }
                    }
                }
        }
    }
}

@Composable
private fun CashFlowTabContent(
    kpiState: StatsKpiUiState,
    chartState: StatsChartUiState
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // StatCards Row 1: Inflow vs Outflow with Period Comparison Deltas
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                val inflowDeltaStr = when {
                    kpiState.inflowDeltaPct > 0 -> String.format(
                        java.util.Locale.US,
                        "▲ +%.1f%% vs prev",
                        kpiState.inflowDeltaPct
                    )

                    kpiState.inflowDeltaPct < 0 -> String.format(
                        java.util.Locale.US,
                        "▼ %.1f%% vs prev",
                        kpiState.inflowDeltaPct
                    )
                    else -> "No change vs prev"
                }

                val outflowDeltaStr = when {
                    kpiState.outflowDeltaPct > 0 -> String.format(
                        java.util.Locale.US,
                        "▲ +%.1f%% vs prev",
                        kpiState.outflowDeltaPct
                    )

                    kpiState.outflowDeltaPct < 0 -> String.format(
                        java.util.Locale.US,
                        "▼ %.1f%% vs prev",
                        kpiState.outflowDeltaPct
                    )
                    else -> "No change vs prev"
                }

                StatCard(
                    title = "Total Inflow",
                    value = formatter.format(kpiState.totalIncome),
                    unit = inflowDeltaStr,
                    containerColor = finColors.income.copy(alpha = 0.12f),
                    contentColor = finColors.income,
                    modifier = Modifier.weight(1f)
                )

                StatCard(
                    title = "Total Outflow",
                    value = formatter.format(kpiState.totalExpense),
                    unit = outflowDeltaStr,
                    containerColor = finColors.expense.copy(alpha = 0.12f),
                    contentColor = finColors.expense,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // StatCards Row 2: Net Savings & Savings Rate
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                StatCard(
                    title = "Net Savings",
                    value = formatter.format(kpiState.netSavings),
                    containerColor = if (kpiState.netSavings >= 0.0) finColors.income.copy(alpha = 0.12f) else finColors.expense.copy(
                        alpha = 0.12f
                    ),
                    contentColor = if (kpiState.netSavings >= 0.0) finColors.income else finColors.expense,
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    title = "Savings Rate",
                    value = String.format(java.util.Locale.US, "%.1f%%", kpiState.savingsRate),
                    containerColor = finColors.walletBlue.copy(alpha = 0.12f),
                    contentColor = finColors.walletBlue,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Integrated Core UI Ocean Wave Trend Chart
        item {
            val wavePoints = remember(chartState.dailyCashFlow) {
                if (chartState.dailyCashFlow.isEmpty()) {
                    listOf(WavePoint("Day 1", 0f), WavePoint("Day 2", 0f))
                } else {
                    chartState.dailyCashFlow.map { flow ->
                        val dayLabel = flow.dateKey.takeLast(2)
                        WavePoint(dayLabel, flow.incomeAmount.toFloat())
                    }
                }
            }

            OceanWaveChartCard(
                title = "Cash Flow Trend Wave",
                subtitle = "Drag across wave to scrub live daily cash flow",
                points = wavePoints,
                primaryWaveColor = finColors.income,
                secondaryWaveColor = finColors.walletBlue,
                chartHeight = 180.dp,
                unitSuffix = "₹",
                modifier = Modifier.fillMaxWidth()
            )
        }

        item { Spacer(modifier = Modifier.height(80.dp)) }
    }
}

@Composable
private fun SpendingTabContent(
    state: StatsCategoryBreakdownUiState,
    selectedCategory: CategorySpendingTuple?,
    categoryTransactions: List<JournalWithLegs>,
    onToggleMode: (CategoryBreakdownMode) -> Unit,
    onSelectCategory: (CategorySpendingTuple?) -> Unit,
    onClearCategoryFilter: () -> Unit,
    onNavigateToTransactionDetail: (Long) -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    val isExpenseMode = state.categoryBreakdownMode == CategoryBreakdownMode.EXPENSES
    val activeList = if (isExpenseMode) state.categorySpending else state.categoryIncome
    val totalAmount = if (isExpenseMode) state.totalExpense else state.totalIncome

    val sliceColors = listOf(
        finColors.rose,
        finColors.walletBlue,
        finColors.gold,
        finColors.income,
        Color(0xFF8B5CF6),
        Color(0xFFEC4899),
        Color(0xFF06B6D4)
    )

    val pieSlices = remember(activeList) {
        activeList.mapIndexed { idx, cat ->
            CanvasPieSlice(
                label = cat.categoryName,
                value = cat.totalAmount.toFloat(),
                color = sliceColors[idx % sliceColors.size]
            )
        }
    }

    val selectedCategoryIndex = remember(activeList, selectedCategory) {
        val idx = activeList.indexOfFirst { it.categoryId == selectedCategory?.categoryId }
        if (idx >= 0) idx else null
    }

    val dateFormat = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Toggle Pill: [ Expenses | Income Sources ]
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        RoundedCornerShape(12.dp)
                    )
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isExpenseMode) finColors.expense.copy(alpha = 0.2f) else Color.Transparent,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onToggleMode(CategoryBreakdownMode.EXPENSES) }
                ) {
                    Box(modifier = Modifier.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Expenses Breakdown",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isExpenseMode) finColors.expense else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (!isExpenseMode) finColors.income.copy(alpha = 0.2f) else Color.Transparent,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onToggleMode(CategoryBreakdownMode.INCOME) }
                ) {
                    Box(modifier = Modifier.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Income Sources",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (!isExpenseMode) finColors.income else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Integrated Native Donut Chart with two-way selection hook
        if (pieSlices.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (isExpenseMode) "EXPENSE CATEGORY DONUT CHART" else "INCOME STREAM DONUT CHART",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isExpenseMode) finColors.expense else finColors.income,
                            letterSpacing = 1.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        CustomCanvasPieChart(
                            slices = pieSlices,
                            isDonut = true,
                            showLeaderLines = false,
                            showLegend = true,
                            selectedSliceIndex = selectedCategoryIndex,
                            onSliceSelected = { _, index ->
                                val cat = index?.let { activeList.getOrNull(it) }
                                onSelectCategory(cat)
                            },
                            modifier = Modifier.height(200.dp)
                        )
                    }
                }
            }
        }

        // Summary StatCards
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                StatCard(
                    title = if (isExpenseMode) "Total Spent" else "Total Income",
                    value = formatter.format(totalAmount),
                    containerColor = if (isExpenseMode) finColors.expense.copy(alpha = 0.12f) else finColors.income.copy(alpha = 0.12f),
                    contentColor = if (isExpenseMode) finColors.expense else finColors.income,
                    modifier = Modifier.weight(1f)
                )
                val topCat = activeList.maxByOrNull { it.totalAmount }
                StatCard(
                    title = if (isExpenseMode) "Top Category" else "Primary Source",
                    value = topCat?.categoryName ?: "N/A",
                    containerColor = finColors.gold.copy(alpha = 0.12f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Category / Drilldown Header Row with Clear Chip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (selectedCategory != null) {
                        "TRANSACTIONS: ${selectedCategory.categoryName.uppercase()}"
                    } else if (isExpenseMode) {
                        "EXPENSE CATEGORY BREAKDOWN"
                    } else {
                        "INCOME SOURCES BREAKDOWN"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (isExpenseMode) finColors.expense else finColors.income,
                    letterSpacing = 1.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                if (selectedCategory != null) {
                    FilterChip(
                        selected = true,
                        onClick = onClearCategoryFilter,
                        label = {
                            Text(
                                text = "${selectedCategory.categoryName} \u2715",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = finColors.walletBlue.copy(alpha = 0.16f),
                            selectedLabelColor = finColors.walletBlue
                        )
                    )
                }
            }
        }

        // Content: Filtered transactions OR category breakdown cards
        if (selectedCategory != null) {
            if (categoryTransactions.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No recorded transactions for ${selectedCategory.categoryName} in this period.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(categoryTransactions, key = { "cat_tx_${it.journal.id}" }) { item ->
                    val primaryLeg =
                        item.legs.firstOrNull { it.accountId == selectedCategory.categoryId }
                            ?: item.legs.firstOrNull()
                    val legAmount = primaryLeg?.amount ?: 0.0

                    FinancialListItem(
                        title = item.journal.description.ifBlank { selectedCategory.categoryName },
                        subtitle = dateFormat.format(Date(item.journal.timestamp)),
                        amountText = formatter.format(legAmount),
                        amountColor = if (isExpenseMode) finColors.expense else finColors.income,
                        leadingIconSlot = {
                            AccountAvatar(
                                name = selectedCategory.categoryName,
                                size = 36.dp
                            )
                        },
                        onClick = { onNavigateToTransactionDetail(item.journal.id) }
                    )
                }
            }
        } else if (activeList.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isExpenseMode) "No spending recorded for this period." else "No income streams recorded for this period.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(activeList, key = { "cat_${it.categoryId}" }) { cat ->
                val percentage = if (totalAmount > 0.0) ((cat.totalAmount / totalAmount) * 100.0) else 0.0

                FinancialListItem(
                    title = cat.categoryName,
                    subtitle = "${cat.transactionCount} transactions (tap to filter)",
                    amountText = formatter.format(cat.totalAmount),
                    amountColor = if (isExpenseMode) finColors.expense else finColors.income,
                    leadingIconSlot = { AccountAvatar(name = cat.categoryName, size = 36.dp) },
                    onClick = { onSelectCategory(cat) },
                    expandedContentSlot = {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                Text(
                                    text = String.format(java.util.Locale.US, "%.1f%%", percentage),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { (percentage / 100.0).toFloat().coerceIn(0f, 1f) },
                                color = if (isExpenseMode) finColors.expense else finColors.income,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                            )
                        }
                    }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(80.dp)) }
    }
}

@Composable
private fun EnvelopesTabContent(state: StatsEnvelopesUiState) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Text(
                text = "VIRTUAL BUDGET ENVELOPE PERFORMANCE",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = finColors.income,
                letterSpacing = 1.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (state.envelopeBalances.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No active virtual budget envelopes configured.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(state.envelopeBalances, key = { "env_${it.envelopeId}" }) { env ->
                EnvelopeSummaryCard(envelope = env)
            }
        }

        item { Spacer(modifier = Modifier.height(80.dp)) }
    }
}
