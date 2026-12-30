@file:Suppress("UsePropertyAccessSyntax")

package com.fidluc.moneymanager.feature.calculator

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.FinancialCalculatorKeypad
import com.fidluc.moneymanager.core.ui.components.MathExpressionEvaluator
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenu
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenuItem
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.ui.util.copyPlainText
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

private val tapeIdCounter = AtomicLong(1L)
private fun nextTapeItemId(): Long = tapeIdCounter.getAndIncrement()

private val CalculationTapeSaver = listSaver<List<CalculationTapeItem>, Any>(
    save = { items ->
        items.flatMap { listOf(it.id, it.expression, it.result) }
    },
    restore = { flat ->
        val restored = flat.chunked(3).mapNotNull { chunk ->
            val id = chunk.getOrNull(0) as? Long ?: return@mapNotNull null
            val expr = chunk.getOrNull(1) as? String ?: return@mapNotNull null
            val res = chunk.getOrNull(2) as? Double ?: return@mapNotNull null
            CalculationTapeItem(id = id, expression = expr, result = res)
        }
        val maxId = restored.maxOfOrNull { it.id } ?: 0L
        tapeIdCounter.updateAndGet { current -> maxOf(current, maxId + 1L) }
        restored
    }
)

/**
 * Single calculation tape record tracking previous formula steps in the session.
 */
data class CalculationTapeItem(
    val id: Long = nextTapeItemId(),
    val expression: String,
    val result: Double
)

