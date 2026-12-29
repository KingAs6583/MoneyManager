package com.fidluc.moneymanager.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.icons.Backspace
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.NumericInputGrouping
import com.fidluc.moneymanager.core.utils.formatFixed
import com.fidluc.moneymanager.ui.theme.financialTypography

/**
 * Docked financial calculator keypad for fast 1-tap arithmetic expense/income entry.
 * Evaluates expressions like `100+50*2` live using standard arithmetic operators (`+`, `-`, `×`, `÷`, `%`),
 * and provides clear tactile feedback without triggering keyboard popups.
 */
private val LocalKeypadButtonHeight = compositionLocalOf { 50.dp }
private val SEP_REGEX = Regex("[+×*÷/\\-%()]")
private val OPEN_OP_REGEX = Regex("[+×÷\\-(]")
private val CLOSE_VALID_REGEX = Regex("[0-9%)]")
private val PERCENT_VALID_REGEX = Regex("[0-9)]")
private val OP_REGEX = Regex("[+×÷\\-]")

@Composable
fun FinancialCalculatorKeypad(
    modifier: Modifier = Modifier,
    expression: String,
    onExpressionChange: (String) -> Unit,
    onSaveTransaction: () -> Unit,
    actionButtonColor: Color = MaterialTheme.colorScheme.primary,
    showPreviewDisplay: Boolean = true,
    actionButtonText: String? = null,
    buttonHeight: Dp = 50.dp,
    onEqualsEvaluated: ((expression: String, result: Double) -> Unit)? = null
) {
    var justEvaluated by remember { mutableStateOf(false) }

    val unclosedBrackets = remember(expression) {
        MathExpressionEvaluator.getUnclosedBracketCount(expression)
    }

    val evaluatedAmount = remember(expression) {
        MathExpressionEvaluator.evaluate(expression) ?: run {
            val trimmed = expression.trimEnd()
            if (trimmed.isNotEmpty() && trimmed.last() in "+-×*÷/%") {
                val withoutTrailing = trimmed.dropLast(1).trimEnd()
                if (withoutTrailing.isNotEmpty()) MathExpressionEvaluator.evaluate(withoutTrailing) else null
            } else null
        }
    }

    val isEvaluatedValid =
        evaluatedAmount != null && evaluatedAmount > 0.0 && unclosedBrackets == 0 && expression.isNotEmpty() && expression.last() !in "+-×*÷/("

    CompositionLocalProvider(LocalKeypadButtonHeight provides buttonHeight) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                    RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Amount Live Preview Display Bar (if enabled)
            if (showPreviewDisplay) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            val formatter = LocalFinancialPrivacyFormatter.current
                            val displayExpression =
                                remember(expression, formatter.numberScaleSystem) {
                                    if (expression.isBlank()) "0"
                                    else NumericInputGrouping.formatGroupedExpression(
                                        expression,
                                        formatter.numberScaleSystem
                                    )
                                }
                            Text(
                                text = displayExpression,
                                style = MaterialTheme.financialTypography.medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            )
                            if (unclosedBrackets > 0) {
                                Text(
                                    text = "($unclosedBrackets unclosed bracket${if (unclosedBrackets > 1) "s" else ""})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.SemiBold
                                )
                            } else if (evaluatedAmount != null && expression.any { it in "+-×*÷/%" }) {
                                val formattedAmount = if (evaluatedAmount < 0.0) {
                                    "-${formatter.currencySymbol}${
                                        NumericInputGrouping.formatGroupedAmount(
                                            -evaluatedAmount,
                                            formatter.numberScaleSystem,
                                            2
                                        )
                                    }"
                                } else {
                                    "${formatter.currencySymbol}${
                                        NumericInputGrouping.formatGroupedAmount(
                                            evaluatedAmount,
                                            formatter.numberScaleSystem,
                                            2
                                        )
                                    }"
                                }
                                Text(
                                    text = "= $formattedAmount",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Keypad Grid Handlers
            val handleDigit: (String) -> Unit = { digit ->
                if (justEvaluated) {
                    justEvaluated = false
                    onExpressionChange(digit)
                } else {
                    val lastSegment = expression.split(SEP_REGEX).lastOrNull() ?: ""
                    if (lastSegment == "0") {
                        onExpressionChange(expression.dropLast(1) + digit)
                    } else if (expression.isNotEmpty() && expression.last() == ')') {
                        onExpressionChange("${expression}×$digit")
                    } else {
                        onExpressionChange(expression + digit)
                    }
                }
            }

            val handleZero: () -> Unit = {
                if (justEvaluated) {
                    justEvaluated = false
                    onExpressionChange("0")
                } else if (expression.isNotEmpty() && expression.last() == ')') {
                    onExpressionChange("${expression}×0")
                } else {
                    val lastSegment = expression.split(SEP_REGEX).lastOrNull() ?: ""
                    if (lastSegment != "0") {
                        onExpressionChange(expression + "0")
                    }
                }
            }

            val handleDoubleZero: () -> Unit = {
                if (justEvaluated) {
                    justEvaluated = false
                    onExpressionChange("0")
                } else if (expression.isNotEmpty() && expression.last() == ')') {
                    onExpressionChange("${expression}×0")
                } else {
                    val lastSegment = expression.split(SEP_REGEX).lastOrNull() ?: ""
                    if (lastSegment.isNotEmpty() && lastSegment != "0") {
                        onExpressionChange(expression + "00")
                    } else if (lastSegment.isEmpty()) {
                        onExpressionChange(expression + "0")
                    }
                }
            }

            val handleDot: () -> Unit = {
                if (justEvaluated) {
                    justEvaluated = false
                    onExpressionChange("0.")
                } else if (expression.isNotEmpty() && expression.last() == ')') {
                    onExpressionChange("${expression}×0.")
                } else {
                    val lastSegment = expression.split(SEP_REGEX).lastOrNull() ?: ""
                    if (!lastSegment.contains(".")) {
                        if (expression.isEmpty() || expression.last().toString()
                                .matches(OPEN_OP_REGEX)
                        ) {
                            onExpressionChange(expression + "0.")
                        } else {
                            onExpressionChange("$expression.")
                        }
                    }
                }
            }

            val handleOpenBracket: () -> Unit = {
                if (justEvaluated) {
                    justEvaluated = false
                    onExpressionChange("(")
                } else if (expression.isEmpty() || expression.last().toString()
                        .matches(OPEN_OP_REGEX)
                ) {
                    onExpressionChange("$expression(")
                } else {
                    onExpressionChange("${expression}×(")
                }
            }

            val handleCloseBracket: () -> Unit = {
                justEvaluated = false
                val unclosed = MathExpressionEvaluator.getUnclosedBracketCount(expression)
                if (unclosed > 0 && expression.isNotEmpty() && expression.last().toString()
                        .matches(CLOSE_VALID_REGEX)
                ) {
                    onExpressionChange("$expression)")
                }
            }

            val handlePercent: () -> Unit = {
                justEvaluated = false
                if (expression.isNotEmpty() && expression.last().toString()
                        .matches(PERCENT_VALID_REGEX)
                ) {
                    onExpressionChange("$expression%")
                }
            }

            val handleOperator: (String) -> Unit = { op ->
                justEvaluated = false
                if (expression.isEmpty()) {
                    if (op == "-") onExpressionChange("-")
                } else {
                    var baseExp = expression
                    if (baseExp.endsWith(".")) {
                        baseExp = baseExp.dropLast(1)
                    }
                    if (baseExp.isEmpty()) {
                        if (op == "-") onExpressionChange("-")
                    } else {
                        val lastChar = baseExp.last().toString()
                        if (lastChar == "(" && op == "-") {
                            onExpressionChange("$baseExp-")
                        } else if (lastChar.matches(OP_REGEX)) {
                            onExpressionChange(baseExp.dropLast(1) + op)
                        } else if (lastChar != "(") {
                            onExpressionChange(baseExp + op)
                        }
                    }
                }
            }

            val handleBackspace: () -> Unit = {
                justEvaluated = false
                if (expression.isNotEmpty()) {
                    onExpressionChange(expression.dropLast(1))
                }
            }

            val handleClear: () -> Unit = {
                justEvaluated = false
                onExpressionChange("")
            }

            val handleEquals: () -> Unit = {
                val expToEval = if (unclosedBrackets > 0) {
                    expression + ")".repeat(unclosedBrackets)
                } else {
                    expression
                }
                val result = MathExpressionEvaluator.evaluate(expToEval)
                if (result != null) {
                    val formatted = if (result % 1.0 == 0.0) {
                        result.toLong().toString()
                    } else {
                        formatFixed(result, 2)
                    }
                    onEqualsEvaluated?.invoke(expToEval, result)
                    onExpressionChange(formatted)
                    justEvaluated = true
                }
            }

            // Row 1 (Function Row): C, (, ), %, ⌫
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KeypadButton(
                    text = "C",
                    onClick = { handleClear() },
                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.weight(1f)
                )
                KeypadButton(
                    text = "(",
                    onClick = { handleOpenBracket() },
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.weight(1f)
                )
                KeypadButton(
                    text = ")",
                    onClick = { handleCloseBracket() },
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.weight(1f)
                )
                KeypadButton(
                    text = "%",
                    onClick = { handlePercent() },
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.weight(1f)
                )
                KeypadButton(
                    icon = {
                        Icon(
                            imageVector = Icons.Filled.Backspace,
                            contentDescription = "Backspace",
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = { handleBackspace() },
                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.weight(1f)
                )
            }

            // Row 2: 7, 8, 9, ÷
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KeypadButton(
                    text = "7",
                    onClick = { handleDigit("7") },
                    modifier = Modifier.weight(1f)
                )
                KeypadButton(
                    text = "8",
                    onClick = { handleDigit("8") },
                    modifier = Modifier.weight(1f)
                )
                KeypadButton(
                    text = "9",
                    onClick = { handleDigit("9") },
                    modifier = Modifier.weight(1f)
                )
                KeypadButton(
                    text = "÷",
                    onClick = { handleOperator("÷") },
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.weight(1f)
                )
            }

            // Row 3: 4, 5, 6, ×
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KeypadButton(
                    text = "4",
                    onClick = { handleDigit("4") },
                    modifier = Modifier.weight(1f)
                )
                KeypadButton(
                    text = "5",
                    onClick = { handleDigit("5") },
                    modifier = Modifier.weight(1f)
                )
                KeypadButton(
                    text = "6",
                    onClick = { handleDigit("6") },
                    modifier = Modifier.weight(1f)
                )
                KeypadButton(
                    text = "×",
                    onClick = { handleOperator("×") },
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.weight(1f)
                )
            }

            // Row 4: 1, 2, 3, -
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KeypadButton(
                    text = "1",
                    onClick = { handleDigit("1") },
                    modifier = Modifier.weight(1f)
                )
                KeypadButton(
                    text = "2",
                    onClick = { handleDigit("2") },
                    modifier = Modifier.weight(1f)
                )
                KeypadButton(
                    text = "3",
                    onClick = { handleDigit("3") },
                    modifier = Modifier.weight(1f)
                )
                KeypadButton(
                    text = "-",
                    onClick = { handleOperator("-") },
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.weight(1f)
                )
            }

            // Row 5: 00, 0, ., +
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KeypadButton(
                    text = "00",
                    onClick = { handleDoubleZero() },
                    modifier = Modifier.weight(1f)
                )
                KeypadButton(text = "0", onClick = { handleZero() }, modifier = Modifier.weight(1f))
                KeypadButton(text = ".", onClick = { handleDot() }, modifier = Modifier.weight(1f))
                KeypadButton(
                    text = "+",
                    onClick = { handleOperator("+") },
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.weight(1f)
                )
            }

            // Row 6: '=', 'Use / Save' Action Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                KeypadButton(
                    text = "=",
                    onClick = { handleEquals() },
                    containerColor = actionButtonColor.copy(alpha = 0.2f),
                    contentColor = actionButtonColor,
                    modifier = Modifier.weight(1f)
                )

                val canConfirmOrClose = isEvaluatedValid || unclosedBrackets > 0
                val mappedActionContentColor = contentColorFor(actionButtonColor)
                val confirmContentColor = if (canConfirmOrClose) {
                    if (mappedActionContentColor != Color.Unspecified) {
                        mappedActionContentColor
                    } else if (actionButtonColor.luminance() > 0.179f) {
                        Color(0xFF07161A)
                    } else {
                        Color.White
                    }
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                }

                Surface(
                    onClick = {
                        if (unclosedBrackets > 0) {
                            val closedExp = expression + ")".repeat(unclosedBrackets)
                            onExpressionChange(closedExp)
                            val result = MathExpressionEvaluator.evaluate(closedExp)
                            if (result != null && result > 0.0) {
                                onEqualsEvaluated?.invoke(closedExp, result)
                            }
                        } else if (isEvaluatedValid) {
                            onSaveTransaction()
                        }
                    },
                    enabled = canConfirmOrClose,
                    shape = RoundedCornerShape(14.dp),
                    color = if (canConfirmOrClose) actionButtonColor else MaterialTheme.colorScheme.outline.copy(
                        alpha = 0.25f
                    ),
                    modifier = Modifier
                        .weight(3f)
                        .height(buttonHeight)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Confirm",
                            tint = confirmContentColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        val formatter = LocalFinancialPrivacyFormatter.current
                        val defaultText =
                            if (evaluatedAmount != null && evaluatedAmount > 0.0 && unclosedBrackets == 0) {
                                val formattedAmount =
                                    "${formatter.currencySymbol}${formatFixed(evaluatedAmount, 2)}"
                                "Use $formattedAmount"
                            } else if (unclosedBrackets > 0) {
                                "Close Brackets"
                            } else {
                                "Use Amount"
                            }
                        Text(
                            text = actionButtonText ?: defaultText,
                            fontWeight = FontWeight.Bold,
                            color = confirmContentColor,
                            fontSize = 15.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KeypadButton(
    modifier: Modifier = Modifier,
    text: String? = null,
    icon: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    contentColor: Color = MaterialTheme.colorScheme.onSurface
) {
    val height = LocalKeypadButtonHeight.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(14.dp))
            .clickable {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                onClick()
            }
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (text != null) {
                Text(
                    text = text,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor
                )
            } else if (icon != null) {
                icon()
            }
        }
    }
}
