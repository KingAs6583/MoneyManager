# Changelog

All notable changes to Money Manager are documented in this file.

## [Unreleased]

### Added

- **Account Detail Monthly Flow & Gross Breakdown (`ac2735f`):** Added conditional monthly Flow tab,
  decoupled header opening/closing math, and opposite-side transfer filtering in
  `LedgerAnalyticsDao.observeAccountCategorySlicesInRange` (`CR-3`).
- **Bank-Only Uncategorized Clearing Queue & Journal Display Mode (`ac2735f`):** Added
  `UncategorizedClearingScreen`, Dr/Cr vs `+/-` display mode toggle (`JournalEntryLabelFormatter`),
  mixed-suspense type grouping in `LedgerDao.observeBankUncategorizedRows` (`CR-4`), and
  envelope-linked multi-leg editor guards (`CR-12`).
- **Broker Exit & Liquidation Simulator:** Added `LiquidationSimulator` and
  `LiquidationSimulatorScreen` with symbol+asset-type identity, holding-level cost/market totals,
  signed STCG/LTCG netting, whole-paise tax allocation with rounding remainder distribution, and
  FIFO replay filtered by asset type and `LONG_TERM` intent.
- **Form Discard Protection:** Added unsaved-change baseline snapshots and discard confirmation
  dialogs across account, category, debt/loan, envelope, envelope rule, capitalized asset, security
  position, trade entry/close, recurring transaction, and ledger transaction forms.
- **Formal Loan Obligations & Installment Tracking:** Enhanced formal loan alerting and due-date
  handling in `InvestmentsDebtsMapper` with local-day refresh triggers, positive-EMI checks, and
  start-date/payment-state guards.
- **Country-Adaptive Tax Templates (`tax_templates`):** Added 6 policy columns (`rebate_mode`,
  `max_rebate_amount`, `allow_itemized_deductions`, `allow_stcl_against_ltcg`, `other_ltcg_rate`,
  `apply_cess_to_capital_gains`), full profile JSON import/export in `TaxProfileParser` and
  `TaxJsonEditorTab`, and 2 new seeded profiles (`sg_iras_2024`, `au_ato_2024`) for 8 total.
- **Statement Staging Durability (`staged_transactions`):** Added nullable `raw_description` and
  `extracted_reference` columns (DB stays v1) plus `AssetDao.getScheduleById()` and
  `DatabaseMergePreview.blockingLinkedAssetCount`.
- **Account Detail `ALL_TIME` Pagination:** Added `_allTimeLimit = 200`, `loadMoreTransactions()`,
  `hasMore`, and SQLite carry-over support in `AccountDetailViewModel`.
- **P2P Split Backend Linkage (`TC-04-07`):** Added nullable `linked_parent_journal_id` column and
  `index_journal_linked_parent` index on `journal_entries`, with insert-time propagation from split
  expenses to P2P receivable/repayment journals.
- **Asset Validation & Filtering (`R9`, `R10`):** Added inline validation messages on
  `AddCapitalizedAssetScreen` and `AssetDao.observeActiveUnarchivedAssets()` to exclude archived
  asset accounts from category pickers.
- **Save-Latency Profiling & Onboarding Tip (`TC-04-01`, `TC-04-02`, `TC-03-04`):** Added debug-only
  `AppLogger.d("SaveTiming", ...)` in `AddTransactionViewModel.saveIncome()` and a 50/30/20
  allocation tip in `OnboardingScreen`.

### Changed & Fixed

- **Statement Sandbox Redesign & PR #35 Review Hardening:** Bounded scrollable month filter sheet
  (`CR-15`), `selectedUncatCount` commit button and confirmation counts (`CR-17`), rule-editor
  session token guard (`CR-18`), transfer-ref-conflict review preservation (`CR-2`),
  proven-identity dedup gating (`CR-5`), direction-aware pending exclusion (`CR-6`), and
  `NonObservableLocale` lint fix in `LiquidationSimulatorScreen` (`CI-1`).
- **PR #31 / #33 / #34 Hardening (Statements, Portfolio, Tax, Backup, Security):**
    - Statement sandbox: date-range and account-scoped summaries/commits, uncategorized row
      handling, cross-account transfer peer consumption across rechecks, and paired duplicate-leg
      preservation (`StatementRuleAndDedupDelegate`, `StatementImportStateMapper`,
      `StatementLedgerCommitDelegate`).
    - Portfolio & trading: sheet-load request-ID cancellation and empty-sheet recovery in
      `ImportPortfolioScreen`, numeric holding-row rejection in `PortfolioHoldingsCsvParser`,
      8-decimal partial-close parity in `CloseSwingTradeScreen`/`SwingTradeLifecycleEngine`, and
      local calendar-day date picker conversions.
    - Tax & input parsing: European decimal-comma preservation in `NumericInputGrouping` and
      calculator entry boundaries, journal-aware brokerage/depreciation netting in
      `LedgerAnalyticsDao`/`TaxPnlFlowsViewModel`/`ExcelWorkbookGenerator`, and
      realized-vs-recurring
      charge separation in `TaxRegimesViewModel`.
    - Backup, archive & security: unique backup filenames and reservation cleanup in
      `DatabaseBackupEngine`, legacy snapshot pruning-status distinction in
      `BackupSqliteValidator`/`FiscalYearArchiveEngine`, cancellation-safe workspace folder rollback
      in `OnboardingNavGraph`, and fail-closed biometric credential launch error handling.
