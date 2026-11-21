package com.fidluc.moneymanager.feature.accounts.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.DistributeFreeCashSheet
import com.fidluc.moneymanager.core.ui.components.LiquidReconciliationHeroCard
import com.fidluc.moneymanager.core.ui.components.MoneyManagerAlertDialog
import com.fidluc.moneymanager.core.ui.components.MoneyManagerDialogDefaults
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


@Composable
fun FundEnvelopeModalDialog(
    envelope: EnvelopeBalanceTuple,
    onDismiss: () -> Unit,
    onConfirm: (amount: Double, notes: String) -> Unit
) {
    var amountText by remember { mutableStateOf("") }
    var notesText by remember { mutableStateOf("") }

    MoneyManagerAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                "Fund Envelope: ${envelope.envelopeName}",
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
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
                enabled = (amountText.toDoubleOrNull() ?: 0.0) > 0.0,
                shape = MoneyManagerDialogDefaults.ButtonShape,
                colors = MoneyManagerDialogDefaults.confirmButtonColors()
            ) {
                Text("Allocate", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}
