package com.fidluc.moneymanager.feature.analytics.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.AccountAvatar
import com.fidluc.moneymanager.core.ui.components.FinancialListItem
import com.fidluc.moneymanager.core.ui.components.MoneyManagerModalBottomSheet
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.domain.privacy.PrivacyScalerMode
import com.fidluc.moneymanager.feature.analytics.BreakdownDomain
import com.fidluc.moneymanager.feature.analytics.CategoryBreakdownItem
import com.fidluc.moneymanager.feature.analytics.CategoryTrendBar
import com.fidluc.moneymanager.ui.theme.financialColors

/**
 * Modal Bottom Sheet for inspecting transactions belonging to a tapped category
 * within the active analytics period.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryTransactionSheet(
    modifier: Modifier = Modifier,
    category: CategoryBreakdownItem,
    domain: BreakdownDomain,
    transactions: List<JournalWithLegs>,
    trendBars: List<CategoryTrendBar> = emptyList(),
    onDismiss: () -> Unit,
    onNavigateToTransactionDetail: (Long) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val isExpense = domain == BreakdownDomain.EXPENSES
    val barColor = if (isExpense) finColors.expense else finColors.income

    MoneyManagerModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
        ) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    AccountAvatar(name = category.categoryName, size = 42.dp)
                    Spacer(modifier = Modifier.padding(start = 12.dp))
                    Column {
                        Text(
                            text = category.categoryName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (category.transactionCount > transactions.size) {
                                "Showing latest ${transactions.size} of ${category.transactionCount} transactions"
                            } else {
                                "${category.transactionCount} transactions"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = formatter.format(category.totalAmount),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = barColor
                )
            }

            if (trendBars.any { it.amount > 0.0 }) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text(
                            text = "12-MONTH TREND",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        val maxAmount = remember(trendBars) {
                            trendBars.maxOfOrNull { it.amount }?.coerceAtLeast(1.0) ?: 1.0
                        }
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(36.dp)
                        ) {
                            val count = trendBars.size.coerceAtLeast(1)
                            val slotW = size.width / count
                            val barW = (slotW * 0.55f).coerceAtLeast(4f)
                            val radius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                            trendBars.forEachIndexed { idx, bar ->
                                val ratio = (bar.amount / maxAmount).toFloat().coerceIn(0f, 1f)
                                val barH =
                                    (size.height * ratio).coerceAtLeast(if (bar.amount > 0.0) 3f else 1.5f)
                                val x = idx * slotW + (slotW - barW) / 2f
                                val y = size.height - barH
                                drawRoundRect(
                                    color = if (bar.amount > 0.0) barColor else barColor.copy(alpha = 0.2f),
                                    topLeft = Offset(x, y),
                                    size = Size(barW, barH),
                                    cornerRadius = radius
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (transactions.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No detailed records found for this category.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                ) {
                    items(
                        items = transactions,
                        key = { "tx_${it.journal.id}" },
                        contentType = { "category_tx_row" }
                    ) { item ->
                        val primaryLeg =
                            item.legs.firstOrNull { it.accountId == category.categoryId }
                                ?: item.legs.firstOrNull()
                        val legAmount = primaryLeg?.amount ?: 0.0
                        val isReversal = when {
                            primaryLeg == null -> false
                            isExpense -> primaryLeg.entryType == EntryType.CREDIT
                            else -> primaryLeg.entryType == EntryType.DEBIT
                        }
                        val signPrefix = when {
                            formatter.mode == PrivacyScalerMode.MASKED -> ""
                            isReversal -> if (isExpense) "+ " else "- "
                            else -> ""
                        }
                        val amountColor = when {
                            isReversal && isExpense -> finColors.income
                            isReversal -> finColors.expense
                            isExpense -> finColors.expense
                            else -> finColors.income
                        }

                        val dateFormatPattern = LocalDateFormat.current
                        FinancialListItem(
                            title = item.journal.description.ifBlank { category.categoryName },
                            subtitle = DateUtils.formatDateWithTime(
                                item.journal.timestamp,
                                dateFormatPattern,
                                "hh:mm a"
                            ),
                            amountText = "$signPrefix${formatter.format(legAmount)}",
                            amountColor = amountColor,
                            onClick = {
                                onDismiss()
                                onNavigateToTransactionDetail(item.journal.id)
                            }
                        )
                    }

                    if (category.transactionCount > transactions.size) {
                        item(key = "tx_truncated_notice") {
                            Text(
                                text = "Showing latest ${transactions.size} of ${category.transactionCount} transactions",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

