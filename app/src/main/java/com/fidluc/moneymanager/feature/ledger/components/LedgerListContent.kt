package com.fidluc.moneymanager.feature.ledger.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.privacy.FinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.feature.ledger.LedgerDayGroup
import com.fidluc.moneymanager.ui.theme.financialColors

private val LEDGER_TYPE_FILTERS = listOf(
    null to "All",
    "INCOME" to "Income",
    "EXPENSE" to "Expense",
    "TRANSFER" to "Transfer",
    "VOIDED" to "Voided"
)

@Composable
internal fun LedgerFilterChipsRow(
    selectedTransactionType: String?,
    selectedAccountId: Long?,
    accountMap: Map<Long, AccountEntity>,
    onTypeFilterSelect: (String?) -> Unit,
    onOpenAccountSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        items(
            items = LEDGER_TYPE_FILTERS,
            key = { it.second },
            contentType = { "type_filter_chip" }
        ) { (typeVal, label) ->
            val isSelected = selectedTransactionType == typeVal
            FilterChip(
                selected = isSelected,
                onClick = { onTypeFilterSelect(typeVal) },
                label = {
                    Text(
                        label,
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                modifier = Modifier.heightIn(min = 36.dp)
            )
        }

        item(key = "account_filter_chip", contentType = "account_filter_chip") {
            val selectedAccName = accountMap[selectedAccountId]?.name ?: "All Accounts"
            FilterChip(
                selected = selectedAccountId != null,
                onClick = onOpenAccountSheet,
                label = {
                    Text(
                        "Account: $selectedAccName",
                        fontSize = 11.sp,
                        fontWeight = if (selectedAccountId != null) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                trailingIcon = {
                    Icon(
                        imageVector = Icons.Default.ArrowDropDown,
                        contentDescription = "Select Account",
                        modifier = Modifier.size(18.dp)
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    containerColor = MaterialTheme.colorScheme.surface,
                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = Modifier.heightIn(min = 36.dp)
            )
        }
    }
}

@Composable
internal fun LedgerDueRemindersBanner(
    dueRemindersCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "$dueRemindersCount recurring rule(s) awaiting confirmation",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "Review",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun LedgerUncategorizedBanner(
    uncategorizedBankCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "$uncategorizedBankCount bank item(s) in Uncategorized",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "Clear",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.tertiary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun LedgerTransactionsLazyList(
    dayGroups: List<LedgerDayGroup>,
    effectiveAccountMap: Map<Long, AccountEntity>,
    isSelectionMode: Boolean,
    selectedJournalIds: Set<Long>,
    dueRemindersCount: Int,
    pendingSandboxCount: Int,
    uncategorizedBankCount: Int,
    hasMore: Boolean,
    formatter: FinancialPrivacyFormatter,
    onNavigateToScheduledRules: () -> Unit,
    onOpenSandbox: () -> Unit,
    onOpenUncategorizedQueue: () -> Unit,
    onToggleSelection: (Long) -> Unit,
    onEnterSelectionMode: (Long) -> Unit,
    onNavigateToTransactionDetail: (Long) -> Unit,
    onVoidTransaction: (Long) -> Unit,
    onDeleteTransaction: (Long) -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier
) {
    val finColors = MaterialTheme.financialColors
    val currentOnToggleSelection by rememberUpdatedState(onToggleSelection)
    val currentOnEnterSelectionMode by rememberUpdatedState(onEnterSelectionMode)
    val currentOnNavigateToDetail by rememberUpdatedState(onNavigateToTransactionDetail)
    val currentOnVoid by rememberUpdatedState(onVoidTransaction)
    val currentOnDelete by rememberUpdatedState(onDeleteTransaction)

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = screenListContentPadding(hasFab = true),
        modifier = modifier.fillMaxSize()
    ) {
        if (dueRemindersCount > 0) {
            item(key = "due_reminders_banner", contentType = "banner") {
                LedgerDueRemindersBanner(
                    dueRemindersCount = dueRemindersCount,
                    onClick = onNavigateToScheduledRules
                )
            }
        }
        if (uncategorizedBankCount > 0) {
            item(key = "uncategorized_bank_banner", contentType = "banner") {
                LedgerUncategorizedBanner(
                    uncategorizedBankCount = uncategorizedBankCount,
                    onClick = onOpenUncategorizedQueue
                )
            }
        }
        if (pendingSandboxCount > 0) {
            item(key = "sandbox_reminder_banner", contentType = "banner") {
                Surface(
                    onClick = onOpenSandbox,
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$pendingSandboxCount imported items in Sandbox",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Review →",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        dayGroups.forEach { group ->
            item(key = "header_${group.dayKey}", contentType = "day_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = group.dayHeaderTitle.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 1.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (group.dayIncome > 0.0) {
                            Text(
                                text = "In " + formatter.formatOverview(group.dayIncome),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = finColors.income,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (group.dayExpense > 0.0) {
                            Text(
                                text = "Out " + formatter.formatOverview(group.dayExpense),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = finColors.expense,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            items(
                items = group.transactions,
                key = { it.journal.id },
                contentType = { "transaction" }
            ) { tx ->
                val journalId = tx.journal.id
                val isSelected = journalId in selectedJournalIds
                val onCardClick = remember(isSelectionMode, journalId) {
                    if (isSelectionMode) {
                        { currentOnToggleSelection(journalId) }
                    } else {
                        null
                    }
                }
                val onLongClick = remember(journalId) {
                    { currentOnEnterSelectionMode(journalId) }
                }
                val onDetailClick = remember(journalId) {
                    { currentOnNavigateToDetail(journalId) }
                }
                val onVoid = remember(journalId) {
                    { currentOnVoid(journalId) }
                }
                val onDelete = remember(journalId) {
                    { currentOnDelete(journalId) }
                }
                LedgerTransactionCard(
                    transaction = tx,
                    accountMap = effectiveAccountMap,
                    isSelectionMode = isSelectionMode,
                    isSelected = isSelected,
                    onCardClick = onCardClick,
                    onLongClick = onLongClick,
                    onDetailClick = onDetailClick,
                    onVoid = onVoid,
                    onDelete = onDelete
                )
            }
        }

        if (hasMore) {
            item(
                key = "load_more_account_filtered",
                contentType = "load_more"
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    TextButton(onClick = onLoadMore) {
                        Text("Load more transactions")
                    }
                }
            }
        }
    }
}
