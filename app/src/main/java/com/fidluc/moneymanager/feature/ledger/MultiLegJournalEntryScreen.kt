package com.fidluc.moneymanager.feature.ledger

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.EditorTopBar
import com.fidluc.moneymanager.core.ui.components.MoneyManagerDatePickerDialog
import com.fidluc.moneymanager.core.ui.components.MoneyManagerModalBottomSheet
import com.fidluc.moneymanager.core.ui.components.rememberCurrencyVisualTransformation
import com.fidluc.moneymanager.core.ui.icons.CalendarMonth
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.NumericInputGrouping
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.feature.ledger.components.JournalEntryLabelFormatter
import com.fidluc.moneymanager.feature.ledger.components.TransactionPickerRow
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography
import kotlinx.collections.immutable.toImmutableList
import kotlin.math.abs

private fun AccountType.displayLabel(): String = when (this) {
    AccountType.ASSET -> "Asset"
    AccountType.LIABILITY -> "Liability"
    AccountType.INCOME -> "Income"
    AccountType.EXPENSE -> "Expense"
    AccountType.EQUITY -> "Equity"
}

private fun AccountType.groupHeaderLabel(): String = when (this) {
    AccountType.ASSET -> "Assets"
    AccountType.LIABILITY -> "Liabilities"
    AccountType.INCOME -> "Income Categories"
    AccountType.EXPENSE -> "Expense Categories"
    AccountType.EQUITY -> "Equity"
}

