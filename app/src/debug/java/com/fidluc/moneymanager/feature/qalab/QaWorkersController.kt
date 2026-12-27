package com.fidluc.moneymanager.feature.qalab

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Immutable
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.fidluc.moneymanager.MainActivity
import com.fidluc.moneymanager.core.automation.TaxReminderScheduler
import com.fidluc.moneymanager.core.automation.TaxReminderWorker
import com.fidluc.moneymanager.core.cloud.worker.GoogleDriveAutoBackupScheduler
import com.fidluc.moneymanager.core.cloud.worker.GoogleDriveAutoBackupWorker
import com.fidluc.moneymanager.core.data.portability.LocalAutoBackupScheduler
import com.fidluc.moneymanager.core.data.portability.LocalAutoBackupWorker
import com.fidluc.moneymanager.core.utils.NotificationUtils
import com.fidluc.moneymanager.core.utils.PermissionManager
import com.fidluc.moneymanager.feature.qalab.workers.QaDriveBackupTestWorker
import com.fidluc.moneymanager.feature.qalab.workers.QaLocalBackupTestWorker
import com.fidluc.moneymanager.feature.qalab.workers.QaTaxReminderTestWorker
import com.fidluc.moneymanager.feature.qalab.workers.QaWorkerTestContract
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.util.concurrent.ConcurrentHashMap

enum class QaWorkerTarget(
    val displayName: String,
    val periodicWorkName: String,
    val realWorkName: String,
    val testWorkName: String
) {
    LOCAL_BACKUP(
        displayName = "LocalAutoBackupWorker",
        periodicWorkName = LocalAutoBackupWorker.WORK_NAME,
        realWorkName = QaWorkerTestContract.REAL_WORK_LOCAL_BACKUP,
        testWorkName = QaWorkerTestContract.TEST_WORK_LOCAL_BACKUP
    ),
    DRIVE_BACKUP(
        displayName = "GoogleDriveAutoBackupWorker",
        periodicWorkName = GoogleDriveAutoBackupWorker.WORK_NAME,
        realWorkName = QaWorkerTestContract.REAL_WORK_DRIVE_BACKUP,
        testWorkName = QaWorkerTestContract.TEST_WORK_DRIVE_BACKUP
    ),
    TAX_REMINDER(
        displayName = "TaxReminderWorker",
        periodicWorkName = TaxReminderWorker.WORK_NAME,
        realWorkName = QaWorkerTestContract.REAL_WORK_TAX_REMINDER,
        testWorkName = QaWorkerTestContract.TEST_WORK_TAX_REMINDER
    )
}

@Immutable
data class WorkerStatusUi(
    val stateLabel: String = "NOT SCHEDULED",
    val runAttemptCount: Int = 0,
    val isScheduledOrRunning: Boolean = false,
    val testStateLabel: String = "IDLE",
    val testModeLabel: String = "",
    val testRunAttemptCount: Int = 0,
    val isTestActive: Boolean = false,
    val lastOutputMessage: String = "",
    val lastDurationMs: Long? = null
)

@Immutable
data class WorkerRunLogEntry(
    val timestampMs: Long,
    val workerName: String,
    val mode: String,
    val state: String,
    val detail: String,
    val durationMs: Long?
)

/**
 * Focused debug-only controller for observing periodic & manual WorkManager runs,
 * dispatching untouched production workers (Run Real) vs isolated Qa*TestWorkers (Force Test / SimFail),
 * thread-safe run logging, and notification channel verification.
 */
