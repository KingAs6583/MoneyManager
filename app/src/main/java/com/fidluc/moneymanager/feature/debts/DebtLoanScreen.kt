package com.fidluc.moneymanager.feature.debts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.components.ObligationAlertData
import com.fidluc.moneymanager.core.ui.components.UpcomingObligationsBanner
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.data.database.model.DebtArchiveFilter
import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.feature.debts.components.BankLoansTabContent
import com.fidluc.moneymanager.feature.debts.components.BorrowedTabContent
import com.fidluc.moneymanager.feature.debts.components.DebtHistoryModalBottomSheet
import com.fidluc.moneymanager.feature.debts.components.DebtLoanKpiCard
import com.fidluc.moneymanager.feature.debts.components.LentTabContent
import com.fidluc.moneymanager.feature.debts.components.RecordRepaymentModalBottomSheet
import com.fidluc.moneymanager.feature.debts.components.SmartEmiRepaymentSheet
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.launch

/**
 * Personal Lending & Borrowing hub managing IOUs, friend loans, and counterparty debt obligations
 * with native double-entry ledger settlement (Zero popups, zero emojis).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtLoanScreen(
    viewModel: DebtLoanViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToCreateDebtLoan: (initialType: String) -> Unit = {},
    onNavigateToEditDebtLoan: (debtLoanId: Long) -> Unit = {},
    onNavigateToDebtDetail: (debtId: Long) -> Unit = {},
    onNavigateToLoanDetail: (debtId: Long) -> Unit = onNavigateToDebtDetail,
    autoOpenCreate: Boolean = false
) {
    val kpiState by viewModel.kpiUiState.collectAsStateWithLifecycle()
    val bankLoanKpiState by viewModel.bankLoanKpiUiState.collectAsStateWithLifecycle()
    val bankLoansTabState by viewModel.bankLoansTabUiState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val archiveFilter by viewModel.archiveFilter.collectAsStateWithLifecycle()
    val userMessage by viewModel.userMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val finColors = MaterialTheme.financialColors

    val tabs = listOf("Lent", "Borrowed", "Bank Loans")
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    val coroutineScope = rememberCoroutineScope()

    var isSearchVisible by remember { mutableStateOf(false) }
    var selectedDebtForRepayment by remember { mutableStateOf<DebtLoanSummaryTuple?>(null) }
    var selectedDebtForHistory by remember { mutableStateOf<DebtLoanSummaryTuple?>(null) }

    LaunchedEffect(userMessage) {
        userMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    LaunchedEffect(autoOpenCreate) {
        if (autoOpenCreate) {
            val targetType = when (pagerState.currentPage) {
                0 -> "LENT_TO_OTHER"
                1 -> "BORROWED_FROM_OTHER"
                else -> "FORMAL_LOAN"
            }
            onNavigateToCreateDebtLoan(targetType)
        }
    }

    AppScreenContainer(
        topBar = {
            DrilldownTopBar(
                title = "Debts & Loans",
                subtitle = "Personal IOUs & Institutional Loans",
                onNavigateBack = onNavigateBack,
                showPrivacyToggle = true,
                actions = {
                    IconButton(onClick = {
                        isSearchVisible = !isSearchVisible
                        if (!isSearchVisible) viewModel.clearSearch()
                    }) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search",
                            tint = if (isSearchVisible || searchQuery.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        },
        snackbarHostState = snackbarHostState,
        floatingActionButton = {
            val currentTab = pagerState.currentPage
            val targetType = when (currentTab) {
                0 -> "LENT_TO_OTHER"
                1 -> "BORROWED_FROM_OTHER"
                else -> "FORMAL_LOAN"
            }
            val fabColor = when (currentTab) {
                0 -> finColors.income
                1 -> finColors.rose
                else -> MaterialTheme.colorScheme.primary
            }
            FloatingActionButton(
                onClick = { onNavigateToCreateDebtLoan(targetType) },
                containerColor = fabColor,
                contentColor = Color.White,
                shape = CircleShape
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = when (currentTab) {
                        0 -> "Record Loan Given"
                        1 -> "Record Debt Borrowed"
                        else -> "Add Bank Loan"
                    }
                )
            }
        },
        isStandalone = true,
        modifier = modifier.fillMaxSize()
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // Collapsible Debounced Search Bar
            AnimatedVisibility(visible = isSearchVisible) {
                MoneyManagerTextField(
                    value = searchQuery,
                    onValueChange = { viewModel.onSearchQueryChange(it) },
                    label = "",
                    placeholder = "Search debts, counterparties, notes...",
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { viewModel.clearSearch() }) {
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

            // KPI Summary Card
            DebtLoanKpiCard(
                isBankLoansTab = pagerState.currentPage == 2,
                kpiState = kpiState,
                bankLoanKpiState = bankLoanKpiState,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )

            // Upcoming & Overdue Obligations Action Banner
            if (archiveFilter == DebtArchiveFilter.ACTIVE) {
                if (pagerState.currentPage != 2 && kpiState.urgentDebts.isNotEmpty()) {
                    val urgentAlerts = remember(kpiState.urgentDebts) {
                        val now = System.currentTimeMillis()
                        kpiState.urgentDebts.map { d ->
                            val diff = (d.dueDate ?: now) - now
                            val isOverdue = diff < 0
                            val days =
                                java.util.concurrent.TimeUnit.MILLISECONDS.toDays(
                                    kotlin.math.abs(
                                        diff
                                    )
                                )
                                    .coerceAtLeast(if (isOverdue) 1 else 0)
                            val badge =
                                if (isOverdue) "Overdue by ${days}d" else if (days == 0L) "Due Today" else "Due in ${days}d"
                            ObligationAlertData(
                                id = "urgent_${d.id}",
                                title = d.counterpartyName,
                                subtitle = if (d.debtType == DebtType.LENT_TO_OTHER) "Lent" else "Borrowed",
                                amount = d.currentBalance,
                                isOverdue = isOverdue,
                                badgeText = badge
                            )
                        }
                    }
                    UpcomingObligationsBanner(
                        items = urgentAlerts,
                        onItemClick = { id ->
                            val debtId = id.removePrefix("urgent_").toLongOrNull()
                            val target = kpiState.urgentDebts.firstOrNull { it.id == debtId }
                            if (target != null) {
                                selectedDebtForRepayment = target
                            }
                        },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                } else if (pagerState.currentPage == 2 && bankLoansTabState.bankLoans.isNotEmpty()) {
                    val upcomingLoanAlerts = remember(bankLoansTabState.bankLoans) {
                        bankLoansTabState.bankLoans.mapNotNull { loan ->
                            val dueDay = loan.paymentDueDay ?: return@mapNotNull null
                            if (dueDay <= 0) return@mapNotNull null
                            val daysUntil = DateUtils.daysUntilDayOfMonth(dueDay)
                            if (daysUntil !in 0..7) return@mapNotNull null
                            val badge = when (daysUntil) {
                                0 -> "EMI Due Today"
                                1 -> "EMI Due Tomorrow"
                                else -> "EMI Due in ${daysUntil}d"
                            }
                            ObligationAlertData(
                                id = "loan_due_${loan.id}",
                                title = loan.counterpartyName,
                                subtitle = "Bank Loan EMI",
                                amount = loan.emiAmount ?: loan.currentBalance,
                                isOverdue = daysUntil == 0,
                                badgeText = badge
                            )
                        }
                    }
                    if (upcomingLoanAlerts.isNotEmpty()) {
                        UpcomingObligationsBanner(
                            items = upcomingLoanAlerts,
                            onItemClick = { id ->
                                val debtId = id.removePrefix("loan_due_").toLongOrNull()
                                val target =
                                    bankLoansTabState.bankLoans.firstOrNull { it.id == debtId }
                                if (target != null) {
                                    selectedDebtForRepayment = target
                                }
                            },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Tab Selector: Lent vs Borrowed vs Bank Loans
            SecondaryTabRow(
                selectedTabIndex = pagerState.currentPage,
                containerColor = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.primary,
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
                                color = if (pagerState.currentPage == index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )
                }
            }

            // Active vs Settled Archive Filter
            val currentActiveCount = when (pagerState.currentPage) {
                0 -> kpiState.activeLentCount
                1 -> kpiState.activeBorrowedCount
                else -> bankLoanKpiState.activeLoansCount
            }
            val currentSettledCount = when (pagerState.currentPage) {
                0 -> kpiState.settledLentCount
                1 -> kpiState.settledBorrowedCount
                else -> bankLoanKpiState.settledLoansCount
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = archiveFilter == DebtArchiveFilter.ACTIVE,
                    onClick = { viewModel.setArchiveFilter(DebtArchiveFilter.ACTIVE) },
                    label = {
                        Text(
                            "Active ($currentActiveCount)",
                            fontSize = 11.sp,
                            fontWeight = if (archiveFilter == DebtArchiveFilter.ACTIVE) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = finColors.walletBlue.copy(alpha = 0.15f),
                        selectedLabelColor = finColors.walletBlue
                    )
                )

                FilterChip(
                    selected = archiveFilter == DebtArchiveFilter.SETTLED,
                    onClick = { viewModel.setArchiveFilter(DebtArchiveFilter.SETTLED) },
                    label = {
                        Text(
                            "Settled ($currentSettledCount)",
                            fontSize = 11.sp,
                            fontWeight = if (archiveFilter == DebtArchiveFilter.SETTLED) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Pager content
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 0,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                when (page) {
                    0 -> {
                        val lentState by viewModel.lentTabUiState.collectAsStateWithLifecycle()
                        LentTabContent(
                            state = lentState,
                            onRepayClick = { selectedDebtForRepayment = it },
                            onCardClick = onNavigateToDebtDetail,
                            onEditClick = onNavigateToEditDebtLoan
                        )
                    }

                    1 -> {
                        val borrowedState by viewModel.borrowedTabUiState.collectAsStateWithLifecycle()
                        BorrowedTabContent(
                            state = borrowedState,
                            onRepayClick = { selectedDebtForRepayment = it },
                            onCardClick = onNavigateToDebtDetail,
                            onEditClick = onNavigateToEditDebtLoan
                        )
                    }

                    else -> {
                        BankLoansTabContent(
                            state = bankLoansTabState,
                            onPayEmiClick = { selectedDebtForRepayment = it },
                            onCardClick = onNavigateToLoanDetail,
                            onEditClick = onNavigateToEditDebtLoan
                        )
                    }
                }
            }
        }
    }

    // Modal Bottom Sheet: Record Repayment or Smart EMI Repayment
    val repayDebt = selectedDebtForRepayment
    if (repayDebt != null) {
        val bankAccountsState by viewModel.bankAccountsUiState.collectAsStateWithLifecycle()
        if (repayDebt.debtType == DebtType.FORMAL_LOAN) {
            val expenseCatsState by viewModel.expenseCategoriesUiState.collectAsStateWithLifecycle()
            SmartEmiRepaymentSheet(
                debt = repayDebt,
                bankAccounts = bankAccountsState.bankAccounts,
                expenseCategories = expenseCatsState.expenseCategories,
                onDismiss = { selectedDebtForRepayment = null },
                onConfirm = { principal, interest, interestExpenseAccountId, bankAccountId, notes ->
                    viewModel.recordLoanEmiRepayment(
                        debtId = repayDebt.id,
                        loanAccountId = repayDebt.accountId,
                        principalAmount = principal,
                        interestAmount = interest,
                        interestExpenseAccountId = interestExpenseAccountId,
                        bankAccountId = bankAccountId,
                        notes = notes
                    )
                    selectedDebtForRepayment = null
                }
            )
        } else {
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
