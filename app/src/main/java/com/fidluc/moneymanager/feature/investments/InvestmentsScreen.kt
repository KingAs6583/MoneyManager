package com.fidluc.moneymanager.feature.investments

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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.ui.privacy.LocalSettingsActions
import com.fidluc.moneymanager.feature.investments.components.InvestmentsAssetsTab
import com.fidluc.moneymanager.feature.investments.components.InvestmentsDebtsTab
import com.fidluc.moneymanager.feature.investments.components.InvestmentsOverviewTab
import com.fidluc.moneymanager.feature.investments.components.InvestmentsPortfolioTab
import com.fidluc.moneymanager.feature.investments.components.InvestmentsSpeedDialFab
import com.fidluc.moneymanager.feature.investments.components.InvestmentsTopBar
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.launch

/**
 * Assets & Net Worth screen:
 * - Modular TopAppBar (Search, Universal Privacy Eye toggle, Trading History shortcut)
 * - Clean Sub-Tabs: [ Overview | Assets | Debts | Securities ]
 * - Modular Contextual SpeedDial FAB
 * - Sliced and reactive Tab content
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InvestmentsScreen(
    modifier: Modifier = Modifier,
    viewModel: InvestmentsViewModel,
    onNavigateToAddMaintenance: (assetId: Long) -> Unit = {},
    onNavigateToAssetHistory: (assetId: Long) -> Unit = {},
    onNavigateToLiquidateAsset: (assetId: Long) -> Unit = {},
    onNavigateToTransactionDetail: (journalId: Long) -> Unit = {},
    onNavigateToAccountDetail: (accountId: Long) -> Unit = {},
    onNavigateToAddAsset: () -> Unit = {},
    onNavigateToEditAsset: (assetId: Long) -> Unit = {},
    onNavigateToAddSecurity: () -> Unit = {},
    onNavigateToRecordTrade: (assetType: String, symbol: String, companyName: String, price: Double?) -> Unit = { _, _, _, _ -> },
    onNavigateToEditTrade: ((tradeId: Long) -> Unit)? = null,
    onNavigateToDebtDetail: (debtId: Long) -> Unit = {},
    onNavigateToCreateDebtLoan: (initialType: String) -> Unit = {},
    onNavigateToStockDetail: (symbol: String) -> Unit = {},
    onNavigateToTradingPnL: () -> Unit = {},
    onNavigateToImportPortfolio: () -> Unit = {},
    onNavigateToCloseSwingTrade: (tradeId: Long) -> Unit = {},
    onNavigateToAchievements: () -> Unit = {},
    contentPadding: PaddingValues = PaddingValues()
) {
    val userMessage by viewModel.userMessage.collectAsStateWithLifecycle(initialValue = null)
    val snackbarHostState = remember { SnackbarHostState() }
    val finColors = MaterialTheme.financialColors

    val settingsActions = LocalSettingsActions.current
    val privacyFormatter = LocalFinancialPrivacyFormatter.current
    val isPrivacyActive = privacyFormatter.isPrivacyActive

    var isSearchActive by remember { mutableStateOf(false) }
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    var showSecuritySpeedDial by remember { mutableStateOf(false) }

    val tabs = remember { listOf("Overview", "Assets", "Debts", "Invest") }
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(pagerState.currentPage) {
        showSecuritySpeedDial = false
        if (pagerState.currentPage == 0 && isSearchActive) {
            isSearchActive = false
            viewModel.setSearchQuery("")
        }
    }

    LaunchedEffect(userMessage) {
        userMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    AppScreenContainer(
        topBar = {
            InvestmentsTopBar(
                isSearchActive = isSearchActive,
                searchQuery = searchQuery,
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
                        val assetType = when (viewModel.selectedPortfolioChip.value) {
                            PortfolioChip.MUTUAL_FUNDS -> "MUTUAL_FUND"
                            PortfolioChip.FIXED_INCOME -> "FIXED_DEPOSIT"
                            else -> "EQUITY"
                        }
                        onNavigateToRecordTrade(assetType, "", "", null)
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
                            onNavigateToAccountDetail = onNavigateToAccountDetail,
                            onLiquidateAsset = { onNavigateToLiquidateAsset(it.assetId) },
                            onNavigateToAddAsset = onNavigateToAddAsset,
                            onEditAsset = { onNavigateToEditAsset(it.assetId) }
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
                            onNavigateToEditTrade = onNavigateToEditTrade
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
