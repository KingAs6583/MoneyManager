package com.fidluc.moneymanager.core.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.icons.Calculate
import java.text.DecimalFormat
import kotlin.math.round

/**
 * Safe, zero-reflection mathematical expression evaluator for financial amounts.
 * Supports +, -, *, /, %, parentheses, decimals, and operator precedence.
 */
object MathExpressionEvaluator {

    fun getUnclosedBracketCount(expression: String): Int {
        var count = 0
        for (ch in expression) {
            if (ch == '(') count++
            else if (ch == ')') {
                count--
                if (count < 0) return -1 // Mismatched closing bracket
            }
        }
        return count
    }

    fun isValidSyntax(expression: String): Boolean {
        if (getUnclosedBracketCount(expression) != 0) return false
        val sanitized = expression
            .replace("×", "*")
            .replace("÷", "/")
            .replace(",", "")
            .replace(" ", "")
            .trim()
        if (sanitized.isEmpty()) return false
        val last = sanitized.last()
        if (last in "+-*/(") return false
        return evaluate(expression) != null
    }

    fun evaluate(expression: String): Double? {
        if (getUnclosedBracketCount(expression) != 0) return null

        val sanitized = expression
            .replace("×", "*")
            .replace("÷", "/")
            .replace(",", "")
            .replace(" ", "")
            .trim()
        if (sanitized.isEmpty()) return null
        val last = sanitized.last()
        if (last in "+-*/(") return null

        return try {
            val parser = Parser(sanitized)
            val result = parser.parseExpression()
            if (parser.hasNext() || result.isInfinite() || result.isNaN()) null else (round(result * 100.0) / 100.0)
        } catch (_: Exception) {
            null
        }
    }

    private class Parser(private val input: String) {
        private var pos = 0

        fun hasNext(): Boolean = pos < input.length
        private fun peek(): Char? = if (hasNext()) input[pos] else null
        private fun next(): Char = input[pos++]

        fun parseExpression(): Double {
            var value = parseTerm()
            while (hasNext()) {
                when (peek()) {
                    '+' -> {
                        next()
                        val (termVal, isPercent) = parseTermWithPercent()
                        if (isPercent) {
                            value += value * (termVal / 100.0)
                        } else {
                            value += termVal
                        }
                    }
                    '-' -> {
                        next()
                        val (termVal, isPercent) = parseTermWithPercent()
                        if (isPercent) {
                            value -= value * (termVal / 100.0)
                        } else {
                            value -= termVal
                        }
                    }
                    else -> return value
                }
            }
            return value
        }

        private fun parseTerm(): Double {
            val (termVal, isPercent) = parseTermWithPercent()
            return if (isPercent) termVal / 100.0 else termVal
        }

        private fun parseTermWithPercent(): Pair<Double, Boolean> {
            var (value, isPercent) = parseFactorWithPercent()
            while (hasNext()) {
                when (peek()) {
                    '*' -> {
                        next()
                        val (nextFactor, nextPercent) = parseFactorWithPercent()
                        val factorVal = if (nextPercent) nextFactor / 100.0 else nextFactor
                        value = (if (isPercent) value / 100.0 else value) * factorVal
                        isPercent = false
                    }
                    '/' -> {
                        next()
                        val (nextFactor, nextPercent) = parseFactorWithPercent()
                        val factorVal = if (nextPercent) nextFactor / 100.0 else nextFactor
                        if (factorVal == 0.0) throw ArithmeticException("Divide by zero")
                        value = (if (isPercent) value / 100.0 else value) / factorVal
                        isPercent = false
                    }
                    else -> return Pair(value, isPercent)
                }
            }
            return Pair(value, isPercent)
        }

        private fun parseFactorWithPercent(): Pair<Double, Boolean> {
            val factor = parseFactor()
            var isPercent = false
            if (hasNext() && peek() == '%') {
                next()
                isPercent = true
            }
            return Pair(factor, isPercent)
        }

        private fun parseFactor(): Double {
            if (!hasNext()) throw IllegalArgumentException("Unexpected end")
            if (peek() == '+') { next(); return parseFactor() }
            if (peek() == '-') { next(); return -parseFactor() }
            if (peek() == '(') {
                next()
                val value = parseExpression()
                if (peek() == ')') next()
                return value
            }

            val start = pos
            while (hasNext() && (peek()!!.isDigit() || peek() == '.')) {
                next()
            }
            if (start == pos) throw IllegalArgumentException("Expected number")
            return input.substring(start, pos).toDouble()
        }
    }
}