- **Deep Code Review Remediation (Phases 1-7, 44/44 Audit Findings Closed):**
    - Proportional cess split into `C5` (actual YTD income tax) and `C8` (capital gains tax gated by
      `applyCessToCapitalGains`) while preserving `C9`-`C14` references in `ExcelWorkbookGenerator`.
    - Backup/merge/CSV hardening: `BackupSqliteValidator` parity, `preserveSafetySnapshot` wipe,
      two-pass account hierarchy & journal link backfill, `"mc_"` temp prefix (`MAX_PATH`), and
      `isFinite()` guards across repositories, parsers, and ViewModels.
    - Atomicity & guards: `EnvelopeDao.replaceIncomeAllocations` &
      `createEnvelopeWithOpeningBalance`,
      `InvestmentRepository.updatePrice`/`updatePriceForSymbol`,
      `PersonalDebtLedgerDelegate.recoverBadDebt`,
      `LedgerViewModel` bulk `AtomicBoolean` guard, `InvestmentsAssetDelegate` decoupled optional
      depreciation reserve + `depreciationInFlight` guard, and `PERF-02` `.distinctUntilChanged()`.
    - Analytics & pre-launch polish: income-bearing health SR calculations, decoupled `StatsSplit` /
      `StatsTrends` flows, `REL-02` (fail-loud release keystore + lint gates), `LOG-01`
      (`AppLogger.d` + R8 `e(...)` strip), and `UX-01` (`TextOverflow.Ellipsis` +
      `heightIn(max = ...)`).
- **Income Reallocation (`TC-04-01`, `TC-04-09`):** Wired
  `AddTransactionViewModel.updateIncome(...)` to re-run `EnvelopeAllocationEngine` and replace
  allocations via `EnvelopeRepository.replaceIncomeAllocationsForJournal`.
- **Envelope Rules UX (`R11`, `TC-02-07`):** Added `envelopeId` preselection to
  `CreateEnvelopeRuleRoute` and one-shot auto-scroll to target category in `EnvelopeRulesScreen`.
- **Debts & Assets (`TC-05-02`, `TC-06-04`, `TC-05-06`):** Wired `LoanDetailScreen` **Pay EMI**
  button to `LoanTransactionRoute`, made disposed assets clickable to open read-only history with
  clearer disposal-loss notes, and removed unintended `Pay Bill` action from Cash & Banks cards.
- **Ledger, Tax, Dedup & UI Polish (`TC-02-01`, `TC-04-08`, `TC-08-02`):** Balanced
  `CategorizedAccountCard` excluded-NW row with `"Tracking only"` caption, switched Bulk Void icon
  to `Icons.Default.Refresh`, displayed uncapped `realizedEquityLtcg` on `TaxHarvestingCard`, and
  seeded `seenSandboxDupKeys` across non-batch rows in `StatementRuleAndDedupDelegate`.
- **Docs & QA Workbook:** Synced project documentation and `MoneyManager_Manual_QA_Test_Suite.xlsx`
  with all completed fixes.

## [2026-12-18]

### Fixed

- `ci`: Reordered `.github/workflows/ci.yml` so Gradle (`:app:lintDebug` and
  `:app:testDebugUnitTest`) runs before `scripts/audit_seeder_schema.py`, ensuring Room's generated
  `1.json` schema export exists on clean CI runners (`543f4c7`).

### Added & Changed

- **Statement Sandbox & Guided Triage:** Added multi-stage triage workflow, merchant pattern
  grouping, deduplication improvements, and sandbox rule execution (`3a7231d`).
- **Split Expense & P2P Lending:** Added split expense engine, P2P lending/borrowing auto-netting,
  and unified party ledger presentation (`3a7231d`).
- **Categories & Loans:** Added parent-child system category hierarchy handling and Flat-Rate loan
  amortization engine (`3a7231d`).

## [2026-12-13]

### Added & Changed

- **Statement Sandbox & Portability:** Introduced the Statement Sandbox ingestion engine, streaming
  Excel (`.xlsx`) workbook export, versioned `.db` merge/restore compatibility, and Room schema
  updates (`1421066`).
- **Code Cleanup:** Removed unused parameters and dependencies and standardized Compose UI modifier
  ordering (`bae5679`).

## [2026-12-11]

### Added

- **Calendar & Analytics:** Added calendar ledger view, dedicated Expense/Income analytics split,
  and GitHub Actions CI workflows (`b129d3e`).

## [2026-12-07]

### Changed

- **Architecture & Performance:** Modularized large ViewModels and UI components, optimized
  Compose/Room runtime performance, and synchronized project audit documentation (`1fae739`).

## [2026-11-30]

### Added

- **Tax, Portfolio & Backup:** Implemented the multi-jurisdiction tax engine, portfolio trading
  workflows, and cloud backup integration (`d303acb`).

## [2026-11-22]

### Added & Changed

- **Design & Domain Separation:** Introduced the Deep Petrol Material 3 theme redesign, Google Drive
  AES-256-GCM cloud backup, multi-jurisdiction tax engine foundations, and domain separation across
  reports and statements (`e480090`).

## [2026-11-17]

### Changed

- **Compose & Lint Optimization:** Cleaned up unused UI components, optimized Compose primitive
  state modeling, and configured Android Lint rules (`164479a`, `35b2175`).

## [2026-10-26]

### Added & Changed

- **Sliced StateFlow & Trading Engine:** Migrated ViewModels to sliced `StateFlow` architecture,
  added the portfolio trading engine, and enhanced the double-entry ledger (`6b6ff28`).

## [2026-10-22]

### Added

- **Initial Foundation:** Initial foundation for the offline-first Money Manager Android application
  with Jetpack Compose, Room SQLite, DataStore, and double-entry accounting (`5b6361f`).
