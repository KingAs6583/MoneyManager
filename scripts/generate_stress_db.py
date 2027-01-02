#!/usr/bin/env python3
"""
MoneyManager High-Performance Stress Test Database Generator.

Generates a 100% Room-compatible SQLite database file (`money_manager_stress.db`)
aligned with MoneyManager's v1 schema and latest domain conventions:
  - Balanced double-entry journals (2-leg, MULTI_LEG, and SPLIT_EXPENSE)
  - Non-null split_gross_tax_amount / split_gross_friction_amount metadata
  - Independent Asset <-> Loan single-source-of-truth records with direct-to-seller
    split funding and optional EMI/schedule fields ("Loan: <Lender> - <Asset>")
  - Short P2P account naming ("Lent: <Name>" / "Owe: <Name>")
  - Voided transactions (is_voided = 1) for filter & ledger stress testing
  - MONTHLY loan-linked recurring_transactions + standard non-loan rules
  - Depreciating assets, depreciation schedules, maintenance journals, FTS5, and
    staged import sandbox rows

Usage:
    python scripts/generate_stress_db.py --count 10000 --out money_manager_stress.db
"""

import argparse
import json
import os
import random
import sqlite3
import time
from pathlib import Path

SCHEMA_JSON_PATH = (
    Path(__file__).resolve().parent.parent
    / "app"
    / "schemas"
    / "com.fidluc.moneymanager.data.database.MoneyManagerDatabase"
    / "1.json"
)

MULTI_LEG_JOURNAL_REF = "MULTI_LEG"
SPLIT_EXPENSE_REF = "SPLIT_EXPENSE"

DAY_MS = 86_400_000
VALID_ASSET_CATEGORIES = ("ELECTRONICS", "VEHICLE", "GOLD", "REAL_ESTATE", "OTHER")

MERCHANTS = [
    ("Starbucks Coffee", 4, False),
    ("Swiggy Gourmet Delivery", 4, False),
    ("Zomato Dining Pass", 4, False),
    ("Nature Basket Supermarket", 4, False),
    ("Whole Foods Market", 4, False),
    ("Uber Ride Service", 6, False),
    ("Shell Highway Petrol Station", 6, False),
    ("Metro SmartCard TopUp", 6, False),
    ("Apartment House Rent", 5, False),
    ("Broadband Fiber Gigabit", 5, False),
    ("Electricity Utility Bill", 5, False),
    ("Apple Store Hardware", 30, False),
    ("AWS Cloud Infrastructure", 30, False),
    ("TechCorp Salary Deposit", 3, True),
    ("Freelance Consulting Retainer", 50, True),
    ("Dividend Payout Credit", 47, True),
]

MULTI_LEG_TEMPLATES = [
    ("Restaurant Dining + GST", 4, 43, "Food & Dining base", "GST 18%"),
    ("Cloud Server + GST", 30, 43, "Infrastructure base", "GST 18%"),
    ("Hardware Purchase + Processing Fee", 30, 31, "Hardware base", "Sunk fee"),
    ("Flight Ticket + Airport Tax", 6, 31, "Base fare", "Airport charges"),
]

SPLIT_MERCHANTS = [
    ("Group Dinner at Bistro", 4),
    ("Weekend Cab Split", 6),
    ("Shared Utility Bill", 5),
    ("Team Lunch Order", 4),
]


def round_fiat(value: float) -> float:
    return round(float(value), 2)


def calc_reducing_emi(principal: float, annual_rate_pct: float, tenure_months: int) -> float:
    if tenure_months <= 0:
        return round_fiat(principal)
    if annual_rate_pct <= 0.0:
        return round_fiat(principal / tenure_months)
    r = (annual_rate_pct / 12.0) / 100.0
    factor = (1.0 + r) ** tenure_months
    return round_fiat(principal * r * factor / (factor - 1.0))


def apply_room_schema(cur: sqlite3.Cursor) -> int:
    """Create all Room tables, indices, and master metadata directly from Room's exported 1.json."""
    schema = json.loads(SCHEMA_JSON_PATH.read_text(encoding="utf-8"))
    db_meta = schema["database"]
    version = int(db_meta["version"])

    for entity in db_meta["entities"]:
        table_name = entity["tableName"]
        cur.execute(entity["createSql"].replace("${TABLE_NAME}", table_name))
        for idx in entity.get("indices", []):
            cur.execute(idx["createSql"].replace("${TABLE_NAME}", table_name))

    for setup_sql in db_meta.get("setupQueries", []):
        cur.execute(setup_sql)

    cur.execute(f"PRAGMA user_version = {version};")
    return len(db_meta["entities"])


