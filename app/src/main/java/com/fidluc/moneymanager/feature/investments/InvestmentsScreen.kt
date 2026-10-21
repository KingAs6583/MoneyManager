package com.fidluc.moneymanager.feature.investments

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AccountAvatar
import com.fidluc.moneymanager.core.ui.components.NetWorthSummaryCard
import com.fidluc.moneymanager.core.ui.components.StatCard
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.ui.privacy.PrivacyScalerMode
import com.fidluc.moneymanager.core.utils.screenPadding
import com.fidluc.moneymanager.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.database.model.AssetBookValueTuple
import com.fidluc.moneymanager.database.model.AssetCategory
import com.fidluc.moneymanager.database.model.EntryType
import com.fidluc.moneymanager.database.model.IntentTag
import com.fidluc.moneymanager.feature.dashboard.components.CreditUtilizationCard
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Enhanced Assets & Net Worth screen featuring:
 * - TopAppBar ("Assets & Net Worth")
 * - Net Worth Hero Card displayed ONLY on Overview tab
 * - Non-overflowing sub-tabs: [ Overview | Assets | Debts | Portfolio ]
 * - Full-screen modal sheets for creating Physical Assets and Security Positions (Zero Alert Rule)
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
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    // Short Sub-Tabs (Zero Friction Naming & Standard Font Size)
    val tabs = listOf("Overview", "Assets", "Debts", "Portfolio")
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    val coroutineScope = rememberCoroutineScope()

    var showAddSecuritySheet by remember { mutableStateOf(false) }
    var showAddAssetSheet by remember { mutableStateOf(false) }
    var showSpeedDialFab by remember { mutableStateOf(false) }
    var selectedAssetForHistory by remember { mutableStateOf<AssetBookValueTuple?>(null) }

    LaunchedEffect(uiState.userMessage) {
        uiState.userMessage?.let {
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
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = contentPadding.calculateBottomPadding())
            ) {
                AnimatedVisibility(visible = showSpeedDialFab) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = finColors.gold,
                            shadowElevation = 6.dp,
                            modifier = Modifier.clickable {
                                showSpeedDialFab = false
                                showAddAssetSheet = true
                            }
                        ) {
                            Text(
                                text = "+ Physical Asset",
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = finColors.income,
                            shadowElevation = 6.dp,
                            modifier = Modifier.clickable {
                                showSpeedDialFab = false
                                showAddSecuritySheet = true
                            }
                        ) {
                            Text(
                                text = "+ Stock / Security",
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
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
                    0 -> { // Tab 0: Overview (Shows Net Worth Hero Card ONLY here!)
                        val physicalVal = uiState.capitalizedAssets.sumOf { it.netBookValue }
                        val portfolioVal = uiState.totalPortfolioValue
                        val cashVal = (uiState.totalAssets - portfolioVal - physicalVal).coerceAtLeast(0.0)
                        val totalDist = (cashVal + physicalVal + portfolioVal).coerceAtLeast(1.0)

                        val cashPct = ((cashVal / totalDist) * 100).toInt()
                        val physicalPct = ((physicalVal / totalDist) * 100).toInt()
                        val portfolioPct = ((portfolioVal / totalDist) * 100).toInt()

                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            // Hero Net Worth Card (ONLY on Overview tab!)
                            item {
                                NetWorthSummaryCard(
                                    netWorth = uiState.netWorth,
                                    totalAssets = uiState.totalAssets,
                                    totalLiabilities = uiState.totalLiabilities,
                                    privacyMode = PrivacyScalerMode.NORMAL,
                                    onToggleMask = {},
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            // Proportional Wealth Distribution Bar
                            item {
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Text(
                                            text = "WEALTH DISTRIBUTION",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = finColors.income,
                                            letterSpacing = 1.sp
                                        )
                                        Spacer(modifier = Modifier.height(10.dp))

                                        // Multi-color proportional bar
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(12.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                        ) {
                                            if (cashPct > 0) {
                                                Box(
                                                    modifier = Modifier
                                                        .weight(cashPct.toFloat())
                                                        .fillMaxSize()
                                                ) {
                                                    Surface(color = finColors.walletBlue, modifier = Modifier.fillMaxSize()) {}
                                                }
                                            }
                                            if (physicalPct > 0) {
                                                Box(modifier = Modifier.weight(physicalPct.toFloat()).fillMaxSize()) {
                                                    Surface(color = finColors.gold, modifier = Modifier.fillMaxSize()) {}
                                                }
                                            }
                                            if (portfolioPct > 0) {
                                                Box(modifier = Modifier.weight(portfolioPct.toFloat()).fillMaxSize()) {
                                                    Surface(color = finColors.income, modifier = Modifier.fillMaxSize()) {}
                                                }
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(12.dp))

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("Cash $cashPct%", style = MaterialTheme.typography.labelSmall, color = finColors.walletBlue, fontWeight = FontWeight.Bold)
                                            Text("Physical $physicalPct%", style = MaterialTheme.typography.labelSmall, color = finColors.gold, fontWeight = FontWeight.Bold)
                                            Text("Stocks $portfolioPct%", style = MaterialTheme.typography.labelSmall, color = finColors.income, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            // Pending Depreciation Alert Banner
                            if (uiState.pendingDepreciationReviews.isNotEmpty()) {
                                item {
                                    Card(
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(1.dp, finColors.gold, RoundedCornerShape(16.dp))
                                    ) {
                                        Column(modifier = Modifier.padding(16.dp)) {
                                            Text(
                                                text = "PENDING DEPRECIATION RUNS",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = finColors.gold,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 1.sp
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            uiState.pendingDepreciationReviews.forEach { schedule ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(vertical = 4.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column {
                                                        Text(text = "Schedule #${schedule.periodIndex}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                                                        Text(text = "Amortization: ${formatter.format(schedule.depreciationAmount)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                    Button(
                                                        onClick = { viewModel.approveDepreciation(schedule) },
                                                        colors = ButtonDefaults.buttonColors(containerColor = finColors.income),
                                                        shape = RoundedCornerShape(8.dp),
                                                        modifier = Modifier.height(34.dp)
                                                    ) {
                                                        Icon(Icons.Default.Check, contentDescription = "Approve", modifier = Modifier.size(14.dp))
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text("Post", fontSize = 11.sp)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // 2x2 Quick Metrics Grid
                            item {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    StatCard(
                                        title = "Liquid Cash & Bank",
                                        value = formatter.format(cashVal),
                                        containerColor = finColors.walletBlue.copy(alpha = 0.12f),
                                        contentColor = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    StatCard(
                                        title = "Physical Assets",
                                        value = formatter.format(physicalVal),
                                        containerColor = finColors.gold.copy(alpha = 0.12f),
                                        contentColor = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            item {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    StatCard(
                                        title = "Portfolio Value",
                                        value = formatter.format(portfolioVal),
                                        containerColor = finColors.income.copy(alpha = 0.12f),
                                        contentColor = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    StatCard(
                                        title = "Total Debts",
                                        value = formatter.format(uiState.totalLiabilities),
                                        containerColor = finColors.expense.copy(alpha = 0.12f),
                                        contentColor = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            item { Spacer(modifier = Modifier.height(80.dp)) }
                        }
                    }

                    1 -> { // Tab 1: Physical Assets & Liquid Accounts
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            item {
                                Text(
                                    text = "CAPITALIZED PHYSICAL ASSETS (The Gold Rule)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    letterSpacing = 1.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (uiState.capitalizedAssets.isEmpty()) {
                                item {
                                    Text("No capitalized physical assets registered.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                                }
                            } else {
                                items(uiState.capitalizedAssets) { asset ->
                                    CapitalizedAssetCard(
                                        asset = asset,
                                        onLogMaintenanceClick = { onNavigateToAddMaintenance(asset.assetId) },
                                        onViewMaintenanceHistoryClick = { selectedAssetForHistory = asset }
                                    )
                                }
                            }

                            item {
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "LIQUID BANK & CASH ACCOUNTS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    letterSpacing = 1.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (uiState.assetAccounts.isEmpty()) {
                                item {
                                    Text("No liquid asset accounts found.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                                }
                            } else {
                                items(uiState.assetAccounts, key = { "liquid_${it.accountId}" }) { account ->
                                    Card(
                                        shape = RoundedCornerShape(14.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                                            .clickable { onNavigateToAccountDetail(account.accountId) }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                AccountAvatar(name = account.name, size = 40.dp)
                                                Column {
                                                    Text(
                                                        text = account.name,
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Text(
                                                        text = account.subType.name.replace("_", " "),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            Text(
                                                text = formatter.format(account.directBalance),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = if (account.directBalance >= 0.0) finColors.income else finColors.expense
                                            )
                                        }
                                    }
                                }
                            }

                            item { Spacer(modifier = Modifier.height(80.dp)) }
                        }
                    }

                    2 -> { // Tab 2: Liabilities & Debts
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            if (uiState.creditCards.isNotEmpty()) {
                                item {
                                    CreditUtilizationCard(cards = uiState.creditCards)
                                }
                            }

                            item {
                                Text(
                                    text = "LIABILITY & DEBT ACCOUNTS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    letterSpacing = 1.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (uiState.liabilityAccounts.isEmpty()) {
                                item {
                                    Text("No liability accounts recorded.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                                }
                            } else {
                                items(uiState.liabilityAccounts, key = { "liab_${it.accountId}" }) { account ->
                                    Card(
                                        shape = RoundedCornerShape(14.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                                            .clickable { onNavigateToAccountDetail(account.accountId) }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                AccountAvatar(name = account.name, size = 40.dp)
                                                Column {
                                                    Text(
                                                        text = account.name,
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Text(
                                                        text = account.subType.name.replace("_", " "),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            Text(
                                                text = formatter.format(account.directBalance),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = finColors.expense
                                            )
                                        }
                                    }
                                }
                            }

                            item { Spacer(modifier = Modifier.height(80.dp)) }
                        }
                    }

                    3 -> { // Tab 3: Portfolio (Securities & Dividends)
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            item {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    StatCard(
                                        title = "Portfolio Value",
                                        value = formatter.format(uiState.totalPortfolioValue),
                                        containerColor = finColors.walletBlue.copy(alpha = 0.12f),
                                        contentColor = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    StatCard(
                                        title = "Unrealized P&L",
                                        value = formatter.format(uiState.totalUnrealizedPnl),
                                        containerColor = if (uiState.totalUnrealizedPnl >= 0.0) finColors.income.copy(alpha = 0.12f) else finColors.expense.copy(alpha = 0.12f),
                                        contentColor = if (uiState.totalUnrealizedPnl >= 0.0) finColors.income else finColors.expense,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            item {
                                Text(
                                    text = "LONG-TERM WEALTH PORTFOLIO",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = finColors.income,
                                    letterSpacing = 1.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (uiState.longTermPositions.isEmpty()) {
                                item {
                                    Text("No long-term holdings recorded.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                                }
                            } else {
                                items(uiState.longTermPositions) { pos ->
                                    SecurityPositionCard(position = pos)
                                }
                            }

                            item {
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "ACTIVE TRADING POSITIONS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = finColors.gold,
                                    letterSpacing = 1.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (uiState.tradingPositions.isEmpty()) {
                                item {
                                    Text("No active trading positions recorded.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                                }
                            } else {
                                items(uiState.tradingPositions) { pos ->
                                    SecurityPositionCard(position = pos)
                                }
                            }

                            item {
                                Spacer(modifier = Modifier.height(10.dp))
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Text(
                                            text = "DIVIDENDS & CORPORATE ACTIONS",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = finColors.gold,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.sp
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = "Dividend payout streams, stock splits, and bonus share adjustments mapped directly to security positions.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            item { Spacer(modifier = Modifier.height(80.dp)) }
                        }
                    }
                }
            }
        }

        // Modal Sheet: Add Security Position (Full-Screen Form, Zero Alert Rule)
        if (showAddSecuritySheet) {
            ModalBottomSheet(
                onDismissRequest = { showAddSecuritySheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ) {
                AddSecuritySheetContent(
                    onDismiss = { showAddSecuritySheet = false },
                    onConfirm = { symbol, name, type, intent, qty, buyPrice, currPrice ->
                        viewModel.addSecurityPosition(symbol, name, type, intent, qty, buyPrice, currPrice)
                        showAddSecuritySheet = false
                    }
                )
            }
        }

        // Modal Sheet: Capitalize Physical Asset (Full-Screen Form, Zero Alert Rule)
        if (showAddAssetSheet) {
            ModalBottomSheet(
                onDismissRequest = { showAddAssetSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ) {
                AddAssetSheetContent(
                    onDismiss = { showAddAssetSheet = false },
                    onConfirm = { name, category, baseCost, frictional, months, salvage, quantity, unit, purity ->
                        viewModel.registerCapitalizedAsset(name, category, baseCost, frictional, months, salvage, quantity, unit, purity)
                        showAddAssetSheet = false
                    }
                )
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
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Maintenance History",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = selectedAsset.name,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Text(
                            text = "Total: ${formatter.format(selectedAsset.lifetimeMaintenanceCost)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = finColors.expense
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    if (maintenanceHistory.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No maintenance or repair records linked yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        val dateFormat = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(maintenanceHistory) { tx ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    onClick = {
                                        selectedAssetForHistory = null
                                        onNavigateToTransactionDetail(tx.journal.id)
                                    },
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

                                        val debitAmount = tx.legs.filter { it.entryType == EntryType.DEBIT }.sumOf { it.amount }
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

                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
fun SecurityPositionCard(position: InvestmentPositionEntity) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val currentVal = position.quantity * position.currentPrice
    val pnl = (position.currentPrice - position.averageBuyPrice) * position.quantity

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(text = position.symbol, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text(text = position.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    text = formatter.format(currentVal),
                    style = MaterialTheme.financialTypography.medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${position.quantity} units @ ${formatter.format(position.averageBuyPrice)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "P&L: ${if (pnl >= 0.0) "+" else ""}${formatter.format(pnl)}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (pnl >= 0.0) finColors.income else finColors.expense
                )
            }
        }
    }
}

@Composable
fun CapitalizedAssetCard(
    asset: AssetBookValueTuple,
    onLogMaintenanceClick: () -> Unit = {},
    onViewMaintenanceHistoryClick: () -> Unit = {}
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = asset.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Category: ${asset.category.name}" + if (asset.quantity > 1.0 || asset.unit != "UNITS") " • ${asset.quantity} ${asset.unit}${if (asset.purity.isNotBlank()) " (${asset.purity})" else ""}" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = formatter.format(asset.netBookValue),
                    style = MaterialTheme.financialTypography.medium,
                    color = finColors.gold
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Gross Cost: ${formatter.format(asset.purchaseCost)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Accum Amort: -${formatter.format(asset.accumulatedDepreciation)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = finColors.expense
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onViewMaintenanceHistoryClick,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Text(
                        text = "History (${formatter.format(asset.lifetimeMaintenanceCost)})",
                        fontSize = 11.sp
                    )
                }

                Button(
                    onClick = onLogMaintenanceClick,
                    colors = ButtonDefaults.buttonColors(containerColor = finColors.walletBlue),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Text("+ Log Repair / TCO", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun AddSecuritySheetContent(
    onDismiss: () -> Unit,
    onConfirm: (
        symbol: String,
        name: String,
        assetType: String,
        intent: IntentTag,
        quantity: Double,
        averageBuyPrice: Double,
        currentPrice: Double
    ) -> Unit
) {
    var symbol by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var quantityText by remember { mutableStateOf("") }
    var buyPriceText by remember { mutableStateOf("") }
    var currentPriceText by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Add Security Position", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = "Close")
            }
        }

        OutlinedTextField(
            value = symbol,
            onValueChange = { symbol = it.uppercase() },
            label = { Text("Symbol / Ticker") },
            placeholder = { Text("e.g. RELIANCE") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Company / Fund Name") },
            placeholder = { Text("e.g. Reliance Industries") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = quantityText,
                onValueChange = { quantityText = it },
                label = { Text("Quantity") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = buyPriceText,
                onValueChange = { buyPriceText = it },
                label = { Text("Buy Price (₹)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            )
        }

        OutlinedTextField(
            value = currentPriceText,
            onValueChange = { currentPriceText = it },
            label = { Text("Current Market Price (₹)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(8.dp))

        Button(
            onClick = {
                val qty = quantityText.toDoubleOrNull() ?: 0.0
                val buyP = buyPriceText.toDoubleOrNull() ?: 0.0
                val currP = currentPriceText.toDoubleOrNull().takeIf { it != null && it > 0.0 } ?: buyP
                if (symbol.isNotBlank() && qty > 0.0) {
                    onConfirm(symbol, name.ifBlank { symbol }, "EQUITY", IntentTag.LONG_TERM, qty, buyP, currP)
                }
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Text("Add Security Position", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }

        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
fun AddAssetSheetContent(
    onDismiss: () -> Unit,
    onConfirm: (
        name: String,
        category: AssetCategory,
        baseCost: Double,
        frictionalCost: Double,
        amortizationMonths: Int,
        salvageValue: Double,
        quantity: Double,
        quantityUnit: String,
        purityKarats: String
    ) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var costText by remember { mutableStateOf("") }
    var monthsText by remember { mutableStateOf("36") }
    var quantityText by remember { mutableStateOf("1.0") }
    var unitText by remember { mutableStateOf("Units") }
    var purityText by remember { mutableStateOf("") }
    var showQuantityDetails by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Capitalize Physical Asset", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = "Close")
            }
        }

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Asset Name") },
            placeholder = { Text("e.g. MacBook Pro M3 / Gold Bullion") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = costText,
            onValueChange = { costText = it },
            label = { Text("Purchase Cost (₹)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = monthsText,
            onValueChange = { monthsText = it },
            label = { Text("Amortization Period (Months)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )

        // Collapsible Section: Quantity, Unit & Purity (for Gold, Land, Bullion, Stock Items)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { showQuantityDetails = !showQuantityDetails }
                .padding(vertical = 4.dp)
        ) {
            Text(
                text = if (showQuantityDetails) "- Hide Quantity & Unit Pricing" else "+ Add Quantity, Unit & Purity (Gold, Land, Stock Items)",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }

        AnimatedVisibility(visible = showQuantityDetails) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = quantityText,
                        onValueChange = { quantityText = it },
                        label = { Text("Quantity") },
                        placeholder = { Text("1.0") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )

                    OutlinedTextField(
                        value = unitText,
                        onValueChange = { unitText = it },
                        label = { Text("Unit") },
                        placeholder = { Text("Grams / Sq.Ft / Units") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = purityText,
                    onValueChange = { purityText = it },
                    label = { Text("Purity / Grade (Optional)") },
                    placeholder = { Text("e.g. 24K Gold / 999 Fine") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Button(
            onClick = {
                val cost = costText.toDoubleOrNull() ?: 0.0
                val months = monthsText.toIntOrNull() ?: 36
                val qty = quantityText.toDoubleOrNull() ?: 1.0
                if (name.isNotBlank() && cost > 0.0) {
                    onConfirm(name, AssetCategory.ELECTRONICS, cost, 0.0, months, 0.0, qty, unitText.ifBlank { "Units" }, purityText)
                }
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Text("Capitalize Physical Asset", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }

        Spacer(modifier = Modifier.height(20.dp))
    }
}
