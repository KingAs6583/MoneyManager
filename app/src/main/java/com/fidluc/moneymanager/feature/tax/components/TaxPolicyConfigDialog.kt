package com.fidluc.moneymanager.feature.tax.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.MoneyManagerAlertDialog
import com.fidluc.moneymanager.core.ui.components.MoneyManagerDialogDefaults
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.domain.tax.TaxPolicyConfig

@Composable
fun TaxPolicyConfigDialog(
    currentConfig: TaxPolicyConfig,
    onConfirm: (TaxPolicyConfig) -> Unit,
    onResetToDefaults: () -> Unit,
    onDismiss: () -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val symbol = formatter.currencySymbol

    var ltcgExemption by remember { mutableStateOf(currentConfig.ltcgExemptionLimit.toString()) }
    var stcgRatePercent by remember { mutableStateOf((currentConfig.stcgRate * 100.0).toString()) }
    var ltcgRatePercent by remember { mutableStateOf((currentConfig.ltcgRate * 100.0).toString()) }
    var newRegimeStdDeduction by remember { mutableStateOf(currentConfig.newRegimeStandardDeduction.toString()) }
    var oldRegimeStdDeduction by remember { mutableStateOf(currentConfig.oldRegimeStandardDeduction.toString()) }
    var rebate87AIncomeLimit by remember { mutableStateOf(currentConfig.newRegimeRebate87AIncomeLimit.toString()) }
    var advanceTaxThreshold by remember { mutableStateOf(currentConfig.advanceTaxThreshold.toString()) }
    var cap80C by remember { mutableStateOf(currentConfig.cap80C.toString()) }
    var cap80D by remember { mutableStateOf(currentConfig.cap80D.toString()) }
    var cap80CCD1B by remember { mutableStateOf(currentConfig.cap80CCD1B.toString()) }
    var cap24b by remember { mutableStateOf(currentConfig.cap24b.toString()) }
    var cap80TTA by remember { mutableStateOf(currentConfig.cap80TTA.toString()) }

    MoneyManagerAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Tax Policy & Statutory Limits",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Configure statutory limits and rates to stay aligned when Union Budgets or tax policies change.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    text = "CAPITAL GAINS & EXEMPTIONS",
                    style = MaterialTheme.typography.labelSmall,
                    letterSpacing = 1.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                OutlinedTextField(
                    value = ltcgExemption,
                    onValueChange = { ltcgExemption = it },
                    label = { Text("Sec 112A Annual LTCG Exemption ($symbol)") },
                    placeholder = { Text("125000") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = stcgRatePercent,
                        onValueChange = { stcgRatePercent = it },
                        label = { Text("STCG Rate (%)") },
                        placeholder = { Text("20") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = ltcgRatePercent,
                        onValueChange = { ltcgRatePercent = it },
                        label = { Text("LTCG Rate (%)") },
                        placeholder = { Text("12.5") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "STANDARD DEDUCTIONS & SLABS",
                    style = MaterialTheme.typography.labelSmall,
                    letterSpacing = 1.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                OutlinedTextField(
                    value = newRegimeStdDeduction,
                    onValueChange = { newRegimeStdDeduction = it },
                    label = { Text("New Regime Standard Deduction ($symbol)") },
                    placeholder = { Text("75000") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = oldRegimeStdDeduction,
                    onValueChange = { oldRegimeStdDeduction = it },
                    label = { Text("Old Regime Standard Deduction ($symbol)") },
                    placeholder = { Text("50000") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = rebate87AIncomeLimit,
                    onValueChange = { rebate87AIncomeLimit = it },
                    label = { Text("Sec 87A Zero-Tax Income Limit ($symbol)") },
                    placeholder = { Text("700000") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = advanceTaxThreshold,
                    onValueChange = { advanceTaxThreshold = it },
                    label = { Text("Advance Tax Liability Threshold ($symbol)") },
                    placeholder = { Text("10000") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(6.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "CHAPTER VI-A DEDUCTION STATUTORY CAPS",
                    style = MaterialTheme.typography.labelSmall,
                    letterSpacing = 1.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                OutlinedTextField(
                    value = cap80C,
                    onValueChange = { cap80C = it },
                    label = { Text("Section 80C Ceiling ($symbol)") },
                    placeholder = { Text("150000") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = cap80D,
                    onValueChange = { cap80D = it },
                    label = { Text("Section 80D Ceiling ($symbol)") },
                    placeholder = { Text("75000") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = cap80CCD1B,
                    onValueChange = { cap80CCD1B = it },
                    label = { Text("Section 80CCD(1B) NPS Ceiling ($symbol)") },
                    placeholder = { Text("50000") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = cap24b,
                    onValueChange = { cap24b = it },
                    label = { Text("Section 24(b) Home Loan Ceiling ($symbol)") },
                    placeholder = { Text("200000") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = cap80TTA,
                    onValueChange = { cap80TTA = it },
                    label = { Text("Section 80TTA Savings Ceiling ($symbol)") },
                    placeholder = { Text("10000") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val sanitize: (String, Double) -> Double = { text, fallback ->
                        text.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: fallback
                    }
                    val parsedConfig = TaxPolicyConfig(
                        ltcgExemptionLimit = sanitize(
                            ltcgExemption,
                            currentConfig.ltcgExemptionLimit
                        ),
                        stcgRate = sanitize(
                            stcgRatePercent,
                            currentConfig.stcgRate * 100.0
                        ) / 100.0,
                        ltcgRate = sanitize(
                            ltcgRatePercent,
                            currentConfig.ltcgRate * 100.0
                        ) / 100.0,
                        newRegimeStandardDeduction = sanitize(
                            newRegimeStdDeduction,
                            currentConfig.newRegimeStandardDeduction
                        ),
                        oldRegimeStandardDeduction = sanitize(
                            oldRegimeStdDeduction,
                            currentConfig.oldRegimeStandardDeduction
                        ),
                        newRegimeRebate87AIncomeLimit = sanitize(
                            rebate87AIncomeLimit,
                            currentConfig.newRegimeRebate87AIncomeLimit
                        ),
                        advanceTaxThreshold = sanitize(
                            advanceTaxThreshold,
                            currentConfig.advanceTaxThreshold
                        ),
                        cap80C = sanitize(cap80C, currentConfig.cap80C),
                        cap80D = sanitize(cap80D, currentConfig.cap80D),
                        cap80CCD1B = sanitize(cap80CCD1B, currentConfig.cap80CCD1B),
                        cap24b = sanitize(cap24b, currentConfig.cap24b),
                        cap80TTA = sanitize(cap80TTA, currentConfig.cap80TTA)
                    )
                    onConfirm(parsedConfig)
                },
                shape = MoneyManagerDialogDefaults.ButtonShape,
                colors = MoneyManagerDialogDefaults.confirmButtonColors()
            ) {
                Text("Save Policy", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onResetToDefaults) {
                    Text("Reset Defaults", color = MaterialTheme.colorScheme.primary)
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    )
}
