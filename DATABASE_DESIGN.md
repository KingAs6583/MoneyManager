# Money Manager - Database Architecture & Entity Design Document

This document defines the complete Room database schema, entity relationships, optimization
strategies, and mathematical integrity rules for **Money Manager**.

---

## 1. Architectural Philosophy & Engine Foundations

1. **Decoupled Two-Layer Engine:**
    - **Layer 1 (Core Double-Entry Ledger):** Strictly tracks financial reality across **Assets,
      Liabilities, Equity, Income, and Expenses** with balanced atomic entries
      ($\sum \text{Debits} = \sum \text{Credits}$).
    - **Layer 2 (Virtual Envelope Overlay):** Manages virtual budget envelopes, automated income
      allocation rules, and inter-bucket transfers across aggregate liquid cash without polluting
      the primary ledger.
2. **Numeric Precision:**
    - Amounts are stored as `Double` in SQLite tables, governed by standardized math utilities in
      `FinancialMathUtils` (2 decimal places for fiat currency, 4–6 decimal places for equities,
      mutual fund units, and gold grams).
3. **Audit Trail & Immutability:**
    - Primary `ledger_entries` are immutable audit records. Corrections are modeled through explicit
      adjustment or reversing entries.
4. **Performance & Optimization:**
    - Composite indexes on frequently filtered columns (`accountId + timestamp`,
      `envelopeId + timestamp`).
    - SQLite FTS5 virtual tables for instant search across thousands of transaction notes and
      payees.
5. **Snapshot Isolation & Flow Deduplication:**
    - **Multi-Table `@Transaction` Scoping:** All multi-table `JOIN` and subquery `@Query` methods
      across `AccountDao`, `DebtLoanDao`, `AssetDao`, `EnvelopeDao`, `InvestmentDao`,
      `LedgerDao`, and `LedgerAnalyticsDao` (15 separated analytics/aggregation queries) are
      annotated with `@Transaction` so SQLite reads a single atomic snapshot.
    - **Repository `.distinctUntilChanged()` Boundaries:** All `observe*` `Flow` methods across
      repositories (`AccountRepository`, `AssetRepository`, `DebtLoanRepository`,
      `EnvelopeRepository`, `TransactionRepository`, `InvestmentRepository`, `GoalRepository`,
      `RecurringTransactionRepository`, `TaxTemplateRepository`, `TransactionBookmarkRepository`)
      apply `.distinctUntilChanged()` to suppress redundant UI emissions when unaffected tables
      invalidate.

---

## 2. Mermaid Entity-Relationship (ER) Diagram

```mermaid
erDiagram
    ACCOUNTS ||--o{ LEDGER_ENTRIES : "contains"
    ACCOUNTS ||--o{ ASSET_HOLDINGS : "tracks asset value"
    ACCOUNTS ||--o{ DEBT_LOANS : "underlying account"
    ACCOUNTS ||--o{ INVESTMENT_POSITIONS : "brokerage balance"
    
    JOURNAL_ENTRIES ||--|{ LEDGER_ENTRIES : "has legs (debit/credit)"
    JOURNAL_ENTRIES ||--o{ ENVELOPE_TRANSACTIONS : "optional budget tag"
    IMPORT_BATCHES ||--o{ JOURNAL_ENTRIES : "source batch"

    ENVELOPES ||--o{ ENVELOPE_RULES : "governed by"
    ENVELOPES ||--o{ ENVELOPE_TRANSACTIONS : "records bucket flow"
    ENVELOPES ||--o{ ASSET_HOLDINGS : "replacement reserve target"

    INVESTMENT_POSITIONS ||--o{ CORPORATE_ACTIONS : "adjusts position"
    ASSET_HOLDINGS ||--o{ DEPRECIATION_SCHEDULES : "depreciates via"

    ACCOUNTS {
        INTEGER id PK
        TEXT name
        TEXT type
        TEXT sub_type
        TEXT currency
        INTEGER is_active
        TEXT notes
        INTEGER created_at
        INTEGER updated_at
    }

    JOURNAL_ENTRIES {
        INTEGER id PK
        INTEGER timestamp
        TEXT description
        TEXT reference_no
        TEXT source_type
        INTEGER import_batch_id FK
        INTEGER created_at
    }

    LEDGER_ENTRIES {
        INTEGER id PK
        INTEGER journal_id FK
        INTEGER account_id FK
        REAL amount
        TEXT entry_type
        TEXT currency
        REAL exchange_rate
        TEXT notes
    }

    ENVELOPES {
        INTEGER id PK
        TEXT name
        TEXT color_hex
        TEXT icon_name
        REAL target_monthly_budget
        REAL cap_amount
        INTEGER order_index
        INTEGER is_archived
        INTEGER created_at
    }

    ENVELOPE_RULES {
        INTEGER id PK
        INTEGER envelope_id FK
        TEXT rule_type
        REAL allocation_value
        INTEGER priority
        INTEGER spillover_envelope_id FK
        INTEGER is_active
    }

    ENVELOPE_TRANSACTIONS {
        INTEGER id PK
        INTEGER envelope_id FK
        INTEGER journal_entry_id FK
        REAL amount
        INTEGER transfer_to_envelope_id FK
        INTEGER timestamp
        TEXT notes
    }

    ASSET_HOLDINGS {
        INTEGER id PK
        INTEGER account_id FK
        TEXT name
        TEXT category
        INTEGER purchase_date
        REAL purchase_cost
        REAL salvage_value
        INTEGER useful_life_months
        TEXT depreciation_method
        INTEGER reserve_envelope_id FK
        TEXT status
    }

    DEPRECIATION_SCHEDULES {
        INTEGER id PK
        INTEGER asset_id FK
        INTEGER period_timestamp
        REAL depreciation_amount
        REAL accumulated_amount
        REAL book_value
        INTEGER journal_id FK
        INTEGER is_executed
    }

    INVESTMENT_POSITIONS {
        INTEGER id PK
        INTEGER account_id FK
        TEXT symbol
        TEXT name
        TEXT asset_type
        TEXT intent_tag
        REAL quantity
        REAL average_buy_price
        REAL current_price
        TEXT currency
        INTEGER updated_at
    }

    CORPORATE_ACTIONS {
        INTEGER id PK
        INTEGER position_id FK
        TEXT action_type
        REAL ratio
        REAL cash_amount
        REAL quantity_delta
        INTEGER timestamp
        TEXT notes
    }

    DEBT_LOANS {
        INTEGER id PK
        INTEGER account_id FK
        TEXT counterparty_name
        TEXT debt_type
        REAL principal_amount
        REAL interest_rate
        INTEGER tenure_months
        REAL emi_amount
        INTEGER start_date
        INTEGER due_date_day
        TEXT status
    }

    IMPORT_BATCHES {
        INTEGER id PK
        TEXT file_name
        TEXT source_name
        INTEGER imported_at
        INTEGER row_count
        TEXT status
    }
```

