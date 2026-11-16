package com.fidluc.moneymanager.feature.investments.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.fidluc.moneymanager.core.ui.components.RootHubTopBar
import com.fidluc.moneymanager.core.ui.icons.ListAlt

/**
 * Modular TopAppBar for the Investments (Assets & Net Worth) screen.
 * Backed by standardized RootHubTopBar with inline search, keyboard auto-focus,
 * back-handler safety, and universal privacy mode.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InvestmentsTopBar(
    modifier: Modifier = Modifier,
    isSearchActive: Boolean,
    searchQuery: String,
    isPrivacyActive: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onSearchActiveChange: (Boolean) -> Unit,
    onClearSearch: () -> Unit,
    onTogglePrivacy: () -> Unit,
    onNavigateToTradingPnL: () -> Unit
) {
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
            IconButton(onClick = onNavigateToTradingPnL) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ListAlt,
                    contentDescription = "Trading History & P&L",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    )
}
