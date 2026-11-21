package com.fidluc.moneymanager.feature.debts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AccountAvatar
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.FinanceCard
import com.fidluc.moneymanager.core.ui.components.MoneyManagerModalBottomSheet
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.components.ObligationAlertData
import com.fidluc.moneymanager.core.ui.components.UpcomingObligationsBanner
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.emptyStateCentered
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.DebtArchiveFilter
import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography
import kotlinx.coroutines.launch
import java.util.Locale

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
    autoOpenCreate: Boolean = false
) {
    val kpiState by viewModel.kpiUiState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val archiveFilter by viewModel.archiveFilter.collectAsStateWithLifecycle()
    val userMessage by viewModel.userMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    val tabs = listOf("Lent", "Borrowed")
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
            val targetType =
                if (pagerState.currentPage == 0) "LENT_TO_OTHER" else "BORROWED_FROM_OTHER"
            onNavigateToCreateDebtLoan(targetType)
        }
    }

    AppScreenContainer(
        topBar = {
            DrilldownTopBar(
                title = "Personal Lending & Debts",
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
            val isLent = pagerState.currentPage == 0
            val targetType = if (isLent) "LENT_TO_OTHER" else "BORROWED_FROM_OTHER"
            FloatingActionButton(
                onClick = { onNavigateToCreateDebtLoan(targetType) },
                containerColor = if (isLent) finColors.income else finColors.rose,
                contentColor = Color.White,
                shape = CircleShape
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = if (isLent) "Record Loan Given" else "Record Debt Borrowed"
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

            // Upcoming & Overdue Obligations Action Banner
            if (kpiState.urgentDebts.isNotEmpty() && archiveFilter == DebtArchiveFilter.ACTIVE) {
                val urgentAlerts = remember(kpiState.urgentDebts) {
                    val now = System.currentTimeMillis()
                    kpiState.urgentDebts.map { d ->
                        val diff = (d.dueDate ?: now) - now
                        val isOverdue = diff < 0
                        val days =
                            java.util.concurrent.TimeUnit.MILLISECONDS.toDays(kotlin.math.abs(diff))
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
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Tab Selector: Lent vs Borrowed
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
            val currentActiveCount =
                if (pagerState.currentPage == 0) kpiState.activeLentCount else kpiState.activeBorrowedCount
            val currentSettledCount =
                if (pagerState.currentPage == 0) kpiState.settledLentCount else kpiState.settledBorrowedCount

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
                modifier = Modifier.fillMaxSize()
            ) { page ->
                when (page) {
                    0 -> {
                        val lentState by viewModel.lentTabUiState.collectAsStateWithLifecycle()
                        if (lentState.lentDebts.isEmpty()) {
                            Box(
                                modifier = Modifier.emptyStateCentered(
                                    hasTopHeader = true,
                                    hasFab = true
                                )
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
                                contentPadding = screenListContentPadding(hasFab = true),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = lentState.lentDebts,
                                    key = { it.id },
                                    contentType = { "debt_card" }
                                ) { debt ->
                                    DebtCard(
                                        debt = debt,
                                        onRepayClick = { selectedDebtForRepayment = debt },
                                        onCardClick = { selectedDebtForHistory = debt },
                                        onEditClick = { onNavigateToEditDebtLoan(debt.id) }
                                    )
                                }
                            }
                        }
                    }

                    else -> {
                        val borrowedState by viewModel.borrowedTabUiState.collectAsStateWithLifecycle()
                        if (borrowedState.borrowedDebts.isEmpty()) {
                            Box(
                                modifier = Modifier.emptyStateCentered(
                                    hasTopHeader = true,
                                    hasFab = true
                                )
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
                                contentPadding = screenListContentPadding(hasFab = true),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = borrowedState.borrowedDebts,
                                    key = { it.id },
                                    contentType = { "debt_card" }
                                ) { debt ->
                                    DebtCard(
                                        debt = debt,
                                        onRepayClick = { selectedDebtForRepayment = debt },
                                        onCardClick = { selectedDebtForHistory = debt },
                                        onEditClick = { onNavigateToEditDebtLoan(debt.id) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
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
    onCardClick: () -> Unit,
    onEditClick: () -> Unit = {}
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val isLent = debt.debtType == DebtType.LENT_TO_OTHER
    val isSettled = debt.status == DebtStatus.SETTLED || debt.currentBalance <= 0.001

    val repaid = (debt.principalAmount - debt.currentBalance).coerceAtLeast(0.0)
    val progress = if (debt.principalAmount > 0.0) (repaid / debt.principalAmount).toFloat().coerceIn(0f, 1f) else 1f

    val dueDateText = formatDueDate(debt.dueDate)
    val isOverdue = debt.dueDate != null && System.currentTimeMillis() > debt.dueDate && !isSettled

    FinanceCard(
        onClick = onCardClick,
        contentPadding = 14.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            // Row 1: AccountAvatar + Name + Badges on Left | Remaining Balance on Right
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    AccountAvatar(
                        name = debt.counterpartyName,
                        size = 38.dp
                    )

                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            text = debt.counterpartyName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )

                        Spacer(modifier = Modifier.height(2.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = if (isSettled) MaterialTheme.colorScheme.surfaceVariant else if (isLent) finColors.income.copy(
                                    alpha = 0.12f
                                ) else finColors.rose.copy(alpha = 0.12f)
                            ) {
                                Text(
                                    text = if (isSettled) "Settled" else if (isLent) "Lent" else "Borrowed",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSettled) MaterialTheme.colorScheme.onSurfaceVariant else if (isLent) finColors.income else finColors.rose,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }

                            if (!isSettled && debt.dueDate != null) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = if (isOverdue) finColors.rose.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = dueDateText,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isOverdue) finColors.rose else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(
                                            horizontal = 5.dp,
                                            vertical = 2.dp
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatter.format(debt.currentBalance),
                        style = MaterialTheme.financialTypography.medium,
                        color = if (isSettled) MaterialTheme.colorScheme.onSurfaceVariant else if (isLent) finColors.income else finColors.rose
                    )
                    Text(
                        text = if (isSettled) "Paid in Full" else "Remaining",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Progress bar
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = if (isSettled) finColors.income else if (isLent) finColors.income else finColors.rose,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Repaid: ${formatter.format(repaid)}",
                    style = MaterialTheme.financialTypography.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Principal: ${formatter.format(debt.principalAmount)}",
                    style = MaterialTheme.financialTypography.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Quick Actions Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TextButton(
                        onClick = onCardClick,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text(
                            text = "History ›",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }

                    IconButton(
                        onClick = onEditClick,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit Loan",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }

                if (!isSettled) {
                    Button(
                        onClick = onRepayClick,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isLent) finColors.income else finColors.rose
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 32.dp)
                    ) {
                        Text(
                            text = if (isLent) "Receive Payment" else "Make Payment",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = finColors.income.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = "Paid in Full",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = finColors.income,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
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
    var selectedBankId by remember { mutableLongStateOf(bankAccounts.firstOrNull()?.id ?: 0L) }
    var notes by remember { mutableStateOf("") }

    MoneyManagerModalBottomSheet(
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
                label = { Text("Repayment Amount (${formatter.currencySymbol})") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(6.dp))

            // Quick Settlement Percentage Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    0.25 to "25%",
                    0.50 to "50%",
                    0.75 to "75%",
                    1.00 to "Full Balance"
                ).forEach { (fraction, label) ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.clickable {
                            val calc = (debt.currentBalance * fraction)
                            amountText = String.format(Locale.US, "%.2f", calc)
                        }
                    ) {
                        Text(
                            text = label,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = if (isLent) "Deposit Into Account:" else "Pay From Account:",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                bankAccounts.forEach { acc ->
                    val isSelected = selectedBankId == acc.id
                    Button(
                        onClick = { selectedBankId = acc.id },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isSelected) finColors.walletBlue else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text(
                            acc.name,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                        )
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
                    val cappedAmount = if (debt.currentBalance > 0.001) minOf(
                        amount,
                        debt.currentBalance
                    ) else amount
                    onConfirm(cappedAmount, selectedBankId, notes)
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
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

    MoneyManagerModalBottomSheet(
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
                    items(
                        items = history,
                        key = { it.journal.id },
                        contentType = { "debt_history_card" }
                    ) { item ->
                        val relevantLeg = item.legs.firstOrNull { it.accountId == debt.accountId }
                        val amount = relevantLeg?.amount ?: 0.0
                        val isDebit = relevantLeg?.entryType == EntryType.DEBIT
                        val isLent = debt.debtType == DebtType.LENT_TO_OTHER
                        val isPositive = if (isLent) !isDebit else isDebit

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
                                    text = (if (isPositive) "+" else "-") + formatter.format(amount),
                                    style = MaterialTheme.financialTypography.small,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isPositive) finColors.income else finColors.rose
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