---

## 3. Table Schema & Column Specifications

### Table 1: `accounts` (Chart of Accounts)

Central registry of all financial accounts and categories across the 5 primary accounting classes.

| Column Name            | SQLite Type | Constraints                                            | Description                                                                                                                                   |
|:-----------------------|:------------|:-------------------------------------------------------|:----------------------------------------------------------------------------------------------------------------------------------------------|
| `id`                   | `INTEGER`   | `PRIMARY KEY AUTOINCREMENT`                            | Unique account ID                                                                                                                             |
| `parent_id`            | `INTEGER`   | `NULLABLE, REFERENCES accounts(id) ON DELETE RESTRICT` | Parent category or parent account ID for sub-categories                                                                                       |
| `name`                 | `TEXT`      | `NOT NULL`                                             | Account name (e.g., "Food", "Groceries", "HDFC Checking")                                                                                     |
| `type`                 | `TEXT`      | `NOT NULL`                                             | Root Class: `ASSET`, `LIABILITY`, `EQUITY`, `INCOME`, `EXPENSE`                                                                               |
| `sub_type`             | `TEXT`      | `NOT NULL`                                             | Subtype: `BANK`, `CASH`, `BROKERAGE`, `RECEIVABLE`, `PAYABLE`, `PHYSICAL_ASSET`, `CREDIT_CARD`, `LOAN`, `EXPENSE_CATEGORY`, `INCOME_CATEGORY` |
| `currency`             | `TEXT`      | `NOT NULL DEFAULT 'INR'`                               | ISO 4217 currency code                                                                                                                        |
| `is_active`            | `INTEGER`   | `NOT NULL DEFAULT 1`                                   | Boolean flag (1=Active, 0=Archived)                                                                                                           |
| `include_in_net_worth` | `INTEGER`   | `NOT NULL DEFAULT 1`                                   | 1 if account balance is counted in Net Worth totals, 0 if excluded                                                                            |
| `display_percentage`   | `REAL`      | `NOT NULL DEFAULT 100.0`                               | Stealth presentation multiplier applied in Stealth Mode (e.g. 70.0 for 70%)                                                                   |
| `notes`                | `TEXT`      | `DEFAULT ''`                                           | Optional user notes or account number info                                                                                                    |
| `created_at`           | `INTEGER`   | `NOT NULL`                                             | Epoch timestamp in milliseconds                                                                                                               |
| `updated_at`           | `INTEGER`   | `NOT NULL`                                             | Epoch timestamp in milliseconds                                                                                                               |

**Indexes:**

