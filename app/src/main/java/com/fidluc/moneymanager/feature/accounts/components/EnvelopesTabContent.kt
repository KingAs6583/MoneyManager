package com.fidluc.moneymanager.feature.accounts.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.DistributeFreeCashSheet
import com.fidluc.moneymanager.core.ui.components.FeatureInfoBottomSheet
import com.fidluc.moneymanager.core.ui.components.LiquidReconciliationHeroCard
import com.fidluc.moneymanager.core.ui.components.SectionHeader
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.data.database.entity.GoalEntity
import com.fidluc.moneymanager.data.database.model.EnvelopeBalanceTuple
import com.fidluc.moneymanager.feature.accounts.EnvelopesTabUiState
import com.fidluc.moneymanager.feature.envelopes.components.GoalItemCard
import com.fidluc.moneymanager.ui.theme.financialColors

@Composable
fun EnvelopesTabContent(
    uiState: EnvelopesTabUiState,
    onTransferFunds: (fromId: Long, toId: Long, amount: Double, notes: String) -> Unit,
    onFundEnvelope: (envelopeId: Long, amount: Double, notes: String) -> Unit,
    onNavigateToCreateGoal: () -> Unit,
    modifier: Modifier = Modifier,
    searchQuery: String = "",
    onNavigateToEditEnvelope: (envelopeId: Long) -> Unit = {},
    onNavigateToEnvelopeDetail: (envelopeId: Long) -> Unit = {},
    onNavigateToEnvelopeRules: () -> Unit = {},
    onNavigateToEnvelopesHub: () -> Unit = {},
    onEditGoal: (GoalEntity) -> Unit = {},
    onDeleteGoal: (GoalEntity) -> Unit = {},
    onToggleGoalCompleted: (GoalEntity) -> Unit = {}
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    var selectedSegment by remember { mutableIntStateOf(0) } // 0: Envelopes, 1: Goals
    var showCompletedGoals by remember { mutableStateOf(false) }
    var showTransferDialog by remember { mutableStateOf(false) }
    var transferInitialToId by remember { mutableStateOf<Long?>(null) }
    var transferInitialAmount by remember { mutableStateOf<Double?>(null) }
    var showDistributeSheet by remember { mutableStateOf(false) }
    var selectedFundingEnvelope by remember { mutableStateOf<EnvelopeBalanceTuple?>(null) }
    var showEnvelopesInfoSheet by remember { mutableStateOf(false) }

    if (showEnvelopesInfoSheet) {
        val sampleBank = formatter.formatExact(100000.0)
        val sampleEssentials = formatter.formatExact(60000.0)
        val sampleEmergency = formatter.formatExact(25000.0)
        val sampleFree = formatter.formatExact(15000.0)
        FeatureInfoBottomSheet(
            title = "Virtual Envelopes",
            summary = "Envelopes organize your liquid Bank & Cash money into spending and saving buckets without creating extra bank accounts.",
            bullets = listOf(
                "Total Liquid Cash always equals Allocated Envelopes + Free Buffer.",
                "Transfers between your own bank accounts or ATM withdrawals do not reduce envelopes.",
                "If envelopes exceed your bank cash, a Deficit banner alerts you to rebalance."
            ),
            exampleText = "$sampleBank in Bank = $sampleEssentials Essentials + $sampleEmergency Emergency + $sampleFree Free Buffer.",
            onDismissRequest = { showEnvelopesInfoSheet = false }
        )
    }

    val displayedGoals = if (showCompletedGoals) uiState.completedGoals else uiState.goals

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
                onRulesClick = onNavigateToEnvelopeRules,
                onInfoClick = { showEnvelopesInfoSheet = true }
            )
        }

        // Clean 2-Way Segment Row: 50% Envelopes | 50% Goals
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

        // Section Header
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        SectionHeader(
                            title = if (showCompletedGoals) "Completed Goals" else "Active Goals",
                            badgeText = "${displayedGoals.size}",
                            badgeColor = finColors.gold,
                            actionText = "+ New Goal",
                            onActionClick = onNavigateToCreateGoal
                        )
                    }
                    if (uiState.completedGoals.isNotEmpty() || showCompletedGoals) {
                        Spacer(modifier = Modifier.padding(start = 6.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showCompletedGoals = !showCompletedGoals }
                        ) {
                            Text(
                                text = if (showCompletedGoals) "Active (${uiState.goals.size})" else "Done (${uiState.completedGoals.size})",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        if (selectedSegment == 0) {
            if (uiState.envelopes.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (searchQuery.isNotBlank()) {
                                "No envelopes matching \"$searchQuery\""
                            } else {
                                "No envelopes created yet. Tap '+' to create your first budget envelope."
                            },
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
                        onTransferClick = {
                            transferInitialToId = null
                            transferInitialAmount = null
                            showTransferDialog = true
                        },
                        onCoverDeficitClick = {
                            transferInitialToId = env.envelopeId
                            transferInitialAmount = kotlin.math.abs(env.currentBalance)
                            showTransferDialog = true
                        },
                        onEditClick = { onNavigateToEditEnvelope(env.envelopeId) },
                        onDetailClick = { onNavigateToEnvelopeDetail(env.envelopeId) }
                    )
                }
            }
        } else {
            if (displayedGoals.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (searchQuery.isNotBlank()) {
                                "No goals matching \"$searchQuery\""
                            } else if (showCompletedGoals) {
                                "No completed goals yet."
                            } else {
                                "No financial goals yet. Tap '+ New Goal' above to track targets."
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp
                        )
                    }
                }
            } else {
                items(
                    items = displayedGoals,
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
                        onToggleComplete = { onToggleGoalCompleted(goal) },
                        onEdit = { onEditGoal(goal) }
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(32.dp)) }
    }

    // Modal Sheet: Inter-Envelope Transfer
    if (showTransferDialog && uiState.envelopes.size >= 2) {
        InterEnvelopeTransferSheet(
            envelopes = uiState.envelopes,
            initialToId = transferInitialToId,
            initialAmount = transferInitialAmount,
            onDismiss = {
                showTransferDialog = false
                transferInitialToId = null
                transferInitialAmount = null
            },
            onConfirm = { fromId, toId, amount, note ->
                onTransferFunds(fromId, toId, amount, note)
                showTransferDialog = false
                transferInitialToId = null
                transferInitialAmount = null
            }
        )
    }

    // Modal Sheet: Fund Envelope (Zero Popup AlertDialog Rule)
    selectedFundingEnvelope?.let { env ->
        FundEnvelopeBottomSheet(
            envelope = env,
            unallocatedCash = uiState.unallocatedCash,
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
