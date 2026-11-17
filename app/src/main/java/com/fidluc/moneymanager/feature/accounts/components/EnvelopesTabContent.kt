package com.fidluc.moneymanager.feature.accounts.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.AccountAvatar
import com.fidluc.moneymanager.core.ui.components.DistributeFreeCashSheet
import com.fidluc.moneymanager.core.ui.components.FinanceCard
import com.fidluc.moneymanager.core.ui.components.LiquidReconciliationHeroCard
import com.fidluc.moneymanager.core.ui.components.SectionHeader
import com.fidluc.moneymanager.core.ui.icons.ChevronRight
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.data.database.entity.GoalEntity
import com.fidluc.moneymanager.data.database.model.EnvelopeBalanceTuple
import com.fidluc.moneymanager.data.database.model.EnvelopeType
import com.fidluc.moneymanager.data.database.model.RolloverMode
import com.fidluc.moneymanager.feature.accounts.EnvelopesTabUiState
import com.fidluc.moneymanager.feature.envelopes.components.GoalItemCard
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography

@Composable
fun EnvelopesTabContent(
    uiState: EnvelopesTabUiState,
    onTransferFunds: (fromId: Long, toId: Long, amount: Double, notes: String) -> Unit,
    onFundEnvelope: (envelopeId: Long, amount: Double, notes: String) -> Unit,
    onNavigateToCreateGoal: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToEditEnvelope: (envelopeId: Long) -> Unit = {},
    onNavigateToEnvelopeDetail: (envelopeId: Long) -> Unit = {},
    onNavigateToEnvelopeRules: () -> Unit = {},
    onNavigateToEnvelopesHub: () -> Unit = {},
    onDeleteGoal: (GoalEntity) -> Unit = {},
    onToggleGoalCompleted: (GoalEntity) -> Unit = {}
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    var selectedSegment by remember { mutableIntStateOf(0) } // 0: Envelopes, 1: Goals
    var showTransferDialog by remember { mutableStateOf(false) }
    var showDistributeSheet by remember { mutableStateOf(false) }
    var selectedFundingEnvelope by remember { mutableStateOf<EnvelopeBalanceTuple?>(null) }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = screenListContentPadding(hasFab = true),
        modifier = modifier.fillMaxSize()
    ) {
        // Liquid Reconciliation Hero Card
        item {
            LiquidReconciliationHeroCard(
                totalLiquidCash = uiState.totalLiquidCash,
                totalAllocated = uiState.totalAllocatedEnvelopes,
                unallocatedCash = uiState.unallocatedCash,
                envelopes = uiState.envelopes,
                onDistributeCashClick = { showDistributeSheet = true },
                onTransferClick = if (uiState.envelopes.size >= 2) {
                    { showTransferDialog = true }
                } else null,
                onRulesClick = onNavigateToEnvelopeRules
            )
        }

        // Clean 2-Way Segment Row: 50% Envelopes | 50% Goals (Evenly spaced)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = selectedSegment == 0,
                    onClick = { selectedSegment = 0 },
                    label = {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "Envelopes (${uiState.envelopes.size})",
                                fontSize = 12.sp,
                                fontWeight = if (selectedSegment == 0) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = finColors.walletBlue.copy(alpha = 0.15f),
                        selectedLabelColor = finColors.walletBlue
                    ),
                    modifier = Modifier.weight(1f)
                )

                FilterChip(
                    selected = selectedSegment == 1,
                    onClick = { selectedSegment = 1 },
                    label = {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "Goals (${uiState.goals.size})",
                                fontSize = 12.sp,
                                fontWeight = if (selectedSegment == 1) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = finColors.gold.copy(alpha = 0.15f),
                        selectedLabelColor = finColors.gold
                    ),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Section Header with Zero-Emoji Action Button (Auto-Rules / New Goal)
        item {
            if (selectedSegment == 0) {
                SectionHeader(
                    title = "Active Envelopes",
                    badgeText = "${uiState.envelopes.size}",
                    badgeColor = finColors.walletBlue,
                    actionText = "Auto-Rules ›",
                    onActionClick = onNavigateToEnvelopeRules,
                    modifier = Modifier.padding(top = 2.dp)
                )
            } else {
                SectionHeader(
                    title = "Savings Goals",
                    badgeText = "${uiState.goals.size}",
                    badgeColor = finColors.gold,
                    actionText = "+ New Goal",
                    onActionClick = onNavigateToCreateGoal,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }

        if (selectedSegment == 0) {
            // ENVELOPES LIST
            if (uiState.envelopes.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No envelopes created yet. Tap '+' to create your first budget envelope.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp
                        )
                    }
                }
            } else {
                items(
                    items = uiState.envelopes,
                    key = { "env_${it.envelopeId}" },
                    contentType = { "envelope_card" }
                ) { env ->
                    InteractiveEnvelopeCard(
                        envelope = env,
                        onFundClick = { selectedFundingEnvelope = env },
                        onTransferClick = { showTransferDialog = true },
                        onEditClick = { onNavigateToEditEnvelope(env.envelopeId) },
                        onDetailClick = { onNavigateToEnvelopeDetail(env.envelopeId) }
                    )
                }
            }
        } else {
            // GOALS LIST
            if (uiState.goals.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No financial goals yet. Tap '+ New Goal' above to track targets.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp
                        )
                    }
                }
            } else {
                items(
                    items = uiState.goals,
                    key = { "goal_${it.id}" },
                    contentType = { "goal_card" }
                ) { goal ->
                    val linkedEnvName =
                        uiState.envelopes.find { it.envelopeId == goal.envelopeId }?.envelopeName
                    GoalItemCard(
                        goal = goal,
                        envelopeName = linkedEnvName,
                        formatter = formatter,
                        onDelete = { onDeleteGoal(goal) },
                        onToggleComplete = { onToggleGoalCompleted(goal) }
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    // Modal Sheet: Inter-Envelope Transfer
    if (showTransferDialog && uiState.envelopes.size >= 2) {
        InterEnvelopeTransferSheet(
            envelopes = uiState.envelopes,
            onDismiss = { showTransferDialog = false },
            onConfirm = { fromId, toId, amount, note ->
                onTransferFunds(fromId, toId, amount, note)
                showTransferDialog = false
            }
        )
    }

    // Modal Dialog: Fund Envelope
    selectedFundingEnvelope?.let { env ->
        FundEnvelopeModalDialog(
            envelope = env,
            onDismiss = { selectedFundingEnvelope = null },
            onConfirm = { amount, note ->
                onFundEnvelope(env.envelopeId, amount, note)
                selectedFundingEnvelope = null
            }
        )
    }

    // Modal Sheet: Distribute Free Cash into Envelopes
    if (showDistributeSheet) {
        DistributeFreeCashSheet(
            unallocatedCash = uiState.unallocatedCash,
            envelopes = uiState.envelopes,
            onDismiss = { showDistributeSheet = false },
            onFundEnvelope = onFundEnvelope
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InteractiveEnvelopeCard(
    envelope: EnvelopeBalanceTuple,
    onFundClick: () -> Unit,
    onTransferClick: () -> Unit,
    onEditClick: (() -> Unit)? = null,
    onDetailClick: (() -> Unit)? = null
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    var menuExpanded by remember { mutableStateOf(false) }

    FinanceCard(
        onClick = onDetailClick,
        contentPadding = 14.dp
    ) {
        Column {
            // Row 1: Icon/Avatar + Name + Badges on Left | Available Balance on Right
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    AccountAvatar(
                        name = envelope.envelopeName,
                        size = 36.dp
                    )

                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            text = envelope.envelopeName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(2.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = if (envelope.rolloverMode == RolloverMode.ACCUMULATE) {
                                    finColors.gold.copy(alpha = 0.12f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                }
                            ) {
                                Text(
                                    text = if (envelope.rolloverMode == RolloverMode.ACCUMULATE) "SINKING FUND" else "MONTHLY RESET",
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (envelope.rolloverMode == RolloverMode.ACCUMULATE) finColors.gold else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }

                            if (envelope.isProtected) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = finColors.gold.copy(alpha = 0.15f)
                                ) {
                                    Text(
                                        text = "PROTECTED",
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = finColors.gold,
                                        modifier = Modifier.padding(
                                            horizontal = 4.dp,
                                            vertical = 1.dp
                                        )
                                    )
                                }
                            }

                            if (envelope.envelopeType != EnvelopeType.SPENDING) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = finColors.walletBlue.copy(alpha = 0.12f)
                                ) {
                                    Text(
                                        text = when (envelope.envelopeType) {
                                            EnvelopeType.SAVINGS_GOAL -> "GOAL"
                                            EnvelopeType.ASSET_RESERVE -> "RESERVE"
                                            EnvelopeType.DEBT_PAYOFF -> "DEBT"
                                            EnvelopeType.SPENDING -> ""
                                        },
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = finColors.walletBlue,
                                        modifier = Modifier.padding(
                                            horizontal = 4.dp,
                                            vertical = 1.dp
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatter.formatOverview(envelope.currentBalance),
                        style = MaterialTheme.financialTypography.medium,
                        color = if (envelope.currentBalance >= 0) finColors.income else finColors.expense,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (envelope.currentBalance >= 0) "Available" else "Overspent",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (envelope.currentBalance >= 0) MaterialTheme.colorScheme.onSurfaceVariant else finColors.expense
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
            Spacer(modifier = Modifier.height(8.dp))

            // Row 2: Target & Cap Header (if set)
            if (envelope.monthlyTarget > 0.0 || envelope.capAmount > 0.0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (envelope.monthlyTarget > 0.0) {
                        Text(
                            text = "Target: ${formatter.formatOverview(envelope.monthlyTarget)}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }

                    if (envelope.capAmount > 0.0) {
                        Text(
                            text = "Cap: ${formatter.formatOverview(envelope.capAmount)}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
            }

            // Progress Bar with Percentage
            val progress = if (envelope.monthlyTarget > 0.0) {
                (envelope.currentBalance / envelope.monthlyTarget).coerceIn(0.0, 1.0).toFloat()
            } else if (envelope.capAmount > 0.0) {
                (envelope.currentBalance / envelope.capAmount).coerceIn(0.0, 1.0).toFloat()
            } else 0f

            if (envelope.monthlyTarget > 0.0 || envelope.capAmount > 0.0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = if (envelope.currentBalance < 0) finColors.expense else finColors.walletBlue,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                    Text(
                        text = "${(progress * 100).toInt()}%",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            // Metrics: Allocated & Spent
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Allocated: ${formatter.formatOverview(envelope.totalAllocated)}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Spent: ${formatter.formatOverview(envelope.totalSpent)}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
            Spacer(modifier = Modifier.height(8.dp))

            // Row 3: Action Buttons [+ Fund] [Move] and Menu ⋮
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onFundClick,
                        colors = ButtonDefaults.buttonColors(containerColor = finColors.income),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                        modifier = Modifier.height(28.dp)
                    ) {
                        Text("+ Fund", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = onTransferClick,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                        modifier = Modifier.height(28.dp)
                    ) {
                        Text("Move", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                if (onEditClick != null) {
                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                Icons.Default.MoreVert,
                                contentDescription = "Envelope Options",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Edit Envelope") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Edit,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onEditClick()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

private enum class EnvelopePickerTarget {
    SOURCE,
    DESTINATION
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InterEnvelopeTransferSheet(
    envelopes: List<EnvelopeBalanceTuple>,
    onDismiss: () -> Unit,
    onConfirm: (fromId: Long, toId: Long, amount: Double, notes: String) -> Unit,
    modifier: Modifier = Modifier,
    initialFromId: Long? = null,
    initialToId: Long? = null,
    initialAmount: Double? = null
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val defaultFrom = envelopes.firstOrNull { it.envelopeId == initialFromId }
        ?: envelopes.firstOrNull { !it.isProtected }
        ?: envelopes.first()
    var fromEnvelope by remember { mutableStateOf(defaultFrom) }
    var toEnvelope by remember {
        mutableStateOf(
            envelopes.firstOrNull { it.envelopeId == initialToId }
                ?: envelopes.firstOrNull { it.envelopeId != defaultFrom.envelopeId }
                ?: envelopes.first()
        )
    }
    var amountText by remember {
        mutableStateOf(
            if (initialAmount != null && initialAmount > 0.0) {
                String.format(java.util.Locale.US, "%.2f", initialAmount)
            } else ""
        )
    }
    var notesText by remember { mutableStateOf("") }

    var pickingTarget by remember { mutableStateOf<EnvelopePickerTarget?>(null) }
    var pickerSearchQuery by remember { mutableStateOf("") }

    val amount = amountText.toDoubleOrNull() ?: 0.0
    val isValid = amount > 0.0 &&
            fromEnvelope.envelopeId != toEnvelope.envelopeId &&
            !fromEnvelope.isProtected &&
            amount <= fromEnvelope.currentBalance

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = modifier
    ) {
        AnimatedContent(
            targetState = pickingTarget,
            label = "EnvelopePickerTransition"
        ) { target ->
            if (target != null) {
                // Envelope Selection & Search View
                val isSource = target == EnvelopePickerTarget.SOURCE
                val filteredEnvelopes = remember(envelopes, pickerSearchQuery) {
                    if (pickerSearchQuery.isBlank()) envelopes
                    else envelopes.filter {
                        it.envelopeName.contains(pickerSearchQuery, ignoreCase = true) ||
                                it.envelopeType.name.contains(pickerSearchQuery, ignoreCase = true)
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                        .imePadding(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        IconButton(onClick = {
                            pickingTarget = null
                            pickerSearchQuery = ""
                        }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back to transfer"
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Column {
                            Text(
                                text = if (isSource) "Select Source Envelope" else "Select Destination Envelope",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isSource) "Choose envelope to debit funds from" else "Choose envelope to receive funds",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    OutlinedTextField(
                        value = pickerSearchQuery,
                        onValueChange = { pickerSearchQuery = it },
                        placeholder = { Text("Search envelopes by name or type...") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        trailingIcon = {
                            if (pickerSearchQuery.isNotBlank()) {
                                IconButton(onClick = { pickerSearchQuery = "" }) {
                                    Icon(
                                        imageVector = Icons.Default.Clear,
                                        contentDescription = "Clear search"
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (filteredEnvelopes.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No envelopes match '$pickerSearchQuery'",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(380.dp)
                        ) {
                            items(
                                items = filteredEnvelopes,
                                key = { it.envelopeId },
                                contentType = { "envelope_selector_item" }
                            ) { env ->
                                val isCurrentlySelected =
                                    if (isSource) env.envelopeId == fromEnvelope.envelopeId else env.envelopeId == toEnvelope.envelopeId
                                val isDisabled = isSource && env.isProtected

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isCurrentlySelected) MaterialTheme.colorScheme.primaryContainer.copy(
                                        alpha = 0.35f
                                    )
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                    border = BorderStroke(
                                        width = if (isCurrentlySelected) 1.5.dp else 1.dp,
                                        color = if (isCurrentlySelected) finColors.income else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !isDisabled) {
                                            if (isSource) {
                                                fromEnvelope = env
                                            } else {
                                                toEnvelope = env
                                            }
                                            pickingTarget = null
                                            pickerSearchQuery = ""
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(
                                            horizontal = 14.dp,
                                            vertical = 12.dp
                                        ),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = env.envelopeName,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (isDisabled) MaterialTheme.colorScheme.onSurface.copy(
                                                        alpha = 0.4f
                                                    ) else MaterialTheme.colorScheme.onSurface
                                                )
                                                if (env.isProtected) {
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Surface(
                                                        shape = RoundedCornerShape(4.dp),
                                                        color = MaterialTheme.colorScheme.errorContainer
                                                    ) {
                                                        Text(
                                                            text = "Protected",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                                            modifier = Modifier.padding(
                                                                horizontal = 6.dp,
                                                                vertical = 2.dp
                                                            )
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = "Type: ${
                                                    env.envelopeType.name.lowercase()
                                                        .replaceFirstChar { it.uppercase() }
                                                }",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = formatter.format(env.currentBalance),
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isDisabled) MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                                    alpha = 0.4f
                                                ) else finColors.income
                                            )
                                            if (isCurrentlySelected) {
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = "Selected",
                                                    tint = finColors.income,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Main Transfer Form
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                        .imePadding()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Column {
                        Text(
                            text = "Transfer Between Envelopes",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Move virtual funds between budget buckets without affecting bank balances.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Source Envelope Card (Tap to pick)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Source Envelope (Debit)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { pickingTarget = EnvelopePickerTarget.SOURCE }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = fromEnvelope.envelopeName,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Available Balance: ${formatter.format(fromEnvelope.currentBalance)}${if (fromEnvelope.isProtected) " • Protected Reserve" else ""}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (fromEnvelope.isProtected) MaterialTheme.colorScheme.error else finColors.income
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Outlined.ChevronRight,
                                    contentDescription = "Select Source Envelope",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    if (fromEnvelope.isProtected) {
                        Text(
                            text = "Anti-stealing policy: This reserve envelope is protected. Funds cannot be transferred out of it.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    // Destination Envelope Card (Tap to pick)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Destination Envelope (Credit)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { pickingTarget = EnvelopePickerTarget.DESTINATION }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = toEnvelope.envelopeName,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Current Balance: ${formatter.format(toEnvelope.currentBalance)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Outlined.ChevronRight,
                                    contentDescription = "Select Destination Envelope",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // Transfer Amount Field & Quick Chips
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { amountText = it },
                            label = { Text("Transfer Amount (${formatter.currencySymbol})") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (fromEnvelope.currentBalance > 0.0) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val maxAmt = fromEnvelope.currentBalance
                                val quickAmounts =
                                    listOf(500.0, 1000.0, 2000.0).filter { it <= maxAmt }
                                quickAmounts.forEach { qAmt ->
                                    OutlinedButton(
                                        onClick = { amountText = qAmt.toLong().toString() },
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(
                                            horizontal = 8.dp,
                                            vertical = 2.dp
                                        ),
                                        modifier = Modifier.height(28.dp)
                                    ) {
                                        Text(
                                            "+${formatter.currencySymbol}${qAmt.toInt()}",
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        amountText = if (maxAmt % 1.0 == 0.0) maxAmt.toLong()
                                            .toString() else "%.2f".format(maxAmt)
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(
                                        horizontal = 8.dp,
                                        vertical = 2.dp
                                    ),
                                    modifier = Modifier.height(28.dp)
                                ) {
                                    Text(
                                        "Max Balance",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = notesText,
                        onValueChange = { notesText = it },
                        label = { Text("Notes (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    // Action Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                        ) {
                            Text("Cancel", fontWeight = FontWeight.SemiBold)
                        }

                        Button(
                            onClick = {
                                if (isValid) {
                                    onConfirm(
                                        fromEnvelope.envelopeId,
                                        toEnvelope.envelopeId,
                                        amount,
                                        notesText.ifBlank { "Inter-envelope transfer" }
                                    )
                                }
                            },
                            enabled = isValid,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = finColors.walletBlue),
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                        ) {
                            Text(
                                "Transfer Funds",
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Backward compatibility delegator for InterEnvelopeTransferDialog.
 */
@Composable
fun InterEnvelopeTransferDialog(
    envelopes: List<EnvelopeBalanceTuple>,
    onDismiss: () -> Unit,
    onConfirm: (fromId: Long, toId: Long, amount: Double, notes: String) -> Unit,
    initialFromId: Long? = null,
    initialToId: Long? = null,
    initialAmount: Double? = null
) {
    InterEnvelopeTransferSheet(
        envelopes = envelopes,
        onDismiss = onDismiss,
        onConfirm = onConfirm,
        initialFromId = initialFromId,
        initialToId = initialToId,
        initialAmount = initialAmount
    )
}

@Composable
fun FundEnvelopeModalDialog(
    envelope: EnvelopeBalanceTuple,
    onDismiss: () -> Unit,
    onConfirm: (amount: Double, notes: String) -> Unit
) {
    var amountText by remember { mutableStateOf("") }
    var notesText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Fund Envelope: ${envelope.envelopeName}", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Allocate unallocated liquid cash into this virtual budget envelope.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount to Allocate") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notesText,
                    onValueChange = { notesText = it },
                    label = { Text("Notes (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    if (amt > 0) {
                        onConfirm(amt, notesText.ifBlank { "Manual allocation" })
                    }
                },
                enabled = (amountText.toDoubleOrNull() ?: 0.0) > 0.0
            ) {
                Text("Allocate")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
