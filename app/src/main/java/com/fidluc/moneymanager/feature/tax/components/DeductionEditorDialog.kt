package com.fidluc.moneymanager.feature.tax.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.domain.tax.TaxDeductions
import com.fidluc.moneymanager.domain.tax.TaxPolicyConfig

@Composable
fun DeductionEditorDialog(
    initialDeductions: TaxDeductions,
    taxPolicyConfig: TaxPolicyConfig = TaxPolicyConfig(),
    onConfirm: (TaxDeductions) -> Unit,
    onResetToAuto: () -> Unit,
    onDismiss: () -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val symbol = formatter.currencySymbol

    var sec80C by remember { mutableStateOf(if (initialDeductions.section80C > 0) initialDeductions.section80C.toString() else "") }
    var sec80D by remember { mutableStateOf(if (initialDeductions.section80D > 0) initialDeductions.section80D.toString() else "") }
    var sec80CCD by remember { mutableStateOf(if (initialDeductions.section80CCD1B > 0) initialDeductions.section80CCD1B.toString() else "") }
    var sec24b by remember { mutableStateOf(if (initialDeductions.section24b > 0) initialDeductions.section24b.toString() else "") }
    var sec80TTA by remember { mutableStateOf(if (initialDeductions.section80TTA > 0) initialDeductions.section80TTA.toString() else "") }
    var priorStcl by remember { mutableStateOf(if (initialDeductions.priorYearStcl > 0) initialDeductions.priorYearStcl.toString() else "") }
    var priorLtcl by remember { mutableStateOf(if (initialDeductions.priorYearLtcl > 0) initialDeductions.priorYearLtcl.toString() else "") }

    MoneyManagerAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Adjust Chapter VI-A Deductions",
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
                    text = "Deductions reduce your taxable income under the Old Tax Regime. Enter eligible investments and expenses.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                val val80C = FinancialMathUtils.parseDecimalInput(sec80C) ?: 0.0
                OutlinedTextField(
                    value = sec80C,
                    onValueChange = { sec80C = it },
                    label = { Text("Section 80C (EPF/PPF/ELSS/LIC) ($symbol)") },
                    placeholder = { Text("Max ${formatter.format(taxPolicyConfig.cap80C)}") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                StatutoryCapBadge(
                    enteredValue = val80C,
                    statutoryCap = taxPolicyConfig.cap80C,
                    formatter = formatter
                )

                val val80D = FinancialMathUtils.parseDecimalInput(sec80D) ?: 0.0
                OutlinedTextField(
                    value = sec80D,
                    onValueChange = { sec80D = it },
                    label = { Text("Section 80D (Health Insurance) ($symbol)") },
                    placeholder = { Text("Max ${formatter.format(taxPolicyConfig.cap80D)}") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                StatutoryCapBadge(
                    enteredValue = val80D,
                    statutoryCap = taxPolicyConfig.cap80D,
                    formatter = formatter
                )

                val val80CCD = FinancialMathUtils.parseDecimalInput(sec80CCD) ?: 0.0
                OutlinedTextField(
                    value = sec80CCD,
                    onValueChange = { sec80CCD = it },
                    label = { Text("Section 80CCD(1B) (NPS) ($symbol)") },
                    placeholder = { Text("Max ${formatter.format(taxPolicyConfig.cap80CCD1B)}") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                StatutoryCapBadge(
                    enteredValue = val80CCD,
                    statutoryCap = taxPolicyConfig.cap80CCD1B,
                    formatter = formatter
                )

                val val24b = FinancialMathUtils.parseDecimalInput(sec24b) ?: 0.0
                OutlinedTextField(
                    value = sec24b,
                    onValueChange = { sec24b = it },
                    label = { Text("Section 24(b) (Home Loan Interest) ($symbol)") },
                    placeholder = { Text("Max ${formatter.format(taxPolicyConfig.cap24b)}") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                StatutoryCapBadge(
                    enteredValue = val24b,
                    statutoryCap = taxPolicyConfig.cap24b,
                    formatter = formatter
                )

                val val80TTA = FinancialMathUtils.parseDecimalInput(sec80TTA) ?: 0.0
                OutlinedTextField(
                    value = sec80TTA,
                    onValueChange = { sec80TTA = it },
                    label = { Text("Section 80TTA (Savings Interest) ($symbol)") },
                    placeholder = { Text("Max ${formatter.format(taxPolicyConfig.cap80TTA)}") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                StatutoryCapBadge(
                    enteredValue = val80TTA,
                    statutoryCap = taxPolicyConfig.cap80TTA,
                    formatter = formatter
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    text = "Prior-Year Carried-Forward Capital Losses",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                OutlinedTextField(
                    value = priorStcl,
                    onValueChange = { priorStcl = it },
                    label = { Text("Carried-Forward STCL ($symbol)") },
                    placeholder = { Text("0.00") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = priorLtcl,
                    onValueChange = { priorLtcl = it },
                    label = { Text("Carried-Forward LTCL ($symbol)") },
                    placeholder = { Text("0.00") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val sanitize: (String) -> Double = { text ->
                        FinancialMathUtils.parseDecimalInput(text)
                            ?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
                    }
                    val updated = TaxDeductions(
                        section80C = sanitize(sec80C),
                        section80D = sanitize(sec80D),
                        section80CCD1B = sanitize(sec80CCD),
                        section24b = sanitize(sec24b),
                        section80TTA = sanitize(sec80TTA),
                        priorYearStcl = sanitize(priorStcl),
                        priorYearLtcl = sanitize(priorLtcl)
                    )
                    onConfirm(updated)
                },
                shape = MoneyManagerDialogDefaults.ButtonShape,
                colors = MoneyManagerDialogDefaults.confirmButtonColors()
            ) {
                Text("Save", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onResetToAuto) {
                    Text("Auto-Detect", color = MaterialTheme.colorScheme.primary)
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    )
}

@Composable
private fun StatutoryCapBadge(
    enteredValue: Double,
    statutoryCap: Double,
    formatter: com.fidluc.moneymanager.core.ui.privacy.FinancialPrivacyFormatter
) {
    if (enteredValue > statutoryCap) {
        val excess = enteredValue - statutoryCap
        Surface(
            shape = RoundedCornerShape(4.dp),
            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
            modifier = Modifier.padding(start = 4.dp, top = 2.dp)
        ) {
            Text(
                text = "Allowable: ${formatter.format(statutoryCap)} (Capped) - ${
                    formatter.format(
                        excess
                    )
                } excess",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}
