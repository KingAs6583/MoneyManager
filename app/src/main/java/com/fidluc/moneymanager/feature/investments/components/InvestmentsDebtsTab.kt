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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.AccountAvatar
import com.fidluc.moneymanager.core.ui.components.FinanceCard
import com.fidluc.moneymanager.core.ui.components.ObligationAlertData
import com.fidluc.moneymanager.core.ui.components.SectionHeader
import com.fidluc.moneymanager.core.ui.components.UpcomingObligationsBanner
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
import kotlin.math.abs

@Composable
fun InvestmentsDebtsTab(
    state: DebtsTabUiState,
    onNavigateToAccountDetail: (accountId: Long) -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToDebtLoan: () -> Unit = {},
    onNavigateToCreateDebtLoan: () -> Unit = onNavigateToDebtLoan
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    var filterIndex by remember { mutableIntStateOf(0) } // 0: All, 1: Credit Cards, 2: Personal, 3: Loans

    val hasAnyDebtOrAccount = state.creditCards.isNotEmpty() ||
            state.borrowedDebts.isNotEmpty() ||
            state.lentDebts.isNotEmpty() ||
            state.liabilityAccounts.isNotEmpty()

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = screenListContentPadding(hasFab = true),
        modifier = modifier.fillMaxSize()
    ) {
        // 1. Debt & Leverage Hero Card
        item {
            DebtAndLeverageHeroCard(
                totalDebt = state.totalDebt,
                totalReceivables = state.totalReceivables,
                netDebt = state.netDebt,
                totalAssets = state.totalAssets,
                leverageRatio = state.leverageRatio,
                onManageHub = onNavigateToDebtLoan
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
                                UrgentObligationType.CREDIT_CARD -> onNavigateToAccountDetail(item.targetId)
                                UrgentObligationType.BORROWED_DEBT,
                                UrgentObligationType.LENT_DEBT -> onNavigateToDebtLoan()
                            }
                        }
                    }
                )
            }
        }

        // 2. Interactive Category Filter Chips
        if (hasAnyDebtOrAccount) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = filterIndex == 0,
                        onClick = { filterIndex = 0 },
                        label = {
                            Text(
                                "All",
                                fontSize = 11.sp,
                                fontWeight = if (filterIndex == 0) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )

                    if (state.creditCards.isNotEmpty()) {
                        FilterChip(
                            selected = filterIndex == 1,
                            onClick = { filterIndex = 1 },
                            label = {
                                Text(
                                    "Cards (${state.creditCards.size})",
                                    fontSize = 11.sp,
                                    fontWeight = if (filterIndex == 1) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }

                    if (state.borrowedDebts.isNotEmpty() || state.lentDebts.isNotEmpty()) {
                        val personCount = state.borrowedDebts.size + state.lentDebts.size
                        FilterChip(
                            selected = filterIndex == 2,
                            onClick = { filterIndex = 2 },
                            label = {
                                Text(
                                    "Personal (${personCount})",
                                    fontSize = 11.sp,
                                    fontWeight = if (filterIndex == 2) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }

                    if (state.liabilityAccounts.isNotEmpty()) {
                        FilterChip(
                            selected = filterIndex == 3,
                            onClick = { filterIndex = 3 },
                            label = {
                                Text(
                                    "Bank Loans (${state.liabilityAccounts.size})",
                                    fontSize = 11.sp,
                                    fontWeight = if (filterIndex == 3) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }
                }
            }
        }

        // 3. Credit Card Utilization Strip
        if ((filterIndex == 0 || filterIndex == 1) && state.creditCards.isNotEmpty()) {
            item {
                CreditUtilizationCard(cards = state.creditCards)
            }
        }

        // 4. Money Borrowed (Payables & IOUs)
        if ((filterIndex == 0 || filterIndex == 2) && state.borrowedDebts.isNotEmpty()) {
            item {
                val totalBorrowed = state.borrowedDebts.sumOf { it.currentBalance }
                SectionHeader(
                    title = "Money Borrowed (Payables)",
                    badgeText = "${state.borrowedDebts.size} • ${
                        formatter.formatOverview(
                            totalBorrowed
                        )
                    }",
                    badgeColor = finColors.expense,
                    actionText = "Manage",
                    onActionClick = onNavigateToDebtLoan,
                    modifier = Modifier.padding(vertical = 2.dp)
                )
            }

            items(state.borrowedDebts, key = { "borrowed_${it.id}" }) { debt ->
                PersonalDebtObligationCard(
                    debt = debt,
                    onDrilldown = onNavigateToDebtLoan
                )
            }
        }

        // 5. Money Lent to Others (Receivables)
        if ((filterIndex == 0 || filterIndex == 2) && state.lentDebts.isNotEmpty()) {
            item {
                val totalLent = state.lentDebts.sumOf { it.currentBalance }
                SectionHeader(
                    title = "Money Lent (Receivables)",
                    badgeText = "${state.lentDebts.size} • ${formatter.formatOverview(totalLent)}",
                    badgeColor = finColors.income,
                    actionText = "Manage",
                    onActionClick = onNavigateToDebtLoan,
                    modifier = Modifier.padding(vertical = 2.dp)
                )
            }

            items(state.lentDebts, key = { "lent_${it.id}" }) { debt ->
                PersonalDebtObligationCard(
                    debt = debt,
                    onDrilldown = onNavigateToDebtLoan
                )
            }
        }

        // 6. Bank Loans & Liability Accounts
        if ((filterIndex == 0 || filterIndex == 3) && state.liabilityAccounts.isNotEmpty()) {
            item {
                val totalBankLoans = state.liabilityAccounts.sumOf { it.directBalance }
                SectionHeader(
                    title = "Bank Loans & Credit Accounts",
                    badgeText = "${state.liabilityAccounts.size} • ${
                        formatter.formatOverview(
                            totalBankLoans
                        )
                    }",
                    badgeColor = finColors.expense,
                    modifier = Modifier.padding(vertical = 2.dp)
                )
            }

            items(state.liabilityAccounts, key = { "liab_${it.accountId}" }) { account ->
                InvestmentsAccountItemCard(
                    account = account,
                    isLiability = true,
                    onClick = { onNavigateToAccountDetail(account.accountId) }
                )
            }
        }

        // 6. Zero State (When absolutely no liabilities or debts exist)
        if (!hasAnyDebtOrAccount) {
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
                            Text("+ Add Debt / Loan", fontWeight = FontWeight.Bold)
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
    onManageHub: () -> Unit,
    modifier: Modifier = Modifier,
    totalAssets: Double = 0.0,
    leverageRatio: Double = 0.0
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    FinanceCard(
        onClick = onManageHub,
        contentPadding = 16.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "DEBT & LIABILITY INTELLIGENCE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 1.sp,
                    fontWeight = FontWeight.Bold
                )

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = finColors.walletBlue.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = "Manage Hub ›",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = finColors.walletBlue,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Debt-to-Asset Leverage Ratio Gauge
            val leverage = leverageRatio
            val (statusText, gaugeColor) = when {
                leverage <= 30.0 -> "Healthy (<30%)" to finColors.income
                leverage <= 60.0 -> "Moderate (30-60%)" to finColors.gold
                else -> "High Risk (>60%)" to finColors.rose
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "LEVERAGE RATIO (DEBT / ASSETS)",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = gaugeColor.copy(alpha = 0.15f)
                        ) {
                            Text(
                                text = statusText,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = gaugeColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Text(
                            text = String.format(java.util.Locale.US, "%.1f%%", leverage),
                            style = MaterialTheme.financialTypography.large,
                            fontWeight = FontWeight.Bold,
                            color = gaugeColor
                        )
                        Text(
                            text = "Assets: ${formatter.format(totalAssets)}",
                            style = MaterialTheme.financialTypography.caption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    LinearProgressIndicator(
                        progress = { (leverage / 100.0).toFloat().coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = gaugeColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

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
                        text = formatter.format(totalDebt),
                        style = MaterialTheme.financialTypography.large,
                        color = if (totalDebt > 0) finColors.rose else finColors.income
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "TOTAL RECEIVABLES (LENT)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 0.8.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = formatter.format(totalReceivables),
                        style = MaterialTheme.financialTypography.medium,
                        color = finColors.income
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Net Liability Position",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = (if (netDebt > 0) "-" else "+") + formatter.format(abs(netDebt)),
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
    onDrilldown: () -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val isLent = debt.debtType == DebtType.LENT_TO_OTHER
    val isSettled = debt.status == DebtStatus.SETTLED || debt.currentBalance <= 0.001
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
                            maxLines = 1,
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
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSettled) MaterialTheme.colorScheme.onSurfaceVariant else if (isLent) finColors.income else finColors.rose,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                            if (debt.dueDate != null && !isSettled) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = DateUtils.formatDisplayDate(debt.dueDate),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
        }
    }
}
