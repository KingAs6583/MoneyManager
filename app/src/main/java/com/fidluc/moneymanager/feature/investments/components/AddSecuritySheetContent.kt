package com.fidluc.moneymanager.feature.investments.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.ui.theme.financialColors

@Composable
fun AddSecuritySheetContent(
    onDismiss: () -> Unit,
    accountsList: List<AccountEntity> = emptyList(),
    onCreateBrokerageAccount: () -> Unit = {},
    onConfirm: (
        symbol: String,
        name: String,
        assetType: String,
        intent: IntentTag,
        quantity: Double,
        averageBuyPrice: Double,
        currentPrice: Double,
        accountId: Long?
    ) -> Unit
) {
    val finColors = MaterialTheme.financialColors
    var symbol by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var selectedIntent by remember { mutableStateOf(IntentTag.LONG_TERM) }
    var selectedAssetType by remember { mutableStateOf("EQUITY") }
    var quantityText by remember { mutableStateOf("") }
    var buyPriceText by remember { mutableStateOf("") }
    var currentPriceText by remember { mutableStateOf("") }
    var selectedAccountId by remember { mutableStateOf<Long?>(null) }

    val assetTypes = remember { listOf("EQUITY", "MUTUAL_FUND", "ETF", "CRYPTO", "BOND") }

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
                "Add Security Position",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = "Close")
            }
        }

        Text(
            text = "SECTION 1: SECURITY DETAILS",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )

        MoneyManagerTextField(
            value = symbol,
            onValueChange = { symbol = it.uppercase() },
            label = "Ticker",
            placeholder = "e.g. RELIANCE / VOO / BTC",
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        MoneyManagerTextField(
            value = name,
            onValueChange = { name = it },
            label = "Name",
            placeholder = "e.g. Reliance Industries Ltd.",
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        // Dual-Intent Selector: LONG_TERM vs TRADING
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Intent",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IntentTag.entries.forEach { intent ->
                    val isSelected = intent == selectedIntent
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedIntent = intent },
                        label = { Text(if (intent == IntentTag.LONG_TERM) "Long-Term Wealth" else "Active Trading") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = if (intent == IntentTag.LONG_TERM) finColors.income.copy(
                                alpha = 0.2f
                            ) else finColors.gold.copy(alpha = 0.2f),
                            selectedLabelColor = if (intent == IntentTag.LONG_TERM) finColors.income else finColors.gold
                        )
                    )
                }
            }
        }

        // Security Asset Type Selector
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Asset Class",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(assetTypes, key = { it }) { type ->
                    val isSelected = type == selectedAssetType
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedAssetType = type },
                        label = { Text(type.replace("_", " ")) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = finColors.walletBlue.copy(alpha = 0.2f),
                            selectedLabelColor = finColors.walletBlue
                        )
                    )
                }
            }
        }

        Text(
            text = "SECTION 2: TRADE & ACCOUNTING",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MoneyManagerTextField(
                value = quantityText,
                onValueChange = { quantityText = it },
                label = "Qty",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            MoneyManagerTextField(
                value = buyPriceText,
                onValueChange = { buyPriceText = it },
                label = "Buy Price",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        MoneyManagerTextField(
            value = currentPriceText,
            onValueChange = { currentPriceText = it },
            label = "Market Price",
            placeholder = "Defaults to buy price if empty",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        if (accountsList.none { it.subType == AccountSubType.BROKERAGE }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "No Brokerage Vault Found",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.SemiBold
                )
                TextButton(onClick = onCreateBrokerageAccount) {
                    Text("+ Create Brokerage Account", fontWeight = FontWeight.Bold)
                }
            }
        }

        MoneyManagerPickerRow(
            label = "Funding Account",
            accountsList = accountsList,
            selectedAccountId = selectedAccountId,
            onAccountSelected = { selectedAccountId = it }
        )

        Spacer(modifier = Modifier.height(8.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
        ) {
            Button(
                onClick = {
                    val qty = quantityText.toDoubleOrNull() ?: 0.0
                    val buyP = buyPriceText.toDoubleOrNull() ?: 0.0
                    val currP =
                        currentPriceText.toDoubleOrNull().takeIf { it != null && it > 0.0 } ?: buyP
                    if (symbol.isNotBlank() && qty > 0.0) {
                        onConfirm(
                            symbol,
                            name.ifBlank { symbol },
                            selectedAssetType,
                            selectedIntent,
                            qty,
                            buyP,
                            currP,
                            selectedAccountId
                        )
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text("Add Security Position", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
fun MoneyManagerPickerRow(
    label: String,
    accountsList: List<AccountEntity>,
    selectedAccountId: Long?,
    onAccountSelected: (Long?) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold
        )
        if (accountsList.isEmpty()) {
            Text(
                text = "No accounts available",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(accountsList, key = { it.id }) { account ->
                    val isSelected = account.id == selectedAccountId
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            onAccountSelected(if (isSelected) null else account.id)
                        },
                        label = {
                            Text(
                                text = account.name,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.financialColors.walletBlue.copy(
                                alpha = 0.2f
                            ),
                            selectedLabelColor = MaterialTheme.financialColors.walletBlue
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun <T> MoneyManagerPickerRow(
    label: String,
    items: List<T>,
    selectedItem: T?,
    onItemSelected: (T) -> Unit,
    itemLabel: (T) -> String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold
        )
        if (items.isEmpty()) {
            Text(
                text = "No items available",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(items) { item ->
                    val isSelected = item == selectedItem
                    FilterChip(
                        selected = isSelected,
                        onClick = { onItemSelected(item) },
                        label = {
                            Text(
                                text = itemLabel(item),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.financialColors.walletBlue.copy(
                                alpha = 0.2f
                            ),
                            selectedLabelColor = MaterialTheme.financialColors.walletBlue
                        )
                    )
                }
            }
        }
    }
}
