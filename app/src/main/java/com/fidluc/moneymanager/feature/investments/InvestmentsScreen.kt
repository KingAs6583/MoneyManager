package com.fidluc.moneymanager.feature.investments

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeType
import com.fidluc.moneymanager.feature.investments.components.TradeEntryMode
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.data.database.model.AssetBookValueTuple
import com.fidluc.moneymanager.feature.investments.components.AssetMaintenanceHistorySheet
import com.fidluc.moneymanager.feature.investments.components.DisposeAssetDialog
import com.fidluc.moneymanager.feature.investments.components.InvestmentsAssetsTab
import com.fidluc.moneymanager.feature.investments.components.InvestmentsDebtsTab
import com.fidluc.moneymanager.feature.investments.components.InvestmentsOverviewTab
import com.fidluc.moneymanager.feature.investments.components.InvestmentsPortfolioTab
import com.fidluc.moneymanager.feature.investments.components.SellSecurityDialog
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.launch

/**
 * Assets & Net Worth screen featuring:
 * - TopAppBar ("Assets & Net Worth")
 * - Net Worth Hero Card displayed on Overview tab
 * - Non-overflowing sub-tabs: [ Overview | Assets | Debts | Portfolio ]
 * - Full-screen dedicated routes for capitalizing Physical Assets and adding Security Positions (Zero Alert Rule, zero keyboard flicker)
 * - Contextual SpeedDial FAB (+ Physical Asset, + Stock/Security)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Suppress("UnusedMaterial3ScaffoldPaddingParameter")
@Composable
fun InvestmentsScreen(
    viewModel: InvestmentsViewModel,
    onNavigateToAddMaintenance: (assetId: Long) -> Unit = {},
    onNavigateToTransactionDetail: (journalId: Long) -> Unit = {},
    onNavigateToAccountDetail: (accountId: Long) -> Unit = {},
    onNavigateToAddAsset: () -> Unit = {},
    onNavigateToAddSecurity: () -> Unit = {},
    onNavigateToDebtLoan: () -> Unit = {},
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues()
) {
    val userMessage by viewModel.userMessage.collectAsStateWithLifecycle(initialValue = null)
    val snackbarHostState = remember { SnackbarHostState() }
    val finColors = MaterialTheme.financialColors

    // Short Sub-Tabs (Zero Friction Naming & Standard Font Size)
    val tabs = remember { listOf("Overview", "Assets", "Debts", "Portfolio") }
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    val coroutineScope = rememberCoroutineScope()

    var showSpeedDialFab by remember { mutableStateOf(false) }
    var selectedAssetForHistory by remember { mutableStateOf<AssetBookValueTuple?>(null) }
    var selectedAssetForDisposal by remember { mutableStateOf<AssetBookValueTuple?>(null) }
    var selectedPositionForSale by remember { mutableStateOf<InvestmentPositionEntity?>(null) }
    var brokerMenuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(userMessage) {
        userMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Assets & Net Worth",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                actions = {
                    if (pagerState.currentPage == 3) {
                        val selectedBrokerId by viewModel.selectedBrokerId.collectAsStateWithLifecycle()
                        val auxiliaryState by viewModel.auxiliaryUiState.collectAsStateWithLifecycle()
                        val selectedBrokerName =
                            remember(selectedBrokerId, auxiliaryState.brokerageAccounts) {
                                auxiliaryState.brokerageAccounts.find { it.id == selectedBrokerId }?.name
                                    ?: "All Brokers"
                            }

                        Box {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier
                                    .padding(end = 12.dp)
                                    .clickable { brokerMenuExpanded = true }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = selectedBrokerName,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Default.ArrowDropDown,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = brokerMenuExpanded,
                                onDismissRequest = { brokerMenuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("All Brokers (Combined)") },
                                    onClick = {
                                        viewModel.selectBrokerFilter(null)
                                        brokerMenuExpanded = false
                                    }
                                )
                                auxiliaryState.brokerageAccounts.forEach { acc ->
                                    DropdownMenuItem(
                                        text = { Text(acc.name) },
                                        onClick = {
                                            viewModel.selectBrokerFilter(acc.id)
                                            brokerMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(bottom = contentPadding.calculateBottomPadding())
            ) {
                AnimatedVisibility(visible = showSpeedDialFab) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = finColors.gold,
                            shadowElevation = 4.dp,
                            modifier = Modifier.clickable {
                                showSpeedDialFab = false
                                onNavigateToAddAsset()
                            }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Home,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "+ Physical Asset",
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    fontSize = 12.sp
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = finColors.income,
                            shadowElevation = 4.dp,
                            modifier = Modifier.clickable {
                                showSpeedDialFab = false
                                onNavigateToAddSecurity()
                            }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Star,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "+ Stock / Security",
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    fontSize = 12.sp
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = finColors.coral,
                            shadowElevation = 4.dp,
                            modifier = Modifier.clickable {
                                showSpeedDialFab = false
                                onNavigateToDebtLoan()
                            }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "+ Debt / Loan",
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                FloatingActionButton(
                    onClick = { showSpeedDialFab = !showSpeedDialFab },
                    containerColor = finColors.walletBlue,
                    contentColor = Color.White,
                    shape = CircleShape
                ) {
                    Icon(
                        imageVector = if (showSpeedDialFab) Icons.Default.Close else Icons.Default.Add,
                        contentDescription = "Add Item"
                    )
                }
            }
        },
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
            // Standard Sub-Tabs Header (Non-Overflowing)
            SecondaryTabRow(
                selectedTabIndex = pagerState.currentPage,
                containerColor = Color.Transparent,
                contentColor = finColors.income,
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
                                color = if (pagerState.currentPage == index) finColors.income else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            HorizontalPager(
                state = pagerState,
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
                            onViewMaintenanceHistory = { selectedAssetForHistory = it },
                            onNavigateToAccountDetail = onNavigateToAccountDetail,
                            onLiquidateAsset = { selectedAssetForDisposal = it },
                            onNavigateToAddAsset = onNavigateToAddAsset
                        )
                    }

                    2 -> {
                        val debtsState by viewModel.debtsTabUiState.collectAsStateWithLifecycle()
                        InvestmentsDebtsTab(
                            state = debtsState,
                            onNavigateToAccountDetail = onNavigateToAccountDetail,
                            onNavigateToDebtLoan = onNavigateToDebtLoan
                        )
                    }

                    3 -> {
                        val metrics by viewModel.portfolioMetricsState.collectAsStateWithLifecycle()
                        val selectedBrokerId by viewModel.selectedBrokerId.collectAsStateWithLifecycle()
                        val selectedChip by viewModel.selectedPortfolioChip.collectAsStateWithLifecycle()
                        val equityHoldings by viewModel.equityHoldingsState.collectAsStateWithLifecycle()
                        val mutualFunds by viewModel.mutualFundsState.collectAsStateWithLifecycle()
                        val swingTrades by viewModel.swingTradesState.collectAsStateWithLifecycle()
                        val orderBookTrades by viewModel.orderBookState.collectAsStateWithLifecycle()
                        val auxiliaryState by viewModel.auxiliaryUiState.collectAsStateWithLifecycle()
                        InvestmentsPortfolioTab(
                            metrics = metrics,
                            selectedBrokerId = selectedBrokerId,
                            selectedChip = selectedChip,
                            equityHoldings = equityHoldings,
                            mutualFunds = mutualFunds,
                            swingTrades = swingTrades,
                            orderBookTrades = orderBookTrades,
                            brokerAccounts = auxiliaryState.brokerageAccounts,
                            onSelectBroker = { brokerId -> viewModel.selectBrokerFilter(brokerId) },
                            onSelectChip = { chip -> viewModel.selectPortfolioChip(chip) },
                            onRecordTrade = { brokerId, symbol, companyName, assetType, mode, qty, price, exitPrice, fee, stt, stamp, exch, gst, dp, notes ->
                                when (mode) {
                                    TradeEntryMode.BUY_HOLDING -> viewModel.recordTrade(
                                        brokerId,
                                        symbol,
                                        companyName,
                                        assetType,
                                        IntentTag.LONG_TERM,
                                        TradeType.BUY,
                                        qty,
                                        price,
                                        fee,
                                        stt,
                                        stamp,
                                        exch,
                                        gst,
                                        dp,
                                        System.currentTimeMillis(),
                                        notes
                                    )

                                    TradeEntryMode.SELL_HOLDING -> viewModel.recordTrade(
                                        brokerId,
                                        symbol,
                                        companyName,
                                        assetType,
                                        IntentTag.LONG_TERM,
                                        TradeType.SELL,
                                        qty,
                                        price,
                                        fee,
                                        stt,
                                        stamp,
                                        exch,
                                        gst,
                                        dp,
                                        System.currentTimeMillis(),
                                        notes
                                    )

                                    TradeEntryMode.OPEN_SWING -> viewModel.recordOpenSwingTrade(
                                        brokerId,
                                        symbol,
                                        companyName,
                                        qty,
                                        price,
                                        fee,
                                        stt,
                                        stamp,
                                        exch,
                                        gst,
                                        System.currentTimeMillis(),
                                        notes
                                    )

                                    TradeEntryMode.COMPLETED_SWING -> {
                                        val totalCharges = fee + stt + stamp + exch + gst + dp
                                        viewModel.recordCompletedSwingTrade(
                                            brokerId,
                                            symbol,
                                            companyName,
                                            qty,
                                            price,
                                            exitPrice,
                                            System.currentTimeMillis() - 86400000L,
                                            System.currentTimeMillis(),
                                            totalCharges,
                                            notes
                                        )
                                    }
                                }
                            },
                            onCloseSwingTrade = { tradeId, exitPrice, brokerage, stt, other ->
                                viewModel.closeSwingTrade(tradeId, exitPrice, brokerage, stt, other)
                            }
                        )
                    }
                }
            }
        }



        // ModalBottomSheet: Past Maintenance & Repairs History
        val selectedAsset = selectedAssetForHistory
        if (selectedAsset != null) {
            val maintenanceHistory by viewModel.observeAssetMaintenanceHistory(selectedAsset.assetId)
                .collectAsStateWithLifecycle(initialValue = emptyList())

            ModalBottomSheet(
                onDismissRequest = { selectedAssetForHistory = null },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ) {
                AssetMaintenanceHistorySheet(
                    asset = selectedAsset,
                    maintenanceHistory = maintenanceHistory,
                    onNavigateToTransactionDetail = { journalId ->
                        selectedAssetForHistory = null
                        onNavigateToTransactionDetail(journalId)
                    }
                )
            }
        }

        // Dispose Physical Asset Dialog
        val assetToDispose = selectedAssetForDisposal
        if (assetToDispose != null) {
            val auxiliaryState by viewModel.auxiliaryUiState.collectAsStateWithLifecycle()
            DisposeAssetDialog(
                asset = assetToDispose,
                destinationAccounts = auxiliaryState.bankAccounts,
                onDismiss = { selectedAssetForDisposal = null },
                onConfirm = { type, gross, fee, destAcc, notes ->
                    viewModel.disposeAsset(assetToDispose.assetId, type, gross, fee, destAcc, notes)
                    selectedAssetForDisposal = null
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
