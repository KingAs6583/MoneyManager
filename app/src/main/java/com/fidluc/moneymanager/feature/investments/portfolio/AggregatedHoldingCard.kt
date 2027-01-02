package com.fidluc.moneymanager.feature.investments.portfolio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.FixedIncomeCalculator
import com.fidluc.moneymanager.core.utils.formatFixedSigned
import com.fidluc.moneymanager.data.database.model.AggregatedHolding
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlin.math.abs

/**
 * Minimalist, high-performance holding card for modern portfolio tracking.
 * Shows clean 2-line scrip summary with zero clutter; supports Fixed Deposit and Bond badges,
 * live accrued interest, and 1-tap liquidation / maturity settlement.
 */
@Composable
fun AggregatedHoldingCard(
    modifier: Modifier = Modifier,
    holding: AggregatedHolding,
    onClick: () -> Unit = {},
    onLiquidateClick: ((AggregatedHolding) -> Unit)? = null,
    onUpdatePriceClick: ((AggregatedHolding) -> Unit)? = null,
    onBuyMoreClick: ((AggregatedHolding) -> Unit)? = null
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val isNeutral = abs(holding.unrealizedPnl) <= 0.005
    val isPositive = holding.unrealizedPnl > 0.005
    val pnlColor = when {
        isNeutral -> MaterialTheme.colorScheme.onSurfaceVariant
        isPositive -> finColors.income
        else -> finColors.expense
    }

    val qtyStr = formatter.formatQuantity(holding.totalQuantity)
    val returnPctStr = if (abs(holding.returnPercentage) <= 0.005) {
        "0.00%"
    } else {
        "${formatFixedSigned(holding.returnPercentage, 2)}%"
    }

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            // Line 1: Symbol & Badges on Left, Current Market Value on Right
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Text(
                        text = holding.symbol.ifBlank { holding.name },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = formatter.titleMaxLines,
                        overflow = TextOverflow.Ellipsis
                    )
                    val assetBadge = when (holding.assetType.uppercase()) {
                        "ETF" -> "ETF"
                        "CRYPTO" -> "CRYPTO"
                        "MUTUAL_FUND" -> "MF"
                        "SGB" -> "SGB"
                        "BOND" -> "BOND"
                        else -> null
                    }
                    if (assetBadge != null && !holding.isFixedIncome) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = assetBadge,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (holding.isFixedIncome) {
                        Spacer(modifier = Modifier.width(6.dp))
                        val daysToMaturity = holding.maturityDate?.let {
                            FixedIncomeCalculator.calculateDaysToMaturity(
                                System.currentTimeMillis(),
                                it
                            )
                        }
                        val badgeText = when {
                            daysToMaturity != null && daysToMaturity > 0L -> "${holding.interestRate}% | ${daysToMaturity}d"
                            daysToMaturity != null && daysToMaturity <= 0L -> "${holding.interestRate}% | Matured"
                            holding.interestRate > 0.0 -> "${holding.interestRate}%"
                            else -> holding.assetType.replace("_", " ")
                        }
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = finColors.gold.copy(alpha = 0.15f)
                        ) {
                            Text(
                                text = badgeText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = finColors.gold,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (holding.isSinkingFundEarmarked) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = finColors.walletBlue.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = "SINKING FUND",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = finColors.walletBlue,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Text(
                    text = formatter.formatOverview(holding.currentMarketValue),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Line 2: Distinct Fund/Company Name (if different from symbol)
            val hasDistinctName = holding.name.isNotBlank() && !holding.name.equals(
                holding.symbol,
                ignoreCase = true
            )
            if (hasDistinctName) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = holding.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = formatter.subtitleMaxLines,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Line 3: Qty/Avg (or Principal) on Left, Unrealized P&L / Accrued on Right
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val detailsStr = if (holding.isFixedIncome) {
                    val modeTag = if (holding.assetType.equals("BOND", ignoreCase = true)) {
                        "Coupon"
                    } else if (holding.isCumulative) {
                        "Cumulative"
                    } else {
                        "Payout"
                    }
                    "Principal ${formatter.formatOverview(holding.totalInvestedAmount)} • $modeTag"
                } else {
                    "$qtyStr Qty • Avg ${formatter.formatOverview(holding.weightedAveragePrice)}"
                }

                Text(
                    text = detailsStr,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = formatter.subtitleMaxLines,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )

                Spacer(modifier = Modifier.width(12.dp))

                val rightSubtitle = if (holding.isFixedIncome) {
                    val fiPrefix = if (holding.accruedInterest > 0.005) "+" else ""
                    "$fiPrefix${formatter.formatOverview(holding.accruedInterest)} ($returnPctStr)"
                } else {
                    val formattedPnl = when {
                        isNeutral -> formatter.formatOverview(0.0)
                        isPositive -> formatter.formatSignedOverview(holding.unrealizedPnl)
                        else -> formatter.formatOverview(holding.unrealizedPnl)
                    }
                    "$formattedPnl ($returnPctStr)"
                }

                Text(
                    text = rightSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = pnlColor,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Action Row: 1-Tap Liquidation for Fixed Income, or Buy More & Update Price for Holdings
            if (holding.isFixedIncome && onLiquidateClick != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = finColors.walletBlue.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, finColors.walletBlue.copy(alpha = 0.3f)),
                        modifier = Modifier.clickable { onLiquidateClick(holding) }
                    ) {
                        Text(
                            text = "Liquidate / Settle",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = finColors.walletBlue,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            } else if (!holding.isFixedIncome && (onBuyMoreClick != null || onUpdatePriceClick != null)) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onBuyMoreClick != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier.clickable { onBuyMoreClick(holding) }
                        ) {
                            Text(
                                text = "+ Buy More",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    if (onUpdatePriceClick != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                            ),
                            modifier = Modifier.clickable { onUpdatePriceClick(holding) }
                        ) {
                            Text(
                                text = "Update Price",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
