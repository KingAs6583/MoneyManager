package com.fidluc.moneymanager.feature.ledger.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.ui.components.MoneyManagerModalBottomSheet
import com.fidluc.moneymanager.core.ui.components.OptionSelectionSheet
import com.fidluc.moneymanager.core.ui.components.SelectionOption
import com.fidluc.moneymanager.core.ui.components.StandardTransactionCard
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.isInternalSecurityAccount
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.database.model.isSuspenseUncategorizedAccount

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerSelectionTopBar(
    selectedCount: Int,
    uniformSelectionType: AccountType?,
    onClearSelection: () -> Unit,
    onSelectAll: () -> Unit,
    onOpenBulkCategory: () -> Unit,
    onOpenBulkVoid: () -> Unit,
    onOpenBulkDelete: () -> Unit
) {
    TopAppBar(
        title = {
            Text(
                text = "$selectedCount selected",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        navigationIcon = {
            IconButton(onClick = onClearSelection) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Exit selection"
                )
            }
        },
        actions = {
            IconButton(onClick = onSelectAll) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Select All"
                )
            }
            if (uniformSelectionType != null) {
                IconButton(onClick = onOpenBulkCategory) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Change Category"
                    )
                }
            }
            IconButton(
                onClick = onOpenBulkVoid,
                enabled = selectedCount > 0
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Void Selected"
                )
            }
            IconButton(
                onClick = onOpenBulkDelete,
                enabled = selectedCount > 0
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete Selected",
                    tint = if (selectedCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        )
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerBulkVoidSheet(
    selectedCount: Int,
    onConfirmVoid: () -> Unit,
    onDismiss: () -> Unit
) {
    MoneyManagerModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Void $selectedCount Transaction(s)?",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Balanced reversal entries will be posted for audit retention. Trade/asset-linked or already-voided entries will be skipped.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) { Text("Cancel") }
                Button(
                    onClick = onConfirmVoid,
                    modifier = Modifier.weight(1f)
                ) { Text("Void All") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerBulkDeleteSheet(
    selectedCount: Int,
    onConfirmDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    MoneyManagerModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Delete $selectedCount Transaction(s)?",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.error
            )
            Text(
                text = "This permanently removes the selected entries and their ledger legs. Entries linked to trades or depreciation schedules will be skipped.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) { Text("Cancel") }
                Button(
                    onClick = onConfirmDelete,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.weight(1f)
                ) { Text("Delete Permanently") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerBulkCategorySheet(
    selectedCount: Int,
    uniformSelectionType: AccountType,
    accountMap: Map<Long, AccountEntity>,
    onCategorySelected: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val categoryOptions = remember(accountMap, uniformSelectionType) {
        accountMap.values
            .filter {
                it.type == uniformSelectionType &&
                        it.isActive &&
                        !it.isSuspenseUncategorizedAccount()
            }
            .sortedBy { it.name }
            .map { cat ->
                SelectionOption<Long?>(
                    value = cat.id,
                    title = cat.name,
                    subtitle = cat.type.name
                )
            }
    }
    OptionSelectionSheet(
        title = "Change Category ($selectedCount)",
        subtitle = "Select new ${uniformSelectionType.name.lowercase()} category",
        options = categoryOptions,
        selectedOption = null,
        onOptionSelected = { catId ->
            if (catId != null) {
                onCategorySelected(catId)
            }
            onDismiss()
        },
        onDismissRequest = onDismiss
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerAccountFilterSheet(
    accountMap: Map<Long, AccountEntity>,
    selectedAccountId: Long?,
    onAccountSelected: (Long?) -> Unit,
    onDismiss: () -> Unit
) {
    val options = remember(accountMap) {
        listOf(
            SelectionOption<Long?>(
                value = null,
                title = "All Accounts",
                subtitle = "Show transactions across all accounts"
            )
        ) + accountMap.values
            .filter {
                (it.type == AccountType.ASSET || it.type == AccountType.LIABILITY) &&
                        !it.isInternalSecurityAccount()
            }
            .map { acc ->
                SelectionOption<Long?>(
                    value = acc.id,
                    title = acc.name,
                    subtitle = acc.type.name
                )
            }
    }
    OptionSelectionSheet(
        title = "Filter by Account",
        subtitle = "Select an account to view its ledger",
        options = options,
        selectedOption = selectedAccountId,
        onOptionSelected = { accId ->
            onAccountSelected(accId)
            onDismiss()
        },
        onDismissRequest = onDismiss
    )
}

@Composable
fun LedgerTransactionCard(
    modifier: Modifier = Modifier,
    transaction: JournalWithLegs,
    accountMap: Map<Long, AccountEntity> = emptyMap(),
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onCardClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onDetailClick: () -> Unit = {},
    onVoid: () -> Unit,
    onDelete: () -> Unit
) {
    StandardTransactionCard(
        modifier = modifier,
        transaction = transaction,
        accountMap = accountMap,
        showDate = false,
        isSelectionMode = isSelectionMode,
        isSelected = isSelected,
        onCardClick = onCardClick,
        onLongClick = onLongClick,
        onDetailClick = onDetailClick,
        onVoid = onVoid,
        onDelete = onDelete
    )
}
