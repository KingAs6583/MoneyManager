package com.fidluc.moneymanager.feature.accounts.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.ui.components.FinancialListItem
import com.fidluc.moneymanager.core.ui.components.SectionHeader
import com.fidluc.moneymanager.core.ui.components.StandardTransactionCard
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.formatFixed
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.feature.accounts.AccountCategorySlice
import com.fidluc.moneymanager.ui.theme.financialColors

@Composable
internal fun AccountTransactionsTab(
    transactions: List<JournalWithLegs>,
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
                text = "No transactions linked to this account on this date.",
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
    slices: List<AccountCategorySlice>
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    if (slices.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "No category breakdowns available for this account on this date.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = screenListContentPadding(hasFab = false),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "slices_header") {
                SectionHeader(
                    title = "Category Breakdown Slices",
                    badgeText = "${slices.size}"
                )
            }

            items(
                items = slices,
                key = { "slice_${it.categoryId}" },
                contentType = { "category_slice" }
            ) { slice ->
                FinancialListItem(
                    title = slice.categoryName,
                    subtitle = "",
                    amountText = formatter.format(slice.totalAmount),
                    amountColor = if (slice.isExpense) finColors.expense else finColors.income,
                    expandedContentSlot = {
                        Column {
                            LinearProgressIndicator(
                                progress = {
                                    (slice.percentageOfTotal / 100.0).toFloat().coerceIn(0f, 1f)
                                },
                                color = if (slice.isExpense) finColors.expense else finColors.income,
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
                                }% of total account activity",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                )
            }
            item(key = "slices_bottom_spacer") { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}
