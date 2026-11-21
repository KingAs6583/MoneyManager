# Money Manager — Comprehensive Architecture, Context & Technical Reference

> **Document Purpose**: This file serves as the definitive source of truth and complete context for
> Money Manager. Any AI agent, developer, or chat session can read this document to immediately
> understand the entire project architecture, design decisions, database schema, domain models, and
> feature implementation roadmap without losing context.

---

## 1. Project Overview & Philosophy

**Money Manager** is an enterprise-grade, high-performance, 100% offline personal financial
management application engineered for Android using modern Jetpack Compose, Room SQLite, Jetpack
DataStore, and Material Design 3.

### Core Tenets:

1. **100% Offline, Zero Telemetry & Zero External APIs**:
    - The app has **NO** `android.permission.INTERNET`.
   - There are **NO external API calls or network requests** (no live stock market tickers, bullion
     feeds, NAV quotes, or currency conversion APIs), and **none are planned**.
   - All market valuations (`current_price`, `current_market_rate`, LTP) are stored locally as the
     **last entered value** manually set by the user, defaulting to the purchase / buy price upon
     creation.
   - Prices are **never `null`**; this guarantees that Net Worth, Portfolio Valuations, and native
     SQLite aggregate queries (`SUM(quantity * current_price)`) remain mathematically continuous,
     non-breaking, and instant at all times without network lag or missing data fallbacks.
    - All financial records, transactions, backups, and preferences reside solely on the user's
      local device.
    - Zero telemetry, zero third-party analytics, zero cloud dependencies, and bank-grade privacy.
2. **Modified Double-Entry Accounting Engine**:
    - Every transaction follows formal double-entry bookkeeping
      ($\sum \text{Debit} = \sum \text{Credit}$).
    - Front-end offers single-entry mobile speed (Expense, Income, Contra Transfer) while recording
      immutable, balanced multi-leg ledger records behind the scenes.
    - Audit integrity: No silent balance mutations; transactions can be reversed or voided with
      complete audit history.
3. **Decoupled Two-Layer Budgeting (Virtual Envelopes)**:
    - Physical cash/bank liquidity is completely decoupled from virtual budget envelopes (buckets).
    - Automated allocation rules (percentages or fixed amounts) distribute incoming income across
      virtual envelopes.
4. **Navigation & Screen Domain Separation**:
    - Bottom navigation separates daily transactional flow and accounts management from macro
      portfolio wealth:
      `[ Trans (Ledger) | Stats | Accounts | Portfolio | Settings ]`.
    - **Accounts Hub (`AccountsHubScreen.kt`)**: Dedicated operational center for account management
      (Cash, Banks,
      Credit Cards, Loans & Debt, and Investments & Other Accounts from the `accounts` chart of
      accounts, alongside
      Categories and Virtual Envelopes). Lists all account groups directly with individual balances
      and section totals,
      without duplicate net worth or liquid cash hero cards.
    - **Portfolio Hub (`InvestmentsScreen.kt`)**: Unified command center for macro wealth and
      capital:
      **Net Worth**, Shares/Securities, Precious Metals (Gold/Silver), Capitalized Assets, and the
      Debt/Loan Hub.
5. **Zero Popup Alert Dialog Rule**:
    - Zero jarring popup alert dialogs for creation or editing.
    - Creation and complex workflows use full-screen Compose routes (`AddTransactionRoute`,
      `CalculatorRoute`, `CreateAccountRoute`, `CreateTemplateRoute`, `DataPortabilityRoute`, etc.).
    - Quick confirmations and ephemeral views use fluid `ModalBottomSheet`.
6. **Performance & Memory Efficiency**:
    - Native SQLite aggregations and tuples (`COALESCE(SUM(...), 0.0)`) eliminate in-memory
      collection mapping and reduce Garbage Collection (GC) pressure.
    - Tabular lining figures (`fontFeatureSettings = "tnum"`) prevent number jumping across UI
      cards.
    - Material 3 vector icons exclusively in `core/ui/icons` — **zero text emojis** in UI or code.
7. **Pre-Release Database Policy**:
    - Room database version remains strictly at **`version = 1`** with zero migrations
      (`ALL_MIGRATIONS = arrayOf()`).
    - JVM toolchain is strictly locked to **`JavaVersion.VERSION_11`**.
8. **Sliced StateFlows & Zero Monolithic Combine Shims**:
    - Strictly no monolithic composite `val uiState = combine(...)` shims or 15+ field god objects.
    - ViewModels expose fine-grained, independent StateFlow slices (`headerUiState`, `kpiUiState`,
      `transactionsUiState`, etc.) sharing upstream streams via `shareIn` or private flows.
    - Inactive tabs/sheets in Compose have zero active subscribers, stopping Room database
      observation after 5 seconds via `WhileSubscribed(5000L)`.

---

## 2. Double-Entry Accounting Core & The 3 Golden Rules

The ledger maps the classical 3 Golden Rules of Accounting to 5 Modern Accounting Heads:

```
                       ┌─────────────────────────┐
                       │  5 Modern Heads (Ledger)│
                       └────────────┬────────────┘
         ┌──────────────────────────┼──────────────────────────┐
         ▼                          ▼                          ▼
┌──────────────────┐      ┌───────────────────┐      ┌──────────────────┐
│   Real Accounts  │      │ Personal Accounts │      │ Nominal Accounts │
│ (Tangible Assets)│      │(Persons/Entities) │      │ (Income & Expense│
├──────────────────┤      ├───────────────────┤      ├──────────────────┤
│• Cash in Hand    │      │• Money Lent (AR)  │      │• Salary / Incomes│
│• Bank Accounts   │      │  (Debit Receiver) │      │• Dividends / P&L │
│• Gold & Bullion  │      │• Money Borrowed   │      │• Groceries / Food│
│• Stocks & Units  │      │  (Credit Giver)   │      │• Asset Maint.    │
│• Physical Assets │      │• Capital Equity   │      │• Depreciation    │
│• Real Estate     │      │• Bank / CC Loans  │      │• Taxes & Sunk Fee│
└──────────────────┘      └───────────────────┘      └──────────────────┘
  Rule: Debit In /          Rule: Debit Receiver /     Rule: Debit Loss /
        Credit Out                Credit Giver               Credit Gain
```

