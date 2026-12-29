package com.fidluc.moneymanager.feature.investments.capitalassets

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Info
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.FeatureInfoBottomSheet
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenu
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenuItem
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.data.database.model.AssetCategory
import com.fidluc.moneymanager.data.database.model.AssetStatus
import com.fidluc.moneymanager.data.database.model.DepreciationMethod
import com.fidluc.moneymanager.data.database.model.SinkingFundBasketSummaryTuple
import com.fidluc.moneymanager.feature.investments.InvestmentsViewModel
import com.fidluc.moneymanager.ui.theme.financialColors

/**
 * Dedicated Full-Screen Screen for inspecting Asset History:
 * 1. Month-by-month depreciation schedules (executed, pending approval, upcoming).
 * 2. Maintenance and repair service expense history.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssetHistoryScreen(
    modifier: Modifier = Modifier,
    assetId: Long,
    viewModel: InvestmentsViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToTransactionDetail: (journalId: Long) -> Unit,
    onNavigateToEditAsset: (assetId: Long) -> Unit = {},
    onNavigateToRepair: (assetId: Long) -> Unit = {},
    onNavigateToLiquidate: (assetId: Long) -> Unit = {},
    onNavigateToLinkedLoan: (loanId: Long) -> Unit = {}
) {
    val finColors = MaterialTheme.financialColors
    val dateFormatPattern = LocalDateFormat.current
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        viewModel.userMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val assetWithSchedules by viewModel.observeAssetWithSchedules(assetId)
        .collectAsStateWithLifecycle(initialValue = null)
    val sinkingFundBasket by viewModel.observeSinkingFundBasket(assetId)
        .collectAsStateWithLifecycle(initialValue = SinkingFundBasketSummaryTuple())
    val maintenanceHistory by viewModel.observeAssetMaintenanceHistory(assetId)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val assetBookValue by viewModel.observeAssetBookValueById(assetId)
        .collectAsStateWithLifecycle(initialValue = null)
    val isPostingDepreciation by viewModel.isPostingDepreciation.collectAsStateWithLifecycle()
    val isUpdatingMarketRate by viewModel.isUpdatingMarketRate.collectAsStateWithLifecycle()
    val schedules = remember(assetWithSchedules) {
        assetWithSchedules?.schedules?.sortedBy { it.periodIndex } ?: emptyList()
    }
    val executedCount = remember(schedules) { schedules.count { it.isExecuted } }
    val now = remember { System.currentTimeMillis() }
    val assetEntity = assetWithSchedules?.asset
    val isDisposed = assetEntity != null && assetEntity.status != AssetStatus.ACTIVE
    val pendingDueSchedules = remember(schedules, now, isDisposed) {
        if (isDisposed) emptyList() else schedules.filter { !it.isExecuted && it.periodTimestamp <= now }
    }

    val assetName = assetBookValue?.name ?: assetEntity?.assetName ?: "Asset"
    val purchaseCost =
        assetBookValue?.purchaseCost ?: assetEntity?.purchaseCost ?: 0.0
    val accumulatedDeprec = remember(assetBookValue, schedules) {
        assetBookValue?.accumulatedDepreciation
            ?: schedules.filter { it.isExecuted }.sumOf { it.depreciationAmount }
    }
    val netBookValue = if (isDisposed) {
        0.0
    } else {
        assetBookValue?.netBookValue ?: (purchaseCost - accumulatedDeprec).coerceAtLeast(0.0)
    }

    var showOverflowMenu by remember { mutableStateOf(false) }
    var showGoldInfoSheet by remember { mutableStateOf(false) }
    var showUpdateRateSheet by remember { mutableStateOf(false) }
    var linkedLoanId by remember(assetId) { mutableStateOf<Long?>(null) }
    LaunchedEffect(assetId) {
        linkedLoanId = viewModel.getLinkedLoanIdForAsset(assetId)
    }
    val isGoldAsset = assetEntity?.category == AssetCategory.GOLD
    val isRealEstateAsset = assetEntity?.category == AssetCategory.REAL_ESTATE
    val isMarketValuedAsset = isGoldAsset || isRealEstateAsset

    if (showGoldInfoSheet) {
        FeatureInfoBottomSheet(
            topic = HelpTopic.ASSET_VALUATION_HISTORY,
            onDismissRequest = { showGoldInfoSheet = false }
        )
    }

    if (showUpdateRateSheet && assetEntity != null) {
        UpdateAssetRateBottomSheet(
            assetEntity = assetEntity,
            isRealEstateAsset = isRealEstateAsset,
            isSaving = isUpdatingMarketRate,
            onDismiss = { showUpdateRateSheet = false },
            onSaveRate = { parsed ->
                viewModel.updateAssetMarketRate(
                    assetId = assetId,
                    newRate = parsed,
                    onSuccess = { showUpdateRateSheet = false }
                )
            }
        )
    }

    AppScreenContainer(
        topBar = {
            DrilldownTopBar(
                title = assetName,
                subtitle = when {
                    isGoldAsset -> "Bullion & Gold Rule Valuation"
                    isRealEstateAsset -> "Property & Market Valuation"
                    else -> "History & Depreciation Schedule"
                },
                onNavigateBack = onNavigateBack,
                showPrivacyToggle = true,
                actions = {
                    if (isGoldAsset) {
                        IconButton(onClick = { showGoldInfoSheet = true }) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = "About The Gold Rule",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Box {
                        IconButton(onClick = { showOverflowMenu = true }) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "More Options",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        TopBarOverflowMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            if (!isDisposed) {
                                TopBarOverflowMenuItem(
                                    text = "Edit Asset",
                                    icon = Icons.Default.Edit,
                                    onClick = {
                                        showOverflowMenu = false
                                        onNavigateToEditAsset(assetId)
                                    }
                                )
                                TopBarOverflowMenuItem(
                                    text = "Log Service / Repair",
                                    icon = Icons.Default.Build,
                                    onClick = {
                                        showOverflowMenu = false
                                        onNavigateToRepair(assetId)
                                    }
                                )
                                TopBarOverflowMenuItem(
                                    text = "Liquidate / Dispose",
                                    icon = Icons.Default.Delete,
                                    onClick = {
                                        showOverflowMenu = false
                                        onNavigateToLiquidate(assetId)
                                    }
                                )
                            }
                            linkedLoanId?.let { loanId ->
                                TopBarOverflowMenuItem(
                                    text = "View / Edit Linked Loan",
                                    icon = Icons.Outlined.Info,
                                    onClick = {
                                        showOverflowMenu = false
                                        onNavigateToLinkedLoan(loanId)
                                    }
                                )
                            }
                        }
                    }
                }
            )
        },
        snackbarHostState = snackbarHostState,
        isStandalone = true,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            AssetHistoryValuationCard(
                assetEntity = assetEntity,
                isMarketValuedAsset = isMarketValuedAsset,
                isGoldAsset = isGoldAsset,
                isRealEstateAsset = isRealEstateAsset,
                netBookValue = netBookValue,
                purchaseCost = purchaseCost,
                accumulatedDeprec = accumulatedDeprec,
                onUpdateRateClick = { showUpdateRateSheet = true }
            )

            val isSinkingFund =
                assetEntity?.depreciationMethod == DepreciationMethod.SINKING_FUND ||
                        sinkingFundBasket.holdingCount > 0
            if (isSinkingFund) {
                Spacer(modifier = Modifier.height(10.dp))
                AssetSinkingFundBasketCard(
                    assetEntity = assetEntity,
                    purchaseCost = purchaseCost,
                    remainingMonths = schedules.count { !it.isExecuted },
                    sinkingFundBasket = sinkingFundBasket
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            val showDepreciationTab = !isMarketValuedAsset || schedules.isNotEmpty()
            if (showDepreciationTab) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SecondaryTabRow(
                        selectedTabIndex = selectedTabIndex,
                        containerColor = Color.Transparent,
                        contentColor = finColors.gold,
                        divider = {},
                        modifier = Modifier.weight(1f)
                    ) {
                        Tab(
                            selected = selectedTabIndex == 0,
                            onClick = { selectedTabIndex = 0 },
                            text = {
                                Text(
                                    text = "Depreciation (${schedules.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (selectedTabIndex == 0) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                        Tab(
                            selected = selectedTabIndex == 1,
                            onClick = { selectedTabIndex = 1 },
                            text = {
                                Text(
                                    text = "Repairs (${maintenanceHistory.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (selectedTabIndex == 1) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                    InfoIconButton(
                        topic = if (selectedTabIndex == 0) {
                            HelpTopic.ASSET_REPLACEMENT_SINKING_FUND
                        } else {
                            HelpTopic.ASSET_DEPRECIATION_VS_REPAIR
                        },
                        compact = true
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                when (selectedTabIndex) {
                    0 -> AssetDepreciationScheduleTab(
                        schedules = schedules,
                        executedCount = executedCount,
                        pendingDueSchedules = pendingDueSchedules,
                        now = now,
                        accumulatedDeprec = accumulatedDeprec,
                        netBookValue = netBookValue,
                        dateFormatPattern = dateFormatPattern,
                        isDisposed = isDisposed,
                        isPosting = isPostingDepreciation,
                        usefulLifeMonths = assetEntity?.usefulLifeMonths,
                        onApproveSingle = { viewModel.approveDepreciation(it) },
                        onApproveAll = { viewModel.approveAllPendingDepreciation(it) },
                        modifier = Modifier.weight(1f)
                    )

                    1 -> AssetMaintenanceTab(
                        maintenanceHistory = maintenanceHistory,
                        lifetimeMaintenanceCost = assetBookValue?.lifetimeMaintenanceCost ?: 0.0,
                        dateFormatPattern = dateFormatPattern,
                        onNavigateToTransactionDetail = onNavigateToTransactionDetail,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                Text(
                    text = "Repairs & Activity (${maintenanceHistory.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                AssetMaintenanceTab(
                    maintenanceHistory = maintenanceHistory,
                    lifetimeMaintenanceCost = assetBookValue?.lifetimeMaintenanceCost ?: 0.0,
                    dateFormatPattern = dateFormatPattern,
                    onNavigateToTransactionDetail = onNavigateToTransactionDetail,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
