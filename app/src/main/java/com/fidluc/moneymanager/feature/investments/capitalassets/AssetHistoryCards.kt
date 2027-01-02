package com.fidluc.moneymanager.feature.investments.capitalassets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.LoadingActionButton
import com.fidluc.moneymanager.core.ui.components.MoneyManagerModalBottomSheet
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.components.rememberCurrencyVisualTransformation
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.NumericInputGrouping
import com.fidluc.moneymanager.core.utils.SinkingFundCalculator
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.model.SinkingFundBasketSummaryTuple
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography

@Composable
internal fun AssetHistoryValuationCard(
    assetEntity: AssetHoldingEntity?,
    isMarketValuedAsset: Boolean,
    isGoldAsset: Boolean,
    isRealEstateAsset: Boolean,
    netBookValue: Double,
    purchaseCost: Double,
    accumulatedDeprec: Double,
    onUpdateRateClick: () -> Unit,
    helpTopic: HelpTopic? = null
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            if (isMarketValuedAsset && assetEntity != null) {
                val effectiveRate =
                    if (assetEntity.currentMarketRate > 0.0) assetEntity.currentMarketRate else assetEntity.unitPrice
                val marketValue = if (effectiveRate > 0.0 && assetEntity.quantity > 0.0) {
                    assetEntity.quantity * effectiveRate
                } else {
                    purchaseCost
                }
                val totalOutlay = purchaseCost + assetEntity.frictionalCost
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (isRealEstateAsset) "Current Market Value" else "Current Resale Value",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (helpTopic != null) {
                                InfoIconButton(topic = helpTopic, compact = true)
                            }
                        }
                        Text(
                            text = formatter.formatExact(marketValue),
                            style = MaterialTheme.financialTypography.large,
                            fontWeight = FontWeight.Bold,
                            color = if (isGoldAsset) finColors.gold else MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${formatter.formatQuantity(assetEntity.quantity)} ${assetEntity.unit}${if (assetEntity.purity.isNotBlank()) " • ${assetEntity.purity}" else ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "Total Outlay: ${formatter.formatOverview(totalOutlay)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Sunk Charges: ${formatter.formatOverview(assetEntity.frictionalCost)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = finColors.expense
                        )
                        TextButton(onClick = onUpdateRateClick) {
                            Text("Update Rate", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Current Net Book Value",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (helpTopic != null) {
                                InfoIconButton(topic = helpTopic, compact = true)
                            }
                        }
                        Text(
                            text = formatter.formatOverview(netBookValue),
                            style = MaterialTheme.financialTypography.large,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "Original Cost",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatter.formatOverview(purchaseCost),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val amortDisplay = formatter.formatNegativeOverview(accumulatedDeprec)
                        Text(
                            text = "Amort: $amortDisplay",
                            style = MaterialTheme.typography.labelSmall,
                            color = finColors.expense,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun AssetSinkingFundBasketCard(
    assetEntity: AssetHoldingEntity?,
    purchaseCost: Double,
    remainingMonths: Int,
    sinkingFundBasket: SinkingFundBasketSummaryTuple
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    val targetCost =
        (assetEntity?.purchaseCost ?: purchaseCost) - (assetEntity?.salvageValue ?: 0.0)
    val returnRate = assetEntity?.expectedReturnRate ?: 12.0
    val remainingDeficit = (targetCost - sinkingFundBasket.totalCurrentValue).coerceAtLeast(0.0)
    val rebalancedSip = remember(remainingDeficit, remainingMonths, returnRate) {
        SinkingFundCalculator.calculateDynamicRebalancedDeposit(
            remainingDeficit = remainingDeficit,
            remainingMonths = remainingMonths,
            annualReturnPercent = returnRate
        )
    }
    val fundedRatio = if (targetCost > 0.0) {
        (sinkingFundBasket.totalCurrentValue / targetCost).toFloat().coerceIn(0f, 1f)
    } else 0f
    val fundedPct = (fundedRatio * 100).toInt()

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = finColors.walletBlue.copy(alpha = 0.08f)),
        border = BorderStroke(1.dp, finColors.walletBlue.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Sinking Fund Replacement Basket",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = finColors.walletBlue,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Equity hedge offsetting asset depreciation",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val hasTargetCost = targetCost > 0.0
                val isFullyFunded = hasTargetCost && remainingDeficit <= 0.0
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = when {
                        !hasTargetCost -> MaterialTheme.colorScheme.surfaceVariant
                        isFullyFunded -> finColors.income.copy(alpha = 0.2f)
                        else -> finColors.walletBlue.copy(alpha = 0.2f)
                    }
                ) {
                    Text(
                        text = when {
                            !hasTargetCost -> "NO TARGET COST"
                            isFullyFunded -> "100% FUNDED"
                            else -> "$fundedPct% FUNDED"
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = when {
                            !hasTargetCost -> MaterialTheme.colorScheme.onSurfaceVariant
                            isFullyFunded -> finColors.income
                            else -> finColors.walletBlue
                        },
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            LinearProgressIndicator(
                progress = { fundedRatio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = finColors.walletBlue,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Current: ${formatter.formatOverview(sinkingFundBasket.totalCurrentValue)} / ${
                        formatter.formatOverview(
                            targetCost
                        )
                    }",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (remainingDeficit <= 0.0) {
                    Text(
                        "Target Achieved",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = finColors.income
                    )
                } else {
                    Text(
                        "Next SIP: ${formatter.format(rebalancedSip)}/mo",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (sinkingFundBasket.holdingCount > 0) {
                Spacer(modifier = Modifier.height(4.dp))
                val pnlDisplay =
                    formatter.formatSignedOverview(sinkingFundBasket.totalUnrealizedPnl)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${sinkingFundBasket.holdingCount} earmarked position(s)",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Gain: $pnlDisplay",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (sinkingFundBasket.totalUnrealizedPnl >= 0.0) finColors.income else finColors.expense,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun UpdateAssetRateBottomSheet(
    assetEntity: AssetHoldingEntity,
    isRealEstateAsset: Boolean,
    isSaving: Boolean = false,
    onDismiss: () -> Unit,
    onSaveRate: (Double) -> Unit
) {
    // S6-17: Initialize once per asset so background emissions do not overwrite active typing.
    var rateInput by rememberSaveable(assetEntity.id) {
        mutableStateOf(
            when {
                assetEntity.currentMarketRate > 0.0 ->
                    FinancialMathUtils.formatEditableRate(assetEntity.currentMarketRate)

                assetEntity.unitPrice > 0.0 ->
                    FinancialMathUtils.formatEditableRate(assetEntity.unitPrice)
                else -> ""
            }
        )
    }
    var errorMessage by rememberSaveable(assetEntity.id) { mutableStateOf<String?>(null) }

    MoneyManagerModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Update Market Rate",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (isRealEstateAsset) {
                    "Enter current price per ${assetEntity.unit.lowercase()}."
                } else {
                    "Enter current price per ${assetEntity.unit.lowercase()} (${assetEntity.purity.ifBlank { "Bullion" }})."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            MoneyManagerTextField(
                value = rateInput,
                onValueChange = {
                    rateInput = NumericInputGrouping.sanitizeDecimalInput(it, maxDecimals = 4)
                    errorMessage = null
                },
                label = "Rate per ${assetEntity.unit}",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                visualTransformation = rememberCurrencyVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            errorMessage?.let { msg ->
                Text(
                    text = msg,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium
                )
            }
            LoadingActionButton(
                text = "Save Rate",
                isLoading = isSaving,
                onClick = {
                    val parsed = FinancialMathUtils.parseDecimalInput(rateInput)
                    if (parsed == null || !parsed.isFinite() || parsed <= 0.0) {
                        errorMessage = "Enter a valid market rate greater than 0."
                    } else {
                        errorMessage = null
                        onSaveRate(parsed)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
