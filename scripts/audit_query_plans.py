#!/usr/bin/env python3
"""
SQLite EXPLAIN QUERY PLAN & Latency Audit for Money Manager.

Generates a temporary 10k-row Room-compatible SQLite database via
`scripts/generate_stress_db.py` (schema loaded directly from Room's 1.json)
and profiles core DAO queries from LedgerDao, LedgerAnalyticsDao, AccountDao,
and AssetDao for full table scans, temp B-trees, and warm execution latency.

Usage:
    .venv\\Scripts\\python.exe scripts\\audit_query_plans.py --count 10000 --out perf-results\\query_plans
"""

from __future__ import annotations

import argparse
import json
import re
import sqlite3
import sys
import time
from pathlib import Path

SCRIPT_DIR = Path(__file__).resolve().parent
sys.path.insert(0, str(SCRIPT_DIR))
from generate_stress_db import generate_stress_database  # noqa: E402

QUERIES = [
    {
        "name": "LedgerDao.observeRecentTransactions(50)",
        "dao": "LedgerDao",
        "budget_ms": 50.0,
        "sql": """
            SELECT * FROM journal_entries
            WHERE is_voided = 0 AND reversal_of_id IS NULL
            ORDER BY timestamp DESC, id DESC
            LIMIT 50 OFFSET 0
        """,
        "params": (),
    },
    {
        "name": "LedgerDao.getNonVoidedTransactionsPagedSync(100)",
        "dao": "LedgerDao",
        "budget_ms": 50.0,
        "sql": """
            SELECT * FROM journal_entries
            WHERE is_voided = 0 AND reversal_of_id IS NULL
              AND timestamp >= ? AND timestamp <= ?
            ORDER BY timestamp ASC, id ASC
            LIMIT 100 OFFSET 0
        """,
        "params": ("START_MS", "END_MS"),
    },
    {
        "name": "LedgerDao.observeTransactionsForAccount(50)",
        "dao": "LedgerDao",
        "budget_ms": 50.0,
        "sql": """
            SELECT j.* FROM journal_entries j
            WHERE j.is_voided = 0 AND j.reversal_of_id IS NULL
              AND EXISTS (
                  SELECT 1 FROM ledger_entries l
                  WHERE l.journal_id = j.id AND l.account_id = 10
              )
            ORDER BY j.timestamp DESC, j.id DESC
            LIMIT 50 OFFSET 0
        """,
        "params": (),
    },
    {
        "name": "LedgerDao.searchTransactions(FTS4)",
        "dao": "LedgerDao",
        "budget_ms": 100.0,
        "sql": """
            SELECT j.* FROM journal_entries j
            JOIN transactions_fts fts ON j.id = fts.rowid
            WHERE transactions_fts MATCH 'Starbucks* OR Coffee*'
              AND j.is_voided = 0 AND j.reversal_of_id IS NULL
            ORDER BY j.timestamp DESC
            LIMIT 50
        """,
        "params": (),
    },
    {
        "name": "LedgerAnalyticsDao.observeCategorySpendingBetween",
        "dao": "LedgerAnalyticsDao",
        "budget_ms": 250.0,
        "sql": """
            SELECT a.id AS category_id, a.name AS category_name,
                   COALESCE(SUM(CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END), 0.0) AS total_amount,
                   COUNT(DISTINCT j.id) AS tx_count,
                   COALESCE(e.target_monthly_budget, 0.0) AS budget_target_monthly
            FROM journal_entries j
            INNER JOIN ledger_entries l ON j.id = l.journal_id
            INNER JOIN accounts a ON l.account_id = a.id
            LEFT JOIN envelopes e ON a.default_envelope_id = e.id
            WHERE a.type = 'EXPENSE'
              AND j.is_voided = 0 AND j.reversal_of_id IS NULL
              AND j.timestamp >= ? AND j.timestamp <= ?
            GROUP BY a.id, a.name, e.target_monthly_budget
            HAVING ABS(total_amount) > 0.0001
            ORDER BY total_amount DESC
        """,
        "params": ("START_MS", "END_MS"),
    },
    {
        "name": "LedgerAnalyticsDao.observeMonthlySpendingBetween",
        "dao": "LedgerAnalyticsDao",
        "budget_ms": 250.0,
        "sql": """
            SELECT
                strftime('%Y-%m', j.timestamp / 1000, 'unixepoch', 'localtime') AS monthKey,
                COALESCE(SUM(CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END), 0.0) AS total
            FROM journal_entries j
            INNER JOIN ledger_entries l ON j.id = l.journal_id
            INNER JOIN accounts a ON l.account_id = a.id
            WHERE a.type = 'EXPENSE'
              AND j.is_voided = 0 AND j.reversal_of_id IS NULL
              AND j.timestamp >= ? AND j.timestamp <= ?
            GROUP BY monthKey
            HAVING ABS(total) > 0.0001
            ORDER BY monthKey ASC
        """,
        "params": ("START_MS", "END_MS"),
    },
    {
        "name": "LedgerAnalyticsDao.observeDailyCashFlowBetween",
        "dao": "LedgerAnalyticsDao",
        "budget_ms": 250.0,
        "sql": """
            SELECT
                date(j.timestamp / 1000, 'unixepoch', 'localtime') AS date_key,
                COALESCE(SUM(CASE WHEN a.type = 'INCOME' THEN CASE WHEN l.entry_type = 'CREDIT' THEN l.amount ELSE -l.amount END ELSE 0.0 END), 0.0) AS income_amount,
                COALESCE(SUM(CASE WHEN a.type = 'EXPENSE' THEN CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END ELSE 0.0 END), 0.0) AS expense_amount
            FROM journal_entries j
            INNER JOIN ledger_entries l ON j.id = l.journal_id
            INNER JOIN accounts a ON l.account_id = a.id
            WHERE j.is_voided = 0 AND j.reversal_of_id IS NULL
              AND j.timestamp >= ? AND j.timestamp <= ?
              AND a.type IN ('INCOME', 'EXPENSE')
            GROUP BY date_key
            ORDER BY date_key ASC
        """,
        "params": ("START_MS", "END_MS"),
    },
    {
        "name": "LedgerAnalyticsDao.observeCashDispositionBetween",
        "dao": "LedgerAnalyticsDao",
        "budget_ms": 250.0,
        "sql": """
            SELECT
                COALESCE(SUM(
                    CASE WHEN has_equity = 0 AND funding_credit_j > 0.0
                         THEN invested_j
                         ELSE 0.0 END
                ), 0.0) AS invested_amount,
                COALESCE(SUM(
                    CASE WHEN has_equity = 0 AND debt_debit_j > 0.0 AND funding_credit_j > 0.0
                         THEN MIN(debt_debit_j, funding_credit_j)
                         ELSE 0.0 END
                ), 0.0) AS debt_paid_amount
            FROM (
                SELECT
                    j.id AS journal_id,
                    MAX(CASE WHEN a.type = 'EQUITY' THEN 1 ELSE 0 END) AS has_equity,
                    COALESCE(SUM(CASE
                        WHEN a.type = 'ASSET'
                         AND a.sub_type = 'SECURITY_HOLDING'
                         AND l.entry_type = 'DEBIT'
                         AND j.source_type != 'DEPRECIATION'
                        THEN l.amount ELSE 0.0 END), 0.0) AS invested_j,
                    COALESCE(SUM(CASE
                        WHEN a.type = 'LIABILITY'
                         AND a.sub_type IN ('LOAN', 'CREDIT_CARD')
                         AND l.entry_type = 'DEBIT'
                         AND j.source_type != 'DEPRECIATION'
                        THEN l.amount ELSE 0.0 END), 0.0) AS debt_debit_j,
                    COALESCE(SUM(CASE
                        WHEN a.type = 'ASSET'
                         AND a.sub_type IN ('CASH', 'BANK', 'BROKERAGE')
                         AND l.entry_type = 'CREDIT'
                        THEN l.amount ELSE 0.0 END), 0.0) AS funding_credit_j
                FROM journal_entries j
                INNER JOIN ledger_entries l ON l.journal_id = j.id
                INNER JOIN accounts a ON a.id = l.account_id
                WHERE j.is_voided = 0 AND j.reversal_of_id IS NULL
                  AND j.timestamp >= ? AND j.timestamp <= ?
                GROUP BY j.id
            )
        """,
        "params": ("START_MS", "END_MS"),
    },
    {
        "name": "LedgerAnalyticsDao.observeTopSingleExpenseBetween",
        "dao": "LedgerAnalyticsDao",
        "budget_ms": 150.0,
        "sql": """
            SELECT j.id, j.description, l.amount, j.timestamp
            FROM ledger_entries l
            INNER JOIN accounts a ON l.account_id = a.id
            INNER JOIN journal_entries j ON l.journal_id = j.id
            WHERE a.type = 'EXPENSE' AND l.entry_type = 'DEBIT'
              AND j.is_voided = 0 AND j.reversal_of_id IS NULL
              AND j.timestamp >= ? AND j.timestamp <= ?
            ORDER BY l.amount DESC
            LIMIT 1
        """,
        "params": ("START_MS", "END_MS"),
    },
    {
        "name": "LedgerAnalyticsDao.observePrepaidTaxTotalsBetween",
        "dao": "LedgerAnalyticsDao",
        "budget_ms": 250.0,
        "sql": """
            SELECT
                COALESCE(SUM(CASE WHEN LOWER(a.name) LIKE '%advance tax%' OR LOWER(l.notes) LIKE '%advance tax%' THEN l.amount ELSE 0.0 END), 0.0),
                COALESCE(SUM(CASE WHEN LOWER(a.name) LIKE '%tds%' OR LOWER(l.notes) LIKE '%tds%' THEN l.amount ELSE 0.0 END), 0.0)
            FROM ledger_entries l
            INNER JOIN journal_entries j ON l.journal_id = j.id
            INNER JOIN accounts a ON l.account_id = a.id
            WHERE j.is_voided = 0 AND j.reversal_of_id IS NULL
              AND l.entry_type = 'DEBIT'
              AND (a.type = 'EXPENSE' OR a.sub_type = 'RECEIVABLE')
              AND j.timestamp >= ? AND j.timestamp <= ?
        """,
        "params": ("START_MS", "END_MS"),
    },
    {
        "name": "AccountDao.observeAllAccountBalances",
        "dao": "AccountDao",
        "budget_ms": 250.0,
        "sql": """
            SELECT a.id, a.name, a.type, a.sub_type,
                   COALESCE(SUM(CASE WHEN j.id IS NOT NULL THEN
                       CASE WHEN a.type IN ('ASSET', 'EXPENSE') THEN
                           CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END
                       ELSE
                           CASE WHEN l.entry_type = 'CREDIT' THEN l.amount ELSE -l.amount END
                       END
                   ELSE 0.0 END), 0.0) AS current_balance
            FROM accounts a
            LEFT JOIN ledger_entries l ON a.id = l.account_id
            LEFT JOIN journal_entries j ON l.journal_id = j.id AND j.is_voided = 0 AND j.reversal_of_id IS NULL
            WHERE a.is_active = 1
            GROUP BY a.id
            ORDER BY a.type ASC, a.name ASC
        """,
        "params": (),
    },
    {
        "name": "AssetDao.observeAssetBookValues",
        "dao": "AssetDao",
        "budget_ms": 100.0,
        "sql": """
            WITH dep_totals AS (
                SELECT asset_id, SUM(depreciation_amount) AS accumulated_depreciation
                FROM depreciation_schedules
                WHERE is_executed = 1
                GROUP BY asset_id
            ),
            maintenance_totals AS (
                SELECT je.linked_asset_id AS asset_id, SUM(le.amount) AS lifetime_maintenance_cost
                FROM journal_entries je
                INNER JOIN ledger_entries le ON le.journal_id = je.id
                INNER JOIN accounts acc ON acc.id = le.account_id
                WHERE je.linked_asset_id IS NOT NULL
                  AND je.is_voided = 0 AND je.reversal_of_id IS NULL
                  AND je.source_type != 'DEPRECIATION'
                  AND je.description NOT LIKE 'Acquisition & Capitalization:%'
                  AND acc.type = 'EXPENSE'
                  AND acc.name != 'Frictional & Acquisition Expenses'
                  AND le.entry_type = 'DEBIT'
                GROUP BY je.linked_asset_id
            )
            SELECT a.id, a.asset_name,
                   (a.purchase_cost - COALESCE(dt.accumulated_depreciation, 0.0)) AS net_book_value,
                   COALESCE(mt.lifetime_maintenance_cost, 0.0) AS lifetime_maintenance_cost
            FROM asset_holdings a
            LEFT JOIN dep_totals dt ON a.id = dt.asset_id
            LEFT JOIN maintenance_totals mt ON a.id = mt.asset_id
            WHERE a.status = 'ACTIVE'
            ORDER BY a.purchase_date DESC
        """,
        "params": (),
    },
]


