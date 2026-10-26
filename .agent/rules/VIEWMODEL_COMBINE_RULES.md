# ViewModel Combine & StateFlow Architectural Rules

This document establishes the mandatory architectural rules for Kotlin Coroutines `combine(...)` and
`StateFlow` state modeling in Money Manager.

## 1. The Core Rule: Ban Monolithic Combine God Objects

> [!WARNING]
> **NEVER** use `combine(...)` to merge unrelated UI tabs, disparate charts, and modal bottom sheet
state into a single 10+ property "God Object" `UiState`.

### The Problem

When 5–10 independent Room database flows are merged into a single `UiState`:

1. **Unnecessary Recompositions**: A live price tick or single transaction insertion forces every
   tab and card on the screen to re-evaluate, even if their data didn't change.
2. **Garbage Collection (GC) Thrashing**: Allocating massive composite state objects on every
   emission creates memory pressure and frame drops (jank) on budget Android phones.
3. **CPU Waste**: Inactive tabs off-screen keep Room queries running continuously in the background.

---

## 2. Classification Matrix: When to Use Sliced Flows vs Combine

| Scenario                                                                      | Pattern to Use                  | Allowed?  | Example                                                                                  |
|:------------------------------------------------------------------------------|:--------------------------------|:----------|:-----------------------------------------------------------------------------------------|
| **Multi-Tab Screen** (e.g. Accounts, Investments, Envelopes, Account Detail)  | **Option B: Sliced StateFlows** | Mandatory | Expose `val tab1State: StateFlow<Tab1UiState>`, `val tab2State: StateFlow<Tab2UiState>`. |
| **Multi-Section Dashboard** (e.g. KPI Header vs Wave Chart vs Donut Chart)    | **Option B: Sliced StateFlows** | Mandatory | Expose `val kpiState: StateFlow<KpiUiState>`, `val chartState: StateFlow<ChartUiState>`. |
| **Modal / BottomSheet Auxiliary Data** (e.g. Account dropdowns in Add dialog) | **Lazy On-Demand Sliced Flow**  | Mandatory | Load into ephemeral sheet state when dialog opens; do NOT hold in screen baseline.       |
| **Single-Screen Search / Filter Pipeline**                                    | **Lightweight combine**         | Allowed   | `combine(searchQuery, sourceList) { q, list -> list.filter(q) }`                         |
| **Mathematical Derivation**                                                   | **Lightweight combine**         | Allowed   | `combine(assetsFlow, liabilitiesFlow) { a, l -> a - l }` (Net Worth)                     |
| **Repository Domain Tree Builder**                                            | **Repository-Level combine**    | Allowed   | `observeHierarchicalTree()` (Domain graph transformation, not UI state).                 |

---

## 3. Implementation Standards for Option B (Sliced Flows)

### Rule 3.1: Use `SharingStarted.WhileSubscribed(5000L)`

Every sliced tab stream must be configured with:

```kotlin
val tabState: StateFlow<TabUiState> = repositoryFlow
    .map { ... }
    .flowOn(Dispatchers.Default)
    .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = TabUiState.Loading
    )
```

*When the user is not viewing the tab, Compose does not subscribe, and the underlying database query
completely stops executing.*

### Rule 3.2: Defer State Reading in Compose

Read sliced state as low as possible in the composition tree:

```kotlin
HorizontalPager(state = pagerState) { page ->
    when (page) {
        0 -> {
            val tab0State by viewModel.tab0UiState.collectAsStateWithLifecycle()
            Tab0Content(state = tab0State)
        }
        1 -> {
            val tab1State by viewModel.tab1UiState.collectAsStateWithLifecycle()
            Tab1Content(state = tab1State)
        }
    }
}
```

*Never collect all sliced states at the root of the screen Scaffold, as that would defeat
recomposition isolation.*

### Rule 3.3: Strict Prohibition of Composite "Backward Compatibility" Shims

> [!CAUTION]
> **NEVER** expose a composite `val uiState = combine(...)` on a refactored ViewModel for "backward
compatibility" or "convenience".
> 1. A composite `uiState` creates an active subscription to **all** underlying sliced flows
     whenever any observer touches it, completely defeating `WhileSubscribed(5000L)` and causing the
     entire screen to recompose on every emission.
> 2. Screens and tests must consume the granular sliced flows directly (`tab1UiState`,
     `tab2UiState`, etc.).
> 3. Monolithic God Object data classes (`data class *UiState`) must be completely deleted once
     sliced flows are established.
