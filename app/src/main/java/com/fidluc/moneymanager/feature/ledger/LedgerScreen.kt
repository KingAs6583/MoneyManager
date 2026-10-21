package com.fidluc.moneymanager.feature.ledger

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.icons.ChevronLeft
import com.fidluc.moneymanager.core.ui.icons.ChevronRight
import com.fidluc.moneymanager.core.ui.icons.FilterList
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.screenPadding
import com.fidluc.moneymanager.database.entity.AccountEntity
import com.fidluc.moneymanager.database.model.EntryType
import com.fidluc.moneymanager.database.model.JournalWithLegs
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val finColors = MaterialTheme.financialColors
    val formatter = LocalFinancialPrivacyFormatter.current

    var showDatePickerDialog by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.userMessage) {
        uiState.userMessage?.let {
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
                            tint = if (uiState.isSearchVisible || uiState.searchQuery.isNotBlank()) finColors.income else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Filter Action
                    IconButton(onClick = { viewModel.toggleFilter() }) {
                        Icon(
                            imageVector = Icons.Outlined.FilterList,
                            contentDescription = "Filter",
                            tint = if (uiState.isFilterVisible || uiState.selectedAccountId != null || uiState.selectedTransactionType != null) finColors.income else MaterialTheme.colorScheme.onSurfaceVariant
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
                onClick = { onNavigateToAddTransaction(uiState.selectedDateMillis) },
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
            // Date Switcher Controls & Day/Month Toggle Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Period Switcher (< Date/Month >)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    IconButton(
                        onClick = { viewModel.onPreviousPeriod() },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ChevronLeft,
                            contentDescription = "Previous",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Text(
                        text = uiState.selectedMonthLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .clickable { showDatePickerDialog = true }
                            .padding(horizontal = 8.dp)
                    )

                    IconButton(
                        onClick = { viewModel.onNextPeriod() },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ChevronRight,
                            contentDescription = "Next",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // View Mode Toggle (Day vs Month)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = uiState.viewMode == LedgerViewMode.DAY,
                        onClick = { viewModel.setViewMode(LedgerViewMode.DAY) },
                        label = { Text("Day", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                        modifier = Modifier.height(30.dp)
                    )
                    FilterChip(
                        selected = uiState.viewMode == LedgerViewMode.MONTH,
                        onClick = { viewModel.setViewMode(LedgerViewMode.MONTH) },
                        label = { Text("Month", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                        modifier = Modifier.height(30.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Dedicated 2-Column Inflow vs Outflow KPI Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Card(
                    shape = RoundedCornerShape(8.dp),
                    colors = CardDefaults.cardColors(containerColor = finColors.income.copy(alpha = 0.08f)),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Inflow", style = MaterialTheme.typography.labelSmall, color = finColors.income, fontWeight = FontWeight.Bold)
                        Text(
                            text = "+${formatter.format(uiState.monthTotalIncome)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = finColors.income,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Card(
                    shape = RoundedCornerShape(8.dp),
                    colors = CardDefaults.cardColors(containerColor = finColors.expense.copy(alpha = 0.08f)),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Outflow", style = MaterialTheme.typography.labelSmall, color = finColors.expense, fontWeight = FontWeight.Bold)
                        Text(
                            text = "-${formatter.format(uiState.monthTotalExpense)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = finColors.expense,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Collapsible Search Bar
            AnimatedVisibility(visible = uiState.isSearchVisible) {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = { viewModel.onSearchQueryChange(it) },
                    placeholder = { Text("Search transactions, notes...", color = MaterialTheme.colorScheme.onSurfaceVariant) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search", tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotBlank()) {
                            IconButton(onClick = { viewModel.onSearchQueryChange("") }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = finColors.income,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            // Collapsible Filter Chips
            AnimatedVisibility(visible = uiState.isFilterVisible) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val types = listOf(null to "All", "INCOME" to "Income", "EXPENSE" to "Expense", "TRANSFER" to "Transfer")
                        types.forEach { (typeVal, label) ->
                            val isSelected = uiState.selectedTransactionType == typeVal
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

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item {
                            FilterChip(
                                selected = uiState.selectedAccountId == null,
                                onClick = { viewModel.onAccountFilterSelect(null) },
                                label = { Text("All Accounts", fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = finColors.income.copy(alpha = 0.2f),
                                    selectedLabelColor = finColors.income,
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }

                        items(uiState.accounts) { account ->
                            FilterChip(
                                selected = uiState.selectedAccountId == account.id,
                                onClick = { viewModel.onAccountFilterSelect(account.id) },
                                label = { Text(account.name, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = finColors.income.copy(alpha = 0.2f),
                                    selectedLabelColor = finColors.income,
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Body Content: Transaction Stream List
            if (uiState.transactions.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    com.fidluc.moneymanager.core.ui.components.EmptyStateView(
                        title = "No Transactions Found",
                        subtitle = if (uiState.searchQuery.isNotBlank()) "No records matching \"${uiState.searchQuery}\"" else "Tap '+' below to record your first transaction.",
                        ctaLabel = "+ Add Transaction",
                        onCtaClick = { onNavigateToAddTransaction(null) }
                    )
                }
            } else {
                val locale = androidx.compose.ui.platform.LocalLocale.current.platformLocale
                val dayKeyFormat = remember(locale) { SimpleDateFormat("yyyy-MM-dd", locale) }
                val dayHeaderFormat = remember(uiState.dateFormat, locale) {
                    try {
                        SimpleDateFormat(uiState.dateFormat, locale)
                    } catch (_: Exception) {
                        SimpleDateFormat("EEE, dd MMM yyyy", locale)
                    }
                }
                val todayKey = remember { dayKeyFormat.format(Date()) }
                val yesterdayKey = remember { dayKeyFormat.format(Date(System.currentTimeMillis() - 86400000L)) }

                val groupedTransactions = remember(uiState.transactions, locale) {
                    uiState.transactions.groupBy { tx ->
                        dayKeyFormat.format(Date(tx.journal.timestamp))
                    }
                }

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = 80.dp
                    ),
                    modifier = Modifier.fillMaxSize()
                ) {
                    groupedTransactions.forEach { (dayKey, dayTransactions) ->
                        val dayTimestamp = dayTransactions.firstOrNull()?.journal?.timestamp ?: 0L
                        val dayHeaderTitle = when (dayKey) {
                            todayKey -> "Today"
                            yesterdayKey -> "Yesterday"
                            else -> dayHeaderFormat.format(Date(dayTimestamp))
                        }

                        val dayTotalDebit = dayTransactions
                            .filter { !it.journal.isVoided }
                            .flatMap { it.legs }
                            .filter { it.entryType == EntryType.DEBIT }
                            .sumOf { it.amount }

                        val dayTotalCredit = dayTransactions
                            .filter { !it.journal.isVoided }
                            .flatMap { it.legs }
                            .filter { it.entryType == EntryType.CREDIT }
                            .sumOf { it.amount }

                        // Section Header for Day
                        item(key = "header_$dayKey") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp, bottom = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = dayHeaderTitle.uppercase(),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    letterSpacing = 1.sp
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (dayTotalCredit > 0.0) {
                                        Text(
                                            text = "In " + formatter.format(dayTotalCredit),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = finColors.income
                                        )
                                    }
                                    Text(
                                        text = "Out " + formatter.format(dayTotalDebit),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = finColors.expense
                                    )
                                }
                            }
                        }

                        items(dayTransactions, key = { it.journal.id }) { tx ->
                            LedgerTransactionCard(
                                transaction = tx,
                                dateFormat = uiState.dateFormat,
                                accountNameMap = uiState.accountNameMap,
                                accountMap = uiState.accountMap,
                                onDetailClick = { onNavigateToTransactionDetail(tx.journal.id) },
                                onVoid = { viewModel.voidTransaction(tx.journal.id) },
                                onDelete = { viewModel.deleteTransaction(tx.journal.id) }
                            )
                        }
                    }

                    item { Spacer(modifier = Modifier.height(80.dp)) }
                }
            }
        }
    }

    // Modal: Date Picker Dialog
    if (showDatePickerDialog) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = uiState.selectedDateMillis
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
}

@Composable
fun LedgerTransactionCard(
    transaction: JournalWithLegs,
    dateFormat: String = "EEE, dd MMM yyyy",
    accountNameMap: Map<Long, String> = emptyMap(),
    accountMap: Map<Long, AccountEntity> = emptyMap(),
    onDetailClick: () -> Unit = {},
    onVoid: () -> Unit,
    onDelete: () -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    var isExpanded by remember { mutableStateOf(false) }

    val totalDebit = transaction.legs
        .filter { it.entryType == EntryType.DEBIT }
        .sumOf { it.amount }

    val types = transaction.legs.mapNotNull { accountMap[it.accountId]?.type }
    val isIncome = types.any { it == com.fidluc.moneymanager.database.model.AccountType.INCOME }
    val isExpense = types.any { it == com.fidluc.moneymanager.database.model.AccountType.EXPENSE }
    val (amountPrefix, amountColor) = when {
        isIncome -> "+" to finColors.income
        isExpense -> "-" to finColors.expense
        else -> "" to finColors.walletBlue
    }

    val dateString = DateUtils.formatDate(transaction.journal.timestamp, dateFormat)

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                if (transaction.journal.isVoided) MaterialTheme.colorScheme.outline.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outline,
                RoundedCornerShape(16.dp)
            )
            .clickable { isExpanded = !isExpanded }
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header Row: Description & Amount
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = transaction.journal.description,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (transaction.journal.isVoided) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (transaction.journal.isVoided) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "VOIDED",
                                style = MaterialTheme.typography.labelSmall,
                                color = finColors.expense,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    Text(
                        text = dateString,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = "$amountPrefix${formatter.format(totalDebit)}",
                    style = MaterialTheme.financialTypography.medium,
                    color = if (transaction.journal.isVoided) MaterialTheme.colorScheme.onSurfaceVariant else amountColor
                )
            }

            // Expanded Double-Entry Legs & Actions
            AnimatedVisibility(visible = isExpanded) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    Text(
                        text = "DOUBLE-ENTRY LEGS",
                        style = MaterialTheme.typography.labelSmall,
                        color = finColors.income,
                        letterSpacing = 1.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    transaction.legs.forEach { leg ->
                        val acc = accountMap[leg.accountId]
                        val accName = acc?.name ?: accountNameMap[leg.accountId] ?: "Account #${leg.accountId}"
                        val badge = com.fidluc.moneymanager.core.ui.util.getTransactionLegBadge(acc?.type, leg.entryType, finColors)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = badge.displayLabel,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = badge.color,
                                    modifier = Modifier
                                        .background(badge.color.copy(alpha = 0.12f), RoundedCornerShape(4.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = accName + if (leg.notes.isNotBlank()) " • ${leg.notes}" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = formatter.format(leg.amount),
                                style = MaterialTheme.financialTypography.small,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Actions Row: View Detail, Void & Delete
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = onDetailClick) {
                            Text("View Full Detail →", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = finColors.income)
                        }

                        Row {
                            if (!transaction.journal.isVoided) {
                                OutlinedButton(
                                    onClick = onVoid,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Text("Void", fontSize = 11.sp, color = finColors.gold)
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                            }

                            OutlinedButton(
                                onClick = onDelete,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = finColors.expense, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Delete", fontSize = 11.sp, color = finColors.expense)
                            }
                        }
                    }
                }
            }
        }
    }
}
