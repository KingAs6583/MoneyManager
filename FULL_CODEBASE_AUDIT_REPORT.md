# Comprehensive Feature-by-Feature Deep Audit Report: Money Manager

**Audit Date:** 2026-12-23 | **Commit:** `7f134d6` (`dev`)  
**Target Hardware Baseline:** Lower-Budget / Entry-Level Android Devices (ARM Cortex-A53 /
Cortex-A55 octa-core @ 1.6-2.0 GHz, 2 GB - 3 GB LPDDR4X RAM, eMMC 5.1 Flash Storage, 720p HD
Display ~360x780 dp, System Font Scale 1.25x-1.5x).  
**Scope:** `492` main Kotlin files + `2` `:baselineprofile` Kotlin files + `84` unit test files
(**Strict READ-ONLY: ZERO edits to `app/src/` or `baselineprofile/src/`**).  
**Reusable Trigger Prompt:**
See [AUDIT_PROMPT.md](file:///d:/Projects/MoneyManager/AUDIT_PROMPT.md).

---

## Executive Summary & Verified Zero-Defect Checks

### A. Navigation Stack Cache, Route Wiring & Granular `StateFlow` Architecture

- **5-Tab Saved-State
  Retention ([AppBottomNavBar.kt:L84-L95](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/AppBottomNavBar.kt#L84-L95)):**
    - Uses `popUpTo(AppRoutes.LedgerRoute) { saveState = true }`, `launchSingleTop = true`, and
      `restoreState = true` across all 5 top-level tabs (`Trans`, `Accounts`, `Wealth`, `Stats`,
      `Settings`).
- **Route Wiring:** All **54** `*Route` definitions in `AppRoutes.kt` are registered in
  `*NavGraph.kt` (**0** unregistered routes).
- **Lifecycle-Aware Flow Cancellation:** **0** occurrences of `SharingStarted.Eagerly` or
  `SharingStarted.Lazily`. ViewModels expose granular `StateFlow`s with
  `SharingStarted.WhileSubscribed(5000L)`, stopping upstream SQLite queries 5s after leaving a
  screen.
- **Minor Remaining `Pair` / `Triple` / Nested `combine` Allocations (`GC-01`):**
    - 6 production ViewModels still allocate `Pair` / `Triple` inside `combine(...)` chains (see
      *Issues Matrix* and feature sections below). Note: `SettingsViewModel.kt:L119-L135` already
      uses typed `DisplayRegionalTuple` / `DisplayScaleTuple` (good pattern to avoid Kotlin's 6+-arg
      `Array<Any?>` vararg boxing).

### B. Security, Privacy & Release Hygiene

- **Backup & Device-Transfer Rules:**
    - [AndroidManifest.xml:L9-L11](file:///d:/Projects/MoneyManager/app/src/main/AndroidManifest.xml#L9-L11)
      enforces `android:allowBackup="false"`.
    - [data_extraction_rules.xml:L1-L37](file:///d:/Projects/MoneyManager/app/src/main/res/xml/data_extraction_rules.xml#L1-L37)
      and [backup_rules.xml:L1-L18](file:///d:/Projects/MoneyManager/app/src/main/res/xml/backup_rules.xml#L1-L18)
      exclude `money_manager.db`, `-wal`, `-shm`, `sharedpref`, and `files/datastore` from both
      `<cloud-backup>` and `<device-transfer>`.
- **Biometric & Window
  Security ([BiometricSecurityManager.kt:L27-L153](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/security/BiometricSecurityManager.kt#L27-L153)):**
    - Uses `ProcessLifecycleOwner`, monotonic `SystemClock.elapsedRealtime()`, opt-in default (Play
      crawler safe), external-activity suppression grace window, and dynamic `FLAG_SECURE`.
- **AES-256-GCM Encrypted
  Backup ([BackupCryptoHelper.kt:L20-L276](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/data/portability/BackupCryptoHelper.kt#L20-L276)):**
    - `PBKDF2WithHmacSHA256` (100,000 iterations on API 26+) / legacy `SHA1` (310,000 iterations on
      API 24-25), 16-byte `SecureRandom` salt, 12-byte GCM IV, 128-bit auth tag, 64 KB streaming
      buffer, `readFully`, `spec.clearPassword()`, and `secureWipeAndDelete`.
- **CSV Formula
  Injection ([CsvReportGenerator.kt:L306-L314](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/data/portability/CsvReportGenerator.kt#L306-L314)):**
    - `escapeCsv` prefixes values starting with `=`, `+`, `-`, `@`, `\t`, or `\r` with `'`, escapes
      quotes, and is reused by `FiscalYearArchiveEngine.kt:L475-L478`.
- **Debug/QA Lab Gating:**
    - `MoneyManagerDatabase.kt:L257-L259` gates
      `fallbackToDestructiveMigration(dropAllTables = true)` behind `if (BuildConfig.DEBUG)`.
    - `SettingsNavGraph.kt:L200`, `SettingsScreen.kt:L458`, `AchievementsScreen.kt:L95`,
      `TestSettingsViewModel.kt:L136`, and `CapitalTestLabViewModel.kt:L88` all gate QA Lab routes,
      menus, and destructive tools behind `BuildConfig.DEBUG`.
    - [lint.xml:L3-L6](file:///d:/Projects/MoneyManager/app/lint.xml#L3-L6) scopes
      `TrustAllX509TrustManager` suppression strictly to `*google-http-client*`.
- **Release Config Watchpoints (`REL-01`, `REL-02`):**
    - [app/build.gradle.kts:L43-L48](file:///d:/Projects/MoneyManager/app/build.gradle.kts#L43-L48):
      `release` signing silently falls back to `signingConfigs.getByName("debug")` when
      `KEYSTORE_PATH` is unset.
    - [app/build.gradle.kts:L117-L124](file:///d:/Projects/MoneyManager/app/build.gradle.kts#L117-L124):
      `abortOnError = false` and `checkReleaseBuilds = false` (must run lint manually before store
      release).
    - [proguard-rules.pro:L13-L17](file:///d:/Projects/MoneyManager/app/proguard-rules.pro#L13-L17):
      `-assumenosideeffects` strips `AppLogger.d/i/w` but omits `e(...)` (still gated by
      `BuildConfig.DEBUG` at runtime).
    - [StrictModeConfig.kt:L13](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/utils/StrictModeConfig.kt#L13):
      single raw `Log.d` outside `AppLogger` (inside `if (isDebug)`).

### C. Verified Zero Occurrences (Across 494 `.kt` Files)

| Check                                                                                                                | Count |
|----------------------------------------------------------------------------------------------------------------------|-------|
| `collectAsState()` without lifecycle                                                                                 | **0** |
| `LazyColumn`/`LazyRow`/`LazyVerticalGrid` `items(...)` without `key =`                                               | **0** |
| `SharingStarted.Eagerly` or `SharingStarted.Lazily`                                                                  | **0** |
| Raw `AlertDialog(` outside `MoneyManagerDialog.kt`                                                                   | **0** |
| Raw `List<T>` in `@Immutable *UiState.kt` (10 files, 61+ `ImmutableList<T>`)                                         | **0** |
| `_userMessage` / `_errorMessage` `MutableStateFlow` in prod ViewModels                                               | **0** |
| Boxed `ArrayList<Double>` / `MutableList<Double>` / `List<Double?>` / `HashMap<Long, Double>` in `domain/` & engines | **0** |
| `println` / `printStackTrace` / `FIXME` / `HACK`                                                                     | **0** |
| Unregistered `*Route` in NavGraphs (`54` defined)                                                                    | **0** |

---

## Feature-by-Feature Audit Breakdown

### 1. Investments & Portfolio (`feature/investments/*`, `domain/investment`)

- **Regrouping Completed:** Now cleanly split into `capitalassets/`, `portfolio/`, `trading/`,
  `brokers/`, and `components/`.
- **Recomposition & Parsing Verified Clean:** `InvestmentsPortfolioTab.kt:L120-L135`,
  `TradingHistoryScreen.kt:L85-L103`, and `BrokerDetailScreen.kt:L475-L490` wrap trade filtering in
  `remember(...)` or `produceState { withContext(Dispatchers.Default) { ... } }`.
- **Distinct Streams:** `InvestmentRepository.observeAggregatedHoldings` (both overloads; `L267`
  delegates to `L159`) applies `.distinctUntilChanged()`.
- **Minor Loop Update (`PERF-01`):** `InvestmentRepository.kt:L281-L284` and `L308-L311` update
  sibling positions sequentially in `forEach` (small N, typically 1-5 broker lots).
- **Files > 600 lines (8):** `InvestmentsNavGraph.kt` (**878**, `MOD-01`),
  `SecurityTradeExecutionEngine.kt` (791), `RecordTradeScreen.kt` (787), `InvestmentRepository.kt`
  (733), `InvestmentsDebtsTab.kt` (675), `CloseSwingTradeScreen.kt` (653),
  `SwingTradeLifecycleEngine.kt` (624), `TradingHistoryCards.kt` (619), `InvestmentsPortfolioTab.kt`
  (618), `ImportPortfolioScreen.kt` (618), `BrokerDetailScreen.kt` (610).

### 2. Debts & Bank Loans (`feature/debts`, `domain/debt`)

- **Verified Clean:** `CreateDebtLoanScreen.kt:L145-L175` memoizes EMI and effective-APR parsing in
  `remember(...)`; `PersonalDebtTransactionScreen.kt:L135-L153` memoizes counterparty
  grouping/sorting in `remember(personalSummaries)`.
- **Minor GC Polish (`GC-02`):**
    - `DebtDetailRepaymentSheet.kt:L134`: parses `amountText.toDoubleOrNull()` inside `forEach` over
      4 percentage chips on recomposition.
    - `DebtLoanPrincipalInterestCard.kt:L143, L334, L405`: inline `.toDoubleOrNull()` /
      `.toIntOrNull()` during composition.
- **Minor N+1 (`PERF-01`):** `DebtLoanAmendmentDelegate.kt:L134-L137` queries
  `getDebtLoanByAccountId` + `getOutstandingBalance` per affected account inside a `for` loop
  (bounded to legs of 1 journal).
- **Minor `Pair` (`GC-01`):** `PersonDebtDetailViewModel.kt:L217` allocates an unnecessary local
  `val kpis = Pair(...)` inside `combine`.
- **Files > 600 lines:** `PersonDebtDetailScreen.kt` (801), `DebtLoanRepository.kt` (749),
  `DebtLoanPrincipalInterestCard.kt` (621).

### 3. Ledger, Calendar & Split Expenses (`feature/ledger`, `data/repository`)

- **Verified Clean:** `LedgerMultiSelectSheets.kt:L239-L258` memoizes filtered options;
  `CalendarMonthGrid.kt` memoizes `SimpleDateFormat` date keys; `LedgerScreen.kt` offloads grouping
  to `produceState` + `Dispatchers.Default`.
- **Missing `.distinctUntilChanged()` (
  `PERF-02`):** [TransactionRepository.kt:L813-L814](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/TransactionRepository.kt#L813-L814)
  (`observeLinkedChildJournals`) omits `.distinctUntilChanged()`.
- **Minor `Pair` (`GC-01`):** `LedgerViewModel.kt:L137-L139` (`dailyCashFlowFlow`) allocates
  `Pair(cal, mode)`.
- **Minor N+1 (`PERF-01`):** `LedgerTransactionUpdateHelper.kt:L241-L243` calls
  `accDao.getAccountById(leg.accountId)` per debit leg (typically 1-3 legs).
- **Files > 850 lines (`MOD-01`):** `TransactionRepository.kt` (**905**),
  `AddTransactionViewModel.kt` (**891**).
- **Other files > 600 lines:** `LedgerDao.kt` (849), `LedgerScreen.kt` (810),
  `TransactionDetailScreen.kt` (785), `AddTransactionScreen.kt` (723), `CalendarViewModel.kt` (617).

### 4. Accounts, Categories & Virtual Envelopes (`feature/accounts`, `feature/envelopes`)

- **Verified Clean:** `AccountRepository.observeHierarchicalTree` (`L176`) applies
  `.distinctUntilChanged().flowOn(ioDispatcher)`.
- **Nested `combine` + `Triple`/`Pair` (`GC-01`):**
    - `CategoryDetailViewModel.kt:L184-L186`: nests
      `combine(_selectedPeriod, _monthOffset, fyStartMonthDistinct) { Triple(...) }` inside
      `summaryUiState`.
    - `AccountDetailViewModel.kt:L128-L130`: `Pair(cal, mode)` in `rangeFlow`.
- **Minor GC/UI Polish (`GC-02`, `UX-01`):**
    - `InterEnvelopeTransferSheet.kt:L450`: allocates
      `listOf(500.0, 1000.0, 2000.0).filter { it <= maxAmt }` in Composable body.
    - `InterEnvelopeTransferSheet.kt:L207`: fixed `.height(380.dp)` `LazyColumn` inside sheet
      (spot-check on 360x780 dp @ 1.5x font scale).
    - `CreateCategoryScreen.kt:L595`: `Text(asset.assetName, maxLines = 1)` lacks
      `TextOverflow.Ellipsis` for long user asset names.
- **Files > 600 lines:** `CreateCategoryScreen.kt` (803), `CreateAccountScreen.kt` (727),
  `AccountsHubViewModel.kt` (698), `LiquidReconciliationHeroCard.kt` (626; fixed `.height(280.dp)`
  list at `L540`).

### 5. Taxation & Annual P&L (`feature/tax`, `domain/tax`)

- **Layer Cleanup Completed:** Pure engines moved to `domain/tax/` (`proguard-rules.pro` updated
  cleanly).
- **Verified Clean:** `TaxRegimesViewModel.kt` uses typed tuples inside `combine` instead of
  `::Pair`.
- **Minor Formatting Note:** `domain/tax/TaxHarvestingEngine.kt:L117, L119` uses
  `String.format(Locale.ROOT, ...)` (safe locale-pinned formatting).
- **Files > 600 lines:** `TaxRegimesViewModel.kt` (820), `TaxAndPnlScreen.kt` (670).

### 6. Analytics & Charts (`feature/analytics`, `core/ui/charts`)

- **Verified Clean:** `OceanWaveChartCard.kt:L179-L197` and `SparklineComponent.kt:L72-L89` cache
  `Brush.verticalGradient` by coordinates outside `Canvas` draw passes.
- **Nested `combine` + `Pair`/`Triple` (`GC-01`):**
    - `StatsTrendsViewModel.kt:L111-L118`: nests
      `combine(fyStartMonthDistinct, _currentMonthKey) { ... to ... }` inside `trendsUiState`
      returning `Triple`.
    - `StatsSplitViewModel.kt:L89-L94`: `fyAndMonthKeyFlow: Flow<Pair<Int, Int>>` + nested `combine`
      at `L104-L115`.
    - `StatsHealthViewModel.kt:L185-L190`: `Triple` inside `netWorthTrajectoryFlow`.
- **Un-remembered Chart Computation (`GC-02`):**
    - [VisoHorizontalBarChart.kt:L281](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/charts/VisoHorizontalBarChart.kt#L281):
      `rows.flatMap { it.segments }.distinctBy { it.label }` runs directly in the Composable body.
- **Files > 600 lines:** `TrendsTabContent.kt` (708), `OverviewKpiGrid.kt` (615).

### 7. Statements, Data Portability & Templates (`feature/statements`, `feature/portability`,

`feature/templates`, `core/data/portability`)

- **Verified Clean:** `StatementImportScreen.kt:L279-L287` memoizes `scopedSummaries`;
  `StatementGuidedTriageStep.kt:L422-L437` memoizes `activeLoans`; `DatabaseMergeEngine.kt` is now
  831 lines (< 850).
- **One-Shot `combine` Note:** `CreateTemplateViewModel.kt:L78-L84` uses `Pair` inside `.first()`
  once on load (not a hot stream).
- **Process Restart Note (`REL-01`):** `DataPortabilityScreen.kt:L146` calls
  `Runtime.getRuntime().exit(0)` after DB restore intent relaunch (intentional to reset Room
  singleton).
- **Files > 850 lines (`MOD-01`):** `StatementImportViewModel.kt` (**861**).
- **Other files > 600 lines:** `DatabaseMergeEngine.kt` (831), `SandboxClassificationScreen.kt`
  (813), `StatementSandboxRepository.kt` (803), `StatementLedgerCommitDelegate.kt` (765),
  `StatementPreviewCommitStep.kt` (762), `BankStatementParser.kt` (762), `StatementImportScreen.kt`
  (722), `FiscalYearArchiveEngine.kt` (707), `DataPortabilityViewModel.kt` (675),
  `StatementSandboxActionsDelegate.kt` (655), `StagedImportDao.kt` (653),
  `StatementGuidedTriageStep.kt` (633), `ExcelWorkbookGenerator.kt` (622),
  `DataPortabilityScreen.kt` (608).

### 8. Settings, Help, Achievements & QA Lab (`feature/settings`, `core/ui/help`,

`feature/achievements`, `feature/qalab`)

- **Verified Clean:** `AchievementsScreen.kt:L95` gates the Test Lab overflow menu behind
  `BuildConfig.DEBUG`.
- **Minor Notes (`REL-01`):**
    - `SettingsNavGraph.kt:L196` passes `onNavigateToTestLab` lambda unconditionally (unused in
      release UI).
    - `CapitalTestLabViewModel.kt` & `TestSettingsViewModel.kt` (debug-only) keep
      `_statusMessage = MutableStateFlow` and 6 `@Suppress("UNCHECKED_CAST")`.
    - `AchievementEngine.kt:L496-L515` has 7 `@Suppress("UNCHECKED_CAST")` for a multi-flow
      `combine` cast.
- **Files > 850 lines (`MOD-01`):** `core/ui/help/HelpTopic.kt` (**873** - static help copy, low
  risk).
- **Other files > 600 lines:** `DatabaseSeeder.kt` (696), `AchievementEngine.kt` (661),
  `OnboardingScreen.kt` (615), `MoneyManagerDateRangeSheet.kt` (603).
