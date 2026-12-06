# Money Manager — Full App UI & Screen-to-File Map

A complete, human-readable guide mapping **every visible screen, tab, sheet, and feature in the
app** to its exact Kotlin file (s), so you never have to guess where any UI or logic lives.

---

## 1. Bottom Navigation Bar (5 Top-Level Tabs)

Defined
in [AppBottomNavBar.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/AppBottomNavBar.kt) |
Root
Shell: [App.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/App.kt)

| Bottom Nav Label | Route (`AppRoutes.kt`)    | Primary Screen File                                                                                                                         | What It Contains                                                                                                    |
|:-----------------|:--------------------------|:--------------------------------------------------------------------------------------------------------------------------------------------|:--------------------------------------------------------------------------------------------------------------------|
| **Ledger**       | `LedgerRoute`             | [LedgerScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/LedgerScreen.kt)                | Daily transactions stream, calendar grid, search, and add transaction FAB                                           |
| **Accounts**     | `AccountCategoryHubRoute` | [AccountsHubScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/AccountsHubScreen.kt)    | 3 sub-tabs: **Accounts**, **Categories**, **Envelopes**                                                             |
| **Wealth**       | `InvestmentsRoute`        | [InvestmentsScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/InvestmentsScreen.kt) | 4 sub-tabs: **Overview (Net Worth)**, **Portfolio (Stocks/MFs/FDs)**, **Assets (Gold/Physical)**, **Debts (Loans)** |
| **Stats**        | `DashboardRoute`          | [StatsScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/analytics/StatsScreen.kt)               | 2 sub-tabs: **Overview** and **Breakdown** (monthly category spending/income)                                       |
| **Settings**     | `SettingsRoute`           | [SettingsScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/settings/SettingsScreen.kt)          | Currency, number scale, fiscal year, biometrics, backups, reports, tax, achievements                                |

---

## 2. Ledger & Daily Money Flow (`feature/ledger`, `feature/templates`, `feature/calculator`)

| What You See in App                               | File                                                                                                                                                                                                                                                                          | ViewModel                                                                                                                                                |
|:--------------------------------------------------|:------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|:---------------------------------------------------------------------------------------------------------------------------------------------------------|
| **Ledger Stream & Calendar Grid**                 | [LedgerScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/LedgerScreen.kt)                                                                                                                                                  | [LedgerViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/LedgerViewModel.kt)                       |
| **Add / Edit Transaction**                        | [AddTransactionScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/AddTransactionScreen.kt) (+ `AddTransactionBlueprintBar.kt`, `AddTransactionPagerSection.kt`, `AddTransactionSubmitHelper.kt`, `AddTransactionModals.kt`) | [AddTransactionViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/AddTransactionViewModel.kt)       |
| **Transaction Detail (Double-Entry Legs & Void)** | [TransactionDetailScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/TransactionDetailScreen.kt)                                                                                                                            | [TransactionDetailViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/TransactionDetailViewModel.kt) |
| **Scheduled / Recurring Rules**                   | [ScheduledRulesScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/ScheduledRulesScreen.kt)                                                                                                                                  | [ScheduledRulesViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/ScheduledRulesViewModel.kt)       |
| **Create Recurring Rule**                         | [CreateRecurringTransactionScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/CreateRecurringTransactionScreen.kt)                                                                                                          | [ScheduledRulesViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/ledger/ScheduledRulesViewModel.kt)       |
| **Saved 1-Tap Templates**                         | [SavedTemplatesScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/templates/SavedTemplatesScreen.kt)                                                                                                                               | [SavedTemplatesViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/templates/SavedTemplatesViewModel.kt)    |
| **Create / Edit Template**                        | [CreateTemplateScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/templates/CreateTemplateScreen.kt)                                                                                                                               | [CreateTemplateViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/templates/CreateTemplateViewModel.kt)    |
| **Quick Blueprint Drawer (Sheet)**                | [TemplateDrawerBottomSheet.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/templates/components/TemplateDrawerBottomSheet.kt)                                                                                                          | —                                                                                                                                                        |
| **Full-Screen Calculator**                        | [CalculatorScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/calculator/CalculatorScreen.kt)                                                                                                                                      | Inline Compose state                                                                                                                                     |

