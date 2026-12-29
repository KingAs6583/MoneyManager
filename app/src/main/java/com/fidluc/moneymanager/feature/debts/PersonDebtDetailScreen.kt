package com.fidluc.moneymanager.feature.debts

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.CashFlowSummaryStrip
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.MoneyManagerDatePickerDialog
import com.fidluc.moneymanager.core.ui.components.MoneyManagerModalBottomSheet
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.components.PeriodSummaryHeader
import com.fidluc.moneymanager.core.ui.components.StandardTransactionCard
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenu
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenuItem
import com.fidluc.moneymanager.core.ui.components.rememberCurrencyVisualTransformation
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.icons.ReceiptLong
import com.fidluc.moneymanager.core.ui.icons.Restore
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.NumericInputGrouping
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.feature.accounts.AccountDetailViewMode
import com.fidluc.moneymanager.feature.debts.components.DebtDetailRepaymentModalSheet
import com.fidluc.moneymanager.feature.debts.components.formatDueDate
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonDebtDetailScreen(
    viewModel: PersonDebtDetailViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToTransactionDetail: (journalId: Long) -> Unit,
    onNavigateToEditDebt: (debtId: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val context = LocalContext.current

    var showRepaymentSheet by remember { mutableStateOf(false) }
    var showAdditionalPrincipalSheet by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showWriteOffSheet by remember { mutableStateOf(false) }
    var showRecoverSheet by remember { mutableStateOf(false) }
    var showDatePickerDialog by remember { mutableStateOf(false) }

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
    var showExtendDueDateSheet by remember { mutableStateOf(false) }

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
                                        val sendIntent = Intent().apply {
                                            action = Intent.ACTION_SEND
                                            putExtra(Intent.EXTRA_TEXT, shareText)
                                            type = "text/plain"
                                        }
                                        val shareIntent =
                                            Intent.createChooser(sendIntent, "Share Statement")
                                        context.startActivity(shareIntent)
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
                                if (isSettled) {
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
                                    } else if (summary.status == DebtStatus.SETTLED && uiState.unrecoveredWriteOffAmount > 0.005) {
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
                // 1. Hero Net Position Card
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val positionLabel = when {
                                isSettled -> "SETTLED IN FULL"
                                isLent -> "OWES YOU"
                                else -> "YOU OWE"
                            }
                            val positionColor = when {
                                isSettled -> MaterialTheme.colorScheme.onSurfaceVariant
                                isLent -> finColors.income
                                else -> finColors.expense
                            }
                            Text(
                                text = positionLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = positionColor,
                                letterSpacing = 1.sp
                            )

                            if (summary?.dueDate != null) {
                                val isOverdue = !isSettled && summary.dueDate < nowMillis
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = when {
                                        isSettled -> finColors.income.copy(alpha = 0.12f)
                                        isOverdue -> finColors.rose.copy(alpha = 0.14f)
                                        else -> MaterialTheme.colorScheme.surfaceVariant
                                    }
                                ) {
                                    Text(
                                        text = if (isOverdue) {
                                            val days = java.util.concurrent.TimeUnit.MILLISECONDS
                                                .toDays(nowMillis - summary.dueDate)
                                                .coerceAtLeast(1L)
                                            "Overdue by ${days}d"
                                        } else {
                                            formatDueDate(summary.dueDate)
                                        },
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = when {
                                            isSettled -> finColors.income
                                            isOverdue -> finColors.rose
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(
                                            horizontal = 8.dp,
                                            vertical = 3.dp
                                        )
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = formatter.format(abs(currentBalance)),
                            style = MaterialTheme.financialTypography.large,
                            fontWeight = FontWeight.Bold,
                            color = if (isSettled) MaterialTheme.colorScheme.onSurfaceVariant else if (isLent) finColors.income else finColors.expense
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        // Settlement Progress Bar
                        LinearProgressIndicator(
                            progress = { uiState.settlementProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = if (isSettled) finColors.income else if (isLent) finColors.income else finColors.expense,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Repaid: ${formatter.format(uiState.repaidAmount)} (${
                                    String.format(
                                        Locale.US,
                                        "%.1f%%",
                                        uiState.settlementProgress * 100f
                                    )
                                })",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Principal: ${formatter.format(summary?.principalAmount ?: (account?.creditLimit ?: 0.0))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        if (!isSettled) {
                            Button(
                                onClick = { showRepaymentSheet = true },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isLent) finColors.income else finColors.expense
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 36.dp)
                            ) {
                                Text(
                                    text = if (isLent) "Receive Payment" else "Make Payment",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isLent) finColors.onIncome else finColors.onExpense
                                )
                            }
                            val isOverdue = summary?.dueDate != null && summary.dueDate < nowMillis
                            if (isOverdue) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { showExtendDueDateSheet = true },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = "Extend Date",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                    if (isLent) {
                                        OutlinedButton(
                                            onClick = { showWriteOffSheet = true },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                text = "Write Off Bad Debt",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = finColors.rose,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            OutlinedButton(
                                onClick = { showAdditionalPrincipalSheet = true },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 36.dp)
                            ) {
                                Text(
                                    text = if (isLent) "Lend More" else "Borrow Again",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // 2. Period Filter Header (Month vs All Time)
                PeriodSummaryHeader(
                    dateLabel = uiState.selectedDateLabel,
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
                                    "Month",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            modifier = Modifier.heightIn(min = 32.dp)
                        )
                        FilterChip(
                            selected = uiState.viewMode == AccountDetailViewMode.ALL_TIME,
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

                // 3. Chronological Transactions Ledger
                if (uiState.transactions.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No recorded transactions with $displayName for this period.",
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
                        items(
                            items = uiState.transactions,
                            key = { "debt_tx_${it.journal.id}" },
                            contentType = { "transaction" }
                        ) { item ->
                            StandardTransactionCard(
                                transaction = item,
                                accountMap = uiState.accountMap,
                                viewingAccountId = summary?.accountId ?: account?.id ?: 0L,
                                allowExpand = true,
                                onCardClick = { onNavigateToTransactionDetail(item.journal.id) },
                                onDetailClick = { onNavigateToTransactionDetail(item.journal.id) }
                            )
                        }
                        if (uiState.hasMore) {
                            item(key = "load_more_debt_tx") {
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
                }
            }
        }
    }

    // Modal: Repayment Sheet
    if (showRepaymentSheet && summary != null) {
        DebtDetailRepaymentModalSheet(
            summary = summary,
            bankAccounts = uiState.bankAccounts,
            onDismiss = { showRepaymentSheet = false },
            onConfirm = { amount, bankId, notes ->
                viewModel.recordRepayment(amount, bankId, notes)
                showRepaymentSheet = false
            }
        )
    }

    // Modal: Lend More / Borrow Again Sheet
    if (showAdditionalPrincipalSheet && summary != null) {
        DebtDetailRepaymentModalSheet(
            summary = summary,
            bankAccounts = uiState.bankAccounts,
            isAdditionalPrincipal = true,
            onDismiss = { showAdditionalPrincipalSheet = false },
            onConfirm = { amount, bankId, notes ->
                viewModel.recordAdditionalPrincipal(amount, bankId, notes)
                showAdditionalPrincipalSheet = false
            }
        )
    }

    if (showExtendDueDateSheet && summary != null) {
        val baseDue =
            maxOf(summary.dueDate ?: System.currentTimeMillis(), System.currentTimeMillis())
        var showCustomDatePicker by remember { mutableStateOf(false) }
        if (showCustomDatePicker) {
            val pickerState = rememberDatePickerState(initialSelectedDateMillis = baseDue)
            MoneyManagerDatePickerDialog(
                state = pickerState,
                onDismissRequest = { showCustomDatePicker = false },
                onConfirm = { picked ->
                    picked?.let { viewModel.extendDueDate(it) }
                    showCustomDatePicker = false
                    showExtendDueDateSheet = false
                }
            )
        }
        MoneyManagerModalBottomSheet(
            onDismissRequest = { showExtendDueDateSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Extend Due Date",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Choose a new due date for ${summary.counterpartyName}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(7, 15, 30).forEach { days ->
                        OutlinedButton(
                            onClick = {
                                val newDate =
                                    baseDue + java.util.concurrent.TimeUnit.DAYS.toMillis(days.toLong())
                                viewModel.extendDueDate(newDate)
                                showExtendDueDateSheet = false
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("+$days Days", maxLines = 1)
                        }
                    }
                }
                Button(
                    onClick = { showCustomDatePicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Pick Custom Date")
                }
            }
        }
    }

    if (showWriteOffSheet && summary != null) {
        var writeOffNote by remember { mutableStateOf("") }
        val formatter = LocalFinancialPrivacyFormatter.current
        MoneyManagerModalBottomSheet(
            onDismissRequest = { showWriteOffSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Write Off Bad Debt?",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Write off ${formatter.formatOverview(summary.currentBalance)} owed by ${summary.counterpartyName} as a Bad Debt expense. Your bank balance will not change.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                MoneyManagerTextField(
                    value = writeOffNote,
                    onValueChange = { writeOffNote = it },
                    label = "Reason / Note (Optional)",
                    placeholder = "e.g. Unrecoverable",
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = { showWriteOffSheet = false },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("Cancel", maxLines = 1, softWrap = false)
                    }
                    Button(
                        onClick = {
                            viewModel.writeOffBadDebt(summary.currentBalance, writeOffNote)
                            showWriteOffSheet = false
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.financialColors.rose),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text(
                            "Write Off",
                            color = finColors.onRose,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }

    if (showRecoverSheet && summary != null) {
        var recoverAmountText by remember { mutableStateOf("") }
        var recoverNote by remember { mutableStateOf("") }
        var selectedBankId by remember { mutableStateOf<Long?>(null) }
        MoneyManagerModalBottomSheet(
            onDismissRequest = { showRecoverSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Recover Bad Debt",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                val maxRecoverable = uiState.unrecoveredWriteOffAmount
                val parsedAmt = recoverAmountText.toDoubleOrNull()
                val isRecoveryInputError = recoverAmountText.isNotBlank() && (
                        parsedAmt == null || !parsedAmt.isFinite() || parsedAmt <= 0.0 ||
                                parsedAmt > maxRecoverable + 0.005
                        )
                Text(
                    text = "Record money recovered from ${summary.counterpartyName} as Bad Debt Recovery income (max ${
                        formatter.formatExact(
                            maxRecoverable
                        )
                    }).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                MoneyManagerTextField(
                    value = recoverAmountText,
                    onValueChange = {
                        recoverAmountText =
                            NumericInputGrouping.sanitizeDecimalInput(it, maxDecimals = 2)
                    },
                    label = "Recovered Amount",
                    placeholder = "0.00",
                    isError = isRecoveryInputError,
                    supportingText = if (isRecoveryInputError) {
                        {
                            Text(
                                "Enter an amount between 0.01 and ${
                                    formatter.formatExact(
                                        maxRecoverable
                                    )
                                }"
                            )
                        }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    visualTransformation = rememberCurrencyVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (uiState.bankAccounts.isNotEmpty()) {
                    Text(
                        text = "Deposit To",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        uiState.bankAccounts.forEach { acc ->
                            FilterChip(
                                selected = selectedBankId == acc.id,
                                onClick = { selectedBankId = acc.id },
                                label = { Text(acc.name, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                    if (selectedBankId == null) {
                        Text(
                            text = "Select a deposit account to enable recovery.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Text(
                        text = "No active bank or cash account found. Add one first.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                MoneyManagerTextField(
                    value = recoverNote,
                    onValueChange = { recoverNote = it },
                    label = "Note (Optional)",
                    placeholder = "e.g. Partial recovery via UPI",
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = { showRecoverSheet = false },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("Cancel", maxLines = 1, softWrap = false)
                    }
                    val recoveryAmt = parsedAmt ?: 0.0
                    val isRecoveryValid = recoveryAmt.isFinite() &&
                            recoveryAmt > 0.0 &&
                            recoveryAmt <= maxRecoverable + 0.005
                    Button(
                        onClick = {
                            val bankId = selectedBankId ?: return@Button
                            if (!isRecoveryValid) return@Button
                            viewModel.recoverBadDebt(recoveryAmt, bankId, recoverNote)
                            showRecoverSheet = false
                        },
                        enabled = isRecoveryValid && selectedBankId != null,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.financialColors.income),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text(
                            "Record Recovery",
                            color = finColors.onIncome,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }

    // Modal: Date Picker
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
