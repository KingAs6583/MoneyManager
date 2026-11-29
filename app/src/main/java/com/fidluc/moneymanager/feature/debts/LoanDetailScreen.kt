package com.fidluc.moneymanager.feature.debts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.FinanceCard
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenu
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenuItem
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.feature.debts.components.SmartEmiRepaymentSheet
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography
import kotlinx.coroutines.launch
import kotlin.math.ceil

/**
 * Institutional Bank Loan drilldown screen.
 * Mirrors [BrokerDetailScreen] / [AccountDetailScreen] with a compact hero card
 * and 2-tab HorizontalPager (Repayments | Loan & Collateral).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoanDetailScreen(
    viewModel: LoanDetailViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToTransactionDetail: (journalId: Long) -> Unit,
    onNavigateToEditLoan: (debtId: Long) -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToAssetDetail: (assetId: Long) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val userMessage by viewModel.userMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val coroutineScope = rememberCoroutineScope()

    var showRepaymentSheet by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }

    LaunchedEffect(userMessage) {
        userMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearUserMessage()
        }
    }

    val summary = uiState.summary
    val linkedAsset = uiState.linkedAsset
    val isSettled =
        summary != null && (summary.status == DebtStatus.SETTLED || summary.currentBalance <= 0.001)

    val tabs = listOf(
        "Repayments (${uiState.repaymentHistory.size})",
        "Loan & Collateral"
    )
    val pagerState = rememberPagerState(pageCount = { tabs.size })

    AppScreenContainer(
        topBar = {
            val subtitleText = when {
                summary == null -> null
                isSettled -> "Formal Loan • Settled"
                summary.interestRate > 0.0 -> "Formal Loan • ${summary.interestRate}% p.a."
                else -> "Formal Bank Loan"
            }
            DrilldownTopBar(
                title = summary?.counterpartyName ?: "Bank Loan Details",
                subtitle = subtitleText,
                onNavigateBack = onNavigateBack,
                showPrivacyToggle = true,
                actions = {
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
                                    text = "Edit Loan",
                                    icon = Icons.Default.Edit,
                                    onClick = {
                                        showOverflowMenu = false
                                        onNavigateToEditLoan(summary.id)
                                    }
                                )
                                if (linkedAsset != null) {
                                    TopBarOverflowMenuItem(
                                        text = "View Collateral Asset",
                                        icon = Icons.Default.Add,
                                        onClick = {
                                            showOverflowMenu = false
                                            onNavigateToAssetDetail(linkedAsset.id)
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
    ) { paddingValues ->
        if (uiState.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else if (summary == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Loan record not found.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                LoanHeroCard(
                    summary = summary,
                    uiState = uiState,
                    isSettled = isSettled,
                    onPayEmiClick = { showRepaymentSheet = true }
                )

                SecondaryTabRow(
                    selectedTabIndex = pagerState.currentPage,
                    containerColor = Color.Transparent,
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
                                    maxLines = 1,
                                    color = if (pagerState.currentPage == index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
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
                        0 -> LoanRepaymentsTab(
                            repaymentHistory = uiState.repaymentHistory,
                            loanAccountId = summary.accountId,
                            expenseAccountIds = uiState.expenseAccountIds,
                            onNavigateToTransactionDetail = onNavigateToTransactionDetail
                        )

                        1 -> LoanDetailsAndCollateralTab(
                            summary = summary,
                            uiState = uiState,
                            linkedAsset = linkedAsset,
                            onNavigateToAssetDetail = onNavigateToAssetDetail
                        )
                    }
                }
            }
        }
    }

    if (showRepaymentSheet && summary != null) {
        SmartEmiRepaymentSheet(
            debt = summary,
            bankAccounts = uiState.bankAccounts,
            expenseCategories = uiState.expenseCategories,
            onDismiss = { showRepaymentSheet = false },
            onConfirm = { principal, interest, interestExpenseAccountId, bankAccountId, notes ->
                viewModel.recordLoanEmiRepayment(
                    principalAmount = principal,
                    interestAmount = interest,
                    interestExpenseAccountId = interestExpenseAccountId,
                    bankAccountId = bankAccountId,
                    notes = notes
                )
                showRepaymentSheet = false
            }
        )
    }
}

@Composable
private fun LoanHeroCard(
    summary: DebtLoanSummaryTuple,
    uiState: LoanDetailUiState,
    isSettled: Boolean,
    onPayEmiClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "REMAINING LIABILITY",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = formatter.formatExact(summary.currentBalance),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isSettled) finColors.income else finColors.expense
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isSettled) finColors.income.copy(alpha = 0.12f) else finColors.expense.copy(
                        alpha = 0.12f
                    )
                ) {
                    Text(
                        text = if (isSettled) "Settled" else "Active",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isSettled) finColors.income else finColors.expense,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LinearProgressIndicator(
                    progress = { uiState.amortizationProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = if (isSettled) finColors.income else MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Principal: ${formatter.formatOverview(summary.principalAmount)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Amortized ${(uiState.amortizationProgress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isSettled) finColors.income else MaterialTheme.colorScheme.primary
                    )
                }
            }

            // 3-column metrics strip matching BrokerDetailScreen
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LoanMetricTile(
                    label = "Monthly EMI",
                    value = if ((summary.emiAmount
                            ?: 0.0) > 0.0
                    ) formatter.formatOverview(summary.emiAmount ?: 0.0) else "—",
                    valueColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                LoanMetricTile(
                    label = "Repaid",
                    value = formatter.formatOverview(uiState.totalPrincipalRepaid),
                    valueColor = finColors.income,
                    modifier = Modifier.weight(1f)
                )
                LoanMetricTile(
                    label = "Interest",
                    value = formatter.formatOverview(uiState.totalInterestPaid),
                    valueColor = finColors.expense,
                    modifier = Modifier.weight(1f)
                )
            }

            // Scrollable metadata chips
            val hasChips = summary.interestRate > 0.0 ||
                    (summary.tenureMonths ?: 0) > 0 ||
                    summary.paymentDueDay != null
            if (hasChips) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (summary.interestRate > 0.0) {
                        LoanMetaChip("${summary.interestRate}% p.a.")
                    }
                    if ((summary.tenureMonths ?: 0) > 0) {
                        LoanMetaChip("${summary.tenureMonths} Months")
                    }
                    if (summary.paymentDueDay != null) {
                        LoanMetaChip("Due Day ${summary.paymentDueDay}")
                        if (!isSettled && summary.paymentDueDay > 0) {
                            val daysUntilDue = DateUtils.daysUntilDayOfMonth(summary.paymentDueDay)
                            if (daysUntilDue in 0..7) {
                                val emiDueLabel = when (daysUntilDue) {
                                    0 -> "EMI Due Today"
                                    1 -> "EMI Due Tomorrow"
                                    else -> "EMI Due in ${daysUntilDue}d"
                                }
                                LoanMetaChip(emiDueLabel)
                            }
                        }
                    }
                }
            }

            if (!isSettled) {
                Button(
                    onClick = onPayEmiClick,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Record EMI / Principal",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun LoanMetricTile(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LoanMetaChip(text: String) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun LoanRepaymentsTab(
    repaymentHistory: List<JournalWithLegs>,
    loanAccountId: Long,
    expenseAccountIds: Set<Long>,
    onNavigateToTransactionDetail: (journalId: Long) -> Unit
) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        if (repaymentHistory.isEmpty()) {
            item {
                FinanceCard(contentPadding = 16.dp, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No EMI or principal repayments recorded yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(
                items = repaymentHistory,
                key = { it.journal.id },
                contentType = { "loan_repayment_item" }
            ) { journalWithLegs ->
                LoanRepaymentItemCard(
                    journalWithLegs = journalWithLegs,
                    loanAccountId = loanAccountId,
                    expenseAccountIds = expenseAccountIds,
                    onClick = { onNavigateToTransactionDetail(journalWithLegs.journal.id) }
                )
            }
        }
    }
}

@Composable
private fun LoanDetailsAndCollateralTab(
    summary: DebtLoanSummaryTuple,
    uiState: LoanDetailUiState,
    linkedAsset: AssetHoldingEntity?,
    onNavigateToAssetDetail: (assetId: Long) -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val estEmisLeft = remember(summary.currentBalance, summary.emiAmount) {
        val emi = summary.emiAmount ?: 0.0
        if (emi > 0.0 && summary.currentBalance > 0.0) ceil(summary.currentBalance / emi).toInt() else 0
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = screenListContentPadding(hasFab = false).let {
            PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 24.dp)
        },
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            FinanceCard(contentPadding = 16.dp, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "SERVICING & PAYOFF SUMMARY",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 1.sp
                    )
                    DetailSummaryRow(
                        "Principal Repaid",
                        formatter.formatExact(uiState.totalPrincipalRepaid),
                        finColors.income
                    )
                    DetailSummaryRow(
                        "Interest Paid (Cost)",
                        formatter.formatExact(uiState.totalInterestPaid),
                        finColors.expense
                    )
                    DetailSummaryRow(
                        "Total Cash Serviced",
                        formatter.formatExact(uiState.totalPrincipalRepaid + uiState.totalInterestPaid),
                        MaterialTheme.colorScheme.onSurface
                    )
                    if (estEmisLeft > 0) {
                        DetailSummaryRow(
                            "Est. Remaining EMIs",
                            "~$estEmisLeft months",
                            MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        if (linkedAsset != null) {
            item {
                FinanceCard(contentPadding = 16.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "COLLATERAL & OWNER EQUITY",
                                style = MaterialTheme.typography.labelSmall,
                                color = finColors.walletBlue,
                                letterSpacing = 1.sp,
                                fontWeight = FontWeight.Bold
                            )
                            TextButton(
                                onClick = { onNavigateToAssetDetail(linkedAsset.id) },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                modifier = Modifier.height(26.dp)
                            ) {
                                Text(
                                    text = "Asset Details ›",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = finColors.walletBlue
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = linkedAsset.assetName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Category: ${linkedAsset.category.name}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = formatter.formatOverview(linkedAsset.purchaseCost),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        )

                        DetailSummaryRow(
                            label = "Owner Net Equity",
                            value = (if (uiState.ownerNetEquity >= 0) "+" else "") + formatter.formatExact(
                                uiState.ownerNetEquity
                            ),
                            valueColor = if (uiState.ownerNetEquity >= 0) finColors.income else finColors.expense
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailSummaryRow(
    label: String,
    value: String,
    valueColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.financialTypography.small,
            fontWeight = FontWeight.Bold,
            color = valueColor
        )
    }
}

private data class LoanLegSummary(
    val principal: Double,
    val interest: Double,
    val isDisbursal: Boolean,
    val creditAmount: Double,
    val outflow: Double
)

@Composable
private fun LoanRepaymentItemCard(
    journalWithLegs: JournalWithLegs,
    loanAccountId: Long,
    expenseAccountIds: Set<Long>,
    onClick: () -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    val legSummary = remember(
        journalWithLegs.legs,
        loanAccountId,
        expenseAccountIds
    ) {
        var principal = 0.0
        var interest = 0.0
        var disbursal = false
        var creditAmt = 0.0
        var outflow = 0.0
        for (leg in journalWithLegs.legs) {
            when (leg.entryType) {
                EntryType.DEBIT -> {
                    if (leg.accountId == loanAccountId && principal == 0.0) {
                        principal = leg.amount
                    } else if (leg.accountId in expenseAccountIds && interest == 0.0) {
                        interest = leg.amount
                    }
                }

                EntryType.CREDIT -> {
                    if (leg.accountId == loanAccountId) {
                        if (!disbursal) creditAmt = leg.amount
                        disbursal = true
                    } else {
                        outflow += leg.amount
                    }
                }
            }
        }
        LoanLegSummary(principal, interest, disbursal, creditAmt, outflow)
    }
    val principalAmount = legSummary.principal
    val interestAmount = legSummary.interest
    val isDisbursalOrOpening = legSummary.isDisbursal
    val loanCreditAmount = legSummary.creditAmount
    val totalCashOutflow = legSummary.outflow

    FinanceCard(
        onClick = onClick,
        contentPadding = 12.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = journalWithLegs.journal.description,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = DateUtils.formatDisplayDate(journalWithLegs.journal.timestamp),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    if (isDisbursalOrOpening) {
                        Text(
                            text = "+" + formatter.format(loanCreditAmount),
                            style = MaterialTheme.financialTypography.small,
                            fontWeight = FontWeight.Bold,
                            color = finColors.income
                        )
                        Text(
                            text = "Loan Inflow",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "-" + formatter.format(if (totalCashOutflow > 0.0) totalCashOutflow else principalAmount + interestAmount),
                            style = MaterialTheme.financialTypography.small,
                            fontWeight = FontWeight.Bold,
                            color = finColors.expense
                        )
                        Text(
                            text = "Cash Outflow",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (isDisbursalOrOpening) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = finColors.income.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = "Loan Disbursal / Initial Inception",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = finColors.income,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            } else if (principalAmount > 0.0 || interestAmount > 0.0) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (principalAmount > 0.0) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = finColors.income.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = "Principal: ${formatter.format(principalAmount)}",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = finColors.income,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    if (interestAmount > 0.0) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = finColors.expense.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = "Interest: ${formatter.format(interestAmount)}",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = finColors.expense,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
