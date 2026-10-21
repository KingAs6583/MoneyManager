---
name: jetpack-compose-viewmodel-standards
description: Provides mandatory architectural guidelines for ViewModels in Money Manager, including single immutable UiState data classes, private MutableStateFlow, background thread offloading for financial calculations, debounced search filters, and one-time UI events via Channels.
---

# ViewModel Architecture & State Management Standards

This skill defines the architectural, concurrency, and performance standards for ViewModels in Money Manager.

---

## 1. Single Immutable UiState Class
- **Unified State:** Group all screen state into a single, immutable data class (`DashboardUiState`, `LedgerUiState`) containing immutable collections (`ImmutableList<T>`).
- **Deterministic State:** Any UI state transition is a pure copy: `_uiState.update { it.copy(...) }`.

---

## 2. Backing Fields with StateFlow
- **Read-Only Exposure:** Expose a read-only `StateFlow<UiState>` to Compose UI while keeping `_uiState: MutableStateFlow<UiState>` strictly private inside the ViewModel.

---

## 3. Offloading Heavy Financial Calculations (`Dispatchers.Default`)
- **CPU-Bound Aggregations:** Calculating net-worth history, portfolio CAGR, depreciation amortizations, and virtual envelope allocations can involve thousands of ledger lines.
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
- **Cancelling Jobs:** Rapidly typing in the ledger search bar or adjusting the budget allocation slider must debounce and cancel prior jobs:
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
- **Side Effects:** SnackBar notices, biometric unlock triggers, navigation requests, or CSV export file chooser intents must **never** be stored in the persistent `StateFlow`.
- **Channel Pattern:** Expose events through a buffered `Channel<UiEvent>` consumed via `receiveAsFlow()`:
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
- Never hold references to `Context`, `Activity`, `View`, or `Resources` inside ViewModels. Pass Application context via constructor injection if necessary, or pass string resource IDs (`@StringRes`) to the UI layer for resolution.
