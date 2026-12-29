package com.fidluc.moneymanager.feature.investments.capitalassets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.EditorTopBar
import com.fidluc.moneymanager.core.ui.components.MoneyManagerDatePickerDialog
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.components.rememberCurrencyVisualTransformation
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.utils.NumericInputGrouping
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.model.AssetCategory
import com.fidluc.moneymanager.data.database.model.DepreciationMethod
import com.fidluc.moneymanager.data.database.model.InterestCalculationType
import kotlin.math.abs

/**
 * Dedicated full-screen destination for capitalizing physical property, vehicles, and bullion assets.
 * Eliminates soft-keyboard jitter, flickering, and accidental dismissals inherent to modal bottom sheets.
 * Supports Down Payment + Loan financing splits and Sinking Fund envelope linking.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddCapitalizedAssetScreen(
    modifier: Modifier = Modifier,
    onNavigateBack: () -> Unit,
    bankAccounts: List<AccountEntity> = emptyList(),
    loanAccounts: List<AccountEntity> = emptyList(),
    envelopes: List<EnvelopeEntity> = emptyList(),
    initialName: String = "",
    initialCost: Double? = null,
    initialNotes: String = "",
    initialIncludeInNetWorth: Boolean = true,
    initialPaymentOption: String? = null,
    initialLoanCounterpartyName: String = "",
    initialFinancedAmount: Double? = null,
    initialInterestRate: Double? = null,
    initialInterestType: String? = null,
    initialTenureMonths: Int? = null,
    initialPaymentDueDay: Int? = null,
    initialEmiAmount: Double? = null,
    assetId: Long? = null,
    existingAsset: AssetHoldingEntity? = null,
    canEditCost: Boolean = false,
    canEditPurchaseDate: Boolean = false,
    linkedLoanId: Long? = null,
    onNavigateToEditLoan: (Long) -> Unit = {},
    snackbarHostState: SnackbarHostState? = null,
    onUpdate: ((
        name: String,
        category: AssetCategory,
        purchaseCost: Double?,
        salvageValue: Double,
        usefulLifeMonths: Int,
        depreciationMethod: DepreciationMethod,
        quantity: Double,
        unit: String,
        purity: String,
        includeInNetWorth: Boolean,
        reserveEnvelopeId: Long?,
        notes: String,
        purchaseDate: Long?
    ) -> Unit)? = null,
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
        reserveEnvelopeId: Long?,
        isOpeningBalance: Boolean,
        downPaymentAmount: Double,
        downPaymentAccountId: Long?,
        financedAmount: Double,
        loanAccountId: Long?,
        loanCounterpartyName: String,
        loanInterestRate: Double,
        loanInterestType: InterestCalculationType,
        loanTenureMonths: Int?,
        loanPaymentDueDay: Int?,
        loanEmiAmount: Double?,
        depreciationMethod: DepreciationMethod,
        expectedReturnRate: Double,
        opportunityCostRate: Double,
        notes: String,
        purchaseDate: Long
    ) -> Unit
) {
    val isEditMode = assetId != null && assetId > 0L

    var name by remember { mutableStateOf(initialName) }
    var selectedCategory by remember { mutableStateOf<AssetCategory?>(null) }
    var costText by remember {
        val prefillCost = when {
            initialCost != null && initialCost > 0.0 -> initialCost
            initialFinancedAmount != null && initialFinancedAmount > 0.0 -> initialFinancedAmount
            else -> null
        }
        mutableStateOf(
            if (prefillCost != null) {
                if (prefillCost % 1.0 == 0.0) prefillCost.toLong()
                    .toString() else prefillCost.toString()
            } else ""
        )
    }
    var frictionalText by remember { mutableStateOf("") }
    var salvageText by remember { mutableStateOf("") }
    var yearsText by remember { mutableStateOf("3") }
    var monthsText by remember { mutableStateOf("") }
    val effectiveUsefulLifeMonths = remember(yearsText, monthsText, selectedCategory) {
        if (selectedCategory == AssetCategory.GOLD || selectedCategory == AssetCategory.REAL_ESTATE) {
            0
        } else {
            val y = yearsText.toIntOrNull() ?: 0
            val m = monthsText.toIntOrNull() ?: 0
            val total = (y * 12) + m
            if (total > 0) total else 36
        }
    }
    var selectedDepreciationMethod by remember { mutableStateOf(DepreciationMethod.STRAIGHT_LINE) }
    var purchaseTimestamp by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var expectedReturnRateText by remember { mutableStateOf("12.0") }
    var opportunityCostRateText by remember { mutableStateOf("6.0") }
    var quantityText by remember { mutableStateOf("1.0") }
    var unitText by remember { mutableStateOf("Units") }
    var purityText by remember { mutableStateOf("") }
    var includeInNetWorth by remember { mutableStateOf(initialIncludeInNetWorth) }
    var notes by remember { mutableStateOf(initialNotes) }
    var showQuantityDetails by remember { mutableStateOf(false) }

    var isOpeningBalance by remember { mutableStateOf(initialCost != null && initialCost > 0.0) }
    var paymentOption by remember {
        mutableStateOf(
            when (initialPaymentOption?.uppercase()) {
                "LOAN", "SPLIT" -> initialPaymentOption.uppercase()
                else -> "CASH"
            }
        )
    }
    var selectedBankAccountId by remember { mutableStateOf<Long?>(null) }
    var selectedLoanAccountId by remember { mutableStateOf<Long?>(null) }
    var newLoanName by remember { mutableStateOf(initialLoanCounterpartyName) }
    var downPaymentText by remember { mutableStateOf("") }
    var financedText by remember {
        mutableStateOf(
            if (initialFinancedAmount != null && initialFinancedAmount > 0.0) {
                if (initialFinancedAmount % 1.0 == 0.0) initialFinancedAmount.toLong().toString()
                else initialFinancedAmount.toString()
            } else ""
        )
    }
    var loanInterestRateText by remember {
        mutableStateOf(
            if (initialInterestRate != null && initialInterestRate > 0.0) initialInterestRate.toString()
            else ""
        )
    }
    var loanInterestTypeName by remember {
        mutableStateOf(
            if (initialInterestType.equals(
                    "FLAT",
                    ignoreCase = true
                )
            ) InterestCalculationType.FLAT.name
            else InterestCalculationType.REDUCING.name
        )
    }
    var loanTenureMonthsText by remember {
        mutableStateOf(initialTenureMonths?.takeIf { it > 0 }?.toString() ?: "")
    }
    var loanPaymentDueDayText by remember {
        mutableStateOf(initialPaymentDueDay?.takeIf { it in 1..31 }?.toString() ?: "")
    }
    var loanEmiAmountText by remember {
        mutableStateOf(
            if (initialEmiAmount != null && initialEmiAmount > 0.0) {
                if (initialEmiAmount % 1.0 == 0.0) initialEmiAmount.toLong().toString()
                else initialEmiAmount.toString()
            } else ""
        )
    }
    var showOptionalLoanTerms by remember {
        mutableStateOf(
            (initialInterestRate != null && initialInterestRate > 0.0) ||
                    (initialTenureMonths != null && initialTenureMonths > 0) ||
                    (initialEmiAmount != null && initialEmiAmount > 0.0)
        )
    }
    var enableSinkingFund by remember { mutableStateOf(false) }
    var selectedEnvelopeId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(existingAsset) {
        existingAsset?.let { asset ->
            name = asset.assetName
            selectedCategory = asset.category
            costText = if (asset.purchaseCost % 1.0 == 0.0) asset.purchaseCost.toLong().toString()
            else asset.purchaseCost.toString()
            frictionalText = if (asset.frictionalCost > 0.0) asset.frictionalCost.toString() else ""
            salvageText = if (asset.salvageValue > 0.0) asset.salvageValue.toString() else ""
            val totalM = asset.usefulLifeMonths
            val y = totalM / 12
            val m = totalM % 12
            yearsText = if (y > 0) y.toString() else ""
            monthsText = if (m > 0) m.toString() else ""
            selectedDepreciationMethod = asset.depreciationMethod
            expectedReturnRateText = asset.expectedReturnRate.toString()
            opportunityCostRateText = asset.opportunityCostRate.toString()
            quantityText = asset.quantity.toString()
            unitText = asset.unit
            purityText = asset.purity
            includeInNetWorth = asset.includeInNetWorth
            notes = asset.notes
            purchaseTimestamp = asset.purchaseDate
            if (asset.reserveEnvelopeId != null) {
                enableSinkingFund = true
                selectedEnvelopeId = asset.reserveEnvelopeId
            }
        }
    }

    val isFormValid = remember(
        name, selectedCategory, isEditMode, canEditCost, costText, frictionalText, isOpeningBalance,
        paymentOption,
        selectedBankAccountId,
        downPaymentText,
        financedText,
        selectedLoanAccountId,
        newLoanName,
        loanInterestRateText,
        loanTenureMonthsText,
        loanPaymentDueDayText,
        loanEmiAmountText
    ) {
        if (name.isBlank()) return@remember false
        if (selectedCategory == null) return@remember false
        if (isEditMode) {
            if (!canEditCost) return@remember true
            val editedCost = costText.toDoubleOrNull() ?: 0.0
            return@remember editedCost.isFinite() && editedCost > 0.0
        }
        val cost = costText.toDoubleOrNull() ?: 0.0
        if (!cost.isFinite() || cost <= 0.0) return@remember false
        if (isOpeningBalance) return@remember true
        val frictionalTrimmed = frictionalText.trim()
        val frictionalAmt = if (frictionalTrimmed.isEmpty()) {
            0.0
        } else {
            frictionalTrimmed.toDoubleOrNull() ?: return@remember false
        }
        if (!frictionalAmt.isFinite() || frictionalAmt < 0.0) return@remember false
        if (paymentOption == "CASH") {
            return@remember selectedBankAccountId != null
        }
        val rateTrimmed = loanInterestRateText.trim()
        val rateValid = if (rateTrimmed.isEmpty()) true else {
            val r = rateTrimmed.toDoubleOrNull()
            r != null && r.isFinite() && r in 0.0..100.0
        }
        val tenureTrimmed = loanTenureMonthsText.trim()
        val tenureValid = if (tenureTrimmed.isEmpty()) true else {
            val t = tenureTrimmed.toIntOrNull()
            t != null && t in 1..600
        }
        val dueDayTrimmed = loanPaymentDueDayText.trim()
        val dueDayValid = if (dueDayTrimmed.isEmpty()) true else {
            val d = dueDayTrimmed.toIntOrNull()
            d != null && d in 1..31
        }
        val emiTrimmed = loanEmiAmountText.trim()
        val emiValid = if (emiTrimmed.isEmpty()) true else {
            val e = emiTrimmed.toDoubleOrNull()
            e != null && e.isFinite() && e > 0.0
        }
        val isCreatingNewLoan = selectedLoanAccountId == null
        val newLoanTermsValid =
            !isCreatingNewLoan || (rateValid && tenureValid && dueDayValid && emiValid)
        if (paymentOption == "LOAN") {
            return@remember (selectedLoanAccountId != null || newLoanName.isNotBlank()) &&
                    newLoanTermsValid
        }
        if (paymentOption != "SPLIT") return@remember true
        val total = cost + frictionalAmt
        val downTrimmed = downPaymentText.trim()
        val downPaymentAmt = if (downTrimmed.isEmpty()) {
            0.0
        } else {
            downTrimmed.toDoubleOrNull() ?: return@remember false
        }
        val financedTrimmed = financedText.trim()
        val financedAmt = if (financedTrimmed.isEmpty()) {
            0.0
        } else {
            financedTrimmed.toDoubleOrNull() ?: return@remember false
        }
        if (!downPaymentAmt.isFinite() || downPaymentAmt < 0.0 ||
            !financedAmt.isFinite() || financedAmt < 0.0
        ) {
            return@remember false
        }
        val splitSum = downPaymentAmt + financedAmt
        val hasBankSource = downPaymentAmt <= 0.0 || selectedBankAccountId != null
        val hasLoanSource =
            financedAmt <= 0.0 || selectedLoanAccountId != null || newLoanName.isNotBlank()
        abs(total - splitSum) < 0.01 && hasBankSource && hasLoanSource &&
                (financedAmt <= 0.0 || newLoanTermsValid)
    }

    var validationErrorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(isFormValid) {
        if (isFormValid) validationErrorMessage = null
    }

    AppScreenContainer(
        topBar = {
            EditorTopBar(
                title = if (isEditMode) "Edit Physical Asset" else "Capitalize Physical Asset",
                onDismiss = onNavigateBack,
                actions = {
                    InfoIconButton(
                        topic = HelpTopic.CAPITALIZED_ASSET_DEPRECIATION,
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
            CapitalizedAssetCategorySection(
                selectedCategory = selectedCategory,
                onCategorySelected = { category ->
                    selectedCategory = category
                    when (category) {
                        AssetCategory.GOLD -> {
                            unitText = "Grams"
                            purityText = "24K"
                            selectedDepreciationMethod = DepreciationMethod.NONE
                            showQuantityDetails = true
                        }

                        AssetCategory.REAL_ESTATE -> {
                            unitText = "Sq.Ft"
                            purityText = ""
                            selectedDepreciationMethod = DepreciationMethod.NONE
                            showQuantityDetails = true
                        }

                        else -> {
                            if (selectedDepreciationMethod == DepreciationMethod.NONE) {
                                selectedDepreciationMethod = DepreciationMethod.STRAIGHT_LINE
                            }
                        }
                    }
                }
            )

            CapitalizedAssetIdentityFields(
                name = name,
                onNameChange = { name = it },
                costText = costText,
                onCostChange = { costText = it },
                isEditMode = isEditMode,
                canEditCost = canEditCost,
                canEditPurchaseDate = canEditPurchaseDate,
                purchaseTimestamp = purchaseTimestamp,
                onOpenDatePicker = { showDatePicker = true }
            )

            if (isEditMode && linkedLoanId != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Financed via Linked Loan",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Edit interest rate, tenure, EMI due day, or notes on the loan screen.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = { onNavigateToEditLoan(linkedLoanId) }) {
                            Text("Edit Loan", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            val currentCategory = selectedCategory
            if (currentCategory == AssetCategory.GOLD || currentCategory == AssetCategory.REAL_ESTATE) {
                CapitalizedAssetNonDepreciatingBanner(
                    selectedCategory = currentCategory,
                    costText = costText,
                    quantityText = quantityText,
                    unitText = unitText
                )
            } else {
                CapitalizedAssetDepreciationSection(
                    costText = costText,
                    yearsText = yearsText,
                    onYearsChange = { yearsText = it },
                    monthsText = monthsText,
                    onMonthsChange = { monthsText = it },
                    salvageText = salvageText,
                    onSalvageChange = { salvageText = it },
                    effectiveUsefulLifeMonths = effectiveUsefulLifeMonths,
                    selectedDepreciationMethod = selectedDepreciationMethod,
                    onDepreciationMethodChange = { selectedDepreciationMethod = it },
                    expectedReturnRateText = expectedReturnRateText,
                    onExpectedReturnRateChange = { expectedReturnRateText = it },
                    opportunityCostRateText = opportunityCostRateText,
                    onOpportunityCostRateChange = { opportunityCostRateText = it }
                )
            }

            CapitalizedAssetQuantitySection(
                showQuantityDetails = showQuantityDetails,
                onToggleShowQuantityDetails = { showQuantityDetails = !showQuantityDetails },
                quantityText = quantityText,
                onQuantityChange = { quantityText = it },
                unitText = unitText,
                onUnitChange = { unitText = it },
                purityText = purityText,
                onPurityChange = { purityText = it }
            )

            if (!isEditMode) {
                CapitalizedAssetFinancingSection(
                    costText = costText,
                    frictionalText = frictionalText,
                    onFrictionalChange = { frictionalText = it },
                    isOpeningBalance = isOpeningBalance,
                    onOpeningBalanceChange = { enabled ->
                        isOpeningBalance = enabled
                        if (enabled) {
                            paymentOption = "CASH"
                            frictionalText = ""
                            downPaymentText = ""
                            financedText = ""
                            selectedBankAccountId = null
                            selectedLoanAccountId = null
                            newLoanName = ""
                        }
                    },
                    paymentOption = paymentOption,
                    onPaymentOptionChange = { paymentOption = it },
                    bankAccounts = bankAccounts,
                    selectedBankAccountId = selectedBankAccountId,
                    onBankAccountSelect = { selectedBankAccountId = it },
                    loanAccounts = loanAccounts,
                    selectedLoanAccountId = selectedLoanAccountId,
                    onLoanAccountSelect = {
                        selectedLoanAccountId = it
                        newLoanName = ""
                    },
                    newLoanName = newLoanName,
                    onNewLoanNameChange = {
                        newLoanName = it
                        if (it.isNotBlank()) {
                            selectedLoanAccountId = null
                        }
                    },
                    downPaymentText = downPaymentText,
                    onDownPaymentChange = { downPaymentText = it },
                    financedText = financedText,
                    onFinancedChange = { financedText = it }
                )

                val totalWithFriction =
                    (costText.toDoubleOrNull() ?: 0.0) + (frictionalText.toDoubleOrNull() ?: 0.0)
                val prefillFinanced = initialFinancedAmount
                val showSwitchToSplitBanner = !isOpeningBalance &&
                        paymentOption == "LOAN" &&
                        prefillFinanced != null && prefillFinanced > 0.0 &&
                        totalWithFriction > prefillFinanced + 0.005
                if (showSwitchToSplitBanner) {
                    val downAmt = totalWithFriction - prefillFinanced
                    val fmtAmt: (Double) -> String = { v ->
                        if (v % 1.0 == 0.0) v.toLong().toString()
                        else String.format(java.util.Locale.US, "%.2f", v)
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Asset cost (${fmtAmt(totalWithFriction)}) is higher than your loan amount (${
                                    fmtAmt(
                                        prefillFinanced
                                    )
                                }). Switch to Split to pay ${fmtAmt(downAmt)} as down payment.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            androidx.compose.material3.OutlinedButton(
                                onClick = {
                                    paymentOption = "SPLIT"
                                    financedText = fmtAmt(prefillFinanced)
                                    downPaymentText = fmtAmt(downAmt)
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Switch to Split (Down Payment + Loan)",
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                val isCreatingNewLoan = !isOpeningBalance &&
                        (paymentOption == "LOAN" || paymentOption == "SPLIT") &&
                        selectedLoanAccountId == null
                if (isCreatingNewLoan) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showOptionalLoanTerms = !showOptionalLoanTerms }
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "Optional loan details (for EMI schedule)",
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Text(
                                        "Interest rate, tenure, due day, and EMI",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = if (showOptionalLoanTerms) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = if (showOptionalLoanTerms) "Collapse loan details" else "Expand loan details"
                                )
                            }

                            if (showOptionalLoanTerms) {
                                val formatter =
                                    com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter.current
                                val principalPreview = when (paymentOption) {
                                    "LOAN" -> (costText.toDoubleOrNull()
                                        ?: 0.0) + (frictionalText.toDoubleOrNull() ?: 0.0)

                                    "SPLIT" -> financedText.toDoubleOrNull() ?: 0.0
                                    else -> 0.0
                                }
                                if (principalPreview > 0.0) {
                                    Text(
                                        text = "Financed Principal: ${
                                            formatter.format(
                                                principalPreview
                                            )
                                        }",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    MoneyManagerTextField(
                                        value = loanInterestRateText,
                                        onValueChange = { loanInterestRateText = it },
                                        label = "Interest Rate (%)",
                                        placeholder = "e.g. 9.5",
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Decimal
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                    MoneyManagerTextField(
                                        value = loanTenureMonthsText,
                                        onValueChange = { loanTenureMonthsText = it },
                                        label = "Tenure (Months)",
                                        placeholder = "e.g. 60",
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Number
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    listOf(
                                        InterestCalculationType.REDUCING.name to "Reducing",
                                        InterestCalculationType.FLAT.name to "Flat"
                                    ).forEach { (typeName, label) ->
                                        FilterChip(
                                            selected = loanInterestTypeName == typeName,
                                            onClick = { loanInterestTypeName = typeName },
                                            label = { Text(label, fontSize = 12.sp) }
                                        )
                                    }
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    MoneyManagerTextField(
                                        value = loanPaymentDueDayText,
                                        onValueChange = { loanPaymentDueDayText = it },
                                        label = "EMI Due Day (1-31)",
                                        placeholder = "e.g. 5",
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Number
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                    MoneyManagerTextField(
                                        value = loanEmiAmountText,
                                        onValueChange = {
                                            loanEmiAmountText =
                                                NumericInputGrouping.sanitizeDecimalInput(
                                                    it,
                                                    maxDecimals = 2
                                                )
                                        },
                                        label = "EMI Amount (Opt.)",
                                        placeholder = "Auto / custom",
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Decimal
                                        ),
                                        visualTransformation = rememberCurrencyVisualTransformation(),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                val rateVal = loanInterestRateText.toDoubleOrNull() ?: 0.0
                                val tenureVal = loanTenureMonthsText.trim().toIntOrNull() ?: 0
                                if (principalPreview > 0.0 && tenureVal > 0 && rateVal >= 0.0) {
                                    val estEmi =
                                        if (loanInterestTypeName == InterestCalculationType.FLAT.name) {
                                            val totalInterest =
                                                principalPreview * (rateVal / 100.0) * (tenureVal / 12.0)
                                            (principalPreview + totalInterest) / tenureVal
                                        } else {
                                            val monthlyRate = (rateVal / 100.0) / 12.0
                                            if (monthlyRate <= 0.0) principalPreview / tenureVal
                                            else {
                                                val factor = Math.pow(
                                                    1.0 + monthlyRate,
                                                    tenureVal.toDouble()
                                                )
                                                val denom = factor - 1.0
                                                if (denom <= 0.0 || !factor.isFinite()) {
                                                    principalPreview / tenureVal
                                                } else {
                                                    principalPreview * monthlyRate * factor / denom
                                                }
                                            }
                                        }
                                    Text(
                                        text = "Est. Monthly EMI: ${formatter.format(estEmi)} ($tenureVal mo)",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    "Replacement Sinking Fund",
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                InfoIconButton(
                                    topic = HelpTopic.ASSET_REPLACEMENT_SINKING_FUND,
                                    compact = true
                                )
                            }
                            Text(
                                "Auto-reserve cash into an envelope as monthly depreciation occurs",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = enableSinkingFund,
                            onCheckedChange = { enableSinkingFund = it })
                    }

                    if (enableSinkingFund) {
                        Text(
                            "Target Replacement Envelope",
                            style = MaterialTheme.typography.labelSmall
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            envelopes.forEach { env ->
                                FilterChip(
                                    selected = selectedEnvelopeId == env.id,
                                    onClick = { selectedEnvelopeId = env.id },
                                    label = { Text(env.name, fontSize = 12.sp) }
                                )
                            }
                        }
                    }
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
                        "Include this asset's book value in Net Worth totals",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = includeInNetWorth, onCheckedChange = { includeInNetWorth = it })
            }

            MoneyManagerTextField(
                value = notes,
                onValueChange = { notes = it },
                label = "Notes & Description (Optional)",
                placeholder = "e.g. Serial number, warranty info, purchase context",
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(16.dp))

            validationErrorMessage?.let { errorMsg ->
                Text(
                    text = errorMsg,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }

            Button(
                onClick = {
                    if (!isFormValid) {
                        val cost = costText.toDoubleOrNull() ?: 0.0
                        val total = cost + (frictionalText.toDoubleOrNull() ?: 0.0)
                        val splitSum =
                            (downPaymentText.toDoubleOrNull() ?: 0.0) +
                                    (financedText.toDoubleOrNull() ?: 0.0)
                        validationErrorMessage = when {
                            selectedCategory == null -> "Please select an asset category."
                            name.isBlank() -> "Please enter an asset name."
                            (isEditMode && canEditCost && cost <= 0.0) || (!isEditMode && cost <= 0.0) ->
                                "Please enter a valid purchase cost greater than 0."

                            !isEditMode && !isOpeningBalance && paymentOption == "CASH" &&
                                    selectedBankAccountId == null ->
                                "Please select a bank or cash account."

                            !isEditMode && !isOpeningBalance && paymentOption == "LOAN" &&
                                    selectedLoanAccountId == null && newLoanName.isBlank() ->
                                "Please select an existing loan or enter a new lender name."

                            !isEditMode && !isOpeningBalance && paymentOption == "SPLIT" &&
                                    abs(total - splitSum) >= 0.01 ->
                                "Down payment + financed amount must equal total cost."

                            !isEditMode && !isOpeningBalance && paymentOption == "SPLIT" &&
                                    (downPaymentText.toDoubleOrNull() ?: 0.0) > 0.0 &&
                                    selectedBankAccountId == null ->
                                "Please select a bank or cash account for the down payment."

                            !isEditMode && !isOpeningBalance && paymentOption == "SPLIT" &&
                                    (financedText.toDoubleOrNull() ?: 0.0) > 0.0 &&
                                    selectedLoanAccountId == null && newLoanName.isBlank() ->
                                "Please select an existing loan or enter a new lender name."

                            !isEditMode && !isOpeningBalance && (paymentOption == "LOAN" || (paymentOption == "SPLIT" && (financedText.toDoubleOrNull()
                                ?: 0.0) > 0.0)) &&
                                    loanInterestRateText.isNotBlank() &&
                                    (loanInterestRateText.trim().toDoubleOrNull()
                                        ?.let { !it.isFinite() || it !in 0.0..100.0 } ?: true) ->
                                "Interest rate must be a valid number between 0 and 100."

                            !isEditMode && !isOpeningBalance && (paymentOption == "LOAN" || (paymentOption == "SPLIT" && (financedText.toDoubleOrNull()
                                ?: 0.0) > 0.0)) &&
                                    loanTenureMonthsText.isNotBlank() &&
                                    (loanTenureMonthsText.trim().toIntOrNull()
                                        ?.let { it !in 1..600 } ?: true) ->
                                "Tenure must be a whole number between 1 and 600 months."

                            !isEditMode && !isOpeningBalance && (paymentOption == "LOAN" || (paymentOption == "SPLIT" && (financedText.toDoubleOrNull()
                                ?: 0.0) > 0.0)) &&
                                    loanPaymentDueDayText.isNotBlank() &&
                                    (loanPaymentDueDayText.trim().toIntOrNull()
                                        ?.let { it !in 1..31 } ?: true) ->
                                "EMI due day must be a whole number between 1 and 31."

                            !isEditMode && !isOpeningBalance && (paymentOption == "LOAN" || (paymentOption == "SPLIT" && (financedText.toDoubleOrNull()
                                ?: 0.0) > 0.0)) &&
                                    loanEmiAmountText.isNotBlank() &&
                                    (loanEmiAmountText.trim().toDoubleOrNull()
                                        ?.let { !it.isFinite() || it <= 0.0 } ?: true) ->
                                "EMI amount must be a valid number greater than 0."

                            else -> "Please complete all required fields."
                        }
                        return@Button
                    }
                    validationErrorMessage = null

                    val salvage = salvageText.toDoubleOrNull() ?: 0.0
                    val qty = quantityText.toDoubleOrNull() ?: 1.0

                    if (isEditMode) {
                        val category = selectedCategory ?: return@Button
                        val parsedEditedCost = if (canEditCost) costText.toDoubleOrNull() else null
                        if (name.isNotBlank() && (!canEditCost || (parsedEditedCost != null && parsedEditedCost > 0.0))) {
                            onUpdate?.invoke(
                                name,
                                category,
                                parsedEditedCost,
                                salvage,
                                effectiveUsefulLifeMonths,
                                selectedDepreciationMethod,
                                qty, unitText.ifBlank { "Units" }, purityText, includeInNetWorth,
                                if (enableSinkingFund) selectedEnvelopeId else null, notes,
                                if (canEditPurchaseDate) purchaseTimestamp else null
                            )
                        }
                        return@Button
                    }

                    val category = selectedCategory ?: return@Button

                    val cost = costText.toDoubleOrNull() ?: 0.0
                    val frictional =
                        if (isOpeningBalance) 0.0 else (frictionalText.toDoubleOrNull() ?: 0.0)
                    val downPayment = if (isOpeningBalance) {
                        0.0
                    } else {
                        when (paymentOption) {
                            "CASH" -> cost + frictional
                            "LOAN" -> 0.0
                            "SPLIT" -> downPaymentText.toDoubleOrNull() ?: (cost + frictional)
                            else -> cost + frictional
                        }
                    }
                    val financed = if (isOpeningBalance) {
                        0.0
                    } else {
                        when (paymentOption) {
                            "CASH" -> 0.0
                            "LOAN" -> cost + frictional
                            "SPLIT" -> financedText.toDoubleOrNull() ?: 0.0
                            else -> 0.0
                        }
                    }
                    val effectiveNewLoanName =
                        if (isOpeningBalance || paymentOption == "CASH") "" else newLoanName

                    if (name.isNotBlank() && cost > 0.0) {
                        onConfirm(
                            name,
                            category,
                            cost,
                            frictional,
                            effectiveUsefulLifeMonths,
                            salvage,
                            qty,
                            unitText.ifBlank { "Units" },
                            purityText,
                            includeInNetWorth,
                            if (enableSinkingFund) selectedEnvelopeId else null,
                            isOpeningBalance,
                            downPayment,
                            if (isOpeningBalance || paymentOption == "LOAN") null else selectedBankAccountId,
                            financed,
                            if (isOpeningBalance || paymentOption == "CASH") null else selectedLoanAccountId,
                            effectiveNewLoanName,
                            if (isOpeningBalance || paymentOption == "CASH") 0.0 else (loanInterestRateText.toDoubleOrNull()
                                ?: 0.0),
                            if (loanInterestTypeName == InterestCalculationType.FLAT.name) InterestCalculationType.FLAT else InterestCalculationType.REDUCING,
                            if (isOpeningBalance || paymentOption == "CASH") null else loanTenureMonthsText.toIntOrNull(),
                            if (isOpeningBalance || paymentOption == "CASH") null else loanPaymentDueDayText.toIntOrNull(),
                            if (isOpeningBalance || paymentOption == "CASH") null else loanEmiAmountText.toDoubleOrNull(),
                            if (selectedCategory == AssetCategory.GOLD || selectedCategory == AssetCategory.REAL_ESTATE) {
                                DepreciationMethod.NONE
                            } else {
                                selectedDepreciationMethod
                            },
                            expectedReturnRateText.toDoubleOrNull() ?: 12.0,
                            opportunityCostRateText.toDoubleOrNull() ?: 6.0,
                            notes,
                            purchaseTimestamp
                        )
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(
                    text = if (isEditMode) "Save Changes" else "Capitalize Physical Asset",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = purchaseTimestamp)
        MoneyManagerDatePickerDialog(
            state = datePickerState,
            onDismissRequest = { showDatePicker = false },
            onConfirm = {
                datePickerState.selectedDateMillis?.let { purchaseTimestamp = it }
                showDatePicker = false
            }
        )
    }
}
