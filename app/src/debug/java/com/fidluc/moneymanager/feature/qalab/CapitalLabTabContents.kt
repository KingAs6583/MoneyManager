package com.fidluc.moneymanager.feature.qalab

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.achievements.AchievementBadge
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography

@Composable
internal fun CapitalLabEquityTab(
    uiState: CapitalTestLabUiState,
    onNavigateToTransactionDetail: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val dateFormat = LocalDateFormat.current
    val finColors = MaterialTheme.financialColors
    var selectedEquityAccountId by remember { mutableStateOf<Long?>(null) }

    val visibleJournals = remember(uiState.equityJournals, selectedEquityAccountId) {
        val targetId = selectedEquityAccountId
        if (targetId == null) uiState.equityJournals
        else uiState.equityJournals.filter { j -> j.legs.any { it.accountId == targetId } }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item(key = "equity_accounts_header") {
            LabSectionTitle("EQUITY ACCOUNTS (${uiState.equityAccounts.size})")
        }
        if (uiState.equityAccounts.isEmpty()) {
            item(key = "equity_accounts_empty") {
                Text(
                    text = "No AccountType.EQUITY accounts created yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(
                items = uiState.equityAccounts,
                key = { "eq_${it.account.id}" },
                contentType = { "equity_account_card" }
            ) { item ->
                val isSelected = selectedEquityAccountId == item.account.id
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    ),
                    border = if (isSelected) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            selectedEquityAccountId =
                                if (isSelected) null else item.account.id
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Text(
                                text = item.account.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${item.account.subType.name} • ID #${item.account.id}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = formatter.format(item.balance),
                            style = MaterialTheme.financialTypography.small,
                            fontWeight = FontWeight.Bold,
                            color = finColors.walletBlue,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        item(key = "equity_journals_header") {
            Spacer(modifier = Modifier.height(4.dp))
            LabSectionTitle("EQUITY & OPENING BALANCE JOURNALS (${visibleJournals.size})")
            selectedEquityAccountId?.let { filterId ->
                val filterName = uiState.accountNameMap[filterId] ?: "Equity #$filterId"
                FilterChip(
                    selected = true,
                    onClick = { selectedEquityAccountId = null },
                    label = { Text("Filtered: $filterName  ✕", fontSize = 11.sp) }
                )
            }
        }
        if (visibleJournals.isEmpty()) {
            item(key = "equity_journals_empty") {
                Text(
                    text = "No Opening Balances Equity journal entries yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(
                items = visibleJournals,
                key = { "j_${it.journal.id}" },
                contentType = { "equity_journal_card" }
            ) { jwl ->
                val debitTotal = remember(jwl.journal.id, jwl.legs) {
                    jwl.legs
                        .filter { it.entryType.name == "DEBIT" }
                        .sumOf { it.amount }
                }
                val legsSummary = remember(jwl.journal.id, jwl.legs, uiState.accountNameMap) {
                    jwl.legs.joinToString(" | ") { leg ->
                        val accName =
                            uiState.accountNameMap[leg.accountId] ?: "Acc#${leg.accountId}"
                        "${leg.entryType.name.take(2)} $accName"
                    }
                }
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigateToTransactionDetail(jwl.journal.id) }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = jwl.journal.description,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            )
                            Text(
                                text = formatter.format(debitTotal),
                                style = MaterialTheme.financialTypography.small,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Text(
                            text = "${
                                DateUtils.formatDate(
                                    jwl.journal.timestamp,
                                    dateFormat
                                )
                            } • ${jwl.journal.sourceType.name} • $legsSummary",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun CapitalLabAssetsAndQaTab(
    uiState: CapitalTestLabUiState,
    onNavigateToAssetHistory: (Long) -> Unit,
    onCalibrateEnvelope: (Long) -> Unit,
    onSimulateCelebration: (AchievementBadge) -> Unit,
    modifier: Modifier = Modifier
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item(key = "capitalized_assets_header") {
            LabSectionTitle("CAPITALIZED PHYSICAL ASSETS (${uiState.capitalizedAssets.size})")
        }
        if (uiState.capitalizedAssets.isEmpty()) {
            item(key = "capitalized_assets_empty") {
                Text(
                    text = "No capitalized physical assets recorded.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(
                items = uiState.capitalizedAssets,
                key = { "ast_${it.assetId}" },
                contentType = { "capitalized_asset_card" }
            ) { asset ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigateToAssetHistory(asset.assetId) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Text(
                                text = asset.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${asset.category.name} • Cost: ${formatter.format(asset.purchaseCost)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = formatter.format(asset.netBookValue),
                            style = MaterialTheme.financialTypography.small,
                            fontWeight = FontWeight.Bold,
                            color = finColors.income,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        item(key = "envelope_calibration_card") {
            Spacer(modifier = Modifier.height(4.dp))
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LabSectionTitle("ENVELOPE CALIBRATION & MILESTONE QA")
                    uiState.envelopeBalances.forEach { env ->
                        val isCalibrated = env.totalAllocated > 0.0 && env.totalSpent > 0.0
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            ) {
                                Text(
                                    text = env.envelopeName,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isCalibrated) "Calibrated" else "Uncalibrated",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isCalibrated) finColors.income else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!isCalibrated) {
                                Button(
                                    onClick = { onCalibrateEnvelope(env.envelopeId) },
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(
                                        horizontal = 10.dp,
                                        vertical = 4.dp
                                    )
                                ) {
                                    Text("Calibrate", fontSize = 11.sp)
                                }
                            }
                        }
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(
                                alpha = 0.2f
                            )
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onSimulateCelebration(AchievementBadge.ENVELOPE_MASTER) },
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Envelope Master", fontSize = 11.sp, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onSimulateCelebration(AchievementBadge.ZERO_DEBT_NIRVANA) },
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Zero Debt", fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LabSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        letterSpacing = 0.8.sp
    )
}
