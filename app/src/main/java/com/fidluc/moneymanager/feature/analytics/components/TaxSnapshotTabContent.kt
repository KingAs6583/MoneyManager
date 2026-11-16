package com.fidluc.moneymanager.feature.analytics.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.FinanceCard
import com.fidluc.moneymanager.core.ui.components.SectionHeader
import com.fidluc.moneymanager.core.ui.components.StatCard
import com.fidluc.moneymanager.core.ui.icons.ReceiptLong
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.feature.analytics.StatsTaxSnapshotUiState
import com.fidluc.moneymanager.ui.theme.financialColors
import java.util.Locale

/**
 * Tax Snapshot Tab Content.
 * Inline executive overview of fiscal year capital gains, prepaid tax credits (TDS + Advance Tax), and net liability.
 * Features:
 * - Fiscal Year Elapsed Runway Progress
 * - 2x2 Metric Grid: STCG, LTCG, TDS Withheld, Advance Tax Paid
 * - Compliance Health & Net Calculation Card (Gross Tax - TDS - Advance Tax = Net Payable / Refund)
 * - Deep Navigation link to full Tax & P&L Hub
 */
@Composable
fun TaxSnapshotTabContent(
    modifier: Modifier = Modifier,
    state: StatsTaxSnapshotUiState,
    onNavigateToTaxAndPnl: () -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = screenListContentPadding(hasFab = false),
        modifier = modifier.fillMaxSize()
    ) {
        // 1. Fiscal Year Timeline Header & Progress
        item(key = "tax_fy_progress") {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, finColors.gold.copy(alpha = 0.3f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "STATUTORY FISCAL TIMELINE",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = finColors.gold,
                                letterSpacing = 1.sp
                            )
                            Text(
                                text = state.fiscalYearLabel.ifBlank { "Current Fiscal Year" },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Text(
                            text = String.format(
                                Locale.US,
                                "%.0f%% Elapsed",
                                state.fiscalYearProgressPct * 100f
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = finColors.gold
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    LinearProgressIndicator(
                        progress = { state.fiscalYearProgressPct.coerceIn(0f, 1f) },
                        color = finColors.gold,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
            }
        }

        // 2. Capital Gains & Prepaid Tax Grid Header
        item(key = "tax_metrics_header") {
            SectionHeader(
                title = "Realized Gains & Prepaid Taxes",
                badgeText = "Statutory Credits",
                badgeColor = finColors.gold
            )
        }

        // 3. 2x2 Metric Grid: STCG, LTCG, TDS Withheld, Advance Tax Paid
        item(key = "tax_metrics_row1") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                val stcgPrefix = if (state.stcgRealized > 0.0) "+" else ""
                val stcgColor =
                    if (state.stcgRealized >= 0.0) finColors.income else finColors.expense

                StatCard(
                    title = "STCG Realized",
                    value = "$stcgPrefix${formatter.formatOverview(state.stcgRealized)}",
                    unit = "Equity (20% rate)",
                    containerColor = stcgColor.copy(alpha = 0.12f),
                    contentColor = stcgColor,
                    modifier = Modifier.weight(1f)
                )

                val ltcgPrefix = if (state.ltcgRealized > 0.0) "+" else ""
                val ltcgColor =
                    if (state.ltcgRealized >= 0.0) finColors.income else finColors.expense

                StatCard(
                    title = "LTCG Realized",
                    value = "$ltcgPrefix${formatter.formatOverview(state.ltcgRealized)}",
                    unit = "Equity (12.5% rate)",
                    containerColor = ltcgColor.copy(alpha = 0.12f),
                    contentColor = ltcgColor,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item(key = "tax_metrics_row2") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                StatCard(
                    title = "TDS Withheld",
                    value = formatter.formatOverview(state.tdsWithheld),
                    unit = "Income & Dividends",
                    containerColor = finColors.income.copy(alpha = 0.12f),
                    contentColor = finColors.income,
                    modifier = Modifier.weight(1f)
                )

                StatCard(
                    title = "Advance Tax Paid",
                    value = formatter.formatOverview(state.advanceTaxPaid),
                    unit = "Challan 280",
                    containerColor = finColors.walletBlue.copy(alpha = 0.12f),
                    contentColor = finColors.walletBlue,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 4. Compliance & Net Due Alert Card (Full Deduction Formula)
        item(key = "tax_compliance_card") {
            val isRefund = state.isRefundDue
            val hasPayable = !isRefund && state.netPayableOrRefund > 0.0
            val cardColor = when {
                isRefund -> finColors.income.copy(alpha = 0.08f)
                hasPayable -> finColors.expense.copy(alpha = 0.08f)
                else -> finColors.income.copy(alpha = 0.08f)
            }
            val borderColor = when {
                isRefund -> finColors.income.copy(alpha = 0.35f)
                hasPayable -> finColors.expense.copy(alpha = 0.35f)
                else -> finColors.income.copy(alpha = 0.35f)
            }
            val accentColor = when {
                isRefund -> finColors.income
                hasPayable -> finColors.expense
                else -> finColors.income
            }

            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = cardColor),
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = when {
                                    isRefund -> "TAX REFUND DUE"
                                    hasPayable -> "NET TAX PAYABLE"
                                    else -> "ALL TAXES COVERED"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = accentColor,
                                letterSpacing = 1.sp
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = formatter.formatOverview(state.netPayableOrRefund),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Black,
                                color = accentColor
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

                    // Explicit Deduction Equation: Gross Liability - TDS - Advance Tax
                    Text(
                        text = "Gross Tax ${formatter.formatOverview(state.estimatedTaxLiability)} − TDS ${
                            formatter.formatOverview(
                                state.tdsWithheld
                            )
                        } − Advance Tax ${formatter.formatOverview(state.advanceTaxPaid)}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    val advisory = when {
                        isRefund -> "Prepaid tax credits exceed estimated liability by ${
                            formatter.formatOverview(
                                state.netPayableOrRefund
                            )
                        }. You can claim this refund upon filing your annual ITR."

                        hasPayable -> "Net outstanding tax liability of ${
                            formatter.formatOverview(
                                state.netPayableOrRefund
                            )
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

        // 5. Deep Navigation Card to Full Tax & P&L Hub
        item(key = "tax_full_details_action") {
            FinanceCard(
                onClick = onNavigateToTaxAndPnl,
                containerColor = finColors.gold.copy(alpha = 0.06f),
                borderColor = finColors.gold.copy(alpha = 0.25f),
                contentPadding = 14.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        SectionHeader(
                            title = "Full Taxation & P&L Statement",
                            badgeText = "Complete Assessment",
                            badgeColor = finColors.gold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Inspect New vs Old Regime slab comparison, Chapter VI-A deductions, quarterly advance tax milestones, and audit reports.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Icon(
                        imageVector = Icons.Outlined.ReceiptLong,
                        contentDescription = "Open Full Tax Hub",
                        tint = finColors.gold
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(72.dp)) }
    }
}
