package com.fidluc.moneymanager.feature.envelopes

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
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
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.DistributeFreeCashSheet
import com.fidluc.moneymanager.core.ui.components.FinanceCard
import com.fidluc.moneymanager.core.ui.components.LiquidReconciliationHeroCard
import com.fidluc.moneymanager.core.ui.components.SectionHeader
import com.fidluc.moneymanager.core.ui.icons.PrivacyEye
import com.fidluc.moneymanager.core.ui.icons.PrivacyEyeOff
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.ui.privacy.LocalSettingsActions
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.data.database.model.EnvelopeBalanceTuple
import com.fidluc.moneymanager.data.database.model.RuleType
import com.fidluc.moneymanager.feature.envelopes.components.CreateEnvelopeDialog
import com.fidluc.moneymanager.feature.envelopes.components.CreateRuleDialog
import com.fidluc.moneymanager.feature.envelopes.components.DetailedEnvelopeCard
import com.fidluc.moneymanager.feature.envelopes.components.FundEnvelopeDialog
import com.fidluc.moneymanager.feature.envelopes.components.GoalItemCard
import com.fidluc.moneymanager.feature.envelopes.components.TransferFundsDialog
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography
import kotlinx.coroutines.launch

/**
 * Virtual Envelopes budgeting screen featuring bucket cards, spending progress bars,
 * overspending deficit alerts, Financial Goals, and Income Auto-Rules tabs using HorizontalPager.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Suppress("UnusedMaterial3ScaffoldPaddingParameter")
@Composable
fun EnvelopesScreen(
    modifier: Modifier = Modifier,
    viewModel: EnvelopesViewModel,
    contentPadding: PaddingValues = PaddingValues(),
    onNavigateToEnvelopeDetail: (Long) -> Unit = {},
    onNavigateToEnvelopeRules: () -> Unit = {},
    onNavigateToCreateGoal: () -> Unit = {}
) {
    val envelopesState by viewModel.envelopesState.collectAsStateWithLifecycle()
    val goalsState by viewModel.goalsState.collectAsStateWithLifecycle()
    val rulesState by viewModel.rulesState.collectAsStateWithLifecycle()
    val momTrendsState by viewModel.momTrendsState.collectAsStateWithLifecycle()
    val userMessage by viewModel.userMessage.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val formatter = LocalFinancialPrivacyFormatter.current
    val settingsActions = LocalSettingsActions.current
    val finColors = MaterialTheme.financialColors
    val isPrivacyActive = formatter.isPrivacyActive

    val tabs = listOf("Trends", "Envelopes", "Goals", "Rules")
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    val coroutineScope = rememberCoroutineScope()

    var showCreateDialog by remember { mutableStateOf(false) }
    var showTransferDialog by remember { mutableStateOf(false) }
    var showDistributeSheet by remember { mutableStateOf(false) }
    var showCreateRuleDialog by remember { mutableStateOf(false) }
    var selectedFundingEnvelope by remember { mutableStateOf<EnvelopeBalanceTuple?>(null) }
    var selectedDrilldownEnvelope by remember { mutableStateOf<EnvelopeBalanceTuple?>(null) }

    LaunchedEffect(userMessage) {
        userMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    AppScreenContainer(
        snackbarHostState = snackbarHostState,
        floatingActionButton = {
            if (pagerState.currentPage == 1) {
                FloatingActionButton(
                    onClick = { showCreateDialog = true },
                    containerColor = finColors.walletBlue,
                    contentColor = Color.White,
                    shape = CircleShape
                ) {
                    Icon(Icons.Default.Add, contentDescription = "New Envelope")
                }
            }
        },
        contentPadding = contentPadding,
        modifier = modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // Header Title with Privacy Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Stats & Budgets",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                IconButton(onClick = { settingsActions.togglePrivacyMode() }) {
                    Icon(
                        imageVector = if (isPrivacyActive) Icons.Filled.PrivacyEyeOff else Icons.Filled.PrivacyEye,
                        contentDescription = "Toggle Privacy Mode",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

                // Tabs Header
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
                        0 -> { // Tab 0: Trends
                            val trendsState = momTrendsState
                            if (trendsState.isLoading) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                }
                            } else {
                                TrendsTabContent(
                                    trendsData = trendsState.trendsData,
                                    onPreviousMonth = { viewModel.onPreviousMonth() },
                                    onNextMonth = { viewModel.onNextMonth() },
                                    onCurrentMonth = { viewModel.onCurrentMonth() },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        1 -> { // Tab 1: Envelopes List
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                                contentPadding = screenListContentPadding(hasFab = true),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                item {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(
                                                text = "BUDGET OVERLAY",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                letterSpacing = 1.2.sp
                                            )
                                            Text(
                                                text = "Virtual Envelopes",
                                                style = MaterialTheme.typography.headlineSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onBackground
                                            )
                                        }

                                        if (envelopesState.envelopes.size >= 2) {
                                            OutlinedButton(
                                                onClick = { showTransferDialog = true },
                                                shape = RoundedCornerShape(20.dp),
                                                modifier = Modifier.border(
                                                    1.dp,
                                                    MaterialTheme.colorScheme.outline,
                                                    RoundedCornerShape(20.dp)
                                                )
                                            ) {
                                                Icon(
                                                    Icons.Default.PlayArrow,
                                                    contentDescription = "Transfer",
                                                    tint = finColors.income,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    "Transfer",
                                                    fontSize = 12.sp,
                                                    color = finColors.income,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                }

                                // Liquid Reconciliation Hero Card
                                item {
                                    LiquidReconciliationHeroCard(
                                        totalLiquidCash = envelopesState.totalLiquidCash,
                                        totalAllocated = envelopesState.totalAvailable,
                                        unallocatedCash = envelopesState.unallocatedCash,
                                        envelopes = envelopesState.envelopes,
                                        onDistributeCashClick = { showDistributeSheet = true },
                                        onTransferClick = if (envelopesState.envelopes.size >= 2) {
                                            { showTransferDialog = true }
                                        } else null,
                                        onRulesClick = onNavigateToEnvelopeRules
                                    )
                                }

                                if (envelopesState.envelopes.isNotEmpty()) {
                                    item {
                                        SectionHeader(
                                            title = "Envelopes",
                                            badgeText = "${envelopesState.envelopes.size}",
                                            badgeColor = finColors.walletBlue,
                                            modifier = Modifier.padding(top = 4.dp)
                                        )
                                    }
                                }

                                // Envelope List
                                if (envelopesState.envelopes.isEmpty()) {
                                    item {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(40.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "No envelopes created yet. Tap '+' to create your first budget envelope.",
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontSize = 14.sp
                                            )
                                        }
                                    }
                                } else {
                                    items(
                                        items = envelopesState.envelopes,
                                        key = { it.envelopeId },
                                        contentType = { "envelope_card" }
                                    ) { envelope ->
                                        DetailedEnvelopeCard(
                                            envelope = envelope,
                                            onFund = { selectedFundingEnvelope = envelope },
                                            onDrilldown = { onNavigateToEnvelopeDetail(envelope.envelopeId) }
                                        )
                                    }
                                }

                                item { Spacer(modifier = Modifier.height(80.dp)) }
                            }
                        }

                        2 -> { // Tab 2: Financial Goals
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                                contentPadding = screenListContentPadding(hasFab = true),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                item {
                                    FinanceCard {
                                        SectionHeader(
                                            title = "Savings & Replacement Goals",
                                            badgeColor = finColors.gold,
                                            actionText = "+ Create Goal",
                                            onActionClick = onNavigateToCreateGoal
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = "Emergency Fund, Device Replacement Reserve, and long-term targets with progress metrics.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                if (goalsState.goals.isEmpty()) {
                                    item {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(32.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "No active savings goals. Tap '+ Create Goal' above to track progress toward a target.",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                } else {
                                    items(
                                        items = goalsState.goals,
                                        key = { it.id },
                                        contentType = { "goal_card" }
                                    ) { goal ->
                                        val linkedEnvName =
                                            envelopesState.envelopes.find { it.envelopeId == goal.envelopeId }?.envelopeName
                                        GoalItemCard(
                                            goal = goal,
                                            envelopeName = linkedEnvName,
                                            formatter = formatter,
                                            onDelete = { viewModel.deleteGoal(goal) },
                                            onToggleComplete = { viewModel.toggleGoalCompleted(goal) }
                                        )
                                    }
                                }

                                item { Spacer(modifier = Modifier.height(80.dp)) }
                            }
                        }

                        3 -> { // Tab 3: Auto-Rules
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                                contentPadding = screenListContentPadding(hasFab = true),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                item {
                                    FinanceCard {
                                        SectionHeader(
                                            title = "Income Allocation Rules",
                                            badgeColor = finColors.income,
                                            actionText = "Manage Rules",
                                            onActionClick = onNavigateToEnvelopeRules
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = "Configure percentage and fixed amount rules to automatically distribute income across envelopes.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                if (rulesState.rules.isNotEmpty()) {
                                    item {
                                        SectionHeader(
                                            title = "Active Rules",
                                            badgeText = "${rulesState.rules.size}",
                                            badgeColor = finColors.income,
                                            modifier = Modifier.padding(top = 4.dp)
                                        )
                                    }
                                }

                                if (rulesState.rules.isEmpty()) {
                                    item {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(32.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "No allocation rules configured. Tap '+ Create Rule' above to automate income splitting.",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                } else {
                                    items(
                                        items = rulesState.rules,
                                        key = { it.id },
                                        contentType = { "rule_card" }
                                    ) { rule ->
                                        val targetEnv =
                                            envelopesState.envelopes.find { it.envelopeId == rule.envelopeId }
                                        FinanceCard(
                                            contentPadding = 14.dp
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column {
                                                    Text(
                                                        text = targetEnv?.envelopeName
                                                            ?: "Envelope #${rule.envelopeId}",
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Text(
                                                        text = if (rule.ruleType == RuleType.PERCENTAGE) "${rule.allocationValue}% of Income" else "${formatter.currencySymbol}${rule.allocationValue} Fixed Split",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = finColors.income,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }

                                                IconButton(onClick = { viewModel.deleteRule(rule) }) {
                                                    Icon(
                                                        Icons.Default.Delete,
                                                        contentDescription = "Delete Rule",
                                                        tint = finColors.rose,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                item { Spacer(modifier = Modifier.height(80.dp)) }
                            }
                        }
                    }
                }
            }
        }

        // Dialog: Create Envelope
        if (showCreateDialog) {
            CreateEnvelopeDialog(
                onDismiss = { showCreateDialog = false },
                onConfirm = { name, target ->
                    viewModel.createEnvelope(name, target)
                    showCreateDialog = false
                }
            )
        }

        // Dialog: Inter-Envelope Transfer
        if (showTransferDialog) {
            TransferFundsDialog(
                envelopes = envelopesState.envelopes,
                onDismiss = { showTransferDialog = false },
                onConfirm = { fromId, toId, amount ->
                    viewModel.transferBetweenEnvelopes(fromId, toId, amount)
                    showTransferDialog = false
                }
            )
        }

        // Dialog: Create Allocation Rule
        if (showCreateRuleDialog) {
            CreateRuleDialog(
                envelopes = envelopesState.envelopes,
                onDismiss = { showCreateRuleDialog = false },
                onConfirm = { envelopeId, ruleType, value ->
                    viewModel.createAllocationRule(envelopeId, ruleType, value)
                    showCreateRuleDialog = false
                }
            )
        }

        // Dialog: Fund Envelope
        selectedFundingEnvelope?.let { envelope ->
            FundEnvelopeDialog(
                envelope = envelope,
                onDismiss = { selectedFundingEnvelope = null },
                onConfirm = { amount ->
                    viewModel.allocateFunds(envelope.envelopeId, amount)
                    selectedFundingEnvelope = null
                }
            )
        }

    // Modal Sheet: Distribute Free Cash into Envelopes
    if (showDistributeSheet) {
        DistributeFreeCashSheet(
            unallocatedCash = envelopesState.unallocatedCash,
            envelopes = envelopesState.envelopes,
            onDismiss = { showDistributeSheet = false },
            onFundEnvelope = { envelopeId, amount, notes ->
                viewModel.allocateFunds(envelopeId, amount, notes)
            }
        )
    }

        // Modal Sheet: Envelope Account Source & Transaction Drilldown
        selectedDrilldownEnvelope?.let { env ->
            val transactions by viewModel.observeEnvelopeTransactions(env.envelopeId)
                .collectAsStateWithLifecycle(initialValue = emptyList())

            ModalBottomSheet(
                onDismissRequest = { selectedDrilldownEnvelope = null },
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
                                text = "${env.envelopeName} Drilldown",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Account funding and spending history",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Text(
                            text = formatter.format(env.currentBalance),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (env.currentBalance >= 0.0) finColors.income else finColors.expense
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    if (transactions.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No funding or spending transactions recorded for this envelope.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(
                                items = transactions,
                                key = { it.id },
                                contentType = { "transaction_row" }
                            ) { tx ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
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
                                                text = tx.notes.ifBlank { if (tx.amount > 0) "Envelope Funded" else "Envelope Spent" },
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = DateUtils.formatDate(
                                                    tx.timestamp,
                                                    "EEE, dd MMM yyyy"
                                                ),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        Text(
                                            text = (if (tx.amount > 0) "+" else "") + formatter.format(
                                                tx.amount
                                            ),
                                            style = MaterialTheme.financialTypography.small,
                                            fontWeight = FontWeight.Bold,
                                            color = if (tx.amount >= 0) finColors.income else finColors.expense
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
