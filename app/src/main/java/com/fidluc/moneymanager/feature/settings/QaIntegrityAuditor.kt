package com.fidluc.moneymanager.feature.settings

import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

@Immutable
data class QaAuditResult(
    val title: String,
    val passed: Boolean,
    val summary: String
)

internal object QaIntegrityAuditor {

    suspend fun runLedgerParityAudit(database: MoneyManagerDatabase): QaAuditResult =
        withContext(Dispatchers.IO) {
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

    suspend fun runEnvelopePoolAudit(database: MoneyManagerDatabase): QaAuditResult =
        withContext(Dispatchers.IO) {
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
