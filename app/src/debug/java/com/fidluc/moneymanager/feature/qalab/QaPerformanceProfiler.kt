package com.fidluc.moneymanager.feature.qalab

import android.content.Context
import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.core.utils.formatFixed
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

enum class PerfBudgetStatus { GOOD, WARN, SLOW }

@Immutable
data class QueryBenchmarkResult(
    val name: String,
    val elapsedMs: Double,
    val rowCount: Int,
    val budgetStatus: PerfBudgetStatus,
    val planSteps: ImmutableList<String>,
    val hasFullTableScan: Boolean
)

@Immutable
data class StorageMemorySnapshot(
    val dbBytes: Long = 0L,
    val walBytes: Long = 0L,
    val shmBytes: Long = 0L,
    val pageCount: Long = 0L,
    val freelistCount: Long = 0L,
    val pageSizeBytes: Long = 0L,
    val journalMode: String = "",
    val heapUsedMb: Double = 0.0,
    val heapMaxMb: Double = 0.0,
    val gcFreedMb: Double? = null
)

/**
 * Zero-dependency in-app SQLite query timing, EXPLAIN QUERY PLAN scan detector,
 * and ART heap / storage snapshot helper for the debug-only Testing & QA Lab.
 */
internal object QaPerformanceProfiler {

    private data class HotQuerySpec(
        val name: String,
        val sql: String,
        val args: Array<Any> = emptyArray()
    )

    private fun hotQueries(): List<HotQuerySpec> {
        val now = System.currentTimeMillis()
        val ninetyDaysAgo = now - (90L * 86_400_000L)
        val oneYearAgo = now - (365L * 86_400_000L)
        return listOf(
            HotQuerySpec(
                name = "Recent Ledger Page (LIMIT 50)",
                sql = "SELECT id, timestamp, description, is_voided FROM journal_entries WHERE is_voided = 0 ORDER BY timestamp DESC, id DESC LIMIT 50"
            ),
            HotQuerySpec(
                name = "Account Balances Aggregate",
                sql = """
                    SELECT a.id, COALESCE(SUM(CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END), 0.0)
                    FROM accounts a
                    LEFT JOIN ledger_entries l ON a.id = l.account_id
                    LEFT JOIN journal_entries j ON l.journal_id = j.id AND j.is_voided = 0 AND j.reversal_of_id IS NULL
                    WHERE a.is_active = 1
                    GROUP BY a.id
                """.trimIndent()
            ),
            HotQuerySpec(
                name = "Envelope Balances Aggregate",
                sql = """
                    SELECT e.id, COALESCE(SUM(et.amount), 0.0)
                    FROM envelopes e
                    LEFT JOIN envelope_transactions et ON e.id = et.envelope_id
                    WHERE e.is_archived = 0
                    GROUP BY e.id
                """.trimIndent()
            ),
            HotQuerySpec(
                name = "Category Spending 90d (Signed ABS)",
                sql = """
                    SELECT a.id, a.name, SUM(CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END) AS total_amount
                    FROM accounts a
                    INNER JOIN ledger_entries l ON a.id = l.account_id
                    INNER JOIN journal_entries j ON l.journal_id = j.id
                    WHERE a.type = 'EXPENSE' AND j.is_voided = 0 AND j.reversal_of_id IS NULL AND j.timestamp BETWEEN ? AND ?
                    GROUP BY a.id
                    HAVING ABS(total_amount) > 0.0001
                    ORDER BY total_amount DESC
                """.trimIndent(),
                args = arrayOf(ninetyDaysAgo, now)
            ),
            HotQuerySpec(
                name = "Monthly Trends 12m (Signed ABS)",
                sql = """
                    SELECT strftime('%Y-%m', j.timestamp / 1000, 'unixepoch', 'localtime') AS ym,
                           SUM(CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END) AS total
                    FROM ledger_entries l
                    INNER JOIN journal_entries j ON l.journal_id = j.id
                    INNER JOIN accounts a ON l.account_id = a.id
                    WHERE a.type = 'EXPENSE' AND j.is_voided = 0 AND j.reversal_of_id IS NULL AND j.timestamp BETWEEN ? AND ?
                    GROUP BY ym
                    HAVING ABS(total) > 0.0001
                """.trimIndent(),
                args = arrayOf(oneYearAgo, now)
            ),
            HotQuerySpec(
                name = "FTS5 Search ('stress*')",
                sql = "SELECT rowid FROM transactions_fts WHERE transactions_fts MATCH 'stress*' LIMIT 100"
            ),
            HotQuerySpec(
                name = "Bad-Debt Write-Off Lookup",
                sql = """
                    SELECT COALESCE(SUM(l.amount), 0.0)
                    FROM ledger_entries l
                    INNER JOIN journal_entries j ON l.journal_id = j.id
                    WHERE j.is_voided = 0
                      AND (l.posting_tag = 'BAD_DEBT_WRITE_OFF' OR LOWER(j.description) LIKE 'bad debt write-off:%')
                """.trimIndent()
            )
        )
    }

    private val SMALL_OUTER_SCAN_REGEX = Regex("""\bSCAN\s+(?:TABLE\s+)?(ACCOUNTS|ENVELOPES)\b""")

