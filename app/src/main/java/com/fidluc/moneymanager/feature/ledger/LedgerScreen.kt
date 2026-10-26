package com.fidluc.moneymanager.feature.ledger

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.CashFlowSummaryStrip
import com.fidluc.moneymanager.core.ui.components.EmptyStateView
import com.fidluc.moneymanager.core.ui.components.FullScreenLoadingIndicator
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.components.OptionSelectionSheet
import com.fidluc.moneymanager.core.ui.components.PeriodSummaryHeader
import com.fidluc.moneymanager.core.ui.components.SelectionOption
import com.fidluc.moneymanager.core.ui.components.StandardTransactionCard
import com.fidluc.moneymanager.core.ui.icons.ChevronLeft
import com.fidluc.moneymanager.core.ui.icons.ChevronRight
import com.fidluc.moneymanager.core.ui.icons.FilterList
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.screenPadding
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class DayGroupData(
    val dayKey: String,
    val dayTimestamp: Long,
    val dayHeaderTitle: String,
    val dayIncome: Double,
    val dayExpense: Double,
    val transactions: List<JournalWithLegs>
)

/**
 * Standardized double-entry transaction journal screen featuring:
 * - Standard M3 TopAppBar ("Transactions")
 * - Date Switcher (< Date/Month Label >) with 1-tap DatePicker modal
 * - View Mode FilterChips ([ Day | Month ]) for switching between single-day and full-month view
 * - Dedicated 2-Column Inflow/Outflow KPI strip
 * - Color-coded transaction items (+₹ Income green, -₹ Expense red, ₹ Transfer blue)
 * - Zero "DEBIT/CREDIT" text badges on row items
 */