### The 5 Account Heads:

1. **`ASSET`**: Resources owned and receivables. Normal balance = **Debit**.
    - Liquid: `BANK`, `CASH`.
    - Bullion / Commodities: `GOLD` (grams, purity 24K/22K/18K/Silver, buy rate, current market
      rate).
    - Investments: `BROKERAGE_EQUITY`, `MUTUAL_FUND`, `CRYPTO` (units, NAV, intent: `LONG_TERM` vs
      `TRADING`).
    - Physical Capital Assets: `PHYSICAL_ASSET` (laptops, vehicles, furniture capitalized with
      depreciation).
    - Lending to Others: `LENT_RECEIVABLE` (Debit Debtor Asset, Credit Bank). Net worth remains
      unchanged!
2. **`LIABILITY`**: Obligations owed. Normal balance = **Credit**.
    - Revolving Debt: `CREDIT_CARD`.
    - Structured Loans: `FORMAL_LOAN` (EMIs, home loans, car loans).
    - Money Borrowed from Others: `BORROWED_PAYABLE` (Debit Bank, Credit Creditor Liability).
3. **`EQUITY`**: Owner capital and net worth. Normal balance = **Credit**.
    - `CAPITAL` (base balance), `RETAINED_EARNINGS`.
4. **`INCOME`**: Revenue streams. Normal balance = **Credit**.
    - `SALARY`, `DIVIDENDS`, `INTEREST`, `CAPITAL_GAINS`, `RENTAL_INCOME`, `GIFT_INCOME`.
5. **`EXPENSE`**: Outflows, depreciation, and frictional costs. Normal balance = **Debit**.
    - `LIVING_EXPENSES` (Food, Utilities, Travel).
    - `ASSET_MAINTENANCE` (Vehicle service, hardware repair, insurance).
    - `DEPRECIATION_EXPENSE` (wear and tear).

### Mathematical Invariants:

$$\text{Assets} = \text{Liabilities} + \text{Equity} + (\text{Income} - \text{Expenses})$$
$$\text{Net Worth} = \text{Total Assets} - \text{Total Liabilities}$$

### Standard Transaction Ledger Operations:

| Action                         | Debit Leg                                                   | Credit Leg                     | Notes                                                |
|:-------------------------------|:------------------------------------------------------------|:-------------------------------|:-----------------------------------------------------|
| **Record Expense**             | Category (`EXPENSE`)                                        | Bank / Cash (`ASSET`)          | Envelopes deducted simultaneously                    |
| **Record Income**              | Bank Account (`ASSET`)                                      | Income Stream (`INCOME`)       | Triggers automated virtual envelope allocation rules |
| **Contra Account Transfer**    | Destination Account (`ASSET`)                               | Source Account (`ASSET`)       | Net worth remains strictly neutral                   |
| **Lending Money to Friend**    | Friend Receivable (`ASSET:AR`)                              | Bank Account (`ASSET`)         | Net worth unchanged; zero expense distortion         |
| **Friend Repays Partial Debt** | Bank Account (`ASSET`)                                      | Friend Receivable (`ASSET:AR`) | Cash restored; debt balance reduced                  |
| **Asset Maintenance & TCO**    | Asset Maintenance (`EXPENSE`)                               | Bank Account (`ASSET`)         | Linked to `linked_asset_id` on journal entry         |
| **The Gold Rule (Bullion)**    | Base Gold Asset (`ASSET:GOLD`) + Making Charges (`EXPENSE`) | Bank Account (`ASSET`)         | Sunk frictional costs split from real asset worth    |

---

## 3. Database Architecture (Room SQLite v1 - 17 Entities)

- **Database Class**: `MoneyManagerDatabase.kt` (Room SQLite `version = 1`, `exportSchema = true`)
- **Database File**: `money_manager.db`

### Entity Reference (17 Tables):

1. **`AccountEntity` (`accounts`)**:
    - Master chart of accounts for cash, banks, credit cards, loans, physical assets, and
      hierarchical category trees.
    - Fields: `id`, `parent_id`, `name`, `type` (`AccountType`), `sub_type` (`AccountSubType`),
      `currency`, `is_active`, `notes`, `credit_limit`, `billing_cycle_day`, `payment_due_day`,
      `include_in_net_worth`, `display_percentage`, `created_at`, `updated_at`.
    - Indices: `(type, is_active)`, `(parent_id)`.

2. **`JournalEntryEntity` (`journal_entries`)**:
    - Header audit log for every transaction event.
    - Fields: `id`, `timestamp`, `description`, `reference_no`, `source_type` (`MANUAL`,
      `CSV_IMPORT`, `RECURRING_RULE`, `DEPRECIATION`), `is_voided`, `reversal_of_id`,
      `import_batch_id`, `tax_amount`, `frictional_cost`, `linked_asset_id` (foreign key to
      `asset_holdings`), `created_at`.
    - Indices: `timestamp`, `linked_asset_id`, `import_batch_id`, `reversal_of_id`.

