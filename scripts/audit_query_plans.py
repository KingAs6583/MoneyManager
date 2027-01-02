#!/usr/bin/env python3
"""
SQLite EXPLAIN QUERY PLAN & Latency Audit for Money Manager.

Generates a temporary 10k-row Room-compatible SQLite database via
`scripts/generate_stress_db.py` (schema loaded directly from Room's 1.json),
seeds ~100 synthetic STATEMENT_IMPORT Uncategorized rows in the temp DB only,
and profiles core & newly added DAO queries from LedgerDao, LedgerAnalyticsDao,
AccountDao, AssetDao, InvestmentDao, InvestmentTradeDao, ImportBatchDao, and
StagedImportDao for full table scans, materialization, temp B-trees, and warm
execution latency.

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
        "name": "LedgerDao.observeLedgerCountForAccountInRange",
        "dao": "LedgerDao",
        "budget_ms": 50.0,
        "sql": """
            SELECT COUNT(DISTINCT l.journal_id) FROM ledger_entries l
            CROSS JOIN journal_entries j ON j.id = l.journal_id
            WHERE l.account_id = ?
              AND j.timestamp >= ? AND j.timestamp <= ?
              AND j.is_voided = 0 AND j.reversal_of_id IS NULL
        """,
        "params": ("ACCT_ID", "START_MS", "END_MS"),
    },
    {
        "name": "LedgerDao.observeBankUncategorizedCount",
        "dao": "LedgerDao",
        "budget_ms": 50.0,
        "sql": """
            SELECT COUNT(DISTINCT j.id)
            FROM accounts asu
            CROSS JOIN ledger_entries ls ON ls.account_id = asu.id
            CROSS JOIN journal_entries j ON j.id = ls.journal_id
            INNER JOIN ledger_entries lb ON lb.journal_id = j.id
            INNER JOIN accounts ab ON ab.id = lb.account_id
            WHERE (
                  (asu.type = 'EXPENSE' AND LOWER(asu.name) = 'uncategorized')
                  OR (asu.type = 'INCOME' AND LOWER(asu.name) = 'uncategorized income')
              )
              AND j.is_voided = 0
              AND j.reversal_of_id IS NULL
              AND j.source_type = 'STATEMENT_IMPORT'
              AND ab.sub_type IN ('BANK', 'CASH', 'CREDIT_CARD')
        """,
        "params": (),
    },
    {
        "name": "LedgerDao.observeBankUncategorizedRows",
        "dao": "LedgerDao",
        "budget_ms": 100.0,
        "sql": """
            WITH suspense_legs AS (
                SELECT
                    ls_in.journal_id AS journalId,
                    asu_in.type AS suspenseType,
                    MIN(ls_in.id) AS firstLegId,
                    SUM(ls_in.amount) AS totalAmount
                FROM accounts asu_in
                CROSS JOIN ledger_entries ls_in ON ls_in.account_id = asu_in.id
                INNER JOIN journal_entries j_in ON j_in.id = ls_in.journal_id
                WHERE (
                    (asu_in.type = 'EXPENSE' AND LOWER(asu_in.name) = 'uncategorized')
                    OR (asu_in.type = 'INCOME' AND LOWER(asu_in.name) = 'uncategorized income')
                )
                  AND j_in.is_voided = 0
                  AND j_in.reversal_of_id IS NULL
                  AND j_in.source_type = 'STATEMENT_IMPORT'
                GROUP BY ls_in.journal_id, asu_in.type
            )
            SELECT
                j.id AS journalId,
                j.timestamp AS timestamp,
                j.description AS description,
                j.bank_narration AS bankNarration,
                ab.id AS bankAccountId,
                ab.name AS bankAccountName,
                lb.entry_type AS bankEntryType,
                s.totalAmount AS amount,
                asu.id AS suspenseAccountId,
                CASE WHEN asu.type = 'EXPENSE' THEN 1 ELSE 0 END AS isExpenseSuspense
            FROM suspense_legs s
            INNER JOIN journal_entries j ON j.id = s.journalId
            INNER JOIN ledger_entries ls ON ls.id = s.firstLegId
            INNER JOIN accounts asu ON asu.id = ls.account_id
            INNER JOIN (
                SELECT
                    s_ref.journalId AS journalId,
                    s_ref.suspenseType AS suspenseType,
                    COALESCE(
                        MIN(CASE WHEN lb_in.entry_type != ls_ref.entry_type THEN lb_in.id END),
                        MIN(lb_in.id)
                    ) AS firstBankLegId
                FROM suspense_legs s_ref
                INNER JOIN ledger_entries ls_ref ON ls_ref.id = s_ref.firstLegId
                CROSS JOIN ledger_entries lb_in ON lb_in.journal_id = s_ref.journalId
                INNER JOIN accounts ab_in ON ab_in.id = lb_in.account_id
                WHERE ab_in.sub_type IN ('BANK', 'CASH', 'CREDIT_CARD')
                GROUP BY s_ref.journalId, s_ref.suspenseType
            ) b ON b.journalId = j.id AND b.suspenseType = s.suspenseType
            INNER JOIN ledger_entries lb ON lb.id = b.firstBankLegId
            INNER JOIN accounts ab ON ab.id = lb.account_id
            ORDER BY j.timestamp DESC, j.id DESC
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
            LEFT JOIN envelopes e ON a.default_envelope_id = e.id AND e.is_archived = 0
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
        "name": "LedgerAnalyticsDao.observeAccountCategorySlicesInRange(busy)",
        "dao": "LedgerAnalyticsDao",
        "budget_ms": 150.0,
        "sql": """
            SELECT
                a.id AS category_id,
                a.name AS category_name,
                a.type AS account_type,
                a.sub_type AS account_sub_type,
                CASE
                    WHEN a.type IN ('EXPENSE', 'INCOME') THEN 'NET'
                    WHEN l.entry_type = 'DEBIT' THEN 'OUT'
                    ELSE 'IN'
                END AS direction_key,
                COALESCE(SUM(
                    CASE
                        WHEN a.type = 'EXPENSE' THEN
                            CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END
                        WHEN a.type = 'INCOME' THEN
                            CASE WHEN l.entry_type = 'CREDIT' THEN l.amount ELSE -l.amount END
                        ELSE l.amount
                    END
                ), 0.0) AS total_amount
            FROM (
                SELECT
                    le2.journal_id AS journal_id,
                    MAX(CASE WHEN le2.entry_type = 'DEBIT' THEN 1 ELSE 0 END) AS has_debit,
                    MAX(CASE WHEN le2.entry_type = 'CREDIT' THEN 1 ELSE 0 END) AS has_credit
                FROM ledger_entries le2
                WHERE le2.account_id = ?
                GROUP BY le2.journal_id
            ) acct_j
            CROSS JOIN journal_entries j ON j.id = acct_j.journal_id
            CROSS JOIN ledger_entries l ON l.journal_id = j.id
            INNER JOIN accounts a ON a.id = l.account_id
            WHERE j.is_voided = 0 AND j.reversal_of_id IS NULL
              AND j.timestamp >= ? AND j.timestamp <= ?
              AND l.account_id != ?
              AND (
                  a.type IN ('EXPENSE', 'INCOME')
                  OR (l.entry_type = 'DEBIT' AND acct_j.has_credit = 1)
                  OR (l.entry_type = 'CREDIT' AND acct_j.has_debit = 1)
              )
            GROUP BY a.id, a.name, a.type, a.sub_type, direction_key
            HAVING ABS(total_amount) > 0.0001
            ORDER BY ABS(total_amount) DESC
        """,
        "params": ("BUSY_ACCT_ID", "START_MS", "END_MS", "BUSY_ACCT_ID"),
    },
    {
        "name": "LedgerAnalyticsDao.observeAccountCategorySlicesInRange(small)",
        "dao": "LedgerAnalyticsDao",
        "budget_ms": 150.0,
        "sql": """
            SELECT
                a.id AS category_id,
                a.name AS category_name,
                a.type AS account_type,
                a.sub_type AS account_sub_type,
                CASE
                    WHEN a.type IN ('EXPENSE', 'INCOME') THEN 'NET'
                    WHEN l.entry_type = 'DEBIT' THEN 'OUT'
                    ELSE 'IN'
                END AS direction_key,
                COALESCE(SUM(
                    CASE
                        WHEN a.type = 'EXPENSE' THEN
                            CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END
                        WHEN a.type = 'INCOME' THEN
                            CASE WHEN l.entry_type = 'CREDIT' THEN l.amount ELSE -l.amount END
                        ELSE l.amount
                    END
                ), 0.0) AS total_amount
            FROM (
                SELECT
                    le2.journal_id AS journal_id,
                    MAX(CASE WHEN le2.entry_type = 'DEBIT' THEN 1 ELSE 0 END) AS has_debit,
                    MAX(CASE WHEN le2.entry_type = 'CREDIT' THEN 1 ELSE 0 END) AS has_credit
                FROM ledger_entries le2
                WHERE le2.account_id = ?
                GROUP BY le2.journal_id
            ) acct_j
            CROSS JOIN journal_entries j ON j.id = acct_j.journal_id
            CROSS JOIN ledger_entries l ON l.journal_id = j.id
            INNER JOIN accounts a ON a.id = l.account_id
            WHERE j.is_voided = 0 AND j.reversal_of_id IS NULL
              AND j.timestamp >= ? AND j.timestamp <= ?
              AND l.account_id != ?
              AND (
                  a.type IN ('EXPENSE', 'INCOME')
                  OR (l.entry_type = 'DEBIT' AND acct_j.has_credit = 1)
                  OR (l.entry_type = 'CREDIT' AND acct_j.has_debit = 1)
              )
            GROUP BY a.id, a.name, a.type, a.sub_type, direction_key
            HAVING ABS(total_amount) > 0.0001
            ORDER BY ABS(total_amount) DESC
        """,
        "params": ("SMALL_ACCT_ID", "START_MS", "END_MS", "SMALL_ACCT_ID"),
    },
    {
        "name": "LedgerAnalyticsDao.observeAccountMonthlyFlowInRange(busy)",
        "dao": "LedgerAnalyticsDao",
        "budget_ms": 100.0,
        "sql": """
            SELECT
                strftime('%Y-%m', j.timestamp / 1000, 'unixepoch', 'localtime') AS month_key,
                COALESCE(SUM(CASE WHEN l.entry_type = 'DEBIT'  THEN l.amount ELSE 0.0 END), 0.0) AS self_debit,
                COALESCE(SUM(CASE WHEN l.entry_type = 'CREDIT' THEN l.amount ELSE 0.0 END), 0.0) AS self_credit
            FROM ledger_entries l
            CROSS JOIN journal_entries j ON l.journal_id = j.id
            WHERE l.account_id = ?
              AND j.is_voided = 0 AND j.reversal_of_id IS NULL
              AND j.timestamp >= ? AND j.timestamp <= ?
            GROUP BY month_key
            ORDER BY month_key ASC
        """,
        "params": ("BUSY_ACCT_ID", "START_MS", "END_MS"),
    },
    {
        "name": "LedgerAnalyticsDao.observeAccountMonthlyFlowInRange(small)",
        "dao": "LedgerAnalyticsDao",
        "budget_ms": 100.0,
        "sql": """
            SELECT
                strftime('%Y-%m', j.timestamp / 1000, 'unixepoch', 'localtime') AS month_key,
                COALESCE(SUM(CASE WHEN l.entry_type = 'DEBIT'  THEN l.amount ELSE 0.0 END), 0.0) AS self_debit,
                COALESCE(SUM(CASE WHEN l.entry_type = 'CREDIT' THEN l.amount ELSE 0.0 END), 0.0) AS self_credit
            FROM ledger_entries l
            CROSS JOIN journal_entries j ON l.journal_id = j.id
            WHERE l.account_id = ?
              AND j.is_voided = 0 AND j.reversal_of_id IS NULL
              AND j.timestamp >= ? AND j.timestamp <= ?
            GROUP BY month_key
            ORDER BY month_key ASC
        """,
        "params": ("SMALL_ACCT_ID", "START_MS", "END_MS"),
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
    {
        "name": "InvestmentDao.observeAggregatedHoldingCountByAccount",
        "dao": "InvestmentDao",
        "budget_ms": 50.0,
        "sql": """
            SELECT COUNT(*) FROM (
                SELECT 1
                FROM investment_positions ip
                INNER JOIN accounts a ON ip.account_id = a.id
                WHERE a.is_active = 1 AND ip.account_id = ?
                  AND ip.asset_type IN ('EQUITY', 'FIXED_DEPOSIT', 'BOND', 'ETF')
                  AND ip.intent_tag = 'LONG_TERM'
                GROUP BY UPPER(TRIM(ip.symbol)), UPPER(TRIM(ip.asset_type))
            )
        """,
        "params": ("ACCT_ID",),
    },
    {
        "name": "InvestmentTradeDao.observeTradesByAccountBetween",
        "dao": "InvestmentTradeDao",
        "budget_ms": 50.0,
        "sql": """
            SELECT t.*
            FROM investment_trades t
            INNER JOIN accounts a ON a.id = t.account_id
            WHERE a.is_active = 1 AND t.account_id = ?
              AND ((t.exit_timestamp IS NOT NULL AND t.exit_timestamp >= ? AND t.exit_timestamp <= ?)
                OR (t.exit_timestamp IS NULL AND t.trade_timestamp >= ? AND t.trade_timestamp <= ?))
            ORDER BY COALESCE(t.exit_timestamp, t.trade_timestamp) DESC
        """,
        "params": ("ACCT_ID", "START_MS", "END_MS", "START_MS", "END_MS"),
    },
    {
        "name": "InvestmentTradeDao.observeTradeCountByAccount",
        "dao": "InvestmentTradeDao",
        "budget_ms": 50.0,
        "sql": """
            SELECT COUNT(*)
            FROM investment_trades t
            INNER JOIN accounts a ON a.id = t.account_id
            WHERE a.is_active = 1 AND t.account_id = ?
        """,
        "params": ("ACCT_ID",),
    },
    {
        "name": "InvestmentTradeDao.observeTradeCountByAccountBetween",
        "dao": "InvestmentTradeDao",
        "budget_ms": 50.0,
        "sql": """
            SELECT COUNT(*)
            FROM investment_trades t
            INNER JOIN accounts a ON a.id = t.account_id
            WHERE a.is_active = 1 AND t.account_id = ?
              AND ((t.exit_timestamp IS NOT NULL AND t.exit_timestamp >= ? AND t.exit_timestamp <= ?)
                OR (t.exit_timestamp IS NULL AND t.trade_timestamp >= ? AND t.trade_timestamp <= ?))
        """,
        "params": ("ACCT_ID", "START_MS", "END_MS", "START_MS", "END_MS"),
    },
    {
        "name": "ImportBatchDao.findLatestBatchByFileSourceAndAccount",
        "dao": "ImportBatchDao",
        "budget_ms": 50.0,
        "note": "expected index scan on small table",
        "sql": """
            SELECT b.*
            FROM import_batches b
            WHERE b.file_name = 'audit_stmt.csv' AND b.source_name = 'AUDIT_BANK'
              AND EXISTS (
                  SELECT 1 FROM staged_transactions s
                  WHERE s.batch_id = b.id AND s.target_account_id = ?
              )
            ORDER BY b.imported_at DESC
            LIMIT 1
        """,
        "params": ("ACCT_ID",),
    },
    {
        "name": "ImportBatchDao.countLinkedJournals",
        "dao": "ImportBatchDao",
        "budget_ms": 50.0,
        "sql": """
            SELECT COUNT(*) FROM journal_entries WHERE import_batch_id = 1
        """,
        "params": (),
    },
    {
        "name": "StagedImportDao.findMerchantRuleById",
        "dao": "StagedImportDao",
        "budget_ms": 10.0,
        "sql": """
            SELECT * FROM merchant_rules WHERE id = 1 LIMIT 1
        """,
        "params": (),
    },
]