- `CREATE INDEX index_accounts_type_active ON accounts(type, is_active)`
- `CREATE INDEX index_accounts_parent ON accounts(parent_id)`

---

### Table 2: `journal_entries` (Transaction Headers)

Represents a single business/financial event (e.g., salary arrival, laptop purchase, grocery run).

| Column Name                | SQLite Type | Constraints                                                  | Description                                                                       |
|:---------------------------|:------------|:-------------------------------------------------------------|:----------------------------------------------------------------------------------|
| `id`                       | `INTEGER`   | `PRIMARY KEY AUTOINCREMENT`                                  | Unique journal transaction ID                                                     |
| `timestamp`                | `INTEGER`   | `NOT NULL`                                                   | Event occurrence timestamp (millis)                                               |
| `description`              | `TEXT`      | `NOT NULL`                                                   | Payee or transaction summary                                                      |
| `reference_no`             | `TEXT`      | `DEFAULT ''`                                                 | UPI reference, check number, or receipt ID                                        |
| `source_type`              | `TEXT`      | `NOT NULL DEFAULT 'MANUAL'`                                  | `MANUAL`, `CSV_IMPORT`, `RECURRING_RULE`, `DEPRECIATION`                          |
| `import_batch_id`          | `INTEGER`   | `NULLABLE, REFERENCES import_batches(id) ON DELETE SET NULL` | Links imported transactions to batch                                              |
| `linked_parent_journal_id` | `INTEGER`   | `NULLABLE`                                                   | Optional parent journal ID linking split P2P receivables/repayments to an expense |
| `created_at`               | `INTEGER`   | `NOT NULL`                                                   | System creation timestamp (millis)                                                |

**Indexes:**

- `CREATE INDEX index_journal_timestamp ON journal_entries(timestamp DESC)`
- `CREATE INDEX index_journal_batch ON journal_entries(import_batch_id)`
- `CREATE INDEX index_journal_linked_parent ON journal_entries(linked_parent_journal_id)`

---

### Table 3: `ledger_entries` (Double-Entry Legs / Splits)

Individual balanced legs of every journal transaction.
Enforces $\sum \text{Debit} = \sum \text{Credit}$.

| Column Name     | SQLite Type | Constraints                                                  | Description                               |
|:----------------|:------------|:-------------------------------------------------------------|:------------------------------------------|
| `id`            | `INTEGER`   | `PRIMARY KEY AUTOINCREMENT`                                  | Unique line item ID                       |
| `journal_id`    | `INTEGER`   | `NOT NULL, REFERENCES journal_entries(id) ON DELETE CASCADE` | Parent journal entry                      |
| `account_id`    | `INTEGER`   | `NOT NULL, REFERENCES accounts(id) ON DELETE RESTRICT`       | Target account                            |
| `amount`        | `REAL`      | `NOT NULL`                                                   | Double precision amount                   |
| `entry_type`    | `TEXT`      | `NOT NULL`                                                   | Leg direction: `DEBIT` or `CREDIT`        |
| `currency`      | `TEXT`      | `NOT NULL DEFAULT 'INR'`                                     | Currency of this leg                      |
| `exchange_rate` | `REAL`      | `NOT NULL DEFAULT 1.0`                                       | Multiplier to convert to base currency    |
| `notes`         | `TEXT`      | `DEFAULT ''`                                                 | Line-item specific note (e.g. GST amount) |

**Indexes:**

- `CREATE INDEX index_ledger_account_time ON ledger_entries(account_id, journal_id)`
- `CREATE INDEX index_ledger_journal ON ledger_entries(journal_id, entry_type)`

---

### Table 4: `envelopes` (Virtual Bucket Budgeting)

Virtual envelopes representing budgeting allocations against aggregate liquid cash.

| Column Name             | SQLite Type | Constraints                     | Description                                                                     |
|:------------------------|:------------|:--------------------------------|:--------------------------------------------------------------------------------|
| `id`                    | `INTEGER`   | `PRIMARY KEY AUTOINCREMENT`     | Unique envelope ID                                                              |
| `name`                  | `TEXT`      | `NOT NULL UNIQUE`               | Envelope label (e.g., "Essentials", "Emergency", "Upgrades")                    |
| `color_hex`             | `TEXT`      | `NOT NULL`                      | Color token for Compose UI rendering (e.g., `#10B981`)                          |
| `icon_name`             | `TEXT`      | `NOT NULL`                      | Vector icon identifier                                                          |
| `target_monthly_budget` | `REAL`      | `NOT NULL DEFAULT 0.0`          | Target monthly allocation                                                       |
| `cap_amount`            | `REAL`      | `NOT NULL DEFAULT 0.0`          | Maximum cap (e.g., ₹2,00,000 for emergency fund, 0 for uncapped)                |
| `rollover_mode`         | `TEXT`      | `NOT NULL DEFAULT 'ACCUMULATE'` | `ACCUMULATE` (sinking fund) or `SWEEP_TO_POOL` (monthly reset)                  |
| `envelope_type`         | `TEXT`      | `NOT NULL DEFAULT 'SPENDING'`   | `SPENDING`, `SAVINGS_GOAL`, `ASSET_RESERVE`, or `DEBT_PAYOFF`                   |
| `is_protected`          | `INTEGER`   | `NOT NULL DEFAULT 0`            | 1 to protect reserved or co-mingled/third-party held funds from casual spending |
| `order_index`           | `INTEGER`   | `NOT NULL DEFAULT 0`            | UI display ordering                                                             |
| `is_archived`           | `INTEGER`   | `NOT NULL DEFAULT 0`            | 1 if archived, 0 if active                                                      |
| `created_at`            | `INTEGER`   | `NOT NULL`                      | Epoch timestamp                                                                 |

