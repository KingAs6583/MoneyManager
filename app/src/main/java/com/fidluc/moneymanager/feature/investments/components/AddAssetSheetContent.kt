package com.fidluc.moneymanager.feature.investments.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AssetCategory
import com.fidluc.moneymanager.ui.theme.financialColors

@Composable
fun AddAssetSheetContent(
    onDismiss: () -> Unit,
    accountsList: List<AccountEntity> = emptyList(),
    onConfirm: (
        name: String,
        category: AssetCategory,
        baseCost: Double,
        frictionalCost: Double,
        amortizationMonths: Int,
        salvageValue: Double,
        quantity: Double,
        quantityUnit: String,
        purityKarats: String,
        includeInNetWorth: Boolean,
        accountId: Long?
    ) -> Unit
) {
    val finColors = MaterialTheme.financialColors
    var nameError by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(AssetCategory.ELECTRONICS) }
    var costText by remember { mutableStateOf("") }
    var frictionalCostText by remember { mutableStateOf("") }
    var monthsText by remember { mutableStateOf("36") }
    var quantityText by remember { mutableStateOf("1.0") }
    var unitText by remember { mutableStateOf("Units") }
    var purityText by remember { mutableStateOf("") }
    var includeInNetWorth by remember { mutableStateOf(true) }
    var showQuantityDetails by remember { mutableStateOf(false) }
    var selectedAccountId by remember { mutableStateOf<Long?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Capitalize Physical Asset",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = "Close")
            }
        }

        Text(
            text = "SECTION 1: ASSET DETAILS",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )

        MoneyManagerPickerRow(
            label = "Asset Category",
            items = AssetCategory.entries,
            selectedItem = selectedCategory,
            onItemSelected = { category ->
                selectedCategory = category
                if (category == AssetCategory.GOLD) {
                    unitText = "Grams"
                    purityText = "24K"
                    showQuantityDetails = true
                }
            },
            itemLabel = { it.name.replace("_", " ") }
        )

        MoneyManagerTextField(
            value = name,
            onValueChange = { name = it; nameError = null },
            label = "Asset Name",
            placeholder = "e.g. MacBook Pro M3 / Gold Bullion",
            singleLine = true,
            isError = nameError != null,
            supportingText = {
                nameError?.let {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            modifier = Modifier.fillMaxWidth()
        )

        Text(
            text = "SECTION 2: VALUATION & ACCOUNTING",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )

        MoneyManagerTextField(
            value = costText,
            onValueChange = { costText = it },
            label = "Purchase Cost",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        MoneyManagerTextField(
            value = frictionalCostText,
            onValueChange = { frictionalCostText = it },
            label = "GST / Fees",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        if (selectedCategory == AssetCategory.GOLD) {
            Text(
                text = "Bullion & Precious Metals do not depreciate (The Gold Rule).",
                style = MaterialTheme.typography.bodySmall,
                color = finColors.gold,
                fontWeight = FontWeight.SemiBold
            )
        } else {
            MoneyManagerTextField(
                value = monthsText,
                onValueChange = { monthsText = it },
                label = "Amortization",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        MoneyManagerPickerRow(
            label = "Payment Account",
            accountsList = accountsList,
            selectedAccountId = selectedAccountId,
            onAccountSelected = { selectedAccountId = it }
        )

        // SECTION 3: QUANTITY & PURITY
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { showQuantityDetails = !showQuantityDetails }
                .padding(vertical = 4.dp)
        ) {
            Text(
                text = "SECTION 3: QUANTITY & PURITY",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = if (showQuantityDetails) "- Hide" else "+ Expand",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }

        AnimatedVisibility(visible = showQuantityDetails) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MoneyManagerTextField(
                        value = quantityText,
                        onValueChange = { quantityText = it },
                        label = "Qty",
                        placeholder = "1.0",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )

                    MoneyManagerTextField(
                        value = unitText,
                        onValueChange = { unitText = it },
                        label = "Unit",
                        placeholder = "Grams / Sq.Ft / Units",
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                MoneyManagerTextField(
                    value = purityText,
                    onValueChange = { purityText = it },
                    label = "Purity",
                    placeholder = "e.g. 24K Gold / 999 Fine",
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Include in Net Worth",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    "Include this asset's value in Net Worth totals",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = includeInNetWorth,
                onCheckedChange = { includeInNetWorth = it }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
        ) {
            Button(
                onClick = {
                    if (name.isBlank()) {
                        nameError = "Asset Name cannot be blank"
                        return@Button
                    }
                    val cost = costText.toDoubleOrNull() ?: 0.0
                    val frictional = frictionalCostText.toDoubleOrNull() ?: 0.0
                    val months =
                        if (selectedCategory == AssetCategory.GOLD) 0 else (monthsText.toIntOrNull()
                            ?: 36)
                    val qty = quantityText.toDoubleOrNull() ?: 1.0
                    if (name.isNotBlank() && cost > 0.0) {
                        onConfirm(
                            name,
                            selectedCategory,
                            cost,
                            frictional,
                            months,
                            0.0,
                            qty,
                            unitText.ifBlank { "Units" },
                            purityText,
                            includeInNetWorth,
                            selectedAccountId
                        )
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text("Capitalize Physical Asset", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
    }
}