internal class QaWorkersController(
    private val appContext: Context?,
    private val scope: CoroutineScope,
    private val statusMessage: MutableStateFlow<String?>
) {
    // Thread-safe maps across all 3 combine() pipelines on Dispatchers.Default (Bugs #1, B, D fixes).
    private val lastLoggedFingerprints = ConcurrentHashMap<String, String>()
    private val lastTriggeredMode = ConcurrentHashMap<QaWorkerTarget, String>()
    private val logLock = Any()

    private val _workerRunLog = MutableStateFlow<List<WorkerRunLogEntry>>(emptyList())
    val workerRunLogState: StateFlow<List<WorkerRunLogEntry>> = _workerRunLog.asStateFlow()

    private val _hasNotificationPermission = MutableStateFlow(checkNotificationPermission())
    val hasNotificationPermissionState: StateFlow<Boolean> =
        _hasNotificationPermission.asStateFlow()

    val localWorkerStatus: StateFlow<WorkerStatusUi> =
        observeWorkerTarget(QaWorkerTarget.LOCAL_BACKUP)
    val driveWorkerStatus: StateFlow<WorkerStatusUi> =
        observeWorkerTarget(QaWorkerTarget.DRIVE_BACKUP)
    val taxWorkerStatus: StateFlow<WorkerStatusUi> =
        observeWorkerTarget(QaWorkerTarget.TAX_REMINDER)

    private fun observeWorkerTarget(target: QaWorkerTarget): StateFlow<WorkerStatusUi> {
        val ctx = appContext ?: return MutableStateFlow(WorkerStatusUi()).asStateFlow()
        val wm = WorkManager.getInstance(ctx)
        return combine(
            wm.getWorkInfosForUniqueWorkFlow(target.periodicWorkName),
            wm.getWorkInfosForUniqueWorkFlow(target.realWorkName),
            wm.getWorkInfosForUniqueWorkFlow(target.testWorkName)
        ) { periodicInfos, realInfos, testInfos ->
            val pInfo = periodicInfos.firstOrNull()
            val rInfo = realInfos.firstOrNull()
            val tInfo = testInfos.firstOrNull()

            recordIfFinished(target, "Real", rInfo)
            recordIfFinished(target, "Force", tInfo)

            val pActive = pInfo.isActive()
            val tActive = tInfo.isActive() || rInfo.isActive()
            val preferred = lastTriggeredMode[target]
            val displayInfo = when {
                tInfo.isActive() -> tInfo to "Force"
                rInfo.isActive() -> rInfo to "Real"
                preferred == "Real" && rInfo != null -> rInfo to "Real"
                preferred == "Force" && tInfo != null -> tInfo to "Force"
                tInfo != null && rInfo == null -> tInfo to "Force"
                rInfo != null && tInfo == null -> rInfo to "Real"
                tInfo != null -> tInfo to "Force"
                else -> null to ""
            }
            val activeInfo = displayInfo.first
            val outputMsg =
                activeInfo?.outputData?.getString(QaWorkerTestContract.KEY_STATUS_MESSAGE).orEmpty()
            val rawDuration =
                activeInfo?.outputData?.getLong(QaWorkerTestContract.KEY_DURATION_MS, -1L) ?: -1L

            WorkerStatusUi(
                stateLabel = pInfo?.state?.name ?: "NOT SCHEDULED",
                runAttemptCount = pInfo?.runAttemptCount ?: 0,
                isScheduledOrRunning = pActive,
                testStateLabel = activeInfo?.state?.name ?: "IDLE",
                testModeLabel = displayInfo.second,
                testRunAttemptCount = activeInfo?.runAttemptCount ?: 0,
                isTestActive = tActive,
                lastOutputMessage = outputMsg,
                lastDurationMs = rawDuration.takeIf { it >= 0L }
            )
        }.flowOn(Dispatchers.Default).stateIn(
            scope = scope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = WorkerStatusUi()
        )
    }

    private fun WorkInfo?.isActive(): Boolean =
        this != null && (state == WorkInfo.State.ENQUEUED || state == WorkInfo.State.RUNNING)

    private fun recordIfFinished(target: QaWorkerTarget, mode: String, info: WorkInfo?) {
        if (info == null || !info.state.isFinished) return
        val outputMsg = info.outputData.getString(QaWorkerTestContract.KEY_STATUS_MESSAGE).orEmpty()
        val duration =
            info.outputData.getLong(QaWorkerTestContract.KEY_DURATION_MS, -1L).takeIf { it >= 0L }
        val key = "${target.name}_$mode"
        val fp = "${info.id}:${info.state.name}:${info.runAttemptCount}:$outputMsg"
        if (lastLoggedFingerprints.put(key, fp) == fp) return
        val detail = outputMsg.ifBlank {
            if (mode == "Real") "Production worker finished (${info.state.name})"
            else "Test worker finished (${info.state.name})"
        }
        synchronized(logLock) {
            _workerRunLog.value = (
                    listOf(
                        WorkerRunLogEntry(
                            timestampMs = System.currentTimeMillis(),
                            workerName = target.displayName,
                            mode = mode,
                            state = info.state.name,
                            detail = detail,
                            durationMs = duration
                        )
                    ) + _workerRunLog.value
                    ).take(10)
        }
    }

    fun clearWorkerLog() {
        // Keep lastLoggedFingerprints intact so WorkManager's persisted finished WorkInfo
        // entries are NOT immediately re-appended on the next emission/resubscription (Bug B fix).
        synchronized(logLock) {
            _workerRunLog.value = emptyList()
        }
    }

    private fun checkNotificationPermission(): Boolean =
        appContext?.let { PermissionManager.hasNotificationPermission(it) } ?: false

    fun refreshNotificationPermission() {
        _hasNotificationPermission.value = checkNotificationPermission()
    }

    fun sendTestNotification() {
        val ctx = appContext ?: return
        val allowed = PermissionManager.hasNotificationPermission(ctx)
        _hasNotificationPermission.value = allowed
        if (!allowed) {
            statusMessage.value = "POST_NOTIFICATIONS permission is denied. Grant it in App Info."
            return
        }
        val intent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        NotificationUtils.showNotification(
            context = ctx,
            notificationId = 4099,
            title = "[QA Test] Money Manager Notification",
            message = "Channel ${NotificationUtils.CHANNEL_ID_DEFAULT} is active and delivering alerts.",
            intent = intent
        )
        statusMessage.value =
            "Test notification dispatched on ${NotificationUtils.CHANNEL_ID_DEFAULT}"
    }

    fun runWorker(
        target: QaWorkerTarget,
        forceTest: Boolean,
        bypassConstraints: Boolean,
        simulateFailure: Boolean
    ) {
        val ctx = appContext ?: return
        val constraints = if (bypassConstraints) {
            Constraints.NONE
        } else {
            when (target) {
                QaWorkerTarget.DRIVE_BACKUP -> Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .setRequiresBatteryNotLow(true)
                    .build()

                QaWorkerTarget.LOCAL_BACKUP, QaWorkerTarget.TAX_REMINDER -> Constraints.NONE
            }
        }

        val useTestWorker = forceTest || simulateFailure
        val request = if (useTestWorker) {
            val builder = when (target) {
                QaWorkerTarget.LOCAL_BACKUP -> OneTimeWorkRequestBuilder<QaLocalBackupTestWorker>()
                QaWorkerTarget.DRIVE_BACKUP -> OneTimeWorkRequestBuilder<QaDriveBackupTestWorker>()
                QaWorkerTarget.TAX_REMINDER -> OneTimeWorkRequestBuilder<QaTaxReminderTestWorker>()
            }
            builder
                .setConstraints(constraints)
                .setInputData(workDataOf(QaWorkerTestContract.KEY_SIMULATE_FAILURE to simulateFailure))
                .build()
        } else {
            val builder = when (target) {
                QaWorkerTarget.LOCAL_BACKUP -> OneTimeWorkRequestBuilder<LocalAutoBackupWorker>()
                QaWorkerTarget.DRIVE_BACKUP -> OneTimeWorkRequestBuilder<GoogleDriveAutoBackupWorker>()
                QaWorkerTarget.TAX_REMINDER -> OneTimeWorkRequestBuilder<TaxReminderWorker>()
            }
            builder.setConstraints(constraints).build()
        }

        val workName = if (useTestWorker) target.testWorkName else target.realWorkName
        lastTriggeredMode[target] = if (useTestWorker) "Force" else "Real"
        WorkManager.getInstance(ctx)
            .enqueueUniqueWork(workName, ExistingWorkPolicy.REPLACE, request)
        val modeLabel = when {
            simulateFailure -> "SimFail"
            forceTest -> "Force"
            else -> "Real"
        }
        statusMessage.value = "Enqueued ${target.displayName} ($modeLabel)"
    }

    fun cancelWorkerTest(target: QaWorkerTarget) {
        val ctx = appContext ?: return
        val wm = WorkManager.getInstance(ctx)
        wm.cancelUniqueWork(target.testWorkName)
        wm.cancelUniqueWork(target.realWorkName)
        statusMessage.value = "Cancelled QA manual run for ${target.displayName}"
    }

    fun cancelWorkerPeriodic(target: QaWorkerTarget) {
        val ctx = appContext ?: return
        when (target) {
            QaWorkerTarget.LOCAL_BACKUP -> LocalAutoBackupScheduler.cancel(ctx)
            QaWorkerTarget.DRIVE_BACKUP -> GoogleDriveAutoBackupScheduler.cancel(ctx)
            QaWorkerTarget.TAX_REMINDER -> TaxReminderScheduler.cancel(ctx)
        }
        statusMessage.value = "Cancelled periodic ${target.displayName}"
    }
}
