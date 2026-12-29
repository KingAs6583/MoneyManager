package com.fidluc.moneymanager.feature.investments.capitalassets

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.EditorTopBar
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.components.rememberCurrencyVisualTransformation
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.NumericInputGrouping
import com.fidluc.moneymanager.feature.investments.InvestmentsViewModel
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlin.math.abs

/**
 * Dedicated Full-Screen Screen for Physical Asset Liquidation & Disposal.
 * Provides double-entry ledger integration and live Realized Capital Gain / Loss previews.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiquidateAssetScreen(
    modifier: Modifier = Modifier,
    assetId: Long,
    viewModel: InvestmentsViewModel,
    onNavigateBack: () -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.userMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val capitalAssetsState by viewModel.capitalAssetsTabUiState.collectAsStateWithLifecycle()
    val auxiliaryState by viewModel.auxiliaryUiState.collectAsStateWithLifecycle()

    val asset = remember(capitalAssetsState, assetId) {
        capitalAssetsState.capitalizedAssets.find { it.assetId == assetId }
    }
    val destinationAccounts = auxiliaryState.bankAccounts

    var selectedType by remember { mutableStateOf("SOLD") } // "SOLD", "SCRAPPED", "DONATED"
    var grossPriceText by remember { mutableStateOf("") }
    var sellingFeeText by remember { mutableStateOf("") }
    var selectedAccountId by remember { mutableStateOf<Long?>(null) }
    var notesText by remember { mutableStateOf("") }

    val netBookValue = asset?.netBookValue ?: 0.0
    val grossPriceRaw = remember(grossPriceText) { grossPriceText.toDoubleOrNull() }
    val sellingFeeRaw = remember(sellingFeeText) { sellingFeeText.toDoubleOrNull() }
    val grossValid =
        grossPriceText.isBlank() || (grossPriceRaw != null && grossPriceRaw.isFinite() && grossPriceRaw >= 0.0)
    val feeValid =
        sellingFeeText.isBlank() || (sellingFeeRaw != null && sellingFeeRaw.isFinite() && sellingFeeRaw >= 0.0)
    val grossPrice = if (grossValid) grossPriceRaw ?: 0.0 else 0.0
    val sellingFee = if (feeValid) sellingFeeRaw ?: 0.0 else 0.0
    val netProceeds =
        if (selectedType == "SOLD") grossPrice - sellingFee else -sellingFee
    val diff = netProceeds - netBookValue

    AppScreenContainer(
        topBar = {
            EditorTopBar(
                title = "Liquidate Asset",
                onDismiss = onNavigateBack,
                actions = {
                    InfoIconButton(
                        topic = HelpTopic.ASSET_LIQUIDATION,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            )
        },
        snackbarHostState = snackbarHostState,
        isStandalone = true,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .imePadding()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Disposal Type Selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Disposal Type",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "SOLD" to "Sold / Sold to Buyer",
                        "SCRAPPED" to "Scrapped / Written Off",
                        "DONATED" to "Donated"
                    ).forEach { (type, label) ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = {
                                selectedType = type
                                if (type != "SOLD") {
                                    grossPriceText = ""
                                    sellingFeeText = ""
                                }
                            },
                            label = { Text(label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }
                }
            }

            if (selectedType == "SOLD") {
                val currencyVisualTransformation = rememberCurrencyVisualTransformation()
                MoneyManagerTextField(
                    value = grossPriceText,
                    onValueChange = {
                        grossPriceText =
                            NumericInputGrouping.sanitizeDecimalInput(it, maxDecimals = 2)
                    },
                    label = "Gross Sale Price (${formatter.currencySymbol})",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    visualTransformation = currencyVisualTransformation,
                    modifier = Modifier.fillMaxWidth()
                )

                MoneyManagerTextField(
                    value = sellingFeeText,
                    onValueChange = {
                        sellingFeeText =
                            NumericInputGrouping.sanitizeDecimalInput(it, maxDecimals = 2)
                    },
                    label = "Commission / Selling Fees (${formatter.currencySymbol}) (Optional)",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    visualTransformation = currencyVisualTransformation,
                    modifier = Modifier.fillMaxWidth()
                )

                // Destination Bank Account
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Deposit Net Proceeds To",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        destinationAccounts.forEach { acc ->
                            FilterChip(
                                selected = selectedAccountId == acc.id,
                                onClick = { selectedAccountId = acc.id },
                                label = { Text(acc.name, fontSize = 12.sp) }
                            )
                        }
                    }
                }

                // Live Gain / Loss preview badge
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = when {
                        diff > 0.0001 -> finColors.income.copy(alpha = 0.15f)
                        diff < -0.0001 -> finColors.expense.copy(alpha = 0.15f)
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when {
                                diff > 0.0001 -> "Realized Capital Gain"
                                diff < -0.0001 -> "Realized Capital Loss"
                                else -> "Break-even (No Gain/Loss)"
                            },
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = when {
                                diff > 0.0001 -> finColors.income
                                diff < -0.0001 -> finColors.expense
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                        )
                        Text(
                            text = "${if (diff >= 0) "+" else "-"}${formatter.format(abs(diff))}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = when {
                                diff > 0.0001 -> finColors.income
                                diff < -0.0001 -> finColors.expense
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }
            } else {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = finColors.expense.copy(alpha = 0.1f)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Remaining book value of ${formatter.format(netBookValue)} will be recognized as a 100% disposal loss in the ledger. Zero cash proceeds.",
                        fontSize = 13.sp,
                        color = finColors.expense,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }

            MoneyManagerTextField(
                value = notesText,
                onValueChange = { notesText = it },
                label = "Disposal Notes (Optional)",
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onNavigateBack,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text("Cancel", fontWeight = FontWeight.SemiBold)
                }

                var showDisposeConfirmDialog by remember { mutableStateOf(false) }
                val isFeeWithinGross = sellingFee <= grossPrice
                val saleFieldsValid = selectedType != "SOLD" ||
                        (grossValid && feeValid && grossPrice > 0.0 && isFeeWithinGross && (netProceeds <= 0.0 || selectedAccountId != null))
                Button(
                    onClick = { showDisposeConfirmDialog = true },
                    enabled = asset != null && saleFieldsValid,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (selectedType == "SOLD") MaterialTheme.colorScheme.primary else finColors.expense,
                        contentColor = if (selectedType == "SOLD") MaterialTheme.colorScheme.onPrimary else finColors.onExpense
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text(
                        text = if (selectedType == "SOLD") "Confirm Sale" else "Confirm Disposal",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }

                if (showDisposeConfirmDialog && asset != null) {
                    ConfirmationDialog(
                        title = if (selectedType == "SOLD") "Confirm Asset Sale" else "Confirm Asset Disposal",
                        message = if (selectedType == "SOLD") {
                            "Record sale of '${asset.name}' and book realized gain/loss in the ledger?"
                        } else {
                            "Write off '${asset.name}' as $selectedType? This recognizes a 100% disposal loss and closes the asset."
                        },
                        confirmButtonText = if (selectedType == "SOLD") "Confirm Sale" else "Confirm Disposal",
                        isDestructive = selectedType != "SOLD",
                        onConfirm = {
                            showDisposeConfirmDialog = false
                            viewModel.disposeAsset(
                                assetId = asset.assetId,
                                disposalType = selectedType,
                                grossSalePrice = if (selectedType == "SOLD") grossPrice else 0.0,
                                sellingFees = if (selectedType == "SOLD") sellingFee else 0.0,
                                destinationAccountId = if (selectedType == "SOLD") selectedAccountId else null,
                                notes = notesText,
                                onSuccess = onNavigateBack
                            )
                        },
                        onDismiss = { showDisposeConfirmDialog = false }
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