def build_base_accounts(now_ms: int):
    """Master Chart of Accounts including short P2P prefixes and independent loan/asset accounts."""
    return [
        # Equity & Categories
        (1, "Opening Balances Equity", "EQUITY", "CAPITAL", None, 1, "INR", 0.0, now_ms, now_ms),
        (2, "Retained Earnings Equity", "EQUITY", "CAPITAL", None, 1, "INR", 0.0, now_ms, now_ms),
        (3, "Salary & Wages", "INCOME", "INCOME_CATEGORY", None, 1, "INR", 0.0, now_ms, now_ms),
        (4, "Food & Dining", "EXPENSE", "EXPENSE_CATEGORY", None, 1, "INR", 0.0, now_ms, now_ms),
        (5, "Housing & Utilities", "EXPENSE", "EXPENSE_CATEGORY", None, 1, "INR", 0.0, now_ms, now_ms),
        (6, "Transportation", "EXPENSE", "EXPENSE_CATEGORY", None, 1, "INR", 0.0, now_ms, now_ms),
        (7, "Cash Wallet", "ASSET", "CASH", None, 1, "INR", 0.0, now_ms, now_ms),
        (8, "Advance Tax", "ASSET", "RECEIVABLE", None, 1, "INR", 0.0, now_ms, now_ms),
        (9, "Tax Withholding", "ASSET", "RECEIVABLE", None, 1, "INR", 0.0, now_ms, now_ms),
        (10, "Apex Salary Bank Account", "ASSET", "BANK", None, 1, "INR", 0.0, now_ms, now_ms),
        (11, "Income Tax Expense", "EXPENSE", "EXPENSE_CATEGORY", 55, 1, "INR", 0.0, now_ms, now_ms),
        (12, "Reserve Savings Bank", "ASSET", "BANK", None, 1, "INR", 0.0, now_ms, now_ms),
        (13, "Alpha Brokerage Vault", "ASSET", "BROKERAGE", None, 1, "INR", 0.0, now_ms, now_ms),
        (14, "Prime Wealth Account", "ASSET", "BROKERAGE", None, 1, "INR", 0.0, now_ms, now_ms),
        (22, "Global Trust Credit Card", "LIABILITY", "CREDIT_CARD", None, 1, "INR", 100000.0, now_ms, now_ms),
        (30, "Gadgets & Technology", "EXPENSE", "EXPENSE_CATEGORY", None, 1, "INR", 0.0, now_ms, now_ms),
        (31, "Taxes & Sunk Fees", "EXPENSE", "EXPENSE_CATEGORY", None, 1, "INR", 0.0, now_ms, now_ms),
        (43, "Making Charges & GST", "EXPENSE", "EXPENSE_CATEGORY", 31, 1, "INR", 0.0, now_ms, now_ms),
        (46, "TechCorp Salary Income", "INCOME", "INCOME_CATEGORY", 3, 1, "INR", 0.0, now_ms, now_ms),
        (47, "Dividends Income", "INCOME", "INCOME_CATEGORY", 57, 1, "INR", 0.0, now_ms, now_ms),
        (50, "Freelance Consulting", "INCOME", "INCOME_CATEGORY", None, 1, "INR", 0.0, now_ms, now_ms),
        (55, "Tax & Statutory", "EXPENSE", "EXPENSE_CATEGORY", None, 1, "INR", 0.0, now_ms, now_ms),
        (56, "Finance & Debt", "EXPENSE", "EXPENSE_CATEGORY", None, 1, "INR", 0.0, now_ms, now_ms),
        (57, "Investment & Passive Income", "INCOME", "INCOME_CATEGORY", None, 1, "INR", 0.0, now_ms, now_ms),
        (61, "Electricity", "EXPENSE", "EXPENSE_CATEGORY", 5, 1, "INR", 0.0, now_ms, now_ms),
        (62, "Water", "EXPENSE", "EXPENSE_CATEGORY", 5, 1, "INR", 0.0, now_ms, now_ms),
        (63, "Mobile & Internet", "EXPENSE", "EXPENSE_CATEGORY", 5, 1, "INR", 0.0, now_ms, now_ms),
        # P2P accounts using short prefixes (Lent: / Owe:)
        (70, "Lent: Rahul Sharma", "ASSET", "RECEIVABLE", None, 1, "INR", 0.0, now_ms, now_ms),
        (71, "Lent: Priya Patel", "ASSET", "RECEIVABLE", None, 1, "INR", 0.0, now_ms, now_ms),
        (72, "Owe: Amit Verma", "LIABILITY", "PAYABLE", None, 1, "INR", 0.0, now_ms, now_ms),
        # Physical Asset accounts linked to financed assets
        (80, "Sedan Vehicle", "ASSET", "PHYSICAL_ASSET", None, 1, "INR", 0.0, now_ms, now_ms),
        (81, "Studio Workstation", "ASSET", "PHYSICAL_ASSET", None, 1, "INR", 0.0, now_ms, now_ms),
        (82, "Studio Workstation (2)", "ASSET", "PHYSICAL_ASSET", None, 1, "INR", 0.0, now_ms, now_ms),
        # Independent Loan accounts ("Loan: <Lender> - <Asset>" + collision suffix + unsecured)
        (90, "Loan: Apex Bank - Sedan Vehicle", "LIABILITY", "LOAN", None, 1, "INR", 0.0, now_ms, now_ms),
        (91, "Loan: Apex Bank - Studio Workstation", "LIABILITY", "LOAN", None, 1, "INR", 0.0, now_ms, now_ms),
        (92, "Loan: Apex Bank - Studio Workstation (2)", "LIABILITY", "LOAN", None, 1, "INR", 0.0, now_ms, now_ms),
        (93, "Loan: Metro Fin - Personal Loan", "LIABILITY", "LOAN", None, 1, "INR", 0.0, now_ms, now_ms),
    ]


