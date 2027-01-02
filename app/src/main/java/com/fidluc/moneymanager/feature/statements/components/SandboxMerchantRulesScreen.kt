package com.fidluc.moneymanager.feature.statements.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.MerchantRuleEntity
import kotlinx.coroutines.delay

/**
 * Full-screen Category-Grouped Saved Rules Manager for Statement Import.
 * Groups rules by target Category/Account with collapsible headers, debounced search,
 * per-row overflow actions (Edit / Delete), and an Extended FAB launching the full-screen editor.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SandboxMerchantRulesScreen(
    rules: List<MerchantRuleEntity>,
    expenseCategories: List<AccountEntity>,
    incomeCategories: List<AccountEntity>,
    transferAccounts: List<AccountEntity>,
    onClose: () -> Unit,
    onAddRuleClick: () -> Unit,
    onEditRuleClick: (MerchantRuleEntity) -> Unit,
    onReapplyAllRules: () -> Unit,
    onDeleteRule: (ruleId: Long) -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() }
) {
    BackHandler(onBack = onClose)

    var searchQuery by remember { mutableStateOf("") }
    var debouncedQuery by remember { mutableStateOf("") }
    var expandedGroupIds by remember { mutableStateOf<Set<Long>>(emptySet()) }

    LaunchedEffect(searchQuery) {
        if (searchQuery.isBlank()) {
            debouncedQuery = ""
        } else {
            delay(200)
            debouncedQuery = searchQuery
        }
    }

    val allAccountsById = remember(expenseCategories, incomeCategories, transferAccounts) {
        (expenseCategories + incomeCategories + transferAccounts).associateBy { it.id }
    }
    val groupedRules = remember(rules, debouncedQuery, allAccountsById) {
        groupAndFilterMerchantRules(
            rules = rules,
            searchQuery = debouncedQuery,
            allAccountsById = allAccountsById
        )
    }
    val isSearching = debouncedQuery.isNotBlank()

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
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddRuleClick,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Rule", fontWeight = FontWeight.SemiBold) }
            )
        },
        modifier = modifier
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "rule_search", contentType = "search_bar") {
                CompactStatementSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = "Search keyword or category..."
                )
            }

            if (groupedRules.isEmpty()) {
                item(key = "empty_rules", contentType = "empty_state") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (rules.isEmpty()) {
                                "No saved rules yet. Tap + Rule to create one or remember rules while classifying rows."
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
                groupedRules.forEach { group ->
                    val isExpanded = isSearching || group.categoryId in expandedGroupIds
                    item(
                        key = "grp_${group.categoryId}",
                        contentType = "rule_group_header"
                    ) {
                        MerchantRuleGroupHeader(
                            group = group,
                            isExpanded = isExpanded,
                            onToggle = {
                                if (!isSearching) {
                                    expandedGroupIds = if (group.categoryId in expandedGroupIds) {
                                        expandedGroupIds - group.categoryId
                                    } else {
                                        expandedGroupIds + group.categoryId
                                    }
                                }
                            }
                        )
                    }

                    if (isExpanded) {
                        items(
                            items = group.rules,
                            key = { "rule_${it.id}" },
                            contentType = { "merchant_rule" }
                        ) { rule ->
                            MerchantRuleItemRow(
                                rule = rule,
                                onEdit = { onEditRuleClick(rule) },
                                onDelete = { onDeleteRule(rule.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MerchantRuleGroupHeader(
    group: MerchantRuleGroup,
    isExpanded: Boolean,
    onToggle: () -> Unit
) {
    val countLabel = if (group.rules.size == 1) "1 rule" else "${group.rules.size} rules"
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = if (isExpanded) "Collapse" else "Expand",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .size(20.dp)
                    .rotate(if (isExpanded) 0f else -90f)
            )
            Text(
                text = group.targetLabel,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
            ) {
                Text(
                    text = countLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun MerchantRuleItemRow(
    rule: MerchantRuleEntity,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp)
            .clickable(onClick = onEdit)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "\"${rule.normalizedPattern}\"",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${if (rule.isExpense) "Debit" else "Credit"} · Matched ${rule.hitCount}x",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Rule actions",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Edit") },
                        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onEdit()
                        }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "Delete",
                                color = MaterialTheme.colorScheme.error
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        }
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.08f))
    }
}