/**
 * Dedicated full-screen Financial Calculator screen.
 * Features an accounting paper tape stack, bracket depth syntax indicator,
 * dynamically sized tactile keypad, and instant evaluation with percentage shortcuts.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalculatorScreen(
    modifier: Modifier = Modifier,
    onConfirmResult: (amount: Double) -> Unit,
    onNavigateBack: () -> Unit,
    initialExpression: String = "",
    isStandaloneUtility: Boolean = false,
    onCreateTransaction: ((amount: Double) -> Unit)? = null
) {
    var expression by rememberSaveable { mutableStateOf(initialExpression) }
    var historyTape by rememberSaveable(stateSaver = CalculationTapeSaver) {
        mutableStateOf(emptyList())
    }
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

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

    val scrollState = rememberScrollState()

    AppScreenContainer(
        isStandalone = true,
        snackbarHostState = snackbarHostState,
        topBar = {
            var showOverflowMenu by remember { mutableStateOf(false) }
            DrilldownTopBar(
                title = "Financial Calculator",
                onNavigateBack = onNavigateBack,
                actions = {
                    if (historyTape.isNotEmpty()) {
                        Box {
                            IconButton(onClick = { showOverflowMenu = true }) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "More Options",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            TopBarOverflowMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false }
                            ) {
                                TopBarOverflowMenuItem(
                                    text = "Clear Tape",
                                    icon = Icons.Default.Delete,
                                    isDestructive = true,
                                    onClick = {
                                        showOverflowMenu = false
                                        historyTape = emptyList()
                                    }
                                )
                            }
                        }
                    }
                }
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
        ) {
            // Upper Expansive Financial Display & Accounting Tape
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.Bottom,
                horizontalAlignment = Alignment.End
            ) {
                // Interactive Accounting Calculation Tape
                if (historyTape.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "CALCULATION TAPE (${historyTape.size})",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = finColors.income,
                            letterSpacing = 1.sp
                        )
                        Text(
                            text = "Tap item to reuse",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            fontSize = 11.sp
                        )
                    }

                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(horizontal = 2.dp)
                    ) {
                        items(
                            items = historyTape,
                            key = { it.id },
                            contentType = { "CALCULATION_TAPE_ITEM" }
                        ) { item ->
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        val resultStr =
                                            MathExpressionEvaluator.formatResult(item.result)
                                        expression =
                                            if (expression.isBlank() || expression == "0") {
                                                resultStr
                                            } else if (expression.last() in "+-×*÷/(") {
                                                expression + resultStr
                                            } else {
                                                resultStr
                                            }
                                    }
                            ) {
                                Column(
                                    modifier = Modifier.padding(
                                        horizontal = 12.dp,
                                        vertical = 8.dp
                                    )
                                ) {
                                    Text(
                                        text = item.expression,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    val formattedTapeAmount = if (item.result < 0.0) {
                                        "-${formatter.currencySymbol}${
                                            String.format(
                                                Locale.US,
                                                "%,.2f",
                                                -item.result
                                            )
                                        }"
                                    } else {
                                        "${formatter.currencySymbol}${
                                            String.format(
                                                Locale.US,
                                                "%,.2f",
                                                item.result
                                            )
                                        }"
                                    }
                                    Text(
                                        text = "= $formattedTapeAmount",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = finColors.income
                                    )
                                }
                            }
                        }
                    }
                }

                // Bracket Depth & Syntax Status Pill
                AnimatedVisibility(
                    visible = unclosedBrackets != 0,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
                        modifier = Modifier.padding(bottom = 10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            val bracketText = if (unclosedBrackets > 0) {
                                "$unclosedBrackets unclosed bracket${if (unclosedBrackets > 1) "s" else ""}"
                            } else {
                                "Mismatched bracket syntax"
                            }
                            Text(
                                text = bracketText,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }

                // Active Expression Display
                Text(
                    text = expression.ifBlank { "0" },
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontFeatureSettings = "tnum"
                    ),
                    color = if (expression.isBlank()) {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    textAlign = TextAlign.End,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(6.dp))

                // Evaluated Live Result Display
                if (evaluatedAmount != null && expression.isNotBlank()) {
                    val formattedLiveAmount = if (evaluatedAmount < 0.0) {
                        "-${formatter.currencySymbol}${
                            String.format(
                                Locale.US,
                                "%,.2f",
                                -evaluatedAmount
                            )
                        }"
                    } else {
                        "${formatter.currencySymbol}${
                            String.format(
                                Locale.US,
                                "%,.2f",
                                evaluatedAmount
                            )
                        }"
                    }
                    Text(
                        text = "= $formattedLiveAmount",
                        style = MaterialTheme.financialTypography.large.copy(
                            fontWeight = FontWeight.Bold,
                            color = finColors.income,
                            fontSize = 32.sp
                        ),
                        textAlign = TextAlign.End,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else if (unclosedBrackets > 0) {
                    Text(
                        text = "Waiting for closing bracket",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        textAlign = TextAlign.End,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else if (expression.isNotBlank() && unclosedBrackets == 0) {
                    val trimmed = expression.trimEnd()
                    val endsWithOperator = trimmed.isNotEmpty() && trimmed.last() in "+-×*÷/("
                    if (!endsWithOperator) {
                        val isDivByZero = MathExpressionEvaluator.isLikelyDivideByZero(expression)
                        Text(
                            text = if (isDivByZero) "Cannot divide by zero" else "Invalid expression",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.End,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Spacer(modifier = Modifier.height(20.dp))
                    }
                } else {
                    Spacer(modifier = Modifier.height(20.dp))
                }
            }

            if (isStandaloneUtility && evaluatedAmount != null && evaluatedAmount != 0.0 && unclosedBrackets == 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = if (evaluatedAmount < 0.0) Arrangement.SpaceBetween else Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (evaluatedAmount < 0.0) {
                        Text(
                            text = "Positive value sent to New Transaction",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            val formatted = String.format(Locale.US, "%.2f", evaluatedAmount)
                            copyPlainText(context, "Amount", formatted)
                            scope.launch {
                                snackbarHostState.showSnackbar("Copied $formatted")
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Copy Result", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Embedded Financial Calculator Keypad (Dynamically expanded with 56dp height and Tape hook)
            FinancialCalculatorKeypad(
                expression = expression,
                onExpressionChange = { expression = it },
                onSaveTransaction = {
                    val result = evaluatedAmount ?: expression.toDoubleOrNull() ?: 0.0
                    if (result != 0.0 && unclosedBrackets == 0) {
                        if (isStandaloneUtility) {
                            onCreateTransaction?.invoke(abs(result))
                        } else {
                            onConfirmResult(result)
                        }
                    }
                },
                actionButtonColor = MaterialTheme.colorScheme.primary,
                showPreviewDisplay = false,
                buttonHeight = 56.dp,
                onEqualsEvaluated = { exp, res ->
                    if (exp.isNotBlank() && res != 0.0) {
                        historyTape = listOf(
                            CalculationTapeItem(
                                expression = exp,
                                result = res
                            )
                        ) + historyTape
                    }
                },
                actionButtonText = if (isStandaloneUtility) {
                    if (unclosedBrackets > 0) "Close Brackets" else "New Transaction"
                } else if (evaluatedAmount != null && evaluatedAmount != 0.0 && unclosedBrackets == 0) {
                    val formattedActionAmount = if (evaluatedAmount < 0.0) {
                        "-${formatter.currencySymbol}${
                            String.format(
                                Locale.US,
                                "%.2f",
                                -evaluatedAmount
                            )
                        }"
                    } else {
                        "${formatter.currencySymbol}${
                            String.format(
                                Locale.US,
                                "%.2f",
                                evaluatedAmount
                            )
                        }"
                    }
                    "Use $formattedActionAmount"
                } else if (unclosedBrackets > 0) {
                    "Close Brackets"
                } else {
                    "Use Amount"
                }
            )

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
