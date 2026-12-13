package com.fidluc.moneymanager.feature.statements.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.fidluc.moneymanager.core.data.portability.ParsedStatementRow
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.StagedDuplicateStatus
import com.fidluc.moneymanager.ui.theme.financialColors

internal data class IndexedStatementRow(
    val index: Int,
    val row: ParsedStatementRow
)

internal data class SandboxMerchantGroup(
    val pattern: String,
    val isExpense: Boolean,
    val rows: List<IndexedStatementRow>,
    val totalAmount: Double,
    val categoryName: String,
    val categoryId: Long?,
    val dupCount: Int
)

@Composable
internal fun SandboxMerchantGroupCard(
    group: SandboxMerchantGroup,
    useRawDescriptions: Boolean = false,
    categories: List<AccountEntity>,
    assetAccounts: List<AccountEntity>,
    liabilityAccounts: List<AccountEntity>,
    onGroupCategorySelected: (Long?, String) -> Unit,
    onToggleRowIncluded: (Int) -> Unit,
    onOverrideRowCategory: (Int, Long?, String) -> Unit,
    onCreateCategoryClick: () -> Unit = {},
    onCreateAccountClick: (prefillName: String, onAssigned: (Long, String) -> Unit) -> Unit = { _, _ -> }
) {
    val finColors = MaterialTheme.financialColors
    val privacyFormatter = LocalFinancialPrivacyFormatter.current
    var expanded by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)) {
                Text(
                    text = "${group.pattern.uppercase()} (${group.rows.size} txns)",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (group.categoryId == null) finColors.gold.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.clickable { menuExpanded = true }
                        ) {
                            Text(
                                text = group.categoryName,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (group.categoryId == null) finColors.gold else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        SandboxCategoryDropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            categories = categories,
                            assetAccounts = assetAccounts,
                            liabilityAccounts = liabilityAccounts,
                            onSelect = { catId, catName ->
                                onGroupCategorySelected(catId, catName)
                                menuExpanded = false
                            },
                            onCreateCategoryClick = {
                                menuExpanded = false
                                onCreateCategoryClick()
                            },
                            onCreateAccountClick = {
                                menuExpanded = false
                                onCreateAccountClick(group.pattern) { accId, accName ->
                                    onGroupCategorySelected(accId, accName)
                                }
                            }
                        )
                    }
                    if (group.dupCount > 0) {
                        Text(
                            text = "${group.dupCount} dup",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = finColors.gold
                        )
                    }
                    Text(
                        text = if (expanded) "Hide" else "Expand",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Text(
                text = "${if (group.isExpense) "-" else "+"}${privacyFormatter.formatExact(group.totalAmount)}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                color = if (group.isExpense) finColors.rose else finColors.income,
                maxLines = 1,
                softWrap = false
            )
        }

        if (expanded) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
            group.rows.forEach { item ->
                StatementPreviewRowItem(
                    row = item.row,
                    useRawDescriptions = useRawDescriptions,
                    categories = categories,
                    assetAccounts = assetAccounts,
                    liabilityAccounts = liabilityAccounts,
                    onToggleIncluded = { onToggleRowIncluded(item.index) },
                    onCategorySelected = { catId, catName ->
                        onOverrideRowCategory(item.index, catId, catName)
                    },
                    onCreateCategoryClick = onCreateCategoryClick,
                    onCreateAccountClick = onCreateAccountClick
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
    }
}

@Composable
internal fun SandboxCategoryDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    categories: List<AccountEntity>,
    assetAccounts: List<AccountEntity>,
    liabilityAccounts: List<AccountEntity>,
    onSelect: (Long?, String) -> Unit,
    onCreateCategoryClick: () -> Unit = {},
    onCreateAccountClick: () -> Unit = {}
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismissRequest) {
        DropdownMenuItem(
            text = { Text("Uncategorized", fontWeight = FontWeight.SemiBold) },
            onClick = { onSelect(null, "Uncategorized") }
        )
        DropdownMenuItem(
            text = {
                Text(
                    "+ New Category",
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            },
            onClick = onCreateCategoryClick
        )
        DropdownMenuItem(
            text = {
                Text(
                    "+ New Account (Pre-filled)",
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            },
            onClick = onCreateAccountClick
        )
        if (categories.isNotEmpty()) {
            HorizontalDivider()
            categories.forEach { cat ->
                DropdownMenuItem(
                    text = { Text(cat.name) },
                    onClick = { onSelect(cat.id, cat.name) }
                )
            }
        }
        if (assetAccounts.isNotEmpty()) {
            HorizontalDivider()
            DropdownMenuItem(
                text = {
                    Text(
                        "ASSETS & TRANSFERS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                },
                onClick = {},
                enabled = false
            )
            assetAccounts.forEach { acc ->
                DropdownMenuItem(
                    text = { Text("Asset: ${acc.name}") },
                    onClick = { onSelect(acc.id, acc.name) }
                )
            }
        }
        if (liabilityAccounts.isNotEmpty()) {
            HorizontalDivider()
            DropdownMenuItem(
                text = {
                    Text(
                        "LIABILITIES & LOANS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                },
                onClick = {},
                enabled = false
            )
            liabilityAccounts.forEach { acc ->
                DropdownMenuItem(
                    text = { Text("Liability: ${acc.name}") },
                    onClick = { onSelect(acc.id, acc.name) }
                )
            }
        }
    }
}

@Composable
internal fun StatementPreviewRowItem(
    row: ParsedStatementRow,
    useRawDescriptions: Boolean = false,
    categories: List<AccountEntity>,
    assetAccounts: List<AccountEntity>,
    liabilityAccounts: List<AccountEntity>,
    onToggleIncluded: () -> Unit,
    onCategorySelected: (Long?, String) -> Unit,
    onCreateCategoryClick: () -> Unit = {},
    onCreateAccountClick: (prefillName: String, onAssigned: (Long, String) -> Unit) -> Unit = { _, _ -> }
) {
    val finColors = MaterialTheme.financialColors
    val privacyFormatter = LocalFinancialPrivacyFormatter.current
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = row.isIncluded,
            onCheckedChange = { onToggleIncluded() },
            modifier = Modifier.size(32.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        ) {
            Text(
                text = if (useRawDescriptions) row.rawDescription else row.description,
                style = MaterialTheme.typography.bodySmall,
                maxLines = if (useRawDescriptions) 2 else 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = row.formattedDate,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (row.suggestedCategoryName.isNotBlank()) {
                    Box {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (row.suggestedCategoryId == null) finColors.gold.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.clickable { menuExpanded = true }
                        ) {
                            Text(
                                text = row.suggestedCategoryName,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (row.suggestedCategoryId == null) finColors.gold else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        SandboxCategoryDropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            categories = categories,
                            assetAccounts = assetAccounts,
                            liabilityAccounts = liabilityAccounts,
                            onSelect = { catId, catName ->
                                onCategorySelected(catId, catName)
                                menuExpanded = false
                            },
                            onCreateCategoryClick = {
                                menuExpanded = false
                                onCreateCategoryClick()
                            },
                            onCreateAccountClick = {
                                menuExpanded = false
                                val cleaned = row.description.take(40)
                                onCreateAccountClick(cleaned) { accId, accName ->
                                    onCategorySelected(accId, accName)
                                }
                            }
                        )
                    }
                }
            }
        }

        if (row.duplicateStatus != StagedDuplicateStatus.NONE) {
            Text(
                text = if (row.duplicateStatus == StagedDuplicateStatus.EXACT_DUPLICATE) "EXACT DUP" else "POSSIBLE DUP",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = finColors.gold,
                maxLines = 1,
                softWrap = false
            )
        } else if (row.creditAmount > 0.0) {
            Text(
                text = "+${privacyFormatter.formatExact(row.creditAmount)}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                color = finColors.income,
                maxLines = 1,
                softWrap = false
            )
        } else {
            Text(
                text = "-${privacyFormatter.formatExact(row.debitAmount)}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                color = finColors.rose,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
