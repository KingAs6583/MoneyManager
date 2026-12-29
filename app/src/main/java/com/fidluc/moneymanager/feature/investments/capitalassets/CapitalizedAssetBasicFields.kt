package com.fidluc.moneymanager.feature.investments.capitalassets

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.components.rememberCurrencyVisualTransformation
import com.fidluc.moneymanager.core.ui.icons.Calculate
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.NumericInputGrouping
import com.fidluc.moneymanager.data.database.model.AssetCategory
import com.fidluc.moneymanager.ui.theme.financialColors

private data class InitialValuationPreview(
    val cost: Double,
    val quantity: Double,
    val ratePerUnit: Double
)

@Composable
internal fun CapitalizedAssetCategorySection(
    selectedCategory: AssetCategory?,
    onCategorySelected: (AssetCategory) -> Unit
) {
    val finColors = MaterialTheme.financialColors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Asset Category",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(AssetCategory.entries, key = { it.name }) { category ->
                FilterChip(
                    selected = category == selectedCategory,
                    onClick = { onCategorySelected(category) },
                    label = { Text(category.name.replace("_", " ")) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = if (category == AssetCategory.GOLD) finColors.goldContainer
                        else MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = if (category == AssetCategory.GOLD) finColors.onGoldContainer
                        else MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CapitalizedAssetIdentityFields(
    name: String,
    onNameChange: (String) -> Unit,
    costText: String,
    onCostChange: (String) -> Unit,
    isEditMode: Boolean,
    canEditCost: Boolean,
    canEditPurchaseDate: Boolean = true,
    purchaseTimestamp: Long,
    onOpenDatePicker: () -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val isCostReadOnly = isEditMode && !canEditCost

    MoneyManagerTextField(
        value = name,
        onValueChange = onNameChange,
        label = "Asset Name",
        placeholder = "e.g. Laptop, Gold, Property",
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    var showCostCalculator by remember { mutableStateOf(false) }
    val currencyVisualTransformation = rememberCurrencyVisualTransformation()
    MoneyManagerTextField(
        value = costText,
        onValueChange = {
            if (!isCostReadOnly) {
                onCostChange(NumericInputGrouping.sanitizeDecimalInput(it, maxDecimals = 2))
            }
        },
        readOnly = isCostReadOnly,
        label = "Purchase Cost (${formatter.currencySymbol})",
        trailingIcon = if (!isCostReadOnly) {
            {
                IconButton(onClick = { showCostCalculator = true }) {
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
        singleLine = true,
        supportingText = if (isCostReadOnly) {
            {
                Text(
                    "Purchase cost is locked because depreciation, disposal, or split financing entries exist.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else null,
        modifier = Modifier.fillMaxWidth()
    )
    if (showCostCalculator) {
        CalculatorBottomSheet(
            initialExpression = costText,
            currencySymbol = formatter.currencySymbol,
            onDismiss = { showCostCalculator = false },
            onApply = { evaluated, _ ->
                if (evaluated.isFinite() && evaluated >= 0.0) {
                    onCostChange(FinancialMathUtils.formatEditableAmount(evaluated))
                }
                showCostCalculator = false
            }
        )
    }

    val isDateEditable = !isEditMode || canEditPurchaseDate
    OutlinedCard(
        onClick = { if (isDateEditable) onOpenDatePicker() },
        enabled = isDateEditable,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (isDateEditable) "Purchase Date" else "Purchase Date (Locked)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = DateUtils.formatDate(purchaseTimestamp, LocalDateFormat.current),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isDateEditable) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!isDateEditable) {
                    Text(
                        text = "Locked because depreciation entries have been posted",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Icon(
                imageVector = Icons.Default.DateRange,
                contentDescription = if (isDateEditable) "Select Purchase Date" else "Purchase Date locked",
                tint = if (isDateEditable) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            )
        }
    }
}

@Composable
internal fun CapitalizedAssetNonDepreciatingBanner(
    selectedCategory: AssetCategory,
    costText: String,
    quantityText: String,
    unitText: String
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val valuation = remember(costText, quantityText) {
        val c = costText.toDoubleOrNull() ?: 0.0
        val q = quantityText.toDoubleOrNull() ?: 1.0
        InitialValuationPreview(c, q, if (q > 0) c / q else 0.0)
    }
    val isGold = selectedCategory == AssetCategory.GOLD

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = if (isGold) {
                "Bullion & Precious Metals do not depreciate (The Gold Rule)."
            } else {
                "Real Estate & Land do not depreciate automatically. Update market rate anytime from Asset History."
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (isGold) finColors.gold else MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold
        )
        if (valuation.cost > 0.0 && valuation.quantity > 0.0) {
            Text(
                text = "Initial Valuation: ${formatter.format(valuation.ratePerUnit)} / $unitText",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun CapitalizedAssetQuantitySection(
    showQuantityDetails: Boolean,
    onToggleShowQuantityDetails: () -> Unit,
    quantityText: String,
    onQuantityChange: (String) -> Unit,
    unitText: String,
    onUnitChange: (String) -> Unit,
    purityText: String,
    onPurityChange: (String) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggleShowQuantityDetails)
            .padding(vertical = 4.dp)
    ) {
        Text(
            text = if (showQuantityDetails) "- Hide Quantity & Unit Details" else "+ Add Quantity, Unit & Purity",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
    }

    AnimatedVisibility(visible = showQuantityDetails) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MoneyManagerTextField(
                    value = quantityText,
                    onValueChange = {
                        onQuantityChange(
                            NumericInputGrouping.sanitizeDecimalInput(
                                it,
                                maxDecimals = 4
                            )
                        )
                    },
                    label = "Quantity",
                    placeholder = "1.0",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    visualTransformation = rememberCurrencyVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                MoneyManagerTextField(
                    value = unitText,
                    onValueChange = onUnitChange,
                    label = "Unit",
                    placeholder = "Grams / Sq.Ft / Units",
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            MoneyManagerTextField(
                value = purityText,
                onValueChange = onPurityChange,
                label = "Purity / Grade (Optional)",
                placeholder = "e.g. 24K Gold / 999 Fine",
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
