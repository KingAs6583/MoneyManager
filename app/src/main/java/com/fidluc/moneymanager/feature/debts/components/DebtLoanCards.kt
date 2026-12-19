package com.fidluc.moneymanager.feature.debts.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.AccountAvatar
import com.fidluc.moneymanager.core.ui.components.FinanceCard
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography

/**
 * Shared card representation of a personal debt (Lent or Borrowed).
 */
@Composable
fun DebtCard(
    debt: DebtLoanSummaryTuple,
    onRepayClick: () -> Unit,
    onCardClick: () -> Unit,
    modifier: Modifier = Modifier,
    onEditClick: () -> Unit = {}
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val isLent = debt.debtType == DebtType.LENT_TO_OTHER
    val isSettled = debt.status == DebtStatus.SETTLED || debt.currentBalance <= 0.001

    val repaid = (debt.principalAmount - debt.currentBalance).coerceAtLeast(0.0)
    val progress = if (debt.principalAmount > 0.0) (repaid / debt.principalAmount).toFloat()
        .coerceIn(0f, 1f) else 1f

    val now = System.currentTimeMillis()
    val dueDate = debt.dueDate
    val isOverdue = dueDate != null && now > dueDate && !isSettled
    val overdueDays = if (isOverdue) {
        java.util.concurrent.TimeUnit.MILLISECONDS.toDays(now - dueDate).coerceAtLeast(1)
    } else 0L
    val displayDueDateText = if (isOverdue) "Overdue by ${overdueDays}d" else formatDueDate(dueDate)

    FinanceCard(
        onClick = onCardClick,
        contentPadding = 14.dp,
        modifier = modifier.fillMaxWidth()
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
                                        text = displayDueDateText,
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
                            text = "History \u203A",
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

/**
 * Shared card representation of an institutional Bank Loan.
 */
@Composable
fun BankLoanCard(
    loan: DebtLoanSummaryTuple,
    onPayEmiClick: () -> Unit,
    onCardClick: () -> Unit,
    modifier: Modifier = Modifier,
    onEditClick: () -> Unit = {}
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val isSettled = loan.status == DebtStatus.SETTLED || loan.currentBalance <= 0.001

    val repaid = (loan.principalAmount - loan.currentBalance).coerceAtLeast(0.0)
    val progress = if (loan.principalAmount > 0.0) (repaid / loan.principalAmount).toFloat()
        .coerceIn(0f, 1f) else 1f

    FinanceCard(
        onClick = onCardClick,
        contentPadding = 14.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column {
            // Row 1: Avatar + Bank Name + Badges | Remaining Liability on Right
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
                        name = loan.counterpartyName,
                        size = 38.dp
                    )

                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            text = loan.counterpartyName,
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
                                color = if (isSettled) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primaryContainer.copy(
                                    alpha = 0.5f
                                )
                            ) {
                                Text(
                                    text = if (isSettled) "Settled" else "Active Loan",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSettled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }

                            if (loan.interestRate > 0.0) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = "${loan.interestRate}% p.a.",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(
                                            horizontal = 5.dp,
                                            vertical = 2.dp
                                        )
                                    )
                                }
                            }

                            if (!isSettled && loan.paymentDueDay != null && loan.paymentDueDay > 0) {
                                val daysUntilDue = DateUtils.daysUntilDayOfMonth(loan.paymentDueDay)
                                if (daysUntilDue in 0..7) {
                                    val emiDueLabel = when (daysUntilDue) {
                                        0 -> "EMI Due Today"
                                        1 -> "EMI Due Tomorrow"
                                        else -> "EMI Due in ${daysUntilDue}d"
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = if (daysUntilDue == 0) finColors.rose.copy(alpha = 0.15f) else finColors.gold.copy(
                                            alpha = 0.16f
                                        )
                                    ) {
                                        Text(
                                            text = emiDueLabel,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (daysUntilDue == 0) finColors.rose else finColors.gold,
                                            modifier = Modifier.padding(
                                                horizontal = 5.dp,
                                                vertical = 2.dp
                                            )
                                        )
                                    }
                                }
                            }

                            if (!loan.assetName.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = finColors.walletBlue.copy(alpha = 0.12f)
                                ) {
                                    Text(
                                        text = "Collateral: ${loan.assetName}",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = finColors.walletBlue,
                                        maxLines = formatter.subtitleMaxLines,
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
                        text = formatter.formatOverview(loan.currentBalance),
                        style = MaterialTheme.financialTypography.medium,
                        color = if (isSettled) MaterialTheme.colorScheme.onSurfaceVariant else finColors.rose
                    )
                    Text(
                        text = if (isSettled) "Paid in Full" else "Remaining Liability",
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
                color = if (isSettled) finColors.income else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Spacer(modifier = Modifier.height(6.dp))

            // Stats Row: Principal, Monthly EMI, Payment Due Day
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Principal: ${formatter.formatOverview(loan.principalAmount)}",
                    style = MaterialTheme.financialTypography.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val emiText = loan.emiAmount?.let { "EMI: ${formatter.formatOverview(it)}" }
                val dueDayText = loan.paymentDueDay?.let { "Due Day: $it" }
                val rightInfo = listOfNotNull(emiText, dueDayText).joinToString(" \u2022 ")
                if (rightInfo.isNotBlank()) {
                    Text(
                        text = rightInfo,
                        style = MaterialTheme.financialTypography.caption,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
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
                            text = "Loan Details \u203A",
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
                        onClick = onPayEmiClick,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 32.dp)
                    ) {
                        Text(
                            text = "Pay EMI",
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

/**
 * Format due date label with relative day count.
 */
fun formatDueDate(timestamp: Long?): String {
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
