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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.RootHubTopBar
import com.fidluc.moneymanager.core.ui.icons.ReceiptLong
import com.fidluc.moneymanager.feature.analytics.components.BreakdownTabContent
import com.fidluc.moneymanager.feature.analytics.components.CategoryTransactionSheet
import com.fidluc.moneymanager.feature.analytics.components.StatsOverviewTabContent
import com.fidluc.moneymanager.feature.analytics.components.TaxSnapshotTabContent
import com.fidluc.moneymanager.feature.analytics.components.TrendsTabContent
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.launch

/**
 * Dedicated Stats & Financial Position Hub screen.
 * Rebuilt completely into a modular coordinator shell (< 140 lines):
 * - TopAppBar: Title "Stats" + universal PrivacyEye toggle + Financial Reports action button.
 * - Short & Sweet 2 Tabs:
 *   1. "Overview" (Real-time balance sheet glance: Net worth, assets, liabilities, shares P&L, total depreciation, action strips)
 *   2. "Breakdown" (Local month stepper < Previous | Month | Next >, Expenses vs Income streams, linear progress bars)
 * - Deferred StateFlow collection inside HorizontalPager pages.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    modifier: Modifier = Modifier,
    viewModel: StatsViewModel,
    onNavigateToAddTransaction: (type: String) -> Unit = {},
    onNavigateToTransactionDetail: (Long) -> Unit = {},
    onNavigateToCategoryHub: () -> Unit = {},
    onNavigateToCreateAccount: () -> Unit = {},
    onNavigateToTaxAndPnl: () -> Unit = {},
    onNavigateToTradingPnL: () -> Unit = {},
    onNavigateToFinancialReports: () -> Unit = {},
    contentPadding: PaddingValues = PaddingValues()
) {
    val userMessage by viewModel.userMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val finColors = MaterialTheme.financialColors
    val coroutineScope = rememberCoroutineScope()

    val tabs = remember { listOf("Health", "Split", "Trends", "Tax") }
    val pagerState = rememberPagerState(pageCount = { tabs.size })

    LaunchedEffect(userMessage) {
        userMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearUserMessage()
        }
    }

    AppScreenContainer(
        topBar = {
            RootHubTopBar(
                title = "Stats",
                showPrivacyToggle = true,
                actions = {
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
            // Short & Sweet 4-Tab Navigation Bar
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
                        val overviewState by viewModel.overviewUiState.collectAsStateWithLifecycle()
                        StatsOverviewTabContent(
                            state = overviewState,
                            onNavigateToTradingPnL = onNavigateToTradingPnL,
                            onNavigateToTaxAndPnl = onNavigateToTaxAndPnl
                        )
                    }

                    1 -> {
                        val breakdownState by viewModel.breakdownUiState.collectAsStateWithLifecycle()
                        BreakdownTabContent(
                            state = breakdownState,
                            onPreviousMonth = { viewModel.previousMonth() },
                            onNextMonth = { viewModel.nextMonth() },
                            onToggleDomain = { viewModel.setBreakdownDomain(it) },
                            onSelectCategory = { viewModel.selectCategory(it) }
                        )
                    }

                    2 -> {
                        val trendsState by viewModel.trendsUiState.collectAsStateWithLifecycle()
                        TrendsTabContent(state = trendsState)
                    }

                    3 -> {
                        val taxState by viewModel.taxUiState.collectAsStateWithLifecycle()
                        TaxSnapshotTabContent(
                            state = taxState,
                            onNavigateToTaxAndPnl = onNavigateToTaxAndPnl
                        )
                    }
                }
            }
        }

        // Category Drilldown Transaction History Bottom Sheet (Lazy on-demand reading)
        val breakdownState by viewModel.breakdownUiState.collectAsStateWithLifecycle()
        val activeCategory = breakdownState.selectedCategory
        if (activeCategory != null) {
            val drilldownTransactions by viewModel.categoryDrilldownTransactions.collectAsStateWithLifecycle()
            CategoryTransactionSheet(
                category = activeCategory,
                domain = breakdownState.domain,
                transactions = drilldownTransactions,
                onDismiss = { viewModel.clearCategoryFilter() },
                onNavigateToTransactionDetail = onNavigateToTransactionDetail
            )
        }
    }
}
