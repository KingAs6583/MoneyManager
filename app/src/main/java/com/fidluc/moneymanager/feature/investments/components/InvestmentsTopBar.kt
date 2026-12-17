package com.fidluc.moneymanager.feature.investments.components

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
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
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.icons.FileUpload
import com.fidluc.moneymanager.core.ui.icons.ListAlt

/**
 * Modular TopAppBar for the Wealth (Investments, Assets & Net Worth) screen.
 * Backed by standardized RootHubTopBar with tab-aware inline search,
 * privacy eye toggle, and 3-dot overflow menu for secondary actions.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InvestmentsTopBar(
    modifier: Modifier = Modifier,
    isSearchActive: Boolean,
    searchQuery: String,
    helpTopic: HelpTopic = HelpTopic.WEALTH_OVERVIEW,
    showSearchAction: Boolean = true,
    searchPlaceholder: String = "Search assets, securities, debts...",
    onSearchQueryChange: (String) -> Unit,
    onSearchActiveChange: (Boolean) -> Unit,
    onClearSearch: () -> Unit,
    onNavigateToTradingPnL: () -> Unit,
    onNavigateToImportPortfolio: () -> Unit = {}
) {
    var showOverflowMenu by remember { mutableStateOf(false) }

    RootHubTopBar(
        title = "Wealth",
        modifier = modifier,
        isSearchActive = isSearchActive,
        searchQuery = searchQuery,
        searchPlaceholder = searchPlaceholder,
        onSearchQueryChange = onSearchQueryChange,
        onSearchActiveChange = { active ->
            onSearchActiveChange(active)
            if (!active) onClearSearch()
        },
        showPrivacyToggle = true,
        actions = {
            InfoIconButton(
                topic = helpTopic,
                tint = MaterialTheme.colorScheme.onSurface
            )
            if (showSearchAction) {
                IconButton(onClick = { onSearchActiveChange(true) }) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Search",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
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
                        text = "Import Holdings (CSV)",
                        icon = Icons.Filled.FileUpload,
                        onClick = {
                            showOverflowMenu = false
                            onNavigateToImportPortfolio()
                        }
                    )
                }
            }
        }
    )
}
