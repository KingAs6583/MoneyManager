package com.fidluc.moneymanager.feature.accounts.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.SectionHeader
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.feature.accounts.CategoriesTabUiState
import com.fidluc.moneymanager.feature.accounts.CategoryPeriodFilter
import com.fidluc.moneymanager.ui.theme.financialColors

@Composable
fun CategoriesTabContent(
    uiState: CategoriesTabUiState,
    onNavigateToCreateCategory: (parentId: Long?) -> Unit,
    onNavigateToCategoryDetail: (categoryId: Long) -> Unit,
    modifier: Modifier = Modifier,
    searchQuery: String = "",
    onPeriodFilterChange: (CategoryPeriodFilter) -> Unit = {},
    onNavigateToEditCategory: (categoryId: Long) -> Unit = {},
    onArchiveCategory: (categoryId: Long) -> Unit = {}
) {
    val finColors = MaterialTheme.financialColors
    var categoryFilterIndex by rememberSaveable { mutableIntStateOf(0) } // 0: Expenses, 1: Income, -1: All
    var expandAllSignal by remember { mutableStateOf<Boolean?>(null) }

    val effectiveFilterIndex = if (searchQuery.isNotBlank()) -1 else categoryFilterIndex
    val isSearching = searchQuery.isNotBlank()
    val trimmedSearchQuery = searchQuery.trim()
    val effectiveExpandAllSignal = if (isSearching) null else expandAllSignal
    val allNodesCombined = remember(uiState.expenseCategoryNodes, uiState.incomeCategoryNodes) {
        uiState.expenseCategoryNodes + uiState.incomeCategoryNodes
    }
    val activeNodes = when (effectiveFilterIndex) {
        0 -> uiState.expenseCategoryNodes
        1 -> uiState.incomeCategoryNodes
        else -> allNodesCombined
    }
    val hasAnySubcategories = remember(activeNodes) {
        activeNodes.any { it.children.isNotEmpty() }
    }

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
                    selected = effectiveFilterIndex == 0,
                    enabled = !isSearching,
                    onClick = {
                        categoryFilterIndex = if (categoryFilterIndex == 0) -1 else 0
                        expandAllSignal = null
                    },
                    label = {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "Expenses (${uiState.expenseCategoryNodes.size})",
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (effectiveFilterIndex == 0) FontWeight.Bold else FontWeight.Medium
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
                    selected = effectiveFilterIndex == 1,
                    enabled = !isSearching,
                    onClick = {
                        categoryFilterIndex = if (categoryFilterIndex == 1) -1 else 1
                        expandAllSignal = null
                    },
                    label = {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "Income (${uiState.incomeCategoryNodes.size})",
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (effectiveFilterIndex == 1) FontWeight.Bold else FontWeight.Medium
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

        // Section Header with inline Period Filter (This Month ⇄ All Time) & Expand/Collapse
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    SectionHeader(
                        title = when (effectiveFilterIndex) {
                            0 -> "Expense Categories"
                            1 -> "Income Categories"
                            else -> "All Categories"
                        },
                        badgeText = if (effectiveFilterIndex == -1) null else "${activeNodes.size}",
                        badgeColor = when (effectiveFilterIndex) {
                            0 -> finColors.expense
                            1 -> finColors.income
                            else -> MaterialTheme.colorScheme.primary
                        },
                        actionText = if (hasAnySubcategories && !isSearching) {
                            if (expandAllSignal == true) "Collapse" else "Expand"
                        } else null,
                        onActionClick = if (hasAnySubcategories && !isSearching) {
                            { expandAllSignal = !(expandAllSignal ?: false) }
                        } else null
                    )
                }

                Spacer(modifier = Modifier.padding(start = 6.dp))

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            val next =
                                if (uiState.periodFilter == CategoryPeriodFilter.THIS_MONTH) {
                                    CategoryPeriodFilter.ALL_TIME
                                } else {
                                    CategoryPeriodFilter.THIS_MONTH
                                }
                            onPeriodFilterChange(next)
                        }
                ) {
                    Text(
                        text = "${uiState.periodFilter.label} ⇄",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        if (activeNodes.isEmpty() && searchQuery.isNotBlank()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No categories matching \"$searchQuery\"",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp
                    )
                }
            }
        } else if (effectiveFilterIndex == -1) {
            if (uiState.expenseCategoryNodes.isNotEmpty()) {
                item(key = "section_exp_header") {
                    SectionHeader(
                        title = "Expenses",
                        badgeText = "${uiState.expenseCategoryNodes.size}",
                        badgeColor = finColors.expense
                    )
                }
                items(
                    items = uiState.expenseCategoryNodes,
                    key = { "exp_cat_${it.accountId}" },
                    contentType = { "category_node" }
                ) { node ->
                    CollapsibleCategoryCard(
                        node = node,
                        searchQuery = trimmedSearchQuery,
                        expandAllSignal = effectiveExpandAllSignal,
                        onAddChild = { onNavigateToCreateCategory(node.accountId) },
                        onNodeClick = { onNavigateToCategoryDetail(it) },
                        onEditCategory = { onNavigateToEditCategory(it) },
                        onArchiveCategory = { onArchiveCategory(it) }
                    )
                }
            }
            if (uiState.incomeCategoryNodes.isNotEmpty()) {
                item(key = "section_inc_header") {
                    SectionHeader(
                        title = "Income",
                        badgeText = "${uiState.incomeCategoryNodes.size}",
                        badgeColor = finColors.income
                    )
                }
                items(
                    items = uiState.incomeCategoryNodes,
                    key = { "inc_cat_${it.accountId}" },
                    contentType = { "category_node" }
                ) { node ->
                    CollapsibleCategoryCard(
                        node = node,
                        searchQuery = trimmedSearchQuery,
                        expandAllSignal = effectiveExpandAllSignal,
                        onAddChild = { onNavigateToCreateCategory(node.accountId) },
                        onNodeClick = { onNavigateToCategoryDetail(it) },
                        onEditCategory = { onNavigateToEditCategory(it) },
                        onArchiveCategory = { onArchiveCategory(it) }
                    )
                }
            }
        } else {
            val keyPrefix = if (categoryFilterIndex == 0) "exp_cat_" else "inc_cat_"
            items(
                items = activeNodes,
                key = { "$keyPrefix${it.accountId}" },
                contentType = { "category_node" }
            ) { node ->
                CollapsibleCategoryCard(
                    node = node,
                    searchQuery = trimmedSearchQuery,
                    expandAllSignal = effectiveExpandAllSignal,
                    onAddChild = { onNavigateToCreateCategory(node.accountId) },
                    onNodeClick = { onNavigateToCategoryDetail(it) },
                    onEditCategory = { onNavigateToEditCategory(it) },
                    onArchiveCategory = { onArchiveCategory(it) }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}