---

## 3. Accounts, Categories & Virtual Envelopes (`feature/accounts`, `feature/envelopes`)

### Sub-Tabs Inside
**Accounts** ([AccountsHubScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/AccountsHubScreen.kt))

- **Accounts
  sub-tab:** [AccountsTabContent.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/components/AccountsTabContent.kt)
  (*Cash & Banks*, *Credit Cards*, *Loans & Payables*, *Money Lent (Receivables)*, *Investments &
  Other*)
- **Categories
  sub-tab:** [CategoriesTabContent.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/components/CategoriesTabContent.kt)
- **Envelopes
  sub-tab:** [EnvelopesTabContent.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/components/EnvelopesTabContent.kt) + [LiquidReconciliationHeroCard.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/components/LiquidReconciliationHeroCard.kt)

### Create, Edit & Drilldown Screens

| What You See in App                                            | File                                                                                                                                                                                                                            | ViewModel                                                                                                                                                     |
|:---------------------------------------------------------------|:--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|:--------------------------------------------------------------------------------------------------------------------------------------------------------------|
| **Add Account Type Picker (Sheet)**                            | [AddAccountTypeSelectionSheet.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/components/AddAccountTypeSelectionSheet.kt)                                                       | —                                                                                                                                                             |
| **Create / Edit Account**                                      | [CreateAccountScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/CreateAccountScreen.kt)                                                                                    | [AccountsHubViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/AccountsHubViewModel.kt)                |
| **Account Detail (Bank / Cash / Credit Card / Unlinked Loan)** | [AccountDetailScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/AccountDetailScreen.kt) (+ `AccountDetailHeaderCard.kt`, `AccountDetailTabs.kt`, `AccountDetailSheets.kt`) | [AccountDetailViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/AccountDetailViewModel.kt)            |
| **Create / Edit Category**                                     | [CreateCategoryScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/CreateCategoryScreen.kt)                                                                                  | [AccountsHubViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/AccountsHubViewModel.kt)                |
| **Category Detail**                                            | [CategoryDetailScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/CategoryDetailScreen.kt)                                                                                  | [CategoryDetailViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/accounts/CategoryDetailViewModel.kt)          |
| **Envelope Detail (Cash Movements)**                           | [EnvelopeDetailScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/EnvelopeDetailScreen.kt)                                                                                 | [EnvelopeDetailViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/EnvelopeDetailViewModel.kt)         |
| **Create / Edit Envelope**                                     | [CreateEnvelopeScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/CreateEnvelopeScreen.kt)                                                                                 | [EnvelopesViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/EnvelopesViewModel.kt)                   |
| **Auto-Allocation Rules**                                      | [EnvelopeRulesScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/EnvelopeRulesScreen.kt)                                                                                   | [EnvelopeRulesViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/EnvelopeRulesViewModel.kt)           |
| **Create / Edit Allocation Rule**                              | [CreateEnvelopeRuleScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/CreateEnvelopeRuleScreen.kt)                                                                         | [CreateEnvelopeRuleViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/CreateEnvelopeRuleViewModel.kt) |
| **Create Savings Goal**                                        | [CreateGoalScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/CreateGoalScreen.kt)                                                                                         | [EnvelopesViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/envelopes/EnvelopesViewModel.kt)                   |

---

## 4. Wealth, Investments, Assets & Debts (`feature/investments`, `feature/debts`)

### Sub-Tabs Inside
**Wealth** ([InvestmentsScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/InvestmentsScreen.kt))

- **Overview
  sub-tab:** [InvestmentsOverviewTab.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/InvestmentsOverviewTab.kt)
- **Portfolio (Stocks, MFs, FDs)
  sub-tab:** [InvestmentsPortfolioTab.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/InvestmentsPortfolioTab.kt)
- **Assets (Gold & Physical Assets)
  sub-tab:** [InvestmentsAssetsTab.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/InvestmentsAssetsTab.kt)
- **Debts & Loans
  sub-tab:** [InvestmentsDebtsTab.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/components/InvestmentsDebtsTab.kt)

