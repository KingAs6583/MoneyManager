# Money Manager Architecture & Engineering Guidelines

This document serves as the mandatory architectural blueprint and code organization standard for
**Money Manager**. All contributions and implementations must strictly adhere to these boundaries.

---

## 1. System Philosophy & Non-Negotiable Boundaries

- **100% Offline-First:** All financial data, configurations, and logs remain strictly on the
  physical device.
- **Zero Telemetry & Zero Ads:** No analytics, no tracking, no ad SDKs, and no external AI
  dependencies.
- **No Internet Permission:** The application does not declare or request Android network
  permissions. All imports and exports use the on-device Storage Access Framework (SAF).
- **Decoupled Two-Layer Financial Engine:**
    - **Core Layer:** Strict modified double-entry ledger maintaining balanced accounting records
      across Assets, Liabilities, Equity, Income, and Expenses.
    - **Overlay Layer:** Virtual envelope (bucket) budgeting that operates dynamically on liquid
      cash/bank accounts without bloating the primary accounting ledger.

---

## 2. Codebase Structure (Single-Module Feature-Package Clean Architecture)

The application is structured inside the `:app` module using clear domain-driven packages:

```
com.fidluc.moneymanager/
├── MainActivity.kt               # Entry Activity, edge-to-edge setup, biometric challenge coordination
├── MoneyManagerApp.kt            # Application class, StrictMode initialization, DI/Service locator setup
├── core/
│   ├── database/                 # Room Database, DAOs, Entities, TypeConverters, DatabaseMigrations
│   │   ├── entity/               # AccountEntity, JournalEntryEntity, LedgerEntryEntity, EnvelopeEntity, etc.
│   │   └── dao/                  # LedgerDao, AccountDao, EnvelopeDao, AssetDao
│   ├── datastore/                # AppSettingsDataStore (Preferences, Privacy, Biometrics), AppConfigDataStore
│   ├── model/                    # Domain data classes, Value classes, Enums (AccountType, IntentTag, PrivacyMode)
│   ├── security/                 # BiometricAuthManager, KeystoreHelper, AES-256 backup encryption
│   ├── ui/                       # Shared design system, Material 3 tokens, base components
│   │   ├── charts/               # Vico charts (OceanWaveChart, Sparklines, StackedColumn, Donut)
│   │   ├── components/           # TopAppBar, BottomNavBar, NumberKeypad, SelectionSheet, Dialogs
│   │   ├── icons/                # Vector icons
│   │   └── privacy/              # LocalFinancialPrivacyFormatter, PrivacyMaskVisualTransformation
│   └── utils/                    # AppLogger, FinancialMathUtils (rounding math), DateUtils, StringUtils
├── feature/                      # Isolated domain features (Screens, ViewModels, Components)
│   ├── dashboard/                # Net worth summary, sparklines, quick actions
│   ├── ledger/                   # Double-entry ledger, transaction entry pad, frictional cost split, asset capitalization
│   ├── envelopes/                # Virtual bucket management, auto-allocation formula engine, manual transfers
│   ├── investments/              # Dual-intent holdings (LONG_TERM vs TRADING), P&L, corporate actions, dividends
│   ├── portability/              # On-device CSV/Excel statement importer with column preview, encrypted JSON/SQLite backups
│   └── settings/                 # Currency baselines, biometric timeouts, privacy scaler default, backup utilities
└── ui/
    ├── App.kt                    # Single Root Scaffold, Root Biometric Lock Overlay, LocalFinancialPrivacyFormatter
    ├── navigation/               # Type-Safe Kotlin Serialization Routes (AppRoutes), NavGraphBuilder extensions
    └── theme/                    # Theme, Color, Type, Shape (Material 3)
```

---

## 3. Financial Modeling & Room Standards

1. **Amount Modeling:** Currency and numerical amounts are represented using `Double` accompanied by
   standardized math utilities in `FinancialMathUtils` (e.g., standard 2-decimal fiat rounding, 4–6
   decimal asset rounding) to ensure consistent calculations.
2. **Atomic Ledger Transactions:** Any entry with multi-legged splits (e.g., base asset purchase +
   frictional charges, or transfer between accounts) must execute inside a Room `@Transaction` block
   to guarantee debit/credit balance.
3. **Data Integrity & Auditability:** Ledger entries are immutable audit records. Corrections should
   be modeled as reversal entries or explicit adjustments rather than destructive updates.

---

## 4. Privacy & Biometric Security Standards

1. **Biometric App Lock:** Managed at the root application level via `ProcessLifecycleOwner`. Upon
   backgrounding and exceeding the configured timeout, a root-level lock screen composable overlays
   the app until biometric verification or device credentials pass.
2. **Value Masking (Privacy Scaler):** All financial composables display numbers through
   `LocalFinancialPrivacyFormatter` supporting `Normal`, `Scale10x`, `Scale100x`, and `Masked`
   (`••••`) viewing modes for safe public viewing.

---

## 5. Logging Standards (`AppLogger`)

- **Never Use Raw `android.util.Log`:** Direct calls to `android.util.Log` are strictly forbidden.
- **Mandatory AppLogger Usage:** Always use `AppLogger`
  (`com.fidluc.moneymanager.core.utils.AppLogger`), ensuring all logs are gated behind
  `BuildConfig.DEBUG` and sensitive financial details are never leaked.

---

## 6. Dependency Management

- All dependencies and versions are declared centrally in `gradle/libs.versions.toml`. No hardcoded
  version strings in Gradle scripts.
