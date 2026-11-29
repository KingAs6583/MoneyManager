package com.fidluc.moneymanager.feature.analytics.components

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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.privacy.FinancialPrivacyFormatter
import com.fidluc.moneymanager.feature.analytics.StatsTaxSnapshotUiState
import com.fidluc.moneymanager.ui.theme.financialColors

@Composable
internal fun TaxComplianceCard(
    state: StatsTaxSnapshotUiState,
    formatter: FinancialPrivacyFormatter
) {
    val finColors = MaterialTheme.financialColors
    val isRefund = state.isRefundDue
    val hasPayable = !isRefund && state.netPayableOrRefund > 0.0
    val accentColor = if (hasPayable) finColors.expense else finColors.income

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = accentColor.copy(alpha = 0.08f)),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Text(
                        text = when {
                            isRefund -> "TAX REFUND DUE"
                            hasPayable -> "NET TAX PAYABLE"
                            else -> "ALL TAXES COVERED"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = accentColor,
                        letterSpacing = 1.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = formatter.formatOverview(state.netPayableOrRefund),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                        color = accentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accentColor.copy(alpha = 0.15f)
                ) {
                    Text(
                        text = when {
                            isRefund -> "Credit Surplus"
                            hasPayable -> "Pending Due"
                            else -> "Fully Balanced"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                thickness = 0.75.dp
            )
            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "Gross Tax ${formatter.formatOverview(state.estimatedTaxLiability)} - TDS ${
                    formatter.formatOverview(state.tdsWithheld)
                } - Advance Tax ${formatter.formatOverview(state.advanceTaxPaid)}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(4.dp))

            val advisory = when {
                isRefund -> "Prepaid tax credits exceed estimated liability by ${
                    formatter.formatOverview(state.netPayableOrRefund)
                }. You can claim this refund upon filing your annual ITR."

                hasPayable -> "Net outstanding tax liability of ${
                    formatter.formatOverview(state.netPayableOrRefund)
                } remains. Pay via Challan 280 before quarterly statutory deadlines to avoid interest."

                else -> "All estimated capital gains taxes are fully covered by recorded advance tax deposits and TDS credits."
            }

            Text(
                text = advisory,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