### Drilldowns, Forms & Trading Screens

| What You See in App                             | File                                                                                                                                                                                                                                                                              | ViewModel                                                                                                                                             |
|:------------------------------------------------|:----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|:------------------------------------------------------------------------------------------------------------------------------------------------------|
| **Brokerage / Demat Detail**                    | [BrokerDetailScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/BrokerDetailScreen.kt) (+ `BrokerDetailComponents.kt`)                                                                                                     | [BrokerDetailViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/BrokerDetailViewModel.kt)   |
| **Stock / Security Detail**                     | [StockDetailScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/StockDetailScreen.kt) (+ `StockDetailCards.kt`, `StockDetailSheets.kt`)                                                                                     | [StockDetailViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/StockDetailViewModel.kt)     |
| **Add Security / FD Position**                  | [AddSecurityPositionScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/AddSecurityPositionScreen.kt) (+ `SecurityEquityFieldsSection.kt`, `SecurityFixedIncomeSection.kt`, `SecurityFundingSection.kt`)                    | [InvestmentsViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/InvestmentsViewModel.kt)     |
| **Record Buy / Sell Trade**                     | [RecordTradeScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/RecordTradeScreen.kt) (+ `RecordTradeFormSections.kt`)                                                                                                      | [InvestmentsViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/InvestmentsViewModel.kt)     |
| **Trading History & Realized P&L**              | [TradingHistoryScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/TradingHistoryScreen.kt) (+ `TradingHistoryAnalytics.kt`, `TradingHistoryCards.kt`)                                                                      | [InvestmentsViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/InvestmentsViewModel.kt)     |
| **Add / Edit Physical Asset or Gold**           | [AddCapitalizedAssetScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/AddCapitalizedAssetScreen.kt) (+ `CapitalizedAssetBasicFields.kt`, `CapitalizedAssetDepreciationSection.kt`, `CapitalizedAssetFinancingSection.kt`) | [InvestmentsViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/InvestmentsViewModel.kt)     |
| **Gold Valuation / Asset Depreciation History** | [AssetHistoryScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/AssetHistoryScreen.kt) (+ `AssetHistoryCards.kt`, `AssetHistoryTabs.kt`)                                                                                   | [InvestmentsViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/InvestmentsViewModel.kt)     |
| **Liquidate / Sell Asset**                      | [LiquidateAssetScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/LiquidateAssetScreen.kt)                                                                                                                                 | [InvestmentsViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/investments/InvestmentsViewModel.kt)     |
| **Debts & Loans Hub**                           | [DebtLoanScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/DebtLoanScreen.kt)                                                                                                                                                   | [DebtLoanViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/DebtLoanViewModel.kt)                 |
| **Create / Edit Debt or Loan**                  | [CreateDebtLoanScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/CreateDebtLoanScreen.kt)                                                                                                                                       | [DebtLoanViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/DebtLoanViewModel.kt)                 |
| **Formal Bank Loan Detail**                     | [LoanDetailScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/LoanDetailScreen.kt) (+ `LoanDetailTabsAndCards.kt`)                                                                                                               | [LoanDetailViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/LoanDetailViewModel.kt)             |
| **Friend IOU Detail (Lent / Borrowed)**         | [PersonDebtDetailScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/PersonDebtDetailScreen.kt)                                                                                                                                   | [PersonDebtDetailViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/debts/PersonDebtDetailViewModel.kt) |

---

## 5. Stats & Analytics (`feature/analytics`)

- **Main
  Screen:** [StatsScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/analytics/StatsScreen.kt)
  (ViewModel: [StatsViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/analytics/StatsViewModel.kt))
    - **Overview
      sub-tab:** [StatsOverviewTabContent.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/analytics/components/StatsOverviewTabContent.kt)
    - **Breakdown
      sub-tab:** [BreakdownTabContent.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/analytics/components/BreakdownTabContent.kt)
    - **Category Transactions
      Sheet:** [CategoryTransactionSheet.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/analytics/components/CategoryTransactionSheet.kt)

---

## 6. Settings, Reports, Statements, Backups, Tax & Milestones

