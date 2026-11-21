package com.fidluc.moneymanager.feature.investments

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
import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.feature.investments.components.InvestmentsAssetsTab
import com.fidluc.moneymanager.feature.investments.components.InvestmentsDebtsTab
import com.fidluc.moneymanager.feature.investments.components.InvestmentsOverviewTab
import com.fidluc.moneymanager.feature.investments.components.InvestmentsPortfolioTab
import com.fidluc.moneymanager.feature.investments.components.InvestmentsSpeedDialFab
import com.fidluc.moneymanager.feature.investments.components.InvestmentsTopBar
import com.fidluc.moneymanager.feature.investments.components.RecordTradeSheet
import com.fidluc.moneymanager.feature.investments.components.SellSecurityDialog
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
    onNavigateToDebtLoan: () -> Unit = {},
    onNavigateToCreateDebtLoan: (initialType: String) -> Unit = {},
    onNavigateToStockDetail: (symbol: String) -> Unit = {},
    onNavigateToTradingPnL: () -> Unit = {},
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
    var showRecordTradeSheet by remember { mutableStateOf(false) }
    var recordTradeInitialAssetType by remember { mutableStateOf("EQUITY") }

    val tabs = remember { listOf("Overview", "Assets", "Debts", "Shares") }
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    val coroutineScope = rememberCoroutineScope()

    var selectedPositionForSale by remember { mutableStateOf<InvestmentPositionEntity?>(null) }

    LaunchedEffect(pagerState.currentPage) {
        showSecuritySpeedDial = false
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
                isPrivacyActive = isPrivacyActive,
                onNavigateToAchievements = onNavigateToAchievements,
                onSearchQueryChange = { viewModel.setSearchQuery(it) },
                onSearchActiveChange = { isSearchActive = it },
                onClearSearch = { viewModel.setSearchQuery("") },
                onTogglePrivacy = { settingsActions.togglePrivacyMode() },
                onNavigateToTradingPnL = onNavigateToTradingPnL,
                onNavigateToDebtLoan = onNavigateToDebtLoan,
                onNavigateToAddAsset = onNavigateToAddAsset,
                onNavigateToAddSecurity = onNavigateToAddSecurity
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
                        recordTradeInitialAssetType = when (viewModel.selectedPortfolioChip.value) {
                            PortfolioChip.MUTUAL_FUNDS -> "MUTUAL_FUND"
                            PortfolioChip.FIXED_INCOME -> "FIXED_DEPOSIT"
                            else -> "EQUITY"
                        }
                        showRecordTradeSheet = true
                    },
                    onAddPosition = onNavigateToAddSecurity
                )
            }
        },
        contentPadding = contentPadding,
        modifier = modifier.fillMaxSize()
    ) {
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
                        InvestmentsOverviewTab(
                            state = overviewState,
                            onApproveDepreciation = { viewModel.approveDepreciation(it) }
                        )
                    }

                    1 -> {
                        val assetsState by viewModel.capitalAssetsTabUiState.collectAsStateWithLifecycle()
                        InvestmentsAssetsTab(
                            state = assetsState,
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
                            onNavigateToAccountDetail = onNavigateToAccountDetail,
                            onNavigateToDebtLoan = onNavigateToDebtLoan,
                            onNavigateToCreateDebtLoan = { onNavigateToCreateDebtLoan("BORROWED_FROM_OTHER") }
                        )
                    }

                    3 -> {
                        val metrics by viewModel.portfolioMetricsState.collectAsStateWithLifecycle()
                        val selectedBrokerId by viewModel.selectedBrokerId.collectAsStateWithLifecycle()
                        val selectedChip by viewModel.selectedPortfolioChip.collectAsStateWithLifecycle()
                        val equityHoldings by viewModel.equityHoldingsState.collectAsStateWithLifecycle()
                        val mutualFunds by viewModel.mutualFundsState.collectAsStateWithLifecycle()
                        val fixedIncomeHoldings by viewModel.fixedIncomeHoldingsState.collectAsStateWithLifecycle()
                        val swingTrades by viewModel.swingTradesState.collectAsStateWithLifecycle()
                        val orderBookTrades by viewModel.orderBookState.collectAsStateWithLifecycle()
                        val auxiliaryState by viewModel.auxiliaryUiState.collectAsStateWithLifecycle()

                        InvestmentsPortfolioTab(
                            metrics = metrics,
                            selectedBrokerId = selectedBrokerId,
                            selectedChip = selectedChip,
                            equityHoldings = equityHoldings,
                            mutualFunds = mutualFunds,
                            fixedIncomeHoldings = fixedIncomeHoldings,
                            swingTrades = swingTrades,
                            orderBookTrades = orderBookTrades,
                            brokerAccounts = auxiliaryState.brokerageAccounts,
                            physicalAssets = auxiliaryState.physicalAssets,
                            onSelectBroker = { brokerId -> viewModel.selectBrokerFilter(brokerId) },
                            onSelectChip = { chip -> viewModel.selectPortfolioChip(chip) },
                            onRequestRecordTrade = { assetType ->
                                recordTradeInitialAssetType = assetType
                                showRecordTradeSheet = true
                            },
                            onRecordTrade = viewModel::recordTradeFromMode,
                            onCloseSwingTrade = { tradeId, exitPrice, brokerage, stt, other ->
                                viewModel.closeSwingTrade(tradeId, exitPrice, brokerage, stt, other)
                            },
                            onNavigateToStockDetail = onNavigateToStockDetail,
                            onNavigateToTradingPnL = onNavigateToTradingPnL,
                            onUpdateSecurityPriceForSymbol = { symbol, newPrice ->
                                viewModel.updateSecurityPriceForSymbol(symbol, newPrice)
                            },
                            bankAccounts = auxiliaryState.bankAccounts,
                            onLiquidateFixedIncome = { posId, bankId, amount ->
                                viewModel.liquidateFixedIncomePosition(posId, bankId, amount)
                            }
                        )
                    }
                }
            }
        }

        // Record Trade Execution Sheet
        if (showRecordTradeSheet) {
            val auxiliaryState by viewModel.auxiliaryUiState.collectAsStateWithLifecycle()
            val selectedBrokerId by viewModel.selectedBrokerId.collectAsStateWithLifecycle()
            val equityHoldings by viewModel.equityHoldingsState.collectAsStateWithLifecycle()
            val mutualFunds by viewModel.mutualFundsState.collectAsStateWithLifecycle()
            RecordTradeSheet(
                brokerAccounts = auxiliaryState.brokerageAccounts,
                physicalAssets = auxiliaryState.physicalAssets,
                existingHoldings = remember(
                    equityHoldings,
                    mutualFunds
                ) { equityHoldings + mutualFunds },
                initialBrokerId = selectedBrokerId,
                initialAssetType = recordTradeInitialAssetType,
                onDismiss = { showRecordTradeSheet = false },
                onSaveTrade = { brokerId, symbol, companyName, assetType, mode, qty, price, exitPrice, fee, stt, stamp, exch, gst, dp, notes, sinkingFundAssetId ->
                    viewModel.recordTradeFromMode(
                        brokerId = brokerId,
                        symbol = symbol,
                        companyName = companyName,
                        assetType = assetType,
                        mode = mode,
                        quantity = qty,
                        price = price,
                        exitPrice = exitPrice,
                        brokerage = fee,
                        stt = stt,
                        stampDuty = stamp,
                        exchangeCharges = exch,
                        gst = gst,
                        dpCharges = dp,
                        notes = notes,
                        sinkingFundAssetId = sinkingFundAssetId
                    )
                    showRecordTradeSheet = false
                }
            )
        }

        // Sell / Trim Security Dialog
        val positionToSell = selectedPositionForSale
        if (positionToSell != null) {
            val auxiliaryState by viewModel.auxiliaryUiState.collectAsStateWithLifecycle()
            SellSecurityDialog(
                position = positionToSell,
                destinationAccounts = auxiliaryState.brokerageAccounts.ifEmpty { auxiliaryState.bankAccounts },
                onDismiss = { selectedPositionForSale = null },
                onConfirm = { qty, price, fee, taxes, destAcc, notes ->
                    viewModel.sellSecurityPosition(
                        positionToSell.id,
                        qty,
                        price,
                        fee,
                        taxes,
                        destAcc,
                        notes
                    )
                    selectedPositionForSale = null
                }
            )
        }
    }
}
