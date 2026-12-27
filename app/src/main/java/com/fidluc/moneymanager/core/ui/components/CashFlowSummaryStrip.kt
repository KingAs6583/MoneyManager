package com.fidluc.moneymanager.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlin.math.abs

/**
 * Standardized KPI Cash Flow strip used on Ledger, Analytics, and Dashboard.
 * Supports 2-column (Inflow vs Outflow) or 3-column (Inflow, Outflow, Net) layouts.
 */
@Composable
fun CashFlowSummaryStrip(
    modifier: Modifier = Modifier,
    inflow: Double? = null,
    outflow: Double? = null,
    showNet: Boolean = true,
    inflowLabel: String = "INFLOW",
    outflowLabel: String = "OUTFLOW",
    netLabel: String = "NET BALANCE"
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    val net = if (inflow != null && outflow != null) inflow - outflow else null
    val shouldShowNet = showNet && net != null

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Column 1: Inflow
            if (inflow != null) {
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.Start
                ) {
                    Text(
                        text = inflowLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val inflowPrefix = if (inflow < 0.0) "-" else "+"
                    Text(
                        text = "$inflowPrefix${formatter.formatOverview(abs(inflow))}",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFeatureSettings = "tnum",
                            fontSize = 15.sp
                        ),
                        fontWeight = FontWeight.Bold,
                        color = finColors.income,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Column 2: Outflow
            if (outflow != null) {
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = if (shouldShowNet) Alignment.CenterHorizontally else if (inflow == null) Alignment.Start else Alignment.End
                ) {
                    Text(
                        text = outflowLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val outflowPrefix = if (outflow < 0.0) "+" else "-"
                    Text(
                        text = "$outflowPrefix${formatter.formatOverview(abs(outflow))}",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFeatureSettings = "tnum",
                            fontSize = 15.sp
                        ),
                        fontWeight = FontWeight.Bold,
                        color = finColors.expense,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Column 3: Net (Optional)
            if (shouldShowNet) {
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = netLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val netPrefix = when {
                        net > 0 -> "+"
                        net < 0 -> "-"
                        else -> ""
                    }
                    val netColor = when {
                        net > 0 -> finColors.income
                        net < 0 -> finColors.expense
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                    Text(
                        text = "$netPrefix${formatter.formatOverview(abs(net))}",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFeatureSettings = "tnum",
                            fontSize = 15.sp
                        ),
                        fontWeight = FontWeight.Bold,
                        color = netColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