---

### Table 5: `envelope_rules` (Automated Income Distribution Engine)

Defines rules triggered when incoming income is recorded to distribute cash into virtual buckets.

| Column Name             | SQLite Type | Constraints                                             | Description                                              |
|:------------------------|:------------|:--------------------------------------------------------|:---------------------------------------------------------|
| `id`                    | `INTEGER`   | `PRIMARY KEY AUTOINCREMENT`                             | Unique rule ID                                           |
| `envelope_id`           | `INTEGER`   | `NOT NULL, REFERENCES envelopes(id) ON DELETE CASCADE`  | Destination envelope                                     |
| `rule_type`             | `TEXT`      | `NOT NULL`                                              | `PERCENTAGE` (e.g. 50%) or `FIXED_AMOUNT` (e.g. ₹10,000) |
| `allocation_value`      | `REAL`      | `NOT NULL`                                              | Value percentage or flat amount                          |
| `priority`              | `INTEGER`   | `NOT NULL DEFAULT 0`                                    | Order of execution                                       |
| `spillover_envelope_id` | `INTEGER`   | `NULLABLE, REFERENCES envelopes(id) ON DELETE SET NULL` | Overflow target when cap is reached                      |
| `is_active`             | `INTEGER`   | `NOT NULL DEFAULT 1`                                    | 1 if rule is active                                      |

---

### Table 6: `envelope_transactions` (Virtual Bucket Ledger)

Records income distributions, expense deductions, and inter-envelope transfers.

| Column Name               | SQLite Type | Constraints                                                   | Description                                      |
|:--------------------------|:------------|:--------------------------------------------------------------|:-------------------------------------------------|
| `id`                      | `INTEGER`   | `PRIMARY KEY AUTOINCREMENT`                                   | Unique envelope transaction ID                   |
| `envelope_id`             | `INTEGER`   | `NOT NULL, REFERENCES envelopes(id) ON DELETE CASCADE`        | Target envelope                                  |
| `journal_entry_id`        | `INTEGER`   | `NULLABLE, REFERENCES journal_entries(id) ON DELETE SET NULL` | Associated core transaction                      |
| `amount`                  | `REAL`      | `NOT NULL`                                                    | +Positive for allocation, -Negative for spending |
| `transfer_to_envelope_id` | `INTEGER`   | `NULLABLE, REFERENCES envelopes(id) ON DELETE SET NULL`       | For bucket-to-bucket rebalancing                 |
| `timestamp`               | `INTEGER`   | `NOT NULL`                                                    | Event timestamp (millis)                         |
| `notes`                   | `TEXT`      | `DEFAULT ''`                                                  | Reallocation reason or note                      |

**Indexes:**

- `CREATE INDEX index_envelope_time ON envelope_transactions(envelope_id, timestamp DESC)`

---

### Table 7: `asset_holdings` (Capitalization & Physical Assets)

Tracks durable goods, jewelry, and capital goods that depreciate or appreciate.

