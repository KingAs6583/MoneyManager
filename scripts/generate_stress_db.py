#!/usr/bin/env python3
"""
MoneyManager High-Performance Stress Test Database Generator.

Generates a 100% Room-compatible SQLite database file (`money_manager_stress.db`)
populated with thousands of realistic, balanced double-entry transactions, accounts,
envelopes, FTS search rows, investment positions, and staged statement imports.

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

MERCHANTS = [
    ("Starbucks Coffee", 4, "Food & Dining", False),
    ("Swiggy Gourmet Delivery", 4, "Food & Dining", False),
    ("Zomato Dining Pass", 4, "Food & Dining", False),
    ("Nature Basket Supermarket", 4, "Food & Dining", False),
    ("Whole Foods Market", 4, "Food & Dining", False),
    ("Uber Ride Service", 6, "Transportation", False),
    ("Shell Highway Petrol Station", 6, "Transportation", False),
    ("Metro SmartCard TopUp", 6, "Transportation", False),
    ("Apartment House Rent", 5, "Housing & Utilities", False),
    ("Broadband Fiber Gigabit", 5, "Housing & Utilities", False),
    ("Electricity Utility Bill", 5, "Housing & Utilities", False),
    ("Apple Store Hardware", 30, "Gadgets & Technology", False),
    ("AWS Cloud Infrastructure", 30, "Gadgets & Technology", False),
    ("TechCorp Salary Deposit", 3, "Salary & Wages", True),
    ("Freelance Consulting Retainer", 50, "Freelance Consulting", True),
    ("Dividend Payout Credit", 47, "Dividends Income", True)
]

def generate_stress_database(out_path, target_count):
    if os.path.exists(out_path):
        os.remove(out_path)

    print(f"[*] Initializing SQLite database: {out_path}")
    conn = sqlite3.connect(out_path)
    cur = conn.cursor()

    # Enable WAL mode and performance pragmas
    cur.execute("PRAGMA journal_mode = WAL;")
    cur.execute("PRAGMA synchronous = NORMAL;")

    # Execute DDL from Room 1.json
    entity_count = apply_room_schema(cur)
    print(f"[*] Created Room v1 schema ({entity_count} entities) from 1.json...")
    conn.commit()

    now_ms = int(time.time() * 1000)
    day_ms = 86_400_000

    print("[*] Seeding Chart of Accounts and Default System Rows...")
    # Accounts (IDs 1..20)
    accounts_data = [
        (1, 'Opening Balances Equity', 'EQUITY', 'CAPITAL', None, 1, 'INR', 0.0, now_ms, now_ms),
        (2, 'Retained Earnings Equity', 'EQUITY', 'CAPITAL', None, 1, 'INR', 0.0, now_ms, now_ms),
        (3, 'Salary & Wages', 'INCOME', 'INCOME_CATEGORY', None, 1, 'INR', 0.0, now_ms, now_ms),
        (4, 'Food & Dining', 'EXPENSE', 'EXPENSE_CATEGORY', None, 1, 'INR', 0.0, now_ms, now_ms),
        (5, 'Housing & Utilities', 'EXPENSE', 'EXPENSE_CATEGORY', None, 1, 'INR', 0.0, now_ms, now_ms),
        (6, 'Transportation', 'EXPENSE', 'EXPENSE_CATEGORY', None, 1, 'INR', 0.0, now_ms, now_ms),
        (7, 'Cash Wallet', 'ASSET', 'CASH', None, 1, 'INR', 0.0, now_ms, now_ms),
        (8, 'Advance Tax', 'ASSET', 'RECEIVABLE', None, 1, 'INR', 0.0, now_ms, now_ms),
        (9, 'Tax Withholding', 'ASSET', 'RECEIVABLE', None, 1, 'INR', 0.0, now_ms, now_ms),
        (10, 'Apex Salary Bank Account', 'ASSET', 'BANK', None, 1, 'INR', 0.0, now_ms, now_ms),
        (11, 'Income Tax Expense', 'EXPENSE', 'EXPENSE_CATEGORY', 55, 1, 'INR', 0.0, now_ms, now_ms),
        (12, 'Reserve Savings Bank', 'ASSET', 'BANK', None, 1, 'INR', 0.0, now_ms, now_ms),
        (13, 'Alpha Brokerage Vault', 'ASSET', 'BROKERAGE', None, 1, 'INR', 0.0, now_ms, now_ms),
        (14, 'Prime Wealth Account', 'ASSET', 'BROKERAGE', None, 1, 'INR', 0.0, now_ms, now_ms),
        (22, 'Global Trust Credit Card', 'LIABILITY', 'CREDIT_CARD', None, 1, 'INR', 100000.0, now_ms, now_ms),
        (30, 'Gadgets & Technology', 'EXPENSE', 'EXPENSE_CATEGORY', None, 1, 'INR', 0.0, now_ms, now_ms),
        (46, 'TechCorp Salary Income', 'INCOME', 'INCOME_CATEGORY', 3, 1, 'INR', 0.0, now_ms, now_ms),
        (47, 'Dividends Income', 'INCOME', 'INCOME_CATEGORY', 57, 1, 'INR', 0.0, now_ms, now_ms),
        (50, 'Freelance Consulting', 'INCOME', 'INCOME_CATEGORY', None, 1, 'INR', 0.0, now_ms, now_ms),
        (55, 'Tax & Statutory', 'EXPENSE', 'EXPENSE_CATEGORY', None, 1, 'INR', 0.0, now_ms, now_ms),
        (56, 'Finance & Debt', 'EXPENSE', 'EXPENSE_CATEGORY', None, 1, 'INR', 0.0, now_ms, now_ms),
        (57, 'Investment & Passive Income', 'INCOME', 'INCOME_CATEGORY', None, 1, 'INR', 0.0, now_ms, now_ms),
        (61, 'Electricity', 'EXPENSE', 'EXPENSE_CATEGORY', 5, 1, 'INR', 0.0, now_ms, now_ms),
        (62, 'Water', 'EXPENSE', 'EXPENSE_CATEGORY', 5, 1, 'INR', 0.0, now_ms, now_ms),
        (63, 'Mobile & Internet', 'EXPENSE', 'EXPENSE_CATEGORY', 5, 1, 'INR', 0.0, now_ms, now_ms)
    ]
    cur.executemany(
        "INSERT INTO accounts (id, name, type, sub_type, parent_id, is_active, currency, credit_limit, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
        accounts_data
    )

    # Envelopes
    envelopes_data = [
        (1, 'Emergency Fund', '#FFB74D', 'emergency', 0.0, 0.0, 0, 0, now_ms, 'SAVINGS_GOAL', 'ACCUMULATE', 1, now_ms),
        (2, 'General Reserve', '#E57373', 'policy', 10000.0, 100000.0, 1, 0, now_ms, 'ASSET_RESERVE', 'ACCUMULATE', 0, now_ms),
        (3, 'Living Essentials', '#4CAF50', 'shopping_bag', 25000.0, 0.0, 2, 0, now_ms, 'SPENDING', 'SWEEP_TO_POOL', 0, now_ms),
        (4, 'Groceries & Dining', '#10B981', 'Shopping', 18000.0, 25000.0, 3, 0, now_ms, 'SPENDING', 'SWEEP_TO_POOL', 0, now_ms)
    ]
    cur.executemany(
        "INSERT INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, order_index, is_archived, created_at, envelope_type, rollover_mode, is_protected, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
        envelopes_data
    )

    print(f"[*] Generating {target_count:,} balanced transactions...")
    start_time = time.time()

    journals = []
    legs = []
    fts_rows = []

    expense_accounts = [4, 5, 6, 30]
    asset_accounts = [7, 10, 12]

    # Pre-generate batch transactions for high performance insertion
    for j_id in range(1, target_count + 1):
        # Timeline distribution across 365 days
        offset_days = random.randint(0, 365)
        tx_time = now_ms - (offset_days * day_ms)
        merchant, category_id, _, is_income = random.choice(MERCHANTS)
        amount = round(random.uniform(50.0, 15000.0), 2)
        ref_no = f"TX-STRESS-{j_id:06d}"
        notes = f"Stress test dataset transaction #{j_id} for {merchant}"

        # Journal Entry
        journals.append((j_id, tx_time, merchant, ref_no, 'MANUAL', 0, tx_time, tx_time))

        # Balanced Double-Entry Legs
        asset_acc = random.choice(asset_accounts)
        if is_income:
            legs.append((j_id, asset_acc, None, 'DEBIT', amount))
            legs.append((j_id, category_id, None, 'CREDIT', amount))
        else:
            envelope_id = 4 if category_id in [4, 6] else 3
            legs.append((j_id, category_id, envelope_id, 'DEBIT', amount))
            legs.append((j_id, asset_acc, None, 'CREDIT', amount))

        # FTS Virtual Search Row
        fts_rows.append((j_id, merchant, ref_no, notes))

    # Bulk Insert
    print("[*] Bulk inserting Journal Entries...")
    cur.executemany(
        "INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
        journals
    )

    print("[*] Bulk inserting Balanced Ledger Legs...")
    cur.executemany(
        "INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount) VALUES (?, ?, ?, ?, ?)",
        legs
    )

    print("[*] Bulk inserting FTS Search Indexes...")
    cur.executemany(
        "INSERT INTO transactions_fts (rowid, description, reference_no, notes) VALUES (?, ?, ?, ?)",
        fts_rows
    )

    # Seed Import Batch + Staged Transactions (Sandbox stress testing)
    print("[*] Seeding Staged Import Sandbox Transactions...")
    cur.execute(
        "INSERT INTO import_batches (id, file_name, source_name, imported_at, row_count, status, raw_config_json) VALUES (?, ?, ?, ?, ?, ?, ?)",
        (1, "stress_statement.csv", "Stress Sandbox", now_ms, 1000, "PENDING", "{}"),
    )
    staged_rows = []
    for s_id in range(1, 1001):
        stg_time = now_ms - random.randint(1, 30) * day_ms
        desc = f"Staged Import Row #{s_id}"
        debit = round(random.uniform(100.0, 5000.0), 2)
        staged_rows.append((s_id, 1, 10, stg_time, desc, debit, 0.0, 250000.0, f"fp_stress_{s_id}", 'NONE', None, None, 4, 'Food & Dining', None, 1, 'PENDING', stg_time, stg_time))

    cur.executemany(
        "INSERT INTO staged_transactions (id, batch_id, target_account_id, timestamp, description, debit_amount, credit_amount, balance, fingerprint, duplicate_status, matched_journal_id, matched_description, suggested_category_id, suggested_category_name, linked_asset_id, is_selected_for_move, status, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
        staged_rows
    )

    # Seed active assets, executed depreciation schedules, and linked maintenance journals
    print("[*] Seeding Active Assets, Depreciation Schedules & Maintenance Journals...")
    asset_rows = []
    dep_rows = []
    maint_journals = []
    maint_legs = []
    dep_id = 1
    next_j_id = target_count + 1
    for a_id in range(1, 21):
        purchase_date = now_ms - (a_id * 30 + 60) * day_ms
        purchase_cost = round(25000.0 + a_id * 5000.0, 2)
        salvage_value = round(purchase_cost * 0.1, 2)
        life_months = 36
        asset_rows.append((
            a_id, 10, f"Stress Asset #{a_id}", "EQUIPMENT", purchase_date, purchase_cost,
            0.0, salvage_value, life_months, "STRAIGHT_LINE", 1.0, "unit", purchase_cost,
            purchase_cost, "", "ACTIVE", 2, 0.0, 0.0, 1, f"Stress fixture asset #{a_id}", now_ms
        ))
        monthly_dep = round((purchase_cost - salvage_value) / life_months, 2)
        acc_dep = 0.0
        for p_idx in range(1, 4):
            acc_dep = round(acc_dep + monthly_dep, 2)
            book_val = round(purchase_cost - acc_dep, 2)
            dep_ts = purchase_date + p_idx * 30 * day_ms
            dep_rows.append((dep_id, a_id, p_idx, dep_ts, monthly_dep, acc_dep, book_val, 1, None))
            dep_id += 1
        maint_ts = purchase_date + 45 * day_ms
        maint_amt = round(500.0 + a_id * 50.0, 2)
        maint_journals.append((
            next_j_id, maint_ts, f"Maintenance for Stress Asset #{a_id}", f"TX-MAINT-{a_id:04d}",
            "MANUAL", 0, a_id, maint_ts, maint_ts
        ))
        maint_legs.append((next_j_id, 30, None, "DEBIT", maint_amt))
        maint_legs.append((next_j_id, 10, None, "CREDIT", maint_amt))
        next_j_id += 1

    cur.executemany(
        "INSERT INTO asset_holdings (id, account_id, asset_name, category, purchase_date, purchase_cost, frictional_cost, salvage_value, useful_life_months, depreciation_method, quantity, unit, unit_price, current_market_rate, purity, status, reserve_envelope_id, expected_return_rate, opportunity_cost_rate, include_in_net_worth, notes, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
        asset_rows
    )
    cur.executemany(
        "INSERT INTO depreciation_schedules (id, asset_id, period_index, period_timestamp, depreciation_amount, accumulated_depreciation, book_value, is_executed, executed_journal_id) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
        dep_rows
    )
    cur.executemany(
        "INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, linked_asset_id, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
        maint_journals
    )
    cur.executemany(
        "INSERT INTO ledger_entries (journal_id, account_id, envelope_id, entry_type, amount) VALUES (?, ?, ?, ?, ?)",
        maint_legs
    )

    conn.commit()
    elapsed = time.time() - start_time
    file_size_mb = os.path.getsize(out_path) / (1024 * 1024)

    print(f"\n[+] STRESS TEST DATABASE GENERATED SUCCESSFULLY!")
    print(f"    - Output File: {os.path.abspath(out_path)}")
    print(f"    - Database Size: {file_size_mb:.2f} MB")
    print(f"    - Total Journal Entries: {target_count:,}")
    print(f"    - Total Ledger Legs: {len(legs):,}")
    print(f"    - Total FTS Search Rows: {len(fts_rows):,}")
    print(f"    - Generation Time: {elapsed:.2f} seconds ({target_count / elapsed:.0f} tx/sec)")

    conn.close()

def main():
    parser = argparse.ArgumentParser(description="Generate high-volume stress testing SQLite database for MoneyManager Room DB.")
    parser.add_argument("--count", type=int, default=10000, help="Number of balanced transactions to generate (default: 10000)")
    parser.add_argument("--out", type=str, default="money_manager_stress.db", help="Output database path (default: money_manager_stress.db)")
    args = parser.parse_args()

    generate_stress_database(args.out, args.count)

if __name__ == "__main__":
    main()