def build_envelopes(now_ms: int):
    return [
        (1, "Emergency Fund", "#FFB74D", "emergency", 0.0, 0.0, None, 0.0, None, 0, 0, now_ms, "SAVINGS_GOAL", "ACCUMULATE", 1, now_ms),
        (2, "General Reserve", "#E57373", "policy", 10000.0, 100000.0, None, 50000.0, None, 1, 0, now_ms, "RESERVE", "ACCUMULATE", 1, now_ms),
        (3, "Living Essentials", "#4CAF50", "shopping_bag", 25000.0, 0.0, None, 0.0, None, 2, 0, now_ms, "SPENDING", "SWEEP_TO_POOL", 0, now_ms),
        (4, "Groceries & Dining", "#10B981", "Shopping", 18000.0, 25000.0, None, 0.0, None, 3, 0, now_ms, "SPENDING", "SWEEP_TO_POOL", 0, now_ms),
    ]


def seed_bulk_transactions(
    cur: sqlite3.Cursor,
    rng: random.Random,
    target_count: int,
    now_ms: int,
):
    """
    Generate `target_count` balanced journals with realistic mix:
      - ~82% standard 2-leg income/expense
      - ~10% MULTI_LEG (base + GST/fees DR, split payment CR, gross salary with TDS)
      - ~5%  SPLIT_EXPENSE (with non-null split_gross_tax_amount / split_gross_friction_amount,
                            including tax-free splits with custom reference_no)
      - ~3%  voided journals (is_voided = 1)
    Returns (next_journal_id, stats_dict).
    """
    journals = []
    legs = []
    fts_rows = []
    stats = {
        "standard": 0,
        "multi_leg": 0,
        "split_expense": 0,
        "split_custom_ref_tax_free": 0,
        "voided": 0,
    }

    liquid_accounts = (7, 10, 12)
    payment_accounts = (7, 10, 12, 22)
    friend_accounts = (70, 71)

    for j_id in range(1, target_count + 1):
        tx_time = now_ms - rng.randint(0, 365) * DAY_MS
        roll = rng.random()

        if roll < 0.10:
            # Multi-leg journal entry
            variant = j_id % 3
            if variant == 0:
                desc, base_acc, tax_acc, base_note, tax_note = rng.choice(MULTI_LEG_TEMPLATES)
                base_amt = round_fiat(rng.uniform(100.0, 8000.0))
                tax_amt = round_fiat(base_amt * 0.18)
                total_amt = round_fiat(base_amt + tax_amt)
                pay_acc = rng.choice(payment_accounts)
                env_id = 4 if base_acc in (4, 6) else 3
                journals.append((
                    j_id, tx_time, desc, MULTI_LEG_JOURNAL_REF, "MANUAL", 0,
                    None, tax_amt, 0.0, None, None, tx_time, tx_time
                ))
                legs.append((j_id, base_acc, env_id, "DEBIT", base_amt, base_note))
                legs.append((j_id, tax_acc, None, "DEBIT", tax_amt, tax_note))
                legs.append((j_id, pay_acc, None, "CREDIT", total_amt, "Total settlement"))
                notes = f"{base_note} + {tax_note}"
            elif variant == 1:
                desc = "Split Payment Hardware Purchase"
                cash_amt = round_fiat(rng.uniform(200.0, 2000.0))
                bank_amt = round_fiat(rng.uniform(500.0, 6000.0))
                total_amt = round_fiat(cash_amt + bank_amt)
                journals.append((
                    j_id, tx_time, desc, MULTI_LEG_JOURNAL_REF, "MANUAL", 0,
                    None, 0.0, 0.0, None, None, tx_time, tx_time
                ))
                legs.append((j_id, 30, 3, "DEBIT", total_amt, "Combined purchase"))
                legs.append((j_id, 7, None, "CREDIT", cash_amt, "Cash share"))
                legs.append((j_id, 10, None, "CREDIT", bank_amt, "Bank transfer share"))
                notes = "Multi-leg split funding (Cash + Bank)"
            else:
                desc = "Monthly Salary with TDS Withholding"
                gross_amt = round_fiat(rng.uniform(40000.0, 120000.0))
                tds_amt = round_fiat(gross_amt * 0.10)
                net_amt = round_fiat(gross_amt - tds_amt)
                journals.append((
                    j_id, tx_time, desc, MULTI_LEG_JOURNAL_REF, "MANUAL", 0,
                    None, 0.0, 0.0, None, None, tx_time, tx_time
                ))
                legs.append((j_id, 10, None, "DEBIT", net_amt, "Net salary credited"))
                legs.append((j_id, 9, None, "DEBIT", tds_amt, "TDS withheld at source"))
                legs.append((j_id, 46, None, "CREDIT", gross_amt, "Gross salary"))
                notes = "Multi-leg salary with TDS"
            ref_no = MULTI_LEG_JOURNAL_REF
            stats["multi_leg"] += 1

        elif roll < 0.15:
            # Split expense with non-null split_gross_tax_amount / split_gross_friction_amount
            desc, cat_acc = rng.choice(SPLIT_MERCHANTS)
            pay_acc = rng.choice(payment_accounts)
            friend_acc = rng.choice(friend_accounts)
            env_id = 4 if cat_acc in (4, 6) else 3
            is_tax_free_custom_ref = (j_id % 4 == 0)

            gross_base = round_fiat(rng.uniform(400.0, 4000.0))
            if is_tax_free_custom_ref:
                gross_tax = 0.0
                gross_friction = 0.0
                ref_no = f"TX-SPLIT-FREE-{j_id:05d}"
                stats["split_custom_ref_tax_free"] += 1
            else:
                gross_tax = round_fiat(gross_base * 0.18)
                gross_friction = round_fiat(rng.uniform(10.0, 60.0))
                ref_no = SPLIT_EXPENSE_REF

            total_paid = round_fiat(gross_base + gross_tax + gross_friction)
            friend_share = round_fiat(total_paid / 2.0)
            my_share = round_fiat(total_paid - friend_share)
            my_tax = round_fiat(gross_tax / 2.0)
            my_friction = round_fiat(gross_friction / 2.0)

            journals.append((
                j_id, tx_time, desc, ref_no, "MANUAL", 0,
                None, my_tax, my_friction, gross_tax, gross_friction, tx_time, tx_time
            ))
            legs.append((j_id, cat_acc, env_id, "DEBIT", my_share, "My split share"))
            legs.append((j_id, friend_acc, None, "DEBIT", friend_share, "Friend split share"))
            legs.append((j_id, pay_acc, None, "CREDIT", total_paid, "Total paid to merchant"))
            notes = f"Split expense (gross tax={gross_tax}, gross fee={gross_friction})"
            stats["split_expense"] += 1

        else:
            # Standard 2-leg transaction (with ~3% marked voided)
            merchant, cat_acc, is_income = rng.choice(MERCHANTS)
            amount = round_fiat(rng.uniform(50.0, 15000.0))
            is_voided = 1 if roll >= 0.97 else 0
            ref_no = f"TX-VOID-{j_id:06d}" if is_voided else f"TX-STRESS-{j_id:06d}"
            asset_acc = rng.choice(liquid_accounts)

            journals.append((
                j_id, tx_time, merchant, ref_no, "MANUAL", is_voided,
                None, 0.0, 0.0, None, None, tx_time, tx_time
            ))
            if is_income:
                legs.append((j_id, asset_acc, None, "DEBIT", amount, ""))
                legs.append((j_id, cat_acc, None, "CREDIT", amount, ""))
            else:
                env_id = 4 if cat_acc in (4, 6) else 3
                legs.append((j_id, cat_acc, env_id, "DEBIT", amount, ""))
                legs.append((j_id, asset_acc, None, "CREDIT", amount, ""))
            notes = f"Stress test transaction #{j_id} for {merchant}"
            if is_voided:
                stats["voided"] += 1
            else:
                stats["standard"] += 1

        fts_rows.append((j_id, journals[-1][2], ref_no, notes))

    cur.executemany(
        """
        INSERT INTO journal_entries (
            id, timestamp, description, reference_no, source_type,
            payment_rail, bank_narration, is_voided,
            linked_asset_id, tax_amount, frictional_cost,
            split_gross_tax_amount, split_gross_friction_amount,
            created_at, updated_at
        ) VALUES (?, ?, ?, ?, ?, NULL, NULL, ?, ?, ?, ?, ?, ?, ?, ?)
        """,
        journals,
    )
    cur.executemany(
        """
        INSERT INTO ledger_entries (
            journal_id, account_id, envelope_id, entry_type, amount, notes
        ) VALUES (?, ?, ?, ?, ?, ?)
        """,
        legs,
    )
    cur.executemany(
        "INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (?, ?, ?, ?)",
        fts_rows,
    )
    return target_count + 1, stats


