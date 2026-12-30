package com.fidluc.moneymanager.feature.accounts.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.DistributeFreeCashSheet
import com.fidluc.moneymanager.core.ui.components.LiquidReconciliationHeroCard
import com.fidluc.moneymanager.core.ui.components.SectionHeader
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.data.database.model.EnvelopeBalanceTuple
import com.fidluc.moneymanager.feature.envelopes.EnvelopesTabUiState
import com.fidluc.moneymanager.ui.theme.financialColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnvelopesTabContent(
    uiState: EnvelopesTabUiState,
    onTransferFunds: (fromId: Long, toId: Long, amount: Double, notes: String) -> Boolean,
    onFundEnvelope: (envelopeId: Long, amount: Double, notes: String) -> Boolean,
    modifier: Modifier = Modifier,
    searchQuery: String = "",
    onNavigateToEditEnvelope: (envelopeId: Long) -> Unit = {},
    onNavigateToEnvelopeDetail: (envelopeId: Long) -> Unit = {},
    onNavigateToEnvelopeRules: () -> Unit = {},
    onShowMessage: (String) -> Unit = {}
) {
    val finColors = MaterialTheme.financialColors

    var showTransferDialog by remember { mutableStateOf(false) }
    var transferInitialToId by remember { mutableStateOf<Long?>(null) }
    var transferInitialFromId by remember { mutableStateOf<Long?>(null) }
    var transferInitialAmount by remember { mutableStateOf<Double?>(null) }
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
                onDistributeCashClick = { showDistributeSheet = true },
                onRulesClick = onNavigateToEnvelopeRules
            )
        }

        // Section Header (unified Envelopes view; optional target via envelope capAmount)
        item {
            SectionHeader(
                title = "Active Envelopes",
                badgeText = "${uiState.envelopes.size}",
                badgeColor = finColors.walletBlue,
                actionText = "Auto-Rules ›",
                onActionClick = onNavigateToEnvelopeRules,
                modifier = Modifier.padding(top = 2.dp)
            )
        }

        if (uiState.isLoading) {
            item(key = "env_loading", contentType = "loading") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                }
            }
        } else if (uiState.envelopes.isEmpty()) {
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
                        if (uiState.envelopes.size < 2) {
                            onShowMessage("Create at least two envelopes to transfer funds.")
                        } else {
                            transferInitialFromId = env.envelopeId
                            transferInitialToId = null
                            transferInitialAmount = null
                            showTransferDialog = true
                        }
                    },
                    onCoverDeficitClick = {
                        if (uiState.envelopes.size < 2) {
                            selectedFundingEnvelope = env
                        } else {
                            transferInitialFromId = null
                            transferInitialToId = env.envelopeId
                            transferInitialAmount = kotlin.math.abs(env.currentBalance)
                            showTransferDialog = true
                        }
                    },
                    onEditClick = { onNavigateToEditEnvelope(env.envelopeId) },
                    onDetailClick = { onNavigateToEnvelopeDetail(env.envelopeId) }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(32.dp)) }
    }

    // Modal Sheet: Inter-Envelope Transfer
    if (showTransferDialog && uiState.envelopes.size >= 2) {
        InterEnvelopeTransferSheet(
            envelopes = uiState.envelopes,
            initialFromId = transferInitialFromId,
            initialToId = transferInitialToId,
            initialAmount = transferInitialAmount,
            onDismiss = {
                showTransferDialog = false
                transferInitialFromId = null
                transferInitialToId = null
                transferInitialAmount = null
            },
            onConfirm = { fromId, toId, amount, note ->
                if (onTransferFunds(fromId, toId, amount, note)) {
                    showTransferDialog = false
                    transferInitialFromId = null
                    transferInitialToId = null
                    transferInitialAmount = null
                }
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
                if (onFundEnvelope(env.envelopeId, amount, note)) {
                    selectedFundingEnvelope = null
                }
            }
        )
    }

    // Modal Sheet: Distribute Free Cash into Envelopes
    if (showDistributeSheet) {
        DistributeFreeCashSheet(
            unallocatedCash = uiState.unallocatedCash,
            envelopes = uiState.envelopes,
            onDismiss = { showDistributeSheet = false },
            onFundEnvelope = { id, amt, notes ->
                onFundEnvelope(id, amt, notes)
            }
        )
    }
}