| Column Name            | SQLite Type | Constraints                                             | Description                                                                      |
|:-----------------------|:------------|:--------------------------------------------------------|:---------------------------------------------------------------------------------|
| `id`                   | `INTEGER`   | `PRIMARY KEY AUTOINCREMENT`                             | Unique asset holding ID                                                          |
| `account_id`           | `INTEGER`   | `NOT NULL, REFERENCES accounts(id) ON DELETE RESTRICT`  | Associated Asset account                                                         |
| `name`                 | `TEXT`      | `NOT NULL`                                              | Asset title (e.g., "MacBook Pro M3", "24K Gold Bar")                             |
| `category`             | `TEXT`      | `NOT NULL`                                              | `ELECTRONICS`, `VEHICLE`, `GOLD`, `REAL_ESTATE`, `OTHER`                         |
| `purchase_date`        | `INTEGER`   | `NOT NULL`                                              | Date of purchase (millis)                                                        |
| `purchase_cost`        | `REAL`      | `NOT NULL`                                              | Base realizable purchase cost (capitalized in ledger)                            |
| `frictional_cost`      | `REAL`      | `NOT NULL DEFAULT 0.0`                                  | Sunk costs paid (GST, making charges, brokerage)                                 |
| `total_outlay`         | `REAL`      | `NOT NULL`                                              | Total cash paid (`purchase_cost + frictional_cost`)                              |
| `salvage_value`        | `REAL`      | `NOT NULL DEFAULT 0.0`                                  | Expected salvage value at end of life                                            |
| `useful_life_months`   | `INTEGER`   | `NOT NULL DEFAULT 0`                                    | Amortization period in months                                                    |
| `depreciation_method`  | `TEXT`      | `NOT NULL DEFAULT 'STRAIGHT_LINE'`                      | `STRAIGHT_LINE`, `REDUCING_BALANCE`, `NONE`                                      |
| `reserve_envelope_id`  | `INTEGER`   | `NULLABLE, REFERENCES envelopes(id) ON DELETE SET NULL` | Envelope accumulating replacement cash                                           |
| `include_in_net_worth` | `INTEGER`   | `NOT NULL DEFAULT 1`                                    | 1 if asset book value is counted in Net Worth calculations, 0 if excluded        |
| `status`               | `TEXT`      | `NOT NULL DEFAULT 'ACTIVE'`                             | `ACTIVE`, `DEPRECIATED`, `SOLD`                                                  |
| `notes`                | `TEXT`      | `DEFAULT ''`                                            | Free-text notes (serial numbers, warranty details; no dedicated warranty column) |

---

### Table 8: `depreciation_schedules` (Automated Amortization Runs)

Tracks monthly/annual depreciation calculations and executed ledger entries.

| Column Name           | SQLite Type | Constraints                                                   | Description                                   |
|:----------------------|:------------|:--------------------------------------------------------------|:----------------------------------------------|
| `id`                  | `INTEGER`   | `PRIMARY KEY AUTOINCREMENT`                                   | Unique schedule item ID                       |
| `asset_id`            | `INTEGER`   | `NOT NULL, REFERENCES asset_holdings(id) ON DELETE CASCADE`   | Associated asset                              |
| `period_timestamp`    | `INTEGER`   | `NOT NULL`                                                    | Timestamp of depreciation period              |
| `depreciation_amount` | `REAL`      | `NOT NULL`                                                    | Depreciation expense for this period          |
| `accumulated_amount`  | `REAL`      | `NOT NULL`                                                    | Total depreciation to date                    |
| `book_value`          | `REAL`      | `NOT NULL`                                                    | Current net book value (`cost - accumulated`) |
| `journal_id`          | `INTEGER`   | `NULLABLE, REFERENCES journal_entries(id) ON DELETE SET NULL` | Generated ledger entry                        |
| `is_executed`         | `INTEGER`   | `NOT NULL DEFAULT 0`                                          | 1 if posted to ledger, 0 if scheduled         |

---

### Table 9: `investment_positions` (Dual-Intent Wealth Tracking)

Supports stock portfolios, mutual funds, and ETFs with explicit intent tagging.

| Column Name         | SQLite Type | Constraints                                            | Description                                           |
|:--------------------|:------------|:-------------------------------------------------------|:------------------------------------------------------|
| `id`                | `INTEGER`   | `PRIMARY KEY AUTOINCREMENT`                            | Unique position ID                                    |
| `account_id`        | `INTEGER`   | `NOT NULL, REFERENCES accounts(id) ON DELETE RESTRICT` | Brokerage asset account                               |
| `symbol`            | `TEXT`      | `NOT NULL`                                             | Ticker symbol (e.g., "RELIANCE", "VOO", "GOLDBEES")   |
| `name`              | `TEXT`      | `NOT NULL`                                             | Security/Company name                                 |
| `asset_type`        | `TEXT`      | `NOT NULL`                                             | `EQUITY`, `ETF`, `MUTUAL_FUND`, `COMMODITY`, `CRYPTO` |
| `intent_tag`        | `TEXT`      | `NOT NULL`                                             | **`LONG_TERM`** or **`TRADING`**                      |
| `quantity`          | `REAL`      | `NOT NULL DEFAULT 0.0`                                 | Units held                                            |
| `average_buy_price` | `REAL`      | `NOT NULL DEFAULT 0.0`                                 | Average purchase price per unit                       |
| `current_price`     | `REAL`      | `NOT NULL DEFAULT 0.0`                                 | Last recorded market price (updated locally)          |
| `currency`          | `TEXT`      | `NOT NULL DEFAULT 'INR'`                               | Denominated currency                                  |
| `updated_at`        | `INTEGER`   | `NOT NULL`                                             | Price update timestamp                                |

