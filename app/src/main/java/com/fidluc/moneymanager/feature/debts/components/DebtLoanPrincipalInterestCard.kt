package com.fidluc.moneymanager.feature.debts.components

import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.privacy.FinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography

/**
 * Modular sub-component for Principal amount, interest calculations, tenure, and collateral asset linking.
 */
@Composable
fun DebtLoanPrincipalInterestCard(
    amountText: String,
    onAmountChange: (String) -> Unit,
    amountError: String?,
    remainingAmountText: String,
    onRemainingAmountChange: (String) -> Unit,
    remainingAmountError: String?,
    isEditMode: Boolean,
    isOpeningBalance: Boolean,
    debtType: DebtType,
    interestRateText: String,
    onInterestRateChange: (String) -> Unit,
    tenureMonthsText: String,
    onTenureMonthsChange: (String) -> Unit,
    paymentDueDayText: String,
    onPaymentDueDayChange: (String) -> Unit,
    emiText: String,
    onEmiChange: (String) -> Unit,
    isEmiManuallyEdited: Boolean,
    onResetAutoEmi: () -> Unit,
    liveCalculatedEmi: Double,
    activeAssets: List<AssetHoldingEntity>,
    selectedAssetId: Long?,
    onAssetSelect: (Long?) -> Unit,
    formatter: FinancialPrivacyFormatter,
    modifier: Modifier = Modifier
) {
    val finColors = MaterialTheme.financialColors

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Principal Amount Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                    RoundedCornerShape(16.dp)
                )
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                val principalLabel = when {
                    !isEditMode && isOpeningBalance && debtType == DebtType.FORMAL_LOAN ->
                        "Original Principal (${formatter.currencySymbol})"

                    !isEditMode && isOpeningBalance ->
                        "Original Amount (${formatter.currencySymbol})"

                    else -> "Principal Amount (${formatter.currencySymbol})"
                }
                MoneyManagerTextField(
                    value = amountText,
                    onValueChange = onAmountChange,
                    readOnly = isEditMode,
                    label = principalLabel,
                    placeholder = "0.00",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = amountError != null,
                    supportingText = if (isEditMode) {
                        {
                            Text(
                                "Principal is locked to maintain double-entry balance.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        amountError?.let { { Text(it, color = finColors.coral) } }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                if (!isEditMode && isOpeningBalance) {
                    Spacer(modifier = Modifier.height(12.dp))
                    MoneyManagerTextField(
                        value = remainingAmountText,
                        onValueChange = onRemainingAmountChange,
                        label = "Remaining Balance Today (${formatter.currencySymbol})",
                        placeholder = "Leave blank if full amount remaining",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        isError = remainingAmountError != null,
                        supportingText = remainingAmountError?.let {
                            {
                                Text(
                                    it,
                                    color = finColors.coral
                                )
                            }
                        } ?: {
                            Text(
                                "Sets your current balance & repayment progress without touching bank accounts.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                MoneyManagerTextField(
                    value = interestRateText,
                    onValueChange = onInterestRateChange,
                    label = "Annual Interest Rate (% p.a. optional)",
                    placeholder = "0.0 (Leave blank for 0%)",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Bank Loan Tenure & EMI Calculator
        if (debtType == DebtType.FORMAL_LOAN) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                        RoundedCornerShape(16.dp)
                    )
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "TENURE & MONTHLY EMI",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MoneyManagerTextField(
                            value = tenureMonthsText,
                            onValueChange = onTenureMonthsChange,
                            label = if (!isEditMode && isOpeningBalance) "Remaining Months" else "Tenure (Months)",
                            placeholder = "36",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )

                        MoneyManagerTextField(
                            value = paymentDueDayText,
                            onValueChange = onPaymentDueDayChange,
                            label = "Due Day of Month",
                            placeholder = "5",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            12 to "1 Yr",
                            24 to "2 Yrs",
                            36 to "3 Yrs",
                            60 to "5 Yrs",
                            120 to "10 Yrs",
                            240 to "20 Yrs"
                        ).forEach { (months, label) ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.clickable { onTenureMonthsChange(months.toString()) }
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    if (!isEditMode && isOpeningBalance) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Enter your current remaining balance and remaining months so EMI and payoff tracking match your bank.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    MoneyManagerTextField(
                        value = emiText,
                        onValueChange = onEmiChange,
                        label = "Monthly EMI (${formatter.currencySymbol})",
                        placeholder = if (liveCalculatedEmi > 0.0) formatter.format(
                            liveCalculatedEmi
                        ) else "0.00",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = finColors.walletBlue.copy(alpha = 0.12f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = if (isEmiManuallyEdited) "Formula Estimate" else "Auto-Calculated EMI",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formatter.format(liveCalculatedEmi),
                                    style = MaterialTheme.financialTypography.medium,
                                    fontWeight = FontWeight.Bold,
                                    color = finColors.walletBlue
                                )
                            }
                            if (isEmiManuallyEdited && liveCalculatedEmi > 0.0) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = finColors.walletBlue.copy(alpha = 0.16f),
                                    modifier = Modifier.clickable(onClick = onResetAutoEmi)
                                ) {
                                    Text(
                                        text = "Use Auto",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = finColors.walletBlue,
                                        modifier = Modifier.padding(
                                            horizontal = 10.dp,
                                            vertical = 6.dp
                                        )
                                    )
                                }
                            } else if (paymentDueDayText.isNotBlank()) {
                                Text(
                                    text = "Due on ${paymentDueDayText.toIntOrNull() ?: 5}th each mo",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Collateral Capital Asset Link
        if (debtType == DebtType.FORMAL_LOAN && activeAssets.isNotEmpty()) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                        RoundedCornerShape(16.dp)
                    )
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "COLLATERAL ASSET (OPTIONAL)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val isNoneSelected = selectedAssetId == null
                        FilterChip(
                            selected = isNoneSelected,
                            onClick = { onAssetSelect(null) },
                            label = {
                                Text(
                                    text = "None (Unsecured)",
                                    fontSize = 11.sp,
                                    fontWeight = if (isNoneSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = finColors.walletBlue,
                                selectedLabelColor = Color.White
                            )
                        )

                        activeAssets.forEach { asset ->
                            val isSelected = selectedAssetId == asset.id
                            FilterChip(
                                selected = isSelected,
                                onClick = { onAssetSelect(asset.id) },
                                label = {
                                    Text(
                                        text = asset.assetName,
                                        fontSize = 11.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                leadingIcon = if (isSelected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = finColors.walletBlue,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}
