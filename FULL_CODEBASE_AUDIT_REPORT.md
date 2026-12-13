# Comprehensive Feature-by-Feature Deep Audit Report: Money Manager

**Target Hardware Baseline:** Lower-Budget / Entry-Level Android Devices (ARM Cortex-A53 /
Cortex-A55 octa-core @ 1.6–2.0 GHz, 2 GB – 3 GB LPDDR4X RAM, eMMC 5.1 Flash Storage, 720p HD
Display ~360x780 dp, System Font Scale 1.25x–1.5x).  
**Branch:** `dev` | **Scope:** `431` main Kotlin files + `1` `:baselineprofile` Kotlin file
(**Report-Only: ZERO source code changes**).  
**Reusable Trigger Prompt:** See [AUDIT_PROMPT.md](file:///d:/Projects/MoneyManager/AUDIT_PROMPT.md)
to re-run this exact audit on the full codebase or any single feature/file.

---

## Executive Summary & Cross-Cutting Architecture Findings

### A. Navigation Stack Cache & Granular `StateFlow` Architecture

- **5-Tab Saved-State
  Retention ([AppBottomNavBar.kt:L85-L91](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/AppBottomNavBar.kt#L85-L91))**:
    - Bottom navigation uses `popUpTo(startDestination) { saveState = true }` +
      `restoreState = true` across all 5 top-level tabs (`Ledger`, `Accounts`, `Wealth`, `Stats`,
      `Settings`) to preserve scroll position and filter state across tab switches.
- **Granular `stateIn(..., WhileSubscribed(5000L), ...)` Design (Intentional - Do NOT Merge via
  `combine`)**:
    - ViewModels (`TaxAndPnlViewModel`, `AddTransactionViewModel`, `EnvelopeDetailViewModel`, etc.)
      intentionally expose **granular `StateFlow`s** with `SharingStarted.WhileSubscribed(5000L)`
      rather than merging all streams into a single `combine(...)` `UiState`.
    - **Rationale**: Merging unrelated streams with `combine` allocates a new wrapper `UiState` on
      every sub-stream emission, increases GC nursery churn, couples unrelated sections, and widens
      parent recomposition scopes. Granular `StateFlow`s cancel upstream SQLite queries 5 seconds
      after leaving the screen while keeping recomposition localized.

### B. Security & Backup Boundaries

- **Backup & Device-Transfer
  Rules ([AndroidManifest.xml:L9-L11](file:///d:/Projects/MoneyManager/app/src/main/AndroidManifest.xml#L9-L11))**:
    - `android:allowBackup="false"` is enforced, disabling Android Auto Backup and `adb backup` so
      financial records are only backed up via the user-initiated AES-256-GCM / Drive / SAF vault.
      (`SEC-A1` **RESOLVED**)
- **Biometric & Window
  Security ([BiometricSecurityManager.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/security/BiometricSecurityManager.kt))**:
    - Uses `ProcessLifecycleOwner`, monotonic `elapsedRealtime()`, and dynamic `FLAG_SECURE`.
      Verified clean.
- **AES-256-GCM Backup
  Crypto ([BackupCryptoHelper.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/data/portability/BackupCryptoHelper.kt))**:
    - PBKDF2 100,000 iterations, 16-byte `SecureRandom` salt, 12-byte IV, AES/GCM/NoPadding (128-bit
      tag), 64 KB streaming buffer. Verified clean.

### C. Compose Stability, Recomposition & GC Nursery Churn

- **`@Immutable` + `List<T>` vs `ImmutableList<T>`**:
    - All 9 `*UiState.kt` files carry `@Immutable`, which helps Compose skip unchanged `UiState`
      references under strong skipping, but 38 properties still use `kotlin.collections.List<T>`
      instead of `kotlinx.collections.immutable.ImmutableList<T>`.
- **Already Verified Clean**:
    - `collectAsState()` without lifecycle: **0** occurrences (all use
      `collectAsStateWithLifecycle()`).
    - `LazyColumn`/`LazyRow` `items(...)` without `key =`: **0** occurrences.
    - `ViewModelProvider.Factory` / `UNCHECKED_CAST` in ViewModels: **0** occurrences (all 27 use
      `viewModelFactory { initializer { ... } }`).
    - Room multi-table `@Transaction` & Repository `.distinctUntilChanged()`: **Applied** across all
      6 multi-table DAOs and 10 repositories.

---

## Feature-by-Feature Audit Breakdown

### 1. Feature: Investments & Portfolio (`feature/investments`, `domain/investment`)

- **Recomposition & Parsing**:
    - `PERF-I1`
      **RESOLVED**: [InvestmentsPortfolioTab.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/InvestmentsPortfolioTab.kt)
      now pre-filters and sorts holdings via
      `remember(...) { derivedStateOf { filterAndSortHoldings(...) } }`.
    - `PERF-I2`
      **RESOLVED**: [RecordTradeScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/RecordTradeScreen.kt)
      and [CloseSwingTradeScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/CloseSwingTradeScreen.kt)
      now memoize parsed `.toDoubleOrNull()` values in `remember(...)`.
- **Unbounded DAO Streams (`MEM-I1`)**:
    - `InvestmentDao.observeAllPositions()` and `InvestmentTradeDao.observeAllTrades()` have no
      `LIMIT`; fine for typical personal portfolios (<500 positions), but `observeAllTrades()`
      should use windowed pagination if active swing traders exceed 2,000+ trades on 2 GB RAM
      devices.
- **Monolithic Files (> 600 lines)**:
    - `RecordTradeScreen.kt` (**909 lines**, > 850 - `MOD-I1`), `InvestmentsNavGraph.kt` (746
      lines),
      `SecurityTradeExecutionEngine.kt` (745 lines), `CloseSwingTradeScreen.kt` (664 lines),
      `InvestmentRepository.kt` (638 lines), `InvestmentsPortfolioTab.kt` (620 lines),
      `InvestmentsDebtsTab.kt` (615 lines), `BrokerDetailScreen.kt` (604 lines).

### 2. Feature: Debts & Bank Loans (`feature/debts`, `domain/debt`)

- **Recomposition & Parsing (`PERF-D1`)**:
    - [CreateDebtLoanScreen.kt:L150-L155, L252-L258](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/CreateDebtLoanScreen.kt#L150-L155)
      parses multiple numeric fields (`.toDoubleOrNull()`, `.toIntOrNull()`) in Composable/callback
      scopes; moving EMI preview parsing into `remember(...)` avoids repeated string parsing during
      typing.
- **Monolithic Files (> 600 lines)**:
    - `PersonDebtDetailScreen.kt` (**856 lines**, > 850 - `MOD-D1`), `DebtLoanRepository.kt` (711
      lines).

### 3. Feature: Transactions Ledger & Calculator (`feature/ledger`, `feature/calculator`)

- **Transient Error Events (`UX-L1`)**:
    - `AddTransactionViewModel` uses `_errorMessage = MutableStateFlow<String?>(null)` for save
      errors instead of `Channel<String>`, risking re-display on configuration rotation if not
      cleared. (Its granular `stateIn` flows are intentional to avoid `combine` allocation churn.)
- **Ledger Grouping & Multi-Select**:
    - [LedgerScreen.kt:L566-L583](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/LedgerScreen.kt#L566-L583)
      properly offloads day grouping to `produceState` + `Dispatchers.Default` with thread-local
      `SimpleDateFormat`.
  - [LedgerViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/LedgerViewModel.kt)
    isolates `isSelectionMode` and `selectedJournalIds` into dedicated `StateFlow`s; bulk Void,
    Delete, and Recategorize execute in single `@Transaction` 250-item chunks in
    [LedgerDao.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/dao/LedgerDao.kt#L555-L625).
- **Full-Screen Calendar (`CalendarScreen.kt`, `CalendarViewModel.kt`,
  `CalendarDayDetailSheet.kt`)**:
    - `CalendarViewModel` uses `WhileSubscribed(5000L)` and loads day transactions on demand; note
      [CalendarViewModel.kt:L247-L249](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/CalendarViewModel.kt#L247-L249)
      nests a `Triple` inside `daySheetUiState` (`GC-C1`).
- **Monolithic Files (> 600 lines)**:
    - [LedgerScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/LedgerScreen.kt)
      (**967 lines**, > 850 - `MOD-L1`),
      [TransactionRepository.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/TransactionRepository.kt)
      (703 lines),
      `TransactionDetailScreen.kt` (681 lines),
      [LedgerDao.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/dao/LedgerDao.kt)
      (653 lines),
      `AddTransactionViewModel.kt` (645 lines).

### 4. Feature: Accounts & Virtual Envelopes (`feature/accounts`, `feature/envelopes`,
`domain/envelope`)

- **State Streams & Carry-Over**:
    - `EnvelopeDetailViewModel`, `AccountDetailViewModel`, and `AccountsHubViewModel` use granular
      `WhileSubscribed(5000L)` `StateFlow`s so upstream SQLite queries pause 5s after leaving the
      screen without `combine` wrapper churn.
  - `AccountDetailViewModel` uses typed `RangePeriodData` with native SQLite
    `observeAccountSignedBalanceBefore` for Carry-Over (`Opening` $\rightarrow$ `Closing`) in
    `MONTH`/`DAY` modes.
- **Monolithic Files (600–850 lines)**:
    - `CreateAccountScreen.kt` (681 lines), `CreateCategoryScreen.kt` (677 lines),
      `LiquidReconciliationHeroCard.kt` (605 lines).

### 5. Feature: Taxation & Annual P&L (`feature/tax`)

- **Nested `combine(..., ::Pair)` Wrapper Allocations (`GC-C1`)**:
    - [TaxAndPnlViewModel.kt:L269-L275](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/TaxAndPnlViewModel.kt#L269-L275)
      (`regimeComparisonUiState`) nests **4 inner `combine(..., ::Pair)`**
      calls, [L450-L454](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/TaxAndPnlViewModel.kt#L450-L454)
      (`advanceTaxUiState`) nests **2 `::Pair` combines**,
      and [L514-L517](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/TaxAndPnlViewModel.kt#L514-L517)
      (`universalTaxAssessmentUiState`) nests **2 `::Pair` combines**. Each emission allocates
      intermediate `Pair` objects on the heap and couples sub-streams. Prefer flat typed
      `combine(...)` or independent granular `StateFlow`s.
- **Transient Error State (`UX-T1`)**:
    - `CreateTemplateViewModel` and `CreateRecurringTransactionViewModel` store `errorMessage` in
      `UiState` (inline form validation is fine, but save failures should use `Channel` for one-shot
      snackbars).
    - *(Note: `TaxAndPnlViewModel` (796 lines) intentionally uses granular `WhileSubscribed(5000L)`
      `StateFlow`s rather than a monolithic `combine` `UiState` to keep recomposition and GC
      allocations isolated.)*

### 6. Feature: Templates & Recurring (`feature/templates`, `feature/ledger` recurring)

- **Recomposition & Parsing (`PERF-TP1`)**:
    - [CreateTemplateScreen.kt:L551-L565](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/templates/CreateTemplateScreen.kt#L551-L565)
      computes `testAmount`, `rate`, `previewTax`, and `previewNet` directly inside the Composable
      body on every recomposition instead of
      `remember(uiState.amountInput, uiState.taxRateInput, uiState.inheritTaxFromProfile, uiState.taxMode)`.
    - [SavedTemplatesScreen.kt:L326, L346](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/templates/SavedTemplatesScreen.kt#L326)
      parses `bookingAmountInput.toDoubleOrNull()` inline.
- **Monolithic Files (600–850 lines)**:
    - `CreateTemplateScreen.kt` (640 lines).

### 7. Feature: Data Portability, Statements & Reports (`feature/portability`, `feature/statements`,
`feature/reports`, `core/data/portability`)

- **Nested `combine` `Triple` Boxing (`GC-C1`)**:
    - [DataPortabilityViewModel.kt:L163-L165](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/DataPortabilityViewModel.kt#L163-L165)
      (`backupUiState`) wraps
      `combine(backupBaseFlow, _localBackups, _backupProgress) { t, b, p -> Triple(t, b, p) }`
      inside an outer `combine`, allocating intermediate `Triple` objects on progress updates.
- **Security & Streaming**:
    - `BankStatementParser` enforces line-by-line streaming; `BackupCryptoHelper` uses 64 KB
      buffered AES-256-GCM; `DatabaseMergeEngine` uses batched 250-item queries.
    - Ensure `device-transfer` in `data_extraction_rules.xml` also excludes `files/datastore` and
      `sharedpref` (`SEC-A1`).

### 8. Feature: Analytics, Achievements, Onboarding, Settings & QA Lab (`feature/analytics`,
`feature/achievements`, `feature/onboarding`, `feature/settings`, `feature/qalab`)

- **Nested `combine` in Settings (`GC-C1`)**:
    - [SettingsViewModel.kt:L102-L115](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/settings/SettingsViewModel.kt#L102-L115)
      (`displayPrefsState`) nests 2 inner `combine(...)` calls instead of a flat `combine` or
      separate preference flows.
- **Compose & Graphics**:
    - `OceanWaveChartCard`, `SparklineComponent`, `TaxPnlOverviewCard`, `AchievementsComponents`,
      `AchievementsDetailSheet`, and `MilestoneCelebrationDialog` all cache `Brush` allocations via
      `remember`.
- **FY Close & Read-Only Archive Cleanup:**
    - `Close & Archive Past Fiscal Year` and `Open FY Audit Archive (Read-Only)`
      (`AuditArchiveScreen` / `AuditArchiveViewModel` / `AuditArchiveRoute`) were removed in favor
      of **Fiscal-Year Workbook (.xlsx)** export (`ExcelWorkbookGenerator.kt`: `Summary_Accounts`,
      `Profit_and_Loss`, `Balance_Sheet`, `Summary_Envelopes`, and streamed `MMM_yyyy` sheets) and
      **Versioned `.db` Compare & Merge** (`DatabaseMergeEngine.kt`).
      `FiscalYearArchiveEngine.resetTransactionsKeepingAccounts` remains active for Mode A reset.
- **Raw `AlertDialog` & Draw-Pass `Brush` Allocations (`UX-D1`, `GC-A1`)**:
    - [DataPortabilityScreen.kt:L529](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/DataPortabilityScreen.kt#L529)
      and [StatementImportScreen.kt:L306, L342](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/statements/StatementImportScreen.kt#L306)
      use raw `AlertDialog(` instead of `MoneyManagerAlertDialog`.
    - [OverviewKpiGrid.kt:L265-L272](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/analytics/components/OverviewKpiGrid.kt#L265-L272)
      allocates `Brush.verticalGradient(...)` inside `Canvas`.
- **Analytics (`BreakdownTabContent.kt`, `TrendsTabContent.kt`, `VisoColumnChart.kt`,
  `VisoComboChart.kt`)**:
    - Split tab uses a single neutral `surface` hero card with semantic tinted `DomainSegmentPill`s;
      Trends tab fixes `TextButton` content padding (`Custom A vs B`, `Open in Split`) and dark-mode
      axis label colors (`rememberTextComponent` with `onSurfaceVariant`). `NetWorthTrajectoryChart`
      supports `6M / 12M / FY` with zero-boxing `DoubleArray` calculation.
- **Tax & Profit/Loss (`TaxAndPnlScreen.kt`, `RegimeComparisonCard.kt`,
  `RecordAdvanceTaxBottomSheet.kt`, `ExcelWorkbookGenerator.kt`)**:
    - Top bar Gear icon moved into Profile Picker (`Policy`); FY `.xlsx` workbook includes
      `Tax_and_Annual_PnL` sheet; all card header badges use `Modifier.weight(1f)` +
      `softWrap = false`; Chapter VI-A `Adjust` row is gated to India profiles;
      `RecordAdvanceTaxBottomSheet` and all Investment bottom sheets use scrollable body + pinned
      sticky action footer.
- **Remaining Open Watchlist**:
    - `LedgerScreen.kt` (858 lines) is the only Kotlin file > 850 lines (34 files in 600–831 range).
    - Remaining `combine(..., ::Pair)` / `::Triple` wrappers in `AccountsHubViewModel.kt:L124`,
      `BrokerDetailViewModel.kt:L63`, and `TaxRegimesViewModel.kt:L405,L407,L471` (`GC-C1`).
    - Remaining raw `AlertDialog` calls in `OnboardingRestoreCard.kt`, `TaxPolicyConfigDialog.kt`,
      `PortabilityProgressDialog.kt`, `BackupPasswordDialog.kt`, and `RestoreConfirmationDialog.kt`
      (`UX-D2`).