    internal fun detectFullTableScan(planSteps: List<String>): Boolean {
        val hasIndexedInnerSearch = planSteps.any { step ->
            val upper = step.uppercase(Locale.US)
            upper.contains("SEARCH ") && (
                    upper.contains("USING INDEX") ||
                            upper.contains("USING COVERING INDEX") ||
                            upper.contains("USING INTEGER PRIMARY KEY")
                    )
        }
        return planSteps.any { step ->
            val upper = step.uppercase(Locale.US)
            val isRealScan = upper.contains("SCAN ") &&
                    !upper.contains("USING INDEX") &&
                    !upper.contains("USING COVERING INDEX") &&
                    !upper.contains("USING INTEGER PRIMARY KEY") &&
                    !upper.contains("VIRTUAL TABLE")
            if (!isRealScan) return@any false
            // Small reference/bucket tables used as an outer loop with indexed inner lookups are expected (Bug #6 & E fix).
            !(hasIndexedInnerSearch && SMALL_OUTER_SCAN_REGEX.containsMatchIn(upper))
        }
    }

    internal fun classifyBudget(elapsedMs: Double): PerfBudgetStatus = when {
        elapsedMs < 16.0 -> PerfBudgetStatus.GOOD
        elapsedMs < 50.0 -> PerfBudgetStatus.WARN
        else -> PerfBudgetStatus.SLOW
    }

    suspend fun runBenchmarksAndPlans(database: MoneyManagerDatabase): List<QueryBenchmarkResult> =
        withContext(Dispatchers.IO) {
            val db = database.openHelper.readableDatabase
            hotQueries().map { spec ->
                val planSteps = mutableListOf<String>()
                try {
                    val planSql = "EXPLAIN QUERY PLAN ${spec.sql}"
                    db.query(planSql, spec.args).use { cursor ->
                        val detailIdx = cursor.getColumnIndex("detail").takeIf { it >= 0 } ?: 3
                        while (cursor.moveToNext()) {
                            planSteps.add(cursor.getString(detailIdx) ?: "")
                        }
                    }

                    val startNs = System.nanoTime()
                    var rowCount = 0
                    db.query(spec.sql, spec.args).use { cursor ->
                        while (cursor.moveToNext()) rowCount++
                    }
                    val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
                    QueryBenchmarkResult(
                        name = spec.name,
                        elapsedMs = elapsedMs,
                        rowCount = rowCount,
                        budgetStatus = classifyBudget(elapsedMs),
                        planSteps = planSteps.toImmutableList(),
                        hasFullTableScan = detectFullTableScan(planSteps)
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    QueryBenchmarkResult(
                        name = spec.name,
                        elapsedMs = -1.0,
                        rowCount = 0,
                        budgetStatus = PerfBudgetStatus.SLOW,
                        planSteps = persistentListOf("ERROR: ${e.message ?: e::class.java.simpleName}"),
                        hasFullTableScan = false
                    )
                }
            }
        }

    suspend fun captureStorageMemorySnapshot(
        database: MoneyManagerDatabase,
        context: Context?,
        triggerGc: Boolean = false
    ): StorageMemorySnapshot = withContext(Dispatchers.IO) {
        val rt = Runtime.getRuntime()
        val beforeUsed = (rt.totalMemory() - rt.freeMemory()) / (1024.0 * 1024.0)
        val afterUsed = if (triggerGc) {
            @Suppress("ExplicitGarbageCollectionCall")
            System.gc()
            (rt.totalMemory() - rt.freeMemory()) / (1024.0 * 1024.0)
        } else beforeUsed
        val maxMb = rt.maxMemory() / (1024.0 * 1024.0)

        val db = database.openHelper.readableDatabase
        fun pragmaLong(pragma: String): Long = runCatching {
            db.query("PRAGMA $pragma").use { if (it.moveToFirst()) it.getLong(0) else 0L }
        }.getOrDefault(0L)

        val journalMode = runCatching {
            db.query("PRAGMA journal_mode").use { if (it.moveToFirst()) it.getString(0) else "" }
        }.getOrDefault("")

        val dbFile = context?.getDatabasePath(MoneyManagerDatabase.DATABASE_NAME)
        val walFile = dbFile?.let { File("${it.path}-wal") }
        val shmFile = dbFile?.let { File("${it.path}-shm") }

        StorageMemorySnapshot(
            dbBytes = dbFile?.takeIf { it.exists() }?.length() ?: 0L,
            walBytes = walFile?.takeIf { it.exists() }?.length() ?: 0L,
            shmBytes = shmFile?.takeIf { it.exists() }?.length() ?: 0L,
            pageCount = pragmaLong("page_count"),
            freelistCount = pragmaLong("freelist_count"),
            pageSizeBytes = pragmaLong("page_size"),
            journalMode = journalMode,
            heapUsedMb = afterUsed,
            heapMaxMb = maxMb,
            gcFreedMb = if (triggerGc) (beforeUsed - afterUsed).coerceAtLeast(0.0) else null
        )
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        return if (kb >= 1024.0) {
            "${formatFixed(kb / 1024.0, 2)} MB"
        } else {
            "${formatFixed(kb, 1)} KB"
        }
    }
}
