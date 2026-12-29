package com.fidluc.moneymanager.feature.investments.trading.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.components.rememberCurrencyVisualTransformation
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.NumericInputGrouping
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.ui.theme.financialColors

@Composable
internal fun RecordTradeChargesCard(
    finalTotalCharges: Double,
    showChargesBreakdown: Boolean,
    onToggleBreakdown: () -> Unit,
    customBrokerageText: String,
    onBrokerageChange: (String) -> Unit,
    customSttText: String,
    onSttChange: (String) -> Unit,
    customStampDutyText: String,
    onStampDutyChange: (String) -> Unit,
    customExchangeText: String,
    onExchangeChange: (String) -> Unit,
    customGstText: String,
    onGstChange: (String) -> Unit,
    customDpChargesText: String,
    onDpChargesChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onToggleBreakdown)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        text = "Auto-Calculated Taxes & Fees",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Standard friction: STT, Stamp Duty, GST",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = formatter.format(finalTotalCharges),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = finColors.expense,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = if (showChargesBreakdown) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            AnimatedVisibility(visible = showChargesBreakdown) {
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(color = DividerDefaults.color.copy(alpha = 0.5f))
                    val currencyVisualTransformation = rememberCurrencyVisualTransformation()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MoneyManagerTextField(
                            value = customBrokerageText,
                            onValueChange = {
                                onBrokerageChange(
                                    NumericInputGrouping.sanitizeDecimalInput(
                                        it,
                                        maxDecimals = 2
                                    )
                                )
                            },
                            label = "Brokerage",
                            placeholder = "0.00",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            visualTransformation = currencyVisualTransformation,
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        MoneyManagerTextField(
                            value = customSttText,
                            onValueChange = {
                                onSttChange(
                                    NumericInputGrouping.sanitizeDecimalInput(
                                        it,
                                        maxDecimals = 2
                                    )
                                )
                            },
                            label = "STT",
                            placeholder = "0.00",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            visualTransformation = currencyVisualTransformation,
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MoneyManagerTextField(
                            value = customStampDutyText,
                            onValueChange = {
                                onStampDutyChange(
                                    NumericInputGrouping.sanitizeDecimalInput(
                                        it,
                                        maxDecimals = 2
                                    )
                                )
                            },
                            label = "Stamp Duty",
                            placeholder = "0.00",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            visualTransformation = currencyVisualTransformation,
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        MoneyManagerTextField(
                            value = customExchangeText,
                            onValueChange = {
                                onExchangeChange(
                                    NumericInputGrouping.sanitizeDecimalInput(
                                        it,
                                        maxDecimals = 2
                                    )
                                )
                            },
                            label = "Exchange + SEBI",
                            placeholder = "0.00",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            visualTransformation = currencyVisualTransformation,
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MoneyManagerTextField(
                            value = customGstText,
                            onValueChange = {
                                onGstChange(
                                    NumericInputGrouping.sanitizeDecimalInput(
                                        it,
                                        maxDecimals = 2
                                    )
                                )
                            },
                            label = "GST (18%)",
                            placeholder = "0.00",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            visualTransformation = currencyVisualTransformation,
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        MoneyManagerTextField(
                            value = customDpChargesText,
                            onValueChange = {
                                onDpChargesChange(
                                    NumericInputGrouping.sanitizeDecimalInput(
                                        it,
                                        maxDecimals = 2
                                    )
                                )
                            },
                            label = "DP Charges",
                            placeholder = "0.00",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            visualTransformation = currencyVisualTransformation,
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun RecordTradeSinkingFundSection(
    physicalAssets: List<AssetHoldingEntity>,
    selectedSinkingFundAssetId: Long?,
    onSelectAssetId: (Long?) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "Earmark for Sinking Fund Replacement (Optional)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Link this investment to fund replacement of a capitalized asset",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedSinkingFundAssetId == null,
                    onClick = { onSelectAssetId(null) },
                    label = {
                        Text(
                            text = "None (General)",
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
                physicalAssets.forEach { asset ->
                    FilterChip(
                        selected = selectedSinkingFundAssetId == asset.id,
                        onClick = { onSelectAssetId(asset.id) },
                        label = {
                            Text(
                                text = "${asset.assetName} (Sinking Fund)",
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }
        }
    }
}