3. **`LedgerEntryEntity` (`ledger_entries`)**:
    - Atomic debit and credit legs enforcing double-entry balance
      ($\text{Debits} == \text{Credits}$).
    - Fields: `id`, `journal_id`, `account_id`, `amount`, `entry_type` (`DEBIT`, `CREDIT`),
      `currency`, `exchange_rate`, `notes`.
    - Indices: `(journal_id)`, `(account_id, journal_id)`, `(journal_id, entry_type)`.

4. **`EnvelopeEntity` (`envelopes`)**:
    - Virtual spending and reserve envelopes.
    - Fields: `id`, `name`, `color_hex`, `icon_name`, `target_monthly_budget`, `cap_amount`,
      `order_index`, `is_archived`, `created_at`.
    - Indices: `(name)`, `(order_index)`.

5. **`EnvelopeRuleEntity` (`envelope_rules`)**:
    - Automated formula or percentage allocation rules triggered on incoming salary/income.
    - Fields: `id`, `envelope_id`, `rule_type` (`PERCENTAGE`, `FIXED_AMOUNT`), `allocation_value`,
      `priority`, `spillover_envelope_id`, `is_active`.
    - Indices: `(envelope_id)`, `(spillover_envelope_id)`, `(is_active, priority)`.

6. **`EnvelopeTransactionEntity` (`envelope_transactions`)**:
    - Allocation and deduction ledger for virtual budget envelopes.
    - Fields: `id`, `envelope_id`, `journal_entry_id`, `amount`, `timestamp`, `notes`.

7. **`AssetHoldingEntity` (`asset_holdings`)**:
    - Capitalized physical assets, precious metals (Gold/Silver), and vehicles.
    - Fields: `id`, `account_id`, `asset_name`, `category` (`AssetCategory`), `purchase_date`,
      `purchase_cost`, `frictional_cost`, `salvage_value`, `useful_life_months`,
      `depreciation_method`, `quantity`, `unit`, `unit_price`, `current_market_rate`, `purity`,
      `status`, `reserve_envelope_id`, `include_in_net_worth`, `notes`.

8. **`DepreciationScheduleEntity` (`depreciation_schedules`)**:
    - Amortization wear-and-tear schedules (`STRAIGHT_LINE`, `REDUCING_BALANCE`).
    - Fields: `id`, `asset_id`, `period_index`, `period_timestamp`, `depreciation_amount`,
      `accumulated_depreciation`, `book_value`, `is_executed`, `executed_journal_id`.

9. **`InvestmentPositionEntity` (`investment_positions`)**:
    - Stocks, mutual funds, ETFs, and crypto with dual-intent tags (`LONG_TERM` vs `TRADING`).
   - Offline valuation policy: Does NOT poll external APIs. `current_price` holds the last entered
     market price (defaulting to purchase price, never `null`), allowing fast local SQLite
     aggregation (`SUM(quantity * current_price)`) and stable Net Worth calculation.

10. **`CorporateActionEntity` (`corporate_actions`)**:
    - Dividend logs, bonus shares, stock splits, and rights issues.

11. **`DebtLoanEntity` (`debt_loans`)**:
    - Personal lending and borrowing counterparty records linked to dedicated accounts.
    - Fields: `id`, `account_id`, `counterparty_name`, `debt_type` (`DebtType`), `principal_amount`,
      `interest_rate`, `startDate`, `dueDate`, `status`, `notes`.

12. **`ImportBatchEntity` (`import_batches`)**:
    - Statement import audit tracking (file name, checksum, rows parsed, rows imported).

13. **`TransactionFtsEntity` (`transactions_fts`)**:
    - SQLite FTS5 full-text search virtual table for instant keyword search.

14. **`RecurringTransactionEntity` (`recurring_transactions`)**:
    - Scheduled recurring tasks and bill reminders.

15. **`GoalEntity` (`financial_goals`)**:
    - Savings targets linked to virtual budget envelopes.

16. **`TransactionBookmarkEntity` (`transaction_bookmarks`)**:
    - Fast 1-tap entry bookmark templates (Realbyte pattern).
    - Fields: `id`, `title`, `amount`, `transaction_type` (`EXPENSE`, `INCOME`, `TRANSFER`),
      `from_account_id`, `to_account_id`, `envelope_id`, `notes`, `order_index`, `created_at`.

17. **`AccountFiscalSnapshotEntity` (`account_fiscal_snapshots`)**:
    - Fiscal year and period-end snapshot records for closing balances.
    - Fields: `account_id`, `fiscal_year`, `fy_start_timestamp`, `fy_end_timestamp`,
      `opening_balance`, `total_debit`, `total_credit`, `closing_balance`, `is_closed`,
      `last_recalculated_at`.

### Database Seeding (`DatabaseSeeder.kt`)

- **Atomic Transaction Enclosure**: All seed insertions are wrapped within `db.beginTransaction()`,
  `db.setTransactionSuccessful()`, and `try-finally { db.endTransaction() }`.
- **3-Month Continuous Dataset**:
    - **M-2 (60–90 days ago)**: Opening balances migration, baseline salary, and initial envelope
      allocations.
    - **M-1 (30–60 days ago)**: Full month cycle: salary, rent, gold bullion capitalized with
      frictional split (The Gold Rule), MacBook Pro capitalized with Period 1 depreciation executed,
      settled loan with Vikram Singh.
    - **M-0 (Last 30 days & Current Month)**: Dense day-to-day entries (salary 50/25/15/10
      auto-split, ATM contra entry, credit card auto-debit, Honda City service, corporate dividend
      credit, partial loan repayment, voided duplicate entry, daily groceries/espresso/metro).
