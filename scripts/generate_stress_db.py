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
import os
import random
import sqlite3
import time

DDL_STATEMENTS = [
    """CREATE TABLE IF NOT EXISTS `accounts` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `name` TEXT NOT NULL,
        `type` TEXT NOT NULL,
        `sub_type` TEXT NOT NULL,
        `parent_id` INTEGER,
        `default_envelope_id` INTEGER,
        `is_active` INTEGER NOT NULL,
        `currency` TEXT NOT NULL,
        `credit_limit` REAL NOT NULL DEFAULT 0.0,
        `billing_cycle_day` INTEGER NOT NULL DEFAULT 1,
        `payment_due_day` INTEGER NOT NULL DEFAULT 15,
        `display_percentage` REAL,
        `created_at` INTEGER NOT NULL,
        `updated_at` INTEGER NOT NULL,
        `include_in_net_worth` INTEGER NOT NULL DEFAULT 1
    );""",
    """CREATE TABLE IF NOT EXISTS `journal_entries` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `timestamp` INTEGER NOT NULL,
        `description` TEXT NOT NULL,
        `reference_no` TEXT NOT NULL DEFAULT '',
        `source_type` TEXT NOT NULL DEFAULT 'MANUAL',
        `is_voided` INTEGER NOT NULL DEFAULT 0,
        `import_batch_id` INTEGER,
        `linked_asset_id` INTEGER,
        `reversal_of_id` INTEGER,
        `created_at` INTEGER NOT NULL,
        `updated_at` INTEGER NOT NULL
    );""",
    """CREATE TABLE IF NOT EXISTS `ledger_entries` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `journal_id` INTEGER NOT NULL,
        `account_id` INTEGER NOT NULL,
        `envelope_id` INTEGER,
        `entry_type` TEXT NOT NULL,
        `amount` REAL NOT NULL
    );""",
    """CREATE TABLE IF NOT EXISTS `envelopes` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `name` TEXT NOT NULL,
        `color_hex` TEXT NOT NULL,
        `icon_name` TEXT NOT NULL,
        `target_monthly_budget` REAL NOT NULL,
        `cap_amount` REAL NOT NULL,
        `order_index` INTEGER NOT NULL DEFAULT 0,
        `is_archived` INTEGER NOT NULL DEFAULT 0,
        `created_at` INTEGER NOT NULL,
        `envelope_type` TEXT NOT NULL DEFAULT 'SPENDING',
        `rollover_mode` TEXT NOT NULL DEFAULT 'SWEEP_TO_POOL',
        `is_protected` INTEGER NOT NULL DEFAULT 0,
        `updated_at` INTEGER NOT NULL
    );""",
    """CREATE TABLE IF NOT EXISTS `envelope_rules` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `income_category_id` INTEGER NOT NULL,
        `envelope_id` INTEGER NOT NULL,
        `rule_type` TEXT NOT NULL,
        `allocation_value` REAL NOT NULL,
        `priority` INTEGER NOT NULL DEFAULT 1,
        `spillover_envelope_id` INTEGER,
        `is_active` INTEGER NOT NULL DEFAULT 1,
        `updated_at` INTEGER NOT NULL
    );""",
    """CREATE TABLE IF NOT EXISTS `envelope_transactions` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `envelope_id` INTEGER NOT NULL,
        `transfer_to_envelope_id` INTEGER,
        `amount` REAL NOT NULL,
        `timestamp` INTEGER NOT NULL,
        `notes` TEXT NOT NULL DEFAULT ''
    );""",
    """CREATE TABLE IF NOT EXISTS `asset_holdings` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `account_id` INTEGER NOT NULL,
        `asset_name` TEXT NOT NULL,
        `category` TEXT NOT NULL,
        `purchase_date` INTEGER NOT NULL,
        `purchase_cost` REAL NOT NULL,
        `frictional_cost` REAL NOT NULL DEFAULT 0.0,
        `salvage_value` REAL NOT NULL DEFAULT 0.0,
        `useful_life_months` INTEGER NOT NULL DEFAULT 0,
        `depreciation_method` TEXT NOT NULL DEFAULT 'NONE',
        `quantity` REAL NOT NULL DEFAULT 1.0,
        `unit` TEXT NOT NULL DEFAULT 'UNITS',
        `unit_price` REAL NOT NULL DEFAULT 0.0,
        `current_market_rate` REAL NOT NULL DEFAULT 0.0,
        `purity` TEXT NOT NULL DEFAULT '',
        `status` TEXT NOT NULL DEFAULT 'ACTIVE',
        `reserve_envelope_id` INTEGER,
        `include_in_net_worth` INTEGER NOT NULL DEFAULT 1,
        `notes` TEXT NOT NULL DEFAULT '',
        `expected_return_rate` REAL NOT NULL DEFAULT 0.0,
        `opportunity_cost_rate` REAL NOT NULL DEFAULT 0.0,
        `updated_at` INTEGER NOT NULL
    );""",
    """CREATE TABLE IF NOT EXISTS `depreciation_schedules` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `asset_id` INTEGER NOT NULL,
        `period_index` INTEGER NOT NULL,
        `period_timestamp` INTEGER NOT NULL,
        `depreciation_amount` REAL NOT NULL,
        `accumulated_depreciation` REAL NOT NULL,
        `book_value` REAL NOT NULL,
        `is_executed` INTEGER NOT NULL DEFAULT 0,
        `executed_journal_id` INTEGER
    );""",
    """CREATE TABLE IF NOT EXISTS `investment_positions` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `account_id` INTEGER NOT NULL,
        `symbol` TEXT NOT NULL,
        `name` TEXT NOT NULL,
        `asset_type` TEXT NOT NULL,
        `intent_tag` TEXT NOT NULL DEFAULT 'LONG_TERM',
        `quantity` REAL NOT NULL,
        `average_buy_price` REAL NOT NULL,
        `current_price` REAL NOT NULL,
        `unrealized_pnl` REAL NOT NULL,
        `currency` TEXT NOT NULL,
        `updated_at` INTEGER NOT NULL,
        `notes` TEXT NOT NULL DEFAULT '',
        `sinking_fund_asset_id` INTEGER,
        `interest_rate` REAL,
        `maturity_date` INTEGER,
        `start_date` INTEGER,
        `compounding_frequency` TEXT,
        `is_cumulative` INTEGER,
        `face_value` REAL,
        `payout_bank_account_id` INTEGER
    );""",
    """CREATE TABLE IF NOT EXISTS `corporate_actions` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `position_id` INTEGER NOT NULL,
        `action_type` TEXT NOT NULL,
        `timestamp` INTEGER NOT NULL,
        `ratio_numerator` REAL NOT NULL DEFAULT 1.0,
        `ratio_denominator` REAL NOT NULL DEFAULT 1.0,
        `cash_amount` REAL NOT NULL DEFAULT 0.0,
        `quantity_delta` REAL NOT NULL DEFAULT 0.0,
        `journal_id` INTEGER,
        `notes` TEXT NOT NULL DEFAULT ''
    );""",
    """CREATE TABLE IF NOT EXISTS `debt_loans` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `account_id` INTEGER NOT NULL,
        `asset_id` INTEGER,
        `counterparty_name` TEXT NOT NULL,
        `debt_type` TEXT NOT NULL,
        `principal_amount` REAL NOT NULL,
        `interest_rate` REAL NOT NULL DEFAULT 0.0,
        `tenure_months` INTEGER,
        `payment_due_day` INTEGER,
        `start_date` INTEGER NOT NULL,
        `due_date` INTEGER,
        `emi_amount` REAL,
        `status` TEXT NOT NULL DEFAULT 'ACTIVE',
        `notes` TEXT NOT NULL DEFAULT '',
        `updated_at` INTEGER NOT NULL
    );""",
    """CREATE TABLE IF NOT EXISTS `import_batches` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `file_name` TEXT NOT NULL,
        `source_name` TEXT NOT NULL,
        `imported_at` INTEGER NOT NULL,
        `row_count` INTEGER NOT NULL,
        `status` TEXT NOT NULL,
        `raw_config_json` TEXT NOT NULL DEFAULT ''
    );""",
    """CREATE VIRTUAL TABLE IF NOT EXISTS `transactions_fts` USING fts4(
        `description` TEXT,
        `reference_no` TEXT,
        `notes` TEXT
    );""",
    """CREATE TABLE IF NOT EXISTS `recurring_transactions` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `title` TEXT NOT NULL,
        `amount` REAL NOT NULL,
        `from_account_id` INTEGER NOT NULL,
        `to_account_id` INTEGER NOT NULL,
        `envelope_id` INTEGER,
        `frequency` TEXT NOT NULL,
        `interval` INTEGER NOT NULL DEFAULT 1,
        `next_due_date` INTEGER NOT NULL,
        `is_active` INTEGER NOT NULL DEFAULT 1,
        `auto_post` INTEGER NOT NULL DEFAULT 0,
        `is_reminder_enabled` INTEGER NOT NULL DEFAULT 1,
        `notes` TEXT NOT NULL DEFAULT '',
        `created_at` INTEGER NOT NULL,
        `updated_at` INTEGER NOT NULL
    );""",
    """CREATE TABLE IF NOT EXISTS `financial_goals` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `name` TEXT NOT NULL,
        `target_amount` REAL NOT NULL,
        `saved_amount` REAL NOT NULL DEFAULT 0.0,
        `target_date` INTEGER NOT NULL,
        `envelope_id` INTEGER NOT NULL,
        `is_completed` INTEGER NOT NULL DEFAULT 0, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL
    );""",
    """CREATE TABLE IF NOT EXISTS `transaction_bookmarks` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `title` TEXT NOT NULL,
        `amount` REAL NOT NULL,
        `transaction_type` TEXT NOT NULL,
        `from_account_id` INTEGER NOT NULL,
        `to_account_id` INTEGER NOT NULL,
        `envelope_id` INTEGER,
        `has_tax` INTEGER NOT NULL DEFAULT 0,
        `tax_rate` REAL NOT NULL DEFAULT 0.0,
        `tax_mode` TEXT NOT NULL DEFAULT 'EXCLUSIVE',
        `tax_account_id` INTEGER,
        `inherit_tax_from_profile` INTEGER NOT NULL DEFAULT 0,
        `notes` TEXT NOT NULL DEFAULT '',
        `order_index` INTEGER NOT NULL DEFAULT 0,
        `created_at` INTEGER NOT NULL,
        `updated_at` INTEGER NOT NULL
    );""",
    """CREATE TABLE IF NOT EXISTS `account_fiscal_snapshots` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `account_id` INTEGER NOT NULL,
        `fiscal_year` TEXT NOT NULL,
        `fy_start_timestamp` INTEGER NOT NULL,
        `fy_end_timestamp` INTEGER NOT NULL,
        `opening_balance` REAL NOT NULL,
        `total_debit` REAL NOT NULL,
        `total_credit` REAL NOT NULL,
        `closing_balance` REAL NOT NULL,
        `is_closed` INTEGER NOT NULL DEFAULT 0,
        `last_recalculated_at` INTEGER NOT NULL
    );""",
    """CREATE TABLE IF NOT EXISTS `investment_trades` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `account_id` INTEGER NOT NULL,
        `symbol` TEXT NOT NULL,
        `company_name` TEXT NOT NULL,
        `asset_type` TEXT NOT NULL,
        `trade_type` TEXT NOT NULL,
        `intent_tag` TEXT NOT NULL DEFAULT 'LONG_TERM',
        `quantity` REAL NOT NULL,
        `entry_price` REAL NOT NULL,
        `trade_timestamp` INTEGER NOT NULL,
        `exit_price` REAL NOT NULL DEFAULT 0.0,
        `exit_timestamp` INTEGER,
        `gross_pnl` REAL NOT NULL DEFAULT 0.0,
        `total_charges` REAL NOT NULL DEFAULT 0.0,
        `net_pnl` REAL NOT NULL DEFAULT 0.0,
        `trade_status` TEXT NOT NULL DEFAULT 'OPEN',
        `notes` TEXT NOT NULL DEFAULT '',
        `journal_id` INTEGER,
        `sinking_fund_asset_id` INTEGER
    );""",
    """CREATE TABLE IF NOT EXISTS `tax_templates` (
        `id` TEXT PRIMARY KEY NOT NULL,
        `display_name` TEXT NOT NULL,
        `country_code` TEXT NOT NULL,
        `currency_code` TEXT NOT NULL,
        `is_custom` INTEGER NOT NULL DEFAULT 0,
        `is_default` INTEGER NOT NULL DEFAULT 0,
        `fiscal_year_start_month` INTEGER NOT NULL DEFAULT 4,
        `standard_deduction` REAL NOT NULL DEFAULT 0.0,
        `income_tax_brackets_json` TEXT NOT NULL DEFAULT '[]',
        `zero_tax_rebate_limit` REAL NOT NULL DEFAULT 0.0,
        `cess_or_surtax_pct` REAL NOT NULL DEFAULT 0.0,
        `equity_holding_period_days` INTEGER NOT NULL DEFAULT 365,
        `other_asset_holding_period_days` INTEGER NOT NULL DEFAULT 730,
        `stcg_rate` REAL NOT NULL DEFAULT 0.15,
        `ltcg_rate` REAL NOT NULL DEFAULT 0.10,
        `ltcg_annual_exemption` REAL NOT NULL DEFAULT 0.0,
        `advance_tax_threshold` REAL NOT NULL DEFAULT 0.0,
        `advance_tax_schedule_json` TEXT NOT NULL DEFAULT '[]',
        `default_indirect_tax_rate` REAL NOT NULL DEFAULT 0.0,
        `default_indirect_tax_mode` TEXT NOT NULL DEFAULT 'EXCLUSIVE',
        `indirect_tax_name` TEXT NOT NULL DEFAULT 'GST',
        `default_withholding_rate` REAL NOT NULL DEFAULT 0.0,
        `withholding_tax_name` TEXT NOT NULL DEFAULT 'TDS',
        `created_at` INTEGER NOT NULL,
        `updated_at` INTEGER NOT NULL
    );""",
    """CREATE TABLE IF NOT EXISTS `staged_transactions` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `batch_id` INTEGER NOT NULL,
        `target_account_id` INTEGER NOT NULL,
        `timestamp` INTEGER NOT NULL,
        `description` TEXT NOT NULL,
        `debit_amount` REAL NOT NULL,
        `credit_amount` REAL NOT NULL,
        `balance` REAL,
        `fingerprint` TEXT NOT NULL,
        `duplicate_status` TEXT NOT NULL DEFAULT 'NONE',
        `matched_journal_id` INTEGER,
        `matched_description` TEXT,
        `suggested_category_id` INTEGER,
        `suggested_category_name` TEXT NOT NULL DEFAULT '',
        `is_selected_for_move` INTEGER NOT NULL DEFAULT 1,
        `status` TEXT NOT NULL DEFAULT 'PENDING',
        `created_at` INTEGER NOT NULL,
        `updated_at` INTEGER NOT NULL
    );""",
    """CREATE TABLE IF NOT EXISTS `merchant_rules` (
        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        `normalized_pattern` TEXT NOT NULL,
        `category_id` INTEGER NOT NULL,
        `is_expense` INTEGER NOT NULL,
        `hit_count` INTEGER NOT NULL DEFAULT 1,
        `updated_at` INTEGER NOT NULL
    );"""
]

