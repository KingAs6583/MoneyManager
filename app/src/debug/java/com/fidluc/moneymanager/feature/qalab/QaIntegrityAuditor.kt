package com.fidluc.moneymanager.feature.qalab

import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

@Immutable
data class QaAuditResult(
    val title: String,
    val passed: Boolean,
    val summary: String,
    val durationMs: Long = 0L
)

internal object QaIntegrityAuditor {

    private inline fun timed(block: () -> QaAuditResult): QaAuditResult {
        val start = System.nanoTime()
        val res = block()
        val ms = (System.nanoTime() - start) / 1_000_000L
        return res.copy(durationMs = ms)
    }

    suspend fun runLedgerParityAudit(database: MoneyManagerDatabase): QaAuditResult =
        withContext(Dispatchers.IO) {
            timed {
                val db = database.openHelper.readableDatabase
                val imbalanced = mutableListOf<Long>()
                db.query(
                    """
                    SELECT j.id,
                           COALESCE(SUM(CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE 0.0 END), 0.0) AS debits,
                           COALESCE(SUM(CASE WHEN l.entry_type = 'CREDIT' THEN l.amount ELSE 0.0 END), 0.0) AS credits
                    FROM journal_entries j
                    LEFT JOIN ledger_entries l ON j.id = l.journal_id
                    WHERE j.is_voided = 0
                    GROUP BY j.id
                    HAVING ABS(debits - credits) > 0.0001
                    """.trimIndent()
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        imbalanced.add(cursor.getLong(0))
                    }
                }

                var orphanLegs = 0
                db.query(
                    """
                    SELECT COUNT(*) FROM ledger_entries l
                    LEFT JOIN journal_entries j ON l.journal_id = j.id
                    WHERE j.id IS NULL
                    """.trimIndent()
                ).use { cursor ->
                    if (cursor.moveToFirst()) orphanLegs = cursor.getInt(0)
                }

                if (imbalanced.isEmpty() && orphanLegs == 0) {
                    QaAuditResult(
                        title = "Double-Entry Parity Audit",
                        passed = true,
                        summary = "PASS: All active journal entries are balanced within 0.0001 precision (0 orphan legs)."
                    )
                } else {
                    QaAuditResult(
                        title = "Double-Entry Parity Audit",
                        passed = false,
                        summary = "FAIL: ${imbalanced.size} imbalanced journals (${imbalanced.take(5)}), $orphanLegs orphan legs."
                    )
                }
            }
        }

    suspend fun runEnvelopePoolAudit(database: MoneyManagerDatabase): QaAuditResult =
        withContext(Dispatchers.IO) {
            timed {
                val db = database.openHelper.readableDatabase
                var liquidCash = 0.0
                db.query(
                    """
                    SELECT COALESCE(SUM(
                        CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END
                    ), 0.0)
                    FROM accounts a
                    INNER JOIN ledger_entries l ON a.id = l.account_id
                    INNER JOIN journal_entries j ON l.journal_id = j.id
                    WHERE a.type = 'ASSET'
                      AND a.sub_type IN ('BANK', 'CASH')
                      AND a.is_active = 1
                      AND a.include_in_net_worth = 1
                      AND j.is_voided = 0
                      AND j.reversal_of_id IS NULL
                    """.trimIndent()
                ).use { cursor ->
                    if (cursor.moveToFirst()) liquidCash = cursor.getDouble(0)
                }

                var allocatedEnvelopes = 0.0
                db.query(
                    """
                    SELECT COALESCE(SUM(et.amount), 0.0)
                    FROM envelope_transactions et
                    INNER JOIN envelopes e ON et.envelope_id = e.id
                    LEFT JOIN journal_entries j ON et.journal_entry_id = j.id
                    WHERE e.is_archived = 0
                      AND (j.id IS NULL OR (j.is_voided = 0 AND j.reversal_of_id IS NULL))
                    """.trimIndent()
                ).use { cursor ->
                    if (cursor.moveToFirst()) allocatedEnvelopes = cursor.getDouble(0)
                }

                val diff = liquidCash - allocatedEnvelopes
                val passed = diff >= -0.01
                QaAuditResult(
                    title = "Liquid vs Envelope Pool Audit",
                    passed = passed,
                    summary = if (passed) {
                        String.format(
                            Locale.US,
                            "PASS: Liquid=%.2f, Allocated=%.2f, Free=%.2f",
                            liquidCash,
                            allocatedEnvelopes,
                            diff
                        )
                    } else {
                        String.format(
                            Locale.US,
                            "DEFICIT: Allocated (%.2f) exceeds Liquid Cash (%.2f) by %.2f",
                            allocatedEnvelopes,
                            liquidCash,
                            -diff
                        )
                    }
                )
            }
        }

    internal val UPDATED_AT_TABLES = listOf(
        "accounts",
        "asset_holdings",
        "debt_loans",
        "envelope_rules",
        "envelopes",
        "investment_positions",
        "journal_entries",
        "merchant_rules",
        "recurring_transactions",
        "staged_transactions",
        "tax_templates",
        "transaction_bookmarks"
    )

    suspend fun runUpdatedAtAudit(
        database: MoneyManagerDatabase,
        tables: List<String> = UPDATED_AT_TABLES
    ): QaAuditResult =
        withContext(Dispatchers.IO) {
            timed {
                val db = database.openHelper.readableDatabase
                val failingTables = mutableListOf<String>()
                var totalBadRows = 0
                var errorCount = 0
                for (table in tables) {
                    try {
                        db.query("SELECT COUNT(*) FROM $table WHERE updated_at IS NULL OR updated_at <= 0")
                            .use { c ->
                                if (c.moveToFirst()) {
                                    val count = c.getInt(0)
                                    if (count > 0) {
                                        totalBadRows += count
                                        failingTables += "$table($count)"
                                    }
                                }
                            }
                    } catch (e: Exception) {
                        errorCount++
                        failingTables += "$table(ERROR: ${e.message ?: e::class.java.simpleName})"
                    }
                }
                if (totalBadRows == 0 && errorCount == 0) {
                    QaAuditResult(
                        title = "updated_at Timestamp Audit",
                        passed = true,
                        summary = "PASS: All ${tables.size} audited tables have valid non-zero updated_at timestamps."
                    )
                } else {
                    QaAuditResult(
                        title = "updated_at Timestamp Audit",
                        passed = false,
                        summary = "FAIL: $totalBadRows bad row(s), $errorCount table error(s): ${
                            failingTables.joinToString(", ")
                        }"
                    )
                }
            }
        }

    suspend fun runSandboxAndCategoryAudit(database: MoneyManagerDatabase): QaAuditResult =
        withContext(Dispatchers.IO) {
            timed {
                val db = database.openHelper.readableDatabase
                var orphanStagedBatches = 0
                db.query(
                    """
                    SELECT COUNT(*) FROM staged_transactions s
                    LEFT JOIN import_batches b ON s.batch_id = b.id
                    WHERE b.id IS NULL
                    """.trimIndent()
                ).use { if (it.moveToFirst()) orphanStagedBatches = it.getInt(0) }

                var orphanStagedAccounts = 0
                db.query(
                    """
                    SELECT COUNT(*) FROM staged_transactions s
                    LEFT JOIN accounts a ON s.target_account_id = a.id
                    WHERE a.id IS NULL
                    """.trimIndent()
                ).use { if (it.moveToFirst()) orphanStagedAccounts = it.getInt(0) }

                var brokenParents = 0
                db.query(
                    """
                    SELECT COUNT(*) FROM accounts c
                    LEFT JOIN accounts p ON c.parent_id = p.id
                    WHERE c.parent_id IS NOT NULL AND (c.parent_id = c.id OR p.id IS NULL)
                    """.trimIndent()
                ).use { if (it.moveToFirst()) brokenParents = it.getInt(0) }

                var parentsWithDirectTx = 0
                db.query(
                    """
                    SELECT COUNT(DISTINCT p.id)
                    FROM accounts p
                    WHERE p.parent_id IS NULL
                      AND EXISTS (SELECT 1 FROM accounts c WHERE c.parent_id = p.id AND c.is_active = 1)
                      AND EXISTS (
                          SELECT 1 FROM ledger_entries l
                          JOIN journal_entries j ON l.journal_id = j.id
                          WHERE l.account_id = p.id AND j.is_voided = 0 AND j.reversal_of_id IS NULL
                      )
                    """.trimIndent()
                ).use { if (it.moveToFirst()) parentsWithDirectTx = it.getInt(0) }

                val passed =
                    orphanStagedBatches == 0 && orphanStagedAccounts == 0 && brokenParents == 0
                QaAuditResult(
                    title = "Sandbox & Category Hierarchy Audit",
                    passed = passed,
                    summary = if (passed) {
                        "PASS: 0 orphan staged rows, 0 broken category parents ($parentsWithDirectTx parent categories also hold direct txns)."
                    } else {
                        "FAIL: $orphanStagedBatches orphan-batch staged, $orphanStagedAccounts missing-account staged, $brokenParents broken category parents."
                    }
                )
            }
        }

    suspend fun runPragmaHealthAudit(database: MoneyManagerDatabase): QaAuditResult =
        withContext(Dispatchers.IO) {
            timed {
                val db = database.openHelper.readableDatabase
                val integrityMessages = mutableListOf<String>()
                db.query("PRAGMA integrity_check").use { c ->
                    while (c.moveToNext()) integrityMessages.add(c.getString(0))
                }
                val integrityOk =
                    integrityMessages.size == 1 && integrityMessages[0].equals(
                        "ok",
                        ignoreCase = true
                    )

                var fkViolations = 0
                db.query("PRAGMA foreign_key_check").use { c ->
                    while (c.moveToNext()) fkViolations++
                }

                val passed = integrityOk && fkViolations == 0
                QaAuditResult(
                    title = "SQLite PRAGMA Integrity & FK Audit",
                    passed = passed,
                    summary = if (passed) {
                        "PASS: integrity_check=ok, 0 foreign_key_check violations."
                    } else {
                        "FAIL: integrity_check=${
                            integrityMessages.take(3).joinToString("; ")
                        }, fkViolations=$fkViolations."
                    }
                )
            }
        }

    suspend fun runBadDebtAndFyArchiveAudit(database: MoneyManagerDatabase): QaAuditResult =
        withContext(Dispatchers.IO) {
            timed {
                val db = database.openHelper.readableDatabase
                var badDebtImbalanced = 0
                db.query(
                    """
                    SELECT COUNT(*) FROM (
                        SELECT j.id,
                               COALESCE(SUM(CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE 0.0 END), 0.0) AS dr,
                               COALESCE(SUM(CASE WHEN l.entry_type = 'CREDIT' THEN l.amount ELSE 0.0 END), 0.0) AS cr
                        FROM journal_entries j
                        INNER JOIN ledger_entries l ON j.id = l.journal_id
                        WHERE j.is_voided = 0
                          AND (
                              l.posting_tag IN ('BAD_DEBT_WRITE_OFF', 'BAD_DEBT_RECOVERY')
                              OR LOWER(j.description) LIKE 'bad debt write-off:%'
                              OR LOWER(j.description) LIKE 'bad debt recovery:%'
                          )
                        GROUP BY j.id
                        HAVING ABS(dr - cr) > 0.0001
                    )
                    """.trimIndent()
                ).use { if (it.moveToFirst()) badDebtImbalanced = it.getInt(0) }

                var orphanEnvelopeTxns = 0
                db.query(
                    """
                    SELECT COUNT(*) FROM envelope_transactions et
                    LEFT JOIN envelopes e ON et.envelope_id = e.id
                    WHERE e.id IS NULL
                    """.trimIndent()
                ).use { if (it.moveToFirst()) orphanEnvelopeTxns = it.getInt(0) }

                var orphanAssetHoldings = 0
                db.query(
                    """
                    SELECT COUNT(*) FROM asset_holdings ah
                    LEFT JOIN accounts a ON ah.account_id = a.id
                    WHERE a.id IS NULL
                    """.trimIndent()
                ).use { if (it.moveToFirst()) orphanAssetHoldings = it.getInt(0) }

                var invalidFiscalSnapshots = 0
                db.query(
                    """
                    SELECT COUNT(*) FROM account_fiscal_snapshots s
                    LEFT JOIN accounts a ON s.account_id = a.id
                    WHERE a.id IS NULL OR s.fy_end_timestamp < s.fy_start_timestamp
                    """.trimIndent()
                ).use { if (it.moveToFirst()) invalidFiscalSnapshots = it.getInt(0) }

                val passed =
                    badDebtImbalanced == 0 &&
                            orphanEnvelopeTxns == 0 &&
                            orphanAssetHoldings == 0 &&
                            invalidFiscalSnapshots == 0
                QaAuditResult(
                    title = "Bad-Debt, Envelope, Asset & FY Integrity Audit",
                    passed = passed,
                    summary = if (passed) {
                        "PASS: 0 imbalanced bad-debt journals, 0 orphan envelope txns, 0 orphan asset holdings, 0 invalid FY snapshots."
                    } else {
                        "FAIL: $badDebtImbalanced bad-debt imbalanced, $orphanEnvelopeTxns orphan envelope txns, $orphanAssetHoldings orphan asset holdings, $invalidFiscalSnapshots invalid FY snapshots."
                    }
                )
            }
        }

    suspend fun runAllAudits(database: MoneyManagerDatabase): List<QaAuditResult> = listOf(
        runLedgerParityAudit(database),
        runEnvelopePoolAudit(database),
        runUpdatedAtAudit(database),
        runSandboxAndCategoryAudit(database),
        runPragmaHealthAudit(database),
        runBadDebtAndFyArchiveAudit(database)
    )
}
