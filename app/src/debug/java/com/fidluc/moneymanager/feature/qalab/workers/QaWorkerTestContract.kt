package com.fidluc.moneymanager.feature.qalab.workers

import androidx.work.Data
import androidx.work.workDataOf

/**
 * Debug/uitest-only contract for manual WorkManager QA testing.
 * Lives exclusively in src/debug/ so zero test keys or flags ever compile into release builds.
 */
object QaWorkerTestContract {
    const val KEY_SIMULATE_FAILURE = "qa_simulate_failure"
    const val KEY_STATUS_MESSAGE = "qa_status"
    const val KEY_DURATION_MS = "qa_duration_ms"

    const val TEST_WORK_LOCAL_BACKUP = "qa_test_local_backup"
    const val TEST_WORK_DRIVE_BACKUP = "qa_test_drive_backup"
    const val TEST_WORK_TAX_REMINDER = "qa_test_tax_reminder"

    const val REAL_WORK_LOCAL_BACKUP = "qa_real_local_backup"
    const val REAL_WORK_DRIVE_BACKUP = "qa_real_drive_backup"
    const val REAL_WORK_TAX_REMINDER = "qa_real_tax_reminder"

    const val MAX_SIMULATED_RETRIES = 2

    fun isSimulateFailureRequested(inputData: Data): Boolean =
        inputData.getBoolean(KEY_SIMULATE_FAILURE, false)

    fun buildResultData(status: String, startedNs: Long): Data {
        val elapsedMs = ((System.nanoTime() - startedNs) / 1_000_000L).coerceAtLeast(0L)
        return workDataOf(
            KEY_STATUS_MESSAGE to status,
            KEY_DURATION_MS to elapsedMs
        )
    }
}
