package com.fidluc.moneymanager.core.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.formatFixed
import kotlin.math.abs
import kotlin.math.round

/**
 * Safe, zero-reflection mathematical expression evaluator for financial amounts.
 * Supports +, -, *, /, %, parentheses, decimals, and operator precedence.
 */
object MathExpressionEvaluator {

    const val MAX_SAFE_DISPLAY_VALUE = 9e15
    private val DIV_BY_ZERO_REGEX = Regex("[÷/]\\s*0+(?:\\.0+)?(?![0-9.])")

    fun formatResult(value: Double): String =
        if (value % 1.0 == 0.0 && abs(value) < MAX_SAFE_DISPLAY_VALUE) {
            value.toLong().toString()
        } else {
            formatFixed(value, 2)
        }

    fun isLikelyDivideByZero(expression: String): Boolean =
        DIV_BY_ZERO_REGEX.containsMatchIn(expression)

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
        return last !in "+-*/(" && evaluate(expression) != null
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
            if (parser.hasNext() || result.isInfinite() || result.isNaN()) {
                null
            } else {
                val rounded = round(result * 100.0) / 100.0
                if (rounded.isInfinite() || rounded.isNaN() || abs(rounded) >= MAX_SAFE_DISPLAY_VALUE) null else rounded
            }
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
                        value += if (isPercent) value * (termVal / 100.0) else termVal
                    }

                    '-' -> {
                        next()
                        val (termVal, isPercent) = parseTermWithPercent()
                        value -= if (isPercent) value * (termVal / 100.0) else termVal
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
            if (peek() == '+') {
                next(); return parseFactor()
            }
            if (peek() == '-') {
                next(); return -parseFactor()
            }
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
    val scaleSystem = LocalFinancialPrivacyFormatter.current.numberScaleSystem
    val sanitizedInitial = remember(initialExpression) {
        if (',' in initialExpression) initialExpression.replace(",", "") else initialExpression
    }
    var expression by remember { mutableStateOf(sanitizedInitial) }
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
    val finalEvalAmount = evaluatedResult
    MoneyManagerModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = modifier
    ) {
        FinancialCalculatorKeypad(
            expression = expression,
            onExpressionChange = { expression = it },
            onSaveTransaction = {
                val finalEval = finalEvalAmount
                    ?: FinancialMathUtils.parseDecimalInput(expression)
                    ?: 0.0
                onApply(finalEval, expression)
            },
            showPreviewDisplay = true,
            actionButtonText = if (finalEvalAmount != null && finalEvalAmount != 0.0 && unclosedBrackets == 0) {
                val formattedActionAmount = if (finalEvalAmount < 0.0) {
                    "-$currencySymbol${
                        FinancialMathUtils.formatCurrency(-finalEvalAmount, scaleSystem)
                    }"
                } else {
                    "$currencySymbol${
                        FinancialMathUtils.formatCurrency(finalEvalAmount, scaleSystem)
                    }"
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
