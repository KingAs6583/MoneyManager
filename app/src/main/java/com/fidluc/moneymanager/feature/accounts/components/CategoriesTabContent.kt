package com.fidluc.moneymanager.feature.accounts.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.AccountAvatar
import com.fidluc.moneymanager.core.ui.components.FinanceCard
import com.fidluc.moneymanager.core.ui.components.SectionHeader
import com.fidluc.moneymanager.core.ui.icons.ArrowDropDown
import com.fidluc.moneymanager.core.ui.icons.ArrowDropUp
import com.fidluc.moneymanager.core.ui.icons.ReceiptLong
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.repository.AccountTreeNode
import com.fidluc.moneymanager.feature.accounts.CategoriesTabUiState
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography

@Composable
fun CategoriesTabContent(
    uiState: CategoriesTabUiState,
    onNavigateToCreateCategory: (parentId: Long?) -> Unit,
    onNavigateToCategoryDetail: (categoryId: Long) -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToEditCategory: (categoryId: Long) -> Unit = {}
) {
    val finColors = MaterialTheme.financialColors
    var categoryFilterIndex by remember { mutableIntStateOf(0) } // 0: Expenses, 1: Income

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = screenListContentPadding(hasFab = true),
        modifier = modifier.fillMaxSize()
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = categoryFilterIndex == 0,
                    onClick = { categoryFilterIndex = 0 },
                    label = {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "Expenses (${uiState.expenseCategoryNodes.size})",
                                fontSize = 12.sp,
                                fontWeight = if (categoryFilterIndex == 0) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = finColors.expense.copy(alpha = 0.15f),
                        selectedLabelColor = finColors.expense
                    ),
                    modifier = Modifier.weight(1f)
                )

                FilterChip(
                    selected = categoryFilterIndex == 1,
                    onClick = { categoryFilterIndex = 1 },
                    label = {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "Income (${uiState.incomeCategoryNodes.size})",
                                fontSize = 12.sp,
                                fontWeight = if (categoryFilterIndex == 1) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (categoryFilterIndex == 0) {
            item {
                SectionHeader(
                    title = "Expense Categories",
                    badgeText = "${uiState.expenseCategoryNodes.size}",
                    badgeColor = finColors.expense,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            items(
                items = uiState.expenseCategoryNodes,
                key = { "exp_cat_${it.accountId}" },
                contentType = { "category_node" }
            ) { node ->
                CollapsibleCategoryCard(
                    node = node,
                    onAddChild = { onNavigateToCreateCategory(node.accountId) },
                    onNodeClick = { onNavigateToCategoryDetail(it) },
                    onEditCategory = { onNavigateToEditCategory(it) }
                )
            }
        }

        if (categoryFilterIndex == 1) {
            item {
                Spacer(modifier = Modifier.height(4.dp))
                SectionHeader(
                    title = "Income Categories",
                    badgeText = "${uiState.incomeCategoryNodes.size}",
                    badgeColor = finColors.income,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            items(
                items = uiState.incomeCategoryNodes,
                key = { "inc_cat_${it.accountId}" },
                contentType = { "category_node" }
            ) { node ->
                CollapsibleCategoryCard(
                    node = node,
                    onAddChild = { onNavigateToCreateCategory(node.accountId) },
                    onNodeClick = { onNavigateToCategoryDetail(it) },
                    onEditCategory = { onNavigateToEditCategory(it) }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
fun CollapsibleCategoryCard(
    node: AccountTreeNode,
    onAddChild: () -> Unit,
    onNodeClick: (accountId: Long) -> Unit,
    onEditCategory: (accountId: Long) -> Unit = {}
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    var isExpanded by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }

    FinanceCard(contentPadding = 14.dp) {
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
                    size = 36.dp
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
                        if (node.displayPercentage < 100.0 && formatter.isStealthModeEnabled) {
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
                val isStealthActive =
                    formatter.isStealthModeEnabled && node.displayPercentage < 100.0
                val effectiveCategoryBalance = if (isStealthActive) {
                    node.groupTotalBalance * (node.displayPercentage / 100.0)
                } else {
                    node.groupTotalBalance
                }
                val stealthPrefix = if (isStealthActive) "~" else ""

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
                                text = { Text("+ Sub") },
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
                        }
                    }
                }
            }
        }

        // Animated Collapsible Children
        AnimatedVisibility(visible = isExpanded && node.children.isNotEmpty()) {
            Column(modifier = Modifier.padding(top = 10.dp)) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                Spacer(modifier = Modifier.height(6.dp))

                node.children.forEach { child ->
                    var childMenuExpanded by remember { mutableStateOf(false) }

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
                                    size = 24.dp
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
                                    text = formatter.formatOverview(child.directBalance),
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
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Action: Add Sub-Category Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onAddChild,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.height(30.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    tint = finColors.income,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Add Sub-category",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = finColors.income
                )
            }
        }
    }
}