@OptIn(ExperimentalMaterial3Api::class)
@Suppress("UnusedMaterial3ScaffoldPaddingParameter")
@Composable
fun LedgerScreen(
    viewModel: LedgerViewModel,
    onNavigateToAddTransaction: (Long?) -> Unit,
    onNavigateToTransactionDetail: (Long) -> Unit = {},
    onNavigateToCreateRecurring: () -> Unit = {},
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues()
) {
    val headerState by viewModel.headerUiState.collectAsStateWithLifecycle()
    val filterState by viewModel.filterUiState.collectAsStateWithLifecycle()
    val kpiState by viewModel.kpiUiState.collectAsStateWithLifecycle()
    val txState by viewModel.transactionsUiState.collectAsStateWithLifecycle()
    val userMessage by viewModel.userMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val finColors = MaterialTheme.financialColors
    val formatter = LocalFinancialPrivacyFormatter.current

    var showDatePickerDialog by remember { mutableStateOf(false) }
    var showAccountSheet by remember { mutableStateOf(false) }

    LaunchedEffect(userMessage) {
        userMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Transactions",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                actions = {
                    // Search Action
                    IconButton(onClick = { viewModel.toggleSearch() }) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search",
                            tint = if (headerState.isSearchVisible || filterState.searchQuery.isNotBlank()) finColors.income else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Filter Action
                    IconButton(onClick = { viewModel.toggleFilter() }) {
                        Icon(
                            imageVector = Icons.Outlined.FilterList,
                            contentDescription = "Filter",
                            tint = if (headerState.isFilterVisible || filterState.selectedAccountId != null || filterState.selectedTransactionType != null) finColors.income else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { onNavigateToAddTransaction(headerState.selectedDateMillis) },
                containerColor = finColors.walletBlue,
                contentColor = Color.White,
                shape = CircleShape,
                modifier = Modifier.padding(bottom = contentPadding.calculateBottomPadding())
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Transaction")
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    top = innerPadding.calculateTopPadding(),
                    bottom = contentPadding.calculateBottomPadding()
                )
        ) {
            // Date Switcher Controls, View Mode Toggle, and KPI Strip
            PeriodSummaryHeader(
                dateLabel = headerState.selectedMonthLabel,
                onPreviousClick = { viewModel.onPreviousPeriod() },
                onNextClick = { viewModel.onNextPeriod() },
                onDateClick = { showDatePickerDialog = true },
                actionsSlot = {
                    FilterChip(
                        selected = headerState.viewMode == LedgerViewMode.DAY,
                        onClick = { viewModel.setViewMode(LedgerViewMode.DAY) },
                        label = { Text("Day", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                        modifier = Modifier.height(30.dp)
                    )
                    FilterChip(
                        selected = headerState.viewMode == LedgerViewMode.MONTH,
                        onClick = { viewModel.setViewMode(LedgerViewMode.MONTH) },
                        label = { Text("Month", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                        modifier = Modifier.height(30.dp)
                    )
                },
                summarySlot = {
                    CashFlowSummaryStrip(
                        inflow = kpiState.monthTotalIncome,
                        outflow = kpiState.monthTotalExpense,
                        showNet = false,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                    )
                }
            )

            // Collapsible Search Bar
            AnimatedVisibility(visible = headerState.isSearchVisible) {
                MoneyManagerTextField(
                    value = filterState.searchQuery,
                    onValueChange = { viewModel.onSearchQueryChange(it) },
                    label = "",
                    placeholder = "Search transactions, notes...",
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingIcon = {
                        if (filterState.searchQuery.isNotBlank()) {
                            IconButton(onClick = { viewModel.onSearchQueryChange("") }) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = "Clear",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            // Collapsible Filter Chips
            AnimatedVisibility(visible = headerState.isFilterVisible) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val types = listOf(null to "All", "INCOME" to "Income", "EXPENSE" to "Expense", "TRANSFER" to "Transfer")
                        types.forEach { (typeVal, label) ->
                            val isSelected = filterState.selectedTransactionType == typeVal
                            FilterChip(
                                selected = isSelected,
                                onClick = { viewModel.onTypeFilterSelect(typeVal) },
                                label = { Text(label, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = finColors.income.copy(alpha = 0.2f),
                                    selectedLabelColor = finColors.income
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    val selectedAccName =
                        filterState.accountMap[filterState.selectedAccountId]?.name
                            ?: "All Accounts"
                    FilterChip(
                        selected = filterState.selectedAccountId != null,
                        onClick = { showAccountSheet = true },
                        label = { Text("Account: $selectedAccName", fontSize = 11.sp) },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Default.ArrowDropDown,
                                contentDescription = "Select Account",
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = finColors.income.copy(alpha = 0.2f),
                            selectedLabelColor = finColors.income,
                            containerColor = MaterialTheme.colorScheme.surface,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Body Content: Transaction Stream List
            if (txState.isLoading) {
                FullScreenLoadingIndicator()
            } else if (txState.transactions.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyStateView(
                        title = "No Transactions Found",
                        subtitle = if (filterState.searchQuery.isNotBlank()) "No records matching \"${filterState.searchQuery}\"" else "Tap '+' below to record your first transaction.",
                        ctaLabel = "+ Add Transaction",
                        onCtaClick = { onNavigateToAddTransaction(null) }
                    )
                }
            } else {
                val locale = LocalLocale.current.platformLocale
                val dayKeyFormat = remember(locale) { SimpleDateFormat("yyyy-MM-dd", locale) }
                val dayHeaderFormat = remember(headerState.dateFormat, locale) {
                    try {
                        SimpleDateFormat(headerState.dateFormat, locale)
                    } catch (_: Exception) {
                        SimpleDateFormat("EEE, dd MMM yyyy", locale)
                    }
                }
                val todayKey = remember { dayKeyFormat.format(Date()) }
                val yesterdayKey = remember { dayKeyFormat.format(Date(System.currentTimeMillis() - 86400000L)) }

                val effectiveAccountMap = txState.accountMap.ifEmpty { filterState.accountMap }

                val dayGroups = remember(
                    txState.transactions,
                    effectiveAccountMap,
                    kpiState.dailyCashFlow,
                    locale,
                    headerState.dateFormat
                ) {
                    txState.transactions.groupBy { tx ->
                        dayKeyFormat.format(Date(tx.journal.timestamp))
                    }.map { (dayKey, dayTransactions) ->
                        val dayTimestamp = dayTransactions.firstOrNull()?.journal?.timestamp ?: 0L
                        val dayHeaderTitle = when (dayKey) {
                            todayKey -> "Today"
                            yesterdayKey -> "Yesterday"
                            else -> dayHeaderFormat.format(Date(dayTimestamp))
                        }

                        val dayCashFlow = kpiState.dailyCashFlow[dayKey]
                        val dayIncome = dayCashFlow?.incomeAmount ?: dayTransactions
                            .filter { !it.journal.isVoided }
                            .flatMap { it.legs }
                            .filter { leg -> effectiveAccountMap[leg.accountId]?.type == AccountType.INCOME }
                            .sumOf { it.amount }

                        val dayExpense = dayCashFlow?.expenseAmount ?: dayTransactions
                            .filter { !it.journal.isVoided }
                            .flatMap { it.legs }
                            .filter { leg -> effectiveAccountMap[leg.accountId]?.type == AccountType.EXPENSE }
                            .sumOf { it.amount }

                        DayGroupData(
                            dayKey = dayKey,
                            dayTimestamp = dayTimestamp,
                            dayHeaderTitle = dayHeaderTitle,
                            dayIncome = dayIncome,
                            dayExpense = dayExpense,
                            transactions = dayTransactions
                        )
                    }
                }

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = 16.dp
                    ),
                    modifier = Modifier.fillMaxSize()
                ) {
                    dayGroups.forEach { group ->
                        // Section Header for Day
                        item(key = "header_${group.dayKey}") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp, bottom = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = group.dayHeaderTitle.uppercase(),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    letterSpacing = 1.sp
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (group.dayIncome > 0.0) {
                                        Text(
                                            text = "In " + formatter.format(group.dayIncome),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = finColors.income
                                        )
                                    }
                                    if (group.dayExpense > 0.0) {
                                        Text(
                                            text = "Out " + formatter.format(group.dayExpense),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = finColors.expense
                                        )
                                    }
                                }
                            }
                        }

                        items(group.transactions, key = { it.journal.id }) { tx ->
                            LedgerTransactionCard(
                                transaction = tx,
                                dateFormat = headerState.dateFormat,
                                accountMap = effectiveAccountMap,
                                onDetailClick = { onNavigateToTransactionDetail(tx.journal.id) },
                                onVoid = { viewModel.voidTransaction(tx.journal.id) },
                                onDelete = { viewModel.deleteTransaction(tx.journal.id) }
                            )
                        }
                    }
                }
            }
        }
    }

    // Modal: Date Picker Dialog
    if (showDatePickerDialog) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = headerState.selectedDateMillis
        )
        DatePickerDialog(
            onDismissRequest = { showDatePickerDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { viewModel.onSelectDateMillis(it) }
                        showDatePickerDialog = false
                    }
                ) {
                    Text("OK", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePickerDialog = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showAccountSheet) {
        val options = remember(filterState.accountMap) {
            listOf(
                SelectionOption<Long?>(
                    value = null,
                    title = "All Accounts",
                    subtitle = "Show transactions across all accounts"
                )
            ) + filterState.accountMap.values.map { acc ->
                SelectionOption<Long?>(
                    value = acc.id,
                    title = acc.name,
                    subtitle = acc.type.name
                )
            }
        }
        OptionSelectionSheet(
            title = "Filter by Account",
            subtitle = "Select an account to view its ledger",
            options = options,
            selectedOption = filterState.selectedAccountId,
            onOptionSelected = { accId ->
                viewModel.onAccountFilterSelect(accId)
                showAccountSheet = false
            },
            onDismissRequest = { showAccountSheet = false }
        )
    }
}

@Composable
fun LedgerTransactionCard(
    transaction: JournalWithLegs,
    dateFormat: String = "EEE, dd MMM yyyy",
    accountMap: Map<Long, AccountEntity> = emptyMap(),
    onDetailClick: () -> Unit = {},
    onVoid: () -> Unit,
    onDelete: () -> Unit
) {
    StandardTransactionCard(
        transaction = transaction,
        accountMap = accountMap,
        onDetailClick = onDetailClick,
        onVoid = onVoid,
        onDelete = onDelete
    )
}
