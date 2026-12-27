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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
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
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.model.RuleType
import com.fidluc.moneymanager.feature.accounts.components.FundEnvelopeBottomSheet
import com.fidluc.moneymanager.feature.accounts.components.InterEnvelopeTransferSheet
import com.fidluc.moneymanager.feature.envelopes.components.EnvelopeHeroCard
import com.fidluc.moneymanager.feature.envelopes.components.EnvelopeMovementItem
import com.fidluc.moneymanager.ui.theme.financialColors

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
    onNavigateToCreateRule: () -> Unit = {}
) {
    val envelopeBalance by viewModel.envelopeBalance.collectAsStateWithLifecycle()
    val transactions by viewModel.transactions.collectAsStateWithLifecycle()
    val linkedAsset by viewModel.linkedAsset.collectAsStateWithLifecycle()
    val feederRules by viewModel.feederRules.collectAsStateWithLifecycle()
    val incomeCategoriesMap by viewModel.incomeCategoriesMap.collectAsStateWithLifecycle()
    val allEnvelopes by viewModel.allEnvelopes.collectAsStateWithLifecycle()
    val unallocatedCash by viewModel.unallocatedCash.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    var showTransferDialog by remember { mutableStateOf(false) }
    var transferInitialFromId by remember { mutableStateOf<Long?>(null) }
    var transferInitialToId by remember { mutableStateOf<Long?>(null) }
    var transferInitialAmount by remember { mutableStateOf<Double?>(null) }

    var showFundDialog by remember { mutableStateOf(false) }
    var showReleaseSheet by remember { mutableStateOf(false) }
    var fundInitialAmount by remember { mutableStateOf<Double?>(null) }
    var fundInitialNotes by remember { mutableStateOf<String?>(null) }

    var showArchiveConfirmDialog by remember { mutableStateOf(false) }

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
                                TopBarOverflowMenuItem(
                                    text = "Transfer",
                                    icon = Icons.Filled.SwapHoriz,
                                    onClick = {
                                        showOverflowMenu = false
                                        showTransferDialog = true
                                    }
                                )
                                if (env.currentBalance > 0.0) {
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
                            transferInitialFromId = env.envelopeId
                            transferInitialToId = null
                            transferInitialAmount = null
                            showTransferDialog = true
                        }
                    )
                }

                // Compact Linked Physical Asset Chip (if applicable)
                if (linkedAsset != null) {
                    item {
                        val asset = linkedAsset!!
                        val prefunded =
                            if (asset.purchaseCost > 0.0) ((env.currentBalance / asset.purchaseCost) * 100.0).toInt()
                                .coerceAtLeast(0) else 0
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = finColors.gold.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, finColors.gold.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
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
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Cost: ${formatter.formatExact(asset.purchaseCost)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(
                                    text = "$prefunded% Pre-Funded",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = finColors.gold
                                )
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
                            val pct =
                                com.fidluc.moneymanager.core.utils.FinancialMathUtils.roundFiat(rule.allocationValue)
                            if (pct % 1.0 == 0.0) "${pct.toInt()}%" else "${
                                com.fidluc.moneymanager.core.utils.formatFixed(
                                    pct,
                                    2
                                ).trimEnd('0').trimEnd('.')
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
                        EnvelopeMovementItem(transaction = tx)
                    }
                }

                item { Spacer(modifier = Modifier.height(20.dp)) }
            }
        }
    }

    // Modal Sheet: Inter-Envelope Transfer
    if (showTransferDialog && allEnvelopes.isNotEmpty()) {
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
