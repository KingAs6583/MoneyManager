package com.fidluc.moneymanager.feature.accounts.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.FinancialListItem
import com.fidluc.moneymanager.core.ui.components.SectionHeader
import com.fidluc.moneymanager.core.ui.components.StandardTransactionCard
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.formatFixed
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.feature.accounts.AccountCategorySliceSection
import com.fidluc.moneymanager.feature.accounts.AccountFlowRange
import com.fidluc.moneymanager.feature.accounts.AccountMonthlyFlowRow
import com.fidluc.moneymanager.feature.accounts.AccountMonthlyFlowTabUiState
import com.fidluc.moneymanager.feature.accounts.AccountSliceGroup
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.collections.immutable.ImmutableList
import kotlin.math.abs

@Composable
internal fun AccountTransactionsTab(
    transactions: ImmutableList<JournalWithLegs>,
    viewingAccountId: Long,
    accountEntity: AccountEntity?,
    onNavigateToTransactionDetail: (journalId: Long) -> Unit,
    modifier: Modifier = Modifier,
    accountMap: Map<Long, AccountEntity> = emptyMap(),
    runningBalances: Map<Long, Double> = emptyMap(),
    hasMore: Boolean = false,
    onLoadMore: () -> Unit = {}
) {
    if (transactions.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "No transactions linked to this account for this period.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        val effectiveMap = remember(accountMap, accountEntity) {
            if (accountMap.isNotEmpty()) accountMap
            else if (accountEntity != null) mapOf(accountEntity.id to accountEntity)
            else emptyMap()
        }
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = screenListContentPadding(hasFab = false),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(
                items = transactions,
                key = { "acc_tx_${it.journal.id}" },
                contentType = { "transaction" }
            ) { item ->
                StandardTransactionCard(
                    transaction = item,
                    accountMap = effectiveMap,
                    viewingAccountId = viewingAccountId,
                    allowExpand = true,
                    runningBalance = runningBalances[item.journal.id],
                    onCardClick = { onNavigateToTransactionDetail(item.journal.id) },
                    onDetailClick = { onNavigateToTransactionDetail(item.journal.id) }
                )
            }
            if (hasMore) {
                item(key = "acc_tx_load_more") {
                    OutlinedButton(
                        onClick = onLoadMore,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Text("Load More Transactions")
                    }
                }
            }
        }
    }
}