def seed_assets_loans_and_recurring(cur: sqlite3.Cursor, next_j_id: int, now_ms: int):
    """
    Seed:
      - 3 financed assets using direct-to-seller split/full funding (no fake bank disbursement)
      - 1 settled unsecured formal loan
      - 3 P2P debt_loans linked to Lent:/Owe: accounts
      - MONTHLY loan-linked recurring rules + standard non-loan rules
      - 20 depreciating stress assets with depreciation schedules & maintenance journals
    """
    # --- Financed showcase assets (single source of truth) ---
    financed_specs = [
        # (asset_id, acc_id, name, cat, total_cost, down_pmt, rate, tenure, due_day, loan_id, loan_acc_id, counterparty, days_ago)
        (101, 80, "Sedan Vehicle", "VEHICLE", 900000.0, 200000.0, 8.9, 60, 5, 1, 90, "Apex Bank", 180),
        (102, 81, "Studio Workstation", "ELECTRONICS", 180000.0, 30000.0, 11.5, 24, 10, 2, 91, "Apex Bank", 120),
        (103, 82, "Studio Workstation (2)", "ELECTRONICS", 150000.0, 0.0, 12.0, 18, 15, 3, 92, "Apex Bank", 60),
    ]

    asset_rows = []
    loan_rows = []
    journals = []
    legs = []
    fts_rows = []
    recurring_rows = []

    for (
        a_id, a_acc_id, a_name, a_cat, total_cost, down_pmt,
        rate, tenure, due_day, loan_id, loan_acc_id, lender, days_ago
    ) in financed_specs:
        purchase_ts = now_ms - days_ago * DAY_MS
        financed_amt = round_fiat(total_cost - down_pmt)
        emi = calc_reducing_emi(financed_amt, rate, tenure)
        due_ts = purchase_ts + tenure * 30 * DAY_MS

        asset_rows.append((
            a_id, a_acc_id, a_name, a_cat, purchase_ts, total_cost,
            0.0, round_fiat(total_cost * 0.15), tenure, "STRAIGHT_LINE", 1.0, "unit",
            total_cost, total_cost, "", "ACTIVE", 2, 0.0, 0.0, 1,
            f"Direct-to-seller financed via {lender}", now_ms
        ))
        loan_rows.append((
            loan_id, loan_acc_id, a_id, lender, "FORMAL_LOAN", financed_amt,
            rate, "REDUCING", tenure, due_day, purchase_ts, due_ts, emi,
            "ACTIVE", f"Collateralized on {a_name}", now_ms
        ))

        # Capitalization journal: DR Asset = total_cost, CR Bank = down_pmt (if >0), CR Loan = financed_amt
        ref_no = f"TX-CAP-LOAN-{a_id}"
        desc = f"Capitalized {a_name} via {lender}"
        journals.append((
            next_j_id, purchase_ts, desc, ref_no, "MANUAL", 0,
            a_id, 0.0, 0.0, None, None, purchase_ts, purchase_ts
        ))
        legs.append((next_j_id, a_acc_id, None, "DEBIT", total_cost, "Asset capitalized"))
        if down_pmt > 0.0:
            legs.append((next_j_id, 10, None, "CREDIT", down_pmt, "Down payment from bank"))
        legs.append((next_j_id, loan_acc_id, None, "CREDIT", financed_amt, "Direct-to-seller loan"))
        fts_rows.append((next_j_id, desc, ref_no, f"Direct-to-seller financing ({a_name})"))
        next_j_id += 1

        # Active MONTHLY loan-linked recurring EMI rule
        recurring_rows.append((
            loan_id, f"EMI - {a_name}", emi, 10, loan_acc_id, None, loan_id,
            "MONTHLY", 1, now_ms + 7 * DAY_MS, now_ms - 23 * DAY_MS,
            0, 1, 2, 1, f"Monthly EMI for {lender} - {a_name}", now_ms, now_ms
        ))

    # Settled unsecured personal loan (no linked asset)
    loan_rows.append((
        4, 93, None, "Metro Fin", "FORMAL_LOAN", 50000.0,
        13.0, "REDUCING", 12, 20, now_ms - 400 * DAY_MS, now_ms - 35 * DAY_MS,
        calc_reducing_emi(50000.0, 13.0, 12), "SETTLED",
        "Settled unsecured personal loan", now_ms
    ))

    # P2P loans matching Lent:/Owe: accounts
    loan_rows.extend([
        (5, 70, None, "Rahul Sharma", "LENT_TO_OTHER", 12000.0, 0.0, "REDUCING", None, None, now_ms - 40 * DAY_MS, None, None, "ACTIVE", "Split & personal lending", now_ms),
        (6, 71, None, "Priya Patel", "LENT_TO_OTHER", 8500.0, 0.0, "REDUCING", None, None, now_ms - 25 * DAY_MS, None, None, "ACTIVE", "Shared trip advance", now_ms),
        (7, 72, None, "Amit Verma", "BORROWED_FROM_OTHER", 5000.0, 0.0, "REDUCING", None, None, now_ms - 15 * DAY_MS, None, None, "ACTIVE", "Short-term borrowed amount", now_ms),
    ])

    # Non-loan recurring rules (mixed frequencies allowed)
    recurring_rows.extend([
        (10, "Apartment House Rent", 25000.0, 10, 5, 3, None, "MONTHLY", 1, now_ms + 5 * DAY_MS, None, 0, 1, 2, 1, "Monthly rent", now_ms, now_ms),
        (11, "Weekly Grocery Budget", 3500.0, 10, 4, 4, None, "WEEKLY", 1, now_ms + 3 * DAY_MS, None, 0, 1, 1, 1, "Weekly groceries", now_ms, now_ms),
        (12, "Annual Cloud Backup", 4999.0, 22, 30, 3, None, "YEARLY", 1, now_ms + 90 * DAY_MS, None, 0, 1, 7, 1, "Annual renewal", now_ms, now_ms),
    ])

    # --- 20 Stress Depreciating Assets + Schedules + Maintenance ---
    dep_rows = []
    dep_id = 1
    for a_id in range(1, 21):
        purchase_date = now_ms - (a_id * 30 + 60) * DAY_MS
        purchase_cost = round_fiat(25000.0 + a_id * 5000.0)
        salvage_value = round_fiat(purchase_cost * 0.1)
        life_months = 36
        cat = VALID_ASSET_CATEGORIES[a_id % len(VALID_ASSET_CATEGORIES)]
        asset_rows.append((
            a_id, 10, f"Stress Asset #{a_id}", cat, purchase_date, purchase_cost,
            0.0, salvage_value, life_months, "STRAIGHT_LINE", 1.0, "unit", purchase_cost,
            purchase_cost, "", "ACTIVE", 2, 0.0, 0.0, 1, f"Stress fixture asset #{a_id}", now_ms
        ))
        monthly_dep = round_fiat((purchase_cost - salvage_value) / life_months)
        acc_dep = 0.0
        for p_idx in range(1, 4):
            acc_dep = round_fiat(acc_dep + monthly_dep)
            book_val = round_fiat(purchase_cost - acc_dep)
            dep_ts = purchase_date + p_idx * 30 * DAY_MS
            dep_rows.append((dep_id, a_id, p_idx, dep_ts, monthly_dep, acc_dep, book_val, 1, None))
            dep_id += 1

        maint_ts = purchase_date + 45 * DAY_MS
        maint_amt = round_fiat(500.0 + a_id * 50.0)
        ref_no = f"TX-MAINT-{a_id:04d}"
        desc = f"Maintenance for Stress Asset #{a_id}"
        journals.append((
            next_j_id, maint_ts, desc, ref_no, "MANUAL", 0,
            a_id, 0.0, 0.0, None, None, maint_ts, maint_ts
        ))
        legs.append((next_j_id, 30, None, "DEBIT", maint_amt, "Maintenance expense"))
        legs.append((next_j_id, 10, None, "CREDIT", maint_amt, ""))
        fts_rows.append((next_j_id, desc, ref_no, f"Maintenance for asset #{a_id}"))
        next_j_id += 1

    cur.executemany(
        """
        INSERT INTO asset_holdings (
            id, account_id, asset_name, category, purchase_date, purchase_cost,
            frictional_cost, salvage_value, useful_life_months, depreciation_method,
            quantity, unit, unit_price, current_market_rate, purity, status,
            reserve_envelope_id, expected_return_rate, opportunity_cost_rate,
            include_in_net_worth, notes, updated_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """,
        asset_rows,
    )
    cur.executemany(
        """
        INSERT INTO debt_loans (
            id, account_id, asset_id, counterparty_name, debt_type,
            principal_amount, interest_rate, interest_type, tenure_months,
            payment_due_day, start_date, due_date, emi_amount, status, notes, updated_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """,
        loan_rows,
    )
    cur.executemany(
        """
        INSERT INTO depreciation_schedules (
            id, asset_id, period_index, period_timestamp, depreciation_amount,
            accumulated_depreciation, book_value, is_executed, executed_journal_id
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
        """,
        dep_rows,
    )
    cur.executemany(
        """
        INSERT INTO journal_entries (
            id, timestamp, description, reference_no, source_type,
            payment_rail, bank_narration, is_voided,
            linked_asset_id, tax_amount, frictional_cost,
            split_gross_tax_amount, split_gross_friction_amount,
            created_at, updated_at
        ) VALUES (?, ?, ?, ?, ?, NULL, NULL, ?, ?, ?, ?, ?, ?, ?, ?)
        """,
        journals,
    )
    cur.executemany(
        """
        INSERT INTO ledger_entries (
            journal_id, account_id, envelope_id, entry_type, amount, notes
        ) VALUES (?, ?, ?, ?, ?, ?)
        """,
        legs,
    )
    cur.executemany(
        "INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (?, ?, ?, ?)",
        fts_rows,
    )
    cur.executemany(
        """
        INSERT INTO recurring_transactions (
            id, title, amount, from_account_id, to_account_id, envelope_id,
            debt_loan_id, frequency, interval, next_due_date, last_executed_date,
            auto_post, is_reminder_enabled, reminder_days_before, is_active,
            notes, created_at, updated_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """,
        recurring_rows,
    )
    return next_j_id, len(asset_rows), len(loan_rows), len(recurring_rows)


