---
name: virtual-envelope-allocation
description: Governs the decoupled two-layer virtual envelope (bucket) budgeting engine for Money Manager, including automated percentage/formula allocation rules upon income reception, manual overrides, liquid cash reconciliation invariants, and inter-envelope transfers.
---

# Virtual Envelope & Bucket Allocation Engine Standards

This skill defines the architectural standards, rules engine, and reconciliation patterns for Money
Manager's multi-bank virtual envelope (envelope budgeting / cash-split) system.

---

## 1. Decoupled Two-Layer Architecture

Money Manager operates on a **Decoupled Two-Layer Architecture**:

1. **Physical Ledger Layer (Layer 1):** Tracks physical bank accounts, credit cards, and cash
   wallets via modified double-entry accounting.
2. **Virtual Envelope Layer (Layer 2):** Sits as a dynamic overlay on top of total liquid cash
   balances, dividing liquid money into virtual envelopes (e.g., Necessities, Investments,
   Guilt-Free Spending, Emergency Fund, Asset Replacement).

> [!IMPORTANT]
> Virtual envelopes do **not** create separate physical bank accounts and do **not** bloat the
primary double-entry ledger. They track virtual claims against aggregate liquid cash.

---

## 2. Liquid Cash Reconciliation Invariant

At any given time, the total allocated funds across all virtual envelopes plus unallocated pool cash
must equal the total balances of liquid asset accounts (Cash + Checking/Savings Banks):
$$\sum \text{Envelope Balances} + \text{Unallocated Pool} = \sum \text{Liquid Bank \& Cash Balances}$$

- If an envelope becomes overspent, its balance turns negative or flags a "Deficit Warning" alerting
  the user to reallocate funds from another envelope.

---

## 3. Automated Rule-Based Income Allocation

When an incoming transaction of type `Income` is committed to the ledger:

1. **Rule Evaluation:** The engine queries active user-defined allocation rules (ordered by
   priority):
    - **Percentage Splits:** (e.g., 50% Essentials, 20% Savings, 30% Discretionary).
    - **Fixed Amount Caps:** (e.g., ₹20,000 to Emergency Fund until ₹200,000 cap is reached).
    - **Dynamic Spillover:** Once a capped bucket is full, remaining funds spill over to a
      designated default envelope (e.g., Long-Term Investment bucket).
2. **Interactive Preview / Confirmation:**
    - The user is shown an allocation preview sheet on income entry, allowing one-tap acceptance or
      manual percentage tweak before committing.

---

## 4. Manual Overrides & Inter-Envelope Transfers

- **Frictionless Transfers:** Users can reallocate funds between envelopes at will (e.g., moving
  ₹2,000 from `Dining Out` to `Vacation Fund`).
- **Audit Log of Allocations:** Envelope allocation adjustments are recorded in an
  `EnvelopeTransferEntity` table with timestamps and optional notes, providing a clear history of
  how budget priorities shifted over time.

---

## 5. Upgrade / Asset Replacement Reserve Bucket Integration

As specified in the accounting standards, when asset depreciation rules execute:

- The depreciation formula can automatically transfer equivalent cash from the general unallocated
  envelope into an **Upgrade/Replacement Reserve Bucket** for that specific asset category.
- When purchasing the replacement device years later, the reserve bucket funds the expense directly
  without shocking the monthly budget.