- **Edge Cases Tested**:
    1. *High Credit Card Utilization (>80%)*: OneCard Metal has ₹42,000 balance against ₹50,000
       credit limit (84% utilization) to trigger credit warnings.
    2. *Pending Depreciation Review*: Period 2 of MacBook schedule is ready for 1-tap review &
       execution in the Investments Overview tab.
    3. *Overdue Personal Debt*: Sneha Patel loan due 2 days ago triggers the overdue chip in the
       Debts Hub.
    4. *Settled Debt*: Vikram Singh loan marked `SETTLED`.
    5. *Voided Entry*: Dimmed/strikethrough demonstration in Ledger.
    6. *Stealth Account*: Fixed deposit with `display_percentage = 80.0`.
    7. *Net-Worth Excluded Asset*: Honda City with `include_in_net_worth = 0`.
- **Double-Entry Parity**: Strictly balanced debits and credits across all 30 journal entries, with
  all monetary amounts formatted in clean multiples of 10.

---

## 4. Repositories, DAOs & AppContainer

All repositories are lazily instantiated in `MoneyManagerApplication` via the `AppContainer` DI
contract:

| Repository                           | DAO Dependencies                         | Key Responsibilities                                                                                                                                                                     |
|:-------------------------------------|:-----------------------------------------|:-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| **`AccountRepository`**              | `AccountDao`                             | Chart of accounts, hierarchical category tree, net worth stream, native balance tuples, credit card utilization metrics.                                                                 |
| **`TransactionRepository`**          | `LedgerDao`                              | Atomic `recordExpense` (with tax/making charges/linked asset), `recordIncome`, `recordTransfer`, `voidTransaction`, date-range queries, category spending, daily cash flows.             |
| **`EnvelopeRepository`**             | `EnvelopeDao`                            | Envelope CRUD, virtual funding, auto-allocation income pipeline, inter-envelope transfers.                                                                                               |
| **`AssetRepository`**                | `AssetDao`                               | Physical asset capitalization, gold purity, lifetime maintenance TCO, depreciation runs.                                                                                                 |
| **`DebtLoanRepository`**             | `DebtLoanDao`, `AccountDao`, `LedgerDao` | Personal loans, auto-provisioned counterparty accounts, 1-tap partial repayments with double-entry legs.                                                                                 |
| **`InvestmentRepository`**           | `InvestmentDao`                          | Investment positions, dual-intent tracking, dividends, and corporate actions.                                                                                                            |
| **`RecurringTransactionRepository`** | `RecurringTransactionDao`                | Scheduled rules, upcoming payment reminders, auto-execute advancement.                                                                                                                   |
| **`GoalRepository`**                 | `GoalDao`                                | Target savings goals, progress tracking, envelope synchronization.                                                                                                                       |
| **`TransactionBookmarkRepository`**  | `TransactionBookmarkDao`, `LedgerDao`    | 1-tap booking templates, drag-free reordering, instant double-entry execution.                                                                                                           |
| **`DataPortabilityRepository`**      | All Room DAOs                            | Formal CSV reports (P&L, Balance Sheet, Ledger Log), full AES-256 SQLite snapshots, quick rolling backups, SAF export/restore, SQLite ATTACH merge, streaming bank statement CSV parser. |

---

## 5. Completed Feature Modules (Phases 1 to 5)

### Phase 1: Core Navigation & Clean Architecture

- **Home is Ledger**: `LedgerRoute` is the primary `startDestination`.
- **Bottom Navigation Structure**: `[ Trans (Ledger) | Stats | Accounts | Portfolio | Settings ]`.
- **Net Worth Command Center**: Consolidated inside Portfolio (`InvestmentsScreen.kt`) with
  visual eye mask toggle (`NORMAL` ↔ `MASKED`), while Accounts (`AccountsHubScreen.kt`) directly
  lists all
  chart of accounts groups (Cash & Banks, Credit Cards, Loans & Debt, and Investments & Other
  Accounts).
- **Dedicated Full-Screen Calculator Route**: `CalculatorScreen.kt` handles calculations without
  keyboard jumps.

### Phase 2: Double-Entry UI & Visual Distinction

- **Color-Coded Transaction Cards**: Green `+₹` for Income, Red `-₹` for Expense, Blue `₹` for
  Contra Transfer.
- **Card Expansion**: Tap anywhere on a card to expand and inspect balanced debit/credit legs.
- **Leg Account Name Mapping**: Replaces raw IDs with human-readable account names (`"HDFC Bank"`,
  `"Rahul Sharma"`).

### Phase 3: Assets, Gold & Lifetime TCO

- **Asset Maintenance & Lifetime TCO Linking**: `linked_asset_id` foreign key on `journal_entries`
  computes total lifetime cost of ownership.
- **Capitalized Asset UX & Maintenance Logging**: Capitalized asset cards
  (`CapitalizedAssetCard.kt`)
  feature chevron indicators navigating to the full depreciation schedule and valuation history
  (`AssetHistoryScreen.kt`), alongside an explicit `+ Repair / Service` button that pre-fills
  `linked_asset_id`
  for instant maintenance expense recording.
- **Gold & Bullion Module**: Tracks karat purity (24K, 22K, 18K, Silver), grams, and applies The
  Gold Rule to split sunk making charges from realizable bullion value.
- **Personal Lending & Borrowing Hub (`DebtLoanScreen.kt`)**: Dedicated Lent (AR) and Borrowed (AP)
  management with 1-tap partial repayment that generates balanced double-entry legs without net
  worth distortion.

### Phase 4: Fast Views & Templates (Realbyte Competitive Features)

- **Dual View on Ledger**: Segmented toggle between daily activity stream and 7-column calendar
  month grid with color-coded cash flow indicator dots.
