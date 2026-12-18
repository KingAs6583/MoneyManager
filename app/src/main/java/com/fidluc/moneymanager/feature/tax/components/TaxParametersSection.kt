package com.fidluc.moneymanager.feature.tax.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun TaxParametersSection(
    stcgRateText: String,
    onStcgRateChange: (String) -> Unit,
    ltcgRateText: String,
    onLtcgRateChange: (String) -> Unit,
    ltcgExemptionText: String,
    onLtcgExemptionChange: (String) -> Unit,
    equityHoldingDaysText: String,
    onEquityHoldingDaysChange: (String) -> Unit,
    withholdingTaxName: String,
    onWithholdingTaxNameChange: (String) -> Unit,
    withholdingTaxRateText: String,
    onWithholdingTaxRateChange: (String) -> Unit,
    indirectTaxName: String,
    onIndirectTaxNameChange: (String) -> Unit,
    indirectTaxRateText: String,
    onIndirectTaxRateChange: (String) -> Unit,
    cessRateText: String,
    onCessRateChange: (String) -> Unit,
    rebateLimitText: String,
    onRebateLimitChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "CAPITAL GAINS & WITHHOLDING PARAMETERS",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            letterSpacing = 1.sp
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = stcgRateText,
                onValueChange = onStcgRateChange,
                label = { Text("STCG Rate %") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = ltcgRateText,
                onValueChange = onLtcgRateChange,
                label = { Text("LTCG Rate %") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = ltcgExemptionText,
                onValueChange = onLtcgExemptionChange,
                label = { Text("Annual LTCG Exemption") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1.2f)
            )
            OutlinedTextField(
                value = equityHoldingDaysText,
                onValueChange = onEquityHoldingDaysChange,
                label = { Text("Holding Days") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = withholdingTaxName,
                onValueChange = onWithholdingTaxNameChange,
                label = { Text("Withholding Name") },
                singleLine = true,
                modifier = Modifier.weight(1.2f)
            )
            OutlinedTextField(
                value = withholdingTaxRateText,
                onValueChange = onWithholdingTaxRateChange,
                label = { Text("Withholding %") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = indirectTaxName,
                onValueChange = onIndirectTaxNameChange,
                label = { Text("Indirect Tax (VAT/GST)") },
                singleLine = true,
                modifier = Modifier.weight(1.2f)
            )
            OutlinedTextField(
                value = indirectTaxRateText,
                onValueChange = onIndirectTaxRateChange,
                label = { Text("Tax %") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = cessRateText,
                onValueChange = onCessRateChange,
                label = { Text("Surtax / Cess %") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = rebateLimitText,
                onValueChange = onRebateLimitChange,
                label = { Text("Rebate Limit") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
