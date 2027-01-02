package com.fidluc.moneymanager.feature.debts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.CashFlowSummaryStrip
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.MoneyManagerDatePickerDialog
import com.fidluc.moneymanager.core.ui.components.PeriodSummaryHeader
import com.fidluc.moneymanager.core.ui.components.StandardTransactionCard
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenu
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenuItem
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.icons.ReceiptLong
import com.fidluc.moneymanager.core.ui.icons.Restore
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.ui.util.sharePlainText
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.feature.accounts.AccountDetailViewMode
import com.fidluc.moneymanager.feature.debts.components.DebtDetailRepaymentModalSheet
import com.fidluc.moneymanager.feature.debts.components.ExtendDueDateSheet
import com.fidluc.moneymanager.feature.debts.components.PersonDebtHeroCard
import com.fidluc.moneymanager.feature.debts.components.RecoverBadDebtSheet
import com.fidluc.moneymanager.feature.debts.components.WriteOffBadDebtSheet
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonDebtDetailScreen(
    viewModel: PersonDebtDetailViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToTransactionDetail: (journalId: Long) -> Unit,
    onNavigateToEditDebt: (debtId: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.detailState.collectAsStateWithLifecycle()
    val accountLookupState by viewModel.accountLookupState.collectAsStateWithLifecycle()
    val bankAccountsState by viewModel.bankAccountsState.collectAsStateWithLifecycle()
    val isMutating by viewModel.isMutating.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val formatter = LocalFinancialPrivacyFormatter.current
    val datePattern = LocalDateFormat.current
    val context = LocalContext.current

    var showRepaymentSheet by remember { mutableStateOf(false) }
    var showAdditionalPrincipalSheet by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showWriteOffSheet by remember { mutableStateOf(false) }
    var showRecoverSheet by remember { mutableStateOf(false) }
    var showExtendDueDateSheet by remember { mutableStateOf(false) }
    var showDatePickerDialog by remember { mutableStateOf(false) }

    LaunchedEffect(datePattern) {
        viewModel.setDateFormatPattern(datePattern)
    }

    LaunchedEffect(Unit) {
        viewModel.userMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val summary = uiState.summary
    val account = uiState.account
    val displayName = summary?.counterpartyName ?: account?.name ?: "Personal Debt"
    val isLent =
        summary?.debtType == DebtType.LENT_TO_OTHER || account?.subType == AccountSubType.RECEIVABLE
    val currentBalance = summary?.currentBalance ?: 0.0
    val isSettled =
        (summary != null && summary.status == DebtStatus.SETTLED) || currentBalance <= 0.001
    val nowMillis = remember { System.currentTimeMillis() }

    AppScreenContainer(
        topBar = {
            DrilldownTopBar(
                title = displayName,
                subtitle = if (isLent) "Lent to Counterparty (Receivable)" else "Borrowed from Counterparty (Payable)",
                onNavigateBack = onNavigateBack,
                showPrivacyToggle = true,
                actions = {
                    InfoIconButton(
                        topic = HelpTopic.PERSON_IOU_GUIDE,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                    if (summary != null) {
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
                                    text = "Share Statement",
                                    icon = Icons.Default.Share,
                                    onClick = {
                                        showOverflowMenu = false
                                        val shareText = viewModel.buildShareableStatementText(
                                            formatter.currencySymbol
                                        )
                                        if (!sharePlainText(
                                                context,
                                                shareText,
                                                "Share Statement"
                                            )
                                        ) {
                                            scope.launch {
                                                snackbarHostState.showSnackbar("No app available to share statement.")
                                            }
                                        }
                                    }
                                )
                                TopBarOverflowMenuItem(
                                    text = if (isLent) "Lend More" else "Borrow More",
                                    icon = Icons.Default.Add,
                                    onClick = {
                                        showOverflowMenu = false
                                        showAdditionalPrincipalSheet = true
                                    }
                                )
                                // Q3: Only show Reopen when a settled record still carries a non-zero balance
                                if (summary.status == DebtStatus.SETTLED && currentBalance > 0.005) {
                                    TopBarOverflowMenuItem(
                                        text = "Reopen",
                                        icon = Icons.Filled.Restore,
                                        onClick = {
                                            showOverflowMenu = false
                                            viewModel.reopenDebt()
                                        }
                                    )
                                }
                                TopBarOverflowMenuItem(
                                    text = "Edit Loan",
                                    icon = Icons.Default.Edit,
                                    onClick = {
                                        showOverflowMenu = false
                                        onNavigateToEditDebt(summary.id)
                                    }
                                )
                                if (summary.debtType == DebtType.LENT_TO_OTHER) {
                                    if (summary.currentBalance > 0.0 && summary.status != DebtStatus.SETTLED) {
                                        TopBarOverflowMenuItem(
                                            text = "Write Off Bad Debt",
                                            icon = Icons.Outlined.ReceiptLong,
                                            onClick = {
                                                showOverflowMenu = false
                                                showWriteOffSheet = true
                                            }
                                        )
                                    }
                                    // Q4: Allow recovery whenever an unrecovered write-off exists (supports partial write-offs)
                                    if (uiState.unrecoveredWriteOffAmount > 0.005) {
                                        TopBarOverflowMenuItem(
                                            text = "Recover Bad Debt",
                                            icon = Icons.Filled.Restore,
                                            onClick = {
                                                showOverflowMenu = false
                                                showRecoverSheet = true
                                            }
                                        )
                                    }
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
        if (uiState.isLoading) {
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
                PeriodSummaryHeader(
                    dateLabel = uiState.selectedDateLabel,
                    showSteppers = uiState.viewMode != AccountDetailViewMode.ALL_TIME,
                    onPreviousClick = { viewModel.onPreviousPeriod() },
                    onNextClick = { viewModel.onNextPeriod() },
                    onDateClick = {
                        if (uiState.viewMode != AccountDetailViewMode.ALL_TIME) {
                            showDatePickerDialog = true
                        }
                    },
                    actionsSlot = {
                        FilterChip(
                            selected = uiState.viewMode == AccountDetailViewMode.MONTH,
                            onClick = { viewModel.setViewMode(AccountDetailViewMode.MONTH) },
                            label = {
                                Text(
                                    text = "Month",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.heightIn(min = 32.dp)
                        )
                        FilterChip(
                            selected = uiState.viewMode == AccountDetailViewMode.ALL_TIME,
                            onClick = { viewModel.setViewMode(AccountDetailViewMode.ALL_TIME) },
                            label = {
                                Text(
                                    text = "All Time",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.heightIn(min = 32.dp)
                        )
                    },
                    summarySlot = {
                        CashFlowSummaryStrip(
                            inflow = uiState.periodInflow,
                            outflow = uiState.periodOutflow,
                            showNet = false,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                        )
                    }
                )

                Spacer(modifier = Modifier.height(6.dp))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = screenListContentPadding(hasFab = false),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item(key = "debt_hero_card", contentType = "hero") {
                        PersonDebtHeroCard(
                            summary = summary,
                            fallbackPrincipal = account?.creditLimit ?: 0.0,
                            currentBalance = currentBalance,
                            repaidAmount = uiState.repaidAmount,
                            settlementProgress = uiState.settlementProgress,
                            isLent = isLent,
                            isSettled = isSettled,
                            nowMillis = nowMillis,
                            onPrimaryAction = { showRepaymentSheet = true },
                            onAdditionalPrincipal = { showAdditionalPrincipalSheet = true },
                            onExtendDueDate = { showExtendDueDateSheet = true },
                            onWriteOff = { showWriteOffSheet = true },
                            horizontalPadding = 0.dp
                        )
                    }
                    if (uiState.transactions.isEmpty()) {
                        item(key = "debt_empty_state", contentType = "empty") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No recorded transactions with $displayName for this period.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        items(
                            items = uiState.transactions,
                            key = { "debt_tx_${it.journal.id}" },
                            contentType = { "transaction" }
                        ) { item ->
                            StandardTransactionCard(
                                transaction = item,
                                accountMap = accountLookupState.accountMap,
                                viewingAccountId = summary?.accountId ?: account?.id ?: 0L,
                                allowExpand = true,
                                onCardClick = { onNavigateToTransactionDetail(item.journal.id) },
                                onDetailClick = { onNavigateToTransactionDetail(item.journal.id) }
                            )
                        }
                        if (uiState.hasMore) {
                            item(key = "load_more_debt_tx", contentType = "action") {
                                OutlinedButton(
                                    onClick = { viewModel.loadMoreTransactions() },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp)
                                ) {
                                    Text("Load More Transactions")
                                }
                            }
                        }
                    }

                    item(key = "debt_bottom_spacer") {
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
            }
        }
    }

    if (showRepaymentSheet && summary != null) {
        DebtDetailRepaymentModalSheet(
            summary = summary,
            bankAccounts = bankAccountsState.bankAccounts,
            isMutating = isMutating,
            onDismiss = { showRepaymentSheet = false },
            onConfirm = { amount, bankId, notes ->
                viewModel.recordRepayment(amount, bankId, notes) {
                    showRepaymentSheet = false
                }
            }
        )
    }

    if (showAdditionalPrincipalSheet && summary != null) {
        DebtDetailRepaymentModalSheet(
            summary = summary,
            bankAccounts = bankAccountsState.bankAccounts,
            isAdditionalPrincipal = true,
            isMutating = isMutating,
            onDismiss = { showAdditionalPrincipalSheet = false },
            onConfirm = { amount, bankId, notes ->
                viewModel.recordAdditionalPrincipal(amount, bankId, notes) {
                    showAdditionalPrincipalSheet = false
                }
            }
        )
    }

    if (showExtendDueDateSheet && summary != null) {
        ExtendDueDateSheet(
            summary = summary,
            isMutating = isMutating,
            onDismiss = { showExtendDueDateSheet = false },
            onConfirmDate = { newDate ->
                viewModel.extendDueDate(newDate) {
                    showExtendDueDateSheet = false
                }
            }
        )
    }

    if (showWriteOffSheet && summary != null) {
        WriteOffBadDebtSheet(
            summary = summary,
            isMutating = isMutating,
            onDismiss = { showWriteOffSheet = false },
            onConfirm = { amount, note ->
                viewModel.writeOffBadDebt(amount, note) {
                    showWriteOffSheet = false
                }
            }
        )
    }

    if (showRecoverSheet && summary != null) {
        RecoverBadDebtSheet(
            summary = summary,
            maxRecoverable = uiState.unrecoveredWriteOffAmount,
            bankAccounts = bankAccountsState.bankAccounts,
            isMutating = isMutating,
            onDismiss = { showRecoverSheet = false },
            onConfirm = { amount, bankId, note ->
                viewModel.recoverBadDebt(amount, bankId, note) {
                    showRecoverSheet = false
                }
            }
        )
    }

    if (showDatePickerDialog) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = uiState.selectedDateMillis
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
}
