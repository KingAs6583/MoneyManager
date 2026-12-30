package com.fidluc.moneymanager.core.cloud

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.fidluc.moneymanager.core.cloud.model.DriveBackupMetadata
import com.fidluc.moneymanager.core.data.portability.BackupCryptoHelper
import com.fidluc.moneymanager.core.data.portability.BackupProgressUiState
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.data.repository.DataPortabilityRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Coordinator managing Google Identity authorization, cloud backup upload,
 * snapshot restore, and remote backup pruning with Google Drive API v3.
 * Anti-God Object: strictly decouples cloud storage I/O from the portability ViewModel.
 */
class GoogleDriveSyncCoordinator(
    private val context: Context,
    private val googleDriveBackupManager: GoogleDriveBackupManager?,
    private val dataPortabilityRepository: DataPortabilityRepository
) {

    fun startAuthorization(
        scope: CoroutineScope,
        onResolutionRequired: (PendingIntent) -> Unit,
        onDirectlyAuthorized: () -> Unit,
        onError: (String) -> Unit
    ) {
        val manager = googleDriveBackupManager ?: run {
            onError("Google Drive manager is not configured.")
            return
        }
        scope.launch(Dispatchers.Main) {
            manager.requestAuthorization(
                onResolutionRequired = onResolutionRequired,
                onSuccess = { token ->
                    manager.connectWithToken(token)
                    manager.refreshCloudBackups()
                    onDirectlyAuthorized()
                },
                onFailure = { error ->
                    onError("Google Drive authorization failed: ${error.message}")
                }
            )
        }
    }

    fun handleAuthorizationResult(
        scope: CoroutineScope,
        intent: Intent?,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val manager = googleDriveBackupManager ?: return
        scope.launch(Dispatchers.IO) {
            manager.handleAuthorizationResult(
                intent = intent,
                onSuccess = { token ->
                    manager.connectWithToken(token)
                    manager.refreshCloudBackups()
                    onSuccess()
                },
                onFailure = { error ->
                    onError("Google Drive sign-in failed: ${error.message}")
                }
            )
        }
    }

    fun connectAccount(email: String = "user@gmail.com") {
        googleDriveBackupManager?.connectAccount(email)
        googleDriveBackupManager?.refreshCloudBackups()
    }

    fun disconnectAccount() {
        googleDriveBackupManager?.disconnectAccount()
    }

    fun refreshCloudBackups(scope: CoroutineScope) {
        scope.launch(Dispatchers.IO) {
            googleDriveBackupManager?.refreshCloudBackups()
        }
    }

    fun backupToCloud(
        scope: CoroutineScope,
        password: String?,
        onProgressUpdate: (BackupProgressUiState) -> Unit,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        val manager = googleDriveBackupManager ?: run {
            onError("Google Drive manager is not configured.")
            return
        }

        scope.launch(Dispatchers.IO) {
            onProgressUpdate(
                BackupProgressUiState(
                    isProcessing = true,
                    currentStep = "Exporting database for cloud sync...",
                    progress = 0.1f
                )
            )
            try {
                val isEncrypted = !password.isNullOrBlank()
                val timeStamp = DateUtils.formatFileTimestamp()
                val fileName = if (isEncrypted) {
                    "mmbackup_${timeStamp}.db.enc"
                } else {
                    "mmbackup_${timeStamp}.db"
                }
                val tempFile = File(context.cacheDir, fileName)

                val result = try {
                    FileOutputStream(tempFile).use { outStream ->
                        dataPortabilityRepository.exportDatabaseToStream(
                            context = context,
                            outputStream = outStream,
                            password = password,
                            onProgress = { step, pct ->
                                onProgressUpdate(
                                    BackupProgressUiState(
                                        isProcessing = true,
                                        currentStep = "Cloud: $step",
                                        progress = pct * 0.5f
                                    )
                                )
                            }
                        )
                    }

                    onProgressUpdate(
                        BackupProgressUiState(
                            isProcessing = true,
                            currentStep = if (isEncrypted) {
                                "Uploading encrypted database to Google Drive..."
                            } else {
                                "Uploading database to Google Drive..."
                            },
                            progress = 0.6f
                        )
                    )

                    manager.uploadBackup(file = tempFile, isEncrypted = isEncrypted)
                } finally {
                    BackupCryptoHelper.secureWipeAndDelete(tempFile)
                }

                if (result.isSuccess) {
                    onProgressUpdate(
                        BackupProgressUiState(
                            isProcessing = false,
                            isSuccess = true,
                            successMessage = "Uploaded to Google Drive successfully",
                            currentStep = "Uploaded to Google Drive successfully",
                            progress = 1.0f
                        )
                    )
                    onSuccess("Cloud backup created: $fileName")
                    manager.refreshCloudBackups()
                } else {
                    val err = result.exceptionOrNull()?.localizedMessage ?: "Upload failed"
                    onProgressUpdate(
                        BackupProgressUiState(
                            isProcessing = false,
                            isError = true,
                            errorMessage = err
                        )
                    )
                    onError("Cloud backup upload failed: $err")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val err = e.localizedMessage ?: "Unknown error"
                onProgressUpdate(
                    BackupProgressUiState(
                        isProcessing = false,
                        isError = true,
                        errorMessage = err
                    )
                )
                onError("Cloud backup failed: $err")
            }
        }
    }

    fun restoreFromCloud(
        scope: CoroutineScope,
        item: DriveBackupMetadata,
        password: String?,
        onProgressUpdate: (BackupProgressUiState) -> Unit,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        val manager = googleDriveBackupManager ?: run {
            onError("Google Drive manager is not configured.")
            return
        }

        scope.launch(Dispatchers.IO) {
            onProgressUpdate(
                BackupProgressUiState(
                    isProcessing = true,
                    currentStep = "Downloading ${item.name} from Google Drive...",
                    progress = 0.1f
                )
            )
            val tempFile =
                File(context.cacheDir, "temp_cloud_restore_${System.currentTimeMillis()}.db")
            try {
                val downloadResult = manager.downloadBackup(item.id, tempFile)

                if (downloadResult.isFailure) {
                    val err = downloadResult.exceptionOrNull()?.localizedMessage
                        ?: "Failed to download backup"
                    onProgressUpdate(
                        BackupProgressUiState(
                            isProcessing = false,
                            isError = true,
                            errorMessage = err
                        )
                    )
                    onError("Download from Google Drive failed: $err")
                    return@launch
                }

                onProgressUpdate(
                    BackupProgressUiState(
                        isProcessing = true,
                        currentStep = "Restoring database snapshot...",
                        progress = 0.5f
                    )
                )

                val restoreResult = FileInputStream(tempFile).use { stream ->
                    dataPortabilityRepository.restoreDatabaseFromStream(
                        context = context,
                        inputStream = stream,
                        password = password,
                        onProgress = { step, pct ->
                            onProgressUpdate(
                                BackupProgressUiState(
                                    isProcessing = true,
                                    currentStep = step,
                                    progress = 0.5f + (pct * 0.5f)
                                )
                            )
                        }
                    )
                }

                onProgressUpdate(
                    BackupProgressUiState(
                        isProcessing = false,
                        isSuccess = true,
                        successMessage = "Restored from Google Drive successfully",
                        currentStep = "Restored from Google Drive successfully",
                        progress = 1.0f
                    )
                )
                onSuccess(restoreResult.message.ifBlank { "Restored database from Google Drive: ${item.name}" })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val err = e.localizedMessage ?: "Invalid file or wrong password"
                onProgressUpdate(
                    BackupProgressUiState(
                        isProcessing = false,
                        isError = true,
                        errorMessage = err
                    )
                )
                onError("Cloud restore failed: $err")
            } finally {
                BackupCryptoHelper.secureWipeAndDelete(tempFile)
            }
        }
    }

    fun deleteFromCloud(
        scope: CoroutineScope,
        item: DriveBackupMetadata,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        val manager = googleDriveBackupManager ?: return
        scope.launch(Dispatchers.IO) {
            val result = manager.deleteBackup(item.id)
            if (result.isSuccess) {
                onSuccess("Deleted ${item.name} from Google Drive.")
                manager.refreshCloudBackups()
            } else {
                val err = result.exceptionOrNull()?.localizedMessage ?: "Failed to delete"
                onError("Failed to delete ${item.name}: $err")
            }
        }
    }
}