def seed_staged_imports(cur: sqlite3.Cursor, rng: random.Random, staged_count: int, now_ms: int):
    if staged_count <= 0:
        return
    cur.execute(
        "INSERT INTO import_batches (id, file_name, source_name, imported_at, row_count, status, raw_config_json) VALUES (?, ?, ?, ?, ?, ?, ?)",
        (1, "stress_statement.csv", "Stress Sandbox", now_ms, staged_count, "PENDING", "{}"),
    )
    staged_rows = []
    for s_id in range(1, staged_count + 1):
        stg_time = now_ms - rng.randint(1, 30) * DAY_MS
        desc = f"Staged Import Row #{s_id}"
        debit = round_fiat(rng.uniform(100.0, 5000.0))
        staged_rows.append((
            s_id, 1, 10, stg_time, desc, debit, 0.0, 250000.0,
            f"fp_stress_{s_id}", "NONE", None, None, 4, "Food & Dining",
            None, 1, "PENDING", stg_time, stg_time
        ))
    cur.executemany(
        """
        INSERT INTO staged_transactions (
            id, batch_id, target_account_id, timestamp, description,
            extracted_merchant, payment_rail, match_source, narration_quality,
            debit_amount, credit_amount, balance, fingerprint,
            duplicate_status, matched_journal_id, matched_description,
            suggested_category_id, suggested_category_name, linked_asset_id,
            is_selected_for_move, status, created_at, updated_at
        ) VALUES (?, ?, ?, ?, ?, NULL, NULL, 'NONE', 'CLEAR', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """,
        staged_rows,
    )


