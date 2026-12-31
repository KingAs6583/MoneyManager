package com.fidluc.moneymanager.feature.investments.portfolio

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.MoneyManagerDatePickerDialog
import com.fidluc.moneymanager.core.ui.components.SearchableBottomSheetSelector
import com.fidluc.moneymanager.core.ui.components.rememberCurrencyVisualTransformation
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.NumericInputGrouping
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.ui.theme.financialColors

enum class CorporateActionMode {
    DIVIDEND,
    STOCK_SPLIT,
    BONUS_SHARES
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordCorporateActionScreen(
    symbol: String,
    brokerAccounts: List<AccountEntity>,
    bankAccounts: List<AccountEntity>,
    currentQuantity: Double,
    onNavigateBack: () -> Unit,
    onRecordDividend: (brokerAccountId: Long?, destinationBankId: Long, grossAmount: Double, taxWithheld: Double, notes: String) -> Unit,
    onRecordSplit: (brokerAccountId: Long?, ratioNumerator: Double, ratioDenominator: Double, notes: String) -> Unit,
    onRecordBonus: (brokerAccountId: Long?, bonusNumerator: Double, bonusDenominator: Double, notes: String) -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    submissionResetKey: Int = 0,
    brokerQuantities: Map<Long, Double> = emptyMap(),
    actionDate: Long = System.currentTimeMillis(),
    onActionDateChange: ((Long) -> Unit)? = null
) {
    val finColors = MaterialTheme.financialColors
    val formatter = LocalFinancialPrivacyFormatter.current

    var selectedMode by remember { mutableStateOf(CorporateActionMode.DIVIDEND) }

    // Demat Broker selection
    var selectedBrokerId by remember(brokerAccounts) {
        mutableStateOf(if (brokerAccounts.size == 1) brokerAccounts.first().id else null)
    }

    // Bank Account selection (for dividend)
    var selectedBankId by remember { mutableStateOf<Long?>(null) }

    // Dividend Form Fields
    var grossDividendInput by remember { mutableStateOf("") }
    var tdsInput by remember { mutableStateOf("") }

    // Split / Bonus Form Fields
    var ratioNumeratorInput by remember { mutableStateOf("2") }
    var ratioDenominatorInput by remember { mutableStateOf("1") }

    var notesInput by remember { mutableStateOf("") }
    var showActionDatePicker by remember { mutableStateOf(false) }

    val grossAmount = FinancialMathUtils.parseDecimalInput(grossDividendInput) ?: 0.0
    val tdsAmount = if (tdsInput.isBlank()) 0.0 else FinancialMathUtils.parseDecimalInput(tdsInput)
        ?: Double.NaN
    val netCashReceived = if (grossAmount.isFinite() && tdsAmount.isFinite()) {
        (grossAmount - tdsAmount).coerceAtLeast(0.0)
    } else {
        0.0
    }

    val ratioNum = FinancialMathUtils.parseDecimalInput(ratioNumeratorInput) ?: 0.0
    val ratioDen = FinancialMathUtils.parseDecimalInput(ratioDenominatorInput) ?: 0.0

    val displayedQuantity = selectedBrokerId?.let { brokerQuantities[it] } ?: currentQuantity

    val calculatedNewQty = when (selectedMode) {
        CorporateActionMode.DIVIDEND -> displayedQuantity
        CorporateActionMode.STOCK_SPLIT -> {
            if (ratioNum.isFinite() && ratioDen.isFinite() && ratioDen > 0.0) {
                displayedQuantity * (ratioNum / ratioDen)
            } else displayedQuantity
        }

        CorporateActionMode.BONUS_SHARES -> {
            if (ratioNum.isFinite() && ratioDen.isFinite() && ratioDen > 0.0) {
                displayedQuantity + (displayedQuantity * (ratioNum / ratioDen))
            } else displayedQuantity
        }
    }

    val canSubmit = when (selectedMode) {
        CorporateActionMode.DIVIDEND -> grossAmount.isFinite() && grossAmount > 0.0 &&
                tdsAmount.isFinite() && tdsAmount >= 0.0 &&
                tdsAmount < grossAmount &&
                selectedBankId != null

        CorporateActionMode.STOCK_SPLIT, CorporateActionMode.BONUS_SHARES ->
            ratioNum.isFinite() && ratioNum > 0.0 && ratioDen.isFinite() && ratioDen > 0.0
    }

    var showCorporateActionConfirm by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    LaunchedEffect(submissionResetKey) {
        if (submissionResetKey > 0) {
            isSubmitting = false
        }
    }
    val commitAction: () -> Unit = {
        if (!isSubmitting) {
            isSubmitting = true
            when (selectedMode) {
                CorporateActionMode.DIVIDEND -> {
                    val bankId = selectedBankId
                    if (bankId != null) {
                        onRecordDividend(
                            selectedBrokerId,
                            bankId,
                            grossAmount,
                            tdsAmount,
                            notesInput
                        )
                    } else {
                        isSubmitting = false
                    }
                }

                CorporateActionMode.STOCK_SPLIT -> {
                    onRecordSplit(selectedBrokerId, ratioNum, ratioDen, notesInput)
                }

                CorporateActionMode.BONUS_SHARES -> {
                    onRecordBonus(selectedBrokerId, ratioNum, ratioDen, notesInput)
                }
            }
        }
    }

    AppScreenContainer(
        topBar = {
            DrilldownTopBar(
                title = "Corporate Action",
                subtitle = "$symbol • Holding $displayedQuantity Qty",
                onNavigateBack = onNavigateBack,
                showPrivacyToggle = true
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                    ) {
                        Button(
                            onClick = {
                                if (selectedMode == CorporateActionMode.DIVIDEND) {
                                    commitAction()
                                } else {
                                    showCorporateActionConfirm = true
                                }
                            },
                            enabled = canSubmit && !isSubmitting,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (selectedMode == CorporateActionMode.DIVIDEND) finColors.income else MaterialTheme.colorScheme.primary,
                                contentColor = if (selectedMode == CorporateActionMode.DIVIDEND) finColors.onIncome else MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Text(
                                text = when (selectedMode) {
                                    CorporateActionMode.DIVIDEND -> "Record Dividend Payout (${
                                        formatter.format(
                                            grossAmount
                                        )
                                    })"

                                    CorporateActionMode.STOCK_SPLIT -> "Execute Stock Split"
                                    CorporateActionMode.BONUS_SHARES -> "Apply Bonus Issue"
                                },
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        },
        snackbarHostState = snackbarHostState,
        isStandalone = true,
        modifier = Modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            // Mode Selector Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedMode == CorporateActionMode.DIVIDEND,
                    onClick = { selectedMode = CorporateActionMode.DIVIDEND },
                    label = {
                        Text(
                            "Dividend Payout",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = finColors.incomeContainer,
                        selectedLabelColor = finColors.onIncomeContainer
                    )
                )

                FilterChip(
                    selected = selectedMode == CorporateActionMode.STOCK_SPLIT,
                    onClick = {
                        selectedMode = CorporateActionMode.STOCK_SPLIT
                        ratioNumeratorInput = "2"
                        ratioDenominatorInput = "1"
                    },
                    label = {
                        Text(
                            "Stock Split",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )

                FilterChip(
                    selected = selectedMode == CorporateActionMode.BONUS_SHARES,
                    onClick = {
                        selectedMode = CorporateActionMode.BONUS_SHARES
                        ratioNumeratorInput = "1"
                        ratioDenominatorInput = "1"
                    },
                    label = {
                        Text(
                            "Bonus Issue",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Broker Demat Account Selector (if multiple brokers exist)
            if (brokerAccounts.size > 1) {
                SearchableBottomSheetSelector(
                    label = "Holding Demat Account",
                    items = brokerAccounts,
                    selectedItem = brokerAccounts.firstOrNull { it.id == selectedBrokerId },
                    onSelect = { selectedBrokerId = it.id },
                    itemLabel = { it.name },
                    itemKey = { it.id },
                    searchPlaceholder = "Search demat account...",
                    placeholder = "All Demat Accounts"
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            // Mode-specific input fields
            when (selectedMode) {
                CorporateActionMode.DIVIDEND -> {
                    // Bank Account Selector
                    SearchableBottomSheetSelector(
                        label = "Receiving Bank Account *",
                        items = bankAccounts,
                        selectedItem = bankAccounts.firstOrNull { it.id == selectedBankId },
                        onSelect = { selectedBankId = it.id },
                        itemLabel = { it.name },
                        itemKey = { it.id },
                        searchPlaceholder = "Search bank account...",
                        placeholder = "Select Payout Account"
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    val currencyVisualTransformation = rememberCurrencyVisualTransformation()
                    OutlinedTextField(
                        value = grossDividendInput,
                        onValueChange = {
                            grossDividendInput =
                                NumericInputGrouping.sanitizeDecimalInput(it, maxDecimals = 2)
                        },
                        label = { Text("Gross Dividend (${formatter.currencySymbol}) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        visualTransformation = currencyVisualTransformation,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = tdsInput,
                        onValueChange = {
                            tdsInput =
                                NumericInputGrouping.sanitizeDecimalInput(it, maxDecimals = 2)
                        },
                        label = { Text("TDS / Tax (${formatter.currencySymbol})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        visualTransformation = currencyVisualTransformation,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Summary Card for Double-Entry Preview
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(
                                alpha = 0.5f
                            )
                        ),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Net Cash Received in Bank",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formatter.format(netCashReceived),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = finColors.income
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Double-Entry: Debits Bank (+${
                                    formatter.format(
                                        netCashReceived
                                    )
                                }) & Tax (+${formatter.format(if (tdsAmount.isFinite()) tdsAmount else 0.0)}), Credits Dividend Income (${
                                    formatter.format(
                                        if (grossAmount.isFinite()) grossAmount else 0.0
                                    )
                                }).",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                CorporateActionMode.STOCK_SPLIT, CorporateActionMode.BONUS_SHARES -> {
                    val labelNum =
                        if (selectedMode == CorporateActionMode.STOCK_SPLIT) "New Shares (Ratio)" else "Bonus Shares"
                    val labelDen =
                        if (selectedMode == CorporateActionMode.STOCK_SPLIT) "Old Shares (Ratio)" else "Per Existing Shares"

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = ratioNumeratorInput,
                            onValueChange = { ratioNumeratorInput = it },
                            label = { Text(labelNum) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )

                        OutlinedTextField(
                            value = ratioDenominatorInput,
                            onValueChange = { ratioDenominatorInput = it },
                            label = { Text(labelDen) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Holding Impact Card
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(
                                alpha = 0.5f
                            )
                        ),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Position Quantity Impact",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val formattedNewQty = formatter.formatQuantity(calculatedNewQty)
                                Text(
                                    text = "$displayedQuantity → $formattedNewQty Qty",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (selectedMode == CorporateActionMode.STOCK_SPLIT)
                                    "Total cost basis remains preserved; per-share average price adjusts inversely."
                                else
                                    "New bonus shares are credited at zero extra cash outlay; average cost basis adjusts proportionally.",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (onActionDateChange != null) {
                androidx.compose.material3.OutlinedButton(
                    onClick = { showActionDatePicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Action Date: ${DateUtils.formatDate(actionDate)}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            OutlinedTextField(
                value = notesInput,
                onValueChange = { notesInput = it },
                label = { Text("Notes / Reference (Optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showActionDatePicker && onActionDateChange != null) {
        val datePickerState = androidx.compose.material3.rememberDatePickerState(
            initialSelectedDateMillis = DateUtils.localMillisToUtcPickerMillis(actionDate)
        )
        MoneyManagerDatePickerDialog(
            state = datePickerState,
            onDismissRequest = { showActionDatePicker = false },
            onConfirm = { millis ->
                millis?.let {
                    onActionDateChange(DateUtils.utcPickerMillisToLocalStartOfDay(it))
                }
                showActionDatePicker = false
            }
        )
    }

    if (showCorporateActionConfirm) {
        val actionLabel =
            if (selectedMode == CorporateActionMode.STOCK_SPLIT) "Stock Split" else "Bonus Issue"
        ConfirmationDialog(
            title = "Confirm $actionLabel",
            message = "Applying a $ratioNum:$ratioDen $actionLabel will adjust held share quantities and cost basis across your positions. Continue?",
            confirmButtonText = "Apply",
            onConfirm = {
                showCorporateActionConfirm = false
                commitAction()
            },
            onDismiss = { showCorporateActionConfirm = false }
        )
    }
}