- **Transaction Bookmarks & 1-Tap Entry Templates (`SavedTemplatesScreen.kt`)**: Quick chips on
  `AddTransactionScreen.kt` and dedicated management view for 1-tap booking with double-entry
  confirmation.
- **Month-over-Month Analytics & Trend Badges (`TrendsTabContent.kt`)**: KPI delta % badges, Top 5
  Expense Categories dual horizontal comparison bars, Savings Rate supporting negative deficits, and
  conditional Credit Card Utilization meter.

### Phase 5: Offline Data Portability, Reports & Statement Ingestion

- **Formal Financial CSV Reports**:
    - **Profit & Loss Statement (P&L)**: Itemized Revenues, Itemized Expenses (including Asset
      Maintenance & Sunk Gold Frictional costs), Net Operating Surplus/Deficit, and Savings Rate.
    - **Balance Sheet Snapshot**: Formal accounting balance sheet
      matching $\text{Assets} - \text{Liabilities} = \text{Net Worth}$.
    - **Detailed Ledger Audit Log**: Line-by-line audit rows with complete legs, references, and
      notes.
    - **Configurable Fiscal Year Scoping**: Supports `April 1st` (India/UK) and `January 1st`
      (Calendar/US) presets alongside `This Month`, `Last Month`, and `Custom Range`.
- **Full SQLite Database Backup & Restore**:
    - Complete loss-free AES-256-GCM encrypted and unencrypted SQLite database snapshots via Android
      Storage Access Framework (SAF).
    - **Dual Restore Flow**: Full Restore (with automatic safety rollback snapshot) vs Smart Merge &
      Append Records (diffs accounts and deduplicates transactions using SQLite with zero app
      restart).
- **Bank Statement CSV Ingestion Wizard**:
    - 100% on-device streaming parser (`BufferedReader.lineSequence()`) with SHA-256 fingerprint
      deduplication.
    - 3-step wizard: Pick Account & CSV $\rightarrow$ Confirm Column Mapping, Date Format & Fallback
      Category $\rightarrow$ Dry-run preview summary & atomic commit.

### Phase 6: Sliced StateFlow Architecture & Complete Elimination of Backward-Compatibility Shims

- **Elimination of God Objects**: Purged all monolithic, multi-concern `UiState` classes
  (`AccountDetailUiState`, `DashboardUiState`, `SettingsUiState`, `LedgerUiState`,
  `DebtLoanUiState`, `CategoryDetailUiState`, `DataPortabilityUiState`, and `InvestmentsUiState`).
- **Elimination of Composite Shims**: Banned composite `val uiState = combine(...)` shims.
  ViewModels expose isolated StateFlow slices (`headerUiState`, `kpiUiState`, `lentTabUiState`,
  etc.) sharing common debounced/upstream flows via `shareIn` or private flows.
- **Zero Inactive Tab Leaks**: Inactive tabs in `HorizontalPager` or bottom sheets have zero active
  subscribers. Room query observation halts 5 seconds after tab departure via
  `WhileSubscribed(5000L)`, eliminating root-level recomposition cascades and unnecessary database
  queries.

### Phase 7: Unified Framing Architecture (AppScreenContainer) & Elimination of Nested SubcomposeLayouts

- **Zero Nested Scaffold Overhead**: Completely eliminated the nested `Scaffold` inside `Scaffold`
  anti-pattern across all top-level destinations and full-screen drilldown routes.
- **Single Inset Boundary at Root**: Root `Scaffold` in `App.kt` is set to
  `contentWindowInsets = WindowInsets(0, 0, 0, 0)` with `innerPadding` passed to destinations,
  preventing double status bar insets and layout thrashing on budget hardware.
- **Universal Framing Wrapper (`AppScreenContainer.kt`)**:
    - **Top-Level Tabs (`isStandalone = false`)**: Pure zero-overhead `Box`/`Column` layout sharing
      root bottom navigation. Anchors FAB cleanly at `Alignment.BottomEnd` with
      `bottom = contentPadding.calculateBottomPadding() + 16.dp` and SnackbarHost at
      `Alignment.BottomCenter`.
    - **Drilldown Screens (`isStandalone = true`)**: Dedicated `Scaffold` instance hosting isolated
      `topBar`, `bottomBar`, and `snackbarHostState` when root bottom navigation is not visible.
- **Complete Screen Migration Across All Feature Groups**:
    - **Top-Level Tabs**: `LedgerScreen.kt`, `StatsScreen.kt`, `AccountsHubScreen.kt`,
      `InvestmentsScreen.kt`, `SettingsScreen.kt`, `EnvelopesScreen.kt`.
    - **Group 1 (Daily Transactions & Cash Flow)**: `LedgerScreen.kt`, `TransactionDetailScreen.kt`,
      `SavedTemplatesScreen.kt`, `CreateTemplateScreen.kt`, `ScheduledRulesScreen.kt`,
      `CreateRecurringTransactionScreen.kt`, `CalculatorScreen.kt`, `AddTransactionScreen.kt`.
    - **Group 2 (Accounts & Category Trees)**: `AccountDetailScreen.kt`, `CategoryDetailScreen.kt`,
      `CreateAccountScreen.kt`, `CreateCategoryScreen.kt`. Includes `accountMap` fix in
      `AccountDetailViewModel.kt` to resolve gray transfer semantic rendering.
    - **Group 3 (Portfolio, Wealth & Liabilities)**: `AddSecurityPositionScreen.kt`,
      `AddCapitalizedAssetScreen.kt`, `DebtLoanScreen.kt`.
    - **Group 4 (Virtual Budget Envelopes)**: `EnvelopeDetailScreen.kt`, `CreateEnvelopeScreen.kt`,
      `EnvelopeRulesScreen.kt`, `CreateEnvelopeRuleScreen.kt`, `CreateGoalScreen.kt`.

