package com.fidluc.moneymanager.feature.investments.portfolio

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.components.rememberCurrencyVisualTransformation
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.NumericInputGrouping
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.ui.theme.financialColors
import java.util.Locale

@Composable
internal fun SecurityHeaderInputsSection(
    isFixedIncome: Boolean,
    isFixedDeposit: Boolean,
    isBond: Boolean,
    selectedIntent: IntentTag,
    onSelectIntent: (IntentTag) -> Unit,
    assetTypes: List<String>,
    selectedAssetType: String,
    onSelectAssetType: (String) -> Unit,
    symbol: String,
    onSymbolChange: (String) -> Unit,
    name: String,
    onNameChange: (String) -> Unit,
    startTimestamp: Long,
    onOpenDatePicker: () -> Unit
) {
    val finColors = MaterialTheme.financialColors

    if (!isFixedIncome) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Investment Intent",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IntentTag.entries.forEach { intent ->
                    FilterChip(
                        selected = intent == selectedIntent,
                        onClick = { onSelectIntent(intent) },
                        label = { Text(if (intent == IntentTag.LONG_TERM) "Long-Term" else "Trading") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = if (intent == IntentTag.LONG_TERM) MaterialTheme.colorScheme.primaryContainer
                            else finColors.gold.copy(alpha = 0.2f),
                            selectedLabelColor = if (intent == IntentTag.LONG_TERM) MaterialTheme.colorScheme.onPrimaryContainer
                            else finColors.gold
                        )
                    )
                }
            }
            Text(
                text = if (selectedIntent == IntentTag.LONG_TERM) {
                    "Portfolio holding tracked by average buy cost."
                } else {
                    "Active trading position. Use Record Trade for individual swing entries & exits."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Asset Class",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(assetTypes, key = { it }) { type ->
                FilterChip(
                    selected = type == selectedAssetType,
                    onClick = { onSelectAssetType(type) },
                    label = { Text(type.replace("_", " ")) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
            }
        }
    }

    MoneyManagerTextField(
        value = symbol,
        onValueChange = { onSymbolChange(it.uppercase()) },
        label = when {
            isFixedDeposit -> "Deposit Identifier / Symbol"
            isBond -> "Bond Symbol / Ticker"
            else -> "Symbol / Ticker"
        },
        placeholder = when {
            isFixedDeposit -> "e.g. BANK-1YR-FD, TAX-SAVER-FD"
            isBond -> "e.g. SGBNOV30, GS2033"
            else -> "e.g. TECH, GOLD-ETF, INDEX"
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
        modifier = Modifier.fillMaxWidth()
    )

    MoneyManagerTextField(
        value = name,
        onValueChange = onNameChange,
        label = when {
            isFixedDeposit -> "Bank / Institution Name"
            isBond -> "Bond Description"
            else -> "Company / Fund Name"
        },
        placeholder = when {
            isFixedDeposit -> "e.g. National Bank"
            isBond -> "e.g. Sovereign Gold Bond 2030 Series I"
            else -> "e.g. Tech Corp, Energy Ltd"
        },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    OutlinedCard(
        onClick = onOpenDatePicker,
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
                    text = if (isFixedIncome) "Start / Issue Date" else "Purchase Date",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = DateUtils.formatDate(startTimestamp, LocalDateFormat.current),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Icon(
                imageVector = Icons.Default.DateRange,
                contentDescription = "Select Date",
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
internal fun SecurityEquityFieldsSection(
    quantityText: String,
    onQuantityChange: (String) -> Unit,
    amountText: String,
    onAmountChange: (String) -> Unit,
    buyPriceText: String,
    onBuyPriceChange: (String) -> Unit,
    currentPriceText: String,
    onCurrentPriceChange: (String) -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current

    val currencyVisualTransformation = rememberCurrencyVisualTransformation()
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MoneyManagerTextField(
            value = quantityText,
            onValueChange = { newQty ->
                val clean = NumericInputGrouping.sanitizeDecimalInput(newQty, maxDecimals = 4)
                onQuantityChange(clean)
                val q = FinancialMathUtils.parseDecimalInput(clean) ?: 0.0
                val p = FinancialMathUtils.parseDecimalInput(buyPriceText) ?: 0.0
                if (p > 0.0 && q > 0.0) {
                    onAmountChange(String.format(Locale.US, "%.2f", q * p))
                }
            },
            label = "Quantity",
            placeholder = "e.g. 50",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            visualTransformation = currencyVisualTransformation,
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        MoneyManagerTextField(
            value = amountText,
            onValueChange = { newAmt ->
                val clean = NumericInputGrouping.sanitizeDecimalInput(newAmt, maxDecimals = 2)
                onAmountChange(clean)
                val amt = FinancialMathUtils.parseDecimalInput(clean) ?: 0.0
                val p = FinancialMathUtils.parseDecimalInput(buyPriceText) ?: 0.0
                if (p > 0.0 && amt > 0.0) {
                    val calculatedQty = amt / p
                    onQuantityChange(
                        if (calculatedQty % 1.0 == 0.0) {
                            calculatedQty.toLong().toString()
                        } else {
                            String.format(Locale.US, "%.4f", calculatedQty).trimEnd('0')
                                .trimEnd('.')
                        }
                    )
                }
            },
            label = "Total Invested (${formatter.currencySymbol})",
            placeholder = "e.g. 25,000",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            visualTransformation = currencyVisualTransformation,
            singleLine = true,
            modifier = Modifier.weight(1.2f)
        )
    }

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MoneyManagerTextField(
            value = buyPriceText,
            onValueChange = { newBuyP ->
                val clean = NumericInputGrouping.sanitizeDecimalInput(newBuyP, maxDecimals = 4)
                onBuyPriceChange(clean)
                val p = FinancialMathUtils.parseDecimalInput(clean) ?: 0.0
                val q = FinancialMathUtils.parseDecimalInput(quantityText) ?: 0.0
                if (p > 0.0 && q > 0.0) {
                    onAmountChange(String.format(Locale.US, "%.2f", q * p))
                }
            },
            label = "Buy Price (${formatter.currencySymbol})",
            placeholder = "e.g. 500.00",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            visualTransformation = currencyVisualTransformation,
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        MoneyManagerTextField(
            value = currentPriceText,
            onValueChange = {
                onCurrentPriceChange(NumericInputGrouping.sanitizeDecimalInput(it, maxDecimals = 4))
            },
            label = "Current Price (${formatter.currencySymbol})",
            placeholder = "Optional (defaults to buy price)",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            visualTransformation = currencyVisualTransformation,
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
    }
}

