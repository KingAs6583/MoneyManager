package com.fidluc.moneymanager.feature.investments.components

/**
 * Institutional Debt & Liability Intelligence Tab within Investments & Net Worth.
 * Per DEBT_AND_LIABILITY_ARCHITECTURE_PLAN.md:
 * - Debt & Leverage Hero Card (Total Liabilities, Total Receivables, Net Debt Position)
 * - Credit Card Utilization Strip
 * - Personal Borrowed Debts (Payables) & Lent Debts (Receivables) with progress bars
 * - Bank Term Loans & Liability Accounts
 */
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.fidluc.moneymanager.core.ui.components.AccountAvatar
import com.fidluc.moneymanager.core.ui.components.FinanceCard
import com.fidluc.moneymanager.core.ui.components.ObligationAlertData
import com.fidluc.moneymanager.core.ui.components.SectionHeader
import com.fidluc.moneymanager.core.ui.components.UpcomingObligationsBanner
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.feature.analytics.components.CreditUtilizationCard
import com.fidluc.moneymanager.feature.investments.DebtsTabUiState
import com.fidluc.moneymanager.feature.investments.UrgentObligationType
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography
import kotlinx.coroutines.delay
import java.util.Calendar
import kotlin.math.abs

@Composable
fun InvestmentsDebtsTab(
    state: DebtsTabUiState,
    onNavigateToAccountDetail: (accountId: Long) -> Unit,
    modifier: Modifier = Modifier,
    searchQuery: String = "",
    onNavigateToDebtDetail: (debtId: Long) -> Unit = {},
    onNavigateToCreateDebtLoan: () -> Unit = {}
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    var selectedSegment by rememberSaveable { mutableIntStateOf(0) } // 0: Institutional, 1: Personal IOUs
    var showSettledPersonal by rememberSaveable { mutableStateOf(false) }

    val isSearching = searchQuery.isNotBlank()
    val showInstitutional = isSearching || selectedSegment == 0
    val showPersonal = isSearching || selectedSegment == 1

    val hasAnyDebtOrAccount = state.creditCards.isNotEmpty() ||
            state.borrowedDebts.isNotEmpty() ||
            state.lentDebts.isNotEmpty() ||
            state.settledDebts.isNotEmpty() ||
            state.liabilityAccounts.isNotEmpty()

    val totalBankLoans = remember(state.liabilityAccounts) {
        state.liabilityAccounts.sumOf { it.directBalance }
    }
    val totalBorrowed = remember(state.borrowedDebts) {
        state.borrowedDebts.sumOf { it.currentBalance }
    }
    val totalLent = remember(state.lentDebts) {
        state.lentDebts.sumOf { it.currentBalance }
    }
    val hasActiveDueDates = remember(state.borrowedDebts, state.lentDebts) {
        state.borrowedDebts.any { it.hasActiveDueDate() } ||
                state.lentDebts.any { it.hasActiveDueDate() }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lifecycleOwner, hasActiveDueDates) {
        if (!hasActiveDueDates) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val now = System.currentTimeMillis()
                nowMillis = now
                val nextMidnight = Calendar.getInstance().apply {
                    timeInMillis = now
                    add(Calendar.DAY_OF_YEAR, 1)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 50)
                }.timeInMillis
                delay((nextMidnight - now).coerceAtLeast(1_000L))
            }
        }
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = screenListContentPadding(hasFab = true),
        modifier = modifier.fillMaxSize()
    ) {
        // 1. Compact Debt & Receivables Hero Card
        item {
            DebtAndLeverageHeroCard(
                totalDebt = state.totalDebt,
                totalReceivables = state.totalReceivables,
                netDebt = state.netDebt
            )
        }

        // 2. Upcoming & Overdue Obligations Action Banner
        if (state.urgentObligations.isNotEmpty()) {
            item {
                val alertItems = remember(state.urgentObligations) {
                    state.urgentObligations.map { ob ->
                        ObligationAlertData(
                            id = ob.id,
                            title = ob.title,
                            subtitle = ob.subtitle,
                            amount = ob.amount,
                            isOverdue = ob.isOverdue,
                            badgeText = ob.badgeText
                        )
                    }
                }
                UpcomingObligationsBanner(
                    items = alertItems,
                    onItemClick = { id ->
                        val item = state.urgentObligations.firstOrNull { it.id == id }
                        if (item != null) {
                            when (item.type) {
                                UrgentObligationType.CREDIT_CARD,
                                UrgentObligationType.FORMAL_LOAN -> onNavigateToAccountDetail(item.targetId)
                                UrgentObligationType.BORROWED_DEBT,
                                UrgentObligationType.LENT_DEBT -> onNavigateToDebtDetail(item.targetId)
                            }
                        }
                    }
                )
            }
        }

        // 3. 2-Way Segment Toggle: Institutional (Cards & Loans) | Personal IOUs
        if (hasAnyDebtOrAccount) {
            item {
                val institutionalCount = state.creditCards.size + state.liabilityAccounts.size
                val personalCount = state.borrowedDebts.size + state.lentDebts.size
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedSegment == 0,
                        onClick = { selectedSegment = 0 },
                        label = {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "Institutional ($institutionalCount)",
                                    fontSize = 12.sp,
                                    fontWeight = if (selectedSegment == 0) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.weight(1f)
                    )

                    FilterChip(
                        selected = selectedSegment == 1,
                        onClick = { selectedSegment = 1 },
                        label = {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "Personal IOUs ($personalCount)",
                                    fontSize = 12.sp,
                                    fontWeight = if (selectedSegment == 1) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Segment 0: Institutional (Credit Cards & Bank Loans)
        if (showInstitutional) {
            if (state.creditCards.isNotEmpty()) {
                item {
                    CreditUtilizationCard(
                        cards = state.creditCards,
                        onCardClick = onNavigateToAccountDetail
                    )
                }
            }

            if (state.liabilityAccounts.isNotEmpty()) {
                item(key = "formal_bank_loans_header") {
                    SectionHeader(
                        title = "Formal Bank Loans",
                        badgeText = "${state.liabilityAccounts.size} • ${
                            formatter.formatOverview(totalBankLoans)
                        }",
                        badgeColor = finColors.expense,
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }

                items(
                    items = state.liabilityAccounts,
                    key = { "liab_${it.accountId}" },
                    contentType = { "liability_account_card" }
                ) { account ->
                    InvestmentsAccountItemCard(
                        account = account,
                        isLiability = true,
                        onClick = { onNavigateToAccountDetail(account.accountId) }
                    )
                }
            } else if (!isSearching && hasAnyDebtOrAccount && state.creditCards.isEmpty()) {
                item {
                    FinanceCard(contentPadding = 16.dp, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "No institutional credit cards or bank loans tracked.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Segment 1: Personal IOUs (Money Borrowed & Money Lent / Settled)
        if (showPersonal) {
            if (!isSearching && (state.settledDebts.isNotEmpty() || showSettledPersonal)) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showSettledPersonal = !showSettledPersonal }
                        ) {
                            Text(
                                text = if (showSettledPersonal) "Show Active" else "Settled (${state.settledDebts.size})",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            if (isSearching || showSettledPersonal) {
                if (!isSearching && state.settledDebts.isEmpty()) {
                    item {
                        FinanceCard(contentPadding = 16.dp, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "No settled personal IOUs.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else if (state.settledDebts.isNotEmpty()) {
                    item {
                        SectionHeader(
                            title = "Settled IOUs",
                            badgeText = "${state.settledDebts.size}",
                            badgeColor = finColors.income,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }
                    items(
                        items = state.settledDebts,
                        key = { "settled_${it.id}" },
                        contentType = { "debt_obligation_card" }
                    ) { debt ->
                        PersonalDebtObligationCard(
                            debt = debt,
                            nowMillis = nowMillis,
                            onDrilldown = { onNavigateToDebtDetail(debt.id) }
                        )
                    }
                }
            }
            if (isSearching || !showSettledPersonal) {
                if (state.borrowedDebts.isNotEmpty()) {
                    item(key = "borrowed_header") {
                        SectionHeader(
                            title = "Money Borrowed (Payables)",
                            badgeText = "${state.borrowedDebts.size} • ${
                                formatter.formatOverview(totalBorrowed)
                            }",
                            badgeColor = finColors.expense,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }

                    items(
                        items = state.borrowedDebts,
                        key = { "borrowed_${it.id}" },
                        contentType = { "debt_obligation_card" }
                    ) { debt ->
                        PersonalDebtObligationCard(
                            debt = debt,
                            nowMillis = nowMillis,
                            onDrilldown = { onNavigateToDebtDetail(debt.id) }
                        )
                    }
                }

                if (state.lentDebts.isNotEmpty()) {
                    item(key = "lent_header") {
                        SectionHeader(
                            title = "Money Lent (Receivables)",
                            badgeText = "${state.lentDebts.size} • ${
                                formatter.formatOverview(
                                    totalLent
                                )
                            }",
                            badgeColor = finColors.income,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }

                    items(
                        items = state.lentDebts,
                        key = { "lent_${it.id}" },
                        contentType = { "debt_obligation_card" }
                    ) { debt ->
                        PersonalDebtObligationCard(
                            debt = debt,
                            nowMillis = nowMillis,
                            onDrilldown = { onNavigateToDebtDetail(debt.id) }
                        )
                    }
                }

                if (!isSearching && hasAnyDebtOrAccount && state.borrowedDebts.isEmpty() && state.lentDebts.isEmpty()) {
                    item {
                        FinanceCard(contentPadding = 16.dp, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "No active personal IOUs. Tap + below to record lending or borrowing.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // 6. Zero State / Search No-Results
        if (!hasAnyDebtOrAccount) {
            if (searchQuery.isNotBlank()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No debts or cards matching \"$searchQuery\"",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp
                        )
                    }
                }
            } else {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .padding(20.dp)
                                .fillMaxWidth()
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = finColors.income.copy(alpha = 0.12f),
                                modifier = Modifier.size(52.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = finColors.income,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Zero Outstanding Liabilities",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "No credit cards, personal loans, or mortgage liabilities recorded.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Button(
                                onClick = onNavigateToCreateDebtLoan,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Add Debt / Loan", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DebtAndLeverageHeroCard(
    totalDebt: Double,
    totalReceivables: Double,
    netDebt: Double,
    modifier: Modifier = Modifier
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    FinanceCard(
        contentPadding = 14.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "DEBT & RECEIVABLES",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 1.sp,
                fontWeight = FontWeight.Bold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "TOTAL LIABILITIES",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 0.8.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = formatter.formatOverview(totalDebt),
                        style = MaterialTheme.financialTypography.large,
                        color = if (totalDebt > 0) finColors.rose else finColors.income
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "OWED TO YOU (LENT)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 0.8.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = formatter.formatOverview(totalReceivables),
                        style = MaterialTheme.financialTypography.medium,
                        color = finColors.income
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Net Debt Position",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = (if (netDebt > 0) "-" else "+") + formatter.formatExact(abs(netDebt)),
                    style = MaterialTheme.financialTypography.small,
                    fontWeight = FontWeight.Bold,
                    color = if (netDebt > 0) finColors.rose else finColors.income
                )
            }
        }
    }
}

@Composable
private fun PersonalDebtObligationCard(
    debt: DebtLoanSummaryTuple,
    nowMillis: Long,
    onDrilldown: () -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val isLent = debt.debtType == DebtType.LENT_TO_OTHER
    val isSettled = debt.isEffectivelySettled()
    val repaid = (debt.principalAmount - debt.currentBalance).coerceAtLeast(0.0)
    val progress = if (debt.principalAmount > 0.0) (repaid / debt.principalAmount).toFloat()
        .coerceIn(0f, 1f) else 1f

    FinanceCard(
        onClick = onDrilldown,
        contentPadding = 14.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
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
                    AccountAvatar(name = debt.counterpartyName, size = 38.dp)

                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            text = debt.counterpartyName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = formatter.titleMaxLines,
                            overflow = TextOverflow.Ellipsis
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
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSettled) MaterialTheme.colorScheme.onSurfaceVariant else if (isLent) finColors.income else finColors.rose,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                            if (debt.dueDate != null && !isSettled) {
                                val dateFormatPattern = LocalDateFormat.current
                                val dueStatus =
                                    remember(debt.dueDate, dateFormatPattern, nowMillis) {
                                    DateUtils.formatDueDateStatus(
                                        debt.dueDate,
                                        dateFormatPattern,
                                        nowMillis
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = if (dueStatus.isOverdue) finColors.rose.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = dueStatus.label,
                                        fontSize = 11.sp,
                                        fontWeight = if (dueStatus.isOverdue) FontWeight.Bold else FontWeight.Medium,
                                        color = if (dueStatus.isOverdue) finColors.rose else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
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
                        text = formatter.formatOverview(debt.currentBalance),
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
                    text = "Repaid: ${formatter.formatOverview(repaid)}",
                    style = MaterialTheme.financialTypography.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Principal: ${formatter.formatOverview(debt.principalAmount)}",
                    style = MaterialTheme.financialTypography.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun DebtLoanSummaryTuple.isEffectivelySettled(): Boolean =
    status == DebtStatus.SETTLED || currentBalance <= 0.001

private fun DebtLoanSummaryTuple.hasActiveDueDate(): Boolean =
    dueDate != null && !isEffectivelySettled()
