package com.fidluc.moneymanager.feature.envelopes.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.FinanceCard
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.model.EnvelopeBalanceTuple
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography

/**
 * Card displaying an individual virtual envelope, budget balance, spending progress, and quick action buttons.
 */
@Composable
fun DetailedEnvelopeCard(
    modifier: Modifier = Modifier,
    envelope: EnvelopeBalanceTuple,
    onFund: () -> Unit,
    onDrilldown: () -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val isOverspent = envelope.currentBalance < 0
    val progress =
        if (envelope.monthlyTarget > 0) (envelope.totalSpent / envelope.monthlyTarget).toFloat()
            .coerceIn(0f, 1f) else 0f

    FinanceCard(
        modifier = modifier,
        onClick = onDrilldown,
        borderColor = if (isOverspent) finColors.rose else MaterialTheme.colorScheme.outline.copy(
            alpha = 0.6f
        ),
        contentPadding = 16.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = envelope.envelopeName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (isOverspent) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "OVERSPENT",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = finColors.rose,
                        modifier = Modifier
                            .background(
                                finColors.rose.copy(alpha = 0.15f),
                                RoundedCornerShape(4.dp)
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Text(
                text = formatter.format(envelope.currentBalance),
                style = MaterialTheme.financialTypography.medium,
                color = if (isOverspent) finColors.rose else finColors.income
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (envelope.monthlyTarget > 0) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = if (isOverspent) finColors.rose else finColors.income,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Spent: ${formatter.format(envelope.totalSpent)}",
                    style = MaterialTheme.financialTypography.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Target: ${formatter.format(envelope.monthlyTarget)}",
                    style = MaterialTheme.financialTypography.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Quick Actions Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onDrilldown) {
                Text(
                    "Account Source History →",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = finColors.income
                )
            }

            OutlinedButton(
                onClick = onFund,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.height(34.dp)
            ) {
                Text("+ Fund", fontSize = 12.sp, color = finColors.income)
            }
        }
    }
}

