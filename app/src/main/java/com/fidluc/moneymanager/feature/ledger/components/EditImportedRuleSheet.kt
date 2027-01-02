package com.fidluc.moneymanager.feature.ledger.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.ui.components.MoneyManagerModalBottomSheet
import com.fidluc.moneymanager.data.database.entity.AccountEntity

/**
 * Compact post-import feedback sheet allowing users to rename an imported transaction,
 * reassign its category or transfer account, and save/update a MerchantRuleEntity.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditImportedRuleSheet(
    initialTitle: String,
    initialCategoryId: Long?,
    initialRulePattern: String,
    isExpense: Boolean,
    isTransfer: Boolean = false,
    categories: List<AccountEntity>,
    transferAccounts: List<AccountEntity>,
    expenseCategories: List<AccountEntity> = categories,
    incomeCategories: List<AccountEntity> = categories,
    debitLegAccount: Pair<Long, String>? = null,
    creditLegAccount: Pair<Long, String>? = null,
    onDismiss: () -> Unit,
    onSave: (
        newTitle: String,
        newCategoryId: Long,
        saveRule: Boolean,
        rulePattern: String,
        replacedAccountId: Long?
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var titleInput by remember(initialTitle) { mutableStateOf(initialTitle) }
    var keepDebitLeg by remember(isTransfer, debitLegAccount, creditLegAccount, initialCategoryId) {
        mutableStateOf(
            if (isTransfer && creditLegAccount != null && initialCategoryId == creditLegAccount.first) {
                true
            } else {
                false
            }
        )
    }
    var useExpenseForCreditReplacement by remember(keepDebitLeg) { mutableStateOf(false) }
    val hasTransferPair = isTransfer && debitLegAccount != null && creditLegAccount != null
    val keptAccountId = if (hasTransferPair) {
        if (keepDebitLeg) debitLegAccount.first else creditLegAccount.first
    } else null
    val replacedAccountId = if (hasTransferPair) {
        if (keepDebitLeg) creditLegAccount.first else debitLegAccount.first
    } else initialCategoryId
    val applicableCategories = remember(
        hasTransferPair,
        keepDebitLeg,
        useExpenseForCreditReplacement,
        categories,
        expenseCategories,
        incomeCategories
    ) {
        when {
            !hasTransferPair -> categories
            keepDebitLeg && useExpenseForCreditReplacement -> expenseCategories
            keepDebitLeg -> incomeCategories
            else -> expenseCategories
        }
    }
    var selectedCategoryId by remember(initialCategoryId, replacedAccountId) {
        mutableStateOf(replacedAccountId ?: applicableCategories.firstOrNull()?.id)
    }
    var saveRule by remember { mutableStateOf(true) }
    var rulePattern by remember(initialRulePattern) { mutableStateOf(initialRulePattern) }
    var searchQuery by remember { mutableStateOf("") }
    var tabIndex by remember {
        mutableIntStateOf(
            if (isTransfer || (initialCategoryId != null && transferAccounts.any { it.id == initialCategoryId })) 1 else 0
        )
    }
    val selectedAccountName =
        remember(
            selectedCategoryId,
            expenseCategories,
            incomeCategories,
            categories,
            transferAccounts
        ) {
            val id = selectedCategoryId ?: return@remember null
            categories.firstOrNull { it.id == id }?.name
                ?: expenseCategories.firstOrNull { it.id == id }?.name
                ?: incomeCategories.firstOrNull { it.id == id }?.name
                ?: transferAccounts.firstOrNull { it.id == id }?.name
        }

    LaunchedEffect(tabIndex, applicableCategories) {
        if (tabIndex == 0 && applicableCategories.none { it.id == selectedCategoryId }) {
            selectedCategoryId = applicableCategories.firstOrNull()?.id
        }
    }

    val normalizedQuery = remember(searchQuery) { searchQuery.trim().lowercase() }
    val activeList =
        remember(tabIndex, applicableCategories, transferAccounts, normalizedQuery, keptAccountId) {
            val base = if (tabIndex == 0) {
                applicableCategories
            } else {
                if (keptAccountId != null) transferAccounts.filterNot { it.id == keptAccountId }
                else transferAccounts
            }
            if (normalizedQuery.isEmpty()) base
            else base.filter { it.name.lowercase().contains(normalizedQuery) }
        }

    MoneyManagerModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Edit & Save Import Rule",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            OutlinedTextField(
                value = titleInput,
                onValueChange = { titleInput = it },
                label = { Text("Transaction Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Save rule for future imports",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = saveRule,
                    onCheckedChange = { saveRule = it }
                )
            }

            if (saveRule) {
                OutlinedTextField(
                    value = rulePattern,
                    onValueChange = { rulePattern = it },
                    label = { Text("Match Keyword") },
                    placeholder = { Text("e.g. corner bakery") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (hasTransferPair) {
                Text(
                    text = "Keep fixed (statement bank leg):",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = keepDebitLeg,
                        onClick = {
                            keepDebitLeg = true
                            selectedCategoryId = creditLegAccount.first
                        },
                        label = {
                            Text(
                                text = "Dr: ${debitLegAccount.second}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                    FilterChip(
                        selected = !keepDebitLeg,
                        onClick = {
                            keepDebitLeg = false
                            selectedCategoryId = debitLegAccount.first
                        },
                        label = {
                            Text(
                                text = "Cr: ${creditLegAccount.second}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = tabIndex == 0,
                    onClick = {
                        tabIndex = 0
                        val targetCats = when {
                            !hasTransferPair -> categories
                            keepDebitLeg && useExpenseForCreditReplacement -> expenseCategories
                            keepDebitLeg -> incomeCategories
                            else -> expenseCategories
                        }
                        if (targetCats.none { it.id == selectedCategoryId }) {
                            selectedCategoryId = targetCats.firstOrNull()?.id
                        }
                    },
                    label = {
                        Text(
                            when {
                                isTransfer -> "Category"
                                isExpense -> "Expense Category"
                                else -> "Income Category"
                            }
                        )
                    }
                )
                FilterChip(
                    selected = tabIndex == 1,
                    onClick = { tabIndex = 1 },
                    label = { Text("Transfer / Loan") }
                )
            }

            if (hasTransferPair && tabIndex == 0 && keepDebitLeg) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !useExpenseForCreditReplacement,
                        onClick = {
                            useExpenseForCreditReplacement = false
                            if (incomeCategories.none { it.id == selectedCategoryId }) {
                                selectedCategoryId = incomeCategories.firstOrNull()?.id
                            }
                        },
                        label = { Text("Income") }
                    )
                    FilterChip(
                        selected = useExpenseForCreditReplacement,
                        onClick = {
                            useExpenseForCreditReplacement = true
                            if (expenseCategories.none { it.id == selectedCategoryId }) {
                                selectedCategoryId = expenseCategories.firstOrNull()?.id
                            }
                        },
                        label = { Text("Expense (Refund)") }
                    )
                }
            }

            selectedAccountName?.let { name ->
                Text(
                    text = "Selected: $name",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Search account or category") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
            ) {
                items(
                    items = activeList,
                    key = { it.id },
                    contentType = { "account_option" }
                ) { acc ->
                    val isSelected = acc.id == selectedCategoryId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedCategoryId = acc.id }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = acc.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Selected",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        val catId = selectedCategoryId ?: return@Button
                        onSave(
                            titleInput.trim().ifBlank { initialTitle },
                            catId,
                            saveRule,
                            rulePattern.trim(),
                            replacedAccountId
                        )
                    },
                    enabled = selectedCategoryId != null &&
                            selectedCategoryId != keptAccountId &&
                            (!saveRule || rulePattern.isNotBlank())
                ) {
                    Text("Save Changes")
                }
            }
        }
    }
}
