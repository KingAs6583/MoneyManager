---
name: jetpack-compose-viewmodel-standards
description: Provides mandatory architectural guidelines for ViewModels in Money Manager, including single immutable UiState data classes, private MutableStateFlow, background thread offloading for financial calculations, debounced search filters, and one-time UI events via Channels.
---

# ViewModel Architecture & State Management Standards

This skill defines the architectural, concurrency, and performance standards for ViewModels in Money
Manager.

---

## 1. Single Immutable UiState Class

- **Unified State:** Group all screen state into a single, immutable data class (`DashboardUiState`,
  `LedgerUiState`) containing immutable collections (`ImmutableList<T>`).
- **Deterministic State:** Any UI state transition is a pure copy:
  `_uiState.update { it.copy(...) }`.

---

## 2. Backing Fields with StateFlow

- **Read-Only Exposure:** Expose a read-only `StateFlow<UiState>` to Compose UI while keeping
  `_uiState: MutableStateFlow<UiState>` strictly private inside the ViewModel.

---

## 3. Offloading Heavy Financial Calculations (`Dispatchers.Default`)

- **CPU-Bound Aggregations:** Calculating net-worth history, portfolio CAGR, depreciation
  amortizations, and virtual envelope allocations can involve thousands of ledger lines.
- **Background Dispatcher:** Always offload financial math and aggregation to `Dispatchers.Default`:
  ```kotlin
  fun recalculateEnvelopeAllocations(incomeAmount: Double) {
      viewModelScope.launch(Dispatchers.Default) {
          val calculatedSplits = rulesEngine.calculateSplits(incomeAmount)
          _uiState.update { it.copy(previewAllocations = calculatedSplits.toImmutableList()) }
      }
  }
  ```

---

## 4. Debounced Search & Live Filter Race Condition Prevention

- **Cancelling Jobs:** Rapidly typing in the ledger search bar or adjusting the budget allocation
  slider must debounce and cancel prior jobs:
  ```kotlin
  private var searchJob: Job? = null

  fun onSearchQueryChanged(query: String) {
      _uiState.update { it.copy(searchQuery = query) }
      searchJob?.cancel()
      searchJob = viewModelScope.launch(Dispatchers.Default) {
          delay(250) // Debounce
          val results = repository.searchTransactions(query)
          _uiState.update { it.copy(filteredTransactions = results.toImmutableList()) }
      }
  }
  ```

---

## 5. One-Time UI Events via Buffered Channel

- **Side Effects:** SnackBar notices, biometric unlock triggers, navigation requests, or CSV export
  file chooser intents must **never** be stored in the persistent `StateFlow`.
- **Channel Pattern:** Expose events through a buffered `Channel<UiEvent>` consumed via
  `receiveAsFlow()`:
  ```kotlin
  sealed interface LedgerUiEvent {
      data class ShowSnackbar(val message: String) : LedgerUiEvent
      data class NavigateToDetails(val journalId: Long) : LedgerUiEvent
  }

  private val _uiEvent = Channel<LedgerUiEvent>(Channel.BUFFERED)
  val uiEvent = _uiEvent.receiveAsFlow()
  ```

---

## 6. Zero Context References

- Never hold references to `Context`, `Activity`, `View`, or `Resources` inside ViewModels. Pass
  Application context via constructor injection if necessary, or pass string resource IDs
  (`@StringRes`) to the UI layer for resolution.

---

## 7. ViewModel `combine(...)` & Sliced `StateFlow` Rules

### 7.1 The Core Rule: Ban Monolithic Combine God Objects

> [!WARNING]
> **NEVER** use `combine(...)` to merge unrelated UI tabs, disparate charts, and modal bottom sheet
state into a single 10+ property "God Object" `UiState`.

When 5–10 independent Room database flows are merged into a single `UiState`:

1. **Unnecessary Recompositions**: A live price tick or single transaction insertion forces every
   tab and card on the screen to re-evaluate, even if their data didn't change.
2. **Garbage Collection (GC) Thrashing**: Allocating massive composite state objects on every
   emission creates memory pressure and frame drops (jank) on budget Android phones.
3. **CPU Waste**: Inactive tabs off-screen keep Room queries running continuously in the background.

### 7.2 Classification Matrix: When to Use Sliced Flows vs Combine

| Scenario                                                                      | Pattern to Use                  | Allowed?  | Example                                                                                  |
|:------------------------------------------------------------------------------|:--------------------------------|:----------|:-----------------------------------------------------------------------------------------|
| **Multi-Tab Screen** (e.g. Accounts, Investments, Envelopes, Account Detail)  | **Option B: Sliced StateFlows** | Mandatory | Expose `val tab1State: StateFlow<Tab1UiState>`, `val tab2State: StateFlow<Tab2UiState>`. |
| **Multi-Section Dashboard** (e.g. KPI Header vs Wave Chart vs Donut Chart)    | **Option B: Sliced StateFlows** | Mandatory | Expose `val kpiState: StateFlow<KpiUiState>`, `val chartState: StateFlow<ChartUiState>`. |
| **Modal / BottomSheet Auxiliary Data** (e.g. Account dropdowns in Add dialog) | **Lazy On-Demand Sliced Flow**  | Mandatory | Load into ephemeral sheet state when dialog opens; do NOT hold in screen baseline.       |
| **Single-Screen Search / Filter Pipeline**                                    | **Lightweight combine**         | Allowed   | `combine(searchQuery, sourceList) { q, list -> list.filter(q) }`                         |
| **Mathematical Derivation**                                                   | **Lightweight combine**         | Allowed   | `combine(assetsFlow, liabilitiesFlow) { a, l -> a - l }` (Net Worth)                     |
| **Repository Domain Tree Builder**                                            | **Repository-Level combine**    | Allowed   | `observeHierarchicalTree()` (Domain graph transformation, not UI state).                 |

### 7.3 Implementation Standards for Option B (Sliced Flows)

**Use `SharingStarted.WhileSubscribed(5000L)`:**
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

**Defer State Reading in Compose:**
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

**Strict Prohibition of Composite "Backward Compatibility" Shims:**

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
