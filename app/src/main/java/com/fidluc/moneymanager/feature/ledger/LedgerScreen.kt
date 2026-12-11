package com.fidluc.moneymanager.feature.ledger

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.CashFlowSummaryStrip
import com.fidluc.moneymanager.core.ui.components.EmptyStateView
import com.fidluc.moneymanager.core.ui.components.FeatureInfoBottomSheet
import com.fidluc.moneymanager.core.ui.components.FullScreenLoadingIndicator
import com.fidluc.moneymanager.core.ui.components.MoneyManagerDatePickerDialog
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.components.OptionSelectionSheet
import com.fidluc.moneymanager.core.ui.components.PeriodSummaryHeader
import com.fidluc.moneymanager.core.ui.components.RootHubTopBar
import com.fidluc.moneymanager.core.ui.components.SelectionOption
import com.fidluc.moneymanager.core.ui.components.StandardTransactionCard
import com.fidluc.moneymanager.core.ui.components.StreakFlamePill
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenu
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenuItem
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.icons.Bookmark
import com.fidluc.moneymanager.core.ui.icons.CalendarMonth
import com.fidluc.moneymanager.core.ui.icons.FileUpload
import com.fidluc.moneymanager.core.ui.icons.FilterList
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.emptyStateCentered
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.isInternalSecurityAccount
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.ui.theme.financialColors
import java.text.SimpleDateFormat
import java.util.Date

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
    modifier: Modifier = Modifier,
    viewModel: LedgerViewModel,
    streakDays: Int = 1,
    isTodayLogged: Boolean = false,
    onNavigateToAchievements: () -> Unit = {},
    onNavigateToTemplates: () -> Unit = {},
    onNavigateToScheduledRules: () -> Unit = {},
    onNavigateToImportStatement: () -> Unit = {},
    onNavigateToWealthActions: () -> Unit = {},
    onNavigateToAddTransaction: (transactionType: String, timestamp: Long?) -> Unit,
    onNavigateToTransactionDetail: (Long) -> Unit = {},
    onNavigateToCalendar: (Long) -> Unit = {},
    contentPadding: PaddingValues = PaddingValues()
) {
    val headerState by viewModel.headerUiState.collectAsStateWithLifecycle()
    val filterState by viewModel.filterUiState.collectAsStateWithLifecycle()
    val kpiState by viewModel.kpiUiState.collectAsStateWithLifecycle()
    val txState by viewModel.transactionsUiState.collectAsStateWithLifecycle()
    val isSelectionMode by viewModel.isSelectionMode.collectAsStateWithLifecycle()
    val selectedJournalIds by viewModel.selectedJournalIds.collectAsStateWithLifecycle()
    val userMessage by viewModel.userMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val finColors = MaterialTheme.financialColors
    val formatter = LocalFinancialPrivacyFormatter.current

    var showDatePickerDialog by remember { mutableStateOf(false) }
    var showAccountSheet by remember { mutableStateOf(false) }
    var showSpeedDialFab by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showHelpSheet by remember { mutableStateOf(false) }
    var showBulkVoidSheet by remember { mutableStateOf(false) }
    var showBulkDeleteSheet by remember { mutableStateOf(false) }
    var showBulkCategorySheet by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }

    if (showHelpSheet) {
        FeatureInfoBottomSheet(
            topic = HelpTopic.LEDGER_STREAM,
            onDismissRequest = { showHelpSheet = false }
        )
    }

    BackHandler(enabled = isSelectionMode) {
        viewModel.clearSelection()
    }

    val uniformSelectionType: AccountType? =
        remember(selectedJournalIds, txState.transactions, txState.accountMap) {
            if (selectedJournalIds.isEmpty()) return@remember null
            val selectedTxs = txState.transactions.filter { it.journal.id in selectedJournalIds }
            if (selectedTxs.isEmpty()) return@remember null
            var detected: AccountType? = null
            for (tx in selectedTxs) {
                if (tx.journal.isVoided || tx.journal.reversalOfId != null) return@remember null
                val txType = when {
                    tx.legs.any { txState.accountMap[it.accountId]?.type == AccountType.EXPENSE } -> AccountType.EXPENSE
                    tx.legs.any { txState.accountMap[it.accountId]?.type == AccountType.INCOME } -> AccountType.INCOME
                    else -> return@remember null
                }
                if (detected == null) {
                    detected = txType
                } else if (detected != txType) {
                    return@remember null
                }
            }
            detected
        }

    LaunchedEffect(headerState.isSearchVisible) {
        if (headerState.isSearchVisible) {
            searchFocusRequester.requestFocus()
        }
    }

    LaunchedEffect(userMessage) {
        userMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    AppScreenContainer(
        topBar = {
            if (isSelectionMode) {
                TopAppBar(
                    title = {
                        Text(
                            text = "${selectedJournalIds.size} selected",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { viewModel.clearSelection() }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Exit selection"
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = { viewModel.selectAllVisible() }) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Select All"
                            )
                        }
                        if (uniformSelectionType != null) {
                            IconButton(onClick = { showBulkCategorySheet = true }) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Change Category"
                                )
                            }
                        }
                        IconButton(
                            onClick = { showBulkVoidSheet = true },
                            enabled = selectedJournalIds.isNotEmpty()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "Void Selected"
                            )
                        }
                        IconButton(
                            onClick = { showBulkDeleteSheet = true },
                            enabled = selectedJournalIds.isNotEmpty()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete Selected",
                                tint = if (selectedJournalIds.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                    )
                )
            } else {
            RootHubTopBar(
                title = "Transactions",
                streakPill = {
                    StreakFlamePill(
                        streakCount = streakDays,
                        isTodayActive = isTodayLogged,
                        onClick = onNavigateToAchievements
                    )
                },
                showPrivacyToggle = true,
                actions = {
                    // Search Action
                    IconButton(onClick = { viewModel.toggleSearch() }) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search",
                            tint = if (headerState.isSearchVisible || filterState.searchQuery.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // 3-Dot Overflow Menu
                    Box {
                        IconButton(onClick = { showOverflowMenu = true }) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "More Options",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        TopBarOverflowMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            TopBarOverflowMenuItem(
                                text = "Select Multiple",
                                icon = Icons.Default.CheckCircle,
                                onClick = {
                                    showOverflowMenu = false
                                    viewModel.enterSelectionMode()
                                }
                            )
                            TopBarOverflowMenuItem(
                                text = "Full-Screen Calendar",
                                icon = Icons.Outlined.CalendarMonth,
                                onClick = {
                                    showOverflowMenu = false
                                    onNavigateToCalendar(headerState.selectedDateMillis)
                                }
                            )
                            TopBarOverflowMenuItem(
                                text = "Filter Transactions",
                                icon = Icons.Outlined.FilterList,
                                onClick = {
                                    showOverflowMenu = false
                                    viewModel.toggleFilter()
                                }
                            )
                            TopBarOverflowMenuItem(
                                text = "Transaction Templates",
                                icon = Icons.Default.Bookmark,
                                onClick = {
                                    showOverflowMenu = false
                                    onNavigateToTemplates()
                                }
                            )
                            TopBarOverflowMenuItem(
                                text = "Import Bank Statement",
                                icon = Icons.Filled.FileUpload,
                                onClick = {
                                    showOverflowMenu = false
                                    onNavigateToImportStatement()
                                }
                            )
                            TopBarOverflowMenuItem(
                                text = "Recurring Rules",
                                icon = Icons.Default.DateRange,
                                onClick = {
                                    showOverflowMenu = false
                                    onNavigateToScheduledRules()
                                }
                            )
                            TopBarOverflowMenuItem(
                                text = "Trophy Cabinet",
                                icon = Icons.Default.Star,
                                onClick = {
                                    showOverflowMenu = false
                                    onNavigateToAchievements()
                                }
                            )
                            TopBarOverflowMenuItem(
                                text = "Help & Guide",
                                icon = Icons.Outlined.Info,
                                onClick = {
                                    showOverflowMenu = false
                                    showHelpSheet = true
                                }
                            )
                        }
                    }
                }
            )
            }
        },
        snackbarHostState = snackbarHostState,
        floatingActionButton = {
            if (!isSelectionMode) {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AnimatedVisibility(visible = showSpeedDialFab) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = finColors.expense,
                            shadowElevation = 4.dp,
                            modifier = Modifier.clickable {
                                showSpeedDialFab = false
                                onNavigateToAddTransaction(
                                    "EXPENSE",
                                    headerState.selectedDateMillis
                                )
                            }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "- Expense",
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    fontSize = 12.sp
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = finColors.income,
                            shadowElevation = 4.dp,
                            modifier = Modifier.clickable {
                                showSpeedDialFab = false
                                onNavigateToAddTransaction("INCOME", headerState.selectedDateMillis)
                            }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "+ Income",
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    fontSize = 12.sp
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = finColors.walletBlue,
                            shadowElevation = 4.dp,
                            modifier = Modifier.clickable {
                                showSpeedDialFab = false
                                onNavigateToAddTransaction(
                                    "TRANSFER",
                                    headerState.selectedDateMillis
                                )
                            }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "Transfer",
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    fontSize = 12.sp
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.tertiary,
                            shadowElevation = 4.dp,
                            modifier = Modifier.clickable {
                                showSpeedDialFab = false
                                onNavigateToWealthActions()
                            }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "Loans & Assets",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                FloatingActionButton(
                    onClick = { showSpeedDialFab = !showSpeedDialFab },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = CircleShape
                ) {
                    Icon(
                        imageVector = if (showSpeedDialFab) Icons.Default.Close else Icons.Default.Add,
                        contentDescription = "Add Transaction"
                    )
                }
            }
            }
        },
        contentPadding = contentPadding,
        modifier = modifier.fillMaxSize()
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.fillMaxSize()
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
                        modifier = Modifier.heightIn(min = 32.dp)
                    )
                    FilterChip(
                        selected = headerState.viewMode == LedgerViewMode.MONTH,
                        onClick = { viewModel.setViewMode(LedgerViewMode.MONTH) },
                        label = { Text("Month", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                        modifier = Modifier.heightIn(min = 32.dp)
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
                    placeholder = "Search transactions...",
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
                        .focusRequester(searchFocusRequester)
                )
            }

            // Collapsible Filter Chips
            AnimatedVisibility(visible = headerState.isFilterVisible) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val types = listOf(
                        null to "All",
                        "INCOME" to "Income",
                        "EXPENSE" to "Expense",
                        "TRANSFER" to "Transfer"
                    )
                    items(types, key = { it.second }) { (typeVal, label) ->
                        val isSelected = filterState.selectedTransactionType == typeVal
                        FilterChip(
                            selected = isSelected,
                            onClick = { viewModel.onTypeFilterSelect(typeVal) },
                            label = {
                                Text(
                                    label,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.height(30.dp)
                        )
                    }

                    item {
                        val selectedAccName =
                            filterState.accountMap[filterState.selectedAccountId]?.name
                                ?: "All Accounts"
                        FilterChip(
                            selected = filterState.selectedAccountId != null,
                            onClick = { showAccountSheet = true },
                            label = {
                                Text(
                                    "Account: $selectedAccName",
                                    fontSize = 11.sp,
                                    fontWeight = if (filterState.selectedAccountId != null) FontWeight.Bold else FontWeight.Normal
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
                            modifier = Modifier.height(30.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Body Content: Transaction Stream List
            if (txState.isLoading) {
                FullScreenLoadingIndicator()
            } else if (txState.transactions.isEmpty()) {
                Box(
                    modifier = Modifier.emptyStateCentered(hasTopHeader = true, hasFab = true)
                ) {
                    val ctaType = filterState.selectedTransactionType ?: "EXPENSE"
                    val ctaLabel = when (filterState.selectedTransactionType) {
                        "INCOME" -> "+ Add Income"
                        "TRANSFER" -> "+ Add Transfer"
                        else -> "+ Add Transaction"
                    }
                    EmptyStateView(
                        title = "No Transactions Found",
                        subtitle = if (filterState.searchQuery.isNotBlank()) "No records matching \"${filterState.searchQuery}\"" else "Tap '+' below to record your first transaction.",
                        ctaLabel = ctaLabel,
                        onCtaClick = {
                            onNavigateToAddTransaction(
                                ctaType,
                                headerState.selectedDateMillis
                            )
                        }
                    )
                }
            } else {
                val locale = LocalLocale.current.platformLocale
                val dateFormatPattern = LocalDateFormat.current
                val dayKeyFormat = remember(locale) { SimpleDateFormat("yyyy-MM-dd", locale) }
                val todayKey = remember { dayKeyFormat.format(Date()) }
                val yesterdayKey = remember { dayKeyFormat.format(Date(System.currentTimeMillis() - 86400000L)) }

                val effectiveAccountMap = txState.accountMap.ifEmpty { filterState.accountMap }

                val dayGroups by produceState(
                    initialValue = emptyList(),
                    txState.transactions,
                    effectiveAccountMap,
                    kpiState.dailyCashFlow,
                    locale,
                    dateFormatPattern
                ) {
                    value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                        val localDayKeyFormat = SimpleDateFormat("yyyy-MM-dd", locale)
                        val localDayHeaderFormat = try {
                            SimpleDateFormat(dateFormatPattern, locale)
                        } catch (_: Exception) {
                            SimpleDateFormat("EEE, dd MMM yyyy", locale)
                        }
                        txState.transactions.groupBy { tx ->
                            localDayKeyFormat.format(Date(tx.journal.timestamp))
                        }.map { (dayKey, dayTransactions) ->
                            val dayTimestamp =
                                dayTransactions.firstOrNull()?.journal?.timestamp ?: 0L
                            val dayHeaderTitle = when (dayKey) {
                                todayKey -> "Today"
                                yesterdayKey -> "Yesterday"
                                else -> localDayHeaderFormat.format(Date(dayTimestamp))
                            }

                            val dayCashFlow = kpiState.dailyCashFlow[dayKey]
                            var dayIncome = 0.0
                            var dayExpense = 0.0
                            if (dayCashFlow != null) {
                                dayIncome = dayCashFlow.incomeAmount
                                dayExpense = dayCashFlow.expenseAmount
                            } else {
                                for (tx in dayTransactions) {
                                    if (!tx.journal.isVoided) {
                                        for (leg in tx.legs) {
                                            when (effectiveAccountMap[leg.accountId]?.type) {
                                                AccountType.INCOME -> dayIncome += leg.amount
                                                AccountType.EXPENSE -> dayExpense += leg.amount
                                                else -> {}
                                            }
                                        }
                                    }
                                }
                            }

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
                }

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = screenListContentPadding(hasFab = true),
                    modifier = Modifier.fillMaxSize()
                ) {
                    dayGroups.forEach { group ->
                        // Section Header for Day
                        item(key = "header_${group.dayKey}") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 14.dp, bottom = 4.dp),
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

                        items(
                            items = group.transactions,
                            key = { it.journal.id },
                            contentType = { "transaction" }
                        ) { tx ->
                            val isSelected = tx.journal.id in selectedJournalIds
                            LedgerTransactionCard(
                                transaction = tx,
                                accountMap = effectiveAccountMap,
                                isSelectionMode = isSelectionMode,
                                isSelected = isSelected,
                                onCardClick = if (isSelectionMode) {
                                    { viewModel.toggleSelection(tx.journal.id) }
                                } else {
                                    null
                                },
                                onLongClick = { viewModel.enterSelectionMode(tx.journal.id) },
                                onDetailClick = { onNavigateToTransactionDetail(tx.journal.id) },
                                onVoid = { viewModel.voidTransaction(tx.journal.id) },
                                onDelete = { viewModel.deleteTransaction(tx.journal.id) }
                            )
                        }
                    }
                }
            }
            }

            if (showSpeedDialFab) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.32f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { showSpeedDialFab = false }
                )
            }
        }
    }

    // Modal: Date Picker Dialog
    if (showDatePickerDialog) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = headerState.selectedDateMillis
        )
        MoneyManagerDatePickerDialog(
            state = datePickerState,
            onDismissRequest = { showDatePickerDialog = false },
            onConfirm = { selectedMillis ->
                selectedMillis?.let { viewModel.onSelectDateMillis(it) }
                showDatePickerDialog = false
            }
        )
    }

    if (showAccountSheet) {
        val options = remember(filterState.accountMap) {
            listOf(
                SelectionOption<Long?>(
                    value = null,
                    title = "All Accounts",
                    subtitle = "Show transactions across all accounts"
                )
            ) + filterState.accountMap.values
                .filter {
                    (it.type == AccountType.ASSET || it.type == AccountType.LIABILITY) &&
                            !it.isInternalSecurityAccount()
                }
                .map { acc ->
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

    if (showBulkVoidSheet) {
        ModalBottomSheet(onDismissRequest = { showBulkVoidSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Void ${selectedJournalIds.size} Transaction(s)?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Balanced reversal entries will be posted for audit retention. Trade/asset-linked or already-voided entries will be skipped.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = { showBulkVoidSheet = false },
                        modifier = Modifier.weight(1f)
                    ) { Text("Cancel") }
                    Button(
                        onClick = {
                            showBulkVoidSheet = false
                            viewModel.bulkVoidSelected()
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Void All") }
                }
            }
        }
    }

    if (showBulkDeleteSheet) {
        ModalBottomSheet(onDismissRequest = { showBulkDeleteSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Delete ${selectedJournalIds.size} Transaction(s)?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
                Text(
                    text = "This permanently removes the selected entries and their ledger legs. Entries linked to trades or depreciation schedules will be skipped.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = { showBulkDeleteSheet = false },
                        modifier = Modifier.weight(1f)
                    ) { Text("Cancel") }
                    Button(
                        onClick = {
                            showBulkDeleteSheet = false
                            viewModel.bulkDeleteSelected()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier.weight(1f)
                    ) { Text("Delete Permanently") }
                }
            }
        }
    }

    if (showBulkCategorySheet && uniformSelectionType != null) {
        val categoryOptions = remember(filterState.accountMap, uniformSelectionType) {
            filterState.accountMap.values
                .filter { it.type == uniformSelectionType && it.isActive }
                .sortedBy { it.name }
                .map { cat ->
                    SelectionOption<Long?>(
                        value = cat.id,
                        title = cat.name,
                        subtitle = cat.type.name
                    )
                }
        }
        OptionSelectionSheet(
            title = "Change Category (${selectedJournalIds.size})",
            subtitle = "Select new ${uniformSelectionType.name.lowercase()} category",
            options = categoryOptions,
            selectedOption = null,
            onOptionSelected = { catId ->
                if (catId != null) {
                    viewModel.bulkRecategorizeSelected(catId, uniformSelectionType)
                }
                showBulkCategorySheet = false
            },
            onDismissRequest = { showBulkCategorySheet = false }
        )
    }
}

@Composable
fun LedgerTransactionCard(
    modifier: Modifier = Modifier,
    transaction: JournalWithLegs,
    accountMap: Map<Long, AccountEntity> = emptyMap(),
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onCardClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onDetailClick: () -> Unit = {},
    onVoid: () -> Unit,
    onDelete: () -> Unit
) {
    StandardTransactionCard(
        modifier = modifier,
        transaction = transaction,
        accountMap = accountMap,
        showDate = false,
        isSelectionMode = isSelectionMode,
        isSelected = isSelected,
        onCardClick = onCardClick,
        onLongClick = onLongClick,
        onDetailClick = onDetailClick,
        onVoid = onVoid,
        onDelete = onDelete
    )
}
