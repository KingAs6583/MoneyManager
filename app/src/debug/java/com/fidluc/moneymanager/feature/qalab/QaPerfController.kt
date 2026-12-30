package com.fidluc.moneymanager.feature.qalab

import android.content.Context
import com.fidluc.moneymanager.core.utils.formatFixed
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Focused controller for QA query timings, EXPLAIN QUERY PLAN, storage/heap snapshots, and StrictMode.
 */
internal class QaPerfController(
    private val database: MoneyManagerDatabase,
    private val appContext: Context?,
    private val scope: CoroutineScope,
    private val isBusy: MutableStateFlow<Boolean>,
    private val emitStatus: (String) -> Unit
) {
    private val _queryBenchmarks = MutableStateFlow<List<QueryBenchmarkResult>>(emptyList())
    val queryBenchmarksState: StateFlow<List<QueryBenchmarkResult>> = _queryBenchmarks.asStateFlow()

    private val _storageMemorySnapshot = MutableStateFlow(StorageMemorySnapshot())
    val storageMemorySnapshotState: StateFlow<StorageMemorySnapshot> =
        _storageMemorySnapshot.asStateFlow()

    private val _isStrictModeEnabled = MutableStateFlow(QaStrictModeController.isEnabled())
    val isStrictModeEnabledState: StateFlow<Boolean> = _isStrictModeEnabled.asStateFlow()

    suspend fun refreshStorageMemoryNow(triggerGc: Boolean = false): StorageMemorySnapshot {
        val snap = QaPerformanceProfiler.captureStorageMemorySnapshot(
            database = database,
            context = appContext,
            triggerGc = triggerGc
        )
        _storageMemorySnapshot.value = snap
        return snap
    }

    fun refreshStorageMemorySnapshot(triggerGc: Boolean = false) {
        runQaAction(scope, emitStatus, "Snapshot failed") {
            val snap = refreshStorageMemoryNow(triggerGc = triggerGc)
            if (triggerGc) {
                val freed = snap.gcFreedMb ?: 0.0
                emitStatus(
                    "GC hint complete: Heap ${formatFixed(snap.heapUsedMb, 1)} / " +
                            "${formatFixed(snap.heapMaxMb, 1)} MB (freed ~${
                                formatFixed(
                                    freed,
                                    1
                                )
                            } MB)"
                )
            }
        }
    }

    fun runQueryBenchmarks() {
        runQaBusyAction(scope, isBusy, emitStatus, "Benchmark error") {
            val results = QaPerformanceProfiler.runBenchmarksAndPlans(database)
            _queryBenchmarks.value = results
            val scans = results.count { it.hasFullTableScan }
            val slow = results.count { it.budgetStatus == PerfBudgetStatus.SLOW }
            emitStatus("Benchmarked ${results.size} queries ($scans full scans, $slow >50ms)")
        }
    }

    fun toggleStrictMode(enabled: Boolean) {
        QaStrictModeController.setEnabled(enabled)
        _isStrictModeEnabled.value = enabled
        emitStatus(
            if (enabled) {
                "Main-thread StrictMode enabled (penaltyLog)"
            } else {
                "StrictMode reset to LAX"
            }
        )
    }
}
