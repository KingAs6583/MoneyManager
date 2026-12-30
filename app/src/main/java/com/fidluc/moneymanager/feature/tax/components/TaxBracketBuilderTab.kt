package com.fidluc.moneymanager.feature.tax.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.domain.tax.TaxBracketModel
import com.fidluc.moneymanager.ui.theme.financialColors

/**
 * Individual row item representing a tax bracket slab in the multi-row builder.
 */
@Composable
fun TaxBracketRowItem(
    bracket: TaxBracketModel,
    canDelete: Boolean,
    onUpdate: (TaxBracketModel) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    rowKey: Any = 0,
    onValidationChange: (hasInvalidUpTo: Boolean, hasInvalidRate: Boolean) -> Unit = { _, _ -> }
) {
    val finColors = MaterialTheme.financialColors
    var upToStr by remember(rowKey) {
        mutableStateOf(
            if (bracket.upTo >= 1.0E11) "Max (Infinity)" else bracket.upTo.toLong().toString()
        )
    }
    var rateStr by remember(rowKey) {
        mutableStateOf(bracket.rate.toString())
    }

    Card(
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(
                alpha = 0.35f
            )
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val upToInvalid = upToStr.isNotBlank() &&
                    !upToStr.contains("Max", ignoreCase = true) &&
                    FinancialMathUtils.parseDecimalInput(upToStr)
                        ?.takeIf { v -> v.isFinite() && v >= 0.0 } == null
            val rateInvalid = rateStr.isNotBlank() &&
                    FinancialMathUtils.parseDecimalInput(rateStr)
                        ?.takeIf { v -> v.isFinite() && v in 0.0..100.0 } == null
            OutlinedTextField(
                value = upToStr,
                onValueChange = {
                    upToStr = it
                    val nextUpToInvalid = it.isNotBlank() &&
                            !it.contains("Max", ignoreCase = true) &&
                            FinancialMathUtils.parseDecimalInput(it)
                                ?.takeIf { v -> v.isFinite() && v >= 0.0 } == null
                    onValidationChange(nextUpToInvalid, rateInvalid)
                    val parsedUpTo = if (it.contains(
                            "Max",
                            ignoreCase = true
                        ) || it.isBlank()
                    ) {
                        1.0E12
                    } else {
                        FinancialMathUtils.parseDecimalInput(it)
                            ?.takeIf { v -> v.isFinite() && v >= 0.0 }
                    }
                    if (parsedUpTo != null) {
                        onUpdate(bracket.copy(upTo = parsedUpTo))
                    }
                },
                label = { Text("Slab Limit") },
                isError = upToInvalid,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1.5f)
            )

            OutlinedTextField(
                value = rateStr,
                onValueChange = {
                    rateStr = it
                    val nextRateInvalid = it.isNotBlank() &&
                            FinancialMathUtils.parseDecimalInput(it)
                                ?.takeIf { v -> v.isFinite() && v in 0.0..100.0 } == null
                    onValidationChange(upToInvalid, nextRateInvalid)
                    val parsedRate = FinancialMathUtils.parseDecimalInput(it)
                        ?.takeIf { v -> v.isFinite() && v in 0.0..100.0 }
                    if (parsedRate != null) {
                        onUpdate(bracket.copy(rate = parsedRate))
                    }
                },
                label = { Text("Rate %") },
                isError = rateInvalid,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f)
            )

            IconButton(
                onClick = onDelete,
                enabled = canDelete
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete Slab",
                    tint = if (canDelete) finColors.expense else MaterialTheme.colorScheme.onSurfaceVariant.copy(
                        alpha = 0.3f
                    ),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
