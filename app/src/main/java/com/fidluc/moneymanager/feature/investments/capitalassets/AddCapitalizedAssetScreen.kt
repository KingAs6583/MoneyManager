package com.fidluc.moneymanager.feature.investments.capitalassets

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.CurrencyAmountField
import com.fidluc.moneymanager.core.ui.components.EditorTopBar
import com.fidluc.moneymanager.core.ui.components.LoadingActionButton
import com.fidluc.moneymanager.core.ui.components.MoneyManagerDatePickerDialog
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.model.AssetCategory
import com.fidluc.moneymanager.data.database.model.DepreciationMethod
import com.fidluc.moneymanager.data.database.model.InterestCalculationType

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
    canEditFrictionalCost: Boolean = canEditCost,
    hasCapitalizationJournal: Boolean = true,
    canEditPurchaseDate: Boolean = false,
    linkedLoanId: Long? = null,
    isSubmitting: Boolean = false,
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
        purchaseDate: Long?,
        expectedReturnRate: Double?,
        opportunityCostRate: Double?,
        frictionalCost: Double?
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

    var name by rememberSaveable { mutableStateOf(initialName) }
    var selectedCategoryName by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedCategory = remember(selectedCategoryName) {
        selectedCategoryName?.let { runCatching { AssetCategory.valueOf(it) }.getOrNull() }
    }
    var costText by rememberSaveable {
        val prefillCost = when {
            initialCost != null && initialCost > 0.0 -> initialCost
            initialFinancedAmount != null && initialFinancedAmount > 0.0 -> initialFinancedAmount
            else -> null
        }
        mutableStateOf(
            if (prefillCost != null) FinancialMathUtils.formatEditableAmount(prefillCost) else ""
        )
    }
    var frictionalText by rememberSaveable { mutableStateOf("") }
    var salvageText by rememberSaveable { mutableStateOf("") }
    var yearsText by rememberSaveable { mutableStateOf("3") }
    var monthsText by rememberSaveable { mutableStateOf("") }
    val effectiveUsefulLifeMonths =
        remember(yearsText, monthsText, selectedCategory, isEditMode, existingAsset) {
            if (selectedCategory == AssetCategory.GOLD || selectedCategory == AssetCategory.REAL_ESTATE) {
                0
            } else {
                val y = yearsText.toIntOrNull() ?: 0
                val m = monthsText.toIntOrNull() ?: 0
                val total = (y * 12) + m
                when {
                    total > 0 -> total
                    isEditMode &&
                            existingAsset?.usefulLifeMonths == 0 &&
                            (existingAsset.category == AssetCategory.GOLD ||
                                    existingAsset.category == AssetCategory.REAL_ESTATE) -> 36
                    isEditMode && existingAsset?.usefulLifeMonths == 0 -> 0
                    else -> 36
                }
            }
        }
    var selectedDepreciationMethodName by rememberSaveable {
        mutableStateOf(DepreciationMethod.STRAIGHT_LINE.name)
    }
    val selectedDepreciationMethod = remember(selectedDepreciationMethodName) {
        runCatching { DepreciationMethod.valueOf(selectedDepreciationMethodName) }
            .getOrDefault(DepreciationMethod.STRAIGHT_LINE)
    }
    var purchaseTimestamp by rememberSaveable { mutableLongStateOf(System.currentTimeMillis()) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var expectedReturnRateText by rememberSaveable { mutableStateOf("12.0") }
    var opportunityCostRateText by rememberSaveable { mutableStateOf("6.0") }
    var quantityText by rememberSaveable { mutableStateOf("1.0") }
    var unitText by rememberSaveable { mutableStateOf("Units") }
    var purityText by rememberSaveable { mutableStateOf("") }
    var includeInNetWorth by rememberSaveable { mutableStateOf(initialIncludeInNetWorth) }
    var notes by rememberSaveable { mutableStateOf(initialNotes) }
    var showQuantityDetails by rememberSaveable { mutableStateOf(false) }

    // S6-11: Gate opening balance default on absent initialPaymentOption so loan/split handoffs stay funded.
    var isOpeningBalance by rememberSaveable {
        mutableStateOf(
            initialPaymentOption.isNullOrBlank() && initialCost != null && initialCost > 0.0
        )
    }
    var paymentOption by rememberSaveable {
        mutableStateOf(
            when (initialPaymentOption?.uppercase()) {
                "LOAN", "SPLIT" -> initialPaymentOption.uppercase()
                else -> "CASH"
            }
        )
    }
    var selectedBankAccountId by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedLoanAccountId by rememberSaveable { mutableStateOf<Long?>(null) }
    var newLoanName by rememberSaveable { mutableStateOf(initialLoanCounterpartyName) }
    var downPaymentText by rememberSaveable { mutableStateOf("") }
    var financedText by rememberSaveable {
        mutableStateOf(
            if (initialFinancedAmount != null && initialFinancedAmount > 0.0) {
                FinancialMathUtils.formatEditableAmount(initialFinancedAmount)
            } else ""
        )
    }
    var loanInterestRateText by rememberSaveable {
        mutableStateOf(
            if (initialInterestRate != null && initialInterestRate > 0.0) {
                FinancialMathUtils.formatEditableAmount(initialInterestRate)
            } else ""
        )
    }
    var loanInterestTypeName by rememberSaveable {
        mutableStateOf(
            if (initialInterestType.equals("FLAT", ignoreCase = true)) {
                InterestCalculationType.FLAT.name
            } else {
                InterestCalculationType.REDUCING.name
            }
        )
    }
    var loanTenureMonthsText by rememberSaveable {
        mutableStateOf(initialTenureMonths?.takeIf { it > 0 }?.toString() ?: "")
    }
    var loanPaymentDueDayText by rememberSaveable {
        mutableStateOf(initialPaymentDueDay?.takeIf { it in 1..31 }?.toString() ?: "")
    }
    var loanEmiAmountText by rememberSaveable {
        mutableStateOf(
            if (initialEmiAmount != null && initialEmiAmount > 0.0) {
                FinancialMathUtils.formatEditableAmount(initialEmiAmount)
            } else ""
        )
    }
    var showOptionalLoanTerms by rememberSaveable {
        mutableStateOf(
            (initialInterestRate != null && initialInterestRate > 0.0) ||
                    (initialTenureMonths != null && initialTenureMonths > 0) ||
                    (initialEmiAmount != null && initialEmiAmount > 0.0)
        )
    }
    var enableSinkingFund by rememberSaveable { mutableStateOf(false) }
    var selectedEnvelopeId by rememberSaveable { mutableStateOf<Long?>(null) }
    var hasPrefilled by rememberSaveable(assetId) { mutableStateOf(false) }

    // S6-10: Prefill edit form once so rotation/re-emission does not overwrite user edits.
    LaunchedEffect(existingAsset) {
        if (!hasPrefilled && existingAsset != null) {
            name = existingAsset.assetName
            selectedCategoryName = existingAsset.category.name
            costText = FinancialMathUtils.formatEditableAmount(existingAsset.purchaseCost)
            frictionalText = if (existingAsset.frictionalCost > 0.0) {
                FinancialMathUtils.formatEditableAmount(existingAsset.frictionalCost)
            } else ""
            salvageText = if (existingAsset.salvageValue > 0.0) {
                FinancialMathUtils.formatEditableAmount(existingAsset.salvageValue)
            } else ""
            val totalM = existingAsset.usefulLifeMonths
            val y = totalM / 12
            val m = totalM % 12
            yearsText = if (y > 0) y.toString() else ""
            monthsText = if (m > 0) m.toString() else ""
            selectedDepreciationMethodName = existingAsset.depreciationMethod.name
            expectedReturnRateText =
                FinancialMathUtils.formatEditableAmount(existingAsset.expectedReturnRate)
            opportunityCostRateText =
                FinancialMathUtils.formatEditableAmount(existingAsset.opportunityCostRate)
            quantityText = existingAsset.quantity.toString()
            unitText = existingAsset.unit
            purityText = existingAsset.purity
            includeInNetWorth = existingAsset.includeInNetWorth
            notes = existingAsset.notes
            purchaseTimestamp = existingAsset.purchaseDate
            if (existingAsset.reserveEnvelopeId != null) {
                enableSinkingFund = true
                selectedEnvelopeId = existingAsset.reserveEnvelopeId
            }
            hasPrefilled = true
        }
    }

    val formInput = remember(
        name,
        selectedCategory,
        selectedDepreciationMethod,
        isEditMode,
        canEditCost,
        existingAsset,
        costText,
        frictionalText,
        salvageText,
        quantityText,
        expectedReturnRateText,
        opportunityCostRateText,
        enableSinkingFund,
        selectedEnvelopeId,
        isOpeningBalance,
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
        CapitalizedAssetFormInput(
            name = name,
            selectedCategory = selectedCategory,
            selectedDepreciationMethod = selectedDepreciationMethod,
            isEditMode = isEditMode,
            canEditCost = canEditCost,
            existingPurchaseCost = existingAsset?.purchaseCost,
            costText = costText,
            frictionalText = frictionalText,
            salvageText = salvageText,
            quantityText = quantityText,
            expectedReturnRateText = expectedReturnRateText,
            opportunityCostRateText = opportunityCostRateText,
            enableSinkingFund = enableSinkingFund,
            selectedEnvelopeId = selectedEnvelopeId,
            isOpeningBalance = isOpeningBalance,
            paymentOption = paymentOption,
            selectedBankAccountId = selectedBankAccountId,
            downPaymentText = downPaymentText,
            financedText = financedText,
            selectedLoanAccountId = selectedLoanAccountId,
            newLoanName = newLoanName,
            loanInterestRateText = loanInterestRateText,
            loanTenureMonthsText = loanTenureMonthsText,
            loanPaymentDueDayText = loanPaymentDueDayText,
            loanEmiAmountText = loanEmiAmountText
        )
    }

    val currentValidationError = remember(formInput) {
        CapitalizedAssetFormValidation.validate(formInput)
    }
    var validationErrorMessage by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(currentValidationError) {
        if (currentValidationError == null) validationErrorMessage = null
    }

    var showDiscardConfirmDialog by remember { mutableStateOf(false) }
    val initialCreateCostText = remember(initialCost, initialFinancedAmount) {
        val prefillCost = when {
            initialCost != null && initialCost > 0.0 -> initialCost
            initialFinancedAmount != null && initialFinancedAmount > 0.0 -> initialFinancedAmount
            else -> null
        }
        if (prefillCost != null) FinancialMathUtils.formatEditableAmount(prefillCost) else ""
    }
    val initialCreatePurchaseTs = rememberSaveable(assetId) { purchaseTimestamp }
    val isFormDirty = if (isEditMode) {
        val orig = existingAsset
        hasPrefilled && orig != null && run {
            val origCostText = FinancialMathUtils.formatEditableAmount(orig.purchaseCost)
            val origFrictionalText = if (orig.frictionalCost > 0.0) {
                FinancialMathUtils.formatEditableAmount(orig.frictionalCost)
            } else ""
            val origSalvageText = if (orig.salvageValue > 0.0) {
                FinancialMathUtils.formatEditableAmount(orig.salvageValue)
            } else ""
            val origYears = (orig.usefulLifeMonths / 12).let { if (it > 0) it.toString() else "" }
            val origMonths = (orig.usefulLifeMonths % 12).let { if (it > 0) it.toString() else "" }
            name != orig.assetName ||
                    selectedCategory != orig.category ||
                    costText != origCostText ||
                    frictionalText != origFrictionalText ||
                    salvageText != origSalvageText ||
                    yearsText != origYears ||
                    monthsText != origMonths ||
                    selectedDepreciationMethod != orig.depreciationMethod ||
                    notes != orig.notes ||
                    purchaseTimestamp != orig.purchaseDate ||
                    includeInNetWorth != orig.includeInNetWorth ||
                    quantityText != orig.quantity.toString() ||
                    unitText != orig.unit ||
                    purityText != orig.purity ||
                    expectedReturnRateText != FinancialMathUtils.formatEditableAmount(orig.expectedReturnRate) ||
                    opportunityCostRateText != FinancialMathUtils.formatEditableAmount(orig.opportunityCostRate) ||
                    enableSinkingFund != (orig.reserveEnvelopeId != null) ||
                    selectedEnvelopeId != orig.reserveEnvelopeId
        }
    } else {
        val origFinancedText = if (initialFinancedAmount != null && initialFinancedAmount > 0.0) {
            FinancialMathUtils.formatEditableAmount(initialFinancedAmount)
        } else ""
        val origLoanRateText = if (initialInterestRate != null && initialInterestRate > 0.0) {
            FinancialMathUtils.formatEditableAmount(initialInterestRate)
        } else ""
        val origPaymentOption = when (initialPaymentOption?.uppercase()) {
            "LOAN", "SPLIT" -> initialPaymentOption.uppercase()
            else -> "CASH"
        }
        name != initialName ||
                selectedCategory != null ||
                costText != initialCreateCostText ||
                frictionalText.isNotBlank() ||
                salvageText.isNotBlank() ||
                yearsText != "3" ||
                monthsText.isNotBlank() ||
                selectedDepreciationMethod != DepreciationMethod.STRAIGHT_LINE ||
                notes != initialNotes ||
                purchaseTimestamp != initialCreatePurchaseTs ||
                includeInNetWorth != initialIncludeInNetWorth ||
                paymentOption != origPaymentOption ||
                financedText != origFinancedText ||
                newLoanName != initialLoanCounterpartyName ||
                loanInterestRateText != origLoanRateText ||
                downPaymentText.isNotBlank() ||
                selectedBankAccountId != null ||
                selectedLoanAccountId != null ||
                enableSinkingFund ||
                selectedEnvelopeId != null
    }
    val handleDismiss: () -> Unit = {
        if (isFormDirty) showDiscardConfirmDialog = true else onNavigateBack()
    }
    BackHandler { handleDismiss() }

    if (showDiscardConfirmDialog) {
        ConfirmationDialog(
            title = "Discard Asset",
            message = "You have unsaved asset details. Discard and go back?",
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
                title = if (isEditMode) "Edit Physical Asset" else "Capitalize Physical Asset",
                onDismiss = handleDismiss,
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
                    val previousCategory = selectedCategory
                    selectedCategoryName = category.name
                    when (category) {
                        AssetCategory.GOLD -> {
                            unitText = "Grams"
                            purityText = "24K"
                            selectedDepreciationMethodName = DepreciationMethod.NONE.name
                            showQuantityDetails = true
                        }

                        AssetCategory.REAL_ESTATE -> {
                            unitText = "Sq.Ft"
                            purityText = ""
                            selectedDepreciationMethodName = DepreciationMethod.NONE.name
                            showQuantityDetails = true
                        }

                        else -> {
                            // S6-13: Reset bullion/real-estate defaults when switching back to depreciating categories.
                            if (previousCategory == AssetCategory.GOLD || previousCategory == AssetCategory.REAL_ESTATE) {
                                if (unitText == "Grams" || unitText == "Sq.Ft") unitText = "Units"
                                if (purityText == "24K") purityText = ""
                            }
                            if (selectedDepreciationMethod == DepreciationMethod.NONE) {
                                selectedDepreciationMethodName =
                                    DepreciationMethod.STRAIGHT_LINE.name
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
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Edit interest rate, tenure, EMI due day, or notes on the loan screen.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TextButton(onClick = { onNavigateToEditLoan(linkedLoanId) }) {
                            Text(
                                text = "Edit Loan",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (selectedCategory == AssetCategory.GOLD || selectedCategory == AssetCategory.REAL_ESTATE) {
                CapitalizedAssetNonDepreciatingBanner(
                    selectedCategory = selectedCategory,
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
                    onDepreciationMethodChange = { selectedDepreciationMethodName = it.name },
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

                val totalWithFriction = remember(costText, frictionalText) {
                    (FinancialMathUtils.parseDecimalInput(costText) ?: 0.0) +
                            (FinancialMathUtils.parseDecimalInput(frictionalText) ?: 0.0)
                }
                val prefillFinanced = initialFinancedAmount
                val showSwitchToSplitBanner = !isOpeningBalance &&
                        paymentOption == "LOAN" &&
                        prefillFinanced != null && prefillFinanced > 0.0 &&
                        totalWithFriction > prefillFinanced + 0.005
                if (showSwitchToSplitBanner) {
                    val downAmt = totalWithFriction - prefillFinanced
                    val formattedTotal = FinancialMathUtils.formatEditableAmount(totalWithFriction)
                    val formattedFinanced = FinancialMathUtils.formatEditableAmount(prefillFinanced)
                    val formattedDown = FinancialMathUtils.formatEditableAmount(downAmt)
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
                                text = "Asset cost ($formattedTotal) is higher than your loan amount ($formattedFinanced). Switch to Split to pay $formattedDown as down payment.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            OutlinedButton(
                                onClick = {
                                    paymentOption = "SPLIT"
                                    financedText = formattedFinanced
                                    downPaymentText = formattedDown
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Switch to Split (Down Payment + Loan)",
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                val isCreatingNewLoan = !isOpeningBalance &&
                        (paymentOption == "LOAN" || paymentOption == "SPLIT") &&
                        selectedLoanAccountId == null
                if (isCreatingNewLoan) {
                    CapitalizedAssetLoanTermsCard(
                        showOptionalLoanTerms = showOptionalLoanTerms,
                        onToggleShowOptionalLoanTerms = {
                            showOptionalLoanTerms = !showOptionalLoanTerms
                        },
                        paymentOption = paymentOption,
                        costText = costText,
                        frictionalText = frictionalText,
                        financedText = financedText,
                        loanInterestRateText = loanInterestRateText,
                        onLoanInterestRateChange = { loanInterestRateText = it },
                        loanTenureMonthsText = loanTenureMonthsText,
                        onLoanTenureMonthsChange = { loanTenureMonthsText = it },
                        loanInterestTypeName = loanInterestTypeName,
                        onLoanInterestTypeChange = { loanInterestTypeName = it },
                        loanPaymentDueDayText = loanPaymentDueDayText,
                        onLoanPaymentDueDayChange = { loanPaymentDueDayText = it },
                        loanEmiAmountText = loanEmiAmountText,
                        onLoanEmiAmountChange = { loanEmiAmountText = it }
                    )
                }
            } else {
                val formatter = LocalFinancialPrivacyFormatter.current
                val baseCostValue = remember(costText, existingAsset) {
                    FinancialMathUtils.parseDecimalInput(costText)
                        ?: existingAsset?.purchaseCost
                        ?: 0.0
                }
                val sunkCostValue = remember(frictionalText, existingAsset, canEditFrictionalCost) {
                    if (canEditFrictionalCost) {
                        FinancialMathUtils.parseDecimalInput(frictionalText) ?: 0.0
                    } else {
                        existingAsset?.frictionalCost ?: 0.0
                    }
                }
                val totalOutlay = baseCostValue + sunkCostValue

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Acquisition & Sunk Cost",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        CurrencyAmountField(
                            value = frictionalText,
                            onValueChange = { if (canEditFrictionalCost) frictionalText = it },
                            readOnly = !canEditFrictionalCost,
                            showCalculator = canEditFrictionalCost,
                            label = "Sunk / Frictional Cost (${formatter.currencySymbol})",
                            currencySymbol = formatter.currencySymbol,
                            supportingText = {
                                Text(
                                    text = when {
                                        !hasCapitalizationJournal ->
                                            "Opening balance asset — no cash/expense journal posted."

                                        !canEditFrictionalCost ->
                                            "Sunk cost is locked because depreciation, disposal, split financing, or loan repayments exist."

                                        else ->
                                            "Taxes, registration, delivery, or installation expensed at acquisition."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Base ${formatter.formatExact(baseCostValue)} + Sunk ${
                                    formatter.formatExact(sunkCostValue)
                                }",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "Total ${formatter.formatExact(totalOutlay)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false
                            )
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
                                    text = "Replacement Sinking Fund",
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                InfoIconButton(
                                    topic = HelpTopic.ASSET_REPLACEMENT_SINKING_FUND,
                                    compact = true
                                )
                            }
                            Text(
                                text = "Auto-reserve cash into an envelope as monthly depreciation occurs",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Switch(
                            checked = enableSinkingFund,
                            onCheckedChange = { enableSinkingFund = it }
                        )
                    }

                    if (enableSinkingFund) {
                        Text(
                            text = "Target Replacement Envelope",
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
                                    label = {
                                        Text(
                                            text = env.name,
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

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Include in Net Worth",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Include this asset's book value in Net Worth totals",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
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

            LoadingActionButton(
                text = if (isEditMode) "Save Changes" else "Capitalize Physical Asset",
                isLoading = isSubmitting,
                onClick = {
                    if (currentValidationError != null) {
                        validationErrorMessage = currentValidationError
                        return@LoadingActionButton
                    }
                    validationErrorMessage = null

                    val salvage = FinancialMathUtils.parseDecimalInput(salvageText) ?: 0.0
                    val qty = FinancialMathUtils.parseDecimalInput(quantityText) ?: 1.0
                    val expectedRate =
                        FinancialMathUtils.parseDecimalInput(expectedReturnRateText) ?: 12.0
                    val opportunityRate =
                        FinancialMathUtils.parseDecimalInput(opportunityCostRateText) ?: 6.0
                    val category = selectedCategory ?: return@LoadingActionButton

                    if (isEditMode) {
                        val parsedEditedCost = if (canEditCost) {
                            FinancialMathUtils.parseDecimalInput(costText)
                        } else null
                        val parsedEditedFrictional = if (canEditFrictionalCost) {
                            if (frictionalText.isBlank()) 0.0
                            else FinancialMathUtils.parseDecimalInput(frictionalText)
                        } else null
                        if (name.isNotBlank() &&
                            (!canEditCost || (parsedEditedCost != null && parsedEditedCost > 0.0)) &&
                            (!canEditFrictionalCost || (parsedEditedFrictional != null && parsedEditedFrictional >= 0.0))
                        ) {
                            val isMarketValued =
                                category == AssetCategory.GOLD || category == AssetCategory.REAL_ESTATE
                            onUpdate?.invoke(
                                name,
                                category,
                                parsedEditedCost,
                                salvage,
                                effectiveUsefulLifeMonths,
                                if (isMarketValued) DepreciationMethod.NONE else selectedDepreciationMethod,
                                qty,
                                unitText.ifBlank { "Units" },
                                purityText,
                                includeInNetWorth,
                                if (enableSinkingFund) selectedEnvelopeId else null,
                                notes,
                                if (canEditPurchaseDate) purchaseTimestamp else null,
                                if (isMarketValued) null else expectedRate,
                                if (isMarketValued) null else opportunityRate,
                                parsedEditedFrictional
                            )
                        }
                        return@LoadingActionButton
                    }

                    val cost = FinancialMathUtils.parseDecimalInput(costText) ?: 0.0
                    val frictional = if (isOpeningBalance) 0.0 else {
                        FinancialMathUtils.parseDecimalInput(frictionalText) ?: 0.0
                    }
                    // S6-11: Blank SPLIT down payment defaults to 0.0 (not cost + frictional).
                    val downPayment = if (isOpeningBalance) {
                        0.0
                    } else {
                        when (paymentOption) {
                            "CASH" -> cost + frictional
                            "LOAN" -> 0.0
                            "SPLIT" -> FinancialMathUtils.parseDecimalInput(downPaymentText) ?: 0.0
                            else -> cost + frictional
                        }
                    }
                    val financed = if (isOpeningBalance) {
                        0.0
                    } else {
                        when (paymentOption) {
                            "CASH" -> 0.0
                            "LOAN" -> cost + frictional
                            "SPLIT" -> FinancialMathUtils.parseDecimalInput(financedText) ?: 0.0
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
                            if (isOpeningBalance || paymentOption == "CASH") 0.0 else {
                                FinancialMathUtils.parseDecimalInput(loanInterestRateText) ?: 0.0
                            },
                            if (loanInterestTypeName == InterestCalculationType.FLAT.name) {
                                InterestCalculationType.FLAT
                            } else {
                                InterestCalculationType.REDUCING
                            },
                            if (isOpeningBalance || paymentOption == "CASH") null else loanTenureMonthsText.toIntOrNull(),
                            if (isOpeningBalance || paymentOption == "CASH") null else loanPaymentDueDayText.toIntOrNull(),
                            if (isOpeningBalance || paymentOption == "CASH") null else {
                                FinancialMathUtils.parseDecimalInput(loanEmiAmountText)
                            },
                            if (category == AssetCategory.GOLD || category == AssetCategory.REAL_ESTATE) {
                                DepreciationMethod.NONE
                            } else {
                                selectedDepreciationMethod
                            },
                            expectedRate,
                            opportunityRate,
                            notes,
                            purchaseTimestamp
                        )
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            )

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
