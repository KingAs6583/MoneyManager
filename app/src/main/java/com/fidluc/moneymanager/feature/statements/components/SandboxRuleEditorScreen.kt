package com.fidluc.moneymanager.feature.statements.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.SearchableBottomSheetSelector
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.MerchantRuleEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import kotlinx.collections.immutable.ImmutableList

/**
 * Dedicated full-screen Add/Edit editor for a Statement Import keyword rule.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SandboxRuleEditorScreen(
    editingRule: MerchantRuleEntity?,
    expenseCategories: ImmutableList<AccountEntity>,
    incomeCategories: ImmutableList<AccountEntity>,
    transferAccounts: ImmutableList<AccountEntity>,
    onClose: () -> Unit,
    onCreateRule: (
        pattern: String,
        targetId: Long,
        isExpense: Boolean,
        applyToBothDirections: Boolean,
        reapplyToSandbox: Boolean
    ) -> Unit,
    onUpdateRule: (
        ruleId: Long,
        pattern: String,
        targetId: Long,
        isExpense: Boolean,
        reapplyToSandbox: Boolean
    ) -> Unit,
    onCreateCategoryClick: (isExpense: Boolean, onCreated: (Long, String) -> Unit) -> Unit,
    onCreateAccountClick: (prefillName: String, onCreated: (Long, String) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() }
) {
    BackHandler(onBack = onClose)

    val allAccountsById = remember(expenseCategories, incomeCategories, transferAccounts) {
        (expenseCategories + incomeCategories + transferAccounts).associateBy { it.id }
    }
    val initialAccount = remember(editingRule, allAccountsById) {
        editingRule?.let { allAccountsById[it.categoryId] }
    }
    val initialIsTransfer = remember(initialAccount) {
        initialAccount != null &&
                initialAccount.subType != AccountSubType.EXPENSE_CATEGORY &&
                initialAccount.subType != AccountSubType.INCOME_CATEGORY
    }

    var keywordInput by remember(editingRule) {
        mutableStateOf(editingRule?.normalizedPattern.orEmpty())
    }
    var isExpenseRule by remember(editingRule) {
        mutableStateOf(editingRule?.isExpense ?: true)
    }
    var isTransferTarget by remember(editingRule, initialIsTransfer) {
        mutableStateOf(initialIsTransfer)
    }
    var selectedTarget by remember(editingRule, initialAccount) {
        mutableStateOf(initialAccount)
    }
    var reapplyToSandbox by remember(editingRule) { mutableStateOf(true) }
    var pendingCreatedAccountId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(pendingCreatedAccountId, transferAccounts) {
        val targetId = pendingCreatedAccountId ?: return@LaunchedEffect
        val realAccount = transferAccounts.firstOrNull { it.id == targetId }
        if (realAccount != null) {
            selectedTarget = realAccount
            pendingCreatedAccountId = null
        }
    }

    val candidatePool = remember(
        isTransferTarget,
        isExpenseRule,
        expenseCategories,
        incomeCategories,
        transferAccounts
    ) {
        when {
            isTransferTarget -> transferAccounts
            isExpenseRule -> expenseCategories
            else -> incomeCategories
        }
    }

    val isEditing = editingRule != null

    AppScreenContainer(
        isStandalone = true,
        snackbarHostState = snackbarHostState,
        topBar = {
            DrilldownTopBar(
                title = if (isEditing) "Edit Rule" else "New Rule",
                onNavigateBack = onClose
            )
        },
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (isEditing) {
                    "Update this rule in-place. Existing hit history is preserved."
                } else {
                    "Automatically route future statement descriptions (e.g. 'broker', 'grocery', 'rent') to a Category, Bank, Loan, or Friend."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = keywordInput,
                onValueChange = { keywordInput = it },
                label = { Text("Description keyword or merchant") },
                placeholder = { Text("e.g. swiggy, broker, rent") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "DIRECTION",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = isExpenseRule,
                        onClick = {
                            if (!isExpenseRule) {
                                isExpenseRule = true
                                if (!isTransferTarget) selectedTarget = null
                            }
                        },
                        label = {
                            Text(
                                text = "Debit / Outflow",
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = !isExpenseRule,
                        onClick = {
                            if (isExpenseRule) {
                                isExpenseRule = false
                                if (!isTransferTarget) selectedTarget = null
                            }
                        },
                        label = {
                            Text(
                                text = "Credit / Inflow",
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "TARGET TYPE",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !isTransferTarget,
                        onClick = {
                            if (isTransferTarget) {
                                isTransferTarget = false
                                selectedTarget = null
                            }
                        },
                        label = {
                            Text(
                                text = "Category",
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = isTransferTarget,
                        onClick = {
                            if (!isTransferTarget) {
                                isTransferTarget = true
                                selectedTarget = null
                            }
                        },
                        label = {
                            Text(
                                text = "Transfer (Bank / Cash / Demat)",
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            SearchableBottomSheetSelector(
                label = if (isTransferTarget) "Target Bank / Cash / Demat / Loan" else "Target Category",
                items = candidatePool,
                selectedItem = selectedTarget,
                onSelect = { selectedTarget = it },
                itemLabel = { acc ->
                    val parent = acc.parentId?.let { allAccountsById[it]?.name }
                    if (parent != null) "$parent -> ${acc.name}" else acc.name
                },
                itemSecondaryLabel = { acc ->
                    when (acc.subType) {
                        AccountSubType.CASH -> "Cash Wallet"
                        AccountSubType.BANK -> "Bank Account"
                        AccountSubType.BROKERAGE -> "Brokerage / Demat"
                        AccountSubType.RECEIVABLE, AccountSubType.PAYABLE -> "Friend P2P (Dr/Cr)"
                        AccountSubType.LOAN -> "Loan"
                        else -> acc.subType.name.replace("_", " ")
                    }
                },
                itemKey = { it.id },
                searchPlaceholder = "Search target...",
                placeholder = "Select destination..."
            )

            TextButton(
                onClick = {
                    if (isTransferTarget) {
                        onCreateAccountClick(keywordInput.trim()) { newId, _ ->
                            val realAccount = transferAccounts.firstOrNull { it.id == newId }
                            if (realAccount != null) {
                                selectedTarget = realAccount
                                pendingCreatedAccountId = null
                            } else {
                                pendingCreatedAccountId = newId
                            }
                        }
                    } else {
                        onCreateCategoryClick(isExpenseRule) { newId, newName ->
                            selectedTarget = AccountEntity(
                                id = newId,
                                name = newName,
                                type = if (isExpenseRule) AccountType.EXPENSE else AccountType.INCOME,
                                subType = if (isExpenseRule) AccountSubType.EXPENSE_CATEGORY else AccountSubType.INCOME_CATEGORY
                            )
                        }
                    }
                }
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (isTransferTarget) "New Demat / Friend" else "New Category")
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    ) {
                        Text(
                            text = "Re-apply to pending sandbox rows",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Immediately re-runs auto-matching across rows waiting in Sandbox.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = reapplyToSandbox,
                        onCheckedChange = { reapplyToSandbox = it }
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f, fill = false))

            Button(
                onClick = {
                    val target = selectedTarget ?: return@Button
                    val clean = keywordInput.trim()
                    if (clean.isEmpty()) return@Button
                    if (editingRule != null) {
                        onUpdateRule(
                            editingRule.id,
                            clean,
                            target.id,
                            isExpenseRule,
                            reapplyToSandbox
                        )
                    } else {
                        onCreateRule(
                            clean,
                            target.id,
                            isExpenseRule,
                            isTransferTarget,
                            reapplyToSandbox
                        )
                    }
                },
                enabled = keywordInput.isNotBlank() && selectedTarget != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text(
                    text = if (isEditing) "Update Rule" else "Save Rule",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
