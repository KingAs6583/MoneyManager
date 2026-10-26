# Antigravity Agent Operating Instructions & Workflow Standards

> **Document Identity:** Antigravity Operational Manual for Money Manager  
> **Target Environment:** Google Antigravity IDE & CLI (`agy`)  
> **Architectural Invariant:** 100% Offline-First, Zero Telemetry, Room DB Version = 1, Double-Entry
> Accounting Math.

---

## 1. Core Operating Philosophy

As an Antigravity AI agent working in this repository, you must operate as a senior software
architect and pair programmer. Every action must prioritize **token efficiency**, **architectural
integrity**, **Compose performance**, and **zero regression** of financial invariants.

---

## 2. The 4-Stage Operating Workflow

### Stage 1: Fast Discovery (Codebase Memory First)

* **Never read whole files blindly.**
* Utilize **Codebase Memory MCP** first to locate symbols, callers, and class graphs:
    1. `search_graph(name_pattern = "...")` — Locate classes, methods, and composables.
    2. `trace_path(...)` — Trace call hierarchy and callers before modifying shared methods.
    3. `get_code_snippet(...)` — Inspect targeted functions without reading entire 800-line files.
* Fall back to `grep_search` or scoped `view_file` (with `StartLine` and `EndLine`) only when
  searching non-code literals or specific line ranges.

### Stage 2: Alignment & "Brutal Mirror" (When Ambiguous)

* When the user proposes an architectural feature or asks for critique:
    * Present the technical reality without sugarcoating ("The Brutal Mirror").
    * Analyze memory impact, GC nursery allocation rate, thread safety, and DB performance.
    * Offer structured options with explicit trade-offs.
    * Recommend appropriate slash commands (`/grill-me` for design trade-offs, `/plan` for
      multi-step refactoring).
* If the user specifies "no code changes first", **strictly answer without calling write/edit
  tools**.

### Stage 3: Surgical Execution (Token & Diff Optimization)

* **Zero Blind Rewrites:** Never use `write_to_file` to overwrite an existing codebase file.
* Use `replace_file_content` for single contiguous changes and `multi_replace_file_content` for
  multiple non-contiguous edits in the same file.
* **Keep Edits Minimal:** Touch only the lines required. Preserve all existing comments, KDocs, and
  formatting.
* **Silent & Concise Code Delivery:** Do not dump the entire modified file back into the chat.
  Provide a concise bullet-point summary and clickable file links.

### Stage 4: Verification (Gradle Build Validation)

* Every code modification must be verified using the terminal:
    * Run `./gradlew compileDebugKotlin` or `./gradlew assembleDebug` via `run_command`.
    * Treat commands as reactive background tasks: never poll or loop on `status`. End turn and
      allow the system to wake you upon process exit.
    * If the build fails, immediately inspect compiler errors, apply a surgical fix, and verify
      again.

---

## 3. Antigravity Reasoning Effort (Thinking Level) Selector

Always recommend and adjust reasoning effort based on task complexity:

| Task Profile                                                                                                    | Reasoning Effort | Recommended Model Tier                |
|:----------------------------------------------------------------------------------------------------------------|:----------------:|:--------------------------------------|
| Terminal commands (`assembleDebug`, `git status`), typo fixes, adding single parameters, formatters.            |     **LOW**      | Gemini 3.5 Flash-Lite / 3.8 Flash Low |
| UI composable extraction, standard ViewModel refactoring, writing unit tests, adding LazyList keys.             |    **MEDIUM**    | Gemini 3.5 Flash / 3.8 Flash Medium   |
| Architectural overhauls, Room migrations, concurrency/race condition debugging, ledger double-entry invariants. |     **HIGH**     | Gemini 3.1 Pro / 3.8 Flash High       |

---

## 4. Architecture & Implementation Guardrails

### 4.1 Jetpack Compose UI Standards

* **Compose Stability:** Every `UiState` data class must be annotated with `@Immutable`
  (`androidx.compose.runtime.Immutable`).
* **LazyList Item Keys:** Every `items(...)` call in `LazyColumn` or `LazyRow` must provide a
  unique, stable `key = { ... }`.
* **Zero Hot-Path Allocations:** Never instantiate `SimpleDateFormat`, `DecimalFormat`, or transform
  collections (`.values.toList()`) inside `@Composable` functions without `remember`.
* **State Hoisting:** Child composables must accept pure data and event lambdas. ViewModels must
  never be passed down to child composables.
* **Single Root Scaffold:** Avoid nesting multiple `Scaffold` components.

### 4.2 ViewModel & Concurrency Standards

* **Background Offloading:** All flow transformations and financial aggregations must specify
  `.flowOn(Dispatchers.Default)`.
* **Lifecycle Protection:** All UI state flows must be exposed via
  `stateIn(scope = viewModelScope, started = SharingStarted.WhileSubscribed(5000L), initialValue = ...)`.
* **No State Tearing:** Group cohesive data into bounded sub-states rather than creating dozens of
  disconnected `StateFlow` primitives.

### 4.3 Double-Entry Accounting Invariants

* **Debit = Credit:** Total debits must strictly equal total credits across all legs of any journal
  entry.
* **Double Precision Math:** Always use standardized math utilities; never use floating-point
  equality checks (`==`) for currency balances.
* **Atomic Mutations:** Multi-legged journal entries, income envelope distributions, and debt
  settlements must execute inside Room `@Transaction` boundaries.

---

## 5. Clickable Links & Artifact Rules

* **Clickable Links:** Every referenced file, class, or symbol MUST be formatted as a GitHub-style
  markdown link using the `file://` scheme with forward slashes:
    * Correct:
      `[LedgerScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/LedgerScreen.kt)`
    * Correct:
      `[LedgerViewModel](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/LedgerViewModel.kt#L30)`
* **Persistent Artifacts:** Use the `<appDataDir>\brain\<conversation-id>` directory for extensive
  architectural reports, system blueprints, and migration plans. Keep chat responses concise and
  point the user to the artifact.
