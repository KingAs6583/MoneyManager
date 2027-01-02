package com.fidluc.moneymanager.feature.debts

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.EditorTopBar
import com.fidluc.moneymanager.core.ui.components.MoneyManagerDatePickerDialog
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.InterestCalculationType
import com.fidluc.moneymanager.domain.debt.LoanAmortizationEngine
import com.fidluc.moneymanager.feature.debts.components.DebtLoanPrincipalInterestCard
import com.fidluc.moneymanager.feature.debts.components.DebtLoanRepaymentAccountCard
import com.fidluc.moneymanager.feature.debts.components.DebtLoanTypeSelectionCard
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

/**
 * Dedicated full-screen route for creating personal loans, IOUs, and counterparty debts.
 * Complies with the Zero Popup Alert Dialog & Full-Screen Creation Rule, eliminating
 * modal bottom sheet keyboard jitter, flickering, and cramped inputs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateDebtLoanScreen(
    viewModel: DebtLoanViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    initialType: String = "LENT_TO_OTHER",
    prefilledCounterpartyName: String? = null,
    debtLoanId: Long? = null,
    onNavigateToCreateAsset: (
        lenderName: String,
        amount: Double?,
        interestRate: Double?,
        interestType: String,
        tenureMonths: Int?,
        paymentDueDay: Int?,
        emiAmount: Double?
    ) -> Unit = { _, _, _, _, _, _, _ -> }
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val isEditMode = debtLoanId != null && debtLoanId > 0L
    var isPrefillLoaded by rememberSaveable(debtLoanId) { mutableStateOf(!isEditMode) }
    var initialEditSnapshot by rememberSaveable(
        debtLoanId,
        stateSaver = androidx.compose.runtime.saveable.listSaver<DebtLoanFormSnapshot?, Any?>(
            save = { snap ->
                if (snap == null) {
                    emptyList()
                } else {
                    listOf(
                        snap.counterpartyName,
                        snap.debtTypeName,
                        snap.amountText,
                        snap.startTimestamp,
                        snap.dueTimestamp ?: -1L,
                        snap.interestRateText,
                        snap.interestTypeName,
                        snap.tenureMonthsText,
                        snap.paymentDueDayText,
                        snap.emiText,
                        snap.selectedAssetId ?: -1L,
                        snap.notes
                    )
                }
            },
            restore = { saved ->
                if (saved.isEmpty()) {
                    null
                } else {
                    DebtLoanFormSnapshot(
                        counterpartyName = saved[0] as String,
                        debtTypeName = saved[1] as String,
                        amountText = saved[2] as String,
                        startTimestamp = saved[3] as Long,
                        dueTimestamp = (saved[4] as Long).takeIf { it >= 0L },
                        interestRateText = saved[5] as String,
                        interestTypeName = saved[6] as String,
                        tenureMonthsText = saved[7] as String,
                        paymentDueDayText = saved[8] as String,
                        emiText = saved[9] as String,
                        selectedAssetId = (saved[10] as Long).takeIf { it >= 0L },
                        notes = saved[11] as String
                    )
                }
            }
        )
    ) { mutableStateOf(null) }
    val isPrefillLoading = isEditMode && !isPrefillLoaded

    val initialDebtTypeName = remember(initialType) {
        when {
            initialType.equals("FORMAL_LOAN", ignoreCase = true) -> DebtType.FORMAL_LOAN.name
            initialType.equals(
                "BORROWED_FROM_OTHER",
                ignoreCase = true
            ) -> DebtType.BORROWED_FROM_OTHER.name

            else -> DebtType.LENT_TO_OTHER.name
        }
    }
    var debtTypeName by rememberSaveable {
        mutableStateOf(initialDebtTypeName)
    }
    val debtType = DebtType.valueOf(debtTypeName)

    var counterpartyName by rememberSaveable { mutableStateOf(prefilledCounterpartyName ?: "") }
    var nameError by remember { mutableStateOf<String?>(null) }
    var amountText by rememberSaveable { mutableStateOf("") }
    var amountError by remember { mutableStateOf<String?>(null) }
    var bankError by remember { mutableStateOf<String?>(null) }

    val counterpartyOptions by viewModel.counterpartyOptions.collectAsStateWithLifecycle()
    var selectedContactAccountId by rememberSaveable { mutableStateOf<Long?>(null) }
    var isNewContactMode by rememberSaveable { mutableStateOf(true) }

    val availableContacts = remember(counterpartyOptions, debtType) {
        counterpartyOptions.filter { it.debtType == debtType }
    }

    LaunchedEffect(availableContacts) {
        if (!isEditMode && selectedContactAccountId == null && availableContacts.isNotEmpty() && !isNewContactMode) {
            val prefilled = availableContacts.firstOrNull {
                it.name.equals(
                    prefilledCounterpartyName,
                    ignoreCase = true
                )
            }
                ?: availableContacts.first()
            selectedContactAccountId = prefilled.accountId
            counterpartyName = prefilled.name
        } else if (availableContacts.isEmpty()) {
            isNewContactMode = true
        }
    }

    val bankAccountsState by viewModel.bankAccountsUiState.collectAsStateWithLifecycle()
    var selectedBankId by rememberSaveable { mutableLongStateOf(0L) }

    var startTimestamp by rememberSaveable { mutableLongStateOf(System.currentTimeMillis()) }
    val initialStartTimestamp by rememberSaveable(debtLoanId) { mutableLongStateOf(startTimestamp) }
    var dueTimestamp by rememberSaveable { mutableStateOf<Long?>(null) }
    var lastAutoDueStartTimestamp by rememberSaveable(debtLoanId) { mutableStateOf<Long?>(null) }
    var lastAutoDueTenure by rememberSaveable(debtLoanId) { mutableStateOf<String?>(null) }
    var initialAutoDueTimestamp by rememberSaveable(debtLoanId) { mutableStateOf<Long?>(null) }
    var resolvedDebtId by rememberSaveable(debtLoanId) { mutableStateOf(debtLoanId) }

    var showStartDatePicker by remember { mutableStateOf(false) }
    var showDueDatePicker by remember { mutableStateOf(false) }

    var interestRateText by rememberSaveable { mutableStateOf("") }
    var interestTypeName by rememberSaveable { mutableStateOf(InterestCalculationType.REDUCING.name) }
    val interestType = InterestCalculationType.valueOf(interestTypeName)
    var tenureMonthsText by rememberSaveable { mutableStateOf("36") }
    var paymentDueDayText by rememberSaveable { mutableStateOf("5") }
    var selectedAssetId by rememberSaveable { mutableStateOf<Long?>(null) }
    var isOpeningBalance by rememberSaveable { mutableStateOf(false) }
    var isDirectToSeller by rememberSaveable { mutableStateOf(false) }
    val activeAssets by viewModel.activeAssets.collectAsStateWithLifecycle()

    var notes by rememberSaveable { mutableStateOf("") }
    val isSubmitting by viewModel.isSaving.collectAsStateWithLifecycle()
    var remainingAmountText by rememberSaveable { mutableStateOf("") }
    var remainingAmountError by remember { mutableStateOf<String?>(null) }
    var emiText by rememberSaveable { mutableStateOf("") }
    var isEmiManuallyEdited by rememberSaveable { mutableStateOf(false) }

    val liveCalculatedEmi = remember(
        amountText,
        remainingAmountText,
        isOpeningBalance,
        interestRateText,
        tenureMonthsText,
        interestType
    ) {
        val remainingP =
            if (isOpeningBalance) FinancialMathUtils.parseDecimalInput(remainingAmountText) else null
        val p =
            if (remainingP != null && remainingP > 0.0) remainingP
            else (FinancialMathUtils.parseDecimalInput(amountText) ?: 0.0)
        val r = FinancialMathUtils.parseDecimalInput(interestRateText) ?: 0.0
        val n = tenureMonthsText.toIntOrNull() ?: 0
        LoanAmortizationEngine.calculateMonthlyEmi(p, r, n, interestType)
    }

    val effectiveReducingApr = remember(
        amountText,
        remainingAmountText,
        isOpeningBalance,
        interestRateText,
        tenureMonthsText,
        interestType
    ) {
        if (interestType != InterestCalculationType.FLAT) return@remember 0.0
        val remainingP =
            if (isOpeningBalance) FinancialMathUtils.parseDecimalInput(remainingAmountText) else null
        val p =
            if (remainingP != null && remainingP > 0.0) remainingP
            else (FinancialMathUtils.parseDecimalInput(amountText) ?: 0.0)
        val r = FinancialMathUtils.parseDecimalInput(interestRateText) ?: 0.0
        val n = tenureMonthsText.toIntOrNull() ?: 0
        LoanAmortizationEngine.calculateEffectiveReducingApr(p, r, n)
    }

    LaunchedEffect(liveCalculatedEmi, isEmiManuallyEdited, isEditMode) {
        if (!isEmiManuallyEdited && !isEditMode) {
            emiText = if (liveCalculatedEmi > 0.0) {
                if (liveCalculatedEmi % 1.0 == 0.0) liveCalculatedEmi.toLong().toString()
                else liveCalculatedEmi.toString()
            } else {
                ""
            }
        }
    }

    LaunchedEffect(debtLoanId) {
        if (debtLoanId != null && debtLoanId > 0L && !isPrefillLoaded) {
            val existing = viewModel.getDebtLoanById(debtLoanId)
                ?: viewModel.getDebtLoanByAccountId(debtLoanId)
            if (existing != null) {
                resolvedDebtId = existing.id
                counterpartyName = existing.counterpartyName
                debtTypeName = existing.debtType.name
                amountText = if (existing.principalAmount % 1.0 == 0.0) {
                    existing.principalAmount.toLong().toString()
                } else {
                    existing.principalAmount.toString()
                }
                startTimestamp = existing.startDate
                dueTimestamp = existing.dueDate
                interestRateText =
                    if (existing.interestRate > 0.0) existing.interestRate.toString() else ""
                interestTypeName = existing.interestType.name
                tenureMonthsText = existing.tenureMonths?.toString() ?: ""
                paymentDueDayText = existing.paymentDueDay?.toString() ?: ""
                val savedEmi = existing.emiAmount
                if (savedEmi != null && savedEmi > 0.0) {
                    emiText = if (savedEmi % 1.0 == 0.0) savedEmi.toLong()
                        .toString() else savedEmi.toString()
                    isEmiManuallyEdited = true
                } else {
                    emiText = ""
                    isEmiManuallyEdited = false
                }
                selectedAssetId = existing.assetId
                notes = existing.notes
                lastAutoDueStartTimestamp = existing.startDate
                lastAutoDueTenure = existing.tenureMonths?.toString() ?: ""
                initialEditSnapshot = DebtLoanFormSnapshot(
                    counterpartyName = existing.counterpartyName,
                    debtTypeName = existing.debtType.name,
                    amountText = if (existing.principalAmount % 1.0 == 0.0) {
                        existing.principalAmount.toLong().toString()
                    } else {
                        existing.principalAmount.toString()
                    },
                    startTimestamp = existing.startDate,
                    dueTimestamp = existing.dueDate,
                    interestRateText = if (existing.interestRate > 0.0) existing.interestRate.toString() else "",
                    interestTypeName = existing.interestType.name,
                    tenureMonthsText = existing.tenureMonths?.toString() ?: "",
                    paymentDueDayText = existing.paymentDueDay?.toString() ?: "",
                    emiText = if (savedEmi != null && savedEmi > 0.0) {
                        if (savedEmi % 1.0 == 0.0) savedEmi.toLong()
                            .toString() else savedEmi.toString()
                    } else {
                        ""
                    },
                    selectedAssetId = existing.assetId,
                    notes = existing.notes
                )
                isPrefillLoaded = true
            } else {
                snackbarHostState.showSnackbar("Loan record not found or was deleted.")
                onNavigateBack()
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.userMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    var showDiscardConfirmDialog by remember { mutableStateOf(false) }
    val isFormDirty = if (isEditMode) {
        val snap = initialEditSnapshot
        isPrefillLoaded && snap != null && (
                counterpartyName != snap.counterpartyName ||
                        debtTypeName != snap.debtTypeName ||
                        amountText != snap.amountText ||
                        startTimestamp != snap.startTimestamp ||
                        dueTimestamp != snap.dueTimestamp ||
                        interestRateText != snap.interestRateText ||
                        interestTypeName != snap.interestTypeName ||
                        tenureMonthsText != snap.tenureMonthsText ||
                        paymentDueDayText != snap.paymentDueDayText ||
                        emiText != snap.emiText ||
                        selectedAssetId != snap.selectedAssetId ||
                        notes != snap.notes
                )
    } else {
        counterpartyName != (prefilledCounterpartyName ?: "") ||
                debtTypeName != initialDebtTypeName ||
                interestTypeName != InterestCalculationType.REDUCING.name ||
                amountText.isNotBlank() ||
                interestRateText.isNotBlank() ||
                tenureMonthsText != "36" ||
                paymentDueDayText != "5" ||
                dueTimestamp != initialAutoDueTimestamp ||
                startTimestamp != initialStartTimestamp ||
                emiText.isNotBlank() ||
                notes.isNotBlank() ||
                selectedAssetId != null ||
                isOpeningBalance ||
                selectedBankId > 0L ||
                isDirectToSeller
    }
    val handleDismiss: () -> Unit = {
        if (isFormDirty) showDiscardConfirmDialog = true else onNavigateBack()
    }
    BackHandler { handleDismiss() }

    if (showDiscardConfirmDialog) {
        ConfirmationDialog(
            title = "Discard Loan Entry",
            message = "You have unsaved loan details. Discard and go back?",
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
                title = if (isEditMode) {
                    when (debtType) {
                        DebtType.LENT_TO_OTHER -> "Edit Loan Given"
                        DebtType.FORMAL_LOAN -> "Edit Bank Loan"
                        else -> "Edit Debt Borrowed"
                    }
                } else {
                    when (debtType) {
                        DebtType.LENT_TO_OTHER -> "Record Loan Given"
                        DebtType.FORMAL_LOAN -> "Record Bank Loan"
                        else -> "Record Debt Borrowed"
                    }
                },
                onDismiss = handleDismiss
            )
        },
        bottomBar = {
            val isAssetPurchaseHandoff =
                !isEditMode && !isOpeningBalance && debtType == DebtType.FORMAL_LOAN && isDirectToSeller
            if (!isAssetPurchaseHandoff) {
                Surface(
                    tonalElevation = 3.dp,
                    shadowElevation = 8.dp,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .imePadding()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Button(
                            onClick = {
                                val trimmedName = counterpartyName.trim()
                                if (trimmedName.isEmpty()) {
                                    nameError = "Please enter contact or lender name"
                                    return@Button
                                }
                                val interestTrimmed = interestRateText.trim()
                                val parsedInterest = if (interestTrimmed.isEmpty()) {
                                    0.0
                                } else {
                                    val r = FinancialMathUtils.parseDecimalInput(interestTrimmed)
                                    if (r == null || !r.isFinite() || r !in 0.0..100.0) {
                                        coroutineScope.launch {
                                            snackbarHostState.showSnackbar("Please enter a valid interest rate (0-100%).")
                                        }
                                        return@Button
                                    }
                                    r
                                }
                                val parsedTenure =
                                    if (debtType == DebtType.FORMAL_LOAN && tenureMonthsText.isNotBlank()) {
                                        val t = tenureMonthsText.trim().toIntOrNull()
                                        if (t == null || t <= 0) {
                                            coroutineScope.launch {
                                                snackbarHostState.showSnackbar("Please enter a valid positive tenure in months.")
                                            }
                                            return@Button
                                        }
                                        t
                                    } else {
                                        null
                                    }
                                val parsedDueDay =
                                    if (debtType == DebtType.FORMAL_LOAN && paymentDueDayText.isNotBlank()) {
                                        val d = paymentDueDayText.trim().toIntOrNull()
                                        if (d == null || d !in 1..31) {
                                            coroutineScope.launch {
                                                snackbarHostState.showSnackbar("Please enter a payment due day between 1 and 31.")
                                            }
                                            return@Button
                                        }
                                        d
                                    } else {
                                        null
                                    }
                                val parsedEmi = if (debtType == DebtType.FORMAL_LOAN) {
                                    val emiTrimmed = emiText.trim()
                                    if (emiTrimmed.isEmpty()) {
                                        null
                                    } else {
                                        val e = FinancialMathUtils.parseDecimalInput(emiTrimmed)
                                        if (e == null || !e.isFinite() || e <= 0.0) {
                                            coroutineScope.launch {
                                                snackbarHostState.showSnackbar("Please enter a valid positive EMI amount.")
                                            }
                                            return@Button
                                        }
                                        e
                                    }
                                } else {
                                    null
                                }
                                val emiVal = if (debtType == DebtType.FORMAL_LOAN) {
                                    if (isEditMode) parsedEmi
                                    else parsedEmi ?: liveCalculatedEmi.takeIf { it > 0.0 }
                                } else {
                                    null
                                }

                                if (debtLoanId != null && debtLoanId > 0L) {
                                    viewModel.updateLoan(
                                        debtId = resolvedDebtId ?: debtLoanId,
                                        counterpartyName = trimmedName,
                                        dueDate = dueTimestamp,
                                        interestRate = parsedInterest,
                                        notes = notes.trim(),
                                        tenureMonths = parsedTenure,
                                        paymentDueDay = parsedDueDay,
                                        emiAmount = emiVal,
                                        assetId = selectedAssetId,
                                        interestType = interestType,
                                        clearAssetLink = selectedAssetId == null,
                                        clearTenureMonths = debtType == DebtType.FORMAL_LOAN && parsedTenure == null,
                                        clearPaymentDueDay = debtType == DebtType.FORMAL_LOAN && parsedDueDay == null,
                                        clearEmiAmount = debtType == DebtType.FORMAL_LOAN && emiVal == null,
                                        onSuccess = onNavigateBack
                                    )
                                    return@Button
                                }

                                val parsedAmount =
                                    if (amountText.isBlank()) 0.0
                                    else FinancialMathUtils.parseDecimalInput(amountText)
                                if (parsedAmount == null || !parsedAmount.isFinite() || parsedAmount < 0.0) {
                                    amountError = "Please enter a valid amount (0 or greater)"
                                    return@Button
                                }
                                val parsedRemaining =
                                    if (isOpeningBalance && remainingAmountText.isNotBlank()) {
                                        val rem =
                                            FinancialMathUtils.parseDecimalInput(remainingAmountText)
                                        if (rem == null || !rem.isFinite() || rem <= 0.0) {
                                            remainingAmountError =
                                                "Please enter a valid positive remaining balance"
                                            return@Button
                                        }
                                        if (rem > parsedAmount) {
                                            remainingAmountError =
                                                "Remaining balance cannot exceed original amount"
                                            return@Button
                                        }
                                        rem
                                    } else {
                                        null
                                    }
                                if (!isOpeningBalance && selectedBankId == 0L) {
                                    bankError = "Please select a funding account (Bank or Cash)"
                                    return@Button
                                }

                                viewModel.createLoan(
                                    counterpartyName = trimmedName,
                                    debtType = debtType,
                                    amount = parsedAmount,
                                    bankAccountId = selectedBankId,
                                    startDate = startTimestamp,
                                    dueDate = dueTimestamp,
                                    interestRate = parsedInterest,
                                    notes = notes.trim(),
                                    existingAccountId = if (!isNewContactMode) selectedContactAccountId else null,
                                    tenureMonths = parsedTenure,
                                    emiAmount = emiVal,
                                    paymentDueDay = parsedDueDay,
                                    assetId = selectedAssetId,
                                    isOpeningBalance = isOpeningBalance,
                                    openingRemainingAmount = parsedRemaining,
                                    interestType = interestType,
                                    isDirectToSeller = false,
                                    directAssetAccountId = null,
                                    onSuccess = onNavigateBack
                                )
                            },
                            enabled = !isSubmitting && !isPrefillLoading,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = when (debtType) {
                                    DebtType.LENT_TO_OTHER -> finColors.income
                                    DebtType.FORMAL_LOAN -> finColors.walletBlue
                                    else -> finColors.rose
                                },
                                contentColor = when (debtType) {
                                    DebtType.LENT_TO_OTHER -> finColors.onIncome
                                    DebtType.FORMAL_LOAN -> finColors.onWalletBlue
                                    else -> finColors.onRose
                                }
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                        ) {
                            Text(
                                text = if (isEditMode) "Save Changes" else when (debtType) {
                                    DebtType.FORMAL_LOAN -> "Save Loan Setup"
                                    else -> "Save Contact"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        },
        snackbarHostState = snackbarHostState,
        isStandalone = true,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (isEditMode) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (debtType == DebtType.FORMAL_LOAN) {
                            "Type, Principal, and Disbursement Account are locked to preserve ledger integrity. You can edit Lender Name, Interest Rate, Tenure, EMI, EMI Due Day, Maturity Date, Collateral, and Notes."
                        } else {
                            "Type, Principal, and Account are locked to preserve ledger integrity. You can edit Counterparty Name, Due Date, and Notes."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            DebtLoanTypeSelectionCard(
                debtType = debtType,
                onDebtTypeChange = {
                    debtTypeName = it.name
                    selectedContactAccountId = null
                    isOpeningBalance = false
                    if (it != DebtType.FORMAL_LOAN) {
                        isDirectToSeller = false
                    }
                    bankError = null
                },
                isEditMode = isEditMode,
                isOpeningBalance = isOpeningBalance,
                onOpeningBalanceChange = {
                    isOpeningBalance = it
                    if (it) isDirectToSeller = false
                    bankError = null
                },
                counterpartyName = counterpartyName,
                onCounterpartyNameChange = {
                    counterpartyName = it
                    nameError = null
                },
                nameError = nameError,
                availableContacts = availableContacts,
                selectedContactAccountId = selectedContactAccountId,
                onContactAccountSelect = { accountId, name ->
                    selectedContactAccountId = accountId
                    counterpartyName = name
                    nameError = null
                },
                isNewContactMode = isNewContactMode,
                onNewContactModeChange = { isNewContactMode = it },
                formatter = formatter,
                isNameReadOnly = isPrefillLoading
            )

            DebtLoanPrincipalInterestCard(
                amountText = amountText,
                onAmountChange = {
                    if (!isEditMode) {
                        amountText = it
                        amountError = null
                    }
                },
                amountError = amountError,
                remainingAmountText = remainingAmountText,
                onRemainingAmountChange = {
                    if (!isEditMode) {
                        remainingAmountText = it
                        remainingAmountError = null
                    }
                },
                remainingAmountError = remainingAmountError,
                isEditMode = isEditMode,
                isOpeningBalance = isOpeningBalance,
                debtType = debtType,
                interestRateText = interestRateText,
                onInterestRateChange = { interestRateText = it },
                interestType = interestType,
                onInterestTypeChange = { interestTypeName = it.name },
                effectiveReducingApr = effectiveReducingApr,
                tenureMonthsText = tenureMonthsText,
                onTenureMonthsChange = { tenureMonthsText = it },
                paymentDueDayText = paymentDueDayText,
                onPaymentDueDayChange = { paymentDueDayText = it },
                emiText = emiText,
                onEmiChange = {
                    emiText = it
                    isEmiManuallyEdited = true
                },
                isEmiManuallyEdited = isEmiManuallyEdited,
                onResetAutoEmi = {
                    isEmiManuallyEdited = false
                    emiText = if (liveCalculatedEmi > 0.0) {
                        if (liveCalculatedEmi % 1.0 == 0.0) liveCalculatedEmi.toLong().toString()
                        else liveCalculatedEmi.toString()
                    } else {
                        ""
                    }
                },
                liveCalculatedEmi = liveCalculatedEmi,
                activeAssets = activeAssets,
                selectedAssetId = selectedAssetId,
                onAssetSelect = {
                    selectedAssetId = it
                    if (it != null) bankError = null
                },
                formatter = formatter,
                isDirectToSeller = false,
                onCreateFinancedAsset = null
            )

            // Auto-calculate maturity date for Formal Loans from Start Date + Tenure Months
            LaunchedEffect(debtType, startTimestamp, tenureMonthsText, isPrefillLoaded) {
                if (debtType != DebtType.FORMAL_LOAN) return@LaunchedEffect
                if (isEditMode && !isPrefillLoaded) return@LaunchedEffect
                if (isEditMode &&
                    startTimestamp == lastAutoDueStartTimestamp &&
                    tenureMonthsText == lastAutoDueTenure
                ) {
                    return@LaunchedEffect
                }
                val months = tenureMonthsText.toIntOrNull() ?: 0
                if (months > 0) {
                    val cal = java.util.Calendar.getInstance().apply {
                        timeInMillis = startTimestamp
                        add(java.util.Calendar.MONTH, months)
                    }
                    dueTimestamp = cal.timeInMillis
                    if (!isEditMode && initialAutoDueTimestamp == null) {
                        initialAutoDueTimestamp = cal.timeInMillis
                    }
                    lastAutoDueStartTimestamp = startTimestamp
                    lastAutoDueTenure = tenureMonthsText
                } else if (isEditMode && tenureMonthsText.isBlank()) {
                    dueTimestamp = null
                    lastAutoDueTenure = tenureMonthsText
                }
            }

            DebtLoanRepaymentAccountCard(
                isEditMode = isEditMode,
                isOpeningBalance = isOpeningBalance,
                debtType = debtType,
                bankAccountsState = bankAccountsState,
                selectedBankId = selectedBankId,
                onBankSelect = {
                    selectedBankId = it
                    bankError = null
                },
                bankError = bankError,
                startTimestamp = startTimestamp,
                onOpenStartDatePicker = { showStartDatePicker = true },
                dueTimestamp = dueTimestamp,
                onOpenDueDatePicker = { showDueDatePicker = true },
                onDueDateChange = { dueTimestamp = it },
                notes = notes,
                onNotesChange = { notes = it },
                showDateFields = remember(isEditMode, debtType, amountText) {
                    isEditMode || debtType == DebtType.FORMAL_LOAN ||
                            (FinancialMathUtils.parseDecimalInput(amountText) ?: 0.0) > 0.0
                },
                isDirectToSeller = isDirectToSeller,
                onDirectToSellerChange = {
                    isDirectToSeller = it
                    bankError = null
                },
                onContinueToAssetScreen = {
                    onNavigateToCreateAsset(
                        counterpartyName.trim(),
                        FinancialMathUtils.parseDecimalInput(amountText)?.takeIf { it > 0.0 },
                        FinancialMathUtils.parseDecimalInput(interestRateText)?.takeIf { it > 0.0 },
                        interestTypeName,
                        tenureMonthsText.toIntOrNull()?.takeIf { it > 0 },
                        paymentDueDayText.toIntOrNull()?.takeIf { it in 1..31 },
                        FinancialMathUtils.parseDecimalInput(emiText)?.takeIf { it > 0.0 }
                    )
                }
            )

            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    // Date Pickers
    if (showStartDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = startTimestamp)
        MoneyManagerDatePickerDialog(
            state = datePickerState,
            onDismissRequest = { showStartDatePicker = false },
            onConfirm = { selectedMillis ->
                selectedMillis?.let { startTimestamp = it }
                showStartDatePicker = false
            }
        )
    }

    if (showDueDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = dueTimestamp
                ?: (startTimestamp + TimeUnit.DAYS.toMillis(30))
        )
        MoneyManagerDatePickerDialog(
            state = datePickerState,
            onDismissRequest = { showDueDatePicker = false },
            onConfirm = { selectedMillis ->
                selectedMillis?.let { dueTimestamp = it }
                showDueDatePicker = false
            }
        )
    }
}

private data class DebtLoanFormSnapshot(
    val counterpartyName: String,
    val debtTypeName: String,
    val amountText: String,
    val startTimestamp: Long,
    val dueTimestamp: Long?,
    val interestRateText: String,
    val interestTypeName: String,
    val tenureMonthsText: String,
    val paymentDueDayText: String,
    val emiText: String,
    val selectedAssetId: Long?,
    val notes: String
)
