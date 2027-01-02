package com.fidluc.moneymanager.feature.tax.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.domain.tax.AdvanceTaxMilestone
import com.fidluc.moneymanager.feature.tax.AdvanceTaxUiState
import com.fidluc.moneymanager.ui.theme.financialColors

private val REMINDER_LEAD_DAYS_OPTIONS = listOf(3, 7, 14)

@Composable
fun AdvanceTaxCard(
    state: AdvanceTaxUiState,
    modifier: Modifier = Modifier,
    remindersEnabled: Boolean = false,
    reminderLeadDays: Int = 7,
    onToggleReminders: (Boolean) -> Unit = {},
    onSelectLeadDays: (Int) -> Unit = {},
    onRecordPaymentClick: (AdvanceTaxMilestone) -> Unit = {},
    onPaymentClick: (Long) -> Unit = {}
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val isRefund = state.netTaxPayableOrRefund < 0.0

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "PREPAID CREDITS & ADVANCE TAX",
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 0.8.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    InfoIconButton(
                        topic = HelpTopic.ADVANCE_TAX,
                        compact = true
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = (if (isRefund) finColors.income else finColors.expense).copy(alpha = 0.15f),
                    border = BorderStroke(
                        1.dp,
                        (if (isRefund) finColors.income else finColors.expense).copy(alpha = 0.35f)
                    )
                ) {
                    Text(
                        text = if (isRefund) "Refund Due: ${formatter.format(-state.netTaxPayableOrRefund)}"
                        else "Net Due: ${formatter.format(state.netTaxPayableOrRefund)}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isRefund) finColors.income else finColors.expense,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Prepaid Credits Summary
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Withholding / TDS Withheld",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatter.format(state.tdsWithheld),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = finColors.income
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "Advance / Estimated Tax Paid",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatter.format(state.advanceTaxPaid),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = finColors.income
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
            Spacer(modifier = Modifier.height(12.dp))

            // 4 Quarterly Milestones Grid (uniform height, horizontally scrollable if cramped)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                state.milestones.forEach { milestone ->
                    MilestoneItem(
                        milestone = milestone,
                        onMilestoneClick = { onRecordPaymentClick(milestone) },
                        modifier = Modifier
                            .widthIn(min = 84.dp)
                            .fillMaxHeight()
                    )
                }
            }

            // Quick Record Payment Action Button for next actionable milestone
            val targetMilestone = state.milestones.firstOrNull { !it.isFulfilled }
            if (targetMilestone != null && state.netTaxPayableOrRefund > 0.0) {
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = { onRecordPaymentClick(targetMilestone) },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Record Tax Payment (${targetMilestone.quarterName})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (!state.showAdvanceTaxNotice) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Salaried mode: typically covered by employer withholding unless other gains apply.",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (state.recentPayments.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "RECENT TAX PAYMENTS",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 0.8.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                state.recentPayments.forEach { payment ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPaymentClick(payment.journalId) }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = payment.description,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = formatter.formatOverview(payment.amount),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = finColors.income
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Tax Deadline Reminders",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (remindersEnabled) "Notify $reminderLeadDays days before due date" else "Off (enable for local alerts)",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                androidx.compose.material3.Switch(
                    checked = remindersEnabled,
                    onCheckedChange = onToggleReminders
                )
            }

            if (remindersEnabled) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    REMINDER_LEAD_DAYS_OPTIONS.forEach { days ->
                        androidx.compose.material3.FilterChip(
                            selected = reminderLeadDays == days,
                            onClick = { onSelectLeadDays(days) },
                            label = { Text("${days}d before", fontSize = 11.sp) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MilestoneItem(
    milestone: AdvanceTaxMilestone,
    onMilestoneClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    val (statusColor, statusText) = when {
        milestone.isFulfilled -> Pair(finColors.income, "Paid")
        milestone.isPastDue -> Pair(finColors.expense, "Overdue")
        else -> Pair(MaterialTheme.colorScheme.primary, "Upcoming")
    }

    Column(
        modifier = modifier
            .background(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                RoundedCornerShape(10.dp)
            )
            .clickable(enabled = !milestone.isFulfilled) { onMilestoneClick() }
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "${milestone.quarterName} (${milestone.cumulativePercentage.toInt()}%)",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = milestone.dueDateLabel,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = formatter.format(milestone.cumulativeTargetAmount),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false
        )
        Spacer(modifier = Modifier.height(4.dp))
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = statusColor.copy(alpha = 0.15f)
        ) {
            Text(
                text = statusText,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = statusColor,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}
