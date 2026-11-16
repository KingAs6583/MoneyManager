# Money Manager: Feature-to-File Architecture & Codebase Map

> **ATTENTION AI AGENTS & DEVELOPERS:**  
> **STOP! DO NOT run full-repository codebase searches, recursive greps, or broad globs.**  
> Everything you need to locate, understand, and modify features in this codebase is cataloged in
> this document. Find the financial domain you are tasked with below to get the exact file paths,
> Composables, ViewModels, Repositories, Domain Engines, Room DAOs, Entities, CompositionLocals, and
> Navigation Routes.

---

## Table of Contents

1. [Architectural Overview & Layering Flow](#1-architectural-overview--layering-flow)
2. [Feature Domain 1: Assets (Physical Capital Assets & Depreciation)](#2-feature-domain-1-assets-physical-capital-assets--depreciation)
3. [Feature Domain 2: Liabilities (Credit Cards, Loans & Overdrafts)](#3-feature-domain-2-liabilities-credit-cards-loans--overdrafts)
4. [Feature Domain 3: Debts & Borrowing (Friend Loans & Counterparty IOUs)](#4-feature-domain-3-debts--borrowing-friend-loans--counterparty-ious)
5. [Feature Domain 4: Income & Expenses (Transactions Ledger, Categories & Templates)](#5-feature-domain-4-income--expenses-transactions-ledger-categories--templates)
6. [Feature Domain 5: Investments & Portfolio (Equities, Mutual Funds, Fixed Income, Bullion & P&L)](#6-feature-domain-5-investments--portfolio-equities-mutual-funds-fixed-income-bullion--pl)
7. [Feature Domain 6: Virtual Envelopes & Budgeting (Two-Layer Allocation, Rules & Goals)](#7-feature-domain-6-virtual-envelopes--budgeting-two-layer-allocation-rules--goals)
8. [Feature Domain 7: Analytics & Reporting (Stats, Central Charting & Fiscal Year Analytics)](#8-feature-domain-7-analytics--reporting-stats-central-charting--fiscal-year-analytics)
9. [Feature Domain 8: Data Portability & Backup (Bank Statement Parsing & SQLite Backup)](#9-feature-domain-8-data-portability--backup-bank-statement-parsing--sqlite-backup)
10. [Feature Domain 9: Taxation & Annual Profit/Loss (Capital Gains, Regime Comparison & Advance Tax)](#10-feature-domain-9-taxation--annual-profitloss-capital-gains-regime-comparison--advance-tax)
11. [Feature Domain 10: Milestones, Achievements & Gamification (Streaks, Badges & Test Lab)](#11-feature-domain-10-milestones-achievements--gamification-streaks-badges--test-lab)
12. [Feature Domain 11: Core Framework, Security, Settings & Shared Infrastructure](#12-feature-domain-11-core-framework-security-settings--shared-infrastructure)
13. [Master Quick-Reference Lookup Matrix](#13-master-quick-reference-lookup-matrix)
14. [AI Agent & Developer Decision Guide (Where to Start)](#14-ai-agent--developer-decision-guide-where-to-start)

---

## 1. Architectural Overview & Layering Flow

Money Manager is built strictly following offline-first, modified double-entry accounting with
Unidirectional Data Flow (UDF), Single Root Scaffold, Modular Type-Safe Jetpack Compose Navigation
Graphs, Zero-GC Domain Engines, and Centralized `CompositionLocalProvider` Settings.

```mermaid
graph TD
    subgraph Presentation ["Presentation Layer (Jetpack Compose UI)"]
        APP["App.kt (Root Scaffold & NavHost)"]
        NAV["Modular NavGraphBuilder Extensions\n(ui/navigation/graphs/*NavGraph.kt)"]
        UI["Feature Screen Shells\n(feature/*Screen.kt)"]
        COMPS["Extracted Sub-Components\n(feature/*/components/*.kt)"]
        CL["Centralized CompositionLocals\n(LocalSettingsActions, LocalUiPreferences,\nLocalFinancialPrivacyFormatter, LocalDateFormat)"]
        
        APP --> NAV
        NAV --> UI
        UI --> COMPS
        CL -.->|Scoped Recomposition| COMPS
    end

    subgraph State ["State Management Layer"]
        VM["Jetpack ViewModel + UiState\n(feature/*ViewModel.kt)"]
        UI -->|User Events / Actions| VM
        VM -->|Immutable StateFlow| UI
    end

    subgraph Domain ["Domain Calculation Layer (Pure Kotlin / Zero-GC)"]
        DE["Domain Engines\n(domain/investment/*Engine.kt & domain/envelope/*)"]
        CALC["Financial Calculators\n(core/utils/*Calculator.kt)"]
        VM -->|Offloads Calculations| DE
        VM -->|Math Utilities| CALC
    end

    subgraph Data ["Data & Storage Layer"]
        REPO["Repositories\n(data/repository/*Repository.kt)"]
        ROOM["Room Database + DAOs\n(data/database/dao/*Dao.kt)"]
        ENT["Entities & SQLite Tables\n(data/database/entity/*Entity.kt)"]
        DS["Jetpack DataStore Preferences\n(AppSettingsDataStore & AppConfigDataStore)"]
        
        VM -->|Coordinates Data Streams| REPO
        DE -->|Pure Domain Rules| REPO
        REPO -->|Executes DB Transactions| ROOM
        ROOM -->|CRUD & SQLite Aggregations| ENT
        DS -->|Settings Streams (Root Only)| CL
    end
```

### Key Architectural Standards & Invariants

1. **Modifier as First Parameter**: Every Composable component MUST declare
   `modifier: Modifier = Modifier` as its first parameter.
2. **Decoupled ViewModels & Zero DataStore Prop-Drilling**: ViewModels do NOT observe
   presentation/display preferences (`privacyMode`, `currencySymbolFlow`, `dateFormatFlow`) or
   inject `AppSettingsDataStore`. All formatting is resolved at the UI layer via CompositionLocals.
3. **Dynamic vs. Static CompositionLocals**:
    - `LocalFinancialPrivacyFormatter`: Dynamic `compositionLocalOf` ensuring that toggling privacy
      (e.g. eye icon) invalidates and recomposes **strictly the leaf Text nodes** formatting
      currency amounts, preventing screen subtree recomposition storms.
    - `LocalSettingsActions`: Root static controller providing zero-recomposition callback dispatch
      (`togglePrivacyMode()`, `setDateFormat()`, etc.).
    - `LocalUiPreferences`: Static configuration for display modes (`wrapListItemText`,
      `numberScaleSystem`, `useCompactOnCards`).
4. **Zero-GC Domain Engines**: Complex business domain logic (fixed income settlements, corporate
   actions, trade execution matching, envelope allocation) is isolated into pure domain engines
   under `domain/` rather than bloating Repositories or ViewModels.

---

## 2. Feature Domain 1: Assets (Physical Capital Assets & Depreciation)

Tracks physical assets (real estate, vehicles, electronics, gold bullion, machinery) with capital
asset capitalization, "The Gold Rule" frictional sunk cost separation, scheduled depreciation
amortization (Straight-Line & Written Down Value), and liquidation/disposal.

### UI Screens & Components

- **Primary Hub Tab**: [
  `InvestmentsAssetsTab.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/InvestmentsAssetsTab.kt) —
  Nested in the Investments screen.
- **Capitalization Form**: [
  `AddCapitalizedAssetScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/AddCapitalizedAssetScreen.kt) —
  Full-screen form supporting down-payments, financing loan splits, and sinking fund reserve
  envelope linking.
- **Asset History & Amortization**: [
  `AssetHistoryScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/AssetHistoryScreen.kt) —
  Detailed depreciation schedule and historical maintenance log.
- **Liquidation Route**: [
  `LiquidateAssetScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/LiquidateAssetScreen.kt) —
  Full-screen asset disposal with capital gain/loss calculation.
- **Cards & Dialogs**:
    - [
      `CapitalizedAssetCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/CapitalizedAssetCard.kt) —
      Asset item display card.
    - [
      `AssetMaintenanceHistorySheet.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/AssetMaintenanceHistorySheet.kt) —
      Maintenance expenditure bottom sheet.
    - [
      `DisposeAssetDialog.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/DisposeAssetDialog.kt) —
      Asset disposal confirmation dialog.

### ViewModels & UiState

- **ViewModel**: [
  `InvestmentsViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/InvestmentsViewModel.kt)
    - Key methods: `registerCapitalizedAsset()`, `liquidateAsset()`, `postDepreciationPeriod()`,
      `loadAssetHistory()`.
- **UiState**: [
  `InvestmentsUiState.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/InvestmentsUiState.kt)

### Domain & Calculation Utilities

- [
  `SinkingFundCalculator.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/utils/SinkingFundCalculator.kt) —
  Calculates required monthly reserve savings for asset replacement.
- [
  `FinancialMathUtils.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/utils/FinancialMathUtils.kt) —
  Double-precision financial rounding and arithmetic.

### Repositories

- [
  `AssetRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/AssetRepository.kt) —
  Manages asset capitalization, schedules, and book value calculations.

### Room DAOs & Entities

- **DAO**: [
  `AssetDao.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/dao/AssetDao.kt)
- **Entities**:
    - [
      `AssetHoldingEntity.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/entity/AssetHoldingEntity.kt)
      (Table: `asset_holdings`)
    - [
      `DepreciationScheduleEntity.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/entity/DepreciationScheduleEntity.kt)
      (Table: `depreciation_schedules`)

### Navigation Graph

- Hosted in [
  `InvestmentsNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/InvestmentsNavGraph.kt):
    -
    `AppRoutes.AddCapitalizedAssetRoute(initialName, initialCost, initialNotes, initialIncludeInNetWorth)`
    - `AppRoutes.AssetHistoryRoute(assetId: Long)`
    - `AppRoutes.LiquidateAssetRoute(assetId: Long)`

### Unit Tests

- [
  `AssetDaoTest.kt`](file:///d:/Projects/MoneyManager/app/src/test/java/com/fidluc/moneymanager/database/AssetDaoTest.kt)
- [
  `SinkingFundCalculatorTest.kt`](file:///d:/Projects/MoneyManager/app/src/test/java/com/fidluc/moneymanager/core/SinkingFundCalculatorTest.kt)

---

## 3. Feature Domain 2: Liabilities (Credit Cards, Loans & Overdrafts)

Manages credit cards, term loans, mortgages, vehicle loans, and overdraft facilities as formal
double-entry liability accounts (`AccountType.LIABILITY`).

### UI Screens & Components

- **Account Creation/Edit**: [
  `CreateAccountScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/CreateAccountScreen.kt) —
  Handles liability account creation with credit limit, billing cycle date, and due date settings.
- **Account Drilldown**: [
  `AccountDetailScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/AccountDetailScreen.kt) —
  Complete transaction ledger statement for the liability account.
- **Investments Debts View**: [
  `InvestmentsDebtsTab.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/InvestmentsDebtsTab.kt) —
  Displays aggregate institutional liabilities vs friend loans.
- **Credit Card Widget**: [
  `CreditUtilizationCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/analytics/components/CreditUtilizationCard.kt) —
  Live credit limit utilization progress bar.

### ViewModels & UiState

- **Hub ViewModel**: [
  `AccountCategoryHubViewModel`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/AccountsHubViewModel.kt)
- **Detail ViewModel**: [
  `AccountDetailViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/AccountDetailViewModel.kt)
- **Portfolio ViewModel**: [
  `InvestmentsViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/InvestmentsViewModel.kt)

### Repositories

- [
  `AccountRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/AccountRepository.kt) —
  Filters and aggregates accounts by `AccountType.LIABILITY`.

### Room DAOs & Entities

- **DAO**: [
  `AccountDao.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/dao/AccountDao.kt)
- **Entity**: [
  `AccountEntity.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/entity/AccountEntity.kt)
  (Table: `accounts`)
    - Types: `AccountType.LIABILITY`
    - Subtypes: `AccountSubType.CREDIT_CARD`, `LOAN`, `OVERDRAFT`
    - Fields: `creditLimit`, `statementClosingDay`, `paymentDueDay`

### Navigation Graph

- Hosted in [
  `AccountsNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/AccountsNavGraph.kt):
    - `AppRoutes.CreateAccountRoute(accountId: Long?)`
    - `AppRoutes.AccountDetailRoute(accountId: Long)`

### Unit Tests

- [
  `AccountDaoTest.kt`](file:///d:/Projects/MoneyManager/app/src/test/java/com/fidluc/moneymanager/database/AccountDaoTest.kt)

---

## 4. Feature Domain 3: Debts & Borrowing (Friend Loans & Counterparty IOUs)

Manages informal peer-to-peer lending and borrowing (money lent to friends, money borrowed from
colleagues). Each friend is backed by a dedicated counterparty account, ensuring native double-entry
ledger settlement without distorting nominal income and expense calculations.

### UI Screens & Components

- **Primary Screen**: [
  `DebtLoanScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/DebtLoanScreen.kt) —
  Dedicated full-screen hub for lending and borrowing records, with settlement and repayment sheets.
- **Creation Screen**: [
  `CreateDebtLoanScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/CreateDebtLoanScreen.kt) —
  Dedicated full-screen creation route (Zero Popup Rule) supporting direction selection, real
  DatePickerDialog calendar, custom interest rates, and bank accounts.

### ViewModels & UiState

- **ViewModel**: [
  `DebtLoanViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/DebtLoanViewModel.kt)
    - Key methods: `createLoan()`, `recordRepayment()`, `clearMessage()`.
- **UiState**: [
  `DebtLoanUiState.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/DebtLoanUiState.kt)

### Repositories

- [
  `DebtLoanRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/DebtLoanRepository.kt) —
  Coordinates debt records with counterparty account creation and ledger transactions.
- [
  `AccountRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/AccountRepository.kt)

### Room DAOs & Entities

- **DAO**: [
  `DebtLoanDao.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/dao/DebtLoanDao.kt)
- **Entities**:
    - [
      `DebtLoanEntity.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/entity/DebtLoanEntity.kt)
      (Table: `debt_loans`)
    - [
      `AccountEntity.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/entity/AccountEntity.kt)
      (Linked counterparty account with subtype `COUNTERPARTY`)

### Navigation Graph

- Hosted in [
  `AccountsNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/AccountsNavGraph.kt):
    - `AppRoutes.DebtLoanRoute(autoOpenCreate: Boolean = false)`
    -
    `AppRoutes.CreateDebtLoanRoute(initialType: String = "LENT_TO_OTHER", prefilledCounterpartyName: String? = null)`

### Unit Tests

- [
  `DebtLoanDaoTest.kt`](file:///d:/Projects/MoneyManager/app/src/test/java/com/fidluc/moneymanager/database/DebtLoanDaoTest.kt)

---

## 5. Feature Domain 4: Income & Expenses (Transactions Ledger, Categories & Templates)

The core transaction journal engine enforcing double-entry bookkeeping
($\sum \text{Debits} = \sum \text{Credits}$), FTS4 full-text search, multi-legged splits, recurring
task execution, and 1-tap entry bookmark templates.

### UI Screens & Decomposed Components

- **Transaction Journal**: [
  `LedgerScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/LedgerScreen.kt)
    - Date formatting consumed directly via `LocalDateFormat.current`.
    - [
      `LedgerTransactionCard`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/LedgerScreen.kt#L604)
      standardized with `modifier: Modifier = Modifier` as first parameter.
- **Add/Edit Transaction**: [
  `AddTransactionScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/AddTransactionScreen.kt) —
  Modularized from 1,300 lines down to 470 lines using:
    - [
      `TransactionFormHeader.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/components/TransactionFormHeader.kt) —
      Tab strip and amount input keypad.
    - [
      `TransactionPickerRow.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/components/TransactionPickerRow.kt) —
      Date, account, category, and envelope selector rows.
    - [
      `TransactionAdditionalDetailsCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/components/TransactionAdditionalDetailsCard.kt) —
      Notes, tags, payee, receipt attachments.
    - [
      `CategoryDisplayHelper.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/components/CategoryDisplayHelper.kt)
- **Transaction Details**: [
  `TransactionDetailScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/TransactionDetailScreen.kt) —
  Complete ledger leg breakdown, envelope deductions, and void/reversal actions.
- **Recurring Transactions**:
    - [
      `ScheduledRulesScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/ScheduledRulesScreen.kt) —
      Recurring subscriptions, rent, salary rules (`modifier` first, `LocalDateFormat.current`).
    - [
      `CreateRecurringTransactionScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/CreateRecurringTransactionScreen.kt)
- **Saved Templates**:
    - [
      `SavedTemplatesScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/templates/SavedTemplatesScreen.kt) —
      1-Tap entry bookmark templates with drag-reordering.
    - [
      `CreateTemplateScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/templates/CreateTemplateScreen.kt)
- **Categories Hub**:
    - [
      `AccountsHubScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/AccountsHubScreen.kt)
      (Categories Tab) — Nested tabs decomposed into [
      `AccountsTabContent.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/components/AccountsTabContent.kt), [
      `CategoriesTabContent.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/components/CategoriesTabContent.kt), [
      `EnvelopesTabContent.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/components/EnvelopesTabContent.kt).
    - [
      `CreateCategoryScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/CreateCategoryScreen.kt)
    - [
      `CategoryDetailScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/CategoryDetailScreen.kt)
- **Auxiliary Components**:
    - [
      `PostIncomeAllocationPrompt.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/components/PostIncomeAllocationPrompt.kt)
    - [
      `CalendarMonthGrid.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/CalendarMonthGrid.kt)

### ViewModels & UiState

- **Ledger**: [
  `LedgerViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/LedgerViewModel.kt), [
  `LedgerUiState.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/LedgerUiState.kt) —
  Purged of `dateFormatFlow` and `AppSettingsDataStore`.
- **Add Transaction**: [
  `AddTransactionViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/AddTransactionViewModel.kt)
- **Detail**: [
  `TransactionDetailViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/TransactionDetailViewModel.kt)
- **Recurring**: [
  `ScheduledRulesViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/ScheduledRulesViewModel.kt) —
  Purged of `currencySymbolFlow` and `AppSettingsDataStore`.
- **Templates**: [
  `SavedTemplatesViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/templates/SavedTemplatesViewModel.kt), [
  `SavedTemplatesUiState.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/templates/SavedTemplatesUiState.kt), [
  `CreateTemplateViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/templates/CreateTemplateViewModel.kt)
- **Categories Hub**: [
  `AccountCategoryHubViewModel`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/AccountsHubViewModel.kt) —
  Purged of `privacyMode` and `AppSettingsDataStore`.
- **Category Detail**: [
  `CategoryDetailViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/CategoryDetailViewModel.kt)

### Domain & Automation Engines

- [
  `StartupCatchUpEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/automation/StartupCatchUpEngine.kt) —
  Processes missed recurring transactions upon app startup.
- [
  `FinancialMathUtils.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/utils/FinancialMathUtils.kt)

### Repositories

- [
  `TransactionRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/TransactionRepository.kt) —
  Translates single-entry actions into balanced double-entry legs.
- [
  `RecurringTransactionRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/RecurringTransactionRepository.kt)
- [
  `TransactionBookmarkRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/TransactionBookmarkRepository.kt)
- [
  `AccountRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/AccountRepository.kt)

### Room DAOs & Entities

- **DAOs**:
    - [
      `LedgerDao.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/dao/LedgerDao.kt)
    - [
      `RecurringTransactionDao.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/dao/RecurringTransactionDao.kt)
    - [
      `TransactionBookmarkDao.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/dao/TransactionBookmarkDao.kt)
    - [
      `AccountDao.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/dao/AccountDao.kt)
- **Entities**:
    - [
      `JournalEntryEntity.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/entity/JournalEntryEntity.kt)
      (Table: `journal_entries`)
    - [
      `LedgerEntryEntity.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/entity/LedgerEntryEntity.kt)
      (Table: `ledger_entries`)
    - [
      `TransactionFtsEntity.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/entity/TransactionFtsEntity.kt)
      (FTS4 Table: `transaction_fts`)
    - [
      `RecurringTransactionEntity.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/entity/RecurringTransactionEntity.kt)
      (Table: `recurring_transactions`)
    - [
      `TransactionBookmarkEntity.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/entity/TransactionBookmarkEntity.kt)
      (Table: `transaction_bookmarks`)
    - [
      `AccountEntity.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/entity/AccountEntity.kt)
      (Types: `INCOME`, `EXPENSE`)

### Navigation Graph

- Hosted in [
  `LedgerNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/LedgerNavGraph.kt):
    - `AppRoutes.LedgerRoute`
    -
    `AppRoutes.AddTransactionRoute(transactionType, prefilledAssetId, prefilledTimestamp, prefillJournalId)`
    - `AppRoutes.TransactionDetailRoute(journalId: Long)`
    - `AppRoutes.ScheduledRulesRoute`
    - `AppRoutes.CreateRecurringTransactionRoute`
    - `AppRoutes.SavedTemplatesRoute`
    - `AppRoutes.CreateTemplateRoute(templateId: Long?, prefillJournalId: Long?)`
    - `AppRoutes.CalculatorRoute(initialExpression: String?)`
- Categories & Hub hosted in [
  `AccountsNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/AccountsNavGraph.kt):
    - `AppRoutes.AccountCategoryHubRoute`
    - `AppRoutes.CreateCategoryRoute(parentId: Long?, categoryId: Long?)`
    - `AppRoutes.CategoryDetailRoute(categoryId: Long)`

### Unit Tests

- [
  `LedgerDaoTest.kt`](file:///d:/Projects/MoneyManager/app/src/test/java/com/fidluc/moneymanager/database/LedgerDaoTest.kt)
- [
  `AccountDaoTest.kt`](file:///d:/Projects/MoneyManager/app/src/test/java/com/fidluc/moneymanager/database/AccountDaoTest.kt)

---

## 6. Feature Domain 5: Investments & Portfolio (Equities, Mutual Funds, Fixed Income, Bullion & P&L)

A full investment management suite with dual-intent portfolio separation (`IntentTag.LONG_TERM` vs
`IntentTag.TRADING`), corporate actions, statutory trading charges (STT, Stamp Duty, GST, Exchange
Fees), zero-GC domain settlement engines, and realized P&L accounting.

### UI Screens & Decomposed Components

- **Primary Screen**: [
  `InvestmentsScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/InvestmentsScreen.kt)
    - Sub-Tabs: [
      `InvestmentsOverviewTab.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/InvestmentsOverviewTab.kt), [
      `InvestmentsPortfolioTab.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/InvestmentsPortfolioTab.kt), [
      `InvestmentsAssetsTab.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/InvestmentsAssetsTab.kt), [
      `InvestmentsDebtsTab.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/InvestmentsDebtsTab.kt)
- **Add Position Form**: [
  `AddSecurityPositionScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/AddSecurityPositionScreen.kt) —
  Add Stocks, ETFs, Mutual Funds, Crypto, FDs, Bonds, Bullion.
- **Stock Drilldown**: [
  `StockDetailScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/StockDetailScreen.kt) —
  Multi-broker aggregation, trade logs, corporate actions.
- **Trading & Realized P&L**: [
  `TradingHistoryScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/TradingHistoryScreen.kt) —
  Realized P&L, contract notes, swing trade ledger.
- **Cards & Sheets (`feature/investments/components/`)**:
    - [
      `SecurityPositionCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/SecurityPositionCard.kt)
    - [
      `AggregatedHoldingCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/AggregatedHoldingCard.kt)
    - [
      `PortfolioHeroCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/PortfolioHeroCard.kt)
    - [
      `SwingTradeCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/SwingTradeCard.kt)
    - [
      `RecordTradeSheet.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/RecordTradeSheet.kt)
    - [
      `TradeContractNoteSheet.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/TradeContractNoteSheet.kt)
    - [
      `SellSecurityDialog.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/SellSecurityDialog.kt)
    - [
      `RecordCorporateActionSheet.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/RecordCorporateActionSheet.kt)
    - [
      `LiquidateFixedIncomeDialog.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/LiquidateFixedIncomeDialog.kt)
    - [
      `CloseSwingTradeDialog.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/CloseSwingTradeDialog.kt)
    - [
      `UpdateSecurityPriceDialog.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/UpdateSecurityPriceDialog.kt)

### ViewModels & UiState

- **Portfolio ViewModel**: [
  `InvestmentsViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/InvestmentsViewModel.kt), [
  `InvestmentsUiState.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/InvestmentsUiState.kt)
- **Stock Detail ViewModel**: [
  `StockDetailViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/StockDetailViewModel.kt)
- **Trade Execution Delegate**: [
  `PortfolioTradingDelegate.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/PortfolioTradingDelegate.kt)

### Domain & Zero-GC Engines (`domain/investment/`)

- [
  `FixedIncomeSettlementEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/investment/FixedIncomeSettlementEngine.kt) —
  Fixed income maturity liquidation, accrued interest calculations, and bank ledger settlements.
- [
  `CorporateActionProcessor.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/investment/CorporateActionProcessor.kt) —
  Stock splits, bonus issues, cash & reinvested dividends, and book value recalibration.
- [
  `InvestmentTradingEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/investment/InvestmentTradingEngine.kt) —
  Trade executions, FIFO lot matching, statutory charges, realized P&L, and contract note creation.
- [
  `FixedIncomeCalculator.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/utils/FixedIncomeCalculator.kt) —
  Compound/Simple interest and maturity payouts for FDs/Bonds.
- [
  `TradingChargesCalculator.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/utils/TradingChargesCalculator.kt) —
  Indian statutory charges (STT, GST, SEBI turnover, Stamp duty).

### Repositories

- [
  `InvestmentRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/InvestmentRepository.kt) —
  Refactored from 1,864 lines down to 425 lines; acts as an orchestrator delegating domain math
  directly to `FixedIncomeSettlementEngine`, `CorporateActionProcessor`, and
  `InvestmentTradingEngine`.

### Room DAOs & Entities

- **DAOs**:
    - [
      `InvestmentDao.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/dao/InvestmentDao.kt)
    - [
      `InvestmentTradeDao.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/dao/InvestmentTradeDao.kt)
- **Entities**:
    - [
      `InvestmentPositionEntity.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/entity/InvestmentPositionEntity.kt)
      (Table: `investment_positions`)
    - [
      `InvestmentTradeEntity.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/entity/InvestmentTradeEntity.kt)
      (Table: `investment_trades`)
    - [
      `CorporateActionEntity.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/entity/CorporateActionEntity.kt)
      (Table: `corporate_actions`)

### Navigation Graph

- Hosted in [
  `InvestmentsNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/InvestmentsNavGraph.kt):
    - `AppRoutes.InvestmentsRoute`
    - `AppRoutes.AddSecurityPositionRoute`
    - `AppRoutes.StockDetailRoute(symbol: String)`
    - `AppRoutes.TradingPnLRoute`

### Unit Tests

- [
  `InvestmentDaoTest.kt`](file:///d:/Projects/MoneyManager/app/src/test/java/com/fidluc/moneymanager/database/InvestmentDaoTest.kt)
- [
  `FixedIncomeCalculatorTest.kt`](file:///d:/Projects/MoneyManager/app/src/test/java/com/fidluc/moneymanager/core/FixedIncomeCalculatorTest.kt)
- [
  `TradingChargesCalculatorTest.kt`](file:///d:/Projects/MoneyManager/app/src/test/java/com/fidluc/moneymanager/core/TradingChargesCalculatorTest.kt)

---

## 7. Feature Domain 6: Virtual Envelopes & Budgeting (Two-Layer Allocation, Rules & Goals)

A decoupled two-layer virtual envelope budgeting system. Layer 1 represents physical liquid bank
cash; Layer 2 represents virtual spending intentions and sinking funds. Maintains the
invariant $\sum \text{Envelopes} + \text{Unallocated Cash} = \sum \text{Liquid Cash}$.

### UI Screens & Decomposed Components

- **Primary Screen**: [
  `EnvelopesScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/EnvelopesScreen.kt)
    - Privacy Eye toggle button wired to `LocalSettingsActions.current.togglePrivacyMode()`.
    - Nested redundant local providers purged.
- **Decomposed Components & Dialogs (`feature/envelopes/components/`)**:
    - [
      `DetailedEnvelopeCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/components/DetailedEnvelopeCard.kt) —
      Envelope progress bar and overspending alert card.
    - [
      `GoalItemCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/components/GoalItemCard.kt) —
      Savings target card with progress bar.
    - [
      `EnvelopeHeroCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/components/EnvelopeHeroCard.kt)
    - [
      `EnhancedFundEnvelopeDialog.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/components/EnhancedFundEnvelopeDialog.kt)
    - [
      `EnvelopeActionDialogs.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/components/EnvelopeActionDialogs.kt)
    - [
      `EnvelopeMovementItem.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/components/EnvelopeMovementItem.kt)
- **Drilldown Screen**: [
  `EnvelopeDetailScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/EnvelopeDetailScreen.kt) —
  Chronological cash movement audit ledger (decomposed to 343 lines).
- **Envelope Form**: [
  `CreateEnvelopeScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/CreateEnvelopeScreen.kt) —
  Seed initial balances, rollover policies, anti-stealing flags.
- **Allocation Rules Hub**: [
  `EnvelopeRulesScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/EnvelopeRulesScreen.kt) —
  Rules grouped by income category.
- **Rule Builder**: [
  `CreateEnvelopeRuleScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/CreateEnvelopeRuleScreen.kt) —
  Form for fixed amount or percentage feeder rules.
- **Financial Goals**: [
  `CreateGoalScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/CreateGoalScreen.kt) —
  Savings target creation.
- **Trends Tab**: [
  `TrendsTabContent.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/TrendsTabContent.kt) —
  Month-over-month envelope trend visualization.
- **Cards**:
    - [
      `LiquidReconciliationHeroCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/components/LiquidReconciliationHeroCard.kt) —
      Reconciles physical bank cash vs virtual envelope claims.
    - [
      `EnvelopeSummaryCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/components/EnvelopeSummaryCard.kt)

### ViewModels & UiState

- **Envelopes**: [
  `EnvelopesViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/EnvelopesViewModel.kt), [
  `EnvelopesUiState.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/EnvelopesUiState.kt) —
  Purged of `privacyMode` and `AppSettingsDataStore`.
- **Detail**: [
  `EnvelopeDetailViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/EnvelopeDetailViewModel.kt)
- **Rules**: [
  `EnvelopeRulesViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/EnvelopeRulesViewModel.kt)
- **Rule Builder**: [
  `CreateEnvelopeRuleViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/CreateEnvelopeRuleViewModel.kt)

### Domain Engine

- [
  `EnvelopeAllocationEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/envelope/EnvelopeAllocationEngine.kt) —
  Pure Kotlin allocation engine for percentage and formula splits.

### Repositories

- [
  `EnvelopeRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/EnvelopeRepository.kt) —
  Envelopes, rules, and inter-bucket transfers.
- [
  `GoalRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/GoalRepository.kt) —
  Financial savings goals.

### Room DAOs & Entities

- **DAOs**:
    - [
      `EnvelopeDao.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/dao/EnvelopeDao.kt)
    - [
      `GoalDao.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/dao/GoalDao.kt)
- **Entities**:
    - [
      `EnvelopeEntity.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/entity/EnvelopeEntity.kt)
      (Table: `envelopes`)
    - [
      `EnvelopeRuleEntity.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/entity/EnvelopeRuleEntity.kt)
      (Table: `envelope_rules`)
    - [
      `EnvelopeTransactionEntity.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/entity/EnvelopeTransactionEntity.kt)
      (Table: `envelope_transactions`)
    - [
      `GoalEntity.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/entity/GoalEntity.kt)
      (Table: `goals`)

### Navigation Graph

- Hosted in [
  `EnvelopesNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/EnvelopesNavGraph.kt):
    - `AppRoutes.EnvelopesRoute`
    - `AppRoutes.EnvelopeDetailRoute(envelopeId: Long)`
    - `AppRoutes.CreateEnvelopeRoute(envelopeId: Long?)`
    - `AppRoutes.EnvelopeRulesRoute`
    - `AppRoutes.CreateEnvelopeRuleRoute(categoryId: Long?, ruleId: Long?)`
    - `AppRoutes.CreateGoalRoute`

### Unit Tests

- [
  `EnvelopeDaoTest.kt`](file:///d:/Projects/MoneyManager/app/src/test/java/com/fidluc/moneymanager/database/EnvelopeDaoTest.kt)
- [
  `EnvelopeAllocationEngineTest.kt`](file:///d:/Projects/MoneyManager/app/src/test/java/com/fidluc/moneymanager/domain/envelope/EnvelopeAllocationEngineTest.kt)

---

## 8. Feature Domain 7: Analytics & Reporting (Stats, Central Charting & Fiscal Year Analytics)

Provides executive financial analytics, month-over-month comparative deltas, spending vs income
category breakdowns, and Indian/Global fiscal year comparative charts.

### UI Screens & Components

- **Primary Screen**: [
  `StatsScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/analytics/StatsScreen.kt)
  (Hosts `DashboardScreen`)
    - Lightweight coordinator shell (< 140 lines). Streamlined 2-tab architecture: "Overview"
      (Real-time financial position glance) and "Breakdown" (Monthly living expenses & income
      streams) with deferred StateFlow collection inside `HorizontalPager`.
    - TopAppBar actions include direct Privacy Eye toggle wired to
      `LocalSettingsActions.current.togglePrivacyMode()` (tax button removed to eliminate top-bar
      clutter).
- **Cards & Sub-components (`feature/analytics/components/`)**:
    - [
      `StatsOverviewTabContent.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/analytics/components/StatsOverviewTabContent.kt) —
      All-time position glance: Net Worth Hero card, proportional wealth allocation track (Cash,
      Physical, Securities, Debt), 2x2 metric grid (Total Assets, Total Liabilities, Shares
      Unrealized P&L, Cumulative Asset Depreciation), revolving credit card exposure, and navigation
      action strips to Trading P&L and Taxation.
    - [
      `BreakdownTabContent.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/analytics/components/BreakdownTabContent.kt) —
      Local month stepper (`< Previous | Month Year | Next >`), domain slicers (Expenses vs Income
      Streams), summary cards, and ranked category list with proportional linear progress indicators
      (chart-free, zero-GC draft).
    - [
      `CategoryTransactionSheet.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/analytics/components/CategoryTransactionSheet.kt) —
      Modal bottom sheet displaying detailed transactions for a selected category without disrupting
      the ranking list.
    - [
      `CreditUtilizationCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/analytics/components/CreditUtilizationCard.kt) —
      High-contrast credit utilization breakdown with dynamic currency formatting via
      `LocalFinancialPrivacyFormatter.current`.
- **High-Performance Chart Library (`core/ui/charts/`)**:
    - [
      `CustomCanvasPieChart.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/charts/CustomCanvasPieChart.kt) —
      Path pooling enabled (zero object re-allocation per draw pass).
    - [
      `OceanWaveChartCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/charts/OceanWaveChartCard.kt) —
      Path pooling enabled for smooth spline waves.
    - [
      `VisoLineChart.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/charts/VisoLineChart.kt)
    - [
      `VisoColumnChart.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/charts/VisoColumnChart.kt)
    - [
      `VisoDonutChart.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/charts/VisoDonutChart.kt)
    - [
      `VisoStackedColumnChart.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/charts/VisoStackedColumnChart.kt)
    - [
      `SparklineComponent.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/charts/SparklineComponent.kt)

### ViewModels & UiState

- **ViewModel**: [
  `StatsViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/analytics/StatsViewModel.kt) —
  Shared Room query pipeline with `WhileSubscribed(5000L)`, period bucket aggregation on
  `Dispatchers.Default`, MoM category variance calculation, liquid runway computation, and purged
  presentation bloat.
- **UiState**: [
  `StatsUiState.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/analytics/StatsUiState.kt) —
  Immutable state holding `CashFlowBucket`, `CategoryBreakdownItem`, `FinancialHealthStatus`,
  `CashFlowChartMode`, `liquidRunwayMonths`, and `StatsCreditCardUiState`.

### Repositories

- Coordinates [
  `AccountRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/AccountRepository.kt)
  and [
  `TransactionRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/TransactionRepository.kt).

### Navigation Graph

- Hosted in [
  `SettingsNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/SettingsNavGraph.kt):
    - `AppRoutes.DashboardRoute`

---

## 9. Feature Domain 8: Data Portability & Backup (Bank Statement Parsing & SQLite Backup)

Handles offline data freedom: parsing bank statements (CSV/Excel) with interactive column mapping,
atomic one-tap rollback of imported batches, and full database backup/restore.

### UI Screens & Decomposed Components

- **Primary Screen**: [
  `DataPortabilityScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/DataPortabilityScreen.kt) —
  Refactored from 1,868 monolithic lines down to 365 lines.
- **Decomposed Tab Contents & Dialogs (`feature/portability/components/`)**:
    - [
      `StatementImportWizardTabContent.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/components/StatementImportWizardTabContent.kt) —
      Multi-step statement parsing, account matching, and column mapping wizard.
    - [
      `BackupRestoreTabContent.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/components/BackupRestoreTabContent.kt) —
      AES-256 encrypted SQLite snapshot backups and restorations.
    - [
      `ReportsExportTabContent.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/components/ReportsExportTabContent.kt) —
      CSV ledger and tax report exports.
    - [
      `PortabilityProgressDialog.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/components/PortabilityProgressDialog.kt)
    - [
      `BackupPasswordDialog.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/components/BackupPasswordDialog.kt)
    - [
      `RestoreModeBottomSheet.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/components/RestoreModeBottomSheet.kt)
    - [
      `RestoreConfirmationDialog.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/components/RestoreConfirmationDialog.kt)

### ViewModels & UiState

- **ViewModel**: [
  `DataPortabilityViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/DataPortabilityViewModel.kt)
- **UiState**: [
  `DataPortabilityUiState.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/DataPortabilityUiState.kt)

### Engines & Parsers (`core/data/portability/`)

- [
  `BankStatementParser.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/data/portability/BankStatementParser.kt) —
  Streaming parser for bank statements.
- [
  `CsvReportGenerator.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/data/portability/CsvReportGenerator.kt) —
  Generates CSV statements and fiscal reports.
- [
  `DatabaseBackupEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/data/portability/DatabaseBackupEngine.kt) —
  Full SQLite database snapshot backup and restore.
- [
  `DataPortabilityModels.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/data/portability/DataPortabilityModels.kt)

### Repositories

- [
  `DataPortabilityRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/DataPortabilityRepository.kt)

### Room DAOs & Entities

- **DAO**: [
  `ImportBatchDao.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/dao/ImportBatchDao.kt)
- **Entity**: [
  `ImportBatchEntity.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/entity/ImportBatchEntity.kt)
  (Table: `import_batches`)

### Navigation Graph

- Hosted in [
  `PortabilityNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/PortabilityNavGraph.kt):
    - `AppRoutes.DataPortabilityRoute`

### Unit Tests

- [
  `ImportBatchDaoTest.kt`](file:///d:/Projects/MoneyManager/app/src/test/java/com/fidluc/moneymanager/database/ImportBatchDaoTest.kt)

---

## 10. Feature Domain 9: Taxation & Annual Profit/Loss (Capital Gains, Regime Comparison & Advance Tax)

Calculates Indian Income Tax compliance across FY 2024-25 and FY 2025-26 budgets, computes equity
STCG/LTCG with statutory surcharge and cess, provides interactive Old vs. New Regime side-by-side
comparison, and tracks quarterly Advance Tax installment schedules with Section 234B/234C penal
interest estimations.

### UI Screens & Components

- **Primary Screen**: [
  `TaxAndPnlScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/TaxAndPnlScreen.kt)
- **Cards & Dialogs (`feature/tax/components/`)**:
    - [
      `TaxPnlOverviewCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/components/TaxPnlOverviewCard.kt) —
      Annual gross income, deductions, taxable total, and recommended tax regime badge.
    - [
      `CapitalGainsCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/components/CapitalGainsCard.kt) —
      Short-term (STCG @ 20%) vs Long-term (LTCG @ 12.5% above ₹1.25L exemption) equity gains.
    - [
      `RegimeComparisonCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/components/RegimeComparisonCard.kt) —
      Side-by-side tax slab breakdown with net savings recommendation.
    - [
      `AdvanceTaxCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/components/AdvanceTaxCard.kt) —
      4 quarterly installment tracking (June 15%, Sept 45%, Dec 75%, March 100%) and penal interest
      exposure.
    - [
      `DeductionEditorDialog.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/components/DeductionEditorDialog.kt) —
      Chapter VI-A deduction inputs (80C, 80D, 80CCD, HRA, home loan interest).

### ViewModels & UiState

- **ViewModel**: [
  `TaxAndPnlViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/TaxAndPnlViewModel.kt)
- **UiState**: [
  `TaxAndPnlUiState.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/TaxAndPnlUiState.kt)

### Domain Engines (`feature/tax/engine/`)

- [
  `CapitalGainsTaxEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/engine/CapitalGainsTaxEngine.kt) —
  STCG (20%) & LTCG (12.5% over ₹1.25L) computation from ledger/trade records.
- [
  `IndiaNewRegimeEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/engine/IndiaNewRegimeEngine.kt) —
  Default regime engine with ₹75,000 standard deduction and updated budget slabs.
- [
  `IndiaOldRegimeEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/engine/IndiaOldRegimeEngine.kt) —
  Traditional regime engine with ₹50,000 standard deduction and 80C/80D/80CCD itemized deductions.
- [
  `AdvanceTaxEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/engine/AdvanceTaxEngine.kt) —
  Quarterly installment schedules and Section 234B/234C interest liability.
- [
  `TaxModels.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/engine/TaxModels.kt)

### Repositories

- Coordinates [
  `TransactionRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/TransactionRepository.kt)
  and [
  `InvestmentRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/InvestmentRepository.kt).

### Navigation Graph

- Hosted in [
  `SettingsNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/SettingsNavGraph.kt):
    - `AppRoutes.TaxAndPnlRoute`

### Unit Tests

- [
  `TaxEngineTest.kt`](file:///d:/Projects/MoneyManager/app/src/test/java/com/fidluc/moneymanager/feature/tax/TaxEngineTest.kt)

---

## 11. Feature Domain 10: Milestones, Achievements & Gamification (Streaks, Badges & Test Lab)

Fosters long-term financial awareness through gamified milestone tracking, metallic badge shields
(Bronze, Silver, Titanium, Gold), a 5-tier daily streak progression ladder, and tier-themed
celebratory Canvas particle bursts. Strictly enforces zero audio overhead, zero feature gatekeeping,
and zero emojis.

### UI Screens & Decomposed Components

- **Primary Screen**: [
  `AchievementsScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/achievements/AchievementsScreen.kt) —
  Adaptive responsive grid (`GridCells.Adaptive(minSize = 158.dp)`), 5-tier streak checkpoint
  ladder, category filter chips ("All", "Habits", "Safety", "Discipline", "Wealth"), and metallic
  badge cards.
- **Dedicated Debug Test Lab**: [
  `AchievementTestLabScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/achievements/AchievementTestLabScreen.kt) —
  Gated strictly by `BuildConfig.DEBUG`. Features 1-tap test triggers for all milestone
  celebrations, fast streak simulator (1d, 7d, 30d, 90d, 180d, 365d, 0d), and batch state
  unlock/reset controls.
- **Celebration Dialog & Particle Animation (`core/achievements/components/`)**:
    - [
      `MilestoneCelebrationDialog.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/achievements/components/MilestoneCelebrationDialog.kt) —
      "Executive Metallic Prestige" brushed gold styling, 2.5dp metallic border gradient, radial
      sunburst glow, tier-themed action button ("Proudly Achieved"), and deferred `graphicsLayer`
      animations.
    - [
      `CanvasConfettiEffect.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/achievements/components/CanvasConfettiEffect.kt) —
      Zero-allocation multi-shape particle loop (rotating 4-point starburst flares, diamond
      sparkles, metallic ribbons, and dots) using pre-allocated particle pools.
    - [
      `MilestoneProgressHeroCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/dashboard/components/MilestoneProgressHeroCard.kt) —
      Compact card on the Stats tab displaying radiant brushed metallic gold border, live streak
      days with tier chip, dynamic milestone progress out of 17, gold shimmer progress bar, and
      "View Trophy Cabinet ->" navigation link.

### Domain Models & Engine (`core/achievements/`)

- [
  `AchievementModels.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/achievements/AchievementModels.kt):
    - `BadgeTier`: `STARTER`, `BRONZE`, `SILVER`, `TITANIUM`, `GOLD` (brushed metallic borders,
      container colors, and glow).
    - `AchievementCategory`: `HABITS_AND_CONSISTENCY`, `SAFETY_AND_RESERVES`, `DISCIPLINE_AND_DEBT`,
      `WEALTH_AND_INVESTING`.
    - `AchievementBadge`: 17 catalog milestones across the 5 streak tiers and financial milestones.
    - `AchievementItem`: Immutable ART-packed presentation state with live progress ratio.
- [
  `AchievementEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/achievements/AchievementEngine.kt):
    - 36-hour grace window daily streak evaluator.
    - Automatic Day 1 first-step unlock post-onboarding.
    - Background financial milestone scanner across accounts, debts, and investments.
    - Reactive `Flow<List<AchievementItem>>` stream for live Trophy Cabinet progress.
    - Debug simulation helpers: `forceSetStreak()`, `unlockAllBadges()`, `lockAllBadges()`,
      `resetCelebratedBadges()`, `resetAllMilestones()`.

### DataStore Persistence

- [
  `AppConfigDataStore.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/datastore/AppConfigDataStore.kt):
  `LAST_STREAK_DATE_KEY`, `CURRENT_STREAK_DAYS_KEY`, `LONGEST_STREAK_DAYS_KEY`,
  `UNLOCKED_BADGES_KEY`, `CELEBRATED_BADGES_KEY`.
- [
  `AppSettingsDataStore.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/datastore/AppSettingsDataStore.kt):
  `MILESTONE_CELEBRATIONS_ENABLED_KEY`, `milestoneCelebrationsEnabledFlow`,
  `setMilestoneCelebrationsEnabled()`.

### Navigation Graph

- Hosted in [
  `SettingsNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/SettingsNavGraph.kt):
    - `AppRoutes.AchievementsRoute`
    - `AppRoutes.AchievementTestLabRoute` (accessible from Trophy Cabinet top bar or Settings in
      debug mode)

### Unit Tests

- [
  `AchievementEngineTest.kt`](file:///d:/Projects/MoneyManager/app/src/test/java/com/fidluc/moneymanager/core/achievements/AchievementEngineTest.kt) —
  Tests onboarding suppression, daily active streak preservation, 5-tier streak evaluation,
  simulation, and batch reset operations.

---

## 12. Feature Domain 11: Core Framework, Security, Settings & Shared Infrastructure

Cross-cutting infrastructure supporting all feature domains.

### Root UI & Modular Navigation Graphs (`ui/navigation/graphs/`)

- [
  `MainActivity.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/MainActivity.kt) —
  Entry point activity handling biometric lifecycle and edge-to-edge.
- [
  `MoneyManagerApplication.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/MoneyManagerApplication.kt) —
  Application container providing manual dependency injection.
- [`App.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/App.kt) —
  Refactored from 1,122 lines down to 184 lines. Hosts `Scaffold`, `MoneyManagerTheme`, and
  delegates navigation routes to 7 modular graph extensions:
    - [
      `AccountsNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/AccountsNavGraph.kt) —
      Accounts, categories, debts, loans.
    - [
      `EnvelopesNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/EnvelopesNavGraph.kt) —
      Envelopes hub, detail, creation, rules, goals.
    - [
      `InvestmentsNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/InvestmentsNavGraph.kt) —
      Portfolio, positions, stock detail, asset capitalization.
    - [
      `LedgerNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/LedgerNavGraph.kt) —
      Transaction journal, recurring rules, templates, calculator.
    - [
      `OnboardingNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/OnboardingNavGraph.kt) —
      Onboarding flow.
    - [
      `PortabilityNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/PortabilityNavGraph.kt) —
      Data portability, backups, statement imports.
    - [
      `SettingsNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/SettingsNavGraph.kt) —
      Dashboard/Stats, settings screen.
- [
  `AppRoutes.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/AppRoutes.kt) —
  Type-safe `@Serializable` navigation destination definitions.
- [
  `AppBottomNavBar.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/AppBottomNavBar.kt) —
  Bottom navigation bar with active route highlight.

### Centralized CompositionLocal Settings (`core/ui/privacy/` & `ui/theme/`)

- [
  `Theme.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/theme/Theme.kt) —
  Provides all central CompositionLocals to the entire Composable tree.
- **`LocalFinancialPrivacyFormatter`** ([
  `FinancialPrivacyFormatter.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/privacy/FinancialPrivacyFormatter.kt)):
    - Converted to dynamic `compositionLocalOf`.
    - Recomposes strictly the leaf text elements formatting currency amounts when privacy mode is
      toggled.
    - Contains `val isPrivacyActive: Boolean get() = mode != PrivacyScalerMode.NORMAL`.
- **`LocalSettingsActions`** ([
  `SettingsActions.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/privacy/SettingsActions.kt)):
    - Root controller (`SettingsActions` interface) providing zero-recomposition callbacks:
      `togglePrivacyMode()`, `setPrivacyMode()`, `setCurrencySymbol()`, `setDateFormat()`,
      `setDarkTheme()`.
- **`LocalUiPreferences`** ([
  `UiPreferences.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/privacy/UiPreferences.kt)):
    - Encapsulates `numberScaleSystem`, `compactCardNumbers`, `wrapListItemText`, and
      `stealthModeEnabled`.
- **`LocalDateFormat`** & **`LocalCurrencySymbol`** ([
  `FinancialPrivacyFormatter.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/privacy/FinancialPrivacyFormatter.kt)):
    - Standardized date formatting string (`dd MMM yyyy`, etc.) and global currency symbol (`₹`,
      `$`, etc.) provided at root.
- **`LocalFiscalYearContext`** ([
  `FiscalYearContext.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/utils/FiscalYearContext.kt))
- **`FinancialListItem.kt`** ([
  `FinancialListItem.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/components/FinancialListItem.kt)):
    - Standardized `modifier: Modifier = Modifier` as first parameter; consumes
      `LocalUiPreferences.current.wrapListItemText`.

### Biometrics & Privacy Security

- [
  `BiometricAuthManager.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/security/BiometricAuthManager.kt) —
  Hardware biometric prompt coordinator.
- [
  `BiometricSecurityManager.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/security/BiometricSecurityManager.kt) —
  App lock lifecycle and background timer.
- [
  `BiometricLockOverlay.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/security/BiometricLockOverlay.kt) —
  Full-screen biometric unlock barrier.

### Preferences & DataStore

- [
  `AppSettingsDataStore.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/datastore/AppSettingsDataStore.kt) —
  User preferences: theme, currency symbol, date format, privacy scaler mode, fiscal year start
  month.
- [
  `AppConfigDataStore.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/datastore/AppConfigDataStore.kt) —
  System config: onboarding completed flag, last backup timestamp.

### SQLite Database & Migrations

- [
  `MoneyManagerDatabase.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/MoneyManagerDatabase.kt) —
  Room database definition with all DAOs and tables.
- [
  `RoomTypeConverters.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/converter/RoomTypeConverters.kt)
- [
  `DatabaseMigrations.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/migration/DatabaseMigrations.kt)
- [
  `DatabaseSeeder.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/DatabaseSeeder.kt) & [
  `DefaultDataSeeder.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/DefaultDataSeeder.kt)
- [
  `AccountFiscalSnapshotDao.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/dao/AccountFiscalSnapshotDao.kt) & [
  `AccountFiscalSnapshotEntity.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/entity/AccountFiscalSnapshotEntity.kt) — $O (1)$
  fiscal closing balance snapshots.

### Auxiliary Screens

- **Settings**: [
  `SettingsScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/settings/SettingsScreen.kt), [
  `SettingsViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/settings/SettingsViewModel.kt)
- **Financial Calculator**: [
  `CalculatorScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/calculator/CalculatorScreen.kt)
- **Onboarding**: [
  `OnboardingScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/onboarding/OnboardingScreen.kt)

---

## 13. Master Quick-Reference Lookup Matrix

| Feature / Domain          | Main Composable Screen                                     | ViewModel                                                | Repository                                      | Domain Engine / DAO                                                                         | Primary Entity                                                    | Nav Graph Extension      |
|:--------------------------|:-----------------------------------------------------------|:---------------------------------------------------------|:------------------------------------------------|:--------------------------------------------------------------------------------------------|:------------------------------------------------------------------|:-------------------------|
| **Physical Assets**       | `AddCapitalizedAssetScreen`, `AssetHistoryScreen`          | `InvestmentsViewModel`                                   | `AssetRepository`                               | `AssetDao`                                                                                  | `AssetHoldingEntity`, `DepreciationScheduleEntity`                | `InvestmentsNavGraph.kt` |
| **Liabilities & Credit**  | `CreateAccountScreen`, `InvestmentsDebtsTab`               | `AccountCategoryHubViewModel`                            | `AccountRepository`                             | `AccountDao`                                                                                | `AccountEntity` (`LIABILITY`)                                     | `AccountsNavGraph.kt`    |
| **Debts & Borrowing**     | `DebtLoanScreen`, `CreateDebtLoanScreen`                   | `DebtLoanViewModel`                                      | `DebtLoanRepository`                            | `DebtLoanDao`                                                                               | `DebtLoanEntity`, `AccountEntity`                                 | `AccountsNavGraph.kt`    |
| **Transactions & Ledger** | `LedgerScreen`, `AddTransactionScreen`                     | `LedgerViewModel`, `AddTransactionViewModel`             | `TransactionRepository`                         | `LedgerDao`                                                                                 | `JournalEntryEntity`, `LedgerEntryEntity`, `TransactionFtsEntity` | `LedgerNavGraph.kt`      |
| **Recurring Rules**       | `ScheduledRulesScreen`, `CreateRecurringTransactionScreen` | `ScheduledRulesViewModel`                                | `RecurringTransactionRepository`                | `RecurringTransactionDao`                                                                   | `RecurringTransactionEntity`                                      | `LedgerNavGraph.kt`      |
| **1-Tap Templates**       | `SavedTemplatesScreen`, `CreateTemplateScreen`             | `SavedTemplatesViewModel`, `CreateTemplateViewModel`     | `TransactionBookmarkRepository`                 | `TransactionBookmarkDao`                                                                    | `TransactionBookmarkEntity`                                       | `LedgerNavGraph.kt`      |
| **Categories Hub**        | `AccountsHubScreen`, `CreateCategoryScreen`                | `AccountCategoryHubViewModel`, `CategoryDetailViewModel` | `AccountRepository`                             | `AccountDao`                                                                                | `AccountEntity` (`INCOME`/`EXPENSE`)                              | `AccountsNavGraph.kt`    |
| **Portfolio & Stocks**    | `InvestmentsScreen`, `StockDetailScreen`                   | `InvestmentsViewModel`, `StockDetailViewModel`           | `InvestmentRepository`                          | `InvestmentTradingEngine`, `CorporateActionProcessor`, `InvestmentDao`                      | `InvestmentPositionEntity`, `InvestmentTradeEntity`               | `InvestmentsNavGraph.kt` |
| **Trading & P&L**         | `TradingHistoryScreen`                                     | `InvestmentsViewModel`                                   | `InvestmentRepository`                          | `InvestmentTradingEngine`, `InvestmentTradeDao`                                             | `InvestmentTradeEntity`                                           | `InvestmentsNavGraph.kt` |
| **Fixed Income**          | `InvestmentsOverviewTab`                                   | `InvestmentsViewModel`                                   | `InvestmentRepository`                          | `FixedIncomeSettlementEngine`, `InvestmentDao`                                              | `InvestmentPositionEntity`                                        | `InvestmentsNavGraph.kt` |
| **Virtual Envelopes**     | `EnvelopesScreen`, `EnvelopeDetailScreen`                  | `EnvelopesViewModel`, `EnvelopeDetailViewModel`          | `EnvelopeRepository`                            | `EnvelopeAllocationEngine`, `EnvelopeDao`                                                   | `EnvelopeEntity`, `EnvelopeTransactionEntity`                     | `EnvelopesNavGraph.kt`   |
| **Envelope Rules**        | `EnvelopeRulesScreen`, `CreateEnvelopeRuleScreen`          | `EnvelopeRulesViewModel`, `CreateEnvelopeRuleViewModel`  | `EnvelopeRepository`                            | `EnvelopeAllocationEngine`, `EnvelopeDao`                                                   | `EnvelopeRuleEntity`                                              | `EnvelopesNavGraph.kt`   |
| **Savings Goals**         | `CreateGoalScreen`                                         | `EnvelopesViewModel`                                     | `GoalRepository`                                | `GoalDao`                                                                                   | `GoalEntity`                                                      | `EnvelopesNavGraph.kt`   |
| **Analytics & Stats**     | `StatsScreen` (`DashboardScreen`)                          | `StatsViewModel`                                         | `AccountRepository`, `TransactionRepository`    | `AccountDao`, `LedgerDao`                                                                   | `AccountEntity`, `LedgerEntryEntity`                              | `SettingsNavGraph.kt`    |
| **Data Portability**      | `DataPortabilityScreen`                                    | `DataPortabilityViewModel`                               | `DataPortabilityRepository`                     | `DatabaseBackupEngine`, `BankStatementParser`, `ImportBatchDao`                             | `ImportBatchEntity`                                               | `PortabilityNavGraph.kt` |
| **Taxation & P&L**        | `TaxAndPnlScreen`                                          | `TaxAndPnlViewModel`                                     | `TransactionRepository`, `InvestmentRepository` | `CapitalGainsTaxEngine`, `IndiaNewRegimeEngine`, `IndiaOldRegimeEngine`, `AdvanceTaxEngine` | None                                                              | `SettingsNavGraph.kt`    |
| **Milestones & Badges**   | `AchievementsScreen`                                       | None (direct engine flow)                                | `AppConfigDataStore`, `AppSettingsDataStore`    | `AchievementEngine`                                                                         | None                                                              | `SettingsNavGraph.kt`    |
| **Milestone Test Lab**    | `AchievementTestLabScreen`                                 | None                                                     | `AppConfigDataStore`                            | `AchievementEngine`                                                                         | None                                                              | `SettingsNavGraph.kt`    |
| **Settings**              | `SettingsScreen`                                           | `SettingsViewModel`                                      | DataStore + Database                            | Multiple DAOs                                                                               | Multiple Entities                                                 | `SettingsNavGraph.kt`    |
| **Financial Calc**        | `CalculatorScreen`                                         | None (Inline Compose state)                              | None                                            | None                                                                                        | None                                                              | `LedgerNavGraph.kt`      |
| **Onboarding**            | `OnboardingScreen`                                         | None (State in DataStore)                                | `AppConfigDataStore`                            | None                                                                                        | None                                                              | `OnboardingNavGraph.kt`  |

---

## 14. AI Agent & Developer Decision Guide (Where to Start)

When you receive a specific task, follow these direct jump recipes:

### Recipe 1: "Modify or add fields to Physical Assets, Depreciation, or Sinking Funds"

1. Edit entity schema: [
   `AssetHoldingEntity.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/entity/AssetHoldingEntity.kt)
   or [
   `DepreciationScheduleEntity.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/entity/DepreciationScheduleEntity.kt).
2. Update Room DAO: [
   `AssetDao.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/dao/AssetDao.kt).
3. Update business math: [
   `SinkingFundCalculator.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/utils/SinkingFundCalculator.kt).
4. Update repository: [
   `AssetRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/AssetRepository.kt).
5. Expose in ViewModel: [
   `InvestmentsViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/InvestmentsViewModel.kt).
6. Update UI forms in [
   `InvestmentsNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/InvestmentsNavGraph.kt): [
   `AddCapitalizedAssetScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/AddCapitalizedAssetScreen.kt)
   or [
   `AssetHistoryScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/AssetHistoryScreen.kt).

### Recipe 2: "Modify Credit Cards, Loan Accounts, or Liability Limits"

1. Update entity fields: [
   `AccountEntity.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/entity/AccountEntity.kt).
2. Update DAO queries: [
   `AccountDao.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/dao/AccountDao.kt).
3. Update repository: [
   `AccountRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/AccountRepository.kt).
4. Update form UI in [
   `AccountsNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/AccountsNavGraph.kt): [
   `CreateAccountScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/CreateAccountScreen.kt).
5. Update utilization card: [
   `CreditUtilizationCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/analytics/components/CreditUtilizationCard.kt).

### Recipe 3: "Modify Friend Loans, Lending / Borrowing, or Debt Settlements"

1. Update entity: [
   `DebtLoanEntity.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/entity/DebtLoanEntity.kt).
2. Update DAO: [
   `DebtLoanDao.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/dao/DebtLoanDao.kt).
3. Update repository & counterparty account linking: [
   `DebtLoanRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/DebtLoanRepository.kt).
4. Update ViewModel logic: [
   `DebtLoanViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/DebtLoanViewModel.kt).
5. Update UI screen: [
   `DebtLoanScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/DebtLoanScreen.kt)
   or [
   `CreateDebtLoanScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/CreateDebtLoanScreen.kt).

### Recipe 4: "Modify Transaction Entry, Double-Entry Legs, or Categories"

1. Double-entry legs logic: [
   `TransactionRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/TransactionRepository.kt) ->
   `insertTransaction()`.
2. Atomic write & balancing check: [
   `LedgerDao.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/dao/LedgerDao.kt) ->
   `insertBalancedTransaction()`.
3. Add Transaction screen & decomposed components: [
   `AddTransactionScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/AddTransactionScreen.kt), [
   `TransactionFormHeader.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/components/TransactionFormHeader.kt), [
   `TransactionPickerRow.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/components/TransactionPickerRow.kt).
4. Add Transaction ViewModel: [
   `AddTransactionViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/AddTransactionViewModel.kt).
5. Transaction detail view: [
   `TransactionDetailScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/TransactionDetailScreen.kt).
6. Routing: [
   `LedgerNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/LedgerNavGraph.kt).

### Recipe 5: "Modify Investment Position, Trading Charges, or Corporate Actions"

1. Trading execution or FIFO matching: [
   `InvestmentTradingEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/investment/InvestmentTradingEngine.kt).
2. Corporate action splits/dividends: [
   `CorporateActionProcessor.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/investment/CorporateActionProcessor.kt).
3. Fixed income maturity/settlement: [
   `FixedIncomeSettlementEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/investment/FixedIncomeSettlementEngine.kt).
4. Statutory charges formula: [
   `TradingChargesCalculator.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/utils/TradingChargesCalculator.kt).
5. Fixed income math: [
   `FixedIncomeCalculator.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/utils/FixedIncomeCalculator.kt).
6. Repository coordinator: [
   `InvestmentRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/InvestmentRepository.kt).
7. Trading screen & contract notes: [
   `TradingHistoryScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/TradingHistoryScreen.kt), [
   `TradeContractNoteSheet.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/TradeContractNoteSheet.kt).
8. Routing: [
   `InvestmentsNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/InvestmentsNavGraph.kt).

### Recipe 6: "Modify Virtual Envelopes, Cash Reconciliation, or Allocation Rules"

1. Pure allocation algorithms: [
   `EnvelopeAllocationEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/envelope/EnvelopeAllocationEngine.kt).
2. Liquid cash reconciliation invariant: [
   `EnvelopesViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/EnvelopesViewModel.kt) & [
   `LiquidReconciliationHeroCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/components/LiquidReconciliationHeroCard.kt).
3. Envelope database operations: [
   `EnvelopeDao.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/dao/EnvelopeDao.kt) & [
   `EnvelopeRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/EnvelopeRepository.kt).
4. Envelope UI & dialogs: [
   `EnvelopesScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/EnvelopesScreen.kt), [
   `DetailedEnvelopeCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/components/DetailedEnvelopeCard.kt), [
   `EnhancedFundEnvelopeDialog.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/components/EnhancedFundEnvelopeDialog.kt).
5. Routing: [
   `EnvelopesNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/EnvelopesNavGraph.kt).

### Recipe 7: "Modify Analytics, Charts, or Fiscal Year Filtering"

1. Fiscal year month boundaries: [
   `FiscalYearContext.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/utils/FiscalYearContext.kt).
2. Stats aggregation logic: [
   `StatsViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/analytics/StatsViewModel.kt).
3. Chart UI rendering: [
   `core/ui/charts/`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/charts/)
   (remember path pooling for Canvas charts!).
4. Analytics main screen: [
   `StatsScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/analytics/StatsScreen.kt).
5. Routing: [
   `SettingsNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/SettingsNavGraph.kt).

### Recipe 8: "Modify Bank Statement Import or Full Database Backup/Restore"

1. Bank statement streaming parser: [
   `BankStatementParser.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/data/portability/BankStatementParser.kt).
2. Import batch rollback: [
   `ImportBatchDao.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/dao/ImportBatchDao.kt) & [
   `DataPortabilityRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/DataPortabilityRepository.kt).
3. Database backup/restore engine: [
   `DatabaseBackupEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/data/portability/DatabaseBackupEngine.kt).
4. Portability UI & wizard components: [
   `DataPortabilityScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/DataPortabilityScreen.kt), [
   `StatementImportWizardTabContent.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/components/StatementImportWizardTabContent.kt), [
   `BackupRestoreTabContent.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/components/BackupRestoreTabContent.kt).
5. Routing: [
   `PortabilityNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/PortabilityNavGraph.kt).

### Recipe 9: "Modify UI Settings, Formatting, or CompositionLocals (Privacy, Dates, Scale, Currency)"

1. CompositionLocal definitions: [
   `core/ui/privacy/`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/privacy/):
    - Dynamic currency masking & scaling: [
      `FinancialPrivacyFormatter.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/privacy/FinancialPrivacyFormatter.kt)
      (`LocalFinancialPrivacyFormatter`, `LocalDateFormat`, `LocalCurrencySymbol`).
    - Zero-recomposition action dispatch: [
      `SettingsActions.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/privacy/SettingsActions.kt)
      (`LocalSettingsActions`).
    - Visual display options: [
      `UiPreferences.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/privacy/UiPreferences.kt)
      (`LocalUiPreferences`).
2. Root wiring: [
   `Theme.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/theme/Theme.kt)
   and [
   `App.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/App.kt).
3. Preferences persistence: [
   `AppSettingsDataStore.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/datastore/AppSettingsDataStore.kt).
4. Leaf component consumption: Use `LocalFinancialPrivacyFormatter.current`,
   `LocalDateFormat.current`, `LocalSettingsActions.current`, or `LocalUiPreferences.current`
   directly in leaf Composables without prop-drilling through ViewModels.

### Recipe 10: "Add a New Navigation Destination or Refactor Routes"

1. Define `@Serializable` route destination in [
   `AppRoutes.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/AppRoutes.kt).
2. Locate the corresponding domain graph in [
   `ui/navigation/graphs/`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/)
   (`AccountsNavGraph.kt`, `EnvelopesNavGraph.kt`, `InvestmentsNavGraph.kt`, `LedgerNavGraph.kt`,
   `PortabilityNavGraph.kt`, or `SettingsNavGraph.kt`).
3. Add `composable<AppRoutes.YourNewRoute>` entry inside the domain graph extension.
4. Keep [
   `App.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/App.kt)
   lean; never add full screen destinations directly into `App.kt`.

### Recipe 11: "Modify Taxation, Capital Gains, or Advance Tax Slabs"

1. Statutory slabs & indexation rules: [
   `CapitalGainsTaxEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/engine/CapitalGainsTaxEngine.kt), [
   `IndiaNewRegimeEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/engine/IndiaNewRegimeEngine.kt), [
   `IndiaOldRegimeEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/engine/IndiaOldRegimeEngine.kt), [
   `AdvanceTaxEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/engine/AdvanceTaxEngine.kt).
2. Data aggregation: [
   `TaxAndPnlViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/TaxAndPnlViewModel.kt) ->
   coordinates [
   `TransactionRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/TransactionRepository.kt)
   and [
   `InvestmentRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/InvestmentRepository.kt).
3. Primary screen & sub-cards: [
   `TaxAndPnlScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/TaxAndPnlScreen.kt)
   and components in [
   `feature/tax/components/`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/components/).
4. Routing: [
   `SettingsNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/SettingsNavGraph.kt)
   (`AppRoutes.TaxAndPnlRoute`).
5. Unit tests: [
   `TaxEngineTest.kt`](file:///d:/Projects/MoneyManager/app/src/test/java/com/fidluc/moneymanager/feature/tax/TaxEngineTest.kt).

### Recipe 12: "Modify Milestones, Gamification Badges, Streaks, or Test Lab"

1. Domain models & badge catalog: [
   `AchievementModels.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/achievements/AchievementModels.kt)
   (`BadgeTier`, `AchievementBadge`, `AchievementCategory`, `AchievementItem`).
2. Evaluation engine & simulation hooks: [
   `AchievementEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/achievements/AchievementEngine.kt).
3. Visual confetti & celebration dialogs: [
   `CanvasConfettiEffect.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/achievements/components/CanvasConfettiEffect.kt)
   and [
   `MilestoneCelebrationDialog.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/achievements/components/MilestoneCelebrationDialog.kt).
4. Trophy cabinet grid: [
   `AchievementsScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/achievements/AchievementsScreen.kt).
5. Debug test lab: [
   `AchievementTestLabScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/achievements/AchievementTestLabScreen.kt).
6. DataStore persistence: [
   `AppConfigDataStore.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/datastore/AppConfigDataStore.kt)
   and [
   `AppSettingsDataStore.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/datastore/AppSettingsDataStore.kt).
7. Routing: [
   `SettingsNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/SettingsNavGraph.kt)
   (`AppRoutes.AchievementsRoute`, `AppRoutes.AchievementTestLabRoute`).
8. Unit tests: [
   `AchievementEngineTest.kt`](file:///d:/Projects/MoneyManager/app/src/test/java/com/fidluc/moneymanager/core/achievements/AchievementEngineTest.kt).