**Indexes:**

- `CREATE INDEX index_positions_intent ON investment_positions(intent_tag, asset_type)`
- `CREATE INDEX index_positions_symbol ON investment_positions(symbol)`

---

### Table 10: `corporate_actions` (Dividends & Stock Adjustments)

Records incoming dividends and non-cash corporate actions without distorting double-entry books.

| Column Name      | SQLite Type | Constraints                                                       | Description                                               |
|:-----------------|:------------|:------------------------------------------------------------------|:----------------------------------------------------------|
| `id`             | `INTEGER`   | `PRIMARY KEY AUTOINCREMENT`                                       | Unique action ID                                          |
| `position_id`    | `INTEGER`   | `NOT NULL, REFERENCES investment_positions(id) ON DELETE CASCADE` | Affected stock/asset                                      |
| `action_type`    | `TEXT`      | `NOT NULL`                                                        | `DIVIDEND`, `STOCK_SPLIT`, `BONUS_SHARES`, `RIGHTS_ISSUE` |
| `ratio`          | `REAL`      | `NOT NULL DEFAULT 1.0`                                            | Split ratio (e.g. 2.0 for 2:1 split)                      |
| `cash_amount`    | `REAL`      | `NOT NULL DEFAULT 0.0`                                            | Total dividend payout                                     |
| `quantity_delta` | `REAL`      | `NOT NULL DEFAULT 0.0`                                            | Additional shares received                                |
| `timestamp`      | `INTEGER`   | `NOT NULL`                                                        | Action date (millis)                                      |
| `notes`          | `TEXT`      | `DEFAULT ''`                                                      | Details/announcement reference                            |

---

### Table 11: `debt_loans` (Lending, Borrowing & Liabilities)

Tracks formal debt (EMIs, mortgages, credit cards) and personal lending (AR/AP).

| Column Name         | SQLite Type | Constraints                                            | Description                                                          |
|:--------------------|:------------|:-------------------------------------------------------|:---------------------------------------------------------------------|
| `id`                | `INTEGER`   | `PRIMARY KEY AUTOINCREMENT`                            | Unique debt/loan record ID                                           |
| `account_id`        | `INTEGER`   | `NOT NULL, REFERENCES accounts(id) ON DELETE RESTRICT` | Underlying Asset (for AR) or Liability (for AP)                      |
| `counterparty_name` | `TEXT`      | `NOT NULL`                                             | Name of person or lending institution                                |
| `debt_type`         | `TEXT`      | `NOT NULL`                                             | `LENT_TO_OTHER`, `BORROWED_FROM_OTHER`, `FORMAL_LOAN`, `CREDIT_CARD` |
| `principal_amount`  | `REAL`      | `NOT NULL`                                             | Initial borrowed or lent amount                                      |
| `interest_rate`     | `REAL`      | `NOT NULL DEFAULT 0.0`                                 | Annual interest percentage                                           |
| `tenure_months`     | `INTEGER`   | `NOT NULL DEFAULT 0`                                   | Duration in months                                                   |
| `emi_amount`        | `REAL`      | `NOT NULL DEFAULT 0.0`                                 | Monthly scheduled payment                                            |
| `start_date`        | `INTEGER`   | `NOT NULL`                                             | Start timestamp                                                      |
| `due_date_day`      | `INTEGER`   | `NOT NULL DEFAULT 1`                                   | Day of month (1-31) payment is due                                   |
| `status`            | `TEXT`      | `NOT NULL DEFAULT 'ACTIVE'`                            | `ACTIVE`, `SETTLED`, `DEFAULTED`                                     |

---

### Table 12: `import_batches` (Offline Statement Ingestion)

Logs on-device CSV and Excel statement imports to permit one-tap rollback of incorrect files.

| Column Name   | SQLite Type | Constraints                  | Description                                     |
|:--------------|:------------|:-----------------------------|:------------------------------------------------|
| `id`          | `INTEGER`   | `PRIMARY KEY AUTOINCREMENT`  | Unique batch ID                                 |
| `file_name`   | `TEXT`      | `NOT NULL`                   | Original filename parsed                        |
| `source_name` | `TEXT`      | `NOT NULL`                   | E.g. "HDFC Bank Statement", "Zerodha Tradebook" |
| `imported_at` | `INTEGER`   | `NOT NULL`                   | Import epoch timestamp                          |
| `row_count`   | `INTEGER`   | `NOT NULL DEFAULT 0`         | Number of transactions created                  |
| `status`      | `TEXT`      | `NOT NULL DEFAULT 'SUCCESS'` | `SUCCESS`, `REVERTED`                           |

---

### Table 13: `transactions_fts` (Full-Text Deep Search Virtual Table)

