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

VM -->|Coordinates Data Streams|REPO
DE -->|Pure Domain Rules|REPO
REPO -->|Executes DB Transactions|ROOM
ROOM -->|CRUD & SQLite Aggregations|ENT
DS -->|Settings Streams ( Root Only )|CL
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
  `InvestmentsAssetsTab.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/InvestmentsAssetsTab.kt) -
  Nested in the Investments screen.
- **Capitalization Form**: [
  `AddCapitalizedAssetScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/AddCapitalizedAssetScreen.kt) -
  Full-screen form supporting down-payments, financing loan splits, and sinking fund reserve
  envelope linking.
    - Decomposed sections: [
      `CapitalizedAssetBasicFields.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/CapitalizedAssetBasicFields.kt), [
      `CapitalizedAssetDepreciationSection.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/CapitalizedAssetDepreciationSection.kt), [
      `CapitalizedAssetFinancingSection.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/CapitalizedAssetFinancingSection.kt).
- **Asset History & Amortization**: [
  `AssetHistoryScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/AssetHistoryScreen.kt) -
  Detailed depreciation schedule and historical maintenance log (with [
  `AssetHistoryCards.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/AssetHistoryCards.kt) & [
  `AssetHistoryTabs.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/AssetHistoryTabs.kt)).
- **Liquidation Route**: [
  `LiquidateAssetScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/LiquidateAssetScreen.kt) -
  Full-screen asset disposal with capital gain/loss calculation.
- **Cards & Dialogs**:
    - [
      `CapitalizedAssetCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/CapitalizedAssetCard.kt) -
      Asset item display card.
    - [
      `AssetMaintenanceHistorySheet.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/AssetMaintenanceHistorySheet.kt) -
      Maintenance expenditure bottom sheet.
    - [
      `DisposeAssetDialog.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/DisposeAssetDialog.kt) -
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
  `SinkingFundCalculator.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/utils/SinkingFundCalculator.kt) -
  Calculates required monthly reserve savings for asset replacement.
- [
  `FinancialMathUtils.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/utils/FinancialMathUtils.kt) -
  Double-precision financial rounding and arithmetic.

### Repositories

- [
  `AssetRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/AssetRepository.kt) -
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
  `CreateAccountScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/CreateAccountScreen.kt) -
  Handles liability account creation with credit limit, billing cycle date, and due date settings.
- **Account Drilldown**: [
  `AccountDetailScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/AccountDetailScreen.kt) -
  Complete transaction ledger statement for the liability account (decomposed into [
  `AccountDetailHeaderCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/components/AccountDetailHeaderCard.kt), [
  `AccountDetailTabs.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/components/AccountDetailTabs.kt),
  and [
  `AccountDetailSheets.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/components/AccountDetailSheets.kt)).
- **Investments Debts View**: [
  `InvestmentsDebtsTab.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/InvestmentsDebtsTab.kt) -
  Displays aggregate institutional liabilities vs friend loans.
- **Credit Card Widget**: [
  `CreditUtilizationCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/analytics/components/CreditUtilizationCard.kt) -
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
  `AccountRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/AccountRepository.kt) -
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

- **Primary Hub**: [
  `InvestmentsDebtsTab.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/InvestmentsDebtsTab.kt) -
  Debts & Loans tab inside Wealth displaying institutional loans, lent receivables, and borrowed
  payables with overdue alerts and native double-entry ledger settlement.
- **Loan & IOU Transaction Screens**:
    - [
      `LoanTransactionScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/LoanTransactionScreen.kt) -
      Full-screen loan payment / disbursal form (funding accounts filtered to liquid `BANK`/`CASH`).
    - [
      `PersonalDebtTransactionScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/PersonalDebtTransactionScreen.kt) -
      Unified 4-tab (`Lend`, `Receive`, `Borrow`, `Pay Back`) personal IOU screen with same-person
      Dr/Cr auto-netting (`CounterpartyNetItem`), contextual Info `ModalBottomSheet` (Dr, Cr,
      Auto-Netting, Good vs. Bad Debt), and funding accounts filtered to liquid `BANK`/`CASH`.
- **Creation Screen**: [
  `CreateDebtLoanScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/CreateDebtLoanScreen.kt) -
  Dedicated full-screen creation route (Zero Popup Rule) supporting loan origination mode ("New
  Disbursal" vs "Opening Balance"), tenure shortcuts (12m..240m), real-time EMI calculation,
  collateral asset linking, real DatePickerDialog calendar, and bank accounts.
- **Person Drilldown Screen**: [
  `PersonDebtDetailScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/PersonDebtDetailScreen.kt) -
  Dedicated counterparty drilldown screen displaying net position ("You Owe" vs "Owes You"),
  lifetime lending/borrowing statistics, monthly transaction breakdown, full filtered transaction
  history, inline debt settlement bottom sheet, and settled IOU reuse / reopen (`Lend More` /
  `Borrow Again` & `Reopen` action).
- **Bank Loan Drilldown Screen**: [
  `LoanDetailScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/LoanDetailScreen.kt) -
  Dedicated institutional loan drilldown displaying remaining liability, amortization progress,
  and collateral tabs (decomposed into [
  `LoanDetailTabsAndCards.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/components/LoanDetailTabsAndCards.kt)).
  collateral asset owner net equity ($Asset - Remaining Debt$), servicing breakdown (Principal vs
  Interest paid), and repayment ledger statement audit trail.
- **Smart EMI Repayment Component**: [
  `SmartEmiRepaymentSheet.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/components/SmartEmiRepaymentSheet.kt) -
  Modal bottom sheet for recording institutional loan EMI repayments with dual-field
  principal/interest split and 3-legged double-entry transaction posting.

### ViewModels & UiState

- **Hub ViewModel**: [
  `DebtLoanViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/DebtLoanViewModel.kt)
    - Key methods: `createLoan()`, `recordRepayment()`, `recordLoanEmiRepayment()`,
      `recordPersonalIouWithNetting()`, `writeOffBadDebt()`, `recoverBadDebt()`, `clearMessage()`.
- **Detail ViewModel (Personal)**: [
  `PersonDebtDetailViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/PersonDebtDetailViewModel.kt)
    - Key methods: `setTimeframeFilter()`, `recordRepayment()`, `recordAdditionalPrincipal()`,
      `reopenDebt()`.
- **Detail ViewModel (Bank Loans)**: [
  `LoanDetailViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/LoanDetailViewModel.kt)
    - Key methods: `recordLoanEmiRepayment()`.
- **Domain Engine**: [
  `LoanAmortizationEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/debt/LoanAmortizationEngine.kt)
    - Pure Kotlin zero-GC EMI calculation:
      $$\text{EMI} = \frac{P \cdot r \cdot (1+r)^n}{ (1+r)^n - 1}$$
    - Single-period interest estimation and smart principal/interest split.
- **UiStates**:
    - [
      `DebtLoanUiState.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/DebtLoanUiState.kt)
      (includes `BankLoanKpiUiState`, `DebtLoanBankLoansTabUiState`, and
      `DebtLoanExpenseCategoriesUiState`)
    - `PersonDebtDetailUiState` (defined inside [
      `PersonDebtDetailViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/PersonDebtDetailViewModel.kt))
    - `LoanDetailUiState` (defined inside [
      `LoanDetailViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/LoanDetailViewModel.kt))

### Repositories

- [
  `DebtLoanRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/DebtLoanRepository.kt) -
  Coordinates personal debt and institutional bank loan creation, opening balance equity funding,
  and 3-legged EMI repayment ledger transactions.
- [
  `AccountRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/AccountRepository.kt)
- [
  `AssetRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/AssetRepository.kt)

### Room DAOs & Entities

- **DAO**: [
  `DebtLoanDao.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/dao/DebtLoanDao.kt)
- **Entities**:
    - [
      `DebtLoanEntity.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/entity/DebtLoanEntity.kt)
      (Table: `debt_loans`, version 2 with `asset_id`, `tenure_months`, `payment_due_day`)
    - [
      `AccountEntity.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/entity/AccountEntity.kt)
      (Linked account with subtype `RECEIVABLE`, `PAYABLE`, or `LOAN`)

### Navigation Graph

- Hosted in [
  `AccountsNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/AccountsNavGraph.kt)
  and [
  `InvestmentsNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/InvestmentsNavGraph.kt):
    - `AppRoutes.InvestmentsRoute(initialTab = "DEBTS")` (Debts & Loans tab inside Wealth hub)
  -
  `AppRoutes.CreateDebtLoanRoute(initialType: String = "LENT_TO_OTHER", prefilledCounterpartyName: String? = null, debtLoanId: Long? = null)`
    - `AppRoutes.DebtDetailRoute(debtLoanId: Long? = null, accountId: Long? = null)` (Polymorphic
      counterparty drilldown)
    - `AppRoutes.LoanDetailRoute(debtLoanId: Long)` (Dedicated bank loan drilldown)

### Unit Tests