def resolve_params(raw_params, start_ms: int, end_ms: int):
    resolved = []
    for p in raw_params:
        if p == "START_MS":
            resolved.append(start_ms)
        elif p == "END_MS":
            resolved.append(end_ms)
        else:
            resolved.append(p)
    return tuple(resolved)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--count", type=int, default=10_000)
    parser.add_argument("--out", type=str, default="perf-results/query_plans")
    parser.add_argument("--keep-db", action="store_true")
    args = parser.parse_args()

    out_dir = Path(args.out)
    out_dir.mkdir(parents=True, exist_ok=True)
    db_path = out_dir / f"money_manager_stress_{args.count}.db"

    generate_stress_database(str(db_path), args.count)

    conn = sqlite3.connect(str(db_path))
    cur = conn.cursor()
    cur.execute("ANALYZE;")
    active_asset_count = cur.execute("SELECT COUNT(*) FROM asset_holdings WHERE status = 'ACTIVE';").fetchone()[0]
    exec_dep_count = cur.execute("SELECT COUNT(*) FROM depreciation_schedules WHERE is_executed = 1;").fetchone()[0]
    maint_journal_count = cur.execute("SELECT COUNT(*) FROM journal_entries WHERE linked_asset_id IS NOT NULL AND is_voided = 0;").fetchone()[0]
    if active_asset_count == 0 or exec_dep_count == 0 or maint_journal_count == 0:
        raise RuntimeError(
            f"Asset benchmark fixture incomplete: active_assets={active_asset_count}, "
            f"executed_dep={exec_dep_count}, maintenance_journals={maint_journal_count}"
        )
    cur.execute("SELECT MIN(timestamp), MAX(timestamp) FROM journal_entries;")
    min_ts, max_ts = cur.fetchone()
    start_ms = int(min_ts or 0)
    end_ms = int(max_ts or 0)

    results = []
    md_lines = [
        f"# SQLite EXPLAIN QUERY PLAN Audit ({args.count:,} rows)",
        "",
        "| Query | Median (ms) | Budget (ms) | Rows | Plan Flags | Status |",
        "| :--- | ---: | ---: | ---: | :--- | :--- |",
    ]

    for item in QUERIES:
        params = resolve_params(item["params"], start_ms, end_ms)
        plan_rows = cur.execute(f"EXPLAIN QUERY PLAN {item['sql']}", params).fetchall()
        plan_details = [r[3] for r in plan_rows]

        # Warm up once
        cur.execute(item["sql"], params).fetchall()

        timings = []
        row_count = 0
        for _ in range(5):
            t0 = time.perf_counter()
            rows = cur.execute(item["sql"], params).fetchall()
            timings.append((time.perf_counter() - t0) * 1000.0)
            row_count = len(rows)

        timings.sort()
        median_ms = round(timings[len(timings) // 2], 2)

        flags = []
        for detail in plan_details:
            if re.search(r"\bSCAN (?:journal_entries|je|j)\b", detail):
                flags.append("FULL_SCAN_JOURNAL")
            if re.search(r"\bSCAN (?:ledger_entries|le|l)\b", detail):
                flags.append("FULL_SCAN_LEDGER")
            if "USE TEMP B-TREE" in detail:
                flags.append("TEMP_BTREE")
        flags = sorted(set(flags))

        if median_ms > item["budget_ms"]:
            status = "HOTSPOT"
        elif flags:
            status = "WARN"
        else:
            status = "OK"

        results.append(
            {
                "name": item["name"],
                "dao": item["dao"],
                "median_ms": median_ms,
                "budget_ms": item["budget_ms"],
                "rows": row_count,
                "flags": flags,
                "status": status,
                "plan": plan_details,
            }
        )
        flag_text = ", ".join(flags) if flags else "index-backed"
        md_lines.append(
            f"| `{item['name']}` | {median_ms:.2f} | {item['budget_ms']:.0f} | {row_count} | {flag_text} | **{status}** |"
        )

    conn.close()
    if not args.keep_db and db_path.exists():
        for suffix in ("", "-wal", "-shm"):
            p = Path(str(db_path) + suffix)
            if p.exists():
                p.unlink()

    (out_dir / "query_plan_audit.json").write_text(json.dumps(results, indent=2), encoding="utf-8")
    (out_dir / "query_plan_audit.md").write_text("\n".join(md_lines) + "\n", encoding="utf-8")
    print("\n".join(md_lines))


if __name__ == "__main__":
    main()
