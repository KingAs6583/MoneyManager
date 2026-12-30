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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.flowWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.EditorTopBar
import com.fidluc.moneymanager.core.ui.components.EntityMissingState
import com.fidluc.moneymanager.core.ui.components.LoadingActionButton
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.components.rememberCurrencyVisualTransformation
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.NumericInputGrouping
import com.fidluc.moneymanager.data.database.model.AssetBookValueTuple
import com.fidluc.moneymanager.feature.investments.InvestmentsViewModel
import com.fidluc.moneymanager.ui.theme.financialColors

private sealed interface LiquidateAssetLoadState {
    data object Loading : LiquidateAssetLoadState
    data object Missing : LiquidateAssetLoadState
    data class Loaded(val asset: AssetBookValueTuple) : LiquidateAssetLoadState
}

private val DISPOSAL_TYPE_OPTIONS = listOf(
    "SOLD" to "Sold / Sold to Buyer",
    "SCRAPPED" to "Scrapped / Written Off",
    "DONATED" to "Donated"
)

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

    val lifecycleOwner = LocalLifecycleOwner.current
    val assetLoadState by produceState<LiquidateAssetLoadState>(
        initialValue = LiquidateAssetLoadState.Loading,
        key1 = assetId,
        key2 = viewModel,
        key3 = lifecycleOwner
    ) {
        viewModel.observeAssetBookValueById(assetId)
            .flowWithLifecycle(lifecycleOwner.lifecycle, Lifecycle.State.STARTED)
            .collect { loaded ->
                value = if (loaded != null) {
                    LiquidateAssetLoadState.Loaded(loaded)
                } else {
                    LiquidateAssetLoadState.Missing
                }
            }
    }
    val asset = (assetLoadState as? LiquidateAssetLoadState.Loaded)?.asset
    val auxiliaryState by viewModel.auxiliaryUiState.collectAsStateWithLifecycle()
    val isDisposing by viewModel.isDisposingAsset.collectAsStateWithLifecycle()

    val destinationAccounts = auxiliaryState.bankAccounts

    var selectedType by rememberSaveable { mutableStateOf("SOLD") } // "SOLD", "SCRAPPED", "DONATED"
    var grossPriceText by rememberSaveable { mutableStateOf("") }
    var sellingFeeText by rememberSaveable { mutableStateOf("") }
    var selectedAccountId by rememberSaveable { mutableStateOf<Long?>(null) }
    var notesText by rememberSaveable { mutableStateOf("") }
    var validationError by rememberSaveable { mutableStateOf<String?>(null) }
    var showDisposeConfirmDialog by rememberSaveable { mutableStateOf(false) }

    val netBookValue = asset?.netBookValue ?: 0.0
    val grossPriceRaw = remember(grossPriceText) {
        FinancialMathUtils.parseDecimalInput(grossPriceText)
    }
    val sellingFeeRaw = remember(sellingFeeText) {
        FinancialMathUtils.parseDecimalInput(sellingFeeText)
    }
    val grossValid =
        grossPriceText.isBlank() || (grossPriceRaw != null && grossPriceRaw.isFinite() && grossPriceRaw >= 0.0)
    val feeValid =
        sellingFeeText.isBlank() || (sellingFeeRaw != null && sellingFeeRaw.isFinite() && sellingFeeRaw >= 0.0)
    val grossPrice = if (grossValid) grossPriceRaw ?: 0.0 else 0.0
    val sellingFee = if (feeValid) sellingFeeRaw ?: 0.0 else 0.0
    val netProceeds = if (selectedType == "SOLD") grossPrice - sellingFee else -sellingFee
    val diff = netProceeds - netBookValue
    val needsAccountForNetProceeds =
        (selectedType == "SOLD" && netProceeds != 0.0) || (selectedType != "SOLD" && sellingFee > 0.0)

    val currentError = when {
        asset == null -> "Asset is still loading or no longer available."
        selectedType == "SOLD" && (!grossValid || grossPrice <= 0.0) ->
            "Enter a valid gross sale price greater than 0."

        !feeValid ->
            "Enter a valid fee amount."

        needsAccountForNetProceeds && selectedAccountId == null ->
            if (netProceeds > 0.0) {
                "Select a bank account to deposit the net proceeds."
            } else {
                "Select a bank account to pay the disposal fees."
            }

        else -> null
    }

    LaunchedEffect(currentError) {
        if (currentError == null) validationError = null
    }

    if (assetLoadState is LiquidateAssetLoadState.Loading) {
        EntityMissingState(
            title = "Liquidate Asset",
            subtitle = "Loading",
            message = "Loading asset details...",
            isLoading = true,
            onNavigateBack = onNavigateBack,
            modifier = modifier
        )
        return
    }
    if (asset == null) {
        EntityMissingState(
            title = "Liquidate Asset",
            subtitle = "Not found",
            message = "This physical asset is no longer active or has been removed.",
            actionLabel = "Go Back",
            onAction = onNavigateBack,
            onNavigateBack = onNavigateBack,
            modifier = modifier
        )
        return
    }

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
            val currencyVisualTransformation = rememberCurrencyVisualTransformation()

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
                    DISPOSAL_TYPE_OPTIONS.forEach { (type, label) ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = {
                                selectedType = type
                                if (type != "SOLD") {
                                    grossPriceText = ""
                                }
                                validationError = null
                            },
                            label = {
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }
                }
            }

            if (selectedType == "SOLD") {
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

                // Destination / Funding Bank Account
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (netProceeds < 0.0) "Pay Net Fees From" else "Deposit Net Proceeds To",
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
                                label = {
                                    Text(
                                        text = acc.name,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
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
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                            color = when {
                                diff > 0.0001 -> finColors.income
                                diff < -0.0001 -> finColors.expense
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                        )
                        val diffText = formatter.formatSigned(diff)
                        Text(
                            text = diffText,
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

                // S6-Q2: Optional disposal fees & funding account on SCRAPPED / DONATED.
                MoneyManagerTextField(
                    value = sellingFeeText,
                    onValueChange = {
                        sellingFeeText =
                            NumericInputGrouping.sanitizeDecimalInput(it, maxDecimals = 2)
                    },
                    label = "Disposal Fees (${formatter.currencySymbol}) (Optional)",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    visualTransformation = currencyVisualTransformation,
                    modifier = Modifier.fillMaxWidth()
                )

                if (sellingFee > 0.0) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Pay Fees From",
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
                                    label = {
                                        Text(
                                            text = acc.name,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }

            MoneyManagerTextField(
                value = notesText,
                onValueChange = { notesText = it },
                label = "Disposal Notes (Optional)",
                modifier = Modifier.fillMaxWidth()
            )

            validationError?.let { msg ->
                Text(
                    text = msg,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium
                )
            }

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
                    Text(
                        text = "Cancel",
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                LoadingActionButton(
                    text = if (selectedType == "SOLD") "Confirm Sale" else "Confirm Disposal",
                    isLoading = isDisposing,
                    onClick = {
                        if (currentError != null) {
                            validationError = currentError
                        } else {
                            validationError = null
                            showDisposeConfirmDialog = true
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (selectedType == "SOLD") MaterialTheme.colorScheme.primary else finColors.expense,
                        contentColor = if (selectedType == "SOLD") MaterialTheme.colorScheme.onPrimary else finColors.onExpense
                    ),
                    modifier = Modifier.weight(1f)
                )

                val currentAsset = asset
                if (showDisposeConfirmDialog) {
                    ConfirmationDialog(
                        title = if (selectedType == "SOLD") "Confirm Asset Sale" else "Confirm Asset Disposal",
                        message = if (selectedType == "SOLD") {
                            "Record sale of '${currentAsset.name}' and book realized gain/loss in the ledger?"
                        } else {
                            "Write off '${currentAsset.name}' as $selectedType? This recognizes a 100% disposal loss and closes the asset."
                        },
                        confirmButtonText = if (selectedType == "SOLD") "Confirm Sale" else "Confirm Disposal",
                        isDestructive = selectedType != "SOLD",
                        onConfirm = {
                            showDisposeConfirmDialog = false
                            viewModel.disposeAsset(
                                assetId = currentAsset.assetId,
                                disposalType = selectedType,
                                grossSalePrice = if (selectedType == "SOLD") grossPrice else 0.0,
                                sellingFees = sellingFee,
                                destinationAccountId = if (needsAccountForNetProceeds) selectedAccountId else null,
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
