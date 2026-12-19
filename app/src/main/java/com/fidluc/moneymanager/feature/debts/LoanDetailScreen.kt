package com.fidluc.moneymanager.feature.debts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenu
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenuItem
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.feature.debts.components.LoanDetailsAndCollateralTab
import com.fidluc.moneymanager.feature.debts.components.LoanRepaymentsTab
import com.fidluc.moneymanager.feature.debts.components.SmartEmiRepaymentSheet
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.launch

/**
 * Institutional Bank Loan drilldown screen.
 * Mirrors `BrokerDetailScreen` / `AccountDetailScreen` with a compact hero card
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
    val coreState by viewModel.loanCoreState.collectAsStateWithLifecycle()
    val repaymentState by viewModel.repaymentState.collectAsStateWithLifecycle()
    val expenseAccountIds by viewModel.expenseAccountIds.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    var showRepaymentSheet by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.userMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val summary = coreState.summary
    val linkedAsset = coreState.linkedAsset
    val isSettled =
        summary != null && (summary.status == DebtStatus.SETTLED || summary.currentBalance <= 0.001)

    val tabs = listOf(
        "Repayments (${repaymentState.repaymentHistory.size})",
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
                    InfoIconButton(
                        topic = HelpTopic.LOAN_AMORTIZATION_EMI,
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
        if (coreState.isLoading) {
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
                    coreState = coreState,
                    totalInterestPaid = repaymentState.totalInterestPaid,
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
                            repaymentHistory = repaymentState.repaymentHistory,
                            loanAccountId = summary.accountId,
                            expenseAccountIds = expenseAccountIds,
                            onNavigateToTransactionDetail = onNavigateToTransactionDetail
                        )

                        1 -> LoanDetailsAndCollateralTab(
                            summary = summary,
                            coreState = coreState,
                            totalInterestPaid = repaymentState.totalInterestPaid,
                            linkedAsset = linkedAsset,
                            onNavigateToAssetDetail = onNavigateToAssetDetail
                        )
                    }
                }
            }
        }
    }

    if (showRepaymentSheet && summary != null) {
        val bankAccounts by viewModel.eligibleBanks.collectAsStateWithLifecycle()
        val expenseCategories by viewModel.expenseCategories.collectAsStateWithLifecycle()
        SmartEmiRepaymentSheet(
            debt = summary,
            bankAccounts = bankAccounts,
            expenseCategories = expenseCategories,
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
    coreState: LoanCoreUiState,
    totalInterestPaid: Double,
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
                    progress = { coreState.amortizationProgress },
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
                        text = "Amortized ${(coreState.amortizationProgress * 100).toInt()}%",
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
                    ) formatter.formatOverview(summary.emiAmount ?: 0.0) else "-",
                    valueColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                LoanMetricTile(
                    label = "Repaid",
                    value = formatter.formatOverview(coreState.totalPrincipalRepaid),
                    valueColor = finColors.income,
                    modifier = Modifier.weight(1f)
                )
                LoanMetricTile(
                    label = "Interest",
                    value = formatter.formatOverview(totalInterestPaid),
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

