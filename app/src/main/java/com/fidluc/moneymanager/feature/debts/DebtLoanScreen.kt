package com.fidluc.moneymanager.feature.debts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Personal Lending & Borrowing hub managing IOUs, friend loans, and counterparty debt obligations
 * with native double-entry ledger settlement (Zero popups, zero emojis).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtLoanScreen(
    viewModel: DebtLoanViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val kpiState by viewModel.kpiUiState.collectAsStateWithLifecycle()
    val userMessage by viewModel.userMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    val tabs = listOf("Lent", "Borrowed")
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    val coroutineScope = rememberCoroutineScope()

    var showCreateSheet by remember { mutableStateOf(false) }
    var selectedDebtForRepayment by remember { mutableStateOf<DebtLoanSummaryTuple?>(null) }
    var selectedDebtForHistory by remember { mutableStateOf<DebtLoanSummaryTuple?>(null) }

    LaunchedEffect(userMessage) {
        userMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Personal Lending & Debts",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateSheet = true },
                containerColor = finColors.walletBlue,
                contentColor = Color.White,
                shape = CircleShape
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Debt / Loan")
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // KPI Summary Card
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                        RoundedCornerShape(18.dp)
                    )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "MONEY LENT",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                letterSpacing = 1.sp
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = formatter.format(kpiState.totalLentAmount),
                                style = MaterialTheme.financialTypography.medium,
                                color = finColors.income
                            )
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "MONEY BORROWED",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                letterSpacing = 1.sp
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = formatter.format(kpiState.totalBorrowedAmount),
                                style = MaterialTheme.financialTypography.medium,
                                color = finColors.rose
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Net Receivables Balance",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = (if (kpiState.netLentBalance >= 0) "+" else "") + formatter.format(
                                kpiState.netLentBalance
                            ),
                            style = MaterialTheme.financialTypography.small,
                            fontWeight = FontWeight.Bold,
                            color = if (kpiState.netLentBalance >= 0) finColors.income else finColors.rose
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Tab Selector: Lent vs Borrowed
            SecondaryTabRow(
                selectedTabIndex = pagerState.currentPage,
                containerColor = MaterialTheme.colorScheme.background,
                contentColor = finColors.income,
                divider = {},
                modifier = Modifier.fillMaxWidth()
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = pagerState.currentPage == index,
                        onClick = {
                            coroutineScope.launch { pagerState.animateScrollToPage(index) }
                        },
                        text = {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (pagerState.currentPage == index) FontWeight.Bold else FontWeight.Normal,
                                color = if (pagerState.currentPage == index) finColors.income else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Pager content
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                when (page) {
                    0 -> {
                        val lentState by viewModel.lentTabUiState.collectAsStateWithLifecycle()
                        if (lentState.lentDebts.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No loans given to others.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(lentState.lentDebts, key = { it.id }) { debt ->
                                    DebtCard(
                                        debt = debt,
                                        onRepayClick = { selectedDebtForRepayment = debt },
                                        onCardClick = { selectedDebtForHistory = debt }
                                    )
                                }
                                item { Spacer(modifier = Modifier.height(80.dp)) }
                            }
                        }
                    }

                    else -> {
                        val borrowedState by viewModel.borrowedTabUiState.collectAsStateWithLifecycle()
                        if (borrowedState.borrowedDebts.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No borrowings from others.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(borrowedState.borrowedDebts, key = { it.id }) { debt ->
                                    DebtCard(
                                        debt = debt,
                                        onRepayClick = { selectedDebtForRepayment = debt },
                                        onCardClick = { selectedDebtForHistory = debt }
                                    )
                                }
                                item { Spacer(modifier = Modifier.height(80.dp)) }
                            }
                        }
                    }
                }
            }
        }
    }

    // Modal Bottom Sheet: Create Loan / Debt
    if (showCreateSheet) {
        val bankAccountsState by viewModel.bankAccountsUiState.collectAsStateWithLifecycle()
        CreateDebtModalBottomSheet(
            bankAccounts = bankAccountsState.bankAccounts,
            onDismiss = { showCreateSheet = false },
            onConfirm = { name, type, amount, bankAccountId, dueDate, notes ->
                viewModel.createLoan(name, type, amount, bankAccountId, dueDate, notes)
                showCreateSheet = false
            }
        )
    }

    // Modal Bottom Sheet: Record Repayment
    val repayDebt = selectedDebtForRepayment
    if (repayDebt != null) {
        val bankAccountsState by viewModel.bankAccountsUiState.collectAsStateWithLifecycle()
        RecordRepaymentModalBottomSheet(
            debt = repayDebt,
            bankAccounts = bankAccountsState.bankAccounts,
            onDismiss = { selectedDebtForRepayment = null },
            onConfirm = { amount, bankAccountId, notes ->
                viewModel.recordRepayment(
                    debtId = repayDebt.id,
                    accountId = repayDebt.accountId,
                    debtType = repayDebt.debtType,
                    repaymentAmount = amount,
                    bankAccountId = bankAccountId,
                    notes = notes
                )
                selectedDebtForRepayment = null
            }
        )
    }

    // Modal Bottom Sheet: Repayment Audit Trail
    val historyDebt = selectedDebtForHistory
    if (historyDebt != null) {
        val historyList by viewModel.observeRepaymentHistory(historyDebt.accountId)
            .collectAsStateWithLifecycle(initialValue = emptyList())

        DebtHistoryModalBottomSheet(
            debt = historyDebt,
            history = historyList,
            onDismiss = { selectedDebtForHistory = null }
        )
    }
}

