package com.fidluc.moneymanager.feature.investments.capitalassets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.fidluc.moneymanager.data.database.model.AssetBookValueTuple
import com.fidluc.moneymanager.data.database.model.AssetCategory
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography

/**
 * Capitalized Asset Card matching the sleek design system architecture.
 *
 * Invariants:
 * - Replaces arbitrary random placeholder icons with clean AccountAvatar (letter initials).
 * - Compact L1-cache friendly layout with zero emojis.
 * - Clear amortization progress bar (Net Book Value vs Purchase Cost).
 * - Action triggers: `+ Service / Repair`, `Liquidate`, and drilldown affordance.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CapitalizedAssetCard(
    asset: AssetBookValueTuple,
    onLogMaintenanceClick: () -> Unit = {},
    onViewMaintenanceHistoryClick: () -> Unit = {},
    onLiquidateClick: () -> Unit = {},
    onEditClick: (() -> Unit)? = null
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    val categoryLabel = when (asset.category) {
        AssetCategory.REAL_ESTATE -> "Real Estate"
        AssetCategory.GOLD -> "Bullion / Gold"
        AssetCategory.ELECTRONICS -> "Electronics"
        AssetCategory.VEHICLE -> "Vehicle"
        AssetCategory.OTHER -> "Other Asset"
    }

    FinanceCard(
        onClick = onViewMaintenanceHistoryClick,
        contentPadding = 14.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            // Row 1: Account Avatar + Name & Subtitle on Left | Net Book Value on Right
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
                        name = asset.name,
                        size = 38.dp
                    )

                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            text = asset.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = formatter.titleMaxLines,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(2.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            itemVerticalAlignment = Alignment.CenterVertically
                        ) {
                            val isGoldCategory = asset.category == AssetCategory.GOLD
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = if (isGoldCategory) finColors.goldContainer else MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = categoryLabel,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    color = if (isGoldCategory) finColors.onGoldContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(
                                        horizontal = 5.dp,
                                        vertical = 1.5.dp
                                    )
                                )
                            }

                            if (asset.quantity > 1.0 || asset.unit != "UNITS") {
                                Text(
                                    text = "• ${formatter.formatQuantity(asset.quantity)} ${asset.unit}${if (asset.purity.isNotBlank()) " (${asset.purity})" else ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp,
                                    maxLines = formatter.subtitleMaxLines,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                val isMarketValued =
                    asset.category == AssetCategory.GOLD || asset.category == AssetCategory.REAL_ESTATE
                val effectiveRate =
                    if (asset.currentMarketRate > 0.0) asset.currentMarketRate else asset.unitPrice
                val displayValue =
                    if (isMarketValued && effectiveRate > 0.0 && asset.quantity > 0.0) {
                        asset.quantity * effectiveRate
                    } else {
                        asset.netBookValue
                    }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatter.formatOverview(displayValue),
                        style = MaterialTheme.financialTypography.medium,
                        fontWeight = FontWeight.Bold,
                        color = finColors.gold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isMarketValued && effectiveRate > 0.0 && asset.quantity > 0.0) {
                            "Market Value"
                        } else {
                            "Net Book Value"
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!asset.includeInNetWorth) {
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = finColors.expense.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = "Excluded from Net Worth",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = finColors.expense,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
            Spacer(modifier = Modifier.height(8.dp))

            // Row 2: Cost & Amortization Progress (if depreciating asset)
            val hasDepreciation = asset.purchaseCost > 0.0 && asset.accumulatedDepreciation > 0.0
            if (hasDepreciation) {
                val valueRatio =
                    (asset.netBookValue / asset.purchaseCost).toFloat().coerceIn(0f, 1f)
                val valuePct = (valueRatio * 100.0).toInt()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Cost: ${formatter.formatOverview(asset.purchaseCost)}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "$valuePct% Book Value",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = finColors.gold
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                LinearProgressIndicator(
                    progress = { valueRatio },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = finColors.gold,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val amortizedDisplay =
                        formatter.formatNegativeOverview(asset.accumulatedDepreciation)
                    Text(
                        text = "Amortized: $amortizedDisplay",
                        style = MaterialTheme.typography.labelSmall,
                        color = finColors.expense,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (asset.lifetimeMaintenanceCost > 0.0) {
                        Text(
                            text = "Repairs: ${formatter.formatOverview(asset.lifetimeMaintenanceCost)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = finColors.walletBlue,
                            fontSize = 11.sp
                        )
                    }
                }
            } else {
                // Non-depreciating asset (e.g. Bullion or Real Estate with 0 depreciation)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Purchase Cost: ${formatter.formatOverview(asset.purchaseCost)}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (asset.lifetimeMaintenanceCost > 0.0) {
                        Text(
                            text = "Repairs: ${formatter.formatOverview(asset.lifetimeMaintenanceCost)}",
                            fontSize = 11.sp,
                            color = finColors.walletBlue
                        )
                    } else {
                        Text(
                            text = "Capital Asset",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Row 3: Action Buttons [+ Service] [Liquidate] [History]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onLogMaintenanceClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = finColors.walletBlue.copy(alpha = 0.15f),
                        contentColor = finColors.walletBlue
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 44.dp)
                        .weight(1f),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Service",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = onLiquidateClick,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 44.dp)
                        .weight(1f),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Liquidate",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (onEditClick != null) {
                    Surface(
                        onClick = onEditClick,
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Edit Asset",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Surface(
                    onClick = onViewMaintenanceHistoryClick,
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "View History",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}