def seed_uncategorized_fixture(conn: sqlite3.Connection, count: int = 100) -> None:
    """Seed synthetic STATEMENT_IMPORT Uncategorized rows in the temp audit DB only."""
    cur = conn.cursor()
    existing = cur.execute(
        "SELECT COUNT(*) FROM journal_entries WHERE source_type = 'STATEMENT_IMPORT'"
    ).fetchone()[0]
    if existing > 0:
        return
    now_ms = int(time.time() * 1000)

    def ensure_acct(name: str, atype: str, subtype: str) -> int:
        row = cur.execute(
            "SELECT id FROM accounts WHERE type = ? AND LOWER(name) = LOWER(?)",
            (atype, name),
        ).fetchone()
        if row:
            return int(row[0])
        cur.execute(
            """INSERT INTO accounts
               (name, type, sub_type, currency, is_active, notes, include_in_net_worth, display_percentage, created_at, updated_at)
               VALUES (?, ?, ?, 'INR', 1, '', 1, 100.0, ?, ?)""",
            (name, atype, subtype, now_ms, now_ms),
        )
        return int(cur.lastrowid)

    uncat_exp_id = ensure_acct("Uncategorized", "EXPENSE", "EXPENSE_CATEGORY")
    uncat_inc_id = ensure_acct("Uncategorized Income", "INCOME", "INCOME_CATEGORY")
    bank_id = cur.execute(
        "SELECT id FROM accounts WHERE sub_type = 'BANK' AND is_active = 1 ORDER BY id LIMIT 1"
    ).fetchone()[0]
    max_ts = cur.execute("SELECT MAX(timestamp) FROM journal_entries").fetchone()[0] or now_ms

    for i in range(count):
        ts = int(max_ts) - (i * 3_600_000)
        amt = 100.0 + (i % 25) * 20.0
        is_exp = i % 4 != 0
        cur.execute(
            """INSERT INTO journal_entries
               (timestamp, description, reference_no, source_type, bank_narration, is_voided, created_at, updated_at)
               VALUES (?, ?, ?, 'STATEMENT_IMPORT', ?, 0, ?, ?)""",
            (ts, f"Audit Suspense {i}", f"AUD{i:04d}", f"UPI/AUD/{i}", now_ms, now_ms),
        )
        jid = cur.lastrowid
        if is_exp:
            cur.execute(
                "INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type, notes) VALUES (?, ?, ?, 'DEBIT', '')",
                (jid, uncat_exp_id, amt),
            )
            cur.execute(
                "INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type, notes) VALUES (?, ?, ?, 'CREDIT', '')",
                (jid, bank_id, amt),
            )
        else:
            cur.execute(
                "INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type, notes) VALUES (?, ?, ?, 'DEBIT', '')",
                (jid, bank_id, amt),
            )
            cur.execute(
                "INSERT INTO ledger_entries (journal_id, account_id, amount, entry_type, notes) VALUES (?, ?, ?, 'CREDIT', '')",
                (jid, uncat_inc_id, amt),
            )
    conn.commit()


