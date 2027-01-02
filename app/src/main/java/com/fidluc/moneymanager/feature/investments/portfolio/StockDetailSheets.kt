package com.fidluc.moneymanager.feature.investments.portfolio

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.MoneyManagerModalBottomSheet
import com.fidluc.moneymanager.core.ui.components.rememberCurrencyVisualTransformation
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.NumericInputGrouping
import com.fidluc.moneymanager.data.database.model.AggregatedHolding

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun UpdateLtpBottomSheet(
    symbol: String,
    ltpInputText: String,
    onLtpInputChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: (Double) -> Boolean
) {
    val formatter = LocalFinancialPrivacyFormatter.current

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    MoneyManagerModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Update Current Price (LTP)",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Updates market valuation and unrealized P&L for $symbol.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = ltpInputText,
                    onValueChange = {
                        onLtpInputChange(
                            NumericInputGrouping.sanitizeDecimalInput(
                                it,
                                maxDecimals = 4
                            )
                        )
                    },
                    label = { Text("Market Price (${formatter.currencySymbol})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    visualTransformation = rememberCurrencyVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Button(
                    onClick = {
                        val parsed = FinancialMathUtils.parseDecimalInput(ltpInputText)
                        if (parsed != null && parsed.isFinite() && parsed >= 0.0) {
                            if (onSave(parsed)) {
                                onDismiss()
                            }
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text("Save Market Price", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditHoldingBottomSheet(
    holding: AggregatedHolding,
    assetTypes: List<String> = listOf(
        "EQUITY",
        "ETF",
        "MUTUAL_FUND",
        "BOND",
        "GOLD",
        "COMMODITY"
    ),
    allowEditAvgBuy: Boolean = true,
    hasLinkedTrades: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (
        newSymbol: String,
        newName: String,
        newAssetType: String,
        newCurrentPrice: Double,
        newAverageBuyPrice: Double?
    ) -> Boolean
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    var editSymbol by remember(holding.symbol) { mutableStateOf(holding.symbol) }
    var editName by remember(holding.name) { mutableStateOf(holding.name) }
    var editAssetType by remember(holding.assetType) { mutableStateOf(holding.assetType) }
    var editLtpText by remember(holding.currentPrice) {
        mutableStateOf(if (holding.currentPrice > 0.0) holding.currentPrice.toString() else "")
    }
    var editAvgBuyText by remember(holding.weightedAveragePrice) {
        mutableStateOf(if (holding.weightedAveragePrice > 0.0) holding.weightedAveragePrice.toString() else "")
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    MoneyManagerModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Edit Holding Details",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = editSymbol,
                    onValueChange = { editSymbol = it.uppercase() },
                    label = { Text("Symbol / Ticker") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = editName,
                    onValueChange = { editName = it },
                    label = { Text("Company / Fund Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val displayAssetTypes = remember(assetTypes, holding.assetType) {
                        if (holding.assetType.isNotBlank() && holding.assetType !in assetTypes) {
                            assetTypes + holding.assetType
                        } else {
                            assetTypes
                        }
                    }
                    displayAssetTypes.forEach { type ->
                        FilterChip(
                            selected = editAssetType == type,
                            onClick = { editAssetType = type },
                            label = { Text(type.replace("_", " "), fontSize = 11.sp) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val currencyVisualTransformation = rememberCurrencyVisualTransformation()
                    OutlinedTextField(
                        value = editAvgBuyText,
                        onValueChange = {
                            if (allowEditAvgBuy) {
                                editAvgBuyText =
                                    NumericInputGrouping.sanitizeDecimalInput(it, maxDecimals = 4)
                            }
                        },
                        enabled = allowEditAvgBuy,
                        readOnly = !allowEditAvgBuy,
                        label = { Text("Avg Buy (${formatter.currencySymbol})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        visualTransformation = currencyVisualTransformation,
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = editLtpText,
                        onValueChange = {
                            editLtpText =
                                NumericInputGrouping.sanitizeDecimalInput(it, maxDecimals = 4)
                        },
                        label = { Text("Current Price (${formatter.currencySymbol})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        visualTransformation = currencyVisualTransformation,
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (allowEditAvgBuy && hasLinkedTrades) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Warning: This holding has linked trade records. Editing Avg Buy manually will diverge from your ledger cost basis and realized P&L. Prefer Edit Trade in Order History.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                } else {
                    Text(
                        text = if (allowEditAvgBuy) {
                            "For trade-backed holdings, use Edit Trade in Order History to keep brokerage cash synced."
                        } else {
                            "Avg Buy is locked for fixed-income holdings to keep cost basis synced with the purchase journal."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                validationError?.let { errorMsg ->
                    Text(
                        text = errorMsg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Button(
                    onClick = {
                        if (editSymbol.isBlank()) {
                            validationError = "Symbol cannot be blank."
                            return@Button
                        }
                        val trimmedLtp = editLtpText.trim()
                        val curr = if (trimmedLtp.isEmpty()) {
                            holding.currentPrice
                        } else {
                            FinancialMathUtils.parseDecimalInput(trimmedLtp)
                                ?.takeIf { it.isFinite() && it >= 0.0 }
                        }
                        if (curr == null) {
                            validationError = "Current price must be a valid non-negative number."
                            return@Button
                        }
                        val avg = if (!allowEditAvgBuy) {
                            holding.weightedAveragePrice
                        } else {
                            val trimmedAvg = editAvgBuyText.trim()
                            if (trimmedAvg.isEmpty()) {
                                null
                            } else {
                                val parsedAvg = FinancialMathUtils.parseDecimalInput(trimmedAvg)
                                    ?.takeIf { it.isFinite() && it >= 0.0 }
                                if (parsedAvg == null) {
                                    validationError =
                                        "Avg buy price must be a valid non-negative number."
                                    return@Button
                                }
                                parsedAvg
                            }
                        }
                        validationError = null
                        if (onSave(editSymbol, editName, editAssetType, curr, avg)) {
                            onDismiss()
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text("Save Holding Changes", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