MERCHANTS = [
    ("Starbucks Coffee", 4, "Food & Dining"),
    ("Swiggy Gourmet Delivery", 4, "Food & Dining"),
    ("Zomato Dining Pass", 4, "Food & Dining"),
    ("Nature Basket Supermarket", 4, "Food & Dining"),
    ("Whole Foods Market", 4, "Food & Dining"),
    ("Uber Ride Service", 6, "Transportation"),
    ("Shell Highway Petrol Station", 6, "Transportation"),
    ("Metro SmartCard TopUp", 6, "Transportation"),
    ("Apartment House Rent", 5, "Housing & Utilities"),
    ("Broadband Fiber Gigabit", 5, "Housing & Utilities"),
    ("Electricity Utility Bill", 5, "Housing & Utilities"),
    ("Apple Store Hardware", 30, "Gadgets & Technology"),
    ("AWS Cloud Infrastructure", 30, "Gadgets & Technology"),
    ("TechCorp Salary Deposit", 3, "Salary & Wages"),
    ("Freelance Consulting Retainer", 50, "Freelance Consulting"),
    ("Dividend Payout Credit", 47, "Dividends Income")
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

    # Execute DDL
    print("[*] Creating Room v1 schema (21 entities)...")
    for ddl in DDL_STATEMENTS:
        cur.execute(ddl)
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
        (11, 'Income Tax Expense', 'EXPENSE', 'EXPENSE_CATEGORY', None, 1, 'INR', 0.0, now_ms, now_ms),
        (12, 'Reserve Savings Bank', 'ASSET', 'BANK', None, 1, 'INR', 0.0, now_ms, now_ms),
        (13, 'Alpha Brokerage Vault', 'ASSET', 'BROKERAGE', None, 1, 'INR', 0.0, now_ms, now_ms),
        (14, 'Prime Wealth Account', 'ASSET', 'BROKERAGE', None, 1, 'INR', 0.0, now_ms, now_ms),
        (22, 'Global Trust Credit Card', 'LIABILITY', 'CREDIT_CARD', None, 1, 'INR', 100000.0, now_ms, now_ms),
        (30, 'Gadgets & Technology', 'EXPENSE', 'EXPENSE_CATEGORY', None, 1, 'INR', 0.0, now_ms, now_ms),
        (46, 'TechCorp Salary Income', 'INCOME', 'INCOME_CATEGORY', 3, 1, 'INR', 0.0, now_ms, now_ms),
        (47, 'Dividends Income', 'INCOME', 'INCOME_CATEGORY', None, 1, 'INR', 0.0, now_ms, now_ms),
        (50, 'Freelance Consulting', 'INCOME', 'INCOME_CATEGORY', None, 1, 'INR', 0.0, now_ms, now_ms)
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
        merchant, category_id, _ = random.choice(MERCHANTS)
        amount = round(random.uniform(50.0, 15000.0), 2)
        ref_no = f"TX-STRESS-{j_id:06d}"
        notes = f"Stress test dataset transaction #{j_id} for {merchant}"

        # Journal Entry
        journals.append((j_id, tx_time, merchant, ref_no, 'MANUAL', 0, tx_time, tx_time))

        # Balanced Double-Entry Legs (Debit Expense, Credit Asset/Bank)
        from_acc = random.choice(asset_accounts)
        envelope_id = 4 if category_id in [4, 6] else 3
        legs.append((j_id, category_id, envelope_id, 'DEBIT', amount))
        legs.append((j_id, from_acc, None, 'CREDIT', amount))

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

    # Seed Staged Transactions (Sandbox stress testing)
    print("[*] Seeding Staged Import Sandbox Transactions...")
    staged_rows = []
    for s_id in range(1, 1001):
        stg_time = now_ms - random.randint(1, 30) * day_ms
        desc = f"Staged Import Row #{s_id}"
        debit = round(random.uniform(100.0, 5000.0), 2)
        staged_rows.append((s_id, 1, 10, stg_time, desc, debit, 0.0, 250000.0, f"fp_stress_{s_id}", 'NONE', None, None, 4, 'Food & Dining', 1, 'PENDING', stg_time, stg_time))

    cur.executemany(
        "INSERT INTO staged_transactions (id, batch_id, target_account_id, timestamp, description, debit_amount, credit_amount, balance, fingerprint, duplicate_status, matched_journal_id, matched_description, suggested_category_id, suggested_category_name, is_selected_for_move, status, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
        staged_rows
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