@Composable
private fun DebtCard(
    debt: DebtLoanSummaryTuple,
    onRepayClick: () -> Unit,
    onCardClick: () -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val isLent = debt.debtType == DebtType.LENT_TO_OTHER
    val isSettled = debt.status == DebtStatus.SETTLED || debt.currentBalance <= 0.001

    val repaid = (debt.principalAmount - debt.currentBalance).coerceAtLeast(0.0)
    val progress = if (debt.principalAmount > 0.0) (repaid / debt.principalAmount).toFloat().coerceIn(0f, 1f) else 1f

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCardClick() }
            .border(
                1.dp,
                MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                RoundedCornerShape(16.dp)
            )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = debt.counterpartyName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (isSettled) "Settled" else "Principal: ${formatter.format(debt.principalAmount)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatter.format(debt.currentBalance),
                        style = MaterialTheme.financialTypography.medium,
                        color = if (isSettled) MaterialTheme.colorScheme.onSurfaceVariant else if (isLent) finColors.income else finColors.rose
                    )
                    if (!isSettled) {
                        Text(
                            text = "Remaining",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Progress bar
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = if (isSettled) finColors.income else if (isLent) finColors.income else finColors.rose,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Due Date & Repayment Action
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Due date badge
                val dueDateText = formatDueDate(debt.dueDate)
                val isOverdue = debt.dueDate != null && System.currentTimeMillis() > debt.dueDate && !isSettled

                Surface(
                    color = if (isSettled) MaterialTheme.colorScheme.surfaceVariant else if (isOverdue) finColors.rose.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = dueDateText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isSettled) MaterialTheme.colorScheme.onSurfaceVariant else if (isOverdue) finColors.rose else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                if (!isSettled) {
                    Button(
                        onClick = onRepayClick,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = finColors.walletBlue),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.height(28.dp)
                    ) {
                        Text(
                            text = if (isLent) "Receive Repay" else "Make Repay",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateDebtModalBottomSheet(
    bankAccounts: List<AccountEntity>,
    onDismiss: () -> Unit,
    onConfirm: (name: String, type: DebtType, amount: Double, bankAccountId: Long, dueDate: Long?, notes: String) -> Unit
) {
    var debtType by remember { mutableStateOf(DebtType.LENT_TO_OTHER) }
    var nameError by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var selectedBankId by remember { mutableStateOf(bankAccounts.firstOrNull()?.id ?: 0L) }
    var dueDaysOffset by remember { mutableStateOf<Int?>(30) }
    var notes by remember { mutableStateOf("") }
    val finColors = MaterialTheme.financialColors

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Text(
                text = "New Personal Loan / Debt",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(12.dp))

            // Direction Toggle: Lent vs Borrowed
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { debtType = DebtType.LENT_TO_OTHER },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (debtType == DebtType.LENT_TO_OTHER) finColors.income else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (debtType == DebtType.LENT_TO_OTHER) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                ) {
                    Text("I Lent Money", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }

                Button(
                    onClick = { debtType = DebtType.BORROWED_FROM_OTHER },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (debtType == DebtType.BORROWED_FROM_OTHER) finColors.rose else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (debtType == DebtType.BORROWED_FROM_OTHER) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                ) {
                    Text("I Borrowed Money", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = name,
                onValueChange = { name = it; nameError = null },
                label = { Text("Person / Counterparty Name") },
                singleLine = true,
                isError = nameError != null,
                supportingText = nameError?.let {
                    {
                        Text(
                            it,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it },
                label = { Text("Principal Amount (₹)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Source/Settlement Account Selector
            Text(
                text = if (debtType == DebtType.LENT_TO_OTHER) "Paid From (Bank/Cash):" else "Deposited To (Bank/Cash):",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                bankAccounts.take(3).forEach { acc ->
                    val isSelected = selectedBankId == acc.id
                    Button(
                        onClick = { selectedBankId = acc.id },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isSelected) finColors.walletBlue else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text(acc.name, fontSize = 11.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Due Date Offset Chips
            Text(
                text = "Due Date:",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(7 to "7 Days", 15 to "15 Days", 30 to "30 Days", 90 to "90 Days", null to "None").forEach { (days, label) ->
                    val isSelected = dueDaysOffset == days
                    Button(
                        onClick = { dueDaysOffset = days },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isSelected) finColors.income else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                        modifier = Modifier.height(28.dp)
                    ) {
                        Text(label, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    val amount = amountText.toDoubleOrNull() ?: return@Button
                    if (name.isBlank()) {
                        nameError = "Name cannot be blank"
                        return@Button
                    }
                    if (amount <= 0.0 || selectedBankId == 0L) return@Button
                    val dueDate = dueDaysOffset?.let { System.currentTimeMillis() + TimeUnit.DAYS.toMillis(it.toLong()) }
                    onConfirm(name, debtType, amount, selectedBankId, dueDate, notes)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (debtType == DebtType.LENT_TO_OTHER) finColors.income else finColors.rose
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
            ) {
                Text("Save & Post to Ledger", fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecordRepaymentModalBottomSheet(
    debt: DebtLoanSummaryTuple,
    bankAccounts: List<AccountEntity>,
    onDismiss: () -> Unit,
    onConfirm: (amount: Double, bankAccountId: Long, notes: String) -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val isLent = debt.debtType == DebtType.LENT_TO_OTHER

    var amountText by remember { mutableStateOf(debt.currentBalance.toString()) }
    var selectedBankId by remember { mutableStateOf(bankAccounts.firstOrNull()?.id ?: 0L) }
    var notes by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Text(
                text = if (isLent) "Receive Repayment" else "Make Repayment",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${debt.counterpartyName} • Remaining: ${formatter.format(debt.currentBalance)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it },
                label = { Text("Repayment Amount (₹)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = if (isLent) "Deposit Into Account:" else "Pay From Account:",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                bankAccounts.take(3).forEach { acc ->
                    val isSelected = selectedBankId == acc.id
                    Button(
                        onClick = { selectedBankId = acc.id },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isSelected) finColors.walletBlue else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text(acc.name, fontSize = 11.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    val amount = amountText.toDoubleOrNull() ?: return@Button
                    if (amount <= 0.0 || selectedBankId == 0L) return@Button
                    onConfirm(amount, selectedBankId, notes)
                },
                colors = ButtonDefaults.buttonColors(containerColor = finColors.income),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
            ) {
                Text("Confirm Repayment", fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DebtHistoryModalBottomSheet(
    debt: DebtLoanSummaryTuple,
    history: List<JournalWithLegs>,
    onDismiss: () -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Text(
                text = "Transaction History",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "${debt.counterpartyName} • Balance: ${formatter.format(debt.currentBalance)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))

            if (history.isEmpty()) {
                Text(
                    text = "No recorded transactions for this account.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(history, key = { it.journal.id }) { item ->
                        val relevantLeg = item.legs.firstOrNull { it.accountId == debt.accountId }
                        val amount = relevantLeg?.amount ?: 0.0
                        val isDebit = relevantLeg?.entryType == EntryType.DEBIT

                        Card(
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = item.journal.description,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = DateUtils.formatDisplayDate(item.journal.timestamp),
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Text(
                                    text = (if (isDebit) "+" else "-") + formatter.format(amount),
                                    style = MaterialTheme.financialTypography.small,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isDebit) finColors.income else finColors.rose
                                )
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(24.dp)) }
                }
            }
        }
    }
}

private fun formatDueDate(timestamp: Long?): String {
    if (timestamp == null || timestamp == 0L) return "No Due Date"
    val now = System.currentTimeMillis()
    val diffDays = ((timestamp - now) / (1000 * 60 * 60 * 24)).toInt()

    return when {
        diffDays < 0 -> "Overdue by ${-diffDays}d"
        diffDays == 0 -> "Due Today"
        diffDays == 1 -> "Due Tomorrow"
        diffDays <= 7 -> "Due in ${diffDays}d"
        else -> "Due ${DateUtils.formatDate(timestamp, "dd MMM yyyy")}"
    }
}
