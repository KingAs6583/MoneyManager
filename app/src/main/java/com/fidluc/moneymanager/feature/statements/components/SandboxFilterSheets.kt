package com.fidluc.moneymanager.feature.statements.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.fidluc.moneymanager.core.ui.components.MoneyManagerModalBottomSheet
import com.fidluc.moneymanager.core.ui.icons.AccountBalance
import com.fidluc.moneymanager.core.ui.icons.AccountBalanceWallet
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.dao.SandboxAccountSummaryTuple
import com.fidluc.moneymanager.data.database.dao.SandboxCategoryBreakdownTuple
import com.fidluc.moneymanager.data.database.model.AccountSubType
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SandboxAccountFilterSheet(
    accountSummaries: ImmutableList<SandboxAccountSummaryTuple>,
    selectedAccountFilterId: Long?,
    onSelectAccount: (Long?) -> Unit,
    onDismiss: () -> Unit
) {
    val totalCount = remember(accountSummaries) { accountSummaries.sumOf { it.totalCount } }
    val totalReady = remember(accountSummaries) { accountSummaries.sumOf { it.readyCount } }
    val totalUncat = remember(accountSummaries) { accountSummaries.sumOf { it.uncategorizedCount } }

    MoneyManagerModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Filter by Account",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item(key = "all_accounts", contentType = "account_filter_item") {
                    AccountFilterRow(
                        title = "All Accounts ($totalCount)",
                        subtitle = "Ready: $totalReady · Uncategorized: $totalUncat",
                        selected = selectedAccountFilterId == null,
                        isCard = false,
                        onClick = {
                            onSelectAccount(null)
                            onDismiss()
                        }
                    )
                }

                items(
                    items = accountSummaries,
                    key = { it.accountId },
                    contentType = { "account_filter_item" }
                ) { acc ->
                    AccountFilterRow(
                        title = "${acc.accountName} (${acc.totalCount})",
                        subtitle = "Ready: ${acc.readyCount} · Uncategorized: ${acc.uncategorizedCount}",
                        selected = selectedAccountFilterId == acc.accountId,
                        isCard = acc.accountSubType == AccountSubType.CREDIT_CARD,
                        onClick = {
                            onSelectAccount(acc.accountId)
                            onDismiss()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AccountFilterRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    isCard: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        },
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = if (isCard) AccountBalanceWallet else Icons.Outlined.AccountBalance,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun SandboxDateFilterSheet(
    monthPills: ImmutableList<SandboxMonthQuickPill>,
    dateRangeStartMillis: Long?,
    dateRangeEndMillis: Long?,
    onSelectDateRange: (Long, Long) -> Unit,
    onClearDateRange: () -> Unit,
    onOpenCustomRangePicker: () -> Unit,
    onDismiss: () -> Unit
) {
    val isFiltered = dateRangeStartMillis != null || dateRangeEndMillis != null

    MoneyManagerModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Filter by Date",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (isFiltered) {
                    TextButton(
                        onClick = {
                            onClearDateRange()
                            onDismiss()
                        }
                    ) {
                        Text("Reset", color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 280.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                FilterChip(
                    selected = !isFiltered,
                    onClick = {
                        onClearDateRange()
                        onDismiss()
                    },
                    label = {
                        Text(
                            text = "Full Range",
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
                monthPills.forEach { pill ->
                    val selected = dateRangeStartMillis == pill.startMillis &&
                            dateRangeEndMillis == pill.endMillis
                    FilterChip(
                        selected = selected,
                        onClick = {
                            onSelectDateRange(pill.startMillis, pill.endMillis)
                            onDismiss()
                        },
                        label = {
                            Text(
                                text = pill.label,
                                fontSize = 12.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))

            OutlinedButton(
                onClick = {
                    onDismiss()
                    onOpenCustomRangePicker()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 46.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.DateRange,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(18.dp)
                )
                Text("Custom Range...", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SandboxCategoryBreakdownSheet(
    categories: ImmutableList<SandboxCategoryBreakdownTuple>,
    selectedCategoryId: Long?,
    scopedReadyCount: Int,
    onSelectCategory: (Long?) -> Unit,
    onDismiss: () -> Unit
) {
    val privacyFormatter = LocalFinancialPrivacyFormatter.current
    var searchQuery by remember { mutableStateOf("") }
    var debouncedQuery by remember { mutableStateOf("") }

    LaunchedEffect(searchQuery) {
        if (searchQuery.isBlank()) {
            debouncedQuery = ""
        } else {
            delay(200.milliseconds)
            debouncedQuery = searchQuery.trim().lowercase()
        }
    }

    val filteredCategories = remember(categories, debouncedQuery) {
        if (debouncedQuery.isEmpty()) {
            categories
        } else {
            categories.filter { it.categoryName.lowercase().contains(debouncedQuery) }
        }
    }

    MoneyManagerModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Filter by Category",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            CompactStatementSearchBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                placeholder = "Search categories..."
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item(key = "all_cats", contentType = "category_filter_item") {
                    CategoryBreakdownSheetRow(
                        name = "All Categories ($scopedReadyCount)",
                        meta = "Show every classified row",
                        selected = selectedCategoryId == null,
                        onClick = {
                            onSelectCategory(null)
                            onDismiss()
                        }
                    )
                }
                items(
                    items = filteredCategories,
                    key = { it.categoryId },
                    contentType = { "category_filter_item" }
                ) { cat ->
                    val totalAmt = cat.totalDebit + cat.totalCredit
                    val formattedAmt = remember(totalAmt, privacyFormatter.mode) {
                        privacyFormatter.formatOverview(totalAmt)
                    }
                    CategoryBreakdownSheetRow(
                        name = cat.categoryName,
                        meta = "${cat.rowCount} row(s) · $formattedAmt",
                        selected = selectedCategoryId == cat.categoryId,
                        onClick = {
                            onSelectCategory(cat.categoryId)
                            onDismiss()
                        }
                    )
                }
            }

            if (selectedCategoryId != null) {
                Button(
                    onClick = {
                        onSelectCategory(null)
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Clear Filter")
                }
            }
        }
    }
}

@Composable
private fun CategoryBreakdownSheetRow(
    name: String,
    meta: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        },
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            ) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
