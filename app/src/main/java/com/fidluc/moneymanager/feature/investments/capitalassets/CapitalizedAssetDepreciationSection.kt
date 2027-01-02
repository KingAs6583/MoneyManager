package com.fidluc.moneymanager.feature.investments.capitalassets

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.components.rememberCurrencyVisualTransformation
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.NumericInputGrouping
import com.fidluc.moneymanager.core.utils.SinkingFundCalculator
import com.fidluc.moneymanager.data.database.model.DepreciationMethod
import com.fidluc.moneymanager.ui.theme.financialColors

private val PRESET_LIFESPANS = listOf(
    "6 Mos" to (0 to 6),
    "1 Yr" to (1 to 0),
    "2 Yrs" to (2 to 0),
    "3 Yrs" to (3 to 0),
    "5 Yrs" to (5 to 0),
    "7 Yrs" to (7 to 0),
    "10 Yrs" to (10 to 0),
    "15 Yrs" to (15 to 0),
    "20 Yrs" to (20 to 0)
)

private val DEPRECIATION_METHOD_OPTIONS = listOf(
    DepreciationMethod.STRAIGHT_LINE to "Straight Line (SLM)",
    DepreciationMethod.SINKING_FUND to "Sinking Fund (SIP Hedge)",
    DepreciationMethod.REDUCING_BALANCE to "Reducing Balance",
    DepreciationMethod.ANNUITY to "Annuity Method (TCO)"
)

private data class SinkingFundPreview(
    val slmDeposit: Double,
    val sfmDeposit: Double,
    val marketCompoundingGain: Double
)

private data class AnnuityTcoPreview(
    val monthlyDep: Double,
    val monthlyOppCost: Double,
    val trueCost: Double
)

