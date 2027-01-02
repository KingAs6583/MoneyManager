package com.fidluc.moneymanager.feature.statements.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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

/**
 * Full-screen Saved & Pre-Selected Keyword Rules Manager for Statement Import.
 * Replaces cramped modal bottom sheets with roomy rule building and a virtualized rule directory.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SandboxMerchantRulesScreen(
    rules: List<MerchantRuleEntity>,
    expenseCategories: List<AccountEntity>,
    incomeCategories: List<AccountEntity>,
    transferAccounts: List<AccountEntity>,
    onClose: () -> Unit,
    onSaveAndApplyRule: (pattern: String, targetId: Long, isExpense: Boolean, applyToBothDirections: Boolean) -> Unit,
    onReapplyAllRules: () -> Unit,
    onDeleteRule: (ruleId: Long) -> Unit,
    onCreateCategoryClick: (isExpense: Boolean, onCreated: (Long, String) -> Unit) -> Unit,
    onCreateAccountClick: (prefillName: String, onCreated: (Long, String) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() }
) {
    BackHandler(onBack = onClose)

    var keywordInput by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var isExpenseRule by remember { mutableStateOf(true) }
    var isTransferTarget by remember { mutableStateOf(false) }
    var selectedTarget by remember { mutableStateOf<AccountEntity?>(null) }
    var pendingCreatedAccountId by remember { mutableStateOf<Long?>(null) }

    androidx.compose.runtime.LaunchedEffect(pendingCreatedAccountId, transferAccounts) {
        val targetId = pendingCreatedAccountId ?: return@LaunchedEffect
        val realAccount = transferAccounts.firstOrNull { it.id == targetId }
        if (realAccount != null) {
            selectedTarget = realAccount
            pendingCreatedAccountId = null
        }
    }

    val allAccountsById = remember(expenseCategories, incomeCategories, transferAccounts) {
        (expenseCategories + incomeCategories + transferAccounts).associateBy { it.id }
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
    val filteredRules = remember(rules, searchQuery, allAccountsById) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) rules
        else rules.filter { rule ->
            val targetName = allAccountsById[rule.categoryId]?.name.orEmpty().lowercase()
            rule.normalizedPattern.lowercase().contains(q) || targetName.contains(q)
        }
    }

    AppScreenContainer(
        isStandalone = true,
        snackbarHostState = snackbarHostState,
        topBar = {
            DrilldownTopBar(
                title = "Saved Import Rules",
                onNavigateBack = onClose,
                actions = {
                    if (rules.isNotEmpty()) {
                        TextButton(onClick = onReapplyAllRules) {
                            Text("Re-apply All", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            )
        },
        modifier = modifier
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "rule_builder_card") {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Create Pre-Selected Keyword Rule",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Automatically route future statement descriptions (e.g. 'broker', 'grocery', 'rent') to any Category, Demat/Broker, Loan, or Friend.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedTextField(
                            value = keywordInput,
                            onValueChange = { keywordInput = it },
                            label = { Text("Description keyword or merchant") },
                            placeholder = { Text("e.g. broker, grocery, dining") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = isExpenseRule,
                                onClick = {
                                    isExpenseRule = true
                                    selectedTarget = null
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
                                    isExpenseRule = false
                                    selectedTarget = null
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

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = !isTransferTarget,
                                onClick = {
                                    isTransferTarget = false
                                    selectedTarget = null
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
                                    isTransferTarget = true
                                    selectedTarget = null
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

                        SearchableBottomSheetSelector(
                            label = if (isTransferTarget) "Target Bank / Cash / Demat / Loan" else "Target Category",
                            items = candidatePool,
                            selectedItem = selectedTarget,
                            onSelect = { selectedTarget = it },
                            itemLabel = { acc ->
                                val parent = acc.parentId?.let { allAccountsById[it]?.name }
                                if (parent != null) "$parent → ${acc.name}" else acc.name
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

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = {
                                    if (isTransferTarget) {
                                        onCreateAccountClick(keywordInput.trim()) { newId, _ ->
                                            val realAccount =
                                                transferAccounts.firstOrNull { it.id == newId }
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

                            Button(
                                onClick = {
                                    val target = selectedTarget ?: return@Button
                                    if (keywordInput.isNotBlank()) {
                                        onSaveAndApplyRule(
                                            keywordInput.trim(),
                                            target.id,
                                            isExpenseRule,
                                            isTransferTarget
                                        )
                                        keywordInput = ""
                                        selectedTarget = null
                                    }
                                },
                                enabled = keywordInput.isNotBlank() && selectedTarget != null
                            ) {
                                Text("Save & Apply", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            item(key = "rules_directory_header") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Active Rules (${filteredRules.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (rules.size > 4) {
                        CompactStatementSearchBar(
                            query = searchQuery,
                            onQueryChange = { searchQuery = it },
                            placeholder = "Search saved rules..."
                        )
                    }
                }
            }

            if (filteredRules.isEmpty()) {
                item(key = "empty_rules") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (rules.isEmpty()) {
                                "No saved rules yet. Add a keyword rule above or remember one while classifying transactions."
                            } else {
                                "No rules matched \"$searchQuery\"."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(
                    items = filteredRules,
                    key = { it.id },
                    contentType = { "merchant_rule" }
                ) { rule ->
                    val targetAcc = allAccountsById[rule.categoryId]
                    val targetLabel = when {
                        targetAcc == null -> "Archived Target (#${rule.categoryId})"
                        targetAcc.subType == AccountSubType.RECEIVABLE ||
                                targetAcc.subType == AccountSubType.PAYABLE -> "P2P: ${targetAcc.name}"

                        targetAcc.subType != AccountSubType.EXPENSE_CATEGORY &&
                                targetAcc.subType != AccountSubType.INCOME_CATEGORY -> "Transfer: ${targetAcc.name}"

                        targetAcc.parentId != null -> {
                            val parent = allAccountsById[targetAcc.parentId]?.name
                            if (parent != null) "$parent → ${targetAcc.name}" else targetAcc.name
                        }

                        else -> targetAcc.name
                    }
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "\"${rule.normalizedPattern}\"",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Maps to: $targetLabel",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${if (rule.isExpense) "Debit" else "Credit"} · Matched ${rule.hitCount}x",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onDeleteRule(rule.id) }) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Delete rule",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.08f))
                }
            }
        }
    }
}