def seed_query_plan_fixtures(
    conn: sqlite3.Connection, acct_id: int, start_ms: int, end_ms: int
) -> None:
    """Seed non-empty fixtures for import_batches, staged_transactions, merchant_rules, and investment_trades."""
    cur = conn.cursor()
    now_ms = int(time.time() * 1000)

    if cur.execute("SELECT COUNT(*) FROM import_batches").fetchone()[0] == 0:
        cur.execute(
            """INSERT INTO import_batches
               (file_name, source_name, imported_at, row_count, status, raw_config_json)
               VALUES ('audit_stmt.csv', 'AUDIT_BANK', ?, 5, 'SUCCESS', '')""",
            (now_ms,),
        )
        batch_id = int(cur.lastrowid)
        for i in range(5):
            ts = max(start_ms, end_ms - i * 86_400_000)
            cur.execute(
                """INSERT INTO staged_transactions
                   (batch_id, target_account_id, timestamp, description, debit_amount, credit_amount,
                    fingerprint, duplicate_status, suggested_category_name, triage_bucket,
                    split_loan_principal, include_raw_in_notes, is_selected_for_move, status, created_at, updated_at)
                   VALUES (?, ?, ?, ?, ?, 0.0, ?, 'NONE', '', 'SANDBOX_GENERAL', 0, 1, 1, 'PENDING', ?, ?)""",
                (batch_id, acct_id, ts, f"Audit Staged {i}", 250.0 + i * 50.0, f"fp_audit_{i}", now_ms, now_ms),
            )

    if cur.execute("SELECT COUNT(*) FROM merchant_rules WHERE id = 1").fetchone()[0] == 0:
        cat_row = cur.execute(
            "SELECT id FROM accounts WHERE type = 'EXPENSE' AND is_active = 1 ORDER BY id LIMIT 1"
        ).fetchone()
        if cat_row:
            cur.execute(
                """INSERT INTO merchant_rules
                   (id, normalized_pattern, category_id, is_expense, hit_count, updated_at)
                   VALUES (1, 'audit coffee', ?, 1, 3, ?)""",
                (int(cat_row[0]), now_ms),
            )

    trade_count = cur.execute(
        "SELECT COUNT(*) FROM investment_trades WHERE account_id = ?", (acct_id,)
    ).fetchone()[0]
    if trade_count == 0:
        for i in range(5):
            ts = max(start_ms, end_ms - i * 86_400_000)
            cur.execute(
                """INSERT INTO investment_trades
                   (account_id, symbol, company_name, asset_type, intent_tag, trade_type,
                    trade_timestamp, exit_timestamp, quantity, entry_price, exit_price,
                    trade_status, notes)
                   VALUES (?, ?, ?, 'EQUITY', 'TRADING', 'BUY', ?, ?, 10.0, 100.0, 110.0, 'CLOSED', '')""",
                (acct_id, f"AUD{i}", f"Audit Corp {i}", ts - 3_600_000, ts),
            )

    conn.commit()


