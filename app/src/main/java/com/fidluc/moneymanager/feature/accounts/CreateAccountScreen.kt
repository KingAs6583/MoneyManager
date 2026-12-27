package com.fidluc.moneymanager.feature.accounts

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.fidluc.moneymanager.core.ui.components.EditorTopBar
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.components.SearchableBottomSheetSelector
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenu
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenuItem
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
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
 * Full-screen creation and editing view for financial accounts with complete metadata support.
 * Supports pre-filling existing account details, Credit Card limit & billing dates, and account archiving.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateAccountScreen(
    modifier: Modifier = Modifier,
    accountId: Long? = null,
    viewModel: AccountCategoryHubViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToCreateAsset: (name: String, initialCost: Double?, notes: String, includeInNetWorth: Boolean) -> Unit = { _, _, _, _ -> },
    onNavigateToDebtLoan: (type: String, prefillName: String?) -> Unit = { _, _ -> }
) {
    val accountsState by viewModel.accountsUiState.collectAsStateWithLifecycle()
    val envelopesState by viewModel.envelopesUiState.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarScope = rememberCoroutineScope()
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    var nameError by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var initialBalanceText by remember { mutableStateOf("") }
    var creditLimitText by remember { mutableStateOf("") }
    var billingCycleDayText by remember { mutableStateOf("15") }
    var paymentDueDayText by remember { mutableStateOf("5") }
    var notes by remember { mutableStateOf("") }
    var selectedTypeOption by remember { mutableStateOf(STANDARD_ACCOUNT_TYPE_OPTIONS.first()) }
    var selectedEnvelopeId by remember { mutableStateOf<Long?>(null) }
    var includeInNetWorth by remember { mutableStateOf(true) }
    var stealthPercentageText by remember { mutableStateOf("100") }

    var typeMenuExpanded by remember { mutableStateOf(false) }
    var prefilledAccountId by remember { mutableStateOf<Long?>(null) }

    // Pre-fill existing account if editing (once per accountId so background updates don't overwrite edits)
    LaunchedEffect(accountId, accountsState.allFinancialNodes) {
        if (accountId != null && accountId > 0L && prefilledAccountId != accountId) {
            val entity = viewModel.getAccountById(accountId)
            val allNodes = accountsState.allFinancialNodes
            val found = allNodes.firstOrNull { it.accountId == accountId }
                ?: allNodes.flatMap { it.children }.firstOrNull { it.accountId == accountId }
            if (entity == null && found == null) return@LaunchedEffect
            if (entity != null) {
                selectedEnvelopeId = entity.defaultEnvelopeId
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
                }
                includeInNetWorth = entity.includeInNetWorth
                stealthPercentageText =
                    if (entity.displayPercentage < 100.0) entity.displayPercentage.toInt()
                        .toString() else "100"
            }
            val existingOpeningBal = viewModel.getOpeningBalanceAmount(accountId)
            if (existingOpeningBal != null && existingOpeningBal > 0.0) {
                initialBalanceText = if (existingOpeningBal % 1.0 == 0.0) {
                    existingOpeningBal.toLong().toString()
                } else {
                    String.format(java.util.Locale.US, "%.2f", existingOpeningBal)
                }
            }
            if (found != null) {
                name = found.name
                val optionMatch =
                    STANDARD_ACCOUNT_TYPE_OPTIONS.firstOrNull { it.subType == found.subType }
                if (optionMatch != null) {
                    selectedTypeOption = optionMatch
                }
                includeInNetWorth = found.includeInNetWorth
                stealthPercentageText =
                    if (found.displayPercentage < 100.0) found.displayPercentage.toInt()
                        .toString() else "100"
            }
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

    AppScreenContainer(
        topBar = {
            var showOverflowMenu by remember { mutableStateOf(false) }
            var showArchiveConfirmDialog by remember { mutableStateOf(false) }
            EditorTopBar(
                title = if (accountId != null) "Edit Account" else "Create New Account",
                onDismiss = onNavigateBack,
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
            ExposedDropdownMenuBox(
                expanded = typeMenuExpanded,
                onExpandedChange = { typeMenuExpanded = it }
            ) {
                MoneyManagerTextField(
                    value = selectedTypeOption.label,
                    onValueChange = {},
                    readOnly = true,
                    label = "Account Category / Type",
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeMenuExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(
                            type = ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                            enabled = true
                        )
                )
                val availableTypeOptions = remember {
                    STANDARD_ACCOUNT_TYPE_OPTIONS
                }

                ExposedDropdownMenu(
                    expanded = typeMenuExpanded,
                    onDismissRequest = { typeMenuExpanded = false }
                ) {
                    availableTypeOptions.forEach { opt ->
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

            // Contextual Banner: Physical Capital Asset setup (Creation only)
            if (accountId == null && selectedTypeOption.subType == AccountSubType.PHYSICAL_ASSET) {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = finColors.walletBlue.copy(alpha = 0.08f)
                    ),
                    border = BorderStroke(1.dp, finColors.walletBlue.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = finColors.walletBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Physical Assets (Vehicles, Real Estate, Bullion)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = finColors.walletBlue
                            )
                        }
                        Text(
                            text = "Physical assets track purchase costs, useful life, and automatic depreciation in your Net Worth & Investments hub. We recommend setting this up in the Asset Hub so it doesn't get left out.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = {
                                val cost = initialBalanceText.toDoubleOrNull()
                                onNavigateToCreateAsset(name, cost, notes, includeInNetWorth)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp)
                        ) {
                            Text(
                                text = "Open Asset Setup",
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Contextual Banner: Personal Lending & Debts Tracker setup (Creation only)
            if (accountId == null && selectedTypeOption.subType in listOf(
                    AccountSubType.RECEIVABLE,
                    AccountSubType.PAYABLE
                )
            ) {
                val isReceivable = selectedTypeOption.subType == AccountSubType.RECEIVABLE
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = (if (isReceivable) finColors.income else finColors.expense).copy(
                            alpha = 0.08f
                        )
                    ),
                    border = BorderStroke(
                        1.dp,
                        (if (isReceivable) finColors.income else finColors.expense).copy(alpha = 0.3f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = if (isReceivable) finColors.income else finColors.expense,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (isReceivable) "Money Given / Loan to Others" else "Money Borrowed / Debt",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isReceivable) finColors.income else finColors.expense
                            )
                        }
                        Text(
                            text = if (isReceivable) {
                                "Tracking loans given to friends or others in the Personal Lending & Debts hub automatically manages counterparty names, interest, due dates, and repayment transactions."
                            } else {
                                "Tracking borrowed money in the Personal Lending & Debts hub lets you manage repayment history, interest, counterparty balances, and due dates with balanced double-entry ledger integration."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = {
                                val type =
                                    if (isReceivable) "LENT_TO_OTHER" else "BORROWED_FROM_OTHER"
                                onNavigateToDebtLoan(type, name.ifBlank { null })
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isReceivable) finColors.income else finColors.expense
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp)
                        ) {
                            Text(
                                text = "Open Lending & Debts Setup",
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Opening Balance (available on both creation and edit)
            MoneyManagerTextField(
                value = initialBalanceText,
                onValueChange = { initialBalanceText = it },
                label = if (accountId != null) "Opening Balance (${formatter.currencySymbol})" else "Initial Opening Balance (${formatter.currencySymbol})",
                placeholder = "0.00",
                trailingIcon = {
                    InfoIconButton(
                        topic = HelpTopic.OPENING_BALANCE,
                        compact = true
                    )
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Credit Card Metadata Fields
            if (selectedTypeOption.subType == AccountSubType.CREDIT_CARD) {
                MoneyManagerTextField(
                    value = creditLimitText,
                    onValueChange = { creditLimitText = it },
                    label = "Credit Card Limit (${formatter.currencySymbol})",
                    placeholder = "100000.00",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                val cycleDayVal = billingCycleDayText.toIntOrNull()
                val isCycleDayInvalid =
                    billingCycleDayText.isNotBlank() && (cycleDayVal == null || cycleDayVal !in 1..31)
                val dueDayVal = paymentDueDayText.toIntOrNull()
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
                        "Count this account in Net Worth and asset totals",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = includeInNetWorth,
                    onCheckedChange = { includeInNetWorth = it }
                )
            }

            if (selectedTypeOption.type == AccountType.INCOME) {
                MoneyManagerTextField(
                    value = stealthPercentageText,
                    onValueChange = { stealthPercentageText = it },
                    label = "Stealth Display Percentage (%)",
                    placeholder = "100% (or 70% to hide)",
                    trailingIcon = {
                        InfoIconButton(
                            topic = HelpTopic.STEALTH_SCALING,
                            compact = true
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Default Budget Envelope (Optional for Expense Categories)
            if (selectedTypeOption.type == AccountType.EXPENSE && envelopesState.envelopes.isNotEmpty()) {
                val selectedEnv =
                    envelopesState.envelopes.find { it.envelopeId == selectedEnvelopeId }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Category Budget Link",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    InfoIconButton(
                        topic = HelpTopic.DEFAULT_BUDGET_ENVELOPE,
                        compact = true
                    )
                }
                SearchableBottomSheetSelector(
                    label = "Default Budget Envelope (Optional)",
                    items = envelopesState.envelopes,
                    selectedItem = selectedEnv,
                    onSelect = { selectedEnvelopeId = it.envelopeId },
                    itemLabel = { it.envelopeName },
                    itemKey = { it.envelopeId },
                    searchPlaceholder = "Search envelope...",
                    placeholder = "None (Unassigned)",
                    onClearSelection = { selectedEnvelopeId = null }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                enabled = !isSaving,
                onClick = {
                    if (isSaving) return@Button
                    if (name.isBlank()) {
                        nameError = "Name cannot be blank"
                        return@Button
                    }
                    if (selectedTypeOption.subType == AccountSubType.PHYSICAL_ASSET && accountId == null) {
                        val cost = initialBalanceText.toDoubleOrNull()
                        onNavigateToCreateAsset(name, cost, notes, includeInNetWorth)
                        return@Button
                    }
                    if (selectedTypeOption.subType in listOf(
                            AccountSubType.RECEIVABLE,
                            AccountSubType.PAYABLE
                        ) && accountId == null
                    ) {
                        val type =
                            if (selectedTypeOption.subType == AccountSubType.RECEIVABLE) "LENT_TO_OTHER" else "BORROWED_FROM_OTHER"
                        onNavigateToDebtLoan(type, name.ifBlank { null })
                        return@Button
                    }
                    val parsedInitial =
                        if (initialBalanceText.isBlank()) 0.0 else initialBalanceText.toDoubleOrNull()
                    if (parsedInitial == null || !parsedInitial.isFinite() || parsedInitial < 0.0) {
                        snackbarScope.launch { snackbarHostState.showSnackbar("Enter a valid non-negative opening balance") }
                        return@Button
                    }
                    val isCreditCard = selectedTypeOption.subType == AccountSubType.CREDIT_CARD
                    val parsedCreditLimit =
                        if (!isCreditCard || creditLimitText.isBlank()) 0.0 else creditLimitText.toDoubleOrNull()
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
                        if (stealthPercentageText.isBlank()) 100.0 else stealthPercentageText.toDoubleOrNull()
                    if (parsedStealth == null || !parsedStealth.isFinite() || parsedStealth !in 1.0..100.0) {
                        snackbarScope.launch { snackbarHostState.showSnackbar("Display percentage must be between 1 and 100") }
                        return@Button
                    }
                    val resolvedCycleDay = cycleDay ?: 15
                    val resolvedDueDay = dueDay ?: 5
                    val defaultEnv =
                        if (selectedTypeOption.type == AccountType.EXPENSE) selectedEnvelopeId else null

                    if (accountId != null && accountId > 0L) {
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
                            defaultEnvelopeId = defaultEnv,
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
                            defaultEnvelopeId = defaultEnv,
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
                    text = when {
                        accountId != null -> "Update Account"
                        selectedTypeOption.subType == AccountSubType.PHYSICAL_ASSET -> "Continue to Asset Setup"
                        selectedTypeOption.subType in listOf(
                            AccountSubType.RECEIVABLE,
                            AccountSubType.PAYABLE
                        ) -> "Continue to Lending & Debts Setup"

                        else -> "Create Account"
                    },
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