@Composable
internal fun AccountCategorySlicesTab(
    sections: ImmutableList<AccountCategorySliceSection>,
    isLoading: Boolean = false
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    when {
        isLoading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        }

        sections.isEmpty() -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No activity breakdowns available for this account for this period.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        else -> {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = screenListContentPadding(hasFab = false),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                sections.forEach { section ->
                    val isGrossSection = section.group == AccountSliceGroup.PEOPLE_P2P ||
                            section.group == AccountSliceGroup.TRANSFERS_AND_LOANS
                    item(
                        key = "slice_hdr_${section.group.name}",
                        contentType = "slice_section_header"
                    ) {
                        val badgeText = remember(section, formatter, isGrossSection) {
                            if (isGrossSection) {
                                buildList(2) {
                                    if (section.totalIn > 0.0001) add("In ${formatter.format(section.totalIn)}")
                                    if (section.totalOut > 0.0001) add(
                                        "Out ${
                                            formatter.format(
                                                section.totalOut
                                            )
                                        }"
                                    )
                                }.joinToString(" · ")
                            } else {
                                val rawTotal = formatter.format(abs(section.totalAmount))
                                val formattedTotal =
                                    if (section.totalAmount < -0.005 && !rawTotal.contains('•')) {
                                        "-$rawTotal"
                                    } else {
                                        rawTotal
                                    }
                                val hasMixedDirections =
                                    section.items.any { it.isOutflow } &&
                                            section.items.any { !it.isOutflow }
                                val netSuffix = if (hasMixedDirections) " net" else ""
                                "${section.items.size} • $formattedTotal$netSuffix"
                            }
                        }
                        SectionHeader(
                            title = section.group.title,
                            badgeText = badgeText
                        )
                    }

                    items(
                        items = section.items,
                        key = { "slice_${it.categoryId}_${it.directionKey}" },
                        contentType = { "category_slice" }
                    ) { slice ->
                        val amountColor =
                            if (slice.isOutflow) finColors.expense else finColors.income
                        val subtitle = remember(slice.subTypeLabel, slice.directionLabel) {
                            listOf(slice.subTypeLabel, slice.directionLabel)
                                .filter { it.isNotBlank() }
                                .joinToString(" • ")
                        }
                        val pctSuffix = when (slice.directionKey) {
                            "IN" -> " in"
                            "OUT" -> " out"
                            else -> ""
                        }
                        FinancialListItem(
                            title = slice.categoryName,
                            subtitle = subtitle,
                            amountText = formatter.format(abs(slice.totalAmount)),
                            amountColor = amountColor,
                            expandedContentSlot = {
                                Column {
                                    LinearProgressIndicator(
                                        progress = {
                                            (slice.percentageOfTotal / 100.0).toFloat()
                                                .coerceIn(0f, 1f)
                                        },
                                        color = amountColor,
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "${
                                            formatFixed(
                                                slice.percentageOfTotal,
                                                1
                                            )
                                        }% of ${section.group.title.lowercase()}$pctSuffix",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        )
                    }
                }
                item(key = "slices_bottom_spacer") { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
internal fun AccountMonthlyFlowTab(
    state: AccountMonthlyFlowTabUiState,
    onRangeChange: (AccountFlowRange) -> Unit,
    onOpenTransactions: (monthKey: String) -> Unit,
    onOpenBreakdown: (monthKey: String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = state.range == AccountFlowRange.FY,
                onClick = { onRangeChange(AccountFlowRange.FY) },
                label = {
                    Text(
                        text = state.fyLabel.ifBlank { "FY" },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                modifier = Modifier.heightIn(min = 32.dp)
            )
            FilterChip(
                selected = state.range == AccountFlowRange.ALL_MONTHS,
                onClick = { onRangeChange(AccountFlowRange.ALL_MONTHS) },
                label = {
                    Text(
                        text = "All Months",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                modifier = Modifier.heightIn(min = 32.dp)
            )
        }

        when {
            state.isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }

            state.rows.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No monthly activity found for this range.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = screenListContentPadding(hasFab = false),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        items = state.rows,
                        key = { "flow_${it.monthKey}" },
                        contentType = { "monthly_flow_row" }
                    ) { row ->
                        AccountMonthlyFlowCard(
                            row = row,
                            isLiability = state.isLiability,
                            onOpenTransactions = { onOpenTransactions(row.monthKey) },
                            onOpenBreakdown = { onOpenBreakdown(row.monthKey) }
                        )
                    }
                    item(key = "flow_bottom_spacer") { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        }
    }
}

@Composable
private fun AccountMonthlyFlowCard(
    row: AccountMonthlyFlowRow,
    isLiability: Boolean,
    onOpenTransactions: () -> Unit,
    onOpenBreakdown: () -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    val inLabel = if (isLiability) "Charges" else "In"
    val outLabel = if (isLiability) "Payments" else "Out"
    val closingLabel = if (isLiability) "Bal" else "Closing"
    val deltaLabel = if (isLiability) "Bal Δ" else "Net"

    val deltaColor = if (isLiability) {
        when {
            row.netDelta > 0.005 -> finColors.expense
            row.netDelta < -0.005 -> finColors.income
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
    } else {
        when {
            row.netDelta > 0.005 -> finColors.income
            row.netDelta < -0.005 -> finColors.expense
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
    }

    val rawDelta = formatter.format(abs(row.netDelta))
    val signedDeltaText = if (rawDelta.contains('•')) {
        "$deltaLabel $rawDelta"
    } else {
        val sign = when {
            row.netDelta > 0.005 -> "+"
            row.netDelta < -0.005 -> "-"
            else -> ""
        }
        "$deltaLabel $sign$rawDelta"
    }

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenTransactions)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 10.dp, end = 12.dp, bottom = 2.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = row.monthLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(end = 8.dp)
                )
                Text(
                    text = "$closingLabel ${formatter.format(row.closingBalance)}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$inLabel ${formatter.format(row.primaryIn)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(end = 8.dp)
                )
                Text(
                    text = "$outLabel ${formatter.format(row.primaryOut)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = signedDeltaText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = deltaColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(end = 8.dp)
                )
                Box(
                    contentAlignment = Alignment.CenterEnd,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 64.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenBreakdown)
                        .padding(horizontal = 8.dp)
                ) {
                    Text(
                        text = "Breakdown",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
