package com.fidluc.moneymanager.core.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import com.fidluc.moneymanager.core.ui.icons.Calculate
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.NumericInputGrouping

/**
 * Standard trailing icon button for opening the amount calculator.
 * Shared between [CurrencyAmountField] and custom full-screen calculator launchers.
 */
@Composable
fun CalculatorTrailingIcon(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary,
    contentDescription: String = "Open Calculator"
) {
    IconButton(
        onClick = onClick,
        modifier = modifier
    ) {
        Icon(
            imageVector = Icons.Filled.Calculate,
            contentDescription = contentDescription,
            tint = tint
        )
    }
}

/**
 * Reusable currency input field with decimal sanitization, live currency grouping visual
 * transformation, optional trailing calculator trigger, and built-in [CalculatorBottomSheet].
 *
 * Pass [onOpenCalculator] to delegate calculator handling to a custom route instead of opening
 * the built-in bottom sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurrencyAmountField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = "0.00",
    maxDecimals: Int = 2,
    readOnly: Boolean = false,
    showCalculator: Boolean = !readOnly,
    onOpenCalculator: (() -> Unit)? = null,
    currencySymbol: String? = null,
    calculatorTint: Color = MaterialTheme.colorScheme.primary,
    extraTrailingContent: (@Composable () -> Unit)? = null,
    isError: Boolean = false,
    supportingText: (@Composable () -> Unit)? = null,
    singleLine: Boolean = true
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val resolvedCurrencySymbol = currencySymbol ?: formatter.currencySymbol
    val currencyVisualTransformation = rememberCurrencyVisualTransformation()
    var showCalculatorSheet by remember { mutableStateOf(false) }

    val trailingIcon: (@Composable () -> Unit)? = when {
        showCalculator && extraTrailingContent != null -> {
            {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CalculatorTrailingIcon(
                        onClick = {
                            if (onOpenCalculator != null) onOpenCalculator()
                            else showCalculatorSheet = true
                        },
                        tint = calculatorTint
                    )
                    extraTrailingContent()
                }
            }
        }

        showCalculator -> {
            {
                CalculatorTrailingIcon(
                    onClick = {
                        if (onOpenCalculator != null) onOpenCalculator()
                        else showCalculatorSheet = true
                    },
                    tint = calculatorTint
                )
            }
        }

        extraTrailingContent != null -> extraTrailingContent
        else -> null
    }

    MoneyManagerTextField(
        value = value,
        onValueChange = {
            if (!readOnly) {
                val nextValue =
                    if (maxDecimals > 0 && NumericInputGrouping.isPendingDecimalComma(it)) {
                        it
                    } else {
                    NumericInputGrouping.sanitizeDecimalInput(
                        it,
                        maxDecimals = maxDecimals
                    )
                    }
                onValueChange(nextValue)
            }
        },
        label = label,
        placeholder = placeholder,
        readOnly = readOnly,
        trailingIcon = trailingIcon,
        isError = isError,
        supportingText = supportingText,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        visualTransformation = currencyVisualTransformation,
        singleLine = singleLine,
        modifier = modifier
    )

    if (showCalculatorSheet && showCalculator && onOpenCalculator == null) {
        CalculatorBottomSheet(
            initialExpression = value,
            currencySymbol = resolvedCurrencySymbol,
            onDismiss = { showCalculatorSheet = false },
            onApply = { evaluated, _ ->
                if (evaluated.isFinite() && evaluated >= 0.0) {
                    onValueChange(FinancialMathUtils.formatEditableAmount(evaluated))
                }
                showCalculatorSheet = false
            }
        )
    }
}