- [
  `DebtLoanDaoTest.kt`](file:///d:/Projects/MoneyManager/app/src/test/java/com/fidluc/moneymanager/database/DebtLoanDaoTest.kt)
- [
  `LoanAmortizationEngineTest.kt`](file:///d:/Projects/MoneyManager/app/src/test/java/com/fidluc/moneymanager/domain/debt/LoanAmortizationEngineTest.kt)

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
  `AddTransactionScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/AddTransactionScreen.kt) -
  Modularized with Quick Blueprint Action Bar (1-tap pills + Blueprint drawer), dynamic withholding
  & indirect tax rate resolution from active profile, and decomposed form sections & helpers:
    - [
      `AddTransactionBlueprintBar.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/components/AddTransactionBlueprintBar.kt)
    - [
      `AddTransactionPagerSection.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/components/AddTransactionPagerSection.kt)
    - [
      `AddTransactionSubmitHelper.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/components/AddTransactionSubmitHelper.kt)
    - [
      `AddTransactionModals.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/components/AddTransactionModals.kt)
    - [
      `SplitExpenseCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/components/SplitExpenseCard.kt) & [
      `SplitFriendPickerSheet.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/components/SplitFriendPickerSheet.kt) -
      Lightweight Split Expense (`Equal` / `Exact` shares) with all-contact Debtors & Creditors
      picker and automatic Dr/Cr netting via `PersonalDebtLedgerDelegate`.
  - [
      `TransactionFormHeader.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/components/TransactionFormHeader.kt) -
      Tab strip and amount input keypad.
      - [
        `TransactionPickerRow.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/components/TransactionPickerRow.kt) & [
        `SearchableBottomSheetSelector.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/components/SearchableBottomSheetSelector.kt) -
        Shared searchable bottom-sheet pickers for accounts, categories, envelopes, and brokers.
      - [
        `TransactionAdditionalDetailsCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/components/TransactionAdditionalDetailsCard.kt) -
        Optional Budget Envelope, asset-linked Capital Asset (shown only when asset-linked), and
        collapsed-by-default Tax & Fees (`InfoIconButton`).
      - [
        `CategoryDisplayHelper.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/components/CategoryDisplayHelper.kt)
- **Transaction Details**: [
  `TransactionDetailScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/TransactionDetailScreen.kt) -
  Complete ledger leg breakdown, envelope deductions, and void/reversal actions.
- **Recurring Transactions**:
    - [
      `ScheduledRulesScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/ScheduledRulesScreen.kt) -
      Recurring subscriptions, rent, salary rules (`modifier` first, `LocalDateFormat.current`).
    - [
      `CreateRecurringTransactionScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/CreateRecurringTransactionScreen.kt)
- **Saved Templates**:
    - [
      `SavedTemplatesScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/templates/SavedTemplatesScreen.kt) -
      1-Tap entry bookmark templates with drag-reordering, balanced double-entry booking preview
      (including withholding tax gross deductions `Net + Tax = Gross`), and dynamic
      currency-adaptive denomination chips.
    - [
      `CreateTemplateScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/templates/CreateTemplateScreen.kt) -
      Full-screen template creator supporting hybrid tax binding (inherit from active tax profile vs
      custom rate/mode).
    - [
      `TemplateDrawerBottomSheet.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/templates/components/TemplateDrawerBottomSheet.kt) -
      Quick Blueprint bottom sheet with debounced search and transaction type filter chips (`ALL`,
      `EXPENSE`, `INCOME`, `TRANSFER`).
- **Categories Hub**:
    - [
      `AccountsHubScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/AccountsHubScreen.kt)
      (Categories Tab) - Nested tabs decomposed into [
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
  `LedgerUiState.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/LedgerUiState.kt) -
  Purged of `dateFormatFlow` and `AppSettingsDataStore`.
- **Add Transaction**: [
  `AddTransactionViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/AddTransactionViewModel.kt)
- **Detail**: [
  `TransactionDetailViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/TransactionDetailViewModel.kt)
- **Recurring**: [
  `ScheduledRulesViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/ScheduledRulesViewModel.kt) -
  Purged of `currencySymbolFlow` and `AppSettingsDataStore`.
- **Templates**: [
  `SavedTemplatesViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/templates/SavedTemplatesViewModel.kt), [
  `SavedTemplatesUiState.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/templates/SavedTemplatesUiState.kt), [
  `CreateTemplateViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/templates/CreateTemplateViewModel.kt)
- **Categories Hub**: [
  `AccountCategoryHubViewModel`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/AccountsHubViewModel.kt) -
  Purged of `privacyMode` and `AppSettingsDataStore`.
- **Category Detail**: [
  `CategoryDetailViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/CategoryDetailViewModel.kt)

### Domain & Automation Engines

- [
  `StartupCatchUpEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/automation/StartupCatchUpEngine.kt) -
  Processes missed recurring transactions upon app startup.
- [
  `FinancialMathUtils.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/utils/FinancialMathUtils.kt)

### Repositories

- [
  `TransactionRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/TransactionRepository.kt) -
  Translates single-entry actions into balanced double-entry legs.
- [
  `RecurringTransactionRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/RecurringTransactionRepository.kt)
- [
  `TransactionBookmarkRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/TransactionBookmarkRepository.kt)
- [
  `TaxTemplateRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/TaxTemplateRepository.kt) -
  Coordinates regional tax profiles (`in_new_2024`, `us_federal_2024`, etc.) and default tax rates.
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
  `AddSecurityPositionScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/AddSecurityPositionScreen.kt) -
  Add Stocks, ETFs, Mutual Funds, Crypto, FDs, Bonds, Bullion (decomposed into [
  `SecurityEquityFieldsSection.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/SecurityEquityFieldsSection.kt), [
  `SecurityFixedIncomeSection.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/SecurityFixedIncomeSection.kt), [
  `SecurityFundingSection.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/SecurityFundingSection.kt)).
- **Stock Drilldown**: [
  `StockDetailScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/StockDetailScreen.kt) -
  Multi-broker aggregation, trade logs, corporate actions (with [
  `StockDetailCards.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/StockDetailCards.kt) & [
  `StockDetailSheets.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/StockDetailSheets.kt)).
- **Trading & Realized P&L**: [
  `TradingHistoryScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/TradingHistoryScreen.kt) -
  Realized P&L, contract notes, swing trade ledger (with [
  `TradingHistoryAnalytics.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/TradingHistoryAnalytics.kt) & [
  `TradingHistoryCards.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/TradingHistoryCards.kt)).
- **Record Trade**: [
  `RecordTradeScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/RecordTradeScreen.kt) -
  Dedicated full-screen destination for recording buy/sell executions and swing trades (with [
  `RecordTradeFormSections.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/RecordTradeFormSections.kt)).
- **Brokerage Drilldown**: [
  `BrokerDetailScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/BrokerDetailScreen.kt) -
  Broker cash ledger, holdings, and trade executions (with [
  `BrokerDetailComponents.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/BrokerDetailComponents.kt)).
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
      `TradeContractNoteScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/TradeContractNoteScreen.kt)
      (full-screen route `TradeContractNoteRoute`; replaces legacy sheet)
    - [
      `RecordCorporateActionScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/RecordCorporateActionScreen.kt)
      (full-screen route `RecordCorporateActionRoute`; replaces legacy sheet)
    - [
      `LiquidateFixedIncomeScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/LiquidateFixedIncomeScreen.kt)
      (full-screen route `LiquidateFixedIncomeRoute`; replaces legacy dialog)
    - [
      `CloseSwingTradeDialog.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/CloseSwingTradeDialog.kt)
    - [
      `UpdateSecurityPriceDialog.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/UpdateSecurityPriceDialog.kt)

### ViewModels & UiState

- **Portfolio ViewModel, Delegates & State Holder**: [
  `InvestmentsViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/InvestmentsViewModel.kt), [
  `InvestmentsUiState.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/InvestmentsUiState.kt), [
  `InvestmentsAssetDelegate.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/InvestmentsAssetDelegate.kt), [
  `InvestmentsTradeDelegate.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/InvestmentsTradeDelegate.kt), [
  `InvestmentsPortfolioStateHolder.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/InvestmentsPortfolioStateHolder.kt)
- **Stock Detail ViewModel**: [
  `StockDetailViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/StockDetailViewModel.kt)
- **Trade Execution Delegate**: [
  `PortfolioTradingDelegate.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/PortfolioTradingDelegate.kt)

### Domain & Zero-GC Engines (`domain/investment/`)

- [
  `FixedIncomeSettlementEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/investment/FixedIncomeSettlementEngine.kt) -
  Fixed income maturity liquidation, accrued interest calculations, and bank ledger settlements.
- [
  `CorporateActionProcessor.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/investment/CorporateActionProcessor.kt) -
  Stock splits, bonus issues, cash & reinvested dividends, and book value recalibration.
- [
  `InvestmentTradingEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/investment/InvestmentTradingEngine.kt) -
  Unified trading facade orchestrating [
  `SecurityTradeExecutionEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/investment/SecurityTradeExecutionEngine.kt)
  (buy/sell orders, FIFO lot matching, statutory charges, portfolio ingestion via [
  `SecurityPortfolioImportHelper.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/investment/SecurityPortfolioImportHelper.kt))
  and [
  `SwingTradeLifecycleEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/investment/SwingTradeLifecycleEngine.kt)
  (open, partial/full close, and holding reclassification).
- [
  `FixedIncomeCalculator.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/utils/FixedIncomeCalculator.kt) -
  Compound/Simple interest and maturity payouts for FDs/Bonds.
- [
  `TradingChargesCalculator.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/utils/TradingChargesCalculator.kt) -
  Indian statutory charges (STT, GST, SEBI turnover, Stamp duty).

### Repositories

- [
  `InvestmentRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/InvestmentRepository.kt) -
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

- **Primary Screen Tab**: [
  `EnvelopesTabContent.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/components/EnvelopesTabContent.kt)
    - Privacy Eye toggle button wired to `LocalSettingsActions.current.togglePrivacyMode()`.
  - Hosted within `AccountsHubScreen` as the Virtual Envelopes tab.
- **Decomposed Components & Dialogs (`feature/envelopes/components/` &
  `feature/accounts/components/`)**:
    - [
      `GoalItemCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/components/GoalItemCard.kt) -
      Savings target card with progress bar.
    - [
      `EnvelopeHeroCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/components/EnvelopeHeroCard.kt)
    - [
      `InteractiveEnvelopeCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/components/InteractiveEnvelopeCard.kt) -
      Interactive card for budget envelopes with quick actions.
    - [
      `InterEnvelopeTransferSheet.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/components/InterEnvelopeTransferSheet.kt) -
      Dedicated bottom sheet for instant fund reallocations between envelopes.
    - [
      `EnhancedFundEnvelopeDialog.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/components/EnhancedFundEnvelopeDialog.kt)
    - [
      `EnvelopeActionDialogs.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/components/EnvelopeActionDialogs.kt)
    - [
      `EnvelopeMovementItem.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/components/EnvelopeMovementItem.kt)
- **Drilldown Screen**: [
  `EnvelopeDetailScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/EnvelopeDetailScreen.kt) -
  Chronological cash movement audit ledger (decomposed to 343 lines).
- **Envelope Form**: [
  `CreateEnvelopeScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/CreateEnvelopeScreen.kt) -
  Seed initial balances, rollover policies, anti-stealing flags.
- **Allocation Rules Hub**: [
  `EnvelopeRulesScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/EnvelopeRulesScreen.kt) -
  Rules grouped by income category.
- **Rule Builder**: [
  `CreateEnvelopeRuleScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/CreateEnvelopeRuleScreen.kt) -
  Form for fixed amount or percentage feeder rules.
- **Financial Goals**: [
  `CreateGoalScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/CreateGoalScreen.kt) -
  Savings target creation.
- **Cards**:
    - [
      `LiquidReconciliationHeroCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/components/LiquidReconciliationHeroCard.kt) -
      Reconciles physical bank cash vs virtual envelope claims.
    - [
      `EnvelopeSummaryCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/components/EnvelopeSummaryCard.kt)

### ViewModels & UiState

- **Envelopes**: [
  `EnvelopesViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/EnvelopesViewModel.kt), [
  `EnvelopesUiState.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/EnvelopesUiState.kt) -
  Purged of `privacyMode` and `AppSettingsDataStore`.
- **Detail**: [
  `EnvelopeDetailViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/EnvelopeDetailViewModel.kt)
- **Rules**: [
  `EnvelopeRulesViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/EnvelopeRulesViewModel.kt)
- **Rule Builder**: [
  `CreateEnvelopeRuleViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/CreateEnvelopeRuleViewModel.kt)

### Domain Engine

- [
  `EnvelopeAllocationEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/envelope/EnvelopeAllocationEngine.kt) -
  Pure Kotlin allocation engine for percentage and formula splits.

### Repositories

- [
  `EnvelopeRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/EnvelopeRepository.kt) -
  Envelopes, rules, and inter-bucket transfers.
- [
  `GoalRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/GoalRepository.kt) -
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
      (Table: `financial_goals`)

### Navigation Graph

- Hosted in [
  `EnvelopesNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/EnvelopesNavGraph.kt):
    - `AppRoutes.AccountCategoryHubRoute` *(Envelopes tab)*
    - `AppRoutes.EnvelopeDetailRoute(envelopeId: Long)`
    - `AppRoutes.CreateEnvelopeRoute(envelopeId: Long?)`
  - `AppRoutes.EnvelopeRulesRoute(filterCategoryId: Long? = null)` *(auto-expands & scrolls to
    target category)*
  -
  `AppRoutes.CreateEnvelopeRuleRoute(categoryId: Long?, ruleId: Long?, envelopeId: Long? = null)`
  *(preselects target envelope when launched from Envelope Detail)*
    - `AppRoutes.CreateGoalRoute` *(legacy — standalone goals consolidated into `SAVINGS_GOAL`
      envelopes)*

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
    - Lightweight coordinator shell with 3-tab architecture: `"Health"` (`StatsOverviewTabContent`),
      `"Split"` (`BreakdownTabContent`), and `"Trends"` (`TrendsTabContent`), with deferred
      StateFlow collection inside `HorizontalPager` and custom range selection via
      `MoneyManagerDateRangeSheet`.
    - TopAppBar actions include direct Privacy Eye toggle, contextual `InfoIconButton`, and
      Financial Reports shortcut.
- **Cards & Sub-components (`feature/analytics/components/`)**:
    - [
      `StatsOverviewTabContent.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/analytics/components/StatsOverviewTabContent.kt) -
      All-time position glance: Net Worth Hero card, proportional wealth allocation track (Cash,
      Physical, Securities, Debt), 2x2 metric grid (Total Assets, Total Liabilities, Shares
      Unrealized P&L, Cumulative Asset Depreciation), revolving credit card exposure, and navigation
      action strips to Trading P&L and Taxation.
    - [
      `BreakdownTabContent.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/analytics/components/BreakdownTabContent.kt) -
      Period presets (`Month`, `Quarter`, `FY`, `Custom` via `MoneyManagerDateRangeSheet`),
      comparison baselines (`vs Prev Period`, `vs Last Year`, `vs Custom`), domain slicers (Expenses
      vs Income Streams), MTD pace, cash disposition, and 10-row category drilldown.
    - [
      `TrendsTabContent.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/analytics/components/TrendsTabContent.kt) -
      Multi-range cash flow trends (`3M`, `6M`, `12M`, `FY`, `Custom`), `Bar | Line | Combo` chart
      modes (`VisoColumnChart` / `VisoLineChart` / `VisoComboChart`), `ComparePeriodsCard`, and
      expandable period rows.
    - [
      `CategoryTransactionSheet.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/analytics/components/CategoryTransactionSheet.kt) -
      Modal bottom sheet displaying detailed transactions for a selected category without disrupting
      the ranking list.
    - [
      `CreditUtilizationCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/analytics/components/CreditUtilizationCard.kt) -
      High-contrast credit utilization breakdown with dynamic currency formatting via
      `LocalFinancialPrivacyFormatter.current`.
- **High-Performance Chart Library (`core/ui/charts/`)**:
    - [
      `CustomCanvasPieChart.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/charts/CustomCanvasPieChart.kt) -
      Path pooling enabled (zero object re-allocation per draw pass).
    - [
      `OceanWaveChartCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/charts/OceanWaveChartCard.kt) -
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

- **ViewModels**: [
  `StatsHealthViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/analytics/StatsHealthViewModel.kt), [
  `StatsSplitViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/analytics/StatsSplitViewModel.kt), [
  `StatsTrendsViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/analytics/StatsTrendsViewModel.kt) -
  Focused per-tab ViewModels with `WhileSubscribed(5000L)`, scalar SQLite aggregation, and
  `Dispatchers.Default` computation.
- **UiState**: [
  `StatsUiState.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/analytics/StatsUiState.kt) -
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

## 9. Feature Domain 8: Data Portability, Bank Statements & Financial Reports (

`feature/portability`, `feature/statements`, `feature/reports`)

Handles offline data freedom across three decoupled domains: full AES-256 encrypted database
snapshot backup/restore with Google Drive cloud sync, multi-format bank statement parsing
(CSV/OFX/QIF) with interactive column mapping and atomic batch rollback, and formal financial
reports (P&L, Balance Sheet, Ledger Audits) with fiscal year filtering.

### 8A. Data Portability & AES-256 Vault Backups (`feature/portability`)

- **Primary Screen**: [
  `DataPortabilityScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/DataPortabilityScreen.kt) -
  Vault dashboard managing full database backup creation, encrypted export to SAF file storage,
  restore workflows, and cloud sync status.
- **Decomposed Cards & Dialogs (`feature/portability/components/`)**:
    - [
      `VaultOverviewCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/components/VaultOverviewCard.kt) -
      Database size metrics, last backup timestamp, and total records summary.
    - [
      `QuickBackupCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/components/QuickBackupCard.kt) -
      One-tap local snapshot creation with automatic timestamped file naming.
    - [
      `GoogleDriveBackupCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/components/GoogleDriveBackupCard.kt) -
      Enterprise Google Drive integration card showing sync status, account auth state, real account
      email, dynamic last-synced timestamp (`lastSyncedTimestamp` StateFlow), 1-tap manual backup,
      and `CollapsibleDriveBackupList` (displays 3 most recent cloud backups by default with a "Show
      N more" / "Show less" toggle). Developer GCP notices are omitted from end-user UI.
    - [
      `LocalBackupsListCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/components/LocalBackupsListCard.kt) -
      Interactive list of on-device snapshots with restore, share, and delete actions.
    - [
      `ExternalFileBackupCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/components/ExternalFileBackupCard.kt) -
      Storage Access Framework (SAF) file picker invocation for exporting, restoring external
      database snapshots, and archiving fiscal year `.db` snapshots. Hosted inside the collapsed
      "Advanced" accordion on the portability screen.
    - [
      `BackupRestoreTabContent.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/components/BackupRestoreTabContent.kt) -
      De-cluttered and re-prioritized backup and restore tab container structured with clear section
      headers: **Vault Overview** -> **Cloud Backup** (Google Drive prioritized first) -> **Local
      Snapshots** -> **Advanced** (Storage Access Framework export & restore tucked inside a
      collapsed animated accordion with chevron toggle).
    - [
      `PortabilityProgressDialog.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/components/PortabilityProgressDialog.kt) -
      Progress indicator for long-running encryption, compression, and snapshot operations.
    - [
      `BackupPasswordDialog.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/components/BackupPasswordDialog.kt) -
      AES-256 passphrase prompt with confirmation and password strength validation.
    - [
      `RestoreConfirmationDialog.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/components/RestoreConfirmationDialog.kt) -
      Safety confirmation modal detailing snapshot metadata, schema version, and overwrite warnings.
    - [
      `RestoreModeBottomSheet.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/components/RestoreModeBottomSheet.kt) -
      Options for complete overwrite vs incremental reconciliation restore.
  - **Versioned `.db` Snapshot & Compare Merge (`DatabaseBackupEngine` / `DatabaseMergeEngine`)**:
    Every `.db` / `.db.enc` export stamps a monotonic `export_version`, `device_id`, and
    `exported_at` into `export_metadata` (pre-prod Room stays at `version = 1`,
    `ALL_MIGRATIONS = emptyArray()`). Smart Merge runs
    `prepareMergePreview` (O (1)-memory SQL `COUNT` diff) and displays `MergeComparePreviewDialog`
    in `DataPortabilityScreen.kt` before committing `(id, updated_at)` account/transaction updates
    and 250-row chunked inserts.
  - **Streaming Fiscal-Year `.xlsx` Export (`ExcelWorkbookGenerator` /
    `FinancialReportsScreen`)**:
    Uses `SheetStream` (`v1.1.0`) to stream `Summary_Accounts` (Opening, Inflows, Outflows, Net
    Change, Closing + `SUM` formulas), `Profit_and_Loss`, `Balance_Sheet`, `Summary_Envelopes`
    (Opening Balance, Allocated, Spent, Net Change, Closing Balance + `TOTAL` `SUM` row), and
    non-empty `MMM_yyyy` monthly sheets in 250-row pages (`is_voided = 0`).
- **ViewModel & UiState**:
    - **ViewModel**: [
      `DataPortabilityViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/DataPortabilityViewModel.kt) -
      Coordinates database snapshots, SAF export/restore, and Google Drive cloud sync. Toggling
      auto-backup cleanly schedules/cancels `GoogleDriveAutoBackupWorker` via
      `GoogleDriveAutoBackupScheduler` without eager immediate uploads. Observes and persists the
      authenticated user's real email into `AppSettingsDataStore.driveAccountEmailFlow` and clears
      it on disconnect. Exposes sliced StateFlows (`backupUiState`, `isLoading`, `userMessage`).
    - **UiState**: [
      `DataPortabilityUiState.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/DataPortabilityUiState.kt) -
      Immutable `PortabilityBackupUiState` exposing `activeAccountCount`, `categoryCount`,
      `transactionCount`, `lastBackupTimestamp`, `localBackups`, `isEncryptionEnabled`,
      `fiscalYearLabel`, `isDriveConnected`, `driveAccountEmail`, `isDriveBusy`, `driveBackups`,
      `isAutoDriveBackupEnabled`, and `lastDriveSyncTimestamp`.

### 8B. Bank Statement Ingestion & Batch Rollback (`feature/statements`)

- **Primary Screen**: [
  `StatementImportScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/statements/StatementImportScreen.kt) -
  Interactive multi-step statement ingestion wizard supporting CSV, TSV, and OFX bank feeds with
  account pre-filtering.
- **Wizard Step Components (`feature/statements/components/`)**:
    - [
      `StatementTargetFileStep.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/statements/components/StatementTargetFileStep.kt) -
      Step 1: Document selection, MIME type verification, automatic delimiter detection, and target
      account selection.
    - [
      `StatementColumnMappingStep.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/statements/components/StatementColumnMappingStep.kt) -
      Step 2: Interactive column binding (Date, Amount, Inflow/Outflow indicator, Payee,
      Description, Reference).
    - [
      `StatementPreviewCommitStep.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/statements/components/StatementPreviewCommitStep.kt) -
      Step 3: Sandbox preview with search, filter chips (`All`, `Uncategorized`, `Inflow`,
      `Outflow`, `Dups`, `Ready`), `Advanced` mode toggle, `Re-run Match`, multi-select bulk triage,
      optional Closing Balance reconciliation, `Save & Exit`, and atomic Room batch commit.
  - [
    `SandboxClassificationSheet.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/statements/components/SandboxClassificationSheet.kt) -
    Searchable `ModalBottomSheet` replacing dropdown menus with Quick Picks, grouped Transfers
    (*Brokers & Investments*, *Friends & P2P*, *Loans & Credit Cards*, *Bank & Cash*), and (when
    `Advanced` is ON) **Asset Service** (`linkedAssetId`) linking, keyword batch rules, and
    `Ignore / Skip`.
- **ViewModel & UiState**:
    - **ViewModel**: [
      `StatementImportViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/statements/StatementImportViewModel.kt)
    - **UiState**: [
      `StatementImportUiState.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/statements/StatementImportUiState.kt)

### 8C. Financial Reports & Tax Statements (`feature/reports`)

- **Primary Screen**: [
  `FinancialReportsScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/reports/FinancialReportsScreen.kt) -
  Generates downloadable, printable, and shareable financial statements (P&L Statements, Balance
  Sheets, Cash Flow Statements, and Full General Ledger Audit Trails) formatted in CSV and text.
- **ViewModel & UiState**:
    - **ViewModel**: [
      `FinancialReportsViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/reports/FinancialReportsViewModel.kt)
    - **UiState**: [
      `FinancialReportsUiState.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/reports/FinancialReportsUiState.kt)

### Cloud Backup & Auto-Sync Engine (`core/cloud/`)

- [
  `GoogleDriveBackupManager.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/cloud/GoogleDriveBackupManager.kt) -
  App-specific `drive.file` / `MoneyManager Backups` storage manager supporting optional AES-256
  encrypted manual snapshots and raw `.db` auto-backups using Google Identity Services (GIS)
  `AuthorizationClient` and Drive API v3. Asynchronously
  resolves the authenticated user's real email via
  `Drive.about().get().setFields("user(emailAddress)")`, manages `lastSyncedTimestamp` StateFlow,
  supports custom remote file naming, and coordinates live upload, download, and deletion.
- [
  `GoogleDriveSyncCoordinator.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/cloud/GoogleDriveSyncCoordinator.kt) -
  Coordinates authorization tokens, remote metadata listing, upload/download streams, and quota
  tracking. Enforces human-readable backup file naming (`mmbackup_yyyyMMdd_HHmm.db[.enc]`).
- [
  `GoogleDriveConfig.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/cloud/GoogleDriveConfig.kt) & [
  `DriveBackupMetadata.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/cloud/model/DriveBackupMetadata.kt) -
  Configuration constants and metadata descriptors for remote cloud snapshots.
- [
  `GoogleDriveAutoBackupScheduler.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/cloud/worker/GoogleDriveAutoBackupScheduler.kt) & [
  `GoogleDriveAutoBackupWorker.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/cloud/worker/GoogleDriveAutoBackupWorker.kt) -
  AndroidX WorkManager periodic background worker (every 24h, 2h flex) with `NetworkType.CONNECTED`
  and battery-not-low constraints. Enforces strict age-based rolling retention
  (`BACKUP_MAX_AGE_MS = 5 days`), queries fresh metadata via `syncCloudBackups()` to prevent stale
  reads, guarantees that the most recent backup is always preserved, and currently uploads
  unencrypted snapshots (`password = null`, `isEncrypted = false`) following the standard
  `mmbackup_yyyyMMdd_HHmm.db` naming pattern.

### Engines & Parsers (`core/data/portability/`)

- [
  `BankStatementParser.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/data/portability/BankStatementParser.kt) -
  Streaming parser for bank statements.
- [
  `CsvReportGenerator.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/data/portability/CsvReportGenerator.kt) -
  Generates CSV statements and fiscal reports.
- [
  `DatabaseBackupEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/data/portability/DatabaseBackupEngine.kt) -
  Full SQLite database snapshot backup and restore orchestrator, delegating to [
  `BackupCryptoHelper.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/data/portability/BackupCryptoHelper.kt), [
  `BackupSqliteValidator.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/data/portability/BackupSqliteValidator.kt),
  and [
  `DatabaseMergeEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/data/portability/DatabaseMergeEngine.kt).
- [
  `LocalAutoBackupScheduler.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/data/portability/LocalAutoBackupScheduler.kt) & [
  `LocalAutoBackupWorker.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/data/portability/LocalAutoBackupWorker.kt) -
  Periodic daily WorkManager backup writing unencrypted SQLite snapshots into the user's selected
  SAF `Backups/` workspace folder.
- [
  `CalendarDayDeduplicator.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/data/portability/CalendarDayDeduplicator.kt) & [
  `FuzzyDuplicateMatcher.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/data/portability/FuzzyDuplicateMatcher.kt) -
  1-to-1 same-day duplicate detection across both committed Ledger entries and pending Sandbox rows
  (catching duplicate charges within the same imported statement), paired with ±2-day fuzzy
  settlement-lag matching.
- [
  `DataPortabilityModels.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/data/portability/DataPortabilityModels.kt)

### Repositories

- [
  `DataPortabilityRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/DataPortabilityRepository.kt)
- [
  `AccountRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/AccountRepository.kt)
- [
  `TransactionRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/TransactionRepository.kt)

### Room DAOs & Entities

- **DAO**: [
  `ImportBatchDao.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/dao/ImportBatchDao.kt)
- **Entity**: [
  `ImportBatchEntity.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/entity/ImportBatchEntity.kt)
  (Table: `import_batches`)

### Navigation Graph

- Hosted in [
  `PortabilityNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/PortabilityNavGraph.kt):
    - `AppRoutes.DataPortabilityRoute` - Vault dashboard, local/drive backups.
    - `AppRoutes.FinancialReportsRoute` - Financial reports & exports.
    - `AppRoutes.StatementImportRoute(targetAccountId: Long?)` - Multi-step bank statement wizard.

### Unit Tests

- [
  `ImportBatchDaoTest.kt`](file:///d:/Projects/MoneyManager/app/src/test/java/com/fidluc/moneymanager/database/ImportBatchDaoTest.kt)

---

## 10. Feature Domain 9: Taxation & Annual Profit/Loss (Universal Multi-Jurisdiction Engine, Capital Gains & Advance Tax)

Calculates international and Indian income tax compliance parameterized by customizable regional tax
profile templates (India Old/New, US Federal Single/Married, UK HMRC, Global Custom). Evaluates
progressive marginal tax brackets, statutory standard allowances, Section 87A rebate marginal
relief, surcharges, and statutory cess. Computes short-term vs long-term equity and asset capital
gains, tracks quarterly Advance Tax milestone installment schedules with statutory threshold safety,
and provides interactive side-by-side regime comparison.

### UI Screens & Components

- **Primary Screen**: [
  `TaxAndPnlScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/TaxAndPnlScreen.kt)
- **Full-Screen Editor**: [
  `TaxTemplateEditorScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/TaxTemplateEditorScreen.kt) -
  Dedicated full-screen universal tax profile editor providing a visual Multi-Row slab builder and
  raw JSON editor with live syntax validation for creating, modifying, and cloning custom tax
  templates without bottom-sheet viewport clipping.
- **Cards & Dialogs (`feature/tax/components/`)**:
    - **Active Profile Banner & Modal Switcher**: Displays current tax profile, allows 1-tap
      switching across India New/Old, US, UK, and Custom templates, and provides a benchmark
      comparator picker.
    - **Universal Progressive Tax Assessment Card**: 6 core metrics (Gross Operating Income, Taxable
      Income, Standard Allowance, Total Liability, Prepaid/Withheld Credits, Net Tax Payable /
      Estimated Refund).
    - [
      `TaxPnlOverviewCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/components/TaxPnlOverviewCard.kt) -
      Annual gross income, deductions, taxable total, and recommended tax regime badge.
    - [
      `CapitalGainsCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/components/CapitalGainsCard.kt) -
      Short-term (STCG) vs Long-term (LTCG) asset gains with jurisdiction-configurable annual
      exemptions, intra-year STCL set-off, optional prior-year STCL/LTCL carry-forward inputs, and
      unabsorbed loss tracking.
    - [
      `RegimeComparisonCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/components/RegimeComparisonCard.kt) -
      Dynamic side-by-side tax slab breakdown and differential comparison between the active tax
      profile and an alternative benchmark profile, computing net savings and optimal regime
      recommendations.
    - [
      `AdvanceTaxCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/components/AdvanceTaxCard.kt) -
      Universal milestone installment tracking (Q1-Q4) parameterized by regional statutory
      schedules,
      threshold safety checks, `HelpTopic.ADVANCE_TAX`, and opt-in WorkManager deadline reminders
      (`TaxReminderWorker` / `TaxReminderScheduler`).
    - [
      `RecordAdvanceTaxBottomSheet.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/components/RecordAdvanceTaxBottomSheet.kt) -
      Universal installment tax payment recording bottom sheet with dynamic milestone targets and
      payment references.
    - [
      `DeductionEditorDialog.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/components/DeductionEditorDialog.kt) -
      Itemized deduction inputs (80C, 80D, 80CCD, HRA, home loan interest, and regional allowances).
    - [
      `TaxPolicyConfigDialog.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/components/TaxPolicyConfigDialog.kt) -
      Statutory limits and tax policy configuration modal.
    - [
      `TaxHarvestingCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/components/TaxHarvestingCard.kt) -
      Unrealized gains/losses tax-loss harvesting advisory.

### ViewModels & UiState

- **ViewModels**: [
  `TaxRegimesViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/TaxRegimesViewModel.kt), [
  `TaxPnlFlowsViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/TaxPnlFlowsViewModel.kt)
- **UiState**: [
  `TaxAndPnlUiState.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/TaxAndPnlUiState.kt)

### Domain Engines (`domain/tax/`)

- [
  `UniversalTaxEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/tax/UniversalTaxEngine.kt) -
  Parameterized progressive bracket tax engine supporting finite bracket excess fallback, Section
  87A rebate marginal relief, and surtax/cess.
- [
  `UniversalCapitalGainsEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/tax/UniversalCapitalGainsEngine.kt) -
  Multi-asset capital gains calculator evaluating equity, bullion, and debt holding periods against
  regional statutory rules.
- [
  `UniversalAdvanceTaxEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/tax/UniversalAdvanceTaxEngine.kt) -
  Installment milestone calculator honoring statutory liability thresholds and zero-liability
  fulfillment.
- [
  `TaxProfileParser.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/tax/TaxProfileParser.kt) -
  Pure Kotlin serialization (`kotlinx.serialization.json.Json`) parser for regional tax profiles.
- [
  `UniversalTaxModels.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/tax/UniversalTaxModels.kt) -
  `@Serializable` domain models: `TaxProfileModel`, `TaxBracketModel`, `CapitalGainsRuleModel`,
  `AdvanceTaxMilestoneModel`.
- [
  `CapitalGainsTaxEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/tax/CapitalGainsTaxEngine.kt) -
  Legacy Indian STCG (20%) & LTCG (12.5% over ₹1.25L) computation.
- [
  `IndiaNewRegimeEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/tax/IndiaNewRegimeEngine.kt) -
  Indian FY 2024-25 / 2025-26 default regime engine.
- [
  `IndiaOldRegimeEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/tax/IndiaOldRegimeEngine.kt) -
  Indian traditional regime engine with Chapter VI-A deductions.
- [
  `AdvanceTaxEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/tax/AdvanceTaxEngine.kt) -
  Indian quarterly installment schedules and Section 234B/234C interest liability.
- [
  `TaxModels.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/tax/TaxModels.kt)

### Repositories

- [
  `TaxTemplateRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/TaxTemplateRepository.kt) -
  Manages reactive tax profile flows, active template switching, and default seeding.
- Coordinates [
  `TransactionRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/TransactionRepository.kt)
  and [
  `InvestmentRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/InvestmentRepository.kt).

### Room DAOs & Entities

- **DAO**: [
  `TaxTemplateDao.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/dao/TaxTemplateDao.kt)
- **Entity**: [
  `TaxTemplateEntity.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/entity/TaxTemplateEntity.kt)
  (Table: `tax_templates`, 8 seeded templates including `sg_iras_2024` and `au_ato_2024`; supports
  full DB/JSON adaptive rule flags via `TaxProfileParser.parseFullProfileJson()` /
  `serializeFullProfileJson()` and proportional `C5`/`C8` cess export in `ExcelWorkbookGenerator`).

### Navigation Graph

- Hosted in [
  `SettingsNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/SettingsNavGraph.kt):
    - `AppRoutes.TaxAndPnlRoute`

### Unit Tests

- [
  `UniversalTaxEngineTest.kt`](file:///d:/Projects/MoneyManager/app/src/test/java/com/fidluc/moneymanager/feature/tax/UniversalTaxEngineTest.kt) -
  Comprehensive unit test suite for India New/Old, US Federal Single, UK HMRC Personal Allowance,
  finite bracket fallbacks, and Kotlin serialization parity.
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
  `AchievementsScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/achievements/AchievementsScreen.kt) -
  Adaptive responsive grid (`GridCells.Adaptive(minSize = 158.dp)`), 5-tier streak checkpoint
  ladder, category filter chips ("All", "Habits", "Safety", "Discipline", "Wealth"), and metallic
  badge cards (decomposed into [
  `AchievementsComponents.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/achievements/components/AchievementsComponents.kt) & [
  `AchievementsDetailSheet.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/achievements/components/AchievementsDetailSheet.kt)).
- **Dedicated Debug Test Lab**: [
  `AchievementTestLabScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/qalab/AchievementTestLabScreen.kt) -
  Gated strictly by `BuildConfig.DEBUG`. Features 1-tap test triggers for all milestone
  celebrations, fast streak simulator (1d, 7d, 30d, 90d, 180d, 365d, 0d), and batch state
  unlock/reset controls.
- **Celebration Dialog & Particle Animation (`core/achievements/components/`)**:
    - [
      `MilestoneCelebrationDialog.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/achievements/components/MilestoneCelebrationDialog.kt) -
      "Executive Metallic Prestige" brushed gold styling, 2.5dp metallic border gradient, radial
      sunburst glow, tier-themed action button ("Proudly Achieved"), and deferred `graphicsLayer`
      animations.
    - [
      `CanvasConfettiEffect.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/achievements/components/CanvasConfettiEffect.kt) -
      Zero-allocation multi-shape particle loop (rotating 4-point starburst flares, diamond
      sparkles, metallic ribbons, and dots) using pre-allocated particle pools.
    - [
      `MilestoneProgressHeroCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/dashboard/components/MilestoneProgressHeroCard.kt) -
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
  `AchievementEngineTest.kt`](file:///d:/Projects/MoneyManager/app/src/test/java/com/fidluc/moneymanager/core/achievements/AchievementEngineTest.kt) -
  Tests onboarding suppression, daily active streak preservation, 5-tier streak evaluation,
  simulation, and batch reset operations.

---

## 12. Feature Domain 11: Core Framework, Security, Settings & Shared Infrastructure

Cross-cutting infrastructure supporting all feature domains.

### Root UI & Modular Navigation Graphs (`ui/navigation/graphs/`)

- [
  `MainActivity.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/MainActivity.kt) -
  Entry point activity handling biometric lifecycle and edge-to-edge.
- [
  `MoneyManagerApplication.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/MoneyManagerApplication.kt) -
  Application container providing manual dependency injection.
- [`App.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/App.kt) -
  Refactored from 1,122 lines down to 184 lines. Hosts `Scaffold`, `MoneyManagerTheme`, and
  delegates navigation routes to 7 modular graph extensions:
    - [
      `AccountsNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/AccountsNavGraph.kt) -
      Accounts, categories, debts, loans.
    - [
      `EnvelopesNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/EnvelopesNavGraph.kt) -
      Envelopes hub, detail, creation, rules, goals.
    - [
      `InvestmentsNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/InvestmentsNavGraph.kt) -
      Portfolio, positions, stock detail, asset capitalization.
    - [
      `LedgerNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/LedgerNavGraph.kt) -
      Transaction journal, recurring rules, templates, calculator.
    - [
      `OnboardingNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/OnboardingNavGraph.kt) -
      Onboarding flow.
    - [
      `PortabilityNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/PortabilityNavGraph.kt) -
      Data portability, backups, statement imports.
    - [
      `SettingsNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/SettingsNavGraph.kt) -
      Dashboard/Stats, settings screen.
- [
  `AppRoutes.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/AppRoutes.kt) -
  Type-safe `@Serializable` navigation destination definitions.
- [
  `AppBottomNavBar.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/AppBottomNavBar.kt) -
  Bottom navigation bar with active route highlight.

### Centralized CompositionLocal Settings (`core/ui/privacy/` & `ui/theme/`)

- [
  `Theme.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/theme/Theme.kt) -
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
  `BiometricAuthManager.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/security/BiometricAuthManager.kt) -
  Hardware biometric prompt coordinator.
- [
  `BiometricSecurityManager.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/security/BiometricSecurityManager.kt) -
  App lock lifecycle and background timer.
- [
  `BiometricLockOverlay.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/security/BiometricLockOverlay.kt) -
  Full-screen biometric unlock barrier.

### Preferences & DataStore

- [
  `AppSettingsDataStore.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/datastore/AppSettingsDataStore.kt) -
  User preferences: theme, currency symbol, date format, privacy scaler mode, fiscal year start
  month.
- [
  `AppConfigDataStore.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/datastore/AppConfigDataStore.kt) -
  System config: onboarding completed flag, last backup timestamp.

### SQLite Database & Migrations

- [
  `MoneyManagerDatabase.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/MoneyManagerDatabase.kt) -
  Room database definition with all DAOs and tables.
- [
  `RoomTypeConverters.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/converter/RoomTypeConverters.kt)
- [
  `DatabaseMigrations.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/migration/DatabaseMigrations.kt) -
  Pre-production unified schema baseline holder (version 1, zero migrations required).
- [
  `DatabaseSeeder.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/DatabaseSeeder.kt) & [
  `DefaultDataSeeder.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/DefaultDataSeeder.kt)
- [
  `AccountFiscalSnapshotDao.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/dao/AccountFiscalSnapshotDao.kt) & [
  `AccountFiscalSnapshotEntity.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/entity/AccountFiscalSnapshotEntity.kt) - $O (1)$
  fiscal closing balance snapshots.

### Contextual Plain-English Help System (`core/ui/help/` & `core/ui/components/`)

- [
  `HelpTopic.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/help/HelpTopic.kt) -
  Centralized 27-topic plain-English help registry (`HelpCategory` + `HelpTopic`).
- [
  `InfoIconButton.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/help/InfoIconButton.kt) -
  Reusable `ⓘ` button (`compact` and standard variants) launching [
  `FeatureInfoBottomSheet.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/components/FeatureInfoBottomSheet.kt).

### Auxiliary Screens

- **Settings**: [
  `SettingsScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/settings/SettingsScreen.kt), [
  `SettingsViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/settings/SettingsViewModel.kt)
- **Archived Items Hub**: [
  `ArchivedItemsScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/settings/ArchivedItemsScreen.kt) -
  Full-screen searchable archive for Accounts, Categories, and Envelopes with restore & drilldown.
- **Help & Financial Glossary**: [
  `HelpGlossaryScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/settings/HelpGlossaryScreen.kt) -
  Searchable, category-filterable glossary powered by `HelpTopic`.
- **Full-Screen Calendar & Wealth Actions**: [
  `CalendarScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/CalendarScreen.kt), [
  `LoanDebtAssetHubScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/LoanDebtAssetHubScreen.kt)
- **Debug QA Labs (`feature/qalab/`, `BuildConfig.DEBUG` gated)**: [
  `TestSettingsScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/qalab/TestSettingsScreen.kt), [
  `AchievementTestLabScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/qalab/AchievementTestLabScreen.kt), [
  `CapitalTestLabScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/qalab/CapitalTestLabScreen.kt)
- **Financial Calculator**: [
  `CalculatorScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/calculator/CalculatorScreen.kt)
- **Onboarding**: [
  `OnboardingScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/onboarding/OnboardingScreen.kt)
- **Baseline Profiles (`:baselineprofile` Module)**:
    - [
      `baselineprofile/build.gradle.kts`](file:///d:/Projects/MoneyManager/baselineprofile/build.gradle.kts) -
      Macrobenchmark/Baseline Profile test module (`androidx.baselineprofile` `1.6.0-alpha03` for
      AGP `9.5.2`).
    - [
      `BaselineProfileGenerator.kt`](file:///d:/Projects/MoneyManager/baselineprofile/src/main/java/com/fidluc/moneymanager/baselineprofile/BaselineProfileGenerator.kt) -
      Generates cold startup and tab navigation ART profiles (`androidx.profileinstaller` `1.4.1` in
      `:app`).

---

## 13. Master Quick-Reference Lookup Matrix

| Feature / Domain                  | Main Composable Screen                                                                                                                                | ViewModel                                                               | Repository                                                               | Domain Engine / DAO                                                                                                                             | Primary Entity                                                    | Nav Graph Extension      |
|:----------------------------------|:------------------------------------------------------------------------------------------------------------------------------------------------------|:------------------------------------------------------------------------|:-------------------------------------------------------------------------|:------------------------------------------------------------------------------------------------------------------------------------------------|:------------------------------------------------------------------|:-------------------------|
| **Physical Assets**               | `AddCapitalizedAssetScreen`, `AssetHistoryScreen`                                                                                                     | `InvestmentsViewModel`                                                  | `AssetRepository`                                                        | `AssetDao`                                                                                                                                      | `AssetHoldingEntity`, `DepreciationScheduleEntity`                | `InvestmentsNavGraph.kt` |
| **Liabilities & Credit**          | `CreateAccountScreen`, `InvestmentsDebtsTab`                                                                                                          | `AccountCategoryHubViewModel`                                           | `AccountRepository`                                                      | `AccountDao`                                                                                                                                    | `AccountEntity` (`LIABILITY`)                                     | `AccountsNavGraph.kt`    |
| **Debts & Borrowing**             | `InvestmentsDebtsTab`, `CreateDebtLoanScreen`, `PersonDebtDetailScreen`, `LoanDetailScreen`, `LoanTransactionScreen`, `PersonalDebtTransactionScreen` | `DebtLoanViewModel`, `PersonDebtDetailViewModel`, `LoanDetailViewModel` | `DebtLoanRepository`                                                     | `DebtLoanDao`                                                                                                                                   | `DebtLoanEntity`, `AccountEntity`                                 | `InvestmentsNavGraph.kt` |
| **Transactions & Ledger**         | `LedgerScreen`, `AddTransactionScreen`                                                                                                                | `LedgerViewModel`, `AddTransactionViewModel`                            | `TransactionRepository`                                                  | `LedgerDao`                                                                                                                                     | `JournalEntryEntity`, `LedgerEntryEntity`, `TransactionFtsEntity` | `LedgerNavGraph.kt`      |
| **Recurring Rules**               | `ScheduledRulesScreen`, `CreateRecurringTransactionScreen`                                                                                            | `ScheduledRulesViewModel`                                               | `RecurringTransactionRepository`                                         | `RecurringTransactionDao`                                                                                                                       | `RecurringTransactionEntity`                                      | `LedgerNavGraph.kt`      |
| **1-Tap Templates**               | `SavedTemplatesScreen`, `CreateTemplateScreen`                                                                                                        | `SavedTemplatesViewModel`, `CreateTemplateViewModel`                    | `TransactionBookmarkRepository`, `TaxTemplateRepository`                 | `TransactionBookmarkDao`                                                                                                                        | `TransactionBookmarkEntity`                                       | `LedgerNavGraph.kt`      |
| **Categories Hub**                | `AccountsHubScreen`, `CreateCategoryScreen`                                                                                                           | `AccountCategoryHubViewModel`, `CategoryDetailViewModel`                | `AccountRepository`                                                      | `AccountDao`                                                                                                                                    | `AccountEntity` (`INCOME`/`EXPENSE`)                              | `AccountsNavGraph.kt`    |
| **Portfolio & Stocks**            | `InvestmentsScreen`, `StockDetailScreen`                                                                                                              | `InvestmentsViewModel`, `StockDetailViewModel`                          | `InvestmentRepository`                                                   | `InvestmentTradingEngine`, `CorporateActionProcessor`, `InvestmentDao`                                                                          | `InvestmentPositionEntity`, `InvestmentTradeEntity`               | `InvestmentsNavGraph.kt` |
| **Trading & P&L**                 | `TradingHistoryScreen`                                                                                                                                | `InvestmentsViewModel`                                                  | `InvestmentRepository`                                                   | `InvestmentTradingEngine`, `InvestmentTradeDao`                                                                                                 | `InvestmentTradeEntity`                                           | `InvestmentsNavGraph.kt` |
| **Fixed Income**                  | `InvestmentsOverviewTab`                                                                                                                              | `InvestmentsViewModel`                                                  | `InvestmentRepository`                                                   | `FixedIncomeSettlementEngine`, `InvestmentDao`                                                                                                  | `InvestmentPositionEntity`                                        | `InvestmentsNavGraph.kt` |
| **Virtual Envelopes**             | `EnvelopesTabContent`, `EnvelopeDetailScreen`                                                                                                         | `AccountCategoryHubViewModel`, `EnvelopeDetailViewModel`                | `EnvelopeRepository`                                                     | `EnvelopeAllocationEngine`, `EnvelopeDao`                                                                                                       | `EnvelopeEntity`, `EnvelopeTransactionEntity`                     | `EnvelopesNavGraph.kt`   |
| **Envelope Rules**                | `EnvelopeRulesScreen`, `CreateEnvelopeRuleScreen`                                                                                                     | `EnvelopeRulesViewModel`, `CreateEnvelopeRuleViewModel`                 | `EnvelopeRepository`                                                     | `EnvelopeAllocationEngine`, `EnvelopeDao`                                                                                                       | `EnvelopeRuleEntity`                                              | `EnvelopesNavGraph.kt`   |
| **Savings Goals** *(Legacy)*      | `CreateGoalScreen` *(consolidated into `SAVINGS_GOAL` envelopes)*                                                                                     | `EnvelopesViewModel`                                                    | `GoalRepository`                                                         | `GoalDao`                                                                                                                                       | `GoalEntity`                                                      | `EnvelopesNavGraph.kt`   |
| **Analytics & Stats**             | `StatsScreen` (`DashboardScreen`)                                                                                                                     | `StatsHealthViewModel`, `StatsSplitViewModel`, `StatsTrendsViewModel`   | `AccountRepository`, `TransactionRepository`                             | `AccountDao`, `LedgerDao`                                                                                                                       | `AccountEntity`, `LedgerEntryEntity`                              | `SettingsNavGraph.kt`    |
| **Data Portability**              | `DataPortabilityScreen`                                                                                                                               | `DataPortabilityViewModel`                                              | `DataPortabilityRepository`                                              | `DatabaseBackupEngine`, `GoogleDriveBackupManager`                                                                                              | `ImportBatchEntity`                                               | `PortabilityNavGraph.kt` |
| **Statement Ingestion**           | `StatementImportScreen`                                                                                                                               | `StatementImportViewModel`                                              | `DataPortabilityRepository`, `AccountRepository`                         | `BankStatementParser`, `ImportBatchDao`                                                                                                         | `ImportBatchEntity`                                               | `PortabilityNavGraph.kt` |
| **Financial Reports**             | `FinancialReportsScreen`                                                                                                                              | `FinancialReportsViewModel`                                             | `DataPortabilityRepository`, `AppSettingsDataStore`                      | `CsvReportGenerator`                                                                                                                            | `JournalEntryEntity`, `LedgerEntryEntity`                         | `PortabilityNavGraph.kt` |
| **Taxation & Universal Profiles** | `TaxAndPnlScreen`, `TaxTemplateEditorScreen`                                                                                                          | `TaxRegimesViewModel`, `TaxPnlFlowsViewModel`                           | `TaxTemplateRepository`, `TransactionRepository`, `InvestmentRepository` | `UniversalTaxEngine`, `UniversalCapitalGainsEngine`, `UniversalAdvanceTaxEngine`, `TaxProfileParser`, `TaxTemplateDao`, `CapitalGainsTaxEngine` | `TaxTemplateEntity`                                               | `SettingsNavGraph.kt`    |
| **Milestones & Badges**           | `AchievementsScreen`                                                                                                                                  | None (direct engine flow)                                               | `AppConfigDataStore`, `AppSettingsDataStore`                             | `AchievementEngine`                                                                                                                             | None                                                              | `SettingsNavGraph.kt`    |
| **Milestone Test Lab**            | `AchievementTestLabScreen`                                                                                                                            | None                                                                    | `AppConfigDataStore`                                                     | `AchievementEngine`                                                                                                                             | None                                                              | `SettingsNavGraph.kt`    |
| **QA Lab & Test Hub**             | `TestSettingsScreen`                                                                                                                                  | `TestSettingsViewModel`                                                 | DataStore + Database                                                     | `DatabaseStats`, `DatabaseSeeder`, `AchievementEngine`                                                                                          | Multiple Entities                                                 | `SettingsNavGraph.kt`    |
| **Archived Items & Glossary**     | `ArchivedItemsScreen`, `HelpGlossaryScreen`                                                                                                           | `SettingsViewModel`, `LedgerViewModel`                                  | `AccountRepository`, `EnvelopeRepository`, `TransactionRepository`       | `HelpTopic`, `InfoIconButton`, `AccountDao`, `EnvelopeDao`                                                                                      | `AccountEntity`, `EnvelopeEntity`                                 | `SettingsNavGraph.kt`    |
| **Settings**                      | `SettingsScreen`                                                                                                                                      | `SettingsViewModel`                                                     | DataStore + Database                                                     | Multiple DAOs                                                                                                                                   | Multiple Entities                                                 | `SettingsNavGraph.kt`    |
| **Financial Calc**                | `CalculatorScreen`                                                                                                                                    | None (Inline Compose state)                                             | None                                                                     | None                                                                                                                                            | None                                                              | `LedgerNavGraph.kt`      |
| **Onboarding**                    | `OnboardingScreen`                                                                                                                                    | None (State in DataStore)                                               | `AppConfigDataStore`                                                     | None                                                                                                                                            | None                                                              | `OnboardingNavGraph.kt`  |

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

### Recipe 3: "Modify Friend Loans, Lending / Borrowing, or Bank Loan EMIs"

1. Update entity & migrations: [
   `DebtLoanEntity.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/entity/DebtLoanEntity.kt)
   and [
   `DatabaseMigrations.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/migration/DatabaseMigrations.kt).
2. Update DAO & tuples: [
   `DebtLoanDao.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/dao/DebtLoanDao.kt)
   and [
   `DatabaseTuples.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/model/DatabaseTuples.kt).
3. Update amortization engine: [
   `LoanAmortizationEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/debt/LoanAmortizationEngine.kt).
4. Update repository & 3-legged double-entry repayment: [
   `DebtLoanRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/DebtLoanRepository.kt).
5. Update ViewModel logic: [
   `DebtLoanViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/DebtLoanViewModel.kt), [
   `PersonDebtDetailViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/PersonDebtDetailViewModel.kt),
   and [
   `LoanDetailViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/LoanDetailViewModel.kt).
6. Update UI screens & sheets: [
   `InvestmentsDebtsTab.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/InvestmentsDebtsTab.kt), [
   `CreateDebtLoanScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/CreateDebtLoanScreen.kt), [
   `PersonDebtDetailScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/PersonDebtDetailScreen.kt), [
   `LoanDetailScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/LoanDetailScreen.kt), [
   `LoanTransactionScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/LoanTransactionScreen.kt), [
   `PersonalDebtTransactionScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/PersonalDebtTransactionScreen.kt),
   and [
   `SmartEmiRepaymentSheet.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/components/SmartEmiRepaymentSheet.kt).
7. Routing: [
   `AppRoutes.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/AppRoutes.kt), [
   `InvestmentsNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/InvestmentsNavGraph.kt),
   and [
   `AccountsNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/AccountsNavGraph.kt).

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
   `AccountCategoryHubViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/AccountCategoryHubViewModel.kt) & [
   `LiquidReconciliationHeroCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/components/LiquidReconciliationHeroCard.kt).
3. Envelope database operations: [
   `EnvelopeDao.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/dao/EnvelopeDao.kt) & [
   `EnvelopeRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/EnvelopeRepository.kt).
4. Envelope UI & dialogs: [
   `EnvelopesTabContent.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/components/EnvelopesTabContent.kt), [
   `EnhancedFundEnvelopeDialog.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/components/EnhancedFundEnvelopeDialog.kt).
5. Routing: [
   `EnvelopesNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/EnvelopesNavGraph.kt).

### Recipe 7: "Modify Analytics, Charts, or Fiscal Year Filtering"

1. Fiscal year month boundaries: [
   `FiscalYearContext.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/utils/FiscalYearContext.kt).
2. Stats aggregation logic: [
   `StatsHealthViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/analytics/StatsHealthViewModel.kt), [
   `StatsSplitViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/analytics/StatsSplitViewModel.kt), [
   `StatsTrendsViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/analytics/StatsTrendsViewModel.kt).
3. Chart UI rendering: [
   `core/ui/charts/`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/charts/)
   (remember path pooling for Canvas charts!).
4. Analytics main screen: [
   `StatsScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/analytics/StatsScreen.kt).
5. Routing: [
   `SettingsNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/SettingsNavGraph.kt).

### Recipe 8: "Modify Bank Statement Import, Financial Reports, or Full Database Backup/Restore"

1. Bank statement streaming parser & wizard (`feature/statements`):
    - Streaming parser: [
      `BankStatementParser.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/data/portability/BankStatementParser.kt).
    - Ingestion wizard & steps: [
      `StatementImportScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/statements/StatementImportScreen.kt), [
      `StatementTargetFileStep.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/statements/components/StatementTargetFileStep.kt), [
      `StatementColumnMappingStep.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/statements/components/StatementColumnMappingStep.kt), [
      `StatementPreviewCommitStep.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/statements/components/StatementPreviewCommitStep.kt).
    - ViewModel & State: [
      `StatementImportViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/statements/StatementImportViewModel.kt), [
      `StatementImportUiState.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/statements/StatementImportUiState.kt).
    - Import batch rollback: [
      `ImportBatchDao.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/dao/ImportBatchDao.kt) & [
      `DataPortabilityRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/DataPortabilityRepository.kt).
2. Financial reports & fiscal statements (`feature/reports`):
    - Screen & ViewModel: [
      `FinancialReportsScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/reports/FinancialReportsScreen.kt), [
      `FinancialReportsViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/reports/FinancialReportsViewModel.kt).
    - Generator: [
      `CsvReportGenerator.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/data/portability/CsvReportGenerator.kt).
3. Database backup & restore vault (`feature/portability`):
    - Engine: [
      `DatabaseBackupEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/data/portability/DatabaseBackupEngine.kt).
    - Google Drive sync: [
      `GoogleDriveBackupManager.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/cloud/GoogleDriveBackupManager.kt), [
      `GoogleDriveSyncCoordinator.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/cloud/GoogleDriveSyncCoordinator.kt).
    - Screen & cards: [
      `DataPortabilityScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/DataPortabilityScreen.kt), [
      `VaultOverviewCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/components/VaultOverviewCard.kt), [
      `BackupRestoreTabContent.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/components/BackupRestoreTabContent.kt).
    - ViewModel & State: [
      `DataPortabilityViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/DataPortabilityViewModel.kt), [
      `DataPortabilityUiState.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/DataPortabilityUiState.kt).
4. Routing:
    - Hosted in [
      `PortabilityNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/PortabilityNavGraph.kt):
      `AppRoutes.DataPortabilityRoute`, `AppRoutes.FinancialReportsRoute`, and
      `AppRoutes.StatementImportRoute`.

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

### Recipe 11: "Modify Taxation, Universal Tax Templates, Capital Gains, or Advance Tax Slabs"

1. Universal Multi-Jurisdiction Engine & Profile Parser:
    - Progressive bracket calculator: [
      `UniversalTaxEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/tax/UniversalTaxEngine.kt).
    - Multi-asset capital gains calculator: [
      `UniversalCapitalGainsEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/tax/UniversalCapitalGainsEngine.kt).
    - Milestone installment scheduler: [
      `UniversalAdvanceTaxEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/tax/UniversalAdvanceTaxEngine.kt).
    - Pure Kotlin serialization profile parser: [
      `TaxProfileParser.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/tax/TaxProfileParser.kt).
    - Domain models: [
      `UniversalTaxModels.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/tax/UniversalTaxModels.kt).
2. Regional Profile Persistence & Room Tables:
    - Tax template entity: [
      `TaxTemplateEntity.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/entity/TaxTemplateEntity.kt)
      (Table: `tax_templates`).
    - Tax template DAO: [
      `TaxTemplateDao.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/dao/TaxTemplateDao.kt).
    - Reactive repository: [
      `TaxTemplateRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/TaxTemplateRepository.kt).
    - Pre-seeded profiles in database: [
      `DefaultDataSeeder.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/DefaultDataSeeder.kt).
3. Legacy Indian Regimes & statutory indexation rules: [
   `CapitalGainsTaxEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/tax/CapitalGainsTaxEngine.kt), [
   `IndiaNewRegimeEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/tax/IndiaNewRegimeEngine.kt), [
   `IndiaOldRegimeEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/tax/IndiaOldRegimeEngine.kt), [
   `AdvanceTaxEngine.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/domain/tax/AdvanceTaxEngine.kt).
4. Data aggregation & ViewModels: [
   `TaxRegimesViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/TaxRegimesViewModel.kt), [
   `TaxPnlFlowsViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/TaxPnlFlowsViewModel.kt) ->
   coordinates [
   `TaxTemplateRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/TaxTemplateRepository.kt), [
   `TransactionRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/TransactionRepository.kt),
   and [
   `InvestmentRepository.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/repository/InvestmentRepository.kt).
5. Primary screen & editor components: [
   `TaxAndPnlScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/TaxAndPnlScreen.kt), [
   `TaxTemplateEditorScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/TaxTemplateEditorScreen.kt),
   and sub-components in [
   `feature/tax/components/`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/components/)
   (`TaxBracketBuilderTab.kt`, `TaxJsonEditorTab.kt`, `UniversalTaxProgressiveCard.kt`,
   `RegimeComparisonCard.kt`, `CapitalGainsCard.kt`, `AdvanceTaxCard.kt`).
6. Routing: [
   `SettingsNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/SettingsNavGraph.kt)
   (`AppRoutes.TaxAndPnlRoute`, `AppRoutes.TaxTemplateEditorRoute`).
7. Unit tests: [
   `UniversalTaxEngineTest.kt`](file:///d:/Projects/MoneyManager/app/src/test/java/com/fidluc/moneymanager/feature/tax/UniversalTaxEngineTest.kt)
   and [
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
   `AchievementTestLabScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/qalab/AchievementTestLabScreen.kt).
6. DataStore persistence: [
   `AppConfigDataStore.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/datastore/AppConfigDataStore.kt)
   and [
   `AppSettingsDataStore.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/datastore/AppSettingsDataStore.kt).
7. Routing: [
   `SettingsNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/SettingsNavGraph.kt)
   (`AppRoutes.AchievementsRoute`, `AppRoutes.AchievementTestLabRoute`).
8. Unit tests: [
   `AchievementEngineTest.kt`](file:///d:/Projects/MoneyManager/app/src/test/java/com/fidluc/moneymanager/core/achievements/AchievementEngineTest.kt).

### Recipe 13: "Debug Seeding, QA Testing Lab, and Database Diagnostics"

1. QA Hub Composable & ViewModel:
    - Screen: [
      `TestSettingsScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/qalab/TestSettingsScreen.kt).
    - ViewModel: [
      `TestSettingsViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/qalab/TestSettingsViewModel.kt).
2. Seeding & Database Invariants:
    - Comprehensive test seeder (all 19 entities, double-entry verification, relative timeline): [
      `DatabaseSeeder.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/DatabaseSeeder.kt).
    - Minimal default seeder (system accounts, base categories, default tax templates): [
      `DefaultDataSeeder.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/DefaultDataSeeder.kt).
    - Live entity record counter: [
      `DatabaseStats.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/DatabaseStats.kt).
3. Routing:
    - [
      `SettingsNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/SettingsNavGraph.kt)
      (`AppRoutes.TestSettingsRoute`).

### Recipe 14: "Low-Budget Device Optimization & Architecture Health Standards"

1. Technical Audit Reference:
    - Comprehensive file-by-file audit report: [
      `FULL_CODEBASE_AUDIT_REPORT.md`](file:///d:/Projects/MoneyManager/FULL_CODEBASE_AUDIT_REPORT.md).
2. Compose Compiler Stability Standards:
    - All state collections in `*UiState` data classes strictly use `ImmutableList<T>` /
      `ImmutableSet<T>` from `kotlinx.collections.immutable` to enable Compose compiler skipping on
      ARM Cortex-A53/A55 devices.
3. Canvas Zero-Allocation Drawing:
    - High-performance canvas components ([
      `SparklineComponent.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/charts/SparklineComponent.kt), [
      `OceanWaveChartCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/charts/OceanWaveChartCard.kt))
      must cache `Brush`, `Path`, and `FloatArray` primitives outside the `onDraw` scope to
      eliminate GC nursery pauses at 60/120 FPS.
4. Storage & Query Optimization:
    - Eliminate $N+1$ query loops across Room DAOs; batch SQLite insertions and merge queries in
      sets of 100–250 items to minimize eMMC 5.1 random I/O latency.
5. Responsive Viewport Adaptation:
    - Implement `exitUntilCollapsed` nested scrolling on detail screens ([
      `AccountDetailScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/AccountDetailScreen.kt))
      to preserve at least 50% screen height for scrollable list items on 720p HD displays.
6. ViewModel Factory DSL, Zero-Boxing & `derivedStateOf`:
    - All 27 ViewModel factories use `viewModelFactory { initializer { ... } }` DSL (no
      `@Suppress("UNCHECKED_CAST")` boilerplate).
    - Wrap multi-double `remember(...)` derivations in unboxed `private data class` holders and wrap
      list/tab aggregations (e.g., [
      `InvestmentsPortfolioTab.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/InvestmentsPortfolioTab.kt), [
      `InvestmentsDebtsTab.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/InvestmentsDebtsTab.kt))
      in `derivedStateOf`.
7. Room Snapshot Isolation & Flow Deduplication:
    - All multi-table `JOIN` / subquery `@Query` methods in DAOs use `@Transaction`; all Repository
      `observe*` `Flow` boundaries apply `.distinctUntilChanged()`.
8. Baseline Profiles (Default Library Profiles vs. Custom App Profile):
    - `:baselineprofile` ([
      `BaselineProfileGenerator.kt`](file:///d:/Projects/MoneyManager/baselineprofile/src/main/java/com/fidluc/moneymanager/baselineprofile/BaselineProfileGenerator.kt)) +
      `androidx.profileinstaller` in `:app`.
    - **Default vs. Custom**: Release builds automatically receive AndroidX/Compose library profiles
      (and Google Play Cloud Profiles once published with traffic), whereas Debug builds do not use
      AOT profiles. Running `.\gradlew.bat :app:generateBaselineProfile` on a connected
      device/emulator (API 28+) generates `baseline-prof.txt` for Money Manager's own Kotlin classes
      (`MainActivity`, `App.kt`, Room DB, Vico charts, primary tabs) so sideloaded Release APKs and
      day-1 Play installs also get install-time AOT compilation.
9. Recent UX, Navigation & CI Additions:
    - **Cash-Perspective P2P/Loan Cards & Inflow/Outflow**:
      [
      `StandardTransactionCard.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/components/StandardTransactionCard.kt)
      (`resolveTransferPresentation` + [
      `StandardTransactionCardHelperTest.kt`](file:///d:/Projects/MoneyManager/app/src/test/java/com/fidluc/moneymanager/core/ui/components/StandardTransactionCardHelperTest.kt))
      and [
      `PersonDebtDetailViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/PersonDebtDetailViewModel.kt)
      ([
      `PersonDebtDetailViewModelTest.kt`](file:///d:/Projects/MoneyManager/app/src/test/java/com/fidluc/moneymanager/feature/debts/PersonDebtDetailViewModelTest.kt)).
    - **Parent Category Direct Transactions & Subcategory Migration**:
      [
      `CategoryDetailScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/CategoryDetailScreen.kt),
      [
      `CategoryDetailViewModel.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/CategoryDetailViewModel.kt),
      [
      `CreateCategoryScreen.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/CreateCategoryScreen.kt),
      [
      `LedgerDao.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/data/database/dao/LedgerDao.kt)
      (`reassignCategoryTransactions`).
    - **Bottom-Bar & Accounts Manage Navigation**:
      [
      `AppBottomNavBar.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/AppBottomNavBar.kt)
      and
      [
      `AccountsNavGraph.kt`](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/AccountsNavGraph.kt)
      (`popUpTo<AppRoutes.LedgerRoute>`).
    - **CI Lint & Migration Parity**:
      [`ci.yml`](file:///d:/Projects/MoneyManager/.github/workflows/ci.yml) and
      [
      `DATABASE_MIGRATION_AND_BACKUP_PARITY.md`](file:///d:/Projects/MoneyManager/.agent/rules/DATABASE_MIGRATION_AND_BACKUP_PARITY.md).