/**
 * Full-screen editor for manual balanced multi-leg double-entry journal entries
 * (e.g., Food Dr 100, GST Dr 18, Bank Cr 118).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MultiLegJournalEntryScreen(
    viewModel: MultiLegJournalEntryViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val usePlainLabels by viewModel.usePlainLabels.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    var showDatePicker by remember { mutableStateOf(false) }
    var activePickerRowId by remember { mutableStateOf<Long?>(null) }
    var showDiscardConfirmDialog by remember { mutableStateOf(false) }

    val handleDismissRequest: () -> Unit = {
        if (uiState.isDirty && !uiState.isEditBlocked) {
            showDiscardConfirmDialog = true
        } else {
            onNavigateBack()
        }
    }

    BackHandler(enabled = uiState.isDirty && !uiState.isEditBlocked) {
        showDiscardConfirmDialog = true
    }

    LaunchedEffect(Unit) {
        viewModel.userMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.saveSuccessEvent.collect {
            onNavigateBack()
        }
    }

    val accountMap = remember(uiState.accounts) {
        uiState.accounts.associateBy { it.id }
    }

    if (showDiscardConfirmDialog) {
        ConfirmationDialog(
            title = "Discard Journal Entry",
            message = "You have unsaved journal legs. Discard and go back?",
            confirmButtonText = "Discard",
            isDestructive = true,
            onConfirm = {
                showDiscardConfirmDialog = false
                onNavigateBack()
            },
            onDismiss = { showDiscardConfirmDialog = false }
        )
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = uiState.timestamp)
        MoneyManagerDatePickerDialog(
            state = datePickerState,
            onDismissRequest = { showDatePicker = false },
            onConfirm = { millis ->
                millis?.let(viewModel::updateTimestamp)
                showDatePicker = false
            }
        )
    }

    activePickerRowId?.let { rowId ->
        val selectedId = uiState.legs.firstOrNull { it.id == rowId }?.accountId
        val pickerAccounts = remember(uiState.accounts, uiState.lockedBankAccountId) {
            val lockedId = uiState.lockedBankAccountId
            if (lockedId == null) uiState.accounts
            else uiState.accounts.filterNot { it.id == lockedId }.toImmutableList()
        }
        AccountPickerSheet(
            accounts = pickerAccounts,
            selectedAccountId = selectedId,
            onDismiss = { activePickerRowId = null },
            onSelect = { account ->
                viewModel.updateLegAccount(rowId, account.id)
                activePickerRowId = null
            }
        )
    }

    AppScreenContainer(
        isStandalone = true,
        topBar = {
            EditorTopBar(
                title = if (uiState.editJournalId != null) "Edit Journal Entry" else "Journal Entry",
                onDismiss = handleDismissRequest,
                actions = {
                    JournalLabelModeToggle(
                        usePlainLabels = usePlainLabels,
                        onSelectPlain = viewModel::setUsePlainLabels,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                }
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 8.dp,
                shadowElevation = 8.dp,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "${
                                    JournalEntryLabelFormatter.totalPrefix(
                                        EntryType.DEBIT,
                                        usePlainLabels
                                    )
                                } ${formatter.format(uiState.totalDebits)}",
                                style = MaterialTheme.financialTypography.small,
                                color = finColors.walletBlue
                            )
                            Text(
                                text = "${
                                    JournalEntryLabelFormatter.totalPrefix(
                                        EntryType.CREDIT,
                                        usePlainLabels
                                    )
                                } ${formatter.format(uiState.totalCredits)}",
                                style = MaterialTheme.financialTypography.small,
                                color = finColors.income
                            )
                        }
                        val statusHint = uiState.validationHint
                        val isReady =
                            uiState.isBalanced && !uiState.hasInvalidRows && !uiState.isEditBlocked
                        val statusColor = when {
                            uiState.isEditBlocked -> finColors.expense
                            isReady -> finColors.income
                            statusHint != null -> MaterialTheme.colorScheme.onSurfaceVariant
                            else -> finColors.expense
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (statusHint == null || uiState.isEditBlocked) {
                                Icon(
                                    imageVector = if (isReady) Icons.Default.CheckCircle else Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = statusColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = when {
                                    uiState.isEditBlocked -> "Read-only"
                                    isReady -> "Balanced"
                                    statusHint != null -> statusHint
                                    else -> "Diff ${formatter.format(abs(uiState.difference))}"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = statusColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Button(
                        onClick = viewModel::save,
                        enabled = uiState.canSave,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                    ) {
                        Text(
                            text = when {
                                uiState.isSaving -> "Saving..."
                                uiState.editJournalId != null -> "Update Journal Entry"
                                else -> "Save Journal Entry"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        },
        snackbarHostState = snackbarHostState,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        if (uiState.isLoading) {
            Box(
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
            return@AppScreenContainer
        }

        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Spacer(modifier = Modifier.height(4.dp))

            if (uiState.isEditBlocked) {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = uiState.editBlockedReason
                                ?: "This journal entry cannot be modified here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            OutlinedTextField(
                value = uiState.description,
                onValueChange = viewModel::updateDescription,
                label = { Text("Description") },
                placeholder = { Text("e.g., Dinner with tax") },
                enabled = !uiState.isEditBlocked,
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Next
                ),
                modifier = Modifier.fillMaxWidth()
            )

            TransactionPickerRow(
                label = "Transaction Date",
                value = DateUtils.formatDate(uiState.timestamp, LocalDateFormat.current),
                icon = {
                    Icon(
                        imageVector = Icons.Outlined.CalendarMonth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                },
                onClick = { if (!uiState.isEditBlocked) showDatePicker = true }
            )

            Text(
                text = "Ledger Legs (${uiState.legs.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            val hasProtectedPrincipalLegs = uiState.legs.any { leg ->
                viewModel.isProtectedPrincipalAccount(leg.accountId?.let { accountMap[it] })
            }
            if (hasProtectedPrincipalLegs && !uiState.isEditBlocked) {
                Text(
                    text = "Loan, debt, and physical asset principal legs are locked here to keep balances synchronized. You can still edit description, date, and other legs.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            uiState.legs.forEachIndexed { index, leg ->
                val legAccount = leg.accountId?.let { accountMap[it] }
                val isProtectedLeg = viewModel.isProtectedPrincipalAccount(legAccount)
                val isLockedBankLeg = viewModel.isLockedBankLeg(leg.accountId)
                JournalLegRowCard(
                    index = index + 1,
                    leg = leg,
                    account = legAccount,
                    currencySymbol = formatter.currencySymbol,
                    usePlainLabels = usePlainLabels,
                    canEdit = !uiState.isEditBlocked && !isProtectedLeg && !isLockedBankLeg,
                    canRemove = !uiState.isEditBlocked && !isProtectedLeg && !isLockedBankLeg && uiState.legs.size > 2,
                    isLockedBankLeg = isLockedBankLeg,
                    isLastLeg = index == uiState.legs.lastIndex,
                    onPickAccount = { activePickerRowId = leg.id },
                    onEntryTypeChange = { viewModel.updateLegEntryType(leg.id, it) },
                    onAmountChange = { viewModel.updateLegAmount(leg.id, it) },
                    onNotesChange = { viewModel.updateLegNotes(leg.id, it) },
                    onRemove = { viewModel.removeLeg(leg.id) }
                )
            }

            if (!uiState.isEditBlocked) {
                OutlinedButton(
                    onClick = { viewModel.addLeg() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        "Add Leg (${
                            JournalEntryLabelFormatter.addLegLabel(
                                uiState.suggestedNextEntryType,
                                usePlainLabels
                            )
                        })"
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun JournalLabelModeToggle(
    usePlainLabels: Boolean,
    onSelectPlain: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val activeBg = MaterialTheme.colorScheme.primary
            val activeText = MaterialTheme.colorScheme.onPrimary
            val inactiveText = MaterialTheme.colorScheme.onSurfaceVariant

            Box(
                modifier = Modifier
                    .background(
                        color = if (usePlainLabels) activeBg else MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(50)
                    )
                    .clickable { onSelectPlain(true) }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "+/-",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (usePlainLabels) activeText else inactiveText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .background(
                        color = if (!usePlainLabels) activeBg else MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(50)
                    )
                    .clickable { onSelectPlain(false) }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Dr/Cr",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (!usePlainLabels) activeText else inactiveText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun JournalLegRowCard(
    index: Int,
    leg: JournalLegRowUi,
    account: AccountEntity?,
    currencySymbol: String,
    usePlainLabels: Boolean,
    canEdit: Boolean,
    canRemove: Boolean,
    isLockedBankLeg: Boolean,
    isLastLeg: Boolean,
    onPickAccount: () -> Unit,
    onEntryTypeChange: (EntryType) -> Unit,
    onAmountChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onRemove: () -> Unit
) {
    val finColors = MaterialTheme.financialColors

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isLockedBankLeg) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Bank leg locked",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = "Leg #$index",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = leg.entryType == EntryType.DEBIT,
                        enabled = canEdit,
                        onClick = { onEntryTypeChange(EntryType.DEBIT) },
                        label = {
                            Text(
                                text = JournalEntryLabelFormatter.chipLabel(
                                    accountType = account?.type,
                                    accountSubType = account?.subType,
                                    entryType = EntryType.DEBIT,
                                    usePlainLabels = usePlainLabels
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = finColors.walletBlue.copy(alpha = 0.16f),
                            selectedLabelColor = finColors.walletBlue
                        )
                    )
                    FilterChip(
                        selected = leg.entryType == EntryType.CREDIT,
                        enabled = canEdit,
                        onClick = { onEntryTypeChange(EntryType.CREDIT) },
                        label = {
                            Text(
                                text = JournalEntryLabelFormatter.chipLabel(
                                    accountType = account?.type,
                                    accountSubType = account?.subType,
                                    entryType = EntryType.CREDIT,
                                    usePlainLabels = usePlainLabels
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = finColors.income.copy(alpha = 0.16f),
                            selectedLabelColor = finColors.income
                        )
                    )
                    if (canRemove) {
                        IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Remove leg",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            OutlinedCard(
                onClick = onPickAccount,
                enabled = canEdit,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = account?.name ?: "Select Account",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (account != null) FontWeight.Medium else FontWeight.Normal,
                            color = if (account != null) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        if (account != null) {
                            Text(
                                text = account.type.displayLabel(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = leg.amountText,
                    onValueChange = { raw ->
                        onAmountChange(
                            NumericInputGrouping.sanitizeDecimalInput(
                                raw,
                                maxDecimals = 2
                            )
                        )
                    },
                    label = { Text("Amount") },
                    prefix = {
                        Text(
                            text = "$currencySymbol ",
                            fontWeight = FontWeight.SemiBold,
                            color = if (leg.entryType == EntryType.DEBIT) finColors.walletBlue else finColors.income
                        )
                    },
                    placeholder = { Text("0.00") },
                    enabled = canEdit,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next
                    ),
                    visualTransformation = rememberCurrencyVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = leg.notes,
                    onValueChange = onNotesChange,
                    label = { Text("Note (optional)") },
                    enabled = canEdit,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = if (isLastLeg) ImeAction.Done else ImeAction.Next
                    ),
                    singleLine = true,
                    modifier = Modifier.weight(1.2f)
                )
            }

            if (isLockedBankLeg) {
                Text(
                    text = "Account leg locked to preserve closing balance",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountPickerSheet(
    accounts: List<AccountEntity>,
    selectedAccountId: Long?,
    onDismiss: () -> Unit,
    onSelect: (AccountEntity) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }

    val groupedAccounts = remember(accounts, searchQuery) {
        val q = searchQuery.trim().lowercase()
        val filtered = if (q.isEmpty()) accounts
        else accounts.filter {
            it.name.lowercase().contains(q) ||
                    it.type.displayLabel().lowercase().contains(q)
        }
        val order = listOf(
            AccountType.ASSET,
            AccountType.EXPENSE,
            AccountType.INCOME,
            AccountType.LIABILITY,
            AccountType.EQUITY
        )
        order.mapNotNull { type ->
            val group = filtered.filter { it.type == type }
            if (group.isEmpty()) null else type to group
        }
    }

    MoneyManagerModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Select Account",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search accounts or categories") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                        }
                    }
                },
                shape = RoundedCornerShape(12.dp),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (groupedAccounts.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No accounts found",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                ) {
                    groupedAccounts.forEach { (type, groupItems) ->
                        item(key = "header_${type.name}") {
                            Text(
                                text = type.groupHeaderLabel(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp, bottom = 4.dp, start = 4.dp)
                            )
                        }
                        items(
                            items = groupItems,
                            key = { it.id },
                            contentType = { "account_option" }
                        ) { account ->
                            val isSelected = account.id == selectedAccountId
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                        } else {
                                            MaterialTheme.colorScheme.surface
                                        },
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable { onSelect(account) }
                                    .padding(vertical = 12.dp, horizontal = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = account.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = account.type.displayLabel(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )
                        }
                    }
                }
            }
        }
    }
}
