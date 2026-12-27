package com.fidluc.moneymanager.feature.tax.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.feature.tax.CapitalGainsUiState
import com.fidluc.moneymanager.ui.theme.financialColors

@Composable
fun CapitalGainsCard(
    state: CapitalGainsUiState,
    modifier: Modifier = Modifier,
    isIndiaProfile: Boolean = true,
    stcgRatePct: Double = 20.0,
    ltcgRatePct: Double = 12.5,
    equityHoldingMonths: Int = 12
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val cg = state.summary
    val formatRate: (Double) -> String = { rate ->
        if (rate % 1.0 == 0.0) rate.toInt().toString() else rate.toString()
    }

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
                Text(
                    text = "CAPITAL GAINS & PORTFOLIO P&L",
                    style = MaterialTheme.typography.labelSmall,
                    letterSpacing = 1.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${state.totalClosedTradesCount} Closed Trades",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Highlight: Total Capital Gains Tax
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column {
                    Text(
                        text = "Total Capital Gains Tax",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatter.format(cg.totalCapitalGainsTax),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (cg.totalCapitalGainsTax > 0) finColors.expense else MaterialTheme.colorScheme.onSurface
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f)
                    )
                ) {
                    Text(
                        text = "Gains: ${formatter.format(cg.totalRealizedGains)}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (cg.totalRealizedGains >= 0) finColors.income else finColors.expense,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
            Spacer(modifier = Modifier.height(12.dp))

            // Itemized STCG vs LTCG Slabs
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // STCG (20%)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            RoundedCornerShape(12.dp)
                        )
                        .padding(10.dp)
                ) {
                    Text(
                        text = "STCG (< $equityHoldingMonths Mo)",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isIndiaProfile) {
                            "Flat ${formatRate(stcgRatePct)}% (Sec 111A)"
                        } else {
                            "Short-Term Rate: ${formatRate(stcgRatePct)}%"
                        },
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = formatter.format(cg.equityStcg),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (cg.equityStcg >= 0) finColors.income else finColors.expense
                    )
                    Text(
                        text = "Tax: ${formatter.format(cg.stcgTax)}",
                        fontSize = 11.sp,
                        color = finColors.expense
                    )
                }

                // LTCG (12.5% beyond ₹1.25L)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            RoundedCornerShape(12.dp)
                        )
                        .padding(10.dp)
                ) {
                    Text(
                        text = "LTCG (≥ $equityHoldingMonths Mo)",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${formatRate(ltcgRatePct)}% over ${formatter.formatOverview(state.ltcgExemptionLimit)}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = formatter.format(cg.equityLtcg),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (cg.equityLtcg >= 0) finColors.income else finColors.expense
                    )
                    Text(
                        text = "Tax: ${formatter.format(cg.ltcgTax)}",
                        fontSize = 11.sp,
                        color = finColors.expense
                    )
                }
            }

            // Exemption utilization pill
            if (cg.equityLtcg > 0) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isIndiaProfile) {
                            "Sec 112A Annual Exemption Utilized"
                        } else {
                            "Annual LTCG Exemption Utilized"
                        },
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${formatter.format(cg.exemptLtcg)} / ${formatter.format(state.ltcgExemptionLimit)}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = finColors.income
                    )
                }
            }

            if (cg.stclSetOffAgainstLtcg > 0.0 ||
                cg.priorYearStclUsed > 0.0 ||
                cg.priorYearLtclUsed > 0.0 ||
                cg.carryForwardStcl > 0.0 ||
                cg.carryForwardLtcgLoss > 0.0
            ) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "LOSS SET-OFF & CARRY-FORWARD",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                if (cg.stclSetOffAgainstLtcg > 0.0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "STCL Set-Off vs LTCG",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            formatter.format(cg.stclSetOffAgainstLtcg),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = finColors.income
                        )
                    }
                }
                if (cg.priorYearStclUsed > 0.0 || cg.priorYearLtclUsed > 0.0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Prior-Year Loss Absorbed",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            formatter.format(cg.priorYearStclUsed + cg.priorYearLtclUsed),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = finColors.income
                        )
                    }
                }
                if (cg.carryForwardStcl > 0.0 || cg.carryForwardLtcgLoss > 0.0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Unabsorbed Loss to Carry Forward",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "STCL ${formatter.format(cg.carryForwardStcl)} • LTCL ${
                                formatter.format(
                                    cg.carryForwardLtcgLoss
                                )
                            }",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = finColors.walletBlue
                        )
                    }
                }
            }
        }
    }
}
