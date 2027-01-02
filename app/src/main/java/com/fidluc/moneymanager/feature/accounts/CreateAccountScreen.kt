package com.fidluc.moneymanager.feature.accounts

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.CurrencyAmountField
import com.fidluc.moneymanager.core.ui.components.EditorTopBar
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenu
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenuItem
import com.fidluc.moneymanager.core.ui.components.rememberCurrencyVisualTransformation
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.NumericInputGrouping
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.launch

private data class AccountTypeOption(
    val label: String,
    val type: AccountType,
    val subType: AccountSubType
)

private val STANDARD_ACCOUNT_TYPE_OPTIONS = listOf(
    AccountTypeOption("Bank Account (Savings / Current)", AccountType.ASSET, AccountSubType.BANK),
    AccountTypeOption("Cash in Hand / Physical Wallet", AccountType.ASSET, AccountSubType.CASH),
    AccountTypeOption("Credit Card", AccountType.LIABILITY, AccountSubType.CREDIT_CARD),
    AccountTypeOption(
        "Brokerage & Demat (Stocks / Mutual Funds)",
        AccountType.ASSET,
        AccountSubType.BROKERAGE
    )
)

/**
 * Full-screen creation and editing view for standard financial accounts (Bank, Cash, Credit Card,
 * Brokerage). Preserves non-standard subTypes if opened directly in edit mode, and gates updates
 * until async prefill completes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateAccountScreen(
    modifier: Modifier = Modifier,
    accountId: Long? = null,
    viewModel: AccountCategoryHubViewModel,
    onNavigateBack: () -> Unit
) {
    val accountsState by viewModel.accountsUiState.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarScope = rememberCoroutineScope()
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    val isEditMode = accountId != null && accountId > 0L

    var nameError by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var initialBalanceText by remember { mutableStateOf("") }
    var initialOpeningBalanceText by remember { mutableStateOf("") }
    var creditLimitText by remember { mutableStateOf("") }
    var billingCycleDayText by remember { mutableStateOf("15") }
    var paymentDueDayText by remember { mutableStateOf("5") }
    var notes by remember { mutableStateOf("") }
    var selectedTypeOption by remember { mutableStateOf(STANDARD_ACCOUNT_TYPE_OPTIONS.first()) }
    var loadedNonStandardOption by remember { mutableStateOf<AccountTypeOption?>(null) }
    var loadedDefaultEnvelopeId by remember { mutableStateOf<Long?>(null) }
    var includeInNetWorth by remember { mutableStateOf(true) }
    var stealthPercentageText by remember { mutableStateOf("100") }

    var typeMenuExpanded by remember { mutableStateOf(false) }
    var prefilledAccountId by remember { mutableStateOf<Long?>(null) }
    var initialEditAccount by remember {
        mutableStateOf<com.fidluc.moneymanager.data.database.entity.AccountEntity?>(null)
    }

    // Pre-fill existing account if editing (once per accountId so background updates don't overwrite edits)
    LaunchedEffect(accountId, accountsState.allFinancialNodes) {
        if (isEditMode && prefilledAccountId != accountId) {
            val entity = viewModel.getAccountById(accountId)
            if (entity == null) {
                snackbarHostState.showSnackbar("Account not found.")
                onNavigateBack()
                return@LaunchedEffect
            }
            initialEditAccount = entity
            loadedDefaultEnvelopeId = entity.defaultEnvelopeId
            creditLimitText = if (entity.creditLimit > 0.0) {
                if (entity.creditLimit % 1.0 == 0.0) entity.creditLimit.toLong().toString()
                else entity.creditLimit.toString()
            } else ""
            billingCycleDayText = entity.billingCycleDay.toString()
            paymentDueDayText = entity.paymentDueDay.toString()
            notes = entity.notes
            name = entity.name
            val optionMatch =
                STANDARD_ACCOUNT_TYPE_OPTIONS.firstOrNull { it.subType == entity.subType }
            if (optionMatch != null) {
                selectedTypeOption = optionMatch
                loadedNonStandardOption = null
            } else {
                val preserved = AccountTypeOption(
                    label = entity.subType.name.replace("_", " "),
                    type = entity.type,
                    subType = entity.subType
                )
                selectedTypeOption = preserved
                loadedNonStandardOption = preserved
            }
            includeInNetWorth = entity.includeInNetWorth
            stealthPercentageText =
                if (entity.displayPercentage < 100.0) entity.displayPercentage.toInt()
                    .toString() else "100"

            val existingOpeningBal = viewModel.getOpeningBalanceAmount(accountId)
            val resolvedOpeningText = if (existingOpeningBal != null && existingOpeningBal > 0.0) {
                FinancialMathUtils.formatEditableAmount(existingOpeningBal)
            } else {
                ""
            }
            initialBalanceText = resolvedOpeningText
            initialOpeningBalanceText = resolvedOpeningText
            prefilledAccountId = accountId
        }
    }

    LaunchedEffect(Unit) {
        viewModel.userMessage.collect { msg ->
            if (msg.contains("exists", ignoreCase = true)) {
                nameError = msg
            } else {
                snackbarHostState.showSnackbar(msg)
            }
        }
    }

    var showDiscardConfirmDialog by remember { mutableStateOf(false) }
    val isFormDirty = if (isEditMode) {
        val orig = initialEditAccount
        if (prefilledAccountId == accountId && orig != null) {
            val origCreditLimitText = if (orig.creditLimit > 0.0) {
                if (orig.creditLimit % 1.0 == 0.0) orig.creditLimit.toLong().toString()
                else orig.creditLimit.toString()
            } else ""
            val origStealthText =
                if (orig.displayPercentage < 100.0) orig.displayPercentage.toInt()
                    .toString() else "100"
            name != orig.name ||
                    notes != orig.notes ||
                    initialBalanceText != initialOpeningBalanceText ||
                    includeInNetWorth != orig.includeInNetWorth ||
                    creditLimitText != origCreditLimitText ||
                    billingCycleDayText != orig.billingCycleDay.toString() ||
                    paymentDueDayText != orig.paymentDueDay.toString() ||
                    stealthPercentageText != origStealthText ||
                    selectedTypeOption.subType != orig.subType
        } else {
            false
        }
    } else {
        val exposesCardDays = selectedTypeOption.subType == AccountSubType.CREDIT_CARD
        name.isNotBlank() ||
                initialBalanceText.isNotBlank() ||
                creditLimitText.isNotBlank() ||
                notes.isNotBlank() ||
                selectedTypeOption.subType != STANDARD_ACCOUNT_TYPE_OPTIONS.first().subType ||
                !includeInNetWorth ||
                stealthPercentageText != "100" ||
                (exposesCardDays && (billingCycleDayText != "15" || paymentDueDayText != "5"))
    }
    val handleDismiss: () -> Unit = {
        if (isFormDirty) showDiscardConfirmDialog = true else onNavigateBack()
    }
    BackHandler { handleDismiss() }

    if (showDiscardConfirmDialog) {
        ConfirmationDialog(
            title = "Discard Account",
            message = "You have unsaved account details. Discard and go back?",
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
            var showOverflowMenu by remember { mutableStateOf(false) }
            var showArchiveConfirmDialog by remember { mutableStateOf(false) }
            EditorTopBar(
                title = if (accountId != null) "Edit Account" else "Create New Account",
                onDismiss = handleDismiss,
                actions = {
                    InfoIconButton(
                        topic = HelpTopic.ACCOUNT_TYPES_GUIDE,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                    if (accountId != null && accountId > 0L) {
                        Box {
                            IconButton(onClick = { showOverflowMenu = true }) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "More Options",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            TopBarOverflowMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false }
                            ) {
                                TopBarOverflowMenuItem(
                                    text = "Archive Account",
                                    icon = Icons.Default.Delete,
                                    isDestructive = true,
                                    onClick = {
                                        showOverflowMenu = false
                                        showArchiveConfirmDialog = true
                                    }
                                )
                            }
                            if (showArchiveConfirmDialog) {
                                ConfirmationDialog(
                                    title = "Archive Account",
                                    message = "Archiving hides this account from active pickers while preserving historical ledger balances. Continue?",
                                    confirmButtonText = "Archive",
                                    isDestructive = true,
                                    onConfirm = {
                                        showArchiveConfirmDialog = false
                                        viewModel.archiveAccount(accountId)
                                        onNavigateBack()
                                    },
                                    onDismiss = { showArchiveConfirmDialog = false }
                                )
                            }
                        }
                    }
                }
            )
        },
        snackbarHostState = snackbarHostState,
        isStandalone = true,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .imePadding()
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            // Account Name
            MoneyManagerTextField(
                value = name,
                onValueChange = { name = it; nameError = null },
                label = "Account Name",
                placeholder = "e.g. Main Salary Bank",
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

            // Account Type Selector Dropdown
            val isStandardTypeEditable = loadedNonStandardOption == null
            ExposedDropdownMenuBox(
                expanded = typeMenuExpanded && isStandardTypeEditable,
                onExpandedChange = { if (isStandardTypeEditable) typeMenuExpanded = it }
            ) {
                MoneyManagerTextField(
                    value = selectedTypeOption.label,
                    onValueChange = {},
                    readOnly = true,
                    label = "Account Category / Type",
                    trailingIcon = {
                        if (isStandardTypeEditable) {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeMenuExpanded)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(
                            type = ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                            enabled = isStandardTypeEditable
                        )
                )

                if (isStandardTypeEditable) {
                    ExposedDropdownMenu(
                        expanded = typeMenuExpanded,
                        onDismissRequest = { typeMenuExpanded = false }
                    ) {
                        STANDARD_ACCOUNT_TYPE_OPTIONS.forEach { opt ->
                            DropdownMenuItem(
                                text = { Text(opt.label, fontWeight = FontWeight.Medium) },
                                onClick = {
                                    selectedTypeOption = opt
                                    typeMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            // Opening Balance (available on both creation and edit)
            CurrencyAmountField(
                value = initialBalanceText,
                onValueChange = { initialBalanceText = it },
                label = if (accountId != null) "Opening Balance (${formatter.currencySymbol})" else "Initial Opening Balance (${formatter.currencySymbol})",
                placeholder = "0.00",
                currencySymbol = formatter.currencySymbol,
                extraTrailingContent = {
                    InfoIconButton(
                        topic = HelpTopic.OPENING_BALANCE,
                        compact = true
                    )
                },
                modifier = Modifier.fillMaxWidth()
            )

            // Credit Card Metadata Fields
            if (selectedTypeOption.subType == AccountSubType.CREDIT_CARD) {
                val currencyVisualTransformation = rememberCurrencyVisualTransformation()
                MoneyManagerTextField(
                    value = creditLimitText,
                    onValueChange = {
                        creditLimitText = if (NumericInputGrouping.isPendingDecimalComma(it)) {
                            it
                        } else {
                            NumericInputGrouping.sanitizeDecimalInput(it, maxDecimals = 2)
                        }
                    },
                    label = "Credit Card Limit (${formatter.currencySymbol})",
                    placeholder = "100,000.00",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    visualTransformation = currencyVisualTransformation,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                val cycleDayVal =
                    remember(billingCycleDayText) { billingCycleDayText.toIntOrNull() }
                val isCycleDayInvalid =
                    billingCycleDayText.isNotBlank() && (cycleDayVal == null || cycleDayVal !in 1..31)
                val dueDayVal = remember(paymentDueDayText) { paymentDueDayText.toIntOrNull() }
                val isDueDayInvalid =
                    paymentDueDayText.isNotBlank() && (dueDayVal == null || dueDayVal !in 1..31)

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Billing Cycle & Due Dates",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    InfoIconButton(
                        topic = HelpTopic.CREDIT_CARD_DATES,
                        compact = true
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MoneyManagerTextField(
                        value = billingCycleDayText,
                        onValueChange = { billingCycleDayText = it },
                        label = "Statement Date (Day 1-31)",
                        isError = isCycleDayInvalid,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )

                    MoneyManagerTextField(
                        value = paymentDueDayText,
                        onValueChange = { paymentDueDayText = it },
                        label = "Due Date (Day 1-31)",
                        isError = isDueDayInvalid,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Notes / Memo
            MoneyManagerTextField(
                value = notes,
                onValueChange = { notes = it },
                label = "Notes / Memo (Optional)",
                placeholder = "Optional notes or account #",
                modifier = Modifier.fillMaxWidth()
            )

            // Net Worth Inclusion Switch
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            "Include in Net Worth",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        InfoIconButton(
                            topic = HelpTopic.INCLUDE_IN_NET_WORTH,
                            compact = true
                        )
                    }
                    Text(
                        "Count this account in Net Worth totals",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = includeInNetWorth,
                    onCheckedChange = { includeInNetWorth = it }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            val isEditPrefillReady = !isEditMode || prefilledAccountId == accountId
            Button(
                enabled = !isSaving && isEditPrefillReady,
                onClick = {
                    if (isSaving || !isEditPrefillReady) return@Button
                    if (name.isBlank()) {
                        nameError = "Name cannot be blank"
                        return@Button
                    }
                    val parsedInitial =
                        if (initialBalanceText.isBlank()) 0.0 else FinancialMathUtils.parseDecimalInput(
                            initialBalanceText
                        )
                    if (parsedInitial == null || !parsedInitial.isFinite() || parsedInitial < 0.0) {
                        snackbarScope.launch { snackbarHostState.showSnackbar("Enter a valid non-negative opening balance") }
                        return@Button
                    }
                    val isCreditCard = selectedTypeOption.subType == AccountSubType.CREDIT_CARD
                    val parsedCreditLimit =
                        if (!isCreditCard || creditLimitText.isBlank()) 0.0 else FinancialMathUtils.parseDecimalInput(
                            creditLimitText
                        )
                    if (parsedCreditLimit == null || !parsedCreditLimit.isFinite() || parsedCreditLimit < 0.0) {
                        snackbarScope.launch { snackbarHostState.showSnackbar("Enter a valid non-negative credit limit") }
                        return@Button
                    }
                    val cycleDay =
                        if (!isCreditCard || billingCycleDayText.isBlank()) 15 else billingCycleDayText.toIntOrNull()
                    if (isCreditCard && (cycleDay == null || cycleDay !in 1..31)) {
                        snackbarScope.launch { snackbarHostState.showSnackbar("Statement date must be a day between 1 and 31") }
                        return@Button
                    }
                    val dueDay =
                        if (!isCreditCard || paymentDueDayText.isBlank()) 5 else paymentDueDayText.toIntOrNull()
                    if (isCreditCard && (dueDay == null || dueDay !in 1..31)) {
                        snackbarScope.launch { snackbarHostState.showSnackbar("Due date must be a day between 1 and 31") }
                        return@Button
                    }
                    val parsedStealth =
                        if (stealthPercentageText.isBlank()) 100.0 else FinancialMathUtils.parseDecimalInput(
                            stealthPercentageText
                        )
                    if (parsedStealth == null || !parsedStealth.isFinite() || parsedStealth !in 1.0..100.0) {
                        snackbarScope.launch { snackbarHostState.showSnackbar("Display percentage must be between 1 and 100") }
                        return@Button
                    }
                    val resolvedCycleDay = cycleDay ?: 15
                    val resolvedDueDay = dueDay ?: 5

                    if (isEditMode) {
                        viewModel.updateAccount(
                            accountId = accountId,
                            name = name,
                            type = selectedTypeOption.type,
                            subType = selectedTypeOption.subType,
                            initialBalance = parsedInitial,
                            creditLimit = parsedCreditLimit,
                            billingCycleDay = resolvedCycleDay,
                            paymentDueDay = resolvedDueDay,
                            notes = notes,
                            includeInNetWorth = includeInNetWorth,
                            displayPercentage = parsedStealth,
                            defaultEnvelopeId = loadedDefaultEnvelopeId,
                            onSuccess = onNavigateBack
                        )
                    } else {
                        viewModel.createAccount(
                            name = name,
                            type = selectedTypeOption.type,
                            subType = selectedTypeOption.subType,
                            initialBalance = parsedInitial,
                            creditLimit = parsedCreditLimit,
                            billingCycleDay = resolvedCycleDay,
                            paymentDueDay = resolvedDueDay,
                            notes = notes,
                            includeInNetWorth = includeInNetWorth,
                            displayPercentage = parsedStealth,
                            defaultEnvelopeId = null,
                            onSuccess = onNavigateBack
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text(
                    text = if (isEditMode) "Update Account" else "Create Account",
                    fontWeight = FontWeight.Bold
                )
            }

            if (accountId != null && accountId > 0L) {
                var showBottomArchiveConfirm by remember { mutableStateOf(false) }
                if (showBottomArchiveConfirm) {
                    ConfirmationDialog(
                        title = "Archive Account",
                        message = "Archiving hides this account from active pickers while preserving historical ledger balances. Continue?",
                        confirmButtonText = "Archive",
                        isDestructive = true,
                        onConfirm = {
                            showBottomArchiveConfirm = false
                            viewModel.archiveAccount(accountId)
                            onNavigateBack()
                        },
                        onDismiss = { showBottomArchiveConfirm = false }
                    )
                }
                OutlinedButton(
                    onClick = { showBottomArchiveConfirm = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = finColors.expense),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text("Archive Account", fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(40.dp))
        }
    }
}

