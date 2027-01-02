package com.fidluc.moneymanager.feature.debts.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.formatFixed
import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography
import kotlin.math.abs

@Composable
fun PersonDebtHeroCard(
    summary: DebtLoanSummaryTuple?,
    fallbackPrincipal: Double,
    currentBalance: Double,
    repaidAmount: Double,
    settlementProgress: Float,
    isLent: Boolean,
    isSettled: Boolean,
    nowMillis: Long,
    onPrimaryAction: () -> Unit,
    onAdditionalPrincipal: () -> Unit,
    onExtendDueDate: () -> Unit,
    onWriteOff: () -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 16.dp
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val datePattern = LocalDateFormat.current
    val finColors = MaterialTheme.financialColors
    val dueDate = summary?.dueDate
    val dueStatus = remember(dueDate, datePattern, nowMillis) {
        dueDate?.let { DateUtils.formatDueDateStatus(it, datePattern, nowMillis) }
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 4.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val positionLabel = when {
                    isSettled -> "SETTLED IN FULL"
                    isLent -> "OWES YOU"
                    else -> "YOU OWE"
                }
                val positionColor = when {
                    isSettled -> MaterialTheme.colorScheme.onSurfaceVariant
                    isLent -> finColors.income
                    else -> finColors.expense
                }
                Text(
                    text = positionLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = positionColor,
                    letterSpacing = 1.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (dueStatus != null) {
                    val isOverdue = !isSettled && dueStatus.isOverdue
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = when {
                            isSettled -> finColors.income.copy(alpha = 0.12f)
                            isOverdue -> finColors.rose.copy(alpha = 0.14f)
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        }
                    ) {
                        Text(
                            text = dueStatus.label,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = when {
                                isSettled -> finColors.income
                                isOverdue -> finColors.rose
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = formatter.formatExact(abs(currentBalance)),
                style = MaterialTheme.financialTypography.large,
                fontWeight = FontWeight.Bold,
                color = when {
                    isSettled -> MaterialTheme.colorScheme.onSurfaceVariant
                    isLent -> finColors.income
                    else -> finColors.expense
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(10.dp))

            LinearProgressIndicator(
                progress = { settlementProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = if (isSettled || isLent) finColors.income else finColors.expense,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Repaid: ${formatter.formatExact(repaidAmount)} (${
                        formatFixed(
                            settlementProgress * 100.0,
                            1
                        )
                    }%)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Principal: ${formatter.formatExact(summary?.principalAmount ?: fallbackPrincipal)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            if (!isSettled) {
                Button(
                    onClick = onPrimaryAction,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isLent) finColors.income else finColors.expense
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(
                        text = if (isLent) "Receive Payment" else "Make Payment",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isLent) finColors.onIncome else finColors.onExpense,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val isOverdue = dueStatus?.isOverdue == true
                if (isOverdue) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onExtendDueDate,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text(
                                text = "Extend Date",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (isLent) {
                            OutlinedButton(
                                onClick = onWriteOff,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                            ) {
                                Text(
                                    text = "Write Off Bad Debt",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = finColors.rose,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            } else {
                OutlinedButton(
                    onClick = onAdditionalPrincipal,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(
                        text = if (isLent) "Lend More" else "Borrow Again",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
