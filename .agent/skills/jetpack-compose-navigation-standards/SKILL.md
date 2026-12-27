---
name: jetpack-compose-navigation-standards
description: Provides mandatory architectural guidelines for Type-Safe Navigation in Money Manager using Kotlin Serialization routes, memory-safe backstack management (popUpTo, singleTop, restoreState), modular NavGraphBuilder extensions, and SavedStateHandle parameter resolution.
---

# Type-Safe Navigation & Memory-Safe Backstack Standards

This skill defines the navigation architecture, type-safe route declarations, and backstack safety
standards for Money Manager.

---

## 1. Type-Safe Routes with Kotlin Serialization

Avoid string-based paths and untyped bundle lookups. Navigation routes are declared as compile-time
safe Kotlin serializable objects or data classes:

```kotlin
sealed interface AppRoutes {
    // Top-Level Destinations
    @Serializable
    data object DashboardRoute : AppRoutes

    @Serializable
    data object LedgerRoute : AppRoutes

    @Serializable
    data object EnvelopesRoute : AppRoutes

    @Serializable
    data object InvestmentsRoute : AppRoutes

    @Serializable
    data object SettingsRoute : AppRoutes

    // Parameterized Detail Destinations
    @Serializable
    data class TransactionDetailRoute(val journalId: Long) : AppRoutes

    @Serializable
    data class CsvImportPreviewRoute(val fileUriString: String) : AppRoutes
}
```

---

## 2. Memory-Safe Backstack Management

When switching between top-level bottom navigation destinations:

- Always use `popUpTo(navController.graph.startDestinationId) { saveState = true }`,
  `launchSingleTop = true`, and `restoreState = true`.
- This ensures only one copy of each top-level destination exists on the backstack, preventing
  memory bloat and preserving screen state across tab switches:

```kotlin
fun NavController.navigateToTopLevelDestination(route: AppRoutes) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}
```

---

## 3. Modular NavGraphBuilder Extensions

To avoid deep nesting and large monolithic `NavHost` declarations, split the navigation graph into
feature-scoped extensions on `NavGraphBuilder`:

```kotlin
fun NavGraphBuilder.addLedgerGraph(navController: NavController) {
    composable<AppRoutes.LedgerRoute> {
        LedgerScreen(
            onNavigateToDetails = { journalId ->
                navController.navigate(AppRoutes.TransactionDetailRoute(journalId))
            }
        )
    }
    composable<AppRoutes.TransactionDetailRoute> {
        TransactionDetailScreen(onNavigateBack = { navController.popBackStack() })
    }
}
```

---

## 4. Parameter Resolution via `SavedStateHandle`

When a ViewModel requires navigation parameters (e.g., `journalId`), extract it directly from
`SavedStateHandle`:

```kotlin
class TransactionDetailViewModel(
    savedStateHandle: SavedStateHandle,
    private val repository: LedgerRepository
) : ViewModel() {
    private val route = savedStateHandle.toRoute<AppRoutes.TransactionDetailRoute>()
    val journalId = route.journalId
}
```
