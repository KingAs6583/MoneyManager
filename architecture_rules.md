# Money Manager - Architecture & Refactoring Rules

This document outlines the strict architectural guidelines for the Money Manager project. These
rules ensure that as the app scales, it remains performant, memory-efficient, and easy to maintain
without over-engineering.

---

## 1. Jetpack Compose UI Standards & Componentization

### The "Dumb Component" Rule (State Hoisting)

* **Rule:** Reusable UI components (e.g., `StandardTransactionCard`, `AccountCard`) must **never**
  know what a `ViewModel` is.
* **Implementation:** Components must only accept primitive data types, data classes, and lambda
  callbacks as parameters (e.g., `fun TransactionCard(amount: Double, onClick: () -> Unit)`).
* **Why:** This ensures components are highly testable, easily previewable, and reusable across
  entirely different screens.

### The "Rule of Three" for Extraction

* **Rule:** Do not extract a UI element into a dedicated component file unless it is used in at
  least **three different screens**, or if a single screen file has grown unmanageably large
  (e.g., > 500 lines).
* **Why:** Blindly chopping every text field and button into its own file is over-engineering and
  creates a fragmented, hard-to-maintain codebase.

### Prefer Slot APIs over Parameter Hell

* **Rule:** When building flexible components, avoid passing excessive configuration parameters
  (e.g., `showIcon`, `titleColor`, `subtitleText`). Instead, use **Slot APIs**.
* **Implementation:** Accept composable lambdas (`content: @Composable () -> Unit`). Let the
  component handle the borders, padding, and background, while the parent dictates the internal
  content.

---

## 2. State Management (Performance & Memory)

### Granular StateFlows vs. "God" Objects

* **Rule:** Do **not** use a single, massive UI state data class (e.g., `DashboardUiState`) to hold
  all screen data.
* **Implementation:** Divide screen state into focused, separate `StateFlow` properties in the
  ViewModel (e.g., `val accountsFlow`, `val isSyncingFlow`).
* **Why:** If a single boolean changes in a massive data class, the entire object instance changes,
  forcing Compose to evaluate recomposition across the entire screen. Granular flows ensure that
  only the specific component relying on that data updates, saving CPU and memory.

### `remember` (UI State) vs. `ViewModel` (Business State)

* **UI State (`remember` / `rememberSaveable`):** Use for state that the database or business logic
  does not care about (e.g., dropdown expanded state, scroll position, tab selection, animation
  state). If the app is killed and this state is lost, no data is corrupted.
* **Business State (`ViewModel`):** Use for the absolute truth of the app (e.g., financial amounts
  currently being typed, loaded transaction lists).

### Collection Stability

* **Rule:** Standard Kotlin `List`s are treated as unstable by the Compose compiler, potentially
  causing unnecessary recompositions.
* **Implementation:** When passing lists to UI components, prefer using `ImmutableList` (from
  `kotlinx-collections-immutable`) or ensure the data classes within the list are annotated with
  `@Stable` or `@Immutable`.

### Prohibition of `combine()` God States

* **Rule:** ViewModels must **NEVER** use `combine()` across 4+ independent repository flows to
  build a single, bloated "God UiState" data class (e.g., 10–20 fields).
* **Mandatory Pattern (Option B):** ViewModels must expose **Granular, Discrete StateFlows**
  directly (e.g., `val accountsState: StateFlow`, `val categoriesState: StateFlow`,
  `val searchQuery: StateFlow`).
* **Why:** `combine()` forces a brand-new `UiState` object allocation and triggers full screen
  recomposition whenever *any single flow* emits. Granular StateFlows allow Compose to achieve
  pinpoint recomposition skipping.

### Prohibition of Inline Package Imports

* **Rule:** Code must **NEVER** use fully-qualified inline package paths in variable declarations,
  parameters, or function signatures (e.g.,
  `val acc: com.fidluc.moneymanager.data.database.entity.AccountEntity`).
* **Mandatory Pattern:** Always add clean, top-level `import` statements at the header of the file
  (`import com.fidluc.moneymanager.data.database.entity.AccountEntity`).

---

## 3. Extensibility & The Rule-Based UI

### Leveraging `CompositionLocal` for Ambient Rules

* **Rule:** Use `CompositionLocalProvider` to broadcast global UI rules and configurations down the
  UI tree, avoiding "prop drilling" (passing parameters through 10 layers of composables).
* **Use Cases:**
    * **Privacy & Security:** `LocalFinancialPrivacyFormatter` (for the 10x/100x Value Scaler).
    * **Localization:** `LocalCurrencySymbol` and `LocalDateFormat`.
    * **Theming:** `LocalAppDimensions` (for user-toggled Compact vs. Comfortable spacing rules).
* **Restriction:** Do **not** put rapidly changing state (like search bar text) or Business Logic
  classes (ViewModels, Repositories) into `CompositionLocal`.

---

## 4. File Renaming Workflow

* **Rule:** Structural file and class renaming MUST be done by the developer using the IDE's native
  Refactor tool (`Shift + F6`).
* **Why:** The IDE instantly and safely updates the semantic index, imports, XML files, and database
  entities. AI-driven text replacement for file renaming is slow and highly prone to breaking the
  project.