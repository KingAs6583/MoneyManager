package com.fidluc.moneymanager.feature.ledger

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.CashFlowSummaryStrip
import com.fidluc.moneymanager.core.ui.components.EmptyStateView
import com.fidluc.moneymanager.core.ui.components.FeatureInfoBottomSheet
import com.fidluc.moneymanager.core.ui.components.FullScreenLoadingIndicator
import com.fidluc.moneymanager.core.ui.components.PeriodSummaryHeader
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.emptyStateCentered
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.feature.ledger.components.LedgerDefaultTopBar
import com.fidluc.moneymanager.feature.ledger.components.LedgerDueRemindersBanner
import com.fidluc.moneymanager.feature.ledger.components.LedgerFilterChipsRow
import com.fidluc.moneymanager.feature.ledger.components.LedgerModalsHost
import com.fidluc.moneymanager.feature.ledger.components.LedgerSearchTopBar
import com.fidluc.moneymanager.feature.ledger.components.LedgerSelectionTopBar
import com.fidluc.moneymanager.feature.ledger.components.LedgerSpeedDialFab
import com.fidluc.moneymanager.feature.ledger.components.LedgerTransactionsLazyList
import com.fidluc.moneymanager.feature.ledger.components.LedgerUncategorizedBanner
import java.util.Calendar

/**
 * Standardized double-entry transaction journal screen featuring:
 * - Standard M3 TopAppBar ("Transactions")
 * - Date Switcher (< Date/Month Label >) with 1-tap DatePicker modal
 * - View Mode FilterChips ([ Day | Month ]) for switching between single-day and full-month view
 * - Dedicated 2-Column Inflow/Outflow KPI strip
 * - Color-coded transaction items (+ Income green, - Expense red, Transfer blue)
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
    uncategorizedBankCount: Int = 0,
    onOpenSandbox: () -> Unit = {},
    onOpenUncategorizedQueue: () -> Unit = {},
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
                    tx.legs.any { txState.accountMap[it.accountId]?.type == AccountType.INCOME } -> AccountType.INCOME
                    tx.legs.any { txState.accountMap[it.accountId]?.type == AccountType.EXPENSE } -> AccountType.EXPENSE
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
            val selCal = Calendar.getInstance().apply {
                timeInMillis = headerState.selectedDateMillis
            }
            val nowCal = Calendar.getInstance().apply {
                timeInMillis = now
            }
            val isSameDay =
                selCal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR) &&
                        selCal.get(Calendar.DAY_OF_YEAR) == nowCal.get(Calendar.DAY_OF_YEAR)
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
                LedgerSearchTopBar(
                    searchQuery = filterState.searchQuery,
                    searchFocusRequester = searchFocusRequester,
                    onSearchQueryChange = { viewModel.onSearchQueryChange(it) },
                    onCloseSearch = {
                        viewModel.onSearchQueryChange("")
                        viewModel.toggleSearch()
                    }
                )
            } else {
                LedgerDefaultTopBar(
                    streakDays = streakDays,
                    isTodayLogged = isTodayLogged,
                    isSearchActive = headerState.isSearchVisible || filterState.searchQuery.isNotBlank(),
                    showOverflowMenu = showOverflowMenu,
                    onToggleOverflowMenu = { showOverflowMenu = it },
                    onSearchClick = { viewModel.toggleSearch() },
                    onSelectMultiple = { viewModel.enterSelectionMode() },
                    onOpenCalendar = { onNavigateToCalendar(headerState.selectedDateMillis) },
                    onToggleFilter = { viewModel.toggleFilter() },
                    onNavigateToTemplates = onNavigateToTemplates,
                    onNavigateToImportStatement = onNavigateToImportStatement,
                    onNavigateToScheduledRules = onNavigateToScheduledRules,
                    onNavigateToAchievements = onNavigateToAchievements,
                    onOpenHelpSheet = { showHelpSheet = true }
                )
            }
        },
        snackbarHostState = snackbarHostState,
        floatingActionButton = {
            if (!isSelectionMode) {
                LedgerSpeedDialFab(
                    expanded = showSpeedDialFab,
                    onToggleExpanded = { showSpeedDialFab = !showSpeedDialFab },
                    onAddTransaction = { type ->
                        showSpeedDialFab = false
                        onNavigateToAddTransaction(type, resolveQuickAddTimestamp())
                    },
                    onNavigateToWealthActions = {
                        showSpeedDialFab = false
                        onNavigateToWealthActions()
                    }
                )
            }
        },
        contentPadding = contentPadding,
        modifier = modifier.fillMaxSize()
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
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
                        Column {
                            CashFlowSummaryStrip(
                                inflow = kpiState.monthTotalIncome,
                                outflow = kpiState.monthTotalExpense,
                                showNet = false,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                            )
                            if (filterState.searchQuery.isNotBlank()) {
                                Text(
                                    text = "Search totals reflect current period",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                )

                AnimatedVisibility(visible = headerState.isFilterVisible) {
                    LedgerFilterChipsRow(
                        selectedTransactionType = filterState.selectedTransactionType,
                        selectedAccountId = filterState.selectedAccountId,
                        accountMap = filterState.accountMap,
                        onTypeFilterSelect = { viewModel.onTypeFilterSelect(it) },
                        onOpenAccountSheet = { showAccountSheet = true }
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                if (txState.isLoading) {
                    FullScreenLoadingIndicator()
                } else if (txState.transactions.isEmpty()) {
                    if (dueRemindersCount > 0) {
                        LedgerDueRemindersBanner(
                            dueRemindersCount = dueRemindersCount,
                            onClick = onNavigateToScheduledRules,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                    }
                    if (uncategorizedBankCount > 0) {
                        LedgerUncategorizedBanner(
                            uncategorizedBankCount = uncategorizedBankCount,
                            onClick = onOpenUncategorizedQueue,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                    }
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
                    LedgerTransactionsLazyList(
                        dayGroups = txState.dayGroups,
                        effectiveAccountMap = txState.accountMap.ifEmpty { filterState.accountMap },
                        isSelectionMode = isSelectionMode,
                        selectedJournalIds = selectedJournalIds,
                        dueRemindersCount = dueRemindersCount,
                        pendingSandboxCount = pendingSandboxCount,
                        uncategorizedBankCount = uncategorizedBankCount,
                        hasMore = txState.hasMore,
                        formatter = formatter,
                        onNavigateToScheduledRules = onNavigateToScheduledRules,
                        onOpenSandbox = onOpenSandbox,
                        onOpenUncategorizedQueue = onOpenUncategorizedQueue,
                        onToggleSelection = { viewModel.toggleSelection(it) },
                        onEnterSelectionMode = { viewModel.enterSelectionMode(it) },
                        onNavigateToTransactionDetail = onNavigateToTransactionDetail,
                        onVoidTransaction = { viewModel.voidTransaction(it) },
                        onDeleteTransaction = { viewModel.deleteTransaction(it) },
                        onLoadMore = { viewModel.loadMoreAccountFiltered() }
                    )
                }
            }

            if (showSpeedDialFab) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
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