def verify_database(conn: sqlite3.Connection) -> None:
    """Validate accounting, FK, and new domain invariants on the generated database."""
    cur = conn.cursor()

    fk_errors = cur.execute("PRAGMA foreign_key_check;").fetchall()
    if fk_errors:
        raise AssertionError(f"Foreign key violations found: {fk_errors[:5]}")

    unbalanced = cur.execute(
        """
        SELECT journal_id,
               COUNT(*) AS leg_count,
               SUM(CASE WHEN entry_type = 'DEBIT' THEN amount ELSE 0.0 END) AS dr,
               SUM(CASE WHEN entry_type = 'CREDIT' THEN amount ELSE 0.0 END) AS cr
        FROM ledger_entries
        GROUP BY journal_id
        HAVING leg_count < 2 OR ABS(dr - cr) >= 0.005
        """
    ).fetchall()
    if unbalanced:
        raise AssertionError(f"Unbalanced or <2-leg journals found: {unbalanced[:5]}")

    legacy_p2p = cur.execute(
        "SELECT name FROM accounts WHERE name LIKE 'Receivable:%' OR name LIKE 'Payable:%'"
    ).fetchall()
    if legacy_p2p:
        raise AssertionError(f"Legacy P2P account prefixes found: {legacy_p2p}")

    bad_splits = cur.execute(
        """
        SELECT id, reference_no FROM journal_entries
        WHERE reference_no = ?
          AND (split_gross_tax_amount IS NULL OR split_gross_friction_amount IS NULL)
        """,
        (SPLIT_EXPENSE_REF,),
    ).fetchall()
    if bad_splits:
        raise AssertionError(f"SPLIT_EXPENSE journals missing gross tax metadata: {bad_splits[:5]}")

    bad_recurring = cur.execute(
        """
        SELECT id, title, frequency FROM recurring_transactions
        WHERE debt_loan_id IS NOT NULL AND frequency != 'MONTHLY'
        """
    ).fetchall()
    if bad_recurring:
        raise AssertionError(f"Non-MONTHLY loan-linked recurring rules found: {bad_recurring}")


