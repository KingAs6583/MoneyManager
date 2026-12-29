package com.fidluc.moneymanager.core.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.utils.FinancialMathUtils

/**
 * Horizontally scrollable row of cumulative quick-amount increment chips with optional
 * upper-bound clamping and a "Max" shortcut chip. Enforces a 48.dp minimum touch target
 * and ellipsis protection for narrow viewports at 1.5x font scale.
 */
@Composable
fun QuickAmountChipsRow(
    increments: List<Double>,
    currentAmount: Double,
    currencySymbol: String,
    onAmountSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    maxAmount: Double? = null,
    maxLabel: String = "Max"
) {
    val safeCurrent = if (currentAmount.isFinite() && currentAmount > 0.0) currentAmount else 0.0
    val safeMax = maxAmount?.takeIf { it.isFinite() && it > 0.0 }
    val visibleIncrements = remember(increments, safeMax) {
        if (safeMax != null) increments.filter { it <= safeMax } else increments
    }
    val canAddMore = safeMax == null ||
            FinancialMathUtils.roundFiat(safeCurrent) < FinancialMathUtils.roundFiat(safeMax)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        visibleIncrements.forEach { increment ->
            OutlinedButton(
                onClick = {
                    val rawNext = safeCurrent + increment
                    val next = if (safeMax != null) minOf(safeMax, rawNext) else rawNext
                    onAmountSelected(FinancialMathUtils.formatEditableAmount(next))
                },
                enabled = canAddMore,
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(
                    text = "+$currencySymbol${FinancialMathUtils.formatEditableAmount(increment)}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (safeMax != null) {
            OutlinedButton(
                onClick = {
                    onAmountSelected(FinancialMathUtils.formatEditableAmount(safeMax))
                },
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(
                    text = maxLabel,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
