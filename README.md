# Money Manager

Offline-first, zero-telemetry personal finance and double-entry accounting application for Android
(`com.fidluc.moneymanager`), built with Jetpack Compose, Material Design 3, Room SQLite, and Jetpack
DataStore.

## Core Principles

- **100% Offline-First & Zero Telemetry:** All ledgers, budgets, valuations, tax calculations, and
  backups are stored locally in SQLite (`money_manager.db`) and Jetpack DataStore. There are no ads,
  no analytics SDKs, and no external market-data APIs. `INTERNET` and `ACCESS_NETWORK_STATE`
  permissions are declared solely for optional, user-initiated Google Drive backup and restore
  (AES-256-GCM encryption is supported on password-protected manual backups; scheduled auto-backups
  currently store unencrypted `.db` snapshots).
- **Modified Double-Entry Accounting Engine:** Every financial entry records balanced debit and
  credit legs across five accounting heads (`ASSET`, `LIABILITY`, `EQUITY`, `INCOME`, `EXPENSE`)
  with immutable audit history and void/reversal support.
- **Decoupled Virtual Envelope Budgeting:** Physical cash and bank liquidity is separated from
  virtual budget envelopes, supporting automated percentage or fixed-amount income allocation rules.
- **Bank-Grade Privacy & Security:** Biometric app lock on background resume via
  `ProcessLifecycleOwner`, `FLAG_SECURE` recents protection, and public privacy value scaling.
- **Performance & Memory Discipline:** Native SQLite aggregations (`COALESCE(SUM(...), 0.0)`), FTS5
  search, sliced `StateFlow` architecture (avoiding monolithic `combine` shims), and Material 3
  vector icons.

## Key Features

- **Daily Ledger & Calendar:** Fast Expense, Income, and Contra Transfer entry, split expense
  engine, calendar ledger view, multi-select bulk actions, recurring templates, and full-text
  search.
- **Accounts Hub:** Unified management for Cash, Bank Accounts, Credit Cards, Loans & Debt, P2P
  Lending/Borrowing (with auto-netting and unified party perspective), parent-child Category
  hierarchies, and Virtual Envelopes.
- **Wealth & Portfolio Hub:** Net Worth tracking, Shares/Equities (`LONG_TERM` vs `TRADING` intent),
  Fixed Income (FDs/Bonds), Precious Metals (Gold/Silver bullion), Capitalized Physical Assets with
  automated depreciation, Flat-Rate / Reducing-Balance loan amortization, formal loan obligations,
  portfolio CSV/Excel import, and a broker exit/liquidation simulator.
- **Statement Import & Sandbox:** On-device CSV, Excel (`.xlsx`), and PDF statement parsing
  (`sheetstream`, `pdftablestream`) with a guided triage workflow, merchant pattern grouping,
  same-day 1-to-1 duplicate detection (`CalendarDayDeduplicator`, including Sandbox-vs-Sandbox) and
  fuzzy matching (`FuzzyDuplicateMatcher`), and reusable classification rules.
- **Analytics & Tax Engine:** Interactive Vico charts, separated Expense/Income analytics,
  carry-over balance tracking, and a multi-jurisdiction tax calculation engine.
- **Data Portability & Backup:** Streaming `.xlsx` workbook export, optional AES-256 encrypted
  SQLite/JSON manual backups via Storage Access Framework (SAF), fiscal-year archiving, versioned
  database merge/restore, and optional daily local SAF folder and Google Drive `.db` auto-backup
  (5-day Drive retention; scheduled auto-backups currently run unencrypted).

## Tech Stack

- **Language & Build:** Kotlin `2.4.21`, Android Gradle Plugin `9.5.2`, `compileSdk = 37`,
  `targetSdk = 37`, `minSdk = 24`, JVM `11`
- **UI & Navigation:** Jetpack Compose (BOM `2026.09.00`), Material 3, Navigation Compose (`2.10.2`)
  with Kotlin Serialization, Vico Charts (`3.3.1`)
- **Persistence & Background Work:** Room (`2.8.5`, `version = 1`, `exportSchema = true`, KSP),
  Jetpack DataStore (`1.3.0`), WorkManager (`2.12.0`)
- **Security & Portability:** AndroidX Biometric, `ProcessLifecycleOwner`, `sheetstream`,
  `pdftablestream`, Google Drive API (optional backup)
- **Testing & Optimization:** JUnit 4, Robolectric (`4.18.1`), Espresso, Baseline Profiles,
  Macrobenchmark

## Build & Verification

### Gradle (Windows PowerShell)

```powershell
# Run Android Lint
.\gradlew.bat :app:lintDebug --no-configuration-cache

# Run Unit Tests (excludes slow 10k-row stress benchmarks by default)
.\gradlew.bat :app:testUitestUnitTest

# Run Unit Tests including stress benchmarks
.\gradlew.bat :app:testUitestUnitTest -PincludeStressTests=true

# Build Debug APK
.\gradlew.bat :app:assembleDebug
```

### Schema & Seeder Audits

Room's exported schema (`1.json`) is generated during Gradle KSP/build tasks and is excluded from
Git. Run Gradle lint/tests before running the Python audit scripts:

```powershell
python scripts/audit_seeder_schema.py
python scripts/verify_seeder_sql_parity.py
```

## Project Documentation

- [context.md](context.md) - Comprehensive architecture, domain model, and engineering rules
- [FEATURE_MAP.md](FEATURE_MAP.md) - Feature inventory and module mapping
- [DATABASE_DESIGN.md](DATABASE_DESIGN.md) - Room SQLite schema, indexes, and double-entry ledger
  design
- [UI_SCREEN_MAP.md](UI_SCREEN_MAP.md) - Navigation routes and screen hierarchy
- [MANUAL_QA_AND_UX_GUIDE.md](MANUAL_QA_AND_UX_GUIDE.md) - Manual QA checklist and UX verification
  guide
- [RELEASE_WORKFLOW_GUIDE.md](RELEASE_WORKFLOW_GUIDE.md) - Release signing and build workflow
- [GOOGLE_DRIVE_COMPLIANCE_AND_INTEGRATION_GUIDE.md](GOOGLE_DRIVE_COMPLIANCE_AND_INTEGRATION_GUIDE.md) -
  Google Drive OAuth and encrypted backup compliance
- [docs/features/](docs/features/) - Feature-specific design specifications
- [docs/guides/](docs/guides/) - Profiling and performance reports
