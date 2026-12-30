package com.fidluc.moneymanager.ui.navigation

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import com.fidluc.moneymanager.core.ui.icons.AccountBalanceWallet
import com.fidluc.moneymanager.core.ui.icons.BarChart
import com.fidluc.moneymanager.core.ui.icons.ReceiptLong
import com.fidluc.moneymanager.core.ui.icons.Timeline

/**
 * Top-level destination item data for the bottom navigation bar.
 * Ordered by user mental flow:
 * Daily Flow (Trans) -> Operational (Accounts) -> Macro Wealth (Wealth) -> Analytics (Stats) -> System (Settings).
 * Labels are kept concise (<= 9 chars) to prevent wrapping at 11.sp on narrow screens.
 */
data class TopLevelDestination(
    val route: AppRoutes,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector = icon,
    val enabled: Boolean = true
)

val TOP_LEVEL_DESTINATIONS = listOf(
    TopLevelDestination(AppRoutes.LedgerRoute, "Trans", Icons.Outlined.ReceiptLong),
    TopLevelDestination(AppRoutes.AccountCategoryHubRoute, "Accounts", AccountBalanceWallet),
    TopLevelDestination(AppRoutes.InvestmentsRoute(), "Wealth", Icons.Filled.Timeline),
    TopLevelDestination(AppRoutes.DashboardRoute, "Stats", Icons.Outlined.BarChart, enabled = true),
    TopLevelDestination(
        route = AppRoutes.SettingsRoute,
        label = "Settings",
        icon = Icons.Outlined.Settings,
        selectedIcon = Icons.Filled.Settings
    )
)

/**
 * Shared memory-safe navigation helper for switching between top-level hub destinations.
 */
fun NavController.navigateToTopLevel(
    route: AppRoutes,
    restoreState: Boolean = true
) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        this.restoreState = restoreState
    }
}

/**
 * Memory-safe bottom navigation bar responding dynamically to Light/Dark mode.
 */
@Composable
fun AppBottomNavBar(
    navController: NavController,
    modifier: Modifier = Modifier
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 8.dp,
        windowInsets = NavigationBarDefaults.windowInsets,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .border(
                1.dp,
                MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
            )
    ) {
        TOP_LEVEL_DESTINATIONS.forEach { destination ->
            val isSelected =
                currentDestination?.hierarchy?.any { it.hasRoute(destination.route::class) } == true

            NavigationBarItem(
                selected = isSelected && destination.enabled,
                enabled = destination.enabled,
                onClick = {
                    if (destination.enabled) {
                        navController.navigateToTopLevel(destination.route)
                    }
                },
                icon = {
                    Icon(
                        imageVector = if (isSelected) destination.selectedIcon else destination.icon,
                        contentDescription = destination.label
                    )
                },
                label = {
                    Text(
                        text = destination.label,
                        fontSize = 10.sp,
                        letterSpacing = (-0.2).sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    disabledIconColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                    disabledTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                    indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                )
            )
        }
    }
}
