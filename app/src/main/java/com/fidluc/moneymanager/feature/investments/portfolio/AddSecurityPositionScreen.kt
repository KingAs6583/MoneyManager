package com.fidluc.moneymanager.feature.investments.portfolio

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.EditorTopBar
import com.fidluc.moneymanager.core.ui.components.InlineDisclaimerStrip
import com.fidluc.moneymanager.core.ui.components.MoneyManagerDatePickerDialog
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.feature.investments.InvestmentsViewModel
import java.util.Calendar

/**
 * Dedicated full-screen destination for adding stock, ETF, mutual fund, crypto,
 * and Fixed Income (Fixed Deposits, Recurring Deposits, Government Bonds, SGBs) positions.
 * Eliminates soft-keyboard jitter and provides live maturity / coupon previews.
 */
private val SECURITY_ASSET_TYPES =
    listOf("EQUITY", "MUTUAL_FUND", "FIXED_DEPOSIT", "BOND", "ETF")
private val COMPOUNDING_OPTIONS = listOf("MONTHLY", "QUARTERLY", "SEMI_ANNUAL", "ANNUAL")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSecurityPositionScreen(
    modifier: Modifier = Modifier,
    onNavigateBack: () -> Unit,
    brokerageAccounts: List<AccountEntity> = emptyList(),
    brokerBalances: Map<Long, Double> = emptyMap(),
    bankAccounts: List<AccountEntity> = emptyList(),
    onCreateBrokerageAccount: (String) -> Unit = {},
    viewModel: InvestmentsViewModel? = null,
    snackbarHostState: SnackbarHostState? = null,
    initialAssetType: String = "EQUITY",
    initialSymbol: String = "",
    initialCompanyName: String = "",
    initialPrice: Double? = null,
    editingPosition: com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity? = null,
    onUpdateFixedIncome: (
        positionId: Long,
        symbol: String,
        name: String,
        assetType: String,
        interestRate: Double,
        startDate: Long,
        maturityDate: Long?,
        compoundingFrequency: String,
        isCumulative: Boolean,
        faceValue: Double,
        payoutBankAccountId: Long?
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _ -> },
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
        isOpeningBalance: Boolean,
        interestRate: Double,
        maturityDate: Long?,
        startDate: Long,
        compoundingFrequency: String,
        isCumulative: Boolean,
        faceValue: Double,
        payoutBankAccountId: Long?
    ) -> Unit
) {
    val isEditMode = editingPosition != null
    val resolvedInitialPrice = editingPosition?.averageBuyPrice?.takeIf { it > 0.0 }?.toString()
        ?: initialPrice?.takeIf { it > 0.0 }?.toString()
        ?: ""
    var symbol by remember(editingPosition?.id, initialSymbol) {
        mutableStateOf(editingPosition?.symbol ?: initialSymbol)
    }
    var name by remember(editingPosition?.id, initialCompanyName) {
        mutableStateOf(editingPosition?.name ?: initialCompanyName)
    }
    var selectedIntent by remember(editingPosition?.id) {
        mutableStateOf(editingPosition?.intentTag ?: IntentTag.LONG_TERM)
    }
    var selectedAssetType by remember(editingPosition?.id, initialAssetType) {
        mutableStateOf((editingPosition?.assetType ?: initialAssetType).ifBlank { "EQUITY" }
            .uppercase())
    }
    var quantityText by remember(editingPosition?.id) {
        mutableStateOf(
            editingPosition?.quantity?.takeIf { it > 0.0 }?.let {
                if (it % 1.0 == 0.0) it.toLong().toString() else it.toString()
            } ?: ""
        )
    }
    var amountText by remember { mutableStateOf("") }
    var buyPriceText by remember(editingPosition?.id, resolvedInitialPrice) {
        mutableStateOf(resolvedInitialPrice)
    }
    var currentPriceText by remember(editingPosition?.id, resolvedInitialPrice) {
        mutableStateOf(
            editingPosition?.currentPrice?.takeIf { it > 0.0 }?.toString() ?: resolvedInitialPrice
        )
    }
    var equityCurrentPriceText by remember(editingPosition?.id, resolvedInitialPrice) {
        mutableStateOf(
            editingPosition?.currentPrice?.takeIf { it > 0.0 }?.toString() ?: resolvedInitialPrice
        )
    }

    var interestRateText by remember(editingPosition?.id) {
        mutableStateOf(editingPosition?.interestRate?.takeIf { it > 0.0 }?.toString() ?: "")
    }
    var tenureMonthsText by remember(editingPosition?.id) {
        val computed = editingPosition?.let { pos ->
            val mat = pos.maturityDate
            if (mat != null && mat > pos.startDate) {
                val startCal = Calendar.getInstance().apply { timeInMillis = pos.startDate }
                val matCal = Calendar.getInstance().apply { timeInMillis = mat }
                val months = (matCal.get(Calendar.YEAR) - startCal.get(Calendar.YEAR)) * 12 +
                        (matCal.get(Calendar.MONTH) - startCal.get(Calendar.MONTH))
                months.takeIf { it > 0 }?.toString()
            } else null
        }
        mutableStateOf(computed ?: "12")
    }
    var compoundingFrequency by remember(editingPosition?.id) {
        mutableStateOf(editingPosition?.compoundingFrequency?.ifBlank { "QUARTERLY" }
            ?: "QUARTERLY")
    }
    var isCumulative by remember(editingPosition?.id) {
        mutableStateOf(editingPosition?.isCumulative ?: true)
    }
    var tenureMonthsEdited by remember(editingPosition?.id) {
        mutableStateOf(false)
    }
    var startDateEdited by remember(editingPosition?.id) {
        mutableStateOf(false)
    }
    var faceValueText by remember(editingPosition?.id) {
        mutableStateOf(
            if (editingPosition != null) {
                if (editingPosition.faceValue == 0.0) "0" else editingPosition.faceValue.toString()
            } else {
                "1000"
            }
        )
    }
    var selectedPayoutBankAccountId by remember(editingPosition?.id) {
        mutableStateOf(editingPosition?.payoutBankAccountId)
    }

    var startTimestamp by remember(editingPosition?.id) {
        mutableLongStateOf(editingPosition?.startDate?.takeIf { it > 0L }
            ?: System.currentTimeMillis())
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var isOpeningBalance by remember { mutableStateOf(false) }
    var selectedBrokerAccountId by remember { mutableStateOf<Long?>(null) }
    var customBrokerName by remember { mutableStateOf("Demat Brokerage Vault") }
    var brokerageFeeText by remember { mutableStateOf("") }
    var taxesText by remember { mutableStateOf("") }

    val isFixedDeposit = selectedAssetType == "FIXED_DEPOSIT"
    val isBond = selectedAssetType == "BOND" || (isEditMode && selectedAssetType == "SGB")
    val isFixedIncome = isFixedDeposit || isBond

    val assetTypes =
        SECURITY_ASSET_TYPES
    val compoundingOptions = COMPOUNDING_OPTIONS

    val isFormValid = remember(
        editingPosition,
        isEditMode,
        isFixedDeposit,
        isBond,
        isFixedIncome,
        isOpeningBalance,
        symbol,
        buyPriceText,
        quantityText,
        interestRateText,
        tenureMonthsText,
        faceValueText,
        brokerageFeeText,
        taxesText,
        selectedPayoutBankAccountId,
        selectedBrokerAccountId
    ) {
        val price = FinancialMathUtils.parseDecimalInput(buyPriceText)
        val qty = FinancialMathUtils.parseDecimalInput(quantityText)
        val rateValid = !isFixedIncome || interestRateText.isBlank() ||
                (FinancialMathUtils.parseDecimalInput(interestRateText)?.let { it >= 0.0 } == true)
        val tenureValid = !isFixedIncome || tenureMonthsText.isBlank() ||
                (tenureMonthsText.trim().toIntOrNull()?.let { it > 0 } == true)
        val faceValueValid = !isBond || faceValueText.isBlank() ||
                (FinancialMathUtils.parseDecimalInput(faceValueText)?.let {
                    it > 0.0 || (isEditMode && it == 0.0 && editingPosition.faceValue == 0.0)
                } == true)
        val feeValid = isOpeningBalance || isFixedIncome || brokerageFeeText.isBlank() ||
                (FinancialMathUtils.parseDecimalInput(brokerageFeeText)?.let { it >= 0.0 } == true)
        val taxValid = isOpeningBalance || isFixedIncome || taxesText.isBlank() ||
                (FinancialMathUtils.parseDecimalInput(taxesText)?.let { it >= 0.0 } == true)
        if (isEditMode && isFixedIncome) {
            symbol.isNotBlank() && rateValid && tenureValid && faceValueValid
        } else if (isFixedDeposit) {
            symbol.isNotBlank() &&
                    price != null && price.isFinite() && price > 0.0 &&
                    rateValid && tenureValid &&
                    (isOpeningBalance || selectedPayoutBankAccountId != null)
        } else {
            symbol.isNotBlank() &&
                    qty != null && qty.isFinite() && qty > 0.0 &&
                    price != null && price.isFinite() && price > 0.0 &&
                    rateValid && tenureValid && faceValueValid && feeValid && taxValid &&
                    (isOpeningBalance || selectedBrokerAccountId != null)
        }
    }

    var showDiscardConfirmDialog by remember { mutableStateOf(false) }
    val initialSecuritySnapshot = remember(
        editingPosition?.id,
        resolvedInitialPrice,
        initialSymbol,
        initialCompanyName,
        initialAssetType
    ) {
        val computedTenure = editingPosition?.let { pos ->
            val mat = pos.maturityDate
            if (mat != null && mat > pos.startDate) {
                val startCal = Calendar.getInstance().apply { timeInMillis = pos.startDate }
                val matCal = Calendar.getInstance().apply { timeInMillis = mat }
                val months = (matCal.get(Calendar.YEAR) - startCal.get(Calendar.YEAR)) * 12 +
                        (matCal.get(Calendar.MONTH) - startCal.get(Calendar.MONTH))
                months.takeIf { it > 0 }?.toString()
            } else null
        } ?: "12"
        val initQty = editingPosition?.quantity?.takeIf { it > 0.0 }?.let {
            if (it % 1.0 == 0.0) it.toLong().toString() else it.toString()
        } ?: ""
        val initCurPrice =
            editingPosition?.currentPrice?.takeIf { it > 0.0 }?.toString() ?: resolvedInitialPrice
        val initRate = editingPosition?.interestRate?.takeIf { it > 0.0 }?.toString() ?: ""
        val initFaceValue = if (editingPosition != null) {
            if (editingPosition.faceValue == 0.0) "0" else editingPosition.faceValue.toString()
        } else {
            "1000"
        }
        val initAssetType =
            (editingPosition?.assetType ?: initialAssetType).ifBlank { "EQUITY" }.uppercase()
        SecurityPositionFormSnapshot(
            symbol = editingPosition?.symbol ?: initialSymbol,
            name = editingPosition?.name ?: initialCompanyName,
            assetType = initAssetType,
            quantityText = initQty,
            buyPriceText = resolvedInitialPrice,
            currentPriceText = initCurPrice,
            interestRateText = initRate,
            tenureMonthsText = computedTenure,
            faceValueText = initFaceValue,
            payoutBankAccountId = editingPosition?.payoutBankAccountId,
            brokerageFeeText = "",
            taxesText = ""
        )
    }
    val isFormDirty = symbol != initialSecuritySnapshot.symbol ||
            name != initialSecuritySnapshot.name ||
            selectedAssetType != initialSecuritySnapshot.assetType ||
            quantityText != initialSecuritySnapshot.quantityText ||
            buyPriceText != initialSecuritySnapshot.buyPriceText ||
            (!isFixedIncome && currentPriceText != initialSecuritySnapshot.currentPriceText) ||
            interestRateText != initialSecuritySnapshot.interestRateText ||
            tenureMonthsText != initialSecuritySnapshot.tenureMonthsText ||
            faceValueText != initialSecuritySnapshot.faceValueText ||
            selectedPayoutBankAccountId != initialSecuritySnapshot.payoutBankAccountId ||
            brokerageFeeText != initialSecuritySnapshot.brokerageFeeText ||
            taxesText != initialSecuritySnapshot.taxesText
    val handleDismiss: () -> Unit = {
        if (isFormDirty) showDiscardConfirmDialog = true else onNavigateBack()
    }
    BackHandler { handleDismiss() }

    if (showDiscardConfirmDialog) {
        ConfirmationDialog(
            title = "Discard Position",
            message = "You have unsaved position details. Discard and go back?",
            confirmButtonText = "Discard",
            isDestructive = true,
            onConfirm = {
                showDiscardConfirmDialog = false
                onNavigateBack()
            },
            onDismiss = { showDiscardConfirmDialog = false }
        )
    }

    AppScreenContainer(
        topBar = {
            EditorTopBar(
                title = when {
                    isEditMode && isFixedDeposit -> "Edit Term Deposit (FD)"
                    isEditMode && isBond -> "Edit Bond / SGB"
                    isFixedDeposit -> "Add Term Deposit (FD)"
                    isBond -> "Add Bond / SGB"
                    else -> "Add Security Position"
                },
                onDismiss = handleDismiss,
                actions = {
                    InfoIconButton(
                        topic = HelpTopic.SECURITY_POSITION_GUIDE,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            )
        },
        isStandalone = true,
        snackbarHostState = snackbarHostState,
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
            InlineDisclaimerStrip(
                text = "Manual prices & self-logged holdings only — not investment advice."
            )

            SecurityHeaderInputsSection(
                isFixedIncome = isFixedIncome,
                isFixedDeposit = isFixedDeposit,
                isBond = isBond,
                selectedIntent = selectedIntent,
                onSelectIntent = { selectedIntent = it },
                assetTypes = if (isEditMode) listOf("FIXED_DEPOSIT", "BOND", "SGB") else assetTypes,
                selectedAssetType = selectedAssetType,
                onSelectAssetType = { newType ->
                    if (!isEditMode || newType in setOf("FIXED_DEPOSIT", "BOND", "SGB")) {
                        val wasFixed =
                            selectedAssetType == "BOND" || selectedAssetType == "FIXED_DEPOSIT"
                        val willBeFixed = newType == "BOND" || newType == "FIXED_DEPOSIT"
                        if (!wasFixed && willBeFixed) {
                            equityCurrentPriceText = currentPriceText
                            currentPriceText = ""
                        } else if (wasFixed && !willBeFixed) {
                            currentPriceText = equityCurrentPriceText
                        }
                        selectedAssetType = newType
                    }
                },
                symbol = symbol,
                onSymbolChange = { symbol = it },
                name = name,
                onNameChange = { name = it },
                startTimestamp = startTimestamp,
                onOpenDatePicker = { showDatePicker = true }
            )

            when {
                isFixedDeposit -> FixedDepositFieldsSection(
                    buyPriceText = buyPriceText,
                    onBuyPriceChange = { buyPriceText = it },
                    interestRateText = interestRateText,
                    onInterestRateChange = { interestRateText = it },
                    tenureMonthsText = tenureMonthsText,
                    onTenureMonthsChange = {
                        tenureMonthsText = it
                        tenureMonthsEdited = true
                    },
                    compoundingFrequency = compoundingFrequency,
                    onCompoundingFrequencyChange = { compoundingFrequency = it },
                    compoundingOptions = compoundingOptions,
                    isCumulative = isCumulative,
                    onIsCumulativeChange = { isCumulative = it },
                    bankAccounts = bankAccounts,
                    selectedPayoutBankAccountId = selectedPayoutBankAccountId,
                    onSelectPayoutBankAccount = { selectedPayoutBankAccountId = it },
                    isEditMode = isEditMode
                )

                isBond -> BondFieldsSection(
                    faceValueText = faceValueText,
                    onFaceValueChange = { faceValueText = it },
                    interestRateText = interestRateText,
                    onInterestRateChange = { interestRateText = it },
                    quantityText = quantityText,
                    onQuantityChange = { quantityText = it },
                    buyPriceText = buyPriceText,
                    onBuyPriceChange = { buyPriceText = it },
                    tenureMonthsText = tenureMonthsText,
                    onTenureMonthsChange = {
                        tenureMonthsText = it
                        tenureMonthsEdited = true
                    },
                    isEditMode = isEditMode
                )

                else -> SecurityEquityFieldsSection(
                    quantityText = quantityText,
                    onQuantityChange = { quantityText = it },
                    amountText = amountText,
                    onAmountChange = { amountText = it },
                    buyPriceText = buyPriceText,
                    onBuyPriceChange = { buyPriceText = it },
                    currentPriceText = currentPriceText,
                    onCurrentPriceChange = { currentPriceText = it }
                )
            }

            if (!isEditMode) {
                SecurityFundingSection(
                    isOpeningBalance = isOpeningBalance,
                    onOpeningBalanceChange = { isOpeningBalance = it },
                    isFixedIncome = isFixedIncome,
                    isFixedDeposit = isFixedDeposit,
                    brokerageAccounts = brokerageAccounts,
                    brokerBalances = brokerBalances,
                    selectedBrokerAccountId = selectedBrokerAccountId,
                    onSelectBrokerAccount = { selectedBrokerAccountId = it },
                    bankAccounts = bankAccounts,
                    selectedBankAccountId = selectedPayoutBankAccountId,
                    onSelectBankAccount = { selectedPayoutBankAccountId = it },
                    customBrokerName = customBrokerName,
                    onCustomBrokerNameChange = { customBrokerName = it },
                    onCreateBrokerageAccount = { accountName ->
                        if (viewModel != null) viewModel.createDefaultBrokerageAccount(accountName)
                        else onCreateBrokerageAccount(accountName)
                    },
                    brokerageFeeText = brokerageFeeText,
                    onBrokerageFeeChange = { brokerageFeeText = it },
                    taxesText = taxesText,
                    onTaxesChange = { taxesText = it },
                    quantityText = quantityText,
                    buyPriceText = buyPriceText
                )
            } else {
                Text(
                    text = "Principal and original funding account are locked to preserve ledger integrity. You can update metadata, interest rate, dates, compounding, and payout bank.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    val rate =
                        if (!isFixedIncome || interestRateText.isBlank()) 0.0
                        else (FinancialMathUtils.parseDecimalInput(interestRateText)
                            ?: return@Button)
                    val tenureMonths =
                        if (!isFixedIncome || tenureMonthsText.isBlank()) 12
                        else (tenureMonthsText.trim().toIntOrNull()?.takeIf { it > 0 }
                            ?: return@Button)
                    val maturityDate = Calendar.getInstance().apply {
                        timeInMillis = startTimestamp
                        add(Calendar.MONTH, tenureMonths)
                    }.timeInMillis
                    val fees =
                        if (isOpeningBalance || isFixedIncome || brokerageFeeText.isBlank()) 0.0
                        else (FinancialMathUtils.parseDecimalInput(brokerageFeeText)
                            ?.takeIf { it >= 0.0 } ?: return@Button)
                    val taxes =
                        if (isOpeningBalance || isFixedIncome || taxesText.isBlank()) 0.0
                        else (FinancialMathUtils.parseDecimalInput(taxesText)?.takeIf { it >= 0.0 }
                            ?: return@Button)

                    if (editingPosition != null) {
                        val effectiveMaturityDate = if (!tenureMonthsEdited && !startDateEdited) {
                            editingPosition.maturityDate
                        } else {
                            maturityDate
                        }
                        val faceVal =
                            FinancialMathUtils.parseDecimalInput(faceValueText)
                                ?.takeIf { it >= 0.0 }
                                ?: editingPosition.faceValue
                        if (symbol.isNotBlank()) {
                            onUpdateFixedIncome(
                                editingPosition.id,
                                symbol,
                                name.ifBlank { symbol },
                                selectedAssetType,
                                rate,
                                startTimestamp,
                                effectiveMaturityDate,
                                compoundingFrequency,
                                isCumulative,
                                faceVal,
                                selectedPayoutBankAccountId
                            )
                        }
                        return@Button
                    }

                    when {
                        isFixedDeposit -> {
                            val principal =
                                FinancialMathUtils.parseDecimalInput(buyPriceText)
                                    ?.takeIf { it > 0.0 }
                                    ?: return@Button
                            val fdFundingAccountId =
                                if (isOpeningBalance) null else (selectedPayoutBankAccountId
                                    ?: return@Button)
                            if (symbol.isNotBlank()) {
                                onConfirm(
                                    symbol,
                                    name.ifBlank { symbol },
                                    selectedAssetType,
                                    IntentTag.LONG_TERM,
                                    1.0,
                                    principal,
                                    principal,
                                    fdFundingAccountId,
                                    0.0,
                                    0.0,
                                    isOpeningBalance,
                                    rate,
                                    maturityDate,
                                    startTimestamp,
                                    compoundingFrequency,
                                    isCumulative,
                                    principal,
                                    selectedPayoutBankAccountId
                                )
                            }
                        }

                        isBond -> {
                            val faceVal =
                                FinancialMathUtils.parseDecimalInput(faceValueText) ?: 1000.0
                            val bondQty = FinancialMathUtils.parseDecimalInput(quantityText) ?: 1.0
                            val buyP = FinancialMathUtils.parseDecimalInput(buyPriceText) ?: faceVal
                            val currP = buyP
                            if (symbol.isNotBlank() && bondQty > 0.0 && buyP > 0.0) {
                                onConfirm(
                                    symbol,
                                    name.ifBlank { symbol },
                                    selectedAssetType,
                                    IntentTag.LONG_TERM,
                                    bondQty,
                                    buyP,
                                    currP,
                                    selectedBrokerAccountId,
                                    fees,
                                    taxes,
                                    isOpeningBalance,
                                    rate,
                                    maturityDate,
                                    startTimestamp,
                                    compoundingFrequency,
                                    isCumulative,
                                    faceVal,
                                    selectedPayoutBankAccountId
                                )
                            }
                        }

                        else -> {
                            val qty = FinancialMathUtils.parseDecimalInput(quantityText) ?: 0.0
                            val buyP = FinancialMathUtils.parseDecimalInput(buyPriceText) ?: 0.0
                            val currP =
                                FinancialMathUtils.parseDecimalInput(currentPriceText)
                                    ?.takeIf { it > 0.0 } ?: buyP
                            if (symbol.isNotBlank() && qty > 0.0 && buyP > 0.0) {
                                onConfirm(
                                    symbol,
                                    name.ifBlank { symbol },
                                    selectedAssetType,
                                    selectedIntent,
                                    qty,
                                    buyP,
                                    currP,
                                    selectedBrokerAccountId,
                                    fees,
                                    taxes,
                                    isOpeningBalance,
                                    0.0,
                                    null,
                                    startTimestamp,
                                    "QUARTERLY",
                                    true,
                                    0.0,
                                    null
                                )
                            }
                        }
                    }
                },
                enabled = isFormValid,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(
                    text = when {
                        isEditMode -> "Save Changes"
                        isFixedDeposit -> "Add Term Deposit"
                        isBond -> "Add Bond"
                        else -> "Add Security Position"
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = startTimestamp)
        MoneyManagerDatePickerDialog(
            state = datePickerState,
            onDismissRequest = { showDatePicker = false },
            onConfirm = {
                datePickerState.selectedDateMillis?.let { picked ->
                    if (picked != startTimestamp) {
                        startTimestamp = picked
                        startDateEdited = true
                    }
                }
                showDatePicker = false
            }
        )
    }
}

private data class SecurityPositionFormSnapshot(
    val symbol: String,
    val name: String,
    val assetType: String,
    val quantityText: String,
    val buyPriceText: String,
    val currentPriceText: String,
    val interestRateText: String,
    val tenureMonthsText: String,
    val faceValueText: String,
    val payoutBankAccountId: Long?,
    val brokerageFeeText: String,
    val taxesText: String
)
