package com.fidluc.moneymanager.core.data.portability

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Immutable
data class UserFolderBackupItem(
    val fileName: String,
    val uri: Uri,
    val sizeBytes: Long,
    val lastModified: Long,
    val isEncrypted: Boolean
)

/**
 * Handles scanning, streaming writes, and 5-file rolling retention for user-space SAF backups.
 */
object UserFolderBackupHelper {

    const val MAX_ROLLING_BACKUPS = 5
    private const val BUFFER_SIZE = 64 * 1024
    private val fileNameTimeFormat = ThreadLocal.withInitial {
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
    }

    fun buildAutoBackupFileName(
        isEncrypted: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val stamp = fileNameTimeFormat.get()!!.format(Date(nowMillis))
        val ext = if (isEncrypted) "enc" else "db"
        return "mmbackup_$stamp.$ext"
    }

    fun isSupportedBackupFileName(name: String?): Boolean {
        if (name.isNullOrBlank()) return false
        val lower = name.lowercase(Locale.ROOT)
        return lower.endsWith(".db") || lower.endsWith(".enc")
    }

    fun selectFilesToPrune(
        fileNamesNewestFirst: List<String>,
        maxKeep: Int = MAX_ROLLING_BACKUPS
    ): List<String> {
        if (fileNamesNewestFirst.size <= maxKeep) return emptyList()
        return fileNamesNewestFirst.drop(maxKeep)
    }

    suspend fun listDetectedBackups(
        context: Context,
        treeUri: Uri
    ): List<UserFolderBackupItem> = withContext(Dispatchers.IO) {
        val dir = UserWorkspaceFolders.resolveSubfolder(
            context = context,
            treeUri = treeUri,
            subfolder = WorkspaceSubfolder.BACKUPS
        ) ?: return@withContext emptyList()

        val rootDocs = DocumentFile.fromTreeUri(context, treeUri)
        val candidates = buildList {
            addAll(dir.listFiles())
            if (rootDocs != null && rootDocs.uri != dir.uri) {
                addAll(rootDocs.listFiles())
            }
        }

        candidates
            .filter { it.isFile && isSupportedBackupFileName(it.name) }
            .distinctBy { it.uri }
            .map { doc ->
                val name = doc.name ?: "backup.db"
                UserFolderBackupItem(
                    fileName = name,
                    uri = doc.uri,
                    sizeBytes = doc.length(),
                    lastModified = doc.lastModified(),
                    isEncrypted = name.endsWith(".enc", ignoreCase = true)
                )
            }
            .sortedByDescending { it.lastModified }
    }

    suspend fun writeBackupToUserFolder(
        context: Context,
        treeUri: Uri,
        sourceFile: File,
        fileName: String
    ): Result<Uri> = withContext(Dispatchers.IO) {
        var targetDoc: DocumentFile? = null
        try {
            val backupDir = UserWorkspaceFolders.resolveSubfolder(
                context = context,
                treeUri = treeUri,
                subfolder = WorkspaceSubfolder.BACKUPS
            )
                ?: return@withContext Result.failure(IllegalStateException("Selected folder is not writable"))

            if (!backupDir.canWrite()) {
                return@withContext Result.failure(IllegalStateException("Folder write permission lost"))
            }

            val mimeType = if (fileName.endsWith(".enc", ignoreCase = true)) {
                "application/octet-stream"
            } else {
                "application/x-sqlite3"
            }

            targetDoc = backupDir.createFile(mimeType, fileName)
                ?: return@withContext Result.failure(IllegalStateException("Failed to create backup file"))

            val outStream = context.contentResolver.openOutputStream(targetDoc.uri)
            if (outStream == null) {
                targetDoc.delete()
                return@withContext Result.failure(IllegalStateException("Unable to open output stream"))
            }

            outStream.use { out ->
                FileInputStream(sourceFile).use { input ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                    }
                    out.flush()
                }
            }

            pruneRollingBackups(backupDir)
            Result.success(targetDoc.uri)
        } catch (e: Exception) {
            runCatching { targetDoc?.delete() }
            Result.failure(e)
        }
    }

    private fun pruneRollingBackups(backupDir: DocumentFile) {
        val sortedAutoBackups = backupDir.listFiles()
            .filter { it.isFile && isSupportedBackupFileName(it.name) }
            .sortedByDescending { it.lastModified() }

        if (sortedAutoBackups.size <= MAX_ROLLING_BACKUPS) return
        val namesToDelete = selectFilesToPrune(sortedAutoBackups.mapNotNull { it.name }).toSet()
        for (doc in sortedAutoBackups.drop(MAX_ROLLING_BACKUPS)) {
            if (doc.name in namesToDelete) {
                doc.delete()
            }
        }
    }
}
