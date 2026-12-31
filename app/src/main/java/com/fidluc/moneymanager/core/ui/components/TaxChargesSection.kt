package com.fidluc.moneymanager.core.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.NumericInputGrouping
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlin.math.round

/**
 * Expandable Tax & Making Charges Accordion for transaction forms.
 * Enables quick GST/VAT slab selection (0%, 5%, 12%, 18%, 28%) or TDS rates and custom making charge/fee or PF inputs.
 * Conforms to The Gold Rule: separates pure asset capitalization from frictional expense fees.
 */
private val TAX_RATE_INPUT_REGEX = Regex("""^\d*\.?\d{0,2}$""")
private val INCOME_TAX_SLABS = listOf(0.0, 5.0, 10.0, 20.0, 30.0)
private val EXPENSE_GST_SLABS = listOf(0.0, 5.0, 12.0, 18.0, 28.0)

@Composable
fun TaxChargesSection(
    baseAmount: Double,
    onChargesChanged: (taxAmount: Double, frictionalCost: Double, grossTotal: Double) -> Unit,
    modifier: Modifier = Modifier,
    currencySymbol: String = "₹",
    initiallyExpanded: Boolean = false,
    isIncomeMode: Boolean = false,
    initialTaxAmount: Double = 0.0,
    initialFrictionalCost: Double = 0.0
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    var isExpanded by remember { mutableStateOf(initiallyExpanded || initialTaxAmount > 0.0 || initialFrictionalCost > 0.0) }
    var selectedGstSlab by remember { mutableStateOf<Double?>(null) }
    var customTaxInput by remember { mutableStateOf("") }
    var makingChargesInput by remember { mutableStateOf("") }
    var fallbackFixedTaxAmount by remember { mutableDoubleStateOf(0.0) }

    val slabs = if (isIncomeMode) INCOME_TAX_SLABS else EXPENSE_GST_SLABS

    // Prefill edit values if present
    LaunchedEffect(initialTaxAmount, initialFrictionalCost, baseAmount) {
        if (initialFrictionalCost > 0.0 && makingChargesInput.isBlank()) {
            makingChargesInput = if (initialFrictionalCost % 1.0 == 0.0) {
                initialFrictionalCost.toLong().toString()
            } else {
                initialFrictionalCost.toString()
            }
        }
        if (initialTaxAmount > 0.0 && selectedGstSlab == null && customTaxInput.isBlank()) {
            if (baseAmount > 0.0) {
                val derivedRate = round((initialTaxAmount / baseAmount) * 100.0 * 100.0) / 100.0
                val matchedSlab = slabs.firstOrNull { kotlin.math.abs(it - derivedRate) < 0.05 }
                if (matchedSlab != null) {
                    selectedGstSlab = matchedSlab
                } else {
                    customTaxInput = if (derivedRate % 1.0 == 0.0) derivedRate.toLong()
                        .toString() else derivedRate.toString()
                }
                fallbackFixedTaxAmount = 0.0
            } else {
                // Keep exact currency fallback until baseAmount > 0.0 arrives instead of
                // stuffing a currency amount into the percentage input field.
                fallbackFixedTaxAmount = round(initialTaxAmount * 100.0) / 100.0
            }
        }
        if (initialTaxAmount > 0.0 || initialFrictionalCost > 0.0) {
            isExpanded = true
        }
    }

    val activeTaxAmount =
        remember(baseAmount, selectedGstSlab, customTaxInput, fallbackFixedTaxAmount) {
            val taxRate =
                selectedGstSlab ?: FinancialMathUtils.parseDecimalInput(customTaxInput) ?: 0.0
            when {
                baseAmount > 0.0 && taxRate > 0.0 -> round(baseAmount * (taxRate / 100.0) * 100.0) / 100.0
                selectedGstSlab == null && customTaxInput.isBlank() && fallbackFixedTaxAmount > 0.0 -> fallbackFixedTaxAmount
                else -> 0.0
            }
        }

    val activeFrictionalCost = remember(makingChargesInput) {
        FinancialMathUtils.parseDecimalInput(makingChargesInput)?.let { round(it * 100.0) / 100.0 }
            ?: 0.0
    }

    val grossTotal = remember(baseAmount, activeTaxAmount, activeFrictionalCost, isIncomeMode) {
        if (isIncomeMode) {
            round((baseAmount - activeTaxAmount - activeFrictionalCost) * 100.0) / 100.0
        } else {
            round((baseAmount + activeTaxAmount + activeFrictionalCost) * 100.0) / 100.0
        }
    }

    var lastEmittedTax by remember { mutableDoubleStateOf(-1.0) }
    var lastEmittedFriction by remember { mutableDoubleStateOf(-1.0) }
    var lastEmittedGross by remember { mutableDoubleStateOf(-1.0) }

    LaunchedEffect(activeTaxAmount, activeFrictionalCost, grossTotal) {
        if (activeTaxAmount != lastEmittedTax || activeFrictionalCost != lastEmittedFriction || grossTotal != lastEmittedGross) {
            lastEmittedTax = activeTaxAmount
            lastEmittedFriction = activeFrictionalCost
            lastEmittedGross = grossTotal
            onChargesChanged(activeTaxAmount, activeFrictionalCost, grossTotal)
        }
    }

    val finColors = MaterialTheme.financialColors
    val activeColor = if (isIncomeMode) finColors.income else finColors.expense

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header Row (Clickable to toggle accordion)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isExpanded = !isExpanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (isIncomeMode) "Paycheck Tax (TDS)" else "Tax & Fees",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        InfoIconButton(
                            topic = HelpTopic.TAX_CHARGES,
                            compact = true
                        )
                    }
                    Text(
                        text = if (activeTaxAmount > 0 || activeFrictionalCost > 0) {
                            if (isIncomeMode) {
                                "- ${formatter.format(activeTaxAmount + activeFrictionalCost)} deducted"
                            } else {
                                "+ ${formatter.format(activeTaxAmount + activeFrictionalCost)} extra"
                            }
                        } else {
                            if (isIncomeMode) "Optional TDS" else "Optional tax & fees"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (activeTaxAmount > 0 || activeFrictionalCost > 0) {
                            activeColor
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (activeTaxAmount > 0.0 || activeFrictionalCost > 0.0) {
                        TextButton(
                            onClick = {
                                selectedGstSlab = null
                                customTaxInput = ""
                                makingChargesInput = ""
                                fallbackFixedTaxAmount = 0.0
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                "Clear",
                                color = finColors.rose,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isExpanded) activeColor.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = if (isExpanded) "Hide" else "Add",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isExpanded) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // Slab / Custom tax section label
                    Text(
                        text = if (isIncomeMode) "TDS Rate" else "Tax / GST Rate",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (slab in slabs) {
                            val isSelected = selectedGstSlab == slab
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    fallbackFixedTaxAmount = 0.0
                                    if (isSelected) {
                                        selectedGstSlab = null
                                    } else {
                                        selectedGstSlab = slab
                                        customTaxInput = ""
                                    }
                                },
                                label = {
                                    Text(text = "${slab.toInt()}%")
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = activeColor.copy(alpha = 0.2f),
                                    selectedLabelColor = activeColor,
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }

                    // Custom Tax Rate Field with Trailing X Clear Button
                    OutlinedTextField(
                        value = customTaxInput,
                        onValueChange = { input ->
                            if (input.isEmpty() || input.matches(TAX_RATE_INPUT_REGEX)) {
                                val parsed = FinancialMathUtils.parseDecimalInput(input)
                                if (parsed == null || parsed <= 100.0) {
                                    fallbackFixedTaxAmount = 0.0
                                    customTaxInput = input
                                    if (input.isNotBlank()) {
                                        selectedGstSlab = null
                                    }
                                }
                            }
                        },
                        trailingIcon = {
                            if (customTaxInput.isNotBlank()) {
                                IconButton(onClick = { customTaxInput = "" }) {
                                    Icon(
                                        imageVector = Icons.Default.Clear,
                                        contentDescription = "Clear Custom Rate",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Custom Rate (%)") },
                        placeholder = { Text(if (isIncomeMode) "e.g. 10" else "e.g. 18") },
                        suffix = { Text("%") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp)
                    )

                    // Independent Fee / Making Charges Input (also shown in income mode as editable PF / Retirals / Deductions)
                    OutlinedTextField(
                        value = makingChargesInput,
                        onValueChange = { input ->
                            makingChargesInput =
                                NumericInputGrouping.sanitizeDecimalInput(input, maxDecimals = 2)
                        },
                        trailingIcon = {
                            if (makingChargesInput.isNotBlank()) {
                                IconButton(onClick = { makingChargesInput = "" }) {
                                    Icon(
                                        imageVector = Icons.Default.Clear,
                                        contentDescription = if (isIncomeMode) "Clear Deduction" else "Clear Fee",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = {
                            Text(
                                if (isIncomeMode) "PF / Retirals / Deductions" else "Fee / Making Charges (Optional)"
                            )
                        },
                        placeholder = { Text(if (isIncomeMode) "e.g. 1800" else "e.g. 250") },
                        prefix = { Text(currencySymbol) },
                        supportingText = {
                            Text(
                                if (isIncomeMode) {
                                    "Optional fixed deductions withheld from this paycheck."
                                } else {
                                    "Posted to Banking Charges when a tax account is selected and tax is positive; otherwise tracked in this expense category. Use Journal for custom split legs."
                                }
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        visualTransformation = rememberCurrencyVisualTransformation(),
                        shape = RoundedCornerShape(12.dp)
                    )

                    // Live Cost Breakdown Summary
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (isIncomeMode) "Gross Paycheck:" else "Base Amount:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formatter.format(baseAmount),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            if (activeTaxAmount > 0.0) {
                                val taxLabelRate = when {
                                    selectedGstSlab != null -> "${selectedGstSlab!!.toInt()}%"
                                    customTaxInput.isNotBlank() -> "$customTaxInput%"
                                    else -> "Fixed"
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (isIncomeMode) "TDS ($taxLabelRate):" else "Tax ($taxLabelRate):",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = if (isIncomeMode) {
                                            "- ${formatter.format(activeTaxAmount)}"
                                        } else {
                                            "+ ${formatter.format(activeTaxAmount)}"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }

                            if (activeFrictionalCost > 0.0) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (isIncomeMode) "PF / Retirals:" else "Making / Fees:",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = if (isIncomeMode) {
                                            "- ${formatter.format(activeFrictionalCost)}"
                                        } else {
                                            "+ ${formatter.format(activeFrictionalCost)}"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }

                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 4.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isIncomeMode) "Net Deposited:" else "Grand Total:",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = formatter.format(grossTotal),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isIncomeMode && grossTotal < 0.0) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        activeColor
                                    }
                                )
                            }

                            if (isIncomeMode && grossTotal < 0.0) {
                                Text(
                                    text = "Deductions exceed gross paycheck amount.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
