package com.fidluc.moneymanager.feature.ledger.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.RootHubTopBar
import com.fidluc.moneymanager.core.ui.components.StreakFlamePill
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenu
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenuItem
import com.fidluc.moneymanager.core.ui.icons.Bookmark
import com.fidluc.moneymanager.core.ui.icons.CalendarMonth
import com.fidluc.moneymanager.core.ui.icons.EventRepeat
import com.fidluc.moneymanager.core.ui.icons.FileUpload
import com.fidluc.moneymanager.core.ui.icons.FilterList
import com.fidluc.moneymanager.ui.theme.financialColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LedgerSearchTopBar(
    searchQuery: String,
    searchFocusRequester: FocusRequester,
    onSearchQueryChange: (String) -> Unit,
    onCloseSearch: () -> Unit
) {
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        navigationIcon = {
            IconButton(onClick = onCloseSearch) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Close Search"
                )
            }
        },
        title = {
            BasicTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                decorationBox = { innerTextField ->
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Search transactions...",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        innerTextField()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(searchFocusRequester)
            )
        },
        actions = {
            if (searchQuery.isNotBlank()) {
                IconButton(onClick = { onSearchQueryChange("") }) {
                    Icon(
                        imageVector = Icons.Default.Clear,
                        contentDescription = "Clear",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LedgerDefaultTopBar(
    streakDays: Int,
    isTodayLogged: Boolean,
    isSearchActive: Boolean,
    showOverflowMenu: Boolean,
    onToggleOverflowMenu: (Boolean) -> Unit,
    onSearchClick: () -> Unit,
    onSelectMultiple: () -> Unit,
    onOpenCalendar: () -> Unit,
    onToggleFilter: () -> Unit,
    onNavigateToTemplates: () -> Unit,
    onNavigateToImportStatement: () -> Unit,
    onNavigateToScheduledRules: () -> Unit,
    onNavigateToAchievements: () -> Unit,
    onOpenHelpSheet: () -> Unit
) {
    RootHubTopBar(
        title = "Transactions",
        streakPill = {
            StreakFlamePill(
                streakCount = streakDays,
                isTodayActive = isTodayLogged,
                onClick = onNavigateToAchievements
            )
        },
        showPrivacyToggle = true,
        actions = {
            IconButton(onClick = onSearchClick) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Search",
                    tint = if (isSearchActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box {
                IconButton(onClick = { onToggleOverflowMenu(true) }) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "More Options",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                TopBarOverflowMenu(
                    expanded = showOverflowMenu,
                    onDismissRequest = { onToggleOverflowMenu(false) }
                ) {
                    TopBarOverflowMenuItem(
                        text = "Select Multiple",
                        icon = Icons.Default.CheckCircle,
                        onClick = {
                            onToggleOverflowMenu(false)
                            onSelectMultiple()
                        }
                    )
                    TopBarOverflowMenuItem(
                        text = "Full-Screen Calendar",
                        icon = Icons.Outlined.CalendarMonth,
                        onClick = {
                            onToggleOverflowMenu(false)
                            onOpenCalendar()
                        }
                    )
                    TopBarOverflowMenuItem(
                        text = "Filter Transactions",
                        icon = Icons.Outlined.FilterList,
                        onClick = {
                            onToggleOverflowMenu(false)
                            onToggleFilter()
                        }
                    )
                    TopBarOverflowMenuItem(
                        text = "Transaction Templates",
                        icon = Icons.Default.Bookmark,
                        onClick = {
                            onToggleOverflowMenu(false)
                            onNavigateToTemplates()
                        }
                    )
                    TopBarOverflowMenuItem(
                        text = "Import Bank Statement",
                        icon = Icons.Filled.FileUpload,
                        onClick = {
                            onToggleOverflowMenu(false)
                            onNavigateToImportStatement()
                        }
                    )
                    TopBarOverflowMenuItem(
                        text = "Recurring Rules",
                        icon = Icons.Filled.EventRepeat,
                        onClick = {
                            onToggleOverflowMenu(false)
                            onNavigateToScheduledRules()
                        }
                    )
                    TopBarOverflowMenuItem(
                        text = "Trophy Cabinet",
                        icon = Icons.Default.Star,
                        onClick = {
                            onToggleOverflowMenu(false)
                            onNavigateToAchievements()
                        }
                    )
                    TopBarOverflowMenuItem(
                        text = "Help & Guide",
                        icon = Icons.Outlined.Info,
                        onClick = {
                            onToggleOverflowMenu(false)
                            onOpenHelpSheet()
                        }
                    )
                }
            }
        }
    )
}

@Composable
internal fun LedgerSpeedDialFab(
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onAddTransaction: (String) -> Unit,
    onNavigateToWealthActions: () -> Unit
) {
    val finColors = MaterialTheme.financialColors

    Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AnimatedVisibility(visible = expanded) {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = { onAddTransaction("EXPENSE") },
                    shape = RoundedCornerShape(24.dp),
                    color = finColors.expense,
                    shadowElevation = 4.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "- Expense",
                            fontWeight = FontWeight.Bold,
                            color = finColors.onExpense,
                            fontSize = 12.sp
                        )
                    }
                }

                Surface(
                    onClick = { onAddTransaction("INCOME") },
                    shape = RoundedCornerShape(24.dp),
                    color = finColors.income,
                    shadowElevation = 4.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "+ Income",
                            fontWeight = FontWeight.Bold,
                            color = finColors.onIncome,
                            fontSize = 12.sp
                        )
                    }
                }

                Surface(
                    onClick = { onAddTransaction("TRANSFER") },
                    shape = RoundedCornerShape(24.dp),
                    color = finColors.walletBlue,
                    shadowElevation = 4.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "Transfer",
                            fontWeight = FontWeight.Bold,
                            color = finColors.onWalletBlue,
                            fontSize = 12.sp
                        )
                    }
                }

                Surface(
                    onClick = onNavigateToWealthActions,
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.tertiary,
                    shadowElevation = 4.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "Loans & Assets",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onTertiary,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = onToggleExpanded,
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            shape = CircleShape
        ) {
            Icon(
                imageVector = if (expanded) Icons.Default.Close else Icons.Default.Add,
                contentDescription = if (expanded) "Close menu" else "Add Transaction"
            )
        }
    }
}
