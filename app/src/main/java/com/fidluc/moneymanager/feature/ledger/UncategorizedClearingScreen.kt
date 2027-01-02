package com.fidluc.moneymanager.feature.ledger

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.EmptyStateView
import com.fidluc.moneymanager.core.ui.components.MoneyManagerModalBottomSheet
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography
import kotlinx.collections.immutable.ImmutableList

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UncategorizedClearingScreen(
    viewModel: UncategorizedClearingViewModel,
    onNavigateBack: () -> Unit,
    onOpenInJournal: (journalId: Long, lockedBankAccountId: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.listState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val formatter = LocalFinancialPrivacyFormatter.current
    var activeClassifyRow by remember { mutableStateOf<UncategorizedClearingRow?>(null) }

    LaunchedEffect(Unit) {
        viewModel.userMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    activeClassifyRow?.let { row ->
        val categories = if (row.isExpenseSuspense) {
            viewModel.expenseCategories.collectAsStateWithLifecycle().value
        } else {
            viewModel.incomeCategories.collectAsStateWithLifecycle().value
        }
        QuickCategoryReclassifySheet(
            row = row,
            categories = categories,
            onDismiss = { activeClassifyRow = null },
            onSelectCategory = { cat ->
                viewModel.quickReclassify(row, cat.id, cat.name)
                activeClassifyRow = null
            }
        )
    }

    AppScreenContainer(
        isStandalone = true,
        topBar = {
            DrilldownTopBar(
                title = "Uncategorized Queue",
                subtitle = if (state.rows.isNotEmpty()) {
                    "${state.rows.size} rows | ${formatter.format(state.totalAmount)}"
                } else {
                    "Bank, cash & card clearing"
                },
                onNavigateBack = onNavigateBack
            )
        },
        snackbarHostState = snackbarHostState,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = state.filterMode == SuspenseFilterMode.ALL,
                    onClick = { viewModel.setFilterMode(SuspenseFilterMode.ALL) },
                    label = { Text("All") }
                )
                FilterChip(
                    selected = state.filterMode == SuspenseFilterMode.EXPENSE,
                    onClick = { viewModel.setFilterMode(SuspenseFilterMode.EXPENSE) },
                    label = { Text("Expense") }
                )
                FilterChip(
                    selected = state.filterMode == SuspenseFilterMode.INCOME,
                    onClick = { viewModel.setFilterMode(SuspenseFilterMode.INCOME) },
                    label = { Text("Income") }
                )
                if (state.bankOptions.size > 1) {
                    state.bankOptions.forEach { (bankId, bankName) ->
                        FilterChip(
                            selected = state.selectedBankAccountId == bankId,
                            onClick = {
                                viewModel.selectBankAccount(
                                    if (state.selectedBankAccountId == bankId) null else bankId
                                )
                            },
                            label = {
                                Text(
                                    bankName,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }

            when {
                state.isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }

                state.rows.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (state.bankOptions.isEmpty()) {
                            EmptyStateView(
                                title = "All imported transactions classified",
                                subtitle = "No imported account rows remain in Uncategorized."
                            )
                        } else {
                            EmptyStateView(
                                title = "No entries match these filters",
                                subtitle = "Try switching the type or account filter to view remaining items."
                            )
                        }
                    }
                }

                else -> {
                    val dateFormat = LocalDateFormat.current
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(
                            items = state.rows,
                            key = { "${it.journalId}_${it.isExpenseSuspense}" },
                            contentType = { "suspense_row" }
                        ) { row ->
                            val formattedDate = remember(row.timestamp, dateFormat) {
                                DateUtils.formatDate(row.timestamp, dateFormat)
                            }
                            val formattedAmount = remember(row.amount, formatter) {
                                formatter.format(row.amount)
                            }
                            UncategorizedClearingRowCard(
                                row = row,
                                formattedDate = formattedDate,
                                formattedAmount = formattedAmount,
                                titleMaxLines = formatter.titleMaxLines,
                                subtitleMaxLines = formatter.subtitleMaxLines,
                                onClassifyClick = { activeClassifyRow = row },
                                onSplitJournalClick = {
                                    onOpenInJournal(row.journalId, row.bankAccountId)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UncategorizedClearingRowCard(
    row: UncategorizedClearingRow,
    formattedDate: String,
    formattedAmount: String,
    titleMaxLines: Int,
    subtitleMaxLines: Int,
    onClassifyClick: () -> Unit,
    onSplitJournalClick: () -> Unit
) {
    val finColors = MaterialTheme.financialColors
    val amountColor = if (row.isOutflow) finColors.expense else finColors.income
    val amountPrefix = if (row.isOutflow) "-" else "+"

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = row.description.ifBlank { row.bankNarration.ifBlank { "Uncategorized entry" } },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = titleMaxLines,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = formattedDate,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                        ) {
                            Text(
                                text = row.bankAccountName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "$amountPrefix$formattedAmount",
                    style = MaterialTheme.financialTypography.small,
                    fontWeight = FontWeight.Bold,
                    color = amountColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (row.bankNarration.isNotBlank() && row.bankNarration != row.description) {
                Text(
                    text = row.bankNarration,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = subtitleMaxLines,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onClassifyClick,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Classify", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onSplitJournalClick,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Split / Journal", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickCategoryReclassifySheet(
    row: UncategorizedClearingRow,
    categories: ImmutableList<AccountEntity>,
    onDismiss: () -> Unit,
    onSelectCategory: (AccountEntity) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }
    val filtered = remember(categories, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) categories
        else categories.filter { it.name.lowercase().contains(q) }
    }

    MoneyManagerModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (row.isExpenseSuspense) "Select Expense Category" else "Select Income Category",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Account leg (${row.bankAccountName}) stays locked.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search categories") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                        }
                    }
                },
                shape = RoundedCornerShape(12.dp),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No matching categories",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                ) {
                    items(
                        items = filtered,
                        key = { it.id },
                        contentType = { "quick_category" }
                    ) { category ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectCategory(category) }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = category.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                    }
                }
            }
        }
    }
}
