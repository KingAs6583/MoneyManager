package com.fidluc.moneymanager.feature.accounts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AmountNotesTransferSheet
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.CashFlowSummaryStrip
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.MoneyManagerDatePickerDialog
import com.fidluc.moneymanager.core.ui.components.PeriodSummaryHeader
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenu
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenuItem
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.icons.FileUpload
import com.fidluc.moneymanager.core.ui.icons.SwapHoriz
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.ui.util.sharePlainText
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.feature.accounts.components.AccountCategorySlicesTab
import com.fidluc.moneymanager.feature.accounts.components.AccountDetailHeaderCard
import com.fidluc.moneymanager.feature.accounts.components.AccountMonthlyFlowTab
import com.fidluc.moneymanager.feature.accounts.components.AccountTransactionsTab
import kotlinx.coroutines.launch

private val FLOW_TAB_SUBTYPES = setOf(
    AccountSubType.BANK,
    AccountSubType.CASH,
    AccountSubType.CREDIT_CARD
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountDetailScreen(
    viewModel: AccountDetailViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToTransactionDetail: (journalId: Long) -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToEditAccount: (accountId: Long) -> Unit = {},
    onNavigateToCreateAsset: (name: String, cost: Double?, notes: String, includeInNetWorth: Boolean) -> Unit = { _, _, _, _ -> },
    onNavigateToImportStatement: (accountId: Long) -> Unit = {}
) {
    val headerState by viewModel.headerUiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val formatter = LocalFinancialPrivacyFormatter.current

    var showEnvelopeTransferSheet by remember { mutableStateOf(false) }
    var showAccountTransferSheet by remember { mutableStateOf(false) }
    var showPayCardBillSheet by remember { mutableStateOf(false) }
    var showDatePickerDialog by remember { mutableStateOf(false) }
    var transferSheetError by remember { mutableStateOf<String?>(null) }

    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        viewModel.userMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    AppScreenContainer(
        topBar = {
            val context = LocalContext.current
            DrilldownTopBar(
                title = headerState.account?.name ?: "Account Details",
                subtitle = headerState.account?.type?.name?.replace("_", " "),
                onNavigateBack = onNavigateBack,
                showPrivacyToggle = true,
                actions = {
                    InfoIconButton(
                        topic = HelpTopic.ACCOUNT_RECONCILIATION,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                    headerState.account?.let { account ->
                        var showOverflowMenu by remember { mutableStateOf(false) }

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
                                    text = "Edit Account",
                                    icon = Icons.Default.Edit,
                                    onClick = {
                                        showOverflowMenu = false
                                        onNavigateToEditAccount(account.id)
                                    }
                                )
                                if (headerState.isPersonAccount) {
                                    TopBarOverflowMenuItem(
                                        text = "Share Statement",
                                        icon = Icons.Default.Share,
                                        onClick = {
                                            showOverflowMenu = false
                                            val shareText =
                                                viewModel.buildShareableStatementText(formatter.currencySymbol)
                                            if (!sharePlainText(
                                                    context,
                                                    shareText,
                                                    "Share Statement"
                                                )
                                            ) {
                                                coroutineScope.launch {
                                                    snackbarHostState.showSnackbar("No app available to share statement.")
                                                }
                                            }
                                        }
                                    )
                                }
                                if (headerState.isCreditCard) {
                                    TopBarOverflowMenuItem(
                                        text = "Pay Card Bill",
                                        icon = Icons.Filled.SwapHoriz,
                                        onClick = {
                                            showOverflowMenu = false
                                            showPayCardBillSheet = true
                                        }
                                    )
                                    TopBarOverflowMenuItem(
                                        text = "Transfer from Card",
                                        icon = Icons.Filled.SwapHoriz,
                                        onClick = {
                                            showOverflowMenu = false
                                            showAccountTransferSheet = true
                                        }
                                    )
                                } else {
                                    TopBarOverflowMenuItem(
                                        text = "Transfer to Account",
                                        icon = Icons.Filled.SwapHoriz,
                                        onClick = {
                                            showOverflowMenu = false
                                            showAccountTransferSheet = true
                                        }
                                    )
                                }
                                if (account.type == AccountType.ASSET && account.subType != AccountSubType.PHYSICAL_ASSET) {
                                    TopBarOverflowMenuItem(
                                        text = "Capitalize as Asset",
                                        icon = Icons.Default.Add,
                                        onClick = {
                                            showOverflowMenu = false
                                            onNavigateToCreateAsset(
                                                account.name,
                                                headerState.balance,
                                                account.notes,
                                                account.includeInNetWorth
                                            )
                                        }
                                    )
                                }
                                if (account.subType == AccountSubType.BANK || account.subType == AccountSubType.CREDIT_CARD || account.subType == AccountSubType.CASH) {
                                    TopBarOverflowMenuItem(
                                        text = "Import Statement",
                                        icon = Icons.Filled.FileUpload,
                                        onClick = {
                                            showOverflowMenu = false
                                            onNavigateToImportStatement(account.id)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            )
        },
        snackbarHostState = snackbarHostState,
        isStandalone = true,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        if (headerState.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                AccountDetailHeaderCard(
                    headerState = headerState,
                    onOpenEnvelopeTransfer = { showEnvelopeTransferSheet = true },
                    onOpenAccountTransfer = {
                        if (headerState.isCreditCard) showPayCardBillSheet = true
                        else showAccountTransferSheet = true
                    }
                )

                Spacer(modifier = Modifier.height(6.dp))

                if (headerState.isPersonAccount) {
                    AccountPeriodSummaryHeader(
                        headerState = headerState,
                        viewModel = viewModel,
                        onDateClick = { showDatePickerDialog = true }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    val txState by viewModel.transactionsTabUiState.collectAsStateWithLifecycle()
                    AccountTransactionsTab(
                        transactions = txState.transactions,
                        viewingAccountId = headerState.account?.id ?: 0L,
                        accountEntity = headerState.account,
                        accountMap = txState.accountMap,
                        runningBalances = txState.runningBalances,
                        hasMore = txState.hasMore,
                        onLoadMore = { viewModel.loadMoreTransactions() },
                        onNavigateToTransactionDetail = onNavigateToTransactionDetail,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    val showFlowTab = headerState.account?.subType in FLOW_TAB_SUBTYPES
                    key(showFlowTab) {
                        val tabs = remember(showFlowTab) {
                            if (showFlowTab) {
                                listOf("Transactions", "Breakdown", "Flow")
                            } else {
                                listOf("Transactions", "Breakdown")
                            }
                        }
                        val pagerState = rememberPagerState(pageCount = { tabs.size })
                        val showPeriodHeader by remember(showFlowTab, pagerState) {
                            derivedStateOf { !(showFlowTab && pagerState.settledPage == 2) }
                        }

                        AnimatedVisibility(
                            visible = showPeriodHeader,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Column {
                                AccountPeriodSummaryHeader(
                                    headerState = headerState,
                                    viewModel = viewModel,
                                    onDateClick = { showDatePickerDialog = true }
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                        }

                        SecondaryTabRow(
                            selectedTabIndex = pagerState.currentPage,
                            containerColor = Color.Transparent,
                            contentColor = MaterialTheme.colorScheme.primary,
                            divider = {},
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            tabs.forEachIndexed { index, title ->
                                val isSelected = pagerState.currentPage == index
                                Tab(
                                    selected = isSelected,
                                    onClick = {
                                        coroutineScope.launch {
                                            pagerState.animateScrollToPage(index)
                                        }
                                    },
                                    text = {
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                )
                            }
                        }

                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize()
                        ) { page ->
                            when (page) {
                                0 -> {
                                    val txState by viewModel.transactionsTabUiState.collectAsStateWithLifecycle()
                                    AccountTransactionsTab(
                                        transactions = txState.transactions,
                                        viewingAccountId = headerState.account?.id ?: 0L,
                                        accountEntity = headerState.account,
                                        accountMap = txState.accountMap,
                                        runningBalances = txState.runningBalances,
                                        hasMore = txState.hasMore,
                                        onLoadMore = { viewModel.loadMoreTransactions() },
                                        onNavigateToTransactionDetail = onNavigateToTransactionDetail
                                    )
                                }

                                1 -> {
                                    val slicesState by viewModel.categorySlicesTabUiState.collectAsStateWithLifecycle()
                                    AccountCategorySlicesTab(
                                        sections = slicesState.sections,
                                        isLoading = slicesState.isLoading
                                    )
                                }

                                2 -> {
                                    val flowState by viewModel.monthlyFlowTabUiState.collectAsStateWithLifecycle()
                                    AccountMonthlyFlowTab(
                                        state = flowState,
                                        onRangeChange = { viewModel.setFlowRange(it) },
                                        onOpenTransactions = { monthKey ->
                                            viewModel.jumpToMonth(monthKey)
                                            coroutineScope.launch {
                                                pagerState.animateScrollToPage(0)
                                            }
                                        },
                                        onOpenBreakdown = { monthKey ->
                                            viewModel.jumpToMonth(monthKey)
                                            coroutineScope.launch {
                                                pagerState.animateScrollToPage(1)
                                            }
                                        }
                                    )
                                }
                            }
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
        MoneyManagerDatePickerDialog(
            state = datePickerState,
            onDismissRequest = { showDatePickerDialog = false },
            onConfirm = { selectedMillis ->
                selectedMillis?.let { viewModel.onSelectDate(it) }
                showDatePickerDialog = false
            }
        )
    }

    // Modal: Move to Envelope
    if (showEnvelopeTransferSheet) {
        val pickersState by viewModel.auxiliaryPickersUiState.collectAsStateWithLifecycle()
        val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
        AccountTransferActionSheet(
            title = "Move Money to Envelope",
            selectorLabel = "Target Envelope",
            items = pickersState.activeEnvelopes,
            itemLabel = { it.name },
            itemKey = { it.id },
            searchPlaceholder = "Search envelope...",
            selectorPlaceholder = "Select Envelope",
            amountLabel = "Amount",
            notesLabel = "Notes / Memo (Optional)",
            confirmText = "Confirm Transfer",
            isSaving = isSaving,
            errorMessage = transferSheetError,
            onErrorChange = { transferSheetError = it },
            onClose = { showEnvelopeTransferSheet = false },
            onExecute = { envelope, amount, notes, onError, onSuccess ->
                viewModel.transferToEnvelope(
                    envelopeId = envelope.id,
                    amount = amount,
                    notes = notes,
                    onError = onError,
                    onSuccess = onSuccess
                )
            }
        )
    }

    // Modal: Pay Card Bill (Bank -> Credit Card)
    if (showPayCardBillSheet) {
        val pickersState by viewModel.auxiliaryPickersUiState.collectAsStateWithLifecycle()
        val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
        AccountTransferActionSheet(
            title = "Pay Card Bill",
            selectorLabel = "Pay From Account",
            items = pickersState.payFromBankAccounts,
            itemLabel = { it.name },
            itemSecondaryLabel = { it.currency },
            itemKey = { it.id },
            searchPlaceholder = "Search bank or cash account...",
            selectorPlaceholder = "Select Pay From Account",
            amountLabel = "Payment Amount",
            notesLabel = "Payment Memo (Optional)",
            confirmText = "Pay Bill",
            isSaving = isSaving,
            errorMessage = transferSheetError,
            onErrorChange = { transferSheetError = it },
            onClose = { showPayCardBillSheet = false },
            onExecute = { target, amount, notes, onError, onSuccess ->
                viewModel.payCreditCardBill(
                    fromBankAccountId = target.id,
                    amount = amount,
                    notes = notes,
                    onError = onError,
                    onSuccess = onSuccess
                )
            }
        )
    }

    // Modal: Transfer to Another Account (Outgoing from current account)
    if (showAccountTransferSheet) {
        val pickersState by viewModel.auxiliaryPickersUiState.collectAsStateWithLifecycle()
        val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
        AccountTransferActionSheet(
            title = "Transfer to Another Account",
            selectorLabel = "Destination Account",
            items = pickersState.otherAccounts,
            itemLabel = { it.name },
            itemSecondaryLabel = { it.currency },
            itemKey = { it.id },
            searchPlaceholder = "Search destination account...",
            selectorPlaceholder = "Select Destination Account",
            amountLabel = "Transfer Amount",
            notesLabel = "Transfer Memo (Optional)",
            confirmText = "Execute Transfer",
            isSaving = isSaving,
            errorMessage = transferSheetError,
            onErrorChange = { transferSheetError = it },
            onClose = { showAccountTransferSheet = false },
            onExecute = { target, amount, notes, onError, onSuccess ->
                viewModel.transferToAccount(
                    targetAccountId = target.id,
                    amount = amount,
                    notes = notes,
                    onError = onError,
                    onSuccess = onSuccess
                )
            }
        )
    }
}

@Composable
private fun AccountPeriodSummaryHeader(
    headerState: AccountDetailHeaderUiState,
    viewModel: AccountDetailViewModel,
    onDateClick: () -> Unit
) {
    PeriodSummaryHeader(
        dateLabel = headerState.selectedDateLabel,
        showSteppers = headerState.viewMode != AccountDetailViewMode.ALL_TIME,
        onPreviousClick = { viewModel.onPreviousPeriod() },
        onNextClick = { viewModel.onNextPeriod() },
        onDateClick = {
            if (headerState.viewMode != AccountDetailViewMode.ALL_TIME) {
                onDateClick()
            }
        },
        actionsSlot = {
            if (headerState.isPersonAccount) {
                FilterChip(
                    selected = headerState.viewMode == AccountDetailViewMode.MONTH,
                    onClick = { viewModel.setViewMode(AccountDetailViewMode.MONTH) },
                    label = {
                        Text(
                            "Month",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    modifier = Modifier.heightIn(min = 32.dp)
                )
                FilterChip(
                    selected = headerState.viewMode == AccountDetailViewMode.ALL_TIME,
                    onClick = { viewModel.setViewMode(AccountDetailViewMode.ALL_TIME) },
                    label = {
                        Text(
                            "All Time",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    modifier = Modifier.heightIn(min = 32.dp)
                )
            } else {
                FilterChip(
                    selected = headerState.viewMode == AccountDetailViewMode.DAY,
                    onClick = { viewModel.setViewMode(AccountDetailViewMode.DAY) },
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
                    selected = headerState.viewMode == AccountDetailViewMode.MONTH,
                    onClick = { viewModel.setViewMode(AccountDetailViewMode.MONTH) },
                    label = {
                        Text(
                            "Month",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    modifier = Modifier.heightIn(min = 32.dp)
                )
            }
        },
        summarySlot = {
            CashFlowSummaryStrip(
                inflow = headerState.periodInflow,
                outflow = headerState.periodOutflow,
                showNet = false,
                inflowLabel = if (headerState.isCreditCard) "PAYMENTS" else "INFLOW",
                outflowLabel = if (headerState.isCreditCard) "CHARGES" else "OUTFLOW",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
            )
        }
    )
}

@Composable
private fun <T> AccountTransferActionSheet(
    title: String,
    selectorLabel: String,
    items: List<T>,
    itemLabel: (T) -> String,
    itemKey: (T) -> Any,
    searchPlaceholder: String,
    selectorPlaceholder: String,
    amountLabel: String,
    notesLabel: String,
    confirmText: String,
    isSaving: Boolean,
    errorMessage: String?,
    onErrorChange: (String?) -> Unit,
    onClose: () -> Unit,
    onExecute: (
        item: T,
        amount: Double,
        notes: String,
        onError: (String) -> Unit,
        onSuccess: () -> Unit
    ) -> Unit,
    itemSecondaryLabel: ((T) -> String)? = null
) {
    AmountNotesTransferSheet(
        title = title,
        selectorLabel = selectorLabel,
        items = items,
        itemLabel = itemLabel,
        itemSecondaryLabel = itemSecondaryLabel,
        itemKey = itemKey,
        searchPlaceholder = searchPlaceholder,
        selectorPlaceholder = selectorPlaceholder,
        amountLabel = amountLabel,
        notesLabel = notesLabel,
        confirmText = confirmText,
        isSaving = isSaving,
        errorMessage = errorMessage,
        onDismiss = {
            onErrorChange(null)
            onClose()
        },
        onConfirm = { item, amount, notes ->
            onErrorChange(null)
            onExecute(
                item,
                amount,
                notes,
                { err -> onErrorChange(err) },
                {
                    onErrorChange(null)
                    onClose()
                }
            )
        }
    )
}