/**
 * Hybrid Amount Input Field:
 * - Live inline arithmetic evaluation (e.g. "120 + 45 * 2")
 * - Real-time result preview badge
 * - Trailing calculator button launching full keypad sheet
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AmountCalculatorField(
    modifier: Modifier = Modifier,
    value: String,
    onValueChange: (String) -> Unit,
    label: String = "Amount",
    currencySymbol: String = "₹",
    isError: Boolean = false,
    errorMessage: String? = null,
    onAmountEvaluated: ((Double) -> Unit)? = null
) {
    var isSheetOpen by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    val evaluatedValue by remember(value) {
        derivedStateOf {
            val hasOperator = value.any { it in "+-×*÷/%" }
            if (hasOperator) MathExpressionEvaluator.evaluate(value) else null
        }
    }

    val decimalFormat = remember { DecimalFormat("#,##0.00") }

    Column(modifier = modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(label) },
            prefix = {
                Text(
                    text = "$currencySymbol ",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            },
            trailingIcon = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(end = 4.dp)
                ) {
                    evaluatedValue?.let { evaluated ->
                        val formattedBadge = if (evaluated < 0.0) {
                            "-$currencySymbol${decimalFormat.format(-evaluated)}"
                        } else {
                            "$currencySymbol${decimalFormat.format(evaluated)}"
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.clickable {
                                val rounded = (round(evaluated * 100.0) / 100.0).toString()
                                onValueChange(rounded)
                                onAmountEvaluated?.invoke(evaluated)
                            }
                        ) {
                            Text(
                                text = "= $formattedBadge",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }
                    }

                    IconButton(onClick = { isSheetOpen = true }) {
                        Icon(
                            imageVector = Icons.Filled.Calculate,
                            contentDescription = "Open Calculator",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            },
            singleLine = true,
            isError = isError,
            supportingText = {
                if (isError && errorMessage != null) {
                    Text(text = errorMessage, color = MaterialTheme.colorScheme.error)
                }
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    val evaluated = MathExpressionEvaluator.evaluate(value)
                    if (evaluated != null) {
                        val rounded = (round(evaluated * 100.0) / 100.0).toString()
                        onValueChange(rounded)
                        onAmountEvaluated?.invoke(evaluated)
                    }
                    focusManager.clearFocus()
                }
            ),
            shape = RoundedCornerShape(12.dp)
        )
    }

    if (isSheetOpen) {
        CalculatorBottomSheet(
            initialExpression = value,
            currencySymbol = currencySymbol,
            onDismiss = { isSheetOpen = false },
            onApply = { evaluatedAmount, expression ->
                val finalStr = (round(evaluatedAmount * 100.0) / 100.0).toString()
                onValueChange(finalStr)
                onAmountEvaluated?.invoke(evaluatedAmount)
                isSheetOpen = false
            }
        )
    }
}

/**
 * Dedicated Financial Calculator Bottom Sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalculatorBottomSheet(
    modifier: Modifier = Modifier,
    initialExpression: String,
    currencySymbol: String = "₹",
    onDismiss: () -> Unit,
    onApply: (evaluated: Double, expression: String) -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
) {
    var expression by remember { mutableStateOf(initialExpression) }
    val unclosedBrackets by remember(expression) {
        derivedStateOf { MathExpressionEvaluator.getUnclosedBracketCount(expression) }
    }
    val evaluatedResult by remember(expression) {
        derivedStateOf {
            val evaluated = MathExpressionEvaluator.evaluate(expression)
            if (evaluated != null) {
                evaluated
            } else {
                val trimmed = expression.trimEnd()
                if (trimmed.isNotEmpty() && trimmed.last() in "+-×*÷/%") {
                    val withoutTrailing = trimmed.dropLast(1).trimEnd()
                    if (withoutTrailing.isNotEmpty()) MathExpressionEvaluator.evaluate(
                        withoutTrailing
                    ) else null
                } else null
            }
        }
    }
    val decimalFormat = remember { DecimalFormat("#,##0.00") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = modifier
    ) {
        FinancialCalculatorKeypad(
            expression = expression,
            onExpressionChange = { expression = it },
            onSaveTransaction = {
                val finalEval = evaluatedResult ?: expression.toDoubleOrNull() ?: 0.0
                onApply(finalEval, expression)
            },
            showPreviewDisplay = true,
            actionButtonText = if (evaluatedResult != null && evaluatedResult != 0.0 && unclosedBrackets == 0) {
                val formattedActionAmount = if (evaluatedResult!! < 0.0) {
                    "-$currencySymbol${decimalFormat.format(-evaluatedResult!!)}"
                } else {
                    "$currencySymbol${decimalFormat.format(evaluatedResult!!)}"
                }
                "Apply $formattedActionAmount"
            } else if (unclosedBrackets > 0) {
                "Close Brackets"
            } else {
                "Apply Amount"
            }
        )
        Spacer(modifier = Modifier.height(16.dp))
    }
}
