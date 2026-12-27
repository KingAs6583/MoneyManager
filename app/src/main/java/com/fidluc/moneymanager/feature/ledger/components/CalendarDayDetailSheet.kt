package com.fidluc.moneymanager.feature.ledger.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.ui.components.MoneyManagerModalBottomSheet
import com.fidluc.moneymanager.core.ui.components.StandardTransactionCard
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.feature.ledger.CalendarDaySheetUiState
import com.fidluc.moneymanager.feature.ledger.CalendarDueEvent
import com.fidluc.moneymanager.feature.ledger.CalendarRecurringOccurrence
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarDayDetailSheet(
    state: CalendarDaySheetUiState,
    onDismiss: () -> Unit,
    onAddTransaction: (Long) -> Unit,
    onTransactionClick: (Long) -> Unit,
    onRecurringClick: () -> Unit,
    onDueEventClick: (CalendarDueEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val dateFormat = LocalDateFormat.current
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    val formattedDate = remember(state.dateMillis, dateFormat) {
        DateUtils.formatDate(state.dateMillis, dateFormat)
    }

    MoneyManagerModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = formattedDate,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val totalCount = state.transactions.size +
                            state.recurringItems.size +
                            state.dueEvents.size
                    Text(
                        text = if (totalCount == 0) "No items on this day" else "${
                            formatter.formatCount(
                                totalCount
                            )
                        } item(s)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Button(
                    onClick = { onAddTransaction(state.dateMillis) },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add")
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            val isEmpty = state.transactions.isEmpty() &&
                    state.recurringItems.isEmpty() &&
                    state.dueEvents.isEmpty()

            if (isEmpty) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Tap Add above to log an entry for $formattedDate.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (state.dueEvents.isNotEmpty()) {
                        item(key = "header_due", contentType = "section_header") {
                            Text(
                                text = "Due Bills & Loans",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        items(
                            items = state.dueEvents,
                            key = { "due_${it.id}_${it.isCreditCard}" },
                            contentType = { "due_event" }
                        ) { due ->
                            CalendarDueEventRow(
                                event = due,
                                formattedAmount = if (due.amount > 0.0) {
                                    formatter.formatExact(due.amount)
                                } else {
                                    "Due"
                                },
                                onClick = { onDueEventClick(due) }
                            )
                        }
                    }

                    if (state.recurringItems.isNotEmpty()) {
                        item(key = "header_recurring", contentType = "section_header") {
                            Text(
                                text = "Scheduled Recurring",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        items(
                            items = state.recurringItems,
                            key = { "rec_${it.ruleId}_${it.occurrenceMillis}" },
                            contentType = { "recurring_event" }
                        ) { rec ->
                            CalendarRecurringRow(
                                item = rec,
                                formattedAmount = formatter.formatExact(rec.amount),
                                amountColor = when {
                                    rec.isIncome -> finColors.income
                                    rec.isTransfer -> finColors.transfer
                                    else -> finColors.expense
                                },
                                onClick = onRecurringClick
                            )
                        }
                    }

                    if (state.transactions.isNotEmpty()) {
                        item(key = "header_tx", contentType = "section_header") {
                            Text(
                                text = "Transactions",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        items(
                            items = state.transactions,
                            key = { "tx_${it.journal.id}" },
                            contentType = { "transaction_card" }
                        ) { tx ->
                            StandardTransactionCard(
                                transaction = tx,
                                accountMap = state.accountMap,
                                showDate = false,
                                allowExpand = false,
                                onCardClick = { onTransactionClick(tx.journal.id) },
                                onDetailClick = { onTransactionClick(tx.journal.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarDueEventRow(
    event: CalendarDueEvent,
    formattedAmount: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Notifications,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = event.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = event.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = formattedAmount,
                style = MaterialTheme.financialTypography.small,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.error,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun CalendarRecurringRow(
    item: CalendarRecurringOccurrence,
    formattedAmount: String,
    amountColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Recurring Scheduled",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = formattedAmount,
                style = MaterialTheme.financialTypography.small,
                fontWeight = FontWeight.SemiBold,
                color = amountColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