SQLite FTS5 virtual table synchronized via Room triggers for deep search across payees,
descriptions, and notes.

```sql
CREATE VIRTUAL TABLE transactions_fts USING fts5(
    journal_id UNINDEXED,
    description,
    payee,
    notes,
    content='journal_entries',
    content_rowid='id'
);
```

### Tables 14–22: Additional Core, Sandbox & Metadata Entities (22 Total Entities in

`MoneyManagerDatabase`)

- **Table 14 (`recurring_transactions`)**: `RecurringTransactionEntity` — Scheduled rules
  (frequency, next due date, auto-execute flag).
- **Table 15 (`goals`)**: `GoalEntity` — Target savings goals, target dates, optional linked
  `envelope_id`.
- **Table 16 (`transaction_bookmarks`)**: `TransactionBookmarkEntity` — 1-tap quick entry templates
  (`sort_order`, `usage_count`).
- **Table 17 (`account_fiscal_snapshots`)**: `AccountFiscalSnapshotEntity` — Fiscal-year
  closing/opening snapshots for fast rollups.
- **Table 18 (`investment_trades`)**: `InvestmentTradeEntity` — Executed buy/sell/swing trades with
  itemized statutory charges (`brokerage_fee`, `stt`, `stamp_duty`, `exchange_turnover_fee`, `gst`,
  `dp_charges`, `total_charges`), realized P&L (`gross_pnl`, `net_pnl`), `trade_status`, and
  `LONG_TERM` / `TRADING` intent.
- **Table 19 (`tax_templates`)**: `TaxTemplateEntity` — Multi-jurisdiction statutory & custom tax
  brackets, CG rates, advance tax schedules, and country-adaptive policy fields (`rebate_mode`,
  `max_rebate_amount`, `allow_itemized_deductions`, `allow_stcl_against_ltcg`, `other_ltcg_rate`,
  `apply_cess_to_capital_gains`). Seeded with 8 profiles including `sg_iras_2024` (Singapore) and
  `au_ato_2024` (Australia).
- **Table 20 (`staged_transactions`)** (`StagedImportDao`): `StagedTransactionEntity` — Statement
  Sandbox staging rows (CSV/Excel/PDF) with nullable `raw_description` and `extracted_reference`
  for durable re-parsing/dedup, duplicate status (`FuzzyDuplicateMatcher`), optional
  `linked_asset_id` for Asset Service/Repair linking, and review state (`PENDING`, `UNCATEGORIZED`,
  `CONFIRMED_MOVED`, `DISCARDED`) before ledger commit.
- **Table 21 (`merchant_rules`)** (`StagedImportDao`): `MerchantRuleEntity` — Learned
  merchant/narration-to-category rules persisted during statement review.
- **Table 22 (`export_metadata`)** (`ExportMetadataDao`): `ExportMetadataEntity` — Self-describing
  snapshot metadata (`export_version`, `device_id`, `exported_at`) used by `DatabaseMergeEngine` for
  2-stage smart merge previews.

---

## 4. Database Optimization & Transaction Invariants

1. **Atomic Multi-Leg Transaction Enforcement:**
    - Any financial entry modifying accounts must occur within `@Transaction`.
    - Before insertion, verify: `abs(sumOfDebits - sumOfCredits) < 0.0001`.
2. **Cascading Foreign Key Integrity:**
    - Deleting a `journal_entry` cleanly cascades to its `ledger_entries`.
    - Deleting an `account` with existing ledger entries is restricted (`ON DELETE RESTRICT`) to
      prevent orphaned balance holes.
3. **DDL-Only Migrations:**
    - All migrations stored in `DatabaseMigrations.kt` using standard SQLite DDL statements.

---

## 5. Real-World Special Workflows

### A. Category & Subcategory Hierarchy

Categories and subcategories are unified directly inside the `accounts` table using the `parent_id`
column:

- **Parent Category:** `name = "Food & Dining"`, `type = "EXPENSE"`,
  `sub_type = "EXPENSE_CATEGORY"`, `parent_id = NULL`
- **Sub-Category 1:** `name = "Groceries"`, `type = "EXPENSE"`, `parent_id = <FoodAndDining.id>`
- **Sub-Category 2:** `name = "Restaurants"`, `type = "EXPENSE"`, `parent_id = <FoodAndDining.id>`

**Querying:** A single SQL query aggregates all spending across a parent category and all its
children:

```sql
SELECT SUM(le.amount) 
FROM ledger_entries le 
JOIN accounts a ON le.account_id = a.id 
WHERE a.id = :categoryId OR a.parent_id = :categoryId;
```

---

### B. Contra Entries (Self Transfers: Bank-to-Bank & ATM Cash Withdrawals)

When withdrawing ATM cash or transferring money between your own accounts (e.g., Main Salary
Account $\rightarrow$ Daily Spending Account):

