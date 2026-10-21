# Product Requirements Document (PRD)
## App Name: Money Manager
**Version:** 1.0  
**Scope:** Personal Power, Absolute Control, Enterprise-Grade Accounting, Multi-Asset Wealth Tracking & Privacy-First Architecture.

---

### 1. Core Philosophy & System Boundaries
* **Target Audience:** Built strictly for personal utility, advanced custom financial logic, and absolute data ownership (not designed for mass-market simplicity or the Play Store).
* **Privacy & Infrastructure:**
  * **100% Offline-First:** All data is stored locally on the device via secure database storage.
  * **Zero Telemetry:** Zero ads, zero third-party analytics, and zero AI dependencies.
  * **Internet Policy:** No internet permission required, except optionally for local file imports or manual backups.

---

### 2. Core Accounting & Ledger Architecture
* **Accounting Model:** 
  * Behind-the-scenes **Modified Double-Entry Accounting** engine ensuring financial integrity (every transaction has balanced sources and destinations).
  * Front-end **Single-Entry Feel** optimized for fast, frictionless mobile entry.
* **Asset Capitalization & Depreciation:**
  * Physical purchases (e.g., electronics, vehicles) are capitalized as **Assets** rather than immediate expenses.
  * **Depreciation Rules:** Automated or user-defined recurring rules that shift value from asset depreciation to a *Depreciation Expense Ledger* while moving physical cash into an *Upgrade/Replacement Reserve Bucket*.
* **Sunk Costs & Frictional Expenses (The Gold Rule):**
  * Separation of base asset value from associated frictional costs (GST, making charges, broker commissions).
  * Base value updates the Asset Ledger; frictional costs route directly to Expense Ledgers, ensuring net worth calculations reflect true realizable resale value.
* **Dual-Intent Investments & P&L:**
  * Support for explicit holding tags: `LONG_TERM` and `TRADING`.
  * **Trading Trackers:** Compute realized P&L, STT, brokerage fees, and short-term capital gains.
  * **Long-Term Trackers:** Monitor holding periods, portfolio growth, and dividend yields without mixing into daily trading P&L.

---

### 3. Multi-Bank & Virtual Bucket Splitting (Envelope System)
* **Funding Sources:** Support for multiple physical bank accounts, cash wallets, and multiple brokerages (e.g., Zerodha, Angel One).
* **Dual-Bucket Allocation Engine:**
  * **Automated Rules:** User-defined formula/percentage rules triggered upon income reception to automatically distribute funds across virtual envelopes (e.g., spending, savings, tax reserves).
  * **Manual Override:** Full manual control via toggles and checks to reallocate, adjust, or move funds between virtual buckets at will.

---

### 4. Multi-Currency Support
* **Multi-Currency Capability:** Ability to hold, track, and log transactions in multiple currencies (INR, USD, etc.).
* **Base Currency Conversion:** Automatic conversion and unified net-worth aggregation against a designated home currency using manual or localized exchange rate baselines.

---

### 5. Liability & Debt Tracking
* **Lending & Borrowing (Accounts Receivable/Payable):** Track money lent to or borrowed from individuals, ensuring it is classified correctly rather than as a standard income/expense.
* **Formal Liabilities:** Track structured loans, EMIs, and credit card debt amortization schedules.

---

### 6. Corporate Actions & Dividends
* **Dividend Tracking:** Log incoming dividends as dedicated income streams mapped to respective asset holdings.
* **Stock Adjustments:** Support for tracking corporate actions such as stock splits, bonus shares, and rights issues to maintain accurate quantity reconciliation.

---

### 7. Investment & Portfolio Tracking
* **Entry Modalities:** Dual support for manual trade entry and bulk file imports (CSV/Excel).
* **Privacy-First Import Preview:** On-device CSV parsing engine featuring a column-mapping preview screen to ensure financial statements never leave the device.

---

### 8. Privacy, Security & Configuration Portability
* **10x / 100x Value Scaler:** Selective, hybrid value scaling allowing specific screens or financial fields to be scaled or masked for privacy when viewing in public.
* **Bank-Grade App Lock:** Mandatory system-level biometric or device credential check (`BiometricPrompt`) triggered on every app launch or background resume.
* **Configuration Portability:** Comprehensive export utility allowing all rules, splits, categories, and custom settings to be exported as a secure backup file.