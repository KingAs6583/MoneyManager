package com.fidluc.moneymanager.feature.qalab.workers

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ListenableWorker
import androidx.work.WorkerParameters
import com.fidluc.moneymanager.MainActivity
import com.fidluc.moneymanager.MoneyManagerApplication
import com.fidluc.moneymanager.core.data.portability.DatabaseBackupEngine
import com.fidluc.moneymanager.core.data.portability.UserFolderBackupHelper
import com.fidluc.moneymanager.core.data.portability.withTempDatabaseSnapshot
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.NotificationUtils
import com.fidluc.moneymanager.core.utils.PermissionManager
import com.fidluc.moneymanager.domain.tax.UniversalAdvanceTaxEngine
import com.fidluc.moneymanager.domain.tax.UniversalTaxEngine
import com.fidluc.moneymanager.feature.tax.TaxFyBoundaryHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File

private fun maybeSimulateFailure(
    inputData: Data,
    runAttemptCount: Int,
    startedNs: Long
): ListenableWorker.Result? {
    if (!QaWorkerTestContract.isSimulateFailureRequested(inputData)) return null
    return if (runAttemptCount < QaWorkerTestContract.MAX_SIMULATED_RETRIES) {
        ListenableWorker.Result.retry()
    } else {
        ListenableWorker.Result.failure(
            QaWorkerTestContract.buildResultData(
                "SIMULATED_FAILURE after ${runAttemptCount + 1} attempts",
                startedNs
            )
        )
    }
}

/**
 * Debug/uitest-only Force Test worker for Local Folder Auto-Backup.
 * Reuses production backup engines without adding test flags to [LocalAutoBackupWorker].
 */
class QaLocalBackupTestWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val startedNs = System.nanoTime()
        maybeSimulateFailure(inputData, runAttemptCount, startedNs)?.let { return@withContext it }

        val app = applicationContext as? MoneyManagerApplication
            ?: return@withContext Result.failure(
                QaWorkerTestContract.buildResultData(
                    "FAILED: Application context missing",
                    startedNs
                )
            )
        val rawTreeUri = app.appSettingsDataStore.userWorkspaceTreeUriFlow.first()
        if (rawTreeUri.isNullOrBlank()) {
            return@withContext Result.failure(
                QaWorkerTestContract.buildResultData(
                    "BLOCKED: No workspace folder selected",
                    startedNs
                )
            )
        }

        val tempFile = File.createTempFile("qa_local_backup_", ".db", applicationContext.cacheDir)
        try {
            DatabaseBackupEngine.snapshotDatabaseToFile(
                context = applicationContext,
                database = app.database,
                destFile = tempFile
            )
            val fileName = "local_qa_test_${System.currentTimeMillis()}.db"
            val writeResult = UserFolderBackupHelper.writeBackupToUserFolder(
                context = applicationContext,
                treeUri = rawTreeUri.toUri(),
                sourceFile = tempFile,
                fileName = fileName
            )
            if (writeResult.isSuccess) {
                Result.success(
                    QaWorkerTestContract.buildResultData("FORCE_SAVED: $fileName", startedNs)
                )
            } else {
                val err = writeResult.exceptionOrNull()?.message ?: "Write error"
                Result.failure(QaWorkerTestContract.buildResultData("FAILED: $err", startedNs))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(
                QaWorkerTestContract.buildResultData(
                    "FAILED: ${e.message ?: e::class.java.simpleName}",
                    startedNs
                )
            )
        } finally {
            DatabaseBackupEngine.secureWipeAndDelete(tempFile)
        }
    }
}

/**
 * Debug/uitest-only Force Test worker for Google Drive Auto-Backup.
 * Uploads under mmbackup_qa_test_<ts>.db and never prunes real Drive backups.
 */
class QaDriveBackupTestWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val startedNs = System.nanoTime()
        maybeSimulateFailure(inputData, runAttemptCount, startedNs)?.let { return@withContext it }

        val app = applicationContext as? MoneyManagerApplication
            ?: return@withContext Result.failure(
                QaWorkerTestContract.buildResultData(
                    "FAILED: Application context missing",
                    startedNs
                )
            )
        val manager = app.googleDriveBackupManager
        if (!manager.isAccountConnected.value) manager.checkExistingSignIn()
        if (!manager.isAccountConnected.value) {
            return@withContext Result.failure(
                QaWorkerTestContract.buildResultData(
                    "BLOCKED: Google Drive account not connected",
                    startedNs
                )
            )
        }

        executeDriveSnapshotUpload(
            startedNs = startedNs,
            createTempFile = {
                File.createTempFile("qa_drive_backup_", ".db", applicationContext.cacheDir)
            },
            snapshotToFile = { destFile ->
                DatabaseBackupEngine.snapshotDatabaseToFile(
                    context = applicationContext,
                    database = app.database,
                    destFile = destFile
                )
            },
            upload = { file, remoteName ->
                manager.uploadBackup(
                    file = file,
                    isEncrypted = false,
                    remoteFileName = remoteName
                )
            },
            wipeFile = { file ->
                DatabaseBackupEngine.secureWipeAndDelete(file)
            }
        )
    }

    internal companion object {
        internal suspend fun executeDriveSnapshotUpload(
            startedNs: Long,
            createTempFile: () -> File,
            snapshotToFile: suspend (File) -> Unit,
            upload: suspend (File, String) -> kotlin.Result<*>,
            wipeFile: (File) -> Unit
        ): Result = try {
            val prefix = "qa_drive_backup_"
            withTempDatabaseSnapshot(
                prefix = prefix,
                snapshotToFile = snapshotToFile,
                wipeFile = wipeFile,
                createTempFile = createTempFile
            ) { destFile ->
                val stamp = DateUtils.formatFileTimestamp()
                val remoteName = "mmbackup_qa_test_${stamp}.db"
                val uploadResult = upload(destFile, remoteName)
                if (uploadResult.isSuccess) {
                    Result.success(
                        QaWorkerTestContract.buildResultData(
                            "FORCE_UPLOADED: $remoteName",
                            startedNs
                        )
                    )
                } else {
                    val err = uploadResult.exceptionOrNull()?.message ?: "Upload failed"
                    Result.failure(QaWorkerTestContract.buildResultData("FAILED: $err", startedNs))
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(
                QaWorkerTestContract.buildResultData(
                    "FAILED: ${e.message ?: e::class.java.simpleName}",
                    startedNs
                )
            )
        }
    }
}

/**
 * Debug/uitest-only Force Test worker for Advance / Estimated Tax Reminders.
 * Checks POST_NOTIFICATIONS before reporting success (Bug #3 fix) and never mutates lastNotifiedTaxMilestoneKey.
 */
class QaTaxReminderTestWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val startedNs = System.nanoTime()
        maybeSimulateFailure(inputData, runAttemptCount, startedNs)?.let { return@withContext it }

        val app = applicationContext as? MoneyManagerApplication
            ?: return@withContext Result.failure(
                QaWorkerTestContract.buildResultData(
                    "FAILED: Application context missing",
                    startedNs
                )
            )

        if (!PermissionManager.hasNotificationPermission(applicationContext)) {
            return@withContext Result.failure(
                QaWorkerTestContract.buildResultData(
                    "BLOCKED: POST_NOTIFICATIONS permission denied",
                    startedNs
                )
            )
        }

        try {
            val settings = app.appSettingsDataStore
            val profile = app.taxTemplateRepository.activeProfileFlow.first()
            val boundary = TaxFyBoundaryHelper.compute(0, profile.fiscalYearStartMonth)
            val incomeCats = app.transactionRepository
                .observeCategoryIncomeBetween(boundary.startTime, boundary.endTime)
                .first()
            val ytdIncome = incomeCats.sumOf { it.totalAmount }
            val prepaid = app.transactionRepository
                .observePrepaidTaxTotalsBetween(boundary.startTime, boundary.endTime)
                .first()
            val assessment =
                UniversalTaxEngine.calculateTax(grossIncome = ytdIncome, profile = profile)
            val netLiability =
                (assessment.totalTaxLiability - prepaid.tdsWithheld).coerceAtLeast(0.0)
            val milestones = UniversalAdvanceTaxEngine.computeMilestones(
                netEstimatedTaxLiability = netLiability,
                cumulativeAdvanceTaxPaidSoFar = prepaid.advanceTaxPaid,
                fiscalYearStartMillis = boundary.startTime,
                profile = profile
            )

            val currencySymbol = settings.currencySymbolFlow.first()
            val sample = milestones.firstOrNull { !it.isFulfilled && it.shortfallAmount > 0.0 }
                ?: milestones.firstOrNull()
            val title = if (sample != null) {
                "[QA Test] Estimated Tax Due (${sample.dueDateLabel})"
            } else {
                "[QA Test] Advance Tax Reminder"
            }
            val message = if (sample != null && sample.shortfallAmount > 0.0) {
                "${sample.quarterName} (${sample.cumulativePercentage.toInt()}%) shortfall: $currencySymbol${
                    FinancialMathUtils.roundFiat(sample.shortfallAmount)
                }"
            } else {
                "No unfulfilled shortfall for ${boundary.label}; notification pipeline verified."
            }
            val intent = Intent(applicationContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            NotificationUtils.showNotification(
                context = applicationContext,
                notificationId = TEST_NOTIFICATION_ID,
                title = title,
                message = message,
                intent = intent
            )
            Result.success(
                QaWorkerTestContract.buildResultData(
                    "FORCE_NOTIFIED: ${sample?.quarterName ?: boundary.label}",
                    startedNs
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(
                QaWorkerTestContract.buildResultData(
                    "FAILED: ${e.message ?: e::class.java.simpleName}",
                    startedNs
                )
            )
        }
    }

    companion object {
        private const val TEST_NOTIFICATION_ID = 4082
    }
}
