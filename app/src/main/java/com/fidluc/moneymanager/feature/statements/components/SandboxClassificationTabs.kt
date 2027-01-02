package com.fidluc.moneymanager.feature.statements.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.SelectablePickerRow
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.displayName
import com.fidluc.moneymanager.feature.statements.SandboxClassificationTarget

internal data class CategoryTreeRow(
    val category: AccountEntity,
    val isChild: Boolean,
    val parentName: String? = null
)

internal fun LazyListScope.categoryPickerItems(
    target: SandboxClassificationTarget,
    quickCategories: List<AccountEntity>,
    categoryTreeRows: List<CategoryTreeRow>,
    normalizedQuery: String,
    onCreateCategoryClick: (isExpense: Boolean, onCreated: (Long, String) -> Unit) -> Unit,
    onSubmitSelection: (Long?, String, Long?, Boolean) -> Unit
) {
    if (quickCategories.isNotEmpty() && normalizedQuery.isEmpty()) {
        item(key = "quick_cats", contentType = "quick_cats") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                quickCategories.forEach { cat ->
                    AssistChip(
                        onClick = { onSubmitSelection(cat.id, cat.name, null, false) },
                        label = {
                            Text(
                                cat.name,
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                        }
                    )
                }
            }
        }
    }

    item(key = "cat_actions", contentType = "cat_actions") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = {
                    onCreateCategoryClick(target.isExpense) { id, name ->
                        onSubmitSelection(id, name, null, false)
                    }
                }
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (target.isExpense) "New Category" else "New Income",
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }
            TextButton(
                onClick = { onSubmitSelection(null, "Uncategorized", null, false) }
            ) {
                Text("Uncategorized", fontSize = 12.sp, maxLines = 1)
            }
        }
    }

    items(
        items = categoryTreeRows,
        key = { "cat_${it.category.id}" },
        contentType = { "category_row" }
    ) { treeRow ->
        val cat = treeRow.category
        val isSelected =
            cat.id == target.currentCategoryId && target.currentLinkedAssetId == null
        SelectablePickerRow(
            title = cat.name,
            subtitle = if (treeRow.parentName != null) {
                "Under ${treeRow.parentName}"
            } else {
                cat.subType.displayName()
            },
            isSelected = isSelected,
            isIndented = treeRow.isChild,
            emphasizeTitle = !treeRow.isChild,
            onClick = { onSubmitSelection(cat.id, cat.name, null, false) }
        )
    }
}

internal fun LazyListScope.transferPickerItems(
    target: SandboxClassificationTarget,
    editableKeyword: String,
    splitLoanPrincipal: Boolean,
    onToggleSplitLoanPrincipal: () -> Unit,
    bankAndCashAccounts: List<AccountEntity>,
    brokerAccounts: List<AccountEntity>,
    friendAccounts: List<AccountEntity>,
    loanAndCardAccounts: List<AccountEntity>,
    otherAssetAccounts: List<AccountEntity>,
    onCreateAccountClick: (prefillName: String, onCreated: (Long, String) -> Unit) -> Unit,
    onSubmitSelection: (Long?, String, Long?, Boolean) -> Unit
) {
    item(key = "transfer_create", contentType = "transfer_actions") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = {
                    onCreateAccountClick(editableKeyword.ifBlank { target.title }) { id, name ->
                        onSubmitSelection(id, "Transfer: $name", null, false)
                    }
                }
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    "New Demat / Friend / Loan",
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }
            if (loanAndCardAccounts.any { it.subType == AccountSubType.LOAN }) {
                FilterChip(
                    selected = splitLoanPrincipal,
                    onClick = onToggleSplitLoanPrincipal,
                    label = {
                        Text(
                            "Split EMI",
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }
                )
            }
        }
    }

    if (bankAndCashAccounts.isNotEmpty()) {
        item(key = "hdr_banks", contentType = "section_header") {
            TreeSectionHeader("CASH WALLET & BANK TRANSFERS")
        }
        items(
            items = bankAndCashAccounts,
            key = { "bk_${it.id}" },
            contentType = { "transfer_row" }
        ) { acc ->
            TransferRowItem(
                name = acc.name,
                subtitle = if (acc.subType == AccountSubType.CASH) {
                    "Cash Wallet (ATM / Cash Transfer)"
                } else {
                    acc.subType.displayName()
                },
                isSelected = acc.id == target.currentCategoryId,
                onClick = { onSubmitSelection(acc.id, "Transfer: ${acc.name}", null, false) }
            )
        }
    }
    if (brokerAccounts.isNotEmpty()) {
        item(key = "hdr_brokers", contentType = "section_header") {
            TreeSectionHeader("BROKERS & DEMAT")
        }
        items(
            items = brokerAccounts,
            key = { "b_${it.id}" },
            contentType = { "transfer_row" }
        ) { acc ->
            TransferRowItem(
                name = acc.name,
                subtitle = acc.subType.displayName(),
                isSelected = acc.id == target.currentCategoryId,
                onClick = { onSubmitSelection(acc.id, "Transfer: ${acc.name}", null, false) }
            )
        }
    }
    if (friendAccounts.isNotEmpty()) {
        item(key = "hdr_friends", contentType = "section_header") {
            TreeSectionHeader("FRIENDS & P2P (Dr / Cr)")
        }
        items(
            items = friendAccounts,
            key = { "f_${it.id}" },
            contentType = { "transfer_row" }
        ) { acc ->
            TransferRowItem(
                name = acc.name,
                subtitle = acc.subType.displayName(),
                isSelected = acc.id == target.currentCategoryId,
                onClick = { onSubmitSelection(acc.id, "P2P: ${acc.name}", null, false) }
            )
        }
    }
    if (loanAndCardAccounts.isNotEmpty()) {
        item(key = "hdr_loans", contentType = "section_header") {
            TreeSectionHeader("LOANS & CREDIT CARDS")
        }
        items(
            items = loanAndCardAccounts,
            key = { "l_${it.id}" },
            contentType = { "transfer_row" }
        ) { acc ->
            TransferRowItem(
                name = acc.name,
                subtitle = acc.subType.displayName(),
                isSelected = acc.id == target.currentCategoryId,
                onClick = {
                    onSubmitSelection(
                        acc.id,
                        "Transfer: ${acc.name}",
                        null,
                        acc.subType == AccountSubType.LOAN
                    )
                }
            )
        }
    }
    if (otherAssetAccounts.isNotEmpty()) {
        item(key = "hdr_assets", contentType = "section_header") {
            TreeSectionHeader("CAPITAL ASSETS")
        }
        items(
            items = otherAssetAccounts,
            key = { "oa_${it.id}" },
            contentType = { "transfer_row" }
        ) { acc ->
            TransferRowItem(
                name = acc.name,
                subtitle = acc.subType.displayName(),
                isSelected = acc.id == target.currentCategoryId,
                onClick = { onSubmitSelection(acc.id, "Transfer: ${acc.name}", null, false) }
            )
        }
    }
}

@Composable
private fun TreeSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
    )
}

@Composable
private fun TransferRowItem(
    name: String,
    subtitle: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    SelectablePickerRow(
        title = name,
        subtitle = subtitle,
        isSelected = isSelected,
        onClick = onClick
    )
}
