package com.fidluc.moneymanager.feature.ledger.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.ui.components.TaxChargesSection
import com.fidluc.moneymanager.core.ui.privacy.FinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity

/**
 * Collapsible section for paycheck deductions (Income) or envelope/asset/tax options (Expense).
 */
@Composable
fun TransactionAdditionalDetailsCard(
    modifier: Modifier = Modifier,
    isIncomeMode: Boolean,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    amountText: String,
    taxAmount: Double,
    frictionalCost: Double,
    onChargesChanged: (tax: Double, frictional: Double) -> Unit,
    envelopes: List<EnvelopeEntity>,
    selectedEnvelopeId: Long?,
    onEnvelopeSelected: (Long) -> Unit,
    activeAssets: List<AssetHoldingEntity>,
    selectedLinkedAssetId: Long?,
    onAssetSelected: (Long) -> Unit,
    formatter: FinancialPrivacyFormatter
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Card(
            onClick = onToggleExpand,
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            border = BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                val headerTitle = if (isIncomeMode) {
                    if (!isExpanded && taxAmount > 0.0) {
                        "Tax / TDS: ${formatter.format(taxAmount)}"
                    } else {
                        "Tax / TDS"
                    }
                } else {
                    val selectedEnvName = envelopes.find { it.id == selectedEnvelopeId }?.name
                    if (!isExpanded) {
                        when {
                            selectedEnvName != null && (taxAmount > 0.0 || frictionalCost > 0.0) ->
                                "Advanced ($selectedEnvName, Tax: ${formatter.format(taxAmount + frictionalCost)})"

                            selectedEnvName != null ->
                                "Envelope: $selectedEnvName"

                            taxAmount > 0.0 || frictionalCost > 0.0 ->
                                "Advanced (Tax: ${formatter.format(taxAmount + frictionalCost)})"

                            else -> "Advanced Options"
                        }
                    } else {
                        "Advanced Options"
                    }
                }

                Text(
                    text = headerTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Icon(
                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        AnimatedVisibility(visible = isExpanded) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(modifier = Modifier.height(8.dp))

                if (!isIncomeMode) {
                    if (envelopes.isNotEmpty()) {
                        TransactionBottomSheetSelector(
                            label = "Budget Envelope (Optional)",
                            items = envelopes,
                            selectedItem = envelopes.find { it.id == selectedEnvelopeId },
                            onSelect = { onEnvelopeSelected(it.id) },
                            itemLabel = { it.name },
                            itemSecondaryLabel = { if (it.isProtected) "Protected Reserve" else "" },
                            itemKey = { it.id },
                            searchPlaceholder = "Search envelope..."
                        )
                        Text(
                            text = "Tags this spend to a budget bucket without moving bank cash",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    if (selectedLinkedAssetId != null && activeAssets.isNotEmpty()) {
                        TransactionBottomSheetSelector(
                            label = "Linked Capital Asset (Optional)",
                            items = activeAssets,
                            selectedItem = activeAssets.find { it.id == selectedLinkedAssetId },
                            onSelect = { onAssetSelected(it.id) },
                            itemLabel = { it.assetName },
                            itemSecondaryLabel = { it.category.name.replace("_", " ") },
                            itemKey = { it.id },
                            searchPlaceholder = "Link physical asset..."
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                }

                TaxChargesSection(
                    baseAmount = FinancialMathUtils.parseDecimalInput(amountText) ?: 0.0,
                    onChargesChanged = { calcTax, calcFrict, _ ->
                        onChargesChanged(calcTax, calcFrict)
                    },
                    currencySymbol = formatter.currencySymbol,
                    initiallyExpanded = taxAmount > 0.0 || frictionalCost > 0.0,
                    isIncomeMode = isIncomeMode,
                    initialTaxAmount = taxAmount,
                    initialFrictionalCost = frictionalCost
                )
            }
        }
    }
}

