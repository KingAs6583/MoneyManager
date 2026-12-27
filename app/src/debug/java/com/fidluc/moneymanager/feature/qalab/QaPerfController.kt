package com.fidluc.moneymanager.feature.qalab

import android.content.Context
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Focused controller for QA query timings, EXPLAIN QUERY PLAN, storage/heap snapshots, and StrictMode.
 */
internal class QaPerfController(
    private val database: MoneyManagerDatabase,
    private val appContext: Context?,
    private val scope: CoroutineScope,
    private val isBusy: MutableStateFlow<Boolean>,
    private val statusMessage: MutableStateFlow<String?>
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
        scope.launch {
            try {
                val snap = refreshStorageMemoryNow(triggerGc = triggerGc)
                if (triggerGc) {
                    val freed = snap.gcFreedMb ?: 0.0
                    statusMessage.value = String.format(
                        Locale.US,
                        "GC hint complete: Heap %.1f / %.1f MB (freed ~%.1f MB)",
                        snap.heapUsedMb,
                        snap.heapMaxMb,
                        freed
                    )
                }
            } catch (e: Exception) {
                statusMessage.value = "Snapshot failed: ${e.message}"
            }
        }
    }

    fun runQueryBenchmarks() {
        if (isBusy.value) return
        scope.launch {
            isBusy.value = true
            try {
                val results = QaPerformanceProfiler.runBenchmarksAndPlans(database)
                _queryBenchmarks.value = results
                val scans = results.count { it.hasFullTableScan }
                val slow = results.count { it.budgetStatus == PerfBudgetStatus.SLOW }
                statusMessage.value =
                    "Benchmarked ${results.size} queries ($scans full scans, $slow >50ms)"
            } catch (e: Exception) {
                statusMessage.value = "Benchmark error: ${e.message}"
            } finally {
                isBusy.value = false
            }
        }
    }

    fun toggleStrictMode(enabled: Boolean) {
        QaStrictModeController.setEnabled(enabled)
        _isStrictModeEnabled.value = enabled
        statusMessage.value = if (enabled) {
            "Main-thread StrictMode enabled (penaltyLog)"
        } else {
            "StrictMode reset to LAX"
        }
    }
}