### Phase 8: Centralized App Control, Dynamic Fiscal Year Context & Dual-Scale Number Formatting (CompositionLocal)

- **Single Source of Truth in DataStore (`AppSettingsDataStore.kt`)**:
    - Persists `number_scale_system` (`NumberScaleSystem.INDIAN` vs
      `NumberScaleSystem.INTERNATIONAL`),
      `compact_card_numbers` (`Boolean`), and `fiscal_year_start_month`
      (`FiscalYearStartMonth.APRIL`,
      `JANUARY`, `JULY`, `OCTOBER`).
- **Unified Formatting Engine (`FinancialPrivacyFormatter.kt`)**:
    - **Indian Scaling (`10k`, `1.50L`, `2.40Cr`) vs International Scaling (`10k`, `1.50M`,
      `2.40B`)**:
      Automatically applied based on the user's active `NumberScaleSystem`.
    - **Dual Presentation API**:
        - `formatOverview(amount)`: Formats with compact scale (`1.50L` / `1.50M`) when
          `compactCardNumbers = true` on summary & dashboard cards, eliminating horizontal overflow.
        - `formatExact(amount)` / `format(amount)`: Preserves full double-entry ledger precision
          (`₹1,50,000.00`) across all drilldown streams, transaction tables, and detail screens.