| What You See in App                             | File                                                                                                                                                                                                         | ViewModel                                                                                                                                                 |
|:------------------------------------------------|:-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|:----------------------------------------------------------------------------------------------------------------------------------------------------------|
| **Settings Hub**                                | [SettingsScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/settings/SettingsScreen.kt)                                                                           | [SettingsViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/settings/SettingsViewModel.kt)                  |
| **Financial Reports (P&L, Balance Sheet, CSV)** | [FinancialReportsScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/reports/FinancialReportsScreen.kt)                                                            | [FinancialReportsViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/reports/FinancialReportsViewModel.kt)   |
| **Bank Statement Import Wizard (CSV/OFX)**      | [StatementImportScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/statements/StatementImportScreen.kt)                                                           | [StatementImportViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/statements/StatementImportViewModel.kt)  |
| **Backups, AES-256 Vault & Google Drive Sync**  | [DataPortabilityScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/DataPortabilityScreen.kt)                                                          | [DataPortabilityViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/portability/DataPortabilityViewModel.kt) |
| **Taxation & Annual P&L**                       | [TaxAndPnlScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/TaxAndPnlScreen.kt)                                                                              | [TaxAndPnlViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/TaxAndPnlViewModel.kt)                     |
| **Universal Tax Profile Editor**                | [TaxTemplateEditorScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/TaxTemplateEditorScreen.kt)                                                              | [TaxAndPnlViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/tax/TaxAndPnlViewModel.kt)                     |
| **Achievements / Trophy Cabinet**               | [AchievementsScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/achievements/AchievementsScreen.kt) (+ `AchievementsComponents.kt`, `AchievementsDetailSheet.kt`) | Direct `AchievementEngine` flow                                                                                                                           |
| **Debug Milestone Test Lab**                    | [AchievementTestLabScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/achievements/AchievementTestLabScreen.kt)                                                   | Direct `AchievementEngine`                                                                                                                                |
| **QA & Database Seeder Lab**                    | [TestSettingsScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/settings/TestSettingsScreen.kt)                                                                   | [TestSettingsViewModel.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/settings/TestSettingsViewModel.kt)          |
| **First-Run Onboarding**                        | [OnboardingScreen.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/feature/onboarding/OnboardingScreen.kt)                                                                     | DataStore state                                                                                                                                           |
| **Biometric Lock Overlay**                      | [BiometricLockOverlay.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/security/BiometricLockOverlay.kt)                                                                    | [BiometricSecurityManager.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/security/BiometricSecurityManager.kt)       |
| **Contextual `ⓘ` Info Sheet**                   | [FeatureInfoBottomSheet.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/core/ui/components/FeatureInfoBottomSheet.kt)                                                         | —                                                                                                                                                         |

---

## 7. Where Routes Are Wired (`ui/navigation/graphs/`)

- [LedgerNavGraph.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/LedgerNavGraph.kt) —
  Ledger, Add/Detail Transaction, Recurring, Templates, Calculator
- [AccountsNavGraph.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/AccountsNavGraph.kt) —
  Accounts Hub, Account/Category Detail, Create Account/Category
- [EnvelopesNavGraph.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/EnvelopesNavGraph.kt) —
  Envelopes, Detail, Rules, Goals
- [InvestmentsNavGraph.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/InvestmentsNavGraph.kt) —
  Wealth/Portfolio, Broker/Stock Detail, Physical Assets/Gold, Debts & Loans
- [PortabilityNavGraph.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/PortabilityNavGraph.kt) —
  Backups/Drive Sync, Financial Reports, Bank Statement Import
- [SettingsNavGraph.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/SettingsNavGraph.kt) —
  Stats, Settings, Tax, Achievements, QA Lab
- [OnboardingNavGraph.kt](file:///d:/Projects/MoneyManager/app/src/main/java/com/fidluc/moneymanager/ui/navigation/graphs/OnboardingNavGraph.kt) —
  First-run onboarding

> For deep database tables, DAOs, Repositories, and Domain Engines,
> see [FEATURE_MAP.md](file:///d:/Projects/MoneyManager/FEATURE_MAP.md).
