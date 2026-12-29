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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.CalculatorBottomSheet
import com.fidluc.moneymanager.core.ui.components.MoneyManagerModalBottomSheet
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.components.rememberCurrencyVisualTransformation
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.icons.Calculate
import com.fidluc.moneymanager.core.ui.privacy.FinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.NumericInputGrouping
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.InterestCalculationType
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography
import java.util.Locale

/**
 * Modular sub-component for Principal amount, interest calculations, tenure, and collateral asset linking.
 */
@OptIn(ExperimentalMaterial3Api::class)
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
    modifier: Modifier = Modifier,
    interestType: InterestCalculationType = InterestCalculationType.REDUCING,
    onInterestTypeChange: (InterestCalculationType) -> Unit = {},
    effectiveReducingApr: Double = 0.0,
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
    isDirectToSeller: Boolean = false,
    onCreateFinancedAsset: (() -> Unit)? = null
) {
    val finColors = MaterialTheme.financialColors
    val parsedAmount = remember(amountText) { amountText.toDoubleOrNull() ?: 0.0 }
    val parsedDueDay = remember(paymentDueDayText) { paymentDueDayText.toIntOrNull() ?: 5 }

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
                        "Opening Principal (Optional, ${formatter.currencySymbol})"

                    !isEditMode && isOpeningBalance ->
                        "Opening Balance (Optional, ${formatter.currencySymbol})"

                    else -> "Principal Amount (${formatter.currencySymbol})"
                }
                var showPrincipalCalc by remember { mutableStateOf(false) }
                val currencyVisualTransformation = rememberCurrencyVisualTransformation()
                MoneyManagerTextField(
                    value = amountText,
                    onValueChange = {
                        onAmountChange(
                            NumericInputGrouping.sanitizeDecimalInput(
                                it,
                                maxDecimals = 2
                            )
                        )
                    },
                    readOnly = isEditMode,
                    label = principalLabel,
                    placeholder = "0.00",
                    trailingIcon = if (!isEditMode) {
                        {
                            IconButton(onClick = { showPrincipalCalc = true }) {
                                Icon(
                                    imageVector = Icons.Filled.Calculate,
                                    contentDescription = "Open Calculator",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    visualTransformation = currencyVisualTransformation,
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
                if (showPrincipalCalc) {
                    CalculatorBottomSheet(
                        initialExpression = amountText,
                        currencySymbol = formatter.currencySymbol,
                        onDismiss = { showPrincipalCalc = false },
                        onApply = { evaluated, _ ->
                            if (evaluated.isFinite() && evaluated >= 0.0) {
                                onAmountChange(FinancialMathUtils.formatEditableAmount(evaluated))
                            }
                            showPrincipalCalc = false
                        }
                    )
                }

                if (!isEditMode && isOpeningBalance && parsedAmount > 0.0) {
                    Spacer(modifier = Modifier.height(12.dp))
                    MoneyManagerTextField(
                        value = remainingAmountText,
                        onValueChange = {
                            onRemainingAmountChange(
                                NumericInputGrouping.sanitizeDecimalInput(
                                    it,
                                    maxDecimals = 2
                                )
                            )
                        },
                        label = "Remaining Balance Today (${formatter.currencySymbol})",
                        placeholder = "Leave blank if full amount remaining",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        visualTransformation = currencyVisualTransformation,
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

                if (debtType == DebtType.FORMAL_LOAN) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Interest Calculation Method",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                        InfoIconButton(
                            topic = HelpTopic.LOAN_INTEREST_TYPE,
                            compact = true
                        )
                    }
                    val methodOptions = androidx.compose.runtime.remember {
                        listOf(
                            InterestCalculationType.REDUCING to "Reducing Balance",
                            InterestCalculationType.FLAT to "Flat Rate"
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        methodOptions.forEach { (type, label) ->
                            val selected = interestType == type
                            FilterChip(
                                selected = selected,
                                onClick = { onInterestTypeChange(type) },
                                label = {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = finColors.walletBlue.copy(alpha = 0.16f),
                                    selectedLabelColor = finColors.walletBlue
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (interestType == InterestCalculationType.FLAT && effectiveReducingApr > 0.0) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = finColors.walletBlue.copy(alpha = 0.10f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Effective Reducing APR: ~${
                                    String.format(
                                        Locale.US,
                                        "%.2f",
                                        effectiveReducingApr
                                    )
                                }% p.a.",
                                style = MaterialTheme.typography.bodySmall,
                                color = finColors.walletBlue,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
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

                    if (!isEditMode && isOpeningBalance && parsedAmount > 0.0) {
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
                        onValueChange = {
                            onEmiChange(
                                NumericInputGrouping.sanitizeDecimalInput(
                                    it,
                                    maxDecimals = 2
                                )
                            )
                        },
                        label = "Monthly EMI (${formatter.currencySymbol})",
                        placeholder = if (liveCalculatedEmi > 0.0) formatter.format(
                            liveCalculatedEmi
                        ) else "0.00",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        visualTransformation = rememberCurrencyVisualTransformation(),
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
                                    text = "Due on ${parsedDueDay}th each mo",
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

        // Collateral Capital Asset Link (Always available for Bank Loans, defaults to Unsecured)
        if (debtType == DebtType.FORMAL_LOAN) {
            var isCollateralEnabled by remember { mutableStateOf(selectedAssetId != null) }
            var showAssetPickerSheet by remember { mutableStateOf(false) }

            LaunchedEffect(selectedAssetId, isDirectToSeller) {
                if (selectedAssetId != null || isDirectToSeller) {
                    isCollateralEnabled = true
                }
            }

            val selectedAsset = remember(selectedAssetId, activeAssets) {
                activeAssets.firstOrNull { it.id == selectedAssetId }
            }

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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "COLLATERAL / SECURITY",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                letterSpacing = 1.sp
                            )
                            Text(
                                text = if (isCollateralEnabled) {
                                    "Secured by a capitalized physical asset"
                                } else {
                                    "Unsecured loan (no collateral linked)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isCollateralEnabled,
                            onCheckedChange = { enabled ->
                                isCollateralEnabled = enabled
                                if (!enabled) {
                                    onAssetSelect(null)
                                }
                            }
                        )
                    }

                    if (isCollateralEnabled) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { showAssetPickerSheet = true }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = selectedAsset?.assetName
                                            ?: "Select Collateral Asset",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selectedAsset != null) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                    if (selectedAsset != null) {
                                        Text(
                                            text = "${selectedAsset.category.name} • ${
                                                formatter.formatOverview(
                                                    selectedAsset.purchaseCost
                                                )
                                            }",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Select collateral asset",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (onCreateFinancedAsset != null) {
                            TextButton(
                                onClick = onCreateFinancedAsset,
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    tint = finColors.walletBlue
                                )
                                Text(
                                    text = "Create Financed Asset",
                                    color = finColors.walletBlue,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(start = 6.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (showAssetPickerSheet) {
                MoneyManagerModalBottomSheet(
                    onDismissRequest = { showAssetPickerSheet = false }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Select Collateral Asset",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (activeAssets.isEmpty()) {
                            Text(
                                text = "No capitalized physical assets found yet. Add an asset (such as Home, Vehicle, or Gold) to link it as collateral or finance it directly.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 360.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(activeAssets, key = { it.id }) { asset ->
                                    val isSelected = selectedAssetId == asset.id
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isSelected) {
                                            finColors.walletBlue.copy(alpha = 0.14f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                onAssetSelect(asset.id)
                                                showAssetPickerSheet = false
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = asset.assetName,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = "${asset.category.name} • ${
                                                        formatter.formatOverview(
                                                            asset.purchaseCost
                                                        )
                                                    }",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (isSelected) {
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = "Selected",
                                                    tint = finColors.walletBlue
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        HorizontalDivider()
                        if (onCreateFinancedAsset != null) {
                            TextButton(
                                onClick = {
                                    showAssetPickerSheet = false
                                    onCreateFinancedAsset()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    tint = finColors.walletBlue
                                )
                                Text(
                                    text = "Create Financed Asset",
                                    color = finColors.walletBlue,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(start = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