- **Dynamic Fiscal Year Engine (`FiscalYearContext.kt`)**:
    - High-performance, zero-overhead date math via standard `java.util.Calendar` (compatible across
      all
      API levels without desugaring overhead).
    - Exposes `getFiscalYearLabel()`, `getFiscalYearRange()`, `getQuarter()`, and
      `getFiscalYearPeriodDescription()`.
    - Automatically drives [
      `StatsScreen.kt`](file:///D:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/analytics/StatsScreen.kt)
      filter chips (`FY 2026-27` vs `FY 2026`) and accounting boundaries without hardcoded dates.
- **Root CompositionLocal Providers (`Theme.kt` & `App.kt`)**:
    - `LocalFinancialPrivacyFormatter` & `LocalFinancialFormatter`: Injected globally at the root
      theme.
    - `LocalFiscalYearContext`: Provides instantaneous fiscal year ranges and labels to any
      composable.
    - Zero prop-drilling or ViewModel boilerplate across nested screens.
- **Modern Interactive Settings UX (`SettingsScreen.kt`)**:
    - Reorganized into clear domain groups: **Financial & Number Formatting**, **Appearance &
      Privacy**, **Management**, and **System & Support**.
    - Integrated clean `OptionSelectionSheet` pickers for **Base Currency**, **Number Scale
      System**,
      and **Fiscal Year Start Month** with live active-period preview badges.

### Phase 9: Domain Separation & Remediation of Reports, Statements & Encrypted Portability

- **Separation of Concerns**: Deconstructed monolithic `DataPortabilityViewModel` (992 lines) and
  composite screen into 3 clean, independent domain modules:
    - **Financial Reports & Tax Statements (`feature/reports`)**: P&L, Balance Sheet, Trial Balance,
      Cash Flow, Tax Schedule PDF/CSV export. Navigable directly from Analytics (`StatsScreen.kt`
      TopBar) and Settings. Features interactive Material 3 `DateRangePicker` modal for custom
      scoping periods.
    - **Bank Statement Ingestion (`feature/statements`)**: CSV/OFX/QIF bank statement parsing,
      column auto-mapping with interactive manual dropdown overrides, SHA-256 fingerprint
      deduplication, and atomic double-entry batch import. Modularized into 3 distinct step
      components (`StatementTargetFileStep`, `StatementColumnMappingStep`,
      `StatementPreviewCommitStep`). Navigable from Ledger (`LedgerScreen.kt`), Account Detail
      (`AccountDetailScreen.kt`), and Settings with prefilled `targetAccountId`.
    - **Data Portability & Encrypted Cloud Backup (`feature/portability`)**: Streamlined to strictly
      handle AES-256-GCM database backups, Google Drive auto-sync, SAF snapshot export/restore, and
      SQLite vacuum/defrag. Cloud sync is cleanly delegated to `GoogleDriveSyncCoordinator.kt`.
      Modularized into standalone cards (`VaultOverviewCard`, `QuickBackupCard`,
      `LocalBackupsListCard`, `ExternalFileBackupCard`, `GoogleDriveBackupCard`).
- **Anti-God Object & File Size Guardrail**: Every single file strictly capped under 300-350 lines;
  single-responsibility ViewModels exposing sliced, lifecycle-bound StateFlows
  (`WhileSubscribed(5000L)`).
- **Stream I/O & Memory Safety**: Line-by-line buffered stream parsing (`BufferedReader.useLines`),
  eliminating giant heap allocations. Reusable date formatters pre-instantiated per parse run,
  achieving zero allocations in hot row loops.
- **Security Hardening**: Formula injection sanitization (stripping leading `=`, `+`, `-`, `@`) on
  imported statements; cryptographic keys and cloud tokens isolated strictly to portability.

---

## 6. Security, Biometrics & Privacy

- **Biometric Security Engine**:
    - `BiometricAuthManager`: Wraps `androidx.biometric.BiometricPrompt`
      (`BIOMETRIC_STRONG or DEVICE_CREDENTIAL`).
    - `BiometricSecurityManager`: Lifecycle lock enforcement via `ProcessLifecycleOwner` on app
      launch or resume.
- **Visual Privacy**:
    - `FLAG_SECURE`: Prevents recents screen caching and screenshots when enabled.
    - Public Privacy Scaler: Supports `1x (Normal)`, `10x Scale`, `100x Scale`, and `••• Masked` via
      Compose `CompositionLocal`.

---

## 7. App Package Structure

```
com.fidluc.moneymanager/
├── MoneyManagerApplication.kt         # AppContainer interface & Application implementation
├── MainActivity.kt                    # Single activity host with root Compose navigation
├── ViewModelFactory.kt                # Custom factory helpers
├── core/
│   ├── data/portability/              # DataPortabilityModels, CsvReportGenerator, BankStatementParser
│   ├── datastore/                     # AppSettingsDataStore & AppConfigDataStore
│   ├── security/                      # BiometricAuthManager & BiometricSecurityManager
│   ├── utils/                         # ModifierExtensions.kt, FinancialMathUtils
│   └── ui/
│       ├── icons/                     # Kotlin ImageVector custom icons (Zero emojis)
│       └── privacy/                   # PrivacyScalerMode & LocalPrivacyScaler
├── data/
│   ├── database/
│   │   ├── MoneyManagerDatabase.kt    # Room Database declaration (17 entities, v1)
│   │   ├── DatabaseSeeder.kt          # Atomic SQLite seeder (3-month continuous dataset & edge cases)
│   │   ├── converter/                 # RoomTypeConverters for all financial enums
│   │   ├── dao/                       # 11 DAOs: Account, AccountFiscalSnapshot, Ledger, Envelope, etc.
│   │   ├── entity/                    # 17 Room Entities
│   │   ├── migration/                 # DatabaseMigrations (DDL only)
│   │   └── model/                     # Enums, Tuples, Relations (JournalWithLegs, etc.)
│   └── repository/                    # 10 Clean Repositories (DataPortabilityRepository, etc.)
├── feature/
│   ├── accounts/                      # AccountsHubScreen (Asset Hub), AccountDetail, CategoryDetail, CreateAccount
│   ├── analytics/                     # StatsScreen (KPI, Monthly Chart, Net Worth, Category Breakdown)
│   ├── calculator/                    # Full-Screen Calculator & Keypad
│   ├── debts/                         # Personal Lending & Borrowing Hub (DebtLoanScreen)
│   ├── envelopes/                     # Virtual Envelopes, Goals, Rules, MoM Trends
│   ├── investments/                   # Securities, Bullion, Capital Assets, Portfolio (InvestmentsScreen)
│   ├── ledger/                        # LedgerScreen (Daily ↔ Calendar), AddTransactionScreen, Detail
│   ├── onboarding/                    # Multi-step first-run walkthrough
│   ├── portability/                   # DataPortabilityScreen & DataPortabilityViewModel (Encrypted Backup & Cloud Sync)
│   ├── reports/                       # FinancialReportsScreen & FinancialReportsViewModel (P&L, Balance Sheet, Tax PDF/CSV)
│   ├── settings/                      # Preferences, Biometrics, Fiscal Year & Hub Links
│   ├── statements/                    # StatementImportScreen & StatementImportViewModel (Stream-based CSV/OFX Ingestion)
│   └── templates/                     # SavedTemplatesScreen & CreateTemplateScreen
└── ui/
    ├── navigation/                    # Type-Safe Compose Navigation (AppRoutes.kt & AppBottomNavBar.kt)
    ├── security/                      # BiometricLockOverlay
    └── theme/                         # Material 3 Color Schemes, Typography & FinancialColors
```

---

## 8. Development Rules & Invariants for Future Work

1. **Strict 100% Offline & Zero External APIs Policy**: Never request internet permissions, add
   network libraries, or integrate live web pricing feeds. All market valuations (`current_price`,
   `current_market_rate`, LTP) are strictly local last-entered values set manually by the user
   (defaulting to purchase cost basis, never `null`), ensuring zero network dependencies and
   continuous
   mathematical integrity.
2. **Zero Destructive Migrations**: The database remains at `version = 1` during pre-release
   development.
3. **Double-Entry Equilibrium**: Every journal write must have equal debit and credit sums within
   0.0001 precision.
4. **No Popup Alert Dialogs**: Use full-screen routes for create/edit operations and
   `ModalBottomSheet` for quick views.
5. **Zero Emojis**: Use clean Material 3 vector icons from `core/ui/icons` or standard Material
   icons.
6. **JVM Compatibility**: All Kotlin code and dependencies must compile cleanly on
   `JavaVersion.VERSION_11`.
7. **No Monolithic Combine Shims or God Objects**: Strictly adhere to `VIEWMODEL_COMBINE_RULES.md`.
   Never introduce a monolithic composite `val uiState = combine(...)` shim or a multi-concern god
   object data class for backwards compatibility. ViewModels must expose sliced StateFlows and
   screens must collect slices locally where needed.
8. **Atomic Database Operations & Seeding**: All database seed scripts, bulk mutations, or
   multi-statement migrations must run within explicit SQLite transactions (`beginTransaction` /
   `endTransaction`).
9. **Universal Screen Framing & Zero Nested Scaffolds**: Always wrap screen layout trees with
   `AppScreenContainer`. Top-level bottom navigation tabs must use
   `AppScreenContainer(isStandalone = false)`
   to share the root Scaffold with zero nested measurement overhead. Standalone full-screen
   drilldown routes
   must use `AppScreenContainer(isStandalone = true)`. Lazy lists inside screens with a FAB must
   supply
   `contentPadding = PaddingValues(bottom = 80.dp)` to prevent obscured content.
10. **Centralized Financial Formatting & Fiscal Context**: Never hardcode currency symbols, number
    formats,
    or fiscal year string labels in UI composables. Always read
    `LocalFinancialPrivacyFormatter.current`
    (`formatOverview()` for cards/dashboards, `formatExact()` for ledgers/drilldowns) and
    `LocalFiscalYearContext.current` for active fiscal year period labels and date boundary
    calculations.
11. **Zero-Clip Amount Protection & Row Overflow Invariant**: In financial row items (e.g.,
    `FinancialListItem`, `StandardTransactionCard`, `CategorizedAccountCard`,
    `CollapsibleCategoryCard`,
    `TemplateItemCard`, `ScheduledRuleCard`), the left text block (titles, account names, routing
    paths)
    must be constrained with `Modifier.weight(1f, fill = false)` and dynamic `maxLines` controlled
    by the
    user setting `wrapListItemText` (1 line with `overflow = TextOverflow.Ellipsis` when OFF, up to
    3 wrapped lines
    when ON). The amount text on the right must never carry weight, must specify
    `maxLines = 1, softWrap = false`,
    and must use tabular figures (`fontFeatureSettings = "tnum"`). List row amounts must invoke
    `formatOverview()`
    (compacted to `10k`, `1.50L` based on the Settings toggle), while drilldown detail screens and
    bottom sheets
    must call `formatExact()` to present unscaled ledger precision.
12. **Scroll Performance & Compose Stability Invariant**:
    - Data models and SQLite query tuples consumed in Compose lists (`AccountTreeNode`,
      `JournalWithLegs`,
      `AccountBalanceTuple`, `EnvelopeBalanceTuple`) must be annotated with `@Immutable` so Compose
      skips
      unchanged cards during flings.
    - Date formatting (`DateUtils.formatDate`, `DateUtils.parseDate`) must use thread-local cached
      `SimpleDateFormat` instances to eliminate GC heap allocation overhead during scrolling.
    - Intermediate row calculations (debit/credit leg filtering, routing strings, stealth
      calculations) must
      be cached with `remember(transaction, ...)` to eliminate CPU work during layout passes.
    - Overflow action menus (`DropdownMenu`) on list cards must be conditionally composed only when
      active (`if (menuExpanded)`), preventing dozens of idle popup scopes from being tracked in
      memory.
    - Section header aggregate metrics (e.g. `totalCash`, `totalDebt`, `totalLoans`) must be
      pre-calculated
      in the ViewModel on `Dispatchers.Default`, never recalculated inside `LazyColumn` composition
      passes.
13. **Accounts Hub vs Macro Portfolio Separation Invariant**:
    - The `Accounts` tab displays all entities in the `accounts` chart of accounts table (Cash,
      Bank, Credit Cards,
      Loans & Debt, and Investments & Other Accounts), each showing individual balances and section
      totals directly
      without any duplicate top hero cards.
    - `observeTotalLiquidCash()` in `AccountDao` filters strictly by `sub_type IN ('CASH', 'BANK')`
      and never includes
      `BROKERAGE` or investment accounts, preventing securities balances from bleeding into daily
      spending liquidity.
    - `Net Worth`, macro wealth KPI cards, securities/shares, bullion, physical capitalized assets,
      and personal debt/loan
      registries belong to the `Portfolio` hub (`InvestmentsScreen.kt`).
14. **Hardware, CPU Cache Line Packing & Compact String Policy**:
    - All high-frequency domain models and tuples must align with 64-byte L1 ARM cache lines (fields
      ordered by decreasing
      primitive size: `Long`/`Double` -> `Int`/`Float` -> `Short`/`Char` -> `Byte`/`Boolean` ->
      References).
    - Strictly avoid nullable primitives (`Double?`, `Long?`) in list cards and aggregation
      pipelines to eliminate boxing/unboxing
      and pointer-chasing heap allocations.
    - Compact Strings policy: all UI labels, messages, and constants must strictly use standard
      Latin-1 ASCII (1 byte per char,
      `coder = 0`). Emojis are strictly banned from UI strings and code constants because they force
      UTF-16 (`coder = 1`, 2 bytes
      per char) across the entire string, trigger 4-byte surrogate pairs, and incur Android
      `NotoColorEmoji` GPU glyph caching overhead.
15. **Ledger Immutability, Void Guard & Envelope Reconciliation**:
    - Voiding a transaction in `LedgerDao` is strictly idempotent and protected: attempting to void
      an already-voided transaction
      or voiding a reversal transaction throws an immediate `IllegalStateException`.
    - Every transaction card and drill-down screen requires explicit user confirmation before
      executing a Void or Delete operation.
    - Virtual envelopes feature two distinct operational modes: Sinking Funds
      (`RolloverMode.ACCUMULATE`, indefinitely carries balance
      forward) and Monthly Resets (`RolloverMode.SWEEP_TO_POOL`). Over-allocated pool warnings alert
      the user when total allocated
      exceeds liquid cash. One-tap deficit coverage is hosted inside the full `EnvelopeDetailScreen`
      with pre-filled deficit amounts
      to keep the primary tab list fast, minimal, and focused.
16. **Anti-God Object, Domain Separation & Stream Parsing Invariant**:
    - Every source file must strictly remain under 300-350 lines. ViewModels must have a single
      clear domain responsibility.
    - Financial Reports, Bank Statement Ingestion, and System Data Portability/Backup must remain
      strictly decoupled across distinct feature packages (`feature/reports`, `feature/statements`,
      `feature/portability`).
    - File ingestion (CSV/OFX) must always use line-by-line streaming (`BufferedReader.useLines` /
      `lineSequence()`) and limit file sizes (<15MB) to prevent heap spikes and GC stalls.
    - All external text descriptions from statement files must be sanitized of formula triggers
      (`=`, `+`, `-`, `@`) prior to database insertion.
    - Exported PDF documents must be generated to cache files deterministically and shared via
      `FileProvider` with native `PdfDocument` page recycling.



