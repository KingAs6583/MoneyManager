package com.fidluc.moneymanager.feature.envelopes

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import com.fidluc.moneymanager.core.ui.components.FinanceCard
import com.fidluc.moneymanager.core.ui.components.SectionHeader
import com.fidluc.moneymanager.core.ui.privacy.FinancialPrivacyFormatter
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.screenPadding
import com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity
import com.fidluc.moneymanager.data.database.model.EnvelopeBalanceTuple
import com.fidluc.moneymanager.data.database.model.RuleType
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
    viewModel: EnvelopesViewModel,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    onNavigateToEnvelopeDetail: (Long) -> Unit = {},
    onNavigateToEnvelopeRules: () -> Unit = {}
) {
    val envelopesState by viewModel.envelopesState.collectAsStateWithLifecycle()
    val goalsState by viewModel.goalsState.collectAsStateWithLifecycle()
    val rulesState by viewModel.rulesState.collectAsStateWithLifecycle()
    val momTrendsState by viewModel.momTrendsState.collectAsStateWithLifecycle()
    val userMessage by viewModel.userMessage.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val privacyMode by viewModel.privacyMode.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    val tabs = listOf("Trends", "Envelopes", "Goals", "Rules")
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    val coroutineScope = rememberCoroutineScope()

    var showCreateDialog by remember { mutableStateOf(false) }
    var showTransferDialog by remember { mutableStateOf(false) }
    var showCreateRuleDialog by remember { mutableStateOf(false) }
    var selectedFundingEnvelope by remember { mutableStateOf<EnvelopeBalanceTuple?>(null) }
    var selectedDrilldownEnvelope by remember { mutableStateOf<EnvelopeBalanceTuple?>(null) }

    LaunchedEffect(userMessage) {
        userMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    val privacyFormatter = FinancialPrivacyFormatter(mode = privacyMode)

    CompositionLocalProvider(LocalFinancialPrivacyFormatter provides privacyFormatter) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            floatingActionButton = {
                if (pagerState.currentPage == 1) {
                    FloatingActionButton(
                        onClick = { showCreateDialog = true },
                        containerColor = finColors.walletBlue,
                        contentColor = Color.White,
                        shape = CircleShape,
                        modifier = Modifier.padding(bottom = contentPadding.calculateBottomPadding())
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "New Envelope")
                    }
                }
            },
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            modifier = modifier.fillMaxSize()
        ) { _ ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .screenPadding(contentPadding, bottomExtra = 0.dp)
            ) {
                // Header Title
                Text(
                    text = "Stats & Budgets",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )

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
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                item {
                                    FinanceCard {
                                        SectionHeader(
                                            title = "Monthly Budget Intelligence",
                                            badgeColor = finColors.income
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = "Real-time month-over-month income, expense, and envelope funding metrics.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                item { Spacer(modifier = Modifier.height(80.dp)) }
                            }
                        }

                        1 -> { // Tab 1: Envelopes List
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(14.dp),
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

                                // Budget Health Summary Hero Card
                                item {
                                    FinanceCard {
                                        SectionHeader(
                                            title = "Total Allocated Budget"
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = formatter.format(envelopesState.totalAvailable),
                                            style = MaterialTheme.typography.headlineMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )

                                        Spacer(modifier = Modifier.height(14.dp))

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column {
                                                Text(text = "Total Funded", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Text(
                                                    text = formatter.format(envelopesState.totalAllocated),
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = finColors.income
                                                )
                                            }
                                            Column(horizontalAlignment = Alignment.End) {
                                                Text(text = "Total Spent", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Text(
                                                    text = formatter.format(envelopesState.totalSpent),
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = finColors.rose
                                                )
                                            }
                                        }
                                    }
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
                                        envelopesState.envelopes,
                                        key = { it.envelopeId }) { envelope ->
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
                                modifier = Modifier.fillMaxSize()
                            ) {
                                item {
                                    FinanceCard {
                                        SectionHeader(
                                            title = "Savings & Replacement Goals",
                                            badgeColor = finColors.gold
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = "Emergency Fund, Device Replacement Reserve, and long-term targets with progress metrics.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                item { Spacer(modifier = Modifier.height(80.dp)) }
                            }
                        }

                        3 -> { // Tab 3: Auto-Rules
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(14.dp),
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
                                            text = "Configure percentage and fixed rupee rules to automatically distribute income across envelopes.",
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
                                    items(rulesState.rules, key = { it.id }) { rule ->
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
                                                        text = if (rule.ruleType == RuleType.PERCENTAGE) "${rule.allocationValue}% of Income" else "₹${rule.allocationValue} Fixed Split",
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
                            items(transactions, key = { it.id }) { tx ->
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
}

@Composable
fun DetailedEnvelopeCard(
    envelope: EnvelopeBalanceTuple,
    onFund: () -> Unit,
    onDrilldown: () -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val isOverspent = envelope.currentBalance < 0
    val progress =
        if (envelope.monthlyTarget > 0) (envelope.totalSpent / envelope.monthlyTarget).toFloat()
            .coerceIn(0f, 1f) else 0f

    FinanceCard(
        onClick = onDrilldown,
        borderColor = if (isOverspent) finColors.rose else MaterialTheme.colorScheme.outline.copy(
            alpha = 0.6f
        ),
        contentPadding = 16.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = envelope.envelopeName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (isOverspent) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "OVERSPENT",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = finColors.rose,
                        modifier = Modifier
                            .background(
                                finColors.rose.copy(alpha = 0.15f),
                                RoundedCornerShape(4.dp)
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Text(
                text = formatter.format(envelope.currentBalance),
                style = MaterialTheme.financialTypography.medium,
                color = if (isOverspent) finColors.rose else finColors.income
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (envelope.monthlyTarget > 0) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = if (isOverspent) finColors.rose else finColors.income,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Spent: ${formatter.format(envelope.totalSpent)}",
                    style = MaterialTheme.financialTypography.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Target: ${formatter.format(envelope.monthlyTarget)}",
                    style = MaterialTheme.financialTypography.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Quick Actions Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onDrilldown) {
                Text(
                    "Account Source History →",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = finColors.income
                )
            }

            OutlinedButton(
                onClick = onFund,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.height(34.dp)
            ) {
                Text("+ Fund", fontSize = 12.sp, color = finColors.income)
            }
        }
    }
}

@Composable
fun CreateRuleDialog(
    envelopes: List<EnvelopeBalanceTuple>,
    onDismiss: () -> Unit,
    onConfirm: (envelopeId: Long, ruleType: RuleType, value: Double) -> Unit
) {
    var selectedIndex by remember { mutableStateOf(0) }
    var ruleType by remember { mutableStateOf(RuleType.PERCENTAGE) }
    var valueText by remember { mutableStateOf("") }
    val finColors = MaterialTheme.financialColors

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                "New Income Allocation Rule",
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Select Target Envelope:",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                envelopes.forEachIndexed { idx, env ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedIndex = idx }
                            .padding(vertical = 4.dp)
                    ) {
                        Text(
                            text = env.envelopeName,
                            fontSize = 13.sp,
                            fontWeight = if (selectedIndex == idx) FontWeight.Bold else FontWeight.Normal,
                            color = if (selectedIndex == idx) finColors.income else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = valueText,
                    onValueChange = { valueText = it },
                    label = { Text(if (ruleType == RuleType.PERCENTAGE) "Allocation Percentage (%)" else "Fixed Amount (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val valNum = valueText.toDoubleOrNull() ?: return@Button
                    val envId = envelopes.getOrNull(selectedIndex)?.envelopeId ?: return@Button
                    onConfirm(envId, ruleType, valNum)
                },
                colors = ButtonDefaults.buttonColors(containerColor = finColors.income)
            ) {
                Text("Create Rule", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun CreateEnvelopeDialog(
    onDismiss: () -> Unit,
    onConfirm: (name: String, target: Double) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var targetText by remember { mutableStateOf("") }
    val finColors = MaterialTheme.financialColors

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Budget Envelope", color = MaterialTheme.colorScheme.onSurface) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Envelope Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { targetText = it },
                    label = { Text("Monthly Budget Target (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onConfirm(name, targetText.toDoubleOrNull() ?: 0.0)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = finColors.walletBlue)
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        containerColor = MaterialTheme.colorScheme.surface
    )
}

@Composable
fun TransferFundsDialog(
    envelopes: List<EnvelopeBalanceTuple>,
    onDismiss: () -> Unit,
    onConfirm: (fromId: Long, toId: Long, amount: Double) -> Unit
) {
    var fromIndex by remember { mutableStateOf(0) }
    var toIndex by remember { mutableStateOf(if (envelopes.size > 1) 1 else 0) }
    var amountText by remember { mutableStateOf("") }
    val finColors = MaterialTheme.financialColors

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Inter-Envelope Transfer", color = MaterialTheme.colorScheme.onSurface) },
        text = {
            Column {
                Text("Move funds between virtual buckets without affecting bank ledger.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                Spacer(modifier = Modifier.height(12.dp))
                Text("From: ${envelopes.getOrNull(fromIndex)?.envelopeName}", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Text("To: ${envelopes.getOrNull(toIndex)?.envelopeName}", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amount = amountText.toDoubleOrNull() ?: return@Button
                    val fromId = envelopes.getOrNull(fromIndex)?.envelopeId ?: return@Button
                    val toId = envelopes.getOrNull(toIndex)?.envelopeId ?: return@Button
                    if (fromId != toId) {
                        onConfirm(fromId, toId, amount)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = finColors.walletBlue)
            ) {
                Text("Transfer")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        containerColor = MaterialTheme.colorScheme.surface
    )
}

@Composable
fun FundEnvelopeDialog(
    envelope: EnvelopeBalanceTuple,
    onDismiss: () -> Unit,
    onConfirm: (amount: Double) -> Unit
) {
    var amountText by remember { mutableStateOf("") }
    val finColors = MaterialTheme.financialColors

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Fund ${envelope.envelopeName}", color = MaterialTheme.colorScheme.onSurface) },
        text = {
            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it },
                label = { Text("Allocation Amount (₹)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val amount = amountText.toDoubleOrNull() ?: return@Button
                    onConfirm(amount)
                },
                colors = ButtonDefaults.buttonColors(containerColor = finColors.income)
            ) {
                Text("Add Funds")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        containerColor = MaterialTheme.colorScheme.surface
    )
}
