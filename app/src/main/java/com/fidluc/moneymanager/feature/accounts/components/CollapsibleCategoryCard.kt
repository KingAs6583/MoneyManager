package com.fidluc.moneymanager.feature.accounts.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.fidluc.moneymanager.core.ui.components.AccountAvatar
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.FinanceCard
import com.fidluc.moneymanager.core.ui.icons.ArrowDropDown
import com.fidluc.moneymanager.core.ui.icons.ArrowDropUp
import com.fidluc.moneymanager.core.ui.icons.ReceiptLong
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.repository.AccountTreeNode
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography

@Composable
fun CollapsibleCategoryCard(
    node: AccountTreeNode,
    onAddChild: () -> Unit,
    onNodeClick: (accountId: Long) -> Unit,
    modifier: Modifier = Modifier,
    searchQuery: String = "",
    expandAllSignal: Boolean? = null,
    onEditCategory: (accountId: Long) -> Unit = {},
    onArchiveCategory: (accountId: Long) -> Unit = {}
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    var isExpanded by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    var showArchiveConfirm by remember { mutableStateOf(false) }

    val hasMatchingChild = remember(searchQuery, node.children) {
        searchQuery.isNotBlank() && node.children.any {
            it.name.contains(
                searchQuery,
                ignoreCase = true
            )
        }
    }

    LaunchedEffect(searchQuery, hasMatchingChild, node.name) {
        if (searchQuery.isNotBlank()) {
            if (hasMatchingChild || (node.name.contains(
                    searchQuery,
                    ignoreCase = true
                ) && node.children.isNotEmpty())
            ) {
                isExpanded = true
            }
        } else {
            isExpanded = false
        }
    }

    LaunchedEffect(expandAllSignal) {
        if (expandAllSignal != null && node.children.isNotEmpty()) {
            isExpanded = expandAllSignal
        }
    }

    val isStealthActive = remember(formatter.isStealthModeEnabled, node.displayPercentage) {
        formatter.isStealthModeEnabled && node.displayPercentage < 100.0
    }
    val effectiveCategoryBalance =
        remember(isStealthActive, node.groupTotalBalance, node.displayPercentage) {
            if (isStealthActive) node.groupTotalBalance * (node.displayPercentage / 100.0) else node.groupTotalBalance
        }
    val stealthPrefix = if (isStealthActive) "~" else ""

    FinanceCard(contentPadding = 14.dp, modifier = modifier) {
        Column {
            // Parent Header Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNodeClick(node.accountId) },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    AccountAvatar(
                        name = node.name,
                        size = 36.dp,
                        customColor = if (node.type == AccountType.EXPENSE) finColors.expense else finColors.income
                    )

                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            text = node.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = if (formatter.wrapListItemText) 2 else 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (node.children.isNotEmpty()) "${node.children.size} Sub" else "Direct",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (isStealthActive) {
                                Text(
                                    text = "• Stealth ${node.displayPercentage.toInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = finColors.walletBlue,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = stealthPrefix + formatter.formatOverview(effectiveCategoryBalance),
                            style = MaterialTheme.financialTypography.medium,
                            maxLines = 1,
                            softWrap = false,
                            color = if (node.type == AccountType.EXPENSE) finColors.expense else finColors.income
                        )
                        if (node.children.isNotEmpty()) {
                            Text(
                                text = "Group Total",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (node.children.isNotEmpty()) {
                        IconButton(
                            onClick = { isExpanded = !isExpanded },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = if (isExpanded) Icons.Filled.ArrowDropUp else Icons.Filled.ArrowDropDown,
                                contentDescription = if (isExpanded) "Collapse subcategories" else "Expand subcategories",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        IconButton(
                            onClick = { onNodeClick(node.accountId) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "View Details",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Default.MoreVert,
                                contentDescription = "Category Options",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (menuExpanded) {
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Edit") },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.Edit,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onEditCategory(node.accountId)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Subcategory") },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.Add,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onAddChild()
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "Archive",
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        showArchiveConfirm = true
                                    }
                                )
                            }
                        }
                    }
                    if (showArchiveConfirm) {
                        ConfirmationDialog(
                            title = "Archive Category",
                            message = if (node.children.isNotEmpty()) {
                                "Archiving hides this category and its subcategories from active selection while keeping past ledger history intact. Continue?"
                            } else {
                                "Archiving hides this category from active selection while keeping past ledger history intact. Continue?"
                            },
                            confirmButtonText = "Archive",
                            isDestructive = true,
                            onConfirm = {
                                showArchiveConfirm = false
                                onArchiveCategory(node.accountId)
                            },
                            onDismiss = { showArchiveConfirm = false }
                        )
                    }
                }
            }

            // Animated Collapsible Children
            AnimatedVisibility(visible = isExpanded && node.children.isNotEmpty()) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    Spacer(modifier = Modifier.height(6.dp))

                    node.children.forEach { child ->
                        CategoryChildRow(
                            child = child,
                            onNodeClick = onNodeClick,
                            onEditCategory = onEditCategory,
                            onArchiveCategory = onArchiveCategory
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryChildRow(
    child: AccountTreeNode,
    onNodeClick: (Long) -> Unit,
    onEditCategory: (Long) -> Unit,
    onArchiveCategory: (Long) -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    var childMenuExpanded by remember { mutableStateOf(false) }
    var showChildArchiveConfirm by remember { mutableStateOf(false) }

    val isChildStealth = remember(formatter.isStealthModeEnabled, child.displayPercentage) {
        formatter.isStealthModeEnabled && child.displayPercentage < 100.0
    }
    val effectiveChildBalance =
        remember(isChildStealth, child.directBalance, child.displayPercentage) {
            if (isChildStealth) child.directBalance * (child.displayPercentage / 100.0) else child.directBalance
        }
    val childPrefix = if (isChildStealth) "~" else ""

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clickable { onNodeClick(child.accountId) }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                AccountAvatar(
                    name = child.name,
                    size = 24.dp,
                    customColor = if (child.type == AccountType.EXPENSE) finColors.expense else finColors.income
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = child.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = if (formatter.wrapListItemText) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = childPrefix + formatter.formatOverview(effectiveChildBalance),
                    style = MaterialTheme.financialTypography.small,
                    maxLines = 1,
                    softWrap = false,
                    color = if (child.type == AccountType.EXPENSE) finColors.expense else finColors.income
                )

                Box {
                    IconButton(
                        onClick = { childMenuExpanded = true },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            Icons.Default.MoreVert,
                            contentDescription = "Sub-category Options",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (childMenuExpanded) {
                        DropdownMenu(
                            expanded = childMenuExpanded,
                            onDismissRequest = { childMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Edit") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Edit,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    childMenuExpanded = false
                                    onEditCategory(child.accountId)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("View") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Outlined.ReceiptLong,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    childMenuExpanded = false
                                    onNodeClick(child.accountId)
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "Archive",
                                        color = MaterialTheme.colorScheme.error
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    childMenuExpanded = false
                                    showChildArchiveConfirm = true
                                }
                            )
                        }
                    }
                    if (showChildArchiveConfirm) {
                        ConfirmationDialog(
                            title = "Archive Category",
                            message = "Archiving hides this category from active selection while keeping past ledger history intact. Continue?",
                            confirmButtonText = "Archive",
                            isDestructive = true,
                            onConfirm = {
                                showChildArchiveConfirm = false
                                onArchiveCategory(child.accountId)
                            },
                            onDismiss = { showChildArchiveConfirm = false }
                        )
                    }
                }
            }
        }
    }
}
