package com.fidluc.moneymanager.core.data.portability

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class WorkspaceSubfolder(val folderName: String) {
    BACKUPS("Backups"),
    REPORTS("Reports"),
    STATEMENTS("Statements")
}

/**
 * Manages the user's designated SAF workspace folder and its organized subfolders
 * (Backups/, Reports/, Statements/) plus EXTRA_INITIAL_URI picker contracts.
 */
object UserWorkspaceFolders {

    const val APP_FOLDER_NAME = "MoneyManager"
    const val RECOMMENDED_FOLDER_HINT = "Documents/MoneyManager"
    private const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"

    private fun isWorkspaceSubfolder(name: String?): Boolean {
        if (name.isNullOrBlank()) return false
        return WorkspaceSubfolder.entries.any { it.folderName.equals(name, ignoreCase = true) }
    }

    private fun resolveAppRootFolder(selectedRoot: DocumentFile): DocumentFile? {
        if (!selectedRoot.canWrite()) return null
        if (selectedRoot.name.equals(APP_FOLDER_NAME, ignoreCase = true) ||
            isWorkspaceSubfolder(selectedRoot.name)
        ) {
            return selectedRoot
        }
        val existingAppDir = selectedRoot.findFile(APP_FOLDER_NAME)
        return if (existingAppDir != null && existingAppDir.isDirectory) {
            existingAppDir
        } else {
            selectedRoot.createDirectory(APP_FOLDER_NAME) ?: selectedRoot
        }
    }

    fun isSubfolderSelection(context: Context, treeUri: Uri): Boolean {
        val selectedRoot = DocumentFile.fromTreeUri(context, treeUri) ?: return false
        return isWorkspaceSubfolder(selectedRoot.name)
    }

    suspend fun ensureWorkspaceSubfolders(context: Context, treeUri: Uri): Boolean =
        withContext(Dispatchers.IO) {
            val selectedRoot =
                DocumentFile.fromTreeUri(context, treeUri) ?: return@withContext false
            if (isWorkspaceSubfolder(selectedRoot.name)) return@withContext selectedRoot.canWrite()
            val appRoot = resolveAppRootFolder(selectedRoot) ?: return@withContext false
            WorkspaceSubfolder.entries.forEach { sub ->
                if (appRoot.findFile(sub.folderName)?.isDirectory != true) {
                    appRoot.createDirectory(sub.folderName)
                }
            }
            true
        }

    fun resolveSubfolder(
        context: Context,
        treeUri: Uri,
        subfolder: WorkspaceSubfolder
    ): DocumentFile? {
        val selectedRoot = DocumentFile.fromTreeUri(context, treeUri) ?: return null
        if (!selectedRoot.canWrite()) return null
        if (selectedRoot.name.equals(subfolder.folderName, ignoreCase = true)) return selectedRoot
        // Legacy saved selections pointing directly to another writable workspace subfolder
        // (e.g., Reports/Statements) continue working so scheduled backups do not silently fail.
        // New selections remain blocked by isSubfolderSelection(...).
        if (isWorkspaceSubfolder(selectedRoot.name)) return selectedRoot
        val appRoot = resolveAppRootFolder(selectedRoot) ?: return null
        val existing = appRoot.findFile(subfolder.folderName)
        return if (existing != null && existing.isDirectory) {
            existing
        } else {
            appRoot.createDirectory(subfolder.folderName) ?: appRoot
        }
    }

    /**
     * Read-only subfolder lookup: never checks canWrite() and never creates directories.
     */
    fun findSubfolderReadOnly(
        context: Context,
        treeUri: Uri,
        subfolder: WorkspaceSubfolder
    ): DocumentFile? {
        val selectedRoot = DocumentFile.fromTreeUri(context, treeUri) ?: return null
        if (selectedRoot.name.equals(subfolder.folderName, ignoreCase = true)) return selectedRoot
        val appRoot = if (selectedRoot.name.equals(APP_FOLDER_NAME, ignoreCase = true)) {
            selectedRoot
        } else {
            selectedRoot.findFile(APP_FOLDER_NAME)?.takeIf { it.isDirectory } ?: selectedRoot
        }
        return appRoot.findFile(subfolder.folderName)?.takeIf { it.isDirectory }
    }

    fun resolveSubfolderUri(
        context: Context,
        treeUri: Uri?,
        subfolder: WorkspaceSubfolder
    ): Uri? {
        if (treeUri != null) {
            val dir = resolveSubfolder(context, treeUri, subfolder)
            if (dir != null) return dir.uri
        }
        return buildDefaultDocumentsInitialUri()
    }

    fun extractDisplayPath(treeUri: Uri): String {
        val docId = DocumentsContract.getTreeDocumentId(treeUri) ?: return RECOMMENDED_FOLDER_HINT
        val parts = docId.split(":")
        val rawPath = if (parts.size >= 2) parts[1] else docId
        return rawPath.ifBlank { RECOMMENDED_FOLDER_HINT }
    }

    fun buildDefaultDocumentsInitialUri(): Uri? {
        return DocumentsContract.buildDocumentUri(EXTERNAL_STORAGE_AUTHORITY, "primary:Documents")
    }

    fun buildDefaultDownloadsInitialUri(): Uri? {
        return DocumentsContract.buildDocumentUri(EXTERNAL_STORAGE_AUTHORITY, "primary:Download")
    }

    fun persistTreePermission(context: Context, uri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            context.contentResolver.takePersistableUriPermission(uri, flags)
        } catch (_: SecurityException) {
        }
    }
}

data class CreateDocumentInFolderRequest(
    val fileName: String,
    val initialUri: Uri?
)

class CreateDocumentWithInitialUriContract(
    private val mimeType: String
) : androidx.activity.result.contract.ActivityResultContract<CreateDocumentInFolderRequest, Uri?>() {
    override fun createIntent(context: Context, input: CreateDocumentInFolderRequest): Intent {
        return Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = mimeType
            putExtra(Intent.EXTRA_TITLE, input.fileName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && input.initialUri != null) {
                putExtra(DocumentsContract.EXTRA_INITIAL_URI, input.initialUri)
            }
        }
    }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? {
        return if (resultCode == android.app.Activity.RESULT_OK) intent?.data else null
    }
}

class OpenDocumentWithInitialUriContract(
    private val mimeTypes: Array<String>
) : androidx.activity.result.contract.ActivityResultContract<Uri?, Uri?>() {
    override fun createIntent(context: Context, input: Uri?): Intent {
        return Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && input != null) {
                putExtra(DocumentsContract.EXTRA_INITIAL_URI, input)
            }
        }
    }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? {
        return if (resultCode == android.app.Activity.RESULT_OK) intent?.data else null
    }
}

class OpenFolderWithHintContract :
    ActivityResultContracts.OpenDocumentTree() {
    override fun createIntent(context: Context, input: Uri?): Intent {
        val intent = super.createIntent(context, input)
        val hintUri = input ?: UserWorkspaceFolders.buildDefaultDocumentsInitialUri()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && hintUri != null) {
            intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI, hintUri)
        }
        return intent
    }
}
