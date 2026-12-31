package com.fidluc.moneymanager.feature.investments

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.feature.investments.capitalassets.InvestmentsAssetsTab
import com.fidluc.moneymanager.feature.investments.components.InvestmentsDebtsTab
import com.fidluc.moneymanager.feature.investments.components.InvestmentsOverviewTab
import com.fidluc.moneymanager.feature.investments.components.InvestmentsSpeedDialFab
import com.fidluc.moneymanager.feature.investments.components.InvestmentsTopBar
import com.fidluc.moneymanager.feature.investments.portfolio.InvestmentsPortfolioTab
import kotlinx.coroutines.launch

/**
 * Assets & Net Worth screen:
 * - Modular TopAppBar (Search, Universal Privacy Eye toggle, Trading History shortcut)
 * - Clean Sub-Tabs: [ Overview | Assets | Debts | Securities ]
 * - Modular Contextual SpeedDial FAB
 * - Sliced and reactive Tab content
 */
private val INVESTMENT_TABS = listOf("Overview", "Assets", "Debts", "Invest")

@Composable
fun InvestmentsScreen(
    modifier: Modifier = Modifier,
    viewModel: InvestmentsViewModel,
    initialTab: Int = 0,
    onNavigateToAddMaintenance: (assetId: Long) -> Unit = {},
    onNavigateToAssetHistory: (assetId: Long) -> Unit = {},
    onNavigateToLiquidateAsset: (assetId: Long) -> Unit = {},
    onNavigateToAccountDetail: (accountId: Long) -> Unit = {},
    onNavigateToAddAsset: () -> Unit = {},
    onNavigateToEditAsset: (assetId: Long) -> Unit = {},
    onNavigateToAddSecurity: () -> Unit = {},
    onNavigateToRecordTrade: (assetType: String, symbol: String, companyName: String, price: Double?) -> Unit = { _, _, _, _ -> },
    onNavigateToEditTrade: ((tradeId: Long) -> Unit)? = null,
    onNavigateToDebtDetail: (debtId: Long) -> Unit = {},
    onNavigateToCreateDebtLoan: (initialType: String) -> Unit = {},
    onNavigateToStockDetail: (symbol: String, assetType: String?) -> Unit = { _, _ -> },
    onNavigateToTradingPnL: () -> Unit = {},
    onNavigateToImportPortfolio: () -> Unit = {},
    onNavigateToCloseSwingTrade: (tradeId: Long) -> Unit = {},
    onNavigateToContractNote: (tradeId: Long) -> Unit = {},
    onNavigateToLiquidateFixedIncome: (holdingId: Long) -> Unit = {},
    contentPadding: PaddingValues = PaddingValues()
) {
    val snackbarHostState = remember { SnackbarHostState() }

    var isSearchActive by remember { mutableStateOf(false) }
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedPortfolioChip by viewModel.selectedPortfolioChip.collectAsStateWithLifecycle()
    var showSecuritySpeedDial by remember { mutableStateOf(false) }

    val tabs = INVESTMENT_TABS
    val initialPage = initialTab.coerceIn(0, tabs.lastIndex)
    val pagerState = rememberPagerState(initialPage = initialPage) { tabs.size }
    val coroutineScope = rememberCoroutineScope()

    var lastAppliedInitialTab by rememberSaveable { mutableIntStateOf(initialTab) }
    LaunchedEffect(initialTab) {
        if (initialTab != lastAppliedInitialTab) {
            lastAppliedInitialTab = initialTab
            val target = initialTab.coerceIn(0, tabs.lastIndex)
            if (pagerState.currentPage != target) {
                pagerState.scrollToPage(target)
            }
        }
    }

    BackHandler(enabled = showSecuritySpeedDial) {
        showSecuritySpeedDial = false
    }

    LaunchedEffect(pagerState.currentPage) {
        showSecuritySpeedDial = false
        viewModel.setActiveTab(pagerState.currentPage)
        if (isSearchActive || searchQuery.isNotEmpty()) {
            isSearchActive = false
            viewModel.setSearchQuery("")
        }
    }

    LaunchedEffect(Unit) {
        viewModel.userMessage.collect {
            snackbarHostState.showSnackbar(it)
        }
    }

    AppScreenContainer(
        topBar = {
            InvestmentsTopBar(
                isSearchActive = isSearchActive,
                searchQuery = searchQuery,
                helpTopic = when (pagerState.currentPage) {
                    0 -> HelpTopic.WEALTH_OVERVIEW
                    1 -> HelpTopic.WEALTH_ASSETS
                    2 -> HelpTopic.WEALTH_DEBTS
                    else -> when (selectedPortfolioChip) {
                        PortfolioChip.FIXED_INCOME -> HelpTopic.FIXED_INCOME_GUIDE
                        PortfolioChip.TRADING -> HelpTopic.SWING_TRADE_GUIDE
                        else -> HelpTopic.WEALTH_PORTFOLIO
                    }
                },
                showSearchAction = pagerState.currentPage != 0,
                searchPlaceholder = when (pagerState.currentPage) {
                    1 -> "Search assets..."
                    2 -> "Search cards & debts..."
                    3 -> "Search securities & trades..."
                    else -> "Search..."
                },
                onSearchQueryChange = { viewModel.setSearchQuery(it) },
                onSearchActiveChange = { isSearchActive = it },
                onClearSearch = { viewModel.setSearchQuery("") },
                onNavigateToTradingPnL = onNavigateToTradingPnL,
                onNavigateToImportPortfolio = onNavigateToImportPortfolio
            )
        },
        snackbarHostState = snackbarHostState,
        floatingActionButton = {
            if (!isSearchActive) {
                InvestmentsSpeedDialFab(
                    currentPage = pagerState.currentPage,
                    isSpeedDialExpanded = showSecuritySpeedDial,
                    onToggleSpeedDial = { showSecuritySpeedDial = !showSecuritySpeedDial },
                    onDismissSpeedDial = { showSecuritySpeedDial = false },
                    onAddAsset = onNavigateToAddAsset,
                    onAddDebtLoan = onNavigateToCreateDebtLoan,
                    onRecordTrade = {
                        if (viewModel.selectedPortfolioChip.value == PortfolioChip.FIXED_INCOME) {
                            onNavigateToAddSecurity()
                        } else {
                            val assetType = when (viewModel.selectedPortfolioChip.value) {
                                PortfolioChip.MUTUAL_FUNDS -> "MUTUAL_FUND"
                                else -> "EQUITY"
                            }
                            onNavigateToRecordTrade(assetType, "", "", null)
                        }
                    },
                    onAddPosition = onNavigateToAddSecurity
                )
            }
        },
        contentPadding = contentPadding,
        modifier = modifier.fillMaxSize()
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                SecondaryScrollableTabRow(
                    selectedTabIndex = pagerState.currentPage,
                    edgePadding = 12.dp,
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
                            modifier = Modifier.padding(horizontal = 4.dp),
                            text = {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (pagerState.currentPage == index) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    softWrap = false,
                                    color = if (pagerState.currentPage == index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 0,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    when (page) {
                        0 -> {
                            val overviewState by viewModel.overviewTabUiState.collectAsStateWithLifecycle()
                            val portfolioMetrics by viewModel.portfolioMetricsState.collectAsStateWithLifecycle()
                            InvestmentsOverviewTab(
                                state = overviewState,
                                portfolioMetrics = portfolioMetrics,
                                onApproveDepreciation = { viewModel.approveDepreciation(it) },
                                onSelectTab = { tabIndex ->
                                    coroutineScope.launch { pagerState.animateScrollToPage(tabIndex) }
                                }
                            )
                        }

                        1 -> {
                            val assetsState by viewModel.capitalAssetsTabUiState.collectAsStateWithLifecycle()
                            InvestmentsAssetsTab(
                                state = assetsState,
                                searchQuery = searchQuery,
                                onNavigateToAddMaintenance = onNavigateToAddMaintenance,
                                onViewMaintenanceHistory = { onNavigateToAssetHistory(it.assetId) },
                                onLiquidateAsset = { onNavigateToLiquidateAsset(it.assetId) },
                                onEditAsset = { onNavigateToEditAsset(it.assetId) },
                                onViewAssetHistoryById = onNavigateToAssetHistory
                            )
                        }

                        2 -> {
                            val debtsState by viewModel.debtsTabUiState.collectAsStateWithLifecycle()
                            InvestmentsDebtsTab(
                                state = debtsState,
                                searchQuery = searchQuery,
                                onNavigateToAccountDetail = onNavigateToAccountDetail,
                                onNavigateToDebtDetail = onNavigateToDebtDetail,
                                onNavigateToCreateDebtLoan = { onNavigateToCreateDebtLoan("BORROWED_FROM_OTHER") }
                            )
                        }

                        3 -> {
                            InvestmentsPortfolioTab(
                                viewModel = viewModel,
                                searchQuery = searchQuery,
                                onRequestRecordTrade = onNavigateToRecordTrade,
                                onNavigateToCloseSwingTrade = onNavigateToCloseSwingTrade,
                                onNavigateToStockDetail = onNavigateToStockDetail,
                                onNavigateToTradingPnL = onNavigateToTradingPnL,
                                onNavigateToAccountDetail = onNavigateToAccountDetail,
                                onNavigateToContractNote = onNavigateToContractNote,
                                onNavigateToLiquidateFixedIncome = onNavigateToLiquidateFixedIncome
                            )
                        }
                    }
                }
            }

            if (showSecuritySpeedDial) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.32f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { showSecuritySpeedDial = false }
                )
            }
        }
    }
}
