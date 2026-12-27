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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.CashFlowSummaryStrip
import com.fidluc.moneymanager.core.ui.components.EmptyStateView
import com.fidluc.moneymanager.core.ui.components.FeatureInfoBottomSheet
import com.fidluc.moneymanager.core.ui.components.FullScreenLoadingIndicator
import com.fidluc.moneymanager.core.ui.components.PeriodSummaryHeader
import com.fidluc.moneymanager.core.ui.components.RootHubTopBar
import com.fidluc.moneymanager.core.ui.components.StreakFlamePill
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenu
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenuItem
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.icons.Bookmark
import com.fidluc.moneymanager.core.ui.icons.CalendarMonth
import com.fidluc.moneymanager.core.ui.icons.EventRepeat
import com.fidluc.moneymanager.core.ui.icons.FileUpload
import com.fidluc.moneymanager.core.ui.icons.FilterList
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.emptyStateCentered
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.feature.ledger.components.LedgerModalsHost
import com.fidluc.moneymanager.feature.ledger.components.LedgerSelectionTopBar
import com.fidluc.moneymanager.feature.ledger.components.LedgerTransactionCard
import com.fidluc.moneymanager.ui.theme.financialColors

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
    pendingSandboxCount: Int = 0,
    dueRemindersCount: Int = 0,
    onOpenSandbox: () -> Unit = {},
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
    BackHandler(enabled = !isSelectionMode && showSpeedDialFab) {
        showSpeedDialFab = false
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

    LaunchedEffect(Unit) {
        viewModel.userMessage.collect {
            snackbarHostState.showSnackbar(it)
        }
    }

    val resolveQuickAddTimestamp: () -> Long = remember(headerState.selectedDateMillis) {
        {
            val now = System.currentTimeMillis()
            val selCal = java.util.Calendar.getInstance().apply {
                timeInMillis = headerState.selectedDateMillis
            }
            val nowCal = java.util.Calendar.getInstance().apply {
                timeInMillis = now
            }
            val isSameDay =
                selCal.get(java.util.Calendar.YEAR) == nowCal.get(java.util.Calendar.YEAR) &&
                        selCal.get(java.util.Calendar.DAY_OF_YEAR) == nowCal.get(java.util.Calendar.DAY_OF_YEAR)
            if (isSameDay) now else headerState.selectedDateMillis
        }
    }

    AppScreenContainer(
        topBar = {
            if (isSelectionMode) {
                LedgerSelectionTopBar(
                    selectedCount = selectedJournalIds.size,
                    uniformSelectionType = uniformSelectionType,
                    onClearSelection = { viewModel.clearSelection() },
                    onSelectAll = { viewModel.selectAllVisible() },
                    onOpenBulkCategory = { showBulkCategorySheet = true },
                    onOpenBulkVoid = { showBulkVoidSheet = true },
                    onOpenBulkDelete = { showBulkDeleteSheet = true }
                )
            } else if (headerState.isSearchVisible) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                viewModel.onSearchQueryChange("")
                                viewModel.toggleSearch()
                            }
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Close Search"
                            )
                        }
                    },
                    title = {
                        BasicTextField(
                            value = filterState.searchQuery,
                            onValueChange = { viewModel.onSearchQueryChange(it) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            decorationBox = { innerTextField ->
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    if (filterState.searchQuery.isEmpty()) {
                                        Text(
                                            text = "Search transactions...",
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    innerTextField()
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(searchFocusRequester)
                        )
                    },
                    actions = {
                        if (filterState.searchQuery.isNotBlank()) {
                            IconButton(onClick = { viewModel.onSearchQueryChange("") }) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = "Clear",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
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
                                    icon = Icons.Filled.EventRepeat,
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
                                onClick = {
                                    showSpeedDialFab = false
                                    onNavigateToAddTransaction(
                                        "EXPENSE",
                                        resolveQuickAddTimestamp()
                                    )
                                },
                                shape = RoundedCornerShape(24.dp),
                                color = finColors.expense,
                                shadowElevation = 4.dp
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = "- Expense",
                                        fontWeight = FontWeight.Bold,
                                        color = finColors.onExpense,
                                        fontSize = 12.sp
                                    )
                                }
                            }

                            Surface(
                                onClick = {
                                    showSpeedDialFab = false
                                    onNavigateToAddTransaction(
                                        "INCOME",
                                        resolveQuickAddTimestamp()
                                    )
                                },
                                shape = RoundedCornerShape(24.dp),
                                color = finColors.income,
                                shadowElevation = 4.dp
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = "+ Income",
                                        fontWeight = FontWeight.Bold,
                                        color = finColors.onIncome,
                                        fontSize = 12.sp
                                    )
                                }
                            }

                            Surface(
                                onClick = {
                                    showSpeedDialFab = false
                                    onNavigateToAddTransaction(
                                        "TRANSFER",
                                        resolveQuickAddTimestamp()
                                    )
                                },
                                shape = RoundedCornerShape(24.dp),
                                color = finColors.walletBlue,
                                shadowElevation = 4.dp
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = "Transfer",
                                        fontWeight = FontWeight.Bold,
                                        color = finColors.onWalletBlue,
                                        fontSize = 12.sp
                                    )
                                }
                            }

                            Surface(
                                onClick = {
                                    showSpeedDialFab = false
                                    onNavigateToWealthActions()
                                },
                                shape = RoundedCornerShape(24.dp),
                                color = MaterialTheme.colorScheme.tertiary,
                                shadowElevation = 4.dp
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
                            contentDescription = if (showSpeedDialFab) "Close menu" else "Add Transaction"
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
                            label = {
                                Text(
                                    "Day",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            modifier = Modifier.heightIn(min = 32.dp)
                        )
                        FilterChip(
                            selected = headerState.viewMode == LedgerViewMode.MONTH,
                            onClick = { viewModel.setViewMode(LedgerViewMode.MONTH) },
                            label = {
                                Text(
                                    "Month",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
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
                            "TRANSFER" to "Transfer",
                            "VOIDED" to "Voided"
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
                                modifier = Modifier.heightIn(min = 36.dp)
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
                                        fontWeight = if (filterState.selectedAccountId != null) FontWeight.Bold else FontWeight.Normal,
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

                Spacer(modifier = Modifier.height(4.dp))

                if (dueRemindersCount > 0) {
                    Surface(
                        onClick = onNavigateToScheduledRules,
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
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
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "Review",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                // Body Content: Transaction Stream List
                if (txState.isLoading) {
                    FullScreenLoadingIndicator()
                } else if (txState.transactions.isEmpty()) {
                    Box(
                        modifier = Modifier.emptyStateCentered(hasTopHeader = true, hasFab = true)
                    ) {
                        val isVoidedFilter = filterState.selectedTransactionType == "VOIDED"
                        val ctaType =
                            if (isVoidedFilter) "EXPENSE" else (filterState.selectedTransactionType
                                ?: "EXPENSE")
                        val ctaLabel = when (filterState.selectedTransactionType) {
                            "INCOME" -> "+ Add Income"
                            "TRANSFER" -> "+ Add Transfer"
                            else -> "+ Add Transaction"
                        }
                        EmptyStateView(
                            title = if (isVoidedFilter) "No Voided Transactions" else "No Transactions Found",
                            subtitle = when {
                                filterState.searchQuery.isNotBlank() -> "No records matching \"${filterState.searchQuery}\""
                                isVoidedFilter -> "No voided entries in this period."
                                else -> "Tap '+' below to record your first transaction."
                            },
                            ctaLabel = if (isVoidedFilter) null else ctaLabel,
                            onCtaClick = if (isVoidedFilter) null else {
                                {
                                    onNavigateToAddTransaction(
                                        ctaType,
                                        resolveQuickAddTimestamp()
                                    )
                                }
                            }
                        )
                    }
                } else {
                    val effectiveAccountMap = txState.accountMap.ifEmpty { filterState.accountMap }
                    val dayGroups = txState.dayGroups

                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = screenListContentPadding(hasFab = true),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (pendingSandboxCount > 0) {
                            item(key = "sandbox_reminder_banner", contentType = "banner") {
                                Surface(
                                    onClick = { onOpenSandbox() },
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
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                        dayGroups.forEach { group ->
                            // Section Header for Day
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
                                                color = finColors.income
                                            )
                                        }
                                        if (group.dayExpense > 0.0) {
                                            Text(
                                                text = "Out " + formatter.formatOverview(group.dayExpense),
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
                                val journalId = tx.journal.id
                                val isSelected = journalId in selectedJournalIds
                                val onCardClick = remember(isSelectionMode, journalId) {
                                    if (isSelectionMode) {
                                        { viewModel.toggleSelection(journalId) }
                                    } else {
                                        null
                                    }
                                }
                                val onLongClick = remember(journalId) {
                                    { viewModel.enterSelectionMode(journalId) }
                                }
                                val onDetailClick = remember(journalId) {
                                    { onNavigateToTransactionDetail(journalId) }
                                }
                                val onVoid = remember(journalId) {
                                    { viewModel.voidTransaction(journalId) }
                                }
                                val onDelete = remember(journalId) {
                                    { viewModel.deleteTransaction(journalId) }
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

                        if (txState.hasMore) {
                            item(key = "load_more_account_filtered") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    TextButton(onClick = { viewModel.loadMoreAccountFiltered() }) {
                                        Text("Load more transactions")
                                    }
                                }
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

    LedgerModalsHost(
        showDatePickerDialog = showDatePickerDialog,
        selectedDateMillis = headerState.selectedDateMillis,
        onSelectDateMillis = { viewModel.onSelectDateMillis(it) },
        onDismissDatePicker = { showDatePickerDialog = false },
        showAccountSheet = showAccountSheet,
        accountMap = filterState.accountMap,
        selectedAccountId = filterState.selectedAccountId,
        onAccountSelected = { accId -> viewModel.onAccountFilterSelect(accId) },
        onDismissAccountSheet = { showAccountSheet = false },
        showBulkVoidSheet = showBulkVoidSheet,
        selectedCount = selectedJournalIds.size,
        onConfirmBulkVoid = {
            showBulkVoidSheet = false
            viewModel.bulkVoidSelected()
        },
        onDismissBulkVoid = { showBulkVoidSheet = false },
        showBulkDeleteSheet = showBulkDeleteSheet,
        onConfirmBulkDelete = {
            showBulkDeleteSheet = false
            viewModel.bulkDeleteSelected()
        },
        onDismissBulkDelete = { showBulkDeleteSheet = false },
        showBulkCategorySheet = showBulkCategorySheet,
        uniformSelectionType = uniformSelectionType,
        onBulkCategorySelected = { catId ->
            viewModel.bulkRecategorizeSelected(catId, uniformSelectionType!!)
        },
        onDismissBulkCategory = { showBulkCategorySheet = false }
    )
}
