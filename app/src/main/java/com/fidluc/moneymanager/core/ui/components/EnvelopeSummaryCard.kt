package com.fidluc.moneymanager.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.model.EnvelopeBalanceTuple
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography

@Composable
fun EnvelopeSummaryCard(envelope: EnvelopeBalanceTuple) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val progress = if (envelope.monthlyTarget > 0) {
        (envelope.totalSpent / envelope.monthlyTarget).toFloat().coerceIn(0f, 1f)
    } else 0f
    val isOverspent = envelope.currentBalance < 0

    FinanceCard(
        borderColor = if (isOverspent) finColors.coral else MaterialTheme.colorScheme.outline.copy(
            alpha = 0.5f
        ),
        contentPadding = 14.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = envelope.envelopeName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (isOverspent) {
                    Text(
                        text = "OVERSPENT DEFICIT",
                        style = MaterialTheme.typography.labelSmall,
                        color = finColors.coral,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Text(
                text = formatter.format(envelope.currentBalance),
                style = MaterialTheme.financialTypography.medium,
                color = if (isOverspent) finColors.coral else finColors.income
            )
        }

        if (envelope.monthlyTarget > 0) {
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = if (isOverspent) finColors.coral else finColors.income,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Spacer(modifier = Modifier.height(6.dp))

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
    }
}