@Composable
internal fun CapitalizedAssetDepreciationSection(
    costText: String,
    yearsText: String,
    onYearsChange: (String) -> Unit,
    monthsText: String,
    onMonthsChange: (String) -> Unit,
    salvageText: String,
    onSalvageChange: (String) -> Unit,
    effectiveUsefulLifeMonths: Int,
    selectedDepreciationMethod: DepreciationMethod,
    onDepreciationMethodChange: (DepreciationMethod) -> Unit,
    expectedReturnRateText: String,
    onExpectedReturnRateChange: (String) -> Unit,
    opportunityCostRateText: String,
    onOpportunityCostRateChange: (String) -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "Amortization Period & Depreciation",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            InfoIconButton(
                topic = HelpTopic.CAPITALIZED_ASSET_DEPRECIATION,
                compact = true
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val currentY = remember(yearsText) { yearsText.toIntOrNull() ?: 0 }
            val currentM = remember(monthsText) { monthsText.toIntOrNull() ?: 0 }
            val currentTotal = (currentY * 12) + currentM

            PRESET_LIFESPANS.forEach { (label, span) ->
                val (presetY, presetM) = span
                val presetTotal = (presetY * 12) + presetM
                FilterChip(
                    selected = currentTotal == presetTotal && currentTotal > 0,
                    onClick = {
                        onYearsChange(if (presetY > 0) presetY.toString() else "")
                        onMonthsChange(if (presetM > 0) presetM.toString() else "")
                    },
                    label = {
                        Text(
                            text = label,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MoneyManagerTextField(
                value = yearsText,
                onValueChange = { onYearsChange(it.filter { ch -> ch.isDigit() }) },
                label = "Years",
                placeholder = "3",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )

            MoneyManagerTextField(
                value = monthsText,
                onValueChange = { onMonthsChange(it.filter { ch -> ch.isDigit() }) },
                label = "Months",
                placeholder = "0",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        val inputY = remember(yearsText) { yearsText.toIntOrNull() ?: 0 }
        val inputM = remember(monthsText) { monthsText.toIntOrNull() ?: 0 }
        val totalDisplayMonths = (inputY * 12) + inputM

        Text(
            text = if (totalDisplayMonths > 0) {
                buildString {
                    append("Amortization: $totalDisplayMonths months")
                    val parts = mutableListOf<String>()
                    if (inputY > 0) parts.add("$inputY yr${if (inputY > 1) "s" else ""}")
                    if (inputM > 0) parts.add("$inputM mo${if (inputM > 1) "s" else ""}")
                    if (parts.isNotEmpty()) append(" (${parts.joinToString(" ")})")
                }
            } else {
                "Amortization: 36 months (Default)"
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (totalDisplayMonths > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    MoneyManagerTextField(
        value = salvageText,
        onValueChange = {
            onSalvageChange(NumericInputGrouping.sanitizeDecimalInput(it, maxDecimals = 2))
        },
        label = "Salvage / Scrap Value (${formatter.currencySymbol}) (Optional)",
        placeholder = "e.g. 0",
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        visualTransformation = rememberCurrencyVisualTransformation(),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Depreciation & Replacement Method",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DEPRECIATION_METHOD_OPTIONS.forEach { (method, label) ->
                FilterChip(
                    selected = selectedDepreciationMethod == method,
                    onClick = { onDepreciationMethodChange(method) },
                    label = {
                        Text(
                            text = label,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
            }
        }
    }

    if (selectedDepreciationMethod == DepreciationMethod.SINKING_FUND) {
        val (slmDeposit, sfmDeposit, marketCompoundingGain) = remember(
            costText,
            salvageText,
            effectiveUsefulLifeMonths,
            expectedReturnRateText
        ) {
            val cost = FinancialMathUtils.parseDecimalInput(costText) ?: 0.0
            val salvage = FinancialMathUtils.parseDecimalInput(salvageText) ?: 0.0
            val returnRate = FinancialMathUtils.parseDecimalInput(expectedReturnRateText) ?: 12.0
            val slm =
                if (effectiveUsefulLifeMonths > 0) (cost - salvage) / effectiveUsefulLifeMonths else 0.0
            val sfm = SinkingFundCalculator.calculateMonthlySinkingDeposit(
                cost = cost,
                salvage = salvage,
                usefulLifeMonths = effectiveUsefulLifeMonths,
                annualReturnPercent = returnRate
            )
            val totalInvested = sfm * effectiveUsefulLifeMonths
            SinkingFundPreview(slm, sfm, (cost - salvage) - totalInvested)
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MoneyManagerTextField(
                value = expectedReturnRateText,
                onValueChange = {
                    onExpectedReturnRateChange(
                        NumericInputGrouping.sanitizeDecimalInput(it, maxDecimals = 2)
                    )
                },
                label = "Expected SIP Return Rate (% p.a.)",
                placeholder = "e.g. 12.0",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = finColors.walletBlue.copy(alpha = 0.10f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "Sinking Fund SIP Hedging Engine",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = finColors.walletBlue
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Instead of losing ${formatter.format(slmDeposit)}/mo to passive depreciation, invest ${
                            formatter.format(
                                sfmDeposit
                            )
                        }/mo in an equity/MF SIP.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Market compounding pays the remaining ${
                            formatter.format(
                                marketCompoundingGain.coerceAtLeast(0.0)
                            )
                        } to accumulate replacement cost!",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = finColors.income
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Note: Ledger depreciation posts equal monthly straight-line entries; the SIP figure above is replacement guidance.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (selectedDepreciationMethod == DepreciationMethod.ANNUITY) {
        val (monthlyDep, monthlyOppCost, trueCost) = remember(
            costText,
            salvageText,
            effectiveUsefulLifeMonths,
            opportunityCostRateText
        ) {
            val cost = FinancialMathUtils.parseDecimalInput(costText) ?: 0.0
            val salvage = FinancialMathUtils.parseDecimalInput(salvageText) ?: 0.0
            val oppRate = FinancialMathUtils.parseDecimalInput(opportunityCostRateText) ?: 6.0
            val dep =
                if (effectiveUsefulLifeMonths > 0) (cost - salvage) / effectiveUsefulLifeMonths else 0.0
            val (opp, total) = SinkingFundCalculator.calculateTrueCostOfOwnership(
                currentBookValue = cost,
                monthlyDepreciation = dep,
                annualOpportunityRate = oppRate
            )
            AnnuityTcoPreview(dep, opp, total)
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MoneyManagerTextField(
                value = opportunityCostRateText,
                onValueChange = {
                    onOpportunityCostRateChange(
                        NumericInputGrouping.sanitizeDecimalInput(it, maxDecimals = 2)
                    )
                },
                label = "Capital Opportunity Rate (% p.a.)",
                placeholder = "e.g. 6.0",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "True Cost of Ownership (Annuity Method)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Monthly Depreciation: ${formatter.format(monthlyDep)} + Opportunity Cost: ${
                            formatter.format(
                                monthlyOppCost
                            )
                        }",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "True Economic Cost: ${formatter.format(trueCost)} / month",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = finColors.expense
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Note: Ledger depreciation posts equal monthly straight-line entries; opportunity cost is TCO guidance.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
