package com.fidluc.moneymanager.feature.envelopes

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AccountAvatar
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.EmptyStateView
import com.fidluc.moneymanager.core.ui.components.SectionHeader
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenu
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenuItem
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.icons.SwapHoriz
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.formatFixed
import com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity
import com.fidluc.moneymanager.data.database.model.EnvelopeMovementLedgerItem
import com.fidluc.moneymanager.data.database.model.EnvelopeType
import com.fidluc.moneymanager.data.database.model.RuleType
import com.fidluc.moneymanager.domain.envelope.EnvelopeGoalMath
import com.fidluc.moneymanager.feature.accounts.components.FundEnvelopeBottomSheet
import com.fidluc.moneymanager.feature.accounts.components.InterEnvelopeTransferSheet
import com.fidluc.moneymanager.feature.envelopes.components.EnvelopeBackfillSheet
import com.fidluc.moneymanager.feature.envelopes.components.EnvelopeHeroCard
import com.fidluc.moneymanager.feature.envelopes.components.EnvelopeMovementItem
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.launch

/**
 * Dedicated Full-Screen Envelope Drilldown Screen displaying detailed summary
 * health metrics, anti-depreciation policies, active feeder rules, and chronological
 * cash movement audit ledger.
 *
 * Virtual envelopes represent intentional claims against aggregate liquid cash,
 * decoupled from physical bank accounts and expense categories.
 * Strictly 100% vector icons, zero text emojis, decoupled granular StateFlows.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnvelopeDetailScreen(
    modifier: Modifier = Modifier,
    viewModel: EnvelopeDetailViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToEditEnvelope: (envelopeId: Long) -> Unit,
    onNavigateToCreateRule: () -> Unit = {},
    onNavigateToTransactionDetail: (journalId: Long) -> Unit = {}
) {
    val envelopeBalance by viewModel.envelopeBalance.collectAsStateWithLifecycle()
    val transactions by viewModel.transactions.collectAsStateWithLifecycle()
    val linkedAsset by viewModel.linkedAsset.collectAsStateWithLifecycle()
    val assetAccumulatedDepreciation by viewModel.assetAccumulatedDepreciation.collectAsStateWithLifecycle()
    val avgMonthlyInflow by viewModel.avgMonthlyInflow.collectAsStateWithLifecycle()
    val linkedDebtInfo by viewModel.linkedDebtInfo.collectAsStateWithLifecycle()
    val feederRules by viewModel.feederRules.collectAsStateWithLifecycle()
    val incomeCategoriesMap by viewModel.incomeCategoriesMap.collectAsStateWithLifecycle()
    val allEnvelopes by viewModel.allEnvelopes.collectAsStateWithLifecycle()
    val unallocatedCash by viewModel.unallocatedCash.collectAsStateWithLifecycle()
    val allAccounts by viewModel.allAccounts.collectAsStateWithLifecycle()
    val backfillPreview by viewModel.backfillPreview.collectAsStateWithLifecycle()
    val isApplyingBackfill by viewModel.isApplyingBackfill.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarScope = rememberCoroutineScope()
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    var showTransferDialog by remember { mutableStateOf(false) }
    var showBackfillSheet by remember { mutableStateOf(false) }
    var transferInitialFromId by remember { mutableStateOf<Long?>(null) }
    var transferInitialToId by remember { mutableStateOf<Long?>(null) }
    var transferInitialAmount by remember { mutableStateOf<Double?>(null) }

    var showFundDialog by remember { mutableStateOf(false) }
    var showReleaseSheet by remember { mutableStateOf(false) }
    var fundInitialAmount by remember { mutableStateOf<Double?>(null) }
    var fundInitialNotes by remember { mutableStateOf<String?>(null) }

    var showArchiveConfirmDialog by remember { mutableStateOf(false) }
    var pendingDeleteManualTx by remember {
        mutableStateOf<EnvelopeMovementLedgerItem?>(null)
    }

    LaunchedEffect(Unit) {
        viewModel.userMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    AppScreenContainer(
        topBar = {
            DrilldownTopBar(
                title = envelopeBalance?.envelopeName ?: "Envelope Details",
                subtitle = "Budget Movements",
                onNavigateBack = onNavigateBack,
                showPrivacyToggle = true,
                actions = {
                    InfoIconButton(
                        topic = HelpTopic.VIRTUAL_ENVELOPES,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                    envelopeBalance?.let { env ->
                        var showOverflowMenu by remember { mutableStateOf(false) }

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
                                    text = "Edit Envelope",
                                    icon = Icons.Default.Edit,
                                    onClick = {
                                        showOverflowMenu = false
                                        onNavigateToEditEnvelope(env.envelopeId)
                                    }
                                )
                                TopBarOverflowMenuItem(
                                    text = "Fund Envelope",
                                    icon = Icons.Default.Add,
                                    onClick = {
                                        showOverflowMenu = false
                                        showFundDialog = true
                                    }
                                )
                                if (!env.isProtected) {
                                    TopBarOverflowMenuItem(
                                        text = "Transfer",
                                        icon = Icons.Filled.SwapHoriz,
                                        onClick = {
                                            showOverflowMenu = false
                                            if (allEnvelopes.size < 2) {
                                                snackbarScope.launch {
                                                    snackbarHostState.showSnackbar("Create at least two envelopes to transfer funds.")
                                                }
                                            } else {
                                                transferInitialFromId = env.envelopeId
                                                transferInitialToId = null
                                                transferInitialAmount = null
                                                showTransferDialog = true
                                            }
                                        }
                                    )
                                }
                                if (env.currentBalance > 0.0 && !env.isProtected) {
                                    TopBarOverflowMenuItem(
                                        text = "Release to Unallocated Pool",
                                        icon = Icons.Filled.SwapHoriz,
                                        onClick = {
                                            showOverflowMenu = false
                                            showReleaseSheet = true
                                        }
                                    )
                                }
                                TopBarOverflowMenuItem(
                                    text = "Backfill from History",
                                    icon = Icons.Default.Add,
                                    onClick = {
                                        showOverflowMenu = false
                                        viewModel.clearBackfillPreview()
                                        showBackfillSheet = true
                                    }
                                )
                                TopBarOverflowMenuItem(
                                    text = "Archive Envelope",
                                    icon = Icons.Default.Delete,
                                    isDestructive = true,
                                    onClick = {
                                        showOverflowMenu = false
                                        showArchiveConfirmDialog = true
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
        if (envelopeBalance == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else {
            val env = envelopeBalance!!
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Tier 1: Hero Health, Balance, Badges & Mathematical Progress
                item {
                    EnvelopeHeroCard(
                        envelope = env,
                        onCoverDeficitFromPool = { deficitAmount ->
                            fundInitialAmount = deficitAmount
                            fundInitialNotes = "Cover deficit from unallocated pool"
                            showFundDialog = true
                        },
                        onFundClick = {
                            fundInitialAmount = null
                            fundInitialNotes = null
                            showFundDialog = true
                        },
                        onTransferClick = {
                            if (allEnvelopes.size < 2) {
                                snackbarScope.launch {
                                    snackbarHostState.showSnackbar("Create at least two envelopes to transfer funds.")
                                }
                            } else {
                                transferInitialFromId = env.envelopeId
                                transferInitialToId = null
                                transferInitialAmount = null
                                showTransferDialog = true
                            }
                        }
                    )
                }

                // Type-Specific Health Card (RESERVE / SAVINGS_GOAL)
                if (env.envelopeType == EnvelopeType.RESERVE && env.floorAmount > 0.0) {
                    item {
                        val metrics = remember(env.currentBalance, env.floorAmount) {
                            EnvelopeGoalMath.computeReserveFloorMetrics(
                                env.currentBalance,
                                env.floorAmount
                            )
                        }
                        val statusColor =
                            if (metrics.isAboveFloor) finColors.income else finColors.rose
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = statusColor.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.3f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = if (metrics.isAboveFloor) "ABOVE FLOOR" else "BELOW FLOOR",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = statusColor
                                    )
                                    Text(
                                        text = "Min Floor: ${formatter.formatExact(metrics.floorAmount)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "${if (metrics.bufferDelta >= 0.0) "+" else ""}${
                                        formatter.formatExact(
                                            metrics.bufferDelta
                                        )
                                    }",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = statusColor
                                )
                            }
                        }
                    }
                }

                if (env.envelopeType == EnvelopeType.SAVINGS_GOAL && (env.capAmount > 0.0 || env.targetDate != null)) {
                    item {
                        val effectiveMonthlyInflow =
                            if (avgMonthlyInflow > 0.0) avgMonthlyInflow else env.monthlyTarget
                        val metrics = remember(
                            env.currentBalance,
                            env.capAmount,
                            env.targetDate,
                            effectiveMonthlyInflow
                        ) {
                            EnvelopeGoalMath.computeSavingsGoalMetrics(
                                balance = env.currentBalance,
                                targetAmount = env.capAmount,
                                targetDate = env.targetDate,
                                avgMonthlyInflow = effectiveMonthlyInflow
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = finColors.walletBlue.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, finColors.walletBlue.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = if (metrics.isComplete) "Goal Reached" else "Remaining: ${
                                        formatter.formatExact(
                                            metrics.remainingGap
                                        )
                                    }",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                metrics.requiredMonthlyContribution?.let { need ->
                                    Text(
                                        text = "Required pace: ${formatter.formatExact(need)} / month",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                metrics.estimatedCompletionMillis?.let { eta ->
                                    val paceSuffix =
                                        if (avgMonthlyInflow <= 0.0 && env.monthlyTarget > 0.0) {
                                            " (at target pace)"
                                        } else {
                                            ""
                                        }
                                    Text(
                                        text = "Est. done: ${
                                            DateUtils.formatDate(eta, LocalDateFormat.current)
                                        }$paceSuffix",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = finColors.walletBlue
                                    )
                                }
                            }
                        }
                    }
                }

                if (env.envelopeType == EnvelopeType.DEBT_PAYOFF && (env.capAmount > 0.0 || env.linkedAccountId != null)) {
                    item {
                        val linkedName = remember(allAccounts, env.linkedAccountId) {
                            allAccounts.firstOrNull { it.id == env.linkedAccountId }?.name
                        }
                        val targetPrincipal = linkedDebtInfo?.remainingPrincipal ?: env.capAmount
                        val interestRate = linkedDebtInfo?.annualInterestRatePct ?: 0.0
                        val emiAmount = linkedDebtInfo?.emiAmount
                        val metrics =
                            remember(env.currentBalance, targetPrincipal, interestRate, emiAmount) {
                                EnvelopeGoalMath.computeDebtPayoffMetrics(
                                    reserveBalance = env.currentBalance,
                                    remainingPrincipal = targetPrincipal,
                                    annualInterestRatePct = interestRate,
                                    emiAmount = emiAmount
                                )
                            }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = finColors.rose.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, finColors.rose.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = linkedName?.let { "Linked: $it" }
                                        ?: "Debt Payoff Progress",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (targetPrincipal > 0.0) {
                                    Text(
                                        text = "Coverage: ${metrics.payoffCoveragePercent}% • Remaining: ${
                                            formatter.formatExact(
                                                metrics.remainingGap
                                            )
                                        }",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (metrics.estimatedInterestSaved > 0.0) {
                                    Text(
                                        text = "Est. interest saved: ${formatter.formatExact(metrics.estimatedInterestSaved)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = finColors.income
                                    )
                                }
                            }
                        }
                    }
                }

                // Compact Linked Physical Asset Chip (if applicable)
                if (linkedAsset != null) {
                    item {
                        val asset = linkedAsset!!
                        val reserveMetrics = remember(
                            env.currentBalance,
                            assetAccumulatedDepreciation,
                            asset.purchaseCost
                        ) {
                            EnvelopeGoalMath.computeAssetReserveMetrics(
                                reserveBalance = env.currentBalance,
                                accumulatedDepreciation = assetAccumulatedDepreciation,
                                purchaseCost = asset.purchaseCost
                            )
                        }
                        val borderColor =
                            if (reserveMetrics.isUnderfunded) finColors.rose.copy(alpha = 0.35f) else finColors.gold.copy(
                                alpha = 0.25f
                            )
                        val bgColor =
                            if (reserveMetrics.isUnderfunded) finColors.rose.copy(alpha = 0.08f) else finColors.gold.copy(
                                alpha = 0.08f
                            )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = bgColor,
                            border = BorderStroke(1.dp, borderColor),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        AccountAvatar(name = asset.assetName, size = 28.dp)
                                        Column {
                                            Text(
                                                text = asset.assetName,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "Cost: ${formatter.formatExact(asset.purchaseCost)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${reserveMetrics.prefundedPercent}% Pre-Funded",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = finColors.gold
                                    )
                                }
                                if (reserveMetrics.accumulatedDepreciation > 0.0) {
                                    Text(
                                        text = if (reserveMetrics.isUnderfunded) {
                                            "Accum. Depr.: ${formatter.formatExact(reserveMetrics.accumulatedDepreciation)} • Underfunded by ${
                                                formatter.formatExact(
                                                    reserveMetrics.shortfallVsDepreciation
                                                )
                                            }"
                                        } else {
                                            "Accum. Depr.: ${formatter.formatExact(reserveMetrics.accumulatedDepreciation)} • Fully Covered"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (reserveMetrics.isUnderfunded) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (reserveMetrics.isUnderfunded) finColors.rose else finColors.income
                                    )
                                }
                            }
                        }
                    }
                }

                // Active Feeder Rules Section
                item {
                    SectionHeader(
                        title = "Auto-Allocation Feeder Rules",
                        badgeText = "${feederRules.size}",
                        badgeColor = finColors.income,
                        actionText = "+ Add Rule",
                        onActionClick = onNavigateToCreateRule,
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }

                if (feederRules.isNotEmpty()) {
                    items(
                        items = feederRules,
                        key = { "rule_${it.id}" },
                        contentType = { "feeder_rule" }
                    ) { rule ->
                        val catName = incomeCategoriesMap[rule.incomeCategoryId] ?: "Income Stream"
                        val valueLabel = if (rule.ruleType == RuleType.PERCENTAGE) {
                            val pct = FinancialMathUtils.roundFiat(rule.allocationValue)
                            if (pct % 1.0 == 0.0) "${pct.toInt()}%" else "${
                                formatFixed(pct, 2).trimEnd('0').trimEnd('.')
                            }%"
                        } else {
                            formatter.formatExact(rule.allocationValue)
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "$catName • Priority #${rule.priority}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = valueLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = finColors.income
                                )
                            }
                        }
                    }
                }

                // Cash Movement Ledger Section Header
                item {
                    SectionHeader(
                        title = "Cash Movement Ledger",
                        badgeText = "${transactions.size}",
                        badgeColor = finColors.walletBlue,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }

                // Tier 5: Rich Transactions List
                if (transactions.isEmpty()) {
                    item {
                        EmptyStateView(
                            title = "No Cash Movements Yet",
                            subtitle = "Credits from income allocations and debits from expense transactions will appear here.",
                            modifier = Modifier.padding(vertical = 24.dp)
                        )
                    }
                } else {
                    items(
                        items = transactions,
                        key = { it.id },
                        contentType = { "envelope_movement" }
                    ) { tx ->
                        val journalId = tx.journalEntryId
                        val isManualOnly = journalId == null &&
                                tx.transferToEnvelopeId == null &&
                                tx.movementSource == EnvelopeTransactionEntity.SOURCE_MANUAL
                        EnvelopeMovementItem(
                            transaction = tx,
                            onClick = if (journalId != null) {
                                { onNavigateToTransactionDetail(journalId) }
                            } else {
                                null
                            },
                            onLongClick = if (isManualOnly) {
                                { pendingDeleteManualTx = tx }
                            } else {
                                null
                            }
                        )
                    }
                }

                item { Spacer(modifier = Modifier.height(20.dp)) }
            }
        }
    }

    // Modal Sheet: Inter-Envelope Transfer
    if (showTransferDialog && allEnvelopes.size >= 2) {
        InterEnvelopeTransferSheet(
            envelopes = allEnvelopes,
            initialFromId = transferInitialFromId,
            initialToId = transferInitialToId,
            initialAmount = transferInitialAmount,
            onDismiss = {
                showTransferDialog = false
                transferInitialFromId = null
                transferInitialToId = null
                transferInitialAmount = null
            },
            onConfirm = { fromId, toId, amount, notes ->
                if (viewModel.transferBetweenEnvelopes(fromId, toId, amount, notes)) {
                    showTransferDialog = false
                    transferInitialFromId = null
                    transferInitialToId = null
                    transferInitialAmount = null
                }
            }
        )
    }

    // Modal Sheet: Fund Envelope from Unallocated Cash Pool
    if (showFundDialog && envelopeBalance != null) {
        FundEnvelopeBottomSheet(
            envelope = envelopeBalance!!,
            unallocatedCash = unallocatedCash,
            initialAmount = fundInitialAmount,
            initialNotes = fundInitialNotes,
            onDismiss = {
                showFundDialog = false
                fundInitialAmount = null
                fundInitialNotes = null
            },
            onConfirm = { amount, notes ->
                if (viewModel.fundEnvelope(amount, notes)) {
                    showFundDialog = false
                    fundInitialAmount = null
                    fundInitialNotes = null
                }
            }
        )
    }

    // Modal Sheet: Release Funds to Unallocated Pool
    if (showReleaseSheet && envelopeBalance != null) {
        FundEnvelopeBottomSheet(
            envelope = envelopeBalance!!,
            unallocatedCash = unallocatedCash,
            isReleaseMode = true,
            onDismiss = { showReleaseSheet = false },
            onConfirm = { amount, notes ->
                if (viewModel.releaseToPool(amount, notes)) {
                    showReleaseSheet = false
                }
            }
        )
    }

    // Modal Sheet: One-Time Historical Backfill
    if (showBackfillSheet && envelopeBalance != null) {
        val env = envelopeBalance!!
        EnvelopeBackfillSheet(
            envelopeName = env.envelopeName,
            currentBalance = env.currentBalance,
            unallocatedCash = unallocatedCash,
            isProtected = env.isProtected,
            accounts = allAccounts,
            preview = backfillPreview,
            isApplying = isApplyingBackfill,
            onClearPreview = { viewModel.clearBackfillPreview() },
            onComputePreview = { accountId, startTime, endTime, isFill, isFixedAmount, value, skipExisting ->
                viewModel.computeBackfillPreview(
                    accountId = accountId,
                    startTime = startTime,
                    endTime = endTime,
                    isFill = isFill,
                    isFixedAmount = isFixedAmount,
                    value = value,
                    skipExistingLinked = skipExisting
                )
            },
            onApply = {
                viewModel.applyBackfillPreview {
                    showBackfillSheet = false
                }
            },
            onDismiss = {
                showBackfillSheet = false
                viewModel.clearBackfillPreview()
            }
        )
    }

    // Modal: Confirm Delete Manual Movement
    pendingDeleteManualTx?.let { tx ->
        ConfirmationDialog(
            title = "Delete Manual Movement?",
            message = "This removes this manual envelope-only entry (${formatter.formatExact(tx.amount)}) and updates the envelope balance. Physical ledger transactions are unaffected.",
            confirmButtonText = "Delete",
            isDestructive = true,
            onConfirm = {
                if (viewModel.deleteManualMovement(tx.id)) {
                    pendingDeleteManualTx = null
                }
            },
            onDismiss = { pendingDeleteManualTx = null }
        )
    }

    // Modal: Confirm Archive
    if (showArchiveConfirmDialog) {
        ConfirmationDialog(
            title = "Archive Envelope?",
            message = "Archiving will hide this envelope from the active list. Historical transactions remain preserved.",
            confirmButtonText = "Archive",
            isDestructive = true,
            onConfirm = {
                if (viewModel.archiveEnvelope(onSuccess = onNavigateBack)) {
                    showArchiveConfirmDialog = false
                }
            },
            onDismiss = { showArchiveConfirmDialog = false }
        )
    }
}