def generate_stress_database(out_path: str, target_count: int, staged_count: int = 0, seed: int = 42, verify: bool = True):
    if os.path.exists(out_path):
        os.remove(out_path)

    rng = random.Random(seed)
    start_time = time.time()

    print(f"[*] Initializing SQLite database: {out_path} (seed={seed})")
    conn = sqlite3.connect(out_path)
    cur = conn.cursor()
    cur.execute("PRAGMA foreign_keys = ON;")
    cur.execute("PRAGMA journal_mode = WAL;")
    cur.execute("PRAGMA synchronous = NORMAL;")

    entity_count = apply_room_schema(cur)
    print(f"[*] Created Room v1 schema ({entity_count} entities) from 1.json...")

    now_ms = int(time.time() * 1000)

    base_accounts = sorted(build_base_accounts(now_ms), key=lambda row: (row[4] is not None, row[0]))
    cur.executemany(
        "INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, credit_limit, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
        base_accounts,
    )
    cur.executemany(
        "INSERT INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, target_date, floor_amount, linked_account_id, order_index, is_archived, created_at, envelope_type, rollover_mode, is_protected, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
        build_envelopes(now_ms),
    )

    print(f"[*] Generating {target_count:,} balanced transactions (incl. MULTI_LEG, SPLIT_EXPENSE, voided)...")
    next_j_id, stats = seed_bulk_transactions(cur, rng, target_count, now_ms)

    print("[*] Seeding financed assets, independent loans, recurring rules & depreciation...")
    next_j_id, asset_cnt, loan_cnt, recurring_cnt = seed_assets_loans_and_recurring(cur, next_j_id, now_ms)

    print(f"[*] Seeding {staged_count:,} staged import sandbox rows...")
    seed_staged_imports(cur, rng, staged_count, now_ms)

    conn.commit()

    if verify:
        print("[*] Verifying double-entry, FK, and schema invariants...")
        verify_database(conn)

    total_journals = cur.execute("SELECT COUNT(*) FROM journal_entries").fetchone()[0]
    total_legs = cur.execute("SELECT COUNT(*) FROM ledger_entries").fetchone()[0]
    total_fts = cur.execute("SELECT COUNT(*) FROM transactions_fts").fetchone()[0]
    conn.close()

    elapsed = time.time() - start_time
    size_mb = os.path.getsize(out_path) / (1024 * 1024)

    print("\n[+] STRESS TEST DATABASE GENERATED SUCCESSFULLY!")
    print(f"    - Output File: {os.path.abspath(out_path)} ({size_mb:.2f} MB)")
    print(f"    - Journals: {total_journals:,} (standard={stats['standard']:,}, multi_leg={stats['multi_leg']:,}, split={stats['split_expense']:,} [custom_ref_tax_free={stats['split_custom_ref_tax_free']:,}], voided={stats['voided']:,})")
    print(f"    - Ledger Legs: {total_legs:,} | FTS Rows: {total_fts:,}")
    print(f"    - Assets: {asset_cnt} | Debt/Loans: {loan_cnt} | Recurring Rules: {recurring_cnt} | Staged: {staged_count:,}")
    print(f"    - Time: {elapsed:.2f}s ({total_journals / max(elapsed, 0.001):.0f} tx/sec)")


def main():
    parser = argparse.ArgumentParser(description="Generate Room-compatible stress test SQLite DB for MoneyManager.")
    parser.add_argument("--count", type=int, default=10000, help="Bulk transactions to generate (default: 10000)")
    parser.add_argument("--staged", type=int, default=1000, help="Staged import rows to generate (default: 1000)")
    parser.add_argument("--seed", type=int, default=42, help="PRNG seed for reproducibility (default: 42)")
    parser.add_argument("--out", type=str, default="money_manager_stress.db", help="Output SQLite DB path")
    parser.add_argument("--no-verify", action="store_true", help="Skip post-generation invariant checks")
    args = parser.parse_args()

    generate_stress_database(args.out, args.count, args.staged, args.seed, not args.no_verify)


if __name__ == "__main__":
    main()
