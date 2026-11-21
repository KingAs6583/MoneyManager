package com.fidluc.moneymanager.feature.investments.components

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.fidluc.moneymanager.core.ui.components.RootHubTopBar
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenu
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenuItem
import com.fidluc.moneymanager.core.ui.icons.ListAlt

/**
 * Modular TopAppBar for the Investments (Assets & Net Worth) screen.
 * Backed by standardized RootHubTopBar with inline search, keyboard auto-focus,
 * streak flame pill, back-handler safety, and 3-dot overflow menu for secondary actions.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InvestmentsTopBar(
    modifier: Modifier = Modifier,
    isSearchActive: Boolean,
    searchQuery: String,
    isPrivacyActive: Boolean,
    onNavigateToAchievements: () -> Unit = {},
    onSearchQueryChange: (String) -> Unit,
    onSearchActiveChange: (Boolean) -> Unit,
    onClearSearch: () -> Unit,
    onTogglePrivacy: () -> Unit,
    onNavigateToTradingPnL: () -> Unit,
    onNavigateToDebtLoan: () -> Unit = {},
    onNavigateToAddAsset: () -> Unit = {},
    onNavigateToAddSecurity: () -> Unit = {}
) {
    var showOverflowMenu by remember { mutableStateOf(false) }

    RootHubTopBar(
        title = "Assets & Net Worth",
        modifier = modifier,
        isSearchActive = isSearchActive,
        searchQuery = searchQuery,
        searchPlaceholder = "Search assets, securities, debts...",
        onSearchQueryChange = onSearchQueryChange,
        onSearchActiveChange = { active ->
            onSearchActiveChange(active)
            if (!active) onClearSearch()
        },
        showPrivacyToggle = true,
        actions = {
            IconButton(onClick = { onSearchActiveChange(true) }) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Search",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Box {
                IconButton(onClick = { showOverflowMenu = true }) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "More Options",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                TopBarOverflowMenu(
                    expanded = showOverflowMenu,
                    onDismissRequest = { showOverflowMenu = false }
                ) {
                    TopBarOverflowMenuItem(
                        text = "Trading History & P&L",
                        icon = Icons.AutoMirrored.Filled.ListAlt,
                        onClick = {
                            showOverflowMenu = false
                            onNavigateToTradingPnL()
                        }
                    )
                    TopBarOverflowMenuItem(
                        text = "Personal Lending & Debts",
                        icon = Icons.Default.ThumbUp,
                        onClick = {
                            showOverflowMenu = false
                            onNavigateToDebtLoan()
                        }
                    )
                    TopBarOverflowMenuItem(
                        text = "Add Capital Asset",
                        icon = Icons.Default.Add,
                        onClick = {
                            showOverflowMenu = false
                            onNavigateToAddAsset()
                        }
                    )
                    TopBarOverflowMenuItem(
                        text = "Add Security Position",
                        icon = Icons.Default.Add,
                        onClick = {
                            showOverflowMenu = false
                            onNavigateToAddSecurity()
                        }
                    )
                    TopBarOverflowMenuItem(
                        text = "Trophy Cabinet",
                        icon = Icons.Default.Star,
                        onClick = {
                            showOverflowMenu = false
                            onNavigateToAchievements()
                        }
                    )
                }
            }
        }
    )
}
