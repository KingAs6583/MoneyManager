package com.fidluc.moneymanager.feature.investments

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.ui.Alignment
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.ui.theme.financialColors

/**
 * Dedicated full-screen destination for adding stock, ETF, mutual fund, and crypto positions.
 * Eliminates soft-keyboard jitter, flickering, and accidental dismissals inherent to modal bottom sheets.
 * Supports Brokerage Wallet cash deduction, commissions, STT, and opening balances.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSecurityPositionScreen(
    onNavigateBack: () -> Unit,
    brokerageAccounts: List<AccountEntity> = emptyList(),
    onCreateBrokerageAccount: (String) -> Unit = {},
    viewModel: InvestmentsViewModel? = null,
    onConfirm: (
        symbol: String,
        name: String,
        assetType: String,
        intent: IntentTag,
        quantity: Double,
        averageBuyPrice: Double,
        currentPrice: Double,
        brokerageAccountId: Long?,
        brokerageFee: Double,
        taxes: Double,
        isOpeningBalance: Boolean
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    val finColors = MaterialTheme.financialColors
    var symbol by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var selectedIntent by remember { mutableStateOf(IntentTag.LONG_TERM) }
    var selectedAssetType by remember { mutableStateOf("EQUITY") }
    var quantityText by remember { mutableStateOf("") }
    var buyPriceText by remember { mutableStateOf("") }
    var currentPriceText by remember { mutableStateOf("") }

    // Brokerage wallet & fee states
    var isOpeningBalance by remember { mutableStateOf(false) }
    var selectedBrokerAccountId by remember { mutableStateOf(brokerageAccounts.firstOrNull()?.id) }
    var customBrokerName by remember { mutableStateOf("Demat Brokerage Vault") }
    var brokerageFeeText by remember { mutableStateOf("") }
    var taxesText by remember { mutableStateOf("") }

    LaunchedEffect(brokerageAccounts) {
        if (selectedBrokerAccountId == null && brokerageAccounts.isNotEmpty()) {
            selectedBrokerAccountId = brokerageAccounts.first().id
        }
    }

    val assetTypes = remember { listOf("EQUITY", "MUTUAL_FUND", "ETF", "CRYPTO", "BOND") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Add Security Position",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Dual-Intent Selector: LONG_TERM vs TRADING
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Investment Intent",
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

            // Security Asset Class Selector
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

            MoneyManagerTextField(
                value = symbol,
                onValueChange = { symbol = it.uppercase() },
                label = "Symbol / Ticker",
                placeholder = "e.g. RELIANCE, VOO, BTC, HDFCBANK",
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            MoneyManagerTextField(
                value = name,
                onValueChange = { name = it },
                label = "Company / Fund Name",
                placeholder = "e.g. Reliance Industries Ltd.",
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MoneyManagerTextField(
                    value = quantityText,
                    onValueChange = { quantityText = it },
                    label = "Quantity",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                MoneyManagerTextField(
                    value = buyPriceText,
                    onValueChange = { buyPriceText = it },
                    label = "Buy Price (₹)",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            MoneyManagerTextField(
                value = currentPriceText,
                onValueChange = { currentPriceText = it },
                label = "Current Market Price (₹)",
                placeholder = "Defaults to buy price if empty",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Brokerage Wallet & Funding Section
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Pre-Existing Position / Opening Balance",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                "Already held prior to tracking. Zero cash deduction.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isOpeningBalance,
                            onCheckedChange = { isOpeningBalance = it }
                        )
                    }

                    if (!isOpeningBalance) {
                        Text(
                            "Deduct Funds From Brokerage Wallet",
                            style = MaterialTheme.typography.labelSmall
                        )
                        if (brokerageAccounts.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                brokerageAccounts.forEach { acc ->
                                    FilterChip(
                                        selected = selectedBrokerAccountId == acc.id,
                                        onClick = { selectedBrokerAccountId = acc.id },
                                        label = { Text(acc.name, fontSize = 12.sp) }
                                    )
                                }
                            }
                        } else {
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = finColors.gold.copy(
                                        alpha = 0.12f
                                    )
                                ),
                                border = BorderStroke(1.dp, finColors.gold.copy(alpha = 0.4f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Info,
                                            contentDescription = null,
                                            tint = finColors.gold
                                        )
                                        Text(
                                            text = "No Brokerage Vault Found",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Text(
                                        text = "To deduct cash for stock buys, you need a Demat/Brokerage Vault.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    MoneyManagerTextField(
                                        value = customBrokerName,
                                        onValueChange = { customBrokerName = it },
                                        label = "Brokerage Account Name",
                                        placeholder = "e.g. Zerodha / Groww / Demat Vault",
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Button(
                                        onClick = {
                                            val accountName =
                                                customBrokerName.ifBlank { "Demat Brokerage Vault" }
                                            if (viewModel != null) {
                                                viewModel.createDefaultBrokerageAccount(accountName)
                                            } else {
                                                onCreateBrokerageAccount(accountName)
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = finColors.gold),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            "+ Create Brokerage Account",
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MoneyManagerTextField(
                                value = brokerageFeeText,
                                onValueChange = { brokerageFeeText = it },
                                label = "Brokerage Fee (₹)",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f)
                            )
                            MoneyManagerTextField(
                                value = taxesText,
                                onValueChange = { taxesText = it },
                                label = "STT & Taxes (₹)",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        val qty = quantityText.toDoubleOrNull() ?: 0.0
                        val buyP = buyPriceText.toDoubleOrNull() ?: 0.0
                        val fees = brokerageFeeText.toDoubleOrNull() ?: 0.0
                        val taxes = taxesText.toDoubleOrNull() ?: 0.0
                        val totalRequired = (qty * buyP) + fees + taxes
                        if (totalRequired > 0.0) {
                            Text(
                                text = "Total Outflow from Broker: ₹${"%.2f".format(totalRequired)}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = finColors.walletBlue
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    val qty = quantityText.toDoubleOrNull() ?: 0.0
                    val buyP = buyPriceText.toDoubleOrNull() ?: 0.0
                    val currP =
                        currentPriceText.toDoubleOrNull().takeIf { it != null && it > 0.0 } ?: buyP
                    val fees = brokerageFeeText.toDoubleOrNull() ?: 0.0
                    val taxes = taxesText.toDoubleOrNull() ?: 0.0
                    if (symbol.isNotBlank() && qty > 0.0) {
                        onConfirm(
                            symbol,
                            name.ifBlank { symbol },
                            selectedAssetType,
                            selectedIntent,
                            qty,
                            buyP,
                            currP,
                            if (isOpeningBalance) null else selectedBrokerAccountId,
                            fees,
                            taxes,
                            isOpeningBalance
                        )
                    }
                },
                enabled = symbol.isNotBlank() && (quantityText.toDoubleOrNull() ?: 0.0) > 0.0,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text("Add Security Position", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