- **Core Ledger Impact:**
    - **Debit:** Destination Account (e.g., `Asset:Cash Wallet` or
      `Asset:Spending Bank`) $\rightarrow$ +₹10,000
    - **Credit:** Source Account (e.g., `Asset:Main HDFC Bank`) $\rightarrow$ -₹10,000
    - **Net Worth Effect:** ₹0.00 change. No income, no expense recognized.
- **Envelope Layer Impact:**
    - **Zero Envelope Impact!** Because total liquid cash across all bank accounts and cash wallets
      remains unchanged, virtual envelopes do not need any deduction.

---

### C. Lending Money to Friends (Accounts Receivable)

Lending money is an **Asset transformation**, **never** an expense:

- **Account Setup:**
    - Create an account under `type = "ASSET"`, `sub_type = "RECEIVABLE"` (e.g.,
      `"Money Lent: Rahul"` or a parent `"Lending to Friends"` with individual child accounts).
    - Also register a record in `debt_loans` with `counterparty_name = "Rahul"`,
      `debt_type = "LENT_TO_OTHER"`, `principal_amount = 5000.0`.
- **When You Lend ₹5,000 from HDFC Bank:**
    - **Debit:** `Asset:Receivable (Rahul)` $\rightarrow$ +₹5,000 (Rahul now owes you ₹5,000)
    - **Credit:** `Asset:HDFC Bank` $\rightarrow$ -₹5,000 (Cash left your bank)
    - **Net Worth Effect:** ₹0.00 change (₹5,000 cash converted into a ₹5,000 IOU asset).
    - **Envelope Impact:** Liquid cash dropped by ₹5,000, so ₹5,000 is deducted from a virtual
      envelope (e.g., `Discretionary` or a dedicated `Lending / IOU` envelope).
- **When Rahul Repays ₹5,000 Later:**
    - **Debit:** `Asset:HDFC Bank` $\rightarrow$ +₹5,000 (Cash returned to bank)
    - **Credit:** `Asset:Receivable (Rahul)` $\rightarrow$ -₹5,000 (IOU asset settled)
    - **Envelope Impact:** +₹5,000 cash returned into your virtual envelope!

---

### D. Sunk Costs & Asset Value Visibility (The Gold Rule)

In `asset_holdings`, both the **realizable liquidation value** and the **sunk expenses** are
recorded permanently:

- `purchase_cost`: ₹90,000.00 (Base gold value capitalized into ledger)
- `frictional_cost`: ₹10,000.00 (Sunk costs: ₹7,000 making + ₹3,000 GST)
- `total_outlay`: ₹1,00,000.00 (Total cash spent)

**User UI Card Display:**
The user sees exact transparency:

```
┌───────────────────────────────────────────────┐
│ 24K Gold Jewelry (Tanishq)                    │
├───────────────────────────────────────────────┤
│ Current Liquid Resale Value:   ₹90,000.00     │
│ Total Outlay Paid:             ₹1,00,000.00   │
│ ├─ Base Asset Value:           ₹90,000.00     │
│ ├─ Making Charges (Sunk):      ₹7,000.00      │
│ └─ GST / Taxes (Sunk):         ₹3,000.00      │
└───────────────────────────────────────────────┘
```

1. **Net worth calculation** uses `purchase_cost` (₹90,000) so resale value is realistic.
2. **Asset detail screen** shows the full purchase outlay breakdown (`total_outlay` and
   `frictional_cost`) so the user never forgets how much was spent on fees and taxes.

---

## 7. Schema Migrations & `.db` Import/Merge Parity

Because Money Manager supports exporting, restoring, and hot-merging external `.db` / `.db.enc`
database files, **every Room schema migration (`MoneyManagerDatabase` version bump) must also update
the `.db` import/restore/merge pipeline**:

1. **Restore (`DatabaseBackupEngine.kt`)**: Pre-reopen integrity/metadata checks must not assume new
   tables or columns exist in older `.db` backups; Room `Migration(old, new)` must run cleanly on
   reopen.
2. **Hot-Merge (`DatabaseMergeEngine.kt`)**: `ATTACH`-based preview and merge SQL must handle new
   tables/columns and remain backward-compatible with older `backup_db` schemas (explicit column
   lists, safe defaults, or `sqlite_master` / `table_info` checks).
3. **Seeders & Scripts**: Sync `DefaultDataSeeder.kt`, `DatabaseSeeder.kt`, `StressDataSeeder.kt`,
   `scripts/generate_stress_db.py`, and `scripts/audit_seeder_schema.py` with the exported Room
   schema JSON.
4. **Verification**: Add migration + `.db` restore/merge tests in `DatabaseBackupEngineTest`,
   `DatabaseMergeEngineTest`, and `DataPortabilityRepositoryTest`.