def resolve_params(
    raw_params,
    start_ms: int,
    end_ms: int,
    acct_id: int,
    busy_acct_id: int,
    small_acct_id: int,
):
    resolved = []
    for p in raw_params:
        if p == "START_MS":
            resolved.append(start_ms)
        elif p == "END_MS":
            resolved.append(end_ms)
        elif p == "ACCT_ID":
            resolved.append(acct_id)
        elif p == "BUSY_ACCT_ID":
            resolved.append(busy_acct_id)
        elif p == "SMALL_ACCT_ID":
            resolved.append(small_acct_id)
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
    seed_uncategorized_fixture(conn, count=100)
    cur = conn.cursor()
    cur.execute("SELECT MIN(timestamp), MAX(timestamp) FROM journal_entries;")
    min_ts, max_ts = cur.fetchone()
    start_ms = int(min_ts or 0)
    end_ms = int(max_ts or 0)
    acct_id = int(
        cur.execute(
            "SELECT id FROM accounts WHERE sub_type IN ('BANK', 'CASH') AND is_active = 1 ORDER BY id LIMIT 1"
        ).fetchone()[0]
    )
    seed_query_plan_fixtures(conn, acct_id, start_ms, end_ms)
    cur.execute("ANALYZE;")
    active_asset_count = cur.execute(
        "SELECT COUNT(*) FROM asset_holdings WHERE status = 'ACTIVE';"
    ).fetchone()[0]
    exec_dep_count = cur.execute(
        "SELECT COUNT(*) FROM depreciation_schedules WHERE is_executed = 1;"
    ).fetchone()[0]
    maint_journal_count = cur.execute(
        "SELECT COUNT(*) FROM journal_entries WHERE linked_asset_id IS NOT NULL AND is_voided = 0;"
    ).fetchone()[0]
    if active_asset_count == 0 or exec_dep_count == 0 or maint_journal_count == 0:
        raise RuntimeError(
            f"Asset benchmark fixture incomplete: active_assets={active_asset_count}, "
            f"executed_dep={exec_dep_count}, maintenance_journals={maint_journal_count}"
        )
    busy_row = cur.execute(
        """SELECT l.account_id
           FROM ledger_entries l
           INNER JOIN accounts a ON a.id = l.account_id
           WHERE a.sub_type IN ('BANK', 'CASH', 'CREDIT_CARD') AND a.is_active = 1
           GROUP BY l.account_id
           ORDER BY COUNT(*) DESC
           LIMIT 1"""
    ).fetchone()
    busy_acct_id = int(busy_row[0]) if busy_row else acct_id
    small_row = cur.execute(
        """SELECT l.account_id
           FROM ledger_entries l
           INNER JOIN accounts a ON a.id = l.account_id
           WHERE a.sub_type IN ('BANK', 'CASH', 'CREDIT_CARD') AND a.is_active = 1
           GROUP BY l.account_id
           HAVING COUNT(*) BETWEEN 100 AND 800
           ORDER BY COUNT(*) ASC
           LIMIT 1"""
    ).fetchone()
    small_acct_id = int(small_row[0]) if small_row else acct_id

    results = []
    md_lines = [
        f"# SQLite EXPLAIN QUERY PLAN Audit ({args.count:,} rows)",
        "",
        "| Query | Median (ms) | Budget (ms) | Rows | Plan Flags | Status |",
        "| :--- | ---: | ---: | ---: | :--- | :--- |",
    ]

    for item in QUERIES:
        params = resolve_params(
            item["params"], start_ms, end_ms, acct_id, busy_acct_id, small_acct_id
        )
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
            if re.search(r"\bSCAN (?:ledger_entries|le|l|ls|lb|ls_in|lb_in)\b", detail):
                flags.append("FULL_SCAN_LEDGER")
            if re.search(r"\bSCAN (?:investment_trades|t)\b", detail):
                flags.append("FULL_SCAN_TRADES")
            if re.search(r"\bSCAN (?:import_batches|staged_transactions)\b", detail) or (
                item["dao"] == "ImportBatchDao" and re.search(r"\bSCAN (?:b|s)\b", detail)
            ):
                flags.append("FULL_SCAN_IMPORT")
            if "USE TEMP B-TREE" in detail:
                flags.append("TEMP_BTREE")
            if "MATERIALIZE" in detail:
                flags.append("MATERIALIZE")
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
        if item.get("note"):
            flag_text = f"{flag_text} ({item['note']})"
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
