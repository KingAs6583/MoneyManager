package com.fidluc.moneymanager.feature.debts.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.DetailKeyValueRow
import com.fidluc.moneymanager.core.ui.components.FinanceCard
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.domain.debt.LoanAmortizationEngine
import com.fidluc.moneymanager.feature.debts.LoanCoreUiState
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography

@Composable
internal fun LoanRepaymentsTab(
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
            item(key = "loan_repayments_empty") {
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
internal fun LoanDetailsAndCollateralTab(
    summary: DebtLoanSummaryTuple,
    coreState: LoanCoreUiState,
    totalInterestPaid: Double,
    linkedAsset: AssetHoldingEntity?,
    onNavigateToAssetDetail: (assetId: Long) -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val layoutDirection = LocalLayoutDirection.current
    val basePadding = screenListContentPadding(hasFab = false)
    val estEmisLeft = remember(
        summary.currentBalance,
        summary.interestRate,
        summary.emiAmount,
        summary.interestType
    ) {
        val emi = summary.emiAmount ?: 0.0
        if (emi <= 0.0 || summary.currentBalance <= 0.0) {
            null
        } else {
            LoanAmortizationEngine.estimateRemainingMonths(
                outstandingBalance = summary.currentBalance,
                annualInterestRatePercent = summary.interestRate,
                emiAmount = emi,
                interestType = summary.interestType
            )
        }
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(
            start = basePadding.calculateStartPadding(layoutDirection).coerceAtLeast(16.dp),
            end = basePadding.calculateEndPadding(layoutDirection).coerceAtLeast(16.dp),
            top = 10.dp,
            bottom = basePadding.calculateBottomPadding().coerceAtLeast(24.dp)
        ),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "loan_servicing_summary") {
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
                        formatter.formatExact(coreState.totalPrincipalRepaid),
                        finColors.income
                    )
                    DetailSummaryRow(
                        "Interest Paid (Cost)",
                        formatter.formatExact(totalInterestPaid),
                        finColors.expense
                    )
                    DetailSummaryRow(
                        "Total Cash Serviced",
                        formatter.formatExact(coreState.totalPrincipalRepaid + totalInterestPaid),
                        MaterialTheme.colorScheme.onSurface
                    )
                    when {
                        estEmisLeft == -1 -> DetailSummaryRow(
                            "Est. Remaining EMIs",
                            "Won't amortize",
                            finColors.rose
                        )

                        estEmisLeft != null && estEmisLeft > 0 -> DetailSummaryRow(
                            "Est. Remaining EMIs",
                            "~$estEmisLeft months",
                            MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        if (linkedAsset != null) {
            item(key = "loan_linked_asset") {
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
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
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
                                    fontWeight = FontWeight.Bold,
                                    maxLines = formatter.titleMaxLines,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Category: ${linkedAsset.category.name}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = formatter.subtitleMaxLines,
                                    overflow = TextOverflow.Ellipsis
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
                            value = (if (coreState.ownerNetEquity >= 0) "+" else "") + formatter.formatExact(
                                coreState.ownerNetEquity
                            ),
                            valueColor = if (coreState.ownerNetEquity >= 0) finColors.income else finColors.expense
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
    DetailKeyValueRow(
        label = label,
        value = value,
        valueColor = valueColor,
        valueStyle = MaterialTheme.financialTypography.small,
        valueFontWeight = FontWeight.Bold
    )
}

private data class LoanLegSummary(
    val principal: Double,
    val interest: Double,
    val foreclosureCharges: Double,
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
        var foreclosure = 0.0
        var disbursal = false
        var creditAmt = 0.0
        var outflow = 0.0
        for (leg in journalWithLegs.legs) {
            when (leg.entryType) {
                EntryType.DEBIT -> {
                    when {
                        leg.accountId == loanAccountId -> principal += leg.amount
                        leg.postingTag == com.fidluc.moneymanager.data.database.entity.LedgerPostingTags.LOAN_FORECLOSURE_CHARGE ->
                            foreclosure += leg.amount

                        leg.postingTag == com.fidluc.moneymanager.data.database.entity.LedgerPostingTags.LOAN_INTEREST ->
                            interest += leg.amount

                        leg.accountId in expenseAccountIds -> {
                            val lowerNotes = leg.notes.lowercase()
                            if (lowerNotes.contains("foreclosure") || lowerNotes.contains("penalty")) {
                                foreclosure += leg.amount
                            } else {
                                interest += leg.amount
                            }
                        }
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
        LoanLegSummary(principal, interest, foreclosure, disbursal, creditAmt, outflow)
    }
    val principalAmount = legSummary.principal
    val interestAmount = legSummary.interest
    val foreclosureAmount = legSummary.foreclosureCharges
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
                            text = "-" + formatter.format(if (totalCashOutflow > 0.0) totalCashOutflow else principalAmount + interestAmount + foreclosureAmount),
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
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = finColors.income,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            } else if (principalAmount > 0.0 || interestAmount > 0.0 || foreclosureAmount > 0.0) {
                Spacer(modifier = Modifier.height(8.dp))
                androidx.compose.foundation.layout.FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (principalAmount > 0.0) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = finColors.income.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = "Principal: ${formatter.format(principalAmount)}",
                                fontSize = 11.sp,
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
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = finColors.expense,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    if (foreclosureAmount > 0.0) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = finColors.gold.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "Fee: ${formatter.format(foreclosureAmount)}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = finColors.gold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
