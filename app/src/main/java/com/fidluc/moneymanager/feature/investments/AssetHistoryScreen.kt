package com.fidluc.moneymanager.feature.investments

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.FeatureInfoBottomSheet
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenu
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenuItem
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.SinkingFundCalculator
import com.fidluc.moneymanager.data.database.model.AssetCategory
import com.fidluc.moneymanager.data.database.model.DepreciationMethod
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.SinkingFundBasketSummaryTuple
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    onNavigateToEditAsset: (assetId: Long) -> Unit = {}
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTabIndex by remember { mutableIntStateOf(0) }

    val userMessage by viewModel.userMessage.collectAsStateWithLifecycle()
    LaunchedEffect(userMessage) {
        userMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    val assetWithSchedules by viewModel.observeAssetWithSchedules(assetId)
        .collectAsStateWithLifecycle(initialValue = null)
    val sinkingFundBasket by viewModel.observeSinkingFundBasket(assetId)
        .collectAsStateWithLifecycle(initialValue = SinkingFundBasketSummaryTuple())
    val maintenanceHistory by viewModel.observeAssetMaintenanceHistory(assetId)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val capitalAssetsState by viewModel.capitalAssetsTabUiState
        .collectAsStateWithLifecycle()

    val assetBookValue = remember(capitalAssetsState, assetId) {
        capitalAssetsState.capitalizedAssets.find { it.assetId == assetId }
    }

    val schedules = remember(assetWithSchedules) {
        assetWithSchedules?.schedules?.sortedBy { it.periodIndex } ?: emptyList()
    }
    val executedCount = remember(schedules) {
        schedules.count { it.isExecuted }
    }
    val now = remember { System.currentTimeMillis() }
    val pendingDueSchedules = remember(schedules, now) {
        schedules.filter { !it.isExecuted && it.periodTimestamp <= now }
    }

    val assetName = assetBookValue?.name ?: assetWithSchedules?.asset?.assetName ?: "Asset"
    val netBookValue =
        assetBookValue?.netBookValue ?: assetWithSchedules?.asset?.purchaseCost ?: 0.0
    val purchaseCost =
        assetBookValue?.purchaseCost ?: assetWithSchedules?.asset?.purchaseCost ?: 0.0
    val accumulatedDeprec = assetBookValue?.accumulatedDepreciation ?: 0.0

    var showOverflowMenu by remember { mutableStateOf(false) }
    var showGoldInfoSheet by remember { mutableStateOf(false) }
    var showUpdateRateSheet by remember { mutableStateOf(false) }
    val assetEntity = assetWithSchedules?.asset
    val isGoldAsset = assetEntity?.category == AssetCategory.GOLD
    val isRealEstateAsset = assetEntity?.category == AssetCategory.REAL_ESTATE
    val isMarketValuedAsset = isGoldAsset || isRealEstateAsset

    if (showGoldInfoSheet) {
        FeatureInfoBottomSheet(
            title = "The Gold Rule",
            summary = "Money Manager separates realizable bullion value from sunk making charges and taxes so your Net Worth stays realistic.",
            bullets = listOf(
                "Base Gold Value is capitalized as an Asset and tracks weight, purity, and local market rate.",
                "Making charges and GST are recorded as sunk Expenses at purchase time.",
                "Update the local market rate anytime offline to reflect current resale value."
            ),
            exampleText = "Buy ₹1,00,000 jewelry (₹90,000 gold + ₹10,000 making & GST) -> Net Worth counts ₹90,000 resale value while preserving ₹1,00,000 total outlay.",
            onDismissRequest = { showGoldInfoSheet = false }
        )
    }

    if (showUpdateRateSheet && assetEntity != null) {
        var rateInput by remember(assetEntity.currentMarketRate) {
            mutableStateOf(
                if (assetEntity.currentMarketRate > 0.0) assetEntity.currentMarketRate.toString()
                else if (assetEntity.unitPrice > 0.0) assetEntity.unitPrice.toString()
                else ""
            )
        }
        ModalBottomSheet(onDismissRequest = { showUpdateRateSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Update Market Rate",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isRealEstateAsset) {
                        "Enter current price per ${assetEntity.unit.lowercase()}."
                    } else {
                        "Enter current price per ${assetEntity.unit.lowercase()} (${assetEntity.purity.ifBlank { "Bullion" }})."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = rateInput,
                    onValueChange = { rateInput = it },
                    label = { Text("Rate per ${assetEntity.unit}") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        val parsed = rateInput.toDoubleOrNull()
                        if (parsed != null && parsed > 0.0) {
                            viewModel.updateAssetMarketRate(assetId, parsed)
                            showUpdateRateSheet = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Save Rate")
                }
            }
        }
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
                            TopBarOverflowMenuItem(
                                text = "Edit Asset",
                                icon = Icons.Default.Edit,
                                onClick = {
                                    showOverflowMenu = false
                                    onNavigateToEditAsset(assetId)
                                }
                            )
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
            // Net Book Value / Gold Valuation Header Card
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    if (isMarketValuedAsset && assetEntity != null) {
                        val effectiveRate =
                            if (assetEntity.currentMarketRate > 0.0) assetEntity.currentMarketRate else assetEntity.unitPrice
                        val marketValue = if (effectiveRate > 0.0 && assetEntity.quantity > 0.0) {
                            assetEntity.quantity * effectiveRate
                        } else {
                            purchaseCost
                        }
                        val totalOutlay = purchaseCost + assetEntity.frictionalCost
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = if (isRealEstateAsset) "Current Market Value" else "Current Resale Value",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formatter.formatExact(marketValue),
                                    style = MaterialTheme.financialTypography.large,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isGoldAsset) finColors.gold else MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "${assetEntity.quantity} ${assetEntity.unit}${if (assetEntity.purity.isNotBlank()) " • ${assetEntity.purity}" else ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Total Outlay: ${formatter.formatOverview(totalOutlay)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Sunk Charges: ${formatter.formatOverview(assetEntity.frictionalCost)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = finColors.expense
                                )
                                TextButton(onClick = { showUpdateRateSheet = true }) {
                                    Text(
                                        "Update Rate",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Current Net Book Value",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formatter.formatOverview(netBookValue),
                                    style = MaterialTheme.financialTypography.large,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Original Cost",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formatter.formatOverview(purchaseCost),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Amort: -${formatter.formatOverview(accumulatedDeprec)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = finColors.expense
                                )
                            }
                        }
                    }
                }
            }

            // Sinking Fund Replacement Basket Tracker
            val isSinkingFund =
                assetWithSchedules?.asset?.depreciationMethod == DepreciationMethod.SINKING_FUND || sinkingFundBasket.holdingCount > 0
            if (isSinkingFund) {
                val targetCost = (assetWithSchedules?.asset?.purchaseCost
                    ?: purchaseCost) - (assetWithSchedules?.asset?.salvageValue ?: 0.0)
                val returnRate = assetWithSchedules?.asset?.expectedReturnRate ?: 12.0
                val remainingMonths = schedules.count { !it.isExecuted }
                val remainingDeficit =
                    (targetCost - sinkingFundBasket.totalCurrentValue).coerceAtLeast(0.0)
                val rebalancedSip = SinkingFundCalculator.calculateDynamicRebalancedDeposit(
                    remainingDeficit = remainingDeficit,
                    remainingMonths = remainingMonths,
                    annualReturnPercent = returnRate
                )
                val fundedRatio =
                    if (targetCost > 0.0) (sinkingFundBasket.totalCurrentValue / targetCost).toFloat()
                        .coerceIn(0f, 1f) else 0f
                val fundedPct = (fundedRatio * 100).toInt()

                Spacer(modifier = Modifier.height(10.dp))

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = finColors.walletBlue.copy(
                            alpha = 0.08f
                        )
                    ),
                    border = BorderStroke(1.dp, finColors.walletBlue.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Sinking Fund Replacement Basket",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = finColors.walletBlue
                                )
                                Text(
                                    text = "Equity hedge offsetting asset depreciation",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (remainingDeficit <= 0.0) finColors.income.copy(alpha = 0.2f) else finColors.walletBlue.copy(
                                    alpha = 0.2f
                                )
                            ) {
                                Text(
                                    text = if (remainingDeficit <= 0.0) "100% FUNDED" else "$fundedPct% FUNDED",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (remainingDeficit <= 0.0) finColors.income else finColors.walletBlue,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        LinearProgressIndicator(
                            progress = { fundedRatio },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = finColors.walletBlue,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Current: ${formatter.formatOverview(sinkingFundBasket.totalCurrentValue)} / ${
                                    formatter.formatOverview(
                                        targetCost
                                    )
                                }",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (remainingDeficit <= 0.0) {
                                Text(
                                    text = "Target Achieved",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = finColors.income
                                )
                            } else {
                                Text(
                                    text = "Next SIP: ${formatter.format(rebalancedSip)}/mo",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        if (sinkingFundBasket.holdingCount > 0) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${sinkingFundBasket.holdingCount} earmarked position(s)",
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Gain: ${if (sinkingFundBasket.totalUnrealizedPnl >= 0.0) "+" else ""}${
                                        formatter.formatOverview(
                                            sinkingFundBasket.totalUnrealizedPnl
                                        )
                                    }",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (sinkingFundBasket.totalUnrealizedPnl >= 0.0) finColors.income else finColors.expense
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Sub-Tabs Header
            SecondaryTabRow(
                selectedTabIndex = selectedTabIndex,
                containerColor = Color.Transparent,
                contentColor = finColors.gold,
                divider = {},
                modifier = Modifier.fillMaxWidth()
            ) {
                Tab(
                    selected = selectedTabIndex == 0,
                    onClick = { selectedTabIndex = 0 },
                    text = {
                        Text(
                            text = "Depreciation (${schedules.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (selectedTabIndex == 0) FontWeight.Bold else FontWeight.Normal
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
                            fontWeight = if (selectedTabIndex == 1) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            when (selectedTabIndex) {
                0 -> {
                    // Tab 0: Depreciation Schedule
                    if (schedules.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = "No Depreciation Schedule",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "This asset has no amortization schedule (e.g., Bullion/Gold, land, or non-depreciating assets).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            }
                        }
                    } else {
                        val pendingDueSchedules = remember(schedules, now) {
                            schedules.filter { !it.isExecuted && it.periodTimestamp <= now }
                        }
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Progress Summary Card
                            item {
                                Card(
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(
                                            alpha = 0.45f
                                        )
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "Amortization Progress",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "$executedCount of ${schedules.size} months (${if (schedules.isNotEmpty()) (executedCount * 100) / schedules.size else 0}%)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = finColors.gold,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }

                                        Spacer(modifier = Modifier.height(8.dp))

                                        val progressFraction = if (schedules.isNotEmpty()) {
                                            (executedCount.toFloat() / schedules.size.toFloat()).coerceIn(
                                                0f,
                                                1f
                                            )
                                        } else 0f

                                        LinearProgressIndicator(
                                            progress = { progressFraction },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp),
                                            color = finColors.gold,
                                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                                        )

                                        Spacer(modifier = Modifier.height(10.dp))

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "Total Depreciated: -${
                                                    formatter.formatOverview(
                                                        accumulatedDeprec
                                                    )
                                                }",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = finColors.expense
                                            )
                                            Text(
                                                text = "Remaining Value: ${
                                                    formatter.formatOverview(
                                                        netBookValue
                                                    )
                                                }",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }

                            if (pendingDueSchedules.size > 1) {
                                item(key = "batch_depreciation_action") {
                                    var showBatchConfirmDialog by remember { mutableStateOf(false) }
                                    Button(
                                        onClick = { showBatchConfirmDialog = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Post All Due Periods (${pendingDueSchedules.size})",
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    if (showBatchConfirmDialog) {
                                        ConfirmationDialog(
                                            title = "Post All Due Depreciation",
                                            message = "Post ${pendingDueSchedules.size} due depreciation entries to the ledger and allocate any linked sinking funds?",
                                            confirmButtonText = "Post All (${pendingDueSchedules.size})",
                                            onConfirm = {
                                                showBatchConfirmDialog = false
                                                viewModel.approveAllPendingDepreciation(
                                                    pendingDueSchedules
                                                )
                                            },
                                            onDismiss = { showBatchConfirmDialog = false }
                                        )
                                    }
                                }
                            }

                            // Schedule Timeline
                            items(schedules, key = { it.id }) { schedule ->
                                val isDue = !schedule.isExecuted && schedule.periodTimestamp <= now

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = when {
                                        schedule.isExecuted -> MaterialTheme.colorScheme.surfaceVariant.copy(
                                            alpha = 0.35f
                                        )

                                        isDue -> finColors.gold.copy(alpha = 0.08f)
                                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.15f)
                                    },
                                    border = if (isDue) BorderStroke(
                                        1.dp,
                                        finColors.gold.copy(alpha = 0.4f)
                                    ) else null,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = "Month ${schedule.periodIndex}",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )

                                                when {
                                                    schedule.isExecuted -> {
                                                        Surface(
                                                            shape = RoundedCornerShape(4.dp),
                                                            color = finColors.income.copy(alpha = 0.15f)
                                                        ) {
                                                            Row(
                                                                modifier = Modifier.padding(
                                                                    horizontal = 5.dp,
                                                                    vertical = 2.dp
                                                                ),
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(
                                                                    3.dp
                                                                )
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Default.Check,
                                                                    contentDescription = null,
                                                                    tint = finColors.income,
                                                                    modifier = Modifier.size(10.dp)
                                                                )
                                                                Text(
                                                                    text = "Executed",
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = finColors.income,
                                                                    fontSize = 10.sp,
                                                                    fontWeight = FontWeight.SemiBold
                                                                )
                                                            }
                                                        }
                                                    }

                                                    isDue -> {
                                                        Surface(
                                                            shape = RoundedCornerShape(4.dp),
                                                            color = finColors.gold.copy(alpha = 0.15f)
                                                        ) {
                                                            Row(
                                                                modifier = Modifier.padding(
                                                                    horizontal = 5.dp,
                                                                    vertical = 2.dp
                                                                ),
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(
                                                                    3.dp
                                                                )
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Default.Warning,
                                                                    contentDescription = null,
                                                                    tint = finColors.gold,
                                                                    modifier = Modifier.size(10.dp)
                                                                )
                                                                Text(
                                                                    text = "Due",
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = finColors.gold,
                                                                    fontSize = 10.sp,
                                                                    fontWeight = FontWeight.Bold
                                                                )
                                                            }
                                                        }
                                                    }

                                                    else -> {
                                                        Surface(
                                                            shape = RoundedCornerShape(4.dp),
                                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(
                                                                alpha = 0.6f
                                                            )
                                                        ) {
                                                            Text(
                                                                text = "Upcoming",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                fontSize = 10.sp,
                                                                modifier = Modifier.padding(
                                                                    horizontal = 5.dp,
                                                                    vertical = 2.dp
                                                                )
                                                            )
                                                        }
                                                    }
                                                }
                                            }

                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = dateFormat.format(Date(schedule.periodTimestamp)),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = "-${formatter.format(schedule.depreciationAmount)}",
                                                style = MaterialTheme.financialTypography.small,
                                                fontWeight = FontWeight.Bold,
                                                color = finColors.expense
                                            )
                                            if (isDue) {
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Button(
                                                    onClick = {
                                                        viewModel.approveDepreciation(
                                                            schedule
                                                        )
                                                    },
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = MaterialTheme.colorScheme.primary
                                                    ),
                                                    shape = RoundedCornerShape(6.dp),
                                                    contentPadding = PaddingValues(
                                                        horizontal = 10.dp,
                                                        vertical = 2.dp
                                                    ),
                                                    modifier = Modifier.height(28.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Check,
                                                        contentDescription = "Approve",
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(3.dp))
                                                    Text(
                                                        "Approve",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            } else {
                                                Text(
                                                    text = "Book Value: ${formatter.format(schedule.bookValue)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    fontSize = 10.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    // Tab 1: Repairs & Maintenance
                    if (maintenanceHistory.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = "No Maintenance Records",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "No repair, servicing, or upkeep transactions linked to this asset yet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "All Service & Repair Logs",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "Total: ${formatter.format(assetBookValue?.lifetimeMaintenanceCost ?: 0.0)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = finColors.expense
                                    )
                                }
                            }

                            items(maintenanceHistory, key = { it.journal.id }) { tx ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    onClick = { onNavigateToTransactionDetail(tx.journal.id) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = tx.journal.description,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = dateFormat.format(Date(tx.journal.timestamp)),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        val debitAmount =
                                            tx.legs.sumOf { if (it.entryType == EntryType.DEBIT) it.amount else 0.0 }
                                        Text(
                                            text = "-${formatter.format(debitAmount)}",
                                            style = MaterialTheme.financialTypography.small,
                                            fontWeight = FontWeight.Bold,
                                            color = finColors.expense
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
