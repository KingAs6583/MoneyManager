---
name: double-entry-accounting-engine
description: Defines the core architectural rules, mathematical standards, and ledger execution patterns for Money Manager's modified double-entry accounting system, including asset capitalization, automated depreciation, frictional cost splits (The Gold Rule), dual-intent investment tracking (LONG_TERM vs TRADING), corporate actions, and standardized Double-precision rounding math.
---

# Modified Double-Entry Accounting & Ledger Engine Standards

This skill defines the mandatory financial modeling, mathematical precision, and transactional
integrity rules for the Money Manager accounting engine.

---

## 1. Accounting Equation & Balanced Ledger Transactions

The engine enforces a behind-the-scenes **Modified Double-Entry Accounting Model**:
$$\text{Assets} = \text{Liabilities} + \text{Equity} + (\text{Income} - \text{Expenses})$$

### Core Invariant

Every transaction writes a `JournalEntry` containing two or more `LedgerEntry` legs. The sum of
debits must strictly equal the sum of credits:
$$\sum \text{Debit Amounts} = \sum \text{Credit Amounts}$$

| Account Category | Normal Balance | Increases With | Decreases With |
|:-----------------|:---------------|:---------------|:---------------|
| **Asset**        | Debit          | Debit (+)      | Credit (-)     |
| **Liability**    | Credit         | Credit (+)     | Debit (-)      |
| **Equity**       | Credit         | Credit (+)     | Debit (-)      |
| **Income**       | Credit         | Credit (+)     | Debit (-)      |
| **Expense**      | Debit          | Debit (+)      | Credit (-)     |

---

## 2. Single-Entry Front-End UX with Atomic Multi-Legged Writes

Users interact with simple, frictionless single-entry forms (e.g., "Spent 500 on Groceries from HDFC
Bank"). The repository layer translates this into balanced ledger entries inside an atomic Room
`@Transaction`:

```kotlin
@Transaction
suspend fun recordExpense(
    fromAccountId: Long,
    expenseCategoryId: Long,
    amount: Double,
    description: String,
    timestamp: Long
) {
    val roundedAmount = FinancialMathUtils.roundFiat(amount)
    val journalId = insertJournalEntry(JournalEntryEntity(timestamp = timestamp, description = description))
    // Leg 1: Debit Expense
    insertLedgerEntry(LedgerEntryEntity(journalId = journalId, accountId = expenseCategoryId, amount = roundedAmount, type = EntryType.DEBIT))
    // Leg 2: Credit Asset (Bank/Cash)
    insertLedgerEntry(LedgerEntryEntity(journalId = journalId, accountId = fromAccountId, amount = roundedAmount, type = EntryType.CREDIT))
}
```

---

## 3. Sunk Costs & Frictional Expenses (The Gold Rule)

When purchasing assets with frictional expenses (e.g., buying gold or real estate with GST, making
charges, or brokerage):

- **Base Realizable Value:** Posts to the **Asset Account** (reflects true liquidation/resale
  value).
- **Frictional Costs:** Post directly to dedicated **Expense Accounts** (GST, Brokerage, Making
  Charges).

```
Example: Bought Gold for 100,000 (Base: 90,000, Making: 7,000, GST: 3,000) from Bank
- Debit: Asset (Gold)           -> +90,000
- Debit: Expense (Making Charge) -> +7,000
- Debit: Expense (GST)           -> +3,000
- Credit: Asset (Bank Account)   -> -100,000
```

---

## 4. Asset Capitalization & Automated Depreciation Rules

Purchases of durable high-value physical goods (e.g., laptops, smartphones, vehicles) must be
capitalized as **Assets**, not immediate expenses:

- **Capitalization:** Debit Asset (e.g., `Laptop Asset`), Credit Bank/Liability.
- **Depreciation Scheduler:** User-defined or automated monthly/annual schedules calculate
  depreciation:
    1. **Debit:** Depreciation Expense (`Expense:Depreciation`).
    2. **Credit:** Accumulated Depreciation (`Asset:AccumulatedDepreciation`).
    3. **Reserve Transfer (Optional Cash Flow Rule):** Move physical cash from checking to an
       `Upgrade/Replacement Reserve Bucket` to prepare for eventual replacement.

---

## 5. Dual-Intent Investments & P&L Tracking

Every investment holding is tagged with an explicit intention:

- **`TRADING`**:
    - Track short-term price fluctuations, realized P&L, STT, brokerage fees, and short-term capital
      gains tax liabilities.
    - P&L updates the Income statement immediately upon realization.
- **`LONG_TERM`**:
    - Track holding periods (> 12 or 36 months for tax rules), portfolio compounded annual growth
      rate (CAGR), and unrealized net worth without polluting daily trading P&L.

---

## 6. Corporate Actions & Dividends

- **Dividends:** Recorded as dedicated `Income:Dividends` entries linked directly to the parent
  Asset ID, updating cash balances without affecting asset principal quantity.
- **Stock Splits & Bonus Issues:** Create non-cash quantity adjustment ledger events, recomputing
  average cost per unit without changing overall cost basis.

---

## 7. Numerical Precision & Rounding Rules

1. **Double Storage:** All monetary and quantitative amounts are stored as `Double` in SQLite / Room
   entities.
2. **Standardized Math Utilities (`FinancialMathUtils`):**
    - **Fiat Currencies:** Always rounded to 2 decimal places using
      `BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_EVEN).toDouble()`.
    - **Asset Quantities:** Rounded to 4 or 6 decimal places (for fractional equities, mutual funds,
      or gold grams).
    - **Zero Tolerance Invariant:** Debit sum minus Credit sum must equal zero
      (`abs(debitSum - creditSum) < 0.0001`).
